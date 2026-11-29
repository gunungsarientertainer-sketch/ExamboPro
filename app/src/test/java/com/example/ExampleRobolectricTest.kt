package com.example

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ExamOption
import com.example.data.model.ExamQuestion
import com.example.data.model.ExamResult
import com.example.data.model.PackagePreview
import com.example.data.model.StudentInfo
import com.example.data.remote.AvailableUpdate
import com.example.security.DeviceSecurityReport
import com.example.ui.ExamStage
import com.example.ui.UpdateDownloadState
import com.example.ui.components.RichContentParser
import com.example.ui.screens.EntryScreen
import com.example.ui.screens.ExamScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.theme.ExambroProTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
          updateDownloadState = UpdateDownloadState.Idle,
          onOpenUpdateDialog = {},
          onDismissUpdateDialog = {},
          onStartUpdate = {},
          onCancelUpdateDownload = {},
          onInstallUpdate = {},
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
  fun `exam screen blocks questions until screen pinning is active`() {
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
    composeTestRule.onNodeWithTag("pinning_loading_view").assertIsDisplayed()
    composeTestRule.onNodeWithText("Berapakah hasil dari 2 + 2?").assertDoesNotExist()

    composeTestRule.mainClock.advanceTimeBy(1400L)
    composeTestRule.onNodeWithTag("pinning_required_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sematkan Layar Diperlukan").assertIsDisplayed()
    composeTestRule.onNodeWithTag("activate_pinning_button").performScrollTo().performClick()
    assertTrue(pinningRequested)

    composeTestRule.onNodeWithTag("open_security_settings_button").performScrollTo().performClick()
    assertTrue(settingsOpened)
  }

  @Test
  fun `exam screen keeps loading view while system pinning dialog holds focus and shows card after refusal`() {
    var hasFocus by mutableStateOf(false)
    var promptNonce by mutableIntStateOf(1)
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
          hasWindowFocus = hasFocus,
          pinningPromptNonce = promptNonce,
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
          onRequestPinning = { promptNonce += 1 },
          onOpenSecuritySettings = {},
          onBackBlocked = {}
        )
      }
    }

    // Even after 5 seconds while OS dialog holds focus, only clean loading view is shown (no overlap)
    composeTestRule.mainClock.advanceTimeBy(5000L)
    composeTestRule.onNodeWithTag("pinning_loading_view").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pinning_required_card").assertDoesNotExist()

    // Student declines OS dialog -> window focus returns while lockTask remains inactive
    hasFocus = true
    composeTestRule.waitForIdle()
    composeTestRule.mainClock.advanceTimeBy(300L)
    composeTestRule.onNodeWithTag("pinning_required_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("activate_pinning_button").assertIsDisplayed()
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
  fun `entry screen update dialog renders downloading ready and failed states without crash`() {
    var downloadState: UpdateDownloadState by mutableStateOf(UpdateDownloadState.Idle)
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
          updateDownloadState = downloadState,
          onOpenUpdateDialog = {},
          onDismissUpdateDialog = {},
          onStartUpdate = {
            downloadState = UpdateDownloadState.Downloading(
              progress = 0f,
              downloadedBytes = 0L,
              totalBytes = 10_485_760L
            )
          },
          onCancelUpdateDownload = {},
          onInstallUpdate = {},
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

    composeTestRule.onNodeWithTag("download_update_button").performClick()
    composeTestRule.onNodeWithTag("update_download_progress").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cancel_update_download_button").assertIsDisplayed()

    downloadState = UpdateDownloadState.Downloading(
      progress = null,
      downloadedBytes = 2_097_152L,
      totalBytes = 0L
    )
    composeTestRule.onNodeWithTag("update_download_progress").assertIsDisplayed()

    downloadState = UpdateDownloadState.ReadyToInstall(
      apkFilePath = "/tmp/ExambroPro-1.2.0.apk",
      needsInstallPermission = true
    )
    composeTestRule.onNodeWithTag("install_update_button").assertIsDisplayed()

    downloadState = UpdateDownloadState.Failed("Koneksi terputus.")
    composeTestRule.onNodeWithTag("retry_update_button").assertIsDisplayed()
  }
}
