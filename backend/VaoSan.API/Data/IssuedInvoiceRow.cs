namespace VaoSan.API.Data;

internal sealed class IssuedInvoiceRow
{
    public string MaHoaDon { get; set; } = null!;
    public string MaDatSan { get; set; } = null!;
    public string? MaTaiKhoan { get; set; }
    public string HoTen { get; set; } = null!;
    public string TenSan { get; set; } = null!;
    public DateTime BatDauDat { get; set; }
    public DateTime KetThucDat { get; set; }
    public DateTime NgayPhatHanh { get; set; }
    public decimal TienSan { get; set; }
    public decimal TienDichVu { get; set; }
    public decimal TienSanPham { get; set; }
    public decimal TongTien { get; set; }
    public decimal TienCocDaThu { get; set; }
    public decimal TienTatToan { get; set; }
    public string PhuongThuc { get; set; } = null!;
    public string? MaThamChieu { get; set; }
    public string MaThanhToan { get; set; } = null!;
}
