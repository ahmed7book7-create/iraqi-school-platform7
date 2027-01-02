package com.iraqischool.platform.local.model

import com.iraqischool.platform.core.model.SchoolRole

/**
 * The ten approved functional modules of the Iraqi School Platform (Local-First prototype),
 * plus foundation governance capabilities for P2.1.
 */
enum class SchoolModule(
  val titleAr: String,
  val subtitleAr: String,
  val targetPhase: String,
  val isImplementedInP21: Boolean = false,
) {
  SCHOOL_MANAGEMENT(
    titleAr = "إدارة المدرسة",
    subtitleAr = "الإعدادات، السنوات الدراسية، المراحل، الصفوف والشعب",
    targetPhase = "P2.2",
    isImplementedInP21 = true,
  ),
  STUDENT_MANAGEMENT(
    titleAr = "إدارة الطلاب",
    subtitleAr = "ملفات الطلاب، أولياء الأمور، التوزيع، النقل والأرشفة",
    targetPhase = "P2.2",
    isImplementedInP21 = true,
  ),
  TEACHER_MANAGEMENT(
    titleAr = "إدارة المعلمين",
    subtitleAr = "الملفات الوظيفية، الاختصاصات، الإسناد للمواد والشعب",
    targetPhase = "P2.2",
    isImplementedInP21 = true,
  ),
  ATTENDANCE_ABSENCE(
    titleAr = "الغياب والحضور",
    subtitleAr = "الرصد اليومي، التأخر والإجازات، نسب المواظبة",
    targetPhase = "P2.3",
    isImplementedInP21 = true,
  ),
  GRADES_EXAMS(
    titleAr = "الإحصاء الدراسي",
    subtitleAr = "الاختبارات، الرصد، حساب المعدلات واعتماد الدرجات النهائية",
    targetPhase = "P2.3",
    isImplementedInP21 = true,
  ),
  CALENDAR_TASKS(
    titleAr = "التقويم والمهام",
    subtitleAr = "الأحداث المدرسية والمهام التشغيلية المسندة للأدوار",
    targetPhase = "P2.4",
    isImplementedInP21 = true,
  ),
  FINANCIAL_MANAGEMENT(
    titleAr = "الإدارة المالية",
    subtitleAr = "الإيرادات، المصروفات، السندات، والأقساط (حسب نوع المدرسة)",
    targetPhase = "P2.5",
    isImplementedInP21 = true,
  ),
  EDUCATIONAL_TOOLS(
    titleAr = "الأدوات التعليمية",
    subtitleAr = "خطط الدروس، بنك الأسئلة، وملاحظات التقييم الصفي",
    targetPhase = "P2.5",
    isImplementedInP21 = true,
  ),
  DIGITAL_OFFICE(
    titleAr = "مكتب المدرسة الرقمي",
    subtitleAr = "المراسلات الرسمية، التعاميم الداخلية، وسجل المرفقات",
    targetPhase = "P2.6",
    isImplementedInP21 = true,
  ),
  ANALYTICS_DATA_QUALITY(
    titleAr = "التحليلات وجودة البيانات",
    subtitleAr = "المؤشرات المحسوبة فعلياً وفحص نقص واتساق السجلات",
    targetPhase = "P2.6",
    isImplementedInP21 = true,
  ),
}

enum class ModuleAction {
  VIEW,
  CREATE,
  UPDATE,
  ARCHIVE,
  DELETE,
  APPROVE_LOCK,
  EXPORT,
}

enum class SchoolType(val labelAr: String, val shortLabelAr: String, val descriptionAr: String) {
  PRIVATE(
    labelAr = "مدرسة أهلية",
    shortLabelAr = "أهلية",
    descriptionAr = "تفعيل الأقساط الدراسية وفواتير الطلاب والخصومات والدفعات إلى جانب المالية العامة.",
  ),
  GOVERNMENT(
    labelAr = "مدرسة حكومية",
    shortLabelAr = "حكومية",
    descriptionAr = "تعطيل نظام الأقساط والفواتير الجديدة مع الإبقاء على المالية العامة (المنح، المصروفات، السندات، والتقارير).",
  ),
  ;

  companion object {
    fun fromWireValue(raw: String?): SchoolType? = when (raw?.trim()) {
      PRIVATE.name -> PRIVATE
      GOVERNMENT.name -> GOVERNMENT
      else -> null
    }
  }
}

sealed interface LocalAccessDecision {
  data object Allowed : LocalAccessDecision
  data class Denied(
    val role: SchoolRole,
    val module: SchoolModule,
    val action: ModuleAction,
    val reasonAr: String,
  ) : LocalAccessDecision
}

class LocalAccessDeniedException(
  val decision: LocalAccessDecision.Denied,
) : SecurityException(decision.reasonAr)

/**
 * Pure Kotlin domain models for P2.1 (zero Firebase dependencies).
 */
data class LocalSchoolInfo(
  val id: String,
  val code: String,
  val name: String,
  val governorate: String,
  val district: String,
  val educationDirectorate: String,
  val stageType: String,
  val principalDisplayName: String,
  val isDemoData: Boolean,
  val seedVersion: Int,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
  val schoolType: SchoolType = SchoolType.PRIVATE,
  val schoolTypeLocked: Boolean = true,
  val schoolTypeConfiguredAtEpochMs: Long? = null,
)

data class LocalAcademicYear(
  val id: String,
  val schoolId: String,
  val label: String,
  val startDateIso: String,
  val endDateIso: String,
  val isCurrent: Boolean,
  val isArchived: Boolean,
  val createdAtEpochMs: Long,
)

data class LocalRoleProfile(
  val id: String,
  val schoolId: String,
  val role: SchoolRole,
  val displayName: String,
  val jobTitleAr: String,
  val isActive: Boolean,
  val isDemoData: Boolean,
)

data class LocalAuditEntry(
  val id: String,
  val schoolId: String,
  val actorProfileId: String,
  val actorRole: SchoolRole,
  val module: String,
  val action: String,
  val allowed: Boolean,
  val summaryAr: String,
  val createdAtEpochMs: Long,
)

data class LocalSeedStatus(
  val seedKey: String,
  val schoolId: String,
  val seedRevision: Int,
  val seededAtEpochMs: Long,
)
