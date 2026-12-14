package com.nhom10.appquanlysanbong.ui.management

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ManagementRefundItem
import com.nhom10.appquanlysanbong.data.remote.ManagementRefundRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.reception.receptionLookup
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.sqlDateLabel
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal enum class RefundStatus(val label: String, val tone: Tone) {
    CHO_XU_LY("Chờ xử lý", Tone.WARNING),
    DA_DUYET("Đã duyệt · Chờ chuyển tiền", Tone.SUCCESS),
    TU_CHOI("Đã từ chối", Tone.DANGER),
    THANH_CONG("Đã hoàn tiền", Tone.SUCCESS)
}

class ManagerRefundsFragment : WorkspaceFragment() {
    override val title = "Yêu cầu hoàn cọc"
    override val role = Role.MANAGER
    private var keyword = ""
    private var status: RefundStatus? = RefundStatus.CHO_XU_LY
    private var from: String? = null
    private var through: String? = null
    private var page = 1
    private var panel: LinearLayout? = null
    private var request: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = savedInstanceState ?: return
        keyword = state.getString("q").orEmpty()
        status = RefundStatus.entries.firstOrNull { it.name == state.getString("status") }
        from = state.getString("from")
        through = state.getString("through")
        page = state.getInt("page", 1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("q", keyword)
        outState.putString("status", status?.name)
        outState.putString("from", from)
        outState.putString("through", through)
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
        panel = null
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        receptionLookup(requireContext(), keyword, "Tên khách, mã phiếu hoặc mã giao dịch",
            onChange = { keyword = it; page = 1; load(350) },
            submit = { keyword = it; page = 1; load() })
        button("Trạng thái · ${status?.label ?: "Tất cả"}") {
            val choices = listOf("Tất cả") + RefundStatus.entries.map { it.label }
            AlertDialog.Builder(requireContext()).setTitle("Trạng thái yêu cầu")
                .setSingleChoiceItems(choices.toTypedArray(), (status?.ordinal ?: -1) + 1) { dialog, selected ->
                    dialog.dismiss()
                    status = RefundStatus.entries.getOrNull(selected - 1)
                    refresh()
                }.setNegativeButton("Đóng", null).show()
        }
        button("Từ ngày gửi · ${from?.sqlDateLabel() ?: "Chọn ngày"}") {
            chooseDay(from) { from = it; refresh() }
        }
        button("Đến ngày gửi · ${through?.sqlDateLabel() ?: "Chọn ngày"}") {
            chooseDay(through) { through = it; refresh() }
        }
        if (from != null || through != null) button("Bỏ lọc ngày") {
            from = null
            through = null
            refresh()
        }
        val results = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        panel = results
        add(results)
    }

    private fun refresh() {
        page = 1
        render()
        load()
    }

    private fun chooseDay(value: String?, selected: (String) -> Unit) {
        val today = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"))
        val date = value?.split('-')?.map(String::toInt)
        DatePickerDialog(requireContext(), { _, year, month, day ->
            selected(String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, day))
        }, date?.get(0) ?: today.get(Calendar.YEAR), date?.get(1)?.minus(1) ?: today.get(Calendar.MONTH),
            date?.get(2) ?: today.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun load(waitMillis: Long = 0) {
        request?.cancel()
        val results = panel ?: return
        if (session.current.role != role) return
        results.removeAllViews()
        WorkspaceContent(results).emptyState("Đang tải yêu cầu hoàn cọc…")
        request = viewLifecycleOwner.lifecycleScope.launch {
            if (waitMillis > 0) delay(waitMillis)
            val result = ManagementRefundRepository.list(keyword, status?.name, from, through, page)
            if (panel !== results) return@launch
            results.removeAllViews()
            WorkspaceContent(results).apply {
                val data = (result as? AuthResult.Success<ReceptionPage<ManagementRefundItem>>)?.data
                if (data == null) {
                    notice((result as? AuthResult.Failure)?.message ?: AuthRepository.invalidResponse().message, Tone.DANGER)
                    button("Thử lại") { load() }
                } else {
                    if (data.items.isEmpty()) emptyState("Không tìm thấy yêu cầu hoàn cọc.")
                    data.items.forEach { row ->
                        val state = RefundStatus.entries.firstOrNull { it.name == row.trangThai }
                        recordCard(results.context, row.maThanhToan, state?.label ?: row.trangThai, state?.tone ?: Tone.NEUTRAL) {
                            refundSummary(row)
                            button("Xem yêu cầu") { navigator.navigateTo(ManagerRefundDetailsFragment.forRefund(row.maThanhToan)) }
                        }
                    }
                    receptionPageNavigation(data.page, data.hasMore) { page = it; load() }
                }
            }
        }
    }
}

internal fun WorkspaceContent.refundSummary(row: ManagementRefundItem) {
    valueRow("Mã phiếu", row.maDatSan)
    valueRow("Mã hóa đơn", row.maHoaDon)
    valueRow("Khách hàng", row.hoTen, icon = R.drawable.ic_person)
    valueRow("Sân", row.tenSan, icon = R.drawable.ic_status_court)
    valueRow("Giờ đặt", "${row.batDauDat.sqlDateTimeLabel()} – ${row.ketThucDat.substringAfter('T').take(5)}",
        icon = R.drawable.ic_status_clock)
    row.thoiDiemHuy?.let { valueRow("Thời điểm hủy", it.sqlDateTimeLabel()) }
    row.lyDoHuy?.let { valueRow("Lý do hủy", it) }
    valueRow("Ngày gửi", row.thoiDiem.sqlDateTimeLabel())
    valueRow("Cọc đã thu", row.tienCocDaThu.vnd())
    valueRow("Đề nghị hoàn", row.soTienDeNghi?.vnd() ?: "Không có dữ liệu")
    row.soTienDuyet?.let { valueRow("Được duyệt", it.vnd()) }
    row.tenNVDuyet?.let { valueRow("Người xử lý", "$it · ${row.maNVDuyet.orEmpty()}") }
}
