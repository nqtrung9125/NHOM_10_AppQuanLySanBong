package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal class MatchRequestItem(
    val maYeuCau: String, val hoTen: String, val maMon: String, val tenMon: String,
    val batDauRanh: String, val ketThucRanh: String, val trinhDo: Int, val soNguoi: Int,
    val ghiChu: String?, val ngayTao: String, val trangThai: String, val daHetGio: Boolean
)

internal class MatchProposalItem(
    val maDeXuat: String, val maYeuCauA: String, val maYeuCauB: String, val hoTenA: String, val hoTenB: String,
    val tenMon: String, val maSan: String, val tenSan: String, val batDau: String, val ketThuc: String,
    val ngayTao: String, val ghiChu: String?, val dongYA: Boolean?, val dongYB: Boolean?,
    val phanHoiLucA: String?, val phanHoiLucB: String?, val trangThai: String, val trangThaiHienThi: String,
    val maDatSan: String?, val hanGiuCho: String?, val tienSanDaChot: Long?, val tienCocYeuCau: Long?,
    val tienSanDuKien: Long?, val tienCocDuKien: Long?,
    val benCuaToi: String?
)

internal class MatchCourtQuote(val maSan: String, val tenSan: String, val sucChua: Int, val tienSan: Long, val tienCoc: Long)

internal class CreateMatchRequest(
    val maMon: String, val batDauRanh: String, val ketThucRanh: String,
    val trinhDo: Int, val soNguoi: Int, val ghiChu: String?
)

internal class CreateMatchProposal(
    val maYeuCauA: String, val maYeuCauB: String, val maSan: String, val batDau: String, val ketThuc: String,
    val tienSan: Long, val tienCoc: Long, val ghiChu: String?
)

private class MatchResponse(val dongY: Boolean)

private interface MatchmakingApi {
    @GET("api/reception/match-requests")
    suspend fun requests(@Tag auth: AuthenticatedCall, @Query("q") q: String?, @Query("maMon") sport: String?,
        @Query("ngay") day: String?, @Query("page") page: Int): Response<Envelope<ReceptionPage<MatchRequestItem>>>

    @GET("api/reception/match-requests/{id}")
    suspend fun request(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<MatchRequestItem>>

    @GET("api/reception/match-requests/{id}/compatible")
    suspend fun compatible(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<MatchRequestItem>>>

    @GET("api/reception/match-requests/{id}/available-courts")
    suspend fun courts(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Query("partnerId") partner: String,
        @Query("batDau") start: String, @Query("ketThuc") end: String): Response<Envelope<List<MatchCourtQuote>>>

    @POST("api/reception/match-proposals")
    suspend fun propose(@Tag auth: AuthenticatedCall, @Body request: CreateMatchProposal): Response<Envelope<MatchProposalItem>>

    @GET("api/reception/match-proposals")
    suspend fun proposals(@Tag auth: AuthenticatedCall, @Query("page") page: Int): Response<Envelope<ReceptionPage<MatchProposalItem>>>

    @GET("api/reception/match-proposals/{id}")
    suspend fun proposal(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<MatchProposalItem>>

    @POST("api/reception/match-proposals/{id}/cancel")
    suspend fun cancel(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<MatchProposalItem>>

    @GET("api/customer/match-requests")
    suspend fun myRequests(@Tag auth: AuthenticatedCall, @Query("page") page: Int): Response<Envelope<ReceptionPage<MatchRequestItem>>>

    @POST("api/customer/match-requests")
    suspend fun create(@Tag auth: AuthenticatedCall, @Body request: CreateMatchRequest): Response<Envelope<MatchRequestItem>>

    @POST("api/customer/match-requests/{id}/withdraw")
    suspend fun withdraw(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<MatchRequestItem>>

    @GET("api/customer/match-proposals")
    suspend fun myProposals(@Tag auth: AuthenticatedCall, @Query("page") page: Int): Response<Envelope<ReceptionPage<MatchProposalItem>>>

    @GET("api/customer/match-proposals/count")
    suspend fun confirmedCount(@Tag auth: AuthenticatedCall): Response<Envelope<Int>>

    @POST("api/customer/match-proposals/{id}/respond")
    suspend fun respond(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Body response: MatchResponse):
        Response<Envelope<MatchProposalItem>>
}

internal object MatchmakingApiRepository {
    private val api by lazy { AuthRepository.retrofit.create(MatchmakingApi::class.java) }

    suspend fun sports() = SportCatalogRepository.sports()
    suspend fun requests(q: String?, sport: String?, day: String?, page: Int) =
        AuthRepository.call { api.requests(AuthenticatedCall(), q, sport, day, page) }
    suspend fun request(id: String) = AuthRepository.call { api.request(AuthenticatedCall(), id) }
    suspend fun compatible(id: String, page: Int) = AuthRepository.call { api.compatible(AuthenticatedCall(), id, page) }
    suspend fun courts(id: String, partner: String, start: String, end: String) =
        AuthRepository.call { api.courts(AuthenticatedCall(), id, partner, start, end) }
    suspend fun propose(request: CreateMatchProposal) = AuthRepository.call { api.propose(AuthenticatedCall(), request) }
    suspend fun proposals(page: Int) = AuthRepository.call { api.proposals(AuthenticatedCall(), page) }
    suspend fun proposal(id: String) = AuthRepository.call { api.proposal(AuthenticatedCall(), id) }
    suspend fun cancel(id: String) = AuthRepository.call { api.cancel(AuthenticatedCall(), id) }
    suspend fun myRequests(page: Int) = AuthRepository.call { api.myRequests(AuthenticatedCall(), page) }
    suspend fun create(request: CreateMatchRequest) = AuthRepository.call { api.create(AuthenticatedCall(), request) }
    suspend fun withdraw(id: String) = AuthRepository.call { api.withdraw(AuthenticatedCall(), id) }
    suspend fun myProposals(page: Int) = AuthRepository.call { api.myProposals(AuthenticatedCall(), page) }
    suspend fun confirmedCount() = AuthRepository.call { api.confirmedCount(AuthenticatedCall()) }
    suspend fun respond(id: String, accept: Boolean) =
        AuthRepository.call { api.respond(AuthenticatedCall(), id, MatchResponse(accept)) }
}
