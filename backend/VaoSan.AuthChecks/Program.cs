using System.IdentityModel.Tokens.Jwt;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Security.Claims;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Identity;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Caching.Memory;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.FileProviders;
using Microsoft.IdentityModel.Tokens;
using VaoSan.API.Data;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

await CheckOtp();
if (args is ["--integration"]) await CheckApi();

static async Task CheckOtp()
{
    var clock = new TestClock();
    using var cache = new MemoryCache(new MemoryCacheOptions());
    var config = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string, string?>
    {
        ["Otp:FixedCode"] = "123456"
    }).Build();
    var otp = new OtpService(cache, clock, config, new TestEnvironment("Development"));
    const string ip = "test";
    var subject = new OtpSubject(OtpPurpose.Register, "0900110001");
    var first = otp.Issue(subject, ip).ChallengeId;
    Expect("OTP_INVALID_CHALLENGE", () => otp.Verify(first, "123456", OtpPurpose.Login, ip));
    Expect("RATE_LIMITED", () => otp.Resend(first, ip));
    for (var i = 0; i < 4; i++)
        Expect("OTP_INCORRECT", () => otp.Verify(first, "000000", subject.Purpose, ip));
    clock.Now += TimeSpan.FromSeconds(60);
    var second = otp.Resend(first, ip).ChallengeId;
    Expect("OTP_INVALID_CHALLENGE", () => otp.Verify(first, "123456", subject.Purpose, ip));
    Expect("OTP_ATTEMPTS_EXCEEDED", () => otp.Verify(second, "000000", subject.Purpose, ip));
    Expect("OTP_ATTEMPTS_EXCEEDED", () => otp.Resend(second, ip));

    var login = new OtpSubject(OtpPurpose.Login, "0900110002", "TK_TEST");
    var expired = otp.Issue(login, ip).ChallengeId;
    clock.Now += TimeSpan.FromSeconds(300);
    Expect("OTP_EXPIRED", () => otp.Verify(expired, "123456", login.Purpose, ip));
    var cancelled = otp.Issue(login, ip).ChallengeId;
    otp.Cancel(cancelled);
    Expect("OTP_INVALID_CHALLENGE", () => otp.Verify(cancelled, "123456", login.Purpose, ip));
    clock.Now += TimeSpan.FromSeconds(60);
    var concurrent = otp.Issue(login, ip).ChallengeId;
    var attempts = await Task.WhenAll(Enumerable.Range(0, 12).Select(_ => Task.Run(() =>
    {
        try { return otp.Verify(concurrent, "123456", login.Purpose, ip) == login; }
        catch (AuthError e) when (e.Code == "OTP_INVALID_CHALLENGE") { return false; }
    })));
    Check(attempts.Count(success => success) == 1, "OTP chỉ sử dụng được một lần khi có request đồng thời");

    var production = new OtpService(cache, clock, config, new TestEnvironment("Production"));
    Expect("OTP_UNAVAILABLE", production.RequireEnabled);
    Console.WriteLine("OTP: hết hạn, gửi lại, giới hạn sai qua nhiều challenge, sai mục đích, hủy, đồng thời, Production.");
}

static async Task CheckApi()
{
    var connection = Env("VAOSAN_AUTH_TEST_CONNECTION");
    const string testPrefix = "LTTD_Nhom10_VaoSan_AuthCheck_";
    var database = new SqlConnectionStringBuilder(connection).InitialCatalog;
    Check(database.StartsWith(testPrefix, StringComparison.Ordinal), "Chỉ chạy trên database AuthCheck cách ly");
    var baseUrl = new Uri(Env("VAOSAN_AUTH_TEST_URL"));
    Check(baseUrl.IsLoopback, "Địa chỉ kiểm thử phải là loopback");
    var signingKey = new SymmetricSecurityKey(Encoding.UTF8.GetBytes(Env("VAOSAN_AUTH_TEST_KEY")));
    var options = new DbContextOptionsBuilder<VaoSanDbContext>().UseSqlServer(connection).Options;
    await using var db = new VaoSanDbContext(options);
    using var api = new HttpClient { BaseAddress = baseUrl };
    var password = Convert.ToHexString(RandomNumberGenerator.GetBytes(12)) + " ";
    var phonePrefix = "089" + RandomNumberGenerator.GetInt32(10000, 99999);
    string Phone(int id) => phonePrefix + id.ToString("D2");
    var customer = Phone(1);
    var register = new RegisterRequest("   Khách   Kiểm thử  ", " " + customer.Insert(4, "-") + " ", null, password, password);

    var swagger = await api.GetFromJsonAsync<JsonElement>("swagger/v1/swagger.json");
    Check(swagger.GetProperty("paths").TryGetProperty("/api/auth/login/verify-otp", out _), "Swagger");
    await Request("register", new { }, 400, "INVALID_NAME");
    await Request("register", register with { SoDienThoai = "01a" }, 400, "INVALID_PHONE");
    await Request("register", register with { Email = "bad@email" }, 400, "INVALID_EMAIL");
    await Request("register", register with { Email = "test@example." }, 400, "INVALID_EMAIL");
    await Request("register", register with { Email = "test@a..example" }, 400, "INVALID_EMAIL");
    await Request("register", register with { XacNhanMatKhau = "unmatched" }, 400, "PASSWORD_MISMATCH");
    await Request("register", register with { SoDienThoai = "0901000001" }, 409, "PHONE_EXISTS");

    var challenge = Challenge(await Request("register", register, 200));
    Check(!await db.TaiKhoan.AnyAsync(a => a.SoDienThoaiDangNhap == customer), "Không tạo tài khoản trước OTP");
    await Request("login/verify-otp", new VerifyOtpRequest(challenge, "123456"), 400, "OTP_INVALID_CHALLENGE");
    await Request("register/verify-otp", new VerifyOtpRequest(challenge, "999999"), 400, "OTP_INCORRECT");
    await Request("resend-otp", new ChallengeRequest(challenge), 429, "RATE_LIMITED");

    var verifies = await Task.WhenAll(Enumerable.Range(0, 4).Select(_ =>
        Send("register/verify-otp", new VerifyOtpRequest(challenge, "123456"))));
    Check(verifies.Count(reply => reply.Status == 201) == 1 &&
          verifies.Count(reply => reply.Status == 400) == 3, "Chỉ một request đăng ký thành công");
    var saved = await db.TaiKhoan.AsNoTracking().Include(a => a.KhachHang)
        .SingleAsync(a => a.SoDienThoaiDangNhap == customer);
    Check(saved.TrangThai == AuthService.Active && saved.VaiTro == AuthService.Customer &&
          saved.MaTaiKhoan.StartsWith("TK_") && saved.KhachHang is { HoTen: "Khách Kiểm thử", Email: null } profile &&
          profile.MaKH.StartsWith("KH_") && profile.TrangThaiVNeID == "CHUA_LIEN_KET" &&
          saved.MatKhauHash != password, "Transaction tạo tài khoản và hồ sơ theo mặc định SQL");
    await Request("register", register, 409, "PHONE_EXISTS");

    var taken = Phone(2);
    var pending = Challenge(await Request("register", register with { SoDienThoai = taken }, 200));
    await Seed(taken, AuthService.Customer, AuthService.Active);
    await Request("register/verify-otp", new VerifyOtpRequest(pending, "123456"), 409, "PHONE_EXISTS");

    var rollback = Phone(3);
    const string rollbackConstraint = "CK_AuthCheckRollback";
    await db.Database.ExecuteSqlRawAsync("ALTER TABLE dbo.KHACH_HANG ADD CONSTRAINT " + rollbackConstraint +
        " CHECK (HoTen <> N'AuthCheck Rollback')");
    try
    {
        pending = Challenge(await Request("register", register with { HoTen = "AuthCheck Rollback", SoDienThoai = rollback }, 200));
        await Request("register/verify-otp", new VerifyOtpRequest(pending, "123456"), 500, "SERVER_ERROR");
        Check(!await db.TaiKhoan.AnyAsync(a => a.SoDienThoaiDangNhap == rollback) &&
            !await db.KhachHang.AnyAsync(c => c.SoDienThoai == rollback), "Rollback khi hồ sơ lỗi");
    }
    finally
    {
        await db.Database.ExecuteSqlRawAsync("ALTER TABLE dbo.KHACH_HANG DROP CONSTRAINT " + rollbackConstraint);
    }

    var cancelled = Phone(4);
    pending = Challenge(await Request("register", register with { SoDienThoai = cancelled }, 200));
    await Request("cancel-otp", new ChallengeRequest(pending), 200);
    await Request("register/verify-otp", new VerifyOtpRequest(pending, "123456"), 400, "OTP_INVALID_CHALLENGE");
    Check(!await db.TaiKhoan.AnyAsync(a => a.SoDienThoaiDangNhap == cancelled), "Hủy đăng ký không ghi SQL");

    foreach (var status in new[] { "KHOA", "TU_CHOI", "CHO_DUYET" })
    {
        var phone = Phone(status == "KHOA" ? 5 : status == "TU_CHOI" ? 6 : 7);
        await Seed(phone, AuthService.Customer, status);
        await Request("login", new LoginRequest(phone, password), 403, "ACCOUNT_INACTIVE");
    }

    await Request("login", new LoginRequest(customer, password.TrimEnd()), 401, "INVALID_CREDENTIALS");
    await Request("login", new LoginRequest(Phone(8), password), 401, "INVALID_CREDENTIALS");
    await Request("me", null, 401, "UNAUTHORIZED");
    await Request("me", null, 401, "UNAUTHORIZED", "invalid");

    var username = "AuthCheck." + phonePrefix;
    await Seed(null, "QUAN_TRI", AuthService.Active, username);
    await Request("login", new { dinhDanh = username, matKhau = password.TrimEnd() }, 401, "INVALID_CREDENTIALS");
    var usernameChallenge = await Request("login", new { dinhDanh = " " + username + " ", matKhau = password }, 200);
    Check(!usernameChallenge.TryGetProperty("accessToken", out _), "Tên đăng nhập vẫn cần OTP");
    var usernameLogin = await Request("login/verify-otp", new VerifyOtpRequest(Challenge(usernameChallenge), "123456"), 200);
    var usernameToken = usernameLogin.GetProperty("accessToken").GetString()!;
    var userWithoutPhone = await Request("me", null, 200, token: usernameToken);
    Check(userWithoutPhone.GetProperty("soDienThoai").ValueKind == JsonValueKind.Null &&
          userWithoutPhone.GetProperty("vaiTro").GetString() == "QUAN_TRI", "Đăng nhập khi hồ sơ chưa có số");
    await Request("access/QUAN_TRI", null, 200, token: usernameToken);

    var aliasPhone = Phone(9);
    var aliasUsername = "AuthCheck.Alias." + phonePrefix;
    await Seed(aliasPhone, "LE_TAN", AuthService.Active, aliasUsername);
    var aliasChallenge = await Request("login",
        new { dinhDanh = aliasPhone.Insert(4, "-"), matKhau = password }, 200);
    await Request("login", new { dinhDanh = aliasUsername, matKhau = password }, 429, "RATE_LIMITED");
    await Request("login/verify-otp", new VerifyOtpRequest(Challenge(aliasChallenge), "123456"), 200);

    foreach (var (role, index) in AuthService.Roles.Select((role, index) => (role, index)))
    {
        var phone = index == 0 ? customer : Phone(10 + index);
        if (index > 0) await Seed(phone, role, AuthService.Active);
        var beforeOtp = await Request("login", new LoginRequest(phone, password), 200);
        Check(!beforeOtp.TryGetProperty("accessToken", out _), "Chưa cấp JWT khi mới kiểm tra mật khẩu");
        var afterOtp = await Request("login/verify-otp", new VerifyOtpRequest(Challenge(beforeOtp), "123456"), 200);
        var token = afterOtp.GetProperty("accessToken").GetString()!;
        Check(afterOtp.GetProperty("expiresIn").GetInt32() == 7200, "JWT có hiệu lực hai giờ");
        var me = await Request("me", null, 200, token: token);
        Check(me.GetProperty("vaiTro").GetString() == role && !me.TryGetProperty("matKhauHash", out _), "Thông tin tài khoản " + role);
        await Request("access/" + role, null, 200, token: token);
        await Request("access/" + AuthService.Roles[(index + 1) % AuthService.Roles.Count], null, 403, "FORBIDDEN", token);
    }

    var now = DateTime.UtcNow;
    var expired = new JwtSecurityToken("VaoSan.API", "VaoSan.Android",
        [new Claim("sub", saved.MaTaiKhoan), new Claim("role", saved.VaiTro)],
        now.AddMinutes(-2), now.AddMinutes(-1), new SigningCredentials(signingKey, SecurityAlgorithms.HmacSha256));
    await Request("me", null, 401, "UNAUTHORIZED", new JwtSecurityTokenHandler().WriteToken(expired));
    var changed = Phone(15);
    await Seed(changed, "LE_TAN", AuthService.Active);
    var changing = Challenge(await Request("login", new LoginRequest(changed, password), 200));
    await db.TaiKhoan.Where(a => a.SoDienThoaiDangNhap == changed).ExecuteUpdateAsync(set => set.SetProperty(a => a.TrangThai, "KHOA"));
    await Request("login/verify-otp", new VerifyOtpRequest(changing, "123456"), 403, "ACCOUNT_INACTIVE");
    Console.WriteLine("API/SQL: Swagger, validation, trùng số, rollback, đăng ký và đăng nhập, JWT, đủ bốn vai trò, trạng thái và quyền truy cập.");

    async Task Seed(string? phone, string role, string status, string? username = null)
    {
        var account = new TaiKhoan { VaiTro = role, TrangThai = status, SoDienThoaiDangNhap = phone,
            TenDangNhap = username ?? phone!, MatKhauHash = "" };
        account.MatKhauHash = new PasswordHasher<TaiKhoan>().HashPassword(account, password);
        db.TaiKhoan.Add(account);
        await db.SaveChangesAsync();
    }

    async Task<(int Status, JsonElement Payload)> Send(string path, object? body, string? token = null)
    {
        using var request = new HttpRequestMessage(body is null ? HttpMethod.Get : HttpMethod.Post, "api/auth/" + path);
        if (body is not null) request.Content = JsonContent.Create(body);
        if (token is not null) request.Headers.Authorization = new AuthenticationHeaderValue("Bearer", token);
        using var response = await api.SendAsync(request);
        return ((int)response.StatusCode, await response.Content.ReadFromJsonAsync<JsonElement>());
    }

    async Task<JsonElement> Request(string path, object? body, int status, string? code = null, string? token = null)
    {
        var reply = await Send(path, body, token);
        var payload = reply.Payload;
        Check(reply.Status == status, $"{path} trả {reply.Status}, mong đợi {status}");
        Check(payload.GetProperty("success").GetBoolean() == (status < 400), "JSON envelope " + path);
        if (code is not null) Check(payload.GetProperty("code").GetString() == code, "Mã lỗi " + code);
        return payload.GetProperty("data");
    }
}

static string Challenge(JsonElement data) => data.GetProperty("challengeId").GetString()!;
static string Env(string key) => Environment.GetEnvironmentVariable(key) ?? throw new InvalidOperationException($"Thiếu biến {key}.");
static void Check(bool result, string scenario)
{
    if (!result) throw new InvalidOperationException("Kiểm thử thất bại: " + scenario);
}

static void Expect(string code, Action action)
{
    try { action(); }
    catch (AuthError error) when (error.Code == code) { return; }
    throw new InvalidOperationException("Kiểm thử thất bại: cần mã lỗi " + code);
}

sealed class TestClock : TimeProvider
{
    public DateTimeOffset Now { get; set; } = DateTimeOffset.UtcNow;
    public override DateTimeOffset GetUtcNow() => Now;
}

sealed class TestEnvironment(string name) : IWebHostEnvironment
{
    public string EnvironmentName { get; set; } = name;
    public string ApplicationName { get; set; } = "VaoSan.AuthChecks";
    public string WebRootPath { get; set; } = "";
    public string ContentRootPath { get; set; } = "";
    public IFileProvider WebRootFileProvider { get; set; } = new NullFileProvider();
    public IFileProvider ContentRootFileProvider { get; set; } = new NullFileProvider();
}
