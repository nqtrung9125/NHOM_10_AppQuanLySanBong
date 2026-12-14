package com.nhom10.appquanlysanbong.ui.matchmaking

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.MatchProposalItem
import com.nhom10.appquanlysanbong.data.remote.MatchmakingApiRepository
import com.nhom10.appquanlysanbong.databinding.FragmentMatchmakingWaitingPaymentBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.booking.BookingDetailFragment
import kotlinx.coroutines.launch

/** KH-52 Chờ đối phương xác nhận / thanh toán cọc. */
class MatchmakingWaitingPaymentFragment : Fragment(R.layout.fragment_matchmaking_waiting_payment) {

    private var _binding: FragmentMatchmakingWaitingPaymentBinding? = null
    private val binding get() = _binding!!

    private var proposalId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        proposalId = arguments?.getString(ARG_PROPOSAL_ID)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMatchmakingWaitingPaymentBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Chờ đối phương xác nhận"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        BottomNav.setup(binding.bottomNav, NavTab.MATCH, navigator)

        binding.btnMyRequests.setOnClickListener {
            navigator.navigateTo(MatchmakingMyRequestsFragment())
        }

        binding.btnCheckStatus.setOnClickListener {
            refreshStatus(navigator, navigateIfReady = true)
        }

        refreshStatus(navigator, navigateIfReady = false)
    }

    private fun refreshStatus(navigator: Navigator, navigateIfReady: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch {
            val res = MatchmakingApiRepository.myProposals(1)
            if (_binding == null || !isAdded) return@launch
            if (res is AuthResult.Success) {
                val prop = res.data?.items.orEmpty().firstOrNull { it.maDeXuat == proposalId }
                if (prop != null) {
                    bindProposal(prop)
                    if (navigateIfReady) {
                        when {
                            prop.maDatSan != null && prop.trangThaiHienThi == "CHO_COC" && prop.benCuaToi == "A" ->
                                navigator.navigateTo(BookingDetailFragment.forBooking(prop.maDatSan))
                            prop.maDatSan != null && prop.trangThaiHienThi in setOf("DA_XAC_NHAN", "DANG_SU_DUNG", "CHO_TAT_TOAN", "HOAN_TAT") ->
                                navigator.navigateTo(MatchmakingConfirmedFragment.newInstance(prop.maDeXuat))
                            else -> Toast.makeText(requireContext(), binding.tvWaitBannerBody.text, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    private fun bindProposal(p: MatchProposalItem) {
        val mySideA = p.benCuaToi == "A"
        val myTeam = if (mySideA) p.hoTenA else p.hoTenB
        val partnerTeam = if (mySideA) p.hoTenB else p.hoTenA
        val partnerAgreed = if (mySideA) p.dongYB else p.dongYA

        binding.tvWaitBannerTitle.text = "Bạn đã đồng ý đề xuất ${p.maDeXuat}"
        binding.tvWaitBannerBody.text = when (p.trangThaiHienThi) {
            "CHO_COC" -> "Đã tạo phiếu. Bên A thanh toán tiền cọc để xác nhận sân."
            "CHO_PHAN_HOI" -> "Đang chờ $partnerTeam phản hồi."
            else -> "Trạng thái hiện tại ${p.trangThaiHienThi}"
        }
        binding.tvWaitTitle.text = "${p.maDeXuat} · ${p.tenSan}"
        binding.tvWaitMyStatus.text = "$myTeam: Đã đồng ý"
        binding.tvWaitPartnerStatus.text = "$partnerTeam: ${if (partnerAgreed == true) "Đã đồng ý" else "Chờ phản hồi"}"
        binding.tvWaitDeadline.text = p.hanGiuCho?.let { "Hạn giữ chỗ: ${it.substringAfter('T').take(5)}" }
            ?: "Trạng thái: ${p.trangThaiHienThi}"
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_PROPOSAL_ID = "proposal_id"
        fun newInstance(proposalId: String) = MatchmakingWaitingPaymentFragment().apply {
            arguments = Bundle().apply { putString(ARG_PROPOSAL_ID, proposalId) }
        }
    }
}
