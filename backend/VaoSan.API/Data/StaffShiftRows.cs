namespace VaoSan.API.Data;

internal sealed class StaffShiftRow
{
    public string MaPhanCa { get; set; } = null!;
    public string MaNV { get; set; } = null!;
    public string MaCa { get; set; } = null!;
    public DateOnly NgayLamViec { get; set; }
    public string TenCa { get; set; } = null!;
    public TimeOnly GioBatDau { get; set; }
    public TimeOnly GioKetThuc { get; set; }
    public string Quay { get; set; } = null!;
    public DateTime? ThoiDiemCongBo { get; set; }
}

internal sealed class StaffSwapRequest
{
    public string MaYeuCau { get; set; } = null!;
    public required string MaPhanCaHienTai { get; set; }
    public string? MaPhanCaDeXuat { get; set; }
    public string? MaNVGui { get; set; }
    public string? MaNVDeXuatLucGui { get; set; }
    public string? MaNVDuyet { get; set; }
    public required string LyDo { get; set; }
    public DateTime ThoiDiemGui { get; set; }
    public string TrangThai { get; set; } = "CHO_DUYET";
}
