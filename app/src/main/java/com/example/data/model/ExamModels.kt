package com.example.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ResolveTokenRequest(
    val tokenUjian: String
)

@Serializable
data class DecodeQrRequest(
    val qrPayload: String
)

@Serializable
data class PackagePreview(
    val id: Int = 0,
    val title: String = "",
    val subjectName: String = "",
    val className: String = "",
    val durationMinutes: Int = 0,
    val isActive: Boolean = true,
    val maxViolations: Int? = null,
    val maxViolationsAllowed: Int? = null,
    val questionCount: Int = 0
) {
    val effectiveMaxViolations: Int
        get() = maxViolationsAllowed ?: maxViolations ?: 3
}

@Serializable
data class ResolveResponse(
    @SerialName("package") val packageInfo: PackagePreview
)

@Serializable
data class VerifyRequest(
    val qrPayload: String? = null,
    val packageId: Int? = null,
    val tokenUjian: String? = null,
    val nis: String,
    val pinSemester: String,
    val deviceId: String,
    val sessionInfo: String
)

@Serializable
data class StudentInfo(
    val id: Int = 0,
    val nis: String = "",
    val name: String = "",
    @SerialName("className") val className: String? = null,
    @SerialName("class_name") val classNameSnake: String? = null
) {
    val displayClassName: String
        get() = className ?: classNameSnake ?: "-"
}

@Serializable
data class VerifyResponse(
    val sessionToken: String,
    val resumed: Boolean = false,
    val status: String,
    val remainingSeconds: Int = 0,
    val student: StudentInfo,
    @SerialName("package") val packageInfo: PackagePreview
)

@Serializable
data class ExamOption(
    val originalKey: String,
    val displayLabel: String,
    val text: String,
    val imageUrl: String? = null,
    val image: String? = null,
    val mediaUrl: String? = null
) {
    val effectiveImageUrl: String?
        get() = imageUrl?.takeIf { it.isNotBlank() }
            ?: image?.takeIf { it.isNotBlank() }
            ?: mediaUrl?.takeIf { it.isNotBlank() }
}

@Serializable
data class ExamQuestion(
    val id: Int,
    val displayNumber: Int,
    val questionText: String,
    val questionType: String = "MULTIPLE_CHOICE",
    val points: Int = 0,
    val options: List<ExamOption> = emptyList(),
    val imageUrl: String? = null,
    val image: String? = null,
    val mediaUrl: String? = null
) {
    val effectiveImageUrl: String?
        get() = imageUrl?.takeIf { it.isNotBlank() }
            ?: image?.takeIf { it.isNotBlank() }
            ?: mediaUrl?.takeIf { it.isNotBlank() }
}

@Serializable
data class ExamResult(
    val score: Double = 0.0,
    val correctCount: Int = 0,
    val totalQuestions: Int = 0,
    val submittedAt: Long? = null
)

@Serializable
data class ExamSessionResponse(
    val status: String,
    val remainingSeconds: Int = 0,
    val startedAt: Long? = null,
    val expiresAt: Long? = null,
    val violationCount: Int = 0,
    val maxViolationsAllowed: Int = 3,
    val student: StudentInfo? = null,
    @SerialName("package") val packageInfo: PackagePreview? = null,
    val questions: List<ExamQuestion> = emptyList(),
    val answers: Map<String, String> = emptyMap(),
    val result: ExamResult? = null
)

@Serializable
data class AnswerRequest(
    val questionId: Int,
    val selectedOption: String
)

@Serializable
data class AnswerResponse(
    val saved: Boolean = true,
    val questionId: Int,
    val selectedOption: String,
    val answeredCount: Int = 0,
    val remainingSeconds: Int? = null
)

@Serializable
data class ViolationRequest(
    val violationType: String,
    val detail: String
)

@Serializable
data class ViolationResponse(
    val status: String,
    val violationCount: Int = 0,
    val maxViolationsAllowed: Int = 3,
    val locked: Boolean = false
)

@Serializable
data class SubmitResponse(
    val status: String,
    val score: Double = 0.0,
    val correctCount: Int = 0,
    val totalQuestions: Int = 0
)

@Serializable
data class ApiErrorResponse(
    val error: String? = null,
    val message: String? = null,
    val status: String? = null,
    val code: String? = null,
    val detail: String? = null,
    val locked: Boolean? = null,
    val violationCount: Int? = null,
    val maxViolationsAllowed: Int? = null
)
