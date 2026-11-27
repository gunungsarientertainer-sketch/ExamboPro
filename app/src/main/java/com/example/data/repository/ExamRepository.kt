package com.example.data.repository

import com.example.data.model.AnswerRequest
import com.example.data.model.AnswerResponse
import com.example.data.model.ApiErrorResponse
import com.example.data.model.DecodeQrRequest
import com.example.data.model.ExamSessionResponse
import com.example.data.model.ResolveResponse
import com.example.data.model.ResolveTokenRequest
import com.example.data.model.SubmitResponse
import com.example.data.model.VerifyRequest
import com.example.data.model.VerifyResponse
import com.example.data.model.ViolationRequest
import com.example.data.model.ViolationResponse
import com.example.data.remote.ExamFlowApiService
import com.example.data.remote.NetworkModule
import com.example.data.remote.SessionTokenHolder
import kotlinx.serialization.json.Json
import retrofit2.Response
import java.io.IOException

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Locked(
        val message: String,
        val violationCount: Int? = null,
        val maxViolationsAllowed: Int? = null,
        val detail: String? = null
    ) : ApiResult<Nothing>()
    data class AlreadySubmitted(val message: String) : ApiResult<Nothing>()
    data class Unauthorized(val message: String) : ApiResult<Nothing>()
    data class NetworkError(val message: String) : ApiResult<Nothing>()
    data class HttpError(val code: Int, val message: String) : ApiResult<Nothing>()
}

sealed class QrParseResult {
    data class Token(val token: String) : QrParseResult()
    data class EncryptedPayload(val qrPayload: String) : QrParseResult()
}

class ExamRepository(
    private val apiService: ExamFlowApiService = NetworkModule.apiService,
    private val tokenHolder: SessionTokenHolder = NetworkModule.tokenHolder,
    private val json: Json = NetworkModule.json
) {

    fun setSessionToken(token: String?) {
        tokenHolder.sessionToken = token
    }

    fun getSessionToken(): String? = tokenHolder.sessionToken

    fun parseQrContent(rawValue: String): QrParseResult {
        val trimmed = rawValue.trim()
        // Check for ?token=XXXXXX, &token=XXXXXX, #token=XXXXXX, or leading token=XXXXXX
        val tokenRegex = Regex("(?:^|[?&#])token=([^&#\\s]+)", RegexOption.IGNORE_CASE)
        val match = tokenRegex.find(trimmed)
        if (match != null) {
            val decoded = java.net.URLDecoder.decode(match.groupValues[1], "UTF-8").trim().uppercase()
            if (decoded.isNotEmpty()) {
                return QrParseResult.Token(decoded)
            }
        }
        // Check if raw QR is just a short manual token (e.g., 4-10 alphanumeric chars, not ef1 payload)
        if (trimmed.matches(Regex("^[A-Za-z0-9]{4,10}$")) && !trimmed.startsWith("ef1", ignoreCase = true)) {
            return QrParseResult.Token(trimmed.uppercase())
        }
        return QrParseResult.EncryptedPayload(trimmed)
    }

    suspend fun resolveToken(tokenUjian: String): ApiResult<ResolveResponse> {
        return safeApiCall {
            apiService.resolveToken(ResolveTokenRequest(tokenUjian = tokenUjian.trim().uppercase()))
        }
    }

    suspend fun decodeQr(qrPayload: String): ApiResult<ResolveResponse> {
        return safeApiCall {
            apiService.decodeQr(DecodeQrRequest(qrPayload = qrPayload.trim()))
        }
    }

    suspend fun verifyParticipant(request: VerifyRequest): ApiResult<VerifyResponse> {
        val result = safeApiCall { apiService.verifyParticipant(request) }
        if (result is ApiResult.Success) {
            tokenHolder.sessionToken = result.data.sessionToken
        }
        return result
    }

    suspend fun getExamSession(): ApiResult<ExamSessionResponse> {
        return safeApiCall { apiService.getExamSession() }
    }

    suspend fun submitAnswer(questionId: Int, selectedOption: String): ApiResult<AnswerResponse> {
        return safeApiCall {
            apiService.submitAnswer(AnswerRequest(questionId = questionId, selectedOption = selectedOption))
        }
    }

    suspend fun reportViolation(violationType: String, detail: String): ApiResult<ViolationResponse> {
        return safeApiCall {
            apiService.reportViolation(ViolationRequest(violationType = violationType, detail = detail))
        }
    }

    suspend fun submitExam(): ApiResult<SubmitResponse> {
        return safeApiCall {
            apiService.submitExam(emptyMap())
        }
    }

    private suspend fun <T> safeApiCall(call: suspend () -> Response<T>): ApiResult<T> {
        return try {
            val response = call()
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    ApiResult.Success(body)
                } else {
                    ApiResult.HttpError(response.code(), "Respons server kosong.")
                }
            } else {
                val rawError = try {
                    response.errorBody()?.string()
                } catch (_: Exception) {
                    null
                }
                val parsed = parseErrorBody(rawError)
                val msg = parsed?.message?.takeIf { it.isNotBlank() }
                    ?: parsed?.error?.takeIf { it.isNotBlank() }
                    ?: defaultErrorMessage(response.code())

                when (response.code()) {
                    423 -> ApiResult.Locked(
                        message = msg,
                        violationCount = parsed?.violationCount,
                        maxViolationsAllowed = parsed?.maxViolationsAllowed,
                        detail = parsed?.detail
                    )
                    409 -> ApiResult.AlreadySubmitted(msg)
                    401, 403 -> ApiResult.Unauthorized(msg)
                    else -> {
                        if (parsed?.locked == true || parsed?.status == "LOCKED_VIOLATION" || parsed?.code == "LOCKED_VIOLATION") {
                            ApiResult.Locked(
                                message = msg,
                                violationCount = parsed.violationCount,
                                maxViolationsAllowed = parsed.maxViolationsAllowed,
                                detail = parsed.detail
                            )
                        } else if (parsed?.status == "SUBMITTED" || parsed?.code == "SUBMITTED") {
                            ApiResult.AlreadySubmitted(msg)
                        } else {
                            ApiResult.HttpError(response.code(), msg)
                        }
                    }
                }
            }
        } catch (_: IOException) {
            ApiResult.NetworkError("Koneksi internet terputus atau server tidak dapat dijangkau.")
        } catch (e: Exception) {
            ApiResult.HttpError(-1, e.localizedMessage ?: "Terjadi kesalahan tidak terduga.")
        }
    }

    private fun parseErrorBody(raw: String?): ApiErrorResponse? {
        if (raw.isNullOrBlank()) return null
        return try {
            json.decodeFromString<ApiErrorResponse>(raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun defaultErrorMessage(code: Int): String = when (code) {
        400 -> "Data permintaan tidak valid. Periksa kembali input Anda."
        401 -> "Sesi tidak valid atau telah kedaluwarsa."
        403 -> "Akses ditolak oleh server ujian."
        404 -> "Token atau sesi ujian tidak ditemukan."
        409 -> "Ujian untuk peserta ini sudah dikumpulkan sebelumnya."
        423 -> "Sesi ujian terkunci akibat pelanggaran."
        in 500..599 -> "Server ExamFlow Pro sedang mengalami gangguan ($code)."
        else -> "Gagal memproses permintaan (HTTP $code)."
    }
}
