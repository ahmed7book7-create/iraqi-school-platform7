package com.iraqischool.platform.local.security

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.LocalAccessDeniedException
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.ui.arabicLabel

/**
 * Authoritative Local-First RBAC policy for P2.1+ across all 10 school modules and 6 roles.
 *
 * Security disclaimer:
 * Because this Local-First prototype stores data on-device without a backend server,
 * these checks protect application consistency and simulate final product permissions —
 * they are NOT server-side cryptographic security.
 *
 * Key isolation invariants mirrored from the platform design:
 * - [SchoolModule.FINANCIAL_MANAGEMENT] is STRICTLY restricted to [SchoolRole.PRINCIPAL]
 *   and [SchoolRole.ACCOUNTANT]. All other roles (including [SchoolRole.TECH_ADMIN]) are denied.
 * - [ModuleAction.APPROVE_LOCK] on [SchoolModule.GRADES_EXAMS] is restricted to
 *   [SchoolRole.PRINCIPAL] and [SchoolRole.VICE_PRINCIPAL] only.
 * - [SchoolModule.SCHOOL_MANAGEMENT] updates are restricted to [SchoolRole.PRINCIPAL] only.
 * - [SchoolRole.TECH_ADMIN] has NO access to financial data or final grade approval/editing.
 */
object LocalPermissionPolicy {

  fun evaluate(
    role: SchoolRole,
    module: SchoolModule,
    action: ModuleAction,
  ): LocalAccessDecision {
    val allowed = isAllowed(role, module, action)
    if (allowed) return LocalAccessDecision.Allowed
    return LocalAccessDecision.Denied(
      role = role,
      module = module,
      action = action,
      reasonAr = buildDenialReasonAr(role, module, action),
    )
  }

  fun isAllowed(
    role: SchoolRole,
    module: SchoolModule,
    action: ModuleAction,
  ): Boolean = when (module) {
    SchoolModule.SCHOOL_MANAGEMENT -> when (action) {
      ModuleAction.VIEW -> true
      ModuleAction.CREATE,
      ModuleAction.UPDATE,
      ModuleAction.ARCHIVE,
      ModuleAction.DELETE,
      ModuleAction.APPROVE_LOCK,
      ModuleAction.EXPORT -> role == SchoolRole.PRINCIPAL
    }

    SchoolModule.STUDENT_MANAGEMENT -> when (action) {
      ModuleAction.VIEW -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
        SchoolRole.ADMIN_STAFF,
      )
      ModuleAction.CREATE,
      ModuleAction.UPDATE -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.ADMIN_STAFF,
      )
      ModuleAction.ARCHIVE,
      ModuleAction.EXPORT -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
      )
      ModuleAction.DELETE,
      ModuleAction.APPROVE_LOCK -> role == SchoolRole.PRINCIPAL
    }

    SchoolModule.TEACHER_MANAGEMENT -> when (action) {
      ModuleAction.VIEW -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.ADMIN_STAFF,
        SchoolRole.TECH_ADMIN,
      )
      ModuleAction.CREATE,
      ModuleAction.UPDATE,
      ModuleAction.ARCHIVE,
      ModuleAction.DELETE,
      ModuleAction.APPROVE_LOCK -> role == SchoolRole.PRINCIPAL
      ModuleAction.EXPORT -> role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
    }

    SchoolModule.ATTENDANCE_ABSENCE -> when (action) {
      ModuleAction.VIEW -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
        SchoolRole.ADMIN_STAFF,
      )
      ModuleAction.CREATE,
      ModuleAction.UPDATE -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
      )
      ModuleAction.ARCHIVE,
      ModuleAction.APPROVE_LOCK -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
      )
      ModuleAction.DELETE -> role == SchoolRole.PRINCIPAL
      ModuleAction.EXPORT -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.ADMIN_STAFF,
      )
    }

    SchoolModule.GRADES_EXAMS -> when (action) {
      ModuleAction.VIEW -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
      )
      ModuleAction.CREATE,
      ModuleAction.UPDATE -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
      )
      ModuleAction.APPROVE_LOCK,
      ModuleAction.ARCHIVE,
      ModuleAction.EXPORT -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
      )
      ModuleAction.DELETE -> role == SchoolRole.PRINCIPAL
    }

    SchoolModule.CALENDAR_TASKS -> when (action) {
      ModuleAction.VIEW -> true
      ModuleAction.CREATE,
      ModuleAction.UPDATE -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
        SchoolRole.ADMIN_STAFF,
        SchoolRole.TECH_ADMIN,
      )
      ModuleAction.ARCHIVE -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.ADMIN_STAFF,
      )
      ModuleAction.DELETE -> role == SchoolRole.PRINCIPAL
      ModuleAction.APPROVE_LOCK -> role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
      ModuleAction.EXPORT -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.ADMIN_STAFF,
      )
    }

    // Strict financial isolation: ONLY PRINCIPAL and ACCOUNTANT.
    SchoolModule.FINANCIAL_MANAGEMENT -> when (action) {
      ModuleAction.VIEW,
      ModuleAction.CREATE,
      ModuleAction.UPDATE,
      ModuleAction.EXPORT -> role in setOf(SchoolRole.PRINCIPAL, SchoolRole.ACCOUNTANT)
      ModuleAction.ARCHIVE,
      ModuleAction.DELETE,
      ModuleAction.APPROVE_LOCK -> role == SchoolRole.PRINCIPAL
    }

    SchoolModule.EDUCATIONAL_TOOLS -> when (action) {
      ModuleAction.VIEW -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
      )
      ModuleAction.CREATE,
      ModuleAction.UPDATE -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
      )
      ModuleAction.ARCHIVE -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
      )
      ModuleAction.DELETE -> role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
      ModuleAction.APPROVE_LOCK -> role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
      ModuleAction.EXPORT -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
      )
    }

    SchoolModule.DIGITAL_OFFICE -> when (action) {
      ModuleAction.VIEW -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.ADMIN_STAFF,
        SchoolRole.ACCOUNTANT,
        SchoolRole.TECH_ADMIN,
      )
      ModuleAction.CREATE,
      ModuleAction.UPDATE -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.ADMIN_STAFF,
      )
      ModuleAction.ARCHIVE,
      ModuleAction.APPROVE_LOCK -> role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
      ModuleAction.DELETE -> role == SchoolRole.PRINCIPAL
      ModuleAction.EXPORT -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.ADMIN_STAFF,
      )
    }

    SchoolModule.ANALYTICS_DATA_QUALITY -> when (action) {
      ModuleAction.VIEW -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TECH_ADMIN,
      )
      ModuleAction.EXPORT -> role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
      )
      ModuleAction.CREATE,
      ModuleAction.UPDATE,
      ModuleAction.ARCHIVE,
      ModuleAction.DELETE,
      ModuleAction.APPROVE_LOCK -> role == SchoolRole.PRINCIPAL
    }
  }

  /**
   * Throws [LocalAccessDeniedException] inside the Repository layer if unauthorized.
   */
  fun requireAllowed(
    role: SchoolRole,
    module: SchoolModule,
    action: ModuleAction,
  ) {
    val decision = evaluate(role, module, action)
    if (decision is LocalAccessDecision.Denied) {
      throw LocalAccessDeniedException(decision)
    }
  }

  fun canViewModule(role: SchoolRole, module: SchoolModule): Boolean =
    isAllowed(role, module, ModuleAction.VIEW)

  fun accessibleModules(role: SchoolRole): List<SchoolModule> =
    SchoolModule.entries.filter { canViewModule(role, it) }

  private fun buildDenialReasonAr(
    role: SchoolRole,
    module: SchoolModule,
    action: ModuleAction,
  ): String {
    val roleLabel = role.arabicLabel()
    return when {
      module == SchoolModule.FINANCIAL_MANAGEMENT ->
        "مرفوض: الإدارة المالية محصورة بمدير المدرسة والمحاسب المالي فقط. الدور الحالي ($roleLabel) غير مخوّل."
      module == SchoolModule.GRADES_EXAMS && action == ModuleAction.APPROVE_LOCK ->
        "مرفوض: اعتماد وقفل الدرجات النهائية محصور بمدير المدرسة ومعاون المدير فقط. الدور الحالي ($roleLabel) غير مخوّل."
      module == SchoolModule.SCHOOL_MANAGEMENT && action != ModuleAction.VIEW ->
        "مرفوض: تعديل إعدادات المدرسة والسنوات الدراسية محصور بمدير المدرسة فقط. الدور الحالي ($roleLabel) للعرض فقط."
      else ->
        "مرفوض: الدور الحالي ($roleLabel) لا يملك صلاحية تنفيذ هذا الإجراء في قسم «${module.titleAr}»."
    }
  }
}
