using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record AdminCourt(string MaSan, string MaLoaiSan, string MaMon, string TenSan, string? DiaChi,
    string? MoTa, string TrangThaiVanHanh, bool DaCoLichSuDat);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record SaveAdminCourt(string MaMon, string MaLoaiSan, string TenSan, string? DiaChi, string? MoTa);
