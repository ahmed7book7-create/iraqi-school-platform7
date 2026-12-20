package com.iraqischool.platform.core.sync

import com.iraqischool.platform.core.firestore.FirestoreErrorHandler
import com.iraqischool.platform.core.local.DraftEntity
import com.iraqischool.platform.core.local.DraftReadResult
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.local.DraftDao
import kotlinx.coroutines.CancellationException

data class DraftRemoteWriteRequest(
  val clientOperationId: String,
  val ownerUid: String,
  val schoolId: String,
  val academicYearId: String,
  val entityType: DraftEntityType,
  val payloadJson: String,
  val baseVersion: Int?,
)

sealed interface DraftRemoteWriteResponse {
  data class Confirmed(
    val serverConfirmedAtEpochMs: Long,
    val wasDuplicate: Boolean = false,
  ) : DraftRemoteWriteResponse

  data class Rejected(
    val code: String,
    val message: String,
  ) : DraftRemoteWriteResponse

  data class TransientFailure(
    val code: String,
    val message: String,
  ) : DraftRemoteWriteResponse
}

/**
 * Contract for server-side idempotent draft submission.
 *
 * Implementations MUST enforce server-side idempotency keyed by `clientOperationId`
 * (e.g. deterministic document ID or transactional existence check) so retrying a draft
 * after a timeout or `INDETERMINATE_PENDING_WRITES` state never executes the operation twice.
 *
 * Note: Concrete per-module Firestore writers will bind here in Phase 2+ once their
 * respective collections and Firestore Security Rules are added and emulator-tested.
 */
interface DraftRemoteWriter {
  suspend fun submitDraftIdempotently(request: DraftRemoteWriteRequest): DraftRemoteWriteResponse
}

/**
 * Coordinates the 4 approved sync states (`LOCAL`, `PENDING_SYNC`, `SYNCED`, `REJECTED`)
 * while strictly protecting account/school isolation and preserving `clientOperationId`.
 */
class DraftSyncCoordinator(
  private val draftDao: DraftDao,
  private val draftRepository: DraftRepository,
  private val remoteWriter: DraftRemoteWriter,
  private val isSessionAcceptingOperations: () -> Boolean,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  /**
   * Synchronizes a single draft belonging to `(activeUid, activeSchoolId)`.
   * Refuses cross-account or cross-school sync, refuses sync while session is closing,
   * and NEVER mutates `clientOperationId` across retries.
   */
  suspend fun syncSingleDraft(
    clientOperationId: String,
    activeUid: String,
    activeSchoolId: String,
  ): DraftSyncResult {
    if (!isSessionAcceptingOperations()) {
      return DraftSyncResult.BlockedSessionClosing(clientOperationId)
    }

    val entity = draftDao.getByIdInScope(
      clientOperationId = clientOperationId,
      ownerUid = activeUid,
      schoolId = activeSchoolId,
    ) ?: return DraftSyncResult.BlockedIdentityMismatch(
      clientOperationId = clientOperationId,
      reason = "Draft is absent from active account/school scope.",
    )

    return syncEntity(entity, activeUid, activeSchoolId)
  }

  /**
   * Synchronizes all `LOCAL` and `PENDING_SYNC` drafts in the active `(activeUid, activeSchoolId)` scope.
   */
  suspend fun syncAllInScope(
    activeUid: String,
    activeSchoolId: String,
  ): List<DraftSyncResult> {
    if (!isSessionAcceptingOperations()) return emptyList()
    val candidates = draftRepository.getSyncableEntities(activeUid, activeSchoolId)
    val results = mutableListOf<DraftSyncResult>()
    for (entity in candidates) {
      if (!isSessionAcceptingOperations()) {
        results.add(DraftSyncResult.BlockedSessionClosing(entity.clientOperationId))
        break
      }
      results.add(syncEntity(entity, activeUid, activeSchoolId))
    }
    return results
  }

  private suspend fun syncEntity(
    entity: DraftEntity,
    activeUid: String,
    activeSchoolId: String,
  ): DraftSyncResult {
    if (entity.ownerUid != activeUid || entity.schoolId != activeSchoolId) {
      return DraftSyncResult.BlockedIdentityMismatch(
        clientOperationId = entity.clientOperationId,
        reason = "Draft owner/school does not match the active authenticated session.",
      )
    }

    if (entity.syncState == SyncState.SYNCED) {
      return DraftSyncResult.Synced(
        clientOperationId = entity.clientOperationId,
        serverConfirmedAtEpochMs = entity.serverConfirmedAtEpochMs ?: entity.updatedAtEpochMs,
        wasDuplicateOnServer = true,
      )
    }

    if (!entity.syncState.canTransitionTo(SyncState.PENDING_SYNC)) {
      return DraftSyncResult.Rejected(
        clientOperationId = entity.clientOperationId,
        rejectionCode = entity.rejectionCode ?: "INVALID_STATE_TRANSITION",
        rejectionMessage = "Draft in state ${entity.syncState} cannot be synced directly.",
      )
    }

    // Decrypt and verify AES-256-GCM + AAD BEFORE marking pending or transmitting.
    val decrypted = when (val read = draftRepository.decryptEntity(entity)) {
      is DraftReadResult.Success -> read.draft
      is DraftReadResult.IntegrityFailure -> {
        draftRepository.markRejectedEncrypted(
          entity = entity,
          rejectionCode = "LOCAL_INTEGRITY_FAILURE",
          rejectionMessage = read.reason,
        )
        return DraftSyncResult.Rejected(
          clientOperationId = entity.clientOperationId,
          rejectionCode = "LOCAL_INTEGRITY_FAILURE",
          rejectionMessage = read.reason,
        )
      }
      DraftReadResult.NotFound -> {
        return DraftSyncResult.BlockedIdentityMismatch(
          clientOperationId = entity.clientOperationId,
          reason = "Draft disappeared before sync.",
        )
      }
    }

    val updated = draftDao.markPendingAndIncrementAttempt(
      clientOperationId = entity.clientOperationId,
      ownerUid = activeUid,
      schoolId = activeSchoolId,
      syncState = SyncState.PENDING_SYNC,
      updatedAtEpochMs = nowEpochMsProvider(),
    )
    if (updated != 1) {
      return DraftSyncResult.BlockedIdentityMismatch(
        clientOperationId = entity.clientOperationId,
        reason = "Draft could not transition to PENDING_SYNC (concurrent update or already SYNCED).",
      )
    }
    val nextAttemptCount = entity.attemptCount + 1

    val request = DraftRemoteWriteRequest(
      clientOperationId = decrypted.clientOperationId, // Immutable across ALL retries.
      ownerUid = decrypted.ownerUid,
      schoolId = decrypted.schoolId,
      academicYearId = decrypted.academicYearId,
      entityType = decrypted.entityType,
      payloadJson = decrypted.payloadJson,
      baseVersion = decrypted.baseVersion,
    )

    val response = try {
      remoteWriter.submitDraftIdempotently(request)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      val firestoreEx = FirestoreErrorHandler.extractFirestoreException(e)
      if (firestoreEx != null && !FirestoreErrorHandler.isTransientError(firestoreEx.code)) {
        DraftRemoteWriteResponse.Rejected(
          code = firestoreEx.code.name,
          message = firestoreEx.message ?: "Server rejected operation.",
        )
      } else {
        DraftRemoteWriteResponse.TransientFailure(
          code = firestoreEx?.code?.name ?: "NETWORK_OR_UNKNOWN",
          message = e.message ?: "Transient sync failure; will retry with same clientOperationId.",
        )
      }
    }

    return when (response) {
      is DraftRemoteWriteResponse.Confirmed -> {
        draftDao.markSynced(
          clientOperationId = entity.clientOperationId,
          ownerUid = activeUid,
          schoolId = activeSchoolId,
          serverConfirmedAtEpochMs = response.serverConfirmedAtEpochMs,
          updatedAtEpochMs = nowEpochMsProvider(),
        )
        DraftSyncResult.Synced(
          clientOperationId = entity.clientOperationId,
          serverConfirmedAtEpochMs = response.serverConfirmedAtEpochMs,
          wasDuplicateOnServer = response.wasDuplicate,
        )
      }

      is DraftRemoteWriteResponse.Rejected -> {
        draftRepository.markRejectedEncrypted(
          entity = entity,
          rejectionCode = response.code,
          rejectionMessage = response.message,
        )
        DraftSyncResult.Rejected(
          clientOperationId = entity.clientOperationId,
          rejectionCode = response.code,
          rejectionMessage = response.message,
        )
      }

      is DraftRemoteWriteResponse.TransientFailure -> {
        // Remains in PENDING_SYNC with identical immutable clientOperationId.
        DraftSyncResult.RetryingLater(
          clientOperationId = entity.clientOperationId,
          reasonCode = response.code,
          message = response.message,
          attemptCount = nextAttemptCount,
        )
      }
    }
  }
}
