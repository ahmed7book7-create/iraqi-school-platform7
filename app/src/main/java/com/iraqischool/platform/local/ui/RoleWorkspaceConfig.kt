package com.iraqischool.platform.local.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.ui.audit.AuditAccessPolicy
import com.iraqischool.platform.ui.components.AppIcons
import java.util.Locale

/**
 * Cleanly separated sections inside the System workspace tab (Phase C3).
 *
 * Isolates:
 * - [AUDIT_LOG]: immutable local activity trail only
 * - [LOCAL_ROLES]: local role and teacher profile switcher only
 * - [APPEARANCE]: Calm Mode and visual preferences only
 * - [DIAGNOSTICS]: RBAC guard checks, legacy cloud screen link, DB diagnostics, and principal shortcuts
 */
enum class SystemWorkspaceSection(
  val labelAr: String,
  val testTag: String,
) {
  AUDIT_LOG("التدقيق", "system_tab_audit_log"),
  LOCAL_ROLES("الأدوار", "system_tab_roles"),
  APPEARANCE("المظهر", "system_tab_preferences"),
  DIAGNOSTICS("التشخيص", "system_tab_diagnostics"),
}

@Immutable
sealed interface PrimaryNavTarget {
  data class ShellTab(
    val tabKey: LocalShellTabKey,
    val systemSection: SystemWorkspaceSection? = null,
  ) : PrimaryNavTarget

  data class DirectModule(
    val request: LocalModuleRequest,
  ) : PrimaryNavTarget
}

@Immutable
data class PrimaryNavDestination(
  val id: String,
  val labelAr: String,
  val icon: ImageVector,
  val target: PrimaryNavTarget,
  val testTag: String,
)

@Immutable
sealed interface OverflowAction {
  data class OpenModule(val request: LocalModuleRequest) : OverflowAction
  data object OpenAllModules : OverflowAction
  data class OpenSystemSection(val section: SystemWorkspaceSection) : OverflowAction
  data object OpenAppearanceSheet : OverflowAction
  data object OpenRoleSwitcherSheet : OverflowAction
  data object OpenEditSchool : OverflowAction
  data object OpenAddAcademicYear : OverflowAction
  data object OpenLegacyCloud : OverflowAction
}

@Immutable
data class OverflowMenuItemSpec(
  val id: String,
  val labelAr: String,
  val icon: ImageVector,
  val action: OverflowAction,
  val testTag: String,
  val dividerBefore: Boolean = false,
)

@Immutable
data class RoleWorkspaceSpec(
  val role: SchoolRole,
  val topBarTitleAr: String,
  val heroWorkspaceSubtitleAr: String,
  val primaryDestinations: List<PrimaryNavDestination>,
  val overflowItems: List<OverflowMenuItemSpec>,
)

/**
 * Authoritative Phase C3 Role-Based Navigation & Workspace Architecture.
 *
 * Strictly covers the 6 real [SchoolRole] values in the codebase:
 * PRINCIPAL, VICE_PRINCIPAL, TEACHER, ADMIN_STAFF, ACCOUNTANT, TECH_ADMIN.
 *
 * Invariants:
 * - Every role exposes 3 to 4 primary navigation destinations (NavigationBar / NavigationRail).
 * - Every direct module destination and overflow module item is filtered through
 *   [LocalPermissionPolicy.canViewModule] as defense-in-depth (Repository RBAC stays authoritative).
 * - Zero dead-end or "قريباً" destinations.
 * - Calm Mode/Appearance, Role Switcher, Audit Log, and Diagnostics are strictly separated.
 */
object RoleWorkspaceConfig {

  fun specFor(role: SchoolRole): RoleWorkspaceSpec {
    val rawPrimary = buildPrimaryDestinations(role)
    val safePrimary = rawPrimary
      .filter { dest ->
        when (val t = dest.target) {
          is PrimaryNavTarget.ShellTab -> true
          is PrimaryNavTarget.DirectModule -> LocalPermissionPolicy.canViewModule(role, t.request.module)
        }
      }
      .take(4)

    val safeOverflow = buildOverflowItems(role)
      .filter { item ->
        when (val action = item.action) {
          is OverflowAction.OpenModule -> LocalPermissionPolicy.canViewModule(role, action.request.module)
          OverflowAction.OpenEditSchool,
          OverflowAction.OpenAddAcademicYear,
          -> role == SchoolRole.PRINCIPAL
          is OverflowAction.OpenSystemSection ->
            if (action.section == SystemWorkspaceSection.AUDIT_LOG) {
              AuditAccessPolicy.canViewSchoolAuditLog(role)
            } else {
              true
            }
          else -> true
        }
      }

    return RoleWorkspaceSpec(
      role = role,
      topBarTitleAr = topBarTitleFor(role),
      heroWorkspaceSubtitleAr = heroSubtitleFor(role),
      primaryDestinations = safePrimary,
      overflowItems = safeOverflow,
    )
  }

  private fun topBarTitleFor(role: SchoolRole): String = when (role) {
    SchoolRole.PRINCIPAL -> "لوحة القيادة"
    SchoolRole.VICE_PRINCIPAL -> "المتابعة الأكاديمية"
    SchoolRole.TEACHER -> "مساحة المعلم"
    SchoolRole.ADMIN_STAFF -> "الشؤون الإدارية"
    SchoolRole.ACCOUNTANT -> "المركز المالي"
    SchoolRole.TECH_ADMIN -> "النظام والتقنية"
  }

  private fun heroSubtitleFor(role: SchoolRole): String = when (role) {
    SchoolRole.PRINCIPAL -> "قرارات اليوم، الاعتمادات، ومتابعة الأداء"
    SchoolRole.VICE_PRINCIPAL -> "الحضور، الامتحانات، والمهام الأكاديمية"
    SchoolRole.TEACHER -> "الحضور، الدرجات، والأدوات الصفية المسندة"
    SchoolRole.ADMIN_STAFF -> "شؤون الطلبة والمراسلات والعمليات اليومية"
    SchoolRole.ACCOUNTANT -> "الإيرادات، المصروفات، السندات، والتقارير المالية"
    SchoolRole.TECH_ADMIN -> "جودة البيانات، التدقيق، وسلامة النظام"
  }

  private fun homeDestination(labelAr: String = "الرئيسية"): PrimaryNavDestination =
    PrimaryNavDestination(
      id = "home",
      labelAr = labelAr,
      icon = AppIcons.home,
      target = PrimaryNavTarget.ShellTab(LocalShellTabKey.HOME),
      testTag = "local_tab_home",
    )

  private fun modulesDestination(): PrimaryNavDestination =
    PrimaryNavDestination(
      id = "modules",
      labelAr = "الأقسام",
      icon = AppIcons.modules,
      target = PrimaryNavTarget.ShellTab(LocalShellTabKey.MODULES),
      testTag = "local_tab_modules",
    )

  private fun systemDestination(
    id: String = "system",
    labelAr: String = "النظام",
    icon: ImageVector = AppIcons.settings,
    section: SystemWorkspaceSection = SystemWorkspaceSection.AUDIT_LOG,
    testTag: String = "local_tab_audit",
  ): PrimaryNavDestination =
    PrimaryNavDestination(
      id = id,
      labelAr = labelAr,
      icon = icon,
      target = PrimaryNavTarget.ShellTab(LocalShellTabKey.SYSTEM, systemSection = section),
      testTag = testTag,
    )

  private fun moduleDestination(
    role: SchoolRole,
    id: String,
    labelAr: String,
    icon: ImageVector,
    module: SchoolModule,
    initialTabIndex: Int? = null,
  ): PrimaryNavDestination =
    PrimaryNavDestination(
      id = id,
      labelAr = labelAr,
      icon = icon,
      target = PrimaryNavTarget.DirectModule(
        LocalModuleRequest(module = module, initialTabIndex = initialTabIndex),
      ),
      testTag = "role_nav_${role.name.lowercase(Locale.ROOT)}_$id",
    )

  private fun buildPrimaryDestinations(role: SchoolRole): List<PrimaryNavDestination> = when (role) {
    // 4 primary: الرئيسية | الأقسام | المهام | النظام
    SchoolRole.PRINCIPAL -> listOf(
      homeDestination(),
      modulesDestination(),
      moduleDestination(
        role = role,
        id = "tasks",
        labelAr = "المهام",
        icon = AppIcons.tasks,
        module = SchoolModule.CALENDAR_TASKS,
        initialTabIndex = 1,
      ),
      systemDestination(
        id = "system",
        labelAr = "النظام",
        icon = AppIcons.settings,
        section = SystemWorkspaceSection.AUDIT_LOG,
        testTag = "local_tab_audit",
      ),
    )

    // 4 primary: الرئيسية | الحضور | الدرجات | المهام
    SchoolRole.VICE_PRINCIPAL -> listOf(
      homeDestination(),
      moduleDestination(
        role = role,
        id = "attendance",
        labelAr = "الحضور",
        icon = AppIcons.attendance,
        module = SchoolModule.ATTENDANCE_ABSENCE,
      ),
      moduleDestination(
        role = role,
        id = "grades",
        labelAr = "الدرجات",
        icon = AppIcons.grades,
        module = SchoolModule.GRADES_EXAMS,
      ),
      moduleDestination(
        role = role,
        id = "tasks",
        labelAr = "المهام",
        icon = AppIcons.tasks,
        module = SchoolModule.CALENDAR_TASKS,
        initialTabIndex = 1,
      ),
    )

    // 4 primary: الرئيسية | الحضور | الدرجات | المهام
    SchoolRole.TEACHER -> listOf(
      homeDestination(),
      moduleDestination(
        role = role,
        id = "attendance",
        labelAr = "الحضور",
        icon = AppIcons.attendance,
        module = SchoolModule.ATTENDANCE_ABSENCE,
      ),
      moduleDestination(
        role = role,
        id = "grades",
        labelAr = "الدرجات",
        icon = AppIcons.grades,
        module = SchoolModule.GRADES_EXAMS,
      ),
      moduleDestination(
        role = role,
        id = "tasks",
        labelAr = "المهام",
        icon = AppIcons.tasks,
        module = SchoolModule.CALENDAR_TASKS,
        initialTabIndex = 1,
      ),
    )

    // 4 primary: الرئيسية | الطلاب | المكتب | المهام
    SchoolRole.ADMIN_STAFF -> listOf(
      homeDestination(),
      moduleDestination(
        role = role,
        id = "students",
        labelAr = "الطلاب",
        icon = AppIcons.students,
        module = SchoolModule.STUDENT_MANAGEMENT,
      ),
      moduleDestination(
        role = role,
        id = "office",
        labelAr = "المكتب",
        icon = AppIcons.document,
        module = SchoolModule.DIGITAL_OFFICE,
      ),
      moduleDestination(
        role = role,
        id = "tasks",
        labelAr = "المهام",
        icon = AppIcons.tasks,
        module = SchoolModule.CALENDAR_TASKS,
        initialTabIndex = 1,
      ),
    )

    // 3 primary: الرئيسية | المالية | المكتب
    SchoolRole.ACCOUNTANT -> listOf(
      homeDestination(),
      moduleDestination(
        role = role,
        id = "finance",
        labelAr = "المالية",
        icon = AppIcons.finance,
        module = SchoolModule.FINANCIAL_MANAGEMENT,
      ),
      moduleDestination(
        role = role,
        id = "office",
        labelAr = "المكتب",
        icon = AppIcons.document,
        module = SchoolModule.DIGITAL_OFFICE,
      ),
    )

    // 4 primary: الرئيسية | الجودة | التدقيق | التشخيص
    SchoolRole.TECH_ADMIN -> listOf(
      homeDestination(),
      moduleDestination(
        role = role,
        id = "quality",
        labelAr = "الجودة",
        icon = AppIcons.analytics,
        module = SchoolModule.ANALYTICS_DATA_QUALITY,
      ),
      systemDestination(
        id = "audit",
        labelAr = "التدقيق",
        icon = AppIcons.security,
        section = SystemWorkspaceSection.AUDIT_LOG,
        testTag = "local_tab_audit",
      ),
      systemDestination(
        id = "diagnostics",
        labelAr = "التشخيص",
        icon = AppIcons.settings,
        section = SystemWorkspaceSection.DIAGNOSTICS,
        testTag = "role_nav_tech_admin_diagnostics",
      ),
    )
  }

  private fun buildOverflowItems(role: SchoolRole): List<OverflowMenuItemSpec> {
    val items = mutableListOf<OverflowMenuItemSpec>()

    // Role-specific secondary module links
    when (role) {
      SchoolRole.PRINCIPAL -> {
        items += OverflowMenuItemSpec(
          id = "edit_school",
          labelAr = "تعديل بيانات المدرسة",
          icon = AppIcons.edit,
          action = OverflowAction.OpenEditSchool,
          testTag = "overflow_edit_school",
        )
        items += OverflowMenuItemSpec(
          id = "add_year",
          labelAr = "إضافة عام دراسي",
          icon = AppIcons.calendar,
          action = OverflowAction.OpenAddAcademicYear,
          testTag = "overflow_add_year",
        )
      }
      SchoolRole.VICE_PRINCIPAL -> {
        items += OverflowMenuItemSpec(
          id = "all_modules",
          labelAr = "جميع الأقسام",
          icon = AppIcons.modules,
          action = OverflowAction.OpenAllModules,
          testTag = "overflow_all_modules",
        )
        items += OverflowMenuItemSpec(
          id = "students",
          labelAr = "شؤون الطلبة",
          icon = AppIcons.students,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.STUDENT_MANAGEMENT)),
          testTag = "overflow_students",
        )
        items += OverflowMenuItemSpec(
          id = "analytics",
          labelAr = "المؤشرات وجودة البيانات",
          icon = AppIcons.analytics,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.ANALYTICS_DATA_QUALITY)),
          testTag = "overflow_analytics",
        )
      }
      SchoolRole.TEACHER -> {
        items += OverflowMenuItemSpec(
          id = "edu_tools",
          labelAr = "الأدوات التعليمية",
          icon = AppIcons.lessonBook,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.EDUCATIONAL_TOOLS)),
          testTag = "overflow_edu_tools",
        )
        items += OverflowMenuItemSpec(
          id = "students",
          labelAr = "دليل الطلبة",
          icon = AppIcons.students,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.STUDENT_MANAGEMENT)),
          testTag = "overflow_students",
        )
        items += OverflowMenuItemSpec(
          id = "all_modules",
          labelAr = "جميع الأقسام",
          icon = AppIcons.modules,
          action = OverflowAction.OpenAllModules,
          testTag = "overflow_all_modules",
        )
      }
      SchoolRole.ADMIN_STAFF -> {
        items += OverflowMenuItemSpec(
          id = "teachers",
          labelAr = "سجل المعلمين",
          icon = AppIcons.teachers,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.TEACHER_MANAGEMENT)),
          testTag = "overflow_teachers",
        )
        items += OverflowMenuItemSpec(
          id = "attendance",
          labelAr = "متابعة الحضور",
          icon = AppIcons.attendance,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.ATTENDANCE_ABSENCE)),
          testTag = "overflow_attendance",
        )
        items += OverflowMenuItemSpec(
          id = "all_modules",
          labelAr = "جميع الأقسام",
          icon = AppIcons.modules,
          action = OverflowAction.OpenAllModules,
          testTag = "overflow_all_modules",
        )
      }
      SchoolRole.ACCOUNTANT -> {
        items += OverflowMenuItemSpec(
          id = "tasks",
          labelAr = "التقويم والمهام",
          icon = AppIcons.calendar,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.CALENDAR_TASKS)),
          testTag = "overflow_tasks",
        )
        items += OverflowMenuItemSpec(
          id = "school",
          labelAr = "بيانات المدرسة",
          icon = AppIcons.school,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.SCHOOL_MANAGEMENT)),
          testTag = "overflow_school",
        )
        items += OverflowMenuItemSpec(
          id = "all_modules",
          labelAr = "جميع الأقسام",
          icon = AppIcons.modules,
          action = OverflowAction.OpenAllModules,
          testTag = "overflow_all_modules",
        )
      }
      SchoolRole.TECH_ADMIN -> {
        items += OverflowMenuItemSpec(
          id = "school",
          labelAr = "بيانات المدرسة",
          icon = AppIcons.school,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.SCHOOL_MANAGEMENT)),
          testTag = "overflow_school",
        )
        items += OverflowMenuItemSpec(
          id = "teachers",
          labelAr = "إسنادات المعلمين",
          icon = AppIcons.teachers,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.TEACHER_MANAGEMENT)),
          testTag = "overflow_teachers",
        )
        items += OverflowMenuItemSpec(
          id = "tasks",
          labelAr = "المهام التشغيلية",
          icon = AppIcons.tasks,
          action = OverflowAction.OpenModule(LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1)),
          testTag = "overflow_tasks",
        )
        items += OverflowMenuItemSpec(
          id = "all_modules",
          labelAr = "جميع الأقسام",
          icon = AppIcons.modules,
          action = OverflowAction.OpenAllModules,
          testTag = "overflow_all_modules",
        )
      }
    }

    // Separated system utilities (available across all 6 roles)
    items += OverflowMenuItemSpec(
      id = "appearance",
      labelAr = "المظهر والوضع الهادئ",
      icon = AppIcons.settings,
      action = OverflowAction.OpenAppearanceSheet,
      testTag = "overflow_appearance_sheet",
      dividerBefore = true,
    )
    items += OverflowMenuItemSpec(
      id = "switch_role",
      labelAr = "تبديل الدور المحلي",
      icon = AppIcons.person,
      action = OverflowAction.OpenRoleSwitcherSheet,
      testTag = "overflow_role_switcher_sheet",
    )
    if (role != SchoolRole.PRINCIPAL && role != SchoolRole.TECH_ADMIN) {
      if (AuditAccessPolicy.canViewSchoolAuditLog(role)) {
        items += OverflowMenuItemSpec(
          id = "audit_log",
          labelAr = "مركز التدقيق والمساءلة",
          icon = AppIcons.security,
          action = OverflowAction.OpenSystemSection(SystemWorkspaceSection.AUDIT_LOG),
          testTag = "overflow_audit_log",
        )
      }
      items += OverflowMenuItemSpec(
        id = "diagnostics",
        labelAr = "أدوات التشخيص والفحص",
        icon = AppIcons.info,
        action = OverflowAction.OpenSystemSection(SystemWorkspaceSection.DIAGNOSTICS),
        testTag = "overflow_diagnostics",
      )
    }

    return items
  }
}
