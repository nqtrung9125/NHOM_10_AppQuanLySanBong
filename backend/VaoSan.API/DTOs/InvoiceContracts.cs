using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record InvoiceLine(string Loai, string MaMatHang, string TenMatHang, string DonViTinh,
    int SoLuong, decimal DonGiaApDung, decimal ThanhTien);

public sealed record IssuedInvoiceSummary(string MaHoaDon, string MaDatSan, string HoTen, string TenSan,
    DateTime BatDauDat, DateTime KetThucDat, DateTime NgayPhatHanh, decimal TongTien,
    decimal TienCocDaThu, decimal TienTatToan);

public sealed record IssuedInvoiceDetail(IssuedInvoiceSummary Invoice, decimal TienSan, decimal TienDichVu,
    decimal TienSanPham, string PhuongThuc, string? MaThamChieu, string MaThanhToan, List<InvoiceLine> Lines);

public sealed record ReceptionInvoiceDraft(string MaHoaDon, string MaDatSan, string HoTen, string TenSan,
    DateTime BatDauDat, DateTime KetThucDat, string TrangThaiPhieu, decimal TienSan, decimal TienDichVu,
    decimal TienSanPham, decimal TongTien, decimal TienCocDaThu, decimal ConPhaiThu,
    ReceptionShiftSlot? CaDangTruc, bool CoTheTatToan, List<InvoiceLine> Lines);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record ReceptionSettleRequest(decimal? TienSan, decimal? TienDichVu, decimal? TienSanPham,
    decimal? TienCocDaThu, decimal? SoTienNhan, string? PhuongThuc, string? MaThamChieu, bool DaNhanTienMat);
