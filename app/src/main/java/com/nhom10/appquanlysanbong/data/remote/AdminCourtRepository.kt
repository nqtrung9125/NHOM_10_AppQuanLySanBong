package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Tag

internal class AdminCourt(
    val maSan: String, val maLoaiSan: String, val maMon: String, val tenSan: String, val diaChi: String?,
    val moTa: String?, val trangThaiVanHanh: String, val daCoLichSuDat: Boolean
)

internal class SaveCourt(val maMon: String, val maLoaiSan: String, val tenSan: String, val diaChi: String?, val moTa: String?)

private interface AdminCourtApi {
    @GET("api/admin/courts")
    suspend fun list(@Tag auth: AuthenticatedCall): Response<Envelope<ReceptionCourtList>>
    @GET("api/admin/courts/{id}")
    suspend fun detail(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<AdminCourt>>
    @POST("api/admin/courts")
    suspend fun create(@Tag auth: AuthenticatedCall, @Body request: SaveCourt): Response<Envelope<AdminCourt>>
    @PUT("api/admin/courts/{id}")
    suspend fun update(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Body request: SaveCourt): Response<Envelope<AdminCourt>>
}

internal object AdminCourtRepository {
    private val api by lazy { AuthRepository.retrofit.create(AdminCourtApi::class.java) }
    suspend fun list() = AuthRepository.call { api.list(AuthenticatedCall()) }
    suspend fun detail(id: String) = AuthRepository.call { api.detail(AuthenticatedCall(), id) }
    suspend fun save(id: String?, request: SaveCourt) = AuthRepository.call {
        if (id == null) api.create(AuthenticatedCall(), request)
        else api.update(AuthenticatedCall(), id, request)
    }
}
