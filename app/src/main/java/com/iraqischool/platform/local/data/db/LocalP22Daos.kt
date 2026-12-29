package com.iraqischool.platform.local.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Read-only dependency breakdown for `local_academic_years` across all 13 Room Schema v6 RESTRICT FKs.
 */
data class AcademicYearDependencyCounts(
  val sectionsCount: Int,
  val assignmentsCount: Int,
  val studentsCount: Int,
  val attendanceCount: Int,
  val examsCount: Int,
  val calendarEventsCount: Int,
  val tasksCount: Int,
  val invoicesCount: Int,
  val vouchersCount: Int,
  val lessonPlansCount: Int,
  val questionsCount: Int,
  val classroomNotesCount: Int,
  val officeDocumentsCount: Int,
) {
  val total: Int
    get() = sectionsCount + assignmentsCount + studentsCount + attendanceCount + examsCount +
      calendarEventsCount + tasksCount + invoicesCount + vouchersCount +
      lessonPlansCount + questionsCount + classroomNotesCount + officeDocumentsCount

  fun describeNonZeroAr(): String = buildList {
    if (sectionsCount > 0) add("$sectionsCount شعبة")
    if (assignmentsCount > 0) add("$assignmentsCount إسناد")
    if (studentsCount > 0) add("$studentsCount طالب")
    if (attendanceCount > 0) add("$attendanceCount سجل حضور")
    if (examsCount > 0) add("$examsCount امتحان")
    if (calendarEventsCount > 0) add("$calendarEventsCount حدث تقويم")
    if (tasksCount > 0) add("$tasksCount مهمة")
    if (invoicesCount > 0) add("$invoicesCount فاتورة")
    if (vouchersCount > 0) add("$vouchersCount سند مالي")
    if (lessonPlansCount > 0) add("$lessonPlansCount خطة درس")
    if (questionsCount > 0) add("$questionsCount سؤال")
    if (classroomNotesCount > 0) add("$classroomNotesCount ملاحظة صفية")
    if (officeDocumentsCount > 0) add("$officeDocumentsCount معاملة إدارية")
  }.joinToString("، ")
}

/**
 * Read-only dependency breakdown for `local_grade_levels` across all 8 Room Schema v6 RESTRICT FKs.
 */
data class GradeLevelDependencyCounts(
  val sectionsCount: Int,
  val studentsCount: Int,
  val attendanceCount: Int,
  val examsCount: Int,
  val calendarEventsCount: Int,
  val lessonPlansCount: Int,
  val questionsCount: Int,
  val classroomNotesCount: Int,
) {
  val total: Int
    get() = sectionsCount + studentsCount + attendanceCount + examsCount +
      calendarEventsCount + lessonPlansCount + questionsCount + classroomNotesCount

  fun describeNonZeroAr(): String = buildList {
    if (sectionsCount > 0) add("$sectionsCount شعبة")
    if (studentsCount > 0) add("$studentsCount طالب")
    if (attendanceCount > 0) add("$attendanceCount سجل حضور")
    if (examsCount > 0) add("$examsCount امتحان")
    if (calendarEventsCount > 0) add("$calendarEventsCount حدث تقويم")
    if (lessonPlansCount > 0) add("$lessonPlansCount خطة درس")
    if (questionsCount > 0) add("$questionsCount سؤال")
    if (classroomNotesCount > 0) add("$classroomNotesCount ملاحظة صفية")
  }.joinToString("، ")
}

/**
 * Read-only dependency breakdown for `local_sections` across all 7 Room Schema v6 RESTRICT FKs.
 */
data class SectionDependencyCounts(
  val assignmentsCount: Int,
  val studentsCount: Int,
  val attendanceCount: Int,
  val examsCount: Int,
  val calendarEventsCount: Int,
  val lessonPlansCount: Int,
  val classroomNotesCount: Int,
) {
  val total: Int
    get() = assignmentsCount + studentsCount + attendanceCount + examsCount +
      calendarEventsCount + lessonPlansCount + classroomNotesCount

  fun describeNonZeroAr(): String = buildList {
    if (assignmentsCount > 0) add("$assignmentsCount إسناد تدريس")
    if (studentsCount > 0) add("$studentsCount طالب")
    if (attendanceCount > 0) add("$attendanceCount سجل حضور")
    if (examsCount > 0) add("$examsCount امتحان")
    if (calendarEventsCount > 0) add("$calendarEventsCount حدث تقويم")
    if (lessonPlansCount > 0) add("$lessonPlansCount خطة درس")
    if (classroomNotesCount > 0) add("$classroomNotesCount ملاحظة صفية")
  }.joinToString("، ")
}

/**
 * Read-only dependency breakdown for `local_subjects` across all 5 Room Schema v6 RESTRICT FKs.
 */
data class SubjectDependencyCounts(
  val assignmentsCount: Int,
  val examsCount: Int,
  val lessonPlansCount: Int,
  val questionsCount: Int,
  val classroomNotesCount: Int,
) {
  val total: Int
    get() = assignmentsCount + examsCount + lessonPlansCount + questionsCount + classroomNotesCount

  fun describeNonZeroAr(): String = buildList {
    if (assignmentsCount > 0) add("$assignmentsCount إسناد تدريس")
    if (examsCount > 0) add("$examsCount امتحان")
    if (lessonPlansCount > 0) add("$lessonPlansCount خطة درس")
    if (questionsCount > 0) add("$questionsCount سؤال")
    if (classroomNotesCount > 0) add("$classroomNotesCount ملاحظة صفية")
  }.joinToString("، ")
}

/**
 * Read-only dependency breakdown for `local_students` across all 5 Room Schema v6 RESTRICT FKs.
 */
data class StudentDependencyCounts(
  val attendanceCount: Int,
  val gradesCount: Int,
  val invoicesCount: Int,
  val vouchersCount: Int,
  val classroomNotesCount: Int,
) {
  val total: Int
    get() = attendanceCount + gradesCount + invoicesCount + vouchersCount + classroomNotesCount

  fun describeNonZeroAr(): String = buildList {
    if (attendanceCount > 0) add("$attendanceCount سجل حضور")
    if (gradesCount > 0) add("$gradesCount درجة")
    if (invoicesCount > 0) add("$invoicesCount فاتورة")
    if (vouchersCount > 0) add("$vouchersCount سند مالي")
    if (classroomNotesCount > 0) add("$classroomNotesCount ملاحظة صفية")
  }.joinToString("، ")
}

@Dao
interface SchoolStructureDao {

  // Grade Levels
  @Query("SELECT * FROM local_grade_levels WHERE schoolId = :schoolId ORDER BY sortOrder ASC, nameAr ASC")
  fun observeGradeLevels(schoolId: String): Flow<List<LocalGradeLevelEntity>>

  @Query("SELECT * FROM local_grade_levels WHERE id = :id AND schoolId = :schoolId LIMIT 1")
  suspend fun getGradeLevelById(schoolId: String, id: String): LocalGradeLevelEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertGradeLevel(entity: LocalGradeLevelEntity)

  @Update
  suspend fun updateGradeLevel(entity: LocalGradeLevelEntity): Int

  @Query("UPDATE local_grade_levels SET isArchived = :archived, updatedAtEpochMs = :updatedAt WHERE id = :id AND schoolId = :schoolId")
  suspend fun setGradeLevelArchived(schoolId: String, id: String, archived: Boolean, updatedAt: Long): Int

  @Query("DELETE FROM local_grade_levels WHERE id = :id AND schoolId = :schoolId")
  suspend fun deleteGradeLevel(schoolId: String, id: String): Int

  @Query("SELECT COUNT(*) FROM local_sections WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId")
  suspend fun countSectionsForGradeLevel(schoolId: String, gradeLevelId: String): Int

  @Query("SELECT COUNT(*) FROM local_sections WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId AND isArchived = 0")
  suspend fun countActiveSectionsForGradeLevel(schoolId: String, gradeLevelId: String): Int

  @Query("SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId")
  suspend fun countAllStudentsForGradeLevel(schoolId: String, gradeLevelId: String): Int

  @Query("SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId AND isArchived = 0")
  suspend fun countActiveStudentsForGradeLevel(schoolId: String, gradeLevelId: String): Int

  // Sections
  @Query("SELECT * FROM local_sections WHERE schoolId = :schoolId ORDER BY isArchived ASC, nameAr ASC")
  fun observeSections(schoolId: String): Flow<List<LocalSectionEntity>>

  @Query("SELECT * FROM local_sections WHERE id = :id AND schoolId = :schoolId LIMIT 1")
  suspend fun getSectionById(schoolId: String, id: String): LocalSectionEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSection(entity: LocalSectionEntity)

  @Update
  suspend fun updateSection(entity: LocalSectionEntity): Int

  @Query("UPDATE local_sections SET isArchived = :archived, updatedAtEpochMs = :updatedAt WHERE id = :id AND schoolId = :schoolId")
  suspend fun setSectionArchived(schoolId: String, id: String, archived: Boolean, updatedAt: Long): Int

  @Query("DELETE FROM local_sections WHERE id = :id AND schoolId = :schoolId")
  suspend fun deleteSection(schoolId: String, id: String): Int

  @Query("SELECT COUNT(*) FROM local_sections WHERE schoolId = :schoolId AND academicYearId = :yearId")
  suspend fun countSectionsForAcademicYear(schoolId: String, yearId: String): Int

  @Query("SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId AND academicYearId = :yearId")
  suspend fun countStudentsForAcademicYear(schoolId: String, yearId: String): Int

  @Query("SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId AND sectionId = :sectionId")
  suspend fun countAllStudentsInSection(schoolId: String, sectionId: String): Int

  @Query("SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId AND sectionId = :sectionId AND isArchived = 0")
  suspend fun countActiveStudentsInSection(schoolId: String, sectionId: String): Int

  @Query("SELECT COUNT(*) FROM local_teacher_assignments WHERE schoolId = :schoolId AND sectionId = :sectionId")
  suspend fun countAssignmentsForSection(schoolId: String, sectionId: String): Int

  @Query("SELECT COUNT(*) FROM local_teacher_assignments WHERE schoolId = :schoolId AND academicYearId = :yearId")
  suspend fun countAssignmentsForAcademicYear(schoolId: String, yearId: String): Int

  // Academic Year updates
  @Query("UPDATE local_academic_years SET isCurrent = CASE WHEN id = :yearId THEN 1 ELSE 0 END WHERE schoolId = :schoolId")
  suspend fun setCurrentAcademicYear(schoolId: String, yearId: String)

  @Query("DELETE FROM local_academic_years WHERE id = :yearId AND schoolId = :schoolId")
  suspend fun deleteAcademicYear(schoolId: String, yearId: String): Int

  // Subjects
  @Query("SELECT * FROM local_subjects WHERE schoolId = :schoolId ORDER BY isArchived ASC, nameAr ASC")
  fun observeSubjects(schoolId: String): Flow<List<LocalSubjectEntity>>

  @Query("SELECT * FROM local_subjects WHERE id = :id AND schoolId = :schoolId LIMIT 1")
  suspend fun getSubjectById(schoolId: String, id: String): LocalSubjectEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSubject(entity: LocalSubjectEntity)

  @Update
  suspend fun updateSubject(entity: LocalSubjectEntity): Int

  @Query("UPDATE local_subjects SET isArchived = :archived, updatedAtEpochMs = :updatedAt WHERE id = :id AND schoolId = :schoolId")
  suspend fun setSubjectArchived(schoolId: String, id: String, archived: Boolean, updatedAt: Long): Int

  @Query("DELETE FROM local_subjects WHERE id = :id AND schoolId = :schoolId")
  suspend fun deleteSubject(schoolId: String, id: String): Int

  @Query("SELECT COUNT(*) FROM local_teacher_assignments WHERE schoolId = :schoolId AND subjectId = :subjectId")
  suspend fun countAssignmentsForSubject(schoolId: String, subjectId: String): Int

  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM local_sections WHERE schoolId = :schoolId AND academicYearId = :yearId) AS sectionsCount,
      (SELECT COUNT(*) FROM local_teacher_assignments WHERE schoolId = :schoolId AND academicYearId = :yearId) AS assignmentsCount,
      (SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId AND academicYearId = :yearId) AS studentsCount,
      (SELECT COUNT(*) FROM local_attendance_records WHERE schoolId = :schoolId AND academicYearId = :yearId) AS attendanceCount,
      (SELECT COUNT(*) FROM local_exams WHERE schoolId = :schoolId AND academicYearId = :yearId) AS examsCount,
      (SELECT COUNT(*) FROM local_calendar_events WHERE schoolId = :schoolId AND academicYearId = :yearId) AS calendarEventsCount,
      (SELECT COUNT(*) FROM local_school_tasks WHERE schoolId = :schoolId AND academicYearId = :yearId) AS tasksCount,
      (SELECT COUNT(*) FROM local_student_invoices WHERE schoolId = :schoolId AND academicYearId = :yearId) AS invoicesCount,
      (SELECT COUNT(*) FROM local_financial_vouchers WHERE schoolId = :schoolId AND academicYearId = :yearId) AS vouchersCount,
      (SELECT COUNT(*) FROM local_lesson_plans WHERE schoolId = :schoolId AND academicYearId = :yearId) AS lessonPlansCount,
      (SELECT COUNT(*) FROM local_question_bank WHERE schoolId = :schoolId AND academicYearId = :yearId) AS questionsCount,
      (SELECT COUNT(*) FROM local_classroom_notes WHERE schoolId = :schoolId AND academicYearId = :yearId) AS classroomNotesCount,
      (SELECT COUNT(*) FROM local_office_documents WHERE schoolId = :schoolId AND academicYearId = :yearId) AS officeDocumentsCount
    """,
  )
  suspend fun countDependenciesForAcademicYear(schoolId: String, yearId: String): AcademicYearDependencyCounts

  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM local_sections WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId) AS sectionsCount,
      (SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId) AS studentsCount,
      (SELECT COUNT(*) FROM local_attendance_records WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId) AS attendanceCount,
      (SELECT COUNT(*) FROM local_exams WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId) AS examsCount,
      (SELECT COUNT(*) FROM local_calendar_events WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId) AS calendarEventsCount,
      (SELECT COUNT(*) FROM local_lesson_plans WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId) AS lessonPlansCount,
      (SELECT COUNT(*) FROM local_question_bank WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId) AS questionsCount,
      (SELECT COUNT(*) FROM local_classroom_notes WHERE schoolId = :schoolId AND gradeLevelId = :gradeLevelId) AS classroomNotesCount
    """,
  )
  suspend fun countDependenciesForGradeLevel(schoolId: String, gradeLevelId: String): GradeLevelDependencyCounts

  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM local_teacher_assignments WHERE schoolId = :schoolId AND sectionId = :sectionId) AS assignmentsCount,
      (SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId AND sectionId = :sectionId) AS studentsCount,
      (SELECT COUNT(*) FROM local_attendance_records WHERE schoolId = :schoolId AND sectionId = :sectionId) AS attendanceCount,
      (SELECT COUNT(*) FROM local_exams WHERE schoolId = :schoolId AND sectionId = :sectionId) AS examsCount,
      (SELECT COUNT(*) FROM local_calendar_events WHERE schoolId = :schoolId AND sectionId = :sectionId) AS calendarEventsCount,
      (SELECT COUNT(*) FROM local_lesson_plans WHERE schoolId = :schoolId AND sectionId = :sectionId) AS lessonPlansCount,
      (SELECT COUNT(*) FROM local_classroom_notes WHERE schoolId = :schoolId AND sectionId = :sectionId) AS classroomNotesCount
    """,
  )
  suspend fun countDependenciesForSection(schoolId: String, sectionId: String): SectionDependencyCounts

  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM local_teacher_assignments WHERE schoolId = :schoolId AND subjectId = :subjectId) AS assignmentsCount,
      (SELECT COUNT(*) FROM local_exams WHERE schoolId = :schoolId AND subjectId = :subjectId) AS examsCount,
      (SELECT COUNT(*) FROM local_lesson_plans WHERE schoolId = :schoolId AND subjectId = :subjectId) AS lessonPlansCount,
      (SELECT COUNT(*) FROM local_question_bank WHERE schoolId = :schoolId AND subjectId = :subjectId) AS questionsCount,
      (SELECT COUNT(*) FROM local_classroom_notes WHERE schoolId = :schoolId AND subjectId = :subjectId) AS classroomNotesCount
    """,
  )
  suspend fun countDependenciesForSubject(schoolId: String, subjectId: String): SubjectDependencyCounts

  @Query("SELECT COUNT(*) FROM local_grade_levels WHERE schoolId = :schoolId")
  suspend fun countGradeLevels(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertGradeLevels(items: List<LocalGradeLevelEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSections(items: List<LocalSectionEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSubjects(items: List<LocalSubjectEntity>)
}

@Dao
interface TeacherDao {

  @Query("SELECT * FROM local_teachers WHERE schoolId = :schoolId ORDER BY isArchived ASC, fullName ASC")
  fun observeTeachers(schoolId: String): Flow<List<LocalTeacherEntity>>

  @Query("SELECT * FROM local_teachers WHERE id = :id AND schoolId = :schoolId LIMIT 1")
  suspend fun getTeacherById(schoolId: String, id: String): LocalTeacherEntity?

  @Query("SELECT * FROM local_teachers WHERE id = :id LIMIT 1")
  suspend fun getTeacherByIdAnySchool(id: String): LocalTeacherEntity?

  @Query("SELECT COUNT(*) FROM local_teachers WHERE schoolId = :schoolId AND isArchived = 0")
  fun observeActiveTeacherCount(schoolId: String): Flow<Int>

  @Query("SELECT COUNT(*) FROM local_teachers WHERE schoolId = :schoolId")
  suspend fun countTeachers(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTeacher(entity: LocalTeacherEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTeachers(items: List<LocalTeacherEntity>)

  @Update
  suspend fun updateTeacher(entity: LocalTeacherEntity): Int

  @Query("UPDATE local_teachers SET isArchived = :archived, updatedAtEpochMs = :updatedAt WHERE id = :id AND schoolId = :schoolId")
  suspend fun setTeacherArchived(schoolId: String, id: String, archived: Boolean, updatedAt: Long): Int

  @Query("DELETE FROM local_teachers WHERE id = :id AND schoolId = :schoolId")
  suspend fun deleteTeacher(schoolId: String, id: String): Int

  // Teacher Assignments
  @Query("SELECT * FROM local_teacher_assignments WHERE schoolId = :schoolId ORDER BY createdAtEpochMs DESC")
  fun observeAssignments(schoolId: String): Flow<List<LocalTeacherAssignmentEntity>>

  @Query(
    """
    SELECT * FROM local_teacher_assignments
    WHERE schoolId = :schoolId AND teacherId = :teacherId AND academicYearId = :academicYearId
    ORDER BY createdAtEpochMs ASC
    """,
  )
  suspend fun getAssignmentsForTeacherInAcademicYear(
    schoolId: String,
    teacherId: String,
    academicYearId: String,
  ): List<LocalTeacherAssignmentEntity>

  @Query(
    """
    SELECT * FROM local_teacher_assignments
    WHERE schoolId = :schoolId AND teacherId = :teacherId AND academicYearId = :academicYearId
    ORDER BY createdAtEpochMs ASC
    """,
  )
  fun observeAssignmentsForTeacherInAcademicYear(
    schoolId: String,
    teacherId: String,
    academicYearId: String,
  ): Flow<List<LocalTeacherAssignmentEntity>>

  @Query("SELECT * FROM local_teacher_assignments WHERE id = :id AND schoolId = :schoolId LIMIT 1")
  suspend fun getAssignmentById(schoolId: String, id: String): LocalTeacherAssignmentEntity?

  @Query("SELECT COUNT(*) FROM local_teacher_assignments WHERE schoolId = :schoolId AND teacherId = :teacherId")
  suspend fun countAssignmentsForTeacher(schoolId: String, teacherId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAssignment(entity: LocalTeacherAssignmentEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAssignments(items: List<LocalTeacherAssignmentEntity>)

  @Query("DELETE FROM local_teacher_assignments WHERE id = :id AND schoolId = :schoolId")
  suspend fun deleteAssignment(schoolId: String, id: String): Int
}

@Dao
interface StudentDao {

  @Query("SELECT * FROM local_students WHERE schoolId = :schoolId ORDER BY isArchived ASC, fullName ASC")
  fun observeStudents(schoolId: String): Flow<List<LocalStudentEntity>>

  @Query("SELECT * FROM local_students WHERE id = :id AND schoolId = :schoolId LIMIT 1")
  suspend fun getStudentById(schoolId: String, id: String): LocalStudentEntity?

  @Query("SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId AND isArchived = 0")
  fun observeActiveStudentCount(schoolId: String): Flow<Int>

  @Query("SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId")
  suspend fun countStudents(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertStudent(entity: LocalStudentEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertStudents(items: List<LocalStudentEntity>)

  @Update
  suspend fun updateStudent(entity: LocalStudentEntity): Int

  @Query(
    """
    UPDATE local_students
    SET academicYearId = :academicYearId,
        gradeLevelId = :gradeLevelId,
        sectionId = :sectionId,
        updatedAtEpochMs = :updatedAt
    WHERE id = :id AND schoolId = :schoolId
    """,
  )
  suspend fun moveStudentToSection(
    schoolId: String,
    id: String,
    academicYearId: String,
    gradeLevelId: String,
    sectionId: String,
    updatedAt: Long,
  ): Int

  @Query("UPDATE local_students SET isArchived = :archived, updatedAtEpochMs = :updatedAt WHERE id = :id AND schoolId = :schoolId")
  suspend fun setStudentArchived(schoolId: String, id: String, archived: Boolean, updatedAt: Long): Int

  @Query("UPDATE local_students SET enrollmentStatus = :enrollmentStatus, updatedAtEpochMs = :updatedAt WHERE id = :id AND schoolId = :schoolId")
  suspend fun updateStudentEnrollmentStatus(
    schoolId: String,
    id: String,
    enrollmentStatus: String,
    updatedAt: Long,
  ): Int

  @Query("DELETE FROM local_students WHERE id = :id AND schoolId = :schoolId")
  suspend fun deleteStudent(schoolId: String, id: String): Int

  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM local_attendance_records WHERE schoolId = :schoolId AND studentId = :studentId) AS attendanceCount,
      (SELECT COUNT(*) FROM local_student_grades WHERE schoolId = :schoolId AND studentId = :studentId) AS gradesCount,
      (SELECT COUNT(*) FROM local_student_invoices WHERE schoolId = :schoolId AND studentId = :studentId) AS invoicesCount,
      (SELECT COUNT(*) FROM local_financial_vouchers WHERE schoolId = :schoolId AND studentId = :studentId) AS vouchersCount,
      (SELECT COUNT(*) FROM local_classroom_notes WHERE schoolId = :schoolId AND studentId = :studentId) AS classroomNotesCount
    """,
  )
  suspend fun countDependenciesForStudent(schoolId: String, studentId: String): StudentDependencyCounts
}

@Dao
interface P22SeedDao {
  @Query("SELECT * FROM local_seed_metadata WHERE seedKey = :seedKey LIMIT 1")
  suspend fun getSeedMetadata(seedKey: String): LocalSeedMetadataEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSeedMetadata(meta: LocalSeedMetadataEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAuditLog(entry: LocalAuditLogEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertGradeLevels(items: List<LocalGradeLevelEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSections(items: List<LocalSectionEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSubjects(items: List<LocalSubjectEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTeachers(items: List<LocalTeacherEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAssignments(items: List<LocalTeacherAssignmentEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertStudents(items: List<LocalStudentEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertStudentEnrollments(items: List<LocalStudentEnrollmentEntity>)

  @Query("SELECT * FROM local_students WHERE schoolId = :schoolId AND isDemoData = 1")
  suspend fun getDemoStudents(schoolId: String): List<LocalStudentEntity>

  @Query("SELECT COUNT(*) FROM local_student_enrollments WHERE schoolId = :schoolId AND studentId = :studentId")
  suspend fun countEnrollmentsForStudent(schoolId: String, studentId: String): Int

  @Query("SELECT COUNT(*) FROM local_student_enrollments WHERE schoolId = :schoolId AND studentId = :studentId AND isCurrent = 1")
  suspend fun countCurrentEnrollmentsForStudent(schoolId: String, studentId: String): Int

  @Query("SELECT id FROM local_academic_years WHERE schoolId = :schoolId ORDER BY isCurrent DESC LIMIT 1")
  suspend fun findCurrentAcademicYearId(schoolId: String): String?

  @Query("SELECT startDateIso FROM local_academic_years WHERE schoolId = :schoolId ORDER BY isCurrent DESC LIMIT 1")
  suspend fun findCurrentAcademicYearStartDate(schoolId: String): String?

  @Query("SELECT COUNT(*) FROM local_grade_levels WHERE schoolId = :schoolId")
  suspend fun countGradeLevels(schoolId: String): Int

  @Transaction
  suspend fun seedP22AcademicDataIfAbsent(
    seedMeta: LocalSeedMetadataEntity,
    gradeLevels: List<LocalGradeLevelEntity>,
    sections: List<LocalSectionEntity>,
    subjects: List<LocalSubjectEntity>,
    teachers: List<LocalTeacherEntity>,
    assignments: List<LocalTeacherAssignmentEntity>,
    students: List<LocalStudentEntity>,
    enrollments: List<LocalStudentEnrollmentEntity>,
    auditLog: LocalAuditLogEntity,
    fallbackStartDateIso: String,
    recordedByProfileId: String,
    recordedByRole: String,
    nowEpochMs: Long,
  ): Boolean {
    if (getSeedMetadata(seedMeta.seedKey) != null) {
      val missingDemoEnrollments = getDemoStudents(seedMeta.schoolId).mapNotNull { student ->
        if (countEnrollmentsForStudent(seedMeta.schoolId, student.id) > 0) return@mapNotNull null
        if (countCurrentEnrollmentsForStudent(seedMeta.schoolId, student.id) > 0) return@mapNotNull null
        val mappedStatus = when (student.enrollmentStatus) {
          "TRANSFERRED" -> "TRANSFERRED_OUT"
          else -> student.enrollmentStatus
        }
        val isCurrent = student.enrollmentStatus == "ACTIVE" && !student.isArchived
        val reasonAr = when {
          student.enrollmentStatus == "ACTIVE" && !student.isArchived ->
            "استكمال قيد تجريبي أولي متزامن مع بيانات العرض دون تعديل السجل الأصلي."
          student.enrollmentStatus == "ACTIVE" && student.isArchived ->
            "استكمال قيد تجريبي لطالب مؤرشف بحالة ACTIVE؛ أُبقي isCurrent=0 وendDateIso=NULL."
          student.enrollmentStatus == "TRANSFERRED" ->
            "استكمال قيد تجريبي لطالب منقول؛ أُبقي endDateIso=NULL لعدم توفر تاريخ نقل صريح."
          student.enrollmentStatus == "WITHDRAWN" ->
            "استكمال قيد تجريبي لطالب منسحب؛ أُبقي endDateIso=NULL لعدم توفر تاريخ انسحاب صريح."
          student.enrollmentStatus == "GRADUATED" ->
            "استكمال قيد تجريبي لطالب متخرج؛ أُبقي endDateIso=NULL لعدم توفر تاريخ تخرج صريح."
          else ->
            "استكمال قيد تجريبي محافظ دون اختلاق تواريخ انتهاء."
        }
        val idSuffix = student.id.removePrefix("std_demo_")
        LocalStudentEnrollmentEntity(
          id = "enr_demo_$idSuffix",
          schoolId = seedMeta.schoolId,
          studentId = student.id,
          academicYearId = student.academicYearId,
          gradeLevelId = student.gradeLevelId,
          sectionId = student.sectionId,
          enrollmentStatus = mappedStatus,
          startDateIso = fallbackStartDateIso,
          endDateIso = null,
          isCurrent = isCurrent,
          reasonAr = reasonAr,
          recordedByProfileId = recordedByProfileId,
          recordedByRole = recordedByRole,
          createdAtEpochMs = nowEpochMs,
          updatedAtEpochMs = nowEpochMs,
        )
      }
      if (missingDemoEnrollments.isEmpty()) return false
      insertStudentEnrollments(missingDemoEnrollments)
      return true
    }
    if (countGradeLevels(seedMeta.schoolId) > 0) return false
    insertGradeLevels(gradeLevels)
    insertSections(sections)
    insertSubjects(subjects)
    insertTeachers(teachers)
    insertAssignments(assignments)
    insertStudents(students)
    insertStudentEnrollments(enrollments)
    insertSeedMetadata(seedMeta)
    insertAuditLog(auditLog)
    return true
  }
}
