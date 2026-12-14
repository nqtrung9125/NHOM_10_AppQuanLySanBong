package com.nhom10.appquanlysanbong.data.remote

internal class InvoiceLine(
    val loai: String,
    val maMatHang: String,
    val tenMatHang: String,
    val donViTinh: String,
    val soLuong: Int,
    val donGiaApDung: Long,
    val thanhTien: Long
)

internal class IssuedInvoiceSummary(
    val maHoaDon: String,
    val maDatSan: String,
    val hoTen: String,
    val tenSan: String,
    val batDauDat: String,
    val ketThucDat: String,
    val ngayPhatHanh: String,
    val tongTien: Long,
    val tienCocDaThu: Long,
    val tienTatToan: Long
)

internal class IssuedInvoiceDetail(
    val invoice: IssuedInvoiceSummary,
    val tienSan: Long,
    val tienDichVu: Long,
    val tienSanPham: Long,
    val phuongThuc: String,
    val maThamChieu: String?,
    val maThanhToan: String,
    val lines: List<InvoiceLine>
)

internal class ReceptionInvoiceDraft(
    val maHoaDon: String,
    val maDatSan: String,
    val hoTen: String,
    val tenSan: String,
    val batDauDat: String,
    val ketThucDat: String,
    val trangThaiPhieu: String,
    val tienSan: Long,
    val tienDichVu: Long,
    val tienSanPham: Long,
    val tongTien: Long,
    val tienCocDaThu: Long,
    val conPhaiThu: Long,
    val caDangTruc: ReceptionShiftSlot?,
    val coTheTatToan: Boolean,
    val lines: List<InvoiceLine>
)

internal class ReceptionSettleRequest(
    val tienSan: Long,
    val tienDichVu: Long,
    val tienSanPham: Long,
    val tienCocDaThu: Long,
    val soTienNhan: Long,
    val phuongThuc: String,
    val maThamChieu: String?,
    val daNhanTienMat: Boolean
)
