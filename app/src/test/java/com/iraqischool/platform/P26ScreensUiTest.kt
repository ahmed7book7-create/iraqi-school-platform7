package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.AnalyticsDataQualityRepository
import com.iraqischool.platform.local.data.repository.DigitalOfficeRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.analytics.AnalyticsDataQualityScreen
import com.iraqischool.platform.local.ui.analytics.AnalyticsDataQualityViewModel
import com.iraqischool.platform.local.ui.office.DigitalOfficeScreen
import com.iraqischool.platform.local.ui.office.DigitalOfficeViewModel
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
class P26ScreensUiTest {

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
      produceFile = { File(tempFolder.root, "p26_ui_${System.nanoTime()}.preferences_pb") },
    )
    val seeder = IraqiDemoSchoolSeeder(localDb.localSchoolDao())
    val session = LocalSessionManager(dataStore)
    runBlocking {
      val s = seeder.ensureSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(s.schoolId)
      P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(s.schoolId)
      P24CalendarTasksDemoSeeder(localDb.p24SeedDao()).ensureSeeded(s.schoolId)
      P25DemoSeeder(localDb.p25SeedDao()).ensureSeeded(s.schoolId)
      P26DemoSeeder(localDb.p26SeedDao()).ensureSeeded(s.schoolId)
      session.switchRole(role, s.defaultPrincipalProfileId, s.schoolId)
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
  fun `DigitalOfficeScreen displays confidential doc for PRINCIPAL`() {
    val (localDb, seeder, session) = prepare(SchoolRole.PRINCIPAL)
    val vm = DigitalOfficeViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      officeRepository = DigitalOfficeRepository(localDb.localSchoolDao(), localDb.digitalOfficeDao()),
      sessionManager = session,
      todayIsoProvider = { "2026-12-21" },
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          DigitalOfficeScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("DigitalOfficeScreen/PRINCIPAL", { !vm.uiState.value.isLoading }) { vm.uiState.value.toString() }
    composeRule.onNodeWithTag("office_doc_card_IN-2026-001").assertIsDisplayed()
    composeRule.onNodeWithTag("office_fab_add").assertIsDisplayed()

    composeRule.onNodeWithTag("office_tab_circulars").performClick()
    composeRule.onNodeWithTag("office_doc_card_CIR-2026-001").assertIsDisplayed()
    composeRule.onNodeWithTag("office_doc_card_DEC-2026-001").assertIsDisplayed()
  }

  @Test
  fun `DigitalOfficeScreen hides confidential doc for ADMIN_STAFF`() {
    val (localDb, seeder, session) = prepare(SchoolRole.ADMIN_STAFF)
    val vm = DigitalOfficeViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      officeRepository = DigitalOfficeRepository(localDb.localSchoolDao(), localDb.digitalOfficeDao()),
      sessionManager = session,
      todayIsoProvider = { "2026-12-21" },
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          DigitalOfficeScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("DigitalOfficeScreen/ADMIN_STAFF", { !vm.uiState.value.isLoading }) { vm.uiState.value.toString() }
    composeRule.onNodeWithTag("office_tab_circulars").performClick()
    composeRule.onNodeWithTag("office_doc_card_CIR-2026-001").assertIsDisplayed()
    composeRule.onNodeWithTag("office_doc_card_DEC-2026-001").assertDoesNotExist()
  }

  @Test
  fun `DigitalOfficeScreen strictly denies TEACHER`() {
    val (localDb, seeder, session) = prepare(SchoolRole.TEACHER)
    val vm = DigitalOfficeViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      officeRepository = DigitalOfficeRepository(localDb.localSchoolDao(), localDb.digitalOfficeDao()),
      sessionManager = session,
      todayIsoProvider = { "2026-12-21" },
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          DigitalOfficeScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("DigitalOfficeScreen/TEACHER", { !vm.uiState.value.isLoading }) { vm.uiState.value.toString() }
    composeRule.onNodeWithTag("office_denied_back").assertIsDisplayed()
    composeRule.onNodeWithTag("office_fab_add").assertDoesNotExist()
  }

  @Test
  fun `AnalyticsDataQualityScreen hides restricted cards for TECH_ADMIN and denies ACCOUNTANT`() {
    val (localDb, seeder, session) = prepare(SchoolRole.TECH_ADMIN)
    val vm = AnalyticsDataQualityViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      analyticsRepository = AnalyticsDataQualityRepository(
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
        todayIsoProvider = { com.iraqischool.platform.local.data.seed.DemoSeedDates.todayIso(System.currentTimeMillis()) },
      ),
      sessionManager = session,
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          AnalyticsDataQualityScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("AnalyticsScreen/TECH_ADMIN", { !vm.uiState.value.isLoading }) { vm.uiState.value.toString() }
    composeRule.onNodeWithTag("analytics_score_card").assertIsDisplayed()
    composeRule.onNodeWithTag("analytics_card_school").assertIsDisplayed()
    composeRule.onNodeWithTag("analytics_card_students").assertDoesNotExist()
    composeRule.onNodeWithTag("analytics_card_finance").assertDoesNotExist()

    composeRule.onNodeWithTag("analytics_tab_quality").performClick()
    composeRule.onNodeWithTag("dq_issue_dq_office_overdue_docs").assertIsDisplayed()
  }

  @Test
  fun `AnalyticsDataQualityScreen strictly denies ACCOUNTANT`() {
    val (localDb, seeder, session) = prepare(SchoolRole.ACCOUNTANT)
    val vm = AnalyticsDataQualityViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      analyticsRepository = AnalyticsDataQualityRepository(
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
        todayIsoProvider = { "2026-12-21" },
      ),
      sessionManager = session,
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          AnalyticsDataQualityScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("AnalyticsScreen/ACCOUNTANT", { !vm.uiState.value.isLoading }) { vm.uiState.value.toString() }
    composeRule.onNodeWithTag("analytics_denied_back").assertIsDisplayed()
    composeRule.onNodeWithTag("analytics_score_card").assertDoesNotExist()
  }
}
