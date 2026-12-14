package com.nhom10.appquanlysanbong.ui.weather

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.data.booking.Reservation
import com.nhom10.appquanlysanbong.data.booking.ReservationState
import com.nhom10.appquanlysanbong.data.booking.ScheduleDays
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerBookingRepository
import com.nhom10.appquanlysanbong.data.remote.toReservation
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentRescheduleBinding
import com.nhom10.appquanlysanbong.ui.booking.CancelBookingFragment
import kotlinx.coroutines.launch
import java.util.Calendar

/** KH-18 Đề xuất dời lịch: nạp động lịch booking & gợi ý khung giờ thay thế thực tế từ SQL Server. */
class RescheduleFragment : Fragment(R.layout.fragment_reschedule) {

    private var _binding: FragmentRescheduleBinding? = null
    private val binding get() = _binding!!

    private var bookingId: String = ""
    private var currentBooking: Reservation? = null

    private data class Slot(val day: String, val start: String, val end: String)
    private var slots = emptyList<Slot>()
    private val pricedSlots = mutableSetOf<Int>()
    private var selection = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bookingId = arguments?.getString("booking_id") ?: ""
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentRescheduleBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Đề xuất dời lịch"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.btnConfirmReschedule.isEnabled = false
        binding.btnCancelBooking.isEnabled = false
        listOf(binding.cardOption1, binding.cardOption2, binding.cardOption3)
            .forEachIndexed { index, card ->
                card.setOnClickListener { selectSlot(index) }
            }
        loadCurrentBooking()

        binding.btnConfirmReschedule.setOnClickListener {
            val booking = currentBooking ?: return@setOnClickListener
            val slot = slots.getOrNull(selection) ?: return@setOnClickListener
            if (selection !in pricedSlots) return@setOnClickListener
            binding.btnConfirmReschedule.isEnabled = false
            listOf(binding.cardOption1, binding.cardOption2, binding.cardOption3).forEach { it.isEnabled = false }
            viewLifecycleOwner.lifecycleScope.launch {
                val result = CustomerBookingRepository.rescheduleBooking(booking.id, slot.day, slot.start, slot.end)
                if (_binding == null) return@launch
                listOf(binding.cardOption1, binding.cardOption2, binding.cardOption3).forEach { it.isEnabled = true }
                selectSlot(selection)
                when (result) {
                    is AuthResult.Success -> {
                        val updated = result.data?.toReservation()
                        if (updated == null) {
                            Toast.makeText(requireContext(), "Không nhận được lịch mới.", Toast.LENGTH_LONG).show()
                            return@launch
                        }
                        navigator.navigateTo(
                            RescheduleSuccessFragment.newInstance(
                                bookingCode = updated.id,
                                oldSchedule = "${booking.courtName} · ${booking.dateLabel} · ${booking.timeLabel}",
                                newSchedule = "${updated.courtName} · ${updated.dateLabel} · ${updated.timeLabel}",
                                priceDifference = updated.total - booking.total,
                                deposit = updated.deposit
                            )
                        )
                    }
                    is AuthResult.Failure -> {
                        Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                        loadCurrentBooking()
                    }
                }
            }
        }

        binding.btnKeepBooking.setOnClickListener {
            Toast.makeText(requireContext(), "Đã giữ nguyên lịch đặt", Toast.LENGTH_SHORT).show()
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.btnCancelBooking.setOnClickListener {
            val b = currentBooking
            navigator.navigateTo(CancelBookingFragment.newInstance(b?.id ?: bookingId))
        }
    }

    private fun selectSlot(index: Int) {
        selection = index
        listOf(binding.radio1, binding.radio2, binding.radio3).forEachIndexed { i, radio ->
            radio.isChecked = i == index
        }
        binding.btnConfirmReschedule.isEnabled = index in pricedSlots
    }

    private fun loadCurrentBooking() {
        pricedSlots.clear()
        selectSlot(0)
        binding.btnCancelBooking.isEnabled = false
        binding.tvRainAlertTitle.text = "Đổi lịch đặt sân"
        binding.tvRainAlertSub.text = "Đang tải lịch đặt…"
        binding.tvCurrentBookingRainBadge.visibility = View.GONE
        val titles = listOf(binding.tvOpt1Title, binding.tvOpt2Title, binding.tvOpt3Title)
        val descriptions = listOf(binding.tvOpt1Desc, binding.tvOpt2Desc, binding.tvOpt3Desc)
        titles.forEach { it.text = "—" }
        descriptions.forEach { it.text = "—" }
        binding.tvCurrentBookingInfo.text = "—"
        binding.tvCurrentBookingHeader.text = "Lịch hiện tại"
        if (bookingId.isBlank() || SessionStore.current.role != Role.CUSTOMER) {
            binding.tvRainAlertSub.text = "Cần đăng nhập và chọn phiếu đặt."
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val result = CustomerBookingRepository.detail(bookingId)
            if (_binding == null) return@launch
            if (result is AuthResult.Failure) {
                binding.tvRainAlertSub.text = result.message
                return@launch
            }
            val dto = (result as? AuthResult.Success)?.data
            val booking = dto?.toReservation()
            if (booking == null || booking.state !in setOf(ReservationState.PAID, ReservationState.HELD)) {
                binding.tvRainAlertSub.text = "Phiếu hiện tại không đủ điều kiện đổi lịch."
                return@launch
            }
            currentBooking = booking
            binding.btnCancelBooking.isEnabled = dto?.canCancel == true
            binding.tvRainAlertSub.text = "Chọn khung giờ đã được báo giá."
            binding.tvCurrentBookingHeader.text = "Lịch hiện tại · ${booking.id}"
            binding.tvCurrentBookingInfo.text = "${booking.courtName} · ${booking.dateLabel} · ${booking.timeLabel}"
            val day = ScheduleDays.calendar(booking.day)
            slots = (1..3).map { offset ->
                val nextDay = (day.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
                Slot(ScheduleDays.date(now = nextDay.timeInMillis), "${booking.startTime}:00", "${booking.endTime}:00")
            }
            for ((index, slot) in slots.withIndex()) {
                titles[index].text = "${slot.day.split('-').asReversed().joinToString("/")} · ${booking.timeLabel}"
                descriptions[index].text = "Đang kiểm tra giá và lịch trống…"
                val quote = CustomerBookingRepository.quote(booking.courtId, slot.day, slot.start, slot.end)
                if (_binding == null) return@launch
                descriptions[index].text = when (quote) {
                    is AuthResult.Failure -> quote.message
                    is AuthResult.Success -> {
                        val price = quote.data?.tienSanDaChot
                        when {
                            price == null -> "Chưa nhận được báo giá."
                            price < booking.paidDeposit -> "Giá thấp hơn tiền cọc đã thu."
                            else -> {
                                pricedSlots.add(index)
                                selectSlot(selection)
                                "Tiền sân ${price.toInt().vnd()} · Chênh lệch ${(price.toInt() - booking.total).vnd()}"
                            }
                        }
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
        fun newInstance(bookingId: String) = RescheduleFragment().apply {
            arguments = Bundle().apply { putString("booking_id", bookingId) }
        }
    }
}
