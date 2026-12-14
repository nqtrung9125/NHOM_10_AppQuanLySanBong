package com.nhom10.appquanlysanbong.ui.invoices

import android.os.Bundle
import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.InvoiceRepository
import com.nhom10.appquanlysanbong.data.remote.IssuedInvoiceDetail
import com.nhom10.appquanlysanbong.data.remote.IssuedInvoiceSummary
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.ReceptionPayment
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.reception.receptionLookup
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class IssuedInvoicesFragment : WorkspaceFragment() {
    private enum class Screen(val title: String) {
        LIST("Hóa đơn đã phát hành"), DETAIL("Chi tiết hóa đơn"), PAYMENTS("Giao dịch hóa đơn")
    }

    private val customer get() = arguments?.getBoolean("customer") == true
    private val screen get() = Screen.valueOf(arguments?.getString("screen") ?: Screen.LIST.name)
    private val id get() = arguments?.getString("invoice_id").orEmpty()
    override val role get() = if (customer) Role.CUSTOMER else Role.RECEPTION
    override val title get() = screen.title
    private var panel: LinearLayout? = null
    private var request: Job? = null
    private var page = 1
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = savedInstanceState?.getInt("invoice_page", 1) ?: 1
        query = savedInstanceState?.getString("invoice_query").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("invoice_page", page)
        outState.putString("invoice_query", query)
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onPause() {
        request?.cancel()
        super.onPause()
    }

    override fun onDestroyView() {
        panel = null
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        val context = requireContext()
        if (screen == Screen.LIST) {
            val hint = if (customer) "Mã hóa đơn, mã phiếu hoặc tên sân" else "Mã hóa đơn, mã phiếu, sân hoặc khách"
            receptionLookup(context, query, hint, onChange = {
                query = it
                page = 1
                load(350)
            }, submit = {
                query = it
                page = 1
                load()
            })
        }
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        panel = container
        add(container)
    }

    private fun load(waitMillis: Long = 0) {
        if (session.current.role != role) return
        request?.cancel()
        val container = panel ?: return
        val selectedPage = page
        val keyword = query.trim().takeIf(String::isNotEmpty)
        container.removeAllViews()
        WorkspaceContent(container).emptyState("Đang tải hóa đơn…")
        request = viewLifecycleOwner.lifecycleScope.launch {
            if (waitMillis > 0) delay(waitMillis)
            when (screen) {
                Screen.LIST -> receive(container, InvoiceRepository.invoices(customer, keyword, selectedPage)) {
                    listInvoices(it)
                }
                Screen.DETAIL -> receive(container, InvoiceRepository.detail(customer, id)) { showDetail(it) }
                Screen.PAYMENTS -> receive(container, InvoiceRepository.payments(id, selectedPage)) { showPayments(it) }
            }
        }
    }

    private fun <T> receive(container: LinearLayout, result: AuthResult<T>, show: WorkspaceContent.(T) -> Unit) {
        if (panel !== container) return
        container.removeAllViews()
        WorkspaceContent(container).apply {
            val data = (result as? AuthResult.Success<T>)?.data
            if (data != null) show(data) else {
                val error = (result as? AuthResult.Failure)?.message ?: AuthRepository.invalidResponse().message
                notice(error, Tone.DANGER)
                button("Thử lại") { load() }
            }
        }
    }

    private fun WorkspaceContent.listInvoices(data: ReceptionPage<IssuedInvoiceSummary>) {
        if (data.items.isEmpty()) emptyState("Chưa có hóa đơn đã phát hành phù hợp.")
        data.items.forEach { invoice ->
            recordCard(requireContext(), invoice.maHoaDon, "Đã phát hành", Tone.SUCCESS) {
                valueRow("Mã phiếu", invoice.maDatSan)
                valueRow("Sân", invoice.tenSan)
                if (!customer) valueRow("Khách hàng", invoice.hoTen)
                valueRow("Ngày phát hành", invoice.ngayPhatHanh.sqlDateTimeLabel())
                valueRow("Tổng hóa đơn", invoice.tongTien.vnd(), emphasized = true)
                button("Xem hóa đơn") { navigator.navigateTo(forDetail(invoice.maHoaDon, customer)) }
            }
        }
        pageNavigation(data.page, data.hasMore)
    }

    private fun WorkspaceContent.showDetail(data: IssuedInvoiceDetail) {
        val invoice = data.invoice
        recordCard(requireContext(), invoice.maHoaDon, "Đã phát hành", Tone.SUCCESS) {
            valueRow("Mã phiếu", invoice.maDatSan)
            valueRow("Khách hàng", invoice.hoTen)
            valueRow("Sân", invoice.tenSan)
            valueRow("Bắt đầu", invoice.batDauDat.sqlDateTimeLabel())
            valueRow("Kết thúc", invoice.ketThucDat.sqlDateTimeLabel())
            valueRow("Ngày phát hành", invoice.ngayPhatHanh.sqlDateTimeLabel())
        }
        card("Chi phí và thanh toán") {
            invoiceTotals(data.tienSan, data.tienDichVu, data.tienSanPham, invoice.tongTien, invoice.tienCocDaThu)
            valueRow("Đã tất toán", invoice.tienTatToan.vnd(), emphasized = true)
            valueRow("Phương thức", if (invoice.tienTatToan == 0L) "Đối soát cọc" else data.phuongThuc.paymentMethodLabel())
            valueRow("Mã giao dịch", data.maThanhToan)
            data.maThamChieu?.let { valueRow("Mã tham chiếu", it) }
            if (!customer) button("Xem giao dịch hóa đơn") {
                navigator.navigateTo(open(Screen.PAYMENTS, invoice.maHoaDon, false))
            }
        }
        invoiceLines(data.lines)
    }

    private fun WorkspaceContent.showPayments(data: ReceptionPage<ReceptionPayment>) {
        if (data.items.isEmpty()) emptyState("Hóa đơn chưa có giao dịch.")
        data.items.forEach { payment ->
            val kind = when (payment.loaiThanhToan) {
                "DAT_COC" -> "Đặt cọc"
                "TAT_TOAN" -> "Tất toán"
                "HOAN_COC" -> "Hoàn cọc"
                else -> payment.loaiThanhToan
            }
            val status = when (payment.trangThai) {
                "THANH_CONG" -> "Thành công"
                "CHO_XU_LY" -> "Chờ xử lý"
                "DA_DUYET" -> "Đã duyệt"
                "TU_CHOI" -> "Từ chối"
                "THAT_BAI" -> "Thất bại"
                else -> payment.trangThai
            }
            recordCard(requireContext(), kind, status,
                if (payment.trangThai == "THANH_CONG") Tone.SUCCESS else Tone.NEUTRAL) {
                valueRow("Mã giao dịch", payment.maThanhToan)
                valueRow("Số tiền", payment.soTien.vnd())
                valueRow("Phương thức", payment.phuongThuc.paymentMethodLabel())
                valueRow("Thời điểm tạo", payment.thoiDiem.sqlDateTimeLabel())
                payment.thoiDiemHoanTat?.let { valueRow("Hoàn tất", it.sqlDateTimeLabel()) }
                payment.maThamChieu?.let { valueRow("Mã tham chiếu", it) }
            }
        }
        pageNavigation(data.page, data.hasMore)
    }

    private fun WorkspaceContent.pageNavigation(current: Int, hasMore: Boolean) {
        receptionPageNavigation(current, hasMore) {
            page = it
            load()
        }
    }

    companion object {
        fun forList(customer: Boolean = false) = open(Screen.LIST, null, customer)

        fun forDetail(id: String, customer: Boolean = false) = open(Screen.DETAIL, id, customer)

        private fun open(screen: Screen, id: String?, customer: Boolean) = IssuedInvoicesFragment().apply {
            arguments = Bundle().apply {
                putString("screen", screen.name)
                putString("invoice_id", id)
                putBoolean("customer", customer)
            }
        }
    }
}
