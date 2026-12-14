package com.nhom10.appquanlysanbong.data.remote

internal class ReceptionExtensionOptions(
    val maDatSan: String,
    val tenSan: String,
    val ketThucCu: String,
    val tienSanHienTai: Long,
    val gioKetThucGoiY: List<String>,
    val lyDoThieuGoiY: String? = null
)

internal class ReceptionExtensionPreviewRequest(val ketThucMoi: String)

internal class ReceptionExtendRequest(
    val ketThucCu: String,
    val ketThucMoi: String,
    val tienSanHienTai: Long,
    val tienGiaHan: Long
)

internal class ReceptionExtensionPreview(
    val ketThucCu: String,
    val ketThucMoi: String,
    val tienSanHienTai: Long,
    val tienGiaHan: Long,
    val tienSanSauGiaHan: Long
)
