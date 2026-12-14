package com.nhom10.appquanlysanbong.ui.account

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerProfileDto
import com.nhom10.appquanlysanbong.data.remote.CustomerSocialRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentProfileBinding
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.statusBadge
import kotlinx.coroutines.launch

class ProfileFragment : Fragment(R.layout.fragment_profile) {

    private val levels = listOf("Vui vẻ", "Trung bình", "Khá", "Mạnh")
    private var selectedLevel = 1

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val screen = FragmentProfileBinding.bind(view)
        screen.appbar.tvAppbarTitle.text = "Thông tin cá nhân"
        screen.appbar.btnBack.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }

        val levelChips = listOf(
            screen.chipLevelVuiVe,
            screen.chipLevelTrungBinh,
            screen.chipLevelKha,
            screen.chipLevelManh
        )

        fun updateLevelChips() {
            val ctx = requireContext()
            levelChips.forEachIndexed { idx, chip ->
                val active = idx == selectedLevel
                chip.setBackgroundResource(R.drawable.bg_pill)
                if (active) {
                    chip.backgroundTintList = ContextCompat.getColorStateList(ctx, R.color.brand)
                    chip.setTextColor(ContextCompat.getColor(ctx, android.R.color.white))
                } else {
                    chip.backgroundTintList = null
                    chip.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                }
            }
        }

        levelChips.forEachIndexed { idx, chip ->
            chip.setOnClickListener {
                selectedLevel = idx
                updateLevelChips()
            }
        }

        screen.btnSaveProfile.setOnClickListener {
            if (SessionStore.current.role != Role.CUSTOMER) {
                Toast.makeText(requireContext(), "Tài khoản này không hỗ trợ cập nhật hồ sơ tại đây.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            screen.btnSaveProfile.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val res = CustomerSocialRepository.updateProfile(
                    hoTen = screen.etFullName.text.toString().trim(),
                    email = screen.etEmail.text.toString().trim(),
                    diaChi = screen.etAddress.text.toString().trim(),
                    soCCCD = screen.etCccd.text.toString().trim(),
                    trinhDo = levels[selectedLevel]
                )
                if (!isAdded) return@launch
                screen.btnSaveProfile.isEnabled = true
                when (res) {
                    is AuthResult.Success -> {
                        AuthRepository.refreshAccount()
                        Toast.makeText(requireContext(), "Đã lưu thay đổi vào hệ thống!", Toast.LENGTH_SHORT).show()
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                    }
                    is AuthResult.Failure -> {
                        Toast.makeText(requireContext(), res.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        renderFromSession(screen)
        updateLevelChips()

        if (SessionStore.current.role == Role.CUSTOMER) {
            viewLifecycleOwner.lifecycleScope.launch {
                val res = CustomerSocialRepository.getProfile()
                if (isAdded && res is AuthResult.Success && res.data != null) {
                    renderFromProfile(screen, res.data)
                    updateLevelChips()
                }
            }
        }
    }

    private fun renderFromSession(screen: FragmentProfileBinding) {
        val actor = SessionStore.current
        screen.etFullName.setText(actor.name)
        screen.tvLockedPhone.text = actor.phone.ifBlank { getString(R.string.auth_phone_missing) }
        screen.etEmail.setText(actor.email.orEmpty())
        screen.tvProfileAvatar.text = actor.name.substringAfterLast(' ').take(1).uppercase()
        screen.tvVneidStatus.renderVneidStatus(actor.vneidStatus)
    }

    private fun renderFromProfile(screen: FragmentProfileBinding, p: CustomerProfileDto) {
        screen.etFullName.setText(p.hoTen)
        screen.tvLockedPhone.text = p.soDienThoai.ifBlank { getString(R.string.auth_phone_missing) }
        screen.etEmail.setText(p.email.orEmpty())
        screen.etCccd.setText(p.soCCCDMasked.orEmpty())
        screen.etAddress.setText(p.diaChi.orEmpty())
        screen.tvProfileAvatar.text = p.hoTen.substringAfterLast(' ').take(1).uppercase()
        screen.tvVneidStatus.renderVneidStatus(p.trangThaiVNeID)
        val idx = levels.indexOf(p.trinhDo)
        if (idx >= 0) selectedLevel = idx
    }

    private fun TextView.renderVneidStatus(status: String?) {
        text = when (status) {
            "DA_XAC_THUC" -> "Đã xác thực"
            "CHUA_LIEN_KET", null, "" -> "Chưa liên kết"
            else -> status
        }
        statusBadge(if (status == "DA_XAC_THUC") Tone.SUCCESS else Tone.NEUTRAL)
    }
}
