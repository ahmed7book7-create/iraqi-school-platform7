package com.iraqischool.platform.local.model

/**
 * Pure Kotlin models for Phase 3A / 3A.1 — Hierarchical Academic Analytics.
 *
 * Design guarantees:
 * - Nullable percentages (`Double?`) explicitly represent insufficient data rather than misleading `0.0%`.
 * - Every percentage includes a clear Arabic denominator description.
 * - Main academic results & comparisons are computed ONLY from `APPROVED_LOCKED` exams.
 * - Unknown/blank attendance statuses are excluded from numerator and denominator and tracked separately.
 * - Ungraded students (only within sections having available approved exams) are tracked separately
 *   and NEVER counted as failing.
 * - Grade distribution bands strictly mirror `GradeCalculator.gradeBandAr`.
 * - Zero financial fields belong in these models (hierarchical finance is Phase 3B).
 */
data class AttendanceRollup(
  val totalRecords: Int = 0,
  val presentCount: Int = 0,
  val lateCount: Int = 0,
  val absentCount: Int = 0,
  val excusedCount: Int = 0,
  val unknownStatusCount: Int = 0,
  val attendanceRatePercent: Double? = null,
  val absenceRatePercent: Double? = null,
  val denominatorLabelAr: String = "لا توجد سجلات حضور بحالة معروفة",
) {
  val hasData: Boolean get() = totalRecords > 0
}

/**
 * Mirrors the canonical 6 bands from [GradeCalculator.gradeBandAr]:
 * ممتاز (90–100%)، جيد جداً (80–89%)، جيد (70–79%)، متوسط (60–69%)، مقبول (50–59%)، راسب (< 50%).
 */
data class GradeDistributionBuckets(
  val excellent: Int = 0,
  val veryGood: Int = 0,
  val good: Int = 0,
  val fair: Int = 0,
  val acceptable: Int = 0,
  val failed: Int = 0,
) {
  val total: Int get() = excellent + veryGood + good + fair + acceptable + failed
}

data class GradesRollup(
  val activeExamsCount: Int = 0,
  val approvedLockedExamsCount: Int = 0,
  val underReviewExamsCount: Int = 0,
  val draftExamsCount: Int = 0,
  val recordedGradesCount: Int = 0,
  val excludedOutOfPoolGradesCount: Int = 0,
  val excludedInvalidGradesCount: Int = 0,
  val studentsWithGradesCount: Int = 0,
  val studentsWithoutGradesCount: Int = 0,
  val studentsWithoutAvailableExamsCount: Int = 0,
  val fullyGradedStudentsCount: Int = 0,
  val expectedGradeEntriesCount: Int = 0,
  val gradeEntryCoveragePercent: Double? = null,
  val passedGradesCount: Int = 0,
  val failedGradesCount: Int = 0,
  val averagePercentage: Double? = null,
  val passRatePercent: Double? = null,
  val hasCustomPassingThreshold: Boolean = false,
  val distribution: GradeDistributionBuckets = GradeDistributionBuckets(),
  val denominatorLabelAr: String = "لا توجد نتائج معتمدة بعد",
) {
  val hasData: Boolean get() = recordedGradesCount > 0
  val hasNonApprovedExams: Boolean get() = draftExamsCount > 0 || underReviewExamsCount > 0
}

data class SubjectAcademicAnalytics(
  val subjectId: String,
  val subjectNameAr: String,
  val subjectCode: String,
  val sectionId: String? = null,
  val activeStudentPoolCount: Int = 0,
  val grades: GradesRollup = GradesRollup(),
  val completionRatePercent: Double? = null,
)

data class SectionAcademicAnalytics(
  val sectionId: String,
  val sectionNameAr: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val roomLabel: String = "",
  val capacity: Int = 0,
  val activeStudentsCount: Int = 0,
  val attendance: AttendanceRollup = AttendanceRollup(),
  val grades: GradesRollup = GradesRollup(),
  val subjects: List<SubjectAcademicAnalytics> = emptyList(),
)

data class GradeAcademicAnalytics(
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val stageType: String,
  val sortOrder: Int,
  val activeSectionsCount: Int = 0,
  val activeStudentsCount: Int = 0,
  val attendance: AttendanceRollup = AttendanceRollup(),
  val grades: GradesRollup = GradesRollup(),
  val sections: List<SectionAcademicAnalytics> = emptyList(),
  val subjects: List<SubjectAcademicAnalytics> = emptyList(),
) {
  val hasComparableSections: Boolean
    get() = sections.count { it.attendance.hasData || it.grades.hasData } >= 2
}

data class TeacherAcademicAnalytics(
  val teacherId: String,
  val teacherName: String,
  val employeeCode: String,
  val employmentStatusLabelAr: String,
  val assignedSectionsCount: Int = 0,
  val assignedSubjectsCount: Int = 0,
  val weeklyPeriodsTotal: Int = 0,
  val assignedSubjectNames: List<String> = emptyList(),
  val assignedSectionIds: List<String> = emptyList(),
  val attendance: AttendanceRollup? = null,
  val grades: GradesRollup? = null,
  val subjects: List<SubjectAcademicAnalytics> = emptyList(),
)

data class HierarchicalAcademicAnalyticsSnapshot(
  val academicYearId: String,
  val academicYearLabel: String,
  val availableYears: List<LocalAcademicYear> = emptyList(),
  val isTeacherScopedView: Boolean = false,
  val allowStudents: Boolean = true,
  val allowAttendance: Boolean = true,
  val allowGrades: Boolean = true,
  val allowTeachers: Boolean = true,
  val activeStudentsCount: Int = 0,
  val activeSectionsCount: Int = 0,
  val activeGradesCount: Int = 0,
  val attendance: AttendanceRollup? = null,
  val grades: GradesRollup? = null,
  val gradeBreakdown: List<GradeAcademicAnalytics> = emptyList(),
  val subjectBreakdown: List<SubjectAcademicAnalytics> = emptyList(),
  val teacherBreakdown: List<TeacherAcademicAnalytics> = emptyList(),
) {
  val hasComparableGrades: Boolean
    get() = gradeBreakdown.count { it.attendance.hasData || it.grades.hasData } >= 2

  fun gradeById(gradeId: String?): GradeAcademicAnalytics? =
    if (gradeId == null) null else gradeBreakdown.firstOrNull { it.gradeLevelId == gradeId }

  fun sectionById(sectionId: String?): SectionAcademicAnalytics? {
    if (sectionId == null) return null
    for (g in gradeBreakdown) {
      val hit = g.sections.firstOrNull { it.sectionId == sectionId }
      if (hit != null) return hit
    }
    return null
  }

  fun subjectById(subjectId: String?): SubjectAcademicAnalytics? =
    if (subjectId == null) null else subjectBreakdown.firstOrNull { it.subjectId == subjectId }
}
