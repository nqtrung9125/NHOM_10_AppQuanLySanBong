namespace VaoSan.API.DTOs;

public sealed record CustomerQuoteRequest(string? MaSan, DateOnly? Ngay, TimeOnly? GioBatDau, TimeOnly? GioKetThuc);

public sealed record CustomerHoldRequest(CustomerQuoteRequest? Slot, decimal TienSanDaChot, decimal TienCocYeuCau);

public sealed record CustomerDepositRequest(decimal SoTien, string? PhuongThuc, string? MaThamChieu);

public sealed record CustomerCancelRequest(string? LyDo, string? TenNganHang, string? SoTaiKhoan, string? TenChuTaiKhoan);

public sealed record CustomerRescheduleRequest(string? MaDatSan, DateOnly? NgayMoi, TimeOnly? GioBatDauMoi, TimeOnly? GioKetThucMoi);

public sealed record CustomerPostPassRequest(string? MaDatSan, decimal GiaPass);

public sealed record CustomerPassItem(
    string MaTinPass,
    string MaDatSan,
    string MaKHDang,
    decimal GiaPass,
    DateTime ThoiDiemDang,
    string MaSan,
    string TenSan,
    string MaMon,
    string TenMon,
    DateTime BatDau,
    DateTime KetThuc,
    decimal TienSan,
    decimal TienCocYeuCau
);

public sealed record CustomerBookingItem(
    string MaDatSan,
    string MaSan,
    string TenSan,
    string MaMon,
    string TenMon,
    DateTime BatDau,
    DateTime KetThuc,
    decimal TienSan,
    decimal TienCocYeuCau,
    decimal TienCocDaTra,
    string TrangThai,
    DateTime ThoiDiemTao,
    DateTime? HanGiuCho,
    bool CanCancel,
    string? MaTinPass = null,
    decimal? GiaPass = null,
    string? PassRole = null,
    string? PassCounterparty = null,
    string? TrangThaiHoanCoc = null,
    decimal? TienHoanCoc = null
);
