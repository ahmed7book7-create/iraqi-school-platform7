package com.iraqischool.platform.local.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CalendarEventDao {

  @Query(
    """
    SELECT * FROM local_calendar_events
    WHERE schoolId = :schoolId
    ORDER BY status ASC, startDateIso ASC, startTimeHm ASC, updatedAtEpochMs DESC
    """,
  )
  fun observeEvents(schoolId: String): Flow<List<LocalCalendarEventEntity>>

  @Query("SELECT * FROM local_calendar_events WHERE schoolId = :schoolId AND id = :eventId LIMIT 1")
  suspend fun getEventById(schoolId: String, eventId: String): LocalCalendarEventEntity?

  @Query("SELECT COUNT(*) FROM local_calendar_events WHERE schoolId = :schoolId")
  suspend fun countEvents(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertEvent(entity: LocalCalendarEventEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertEvents(items: List<LocalCalendarEventEntity>)

  @Update
  suspend fun updateEvent(entity: LocalCalendarEventEntity): Int

  @Query("UPDATE local_calendar_events SET status = :status, updatedAtEpochMs = :updatedAt WHERE schoolId = :schoolId AND id = :eventId")
  suspend fun updateEventStatus(schoolId: String, eventId: String, status: String, updatedAt: Long): Int

  @Query("UPDATE local_calendar_events SET reminderDismissed = :dismissed, updatedAtEpochMs = :updatedAt WHERE schoolId = :schoolId AND id = :eventId")
  suspend fun updateReminderDismissed(schoolId: String, eventId: String, dismissed: Boolean, updatedAt: Long): Int

  @Query("DELETE FROM local_calendar_events WHERE schoolId = :schoolId AND id = :eventId")
  suspend fun deleteEvent(schoolId: String, eventId: String): Int
}

@Dao
interface SchoolTaskDao {

  @Query(
    """
    SELECT * FROM local_school_tasks
    WHERE schoolId = :schoolId
    ORDER BY isArchived ASC, dueDateIso ASC, priority ASC, updatedAtEpochMs DESC
    """,
  )
  fun observeTasks(schoolId: String): Flow<List<LocalSchoolTaskEntity>>

  @Query("SELECT * FROM local_school_tasks WHERE schoolId = :schoolId AND id = :taskId LIMIT 1")
  suspend fun getTaskById(schoolId: String, taskId: String): LocalSchoolTaskEntity?

  @Query("SELECT COUNT(*) FROM local_school_tasks WHERE schoolId = :schoolId")
  suspend fun countTasks(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTask(entity: LocalSchoolTaskEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTasks(items: List<LocalSchoolTaskEntity>)

  @Update
  suspend fun updateTask(entity: LocalSchoolTaskEntity): Int

  @Query("UPDATE local_school_tasks SET reminderDismissed = :dismissed, updatedAtEpochMs = :updatedAt WHERE schoolId = :schoolId AND id = :taskId")
  suspend fun updateReminderDismissed(schoolId: String, taskId: String, dismissed: Boolean, updatedAt: Long): Int

  @Query("UPDATE local_school_tasks SET isArchived = :archived, updatedAtEpochMs = :updatedAt WHERE schoolId = :schoolId AND id = :taskId")
  suspend fun updateTaskArchived(schoolId: String, taskId: String, archived: Boolean, updatedAt: Long): Int

  @Query("DELETE FROM local_school_tasks WHERE schoolId = :schoolId AND id = :taskId")
  suspend fun deleteTask(schoolId: String, taskId: String): Int
}

@Dao
interface P24SeedDao {
  @Query("SELECT * FROM local_seed_metadata WHERE seedKey = :seedKey LIMIT 1")
  suspend fun getSeedMetadata(seedKey: String): LocalSeedMetadataEntity?

  @Query("SELECT id FROM local_academic_years WHERE schoolId = :schoolId ORDER BY isCurrent DESC LIMIT 1")
  suspend fun findCurrentAcademicYearId(schoolId: String): String?

  @Query("SELECT * FROM local_staff_profiles WHERE schoolId = :schoolId AND isActive = 1")
  suspend fun listActiveStaffProfiles(schoolId: String): List<LocalStaffProfileEntity>

  @Query("SELECT COUNT(*) FROM local_calendar_events WHERE schoolId = :schoolId")
  suspend fun countEvents(schoolId: String): Int

  @Query("SELECT COUNT(*) FROM local_school_tasks WHERE schoolId = :schoolId")
  suspend fun countTasks(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertEvents(items: List<LocalCalendarEventEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTasks(items: List<LocalSchoolTaskEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSeedMetadata(meta: LocalSeedMetadataEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAuditLog(entry: LocalAuditLogEntity)

  @Transaction
  suspend fun seedP24IfAbsent(
    seedMeta: LocalSeedMetadataEntity,
    events: List<LocalCalendarEventEntity>,
    tasks: List<LocalSchoolTaskEntity>,
    auditLog: LocalAuditLogEntity,
  ): Boolean {
    if (getSeedMetadata(seedMeta.seedKey) != null) return false
    if (countEvents(seedMeta.schoolId) > 0 || countTasks(seedMeta.schoolId) > 0) return false
    insertEvents(events)
    insertTasks(tasks)
    insertSeedMetadata(seedMeta)
    insertAuditLog(auditLog)
    return true
  }
}
