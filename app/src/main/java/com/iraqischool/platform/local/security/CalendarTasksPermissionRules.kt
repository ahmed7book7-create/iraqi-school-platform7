package com.iraqischool.platform.local.security

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.ui.arabicLabel

/**
 * Fine-grained, differentiated RBAC rules for Section 6 (`CALENDAR_TASKS`).
 * Complements [LocalPermissionPolicy] and is enforced strictly inside Repository methods.
 */
object CalendarTasksPermissionRules {

  fun canViewLinkedExams(role: SchoolRole): Boolean =
    LocalPermissionPolicy.isAllowed(role, SchoolModule.GRADES_EXAMS, ModuleAction.VIEW)

  fun canViewAllSchoolTasks(role: SchoolRole): Boolean = role in setOf(
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL,
    SchoolRole.ADMIN_STAFF,
  )

  fun canCreateOrManageEventType(role: SchoolRole, eventType: CalendarEventType): Boolean = when (role) {
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL -> true
    SchoolRole.ADMIN_STAFF -> eventType != CalendarEventType.EXAM_DEADLINE
    SchoolRole.TEACHER -> eventType in setOf(
      CalendarEventType.ACTIVITY,
      CalendarEventType.EXAM_DEADLINE,
      CalendarEventType.MEETING,
    )
    SchoolRole.TECH_ADMIN -> eventType in setOf(
      CalendarEventType.MEETING,
      CalendarEventType.ACTIVITY,
    )
    SchoolRole.ACCOUNTANT -> false
  }

  fun canEditExistingEvent(
    actorRole: SchoolRole,
    eventType: CalendarEventType,
    createdByRole: SchoolRole,
  ): Boolean {
    if (actorRole == SchoolRole.PRINCIPAL || actorRole == SchoolRole.VICE_PRINCIPAL) return true
    if (!canCreateOrManageEventType(actorRole, eventType)) return false
    val isOfficialLeadershipEvent = createdByRole == SchoolRole.PRINCIPAL || createdByRole == SchoolRole.VICE_PRINCIPAL
    val isHolidayOrLeave = eventType == CalendarEventType.HOLIDAY || eventType == CalendarEventType.ACADEMIC_LEAVE
    if (isOfficialLeadershipEvent && isHolidayOrLeave) return false
    return when (actorRole) {
      SchoolRole.ADMIN_STAFF -> true
      SchoolRole.TEACHER, SchoolRole.TECH_ADMIN -> createdByRole == actorRole
      SchoolRole.ACCOUNTANT -> false
    }
  }

  fun canArchiveEvent(role: SchoolRole): Boolean =
    LocalPermissionPolicy.isAllowed(role, SchoolModule.CALENDAR_TASKS, ModuleAction.ARCHIVE)

  fun canDeleteEvent(role: SchoolRole): Boolean =
    LocalPermissionPolicy.isAllowed(role, SchoolModule.CALENDAR_TASKS, ModuleAction.DELETE)

  fun canAssignTaskTo(actorRole: SchoolRole, targetRole: SchoolRole): Boolean = when (actorRole) {
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL -> true
    SchoolRole.ADMIN_STAFF -> targetRole !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
    SchoolRole.TEACHER -> targetRole == SchoolRole.TEACHER
    SchoolRole.TECH_ADMIN -> targetRole == SchoolRole.TECH_ADMIN
    SchoolRole.ACCOUNTANT -> false
  }

  fun canUpdateTaskDetails(
    actorRole: SchoolRole,
    existingAssigneeRole: SchoolRole,
    createdByRole: SchoolRole,
  ): Boolean = when (actorRole) {
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL -> true
    SchoolRole.ADMIN_STAFF -> existingAssigneeRole !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
    SchoolRole.TEACHER,
    SchoolRole.TECH_ADMIN -> createdByRole == actorRole && existingAssigneeRole == actorRole
    SchoolRole.ACCOUNTANT -> false
  }

  fun canUpdateTaskStatus(
    actorRole: SchoolRole,
    assigneeRole: SchoolRole,
    createdByRole: SchoolRole,
  ): Boolean = when (actorRole) {
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL -> true
    SchoolRole.ADMIN_STAFF -> assigneeRole !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
    SchoolRole.TEACHER,
    SchoolRole.TECH_ADMIN -> assigneeRole == actorRole || createdByRole == actorRole
    SchoolRole.ACCOUNTANT -> assigneeRole == SchoolRole.ACCOUNTANT
  }

  fun canArchiveTask(role: SchoolRole): Boolean =
    LocalPermissionPolicy.isAllowed(role, SchoolModule.CALENDAR_TASKS, ModuleAction.ARCHIVE)

  fun canDeleteTask(role: SchoolRole): Boolean =
    LocalPermissionPolicy.isAllowed(role, SchoolModule.CALENDAR_TASKS, ModuleAction.DELETE)

  fun canEditExistingEventByProfile(
    actorRole: SchoolRole,
    actorProfileId: String,
    eventType: CalendarEventType,
    createdByRole: SchoolRole,
    createdByProfileId: String,
  ): Boolean {
    if (actorRole == SchoolRole.PRINCIPAL || actorRole == SchoolRole.VICE_PRINCIPAL) return true
    if (!canCreateOrManageEventType(actorRole, eventType)) return false
    val isOfficialLeadershipEvent = createdByRole == SchoolRole.PRINCIPAL || createdByRole == SchoolRole.VICE_PRINCIPAL
    val isHolidayOrLeave = eventType == CalendarEventType.HOLIDAY || eventType == CalendarEventType.ACADEMIC_LEAVE
    if (isOfficialLeadershipEvent && isHolidayOrLeave) return false
    return when (actorRole) {
      SchoolRole.ADMIN_STAFF -> true
      SchoolRole.TEACHER, SchoolRole.TECH_ADMIN ->
        actorProfileId.isNotBlank() && createdByRole == actorRole && createdByProfileId == actorProfileId
      SchoolRole.ACCOUNTANT -> false
    }
  }

  /**
   * RBAC rule for dismissing a calendar event reminder.
   * - PRINCIPAL, VICE_PRINCIPAL, ADMIN_STAFF: allowed across the school.
   * - ACCOUNTANT: denied (no calendar write/manage permission).
   * - TEACHER: allowed ONLY for events created by the same teacher profile (write mode & scope checked in repo).
   * - TECH_ADMIN: allowed only for events created by the same profile.
   */
  fun canDismissEventReminder(
    actorRole: SchoolRole,
    createdByRole: SchoolRole,
    createdByProfileId: String,
    actorProfileId: String,
  ): Boolean = when (actorRole) {
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL,
    SchoolRole.ADMIN_STAFF -> true
    SchoolRole.ACCOUNTANT -> false
    SchoolRole.TEACHER ->
      actorProfileId.isNotBlank() &&
        createdByRole == SchoolRole.TEACHER &&
        createdByProfileId == actorProfileId
    SchoolRole.TECH_ADMIN ->
      actorProfileId.isNotBlank() && createdByRole == SchoolRole.TECH_ADMIN && createdByProfileId == actorProfileId
  }

  fun canAccessTaskByProfile(
    actorRole: SchoolRole,
    actorProfileId: String?,
    assigneeProfileId: String,
    createdByProfileId: String,
  ): Boolean {
    if (canViewAllSchoolTasks(actorRole)) return true
    val cleanActorId = actorProfileId?.trim().orEmpty()
    if (cleanActorId.isEmpty()) return false
    return assigneeProfileId == cleanActorId || createdByProfileId == cleanActorId
  }

  fun canUpdateTaskDetailsByProfile(
    actorRole: SchoolRole,
    actorProfileId: String,
    existingAssigneeRole: SchoolRole,
    existingAssigneeProfileId: String,
    createdByProfileId: String,
  ): Boolean = when (actorRole) {
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL -> true
    SchoolRole.ADMIN_STAFF -> existingAssigneeRole !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
    SchoolRole.TEACHER,
    SchoolRole.TECH_ADMIN ->
      actorProfileId.isNotBlank() &&
        createdByProfileId == actorProfileId &&
        existingAssigneeProfileId == actorProfileId
    SchoolRole.ACCOUNTANT -> false
  }

  fun canUpdateTaskStatusByProfile(
    actorRole: SchoolRole,
    actorProfileId: String,
    assigneeRole: SchoolRole,
    assigneeProfileId: String,
    createdByProfileId: String,
  ): Boolean = when (actorRole) {
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL -> true
    SchoolRole.ADMIN_STAFF -> assigneeRole !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
    SchoolRole.TEACHER,
    SchoolRole.TECH_ADMIN ->
      actorProfileId.isNotBlank() && (assigneeProfileId == actorProfileId || createdByProfileId == actorProfileId)
    SchoolRole.ACCOUNTANT ->
      actorProfileId.isNotBlank() && assigneeProfileId == actorProfileId
  }

  fun denied(
    role: SchoolRole,
    action: ModuleAction,
    reasonAr: String,
  ): LocalAccessDecision.Denied = LocalAccessDecision.Denied(
    role = role,
    module = SchoolModule.CALENDAR_TASKS,
    action = action,
    reasonAr = "مرفوض (${role.arabicLabel()}): $reasonAr",
  )
}
