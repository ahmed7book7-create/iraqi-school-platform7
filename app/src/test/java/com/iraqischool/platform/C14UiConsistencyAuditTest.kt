package com.iraqischool.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.CalendarEventModel
import com.iraqischool.platform.local.model.CalendarEventStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.ui.LocalAlertDialogRenderer
import com.iraqischool.platform.local.ui.UnifiedArabicDatePickerDialog
import com.iraqischool.platform.local.ui.calendar.CalendarEventFormDialog
import com.iraqischool.platform.local.ui.office.CreateOfficeDocumentDialog
import com.iraqischool.platform.local.ui.screens.AddAcademicYearDialog
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class C14UiConsistencyAuditTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val sampleYear = LocalAcademicYear(
    id = "y1",
    schoolId = "s1",
    label = "2026-2027",
    startDateIso = "2026-09-20",
    endDateIso = "2027-06-15",
    isCurrent = true,
    isArchived = false,
    createdAtEpochMs = 1L,
  )

  private class DialogEntry(
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
  ) {
    val titleState = androidx.compose.runtime.mutableStateOf(title)
    val textState = androidx.compose.runtime.mutableStateOf(text)
    val confirmState = androidx.compose.runtime.mutableStateOf(confirmButton)
    val dismissState = androidx.compose.runtime.mutableStateOf(dismissButton)
  }

  @Composable
  private fun InlineDialogHost(
    darkTheme: Boolean = false,
    calmMode: Boolean = false,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit,
  ) {
    val stack = remember { mutableStateListOf<DialogEntry>() }
    val baseDensity = LocalDensity.current
    CompositionLocalProvider(
      LocalLayoutDirection provides LayoutDirection.Rtl,
      LocalDensity provides Density(baseDensity.density, fontScale = fontScale),
      LocalAlertDialogRenderer provides { _, title, text, confirmButton, dismissButton ->
        val entry = remember { DialogEntry(title, text, confirmButton, dismissButton) }
        androidx.compose.runtime.SideEffect {
          entry.titleState.value = title
          entry.textState.value = text
          entry.confirmState.value = confirmButton
          entry.dismissState.value = dismissButton
        }
        DisposableEffect(entry) {
          stack.add(entry)
          onDispose { stack.remove(entry) }
        }
      },
    ) {
      IraqiSchoolPlatformTheme(darkTheme = darkTheme, calmMode = calmMode, reduceMotion = true) {
        Box(modifier = Modifier.fillMaxSize()) {
          content()
          stack.forEach { entry ->
            Surface(modifier = Modifier.fillMaxSize().align(Alignment.Center)) {
              Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                entry.titleState.value()
                Box(modifier = Modifier.weight(1f, fill = false)) {
                  entry.textState.value()
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  entry.dismissState.value()
                  entry.confirmState.value()
                }
              }
            }
          }
        }
      }
    }
  }

  @Test
  fun `AddAcademicYearDialog blocks save when endDate is before startDate`() {
    var saved = false
    composeRule.setContent {
      InlineDialogHost(darkTheme = true, calmMode = true, fontScale = 2.0f) {
        AddAcademicYearDialog(
          onDismiss = {},
          onConfirm = { _, _, _ -> saved = true },
        )
      }
    }

    // Move startDate forward to 2027-09-20 (after default endDate 2027-06-15)
    composeRule.onNodeWithTag("dialog_year_start_date_input").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("date_picker_year_toggle").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("date_picker_year_step_+1").performScrollTo().performClick()
    composeRule.onNodeWithTag("date_picker_month_9").performScrollTo().performClick()
    composeRule.onNodeWithTag("date_picker_day_2027-09-20").performScrollTo().performClick()
    composeRule.onNodeWithTag("date_picker_confirm").assertIsEnabled().performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("dialog_year_save_button").performClick()
    assertFalse(saved)
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()
  }

  @Test
  fun `CalendarEventFormDialog blocks save when existing event endDate precedes startDate`() {
    var saved = false
    val invalidEvent = CalendarEventModel(
      id = "ev1",
      schoolId = "s1",
      academicYearId = "y1",
      academicYearLabel = "2026-2027",
      gradeLevelId = null,
      gradeLevelName = null,
      sectionId = null,
      sectionName = null,
      title = "اجتماع",
      description = "",
      eventType = CalendarEventType.MEETING,
      location = "",
      startDateIso = "2026-12-20",
      endDateIso = "2026-12-15",
      startTimeHm = null,
      endTimeHm = null,
      isAllDay = true,
      recurrenceRule = RecurrenceRule.NONE,
      recurrenceEndDateIso = null,
      status = CalendarEventStatus.ACTIVE,
      reminderMinutesBefore = null,
      reminderDismissed = false,
      createdByProfileId = "p1",
      createdByRole = SchoolRole.PRINCIPAL,
      isDemoData = true,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L,
    )

    composeRule.setContent {
      InlineDialogHost {
        CalendarEventFormDialog(
          existing = invalidEvent,
          defaultDateIso = "2026-12-20",
          actorRole = SchoolRole.PRINCIPAL,
          academicYears = listOf(sampleYear),
          gradeLevels = emptyList(),
          sections = emptyList(),
          onDismiss = {},
          onSave = { saved = true },
        )
      }
    }

    composeRule.onNodeWithTag("event_save_button").performClick()
    assertFalse(saved)
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()
  }

  @Test
  fun `CreateOfficeDocumentDialog blocks save when dueDate precedes docDate`() {
    var saved = false
    composeRule.setContent {
      InlineDialogHost {
        CreateOfficeDocumentDialog(
          defaultDateIso = "2026-12-10",
          defaultType = OfficeDocumentType.OUTGOING,
          canCreateConfidential = false,
          academicYears = listOf(sampleYear),
          staffProfiles = emptyList(),
          onDismiss = {},
          onConfirm = { _, _, _, _, _, _, _, _, _, _, _ -> saved = true },
        )
      }
    }

    composeRule.onNodeWithTag("office_dialog_subject").performScrollTo().performTextInput("كتاب رسمي تجريبي")
    composeRule.onNodeWithTag("office_dialog_counterparty").performScrollTo().performTextInput("مديرية التربية")

    // Pick valid dueDate (2026-12-12) first
    composeRule.onNodeWithTag("office_dialog_due").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("date_picker_day_2026-12-12").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("date_picker_confirm").assertIsEnabled().performClick()
    composeRule.waitForIdle()

    // Move docDate forward after dueDate (2026-12-20)
    composeRule.onNodeWithTag("office_dialog_date").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("date_picker_day_2026-12-20").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("date_picker_confirm").assertIsEnabled().performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("office_dialog_submit").performClick()
    assertFalse(saved)
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()

    // Clearing optional dueDate allows saving cleanly
    composeRule.onNodeWithTag("office_dialog_due_clear").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("office_dialog_submit").performClick()
    assertTrue(saved)
  }

  @Test
  fun `UnifiedArabicDatePicker day cells meet 48dp minimum touch target height`() {
    composeRule.setContent {
      InlineDialogHost {
        UnifiedArabicDatePickerDialog(
          title = "اختيار التاريخ",
          initialDateIso = "2026-12-21",
          todayIso = "2026-12-21",
          onDismiss = {},
          onConfirm = {},
        )
      }
    }

    composeRule.onNodeWithTag("date_picker_day_2026-12-21")
      .performScrollTo()
      .assertHeightIsAtLeast(47.9.dp)
  }
}
