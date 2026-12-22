package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.repository.TeacherManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.school.SchoolAdminScreen
import com.iraqischool.platform.local.ui.school.SchoolAdminViewModel
import com.iraqischool.platform.local.ui.students.StudentManagementScreen
import com.iraqischool.platform.local.ui.students.StudentManagementViewModel
import com.iraqischool.platform.local.ui.teachers.TeacherManagementScreen
import com.iraqischool.platform.local.ui.teachers.TeacherManagementViewModel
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
class P22ScreensUiTest {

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

  private data class UiHarness(
    val schoolId: String,
    val sessionManager: LocalSessionManager,
    val foundationRepo: LocalSchoolFoundationRepository,
    val schoolRepo: SchoolAdminRepository,
    val teacherRepo: TeacherManagementRepository,
    val studentRepo: StudentManagementRepository,
  )

  private fun createHarness(initialRole: SchoolRole): UiHarness {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "p22_ui_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    val foundationRepo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), IraqiDemoSchoolSeeder(localDb.localSchoolDao()))
    val schoolId = runBlocking {
      val seed = foundationRepo.ensureDemoSchoolSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(seed.schoolId)
      sessionManager.switchRole(initialRole, IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, seed.schoolId)
      seed.schoolId
    }
    return UiHarness(
      schoolId = schoolId,
      sessionManager = sessionManager,
      foundationRepo = foundationRepo,
      schoolRepo = SchoolAdminRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao(), localDb.studentDao()),
      teacherRepo = TeacherManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao()),
      studentRepo = StudentManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao()),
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
  fun `SchoolAdminScreen displays disclaimer, switches all 4 tabs, and hides FAB for non-principal`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = SchoolAdminViewModel(h.schoolRepo, h.foundationRepo, h.sessionManager)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          SchoolAdminScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.snapshot != null }
    composeRule.onNodeWithTag("persistent_demo_disclaimer_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("school_admin_fab").assertIsDisplayed()

    composeRule.onNodeWithTag("school_tab_1").performClick()
    composeRule.onNodeWithText("الأول الابتدائي").assertIsDisplayed()
    composeRule.onNodeWithTag("school_tab_2").performClick()
    composeRule.onNodeWithTag("school_search_input").assertIsDisplayed()
    composeRule.onNodeWithTag("school_tab_3").performClick()
    composeRule.onNodeWithText("الرياضيات (MATH)").assertIsDisplayed()

    runBlocking { h.sessionManager.switchRole(SchoolRole.TEACHER, "prof_t", h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.TEACHER }
    composeRule.onNodeWithTag("school_admin_fab").assertDoesNotExist()
  }

  @Test
  fun `TeacherManagementScreen supports search for principal and denies TEACHER and ACCOUNTANT`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = TeacherManagementViewModel(h.teacherRepo, h.schoolRepo, h.sessionManager)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          TeacherManagementScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.teachers.isNotEmpty() }
    composeRule.onNodeWithTag("persistent_demo_disclaimer_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("add_teacher_fab").assertIsDisplayed()
    composeRule.onNodeWithTag("teacher_search_input").performTextInput("TCH-DEMO-02")
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("teacher_card_TCH-DEMO-02").assertIsDisplayed()
    composeRule.onNodeWithTag("teacher_card_TCH-DEMO-01").assertDoesNotExist()

    runBlocking { h.sessionManager.switchRole(SchoolRole.TEACHER, "prof_t", h.schoolId) }
    waitUntil { vm.uiState.value.deniedMessageAr != null }
    composeRule.onNodeWithTag("teachers_access_denied").assertIsDisplayed()
    composeRule.onNodeWithTag("add_teacher_fab").assertDoesNotExist()

    runBlocking { h.sessionManager.switchRole(SchoolRole.ACCOUNTANT, "prof_acc", h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.ACCOUNTANT && vm.uiState.value.deniedMessageAr != null }
    composeRule.onNodeWithTag("teachers_access_denied").assertIsDisplayed()
  }

  @Test
  fun `StudentManagementScreen allows ADMIN_STAFF with search and denies ACCOUNTANT and TECH_ADMIN`() {
    val h = createHarness(SchoolRole.ADMIN_STAFF)
    val vm = StudentManagementViewModel(h.studentRepo, h.schoolRepo, h.sessionManager)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          StudentManagementScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.students.isNotEmpty() }
    composeRule.onNodeWithTag("persistent_demo_disclaimer_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("add_student_fab").assertIsDisplayed()
    composeRule.onNodeWithTag("student_search_input").performTextInput("STD-DEMO-104")
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("student_card_STD-DEMO-104").assertIsDisplayed()
    composeRule.onNodeWithTag("student_card_STD-DEMO-101").assertDoesNotExist()

    runBlocking { h.sessionManager.switchRole(SchoolRole.ACCOUNTANT, "prof_acc", h.schoolId) }
    waitUntil { vm.uiState.value.deniedMessageAr != null }
    composeRule.onNodeWithTag("students_access_denied").assertIsDisplayed()
    composeRule.onNodeWithTag("add_student_fab").assertDoesNotExist()

    runBlocking { h.sessionManager.switchRole(SchoolRole.TECH_ADMIN, "prof_tech", h.schoolId) }
    waitUntil { vm.uiState.value.activeRole == SchoolRole.TECH_ADMIN && vm.uiState.value.deniedMessageAr != null }
    composeRule.onNodeWithTag("students_access_denied").assertIsDisplayed()
  }
}
