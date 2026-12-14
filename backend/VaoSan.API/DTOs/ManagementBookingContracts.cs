namespace VaoSan.API.DTOs;

public sealed class ManagementBookingQuery
{
    public string? Q { get; set; }
    public DateOnly? Ngay { get; set; }
    public string? MaMon { get; set; }
    public string? MaSan { get; set; }
    public string? TrangThai { get; set; }
    public bool? DangPass { get; set; }
    public int Page { get; set; } = 1;
    public int PageSize { get; set; } = 20;
}

public sealed record ManagementBookingList(DateOnly? Ngay, ReceptionPage<ManagementBookingMatch> Phieu);
public sealed record ManagementBookingMatch(ReceptionBookingMatch Booking, bool DangPass);

public sealed record ManagementBookingDetail(
    ReceptionBookingMatch Booking, ReceptionCustomer Customer, string MaMon, string MaLoaiSan, string TenLoaiSan,
    DateTime? HanGiuCho, DateTime? GioNhanSanThucTe, DateTime? GioTraSanThucTe,
    ReceptionEmployee? NhanVienLap, ReceptionEmployee? NhanVienNhanSan, DateTime? ThoiDiemHuy, string? LyDoHuy,
    decimal TienSanDaChot, decimal TienCocYeuCau, decimal TienCocDaThu,
    decimal TienDaTatToan, decimal TienCocDaHoan, decimal ConPhaiThu, ReceptionInvoice? Invoice,
    bool DangPass, List<ManagementPassEvent> LichSuPass);

public sealed record ManagementPassEvent(string MaTinPass, string TrangThai, string MaKHDang, string TenNguoiDang,
    string? MaKHNhan, string? TenNguoiNhan, decimal GiaPass, DateTime ThoiDiemDang, DateTime? ThoiDiemDong);

public sealed record ManagementBookingInvoice(ReceptionInvoice Invoice, List<InvoiceLine> Lines);
