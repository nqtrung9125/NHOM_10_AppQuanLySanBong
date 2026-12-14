package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal class CourtTypeItem(
    val maLoaiSan: String, val maMon: String, val tenMon: String, val tenLoaiSan: String,
    val soNguoiMoiBen: Int, val kichThuoc: String?, val soSan: Int, val soKhungGia: Int
)

internal class CourtTypeCourt(val maSan: String, val tenSan: String, val trangThaiVanHanh: String)
internal class CourtTypePrice(
    val maGia: String, val loaiNgay: String, val gioBatDau: String, val gioKetThuc: String,
    val donGiaGio: Long, val hieuLucTu: String, val hieuLucDen: String?
)

private class CreateCourtType(val maMon: String, val tenLoaiSan: String, val soNguoiMoiBen: Int, val kichThuoc: String?)
private class UpdateCourtType(val tenLoaiSan: String, val soNguoiMoiBen: Int, val kichThuoc: String?)

private interface CourtTypeApi {
    @GET("api/court-types")
    suspend fun catalog(@Query("maMon") sport: String?): Response<Envelope<List<CourtTypeItem>>>

    @GET("api/admin/court-types")
    suspend fun list(@Tag auth: AuthenticatedCall, @Query("q") query: String?, @Query("maMon") sport: String?,
                     @Query("page") page: Int): Response<Envelope<ReceptionPage<CourtTypeItem>>>

    @GET("api/admin/court-types/{id}")
    suspend fun detail(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<CourtTypeItem>>

    @GET("api/admin/court-types/{id}/courts")
    suspend fun courts(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<CourtTypeCourt>>>

    @GET("api/admin/court-types/{id}/prices")
    suspend fun prices(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<CourtTypePrice>>>

    @POST("api/admin/court-types")
    suspend fun create(@Tag auth: AuthenticatedCall, @Body request: CreateCourtType): Response<Envelope<CourtTypeItem>>

    @PUT("api/admin/court-types/{id}")
    suspend fun update(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Body request: UpdateCourtType):
        Response<Envelope<CourtTypeItem>>
}

internal object CourtTypeRepository {
    private val api by lazy { AuthRepository.retrofit.create(CourtTypeApi::class.java) }

    suspend fun catalog(sport: String? = null) = AuthRepository.call { api.catalog(sport) }
    suspend fun list(query: String?, sport: String?, page: Int) =
        AuthRepository.call { api.list(AuthenticatedCall(), query, sport, page) }
    suspend fun detail(id: String) = AuthRepository.call { api.detail(AuthenticatedCall(), id) }
    suspend fun courts(id: String, page: Int) = AuthRepository.call { api.courts(AuthenticatedCall(), id, page) }
    suspend fun prices(id: String, page: Int) = AuthRepository.call { api.prices(AuthenticatedCall(), id, page) }
    suspend fun create(sport: String, name: String, players: Int, size: String?) =
        AuthRepository.call { api.create(AuthenticatedCall(), CreateCourtType(sport, name, players, size)) }
    suspend fun update(id: String, name: String, players: Int, size: String?) =
        AuthRepository.call { api.update(AuthenticatedCall(), id, UpdateCourtType(name, players, size)) }
}
