package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal class AdminAccountItem(
    val maTaiKhoan: String, val hoTen: String?, val tenDangNhap: String, val soDienThoaiDangNhap: String?,
    val email: String?, val vaiTro: String, val trangThai: String
)

internal class AdminCustomerProfile(
    val maKH: String, val hoTen: String, val soDienThoai: String, val email: String?,
    val diaChi: String?, val trangThaiVNeID: String?
)

internal class AdminEmployeeProfile(
    val maNV: String, val hoTen: String, val soDienThoai: String?, val email: String?, val diaChi: String?,
    val chucVu: String, val ngayVaoLam: String?, val trangThaiLamViec: String
)

internal class AdminAccountDetail(
    val taiKhoan: AdminAccountItem, val khachHang: AdminCustomerProfile?, val nhanVien: AdminEmployeeProfile?
)

internal class AdminAccountSummary(val tong: Int, val choDuyet: Int, val hoatDong: Int, val tuChoi: Int, val khoa: Int)
private class AdminAccountStatusRequest(val trangThaiHienTai: String, val trangThaiMoi: String)

private interface AdminAccountApi {
    @GET("api/admin/accounts")
    suspend fun accounts(@Tag auth: AuthenticatedCall, @Query("q") keyword: String?,
                         @Query("vaiTro") role: String?, @Query("trangThai") status: String?,
                         @Query("page") page: Int): Response<Envelope<ReceptionPage<AdminAccountItem>>>

    @GET("api/admin/accounts/summary")
    suspend fun summary(@Tag auth: AuthenticatedCall): Response<Envelope<AdminAccountSummary>>

    @GET("api/admin/accounts/{id}")
    suspend fun detail(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<AdminAccountDetail>>

    @PATCH("api/admin/accounts/{id}/status")
    suspend fun setStatus(@Tag auth: AuthenticatedCall, @Path("id") id: String,
                          @Body request: AdminAccountStatusRequest): Response<Envelope<AdminAccountDetail>>
}

internal object AdminAccountRepository {
    private val api by lazy { AuthRepository.retrofit.create(AdminAccountApi::class.java) }

    suspend fun accounts(keyword: String?, role: String?, status: String?, page: Int) =
        AuthRepository.call { api.accounts(AuthenticatedCall(), keyword, role, status, page) }

    suspend fun summary() = AuthRepository.call { api.summary(AuthenticatedCall()) }

    suspend fun detail(id: String) = AuthRepository.call { api.detail(AuthenticatedCall(), id) }

    suspend fun setStatus(id: String, expected: String, next: String) =
        AuthRepository.call { api.setStatus(AuthenticatedCall(), id, AdminAccountStatusRequest(expected, next)) }
}
