namespace VaoSan.API.Data;

// Ánh xạ chỉ đọc từ các bảng và hàm BC4 phục vụ danh mục, chi phí và khóa hóa đơn.
internal sealed class ReceptionServiceRow
{
    public string MaDV { get; set; } = null!;
    public string TenDV { get; set; } = null!;
    public string DonViTinh { get; set; } = null!;
    public decimal DonGiaHienTai { get; set; }
}

internal sealed class ReceptionProductRow
{
    public string MaSP { get; set; } = null!;
    public string TenSP { get; set; } = null!;
    public string MaDV { get; set; } = null!;
    public string TenDV { get; set; } = null!;
    public string DonViTinh { get; set; } = null!;
    public decimal DonGiaHienTai { get; set; }
    public int SoLuongTon { get; set; }
}

internal sealed class ReceptionChargeBookingRow
{
    public string MaDatSan { get; set; } = null!;
    public string TrangThai { get; set; } = null!;
    public DateTime? GioNhanSanThucTe { get; set; }
    public DateTime? GioTraSanThucTe { get; set; }
}

internal sealed class ReceptionChargeInvoiceRow
{
    public string MaHoaDon { get; set; } = null!;
    public string TrangThai { get; set; } = null!;
}

internal sealed class ReceptionChargeLineRow
{
    public string Loai { get; set; } = null!;
    public string MaMatHang { get; set; } = null!;
    public string TenMatHang { get; set; } = null!;
    public string DonViTinh { get; set; } = null!;
    public int SoLuong { get; set; }
    public decimal DonGiaApDung { get; set; }
    public decimal ThanhTien { get; set; }
    public int? SoLuongTon { get; set; }
}

internal sealed class ReceptionChargeTotalsRow
{
    public decimal TienSan { get; set; }
    public decimal TienDichVu { get; set; }
    public decimal TienSanPham { get; set; }
    public decimal TongChiPhi { get; set; }
}
