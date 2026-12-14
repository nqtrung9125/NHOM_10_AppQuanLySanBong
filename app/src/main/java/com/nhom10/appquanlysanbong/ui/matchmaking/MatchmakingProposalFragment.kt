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
import com.nhom10.appquanlysanbong.databinding.FragmentMatchmakingProposalBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.booking.BookingDetailFragment
import kotlinx.coroutines.launch

/** KH-47 Xác nhận đề xuất cáp kèo từ nhân viên. */
class MatchmakingProposalFragment : Fragment(R.layout.fragment_matchmaking_proposal) {

    private var _binding: FragmentMatchmakingProposalBinding? = null
    private val binding get() = _binding!!

    private var proposalId: String? = null
    private var currentProposal: MatchProposalItem? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        proposalId = arguments?.getString(ARG_PROPOSAL_ID)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMatchmakingProposalBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Đề xuất cáp kèo"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        BottomNav.setup(binding.bottomNav, NavTab.MATCH, navigator)

        binding.btnReject.isEnabled = false
        binding.btnAccept.isEnabled = false
        binding.btnReject.setOnClickListener {
            val prop = currentProposal ?: return@setOnClickListener
            binding.btnReject.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val res = MatchmakingApiRepository.respond(prop.maDeXuat, false)
                if (_binding == null || !isAdded) return@launch
                binding.btnReject.isEnabled = true
                when (res) {
                    is AuthResult.Success -> {
                        navigator.navigateTo(MatchmakingRejectedFragment.newInstance(prop.maDeXuat))
                    }
                    is AuthResult.Failure -> Toast.makeText(requireContext(), res.message, Toast.LENGTH_LONG).show()
                }
            }
        }

        binding.btnAccept.setOnClickListener {
            val prop = currentProposal ?: return@setOnClickListener
            binding.btnAccept.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val res = MatchmakingApiRepository.respond(prop.maDeXuat, true)
                if (_binding == null || !isAdded) return@launch
                binding.btnAccept.isEnabled = true
                when (res) {
                    is AuthResult.Success -> {
                        val updated = res.data
                        if (updated?.maDatSan != null && updated.benCuaToi == "A") {
                            navigator.navigateTo(BookingDetailFragment.forBooking(updated.maDatSan))
                        } else {
                            navigator.navigateTo(MatchmakingWaitingPaymentFragment.newInstance(prop.maDeXuat))
                        }
                    }
                    is AuthResult.Failure -> Toast.makeText(requireContext(), res.message, Toast.LENGTH_LONG).show()
                }
            }
        }

        loadProposal()
    }

    private fun loadProposal() {
        viewLifecycleOwner.lifecycleScope.launch {
            val res = MatchmakingApiRepository.myProposals(1)
            if (_binding == null || !isAdded) return@launch
            if (res is AuthResult.Success) {
                val items = res.data?.items.orEmpty()
                val prop = items.firstOrNull { it.maDeXuat == proposalId }
                if (prop != null) {
                    currentProposal = prop
                    bindProposal(prop)
                    val canRespond = prop.trangThaiHienThi == "CHO_PHAN_HOI" &&
                        (if (prop.benCuaToi == "A") prop.dongYA else prop.dongYB) == null
                    binding.btnReject.isEnabled = canRespond
                    binding.btnAccept.isEnabled = canRespond
                } else {
                    binding.tvPropBannerTitle.text = "Không tìm thấy đề xuất"
                    binding.tvPropBannerBody.text = "Vui lòng chờ lễ tân ghép đối cho bạn."
                }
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

        binding.tvPropBannerTitle.text = "Đề xuất ${p.maDeXuat} từ lễ tân"
        binding.tvPropBannerBody.text = p.hanGiuCho?.let { "Vui lòng phản hồi trước ${it.substringAfter('T').take(5)}" }
            ?: "Hai bên đồng ý để chốt sân"

        binding.tvPropPartner.text = partnerTeam
        binding.tvPropSport.text = "${p.tenMon} · ${p.trangThaiHienThi}"
        binding.tvPropSlot.text = "$dayPart · $startPart – $endPart · ${p.tenSan}"
        binding.tvPropMyTeam.text = "Đội bạn: $myTeam"

        binding.tvPropTeamPrice.text = "Tiền sân: ${total.vnd()}"
        binding.tvPropTeamDeposit.text = "Bên A thanh toán cọc: ${deposit.vnd()}"
        binding.tvPropTotal.text = "Tổng tiền sân ${total.vnd()} · Tổng cọc ${deposit.vnd()}"
        binding.tvPropRemain.text = "Còn lại tại sân: ${(total - deposit).vnd()}"
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_PROPOSAL_ID = "proposal_id"
        fun newInstance(proposalId: String) = MatchmakingProposalFragment().apply {
            arguments = Bundle().apply { putString(ARG_PROPOSAL_ID, proposalId) }
        }
    }
}
