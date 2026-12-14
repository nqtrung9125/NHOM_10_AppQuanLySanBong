namespace VaoSan.API.DTOs;

public sealed record ReceptionClock(long ServerNow, int UtcOffsetMinutes, int EndingSoonMinutes, int UpcomingMinutes);
public sealed record ReceptionSport(string MaMon, string TenMon);
public sealed record ReceptionBooking(
    string MaDatSan, string MaSan, string TenSan, string MaMon, string TenMon, string HoTen, string TrangThai,
    long BatDauDat, long KetThucDat, long? HanGiuCho, long? GioNhanSanThucTe, long? GioTraSanThucTe);
public sealed record ReceptionCourt(
    string MaSan, string TenSan, string MaMon, string TenMon, string TrangThaiVanHanh, string TrangThaiSuDung,
    string TinhTrangLich, string MaLoaiSan, string TenLoaiSan, int SoNguoiMoiBen);
public sealed record ReceptionTotals(
    int TongSoSan, int DangSuDung, int ConTrong, int SapHetGio, int QuaGio, int SapNhanSan, int BaoTriTamDong);
public sealed record ReceptionDashboard(
    ReceptionClock Clock, ReceptionTotals Totals, List<ReceptionCourt> Courts,
    List<ReceptionBooking> ActiveBookings, List<ReceptionBooking> UpcomingBookings);
public sealed record ReceptionSchedule(
    ReceptionClock Clock, DateOnly Ngay, List<ReceptionSport> Sports, List<ReceptionBooking> Bookings);
public sealed record ReceptionList<T>(ReceptionClock Clock, List<T> Items);
