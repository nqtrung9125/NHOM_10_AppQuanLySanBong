using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed class AdminEmployeeQuery
{
    public string? Q { get; init; }
    public string? VaiTro { get; init; }
    public string? TrangThaiLamViec { get; init; }
    public int Page { get; init; } = 1;
    public int PageSize { get; init; } = 20;
}

public sealed record AdminEmployee(string MaNV, string HoTen, string? SoDienThoai, string? Email, string ChucVu,
    string TrangThaiLamViec, string MaTaiKhoan, string TenDangNhap, string? SoDienThoaiDangNhap,
    string VaiTro, string TrangThaiTaiKhoan);

public sealed record AdminEmployeeRoleConditions(AdminEmployee NhanVien, string? VaiTroMoi, string? LyDoKhongTheDoi,
    int SoCaDangTruc, int SoCaSapToiDaCongBo, int SoYeuCauDoiCaChoDuyet);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record AdminEmployeeRoleRequest(string VaiTroHienTai, string VaiTroMoi);
