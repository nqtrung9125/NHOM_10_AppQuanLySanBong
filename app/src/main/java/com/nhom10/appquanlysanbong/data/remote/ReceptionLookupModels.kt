package com.nhom10.appquanlysanbong.data.remote

internal class ReceptionPage<T>(
    val items: List<T>,
    val page: Int,
    val pageSize: Int,
    val hasMore: Boolean
)

internal class ReceptionBookingMatch(
    val maDatSan: String,
    val maSan: String,
    val tenSan: String,
    val tenMon: String,
    val hoTen: String,
    val soDienThoai: String,
    val ngayLap: String,
    val batDauDat: String,
    val ketThucDat: String,
    val trangThai: String
)

internal class ReceptionCustomer(val maKH: String, val hoTen: String, val soDienThoai: String)

internal class ReceptionEmployee(val maNV: String, val hoTen: String)

internal class ReceptionInvoice(
    val maHoaDon: String,
    val trangThai: String,
    val ngayLap: String,
    val ngayPhatHanh: String?,
    val tienSan: Long?,
    val tienDichVu: Long?,
    val tienSanPham: Long?,
    val tongTien: Long?
)

internal class ReceptionPayment(
    val maThanhToan: String,
    val loaiThanhToan: String,
    val phuongThuc: String,
    val trangThai: String,
    val soTien: Long,
    val thoiDiem: String,
    val thoiDiemHoanTat: String?,
    val maThamChieu: String?,
    val maThanhToanGoc: String?
)

internal class ReceptionBookingDetail(
    val booking: ReceptionBookingMatch,
    val customer: ReceptionCustomer,
    val nguonDat: String,
    val hanGiuCho: String?,
    val gioNhanSanThucTe: String?,
    val gioTraSanThucTe: String?,
    val nhanVienLap: ReceptionEmployee?,
    val nhanVienNhanSan: ReceptionEmployee?,
    val tienSanDaChot: Long,
    val tienCocYeuCau: Long,
    val tienCocDaThu: Long,
    val tienDaTatToan: Long,
    val tienCocDaHoan: Long,
    val conPhaiThu: Long,
    val invoice: ReceptionInvoice?,
    val thaoTacNghiepVu: List<String>,
    val clock: ReceptionClock,
    val lyDoChuaGiaoSan: String? = null
)
