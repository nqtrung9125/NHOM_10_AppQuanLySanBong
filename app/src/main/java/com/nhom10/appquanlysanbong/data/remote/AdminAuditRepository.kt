package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.QueryMap
import retrofit2.http.Tag

internal class AdminAuditEntry(
    val maNhatKy: String,
    val maTaiKhoan: String,
    val nguoiThucHien: String,
    val tenDangNhap: String,
    val vaiTroHienTai: String,
    val hanhDong: String,
    val doiTuong: String,
    val loaiDoiTuong: String?,
    val noiDung: String,
    val thoiDiem: String
)

internal class AdminAuditTarget(val type: String, val id: String)
internal class AdminAuditDetail(val log: AdminAuditEntry, val target: AdminAuditTarget?)
internal class AdminAuditFilters(val actions: List<String>, val objectTypes: List<String>)

private interface AdminAuditApi {
    @GET("api/admin/audit-logs")
    suspend fun list(
        @Tag auth: AuthenticatedCall, @QueryMap filters: Map<String, String>
    ): Response<Envelope<ReceptionPage<AdminAuditEntry>>>

    @GET("api/admin/audit-logs/actions")
    suspend fun actions(@Tag auth: AuthenticatedCall): Response<Envelope<AdminAuditFilters>>

    @GET("api/admin/audit-logs/{id}")
    suspend fun detail(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<AdminAuditDetail>>
}

internal object AdminAuditRepository {
    private val api by lazy { AuthRepository.retrofit.create(AdminAuditApi::class.java) }

    suspend fun list(filters: Map<String, String>) = AuthRepository.call { api.list(AuthenticatedCall(), filters) }
    suspend fun filters() = AuthRepository.call { api.actions(AuthenticatedCall()) }
    suspend fun detail(id: String) = AuthRepository.call { api.detail(AuthenticatedCall(), id) }
}
