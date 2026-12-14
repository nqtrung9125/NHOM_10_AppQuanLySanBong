using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed class AdminAccountQuery
{
    public string? Q { get; init; }
    public string? VaiTro { get; init; }
    public string? TrangThai { get; init; }
    public int Page { get; init; } = 1;
    public int PageSize { get; init; } = 20;
}
public sealed record AdminAccountItem(string MaTaiKhoan, string? HoTen, string TenDangNhap, string? SoDienThoaiDangNhap,
    string? Email, string VaiTro, string TrangThai);
public sealed record AdminCustomerProfile(string MaKH, string HoTen, string SoDienThoai, string? Email,
    string? DiaChi, string? TrangThaiVNeID);
public sealed record AdminEmployeeProfile(string MaNV, string HoTen, string? SoDienThoai, string? Email,
    string? DiaChi, string ChucVu, DateOnly? NgayVaoLam, string TrangThaiLamViec);
public sealed record AdminAccountDetail(AdminAccountItem TaiKhoan, AdminCustomerProfile? KhachHang,
    AdminEmployeeProfile? NhanVien);
public sealed record AdminAccountSummary(int Tong, int ChoDuyet, int HoatDong, int TuChoi, int Khoa);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record AdminAccountStatusRequest(string TrangThaiHienTai, string TrangThaiMoi);
