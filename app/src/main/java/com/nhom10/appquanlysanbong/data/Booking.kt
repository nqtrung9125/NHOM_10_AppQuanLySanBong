package com.nhom10.appquanlysanbong.data

import androidx.annotation.ColorRes
import com.nhom10.appquanlysanbong.R

enum class BookingStatus(
    val label: String,
    @param:ColorRes val chipBg: Int,
    @param:ColorRes val chipText: Int,
    @param:ColorRes val noteColor: Int,
    val noteMedium: Boolean
) {
    DEPOSIT_PAID("Đã thanh toán cọc", R.color.status_active_surface, R.color.status_active_text, R.color.text_muted, false),
    PENDING_DEPOSIT("Chờ thanh toán cọc", R.color.status_warning_surface, R.color.status_warning_text, R.color.status_warning_text, true),
    COMPLETED("Hoàn thành", R.color.status_success_surface, R.color.status_success_text, R.color.text_muted, false),
    REFUNDED("Hoàn cọc", R.color.status_success_surface, R.color.status_success_text, R.color.status_success_text, true),
    FORFEITED("Mất cọc", R.color.status_danger_surface, R.color.status_danger_text, R.color.status_danger_text, true),
    CANCELLED("Đã hủy", R.color.status_danger_surface, R.color.status_danger_text, R.color.text_muted, false),
    PASSING("Đang pass", R.color.status_active_surface, R.color.status_active_text, R.color.text_muted, false),
    TRANSFERRED("Đã chuyển nhượng", R.color.status_success_surface, R.color.status_success_text, R.color.status_success_text, false)
}

data class Booking(
    val id: String,
    val court: String,
    val date: String,
    val time: String,
    val total: String,
    val note: String,
    val status: BookingStatus,
    val weatherAlert: String? = null,
    val canCancel: Boolean = false,
    val payAmount: String? = null,
    val canPass: Boolean = false
)
