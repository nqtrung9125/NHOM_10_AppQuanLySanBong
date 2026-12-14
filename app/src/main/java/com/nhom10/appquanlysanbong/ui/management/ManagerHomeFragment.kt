package com.nhom10.appquanlysanbong.ui.management

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ManagementDashboard
import com.nhom10.appquanlysanbong.data.remote.ManagementDashboardRepository
import com.nhom10.appquanlysanbong.data.remote.ManagementLiveTotals
import com.nhom10.appquanlysanbong.data.remote.ManagementStaffRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.DashboardStat
import com.nhom10.appquanlysanbong.ui.common.StaffAction
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.actionGrid
import com.nhom10.appquanlysanbong.ui.common.occupancy
import com.nhom10.appquanlysanbong.ui.common.statistics
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.reception.CourtOperationsFragment
import com.nhom10.appquanlysanbong.data.remote.NotificationRepository
import com.nhom10.appquanlysanbong.ui.auth.ChangePasswordFragment
import com.nhom10.appquanlysanbong.ui.notifications.NotificationsFragment
import com.nhom10.appquanlysanbong.ui.reception.ReceptionProfileFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

class ManagerHomeFragment : WorkspaceFragment() {
    override val role = Role.MANAGER
    override val home = true
    protected override val tabs = Page.entries.map { StaffTab(it.label, it.icon) }
    private val page get() = Page.entries[selectedTab]
    override val title get() = page.title
    private var selectedDay: String? = null
    private var serverToday: String? = null
    private var dashboard: ManagementDashboard? = null
    private var pendingSwaps: Int? = null
    private var swapQueueUnavailable = false
    private var failure: String? = null
    private var request: Job? = null
    private var unreadCount: Int? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (savedInstanceState != null) selectedDay = savedInstanceState.getString("dashboard_day")
        dashboard = null
        failure = null
        super.onViewCreated(view, savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        refreshPage()
    }

    override fun onPause() {
        request?.cancel()
        super.onPause()
    }

    override fun onTabChanged() = refreshPage()

    override fun onTabClick(index: Int) {
        when (index) {
            Page.BOOKINGS.ordinal -> navigator.navigateTo(ManagerBookingsFragment())
            Page.REFUNDS.ordinal -> navigator.navigateTo(ManagerRefundsFragment())
            Page.INVOICES.ordinal -> navigator.navigateTo(ManagerInvoicesFragment())
            else -> super.onTabClick(index)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("dashboard_day", selectedDay)
    }

    override fun WorkspaceContent.content() {
        when (page) {
            Page.OVERVIEW -> overview()
            Page.BOOKINGS -> button("Mở lịch đặt và tra cứu") { navigator.navigateTo(ManagerBookingsFragment()) }
            Page.REFUNDS -> button("Mở yêu cầu hoàn cọc") { navigator.navigateTo(ManagerRefundsFragment()) }
            Page.INVOICES -> button("Mở hóa đơn") { navigator.navigateTo(ManagerInvoicesFragment()) }
            Page.ACCOUNT -> staffAccount {
                button("Thông tin cá nhân") { navigator.navigateTo(ReceptionProfileFragment.forManager()) }
                button(unreadCount?.let { "Thông báo · $it chưa đọc" } ?: "Thông báo") {
                    navigator.navigateTo(NotificationsFragment.forManager())
                }
                button("Đổi mật khẩu") { navigator.navigateTo(ChangePasswordFragment()) }
            }
        }
    }

    private fun refreshPage() {
        request?.cancel()
        if (session.current.role != role) return
        if (page == Page.ACCOUNT) {
            unreadCount = null
            render()
            request = viewLifecycleOwner.lifecycleScope.launch {
                val result = NotificationRepository.unreadCount()
                unreadCount = (result as? AuthResult.Success<Int>)?.data
                render()
            }
            return
        }
        if (page != Page.OVERVIEW) return
        dashboard = null
        failure = null
        pendingSwaps = null
        swapQueueUnavailable = false
        render()
        val date = selectedDay
        request = viewLifecycleOwner.lifecycleScope.launch {
            when (val result = ManagementDashboardRepository.dashboard(date)) {
                is AuthResult.Success -> {
                    dashboard = result.data
                    serverToday = result.data?.ngayHienTai ?: serverToday
                    if (result.data == null) failure = "Máy chủ chưa trả dữ liệu tổng quan."
                }
                is AuthResult.Failure -> failure = result.message
            }
            render()
            if (dashboard?.hienTai != null) {
                pendingSwaps = countPendingSwaps()
                swapQueueUnavailable = pendingSwaps == null
                render()
            }
        }
    }

    private suspend fun countPendingSwaps(): Int? {
        val requests = mutableSetOf<String>()
        var pageNumber = 1
        while (true) {
            val data = when (val result = ManagementStaffRepository.swaps("CHO_DUYET", pageNumber)) {
                is AuthResult.Success -> result.data ?: return null
                is AuthResult.Failure -> return null
            }
            val before = requests.size
            data.items.forEach { requests.add(it.maYeuCau) }
            if (!data.hasMore) return requests.size
            if (requests.size == before) return null
            pageNumber++
        }
    }

    private fun chooseDashboardDay() {
        val initial = selectedDay ?: serverToday
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"))
        if (initial != null) {
            val (year, month, day) = initial.split("-").map(String::toInt)
            calendar.set(year, month - 1, day)
        }
        DatePickerDialog(requireContext(), { _, year, month, day ->
            selectedDay = String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, day)
            refreshPage()
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun WorkspaceContent.overview() {
        val context = requireContext()
        val data = dashboard
        val date = data?.ngay ?: selectedDay
        val displayDate = date?.split("-")?.asReversed()?.joinToString("/") ?: "Hôm nay"
        button("Chọn ngày · $displayDate") { chooseDashboardDay() }
        if (selectedDay != null) button("Về hôm nay") {
            selectedDay = null
            refreshPage()
        }
        if (data == null) {
            val error = failure
            if (error == null) paragraph("Đang tải tổng quan…")
            else {
                notice(error)
                button("Thử lại") { refreshPage() }
            }
            approvals(null)
            operationsActions()
            return
        }

        heading("Thu chi trong ngày")
        statistics(context,
            DashboardStat(data.thuChi.tongThu.vnd(), "Tổng thu", icon = R.drawable.ic_status_money),
            DashboardStat(data.thuChi.thuRong.vnd(), "Thu ròng", icon = R.drawable.ic_status_money,
                tone = if (data.thuChi.thuRong < 0) Tone.DANGER else Tone.SUCCESS)
        )
        approvals(data.hienTai)
        operationsActions()

        card("Chi tiết thu chi") {
            valueRow("Thu tiền cọc", data.thuChi.thuCoc.vnd())
            valueRow("Thu tất toán", data.thuChi.thuTatToan.vnd())
            valueRow("Chi hoàn cọc", data.thuChi.chiHoanCoc.vnd())
            button("Báo cáo thu chi", primary = true) {
                navigator.navigateTo(ManagerCashFlowFragment.forDay(data.ngay))
            }
        }
        card("Lịch đặt trong ngày") {
            valueRow("Lượt đặt có hiệu lực", data.luotDat.toString())
            valueRow("Tỷ lệ lấp đầy", percentLabel(data.lapDay.tyLe))
            paragraph(if (data.hienTai == null) "Theo lịch giá có hiệu lực của ngày đã chọn."
                else "Theo lịch giá có hiệu lực, loại sân đang bảo trì hoặc tạm đóng.")
        }
        val live = data.hienTai
        if (live == null) paragraph("Số liệu vận hành trực tiếp chỉ hiển thị khi xem ngày hiện tại.")
        else liveOverview(live)

        card("Lấp đầy từng sân") {
            if (data.lapDay.san.isEmpty()) paragraph("Chưa có sân trong danh mục.")
            data.lapDay.san.forEach { court ->
                val percent = court.tyLe
                if (percent == null) valueRow(court.tenSan, "Không có dữ liệu")
                else occupancy(context, court.tenSan, percent.roundToInt()).qlMetricValue.text = percentLabel(percent)
            }
        }
        button("Tải lại") { refreshPage() }
    }

    private fun WorkspaceContent.approvals(live: ManagementLiveTotals?) {
        heading("Chờ xử lý")
        statistics(requireContext(),
            DashboardStat(live?.choHoanCoc?.toString() ?: "—", "Hoàn cọc",
                spokenValue = if (live == null) "Chưa có số liệu" else null,
                icon = R.drawable.ic_status_money, tone = if (live == null) Tone.NEUTRAL else Tone.WARNING,
                onClick = { navigator.navigateTo(ManagerRefundsFragment()) }),
            DashboardStat(pendingSwaps?.toString() ?: "—", "Đổi ca",
                spokenValue = if (pendingSwaps == null) "Chưa có số liệu" else null,
                icon = R.drawable.ic_status_calendar, tone = if (pendingSwaps == null) Tone.NEUTRAL else Tone.WARNING,
                onClick = { navigator.navigateTo(ManagerSwapRequestsFragment()) })
        )
        if (swapQueueUnavailable) paragraph("Chưa tải được số yêu cầu đổi ca.")
    }

    private fun WorkspaceContent.operationsActions() {
        actionGrid(requireContext(), "Vận hành",
            StaffAction("Lịch làm việc", R.drawable.ic_status_calendar, "Xem lịch và phân ca") {
                navigator.navigateTo(ManagerWorkScheduleFragment())
            },
            StaffAction("Tình trạng sân", R.drawable.ic_status_court, "Xem tình trạng thực tế") {
                navigator.navigateTo(CourtOperationsFragment.forRole(role))
            }
        )
    }

    private fun WorkspaceContent.liveOverview(live: ManagementLiveTotals) {
        heading("Tình trạng sân hiện tại")
        statistics(requireContext(),
            DashboardStat(live.tongSan.toString(), "Tổng số sân"),
            DashboardStat(live.dangSuDung.toString(), "Đang sử dụng", tone = Tone.INFO),
            DashboardStat(live.conTrong.toString(), "Còn trống", tone = Tone.SUCCESS),
            DashboardStat(live.coLich.toString(), "Có lịch"),
            DashboardStat(live.baoTri.toString(), "Bảo trì", tone = Tone.DANGER),
            DashboardStat(live.tamDong.toString(), "Tạm đóng", tone = Tone.NEUTRAL)
        )
        card("Các mục đang chờ") {
            valueRow("Phiếu đang chờ cọc", live.choCoc.toString())
            valueRow("Tin pass đang mở", live.tinPassDangMo.toString())
        }
    }

    private fun percentLabel(percent: Double?): String {
        if (percent == null) return "Không có dữ liệu"
        val format = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).apply {
            maximumFractionDigits = 1
        }
        return "${format.format(percent)}%"
    }

    private enum class Page(val label: String, val title: String, val icon: Int) {
        OVERVIEW("Tổng quan", "Tổng quan quản lý", R.drawable.ic_home),
        BOOKINGS("Lịch đặt", "Lịch đặt sân", R.drawable.ic_history),
        REFUNDS("Hoàn cọc", "Xử lý hoàn cọc", R.drawable.ic_check),
        ACCOUNT("Cá nhân", "Tài khoản quản lý", R.drawable.ic_person),
        INVOICES("Hóa đơn", "Hóa đơn quản lý", R.drawable.ic_kh_split_bill_info)
    }
}
