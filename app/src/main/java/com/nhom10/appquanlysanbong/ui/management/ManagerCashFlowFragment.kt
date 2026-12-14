package com.nhom10.appquanlysanbong.ui.management

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CashFlowAmounts
import com.nhom10.appquanlysanbong.data.remote.CashFlowReport
import com.nhom10.appquanlysanbong.data.remote.CashFlowReportRepository
import com.nhom10.appquanlysanbong.data.remote.CourtOperationsRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionCourt
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.DashboardStat
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.occupancy
import com.nhom10.appquanlysanbong.ui.common.statistics
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.sqlDateLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal class ManagerCashFlowFragment : WorkspaceFragment() {
    override val role = Role.MANAGER
    override val title = "Báo cáo thu chi"

    private enum class Period(val code: String, val label: String) {
        TODAY("today", "Hôm nay"), WEEK("week", "Tuần này"), MONTH("month", "Tháng này"),
        CUSTOM("custom", "Tùy chọn")
    }
    private enum class Group(val code: String, val label: String) {
        DAY("day", "Ngày"), WEEK("week", "Tuần"), MONTH("month", "Tháng")
    }
    private enum class Table(val label: String) {
        TIMELINE("Theo thời gian"), SPORT("Theo môn"), COURT("Theo sân")
    }

    private var period = Period.TODAY
    private var group = Group.DAY
    private var table = Table.TIMELINE
    private var from: String? = null
    private var through: String? = null
    private var sport: String? = null
    private var court: String? = null
    private var lowestFirst = false
    private var page = 1
    private var report: CashFlowReport? = null
    private var failure: String? = null
    private var catalog: List<ReceptionCourt>? = null
    private var catalogError: String? = null
    private var sportCatalog: List<ReceptionSport>? = null
    private var filterPanel: LinearLayout? = null
    private var tablePanel: LinearLayout? = null
    private var request: Job? = null
    private var catalogRequest: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = savedInstanceState
        if (saved == null) {
            arguments?.getString("day")?.let {
                period = Period.CUSTOM
                from = it
                through = it
            }
            return
        }
        period = Period.entries.find { it.name == saved.getString("period") } ?: Period.TODAY
        group = Group.entries.find { it.name == saved.getString("group") } ?: Group.DAY
        table = Table.entries.find { it.name == saved.getString("table") } ?: Table.TIMELINE
        from = saved.getString("from")
        through = saved.getString("through")
        sport = saved.getString("sport")
        court = saved.getString("court")
        lowestFirst = saved.getBoolean("lowest_first")
        page = saved.getInt("page", 1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("period", period.name)
        outState.putString("group", group.name)
        outState.putString("table", table.name)
        outState.putString("from", from)
        outState.putString("through", through)
        outState.putString("sport", sport)
        outState.putString("court", court)
        outState.putBoolean("lowest_first", lowestFirst)
        outState.putInt("page", page)
    }

    override fun onResume() {
        super.onResume()
        if (catalog == null) loadCatalog()
        load()
    }

    override fun onPause() {
        request?.cancel()
        catalogRequest?.cancel()
        super.onPause()
    }

    override fun onDestroyView() {
        filterPanel = null
        tablePanel = null
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        val context = requireContext()
        tablePanel = null
        filters(context, Period.entries.map { it.label }, period.ordinal) {
            if (it != period.ordinal) {
                period = Period.entries[it]
                refresh()
            }
        }
        if (period == Period.CUSTOM) {
            button("Từ ngày · ${from?.sqlDateLabel() ?: "Chọn ngày"}") {
                chooseDate(from) { from = it; refresh() }
            }
            button("Đến ngày · ${through?.sqlDateLabel() ?: "Chọn ngày"}") {
                chooseDate(through) { through = it; refresh() }
            }
        }
        val controls = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        filterPanel = controls
        add(controls, gap = 0)
        showCatalog()
        button("Nhóm biểu đồ theo · ${group.label}") {
            AlertDialog.Builder(context).setTitle("Nhóm theo thời gian")
                .setSingleChoiceItems(Group.entries.map { it.label }.toTypedArray(), group.ordinal) { dialog, index ->
                    dialog.dismiss()
                    group = Group.entries[index]
                    refresh()
                }.setNegativeButton("Đóng", null).show()
        }
        val rangeIncomplete = period == Period.CUSTOM && (from == null || through == null)
        val issue = failure
        val data = report
        when {
            rangeIncomplete -> emptyState("Chọn ngày bắt đầu và ngày kết thúc để xem báo cáo.")
            issue != null -> {
                notice(issue, Tone.DANGER)
                button("Thử lại") { load() }
            }
            data == null -> emptyState("Đang tải báo cáo thu chi…")
            else -> showReport(data)
        }
    }

    private fun WorkspaceContent.showReport(data: CashFlowReport) {
        val range = data.tongHop.ky
        val amounts = data.tongHop.thuChi
        val context = requireContext()
        heading(dateRange(range.fromDate, range.toDate))
        statistics(context,
            DashboardStat(amounts.tongThu.reportVnd(), "Tổng thu", icon = R.drawable.ic_status_money),
            DashboardStat(amounts.thuRong.reportVnd(), "Thu ròng", icon = R.drawable.ic_status_money,
                tone = if (amounts.thuRong.signum() < 0) Tone.DANGER else Tone.SUCCESS)
        )
        if (!data.tongHop.coGiaoDich) notice("Không có giao dịch hoàn tất trong phạm vi đã chọn.", Tone.INFO)
        card("Dòng tiền theo ${group.label.lowercase(Locale.ROOT)}") {
            cashFlowChart(context, data.theoThoiGian)
        }
        card("Phân bổ thu chi") { cashAmounts(amounts, showTotals = false) }
        button("Tải lại báo cáo") { load() }
        val gross = amounts.tongThu
        val contributingSports = data.theoMon.filter { it.thuChi.tongThu.signum() > 0 }
        if (gross.signum() > 0 && contributingSports.size > 1) card("Tỷ trọng tổng thu theo môn") {
            contributingSports.sortedByDescending { it.thuChi.tongThu }.forEach { item ->
                val percent = item.thuChi.tongThu.multiply(BigDecimal.valueOf(100))
                    .divide(gross, 0, RoundingMode.HALF_UP).toInt()
                occupancy(requireContext(), item.ten, percent)
            }
        }
        heading("Bảng số liệu chi tiết")
        val panel = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        tablePanel = panel
        add(panel)
        showTable(data)
    }

    private fun showTable(data: CashFlowReport) {
        val panel = tablePanel ?: return
        panel.removeAllViews()
        WorkspaceContent(panel).apply {
            filters(panel.context, Table.entries.map { it.label }, table.ordinal) {
                if (it != table.ordinal) {
                    table = Table.entries[it]
                    page = 1
                    showTable(data)
                }
            }
            if (table == Table.COURT) {
                filters(panel.context, listOf("Thu ròng cao nhất", "Thu ròng thấp nhất"), if (lowestFirst) 1 else 0) {
                    val next = it == 1
                    if (lowestFirst != next) {
                        lowestFirst = next
                        page = 1
                        showTable(data)
                    }
                }
            }
            val rows = when (table) {
                Table.TIMELINE -> data.theoThoiGian.map { dateRange(it.fromDate, it.toDate) to it.thuChi }
                Table.SPORT -> data.theoMon.map { it.ten to it.thuChi }
                Table.COURT -> (if (lowestFirst) data.theoSan.asReversed() else data.theoSan)
                    .map { "${it.ten} · ${it.ma}" to it.thuChi }
            }
            if (rows.isEmpty()) {
                emptyState("Không có mục phù hợp với bộ lọc.")
                return@apply
            }
            val lastPage = (rows.size - 1) / TABLE_PAGE_SIZE + 1
            page = page.coerceIn(1, lastPage)
            rows.drop((page - 1) * TABLE_PAGE_SIZE).take(TABLE_PAGE_SIZE).forEach { (label, amounts) ->
                card(label) { cashAmounts(amounts) }
            }
            receptionPageNavigation(page, page < lastPage) {
                page = it
                showTable(data)
            }
        }
    }

    private fun loadCatalog() {
        if (filterPanel == null || session.current.role != role) return
        catalogRequest?.cancel()
        catalogError = null
        showCatalog()
        catalogRequest = viewLifecycleOwner.lifecycleScope.launch {
            val sportResult = SportCatalogRepository.sports()
            sportCatalog = (sportResult as? AuthResult.Success<List<ReceptionSport>>)?.data
            when (val result = CourtOperationsRepository.courts(null, null)) {
                is AuthResult.Failure -> catalogError = result.message
                is AuthResult.Success -> {
                    catalog = result.data?.items
                    if (catalog == null) catalogError = AuthRepository.invalidResponse().message
                }
            }
            showCatalog()
        }
    }

    private fun showCatalog() {
        val panel = filterPanel ?: return
        panel.removeAllViews()
        WorkspaceContent(panel).apply {
            val data = catalog
            if (data == null) {
                val issue = catalogError
                if (issue == null) paragraph("Đang tải danh mục môn và sân…")
                else {
                    notice(issue, Tone.DANGER)
                    button("Thử lại bộ lọc môn và sân") { loadCatalog() }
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
            val courts = data.filter { sport == null || it.maMon == sport }.map { it.maSan to it.tenSan }
            button("Sân · ${courts.find { it.first == court }?.second ?: court ?: "Tất cả"}") {
                chooseManagementFilter("Sân", courts, court) { court = it; refresh() }
            }
        }
    }

    private fun chooseDate(value: String?, selected: (String) -> Unit) {
        val today = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"))
        val initial = (value ?: from ?: through)?.split('-')?.map(String::toInt)
        DatePickerDialog(requireContext(), { _, year, month, day ->
            selected(String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, day))
        }, initial?.get(0) ?: today.get(Calendar.YEAR), initial?.get(1)?.minus(1) ?: today.get(Calendar.MONTH),
            initial?.get(2) ?: today.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun refresh() {
        page = 1
        load()
    }

    private fun load() {
        if (session.current.role != role) return
        request?.cancel()
        report = null
        failure = null
        val custom = period == Period.CUSTOM
        val start = from.takeIf { custom }
        val end = through.takeIf { custom }
        if (start != null && end != null && start > end) failure = "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc."
        render()
        if (failure != null || (custom && (start == null || end == null))) return
        request = viewLifecycleOwner.lifecycleScope.launch {
            when (val result = CashFlowReportRepository.report(period.code, start, end, sport, court, group.code)) {
                is AuthResult.Failure -> failure = result.message
                is AuthResult.Success -> {
                    report = result.data
                    if (report == null) failure = AuthRepository.invalidResponse().message
                }
            }
            render()
        }
    }

    companion object {
        private const val TABLE_PAGE_SIZE = 7

        fun forDay(day: String) = ManagerCashFlowFragment().apply {
            arguments = Bundle().apply { putString("day", day) }
        }
    }
}

private fun dateRange(from: String, through: String): String =
    if (from == through) from.sqlDateLabel() else "${from.sqlDateLabel()} – ${through.sqlDateLabel()}"

private fun WorkspaceContent.cashAmounts(amounts: CashFlowAmounts, showTotals: Boolean = true) {
    valueRow("Thu cọc", amounts.thuCoc.reportVnd())
    valueRow("Thu tất toán", amounts.thuTatToan.reportVnd())
    valueRow("Chi hoàn cọc", amounts.chiHoanCoc.reportVnd())
    if (showTotals) {
        valueRow("Tổng thu", amounts.tongThu.reportVnd())
        valueRow("Thu ròng", amounts.thuRong.reportVnd(), emphasized = true)
    }
}
