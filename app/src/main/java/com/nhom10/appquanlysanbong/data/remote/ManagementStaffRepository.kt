package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal class ManagementWeek(
    val homNay: String, val tuNgay: String, val denNgay: String, val tuanTruoc: String?,
    val tuanSau: String?, val cacNgay: List<String>, val phanCa: List<ManagementShift>
)

internal class ManagementShift(
    val maPhanCa: String, val maNV: String, val maCa: String, val hoTen: String,
    val ngayLamViec: String, val tenCa: String, val gioBatDau: String, val gioKetThuc: String,
    val quay: String, val thoiDiemCongBo: String?
)

internal class ManagementShiftDefinition(
    val maCa: String, val tenCa: String, val gioBatDau: String, val gioKetThuc: String
)

internal class ManagementReceptionist(val maNV: String, val hoTen: String)
internal class ManagementShiftOptions(val ca: List<ManagementShiftDefinition>, val nhanVien: List<ManagementReceptionist>)
internal class ManagementAssignShift(val ngayLamViec: String, val maNV: String, val maCa: String, val quay: String)
internal class ManagementPublishWeek(val ngay: String)
internal class ManagementSwapDecision(val dongY: Boolean)
internal class ManagementSwap(
    val maYeuCau: String, val caHienTai: ReceptionShiftSlot, val caDeXuat: ReceptionShiftSlot?,
    val nguoiGui: String?, val nhanVienDeXuat: String?, val nguoiDuyet: String?, val lyDo: String,
    val thoiDiemGui: String, val trangThai: String, val coTheDuyet: Boolean
)

private interface ManagementStaffApi {
    @GET("api/management/shifts")
    suspend fun week(@Tag auth: AuthenticatedCall, @Query("ngay") day: String?): Response<Envelope<ManagementWeek>>

    @GET("api/management/shifts/options")
    suspend fun options(@Tag auth: AuthenticatedCall): Response<Envelope<ManagementShiftOptions>>

    @POST("api/management/shifts")
    suspend fun assign(@Tag auth: AuthenticatedCall, @Body request: ManagementAssignShift): Response<Envelope<Boolean>>

    @PUT("api/management/shifts/{id}")
    suspend fun edit(@Tag auth: AuthenticatedCall, @Path("id") id: String,
                     @Body request: ManagementAssignShift): Response<Envelope<Boolean>>

    @POST("api/management/shifts/publish")
    suspend fun publish(@Tag auth: AuthenticatedCall, @Body request: ManagementPublishWeek): Response<Envelope<Boolean>>

    @GET("api/management/shift-swap-requests")
    suspend fun swaps(@Tag auth: AuthenticatedCall, @Query("trangThai") status: String?,
                      @Query("page") page: Int): Response<Envelope<ReceptionPage<ManagementSwap>>>

    @GET("api/management/shift-swap-requests/{id}")
    suspend fun swap(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<ManagementSwap>>

    @POST("api/management/shift-swap-requests/{id}/decision")
    suspend fun decide(@Tag auth: AuthenticatedCall, @Path("id") id: String,
                       @Body request: ManagementSwapDecision): Response<Envelope<Boolean>>
}

internal object ManagementStaffRepository {
    private val api by lazy { AuthRepository.retrofit.create(ManagementStaffApi::class.java) }

    suspend fun week(day: String?) = AuthRepository.call { api.week(AuthenticatedCall(), day) }
    suspend fun options() = AuthRepository.call { api.options(AuthenticatedCall()) }
    suspend fun assign(id: String?, request: ManagementAssignShift) = AuthRepository.call {
        val auth = AuthenticatedCall()
        if (id == null) api.assign(auth, request) else api.edit(auth, id, request)
    }
    suspend fun publish(day: String) = AuthRepository.call { api.publish(AuthenticatedCall(), ManagementPublishWeek(day)) }
    suspend fun swaps(status: String?, page: Int) = AuthRepository.call { api.swaps(AuthenticatedCall(), status, page) }
    suspend fun swap(id: String) = AuthRepository.call { api.swap(AuthenticatedCall(), id) }
    suspend fun decide(id: String, approve: Boolean) = AuthRepository.call {
        api.decide(AuthenticatedCall(), id, ManagementSwapDecision(approve))
    }
}
