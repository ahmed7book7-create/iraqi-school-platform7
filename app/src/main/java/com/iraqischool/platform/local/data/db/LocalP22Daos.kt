package com.iraqischool.platform.local.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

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

  @Query("DELETE FROM local_students WHERE id = :id AND schoolId = :schoolId")
  suspend fun deleteStudent(schoolId: String, id: String): Int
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

  @Query("SELECT id FROM local_academic_years WHERE schoolId = :schoolId ORDER BY isCurrent DESC LIMIT 1")
  suspend fun findCurrentAcademicYearId(schoolId: String): String?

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
    auditLog: LocalAuditLogEntity,
  ): Boolean {
    if (getSeedMetadata(seedMeta.seedKey) != null) return false
    if (countGradeLevels(seedMeta.schoolId) > 0) return false
    insertGradeLevels(gradeLevels)
    insertSections(sections)
    insertSubjects(subjects)
    insertTeachers(teachers)
    insertAssignments(assignments)
    insertStudents(students)
    insertSeedMetadata(seedMeta)
    insertAuditLog(auditLog)
    return true
  }
}
