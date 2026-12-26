package com.iraqischool.platform

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.ui.LocalErrorCategory
import com.iraqischool.platform.local.ui.LocalErrorHandler
import com.iraqischool.platform.local.ui.launchSafeMutation
import com.iraqischool.platform.local.ui.launchSafeObservation
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.UserFeedbackBanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P01ViewModelErrorHandlingTest {

  private val testDispatcher = StandardTestDispatcher()
  private val loggedEntries = mutableListOf<LoggedEntry>()

  private data class LoggedEntry(
    val tag: String,
    val message: String,
    val error: Throwable,
  )

  private class TestMutationViewModel : ViewModel() {
    val guard = AtomicBoolean(false)
    var isSaving: Boolean = false
    val savingTransitions = mutableListOf<Boolean>()
    val banners = mutableListOf<UserFeedbackBanner>()
    var successCount = 0

    fun runOp(
      operation: String,
      successMessage: String = "تم الحفظ بنجاح.",
      block: suspend () -> LocalRepositoryResult<String>,
    ): Boolean = launchSafeMutation(
      operation = operation,
      inFlightGuard = guard,
      successMessage = successMessage,
      onSavingChanged = { saving ->
        isSaving = saving
        savingTransitions.add(saving)
      },
      onBanner = { banners.add(it) },
      onSuccess = { successCount++ },
      block = block,
    )

    fun runObserve(
      operation: String,
      block: suspend () -> Unit,
    ) = launchSafeObservation(
      operation = operation,
      onError = { err -> banners.add(UserFeedbackBanner(err.userMessageAr, err.tone)) },
      block = block,
    )
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    loggedEntries.clear()
    LocalErrorHandler.diagnosticLogger = { tag, msg, err ->
      loggedEntries.add(LoggedEntry(tag, msg, err))
    }
  }

  @After
  fun tearDown() {
    LocalErrorHandler.resetLogger()
    Dispatchers.resetMain()
  }

  @Test
  fun `classify distinguishes validation, constraint, database, and unexpected errors without leaking internals`() {
    val validation = LocalErrorHandler.classify(
      IllegalArgumentException("bad internal field x=secret"),
      operation = "op_val",
    )
    assertEquals(LocalErrorCategory.VALIDATION, validation.category)
    assertEquals(FeedbackTone.WARNING, validation.tone)
    assertFalse(validation.userMessageAr.contains("secret"))
    assertFalse(validation.userMessageAr.contains("IllegalArgumentException"))

    val constraint = LocalErrorHandler.classify(
      SQLiteConstraintException("FOREIGN KEY constraint failed (code 787)"),
      operation = "op_fk",
    )
    assertEquals(LocalErrorCategory.CONSTRAINT, constraint.category)
    assertEquals(FeedbackTone.ERROR, constraint.tone)
    assertFalse(constraint.userMessageAr.contains("FOREIGN KEY"))
    assertFalse(constraint.userMessageAr.contains("787"))

    val database = LocalErrorHandler.classify(
      SQLiteException("SQLite disk full"),
      operation = "op_db",
    )
    assertEquals(LocalErrorCategory.DATABASE, database.category)
    assertEquals(FeedbackTone.ERROR, database.tone)
    assertFalse(database.userMessageAr.contains("SQLite"))

    val unexpected = LocalErrorHandler.classify(
      IllegalStateException("at com.iraqischool.internal.Foo:42"),
      operation = "op_other",
    )
    assertEquals(LocalErrorCategory.UNEXPECTED, unexpected.category)
    assertEquals(FeedbackTone.ERROR, unexpected.tone)
    assertFalse(unexpected.userMessageAr.contains("com.iraqischool"))
    assertFalse(unexpected.userMessageAr.contains("IllegalStateException"))
  }

  @Test(expected = CancellationException::class)
  fun `classify always rethrows CancellationException`() {
    LocalErrorHandler.classify(CancellationException("cancelled"), operation = "op_cancel")
  }

  @Test
  fun `toBanner sanitizes technical details and preserves safe Arabic messages`() {
    val leakedFailure = LocalRepositoryResult.Failure(
      messageAr = "UNIQUE constraint failed: local_students.studentCode",
      cause = SQLiteConstraintException("UNIQUE constraint failed"),
    )
    val failureBanner = LocalErrorHandler.toBanner(leakedFailure, "تم الحفظ", "op_test")
    assertEquals(FeedbackTone.ERROR, failureBanner.tone)
    assertEquals(LocalErrorHandler.CONSTRAINT_ERROR_MESSAGE_AR, failureBanner.message)
    assertEquals(1, loggedEntries.size)

    val validError = LocalRepositoryResult.ValidationError("يجب أن يتكون اسم الطالب من 3 أحرف على الأقل.")
    val valBanner = LocalErrorHandler.toBanner(validError, "تم الحفظ", "op_test")
    assertEquals(FeedbackTone.WARNING, valBanner.tone)
    assertEquals("يجب أن يتكون اسم الطالب من 3 أحرف على الأقل.", valBanner.message)

    val denied = LocalRepositoryResult.Denied(
      LocalAccessDecision.Denied(
        SchoolRole.ACCOUNTANT,
        SchoolModule.GRADES_EXAMS,
        ModuleAction.UPDATE,
        "لا تملك صلاحية تعديل الدرجات.",
      ),
    )
    val deniedBanner = LocalErrorHandler.toBanner(denied, "تم الحفظ", "op_test")
    assertEquals(FeedbackTone.ERROR, deniedBanner.tone)
    assertEquals("لا تملك صلاحية تعديل الدرجات.", deniedBanner.message)
  }

  @Test
  fun `launchSafeMutation prevents crashes, never fakes success, and logs safe diagnostic metadata`() = runTest(testDispatcher) {
    val vm = TestMutationViewModel()
    val started = vm.runOp("students_delete") {
      throw SQLiteConstraintException("FOREIGN KEY constraint failed")
    }
    assertTrue(started)
    advanceUntilIdle()

    assertFalse(vm.isSaving)
    assertEquals(0, vm.successCount)
    assertEquals(1, vm.banners.size)
    assertEquals(FeedbackTone.ERROR, vm.banners.single().tone)
    assertEquals(LocalErrorHandler.CONSTRAINT_ERROR_MESSAGE_AR, vm.banners.single().message)
    assertEquals(listOf(true, false), vm.savingTransitions)

    assertEquals(1, loggedEntries.size)
    assertTrue(loggedEntries.single().message.contains("op=students_delete"))
    assertTrue(loggedEntries.single().message.contains("category=CONSTRAINT"))
    assertTrue(loggedEntries.single().message.contains("type=SQLiteConstraintException"))
  }

  @Test
  fun `launchSafeMutation single-flight guard blocks duplicate rapid clicks and unlocks after completion`() = runTest(testDispatcher) {
    val vm = TestMutationViewModel()
    val gate = CompletableDeferred<LocalRepositoryResult<String>>()
    val executions = AtomicInteger(0)

    val firstAccepted = vm.runOp("students_create", successMessage = "تم التسجيل.") {
      executions.incrementAndGet()
      gate.await()
    }
    val duplicateRejected = vm.runOp("students_create", successMessage = "تم التسجيل.") {
      executions.incrementAndGet()
      LocalRepositoryResult.Success("dup")
    }

    assertTrue(firstAccepted)
    assertFalse(duplicateRejected)
    assertTrue(vm.isSaving)
    assertEquals(0, vm.banners.size) // No premature success before Room/Repository confirms.

    gate.complete(LocalRepositoryResult.Success("ok_1"))
    advanceUntilIdle()

    assertEquals(1, executions.get())
    assertEquals(1, vm.successCount)
    assertFalse(vm.isSaving)
    assertEquals(FeedbackTone.SUCCESS, vm.banners.single().tone)

    val nextAccepted = vm.runOp("students_create", successMessage = "تم التسجيل مجدداً.") {
      executions.incrementAndGet()
      LocalRepositoryResult.Success("ok_2")
    }
    advanceUntilIdle()

    assertTrue(nextAccepted)
    assertEquals(2, executions.get())
    assertEquals(2, vm.successCount)
    assertFalse(vm.isSaving)
  }

  @Test
  fun `launchSafeMutation and launchSafeObservation do not swallow CancellationException or log it as error`() = runTest(testDispatcher) {
    val vm = TestMutationViewModel()
    vm.runOp("op_cancel_mut") {
      throw CancellationException("user navigated away")
    }
    vm.runObserve("op_cancel_obs") {
      throw CancellationException("scope cancelled")
    }
    advanceUntilIdle()

    assertFalse(vm.isSaving)
    assertTrue(vm.banners.isEmpty())
    assertTrue(loggedEntries.isEmpty())
  }

  @Test
  fun `launchSafeObservation converts SQLiteException into safe Arabic banner without crashing`() = runTest(testDispatcher) {
    val vm = TestMutationViewModel()
    vm.runObserve("finance_observe") {
      throw SQLiteException("database is locked")
    }
    advanceUntilIdle()

    val banner = vm.banners.singleOrNull()
    assertNotNull(banner)
    assertEquals(FeedbackTone.ERROR, banner!!.tone)
    assertEquals(LocalErrorHandler.OBSERVE_ERROR_MESSAGE_AR, banner.message)
    assertEquals(1, loggedEntries.size)
  }
}
