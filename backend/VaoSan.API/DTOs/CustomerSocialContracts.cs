namespace VaoSan.API.DTOs;

public sealed record CourtPriceTierDto(
    string LoaiNgay,
    string Label,
    TimeSpan GioBatDau,
    TimeSpan GioKetThuc,
    decimal DonGiaGio);

public sealed record CourtDetailDto(
    string MaSan,
    string TenSan,
    string MaMon,
    string TenMon,
    string TenLoaiSan,
    int SoNguoiToiDa,
    string? DiaChi,
    string? MoTa,
    string TrangThaiVanHanh,
    List<CourtPriceTierDto> BangGia,
    string MaLoaiSan,
    int SoNguoiMoiBen,
    string? KichThuoc);

public sealed record CourtAvailabilityDto(
    string MaSan,
    string Ngay,
    List<int> BookedHours,
    bool AcceptsBooking);

public sealed record CustomerProfileDto(
    string MaTaiKhoan,
    string MaKH,
    string HoTen,
    string SoDienThoai,
    string? Email,
    string? DiaChi,
    string? SoCCCDMasked,
    string TrangThaiVNeID,
    string TrinhDo,
    int TotalBookings,
    int UpcomingBookings,
    int MatchedCount,
    int UnreadNotifications);

public sealed record UpdateCustomerProfileRequest(
    string? HoTen,
    string? Email,
    string? DiaChi,
    string? SoCCCD,
    string? TrinhDo);

public sealed record OpenMatchItemDto(
    string MaTran,
    string? MaDatSan,
    string MaSan,
    string TenSan,
    string MaMon,
    string TenMon,
    string LoaiTran,
    string TrinhDo,
    int SoNguoiHienTai,
    int SoNguoiToiDa,
    decimal TienSan,
    decimal TienMoiNguoi,
    bool HienThiGanDay,
    decimal KhoangCachKm,
    DateTime BatDau,
    DateTime KetThuc,
    string TrangThai,
    bool DaThamGia,
    bool LaChuTran);

public sealed record CreateOpenMatchRequest(
    string? MaDatSan,
    string? MaSan,
    string? LoaiTran,
    int SoNguoiCanThem,
    string? TrinhDo,
    bool HienThiGanDay);

public sealed record SplitBillMemberDto(
    string MaChiTiet,
    string TenHienThi,
    string ChuCaiDau,
    string MauAvatar,
    bool DaThanhToan,
    bool LaBanThan,
    DateTime? ThoiDiemThanhToan,
    DateTime? LanNhacCuoi);

public sealed record SplitBillDto(
    string MaChiaTien,
    string? MaDatSan,
    string TieuDe,
    decimal TongTien,
    int TongSoNguoi,
    decimal TienMoiNguoi,
    decimal DaThu,
    int SoNguoiDaTra,
    string? LinkThanhToan,
    List<SplitBillMemberDto> ThanhViens);
