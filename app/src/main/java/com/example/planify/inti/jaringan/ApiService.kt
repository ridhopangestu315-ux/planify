package com.example.planify.inti.jaringan

import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.Streaming
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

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
    @POST("api/auth/logout")
    suspend fun logout(): Response<LogoutResponse>
    @GET("api/me")
    suspend fun getMe(): Response<ApiResponse<CurrentUserData>>
    @PUT("api/me")
    suspend fun updateMe(@Body request: ProfileUpdateRequest): Response<ApiResponse<CurrentUserData>>

    @GET("api/catatan")
    suspend fun getCatatan(): Response<ApiResponse<CatatanListData>>
    @GET("api/catatan/{id}")
    suspend fun getCatatan(@Path("id") id: Long): Response<ApiResponse<CatatanData>>
    @POST("api/catatan")
    suspend fun createCatatan(@Body request: CatatanRequest): Response<ApiResponse<CatatanData>>
    @PUT("api/catatan/{id}")
    suspend fun updateCatatan(@Path("id") id: Long, @Body request: CatatanRequest): Response<ApiResponse<CatatanData>>
    @DELETE("api/catatan/{id}")
    suspend fun deleteCatatan(@Path("id") id: Long): Response<ApiResponse<Map<String, String>>>

    @GET("api/kegiatan")
    suspend fun getKegiatan(): Response<ApiResponse<KegiatanListData>>
    @GET("api/kegiatan/{id}")
    suspend fun getKegiatan(@Path("id") id: Long): Response<ApiResponse<KegiatanData>>
    @POST("api/kegiatan")
    suspend fun createKegiatan(@Body request: KegiatanRequest): Response<ApiResponse<KegiatanData>>
    @PUT("api/kegiatan/{id}")
    suspend fun updateKegiatan(@Path("id") id: Long, @Body request: KegiatanRequest): Response<ApiResponse<KegiatanData>>
    @PUT("api/kegiatan/{id}")
    suspend fun updateKegiatanStatus(@Path("id") id: Long, @Body request: KegiatanStatusRequest): Response<ApiResponse<KegiatanData>>
    @DELETE("api/kegiatan/{id}")
    suspend fun deleteKegiatan(@Path("id") id: Long): Response<ApiResponse<Map<String, String>>>
    @GET("api/kegiatan/{id}/lampiran")
    suspend fun getLampiranKegiatan(@Path("id") id: Long): Response<ApiResponse<KegiatanLampiranListData>>
    @Multipart
    @POST("api/kegiatan/{id}/lampiran")
    suspend fun uploadLampiranKegiatan(@Path("id") id: Long, @Part file: MultipartBody.Part): Response<ApiResponse<KegiatanLampiranData>>
    @Streaming
    @GET("api/kegiatan/{id}/lampiran/{lampiranId}")
    suspend fun downloadLampiranKegiatan(@Path("id") id: Long, @Path("lampiranId") lampiranId: Long): Response<ResponseBody>
    @DELETE("api/kegiatan/{id}/lampiran/{lampiranId}")
    suspend fun deleteLampiranKegiatan(@Path("id") id: Long, @Path("lampiranId") lampiranId: Long): Response<ApiResponse<Map<String, String>>>

    @GET("api/jadwal")
    suspend fun getJadwal(@Query("hari") hari: String? = null): Response<ApiResponse<JadwalListData>>
    @GET("api/jadwal/{id}")
    suspend fun getJadwal(@Path("id") id: Long): Response<ApiResponse<JadwalData>>
    @POST("api/jadwal")
    suspend fun createJadwal(@Body request: JadwalRequest): Response<ApiResponse<JadwalData>>
    @PUT("api/jadwal/{id}")
    suspend fun updateJadwal(@Path("id") id: Long, @Body request: JadwalRequest): Response<ApiResponse<JadwalData>>
    @DELETE("api/jadwal/{id}")
    suspend fun deleteJadwal(@Path("id") id: Long): Response<ApiResponse<Map<String, String>>>
}
