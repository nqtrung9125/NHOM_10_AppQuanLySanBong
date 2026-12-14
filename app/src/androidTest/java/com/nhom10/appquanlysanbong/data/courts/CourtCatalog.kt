package com.nhom10.appquanlysanbong.data.courts

import android.content.Context
import com.nhom10.appquanlysanbong.data.Court
import com.nhom10.appquanlysanbong.data.PriceRow
import com.nhom10.appquanlysanbong.data.Sport
import com.nhom10.appquanlysanbong.data.formatVndAmount
import com.nhom10.appquanlysanbong.data.local.LocalRecords
import com.nhom10.appquanlysanbong.data.local.json
import com.nhom10.appquanlysanbong.data.remote.CourtTypeItem
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore

/** Kho sân BC3 của các luồng cục bộ. Danh mục nghiệp vụ đọc SQL Server qua API. */
class CourtCatalog(context: Context) {
    private val records = LocalRecords(context)

    fun all(): List<Court> = mergeEdits(demoCourts, emptyMap(), emptyMap())

    internal fun adminPreview(courts: List<Court>, sportNames: Map<String, String>, types: List<CourtTypeItem>): List<Court> =
        mergeEdits(courts, sportNames, types.associateBy { it.maLoaiSan })

    private fun mergeEdits(courts: List<Court>, sportNames: Map<String, String>,
        types: Map<String, CourtTypeItem>): List<Court> {
        val edits = readEdits().associateBy(CourtEdit::id)
        fun CourtEdit.preview(seed: Court?): Court {
            val linkedType = maLoaiSan ?: seed?.maLoaiSan
            val type = linkedType?.let(types::get)
            val currentSport = type?.maMon ?: maMon
            val currentName = type?.tenMon ?: sportNames[currentSport] ?: tenMon
            return copy(maMon = currentSport, tenMon = currentName, maLoaiSan = linkedType,
                players = type?.soNguoiMoiBen?.times(2) ?: players).toCourt(seed, type)
        }
        return courts.map { edits[it.id]?.preview(it) ?: it } +
            edits.values.filter { edit -> courts.none { it.id == edit.id } }.map { it.preview(null) }
    }

    fun find(id: String?): Court? {
        if (id.isNullOrBlank()) return all().firstOrNull()
        val normalized = when (id) {
            "A1", "SAN_CL01" -> "SAN_CL01"
            "A2", "SAN_CL02" -> "SAN_CL02"
            "A3" -> "SAN_CL02"
            "B1", "SAN_PB01" -> "SAN_PB01"
            "B2", "SAN_PB02" -> "SAN_PB02"
            "C1", "SAN_BC01" -> "SAN_BC01"
            "D1", "SAN_5A" -> "SAN_5A"
            "D2", "SAN_7A" -> "SAN_7A"
            "D3", "SAN_11A" -> "SAN_11A"
            else -> id
        }
        return all().firstOrNull { it.id == normalized || it.id.equals(id, ignoreCase = true) || it.name.contains(id, ignoreCase = true) }
    }

    fun save(court: CourtEdit) {
        require(SessionStore.current.role == Role.ADMIN) { "Chỉ quản trị viên được sửa sân." }
        require(court.id.matches(Regex("[A-Z0-9_]{1,20}")) && court.name.isNotBlank()) {
            "Mã sân gồm 1–20 chữ in hoa, chữ số hoặc dấu gạch dưới. Hãy nhập tên sân."
        }
        require((court.maLoaiSan != null || court.players in 1..30) && listOf(court.day, court.evening, court.weekend).all { it in 1_000..10_000_000 }) {
            "Nhập số người và ba mức giá hợp lệ."
        }
        require(court.maMon.isNotBlank() && court.tenMon.isNotBlank()) { "Chọn môn thể thao." }
        val updated = readEdits().filter { it.id != court.id } + court
        records.write("court_edits", updated) {
            json("id" to it.id, "name" to it.name, "maMon" to it.maMon, "tenMon" to it.tenMon, "players" to (if (it.maLoaiSan == null) it.players else null),
                "maLoaiSan" to it.maLoaiSan.orEmpty(),
                "day" to it.day, "evening" to it.evening, "weekend" to it.weekend, "active" to it.active)
        }
    }

    private fun readEdits() = records.read("court_edits") {
        val legacy = Sport.entries.firstOrNull { sport -> sport.name == it.optString("sport") }
        CourtEdit(it.getString("id"), it.getString("name"),
            it.optString("maMon", legacy?.code.orEmpty()), it.optString("tenMon", legacy?.label.orEmpty()),
            it.optInt("players"), it.getInt("day"), it.getInt("evening"), it.getInt("weekend"),
            it.getBoolean("active"), it.optString("maLoaiSan").takeIf(String::isNotBlank))
    }

    private fun CourtEdit.toCourt(seed: Court?, type: CourtTypeItem?): Court {
        val court = newCourt(id, name, Sport.fromCode(maMon), players, day, evening, weekend, active, maMon, tenMon)
        return court.copy(
            surface = seed?.surface ?: court.surface,
            hasLight = seed?.hasLight ?: court.hasLight,
            maLoaiSan = maLoaiSan ?: seed?.maLoaiSan,
            tenLoaiSan = type?.tenLoaiSan ?: seed?.tenLoaiSan,
            playersPerSide = type?.soNguoiMoiBen ?: seed?.playersPerSide,
            dimensions = if (type != null) type.kichThuoc else seed?.dimensions
        )
    }
}

data class CourtEdit(
    val id: String, val name: String, val maMon: String, val tenMon: String, val players: Int,
    val day: Int, val evening: Int, val weekend: Int, val active: Boolean, val maLoaiSan: String? = null
)

fun Court.toEdit() = CourtEdit(id, name, maMon, tenMon, maxPlayers,
    prices.getOrNull(0)?.hourlyRate ?: 0, prices.getOrNull(1)?.hourlyRate ?: 0,
    prices.firstOrNull { it.dayType == "CUOI_TUAN" }?.hourlyRate ?: 0, available, maLoaiSan)

fun Court.rate(index: Int) = prices[index].hourlyRate

internal fun newCourt(id: String, name: String, sport: Sport?, players: Int, day: Int,
                     evening: Int, weekend: Int, available: Boolean,
                     maMon: String = sport?.code.orEmpty(), tenMon: String = sport?.label.orEmpty()): Court {
    val surface = when (sport) {
        Sport.FOOTBALL -> "Cỏ nhân tạo"
        Sport.BADMINTON -> "Thảm PVC"
        Sport.PICKLEBALL, Sport.VOLLEYBALL -> "Sơn acrylic"
        null -> "Chưa có thông tin mặt sân"
    }
    return Court(id, name, sport, surface, sport != null, "Từ ${formatVndAmount(minOf(day, evening, weekend))}đ/giờ",
        available, players, "05:00 – 22:00", "30% giá trị booking", "15 phút",
        listOf(PriceRow("05:00 – 16:00", day, "THUONG"),
            PriceRow("16:00 – 22:00 (T2–T6)", evening, "THUONG"),
            PriceRow("Cuối tuần 16:00 – 22:00", weekend, "CUOI_TUAN")), maMon, tenMon)
}
