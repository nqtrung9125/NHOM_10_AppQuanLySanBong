namespace VaoSan.API.Data;

internal sealed class AuditLogRow
{
    public string MaNhatKy { get; set; } = null!;
    public string MaTaiKhoan { get; set; } = null!;
    public string HanhDong { get; set; } = null!;
    public string DoiTuong { get; set; } = null!;
    public string NoiDung { get; set; } = null!;
    public DateTime ThoiDiem { get; set; }
}
