package com.nhom10.appquanlysanbong.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.nhom10.appquanlysanbong.BuildConfig
import com.nhom10.appquanlysanbong.data.session.SessionStore
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

internal sealed interface AuthResult<out T> {
    data class Success<T>(val data: T?, val message: String?) : AuthResult<T>
    data class Failure(val code: String?, val message: String, val retryAfter: Int? = null) : AuthResult<Nothing>
}

internal object AuthRepository {
    private val gson = Gson()
    internal val retrofit by lazy {
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                val token = request.tag(AuthenticatedCall::class.java)?.token?.takeIf { it == SessionStore.accessToken }
                if (token == null) chain.proceed(request)
                else {
                    val response = chain.proceed(request.newBuilder().header("Authorization", "Bearer $token").build())
                    if (response.code == 401) SessionStore.invalidate(token)
                    response
                }
            }.build()
        Retrofit.Builder().baseUrl(BuildConfig.API_BASE_URL)
            .client(client).addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }
    private val api by lazy { retrofit.create(AuthApi::class.java) }

    suspend fun login(request: LoginRequest): AuthResult<LoginData> = call { api.login(request) }
    suspend fun register(request: RegisterRequest): AuthResult<RegisteredUser> = call { api.register(request) }

    suspend fun refreshAccount() {
        val token = SessionStore.accessToken ?: return
        val previous = SessionStore.current
        val result = call { api.me(AuthenticatedCall(token)) }
        if (result is AuthResult.Success) {
            result.data?.toActor()?.let { SessionStore.refresh(token, it, expectedActor = previous) }
        }
    }

    suspend fun changePassword(token: String, request: ChangePasswordRequest) =
        call { api.changePassword(AuthenticatedCall(token), request) }

    fun invalidResponse() = AuthResult.Failure("INVALID_RESPONSE", "Phản hồi máy chủ không hợp lệ.")

    internal suspend fun <T> call(request: suspend () -> Response<Envelope<T>>): AuthResult<T> {
        if (BuildConfig.API_BASE_URL.isBlank())
            return AuthResult.Failure("MISSING_URL", "Chưa cấu hình địa chỉ máy chủ.")
        return try {
            val response = request()
            val body = response.body()
            if (response.isSuccessful && body?.success == true) AuthResult.Success(body.data, body.message)
            else {
                val error = response.errorBody()?.use {
                    runCatching { gson.fromJson(it.charStream(), Envelope::class.java) }.getOrNull()
                } ?: body
                AuthResult.Failure(error?.code, error?.message?.takeIf(String::isNotBlank)
                    ?: "Máy chủ không thể xử lý yêu cầu (${response.code()}).",
                    response.headers()["Retry-After"]?.toIntOrNull())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SocketTimeoutException) {
            AuthResult.Failure("TIMEOUT", "Máy chủ phản hồi quá lâu. Vui lòng thử lại.")
        } catch (_: UnknownHostException) {
            AuthResult.Failure("NETWORK", "Kiểm tra kết nối mạng và địa chỉ máy chủ.")
        } catch (_: ConnectException) {
            AuthResult.Failure("NETWORK", "Không kết nối được máy chủ. Vui lòng thử lại.")
        } catch (_: JsonParseException) {
            invalidResponse()
        } catch (_: IOException) {
            AuthResult.Failure("NETWORK", "Kết nối bị gián đoạn. Vui lòng thử lại.")
        } catch (_: IllegalArgumentException) {
            invalidResponse()
        } catch (_: IllegalStateException) {
            invalidResponse()
        }
    }
}
