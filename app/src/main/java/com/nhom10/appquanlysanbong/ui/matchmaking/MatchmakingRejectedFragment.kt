package com.nhom10.appquanlysanbong.ui.matchmaking

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.MatchmakingApiRepository
import com.nhom10.appquanlysanbong.databinding.FragmentMatchmakingRejectedBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.launch

/** KH-49 Đã từ chối đề xuất cáp kèo. */
class MatchmakingRejectedFragment : Fragment(R.layout.fragment_matchmaking_rejected) {

    private var _binding: FragmentMatchmakingRejectedBinding? = null
    private val binding get() = _binding!!

    private var proposalId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        proposalId = arguments?.getString(ARG_PROPOSAL_ID)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMatchmakingRejectedBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Đã từ chối đề xuất"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        BottomNav.setup(binding.bottomNav, NavTab.MATCH, navigator)

        binding.btnMyRequests.setOnClickListener {
            navigator.navigateTo(MatchmakingMyRequestsFragment())
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val res = MatchmakingApiRepository.myProposals(1)
            if (_binding != null && isAdded && res is AuthResult.Success) {
                val prop = res.data?.items.orEmpty().firstOrNull { it.maDeXuat == proposalId }
                    ?: res.data?.items.orEmpty().firstOrNull()
                if (prop != null) {
                    val myTeam = if (prop.benCuaToi == "A") prop.hoTenA else prop.hoTenB
                    val dayPart = prop.batDau.take(10).takeLast(5).replace("-", "/")
                    val startPart = prop.batDau.substringAfter('T').take(5)
                    val endPart = prop.ketThuc.substringAfter('T').take(5)
                    val teamShare = ((prop.tienSanDaChot ?: prop.tienSanDuKien ?: 0L) / 2).toInt()
                    binding.tvRejTitle.text = "${prop.maDeXuat} · $myTeam"
                    binding.tvRejMeta.text = "$dayPart · $startPart – $endPart · ${prop.tenMon}"
                    binding.tvRejDetail.text = "Phần mỗi đội dự kiến: ${teamShare.vnd()}"
                }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_PROPOSAL_ID = "proposal_id"
        fun newInstance(proposalId: String) = MatchmakingRejectedFragment().apply {
            arguments = Bundle().apply { putString(ARG_PROPOSAL_ID, proposalId) }
        }
    }
}
