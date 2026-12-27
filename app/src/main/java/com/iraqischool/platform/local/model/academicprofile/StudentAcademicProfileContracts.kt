package com.iraqischool.platform.local.model.academicprofile

import com.iraqischool.platform.core.model.SchoolRole
import kotlinx.coroutines.flow.Flow

/**
 * Pure Kotlin logical contracts for the Unified Student Academic Profile (PHASE C4.1).
 *
 * NOT implemented or wired to Room DB, DAOs, Repositories, or UI in C4.1.
 * Defines fail-closed signatures and invariants that C4.2–C4.4 implementations MUST satisfy.
 */
sealed interface AcademicProfileAccessResult<out T> {
  data class Success<T>(val data: T) : AcademicProfileAccessResult<T>
  data class Denied(val reasonAr: String) : AcademicProfileAccessResult<Nothing>
  data class NotFound(val reasonAr: String) : AcademicProfileAccessResult<Nothing>
  data class Conflict(
    val reasonAr: String,
    val conflicts: List<AssignmentOwnershipConflict> = emptyList(),
  ) : AcademicProfileAccessResult<Nothing>
}

/**
 * Request envelope for observing a student's academic profile.
 *
 * Enforcement invariants (implemented in Repository layer in C4.4):
 * - Decision E: If `actorRole == TEACHER` and `academicYearId != currentActiveYearId`,
 *   return [AcademicProfileAccessResult.Denied] immediately.
 * - Decision B: For `actorRole == TEACHER`, `sensitiveContact` MUST be `null` and
 *   `classroomNotes` from other subjects MUST NOT be loaded.
 * - Decision A: For `actorRole == TEACHER`, other subjects MUST use
 *   [AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry] strictly from
 *   `APPROVED_LOCKED` & `isLocked == true` & `!isArchived` records.
 */
data class StudentAcademicProfileQuery(
  val schoolId: String,
  val studentId: String,
  val academicYearId: String,
  val actorRole: SchoolRole,
  val actorProfileId: String?,
)

interface StudentAcademicProfileContract {
  /**
   * Reactive stream ensuring immediate updates — in particular, reopening an exam
   * out of APPROVED_LOCKED MUST immediately remove its summary from other teachers' views.
   */
  fun observeStudentProfile(
    query: StudentAcademicProfileQuery,
  ): Flow<AcademicProfileAccessResult<StudentAcademicProfileSnapshot>>
}

/**
 * Pure calculation contract separating OfficialApprovedMetrics from DerivedAnalyticalIndicators
 * (Decision D). Unweighted indicators MUST always carry explicit non-official labeling.
 */
interface AcademicCalculationPolicyContract {
  /**
   * Thresholds for analytical indicators (non-official, unweighted).
   */
  val strengthThresholdPercent: Double get() = 80.0
  val improvementThresholdPercent: Double get() = 60.0
  val progressionDeltaThresholdPercent: Double get() = 5.0

  fun computeTrend(points: List<TermAnalyticalPoint>): AcademicProgressionTrend {
    val ordered = points
      .filter { it.term.chronologicalOrder != null }
      .sortedBy { it.term.chronologicalOrder }
    if (ordered.size < 2) return AcademicProgressionTrend.INSUFFICIENT_DATA
    val delta = ordered.last().unweightedPercent - ordered.first().unweightedPercent
    return when {
      delta >= progressionDeltaThresholdPercent -> AcademicProgressionTrend.IMPROVING
      delta <= -progressionDeltaThresholdPercent -> AcademicProgressionTrend.DECLINING
      else -> AcademicProgressionTrend.STABLE
    }
  }
}

/**
 * Decision C pre-flight contract guaranteeing single responsible teacher per
 * `(schoolId, academicYearId, sectionId, subjectId)` without auto-deleting conflicts.
 */
interface SubjectOwnershipValidationContract {
  suspend fun findOwnershipConflicts(
    schoolId: String,
    academicYearId: String? = null,
  ): List<AssignmentOwnershipConflict>

  suspend fun canAssignSingleOwner(
    schoolId: String,
    academicYearId: String,
    sectionId: String,
    subjectId: String,
    candidateTeacherId: String,
  ): AcademicProfileAccessResult<Unit>
}
