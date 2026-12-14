package com.nhom10.appquanlysanbong.ui.reception

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.InputFilter
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ChangeCourtStatusRequest
import com.nhom10.appquanlysanbong.data.remote.CourtOperationsRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionCourt
import com.nhom10.appquanlysanbong.data.remote.ReceptionCourtDetail
import com.nhom10.appquanlysanbong.data.remote.ReceptionCourtList
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.management.ManagerBookingDetailsFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

internal enum class CourtOperation(val label: String, val tone: Tone) {
    SAN_SANG("Sẵn sàng", Tone.SUCCESS),
    BAO_TRI("Bảo trì", Tone.DANGER),
    TAM_DONG("Tạm đóng", Tone.NEUTRAL);

    companion object {
        fun of(value: String?) = entries.firstOrNull { it.name == value }
    }
}

class CourtOperationsFragment : WorkspaceFragment() {
    override val role get() = arguments?.getString("viewer")?.let { Role.valueOf(it) } ?: Role.RECEPTION
    override val title get() = if (courtId == null) "Tình trạng vận hành sân" else "Cập nhật vận hành sân"
    private val courtId get() = arguments?.getString("court")
    private val canManage get() = role == Role.RECEPTION || role == Role.MANAGER || role == Role.ADMIN

    private var list: ReceptionCourtList? = null
    private var detail: ReceptionCourtDetail? = null
    private var job: Job? = null
    private var busy = false
    private var changing = false
    private var error: String? = null
    private var message: String? = null
    private var query = ""
    private var operationFilter: CourtOperation? = null
    private var sportFilter: String? = null
    private var nextOperation: CourtOperation? = null
    private var reason = ""
    private var day: String? = null
    private var page = 1
    private var start: String? = null
    private var end: String? = null
    private var appliedSlot: Pair<String, String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = savedInstanceState ?: return
        query = saved.getString("query").orEmpty()
        operationFilter = CourtOperation.of(saved.getString("operation_filter"))
        sportFilter = saved.getString("sport_filter")
        nextOperation = CourtOperation.of(saved.getString("next_operation"))
        reason = saved.getString("reason").orEmpty()
        day = saved.getString("day")
        page = saved.getInt("page", 1)
        start = saved.getString("start")
        end = saved.getString("end")
        val from = saved.getString("from")
        val to = saved.getString("to")
        if (from != null && to != null) appliedSlot = Pair(from, to)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("query", query)
        outState.putString("operation_filter", operationFilter?.name)
        outState.putString("sport_filter", sportFilter)
        outState.putString("next_operation", nextOperation?.name)
        outState.putString("reason", reason)
        outState.putString("day", day)
        outState.putInt("page", page)
        outState.putString("start", start)
        outState.putString("end", end)
        outState.putString("from", appliedSlot?.first)
        outState.putString("to", appliedSlot?.second)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onPause() {
        if (!changing) {
            job?.cancel()
            busy = false
        }
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        if (busy) {
            emptyState(if (changing) "Đang cập nhật trạng thái sân…" else "Đang tải dữ liệu sân…")
            return
        }
        message?.let { notice(it, Tone.SUCCESS) }
        error?.let { notice(it, Tone.DANGER) }
        button("Tải lại") { reload() }
        if (courtId == null) showList() else detail?.let { showDetail(it) }
    }

    private fun WorkspaceContent.showList() {
        if (role != Role.RECEPTION) showSlotFilter()
        receptionLookup(requireContext(), query, "Nhập tên hoặc mã sân", onChange = { query = it }) {
            query = it
            render()
        }
        filters(requireContext(), listOf("Mọi trạng thái") + CourtOperation.entries.map { it.label },
            (operationFilter?.ordinal ?: -1) + 1) {
            operationFilter = CourtOperation.entries.getOrNull(it - 1)
            render()
        }
        val data = list ?: return
        if (role == Role.MANAGER) {
            val sports = data.items.distinctBy { it.maMon }
            val selection = if (sportFilter == null) 0 else sports.indexOfFirst { it.maMon == sportFilter }
                .let { if (it < 0) -1 else it + 1 }
            filters(requireContext(), listOf("Mọi môn") + sports.map { it.tenMon }, selection) {
                sportFilter = sports.getOrNull(it - 1)?.maMon
                render()
            }
        }
        appliedSlot?.let { (from, to) ->
            paragraph("Sân trống có giá từ ${from.sqlDateTimeLabel()} đến ${to.sqlDateTimeLabel()}.")
        }
        val keyword = query.trim()
        val courts = data.items.filter {
            (operationFilter == null || it.trangThaiVanHanh == operationFilter?.name) &&
                (sportFilter == null || it.maMon == sportFilter) &&
                (it.tenSan.contains(keyword, ignoreCase = true) || it.maSan.contains(keyword, ignoreCase = true))
        }
        if (courts.isEmpty()) emptyState("Không có sân phù hợp.")
        courts.forEach { court ->
            showCourt(court) {
                if (canManage) button("Xem lịch và đổi trạng thái") {
                    navigator.navigateTo(forCourt(court.maSan, role))
                }
            }
        }
    }

    private fun WorkspaceContent.showSlotFilter() {
        card("Tìm sân trống theo giờ") {
            val selectedDay = day
            val from = start
            val to = end
            button(selectedDay?.sqlDateLabel() ?: "Chọn ngày") {
                pickDate(selectedDay ?: list?.clock?.let { ReceptionTime(it).today() }) { day = it; render() }
            }
            button(from?.let { "Bắt đầu ${it.take(5)}" } ?: "Chọn giờ bắt đầu") {
                pickTime(from) { start = it; render() }
            }
            button(to?.let { "Kết thúc ${it.take(5)}" } ?: "Chọn giờ kết thúc") {
                pickTime(to) { end = it; render() }
            }
            button("Tìm sân trống") {
                if (selectedDay == null || from == null || to == null || from >= to) {
                    error = "Chọn ngày và giờ bắt đầu trước giờ kết thúc."
                    render()
                } else {
                    appliedSlot = "${selectedDay}T$from" to "${selectedDay}T$to"
                    operationFilter = null
                    sportFilter = null
                    reload()
                }
            }
            if (appliedSlot != null) button("Xem mọi khung giờ") { appliedSlot = null; reload() }
        }
    }

    private fun WorkspaceContent.showDetail(data: ReceptionCourtDetail) {
        val clock = ReceptionTime(data.clock)
        showCourt(data.court) {
            val status = CourtOperation.of(data.court.trangThaiVanHanh)
            if (canManage && status != null) statusForm(data, status)
        }
        if (!data.coTheDong) {
            heading("Phiếu đang chặn đóng sân")
            paragraph("Danh sách tính theo giờ SQL và bao gồm lịch tương lai cùng lượt đã nhận chưa trả.")
            data.phieuChanDong.items.forEach { booking ->
                val reason = when {
                    booking.gioNhanSanThucTe != null && booking.gioTraSanThucTe == null ->
                        if (booking.ketThucDat <= clock.now()) "Đã quá giờ và khách chưa trả sân."
                        else "Khách đã nhận và chưa trả sân."
                    booking.trangThai == "CHO_COC" -> "Phiếu vẫn còn hạn giữ chỗ."
                    booking.trangThai == "CHO_TAT_TOAN" -> "Khung giờ của phiếu chờ tất toán vẫn còn hiệu lực."
                    else -> "Phiếu đặt vẫn còn khung giờ hiệu lực."
                }
                receptionBookingCard(requireContext(), booking, clock, note = reason, openDetails = bookingAction(booking.maDatSan))
            }
            receptionPageNavigation(data.phieuChanDong.page, data.phieuChanDong.hasMore) { page = it; reload() }
        }
        heading("Lịch đặt theo ngày")
        button("Ngày ${data.ngay.sqlDateLabel()}") { pickDate(data.ngay) { day = it; reload() } }
        if (data.lichDat.isEmpty()) emptyState("Chưa có phiếu trong ngày.")
        data.lichDat.forEach { booking ->
            receptionBookingCard(requireContext(), booking, clock, openDetails = bookingAction(booking.maDatSan))
        }
    }

    private fun bookingAction(id: String): (() -> Unit)? =
        if (role == Role.ADMIN) null else ({ openBooking(id) })

    private fun openBooking(id: String) {
        when (role) {
            Role.MANAGER -> navigator.navigateTo(ManagerBookingDetailsFragment.forBooking(id))
            Role.RECEPTION -> navigator.navigateTo(ReceptionDetailsFragment.booking(id))
            else -> Unit
        }
    }

    private fun WorkspaceContent.statusForm(data: ReceptionCourtDetail, status: CourtOperation) {
        if (!data.coTheDong) notice("Sân đang có lịch hiệu lực hoặc có khách chưa trả sân.", Tone.WARNING)
        val choices = CourtOperation.entries.filter { it != status && (it == CourtOperation.SAN_SANG || data.coTheDong) }
        if (choices.isEmpty()) return
        val selected = nextOperation?.takeIf { it in choices }
        button(selected?.let { "Trạng thái mới · ${it.label}" } ?: "Chọn trạng thái mới") {
            AlertDialog.Builder(requireContext()).setTitle("Chọn trạng thái mới")
                .setItems(choices.map { it.label }.toTypedArray()) { _, index ->
                    nextOperation = choices[index]
                    render()
                }
                .setNegativeButton("Quay lại", null).show()
        }
        if (selected == null) return
        val reasonInput = input("Lý do", reason).apply {
            filters = arrayOf(InputFilter.LengthFilter(250))
            doAfterTextChanged { reason = it?.toString().orEmpty() }
        }
        button("Xác nhận thay đổi", primary = true) {
            val text = reason.trim()
            if (text.isEmpty()) {
                reasonInput.error = "Hãy nhập lý do thay đổi."
                return@button
            }
            val consequence = if (selected == CourtOperation.SAN_SANG)
                "Sân sẽ nhận đặt nếu khung giờ còn trống và có giá."
            else "Sân sẽ ngừng nhận đặt cho đến khi mở lại."
            confirm("Đổi trạng thái ${data.court.tenSan}",
                "${status.label} → ${selected.label}\nLý do: $text\n\n$consequence") {
                change(data.court.maSan, ChangeCourtStatusRequest(status.name, selected.name, text))
            }
        }
    }

    private fun WorkspaceContent.showCourt(court: ReceptionCourt, actions: WorkspaceContent.() -> Unit) {
        val op = CourtOperation.of(court.trangThaiVanHanh)
        recordCard(requireContext(), court.tenSan, op?.label ?: court.trangThaiVanHanh, op?.tone ?: Tone.NEUTRAL) {
            valueRow("Mã sân", court.maSan)
            valueRow("Môn thể thao", court.tenMon)
            val usage = when (court.tinhTrangLich) {
                "DANG_SU_DUNG" -> "Đang sử dụng"
                "CO_LICH" -> "Có lịch trong giờ hiện tại"
                "TRONG" -> "Chưa có lượt trong giờ hiện tại"
                else -> court.tinhTrangLich
            }
            valueRow("Tình trạng sử dụng", usage)
            actions()
        }
    }

    private fun reload() = remote {
        val id = courtId
        if (id != null) {
            detail = receive(CourtOperationsRepository.detail(id, day, page))
        } else {
            val slot = appliedSlot
            list = receive(if (role == Role.RECEPTION) ReceptionRepository.courts()
                else CourtOperationsRepository.courts(slot?.first, slot?.second))
        }
    }

    private fun change(id: String, command: ChangeCourtStatusRequest) {
        if (!canManage) return
        remote(write = true) {
            val updated = receive(CourtOperationsRepository.change(id, command))
            if (updated != null) {
                nextOperation = null
                reason = ""
                message = "Đã đổi trạng thái sân sang ${CourtOperation.of(updated.trangThaiVanHanh)?.label ?: updated.trangThaiVanHanh}."
            }
            page = 1
            val changeError = error
            detail = receive(CourtOperationsRepository.detail(id, day, page))
            if (changeError != null) error = changeError
        }
    }

    private fun <T> receive(result: AuthResult<T>): T? = when (result) {
        is AuthResult.Failure -> { error = result.message; null }
        is AuthResult.Success -> result.data.also { if (it == null) error = AuthRepository.invalidResponse().message }
    }

    private fun remote(write: Boolean = false, block: suspend () -> Unit) {
        if (busy || session.current.role != role) return
        busy = true
        changing = write
        error = null
        message = null
        render()
        job = viewLifecycleOwner.lifecycleScope.launch {
            try {
                block()
            } finally {
                busy = false
                changing = false
            }
            render()
        }
    }

    private fun pickDate(current: String?, pick: (String) -> Unit) {
        val parts = current?.split('-')?.map(String::toInt)
        val today = Calendar.getInstance()
        DatePickerDialog(requireContext(), { _, year, month, date ->
            pick(String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, date))
        }, parts?.get(0) ?: today.get(Calendar.YEAR), parts?.get(1)?.minus(1) ?: today.get(Calendar.MONTH),
            parts?.get(2) ?: today.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun pickTime(current: String?, pick: (String) -> Unit) {
        val parts = current?.split(':')?.map(String::toInt)
        TimePickerDialog(requireContext(), { _, hour, minute ->
            pick(String.format(Locale.ROOT, "%02d:%02d:00", hour, minute))
        }, parts?.get(0) ?: 18, parts?.get(1) ?: 0, true).show()
    }

    companion object {
        fun forRole(role: Role) = CourtOperationsFragment().apply {
            arguments = Bundle().apply { putString("viewer", role.name) }
        }

        fun forCourt(id: String, role: Role = Role.RECEPTION) = CourtOperationsFragment().apply {
            arguments = Bundle().apply {
                putString("court", id)
                putString("viewer", role.name)
            }
        }
    }
}
