package com.nhom10.appquanlysanbong.data

import com.nhom10.appquanlysanbong.data.booking.Reservation
import com.nhom10.appquanlysanbong.data.booking.ScheduleDays
import java.io.Serializable

data class PassItem(
    val passCode: String,
    val courtName: String,
    val date: String,
    val time: String,
    val totalVnd: Int,
    val depositVnd: Int,
    val remainVnd: Int,
    val timerBadge: String,
    val courtType: String,
    val duration: String,
    val poster: String,
    val deadline: String
) : Serializable

internal fun Reservation.toPassItem(): PassItem {
    val startMs = ScheduleDays.startMillis(day, start, startTime.takeLast(2).toInt())
    val remaining = startMs - System.currentTimeMillis()
    val hours = remaining / 3_600_000L
    val badge = when {
        remaining <= 0 -> "Hết hạn"
        hours < 2 -> "Sắp hết hạn"
        hours >= 48 -> "Còn ${hours / 24} ngày"
        else -> "Còn $hours giờ"
    }
    return PassItem(
        passCode = requireNotNull(passId),
        courtName = courtName,
        date = dateLabel,
        time = timeLabel,
        totalVnd = total,
        depositVnd = passPrice,
        remainVnd = total - deposit,
        timerBadge = badge,
        courtType = tenMon.orEmpty(),
        duration = ((end - start) * 60 + endTime.takeLast(2).toInt() - startTime.takeLast(2).toInt()).let { "$it phút" },
        poster = "Thành viên Vào Sân",
        deadline = ScheduleDays.deadline(startMs)
    )
}
