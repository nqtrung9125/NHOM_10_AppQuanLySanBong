namespace VaoSan.API.Data;

// Các cột chỉ đọc từ view của SQL BC4.
public sealed class ReceptionCourtView
{
    public string MaSan { get; set; } = null!;
    public string TenSan { get; set; } = null!;
    public string MaLoaiSan { get; set; } = null!;
    public string TenLoaiSan { get; set; } = null!;
    public byte SoNguoi { get; set; }
    public string MaMon { get; set; } = null!;
    public string TenMon { get; set; } = null!;
    public string TrangThaiVanHanh { get; set; } = null!;
}

public sealed class ReceptionBookingView
{
    public string MaDatSan { get; set; } = null!;
    public string MaKH { get; set; } = null!;
    public string MaSan { get; set; } = null!;
    public string TenSan { get; set; } = null!;
    public string MaMon { get; set; } = null!;
    public string TenMon { get; set; } = null!;
    public string HoTen { get; set; } = null!;
    public string SoDienThoai { get; set; } = null!;
    public string NguonDat { get; set; } = null!;
    public string? MaNVLap { get; set; }
    public string? MaNVNhanSan { get; set; }
    public string TrangThai { get; set; } = null!;
    public string TrangThaiHienThi { get; set; } = null!;
    public DateTime NgayLap { get; set; }
    public decimal TienSanDaChot { get; set; }
    public decimal TienCocYeuCau { get; set; }
    public DateTime BatDauDat { get; set; }
    public DateTime KetThucDat { get; set; }
    public DateTime? HanGiuCho { get; set; }
    public DateTime? ThoiDiemHuy { get; set; }
    public string? LyDoHuy { get; set; }
    public DateTime? GioNhanSanThucTe { get; set; }
    public DateTime? GioTraSanThucTe { get; set; }
}
