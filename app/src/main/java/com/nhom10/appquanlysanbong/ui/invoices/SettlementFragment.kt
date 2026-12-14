package com.nhom10.appquanlysanbong.ui.invoices

import android.os.Bundle
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.InvoiceRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionBookingDetail
import com.nhom10.appquanlysanbong.data.remote.ReceptionInvoiceDraft
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionSettleRequest
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class SettlementFragment : WorkspaceFragment() {
    override val title = "Tất toán hóa đơn"
    override val role = Role.RECEPTION
    private val id get() = requireArguments().getString("booking_id").orEmpty()

    private var draft: ReceptionInvoiceDraft? = null
    private var issuedId: String? = null
    private var busy: String? = null
    private var error: String? = null
    private var request: Job? = null
    private var method = "TIEN_MAT"
    private var cash = ""
    private var reference = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        method = savedInstanceState?.getString("method") ?: "TIEN_MAT"
        cash = savedInstanceState?.getString("cash").orEmpty()
        reference = savedInstanceState?.getString("receipt_reference").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("method", method)
        outState.putString("cash", cash)
        outState.putString("receipt_reference", reference)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onPause() {
        request?.cancel()
        busy = null
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        busy?.let {
            emptyState(it)
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        val issued = issuedId
        if (issued != null) {
            button("Xem hóa đơn đã phát hành", primary = true) {
                navigator.navigateTo(IssuedInvoicesFragment.forDetail(issued))
            }
            return
        }
        button("Tải lại hóa đơn nháp") { reload() }
        val data = draft ?: return
        recordCard(requireContext(), data.maHoaDon, "Nháp", Tone.WARNING) {
            valueRow("Mã phiếu", data.maDatSan)
            valueRow("Khách hàng", data.hoTen)
            valueRow("Sân", data.tenSan)
            valueRow("Bắt đầu", data.batDauDat.sqlDateTimeLabel())
            valueRow("Kết thúc", data.ketThucDat.sqlDateTimeLabel())
            invoiceTotals(data.tienSan, data.tienDichVu, data.tienSanPham, data.tongTien, data.tienCocDaThu)
            valueRow("Còn phải thu", data.conPhaiThu.vnd(), emphasized = true)
            data.caDangTruc?.let { valueRow("Ca trực", "${it.tenCa} · Quầy ${it.quay}") }
        }
        invoiceLines(data.lines)
        when {
            data.trangThaiPhieu != "CHO_TAT_TOAN" -> notice("Xác nhận trả sân trước khi tất toán tại quầy.", Tone.INFO)
            data.caDangTruc == null -> notice("Cần ca đã công bố đang trực của bạn để tất toán.")
            !data.coTheTatToan -> notice("Hóa đơn hiện chưa đủ điều kiện tất toán.")
            data.conPhaiThu == 0L -> button("Xác nhận tất toán không thu thêm", primary = true) {
                confirm("Xác nhận tất toán", "Tiền cọc đã đủ thanh toán hóa đơn này.") {
                    settle(data, "TIEN_MAT", null)
                }
            }
            else -> paymentForm(data)
        }
    }

    private fun WorkspaceContent.paymentForm(data: ReceptionInvoiceDraft) {
        val methods = listOf("TIEN_MAT", "NGAN_HANG", "VI_DIEN_TU")
        filters(requireContext(), methods.map { it.paymentMethodLabel() }, methods.indexOf(method)) {
            val next = methods[it]
            if (method != next) {
                method = next
                reference = ""
                render()
            }
        }

        val receipt = input("Mã biên nhận thực tế", reference).apply {
            filters = arrayOf(android.text.InputFilter.LengthFilter(80))
            doAfterTextChanged { reference = it?.toString().orEmpty() }
        }
        val cashPayment = method == "TIEN_MAT"
        if (cashPayment) {
            val tender = input("Tiền khách đưa (đồng)", cash, numeric = true)
            val change = AppCompatTextView(requireContext())
            add(change, gap = 8)
            val updateChange = {
                val received = cash.toLongOrNull()
                change.text = if (received != null && received >= data.conPhaiThu)
                    "Tiền thừa trả khách ${(received - data.conPhaiThu).vnd()}"
                else "Nhập số tiền thực tế đã nhận."
            }
            updateChange()
            tender.doAfterTextChanged {
                cash = it?.toString().orEmpty()
                updateChange()
            }
            button("Xác nhận đã thu tiền mặt", primary = true) {
                val received = cash.trim().toLongOrNull()
                val ref = reference.trim()
                if (received == null || received < data.conPhaiThu) {
                    tender.error = "Cần nhận tối thiểu ${data.conPhaiThu.vnd()}."
                    return@button
                }
                if (!validReceipt(ref)) {
                    receipt.error = "Mã biên nhận cần từ 1 đến 80 ký tự ASCII."
                    return@button
                }
                confirm("Xác nhận tất toán",
                    "Ghi thu ${data.conPhaiThu.vnd()} theo biên nhận $ref. Trả lại ${(received - data.conPhaiThu).vnd()} tiền thừa.") {
                    settle(data, "TIEN_MAT", ref)
                }
            }
        } else {
            paragraph("Chỉ đối chiếu giao dịch đã được xác nhận trong SQL Server.")
            button("Đối chiếu giao dịch") {
                val ref = reference.trim()
                if (!validReceipt(ref)) {
                    receipt.error = "Mã tham chiếu cần từ 1 đến 80 ký tự ASCII."
                    return@button
                }
                val selected = method
                confirm("Đối chiếu thanh toán", "Kiểm tra giao dịch $ref cho số tiền ${data.conPhaiThu.vnd()}?") {
                    settle(data, selected, ref)
                }
            }
        }
    }

    private fun validReceipt(value: String) = value.length in 1..80 && value.all { it in ' '..'~' }

    private fun reload() {
        if (busy != null || session.current.role != role) return
        request?.cancel()
        error = null
        busy = "Đang tải hóa đơn nháp…"
        draft = null
        issuedId = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            readStatus()
            busy = null
            render()
        }
    }

    private suspend fun readStatus() {
        when (val result = InvoiceRepository.draft(id)) {
            is AuthResult.Success -> {
                draft = result.data
                if (draft == null) error = AuthRepository.invalidResponse().message
            }
            is AuthResult.Failure -> {
                if (result.code == "INVOICE_ALREADY_ISSUED") {
                    val ended = (ReceptionRepository.booking(id) as? AuthResult.Success<ReceptionBookingDetail>)
                        ?.data?.invoice
                    issuedId = ended?.takeIf { it.trangThai == "DA_LAP" }?.maHoaDon
                }
                if (issuedId == null) error = result.message
            }
        }
    }

    private fun settle(data: ReceptionInvoiceDraft, payment: String, ref: String?) {
        if (busy != null || session.current.role != role) return
        val command = ReceptionSettleRequest(
            data.tienSan, data.tienDichVu, data.tienSanPham, data.tienCocDaThu, data.conPhaiThu,
            payment, ref, payment == "TIEN_MAT" && data.conPhaiThu > 0
        )
        busy = "Đang đối chiếu và tất toán…"
        draft = null
        error = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            when (val result = InvoiceRepository.settle(id, command)) {
                is AuthResult.Failure -> {
                    error = result.message
                    if (result.code == "INVOICE_CHANGED") cash = ""
                    readStatus()
                }
                is AuthResult.Success -> {
                    val invoice = result.data
                    if (invoice != null) {
                        parentFragmentManager.popBackStack()
                        navigator.navigateTo(IssuedInvoicesFragment.forDetail(invoice.invoice.maHoaDon))
                        return@launch
                    }
                    error = AuthRepository.invalidResponse().message
                    readStatus()
                }
            }
            busy = null
            render()
        }
    }

    companion object {
        fun forBooking(id: String) = SettlementFragment().apply {
            arguments = Bundle().apply { putString("booking_id", id) }
        }
    }
}
