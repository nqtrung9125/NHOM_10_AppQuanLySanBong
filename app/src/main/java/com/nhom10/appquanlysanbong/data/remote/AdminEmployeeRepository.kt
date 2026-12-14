package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal class AdminEmployee(
    val maNV: String, val hoTen: String, val soDienThoai: String?, val email: String?, val chucVu: String,
    val trangThaiLamViec: String, val maTaiKhoan: String, val tenDangNhap: String, val soDienThoaiDangNhap: String?,
    val vaiTro: String, val trangThaiTaiKhoan: String
)

internal class AdminEmployeeRoleConditions(
    val nhanVien: AdminEmployee, val vaiTroMoi: String?, val lyDoKhongTheDoi: String?,
    val soCaDangTruc: Int, val soCaSapToiDaCongBo: Int, val soYeuCauDoiCaChoDuyet: Int
)

private class RoleChangeRequest(val vaiTroHienTai: String, val vaiTroMoi: String)

private interface AdminEmployeeApi {
    @GET("api/admin/employees")
    suspend fun employees(@Tag auth: AuthenticatedCall, @Query("q") keyword: String?,
                          @Query("vaiTro") role: String?, @Query("trangThaiLamViec") workStatus: String?,
                          @Query("page") page: Int): Response<Envelope<ReceptionPage<AdminEmployee>>>

    @GET("api/admin/employees/{id}/role-change-conditions")
    suspend fun conditions(@Tag auth: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<AdminEmployeeRoleConditions>>

    @PATCH("api/admin/employees/{id}/role")
    suspend fun changeRole(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Body request: RoleChangeRequest):
        Response<Envelope<AdminEmployee>>
}

internal object AdminEmployeeRepository {
    private val api by lazy { AuthRepository.retrofit.create(AdminEmployeeApi::class.java) }

    suspend fun employees(keyword: String?, role: String?, workStatus: String?, page: Int) =
        AuthRepository.call { api.employees(AuthenticatedCall(), keyword, role, workStatus, page) }

    suspend fun conditions(id: String) =
        AuthRepository.call { api.conditions(AuthenticatedCall(), id) }

    suspend fun changeRole(id: String, expected: String, next: String) =
        AuthRepository.call { api.changeRole(AuthenticatedCall(), id, RoleChangeRequest(expected, next)) }
}
