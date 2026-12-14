package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Tag

internal class CustomerQuoteRequestDto(
    val maSan: String,
    val ngay: String,
    val gioBatDau: String,
    val gioKetThuc: String
)

internal class CustomerHoldRequestDto(
    val slot: CustomerQuoteRequestDto,
    val tienSanDaChot: Long,
    val tienCocYeuCau: Long
)

internal class CustomerDepositRequestDto(
    val soTien: Long,
    val phuongThuc: String?,
    val maThamChieu: String?
)

internal class CustomerCancelRequestDto(
    val lyDo: String?,
    val tenNganHang: String?,
    val soTaiKhoan: String?,
    val tenChuTaiKhoan: String?
)

internal class CustomerRescheduleRequestDto(
    val maDatSan: String,
    val ngayMoi: String,
    val gioBatDauMoi: String,
    val gioKetThucMoi: String
)

internal class CustomerPostPassRequestDto(
    val maDatSan: String,
    val giaPass: Long
)

internal class CustomerPassItemDto(
    val maTinPass: String,
    val maDatSan: String,
    val maKHDang: String,
    val giaPass: Long,
    val thoiDiemDang: String,
    val maSan: String,
    val tenSan: String,
    val maMon: String,
    val tenMon: String,
    val batDau: String,
    val ketThuc: String,
    val tienSan: Long,
    val tienCocYeuCau: Long
)

internal class CustomerBookingItemDto(
    val maDatSan: String,
    val maSan: String,
    val tenSan: String,
    val maMon: String,
    val tenMon: String,
    val batDau: String,
    val ketThuc: String,
    val tienSan: Long,
    val tienCocYeuCau: Long,
    val tienCocDaTra: Long,
    val trangThai: String,
    val thoiDiemTao: String,
    val hanGiuCho: String?,
    val canCancel: Boolean,
    val maTinPass: String? = null,
    val giaPass: Long? = null,
    val passRole: String? = null,
    val passCounterparty: String? = null,
    val trangThaiHoanCoc: String? = null,
    val tienHoanCoc: Long? = null
)

internal interface CustomerBookingApi {
    @POST("api/customer/bookings/quote")
    suspend fun quote(
        @Tag auth: AuthenticatedCall,
        @Body body: CustomerQuoteRequestDto
    ): Response<Envelope<ReceptionHoldQuote>>

    @POST("api/customer/bookings")
    suspend fun create(
        @Tag auth: AuthenticatedCall,
        @Body body: CustomerHoldRequestDto
    ): Response<Envelope<CustomerBookingItemDto>>

    @POST("api/customer/bookings/{id}/deposit")
    suspend fun deposit(
        @Tag auth: AuthenticatedCall,
        @Path("id") id: String,
        @Body body: CustomerDepositRequestDto
    ): Response<Envelope<CustomerBookingItemDto>>

    @POST("api/customer/bookings/{id}/cancel")
    suspend fun cancel(
        @Tag auth: AuthenticatedCall,
        @Path("id") id: String,
        @Body body: CustomerCancelRequestDto
    ): Response<Envelope<CustomerBookingItemDto>>

    @POST("api/customer/bookings/{id}/reschedule")
    suspend fun reschedule(
        @Tag auth: AuthenticatedCall,
        @Path("id") id: String,
        @Body body: CustomerRescheduleRequestDto
    ): Response<Envelope<CustomerBookingItemDto>>

    @GET("api/customer/pass-market")
    suspend fun passMarket(@Tag auth: AuthenticatedCall): Response<Envelope<List<CustomerPassItemDto>>>

    @POST("api/customer/pass-market")
    suspend fun postPass(
        @Tag auth: AuthenticatedCall,
        @Body body: CustomerPostPassRequestDto
    ): Response<Envelope<CustomerPassItemDto>>

    @POST("api/customer/pass-market/{passId}/withdraw")
    suspend fun withdrawPass(
        @Tag auth: AuthenticatedCall,
        @Path("passId") passId: String
    ): Response<Envelope<Boolean>>

    @POST("api/customer/pass-market/{passId}/accept")
    suspend fun acceptPass(
        @Tag auth: AuthenticatedCall,
        @Path("passId") passId: String
    ): Response<Envelope<CustomerBookingItemDto>>

    @GET("api/customer/bookings")
    suspend fun myBookings(@Tag auth: AuthenticatedCall): Response<Envelope<List<CustomerBookingItemDto>>>

    @GET("api/customer/bookings/{id}")
    suspend fun detail(
        @Tag auth: AuthenticatedCall,
        @Path("id") id: String
    ): Response<Envelope<CustomerBookingItemDto>>
}
