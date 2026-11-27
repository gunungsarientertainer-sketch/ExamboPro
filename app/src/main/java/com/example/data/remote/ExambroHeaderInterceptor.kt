package com.example.data.remote

import com.example.BuildConfig
import okhttp3.Interceptor
import okhttp3.Response

class SessionTokenHolder {
    @Volatile
    var sessionToken: String? = null
}

class ExambroHeaderInterceptor(
    private val tokenHolder: SessionTokenHolder
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val builder = originalRequest.newBuilder()
            .header("apikey", BuildConfig.SUPABASE_API_KEY)
            .header("X-Exambro-Client", BuildConfig.EXAMBRO_CLIENT_HEADER)
            .header("X-Exambro-Key", BuildConfig.EXAMBRO_CLIENT_KEY)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")

        val path = originalRequest.url.encodedPath
        val token = tokenHolder.sessionToken
        if (!token.isNullOrBlank() && path.contains("/exam/")) {
            builder
                .header("X-ExamFlow-Token", token)
                .header("Authorization", "Bearer $token")
        }

        return chain.proceed(builder.build())
    }
}
