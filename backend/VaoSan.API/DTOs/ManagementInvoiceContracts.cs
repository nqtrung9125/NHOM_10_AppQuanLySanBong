namespace VaoSan.API.DTOs;

public sealed class ManagementInvoiceQuery
{
    public string? Q { get; set; }
    public string? TrangThai { get; set; }
    public DateOnly? TuNgay { get; set; }
    public DateOnly? DenNgay { get; set; }
    public string? MaMon { get; set; }
    public string? MaSan { get; set; }
    public int Page { get; set; } = 1;
    public int PageSize { get; set; } = 20;
}

public sealed class ManagementPaymentQuery
{
    public string? Q { get; set; }
    public string? LoaiThanhToan { get; set; }
    public string? TrangThai { get; set; }
    public int Page { get; set; } = 1;
    public int PageSize { get; set; } = 20;
}

public sealed record ManagementInvoiceSummary(string MaHoaDon, string MaDatSan, string HoTen,
    string MaSan, string TenSan, string TenMon, DateTime NgayLap, DateTime? NgayPhatHanh,
    string TrangThai, decimal? TongTien, string? MaNVLap, string? TenNVLap);

public sealed record ManagementInvoiceDetail(ManagementInvoiceSummary Invoice, ReceptionCustomer Customer,
    DateTime BatDauDat, DateTime KetThucDat, string TrangThaiPhieu, decimal TienSan,
    decimal? TienDichVu, decimal? TienSanPham, decimal TienCocDaThu, decimal TienTatToan,
    decimal TienCocDaHoan, decimal? ConPhaiThu);

public sealed record ManagementPayment(string MaHoaDon, string MaDatSan, ReceptionPayment Payment);
