namespace VaoSan.API.DTOs;

public sealed class ManagementRefundQuery
{
    public string? Q { get; set; }
    public string? TrangThai { get; set; }
    public DateOnly? TuNgay { get; set; }
    public DateOnly? DenNgay { get; set; }
    public int Page { get; set; } = 1;
    public int PageSize { get; set; } = 20;
}

public sealed record ManagementRefundItem(
    string MaThanhToan, string MaDatSan, string MaHoaDon, string HoTen, string TenSan,
    DateTime BatDauDat, DateTime KetThucDat, DateTime? ThoiDiemHuy, string? LyDoHuy,
    DateTime ThoiDiem, decimal TienCocDaThu, decimal? SoTienDeNghi, decimal? SoTienDuyet,
    string TrangThai, string? MaNVDuyet, string? TenNVDuyet);

public sealed record ManagementRefundDetail(ManagementRefundItem YeuCau, string MaThanhToanGoc,
    string LyDo, string TenNganHang, string SoTaiKhoan, string TenChuTaiKhoan,
    decimal SoTienCoTheHoan, bool DuDieuKien, bool CoThongTinNhanTien,
    string? MaThamChieu, DateTime? ThoiDiemHoanTat);

public sealed record ApproveRefundRequest(decimal? SoTienDuyet);
public sealed record ConfirmRefundRequest(decimal SoTien, string? MaThamChieu, bool DaHoanTien);
