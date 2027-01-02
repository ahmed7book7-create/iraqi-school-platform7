package com.iraqischool.platform.local.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalSchoolDao {

  @Query("SELECT * FROM local_schools ORDER BY createdAtEpochMs ASC LIMIT 1")
  fun observePrimarySchool(): Flow<LocalSchoolEntity?>

  @Query("SELECT * FROM local_schools WHERE id = :schoolId LIMIT 1")
  suspend fun getSchoolById(schoolId: String): LocalSchoolEntity?

  @Query("SELECT * FROM local_schools WHERE id = :schoolId LIMIT 1")
  fun observeSchoolById(schoolId: String): Flow<LocalSchoolEntity?>

  @Query("SELECT COUNT(*) FROM local_schools")
  suspend fun countSchools(): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSchool(school: LocalSchoolEntity)

  @Query(
    """
    UPDATE local_schools
    SET name = :name,
        district = :district,
        updatedAtEpochMs = :updatedAtEpochMs
    WHERE id = :schoolId
    """,
  )
  suspend fun updateSchoolProfile(
    schoolId: String,
    name: String,
    district: String,
    updatedAtEpochMs: Long,
  ): Int

  @Query(
    """
    UPDATE local_schools
    SET schoolType = :schoolType,
        schoolTypeLocked = 1,
        schoolTypeConfiguredAtEpochMs = :configuredAtEpochMs,
        updatedAtEpochMs = :updatedAtEpochMs
    WHERE id = :schoolId AND schoolTypeLocked = 0
    """,
  )
  suspend fun configureSchoolTypeLocked(
    schoolId: String,
    schoolType: String,
    configuredAtEpochMs: Long,
    updatedAtEpochMs: Long,
  ): Int

  @Query(
    """
    SELECT * FROM local_academic_years
    WHERE schoolId = :schoolId
    ORDER BY isCurrent DESC, isArchived ASC, startDateIso DESC
    """,
  )
  fun observeAcademicYears(schoolId: String): Flow<List<LocalAcademicYearEntity>>

  @Query("SELECT * FROM local_academic_years WHERE id = :yearId AND schoolId = :schoolId LIMIT 1")
  suspend fun getAcademicYearById(schoolId: String, yearId: String): LocalAcademicYearEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAcademicYear(year: LocalAcademicYearEntity)

  @Query(
    """
    UPDATE local_academic_years
    SET isArchived = :archived,
        isCurrent = CASE WHEN :archived = 1 THEN 0 ELSE isCurrent END
    WHERE id = :yearId AND schoolId = :schoolId
    """,
  )
  suspend fun setAcademicYearArchived(schoolId: String, yearId: String, archived: Boolean): Int

  @Query(
    """
    SELECT * FROM local_staff_profiles
    WHERE schoolId = :schoolId
    ORDER BY createdAtEpochMs ASC
    """,
  )
  fun observeStaffProfiles(schoolId: String): Flow<List<LocalStaffProfileEntity>>

  @Query("SELECT * FROM local_staff_profiles WHERE schoolId = :schoolId AND roleName = :roleName LIMIT 1")
  suspend fun getStaffProfileByRole(schoolId: String, roleName: String): LocalStaffProfileEntity?

  @Query("SELECT * FROM local_staff_profiles WHERE schoolId = :schoolId AND id = :profileId LIMIT 1")
  suspend fun getStaffProfileById(schoolId: String, profileId: String): LocalStaffProfileEntity?

  @Query("SELECT * FROM local_staff_profiles WHERE id = :profileId LIMIT 1")
  suspend fun getStaffProfileByIdAnySchool(profileId: String): LocalStaffProfileEntity?

  @Query("SELECT COUNT(*) FROM local_staff_profiles WHERE schoolId = :schoolId AND roleName = :roleName")
  suspend fun countStaffProfilesByRole(schoolId: String, roleName: String): Int

  @Query("SELECT COUNT(*) FROM local_staff_profiles WHERE schoolId = :schoolId")
  suspend fun countStaffProfiles(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertStaffProfile(profile: LocalStaffProfileEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertStaffProfiles(profiles: List<LocalStaffProfileEntity>)

  @Query("SELECT * FROM local_staff_teacher_links WHERE schoolId = :schoolId AND profileId = :profileId LIMIT 1")
  suspend fun getTeacherLinkByProfileId(schoolId: String, profileId: String): LocalStaffTeacherLinkEntity?

  @Query("SELECT * FROM local_staff_teacher_links WHERE profileId = :profileId LIMIT 1")
  suspend fun getTeacherLinkByProfileIdAnySchool(profileId: String): LocalStaffTeacherLinkEntity?

  @Query("SELECT * FROM local_staff_teacher_links WHERE schoolId = :schoolId AND profileId = :profileId LIMIT 1")
  fun observeTeacherLinkByProfileId(schoolId: String, profileId: String): Flow<LocalStaffTeacherLinkEntity?>

  @Query("SELECT * FROM local_staff_teacher_links WHERE schoolId = :schoolId AND teacherId = :teacherId LIMIT 1")
  suspend fun getTeacherLinkByTeacherId(schoolId: String, teacherId: String): LocalStaffTeacherLinkEntity?

  @Query("SELECT * FROM local_staff_teacher_links WHERE teacherId = :teacherId LIMIT 1")
  suspend fun getTeacherLinkByTeacherIdAnySchool(teacherId: String): LocalStaffTeacherLinkEntity?

  @Query("SELECT * FROM local_staff_teacher_links WHERE schoolId = :schoolId ORDER BY linkedAtEpochMs ASC")
  fun observeTeacherLinks(schoolId: String): Flow<List<LocalStaffTeacherLinkEntity>>

  @Query("SELECT COUNT(*) FROM local_staff_teacher_links WHERE schoolId = :schoolId")
  suspend fun countTeacherLinks(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTeacherLink(link: LocalStaffTeacherLinkEntity)

  @Query("DELETE FROM local_staff_teacher_links WHERE schoolId = :schoolId AND profileId = :profileId")
  suspend fun deleteTeacherLinkByProfileId(schoolId: String, profileId: String): Int

  @Query(
    """
    SELECT * FROM local_audit_logs
    WHERE schoolId = :schoolId
    ORDER BY createdAtEpochMs DESC
    LIMIT :limit
    """,
  )
  fun observeRecentAuditLogs(schoolId: String, limit: Int = 40): Flow<List<LocalAuditLogEntity>>

  @Query("SELECT COUNT(*) FROM local_audit_logs WHERE schoolId = :schoolId")
  suspend fun countAuditLogs(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAuditLog(entry: LocalAuditLogEntity)

  @Query("SELECT * FROM local_seed_metadata WHERE seedKey = :seedKey LIMIT 1")
  suspend fun getSeedMetadata(seedKey: String): LocalSeedMetadataEntity?

  @Query("SELECT * FROM local_seed_metadata ORDER BY seededAtEpochMs DESC LIMIT 1")
  fun observeLatestSeedMetadata(): Flow<LocalSeedMetadataEntity?>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSeedMetadata(meta: LocalSeedMetadataEntity)

  /**
   * Executes initial seeding atomically inside a single SQLite transaction.
   * Returns true ONLY if seeding actually inserted rows; returns false if already seeded.
   */
  @Transaction
  suspend fun seedInitialSchoolIfAbsent(
    seedMeta: LocalSeedMetadataEntity,
    school: LocalSchoolEntity,
    academicYear: LocalAcademicYearEntity,
    profiles: List<LocalStaffProfileEntity>,
    initialAuditLog: LocalAuditLogEntity,
  ): Boolean {
    if (getSeedMetadata(seedMeta.seedKey) != null) return false
    if (countSchools() > 0) return false
    insertSchool(school)
    insertAcademicYear(academicYear)
    insertStaffProfiles(profiles)
    insertSeedMetadata(seedMeta)
    insertAuditLog(initialAuditLog)
    return true
  }

  /**
   * Queries the current, non-archived academic year for [schoolId], or null if none exists.
   */
  @Query(
    """
    SELECT * FROM local_academic_years
    WHERE schoolId = :schoolId AND isCurrent = 1 AND isArchived = 0
    ORDER BY startDateIso DESC
    LIMIT 1
    """,
  )
  suspend fun getCurrentActiveAcademicYear(schoolId: String): LocalAcademicYearEntity?
}
