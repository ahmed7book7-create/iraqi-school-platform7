package com.iraqischool.platform.local.model.academicprofile

import com.iraqischool.platform.core.model.SchoolRole

/**
 * Pure Kotlin domain models and visibility policy for structured Academic Change Logs
 * (`local_academic_change_logs` in C4.2).
 *
 * NOT wired to Room DB, DAOs, Repositories, or UI yet.
 */
enum class AcademicChangeVisibilityScope {
  /** Visible to leadership, subject owner (full), and other teachers ONLY without individual score values. */
  OFFICIAL_LOCKED,
  /** Visible strictly to leadership and the owning subject teacher within scope. */
  SUBJECT_OWNER_ONLY,
  /** Visible strictly to leadership and ADMIN_STAFF (never raw admin notes to TEACHER). */
  ADMIN_ONLY,
}

enum class AcademicChangeEventType(
  val labelAr: String,
  val defaultVisibilityScope: AcademicChangeVisibilityScope,
) {
  GRADE_CREATED("رصد درجة جديدة", AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY),
  GRADE_UPDATED("تعديل درجة", AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY),
  EXAM_SUBMITTED_FOR_REVIEW("إرسال امتحان للمراجعة", AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY),
  EXAM_RETURNED_TO_DRAFT("إرجاع امتحان إلى مسودة", AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY),
  EXAM_APPROVED_LOCKED("اعتماد وقفل امتحان", AcademicChangeVisibilityScope.OFFICIAL_LOCKED),
  EXAM_REOPENED("إعادة فتح امتحان معتمد", AcademicChangeVisibilityScope.OFFICIAL_LOCKED),
  STUDENT_ENROLLED("تسجيل قيد جديد", AcademicChangeVisibilityScope.ADMIN_ONLY),
  STUDENT_TRANSFERRED("نقل طالب بين الشعب", AcademicChangeVisibilityScope.ADMIN_ONLY),
  STUDENT_PROMOTED("ترقية طالب لعام جديد", AcademicChangeVisibilityScope.ADMIN_ONLY),
  STUDENT_WITHDRAWN("انسحاب طالب", AcademicChangeVisibilityScope.ADMIN_ONLY),
  STUDENT_GRADUATED("تخرج طالب", AcademicChangeVisibilityScope.ADMIN_ONLY),
  OWNERSHIP_CONFLICT_DETECTED("رصد تعارض ملكية مادة", AcademicChangeVisibilityScope.ADMIN_ONLY);

  companion object {
    fun fromWire(value: String?): AcademicChangeEventType? =
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
  }
}

data class AcademicChangeLogEntry(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val studentId: String?,
  val sectionId: String?,
  val subjectId: String?,
  val examId: String?,
  val eventType: AcademicChangeEventType,
  val visibilityScope: AcademicChangeVisibilityScope,
  /** MUST be redacted (`null`) before emitting OFFICIAL_LOCKED entries to non-owner teachers. */
  val previousValue: String?,
  /** MUST be redacted (`null`) before emitting OFFICIAL_LOCKED entries to non-owner teachers. */
  val newValue: String?,
  /** MUST never contain guardianPhone, address, student.notes, or classroom_notes text. */
  val reasonAr: String?,
  val actorProfileId: String,
  val actorRole: String,
  val createdAtEpochMs: Long,
)

/**
 * Pure deterministic visibility filter enforcing Decisions A, B, and E on change logs.
 */
object AcademicChangeVisibilityPolicy {

  fun canViewRaw(
    role: SchoolRole,
    entry: AcademicChangeLogEntry,
    isOwnerOfSubjectInCurrentYear: Boolean,
    isCurrentAcademicYear: Boolean,
  ): Boolean = when (role) {
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL,
    -> true

    SchoolRole.TEACHER -> {
      if (!isCurrentAcademicYear) return false
      when (entry.visibilityScope) {
        AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY -> isOwnerOfSubjectInCurrentYear
        AcademicChangeVisibilityScope.OFFICIAL_LOCKED -> isOwnerOfSubjectInCurrentYear
        AcademicChangeVisibilityScope.ADMIN_ONLY -> false
      }
    }

    SchoolRole.ADMIN_STAFF -> entry.visibilityScope == AcademicChangeVisibilityScope.ADMIN_ONLY &&
      entry.eventType in setOf(
        AcademicChangeEventType.STUDENT_ENROLLED,
        AcademicChangeEventType.STUDENT_TRANSFERRED,
        AcademicChangeEventType.STUDENT_PROMOTED,
        AcademicChangeEventType.STUDENT_WITHDRAWN,
        AcademicChangeEventType.STUDENT_GRADUATED,
      )

    SchoolRole.ACCOUNTANT,
    SchoolRole.TECH_ADMIN,
    -> false
  }

  /**
   * Returns a redacted version for non-owner teachers viewing OFFICIAL_LOCKED events
   * (Decision A), or `null` if the entry MUST be hidden completely.
   */
  fun projectForViewer(
    role: SchoolRole,
    entry: AcademicChangeLogEntry,
    isOwnerOfSubjectInCurrentYear: Boolean,
    isCurrentAcademicYear: Boolean,
    isStudentInTeacherSection: Boolean,
  ): AcademicChangeLogEntry? {
    if (canViewRaw(role, entry, isOwnerOfSubjectInCurrentYear, isCurrentAcademicYear)) {
      return entry
    }
    if (role == SchoolRole.TEACHER && isCurrentAcademicYear && isStudentInTeacherSection) {
      if (entry.visibilityScope == AcademicChangeVisibilityScope.OFFICIAL_LOCKED) {
        return entry.copy(
          previousValue = null,
          newValue = null,
          reasonAr = null,
        )
      }
      if (entry.eventType == AcademicChangeEventType.STUDENT_TRANSFERRED) {
        return entry.copy(
          previousValue = null,
          newValue = null,
          reasonAr = null,
        )
      }
    }
    return null
  }
}
