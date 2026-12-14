using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record EmployeeProfile(string MaNV, string HoTen, string? SoDienThoai, string? Email, string? DiaChi,
    string VaiTro, string ChucVu, DateOnly? NgayVaoLam, string TrangThaiLamViec, ReceptionShiftSlot? CaDangTruc);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record EmployeeContactRequest([property: JsonRequired] string? Email, [property: JsonRequired] string? DiaChi);

public sealed record NotificationItem(string MaThongBao, string NoiDung, DateTime ThoiDiemGui, DateTime? ThoiDiemDoc,
    string? LoaiSuKien, string? MaDoiTuong);
