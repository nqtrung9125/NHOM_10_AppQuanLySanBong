package com.nhom10.appquanlysanbong.ui.reception

import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.util.Patterns
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.EmployeeContactRequest
import com.nhom10.appquanlysanbong.data.remote.EmployeeProfile
import com.nhom10.appquanlysanbong.data.remote.EmployeeProfileRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ReceptionProfileFragment : WorkspaceFragment() {
    override val title = "Thông tin cá nhân"
    override val role get() = if (arguments?.getBoolean("manager") == true) Role.MANAGER else Role.RECEPTION

    private var profile: EmployeeProfile? = null
    private var editing = false
    private var email = ""
    private var address = ""
    private var busy = false
    private var error: String? = null
    private var saved = false
    private var job: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        editing = savedInstanceState?.getBoolean("editing") ?: false
        email = savedInstanceState?.getString("email").orEmpty()
        address = savedInstanceState?.getString("address").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("editing", editing)
        outState.putString("email", email)
        outState.putString("address", address)
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onPause() {
        job?.cancel()
        busy = false
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        if (busy) {
            emptyState("Đang tải thông tin cá nhân…")
            return
        }
        if (saved) notice("Đã lưu thông tin liên hệ.", Tone.SUCCESS)
        error?.let { notice(it, Tone.DANGER) }
        button("Tải lại") { load() }
        val person = profile ?: return
        card(person.hoTen) {
            valueRow("Mã nhân viên", person.maNV)
            valueRow("Vai trò tài khoản", Role.fromDatabase(person.vaiTro)?.label ?: person.vaiTro)
            valueRow("Chức vụ", person.chucVu)
            valueRow("Ngày vào làm", person.ngayVaoLam?.sqlDateLabel() ?: "Chưa cung cấp")
            val status = when (person.trangThaiLamViec) {
                "DANG_LAM" -> "Đang làm việc"
                "NGHI_VIEC" -> "Đã nghỉ việc"
                else -> person.trangThaiLamViec
            }
            valueRow("Trạng thái làm việc", status)
        }
        if (role == Role.RECEPTION) card("Ca đang trực") {
            val shift = person.caDangTruc
            if (shift == null) paragraph("Hiện không có ca đang trực.")
            else {
                heading(shift.tenCa, size = 14f)
                shiftSlot(shift)
            }
            if (person.trangThaiLamViec == "DANG_LAM")
                button("Xem lịch làm việc và đổi ca") { navigator.navigateTo(ReceptionShiftsFragment()) }
        }
        card("Liên hệ") {
            valueRow("Số điện thoại", person.soDienThoai ?: "Chưa cung cấp")
            if (editing) contactForm()
            else {
                valueRow("Email", person.email ?: "Chưa cung cấp")
                valueRow("Địa chỉ", person.diaChi ?: "Chưa cung cấp")
                button("Sửa thông tin liên hệ") {
                    email = person.email.orEmpty()
                    address = person.diaChi.orEmpty()
                    editing = true
                    saved = false
                    render()
                }
            }
        }
    }

    private fun WorkspaceContent.contactForm() {
        val mail = input("Email", email).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            filters = arrayOf(InputFilter.LengthFilter(100))
            doAfterTextChanged { email = it?.toString().orEmpty() }
        }
        val location = input("Địa chỉ", address).apply {
            filters = arrayOf(InputFilter.LengthFilter(250))
            doAfterTextChanged { address = it?.toString().orEmpty() }
        }
        button("Lưu thông tin liên hệ", primary = true) {
            val newEmail = email.trim()
            val newAddress = address.trim()
            if (newEmail.isNotEmpty() && (newEmail.length > 100 || !Patterns.EMAIL_ADDRESS.matcher(newEmail).matches())) {
                mail.error = "Email phải đúng định dạng và tối đa 100 ký tự."
                return@button
            }
            if (newAddress.length > 250 || newAddress.any(Char::isISOControl)) {
                location.error = "Địa chỉ không hợp lệ hoặc quá 250 ký tự."
                return@button
            }
            remote {
                val updated = receive(EmployeeProfileRepository.update(EmployeeContactRequest(newEmail, newAddress)))
                if (updated != null) {
                    profile = updated
                    editing = false
                    saved = true
                }
            }
        }
        button("Hủy chỉnh sửa") {
            editing = false
            error = null
            render()
        }
    }

    private fun load() = remote { profile = receive(EmployeeProfileRepository.profile()) }

    private fun receive(result: AuthResult<EmployeeProfile>): EmployeeProfile? = when (result) {
        is AuthResult.Failure -> { error = result.message; null }
        is AuthResult.Success -> result.data.also { if (it == null) error = AuthRepository.invalidResponse().message }
    }

    private fun remote(block: suspend () -> Unit) {
        if (busy || session.current.role != role) return
        busy = true
        saved = false
        error = null
        render()
        job = viewLifecycleOwner.lifecycleScope.launch {
            block()
            busy = false
            render()
        }
    }

    companion object {
        fun forManager() = ReceptionProfileFragment().apply {
            arguments = Bundle().apply { putBoolean("manager", true) }
        }
    }
}
