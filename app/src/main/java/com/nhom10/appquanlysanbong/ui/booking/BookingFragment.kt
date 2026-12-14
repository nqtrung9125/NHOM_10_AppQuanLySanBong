package com.nhom10.appquanlysanbong.ui.booking

import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.Court
import com.nhom10.appquanlysanbong.data.booking.BookingRules
import com.nhom10.appquanlysanbong.data.booking.ScheduleDays
import com.nhom10.appquanlysanbong.data.remote.ReceptionHoldQuote
import com.nhom10.appquanlysanbong.data.courts.displayName
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerBookingRepository
import com.nhom10.appquanlysanbong.data.remote.CustomerSocialRepository
import com.nhom10.appquanlysanbong.data.remote.toReservation
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.ui.auth.LoginFragment
import com.nhom10.appquanlysanbong.databinding.FragmentBookingBinding
import com.nhom10.appquanlysanbong.databinding.ItemDayBinding
import com.nhom10.appquanlysanbong.databinding.ItemSlotBinding
import com.nhom10.appquanlysanbong.ui.common.setChipSelected
import com.nhom10.appquanlysanbong.ui.common.setSportArtwork
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.Calendar
import java.text.SimpleDateFormat

/** KH-06 Đặt sân: chọn ngày, chọn khung giờ liền nhau, xem tóm tắt tiền và cọc 30%. */
class BookingFragment : Fragment(R.layout.fragment_booking) {

    private var _binding: FragmentBookingBinding? = null
    private val binding get() = _binding!!

    private lateinit var court: Court
    private var dayIndex = 0
    private var quote: ReceptionHoldQuote? = null
    private var quoteRequest: Job? = null
    private var availabilityRequest: Job? = null
    private var submitting = false
    private val days = (0..6).map { ScheduleDays.date(it) }
    private val selected = sortedSetOf<Int>() // giờ bắt đầu của các khung đang chọn
    private val dayViews = mutableListOf<ItemDayBinding>()
    private val slotViews = linkedMapOf<Int, TextView>()
    private val remoteBookedByDay = mutableMapOf<String, Set<Int>>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentBookingBinding.bind(view)
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        binding.btnConfirm.isEnabled = false
        binding.appbar.tvAppbarTitle.text = "Đang tải thông tin sân…"
        val courtId = arguments?.getString(ARG_ID)
        if (courtId == null) {
            binding.appbar.tvAppbarTitle.text = "Không tìm thấy sân."
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = CustomerSocialRepository.getCourt(courtId)) {
                is AuthResult.Success -> {
                    val data = result.data
                    if (data == null) binding.appbar.tvAppbarTitle.text = "Không tìm thấy sân."
                    else showBooking(data)
                }
                is AuthResult.Failure -> binding.appbar.tvAppbarTitle.text = result.message
            }
        }
    }

    private fun showBooking(data: Court) {
        court = data
        binding.ivBookingArt.setSportArtwork(court.maMon)
        binding.ivBookingArt.visibility = View.VISIBLE
        remoteBookedByDay.clear()
        selected.clear()
        quote = null
        submitting = false
        val isGuest = SessionStore.current.role == Role.GUEST
        binding.appbar.tvAppbarTitle.text = if (isGuest) "Lịch trống · ${court.name}"
            else getString(R.string.booking_title, court.name)

        binding.rowCourt.tvRowLabel.setText(R.string.summary_court)
        binding.rowDate.tvRowLabel.setText(R.string.summary_date)
        binding.rowTime.tvRowLabel.setText(R.string.summary_time)
        binding.rowTotal.tvRowLabel.setText(R.string.summary_total)
        binding.rowDeposit.tvRowLabel.text =
            getString(R.string.summary_deposit, BookingRules.DEPOSIT_PERCENT)
        binding.rowRemain.tvRowLabel.setText(R.string.summary_remain)

        // Dòng "Cọc cần thanh toán" nổi bật hơn các dòng khác
        binding.rowDeposit.tvRowLabel.textSize = 15f
        binding.rowDeposit.tvRowValue.textSize = 20f
        binding.rowDeposit.tvRowValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand))
        binding.rowDeposit.tvRowValue.setTypeface(Typeface.DEFAULT_BOLD)

        binding.note.tvNoteText.text = "Khung xám đã qua giờ hoặc không còn trống. Giữ sân tối đa 15 phút để thanh toán cọc."
        val navigator = requireActivity() as Navigator
        if (isGuest) {
            binding.btnConfirm.text = "Đăng nhập để đặt sân"
            binding.btnConfirm.setOnClickListener { navigator.navigateTo(LoginFragment()) }
        } else {
            binding.btnConfirm.text = "Giữ sân và thanh toán cọc"
            binding.btnConfirm.setOnClickListener { confirm() }
        }

        buildDays()
        buildSlots()
        renderDays()
        renderSlots()
        renderSummary()
        fetchAvailabilityForCurrentDay()
    }

    private fun fetchAvailabilityForCurrentDay() {
        val day = days[dayIndex]
        availabilityRequest?.cancel()
        remoteBookedByDay.remove(day)
        renderSlots()
        renderSummary()
        binding.note.tvNoteText.text = "Đang tải lịch trống…"
        availabilityRequest = viewLifecycleOwner.lifecycleScope.launch {
            when (val result = CustomerSocialRepository.getAvailability(court.id, day)) {
                is AuthResult.Success -> {
                    val data = result.data
                    if (data != null) {
                        remoteBookedByDay[day] = if (data.acceptsBooking) data.bookedHours.toSet() else slotViews.keys.toSet()
                        binding.note.tvNoteText.text = if (data.acceptsBooking)
                            "Khung xám đã qua giờ hoặc có người đặt. Giá chính xác được kiểm tra khi chọn giờ."
                            else "Sân hiện không nhận đặt lịch."
                    } else binding.note.tvNoteText.text = "Máy chủ chưa trả lịch trống."
                }
                is AuthResult.Failure -> binding.note.tvNoteText.text = result.message
            }
            renderSlots()
            renderSummary()
        }
    }

    private fun buildDays() {
        dayViews.clear()
        days.forEachIndexed { i, day ->
            val item = ItemDayBinding.inflate(layoutInflater, binding.llDays, false)
            val date = ScheduleDays.calendar(day)
            val weekday = date.get(Calendar.DAY_OF_WEEK)
            item.tvWeekday.text = if (weekday == Calendar.SUNDAY) "CN" else "T$weekday"
            item.tvDayNumber.text = day.takeLast(2)
            item.root.contentDescription = SimpleDateFormat("EEEE, dd/MM", Locale.forLanguageTag("vi-VN"))
                .format(date.time)
            if (i > 0) (item.root.layoutParams as LinearLayout.LayoutParams).marginStart = dp(5)
            item.root.setOnClickListener {
                if (submitting) return@setOnClickListener
                quoteRequest?.cancel()
                quote = null
                dayIndex = i
                selected.clear()
                renderDays()
                renderSlots()
                renderSummary()
                fetchAvailabilityForCurrentDay()
            }
            binding.llDays.addView(item.root)
            dayViews.add(item)
        }
    }

    private fun buildSlots() {
        slotViews.clear()
        val columns = resources.configuration.run {
            if (screenWidthDp < 345 || fontScale > 1.2f) 2 else 3
        }
        (5..21).toList().chunked(columns).forEach { hours ->
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                isBaselineAligned = false
            }
            binding.llSlots.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            hours.forEachIndexed { index, hour ->
                val tv = ItemSlotBinding.inflate(layoutInflater, row, false).root
                tv.text = String.format(Locale.getDefault(), "%02d:00 – %02d:00", hour, hour + 1)
                if (index != 0) (tv.layoutParams as LinearLayout.LayoutParams).marginStart = dp(8)
                tv.setOnClickListener { onSlotClick(hour) }
                row.addView(tv)
                slotViews[hour] = tv
            }
            repeat(columns - hours.size) {
                row.addView(Space(requireContext()), LinearLayout.LayoutParams(0, 0, 1f).apply {
                    marginStart = dp(8)
                })
            }
        }
    }

    private fun renderDays() {
        dayViews.forEachIndexed { i, item ->
            item.root.isSelected = i == dayIndex
        }
    }

    private fun renderSlots() {
        val day = days[dayIndex]
        val remoteBooked = remoteBookedByDay[day]
        val available = if (remoteBooked == null) emptySet() else slotViews.keys.filterTo(mutableSetOf()) {
            it !in remoteBooked && ScheduleDays.startMillis(day, it) > System.currentTimeMillis()
        }
        if (selected.any { it !in available }) {
            selected.clear()
            quote = null
            quoteRequest?.cancel()
        }
        slotViews.forEach { (hour, tv) ->
            val canChoose = hour in available
            tv.isEnabled = !submitting && canChoose
            tv.setChipSelected(hour in selected)
            val state = getString(when {
                !canChoose -> R.string.legend_busy
                hour in selected -> R.string.legend_selected
                else -> R.string.legend_free
            })
            if (Build.VERSION.SDK_INT >= 30) tv.stateDescription = state
            else tv.contentDescription = "${tv.text}, $state"
        }
    }

    private fun onSlotClick(hour: Int) {
        if (submitting || !available(hour)) return
        when {
            hour in selected -> {
                // Bấm đầu/cuối dải thì bỏ khung đó, bấm giữa dải thì chọn lại từ đầu
                if (hour == selected.first() || hour == selected.last()) {
                    selected.remove(hour)
                } else {
                    selected.clear()
                    selected.add(hour)
                }
            }
            selected.isEmpty() -> selected.add(hour)
            hour == selected.last() + 1 || hour == selected.first() - 1 -> selected.add(hour)
            else -> {
                selected.clear()
                selected.add(hour)
            }
        }
        renderSlots()
        fetchQuote()
    }

    private fun available(hour: Int): Boolean {
        val day = days[dayIndex]
        val remoteBooked = remoteBookedByDay[day]
        return remoteBooked != null && hour !in remoteBooked &&
            ScheduleDays.startMillis(day, hour) > System.currentTimeMillis()
    }

    private fun timeRange(): String =
        String.format(Locale.getDefault(), "%02d:00 – %02d:00", selected.first(), selected.last() + 1)

    private fun renderSummary() {
        val day = days[dayIndex]
        binding.rowCourt.tvRowValue.text = court.displayName
        binding.rowDate.tvRowValue.text = SimpleDateFormat("EEEE, dd/MM/yyyy", Locale.forLanguageTag("vi-VN"))
            .format(ScheduleDays.calendar(day).time)

        val pricing = quote
        val isGuest = SessionStore.current.role == Role.GUEST
        binding.btnConfirm.isEnabled = !submitting && (isGuest || selected.isNotEmpty() && pricing != null)
        binding.rowTime.tvRowValue.text = if (selected.isEmpty()) "—"
            else getString(R.string.time_range_hours, timeRange(), selected.size)

        binding.rowTotal.tvRowValue.text = pricing?.tienSanDaChot?.vnd() ?: "—"
        binding.rowDeposit.tvRowValue.text = pricing?.tienCocYeuCau?.vnd() ?: "—"
        binding.rowRemain.tvRowValue.text = pricing?.let { (it.tienSanDaChot - it.tienCocYeuCau).vnd() } ?: "—"
    }

    private fun fetchQuote(priceChanged: Boolean = false) {
        quoteRequest?.cancel()
        quote = null
        renderSummary()
        if (selected.isEmpty() || SessionStore.current.role != Role.CUSTOMER) return

        val day = days[dayIndex]
        val start = hourParameter(selected.first())
        val end = hourParameter(selected.last() + 1)
        binding.note.tvNoteText.text = "Đang kiểm tra giá và lịch trống…"
        quoteRequest = viewLifecycleOwner.lifecycleScope.launch {
            when (val result = CustomerBookingRepository.quote(court.id, day, start, end)) {
                is AuthResult.Success -> {
                    quote = result.data
                    binding.note.tvNoteText.text = if (quote == null) "Máy chủ chưa trả báo giá."
                        else if (priceChanged) "Giá đã thay đổi. Hãy xem giá mới rồi xác nhận lại."
                        else "Giữ sân tối đa 15 phút để thanh toán cọc."
                }
                is AuthResult.Failure -> binding.note.tvNoteText.text = result.message
            }
            renderSummary()
        }
    }

    private fun confirm() {
        val pricing = quote ?: return
        if (submitting || selected.isEmpty() || SessionStore.current.role != Role.CUSTOMER) return
        val day = days[dayIndex]
        val start = hourParameter(selected.first())
        val end = hourParameter(selected.last() + 1)
        submitting = true
        binding.btnConfirm.text = "Đang giữ sân…"
        renderSlots()
        renderSummary()

        viewLifecycleOwner.lifecycleScope.launch {
            val result = CustomerBookingRepository.createBooking(court.id, day, start, end,
                pricing.tienSanDaChot, pricing.tienCocYeuCau)
            if (_binding == null) return@launch
            submitting = false
            binding.btnConfirm.text = "Giữ sân và thanh toán cọc"
            when (result) {
                is AuthResult.Success -> {
                    val dto = result.data
                    if (dto != null) {
                        val reservation = dto.toReservation()
                        (requireActivity() as Navigator).navigateTo(BookingDetailFragment.forBooking(reservation.id))
                        return@launch
                    }
                    binding.note.tvNoteText.text = "Máy chủ chưa trả phiếu giữ sân."
                }
                is AuthResult.Failure -> {
                    binding.note.tvNoteText.text = result.message
                    if (result.code == "QUOTE_CHANGED") {
                        quote = null
                        renderSlots()
                        renderSummary()
                        if (selected.isNotEmpty()) fetchQuote(priceChanged = true)
                        return@launch
                    }
                }
            }
            quote = null
            renderSlots()
            renderSummary()
        }
    }

    private fun hourParameter(hour: Int) = String.format(Locale.ROOT, "%02d:00:00", hour)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        dayViews.clear()
        slotViews.clear()
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_ID = "court_id"

        fun newInstance(courtId: String) = BookingFragment().apply {
            arguments = Bundle().apply { putString(ARG_ID, courtId) }
        }
    }
}
