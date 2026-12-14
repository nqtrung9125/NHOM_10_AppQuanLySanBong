using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record ManagementShift(string MaPhanCa, string MaNV, string MaCa, string HoTen, DateOnly NgayLamViec,
    string TenCa, TimeOnly GioBatDau, TimeOnly GioKetThuc, string Quay, DateTime? ThoiDiemCongBo);
public sealed record ManagementWeek(DateOnly HomNay, DateOnly TuNgay, DateOnly DenNgay, DateOnly? TuanTruoc,
    DateOnly? TuanSau, List<DateOnly> CacNgay, List<ManagementShift> PhanCa);
public sealed record ManagementShiftDefinition(string MaCa, string TenCa, TimeOnly GioBatDau, TimeOnly GioKetThuc);
public sealed record ManagementReceptionist(string MaNV, string HoTen);
public sealed record ManagementShiftOptions(List<ManagementShiftDefinition> Ca, List<ManagementReceptionist> NhanVien);
public sealed record ManagementSwap(string MaYeuCau, ReceptionShiftSlot CaHienTai, ReceptionShiftSlot? CaDeXuat,
    string? NguoiGui, string? NhanVienDeXuat, string? NguoiDuyet, string LyDo, DateTime ThoiDiemGui,
    string TrangThai, bool CoTheDuyet);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record ManagementAssignShift(DateOnly NgayLamViec, string MaNV, string MaCa, string Quay);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record ManagementPublishWeek(DateOnly Ngay);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record ManagementSwapDecision(bool? DongY);
