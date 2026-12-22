package com.iraqischool.platform.local.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "local_calendar_events",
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
    Index("schoolId"),
    Index("academicYearId"),
    Index("gradeLevelId"),
    Index("sectionId"),
    Index(value = ["schoolId", "startDateIso", "endDateIso"]),
    Index(value = ["schoolId", "status", "eventType"]),
  ],
)
data class LocalCalendarEventEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val gradeLevelId: String?,
  val sectionId: String?,
  val title: String,
  val description: String,
  val eventType: String,
  val location: String,
  val startDateIso: String,
  val endDateIso: String,
  val startTimeHm: String?,
  val endTimeHm: String?,
  val isAllDay: Boolean,
  val recurrenceRule: String,
  val recurrenceEndDateIso: String?,
  val status: String,
  val reminderMinutesBefore: Int?,
  val reminderDismissed: Boolean,
  val createdByProfileId: String,
  val createdByRole: String,
  val isDemoData: Boolean,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(
  tableName = "local_school_tasks",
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
      entity = LocalStaffProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["assigneeProfileId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index("schoolId"),
    Index("academicYearId"),
    Index("assigneeProfileId"),
    Index(value = ["schoolId", "status", "dueDateIso"]),
    Index(value = ["schoolId", "priority"]),
  ],
)
data class LocalSchoolTaskEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String?,
  val title: String,
  val description: String,
  val assigneeProfileId: String,
  val assigneeRole: String,
  val createdDateIso: String,
  val dueDateIso: String,
  val dueTimeHm: String?,
  val priority: String,
  val status: String,
  val reminderMinutesBefore: Int?,
  val reminderDismissed: Boolean,
  val isArchived: Boolean,
  val completedAtEpochMs: Long?,
  val createdByProfileId: String,
  val createdByRole: String,
  val isDemoData: Boolean,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)
