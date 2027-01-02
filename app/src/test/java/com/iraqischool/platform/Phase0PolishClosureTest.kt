package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.seed.DemoSeedDates
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.model.DashboardAttendanceSummary
import com.iraqischool.platform.local.model.DashboardGradesSummary
import com.iraqischool.platform.local.model.DashboardOfficeSummary
import com.iraqischool.platform.local.model.DashboardPeopleSummary
import com.iraqischool.platform.local.model.DashboardTasksSummary
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.LocalDashboardSnapshot
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.SystemWorkspaceSection
import com.iraqischool.platform.local.ui.screens.LocalAuditSystemTab
import com.iraqischool.platform.local.ui.screens.LocalModulesTab
import com.iraqischool.platform.local.ui.screens.buildTodayPriorities
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class Phase0PolishClosureTest {

  @get:Rule
  val composeRule = createComposeRule()

  private var db: LocalSchoolDatabase? = null

  private fun newInMemoryDb(): LocalSchoolDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
  }

  @After
  fun tearDown() {
    db?.close()
    db = null
  }

  @Test
  fun `dynamic demo seed dates align with launch date and preserve amounts scores and idempotency`() = runBlocking {
    val localDb = newInMemoryDb()
    // Fixed launch instant: 2027-03-15T10:00:00Z
    val fixedNowMs = 1805104800000L
    val expectedToday = DemoSeedDates.todayIso(fixedNowMs)
    val expectedYesterday = DemoSeedDates.offset(expectedToday, -1)
    val yearWindow = DemoSeedDates.currentIraqiAcademicYear(expectedToday)

    val schoolSeed = IraqiDemoSchoolSeeder(localDb.localSchoolDao(), { fixedNowMs }).ensureSeeded()
    assertTrue(schoolSeed.insertedNow)
    val schoolId = schoolSeed.schoolId

    P22AcademicDemoSeeder(localDb.p22SeedDao(), { fixedNowMs }).ensureSeeded(schoolId)
    assertTrue(P23AcademicRecordsDemoSeeder(localDb.p23SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))
    assertTrue(P24CalendarTasksDemoSeeder(localDb.p24SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))
    assertTrue(P25DemoSeeder(localDb.p25SeedDao(), { fixedNowMs }).ensureSeeded(schoolId, SchoolType.PRIVATE))
    assertTrue(P26DemoSeeder(localDb.p26SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))

    // Academic year matches enclosing Iraqi school year window
    val year = localDb.localSchoolDao().observeAcademicYears(schoolId).first().first()
    assertEquals(yearWindow.label, year.label)
    assertEquals(yearWindow.startDateIso, year.startDateIso)
    assertEquals(yearWindow.endDateIso, year.endDateIso)

    // Today attendance is populated with mixed statuses (2 present, 1 absent)
    val attendance = localDb.attendanceDao().observeAttendanceRecords(schoolId).first()
    val todayRows = attendance.filter { it.attendanceDateIso == expectedToday }
    val yesterdayRows = attendance.filter { it.attendanceDateIso == expectedYesterday }
    assertEquals(16, todayRows.size)
    assertEquals(16, yesterdayRows.size)
    assertTrue(todayRows.any { it.status == "PRESENT" })
    assertTrue(todayRows.any { it.status == "ABSENT" })

    // Exams stay inside dynamic academic year and preserve exact scores
    val exams = localDb.gradesExamsDao().observeExams(schoolId).first()
    assertTrue(exams.all { it.examDateIso >= yearWindow.startDateIso && it.examDateIso <= yearWindow.endDateIso })
    val mathGrades = localDb.gradesExamsDao().observeGradesForExam(schoolId, "exam_demo_math_locked").first()
    assertEquals(88.0, mathGrades.first { it.studentId == "std_demo_05" }.score, 0.001)
    assertEquals(74.0, mathGrades.first { it.studentId == "std_demo_06" }.score, 0.001)

    // Tasks have balanced mix: 1 overdue, 3 upcoming, 1 completed, 1 cancelled
    val tasks = localDb.schoolTaskDao().observeTasks(schoolId).first()
    assertEquals(1, tasks.count { it.status == TaskStatus.IN_PROGRESS.name && it.dueDateIso < expectedToday })
    assertEquals(3, tasks.count { (it.status == TaskStatus.NEW.name || it.status == TaskStatus.IN_PROGRESS.name) && it.dueDateIso > expectedToday })
    assertEquals(1, tasks.count { it.status == TaskStatus.COMPLETED.name })
    assertEquals(1, tasks.count { it.status == TaskStatus.CANCELLED.name })

    // Invoices preserve exact IQD amounts/statuses with mixed due dates
    val invoices = localDb.financeDao().observeInvoices(schoolId).first()
    val inv1 = invoices.first { it.id == "inv_demo_01" }
    val inv2 = invoices.first { it.id == "inv_demo_02" }
    val inv3 = invoices.first { it.id == "inv_demo_03" }
    assertEquals(700_000L, inv1.netAmountIqd)
    assertEquals(InvoiceStatus.PAID.name, inv1.status)
    assertEquals(900_000L, inv2.netAmountIqd)
    assertEquals(InvoiceStatus.PARTIALLY_PAID.name, inv2.status)
    assertTrue(inv2.dueDateIso > expectedToday)
    assertEquals(300_000L, inv3.netAmountIqd)
    assertEquals(InvoiceStatus.UNPAID.name, inv3.status)
    assertTrue(inv3.dueDateIso < expectedToday)

    // Office docs stay relative to launch date (1 overdue IN_REVIEW)
    val docs = localDb.digitalOfficeDao().observeDocuments(schoolId).first()
    val incoming = docs.first { it.id == "doc_demo_in_01" }
    val incomingDueDate = requireNotNull(incoming.dueDateIso)
    assertTrue(incomingDueDate < expectedToday)

    // Re-running seeders with a different date MUST NOT overwrite existing rows
    val laterMs = fixedNowMs + 30L * 86_400_000L
    assertFalse(IraqiDemoSchoolSeeder(localDb.localSchoolDao(), { laterMs }).ensureSeeded().insertedNow)
    assertFalse(P23AcademicRecordsDemoSeeder(localDb.p23SeedDao(), { laterMs }).ensureSeeded(schoolId))
    assertFalse(P24CalendarTasksDemoSeeder(localDb.p24SeedDao(), { laterMs }).ensureSeeded(schoolId))
    assertFalse(P25DemoSeeder(localDb.p25SeedDao(), { laterMs }).ensureSeeded(schoolId, SchoolType.PRIVATE))
    assertFalse(P26DemoSeeder(localDb.p26SeedDao(), { laterMs }).ensureSeeded(schoolId))
    val unchangedAttendance = localDb.attendanceDao().observeAttendanceRecords(schoolId).first()
    assertEquals(160, unchangedAttendance.size)
    assertEquals(16, unchangedAttendance.count { it.attendanceDateIso == expectedToday })
  }

  @Test
  fun `PRINCIPAL attendance priority stays within top 3 even when exams office and tasks are active`() {
    val fullMissingSnapshot = LocalDashboardSnapshot(
      role = SchoolRole.PRINCIPAL,
      schoolId = "school_test",
      todayIso = "2027-03-15",
      people = DashboardPeopleSummary(10, 5, unassignedActiveTeachers = 2),
      attendance = DashboardAttendanceSummary(0, 0, 0, 0, 0, null, "2027-03-14"),
      grades = DashboardGradesSummary(3, 1, 1, 1),
      office = DashboardOfficeSummary(4, pendingReviewDocuments = 2, overdueDocuments = 1, confidentialExcluded = false),
      tasks = DashboardTasksSummary(openTasks = 4, overdueTasks = 2, activeUpcomingEvents = 2),
    )
    val missingPriorities = buildTodayPriorities(fullMissingSnapshot)
    assertEquals(3, missingPriorities.size)
    assertTrue(missingPriorities.any { it.id == "principal_today_attendance_missing" })

    val fullAbsentSnapshot = fullMissingSnapshot.copy(
      attendance = DashboardAttendanceSummary(3, 2, 0, 1, 0, 66.7, "2027-03-15"),
    )
    val absentPriorities = buildTodayPriorities(fullAbsentSnapshot)
    assertEquals(3, absentPriorities.size)
    assertTrue(absentPriorities.any { it.id == "principal_today_absent" })
  }

  @Test
  fun `LocalAuditSystemTab hides legacy cloud button and diagnostics by default`() {
    val school = LocalSchoolInfo(
      id = "s_p0",
      code = "IRQ-P0",
      name = "مدرسة تجريبية",
      governorate = "بغداد",
      district = "الرصافة",
      educationDirectorate = "الرصافة",
      stageType = "MIXED",
      principalDisplayName = "المدير",
      isDemoData = true,
      seedVersion = 1,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L,
    )
    composeRule.setContent {
      IraqiSchoolPlatformTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          LocalAuditSystemTab(
            state = LocalFoundationUiState(
              isLoading = false,
              school = school,
              activeSession = LocalSessionSnapshot(activeRole = SchoolRole.PRINCIPAL),
            ),
            onSelectRole = {},
            onEditSchoolClick = {},
            onAddYearClick = {},
            onTestGuard = { _, _ -> },
            onOpenLegacyCloudFlow = {},
            onDismissBanner = {},
            selectedSection = SystemWorkspaceSection.DIAGNOSTICS,
            onSelectSection = {},
          )
        }
      }
    }
    composeRule.onNodeWithTag("open_legacy_cloud_flow_button").assertDoesNotExist()
    composeRule.onNodeWithTag("system_diagnostics_toggle").assertDoesNotExist()
  }

  @Test
  fun `LocalModulesTab clarifies public finance only for GOVERNMENT schools`() {
    val govSchool = LocalSchoolInfo(
      id = "s_gov",
      code = "IRQ-GOV",
      name = "مدرسة حكومية تجريبية",
      governorate = "بغداد",
      district = "الكرخ",
      educationDirectorate = "الكرخ",
      stageType = "MIXED",
      principalDisplayName = "المدير",
      isDemoData = true,
      seedVersion = 1,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L,
      schoolType = SchoolType.GOVERNMENT,
    )
    composeRule.setContent {
      IraqiSchoolPlatformTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          LocalModulesTab(
            state = LocalFoundationUiState(
              isLoading = false,
              school = govSchool,
              activeSession = LocalSessionSnapshot(activeRole = SchoolRole.PRINCIPAL),
            ),
            onOpenModule = {},
            onDismissBanner = {},
          )
        }
      }
    }
    composeRule.onNodeWithTag("local_modules_list")
      .performScrollToNode(hasTestTag("module_card_financial_management"))
    composeRule.onNodeWithText("مالية عامة فقط", substring = true).assertIsDisplayed()
  }
}
