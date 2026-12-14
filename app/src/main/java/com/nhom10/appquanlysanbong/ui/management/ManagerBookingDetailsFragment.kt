package com.nhom10.appquanlysanbong.ui.management

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ManagementBookingDetail
import com.nhom10.appquanlysanbong.data.remote.ManagementBookingInvoice
import com.nhom10.appquanlysanbong.data.remote.ManagementBookingRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionEmployee
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.ReceptionPayment
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.invoices.invoiceLines
import com.nhom10.appquanlysanbong.ui.invoices.paymentMethodLabel
import com.nhom10.appquanlysanbong.ui.reception.BookingStatus
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ManagerBookingDetailsFragment : WorkspaceFragment() {
    override val title = "Chi tiết phiếu đặt sân"
    override val role = Role.MANAGER
    private val bookingId get() = requireNotNull(requireArguments().getString("booking_id"))
    private var detail: AuthResult<ManagementBookingDetail>? = null
    private var payments: AuthResult<ReceptionPage<ReceptionPayment>>? = null
    private var invoice: AuthResult<ManagementBookingInvoice>? = null
    private var paymentPage = 1
    private var showInvoice = false
    private var detailRequest: Job? = null
    private var paymentRequest: Job? = null
    private var invoiceRequest: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        paymentPage = savedInstanceState?.getInt("payment_page", 1) ?: 1
        showInvoice = savedInstanceState?.getBoolean("invoice") ?: false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("payment_page", paymentPage)
        outState.putBoolean("invoice", showInvoice)
    }

    override fun onResume() {
        super.onResume()
        loadDetail()
    }

    override fun onPause() {
        detailRequest?.cancel()
        paymentRequest?.cancel()
        invoiceRequest?.cancel()
        super.onPause()
    }

    private fun loadDetail() {
        if (session.current.role != role) return
        detailRequest?.cancel()
        paymentRequest?.cancel()
        invoiceRequest?.cancel()
        detail = null
        payments = null
        invoice = null
        render()
        detailRequest = viewLifecycleOwner.lifecycleScope.launch {
            val result = ManagementBookingRepository.booking(bookingId)
            detail = result
            render()
            val data = (result as? AuthResult.Success<ManagementBookingDetail>)?.data ?: return@launch
            loadPayments()
            if (showInvoice && data.invoice != null) loadInvoice()
        }
    }

    private fun loadPayments() {
        if (session.current.role != role) return
        paymentRequest?.cancel()
        payments = null
        render()
        paymentRequest = viewLifecycleOwner.lifecycleScope.launch {
            payments = ManagementBookingRepository.payments(bookingId, paymentPage)
            render()
        }
    }

    private fun loadInvoice() {
        if (session.current.role != role) return
        invoiceRequest?.cancel()
        showInvoice = true
        invoice = null
        render()
        invoiceRequest = viewLifecycleOwner.lifecycleScope.launch {
            invoice = ManagementBookingRepository.invoice(bookingId)
            render()
        }
    }

    override fun WorkspaceContent.content() {
        when (val result = detail) {
            null -> emptyState("Đang tải chi tiết phiếu…")
            is AuthResult.Failure -> failed(result.message) { loadDetail() }
            is AuthResult.Success -> {
                val data = result.data
                if (data == null) failed(AuthRepository.invalidResponse().message) { loadDetail() }
                else showBooking(data)
            }
        }
    }

    private fun WorkspaceContent.showBooking(data: ManagementBookingDetail) {
        val booking = data.booking
        card(booking.maDatSan) {
            val status = BookingStatus.entries.firstOrNull { it.name == booking.trangThai }
            badge(status?.label ?: booking.trangThai, status?.tone ?: Tone.NEUTRAL)
            if (data.dangPass) badge("Tin pass đang mở")
            valueRow("Sân", "${booking.tenSan} · ${booking.maSan}")
            valueRow("Môn", "${booking.tenMon} · ${data.maMon}")
            valueRow("Loại sân", "${data.tenLoaiSan} · ${data.maLoaiSan}")
            valueRow("Ngày lập", booking.ngayLap.sqlDateTimeLabel())
            valueRow("Bắt đầu đặt", booking.batDauDat.sqlDateTimeLabel())
            valueRow("Kết thúc đặt", booking.ketThucDat.sqlDateTimeLabel())
            data.hanGiuCho?.let { valueRow("Hạn giữ chỗ", it.sqlDateTimeLabel()) }
            valueRow("Giờ nhận sân", data.gioNhanSanThucTe?.sqlDateTimeLabel() ?: "Chưa ghi nhận")
            valueRow("Giờ trả sân", data.gioTraSanThucTe?.sqlDateTimeLabel() ?: "Chưa ghi nhận")
            data.thoiDiemHuy?.let { valueRow("Thời điểm hủy", it.sqlDateTimeLabel()) }
            data.lyDoHuy?.let { valueRow("Lý do hủy", it) }
        }
        card("Khách hàng và nhân viên") {
            valueRow("Chủ phiếu hiện tại", "${data.customer.hoTen} · ${data.customer.maKH}")
            valueRow("Số điện thoại", data.customer.soDienThoai)
            valueRow("Nhân viên lập phiếu", data.nhanVienLap?.label() ?: "Khách tự đặt")
            valueRow("Nhân viên nhận sân", data.nhanVienNhanSan?.label() ?: "Chưa ghi nhận")
        }
        card("Chi phí và thanh toán") {
            valueRow("Tiền sân đã chốt", data.tienSanDaChot.vnd())
            valueRow("Cọc yêu cầu", data.tienCocYeuCau.vnd())
            valueRow("Cọc thực thu", data.tienCocDaThu.vnd())
            valueRow("Đã tất toán", data.tienDaTatToan.vnd())
            valueRow("Đã hoàn cọc", data.tienCocDaHoan.vnd())
            valueRow("Còn phải thu", data.conPhaiThu.vnd(), emphasized = true)
        }
        showInvoice(data)
        if (data.lichSuPass.isNotEmpty()) card("Lịch sử pass sân") {
            data.lichSuPass.forEach { event ->
                heading(event.maTinPass, size = 14f)
                valueRow("Trạng thái tin", when (event.trangThai) {
                    "DANG_MO" -> if (data.dangPass) "Đang mở" else "Hiện không khả dụng"
                    "DA_NHAN" -> "Đã nhận pass"
                    "DA_RUT" -> "Đã rút tin"
                    "HET_HIEU_LUC" -> "Hết hiệu lực"
                    else -> event.trangThai
                })
                valueRow("Người đăng", "${event.tenNguoiDang} · ${event.maKHDang}")
                event.tenNguoiNhan?.let { valueRow("Người nhận", "$it · ${event.maKHNhan.orEmpty()}") }
                valueRow("Giá pass", event.giaPass.vnd())
                valueRow("Thời điểm đăng", event.thoiDiemDang.sqlDateTimeLabel())
                event.thoiDiemDong?.let { valueRow("Thời điểm đóng", it.sqlDateTimeLabel()) }
            }
        }
        showPayments()
    }

    private fun WorkspaceContent.showInvoice(data: ManagementBookingDetail) {
        val summary = (invoice as? AuthResult.Success<ManagementBookingInvoice>)?.data?.invoice ?: data.invoice
        card("Hóa đơn") {
            if (summary == null) {
                paragraph("Phiếu chưa có hóa đơn.")
                return@card
            }
            valueRow("Mã hóa đơn", summary.maHoaDon)
            valueRow("Trạng thái", when (summary.trangThai) {
                "NHAP" -> "Nháp"
                "DA_LAP" -> "Đã phát hành"
                "DA_HUY" -> "Đã hủy"
                else -> summary.trangThai
            })
            valueRow("Ngày lập", summary.ngayLap.sqlDateTimeLabel())
            summary.ngayPhatHanh?.let { valueRow("Ngày phát hành", it.sqlDateTimeLabel()) }
            summary.tienDichVu?.let { valueRow("Tiền dịch vụ", it.vnd()) }
            summary.tienSanPham?.let { valueRow("Tiền sản phẩm", it.vnd()) }
            summary.tongTien?.let { valueRow("Tổng hóa đơn", it.vnd()) }
            if (!showInvoice) button("Xem chi tiết hóa đơn") { loadInvoice() }
            else when (val result = invoice) {
                null -> paragraph("Đang tải chi tiết hóa đơn…")
                is AuthResult.Failure -> failed(result.message) { loadInvoice() }
                is AuthResult.Success -> {
                    val lines = result.data?.lines
                    when {
                        lines == null -> failed(AuthRepository.invalidResponse().message) { loadInvoice() }
                        lines.isEmpty() -> paragraph("Hóa đơn chưa có dòng dịch vụ hoặc sản phẩm.")
                        else -> invoiceLines(lines)
                    }
                }
            }
        }
    }

    private fun WorkspaceContent.showPayments() {
        card("Giao dịch liên quan") {
            when (val result = payments) {
                null -> paragraph("Đang tải giao dịch…")
                is AuthResult.Failure -> failed(result.message) { loadPayments() }
                is AuthResult.Success -> {
                    val data = result.data
                    if (data == null) {
                        failed(AuthRepository.invalidResponse().message) { loadPayments() }
                        return@card
                    }
                    if (data.items.isEmpty()) paragraph("Trang này chưa có giao dịch.")
                    data.items.forEach { payment ->
                        heading(when (payment.loaiThanhToan) {
                            "DAT_COC" -> "Thu tiền cọc"
                            "TAT_TOAN" -> "Tất toán"
                            "HOAN_COC" -> "Hoàn cọc"
                            else -> payment.loaiThanhToan
                        }, size = 14f)
                        valueRow("Mã giao dịch", payment.maThanhToan)
                        valueRow("Số tiền", payment.soTien.vnd())
                        valueRow("Phương thức", payment.phuongThuc.paymentMethodLabel())
                        valueRow("Trạng thái", when (payment.trangThai) {
                            "THANH_CONG" -> "Thành công"
                            "CHO_XU_LY" -> "Chờ xử lý"
                            "DA_DUYET" -> "Đã duyệt"
                            "TU_CHOI" -> "Từ chối"
                            "THAT_BAI" -> "Thất bại"
                            else -> payment.trangThai
                        })
                        valueRow("Thời điểm tạo", payment.thoiDiem.sqlDateTimeLabel())
                        payment.thoiDiemHoanTat?.let { valueRow("Hoàn tất lúc", it.sqlDateTimeLabel()) }
                        payment.maThamChieu?.let { valueRow("Mã tham chiếu", it) }
                        payment.maThanhToanGoc?.let { valueRow("Giao dịch gốc", it) }
                    }
                    receptionPageNavigation(data.page, data.hasMore) {
                        paymentPage = it
                        loadPayments()
                    }
                }
            }
        }
    }

    private fun WorkspaceContent.failed(message: String, retry: () -> Unit) {
        notice(message, Tone.DANGER)
        button("Thử lại", action = retry)
    }

    private fun ReceptionEmployee.label() = "$hoTen · $maNV"

    companion object {
        fun forBooking(id: String) = ManagerBookingDetailsFragment().apply {
            arguments = Bundle().apply { putString("booking_id", id) }
        }
    }
}
