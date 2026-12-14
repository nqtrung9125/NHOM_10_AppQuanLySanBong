package com.nhom10.appquanlysanbong.ui.management

import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ManagementAssignShift
import com.nhom10.appquanlysanbong.data.remote.ManagementShift
import com.nhom10.appquanlysanbong.data.remote.ManagementShiftOptions
import com.nhom10.appquanlysanbong.data.remote.ManagementStaffRepository
import com.nhom10.appquanlysanbong.data.remote.ManagementWeek
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.reception.sqlDateLabel
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal abstract class ManagerStaffScreen : WorkspaceFragment() {
    final override val role = Role.MANAGER
    protected var busy = false
        private set
    protected var error: String? = null
        private set
    protected var message: String? = null
    private var job: Job? = null

    override fun onPause() {
        job?.cancel()
        busy = false
        super.onPause()
    }

    protected fun WorkspaceContent.requestState(): Boolean {
        if (busy) {
            emptyState("Đang xử lý…")
            return true
        }
        message?.let { notice(it, Tone.SUCCESS) }
        error?.let { notice(it, Tone.DANGER) }
        return false
    }

    protected fun <T> receive(result: AuthResult<T>): T? = when (result) {
        is AuthResult.Failure -> { error = result.message; null }
        is AuthResult.Success -> result.data.also { if (it == null) error = AuthRepository.invalidResponse().message }
    }

    protected fun runRequest(action: suspend () -> Unit) {
        if (busy || session.current.role != role) return
        error = null
        message = null
        busy = true
        render()
        job = viewLifecycleOwner.lifecycleScope.launch {
            action()
            busy = false
            render()
        }
    }
}

internal class ManagerWorkScheduleFragment : ManagerStaffScreen() {
    override val title = "Lịch làm việc"
    private var selectedDay: String? = null
    private var week: ManagementWeek? = null
    private var form: DraftForm? = null

    private class DraftForm(val id: String?, val day: String, val options: ManagementShiftOptions,
                            var employee: String?, var shift: String?, var desk: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedDay = savedInstanceState?.getString("week")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("week", selectedDay)
    }

    override fun onResume() {
        super.onResume()
        load(selectedDay)
    }

    private fun load(day: String?) = runRequest {
        selectedDay = day
        week = null
        fetchWeek()
    }

    private suspend fun fetchWeek() {
        week = receive(ManagementStaffRepository.week(selectedDay))
    }

    override fun WorkspaceContent.content() {
        if (requestState()) return
        val draft = form
        if (draft != null) {
            editor(draft)
            return
        }
        button("Yêu cầu đổi ca") { navigator.navigateTo(ManagerSwapRequestsFragment()) }
        button("Tải lại") { load(selectedDay) }
        val schedule = week ?: return
        heading("${schedule.tuNgay.sqlDateLabel()} – ${schedule.denNgay.sqlDateLabel()}")
        schedule.tuanTruoc?.let { button("Tuần trước") { load(it) } }
        schedule.tuanSau?.let { button("Tuần sau") { load(it) } }
        if (selectedDay != null) button("Về tuần này") { load(null) }
        if (schedule.phanCa.any { it.thoiDiemCongBo == null }) {
            button("Công bố lịch tuần", primary = true) {
                confirm("Công bố lịch tuần", "Lễ tân sẽ thấy các phân ca vừa được công bố.") {
                    runRequest {
                        if (receive(ManagementStaffRepository.publish(schedule.tuNgay)) == true) {
                            message = "Đã công bố lịch tuần."
                            fetchWeek()
                        }
                    }
                }
            }
        }
        if (schedule.phanCa.isEmpty()) emptyState("Tuần này chưa có phân ca.")
        val rows = schedule.phanCa.groupBy { it.ngayLamViec }
        schedule.cacNgay.forEach { day ->
            card(day.sqlDateLabel()) {
                rows[day].orEmpty().forEach { shift ->
                    valueRow("${shift.tenCa} · Quầy ${shift.quay}", "${shift.gioBatDau.take(5)}–${shift.gioKetThuc.take(5)}")
                    valueRow("Lễ tân", "${shift.hoTen} (${shift.maNV})")
                    val published = shift.thoiDiemCongBo
                    valueRow("Lịch", published?.let { "Đã công bố · ${it.sqlDateTimeLabel()}" } ?: "Nháp")
                    if (published == null && day >= schedule.homNay) button("Sửa ca nháp") { begin(day, shift) }
                }
                if (day >= schedule.homNay) button("Thêm phân ca nháp") { begin(day, null) }
            }
        }
    }

    private fun begin(day: String, shift: ManagementShift?) = runRequest {
        val options = receive(ManagementStaffRepository.options()) ?: return@runRequest
        form = DraftForm(shift?.maPhanCa, day, options, shift?.maNV, shift?.maCa, shift?.quay ?: "A")
    }

    private fun WorkspaceContent.editor(draft: DraftForm) {
        heading("Phân ca nháp · ${draft.day.sqlDateLabel()}")
        val staff = draft.options.nhanVien
        val shifts = draft.options.ca
        val employee = staff.find { it.maNV == draft.employee }
        val shift = shifts.find { it.maCa == draft.shift }
        if (staff.isEmpty() || shifts.isEmpty()) {
            emptyState("Chưa có đủ nhân viên lễ tân hoặc khung ca để phân công.")
        } else {
            button(employee?.let { "Lễ tân · ${it.hoTen} (${it.maNV})" } ?: "Chọn lễ tân") {
                choose("Lễ tân", staff.map { "${it.hoTen} (${it.maNV})" }) { draft.employee = staff[it].maNV }
            }
            button(shift?.let { "Ca · ${it.tenCa}" } ?: "Chọn ca") {
                choose("Khung ca", shifts.map { "${it.tenCa} · ${it.gioBatDau.take(5)}–${it.gioKetThuc.take(5)}" }) {
                    draft.shift = shifts[it].maCa
                }
            }
            button("Quầy ${draft.desk}") {
                val desks = listOf("A", "B")
                choose("Chọn quầy", desks) { draft.desk = desks[it] }
            }
            if (employee != null && shift != null) button("Lưu phân ca nháp", primary = true) {
                runRequest {
                    val request = ManagementAssignShift(draft.day, employee.maNV, shift.maCa, draft.desk)
                    if (receive(ManagementStaffRepository.assign(draft.id, request)) == true) {
                        form = null
                        message = "Đã lưu phân ca nháp."
                        fetchWeek()
                    }
                }
            }
        }
        button("Quay lại lịch") {
            form = null
            load(selectedDay)
        }
    }

    private fun choose(title: String, labels: List<String>, select: (Int) -> Unit) {
        AlertDialog.Builder(requireContext()).setTitle(title).setItems(labels.toTypedArray()) { _, position ->
            select(position)
            render()
        }.setNegativeButton("Quay lại", null).show()
    }
}
