using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed class MatchRequestItem
{
    public string MaYeuCau { get; set; } = null!;
    public string HoTen { get; set; } = null!;
    public string MaMon { get; set; } = null!;
    public string TenMon { get; set; } = null!;
    public DateTime BatDauRanh { get; set; }
    public DateTime KetThucRanh { get; set; }
    public int TrinhDo { get; set; }
    public int SoNguoi { get; set; }
    public string? GhiChu { get; set; }
    public DateTime NgayTao { get; set; }
    public string TrangThai { get; set; } = null!;
    public bool DaHetGio { get; set; }
}

public sealed class MatchProposalItem
{
    public string MaDeXuat { get; set; } = null!;
    public string MaYeuCauA { get; set; } = null!;
    public string MaYeuCauB { get; set; } = null!;
    public string HoTenA { get; set; } = null!;
    public string HoTenB { get; set; } = null!;
    public string TenMon { get; set; } = null!;
    public string MaSan { get; set; } = null!;
    public string TenSan { get; set; } = null!;
    public DateTime BatDau { get; set; }
    public DateTime KetThuc { get; set; }
    public DateTime NgayTao { get; set; }
    public string? GhiChu { get; set; }
    public bool? DongYA { get; set; }
    public bool? DongYB { get; set; }
    public DateTime? PhanHoiLucA { get; set; }
    public DateTime? PhanHoiLucB { get; set; }
    public string TrangThai { get; set; } = null!;
    public string TrangThaiHienThi { get; set; } = null!;
    public string? MaDatSan { get; set; }
    public DateTime? HanGiuCho { get; set; }
    public decimal? TienSanDaChot { get; set; }
    public decimal? TienCocYeuCau { get; set; }
    public decimal? TienSanDuKien { get; set; }
    public decimal? TienCocDuKien { get; set; }
    public string? BenCuaToi { get; set; }
}

public sealed class MatchCourtQuote
{
    public string MaSan { get; set; } = null!;
    public string TenSan { get; set; } = null!;
    public int SucChua { get; set; }
    public decimal TienSan { get; set; }
    public decimal TienCoc { get; set; }
}

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record CreateMatchRequest(string? MaMon, DateTime BatDauRanh, DateTime KetThucRanh,
    int TrinhDo, int SoNguoi, string? GhiChu);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record CreateMatchProposal(string? MaYeuCauA, string? MaYeuCauB, string? MaSan,
    DateTime BatDau, DateTime KetThuc, decimal TienSan, decimal TienCoc, string? GhiChu);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record MatchResponse(bool? DongY);
