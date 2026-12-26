package com.iraqischool.platform

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAlertDialogRenderer
import com.iraqischool.platform.local.ui.grades.GradesExamsScreen
import com.iraqischool.platform.local.ui.grades.GradesExamsViewModel
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class P16BGradesExamsUiTest {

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
      produceFile = { File(tempFolder.root, "p16b_grades_${System.nanoTime()}.preferences_pb") },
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
    check(predicate()) { "Timed out waiting for GradesExams UI state." }
  }

  @Test
  fun `All six roles obey RBAC matrix and exam detail shows honest stepper and lock notice`() {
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
    composeRule.onNodeWithTag("exams_overview_card").assertIsDisplayed()
    composeRule.onNodeWithTag("exams_locked_ratio_ring").assertIsDisplayed()

    // Open UNDER_REVIEW exam -> check 3-step JourneyStepper, ProgressRing, lock notice, approve button
    composeRule.onNodeWithTag("exam_card_exam_demo_arab_review").performScrollTo().performClick()
    waitUntil { vm.uiState.value.selectedExamId == "exam_demo_arab_review" && vm.uiState.value.selectedExamGrades.isNotEmpty() }
    composeRule.onNodeWithTag("exam_workflow_stepper").assertIsDisplayed()
    composeRule.onNodeWithTag("exam_grading_progress_ring").assertIsDisplayed()
    composeRule.onNodeWithTag("exam_rbac_lock_notice").assertIsDisplayed()
    composeRule.onNodeWithTag("approve_lock_exam_button").assertIsDisplayed().assertHeightIsAtLeast(47.9.dp)

    // VICE_PRINCIPAL also sees approve_lock_exam_button
    runBlocking { h.sessionManager.switchRole(SchoolRole.VICE_PRINCIPAL, "prof_vp", h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.VICE_PRINCIPAL }
    composeRule.onNodeWithTag("approve_lock_exam_button").assertIsDisplayed()

    // TEACHER (assigned Arabic teacher tchr_demo_02) can view exam_demo_arab_review but cannot approve/lock
    runBlocking { h.sessionManager.switchRole(SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID, h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.TEACHER }
    composeRule.onNodeWithTag("approve_lock_exam_button").assertDoesNotExist()
    composeRule.onNodeWithTag("exam_rbac_lock_notice").assertIsDisplayed()

    // ADMIN_STAFF, ACCOUNTANT, TECH_ADMIN denied
    listOf(SchoolRole.ADMIN_STAFF, SchoolRole.ACCOUNTANT, SchoolRole.TECH_ADMIN).forEach { role ->
      runBlocking { h.sessionManager.switchRole(role, "prof_${role.name}", h.schoolId) }
      waitUntil { vm.uiState.value.activeRole == role && vm.uiState.value.deniedMessageAr != null }
      composeRule.onNodeWithTag("grades_access_denied").assertIsDisplayed()
    }
  }

  @Test
  fun `Workflow transitions draft to review to locked and reopen with reason work cleanly`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = GradesExamsViewModel(h.gradesRepo, h.schoolRepo, h.studentRepo, h.sessionManager)

    composeRule.setContent {
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalAlertDialogRenderer provides { _, title, text, confirmButton, dismissButton ->
          Surface {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              title()
              text()
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dismissButton()
                confirmButton()
              }
            }
          }
        },
      ) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          GradesExamsScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.exams.isNotEmpty() }
    // Open DRAFT exam
    composeRule.onNodeWithTag("exam_card_exam_demo_sci_draft").performScrollTo().performClick()
    waitUntil { vm.uiState.value.selectedExamId == "exam_demo_sci_draft" }

    // Submit for review
    composeRule.onNodeWithTag("submit_exam_review_button").performClick()
    waitUntil { vm.uiState.value.selectedExam?.workflowStatus == GradeWorkflowStatus.UNDER_REVIEW && !vm.uiState.value.isSaving }

    // Approve and lock
    composeRule.onNodeWithTag("approve_lock_exam_button").performClick()
    waitUntil { vm.uiState.value.selectedExam?.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED && !vm.uiState.value.isSaving }
    composeRule.onNodeWithTag("add_grade_fab").assertDoesNotExist()
    composeRule.onNodeWithTag("reopen_exam_button").assertIsDisplayed()

    // Reopen with official reason
    composeRule.onNodeWithTag("reopen_exam_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("reason_input").performTextInput("تصحيح درجة موثق من اللجنة")
    composeRule.onNodeWithTag("reason_confirm_button").performClick()
    waitUntil { vm.uiState.value.selectedExam?.workflowStatus == GradeWorkflowStatus.UNDER_REVIEW && !vm.uiState.value.isSaving }
    assertEquals(GradeWorkflowStatus.UNDER_REVIEW, vm.uiState.value.selectedExam?.workflowStatus)
  }

  @Test
  fun `Empty search state, delete confirmation, student summaries tab, and Dark Calm 2x fontScale`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = GradesExamsViewModel(h.gradesRepo, h.schoolRepo, h.studentRepo, h.sessionManager)

    composeRule.setContent {
      val baseDensity = LocalDensity.current
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(baseDensity.density, fontScale = 2.0f),
        LocalAlertDialogRenderer provides { _, title, text, confirmButton, dismissButton ->
          Surface {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              title()
              text()
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dismissButton()
                confirmButton()
              }
            }
          }
        },
      ) {
        IraqiSchoolPlatformTheme(darkTheme = true, calmMode = true, reduceMotion = true) {
          val state by vm.uiState.collectAsStateWithLifecycle()
          GradesExamsScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.exams.isNotEmpty() }
    composeRule.onNodeWithTag("exam_status_filter_DRAFT").performScrollTo().assertHeightIsAtLeast(47.9.dp)

    // Empty search state + reset
    composeRule.onNodeWithTag("exam_search_input").performScrollTo().performTextInput("لايوجدامتحان999")
    waitUntil { vm.uiState.value.filteredExams.isEmpty() }
    composeRule.onNodeWithTag("gamified_empty_state").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("gamified_empty_state_action").performScrollTo().performClick()
    waitUntil { vm.uiState.value.filteredExams.isNotEmpty() }

    // A1: Exam WITH linked grades hides delete button and explains reason upfront
    val beforeCount = vm.uiState.value.exams.size
    composeRule.onNodeWithTag("exam_delete_blocked_exam_demo_sci_draft", useUnmergedTree = true)
      .performScrollTo()
      .assertIsDisplayed()
    composeRule.onNodeWithTag("exam_delete_exam_demo_sci_draft", useUnmergedTree = true)
      .assertDoesNotExist()
    assertTrue(vm.uiState.value.exams.size == beforeCount)

    // Student summaries tab
    composeRule.onNodeWithTag("grades_tab_summaries").performClick()
    waitUntil { vm.uiState.value.studentSummaries.isNotEmpty() }
    val firstSummary = vm.uiState.value.studentSummaries.first()
    composeRule.onNodeWithTag("student_summary_${firstSummary.studentCode}").performScrollTo().assertIsDisplayed()
  }
}
