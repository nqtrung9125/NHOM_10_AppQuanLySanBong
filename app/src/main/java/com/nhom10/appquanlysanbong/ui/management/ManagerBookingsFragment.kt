package com.nhom10.appquanlysanbong.ui.management

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CourtOperationsRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.data.remote.ManagementBookingList
import com.nhom10.appquanlysanbong.data.remote.ManagementBookingRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionCourt
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.reception.BookingStatus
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

class ManagerBookingsFragment : WorkspaceFragment() {
    override val title = "Lịch đặt sân và tra cứu"
    override val role = Role.MANAGER
    private var keyword = ""
    private var schedule = false
    private var day: String? = null
    private var resultDay: String? = null
    private var sport: String? = null
    private var court: String? = null
    private var status: BookingStatus? = null
    private var openPassOnly = false
    private var page = 1

    private var catalog: List<ReceptionCourt>? = null
    private var catalogError: String? = null
    private var sportCatalog: List<ReceptionSport>? = null
    private var catalogPanel: LinearLayout? = null
    private var results: LinearLayout? = null
    private var request: Job? = null
    private var catalogRequest: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = savedInstanceState ?: return
        keyword = state.getString("keyword").orEmpty()
        schedule = state.getBoolean("schedule")
        day = state.getString("day")
        sport = state.getString("sport")
        court = state.getString("court")
        status = BookingStatus.entries.firstOrNull { it.name == state.getString("status") }
        openPassOnly = state.getBoolean("open_pass")
        page = state.getInt("page", 1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("keyword", keyword)
        outState.putBoolean("schedule", schedule)
        outState.putString("day", day)
        outState.putString("sport", sport)
        outState.putString("court", court)
        outState.putString("status", status?.name)
        outState.putBoolean("open_pass", openPassOnly)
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
        results = null
        catalogPanel = null
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        val context = requireContext()
        filters(context, listOf("Danh sách phiếu", "Lịch theo ngày"), if (schedule) 1 else 0) {
            val next = it == 1
            if (schedule != next) {
                schedule = next
                resultDay = null
                refreshFilters()
            }
        }
        receptionLookup(context, keyword, "Mã phiếu, tên khách, số điện thoại hoặc sân",
            onChange = {
                keyword = it
                page = 1
                load(waitMillis = 350)
            },
            submit = {
                keyword = it
                page = 1
                load()
            }
        )
        button(day?.let { "Ngày sử dụng · ${it.sqlDateLabel()}" } ?: "Chọn ngày sử dụng") { chooseDate() }
        if (day != null) button(if (schedule) "Về hôm nay" else "Bỏ lọc ngày") {
            day = null
            refreshFilters()
        }
        val controls = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        catalogPanel = controls
        add(controls, gap = 0)
        renderCatalog()
        button("Trạng thái · ${status?.label ?: "Tất cả"}") {
            selectFilter("Trạng thái phiếu", BookingStatus.entries.map { it.name to it.label }, status?.name) { code ->
                status = BookingStatus.entries.firstOrNull { it.name == code }
                refreshFilters()
            }
        }
        filters(context, listOf("Mọi tin pass", "Chỉ đang đăng pass"), if (openPassOnly) 1 else 0) {
            val next = it == 1
            if (openPassOnly != next) {
                openPassOnly = next
                refreshFilters()
            }
        }
        val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        results = panel
        add(panel)
    }

    private fun refreshFilters() {
        page = 1
        render()
        load()
    }

    private fun chooseDate() {
        val today = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"))
        val initial = (day ?: resultDay)?.split('-')?.map(String::toInt)
        DatePickerDialog(requireContext(), { _, year, month, selectedDay ->
            day = String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, selectedDay)
            refreshFilters()
        }, initial?.get(0) ?: today.get(Calendar.YEAR),
            initial?.get(1)?.minus(1) ?: today.get(Calendar.MONTH),
            initial?.get(2) ?: today.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun selectFilter(title: String, options: List<Pair<String, String>>, selected: String?,
                             apply: (String?) -> Unit) {
        val position = if (selected == null) 0 else options.indexOfFirst { it.first == selected }.let {
            if (it < 0) -1 else it + 1
        }
        AlertDialog.Builder(requireContext()).setTitle(title)
            .setSingleChoiceItems((listOf("Tất cả") + options.map { it.second }).toTypedArray(), position) { dialog, index ->
                dialog.dismiss()
                apply(options.getOrNull(index - 1)?.first)
            }.setNegativeButton("Đóng", null).show()
    }

    private fun loadCatalog() {
        if (catalogPanel == null || session.current.role != role) return
        catalogRequest?.cancel()
        catalogError = null
        renderCatalog()
        catalogRequest = viewLifecycleOwner.lifecycleScope.launch {
            val sportResult = SportCatalogRepository.sports()
            sportCatalog = (sportResult as? AuthResult.Success<List<ReceptionSport>>)?.data
            when (val response = CourtOperationsRepository.courts(null, null)) {
                is AuthResult.Success -> {
                    catalog = response.data?.items
                    if (catalog == null) catalogError = AuthRepository.invalidResponse().message
                }
                is AuthResult.Failure -> catalogError = response.message
            }
            renderCatalog()
        }
    }

    private fun renderCatalog() {
        val panel = catalogPanel ?: return
        panel.removeAllViews()
        val courts = catalog
        WorkspaceContent(panel).apply {
            if (courts == null) {
                val error = catalogError
                if (error == null) paragraph("Đang tải bộ lọc môn và sân…")
                else {
                    notice("Bộ lọc môn và sân · $error", Tone.DANGER)
                    button("Tải lại bộ lọc") { loadCatalog() }
                }
                return
            }
            val sports = sportCatalog?.map { it.maMon to it.tenMon }
                ?: courts.distinctBy { it.maMon }.map { it.maMon to it.tenMon }
            val eligibleCourts = courts.filter { sport == null || it.maMon == sport }
            button("Môn · ${sports.find { it.first == sport }?.second ?: sport ?: "Tất cả"}") {
                selectFilter("Môn thể thao", sports, sport) { code ->
                    sport = code
                    if (code != null && courts.none { it.maSan == court && it.maMon == code }) court = null
                    refreshFilters()
                }
            }
            button("Sân · ${courts.find { it.maSan == court }?.tenSan ?: court ?: "Tất cả"}") {
                selectFilter("Sân", eligibleCourts.map { it.maSan to it.tenSan }, court) {
                    court = it
                    refreshFilters()
                }
            }
        }
    }

    private fun load(waitMillis: Long = 0) {
        request?.cancel()
        val panel = results ?: return
        if (session.current.role != role) return
        panel.removeAllViews()
        WorkspaceContent(panel).emptyState("Đang tải phiếu đặt sân…")
        request = viewLifecycleOwner.lifecycleScope.launch {
            if (waitMillis > 0) delay(waitMillis)
            val dailyMode = schedule
            val response = ManagementBookingRepository.bookings(dailyMode, keyword, day, sport, court,
                status?.name, openPassOnly, page)
            if (results !== panel) return@launch
            panel.removeAllViews()
            WorkspaceContent(panel).apply {
                val data = (response as? AuthResult.Success<ManagementBookingList>)?.data
                if (data == null) {
                    notice((response as? AuthResult.Failure)?.message ?: AuthRepository.invalidResponse().message, Tone.DANGER)
                    button("Thử lại") { load() }
                    return@apply
                }
                resultDay = data.ngay
                if (dailyMode) data.ngay?.let { heading("Lịch ngày ${it.sqlDateLabel()}") }
                if (data.phieu.items.isEmpty()) emptyState("Không tìm thấy phiếu phù hợp.")
                data.phieu.items.forEach { item ->
                    val booking = item.booking
                    val state = BookingStatus.entries.firstOrNull { it.name == booking.trangThai }
                    recordCard(panel.context, booking.maDatSan, state?.label ?: booking.trangThai, state?.tone ?: Tone.NEUTRAL) {
                        if (item.dangPass) badge("Tin pass đang mở")
                        valueRow("Sân", "${booking.tenSan} · ${booking.tenMon}")
                        valueRow("Khách hàng", booking.hoTen)
                        valueRow("Giờ đặt", "${booking.batDauDat.sqlDateTimeLabel()} – ${booking.ketThucDat.substringAfter('T').take(5)}")
                        button("Xem chi tiết phiếu") { navigator.navigateTo(ManagerBookingDetailsFragment.forBooking(booking.maDatSan)) }
                    }
                }
                receptionPageNavigation(data.phieu.page, data.phieu.hasMore) {
                    page = it
                    load()
                }
            }
        }
    }
}
