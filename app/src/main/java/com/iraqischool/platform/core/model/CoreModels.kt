package com.iraqischool.platform.core.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

/**
 * Authoritative school-scoped roles for Phase 1.
 * Note: PLATFORM_SUPER_ADMIN is intentionally absent from the client app.
 */
enum class SchoolRole {
  PRINCIPAL,
  VICE_PRINCIPAL,
  TEACHER,
  ADMIN_STAFF,
  ACCOUNTANT,
  TECH_ADMIN;

  companion object {
    val INVITABLE_ROLES: Set<SchoolRole> =
      setOf(VICE_PRINCIPAL, TEACHER, ADMIN_STAFF, ACCOUNTANT, TECH_ADMIN)

    fun fromWireValue(value: String?): SchoolRole? =
      entries.firstOrNull { it.name == value }
  }
}

enum class MemberStatus {
  ACTIVE,
  SUSPENDED,
  REVOKED;

  companion object {
    fun fromWireValue(value: String?): MemberStatus? =
      entries.firstOrNull { it.name == value }
  }
}

enum class InviteStatus {
  PENDING,
  CONSUMED,
  REVOKED;

  companion object {
    fun fromWireValue(value: String?): InviteStatus? =
      entries.firstOrNull { it.name == value }
  }
}

enum class GrantStatus {
  AVAILABLE,
  USED,
  REVOKED;

  companion object {
    fun fromWireValue(value: String?): GrantStatus? =
      entries.firstOrNull { it.name == value }
  }
}

enum class SchoolStageType {
  PRIMARY,
  INTERMEDIATE,
  PREPARATORY,
  MIXED;

  companion object {
    fun fromWireValue(value: String?): SchoolStageType? =
      entries.firstOrNull { it.name == value }
  }
}

enum class SchoolStatus {
  PILOT_ACTIVE,
  SUSPENDED,
  ARCHIVED;

  companion object {
    fun fromWireValue(value: String?): SchoolStatus? =
      entries.firstOrNull { it.name == value }
  }
}

@Keep
@IgnoreExtraProperties
data class PilotGrant(
  @DocumentId val grantId: String = "",
  val allowedEmail: String = "",
  val status: String = GrantStatus.REVOKED.name,
  val issuedNote: String? = null,
  val expiresAt: Timestamp? = null,
  val usedByUid: String? = null,
  val usedSchoolId: String? = null,
  val usedAt: Timestamp? = null,
) {
  val parsedStatus: GrantStatus?
    get() = GrantStatus.fromWireValue(status)
}

@Keep
@IgnoreExtraProperties
data class School(
  @DocumentId val schoolId: String = "",
  val name: String = "",
  val governorate: String = "",
  val district: String? = null,
  val stageType: String? = null,
  val status: String = SchoolStatus.SUSPENDED.name,
  val ownerUid: String = "",
  val grantId: String = "",
  val allowTechAdminInvites: Boolean = false,
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
) {
  val parsedStatus: SchoolStatus?
    get() = SchoolStatus.fromWireValue(status)

  val parsedStageType: SchoolStageType?
    get() = SchoolStageType.fromWireValue(stageType)

  /**
   * Produces a strict Firestore create payload matching firestore.rules `isValidSchool`.
   * Omits @DocumentId and any null optional fields, and forces FieldValue.serverTimestamp().
   */
  fun toCreateMap(ownerUid: String, grantId: String): Map<String, Any> =
    buildMap {
      put("name", name.trim())
      put("governorate", governorate.trim())
      district?.trim()?.takeIf { it.isNotEmpty() }?.let { put("district", it) }
      stageType?.takeIf { SchoolStageType.fromWireValue(it) != null }?.let { put("stageType", it) }
      put("status", SchoolStatus.PILOT_ACTIVE.name)
      put("ownerUid", ownerUid)
      put("grantId", grantId)
      put("allowTechAdminInvites", false)
      put("createdAt", FieldValue.serverTimestamp())
      put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class SchoolMember(
  @DocumentId val uid: String = "",
  val role: String = "",
  val status: String = MemberStatus.REVOKED.name,
  val displayName: String = "",
  val email: String = "",
  val inviteId: String? = null,
  val updatedByUid: String? = null,
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
) {
  val parsedRole: SchoolRole?
    get() = SchoolRole.fromWireValue(role)

  val parsedStatus: MemberStatus?
    get() = MemberStatus.fromWireValue(status)

  val isActive: Boolean
    get() = parsedStatus == MemberStatus.ACTIVE && parsedRole != null

  /**
   * Produces a strict Firestore create payload matching firestore.rules `isValidMember`.
   * Omits `updatedByUid` on create as required by rules.
   */
  fun toCreateMap(
    role: SchoolRole,
    displayName: String,
    normalizedEmail: String,
    inviteId: String? = null,
  ): Map<String, Any> =
    buildMap {
      put("role", role.name)
      put("status", MemberStatus.ACTIVE.name)
      put("displayName", displayName.trim())
      put("email", normalizedEmail)
      inviteId?.takeIf { it.isNotBlank() }?.let { put("inviteId", it) }
      put("createdAt", FieldValue.serverTimestamp())
      put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class SchoolInvite(
  @DocumentId val inviteId: String = "",
  val targetEmail: String = "",
  val role: String = "",
  val status: String = InviteStatus.REVOKED.name,
  val maxUses: Long = 1L,
  val createdByUid: String = "",
  val createdAt: Timestamp? = null,
  val expiresAt: Timestamp? = null,
  val consumedByUid: String? = null,
  val consumedAt: Timestamp? = null,
  val revokedByUid: String? = null,
  val revokedAt: Timestamp? = null,
) {
  val parsedRole: SchoolRole?
    get() = SchoolRole.fromWireValue(role)

  val parsedStatus: InviteStatus?
    get() = InviteStatus.fromWireValue(status)

  fun toCreateMap(
    normalizedTargetEmail: String,
    role: SchoolRole,
    createdByUid: String,
    expiresAt: Timestamp,
  ): Map<String, Any> {
    require(role != SchoolRole.PRINCIPAL) {
      "PRINCIPAL role cannot be issued via invitation."
    }
    return mapOf(
      "targetEmail" to normalizedTargetEmail,
      "role" to role.name,
      "status" to InviteStatus.PENDING.name,
      "maxUses" to 1,
      "createdByUid" to createdByUid,
      "createdAt" to FieldValue.serverTimestamp(),
      "expiresAt" to expiresAt,
    )
  }
}

/**
 * Discovery index only under /users/{uid}/schoolLinks/{schoolId}.
 * Grants NO permissions inside any school.
 */
@Keep
@IgnoreExtraProperties
data class UserSchoolLink(
  @DocumentId val docSchoolId: String = "",
  val schoolId: String = "",
  val schoolName: String = "",
  val role: String = "",
  val status: String = MemberStatus.REVOKED.name,
  val joinedAt: Timestamp? = null,
) {
  val parsedRole: SchoolRole?
    get() = SchoolRole.fromWireValue(role)

  val parsedStatus: MemberStatus?
    get() = MemberStatus.fromWireValue(status)

  fun toCreateMap(
    schoolId: String,
    schoolName: String,
    role: SchoolRole,
    status: MemberStatus = MemberStatus.ACTIVE,
  ): Map<String, Any> =
    mapOf(
      "schoolId" to schoolId,
      "schoolName" to schoolName.trim(),
      "role" to role.name,
      "status" to status.name,
      "joinedAt" to FieldValue.serverTimestamp(),
    )
}

/**
 * Append-only client-submitted operational activity log.
 * NOT a tamper-proof forensic record.
 */
@Keep
@IgnoreExtraProperties
data class ActivityLogRecord(
  @DocumentId val logId: String = "",
  val actorUid: String = "",
  val actorRole: String = "",
  val action: String = "",
  val operationId: String = "",
  val entityType: String = "",
  val entityId: String = "",
  val summary: String? = null,
  val source: String = SOURCE_CLIENT_APP,
  val createdAt: Timestamp? = null,
) {
  companion object {
    const val SOURCE_CLIENT_APP = "CLIENT_APP"
  }
}

/**
 * Canonical UPPER_SNAKE_CASE values for `activityLogs.entityType` (R11).
 * [canonicalize] preserves read compatibility with older mixed-case or short values
 * (`School`, `SchoolMember`, `MEMBER`, `INVITE`).
 */
object ActivityEntityType {
  const val SCHOOL = "SCHOOL"
  const val SCHOOL_MEMBER = "SCHOOL_MEMBER"
  const val SCHOOL_INVITE = "SCHOOL_INVITE"

  private val LEGACY_ALIASES: Map<String, String> = mapOf(
    "school" to SCHOOL,
    "member" to SCHOOL_MEMBER,
    "schoolmember" to SCHOOL_MEMBER,
    "school_member" to SCHOOL_MEMBER,
    "invite" to SCHOOL_INVITE,
    "schoolinvite" to SCHOOL_INVITE,
    "school_invite" to SCHOOL_INVITE,
  )

  fun canonicalize(raw: String): String {
    val trimmed = raw.trim()
    return LEGACY_ALIASES[trimmed.lowercase()] ?: trimmed.uppercase()
  }
}
