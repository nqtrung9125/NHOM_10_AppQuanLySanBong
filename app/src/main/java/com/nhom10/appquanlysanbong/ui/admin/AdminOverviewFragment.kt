package com.nhom10.appquanlysanbong.ui.admin

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AdminAccountDetail
import com.nhom10.appquanlysanbong.data.remote.AdminAccountRepository
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.EmployeeContactRequest
import com.nhom10.appquanlysanbong.data.remote.EmployeeProfileRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class AdminOverviewFragment : WorkspaceFragment() {
    override val role = Role.ADMIN
    override val title get() = if (isProfile) "Thông tin cá nhân" else "Tổng quan hệ thống"
    private val isProfile get() = arguments?.getBoolean("profile") == true
    private var profile: AdminAccountDetail? = null
    private var dashboard = AdminOverviewData()
    private var request: Job? = null
    private var loading = false
    private var error: String? = null
    private var saved = false
    private var draft: EmployeeContactRequest? = null

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onPause() {
        request?.cancel()
        loading = false
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        if (loading && isProfile) {
            emptyState("Đang tải dữ liệu…")
            return
        }
        error?.let { notice(it, WorkspaceContent.Tone.DANGER) }
        if (saved) notice("Đã cập nhật thông tin liên hệ.", WorkspaceContent.Tone.SUCCESS)
        button("Tải lại") { load() }
        if (isProfile) profile?.let { showProfile(it) }
        else adminDashboard(requireContext(), dashboard,
            openAudit = { navigator.navigateTo(AdminAuditLogsFragment.forEntry(it)) },
            openAuditList = { navigator.navigateTo(AdminAuditLogsFragment()) }
        )
    }

    private fun WorkspaceContent.showProfile(detail: AdminAccountDetail) {
        val account = detail.taiKhoan
        recordCard(requireContext(), account.hoTen ?: account.tenDangNhap, account.trangThai.accountStatusLabel(),
            account.trangThai.accountStatusTone()) {
            valueRow("Mã tài khoản", account.maTaiKhoan)
            valueRow("Tên đăng nhập", account.tenDangNhap)
            valueRow("Điện thoại đăng nhập", account.soDienThoaiDangNhap ?: "Chưa có")
            valueRow("Email", account.email ?: "Chưa có")
            valueRow("Vai trò", account.vaiTro.accountRoleLabel())
        }
        detail.nhanVien?.let { employee ->
            card("Thông tin liên hệ nhân viên") {
                val email = input("Email", draft?.email ?: employee.email.orEmpty())
                val address = input("Địa chỉ", draft?.diaChi ?: employee.diaChi.orEmpty())
                button("Lưu thông tin liên hệ", primary = true) {
                    val change = EmployeeContactRequest(email.text.toString(), address.text.toString())
                    draft = change
                    runRequest {
                        if (read(EmployeeProfileRepository.update(change)) != null) {
                            draft = null
                            saved = true
                            refreshProfile()
                        }
                    }
                }
            }
        }
    }

    private fun load() = runRequest {
        if (isProfile) refreshProfile()
        else {
            dashboard = AdminOverviewData()
            render()
            dashboard.refresh { render() }
        }
    }

    private suspend fun refreshProfile() {
        profile = read(AdminAccountRepository.detail(session.current.id))
    }

    private fun runRequest(block: suspend () -> Unit) {
        if (loading || session.current.role != role) return
        loading = true
        error = null
        saved = false
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            block()
            loading = false
            render()
        }
    }

    private fun <T> read(result: AuthResult<T>): T? = when (result) {
        is AuthResult.Success -> result.data.also {
            if (it == null) error = AuthRepository.invalidResponse().message
        }
        is AuthResult.Failure -> null.also { error = result.message }
    }

    companion object {
        fun profile() = AdminOverviewFragment().apply {
            arguments = Bundle().apply { putBoolean("profile", true) }
        }
    }
}
