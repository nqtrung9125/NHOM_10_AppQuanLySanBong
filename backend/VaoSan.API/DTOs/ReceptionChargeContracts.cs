using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record ReceptionServiceItem(string MaDV, string TenDV, string DonViTinh, decimal DonGiaHienTai);
public sealed record ReceptionProductItem(string MaSP, string TenSP, string MaDV, string TenDV, string DonViTinh,
    decimal DonGiaHienTai, int SoLuongTon);
public sealed record ReceptionProductGroup(string MaDV, string TenDV);
public sealed record ReceptionProductCatalog(ReceptionPage<ReceptionProductItem> Page, List<ReceptionProductGroup> Groups);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record ReceptionAddServiceRequest(string? MaDV, int SoLuong, int? SoLuongHienTai);
[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record ReceptionAddProductRequest(string? MaSP, int SoLuong, int? SoLuongHienTai);
[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record ReceptionChargeQuantityRequest(int SoLuong, int? SoLuongHienTai);

public sealed record ReceptionChargeLine(string Loai, string MaMatHang, string TenMatHang, string DonViTinh,
    int SoLuong, decimal DonGiaApDung, decimal ThanhTien, int? SoLuongTon);
public sealed record ReceptionCharges(string MaDatSan, string MaHoaDon, string TrangThaiPhieu, string TrangThaiHoaDon,
    bool CoTheSua, List<ReceptionChargeLine> Lines, decimal TienSan, decimal TienDichVu, decimal TienSanPham,
    decimal TongPhatSinh, decimal TongChiPhi);
