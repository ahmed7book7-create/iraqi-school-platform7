package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAcademicChangeLogEntity
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalAttendanceRecordEntity
import com.iraqischool.platform.local.data.db.LocalClassroomNoteEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSectionEntity
import com.iraqischool.platform.local.data.db.LocalStudentEnrollmentEntity
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.db.LocalTeacherEntity
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.RoomLocalTransactionRunner
import com.iraqischool.platform.local.data.repository.StudentAcademicProfileRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeEventType
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeVisibilityScope
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileAccessResult
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileSubjectEntry
import com.iraqischool.platform.local.model.academicprofile.AcademicProgressionTrend
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.local.model.academicprofile.EnrollmentRecordStatus
import com.iraqischool.platform.local.model.academicprofile.StudentAcademicProfileQuery
import com.iraqischool.platform.local.model.academicprofile.StudentAcademicProfileSnapshot
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.students.AcademicYearOption
import com.iraqischool.platform.local.ui.students.StudentAcademicProfileScreen
import com.iraqischool.platform.local.ui.students.StudentAcademicProfileUiState
import com.iraqischool.platform.local.ui.students.StudentManagementScreen
import com.iraqischool.platform.local.ui.students.StudentManagementUiState
import com.iraqischool.platform.local.ui.students.StudentManagementViewModel
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3AcademicProfileTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val openDbs = mutableListOf<LocalSchoolDatabase>()
  private val baseTime = 1_766_307_600_000L

  @After
  fun tearDown() {
    openDbs.forEach { it.close() }
    openDbs.clear()
  }

  private suspend fun createRichEnv(): TestEnv {
    val context: Context = ApplicationProvider.getApplicationContext()
    val db = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { openDbs.add(it) }

    val seed = IraqiDemoSchoolSeeder(db.localSchoolDao(), { baseTime }).ensureSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao(), { baseTime }).ensureSeeded(seed.schoolId)
    P32TeacherLinksDemoSeeder(db, { baseTime }).ensureSeeded(seed.schoolId)

    val currentYearId = db.localSchoolDao().getCurrentActiveAcademicYear(seed.schoolId)!!.id
    val historicalYearId = "year_hist_2024_2025"

    // Historical year + section + historical enrollment for std_demo_05
    db.localSchoolDao().insertAcademicYear(
      LocalAcademicYearEntity(
        id = historicalYearId,
        schoolId = seed.schoolId,
        label = "2024-2025",
        startDateIso = "2024-09-20",
        endDateIso = "2025-06-15",
        isCurrent = false,
        isArchived = false,
        createdAtEpochMs = baseTime,
      ),
    )
    db.schoolStructureDao().insertSection(
      LocalSectionEntity(
        id = "sec_hist_p6_a",
        schoolId = seed.schoolId,
        academicYearId = historicalYearId,
        gradeLevelId = "grade_demo_p6",
        nameAr = "أ",
        capacity = 30,
        isArchived = false,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
      ),
    )
    db.studentEnrollmentDao().insertEnrollment(
      LocalStudentEnrollmentEntity(
        id = "enr_hist_std_05",
        schoolId = seed.schoolId,
        studentId = "std_demo_05",
        academicYearId = historicalYearId,
        gradeLevelId = "grade_demo_p6",
        sectionId = "sec_hist_p6_a",
        enrollmentStatus = EnrollmentRecordStatus.PROMOTED.name,
        startDateIso = "2024-09-20",
        endDateIso = "2025-06-15",
        isCurrent = false,
        reasonAr = "ترقية إلى الصف الأول المتوسط",
        recordedByProfileId = seed.defaultPrincipalProfileId,
        recordedByRole = SchoolRole.PRINCIPAL.name,
        createdAtEpochMs = baseTime - 10_000L,
        updatedAtEpochMs = baseTime - 10_000L,
      ),
    )

    // Add a non-blank sensitive note to std_demo_05
    val std05 = db.studentDao().getStudentById(seed.schoolId, "std_demo_05")!!
    db.studentDao().updateStudent(std05.copy(notes = "ملاحظة أسرية حساسة"))

    // Exams for std_demo_05 in sec_demo_i1_a:
    // 1) Math (owned by tchr_demo_01): APPROVED_LOCKED in TERM_1 (score 90/100 = 90%) + DRAFT (score 75/100)
    // 2) Science (owned by tchr_demo_04): APPROVED_LOCKED in MID_YEAR (score 80/100 = 80%)
    //    + UNDER_REVIEW (score 20/100) + UNSPECIFIED APPROVED_LOCKED (score 10/10 = 100%)
    //    + Unlocked mismatch exam (APPROVED_LOCKED exam with isLocked=false grade)
    val exams = listOf(
      LocalExamEntity(
        id = "ex_math_t1",
        schoolId = seed.schoolId,
        academicYearId = currentYearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_math",
        title = "امتحان الرياضيات الفصل الأول",
        examType = ExamType.MONTHLY.name,
        examDateIso = "2025-11-10",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.APPROVED_LOCKED.name,
        approvedByProfileId = seed.defaultPrincipalProfileId,
        approvedByRole = SchoolRole.PRINCIPAL.name,
        approvedAtEpochMs = baseTime,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
        academicTerm = AcademicTerm.TERM_1.name,
      ),
      LocalExamEntity(
        id = "ex_math_draft",
        schoolId = seed.schoolId,
        academicYearId = currentYearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_math",
        title = "مسودة رياضيات سرية للمعلم المالك",
        examType = ExamType.DAILY_QUIZ.name,
        examDateIso = "2025-11-20",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.DRAFT.name,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
        academicTerm = AcademicTerm.TERM_1.name,
      ),
      LocalExamEntity(
        id = "ex_sci_mid",
        schoolId = seed.schoolId,
        academicYearId = currentYearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_sci",
        title = "امتحان العلوم نصف السنة سري العنوان",
        examType = ExamType.MID_TERM.name,
        examDateIso = "2026-01-20",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.APPROVED_LOCKED.name,
        approvedByProfileId = seed.defaultPrincipalProfileId,
        approvedByRole = SchoolRole.PRINCIPAL.name,
        approvedAtEpochMs = baseTime,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
        academicTerm = AcademicTerm.MID_YEAR.name,
      ),
      LocalExamEntity(
        id = "ex_sci_review",
        schoolId = seed.schoolId,
        academicYearId = currentYearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_sci",
        title = "امتحان علوم قيد المراجعة مخفي",
        examType = ExamType.MONTHLY.name,
        examDateIso = "2026-02-01",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.UNDER_REVIEW.name,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
        academicTerm = AcademicTerm.TERM_2.name,
      ),
      LocalExamEntity(
        id = "ex_sci_unspec",
        schoolId = seed.schoolId,
        academicYearId = currentYearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_sci",
        title = "نشاط علوم غير محدد الفترة",
        examType = ExamType.DAILY_QUIZ.name,
        examDateIso = "2026-02-05",
        maxScore = 10.0,
        passingScore = 5.0,
        workflowStatus = GradeWorkflowStatus.APPROVED_LOCKED.name,
        approvedByProfileId = seed.defaultPrincipalProfileId,
        approvedByRole = SchoolRole.PRINCIPAL.name,
        approvedAtEpochMs = baseTime,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
        academicTerm = AcademicTerm.UNSPECIFIED.name,
      ),
      LocalExamEntity(
        id = "ex_sci_unlocked_mismatch",
        schoolId = seed.schoolId,
        academicYearId = currentYearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_sci",
        title = "علوم غير متطابق القفل",
        examType = ExamType.MONTHLY.name,
        examDateIso = "2026-02-10",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.APPROVED_LOCKED.name,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
        academicTerm = AcademicTerm.TERM_2.name,
      ),
    )
    db.gradesExamsDao().insertExams(exams)

    val grades = listOf(
      LocalStudentGradeEntity("gr_math_t1", seed.schoolId, "ex_math_t1", "std_demo_05", 90.0, "", true, seed.defaultPrincipalProfileId, SchoolRole.PRINCIPAL.name, baseTime, baseTime),
      LocalStudentGradeEntity("gr_math_draft", seed.schoolId, "ex_math_draft", "std_demo_05", 75.0, "", false, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, SchoolRole.TEACHER.name, baseTime, baseTime),
      LocalStudentGradeEntity("gr_sci_mid", seed.schoolId, "ex_sci_mid", "std_demo_05", 80.0, "", true, seed.defaultPrincipalProfileId, SchoolRole.PRINCIPAL.name, baseTime, baseTime),
      LocalStudentGradeEntity("gr_sci_review", seed.schoolId, "ex_sci_review", "std_demo_05", 20.0, "", false, seed.defaultPrincipalProfileId, SchoolRole.TEACHER.name, baseTime, baseTime),
      LocalStudentGradeEntity("gr_sci_unspec", seed.schoolId, "ex_sci_unspec", "std_demo_05", 10.0, "", true, seed.defaultPrincipalProfileId, SchoolRole.PRINCIPAL.name, baseTime, baseTime),
      LocalStudentGradeEntity("gr_sci_mismatch", seed.schoolId, "ex_sci_unlocked_mismatch", "std_demo_05", 40.0, "", false, seed.defaultPrincipalProfileId, SchoolRole.PRINCIPAL.name, baseTime, baseTime),
    )
    db.gradesExamsDao().insertGrades(grades)

    // Attendance for std_demo_05
    db.attendanceDao().insertRecords(
      listOf(
        LocalAttendanceRecordEntity("att_05_1", seed.schoolId, currentYearId, "grade_demo_i1", "sec_demo_i1_a", "std_demo_05", "2025-11-10", AttendanceStatus.PRESENT.name, "", seed.defaultPrincipalProfileId, SchoolRole.PRINCIPAL.name, false, baseTime, baseTime),
        LocalAttendanceRecordEntity("att_05_2", seed.schoolId, currentYearId, "grade_demo_i1", "sec_demo_i1_a", "std_demo_05", "2025-11-11", AttendanceStatus.ABSENT.name, "", seed.defaultPrincipalProfileId, SchoolRole.PRINCIPAL.name, false, baseTime, baseTime),
      ),
    )

    // Classroom notes: one for math (owner) and one for science (must stay hidden from math teacher!)
    db.educationalToolsDao().insertClassroomNotes(
      listOf(
        LocalClassroomNoteEntity("note_math_05", seed.schoolId, currentYearId, "grade_demo_i1", "sec_demo_i1_a", "subj_demo_math", "std_demo_05", "2025-11-12", "PARTICIPATION", 5, "ملاحظة رياضيات مرئية للمالك", "استمر", false, false, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, SchoolRole.TEACHER.name, baseTime, baseTime),
        LocalClassroomNoteEntity("note_sci_05", seed.schoolId, currentYearId, "grade_demo_i1", "sec_demo_i1_a", "subj_demo_sci", "std_demo_05", "2025-11-13", "BEHAVIOR", 2, "ملاحظة علوم سرية محجوبة", "متابعة", false, false, seed.defaultPrincipalProfileId, SchoolRole.TEACHER.name, baseTime, baseTime),
      ),
    )

    // Change logs: OFFICIAL_LOCKED (redacted for non-owner), SUBJECT_OWNER_ONLY (hidden from non-owner), ADMIN_ONLY
    db.academicChangeLogDao().insertLogs(
      listOf(
        LocalAcademicChangeLogEntity("cl_sci_locked", seed.schoolId, currentYearId, null, "sec_demo_i1_a", "subj_demo_sci", "ex_sci_mid", AcademicChangeEventType.EXAM_APPROVED_LOCKED.name, AcademicChangeVisibilityScope.OFFICIAL_LOCKED.name, "UNDER_REVIEW", "APPROVED_LOCKED", "اعتماد سري التفصيل", seed.defaultPrincipalProfileId, SchoolRole.PRINCIPAL.name, baseTime + 100),
        LocalAcademicChangeLogEntity("cl_sci_grade", seed.schoolId, currentYearId, "std_demo_05", "sec_demo_i1_a", "subj_demo_sci", "ex_sci_review", AcademicChangeEventType.GRADE_UPDATED.name, AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY.name, "15", "20", "تعديل درجة علوم", seed.defaultPrincipalProfileId, SchoolRole.TEACHER.name, baseTime + 200),
        LocalAcademicChangeLogEntity("cl_math_grade", seed.schoolId, currentYearId, "std_demo_05", "sec_demo_i1_a", "subj_demo_math", "ex_math_draft", AcademicChangeEventType.GRADE_CREATED.name, AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY.name, null, "75", "رصد درجة رياضيات", P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, SchoolRole.TEACHER.name, baseTime + 300),
        LocalAcademicChangeLogEntity("cl_admin_enroll", seed.schoolId, currentYearId, "std_demo_05", "sec_demo_i1_a", null, null, AcademicChangeEventType.STUDENT_ENROLLED.name, AcademicChangeVisibilityScope.ADMIN_ONLY.name, null, "active", "تسجيل إداري", seed.defaultPrincipalProfileId, SchoolRole.PRINCIPAL.name, baseTime + 400),
      ),
    )

    val scopeResolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())
    val profileRepo = StudentAcademicProfileRepository(
      schoolDao = db.localSchoolDao(),
      structureDao = db.schoolStructureDao(),
      teacherDao = db.teacherDao(),
      studentDao = db.studentDao(),
      enrollmentDao = db.studentEnrollmentDao(),
      attendanceDao = db.attendanceDao(),
      gradesDao = db.gradesExamsDao(),
      toolsDao = db.educationalToolsDao(),
      changeLogDao = db.academicChangeLogDao(),
      teacherScopeResolver = scopeResolver,
    )
    val studentRepo = StudentManagementRepository(
      schoolDao = db.localSchoolDao(),
      structureDao = db.schoolStructureDao(),
      studentDao = db.studentDao(),
      teacherScopeResolver = scopeResolver,
      enrollmentDao = db.studentEnrollmentDao(),
      changeLogDao = db.academicChangeLogDao(),
      transactionRunner = RoomLocalTransactionRunner(db),
    )
    return TestEnv(db, seed.schoolId, currentYearId, historicalYearId, seed.defaultPrincipalProfileId, profileRepo, studentRepo)
  }

  private data class TestEnv(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val currentYearId: String,
    val historicalYearId: String,
    val principalId: String,
    val profileRepo: StudentAcademicProfileRepository,
    val studentRepo: StudentManagementRepository,
  )

  @Test
  fun `R2 unified redaction hides guardianName and PII from TEACHER across all three repository paths`() = runBlocking {
    val env = createRichEnv()
    val teacherProfileId = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID

    // Path 1: StudentManagementRepository.observeStudents
    val listRes = env.studentRepo.observeStudents(env.schoolId, SchoolRole.TEACHER, teacherProfileId).first()
    val std05List = (listRes as LocalRepositoryResult.Success).data.first { it.id == "std_demo_05" }
    assertEquals("", std05List.guardianName)
    assertEquals("", std05List.guardianPhone)
    assertEquals("", std05List.address)
    assertEquals("", std05List.notes)

    // Path 2: StudentManagementRepository.getStudentById
    val detailRes = env.studentRepo.getStudentById(env.schoolId, SchoolRole.TEACHER, teacherProfileId, "std_demo_05")
    val std05Detail = (detailRes as LocalRepositoryResult.Success).data
    assertEquals("", std05Detail.guardianName)
    assertEquals("", std05Detail.guardianPhone)
    assertEquals("", std05Detail.address)
    assertEquals("", std05Detail.notes)

    // Path 3: StudentAcademicProfileRepository.observeStudentProfile
    val profileRes = env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, SchoolRole.TEACHER, teacherProfileId),
    ).first()
    assertTrue(profileRes is AcademicProfileAccessResult.Success)
    val snapshot = (profileRes as AcademicProfileAccessResult.Success).data
    assertNull(snapshot.sensitiveContact)
    assertEquals("STD-DEMO-105", snapshot.basicIdentity.studentCode)

    // Leadership & ADMIN_STAFF still see full sensitiveContact including guardianName
    for (role in listOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.ADMIN_STAFF)) {
      val staffId = env.db.localSchoolDao().getStaffProfileByRole(env.schoolId, role.name)?.id ?: env.principalId
      val res = env.profileRepo.observeStudentProfile(
        StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, role, staffId),
      ).first()
      val snap = (res as AcademicProfileAccessResult.Success).data
      val contact = requireNotNull(snap.sensitiveContact)
      assertEquals("قاسم نوري", contact.guardianName)
      assertEquals("07800000105", contact.guardianPhone)
      assertEquals("حي الجامعة - محلة 632", contact.address)
      assertEquals("ملاحظة أسرية حساسة", contact.studentNotes)
    }
  }

  @Test
  fun `Decision A and reopen reactivity isolate other subject drafts notes and unlocked scores`() = runBlocking {
    val env = createRichEnv()
    val teacherProfileId = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID

    val resBefore = env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, SchoolRole.TEACHER, teacherProfileId),
    ).first()
    val snap = (resBefore as AcademicProfileAccessResult.Success).data

    // Owned math entry: full details + draft + note
    val mathEntry = snap.subjectEntries.first { it.subjectId == "subj_demo_math" }
    assertTrue(mathEntry is AcademicProfileSubjectEntry.OwnedOrLeadershipEntry)
    val mathOwned = mathEntry as AcademicProfileSubjectEntry.OwnedOrLeadershipEntry
    assertTrue(mathOwned.isCurrentViewerOwner)
    assertEquals(1, mathOwned.draftOrReviewCount)
    assertEquals(1, mathOwned.classroomNotes.size)
    assertEquals("ملاحظة رياضيات مرئية للمالك", mathOwned.classroomNotes.first().observation)

    // Non-owner science entry: strictly ReadOnlyApprovedSummaryEntry from APPROVED_LOCKED & isLocked == true
    // ex_sci_mid (80/100=80%) and ex_sci_unspec (10/10=100%) -> 2 approved exams, unweighted mean = 90.0%!
    // ex_sci_review (UNDER_REVIEW) & ex_sci_unlocked_mismatch (isLocked=false) MUST be excluded!
    val sciEntry = snap.subjectEntries.first { it.subjectId == "subj_demo_sci" }
    assertTrue(sciEntry is AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry)
    val sciSummary = (sciEntry as AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry).summary
    assertEquals(2, sciSummary.approvedExamsCount)
    assertEquals(90.0, sciSummary.unweightedApprovedPercent, 0.01)
    assertFalse(sciSummary.isWeighted)
    assertEquals(GradeWorkflowStatus.APPROVED_LOCKED, sciSummary.sourceStatus)

    // Decision D & DEC-03: official GPA is null, derived indicators non-official & UNSPECIFIED excluded from trend
    assertNull(snap.officialMetrics!!.officialFinalGpaPercent)
    val derived = requireNotNull(snap.derivedIndicators)
    assertFalse(derived.isOfficial)
    assertFalse(derived.isWeighted)
    // Term averages contain ONLY TERM_1 (90%) and MID_YEAR (80%), NOT UNSPECIFIED -> delta = -10% -> DECLINING
    assertEquals(listOf(AcademicTerm.TERM_1, AcademicTerm.MID_YEAR), derived.termAverages.map { it.term })
    assertEquals(AcademicProgressionTrend.DECLINING, derived.termProgression)

    // Change logs: cl_sci_grade & cl_admin_enroll hidden; cl_sci_locked redacted; cl_math_grade full
    val logIds = snap.changeLogs.map { it.id }.toSet()
    assertTrue("cl_math_grade" in logIds)
    assertTrue("cl_sci_locked" in logIds)
    assertFalse("cl_sci_grade" in logIds)
    assertFalse("cl_admin_enroll" in logIds)
    val redactedSciLog = snap.changeLogs.first { it.id == "cl_sci_locked" }
    assertNull(redactedSciLog.previousValue)
    assertNull(redactedSciLog.newValue)
    assertNull(redactedSciLog.reasonAr)

    // Reopen both approved science exams -> science summary MUST disappear immediately!
    env.db.gradesExamsDao().reopenLockedExamAtomically(env.schoolId, "ex_sci_mid", GradeWorkflowStatus.UNDER_REVIEW.name, baseTime + 900)
    env.db.gradesExamsDao().reopenLockedExamAtomically(env.schoolId, "ex_sci_unspec", GradeWorkflowStatus.DRAFT.name, baseTime + 901)

    val resAfter = env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, SchoolRole.TEACHER, teacherProfileId),
    ).first()
    val snapAfter = (resAfter as AcademicProfileAccessResult.Success).data
    assertTrue(snapAfter.subjectEntries.none { it.subjectId == "subj_demo_sci" })
    assertEquals(listOf(AcademicTerm.TERM_1), snapAfter.derivedIndicators!!.termAverages.map { it.term })
    assertEquals(AcademicProgressionTrend.INSUFFICIENT_DATA, snapAfter.derivedIndicators.termProgression)
  }

  @Test
  fun `DEC-02 Option A and Decision E restrict TEACHER to current placement and current year while leadership sees history`() = runBlocking {
    val env = createRichEnv()
    val teacherProfileId = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID

    // TEACHER denied on historical academic year
    val histDenied = env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.historicalYearId, SchoolRole.TEACHER, teacherProfileId),
    ).first()
    assertTrue(histDenied is AcademicProfileAccessResult.Denied)

    // TEACHER sees ONLY current placement row (NOT enr_hist_std_05) with blank reasonAr
    val teacherCurrent = env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, SchoolRole.TEACHER, teacherProfileId),
    ).first() as AcademicProfileAccessResult.Success
    assertEquals(1, teacherCurrent.data.enrollmentHistory.size)
    assertTrue(teacherCurrent.data.enrollmentHistory.first().isCurrent)
    assertEquals(env.currentYearId, teacherCurrent.data.enrollmentHistory.first().academicYearId)
    assertEquals("", teacherCurrent.data.enrollmentHistory.first().reasonAr)

    // PRINCIPAL and ADMIN_STAFF see FULL history including historical year
    for (role in listOf(SchoolRole.PRINCIPAL, SchoolRole.ADMIN_STAFF)) {
      val staffId = env.db.localSchoolDao().getStaffProfileByRole(env.schoolId, role.name)?.id ?: env.principalId
      val snap = (env.profileRepo.observeStudentProfile(
        StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, role, staffId),
      ).first() as AcademicProfileAccessResult.Success).data
      assertEquals(2, snap.enrollmentHistory.size)
      assertTrue(snap.enrollmentHistory.any { it.id == "enr_hist_std_05" })

      // Historical year profile works for leadership/ADMIN_STAFF
      val histSnap = (env.profileRepo.observeStudentProfile(
        StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.historicalYearId, role, staffId),
      ).first() as AcademicProfileAccessResult.Success).data
      assertTrue(histSnap.isHistoricalYear)
      assertEquals("sec_hist_p6_a", histSnap.basicIdentity.sectionId)
      if (role == SchoolRole.ADMIN_STAFF) {
        assertTrue(histSnap.subjectEntries.isEmpty())
        assertNull(histSnap.officialMetrics)
        assertNull(histSnap.derivedIndicators)
      }
    }
  }

  @Test
  fun `Fail-Closed denies ACCOUNTANT TECH_ADMIN unlinked teacher zero-assignment teacher and out-of-scope student`() = runBlocking {
    val env = createRichEnv()
    val teacherProfileId = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID

    // ACCOUNTANT & TECH_ADMIN always Denied
    for (role in listOf(SchoolRole.ACCOUNTANT, SchoolRole.TECH_ADMIN)) {
      val res = env.profileRepo.observeStudentProfile(
        StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, role, env.principalId),
      ).first()
      assertTrue("Role $role must be denied", res is AcademicProfileAccessResult.Denied)
    }

    // Out-of-scope student (std_demo_01 is in sec_demo_p1_a) -> Denied
    assertTrue(
      env.profileRepo.observeStudentProfile(
        StudentAcademicProfileQuery(env.schoolId, "std_demo_01", env.currentYearId, SchoolRole.TEACHER, teacherProfileId),
      ).first() is AcademicProfileAccessResult.Denied,
    )

    // Unlinked teacher profile -> Denied
    assertTrue(
      env.profileRepo.observeStudentProfile(
        StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, SchoolRole.TEACHER, "missing_profile"),
      ).first() is AcademicProfileAccessResult.Denied,
    )

    // Null TeacherScopeResolver -> Denied
    val noResolverRepo = StudentAcademicProfileRepository(
      schoolDao = env.db.localSchoolDao(),
      structureDao = env.db.schoolStructureDao(),
      teacherDao = env.db.teacherDao(),
      studentDao = env.db.studentDao(),
      enrollmentDao = env.db.studentEnrollmentDao(),
      attendanceDao = env.db.attendanceDao(),
      gradesDao = env.db.gradesExamsDao(),
      toolsDao = env.db.educationalToolsDao(),
      changeLogDao = env.db.academicChangeLogDao(),
      teacherScopeResolver = null,
    )
    assertTrue(
      noResolverRepo.observeStudentProfile(
        StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, SchoolRole.TEACHER, teacherProfileId),
      ).first() is AcademicProfileAccessResult.Denied,
    )

    // Teacher linked to active record with 0 assignments -> Denied
    env.db.teacherDao().insertTeacher(
      LocalTeacherEntity(
        id = "tchr_zero_asg",
        schoolId = env.schoolId,
        employeeCode = "TCH-ZERO",
        fullName = "معلم بدون إسناد",
        specialization = "عام",
        phone = "07700000999",
        email = "zero@example.invalid",
        hireDateIso = "2024-01-01",
        employmentStatus = TeacherEmploymentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = false,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
      ),
    )
    env.db.localSchoolDao().insertStaffProfile(
      com.iraqischool.platform.local.data.db.LocalStaffProfileEntity(
        id = "prof_zero_asg",
        schoolId = env.schoolId,
        roleName = SchoolRole.TEACHER.name,
        displayName = "معلم بلا إسناد",
        jobTitleAr = "معلم",
        isActive = true,
        isDemoData = false,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
      ),
    )
    env.db.localSchoolDao().insertTeacherLink(
      com.iraqischool.platform.local.data.db.LocalStaffTeacherLinkEntity(
        profileId = "prof_zero_asg",
        schoolId = env.schoolId,
        teacherId = "tchr_zero_asg",
        linkedByProfileId = env.principalId,
        linkedAtEpochMs = baseTime,
      ),
    )
    assertTrue(
      env.profileRepo.observeStudentProfile(
        StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, SchoolRole.TEACHER, "prof_zero_asg"),
      ).first() is AcademicProfileAccessResult.Denied,
    )
  }

  @Test
  fun `StudentAcademicProfileScreen renders strictly authorized cards for PRINCIPAL TEACHER and ADMIN_STAFF`() {
    runBlocking {
    val env = createRichEnv()
    val teacherProfileId = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID

    val principalSnap = (env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, SchoolRole.PRINCIPAL, env.principalId),
    ).first() as AcademicProfileAccessResult.Success).data

    val teacherSnap = (env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, SchoolRole.TEACHER, teacherProfileId),
    ).first() as AcademicProfileAccessResult.Success).data

    val adminId = env.db.localSchoolDao().getStaffProfileByRole(env.schoolId, SchoolRole.ADMIN_STAFF.name)!!.id
    val adminSnap = (env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(env.schoolId, "std_demo_05", env.currentYearId, SchoolRole.ADMIN_STAFF, adminId),
    ).first() as AcademicProfileAccessResult.Success).data

    val uiState = androidx.compose.runtime.mutableStateOf<StudentAcademicProfileUiState>(
      StudentAcademicProfileUiState.Ready(
        snapshot = principalSnap,
        availableYears = listOf(
          AcademicYearOption(env.currentYearId, "2025-2026", true),
          AcademicYearOption(env.historicalYearId, "2024-2025", false),
        ),
        selectedYearId = env.currentYearId,
        canSelectAcademicYear = true,
      ),
    )

    composeRule.setContent {
      IraqiSchoolPlatformTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          StudentAcademicProfileScreen(
            state = uiState.value,
            onSelectAcademicYear = {},
            onBackClick = {},
          )
        }
      }
    }

    // 1. PRINCIPAL: year selector + all 5 cards + sensitive contact + non-official disclaimer
    composeRule.onNodeWithTag("profile_year_selector").assertIsDisplayed()
    composeRule.onNodeWithTag("profile_card_identity").assertIsDisplayed()
    composeRule.onNodeWithTag("profile_sensitive_contact_section").assertIsDisplayed()
    composeRule.onNodeWithTag("student_academic_profile_list").performScrollToNode(hasTestTag("profile_card_official_metrics"))
    composeRule.onNodeWithTag("profile_card_official_metrics").assertIsDisplayed()
    composeRule.onNodeWithTag("student_academic_profile_list").performScrollToNode(hasTestTag("profile_card_subjects"))
    composeRule.onNodeWithTag("profile_card_subjects").assertIsDisplayed()
    composeRule.onNodeWithTag("student_academic_profile_list").performScrollToNode(hasTestTag("profile_card_derived_indicators"))
    composeRule.onNodeWithTag("profile_card_derived_indicators").assertIsDisplayed()
    composeRule.onNodeWithTag("student_academic_profile_list").performScrollToNode(hasTestTag("profile_card_history"))
    composeRule.onNodeWithTag("profile_card_history").assertIsDisplayed()

    // 2. TEACHER: NO year selector, NO sensitive contact, read-only summary badge for sci, current placement only
    composeRule.runOnUiThread {
      uiState.value = StudentAcademicProfileUiState.Ready(
        snapshot = teacherSnap,
        availableYears = listOf(AcademicYearOption(env.currentYearId, "2025-2026", true)),
        selectedYearId = env.currentYearId,
        canSelectAcademicYear = false,
      )
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("profile_year_selector").assertDoesNotExist()
    composeRule.onNodeWithTag("profile_sensitive_contact_section").assertDoesNotExist()
    composeRule.onNodeWithText("قاسم نوري", substring = true).assertDoesNotExist()
    composeRule.onNodeWithText("امتحان العلوم نصف السنة سري العنوان", substring = true).assertDoesNotExist()
    composeRule.onNodeWithText("ملاحظة علوم سرية محجوبة", substring = true).assertDoesNotExist()
    composeRule.onNodeWithTag("student_academic_profile_list").performScrollToNode(hasTestTag("profile_subject_summary_subj_demo_sci"))
    composeRule.onNodeWithText("ملخص معتمد للقراءة فقط", substring = true).assertIsDisplayed()

    // 3. ADMIN_STAFF: ONLY Card 1 (with contact) and Card 5; NO metrics/subjects/indicators cards
    composeRule.runOnUiThread {
      uiState.value = StudentAcademicProfileUiState.Ready(
        snapshot = adminSnap,
        availableYears = listOf(
          AcademicYearOption(env.currentYearId, "2025-2026", true),
          AcademicYearOption(env.historicalYearId, "2024-2025", false),
        ),
        selectedYearId = env.currentYearId,
        canSelectAcademicYear = true,
      )
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("student_academic_profile_list").performScrollToNode(hasTestTag("profile_card_identity"))
    composeRule.onNodeWithTag("profile_card_identity").assertIsDisplayed()
    composeRule.onNodeWithTag("profile_sensitive_contact_section").assertIsDisplayed()
    composeRule.onNodeWithTag("profile_card_official_metrics").assertDoesNotExist()
    composeRule.onNodeWithTag("profile_card_subjects").assertDoesNotExist()
    composeRule.onNodeWithTag("profile_card_derived_indicators").assertDoesNotExist()
    composeRule.onNodeWithTag("student_academic_profile_list").performScrollToNode(hasTestTag("profile_card_history"))
    composeRule.onNodeWithTag("profile_card_history").assertIsDisplayed()
    }
  }

  @Test
  fun `StudentManagementScreen omits empty guardian line for TEACHER and invokes profile callback`() {
    runBlocking {
    val env = createRichEnv()
    val context: Context = ApplicationProvider.getApplicationContext()
    val sessionManager = LocalSessionManager(context)
    val schoolAdminRepo = SchoolAdminRepository(
      schoolDao = env.db.localSchoolDao(),
      structureDao = env.db.schoolStructureDao(),
      teacherDao = env.db.teacherDao(),
      studentDao = env.db.studentDao(),
      teacherScopeResolver = TeacherScopeResolver(env.db.localSchoolDao(), env.db.teacherDao()),
    )
    val vm = StudentManagementViewModel(env.studentRepo, schoolAdminRepo, sessionManager)
    var openedStudentId: String? = null

    val redactedStudent = StudentModel(
      id = "std_demo_05",
      schoolId = env.schoolId,
      academicYearId = env.currentYearId,
      academicYearLabel = "2025-2026",
      gradeLevelId = "grade_demo_i1",
      gradeLevelNameAr = "الأول المتوسط",
      sectionId = "sec_demo_i1_a",
      sectionNameAr = "أ",
      studentCode = "STD-DEMO-105",
      fullName = "حيدر قاسم (تجريبي)",
      gender = StudentGender.MALE,
      dateOfBirthIso = "2013-02-14",
      guardianName = "",
      guardianPhone = "",
      address = "",
      enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
      notes = "",
      isArchived = false,
      isDemoData = true,
    )

    composeRule.setContent {
      IraqiSchoolPlatformTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          StudentManagementScreen(
            state = StudentManagementUiState(
              isLoading = false,
              schoolId = env.schoolId,
              activeRole = SchoolRole.TEACHER,
              students = listOf(redactedStudent),
            ),
            onBackClick = {},
            viewModel = vm,
            onOpenAcademicProfile = { openedStudentId = it.id },
          )
        }
      }
    }

    composeRule.onNodeWithText("ولي الأمر:", substring = true).assertDoesNotExist()
    composeRule.onNode(
      hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
    ).performScrollToNode(hasTestTag("open_student_profile_STD-DEMO-105"))
    composeRule.onNodeWithTag("open_student_profile_STD-DEMO-105").assertIsDisplayed().performClick()
    assertEquals("std_demo_05", openedStudentId)
    }
  }
}
