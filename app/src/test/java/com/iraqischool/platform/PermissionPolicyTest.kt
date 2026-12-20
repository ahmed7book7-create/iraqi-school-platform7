package com.iraqischool.platform

import com.iraqischool.platform.core.model.MemberStatus
import com.iraqischool.platform.core.model.SchoolMember
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.security.PermissionPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionPolicyTest {

  private fun activeMember(role: SchoolRole, uid: String = "uid_actor") = SchoolMember(
    uid = uid,
    role = role.name,
    status = MemberStatus.ACTIVE.name,
    displayName = "Test User",
    email = "user@example.com",
  )

  private fun suspendedMember(role: SchoolRole) = SchoolMember(
    uid = "uid_susp",
    role = role.name,
    status = MemberStatus.SUSPENDED.name,
    displayName = "Suspended",
    email = "susp@example.com",
  )

  @Test
  fun `TECH_ADMIN is school-scoped, blocked from finance, and gated on invites`() {
    val techAdmin = activeMember(SchoolRole.TECH_ADMIN, "uid_tech")

    assertTrue(PermissionPolicy.isSchoolScopedRole(SchoolRole.TECH_ADMIN))
    assertTrue(PermissionPolicy.canViewSchool(techAdmin))
    assertTrue(PermissionPolicy.canViewActivityLogs(techAdmin))
    assertTrue(PermissionPolicy.canViewInvites(techAdmin))

    // Strict financial & leadership isolation
    assertFalse(PermissionPolicy.canAccessFinancialSection(techAdmin))
    assertFalse(PermissionPolicy.canEditSchoolSettings(techAdmin))
    assertFalse(PermissionPolicy.canToggleTechAdminInvites(techAdmin))
    assertFalse(PermissionPolicy.canManageMembers(techAdmin))
    assertFalse(PermissionPolicy.canApproveFinalGrades(techAdmin))

    // Invite gate OFF by default
    assertFalse(PermissionPolicy.canCreateInvite(techAdmin, SchoolRole.TEACHER, false))
    assertFalse(PermissionPolicy.canCreateInvite(techAdmin, SchoolRole.ADMIN_STAFF, false))

    // Invite gate ON allows only TEACHER and ADMIN_STAFF
    assertTrue(PermissionPolicy.canCreateInvite(techAdmin, SchoolRole.TEACHER, true))
    assertTrue(PermissionPolicy.canCreateInvite(techAdmin, SchoolRole.ADMIN_STAFF, true))
    assertFalse(PermissionPolicy.canCreateInvite(techAdmin, SchoolRole.ACCOUNTANT, true))
    assertFalse(PermissionPolicy.canCreateInvite(techAdmin, SchoolRole.VICE_PRINCIPAL, true))
    assertFalse(PermissionPolicy.canCreateInvite(techAdmin, SchoolRole.TECH_ADMIN, true))
    assertFalse(PermissionPolicy.canCreateInvite(techAdmin, SchoolRole.PRINCIPAL, true))

    // Can revoke only own invites
    assertTrue(PermissionPolicy.canRevokeInvite(techAdmin, "uid_tech", "uid_tech"))
    assertFalse(PermissionPolicy.canRevokeInvite(techAdmin, "uid_tech", "uid_principal"))
  }

  @Test
  fun `PRINCIPAL cannot modify self or promote anyone to PRINCIPAL`() {
    val principal = activeMember(SchoolRole.PRINCIPAL, "uid_p")

    assertTrue(PermissionPolicy.canEditSchoolSettings(principal))
    assertTrue(PermissionPolicy.canToggleTechAdminInvites(principal))
    assertTrue(PermissionPolicy.canAccessFinancialSection(principal))
    assertTrue(PermissionPolicy.canApproveFinalGrades(principal))
    assertTrue(PermissionPolicy.canViewActivityLogs(principal))

    // Self-modification blocked
    assertFalse(
      PermissionPolicy.canModifyTargetMember(principal, "uid_p", "uid_p", SchoolRole.TEACHER)
    )
    // Promotion to PRINCIPAL blocked
    assertFalse(
      PermissionPolicy.canModifyTargetMember(principal, "uid_p", "uid_other", SchoolRole.PRINCIPAL)
    )
    // Valid staff role update allowed
    assertTrue(
      PermissionPolicy.canModifyTargetMember(principal, "uid_p", "uid_other", SchoolRole.TEACHER)
    )
    // Cannot invite PRINCIPAL
    assertFalse(PermissionPolicy.canCreateInvite(principal, SchoolRole.PRINCIPAL, true))
    assertTrue(PermissionPolicy.canCreateInvite(principal, SchoolRole.ACCOUNTANT, false))
    assertTrue(PermissionPolicy.canRevokeInvite(principal, "uid_p", "uid_vp"))
  }

  @Test
  fun `VICE_PRINCIPAL invites TEACHER only and ACCOUNTANT owns finance access`() {
    val vp = activeMember(SchoolRole.VICE_PRINCIPAL, "uid_vp")
    val accountant = activeMember(SchoolRole.ACCOUNTANT, "uid_acc")
    val teacher = activeMember(SchoolRole.TEACHER, "uid_t")
    val adminStaff = activeMember(SchoolRole.ADMIN_STAFF, "uid_staff")

    assertTrue(PermissionPolicy.canCreateInvite(vp, SchoolRole.TEACHER, false))
    assertFalse(PermissionPolicy.canCreateInvite(vp, SchoolRole.ADMIN_STAFF, true))
    assertFalse(PermissionPolicy.canCreateInvite(vp, SchoolRole.ACCOUNTANT, true))
    assertFalse(PermissionPolicy.canAccessFinancialSection(vp))
    assertTrue(PermissionPolicy.canApproveFinalGrades(vp))
    assertTrue(PermissionPolicy.canRevokeInvite(vp, "uid_vp", "uid_vp"))
    assertFalse(PermissionPolicy.canRevokeInvite(vp, "uid_vp", "uid_other"))

    assertTrue(PermissionPolicy.canAccessFinancialSection(accountant))
    assertFalse(PermissionPolicy.canViewActivityLogs(accountant))
    assertFalse(PermissionPolicy.canApproveFinalGrades(accountant))
    assertFalse(PermissionPolicy.canCreateInstructionalDrafts(accountant))

    assertTrue(PermissionPolicy.canCreateInstructionalDrafts(teacher))
    assertFalse(PermissionPolicy.canApproveFinalGrades(teacher))
    assertFalse(PermissionPolicy.canAccessFinancialSection(teacher))
    assertFalse(PermissionPolicy.canViewInvites(teacher))

    assertFalse(PermissionPolicy.canAccessFinancialSection(adminStaff))
    assertFalse(PermissionPolicy.canCreateInstructionalDrafts(adminStaff))
    assertFalse(PermissionPolicy.canViewActivityLogs(adminStaff))
  }

  @Test
  fun `suspended and revoked members have zero permissions`() {
    val suspendedPrincipal = suspendedMember(SchoolRole.PRINCIPAL)
    val revokedAccountant = SchoolMember(
      uid = "uid_rev",
      role = SchoolRole.ACCOUNTANT.name,
      status = MemberStatus.REVOKED.name,
      displayName = "Revoked",
      email = "rev@example.com",
    )

    assertFalse(PermissionPolicy.canViewSchool(suspendedPrincipal))
    assertFalse(PermissionPolicy.canEditSchoolSettings(suspendedPrincipal))
    assertFalse(PermissionPolicy.canAccessFinancialSection(suspendedPrincipal))
    assertFalse(PermissionPolicy.canCreateInvite(suspendedPrincipal, SchoolRole.TEACHER, true))
    assertFalse(PermissionPolicy.canAccessFinancialSection(revokedAccountant))
  }
}
