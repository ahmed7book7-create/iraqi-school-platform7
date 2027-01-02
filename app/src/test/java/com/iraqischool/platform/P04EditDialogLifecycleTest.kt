package com.iraqischool.platform

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.model.ExamModel
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.OfficeDocumentModel
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficePriority
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.ui.LocalAlertDialogRenderer
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton
import com.iraqischool.platform.local.ui.finance.RecordPaymentDialog
import com.iraqischool.platform.local.ui.grades.CreateExamDialog
import com.iraqischool.platform.local.ui.grades.RecordGradeDialog
import com.iraqischool.platform.local.ui.launchSafeMutation
import com.iraqischool.platform.local.ui.office.AddOfficeAttachmentDialog
import com.iraqischool.platform.local.ui.office.TransitionOfficeStatusDialog
import com.iraqischool.platform.local.ui.school.GradeLevelFormDialog
import com.iraqischool.platform.local.ui.school.SubjectFormDialog
import com.iraqischool.platform.local.ui.screens.EditSchoolDialog
import com.iraqischool.platform.local.ui.students.StudentFormDialog
import com.iraqischool.platform.ui.UserFeedbackBanner
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P04EditDialogLifecycleTest {

  @get:Rule
  val composeRule = createComposeRule()

  private var db: LocalSchoolDatabase? = null

  @After
  fun tearDown() {
    db?.close()
    db = null
  }

  /**
   * Inline host for Robolectric tests only so the real production dialog composables
   * (including their OutlinedTextFields, remember(recordKey) state, validation, and
   * SafeDialog* controls) can be exercised without triggering the upstream
   * Compose/Robolectric OutlinedTextField-in-AlertDialog idling deadlock.
   *
   * Production code keeps the default Material 3 [AlertDialog] renderer unchanged.
   */
  @Composable
  private fun InlineDialogTestHost(content: @Composable () -> Unit) {
    CompositionLocalProvider(
      LocalLayoutDirection provides LayoutDirection.Rtl,
      LocalAlertDialogRenderer provides { _, title, text, confirmButton, dismissButton ->
        Surface {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            title()
            text()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              dismissButton()
              confirmButton()
            }
          }
        }
      },
    ) {
      IraqiSchoolPlatformTheme {
        content()
      }
    }
  }

  private class FakeDialogMutationViewModel : ViewModel() {
    val guard = AtomicBoolean(false)
    var isSaving = false
    val savingHistory = mutableListOf<Boolean>()
    val banners = mutableListOf<UserFeedbackBanner>()
    var successCallbacks = 0
    val failureMessages = mutableListOf<String>()

    fun <T> submit(
      operation: String = "p04_save",
      successMessage: String = "تم الحفظ بنجاح.",
      block: suspend () -> LocalRepositoryResult<T>,
    ): Boolean = launchSafeMutation(
      operation = operation,
      inFlightGuard = guard,
      successMessage = successMessage,
      onSavingChanged = { busy ->
        isSaving = busy
        savingHistory.add(busy)
      },
      onBanner = { banners.add(it) },
      onSuccess = { successCallbacks++ },
      onFailure = { failureMessages.add(it) },
      block = block,
    )
  }

  @Test
  fun `1_success closes dialog only after confirmed success`() {
    var dialogOpen by mutableStateOf(true)
    var isSaving by mutableStateOf(false)
    var savedCount = 0
    var completeSave: (() -> Unit)? = null

    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      InlineDialogTestHost {
        if (dialogOpen) {
          EditSchoolDialog(
            initialName = "مدرسة بغداد",
            initialDistrict = "الكرخ",
            recordKey = "school-1",
            isSaving = isSaving,
            externalErrorAr = null,
            onDismiss = { if (!isSaving) dialogOpen = false },
            onConfirm = { _, _ ->
              savedCount++
              isSaving = true
              completeSave = {
                isSaving = false
                dialogOpen = false
              }
            },
          )
        }
      }
    }

    composeRule.mainClock.advanceTimeBy(100L)
    composeRule.onNodeWithTag("dialog_school_save_button").performClick()
    composeRule.mainClock.advanceTimeBy(100L)

    // Must remain open while saving is in progress.
    assertEquals(1, savedCount)
    assertTrue(dialogOpen)
    composeRule.onNodeWithTag("dialog_save_progress").assertIsDisplayed()

    composeRule.runOnIdle { completeSave?.invoke() }
    composeRule.mainClock.advanceTimeBy(100L)

    // Closes only after success callback completes.
    assertFalse(dialogOpen)
  }

  @Test
  fun `2_and_3_failure keeps dialog open, shows Arabic inline error, and preserves user input`() {
    var dialogOpen by mutableStateOf(true)
    var dialogError by mutableStateOf<String?>(null)
    val capturedName = mutableListOf<String>()

    composeRule.setContent {
      InlineDialogTestHost {
        if (dialogOpen) {
          EditSchoolDialog(
            initialName = "مدرسة قديمة",
            initialDistrict = "الرصافة",
            recordKey = "school-1",
            isSaving = false,
            externalErrorAr = dialogError,
            onDismiss = { dialogOpen = false },
            onConfirm = { name, _ ->
              capturedName.add(name)
              dialogError = "تعذر حفظ التعديلات بسبب تعارض في البيانات."
            },
          )
        }
      }
    }

    composeRule.onNodeWithTag("dialog_school_name_input").performTextClearance()
    composeRule.onNodeWithTag("dialog_school_name_input").performTextInput("مدرسة النور النموذجية")
    composeRule.onNodeWithTag("dialog_school_save_button").performClick()
    composeRule.waitForIdle()

    assertTrue(dialogOpen)
    assertEquals(listOf("مدرسة النور النموذجية"), capturedName)
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()
    composeRule.onNodeWithText("تعذر حفظ التعديلات بسبب تعارض في البيانات.").assertIsDisplayed()
    composeRule.onNodeWithTag("dialog_school_name_input").assertTextContains("مدرسة النور النموذجية")
  }

  @Test
  fun `4_repeated clicks execute only one mutation and button shows busy state while saving`() {
    val dispatcher = StandardTestDispatcher()
    Dispatchers.setMain(dispatcher)
    try {
      runTest(dispatcher) {
        val vm = FakeDialogMutationViewModel()
        val gate = CompletableDeferred<LocalRepositoryResult<String>>()
        val executions = AtomicInteger(0)

        val firstStarted = vm.submit {
          executions.incrementAndGet()
          gate.await()
        }
        val secondStarted = vm.submit {
          executions.incrementAndGet()
          LocalRepositoryResult.Success("second")
        }

        assertTrue(firstStarted)
        assertFalse(secondStarted)
        assertTrue(vm.isSaving)

        gate.complete(LocalRepositoryResult.Success("first"))
        advanceUntilIdle()

        assertEquals(1, executions.get())
        assertEquals(1, vm.successCallbacks)
        assertFalse(vm.isSaving)
        assertEquals(listOf(true, false), vm.savingHistory)
      }
    } finally {
      Dispatchers.resetMain()
    }

    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      InlineDialogTestHost {
        EditSchoolDialog(
          initialName = "مدرسة الرشيد",
          initialDistrict = "المنصور",
          recordKey = "school-busy",
          isSaving = true,
          externalErrorAr = null,
          onDismiss = {},
          onConfirm = { _, _ -> },
        )
      }
    }
    composeRule.mainClock.advanceTimeBy(100L)
    composeRule.onNodeWithTag("dialog_school_save_button").assertIsNotEnabled()
    composeRule.onNodeWithTag("dialog_save_progress").assertIsDisplayed()
    composeRule.onNodeWithText("جارٍ الحفظ...").assertIsDisplayed()
    composeRule.onNodeWithText("إلغاء").assertIsNotEnabled()
  }

  @Test
  fun `5_isSaving resets to false on failure and thrown exception`() {
    val dispatcher = StandardTestDispatcher()
    Dispatchers.setMain(dispatcher)
    try {
      runTest(dispatcher) {
        val vm = FakeDialogMutationViewModel()

        vm.submit<String>(operation = "fail_op") {
          LocalRepositoryResult.ValidationError("البيانات غير مكتملة.")
        }
        advanceUntilIdle()
        assertFalse(vm.isSaving)
        assertEquals(0, vm.successCallbacks)
        assertEquals(listOf("البيانات غير مكتملة."), vm.failureMessages)

        vm.submit<String>(operation = "throw_op") {
          throw IllegalStateException("boom internal")
        }
        advanceUntilIdle()
        assertFalse(vm.isSaving)
        assertEquals(0, vm.successCallbacks)
        assertEquals(2, vm.failureMessages.size)
        assertFalse(vm.failureMessages.last().contains("boom"))
      }
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun `6_switching records resets remembered dialog fields without leaking prior values`() {
    val sectionA = sampleSection("sec-1", "أ")
    val studentA = sampleStudent("std-1", "أحمد علي", "S-101")
    val studentB = sampleStudent("std-2", "زينب حسن", "S-202")
    var activeStudent by mutableStateOf(studentA)

    val invoiceA = sampleInvoice("inv-1", "أحمد علي", 150_000L)
    val invoiceB = sampleInvoice("inv-2", "زينب حسن", 320_000L)
    var activeInvoice by mutableStateOf(invoiceA)
    var showPayment by mutableStateOf(false)

    composeRule.setContent {
      InlineDialogTestHost {
        if (!showPayment) {
          StudentFormDialog(
            existing = activeStudent,
            sections = listOf(sectionA),
            onDismiss = {},
            onSave = { _, _, _, _, _, _, _, _, _, _ -> },
          )
        } else {
          RecordPaymentDialog(
            invoice = activeInvoice,
            defaultDateIso = "2026-12-22",
            onDismiss = {},
            onConfirm = { _, _, _, _, _ -> },
          )
        }
      }
    }

    composeRule.onNodeWithTag("student_name_input").performTextClearance()
    composeRule.onNodeWithTag("student_name_input").performTextInput("نص مؤقت غير محفوظ")
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("student_name_input").assertTextContains("نص مؤقت غير محفوظ")

    composeRule.runOnIdle { activeStudent = studentB }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("student_name_input").assertTextContains("زينب حسن")

    composeRule.runOnIdle { showPayment = true }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fin_pay_amount_input").assertTextContains("150000")
    composeRule.onNodeWithTag("fin_pay_amount_input").performTextClearance()
    composeRule.onNodeWithTag("fin_pay_amount_input").performTextInput("5000")
    composeRule.waitForIdle()

    composeRule.runOnIdle { activeInvoice = invoiceB }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fin_pay_amount_input").assertTextContains("320000")
  }

  @Test
  fun `7_cancel button dismisses dialog without invoking save`() {
    var saveInvoked = 0
    var dismissed = false

    composeRule.setContent {
      InlineDialogTestHost {
        GradeLevelFormDialog(
          existing = GradeLevelModel("g-1", "sch-1", "الأول المتوسط", "INTERMEDIATE", 1, false),
          onDismiss = { dismissed = true },
          onSave = { _, _, _ -> saveInvoked++ },
        )
      }
    }

    composeRule.onNodeWithTag("grade_name_input").performTextClearance()
    composeRule.onNodeWithTag("grade_name_input").performTextInput("تعديل ملغي")
    composeRule.onNodeWithText("إلغاء").performClick()
    composeRule.waitForIdle()

    assertTrue(dismissed)
    assertEquals(0, saveInvoked)
  }

  @Test
  fun `8_invalid numeric inputs show inline Arabic error without silent fallback`() {
    var gradeSaved = 0
    var subjectSaved = 0
    var examSaved = 0
    var gradeScoreSaved = 0
    var attSaved = 0
    var activeDialog by mutableStateOf(0)

    composeRule.setContent {
      InlineDialogTestHost {
        when (activeDialog) {
          0 -> GradeLevelFormDialog(existing = null, onDismiss = {}, onSave = { _, _, _ -> gradeSaved++ })
          1 -> SubjectFormDialog(existing = null, onDismiss = {}, onSave = { _, _, _ -> subjectSaved++ })
          2 -> CreateExamDialog(
            sections = listOf(sampleSection("sec-1", "أ")),
            subjects = listOf(SubjectModel("subj-1", "sch-1", "رياضيات", "MTH", 4, false)),
            onDismiss = {},
            onSave = { _, _, _, _, _, _, _, _ -> examSaved++ },
          )
          3 -> RecordGradeDialog(
            exam = sampleExam("ex-1"),
            sectionStudents = listOf(sampleStudent("std-1", "أحمد", "S-1")),
            existing = null,
            onDismiss = {},
            onSave = { _, _, _ -> gradeScoreSaved++ },
          )
          4 -> AddOfficeAttachmentDialog(
            document = sampleDoc("doc-1"),
            onDismiss = {},
            onConfirm = { _, _, _, _ -> attSaved++ },
          )
        }
      }
    }

    // Grade order invalid (empty)
    composeRule.onNodeWithTag("grade_order_input").performTextClearance()
    composeRule.onNodeWithTag("grade_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(0, gradeSaved)
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()

    // Subject weekly hours out of range (99)
    composeRule.runOnIdle { activeDialog = 1 }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("subject_hours_input").performTextClearance()
    composeRule.onNodeWithTag("subject_hours_input").performTextInput("99")
    composeRule.onNodeWithTag("subject_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(0, subjectSaved)
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()

    // Exam pass score > max score
    composeRule.runOnIdle { activeDialog = 2 }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("exam_title_input").performTextInput("امتحان شهري")
    composeRule.onNodeWithTag("exam_pass_score_input").performScrollTo().performTextClearance()
    composeRule.onNodeWithTag("exam_pass_score_input").performTextInput("150")
    composeRule.onNodeWithTag("exam_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(0, examSaved)
    composeRule.onNodeWithTag("dialog_error_message").performScrollTo().assertIsDisplayed()

    // Record grade score invalid ("abc")
    composeRule.runOnIdle { activeDialog = 3 }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("grade_score_input").performTextInput("abc")
    composeRule.onNodeWithTag("grade_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(0, gradeScoreSaved)
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()

    // Attachment size invalid ("0")
    composeRule.runOnIdle { activeDialog = 4 }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("office_att_name").performTextInput("تقرير.pdf")
    composeRule.onNodeWithTag("office_att_size").performTextClearance()
    composeRule.onNodeWithTag("office_att_size").performTextInput("0")
    composeRule.onNodeWithTag("office_att_confirm").performClick()
    composeRule.waitForIdle()
    assertEquals(0, attSaved)
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()
  }

  @Test
  fun `9_transition office status dialog handles empty allowedTargets safely without crashing`() {
    var confirmed = 0
    composeRule.setContent {
      InlineDialogTestHost {
        TransitionOfficeStatusDialog(
          document = sampleDoc("doc-empty"),
          allowedTargets = emptyList(),
          onDismiss = {},
          onConfirm = { _, _ -> confirmed++ },
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()
    composeRule.onNodeWithText("لا توجد حالات انتقال متاحة لهذه المعاملة حالياً.").assertIsDisplayed()
    composeRule.onNodeWithTag("office_transition_confirm").assertIsNotEnabled()
    assertEquals(0, confirmed)
  }

  @Test
  fun `10_six_role RBAC still denies unauthorized edits and triggers onFailure without mutating DB`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dao = localDb.localSchoolDao()
    val repo = LocalSchoolFoundationRepository(dao, IraqiDemoSchoolSeeder(dao))
    val seededSchool = runBlocking {
      repo.ensureDemoSchoolSeeded()
      repo.observePrimarySchool().first()
    }
    assertNotNull(seededSchool)
    val school = seededSchool!!

    val vm = FakeDialogMutationViewModel()
    val unauthorizedRoles = listOf(
      SchoolRole.TEACHER,
      SchoolRole.ADMIN_STAFF,
      SchoolRole.ACCOUNTANT,
      SchoolRole.TECH_ADMIN,
    )
    val results = runBlocking {
      unauthorizedRoles.map { role ->
        repo.updateSchoolProfile(
          schoolId = school.id,
          actorRole = role,
          actorProfileId = "actor-${role.name}",
          newName = "محاولة غير مصرح بها",
          newDistrict = "الكرخ",
        )
      }
    }
    assertTrue(results.all { it is LocalRepositoryResult.Denied })

    val dispatcher = StandardTestDispatcher()
    Dispatchers.setMain(dispatcher)
    try {
      runTest(dispatcher) {
        for (result in results) {
          vm.submit<LocalSchoolInfo>(operation = "rbac_denied") { result }
          advanceUntilIdle()
        }

        assertEquals(0, vm.successCallbacks)
        assertEquals(unauthorizedRoles.size, vm.failureMessages.size)
        val after = repo.observePrimarySchool().first()
        assertEquals(school.name, after?.name)
      }
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun `11_real Material3 AlertDialog renders SafeDialog error banner and action buttons`() {
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          AlertDialog(
            onDismissRequest = {},
            title = { Text("تأكيد الحفظ") },
            text = { SafeDialogErrorBanner("تعذر تنفيذ العملية.") },
            confirmButton = { SafeDialogSaveButton(label = "حفظ", isSaving = false, onClick = {}) },
            dismissButton = { SafeDialogCancelButton(isSaving = false, onDismiss = {}) },
          )
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("تأكيد الحفظ").assertIsDisplayed()
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()
    composeRule.onNodeWithText("حفظ").assertIsDisplayed()
    composeRule.onNodeWithText("إلغاء").assertIsDisplayed()
  }

  private fun sampleSection(id: String, name: String) = SectionModel(
    id = id,
    schoolId = "sch-1",
    academicYearId = "yr-1",
    academicYearLabel = "2026-2027",
    gradeLevelId = "g-1",
    gradeLevelNameAr = "الأول المتوسط",
    nameAr = name,
    capacity = 35,
    roomLabel = "قاعة 1",
    isArchived = false,
  )

  private fun sampleStudent(id: String, name: String, code: String) = StudentModel(
    id = id,
    schoolId = "sch-1",
    academicYearId = "yr-1",
    academicYearLabel = "2026-2027",
    gradeLevelId = "g-1",
    gradeLevelNameAr = "الأول المتوسط",
    sectionId = "sec-1",
    sectionNameAr = "أ",
    studentCode = code,
    fullName = name,
    gender = StudentGender.MALE,
    dateOfBirthIso = "2014-05-10",
    guardianName = "ولي الأمر",
    guardianPhone = "07700000000",
    address = "بغداد",
    enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
    notes = "",
    isArchived = false,
    isDemoData = true,
  )

  private fun sampleExam(id: String) = ExamModel(
    id = id,
    schoolId = "sch-1",
    academicYearId = "yr-1",
    academicYearLabel = "2026-2027",
    gradeLevelId = "g-1",
    gradeLevelNameAr = "الأول المتوسط",
    sectionId = "sec-1",
    sectionDisplayLabel = "الأول المتوسط — شعبة أ",
    subjectId = "subj-1",
    subjectNameAr = "الرياضيات",
    title = "امتحان نصف السنة",
    examType = ExamType.MID_TERM,
    examDateIso = "2026-12-20",
    maxScore = 100.0,
    passingScore = 50.0,
    workflowStatus = GradeWorkflowStatus.DRAFT,
    isArchived = false,
    approvedByProfileId = null,
    approvedByRole = null,
    approvedAtEpochMs = null,
    isDemoData = true,
  )

  private fun sampleInvoice(id: String, studentName: String, remaining: Long) = StudentInvoiceModel(
    id = id,
    schoolId = "sch-1",
    academicYearId = "yr-1",
    academicYearLabel = "2026-2027",
    studentId = "std-1",
    studentName = studentName,
    studentCode = "S-101",
    categoryId = "cat-1",
    categoryNameAr = "أقساط دراسية",
    invoiceNumber = "INV-$id",
    title = "القسط الأول",
    dueDateIso = "2026-12-30",
    grossAmountIqd = remaining,
    discountIqd = 0L,
    netAmountIqd = remaining,
    paidIqd = 0L,
    remainingIqd = remaining,
    status = InvoiceStatus.UNPAID,
    cancelReasonAr = null,
    isArchived = false,
    isDemoData = true,
  )

  private fun sampleDoc(id: String) = OfficeDocumentModel(
    id = id,
    schoolId = "sch-1",
    academicYearId = "yr-1",
    academicYearLabel = "2026-2027",
    referenceNumber = "DOC-2026-01",
    documentType = OfficeDocumentType.INCOMING,
    subject = "كتاب رسمي تجريبي",
    body = "نص المعاملة",
    counterparty = "مديرية التربية",
    documentDateIso = "2026-12-22",
    dueDateIso = "2026-12-29",
    priority = OfficePriority.NORMAL,
    status = OfficeDocumentStatus.CLOSED,
    assignedProfileId = null,
    assignedName = null,
    isConfidential = false,
    isArchived = false,
    isDemoData = true,
    createdByRole = SchoolRole.PRINCIPAL,
    approvedByRole = null,
    attachmentsCount = 0,
  )
}
