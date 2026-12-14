using System.Net.Mail;
using System.Security.Cryptography;
using System.Text;
using System.Text.RegularExpressions;
using Microsoft.AspNetCore.Identity;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class AuthService(VaoSanDbContext db, IPasswordHasher<TaiKhoan> hasher, OtpService otp,
    JwtService jwt, IWebHostEnvironment environment)
{
    public const string Customer = "KHACH";
    public const string Active = "HOAT_DONG";
    public static readonly IReadOnlyList<string> Roles = [Customer, "LE_TAN", "QUAN_LY", "QUAN_TRI"];
    private static readonly TaiKhoan Dummy = new() { VaiTro = Customer, TenDangNhap = "", MatKhauHash = "" };
    private static readonly string DummyHash = new PasswordHasher<TaiKhoan>().HashPassword(Dummy, Guid.NewGuid().ToString());
    private static readonly Regex Spaces = new(@"\s+");
    private static readonly Regex EmailDomain = new(
        @"\A(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\z");

    public async Task<RegistrationResponse> Register(RegisterRequest request, string ip, CancellationToken ct)
    {
        var name = Spaces.Replace(request.HoTen?.Trim() ?? "", " ");
        if (name.Length is < 1 or > 80) throw Invalid("INVALID_NAME", "Họ tên phải có từ 1 đến 80 ký tự.");
        var phone = Phone(request.SoDienThoai);
        var email = NormalizeEmail(request.Email);
        if (request.MatKhau is not { Length: >= 8 and <= 64 })
            throw Invalid("INVALID_PASSWORD", "Mật khẩu phải có từ 8 đến 64 ký tự.");
        if (request.MatKhau != request.XacNhanMatKhau)
            throw Invalid("PASSWORD_MISMATCH", "Mật khẩu xác nhận không khớp.");

        otp.CountStart(phone, ip);
        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var resource = "VaoSan:phone:" + phone;
        await db.Database.ExecuteSqlInterpolatedAsync($"""
            DECLARE @result int;
            EXEC @result = sys.sp_getapplock @Resource = {resource}, @LockMode = 'Exclusive',
                @LockOwner = 'Transaction', @LockTimeout = 10000;
            IF @result < 0 THROW 51309, 'Phone lock unavailable.', 1;
            """, ct);
        if (await PhoneExists(phone, ct))
            throw new AuthError(409, "PHONE_EXISTS", "Số điện thoại đã được sử dụng.");

        var customer = new KhachHang { HoTen = name, SoDienThoai = phone, Email = email };
        var account = new TaiKhoan
        {
            VaiTro = Customer, TrangThai = Active, TenDangNhap = phone,
            SoDienThoaiDangNhap = phone, MatKhauHash = hasher.HashPassword(Dummy, request.MatKhau), KhachHang = customer
        };
        db.TaiKhoan.Add(account);
        try
        {
            await db.SaveChangesAsync(ct);
            await transaction.CommitAsync(ct);
        }
        catch (DbUpdateException exception) when (exception.InnerException is SqlException { Number: 2601 or 2627 })
        {
            throw new AuthError(409, "PHONE_EXISTS", "Số điện thoại đã được sử dụng.");
        }
        return new RegistrationResponse(account.MaTaiKhoan, customer.MaKH);
    }

    public async Task<LoginResponse> Login(LoginRequest request, string ip, CancellationToken ct)
    {
        var phone = Phone(request.SoDienThoai);
        if (request.MatKhau is not { Length: > 0 and <= 64 })
            throw Invalid("INVALID_PASSWORD", "Nhập mật khẩu tối đa 64 ký tự.");

        otp.CountStart(phone, ip);
        var account = await db.TaiKhoan.AsNoTracking().Include(a => a.KhachHang).Include(a => a.NhanVien)
            .SingleOrDefaultAsync(a => a.SoDienThoaiDangNhap == phone, ct);
        if (account is not null) otp.CountAccountAttempt(account.MaTaiKhoan);
        if (!PasswordMatches(account, request.MatKhau) || account is null)
            throw new AuthError(401, "INVALID_CREDENTIALS", "Số điện thoại hoặc mật khẩu không đúng.");
        CheckActive(account);
        return jwt.Issue(User(account), account.MatKhauHash, account.PhienBaoMat);
    }

    public async Task<UserResponse> Me(string id, string role, string version, CancellationToken ct) =>
        User(await SessionAccount(id, role, version, ct));

    internal async Task<string> RequireActiveManager(string account, CancellationToken ct) =>
        await db.Database.SqlQuery<string>($"""
            SELECT n.MaNV AS [Value]
            FROM dbo.NHAN_VIEN n WITH (HOLDLOCK)
            JOIN dbo.TAI_KHOAN t WITH (HOLDLOCK) ON t.MaTaiKhoan = n.MaTaiKhoan
            WHERE t.MaTaiKhoan = CONVERT(varchar(20), {account}) AND t.VaiTro = 'QUAN_LY'
              AND t.TrangThai = 'HOAT_DONG' AND n.TrangThaiLamViec = 'DANG_LAM'
            """).SingleOrDefaultAsync(ct)
        ?? throw new AuthError(403, "EMPLOYEE_INACTIVE", "Tài khoản quản lý hiện không có hồ sơ nhân viên đang làm việc.");

    public async Task ChangePassword(string id, string role, string version, ChangePasswordRequest request, CancellationToken ct)
    {
        if (request.MatKhauCu is not { Length: > 0 and <= 64 })
            throw Invalid("INVALID_PASSWORD", "Nhập mật khẩu hiện tại tối đa 64 ký tự.");
        if (request.MatKhauMoi is not { Length: >= 8 and <= 64 })
            throw Invalid("INVALID_PASSWORD", "Mật khẩu mới phải có từ 8 đến 64 ký tự.");
        if (request.MatKhauMoi != request.XacNhanMatKhau)
            throw Invalid("PASSWORD_MISMATCH", "Mật khẩu xác nhận không khớp.");
        if (request.MatKhauCu == request.MatKhauMoi)
            throw Invalid("PASSWORD_UNCHANGED", "Mật khẩu mới phải khác mật khẩu hiện tại.");

        var account = await SessionAccount(id, role, version, ct);
        otp.CountAccountAttempt(id);
        if (!PasswordMatches(account, request.MatKhauCu))
            throw Invalid("CURRENT_PASSWORD_INCORRECT", "Mật khẩu hiện tại không đúng.");

        var hash = hasher.HashPassword(account, request.MatKhauMoi);
        try
        {
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                EXEC dbo.proc_DoiMatKhau @MaTaiKhoan={id}, @HashDangLuu={account.MatKhauHash}, @HashMoi={hash}
                """, ct);
        }
        catch (SqlException e) when (e.Number == 51308)
        {
            throw SessionInvalid();
        }
    }

    private async Task<TaiKhoan> SessionAccount(string id, string role, string version, CancellationToken ct)
    {
        var account = await FindAccount(id, ct);
        if (account is null || account.VaiTro != role || !jwt.MatchesPasswordVersion(id, account.MatKhauHash, account.PhienBaoMat, version))
            throw SessionInvalid();
        CheckActive(account);
        return account;
    }

    internal static string? NormalizeEmail(string? input)
    {
        var email = input?.Trim();
        if (string.IsNullOrEmpty(email)) return null;
        if (email.Length > 100 || email.Any(char.IsWhiteSpace) ||
            !MailAddress.TryCreate(email, out var parsed) || parsed.Address != email || !EmailDomain.IsMatch(parsed.Host))
            throw Invalid("INVALID_EMAIL", "Email không hợp lệ hoặc dài quá 100 ký tự.");
        return email;
    }

    private static AuthError SessionInvalid() => new(401, "SESSION_INVALID", "Phiên đăng nhập không còn hiệu lực.");

    private bool PasswordMatches(TaiKhoan? account, string password)
    {
        if (account?.MatKhauHash is { Length: > 0 } stored)
        {
            var isSha256Hex = stored.Length == 64 && stored.All(Uri.IsHexDigit);
            if (environment.IsDevelopment() && (isSha256Hex || IsLocalPlaintext(stored)))
            {
                hasher.VerifyHashedPassword(Dummy, DummyHash, password);
                var supplied = Encoding.UTF8.GetBytes(password);
                return isSha256Hex
                    ? CryptographicOperations.FixedTimeEquals(SHA256.HashData(supplied), Convert.FromHexString(stored))
                    : CryptographicOperations.FixedTimeEquals(supplied, Encoding.UTF8.GetBytes(stored));
            }

            if (!isSha256Hex)
            {
                try { return hasher.VerifyHashedPassword(account, stored, password) != PasswordVerificationResult.Failed; }
                catch (FormatException) { /* Dữ liệu ngoài định dạng PasswordHasher. */ }
            }
        }
        hasher.VerifyHashedPassword(Dummy, DummyHash, password);
        return false;
    }

    // Chuỗi Base64 của PasswordHasher hợp lệ có ít nhất 60 ký tự.
    private static bool IsLocalPlaintext(string stored) =>
        stored.Length is >= 8 and < 60 && stored[0] is not ('$' or '{') &&
        !(stored.Length is 32 or 40 && stored.All(Uri.IsHexDigit));

    private Task<TaiKhoan?> FindAccount(string id, CancellationToken ct) =>
        db.TaiKhoan.AsNoTracking().Include(a => a.KhachHang).Include(a => a.NhanVien)
            .SingleOrDefaultAsync(a => a.MaTaiKhoan == id, ct);

    private async Task<bool> PhoneExists(string phone, CancellationToken ct) =>
        await db.TaiKhoan.AnyAsync(a => a.SoDienThoaiDangNhap == phone || a.TenDangNhap == phone, ct) ||
        await db.KhachHang.AnyAsync(c => c.SoDienThoai == phone, ct) ||
        await db.NhanVien.AnyAsync(e => e.SoDienThoai == phone, ct);

    private static void CheckActive(TaiKhoan account)
    {
        if (account.TrangThai != Active || !Roles.Contains(account.VaiTro))
            throw new AuthError(403, "ACCOUNT_INACTIVE", "Tài khoản hiện không được phép đăng nhập.");
    }

    private static UserResponse User(TaiKhoan account)
    {
        var customer = account.VaiTro == Customer ? account.KhachHang : null;
        var employee = account.VaiTro == Customer ? null : account.NhanVien;
        return new UserResponse(account.MaTaiKhoan, customer?.HoTen ?? employee?.HoTen ?? account.TenDangNhap,
            account.SoDienThoaiDangNhap, account.VaiTro, account.TrangThai, customer?.Email ?? employee?.Email,
            customer?.MaKH ?? employee?.MaNV, customer?.TrangThaiVNeID);
    }

    private static string Phone(string? input) => NormalizePhone(input) ??
        throw Invalid("INVALID_PHONE", "Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0.");

    private static string? NormalizePhone(string? input)
    {
        var phone = Spaces.Replace(input ?? "", "").Replace("-", "").Replace(".", "");
        if (phone.Length != 10 || phone[0] != '0' || phone.Any(c => c is < '0' or > '9'))
            return null;
        return phone;
    }

    private static AuthError Invalid(string code, string message) => new(400, code, message);
}
