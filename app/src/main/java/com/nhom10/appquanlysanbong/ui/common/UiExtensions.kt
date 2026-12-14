package com.nhom10.appquanlysanbong.ui.common

import android.graphics.Typeface
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.booking.Reservation
import com.nhom10.appquanlysanbong.data.booking.ReservationState
import com.nhom10.appquanlysanbong.data.formatVndAmount
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone


// Đổi màu nền View
fun View.tintBackground(colorRes: Int?) {
    backgroundTintList = colorRes?.let {
        ContextCompat.getColorStateList(context, it)
    }
}

// Định dạng tiền Việt Nam
fun Int.vnd(): String = "${formatVndAmount(this)} đ"

fun Long.vnd(): String = "${formatVndAmount(this)} đ"

fun TextView.setChipSelected(selected: Boolean) {
    isSelected = selected
    setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
}

internal fun TextView.statusBadge(tone: Tone) {
    setBackgroundResource(R.drawable.bg_status_badge)
    tintBackground(tone.surfaceColor)
    setTextColor(ContextCompat.getColor(context, tone.textColor))
    setTypeface(null, Typeface.BOLD)
    textSize = 12f
    val density = resources.displayMetrics.density
    val horizontal = (10 * density).toInt()
    val vertical = (5 * density).toInt()
    setPaddingRelative(horizontal, vertical, horizontal, vertical)
}

internal fun TextView.leadingIcon(@DrawableRes icon: Int) {
    val density = resources.displayMetrics.density
    val size = (18 * density).toInt()
    val drawable = ContextCompat.getDrawable(context, icon)?.mutate()
    drawable?.setBounds(0, 0, size, size)
    setCompoundDrawablesRelative(drawable, null, null, null)
    compoundDrawablePadding = (8 * density).toInt()
}

// Hiển thị thông báo chức năng sắp ra mắt
fun Fragment.toastComingSoon() {
    Toast.makeText(
        requireContext(),
        R.string.msg_coming_soon,
        Toast.LENGTH_SHORT
    ).show()
}

// Màu hiển thị theo trạng thái phiếu.
internal val ReservationState.statusTone: Tone
    get() = when (this) {
        ReservationState.HELD, ReservationState.REFUND_REQUESTED -> Tone.WARNING
        ReservationState.COMPLETED, ReservationState.REFUNDED, ReservationState.TRANSFERRED -> Tone.SUCCESS
        ReservationState.CANCELLED, ReservationState.EXPIRED -> Tone.DANGER
        ReservationState.PAID, ReservationState.CHECKED_IN, ReservationState.PASSING -> Tone.INFO
    }

internal fun Reservation.statusTone(displayedState: ReservationState = state): Tone = when {
    displayedState == ReservationState.REFUND_REQUESTED || displayedState == ReservationState.REFUNDED ->
        when (refundStatus) {
            "DA_DUYET", "THANH_CONG" -> Tone.SUCCESS
            "TU_CHOI" -> Tone.DANGER
            else -> displayedState.statusTone
        }
    displayedState == ReservationState.CHECKED_IN && awaitingSettlement -> Tone.WARNING
    else -> displayedState.statusTone
}

