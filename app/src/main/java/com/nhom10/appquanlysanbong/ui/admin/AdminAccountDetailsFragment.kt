package com.nhom10.appquanlysanbong.ui.admin

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AdminAccountDetail
import com.nhom10.appquanlysanbong.data.remote.AdminAccountItem
import com.nhom10.appquanlysanbong.data.remote.AdminAccountRepository
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.reception.sqlDateLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class AdminAccountDetailsFragment : WorkspaceFragment() {
    override val role = Role.ADMIN
    override val title = "Chi tiết tài khoản"
    private val id get() = requireArguments().getString("account").orEmpty()
    private var detail: AdminAccountDetail? = null
    private var busy = false
    private var error: String? = null
    private var message: String? = null
    private var request: Job? = null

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
            emptyState("Đang xử lý tài khoản…")
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        message?.let { notice(it, Tone.SUCCESS) }
        button("Tải lại") { load() }
        val data = detail ?: return
        val account = data.taiKhoan
        recordCard(requireContext(), "Tài khoản", account.trangThai.accountStatusLabel(),
            account.trangThai.accountStatusTone()) {
            valueRow("Mã tài khoản", account.maTaiKhoan, icon = R.drawable.ic_person)
            valueRow("Tên đăng nhập", account.tenDangNhap)
            valueRow("Số điện thoại đăng nhập", account.soDienThoaiDangNhap ?: "Chưa cung cấp")
            valueRow("Vai trò", account.vaiTro.accountRoleLabel())
        }
        data.khachHang?.let { customer ->
            card("Hồ sơ khách hàng") {
                valueRow("Mã khách hàng", customer.maKH)
                valueRow("Họ tên", customer.hoTen)
                valueRow("Điện thoại liên hệ", customer.soDienThoai)
                valueRow("Email", customer.email ?: "Chưa cung cấp")
                valueRow("Địa chỉ", customer.diaChi ?: "Chưa cung cấp")
                customer.trangThaiVNeID?.let {
                    val verified = it == "DA_XAC_THUC"
                    badge(if (verified) "VNeID · Đã xác thực" else "VNeID · Chưa liên kết",
                        if (verified) Tone.SUCCESS else Tone.NEUTRAL)
                }
            }
        }
        data.nhanVien?.let { employee ->
            card("Hồ sơ nhân viên") {
                valueRow("Mã nhân viên", employee.maNV)
                valueRow("Họ tên", employee.hoTen)
                valueRow("Điện thoại liên hệ", employee.soDienThoai ?: "Chưa cung cấp")
                valueRow("Email", employee.email ?: "Chưa cung cấp")
                valueRow("Địa chỉ", employee.diaChi ?: "Chưa cung cấp")
                valueRow("Chức vụ", employee.chucVu)
                employee.ngayVaoLam?.let { valueRow("Ngày vào làm", it.sqlDateLabel(), icon = R.drawable.ic_status_calendar) }
                valueRow("Trạng thái làm việc", if (employee.trangThaiLamViec == "DANG_LAM") "Đang làm" else "Đã nghỉ việc")
                button("Xem quyền nhân viên") {
                    navigator.navigateTo(AdminEmployeesFragment.forEmployee(employee.maNV))
                }
            }
        }
        if (data.khachHang == null && data.nhanVien == null) paragraph("Tài khoản chưa có hồ sơ liên kết.")

        if (account.vaiTro == Role.ADMIN.databaseValue || account.maTaiKhoan == session.current.id) return
        when (account.trangThai) {
            "CHO_DUYET" -> actionRow("Duyệt tài khoản", {
                confirmStatus(account, "HOAT_DONG", "Duyệt tài khoản", "Tài khoản sẽ được phép đăng nhập.")
            }, "Từ chối tài khoản", danger = true) {
                confirmStatus(account, "TU_CHOI", "Từ chối tài khoản", "Tài khoản sẽ chuyển sang trạng thái Từ chối.")
            }
            "HOAT_DONG" -> dangerButton("Khóa tài khoản") {
                confirmStatus(account, "KHOA", "Khóa tài khoản",
                    "Tài khoản sẽ mất quyền truy cập và các phiên cũ hết hiệu lực.")
            }
            "KHOA" -> button("Mở khóa tài khoản", primary = true) {
                confirmStatus(account, "HOAT_DONG", "Mở khóa tài khoản", "Người dùng cần đăng nhập lại.")
            }
        }
    }

    private fun confirmStatus(account: AdminAccountItem, next: String, label: String, prompt: String) {
        confirm(label, prompt) {
            remote {
                when (val result = AdminAccountRepository.setStatus(id, account.trangThai, next)) {
                    is AuthResult.Success -> {
                        detail = result.data
                        if (detail == null) error = AuthRepository.invalidResponse().message
                        else message = result.message ?: "Đã cập nhật trạng thái tài khoản."
                    }
                    is AuthResult.Failure -> {
                        error = result.message
                        if (result.code == "ACCOUNT_STATUS_CONFLICT") {
                            detail = (AdminAccountRepository.detail(id) as? AuthResult.Success<AdminAccountDetail>)?.data
                        }
                    }
                }
            }
        }
    }

    private fun load() = remote {
        detail = null
        when (val result = AdminAccountRepository.detail(id)) {
            is AuthResult.Failure -> error = result.message
            is AuthResult.Success -> {
                detail = result.data
                if (detail == null) error = AuthRepository.invalidResponse().message
            }
        }
    }

    private fun remote(block: suspend () -> Unit) {
        if (busy || session.current.role != role) return
        busy = true
        error = null
        message = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            block()
            busy = false
            if (session.current.role == role) render()
        }
    }

    companion object {
        fun forAccount(id: String) = AdminAccountDetailsFragment().apply {
            arguments = Bundle().apply { putString("account", id) }
        }
    }
}
