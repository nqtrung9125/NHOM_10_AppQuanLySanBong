package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal class AdminSport(val maMon: String, val tenMon: String, val soLoaiSan: Int, val soSan: Int)
private class CreateSport(val maMon: String, val tenMon: String)
private class RenameSport(val tenMon: String)

private interface SportsApi {
    @GET("api/sports")
    suspend fun sports(): Response<Envelope<List<ReceptionSport>>>

    @GET("api/admin/sports")
    suspend fun list(@Tag auth: AuthenticatedCall, @Query("q") keyword: String?, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<AdminSport>>>

    @GET("api/admin/sports/{id}")
    suspend fun detail(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<AdminSport>>

    @POST("api/admin/sports")
    suspend fun create(@Tag auth: AuthenticatedCall, @Body request: CreateSport): Response<Envelope<AdminSport>>

    @PUT("api/admin/sports/{id}")
    suspend fun rename(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Body request: RenameSport):
        Response<Envelope<AdminSport>>
}

internal object SportCatalogRepository {
    private val api by lazy { AuthRepository.retrofit.create(SportsApi::class.java) }

    suspend fun sports() = AuthRepository.call { api.sports() }
    suspend fun list(keyword: String?, page: Int) = AuthRepository.call { api.list(AuthenticatedCall(), keyword, page) }
    suspend fun detail(id: String) = AuthRepository.call { api.detail(AuthenticatedCall(), id) }
    suspend fun save(id: String?, code: String, name: String) = AuthRepository.call {
        if (id == null) api.create(AuthenticatedCall(), CreateSport(code, name))
        else api.rename(AuthenticatedCall(), id, RenameSport(name))
    }
}
