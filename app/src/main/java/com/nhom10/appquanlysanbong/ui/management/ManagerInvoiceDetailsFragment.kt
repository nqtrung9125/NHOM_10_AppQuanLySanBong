package com.nhom10.appquanlysanbong.ui.management

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.InvoiceLine
import com.nhom10.appquanlysanbong.data.remote.ManagementInvoiceDetail
import com.nhom10.appquanlysanbong.data.remote.ManagementInvoiceRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.ReceptionPayment
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.invoices.invoiceLines
import com.nhom10.appquanlysanbong.ui.reception.BookingStatus
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class ManagerInvoiceDetailsFragment : WorkspaceFragment() {
    override val role = Role.MANAGER
    override val title = "Chi tiết hóa đơn"
    private val id get() = requireNotNull(requireArguments().getString("invoice_id"))
    private var detail: AuthResult<ManagementInvoiceDetail>? = null
    private var charges: AuthResult<List<InvoiceLine>>? = null
    private var payments: AuthResult<ReceptionPage<ReceptionPayment>>? = null
    private var page = 1
    private var detailRequest: Job? = null
    private var chargeRequest: Job? = null
    private var paymentRequest: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = savedInstanceState?.getInt("page", 1) ?: 1
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("page", page)
    }

    override fun onResume() {
        super.onResume()
        loadDetail()
    }

    override fun onPause() {
        detailRequest?.cancel()
        chargeRequest?.cancel()
        paymentRequest?.cancel()
        super.onPause()
    }

    private fun loadDetail() {
        if (session.current.role != role) return
        detailRequest?.cancel()
        chargeRequest?.cancel()
        paymentRequest?.cancel()
        detail = null
        charges = null
        payments = null
        render()
        detailRequest = viewLifecycleOwner.lifecycleScope.launch {
            val result = ManagementInvoiceRepository.detail(id)
            detail = result
            render()
            if ((result as? AuthResult.Success<ManagementInvoiceDetail>)?.data != null) {
                loadCharges()
                loadPayments()
            }
        }
    }

    private fun loadCharges() {
        if (session.current.role != role) return
        chargeRequest?.cancel()
        charges = null
        render()
        chargeRequest = viewLifecycleOwner.lifecycleScope.launch {
            charges = ManagementInvoiceRepository.charges(id)
            render()
        }
    }

    private fun loadPayments() {
        if (session.current.role != role) return
        paymentRequest?.cancel()
        payments = null
        render()
        paymentRequest = viewLifecycleOwner.lifecycleScope.launch {
            payments = ManagementInvoiceRepository.invoicePayments(id, page)
            render()
        }
    }

    override fun WorkspaceContent.content() {
        showResult(detail, "Đang tải hóa đơn…", ::loadDetail) { value ->
            val invoice = value.invoice
            val status = InvoiceStatus.entries.find { it.name == invoice.trangThai }
            recordCard(requireContext(), invoice.maHoaDon, status?.label ?: invoice.trangThai, status?.tone ?: Tone.NEUTRAL) {
                invoiceSummary(invoice)
                valueRow("Mã khách", value.customer.maKH)
                valueRow("Số điện thoại", value.customer.soDienThoai)
                valueRow("Bắt đầu theo lịch", value.batDauDat.sqlDateTimeLabel())
                valueRow("Kết thúc theo lịch", value.ketThucDat.sqlDateTimeLabel())
                val bookingState = BookingStatus.entries.find { it.name == value.trangThaiPhieu }
                valueRow("Trạng thái phiếu", bookingState?.label ?: value.trangThaiPhieu)
                button("Mở phiếu đặt sân") {
                    navigator.navigateTo(ManagerBookingDetailsFragment.forBooking(invoice.maDatSan))
                }
            }
            card("Chi phí và thanh toán") {
                valueRow("Tiền sân đã chốt", value.tienSan.vnd())
                value.tienDichVu?.let { valueRow("Tổng dịch vụ", it.vnd()) }
                value.tienSanPham?.let { valueRow("Tổng sản phẩm", it.vnd()) }
                valueRow("Cọc đã thu", value.tienCocDaThu.vnd())
                valueRow("Tất toán đã thu", value.tienTatToan.vnd())
                valueRow("Cọc đã hoàn", value.tienCocDaHoan.vnd())
                value.conPhaiThu?.let { valueRow("Còn phải thu tạm tính", it.vnd(), emphasized = true) }
            }
            showResult(charges, "Đang tải dòng chi phí…", ::loadCharges) { lines ->
                if (lines.isEmpty()) emptyState("Hóa đơn chưa có dòng dịch vụ hoặc sản phẩm.")
                invoiceLines(lines.filter { it.loai == "DICH_VU" }, "Chi tiết dịch vụ")
                invoiceLines(lines.filter { it.loai == "SAN_PHAM" }, "Chi tiết sản phẩm")
            }
            heading("Giao dịch của hóa đơn")
            showResult(payments, "Đang tải giao dịch…", ::loadPayments) { data ->
                if (data.items.isEmpty()) emptyState("Hóa đơn chưa có giao dịch.")
                data.items.forEach { payment ->
                    managementPaymentCard(requireContext(), payment, openRefund = { refundId ->
                        navigator.navigateTo(ManagerRefundDetailsFragment.forRefund(refundId))
                    })
                }
                receptionPageNavigation(data.page, data.hasMore) { page = it; loadPayments() }
            }
        }
    }

    private fun <T> WorkspaceContent.showResult(result: AuthResult<T>?, loading: String, retry: () -> Unit,
                                                 display: WorkspaceContent.(T) -> Unit) {
        if (result == null) {
            emptyState(loading)
            return
        }
        val data = (result as? AuthResult.Success<T>)?.data
        if (data == null) {
            notice((result as? AuthResult.Failure)?.message ?: AuthRepository.invalidResponse().message, Tone.DANGER)
            button("Thử lại", action = retry)
        } else display(data)
    }

    companion object {
        fun forInvoice(id: String) = ManagerInvoiceDetailsFragment().apply {
            arguments = Bundle().apply { putString("invoice_id", id) }
        }
    }
}
