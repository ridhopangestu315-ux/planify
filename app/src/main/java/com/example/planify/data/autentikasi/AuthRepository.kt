package com.example.planify.data.autentikasi

import com.example.planify.inti.jaringan.ApiService
import com.example.planify.inti.jaringan.LoginRequest
import com.example.planify.inti.jaringan.RegisterRequest
import com.example.planify.inti.jaringan.ProfileUpdateRequest
import com.example.planify.inti.jaringan.ForgotPasswordRequest
import com.example.planify.inti.jaringan.ForgotPasswordData
import com.example.planify.inti.jaringan.VerifyOtpRequest
import com.example.planify.inti.jaringan.VerifyOtpData
import com.example.planify.inti.jaringan.ResetPasswordRequest
import com.example.planify.inti.jaringan.ResetPasswordData
import com.example.planify.inti.jaringan.LogoutResponse
import com.example.planify.inti.jaringan.RetrofitClient
import com.example.planify.inti.jaringan.UserResponse
import com.example.planify.inti.sesi.SessionManager
import java.io.IOException

sealed class RegisterResult {
    data class Success(val user: UserResponse) : RegisterResult()
    data class HttpFailure(val status: Int, val code: String?) : RegisterResult()
    data object NetworkFailure : RegisterResult()
    data object InvalidResponse : RegisterResult()
}

sealed class LoginResult {
    data class Success(val user: UserResponse) : LoginResult()
    data class HttpFailure(val status: Int) : LoginResult()
    data object NetworkFailure : LoginResult()
    data object InvalidResponse : LoginResult()
}

sealed class ProfileResult {
    data class Success(val user: UserResponse) : ProfileResult()
    data class HttpFailure(val status: Int) : ProfileResult()
    data object NetworkFailure : ProfileResult()
    data object InvalidResponse : ProfileResult()
}

sealed class RecoveryResult<out T> {
    data class Success<T>(val value: T) : RecoveryResult<T>()
    data class HttpFailure(val status: Int, val code: String? = null) : RecoveryResult<Nothing>()
    data object NetworkFailure : RecoveryResult<Nothing>()
    data object InvalidResponse : RecoveryResult<Nothing>()
}

sealed class SessionCheckResult {
    data class Authenticated(val user: UserResponse) : SessionCheckResult()
    data object Unauthorized : SessionCheckResult()
    data object Unavailable : SessionCheckResult()
    data class ServerFailure(val status: Int) : SessionCheckResult()
    data object InvalidResponse : SessionCheckResult()
}

/** Menjembatani layar aplikasi dengan endpoint autentikasi PHP. */
class AuthRepository(private val sessionManager: SessionManager) {
    private val api by lazy { RetrofitClient.apiService(sessionManager) }

    suspend fun register(name: String, email: String, password: String): RegisterResult {
        return try {
            val response = api.register(RegisterRequest(nama = name, email = email, password = password))
            if (!response.isSuccessful) {
                val error = response.errorBody()?.string()?.let {
                    runCatching { com.google.gson.JsonParser.parseString(it).asJsonObject
                        .getAsJsonObject("error")?.get("code")?.asString }.getOrNull()
                }
                return RegisterResult.HttpFailure(response.code(), error)
            }
            val authData = response.body()?.data
            val token = authData?.token
            val user = authData?.user
            if (token.isNullOrBlank() || user == null) return RegisterResult.InvalidResponse
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { sessionManager.saveToken(token) }
            RegisterResult.Success(user)
        } catch (_: IOException) {
            RegisterResult.NetworkFailure
        } catch (_: Exception) {
            RegisterResult.InvalidResponse
        }
    }

    suspend fun login(email: String, password: String): LoginResult {
        return try {
            val response = api.login(LoginRequest(email = email, password = password))
            if (!response.isSuccessful) {
                return LoginResult.HttpFailure(response.code())
            }

            val authData = response.body()?.data
            val token = authData?.token
            val user = authData?.user
            if (token.isNullOrBlank() || user == null) {
                return LoginResult.InvalidResponse
            }

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { sessionManager.saveToken(token) }
            LoginResult.Success(user)
        } catch (_: IOException) {
            LoginResult.NetworkFailure
        } catch (_: Exception) {
            LoginResult.InvalidResponse
        }
    }

    suspend fun restoreSession(): SessionCheckResult {
        return try {
            val response = api.getMe()
            when {
                response.code() == 401 -> SessionCheckResult.Unauthorized
                !response.isSuccessful -> SessionCheckResult.ServerFailure(response.code())
                else -> response.body()?.data?.user?.let(SessionCheckResult::Authenticated)
                    ?: SessionCheckResult.InvalidResponse
            }
        } catch (_: IOException) {
            SessionCheckResult.Unavailable
        } catch (_: Exception) {
            SessionCheckResult.InvalidResponse
        }
    }

    suspend fun getProfile(): ProfileResult {
        return try {
            val response = api.getMe()
            if (!response.isSuccessful) return ProfileResult.HttpFailure(response.code())
            response.body()?.data?.user?.let(ProfileResult::Success) ?: ProfileResult.InvalidResponse
        } catch (_: IOException) {
            ProfileResult.NetworkFailure
        } catch (_: Exception) {
            ProfileResult.InvalidResponse
        }
    }

    suspend fun updateProfile(name: String, status: String?): ProfileResult {
        return try {
            val response = api.updateMe(ProfileUpdateRequest(nama = name, statusPengguna = status))
            if (!response.isSuccessful) return ProfileResult.HttpFailure(response.code())
            response.body()?.data?.user?.let(ProfileResult::Success) ?: ProfileResult.InvalidResponse
        } catch (_: IOException) {
            ProfileResult.NetworkFailure
        } catch (_: Exception) {
            ProfileResult.InvalidResponse
        }
    }

    suspend fun requestPasswordReset(email: String): RecoveryResult<ForgotPasswordData> = try {
        val response = api.forgotPassword(ForgotPasswordRequest(email))
        if (response.isSuccessful) response.body()?.data?.let { RecoveryResult.Success(it) }
            ?: RecoveryResult.InvalidResponse
        else RecoveryResult.HttpFailure(response.code())
    } catch (_: IOException) { RecoveryResult.NetworkFailure }
      catch (_: Exception) { RecoveryResult.InvalidResponse }

    suspend fun verifyResetOtp(email: String, otp: String): RecoveryResult<VerifyOtpData> = try {
        val response = api.verifyOtp(VerifyOtpRequest(email, otp))
        if (response.isSuccessful) response.body()?.data?.let { RecoveryResult.Success(it) }
            ?: RecoveryResult.InvalidResponse
        else RecoveryResult.HttpFailure(response.code())
    } catch (_: IOException) { RecoveryResult.NetworkFailure }
      catch (_: Exception) { RecoveryResult.InvalidResponse }

    suspend fun resetPassword(token: String, password: String, confirmPassword: String): RecoveryResult<ResetPasswordData> = try {
        val response = api.resetPassword(ResetPasswordRequest(token, password, confirmPassword))
        if (response.isSuccessful) response.body()?.data?.let {
            sessionManager.clearToken()
            RecoveryResult.Success(it)
        } ?: RecoveryResult.InvalidResponse
        else {
            val code = response.errorBody()?.string()?.let { body ->
                runCatching {
                    com.google.gson.JsonParser.parseString(body).asJsonObject
                        .getAsJsonObject("error")?.get("code")?.asString
                }.getOrNull()
            }
            RecoveryResult.HttpFailure(response.code(), code)
        }
    } catch (_: IOException) { RecoveryResult.NetworkFailure }
      catch (_: Exception) { RecoveryResult.InvalidResponse }

    fun clearSession() = sessionManager.clearToken()

    suspend fun logout(): Boolean {
        val serverLogoutSucceeded = try { api.logout().isSuccessful } catch (_: Exception) { false }
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
            sessionManager.clearToken()
        }
        return serverLogoutSucceeded
    }
}
