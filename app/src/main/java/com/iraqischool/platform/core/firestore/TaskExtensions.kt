package com.iraqischool.platform.core.firestore

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Awaits a Play Services [Task] using structured coroutine cancellation without requiring
 * an extra unbundled `kotlinx-coroutines-play-services` dependency.
 */
suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
  addOnCompleteListener { task ->
    if (task.isCanceled) {
      continuation.cancel()
    } else {
      val exception = task.exception
      if (exception != null) {
        continuation.resumeWithException(exception)
      } else {
        @Suppress("UNCHECKED_CAST")
        continuation.resume(task.result as T)
      }
    }
  }
}
