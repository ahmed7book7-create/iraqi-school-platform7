package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.attendance.AttendanceScreen
import com.iraqischool.platform.local.ui.attendance.AttendanceViewModel
import com.iraqischool.platform.local.ui.grades.GradesExamsScreen
import com.iraqischool.platform.local.ui.grades.GradesExamsViewModel
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P23ScreensUiTest {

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

  private data class Harness(
    val schoolId: String,
    val sessionManager: LocalSessionManager,
    val schoolRepo: SchoolAdminRepository,
    val studentRepo: StudentManagementRepository,
    val attendanceRepo: AttendanceRepository,
    val gradesRepo: GradesExamsRepository,
  )

  private fun createHarness(initialRole: SchoolRole): Harness {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "p23_ui_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    val foundationRepo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), IraqiDemoSchoolSeeder(localDb.localSchoolDao()))
    val schoolId = runBlocking {
      val seed = foundationRepo.ensureDemoSchoolSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(seed.schoolId)
      P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(seed.schoolId)
      P32TeacherLinksDemoSeeder(localDb).ensureSeeded(seed.schoolId)
      val profileId = if (initialRole == SchoolRole.TEACHER) {
        P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
      } else {
        IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID
      }
      sessionManager.switchRole(initialRole, profileId, seed.schoolId)
      seed.schoolId
    }
    val scopeResolver = TeacherScopeResolver(localDb.localSchoolDao(), localDb.teacherDao())
    return Harness(
      schoolId = schoolId,
      sessionManager = sessionManager,
      schoolRepo = SchoolAdminRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao(), localDb.studentDao(), teacherScopeResolver = scopeResolver),
      studentRepo = StudentManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao(), teacherScopeResolver = scopeResolver),
      attendanceRepo = AttendanceRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao(), localDb.attendanceDao(), teacherScopeResolver = scopeResolver),
      gradesRepo = GradesExamsRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao(), localDb.gradesExamsDao(), teacherScopeResolver = scopeResolver),
    )
  }

  private fun waitUntil(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.waitForIdle()
      if (predicate()) return
      Thread.sleep(20L)
    }
    org.robolectric.shadows.ShadowLooper.idleMainLooper()
    composeRule.waitForIdle()
    check(predicate()) { "Timed out waiting for Compose UI state." }
  }

  @Test
  fun `AttendanceScreen shows stats for TEACHER and denies TECH_ADMIN and ACCOUNTANT`() {
    val h = createHarness(SchoolRole.TEACHER)
    val vm = AttendanceViewModel(h.attendanceRepo, h.schoolRepo, h.studentRepo, h.sessionManager)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          AttendanceScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.records.isNotEmpty() }
    composeRule.onNodeWithTag("persistent_demo_disclaimer_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("attendance_stats_card").assertIsDisplayed()
    composeRule.onNodeWithTag("add_attendance_fab").assertIsDisplayed()

    runBlocking { h.sessionManager.switchRole(SchoolRole.TECH_ADMIN, "prof_tech", h.schoolId) }
    waitUntil { vm.uiState.value.deniedMessageAr != null }
    composeRule.onNodeWithTag("attendance_access_denied").assertIsDisplayed()
    composeRule.onNodeWithTag("add_attendance_fab").assertDoesNotExist()

    runBlocking { h.sessionManager.switchRole(SchoolRole.ACCOUNTANT, "prof_acc", h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.ACCOUNTANT && vm.uiState.value.deniedMessageAr != null }
    composeRule.onNodeWithTag("attendance_access_denied").assertIsDisplayed()
  }

  @Test
  fun `GradesExamsScreen enforces locked state, approval button RBAC, and denies TECH_ADMIN`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = GradesExamsViewModel(h.gradesRepo, h.schoolRepo, h.studentRepo, h.sessionManager)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          GradesExamsScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.exams.isNotEmpty() }
    composeRule.onNodeWithTag("persistent_demo_disclaimer_banner").assertIsDisplayed()

    // Open review exam -> approve button visible for PRINCIPAL
    composeRule.onNodeWithTag("exam_card_exam_demo_arab_review").performClick()
    waitUntil { vm.uiState.value.selectedExamId == "exam_demo_arab_review" && vm.uiState.value.selectedExamGrades.isNotEmpty() }
    composeRule.onNodeWithTag("approve_lock_exam_button").assertIsDisplayed()

    // Switch to TEACHER (assigned Arabic teacher tchr_demo_02) -> approve button disappears
    runBlocking { h.sessionManager.switchRole(SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID, h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.TEACHER }
    composeRule.onNodeWithTag("approve_lock_exam_button").assertDoesNotExist()

    // Switch to TECH_ADMIN -> entire module denied
    runBlocking { h.sessionManager.switchRole(SchoolRole.TECH_ADMIN, "prof_tech", h.schoolId) }
    waitUntil { vm.uiState.value.deniedMessageAr != null }
    composeRule.onNodeWithTag("grades_access_denied").assertIsDisplayed()
  }
}
