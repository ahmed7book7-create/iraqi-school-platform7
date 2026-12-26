package com.iraqischool.platform.local.ui

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.UserFeedbackBanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Unified error categories required across all Local-First ViewModels (P0.1).
 */
enum class LocalErrorCategory {
  VALIDATION,
  CONSTRAINT,
  DATABASE,
  UNEXPECTED,
}

data class ClassifiedLocalError(
  val category: LocalErrorCategory,
  val userMessageAr: String,
  val tone: FeedbackTone,
  val operation: String,
  val exceptionType: String,
)

/**
 * Centralized error classification, safe diagnostic logging, and single-flight coroutine runners
 * for all Local-First ViewModels.
 *
 * Guarantees:
 * - Always re-throws [CancellationException].
 * - Never swallows exceptions silently.
 * - Never exposes stack traces, SQL strings, or internal class names to users.
 * - Emits success banners ONLY after the Repository/Room block returns [LocalRepositoryResult.Success].
 * - Blocks duplicate/concurrent mutations via [AtomicBoolean] single-flight guard.
 */
object LocalErrorHandler {
  const val DEFAULT_TAG = "IraqiSchoolVM"

  const val VALIDATION_ERROR_MESSAGE_AR =
    "البيانات المدخلة غير صالحة. يرجى مراجعة الحقول ثم المحاولة مجدداً."
  const val CONSTRAINT_ERROR_MESSAGE_AR =
    "تعذّر إتمام العملية بسبب تعارض في البيانات أو ارتباط هذا السجل بسجلات أخرى."
  const val DATABASE_ERROR_MESSAGE_AR =
    "تعذّر إتمام العملية على قاعدة البيانات المحلية. لم تتضرر بياناتك، يرجى المحاولة مجدداً."
  const val UNEXPECTED_ERROR_MESSAGE_AR =
    "حدث خطأ غير متوقع أثناء تنفيذ العملية. يرجى المحاولة مجدداً."
  const val OBSERVE_ERROR_MESSAGE_AR =
    "تعذّرت قراءة البيانات من قاعدة البيانات المحلية. يرجى إعادة المحاولة."

  private val technicalMarkers = listOf(
    "Exception",
    "SQLite",
    "FOREIGN KEY",
    "UNIQUE constraint",
    "NOT NULL constraint",
    "at com.",
    "at androidx.",
    "at kotlin.",
    "java.lang.",
  )

  private val defaultLogger: (tag: String, message: String, throwable: Throwable) -> Unit =
    { tag, message, error ->
      try {
        Log.e(tag, message, error)
      } catch (_: RuntimeException) {
        // Pure JVM unit tests where android.util.Log is not mocked/shadowed.
      }
    }

  @Volatile
  var diagnosticLogger: (tag: String, message: String, throwable: Throwable) -> Unit = defaultLogger

  fun resetLogger() {
    diagnosticLogger = defaultLogger
  }

  /**
   * Classifies [error] into one of the four approved categories with a safe Arabic message.
   * Re-throws [CancellationException] immediately.
   */
  fun classify(
    error: Throwable,
    operation: String,
    isObservation: Boolean = false,
  ): ClassifiedLocalError {
    if (error is CancellationException) throw error

    val (category, message, tone) = when (error) {
      is SQLiteConstraintException -> Triple(
        LocalErrorCategory.CONSTRAINT,
        CONSTRAINT_ERROR_MESSAGE_AR,
        FeedbackTone.ERROR,
      )
      is SQLiteException -> Triple(
        LocalErrorCategory.DATABASE,
        if (isObservation) OBSERVE_ERROR_MESSAGE_AR else DATABASE_ERROR_MESSAGE_AR,
        FeedbackTone.ERROR,
      )
      is IllegalArgumentException -> Triple(
        LocalErrorCategory.VALIDATION,
        VALIDATION_ERROR_MESSAGE_AR,
        FeedbackTone.WARNING,
      )
      else -> Triple(
        LocalErrorCategory.UNEXPECTED,
        if (isObservation) OBSERVE_ERROR_MESSAGE_AR else UNEXPECTED_ERROR_MESSAGE_AR,
        FeedbackTone.ERROR,
      )
    }

    return ClassifiedLocalError(
      category = category,
      userMessageAr = message,
      tone = tone,
      operation = operation,
      exceptionType = error.javaClass.simpleName.ifBlank { "Throwable" },
    )
  }

  /**
   * Classifies [error] and logs only non-sensitive diagnostic metadata.
   */
  fun handleThrowable(
    operation: String,
    error: Throwable,
    tag: String = DEFAULT_TAG,
    isObservation: Boolean = false,
  ): ClassifiedLocalError {
    val classified = classify(error, operation, isObservation)
    // Safe diagnostic log: avoids logging PII/user input payloads.
    diagnosticLogger(
      tag,
      "op=${classified.operation} category=${classified.category.name} type=${classified.exceptionType}",
      error,
    )
    return classified
  }

  fun <T> toBanner(
    result: LocalRepositoryResult<T>,
    successMessage: String,
    operation: String,
    tag: String = DEFAULT_TAG,
  ): UserFeedbackBanner = when (result) {
    is LocalRepositoryResult.Success ->
      UserFeedbackBanner(successMessage, FeedbackTone.SUCCESS)
    is LocalRepositoryResult.Denied ->
      UserFeedbackBanner(result.decision.reasonAr, FeedbackTone.ERROR)
    is LocalRepositoryResult.ValidationError ->
      UserFeedbackBanner(sanitizeOrDefault(result.messageAr, VALIDATION_ERROR_MESSAGE_AR), FeedbackTone.WARNING)
    is LocalRepositoryResult.NotFound ->
      UserFeedbackBanner(sanitizeOrDefault(result.messageAr, VALIDATION_ERROR_MESSAGE_AR), FeedbackTone.WARNING)
    is LocalRepositoryResult.Failure -> {
      val classified = result.cause?.let { handleThrowable(operation = operation, error = it, tag = tag) }
      val fallback = classified?.userMessageAr ?: DATABASE_ERROR_MESSAGE_AR
      UserFeedbackBanner(sanitizeOrDefault(result.messageAr, fallback), FeedbackTone.ERROR)
    }
  }

  internal fun sanitizeOrDefault(message: String, fallback: String): String {
    val trimmed = message.trim()
    if (trimmed.isEmpty()) return fallback
    if (technicalMarkers.any { trimmed.contains(it, ignoreCase = false) }) return fallback
    return trimmed
  }
}

/**
 * Runs a single-flight guarded ViewModel action (e.g. role switch or multi-step operation)
 * with unified exception handling and guaranteed [CancellationException] propagation.
 *
 * Returns `false` if another guarded action is already in flight.
 */
internal fun ViewModel.launchSafeAction(
  operation: String,
  inFlightGuard: AtomicBoolean,
  onBusyChanged: (Boolean) -> Unit = {},
  onError: (ClassifiedLocalError) -> Unit,
  tag: String = LocalErrorHandler.DEFAULT_TAG,
  block: suspend () -> Unit,
): Boolean {
  if (!inFlightGuard.compareAndSet(false, true)) {
    return false
  }
  onBusyChanged(true)
  viewModelScope.launch {
    try {
      block()
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      onError(LocalErrorHandler.handleThrowable(operation = operation, error = t, tag = tag))
    } finally {
      inFlightGuard.set(false)
      onBusyChanged(false)
    }
  }
  return true
}

/**
 * Runs a single-flight guarded Repository mutation, emitting a success banner ONLY after
 * [LocalRepositoryResult.Success] is returned.
 *
 * Returns `false` if another mutation on this ViewModel is already in flight.
 */
internal fun <T> ViewModel.launchSafeMutation(
  operation: String,
  inFlightGuard: AtomicBoolean,
  successMessage: String,
  onSavingChanged: (Boolean) -> Unit = {},
  onBanner: (UserFeedbackBanner) -> Unit,
  onSuccess: (T) -> Unit = {},
  onFailure: (String) -> Unit = {},
  tag: String = LocalErrorHandler.DEFAULT_TAG,
  block: suspend () -> LocalRepositoryResult<T>,
): Boolean = launchSafeAction(
  operation = operation,
  inFlightGuard = inFlightGuard,
  onBusyChanged = onSavingChanged,
  onError = { classified ->
    onBanner(UserFeedbackBanner(classified.userMessageAr, classified.tone))
    onFailure(classified.userMessageAr)
  },
  tag = tag,
) {
  val result = block()
  val banner = LocalErrorHandler.toBanner(result, successMessage, operation, tag)
  onBanner(banner)
  if (result is LocalRepositoryResult.Success) {
    onSuccess(result.data)
  } else {
    onFailure(banner.message)
  }
}

/**
 * Runs a Room/Flow observation coroutine with safe exception handling and guaranteed
 * [CancellationException] propagation.
 */
internal fun ViewModel.launchSafeObservation(
  operation: String,
  onError: (ClassifiedLocalError) -> Unit,
  tag: String = LocalErrorHandler.DEFAULT_TAG,
  block: suspend () -> Unit,
) {
  viewModelScope.launch {
    try {
      block()
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      onError(
        LocalErrorHandler.handleThrowable(
          operation = operation,
          error = t,
          tag = tag,
          isObservation = true,
        ),
      )
    }
  }
}
