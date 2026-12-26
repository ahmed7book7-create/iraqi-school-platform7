package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.EducationalToolsRepository
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.education.EducationalToolsScreen
import com.iraqischool.platform.local.ui.education.EducationalToolsViewModel
import com.iraqischool.platform.local.ui.finance.FinancialScreen
import com.iraqischool.platform.local.ui.finance.FinancialViewModel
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
class P25ScreensUiTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var db: LocalSchoolDatabase? = null
  private var scope: CoroutineScope? = null

  @After
  fun tearDown() {
    scope?.cancel()
    db?.close()
    db = null
    scope = null
  }

  private fun prepare(role: SchoolRole): Triple<LocalSchoolDatabase, IraqiDemoSchoolSeeder, LocalSessionManager> {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "p25_ui_${System.nanoTime()}.preferences_pb") },
    )
    val seeder = IraqiDemoSchoolSeeder(localDb.localSchoolDao())
    val session = LocalSessionManager(dataStore)
    runBlocking {
      val s = seeder.ensureSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(s.schoolId)
      P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(s.schoolId)
      P24CalendarTasksDemoSeeder(localDb.p24SeedDao()).ensureSeeded(s.schoolId)
      P25DemoSeeder(localDb.p25SeedDao()).ensureSeeded(s.schoolId)
      P32TeacherLinksDemoSeeder(localDb).ensureSeeded(s.schoolId)
      val profileId = if (role == SchoolRole.TEACHER) {
        P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
      } else {
        s.defaultPrincipalProfileId
      }
      session.switchRole(role, profileId, s.schoolId)
    }
    return Triple(localDb, seeder, session)
  }

  private fun awaitLoaded(label: String, isLoaded: () -> Boolean, snapshot: () -> String) {
    val deadline = System.currentTimeMillis() + 10_000
    while (!isLoaded() && System.currentTimeMillis() < deadline) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.mainClock.advanceTimeByFrame()
      Thread.sleep(20)
    }
    if (!isLoaded()) {
      throw AssertionError("Timed out waiting for $label to load. Last state: ${snapshot()}")
    }
    composeRule.waitForIdle()
  }

  @Test
  fun `FinancialScreen displays exact IQD report and switches tabs for ACCOUNTANT`() {
    val (localDb, seeder, session) = prepare(SchoolRole.ACCOUNTANT)
    val vm = FinancialViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      financialRepository = FinancialRepository(localDb.localSchoolDao(), localDb.studentDao(), localDb.financeDao()),
      sessionManager = session,
      todayIsoProvider = { "2026-12-21" },
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          FinancialScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("FinancialScreen/ACCOUNTANT", { !vm.uiState.value.isLoading }) { vm.uiState.value.toString() }
    composeRule.onNodeWithTag("fin_report_summary").assertIsDisplayed()
    composeRule.onNodeWithText("1,350,000 د.ع").assertIsDisplayed()
    composeRule.onNodeWithText("900,000 د.ع").assertIsDisplayed()

    composeRule.onNodeWithTag("fin_tab_invoices").performClick()
    composeRule.onNodeWithTag("fin_fab_add").assertIsDisplayed()

    composeRule.onNodeWithTag("fin_tab_vouchers").performClick()
    composeRule.onNodeWithTag("fin_fab_add").assertIsDisplayed()

    composeRule.onNodeWithTag("fin_tab_categories").performClick()
    composeRule.onNodeWithTag("fin_category_card_FEE-101").assertIsDisplayed()
  }

  @Test
  fun `FinancialScreen strictly denies TECH_ADMIN`() {
    val (localDb, seeder, session) = prepare(SchoolRole.TECH_ADMIN)
    val vm = FinancialViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      financialRepository = FinancialRepository(localDb.localSchoolDao(), localDb.studentDao(), localDb.financeDao()),
      sessionManager = session,
      todayIsoProvider = { "2026-12-21" },
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          FinancialScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("FinancialScreen/TECH_ADMIN", { !vm.uiState.value.isLoading }) { vm.uiState.value.toString() }
    composeRule.onNodeWithTag("fin_denied_back_button").assertIsDisplayed()
    composeRule.onNodeWithTag("fin_report_summary").assertDoesNotExist()
    composeRule.onNodeWithTag("fin_fab_add").assertDoesNotExist()
  }

  @Test
  fun `EducationalToolsScreen displays 3 approved tools for TEACHER`() {
    val (localDb, seeder, session) = prepare(SchoolRole.TEACHER)
    val scopeResolver = TeacherScopeResolver(localDb.localSchoolDao(), localDb.teacherDao())
    val vm = EducationalToolsViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      schoolAdminRepository = SchoolAdminRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao(), localDb.studentDao(), teacherScopeResolver = scopeResolver),
      studentRepository = StudentManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao(), teacherScopeResolver = scopeResolver),
      toolsRepository = EducationalToolsRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao(), localDb.educationalToolsDao(), teacherScopeResolver = scopeResolver),
      sessionManager = session,
      todayIsoProvider = { "2026-12-21" },
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          EducationalToolsScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("EducationalToolsScreen/TEACHER", { !vm.uiState.value.isLoading }) { vm.uiState.value.toString() }
    composeRule.onNodeWithTag("plan_card_lp_demo_01").assertIsDisplayed()
    composeRule.onNodeWithTag("edu_fab_add").assertIsDisplayed()

    composeRule.onNodeWithTag("edu_tab_questions").performClick()
    composeRule.onNodeWithTag("question_card_qb_demo_01").assertIsDisplayed()

    composeRule.onNodeWithTag("edu_tab_notes").performClick()
    composeRule.onNodeWithTag("note_card_cn_demo_01").assertIsDisplayed()
  }

  @Test
  fun `EducationalToolsScreen strictly denies ACCOUNTANT`() {
    val (localDb, seeder, session) = prepare(SchoolRole.ACCOUNTANT)
    val vm = EducationalToolsViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      schoolAdminRepository = SchoolAdminRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao(), localDb.studentDao()),
      studentRepository = StudentManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao()),
      toolsRepository = EducationalToolsRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao(), localDb.educationalToolsDao()),
      sessionManager = session,
      todayIsoProvider = { "2026-12-21" },
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          EducationalToolsScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("EducationalToolsScreen/ACCOUNTANT", { !vm.uiState.value.isLoading }) { vm.uiState.value.toString() }
    composeRule.onNodeWithTag("edu_denied_back_button").assertIsDisplayed()
    composeRule.onNodeWithTag("edu_fab_add").assertDoesNotExist()
  }
}
