namespace VaoSan.API.DTOs;

public sealed class AdminAuditQuery
{
    public string? Keyword { get; init; }
    public string? AccountId { get; init; }
    public string? Role { get; init; }
    public string? Action { get; init; }
    public string? ObjectType { get; init; }
    public DateOnly? FromDate { get; init; }
    public DateOnly? ToDate { get; init; }
    public int Page { get; init; } = 1;
    public int PageSize { get; init; } = 20;
}

public sealed record AdminAuditEntry(string MaNhatKy, string MaTaiKhoan, string NguoiThucHien,
    string TenDangNhap, string VaiTroHienTai, string HanhDong, string DoiTuong, string? LoaiDoiTuong,
    string NoiDung, DateTime ThoiDiem);

public sealed record AdminAuditTarget(string Type, string Id);
public sealed record AdminAuditDetail(AdminAuditEntry Log, AdminAuditTarget? Target);
public sealed record AdminAuditFilters(List<string> Actions, List<string> ObjectTypes);
