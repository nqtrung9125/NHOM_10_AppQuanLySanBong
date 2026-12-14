using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record AdminPrice(string MaGia, string MaLoaiSan, string MaMon, string TenLoaiSan, string TenMon,
    string LoaiNgay, TimeSpan GioBatDau, TimeSpan GioKetThuc, decimal DonGiaGio, DateOnly HieuLucTu,
    DateOnly? HieuLucDen, string TrangThai, DateOnly HomNay);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record SaveAdminPrice(string MaLoaiSan, string LoaiNgay, [property: JsonRequired] TimeOnly GioBatDau,
    [property: JsonRequired] TimeOnly GioKetThuc,
    [property: JsonRequired] decimal DonGiaGio, [property: JsonRequired] DateOnly HieuLucTu, DateOnly? HieuLucDen);

public sealed record EndAdminPrice(DateOnly HieuLucDen);
public sealed record ReplaceAdminPrice(string MaGia, DateOnly HieuLucTu, decimal DonGiaGio);
public sealed record AdminPricePreview(string MaSan, [property: JsonRequired] DateOnly Ngay,
    [property: JsonRequired] TimeOnly GioBatDau, [property: JsonRequired] TimeOnly GioKetThuc);
public sealed record AdminPriceQuote(string MaSan, decimal TienSan);
