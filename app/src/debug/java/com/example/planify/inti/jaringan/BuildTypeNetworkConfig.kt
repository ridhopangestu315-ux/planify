package com.example.planify.inti.jaringan

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor

internal object BuildTypeNetworkConfig {
    fun addTo(builder: OkHttpClient.Builder) {
        // BASIC hanya mencatat method, URL, status, dan durasi; body/header rahasia tidak dicatat.
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
        }
        builder.addInterceptor(logging)
    }
}
