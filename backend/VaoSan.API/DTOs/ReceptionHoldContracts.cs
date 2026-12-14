namespace VaoSan.API.DTOs;

public sealed record ReceptionQuoteRequest(string? MaKH, string? MaSan, DateOnly? Ngay,
    TimeOnly? GioBatDau, TimeOnly? GioKetThuc);
public sealed record ReceptionHoldRequest(ReceptionQuoteRequest? Slot, decimal TienSanDaChot, decimal TienCocYeuCau);
public sealed record ReceptionDepositRequest(decimal SoTien, string? PhuongThuc, string? MaThamChieu, bool DaNhanTienMat);
public sealed record ReceptionCancelRequest(string? LyDo, bool DaXacNhanHuyPhieuDaCoc);
public sealed record ReceptionHoldQuote(string MaSan, string TenSan, string TenMon,
    decimal TienSanDaChot, decimal TienCocYeuCau);
public sealed record ReceptionHoldStatus(ReceptionClock Clock, string MaDatSan, string MaHoaDon, string TrangThai,
    string HoTen, string TenSan, long BatDauDat, long KetThucDat, long? HanGiuCho,
    decimal TienSanDaChot, decimal TienCocYeuCau, bool CoTheThuCocTienMat, bool CoTheHuy,
    bool DuDieuKienYeuCauHoanCoc, ReceptionPayment? GiaoDichCoc);
