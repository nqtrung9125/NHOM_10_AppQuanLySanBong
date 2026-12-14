package com.nhom10.appquanlysanbong.ui.account

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerSocialRepository
import com.nhom10.appquanlysanbong.data.remote.MatchmakingApiRepository
import com.nhom10.appquanlysanbong.data.remote.NotificationRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.databinding.FragmentAccountBinding
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.ui.auth.openActorHome
import com.nhom10.appquanlysanbong.ui.auth.ChangePasswordFragment
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.history.BookingHistoryFragment
import com.nhom10.appquanlysanbong.ui.notifications.NotificationsFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** KH-14 Tài khoản: hồ sơ người dùng, thống kê, lối tắt chức năng và đăng xuất. */
class AccountFragment : Fragment(R.layout.fragment_account) {

    private var _binding: FragmentAccountBinding? = null
    private val binding get() = _binding!!
    private var matchCountRequest: Job? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentAccountBinding.bind(view)

        val navigator = requireActivity() as Navigator
        BottomNav.setup(binding.bottomNav, NavTab.ACCOUNT, navigator)

        val session = SessionStore
        val fullName = session.current.name
        binding.tvUserName.text = fullName
        binding.tvUserPhone.text = session.current.phone.ifBlank { getString(R.string.auth_phone_missing) }
        binding.tvAvatarLetter.text = fullName.substringAfterLast(' ').take(1).uppercase()
        binding.tvBookingCount.text = "—"
        binding.tvUpcomingCount.text = "—"

        binding.tvUnreadBadge.visibility = View.GONE

        binding.btnViewProfile.setOnClickListener {
            navigator.navigateTo(ProfileFragment())
        }
        binding.rowPersonalInfo.setOnClickListener {
            navigator.navigateTo(ProfileFragment())
        }
        binding.rowChangePassword.setOnClickListener { navigator.navigateTo(ChangePasswordFragment()) }

        binding.rowHistory.setOnClickListener {
            navigator.navigateAsRoot(BookingHistoryFragment())
        }
        binding.rowCancelRefund.setOnClickListener {
            navigator.navigateAsRoot(BookingHistoryFragment())
        }
        binding.rowNotifications.setOnClickListener {
            navigator.navigateTo(NotificationsFragment())
        }

        binding.rowLogout.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Đăng xuất")
                .setMessage("Bạn có chắc muốn đăng xuất khỏi tài khoản hiện tại?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Đăng xuất") { _, _ ->
                    session.signOut()
                    openActorHome()
                }
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        binding.tvMatchCount.text = "—"
        matchCountRequest = viewLifecycleOwner.lifecycleScope.launch {
            if (SessionStore.current.role == Role.CUSTOMER) {
                launch {
                    val profRes = CustomerSocialRepository.getProfile()
                    if (profRes is AuthResult.Success && profRes.data != null) {
                        val p = profRes.data
                        _binding?.apply {
                            tvUserName.text = p.hoTen
                            tvUserPhone.text = p.soDienThoai
                            tvAvatarLetter.text = p.hoTen.substringAfterLast(' ').take(1).uppercase()
                            tvBookingCount.text = p.totalBookings.toString()
                            tvUpcomingCount.text = p.upcomingBookings.toString()
                            tvMatchCount.text = p.matchedCount.toString()
                            tvUnreadBadge.visibility = if (p.unreadNotifications > 0) View.VISIBLE else View.GONE
                            tvUnreadBadge.text = p.unreadNotifications.toString()
                            bottomNav.vAccountUnreadDot.visibility =
                                if (p.unreadNotifications > 0) View.VISIBLE else View.GONE
                        }
                    }
                }
            } else {
                launch {
                    val result = MatchmakingApiRepository.confirmedCount()
                    if (result is AuthResult.Success) _binding?.tvMatchCount?.text = result.data?.toString() ?: "—"
                }
                launch {
                    val result = NotificationRepository.unreadCount()
                    val count = (result as? AuthResult.Success<Int>)?.data
                    _binding?.tvUnreadBadge?.apply {
                        visibility = if (count != null && count > 0) View.VISIBLE else View.GONE
                        text = count?.toString().orEmpty()
                    }
                }
            }
        }
    }

    override fun onPause() {
        matchCountRequest?.cancel()
        super.onPause()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
