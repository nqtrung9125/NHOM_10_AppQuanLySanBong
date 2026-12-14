package com.nhom10.appquanlysanbong.ui.management

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CourtOperationsRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.data.remote.ManagementInvoiceRepository
import com.nhom10.appquanlysanbong.data.remote.ManagementInvoiceSummary
import com.nhom10.appquanlysanbong.data.remote.ReceptionCourt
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

internal enum class InvoiceStatus(val label: String, val tone: Tone) {
    NHAP("Nháp", Tone.WARNING), DA_LAP("Đã phát hành", Tone.SUCCESS), DA_HUY("Đã hủy", Tone.NEUTRAL)
}

internal class ManagerInvoicesFragment : WorkspaceFragment() {
    override val role = Role.MANAGER
    override val title = "Hóa đơn"
    private var keyword = ""
    private var status: String? = null
    private var from: String? = null
    private var through: String? = null
    private var sport: String? = null
    private var court: String? = null
    private var page = 1
    private var results: LinearLayout? = null
    private var filterPanel: LinearLayout? = null
    private var courts: List<ReceptionCourt>? = null
    private var sportCatalog: List<ReceptionSport>? = null
    private var courtError: String? = null
    private var request: Job? = null
    private var catalogRequest: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = savedInstanceState ?: return
        keyword = state.getString("q").orEmpty()
        status = state.getString("status")
        from = state.getString("from")
        through = state.getString("through")
        sport = state.getString("sport")
        court = state.getString("court")
        page = state.getInt("page", 1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("q", keyword)
        outState.putString("status", status)
        outState.putString("from", from)
        outState.putString("through", through)
        outState.putString("sport", sport)
        outState.putString("court", court)
        outState.putInt("page", page)
    }

    override fun onResume() {
        super.onResume()
        if (courts == null) loadCourts()
        load()
    }

    override fun onPause() {
        request?.cancel()
        catalogRequest?.cancel()
        super.onPause()
    }

    override fun onDestroyView() {
        results = null
        filterPanel = null
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        button("Tra cứu giao dịch") { navigator.navigateTo(ManagerPaymentsFragment()) }
        receptionLookup(requireContext(), keyword, "Mã hóa đơn, mã phiếu, tên, số điện thoại hoặc sân",
            onChange = {
                keyword = it
                page = 1
                load(350)
            }, submit = {
                keyword = it
                page = 1
                load()
            })
        button("Trạng thái · ${InvoiceStatus.entries.find { it.name == status }?.label ?: "Tất cả"}") {
            chooseManagementFilter("Trạng thái hóa đơn", InvoiceStatus.entries.map { it.name to it.label }, status) {
                status = it
                refresh()
            }
        }
        button("Ngày lập từ · ${from?.sqlDateLabel() ?: "Chọn ngày"}") {
            chooseDay(from) { from = it; refresh() }
        }
        button("Ngày lập đến · ${through?.sqlDateLabel() ?: "Chọn ngày"}") {
            chooseDay(through) { through = it; refresh() }
        }
        if (from != null || through != null) button("Bỏ lọc ngày") {
            from = null
            through = null
            refresh()
        }
        val filters = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        filterPanel = filters
        add(filters, gap = 0)
        showCourtFilters()
        val panel = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        results = panel
        add(panel)
    }

    private fun chooseDay(value: String?, selected: (String) -> Unit) {
        val today = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"))
        val date = value?.split('-')?.map(String::toInt)
        DatePickerDialog(requireContext(), { _, year, month, day ->
            selected(String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, day))
        }, date?.get(0) ?: today.get(Calendar.YEAR), date?.get(1)?.minus(1) ?: today.get(Calendar.MONTH),
            date?.get(2) ?: today.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun loadCourts() {
        if (filterPanel == null || session.current.role != role) return
        catalogRequest?.cancel()
        courtError = null
        showCourtFilters()
        catalogRequest = viewLifecycleOwner.lifecycleScope.launch {
            val sportResult = SportCatalogRepository.sports()
            sportCatalog = (sportResult as? AuthResult.Success<List<ReceptionSport>>)?.data
            when (val result = CourtOperationsRepository.courts(null, null)) {
                is AuthResult.Failure -> courtError = result.message
                is AuthResult.Success -> {
                    courts = result.data?.items
                    if (courts == null) courtError = AuthRepository.invalidResponse().message
                }
            }
            showCourtFilters()
        }
    }

    private fun showCourtFilters() {
        val panel = filterPanel ?: return
        panel.removeAllViews()
        WorkspaceContent(panel).apply {
            val data = courts
            if (data == null) {
                val error = courtError
                if (error == null) paragraph("Đang tải danh mục môn và sân…")
                else {
                    notice(error, Tone.DANGER)
                    button("Thử lại bộ lọc môn và sân") { loadCourts() }
                }
                return
            }
            val sports = sportCatalog?.map { it.maMon to it.tenMon }
                ?: data.distinctBy { it.maMon }.map { it.maMon to it.tenMon }
            button("Môn · ${sports.find { it.first == sport }?.second ?: sport ?: "Tất cả"}") {
                chooseManagementFilter("Môn thể thao", sports, sport) { selected ->
                    sport = selected
                    if (selected != null && data.none { it.maSan == court && it.maMon == selected }) court = null
                    refresh()
                }
            }
            val eligible = data.filter { sport == null || it.maMon == sport }.map { it.maSan to it.tenSan }
            button("Sân · ${eligible.find { it.first == court }?.second ?: court ?: "Tất cả"}") {
                chooseManagementFilter("Sân", eligible, court) { court = it; refresh() }
            }
        }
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
        WorkspaceContent(panel).emptyState("Đang tải hóa đơn…")
        request = viewLifecycleOwner.lifecycleScope.launch {
            if (waitMillis > 0) delay(waitMillis)
            val result = ManagementInvoiceRepository.invoices(keyword, status, from, through, sport, court, page)
            if (results !== panel) return@launch
            panel.removeAllViews()
            WorkspaceContent(panel).apply {
                val data = (result as? AuthResult.Success<ReceptionPage<ManagementInvoiceSummary>>)?.data
                if (data == null) {
                    notice((result as? AuthResult.Failure)?.message ?: AuthRepository.invalidResponse().message, Tone.DANGER)
                    button("Thử lại") { load() }
                    return@apply
                }
                if (data.items.isEmpty()) emptyState("Không tìm thấy hóa đơn phù hợp.")
                data.items.forEach { invoice ->
                    val state = InvoiceStatus.entries.find { it.name == invoice.trangThai }
                    recordCard(panel.context, invoice.maHoaDon, state?.label ?: invoice.trangThai, state?.tone ?: Tone.NEUTRAL) {
                        invoiceSummary(invoice)
                        button("Xem hóa đơn") {
                            navigator.navigateTo(ManagerInvoiceDetailsFragment.forInvoice(invoice.maHoaDon))
                        }
                    }
                }
                receptionPageNavigation(data.page, data.hasMore) { page = it; load() }
            }
        }
    }
}

internal fun WorkspaceContent.invoiceSummary(invoice: ManagementInvoiceSummary) {
    valueRow("Mã phiếu", invoice.maDatSan)
    valueRow("Khách hàng", invoice.hoTen)
    valueRow("Sân", "${invoice.tenSan} · ${invoice.maSan}")
    valueRow("Môn", invoice.tenMon)
    valueRow("Ngày lập", invoice.ngayLap.sqlDateTimeLabel())
    valueRow("Ngày phát hành", invoice.ngayPhatHanh?.sqlDateTimeLabel() ?: "—")
    valueRow("Nhân viên lập hóa đơn", invoice.tenNVLap?.let { "$it · ${invoice.maNVLap.orEmpty()}" } ?: "Chưa ghi nhận")
    valueRow(if (invoice.trangThai == "NHAP") "Tổng tạm tính" else "Tổng hóa đơn",
        invoice.tongTien?.vnd() ?: "Không áp dụng", emphasized = true)
}

internal fun Fragment.chooseManagementFilter(title: String, options: List<Pair<String, String>>, selected: String?,
                                              apply: (String?) -> Unit) {
    val position = if (selected == null) 0 else options.indexOfFirst { it.first == selected }.let {
        if (it == -1) -1 else it + 1
    }
    AlertDialog.Builder(requireContext()).setTitle(title)
        .setSingleChoiceItems((listOf("Tất cả") + options.map { it.second }).toTypedArray(), position) { dialog, index ->
            dialog.dismiss()
            apply(options.getOrNull(index - 1)?.first)
        }.setNegativeButton("Đóng", null).show()
}
