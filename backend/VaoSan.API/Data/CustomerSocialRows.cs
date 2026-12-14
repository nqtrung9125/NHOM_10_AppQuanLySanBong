namespace VaoSan.API.Data;

public sealed class SanRow
{
    public string MaSan { get; set; } = null!;
    public string MaLoaiSan { get; set; } = null!;
    public string TenSan { get; set; } = null!;
    public string? DiaChi { get; set; }
    public string? MoTa { get; set; }
    public string TrangThaiVanHanh { get; set; } = "SAN_SANG";
}

public sealed class LoaiSanRow
{
    public string MaLoaiSan { get; set; } = null!;
    public string MaMon { get; set; } = null!;
    public string TenLoaiSan { get; set; } = null!;
    public byte SoNguoi { get; set; }
    public string? KichThuoc { get; set; }
}

public sealed class MonTheThaoRow
{
    public string MaMon { get; set; } = null!;
    public string TenMon { get; set; } = null!;
}

public sealed class BangGiaSanRow
{
    public string MaGia { get; set; } = null!;
    public string MaLoaiSan { get; set; } = null!;
    public string LoaiNgay { get; set; } = null!;
    public TimeSpan GioBatDau { get; set; }
    public TimeSpan GioKetThuc { get; set; }
    public decimal DonGiaGio { get; set; }
    public DateOnly HieuLucTu { get; set; }
    public DateOnly? HieuLucDen { get; set; }
}

public sealed class TranGhepRow
{
    public string MaTran { get; set; } = null!;
    public string? MaDatSan { get; set; }
    public string MaKHChuTran { get; set; } = null!;
    public string MaSan { get; set; } = null!;
    public string LoaiTran { get; set; } = "TIM_BAN_CHOI";
    public string TrinhDo { get; set; } = "Trung bình";
    public int SoNguoiHienTai { get; set; }
    public int SoNguoiToiDa { get; set; }
    public decimal TienSan { get; set; }
    public bool HienThiGanDay { get; set; } = true;
    public decimal KhoangCachKm { get; set; } = 1.5m;
    public DateTime BatDau { get; set; }
    public DateTime KetThuc { get; set; }
    public string TrangThai { get; set; } = "DANG_MO";
    public DateTime NgayTao { get; set; }
}

public sealed class ThanhVienTranRow
{
    public string MaThanhVien { get; set; } = null!;
    public string MaTran { get; set; } = null!;
    public string MaKH { get; set; } = null!;
    public string VaiTro { get; set; } = "THANH_VIEN";
    public DateTime ThoiDiemThamGia { get; set; }
}

public sealed class ChiaTienNhomRow
{
    public string MaChiaTien { get; set; } = null!;
    public string? MaDatSan { get; set; }
    public string MaKHChuNhom { get; set; } = null!;
    public string TieuDe { get; set; } = null!;
    public decimal TongTien { get; set; }
    public int TongSoNguoi { get; set; }
    public decimal TienMoiNguoi { get; set; }
    public string? LinkThanhToan { get; set; }
    public DateTime NgayTao { get; set; }
}

public sealed class ChiaTienThanhVienRow
{
    public string MaChiTiet { get; set; } = null!;
    public string MaChiaTien { get; set; } = null!;
    public string? MaKH { get; set; }
    public string TenHienThi { get; set; } = null!;
    public string ChuCaiDau { get; set; } = null!;
    public string MauAvatar { get; set; } = "#6366F1";
    public bool DaThanhToan { get; set; }
    public bool LaBanThan { get; set; }
    public DateTime? ThoiDiemThanhToan { get; set; }
    public DateTime? LanNhacCuoi { get; set; }
}
