package com.iraqischool.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.ui.ArabicDatePickerMath
import com.iraqischool.platform.local.ui.LocalAlertDialogRenderer
import com.iraqischool.platform.local.ui.UnifiedArabicDateField
import com.iraqischool.platform.local.ui.UnifiedArabicDatePickerDialog
import com.iraqischool.platform.local.ui.office.CreateOfficeDocumentDialog
import com.iraqischool.platform.local.ui.screens.AddAcademicYearDialog
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class C13UnifiedDatePickerTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Composable
  private fun InlineDialogHost(
    darkTheme: Boolean = false,
    calmMode: Boolean = false,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit,
  ) {
    val baseDensity = LocalDensity.current
    CompositionLocalProvider(
      LocalLayoutDirection provides LayoutDirection.Rtl,
      LocalDensity provides Density(baseDensity.density, fontScale = fontScale),
      LocalAlertDialogRenderer provides { _, title, text, confirmButton, dismissButton ->
        Surface {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            title()
            Box(modifier = Modifier.weight(1f, fill = false)) {
              text()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              dismissButton()
              confirmButton()
            }
          }
        }
      },
    ) {
      IraqiSchoolPlatformTheme(darkTheme = darkTheme, calmMode = calmMode, reduceMotion = true) {
        content()
      }
    }
  }

  @Test
  fun `ArabicDatePickerMath handles leap years and month lengths accurately`() {
    // Leap years: 2024 and 2000 -> Feb has 29 days
    assertEquals(29, CalendarDateUtils.daysInMonth(2024, 2))
    assertEquals(29, CalendarDateUtils.daysInMonth(2000, 2))
    assertNotNull(CalendarDateUtils.parseIsoDateOrNull("2024-02-29"))
    assertNotNull(CalendarDateUtils.parseIsoDateOrNull("2000-02-29"))

    // Non-leap years: 1900 and 2025 -> Feb has 28 days
    assertEquals(28, CalendarDateUtils.daysInMonth(1900, 2))
    assertEquals(28, CalendarDateUtils.daysInMonth(2025, 2))
    assertNull(CalendarDateUtils.parseIsoDateOrNull("1900-02-29"))
    assertNull(CalendarDateUtils.parseIsoDateOrNull("2025-02-29"))

    // 30-day & 31-day months
    assertEquals(30, CalendarDateUtils.daysInMonth(2026, 4))
    assertEquals(30, CalendarDateUtils.daysInMonth(2026, 6))
    assertEquals(31, CalendarDateUtils.daysInMonth(2026, 1))
    assertEquals(31, CalendarDateUtils.daysInMonth(2026, 12))

    // Day clamping across leap & non-leap Feb
    assertEquals(29, ArabicDatePickerMath.clampDay(2024, 2, 31))
    assertEquals(28, ArabicDatePickerMath.clampDay(2025, 2, 31))

    // Month shifting across year boundary
    assertEquals(2026 to 12, ArabicDatePickerMath.shiftMonth(2027, 1, -1))
    assertEquals(2027 to 1, ArabicDatePickerMath.shiftMonth(2026, 12, 1))

    // Grid contains exact days of month and Saturday-first columns
    val feb2024Weeks = ArabicDatePickerMath.buildMonthWeeks(2024, 2)
    assertTrue(feb2024Weeks.all { it.size == 7 })
    val feb2024Days = feb2024Weeks.flatten().mapNotNull { it.iso }
    assertEquals(29, feb2024Days.size)
    assertEquals("2024-02-01", feb2024Days.first())
    assertEquals("2024-02-29", feb2024Days.last())
  }

  @Test
  fun `ArabicDatePickerMath is invariant across timezones`() {
    val original = TimeZone.getDefault()
    val zones = listOf("America/Los_Angeles", "Asia/Baghdad", "UTC", "Pacific/Kiritimati")
    try {
      zones.forEach { zoneId ->
        TimeZone.setDefault(TimeZone.getTimeZone(zoneId))
        val iso = "2026-12-21"
        assertEquals("الاثنين، 21 كانون الأول 2026", ArabicDatePickerMath.formatDisplayAr(iso))
        assertTrue(ArabicDatePickerMath.isDateInBounds(iso, "2026-12-21", "2026-12-21"))
        assertFalse(ArabicDatePickerMath.isDateInBounds("2026-12-20", "2026-12-21", "2026-12-31"))
        assertEquals(2026 to 12, ArabicDatePickerMath.resolveInitialState(iso, null, null, "2026-01-01").let { it.displayYear to it.displayMonth })
        assertEquals(iso, ArabicDatePickerMath.resolveInitialState(iso, null, null, "2026-01-01").selectedIso)
      }
    } finally {
      TimeZone.setDefault(original)
    }
  }

  @Test
  fun `Picker navigates months and years confirms ISO cancels safely and clears optional date`() {
    var fieldValue by mutableStateOf("2026-12-21")
    var confirmCalls = 0

    composeRule.setContent {
      InlineDialogHost {
        UnifiedArabicDateField(
          value = fieldValue,
          onValueChange = {
            fieldValue = it
            confirmCalls++
          },
          label = "تاريخ الاختبار",
          isOptional = true,
          fieldTestTag = "test_date_field",
          todayIso = "2026-12-21",
        )
      }
    }

    composeRule.onNodeWithTag("test_date_field").assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("date_picker_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("date_picker_selected_label").assertIsDisplayed()

    // Navigate to previous month (تشرين الثاني 2026), then cancel -> value unchanged
    composeRule.onNodeWithTag("date_picker_prev_month").performClick()
    composeRule.onNodeWithText("تشرين الثاني 2026").assertIsDisplayed()
    composeRule.onNodeWithTag("date_picker_day_2026-11-15").performScrollTo().performClick()
    composeRule.onNodeWithTag("date_picker_cancel").performClick()
    assertEquals("2026-12-21", fieldValue)
    assertEquals(0, confirmCalls)

    // Reopen, switch year via quick selector (-1 year -> 2025), select شباط (month 2), pick 2025-02-28
    composeRule.onNodeWithTag("test_date_field").performClick()
    composeRule.onNodeWithTag("date_picker_year_toggle").performClick()
    composeRule.onNodeWithTag("date_picker_year_step_-1").performScrollTo().performClick()
    composeRule.onNodeWithTag("date_picker_month_2").performScrollTo().performClick()
    composeRule.onNodeWithTag("date_picker_day_2025-02-28").performScrollTo().performClick()
    composeRule.onNodeWithTag("date_picker_confirm").performClick()
    assertEquals("2025-02-28", fieldValue)
    assertEquals(1, confirmCalls)

    // Reopen and clear optional date
    composeRule.onNodeWithTag("test_date_field").performClick()
    composeRule.onNodeWithTag("date_picker_clear").performClick()
    assertEquals("", fieldValue)
    assertEquals(2, confirmCalls)
  }

  @Test
  fun `Picker enforces minDateIso maxDateIso bounds and surfaces Arabic error for invalid initial value`() {
    var confirmed: String? = null
    composeRule.setContent {
      InlineDialogHost {
        UnifiedArabicDatePickerDialog(
          title = "تاريخ النهاية",
          initialDateIso = "bad-date",
          minDateIso = "2026-12-10",
          maxDateIso = "2026-12-20",
          todayIso = "2026-12-15",
          onDismiss = {},
          onConfirm = { confirmed = it },
        )
      }
    }

    composeRule.onNodeWithTag("date_picker_error_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("date_picker_confirm").assertIsNotEnabled()

    // Out-of-bounds days must be disabled
    composeRule.onNodeWithTag("date_picker_day_2026-12-09").performScrollTo().assertIsNotEnabled()
    composeRule.onNodeWithTag("date_picker_day_2026-12-21").performScrollTo().assertIsNotEnabled()

    // In-bounds day enables confirm and returns strict ASCII ISO
    composeRule.onNodeWithTag("date_picker_day_2026-12-15").performScrollTo().performClick()
    composeRule.onNodeWithTag("date_picker_confirm").performClick()
    assertEquals("2026-12-15", confirmed)
  }

  @Test
  fun `AcademicYear and Office dialogs use UnifiedArabicDateField cleanly in Dark Calm Mode at 2x fontScale`() {
    var savedStart = ""
    var savedEnd = ""
    var showOffice by mutableStateOf(false)
    var officeSaved = false

    composeRule.setContent {
      InlineDialogHost(darkTheme = true, calmMode = true, fontScale = 2.0f) {
        if (!showOffice) {
          AddAcademicYearDialog(
            onDismiss = {},
            onConfirm = { _, start, end ->
              savedStart = start
              savedEnd = end
            },
          )
        } else {
          CreateOfficeDocumentDialog(
            defaultDateIso = "2026-12-21",
            defaultType = OfficeDocumentType.OUTGOING,
            canCreateConfidential = false,
            academicYears = emptyList(),
            staffProfiles = emptyList(),
            onDismiss = {},
            onConfirm = { _, _, _, _, _, _, _, _, _, _, _ -> officeSaved = true },
          )
        }
      }
    }

    composeRule.onNodeWithTag("dialog_year_start_date_input").assertIsDisplayed()
    composeRule.onNodeWithTag("dialog_year_end_date_input").assertIsDisplayed()
    composeRule.onNodeWithTag("dialog_year_save_button").performClick()
    assertEquals("2026-09-20", savedStart)
    assertEquals("2027-06-15", savedEnd)

    composeRule.runOnIdle { showOffice = true }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("office_dialog_date").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("office_dialog_due").performScrollTo().assertIsDisplayed()
    assertFalse(officeSaved)
  }
}
