package com.example.data.remote

import com.example.data.model.AnswerRequest
import com.example.data.model.AnswerResponse
import com.example.data.model.DecodeQrRequest
import com.example.data.model.ExamSessionResponse
import com.example.data.model.ResolveResponse
import com.example.data.model.ResolveTokenRequest
import com.example.data.model.SubmitResponse
import com.example.data.model.VerifyRequest
import com.example.data.model.VerifyResponse
import com.example.data.model.ViolationRequest
import com.example.data.model.ViolationResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface ExamFlowApiService {

    @POST("exambro/resolve-token")
    suspend fun resolveToken(
        @Body request: ResolveTokenRequest
    ): Response<ResolveResponse>

    @POST("exambro/decode-qr")
    suspend fun decodeQr(
        @Body request: DecodeQrRequest
    ): Response<ResolveResponse>

    @POST("exambro/verify")
    suspend fun verifyParticipant(
        @Body request: VerifyRequest
    ): Response<VerifyResponse>

    @GET("exam/session")
    suspend fun getExamSession(): Response<ExamSessionResponse>

    @POST("exam/answer")
    suspend fun submitAnswer(
        @Body request: AnswerRequest
    ): Response<AnswerResponse>

    @POST("exam/violation")
    suspend fun reportViolation(
        @Body request: ViolationRequest
    ): Response<ViolationResponse>

    @POST("exam/submit")
    suspend fun submitExam(
        @Body body: Map<String, String> = emptyMap()
    ): Response<SubmitResponse>
}
