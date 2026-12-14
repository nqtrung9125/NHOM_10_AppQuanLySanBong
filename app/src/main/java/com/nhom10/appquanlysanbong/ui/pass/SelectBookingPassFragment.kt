package com.nhom10.appquanlysanbong.ui.pass

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.booking.Reservation
import com.nhom10.appquanlysanbong.data.booking.ReservationState
import com.nhom10.appquanlysanbong.data.booking.ScheduleDays
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerBookingRepository
import com.nhom10.appquanlysanbong.data.remote.toReservation
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentSelectBookingPassBinding
import com.nhom10.appquanlysanbong.databinding.ItemSelectBookingCardBinding
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.statusBadge
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.launch

/** KH-28 Chọn booking để đăng pass thực tế từ CSDL. */
class SelectBookingPassFragment : Fragment(R.layout.fragment_select_booking_pass) {

    private var _binding: FragmentSelectBookingPassBinding? = null
    private val binding get() = _binding!!

    private var selectedIndex = -1
    private val bookingsList = mutableListOf<Reservation>()
    private val cardBindings = mutableListOf<ItemSelectBookingCardBinding>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentSelectBookingPassBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Chọn booking để pass"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.btnContinue.isEnabled = false

        if (SessionStore.current.role == Role.CUSTOMER) {
            viewLifecycleOwner.lifecycleScope.launch {
                val res = CustomerBookingRepository.myBookings()
                if (_binding == null || !isAdded) return@launch
                when (res) {
                    is AuthResult.Success -> renderBookings(res.data.orEmpty().map { it.toReservation() })
                    is AuthResult.Failure -> binding.appbar.tvAppbarTitle.text = res.message
                }
            }
        }

        binding.btnContinue.setOnClickListener {
            if (selectedIndex < 0 || selectedIndex >= bookingsList.size) {
                Toast.makeText(requireContext(), "Vui lòng chọn 1 booking hợp lệ để pass", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val b = bookingsList[selectedIndex]
            navigator.navigateTo(
                PostPassFragment.newInstance(
                    court = b.courtName,
                    date = b.dateLabel,
                    time = b.timeLabel,
                    total = b.total,
                    deposit = b.deposit,
                    bookingCode = b.id,
                    day = b.day,
                    startHour = b.start
                )
            )
        }
    }

    private fun renderBookings(items: List<Reservation>) {
        binding.llBookingList.removeAllViews()
        cardBindings.clear()
        bookingsList.clear()

        val ctx = requireContext()
        val now = System.currentTimeMillis()
        val allMine = items.filter {
            it.state == ReservationState.PAID &&
                ScheduleDays.startMillis(it.day, it.start, it.startTime.takeLast(2).toInt()) > now
        }

        if (allMine.isEmpty()) {
            binding.llBookingList.addView(android.widget.TextView(ctx).apply {
                text = "Bạn chưa có booking nào đủ điều kiện pass sân."
                textSize = 14f
                gravity = android.view.Gravity.CENTER
                setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
                setPadding(0, 48, 0, 48)
            })
            return
        }
        bookingsList.addAll(allMine)

        bookingsList.forEachIndexed { index, b ->
            val cardBinding = ItemSelectBookingCardBinding.inflate(layoutInflater, binding.llBookingList, false)
            cardBinding.tvCourtName.text = b.courtName
            cardBinding.tvDate.text = b.dateLabel
            cardBinding.tvTime.text = b.timeLabel
            cardBinding.tvTotal.text = b.total.vnd()
            cardBinding.tvStatusBadge.text = "Đã thanh toán cọc"
            cardBinding.tvStatusBadge.statusBadge(Tone.INFO)
            cardBinding.tvDetailNote.text = "Đã cọc ${b.deposit.vnd()} · Còn lại ${(b.total - b.deposit).vnd()} tại sân"
            cardBinding.cardRoot.setOnClickListener {
                selectedIndex = index
                renderSelection()
            }

            cardBindings.add(cardBinding)
            binding.llBookingList.addView(cardBinding.root)
        }

        selectedIndex = 0
        binding.btnContinue.isEnabled = true
        renderSelection()
    }

    private fun renderSelection() {
        cardBindings.forEachIndexed { i, cb ->
            val selected = i == selectedIndex
            cb.cardRoot.isSelected = selected
            cb.radioSelect.isChecked = selected
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
