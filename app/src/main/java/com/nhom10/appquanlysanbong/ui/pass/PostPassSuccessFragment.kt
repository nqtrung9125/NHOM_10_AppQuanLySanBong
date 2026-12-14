package com.nhom10.appquanlysanbong.ui.pass

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.databinding.FragmentPostPassSuccessBinding
import com.nhom10.appquanlysanbong.ui.booking.BookingDetailFragment
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.history.BookingHistoryFragment

/** KH-31 Đã đăng pass sân thành công (đang chờ người nhận). */
class PostPassSuccessFragment : Fragment(R.layout.fragment_post_pass_success) {

    private var _binding: FragmentPostPassSuccessBinding? = null
    private val binding get() = _binding!!

    private var court: String = ""
    private var date: String = ""
    private var time: String = ""
    private var bookingCode: String = ""
    private var passCode: String = ""
    private var deposit: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            court = it.getString(ARG_COURT, "")
            date = it.getString(ARG_DATE, "")
            time = it.getString(ARG_TIME, "")
            bookingCode = it.getString(ARG_CODE, "")
            passCode = it.getString(ARG_PASS_CODE, bookingCode)
            deposit = it.getInt(ARG_DEPOSIT, 0)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPostPassSuccessBinding.bind(view)

        val navigator = requireActivity() as Navigator

        binding.appbar.tvAppbarTitle.text = "Đã đăng pass sân"
        binding.appbar.btnBack.setOnClickListener {
            navigator.navigateAsRoot(BookingHistoryFragment())
        }

        binding.tvCourt.text = court
        binding.tvDatetime.text = "$date · $time"
        binding.tvPassCode.text = passCode.ifBlank { bookingCode }
        if (deposit > 0) {
            binding.tvBannerInfo.text =
                "Giá pass ${deposit.vnd()}. Phiếu vẫn thuộc bạn đến khi người nhận xác nhận chuyển nhượng."
        }

        binding.btnViewBooking.setOnClickListener {
            navigator.navigateTo(BookingDetailFragment.forBooking(bookingCode))
        }

        binding.btnViewPasses.setOnClickListener {
            navigator.navigateAsRoot(PassMarketFragment())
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
        private const val ARG_CODE = "code"
        private const val ARG_PASS_CODE = "pass_code"
        private const val ARG_DEPOSIT = "deposit"

        fun newInstance(
            court: String,
            date: String,
            time: String,
            bookingCode: String,
            passCode: String = bookingCode,
            deposit: Int = 0
        ) = PostPassSuccessFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_COURT, court)
                putString(ARG_DATE, date)
                putString(ARG_TIME, time)
                putString(ARG_CODE, bookingCode)
                putString(ARG_PASS_CODE, passCode)
                putInt(ARG_DEPOSIT, deposit)
            }
        }
    }
}
