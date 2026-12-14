package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.QueryMap
import retrofit2.http.Tag

internal class AdminPrice(
    val maGia: String, val maLoaiSan: String, val maMon: String, val tenLoaiSan: String, val tenMon: String,
    val loaiNgay: String, val gioBatDau: String, val gioKetThuc: String, val donGiaGio: Long,
    val hieuLucTu: String, val hieuLucDen: String?, val trangThai: String, val homNay: String
)

internal class SavePrice(val maLoaiSan: String, val loaiNgay: String, val gioBatDau: String, val gioKetThuc: String,
                         val donGiaGio: Long, val hieuLucTu: String, val hieuLucDen: String?)
internal class PricePreview(val maSan: String, val ngay: String, val gioBatDau: String, val gioKetThuc: String)
internal class PriceQuote(val maSan: String, val tienSan: Long)
private class EndPrice(val hieuLucDen: String)
private class ReplacePrice(val maGia: String, val hieuLucTu: String, val donGiaGio: Long)

private interface AdminPriceApi {
    @GET("api/admin/prices")
    suspend fun list(@Tag auth: AuthenticatedCall, @QueryMap options: Map<String, String>): Response<Envelope<ReceptionPage<AdminPrice>>>

    @GET("api/admin/prices/{id}")
    suspend fun detail(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<AdminPrice>>

    @POST("api/admin/prices")
    suspend fun create(@Tag auth: AuthenticatedCall, @Body request: SavePrice): Response<Envelope<AdminPrice>>

    @PUT("api/admin/prices/{id}")
    suspend fun update(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Body request: SavePrice): Response<Envelope<AdminPrice>>

    @POST("api/admin/prices/{id}/end-effective-rate")
    suspend fun end(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Body request: EndPrice): Response<Envelope<AdminPrice>>

    @POST("api/admin/prices/replace-effective-rate")
    suspend fun replace(@Tag auth: AuthenticatedCall, @Body request: ReplacePrice): Response<Envelope<AdminPrice>>

    @POST("api/admin/prices/preview")
    suspend fun preview(@Tag auth: AuthenticatedCall, @Body request: PricePreview): Response<Envelope<PriceQuote>>
}

internal object AdminPriceRepository {
    private val api by lazy { AuthRepository.retrofit.create(AdminPriceApi::class.java) }

    suspend fun list(options: Map<String, String>) = AuthRepository.call { api.list(AuthenticatedCall(), options) }
    suspend fun detail(id: String) = AuthRepository.call { api.detail(AuthenticatedCall(), id) }
    suspend fun save(id: String?, request: SavePrice) = AuthRepository.call {
        if (id == null) api.create(AuthenticatedCall(), request) else api.update(AuthenticatedCall(), id, request)
    }
    suspend fun end(id: String, date: String) = AuthRepository.call { api.end(AuthenticatedCall(), id, EndPrice(date)) }
    suspend fun replace(id: String, date: String, amount: Long) =
        AuthRepository.call { api.replace(AuthenticatedCall(), ReplacePrice(id, date, amount)) }
    suspend fun preview(request: PricePreview) = AuthRepository.call { api.preview(AuthenticatedCall(), request) }
}
