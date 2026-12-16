package com.example.planify.inti.jaringan

import com.google.gson.annotations.SerializedName

data class ApiResponse<T>(
    @SerializedName("data") val data: T? = null,
    @SerializedName("error") val error: ApiError? = null
)
