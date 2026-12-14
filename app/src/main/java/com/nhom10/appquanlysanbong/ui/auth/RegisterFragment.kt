package com.nhom10.appquanlysanbong.ui.auth

import android.os.Bundle
import android.util.Patterns
import android.view.View
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.RegisterRequest
import com.nhom10.appquanlysanbong.data.remote.RegisteredUser
import com.nhom10.appquanlysanbong.databinding.FragmentRegisterBinding

class RegisterFragment : Fragment(R.layout.fragment_register) {
    private val localNetworkPermission = localAuthPermission(R.id.btnRegister)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val screen = FragmentRegisterBinding.bind(view)
        screen.appbar.tvAppbarTitle.setText(R.string.register_title)
        screen.appbar.btnBack.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        screen.btnRegister.setOnClickListener { submit(screen) }
    }

    private fun submit(screen: FragmentRegisterBinding) {
        val name = screen.edtFullName.text.toString().trim().replace(Regex("[\\p{Z}\\s]+"), " ")
        val phone = normalizePhone(screen.edtRegPhone.text.toString())
        val email = screen.edtEmail.text.toString().trim().ifEmpty { null }
        val password = screen.edtRegPassword.text.toString()
        val confirm = screen.edtConfirmPassword.text.toString()
        val fields = with(screen) { listOf(edtFullName, edtRegPhone, edtEmail, edtRegPassword, edtConfirmPassword) }
        fields.forEach { it.error = null }
        if (name.length !in 1..80) screen.edtFullName.error = getString(R.string.auth_invalid_name)
        if (!validPhone(phone)) screen.edtRegPhone.error = getString(R.string.auth_invalid_phone)
        if (email != null && (email.length > 100 || !Patterns.EMAIL_ADDRESS.matcher(email).matches()))
            screen.edtEmail.error = getString(R.string.auth_invalid_email)
        if (password.length !in 8..64) screen.edtRegPassword.error = getString(R.string.auth_register_password)
        if (confirm.isEmpty() || confirm != password)
            screen.edtConfirmPassword.error = getString(R.string.auth_password_mismatch)
        fields.firstOrNull { it.error != null }?.let { it.requestFocus(); return }

        submitAuth<RegisteredUser>(screen.btnRegister, screen.authProgress, localNetworkPermission,
            onFailure = { failure ->
                val field = when (failure.code) {
                    "INVALID_NAME" -> screen.edtFullName
                    "INVALID_PHONE", "PHONE_EXISTS" -> screen.edtRegPhone
                    "INVALID_EMAIL" -> screen.edtEmail
                    "INVALID_PASSWORD" -> screen.edtRegPassword
                    "PASSWORD_MISMATCH" -> screen.edtConfirmPassword
                    else -> null
                }
                if (field == null) authMessage(failure.message) else {
                    field.error = failure.message
                    field.requestFocus()
                }
            },
            onSuccess = { result ->
                if (!result.data?.maTaiKhoan.isNullOrBlank() && !result.data?.maKH.isNullOrBlank()) {
                    screen.edtRegPassword.text.clear()
                    screen.edtConfirmPassword.text.clear()
                    authMessage(result.message ?: "Đăng ký thành công.")
                    (requireActivity() as Navigator).navigateAsRoot(LoginFragment.newInstance(phone))
                } else {
                    authMessage(AuthRepository.invalidResponse().message)
                }
            }) {
            AuthRepository.register(RegisterRequest(name, phone, email, password, confirm))
        }
    }
}
