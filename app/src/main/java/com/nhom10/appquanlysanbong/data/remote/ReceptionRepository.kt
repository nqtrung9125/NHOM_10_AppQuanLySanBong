package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal class ReceptionClock(
    val serverNow: Long,
    val utcOffsetMinutes: Int,
    val endingSoonMinutes: Int,
    val upcomingMinutes: Int
)

internal class ReceptionBooking(
    val maDatSan: String,
    val maSan: String,
    val tenSan: String,
    val maMon: String,
    val tenMon: String,
    val hoTen: String,
    val trangThai: String,
    val batDauDat: Long,
    val ketThucDat: Long,
    val hanGiuCho: Long?,
    val gioNhanSanThucTe: Long?,
    val gioTraSanThucTe: Long?
)

internal class ReceptionCourt(
    val maSan: String,
    val tenSan: String,
    val maMon: String,
    val tenMon: String,
    val trangThaiVanHanh: String,
    val trangThaiSuDung: String,
    val tinhTrangLich: String,
    val maLoaiSan: String,
    val tenLoaiSan: String,
    val soNguoiMoiBen: Int
)

internal data class ReceptionSport(val maMon: String, val tenMon: String)

internal class ReceptionTotals(
    val tongSoSan: Int,
    val dangSuDung: Int,
    val conTrong: Int,
    val sapHetGio: Int,
    val quaGio: Int,
    val sapNhanSan: Int,
    val baoTriTamDong: Int
)

internal class ReceptionDashboard(
    val clock: ReceptionClock,
    val totals: ReceptionTotals,
    val courts: List<ReceptionCourt>,
    val activeBookings: List<ReceptionBooking>,
    val upcomingBookings: List<ReceptionBooking>
)

internal class ReceptionSchedule(
    val clock: ReceptionClock,
    val ngay: String,
    val sports: List<ReceptionSport>,
    val bookings: List<ReceptionBooking>
)

private interface ReceptionApi {
    @GET("api/reception/dashboard")
    suspend fun dashboard(@Tag authenticated: AuthenticatedCall): Response<Envelope<ReceptionDashboard>>

    @GET("api/reception/booking-schedule")
    suspend fun schedule(
        @Tag authenticated: AuthenticatedCall,
        @Query("ngay") day: String?
    ): Response<Envelope<ReceptionSchedule>>

    @GET("api/reception/bookings")
    suspend fun bookings(
        @Tag authenticated: AuthenticatedCall,
        @Query("q") keyword: String?,
        @Query("ngay") day: String?,
        @Query("trangThai") status: String?,
        @Query("maKH") customerId: String?,
        @Query("page") page: Int
    ): Response<Envelope<ReceptionPage<ReceptionBookingMatch>>>

    @GET("api/reception/bookings/{id}")
    suspend fun booking(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ReceptionBookingDetail>>

    @GET("api/reception/customers")
    suspend fun customers(
        @Tag authenticated: AuthenticatedCall, @Query("q") keyword: String?, @Query("page") page: Int
    ): Response<Envelope<ReceptionPage<ReceptionCustomer>>>

    @GET("api/reception/customers/{id}")
    suspend fun customer(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ReceptionCustomer>>

    @GET("api/reception/bookings/{id}/payments")
    suspend fun payments(
        @Tag authenticated: AuthenticatedCall, @Path("id") id: String, @Query("page") page: Int
    ): Response<Envelope<ReceptionPage<ReceptionPayment>>>

    @GET("api/reception/court-status")
    suspend fun courts(@Tag authenticated: AuthenticatedCall): Response<Envelope<ReceptionCourtList>>

    @POST("api/reception/bookings/quote")
    suspend fun quote(@Tag authenticated: AuthenticatedCall, @Body request: ReceptionQuoteRequest):
        Response<Envelope<ReceptionHoldQuote>>

    @POST("api/reception/bookings/hold")
    suspend fun hold(@Tag authenticated: AuthenticatedCall, @Body request: ReceptionHoldRequest):
        Response<Envelope<ReceptionHoldStatus>>

    @POST("api/reception/bookings/{id}/deposit")
    suspend fun deposit(
        @Tag authenticated: AuthenticatedCall, @Path("id") id: String, @Body request: ReceptionDepositRequest
    ): Response<Envelope<ReceptionHoldStatus>>

    @POST("api/reception/bookings/{id}/cancel")
    suspend fun cancel(
        @Tag authenticated: AuthenticatedCall, @Path("id") id: String, @Body request: ReceptionCancelRequest
    ): Response<Envelope<ReceptionHoldStatus>>

    @GET("api/reception/bookings/{id}/payment-status")
    suspend fun paymentStatus(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ReceptionHoldStatus>>

    @POST("api/reception/bookings/{id}/check-in")
    suspend fun checkIn(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ReceptionBookingDetail>>

    @GET("api/reception/bookings/{id}/extension-options")
    suspend fun extensionOptions(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ReceptionExtensionOptions>>

    @POST("api/reception/bookings/{id}/extension-preview")
    suspend fun extensionPreview(
        @Tag authenticated: AuthenticatedCall, @Path("id") id: String, @Body request: ReceptionExtensionPreviewRequest
    ): Response<Envelope<ReceptionExtensionPreview>>

    @POST("api/reception/bookings/{id}/extend")
    suspend fun extend(
        @Tag authenticated: AuthenticatedCall, @Path("id") id: String, @Body request: ReceptionExtendRequest
    ): Response<Envelope<ReceptionBookingDetail>>

    @POST("api/reception/bookings/{id}/check-out")
    suspend fun checkOut(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ReceptionBookingDetail>>

    @GET("api/reception/services")
    suspend fun services(
        @Tag authenticated: AuthenticatedCall, @Query("q") keyword: String?, @Query("page") page: Int
    ): Response<Envelope<ReceptionPage<ReceptionServiceItem>>>

    @GET("api/reception/products")
    suspend fun products(
        @Tag authenticated: AuthenticatedCall, @Query("q") keyword: String?, @Query("maDV") group: String?,
        @Query("page") page: Int
    ): Response<Envelope<ReceptionProductCatalog>>

    @GET("api/reception/bookings/{id}/charges")
    suspend fun charges(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ReceptionCharges>>

    @POST("api/reception/bookings/{id}/services")
    suspend fun addService(@Tag authenticated: AuthenticatedCall, @Path("id") id: String,
        @Body request: ReceptionAddServiceRequest): Response<Envelope<ReceptionCharges>>

    @PUT("api/reception/bookings/{id}/services/{serviceId}")
    suspend fun setService(@Tag authenticated: AuthenticatedCall, @Path("id") id: String,
        @Path("serviceId") code: String, @Body request: ReceptionChargeQuantityRequest):
        Response<Envelope<ReceptionCharges>>

    @DELETE("api/reception/bookings/{id}/services/{serviceId}")
    suspend fun removeService(@Tag authenticated: AuthenticatedCall, @Path("id") id: String,
        @Path("serviceId") code: String, @Query("soLuongHienTai") current: Int): Response<Envelope<ReceptionCharges>>

    @POST("api/reception/bookings/{id}/products")
    suspend fun addProduct(@Tag authenticated: AuthenticatedCall, @Path("id") id: String,
        @Body request: ReceptionAddProductRequest): Response<Envelope<ReceptionCharges>>

    @PUT("api/reception/bookings/{id}/products/{productId}")
    suspend fun setProduct(@Tag authenticated: AuthenticatedCall, @Path("id") id: String,
        @Path("productId") code: String, @Body request: ReceptionChargeQuantityRequest):
        Response<Envelope<ReceptionCharges>>

    @DELETE("api/reception/bookings/{id}/products/{productId}")
    suspend fun removeProduct(@Tag authenticated: AuthenticatedCall, @Path("id") id: String,
        @Path("productId") code: String, @Query("soLuongHienTai") current: Int): Response<Envelope<ReceptionCharges>>

    @GET("api/reception/shifts/my")
    suspend fun myShifts(@Tag authenticated: AuthenticatedCall, @Query("ngay") day: String?):
        Response<Envelope<ReceptionShiftSchedule>>

    @GET("api/reception/shifts/today")
    suspend fun todayShifts(@Tag authenticated: AuthenticatedCall): Response<Envelope<ReceptionShiftSchedule>>

    @GET("api/reception/shifts/{id}/swap-options")
    suspend fun swapOptions(@Tag authenticated: AuthenticatedCall, @Path("id") id: String, @Query("page") page: Int):
        Response<Envelope<ReceptionSwapOptions>>

    @POST("api/reception/shift-swap-requests")
    suspend fun requestSwap(@Tag authenticated: AuthenticatedCall, @Body request: ReceptionSwapRequest):
        Response<Envelope<ReceptionSwapDetail>>

    @GET("api/reception/shift-swap-requests/my")
    suspend fun mySwaps(@Tag authenticated: AuthenticatedCall, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<ReceptionSwapDetail>>>

    @GET("api/reception/shift-swap-requests/{id}")
    suspend fun swapDetail(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ReceptionSwapDetail>>
}

internal object ReceptionRepository {
    private val api by lazy { AuthRepository.retrofit.create(ReceptionApi::class.java) }

    suspend fun dashboard() = AuthRepository.call { api.dashboard(AuthenticatedCall()) }

    suspend fun schedule(day: String?) = AuthRepository.call { api.schedule(AuthenticatedCall(), day) }

    suspend fun bookings(keyword: String?, day: String?, status: String?, customerId: String?, page: Int) =
        AuthRepository.call { api.bookings(AuthenticatedCall(), keyword, day, status, customerId, page) }

    suspend fun booking(id: String) = AuthRepository.call { api.booking(AuthenticatedCall(), id) }

    suspend fun customers(keyword: String?, page: Int) =
        AuthRepository.call { api.customers(AuthenticatedCall(), keyword, page) }

    suspend fun customer(id: String) = AuthRepository.call { api.customer(AuthenticatedCall(), id) }

    suspend fun payments(id: String, page: Int) = AuthRepository.call { api.payments(AuthenticatedCall(), id, page) }

    suspend fun courts() = AuthRepository.call { api.courts(AuthenticatedCall()) }

    suspend fun quote(request: ReceptionQuoteRequest) = AuthRepository.call { api.quote(AuthenticatedCall(), request) }

    suspend fun hold(request: ReceptionHoldRequest) = AuthRepository.call { api.hold(AuthenticatedCall(), request) }

    suspend fun deposit(id: String, request: ReceptionDepositRequest) =
        AuthRepository.call { api.deposit(AuthenticatedCall(), id, request) }

    suspend fun cancel(id: String, request: ReceptionCancelRequest) =
        AuthRepository.call { api.cancel(AuthenticatedCall(), id, request) }

    suspend fun paymentStatus(id: String) = AuthRepository.call { api.paymentStatus(AuthenticatedCall(), id) }

    suspend fun checkIn(id: String) = AuthRepository.call { api.checkIn(AuthenticatedCall(), id) }

    suspend fun extensionOptions(id: String) = AuthRepository.call { api.extensionOptions(AuthenticatedCall(), id) }

    suspend fun extensionPreview(id: String, end: String) =
        AuthRepository.call { api.extensionPreview(AuthenticatedCall(), id, ReceptionExtensionPreviewRequest(end)) }

    suspend fun extend(id: String, preview: ReceptionExtensionPreview) = AuthRepository.call {
        api.extend(AuthenticatedCall(), id, ReceptionExtendRequest(
            preview.ketThucCu, preview.ketThucMoi, preview.tienSanHienTai, preview.tienGiaHan
        ))
    }

    suspend fun checkOut(id: String) = AuthRepository.call { api.checkOut(AuthenticatedCall(), id) }

    suspend fun services(keyword: String?, page: Int) =
        AuthRepository.call { api.services(AuthenticatedCall(), keyword, page) }

    suspend fun products(keyword: String?, group: String?, page: Int) =
        AuthRepository.call { api.products(AuthenticatedCall(), keyword, group, page) }

    suspend fun charges(id: String) = AuthRepository.call { api.charges(AuthenticatedCall(), id) }

    suspend fun addService(id: String, code: String, quantity: Int, current: Int) =
        AuthRepository.call { api.addService(AuthenticatedCall(), id, ReceptionAddServiceRequest(code, quantity, current)) }

    suspend fun setService(id: String, code: String, quantity: Int, current: Int) =
        AuthRepository.call { api.setService(AuthenticatedCall(), id, code, ReceptionChargeQuantityRequest(quantity, current)) }

    suspend fun removeService(id: String, code: String, current: Int) =
        AuthRepository.call { api.removeService(AuthenticatedCall(), id, code, current) }

    suspend fun addProduct(id: String, code: String, quantity: Int, current: Int) =
        AuthRepository.call { api.addProduct(AuthenticatedCall(), id, ReceptionAddProductRequest(code, quantity, current)) }

    suspend fun setProduct(id: String, code: String, quantity: Int, current: Int) =
        AuthRepository.call { api.setProduct(AuthenticatedCall(), id, code, ReceptionChargeQuantityRequest(quantity, current)) }

    suspend fun removeProduct(id: String, code: String, current: Int) =
        AuthRepository.call { api.removeProduct(AuthenticatedCall(), id, code, current) }

    suspend fun myShifts(day: String?) = AuthRepository.call { api.myShifts(AuthenticatedCall(), day) }

    suspend fun todayShifts() = AuthRepository.call { api.todayShifts(AuthenticatedCall()) }

    suspend fun swapOptions(id: String, page: Int) =
        AuthRepository.call { api.swapOptions(AuthenticatedCall(), id, page) }

    suspend fun requestSwap(request: ReceptionSwapRequest) =
        AuthRepository.call { api.requestSwap(AuthenticatedCall(), request) }

    suspend fun mySwaps(page: Int) = AuthRepository.call { api.mySwaps(AuthenticatedCall(), page) }

    suspend fun swapDetail(id: String) = AuthRepository.call { api.swapDetail(AuthenticatedCall(), id) }
}
