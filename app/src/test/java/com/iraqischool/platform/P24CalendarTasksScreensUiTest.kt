package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.CalendarRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.SchoolTaskRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.calendar.CalendarTasksScreen
import com.iraqischool.platform.local.ui.calendar.CalendarTasksViewModel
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
class P24CalendarTasksScreensUiTest {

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

  private fun buildVm(role: SchoolRole): CalendarTasksViewModel {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "p24_ui_${System.nanoTime()}.preferences_pb") },
    )
    val seeder = IraqiDemoSchoolSeeder(localDb.localSchoolDao())
    val session = LocalSessionManager(dataStore)
    runBlocking {
      val s = seeder.ensureSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(s.schoolId)
      P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(s.schoolId)
      P24CalendarTasksDemoSeeder(localDb.p24SeedDao()).ensureSeeded(s.schoolId)
      session.switchRole(role, s.defaultPrincipalProfileId, s.schoolId)
    }
    return CalendarTasksViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      schoolAdminRepository = SchoolAdminRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao(), localDb.studentDao()),
      calendarRepository = CalendarRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.calendarEventDao(), localDb.gradesExamsDao()),
      taskRepository = SchoolTaskRepository(localDb.localSchoolDao(), localDb.schoolTaskDao()),
      sessionManager = session,
      todayIsoProvider = { "2026-12-21" },
    )
  }

  private fun awaitLoaded(label: String, isLoaded: () -> Boolean) {
    val deadline = System.currentTimeMillis() + 10_000
    while (!isLoaded() && System.currentTimeMillis() < deadline) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.mainClock.advanceTimeByFrame()
      Thread.sleep(20)
    }
    if (!isLoaded()) throw AssertionError("Timed out waiting for $label to load")
    composeRule.waitForIdle()
  }

  @Test
  fun `CalendarTasksScreen renders RTL Month Week Day tabs, linked exam for PRINCIPAL, tasks, and local reminders`() {
    val vm = buildVm(SchoolRole.PRINCIPAL)
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          CalendarTasksScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("CalendarTasksScreen/PRINCIPAL") { !vm.uiState.value.isLoading }

    composeRule.onNodeWithTag("calendar_month_grid").assertIsDisplayed()
    composeRule.onNodeWithTag("calendar_tasks_list")
      .performScrollToNode(hasTestTag("linked_exam_card_exam_demo_arab_review"))
    composeRule.onNodeWithTag("linked_exam_card_exam_demo_arab_review").assertIsDisplayed()

    composeRule.onNodeWithTag("calendar_tasks_list")
      .performScrollToNode(hasTestTag("calendar_mode_week"))
    composeRule.onNodeWithTag("calendar_mode_week").performClick()
    composeRule.onNodeWithTag("calendar_week_strip").assertIsDisplayed()

    composeRule.onNodeWithTag("calendar_tab_tasks").performClick()
    composeRule.onNodeWithTag("task_filter_overdue").assertIsDisplayed()
    composeRule.onNodeWithTag("calendar_tasks_list")
      .performScrollToNode(hasTestTag("task_card_task_demo_overdue_audit"))
    composeRule.onNodeWithTag("task_card_task_demo_overdue_audit").assertIsDisplayed()

    composeRule.onNodeWithTag("calendar_tab_reminders").performClick()
    composeRule.onNodeWithText("التذكيرات تعمل محلياً بالكامل داخل التطبيق دون Firebase أو إنترنت أو إشعارات خلفية (لم يُضف WorkManager لعدم وجود اعتماد خارجي مطلوب لهذا النطاق).").assertIsDisplayed()
  }

  @Test
  fun `CalendarTasksScreen hides linked exams and event FAB for ACCOUNTANT`() {
    val vm = buildVm(SchoolRole.ACCOUNTANT)
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          CalendarTasksScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("CalendarTasksScreen/ACCOUNTANT") { !vm.uiState.value.isLoading }
    composeRule.onNodeWithTag("toggle_linked_exams").assertDoesNotExist()
    composeRule.onNodeWithTag("add_calendar_event_fab").assertDoesNotExist()
  }
}
