package com.iraqischool.platform.local.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm

/**
 * Daily attendance records (سجل الحضور والغياب اليومي).
 * Unique index on (schoolId, studentId, attendanceDateIso) enforces one record per student per day.
 */
@Entity(
  tableName = "local_attendance_records",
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
    ForeignKey(
      entity = LocalStudentEntity::class,
      parentColumns = ["id"],
      childColumns = ["studentId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["academicYearId"]),
    Index(value = ["gradeLevelId"]),
    Index(value = ["sectionId"]),
    Index(value = ["studentId"]),
    Index(value = ["schoolId", "studentId", "attendanceDateIso"], unique = true),
    Index(value = ["schoolId", "sectionId", "attendanceDateIso"]),
    Index(value = ["schoolId", "attendanceDateIso"]),
  ],
)
data class LocalAttendanceRecordEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val sectionId: String,
  val studentId: String,
  val attendanceDateIso: String,
  val status: String,
  val note: String = "",
  val recordedByProfileId: String,
  val recordedByRole: String,
  val isDemoData: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

/**
 * Examinations / Assessments (الامتحانات والتقييمات) tied tightly to year, grade, section, and subject.
 */
@Entity(
  tableName = "local_exams",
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
    ForeignKey(
      entity = LocalSubjectEntity::class,
      parentColumns = ["id"],
      childColumns = ["subjectId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["academicYearId"]),
    Index(value = ["gradeLevelId"]),
    Index(value = ["sectionId"]),
    Index(value = ["subjectId"]),
    Index(value = ["schoolId", "sectionId", "subjectId", "title", "examDateIso"], unique = true),
    Index(value = ["schoolId", "workflowStatus"]),
  ],
)
data class LocalExamEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val sectionId: String,
  val subjectId: String,
  val title: String,
  val examType: String,
  val examDateIso: String,
  val maxScore: Double,
  val passingScore: Double,
  val workflowStatus: String,
  val isArchived: Boolean = false,
  val approvedByProfileId: String? = null,
  val approvedByRole: String? = null,
  val approvedAtEpochMs: Long? = null,
  val isDemoData: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
  @ColumnInfo(defaultValue = "'UNSPECIFIED'")
  val academicTerm: String = AcademicTerm.UNSPECIFIED.name,
)

/**
 * Individual student scores (درجات الطلاب) for a specific exam.
 * Unique index on (examId, studentId) prevents duplicate grade entries for the same exam.
 */
@Entity(
  tableName = "local_student_grades",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalExamEntity::class,
      parentColumns = ["id"],
      childColumns = ["examId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalStudentEntity::class,
      parentColumns = ["id"],
      childColumns = ["studentId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["examId"]),
    Index(value = ["studentId"]),
    Index(value = ["examId", "studentId"], unique = true),
  ],
)
data class LocalStudentGradeEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val examId: String,
  val studentId: String,
  val score: Double,
  val note: String = "",
  val isLocked: Boolean = false,
  val recordedByProfileId: String,
  val recordedByRole: String,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)
