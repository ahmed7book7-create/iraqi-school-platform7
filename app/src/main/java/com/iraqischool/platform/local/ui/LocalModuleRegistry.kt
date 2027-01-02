package com.iraqischool.platform.local.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.School
import androidx.compose.ui.graphics.vector.ImageVector
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy

enum class ModuleCategory(
  val titleAr: String,
  val subtitleAr: String,
  val order: Int,
) {
  ACADEMIC_SCHOOL(
    titleAr = "الشؤون الأكاديمية والمدرسية",
    subtitleAr = "إعداد المدرسة، الطلاب، المعلمون، والأدوات التعليمية",
    order = 1,
  ),
  DAILY_FOLLOWUP_CALENDAR(
    titleAr = "المتابعة اليومية والتقويم",
    subtitleAr = "الغياب والحضور، الإحصاء الدراسي، والتقويم والمهام",
    order = 2,
  ),
  ADMIN_FINANCE(
    titleAr = "الإدارة والمالية",
    subtitleAr = "الإدارة المالية والمراسلات والتعاميم الرسمية",
    order = 3,
  ),
  OVERSIGHT_ANALYTICS(
    titleAr = "الرقابة والتحليلات",
    subtitleAr = "المؤشرات التشغيلية وفحص جودة البيانات",
    order = 4,
  ),
}

data class ModuleDisplaySpec(
  val module: SchoolModule,
  val icon: ImageVector,
  val category: ModuleCategory,
)

object LocalModuleRegistry {
  val ALL_MODULES: List<ModuleDisplaySpec> = listOf(
    // أ. الشؤون الأكاديمية والمدرسية
    ModuleDisplaySpec(SchoolModule.SCHOOL_MANAGEMENT, Icons.Outlined.School, ModuleCategory.ACADEMIC_SCHOOL),
    ModuleDisplaySpec(SchoolModule.STUDENT_MANAGEMENT, Icons.Outlined.Groups, ModuleCategory.ACADEMIC_SCHOOL),
    ModuleDisplaySpec(SchoolModule.TEACHER_MANAGEMENT, Icons.Outlined.Badge, ModuleCategory.ACADEMIC_SCHOOL),
    ModuleDisplaySpec(SchoolModule.EDUCATIONAL_TOOLS, Icons.AutoMirrored.Outlined.MenuBook, ModuleCategory.ACADEMIC_SCHOOL),
    // ب. المتابعة اليومية والتقويم
    ModuleDisplaySpec(SchoolModule.ATTENDANCE_ABSENCE, Icons.Outlined.EventAvailable, ModuleCategory.DAILY_FOLLOWUP_CALENDAR),
    ModuleDisplaySpec(SchoolModule.GRADES_EXAMS, Icons.AutoMirrored.Outlined.FactCheck, ModuleCategory.DAILY_FOLLOWUP_CALENDAR),
    ModuleDisplaySpec(SchoolModule.CALENDAR_TASKS, Icons.Outlined.CalendarMonth, ModuleCategory.DAILY_FOLLOWUP_CALENDAR),
    // ج. الإدارة والمالية
    ModuleDisplaySpec(SchoolModule.FINANCIAL_MANAGEMENT, Icons.Outlined.AccountBalanceWallet, ModuleCategory.ADMIN_FINANCE),
    ModuleDisplaySpec(SchoolModule.DIGITAL_OFFICE, Icons.Outlined.FolderOpen, ModuleCategory.ADMIN_FINANCE),
    // د. الرقابة والتحليلات
    ModuleDisplaySpec(SchoolModule.ANALYTICS_DATA_QUALITY, Icons.Outlined.Analytics, ModuleCategory.OVERSIGHT_ANALYTICS),
  )

  val MODULES_BY_CATEGORY: List<Pair<ModuleCategory, List<ModuleDisplaySpec>>> =
    ModuleCategory.entries
      .sortedBy { it.order }
      .map { category -> category to ALL_MODULES.filter { it.category == category } }

  fun specFor(module: SchoolModule): ModuleDisplaySpec =
    ALL_MODULES.first { it.module == module }

  /**
   * Returns up to 4 daily operational shortcuts strictly permitted for [role].
   * For [SchoolRole.PRINCIPAL], prioritizes attendance, students, grades, and finance
   * (on PRIVATE schools) or digital office (on GOVERNMENT schools).
   * Never exposes unauthorized modules as shortcuts on the executive dashboard.
   */
  fun quickShortcutsForRole(
    role: SchoolRole,
    schoolType: com.iraqischool.platform.local.model.SchoolType? = null,
  ): List<ModuleDisplaySpec> {
    val preferred = when (role) {
      SchoolRole.PRINCIPAL -> if (schoolType == com.iraqischool.platform.local.model.SchoolType.PRIVATE) {
        listOf(
          SchoolModule.ATTENDANCE_ABSENCE,
          SchoolModule.STUDENT_MANAGEMENT,
          SchoolModule.GRADES_EXAMS,
          SchoolModule.FINANCIAL_MANAGEMENT,
        )
      } else {
        listOf(
          SchoolModule.ATTENDANCE_ABSENCE,
          SchoolModule.STUDENT_MANAGEMENT,
          SchoolModule.GRADES_EXAMS,
          SchoolModule.DIGITAL_OFFICE,
        )
      }
      SchoolRole.VICE_PRINCIPAL -> listOf(
        SchoolModule.ATTENDANCE_ABSENCE,
        SchoolModule.GRADES_EXAMS,
        SchoolModule.STUDENT_MANAGEMENT,
        SchoolModule.CALENDAR_TASKS,
      )
      SchoolRole.TEACHER -> listOf(
        SchoolModule.ATTENDANCE_ABSENCE,
        SchoolModule.GRADES_EXAMS,
        SchoolModule.EDUCATIONAL_TOOLS,
        SchoolModule.CALENDAR_TASKS,
      )
      SchoolRole.ADMIN_STAFF -> listOf(
        SchoolModule.STUDENT_MANAGEMENT,
        SchoolModule.ATTENDANCE_ABSENCE,
        SchoolModule.DIGITAL_OFFICE,
        SchoolModule.CALENDAR_TASKS,
      )
      SchoolRole.ACCOUNTANT -> listOf(
        SchoolModule.FINANCIAL_MANAGEMENT,
        SchoolModule.DIGITAL_OFFICE,
        SchoolModule.CALENDAR_TASKS,
        SchoolModule.SCHOOL_MANAGEMENT,
      )
      SchoolRole.TECH_ADMIN -> listOf(
        SchoolModule.ANALYTICS_DATA_QUALITY,
        SchoolModule.SCHOOL_MANAGEMENT,
        SchoolModule.TEACHER_MANAGEMENT,
        SchoolModule.CALENDAR_TASKS,
      )
    }
    return preferred
      .filter { LocalPermissionPolicy.canViewModule(role, it) }
      .take(4)
      .map(::specFor)
  }
}
