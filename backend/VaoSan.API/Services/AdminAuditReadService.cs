using System.Linq.Expressions;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class AdminAuditReadService(VaoSanDbContext db)
{
    // Các mã pass và phân ca cũ lưu trực tiếp ID thay vì lưu "loại:ID".
    private static readonly Expression<Func<AuditLogRow, AuditObject>> DescribeObject = log =>
        new AuditObject
        {
            Log = log,
            Type = log.DoiTuong.IndexOf(":") > 0
                ? log.DoiTuong.Substring(0, log.DoiTuong.IndexOf(":"))
                : log.HanhDong == "CONG_BO_LICH" ? "PHAN_CA"
                : log.HanhDong == "DANG_PASS_SAN" || log.HanhDong == "RUT_TIN_PASS_SAN" ||
                  log.HanhDong == "NHAN_PASS_SAN" ? "TIN_PASS_SAN"
                : null
        };

    private static readonly Expression<Func<AuditRecord, AdminAuditEntry>> Project = record =>
        new AdminAuditEntry(record.Log.MaNhatKy, record.Log.MaTaiKhoan, record.ActorName,
            record.Login, record.Role, record.Log.HanhDong, record.Log.DoiTuong,
            record.ObjectType, record.Content, record.Log.ThoiDiem);

    public Task<ReceptionPage<AdminAuditEntry>> List(AdminAuditQuery filter, CancellationToken ct)
    {
        var keyword = ReceptionLookupService.SearchTerm(filter.Keyword);
        var accountId = ReadFilter(filter.AccountId, 20);
        var action = ReadFilter(filter.Action, 32);
        var objectType = ReadFilter(filter.ObjectType, 80);
        var role = ReadFilter(filter.Role, 16)?.ToUpperInvariant();
        if (role is not null && !AuthService.Roles.Contains(role))
            throw Invalid("Vai trò không hợp lệ.");
        if (filter.FromDate > filter.ToDate)
            throw Invalid("Từ ngày phải trước hoặc bằng đến ngày.");

        var query = Records();
        if (accountId is not null) query = query.Where(record => record.Log.MaTaiKhoan == accountId);
        if (action is not null) query = query.Where(record => record.Log.HanhDong == action);
        if (objectType is not null) query = query.Where(record => record.ObjectType == objectType);
        if (role is not null) query = query.Where(record => record.Role == role);
        if (filter.FromDate is { } fromDay)
        {
            var from = fromDay.ToDateTime(TimeOnly.MinValue);
            query = query.Where(record => record.Log.ThoiDiem >= from);
        }
        if (filter.ToDate is { } toDay && toDay < DateOnly.MaxValue)
        {
            var until = toDay.AddDays(1).ToDateTime(TimeOnly.MinValue);
            query = query.Where(record => record.Log.ThoiDiem < until);
        }
        if (keyword.Length != 0)
            query = query.Where(record =>
                record.Log.MaNhatKy.ToUpper().Contains(keyword) ||
                record.Log.MaTaiKhoan.ToUpper().Contains(keyword) ||
                record.Login.ToUpper().Contains(keyword) ||
                record.ActorName.ToUpper().Contains(keyword) ||
                record.Log.HanhDong.ToUpper().Contains(keyword) ||
                record.Log.DoiTuong.ToUpper().Contains(keyword) ||
                record.Content.ToUpper().Contains(keyword));

        return ReceptionLookupService.ReadPage(query.OrderByDescending(record => record.Log.ThoiDiem)
            .ThenByDescending(record => record.Log.MaNhatKy).Select(Project), filter.Page, filter.PageSize, ct);
    }

    public async Task<AdminAuditFilters> Filters(CancellationToken ct)
    {
        var logs = db.AuditLogs.AsNoTracking();
        var actions = await logs.Select(log => log.HanhDong).Distinct().OrderBy(action => action).ToListAsync(ct);
        var types = await logs.Select(DescribeObject).Where(row => row.Type != null)
            .Select(row => row.Type!).Distinct().OrderBy(type => type).ToListAsync(ct);
        return new(actions, types);
    }

    public async Task<AdminAuditDetail> Detail(string id, CancellationToken ct)
    {
        var code = ReadFilter(id, 20) ?? throw Invalid("Mã nhật ký không hợp lệ.");
        var entry = await Records().Where(record => record.Log.MaNhatKy == code)
            .Select(Project).SingleOrDefaultAsync(ct)
            ?? throw new AuthError(404, "AUDIT_LOG_NOT_FOUND", "Không tìm thấy nhật ký.");
        return new(entry, await ResolveTarget(entry.DoiTuong, ct));
    }

    private IQueryable<AuditRecord> Records() =>
        from item in db.AuditLogs.AsNoTracking().Select(DescribeObject)
        join account in db.TaiKhoan.AsNoTracking() on item.Log.MaTaiKhoan equals account.MaTaiKhoan
        let isBankJson = VaoSanDbContext.IsJson(item.Log.NoiDung) == 1 && item.Log.NoiDung.Trim().StartsWith("{")
        select new AuditRecord
        {
            Log = item.Log,
            Login = account.TenDangNhap,
            Role = account.VaiTro,
            ActorName = account.VaiTro == AuthService.Customer
                ? (account.KhachHang!.HoTen ?? account.NhanVien!.HoTen ?? account.TenDangNhap)
                : (account.NhanVien!.HoTen ?? account.KhachHang!.HoTen ?? account.TenDangNhap),
            ObjectType = item.Type,
            // Dữ liệu chuyển đổi cũ chứa tài khoản ngân hàng. Che trước cả tìm kiếm lẫn trả DTO.
            Content = item.Log.HanhDong == "CHUYEN_HOAN_COC"
                ? isBankJson
                    ? VaoSanDbContext.JsonModify(VaoSanDbContext.JsonModify(VaoSanDbContext.JsonModify(
                            VaoSanDbContext.JsonModify(
                                isBankJson ? item.Log.NoiDung : "{}",
                                "$.SoTaiKhoan", "[đã che]"),
                            "$.TenChuTaiKhoan", "[đã che]"),
                        "$.TenNganHang", "[đã che]"),
                        "$.MaThamChieuHoan", "[đã che]")
                    : "Nội dung hoàn cọc cũ đã được che để bảo vệ thông tin thanh toán."
                : item.Log.NoiDung
        };

    private async Task<AdminAuditTarget?> ResolveTarget(string target, CancellationToken ct)
    {
        var delimiter = target.IndexOf(':');
        if (delimiter <= 0) return null;

        var type = target[..delimiter];
        var id = target[(delimiter + 1)..];
        if (id.Length is < 1 or > 20 || id.Any(c => !char.IsAsciiLetterOrDigit(c) && c is not ('_' or '-')))
            return null;

        var exists = type switch
        {
            "TAI_KHOAN" => await db.TaiKhoan.AnyAsync(account => account.MaTaiKhoan == id, ct),
            "NHAN_VIEN" => await db.NhanVien.AnyAsync(employee => employee.MaNV == id, ct),
            "SAN" => await db.Sans.AnyAsync(court => court.MaSan == id, ct),
            _ => false
        };
        return exists ? new(type, id) : null;
    }

    private static string? ReadFilter(string? value, int max)
    {
        var term = value?.Trim();
        if (string.IsNullOrEmpty(term)) return null;
        return term.Length <= max ? term : throw Invalid($"Bộ lọc dài tối đa {max} ký tự.");
    }

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);

    private sealed class AuditObject
    {
        public AuditLogRow Log { get; init; } = null!;
        public string? Type { get; init; }
    }

    private sealed class AuditRecord
    {
        public AuditLogRow Log { get; init; } = null!;
        public string Login { get; init; } = null!;
        public string Role { get; init; } = null!;
        public string ActorName { get; init; } = null!;
        public string? ObjectType { get; init; }
        public string Content { get; init; } = null!;
    }
}
