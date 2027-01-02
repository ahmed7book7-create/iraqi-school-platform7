package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalDashboardRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.model.DashboardAttendanceSummary
import com.iraqischool.platform.local.model.DashboardFinanceSummary
import com.iraqischool.platform.local.model.DashboardGradesSummary
import com.iraqischool.platform.local.model.DashboardPeopleSummary
import com.iraqischool.platform.local.model.DashboardSystemSummary
import com.iraqischool.platform.local.model.DashboardTasksSummary
import com.iraqischool.platform.local.model.LocalDashboardSnapshot
import com.iraqischool.platform.local.model.LocalDashboardState
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalModuleRegistry
import com.iraqischool.platform.local.ui.LocalModuleRequest
import com.iraqischool.platform.local.ui.screens.LocalHomeTab
import com.iraqischool.platform.local.ui.screens.LocalModulesTab
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P15DashboardAndModulesHubTest {

  @get:Rule
  val composeRule = createComposeRule()

  private var db: LocalSchoolDatabase? = null

  @After
  fun tearDown() {
    db?.close()
  }

  private val demoSchool = LocalSchoolInfo(
    id = "school_test_p15",
    code = "BGW-15",
    name = "ثانوية دجلة النموذجية",
    governorate = "بغداد",
    district = "الكرادة",
    educationDirectorate = "الرصافة الثانية",
    stageType = "ثانوية",
    principalDisplayName = "أ. كريم حسن",
    isDemoData = true,
    seedVersion = 1,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L,
  )

  private fun createSeededDbAndRepo(): Pair<String, LocalDashboardRepository> = runBlocking {
    val localDb = Room.inMemoryDatabaseBuilder(
      ApplicationProvider.getApplicationContext<Context>(),
      LocalSchoolDatabase::class.java,
    ).allowMainThreadQueries().build().also { db = it }
    val seedResult = IraqiDemoSchoolSeeder(localDb.localSchoolDao()).ensureSeeded()
    P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(seedResult.schoolId)
    P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(seedResult.schoolId)
    P24CalendarTasksDemoSeeder(localDb.p24SeedDao()).ensureSeeded(seedResult.schoolId)
    P25DemoSeeder(localDb.p25SeedDao()).ensureSeeded(seedResult.schoolId)
    P26DemoSeeder(localDb.p26SeedDao()).ensureSeeded(seedResult.schoolId)
    P32TeacherLinksDemoSeeder(localDb).ensureSeeded(seedResult.schoolId)

    val repo = LocalDashboardRepository(
      schoolDao = localDb.localSchoolDao(),
      structureDao = localDb.schoolStructureDao(),
      teacherDao = localDb.teacherDao(),
      studentDao = localDb.studentDao(),
      attendanceDao = localDb.attendanceDao(),
      gradesDao = localDb.gradesExamsDao(),
      calendarDao = localDb.calendarEventDao(),
      taskDao = localDb.schoolTaskDao(),
      financeDao = localDb.financeDao(),
      toolsDao = localDb.educationalToolsDao(),
      officeDao = localDb.digitalOfficeDao(),
      teacherScopeResolver = TeacherScopeResolver(localDb.localSchoolDao(), localDb.teacherDao()),
      todayIsoProvider = { "2026-12-23" },
    )
    seedResult.schoolId to repo
  }

  @Test
  fun `six roles on HomeTab enforce RBAC isolation, honest accountant hero, and zero phase labels`() {
    runBlocking {
    val (schoolId, repo) = createSeededDbAndRepo()
    val snapshots = SchoolRole.entries.associateWith { role ->
      val actorProfileId = if (role == SchoolRole.TEACHER) {
        P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
      } else {
        null
      }
      repo.observeDashboard(schoolId, role, actorProfileId).first()
    }

    var currentRole by mutableStateOf(SchoolRole.PRINCIPAL)
    var useDark by mutableStateOf(false)
    var calmMode by mutableStateOf(false)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme(darkTheme = useDark, calmMode = calmMode) {
          LocalHomeTab(
            state = LocalFoundationUiState(
              isLoading = false,
              school = demoSchool,
              activeSession = LocalSessionSnapshot(activeRole = currentRole),
              dashboardState = LocalDashboardState.Ready(snapshots.getValue(currentRole)),
            ),
            onOpenModule = {},
            onBrowseAllModules = {},
            onDismissBanner = {},
          )
        }
      }
    }

    // PRINCIPAL: hero ring (honest — on 2026-12-23), exams stepper, teacher coverage, flat finance summary
    composeRule.onNodeWithTag("local_school_header_card").assertIsDisplayed()
    composeRule.onNodeWithTag("hero_trailing_ring").assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_kpi_grid").assertIsDisplayed()
    composeRule.onAllNodesWithText("المهام المفتوحة بالمدرسة", substring = true).assertCountEquals(1)
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_exams_progress_card"))
    composeRule.onNodeWithTag("dashboard_exams_progress_card").assertIsDisplayed()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_teacher_coverage_card"))
    composeRule.onNodeWithTag("dashboard_teacher_coverage_card").assertIsDisplayed()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_finance_summary_card"))
    composeRule.onNodeWithTag("dashboard_finance_summary_card").assertIsDisplayed()
    composeRule.onAllNodesWithText("P2.2", substring = true).assertCountEquals(0)
    composeRule.onAllNodesWithText("P2.6", substring = true).assertCountEquals(0)

    // Suspended/disabled seals MUST never appear
    composeRule.onAllNodesWithText("اكتمال رصد حضور اليوم", substring = true).assertCountEquals(0)
    composeRule.onAllNodesWithText("دفتر درجات معتمد فصلياً", substring = true).assertCountEquals(0)

    // VICE_PRINCIPAL: no finance
    composeRule.runOnIdle { currentRole = SchoolRole.VICE_PRINCIPAL }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dashboard_finance_summary_card").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_accountant_breakdown_card").assertDoesNotExist()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("hero_trailing_ring"))
    composeRule.onNodeWithTag("hero_trailing_ring").assertIsDisplayed()

    // TEACHER: no finance, no teachers coverage card, no office
    composeRule.runOnIdle { currentRole = SchoolRole.TEACHER }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dashboard_finance_summary_card").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_teacher_coverage_card").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_kpi_slot_office").assertDoesNotExist()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_kpi_slot_edu_tools"))
    composeRule.onNodeWithTag("dashboard_kpi_slot_edu_tools").assertIsDisplayed()

    // ADMIN_STAFF: no finance, no grades progress
    composeRule.runOnIdle { currentRole = SchoolRole.ADMIN_STAFF }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dashboard_finance_summary_card").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_exams_progress_card").assertDoesNotExist()

    // ACCOUNTANT: executive balance in hero (NO fake % ring), flat breakdown card, NO students/attendance/grades
    composeRule.runOnIdle {
      currentRole = SchoolRole.ACCOUNTANT
      useDark = true
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("hero_accountant_balance"))
    composeRule.onNodeWithTag("hero_accountant_balance").assertIsDisplayed()
    composeRule.onNodeWithTag("hero_trailing_ring").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_kpi_slot_students").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_kpi_slot_attendance").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_kpi_slot_grades").assertDoesNotExist()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_accountant_breakdown_card"))
    composeRule.onNodeWithTag("dashboard_accountant_breakdown_card").assertIsDisplayed()

    // TECH_ADMIN in Calm Mode: system scope visible, ZERO students/attendance/grades/finance
    composeRule.runOnIdle {
      currentRole = SchoolRole.TECH_ADMIN
      calmMode = true
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dashboard_kpi_slot_students").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_kpi_slot_attendance").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_kpi_slot_grades").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_finance_summary_card").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_accountant_breakdown_card").assertDoesNotExist()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_tech_admin_scope_card"))
    composeRule.onNodeWithTag("dashboard_tech_admin_scope_card").assertIsDisplayed()
    }
  }

  @Test
  fun `provable institutional seals hide on empty DB and appear strictly when proven`() {
    val emptySnapshot = LocalDashboardSnapshot(
      role = SchoolRole.PRINCIPAL,
      schoolId = demoSchool.id,
      todayIso = "2026-12-23",
      people = DashboardPeopleSummary(activeStudents = 0, activeTeachers = 0, unassignedActiveTeachers = 0),
      attendance = DashboardAttendanceSummary(0, 0, 0, 0, 0, null, null),
      grades = DashboardGradesSummary(0, 0, 0, 0),
      tasks = DashboardTasksSummary(openTasks = 0, overdueTasks = 0, activeUpcomingEvents = 0, eligibleTasksCount = 0),
      finance = DashboardFinanceSummary(
        totalRevenueIqd = 0L,
        totalExpensesIqd = 0L,
        netBalanceIqd = 0L,
        totalOutstandingIqd = 0L,
        unpaidOrPartialInvoicesCount = 0,
        overdueInvoicesCount = 0,
        activeInvoicesCount = 0,
        activeInvoicesUnpaidOrPartialCount = 0,
        activeInvoicesOverdueCount = 0,
      ),
    )

    val provenSnapshot = LocalDashboardSnapshot(
      role = SchoolRole.PRINCIPAL,
      schoolId = demoSchool.id,
      todayIso = "2026-12-23",
      people = DashboardPeopleSummary(activeStudents = 120, activeTeachers = 10, unassignedActiveTeachers = 0),
      attendance = DashboardAttendanceSummary(0, 0, 0, 0, 0, null, "2026-12-21"),
      grades = DashboardGradesSummary(activeExams = 4, draftExams = 1, underReviewExams = 1, approvedLockedExams = 2),
      tasks = DashboardTasksSummary(openTasks = 3, overdueTasks = 0, activeUpcomingEvents = 2, eligibleTasksCount = 5),
      finance = DashboardFinanceSummary(
        totalRevenueIqd = 5_000_000L,
        totalExpensesIqd = 2_000_000L,
        netBalanceIqd = 3_000_000L,
        totalOutstandingIqd = 750_000L,
        unpaidOrPartialInvoicesCount = 2,
        overdueInvoicesCount = 0,
        activeInvoicesCount = 4,
        activeInvoicesUnpaidOrPartialCount = 2,
        activeInvoicesOverdueCount = 0,
      ),
      system = null,
    )

    var snapshot by mutableStateOf(emptySnapshot)
    var openedRequest: LocalModuleRequest? = null

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LocalHomeTab(
            state = LocalFoundationUiState(
              isLoading = false,
              school = demoSchool,
              activeSession = LocalSessionSnapshot(activeRole = SchoolRole.PRINCIPAL),
              dashboardState = LocalDashboardState.Ready(snapshot),
            ),
            onOpenModule = { openedRequest = LocalModuleRequest(it) },
            onBrowseAllModules = {},
            onDismissBanner = {},
            onOpenModuleRequest = { openedRequest = it },
          )
        }
      }
    }

    // On empty DB: NO seals, NO fake 0% — all 4 uncomputable slots show honest "—"
    // (after P-04 moved quick actions above the KPI/rings zone, teacher coverage sits below the fold)
    composeRule.onNodeWithTag("dashboard_seals_section").assertDoesNotExist()
    composeRule.onAllNodesWithTag("institutional_seal_badge").assertCountEquals(0)
    composeRule.onAllNodesWithText("—").assertCountEquals(3) // Hero ring + attendance KPI + exams ring
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_teacher_coverage_card"))
    composeRule.onNodeWithTag("dashboard_teacher_coverage_card")
      .assert(hasAnyDescendant(hasText("—"))) // 4th honest "—" (teacher ring)

    // On strictly proven snapshot: all 3 approved seals render
    composeRule.runOnIdle { snapshot = provenSnapshot }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_seals_section"))
    composeRule.onNodeWithTag("dashboard_seals_section").assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_seal_zero_overdue_tasks").assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_seal_full_assignment").assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_seal_disciplined_finance").assertIsDisplayed()
    composeRule.onAllNodesWithTag("institutional_seal_badge").assertCountEquals(3)

    // Verify Browse CTA touch target >= 48.dp
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("home_browse_modules_button"))
    assertTrue(composeRule.onNodeWithTag("home_browse_modules_button").getUnclippedBoundsInRoot().height >= 48.dp)

    // Clicking teacher coverage card deep-links to TEACHER_MANAGEMENT
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_teacher_coverage_card"))
    composeRule.onNodeWithTag("dashboard_teacher_coverage_card").performClick()
    assertEquals(SchoolModule.TEACHER_MANAGEMENT, openedRequest?.module)
  }

  @Test
  fun `ModulesTab displays four domains, all ten cards, role counts, search filter, and 2x fontScale safety`() {
    var activeRole by mutableStateOf(SchoolRole.TEACHER)
    var openedModule: SchoolModule? = null

    composeRule.setContent {
      val baseDensity = LocalDensity.current
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
      ) {
        IraqiSchoolPlatformTheme(darkTheme = false, calmMode = false) {
          LocalModulesTab(
            state = LocalFoundationUiState(
              isLoading = false,
              school = demoSchool,
              activeSession = LocalSessionSnapshot(activeRole = activeRole),
            ),
            onOpenModule = { openedModule = it },
            onDismissBanner = {},
          )
        }
      }
    }

    val teacherAllowed = LocalModuleRegistry.ALL_MODULES.count {
      LocalPermissionPolicy.canViewModule(SchoolRole.TEACHER, it.module)
    }
    val teacherRestricted = SchoolModule.entries.size - teacherAllowed

    composeRule.onNodeWithTag("modules_role_summary_card").assertIsDisplayed()
    composeRule.onNodeWithText("المتاحة ($teacherAllowed)").assertIsDisplayed()
    composeRule.onNodeWithText("المقيّدة ($teacherRestricted)").assertIsDisplayed()

    // Touch targets on filter chips >= 48.dp even at 2.0x fontScale
    val allH = composeRule.onNodeWithTag("modules_filter_all").getUnclippedBoundsInRoot().height
    val allowedH = composeRule.onNodeWithTag("modules_filter_allowed").getUnclippedBoundsInRoot().height
    val restrictedH = composeRule.onNodeWithTag("modules_filter_restricted").getUnclippedBoundsInRoot().height
    assertTrue("modules_filter_all height was $allH", allH >= 47.9.dp)
    assertTrue("modules_filter_allowed height was $allowedH", allowedH >= 47.9.dp)
    assertTrue("modules_filter_restricted height was $restrictedH", restrictedH >= 47.9.dp)

    // Scroll through all 4 domain headers and confirm all 10 cards exist
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("module_category_academic_school"))
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("module_category_daily_followup_calendar"))
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("module_category_admin_finance"))
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("module_category_oversight_analytics"))
    SchoolModule.entries.forEach { module ->
      composeRule.onNodeWithTag("local_modules_list")
        .performScrollToNode(hasTestTag("module_card_${module.name.lowercase(Locale.ROOT)}"))
    }

    // Filter restricted -> FINANCIAL_MANAGEMENT appears
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("modules_filter_restricted"))
    composeRule.onNodeWithTag("modules_filter_restricted").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("local_modules_list")
      .performScrollToNode(hasTestTag("module_card_financial_management"))
    composeRule.onNodeWithTag("module_card_financial_management").assertIsDisplayed()

    // Search with no match -> GamifiedEmptyState + reset button restores full list
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("modules_search_input"))
    composeRule.onNodeWithTag("modules_search_input").performTextInput("عبارة_غير_موجودة_123")
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("gamified_empty_state").assertIsDisplayed()
    composeRule.onNodeWithTag("gamified_empty_state_action").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("module_card_school_management"))
    composeRule.onNodeWithTag("module_card_school_management").performClick()
    assertEquals(SchoolModule.SCHOOL_MANAGEMENT, openedModule)
  }
}
