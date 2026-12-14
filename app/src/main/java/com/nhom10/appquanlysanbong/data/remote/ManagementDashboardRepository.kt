package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Tag

internal class ManagementDashboard(
    val ngay: String,
    val ngayHienTai: String,
    val luotDat: Int,
    val thuChi: ManagementCashFlow,
    val hienTai: ManagementLiveTotals?,
    val lapDay: ManagementOccupancy
)

internal class ManagementCashFlow(
    val thuCoc: Long,
    val thuTatToan: Long,
    val chiHoanCoc: Long,
    val thuRong: Long,
    val tongThu: Long
)

internal class ManagementLiveTotals(
    val tongSan: Int,
    val dangSuDung: Int,
    val conTrong: Int,
    val coLich: Int,
    val baoTri: Int,
    val tamDong: Int,
    val choCoc: Int,
    val choHoanCoc: Int,
    val tinPassDangMo: Int
)

internal class ManagementOccupancy(val tyLe: Double?, val san: List<ManagementCourtOccupancy>)

internal class ManagementCourtOccupancy(val tenSan: String, val tyLe: Double?)

private interface ManagementDashboardApi {
    @GET("api/management/dashboard")
    suspend fun dashboard(
        @Tag authenticated: AuthenticatedCall,
        @Query("date") date: String?
    ): Response<Envelope<ManagementDashboard>>
}

internal object ManagementDashboardRepository {
    private val api by lazy { AuthRepository.retrofit.create(ManagementDashboardApi::class.java) }

    suspend fun dashboard(date: String?) =
        AuthRepository.call { api.dashboard(AuthenticatedCall(), date) }
}
