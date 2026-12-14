package com.nhom10.appquanlysanbong.data.remote

internal class ReceptionCourtList(val clock: ReceptionClock, val items: List<ReceptionCourt>)

internal class ReceptionQuoteRequest(
    val maKH: String,
    val maSan: String,
    val ngay: String,
    val gioBatDau: String,
    val gioKetThuc: String
)

internal class ReceptionHoldRequest(val slot: ReceptionQuoteRequest, val tienSanDaChot: Long, val tienCocYeuCau: Long)

internal class ReceptionDepositRequest(
    val soTien: Long, val phuongThuc: String, val maThamChieu: String, val daNhanTienMat: Boolean
)

internal class ReceptionCancelRequest(val lyDo: String, val daXacNhanHuyPhieuDaCoc: Boolean)

internal class ReceptionHoldQuote(
    val maSan: String, val tenSan: String, val tenMon: String, val tienSanDaChot: Long, val tienCocYeuCau: Long
)

internal class ReceptionHoldStatus(
    val clock: ReceptionClock,
    val maDatSan: String,
    val maHoaDon: String,
    val trangThai: String,
    val hoTen: String,
    val tenSan: String,
    val batDauDat: Long,
    val ketThucDat: Long,
    val hanGiuCho: Long?,
    val tienSanDaChot: Long,
    val tienCocYeuCau: Long,
    val coTheThuCocTienMat: Boolean,
    val coTheHuy: Boolean,
    val duDieuKienYeuCauHoanCoc: Boolean,
    val giaoDichCoc: ReceptionPayment?
)
