package com.example.planify.inti.jaringan

import com.google.gson.annotations.SerializedName

data class RegisterRequest(
    @SerializedName("nama") val nama: String,
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String
)

data class LoginRequest(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String
)

data class ProfileUpdateRequest(
    @SerializedName("nama") val nama: String? = null,
    @SerializedName("status_pengguna") val statusPengguna: String? = null,
    @SerializedName("foto_profil") val fotoProfil: String? = null
)

data class UserResponse(
    @SerializedName("id") val id: Long,
    @SerializedName("nama") val nama: String,
    @SerializedName("email") val email: String,
    @SerializedName("status_pengguna") val statusPengguna: String? = null,
    @SerializedName("foto_profil") val fotoProfil: String? = null
)

data class AuthData(
    @SerializedName("token") val token: String,
    @SerializedName("token_type") val tokenType: String,
    @SerializedName("expires_at") val expiresAt: String,
    @SerializedName("user") val user: UserResponse
)

data class CurrentUserData(
    @SerializedName("user") val user: UserResponse
)

data class ForgotPasswordRequest(@SerializedName("email") val email: String)
data class ForgotPasswordData(
    @SerializedName("message") val message: String,
    @SerializedName("development_otp") val developmentOtp: String? = null
)
data class VerifyOtpRequest(
    @SerializedName("email") val email: String,
    @SerializedName("otp") val otp: String
)
data class VerifyOtpData(
    @SerializedName("verification_token") val verificationToken: String,
    @SerializedName("expires_in_seconds") val expiresInSeconds: Int
)
data class ResetPasswordRequest(
    @SerializedName("verification_token") val verificationToken: String,
    @SerializedName("password") val password: String
)
data class ResetPasswordData(@SerializedName("message") val message: String)

/** Endpoint logout backend saat ini mengirim {"message": "..."} secara langsung. */
data class LogoutResponse(
    @SerializedName("message") val message: String? = null
)
