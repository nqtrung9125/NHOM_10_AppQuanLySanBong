package com.nhom10.appquanlysanbong.ui.matchmaking

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.booking.ScheduleDays
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CreateMatchRequest
import com.nhom10.appquanlysanbong.data.remote.MatchmakingApiRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentMatchmakingRequestBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.sportFilters
import kotlinx.coroutines.launch

/** KH-46 Nhờ nhân viên cáp kèo. */
class MatchmakingRequestFragment : Fragment(R.layout.fragment_matchmaking_request) {

    private var _binding: FragmentMatchmakingRequestBinding? = null
    private val binding get() = _binding!!

    private var selectedSport: String? = null
    private var sportsFromApi: List<ReceptionSport> = emptyList()
    private var status = "Đang tải môn thể thao…"
    private var submitting = false
    private val dayStr = ScheduleDays.date(1)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMatchmakingRequestBinding.bind(view)
        if (savedInstanceState != null) selectedSport = savedInstanceState.getString("maMon")
        submitting = false

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Nhờ nhân viên cáp kèo"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        BottomNav.setup(binding.bottomNav, NavTab.MATCH, navigator)

        renderFields()
        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = MatchmakingApiRepository.sports()) {
                is AuthResult.Success -> {
                    sportsFromApi = result.data.orEmpty()
                    if (sportsFromApi.none { it.maMon == selectedSport }) selectedSport = null
                    status = if (sportsFromApi.isEmpty()) "Chưa có môn thể thao." else "Chọn môn thể thao."
                }
                is AuthResult.Failure -> status = result.message
            }
            renderFields()
        }

        binding.btnViewSentProposals.setOnClickListener {
            navigator.navigateTo(MatchmakingMyRequestsFragment())
        }

        binding.btnSendRequest.setOnClickListener {
            if (SessionStore.current.role != Role.CUSTOMER) {
                Toast.makeText(requireContext(), "Vui lòng đăng nhập tài khoản khách hàng.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val maMon = selectedSport ?: return@setOnClickListener
            val playerCount = binding.reqPlayers.text.toString().toIntOrNull()
            if (playerCount == null || playerCount !in 1..255) {
                binding.reqPlayers.error = "Nhập số người từ 1 đến 255."
                return@setOnClickListener
            }
            val startIso = "${dayStr}T18:00:00"
            val endIso = "${dayStr}T19:00:00"

            submitting = true
            renderFields()
            viewLifecycleOwner.lifecycleScope.launch {
                val res = MatchmakingApiRepository.create(
                    CreateMatchRequest(
                        maMon = maMon,
                        batDauRanh = startIso,
                        ketThucRanh = endIso,
                        trinhDo = 2,
                        soNguoi = playerCount,
                        ghiChu = "Tìm đối qua app (${SessionStore.current.name})"
                    )
                )
                if (_binding == null || !isAdded) return@launch
                submitting = false
                renderFields()
                when (res) {
                    is AuthResult.Success -> {
                        if (res.data == null) {
                            Toast.makeText(requireContext(), "Máy chủ chưa trả thông tin yêu cầu.", Toast.LENGTH_LONG).show()
                            return@launch
                        }
                        navigator.navigateTo(MatchmakingMyRequestsFragment.newInstance(res.data.maYeuCau))
                    }
                    is AuthResult.Failure -> {
                        Toast.makeText(requireContext(), res.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("maMon", selectedSport)
    }

    private fun renderFields() {
        val sport = sportsFromApi.firstOrNull { it.maMon == selectedSport }
        binding.sportFilters.sportFilters(sportsFromApi, selectedSport, includeAll = false) {
            if (!submitting) {
                selectedSport = it
                renderFields()
            }
        }
        binding.tvReqShape.text = sport?.let { "Tìm đội đối · ${it.tenMon}" } ?: status
        binding.tvReqTime.text = "${dayStr.takeLast(5).replace("-", "/")} · 18:00 – 19:00"
        binding.tvReqLevel.text = "Trung bình · ${SessionStore.current.name}"
        binding.tvReqBudget.text = "Chia đều tiền sân khi chốt"
        binding.btnSendRequest.isEnabled = !submitting && sport != null
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
