package com.iraqischool.platform.core.audit

import com.google.firebase.firestore.FieldValue
import com.iraqischool.platform.core.firestore.FirestoreErrorHandler
import com.iraqischool.platform.core.firestore.FirestoreInstanceManager
import com.iraqischool.platform.core.firestore.FirestorePaths
import com.iraqischool.platform.core.firestore.OperationType
import com.iraqischool.platform.core.firestore.awaitTask
import com.iraqischool.platform.core.model.ActivityLogRecord
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.security.InputValidators
import java.util.UUID

/**
 * Writes append-only operational activity records (`source = "CLIENT_APP"`) under
 * `/schools/{schoolId}/activityLogs/{logId}`.
 *
 * IMPORTANT SECURITY DISCLOSURE:
 * Client-generated activity logs are NOT tamper-proof forensic logs. A compromised client
 * can omit or alter its own operational notes prior to submission. Authoritative security
 * and server timestamps are enforced by Firestore Rules.
 */
class ActivityLogger(
  private val firestoreInstanceManager: FirestoreInstanceManager,
) {
  /**
   * Builds a strictly validated activity log map matching firestore.rules `isValidActivityLog`.
   */
  fun buildCreateMap(
    actorUid: String,
    actorRole: SchoolRole,
    action: String,
    operationId: String,
    entityType: String,
    entityId: String,
    summary: String? = null,
  ): Map<String, Any> {
    require(InputValidators.isValidId(actorUid)) { "Invalid actorUid." }
    require(InputValidators.isValidActivityAction(action)) { "Invalid activity action." }
    require(InputValidators.isValidOperationId(operationId)) { "Invalid operationId." }
    require(InputValidators.isValidEntityType(entityType)) { "Invalid entityType." }
    require(InputValidators.isValidId(entityId)) { "Invalid entityId." }
    require(InputValidators.isValidSummary(summary)) { "Activity summary exceeds max length." }

    return buildMap {
      put("actorUid", actorUid)
      put("actorRole", actorRole.name)
      put("action", action.trim())
      put("operationId", operationId)
      put("entityType", entityType.trim())
      put("entityId", entityId)
      summary?.trim()?.takeIf { it.isNotEmpty() }?.let { put("summary", it) }
      put("source", ActivityLogRecord.SOURCE_CLIENT_APP)
      put("createdAt", FieldValue.serverTimestamp())
    }
  }

  /**
   * Deterministic log ID derived from `operationId` when supplied so retries remain idempotent.
   */
  fun deterministicLogId(operationId: String, action: String): String {
    val sanitizedAction = action.lowercase().replace(Regex("[^a-z0-9_\\-]"), "_").take(32)
    val sanitizedOp = operationId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
    return "log_${sanitizedOp}_${sanitizedAction}".take(InputValidators.ID_MAX_LEN)
  }

  suspend fun logActivity(
    schoolId: String,
    actorUid: String,
    actorRole: SchoolRole,
    action: String,
    entityType: String,
    entityId: String,
    operationId: String = UUID.randomUUID().toString(),
    summary: String? = null,
  ): Result<String> {
    val logId = deterministicLogId(operationId, action)
    val path = FirestorePaths.schoolActivityLog(schoolId, logId)
    return try {
      val db = firestoreInstanceManager.requireInstance()
      val payload = buildCreateMap(
        actorUid = actorUid,
        actorRole = actorRole,
        action = action,
        operationId = operationId,
        entityType = entityType,
        entityId = entityId,
        summary = summary,
      )
      db.document(path).set(payload).awaitTask()
      Result.success(logId)
    } catch (e: kotlinx.coroutines.CancellationException) {
      throw e
    } catch (e: Throwable) {
      FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }
}
