package com.iraqischool.platform.core.onboarding

import com.iraqischool.platform.core.model.PilotGrant
import com.iraqischool.platform.core.model.School
import com.iraqischool.platform.core.model.SchoolInvite
import com.iraqischool.platform.core.model.SchoolMember
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.core.model.UserSchoolLink

data class VerifiedSchoolSession(
  val school: School,
  val member: SchoolMember,
) {
  val role: SchoolRole
    get() = checkNotNull(member.parsedRole) { "Verified member must have a valid role." }
}

data class CreatedInviteOutput(
  val inviteId: String,
  val plaintextCode: String,
  val targetEmail: String,
  val role: SchoolRole,
  val expiresAtEpochMs: Long,
)

sealed interface OnboardingError {
  val arabicMessage: String

  data class PermissionDenied(
    override val arabicMessage: String = "رفض الخادم الطلب بسبب عدم كفاية الصلاحيات أو عدم تطابق الشروط الأمنية.",
  ) : OnboardingError

  data class NotFound(
    override val arabicMessage: String = "لم يُعثر على السجل المطلوب على الخادم.",
  ) : OnboardingError

  data class ExpiredOrUnavailable(
    override val arabicMessage: String,
  ) : OnboardingError

  data class EmailMismatch(
    override val arabicMessage: String = "البريد الإلكتروني لحساب Google الحالي لا يطابق البريد المصرح له.",
  ) : OnboardingError

  data class NetworkUnavailable(
    override val arabicMessage: String = "تعذّر الاتصال بالخادم حالياً. تحقق من الشبكة وأعد المحاولة.",
  ) : OnboardingError

  data class ValidationFailed(
    override val arabicMessage: String,
  ) : OnboardingError

  data class ConflictOrUsed(
    override val arabicMessage: String,
  ) : OnboardingError

  data class MembershipInactive(
    override val arabicMessage: String = "عضويتك في هذه المدرسة غير نشطة (موقوفة أو ملغاة).",
  ) : OnboardingError

  data class SessionClosing(
    override val arabicMessage: String = "الجلسة قيد الإغلاق الآمن حالياً.",
  ) : OnboardingError

  data class Unknown(
    override val arabicMessage: String,
  ) : OnboardingError
}

sealed interface OnboardingResult<out T> {
  data class Success<T>(val data: T) : OnboardingResult<T>
  data class Error(val error: OnboardingError) : OnboardingResult<Nothing>
}

data class CreateSchoolRequest(
  val grantId: String,
  val name: String,
  val governorate: String,
  val district: String?,
  val stageType: SchoolStageType?,
)

data class CreateInviteRequest(
  val schoolId: String,
  val targetEmail: String,
  val role: SchoolRole,
  val expiryDays: Int,
)

data class VerifiedInvitePreview(
  val schoolId: String,
  val inviteId: String,
  val invite: SchoolInvite,
)

data class RedeemInviteResult(
  val session: VerifiedSchoolSession,
  val discoveryLinkSynced: Boolean,
)

/**
 * Contract for server-backed Phase 1 onboarding & RBAC operations.
 * Production implementation writes directly to the named Firestore database with `Source.SERVER`
 * verification and atomic WriteBatch commits matching firestore.rules Rev 3.2.
 */
interface OnboardingDataSource {
  suspend fun fetchSchoolDiscoveryLinks(uid: String): OnboardingResult<List<UserSchoolLink>>

  /**
   * Authoritatively verifies membership from `/schools/{schoolId}/members/{uid}` and
   * `/schools/{schoolId}` on the server — NEVER trusts `schoolLinks` as authority.
   */
  suspend fun verifySchoolMembershipFromServer(
    schoolId: String,
    uid: String,
  ): OnboardingResult<VerifiedSchoolSession>

  suspend fun verifyPilotGrantFromServer(
    grantId: String,
    verifiedEmailLower: String,
  ): OnboardingResult<PilotGrant>

  suspend fun createSchoolWithGrant(
    request: CreateSchoolRequest,
    ownerUid: String,
    ownerEmailLower: String,
    ownerDisplayName: String,
  ): OnboardingResult<VerifiedSchoolSession>

  suspend fun updateAllowTechAdminInvites(
    school: School,
    actor: SchoolMember,
    allow: Boolean,
  ): OnboardingResult<School>

  suspend fun fetchSchoolInvites(
    schoolId: String,
    actor: SchoolMember,
  ): OnboardingResult<List<SchoolInvite>>

  suspend fun createInvite(
    request: CreateInviteRequest,
    schoolAllowTechAdminInvites: Boolean,
    actor: SchoolMember,
  ): OnboardingResult<CreatedInviteOutput>

  suspend fun revokeInvite(
    schoolId: String,
    invite: SchoolInvite,
    actor: SchoolMember,
  ): OnboardingResult<Unit>

  suspend fun verifyInviteFromServer(
    schoolId: String,
    plaintextInviteCode: String,
    verifiedEmailLower: String,
  ): OnboardingResult<VerifiedInvitePreview>

  suspend fun redeemInvite(
    preview: VerifiedInvitePreview,
    userUid: String,
    verifiedEmailLower: String,
    displayName: String,
  ): OnboardingResult<RedeemInviteResult>

  /**
   * Safely creates a missing `/users/{uid}/schoolLinks/{schoolId}` discovery index entry
   * ONLY after re-verifying authoritative membership and school name from `Source.SERVER`.
   * Never touches `invites` or `members`.
   */
  suspend fun repairDiscoverySchoolLink(
    schoolId: String,
    uid: String,
  ): OnboardingResult<Unit> = OnboardingResult.Success(Unit)
}
