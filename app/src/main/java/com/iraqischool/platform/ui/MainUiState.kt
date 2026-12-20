package com.iraqischool.platform.ui

import com.iraqischool.platform.core.auth.SessionMetadata
import com.iraqischool.platform.core.auth.VerifiedGoogleIdentity
import com.iraqischool.platform.core.model.PilotGrant
import com.iraqischool.platform.core.model.SchoolInvite
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.core.model.UserSchoolLink
import com.iraqischool.platform.core.onboarding.CreatedInviteOutput
import com.iraqischool.platform.core.onboarding.VerifiedInvitePreview
import com.iraqischool.platform.core.onboarding.VerifiedSchoolSession
import com.iraqischool.platform.core.sync.TeardownReport

object AppRoutes {
  const val ROUTE_WELCOME = "welcome"
  const val ROUTE_SESSION_RECOVERY = "session_recovery"
  const val ROUTE_SCHOOL_SELECTOR = "school_selector"
  const val ROUTE_CREATE_SCHOOL = "create_school"
  const val ROUTE_ACCEPT_INVITE = "accept_invite"
  const val ROUTE_MANAGE_INVITES = "manage_invites"
  const val ROUTE_ROLE_HOME = "role_home"
}

enum class FeedbackTone {
  INFO,
  SUCCESS,
  WARNING,
  ERROR,
}

data class UserFeedbackBanner(
  val message: String,
  val tone: FeedbackTone,
)

data class CreateSchoolFormState(
  val grantIdInput: String = "",
  val verifiedGrant: PilotGrant? = null,
  val isVerifyingGrant: Boolean = false,
  val schoolName: String = "",
  val governorate: String = IraqiSchoolConstants.GOVERNORATES.first(),
  val district: String = "",
  val stageType: SchoolStageType = SchoolStageType.PRIMARY,
  val isSubmitting: Boolean = false,
  val errorMessage: String? = null,
)

data class AcceptInviteFormState(
  val schoolIdInput: String = "",
  val inviteCodeInput: String = "",
  val verifiedPreview: VerifiedInvitePreview? = null,
  val isVerifying: Boolean = false,
  val isRedeeming: Boolean = false,
  val errorMessage: String? = null,
)

data class ManageInvitesState(
  val invites: List<SchoolInvite> = emptyList(),
  val isLoading: Boolean = false,
  val targetEmailInput: String = "",
  val selectedRole: SchoolRole = SchoolRole.TEACHER,
  val expiryDays: Int = 7,
  val isCreating: Boolean = false,
  val revokingInviteId: String? = null,
  val lastCreatedInvite: CreatedInviteOutput? = null,
  val errorMessage: String? = null,
)

data class AppUiState(
  val isBootstrapping: Boolean = true,
  val sessionMetadata: SessionMetadata = SessionMetadata(),
  val identity: VerifiedGoogleIdentity? = null,
  val isSigningIn: Boolean = false,
  val isSigningOut: Boolean = false,
  val isRecoveringWipe: Boolean = false,
  val discoveryLinks: List<UserSchoolLink> = emptyList(),
  val isLoadingSchools: Boolean = false,
  val isVerifyingMembership: Boolean = false,
  val manualSchoolIdInput: String = "",
  val activeSchoolSession: VerifiedSchoolSession? = null,
  val isUpdatingTechAdminGate: Boolean = false,
  val createSchoolForm: CreateSchoolFormState = CreateSchoolFormState(),
  val acceptInviteForm: AcceptInviteFormState = AcceptInviteFormState(),
  val manageInvites: ManageInvitesState = ManageInvitesState(),
  val lastTeardownReport: TeardownReport? = null,
  val banner: UserFeedbackBanner? = null,
)
