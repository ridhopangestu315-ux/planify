package com.example.planify.inti.jaringan

import com.google.gson.annotations.SerializedName

data class ApiError(
    @SerializedName("code") val code: String? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("fields") val fields: Map<String, String>? = null
)

data class ApiErrorEnvelope(
    @SerializedName("error") val error: ApiError? = null
)
