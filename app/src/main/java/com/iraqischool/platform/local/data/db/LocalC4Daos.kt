package com.iraqischool.platform.local.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Room Schema v8 DAOs for PHASE C4.2.
 *
 * Notice:
 * - [AcademicChangeLogDao] is strictly APPEND-ONLY (insert + read queries only; zero update/delete).
 * - [StudentEnrollmentDao] preserves placement history (no delete; closing records updates status/endDate/isCurrent).
 * - NOT yet wired into existing repositories or UI (deferred to C4.3–C4.5).
 */
@Dao
interface StudentEnrollmentDao {

  @Query(
    """
    SELECT * FROM local_student_enrollments
    WHERE schoolId = :schoolId AND studentId = :studentId
    ORDER BY isCurrent DESC, startDateIso DESC, createdAtEpochMs DESC
    """,
  )
  fun observeEnrollmentsForStudent(
    schoolId: String,
    studentId: String,
  ): Flow<List<LocalStudentEnrollmentEntity>>

  @Query(
    """
    SELECT * FROM local_student_enrollments
    WHERE schoolId = :schoolId AND studentId = :studentId AND academicYearId = :academicYearId
    ORDER BY isCurrent DESC, startDateIso DESC, createdAtEpochMs DESC
    """,
  )
  fun observeEnrollmentsForStudentInYear(
    schoolId: String,
    studentId: String,
    academicYearId: String,
  ): Flow<List<LocalStudentEnrollmentEntity>>

  @Query(
    """
    SELECT * FROM local_student_enrollments
    WHERE schoolId = :schoolId AND studentId = :studentId AND isCurrent = 1
    LIMIT 1
    """,
  )
  suspend fun getCurrentEnrollmentForStudent(
    schoolId: String,
    studentId: String,
  ): LocalStudentEnrollmentEntity?

  @Query(
    """
    SELECT COUNT(*) FROM local_student_enrollments
    WHERE schoolId = :schoolId
      AND studentId = :studentId
      AND academicYearId = :academicYearId
      AND sectionId = :sectionId
    """,
  )
  suspend fun countEnrollmentsInSectionForYear(
    schoolId: String,
    studentId: String,
    academicYearId: String,
    sectionId: String,
  ): Int

  @Query("SELECT COUNT(*) FROM local_student_enrollments WHERE schoolId = :schoolId")
  suspend fun countEnrollments(schoolId: String): Int

  @Query(
    """
    SELECT COUNT(*) FROM local_student_enrollments
    WHERE schoolId = :schoolId AND studentId = :studentId AND isCurrent = 1
    """,
  )
  suspend fun countCurrentEnrollmentsForStudent(schoolId: String, studentId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertEnrollment(entity: LocalStudentEnrollmentEntity)

  @Query(
    """
    SELECT * FROM local_student_enrollments
    WHERE schoolId = :schoolId
      AND studentId = :studentId
      AND academicYearId = :academicYearId
      AND sectionId = :sectionId
    ORDER BY startDateIso DESC, createdAtEpochMs DESC
    """,
  )
  suspend fun getEnrollmentsForStudentInYearAndSection(
    schoolId: String,
    studentId: String,
    academicYearId: String,
    sectionId: String,
  ): List<LocalStudentEnrollmentEntity>

  @Query(
    """
    SELECT * FROM local_student_enrollments
    WHERE schoolId = :schoolId AND studentId = :studentId
    ORDER BY isCurrent DESC, startDateIso DESC, createdAtEpochMs DESC
    """,
  )
  suspend fun getEnrollmentsForStudent(
    schoolId: String,
    studentId: String,
  ): List<LocalStudentEnrollmentEntity>

  @Query(
    """
    UPDATE local_student_enrollments
    SET isCurrent = 1,
        updatedAtEpochMs = :updatedAtEpochMs
    WHERE schoolId = :schoolId
      AND id = :enrollmentId
      AND enrollmentStatus = 'ACTIVE'
      AND endDateIso IS NULL
      AND isCurrent = 0
    """,
  )
  suspend fun reactivateEnrollmentIfEligible(
    schoolId: String,
    enrollmentId: String,
    updatedAtEpochMs: Long,
  ): Int

  @Query(
    """
    UPDATE local_student_enrollments
    SET enrollmentStatus = :closingStatus,
        endDateIso = :endDateIso,
        isCurrent = 0,
        reasonAr = :reasonAr,
        updatedAtEpochMs = :updatedAtEpochMs
    WHERE schoolId = :schoolId AND id = :enrollmentId AND isCurrent = 1
    """,
  )
  suspend fun closeCurrentEnrollment(
    schoolId: String,
    enrollmentId: String,
    closingStatus: String,
    endDateIso: String,
    reasonAr: String,
    updatedAtEpochMs: Long,
  ): Int
}

/**
 * Append-only DAO for structured academic change logs.
 * Intentionally exposes NO `@Update` and NO `@Delete` operations.
 */
@Dao
interface AcademicChangeLogDao {

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertLog(entity: LocalAcademicChangeLogEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertLogs(entities: List<LocalAcademicChangeLogEntity>)

  @Query(
    """
    SELECT * FROM local_academic_change_logs
    WHERE schoolId = :schoolId AND studentId = :studentId
    ORDER BY createdAtEpochMs DESC
    """,
  )
  fun observeDirectLogsForStudent(
    schoolId: String,
    studentId: String,
  ): Flow<List<LocalAcademicChangeLogEntity>>

  /**
   * Returns both direct student-scoped events AND exam-level events (studentId IS NULL)
   * for exams in which the student has a recorded grade row — avoiding duplicate storage
   * of exam-wide approval/reopen events while preserving complete student context.
   */
  @Query(
    """
    SELECT DISTINCT l.* FROM local_academic_change_logs l
    LEFT JOIN local_student_grades g
      ON g.schoolId = l.schoolId AND g.examId = l.examId AND g.studentId = :studentId
    WHERE l.schoolId = :schoolId
      AND l.academicYearId = :academicYearId
      AND (l.studentId = :studentId OR (l.studentId IS NULL AND l.examId IS NOT NULL AND g.id IS NOT NULL))
    ORDER BY l.createdAtEpochMs DESC
    """,
  )
  fun observeTimelineForStudentInYear(
    schoolId: String,
    studentId: String,
    academicYearId: String,
  ): Flow<List<LocalAcademicChangeLogEntity>>

  @Query(
    """
    SELECT * FROM local_academic_change_logs
    WHERE schoolId = :schoolId AND examId = :examId
    ORDER BY createdAtEpochMs DESC
    """,
  )
  fun observeLogsForExam(
    schoolId: String,
    examId: String,
  ): Flow<List<LocalAcademicChangeLogEntity>>

  @Query("SELECT COUNT(*) FROM local_academic_change_logs WHERE schoolId = :schoolId")
  suspend fun countLogs(schoolId: String): Int
}
