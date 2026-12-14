package com.nhom10.appquanlysanbong.ui.pass

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.PassItem
import com.nhom10.appquanlysanbong.databinding.FragmentReceiveCourtConfirmBinding
import com.nhom10.appquanlysanbong.ui.common.vnd

/** KH-23 Xác nhận nhận sân chuyển nhượng. */
class ReceiveCourtConfirmFragment : Fragment(R.layout.fragment_receive_court_confirm) {

    private var _binding: FragmentReceiveCourtConfirmBinding? = null
    private val binding get() = _binding!!

    private lateinit var passItem: PassItem

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        passItem = requireArguments().getSerializable(ARG_ITEM) as PassItem
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentReceiveCourtConfirmBinding.bind(view)


        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Xác nhận nhận sân"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.tvCourt.text = passItem.courtName
        binding.tvDate.text = passItem.date
        binding.tvTime.text = passItem.time
        binding.tvTotal.text = passItem.totalVnd.vnd()
        binding.tvDeposit.text = passItem.depositVnd.vnd()
        binding.tvRemain.text = passItem.remainVnd.vnd()
        binding.btnConfirmPay.text = "Tiếp tục"

        binding.tvBannerMsg.text = "Giá pass là ${passItem.depositVnd.vnd()}. Khi xác nhận, quyền sử dụng sân và khoản cọc đã ghi trên phiếu sẽ chuyển sang bạn."

        binding.btnConfirmPay.isEnabled = passItem.passCode.isNotBlank()
        binding.btnConfirmPay.setOnClickListener {
            navigator.navigateTo(PassPaymentFragment.newInstance(passItem))
        }
        binding.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_ITEM = "pass_item"
        fun newInstance(item: PassItem) = ReceiveCourtConfirmFragment().apply {
            arguments = Bundle().apply { putSerializable(ARG_ITEM, item) }
        }
    }
}
