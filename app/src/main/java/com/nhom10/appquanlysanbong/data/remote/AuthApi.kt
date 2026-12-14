package com.nhom10.appquanlysanbong.data.remote

import com.nhom10.appquanlysanbong.data.session.Actor
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Tag

internal class LoginRequest(val soDienThoai: String, val matKhau: String)
internal class RegisterRequest(
    val hoTen: String,
    val soDienThoai: String,
    val email: String?,
    val matKhau: String,
    val xacNhanMatKhau: String
)
internal class AuthenticatedCall(val token: String? = SessionStore.accessToken)
internal class ChangePasswordRequest(val matKhauCu: String, val matKhauMoi: String, val xacNhanMatKhau: String)
internal class Envelope<T>(val success: Boolean, val message: String?, val data: T?, val code: String?)
internal class RegisteredUser(val maTaiKhoan: String?, val maKH: String?)
internal class LoginData(val accessToken: String?, val tokenType: String?, val expiresIn: Int, val user: User?)
internal class User(
    val maTaiKhoan: String?,
    val hoTen: String?,
    val soDienThoai: String?,
    val vaiTro: String?,
    val trangThai: String?,
    val email: String?,
    val maHoSo: String?,
    val trangThaiVNeID: String?
) {
    fun toActor(): Actor? {
        val role = Role.fromDatabase(vaiTro) ?: return null
        if (trangThai != "HOAT_DONG" || maTaiKhoan.isNullOrBlank() || hoTen.isNullOrBlank()) return null
        return Actor(maTaiKhoan, hoTen, role, soDienThoai.orEmpty(), maHoSo, email, trangThaiVNeID)
    }
}

internal interface AuthApi {
    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): Response<Envelope<LoginData>>

    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterRequest): Response<Envelope<RegisteredUser>>

    @GET("api/auth/me")
    suspend fun me(@Tag authenticated: AuthenticatedCall): Response<Envelope<User>>

    @POST("api/auth/change-password")
    suspend fun changePassword(@Tag authenticated: AuthenticatedCall, @Body body: ChangePasswordRequest):
        Response<Envelope<Boolean>>
}
