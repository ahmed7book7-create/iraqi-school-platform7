package com.iraqischool.platform.core.security

import com.iraqischool.platform.core.model.SchoolMember
import com.iraqischool.platform.core.model.SchoolRole

/**
 * Client-side role permission policy mirroring firestore.rules Rev 3.2.
 *
 * IMPORTANT: This helper controls UI affordances and early client-side checks only.
 * Authoritative security enforcement ALWAYS lives in Firestore Security Rules on the server.
 * TECH_ADMIN is strictly school-scoped; PLATFORM_SUPER_ADMIN is never represented in the client.
 */
object PermissionPolicy {

  fun isSchoolScopedRole(role: SchoolRole): Boolean = true

  fun canViewSchool(member: SchoolMember?): Boolean =
    member != null && member.isActive

  fun canEditSchoolSettings(member: SchoolMember?): Boolean =
    member != null && member.isActive && member.parsedRole == SchoolRole.PRINCIPAL

  fun canToggleTechAdminInvites(member: SchoolMember?): Boolean =
    member != null && member.isActive && member.parsedRole == SchoolRole.PRINCIPAL

  fun canManageMembers(member: SchoolMember?): Boolean =
    member != null && member.isActive && member.parsedRole == SchoolRole.PRINCIPAL

  fun canModifyTargetMember(
    actor: SchoolMember?,
    actorUid: String,
    targetUid: String,
    requestedRole: SchoolRole,
  ): Boolean {
    if (!canManageMembers(actor)) return false
    if (actorUid.isBlank() || targetUid.isBlank()) return false
    // Principal cannot modify their own membership or promote anyone to PRINCIPAL.
    if (actorUid == targetUid) return false
    if (requestedRole == SchoolRole.PRINCIPAL) return false
    return true
  }

  fun canViewInvites(member: SchoolMember?): Boolean {
    if (member == null || !member.isActive) return false
    return member.parsedRole in setOf(
      SchoolRole.PRINCIPAL,
      SchoolRole.VICE_PRINCIPAL,
      SchoolRole.TECH_ADMIN,
    )
  }

  fun canCreateInvite(
    actor: SchoolMember?,
    targetRole: SchoolRole,
    schoolAllowTechAdminInvites: Boolean,
  ): Boolean {
    if (actor == null || !actor.isActive) return false
    if (targetRole == SchoolRole.PRINCIPAL) return false
    return when (actor.parsedRole) {
      SchoolRole.PRINCIPAL -> targetRole in SchoolRole.INVITABLE_ROLES
      SchoolRole.VICE_PRINCIPAL -> targetRole == SchoolRole.TEACHER
      SchoolRole.TECH_ADMIN ->
        schoolAllowTechAdminInvites &&
          targetRole in setOf(SchoolRole.TEACHER, SchoolRole.ADMIN_STAFF)
      SchoolRole.TEACHER,
      SchoolRole.ADMIN_STAFF,
      SchoolRole.ACCOUNTANT,
      null -> false
    }
  }

  fun canRevokeInvite(
    actor: SchoolMember?,
    actorUid: String,
    inviteCreatedByUid: String,
  ): Boolean {
    if (actor == null || !actor.isActive || actorUid.isBlank()) return false
    return when (actor.parsedRole) {
      SchoolRole.PRINCIPAL -> true
      SchoolRole.VICE_PRINCIPAL,
      SchoolRole.TECH_ADMIN -> actorUid == inviteCreatedByUid
      SchoolRole.TEACHER,
      SchoolRole.ADMIN_STAFF,
      SchoolRole.ACCOUNTANT,
      null -> false
    }
  }

  fun canViewActivityLogs(member: SchoolMember?): Boolean {
    if (member == null || !member.isActive) return false
    return member.parsedRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.TECH_ADMIN)
  }

  /**
   * Financial records are strictly isolated to PRINCIPAL and ACCOUNTANT.
   * TECH_ADMIN has zero access to financial records.
   */
  fun canAccessFinancialSection(member: SchoolMember?): Boolean {
    if (member == null || !member.isActive) return false
    return member.parsedRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.ACCOUNTANT)
  }

  /**
   * Only school leadership can confirm/approve final grades (never client-only; server confirmed).
   */
  fun canApproveFinalGrades(member: SchoolMember?): Boolean {
    if (member == null || !member.isActive) return false
    return member.parsedRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
  }

  /**
   * Only teaching and academic leadership roles can draft classroom attendance/grades/lessons.
   */
  fun canCreateInstructionalDrafts(member: SchoolMember?): Boolean {
    if (member == null || !member.isActive) return false
    return member.parsedRole in setOf(
      SchoolRole.PRINCIPAL,
      SchoolRole.VICE_PRINCIPAL,
      SchoolRole.TEACHER,
    )
  }
}
