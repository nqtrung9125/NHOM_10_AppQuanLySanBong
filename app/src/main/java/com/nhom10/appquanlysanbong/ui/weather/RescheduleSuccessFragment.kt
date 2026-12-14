package com.nhom10.appquanlysanbong.ui.weather

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.databinding.FragmentRescheduleSuccessBinding
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.courts.CourtListFragment
import com.nhom10.appquanlysanbong.ui.history.BookingHistoryFragment

/** KH-19 Dời lịch thành công: xác nhận thông tin lịch mới và mã phiếu từ SQL Server. */
class RescheduleSuccessFragment : Fragment(R.layout.fragment_reschedule_success) {

    private var _binding: FragmentRescheduleSuccessBinding? = null
    private val binding get() = _binding!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentRescheduleSuccessBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Dời lịch thành công"
        binding.appbar.btnBack.setOnClickListener {
            navigator.navigateAsRoot(CourtListFragment())
        }

        val args = arguments
        if (args != null) {
            args.getString(ARG_OLD)?.let { binding.tvOldSchedule.text = it }
            val code = args.getString(ARG_CODE).orEmpty()
            if (code.isNotBlank()) binding.tvNewHeader.text = "Lịch mới · $code"
            args.getString(ARG_NEW)?.let { binding.tvNewSchedule.text = it }
            val difference = args.getInt(ARG_PRICE_DIFFERENCE)
            binding.tvRescheduleFee.text = difference.vnd()
            val deposit = args.getInt(ARG_DEPOSIT, 0)
            if (deposit > 0) binding.tvRescheduleDeposit.text = deposit.vnd()
            binding.tvRescheduleWeather.text = "—"
        }

        binding.btnViewBooking.setOnClickListener {
            navigator.navigateAsRoot(BookingHistoryFragment())
        }
        binding.btnHome.setOnClickListener {
            navigator.navigateAsRoot(CourtListFragment())
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_CODE = "code"
        private const val ARG_OLD = "old_schedule"
        private const val ARG_NEW = "new_schedule"
        private const val ARG_PRICE_DIFFERENCE = "price_difference"
        private const val ARG_DEPOSIT = "deposit"

        fun newInstance(
            bookingCode: String,
            oldSchedule: String,
            newSchedule: String,
            priceDifference: Int,
            deposit: Int
        ) = RescheduleSuccessFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_CODE, bookingCode)
                putString(ARG_OLD, oldSchedule)
                putString(ARG_NEW, newSchedule)
                putInt(ARG_PRICE_DIFFERENCE, priceDifference)
                putInt(ARG_DEPOSIT, deposit)
            }
        }
    }
}
