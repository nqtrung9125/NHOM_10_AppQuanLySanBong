package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.QueryMap
import retrofit2.http.Tag

internal class ManagementRefundItem(
    val maThanhToan: String,
    val maDatSan: String,
    val maHoaDon: String,
    val hoTen: String,
    val tenSan: String,
    val batDauDat: String,
    val ketThucDat: String,
    val thoiDiemHuy: String?,
    val lyDoHuy: String?,
    val thoiDiem: String,
    val tienCocDaThu: Long,
    val soTienDeNghi: Long?,
    val soTienDuyet: Long?,
    val trangThai: String,
    val maNVDuyet: String?,
    val tenNVDuyet: String?
)

internal class ManagementRefundDetail(
    val yeuCau: ManagementRefundItem,
    val maThanhToanGoc: String,
    val lyDo: String,
    val tenNganHang: String,
    val soTaiKhoan: String,
    val tenChuTaiKhoan: String,
    val soTienCoTheHoan: Long,
    val duDieuKien: Boolean,
    val coThongTinNhanTien: Boolean,
    val maThamChieu: String?,
    val thoiDiemHoanTat: String?
)

private class ApproveRefundRequest(val soTienDuyet: Long)
private class ConfirmRefundRequest(val soTien: Long, val maThamChieu: String, val daHoanTien: Boolean)

private interface ManagementRefundApi {
    @GET("api/management/refunds")
    suspend fun list(@Tag auth: AuthenticatedCall, @QueryMap filters: Map<String, String>):
        Response<Envelope<ReceptionPage<ManagementRefundItem>>>

    @GET("api/management/refunds/{id}")
    suspend fun detail(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<ManagementRefundDetail>>

    @POST("api/management/refunds/{id}/approve")
    suspend fun approve(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Body request: ApproveRefundRequest):
        Response<Envelope<ManagementRefundDetail>>

    @POST("api/management/refunds/{id}/reject")
    suspend fun reject(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<ManagementRefundDetail>>

    @POST("api/management/refunds/{id}/confirm-payment")
    suspend fun confirm(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Body request: ConfirmRefundRequest):
        Response<Envelope<ManagementRefundDetail>>
}

internal object ManagementRefundRepository {
    private val api by lazy { AuthRepository.retrofit.create(ManagementRefundApi::class.java) }

    suspend fun list(keyword: String, status: String?, from: String?, through: String?, page: Int):
        AuthResult<ReceptionPage<ManagementRefundItem>> {
        val filters = buildMap {
            put("page", page.toString())
            keyword.trim().takeIf(String::isNotEmpty)?.let { put("q", it) }
            status?.let { put("trangThai", it) }
            from?.let { put("tuNgay", it) }
            through?.let { put("denNgay", it) }
        }
        return AuthRepository.call { api.list(AuthenticatedCall(), filters) }
    }

    suspend fun detail(id: String) = AuthRepository.call { api.detail(AuthenticatedCall(), id) }
    suspend fun approve(id: String, amount: Long) =
        AuthRepository.call { api.approve(AuthenticatedCall(), id, ApproveRefundRequest(amount)) }

    suspend fun reject(id: String) = AuthRepository.call { api.reject(AuthenticatedCall(), id) }
    suspend fun confirm(id: String, amount: Long, reference: String) =
        AuthRepository.call { api.confirm(AuthenticatedCall(), id, ConfirmRefundRequest(amount, reference, true)) }
}
