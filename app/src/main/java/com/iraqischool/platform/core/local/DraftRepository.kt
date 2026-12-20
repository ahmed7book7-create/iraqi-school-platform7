package com.iraqischool.platform.core.local

import android.util.Log
import com.iraqischool.platform.core.auth.LocalDraftWiper
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.security.InputValidators
import com.iraqischool.platform.core.sync.DraftEntityType
import com.iraqischool.platform.core.sync.SyncState
import com.iraqischool.platform.core.sync.SyncStatusSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class DraftPersistenceBlockedException(message: String) : IllegalStateException(message)

data class DecryptedDraftRecord(
  val clientOperationId: String,
  val ownerUid: String,
  val schoolId: String,
  val academicYearId: String,
  val entityType: DraftEntityType,
  val payloadJson: String,
  val baseVersion: Int?,
  val syncState: SyncState,
  val serverConfirmedAtEpochMs: Long?,
  val rejectionCode: String?,
  val rejectionMessage: String?,
  val attemptCount: Int,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

sealed interface DraftReadResult {
  data class Success(val draft: DecryptedDraftRecord) : DraftReadResult
  data object NotFound : DraftReadResult
  data class IntegrityFailure(
    val clientOperationId: String,
    val reason: String,
  ) : DraftReadResult
}

/**
 * Encrypted draft repository implementing:
 * 1. Shared Device Mode default-off (refuses local persistence when `sharedDeviceMode == true`).
 * 2. Explicit 6-type draft allowlist + data-minimization & forbidden-key guards.
 * 3. Single-generation immutable `clientOperationId` retained across all sync retries.
 * 4. AES-256-GCM encryption with AAD bound to `ownerUid|schoolId|clientOperationId|entityType`.
 * 5. Fail-closed decryption (tampering or AAD mismatch never returns raw or forged bytes).
 */
class DraftRepository(
  private val draftDao: DraftDao,
  private val cipher: DraftPayloadCipher,
  private val sessionStore: SessionStateStore,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
  private val operationIdGenerator: () -> String = { UUID.randomUUID().toString() },
) : LocalDraftWiper {

  fun observeStatusInScope(ownerUid: String, schoolId: String): Flow<SyncStatusSnapshot> =
    draftDao.observeDraftsInScope(ownerUid, schoolId).map { rows ->
      var local = 0
      var pending = 0
      var synced = 0
      var rejected = 0
      var lastConfirmed: Long? = null
      for (row in rows) {
        when (row.syncState) {
          SyncState.LOCAL -> local++
          SyncState.PENDING_SYNC -> pending++
          SyncState.SYNCED -> {
            synced++
            val ts = row.serverConfirmedAtEpochMs
            if (ts != null && (lastConfirmed == null || ts > lastConfirmed)) {
              lastConfirmed = ts
            }
          }
          SyncState.REJECTED -> rejected++
        }
      }
      SyncStatusSnapshot(
        localCount = local,
        pendingSyncCount = pending,
        syncedCount = synced,
        rejectedCount = rejected,
        lastConfirmedAtEpochMs = lastConfirmed,
      )
    }

  /**
   * Saves a brand-new encrypted draft with a freshly generated immutable `clientOperationId`.
   * Fails closed if Shared Device Mode is active or if the payload violates minimization rules.
   */
  suspend fun createDraft(
    ownerUid: String,
    schoolId: String,
    academicYearId: String,
    entityType: DraftEntityType,
    payloadJson: String,
    baseVersion: Int? = null,
  ): Result<String> {
    if (sessionStore.readSnapshot().sharedDeviceMode) {
      return Result.failure(
        DraftPersistenceBlockedException(
          "Local draft persistence is disabled in Shared Device Mode."
        )
      )
    }
    if (!InputValidators.isValidId(ownerUid) ||
      !InputValidators.isValidId(schoolId) ||
      !InputValidators.isValidId(academicYearId)
    ) {
      return Result.failure(IllegalArgumentException("Invalid ownerUid, schoolId, or academicYearId."))
    }
    val payloadCheck = InputValidators.validateDraftPayload(payloadJson)
    if (payloadCheck.isFailure) return Result.failure(payloadCheck.exceptionOrNull()!!)

    val clientOperationId = operationIdGenerator()
    require(InputValidators.isValidOperationId(clientOperationId)) {
      "Generated clientOperationId does not match valid ID constraints."
    }
    val aad = DraftPayloadCipher.buildDraftAad(ownerUid, schoolId, clientOperationId, entityType)
    val encryptedPayload = cipher.encrypt(payloadJson, aad)
    val now = nowEpochMsProvider()
    val entity = DraftEntity(
      clientOperationId = clientOperationId,
      ownerUid = ownerUid,
      schoolId = schoolId,
      academicYearId = academicYearId,
      entityType = entityType,
      encryptedPayloadBase64 = encryptedPayload,
      baseVersion = baseVersion,
      syncState = SyncState.LOCAL,
      serverConfirmedAtEpochMs = null,
      rejectionCode = null,
      encryptedRejectionMessageBase64 = null,
      attemptCount = 0,
      createdAtEpochMs = now,
      updatedAtEpochMs = now,
    )
    return try {
      draftDao.insertDraft(entity)
      Result.success(clientOperationId)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Updates content ONLY for a `LOCAL` or `REJECTED` draft, keeping its immutable `clientOperationId`.
   * Re-encrypts with a fresh IV and the same AAD binding.
   */
  suspend fun updateDraftContent(
    clientOperationId: String,
    ownerUid: String,
    schoolId: String,
    payloadJson: String,
    baseVersion: Int? = null,
  ): Result<Unit> {
    if (sessionStore.readSnapshot().sharedDeviceMode) {
      return Result.failure(
        DraftPersistenceBlockedException(
          "Local draft persistence is disabled in Shared Device Mode."
        )
      )
    }
    val payloadCheck = InputValidators.validateDraftPayload(payloadJson)
    if (payloadCheck.isFailure) return Result.failure(payloadCheck.exceptionOrNull()!!)

    val existing = draftDao.getByIdInScope(clientOperationId, ownerUid, schoolId)
      ?: return Result.failure(NoSuchElementException("Draft not found in current account/school scope."))

    if (existing.syncState != SyncState.LOCAL && existing.syncState != SyncState.REJECTED) {
      return Result.failure(
        IllegalStateException("Cannot edit draft while in state ${existing.syncState}.")
      )
    }
    val aad = DraftPayloadCipher.buildDraftAad(
      ownerUid = existing.ownerUid,
      schoolId = existing.schoolId,
      clientOperationId = existing.clientOperationId,
      entityType = existing.entityType,
    )
    val encryptedPayload = cipher.encrypt(payloadJson, aad)
    val updatedRows = draftDao.updateDraftContentInScope(
      clientOperationId = existing.clientOperationId,
      ownerUid = existing.ownerUid,
      schoolId = existing.schoolId,
      encryptedPayloadBase64 = encryptedPayload,
      baseVersion = baseVersion ?: existing.baseVersion,
      updatedAtEpochMs = nowEpochMsProvider(),
    )
    return if (updatedRows == 1) {
      Result.success(Unit)
    } else {
      Result.failure(IllegalStateException("Draft state changed concurrently; update aborted."))
    }
  }

  suspend fun readDraft(
    clientOperationId: String,
    ownerUid: String,
    schoolId: String,
  ): DraftReadResult {
    val entity = draftDao.getByIdInScope(clientOperationId, ownerUid, schoolId)
      ?: return DraftReadResult.NotFound
    return decryptEntity(entity)
  }

  internal fun decryptEntity(entity: DraftEntity): DraftReadResult {
    return try {
      val payloadAad = DraftPayloadCipher.buildDraftAad(
        ownerUid = entity.ownerUid,
        schoolId = entity.schoolId,
        clientOperationId = entity.clientOperationId,
        entityType = entity.entityType,
      )
      val payloadJson = cipher.decrypt(entity.encryptedPayloadBase64, payloadAad)
      val rejectionMessage = entity.encryptedRejectionMessageBase64?.let { encodedMsg ->
        val rejAad = DraftPayloadCipher.buildRejectionAad(
          ownerUid = entity.ownerUid,
          schoolId = entity.schoolId,
          clientOperationId = entity.clientOperationId,
          entityType = entity.entityType,
        )
        cipher.decrypt(encodedMsg, rejAad)
      }
      DraftReadResult.Success(
        DecryptedDraftRecord(
          clientOperationId = entity.clientOperationId,
          ownerUid = entity.ownerUid,
          schoolId = entity.schoolId,
          academicYearId = entity.academicYearId,
          entityType = entity.entityType,
          payloadJson = payloadJson,
          baseVersion = entity.baseVersion,
          syncState = entity.syncState,
          serverConfirmedAtEpochMs = entity.serverConfirmedAtEpochMs,
          rejectionCode = entity.rejectionCode,
          rejectionMessage = rejectionMessage,
          attemptCount = entity.attemptCount,
          createdAtEpochMs = entity.createdAtEpochMs,
          updatedAtEpochMs = entity.updatedAtEpochMs,
        )
      )
    } catch (e: Exception) {
      Log.e(TAG, "Draft decryption/AAD verification failed for ${entity.clientOperationId}.", e)
      DraftReadResult.IntegrityFailure(
        clientOperationId = entity.clientOperationId,
        reason = "Ciphertext authentication failed (${e.javaClass.simpleName}).",
      )
    }
  }

  suspend fun markRejectedEncrypted(
    entity: DraftEntity,
    rejectionCode: String,
    rejectionMessage: String,
  ): Int {
    val rejAad = DraftPayloadCipher.buildRejectionAad(
      ownerUid = entity.ownerUid,
      schoolId = entity.schoolId,
      clientOperationId = entity.clientOperationId,
      entityType = entity.entityType,
    )
    val encryptedMessage = cipher.encrypt(rejectionMessage.take(300), rejAad)
    return draftDao.markRejected(
      clientOperationId = entity.clientOperationId,
      ownerUid = entity.ownerUid,
      schoolId = entity.schoolId,
      rejectionCode = rejectionCode.take(64),
      encryptedRejectionMessageBase64 = encryptedMessage,
      updatedAtEpochMs = nowEpochMsProvider(),
    )
  }

  suspend fun getSyncableEntities(ownerUid: String, schoolId: String): List<DraftEntity> =
    draftDao.getSyncableDraftsInScope(ownerUid, schoolId)

  suspend fun purgeSyncedInScope(ownerUid: String, schoolId: String): Int =
    draftDao.purgeSyncedInScope(ownerUid, schoolId)

  override suspend fun countUnsyncedDrafts(ownerUid: String?): Int =
    if (ownerUid.isNullOrBlank()) {
      draftDao.countAllUnsynced()
    } else {
      draftDao.countUnsyncedForUser(ownerUid)
    }

  override suspend fun purgeDraftsForUser(ownerUid: String) {
    draftDao.purgeDraftsForUser(ownerUid)
  }

  override suspend fun purgeAllDrafts() {
    draftDao.purgeAllDrafts()
  }

  companion object {
    private const val TAG = "DraftRepository"
  }
}
