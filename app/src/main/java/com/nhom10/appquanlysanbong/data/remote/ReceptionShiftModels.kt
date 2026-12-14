package com.nhom10.appquanlysanbong.data.remote

internal class ReceptionShiftSlot(
    val maPhanCa: String,
    val ngayLamViec: String,
    val tenCa: String,
    val gioBatDau: String,
    val gioKetThuc: String,
    val quay: String
)

internal class ReceptionShift(
    val ca: ReceptionShiftSlot,
    val thoiDiemCongBo: String,
    val batDau: Long,
    val ketThuc: Long,
    val dangChoDoi: Boolean
)

internal class ReceptionShiftDay(val ngay: String, val ca: List<ReceptionShift>)
internal class ReceptionShiftSchedule(
    val clock: ReceptionClock,
    val ngayHienTai: String,
    val tuanTruoc: String?,
    val tuanSau: String?,
    val days: List<ReceptionShiftDay>,
    val caDangTruc: ReceptionShift?,
    val mocCapNhatCa: Long? = null
)
internal class ReceptionSwapOptions(val caHienTai: ReceptionShiftSlot, val options: ReceptionPage<ReceptionShiftSlot>)
internal class ReceptionSwapRequest(val maPhanCaHienTai: String, val maPhanCaDeXuat: String, val lyDo: String)
internal class ReceptionSwapDetail(
    val maYeuCau: String,
    val caHienTai: ReceptionShiftSlot,
    val caDeXuat: ReceptionShiftSlot,
    val lyDo: String,
    val thoiDiemGui: String,
    val trangThai: String,
    val tenNguoiDuyet: String?
)
