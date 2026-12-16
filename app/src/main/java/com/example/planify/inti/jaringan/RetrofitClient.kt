package com.example.planify.inti.jaringan

import com.example.planify.BuildConfig
import com.example.planify.inti.sesi.SessionManager
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {
    @Volatile
    private var api: ApiService? = null

    fun apiService(sessionManager: SessionManager): ApiService {
        return api ?: synchronized(this) {
            api ?: createApiService(sessionManager).also { api = it }
        }
    }

    private fun createApiService(sessionManager: SessionManager): ApiService {
        val baseUrlValue = BuildConfig.PLANIFY_API_BASE_URL
        require(baseUrlValue.isNotBlank() && baseUrlValue.endsWith('/')) {
            "API base URL belum dikonfigurasi untuk build ini."
        }
        val baseUrl = baseUrlValue.toHttpUrl()
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(AuthInterceptor(sessionManager, baseUrl))
            .apply(BuildTypeNetworkConfig::addTo)
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
