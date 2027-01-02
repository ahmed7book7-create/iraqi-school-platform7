package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAttendanceRecordEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalDashboardRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.seed.DemoSeedDates
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.LocalDashboardState
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalModuleRequest
import com.iraqischool.platform.local.ui.screens.LocalHomeTab
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P13DashboardTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var db: LocalSchoolDatabase? = null
  private var scope: CoroutineScope? = null

  @After
  fun tearDown() {
    db?.close()
    scope?.cancel()
  }

  private fun createInMemoryDb(): LocalSchoolDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }

  private suspend fun seedAllDemoData(localDb: LocalSchoolDatabase): String {
    val foundationSeeder = IraqiDemoSchoolSeeder(localDb.localSchoolDao())
    val seedResult = foundationSeeder.ensureSeeded()
    P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(seedResult.schoolId)
    P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(seedResult.schoolId)
    P24CalendarTasksDemoSeeder(localDb.p24SeedDao()).ensureSeeded(seedResult.schoolId)
    P25DemoSeeder(localDb.p25SeedDao()).ensureSeeded(seedResult.schoolId)
    P26DemoSeeder(localDb.p26SeedDao()).ensureSeeded(seedResult.schoolId)
    P32TeacherLinksDemoSeeder(localDb).ensureSeeded(seedResult.schoolId)
    return seedResult.schoolId
  }

  private fun buildDashboardRepo(localDb: LocalSchoolDatabase, todayIso: String): LocalDashboardRepository =
    LocalDashboardRepository(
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
      todayIsoProvider = { todayIso },
    )

  @Test
  fun `six-role RBAC isolation matrix strictly isolates finance, TECH_ADMIN, and confidential office docs`() = runBlocking {
    val localDb = createInMemoryDb()
    val schoolId = seedAllDemoData(localDb)
    val repo = buildDashboardRepo(localDb, todayIso = "2026-12-23")

    // PRINCIPAL: full view including finance & confidential office docs
    val principal = repo.observeDashboard(schoolId, SchoolRole.PRINCIPAL).first()
    assertNotNull(principal.people?.activeStudents)
    assertNotNull(principal.people?.activeTeachers)
    assertNotNull(principal.attendance)
    assertNotNull(principal.grades)
    assertNotNull(principal.tasks)
    assertNotNull(principal.finance)
    assertNotNull(principal.office)
    assertFalse(principal.office!!.confidentialExcluded)
    assertNotNull(principal.education)
    assertNull(principal.system)

    // VICE_PRINCIPAL: academic + confidential office, NO finance
    val vice = repo.observeDashboard(schoolId, SchoolRole.VICE_PRINCIPAL).first()
    assertNotNull(vice.people?.activeStudents)
    assertNotNull(vice.attendance)
    assertNotNull(vice.grades)
    assertNotNull(vice.tasks)
    assertNull(vice.finance)
    assertNotNull(vice.office)
    assertFalse(vice.office!!.confidentialExcluded)
    assertTrue(vice.alerts.none { it.targetModule == SchoolModule.FINANCIAL_MANAGEMENT })

    // TEACHER: NO finance, NO office, NO teachers list
    val teacher = repo.observeDashboard(
      schoolId = schoolId,
      actorRole = SchoolRole.TEACHER,
      actorProfileId = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
    ).first()
    assertNotNull(teacher.attendance)
    assertNotNull(teacher.grades)
    assertNotNull(teacher.education)
    assertNotNull(teacher.tasks)
    assertNull(teacher.finance)
    assertNull(teacher.office)
    assertNull(teacher.people?.activeTeachers)

    // ADMIN_STAFF: NO finance, NO grades, NO education; confidential docs excluded
    val admin = repo.observeDashboard(schoolId, SchoolRole.ADMIN_STAFF).first()
    assertNotNull(admin.people?.activeStudents)
    assertNotNull(admin.attendance)
    assertNotNull(admin.office)
    assertTrue(admin.office!!.confidentialExcluded)
    assertNotNull(admin.tasks)
    assertNull(admin.grades)
    assertNull(admin.finance)
    assertNull(admin.education)

    // ACCOUNTANT: finance + non-confidential office + tasks; NO students/attendance/grades/education
    val accountant = repo.observeDashboard(schoolId, SchoolRole.ACCOUNTANT).first()
    assertNotNull(accountant.finance)
    assertNotNull(accountant.office)
    assertTrue(accountant.office!!.confidentialExcluded)
    assertNotNull(accountant.tasks)
    assertNull(accountant.people)
    assertNull(accountant.attendance)
    assertNull(accountant.grades)
    assertNull(accountant.education)

    // TECH_ADMIN: strictly NO students, attendance, grades, finance, education; confidential docs excluded
    val tech = repo.observeDashboard(schoolId, SchoolRole.TECH_ADMIN).first()
    assertNull(tech.people?.activeStudents)
    assertNotNull(tech.people?.activeTeachers)
    assertNull(tech.attendance)
    assertNull(tech.grades)
    assertNull(tech.finance)
    assertNull(tech.education)
    assertNotNull(tech.system)
    assertTrue(tech.office!!.confidentialExcluded)
    assertTrue(principal.office.visibleDocuments >= tech.office.visibleDocuments)
  }

  @Test
  fun `dashboard metrics match seeded Room records and handle missing today attendance honestly`() = runBlocking {
    val localDb = createInMemoryDb()
    val schoolId = seedAllDemoData(localDb)
    val today = DemoSeedDates.todayIso(System.currentTimeMillis())
    val yesterday = DemoSeedDates.offset(today, -1)
    val twoDaysLater = DemoSeedDates.offset(today, 2)
    val repo = buildDashboardRepo(localDb, todayIso = twoDaysLater)

    // Two days after seeding, seeded attendance ends at `today` -> todayRatePercent MUST be null (not fake 0%).
    val principalNoToday = repo.observeDashboard(schoolId, SchoolRole.PRINCIPAL).first()
    val expectedActiveStudents = localDb.studentDao().observeStudents(schoolId).first()
      .count { !it.isArchived && it.enrollmentStatus == "ACTIVE" }
    val expectedActiveTeachers = localDb.teacherDao().observeTeachers(schoolId).first()
      .count { !it.isArchived && it.employmentStatus == "ACTIVE" }
    assertEquals(expectedActiveStudents, principalNoToday.people?.activeStudents)
    assertEquals(expectedActiveTeachers, principalNoToday.people?.activeTeachers)
    assertEquals(0, principalNoToday.attendance?.todayTotal)
    assertNull(principalNoToday.attendance?.todayRatePercent)
    assertEquals(today, principalNoToday.attendance?.latestRecordedDateIso)

    // On `yesterday`, dashboard breakdown must match Room attendance rows for that date.
    val yesterdayAttendance = localDb.attendanceDao().observeAttendanceRecords(schoolId).first()
      .filter { it.attendanceDateIso == yesterday }
    val expPresent = yesterdayAttendance.count { it.status == "PRESENT" }
    val expLate = yesterdayAttendance.count { it.status == "LATE" }
    val expAbsent = yesterdayAttendance.count { it.status == "ABSENT" }
    val expExcused = yesterdayAttendance.count { it.status == "EXCUSED" }
    val expRate = ((expPresent + expLate).toDouble() / yesterdayAttendance.size.toDouble()) * 100.0
    val repoOnSeedDay = buildDashboardRepo(localDb, todayIso = yesterday)
    val principalOnSeedDay = repoOnSeedDay.observeDashboard(schoolId, SchoolRole.PRINCIPAL).first()
    assertEquals(yesterdayAttendance.size, principalOnSeedDay.attendance?.todayTotal)
    assertEquals(expPresent, principalOnSeedDay.attendance?.todayPresent)
    assertEquals(expLate, principalOnSeedDay.attendance?.todayLate)
    assertEquals(expAbsent, principalOnSeedDay.attendance?.todayAbsent)
    assertEquals(expExcused, principalOnSeedDay.attendance?.todayExcused)
    assertEquals(expRate, principalOnSeedDay.attendance!!.todayRatePercent!!, 0.1)

    // Confidential office documents excluded for ADMIN_STAFF & TECH_ADMIN.
    val allDocs = localDb.digitalOfficeDao().observeDocuments(schoolId).first()
    val confidentialCount = allDocs.count { it.isConfidential }
    assertTrue("Seeded data should contain at least one confidential doc", confidentialCount > 0)
    val admin = repoOnSeedDay.observeDashboard(schoolId, SchoolRole.ADMIN_STAFF).first()
    assertEquals(allDocs.size, principalOnSeedDay.office?.visibleDocuments)
    assertEquals(allDocs.size - confidentialCount, admin.office?.visibleDocuments)

    // Check exams breakdown matches DB directly.
    val activeExams = localDb.gradesExamsDao().observeExams(schoolId).first().filter { !it.isArchived }
    assertEquals(activeExams.size, principalOnSeedDay.grades?.activeExams)
    assertEquals(
      activeExams.count { it.workflowStatus == "UNDER_REVIEW" },
      principalOnSeedDay.grades?.awaitingApprovalCount,
    )
  }

  @Test
  fun `empty database produces real zeros and null attendance rate without NaN or errors`() = runBlocking {
    val localDb = createInMemoryDb()
    val seedResult = IraqiDemoSchoolSeeder(localDb.localSchoolDao()).ensureSeeded()
    val repo = buildDashboardRepo(localDb, todayIso = "2026-12-23")

    val principal = repo.observeDashboard(seedResult.schoolId, SchoolRole.PRINCIPAL).first()
    assertEquals(0, principal.people?.activeStudents)
    assertEquals(0, principal.people?.activeTeachers)
    assertEquals(0, principal.attendance?.todayTotal)
    assertNull(principal.attendance?.todayRatePercent)
    assertNull(principal.attendance?.latestRecordedDateIso)
    assertEquals(0, principal.grades?.activeExams)
    assertEquals(0, principal.tasks?.openTasks)
    assertEquals(0L, principal.finance?.netBalanceIqd)
    assertEquals(0L, principal.finance?.totalOutstandingIqd)
    assertEquals(0, principal.office?.visibleDocuments)

    // Insert one attendance row for today and confirm immediate live denominator.
    val yearId = localDb.localSchoolDao().observeAcademicYears(seedResult.schoolId).first().first().id
    P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(seedResult.schoolId)
    val student = localDb.studentDao().observeStudents(seedResult.schoolId).first().first()
    localDb.attendanceDao().insertRecord(
      LocalAttendanceRecordEntity(
        id = "att_live_test_1",
        schoolId = seedResult.schoolId,
        academicYearId = yearId,
        gradeLevelId = student.gradeLevelId,
        sectionId = student.sectionId,
        studentId = student.id,
        attendanceDateIso = "2026-12-23",
        status = AttendanceStatus.PRESENT.name,
        note = "",
        recordedByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
        recordedByRole = SchoolRole.TEACHER.name,
        isDemoData = false,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
      ),
    )
    val refreshed = repo.observeDashboard(seedResult.schoolId, SchoolRole.PRINCIPAL).first()
    assertEquals(1, refreshed.attendance?.todayTotal)
    assertEquals(100.0, refreshed.attendance!!.todayRatePercent!!, 0.01)
  }

  @Test
  fun `switching role in ViewModel clears stale dashboard snapshot and hides unauthorized data`() = runBlocking {
    val localDb = createInMemoryDb()
    seedAllDemoData(localDb)
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "p13_session_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    val foundationRepo = LocalSchoolFoundationRepository(
      localDb.localSchoolDao(),
      IraqiDemoSchoolSeeder(localDb.localSchoolDao()),
    )
    val dashRepo = buildDashboardRepo(localDb, todayIso = "2026-12-20")
    val viewModel = com.iraqischool.platform.local.ui.LocalFoundationViewModel(
      repository = foundationRepo,
      sessionManager = sessionManager,
      dashboardRepository = dashRepo,
    )

    val deadline1 = System.currentTimeMillis() + 5_000L
    while (System.currentTimeMillis() < deadline1) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      val ds = viewModel.uiState.value.dashboardState
      if (ds is LocalDashboardState.Ready && ds.snapshot.role == SchoolRole.PRINCIPAL) break
      Thread.sleep(20L)
    }
    val initialState = viewModel.uiState.value.dashboardState as LocalDashboardState.Ready
    assertEquals(SchoolRole.PRINCIPAL, initialState.snapshot.role)
    assertNotNull(initialState.snapshot.finance)

    viewModel.switchRole(SchoolRole.TECH_ADMIN)
    // Immediately after switch invocation, old snapshot must be cleared (Loading) or already TECH_ADMIN.
    val immediateState = viewModel.uiState.value.dashboardState
    assertTrue(
      immediateState is LocalDashboardState.Loading ||
        (immediateState is LocalDashboardState.Ready && immediateState.snapshot.role == SchoolRole.TECH_ADMIN),
    )

    val deadline2 = System.currentTimeMillis() + 5_000L
    while (System.currentTimeMillis() < deadline2) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      val ds = viewModel.uiState.value.dashboardState
      if (ds is LocalDashboardState.Ready && ds.snapshot.role == SchoolRole.TECH_ADMIN) break
      Thread.sleep(20L)
    }
    val techState = viewModel.uiState.value.dashboardState as LocalDashboardState.Ready
    assertEquals(SchoolRole.TECH_ADMIN, techState.snapshot.role)
    assertNull(techState.snapshot.finance)
    assertNull(techState.snapshot.people?.activeStudents)
    assertNull(techState.snapshot.attendance)
    assertNull(techState.snapshot.grades)
  }

  @Test
  fun `HomeTab renders Loading, Error with retry, RTL Light-Dark KPIs, finance summary for PRINCIPAL, and deep-link navigation`() {
    runBlocking {
    val localDb = createInMemoryDb()
    val schoolId = seedAllDemoData(localDb)
    val repo = buildDashboardRepo(localDb, todayIso = "2026-12-20")
    val principalSnap = repo.observeDashboard(schoolId, SchoolRole.PRINCIPAL).first()
    val techSnap = repo.observeDashboard(schoolId, SchoolRole.TECH_ADMIN).first()

    val demoSchool = LocalSchoolInfo(
      id = schoolId,
      code = "BGW-01",
      name = "مدرسة النور التجريبية",
      governorate = "بغداد",
      district = "الرصافة",
      educationDirectorate = "الرصافة الأولى",
      stageType = "ابتدائية",
      principalDisplayName = "أ. سارة علي",
      isDemoData = true,
      seedVersion = 1,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L,
    )

    var uiState by mutableStateOf(
      LocalFoundationUiState(
        isLoading = false,
        school = demoSchool,
        activeSession = LocalSessionSnapshot(activeRole = SchoolRole.PRINCIPAL),
        dashboardState = LocalDashboardState.Loading,
      ),
    )
    var useDark by mutableStateOf(false)
    var retried = false
    var lastRequest: LocalModuleRequest? = null

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme(darkTheme = useDark) {
          LocalHomeTab(
            state = uiState,
            onOpenModule = { lastRequest = LocalModuleRequest(it) },
            onBrowseAllModules = {},
            onDismissBanner = {},
            onOpenModuleRequest = { lastRequest = it },
            onRetryDashboard = { retried = true },
          )
        }
      }
    }

    // 1. Loading state
    composeRule.onNodeWithTag("dashboard_loading_state").assertIsDisplayed()

    // 2. Error state + retry
    composeRule.runOnIdle {
      uiState = uiState.copy(dashboardState = LocalDashboardState.Error("تعذر الوصول مؤقتاً."))
    }
    composeRule.onNodeWithTag("dashboard_error_state").assertIsDisplayed()
    composeRule.onNodeWithText("إعادة المحاولة").performClick()
    assertTrue(retried)

    // 3. Ready PRINCIPAL in Light RTL + Finance card + KPI deep link
    composeRule.runOnIdle {
      uiState = uiState.copy(dashboardState = LocalDashboardState.Ready(principalSnap))
    }
    composeRule.onNodeWithTag("dashboard_kpi_grid").assertIsDisplayed()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_finance_summary_card"))
    composeRule.onNodeWithTag("dashboard_finance_summary_card").assertIsDisplayed()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_kpi_slot_tasks"))
    composeRule.onNodeWithTag("dashboard_kpi_slot_tasks").performClick()
    assertEquals(SchoolModule.CALENDAR_TASKS, lastRequest?.module)
    assertEquals(1, lastRequest?.initialTabIndex)

    // 4. Switch to TECH_ADMIN in Dark RTL -> NO finance card, NO student/attendance/grade KPIs, tech scope visible
    composeRule.runOnIdle {
      useDark = true
      uiState = uiState.copy(
        activeSession = LocalSessionSnapshot(activeRole = SchoolRole.TECH_ADMIN),
        dashboardState = LocalDashboardState.Ready(techSnap),
      )
    }
    composeRule.onNodeWithTag("dashboard_finance_summary_card").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_kpi_slot_students").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_kpi_slot_attendance").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_kpi_slot_grades").assertDoesNotExist()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_tech_admin_scope_card"))
    composeRule.onNodeWithTag("dashboard_tech_admin_scope_card").assertIsDisplayed()
    }
  }
}
