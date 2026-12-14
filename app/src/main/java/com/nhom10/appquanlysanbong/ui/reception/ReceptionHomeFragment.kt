package com.nhom10.appquanlysanbong.ui.reception

import android.app.DatePickerDialog
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.NotificationRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionDashboard
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionSchedule
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.auth.ChangePasswordFragment
import com.nhom10.appquanlysanbong.ui.common.StaffAction
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.actionGrid
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.invoices.IssuedInvoicesFragment
import com.nhom10.appquanlysanbong.ui.notifications.NotificationsFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class ReceptionHomeFragment : WorkspaceFragment() {
    override val role = Role.RECEPTION
    override val home = true
    protected override val tabs = Page.entries.map { StaffTab(it.label, it.icon) }
    private val page get() = Page.entries[selectedTab]
    override val title get() = page.title

    private var day: String? = null
    private var sport: String? = null
    private var bookingStatus: BookingStatus? = null
    private var rentalStatus: RentalStatus? = null
    private var courtStatus: CourtStatus? = null
    private var dashboardList = DashboardList.COURTS

    private var dashboard: ReceptionDashboard? = null
    private var pendingDepositCount = "—"
    private var schedule: ReceptionSchedule? = null
    private var time: ReceptionTime? = null
    private var failure: String? = null
    private var unreadCount: Int? = null
    private var request: Job? = null
    private var nextRefreshAt = Long.MAX_VALUE
    private var displayBoundary: Long? = null
    private val ticks = mutableListOf<(Long) -> Unit>()
    private val monitoringHeadingId = View.generateViewId()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (savedInstanceState != null) {
            day = savedInstanceState.getString("reception_day")
            sport = savedInstanceState.getString("reception_sport")
            bookingStatus = BookingStatus.entries.firstOrNull { it.name == savedInstanceState.getString("booking_status") }
            rentalStatus = RentalStatus.entries.firstOrNull { it.name == savedInstanceState.getString("rental_status") }
            courtStatus = CourtStatus.entries.firstOrNull { it.name == savedInstanceState.getString("court_status") }
            dashboardList = DashboardList.entries.firstOrNull { it.name == savedInstanceState.getString("dashboard_list") }
                ?: DashboardList.COURTS
        }
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                refresh()
                while (isActive) {
                    delay(1_000)
                    time?.now()?.let { now ->
                        ticks.forEach { it(now) }
                        if (displayBoundary?.let { now >= it } == true) {
                            render()
                            if (page == Page.SCHEDULE && request?.isActive != true) refresh(showLoading = false)
                        }
                    }
                    if (SystemClock.elapsedRealtime() >= nextRefreshAt && request?.isActive != true)
                        refresh(showLoading = false)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("reception_day", day)
        outState.putString("reception_sport", sport)
        outState.putString("booking_status", bookingStatus?.name)
        outState.putString("rental_status", rentalStatus?.name)
        outState.putString("court_status", courtStatus?.name)
        outState.putString("dashboard_list", dashboardList.name)
    }

    override fun onPause() {
        request?.cancel()
        super.onPause()
    }

    override fun onDestroyView() {
        ticks.clear()
        super.onDestroyView()
    }

    override fun onTabChanged() = refresh()

    private fun refresh(showLoading: Boolean = true) {
        request?.cancel()
        nextRefreshAt = Long.MAX_VALUE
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
        if (page != Page.RENTALS && page != Page.SCHEDULE) return

        val target = page
        val selectedDay = day
        nextRefreshAt = SystemClock.elapsedRealtime() + 60_000
        if (showLoading) {
            dashboard = null
            pendingDepositCount = "—"
            schedule = null
            failure = null
            render()
        }
        request = viewLifecycleOwner.lifecycleScope.launch {
            if (target == Page.RENTALS) {
                launch {
                    val pending = ReceptionRepository.bookings(null, null, BookingStatus.CHO_COC.name, null, page = 1)
                    pendingDepositCount = when (pending) {
                        is AuthResult.Success -> pending.data?.let { page ->
                            if (page.hasMore) "${page.items.size}+" else page.items.size.toString()
                        } ?: "—"
                        is AuthResult.Failure -> "—"
                    }
                }
                receive(ReceptionRepository.dashboard()) {
                    dashboard = it
                    time = ReceptionTime(it.clock)
                }
            } else {
                receive(ReceptionRepository.schedule(selectedDay)) {
                    schedule = it
                    time = ReceptionTime(it.clock)
                }
            }
        }
    }

    private fun <T> receive(result: AuthResult<T>, apply: (T) -> Unit) {
        failure = when (result) {
            is AuthResult.Failure -> result.message
            is AuthResult.Success -> {
                val data = result.data
                if (data == null) AuthRepository.invalidResponse().message else {
                    apply(data)
                    null
                }
            }
        }
        if (failure != null) {
            dashboard = null
            schedule = null
        }
        render()
    }

    override fun WorkspaceContent.content() {
        ticks.clear()
        displayBoundary = null
        when (page) {
            Page.RENTALS -> showRemote(dashboard) { data, clock -> showDashboard(data, clock) }
            Page.SCHEDULE -> {
                button("Tra cứu phiếu và khách hàng") { navigator.navigateTo(ReceptionBookingsFragment()) }
                val shownDay = day ?: schedule?.ngay ?: time?.today()
                button(shownDay?.let { "Ngày ${it.split('-').asReversed().joinToString("/")}" } ?: "Chọn ngày") {
                    pickDate(shownDay)
                }
                if (day != null) button("Về hôm nay") {
                    day = null
                    refresh()
                }
                showRemote(schedule) { data, clock -> showSchedule(data, clock) }
            }
            Page.OPERATIONS -> operations()
            Page.ACCOUNT -> staffAccount {
                button("Thông tin cá nhân") { navigator.navigateTo(ReceptionProfileFragment()) }
                button("Lịch làm việc và đổi ca") { navigator.navigateTo(ReceptionShiftsFragment()) }
                button(unreadCount?.let { "Thông báo · $it chưa đọc" } ?: "Thông báo") {
                    navigator.navigateTo(NotificationsFragment.forReception())
                }
                button("Đổi mật khẩu") { navigator.navigateTo(ChangePasswordFragment()) }
            }
        }
    }

    private fun <T> WorkspaceContent.showRemote(data: T?, show: (T, ReceptionTime) -> Unit) {
        val message = failure
        val clock = time
        when {
            message != null -> {
                notice(message, Tone.DANGER)
                button("Thử lại", primary = true) { refresh() }
            }
            data == null || clock == null -> emptyState("Đang tải dữ liệu sân…")
            else -> show(data, clock)
        }
    }

    private fun WorkspaceContent.showDashboard(data: ReceptionDashboard, clock: ReceptionTime) {
        val context = requireContext()
        val now = clock.now()
        val endingWindow = clock.clock.endingSoonMinutes * 60_000L
        val activeUntil = data.activeBookings.groupBy { it.maSan.uppercase(Locale.ROOT) }
            .mapValues { (_, bookings) -> bookings.minOf { it.ketThucDat } }
        receptionTotals(context, data, activeUntil.values, clock, ticks, { pendingDepositCount }, ::openMetric)
        quickActions()
        add(TextView(context).apply {
            id = monitoringHeadingId
            text = "Theo dõi sân"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            ViewCompat.setAccessibilityHeading(this, true)
        }, gap = 8)
        filters(context, DashboardList.entries.map { it.label }, dashboardList.ordinal) {
            dashboardList = DashboardList.entries[it]
            render()
        }
        sportFilter(data.courts.map { ReceptionSport(it.maMon, it.tenMon) }.distinct())
        when (dashboardList) {
            DashboardList.ACTIVE -> {
                filters(context, listOf("Mọi lượt thuê") + RentalStatus.entries.map { it.label },
                    (rentalStatus?.ordinal ?: -1) + 1) {
                    rentalStatus = RentalStatus.entries.getOrNull(it - 1)
                    render()
                }
                val active = data.activeBookings.filter { sport == null || it.maMon == sport }
                val selected = rentalStatus
                val bookings = if (selected == null) active else active.filter {
                    RentalStatus.of(it.ketThucDat - now, endingWindow) == selected
                }
                if (selected != null)
                    displayBoundary = nextRentalBoundary(active.asSequence().map { it.ketThucDat }, now, endingWindow)
                if (bookings.isEmpty()) emptyState("Chưa có lượt thuê phù hợp.")
                bookings.forEach { booking ->
                    receptionBookingCard(context, booking, clock, ticks) {
                        navigator.navigateTo(ReceptionDetailsFragment.booking(booking.maDatSan))
                    }
                }
            }
            DashboardList.UPCOMING -> {
                val bookings = data.upcomingBookings.filter { it.ketThucDat > now && (sport == null || it.maMon == sport) }
                displayBoundary = bookings.asSequence().map {
                    if (it.batDauDat > now) it.batDauDat else it.ketThucDat
                }.minOrNull()
                paragraph("Phiếu đã xác nhận trong ${clock.clock.upcomingMinutes} phút tới hoặc đang đến giờ nhận.")
                if (bookings.isEmpty()) emptyState("Chưa có phiếu sắp hoặc đang đến giờ nhận.")
                bookings.forEach { booking ->
                    receptionBookingCard(context, booking, clock, upcoming = true) {
                        navigator.navigateTo(ReceptionDetailsFragment.booking(booking.maDatSan))
                    }
                }
            }
            DashboardList.COURTS -> {
                filters(context, listOf("Mọi tình trạng") + CourtStatus.entries.map { it.label },
                    (courtStatus?.ordinal ?: -1) + 1) {
                    courtStatus = CourtStatus.entries.getOrNull(it - 1)
                    render()
                }
                val courts = data.courts.filter {
                    (sport == null || it.maMon == sport) && (courtStatus == null || CourtStatus.of(it) == courtStatus)
                }
                if (courts.isEmpty()) emptyState("Chưa có sân phù hợp bộ lọc.")
                val visibleEnds = courts.asSequence().mapNotNull { activeUntil[it.maSan.uppercase(Locale.ROOT)] }
                displayBoundary = nextRentalBoundary(visibleEnds, now, endingWindow)
                receptionCourtGrid(context, courts, activeUntil, clock, now) { court ->
                    navigator.navigateTo(CourtOperationsFragment.forCourt(court.maSan))
                }
            }
        }
        button("Tải lại") { refresh() }
    }

    private fun openMetric(metric: ReceptionMetric) {
        when (metric) {
            ReceptionMetric.ON_COURT, ReceptionMetric.ENDING_SOON -> {
                dashboardList = DashboardList.ACTIVE
                rentalStatus = if (metric == ReceptionMetric.ENDING_SOON) RentalStatus.ENDING_SOON else null
            }
            ReceptionMetric.UPCOMING -> dashboardList = DashboardList.UPCOMING
            ReceptionMetric.PENDING_DEPOSIT -> {
                navigator.navigateTo(ReceptionBookingsFragment.forStatus(BookingStatus.CHO_COC))
                return
            }
        }
        sport = null
        render()
        view?.findViewById<View>(monitoringHeadingId)?.doOnLayout { heading ->
            view?.findViewById<ScrollView>(R.id.workspaceScroll)?.smoothScrollTo(0, heading.top)
        }
    }

    private fun WorkspaceContent.showSchedule(data: ReceptionSchedule, clock: ReceptionTime) {
        val context = requireContext()
        val now = clock.now()
        button("Tải lại") { refresh() }
        sportFilter(data.sports)
        filters(context, listOf("Mọi trạng thái") + BookingStatus.entries.map { it.label },
            (bookingStatus?.ordinal ?: -1) + 1) {
            bookingStatus = BookingStatus.entries.getOrNull(it - 1)
            render()
        }
        displayBoundary = data.bookings.asSequence()
            .filter { it.trangThai == BookingStatus.CHO_COC.name }
            .mapNotNull { it.hanGiuCho }.filter { it > now }.minOrNull()
        val bookings = data.bookings.filter {
            (sport == null || it.maMon == sport) &&
                (bookingStatus == null || (it.trangThai == bookingStatus?.name && !it.holdNeedsRefresh(now)))
        }
        if (bookings.isEmpty()) emptyState("Chưa có lượt đặt phù hợp trong ngày.")
        bookings.forEach { booking ->
            receptionBookingCard(context, booking, clock) {
                navigator.navigateTo(ReceptionDetailsFragment.booking(booking.maDatSan))
            }
        }
    }

    private fun WorkspaceContent.sportFilter(sports: List<ReceptionSport>) {
        filters(requireContext(), listOf("Mọi môn") + sports.map { it.tenMon },
            sports.indexOfFirst { it.maMon == sport } + 1) {
            sport = sports.getOrNull(it - 1)?.maMon
            render()
        }
    }

    private fun pickDate(shownDay: String?) {
        val calendar = Calendar.getInstance()
        val date = shownDay?.split('-')?.map(String::toInt)
        DatePickerDialog(requireContext(), { _, year, month, pickedDay ->
            day = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, pickedDay)
            refresh()
        }, date?.get(0) ?: calendar.get(Calendar.YEAR),
            date?.get(1)?.minus(1) ?: calendar.get(Calendar.MONTH),
            date?.get(2) ?: calendar.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun WorkspaceContent.operations() {
        quickActions()
        button("Hóa đơn đã phát hành") { navigator.navigateTo(IssuedInvoicesFragment.forList()) }
        button("Cập nhật vận hành sân") { navigator.navigateTo(CourtOperationsFragment()) }
    }

    private fun WorkspaceContent.quickActions() = actionGrid(
        requireContext(), "Thao tác tại quầy",
        StaffAction("Giữ sân hộ", R.drawable.ic_status_court, "Kiểm tra giờ trống", Tone.INFO) {
            navigator.navigateTo(HoldCourtFragment())
        },
        StaffAction("Tra cứu phiếu", R.drawable.ic_lt_search, "Tìm phiếu hoặc khách hàng", Tone.INFO) {
            navigator.navigateTo(ReceptionBookingsFragment())
        },
        StaffAction("Ghi dịch vụ", R.drawable.ic_lt_nav_operations, "Chọn phiếu đang sử dụng", Tone.INFO) {
            navigator.navigateTo(ReceptionBookingsFragment.forStatus(BookingStatus.DANG_SU_DUNG))
        },
        StaffAction("Tất toán", R.drawable.ic_status_money, "Chọn phiếu chờ tất toán", Tone.WARNING) {
            navigator.navigateTo(ReceptionBookingsFragment.forStatus(BookingStatus.CHO_TAT_TOAN))
        },
        StaffAction("Cáp kèo", R.drawable.ic_people, "Xử lý yêu cầu và đề xuất", Tone.SUCCESS) {
            navigator.navigateTo(ReceptionMatchmakingFragment())
        }
    )

    private enum class DashboardList(val label: String) {
        COURTS("Tình trạng sân"), ACTIVE("Đang thuê"), UPCOMING("Giờ nhận")
    }

    private enum class Page(val label: String, val title: String, val icon: Int) {
        RENTALS("Tổng quan", "Tổng quan lễ tân", R.drawable.ic_lt_nav_rentals),
        SCHEDULE("Lịch đặt", "Lịch đặt sân", R.drawable.ic_lt_nav_lookup),
        OPERATIONS("Nghiệp vụ", "Nghiệp vụ lễ tân", R.drawable.ic_lt_nav_operations),
        ACCOUNT("Cá nhân", "Tài khoản lễ tân", R.drawable.ic_lt_nav_account)
    }
}
