namespace VaoSan.API.Data;

internal sealed class ReceptionHoldQuoteRow
{
    public string MaSan { get; set; } = null!;
    public string TenSan { get; set; } = null!;
    public string TenMon { get; set; } = null!;
    public decimal? TienSanDaChot { get; set; }
    public decimal? TienCocYeuCau { get; set; }
}

internal sealed class ReceptionHoldRow
{
    public string MaDatSan { get; set; } = null!;
    public string? MaHoaDon { get; set; }
    public string TrangThai { get; set; } = null!;
    public string HoTen { get; set; } = null!;
    public string TenSan { get; set; } = null!;
    public DateTime BatDauDat { get; set; }
    public DateTime KetThucDat { get; set; }
    public DateTime? HanGiuCho { get; set; }
    public DateTime? ThoiDiemHuy { get; set; }
    public decimal TienSanDaChot { get; set; }
    public decimal TienCocYeuCau { get; set; }
    public bool SanSanSang { get; set; }
    public string? MaThanhToan { get; set; }
    public decimal? SoTien { get; set; }
    public string? PhuongThuc { get; set; }
    public string? MaThamChieu { get; set; }
    public DateTime? ThoiDiem { get; set; }
    public DateTime? ThoiDiemHoanTat { get; set; }
}
