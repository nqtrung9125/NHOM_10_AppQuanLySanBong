using System.ComponentModel.DataAnnotations.Schema;

namespace VaoSan.API.Data;

// Kết quả chỉ đọc từ HOA_DON, THANH_TOAN và hàm tính chi phí BC4.
internal sealed class ReceptionInvoiceRow
{
    [Column(TypeName = "varchar(20)")] public string MaHoaDon { get; set; } = null!;
    [Column(TypeName = "varchar(20)")] public string MaDatSan { get; set; } = null!;
    [Column(TypeName = "varchar(20)")] public string? MaNVLap { get; set; }
    public string TrangThai { get; set; } = null!;
    public DateTime NgayLap { get; set; }
    public DateTime? NgayPhatHanh { get; set; }
    public decimal? TienSan { get; set; }
    public decimal? TienDichVu { get; set; }
    public decimal? TienSanPham { get; set; }
    public decimal? TongTien { get; set; }
    public decimal TienCocDaThu { get; set; }
    public decimal TienDaTatToan { get; set; }
    public decimal TienCocDaHoan { get; set; }
}

internal sealed class ReceptionPaymentRow
{
    public string MaThanhToan { get; set; } = null!;
    [Column(TypeName = "varchar(20)")] public string MaHoaDon { get; set; } = null!;
    [Column(TypeName = "varchar(20)")] public string MaDatSan { get; set; } = null!;
    public string LoaiThanhToan { get; set; } = null!;
    public string PhuongThuc { get; set; } = null!;
    public string TrangThai { get; set; } = null!;
    public decimal SoTien { get; set; }
    public DateTime ThoiDiem { get; set; }
    public DateTime? ThoiDiemHoanTat { get; set; }
    public string? MaThamChieu { get; set; }
    public string? MaThanhToanGoc { get; set; }
}
