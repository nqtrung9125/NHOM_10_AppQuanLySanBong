namespace VaoSan.API.DTOs;

public sealed record ReceptionPage<T>(List<T> Items, int Page, int PageSize, bool HasMore);
public sealed record ReceptionBookingMatch(
    string MaDatSan, string MaSan, string TenSan, string TenMon, string HoTen, string SoDienThoai,
    DateTime NgayLap, DateTime BatDauDat, DateTime KetThucDat, string TrangThai);
public sealed record ReceptionCustomer(string MaKH, string HoTen, string SoDienThoai);
public sealed record ReceptionEmployee(string MaNV, string HoTen);
public sealed record ReceptionInvoice(
    string MaHoaDon, string TrangThai, DateTime NgayLap, DateTime? NgayPhatHanh,
    decimal? TienSan, decimal? TienDichVu, decimal? TienSanPham, decimal? TongTien);
public sealed record ReceptionPayment(
    string MaThanhToan, string LoaiThanhToan, string PhuongThuc, string TrangThai, decimal SoTien,
    DateTime ThoiDiem, DateTime? ThoiDiemHoanTat, string? MaThamChieu, string? MaThanhToanGoc);
public sealed record ReceptionBookingDetail(
    ReceptionBookingMatch Booking, ReceptionCustomer Customer, string NguonDat,
    DateTime? HanGiuCho, DateTime? GioNhanSanThucTe, DateTime? GioTraSanThucTe,
    ReceptionEmployee? NhanVienLap, ReceptionEmployee? NhanVienNhanSan,
    decimal TienSanDaChot, decimal TienCocYeuCau, decimal TienCocDaThu,
    decimal TienDaTatToan, decimal TienCocDaHoan, decimal ConPhaiThu, ReceptionInvoice? Invoice,
    List<string> ThaoTacNghiepVu, ReceptionClock Clock, string? LyDoChuaGiaoSan = null);
