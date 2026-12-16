package com.example.planify.inti.jaringan

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT

interface ApiService {
    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<ApiResponse<AuthData>>

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<ApiResponse<AuthData>>

    @POST("api/auth/forgot-password")
    suspend fun forgotPassword(@Body request: ForgotPasswordRequest): Response<ApiResponse<ForgotPasswordData>>

    @POST("api/auth/verify-otp")
    suspend fun verifyOtp(@Body request: VerifyOtpRequest): Response<ApiResponse<VerifyOtpData>>

    @POST("api/auth/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<ApiResponse<ResetPasswordData>>

    // Backend sekarang mengirim respons logout tanpa wrapper data.
    @POST("api/auth/logout")
    suspend fun logout(): Response<LogoutResponse>

    @GET("api/me")
    suspend fun getMe(): Response<ApiResponse<CurrentUserData>>

    @PUT("api/me")
    suspend fun updateMe(@Body request: ProfileUpdateRequest): Response<ApiResponse<CurrentUserData>>
}
