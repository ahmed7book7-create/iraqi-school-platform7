package com.iraqischool.platform

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.CalendarEventModel
import com.iraqischool.platform.local.model.CalendarEventStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.CalendarViewMode
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.model.SchoolTaskModel
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.ui.LocalErrorCategory
import com.iraqischool.platform.local.ui.LocalErrorHandler
import com.iraqischool.platform.local.ui.calendar.CalendarTasksUiState
import com.iraqischool.platform.local.ui.calendar.MonthCalendarGrid
import com.iraqischool.platform.local.ui.calendar.WeekCalendarStrip
import com.iraqischool.platform.local.ui.screens.formatAuditTimestamp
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
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P03LocaleAndDateSafetyTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val targetLocales = listOf(
    Locale("ar", "IQ"),
    Locale.US,
    Locale.ROOT,
  )

  private val asciiIsoRegex = Regex("""^[0-9]{4}-[0-9]{2}-[0-9]{2}$""")
  private val asciiAuditTsRegex = Regex("""^[0-9]{2}:[0-9]{2}:[0-9]{2} • [0-9]{2}/[0-9]{2}$""")

  private fun withLocale(locale: Locale, block: () -> Unit) {
    val previous = Locale.getDefault()
    Locale.setDefault(locale)
    try {
      block()
    } finally {
      Locale.setDefault(previous)
    }
  }

  private fun sampleEvent(
    id: String,
    startIso: String,
    endIso: String,
  ) = CalendarEventModel(
    id = id,
    schoolId = "school_1",
    academicYearId = "yr_1",
    academicYearLabel = "2026-2027",
    gradeLevelId = null,
    gradeLevelName = null,
    sectionId = null,
    sectionName = null,
    title = "حدث تجريبي",
    description = "",
    eventType = CalendarEventType.SCHOOL_EVENT,
    location = "",
    startDateIso = startIso,
    endDateIso = endIso,
    startTimeHm = "08:00",
    endTimeHm = "09:00",
    isAllDay = false,
    recurrenceRule = RecurrenceRule.NONE,
    recurrenceEndDateIso = null,
    status = CalendarEventStatus.ACTIVE,
    reminderMinutesBefore = 60,
    reminderDismissed = false,
    createdByProfileId = "p1",
    createdByRole = SchoolRole.PRINCIPAL,
    isDemoData = true,
    createdAtEpochMs = 1_700_000_000_000L,
    updatedAtEpochMs = 1_700_000_000_000L,
  )

  private fun sampleTask(
    id: String,
    dueIso: String,
  ) = SchoolTaskModel(
    id = id,
    schoolId = "school_1",
    academicYearId = "yr_1",
    academicYearLabel = "2026-2027",
    title = "مهمة تجريبية",
    description = "",
    assigneeProfileId = "p1",
    assigneeName = "أحمد",
    assigneeRole = SchoolRole.PRINCIPAL,
    createdDateIso = "2026-12-01",
    dueDateIso = dueIso,
    dueTimeHm = "10:00",
    priority = TaskPriority.HIGH,
    status = TaskStatus.NEW,
    reminderMinutesBefore = 60,
    reminderDismissed = false,
    isArchived = false,
    completedAtEpochMs = null,
    createdByProfileId = "p1",
    createdByRole = SchoolRole.PRINCIPAL,
    isDemoData = true,
    createdAtEpochMs = 1_700_000_000_000L,
    updatedAtEpochMs = 1_700_000_000_000L,
  )

  @Test
  fun isoFormattingAndAuditTimestampsUseAsciiDigitsAcrossAllLocales() {
    targetLocales.forEach { locale ->
      withLocale(locale) {
        val label = "locale=${locale.toLanguageTag()}"
        assertEquals(label, "2026-02-09", CalendarDateUtils.formatIsoDate(2026, 2, 9))
        assertEquals(label, "2026-12-22", CalendarDateUtils.fromEpochDay(CalendarDateUtils.toEpochDay("2026-12-22")))
        assertEquals(label, "2026-02-01", CalendarDateUtils.addDays("2026-01-31", 1))
        assertEquals(label, "2026-02-28", CalendarDateUtils.addMonths("2026-01-31", 1))
        assertEquals(label, "2024-02-29", CalendarDateUtils.addMonths("2024-01-31", 1))
        assertEquals(label, "2026-03-01" to "2026-03-31", CalendarDateUtils.monthRange("2026-03-15"))

        val (ws, we) = CalendarDateUtils.weekRangeSatFirst("2026-12-22")
        assertTrue(label, asciiIsoRegex.matches(ws))
        assertTrue(label, asciiIsoRegex.matches(we))

        val todayIso = CalendarDateUtils.todayIsoFromEpochMs(1_700_000_000_000L)
        assertTrue("$label todayIso=$todayIso", asciiIsoRegex.matches(todayIso))

        val ts = formatAuditTimestamp(1_700_000_000_000L)
        assertTrue("$label auditTs=$ts", asciiAuditTsRegex.matches(ts))

        assertEquals(label, "1,250,000 د.ع", IqdMoneyUtils.formatIqd(1_250_000L))
      }
    }
  }

  @Test
  fun validDatesAndTimesParseAccuratelyAndKeepArabicDisplayLabels() {
    targetLocales.forEach { locale ->
      withLocale(locale) {
        assertEquals(CalendarDateUtils.IsoDateParts(2024, 2, 29), CalendarDateUtils.parseIsoDateOrNull("2024-02-29"))
        assertEquals(CalendarDateUtils.IsoDateParts(2026, 12, 22), CalendarDateUtils.parseIsoDateOrNull("2026-12-22"))
        assertEquals(CalendarDateUtils.IsoDateParts(2026, 1, 5), CalendarDateUtils.parseIsoDateOrNull(" 2026-01-05 "))

        assertTrue(CalendarDateUtils.isValidTimeHm("08:30"))
        assertTrue(CalendarDateUtils.isTimeAfter("08:30", "09:00"))
        assertFalse(CalendarDateUtils.isTimeAfter("09:00", "08:30"))
        assertFalse(CalendarDateUtils.isTimeAfter("09:00", "09:00"))

        assertEquals("كانون الأول 2026", CalendarDateUtils.monthTitleAr("2026-12-22"))
        val dayTitle = CalendarDateUtils.dayTitleAr("2026-12-22")
        assertTrue("Expected Arabic weekday + ISO date, got: $dayTitle", dayTitle.contains("2026-12-22"))
        assertTrue(
          "Expected Arabic weekday label in $dayTitle",
          CalendarDateUtils.WEEKDAY_LABELS_SAT_FIRST.any { dayTitle.startsWith(it) },
        )
      }
    }
  }

  @Test
  fun invalidShortNonNumericAndArabicDigitInputsAreRejectedWithoutCrashOrFakeDefaults() {
    val badDates = listOf(
      "",
      "   ",
      "2026",
      "2026-12",
      "2026-12-",
      "2026-1-1",
      "2026-02-29",
      "2026-02-30",
      "2026-13-01",
      "2026-00-10",
      "2026-04-31",
      "0000-01-01",
      "abcd-ef-gh",
      "2026-xx-01",
      "2026-12-yy",
      "not-a-date",
      "٢٠٢٦-١٢-٢٢",
    )

    targetLocales.forEach { locale ->
      withLocale(locale) {
        badDates.forEach { bad ->
          assertNull("parseIsoDateOrNull($bad)", CalendarDateUtils.parseIsoDateOrNull(bad))
          assertNull("toEpochDayOrNull($bad)", CalendarDateUtils.toEpochDayOrNull(bad))
          assertNull("addDaysOrNull($bad)", CalendarDateUtils.addDaysOrNull(bad, 1))
          assertNull("addMonthsOrNull($bad)", CalendarDateUtils.addMonthsOrNull(bad, 1))
          assertNull("dayOfWeekSatFirstOrNull($bad)", CalendarDateUtils.dayOfWeekSatFirstOrNull(bad))
          assertNull("weekRangeSatFirstOrNull($bad)", CalendarDateUtils.weekRangeSatFirstOrNull(bad))
          assertNull("monthRangeOrNull($bad)", CalendarDateUtils.monthRangeOrNull(bad))
          assertNull("monthTitleArOrNull($bad)", CalendarDateUtils.monthTitleArOrNull(bad))
          assertNull("dayTitleArOrNull($bad)", CalendarDateUtils.dayTitleArOrNull(bad))

          val thrown = runCatching { CalendarDateUtils.toEpochDay(bad) }.exceptionOrNull()
          assertNotNull("Expected IllegalArgumentException for '$bad'", thrown)
          assertTrue("Expected IllegalArgumentException for '$bad', got $thrown", thrown is IllegalArgumentException)
          val classified = LocalErrorHandler.classify(thrown!!, "test_date_parse")
          assertEquals(LocalErrorCategory.VALIDATION, classified.category)
        }

        val badTimes = listOf("", "8:30", "25:00", "12:60", "ab:cd", "٠٨:٣٠", "12")
        badTimes.forEach { t ->
          assertFalse("isValidTimeHm($t)", CalendarDateUtils.isValidTimeHm(t))
          assertFalse("isTimeAfter($t, 10:00)", CalendarDateUtils.isTimeAfter(t, "10:00"))
        }
      }
    }
  }

  @Test
  fun eventExpansionRemindersAndUiStateHandleMalformedDatesSafely() {
    val validEvt = sampleEvent("evt_ok", "2026-12-22", "2026-12-22")
    val badEvt = sampleEvent("evt_bad", "2026-1", "2026-xx-01")
    val validTask = sampleTask("task_ok", "2026-12-23")
    val badTask = sampleTask("task_bad", "2026-13-40")

    assertTrue(CalendarDateUtils.expandEventOccurrences(badEvt, "2026-12-01", "2026-12-31").isEmpty())
    assertTrue(CalendarDateUtils.expandEventOccurrences(validEvt, "bad", "2026-12-31").isEmpty())
    assertTrue(CalendarDateUtils.computeLocalReminders(listOf(validEvt), listOf(validTask), "bad-date").isEmpty())

    val reminders = CalendarDateUtils.computeLocalReminders(
      events = listOf(validEvt, badEvt),
      tasks = listOf(validTask, badTask),
      todayIso = "2026-12-22",
    )
    assertEquals(setOf("rem_evt_evt_ok", "rem_task_task_ok"), reminders.map { it.id }.toSet())

    val badMonthState = CalendarTasksUiState(
      viewMode = CalendarViewMode.MONTH,
      anchorDateIso = "2026-1",
      events = listOf(validEvt),
    )
    val badWeekState = badMonthState.copy(viewMode = CalendarViewMode.WEEK)
    val badDayState = badMonthState.copy(viewMode = CalendarViewMode.DAY)
    assertTrue(badMonthState.visibleCalendarItems.isEmpty())
    assertTrue(badWeekState.visibleCalendarItems.isEmpty())
    assertTrue(badDayState.visibleCalendarItems.isEmpty())
  }

  @Test
  fun calendarViewsShowErrorForInvalidDateAndEmitAsciiIsoForValidDateUnderArabicIraqLocale() {
    withLocale(Locale("ar", "IQ")) {
      var selectedIso: String? = null
      composeRule.setContent {
        IraqiSchoolPlatformTheme {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column {
              MonthCalendarGrid(
                anchorDateIso = "2026-1",
                todayIso = "2026-12-22",
                items = emptyList(),
                onSelectDay = {},
              )
              WeekCalendarStrip(
                anchorDateIso = "bad-date",
                todayIso = "2026-12-22",
                items = emptyList(),
                onSelectDay = {},
              )
              MonthCalendarGrid(
                anchorDateIso = "2026-12-22",
                todayIso = "2026-12-22",
                items = emptyList(),
                onSelectDay = { selectedIso = it },
              )
            }
          }
        }
      }

      composeRule.onNodeWithTag("calendar_month_grid_invalid_date").assertIsDisplayed()
      composeRule.onNodeWithTag("calendar_week_strip_invalid_date").assertIsDisplayed()
      composeRule.onNodeWithTag("calendar_month_grid").assertIsDisplayed()
      composeRule.onNodeWithText("9").performClick()
      assertEquals("2026-12-09", selectedIso)
    }
  }
}
