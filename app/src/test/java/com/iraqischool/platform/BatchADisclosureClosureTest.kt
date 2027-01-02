package com.iraqischool.platform

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.DashboardFinanceSummary
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.screens.AccountantFinanceBreakdownCard
import com.iraqischool.platform.local.ui.screens.LocalDemoShellScreen
import com.iraqischool.platform.local.ui.screens.SchoolTypeSetupScreen
import com.iraqischool.platform.local.ui.students.StudentAcademicProfileScreen
import com.iraqischool.platform.local.ui.students.StudentAcademicProfileUiState
import com.iraqischool.platform.ui.components.LocalModeDisclosureText
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BatchADisclosureClosureTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val exactDisclosure = LocalSessionManager.LOCAL_MODE_DISCLOSURE_AR

  @Test
  fun `disclosure appears once in main shell even when also provided by MainActivity`() {
    val state = LocalFoundationUiState(
      isLoading = false,
      school = LocalSchoolInfo(
        id = "sch_1",
        code = "IRQ-01",
        name = "مدرسة النهرين النموذجية",
        governorate = "بغداد",
        district = "الرصافة",
        educationDirectorate = "الرصافة الأولى",
        stageType = "ثانوية",
        principalDisplayName = "أ. علي مهدي",
        isDemoData = true,
        seedVersion = 1,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
        schoolType = SchoolType.PRIVATE,
        schoolTypeLocked = true,
      ),
      activeSession = LocalSessionSnapshot(
        activeRole = SchoolRole.PRINCIPAL,
        activeProfileId = "prof_1",
        activeSchoolId = "sch_1",
        lastSwitchedAtEpochMs = 0L,
        isDemoLocalMode = true,
      ),
      demoDisclaimerAr = exactDisclosure,
    )

    composeRule.setContent {
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalModeDisclosureText provides exactDisclosure,
      ) {
        IraqiSchoolPlatformTheme {
          LocalDemoShellScreen(
            state = state,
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

    composeRule.waitForIdle()
    composeRule.onAllNodesWithTag("persistent_demo_disclaimer_banner").assertCountEquals(1)
    composeRule.onNodeWithText(exactDisclosure).assertIsDisplayed()
  }

  @Test
  fun `disclosure appears once in SchoolTypeSetupScreen via shell fallback`() {
    val state = LocalFoundationUiState(
      isLoading = false,
      school = LocalSchoolInfo(
        id = "sch_1",
        code = "IRQ-02",
        name = "مدرسة دجلة الأهلية",
        governorate = "بغداد",
        district = "الكرخ",
        educationDirectorate = "الكرخ الأولى",
        stageType = "ابتدائية",
        principalDisplayName = "أ. سارة خالد",
        isDemoData = true,
        seedVersion = 1,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
        schoolType = SchoolType.PRIVATE,
        schoolTypeLocked = false,
      ),
      activeSession = LocalSessionSnapshot(
        activeRole = SchoolRole.PRINCIPAL,
        activeProfileId = "prof_1",
        activeSchoolId = "sch_1",
        lastSwitchedAtEpochMs = 0L,
        isDemoLocalMode = true,
      ),
      demoDisclaimerAr = exactDisclosure,
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LocalDemoShellScreen(
            state = state,
            onSelectRole = {},
            onUpdateSchoolProfile = { _, _ -> },
            onAddAcademicYear = { _, _, _ -> },
            onTestGuard = { _, _ -> },
            onOpenLegacyCloudFlow = {},
            onDismissBanner = {},
            onConfirmSchoolType = {},
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onAllNodesWithTag("persistent_demo_disclaimer_banner").assertCountEquals(1)
    composeRule.onNodeWithText(exactDisclosure).assertIsDisplayed()
  }

  @Test
  fun `disclosure appears once in standalone sub-screen and SchoolTypeSetupScreen under local provider`() {
    composeRule.setContent {
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalModeDisclosureText provides exactDisclosure,
      ) {
        IraqiSchoolPlatformTheme {
          StudentAcademicProfileScreen(
            state = StudentAcademicProfileUiState.Loading,
            onSelectAcademicYear = {},
            onBackClick = {},
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onAllNodesWithTag("persistent_demo_disclaimer_banner").assertCountEquals(1)
    composeRule.onNodeWithText(exactDisclosure).assertIsDisplayed()
  }

  @Test
  fun `disclosure appears once when SchoolTypeSetupScreen renders directly under local provider`() {
    composeRule.setContent {
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalModeDisclosureText provides exactDisclosure,
      ) {
        IraqiSchoolPlatformTheme {
          SchoolTypeSetupScreen(
            schoolName = "مدرسة الرشيد",
            isSaving = false,
            banner = null,
            onDismissBanner = {},
            onConfirmSchoolType = {},
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onAllNodesWithTag("persistent_demo_disclaimer_banner").assertCountEquals(1)
    composeRule.onNodeWithText(exactDisclosure).assertIsDisplayed()
  }

  @Test
  fun `disclosure does not appear when LocalModeDisclosureText is null (legacy cloud flow)`() {
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          PlatformTopBar(title = "مساحة السحابة")
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onAllNodesWithTag("persistent_demo_disclaimer_banner").assertCountEquals(0)
  }

  @Test
  fun `accountant finance card uses truthful Arabic copy without collection percentage claim`() {
    val summary = DashboardFinanceSummary(
      totalRevenueIqd = 1_500_000L,
      totalExpensesIqd = 500_000L,
      netBalanceIqd = 1_000_000L,
      totalOutstandingIqd = 250_000L,
      unpaidOrPartialInvoicesCount = 2,
      overdueInvoicesCount = 0,
      tuitionEnabled = true,
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          AccountantFinanceBreakdownCard(summary = summary, onClick = {})
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithText(
      "تُعرض المبالغ الصافية للعام الحالي؛ لمتابعة تفاصيل الفواتير والمبالغ المحصّلة والمتبقية افتح الإدارة المالية.",
    ).assertIsDisplayed()
    composeRule.onNodeWithText("نسب التحصيل", substring = true).assertDoesNotExist()
  }
}
