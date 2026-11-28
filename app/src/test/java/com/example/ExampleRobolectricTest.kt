package com.example

import android.content.Context
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.RichContentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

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
}
