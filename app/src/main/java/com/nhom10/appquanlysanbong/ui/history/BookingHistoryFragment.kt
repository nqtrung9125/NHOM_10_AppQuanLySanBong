package com.nhom10.appquanlysanbong.ui.history

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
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
import com.nhom10.appquanlysanbong.databinding.FragmentBookingHistoryBinding
import com.nhom10.appquanlysanbong.databinding.ItemBookingBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.setChipSelected
import com.nhom10.appquanlysanbong.ui.common.statusBadge
import com.nhom10.appquanlysanbong.ui.common.statusTone
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.booking.BookingDetailFragment
import com.nhom10.appquanlysanbong.ui.invoices.IssuedInvoicesFragment
import com.nhom10.appquanlysanbong.ui.pass.PostPassFragment
import kotlinx.coroutines.launch

/** KH-08 Lịch sử đặt sân: lọc theo trạng thái, hiển thị chuẩn trạng thái pass sân. */
class BookingHistoryFragment : Fragment(R.layout.fragment_booking_history) {

    private var _binding: FragmentBookingHistoryBinding? = null
    private val binding get() = _binding!!

    private var filter = 0
    private var chips = emptyList<TextView>()

    // Thứ tự khớp với chips: Tất cả, Chờ cọc, Đã cọc / Đang pass, Đã hủy / Pass hết hạn
    private val filters = listOf<(ReservationState) -> Boolean>(
        { true },
        { it == ReservationState.HELD },
        { it in setOf(ReservationState.PAID, ReservationState.CHECKED_IN, ReservationState.COMPLETED, ReservationState.PASSING, ReservationState.TRANSFERRED) },
        { it in setOf(ReservationState.CANCELLED, ReservationState.REFUND_REQUESTED, ReservationState.REFUNDED, ReservationState.EXPIRED) }
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentBookingHistoryBinding.bind(view)

        binding.appbar.tvAppbarTitle.setText(R.string.history_title)
        binding.appbar.btnBack.visibility = View.GONE
        binding.btnIssuedInvoices.setOnClickListener {
            (requireActivity() as Navigator).navigateTo(IssuedInvoicesFragment.forList(customer = true))
        }

        chips = listOf(
            binding.chipHAll, binding.chipHPending, binding.chipHPaid, binding.chipHCancelled
        )
        chips.forEachIndexed { i, chip ->
            chip.setOnClickListener {
                filter = i
                render()
            }
        }

        BottomNav.setup(binding.bottomNav, NavTab.HISTORY, requireActivity() as Navigator)
        render()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            render()
        }
    }

    private fun render() {
        chips.forEachIndexed { i, chip -> chip.setChipSelected(i == filter) }

        fun displayList(items: List<Reservation>) {
            val filtered = items.filter { filters[filter](it.state) }
            binding.llBookings.removeAllViews()
            filtered.forEach { binding.llBookings.addView(createCard(it)) }
            binding.tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        }

        binding.llBookings.removeAllViews()
        binding.tvEmpty.visibility = View.VISIBLE
        binding.tvEmpty.text = "Đang tải lịch đặt sân…"

        if (SessionStore.current.role == Role.CUSTOMER) {
            viewLifecycleOwner.lifecycleScope.launch {
                val result = CustomerBookingRepository.myBookings()
                if (_binding == null || !isAdded) return@launch
                if (result is AuthResult.Success) {
                    val apiItems = result.data.orEmpty().map { it.toReservation() }
                    binding.tvEmpty.text = "Không có phiếu đặt sân phù hợp."
                    displayList(apiItems)
                } else if (result is AuthResult.Failure) {
                    binding.tvEmpty.text = result.message
                }
            }
        }
    }

    private fun createCard(b: Reservation): View {
        val ctx = requireContext()
        val card = ItemBookingBinding.inflate(layoutInflater, binding.llBookings, false)

        val isExpiredHoldOrPass = (b.state == ReservationState.HELD || b.state == ReservationState.PASSING) &&
            b.expiresAt > 0 && b.expiresAt < System.currentTimeMillis()

        val displayLabel = when {
            b.refundLabel != null -> b.refundLabel.orEmpty()
            b.awaitingSettlement -> "Chờ tất toán"
            isExpiredHoldOrPass -> "Hết hạn giữ sân"
            b.state == ReservationState.PASSING -> "Đang pass sân"
            b.state == ReservationState.TRANSFERRED -> "Đã pass sân"
            b.state == ReservationState.PAID -> if (b.paidDeposit > 0) "Đã thanh toán cọc" else "Đã xác nhận"
            b.state == ReservationState.HELD -> "Chờ thanh toán cọc"
            else -> b.state.label
        }

        val displayTone = when {
            b.refundLabel != null -> b.statusTone()
            b.awaitingSettlement -> Tone.WARNING
            isExpiredHoldOrPass -> Tone.DANGER
            else -> b.statusTone()
        }

        card.tvBookingCourt.text = b.courtName
        card.tvBookingDate.text = b.dateLabel
        card.tvBookingTime.text = b.timeLabel
        card.tvBookingTotal.text = b.total.vnd()
        card.tvBookingStatus.text = displayLabel
        card.tvBookingStatus.statusBadge(displayTone)

        card.tvBookingNote.text = when {
            isExpiredHoldOrPass -> "Đã quá hạn giữ sân"
            b.state == ReservationState.PASSING -> "Tin pass đang mở · Mã: ${b.contactName.ifBlank { b.id }}"
            b.state == ReservationState.TRANSFERRED -> "Đã chuyển quyền sử dụng sân"
            b.state == ReservationState.HELD -> "Giữ đến ${ScheduleDays.deadline(b.expiresAt)}"
            else -> b.id
        }

        val openDetail = View.OnClickListener {
            (requireActivity() as Navigator).navigateTo(BookingDetailFragment.forBooking(b.id))
        }

        if (b.state == ReservationState.HELD && !isExpiredHoldOrPass) {
            card.btnPay.visibility = View.VISIBLE
            card.btnPay.text = getString(R.string.pay_deposit, b.deposit.vnd())
            card.btnPay.setOnClickListener(openDetail)
        }

        if (b.state == ReservationState.PAID && ScheduleDays.startMillis(b.day, b.start, b.startTime.takeLast(2).toInt()) > System.currentTimeMillis()) {
            card.btnPass.visibility = View.VISIBLE
            card.btnPass.text = "Đăng pass sân"
            card.btnPass.setOnClickListener {
                (requireActivity() as Navigator).navigateTo(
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

        if (b.state == ReservationState.PASSING && !isExpiredHoldOrPass) {
            card.btnPass.visibility = View.VISIBLE
            card.btnPass.text = "Gỡ tin pass"
            card.btnPass.setOnClickListener {
                if (SessionStore.current.role == Role.CUSTOMER) {
                    viewLifecycleOwner.lifecycleScope.launch {
                        val passId = b.passId ?: return@launch
                        card.btnPass.isEnabled = false
                        val res = CustomerBookingRepository.withdrawPass(passId)
                        if (_binding == null) return@launch
                        card.btnPass.isEnabled = true
                        if (res is AuthResult.Success && res.data == true) {
                            Toast.makeText(ctx, "Đã gỡ tin pass sân!", Toast.LENGTH_SHORT).show()
                            render()
                        } else if (res is AuthResult.Failure) {
                            Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }

        card.root.setOnClickListener(openDetail)
        return card.root
    }

    override fun onDestroyView() {
        chips = emptyList()
        _binding = null
        super.onDestroyView()
    }
}
