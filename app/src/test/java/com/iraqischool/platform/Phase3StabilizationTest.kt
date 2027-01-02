package com.iraqischool.platform

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAcademicChangeLogEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalStudentEnrollmentEntity
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.db.LocalTeacherAssignmentEntity
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.RoomLocalTransactionRunner
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentAcademicProfileRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeEventType
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeLogEntry
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeVisibilityPolicy
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeVisibilityScope
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileAccessResult
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileBasicIdentity
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileSubjectEntry
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.local.model.academicprofile.CrossSubjectApprovedSummary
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
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
class Phase3StabilizationTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val openDbs = mutableListOf<LocalSchoolDatabase>()
  private val baseTime = 1_766_307_600_000L

  @After
  fun tearDown() {
    openDbs.forEach { it.close() }
    openDbs.clear()
  }

  private suspend fun createEnv(): Env {
    val context: Context = ApplicationProvider.getApplicationContext()
    val db = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { openDbs.add(it) }

    val seed = IraqiDemoSchoolSeeder(db.localSchoolDao(), { baseTime }).ensureSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao(), { baseTime }).ensureSeeded(seed.schoolId)
    P32TeacherLinksDemoSeeder(db, { baseTime }).ensureSeeded(seed.schoolId)
    val currentYearId = db.localSchoolDao().getCurrentActiveAcademicYear(seed.schoolId)!!.id
    val resolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())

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
      teacherScopeResolver = resolver,
    )
    val studentRepo = StudentManagementRepository(
      schoolDao = db.localSchoolDao(),
      structureDao = db.schoolStructureDao(),
      studentDao = db.studentDao(),
      teacherScopeResolver = resolver,
      enrollmentDao = db.studentEnrollmentDao(),
      changeLogDao = db.academicChangeLogDao(),
      transactionRunner = RoomLocalTransactionRunner(db),
    )
    return Env(db, seed.schoolId, currentYearId, seed.defaultPrincipalProfileId, profileRepo, studentRepo)
  }

  private data class Env(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val currentYearId: String,
    val principalId: String,
    val profileRepo: StudentAcademicProfileRepository,
    val studentRepo: StudentManagementRepository,
  )

  private suspend fun insertApprovedExamAndGrade(
    env: Env,
    examId: String,
    gradeId: String,
    sectionId: String,
    subjectId: String,
    studentId: String,
    score: Double,
    term: AcademicTerm,
  ) {
    env.db.gradesExamsDao().insertExam(
      LocalExamEntity(
        id = examId,
        schoolId = env.schoolId,
        academicYearId = env.currentYearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = sectionId,
        subjectId = subjectId,
        title = "امتحان $examId",
        examType = ExamType.MONTHLY.name,
        examDateIso = "2026-02-01",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.APPROVED_LOCKED.name,
        approvedByProfileId = env.principalId,
        approvedByRole = SchoolRole.PRINCIPAL.name,
        approvedAtEpochMs = baseTime,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
        academicTerm = term.name,
      ),
    )
    env.db.gradesExamsDao().insertGrade(
      LocalStudentGradeEntity(
        id = gradeId,
        schoolId = env.schoolId,
        examId = examId,
        studentId = studentId,
        score = score,
        note = "",
        isLocked = true,
        recordedByProfileId = env.principalId,
        recordedByRole = SchoolRole.PRINCIPAL.name,
        createdAtEpochMs = baseTime,
        updatedAtEpochMs = baseTime,
      ),
    )
  }

  @Test
  fun `C-01 metrics and derived indicators match subject cards after same-year transfer for TEACHER and PRINCIPAL`() = runBlocking {
    val env = createEnv()
    val studentId = "std_demo_05"

    // Pre-transfer approved exams in Section A
    insertApprovedExamAndGrade(env, "ex_a_math", "gr_a_math", "sec_demo_i1_a", "subj_demo_math", studentId, 90.0, AcademicTerm.TERM_1)
    insertApprovedExamAndGrade(env, "ex_a_sci", "gr_a_sci", "sec_demo_i1_a", "subj_demo_sci", studentId, 80.0, AcademicTerm.MID_YEAR)

    // Transfer student from Section A to Section B within the same academic year
    val transferResult = env.studentRepo.transferStudentToSection(
      schoolId = env.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = env.principalId,
      studentId = studentId,
      targetSectionId = "sec_demo_i1_b",
      effectiveDateIso = "2026-02-10",
      reasonAr = "نقل تنظيمي داخل نفس العام",
    )
    assertTrue(transferResult is LocalRepositoryResult.Success)

    // Post-transfer approved exams in Section B
    insertApprovedExamAndGrade(env, "ex_b_math", "gr_b_math", "sec_demo_i1_b", "subj_demo_math", studentId, 60.0, AcademicTerm.TERM_2)
    insertApprovedExamAndGrade(env, "ex_b_sci", "gr_b_sci", "sec_demo_i1_b", "subj_demo_sci", studentId, 40.0, AcademicTerm.TERM_2)

    // Assign TEACHER_2 ONLY to (sec_demo_i1_b, subj_demo_math) — NOT Section A!
    env.db.teacherDao().insertAssignment(
      LocalTeacherAssignmentEntity(
        id = "asg_t2_i1b_math",
        schoolId = env.schoolId,
        academicYearId = env.currentYearId,
        teacherId = P32TeacherLinksDemoSeeder.TEACHER_2_ID,
        sectionId = "sec_demo_i1_b",
        subjectId = "subj_demo_math",
        weeklyPeriods = 5,
        createdAtEpochMs = baseTime,
      ),
    )

    // 1. Verify TEACHER snapshot: ONLY Section B exams appear in Cards 2, 3, and 4
    val teacherSnap = (env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(
        schoolId = env.schoolId,
        studentId = studentId,
        academicYearId = env.currentYearId,
        actorRole = SchoolRole.TEACHER,
        actorProfileId = P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID,
      ),
    ).first() as AcademicProfileAccessResult.Success).data

    val teacherSummaries = teacherSnap.subjectEntries.mapNotNull { entry ->
      when (entry) {
        is AcademicProfileSubjectEntry.OwnedOrLeadershipEntry -> entry.approvedSummary
        is AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry -> entry.summary
      }
    }
    val teacherMetrics = requireNotNull(teacherSnap.officialMetrics)
    val teacherDerived = requireNotNull(teacherSnap.derivedIndicators)

    assertEquals(teacherSummaries.size, teacherMetrics.approvedSubjectsCount)
    assertEquals(teacherSummaries.sumOf { it.approvedExamsCount }, teacherMetrics.approvedExamsCount)
    assertEquals(teacherSummaries.sumOf { it.passedApprovedExamsCount }, teacherMetrics.passedApprovedExamsCount)
    assertEquals(teacherSummaries.sumOf { it.failedApprovedExamsCount }, teacherMetrics.failedApprovedExamsCount)
    assertEquals(2, teacherMetrics.approvedExamsCount) // ex_b_math + ex_b_sci only
    assertEquals(1, teacherMetrics.passedApprovedExamsCount)
    assertEquals(1, teacherMetrics.failedApprovedExamsCount)
    assertEquals(listOf(AcademicTerm.TERM_2), teacherDerived.termAverages.map { it.term })
    assertEquals(50.0, teacherDerived.termAverages.first().unweightedPercent, 0.01)

    val teacherMath = teacherSnap.subjectEntries.filterIsInstance<AcademicProfileSubjectEntry.OwnedOrLeadershipEntry>()
      .single { it.subjectId == "subj_demo_math" }
    assertEquals(listOf("ex_b_math"), teacherMath.exams.map { it.id })
    val teacherSci = teacherSnap.subjectEntries.filterIsInstance<AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry>()
      .single { it.subjectId == "subj_demo_sci" }
    assertEquals(1, teacherSci.summary.approvedExamsCount)
    assertEquals(40.0, teacherSci.summary.unweightedApprovedPercent, 0.01)

    // 2. Verify PRINCIPAL snapshot: preserves ALL historical same-year exams (A + B) and stays consistent
    val principalSnap = (env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(
        schoolId = env.schoolId,
        studentId = studentId,
        academicYearId = env.currentYearId,
        actorRole = SchoolRole.PRINCIPAL,
        actorProfileId = env.principalId,
      ),
    ).first() as AcademicProfileAccessResult.Success).data

    val principalSummaries = principalSnap.subjectEntries.mapNotNull { entry ->
      when (entry) {
        is AcademicProfileSubjectEntry.OwnedOrLeadershipEntry -> entry.approvedSummary
        is AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry -> entry.summary
      }
    }
    val principalMetrics = requireNotNull(principalSnap.officialMetrics)
    val principalDerived = requireNotNull(principalSnap.derivedIndicators)

    assertEquals(principalSummaries.size, principalMetrics.approvedSubjectsCount)
    assertEquals(principalSummaries.sumOf { it.approvedExamsCount }, principalMetrics.approvedExamsCount)
    assertEquals(principalSummaries.sumOf { it.passedApprovedExamsCount }, principalMetrics.passedApprovedExamsCount)
    assertEquals(principalSummaries.sumOf { it.failedApprovedExamsCount }, principalMetrics.failedApprovedExamsCount)
    assertEquals(4, principalMetrics.approvedExamsCount) // ex_a_math + ex_a_sci + ex_b_math + ex_b_sci
    assertEquals(
      listOf(AcademicTerm.TERM_1, AcademicTerm.MID_YEAR, AcademicTerm.TERM_2),
      principalDerived.termAverages.map { it.term },
    )
  }

  @Test
  fun `C-02 STUDENT_TRANSFERRED hides values from TEACHER, shows Arabic labels to leadership, and preserves DB audit row`() = runBlocking {
    val env = createEnv()
    val studentId = "std_demo_05"

    val result = env.studentRepo.transferStudentToSection(
      schoolId = env.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = env.principalId,
      studentId = studentId,
      targetSectionId = "sec_demo_i1_b",
      effectiveDateIso = "2026-02-12",
      reasonAr = "طلب ولي الأمر نقل الشعبة",
    )
    assertTrue(result is LocalRepositoryResult.Success)

    // Assign TEACHER_2 to destination section B so teacher can view the transferred student
    env.db.teacherDao().insertAssignment(
      LocalTeacherAssignmentEntity(
        id = "asg_t2_dest_b",
        schoolId = env.schoolId,
        academicYearId = env.currentYearId,
        teacherId = P32TeacherLinksDemoSeeder.TEACHER_2_ID,
        sectionId = "sec_demo_i1_b",
        subjectId = "subj_demo_math",
        weeklyPeriods = 5,
        createdAtEpochMs = baseTime,
      ),
    )

    // 1. Original audit log row in DB MUST stay untouched with raw IDs & reason
    val rawLogs = env.db.academicChangeLogDao().observeDirectLogsForStudent(env.schoolId, studentId).first()
    val rawTransfer = rawLogs.single { it.eventType == AcademicChangeEventType.STUDENT_TRANSFERRED.name }
    assertEquals("${env.currentYearId}/grade_demo_i1/sec_demo_i1_a", rawTransfer.previousValue)
    assertEquals("${env.currentYearId}/grade_demo_i1/sec_demo_i1_b", rawTransfer.newValue)
    assertEquals("طلب ولي الأمر نقل الشعبة", rawTransfer.reasonAr)

    // 2. Direct policy check for TEACHER
    val policyProjected = AcademicChangeVisibilityPolicy.projectForViewer(
      role = SchoolRole.TEACHER,
      entry = AcademicChangeLogEntry(
        id = rawTransfer.id,
        schoolId = rawTransfer.schoolId,
        academicYearId = rawTransfer.academicYearId,
        studentId = rawTransfer.studentId,
        sectionId = rawTransfer.sectionId,
        subjectId = null,
        examId = null,
        eventType = AcademicChangeEventType.STUDENT_TRANSFERRED,
        visibilityScope = AcademicChangeVisibilityScope.ADMIN_ONLY,
        previousValue = rawTransfer.previousValue,
        newValue = rawTransfer.newValue,
        reasonAr = rawTransfer.reasonAr,
        actorProfileId = rawTransfer.actorProfileId,
        actorRole = rawTransfer.actorRole,
        createdAtEpochMs = rawTransfer.createdAtEpochMs,
      ),
      isOwnerOfSubjectInCurrentYear = false,
      isCurrentAcademicYear = true,
      isStudentInTeacherSection = true,
    )
    assertNotNull(policyProjected)
    assertNull(policyProjected!!.previousValue)
    assertNull(policyProjected.newValue)
    assertNull(policyProjected.reasonAr)

    // 3. Repository check for TEACHER
    val teacherSnap = (env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(
        schoolId = env.schoolId,
        studentId = studentId,
        academicYearId = env.currentYearId,
        actorRole = SchoolRole.TEACHER,
        actorProfileId = P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID,
      ),
    ).first() as AcademicProfileAccessResult.Success).data
    val teacherTransfer = teacherSnap.changeLogs.single { it.eventType == AcademicChangeEventType.STUDENT_TRANSFERRED }
    assertNull(teacherTransfer.previousValue)
    assertNull(teacherTransfer.newValue)
    assertNull(teacherTransfer.reasonAr)

    // 4. Insert an unknown-ID transfer log to verify zero raw ID leakage even on missing references
    env.db.academicChangeLogDao().insertLog(
      LocalAcademicChangeLogEntity(
        id = "aclog_missing_refs",
        schoolId = env.schoolId,
        academicYearId = env.currentYearId,
        studentId = studentId,
        sectionId = "sec_demo_i1_b",
        subjectId = null,
        examId = null,
        eventType = AcademicChangeEventType.STUDENT_TRANSFERRED.name,
        visibilityScope = AcademicChangeVisibilityScope.ADMIN_ONLY.name,
        previousValue = "year_missing/grade_missing/sec_missing",
        newValue = "sec_raw_only",
        reasonAr = "سجل اختبار مرجع مفقود",
        actorProfileId = env.principalId,
        actorRole = SchoolRole.PRINCIPAL.name,
        createdAtEpochMs = baseTime + 500,
      ),
    )

    // 5. PRINCIPAL and ADMIN_STAFF see Arabic grade/section labels and ZERO raw DB IDs
    val adminId = env.db.localSchoolDao().getStaffProfileByRole(env.schoolId, SchoolRole.ADMIN_STAFF.name)!!.id
    val viewers = listOf(
      SchoolRole.PRINCIPAL to env.principalId,
      SchoolRole.ADMIN_STAFF to adminId,
    )
    viewers.forEach { (role, profileId) ->
      val snap = (env.profileRepo.observeStudentProfile(
        StudentAcademicProfileQuery(env.schoolId, studentId, env.currentYearId, role, profileId),
      ).first() as AcademicProfileAccessResult.Success).data

      val formattedTransfer = snap.changeLogs.single { it.id == rawTransfer.id }
      assertTrue(formattedTransfer.previousValue.orEmpty().contains("الأول المتوسط - شعبة أ"))
      assertTrue(formattedTransfer.newValue.orEmpty().contains("الأول المتوسط - شعبة ب"))
      assertFalse(formattedTransfer.previousValue.orEmpty().contains("sec_demo"))
      assertFalse(formattedTransfer.newValue.orEmpty().contains("grade_demo"))
      assertFalse(formattedTransfer.previousValue.orEmpty().contains(env.currentYearId))

      val missingRefLog = snap.changeLogs.single { it.id == "aclog_missing_refs" }
      assertEquals("بيانات صف/شعبة غير متاحة", missingRefLog.previousValue)
      assertEquals("بيانات صف/شعبة غير متاحة", missingRefLog.newValue)
    }
  }

  @Test
  @Config(sdk = [36], qualifiers = "w360dp-h740dp-xxhdpi")
  fun `C-03 compact 360dp renders all StudentCard actions and long subject header without clipping`() {
    runBlocking {
      val env = createEnv()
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

      val sampleStudent = StudentModel(
        id = "std_compact_01",
        schoolId = env.schoolId,
        academicYearId = env.currentYearId,
        academicYearLabel = "2025-2026",
        gradeLevelId = "grade_demo_i1",
        gradeLevelNameAr = "الأول المتوسط",
        sectionId = "sec_demo_i1_a",
        sectionNameAr = "أ",
        studentCode = "STD-360",
        fullName = "عبد الرحمن مصطفى حسين (تجريبي)",
        gender = StudentGender.MALE,
        dateOfBirthIso = "2013-02-14",
        guardianName = "مصطفى حسين",
        guardianPhone = "07800000999",
        address = "بغداد - الكرادة",
        enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
        notes = "",
        isArchived = false,
        isDemoData = true,
      )

      var maxWidthPx = 0f
      var minTouchPx = 0f
      composeRule.setContent {
        val density = LocalDensity.current
        maxWidthPx = with(density) { 360.dp.toPx() }
        minTouchPx = with(density) { 48.dp.toPx() }
        IraqiSchoolPlatformTheme {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(Modifier.width(360.dp)) {
              StudentManagementScreen(
                state = StudentManagementUiState(
                  isLoading = false,
                  schoolId = env.schoolId,
                  activeRole = SchoolRole.PRINCIPAL,
                  students = listOf(sampleStudent),
                ),
                onBackClick = {},
                viewModel = vm,
                onOpenAcademicProfile = {},
              )
            }
          }
        }
      }
      composeRule.waitForIdle()
      composeRule.onNode(
        hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
      ).performScrollToNode(hasTestTag("open_student_profile_STD-360"))

      val cardNodesToCheck = listOf(
        composeRule.onNodeWithTag("open_student_profile_STD-360").fetchSemanticsNode(),
        composeRule.onNodeWithTag("student_actions_menu_STD-360").fetchSemanticsNode(),
      )
      cardNodesToCheck.forEach { node ->
        assertTrue("Expected left >= 0, got ${node.boundsInRoot.left}", node.boundsInRoot.left >= -1f)
        assertTrue("Expected right <= $maxWidthPx, got ${node.boundsInRoot.right}", node.boundsInRoot.right <= maxWidthPx + 1f)
        assertTrue(
          "Expected touch target height >= $minTouchPx, got ${node.touchBoundsInRoot.height}",
          node.touchBoundsInRoot.height >= minTouchPx - 1f,
        )
      }

      composeRule.onNodeWithTag("student_actions_menu_STD-360").performClick()
      composeRule.waitForIdle()
      val menuNodesToCheck = listOf(
        composeRule.onNodeWithText("نقل شعبة", substring = true).fetchSemanticsNode(),
        composeRule.onNodeWithContentDescription("تعديل ${sampleStudent.fullName}").fetchSemanticsNode(),
        composeRule.onNodeWithContentDescription("أرشفة ${sampleStudent.fullName}").fetchSemanticsNode(),
        composeRule.onNodeWithTag("delete_student_STD-360").fetchSemanticsNode(),
      )
      menuNodesToCheck.forEach { node ->
        assertTrue("Expected menu item left >= 0, got ${node.boundsInRoot.left}", node.boundsInRoot.left >= -1f)
        assertTrue("Expected menu item right <= $maxWidthPx, got ${node.boundsInRoot.right}", node.boundsInRoot.right <= maxWidthPx + 1f)
        assertTrue(
          "Expected menu item touch target height >= $minTouchPx, got ${node.touchBoundsInRoot.height}",
          node.touchBoundsInRoot.height >= minTouchPx - 1f,
        )
      }
    }
  }

  @Test
  @Config(sdk = [36], qualifiers = "w360dp-h740dp-xxhdpi")
  fun `C-03 compact 360dp renders long subject title next to RoleBadgePill without clipping`() {
    val longSubjectName = "التربية الإسلامية واللغة العربية والتعبير الكتابي المتقدم"
    val syntheticSnapshot = StudentAcademicProfileSnapshot(
      viewerRole = SchoolRole.TEACHER,
      academicYearId = "year_demo_2526",
      isHistoricalYear = false,
      basicIdentity = AcademicProfileBasicIdentity(
        studentId = "std_1",
        schoolId = "school_demo",
        studentCode = "STD-1",
        fullName = "طالب تجريبي",
        gender = StudentGender.MALE,
        academicYearId = "year_demo_2526",
        academicYearLabel = "2025-2026",
        gradeLevelId = "grade_1",
        gradeLevelNameAr = "الأول المتوسط",
        sectionId = "sec_1",
        sectionNameAr = "أ",
        enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
        isArchived = false,
      ),
      sensitiveContact = null,
      subjectEntries = listOf(
        AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry(
          subjectId = "subj_long",
          subjectNameAr = longSubjectName,
          summary = CrossSubjectApprovedSummary(
            subjectId = "subj_long",
            subjectNameAr = longSubjectName,
            approvedExamsCount = 2,
            passedApprovedExamsCount = 2,
            failedApprovedExamsCount = 0,
            unweightedApprovedPercent = 88.5,
            resultBandAr = "جيد جداً",
            isWeighted = false,
            sourceStatus = GradeWorkflowStatus.APPROVED_LOCKED,
          ),
        ),
      ),
      officialMetrics = null,
      derivedIndicators = null,
      enrollmentHistory = emptyList(),
      changeLogs = emptyList(),
    )

    var maxWidthPx = 0f
    composeRule.setContent {
      val density = LocalDensity.current
      maxWidthPx = with(density) { 360.dp.toPx() }
      IraqiSchoolPlatformTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          Box(Modifier.width(360.dp)) {
            StudentAcademicProfileScreen(
              state = StudentAcademicProfileUiState.Ready(
                snapshot = syntheticSnapshot,
                availableYears = listOf(AcademicYearOption("year_demo_2526", "2025-2026", true)),
                selectedYearId = "year_demo_2526",
                canSelectAcademicYear = false,
              ),
              onSelectAcademicYear = {},
              onBackClick = {},
            )
          }
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("student_academic_profile_list").performScrollToNode(hasTestTag("profile_subject_summary_subj_long"))

    val titleNode = composeRule.onNodeWithText(longSubjectName).assertIsDisplayed().fetchSemanticsNode()
    val badgeNode = composeRule.onNodeWithText("ملخص معتمد للقراءة فقط").assertIsDisplayed().fetchSemanticsNode()
    assertTrue("Title left >= 0", titleNode.boundsInRoot.left >= -1f)
    assertTrue("Title right <= $maxWidthPx", titleNode.boundsInRoot.right <= maxWidthPx + 1f)
    assertTrue("Badge left >= 0", badgeNode.boundsInRoot.left >= -1f)
    assertTrue("Badge right <= $maxWidthPx", badgeNode.boundsInRoot.right <= maxWidthPx + 1f)
    assertTrue("Title and badge must not overlap horizontally", badgeNode.boundsInRoot.right <= titleNode.boundsInRoot.left + 1f || titleNode.boundsInRoot.right <= badgeNode.boundsInRoot.left + 1f)
  }

  @Test
  fun `C-04 live reactivity reacts to teacher assignment revocation and re-grant while observing`() = runBlocking {
    val env = createEnv()
    val studentId = "std_demo_05"
    val teacherProfileId = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
    insertApprovedExamAndGrade(env, "ex_live_math", "gr_live_math", "sec_demo_i1_a", "subj_demo_math", studentId, 85.0, AcademicTerm.TERM_1)

    val flow = env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(env.schoolId, studentId, env.currentYearId, SchoolRole.TEACHER, teacherProfileId),
    )

    val initial = flow.first()
    assertTrue(initial is AcademicProfileAccessResult.Success)

    // Wait reactively for Denied after revoking both assignments of TEACHER_1
    val deniedDeferred = async {
      withTimeout(5_000L) {
        flow.filter { it is AcademicProfileAccessResult.Denied }.first()
      }
    }
    env.db.teacherDao().deleteAssignment(env.schoolId, "asg_demo_01")
    env.db.teacherDao().deleteAssignment(env.schoolId, "asg_demo_02")
    assertTrue(deniedDeferred.await() is AcademicProfileAccessResult.Denied)

    // Wait reactively for Success after re-granting assignment
    val restoredDeferred = async {
      withTimeout(5_000L) {
        flow.filter { it is AcademicProfileAccessResult.Success }.first()
      }
    }
    env.db.teacherDao().insertAssignment(
      LocalTeacherAssignmentEntity(
        id = "asg_demo_01_restored",
        schoolId = env.schoolId,
        academicYearId = env.currentYearId,
        teacherId = P32TeacherLinksDemoSeeder.TEACHER_1_ID,
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_math",
        weeklyPeriods = 5,
        createdAtEpochMs = baseTime + 1000,
      ),
    )
    assertTrue(restoredDeferred.await() is AcademicProfileAccessResult.Success)
  }

  @Test
  fun `C-04 live reactivity denies TEACHER immediately when student transfers out of section`() = runBlocking {
    val env = createEnv()
    val studentId = "std_demo_05"
    val flow = env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(
        env.schoolId,
        studentId,
        env.currentYearId,
        SchoolRole.TEACHER,
        P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
      ),
    )
    assertTrue(flow.first() is AcademicProfileAccessResult.Success)

    val deniedDeferred = async {
      withTimeout(5_000L) {
        flow.filter { it is AcademicProfileAccessResult.Denied }.first()
      }
    }
    val transferRes = env.studentRepo.transferStudentToSection(
      schoolId = env.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = env.principalId,
      studentId = studentId,
      targetSectionId = "sec_demo_i1_b",
      effectiveDateIso = "2026-02-15",
      reasonAr = "نقل لاختبار التفاعلية",
    )
    assertTrue(transferRes is LocalRepositoryResult.Success)
    assertTrue(deniedDeferred.await() is AcademicProfileAccessResult.Denied)
  }

  @Test
  fun `C-04 live reactivity updates placement and permissions when enrollment record changes`() = runBlocking {
    val env = createEnv()
    val studentId = "std_demo_05"
    val teacherFlow = env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(
        env.schoolId,
        studentId,
        env.currentYearId,
        SchoolRole.TEACHER,
        P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
      ),
    )
    val principalFlow = env.profileRepo.observeStudentProfile(
      StudentAcademicProfileQuery(env.schoolId, studentId, env.currentYearId, SchoolRole.PRINCIPAL, env.principalId),
    )

    val initialTeacher = teacherFlow.first()
    val initialPrincipal = principalFlow.first() as AcademicProfileAccessResult.Success
    assertTrue(initialTeacher is AcademicProfileAccessResult.Success)
    assertEquals("sec_demo_i1_a", initialPrincipal.data.basicIdentity.sectionId)

    val teacherDeniedDeferred = async {
      withTimeout(5_000L) {
        teacherFlow.filter { it is AcademicProfileAccessResult.Denied }.first()
      }
    }
    val principalUpdatedDeferred = async {
      withTimeout(5_000L) {
        principalFlow
          .filter { it is AcademicProfileAccessResult.Success && it.data.basicIdentity.sectionId == "sec_demo_i1_b" }
          .first() as AcademicProfileAccessResult.Success
      }
    }

    // Mutate enrollment placement directly: close current row in Section A and insert current row in Section B
    val currentEnr = env.db.studentEnrollmentDao().getCurrentEnrollmentForStudent(env.schoolId, studentId)
    if (currentEnr != null) {
      env.db.studentEnrollmentDao().closeCurrentEnrollment(
        schoolId = env.schoolId,
        enrollmentId = currentEnr.id,
        closingStatus = EnrollmentRecordStatus.TRANSFERRED_OUT.name,
        endDateIso = "2026-02-18",
        reasonAr = "تغيير موضع القيد",
        updatedAtEpochMs = baseTime + 2000,
      )
    }
    env.db.studentEnrollmentDao().insertEnrollment(
      LocalStudentEnrollmentEntity(
        id = "enr_moved_sec_b",
        schoolId = env.schoolId,
        studentId = studentId,
        academicYearId = env.currentYearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_b",
        enrollmentStatus = EnrollmentRecordStatus.ACTIVE.name,
        startDateIso = "2026-02-18",
        endDateIso = null,
        isCurrent = true,
        reasonAr = "تسجيل قيد جديد بالشعبة ب",
        recordedByProfileId = env.principalId,
        recordedByRole = SchoolRole.PRINCIPAL.name,
        createdAtEpochMs = baseTime + 2000,
        updatedAtEpochMs = baseTime + 2000,
      ),
    )

    assertTrue(teacherDeniedDeferred.await() is AcademicProfileAccessResult.Denied)
    val updatedPrincipal = principalUpdatedDeferred.await()
    assertEquals("sec_demo_i1_b", updatedPrincipal.data.basicIdentity.sectionId)
    assertTrue(updatedPrincipal.data.enrollmentHistory.any { it.id == "enr_moved_sec_b" && it.isCurrent })
  }

  @Test
  fun `C-04 isolated conflict detection reports conflicting teachers without picking an owner`() = runBlocking {
    val env = createEnv()
    val noConflict = env.profileRepo.detectSectionOwnershipConflicts(
      schoolId = env.schoolId,
      academicYearId = env.currentYearId,
      sectionId = "sec_demo_i1_a",
      assignments = listOf(
        LocalTeacherAssignmentEntity("a1", env.schoolId, env.currentYearId, "tchr_1", "sec_demo_i1_a", "subj_demo_math", 5, baseTime),
      ),
    )
    assertTrue(noConflict.isEmpty())

    val conflicts = env.profileRepo.detectSectionOwnershipConflicts(
      schoolId = env.schoolId,
      academicYearId = env.currentYearId,
      sectionId = "sec_demo_i1_a",
      assignments = listOf(
        LocalTeacherAssignmentEntity("a1", env.schoolId, env.currentYearId, "tchr_1", "sec_demo_i1_a", "subj_demo_math", 5, baseTime),
        LocalTeacherAssignmentEntity("a2", env.schoolId, env.currentYearId, "tchr_2", "sec_demo_i1_a", "subj_demo_math", 5, baseTime + 1),
      ),
    )
    assertEquals(1, conflicts.size)
    assertEquals("subj_demo_math", conflicts.first().subjectId)
    assertEquals(listOf("a1", "a2"), conflicts.first().conflictingAssignmentIds)
    assertEquals(listOf("tchr_1", "tchr_2"), conflicts.first().conflictingTeacherIds)
  }
}
