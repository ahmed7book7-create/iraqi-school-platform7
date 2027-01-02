package com.iraqischool.platform.local.model

import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import kotlin.math.roundToInt

enum class AttendanceStatus(val labelAr: String) {
  PRESENT("حاضر"),
  ABSENT("غائب"),
  LATE("متأخر"),
  EXCUSED("إجازة");

  companion object {
    /**
     * Strict parser for analytics/accuracy paths: returns `null` for blank or unknown status
     * values instead of silently defaulting to [PRESENT].
     */
    fun fromWireOrNull(value: String?): AttendanceStatus? {
      val trimmed = value?.trim().orEmpty()
      if (trimmed.isEmpty()) return null
      return entries.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
    }

    /**
     * Legacy non-null parser retained for untouched existing repositories.
     * Analytics code must use [fromWireOrNull].
     */
    fun fromWire(value: String?): AttendanceStatus =
      fromWireOrNull(value) ?: PRESENT
  }
}

enum class ExamType(val labelAr: String) {
  DAILY_QUIZ("امتحان يومي"),
  MONTHLY("امتحان شهري"),
  MID_TERM("نصف السنة"),
  FINAL("نهائي"),
  PRACTICAL("عملي / تطبيقي");

  companion object {
    fun fromWire(value: String?): ExamType =
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: MONTHLY
  }
}

enum class GradeWorkflowStatus(val labelAr: String) {
  DRAFT("مسودة"),
  UNDER_REVIEW("قيد المراجعة"),
  APPROVED_LOCKED("معتمد ومقفل");

  companion object {
    fun fromWire(value: String?): GradeWorkflowStatus =
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: DRAFT
  }
}

data class AttendanceRecordModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val sectionId: String,
  val sectionDisplayLabel: String,
  val studentId: String,
  val studentCode: String,
  val studentName: String,
  val attendanceDateIso: String,
  val status: AttendanceStatus,
  val note: String,
  val recordedByRole: String,
  val isDemoData: Boolean,
)

data class AttendanceStats(
  val totalRecords: Int = 0,
  val presentCount: Int = 0,
  val absentCount: Int = 0,
  val lateCount: Int = 0,
  val excusedCount: Int = 0,
) {
  /**
   * Attendance rate counts PRESENT and LATE as attended over total recorded entries.
   */
  val attendanceRatePercent: Double
    get() = if (totalRecords == 0) 0.0
    else (((presentCount + lateCount) * 1000.0) / totalRecords).roundToInt() / 10.0

  val absenceRatePercent: Double
    get() = if (totalRecords == 0) 0.0
    else ((absentCount * 1000.0) / totalRecords).roundToInt() / 10.0
}

data class ExamModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val sectionId: String,
  val sectionDisplayLabel: String,
  val subjectId: String,
  val subjectNameAr: String,
  val title: String,
  val examType: ExamType,
  val academicTerm: AcademicTerm = AcademicTerm.UNSPECIFIED,
  val examDateIso: String,
  val maxScore: Double,
  val passingScore: Double,
  val workflowStatus: GradeWorkflowStatus,
  val isArchived: Boolean,
  val approvedByProfileId: String?,
  val approvedByRole: String?,
  val approvedAtEpochMs: Long?,
  val isDemoData: Boolean,
  val gradedCount: Int = 0,
  val averagePercent: Double = 0.0,
  val passCount: Int = 0,
  val failCount: Int = 0,
) {
  val isLocked: Boolean get() = workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED
}

data class StudentGradeModel(
  val id: String,
  val schoolId: String,
  val examId: String,
  val studentId: String,
  val studentCode: String,
  val studentName: String,
  val score: Double,
  val maxScore: Double,
  val passingScore: Double,
  val percentage: Double,
  val passed: Boolean,
  val gradeBandAr: String,
  val note: String,
  val isLocked: Boolean,
  val recordedByRole: String,
)

data class ExamSummaryStats(
  val gradedCount: Int = 0,
  val totalScoreSum: Double = 0.0,
  val averageScore: Double = 0.0,
  val averagePercent: Double = 0.0,
  val highestScore: Double = 0.0,
  val lowestScore: Double = 0.0,
  val passCount: Int = 0,
  val failCount: Int = 0,
) {
  val passRatePercent: Double
    get() = if (gradedCount == 0) 0.0
    else ((passCount * 1000.0) / gradedCount).roundToInt() / 10.0
}

data class StudentGradeSummary(
  val studentId: String,
  val studentName: String,
  val studentCode: String,
  val examsCount: Int,
  val totalEarned: Double,
  val totalMax: Double,
  val overallPercent: Double,
  val passedAll: Boolean,
  val resultBandAr: String,
  val approvedSubjectsCount: Int = 0,
  val passedApprovedExamsCount: Int = 0,
  val failedApprovedExamsCount: Int = 0,
  val draftOrReviewCount: Int = 0,
  val isWeighted: Boolean = false,
  val isOfficialFinalGpa: Boolean = false,
) {
  val hasApprovedResults: Boolean get() = examsCount > 0
}

object GradeCalculator {
  fun percentage(score: Double, maxScore: Double): Double {
    if (!score.isFinite() || !maxScore.isFinite() || maxScore <= 0.0) return 0.0
    return ((score / maxScore) * 1000.0).roundToInt() / 10.0
  }

  fun gradeBandAr(percent: Double): String = when {
    percent >= 90.0 -> "امتياز"
    percent >= 80.0 -> "جيد جداً"
    percent >= 70.0 -> "جيد"
    percent >= 60.0 -> "متوسط"
    percent >= 50.0 -> "مقبول"
    else -> "راسب"
  }

  fun computeAttendanceStats(records: List<AttendanceRecordModel>): AttendanceStats =
    AttendanceStats(
      totalRecords = records.size,
      presentCount = records.count { it.status == AttendanceStatus.PRESENT },
      absentCount = records.count { it.status == AttendanceStatus.ABSENT },
      lateCount = records.count { it.status == AttendanceStatus.LATE },
      excusedCount = records.count { it.status == AttendanceStatus.EXCUSED },
    )

  fun computeExamSummary(
    scores: List<Double>,
    maxScore: Double,
    passingScore: Double,
  ): ExamSummaryStats {
    if (scores.isEmpty() || maxScore <= 0.0) return ExamSummaryStats()
    val sum = scores.sum()
    val avg = ((sum / scores.size) * 100.0).roundToInt() / 100.0
    val passCount = scores.count { it >= passingScore }
    val failCount = scores.size - passCount
    return ExamSummaryStats(
      gradedCount = scores.size,
      totalScoreSum = (sum * 100.0).roundToInt() / 100.0,
      averageScore = avg,
      averagePercent = percentage(avg, maxScore),
      highestScore = scores.maxOrNull() ?: 0.0,
      lowestScore = scores.minOrNull() ?: 0.0,
      passCount = passCount,
      failCount = failCount,
    )
  }

  fun isStrictlyApprovedGrade(
    isExamArchived: Boolean,
    examWorkflowStatus: GradeWorkflowStatus,
    isGradeLocked: Boolean,
    maxScore: Double,
    score: Double,
  ): Boolean =
    !isExamArchived &&
      examWorkflowStatus == GradeWorkflowStatus.APPROVED_LOCKED &&
      isGradeLocked &&
      maxScore.isFinite() &&
      maxScore > 0.0 &&
      score.isFinite()

  fun computeUnweightedApprovedPercent(
    approvedScoreAndMax: List<Pair<Double, Double>>,
  ): Double? {
    if (approvedScoreAndMax.isEmpty()) return null
    val percents = approvedScoreAndMax.map { (score, maxScore) -> percentage(score, maxScore) }
    return ((percents.average() * 10.0).roundToInt()) / 10.0
  }

  fun computeStudentSummary(
    studentId: String,
    studentName: String,
    studentCode: String,
    grades: List<StudentGradeModel>,
    approvedSubjectsCount: Int = 0,
    unweightedSubjectPercents: List<Double> = emptyList(),
    draftOrReviewCount: Int = 0,
  ): StudentGradeSummary {
    val earned = (grades.sumOf { it.score } * 100.0).roundToInt() / 100.0
    val maxTotal = (grades.sumOf { it.maxScore } * 100.0).roundToInt() / 100.0
    val pct = when {
      unweightedSubjectPercents.isNotEmpty() ->
        ((unweightedSubjectPercents.average() * 10.0).roundToInt()) / 10.0
      grades.isNotEmpty() ->
        computeUnweightedApprovedPercent(grades.map { it.score to it.maxScore }) ?: 0.0
      else -> 0.0
    }
    val passedCount = grades.count { it.passed }
    val failedCount = grades.size - passedCount
    return StudentGradeSummary(
      studentId = studentId,
      studentName = studentName,
      studentCode = studentCode,
      examsCount = grades.size,
      totalEarned = earned,
      totalMax = maxTotal,
      overallPercent = pct,
      passedAll = grades.isNotEmpty() && grades.all { it.passed },
      resultBandAr = if (grades.isEmpty()) "لا توجد نتائج معتمدة" else gradeBandAr(pct),
      approvedSubjectsCount = approvedSubjectsCount,
      passedApprovedExamsCount = passedCount,
      failedApprovedExamsCount = failedCount,
      draftOrReviewCount = draftOrReviewCount,
      isWeighted = false,
      isOfficialFinalGpa = false,
    )
  }
}

object LocalDateValidator {
  private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")

  fun isValidIsoDate(raw: String): Boolean {
    val trimmed = raw.trim()
    if (!ISO_DATE_REGEX.matches(trimmed)) return false
    val parts = trimmed.split("-")
    val year = parts[0].toIntOrNull() ?: return false
    val month = parts[1].toIntOrNull() ?: return false
    val day = parts[2].toIntOrNull() ?: return false
    if (year !in 2000..2100 || month !in 1..12) return false
    val maxDay = when (month) {
      1, 3, 5, 7, 8, 10, 12 -> 31
      4, 6, 9, 11 -> 30
      2 -> if ((year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)) 29 else 28
      else -> return false
    }
    return day in 1..maxDay
  }
}
