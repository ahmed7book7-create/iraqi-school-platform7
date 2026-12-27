package com.iraqischool.platform

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.DashboardAttendanceSummary
import com.iraqischool.platform.local.model.DashboardEducationSummary
import com.iraqischool.platform.local.model.DashboardFinanceSummary
import com.iraqischool.platform.local.model.DashboardGradesSummary
import com.iraqischool.platform.local.model.DashboardOfficeSummary
import com.iraqischool.platform.local.model.DashboardPeopleSummary
import com.iraqischool.platform.local.model.DashboardSystemSummary
import com.iraqischool.platform.local.model.DashboardTasksSummary
import com.iraqischool.platform.local.model.LocalDashboardSnapshot
import com.iraqischool.platform.local.model.LocalDashboardState
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalModuleRequest
import com.iraqischool.platform.local.ui.OverflowAction
import com.iraqischool.platform.local.ui.PrimaryNavTarget
import com.iraqischool.platform.local.ui.RoleWorkspaceConfig
import com.iraqischool.platform.local.ui.SystemWorkspaceSection
import com.iraqischool.platform.local.ui.screens.LocalAuditSystemTab
import com.iraqischool.platform.local.ui.screens.LocalDemoShellScreen
import com.iraqischool.platform.local.ui.screens.LocalHomeTab
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class C3RoleNavigationAndWorkspaceTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val sampleSchool = LocalSchoolInfo(
    id = "school_c3",
    code = "IRQ-C3-01",
    name = "ثانوية الرافدين",
    governorate = "بغداد",
    district = "الرصافة",
    educationDirectorate = "الرصافة الأولى",
    stageType = "ثانوية",
    principalDisplayName = "أ. علي مهدي",
    isDemoData = false,
    seedVersion = 1,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L,
  )

  @Test
  fun `all 6 roles have distinct workspaces, 3 to 4 primary items, zero forbidden routes, and zero coming-soon labels`() {
    val roles = SchoolRole.entries
    assertEquals(6, roles.size)

    val specs = roles.map { RoleWorkspaceConfig.specFor(it) }

    // Distinct workspace titles & subtitles across all 6 roles
    assertEquals(6, specs.map { it.topBarTitleAr }.toSet().size)
    assertEquals(6, specs.map { it.heroWorkspaceSubtitleAr }.toSet().size)

    specs.forEach { spec ->
      // Strict 3..4 primary destination budget
      assertTrue(
        "Role ${spec.role} has ${spec.primaryDestinations.size} primary destinations",
        spec.primaryDestinations.size in 3..4,
      )

      // Zero "قريباً" placeholders
      assertFalse(spec.topBarTitleAr.contains("قريباً"))
      assertFalse(spec.heroWorkspaceSubtitleAr.contains("قريباً"))
      spec.primaryDestinations.forEach { dest ->
        assertFalse(dest.labelAr.contains("قريباً"))
        val target = dest.target
        if (target is PrimaryNavTarget.DirectModule) {
          assertTrue(
            "Role ${spec.role} exposed unauthorized primary module ${target.request.module}",
            LocalPermissionPolicy.canViewModule(spec.role, target.request.module),
          )
        }
      }
      spec.overflowItems.forEach { item ->
        assertFalse(item.labelAr.contains("قريباً"))
        when (val action = item.action) {
          is OverflowAction.OpenModule -> assertTrue(
            "Role ${spec.role} exposed unauthorized overflow module ${action.request.module}",
            LocalPermissionPolicy.canViewModule(spec.role, action.request.module),
          )
          OverflowAction.OpenEditSchool,
          OverflowAction.OpenAddAcademicYear,
          -> assertEquals(SchoolRole.PRINCIPAL, spec.role)
          else -> Unit
        }
      }
    }
  }

  @Test
  fun `compact RTL shell renders distinct role navigation bars, overflow sheets, and calm mode toggle`() {
    var activeRole by mutableStateOf(SchoolRole.PRINCIPAL)
    var calmMode by mutableStateOf(false)
    var lastOpened: LocalModuleRequest? = null

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme(calmMode = calmMode) {
          LocalDemoShellScreen(
            state = LocalFoundationUiState(
              isLoading = false,
              school = sampleSchool,
              activeSession = LocalSessionSnapshot(activeRole = activeRole),
              dashboardState = LocalDashboardState.Ready(snapshotFor(activeRole)),
            ),
            onSelectRole = { activeRole = it },
            onUpdateSchoolProfile = { _, _ -> },
            onAddAcademicYear = { _, _, _ -> },
            onOpenModule = { lastOpened = LocalModuleRequest(it) },
            onOpenModuleRequest = { lastOpened = it },
            onTestGuard = { _, _ -> },
            onOpenLegacyCloudFlow = {},
            onDismissBanner = {},
            calmMode = calmMode,
            onToggleCalmMode = { calmMode = it },
          )
        }
      }
    }

    // Verify all 6 roles show their exact primary navigation items on bottom bar
    SchoolRole.entries.forEach { role ->
      composeRule.runOnIdle { activeRole = role }
      composeRule.waitForIdle()
      val spec = RoleWorkspaceConfig.specFor(role)
      composeRule.onNodeWithTag("role_bottom_navigation_bar").assertIsDisplayed()
      composeRule.onNodeWithText(spec.topBarTitleAr).assertIsDisplayed()
      spec.primaryDestinations.forEach { dest ->
        composeRule.onNodeWithTag(dest.testTag).assertIsDisplayed()
      }
    }

    // Direct module navigation works for TEACHER -> Attendance
    composeRule.runOnIdle { activeRole = SchoolRole.TEACHER }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("role_nav_teacher_attendance").performClick()
    assertEquals(SchoolModule.ATTENDANCE_ABSENCE, lastOpened?.module)

    // Overflow -> Appearance Sheet toggles Calm Mode
    composeRule.onNodeWithTag("top_bar_overflow_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("overflow_appearance_sheet").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("appearance_preferences_sheet").assertIsDisplayed()
    composeRule.onNodeWithTag("calm_mode_toggle_switch").performClick()
    composeRule.waitForIdle()
    assertTrue(calmMode)
    composeRule.onNodeWithTag("bottom_sheet_close_button").performClick()
    composeRule.waitForIdle()

    // Overflow -> Role Switcher Sheet switches cleanly to ACCOUNTANT
    composeRule.onNodeWithTag("top_bar_overflow_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("overflow_role_switcher_sheet").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("local_role_switcher_sheet").assertIsDisplayed()
    composeRule.onNodeWithTag("switch_role_accountant").performClick()
    composeRule.waitForIdle()
    assertEquals(SchoolRole.ACCOUNTANT, activeRole)
  }

  @Test
  @Config(qualifiers = "w840dp-h600dp-mdpi")
  fun `expanded width renders NavigationRail in Arabic RTL`() {
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          Box(modifier = Modifier.size(width = 840.dp, height = 600.dp)) {
            LocalDemoShellScreen(
              state = LocalFoundationUiState(
                isLoading = false,
                school = sampleSchool,
                activeSession = LocalSessionSnapshot(activeRole = SchoolRole.TECH_ADMIN),
                dashboardState = LocalDashboardState.Ready(snapshotFor(SchoolRole.TECH_ADMIN)),
              ),
              onSelectRole = {},
              onUpdateSchoolProfile = { _, _ -> },
              onAddAcademicYear = { _, _, _ -> },
              onTestGuard = { _, _ -> },
              onOpenLegacyCloudFlow = {},
              onDismissBanner = {},
            )
          }
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("role_navigation_rail").assertIsDisplayed()
    composeRule.onNodeWithTag("role_bottom_navigation_bar").assertDoesNotExist()
    composeRule.onNodeWithTag("role_nav_tech_admin_quality").assertIsDisplayed()
    composeRule.onNodeWithTag("role_nav_tech_admin_diagnostics").assertIsDisplayed()
  }

  @Test
  fun `LocalAuditSystemTab isolates Audit Log, Roles, Appearance, and Diagnostics`() {
    var selectedSection by mutableStateOf(SystemWorkspaceSection.AUDIT_LOG)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LocalAuditSystemTab(
            state = LocalFoundationUiState(
              isLoading = false,
              school = sampleSchool,
              activeSession = LocalSessionSnapshot(activeRole = SchoolRole.PRINCIPAL),
            ),
            onSelectRole = {},
            onEditSchoolClick = {},
            onAddYearClick = {},
            onTestGuard = { _, _ -> },
            onOpenLegacyCloudFlow = {},
            onDismissBanner = {},
            selectedSection = selectedSection,
            onSelectSection = { selectedSection = it },
          )
        }
      }
    }

    // 1. Audit Log tab: NO Calm Mode, NO Role Switcher, NO Diagnostics
    composeRule.onNodeWithTag("calm_mode_preference_card").assertDoesNotExist()
    composeRule.onNodeWithTag("switch_role_principal").assertDoesNotExist()
    composeRule.onNodeWithTag("system_diagnostics_toggle").assertDoesNotExist()

    // 2. Roles tab: ONLY role switcher
    composeRule.onNodeWithTag("system_tab_roles").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("switch_role_principal").assertIsDisplayed()
    composeRule.onNodeWithTag("calm_mode_preference_card").assertDoesNotExist()
    composeRule.onNodeWithTag("guard_test_finance").assertDoesNotExist()

    // 3. Appearance tab: ONLY Calm Mode
    composeRule.onNodeWithTag("system_tab_preferences").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("calm_mode_preference_card").assertIsDisplayed()
    composeRule.onNodeWithTag("switch_role_principal").assertDoesNotExist()
    composeRule.onNodeWithTag("system_diagnostics_toggle").assertDoesNotExist()

    // 4. Diagnostics tab: Guard checks & technical details, NO Calm Mode, NO Role Switcher
    composeRule.onNodeWithTag("system_tab_diagnostics").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("guard_test_finance").assertIsDisplayed()
    composeRule.onNodeWithTag("calm_mode_preference_card").assertDoesNotExist()
    composeRule.onNodeWithTag("switch_role_principal").assertDoesNotExist()
  }

  @Test
  fun `HomeTab displays honest task scope labels for TEACHER and TECH_ADMIN, priorities, and compact quick actions`() {
    var activeRole by mutableStateOf(SchoolRole.PRINCIPAL)
    var dashState by mutableStateOf<LocalDashboardState>(LocalDashboardState.Ready(snapshotFor(SchoolRole.PRINCIPAL)))

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LocalHomeTab(
            state = LocalFoundationUiState(
              isLoading = false,
              school = sampleSchool,
              activeSession = LocalSessionSnapshot(activeRole = activeRole),
              dashboardState = dashState,
            ),
            onOpenModule = {},
            onBrowseAllModules = {},
            onDismissBanner = {},
            workspaceSubtitle = RoleWorkspaceConfig.specFor(activeRole).heroWorkspaceSubtitleAr,
          )
        }
      }
    }

    // PRINCIPAL: streamlined 4 KPI cards (no students/teachers duplication in grid), priorities & 2x2 quick actions
    composeRule.onNodeWithTag("dashboard_priorities_section").assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_kpi_slot_students").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_kpi_slot_teachers").assertDoesNotExist()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_quick_actions_grid"))
    composeRule.onNodeWithTag("dashboard_quick_actions_grid").assertIsDisplayed()

    // TEACHER: honest task scope label
    composeRule.runOnIdle {
      activeRole = SchoolRole.TEACHER
      dashState = LocalDashboardState.Ready(snapshotFor(SchoolRole.TEACHER))
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_kpi_slot_tasks"))
    composeRule.onAllNodesWithText("المهام المفتوحة (نطاق المدرسة)", substring = true).assertCountEquals(1)

    // TECH_ADMIN: honest operational task scope label + empty priorities state
    composeRule.runOnIdle {
      activeRole = SchoolRole.TECH_ADMIN
      dashState = LocalDashboardState.Ready(
        snapshotFor(SchoolRole.TECH_ADMIN).copy(
          people = DashboardPeopleSummary(activeTeachers = 5, unassignedActiveTeachers = 0),
          tasks = DashboardTasksSummary(openTasks = 2, overdueTasks = 0, activeUpcomingEvents = 1, eligibleTasksCount = 2),
        ),
      )
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_priorities_empty"))
    composeRule.onNodeWithTag("dashboard_priorities_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_kpi_slot_tasks"))
    composeRule.onAllNodesWithText("المهام التشغيلية (نطاق المدرسة)", substring = true).assertCountEquals(1)
  }

  private fun snapshotFor(role: SchoolRole): LocalDashboardSnapshot = LocalDashboardSnapshot(
    role = role,
    schoolId = sampleSchool.id,
    todayIso = "2026-12-27",
    people = if (role != SchoolRole.ACCOUNTANT) {
      DashboardPeopleSummary(
        activeStudents = if (role != SchoolRole.TECH_ADMIN) 120 else null,
        activeTeachers = if (role == SchoolRole.PRINCIPAL || role == SchoolRole.TECH_ADMIN) 12 else null,
        unassignedActiveTeachers = if (role == SchoolRole.PRINCIPAL || role == SchoolRole.TECH_ADMIN) 2 else null,
      )
    } else null,
    attendance = if (role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.TEACHER, SchoolRole.ADMIN_STAFF)) {
      DashboardAttendanceSummary(20, 18, 1, 1, 0, 95.0, "2026-12-27")
    } else null,
    grades = if (role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.TEACHER)) {
      DashboardGradesSummary(activeExams = 4, draftExams = 1, underReviewExams = 2, approvedLockedExams = 1)
    } else null,
    tasks = DashboardTasksSummary(openTasks = 3, overdueTasks = 1, activeUpcomingEvents = 2, eligibleTasksCount = 4),
    finance = if (role == SchoolRole.PRINCIPAL || role == SchoolRole.ACCOUNTANT) {
      DashboardFinanceSummary(5_000_000L, 2_000_000L, 3_000_000L, 500_000L, 2, 1, 3, 2, 1)
    } else null,
    office = if (role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.ADMIN_STAFF, SchoolRole.ACCOUNTANT)) {
      DashboardOfficeSummary(6, 2, 1, role == SchoolRole.ACCOUNTANT)
    } else null,
    education = if (role == SchoolRole.TEACHER) {
      DashboardEducationSummary(4, 15, 3)
    } else null,
    system = if (role == SchoolRole.TECH_ADMIN) {
      DashboardSystemSummary(7, 1, 4, 22, "seed_v1")
    } else null,
  )
}
