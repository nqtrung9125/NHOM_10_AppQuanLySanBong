using System.IdentityModel.Tokens.Jwt;
using System.Text;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Caching.Memory;
using Microsoft.Extensions.Configuration.EnvironmentVariables;
using Microsoft.Extensions.Configuration.Json;
using Microsoft.IdentityModel.Tokens;
using Microsoft.OpenApi.Models;
using VaoSan.API.Data;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

var builder = WebApplication.CreateBuilder(args);
var localConfig = new JsonConfigurationSource
{
    FileProvider = builder.Environment.ContentRootFileProvider,
    Path = "appsettings.Local.json",
    Optional = true,
    ReloadOnChange = true
};
var envSourceIndex = builder.Configuration.Sources.ToList().FindIndex(s => s is EnvironmentVariablesConfigurationSource);
if (envSourceIndex >= 0) builder.Configuration.Sources.Insert(envSourceIndex, localConfig);
else builder.Configuration.Sources.Add(localConfig);
var connection = Required(builder.Configuration.GetConnectionString("VaoSan"), "ConnectionStrings:VaoSan");
var signingBytes = Encoding.UTF8.GetBytes(Required(builder.Configuration["Jwt:SigningKey"], "Jwt:SigningKey"));
if (signingBytes.Length < 32) throw new InvalidOperationException("Jwt:SigningKey cần ít nhất 32 byte ngẫu nhiên.");
var jwt = new JwtSettings(Required(builder.Configuration["Jwt:Issuer"], "Jwt:Issuer"),
    Required(builder.Configuration["Jwt:Audience"], "Jwt:Audience"), new SymmetricSecurityKey(signingBytes));

builder.Services.AddSingleton(jwt);
builder.Services.AddSingleton(TimeProvider.System);
builder.Services.AddSingleton<OtpService>();
builder.Services.AddSingleton<JwtService>();
builder.Services.AddSingleton<IPasswordHasher<TaiKhoan>, PasswordHasher<TaiKhoan>>();
builder.Services.AddScoped<AuthService>();
builder.Services.AddScoped<AdminAccountService>();
builder.Services.AddScoped<AdminEmployeeService>();
builder.Services.AddScoped<SportCatalogService>();
builder.Services.AddScoped<CourtTypeCatalogService>();
builder.Services.AddScoped<AdminCourtService>();
builder.Services.AddScoped<AdminPriceService>();
builder.Services.AddScoped<AdminAuditReadService>();
builder.Services.AddScoped<AdminDashboardService>();
builder.Services.AddScoped<ReceptionService>();
builder.Services.AddScoped<ReceptionLookupService>();
builder.Services.AddScoped<ReceptionHoldService>();
builder.Services.AddScoped<ReceptionUsageService>();
builder.Services.AddScoped<ReceptionChargesService>();
builder.Services.AddScoped<StaffShiftService>();
builder.Services.AddScoped<StaffSwapService>();
builder.Services.AddScoped<InvoiceReadService>();
builder.Services.AddScoped<ReceptionSettlementService>();
builder.Services.AddScoped<MatchmakingService>();
builder.Services.AddScoped<CourtOperationsService>();
builder.Services.AddScoped<ManagementDashboardService>();
builder.Services.AddScoped<CashFlowReportService>();
builder.Services.AddScoped<ManagementRefundService>();
builder.Services.AddScoped<EmployeeProfileService>();
builder.Services.AddScoped<ManagementStaffService>();
builder.Services.AddScoped<NotificationService>();
builder.Services.AddScoped<CustomerBookingService>();
builder.Services.AddScoped<CustomerSocialService>();
builder.Services.AddHostedService<HoldExpiryWorker>();
builder.Services.AddKeyedSingleton<IMemoryCache>("otp", (_, _) =>
    new MemoryCache(new MemoryCacheOptions { SizeLimit = 20_000 }));
builder.Services.AddDbContext<VaoSanDbContext>(options => options.UseSqlServer(connection));
builder.Services.AddControllers();
builder.Services.Configure<ApiBehaviorOptions>(options =>
{
    options.InvalidModelStateResponseFactory = _ => new BadRequestObjectResult(
        new ApiResponse<object>(false, "Dữ liệu yêu cầu không hợp lệ.", Code: "INVALID_REQUEST"));
});

builder.Services.AddAuthentication(JwtBearerDefaults.AuthenticationScheme).AddJwtBearer(options =>
{
    options.MapInboundClaims = false;
    options.IncludeErrorDetails = false;
    options.TokenValidationParameters = new TokenValidationParameters
    {
        ValidateIssuer = true, ValidIssuer = jwt.Issuer,
        ValidateAudience = true, ValidAudience = jwt.Audience,
        ValidateIssuerSigningKey = true, IssuerSigningKey = jwt.SigningKey,
        ValidAlgorithms = [SecurityAlgorithms.HmacSha256],
        ValidateLifetime = true, ClockSkew = TimeSpan.Zero,
        NameClaimType = JwtRegisteredClaimNames.Sub, RoleClaimType = "role"
    };
    options.Events = new JwtBearerEvents
    {
        OnTokenValidated = async context =>
        {
            var id = context.Principal?.FindFirst(JwtRegisteredClaimNames.Sub)?.Value;
            var role = context.Principal?.FindFirst("role")?.Value;
            var version = context.Principal?.FindFirst(JwtService.PasswordVersionClaim)?.Value;
            if (id is null || role is null || version is null)
            {
                context.Fail("Required claims are missing.");
                return;
            }
            try
            {
                var auth = context.HttpContext.RequestServices.GetRequiredService<AuthService>();
                var user = await auth.Me(id, role, version, context.HttpContext.RequestAborted);
                context.HttpContext.Items[typeof(UserResponse)] = user;
            }
            catch (AuthError)
            {
                context.Fail("Account is no longer authorized.");
            }
            catch (OperationCanceledException) when (context.HttpContext.RequestAborted.IsCancellationRequested)
            {
                context.NoResult();
            }
            catch (SqlException) when (context.HttpContext.RequestAborted.IsCancellationRequested)
            {
                context.NoResult();
            }
        }
    };
});
builder.Services.AddAuthorization(options =>
{
    foreach (var role in AuthService.Roles)
        options.AddPolicy(role, policy => policy.RequireAuthenticatedUser().RequireRole(role));
    options.AddPolicy("COURT_OPERATIONS", policy =>
        policy.RequireAuthenticatedUser().RequireRole("LE_TAN", "QUAN_LY", "QUAN_TRI"));
});

if (builder.Environment.IsDevelopment())
{
    builder.Services.AddSwaggerGen(options =>
    {
        options.SwaggerDoc("v1", new OpenApiInfo { Title = "Vào Sân API", Version = "v1" });
        options.AddSecurityDefinition("Bearer", new OpenApiSecurityScheme
        {
            Type = SecuritySchemeType.Http, Scheme = "bearer", BearerFormat = "JWT",
            Description = "Dán JWT nhận được từ login."
        });
        options.OperationFilter<SwaggerAuthorization>();
    });
}

var app = builder.Build();
if (args is ["--reset-test-password", var accountId])
{
    Environment.ExitCode = await TestPasswordReset.Run(app.Services, app.Environment, accountId);
    return;
}

app.Use(async (context, next) =>
{
    try
    {
        await next(context);
    }
    catch (AuthError error) when (!context.Response.HasStarted)
    {
        if (error.RetryAfter is { } seconds) context.Response.Headers.RetryAfter = seconds.ToString();
        await Error(context, error.Status, error.Code, error.Message);
    }
    catch (OperationCanceledException) when (context.RequestAborted.IsCancellationRequested) { }
    catch (SqlException) when (context.RequestAborted.IsCancellationRequested) { }
    catch (Exception error) when (!context.Response.HasStarted)
    {
        var sql = error as SqlException ?? error.InnerException as SqlException;
        app.Logger.LogError(error, "Lỗi xử lý yêu cầu {TraceId} ({ErrorType}, SQL {SqlNumber}): {ErrorMessage}",
            context.TraceIdentifier, error.GetType().Name, sql?.Number, error.Message);
        if (sql?.Number is 1205 or 51309)
            await Error(context, 503, "DATABASE_BUSY", "Cơ sở dữ liệu đang bận. Vui lòng thực hiện lại.");
        else if (sql?.Number is -2 or 2 or 53 or 233 or 258 or 4060 or 10053 or 10054 or 10060 or 11001 or 18456)
            await Error(context, 503, "DATABASE_UNAVAILABLE", "Không thể truy cập cơ sở dữ liệu.");
        else
            await Error(context, 500, "SERVER_ERROR", "Không thể xử lý yêu cầu. Vui lòng thử lại.");
    }
});
app.UseStatusCodePages(async page =>
{
    var context = page.HttpContext;
    var status = context.Response.StatusCode;
    var (code, message) = status switch
    {
        401 => ("UNAUTHORIZED", "Phiên đăng nhập không hợp lệ hoặc đã hết hạn."),
        403 => ("FORBIDDEN", "Tài khoản không có quyền truy cập."),
        404 => ("NOT_FOUND", "Không tìm thấy tài nguyên."),
        _ => ("HTTP_ERROR", "Không thể xử lý yêu cầu.")
    };
    await Error(context, status, code, message);
});
if (app.Environment.IsDevelopment())
{
    app.UseSwagger();
    app.UseSwaggerUI();
}
app.UseAuthentication();
app.UseAuthorization();
if (app.Environment.IsDevelopment())
{
    app.MapGet("/", () => Results.Redirect("/swagger"));
}       
app.MapControllers();
try
{
    await EnsureCustomerSocialSchema(app.Services);
}
catch (SqlException ex)
{
    var dataSource = new SqlConnectionStringBuilder(connection).DataSource;
    Console.Error.WriteLine($"[LỖI KẾT NỐI SQL SERVER] Không kết nối được tới \"{dataSource}\" (Mã lỗi SQL: {ex.Number}).");
    Console.Error.WriteLine(ex.Number switch
    {
        -1 or 2 or 53 or 258 => "-> Kiểm tra: (1) Dịch vụ SQL Server đang chạy; (2) Đúng tên Server trong appsettings.Local.json; (3) Đã bật giao thức TCP/IP trong SQL Server Configuration Manager rồi Restart dịch vụ SQL Server.",
        4060 => "-> Database 'LTTD_Nhom10_VaoSan' chưa tồn tại. Hãy chạy 'powershell -ExecutionPolicy Bypass -File .\\setup-local.ps1' hoặc script SQL trong docs/.",
        18456 => "-> Sai tài khoản/mật khẩu SQL ('sa') hoặc chưa bật Mixed Mode. Khuyên dùng Integrated Security=True (Windows Auth).",
        _ => $"-> Chi tiết: {ex.Message}"
    });
    Environment.ExitCode = 1;
    return;
}
await app.RunAsync();

static async Task EnsureCustomerSocialSchema(IServiceProvider services)
{
    using var scope = services.CreateScope();
    var db = scope.ServiceProvider.GetRequiredService<VaoSanDbContext>();
    await db.Database.ExecuteSqlRawAsync("""
        IF COL_LENGTH(N'dbo.KHACH_HANG', N'TrinhDo') IS NULL
            ALTER TABLE dbo.KHACH_HANG ADD TrinhDo nvarchar(30) NULL CONSTRAINT DF_KhachHang_TrinhDo DEFAULT N'Trung bình';
        """);
    await db.Database.ExecuteSqlRawAsync("""
        UPDATE dbo.KHACH_HANG SET TrinhDo = N'Trung bình' WHERE TrinhDo IS NULL;
        """);
    await db.Database.ExecuteSqlRawAsync("""
        IF OBJECT_ID(N'dbo.TRAN_GHEP', N'U') IS NULL
        BEGIN
            CREATE TABLE dbo.TRAN_GHEP (
                MaTran varchar(20) NOT NULL DEFAULT ('TG_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12)) PRIMARY KEY,
                MaDatSan varchar(20) NULL REFERENCES dbo.PHIEU_DAT_SAN(MaDatSan),
                MaKHChuTran varchar(20) NOT NULL REFERENCES dbo.KHACH_HANG(MaKH),
                MaSan varchar(20) NOT NULL REFERENCES dbo.SAN(MaSan),
                LoaiTran varchar(20) NOT NULL CHECK (LoaiTran IN ('BAT_DOI', 'TIM_BAN_CHOI')),
                TrinhDo nvarchar(30) NOT NULL CHECK (TrinhDo IN (N'Vui vẻ', N'Trung bình', N'Khá', N'Mạnh')),
                SoNguoiHienTai int NOT NULL CHECK (SoNguoiHienTai >= 1),
                SoNguoiToiDa int NOT NULL CHECK (SoNguoiToiDa >= 2),
                TienSan decimal(12,0) NOT NULL CHECK (TienSan >= 0),
                HienThiGanDay bit NOT NULL DEFAULT 1,
                KhoangCachKm decimal(4,1) NOT NULL DEFAULT 1.5,
                BatDau datetime2(0) NOT NULL,
                KetThuc datetime2(0) NOT NULL,
                TrangThai varchar(16) NOT NULL DEFAULT 'DANG_MO' CHECK (TrangThai IN ('DANG_MO', 'DA_DU', 'DA_HUY', 'HOAN_THANH')),
                NgayTao datetime2(0) NOT NULL DEFAULT SYSDATETIME()
            );
        END
        IF OBJECT_ID(N'dbo.THANH_VIEN_TRAN', N'U') IS NULL
        BEGIN
            CREATE TABLE dbo.THANH_VIEN_TRAN (
                MaThanhVien varchar(20) NOT NULL DEFAULT ('TV_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12)) PRIMARY KEY,
                MaTran varchar(20) NOT NULL REFERENCES dbo.TRAN_GHEP(MaTran),
                MaKH varchar(20) NOT NULL REFERENCES dbo.KHACH_HANG(MaKH),
                VaiTro varchar(16) NOT NULL DEFAULT 'THANH_VIEN' CHECK (VaiTro IN ('CHU_TRAN', 'THANH_VIEN')),
                ThoiDiemThamGia datetime2(0) NOT NULL DEFAULT SYSDATETIME(),
                UNIQUE (MaTran, MaKH)
            );
        END
        IF OBJECT_ID(N'dbo.CHIA_TIEN_NHOM', N'U') IS NULL
        BEGIN
            CREATE TABLE dbo.CHIA_TIEN_NHOM (
                MaChiaTien varchar(20) NOT NULL DEFAULT ('CT_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12)) PRIMARY KEY,
                MaDatSan varchar(20) NULL REFERENCES dbo.PHIEU_DAT_SAN(MaDatSan),
                MaKHChuNhom varchar(20) NOT NULL REFERENCES dbo.KHACH_HANG(MaKH),
                TieuDe nvarchar(120) NOT NULL,
                TongTien decimal(12,0) NOT NULL CHECK (TongTien >= 0),
                TongSoNguoi int NOT NULL CHECK (TongSoNguoi >= 1),
                TienMoiNguoi decimal(12,0) NOT NULL CHECK (TienMoiNguoi >= 0),
                LinkThanhToan nvarchar(250) NULL,
                NgayTao datetime2(0) NOT NULL DEFAULT SYSDATETIME()
            );
        END
        IF OBJECT_ID(N'dbo.CHIA_TIEN_THANH_VIEN', N'U') IS NULL
        BEGIN
            CREATE TABLE dbo.CHIA_TIEN_THANH_VIEN (
                MaChiTiet varchar(20) NOT NULL DEFAULT ('CTM_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12)) PRIMARY KEY,
                MaChiaTien varchar(20) NOT NULL REFERENCES dbo.CHIA_TIEN_NHOM(MaChiaTien),
                MaKH varchar(20) NULL REFERENCES dbo.KHACH_HANG(MaKH),
                TenHienThi nvarchar(80) NOT NULL,
                ChuCaiDau nvarchar(4) NOT NULL,
                MauAvatar varchar(16) NOT NULL DEFAULT '#6366F1',
                DaThanhToan bit NOT NULL DEFAULT 0,
                LaBanThan bit NOT NULL DEFAULT 0,
                ThoiDiemThanhToan datetime2(0) NULL,
                LanNhacCuoi datetime2(0) NULL
            );
        END
        """);
    await db.Database.ExecuteSqlRawAsync("""
        DECLARE @DefaultKH varchar(20) = (SELECT TOP 1 MaKH FROM dbo.KHACH_HANG ORDER BY MaKH);
        DECLARE @SanA1 varchar(20) = (SELECT TOP 1 MaSan FROM dbo.SAN WHERE TenSan LIKE N'%A1%' ORDER BY MaSan);
        DECLARE @SanA2 varchar(20) = (SELECT TOP 1 MaSan FROM dbo.SAN WHERE TenSan LIKE N'%A2%' ORDER BY MaSan);
        DECLARE @SanB1 varchar(20) = (SELECT TOP 1 MaSan FROM dbo.SAN WHERE TenSan LIKE N'%B1%' ORDER BY MaSan);
        IF @SanA1 IS NULL SET @SanA1 = (SELECT TOP 1 MaSan FROM dbo.SAN ORDER BY MaSan);
        IF @SanA2 IS NULL SET @SanA2 = @SanA1;
        IF @SanB1 IS NULL SET @SanB1 = @SanA1;

        IF @DefaultKH IS NOT NULL AND @SanA1 IS NOT NULL AND NOT EXISTS (SELECT 1 FROM dbo.TRAN_GHEP)
        BEGIN
            DECLARE @Today date = CAST(SYSDATETIME() AS date);
            INSERT INTO dbo.TRAN_GHEP (MaTran, MaKHChuTran, MaSan, LoaiTran, TrinhDo, SoNguoiHienTai, SoNguoiToiDa, TienSan, HienThiGanDay, KhoangCachKm, BatDau, KetThuc, TrangThai)
            VALUES
                ('TG_SAMPLE_01', @DefaultKH, @SanA2, 'TIM_BAN_CHOI', N'Vui vẻ', 2, 4, 200000, 1, 1.2, DATEADD(HOUR, 18, CAST(@Today AS datetime2(0))), DATEADD(HOUR, 19, CAST(@Today AS datetime2(0))), 'DANG_MO'),
                ('TG_SAMPLE_02', @DefaultKH, @SanB1, 'TIM_BAN_CHOI', N'Trung bình', 2, 4, 192000, 1, 2.8, DATEADD(HOUR, 19, DATEADD(DAY, 1, CAST(@Today AS datetime2(0)))), DATEADD(MINUTE, 90, DATEADD(HOUR, 19, DATEADD(DAY, 1, CAST(@Today AS datetime2(0))))), 'DANG_MO'),
                ('TG_SAMPLE_03', @DefaultKH, @SanA1, 'TIM_BAN_CHOI', N'Khá', 3, 4, 100000, 1, 3.5, DATEADD(HOUR, 20, DATEADD(DAY, 2, CAST(@Today AS datetime2(0)))), DATEADD(HOUR, 21, DATEADD(DAY, 2, CAST(@Today AS datetime2(0)))), 'DANG_MO');
            INSERT INTO dbo.THANH_VIEN_TRAN (MaTran, MaKH, VaiTro)
            VALUES
                ('TG_SAMPLE_01', @DefaultKH, 'CHU_TRAN'),
                ('TG_SAMPLE_02', @DefaultKH, 'CHU_TRAN'),
                ('TG_SAMPLE_03', @DefaultKH, 'CHU_TRAN');
        END

        IF @DefaultKH IS NOT NULL AND NOT EXISTS (SELECT 1 FROM dbo.CHIA_TIEN_NHOM)
        BEGIN
            INSERT INTO dbo.CHIA_TIEN_NHOM (MaChiaTien, MaKHChuNhom, TieuDe, TongTien, TongSoNguoi, TienMoiNguoi, LinkThanhToan)
            VALUES ('CT_SAMPLE_01', @DefaultKH, N'Sân C1 · 15/10 · 17:00 – 19:00', 500000, 10, 50000, N'https://vaosan.app/pay/CT_SAMPLE_01');
        END

        IF @DefaultKH IS NOT NULL
           AND EXISTS (SELECT 1 FROM dbo.CHIA_TIEN_NHOM WHERE MaChiaTien = 'CT_SAMPLE_01')
           AND NOT EXISTS (SELECT 1 FROM dbo.CHIA_TIEN_THANH_VIEN WHERE MaChiaTien = 'CT_SAMPLE_01')
        BEGIN
            INSERT INTO dbo.CHIA_TIEN_THANH_VIEN (MaChiTiet, MaChiaTien, MaKH, TenHienThi, ChuCaiDau, MauAvatar, DaThanhToan, LaBanThan, ThoiDiemThanhToan)
            VALUES
                ('CTM_01', 'CT_SAMPLE_01', @DefaultKH, N'Trung (bạn)', N'T', '#F97316', 1, 1, SYSDATETIME()),
                ('CTM_02', 'CT_SAMPLE_01', NULL, N'Vinh', N'V', '#6366F1', 1, 0, SYSDATETIME()),
                ('CTM_03', 'CT_SAMPLE_01', NULL, N'Vũ', N'V', '#4F46E5', 1, 0, SYSDATETIME()),
                ('CTM_04', 'CT_SAMPLE_01', NULL, N'Khoa', N'K', '#D97706', 1, 0, SYSDATETIME()),
                ('CTM_05', 'CT_SAMPLE_01', NULL, N'Nam', N'N', '#374151', 1, 0, SYSDATETIME()),
                ('CTM_06', 'CT_SAMPLE_01', NULL, N'Minh', N'M', '#0EA5E9', 1, 0, SYSDATETIME()),
                ('CTM_07', 'CT_SAMPLE_01', NULL, N'Huy', N'H', '#10B981', 1, 0, SYSDATETIME()),
                ('CTM_08', 'CT_SAMPLE_01', NULL, N'Long', N'L', '#F43F5E', 0, 0, NULL),
                ('CTM_09', 'CT_SAMPLE_01', NULL, N'Phát', N'P', '#6366F1', 0, 0, NULL),
                ('CTM_10', 'CT_SAMPLE_01', NULL, N'Đạt', N'Đ', '#4F46E5', 0, 0, NULL);
        END

        -- Seed thông báo mẫu cho tài khoản khách hàng chưa có thông báo nào
        INSERT INTO dbo.THONG_BAO (MaThongBao, MaTaiKhoanNhan, NoiDung, ThoiDiemGui, ThoiDiemDoc, LoaiSuKien, MaDoiTuong)
        SELECT 'TB_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12), t.MaTaiKhoan,
               N'Dự báo mưa lớn 80% khung 17:00 – 19:00 hôm nay. Bấm để xem đề xuất dời lịch miễn phí.',
               DATEADD(MINUTE, -2, SYSDATETIME()), NULL, 'THOI_TIET', NULL
        FROM dbo.TAI_KHOAN t
        WHERE t.VaiTro = 'KHACH' AND NOT EXISTS (SELECT 1 FROM dbo.THONG_BAO tb WHERE tb.MaTaiKhoanNhan = t.MaTaiKhoan);

        INSERT INTO dbo.THONG_BAO (MaThongBao, MaTaiKhoanNhan, NoiDung, ThoiDiemGui, ThoiDiemDoc, LoaiSuKien, MaDoiTuong)
        SELECT 'TB_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12), t.MaTaiKhoan,
               N'Bạn đã thanh toán cọc 150.000đ thành công. Xuất trình mã QR khi nhận sân.',
               DATEADD(MINUTE, -5, SYSDATETIME()), NULL, 'DAT_COC_THANH_CONG', NULL
        FROM dbo.TAI_KHOAN t
        WHERE t.VaiTro = 'KHACH' AND (SELECT COUNT(*) FROM dbo.THONG_BAO tb WHERE tb.MaTaiKhoanNhan = t.MaTaiKhoan) < 2;

        INSERT INTO dbo.THONG_BAO (MaThongBao, MaTaiKhoanNhan, NoiDung, ThoiDiemGui, ThoiDiemDoc, LoaiSuKien, MaDoiTuong)
        SELECT 'TB_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12), t.MaTaiKhoan,
               N'Hệ thống đã hoàn tiền cọc về phương thức thanh toán ban đầu.',
               DATEADD(DAY, -1, SYSDATETIME()), DATEADD(HOUR, -20, SYSDATETIME()), 'HOAN_COC_THANH_CONG', NULL
        FROM dbo.TAI_KHOAN t
        WHERE t.VaiTro = 'KHACH' AND (SELECT COUNT(*) FROM dbo.THONG_BAO tb WHERE tb.MaTaiKhoanNhan = t.MaTaiKhoan) < 3;
        """);
}

static string Required(string? value, string name) => !string.IsNullOrWhiteSpace(value)
    ? value : throw new InvalidOperationException($"Thiếu cấu hình {name}.");

static Task Error(HttpContext context, int status, string code, string message)
{
    context.Response.StatusCode = status;
    context.Response.Headers.CacheControl = "no-store";
    return context.Response.WriteAsJsonAsync(new ApiResponse<object>(false, message, Code: code));
}
