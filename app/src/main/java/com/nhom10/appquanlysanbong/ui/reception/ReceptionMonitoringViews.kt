package com.nhom10.appquanlysanbong.ui.reception

import android.content.Context
import android.content.res.ColorStateList
import android.os.SystemClock
import android.view.LayoutInflater
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.ReceptionBooking
import com.nhom10.appquanlysanbong.data.remote.ReceptionClock
import com.nhom10.appquanlysanbong.data.remote.ReceptionCourt
import com.nhom10.appquanlysanbong.data.remote.ReceptionDashboard
import com.nhom10.appquanlysanbong.databinding.ItemReceptionCourtTileBinding
import com.nhom10.appquanlysanbong.ui.common.DashboardStat
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.occupancy
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.common.recordInfo
import com.nhom10.appquanlysanbong.ui.common.statistics
import com.nhom10.appquanlysanbong.ui.common.statusBadge
import com.nhom10.appquanlysanbong.ui.common.tiles
import com.nhom10.appquanlysanbong.ui.common.tintBackground
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.SimpleTimeZone

internal class ReceptionTime(val clock: ReceptionClock) {
    private val elapsedAtReceipt = SystemClock.elapsedRealtime()
    private val zone = SimpleTimeZone(clock.utcOffsetMinutes * 60_000, "SQL")
    private val hours = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = zone }
    private val dateAndHours = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).apply { timeZone = zone }
    private val dates = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }
    private val sqlDateTime = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
        timeZone = zone
        isLenient = false
    }

    fun now() = clock.serverNow + (SystemClock.elapsedRealtime() - elapsedAtReceipt)
    fun time(value: Long) = hours.format(Date(value))
    fun dateTime(value: Long) = dateAndHours.format(Date(value))
    fun today() = dates.format(Date(now()))
    fun parseLocal(value: String): Long? = sqlDateTime.parse(value, ParsePosition(0))?.time
}

internal enum class BookingStatus(val label: String, val tone: Tone) {
    CHO_COC("Chờ cọc", Tone.WARNING),
    DA_XAC_NHAN("Đã xác nhận", Tone.INFO),
    DANG_SU_DUNG("Đang sử dụng", Tone.INFO),
    CHO_TAT_TOAN("Chờ tất toán", Tone.WARNING),
    HOAN_TAT("Hoàn tất", Tone.SUCCESS),
    DA_HUY("Đã hủy", Tone.DANGER),
    HET_HAN("Hết hạn giữ", Tone.NEUTRAL)
}

internal enum class RentalStatus(val label: String, val tone: Tone) {
    IN_TIME("Còn giờ", Tone.INFO),
    ENDING_SOON("Sắp hết giờ", Tone.WARNING),
    OVERDUE("Quá giờ", Tone.DANGER);

    companion object {
        fun of(remaining: Long, endingWindow: Long) = when {
            remaining <= 0 -> OVERDUE
            remaining <= endingWindow -> ENDING_SOON
            else -> IN_TIME
        }
    }
}

internal enum class CourtStatus(val label: String, val tone: Tone) {
    TRONG("Còn trống", Tone.SUCCESS),
    DANG_SU_DUNG("Đang sử dụng", Tone.INFO),
    CO_LICH("Có lịch", Tone.INFO),
    BAO_TRI("Bảo trì", Tone.DANGER),
    TAM_DONG("Tạm đóng", Tone.NEUTRAL);

    companion object {
        fun of(court: ReceptionCourt): CourtStatus? = entries.firstOrNull {
            it.name == court.trangThaiSuDung || it.name == court.trangThaiVanHanh
        }
    }
}

internal fun ReceptionBooking.holdNeedsRefresh(now: Long) =
    trangThai == BookingStatus.CHO_COC.name && (hanGiuCho == null || hanGiuCho <= now)

internal enum class ReceptionMetric { ON_COURT, ENDING_SOON, UPCOMING, PENDING_DEPOSIT }

internal fun nextRentalBoundary(ends: Sequence<Long>, now: Long, endingWindow: Long): Long? =
    ends.map { end -> (end - endingWindow).takeIf { it > now } ?: end }
        .filter { it > now }.minOrNull()

internal fun WorkspaceContent.receptionTotals(
    context: Context,
    dashboard: ReceptionDashboard,
    activeUntil: Collection<Long>,
    time: ReceptionTime,
    ticks: MutableList<(Long) -> Unit>,
    pendingDeposit: () -> String,
    select: (ReceptionMetric) -> Unit
) {
    val totals = dashboard.totals
    val values = statistics(
        context,
        DashboardStat(totals.dangSuDung.toString(), "Đang trên sân", icon = R.drawable.ic_status_court,
            tone = Tone.INFO, onClick = { select(ReceptionMetric.ON_COURT) }),
        DashboardStat(totals.sapHetGio.toString(), "Sắp hết giờ", icon = R.drawable.ic_status_clock,
            tone = Tone.WARNING, onClick = { select(ReceptionMetric.ENDING_SOON) }),
        DashboardStat(totals.sapNhanSan.toString(), "Sắp nhận sân", icon = R.drawable.ic_status_calendar,
            tone = Tone.SUCCESS, onClick = { select(ReceptionMetric.UPCOMING) }),
        DashboardStat(pendingDeposit(), "Phiếu chờ cọc", icon = R.drawable.ic_status_money,
            tone = Tone.WARNING, onClick = { select(ReceptionMetric.PENDING_DEPOSIT) })
    )
    val summary = TextView(context).apply {
        setTextColor(ContextCompat.getColor(context, R.color.text_muted))
        textSize = 13f
    }
    add(summary)
    val endingWindow = time.clock.endingSoonMinutes * 60_000L
    val update: (Long) -> Unit = { now ->
        values[1].text = activeUntil.count { RentalStatus.of(it - now, endingWindow) == RentalStatus.ENDING_SOON }.toString()
        values[2].text = dashboard.upcomingBookings.count { it.batDauDat > now }.toString()
        values[3].text = pendingDeposit()
        val overdue = activeUntil.count { RentalStatus.of(it - now, endingWindow) == RentalStatus.OVERDUE }
        summary.text = "${totals.tongSoSan} sân · ${totals.conTrong} trống · $overdue quá giờ · ${totals.baoTriTamDong} bảo trì hoặc tạm đóng"
    }
    ticks.add(update)
    update(time.now())
}

internal fun WorkspaceContent.receptionCourtGrid(
    context: Context,
    courts: List<ReceptionCourt>,
    activeUntil: Map<String, Long>,
    time: ReceptionTime,
    now: Long,
    open: (ReceptionCourt) -> Unit
) {
    val configuration = context.resources.configuration
    val columns = when {
        configuration.screenWidthDp < 360 || configuration.fontScale > 1.25f -> 1
        configuration.screenWidthDp >= 600 -> 3
        else -> 2
    }
    val inflater = LayoutInflater.from(context)
    val endingWindow = time.clock.endingSoonMinutes * 60_000L
    val courtTiles = courts.map { court ->
        val tile = ItemReceptionCourtTileBinding.inflate(inflater)
        val state = CourtStatus.of(court)
        val end = activeUntil[court.maSan.uppercase(Locale.ROOT)]
        val rental = end?.let { RentalStatus.of(it - now, endingWindow) }
        val (label, tone) = when (rental) {
            RentalStatus.ENDING_SOON -> "Sắp trả" to Tone.WARNING
            RentalStatus.OVERDUE -> rental.label to rental.tone
            else -> (state?.label ?: court.trangThaiSuDung) to (state?.tone ?: Tone.NEUTRAL)
        }
        tile.receptionCourtName.text = court.tenSan
        val operation = CourtOperation.of(court.trangThaiVanHanh)?.takeUnless { it == CourtOperation.SAN_SANG }
        tile.receptionCourtSport.text = when {
            operation != null ->
                if (state?.label == operation.label) court.tenMon else "${court.tenMon} · ${operation.label}"
            end != null -> "${court.tenMon} · Đến ${time.time(end)}"
            else -> court.tenMon
        }
        tile.receptionCourtStatus.text = label
        tile.receptionCourtStatus.statusBadge(tone)
        tile.receptionCourtIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, tone.textColor))
        tile.receptionCourtIcon.tintBackground(tone.surfaceColor)
        tile.root.contentDescription = "${court.tenSan}, ${tile.receptionCourtSport.text}, $label. Xem lịch và đổi trạng thái"
        tile.root.setOnClickListener { open(court) }
        tile.root
    }
    tiles(context, columns, courtTiles)
}

internal fun WorkspaceContent.receptionBookingCard(
    context: Context,
    booking: ReceptionBooking,
    time: ReceptionTime,
    ticks: MutableList<(Long) -> Unit>? = null,
    upcoming: Boolean = false,
    note: String? = null,
    openDetails: (() -> Unit)? = null
) {
    val status = BookingStatus.entries.firstOrNull { it.name == booking.trangThai }
    val expiredHold = booking.holdNeedsRefresh(time.now())
    val label = when {
        expiredHold -> "Đang xác minh hạn giữ"
        upcoming && booking.batDauDat <= time.now() -> "Đến giờ nhận"
        upcoming -> "Sắp đến giờ nhận"
        else -> status?.label ?: booking.trangThai
    }
    val tone = when {
        expiredHold -> Tone.NEUTRAL
        upcoming -> Tone.INFO
        else -> status?.tone ?: Tone.NEUTRAL
    }
    recordCard(context, booking.tenSan, label, tone) {
        recordInfo(R.drawable.ic_status_court, booking.tenMon)
        valueRow("Mã phiếu", booking.maDatSan)
        recordInfo(R.drawable.ic_person, booking.hoTen)
        recordInfo(R.drawable.ic_status_calendar, "${time.dateTime(booking.batDauDat)} – ${time.time(booking.ketThucDat)}")
        booking.gioNhanSanThucTe?.let { valueRow("Nhận sân thực tế", time.dateTime(it)) }
        booking.gioTraSanThucTe?.let { valueRow("Trả sân thực tế", time.dateTime(it)) }
        if (status == BookingStatus.CHO_COC && !expiredHold) {
            booking.hanGiuCho?.let { valueRow("Hạn giữ chỗ", time.dateTime(it)) }
        }
        if (ticks != null) booking.gioNhanSanThucTe?.let {
            rentalProgress(context, it, booking.ketThucDat, time, ticks)
        }
        note?.let { paragraph(it) }
        openDetails?.let { button("Xem chi tiết phiếu", primary = true, action = it) }
    }
}

internal fun WorkspaceContent.rentalProgress(
    context: Context,
    start: Long,
    end: Long,
    time: ReceptionTime,
    ticks: MutableList<(Long) -> Unit>
) {
    val duration = (end - start).coerceAtLeast(1)
    val endingWindow = time.clock.endingSoonMinutes * 60_000L
    val metric = occupancy(context, "", 0)
    val update: (Long) -> Unit = { now ->
        val left = end - now
        val progress = ((now - start).coerceIn(0L, duration) * 100 / duration).toInt()
        val state = RentalStatus.of(left, endingWindow)
        val message = when (state) {
            RentalStatus.OVERDUE -> "Quá giờ ${durationLabel(-left)}"
            RentalStatus.ENDING_SOON -> "Sắp hết giờ · còn ${durationLabel(left)}"
            RentalStatus.IN_TIME -> "Còn ${durationLabel(left)}"
        }
        metric.qlMetricLabel.text = "$message · Đã dùng ${durationLabel((now - start).coerceAtLeast(0))}"
        metric.qlMetricLabel.setTextColor(ContextCompat.getColor(context, state.tone.textColor))
        metric.qlMetricValue.text = "$progress%"
        metric.qlMetricProgress.progress = progress
    }
    ticks.add(update)
    update(time.now())
}

private fun durationLabel(millis: Long): String {
    val seconds = millis / 1_000
    return if (seconds >= 3_600) "${seconds / 3_600} giờ ${seconds % 3_600 / 60} phút"
    else "${seconds / 60} phút ${seconds % 60} giây"
}
