using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record ReceptionShiftSlot(string MaPhanCa, DateOnly NgayLamViec, string TenCa,
    TimeOnly GioBatDau, TimeOnly GioKetThuc, string Quay);

public sealed record ReceptionShift(ReceptionShiftSlot Ca, DateTime ThoiDiemCongBo,
    long BatDau, long KetThuc, bool DangChoDoi);

public sealed record ReceptionShiftDay(DateOnly Ngay, List<ReceptionShift> Ca);
public sealed record ReceptionShiftSchedule(ReceptionClock Clock, DateOnly NgayHienTai,
    DateOnly? TuanTruoc, DateOnly? TuanSau, List<ReceptionShiftDay> Days, ReceptionShift? CaDangTruc,
    long? MocCapNhatCa = null);
public sealed record ReceptionCurrentShift(ReceptionClock Clock, ReceptionShift? CaDangTruc);
public sealed record ReceptionSwapOptions(ReceptionShiftSlot CaHienTai, ReceptionPage<ReceptionShiftSlot> Options);
[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record ReceptionSwapRequest(string? MaPhanCaHienTai, string? MaPhanCaDeXuat, string? LyDo);
public sealed record ReceptionSwapDetail(string MaYeuCau, ReceptionShiftSlot CaHienTai, ReceptionShiftSlot CaDeXuat,
    string LyDo, DateTime ThoiDiemGui, string TrangThai, string? TenNguoiDuyet);
