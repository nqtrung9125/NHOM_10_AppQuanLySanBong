package com.nhom10.appquanlysanbong.data.remote

import com.nhom10.appquanlysanbong.data.session.SessionStore
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Tag

internal class EmployeeProfile(
    val maNV: String, val hoTen: String, val soDienThoai: String?, val email: String?, val diaChi: String?,
    val vaiTro: String, val chucVu: String, val ngayVaoLam: String?, val trangThaiLamViec: String,
    val caDangTruc: ReceptionShiftSlot?
)

internal class EmployeeContactRequest(val email: String, val diaChi: String)

private interface EmployeeProfileApi {
    @GET("api/employees/me")
    suspend fun profile(@Tag authenticated: AuthenticatedCall): Response<Envelope<EmployeeProfile>>

    @PUT("api/employees/me")
    suspend fun contact(@Tag authenticated: AuthenticatedCall, @Body request: EmployeeContactRequest):
        Response<Envelope<EmployeeProfile>>
}

internal object EmployeeProfileRepository {
    private val api by lazy { AuthRepository.retrofit.create(EmployeeProfileApi::class.java) }

    suspend fun profile() = AuthRepository.call { api.profile(AuthenticatedCall()) }

    suspend fun update(request: EmployeeContactRequest): AuthResult<EmployeeProfile> {
        val token = SessionStore.accessToken ?: return AuthResult.Failure("UNAUTHORIZED", "Phiên đã hết hạn.")
        val actor = SessionStore.current
        val result = AuthRepository.call { api.contact(AuthenticatedCall(token), request) }
        if (result is AuthResult.Success) result.data?.let { profile ->
            if (profile.vaiTro == actor.role.databaseValue) {
                SessionStore.refresh(
                    token,
                    actor.copy(name = profile.hoTen, email = profile.email, profileId = profile.maNV, address = profile.diaChi),
                    expectedActor = actor
                )
            }
        }
        return result
    }
}
