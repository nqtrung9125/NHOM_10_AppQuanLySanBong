package com.nhom10.appquanlysanbong.data.remote

internal class ReceptionServiceItem(
    val maDV: String, val tenDV: String, val donViTinh: String, val donGiaHienTai: Long
)

internal class ReceptionProductItem(
    val maSP: String, val tenSP: String, val maDV: String, val tenDV: String,
    val donViTinh: String, val donGiaHienTai: Long, val soLuongTon: Int
)

internal class ReceptionProductGroup(val maDV: String, val tenDV: String)
internal class ReceptionProductCatalog(val page: ReceptionPage<ReceptionProductItem>, val groups: List<ReceptionProductGroup>)

internal class ReceptionAddServiceRequest(val maDV: String, val soLuong: Int, val soLuongHienTai: Int)
internal class ReceptionAddProductRequest(val maSP: String, val soLuong: Int, val soLuongHienTai: Int)
internal class ReceptionChargeQuantityRequest(val soLuong: Int, val soLuongHienTai: Int)

internal class ReceptionChargeLine(
    val loai: String,
    val maMatHang: String,
    val tenMatHang: String,
    val donViTinh: String,
    val soLuong: Int,
    val donGiaApDung: Long,
    val thanhTien: Long,
    val soLuongTon: Int?
)

internal class ReceptionCharges(
    val maDatSan: String,
    val maHoaDon: String,
    val trangThaiPhieu: String,
    val trangThaiHoaDon: String,
    val coTheSua: Boolean,
    val lines: List<ReceptionChargeLine>,
    val tienSan: Long,
    val tienDichVu: Long,
    val tienSanPham: Long,
    val tongPhatSinh: Long,
    val tongChiPhi: Long
)
