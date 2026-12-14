package com.nhom10.appquanlysanbong.ui.matchmaking

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.data.remote.MatchProposalItem
import com.nhom10.appquanlysanbong.data.remote.MatchRequestItem
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.reception.sqlDateLabel
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import java.util.Calendar
import java.util.Locale

internal fun WorkspaceContent.matchRequest(item: MatchRequestItem, actions: WorkspaceContent.() -> Unit = {}) {
    card("${item.hoTen} · ${item.tenMon}") {
        val status = when {
            item.daHetGio && item.trangThai in setOf("CHO_GHEP", "CHO_PHAN_HOI") -> "Đã hết giờ rảnh"
            item.trangThai == "CHO_GHEP" -> "Chờ ghép"
            item.trangThai == "CHO_PHAN_HOI" -> "Chờ phản hồi"
            item.trangThai == "DA_GHEP" -> "Đã ghép"
            item.trangThai == "DA_RUT" -> "Đã rút"
            else -> item.trangThai
        }
        badge(status, Tone.INFO)
        valueRow("Mã yêu cầu", item.maYeuCau)
        valueRow("Rảnh từ", item.batDauRanh.sqlDateTimeLabel())
        valueRow("Rảnh đến", item.ketThucRanh.sqlDateTimeLabel())
        valueRow("Trình độ", "${item.trinhDo}/5")
        valueRow("Số người", item.soNguoi.toString())
        valueRow("Ngày tạo", item.ngayTao.sqlDateTimeLabel())
        item.ghiChu?.let { valueRow("Ghi chú", it) }
        actions()
    }
}

internal fun WorkspaceContent.matchProposal(
    item: MatchProposalItem, actions: WorkspaceContent.() -> Unit = {}
) {
    card("${item.tenSan} · ${item.tenMon}") {
        val status = when (item.trangThaiHienThi) {
            "CHO_PHAN_HOI" -> "Chờ phản hồi"
            "TU_CHOI" -> "Có bên từ chối"
            "DA_HUY" -> if (item.maDatSan != null) "Phiếu đã hủy" else "Đã hủy đề xuất"
            "HET_GIO" -> "Đề xuất hết giờ"
            "CHO_COC" -> "Đã tạo phiếu · Chờ cọc"
            "DA_XAC_NHAN" -> "Phiếu đã xác nhận"
            "DANG_SU_DUNG" -> "Đang sử dụng sân"
            "CHO_TAT_TOAN" -> "Phiếu chờ tất toán"
            "HOAN_TAT" -> "Phiếu đã hoàn tất"
            "HET_HAN" -> "Phiếu hết hạn giữ"
            else -> item.trangThaiHienThi
        }
        val tone = when (item.trangThaiHienThi) {
            "DA_HUY", "TU_CHOI", "HET_GIO", "HET_HAN" -> Tone.DANGER
            "CHO_COC", "CHO_PHAN_HOI" -> Tone.WARNING
            else -> Tone.SUCCESS
        }
        badge(status, tone)
        valueRow("Mã đề xuất", item.maDeXuat)
        valueRow("Giờ chơi", "${item.batDau.sqlDateTimeLabel()} – ${item.ketThuc.sqlDateTimeLabel()}")
        valueRow("Ngày gửi", item.ngayTao.sqlDateTimeLabel())
        matchAnswer("A", item.hoTenA, item.dongYA, item.phanHoiLucA, item.benCuaToi)
        matchAnswer("B", item.hoTenB, item.dongYB, item.phanHoiLucB, item.benCuaToi)
        item.ghiChu?.let { valueRow("Ghi chú", it) }
        item.maDatSan?.let { valueRow("Phiếu bên A", it, emphasized = true) }
        item.tienSanDaChot?.let { valueRow("Tiền sân đã chốt", it.vnd()) }
        item.tienCocYeuCau?.let { valueRow("Tiền cọc yêu cầu", it.vnd()) }
        item.tienSanDuKien?.let { valueRow("Tiền sân dự kiến", it.vnd()) }
        item.tienCocDuKien?.let { valueRow("Tiền cọc dự kiến", it.vnd()) }
        item.hanGiuCho?.let { valueRow("Hạn giữ", it.sqlDateTimeLabel()) }
        actions()
    }
}

private fun WorkspaceContent.matchAnswer(side: String, name: String, yes: Boolean?, time: String?, mine: String?) {
    val label = if (side == mine) "Bên $side · Bạn" else "Bên $side · $name"
    val answer = when (yes) {
        true -> "Đồng ý"
        false -> "Từ chối"
        null -> "Chưa phản hồi"
    }
    valueRow(label, if (time == null) answer else "$answer · ${time.sqlDateTimeLabel()}")
}

internal fun Fragment.matchPickDate(day: String?, changed: (String) -> Unit) {
    val parts = day?.split('-')?.mapNotNull(String::toIntOrNull)?.takeIf { it.size == 3 }
    val today = Calendar.getInstance()
    DatePickerDialog(requireContext(), { _, year, month, date ->
        changed(String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, date))
    }, parts?.get(0) ?: today.get(Calendar.YEAR), parts?.get(1)?.minus(1) ?: today.get(Calendar.MONTH),
        parts?.get(2) ?: today.get(Calendar.DAY_OF_MONTH)).show()
}

internal fun Fragment.matchPickTime(time: String?, changed: (String) -> Unit) {
    val parts = time?.split(':')?.mapNotNull(String::toIntOrNull)
    TimePickerDialog(requireContext(), { _, hour, minute ->
        changed(String.format(Locale.ROOT, "%02d:%02d:00", hour, minute))
    }, parts?.getOrNull(0) ?: 18, parts?.getOrNull(1) ?: 0, true).show()
}

internal fun WorkspaceContent.matchDateButton(label: String, value: String?, action: () -> Unit) {
    button(value?.let { "$label ${it.sqlDateLabel()}" } ?: label, action = action)
}

internal fun WorkspaceContent.matchTimeButton(label: String, value: String?, action: () -> Unit) {
    button(value?.let { "$label ${it.take(5)}" } ?: label, action = action)
}
