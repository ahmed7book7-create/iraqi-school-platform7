package com.iraqischool.platform.core.firestore

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.iraqischool.platform.core.sync.PendingWritesOutcome
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Abstraction for Firestore session lifecycle control so SessionIsolationGuard
 * can be thoroughly unit/Robolectric tested without hitting a live server.
 */
interface FirestoreLifecycleController {
  val isAcceptingOperations: Boolean

  fun beginClosing()

  suspend fun awaitPendingWritesAndTerminate(
    waitTimeoutMs: Long = FirestoreInstanceManager.DEFAULT_WAIT_PENDING_WRITES_TIMEOUT_MS,
  ): PendingWritesOutcome

  fun reopenSession()
}

/**
 * Manages the active [FirebaseFirestore] instance with strict security guarantees:
 * 1. ALWAYS uses [MemoryCacheSettings] (NO disk cache / NO PersistentCacheSettings).
 * 2. ALWAYS binds to the validated named database from `R.string.firestore_database_id`.
 * 3. NEVER falls back to the `(default)` database or parameterless `Firebase.firestore`.
 * 4. On sign-out / account switch / school switch: blocks new operations, calls
 *    `waitForPendingWrites()` with an explicit timeout BEFORE `terminate()`, treats
 *    timeouts/errors as INDETERMINATE (never silently lost), and drops the instance cleanly.
 */
class FirestoreInstanceManager(
  private val databaseId: String,
) : FirestoreLifecycleController {

  private val mutex = Mutex()
  private val acceptingOperationsFlag = AtomicBoolean(true)

  @Volatile
  private var currentDb: FirebaseFirestore? = null

  @Volatile
  private var lastPendingWritesOutcome: PendingWritesOutcome = PendingWritesOutcome.NO_ACTIVE_INSTANCE

  init {
    FirestoreConfig.validateDatabaseId(databaseId)
  }

  override val isAcceptingOperations: Boolean
    get() = acceptingOperationsFlag.get()

  fun getLastPendingWritesOutcome(): PendingWritesOutcome = lastPendingWritesOutcome

  /**
   * Returns an active [FirebaseFirestore] configured strictly with [MemoryCacheSettings].
   * Throws [IllegalStateException] if the session is currently closing/terminated.
   */
  suspend fun requireInstance(): FirebaseFirestore = mutex.withLock {
    check(acceptingOperationsFlag.get()) {
      "Firestore session is closing or terminated. Reopen session after account isolation finishes."
    }
    val existing = currentDb
    if (existing != null) return@withLock existing

    val freshInstance = FirebaseFirestore.getInstance(databaseId)
    val memoryOnlySettings = FirebaseFirestoreSettings.Builder()
      .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
      .build()
    try {
      freshInstance.firestoreSettings = memoryOnlySettings
    } catch (e: IllegalStateException) {
      // If Firestore was already accessed elsewhere before settings were applied,
      // log loudly and refuse to silently downgrade to default disk cache.
      Log.e(TAG, "Unable to apply MemoryCacheSettings to database '$databaseId'.", e)
      throw e
    }
    currentDb = freshInstance
    return@withLock freshInstance
  }

  override fun beginClosing() {
    acceptingOperationsFlag.set(false)
  }

  override suspend fun awaitPendingWritesAndTerminate(waitTimeoutMs: Long): PendingWritesOutcome =
    withContext(NonCancellable) {
      acceptingOperationsFlag.set(false)
      val instanceToClose = mutex.withLock {
        val db = currentDb
        currentDb = null
        db
      } ?: run {
        lastPendingWritesOutcome = PendingWritesOutcome.NO_ACTIVE_INSTANCE
        return@withContext PendingWritesOutcome.NO_ACTIVE_INSTANCE
      }

      val outcome = try {
        val completed = withTimeoutOrNull(waitTimeoutMs.coerceAtLeast(1L)) {
          instanceToClose.waitForPendingWrites().awaitTask()
          true
        }
        if (completed == true) {
          PendingWritesOutcome.CONFIRMED
        } else {
          Log.w(
            TAG,
            "waitForPendingWrites() timed out after ${waitTimeoutMs}ms. " +
              "Pending writes are INDETERMINATE; retries must preserve clientOperationId."
          )
          PendingWritesOutcome.INDETERMINATE_PENDING_WRITES
        }
      } catch (e: Throwable) {
        Log.w(
          TAG,
          "waitForPendingWrites() failed (${e.javaClass.simpleName}). " +
            "Pending writes are INDETERMINATE; retries must preserve clientOperationId.",
          e,
        )
        PendingWritesOutcome.INDETERMINATE_PENDING_WRITES
      }

      try {
        instanceToClose.terminate().awaitTask()
      } catch (e: Throwable) {
        Log.e(TAG, "Firestore terminate() reported an error during session teardown.", e)
      }

      lastPendingWritesOutcome = outcome
      outcome
    }

  override fun reopenSession() {
    acceptingOperationsFlag.set(true)
  }

  companion object {
    private const val TAG = "FirestoreInstanceMgr"
    const val DEFAULT_WAIT_PENDING_WRITES_TIMEOUT_MS = 5_000L

    fun fromContext(context: Context): FirestoreInstanceManager =
      FirestoreInstanceManager(FirestoreConfig.requireDatabaseId(context))
  }
}
