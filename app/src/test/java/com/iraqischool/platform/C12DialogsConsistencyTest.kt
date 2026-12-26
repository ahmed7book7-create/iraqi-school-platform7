package com.iraqischool.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.TeacherModel
import com.iraqischool.platform.local.ui.LocalAlertDialogRenderer
import com.iraqischool.platform.local.ui.education.CreateClassroomNoteDialog
import com.iraqischool.platform.local.ui.education.CreateLessonPlanDialog
import com.iraqischool.platform.local.ui.education.CreateQuestionDialog
import com.iraqischool.platform.local.ui.teachers.AssignTeacherDialog
import com.iraqischool.platform.local.ui.teachers.TeacherFormDialog
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class C12DialogsConsistencyTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val sampleYear = LocalAcademicYear(
    id = "y1",
    schoolId = "s1",
    label = "2025-2026",
    startDateIso = "2025-09-21",
    endDateIso = "2026-06-30",
    isCurrent = true,
    isArchived = false,
    createdAtEpochMs = 1L,
  )

  private val sampleGrade = GradeLevelModel(
    id = "g1",
    schoolId = "s1",
    nameAr = "الصف الأول المتوسط",
    stageType = "INTERMEDIATE",
    sortOrder = 1,
    isArchived = false,
  )

  private val sampleSection = SectionModel(
    id = "sec1",
    schoolId = "s1",
    academicYearId = "y1",
    academicYearLabel = "2025-2026",
    gradeLevelId = "g1",
    gradeLevelNameAr = "الصف الأول المتوسط",
    nameAr = "أ",
    capacity = 35,
    roomLabel = "قاعة 1",
    isArchived = false,
  )

  private val sampleSubject = SubjectModel(
    id = "subj1",
    schoolId = "s1",
    nameAr = "الرياضيات",
    code = "MATH",
    weeklyHours = 5,
    isArchived = false,
  )

  private val sampleTeacher = TeacherModel(
    id = "t1",
    schoolId = "s1",
    employeeCode = "T-101",
    fullName = "أحمد علي",
    specialization = "رياضيات",
    phone = "07700000000",
    email = "",
    hireDateIso = "2025-09-21",
    employmentStatus = TeacherEmploymentStatus.ACTIVE,
    isArchived = false,
    isDemoData = true,
  )

  private val sampleStudent = StudentModel(
    id = "st1",
    schoolId = "s1",
    academicYearId = "y1",
    academicYearLabel = "2025-2026",
    gradeLevelId = "g1",
    gradeLevelNameAr = "الصف الأول المتوسط",
    sectionId = "sec1",
    sectionNameAr = "أ",
    studentCode = "ST-1",
    fullName = "حسن محمد",
    gender = StudentGender.MALE,
    dateOfBirthIso = "2012-01-01",
    guardianName = "محمد حسن",
    guardianPhone = "07710000000",
    address = "بغداد",
    enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
    notes = "",
    isArchived = false,
    isDemoData = true,
  )

  private fun setInlineDialogContent(
    fontScale: Float = 1.0f,
    darkTheme: Boolean = false,
    onFrameRendered: () -> Unit = {},
    content: @Composable () -> Unit,
  ) {
    val inlineRenderer: @Composable (
      () -> Unit,
      @Composable () -> Unit,
      @Composable () -> Unit,
      @Composable () -> Unit,
      @Composable () -> Unit,
    ) -> Unit = { _, title, text, confirmButton, dismissButton ->
      onFrameRendered()
      Surface(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          title()
          androidx.compose.foundation.layout.Box(
            modifier = Modifier.weight(1f, fill = false),
          ) {
            text()
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            dismissButton()
            confirmButton()
          }
        }
      }
    }

    composeRule.setContent {
      val baseDensity = LocalDensity.current
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(baseDensity.density, fontScale = fontScale),
        LocalAlertDialogRenderer provides inlineRenderer,
      ) {
        IraqiSchoolPlatformTheme(darkTheme = darkTheme, calmMode = darkTheme) {
          content()
        }
      }
    }
  }

  @Test
  fun `TeacherFormDialog uses SafeAlertDialogFrame, stays open on error, disables while saving, closes on success`() {
    var open by mutableStateOf(true)
    var isSaving by mutableStateOf(false)
    var errorAr by mutableStateOf<String?>(null)
    val saveCalls = mutableIntStateOf(0)
    var frameCalls = 0

    setInlineDialogContent(onFrameRendered = { frameCalls++ }) {
      if (open) {
        TeacherFormDialog(
          existing = null,
          isSaving = isSaving,
          externalErrorAr = errorAr,
          onDismiss = { if (!isSaving) open = false },
          onSave = { _, _, _, _, _, _, _ -> saveCalls.intValue++ },
        )
      }
    }

    composeRule.waitForIdle()
    assertTrue("TeacherFormDialog must render via SafeAlertDialogFrame", frameCalls > 0)
    composeRule.onNodeWithText("إضافة معلم جديد").assertIsDisplayed()

    composeRule.onNodeWithTag("teacher_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(1, saveCalls.intValue)

    composeRule.runOnIdle { errorAr = "تعذّر حفظ بيانات المعلم." }
    composeRule.waitForIdle()
    assertTrue(open)
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()
    composeRule.onNodeWithText("تعذّر حفظ بيانات المعلم.").assertIsDisplayed()

    composeRule.runOnIdle { isSaving = true }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("teacher_save_button").assertIsNotEnabled()
    composeRule.onNodeWithTag("dialog_save_progress").assertIsDisplayed()
    composeRule.onNodeWithText("إلغاء").assertIsNotEnabled()
    composeRule.onNodeWithTag("teacher_code_input").assertIsNotEnabled()

    composeRule.runOnIdle {
      isSaving = false
      errorAr = null
      open = false
    }
    composeRule.waitForIdle()
    assertFalse(open)
  }

  @Test
  fun `AssignTeacherDialog uses SafeAlertDialogFrame, validates periods, handles error, busy state, and 2x fontScale RTL`() {
    var open by mutableStateOf(true)
    var isSaving by mutableStateOf(false)
    var errorAr by mutableStateOf<String?>(null)
    val assignCalls = mutableIntStateOf(0)
    var frameCalls = 0

    setInlineDialogContent(
      fontScale = 2.0f,
      darkTheme = true,
      onFrameRendered = { frameCalls++ },
    ) {
      if (open) {
        AssignTeacherDialog(
          teacher = sampleTeacher,
          years = listOf(sampleYear),
          sections = listOf(sampleSection),
          subjects = listOf(sampleSubject),
          isSaving = isSaving,
          externalErrorAr = errorAr,
          onDismiss = { if (!isSaving) open = false },
          onAssign = { _, _, _, _ -> assignCalls.intValue++ },
        )
      }
    }

    composeRule.waitForIdle()
    assertTrue("AssignTeacherDialog must render via SafeAlertDialogFrame", frameCalls > 0)

    composeRule.onNodeWithTag("assign_periods_input").performScrollTo().performTextClearance()
    composeRule.onNodeWithTag("assign_periods_input").performTextInput("99")
    composeRule.onNodeWithTag("assign_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(0, assignCalls.intValue)
    assertTrue(open)
    composeRule.onNodeWithTag("dialog_error_message").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("assign_periods_input").performScrollTo().performTextClearance()
    composeRule.onNodeWithTag("assign_periods_input").performTextInput("6")
    composeRule.onNodeWithTag("assign_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(1, assignCalls.intValue)

    composeRule.runOnIdle { errorAr = "الإسناد مكرر لنفس الشعبة والمادة." }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dialog_error_message").performScrollTo().assertIsDisplayed()
    assertTrue(open)

    composeRule.runOnIdle { isSaving = true }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("assign_save_button").assertIsNotEnabled()
    composeRule.onNodeWithText("إلغاء").assertIsNotEnabled()
  }

  @Test
  fun `CreateLessonPlanDialog uses SafeAlertDialogFrame, validates input, stays open on error, disables while saving`() {
    var open by mutableStateOf(true)
    var isSaving by mutableStateOf(false)
    var errorAr by mutableStateOf<String?>(null)
    val calls = mutableIntStateOf(0)
    var frameCalls = 0

    setInlineDialogContent(onFrameRendered = { frameCalls++ }) {
      if (open) {
        CreateLessonPlanDialog(
          defaultDateIso = "2026-12-21",
          academicYears = listOf(sampleYear),
          gradeLevels = listOf(sampleGrade),
          sections = listOf(sampleSection),
          subjects = listOf(sampleSubject),
          isSaving = isSaving,
          externalErrorAr = errorAr,
          onDismiss = { if (!isSaving) open = false },
          onConfirm = { _, _, _, _, _, _, _, _, _, _, _, _ -> calls.intValue++ },
        )
      }
    }

    composeRule.waitForIdle()
    assertTrue("CreateLessonPlanDialog must render via SafeAlertDialogFrame", frameCalls > 0)

    composeRule.onNodeWithTag("plan_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(0, calls.intValue)
    assertTrue(open)
    composeRule.onNodeWithTag("dialog_error_message").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("plan_title_input").performScrollTo().performTextInput("الأعداد الصحيحة")
    composeRule.onNodeWithTag("plan_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(1, calls.intValue)

    composeRule.runOnIdle { errorAr = "فشل حفظ الخطة مؤقتاً." }
    composeRule.waitForIdle()
    assertTrue(open)
    composeRule.onNodeWithText("فشل حفظ الخطة مؤقتاً.").performScrollTo().assertIsDisplayed()

    composeRule.runOnIdle { isSaving = true }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("plan_save_button").assertIsNotEnabled()
    composeRule.onNodeWithText("إلغاء").assertIsNotEnabled()
  }

  @Test
  fun `CreateQuestionDialog uses SafeAlertDialogFrame, validates input, stays open on error, disables while saving`() {
    var open by mutableStateOf(true)
    var isSaving by mutableStateOf(false)
    var errorAr by mutableStateOf<String?>(null)
    val calls = mutableIntStateOf(0)
    var frameCalls = 0

    setInlineDialogContent(onFrameRendered = { frameCalls++ }) {
      if (open) {
        CreateQuestionDialog(
          academicYears = listOf(sampleYear),
          gradeLevels = listOf(sampleGrade),
          subjects = listOf(sampleSubject),
          isSaving = isSaving,
          externalErrorAr = errorAr,
          onDismiss = { if (!isSaving) open = false },
          onConfirm = { _, _, _, _, _, _, _, _, _ -> calls.intValue++ },
        )
      }
    }

    composeRule.waitForIdle()
    assertTrue("CreateQuestionDialog must render via SafeAlertDialogFrame", frameCalls > 0)

    composeRule.onNodeWithTag("question_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(0, calls.intValue)
    assertTrue(open)
    composeRule.onNodeWithTag("dialog_error_message").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("question_text_input").performScrollTo().performTextInput("ما ناتج 6 × 7؟")
    composeRule.onNodeWithTag("question_answer_input").performScrollTo().performTextInput("42")
    composeRule.onNodeWithTag("question_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(1, calls.intValue)

    composeRule.runOnIdle { errorAr = "تعذّر حفظ السؤال." }
    composeRule.waitForIdle()
    assertTrue(open)
    composeRule.onNodeWithText("تعذّر حفظ السؤال.").performScrollTo().assertIsDisplayed()

    composeRule.runOnIdle { isSaving = true }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("question_save_button").assertIsNotEnabled()
    composeRule.onNodeWithText("إلغاء").assertIsNotEnabled()
  }

  @Test
  fun `CreateClassroomNoteDialog uses SafeAlertDialogFrame, validates input, stays open on error, disables while saving`() {
    var open by mutableStateOf(true)
    var isSaving by mutableStateOf(false)
    var errorAr by mutableStateOf<String?>(null)
    val calls = mutableIntStateOf(0)
    var frameCalls = 0

    setInlineDialogContent(onFrameRendered = { frameCalls++ }) {
      if (open) {
        CreateClassroomNoteDialog(
          defaultDateIso = "2026-12-21",
          sections = listOf(sampleSection),
          subjects = listOf(sampleSubject),
          students = listOf(sampleStudent),
          isSaving = isSaving,
          externalErrorAr = errorAr,
          onDismiss = { if (!isSaving) open = false },
          onConfirm = { _, _, _, _, _, _, _, _ -> calls.intValue++ },
        )
      }
    }

    composeRule.waitForIdle()
    assertTrue("CreateClassroomNoteDialog must render via SafeAlertDialogFrame", frameCalls > 0)

    composeRule.onNodeWithTag("note_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(0, calls.intValue)
    assertTrue(open)
    composeRule.onNodeWithTag("dialog_error_message").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("note_observation_input").performScrollTo().performTextInput("مشاركة متميزة خلال الحصة.")
    composeRule.onNodeWithTag("note_save_button").performClick()
    composeRule.waitForIdle()
    assertEquals(1, calls.intValue)

    composeRule.runOnIdle { errorAr = "تعذّر حفظ الملاحظة." }
    composeRule.waitForIdle()
    assertTrue(open)
    composeRule.onNodeWithText("تعذّر حفظ الملاحظة.").performScrollTo().assertIsDisplayed()

    composeRule.runOnIdle { isSaving = true }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("note_save_button").assertIsNotEnabled()
    composeRule.onNodeWithText("إلغاء").assertIsNotEnabled()
  }
}
