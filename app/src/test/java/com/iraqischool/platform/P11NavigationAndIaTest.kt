package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalDashboardRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.model.LocalDashboardState
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAppRouterState
import com.iraqischool.platform.local.ui.LocalFoundationViewModel
import com.iraqischool.platform.local.ui.LocalModuleRegistry
import com.iraqischool.platform.local.ui.LocalModuleRequest
import com.iraqischool.platform.local.ui.LocalShellTabKey
import com.iraqischool.platform.local.ui.ModuleCategory
import com.iraqischool.platform.local.ui.screens.LocalDemoShellScreen
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class P11NavigationAndIaTest {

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

  @Test
  fun `module registry groups all ten modules into the four approved categories without duplicates`() {
    val grouped = LocalModuleRegistry.MODULES_BY_CATEGORY
    assertEquals(4, grouped.size)
    assertEquals(
      listOf(
        ModuleCategory.ACADEMIC_SCHOOL,
        ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
        ModuleCategory.ADMIN_FINANCE,
        ModuleCategory.OVERSIGHT_ANALYTICS,
      ),
      grouped.map { it.first },
    )
    assertEquals(
      setOf(
        SchoolModule.SCHOOL_MANAGEMENT,
        SchoolModule.STUDENT_MANAGEMENT,
        SchoolModule.TEACHER_MANAGEMENT,
        SchoolModule.EDUCATIONAL_TOOLS,
      ),
      grouped[0].second.map { it.module }.toSet(),
    )
    assertEquals(
      setOf(
        SchoolModule.ATTENDANCE_ABSENCE,
        SchoolModule.GRADES_EXAMS,
        SchoolModule.CALENDAR_TASKS,
      ),
      grouped[1].second.map { it.module }.toSet(),
    )
    assertEquals(
      setOf(
        SchoolModule.FINANCIAL_MANAGEMENT,
        SchoolModule.DIGITAL_OFFICE,
      ),
      grouped[2].second.map { it.module }.toSet(),
    )
    assertEquals(
      setOf(SchoolModule.ANALYTICS_DATA_QUALITY),
      grouped[3].second.map { it.module }.toSet(),
    )
    val allGroupedModules = grouped.flatMap { pair -> pair.second.map { it.module } }
    assertEquals(SchoolModule.entries.size, allGroupedModules.size)
    assertEquals(SchoolModule.entries.toSet(), allGroupedModules.toSet())
  }

  @Test
  fun `dashboard shortcuts strictly respect six-role RBAC and cap at four items`() {
    SchoolRole.entries.forEach { role ->
      val shortcuts = LocalModuleRegistry.quickShortcutsForRole(role)
      assertTrue("Shortcuts for $role must be <= 4", shortcuts.size <= 4)
      shortcuts.forEach { spec ->
        assertTrue(
          "Role $role must be allowed to view shortcut ${spec.module}",
          LocalPermissionPolicy.canViewModule(role, spec.module),
        )
      }
      if (role !in setOf(SchoolRole.PRINCIPAL, SchoolRole.ACCOUNTANT)) {
        assertFalse(
          "Financial shortcut must not appear for $role",
          shortcuts.any { it.module == SchoolModule.FINANCIAL_MANAGEMENT },
        )
      }
    }
  }

  @Test
  fun `router preserves active shell tab, supports parameterized module requests, and pops backstack`() {
    val router = LocalAppRouterState()
    router.selectTab(LocalShellTabKey.MODULES)
    router.openModule(
      module = SchoolModule.STUDENT_MANAGEMENT,
      initialTabIndex = 1,
      filterEntityId = "sec|1%test",
      highlightEntityId = "std_42",
    )
    assertEquals(SchoolModule.STUDENT_MANAGEMENT, router.activeModuleRequest?.module)
    assertEquals(1, router.activeModuleRequest?.initialTabIndex)
    assertEquals("sec|1%test", router.activeModuleRequest?.filterEntityId)
    assertEquals("std_42", router.activeModuleRequest?.highlightEntityId)

    val saved = with(LocalAppRouterState.Saver) {
      val s = LocalAppRouterState.Saver
      val list = listOf(
        router.activeTab.name,
        router.showLegacyCloudFlow.toString(),
      ) + router.moduleStack.map { it.encode() }
      s.restore(list)!!
    }
    assertEquals(LocalShellTabKey.MODULES, saved.activeTab)
    assertEquals(
      LocalModuleRequest(SchoolModule.STUDENT_MANAGEMENT, 1, "sec|1%test", "std_42"),
      saved.activeModuleRequest,
    )

    assertTrue(router.navigateBack())
    assertNull(router.activeModuleRequest)
    assertEquals(LocalShellTabKey.MODULES, router.activeTab)
    assertFalse(router.navigateBack())
  }

  @Test
  fun `operational tabs hide internal phase labels, remove duplicated list from home, and isolate diagnostics`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "p11_session_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    val repo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), IraqiDemoSchoolSeeder(localDb.localSchoolDao()))
    val dashRepo = LocalDashboardRepository(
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
    )
    val viewModel = LocalFoundationViewModel(
      repository = repo,
      sessionManager = sessionManager,
      dashboardRepository = dashRepo,
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by viewModel.uiState.collectAsStateWithLifecycle()
          LocalDemoShellScreen(
            state = state,
            onSelectRole = viewModel::switchRole,
            onUpdateSchoolProfile = viewModel::updateSchoolProfile,
            onAddAcademicYear = viewModel::addAcademicYear,
            onTestGuard = viewModel::testRepositoryGuard,
            onOpenLegacyCloudFlow = {},
            onDismissBanner = viewModel::dismissBanner,
          )
        }
      }
    }

    val deadline = System.currentTimeMillis() + 5_000L
    while (System.currentTimeMillis() < deadline) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.waitForIdle()
      if (!viewModel.uiState.value.isLoading &&
        viewModel.uiState.value.school != null &&
        viewModel.uiState.value.dashboardState is LocalDashboardState.Ready
      ) break
      Thread.sleep(20L)
    }

    // Home: no phase tags, no role switcher, no guard buttons, no school edit duplication
    composeRule.onAllNodesWithText("P2.6", substring = true).assertCountEquals(0)
    composeRule.onAllNodesWithText("P2.2", substring = true).assertCountEquals(0)
    composeRule.onAllNodesWithText("Repository RBAC", substring = true).assertCountEquals(0)
    composeRule.onNodeWithTag("dashboard_kpi_grid").assertIsDisplayed()
    composeRule.onNodeWithTag("switch_role_principal").assertDoesNotExist()
    composeRule.onNodeWithTag("action_edit_school_profile").assertDoesNotExist()

    // Navigate to Modules via Home CTA and verify all 4 category headers & zero phase badges
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("home_browse_modules_button"))
    composeRule.onNodeWithTag("home_browse_modules_button").assertIsDisplayed()
    composeRule.onNodeWithTag("home_browse_modules_button").performClick()
    composeRule.waitForIdle()
    composeRule.onAllNodesWithText("P2.2", substring = true).assertCountEquals(0)
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("module_category_academic_school"))
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("module_category_daily_followup_calendar"))
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("module_category_admin_finance"))
    composeRule.onNodeWithTag("local_modules_list").performScrollToNode(hasTestTag("module_category_oversight_analytics"))

    // System tab: Audit log clean by default, diagnostics collapsed until toggled
    composeRule.onNodeWithTag("local_tab_audit").performClick()
    composeRule.waitForIdle()
    composeRule.onAllNodesWithText("DraftDatabase", substring = true).assertCountEquals(0)
    composeRule.onAllNodesWithText("MIGRATION_1_2", substring = true).assertCountEquals(0)

    composeRule.onNodeWithTag("system_tab_demo_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onAllNodesWithText("DraftDatabase", substring = true).assertCountEquals(0)
    composeRule.onNodeWithTag("local_system_list").performScrollToNode(hasTestTag("system_diagnostics_toggle"))
    composeRule.onNodeWithTag("system_diagnostics_toggle").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("DraftDatabase", substring = true).assertIsDisplayed()
  }
}
