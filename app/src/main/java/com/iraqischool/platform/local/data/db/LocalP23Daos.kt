package com.iraqischool.platform.local.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {

  @Query(
    """
    SELECT * FROM local_attendance_records
    WHERE schoolId = :schoolId
    ORDER BY attendanceDateIso DESC, updatedAtEpochMs DESC
    """,
  )
  fun observeAttendanceRecords(schoolId: String): Flow<List<LocalAttendanceRecordEntity>>

  @Query(
    """
    SELECT * FROM local_attendance_records
    WHERE schoolId = :schoolId AND id = :id
    LIMIT 1
    """,
  )
  suspend fun getRecordById(schoolId: String, id: String): LocalAttendanceRecordEntity?

  @Query(
    """
    SELECT * FROM local_attendance_records
    WHERE schoolId = :schoolId AND studentId = :studentId AND attendanceDateIso = :dateIso
    LIMIT 1
    """,
  )
  suspend fun findByStudentAndDate(
    schoolId: String,
    studentId: String,
    dateIso: String,
  ): LocalAttendanceRecordEntity?

  @Query("SELECT COUNT(*) FROM local_attendance_records WHERE schoolId = :schoolId")
  suspend fun countAttendanceRecords(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertRecord(entity: LocalAttendanceRecordEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertRecords(items: List<LocalAttendanceRecordEntity>)

  @Update
  suspend fun updateRecord(entity: LocalAttendanceRecordEntity): Int

  @Query("DELETE FROM local_attendance_records WHERE schoolId = :schoolId AND id = :id")
  suspend fun deleteRecord(schoolId: String, id: String): Int
}

@Dao
interface GradesExamsDao {

  @Query(
    """
    SELECT * FROM local_exams
    WHERE schoolId = :schoolId
    ORDER BY isArchived ASC, examDateIso DESC, updatedAtEpochMs DESC
    """,
  )
  fun observeExams(schoolId: String): Flow<List<LocalExamEntity>>

  @Query("SELECT * FROM local_exams WHERE schoolId = :schoolId AND id = :examId LIMIT 1")
  suspend fun getExamById(schoolId: String, examId: String): LocalExamEntity?

  @Query("SELECT COUNT(*) FROM local_exams WHERE schoolId = :schoolId")
  suspend fun countExams(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertExam(entity: LocalExamEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertExams(items: List<LocalExamEntity>)

  @Update
  suspend fun updateExam(entity: LocalExamEntity): Int

  @Query("DELETE FROM local_exams WHERE schoolId = :schoolId AND id = :examId")
  suspend fun deleteExam(schoolId: String, examId: String): Int

  // Student grades
  @Query("SELECT * FROM local_student_grades WHERE schoolId = :schoolId ORDER BY updatedAtEpochMs DESC")
  fun observeAllGrades(schoolId: String): Flow<List<LocalStudentGradeEntity>>

  @Query("SELECT * FROM local_student_grades WHERE schoolId = :schoolId AND examId = :examId ORDER BY updatedAtEpochMs DESC")
  fun observeGradesForExam(schoolId: String, examId: String): Flow<List<LocalStudentGradeEntity>>

  @Query("SELECT * FROM local_student_grades WHERE schoolId = :schoolId AND examId = :examId AND studentId = :studentId LIMIT 1")
  suspend fun getGradeByExamAndStudent(schoolId: String, examId: String, studentId: String): LocalStudentGradeEntity?

  @Query("SELECT * FROM local_student_grades WHERE schoolId = :schoolId AND id = :gradeId LIMIT 1")
  suspend fun getGradeById(schoolId: String, gradeId: String): LocalStudentGradeEntity?

  @Query("SELECT COUNT(*) FROM local_student_grades WHERE schoolId = :schoolId AND examId = :examId")
  suspend fun countGradesForExam(schoolId: String, examId: String): Int

  @Query("SELECT COUNT(*) FROM local_student_grades WHERE schoolId = :schoolId")
  suspend fun countAllGrades(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertGrade(entity: LocalStudentGradeEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertGrades(items: List<LocalStudentGradeEntity>)

  @Update
  suspend fun updateGrade(entity: LocalStudentGradeEntity): Int

  @Query(
    """
    UPDATE local_student_grades
    SET isLocked = :locked, updatedAtEpochMs = :updatedAt
    WHERE schoolId = :schoolId AND examId = :examId
    """,
  )
  suspend fun setGradesLockedForExam(schoolId: String, examId: String, locked: Boolean, updatedAt: Long): Int

  @Query(
    """
    UPDATE local_exams
    SET workflowStatus = :status,
        approvedByProfileId = :approvedByProfileId,
        approvedByRole = :approvedByRole,
        approvedAtEpochMs = :approvedAtEpochMs,
        updatedAtEpochMs = :updatedAt
    WHERE schoolId = :schoolId AND id = :examId
    """,
  )
  suspend fun updateExamApprovalState(
    schoolId: String,
    examId: String,
    status: String,
    approvedByProfileId: String?,
    approvedByRole: String?,
    approvedAtEpochMs: Long?,
    updatedAt: Long,
  ): Int

  @Transaction
  suspend fun approveAndLockExamAtomically(
    schoolId: String,
    examId: String,
    approvedStatus: String,
    approvedByProfileId: String,
    approvedByRole: String,
    nowEpochMs: Long,
  ) {
    updateExamApprovalState(
      schoolId = schoolId,
      examId = examId,
      status = approvedStatus,
      approvedByProfileId = approvedByProfileId,
      approvedByRole = approvedByRole,
      approvedAtEpochMs = nowEpochMs,
      updatedAt = nowEpochMs,
    )
    setGradesLockedForExam(
      schoolId = schoolId,
      examId = examId,
      locked = true,
      updatedAt = nowEpochMs,
    )
  }

  @Transaction
  suspend fun reopenLockedExamAtomically(
    schoolId: String,
    examId: String,
    targetStatus: String,
    nowEpochMs: Long,
  ) {
    updateExamApprovalState(
      schoolId = schoolId,
      examId = examId,
      status = targetStatus,
      approvedByProfileId = null,
      approvedByRole = null,
      approvedAtEpochMs = null,
      updatedAt = nowEpochMs,
    )
    setGradesLockedForExam(
      schoolId = schoolId,
      examId = examId,
      locked = false,
      updatedAt = nowEpochMs,
    )
  }
}

@Dao
interface P23SeedDao {
  @Query("SELECT * FROM local_seed_metadata WHERE seedKey = :seedKey LIMIT 1")
  suspend fun getSeedMetadata(seedKey: String): LocalSeedMetadataEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSeedMetadata(meta: LocalSeedMetadataEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAuditLog(entry: LocalAuditLogEntity)

  @Query("SELECT COUNT(*) FROM local_attendance_records WHERE schoolId = :schoolId")
  suspend fun countAttendance(schoolId: String): Int

  @Query("SELECT COUNT(*) FROM local_exams WHERE schoolId = :schoolId")
  suspend fun countExams(schoolId: String): Int

  @Query("SELECT id FROM local_academic_years WHERE schoolId = :schoolId ORDER BY isCurrent DESC LIMIT 1")
  suspend fun findCurrentAcademicYearId(schoolId: String): String?

  @Query("SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId")
  suspend fun countStudents(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAttendanceRecords(items: List<LocalAttendanceRecordEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertExams(items: List<LocalExamEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertGrades(items: List<LocalStudentGradeEntity>)

  @Transaction
  suspend fun seedP23RecordsIfAbsent(
    seedMeta: LocalSeedMetadataEntity,
    attendanceRecords: List<LocalAttendanceRecordEntity>,
    exams: List<LocalExamEntity>,
    grades: List<LocalStudentGradeEntity>,
    auditLog: LocalAuditLogEntity,
  ): Boolean {
    if (getSeedMetadata(seedMeta.seedKey) != null) return false
    if (countAttendance(seedMeta.schoolId) > 0 || countExams(seedMeta.schoolId) > 0) return false
    if (countStudents(seedMeta.schoolId) == 0) return false
    insertAttendanceRecords(attendanceRecords)
    insertExams(exams)
    insertGrades(grades)
    insertSeedMetadata(seedMeta)
    insertAuditLog(auditLog)
    return true
  }
}
