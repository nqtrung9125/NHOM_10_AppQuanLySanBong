package com.nhom10.appquanlysanbong.ui.reception

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionShift
import com.nhom10.appquanlysanbong.data.remote.ReceptionShiftSchedule
import com.nhom10.appquanlysanbong.data.remote.ReceptionShiftSlot
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.recordCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal class ReceptionShiftsFragment : WorkspaceFragment() {
    override val title = "Lịch làm việc"
    override val role = Role.RECEPTION
    private var todayOnly = false
    private var week: String? = null
    private var schedule: ReceptionShiftSchedule? = null
    private var clock: ReceptionTime? = null
    private var failure: String? = null
    private var request: Job? = null
    private var nextPollAt = Long.MAX_VALUE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        todayOnly = savedInstanceState?.getBoolean("today_only") ?: false
        week = if (savedInstanceState == null) arguments?.getString("shift_week") else savedInstanceState.getString("shift_week")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("today_only", todayOnly)
        outState.putString("shift_week", week)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                load()
                while (isActive) {
                    delay(1_000)
                    if (request?.isActive == true) continue
                    val data = schedule
                    val time = clock
                    val dayChanged = data != null && time != null && data.ngayHienTai != time.today()
                    val boundaryReached = data?.mocCapNhatCa?.let { boundary ->
                        time != null && time.now() >= boundary
                    } == true
                    if (dayChanged || boundaryReached || SystemClock.elapsedRealtime() >= nextPollAt)
                        load(showLoading = dayChanged)
                }
            }
        }
    }

    override fun onPause() {
        request?.cancel()
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        val context = requireContext()
        filters(context, listOf("Theo tuần", "Hôm nay"), if (todayOnly) 1 else 0) {
            val newMode = it == 1
            if (todayOnly != newMode) {
                todayOnly = newMode
                load()
            }
        }
        button("Lịch sử yêu cầu đổi ca") { navigator.navigateTo(ReceptionSwapHistoryFragment()) }
        val data = schedule
        val time = clock
        failure?.let { notice(it, Tone.DANGER) }
        if (data == null || time == null) {
            if (failure == null) emptyState("Đang tải lịch đã công bố…")
            else button("Thử lại") { load() }
            return
        }

        button("Tải lại lịch") { load() }
        val now = time.now()
        val active = data.caDangTruc?.takeIf { now >= it.batDau && now < it.ketThuc }
        if (active != null) {
            recordCard(context, active.ca.tenCa, "Đang trực", Tone.SUCCESS) { shiftSlot(active.ca) }
        } else if (data.mocCapNhatCa?.let { now >= it } == true) {
            emptyState("Đang kiểm tra ca đang trực…")
        } else {
            emptyState("Hiện bạn không có ca đang trực.")
        }
        if (!todayOnly) {
            val from = data.days.first().ngay.sqlDateLabel()
            val until = data.days.last().ngay.sqlDateLabel()
            heading("Tuần $from – $until")
            data.tuanTruoc?.let { previous -> button("Tuần trước") { selectWeek(previous) } }
            data.tuanSau?.let { next -> button("Tuần sau") { selectWeek(next) } }
            if (week != null) button("Về tuần hiện tại") { selectWeek(null) }
        }

        data.days.forEachIndexed { index, day ->
            val date = day.ngay.sqlDateLabel()
            heading(if (todayOnly) "Hôm nay · $date" else "${WEEKDAYS[index]} · $date")
            if (day.ca.isEmpty()) emptyState("Không có ca đã công bố.")
            day.ca.forEach { shift -> shiftCard(shift, now, active?.ca?.maPhanCa) }
        }
    }

    private fun selectWeek(day: String?) {
        week = day
        load()
    }

    private fun WorkspaceContent.shiftCard(shift: ReceptionShift, now: Long, activeId: String?) {
        val (status, tone) = when {
            now < shift.batDau -> "Sắp tới" to Tone.INFO
            now >= shift.ketThuc -> "Đã qua" to Tone.NEUTRAL
            shift.ca.maPhanCa == activeId -> "Đang trực" to Tone.SUCCESS
            else -> "Đang kiểm tra trạng thái" to Tone.NEUTRAL
        }
        recordCard(requireContext(), shift.ca.tenCa, status, tone) {
            shiftSlot(shift.ca)
            valueRow("Công bố lúc", shift.thoiDiemCongBo.sqlDateTimeLabel())
            if (shift.dangChoDoi) paragraph("Ca đang tham gia yêu cầu chờ duyệt.")
            else if (now < shift.batDau) button("Đề nghị đổi ca") {
                navigator.navigateTo(ReceptionSwapFragment.forShift(shift.ca.maPhanCa))
            }
        }
    }

    private fun load(showLoading: Boolean = true) {
        if (session.current.role != role) return
        request?.cancel()
        val targetToday = todayOnly
        val targetWeek = week
        failure = null
        nextPollAt = Long.MAX_VALUE
        if (showLoading) {
            schedule = null
            clock = null
        }
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            val result = if (targetToday) ReceptionRepository.todayShifts() else ReceptionRepository.myShifts(targetWeek)
            when (result) {
                is AuthResult.Failure -> failure = result.message
                is AuthResult.Success -> {
                    val data = result.data
                    if (data == null) failure = AuthRepository.invalidResponse().message
                    else {
                        schedule = data
                        clock = ReceptionTime(data.clock)
                    }
                }
            }
            if (failure != null) {
                schedule = null
                clock = null
            }
            nextPollAt = SystemClock.elapsedRealtime() + 60_000
            render()
        }
    }

    companion object {
        private val WEEKDAYS = listOf("Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ nhật")

        fun forWeek(day: String) = ReceptionShiftsFragment().apply {
            arguments = Bundle().apply { putString("shift_week", day) }
        }
    }
}

internal fun WorkspaceContent.shiftSlot(slot: ReceptionShiftSlot) {
    valueRow("Mã phân ca", slot.maPhanCa)
    valueRow("Ngày làm việc", slot.ngayLamViec.sqlDateLabel())
    valueRow("Giờ làm việc", "${slot.gioBatDau.take(5)} – ${slot.gioKetThuc.take(5)}")
    valueRow("Quầy", slot.quay)
}
