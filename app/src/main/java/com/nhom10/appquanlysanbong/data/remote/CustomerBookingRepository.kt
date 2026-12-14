package com.nhom10.appquanlysanbong.data.remote

import com.nhom10.appquanlysanbong.data.booking.Reservation
import com.nhom10.appquanlysanbong.data.booking.ReservationState
import com.nhom10.appquanlysanbong.data.session.SessionStore
import java.text.SimpleDateFormat
import java.util.Locale

internal object CustomerBookingRepository {
    private val api by lazy { AuthRepository.retrofit.create(CustomerBookingApi::class.java) }

    suspend fun quote(
        maSan: String, ngay: String, gioBatDau: String, gioKetThuc: String
    ): AuthResult<ReceptionHoldQuote> =
        AuthRepository.call {
            api.quote(AuthenticatedCall(), CustomerQuoteRequestDto(maSan, ngay, gioBatDau, gioKetThuc))
        }

    suspend fun createBooking(
        maSan: String, ngay: String, gioBatDau: String, gioKetThuc: String,
        tienSanDaChot: Long, tienCocYeuCau: Long
    ): AuthResult<CustomerBookingItemDto> =
        AuthRepository.call {
            api.create(
                AuthenticatedCall(),
                CustomerHoldRequestDto(
                    CustomerQuoteRequestDto(maSan, ngay, gioBatDau, gioKetThuc),
                    tienSanDaChot,
                    tienCocYeuCau
                )
            )
        }

    suspend fun payDeposit(
        bookingId: String,
        amount: Long,
        method: String? = "NGAN_HANG",
        referenceCode: String? = null
    ): AuthResult<CustomerBookingItemDto> =
        AuthRepository.call {
            api.deposit(
                AuthenticatedCall(),
                bookingId,
                CustomerDepositRequestDto(amount, method, referenceCode)
            )
        }

    suspend fun cancelBooking(
        bookingId: String,
        reason: String? = "Khách hủy lịch cá nhân",
        bankName: String? = null,
        accountNumber: String? = null,
        accountHolder: String? = null
    ): AuthResult<CustomerBookingItemDto> =
        AuthRepository.call {
            api.cancel(
                AuthenticatedCall(),
                bookingId,
                CustomerCancelRequestDto(reason, bankName, accountNumber, accountHolder)
            )
        }

    suspend fun rescheduleBooking(
        bookingId: String, newDay: String, newStart: String, newEnd: String
    ): AuthResult<CustomerBookingItemDto> =
        AuthRepository.call {
            api.reschedule(
                AuthenticatedCall(),
                bookingId,
                CustomerRescheduleRequestDto(bookingId, newDay, newStart, newEnd)
            )
        }

    suspend fun getPassMarket(): AuthResult<List<CustomerPassItemDto>> =
        AuthRepository.call { api.passMarket(AuthenticatedCall()) }

    suspend fun postPass(bookingId: String, passPrice: Long): AuthResult<CustomerPassItemDto> =
        AuthRepository.call { api.postPass(AuthenticatedCall(), CustomerPostPassRequestDto(bookingId, passPrice)) }

    suspend fun withdrawPass(passId: String): AuthResult<Boolean> =
        AuthRepository.call { api.withdrawPass(AuthenticatedCall(), passId) }

    suspend fun acceptPass(passId: String): AuthResult<CustomerBookingItemDto> =
        AuthRepository.call { api.acceptPass(AuthenticatedCall(), passId) }

    suspend fun myBookings(): AuthResult<List<CustomerBookingItemDto>> =
        AuthRepository.call { api.myBookings(AuthenticatedCall()) }

    suspend fun detail(id: String): AuthResult<CustomerBookingItemDto> =
        AuthRepository.call { api.detail(AuthenticatedCall(), id) }
}

internal fun CustomerBookingItemDto.toReservation(): Reservation {
    val day = batDau.take(10)
    val startHour = batDau.substringAfter('T').take(2).toIntOrNull() ?: 17
    val endHour = ketThuc.substringAfter('T').take(2).toIntOrNull() ?: (startHour + 1)
    val expires = hanGiuCho?.let {
        runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT)
            sdf.parse(it.take(19))?.time
        }.getOrNull()
    } ?: 0L

    var state = when (trangThai) {
        "CHO_COC" -> ReservationState.HELD
        "DA_COC", "DA_XAC_NHAN" -> ReservationState.PAID
        "DANG_SU_DUNG", "CHO_TAT_TOAN" -> ReservationState.CHECKED_IN
        "HOAN_TAT" -> ReservationState.COMPLETED
        "DANG_PASS" -> ReservationState.PASSING
        "DA_CHUYEN_NHUONG" -> ReservationState.TRANSFERRED
        "CHO_HOAN_COC" -> ReservationState.REFUND_REQUESTED
        "DA_HOAN_COC" -> ReservationState.REFUNDED
        "DA_HUY" -> when (trangThaiHoanCoc) {
            "CHO_XU_LY", "DA_DUYET", "TU_CHOI" -> ReservationState.REFUND_REQUESTED
            "THANH_CONG" -> ReservationState.REFUNDED
            else -> ReservationState.CANCELLED
        }
        "HET_HAN", "HET_HAN_GIU", "MAT_COC" -> ReservationState.EXPIRED
        else -> ReservationState.CANCELLED
    }

    if (state == ReservationState.HELD && expires > 0 && expires < System.currentTimeMillis()) {
        state = ReservationState.EXPIRED
    }

    val resolvedPassPrice = when (passRole) {
        "NHAN_CHUYEN_NHUONG" -> -1
        "PASS_HET_HAN" -> -2
        else -> (giaPass ?: 0L).toInt()
    }

    val resolvedContact = when (passRole) {
        "DANG_PASS" -> maTinPass ?: maDatSan
        "DA_CHUYEN_NHUONG", "NHAN_CHUYEN_NHUONG" -> passCounterparty ?: ""
        "PASS_HET_HAN" -> maTinPass ?: ""
        else -> SessionStore.current.name
    }

    return Reservation(
        id = maDatSan,
        ownerId = SessionStore.current.id,
        courtId = maSan,
        courtName = "$tenSan · $tenMon",
        day = day,
        start = startHour,
        end = endHour,
        total = tienSan.toInt(),
        state = state,
        expiresAt = expires,
        passPrice = resolvedPassPrice,
        contactName = resolvedContact,
        maMon = maMon,
        tenMon = tenMon,
        passId = maTinPass,
        requestedDeposit = tienCocYeuCau.toInt(),
        startTime = batDau.substring(11, 16),
        endTime = ketThuc.substring(11, 16),
        paidDeposit = tienCocDaTra.toInt(),
        refundStatus = trangThaiHoanCoc,
        refundAmount = tienHoanCoc?.toInt(),
        awaitingSettlement = trangThai == "CHO_TAT_TOAN"
    )
}

internal fun CustomerPassItemDto.toReservation(): Reservation {
    val day = batDau.take(10)
    val startHour = batDau.substringAfter('T').take(2).toIntOrNull() ?: 17
    val endHour = ketThuc.substringAfter('T').take(2).toIntOrNull() ?: (startHour + 1)

    return Reservation(
        id = maDatSan,
        ownerId = maKHDang,
        courtId = maSan,
        courtName = "$tenSan · $tenMon",
        day = day,
        start = startHour,
        end = endHour,
        total = tienSan.toInt(),
        state = ReservationState.PASSING,
        passPrice = giaPass.toInt(),
        contactName = maTinPass,
        maMon = maMon,
        tenMon = tenMon,
        passId = maTinPass,
        requestedDeposit = tienCocYeuCau.toInt(),
        startTime = batDau.substring(11, 16),
        endTime = ketThuc.substring(11, 16)
    )
}
