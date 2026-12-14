package com.nhom10.appquanlysanbong.ui.reception

import android.os.Bundle
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionBookingDetail
import com.nhom10.appquanlysanbong.data.remote.ReceptionCustomer
import com.nhom10.appquanlysanbong.data.remote.ReceptionInvoice
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.ReceptionPayment
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordAmount
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.invoices.IssuedInvoicesFragment
import com.nhom10.appquanlysanbong.ui.invoices.SettlementFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal class ReceptionDetailsFragment : WorkspaceFragment() {
    private enum class Screen(val title: String) {
        BOOKING("Chi tiết phiếu"), CUSTOMER("Thông tin khách hàng"), PAYMENTS("Giao dịch của phiếu")
    }

    private val screen get() = Screen.valueOf(requireArguments().getString("screen") ?: Screen.BOOKING.name)
    private val id get() = requireArguments().getString("id").orEmpty()
    override val title get() = screen.title
    override val role = Role.RECEPTION

    private var page = 1
    private var request: Job? = null
    private var writingUsage = false
    private var dataContent: (WorkspaceContent.() -> Unit)? = null
    private var error: String? = null
    private var resultMessage: String? = null
    private var rentalTime: ReceptionTime? = null
    private var checkInRefreshAt: Long? = null
    private val rentalTicks = mutableListOf<(Long) -> Unit>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = savedInstanceState?.getInt("page", 1) ?: 1
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("page", page)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (screen != Screen.BOOKING) return
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (isActive) {
                    delay(1_000)
                    rentalTime?.now()?.let { now ->
                        rentalTicks.forEach { it(now) }
                        if (checkInRefreshAt?.let { now >= it } == true && request?.isActive != true) load()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onPause() {
        if (!writingUsage) request?.cancel()
        super.onPause()
    }

    override fun onDestroyView() {
        dataContent = null
        rentalTime = null
        checkInRefreshAt = null
        rentalTicks.clear()
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        rentalTime = null
        checkInRefreshAt = null
        rentalTicks.clear()
        val message = error
        val data = dataContent
        when {
            message != null -> {
                notice(message, Tone.DANGER)
                button("Thử lại") { load() }
            }
            data != null -> {
                resultMessage?.let { notice(it, Tone.SUCCESS) }
                button("Tải lại") { load() }
                data()
            }
            else -> emptyState("Đang tải dữ liệu…")
        }
    }

    private fun load() {
        if (writingUsage || session.current.role != role) return
        request?.cancel()
        dataContent = null
        error = null
        resultMessage = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            when (screen) {
                Screen.BOOKING -> receive(ReceptionRepository.booking(id)) { showBooking(it) }
                Screen.CUSTOMER -> receive(ReceptionRepository.customer(id)) { showCustomer(it) }
                Screen.PAYMENTS -> receive(ReceptionRepository.payments(id, page)) { showPayments(it) }
            }
        }
    }

    private fun updateUsage(message: String, action: suspend () -> AuthResult<ReceptionBookingDetail>) {
        if (writingUsage || request?.isActive == true || session.current.role != role) return
        writingUsage = true
        dataContent = null
        error = null
        resultMessage = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = action()
                val updated = (result as? AuthResult.Success<ReceptionBookingDetail>)?.data
                if (updated != null) resultMessage = message
                receive(result) { showBooking(it) }
                if (updated?.booking?.trangThai == "CHO_TAT_TOAN") scrollToTop()
            } finally {
                writingUsage = false
            }
        }
    }

    private fun <T> receive(result: AuthResult<T>, show: WorkspaceContent.(T) -> Unit) {
        when (result) {
            is AuthResult.Failure -> error = result.message
            is AuthResult.Success -> {
                val data = result.data
                if (data == null) error = AuthRepository.invalidResponse().message
                else dataContent = { show(data) }
            }
        }
        render()
    }

    private fun WorkspaceContent.showBooking(detail: ReceptionBookingDetail) {
        val booking = detail.booking
        val label = BookingStatus.entries.firstOrNull { it.name == booking.trangThai }
        val awaitingSettlement = booking.trangThai == "CHO_TAT_TOAN"
        if (awaitingSettlement) showCosts(detail)
        recordCard(requireContext(), booking.maDatSan, label?.label ?: booking.trangThai,
            label?.tone ?: Tone.NEUTRAL) {
            valueRow("Sân", "${booking.tenSan} · ${booking.maSan}", icon = R.drawable.ic_status_court)
            valueRow("Môn thể thao", booking.tenMon)
            valueRow("Khách hàng", detail.customer.hoTen, icon = R.drawable.ic_person)
            valueRow("Số điện thoại", detail.customer.soDienThoai)
            button("Xem thông tin khách hàng") { navigator.navigateTo(customer(detail.customer.maKH)) }
            valueRow("Ngày lập", booking.ngayLap.sqlDateTimeLabel(), icon = R.drawable.ic_status_calendar)
            valueRow("Bắt đầu theo lịch", booking.batDauDat.sqlDateTimeLabel(), icon = R.drawable.ic_status_clock)
            valueRow("Kết thúc theo lịch", booking.ketThucDat.sqlDateTimeLabel(), icon = R.drawable.ic_status_clock)
            detail.hanGiuCho?.let { valueRow("Hạn giữ chỗ", it.sqlDateTimeLabel(), icon = R.drawable.ic_status_clock) }
            val source = when (detail.nguonDat) {
                "KHACH_TU_DAT" -> "Khách tự đặt"
                "LE_TAN_GIU" -> "Lễ tân giữ hộ"
                else -> detail.nguonDat
            }
            valueRow("Nguồn đặt", source)
            detail.nhanVienLap?.let { valueRow("Nhân viên lập", "${it.hoTen} · ${it.maNV}") }
            detail.nhanVienNhanSan?.let { valueRow("Nhân viên giao sân", "${it.hoTen} · ${it.maNV}") }
            detail.gioNhanSanThucTe?.let { valueRow("Nhận sân thực tế", it.sqlDateTimeLabel()) }
            detail.gioTraSanThucTe?.let { valueRow("Trả sân thực tế", it.sqlDateTimeLabel()) }
            detail.lyDoChuaGiaoSan?.let { notice(it) }
            if (booking.trangThai == "DA_XAC_NHAN") {
                val clock = ReceptionTime(detail.clock)
                val now = clock.now()
                rentalTime = clock
                checkInRefreshAt = listOfNotNull(clock.parseLocal(booking.batDauDat), clock.parseLocal(booking.ketThucDat))
                    .firstOrNull { it > now }
            }
            if (booking.trangThai == "DANG_SU_DUNG") {
                val clock = ReceptionTime(detail.clock)
                val start = detail.gioNhanSanThucTe?.let(clock::parseLocal)
                val end = clock.parseLocal(booking.ketThucDat)
                if (start != null && end != null) {
                    rentalTime = clock
                    rentalProgress(requireContext(), start, end, clock, rentalTicks)
                }
            }
        }
        if (!awaitingSettlement) showCosts(detail)
        showUsageActions(detail)
    }

    private fun WorkspaceContent.showCosts(detail: ReceptionBookingDetail) {
        val booking = detail.booking
        card("Chi phí và thanh toán") {
            valueRow("Tiền thuê đã chốt", detail.tienSanDaChot.vnd())
            valueRow("Tiền cọc yêu cầu", detail.tienCocYeuCau.vnd())
            valueRow("Cọc thực thu", detail.tienCocDaThu.vnd())
            valueRow("Đã hoàn cọc", detail.tienCocDaHoan.vnd())
            valueRow("Đã thu tất toán", detail.tienDaTatToan.vnd())
            recordAmount(requireContext(), "Còn phải thu", detail.conPhaiThu.vnd())
            if (booking.trangThai == "CHO_TAT_TOAN" && "TAT_TOAN" in detail.thaoTacNghiepVu) {
                button("Mở hóa đơn nháp và tất toán", primary = true) {
                    navigator.navigateTo(SettlementFragment.forBooking(booking.maDatSan))
                }
            }
            if (detail.invoice != null) {
                button("Dịch vụ và sản phẩm") {
                    navigator.navigateTo(ReceptionChargesFragment.forBooking(booking.maDatSan))
                }
            }
            if (booking.trangThai in setOf("CHO_COC", "DA_XAC_NHAN", "DA_HUY", "HET_HAN")) {
                button("Mở giữ sân và tiền cọc") {
                    navigator.navigateTo(CounterHoldDetailsFragment.forCode(booking.maDatSan))
                }
            }
            button("Xem giao dịch") { navigator.navigateTo(payments(booking.maDatSan)) }
        }
        detail.invoice?.let { showInvoice(it) }
    }

    private fun WorkspaceContent.showUsageActions(detail: ReceptionBookingDetail) {
        if ("NHAN_SAN" in detail.thaoTacNghiepVu) {
            button("Xác nhận giao sân", primary = true) {
                confirm("Xác nhận giao sân", "Khách đã đến nhận ${detail.booking.tenSan}?") {
                    updateUsage("Đã ghi nhận giờ nhận sân.") { ReceptionRepository.checkIn(id) }
                }
            }
        }
        if ("GIA_HAN" in detail.thaoTacNghiepVu) {
            button("Gia hạn sân") { navigator.navigateTo(ReceptionExtensionFragment.forBooking(id)) }
        }
        if ("TRA_SAN" in detail.thaoTacNghiepVu) {
            button("Xác nhận trả sân", primary = true) {
                confirm("Xác nhận trả sân", "Xác nhận khách đã trả ${detail.booking.tenSan}. Phiếu sẽ chuyển sang chờ tất toán.") {
                    updateUsage("Đã trả sân. Phiếu đang chờ tất toán.") { ReceptionRepository.checkOut(id) }
                }
            }
        }
    }

    private fun WorkspaceContent.showInvoice(invoice: ReceptionInvoice) {
        val status = when (invoice.trangThai) {
            "NHAP" -> "Nháp"
            "DA_LAP" -> "Đã phát hành"
            "DA_HUY" -> "Đã hủy"
            else -> invoice.trangThai
        }
        val tone = when (invoice.trangThai) {
            "NHAP" -> Tone.WARNING
            "DA_LAP" -> Tone.SUCCESS
            "DA_HUY" -> Tone.DANGER
            else -> Tone.NEUTRAL
        }
        recordCard(requireContext(), "Hóa đơn ${invoice.maHoaDon}", status, tone) {
            if (invoice.trangThai == "DA_LAP") {
                button("Xem hóa đơn đã phát hành") {
                    navigator.navigateTo(IssuedInvoicesFragment.forDetail(invoice.maHoaDon))
                }
            }
            valueRow("Ngày lập", invoice.ngayLap.sqlDateTimeLabel(), icon = R.drawable.ic_status_calendar)
            invoice.ngayPhatHanh?.let { valueRow("Ngày phát hành", it.sqlDateTimeLabel(), icon = R.drawable.ic_status_calendar) }
            invoice.tienSan?.let { valueRow("Tiền sân", it.vnd()) }
            invoice.tienDichVu?.let { valueRow("Dịch vụ", it.vnd()) }
            invoice.tienSanPham?.let { valueRow("Sản phẩm", it.vnd()) }
            invoice.tongTien?.let { recordAmount(requireContext(), "Tổng tiền", it.vnd()) }
        }
    }

    private fun WorkspaceContent.showCustomer(data: ReceptionCustomer) {
        card(data.hoTen) {
            valueRow("Mã khách hàng", data.maKH)
            valueRow("Số điện thoại", data.soDienThoai)
            button("Xem phiếu của khách") { navigator.navigateTo(ReceptionBookingsFragment.forCustomer(data.maKH)) }
        }
    }

    private fun WorkspaceContent.showPayments(data: ReceptionPage<ReceptionPayment>) {
        heading(id)
        if (data.items.isEmpty()) emptyState("Chưa có giao dịch cho phiếu này.")
        data.items.forEach { payment ->
            val label = when (payment.loaiThanhToan) {
                "DAT_COC" -> "Đặt cọc"
                "TAT_TOAN" -> "Tất toán"
                "HOAN_COC" -> "Hoàn cọc"
                else -> payment.loaiThanhToan
            }
            val state = when (payment.trangThai) {
                "THANH_CONG" -> "Thành công"
                "CHO_XU_LY" -> "Chờ xử lý"
                "DA_DUYET" -> "Đã duyệt"
                "TU_CHOI" -> "Từ chối"
                "THAT_BAI" -> "Thất bại"
                else -> payment.trangThai
            }
            val method = when (payment.phuongThuc) {
                "TIEN_MAT" -> "Tiền mặt"
                "NGAN_HANG" -> "Ngân hàng"
                "VI_DIEN_TU" -> "Ví điện tử"
                else -> payment.phuongThuc
            }
            val tone = when (payment.trangThai) {
                "THANH_CONG", "DA_DUYET" -> Tone.SUCCESS
                "CHO_XU_LY" -> Tone.WARNING
                "TU_CHOI", "THAT_BAI" -> Tone.DANGER
                else -> Tone.NEUTRAL
            }
            recordCard(requireContext(), label, state, tone) {
                valueRow("Mã giao dịch", payment.maThanhToan)
                recordAmount(requireContext(), "Số tiền", payment.soTien.vnd())
                valueRow("Phương thức", method)
                valueRow("Thời điểm tạo", payment.thoiDiem.sqlDateTimeLabel(), icon = R.drawable.ic_status_clock)
                payment.thoiDiemHoanTat?.let { valueRow("Hoàn tất", it.sqlDateTimeLabel()) }
                payment.maThamChieu?.let { valueRow("Mã tham chiếu", it) }
                payment.maThanhToanGoc?.let { valueRow("Giao dịch gốc", it) }
            }
        }
        receptionPageNavigation(data.page, data.hasMore) {
            page = it
            load()
        }
    }

    companion object {
        fun booking(id: String) = open(Screen.BOOKING, id)
        fun customer(id: String) = open(Screen.CUSTOMER, id)
        fun payments(id: String) = open(Screen.PAYMENTS, id)

        private fun open(screen: Screen, id: String) = ReceptionDetailsFragment().apply {
            arguments = Bundle().apply {
                putString("screen", screen.name)
                putString("id", id)
            }
        }
    }
}
