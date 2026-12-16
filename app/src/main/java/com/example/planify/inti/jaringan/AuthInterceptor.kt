package com.example.planify.inti.jaringan

import com.example.planify.inti.sesi.SessionManager
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.HttpUrl

class AuthInterceptor(
    private val sessionManager: SessionManager,
    private val apiBaseUrl: HttpUrl
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val sameOrigin = request.url.scheme == apiBaseUrl.scheme
            && request.url.host == apiBaseUrl.host
            && request.url.port == apiBaseUrl.port
        val token = if (sameOrigin) sessionManager.getToken() else null

        val authenticatedRequest = if (token.isNullOrBlank()) {
            request
        } else {
            request.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        }
        return chain.proceed(authenticatedRequest)
    }
}
