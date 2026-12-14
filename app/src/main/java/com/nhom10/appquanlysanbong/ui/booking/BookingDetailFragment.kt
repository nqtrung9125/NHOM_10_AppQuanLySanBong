package com.nhom10.appquanlysanbong.ui.booking

import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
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
import com.nhom10.appquanlysanbong.databinding.FragmentBookingDetailBinding
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.statusBadge
import com.nhom10.appquanlysanbong.ui.common.statusTone
import com.nhom10.appquanlysanbong.ui.common.tintBackground
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.history.BookingHistoryFragment
import kotlinx.coroutines.launch

/** KH-20 Chi tiết booking: hiển thị thông tin chi tiết ứng với từng trạng thái đơn đặt sân chuẩn Figma. */
class BookingDetailFragment : Fragment(R.layout.fragment_booking_detail) {

    private var _binding: FragmentBookingDetailBinding? = null
    private val binding get() = _binding!!

    private var bookingId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bookingId = arguments?.getString(ARG_CODE)
            ?: arguments?.getString("booking_id")
            ?: ""
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentBookingDetailBinding.bind(view)

        binding.appbar.tvAppbarTitle.text = "Chi tiết booking"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        loadAndRender()
    }

    private fun loadAndRender() {
        binding.appbar.tvAppbarTitle.text = "Đang tải phiếu đặt…"
        binding.bookingContent.visibility = View.GONE
        if (SessionStore.current.role == Role.CUSTOMER && bookingId.isNotBlank()) {
            viewLifecycleOwner.lifecycleScope.launch {
                val res = CustomerBookingRepository.detail(bookingId)
                if (_binding != null && isAdded && res is AuthResult.Success && res.data != null) {
                    val remoteBooking = res.data.toReservation()
                    binding.appbar.tvAppbarTitle.text = "Chi tiết đặt sân"
                    binding.bookingContent.visibility = View.VISIBLE
                    renderBooking(remoteBooking)
                } else if (_binding != null && res is AuthResult.Failure) {
                    binding.appbar.tvAppbarTitle.text = res.message
                }
            }
        }
    }

    private fun renderBooking(b: Reservation) {
        val ctx = requireContext()
        val navigator = requireActivity() as Navigator

        binding.tvCourtTitle.text = b.courtName
        binding.tvBookingDatetime.text = "${b.dateLabel} · ${b.timeLabel}"
        binding.tvBookingCode.text = b.id
        binding.llPaymentRows.removeAllViews()
        binding.btnPrimaryAction.visibility = View.VISIBLE
        binding.btnPrimaryAction.isEnabled = true
        binding.btnPrimaryAction.setBackgroundResource(R.drawable.bg_button_primary)
        binding.btnPrimaryAction.tintBackground(null)
        binding.btnPrimaryAction.setTextColor(ContextCompat.getColor(ctx, R.color.surface))
        binding.tvFooterNote.visibility = View.GONE

        val beginsAt = ScheduleDays.startMillis(b.day, b.start, b.startTime.takeLast(2).toInt())
        val isExpiredHold = b.state == ReservationState.HELD && b.expiresAt > 0 && b.expiresAt < System.currentTimeMillis()
        val effectiveState = if (isExpiredHold) ReservationState.EXPIRED else b.state
        val statusTone = b.statusTone(effectiveState)
        binding.tvStatusBadge.statusBadge(statusTone)

        when (effectiveState) {
            ReservationState.HELD -> {
                binding.tvStatusBadge.text = "Chờ thanh toán cọc"
                showBanner(
                    "Vui lòng thanh toán cọc 30% trước ${ScheduleDays.deadline(b.expiresAt)}. Quá hạn, booking sẽ tự động hủy.",
                    statusTone
                )

                addPaymentRow("Tổng tiền sân", b.total.vnd())
                addPaymentRow("Cọc cần thanh toán (30%)", b.deposit.vnd(), isBrand = true)
                addPaymentRow("Hạn thanh toán", ScheduleDays.deadline(b.expiresAt), isWarning = true)
                addPaymentRow("Còn lại thanh toán tại sân", (b.total - b.deposit).vnd())

                binding.btnPrimaryAction.text = "Thanh toán cọc ${b.deposit.vnd()}"
                binding.btnPrimaryAction.setOnClickListener {
                    if (SessionStore.current.role == Role.CUSTOMER) {
                        val methods = arrayOf("Ví điện tử", "Chuyển khoản ngân hàng")
                        val methodCodes = arrayOf("VI_DIEN_TU", "NGAN_HANG")
                        var chosen = 0
                        androidx.appcompat.app.AlertDialog.Builder(ctx)
                            .setTitle("Chọn phương thức thanh toán")
                            .setSingleChoiceItems(methods, 0) { _, which -> chosen = which }
                            .setNegativeButton("Hủy", null)
                            .setPositiveButton("Thanh toán ${b.deposit.vnd()}") { _, _ ->
                                if (!binding.btnPrimaryAction.isEnabled) return@setPositiveButton
                                binding.btnPrimaryAction.isEnabled = false
                                viewLifecycleOwner.lifecycleScope.launch {
                                    val res = CustomerBookingRepository.payDeposit(
                                        b.id, b.deposit.toLong(), methodCodes[chosen]
                                    )
                                    if (_binding == null || !isAdded) return@launch
                                    binding.btnPrimaryAction.isEnabled = true
                                    if (res is AuthResult.Success && res.data != null) {
                                        val updated = res.data.toReservation()
                                        Toast.makeText(ctx, "Đã thanh toán cọc thành công!", Toast.LENGTH_SHORT).show()
                                        navigator.navigateTo(
                                            BookingSuccessFragment.newInstance(
                                                court = updated.courtName,
                                                date = updated.dateLabel,
                                                time = updated.timeLabel,
                                                total = updated.total,
                                                deposit = updated.deposit,
                                                code = updated.id
                                            )
                                        )
                                    } else if (res is AuthResult.Failure) {
                                        Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                            .show()
                    }
                }

                binding.btnSecondaryAction.visibility = View.VISIBLE
                binding.btnSecondaryAction.text = "Hủy booking"
                binding.btnSecondaryAction.tintBackground(Tone.DANGER.surfaceColor)
                binding.btnSecondaryAction.setTextColor(ContextCompat.getColor(ctx, Tone.DANGER.textColor))
                binding.btnSecondaryAction.setOnClickListener {
                    navigator.navigateTo(CancelBookingFragment.newInstance(b.id))
                }
            }

            ReservationState.PAID -> {
                val isReceivedPass = b.passPrice == -1
                val isExpiredPass = b.passPrice == -2
                binding.tvStatusBadge.text = if (isReceivedPass) "Nhận chuyển nhượng" else "Đã thanh toán cọc"
                val message = when {
                    isExpiredPass -> "Tin pass đã hết hạn mà chưa có người nhận. Booking vẫn thuộc về bạn, vui lòng đến sân đúng giờ."
                    isReceivedPass -> {
                        val sender = b.contactName.ifBlank { "người đăng" }
                        "Bạn đã nhận booking từ $sender. Tiền cọc ${b.deposit.vnd()} đã chuyển sang booking của bạn."
                    }
                    else -> "Bạn đã thanh toán cọc. Khi đến sân, ${b.deposit.vnd()} tiền cọc được khấu trừ vào tổng tiền sân."
                }
                showBanner(message, if (isExpiredPass) Tone.NEUTRAL else statusTone)

                addPaymentRow("Tổng tiền sân", b.total.vnd())
                addPaymentRow(
                    if (isReceivedPass) "Tiền cọc đã chuyển (30%)" else "Đã thanh toán cọc (30%)",
                    b.deposit.vnd(),
                    isBrand = true
                )
                if (isExpiredPass) {
                    addPaymentRow("Tin pass", "Hết hạn", isBold = true)
                }
                addPaymentRow("Còn lại thanh toán tại sân", (b.total - b.deposit).vnd(), isBold = true)
                if (isReceivedPass) {
                    val sender = b.contactName.ifBlank { "người đăng" }
                    addPaymentRow("Nguồn", "Nhận từ $sender (pass sân)")
                }

                binding.tvFooterNote.visibility = View.VISIBLE
                binding.tvFooterNote.text = when {
                    isExpiredPass -> "Nếu không đến sau 15 phút, booking bị hủy và bạn mất cọc."
                    isReceivedPass -> "Đến trong vòng 15 phút sau giờ bắt đầu. Quá giờ, booking bị hủy và không hoàn cọc."
                    else -> "Hủy trước giờ chơi ít nhất 12 giờ để đủ điều kiện gửi yêu cầu hoàn cọc."
                }

                binding.btnPrimaryAction.text = "Xem mã đặt sân"
                binding.btnPrimaryAction.setOnClickListener {
                    navigator.navigateTo(
                        BookingSuccessFragment.newInstance(
                            court = b.courtName,
                            date = b.dateLabel,
                            time = b.timeLabel,
                            total = b.total,
                            deposit = b.deposit,
                            code = b.id
                        )
                    )
                }

                if (beginsAt <= System.currentTimeMillis()) {
                    binding.btnSecondaryAction.visibility = View.GONE
                } else {
                    binding.btnSecondaryAction.visibility = View.VISIBLE
                    binding.btnSecondaryAction.text = "Hủy phiếu đặt"
                    binding.btnSecondaryAction.tintBackground(Tone.DANGER.surfaceColor)
                    binding.btnSecondaryAction.setTextColor(ContextCompat.getColor(ctx, Tone.DANGER.textColor))
                    binding.btnSecondaryAction.setOnClickListener {
                        navigator.navigateTo(CancelBookingFragment.newInstance(b.id))
                    }
                }
            }

            ReservationState.PASSING -> {
                binding.tvStatusBadge.text = "Đang pass"
                showBanner("Tin pass đang hiển thị cho khách hàng khác.", statusTone)
                val deadlineStr = ScheduleDays.deadline(beginsAt)

                addPaymentRow("Tổng tiền sân", b.total.vnd())
                addPaymentRow("Đã thanh toán cọc (30%)", b.deposit.vnd())
                addPaymentRow("Tin pass", "Hết hạn $deadlineStr", isBold = true)
                addPaymentRow("Giá pass", b.passPrice.vnd(), isBrand = true)
                addPaymentRow("Phí pass", "0đ", isSuccess = true)

                binding.btnPrimaryAction.text = "Gỡ tin pass"
                binding.btnPrimaryAction.setBackgroundResource(R.drawable.bg_outline)
                binding.btnPrimaryAction.tintBackground(Tone.DANGER.surfaceColor)
                binding.btnPrimaryAction.setTextColor(ContextCompat.getColor(ctx, Tone.DANGER.textColor))
                binding.btnPrimaryAction.setOnClickListener {
                    val passId = b.passId ?: return@setOnClickListener
                    binding.btnPrimaryAction.isEnabled = false
                    viewLifecycleOwner.lifecycleScope.launch {
                        val result = CustomerBookingRepository.withdrawPass(passId)
                        if (_binding == null) return@launch
                        binding.btnPrimaryAction.isEnabled = true
                        if (result is AuthResult.Success && result.data == true) {
                            Toast.makeText(ctx, "Đã gỡ tin pass sân.", Toast.LENGTH_SHORT).show()
                            loadAndRender()
                        } else if (result is AuthResult.Failure) {
                            Toast.makeText(ctx, result.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
                binding.btnSecondaryAction.visibility = View.GONE
            }

            ReservationState.TRANSFERRED -> {
                binding.tvStatusBadge.text = "Đã chuyển nhượng"
                showBanner("Phiếu đã chuyển cho ${b.contactName.ifBlank { "khách nhận" }}.", statusTone)

                addPaymentRow("Tổng tiền sân", b.total.vnd())
                addPaymentRow("Giá pass đã ghi nhận", b.passPrice.vnd())
                addPaymentRow("Người nhận", b.contactName.ifBlank { "Khách nhận pass" })
                addPaymentRow("Quyền sử dụng sân", "Đã chuyển cho người nhận")

                binding.btnPrimaryAction.text = "Về lịch sử đặt sân"
                binding.btnPrimaryAction.setOnClickListener {
                    navigator.navigateAsRoot(BookingHistoryFragment())
                }
                binding.btnSecondaryAction.visibility = View.GONE
            }

            ReservationState.REFUND_REQUESTED, ReservationState.REFUNDED -> {
                val status = b.refundLabel ?: effectiveState.label
                binding.tvStatusBadge.text = status
                showBanner(status, statusTone)

                addPaymentRow("Tổng tiền sân", b.total.vnd())
                addPaymentRow("Tiền cọc đã thu", b.paidDeposit.vnd())
                b.refundAmount?.let { amount ->
                    val label = when (b.refundStatus) {
                        "THANH_CONG" -> "Số tiền đã hoàn"
                        "DA_DUYET" -> "Số tiền được duyệt"
                        else -> "Số tiền đề nghị"
                    }
                    addPaymentRow(label, amount.vnd(), isSuccess = b.refundStatus == "THANH_CONG")
                }

                binding.btnPrimaryAction.text = "Đặt lại sân này"
                binding.btnPrimaryAction.setOnClickListener {
                    navigator.navigateTo(BookingFragment.newInstance(b.courtId))
                }
                binding.btnSecondaryAction.visibility = View.GONE
            }

            ReservationState.CANCELLED, ReservationState.EXPIRED -> {
                binding.tvStatusBadge.text = if (effectiveState == ReservationState.EXPIRED) "Hết hạn giữ sân" else "Đã hủy"
                val message = if (effectiveState == ReservationState.EXPIRED)
                    "Đã quá thời hạn giữ sân." else "Phiếu đặt đã được hủy."
                showBanner(message, statusTone)

                addPaymentRow("Tổng tiền sân", b.total.vnd())
                addPaymentRow("Cọc cần thanh toán (30%)", b.deposit.vnd())
                addPaymentRow("Trạng thái thanh toán", if (effectiveState == ReservationState.EXPIRED) "Hết hạn giữ sân" else "Đã hủy")

                binding.btnPrimaryAction.text = "Đặt lại sân này"
                binding.btnPrimaryAction.setOnClickListener {
                    navigator.navigateTo(BookingFragment.newInstance(b.courtId))
                }
                binding.btnSecondaryAction.visibility = View.GONE
            }

            ReservationState.CHECKED_IN -> {
                val status = if (b.awaitingSettlement) "Chờ tất toán" else "Đang sử dụng sân"
                binding.tvStatusBadge.text = status
                showBanner(status, statusTone)
                addPaymentRow("Tiền sân đã chốt", b.total.vnd())
                addPaymentRow("Tiền cọc đã thu", b.paidDeposit.vnd())
                binding.btnPrimaryAction.visibility = View.GONE
                binding.btnSecondaryAction.visibility = View.GONE
            }

            ReservationState.COMPLETED -> {
                binding.tvStatusBadge.text = "Hoàn thành"
                showBanner("Cảm ơn bạn đã sử dụng sân. Tiền cọc đã được khấu trừ vào tổng tiền sân.", statusTone)

                addPaymentRow("Tổng tiền sân", b.total.vnd())
                addPaymentRow("Cọc đã khấu trừ (30%)", "-${b.paidDeposit.vnd()}", isBrand = true)
                addPaymentRow("Tất toán", "Xem hóa đơn trong lịch sử đặt sân")

                binding.btnPrimaryAction.text = "Đặt lại sân này"
                binding.btnPrimaryAction.setOnClickListener {
                    navigator.navigateTo(BookingFragment.newInstance(b.courtId))
                }
                binding.btnSecondaryAction.visibility = View.GONE
            }
        }
    }

    private fun showBanner(message: String, tone: Tone) {
        val textColor = ContextCompat.getColor(requireContext(), tone.textColor)
        binding.bannerInfo.tintBackground(tone.surfaceColor)
        binding.tvBannerIcon.tintBackground(R.color.surface)
        binding.tvBannerIcon.setTextColor(textColor)
        binding.tvBannerText.setTextColor(textColor)
        binding.tvBannerText.text = message
    }

    private fun addPaymentRow(
        label: String,
        value: String,
        isBrand: Boolean = false,
        isBold: Boolean = false,
        isSuccess: Boolean = false,
        isDanger: Boolean = false,
        isWarning: Boolean = false
    ) {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (binding.llPaymentRows.childCount > 0) topMargin = dp(8)
            }
        }

        val tvLabel = TextView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = label
            textSize = 13f
            setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
        }

        val tvValue = TextView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            text = value
            textSize = 13f
            setTextColor(
                when {
                    isBrand -> ContextCompat.getColor(ctx, R.color.brand)
                    isSuccess -> ContextCompat.getColor(ctx, Tone.SUCCESS.textColor)
                    isDanger -> ContextCompat.getColor(ctx, Tone.DANGER.textColor)
                    isWarning -> ContextCompat.getColor(ctx, Tone.WARNING.textColor)
                    else -> ContextCompat.getColor(ctx, R.color.text_primary)
                }
            )
            if (isBold || isBrand || isSuccess || isDanger) {
                setTypeface(null, Typeface.BOLD)
            }
        }

        row.addView(tvLabel)
        row.addView(tvValue)
        binding.llPaymentRows.addView(row)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_CODE = "code"

        fun forBooking(code: String) = BookingDetailFragment().apply {
            arguments = Bundle().apply { putString(ARG_CODE, code) }
        }

        fun newInstance(
            status: Any? = null,
            court: String? = null,
            date: String? = null,
            time: String? = null,
            total: Int? = null,
            deposit: Int? = null,
            code: String? = null
        ) = BookingDetailFragment().apply {
            arguments = Bundle().apply {
                if (code != null) putString(ARG_CODE, code)
            }
        }
    }
}
