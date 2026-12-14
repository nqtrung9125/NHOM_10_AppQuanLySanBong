package com.nhom10.appquanlysanbong.ui.management

import android.content.Context
import android.os.Bundle
import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ManagementInvoiceRepository
import com.nhom10.appquanlysanbong.data.remote.ManagementPayment
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.ReceptionPayment
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.invoices.paymentMethodLabel
import com.nhom10.appquanlysanbong.ui.reception.receptionLookup
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val paymentKinds = listOf("DAT_COC" to "Thu tiền cọc", "TAT_TOAN" to "Tất toán", "HOAN_COC" to "Hoàn cọc")
private val paymentStates = listOf(
    "CHO_XU_LY" to "Chờ xử lý", "DA_DUYET" to "Đã duyệt", "THANH_CONG" to "Thành công",
    "TU_CHOI" to "Từ chối", "THAT_BAI" to "Thất bại"
)

internal class ManagerPaymentsFragment : WorkspaceFragment() {
    override val role = Role.MANAGER
    override val title = "Giao dịch thanh toán"
    private var keyword = ""
    private var kind: String? = null
    private var state: String? = null
    private var page = 1
    private var results: LinearLayout? = null
    private var request: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = savedInstanceState ?: return
        keyword = saved.getString("keyword").orEmpty()
        kind = saved.getString("kind")
        state = saved.getString("state")
        page = saved.getInt("page", 1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("keyword", keyword)
        outState.putString("kind", kind)
        outState.putString("state", state)
        outState.putInt("page", page)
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
        results = null
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        receptionLookup(requireContext(), keyword, "Mã giao dịch, mã tham chiếu, hóa đơn hoặc phiếu",
            onChange = {
                keyword = it
                page = 1
                load(350)
            }, submit = {
                keyword = it
                page = 1
                load()
            })
        button("Loại giao dịch · ${paymentKinds.find { it.first == kind }?.second ?: "Tất cả"}") {
            chooseManagementFilter("Loại giao dịch", paymentKinds, kind) { kind = it; refresh() }
        }
        button("Trạng thái · ${paymentStates.find { it.first == state }?.second ?: "Tất cả"}") {
            chooseManagementFilter("Trạng thái giao dịch", paymentStates, state) { state = it; refresh() }
        }
        val panel = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        results = panel
        add(panel)
    }

    private fun refresh() {
        page = 1
        render()
        load()
    }

    private fun load(waitMillis: Long = 0) {
        val panel = results ?: return
        if (session.current.role != role) return
        request?.cancel()
        panel.removeAllViews()
        WorkspaceContent(panel).emptyState("Đang tải giao dịch…")
        request = viewLifecycleOwner.lifecycleScope.launch {
            if (waitMillis > 0) delay(waitMillis)
            val result = ManagementInvoiceRepository.payments(keyword, kind, state, page)
            if (results !== panel) return@launch
            panel.removeAllViews()
            WorkspaceContent(panel).apply {
                val data = (result as? AuthResult.Success<ReceptionPage<ManagementPayment>>)?.data
                if (data == null) {
                    notice((result as? AuthResult.Failure)?.message ?: AuthRepository.invalidResponse().message, Tone.DANGER)
                    button("Thử lại") { load() }
                    return@apply
                }
                if (data.items.isEmpty()) emptyState("Không tìm thấy giao dịch phù hợp.")
                data.items.forEach { row ->
                    managementPaymentCard(panel.context, row.payment, openRefund = ::openRefund) {
                        valueRow("Hóa đơn", row.maHoaDon)
                        valueRow("Phiếu đặt", row.maDatSan)
                        button("Mở hóa đơn") {
                            navigator.navigateTo(ManagerInvoiceDetailsFragment.forInvoice(row.maHoaDon))
                        }
                    }
                }
                receptionPageNavigation(data.page, data.hasMore) { page = it; load() }
            }
        }
    }

    private fun openRefund(id: String) = navigator.navigateTo(ManagerRefundDetailsFragment.forRefund(id))
}

internal fun WorkspaceContent.managementPaymentCard(context: Context, payment: ReceptionPayment,
                                                     openRefund: (String) -> Unit,
                                                     related: WorkspaceContent.() -> Unit = {}) {
    val kind = paymentKinds.find { it.first == payment.loaiThanhToan }?.second ?: payment.loaiThanhToan
    val state = paymentStates.find { it.first == payment.trangThai }?.second ?: payment.trangThai
    val tone = when (payment.trangThai) {
        "THANH_CONG", "DA_DUYET" -> Tone.SUCCESS
        "CHO_XU_LY" -> Tone.WARNING
        "TU_CHOI", "THAT_BAI" -> Tone.DANGER
        else -> Tone.NEUTRAL
    }
    recordCard(context, kind, state, tone) {
        valueRow("Mã giao dịch", payment.maThanhToan)
        valueRow("Số tiền", payment.soTien.vnd())
        valueRow("Phương thức", payment.phuongThuc.paymentMethodLabel())
        valueRow("Thời điểm tạo", payment.thoiDiem.sqlDateTimeLabel())
        payment.thoiDiemHoanTat?.let { valueRow("Hoàn tất lúc", it.sqlDateTimeLabel()) }
        payment.maThamChieu?.let { valueRow("Mã tham chiếu", it) }
        payment.maThanhToanGoc?.let { valueRow("Giao dịch gốc", it) }
        related()
        if (payment.loaiThanhToan == "HOAN_COC") button("Mở yêu cầu hoàn cọc") {
            openRefund(payment.maThanhToan)
        }
    }
}
