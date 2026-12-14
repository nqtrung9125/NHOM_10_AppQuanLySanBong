package com.nhom10.appquanlysanbong.ui.auth

import android.os.Bundle
import android.text.method.PasswordTransformationMethod
import android.view.View
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.LoginData
import com.nhom10.appquanlysanbong.data.remote.LoginRequest
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentLoginBinding

class LoginFragment : Fragment(R.layout.fragment_login) {
    private val localNetworkPermission = localAuthPermission(R.id.btnLogin)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val screen = FragmentLoginBinding.bind(view)
        if (savedInstanceState == null) screen.edtPhone.setText(arguments?.getString("phone"))
        val navigator = requireActivity() as Navigator
        screen.btnGuest.setOnClickListener { openActorHome() }
        screen.tvRegister.setOnClickListener { navigator.navigateTo(RegisterFragment()) }
        screen.btnShowPassword.setOnClickListener {
            val password = screen.edtPassword
            val show = password.transformationMethod is PasswordTransformationMethod
            password.transformationMethod = if (show) null else PasswordTransformationMethod.getInstance()
            password.setSelection(password.text.length)
            screen.btnShowPassword.setText(if (show) R.string.auth_hide_password else R.string.auth_show_password)
        }
        screen.btnLogin.setOnClickListener {
            val phone = normalizePhone(screen.edtPhone.text.toString())
            val password = screen.edtPassword.text.toString()
            screen.edtPhone.error = null
            screen.edtPassword.error = null
            if (!validPhone(phone)) screen.edtPhone.error = getString(R.string.auth_invalid_phone)
            if (password.isEmpty() || password.length > 64)
                screen.edtPassword.error = getString(R.string.auth_login_password)
            if (screen.edtPhone.error != null || screen.edtPassword.error != null) return@setOnClickListener

            submitAuth<LoginData>(screen.btnLogin, screen.authProgress, localNetworkPermission,
                onFailure = { failure ->
                    when (failure.code) {
                        "INVALID_PHONE" -> screen.edtPhone.error = failure.message
                        "INVALID_PASSWORD", "INVALID_CREDENTIALS" -> screen.edtPassword.error = failure.message
                        else -> authMessage(failure.message)
                    }
                },
                onSuccess = { result ->
                    val data = result.data
                    val actor = data?.user?.toActor()
                    val token = data?.accessToken
                    if (data != null && actor != null && !token.isNullOrBlank() &&
                        data.tokenType == "Bearer" && data.expiresIn in 1..7200
                    ) {
                        screen.edtPassword.text.clear()
                        SessionStore.establish(token, actor, data.expiresIn)
                        openActorHome()
                    } else {
                        authMessage(AuthRepository.invalidResponse().message)
                    }
                }) {
                AuthRepository.login(LoginRequest(phone, password))
            }
        }
    }

    companion object {
        fun newInstance(phone: String) = LoginFragment().apply {
            arguments = Bundle().apply { putString("phone", phone) }
        }
    }
}
