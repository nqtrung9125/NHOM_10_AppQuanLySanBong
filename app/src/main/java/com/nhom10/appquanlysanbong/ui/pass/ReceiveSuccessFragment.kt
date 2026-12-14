package com.nhom10.appquanlysanbong.ui.pass

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.PassItem
import com.nhom10.appquanlysanbong.databinding.FragmentReceiveSuccessBinding
import com.nhom10.appquanlysanbong.ui.booking.BookingDetailFragment
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.courts.CourtListFragment
import com.nhom10.appquanlysanbong.ui.history.BookingHistoryFragment

/** KH-25 Nhận sân chuyển nhượng thành công. */
class ReceiveSuccessFragment : Fragment(R.layout.fragment_receive_success) {

    private var _binding: FragmentReceiveSuccessBinding? = null
    private val binding get() = _binding!!

    private lateinit var passItem: PassItem

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        passItem = requireArguments().getSerializable(ARG_ITEM) as PassItem
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentReceiveSuccessBinding.bind(view)

        val navigator = requireActivity() as Navigator

        binding.appbar.tvAppbarTitle.text = "Nhận sân thành công"
        binding.appbar.btnBack.setOnClickListener {
            navigator.navigateAsRoot(BookingHistoryFragment())
        }

        val bookingId = requireNotNull(requireArguments().getString("booking_id"))

        binding.tvBookingCode.text = bookingId
        binding.tvCourt.text = passItem.courtName
        binding.tvDate.text = passItem.date
        binding.tvTime.text = passItem.time
        binding.tvTotal.text = passItem.totalVnd.vnd()
        binding.tvDeposit.text = passItem.depositVnd.vnd()
        binding.tvRemain.text = passItem.remainVnd.vnd()

        binding.btnViewBooking.isEnabled = passItem.passCode.isNotBlank()
        binding.btnViewBooking.setOnClickListener {
            navigator.navigateTo(BookingDetailFragment.forBooking(bookingId))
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
        private const val ARG_ITEM = "pass_item"
        fun newInstance(item: PassItem, bookingId: String) = ReceiveSuccessFragment().apply {
            arguments = Bundle().apply {
                putSerializable(ARG_ITEM, item)
                putString("booking_id", bookingId)
            }
        }
    }
}
