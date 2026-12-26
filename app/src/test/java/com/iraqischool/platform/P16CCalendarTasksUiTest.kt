package com.iraqischool.platform

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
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
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAlertDialogRenderer
import com.iraqischool.platform.local.ui.calendar.CalendarTasksScreen
import com.iraqischool.platform.local.ui.calendar.CalendarTasksViewModel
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
class P16CCalendarTasksUiTest {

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
      produceFile = { File(tempFolder.root, "p16c_cal_${System.nanoTime()}.preferences_pb") },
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
    check(predicate()) { "Timed out waiting for CalendarTasks UI state." }
  }

  @Test
  fun `Calendar empty search state, mode switching, and Reminders offline disclaimer`() {
    val vm = buildVm(SchoolRole.PRINCIPAL)
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          CalendarTasksScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.events.isNotEmpty() }
    composeRule.onNodeWithTag("calendar_month_grid").assertIsDisplayed()
    composeRule.onNodeWithTag("calendar_tasks_list").performScrollToNode(hasTestTag("calendar_mode_week"))
    composeRule.onNodeWithTag("calendar_mode_week").assertHeightIsAtLeast(47.9.dp).performClick()
    composeRule.onNodeWithTag("calendar_week_strip").assertIsDisplayed()

    composeRule.onNodeWithTag("calendar_tasks_list").performScrollToNode(hasTestTag("calendar_search_input"))
    composeRule.onNodeWithTag("calendar_search_input").performTextInput("لايوجدحدث999")
    waitUntil { vm.uiState.value.visibleCalendarItems.isEmpty() }
    composeRule.onNodeWithTag("calendar_tasks_list").performScrollToNode(hasTestTag("gamified_empty_state"))
    composeRule.onNodeWithTag("gamified_empty_state").assertIsDisplayed()
    composeRule.onNodeWithTag("calendar_tasks_list").performScrollToNode(hasTestTag("gamified_empty_state_action"))
    composeRule.onNodeWithTag("gamified_empty_state_action").performClick()
    waitUntil { vm.uiState.value.visibleCalendarItems.isNotEmpty() }

    composeRule.onNodeWithTag("calendar_tab_reminders").performClick()
    composeRule.onNodeWithText("التذكيرات تعمل محلياً بالكامل داخل التطبيق دون حاجة للاتصال بالإنترنت أو خدمات خارجية.").assertIsDisplayed()
  }

  @Test
  fun `Tasks tab shows honest school-wide scope, completion ring, advance status, and delete confirmation`() {
    val vm = buildVm(SchoolRole.PRINCIPAL)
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
          val state by vm.uiState.collectAsState()
          CalendarTasksScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.tasks.isNotEmpty() }
    composeRule.onNodeWithTag("calendar_tab_tasks").performClick()
    composeRule.onNodeWithTag("task_stats_card").assertIsDisplayed()
    composeRule.onNodeWithTag("tasks_completion_ring").assertIsDisplayed()
    composeRule.onNodeWithText("ملخص مهام المدرسة").assertIsDisplayed()
    composeRule.onNodeWithTag("task_filter_overdue").assertHeightIsAtLeast(47.9.dp)

    // Advance a non-completed task status
    val activeTask = vm.uiState.value.tasks.first { !it.isArchived && it.status != TaskStatus.COMPLETED }
    val expectedNext = if (activeTask.status == TaskStatus.NEW) TaskStatus.IN_PROGRESS else TaskStatus.COMPLETED
    composeRule.onNodeWithTag("calendar_tasks_list").performScrollToNode(hasTestTag("task_advance_${activeTask.id}"))
    composeRule.onNodeWithTag("task_advance_${activeTask.id}").performClick()
    waitUntil { vm.uiState.value.tasks.firstOrNull { it.id == activeTask.id }?.status == expectedNext && !vm.uiState.value.isSaving }
    assertEquals(expectedNext, vm.uiState.value.tasks.first { it.id == activeTask.id }.status)

    // Delete confirmation (cancel keeps, confirm deletes)
    val beforeSize = vm.uiState.value.tasks.size
    composeRule.onNodeWithTag("calendar_tasks_list").performScrollToNode(hasTestTag("delete_task_${activeTask.id}"))
    composeRule.onNodeWithTag("delete_task_${activeTask.id}").performClick()
    composeRule.onNodeWithText("تأكيد حذف المهمة").assertIsDisplayed()
    composeRule.onNodeWithText("إلغاء").performClick()
    composeRule.waitForIdle()
    assertTrue(vm.uiState.value.tasks.size == beforeSize)

    composeRule.onNodeWithTag("delete_task_${activeTask.id}").performClick()
    composeRule.onNodeWithTag("confirm_delete_task_button").performClick()
    waitUntil { vm.uiState.value.tasks.size == beforeSize - 1 && !vm.uiState.value.isSaving }
  }

  @Test
  fun `Supports Dark Calm Mode and 2x fontScale cleanly`() {
    val vm = buildVm(SchoolRole.PRINCIPAL)
    composeRule.setContent {
      val baseDensity = LocalDensity.current
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(baseDensity.density, fontScale = 2.0f),
      ) {
        IraqiSchoolPlatformTheme(darkTheme = true, calmMode = true, reduceMotion = true) {
          val state by vm.uiState.collectAsState()
          CalendarTasksScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.tasks.isNotEmpty() }
    composeRule.onNodeWithTag("calendar_month_grid").assertIsDisplayed()
    composeRule.onNodeWithTag("calendar_tab_tasks").performClick()
    composeRule.onNodeWithTag("task_stats_card").assertIsDisplayed()
  }
}
