package com.nhom10.appquanlysanbong.ui.booking

import android.os.Bundle
import com.nhom10.appquanlysanbong.data.booking.ScheduleDays
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerBookingRepository
import com.nhom10.appquanlysanbong.data.remote.toReservation
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentCancelBookingBinding
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.history.BookingHistoryFragment
import kotlinx.coroutines.launch

class CancelBookingFragment : Fragment(R.layout.fragment_cancel_booking) {

    private var _binding: FragmentCancelBookingBinding? = null
    private val binding get() = _binding!!
    private var bookingId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bookingId = arguments?.getString(ARG_BOOKING_ID) ?: ""
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentCancelBookingBinding.bind(view)

        binding.appbar.tvAppbarTitle.text = "Hủy booking & hoàn cọc"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        loadBooking()
        setupEvents()
    }

    private fun loadBooking() {
        binding.btnConfirmCancel.isEnabled = false
        fun bindReservation(b: com.nhom10.appquanlysanbong.data.booking.Reservation) {
            binding.tvCancelCourt.text = b.courtName
            binding.tvCancelDateTime.text = "${b.dateLabel} · ${b.timeLabel}"
            binding.tvCancelCode.text = b.id
            val startsAt = ScheduleDays.startMillis(b.day, b.start, b.startTime.takeLast(2).toInt())
            val eligible = startsAt - System.currentTimeMillis() >= 12 * 3_600_000L
            binding.tvRefundAmount.text = if (eligible) b.paidDeposit.vnd() else 0.vnd()
            val needsBankDetails = eligible && b.paidDeposit > 0
            listOf(binding.edtRefundBank, binding.edtRefundAccount, binding.edtRefundHolder)
                .forEach { it.isEnabled = needsBankDetails }
        }


        if (SessionStore.current.role == Role.CUSTOMER && bookingId.isNotBlank()) {
            viewLifecycleOwner.lifecycleScope.launch {
                val res = CustomerBookingRepository.detail(bookingId)
                if (_binding != null && isAdded && res is AuthResult.Success && res.data != null) {
                    val reservation = res.data.toReservation()
                    bindReservation(reservation)
                    binding.btnConfirmCancel.isEnabled = res.data.canCancel
                } else if (_binding != null && res is AuthResult.Failure) {
                    binding.appbar.tvAppbarTitle.text = res.message
                }
            }
        }
    }

    private fun setupEvents() {
        binding.btnConfirmCancel.setOnClickListener {
            showConfirmDialog()
        }
    }

    private fun showConfirmDialog() {
        val reason = binding.edtCancelReason.text.toString().ifBlank { "Khách hủy lịch cá nhân" }
        val bank = binding.edtRefundBank.text.toString()
        val account = binding.edtRefundAccount.text.toString()
        val holder = binding.edtRefundHolder.text.toString()
        AlertDialog.Builder(requireContext())
            .setTitle("Xác nhận hủy booking?")
            .setMessage("Bạn có chắc muốn gửi yêu cầu hủy booking $bookingId?")
            .setNegativeButton("Quay lại", null)
            .setPositiveButton("Xác nhận") { _, _ ->
                if (SessionStore.current.role == Role.CUSTOMER) {
                    binding.btnConfirmCancel.isEnabled = false
                    viewLifecycleOwner.lifecycleScope.launch {
                        val res = CustomerBookingRepository.cancelBooking(bookingId, reason, bank, account, holder)
                        if (_binding != null && isAdded) {
                            binding.btnConfirmCancel.isEnabled = true
                            if (res is AuthResult.Success && res.data != null) {
                                Toast.makeText(requireContext(), "Đã hủy phiếu đặt.", Toast.LENGTH_LONG).show()
                                (requireActivity() as Navigator).navigateAsRoot(BookingHistoryFragment())
                            } else if (res is AuthResult.Failure) {
                                Toast.makeText(requireContext(), res.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                } else {
                    Toast.makeText(requireContext(), "Hãy đăng nhập để hủy phiếu đặt.", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_BOOKING_ID = "booking_id"

        fun newInstance(bookingId: String) = CancelBookingFragment().apply {
            arguments = Bundle().apply { putString(ARG_BOOKING_ID, bookingId) }
        }
    }
}
