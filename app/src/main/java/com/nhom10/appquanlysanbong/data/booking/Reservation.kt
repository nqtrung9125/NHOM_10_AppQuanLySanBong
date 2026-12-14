package com.nhom10.appquanlysanbong.data.booking

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReservationState(val label: String) {
    HELD("Đang giữ sân"),
    PAID("Đã cọc"),
    CHECKED_IN("Đã nhận sân"),
    COMPLETED("Đã trả sân"),
    PASSING("Đang pass sân"),
    TRANSFERRED("Đã pass sân"),
    REFUND_REQUESTED("Chờ xử lý hoàn cọc"),
    REFUNDED("Đã hoàn cọc"),
    CANCELLED("Đã hủy"),
    EXPIRED("Hết hạn giữ sân");

    val occupiesSlot: Boolean
        get() = this in setOf(HELD, PAID, CHECKED_IN, COMPLETED, PASSING, REFUND_REQUESTED)
}

enum class DepositMethod(val label: String) {
    TRANSFER("Chuyển khoản"),
    WALLET("Ví điện tử"),
    CARD("Thẻ"),
    COUNTER("Thu tại quầy")
}

data class Reservation(
    val id: String, val ownerId: String, val courtId: String, val courtName: String,
    val day: String, val start: Int, val end: Int, val total: Int,
    val state: ReservationState, val expiresAt: Long = 0, val passPrice: Int = 0,
    val contactName: String = "",
    val depositMethod: DepositMethod? = null,
    val maMon: String? = null,
    val tenMon: String? = null,
    val passId: String? = null,
    val requestedDeposit: Int? = null,
    val startTime: String = String.format(Locale.ROOT, "%02d:00", start),
    val endTime: String = String.format(Locale.ROOT, "%02d:00", end),
    val paidDeposit: Int = 0,
    val refundStatus: String? = null,
    val refundAmount: Int? = null,
    val awaitingSettlement: Boolean = false
) {
    val refundLabel: String?
        get() = when (refundStatus) {
            "CHO_XU_LY" -> "Chờ xử lý hoàn cọc"
            "DA_DUYET" -> "Đã duyệt hoàn cọc"
            "TU_CHOI" -> "Từ chối hoàn cọc"
            "THANH_CONG" -> "Đã hoàn tiền cọc"
            else -> null
        }
    val deposit get() = requestedDeposit ?: BookingRules.deposit(total)
    val timeLabel get() = "$startTime – $endTime"
    val dateLabel get() = day.split('-').asReversed().joinToString("/")
}

object ScheduleDays {
    private fun formatter() = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }

    fun date(offset: Int = 0, now: Long = System.currentTimeMillis()): String =
        Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, offset)
        }.let { formatter().format(it.time) }

    fun startMillis(day: String, hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
        time = requireNotNull(formatter().parse(day))
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }.timeInMillis

    fun calendar(day: String): Calendar =
        Calendar.getInstance().apply { time = requireNotNull(formatter().parse(day)) }

    fun deadline(time: Long): String =
        SimpleDateFormat("HH:mm dd/MM", Locale.ROOT).format(Date(time))
}
