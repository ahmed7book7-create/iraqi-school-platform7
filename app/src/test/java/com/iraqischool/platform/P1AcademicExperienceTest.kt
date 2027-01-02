package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSectionEntity
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.RoomLocalTransactionRunner
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentAcademicProfileRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileAccessResult
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileSubjectEntry
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.local.model.academicprofile.StudentAcademicProfileQuery
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.attendance.AttendanceScreen
import com.iraqischool.platform.local.ui.attendance.AttendanceViewModel
import com.iraqischool.platform.local.ui.grades.GradesExamsScreen
import com.iraqischool.platform.local.ui.grades.GradesExamsViewModel
import com.iraqischool.platform.local.ui.students.StudentAcademicProfileScreen
import com.iraqischool.platform.local.ui.students.StudentAcademicProfileUiState
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P1AcademicExperienceTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var db: LocalSchoolDatabase? = null
  private var scope: CoroutineScope? = null

  @After
  fun tearDown() {
    db?.close()
    scope?.cancel()
  }

  private data class Stack(
    val schoolId: String,
    val yearId: String,
    val db: LocalSchoolDatabase,
    val sessionManager: LocalSessionManager,
    val scopeResolver: TeacherScopeResolver,
    val schoolRepo: SchoolAdminRepository,
    val studentRepo: StudentManagementRepository,
    val attendanceRepo: AttendanceRepository,
    val gradesRepo: GradesExamsRepository,
    val profileRepo: StudentAcademicProfileRepository,
  )

  private fun createStack(
    initialRole: SchoolRole = SchoolRole.PRINCIPAL,
    initialProfileId: String = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
  ): Stack {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "p1_acad_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    val txRunner = RoomLocalTransactionRunner(localDb)
    val foundationRepo = LocalSchoolFoundationRepository(
      localDb.localSchoolDao(),
      IraqiDemoSchoolSeeder(localDb.localSchoolDao()),
    )
    val (schoolId, yearId) = runBlocking {
      val seed = foundationRepo.ensureDemoSchoolSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(seed.schoolId)
      P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(seed.schoolId)
      P32TeacherLinksDemoSeeder(localDb).ensureSeeded(seed.schoolId)
      sessionManager.switchRole(initialRole, initialProfileId, seed.schoolId)
      val yr = localDb.localSchoolDao().observeAcademicYears(seed.schoolId).first().first { it.isCurrent }.id
      seed.schoolId to yr
    }
    val scopeResolver = TeacherScopeResolver(localDb.localSchoolDao(), localDb.teacherDao())
    return Stack(
      schoolId = schoolId,
      yearId = yearId,
      db = localDb,
      sessionManager = sessionManager,
      scopeResolver = scopeResolver,
      schoolRepo = SchoolAdminRepository(
        localDb.localSchoolDao(),
        localDb.schoolStructureDao(),
        localDb.teacherDao(),
        localDb.studentDao(),
        teacherScopeResolver = scopeResolver,
      ),
      studentRepo = StudentManagementRepository(
        localDb.localSchoolDao(),
        localDb.schoolStructureDao(),
        localDb.studentDao(),
        teacherScopeResolver = scopeResolver,
      ),
      attendanceRepo = AttendanceRepository(
        schoolDao = localDb.localSchoolDao(),
        structureDao = localDb.schoolStructureDao(),
        studentDao = localDb.studentDao(),
        attendanceDao = localDb.attendanceDao(),
        teacherScopeResolver = scopeResolver,
        transactionRunner = txRunner,
      ),
      gradesRepo = GradesExamsRepository(
        schoolDao = localDb.localSchoolDao(),
        structureDao = localDb.schoolStructureDao(),
        studentDao = localDb.studentDao(),
        gradesDao = localDb.gradesExamsDao(),
        teacherScopeResolver = scopeResolver,
        enrollmentDao = localDb.studentEnrollmentDao(),
        changeLogDao = localDb.academicChangeLogDao(),
        transactionRunner = txRunner,
      ),
      profileRepo = StudentAcademicProfileRepository(
        schoolDao = localDb.localSchoolDao(),
        structureDao = localDb.schoolStructureDao(),
        teacherDao = localDb.teacherDao(),
        studentDao = localDb.studentDao(),
        enrollmentDao = localDb.studentEnrollmentDao(),
        attendanceDao = localDb.attendanceDao(),
        gradesDao = localDb.gradesExamsDao(),
        toolsDao = localDb.educationalToolsDao(),
        changeLogDao = localDb.academicChangeLogDao(),
        teacherScopeResolver = scopeResolver,
      ),
    )
  }

  private fun waitUntil(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.waitForIdle()
      if (predicate()) return
      Thread.sleep(20L)
    }
    org.robolectric.shadows.ShadowLooper.idleMainLooper()
    composeRule.waitForIdle()
    check(predicate()) { "Timed out waiting for P1 academic state." }
  }

  @Test
  fun `Unified Arabic labels and dynamic todayIso replace legacy strings and hardcoded date`() {
    assertEquals("الغياب والحضور", SchoolModule.ATTENDANCE_ABSENCE.titleAr)
    assertEquals("الإحصاء الدراسي", SchoolModule.GRADES_EXAMS.titleAr)

    val s = createStack()
    val fixedToday = "2027-02-14"
    val attendanceVm = AttendanceViewModel(
      s.attendanceRepo,
      s.schoolRepo,
      s.studentRepo,
      s.sessionManager,
      todayIsoProvider = { fixedToday },
    )
    val gradesVm = GradesExamsViewModel(
      s.gradesRepo,
      s.schoolRepo,
      s.studentRepo,
      s.sessionManager,
      s.scopeResolver,
      todayIsoProvider = { fixedToday },
    )
    waitUntil { !attendanceVm.uiState.value.isLoading && !gradesVm.uiState.value.isLoading }
    assertEquals(fixedToday, attendanceVm.uiState.value.todayIso)
    assertEquals(fixedToday, gradesVm.uiState.value.todayIso)
  }

  @Test
  fun `Inline batch grade entry saves valid students rejects out-of-range and hides controls when locked`() {
    val t1 = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
    val s = createStack(initialRole = SchoolRole.TEACHER, initialProfileId = t1)
    val sectionStudents = runBlocking {
      s.db.studentDao().observeStudents(s.schoolId).first()
        .filter { !it.isArchived && it.sectionId == "sec_demo_i1_a" }
        .sortedBy { it.fullName }
    }
    assertTrue("Expected at least 2 students in sec_demo_i1_a", sectionStudents.size >= 2)
    val first = sectionStudents[0]
    val second = sectionStudents[1]

    val draftExamId = runBlocking {
      (s.gradesRepo.createExam(
        schoolId = s.schoolId,
        actorRole = SchoolRole.TEACHER,
        actorProfileId = t1,
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_math",
        title = "اختبار سريع P1",
        examType = ExamType.DAILY_QUIZ,
        examDateIso = "2027-01-15",
        maxScore = 100.0,
        passingScore = 50.0,
        academicTerm = AcademicTerm.TERM_1,
      ) as LocalRepositoryResult.Success).data
    }

    val vm = GradesExamsViewModel(
      s.gradesRepo,
      s.schoolRepo,
      s.studentRepo,
      s.sessionManager,
      s.scopeResolver,
      todayIsoProvider = { "2027-01-15" },
    )
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.exams.any { it.id == draftExamId } }
    vm.selectExam(draftExamId)
    waitUntil { vm.uiState.value.selectedExam?.id == draftExamId }

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val st by vm.uiState.collectAsStateWithLifecycle()
          GradesExamsScreen(state = st, onBackClick = {}, viewModel = vm)
        }
      }
    }

    // Enter valid score for first student and out-of-range for second
    composeRule.onNodeWithTag("inline_grade_input_${first.studentCode}").performScrollTo().performTextInput("85")
    composeRule.onNodeWithTag("inline_grade_input_${second.studentCode}").performScrollTo().performTextInput("120")
    composeRule.onNodeWithTag("inline_grade_error_${second.studentCode}").performScrollTo().assertIsDisplayed()

    // Batch save persists only valid first student and keeps invalid second student with error
    composeRule.onNodeWithTag("inline_grades_save_all_button").performScrollTo().performClick()
    waitUntil { vm.uiState.value.selectedExamGrades.any { it.studentId == first.id } }
    assertFalse(vm.uiState.value.selectedExamGrades.any { it.studentId == second.id })
    composeRule.onNodeWithTag("inline_grade_error_${second.studentCode}").performScrollTo().assertIsDisplayed()

    // Fix second student score and save via single row save button
    val secondInput = composeRule.onNodeWithTag("inline_grade_input_${second.studentCode}")
    secondInput.performScrollTo()
    composeRule.onNodeWithTag("inline_grades_clear_button").performScrollTo().performClick()
    secondInput.performScrollTo().performTextInput("90")
    composeRule.onNodeWithTag("inline_grade_save_${second.studentCode}").performScrollTo().performClick()
    waitUntil { vm.uiState.value.selectedExamGrades.any { it.studentId == second.id } }

    // Open locked exam -> zero inline entry inputs or batch save bar
    vm.selectExam("exam_demo_math_locked")
    waitUntil { vm.uiState.value.selectedExam?.id == "exam_demo_math_locked" }
    composeRule.waitForIdle()
    composeRule.onAllNodesWithTag("inline_grades_batch_bar").assertCountEquals(0)
    composeRule.onAllNodesWithTag("inline_grade_input_${first.studentCode}").assertCountEquals(0)
  }

  @Test
  fun `Direct profile links pass exact studentId from Attendance and Grades and respect permission policy`() {
    val s = createStack(initialRole = SchoolRole.PRINCIPAL, initialProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID)
    val gradesVm = GradesExamsViewModel(
      s.gradesRepo,
      s.schoolRepo,
      s.studentRepo,
      s.sessionManager,
      s.scopeResolver,
      todayIsoProvider = { "2026-12-21" },
    )
    waitUntil { !gradesVm.uiState.value.isLoading && gradesVm.uiState.value.studentSummaries.isNotEmpty() }

    val openedCalls = mutableListOf<Pair<String, String?>>()
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val st by gradesVm.uiState.collectAsStateWithLifecycle()
          GradesExamsScreen(
            state = st,
            onBackClick = {},
            viewModel = gradesVm,
            onOpenAcademicProfile = { studentId, yearId -> openedCalls += studentId to yearId },
          )
        }
      }
    }

    // Open student summaries tab and click direct academic profile button
    composeRule.onNodeWithTag("grades_tab_summaries").performClick()
    val targetSummary = gradesVm.uiState.value.studentSummaries.first()
    composeRule.onNodeWithTag("summary_open_profile_${targetSummary.studentCode}").performScrollTo().performClick()
    assertEquals(1, openedCalls.size)
    assertEquals(targetSummary.studentId, openedCalls.first().first)
    assertEquals(s.yearId, openedCalls.first().second)

    // Switch to TEACHER -> yearId passed to profile must be null (locked to current year) and honest subtitle shown
    runBlocking {
      s.sessionManager.switchRole(
        SchoolRole.TEACHER,
        P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
        s.schoolId,
      )
    }
    waitUntil { gradesVm.uiState.value.activeRole == SchoolRole.TEACHER }
    composeRule.onNodeWithText(
      "ملخص درجات موادك المسندة فقط (المعتمدة وغير موزونة) — لعرض الملخص الكامل لجميع المواد المعتمدة افتح الملف الأكاديمي للطالب.",
    ).assertIsDisplayed()
    val teacherSummary = gradesVm.uiState.value.studentSummaries.first()
    openedCalls.clear()
    composeRule.onNodeWithTag("summary_open_profile_${teacherSummary.studentCode}").performScrollTo().performClick()
    assertEquals(1, openedCalls.size)
    assertEquals(teacherSummary.studentId, openedCalls.first().first)
    assertNull(openedCalls.first().second)

    // Verify ACCOUNTANT lacks STUDENT_MANAGEMENT.VIEW -> no profile button shown even when callback is supplied
    runBlocking {
      s.sessionManager.switchRole(SchoolRole.ACCOUNTANT, "acct_demo_01", s.schoolId)
    }
    waitUntil { gradesVm.uiState.value.activeRole == SchoolRole.ACCOUNTANT }
    composeRule.onAllNodesWithTag("summary_open_profile_${teacherSummary.studentCode}").assertCountEquals(0)
  }

  @Test
  fun `Direct profile link passes exact studentId from AttendanceScreen`() {
    val s = createStack(initialRole = SchoolRole.PRINCIPAL, initialProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID)
    val attendanceOpened = mutableListOf<String>()
    val attendanceVm = AttendanceViewModel(
      s.attendanceRepo,
      s.schoolRepo,
      s.studentRepo,
      s.sessionManager,
      todayIsoProvider = { "2026-12-21" },
    )
    waitUntil { !attendanceVm.uiState.value.isLoading && attendanceVm.uiState.value.records.isNotEmpty() }
    val rec = attendanceVm.uiState.value.records.first()
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val st by attendanceVm.uiState.collectAsStateWithLifecycle()
          AttendanceScreen(
            state = st,
            onBackClick = {},
            viewModel = attendanceVm,
            onOpenAcademicProfile = { studentId -> attendanceOpened += studentId },
          )
        }
      }
    }
    composeRule.onNodeWithTag("attendance_open_profile_${rec.studentCode}_${rec.attendanceDateIso}")
      .performScrollTo()
      .performClick()
    assertEquals(listOf(rec.studentId), attendanceOpened)
  }

  @Test
  fun `OwnedSubjectBlock groups exams by AcademicTerm with UNSPECIFIED honestly and keeps read-only block leak-free`(): Unit = runBlocking {
    val s = createStack()
    val t1 = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
    // Insert an UNSPECIFIED-term math exam with a grade for std_demo_05 so it renders in OwnedSubjectBlock
    val legacyExamId = "exam_legacy_unspecified_p1"
    s.db.gradesExamsDao().insertExam(
      LocalExamEntity(
        id = legacyExamId,
        schoolId = s.schoolId,
        academicYearId = s.yearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_math",
        title = "امتحان قديم غير محدد الفصل",
        examType = ExamType.DAILY_QUIZ.name,
        academicTerm = AcademicTerm.UNSPECIFIED.name,
        examDateIso = "2026-11-05",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.DRAFT.name,
        createdAtEpochMs = 1_766_000_000_000L,
        updatedAtEpochMs = 1_766_000_000_000L,
      ),
    )
    s.db.gradesExamsDao().insertGrade(
      LocalStudentGradeEntity(
        id = "grade_legacy_p1",
        schoolId = s.schoolId,
        examId = legacyExamId,
        studentId = "std_demo_05",
        score = 77.0,
        note = "ملاحظة خاصة بالرياضيات فقط",
        isLocked = false,
        recordedByProfileId = t1,
        recordedByRole = SchoolRole.TEACHER.name,
        createdAtEpochMs = 1_766_000_000_000L,
        updatedAtEpochMs = 1_766_000_000_000L,
      ),
    )
    // Add a DRAFT Arabic exam with a secret note -> must NOT leak into ReadOnlySummarySubjectBlock for math teacher
    val arabDraftId = "exam_arab_draft_secret_p1"
    s.db.gradesExamsDao().insertExam(
      LocalExamEntity(
        id = arabDraftId,
        schoolId = s.schoolId,
        academicYearId = s.yearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_arab",
        title = "مسودة عربي سرية لا يجب ظهورها",
        examType = ExamType.MONTHLY.name,
        academicTerm = AcademicTerm.TERM_1.name,
        examDateIso = "2026-12-01",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.DRAFT.name,
        createdAtEpochMs = 1_766_000_000_000L,
        updatedAtEpochMs = 1_766_000_000_000L,
      ),
    )
    s.db.gradesExamsDao().insertGrade(
      LocalStudentGradeEntity(
        id = "grade_arab_secret_p1",
        schoolId = s.schoolId,
        examId = arabDraftId,
        studentId = "std_demo_05",
        score = 61.0,
        note = "ملاحظة عربية سرية",
        isLocked = false,
        recordedByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
        recordedByRole = SchoolRole.PRINCIPAL.name,
        createdAtEpochMs = 1_766_000_000_000L,
        updatedAtEpochMs = 1_766_000_000_000L,
      ),
    )

    val result = s.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(
        schoolId = s.schoolId,
        studentId = "std_demo_05",
        academicYearId = s.yearId,
        actorRole = SchoolRole.TEACHER,
        actorProfileId = t1,
      ),
    ).first() as AcademicProfileAccessResult.Success

    val mathEntry = result.data.subjectEntries.first { it.subjectId == "subj_demo_math" }
    assertTrue(mathEntry is AcademicProfileSubjectEntry.OwnedOrLeadershipEntry)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          StudentAcademicProfileScreen(
            state = StudentAcademicProfileUiState.Ready(
              snapshot = result.data,
              availableYears = emptyList(),
              selectedYearId = s.yearId,
              canSelectAcademicYear = false,
            ),
            onSelectAcademicYear = {},
            onBackClick = {},
          )
        }
      }
    }

    // Owned math block shows term grouping headers including UNSPECIFIED honestly
    composeRule.onNodeWithTag("profile_subject_subj_demo_math_term_TERM_1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("profile_subject_subj_demo_math_term_UNSPECIFIED").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("فصل دراسي غير محدد").performScrollTo().assertIsDisplayed()

    // No leak from other subject's draft exam title or private note
    composeRule.onAllNodesWithText("مسودة عربي سرية لا يجب ظهورها").assertCountEquals(0)
    composeRule.onAllNodesWithText("ملاحظة عربية سرية").assertCountEquals(0)
  }

  @Test
  fun `ExamsFilterBottomSheet uses draft confirmation and reset preserves searchQuery`() {
    val s = createStack()
    val vm = GradesExamsViewModel(
      s.gradesRepo,
      s.schoolRepo,
      s.studentRepo,
      s.sessionManager,
      s.scopeResolver,
      todayIsoProvider = { "2026-12-21" },
    )
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.exams.size >= 3 }

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val st by vm.uiState.collectAsStateWithLifecycle()
          GradesExamsScreen(state = st, onBackClick = {}, viewModel = vm)
        }
      }
    }

    vm.updateSearch("رياضيات")
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("exams_open_filters_button").performClick()
    composeRule.onNodeWithTag("exam_sheet_term_MID_YEAR").performScrollTo().performClick()
    // Before confirming, VM termFilter is still null (draft state)
    assertNull(vm.uiState.value.termFilter)

    // Apply draft filter
    composeRule.onNodeWithTag("exam_sheet_apply_button").performClick()
    assertEquals(AcademicTerm.MID_YEAR, vm.uiState.value.termFilter)
    assertEquals("رياضيات", vm.uiState.value.searchQuery)

    // Clear filters via active bar -> clears filters only, preserves searchQuery
    composeRule.onNodeWithTag("exams_clear_filters_button").performScrollTo().performClick()
    assertNull(vm.uiState.value.termFilter)
    assertEquals("رياضيات", vm.uiState.value.searchQuery)
  }

  @Test
  fun `Academic year scoping prevents mixing multi-year exams for Principal and locks Teacher to current year`() = runBlocking {
    val s = createStack()
    val histYearId = "year_hist_p1_2024"
    val histSecId = "sec_hist_p1_i1_a"
    s.db.localSchoolDao().insertAcademicYear(
      LocalAcademicYearEntity(
        id = histYearId,
        schoolId = s.schoolId,
        label = "2024-2025",
        startDateIso = "2024-09-15",
        endDateIso = "2025-06-15",
        isCurrent = false,
        isArchived = false,
        createdAtEpochMs = 1_700_000_000_000L,
      ),
    )
    s.db.schoolStructureDao().insertSection(
      LocalSectionEntity(
        id = histSecId,
        schoolId = s.schoolId,
        academicYearId = histYearId,
        gradeLevelId = "grade_demo_i1",
        nameAr = "أ",
        capacity = 35,
        roomLabel = "قاعة تاريخية",
        isArchived = false,
        createdAtEpochMs = 1_700_000_000_000L,
        updatedAtEpochMs = 1_700_000_000_000L,
      ),
    )
    // Add historical locked exam with a 20% score for std_demo_05 (current year math locked is 88%)
    val histExamId = "exam_hist_p1_locked"
    s.db.gradesExamsDao().insertExam(
      LocalExamEntity(
        id = histExamId,
        schoolId = s.schoolId,
        academicYearId = histYearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = histSecId,
        subjectId = "subj_demo_math",
        title = "امتحان تاريخي 2024",
        examType = ExamType.FINAL.name,
        academicTerm = AcademicTerm.FINAL_YEAR.name,
        examDateIso = "2025-05-20",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.APPROVED_LOCKED.name,
        approvedByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
        approvedByRole = SchoolRole.PRINCIPAL.name,
        approvedAtEpochMs = 1_700_000_000_000L,
        createdAtEpochMs = 1_700_000_000_000L,
        updatedAtEpochMs = 1_700_000_000_000L,
      ),
    )
    s.db.gradesExamsDao().insertGrade(
      LocalStudentGradeEntity(
        id = "grade_hist_p1_locked",
        schoolId = s.schoolId,
        examId = histExamId,
        studentId = "std_demo_05",
        score = 20.0,
        note = "",
        isLocked = true,
        recordedByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
        recordedByRole = SchoolRole.PRINCIPAL.name,
        createdAtEpochMs = 1_700_000_000_000L,
        updatedAtEpochMs = 1_700_000_000_000L,
      ),
    )

    // Default principal summary MUST only include current year (88%, NOT averaged with historical 20% -> 54%)
    val currentSummaries = (s.gradesRepo.observeStudentGradeSummaries(s.schoolId, SchoolRole.PRINCIPAL).first()
      as LocalRepositoryResult.Success).data
    val stdCurrent = currentSummaries.first { it.studentId == "std_demo_05" }
    assertEquals(1, stdCurrent.examsCount)
    assertEquals(88.0, stdCurrent.overallPercent, 0.01)

    // Explicitly passing histYearId returns ONLY the historical exam (20%)
    val histSummaries = (s.gradesRepo.observeStudentGradeSummaries(
      schoolId = s.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      academicYearId = histYearId,
    ).first() as LocalRepositoryResult.Success).data
    val stdHist = histSummaries.first { it.studentId == "std_demo_05" }
    assertEquals(1, stdHist.examsCount)
    assertEquals(20.0, stdHist.overallPercent, 0.01)

    // ViewModel year switching works for PRINCIPAL
    val vm = GradesExamsViewModel(s.gradesRepo, s.schoolRepo, s.studentRepo, s.sessionManager, s.scopeResolver)
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.canSelectAcademicYear }
    assertEquals(s.yearId, vm.uiState.value.selectedAcademicYearId)
    assertFalse(vm.uiState.value.exams.any { it.id == histExamId })

    vm.selectAcademicYear(histYearId)
    waitUntil { vm.uiState.value.selectedAcademicYearId == histYearId && vm.uiState.value.exams.any { it.id == histExamId } }
    assertEquals(listOf(histExamId), vm.uiState.value.exams.map { it.id })
    assertEquals(20.0, vm.uiState.value.studentSummaries.first { it.studentId == "std_demo_05" }.overallPercent, 0.01)

    // Switch to TEACHER -> cannot select historical year, locked to current year
    s.sessionManager.switchRole(SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, s.schoolId)
    waitUntil { vm.uiState.value.activeRole == SchoolRole.TEACHER }
    assertFalse(vm.uiState.value.canSelectAcademicYear)
    assertEquals(s.yearId, vm.uiState.value.selectedAcademicYearId)
    vm.selectAcademicYear(histYearId)
    waitUntil { vm.uiState.value.selectedAcademicYearId == s.yearId }
    assertFalse(vm.uiState.value.exams.any { it.id == histExamId })
  }
}
