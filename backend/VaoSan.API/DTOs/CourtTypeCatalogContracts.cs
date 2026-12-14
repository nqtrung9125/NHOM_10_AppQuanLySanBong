using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record CourtTypeItem(string MaLoaiSan, string MaMon, string TenMon, string TenLoaiSan, int SoNguoiMoiBen,
    string? KichThuoc, int SoSan, int SoKhungGia);

public sealed record CourtTypeCourt(string MaSan, string TenSan, string TrangThaiVanHanh);
public sealed record CourtTypePrice(string MaGia, string LoaiNgay, TimeSpan GioBatDau, TimeSpan GioKetThuc,
    decimal DonGiaGio, DateOnly HieuLucTu, DateOnly? HieuLucDen);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record CreateCourtTypeRequest(string MaMon, string TenLoaiSan, int SoNguoiMoiBen, string? KichThuoc);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record UpdateCourtTypeRequest(string TenLoaiSan, int SoNguoiMoiBen, string? KichThuoc);
