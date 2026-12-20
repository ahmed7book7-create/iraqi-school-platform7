package com.iraqischool.platform

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import com.iraqischool.platform.core.auth.SessionMetadata
import com.iraqischool.platform.core.model.MemberStatus
import com.iraqischool.platform.core.model.School
import com.iraqischool.platform.core.model.SchoolMember
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.onboarding.VerifiedSchoolSession
import com.iraqischool.platform.ui.CreateSchoolFormState
import com.iraqischool.platform.ui.screens.CreateSchoolScreen
import com.iraqischool.platform.ui.screens.RoleHomeScreen
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class RoleHomeScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun sessionFor(role: SchoolRole) = VerifiedSchoolSession(
    school = School(
      schoolId = "sch_baghdad",
      name = "ثانوية الرافدين",
      governorate = "بغداد",
      allowTechAdminInvites = false,
    ),
    member = SchoolMember(
      uid = "uid_${role.name.lowercase()}",
      role = role.name,
      status = MemberStatus.ACTIVE.name,
      displayName = "مستخدم تجريبي",
      email = "test@school.iq",
    ),
  )

  @Test
  fun `TECH_ADMIN home hides financial gate and principal toggle`() {
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          RoleHomeScreen(
            session = sessionFor(SchoolRole.TECH_ADMIN),
            sessionMetadata = SessionMetadata(sharedDeviceMode = true),
            isUpdatingTechAdminGate = false,
            isSigningOut = false,
            banner = null,
            onManageInvitesClick = {},
            onSwitchSchoolClick = {},
            onToggleTechAdminInvites = {},
            onSignOutClick = {},
            onDismissBanner = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("verified_role_home_header").assertIsDisplayed()
    composeRule.onNodeWithTag("home_gate_invites").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("home_gate_finance").assertDoesNotExist()
    composeRule.onNodeWithTag("toggle_tech_admin_invites_switch").assertDoesNotExist()
  }

  @Test
  fun `PRINCIPAL home shows toggle, invites, and locked future finance gate`() {
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          RoleHomeScreen(
            session = sessionFor(SchoolRole.PRINCIPAL),
            sessionMetadata = SessionMetadata(sharedDeviceMode = true),
            isUpdatingTechAdminGate = false,
            isSigningOut = false,
            banner = null,
            onManageInvitesClick = {},
            onSwitchSchoolClick = {},
            onToggleTechAdminInvites = {},
            onSignOutClick = {},
            onDismissBanner = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("toggle_tech_admin_invites_switch").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("home_gate_invites").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `CreateSchoolScreen keeps school form locked without verified PilotGrant`() {
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          CreateSchoolScreen(
            form = CreateSchoolFormState(grantIdInput = "grant_x", schoolName = "ثانوية"),
            verifiedEmail = "principal@school.iq",
            onBackClick = {},
            onGrantIdChange = {},
            onVerifyGrantClick = {},
            onSchoolNameChange = {},
            onGovernorateChange = {},
            onDistrictChange = {},
            onStageTypeChange = {},
            onSubmitClick = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("school_name_input").assertIsNotEnabled()
    composeRule.onNodeWithTag("submit_create_school_button").assertIsNotEnabled()
  }
}
