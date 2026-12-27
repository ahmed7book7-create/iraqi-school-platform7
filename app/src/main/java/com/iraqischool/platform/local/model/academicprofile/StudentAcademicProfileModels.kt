package com.iraqischool.platform.local.model.academicprofile

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.AttendanceStats
import com.iraqischool.platform.local.model.ExamModel
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentGradeModel

/**
 * Pure Kotlin domain models for the Unified Student Academic Profile (PHASE C4.1).
 *
 * NOT wired to Room DB, DAOs, Repositories, or UI yet.
 * Enforces Decisions A–E at the type level:
 * - Decision A: Cross-subject read-only entries CANNOT carry individual exams or scores.
 * - Decision B: Sensitive contact fields are separated into a nullable admin-only object.
 * - Decision D: Official approved metrics are strictly separated from derived analytical indicators,
 *   and NO weightPercent or official final GPA is fabricated.
 * - Decision E: Snapshot binds explicitly to a single requested academicYearId.
 */
enum class AcademicTerm(
  val labelAr: String,
  val chronologicalOrder: Int?,
) {
  TERM_1("الفصل الدراسي الأول", 1),
  MID_YEAR("نصف السنة", 2),
  TERM_2("الفصل الدراسي الثاني", 3),
  FINAL_YEAR("نهاية العام", 4),
  UNSPECIFIED("غير محدد", null);

  companion object {
    fun fromWire(value: String?): AcademicTerm =
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: UNSPECIFIED
  }
}

enum class AcademicProgressionTrend(val labelAr: String) {
  IMPROVING("تحسّن ملحوظ"),
  STABLE("مستقر"),
  DECLINING("تراجع يحتاج متابعة"),
  INSUFFICIENT_DATA("بيانات غير كافية للمقارنة"),
}

/**
 * Teaching-safe basic student identity visible to authorized viewers (including TEACHER in scope).
 */
data class AcademicProfileBasicIdentity(
  val studentId: String,
  val schoolId: String,
  val studentCode: String,
  val fullName: String,
  val gender: StudentGender,
  val academicYearId: String,
  val academicYearLabel: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val sectionId: String,
  val sectionNameAr: String,
  val enrollmentStatus: StudentEnrollmentStatus,
  val isArchived: Boolean,
)

/**
 * Sensitive student PII (Decision B).
 * MUST be `null` whenever returned to SchoolRole.TEACHER from the Repository layer.
 */
data class AcademicProfileSensitiveContact(
  val guardianName: String?,
  val guardianPhone: String,
  val address: String,
  val studentNotes: String,
  val dateOfBirthIso: String,
)

/**
 * Pure read-only summary for a subject owned by another teacher (Decision A).
 *
 * Security invariant by construction:
 * - Derived EXCLUSIVELY from exams where `workflowStatus == APPROVED_LOCKED`,
 *   `grade.isLocked == true`, and `!exam.isArchived`.
 * - Intentionally omits `examId`, `examTitle`, `examDateIso`, and any individual score list.
 * - Immediately disappears or recomputes if an exam is reopened out of `APPROVED_LOCKED`.
 */
data class CrossSubjectApprovedSummary(
  val subjectId: String,
  val subjectNameAr: String,
  val approvedExamsCount: Int,
  val passedApprovedExamsCount: Int,
  val failedApprovedExamsCount: Int,
  /** Unweighted mean of per-exam percentages (not an official weighted GPA). */
  val unweightedApprovedPercent: Double,
  val resultBandAr: String,
  val isWeighted: Boolean = false,
  val sourceStatus: GradeWorkflowStatus = GradeWorkflowStatus.APPROVED_LOCKED,
) {
  init {
    require(sourceStatus == GradeWorkflowStatus.APPROVED_LOCKED) {
      "CrossSubjectApprovedSummary MUST originate exclusively from APPROVED_LOCKED exams."
    }
    require(!isWeighted) {
      "CrossSubjectApprovedSummary is unweighted in C4 (Decision D)."
    }
    require(approvedExamsCount >= 1) {
      "CrossSubjectApprovedSummary MUST NOT be emitted when approvedExamsCount == 0."
    }
  }
}

/**
 * Classroom note scoped strictly to its subject/section owner (Decision B).
 */
data class ScopedClassroomNoteSummary(
  val noteId: String,
  val subjectId: String,
  val sectionId: String,
  val noteDateIso: String,
  val category: String,
  val rating: Int,
  val observation: String,
  val recommendedAction: String,
)

/**
 * Type-safe separation of subject visibility inside the Unified Student Academic Profile.
 */
sealed interface AcademicProfileSubjectEntry {
  val subjectId: String
  val subjectNameAr: String

  /**
   * Full subject details accessible ONLY to the subject owner (TEACHER within scope)
   * or authorized school leadership (PRINCIPAL / VICE_PRINCIPAL).
   */
  data class OwnedOrLeadershipEntry(
    override val subjectId: String,
    override val subjectNameAr: String,
    val isCurrentViewerOwner: Boolean,
    val exams: List<ExamModel>,
    val grades: List<StudentGradeModel>,
    val approvedSummary: CrossSubjectApprovedSummary?,
    val classroomNotes: List<ScopedClassroomNoteSummary>,
    val draftOrReviewCount: Int,
  ) : AcademicProfileSubjectEntry

  /**
   * Read-only approved summary of another teacher's subject (Decision A).
   * Cannot contain drafts, under-review exams, individual scores, or classroom notes.
   */
  data class ReadOnlyApprovedSummaryEntry(
    override val subjectId: String,
    override val subjectNameAr: String,
    val summary: CrossSubjectApprovedSummary,
  ) : AcademicProfileSubjectEntry
}

/**
 * Official metrics strictly grounded in APPROVED_LOCKED records (Decision D).
 * `officialFinalGpaPercent` remains null until an official weighting policy is approved.
 */
data class OfficialApprovedMetrics(
  val approvedSubjectsCount: Int,
  val approvedExamsCount: Int,
  val passedApprovedExamsCount: Int,
  val failedApprovedExamsCount: Int,
  val officialFinalGpaPercent: Double? = null,
  val officialGpaUnavailableReasonAr: String =
    "لا توجد سياسة أوزان رسمية معتمدة لاحتساب المعدل النهائي.",
  val attendance: AttendanceStats,
) {
  init {
    require(officialFinalGpaPercent == null) {
      "officialFinalGpaPercent MUST remain null in C4 until an official weighting policy is approved (Decision D)."
    }
  }
}

/**
 * Non-official analytical indicators derived strictly from viewer-authorized data (Decisions A & D).
 * For TEACHER, MUST exclude DRAFT/UNDER_REVIEW grades from any other teacher's subject.
 */
data class DerivedAnalyticalIndicators(
  val isOfficial: Boolean = false,
  val isWeighted: Boolean = false,
  val disclaimerAr: String =
    "مؤشر تحليلي غير رسمي وغير موزون — يُستخدم للمتابعة التربوية فقط ولا يمثل معدلاً رسمياً.",
  val unweightedMeanPercentAcrossAuthorizedSubjects: Double?,
  val strengthSubjectNames: List<String>,
  val improvementFocusSubjectNames: List<String>,
  val termProgression: AcademicProgressionTrend,
  val termAverages: List<TermAnalyticalPoint>,
) {
  init {
    require(!isOfficial) {
      "DerivedAnalyticalIndicators MUST always be marked isOfficial = false."
    }
    require(!isWeighted) {
      "DerivedAnalyticalIndicators MUST remain unweighted in C4 (Decision D)."
    }
  }
}

data class TermAnalyticalPoint(
  val term: AcademicTerm,
  val approvedExamsCount: Int,
  val unweightedPercent: Double,
) {
  init {
    require(term != AcademicTerm.UNSPECIFIED) {
      "UNSPECIFIED exams MUST NOT be included in term progression comparisons."
    }
  }
}

/**
 * Complete role-filtered snapshot of a student's Unified Academic Profile for one academic year.
 */
data class StudentAcademicProfileSnapshot(
  val viewerRole: SchoolRole,
  val academicYearId: String,
  val isHistoricalYear: Boolean,
  val basicIdentity: AcademicProfileBasicIdentity,
  /** NULL for TEACHER (Decision B). */
  val sensitiveContact: AcademicProfileSensitiveContact?,
  /** Empty for ADMIN_STAFF; strictly filtered per Decision A for TEACHER. */
  val subjectEntries: List<AcademicProfileSubjectEntry>,
  /** NULL for ADMIN_STAFF. */
  val officialMetrics: OfficialApprovedMetrics?,
  /** NULL for ADMIN_STAFF. */
  val derivedIndicators: DerivedAnalyticalIndicators?,
  /** Filtered strictly to current year for TEACHER (Decision E). */
  val enrollmentHistory: List<StudentEnrollmentRecord>,
  /** Filtered strictly by AcademicChangeVisibilityPolicy per role. */
  val changeLogs: List<AcademicChangeLogEntry>,
)
