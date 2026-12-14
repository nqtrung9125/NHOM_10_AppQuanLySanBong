package com.nhom10.appquanlysanbong.ui.admin

import android.os.Bundle
import android.text.InputFilter
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AdminEmployee
import com.nhom10.appquanlysanbong.data.remote.AdminEmployeeRepository
import com.nhom10.appquanlysanbong.data.remote.AdminEmployeeRoleConditions
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class AdminEmployeesFragment : WorkspaceFragment() {
    override val role = Role.ADMIN
    override val title get() = if (id == null) "Phân quyền nhân viên" else "Chi tiết quyền nhân viên"
    private val id get() = arguments?.getString("employee")
    private val roles = listOf(null) + Role.entries.filter { it.databaseValue != null }
    private val workStates = listOf(null, "DANG_LAM", "NGHI_VIEC")
    private var roleIndex = 0
    private var workIndex = 0
    private var page = 1
    private var keyword = ""

    private var rows: ReceptionPage<AdminEmployee>? = null
    private var conditions: AdminEmployeeRoleConditions? = null
    private var busy = false
    private var error: String? = null
    private var message: String? = null
    private var request: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        roleIndex = savedInstanceState?.getInt("role")?.takeIf { it in roles.indices } ?: 0
        workIndex = savedInstanceState?.getInt("work")?.takeIf { it in workStates.indices } ?: 0
        page = savedInstanceState?.getInt("page")?.coerceAtLeast(1) ?: 1
        keyword = savedInstanceState?.getString("keyword").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("role", roleIndex)
        outState.putInt("work", workIndex)
        outState.putInt("page", page)
        outState.putString("keyword", keyword)
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onPause() {
        request?.cancel()
        busy = false
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        if (busy) {
            emptyState("Đang tải dữ liệu nhân viên…")
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        message?.let { notice(it, Tone.SUCCESS) }
        button("Tải lại") { load() }
        if (id == null) employeeList()
        else conditions?.let { employeeDetail(it) }
    }

    private fun WorkspaceContent.employeeList() {
        val searchInput = input("Mã, tên, số điện thoại hoặc email", keyword).apply {
            filters = arrayOf(InputFilter.LengthFilter(100))
        }
        button("Tìm nhân viên", primary = true) { search(searchInput.text.toString()) }
        filters(requireContext(), roles.map { it?.label ?: "Mọi vai trò" }, roleIndex) {
            roleIndex = it
            search(searchInput.text.toString())
        }
        filters(requireContext(), workStates.map { it?.workStatusLabel() ?: "Mọi trạng thái làm việc" }, workIndex) {
            workIndex = it
            search(searchInput.text.toString())
        }

        val data = rows ?: return
        if (data.items.isEmpty()) emptyState("Chưa tìm thấy nhân viên phù hợp.")
        data.items.forEach { employee ->
            recordCard(requireContext(), employee.hoTen, employee.trangThaiTaiKhoan.accountStatusLabel(),
                employee.trangThaiTaiKhoan.accountStatusTone()) {
                valueRow("Mã nhân viên", employee.maNV, icon = R.drawable.ic_person)
                valueRow("Vai trò", employee.vaiTro.accountRoleLabel())
                valueRow("Điện thoại liên hệ", employee.soDienThoai ?: "Chưa cung cấp")
                valueRow("Email", employee.email ?: "Chưa cung cấp")
                valueRow("Chức vụ", employee.chucVu)
                valueRow("Trạng thái làm việc", employee.trangThaiLamViec.workStatusLabel())
                button("Xem chi tiết quyền", primary = true) { navigator.navigateTo(forEmployee(employee.maNV)) }
            }
        }
        receptionPageNavigation(data.page, data.hasMore) {
            page = it
            load()
            scrollToTop()
        }
    }

    private fun search(value: String) {
        keyword = value.trim()
        page = 1
        load()
    }

    private fun WorkspaceContent.employeeDetail(data: AdminEmployeeRoleConditions) {
        val employee = data.nhanVien
        card(employee.hoTen) {
            valueRow("Mã nhân viên", employee.maNV)
            valueRow("Điện thoại liên hệ", employee.soDienThoai ?: "Chưa cung cấp")
            valueRow("Email", employee.email ?: "Chưa cung cấp")
            valueRow("Chức vụ", employee.chucVu)
            valueRow("Trạng thái làm việc", employee.trangThaiLamViec.workStatusLabel())
        }
        recordCard(requireContext(), "Tài khoản liên kết", employee.trangThaiTaiKhoan.accountStatusLabel(),
            employee.trangThaiTaiKhoan.accountStatusTone()) {
            valueRow("Mã tài khoản", employee.maTaiKhoan, icon = R.drawable.ic_person)
            valueRow("Tên đăng nhập", employee.tenDangNhap)
            valueRow("Số đăng nhập", employee.soDienThoaiDangNhap ?: "Chưa cung cấp")
            valueRow("Vai trò hiện tại", employee.vaiTro.accountRoleLabel(), emphasized = true)
        }
        card("Lịch làm việc và đổi ca") {
            valueRow("Ca đã công bố đang trong khung giờ", data.soCaDangTruc.toString())
            valueRow("Ca sắp tới đã công bố", data.soCaSapToiDaCongBo.toString())
            valueRow("Yêu cầu đổi ca đang chờ", data.soYeuCauDoiCaChoDuyet.toString())
            if (data.hasPendingWork()) notice("Nhân viên còn ca làm hoặc yêu cầu đổi ca cần xem xét.", Tone.WARNING)
        }

        val next = data.vaiTroMoi
        if (next == null) {
            data.lyDoKhongTheDoi?.let { notice(it) }
            return
        }
        card("Đổi vai trò") {
            valueRow("Vai trò mới", next.accountRoleLabel())
            if (employee.trangThaiTaiKhoan != "HOAT_DONG") {
                paragraph("Quyền mới có hiệu lực truy cập khi tài khoản được hoạt động.")
            }
            button("Chuyển thành ${next.accountRoleLabel()}", primary = true) {
                confirm("Xác nhận đổi vai trò", confirmation(data, next)) { changeRole(employee, next) }
            }
        }
    }

    private fun confirmation(data: AdminEmployeeRoleConditions, next: String): String {
        val employee = data.nhanVien
        return buildString {
            append("${employee.hoTen}: ${employee.vaiTro.accountRoleLabel()} → ${next.accountRoleLabel()}. ")
            if (next == "QUAN_LY") {
                append("Nhân viên chuyển từ quyền trực quầy và tất toán sang quyền quản lý lịch và xử lý hoàn cọc. ")
            } else {
                append("Nhân viên mất quyền quản lý lịch và xử lý hoàn cọc. Tất toán cần ca trực hợp lệ. ")
            }
            if (data.hasPendingWork()) {
                append("Có ca đã công bố hoặc yêu cầu đổi ca đang chờ. Lịch và các yêu cầu hiện có được giữ lại. ")
            }
            append("Nhân viên cần đăng nhập lại để sử dụng quyền mới.")
        }
    }

    private fun AdminEmployeeRoleConditions.hasPendingWork() =
        soCaDangTruc > 0 || soCaSapToiDaCongBo > 0 || soYeuCauDoiCaChoDuyet > 0

    private fun changeRole(employee: AdminEmployee, next: String) = remote {
        when (val result = AdminEmployeeRepository.changeRole(employee.maNV, employee.vaiTro, next)) {
            is AuthResult.Success -> {
                if (result.data != null) {
                    message = result.message ?: "Đã cập nhật vai trò nhân viên."
                    conditions = receive(AdminEmployeeRepository.conditions(employee.maNV))
                } else {
                    error = AuthRepository.invalidResponse().message
                    conditions = null
                }
            }
            is AuthResult.Failure -> {
                if (result.code == "EMPLOYEE_ROLE_CONFLICT" || result.code == "FORBIDDEN") {
                    conditions = receive(AdminEmployeeRepository.conditions(employee.maNV))
                }
                error = result.message
            }
        }
    }

    private fun load() = remote {
        val employeeId = id
        if (employeeId != null) {
            conditions = receive(AdminEmployeeRepository.conditions(employeeId))
        } else {
            val term = keyword.takeIf(String::isNotBlank)
            val roleFilter = roles[roleIndex]?.databaseValue
            val workFilter = workStates[workIndex]
            rows = receive(AdminEmployeeRepository.employees(term, roleFilter, workFilter, page))
            if (page > 1 && rows?.items?.isEmpty() == true) {
                page = 1
                rows = receive(AdminEmployeeRepository.employees(term, roleFilter, workFilter, page))
            }
        }
    }

    private fun <T> receive(result: AuthResult<T>): T? = when (result) {
        is AuthResult.Failure -> { error = result.message; null }
        is AuthResult.Success -> result.data.also {
            if (it == null) error = AuthRepository.invalidResponse().message
        }
    }

    private fun remote(block: suspend () -> Unit) {
        if (busy || session.current.role != role) return
        error = null
        message = null
        busy = true
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            block()
            busy = false
            if (session.current.role == role) render()
        }
    }

    companion object {
        fun forEmployee(id: String) = AdminEmployeesFragment().apply {
            arguments = Bundle().apply { putString("employee", id) }
        }
    }
}

private fun String.workStatusLabel() = when (this) {
    "DANG_LAM" -> "Đang làm việc"
    "NGHI_VIEC" -> "Đã nghỉ việc"
    else -> this
}
