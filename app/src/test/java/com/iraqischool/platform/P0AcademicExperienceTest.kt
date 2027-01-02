package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.BulkAttendanceEntry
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
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileAccessResult
import com.iraqischool.platform.local.model.academicprofile.AcademicProgressionTrend
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.local.model.academicprofile.StudentAcademicProfileQuery
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.attendance.AttendanceScreen
import com.iraqischool.platform.local.ui.attendance.AttendanceViewModel
import com.iraqischool.platform.local.ui.grades.GradesExamsViewModel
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
class P0AcademicExperienceTest {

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
      produceFile = { File(tempFolder.root, "p0_acad_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    val txRunner = RoomLocalTransactionRunner(localDb)
    val foundationRepo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), IraqiDemoSchoolSeeder(localDb.localSchoolDao()))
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
      schoolRepo = SchoolAdminRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao(), localDb.studentDao(), teacherScopeResolver = scopeResolver),
      studentRepo = StudentManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao(), teacherScopeResolver = scopeResolver),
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
    check(predicate()) { "Timed out waiting for P0 academic state." }
  }

  @Test
  fun `Seeded exams carry logical Iraqi terms and newly created exam term reaches academic profile progression`() = runBlocking {
    val s = createStack()
    val seededExams = (s.gradesRepo.observeExams(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(AcademicTerm.TERM_1, seededExams.first { it.id == "exam_demo_math_locked" }.academicTerm)
    assertEquals(AcademicTerm.MID_YEAR, seededExams.first { it.id == "exam_demo_arab_review" }.academicTerm)
    assertEquals(AcademicTerm.TERM_1, seededExams.first { it.id == "exam_demo_sci_draft" }.academicTerm)

    val t1 = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
    val examId = (s.gradesRepo.createExam(
      schoolId = s.schoolId,
      actorRole = SchoolRole.TEACHER,
      actorProfileId = t1,
      sectionId = "sec_demo_i1_a",
      subjectId = "subj_demo_math",
      title = "امتحان نصف السنة رياضيات",
      examType = ExamType.MID_TERM,
      examDateIso = "2027-01-10",
      maxScore = 100.0,
      passingScore = 50.0,
      academicTerm = AcademicTerm.MID_YEAR,
    ) as LocalRepositoryResult.Success).data

    val createdExam = (s.gradesRepo.observeExams(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success)
      .data.first { it.id == examId }
    assertEquals(AcademicTerm.MID_YEAR, createdExam.academicTerm)

    // Record grade (std_demo_05 has 88% in TERM_1 math; add 96% in MID_YEAR math -> IMPROVING)
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, t1, examId, "std_demo_05", 96.0) is LocalRepositoryResult.Success)
    assertTrue(s.gradesRepo.submitExamForReview(s.schoolId, SchoolRole.TEACHER, t1, examId) is LocalRepositoryResult.Success)
    assertTrue(s.gradesRepo.approveAndLockExam(s.schoolId, SchoolRole.PRINCIPAL, IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, examId) is LocalRepositoryResult.Success)

    val profile = (s.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(
        schoolId = s.schoolId,
        studentId = "std_demo_05",
        academicYearId = s.yearId,
        actorRole = SchoolRole.PRINCIPAL,
        actorProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      ),
    ).first() as AcademicProfileAccessResult.Success).data

    val derived = profile.derivedIndicators!!
    assertEquals(listOf(AcademicTerm.TERM_1, AcademicTerm.MID_YEAR), derived.termAverages.map { it.term })
    assertEquals(AcademicProgressionTrend.IMPROVING, derived.termProgression)
  }

  @Test
  fun `Student grade summary strictly matches unified academic profile and excludes drafts and archived exams`() = runBlocking {
    val s = createStack()
    val now = System.currentTimeMillis()
    // Insert an archived APPROVED_LOCKED exam with a 10/100 score — MUST be excluded everywhere!
    s.db.gradesExamsDao().insertExam(
      LocalExamEntity(
        id = "exam_archived_math",
        schoolId = s.schoolId,
        academicYearId = s.yearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_math",
        title = "امتحان مؤرشف",
        examType = ExamType.MONTHLY.name,
        academicTerm = AcademicTerm.TERM_1.name,
        examDateIso = "2026-10-01",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.APPROVED_LOCKED.name,
        isArchived = true,
        isDemoData = false,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )
    s.db.gradesExamsDao().insertGrade(
      LocalStudentGradeEntity(
        id = "grd_archived_std5",
        schoolId = s.schoolId,
        examId = "exam_archived_math",
        studentId = "std_demo_05",
        score = 10.0,
        note = "",
        isLocked = true,
        recordedByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
        recordedByRole = SchoolRole.PRINCIPAL.name,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )

    // For std_demo_05: math locked = 88/100 (88%), science draft = 17.5/20, archived math = 10/100.
    // Expected approved summary: 1 subject, 1 exam, 88.0%, draftOrReviewCount = 1.
    val summaryStd5 = (s.gradesRepo.observeStudentGradeSummaries(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success)
      .data.first { it.studentId == "std_demo_05" }

    val profileStd5 = (s.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(
        schoolId = s.schoolId,
        studentId = "std_demo_05",
        academicYearId = s.yearId,
        actorRole = SchoolRole.PRINCIPAL,
        actorProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      ),
    ).first() as AcademicProfileAccessResult.Success).data

    val metricsStd5 = profileStd5.officialMetrics!!
    assertEquals(metricsStd5.approvedSubjectsCount, summaryStd5.approvedSubjectsCount)
    assertEquals(metricsStd5.approvedExamsCount, summaryStd5.examsCount)
    assertEquals(metricsStd5.passedApprovedExamsCount, summaryStd5.passedApprovedExamsCount)
    assertEquals(metricsStd5.failedApprovedExamsCount, summaryStd5.failedApprovedExamsCount)
    assertEquals(profileStd5.derivedIndicators!!.unweightedMeanPercentAcrossAuthorizedSubjects!!, summaryStd5.overallPercent, 0.01)
    assertEquals(88.0, summaryStd5.overallPercent, 0.01)
    assertEquals(1, summaryStd5.draftOrReviewCount)
    assertFalse(summaryStd5.isOfficialFinalGpa)
    assertFalse(summaryStd5.isWeighted)

    // For std_demo_01: ONLY UNDER_REVIEW exam (91/100) exists -> MUST have 0 approved results & draftOrReviewCount = 1
    val summaryStd1 = (s.gradesRepo.observeStudentGradeSummaries(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success)
      .data.first { it.studentId == "std_demo_01" }
    assertFalse(summaryStd1.hasApprovedResults)
    assertEquals(0, summaryStd1.examsCount)
    assertEquals(0.0, summaryStd1.overallPercent, 0.01)
    assertEquals(1, summaryStd1.draftOrReviewCount)
  }

  @Test
  fun `Bulk attendance inserts atomically, preserves existing records, blocks duplicates and out-of-scope teacher`() = runBlocking {
    val s = createStack()
    val t2 = P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID
    val targetDate = "2026-11-18"

    // Pre-record std_demo_01 as EXCUSED on targetDate — batch MUST NOT overwrite it!
    assertTrue(
      s.attendanceRepo.recordAttendance(
        s.schoolId, SchoolRole.TEACHER, t2, "sec_demo_p1_a", "std_demo_01", targetDate, AttendanceStatus.EXCUSED, "إجازة مسبقة",
      ) is LocalRepositoryResult.Success,
    )

    // Duplicate student inside same batch rejected
    val dupRes = s.attendanceRepo.recordAttendanceBatch(
      s.schoolId, SchoolRole.TEACHER, t2, "sec_demo_p1_a", targetDate,
      listOf(
        BulkAttendanceEntry("std_demo_02", AttendanceStatus.PRESENT),
        BulkAttendanceEntry("std_demo_02", AttendanceStatus.ABSENT),
      ),
    )
    assertTrue(dupRes is LocalRepositoryResult.ValidationError)

    // Out-of-scope teacher (Teacher 1 trying sec_demo_p1_a) denied
    val outOfScope = s.attendanceRepo.recordAttendanceBatch(
      s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, "sec_demo_p1_a", targetDate,
      listOf(BulkAttendanceEntry("std_demo_02", AttendanceStatus.PRESENT)),
    )
    assertTrue(outOfScope is LocalRepositoryResult.Denied)

    // Unauthorized role (ADMIN_STAFF) denied
    val deniedRole = s.attendanceRepo.recordAttendanceBatch(
      s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin", "sec_demo_p1_a", targetDate,
      listOf(BulkAttendanceEntry("std_demo_02", AttendanceStatus.PRESENT)),
    )
    assertTrue(deniedRole is LocalRepositoryResult.Denied)

    // Valid batch for Teacher 2 containing existing std_demo_01 (PRESENT attempt) + unrecorded std_demo_02 (LATE)
    val batchRes = s.attendanceRepo.recordAttendanceBatch(
      s.schoolId, SchoolRole.TEACHER, t2, "sec_demo_p1_a", targetDate,
      listOf(
        BulkAttendanceEntry("std_demo_01", AttendanceStatus.PRESENT),
        BulkAttendanceEntry("std_demo_02", AttendanceStatus.LATE, "تأخر 5 دقائق"),
      ),
    ) as LocalRepositoryResult.Success

    assertEquals(1, batchRes.data.insertedCount)
    assertEquals(1, batchRes.data.skippedExistingCount)

    // Verify existing std_demo_01 remained EXCUSED and std_demo_02 persisted as LATE
    val all = (s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val r1 = all.first { it.studentId == "std_demo_01" && it.attendanceDateIso == targetDate }
    val r2 = all.first { it.studentId == "std_demo_02" && it.attendanceDateIso == targetDate }
    assertEquals(AttendanceStatus.EXCUSED, r1.status)
    assertEquals(AttendanceStatus.LATE, r2.status)
  }

  @Test
  fun `GradesExamsViewModel filters CreateExamDialog sections and subjects strictly to teacher assigned pairs`() = runBlocking {
    val s = createStack(SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID)
    val vm = GradesExamsViewModel(
      gradesRepo = s.gradesRepo,
      schoolAdminRepo = s.schoolRepo,
      studentRepo = s.studentRepo,
      sessionManager = s.sessionManager,
      teacherScopeResolver = s.scopeResolver,
    )
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.isTeacherScoped && vm.uiState.value.assignedPairs.isNotEmpty() }

    val t1Sections = vm.uiState.value.availableCreateSections.map { it.id }.toSet()
    assertTrue("Teacher 1 must see assigned sec_demo_i1_a", "sec_demo_i1_a" in t1Sections)
    assertFalse("Teacher 1 must NOT see unassigned sec_demo_p1_a", "sec_demo_p1_a" in t1Sections)

    val t1SubjectsInI1A = vm.uiState.value.availableCreateSubjectsForSection("sec_demo_i1_a").map { it.id }.toSet()
    assertEquals(setOf("subj_demo_math"), t1SubjectsInI1A)
    assertTrue(vm.uiState.value.availableCreateSubjectsForSection("sec_demo_p1_a").isEmpty())

    // PRINCIPAL still sees full school sections and subjects
    s.sessionManager.switchRole(SchoolRole.PRINCIPAL, IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, s.schoolId)
    waitUntil { vm.uiState.value.activeRole == SchoolRole.PRINCIPAL && !vm.uiState.value.isTeacherScoped }
    assertTrue(vm.uiState.value.availableCreateSections.size > t1Sections.size)
    assertTrue(vm.uiState.value.availableCreateSubjectsForSection("sec_demo_p1_a").size > 1)
  }

  @Test
  fun `Bulk attendance UI marks all present, overrides one student to absent, and persists session atomically`() {
    val s = createStack(SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID)
    val vm = AttendanceViewModel(s.attendanceRepo, s.schoolRepo, s.studentRepo, s.sessionManager)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          AttendanceScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.records.isNotEmpty() }
    composeRule.runOnIdle {
      vm.selectSectionFilter("sec_demo_p1_a")
      vm.updateDateFilter("2026-11-19")
    }
    waitUntil { vm.uiState.value.sectionFilterId == "sec_demo_p1_a" && vm.uiState.value.dateFilterIso == "2026-11-19" }

    val sectionStudents = vm.uiState.value.students.filter { it.sectionId == "sec_demo_p1_a" && !it.isArchived }
    assertTrue("Need at least 2 unrecorded students for bulk UI test", sectionStudents.size >= 2)
    val absentStudent = sectionStudents.first()

    composeRule.onNodeWithTag("bulk_attendance_mark_all_present").performScrollTo().assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("bulk_attendance_save_button").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("quick_record_${absentStudent.studentCode}_ABSENT").performScrollTo().performClick()
    composeRule.onNodeWithTag("bulk_attendance_save_button").performScrollTo().performClick()

    waitUntil {
      val forDate = vm.uiState.value.records.filter { it.sectionId == "sec_demo_p1_a" && it.attendanceDateIso == "2026-11-19" }
      forDate.size == sectionStudents.size && !vm.uiState.value.isSaving
    }
    val saved = vm.uiState.value.records.filter { it.sectionId == "sec_demo_p1_a" && it.attendanceDateIso == "2026-11-19" }
    assertEquals(AttendanceStatus.ABSENT, saved.first { it.studentId == absentStudent.id }.status)
    assertTrue(saved.filter { it.studentId != absentStudent.id }.all { it.status == AttendanceStatus.PRESENT })
  }
}
