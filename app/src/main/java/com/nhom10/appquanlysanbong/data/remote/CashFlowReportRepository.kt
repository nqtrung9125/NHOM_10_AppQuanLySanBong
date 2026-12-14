package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.QueryMap
import retrofit2.http.Tag
import java.math.BigDecimal

internal class CashFlowAmounts(
    val thuCoc: BigDecimal,
    val thuTatToan: BigDecimal,
    val chiHoanCoc: BigDecimal,
    val thuRong: BigDecimal,
    val tongThu: BigDecimal
)

internal class CashFlowPeriod(val fromDate: String, val toDate: String)
internal class CashFlowSummary(val ky: CashFlowPeriod, val coGiaoDich: Boolean, val thuChi: CashFlowAmounts)
internal class CashFlowPoint(val fromDate: String, val toDate: String, val thuChi: CashFlowAmounts)
internal class CashFlowGroup(val ma: String, val ten: String, val thuChi: CashFlowAmounts)
internal class CashFlowReport(
    val tongHop: CashFlowSummary,
    val theoThoiGian: List<CashFlowPoint>,
    val theoMon: List<CashFlowGroup>,
    val theoSan: List<CashFlowGroup>
)

private interface CashFlowReportApi {
    @GET("api/management/reports/cash-flow")
    suspend fun report(@Tag auth: AuthenticatedCall, @QueryMap filters: Map<String, String>):
        Response<Envelope<CashFlowReport>>
}

internal object CashFlowReportRepository {
    private val api by lazy { AuthRepository.retrofit.create(CashFlowReportApi::class.java) }

    suspend fun report(period: String, from: String?, through: String?, sport: String?, court: String?, groupBy: String) =
        AuthRepository.call {
            api.report(AuthenticatedCall(), buildMap {
                put("period", period)
                put("groupBy", groupBy)
                from?.let { put("fromDate", it) }
                through?.let { put("toDate", it) }
                sport?.let { put("sportId", it) }
                court?.let { put("courtId", it) }
            })
        }
}
