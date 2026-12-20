package com.iraqischool.platform.core.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.iraqischool.platform.core.sync.DraftEntityType
import com.iraqischool.platform.core.sync.SyncState

/**
 * Encrypted local Room record strictly limited to the 6 approved draft types.
 *
 * Security invariants:
 * - `clientOperationId` is created ONCE at draft creation and kept immutable across all retries.
 * - `encryptedPayloadBase64` and `encryptedRejectionMessageBase64` store AES-256-GCM ciphertext
 *   bound with AAD = `ownerUid|schoolId|clientOperationId|entityType`.
 * - Routing/isolation columns (`ownerUid`, `schoolId`, `academicYearId`, `entityType`,
 *   `syncState`, timestamps) allow strict SQL scoping without decrypting payloads.
 * - `serverConfirmedAtEpochMs` records the server confirmation timestamp once `SYNCED`.
 * - Financial data, memberships/roles, invites, pilotGrants, activityLogs, and approved/locked
 *   grades are NEVER stored in this table.
 */
@Entity(
  tableName = "draft_records",
  indices = [
    Index(value = ["ownerUid", "schoolId"]),
    Index(value = ["ownerUid", "schoolId", "syncState"]),
  ],
)
data class DraftEntity(
  @PrimaryKey val clientOperationId: String,
  val ownerUid: String,
  val schoolId: String,
  val academicYearId: String,
  val entityType: DraftEntityType,
  val encryptedPayloadBase64: String,
  val baseVersion: Int? = null,
  val syncState: SyncState = SyncState.LOCAL,
  val serverConfirmedAtEpochMs: Long? = null,
  val rejectionCode: String? = null,
  val encryptedRejectionMessageBase64: String? = null,
  val attemptCount: Int = 0,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

class DraftTypeConverters {
  @TypeConverter
  fun fromDraftEntityType(value: DraftEntityType): String = value.name

  @TypeConverter
  fun toDraftEntityType(value: String): DraftEntityType =
    DraftEntityType.fromWireValue(value)
      ?: throw IllegalStateException("Unexpected draft entity type in Room: $value")

  @TypeConverter
  fun fromSyncState(value: SyncState): String = value.name

  @TypeConverter
  fun toSyncState(value: String): SyncState = SyncState.fromWireValue(value)
}
