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
import com.nhom10.appquanlysanbong.data.remote.MatchRequestItem
import com.nhom10.appquanlysanbong.data.remote.MatchmakingApiRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentMatchmakingMyRequestsBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.match.FindMatchFragment
import kotlinx.coroutines.launch

/** KH-50 Theo dõi yêu cầu cáp kèo của tôi. */
class MatchmakingMyRequestsFragment : Fragment(R.layout.fragment_matchmaking_my_requests) {

    private var _binding: FragmentMatchmakingMyRequestsBinding? = null
    private val binding get() = _binding!!

    private var latestProposal: MatchProposalItem? = null
    private var focusRequestId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        focusRequestId = arguments?.getString(ARG_REQUEST_ID)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMatchmakingMyRequestsBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Yêu cầu cáp kèo của tôi"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        BottomNav.setup(binding.bottomNav, NavTab.MATCH, navigator)

        binding.btnViewReceivedProposal.setOnClickListener {
            val prop = latestProposal
            if (prop != null) {
                navigator.navigateTo(MatchmakingProposalFragment.newInstance(prop.maDeXuat))
            } else {
                Toast.makeText(requireContext(), "Hiện chưa có đề xuất nào từ lễ tân.", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnFindMatch.setOnClickListener {
            navigator.navigateAsRoot(FindMatchFragment())
        }

        loadData()
    }

    private fun loadData() {
        if (SessionStore.current.role != Role.CUSTOMER) return
        viewLifecycleOwner.lifecycleScope.launch {
            launch {
                val res = MatchmakingApiRepository.myRequests(1)
                if (_binding != null && isAdded && res is AuthResult.Success) {
                    val items = res.data?.items.orEmpty()
                    val req = items.firstOrNull { it.maYeuCau == focusRequestId } ?: items.firstOrNull()
                    bindRequest(req)
                }
            }
            launch {
                val res = MatchmakingApiRepository.myProposals(1)
                if (_binding != null && isAdded && res is AuthResult.Success) {
                    val proposals = res.data?.items.orEmpty()
                    latestProposal = proposals.firstOrNull()
                    binding.btnViewReceivedProposal.text = if (proposals.isNotEmpty()) {
                        "Xem đề xuất đã nhận (${proposals.size})"
                    } else {
                        "Chưa có đề xuất từ nhân viên"
                    }
                }
            }
        }
    }

    private fun bindRequest(req: MatchRequestItem?) {
        if (req == null) {
            binding.tvReqBannerTitle.text = "Chưa có yêu cầu cáp kèo"
            binding.tvReqBannerBody.text = "Hãy tạo yêu cầu mới để lễ tân hỗ trợ ghép đối."
            binding.tvReqTitle.text = "Chưa có yêu cầu"
            binding.tvReqStatus.text = "—"
            binding.tvReqMeta.text = "—"
            binding.tvReqDetail.text = "—"
            return
        }

        binding.tvReqBannerTitle.text = "Yêu cầu đã gửi đến nhân viên"
        binding.tvReqBannerBody.text = "${req.maYeuCau} · Bạn sẽ nhận thông báo khi có đối phù hợp."
        binding.tvReqTitle.text = "${req.hoTen} · ${req.soNguoi} người"
        binding.tvReqStatus.text = when (req.trangThai) {
            "CHO_GHEP" -> "Chờ nhân viên ghép đôi"
            "DA_GHEP" -> "Đã có đề xuất ghép đôi"
            "DA_RUT" -> "Đã rút yêu cầu"
            else -> req.trangThai
        }
        val dayPart = req.batDauRanh.take(10).takeLast(5).replace("-", "/")
        val startPart = req.batDauRanh.substringAfter('T').take(5)
        val endPart = req.ketThucRanh.substringAfter('T').take(5)
        binding.tvReqMeta.text = "${req.tenMon} · $dayPart · $startPart – $endPart"
        val levelLabel = when (req.trinhDo) {
            1 -> "Vui vẻ"
            2 -> "Trung bình"
            3 -> "Khá"
            else -> "Mạnh"
        }
        binding.tvReqDetail.text = "Trình độ $levelLabel · ${req.ghiChu ?: "Chia đều tiền sân"}"
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_REQUEST_ID = "request_id"
        fun newInstance(requestId: String?) = MatchmakingMyRequestsFragment().apply {
            arguments = Bundle().apply { putString(ARG_REQUEST_ID, requestId) }
        }
    }
}
