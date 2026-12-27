package com.iraqischool.platform.local.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room Schema v8 entities for PHASE C4.2:
 * 1. [LocalStudentEnrollmentEntity] — immutable placement/enrollment history across years & sections.
 * 2. [LocalAcademicChangeLogEntity] — append-only structured academic change log.
 *
 * All foreign keys enforce `ON DELETE RESTRICT` to preserve historical academic integrity.
 * NOT yet wired into existing repositories or UI (deferred to C4.3–C4.5).
 */
@Entity(
  tableName = "local_student_enrollments",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalStudentEntity::class,
      parentColumns = ["id"],
      childColumns = ["studentId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalAcademicYearEntity::class,
      parentColumns = ["id"],
      childColumns = ["academicYearId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalGradeLevelEntity::class,
      parentColumns = ["id"],
      childColumns = ["gradeLevelId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalSectionEntity::class,
      parentColumns = ["id"],
      childColumns = ["sectionId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["studentId"]),
    Index(value = ["academicYearId"]),
    Index(value = ["gradeLevelId"]),
    Index(value = ["sectionId"]),
    Index(value = ["schoolId", "studentId", "academicYearId"]),
    Index(value = ["schoolId", "sectionId", "isCurrent"]),
  ],
)
data class LocalStudentEnrollmentEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val studentId: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val sectionId: String,
  val enrollmentStatus: String,
  val startDateIso: String,
  val endDateIso: String? = null,
  val isCurrent: Boolean,
  val reasonAr: String = "",
  val recordedByProfileId: String,
  val recordedByRole: String,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

/**
 * Structured, append-only academic change log (no UPDATE/DELETE exposed via DAO or triggers).
 *
 * Exam-level events (e.g. `EXAM_APPROVED_LOCKED`, `EXAM_REOPENED`) store `studentId = null`
 * with `examId` populated to avoid duplicating rows per student while keeping exact join context
 * via `local_student_grades` when building a student's academic timeline.
 */
@Entity(
  tableName = "local_academic_change_logs",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalAcademicYearEntity::class,
      parentColumns = ["id"],
      childColumns = ["academicYearId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalStudentEntity::class,
      parentColumns = ["id"],
      childColumns = ["studentId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalSectionEntity::class,
      parentColumns = ["id"],
      childColumns = ["sectionId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalSubjectEntity::class,
      parentColumns = ["id"],
      childColumns = ["subjectId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalExamEntity::class,
      parentColumns = ["id"],
      childColumns = ["examId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["academicYearId"]),
    Index(value = ["studentId"]),
    Index(value = ["sectionId"]),
    Index(value = ["subjectId"]),
    Index(value = ["examId"]),
    Index(value = ["schoolId", "studentId", "createdAtEpochMs"]),
    Index(value = ["schoolId", "examId", "createdAtEpochMs"]),
    Index(value = ["schoolId", "subjectId", "visibilityScope"]),
  ],
)
data class LocalAcademicChangeLogEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val studentId: String? = null,
  val sectionId: String? = null,
  val subjectId: String? = null,
  val examId: String? = null,
  val eventType: String,
  val visibilityScope: String,
  val previousValue: String? = null,
  val newValue: String? = null,
  val reasonAr: String? = null,
  val actorProfileId: String,
  val actorRole: String,
  val createdAtEpochMs: Long,
)
