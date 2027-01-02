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
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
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
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAlertDialogRenderer
import com.iraqischool.platform.local.ui.attendance.AttendanceScreen
import com.iraqischool.platform.local.ui.attendance.AttendanceViewModel
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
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
class P16AAttendanceUiTest {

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
  )

  private fun createHarness(
    initialRole: SchoolRole,
    initialProfileId: String = when (initialRole) {
      SchoolRole.TEACHER -> P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
      else -> IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID
    },
  ): Harness {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "p16a_att_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    val foundationRepo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), IraqiDemoSchoolSeeder(localDb.localSchoolDao()))
    val schoolId = runBlocking {
      val seed = foundationRepo.ensureDemoSchoolSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(seed.schoolId)
      P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(seed.schoolId)
      P32TeacherLinksDemoSeeder(localDb).ensureSeeded(seed.schoolId)
      sessionManager.switchRole(initialRole, initialProfileId, seed.schoolId)
      seed.schoolId
    }
    val scopeResolver = TeacherScopeResolver(localDb.localSchoolDao(), localDb.teacherDao())
    return Harness(
      schoolId = schoolId,
      sessionManager = sessionManager,
      schoolRepo = SchoolAdminRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao(), localDb.studentDao(), teacherScopeResolver = scopeResolver),
      studentRepo = StudentManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao(), teacherScopeResolver = scopeResolver),
      attendanceRepo = AttendanceRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao(), localDb.attendanceDao(), teacherScopeResolver = scopeResolver),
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
    check(predicate()) { "Timed out waiting for Attendance UI state." }
  }

  @Test
  fun `All six roles obey RBAC matrix on AttendanceScreen`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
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
    val firstRec = vm.uiState.value.records.first { it.sectionId == "sec_demo_i1_a" }
    val editTag = "attendance_edit_${firstRec.studentCode}_${firstRec.attendanceDateIso}"
    val deleteTag = "attendance_delete_${firstRec.studentCode}_${firstRec.attendanceDateIso}"

    // PRINCIPAL: create + edit + delete
    composeRule.onNodeWithTag("add_attendance_fab").assertIsDisplayed()
    composeRule.onNodeWithTag(editTag).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag(deleteTag).performScrollTo().assertIsDisplayed()

    // VICE_PRINCIPAL: create + edit, NO delete
    runBlocking { h.sessionManager.switchRole(SchoolRole.VICE_PRINCIPAL, "prof_vp", h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.VICE_PRINCIPAL }
    composeRule.onNodeWithTag("add_attendance_fab").assertIsDisplayed()
    composeRule.onNodeWithTag(editTag).assertIsDisplayed()
    composeRule.onNodeWithTag(deleteTag).assertDoesNotExist()

    // TEACHER: create + edit in assigned section sec_demo_i1_a, NO delete
    runBlocking { h.sessionManager.switchRole(SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.TEACHER && vm.uiState.value.records.isNotEmpty() }
    composeRule.onNodeWithTag("add_attendance_fab").assertIsDisplayed()
    composeRule.onNodeWithTag(editTag).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag(deleteTag).assertDoesNotExist()

    // ADMIN_STAFF: view-only (no add/edit/delete)
    runBlocking { h.sessionManager.switchRole(SchoolRole.ADMIN_STAFF, "prof_admin", h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.ADMIN_STAFF }
    composeRule.onNodeWithTag("attendance_stats_card").assertIsDisplayed()
    composeRule.onNodeWithTag("add_attendance_fab").assertDoesNotExist()
    composeRule.onNodeWithTag(editTag).assertDoesNotExist()
    composeRule.onNodeWithTag(deleteTag).assertDoesNotExist()

    // ACCOUNTANT: denied
    runBlocking { h.sessionManager.switchRole(SchoolRole.ACCOUNTANT, "prof_acc", h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.ACCOUNTANT && vm.uiState.value.deniedMessageAr != null }
    composeRule.onNodeWithTag("attendance_access_denied").assertIsDisplayed()

    // TECH_ADMIN: denied
    runBlocking { h.sessionManager.switchRole(SchoolRole.TECH_ADMIN, "prof_tech", h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.TECH_ADMIN && vm.uiState.value.deniedMessageAr != null }
    composeRule.onNodeWithTag("attendance_access_denied").assertIsDisplayed()
  }

  @Test
  fun `Exact session scope reveals recorded vs unrecorded counts and fast entry persists to Room`() {
    val h = createHarness(SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID)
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
    // Before selecting section + exact date, only scope hint is shown (no coverage claim).
    composeRule.onNodeWithTag("attendance_session_scope_hint").assertIsDisplayed()
    composeRule.onNodeWithTag("attendance_session_coverage_ring").assertDoesNotExist()

    // Select sec_demo_p1_a and date 2026-12-21 (unrecorded students exist in seeded data for Teacher 2).
    composeRule.onNodeWithTag("attendance_section_chip_sec_demo_p1_a").performScrollTo().performClick()
    composeRule.runOnIdle { vm.updateDateFilter("2026-12-21") }
    waitUntil { vm.uiState.value.sectionFilterId == "sec_demo_p1_a" && vm.uiState.value.dateFilterIso == "2026-12-21" }

    val unrecordedStudent = vm.uiState.value.students.first {
      it.sectionId == "sec_demo_p1_a" && !it.isArchived
    }
    composeRule.onNodeWithTag("attendance_session_completion_summary").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("attendance_session_coverage_ring").assertIsDisplayed()
    composeRule.onNodeWithTag("unrecorded_student_row_${unrecordedStudent.studentCode}").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("quick_record_${unrecordedStudent.studentCode}_PRESENT").assertHeightIsAtLeast(47.9.dp)

    val beforeCount = vm.uiState.value.records.size
    composeRule.onNodeWithTag("quick_record_${unrecordedStudent.studentCode}_PRESENT").performClick()
    waitUntil { vm.uiState.value.records.size == beforeCount + 1 }
    assertTrue(
      vm.uiState.value.records.any {
        it.studentId == unrecordedStudent.id && it.attendanceDateIso == "2026-12-21"
      },
    )
  }

  @Test
  fun `Empty filter state, delete confirmation, and duplicate failure keeps dialog open`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = AttendanceViewModel(h.attendanceRepo, h.schoolRepo, h.studentRepo, h.sessionManager)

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
          AttendanceScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.records.isNotEmpty() }

    // Empty filter state
    composeRule.onNodeWithTag("attendance_search_input").performScrollTo().performTextInput("لايوجدطالب12345")
    waitUntil { vm.uiState.value.filteredRecords.isEmpty() }
    composeRule.onNodeWithTag("gamified_empty_state").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("gamified_empty_state_action").performScrollTo().performClick()
    waitUntil { vm.uiState.value.filteredRecords.isNotEmpty() }

    // Delete confirmation (cancel keeps record, confirm deletes)
    val target = vm.uiState.value.records.first()
    val beforeSize = vm.uiState.value.records.size
    composeRule.onNodeWithTag("attendance_delete_${target.studentCode}_${target.attendanceDateIso}")
      .performScrollTo()
      .performClick()
    composeRule.onNodeWithText("تأكيد حذف سجل الحضور").assertIsDisplayed()
    composeRule.onNodeWithText("إلغاء").performClick()
    composeRule.waitForIdle()
    assertTrue(vm.uiState.value.records.size == beforeSize)

    composeRule.onNodeWithTag("attendance_delete_${target.studentCode}_${target.attendanceDateIso}")
      .performScrollTo()
      .performClick()
    composeRule.onNodeWithTag("attendance_confirm_delete_button").performClick()
    waitUntil { vm.uiState.value.records.size == beforeSize - 1 && !vm.uiState.value.isSaving }

    // Duplicate date selected via UnifiedArabicDatePicker keeps dialog open with error banner and does not insert a row
    val existing = vm.uiState.value.records.first()
    val sizeBeforeDialog = vm.uiState.value.records.size
    vm.selectSectionFilter(existing.sectionId)
    waitUntil { vm.uiState.value.sectionFilterId == existing.sectionId }
    composeRule.onNodeWithTag("add_attendance_fab").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("attendance_date_input").performScrollTo().performClick()
    composeRule.onNodeWithTag("date_picker_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("date_picker_day_${existing.attendanceDateIso}").performScrollTo().performClick()
    composeRule.onNodeWithTag("date_picker_confirm").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("attendance_save_button").performClick()
    waitUntil { !vm.uiState.value.isSaving }
    assertTrue(composeRule.onAllNodesWithTag("attendance_save_button").fetchSemanticsNodes().isNotEmpty())
    assertTrue(vm.uiState.value.records.size == sizeBeforeDialog)
  }

  @Test
  fun `Supports Dark Calm Mode and 2x fontScale without crashing`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = AttendanceViewModel(h.attendanceRepo, h.schoolRepo, h.studentRepo, h.sessionManager)

    composeRule.setContent {
      val baseDensity = LocalDensity.current
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(baseDensity.density, fontScale = 2.0f),
      ) {
        IraqiSchoolPlatformTheme(darkTheme = true, calmMode = true, reduceMotion = true) {
          val state by vm.uiState.collectAsStateWithLifecycle()
          AttendanceScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.records.isNotEmpty() }
    composeRule.onNodeWithTag("attendance_stats_card").assertIsDisplayed()
    composeRule.onNodeWithTag("attendance_open_filters_button").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("attendance_status_chip_PRESENT").performScrollTo().assertHeightIsAtLeast(47.9.dp)
  }
}
