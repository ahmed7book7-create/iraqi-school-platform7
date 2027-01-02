package com.iraqischool.platform.local.ui.audit

import androidx.compose.runtime.Immutable
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.LocalAuditEntry
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.ui.arabicLabel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Authorization helper for school-wide local audit log viewing.
 *
 * Aligns with [com.iraqischool.platform.local.security.LocalPermissionPolicy] for
 * [SchoolModule.ANALYTICS_DATA_QUALITY] VIEW access — restricted strictly to
 * [SchoolRole.PRINCIPAL], [SchoolRole.VICE_PRINCIPAL], and [SchoolRole.TECH_ADMIN].
 * Does not grant any new permission to any role.
 */
object AuditAccessPolicy {
  private val ALLOWED_ROLES = setOf(
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL,
    SchoolRole.TECH_ADMIN,
  )

  fun canViewSchoolAuditLog(role: SchoolRole): Boolean = role in ALLOWED_ROLES
}

enum class AuditOutcomeFilter(val labelAr: String) {
  ALL("الكل"),
  ALLOWED("مسموح"),
  DENIED("مرفوض"),
}

enum class AuditSector(val labelAr: String) {
  SCHOOL_STRUCTURE("المدرسة والهيكل"),
  STUDENTS("الطلاب"),
  TEACHERS("المعلمون"),
  ATTENDANCE("الحضور والغياب"),
  GRADES("الدرجات والامتحانات"),
  FINANCE("المالية"),
  CALENDAR_TASKS("التقويم والمهام"),
  DIGITAL_OFFICE("المكتب الرقمي"),
  EDUCATIONAL_TOOLS("الأدوات التعليمية"),
  ANALYTICS("التحليلات والجودة"),
  ROLE_SWITCHER("تبديل الأدوار"),
  SEEDING("التهيئة التجريبية"),
  OTHER("عمليات أخرى"),
}

enum class AuditDateRangeFilter(val labelAr: String) {
  ALL("كل الفترات"),
  TODAY("اليوم"),
  LAST_7_DAYS("آخر 7 أيام"),
  LAST_30_DAYS("آخر 30 يوماً"),
}

@Immutable
data class AuditFilterCriteria(
  val query: String = "",
  val outcome: AuditOutcomeFilter = AuditOutcomeFilter.ALL,
  val sector: AuditSector? = null,
  val role: SchoolRole? = null,
  val dateRange: AuditDateRangeFilter = AuditDateRangeFilter.ALL,
) {
  val hasActiveFilter: Boolean
    get() = query.isNotBlank() ||
      outcome != AuditOutcomeFilter.ALL ||
      sector != null ||
      role != null ||
      dateRange != AuditDateRangeFilter.ALL
}

@Immutable
data class AuditActorDisplay(
  val nameAr: String,
  val roleAr: String,
  val isNameResolved: Boolean,
  val noteAr: String,
)

@Immutable
data class AuditEntryDisplay(
  val entry: LocalAuditEntry,
  val sector: AuditSector,
  val sectorLabelAr: String,
  val actionLabelAr: String,
  val outcomeLabelAr: String,
  val summaryDisplayAr: String,
  val actor: AuditActorDisplay,
  val listTimestampAr: String,
  val fullTimestampAr: String,
)

/**
 * Central, testable presentation mapper for `local_audit_logs`.
 *
 * Honesty invariants:
 * - Resolves [LocalAuditEntry.actorProfileId] dynamically from current [LocalRoleProfile] records
 *   and clearly notes that the name is looked up dynamically (NOT stored as a historical snapshot).
 * - Never fabricates before/after (`previousValue`/`newValue`) data for general activity logs.
 * - Maps unknown `module` or `action` codes to safe Arabic fallbacks instead of exposing raw keys.
 * - Performs conservative technical ID redaction without broad regexes that alter Arabic meaning.
 */
object AuditDisplayMapper {

  const val MAX_DISPLAY_LOGS: Int = 200
  const val UNKNOWN_ACTION_LABEL_AR: String = "عملية نظام مسجلة"
  const val ACTOR_NAME_UNAVAILABLE_LABEL_AR: String = "الاسم غير متوفر حالياً"
  const val DYNAMIC_ACTOR_NOTE_AR: String =
    "اسم المنفّذ مسترجع من الملف المحلي الحالي، وليس لقطة تاريخية محفوظة وقت تنفيذ العملية."
  const val MISSING_ACTOR_NOTE_AR: String =
    "تعذّر العثور على ملف هذا المستخدم محلياً، لذلك يُعرض الدور الوظيفي المسجل وقت العملية فقط."

  private val MODULE_TO_SECTOR: Map<String, AuditSector> = mapOf(
    SchoolModule.SCHOOL_MANAGEMENT.name to AuditSector.SCHOOL_STRUCTURE,
    SchoolModule.STUDENT_MANAGEMENT.name to AuditSector.STUDENTS,
    SchoolModule.TEACHER_MANAGEMENT.name to AuditSector.TEACHERS,
    "TEACHER_IDENTITY" to AuditSector.TEACHERS,
    SchoolModule.ATTENDANCE_ABSENCE.name to AuditSector.ATTENDANCE,
    SchoolModule.GRADES_EXAMS.name to AuditSector.GRADES,
    SchoolModule.FINANCIAL_MANAGEMENT.name to AuditSector.FINANCE,
    SchoolModule.CALENDAR_TASKS.name to AuditSector.CALENDAR_TASKS,
    SchoolModule.DIGITAL_OFFICE.name to AuditSector.DIGITAL_OFFICE,
    SchoolModule.EDUCATIONAL_TOOLS.name to AuditSector.EDUCATIONAL_TOOLS,
    SchoolModule.ANALYTICS_DATA_QUALITY.name to AuditSector.ANALYTICS,
    "ROLE_SWITCHER" to AuditSector.ROLE_SWITCHER,
    "FOUNDATION" to AuditSector.SEEDING,
    "P22_FOUNDATION" to AuditSector.SEEDING,
    "P23_FOUNDATION" to AuditSector.SEEDING,
    "P24_FOUNDATION" to AuditSector.SEEDING,
    "P25_FOUNDATION" to AuditSector.SEEDING,
    "P26_FOUNDATION" to AuditSector.SEEDING,
  )

  private val ACTION_LABELS_AR: Map<String, String> = mapOf(
    // Generic ModuleAction keys
    "VIEW" to "استعراض بيانات",
    "CREATE" to "إنشاء سجل",
    "UPDATE" to "تعديل بيانات",
    "ARCHIVE" to "أرشفة سجل",
    "DELETE" to "حذف سجل",
    "APPROVE_LOCK" to "اعتماد وقفل",
    "EXPORT" to "تصدير بيانات",
    // Role switching & school setup
    "SWITCH_ROLE" to "تبديل الدور المحلي",
    "SWITCH_PROFILE" to "تبديل الملف الشخصي",
    "CONFIGURE_SCHOOL_TYPE" to "تحديد نوع المدرسة",
    "CONFIGURE_SCHOOL_TYPE_LOCKED" to "منع تغيير نوع المدرسة",
    // School structure
    "CREATE_GRADE_LEVEL" to "إضافة صف دراسي",
    "UPDATE_GRADE_LEVEL" to "تعديل صف دراسي",
    "ARCHIVE_GRADE_LEVEL" to "أرشفة صف دراسي",
    "DELETE_GRADE_LEVEL" to "حذف صف دراسي",
    "CREATE_SECTION" to "إضافة شعبة",
    "UPDATE_SECTION" to "تعديل شعبة",
    "ARCHIVE_SECTION" to "أرشفة شعبة",
    "DELETE_SECTION" to "حذف شعبة",
    "CREATE_SUBJECT" to "إضافة مادة دراسية",
    "UPDATE_SUBJECT" to "تعديل مادة دراسية",
    "ARCHIVE_SUBJECT" to "أرشفة مادة دراسية",
    "DELETE_SUBJECT" to "حذف مادة دراسية",
    // Students
    "VIEW_STUDENT" to "عرض ملف طالب",
    "CREATE_STUDENT" to "تسجيل طالب",
    "UPDATE_STUDENT" to "تعديل بيانات طالب",
    "WITHDRAW_STUDENT" to "سحب قيد طالب",
    "TRANSFER_STUDENT" to "نقل طالب",
    "PROMOTE_STUDENT" to "ترفيع طالب",
    "ARCHIVE_STUDENT" to "أرشفة طالب",
    "DELETE_STUDENT" to "حذف سجل طالب",
    // Teachers & identity links
    "CREATE_TEACHER" to "إضافة معلم",
    "UPDATE_TEACHER" to "تعديل بيانات معلم",
    "ARCHIVE_TEACHER" to "أرشفة معلم",
    "DELETE_TEACHER" to "حذف معلم",
    "ASSIGN_TEACHER" to "إسناد معلم",
    "REMOVE_ASSIGNMENT" to "إلغاء إسناد معلم",
    "LINK_TEACHER_PROFILE" to "ربط ملف معلم",
    "UNLINK_TEACHER_PROFILE" to "فك ربط ملف معلم",
    // Attendance
    "RECORD_ATTENDANCE" to "تسجيل حضور",
    "RECORD_ATTENDANCE_BATCH" to "حفظ حضور جماعي",
    "UPDATE_ATTENDANCE" to "تعديل سجل حضور",
    "DELETE_ATTENDANCE" to "حذف سجل حضور",
    // Grades & Exams
    "CREATE_EXAM" to "إنشاء امتحان",
    "RECORD_GRADE" to "رصد درجة",
    "UPDATE_GRADE" to "تعديل درجة",
    "MODIFY_LOCKED_GRADE_BLOCKED" to "منع تعديل درجة مقفلة",
    "SUBMIT_EXAM_REVIEW" to "إرسال امتحان للمراجعة",
    "RETURN_EXAM_DRAFT" to "إرجاع امتحان إلى مسودة",
    "APPROVE_LOCK_EXAM" to "اعتماد وقفل امتحان",
    "REOPEN_LOCKED_EXAM" to "إعادة فتح امتحان مقفل",
    "DELETE_EXAM" to "حذف امتحان",
    // Calendar & Tasks
    "CREATE_EVENT" to "إنشاء حدث مدرسي",
    "UPDATE_EVENT" to "تعديل حدث مدرسي",
    "ARCHIVE_EVENT" to "أرشفة حدث مدرسي",
    "DELETE_EVENT" to "حذف حدث مدرسي",
    "DISMISS_EVENT_REMINDER" to "إغلاق تذكير حدث",
    "CREATE_TASK" to "إنشاء مهمة",
    "UPDATE_TASK" to "تعديل مهمة",
    "REASSIGN_TASK" to "إعادة إسناد مهمة",
    "TASK_STATUS_CHANGE" to "تغيير حالة مهمة",
    "ARCHIVE_TASK" to "أرشفة مهمة",
    "DELETE_TASK" to "حذف مهمة",
    "DISMISS_TASK_REMINDER" to "إغلاق تذكير مهمة",
    // Finance
    "CREATE_FIN_CATEGORY" to "إنشاء بند مالي",
    "CREATE_FIN_CATEGORY_BLOCKED_BY_SCHOOL_TYPE" to "منع إنشاء بند مالي لنوع المدرسة",
    "CREATE_INVOICE" to "إنشاء فاتورة",
    "CREATE_INVOICE_BLOCKED_BY_SCHOOL_TYPE" to "منع إنشاء فاتورة لنوع المدرسة",
    "RECORD_INVOICE_PAYMENT" to "تسجيل دفعة فاتورة",
    "RECORD_PAYMENT_BLOCKED_BY_SCHOOL_TYPE" to "منع تسجيل دفعة لنوع المدرسة",
    "CREATE_VOUCHER" to "إنشاء سند مالي",
    "CREATE_VOUCHER_BLOCKED_BY_SCHOOL_TYPE" to "منع إنشاء سند لنوع المدرسة",
    "REVERSE_VOUCHER" to "عكس سند مالي",
    "DELETE_VOUCHER_BLOCKED" to "منع حذف سند مالي",
    "CANCEL_INVOICE" to "إلغاء فاتورة",
    "CANCEL_LEGACY_INVOICE" to "إلغاء فاتورة سابقة",
    "CANCEL_LEGACY_INVOICE_DENIED" to "رفض إلغاء فاتورة سابقة",
    "ARCHIVE_INVOICE" to "أرشفة فاتورة",
    "ARCHIVE_VOUCHER" to "أرشفة سند مالي",
    // Educational tools
    "CREATE_LESSON_PLAN" to "إنشاء خطة درس",
    "UPDATE_LESSON_PLAN" to "تحديث خطة درس",
    "DELETE_LESSON_PLAN" to "حذف خطة درس",
    "CREATE_QUESTION" to "إضافة سؤال لبنك الأسئلة",
    "DELETE_QUESTION" to "حذف سؤال من بنك الأسئلة",
    "CREATE_CLASSROOM_NOTE" to "إضافة ملاحظة صفية",
    "DELETE_CLASSROOM_NOTE" to "حذف ملاحظة صفية",
    // Digital office
    "CREATE_OFFICE_DOC" to "إنشاء معاملة رسمية",
    "CREATE_CONFIDENTIAL_DOC" to "منع إنشاء وثيقة سرية",
    "CONFIDENTIAL_DOC_ACCESS" to "منع وصول لوثيقة سرية",
    "TRANSITION_OFFICE_DOC" to "تحديث حالة معاملة",
    "ASSIGN_OFFICE_DOC" to "إحالة معاملة رسمية",
    "ASSIGN_CONFIDENTIAL_DOC" to "منع إحالة وثيقة سرية",
    "ADD_OFFICE_ATTACHMENT" to "إضافة مرفق لمعاملة",
    "ADD_CONFIDENTIAL_ATT" to "منع إضافة مرفق لوثيقة سرية",
    "DELETE_OFFICE_DOC" to "حذف مسودة معاملة",
    // Seeding
    "SEED_SCHOOL" to "تهيئة المدرسة التجريبية",
    "SEED_ACADEMIC_STRUCTURE" to "تهيئة الهيكل الدراسي التجريبي",
    "SEED_ATTENDANCE_AND_GRADES" to "تهيئة الحضور والدرجات التجريبية",
    "SEED_CALENDAR_AND_TASKS" to "تهيئة التقويم والمهام التجريبية",
    "SEED_FINANCE_AND_EDU_TOOLS" to "تهيئة المالية والأدوات التجريبية",
    "SEED_DIGITAL_OFFICE" to "تهيئة المكتب الرقمي التجريبي",
    "SEED_TEACHER_LINKS" to "تهيئة روابط المعلمين التجريبية",
  )

  private const val KNOWN_ID_PREFIXES =
    "profile|tchr|stu|exam|task|att|plan|qst|note|vch|inv|doc|year|grade|sec|subj|asg|audit"

  private val LABEL_WITH_ID_REGEX = Regex(
    """((?:ملف|سجل)\s+(?:المعلم|الطالب|الموظف))\s*\(\s*(?:$KNOWN_ID_PREFIXES)_[A-Za-z0-9_-]{3,}\s*\)""",
  )
  private val PARENTHETICAL_TRAILING_ID_REGEX = Regex(
    """(?<=[\p{InArabic}»"])\s*\(\s*(?:$KNOWN_ID_PREFIXES)_[A-Za-z0-9_-]{3,}\s*\)""",
  )
  private val DASH_INLINE_ID_REGEX = Regex(
    """\s*[—–-]\s*(?:$KNOWN_ID_PREFIXES)_[A-Za-z0-9_-]{3,}(?=\s|[).،,]|$)""",
  )
  private val STANDALONE_TECH_ID_REGEX = Regex(
    """(?<![A-Za-z0-9_])(?:$KNOWN_ID_PREFIXES)_[A-Za-z0-9_-]{3,}(?![A-Za-z0-9_])""",
  )
  private val MULTI_SPACE_REGEX = Regex(""" {2,}""")
  private val SPACE_BEFORE_PUNCT_REGEX = Regex("""\s+([.،,])""")

  fun mapSector(rawModule: String): AuditSector {
    val key = rawModule.trim().uppercase(Locale.US)
    return MODULE_TO_SECTOR[key] ?: AuditSector.OTHER
  }

  fun translateModule(rawModule: String): String = mapSector(rawModule).labelAr

  fun translateAction(rawAction: String): String {
    val key = rawAction.trim().uppercase(Locale.US)
    ACTION_LABELS_AR[key]?.let { return it }

    if (key.startsWith("TEACHER_SCOPE_DENIED_")) {
      val base = key.removePrefix("TEACHER_SCOPE_DENIED_")
      val baseLabel = ACTION_LABELS_AR[base]
      return if (baseLabel != null) "رفض نطاق المعلم ($baseLabel)" else "رفض عملية خارج نطاق المعلم"
    }
    if (key.endsWith("_BLOCKED_BY_SCHOOL_TYPE")) {
      return "منع إجراء وفق نوع المدرسة"
    }
    if (key.endsWith("_UNKNOWN_SCHOOL_TYPE")) {
      return "رفض إجراء لعدم تحديد نوع المدرسة"
    }
    if (key.startsWith("SEED_")) {
      return "تهيئة بيانات تجريبية"
    }
    return UNKNOWN_ACTION_LABEL_AR
  }

  fun resolveActor(
    actorProfileId: String,
    actorRole: SchoolRole,
    profilesById: Map<String, LocalRoleProfile>,
  ): AuditActorDisplay {
    val roleLabel = actorRole.arabicLabel()
    val profile = profilesById[actorProfileId.trim()]
    return if (profile != null && profile.displayName.isNotBlank()) {
      AuditActorDisplay(
        nameAr = profile.displayName.trim(),
        roleAr = roleLabel,
        isNameResolved = true,
        noteAr = DYNAMIC_ACTOR_NOTE_AR,
      )
    } else {
      AuditActorDisplay(
        nameAr = ACTOR_NAME_UNAVAILABLE_LABEL_AR,
        roleAr = roleLabel,
        isNameResolved = false,
        noteAr = MISSING_ACTOR_NOTE_AR,
      )
    }
  }

  /**
   * Conservatively formats `summaryAr` for user-facing display without changing stored DB rows
   * or altering Arabic meaning.
   *
   * - Known profile IDs are replaced with the current profile's Arabic display name.
   * - Supplemental trailing `(prefix_id)` tokens after Arabic names/quotes are removed.
   * - Inline ` — prefix_id` suffixes are removed.
   * - Remaining standalone strict-prefix internal IDs (e.g. `tchr_demo_01`, `vch_abc123`)
   *   are replaced with `"معرّف داخلي"` rather than deleting surrounding Arabic words.
   * - Human-readable reference numbers (`INV-2026-001`, `VCH-2026-001`, `2026-2027`) are untouched.
   */
  fun sanitizeSummaryForDisplay(
    rawSummary: String,
    profilesById: Map<String, LocalRoleProfile> = emptyMap(),
  ): String {
    var result = rawSummary.trim()
    if (result.isEmpty()) return "عملية مسجلة بدون وصف."

    // Replace exact known profile IDs longest-first (e.g. profile_demo_teacher_2 before profile_demo_teacher).
    val sortedProfiles = profilesById.entries
      .filter { it.key.isNotBlank() && it.value.displayName.isNotBlank() }
      .sortedByDescending { it.key.length }
    for ((id, profile) in sortedProfiles) {
      if (result.contains(id)) {
        result = result.replace(id, profile.displayName.trim())
      }
    }

    // Keep Arabic meaning intact when an ID stands inside "(ملف|سجل) (المعلم|الطالب|الموظف) (<id>)".
    result = LABEL_WITH_ID_REGEX.replace(result, "$1 (معرّف داخلي)")
    // Remove supplemental "(tech_id)" after an already-named Arabic entity.
    result = PARENTHETICAL_TRAILING_ID_REGEX.replace(result, "")
    // Remove inline " — tech_id" suffix inside labels.
    result = DASH_INLINE_ID_REGEX.replace(result, "")
    // Replace any remaining strict internal IDs without destroying sentence structure.
    result = STANDALONE_TECH_ID_REGEX.replace(result, "معرّف داخلي")
    // Tidy accidental whitespace only.
    result = MULTI_SPACE_REGEX.replace(result, " ")
    result = SPACE_BEFORE_PUNCT_REGEX.replace(result, "$1")
    return result.trim()
  }

  fun formatListTimestamp(epochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): String {
    val timeText = SimpleDateFormat("HH:mm", Locale.US).format(Date(epochMs))
    val entryCal = Calendar.getInstance().apply { timeInMillis = epochMs }
    val todayCal = Calendar.getInstance().apply { timeInMillis = nowEpochMs }
    val yesterdayCal = Calendar.getInstance().apply {
      timeInMillis = nowEpochMs
      add(Calendar.DAY_OF_YEAR, -1)
    }

    return when {
      isSameDay(entryCal, todayCal) -> "اليوم • $timeText"
      isSameDay(entryCal, yesterdayCal) -> "الأمس • $timeText"
      else -> {
        val dateText = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(epochMs))
        "$dateText • $timeText"
      }
    }
  }

  fun formatFullTimestamp(epochMs: Long): String =
    SimpleDateFormat("yyyy/MM/dd • HH:mm:ss", Locale.US).format(Date(epochMs))

  fun toDisplayModels(
    entries: List<LocalAuditEntry>,
    profiles: List<LocalRoleProfile>,
    nowEpochMs: Long = System.currentTimeMillis(),
  ): List<AuditEntryDisplay> {
    val profilesById = profiles.associateBy { it.id.trim() }
    return entries.map { entry ->
      val sector = mapSector(entry.module)
      AuditEntryDisplay(
        entry = entry,
        sector = sector,
        sectorLabelAr = sector.labelAr,
        actionLabelAr = translateAction(entry.action),
        outcomeLabelAr = if (entry.allowed) "مسموح" else "مرفوض",
        summaryDisplayAr = sanitizeSummaryForDisplay(entry.summaryAr, profilesById),
        actor = resolveActor(entry.actorProfileId, entry.actorRole, profilesById),
        listTimestampAr = formatListTimestamp(entry.createdAtEpochMs, nowEpochMs),
        fullTimestampAr = formatFullTimestamp(entry.createdAtEpochMs),
      )
    }
  }

  fun filter(
    items: List<AuditEntryDisplay>,
    criteria: AuditFilterCriteria,
    nowEpochMs: Long = System.currentTimeMillis(),
  ): List<AuditEntryDisplay> {
    if (!criteria.hasActiveFilter) return items

    val normalizedQuery = normalizeArabicForSearch(criteria.query)
    val minEpochMs = computeMinEpochForDateRange(criteria.dateRange, nowEpochMs)

    return items.filter { item ->
      val outcomeOk = when (criteria.outcome) {
        AuditOutcomeFilter.ALL -> true
        AuditOutcomeFilter.ALLOWED -> item.entry.allowed
        AuditOutcomeFilter.DENIED -> !item.entry.allowed
      }
      if (!outcomeOk) return@filter false

      if (criteria.sector != null && item.sector != criteria.sector) return@filter false
      if (criteria.role != null && item.entry.actorRole != criteria.role) return@filter false
      if (minEpochMs != null && item.entry.createdAtEpochMs < minEpochMs) return@filter false

      if (normalizedQuery.isNotEmpty()) {
        val haystack = normalizeArabicForSearch(
          buildString {
            append(item.summaryDisplayAr).append(' ')
            append(item.actor.nameAr).append(' ')
            append(item.actor.roleAr).append(' ')
            append(item.sectorLabelAr).append(' ')
            append(item.actionLabelAr).append(' ')
            append(item.outcomeLabelAr)
          },
        )
        if (!haystack.contains(normalizedQuery)) return@filter false
      }
      true
    }
  }

  internal fun normalizeArabicForSearch(input: String): String =
    input
      .trim()
      .lowercase(Locale.ROOT)
      .replace('أ', 'ا')
      .replace('إ', 'ا')
      .replace('آ', 'ا')
      .replace('ة', 'ه')
      .replace('ى', 'ي')
      .replace("ـ", "")

  private fun computeMinEpochForDateRange(range: AuditDateRangeFilter, nowEpochMs: Long): Long? {
    if (range == AuditDateRangeFilter.ALL) return null
    val cal = Calendar.getInstance().apply {
      timeInMillis = nowEpochMs
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    return when (range) {
      AuditDateRangeFilter.ALL -> null
      AuditDateRangeFilter.TODAY -> cal.timeInMillis
      AuditDateRangeFilter.LAST_7_DAYS -> {
        cal.add(Calendar.DAY_OF_YEAR, -6)
        cal.timeInMillis
      }
      AuditDateRangeFilter.LAST_30_DAYS -> {
        cal.add(Calendar.DAY_OF_YEAR, -29)
        cal.timeInMillis
      }
    }
  }

  private fun isSameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
      a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
