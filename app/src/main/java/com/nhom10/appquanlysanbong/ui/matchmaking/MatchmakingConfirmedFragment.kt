package com.nhom10.appquanlysanbong.ui.matchmaking

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.MatchProposalItem
import com.nhom10.appquanlysanbong.data.remote.MatchmakingApiRepository
import com.nhom10.appquanlysanbong.databinding.FragmentMatchmakingConfirmedBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.courts.CourtListFragment
import kotlinx.coroutines.launch

/** KH-53 Cáp kèo thành công (xác nhận lịch đấu). */
class MatchmakingConfirmedFragment : Fragment(R.layout.fragment_matchmaking_confirmed) {

    private var _binding: FragmentMatchmakingConfirmedBinding? = null
    private val binding get() = _binding!!

    private var proposalId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        proposalId = arguments?.getString(ARG_PROPOSAL_ID)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMatchmakingConfirmedBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Cáp kèo thành công"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        BottomNav.setup(binding.bottomNav, NavTab.MATCH, navigator)

        binding.btnHome.setOnClickListener {
            navigator.navigateAsRoot(CourtListFragment())
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val res = MatchmakingApiRepository.myProposals(1)
            if (_binding != null && isAdded && res is AuthResult.Success) {
                val prop = res.data?.items.orEmpty().firstOrNull { it.maDeXuat == proposalId }
                if (prop != null) bindProposal(prop)
            }
        }
    }

    private fun bindProposal(p: MatchProposalItem) {
        val mySideA = p.benCuaToi == "A"
        val myTeam = if (mySideA) p.hoTenA else p.hoTenB
        val partnerTeam = if (mySideA) p.hoTenB else p.hoTenA
        val total = (p.tienSanDaChot ?: p.tienSanDuKien ?: 0L).toInt()
        val deposit = (p.tienCocYeuCau ?: p.tienCocDuKien ?: 0L).toInt()
        val dayPart = p.batDau.take(10).takeLast(5).replace("-", "/")
        val startPart = p.batDau.substringAfter('T').take(5)
        val endPart = p.ketThuc.substringAfter('T').take(5)

        binding.tvConfTeams.text = "$myTeam × $partnerTeam"
        binding.tvConfCourt.text = "${p.tenMon} · ${p.tenSan}"
        binding.tvConfTime.text = "$dayPart · $startPart – $endPart"
        binding.tvConfCode.text = "Mã đặt sân ${p.maDatSan ?: p.maDeXuat}"

        binding.tvConfShare.text = "Tổng tiền sân: ${total.vnd()}"
        binding.tvConfDeposit.text = "Tiền cọc trên phiếu: ${deposit.vnd()}"
        binding.tvConfRemain.text = "Còn lại tại sân: ${(total - deposit).vnd()}"
        binding.tvConfTotalDeposit.text = "Phiếu đứng tên ${p.hoTenA}"
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_PROPOSAL_ID = "proposal_id"
        fun newInstance(proposalId: String) = MatchmakingConfirmedFragment().apply {
            arguments = Bundle().apply { putString(ARG_PROPOSAL_ID, proposalId) }
        }
    }
}
