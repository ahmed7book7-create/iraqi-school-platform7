package com.iraqischool.platform.local.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Grade levels (الصفوف الدراسية) linked to a school.
 */
@Entity(
  tableName = "local_grade_levels",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["schoolId", "nameAr"], unique = true),
  ],
)
data class LocalGradeLevelEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val nameAr: String,
  val stageType: String,
  val sortOrder: Int,
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

/**
 * Sections / Classrooms (الشعب الدراسية) tied to school, academic year, and grade level.
 */
@Entity(
  tableName = "local_sections",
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
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["academicYearId"]),
    Index(value = ["gradeLevelId"]),
    Index(value = ["academicYearId", "gradeLevelId", "nameAr"], unique = true),
  ],
)
data class LocalSectionEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val nameAr: String,
  val capacity: Int,
  val roomLabel: String = "",
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

/**
 * Academic subjects (المواد الدراسية) linked to a school.
 */
@Entity(
  tableName = "local_subjects",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["schoolId", "code"], unique = true),
  ],
)
data class LocalSubjectEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val nameAr: String,
  val code: String,
  val weeklyHours: Int,
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

/**
 * Teacher / Faculty records linked to a school.
 */
@Entity(
  tableName = "local_teachers",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["schoolId", "employeeCode"], unique = true),
  ],
)
data class LocalTeacherEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val employeeCode: String,
  val fullName: String,
  val specialization: String,
  val phone: String = "",
  val email: String = "",
  val hireDateIso: String,
  val employmentStatus: String,
  val isArchived: Boolean = false,
  val isDemoData: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

/**
 * Relational join table connecting teachers <-> sections <-> subjects per academic year.
 */
@Entity(
  tableName = "local_teacher_assignments",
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
      entity = LocalTeacherEntity::class,
      parentColumns = ["id"],
      childColumns = ["teacherId"],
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
    Index(value = ["teacherId"]),
    Index(value = ["sectionId"]),
    Index(value = ["subjectId"]),
    Index(value = ["academicYearId", "teacherId", "sectionId", "subjectId"], unique = true),
  ],
)
data class LocalTeacherAssignmentEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val teacherId: String,
  val sectionId: String,
  val subjectId: String,
  val weeklyPeriods: Int,
  val createdAtEpochMs: Long,
)

/**
 * Student records linked tightly to school, academic year, grade level, and section.
 */
@Entity(
  tableName = "local_students",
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
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["academicYearId"]),
    Index(value = ["gradeLevelId"]),
    Index(value = ["sectionId"]),
    Index(value = ["schoolId", "studentCode"], unique = true),
    Index(value = ["schoolId", "enrollmentStatus"]),
  ],
)
data class LocalStudentEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val sectionId: String,
  val studentCode: String,
  val fullName: String,
  val gender: String,
  val dateOfBirthIso: String,
  val guardianName: String,
  val guardianPhone: String,
  val address: String = "",
  val enrollmentStatus: String,
  val notes: String = "",
  val isArchived: Boolean = false,
  val isDemoData: Boolean = false,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)
