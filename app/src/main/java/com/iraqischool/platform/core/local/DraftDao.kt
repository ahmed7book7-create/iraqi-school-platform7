package com.iraqischool.platform.core.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.iraqischool.platform.core.sync.SyncState
import kotlinx.coroutines.flow.Flow

/**
 * Strictly account- and school-scoped DAO for allowed local drafts.
 * Every read/update query requires both `ownerUid` and `schoolId` to prevent cross-tenant leaks.
 */
@Dao
interface DraftDao {

  @Query(
    """
    SELECT * FROM draft_records
    WHERE ownerUid = :ownerUid AND schoolId = :schoolId
    ORDER BY updatedAtEpochMs DESC
    """,
  )
  fun observeDraftsInScope(ownerUid: String, schoolId: String): Flow<List<DraftEntity>>

  @Query(
    """
    SELECT * FROM draft_records
    WHERE ownerUid = :ownerUid AND schoolId = :schoolId
    ORDER BY updatedAtEpochMs DESC
    """,
  )
  suspend fun getDraftsInScope(ownerUid: String, schoolId: String): List<DraftEntity>

  @Query(
    """
    SELECT * FROM draft_records
    WHERE clientOperationId = :clientOperationId
      AND ownerUid = :ownerUid
      AND schoolId = :schoolId
    LIMIT 1
    """,
  )
  suspend fun getByIdInScope(
    clientOperationId: String,
    ownerUid: String,
    schoolId: String,
  ): DraftEntity?

  @Query(
    """
    SELECT * FROM draft_records
    WHERE ownerUid = :ownerUid
      AND schoolId = :schoolId
      AND syncState IN ('LOCAL', 'PENDING_SYNC')
    ORDER BY createdAtEpochMs ASC
    """,
  )
  suspend fun getSyncableDraftsInScope(ownerUid: String, schoolId: String): List<DraftEntity>

  @Query(
    """
    SELECT COUNT(*) FROM draft_records
    WHERE ownerUid = :ownerUid AND syncState != 'SYNCED'
    """,
  )
  suspend fun countUnsyncedForUser(ownerUid: String): Int

  @Query(
    """
    SELECT COUNT(*) FROM draft_records
    WHERE syncState != 'SYNCED'
    """,
  )
  suspend fun countAllUnsynced(): Int

  /**
   * ABORT prevents silently overwriting an existing `clientOperationId`.
   */
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertDraft(entity: DraftEntity)

  @Query(
    """
    UPDATE draft_records
    SET encryptedPayloadBase64 = :encryptedPayloadBase64,
        baseVersion = :baseVersion,
        syncState = 'LOCAL',
        rejectionCode = NULL,
        encryptedRejectionMessageBase64 = NULL,
        updatedAtEpochMs = :updatedAtEpochMs
    WHERE clientOperationId = :clientOperationId
      AND ownerUid = :ownerUid
      AND schoolId = :schoolId
      AND syncState IN ('LOCAL', 'REJECTED')
    """,
  )
  suspend fun updateDraftContentInScope(
    clientOperationId: String,
    ownerUid: String,
    schoolId: String,
    encryptedPayloadBase64: String,
    baseVersion: Int?,
    updatedAtEpochMs: Long,
  ): Int

  @Query(
    """
    UPDATE draft_records
    SET syncState = :syncState,
        attemptCount = attemptCount + 1,
        updatedAtEpochMs = :updatedAtEpochMs
    WHERE clientOperationId = :clientOperationId
      AND ownerUid = :ownerUid
      AND schoolId = :schoolId
      AND syncState != 'SYNCED'
    """,
  )
  suspend fun markPendingAndIncrementAttempt(
    clientOperationId: String,
    ownerUid: String,
    schoolId: String,
    syncState: SyncState = SyncState.PENDING_SYNC,
    updatedAtEpochMs: Long,
  ): Int

  @Query(
    """
    UPDATE draft_records
    SET syncState = 'SYNCED',
        serverConfirmedAtEpochMs = :serverConfirmedAtEpochMs,
        rejectionCode = NULL,
        encryptedRejectionMessageBase64 = NULL,
        updatedAtEpochMs = :updatedAtEpochMs
    WHERE clientOperationId = :clientOperationId
      AND ownerUid = :ownerUid
      AND schoolId = :schoolId
      AND syncState = 'PENDING_SYNC'
    """,
  )
  suspend fun markSynced(
    clientOperationId: String,
    ownerUid: String,
    schoolId: String,
    serverConfirmedAtEpochMs: Long,
    updatedAtEpochMs: Long,
  ): Int

  @Query(
    """
    UPDATE draft_records
    SET syncState = 'REJECTED',
        rejectionCode = :rejectionCode,
        encryptedRejectionMessageBase64 = :encryptedRejectionMessageBase64,
        updatedAtEpochMs = :updatedAtEpochMs
    WHERE clientOperationId = :clientOperationId
      AND ownerUid = :ownerUid
      AND schoolId = :schoolId
      AND syncState IN ('LOCAL', 'PENDING_SYNC')
    """,
  )
  suspend fun markRejected(
    clientOperationId: String,
    ownerUid: String,
    schoolId: String,
    rejectionCode: String,
    encryptedRejectionMessageBase64: String?,
    updatedAtEpochMs: Long,
  ): Int

  @Query(
    """
    DELETE FROM draft_records
    WHERE clientOperationId = :clientOperationId
      AND ownerUid = :ownerUid
      AND schoolId = :schoolId
    """,
  )
  suspend fun deleteByIdInScope(
    clientOperationId: String,
    ownerUid: String,
    schoolId: String,
  ): Int

  @Query(
    """
    DELETE FROM draft_records
    WHERE ownerUid = :ownerUid
      AND schoolId = :schoolId
      AND syncState = 'SYNCED'
    """,
  )
  suspend fun purgeSyncedInScope(ownerUid: String, schoolId: String): Int

  @Query("DELETE FROM draft_records WHERE ownerUid = :ownerUid")
  suspend fun purgeDraftsForUser(ownerUid: String): Int

  @Query("DELETE FROM draft_records")
  suspend fun purgeAllDrafts(): Int
}
