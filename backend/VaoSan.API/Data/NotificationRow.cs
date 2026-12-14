namespace VaoSan.API.Data;

internal sealed class NotificationRow
{
    public string MaThongBao { get; set; } = null!;
    public string MaTaiKhoanNhan { get; set; } = null!;
    public string NoiDung { get; set; } = null!;
    public DateTime ThoiDiemGui { get; set; }
    public DateTime? ThoiDiemDoc { get; set; }
    public string? LoaiSuKien { get; set; }
    public string? MaDoiTuong { get; set; }
}
