package com.nhom10.appquanlysanbong.ui.pass

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerBookingRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentConfirmPostPassBinding
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.launch

/** KH-30 Xác nhận đăng pass sân. */
class ConfirmPostPassFragment : Fragment(R.layout.fragment_confirm_post_pass) {

    private var _binding: FragmentConfirmPostPassBinding? = null
    private val binding get() = _binding!!

    private var court: String = "Chưa có thông tin sân"
    private var date: String = ""
    private var time: String = ""
    private var total: Int = 0
    private var bookingCode: String = ""
    private var passPrice: Int = 0
    private var deadline: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            court = it.getString(ARG_COURT, court)
            date = it.getString(ARG_DATE, date)
            time = it.getString(ARG_TIME, time)
            total = it.getInt(ARG_TOTAL, total)
            bookingCode = it.getString(ARG_CODE, bookingCode)
            passPrice = it.getInt(ARG_PRICE, passPrice)
            deadline = it.getString(ARG_DEADLINE, deadline)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentConfirmPostPassBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Xác nhận đăng pass"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.tvCourt.text = court
        binding.tvDate.text = date
        binding.tvTime.text = time
        binding.tvTotal.text = total.vnd()
        binding.tvDeposit.text = passPrice.vnd()
        binding.tvDeadline.text = deadline

        binding.btnConfirmPost.setOnClickListener {

            if (SessionStore.current.role == Role.CUSTOMER && bookingCode.isNotBlank()) {
                binding.btnConfirmPost.isEnabled = false
                viewLifecycleOwner.lifecycleScope.launch {
                    val result = CustomerBookingRepository.postPass(bookingCode, passPrice.toLong())
                    if (_binding == null || !isAdded) return@launch
                    binding.btnConfirmPost.isEnabled = true
                    if (result is AuthResult.Success && result.data != null) {
                        Toast.makeText(requireContext(), "Đã đăng pass sân thành công!", Toast.LENGTH_SHORT).show()
                        navigator.navigateTo(
                            PostPassSuccessFragment.newInstance(
                                court = court,
                                date = date,
                                time = time,
                                bookingCode = bookingCode,
                                passCode = result.data.maTinPass,
                                deposit = result.data.giaPass.toInt()
                            )
                        )
                    } else if (result is AuthResult.Failure) {
                        Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                    }
                }
            } else {
                Toast.makeText(requireContext(), "Cần đăng nhập và chọn phiếu đặt hợp lệ.", Toast.LENGTH_SHORT).show()
            }
        }
        binding.btnEdit.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_COURT = "court"
        private const val ARG_DATE = "date"
        private const val ARG_TIME = "time"
        private const val ARG_TOTAL = "total"
        private const val ARG_CODE = "code"
        private const val ARG_PRICE = "price"
        private const val ARG_DEADLINE = "deadline"

        fun newInstance(
            court: String, date: String, time: String,
            total: Int, bookingCode: String, passPrice: Int,
            deadline: String? = null
        ) = ConfirmPostPassFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_COURT, court)
                putString(ARG_DATE, date)
                putString(ARG_TIME, time)
                putInt(ARG_TOTAL, total)
                putString(ARG_CODE, bookingCode)
                putInt(ARG_PRICE, passPrice)
                if (deadline != null) putString(ARG_DEADLINE, deadline)
            }
        }
    }
}
