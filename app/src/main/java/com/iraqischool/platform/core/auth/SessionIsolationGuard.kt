package com.iraqischool.platform.core.auth

import android.content.Context
import android.util.Log
import com.iraqischool.platform.core.firestore.FirestoreInstanceManager
import com.iraqischool.platform.core.firestore.FirestoreLifecycleController
import com.iraqischool.platform.core.sync.PendingWritesOutcome
import com.iraqischool.platform.core.sync.TeardownReport
import com.iraqischool.platform.core.sync.TeardownStatus
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Abstraction for wiping sensitive local drafts during sign-out or session recovery.
 */
interface LocalDraftWiper {
  suspend fun countUnsyncedDrafts(ownerUid: String?): Int
  suspend fun purgeDraftsForUser(ownerUid: String)
  suspend fun purgeAllDrafts()
}

enum class SessionGateDecision {
  ALLOW,
  REQUIRE_WIPE_RECOVERY,
  REQUIRE_ACCOUNT_SWITCH_TEARDOWN,
  REQUIRE_SCHOOL_SWITCH_TEARDOWN,
  REQUIRE_SIGN_IN,
}

/**
 * Enforces strict multi-account and multi-school isolation with a fail-closed cold-start gate
 * and the approved teardown sequence (Amendment 4):
 *
 * 1. Block new operations immediately.
 * 2. Persist `wipePending = true` before wiping (crash-safe fail-closed).
 * 3. Count unsynced local drafts for transparent reporting.
 * 4. Run `waitForPendingWrites()` with explicit timeout BEFORE `terminate()`.
 *    Timeout/failure is recorded as `INDETERMINATE_PENDING_WRITES` (never silently lost).
 * 5. Purge local drafts when in Shared Device Mode (default) or on explicit forced wipe.
 * 6. Clear temporary cache files in app `cacheDir`.
 * 7. Clear DataStore session markers (`wipePending = false` ONLY after successful purge).
 * 8. Clear Credential Manager state and call `FirebaseAuth.signOut()` (for sign-out/account switch).
 */
class SessionIsolationGuard(
  private val sessionStore: SessionStateStore,
  private val firestoreController: FirestoreLifecycleController,
  private val authController: AuthSessionController,
  private val localDraftWiper: LocalDraftWiper,
  private val cacheDirProvider: () -> File,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  private val teardownMutex = Mutex()
  private val sessionOpenFlag = AtomicBoolean(false)

  val isSessionOpen: Boolean
    get() = sessionOpenFlag.get() && firestoreController.isAcceptingOperations

  suspend fun evaluateSessionGate(
    requestedUid: String?,
    requestedSchoolId: String?,
  ): SessionGateDecision {
    val meta = sessionStore.readSnapshot()
    if (meta.wipePending) return SessionGateDecision.REQUIRE_WIPE_RECOVERY
    if (requestedUid.isNullOrBlank()) return SessionGateDecision.REQUIRE_SIGN_IN
    if (!meta.lastAuthorizedUid.isNullOrBlank() && meta.lastAuthorizedUid != requestedUid) {
      return SessionGateDecision.REQUIRE_ACCOUNT_SWITCH_TEARDOWN
    }
    if (!meta.lastAuthorizedSchoolId.isNullOrBlank() &&
      !requestedSchoolId.isNullOrBlank() &&
      meta.lastAuthorizedSchoolId != requestedSchoolId
    ) {
      return SessionGateDecision.REQUIRE_SCHOOL_SWITCH_TEARDOWN
    }
    return SessionGateDecision.ALLOW
  }

  /**
   * Authorizes and opens a session ONLY when `wipePending` is false and there is no
   * lingering mismatched account/school marker.
   */
  suspend fun openAuthorizedSession(uid: String, schoolId: String?): Boolean {
    val decision = evaluateSessionGate(uid, schoolId)
    if (decision != SessionGateDecision.ALLOW) {
      sessionOpenFlag.set(false)
      return false
    }
    sessionStore.recordAuthorizedSession(uid = uid, schoolId = schoolId)
    firestoreController.reopenSession()
    sessionOpenFlag.set(true)
    return true
  }

  /**
   * Performs the full fail-closed sign-out / account-switch teardown.
   */
  suspend fun signOutAndIsolate(
    context: Context,
    forcePurgeAllDrafts: Boolean = false,
    waitTimeoutMs: Long = FirestoreInstanceManager.DEFAULT_WAIT_PENDING_WRITES_TIMEOUT_MS,
  ): TeardownReport = executeTeardown(
    context = context,
    clearAuthAndCredentials = true,
    forcePurgeAllDrafts = forcePurgeAllDrafts,
    reopenAfterTeardown = false,
    waitTimeoutMs = waitTimeoutMs,
  )

  /**
   * Isolates memory/Firestore state when switching the active school under the same user.
   */
  suspend fun switchSchoolAndIsolate(
    context: Context,
    newSchoolId: String,
    waitTimeoutMs: Long = FirestoreInstanceManager.DEFAULT_WAIT_PENDING_WRITES_TIMEOUT_MS,
  ): TeardownReport {
    val uid = authController.currentUid
    val report = executeTeardown(
      context = context,
      clearAuthAndCredentials = false,
      forcePurgeAllDrafts = false,
      reopenAfterTeardown = true,
      waitTimeoutMs = waitTimeoutMs,
    )
    if (report.status != TeardownStatus.FAILED_WIPE_PENDING && !uid.isNullOrBlank()) {
      sessionStore.recordAuthorizedSession(uid = uid, schoolId = newSchoolId)
      sessionOpenFlag.set(true)
    }
    return report
  }

  /**
   * Recovers a session stuck in `wipePending = true` on cold start by wiping all local state
   * before allowing any new sign-in.
   */
  suspend fun runWipePendingRecovery(
    context: Context,
    waitTimeoutMs: Long = FirestoreInstanceManager.DEFAULT_WAIT_PENDING_WRITES_TIMEOUT_MS,
  ): TeardownReport = executeTeardown(
    context = context,
    clearAuthAndCredentials = true,
    forcePurgeAllDrafts = true,
    reopenAfterTeardown = false,
    waitTimeoutMs = waitTimeoutMs,
  )

  private suspend fun executeTeardown(
    context: Context,
    clearAuthAndCredentials: Boolean,
    forcePurgeAllDrafts: Boolean,
    reopenAfterTeardown: Boolean,
    waitTimeoutMs: Long,
  ): TeardownReport = teardownMutex.withLock {
    withContext(NonCancellable) {
      // Step 1: Stop accepting any new operations immediately.
      sessionOpenFlag.set(false)
      firestoreController.beginClosing()

      val preMeta = sessionStore.readSnapshot()
      val departingUid = preMeta.lastAuthorizedUid ?: authController.currentUid

      // Step 2: Persist fail-closed marker BEFORE wiping so a crash mid-wipe locks next launch.
      sessionStore.markWipePending(true)

      // Step 3: Count unsynced local drafts before teardown.
      val unsyncedCount = try {
        localDraftWiper.countUnsyncedDrafts(departingUid)
      } catch (e: Exception) {
        Log.w(TAG, "Unable to count unsynced drafts before teardown.", e)
        0
      }

      // Step 4: waitForPendingWrites() with timeout BEFORE terminate().
      val pendingOutcome = firestoreController.awaitPendingWritesAndTerminate(waitTimeoutMs)
      val hasIndeterminate = pendingOutcome == PendingWritesOutcome.INDETERMINATE_PENDING_WRITES

      // Step 5: Purge local drafts per Shared Device Mode (default TRUE) or forced wipe.
      val shouldPurgeAll = forcePurgeAllDrafts || preMeta.wipePending || preMeta.sharedDeviceMode
      var draftsPurged = false
      var purgeError: String? = null
      try {
        when {
          shouldPurgeAll -> {
            localDraftWiper.purgeAllDrafts()
            draftsPurged = true
          }
          clearAuthAndCredentials && !departingUid.isNullOrBlank() -> {
            // Even on personal devices, explicit sign-out keeps drafts strictly keyed by ownerUid
            // only if not in shared mode; we never expose them to another UID.
            draftsPurged = false
          }
          else -> {
            draftsPurged = false
          }
        }
      } catch (e: Exception) {
        purgeError = e.message ?: e.javaClass.simpleName
        Log.e(TAG, "Failed to purge local Room drafts during teardown.", e)
      }

      // Step 6: Clear temporary cache directory.
      val cacheCleared = clearTempCacheSafely(cacheDirProvider())

      // Step 7: Clear DataStore markers ONLY if purge did not fail.
      val wipeFailed = shouldPurgeAll && !draftsPurged
      if (!wipeFailed) {
        sessionStore.clearSessionMarkersAfterTeardown(
          teardownAtEpochMs = nowEpochMsProvider(),
          hasIndeterminatePendingWrites = hasIndeterminate,
          preserveSharedDeviceMode = true,
        )
      } else {
        sessionStore.recordIndeterminatePendingWrites(hasIndeterminate)
      }

      // Step 8: Clear Credential Manager & sign out from Firebase Auth.
      var credentialsCleared = false
      var authSignedOut = false
      if (clearAuthAndCredentials) {
        val cleared = authController.clearCredentialsAndSignOut(context)
        credentialsCleared = cleared
        authSignedOut = authController.currentUid == null
      }

      if (reopenAfterTeardown && !wipeFailed) {
        firestoreController.reopenSession()
      }

      val finalStatus = when {
        wipeFailed -> TeardownStatus.FAILED_WIPE_PENDING
        hasIndeterminate -> TeardownStatus.COMPLETED_INDETERMINATE_WRITES
        else -> TeardownStatus.COMPLETED_CONFIRMED
      }

      TeardownReport(
        status = finalStatus,
        pendingWritesOutcome = pendingOutcome,
        unsyncedDraftCountAtStart = unsyncedCount,
        draftsPurged = draftsPurged,
        tempCacheCleared = cacheCleared,
        credentialsCleared = credentialsCleared,
        authSignedOut = authSignedOut,
        diagnosticMessage = purgeError,
      )
    }
  }

  private fun clearTempCacheSafely(cacheDir: File): Boolean =
    try {
      if (!cacheDir.exists()) return true
      val children = cacheDir.listFiles() ?: return true
      children.all { it.deleteRecursively() }
    } catch (e: Exception) {
      Log.w(TAG, "Failed to clear temp cache directory.", e)
      false
    }

  companion object {
    private const val TAG = "SessionIsolationGuard"
  }
}
