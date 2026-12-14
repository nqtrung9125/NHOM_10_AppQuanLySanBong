package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal class ReceptionCourtDetail(
    val clock: ReceptionClock,
    val court: ReceptionCourt,
    val ngay: String,
    val coTheDong: Boolean,
    val phieuChanDong: ReceptionPage<ReceptionBooking>,
    val lichDat: List<ReceptionBooking>
)

internal class ChangeCourtStatusRequest(val trangThaiHienTai: String, val trangThaiMoi: String, val lyDo: String)

private interface CourtOperationsApi {
    @GET("api/courts")
    suspend fun courts(@Tag authenticated: AuthenticatedCall, @Query("batDau") start: String?,
        @Query("ketThuc") end: String?): Response<Envelope<ReceptionCourtList>>

    @GET("api/reception/courts/{id}")
    suspend fun detail(@Tag authenticated: AuthenticatedCall, @Path("id") id: String, @Query("ngay") day: String?,
        @Query("page") page: Int): Response<Envelope<ReceptionCourtDetail>>

    @PATCH("api/reception/courts/{id}/operational-status")
    suspend fun change(@Tag authenticated: AuthenticatedCall, @Path("id") id: String,
        @Body request: ChangeCourtStatusRequest): Response<Envelope<ReceptionCourt>>
}

internal object CourtOperationsRepository {
    private val api by lazy { AuthRepository.retrofit.create(CourtOperationsApi::class.java) }
    suspend fun courts(start: String?, end: String?) =
        AuthRepository.call { api.courts(AuthenticatedCall(), start, end) }
    suspend fun detail(id: String, day: String?, page: Int) =
        AuthRepository.call { api.detail(AuthenticatedCall(), id, day, page) }
    suspend fun change(id: String, request: ChangeCourtStatusRequest) =
        AuthRepository.call { api.change(AuthenticatedCall(), id, request) }
}
