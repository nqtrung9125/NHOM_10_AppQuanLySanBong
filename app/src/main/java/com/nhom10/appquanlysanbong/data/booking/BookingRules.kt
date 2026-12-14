package com.nhom10.appquanlysanbong.data.booking

import com.nhom10.appquanlysanbong.data.Court
import java.util.Calendar

object BookingRules {
    const val HOLD_MINUTES = 15
    const val DEPOSIT_PERCENT = 30
    const val REFUND_HOURS = 12L

    fun deposit(total: Int) = (total.toLong() * DEPOSIT_PERCENT / 100).toInt()

    fun quote(court: Court, day: String, start: Int, end: Int): Int {
        require(start in 5..21 && end in (start + 1)..22) { "Chọn giờ trong khoảng 05:00–22:00." }
        val weekday = ScheduleDays.calendar(day).get(Calendar.DAY_OF_WEEK)
        val weekend = weekday == Calendar.SATURDAY || weekday == Calendar.SUNDAY
        return (start until end).sumOf { hour ->
            val priceIndex = if (hour < 16) 0 else if (weekend) 2 else 1
            court.prices[priceIndex].hourlyRate
        }
    }

    // Hai suất có thể dùng chung mốc kết thúc/bắt đầu. Giữ sân hết hạn không chặn lịch.
    fun overlaps(reservation: Reservation, courtId: String, day: String, start: Int, end: Int, now: Long) =
        reservation.courtId == courtId && reservation.day == day &&
            reservation.start < end && start < reservation.end &&
            effectiveState(reservation, now).occupiesSlot

    fun effectiveState(reservation: Reservation, now: Long): ReservationState =
        if (reservation.state == ReservationState.HELD && reservation.expiresAt <= now) {
            ReservationState.EXPIRED
        } else reservation.state
}
