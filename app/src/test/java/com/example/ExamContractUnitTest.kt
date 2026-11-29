package com.example

import com.example.data.model.ExamSessionResponse
import com.example.data.model.ResolveResponse
import com.example.data.model.VerifyResponse
import com.example.data.remote.AppUpdateChecker
import com.example.data.remote.GitHubRelease
import com.example.data.remote.NetworkModule
import com.example.data.repository.ExamRepository
import com.example.data.repository.QrParseResult
import com.example.security.DeviceSecurityChecker
import com.example.security.DeviceSecurityReport
import com.example.ui.components.RichContentParser
import com.example.ui.components.RichSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
                  "imageUrl": "https://cdn.example.com/q10.png",
                  "options": [
                    { "originalKey": "B", "displayLabel": "A", "text": "4", "mediaUrl": "https://cdn.example.com/optA.jpg" }
                  ]
                }
              ],
              "answers": { "10": "B" }
            }
        """.trimIndent()
        val session = json.decodeFromString<ExamSessionResponse>(sessionJson)
        assertEquals("8A", session.student?.displayClassName)
        assertEquals("B", session.answers["10"])
        assertEquals("https://cdn.example.com/q10.png", session.questions.first().effectiveImageUrl)
        assertEquals("A", session.questions.first().options.first().displayLabel)
        assertEquals("B", session.questions.first().options.first().originalKey)
        assertEquals("https://cdn.example.com/optA.jpg", session.questions.first().options.first().effectiveImageUrl)

        val resolveJson = """
            { "package": { "id": 1, "title": "UTS", "subjectName": "IPA", "className": "8B", "durationMinutes": 45, "isActive": true, "maxViolations": 3, "questionCount": 20 } }
        """.trimIndent()
        val resolved = json.decodeFromString<ResolveResponse>(resolveJson)
        assertEquals(20, resolved.packageInfo.questionCount)
    }

    @Test
    fun richContentParser_extractsHtmlMarkdownStandaloneAndExplicitImages() {
        val raw = """
            Perhatikan gambar berikut:
            <img src="https://cdn.example.com/grafik.png" alt="Grafik">
            Atau lihat diagram ![diagram](data:image/png;base64,AAAA)
            https://cdn.example.com/extra.webp
            Berapa hasilnya?
        """.trimIndent()

        val segments = RichContentParser.parseSegments(
            rawText = raw,
            explicitImageUrl = "https://cdn.example.com/header.jpg"
        )

        assertEquals(
            listOf(
                RichSegment.ImageSegment("https://cdn.example.com/header.jpg"),
                RichSegment.TextSegment("Perhatikan gambar berikut:"),
                RichSegment.ImageSegment("https://cdn.example.com/grafik.png"),
                RichSegment.TextSegment("Atau lihat diagram"),
                RichSegment.ImageSegment("data:image/png;base64,AAAA"),
                RichSegment.ImageSegment("https://cdn.example.com/extra.webp"),
                RichSegment.TextSegment("Berapa hasilnya?")
            ),
            segments
        )
    }

    @Test
    fun richContentParser_avoidsDuplicateWhenExplicitImageMatchesInline() {
        val segments = RichContentParser.parseSegments(
            rawText = """<p>Soal</p><img src="https://cdn.example.com/same.png">""",
            explicitImageUrl = "https://cdn.example.com/same.png"
        )
        val imageSegments = segments.filterIsInstance<RichSegment.ImageSegment>()
        assertEquals(1, imageSegments.size)
        assertEquals("https://cdn.example.com/same.png", imageSegments.first().source)
    }

    @Test
    fun deviceSecurityReport_enforcesStrictHardwareChecksInReleaseMode() {
        val risky = DeviceSecurityReport(
            deviceId = "and-1234",
            sessionInfo = "Test Device",
            isDebuggerOrAdbActive = true,
            isEmulator = true,
            isRootedOrHooked = true,
            hasExternalDisplay = true,
            externalDisplayNames = listOf("HDMI-1"),
            lockTaskModeState = 0
        )

        val releaseBlocks = risky.securityBlockReasons(enforceStrictHardwareChecks = true)
        assertEquals(4, releaseBlocks.size)
        assertTrue(releaseBlocks.any { it.contains("HDMI-1") })
        assertTrue(releaseBlocks.any { it.contains("root", ignoreCase = true) })
        assertTrue(releaseBlocks.any { it.contains("ADB", ignoreCase = true) })
        assertTrue(releaseBlocks.any { it.contains("emulator", ignoreCase = true) })

        val debugBlocks = risky.securityBlockReasons(enforceStrictHardwareChecks = false)
        assertEquals(2, debugBlocks.size)
    }

    @Test
    fun deviceSecurityChecker_detectsHookMarkersInProcMapsLines() {
        assertTrue(DeviceSecurityChecker.containsHookArtifact("7f8a0000-7f8b0000 r-xp /data/local/tmp/frida-agent-64.so"))
        assertTrue(DeviceSecurityChecker.containsHookArtifact("7f8a0000-7f8b0000 r-xp /system/framework/LSPosed.jar"))
        assertFalse(DeviceSecurityChecker.containsHookArtifact("7f8a0000-7f8b0000 r-xp /system/lib64/libc.so"))
    }

    @Test
    fun compareVersions_correctlyOrdersSemanticVersions() {
        assertTrue(AppUpdateChecker.compareVersions("1.1.5", "1.1.0") > 0)
        assertTrue(AppUpdateChecker.compareVersions("v1.2.0", "1.1.9") > 0)
        assertEquals(0, AppUpdateChecker.compareVersions("v1.1.3", "1.1.3"))
        assertTrue(AppUpdateChecker.compareVersions("1.1.2", "1.1.10") < 0)
    }

    @Test
    fun deserialize_githubRelease_extractsApkAssetAndSize() {
        val releaseJson = """
            {
              "tag_name": "v1.1.12",
              "body": "Perbaikan anti-curang",
              "html_url": "https://github.com/org/repo/releases/tag/v1.1.12",
              "assets": [
                {
                  "name": "ExambroPro-release.apk",
                  "size": 19824120,
                  "browser_download_url": "https://github.com/org/repo/releases/download/v1.1.12/ExambroPro-release.apk"
                }
              ]
            }
        """.trimIndent()
        val release = json.decodeFromString<GitHubRelease>(releaseJson)
        assertEquals("v1.1.12", release.tagName)
        assertEquals(1, release.assets.size)
        assertEquals(19824120L, release.assets.first().size)
        assertTrue(release.assets.first().name.endsWith(".apk"))
    }
}
