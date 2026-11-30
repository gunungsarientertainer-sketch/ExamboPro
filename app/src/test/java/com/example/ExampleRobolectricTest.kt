package com.example

import android.app.ActivityManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AnswerRequest
import com.example.data.model.AnswerResponse
import com.example.data.model.DecodeQrRequest
import com.example.data.model.ExamOption
import com.example.data.model.ExamQuestion
import com.example.data.model.ExamResult
import com.example.data.model.ExamSessionResponse
import com.example.data.model.PackagePreview
import com.example.data.model.ResolveResponse
import com.example.data.model.ResolveTokenRequest
import com.example.data.model.StudentInfo
import com.example.data.model.SubmitResponse
import com.example.data.model.VerifyRequest
import com.example.data.model.VerifyResponse
import com.example.data.model.ViolationRequest
import com.example.data.model.ViolationResponse
import com.example.data.remote.AppUpdateChecker
import com.example.data.remote.AvailableUpdate
import com.example.data.remote.ExamFlowApiService
import com.example.data.remote.SessionTokenHolder
import com.example.data.repository.ExamRepository
import com.example.security.DeviceSecurityReport
import com.example.ui.EntryMode
import com.example.ui.ExamStage
import com.example.ui.ExamViewModel
import com.example.ui.KioskCommand
import com.example.ui.components.RichContentParser
import com.example.ui.screens.EntryScreen
import com.example.ui.screens.ExamScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.theme.ExambroProTheme
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import retrofit2.Response
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("ExambroPro", appName)
  }

  @Test
  fun `convert html formatting to annotated string`() {
    val result = RichContentParser.toAnnotatedString("H<sub>2</sub>O dan <b>x<sup>2</sup></b>")
    assertEquals("H2O dan x2", result.text)
    assertTrue(result.spanStyles.any { it.item.baselineShift == BaselineShift.Subscript })
    assertTrue(result.spanStyles.any { it.item.baselineShift == BaselineShift.Superscript })
    assertTrue(result.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
  }

  @Test
  fun `entry screen opens exam rules dialog on button click`() {
    composeTestRule.setContent {
      ExambroProTheme {
        EntryScreen(
          state = ExamStage.Entry(),
          isConnected = true,
          securityReport = null,
          availableUpdate = null,
          showUpdateDialog = false,
          onOpenUpdateDialog = {},
          onDismissUpdateDialog = {},
          onStartUpdate = {},
          onEntryModeSelected = {},
          onTokenChanged = {},
          onResolveToken = {},
          onQrScanned = {},
          onResumeScanner = {},
          onPauseScanner = {},
          onClearPackage = {},
          onNisChanged = {},
          onPinChanged = {},
          onVerifyAndStart = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("view_exam_rules_button").performScrollTo().performClick()
    composeTestRule.onNodeWithText("Tata Tertib Ujian").assertIsDisplayed()
    composeTestRule.onNodeWithTag("violation_rules_box").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `result screen hides score and displays submission receipt`() {
    val state = ExamStage.Submitted(
      student = StudentInfo(id = 1, nis = "20260801", name = "Budi Santoso", className = "8A"),
      packageInfo = PackagePreview(
        id = 1,
        title = "UAS Bahasa Indonesia Semester Ganjil",
        subjectName = "Bahasa Indonesia",
        className = "8A",
        questionCount = 40
      ),
      result = ExamResult(score = 92.5, correctCount = 37, totalQuestions = 40),
      answeredCount = 40,
      totalQuestions = 40,
      submittedAtMillis = 1764300000000L
    )

    composeTestRule.setContent {
      ExambroProTheme {
        ResultScreen(state = state, onExitExamMode = {})
      }
    }

    composeTestRule.onNodeWithTag("submission_receipt_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("BUKTI PENGUMPULAN").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("40 / 40 soal terjawab").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("UAS Bahasa Indonesia Semester Ganjil").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("result_package_subject_chip").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("result_package_class_chip").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("exit_kiosk_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("NILAI AKHIR").assertDoesNotExist()
    composeTestRule.onNodeWithText("92.5").assertDoesNotExist()
    composeTestRule.onNodeWithText(
      "Hasil nilai tidak ditampilkan langsung sesuai kebijakan sekolah. Nilai akan diumumkan oleh guru atau wali kelas."
    ).assertDoesNotExist()
  }

  @Test
  fun `result screen handles long package title and subject chips cleanly`() {
    val longTitle = "Penilaian Sumatif Akhir Semester Ganjil Tahun Ajaran 2026/2027 " +
      "Pendidikan Pancasila dan Kewarganegaraan Program Peminatan Lintas Minat"
    val state = ExamStage.Submitted(
      student = StudentInfo(id = 2, nis = "20261102", name = "Siti Aminah Putri Maharani", className = "XI Merdeka 2"),
      packageInfo = PackagePreview(
        id = 2,
        title = longTitle,
        subjectName = "Pendidikan Pancasila dan Kewarganegaraan",
        className = "XI Merdeka 2",
        questionCount = 50
      ),
      result = ExamResult(score = 88.0, correctCount = 44, totalQuestions = 50),
      answeredCount = 50,
      totalQuestions = 50,
      submittedAtMillis = 1764300000000L
    )

    composeTestRule.setContent {
      ExambroProTheme {
        ResultScreen(state = state, onExitExamMode = {})
      }
    }

    composeTestRule.onNodeWithTag("result_package_section").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("result_package_title").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("result_package_subject_chip").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("result_package_class_chip").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `exam screen blocks questions and shows steady pinning overlay when unpinned`() {
    var pinningRequested = false
    var settingsOpened = false
    val state = ExamStage.InProgress(
      student = StudentInfo(id = 1, nis = "20260801", name = "Budi Santoso", className = "8A"),
      packageInfo = PackagePreview(id = 1, title = "UAS Matematika", subjectName = "Matematika", className = "8A"),
      questions = listOf(
        ExamQuestion(
          id = 10,
          displayNumber = 1,
          questionText = "Berapakah hasil dari 2 + 2?",
          options = listOf(ExamOption(originalKey = "A", displayLabel = "A", text = "4"))
        )
      ),
      remainingSeconds = 1800
    )
    val unpinnedReport = DeviceSecurityReport(
      deviceId = "dev1",
      sessionInfo = "session1",
      isDebuggerOrAdbActive = false,
      isEmulator = false,
      lockTaskModeState = ActivityManager.LOCK_TASK_MODE_NONE
    )

    composeTestRule.setContent {
      ExambroProTheme {
        ExamScreen(
          state = state,
          isConnected = true,
          securityReport = unpinnedReport,
          onSelectAnswer = { _, _ -> },
          onToggleDoubtful = {},
          onNavigateQuestion = {},
          onPrevious = {},
          onNext = {},
          onOpenQuestionGrid = {},
          onDismissQuestionGrid = {},
          onOpenSubmitDialog = {},
          onDismissSubmitDialog = {},
          onConfirmSubmit = {},
          onDismissViolationWarning = {},
          onRequestPinning = { pinningRequested = true },
          onOpenSecuritySettings = { settingsOpened = true },
          onBackBlocked = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("pinning_required_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pinning_status_header").assertIsDisplayed()
    composeTestRule.onNodeWithText("Menunggu Sematkan Layar").assertIsDisplayed()
    composeTestRule.onNodeWithText("Waktu Ujian Berjalan: 30:00").assertIsDisplayed()
    composeTestRule.onNodeWithText("Berapakah hasil dari 2 + 2?").assertDoesNotExist()

    composeTestRule.onNodeWithTag("activate_pinning_button").performScrollTo().performClick()
    assertTrue(pinningRequested)

    composeTestRule.onNodeWithTag("open_security_settings_button").performScrollTo().performClick()
    assertTrue(settingsOpened)
  }

  @Test
  fun `exam screen reveals questions when screen pinning is active`() {
    val state = ExamStage.InProgress(
      student = StudentInfo(id = 1, nis = "20260801", name = "Budi Santoso", className = "8A"),
      packageInfo = PackagePreview(id = 1, title = "UAS Matematika", subjectName = "Matematika", className = "8A"),
      questions = listOf(
        ExamQuestion(
          id = 10,
          displayNumber = 1,
          questionText = "Berapakah hasil dari 2 + 2?",
          options = listOf(ExamOption(originalKey = "A", displayLabel = "A", text = "4"))
        )
      ),
      remainingSeconds = 1800
    )
    val pinnedReport = DeviceSecurityReport(
      deviceId = "dev1",
      sessionInfo = "session1",
      isDebuggerOrAdbActive = false,
      isEmulator = false,
      lockTaskModeState = ActivityManager.LOCK_TASK_MODE_PINNED
    )

    composeTestRule.setContent {
      ExambroProTheme {
        ExamScreen(
          state = state,
          isConnected = true,
          securityReport = pinnedReport,
          onSelectAnswer = { _, _ -> },
          onToggleDoubtful = {},
          onNavigateQuestion = {},
          onPrevious = {},
          onNext = {},
          onOpenQuestionGrid = {},
          onDismissQuestionGrid = {},
          onOpenSubmitDialog = {},
          onDismissSubmitDialog = {},
          onConfirmSubmit = {},
          onDismissViolationWarning = {},
          onRequestPinning = {},
          onOpenSecuritySettings = {},
          onBackBlocked = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("pinning_required_overlay").assertDoesNotExist()
    composeTestRule.onNodeWithText("Berapakah hasil dari 2 + 2?").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `entry screen update dialog triggers browser download and dismiss actions`() {
    var startUpdateClicked = false
    var dismissClicked = false
    val update = AvailableUpdate(
      versionName = "1.2.0",
      releaseNotes = "Perbaikan kestabilan.",
      downloadUrl = "https://example.com/ExambroPro-1.2.0.apk",
      isDirectApk = true,
      expectedSizeBytes = 10_485_760L
    )

    composeTestRule.setContent {
      ExambroProTheme {
        EntryScreen(
          state = ExamStage.Entry(),
          isConnected = true,
          securityReport = null,
          availableUpdate = update,
          showUpdateDialog = true,
          onOpenUpdateDialog = {},
          onDismissUpdateDialog = { dismissClicked = true },
          onStartUpdate = { startUpdateClicked = true },
          onEntryModeSelected = {},
          onTokenChanged = {},
          onResolveToken = {},
          onQrScanned = {},
          onResumeScanner = {},
          onPauseScanner = {},
          onClearPackage = {},
          onNisChanged = {},
          onPinChanged = {},
          onVerifyAndStart = {}
        )
      }
    }

    composeTestRule.onNodeWithText("Pembaruan ExambroPro Tersedia").assertIsDisplayed()
    composeTestRule.onNodeWithText("Unduh di Browser").assertIsDisplayed()
    composeTestRule.onNodeWithTag("download_update_button").performClick()
    assertTrue(startUpdateClicked)

    composeTestRule.onNodeWithTag("dismiss_update_button").performClick()
    assertTrue(dismissClicked)
  }

  @Test
  fun `entry screen shows and dismisses session terminated banner`() {
    var dismissed = false
    composeTestRule.setContent {
      ExambroProTheme {
        EntryScreen(
          state = ExamStage.Entry(
            sessionNotice = "Sesi ujian diputus oleh pengawas (Ganti HP / sesi kedaluwarsa). Silakan login ulang."
          ),
          isConnected = true,
          securityReport = null,
          availableUpdate = null,
          showUpdateDialog = false,
          onOpenUpdateDialog = {},
          onDismissUpdateDialog = {},
          onStartUpdate = {},
          onEntryModeSelected = {},
          onTokenChanged = {},
          onResolveToken = {},
          onQrScanned = {},
          onResumeScanner = {},
          onPauseScanner = {},
          onClearPackage = {},
          onNisChanged = {},
          onPinChanged = {},
          onVerifyAndStart = {},
          onDismissSessionNotice = { dismissed = true }
        )
      }
    }

    composeTestRule.onNodeWithTag("session_terminated_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("dismiss_session_notice_button").performScrollTo().performClick()
    assertTrue(dismissed)
  }

  @Test
  fun `viewModel returns immediately to entry screen when session polling detects 401 device reset`() {
    val api = FakeExamApiService()
    val tokenHolder = SessionTokenHolder()
    val repository = ExamRepository(apiService = api, tokenHolder = tokenHolder)
    val viewModel = ExamViewModel(
      repository = repository,
      enforceStrictHardwareChecks = false,
      sessionSyncIntervalMs = 100L
    )

    val emittedCommands = mutableListOf<KioskCommand>()
    composeTestRule.setContent {
      androidx.compose.runtime.LaunchedEffect(viewModel) {
        viewModel.kioskCommands.collect { emittedCommands.add(it) }
      }
    }

    viewModel.onTokenChanged("ABC123")
    viewModel.resolveManualToken()
    composeTestRule.waitUntil(3_000L) {
      (viewModel.uiState.value.stage as? ExamStage.Entry)?.resolvedPackage != null
    }

    viewModel.onNisChanged("20260801")
    viewModel.onPinChanged("123456")
    viewModel.verifyAndStartExam()

    composeTestRule.waitUntil(3_000L) {
      viewModel.uiState.value.stage is ExamStage.InProgress
    }
    assertEquals("tok_active_1", repository.getSessionToken())

    // Simulate supervisor clicking "Ganti HP -> Ya" in Web Guru
    api.sessionRevoked = true

    ShadowLooper.idleMainLooper(250L, TimeUnit.MILLISECONDS)
    composeTestRule.waitUntil(3_000L) {
      ShadowLooper.idleMainLooper(50L, TimeUnit.MILLISECONDS)
      viewModel.uiState.value.stage is ExamStage.Entry
    }

    val entryStage = viewModel.uiState.value.stage as ExamStage.Entry
    assertTrue(!entryStage.sessionNotice.isNullOrBlank())
    assertNull(repository.getSessionToken())
    assertTrue(emittedCommands.any { it is KioskCommand.StopLockTask })
    assertTrue(emittedCommands.any { it is KioskCommand.ShowNotice })
  }

  @Test
  fun `viewModel returns to entry screen when submitExam receives 401 unauthorized`() {
    val api = FakeExamApiService()
    val tokenHolder = SessionTokenHolder()
    val repository = ExamRepository(apiService = api, tokenHolder = tokenHolder)
    val viewModel = ExamViewModel(
      repository = repository,
      enforceStrictHardwareChecks = false,
      sessionSyncIntervalMs = 60_000L
    )

    viewModel.onTokenChanged("ABC123")
    viewModel.resolveManualToken()
    composeTestRule.waitUntil(3_000L) {
      (viewModel.uiState.value.stage as? ExamStage.Entry)?.resolvedPackage != null
    }

    viewModel.onNisChanged("20260801")
    viewModel.onPinChanged("123456")
    viewModel.verifyAndStartExam()

    composeTestRule.waitUntil(3_000L) {
      viewModel.uiState.value.stage is ExamStage.InProgress
    }

    // Supervisor revoked session right before student tapped Submit
    api.sessionRevoked = true
    viewModel.submitExam(isAutoTimeout = false)

    composeTestRule.waitUntil(3_000L) {
      viewModel.uiState.value.stage is ExamStage.Entry
    }

    val entryStage = viewModel.uiState.value.stage as ExamStage.Entry
    assertTrue(!entryStage.sessionNotice.isNullOrBlank())
    assertNull(repository.getSessionToken())
  }

  private class FakeExamApiService : ExamFlowApiService {
    @Volatile
    var sessionRevoked: Boolean = false

    private val pkg = PackagePreview(
      id = 1,
      title = "UAS Matematika",
      subjectName = "Matematika",
      className = "8A",
      durationMinutes = 60,
      isActive = true,
      questionCount = 1
    )
    private val student = StudentInfo(
      id = 1,
      nis = "20260801",
      name = "Budi Santoso",
      className = "8A"
    )
    private val sampleQuestions = listOf(
      ExamQuestion(
        id = 10,
        displayNumber = 1,
        questionText = "2 + 2 = ?",
        options = listOf(ExamOption(originalKey = "A", displayLabel = "A", text = "4"))
      )
    )

    override suspend fun resolveToken(request: ResolveTokenRequest): Response<ResolveResponse> {
      return Response.success(ResolveResponse(packageInfo = pkg))
    }

    override suspend fun decodeQr(request: DecodeQrRequest): Response<ResolveResponse> {
      return Response.success(ResolveResponse(packageInfo = pkg))
    }

    override suspend fun verifyParticipant(request: VerifyRequest): Response<VerifyResponse> {
      return Response.success(
        VerifyResponse(
          sessionToken = "tok_active_1",
          resumed = false,
          status = "IN_PROGRESS",
          remainingSeconds = 1800,
          student = student,
          packageInfo = pkg
        )
      )
    }

    override suspend fun getExamSession(): Response<ExamSessionResponse> {
      if (sessionRevoked) return unauthorizedResponse()
      return Response.success(
        ExamSessionResponse(
          status = "IN_PROGRESS",
          remainingSeconds = 1800,
          student = student,
          packageInfo = pkg,
          questions = sampleQuestions
        )
      )
    }

    override suspend fun submitAnswer(request: AnswerRequest): Response<AnswerResponse> {
      if (sessionRevoked) return unauthorizedResponse()
      return Response.success(
        AnswerResponse(
          saved = true,
          questionId = request.questionId,
          selectedOption = request.selectedOption,
          answeredCount = 1,
          remainingSeconds = 1795
        )
      )
    }

    override suspend fun reportViolation(request: ViolationRequest): Response<ViolationResponse> {
      if (sessionRevoked) return unauthorizedResponse()
      return Response.success(ViolationResponse(status = "IN_PROGRESS"))
    }

    override suspend fun submitExam(body: Map<String, String>): Response<SubmitResponse> {
      if (sessionRevoked) return unauthorizedResponse()
      return Response.success(
        SubmitResponse(status = "SUBMITTED", score = 100.0, correctCount = 1, totalQuestions = 1)
      )
    }

    private fun <T> unauthorizedResponse(): Response<T> {
      val jsonBody = """{"error":"Sesi perangkat telah diputus pengawas"}"""
        .toResponseBody("application/json".toMediaType())
      return Response.error(401, jsonBody)
    }
  }

  @Test
  fun `appUpdateChecker compareVersions orders semantic versions accurately`() {
    assertTrue(AppUpdateChecker.compareVersions("1.2.0", "1.1.9") > 0)
    assertTrue(AppUpdateChecker.compareVersions("v2.0.0", "1.9.9") > 0)
    assertEquals(0, AppUpdateChecker.compareVersions("v1.4.2", "1.4.2"))
    assertTrue(AppUpdateChecker.compareVersions("1.4.1", "1.4.2") < 0)
  }

  @Test
  fun `qr scanner defaults to camera off and requires explicit activation`() {
    val api = FakeExamApiService()
    val viewModel = ExamViewModel(
      repository = ExamRepository(apiService = api, tokenHolder = SessionTokenHolder()),
      enforceStrictHardwareChecks = false
    )

    val initialEntry = viewModel.uiState.value.stage as ExamStage.Entry
    assertEquals(EntryMode.QR_SCAN, initialEntry.entryMode)
    assertTrue(initialEntry.isScannerPaused)

    viewModel.setEntryMode(EntryMode.MANUAL_TOKEN)
    viewModel.setEntryMode(EntryMode.QR_SCAN)
    assertTrue((viewModel.uiState.value.stage as ExamStage.Entry).isScannerPaused)

    viewModel.resumeQrScanner()
    assertFalse((viewModel.uiState.value.stage as ExamStage.Entry).isScannerPaused)

    viewModel.clearResolvedPackage()
    assertTrue((viewModel.uiState.value.stage as ExamStage.Entry).isScannerPaused)
  }

  @Test
  fun `entry screen shows camera off card by default on qr scan tab`() {
    var turnOnClicked = false
    composeTestRule.setContent {
      ExambroProTheme {
        EntryScreen(
          state = ExamStage.Entry(),
          isConnected = true,
          securityReport = null,
          availableUpdate = null,
          showUpdateDialog = false,
          onOpenUpdateDialog = {},
          onDismissUpdateDialog = {},
          onStartUpdate = {},
          onEntryModeSelected = {},
          onTokenChanged = {},
          onResolveToken = {},
          onQrScanned = {},
          onResumeScanner = { turnOnClicked = true },
          onPauseScanner = {},
          onClearPackage = {},
          onNisChanged = {},
          onPinChanged = {},
          onVerifyAndStart = {}
        )
      }
    }

    composeTestRule.onNodeWithText("Kamera Nonaktif").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("turn_on_camera_button").performScrollTo().performClick()
    assertTrue(turnOnClicked)
  }
}
