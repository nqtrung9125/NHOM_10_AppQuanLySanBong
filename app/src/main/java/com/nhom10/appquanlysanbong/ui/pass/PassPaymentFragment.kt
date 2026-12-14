package com.nhom10.appquanlysanbong.ui.pass

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.PassItem
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerBookingRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentPassPaymentBinding
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.launch

/** KH-24 Xác nhận nhận sân chuyển nhượng. */
class PassPaymentFragment : Fragment(R.layout.fragment_pass_payment) {

    private var _binding: FragmentPassPaymentBinding? = null
    private val binding get() = _binding!!

    private lateinit var passItem: PassItem

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        passItem = requireArguments().getSerializable(ARG_ITEM) as PassItem
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPassPaymentBinding.bind(view)


        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Xác nhận nhận sân"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.tvPassCode.text = passItem.passCode
        binding.tvCourt.text = passItem.courtName
        binding.tvDate.text = passItem.date
        binding.tvTime.text = passItem.time
        binding.tvTotal.text = passItem.totalVnd.vnd()
        binding.tvDeposit.text = passItem.depositVnd.vnd()
        binding.tvRemain.text = passItem.remainVnd.vnd()
        binding.btnPayNow.text = "Xác nhận chuyển nhượng"


        binding.btnPayNow.isEnabled = passItem.passCode.isNotBlank()
        binding.btnPayNow.setOnClickListener {
            if (SessionStore.current.role != Role.CUSTOMER) {
                Toast.makeText(requireContext(), "Vui lòng đăng nhập tài khoản khách hàng.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            binding.btnPayNow.isEnabled = false
            binding.btnPayNow.text = "Đang xử lý..."
            viewLifecycleOwner.lifecycleScope.launch {
                val res = CustomerBookingRepository.acceptPass(passItem.passCode)
                if (_binding == null || !isAdded) return@launch
                binding.btnPayNow.isEnabled = true
                binding.btnPayNow.text = "Xác nhận chuyển nhượng"
                when (res) {
                    is AuthResult.Success -> {
                        val dto = res.data
                        if (dto != null) {
                            navigator.navigateTo(ReceiveSuccessFragment.newInstance(passItem, dto.maDatSan))
                        } else {
                            Toast.makeText(requireContext(), "Không nhận được phiếu chuyển nhượng.", Toast.LENGTH_LONG).show()
                        }
                    }
                    is AuthResult.Failure -> {
                        Toast.makeText(requireContext(), res.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_ITEM = "pass_item"
        fun newInstance(item: PassItem) = PassPaymentFragment().apply {
            arguments = Bundle().apply { putSerializable(ARG_ITEM, item) }
        }
    }
}
