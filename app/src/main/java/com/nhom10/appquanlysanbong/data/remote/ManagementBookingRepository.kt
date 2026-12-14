package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Tag

internal class ManagementBookingList(val ngay: String?, val phieu: ReceptionPage<ManagementBookingMatch>)

internal class ManagementBookingMatch(val booking: ReceptionBookingMatch, val dangPass: Boolean)

internal class ManagementBookingDetail(
    val booking: ReceptionBookingMatch,
    val customer: ReceptionCustomer,
    val maMon: String,
    val maLoaiSan: String,
    val tenLoaiSan: String,
    val hanGiuCho: String?,
    val gioNhanSanThucTe: String?,
    val gioTraSanThucTe: String?,
    val nhanVienLap: ReceptionEmployee?,
    val nhanVienNhanSan: ReceptionEmployee?,
    val thoiDiemHuy: String?,
    val lyDoHuy: String?,
    val tienSanDaChot: Long,
    val tienCocYeuCau: Long,
    val tienCocDaThu: Long,
    val tienDaTatToan: Long,
    val tienCocDaHoan: Long,
    val conPhaiThu: Long,
    val invoice: ReceptionInvoice?,
    val dangPass: Boolean,
    val lichSuPass: List<ManagementPassEvent>
)

internal class ManagementPassEvent(
    val maTinPass: String,
    val trangThai: String,
    val maKHDang: String,
    val tenNguoiDang: String,
    val maKHNhan: String?,
    val tenNguoiNhan: String?,
    val giaPass: Long,
    val thoiDiemDang: String,
    val thoiDiemDong: String?
)

internal class ManagementBookingInvoice(val invoice: ReceptionInvoice, val lines: List<InvoiceLine>)

private interface ManagementBookingApi {
    @GET("api/management/bookings")
    suspend fun bookings(@Tag auth: AuthenticatedCall, @QueryMap filters: Map<String, String>):
        Response<Envelope<ManagementBookingList>>

    @GET("api/management/booking-schedule")
    suspend fun schedule(@Tag auth: AuthenticatedCall, @QueryMap filters: Map<String, String>):
        Response<Envelope<ManagementBookingList>>

    @GET("api/management/bookings/{id}")
    suspend fun booking(@Tag auth: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ManagementBookingDetail>>

    @GET("api/management/bookings/{id}/payments")
    suspend fun payments(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<ReceptionPayment>>>

    @GET("api/management/bookings/{id}/invoice")
    suspend fun invoice(@Tag auth: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ManagementBookingInvoice>>
}

internal object ManagementBookingRepository {
    private val api by lazy { AuthRepository.retrofit.create(ManagementBookingApi::class.java) }

    suspend fun bookings(schedule: Boolean, keyword: String, day: String?, sport: String?, court: String?,
                         status: String?, openPassOnly: Boolean, page: Int): AuthResult<ManagementBookingList> {
        val filters = buildMap {
            put("page", page.toString())
            keyword.trim().takeIf(String::isNotEmpty)?.let { put("q", it) }
            day?.let { put("ngay", it) }
            sport?.let { put("maMon", it) }
            court?.let { put("maSan", it) }
            status?.let { put("trangThai", it) }
            if (openPassOnly) put("dangPass", "true")
        }
        return AuthRepository.call {
            val auth = AuthenticatedCall()
            if (schedule) api.schedule(auth, filters) else api.bookings(auth, filters)
        }
    }

    suspend fun booking(id: String) = AuthRepository.call { api.booking(AuthenticatedCall(), id) }
    suspend fun payments(id: String, page: Int) = AuthRepository.call { api.payments(AuthenticatedCall(), id, page) }
    suspend fun invoice(id: String) = AuthRepository.call { api.invoice(AuthenticatedCall(), id) }
}
