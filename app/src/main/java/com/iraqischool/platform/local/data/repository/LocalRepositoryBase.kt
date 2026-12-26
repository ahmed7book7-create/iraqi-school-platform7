package com.iraqischool.platform.local.data.repository

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import android.util.Log
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import kotlinx.coroutines.CancellationException

/**
 * Standardized outcome wrapper for all P2.1+ Local-First repositories.
 */
sealed interface LocalRepositoryResult<out T> {
  data class Success<T>(val data: T) : LocalRepositoryResult<T>
  data class Denied(val decision: LocalAccessDecision.Denied) : LocalRepositoryResult<Nothing>
  data class ValidationError(val messageAr: String) : LocalRepositoryResult<Nothing>
  data class NotFound(val messageAr: String) : LocalRepositoryResult<Nothing>
  data class Failure(val messageAr: String, val cause: Throwable? = null) : LocalRepositoryResult<Nothing>
}

/**
 * Safe Arabic user messages for database failures in the Repository layer.
 * Aligned verbatim with P0.1 [com.iraqischool.platform.local.ui.LocalErrorHandler].
 */
object LocalRepositoryMessages {
  const val DEFAULT_TAG = "IraqiSchoolRepo"
  const val CONSTRAINT_ERROR_AR =
    "تعذّر إتمام العملية بسبب تعارض في البيانات أو ارتباط هذا السجل بسجلات أخرى."
  const val DATABASE_ERROR_AR =
    "تعذّر إتمام العملية على قاعدة البيانات المحلية. لم تتضرر بياناتك، يرجى المحاولة مجدداً."
}

private val defaultRepoLogger: (tag: String, message: String, throwable: Throwable) -> Unit =
  { tag, message, error ->
    try {
      Log.e(tag, message, error)
    } catch (_: RuntimeException) {
      // Pure JVM unit tests where android.util.Log is not shadowed/mocked.
    }
  }

@Volatile
internal var repositoryDiagnosticLogger: (tag: String, message: String, throwable: Throwable) -> Unit =
  defaultRepoLogger

internal fun resetRepositoryDiagnosticLogger() {
  repositoryDiagnosticLogger = defaultRepoLogger
}

/**
 * Executes a Room/DAO operation with explicit handling for [SQLiteConstraintException] and
 * [SQLiteException], guaranteed [CancellationException] propagation, and zero silent swallowing.
 *
 * - Never leaks raw SQL, stack traces, or exception class names in `messageAr`.
 * - Preserves `cause` on [LocalRepositoryResult.Failure] so ViewModel `LocalErrorHandler.toBanner`
 *   classifies errors consistently (`CONSTRAINT` / `DATABASE`).
 */
internal suspend fun <T> runSafeDbWrite(
  operation: String,
  constraintMessageAr: String = LocalRepositoryMessages.CONSTRAINT_ERROR_AR,
  databaseErrorMessageAr: String = LocalRepositoryMessages.DATABASE_ERROR_AR,
  onConstraint: ((SQLiteConstraintException) -> LocalRepositoryResult<T>)? = null,
  block: suspend () -> LocalRepositoryResult<T>,
): LocalRepositoryResult<T> = try {
  block()
} catch (e: CancellationException) {
  throw e
} catch (e: SQLiteConstraintException) {
  repositoryDiagnosticLogger(
    LocalRepositoryMessages.DEFAULT_TAG,
    "op=$operation category=CONSTRAINT type=${e.javaClass.simpleName}",
    e,
  )
  onConstraint?.invoke(e) ?: LocalRepositoryResult.Failure(constraintMessageAr, e)
} catch (e: SQLiteException) {
  repositoryDiagnosticLogger(
    LocalRepositoryMessages.DEFAULT_TAG,
    "op=$operation category=DATABASE type=${e.javaClass.simpleName}",
    e,
  )
  LocalRepositoryResult.Failure(databaseErrorMessageAr, e)
}

/**
 * Safely writes a non-critical audit trail row after the primary decision/mutation without
 * crashing or masking an already-committed primary write. Still re-throws [CancellationException]
 * and logs diagnostics on failure.
 */
internal suspend fun safeAuditWrite(
  operation: String,
  block: suspend () -> Unit,
) {
  try {
    block()
  } catch (e: CancellationException) {
    throw e
  } catch (e: SQLiteConstraintException) {
    repositoryDiagnosticLogger(
      LocalRepositoryMessages.DEFAULT_TAG,
      "op=$operation category=CONSTRAINT type=${e.javaClass.simpleName}",
      e,
    )
  } catch (e: SQLiteException) {
    repositoryDiagnosticLogger(
      LocalRepositoryMessages.DEFAULT_TAG,
      "op=$operation category=DATABASE type=${e.javaClass.simpleName}",
      e,
    )
  }
}

/**
 * Shared RBAC helper injected into every Local-First module repository so authorization
 * is ALWAYS verified inside the Repository layer (never UI-only).
 */
interface LocalAuthorizationGuard {
  fun check(
    actorRole: SchoolRole,
    module: SchoolModule,
    action: ModuleAction,
  ): LocalAccessDecision = LocalPermissionPolicy.evaluate(actorRole, module, action)
}

object DefaultLocalAuthorizationGuard : LocalAuthorizationGuard
