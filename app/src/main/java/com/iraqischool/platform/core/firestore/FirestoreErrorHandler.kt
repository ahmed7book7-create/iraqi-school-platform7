package com.iraqischool.platform.core.firestore

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write"),
}

data class FirestoreErrorInfo(
  val error: String,
  val code: String?,
  val operationType: OperationType,
  val path: String?,
  val userId: String?,
  val emailVerified: Boolean,
  val providerIds: List<String>,
) {
  fun toJsonString(): String {
    val providerArray = JSONArray().apply { providerIds.forEach { put(it) } }
    val authJson = JSONObject().apply {
      put("userId", userId ?: JSONObject.NULL)
      put("emailVerified", emailVerified)
      put("providerIds", providerArray)
    }
    return JSONObject().apply {
      put("error", error)
      put("code", code ?: JSONObject.NULL)
      put("operationType", operationType.value)
      put("path", path ?: JSONObject.NULL)
      put("authInfo", authJson)
    }.toString()
  }
}

object FirestoreErrorHandler {
  private const val TAG = "FirestoreError"

  fun extractFirestoreException(throwable: Throwable?): FirebaseFirestoreException? {
    var cursor = throwable
    while (cursor != null) {
      if (cursor is FirebaseFirestoreException) return cursor
      cursor = cursor.cause
    }
    return null
  }

  /**
   * Transient errors retain the same immutable `clientOperationId` and stay in `PENDING_SYNC`
   * so they can be retried safely with server-side idempotency.
   */
  fun isTransientError(code: FirebaseFirestoreException.Code?): Boolean =
    code in setOf(
      FirebaseFirestoreException.Code.UNAVAILABLE,
      FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
      FirebaseFirestoreException.Code.ABORTED,
      FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED,
      FirebaseFirestoreException.Code.INTERNAL,
    )

  /**
   * Logs structured diagnostic metadata (without leaking PII email strings or tokens).
   */
  fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
  ): FirestoreErrorInfo {
    val currentUser = try {
      Firebase.auth.currentUser
    } catch (_: Throwable) {
      null
    }
    val firestoreException = extractFirestoreException(exception)
    val info = FirestoreErrorInfo(
      error = exception.message ?: exception.javaClass.simpleName,
      code = firestoreException?.code?.name,
      operationType = operationType,
      path = path,
      userId = currentUser?.uid,
      emailVerified = currentUser?.isEmailVerified ?: false,
      providerIds = currentUser?.providerData?.map { it.providerId } ?: emptyList(),
    )
    Log.e(TAG, info.toJsonString(), exception)
    return info
  }
}
