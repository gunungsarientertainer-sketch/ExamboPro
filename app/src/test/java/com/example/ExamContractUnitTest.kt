package com.example

import com.example.data.model.ExamSessionResponse
import com.example.data.model.ResolveResponse
import com.example.data.model.VerifyResponse
import com.example.data.remote.AppUpdateChecker
import com.example.data.remote.NetworkModule
import com.example.data.repository.ExamRepository
import com.example.data.repository.QrParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamContractUnitTest {

    private val repository = ExamRepository()
    private val json = NetworkModule.json

    @Test
    fun parseQrContent_extractsTokenFromHashUrl() {
        val parsed = repository.parseQrContent("https://examboweb.pages.dev/#/exam?token=mtk8a1")
        assertTrue(parsed is QrParseResult.Token)
        assertEquals("MTK8A1", (parsed as QrParseResult.Token).token)
    }

    @Test
    fun parseQrContent_extractsTokenFromStandardQueryUrl() {
        val parsed = repository.parseQrContent("https://examflow.school/join?token=BIO9B2&ref=qr")
        assertTrue(parsed is QrParseResult.Token)
        assertEquals("BIO9B2", (parsed as QrParseResult.Token).token)
    }

    @Test
    fun parseQrContent_keepsEncryptedExamflowPayload() {
        val payload = "examflow://join?payload=ef1.abc123xyz"
        val parsed = repository.parseQrContent(payload)
        assertTrue(parsed is QrParseResult.EncryptedPayload)
        assertEquals(payload, (parsed as QrParseResult.EncryptedPayload).qrPayload)
    }

    @Test
    fun parseQrContent_keepsRawEf1Payload() {
        val payload = "ef1.9876543210abcdef"
        val parsed = repository.parseQrContent(payload)
        assertTrue(parsed is QrParseResult.EncryptedPayload)
        assertEquals(payload, (parsed as QrParseResult.EncryptedPayload).qrPayload)
    }

    @Test
    fun deserialize_verifyAndSessionResponses_handleBothClassNameFormats() {
        val verifyJson = """
            {
              "sessionToken": "tok_123",
              "resumed": false,
              "status": "IN_PROGRESS",
              "remainingSeconds": 3600,
              "student": { "id": 1, "nis": "20260801", "name": "Budi", "className": "8A" },
              "package": { "id": 1, "title": "UTS Matematika", "subjectName": "Matematika", "className": "8A", "durationMinutes": 60, "maxViolationsAllowed": 3 }
            }
        """.trimIndent()
        val verify = json.decodeFromString<VerifyResponse>(verifyJson)
        assertEquals("8A", verify.student.displayClassName)
        assertEquals(3, verify.packageInfo.effectiveMaxViolations)

        val sessionJson = """
            {
              "status": "IN_PROGRESS",
              "remainingSeconds": 3580,
              "violationCount": 1,
              "maxViolationsAllowed": 3,
              "student": { "id": 1, "nis": "20260801", "name": "Budi", "class_name": "8A" },
              "package": { "id": 1, "title": "UTS Matematika", "subjectName": "Matematika", "className": "8A", "durationMinutes": 60, "maxViolations": 3 },
              "questions": [
                {
                  "id": 10,
                  "displayNumber": 1,
                  "questionText": "2 + 2 = ?",
                  "questionType": "MULTIPLE_CHOICE",
                  "points": 20,
                  "options": [
                    { "originalKey": "B", "displayLabel": "A", "text": "4" }
                  ]
                }
              ],
              "answers": { "10": "B" }
            }
        """.trimIndent()
        val session = json.decodeFromString<ExamSessionResponse>(sessionJson)
        assertEquals("8A", session.student?.displayClassName)
        assertEquals("B", session.answers["10"])
        assertEquals("A", session.questions.first().options.first().displayLabel)
        assertEquals("B", session.questions.first().options.first().originalKey)

        val resolveJson = """
            { "package": { "id": 1, "title": "UTS", "subjectName": "IPA", "className": "8B", "durationMinutes": 45, "isActive": true, "maxViolations": 3, "questionCount": 20 } }
        """.trimIndent()
        val resolved = json.decodeFromString<ResolveResponse>(resolveJson)
        assertEquals(20, resolved.packageInfo.questionCount)
    }

    @Test
    fun compareVersions_correctlyOrdersSemanticVersions() {
        assertTrue(AppUpdateChecker.compareVersions("1.1.5", "1.1.0") > 0)
        assertTrue(AppUpdateChecker.compareVersions("v1.2.0", "1.1.9") > 0)
        assertEquals(0, AppUpdateChecker.compareVersions("v1.1.3", "1.1.3"))
        assertTrue(AppUpdateChecker.compareVersions("1.1.2", "1.1.10") < 0)
    }
}
