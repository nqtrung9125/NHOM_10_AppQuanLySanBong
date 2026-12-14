package com.nhom10.appquanlysanbong.data.remote

import com.nhom10.appquanlysanbong.data.Court
import com.nhom10.appquanlysanbong.data.PriceRow
import com.nhom10.appquanlysanbong.data.Sport
import com.nhom10.appquanlysanbong.data.formatVndAmount
import com.nhom10.appquanlysanbong.data.session.SessionStore
import kotlin.math.roundToInt

internal object CustomerSocialRepository {
    private val api by lazy { AuthRepository.retrofit.create(CustomerSocialApi::class.java) }

    suspend fun getCourts(): AuthResult<List<Court>> {
        val res = AuthRepository.call { api.getCourts() }
        return when (res) {
            is AuthResult.Success -> AuthResult.Success(res.data?.map { it.toCourt() }, res.message)
            is AuthResult.Failure -> res
        }
    }

    suspend fun getCourt(id: String): AuthResult<Court> = when (val result = AuthRepository.call { api.getCourt(id) }) {
        is AuthResult.Success -> AuthResult.Success(result.data?.toCourt(), result.message)
        is AuthResult.Failure -> result
    }

    suspend fun getAvailability(courtId: String, date: String): AuthResult<CourtAvailabilityDto> =
        AuthRepository.call { api.getAvailability(courtId, date) }

    suspend fun getProfile(): AuthResult<CustomerProfileDto> =
        AuthRepository.call { api.getProfile(AuthenticatedCall()) }

    suspend fun updateProfile(
        hoTen: String?,
        email: String?,
        diaChi: String?,
        soCCCD: String?,
        trinhDo: String?
    ): AuthResult<CustomerProfileDto> =
        AuthRepository.call {
            api.updateProfile(
                AuthenticatedCall(),
                UpdateCustomerProfileRequestDto(hoTen, email, diaChi, soCCCD, trinhDo)
            )
        }

    suspend fun getMatches(
        mode: String? = null,
        sport: String? = null,
        todayOnly: Boolean = false
    ): AuthResult<List<OpenMatchItemDto>> =
        AuthRepository.call {
            val authTag = if (SessionStore.accessToken != null) AuthenticatedCall() else null
            api.getMatches(authTag, mode, sport, todayOnly)
        }

    suspend fun createMatch(
        maDatSan: String?,
        maSan: String?,
        loaiTran: String,
        soNguoiCanThem: Int,
        trinhDo: String,
        hienThiGanDay: Boolean
    ): AuthResult<OpenMatchItemDto> =
        AuthRepository.call {
            api.createMatch(
                AuthenticatedCall(),
                CreateOpenMatchRequestDto(maDatSan, maSan, loaiTran, soNguoiCanThem, trinhDo, hienThiGanDay)
            )
        }

    suspend fun joinMatch(matchId: String): AuthResult<OpenMatchItemDto> =
        AuthRepository.call { api.joinMatch(AuthenticatedCall(), matchId) }

    suspend fun getSplitBills(): AuthResult<List<SplitBillDto>> =
        AuthRepository.call { api.getSplitBills(AuthenticatedCall()) }

    suspend fun remindMember(billId: String, memberId: String): AuthResult<SplitBillDto> =
        AuthRepository.call { api.remindMember(AuthenticatedCall(), billId, memberId) }
}

internal fun CourtDetailDto.toCourt(): Court {
    val tiers = bangGia.map {
        PriceRow(it.label, it.donGiaGio.roundToInt(), it.loaiNgay)
    }
    val minPrice = tiers.minOfOrNull { it.hourlyRate }
    val priceDisplay = minPrice?.let { "Từ ${formatVndAmount(it)}đ/giờ" } ?: "Chưa có bảng giá"
    val openHours = if (bangGia.isNotEmpty()) {
        val minStart = bangGia.minOf { it.gioBatDau.take(5) }
        val maxEnd = bangGia.maxOf { it.gioKetThuc.take(5) }
        "$minStart – $maxEnd"
    } else "Chưa có khung giờ"

    return Court(
        id = maSan,
        name = tenSan,
        sport = Sport.fromCode(maMon),
        maMon = maMon,
        tenMon = tenMon,
        maLoaiSan = maLoaiSan,
        tenLoaiSan = tenLoaiSan,
        playersPerSide = soNguoiMoiBen,
        dimensions = kichThuoc,
        surface = moTa?.substringBefore("·")?.trim()?.ifBlank { tenLoaiSan } ?: tenLoaiSan,
        hasLight = moTa?.contains("đèn", ignoreCase = true) == true,
        priceFrom = priceDisplay,
        available = trangThaiVanHanh == "SAN_SANG",
        maxPlayers = soNguoiToiDa,
        openHours = openHours,
        deposit = "30% giá trị booking",
        depositDeadline = "15 phút",
        prices = tiers
    )
}
