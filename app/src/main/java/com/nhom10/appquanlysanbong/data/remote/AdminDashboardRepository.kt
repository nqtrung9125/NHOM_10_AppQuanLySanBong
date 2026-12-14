package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Tag

internal class AdminDashboard(
    val taiKhoan: Int, val khach: Int, val leTan: Int, val quanLy: Int, val quanTri: Int,
    val hoatDong: Int, val choDuyet: Int, val khoa: Int, val tuChoi: Int,
    val monTheThao: Int, val loaiSan: Int, val san: Int, val sanSang: Int, val baoTri: Int,
    val tamDong: Int, val giaDangHieuLuc: Int, val giaSapApDung: Int, val giaHetHieuLuc: Int
)

private interface AdminDashboardApi {
    @GET("api/admin/dashboard")
    suspend fun dashboard(@Tag auth: AuthenticatedCall): Response<Envelope<AdminDashboard>>
}

internal object AdminDashboardRepository {
    private val api by lazy { AuthRepository.retrofit.create(AdminDashboardApi::class.java) }
    suspend fun dashboard() = AuthRepository.call { api.dashboard(AuthenticatedCall()) }
}
