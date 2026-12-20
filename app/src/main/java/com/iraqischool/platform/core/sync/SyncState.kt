package com.iraqischool.platform.core.sync

/**
 * The four approved synchronization states for allowed local drafts.
 */
enum class SyncState {
  /** Saved locally in encrypted Room only; not yet queued/submitted. */
  LOCAL,

  /** Queued or currently in-flight to the server; immutable clientOperationId is retained. */
  PENDING_SYNC,

  /** Confirmed by the server with a real `serverConfirmedAt` timestamp. */
  SYNCED,

  /** Explicitly rejected by the server (e.g. validation error, permission denied, version conflict). */
  REJECTED;

  fun canTransitionTo(target: SyncState): Boolean =
    when (this) {
      LOCAL -> target == PENDING_SYNC || target == REJECTED
      PENDING_SYNC -> target == SYNCED || target == REJECTED || target == PENDING_SYNC
      SYNCED -> false // Terminal once confirmed by server.
      REJECTED -> target == LOCAL // Explicit user edit/re-open resets to LOCAL (new operationId if re-authored).
    }

  companion object {
    fun fromWireValue(value: String?): SyncState =
      entries.firstOrNull { it.name == value } ?: LOCAL
  }
}

/**
 * Explicit allowlist of draft types permitted inside local encrypted Room storage.
 * Financial data, permissions/memberships, invites, pilotGrants, activityLogs,
 * and approved/locked grades are STRICTLY excluded from Room.
 */
enum class DraftEntityType {
  ATTENDANCE_DRAFT,
  GRADE_DRAFT,
  TASK_DRAFT,
  LESSON_PLAN_DRAFT,
  QUESTION_DRAFT,
  CORRESPONDENCE_DRAFT;

  companion object {
    fun fromWireValue(value: String?): DraftEntityType? =
      entries.firstOrNull { it.name == value }
  }
}

/**
 * Result of calling `waitForPendingWrites()` with an explicit timeout prior to `terminate()`.
 * A timeout/failure is NEVER silently treated as completed or discarded.
 */
enum class PendingWritesOutcome {
  NO_ACTIVE_INSTANCE,
  CONFIRMED,
  INDETERMINATE_PENDING_WRITES,
}

enum class TeardownStatus {
  COMPLETED_CONFIRMED,
  COMPLETED_INDETERMINATE_WRITES,
  FAILED_WIPE_PENDING,
}

data class TeardownReport(
  val status: TeardownStatus,
  val pendingWritesOutcome: PendingWritesOutcome,
  val unsyncedDraftCountAtStart: Int,
  val draftsPurged: Boolean,
  val tempCacheCleared: Boolean,
  val credentialsCleared: Boolean,
  val authSignedOut: Boolean,
  val diagnosticMessage: String? = null,
)

data class SyncStatusSnapshot(
  val localCount: Int = 0,
  val pendingSyncCount: Int = 0,
  val syncedCount: Int = 0,
  val rejectedCount: Int = 0,
  val lastConfirmedAtEpochMs: Long? = null,
  val hasIndeterminatePendingWrites: Boolean = false,
) {
  val totalUnsyncedCount: Int
    get() = localCount + pendingSyncCount + rejectedCount
}

sealed interface DraftSyncResult {
  data class Synced(
    val clientOperationId: String,
    val serverConfirmedAtEpochMs: Long,
    val wasDuplicateOnServer: Boolean,
  ) : DraftSyncResult

  data class RetryingLater(
    val clientOperationId: String,
    val reasonCode: String,
    val message: String,
    val attemptCount: Int,
  ) : DraftSyncResult

  data class Rejected(
    val clientOperationId: String,
    val rejectionCode: String,
    val rejectionMessage: String,
  ) : DraftSyncResult

  data class BlockedIdentityMismatch(
    val clientOperationId: String,
    val reason: String,
  ) : DraftSyncResult

  data class BlockedSessionClosing(
    val clientOperationId: String,
  ) : DraftSyncResult
}
