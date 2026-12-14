package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal class NotificationItem(
    val maThongBao: String, val noiDung: String, val thoiDiemGui: String, val thoiDiemDoc: String?,
    val loaiSuKien: String?, val maDoiTuong: String?
)

private interface NotificationApi {
    @GET("api/notifications")
    suspend fun list(@Tag auth: AuthenticatedCall, @Query("unread") unread: Boolean, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<NotificationItem>>>

    @GET("api/notifications/unread-count")
    suspend fun unreadCount(@Tag auth: AuthenticatedCall): Response<Envelope<Int>>

    @PATCH("api/notifications/{id}/read")
    suspend fun read(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<Boolean>>

    @PATCH("api/notifications/read-all")
    suspend fun readAll(@Tag auth: AuthenticatedCall): Response<Envelope<Boolean>>
}

internal object NotificationRepository {
    private val api by lazy { AuthRepository.retrofit.create(NotificationApi::class.java) }

    suspend fun list(unread: Boolean, page: Int) = AuthRepository.call { api.list(AuthenticatedCall(), unread, page) }
    suspend fun unreadCount() = AuthRepository.call { api.unreadCount(AuthenticatedCall()) }
    suspend fun read(id: String) = AuthRepository.call { api.read(AuthenticatedCall(), id) }
    suspend fun readAll() = AuthRepository.call { api.readAll(AuthenticatedCall()) }
}
