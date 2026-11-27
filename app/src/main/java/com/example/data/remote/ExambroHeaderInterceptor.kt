package com.example.data.remote

import com.example.BuildConfig
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

class SessionTokenHolder {
    @Volatile
    var sessionToken: String? = null
}

class ExambroHeaderInterceptor(
    private val tokenHolder: SessionTokenHolder
) : Interceptor {

    @Volatile
    private var omitRejectedApiKey: Boolean = false

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val requestWithHeaders = buildRequest(originalRequest, includeApiKey = !omitRejectedApiKey)
        val response = chain.proceed(requestWithHeaders)

        // If Supabase Gateway rejects the apikey header (401 UNAUTHORIZED_INVALID_API_KEY),
        // retry immediately without apikey so the request reaches the ExamFlow Pro Edge Function.
        if (response.code == 401 && !omitRejectedApiKey) {
            val sbError = response.header("sb-error-code")
            if (sbError.equals("UNAUTHORIZED_INVALID_API_KEY", ignoreCase = true)) {
                response.close()
                omitRejectedApiKey = true
                val retryRequest = buildRequest(originalRequest, includeApiKey = false)
                return chain.proceed(retryRequest)
            }
        }

        return response
    }

    private fun buildRequest(originalRequest: Request, includeApiKey: Boolean): Request {
        val builder = originalRequest.newBuilder()
            .header("X-Exambro-Client", BuildConfig.EXAMBRO_CLIENT_HEADER)
            .header("X-Exambro-Key", BuildConfig.EXAMBRO_CLIENT_KEY)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")

        if (includeApiKey && BuildConfig.SUPABASE_API_KEY.isNotBlank()) {
            builder.header("apikey", BuildConfig.SUPABASE_API_KEY)
        }

        val path = originalRequest.url.encodedPath
        val token = tokenHolder.sessionToken
        if (!token.isNullOrBlank() && path.contains("/exam/")) {
            builder
                .header("X-ExamFlow-Token", token)
                .header("Authorization", "Bearer $token")
        }

        return builder.build()
    }
}
