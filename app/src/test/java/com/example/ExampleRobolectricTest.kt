package com.example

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
import com.example.data.model.ExamResult
import com.example.data.model.PackagePreview
import com.example.data.model.StudentInfo
import com.example.ui.ExamStage
import com.example.ui.UpdateDownloadState
import com.example.ui.components.RichContentParser
import com.example.ui.screens.EntryScreen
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
    composeTestRule.onNodeWithTag("exit_kiosk_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("NILAI AKHIR").assertDoesNotExist()
    composeTestRule.onNodeWithText("92.5").assertDoesNotExist()
  }
}
