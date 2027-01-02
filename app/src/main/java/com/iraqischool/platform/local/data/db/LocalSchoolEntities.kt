package com.iraqischool.platform.local.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Permanent local school entity stored in [LocalSchoolDatabase] (strictly separated from DraftDatabase).
 * Contains zero Firebase annotations or cloud-only metadata.
 */
@Entity(
  tableName = "local_schools",
  indices = [
    Index(value = ["code"], unique = true),
  ],
)
data class LocalSchoolEntity(
  @PrimaryKey val id: String,
  val code: String,
  val name: String,
  val governorate: String,
  val district: String,
  val educationDirectorate: String,
  val stageType: String,
  val principalDisplayName: String,
  val isDemoData: Boolean = true,
  val seedVersion: Int = 1,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
  val schoolType: String = "PRIVATE",
  val schoolTypeLocked: Boolean = true,
  val schoolTypeConfiguredAtEpochMs: Long? = null,
)

/**
 * Academic years attached to the single local school.
 * Uses ON DELETE RESTRICT to prevent accidental wipe of historical records.
 */
@Entity(
  tableName = "local_academic_years",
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
    Index(value = ["schoolId", "label"], unique = true),
  ],
)
data class LocalAcademicYearEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val label: String,
  val startDateIso: String,
  val endDateIso: String,
  val isCurrent: Boolean,
  val isArchived: Boolean = false,
  val createdAtEpochMs: Long,
)

/**
 * Local demo role profiles persisted in Room so switching roles reads real local records
 * without resetting or losing any school data.
 */
@Entity(
  tableName = "local_staff_profiles",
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
    Index(value = ["schoolId", "roleName"], unique = false),
  ],
)
data class LocalStaffProfileEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val roleName: String,
  val displayName: String,
  val jobTitleAr: String,
  val isActive: Boolean = true,
  val isDemoData: Boolean = true,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

/**
 * Explicit 0..1 <-> 0..1 identity link connecting a [LocalStaffProfileEntity] with role `TEACHER`
 * to a [LocalTeacherEntity] within the same school (P3.2.1, Schema v7).
 *
 * Uses a dedicated join table instead of altering `local_staff_profiles` so existing RESTRICT
 * foreign keys from `local_school_tasks` and `local_office_documents` remain untouched.
 */
@Entity(
  tableName = "local_staff_teacher_links",
  foreignKeys = [
    ForeignKey(
      entity = LocalStaffProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["profileId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalTeacherEntity::class,
      parentColumns = ["id"],
      childColumns = ["teacherId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalStaffProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["linkedByProfileId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["schoolId"]),
    Index(value = ["teacherId"], unique = true),
    Index(value = ["schoolId", "teacherId"]),
    Index(value = ["linkedByProfileId"]),
  ],
)
data class LocalStaffTeacherLinkEntity(
  @PrimaryKey val profileId: String,
  val schoolId: String,
  val teacherId: String,
  val linkedByProfileId: String? = null,
  val linkedAtEpochMs: Long,
)

/**
 * Append-only local operational audit log capturing role switches, seeding,
 * school updates, and repository-level authorization decisions (allowed/denied).
 */
@Entity(
  tableName = "local_audit_logs",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["schoolId", "createdAtEpochMs"]),
    Index(value = ["actorRole"]),
  ],
)
data class LocalAuditLogEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val actorProfileId: String,
  val actorRole: String,
  val module: String,
  val action: String,
  val allowed: Boolean,
  val summaryAr: String,
  val createdAtEpochMs: Long,
)

/**
 * Idempotency marker table guaranteeing the virtual Iraqi school seeder runs exactly once
 * across restarts, concurrent calls, and future upgrades.
 */
@Entity(
  tableName = "local_seed_metadata",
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
  ],
)
data class LocalSeedMetadataEntity(
  @PrimaryKey val seedKey: String,
  val schoolId: String,
  val seedRevision: Int,
  val seededAtEpochMs: Long,
)
