package com.nhom10.appquanlysanbong.data

import java.text.NumberFormat
import java.util.Locale

enum class Sport(val code: String, val label: String) {
    FOOTBALL("BD", "Bóng đá"),
    BADMINTON("CL", "Cầu lông"),
    PICKLEBALL("PB", "Pickleball"),
    VOLLEYBALL("BC", "Bóng chuyền");

    companion object {
        fun fromCode(code: String): Sport? = entries.firstOrNull { it.code == code }
    }
}

data class PriceRow(val label: String, val hourlyRate: Int, val dayType: String? = null) {
    val price: String get() = "${formatVndAmount(hourlyRate)}đ/giờ"
}

internal fun formatVndAmount(amount: Int): String = formatVndAmount(amount.toLong())

internal fun formatVndAmount(amount: Long): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount)

data class Court(
    val id: String,
    val name: String,
    val sport: Sport?,
    val surface: String,
    val hasLight: Boolean,
    val priceFrom: String,
    val available: Boolean,
    val maxPlayers: Int,
    val openHours: String,
    val deposit: String,
    val depositDeadline: String,
    val prices: List<PriceRow>,
    val maMon: String = sport?.code.orEmpty(),
    val tenMon: String = sport?.label.orEmpty(),
    val maLoaiSan: String? = null,
    val tenLoaiSan: String? = null,
    val playersPerSide: Int? = null,
    val dimensions: String? = null
) {
    /** Ví dụ: "Cầu lông · Thảm PVC · Có đèn" */
    val description: String
        get() = buildString {
            append(tenMon).append(" · ").append(surface)
            if (hasLight) append(" · Có đèn")
        }
}
