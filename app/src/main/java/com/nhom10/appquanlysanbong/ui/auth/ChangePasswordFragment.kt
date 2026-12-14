package com.nhom10.appquanlysanbong.ui.auth

import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.ChangePasswordRequest
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentChangePasswordBinding

class ChangePasswordFragment : Fragment(R.layout.fragment_change_password) {
    private val permission = localAuthPermission(R.id.btn_update_password)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (SessionStore.accessToken == null) {
            openActorHome()
            return
        }
        val binding = FragmentChangePasswordBinding.bind(view)
        binding.appbar.tvAppbarTitle.text = "Đổi mật khẩu"
        binding.appbar.btnBack.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }

        fun updateStrength(pwd: String) {
            val ctx = requireContext()
            val hasLen = pwd.length >= 8
            val hasUpperAndDigit = pwd.any { it.isUpperCase() } && pwd.any { it.isDigit() }
            val hasSpecial = pwd.any { !it.isLetterOrDigit() }
            val score = (if (pwd.isNotEmpty()) 1 else 0) +
                (if (hasLen) 1 else 0) +
                (if (hasUpperAndDigit) 1 else 0) +
                (if (hasSpecial) 1 else 0)

            val brand = ContextCompat.getColor(ctx, R.color.brand)
            val muted = ContextCompat.getColor(ctx, R.color.border_card)
            val primary = ContextCompat.getColor(ctx, R.color.text_primary)
            val textMuted = ContextCompat.getColor(ctx, R.color.text_muted)

            val bars = listOf(binding.barStrength1, binding.barStrength2, binding.barStrength3, binding.barStrength4)
            bars.forEachIndexed { idx, bar ->
                bar.backgroundTintList = ColorStateList.valueOf(if (idx < score) brand else muted)
            }

            binding.tvStrengthLabel.text = when (score) {
                0, 1 -> "Yếu"
                2 -> "Trung bình"
                3 -> "Khá"
                else -> "Mạnh"
            }
            binding.tvStrengthLabel.setTextColor(if (score >= 3) brand else textMuted)
            binding.tvRuleLength.setTextColor(if (hasLen) primary else textMuted)
            binding.tvRuleUpperDigit.setTextColor(if (hasUpperAndDigit) primary else textMuted)
            binding.tvRuleSpecial.setTextColor(if (hasSpecial) primary else textMuted)
        }

        updateStrength("")
        binding.etNewPassword.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = updateStrength(s?.toString().orEmpty())
        })
        binding.btnUpdatePassword.setOnClickListener {
            val token = SessionStore.accessToken
            if (token == null) {
                openActorHome()
                return@setOnClickListener
            }
            val current = binding.etCurrentPassword.text.toString()
            val password = binding.etNewPassword.text.toString()
            val confirmed = binding.etConfirmPassword.text.toString()
            when {
                current.length !in 1..64 -> binding.etCurrentPassword.error = "Nhập mật khẩu hiện tại tối đa 64 ký tự."
                password.length !in 8..64 -> binding.etNewPassword.error = "Nhập mật khẩu mới từ 8 đến 64 ký tự."
                password == current -> binding.etNewPassword.error = "Mật khẩu mới phải khác mật khẩu hiện tại."
                confirmed != password -> binding.etConfirmPassword.error = "Mật khẩu xác nhận không khớp."
                else -> submitAuth(binding.btnUpdatePassword, binding.passwordProgress, permission,
                    onFailure = {
                        if (it.code == "CURRENT_PASSWORD_INCORRECT") binding.etCurrentPassword.error = it.message
                        else authMessage(it.message)
                    },
                    onSuccess = {
                        if (it.data != true) authMessage(AuthRepository.invalidResponse().message)
                        else if (SessionStore.signOutIfCurrent(token)) {
                            authMessage("Đã đổi mật khẩu. Vui lòng đăng nhập lại.")
                            (requireActivity() as Navigator).navigateAsRoot(LoginFragment())
                        }
                    }) {
                    AuthRepository.changePassword(token, ChangePasswordRequest(current, password, confirmed))
                }
            }
        }
    }
}
