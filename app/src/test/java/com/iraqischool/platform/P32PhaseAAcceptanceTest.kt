package com.iraqischool.platform

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolEntity
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.db.LocalStaffProfileEntity
import com.iraqischool.platform.local.data.db.LocalStaffTeacherLinkEntity
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.CalendarEventInput
import com.iraqischool.platform.local.data.repository.CalendarRepository
import com.iraqischool.platform.local.data.repository.EducationalToolsRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalDashboardRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.SchoolTaskInput
import com.iraqischool.platform.local.data.repository.SchoolTaskRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.AssessmentNoteCategory
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.LessonPlanStatus
import com.iraqischool.platform.local.model.LocalDashboardState
import com.iraqischool.platform.local.model.QuestionDifficulty
import com.iraqischool.platform.local.model.QuestionType
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalFoundationViewModel
import com.iraqischool.platform.local.ui.education.EducationalToolsViewModel
import com.iraqischool.platform.ui.FeedbackTone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P32PhaseAAcceptanceTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val openedDbs = mutableListOf<LocalSchoolDatabase>()
  private var dsScope: CoroutineScope? = null

  private val fixedNow = 1797840000000L // ~2026-12-21
  private val todayIso = "2026-12-21"

  @After
  fun tearDown() {
    openedDbs.forEach { if (it.isOpen) it.close() }
    openedDbs.clear()
    dsScope?.cancel()
  }

  private fun openDiskDb(name: String): LocalSchoolDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.databaseBuilder(context, LocalSchoolDatabase::class.java, name)
      .allowMainThreadQueries()
      .addMigrations(*LocalSchoolMigrations.ALL_MIGRATIONS)
      .addCallback(object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
          super.onOpen(db)
          db.execSQL("PRAGMA foreign_keys = ON")
        }
      })
      .build()
      .also { openedDbs.add(it) }
  }

  private data class PhaseAStack(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val yearId: String,
    val scopeResolver: TeacherScopeResolver,
    val foundationRepo: LocalSchoolFoundationRepository,
    val schoolAdminRepo: SchoolAdminRepository,
    val studentRepo: StudentManagementRepository,
    val attendanceRepo: AttendanceRepository,
    val gradesRepo: GradesExamsRepository,
    val eduToolsRepo: EducationalToolsRepository,
    val calendarRepo: CalendarRepository,
    val taskRepo: SchoolTaskRepository,
    val dashboardRepo: LocalDashboardRepository,
    val profileByRole: Map<SchoolRole, String>,
  )

  private suspend fun createSeededStack(): PhaseAStack {
    val db = openDiskDb("p32_phase_a_${System.nanoTime()}.db")
    val foundationSeeder = IraqiDemoSchoolSeeder(db.localSchoolDao(), { fixedNow })
    val seed = foundationSeeder.ensureSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao(), { fixedNow }).ensureSeeded(seed.schoolId)
    P23AcademicRecordsDemoSeeder(db.p23SeedDao(), { fixedNow }).ensureSeeded(seed.schoolId)
    P24CalendarTasksDemoSeeder(db.p24SeedDao(), { fixedNow }).ensureSeeded(seed.schoolId)
    P25DemoSeeder(db.p25SeedDao(), { fixedNow }).ensureSeeded(seed.schoolId)
    P26DemoSeeder(db.p26SeedDao(), { fixedNow }).ensureSeeded(seed.schoolId)
    P32TeacherLinksDemoSeeder(db, { fixedNow }).ensureSeeded(seed.schoolId)

    val scopeResolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())
    val profiles = db.localSchoolDao().observeStaffProfiles(seed.schoolId).first()
      .associate { SchoolRole.valueOf(it.roleName) to it.id }
      .toMutableMap()
      .apply { this[SchoolRole.TEACHER] = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID }

    return PhaseAStack(
      db = db,
      schoolId = seed.schoolId,
      yearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID,
      scopeResolver = scopeResolver,
      foundationRepo = LocalSchoolFoundationRepository(db.localSchoolDao(), foundationSeeder),
      schoolAdminRepo = SchoolAdminRepository(
        db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao(), db.studentDao(),
        teacherScopeResolver = scopeResolver,
      ),
      studentRepo = StudentManagementRepository(
        db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(),
        teacherScopeResolver = scopeResolver,
      ),
      attendanceRepo = AttendanceRepository(
        db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.attendanceDao(),
        teacherScopeResolver = scopeResolver,
        nowEpochMsProvider = { fixedNow },
      ),
      gradesRepo = GradesExamsRepository(
        db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.gradesExamsDao(),
        teacherScopeResolver = scopeResolver,
        nowEpochMsProvider = { fixedNow },
      ),
      eduToolsRepo = EducationalToolsRepository(
        db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.educationalToolsDao(),
        teacherScopeResolver = scopeResolver,
        nowEpochMsProvider = { fixedNow },
      ),
      calendarRepo = CalendarRepository(
        db.localSchoolDao(), db.schoolStructureDao(), db.calendarEventDao(), db.gradesExamsDao(),
        nowEpochMsProvider = { fixedNow },
        teacherScopeResolver = scopeResolver,
      ),
      taskRepo = SchoolTaskRepository(
        db.localSchoolDao(), db.schoolTaskDao(),
        nowEpochMsProvider = { fixedNow },
        teacherScopeResolver = scopeResolver,
      ),
      dashboardRepo = LocalDashboardRepository(
        schoolDao = db.localSchoolDao(),
        structureDao = db.schoolStructureDao(),
        teacherDao = db.teacherDao(),
        studentDao = db.studentDao(),
        attendanceDao = db.attendanceDao(),
        gradesDao = db.gradesExamsDao(),
        calendarDao = db.calendarEventDao(),
        taskDao = db.schoolTaskDao(),
        financeDao = db.financeDao(),
        toolsDao = db.educationalToolsDao(),
        officeDao = db.digitalOfficeDao(),
        teacherScopeResolver = scopeResolver,
        todayIsoProvider = { todayIso },
      ),
      profileByRole = profiles,
    )
  }

  private suspend fun insertExtraTeacherProfile(
    s: PhaseAStack,
    profileId: String,
    teacherId: String?,
    displayName: String,
    schoolId: String = s.schoolId,
  ) {
    s.db.localSchoolDao().insertStaffProfile(
      LocalStaffProfileEntity(
        id = profileId,
        schoolId = schoolId,
        roleName = SchoolRole.TEACHER.name,
        displayName = displayName,
        jobTitleAr = "معلم",
        isActive = true,
        isDemoData = false,
        createdAtEpochMs = fixedNow,
        updatedAtEpochMs = fixedNow,
      ),
    )
    if (teacherId != null) {
      s.db.localSchoolDao().insertTeacherLink(
        LocalStaffTeacherLinkEntity(
          profileId = profileId,
          schoolId = schoolId,
          teacherId = teacherId,
          linkedByProfileId = s.profileByRole.getValue(SchoolRole.PRINCIPAL),
          linkedAtEpochMs = fixedNow,
        ),
      )
    }
  }

  @Test
  fun `teacher 1 and teacher 2 are strictly isolated by section and subject including same section different subject`() = runBlocking {
    val s = createSeededStack()
    val t1 = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID // tchr_demo_01: (i1_a, math), (s4_a, math)
    val t2 = P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID // tchr_demo_02: (p1_a, arab), (p6_a, arab)

    // SchoolAdminSnapshot
    val t1Admin = (s.schoolAdminRepo.observeSchoolAdminSnapshot(s.schoolId, SchoolRole.TEACHER, t1).first() as LocalRepositoryResult.Success).data
    assertEquals(setOf("sec_demo_i1_a", "sec_demo_s4_a"), t1Admin.sections.map { it.id }.toSet())
    assertEquals(setOf("subj_demo_math"), t1Admin.subjects.map { it.id }.toSet())

    val t2Admin = (s.schoolAdminRepo.observeSchoolAdminSnapshot(s.schoolId, SchoolRole.TEACHER, t2).first() as LocalRepositoryResult.Success).data
    assertEquals(setOf("sec_demo_p1_a", "sec_demo_p6_a"), t2Admin.sections.map { it.id }.toSet())
    assertEquals(setOf("subj_demo_arab"), t2Admin.subjects.map { it.id }.toSet())

    // Students
    val t1Students = (s.studentRepo.observeStudents(s.schoolId, SchoolRole.TEACHER, t1).first() as LocalRepositoryResult.Success).data
    assertEquals(setOf("std_demo_05", "std_demo_06", "std_demo_08"), t1Students.map { it.id }.toSet())
    assertTrue(s.studentRepo.getStudentById(s.schoolId, SchoolRole.TEACHER, t1, "std_demo_01") is LocalRepositoryResult.Denied)

    val t2Students = (s.studentRepo.observeStudents(s.schoolId, SchoolRole.TEACHER, t2).first() as LocalRepositoryResult.Success).data
    assertEquals(setOf("std_demo_01", "std_demo_02", "std_demo_04"), t2Students.map { it.id }.toSet())
    assertTrue(s.studentRepo.getStudentById(s.schoolId, SchoolRole.TEACHER, t2, "std_demo_05") is LocalRepositoryResult.Denied)

    // Attendance
    val t1Att = (s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.TEACHER, t1).first() as LocalRepositoryResult.Success).data
    assertTrue(t1Att.isNotEmpty() && t1Att.all { it.sectionId in setOf("sec_demo_i1_a", "sec_demo_s4_a") })
    assertTrue(
      s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.TEACHER, t1, "sec_demo_p1_a", "std_demo_01", "2026-12-28", AttendanceStatus.PRESENT)
        is LocalRepositoryResult.Denied,
    )

    val t2Att = (s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.TEACHER, t2).first() as LocalRepositoryResult.Success).data
    assertTrue(t2Att.isNotEmpty() && t2Att.all { it.sectionId in setOf("sec_demo_p1_a", "sec_demo_p6_a") })

    // Exams: Teacher 1 MUST NOT see exam_demo_sci_draft even though it is in the SAME section sec_demo_i1_a!
    val t1Exams = (s.gradesRepo.observeExams(s.schoolId, SchoolRole.TEACHER, t1).first() as LocalRepositoryResult.Success).data
    assertEquals(listOf("exam_demo_math_locked"), t1Exams.map { it.id })
    assertTrue(s.gradesRepo.observeGradesForExam(s.schoolId, SchoolRole.TEACHER, "exam_demo_sci_draft", t1).first() is LocalRepositoryResult.Denied)
    assertTrue(s.gradesRepo.observeGradesForExam(s.schoolId, SchoolRole.TEACHER, "exam_demo_arab_review", t1).first() is LocalRepositoryResult.Denied)
    assertTrue(
      s.gradesRepo.createExam(s.schoolId, SchoolRole.TEACHER, t1, "sec_demo_i1_a", "subj_demo_sci", "علوم ممنوع", ExamType.DAILY_QUIZ, "2026-12-25", 20.0, 10.0)
        is LocalRepositoryResult.Denied,
    )

    val t2Exams = (s.gradesRepo.observeExams(s.schoolId, SchoolRole.TEACHER, t2).first() as LocalRepositoryResult.Success).data
    assertEquals(listOf("exam_demo_arab_review"), t2Exams.map { it.id })
    assertTrue(s.gradesRepo.observeGradesForExam(s.schoolId, SchoolRole.TEACHER, "exam_demo_math_locked", t2).first() is LocalRepositoryResult.Denied)

    // Educational Tools: subject + pair isolation
    val t1Edu = (s.eduToolsRepo.observeToolsSnapshot(s.schoolId, SchoolRole.TEACHER, t1).first() as LocalRepositoryResult.Success).data
    assertEquals(listOf("lp_demo_01"), t1Edu.lessonPlans.map { it.id })
    assertEquals(listOf("qb_demo_01"), t1Edu.questions.map { it.id })
    assertEquals(listOf("cn_demo_01"), t1Edu.classroomNotes.map { it.id })

    val t2Edu = (s.eduToolsRepo.observeToolsSnapshot(s.schoolId, SchoolRole.TEACHER, t2).first() as LocalRepositoryResult.Success).data
    assertEquals(listOf("lp_demo_02"), t2Edu.lessonPlans.map { it.id })
    assertEquals(listOf("qb_demo_03"), t2Edu.questions.map { it.id })
    assertTrue(t2Edu.classroomNotes.isEmpty())

    // Out-of-scope subject write inside same section sec_demo_i1_a denied
    assertTrue(
      s.eduToolsRepo.createClassroomNote(
        s.schoolId, SchoolRole.TEACHER, t1, "sec_demo_i1_a", "subj_demo_sci", "std_demo_05", "2026-12-22", AssessmentNoteCategory.PARTICIPATION, 4, "ملاحظة علوم", "",
      ) is LocalRepositoryResult.Denied,
    )

    // Linked exams inside Calendar respect teacher pair isolation
    val t1Linked = s.calendarRepo.observeLinkedExams(s.schoolId, SchoolRole.TEACHER, t1).first()
    assertEquals(listOf("exam_demo_math_locked"), t1Linked.map { it.examId })
    val t2Linked = s.calendarRepo.observeLinkedExams(s.schoolId, SchoolRole.TEACHER, t2).first()
    assertEquals(listOf("exam_demo_arab_review"), t2Linked.map { it.examId })

    // Dashboard scoping for Teacher 1 vs Teacher 2
    val t1Dash = s.dashboardRepo.observeDashboard(s.schoolId, SchoolRole.TEACHER, t1).first()
    val t2Dash = s.dashboardRepo.observeDashboard(s.schoolId, SchoolRole.TEACHER, t2).first()
    assertEquals(3, t1Dash.people?.activeStudents) // std_demo_05, 06, 08
    assertEquals(3, t2Dash.people?.activeStudents) // std_demo_01, 02, 04
    assertEquals(1, t1Dash.grades?.activeExams)
    assertEquals(1, t2Dash.grades?.activeExams)
    assertNull(t1Dash.finance)
    assertNull(t1Dash.office)
    assertEquals(1, t1Dash.education?.lessonPlansCount)
  }

  @Test
  fun `on-leave teacher can read assigned scope and is denied on every write operation`() = runBlocking {
    val s = createSeededStack()
    val onLeaveProfileId = "profile_test_on_leave"
    insertExtraTeacherProfile(s, onLeaveProfileId, "tchr_demo_03", "أ. معلم مجاز") // assigned (sec_demo_i1_b, subj_demo_eng)

    // Read works within scope (sec_demo_i1_b / std_demo_07)
    val adminRes = s.schoolAdminRepo.observeSchoolAdminSnapshot(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId).first()
    assertTrue(adminRes is LocalRepositoryResult.Success)
    assertEquals(listOf("sec_demo_i1_b"), (adminRes as LocalRepositoryResult.Success).data.sections.map { it.id })

    val studentsRes = s.studentRepo.observeStudents(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId).first()
    assertTrue(studentsRes is LocalRepositoryResult.Success)
    assertEquals(listOf("std_demo_07"), (studentsRes as LocalRepositoryResult.Success).data.map { it.id })

    val attRead = s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId).first()
    assertTrue(attRead is LocalRepositoryResult.Success)

    val grdRead = s.gradesRepo.observeExams(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId).first()
    assertTrue(grdRead is LocalRepositoryResult.Success)

    val eduRead = s.eduToolsRepo.observeToolsSnapshot(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId).first()
    assertTrue(eduRead is LocalRepositoryResult.Success)

    val calRead = s.calendarRepo.observeEvents(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId).first()
    assertTrue(calRead is LocalRepositoryResult.Success)

    val taskRead = s.taskRepo.observeTasks(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId).first()
    assertTrue(taskRead is LocalRepositoryResult.Success)

    // Seed an existing record inside on-leave scope + task/event owned by them as Principal so we can test update/dismiss denial
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val existingAttId = (s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.PRINCIPAL, principalId, "sec_demo_i1_b", "std_demo_07", "2026-12-22", AttendanceStatus.PRESENT) as LocalRepositoryResult.Success).data
    val existingExamId = (s.gradesRepo.createExam(s.schoolId, SchoolRole.PRINCIPAL, principalId, "sec_demo_i1_b", "subj_demo_eng", "انكليزي إجازة", ExamType.DAILY_QUIZ, "2026-12-22", 20.0, 10.0) as LocalRepositoryResult.Success).data
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.PRINCIPAL, principalId, existingExamId, "std_demo_07", 15.0) is LocalRepositoryResult.Success)
    val existingLpId = (s.eduToolsRepo.createLessonPlan(s.schoolId, SchoolRole.PRINCIPAL, principalId, s.yearId, "grade_demo_i1", "subj_demo_eng", "sec_demo_i1_b", "خطة انكليزي", "", "2026-12-22", 45, "", "", "", LessonPlanStatus.DRAFT) as LocalRepositoryResult.Success).data
    val existingTaskId = (s.taskRepo.createTask(s.schoolId, SchoolRole.PRINCIPAL, principalId, SchoolTaskInput(s.yearId, "مهمة للمجاز", assigneeProfileId = onLeaveProfileId, dueDateIso = "2026-12-25")) as LocalRepositoryResult.Success).data

    // EVERY write MUST be Denied
    assertTrue(s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, "sec_demo_i1_b", "std_demo_07", "2026-12-23", AttendanceStatus.PRESENT) is LocalRepositoryResult.Denied)
    assertTrue(s.attendanceRepo.updateAttendanceRecord(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, existingAttId, AttendanceStatus.ABSENT, "") is LocalRepositoryResult.Denied)
    assertTrue(s.gradesRepo.createExam(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, "sec_demo_i1_b", "subj_demo_eng", "جديد", ExamType.MONTHLY, "2026-12-24", 100.0, 50.0) is LocalRepositoryResult.Denied)
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, existingExamId, "std_demo_07", 18.0) is LocalRepositoryResult.Denied)
    assertTrue(s.gradesRepo.submitExamForReview(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, existingExamId) is LocalRepositoryResult.Denied)
    assertTrue(s.eduToolsRepo.createLessonPlan(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, s.yearId, "grade_demo_i1", "subj_demo_eng", "sec_demo_i1_b", "ممنوع", "", "2026-12-23", 45, "", "", "") is LocalRepositoryResult.Denied)
    assertTrue(s.eduToolsRepo.updateLessonPlanStatus(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, existingLpId, LessonPlanStatus.READY) is LocalRepositoryResult.Denied)
    assertTrue(s.eduToolsRepo.createQuestion(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, s.yearId, "grade_demo_i1", "subj_demo_eng", "سؤال اختبار للمعلم المجاز", QuestionType.ESSAY, QuestionDifficulty.EASY, "", "جواب نموذجي", 2.0) is LocalRepositoryResult.Denied)
    assertTrue(s.eduToolsRepo.createClassroomNote(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, "sec_demo_i1_b", "subj_demo_eng", "std_demo_07", "2026-12-22", AssessmentNoteCategory.PARTICIPATION, 3, "ملاحظة", "") is LocalRepositoryResult.Denied)
    assertTrue(s.calendarRepo.createEvent(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, CalendarEventInput(s.yearId, title = "نشاط", eventType = CalendarEventType.ACTIVITY, startDateIso = "2026-12-25", endDateIso = "2026-12-25")) is LocalRepositoryResult.Denied)
    assertTrue(s.calendarRepo.dismissEventReminder(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, "evt_demo_weekly_assembly") is LocalRepositoryResult.Denied)
    assertTrue(s.taskRepo.createTask(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, SchoolTaskInput(s.yearId, "مهمة ذاتية", assigneeProfileId = onLeaveProfileId, dueDateIso = "2026-12-25")) is LocalRepositoryResult.Denied)
    assertTrue(s.taskRepo.updateTaskStatus(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, existingTaskId, TaskStatus.COMPLETED) is LocalRepositoryResult.Denied)
    assertTrue(s.taskRepo.dismissTaskReminder(s.schoolId, SchoolRole.TEACHER, onLeaveProfileId, existingTaskId) is LocalRepositoryResult.Denied)
  }

  @Test
  fun `unlinked, archived, transferred, cross-school, missing profile, and null resolver all fail closed`() = runBlocking {
    val s = createSeededStack()

    // 1. Unlinked teacher profile
    val unlinkedId = "profile_unlinked_test"
    insertExtraTeacherProfile(s, unlinkedId, teacherId = null, displayName = "معلم غير مرتبط")
    assertTrue(s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.TEACHER, unlinkedId).first() is LocalRepositoryResult.Denied)
    assertTrue(s.gradesRepo.observeExams(s.schoolId, SchoolRole.TEACHER, unlinkedId).first() is LocalRepositoryResult.Denied)
    assertTrue(s.eduToolsRepo.observeToolsSnapshot(s.schoolId, SchoolRole.TEACHER, unlinkedId).first() is LocalRepositoryResult.Denied)
    assertTrue(s.calendarRepo.observeEvents(s.schoolId, SchoolRole.TEACHER, unlinkedId).first() is LocalRepositoryResult.Denied)
    assertTrue(s.taskRepo.observeTasks(s.schoolId, SchoolRole.TEACHER, unlinkedId).first() is LocalRepositoryResult.Denied)
    val unlinkedDash = s.dashboardRepo.observeDashboard(s.schoolId, SchoolRole.TEACHER, unlinkedId).first()
    assertNull(unlinkedDash.attendance)
    assertNull(unlinkedDash.grades)
    assertNull(unlinkedDash.education)
    assertTrue(unlinkedDash.alerts.size == 1)

    // 2. Omitted actorProfileId fails closed
    assertTrue(s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.TEACHER, null).first() is LocalRepositoryResult.Denied)
    assertTrue(s.studentRepo.observeStudents(s.schoolId, SchoolRole.TEACHER, null).first() is LocalRepositoryResult.Denied)
    assertTrue(s.gradesRepo.observeExams(s.schoolId, SchoolRole.TEACHER, null).first() is LocalRepositoryResult.Denied)

    // 3. Missing TeacherScopeResolver fails closed for TEACHER even with valid profileId
    val attNoResolver = AttendanceRepository(s.db.localSchoolDao(), s.db.schoolStructureDao(), s.db.studentDao(), s.db.attendanceDao(), teacherScopeResolver = null)
    val grdNoResolver = GradesExamsRepository(s.db.localSchoolDao(), s.db.schoolStructureDao(), s.db.studentDao(), s.db.gradesExamsDao(), teacherScopeResolver = null)
    assertTrue(attNoResolver.observeAttendanceRecords(s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID).first() is LocalRepositoryResult.Denied)
    assertTrue(grdNoResolver.observeExams(s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID).first() is LocalRepositoryResult.Denied)

    // 4. Cross-school profile rejected
    s.db.localSchoolDao().insertSchool(
      LocalSchoolEntity("school_x", "IRQ-X", "مدرسة أخرى", "النجف", "المركز", "النجف", "PRIMARY", "مدير", true, 1, fixedNow, fixedNow),
    )
    insertExtraTeacherProfile(s, "profile_other_school", teacherId = null, displayName = "معلم مدرسة أخرى", schoolId = "school_x")
    assertTrue(s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.TEACHER, "profile_other_school").first() is LocalRepositoryResult.Denied)

    // 5. TRANSFERRED teacher (tchr_demo_04 updated to TRANSFERRED and linked) fails closed
    val t4 = s.db.teacherDao().getTeacherById(s.schoolId, "tchr_demo_04")!!
    s.db.teacherDao().updateTeacher(t4.copy(employmentStatus = TeacherEmploymentStatus.TRANSFERRED.name))
    insertExtraTeacherProfile(s, "profile_t4_transferred", teacherId = "tchr_demo_04", displayName = "معلم منقول")
    assertTrue(s.gradesRepo.observeExams(s.schoolId, SchoolRole.TEACHER, "profile_t4_transferred").first() is LocalRepositoryResult.Denied)

    // 6. Archived teacher fails closed
    val t1Entity = s.db.teacherDao().getTeacherById(s.schoolId, "tchr_demo_01")!!
    s.db.teacherDao().updateTeacher(t1Entity.copy(isArchived = true))
    assertTrue(s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID).first() is LocalRepositoryResult.Denied)
  }

  @Test
  fun `bug fixes verified - dismissEventReminder RBAC, task profile-ID isolation, and migration list text`() = runBlocking {
    val s = createSeededStack()
    val pId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val vpId = s.profileByRole.getValue(SchoolRole.VICE_PRINCIPAL)
    val adminId = s.profileByRole.getValue(SchoolRole.ADMIN_STAFF)
    val accId = s.profileByRole.getValue(SchoolRole.ACCOUNTANT)
    val techId = s.profileByRole.getValue(SchoolRole.TECH_ADMIN)
    val t1 = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
    val t2 = P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID

    // 1. CalendarRepository.dismissEventReminder RBAC + Room state + audit (P2-01)
    assertTrue(s.calendarRepo.dismissEventReminder(s.schoolId, SchoolRole.ACCOUNTANT, accId, "evt_demo_weekly_assembly") is LocalRepositoryResult.Denied)
    assertTrue(s.calendarRepo.dismissEventReminder(s.schoolId, SchoolRole.TECH_ADMIN, techId, "evt_demo_weekly_assembly") is LocalRepositoryResult.Denied)
    // Teachers MUST NOT dismiss global, leadership, or other users' event reminders
    for (globalOrLeadershipId in listOf("evt_demo_weekly_assembly", "evt_demo_holiday_newyear", "evt_demo_parents_day")) {
      assertTrue(s.calendarRepo.dismissEventReminder(s.schoolId, SchoolRole.TEACHER, t1, globalOrLeadershipId) is LocalRepositoryResult.Denied)
      assertTrue(s.calendarRepo.dismissEventReminder(s.schoolId, SchoolRole.TEACHER, t2, globalOrLeadershipId) is LocalRepositoryResult.Denied)
      assertFalse(
        "Event $globalOrLeadershipId reminder must remain undismissed after TEACHER denial",
        s.db.calendarEventDao().getEventById(s.schoolId, globalOrLeadershipId)!!.reminderDismissed,
      )
    }
    // Teacher 2 cannot dismiss Teacher 1's event (evt_demo_science_fair was created by profile_demo_teacher)
    assertTrue(s.calendarRepo.dismissEventReminder(s.schoolId, SchoolRole.TEACHER, t2, "evt_demo_science_fair") is LocalRepositoryResult.Denied)
    assertFalse(s.db.calendarEventDao().getEventById(s.schoolId, "evt_demo_science_fair")!!.reminderDismissed)
    // Teacher 1 CAN dismiss own event
    assertTrue(s.calendarRepo.dismissEventReminder(s.schoolId, SchoolRole.TEACHER, t1, "evt_demo_science_fair") is LocalRepositoryResult.Success)
    assertTrue(s.db.calendarEventDao().getEventById(s.schoolId, "evt_demo_science_fair")!!.reminderDismissed)
    // PRINCIPAL, VICE_PRINCIPAL, ADMIN_STAFF can dismiss
    assertTrue(s.calendarRepo.dismissEventReminder(s.schoolId, SchoolRole.ADMIN_STAFF, adminId, "evt_demo_parents_day") is LocalRepositoryResult.Success)
    assertTrue(s.calendarRepo.dismissEventReminder(s.schoolId, SchoolRole.VICE_PRINCIPAL, vpId, "evt_demo_weekly_assembly") is LocalRepositoryResult.Success)
    assertTrue(s.calendarRepo.dismissEventReminder(s.schoolId, SchoolRole.PRINCIPAL, pId, "evt_demo_holiday_newyear") is LocalRepositoryResult.Success)
    assertTrue(s.db.calendarEventDao().getEventById(s.schoolId, "evt_demo_parents_day")!!.reminderDismissed)
    assertTrue(s.db.calendarEventDao().getEventById(s.schoolId, "evt_demo_weekly_assembly")!!.reminderDismissed)
    assertTrue(s.db.calendarEventDao().getEventById(s.schoolId, "evt_demo_holiday_newyear")!!.reminderDismissed)
    val logs = s.db.localSchoolDao().observeRecentAuditLogs(s.schoolId, 100).first()
    assertTrue(logs.any { it.action == "DISMISS_EVENT_REMINDER" && !it.allowed })
    assertTrue(logs.any { it.action == "DISMISS_EVENT_REMINDER" && it.allowed })

    // 2. SchoolTaskRepository strict profile-ID isolation between Teacher 1 and Teacher 2
    val t1TaskId = (s.taskRepo.createTask(s.schoolId, SchoolRole.TEACHER, t1, SchoolTaskInput(s.yearId, "مهمة المعلم الأول", assigneeProfileId = t1, dueDateIso = "2026-12-26")) as LocalRepositoryResult.Success).data
    val t2TaskId = (s.taskRepo.createTask(s.schoolId, SchoolRole.TEACHER, t2, SchoolTaskInput(s.yearId, "مهمة المعلم الثاني", assigneeProfileId = t2, dueDateIso = "2026-12-26")) as LocalRepositoryResult.Success).data

    val t1Tasks = (s.taskRepo.observeTasks(s.schoolId, SchoolRole.TEACHER, t1).first() as LocalRepositoryResult.Success).data
    val t2Tasks = (s.taskRepo.observeTasks(s.schoolId, SchoolRole.TEACHER, t2).first() as LocalRepositoryResult.Success).data
    assertTrue(t1Tasks.any { it.id == t1TaskId } && t1Tasks.none { it.id == t2TaskId })
    assertTrue(t2Tasks.any { it.id == t2TaskId } && t2Tasks.none { it.id == t1TaskId })

    // Teacher 2 cannot modify/status-change/dismiss Teacher 1's task or assign to Teacher 1
    assertTrue(s.taskRepo.updateTask(s.schoolId, SchoolRole.TEACHER, t2, t1TaskId, SchoolTaskInput(s.yearId, "تعديل مرفوض", assigneeProfileId = t2, dueDateIso = "2026-12-27")) is LocalRepositoryResult.Denied)
    assertTrue(s.taskRepo.updateTaskStatus(s.schoolId, SchoolRole.TEACHER, t2, t1TaskId, TaskStatus.COMPLETED) is LocalRepositoryResult.Denied)
    assertTrue(s.taskRepo.dismissTaskReminder(s.schoolId, SchoolRole.TEACHER, t2, t1TaskId) is LocalRepositoryResult.Denied)
    assertTrue(s.taskRepo.createTask(s.schoolId, SchoolRole.TEACHER, t2, SchoolTaskInput(s.yearId, "إسناد لمعلم آخر", assigneeProfileId = t1, dueDateIso = "2026-12-27")) is LocalRepositoryResult.Denied)

    // 3. Verify MIGRATION_6_7 is registered in LocalSchoolMigrations
    assertTrue(LocalSchoolMigrations.ALL_MIGRATIONS.any { it.startVersion == 6 && it.endVersion == 7 })
    assertTrue(LocalSchoolMigrations.ALL_MIGRATIONS.any { it.startVersion == 8 && it.endVersion == 9 })
    assertEquals(9, LocalSchoolDatabase.SCHEMA_VERSION)
  }

  @Test
  fun `LocalFoundationViewModel tracks activeProfile strictly by activeProfileId and re-scopes dashboard on switchProfile`() = runBlocking {
    val s = createSeededStack()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { dsScope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = scope,
      produceFile = { File(tempFolder.root, "p32_vm_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    val vm = LocalFoundationViewModel(
      repository = s.foundationRepo,
      sessionManager = sessionManager,
      dashboardRepository = s.dashboardRepo,
    )

    fun awaitState(predicate: () -> Boolean) {
      val deadline = System.currentTimeMillis() + 5_000L
      while (System.currentTimeMillis() < deadline) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        if (predicate()) return
        Thread.sleep(20L)
      }
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      assertTrue("Timed out waiting for LocalFoundationViewModel state", predicate())
    }

    awaitState { !vm.uiState.value.isLoading && vm.uiState.value.dashboardState is LocalDashboardState.Ready }

    // Switch to TEACHER -> defaults explicitly to profile_demo_teacher (Teacher 1)
    vm.switchRole(SchoolRole.TEACHER)
    awaitState {
      val st = vm.uiState.value
      st.activeSession.activeRole == SchoolRole.TEACHER &&
        st.activeSession.activeProfileId == P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID &&
        st.activeProfile?.id == P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID &&
        st.dashboardState is LocalDashboardState.Ready
    }
    val t1Snap = (vm.uiState.value.dashboardState as LocalDashboardState.Ready).snapshot
    assertEquals(3, t1Snap.people?.activeStudents)
    assertEquals(1, t1Snap.grades?.activeExams)
    assertEquals(1, t1Snap.grades?.approvedLockedExams)
    assertEquals(0, t1Snap.grades?.underReviewExams)
    assertEquals(1, t1Snap.education?.lessonPlansCount)
    assertEquals(1, t1Snap.education?.questionsCount)
    assertEquals(1, t1Snap.education?.classroomNotesCount)

    // Switch explicitly to Teacher 2 via switchProfile and assert actual dashboard metrics changed (P2-04)
    vm.switchProfile(P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID)
    awaitState {
      val st = vm.uiState.value
      st.activeSession.activeProfileId == P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID &&
        st.activeProfile?.id == P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID &&
        st.dashboardState is LocalDashboardState.Ready
    }
    assertNotNull(vm.uiState.value.activeProfile)
    assertEquals(P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID, vm.uiState.value.activeProfile?.id)
    assertFalse(vm.uiState.value.activeProfile?.displayName.isNullOrBlank())
    val t2Snap = (vm.uiState.value.dashboardState as LocalDashboardState.Ready).snapshot
    assertEquals(3, t2Snap.people?.activeStudents)
    assertEquals(1, t2Snap.grades?.activeExams)
    assertEquals(0, t2Snap.grades?.approvedLockedExams)
    assertEquals(1, t2Snap.grades?.underReviewExams)
    assertEquals(1, t2Snap.education?.lessonPlansCount)
    assertEquals(1, t2Snap.education?.questionsCount)
    assertEquals(0, t2Snap.education?.classroomNotesCount)

    // Missing profile recovery when starting from Ready state (P2-03)
    vm.switchProfile("profile_does_not_exist")
    awaitState {
      val st = vm.uiState.value
      !st.isSwitchingRole &&
        st.dashboardState !is LocalDashboardState.Loading &&
        st.banner?.tone == FeedbackTone.ERROR
    }
    assertEquals(P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID, vm.uiState.value.activeProfile?.id)
    assertTrue(vm.uiState.value.dashboardState is LocalDashboardState.Ready)
    val recoveredSnap = (vm.uiState.value.dashboardState as LocalDashboardState.Ready).snapshot
    assertEquals(1, recoveredSnap.grades?.underReviewExams)
    assertEquals(0, recoveredSnap.education?.classroomNotesCount)
    assertFalse(vm.uiState.value.banner?.message.isNullOrBlank())
  }

  @Test
  fun `switchProfile with missing profile transitions non-Ready dashboard to recoverable Error state`() = runBlocking {
    val s = createSeededStack()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { dsScope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = scope,
      produceFile = { File(tempFolder.root, "p203_vm_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    val vm = LocalFoundationViewModel(
      repository = s.foundationRepo,
      sessionManager = sessionManager,
      dashboardRepository = null,
    )

    fun awaitState(predicate: () -> Boolean) {
      val deadline = System.currentTimeMillis() + 5_000L
      while (System.currentTimeMillis() < deadline) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        if (predicate()) return
        Thread.sleep(20L)
      }
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      assertTrue("Timed out waiting for LocalFoundationViewModel state", predicate())
    }

    awaitState { !vm.uiState.value.isLoading && vm.uiState.value.school != null }
    assertTrue(vm.uiState.value.dashboardState is LocalDashboardState.Loading)

    vm.switchProfile("profile_missing_non_ready")
    awaitState {
      val st = vm.uiState.value
      !st.isSwitchingRole &&
        st.dashboardState is LocalDashboardState.Error &&
        st.banner?.tone == FeedbackTone.ERROR
    }
    val errState = vm.uiState.value.dashboardState as LocalDashboardState.Error
    assertFalse(errState.messageAr.isBlank())
    assertFalse(vm.uiState.value.banner?.message.isNullOrBlank())
  }

  @Test
  fun `EducationalToolsViewModel scopes academicYears for linked and unlinked teachers while preserving full list for principal`() = runBlocking {
    val s = createSeededStack()
    val pastYearId = "year_demo_past_2024_2025"
    s.db.localSchoolDao().insertAcademicYear(
      LocalAcademicYearEntity(
        id = pastYearId,
        schoolId = s.schoolId,
        label = "2024-2025",
        startDateIso = "2024-10-01",
        endDateIso = "2025-06-30",
        isCurrent = false,
        isArchived = true,
        createdAtEpochMs = fixedNow - 10_000L,
      ),
    )
    val unlinkedProfileId = "profile_edu_unlinked_test"
    insertExtraTeacherProfile(s, unlinkedProfileId, teacherId = null, displayName = "معلم غير مرتبط أدوات")

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { dsScope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = scope,
      produceFile = { File(tempFolder.root, "p205_edu_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    sessionManager.initializeIfMissing(s.schoolId, s.profileByRole.getValue(SchoolRole.PRINCIPAL))

    val vm = EducationalToolsViewModel(
      foundationRepository = s.foundationRepo,
      schoolAdminRepository = s.schoolAdminRepo,
      studentRepository = s.studentRepo,
      toolsRepository = s.eduToolsRepo,
      sessionManager = sessionManager,
      todayIsoProvider = { todayIso },
    )

    fun awaitState(predicate: () -> Boolean) {
      val deadline = System.currentTimeMillis() + 5_000L
      while (System.currentTimeMillis() < deadline) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        if (predicate()) return
        Thread.sleep(20L)
      }
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      assertTrue("Timed out waiting for EducationalToolsViewModel state", predicate())
    }

    // 1. PRINCIPAL receives ALL school academic years (current + past/archived)
    awaitState { !vm.uiState.value.isLoading && vm.uiState.value.activeRole == SchoolRole.PRINCIPAL }
    val principalYearIds = vm.uiState.value.academicYears.map { it.id }.toSet()
    assertTrue(principalYearIds.contains(IraqiDemoSchoolSeeder.DEMO_YEAR_ID))
    assertTrue(principalYearIds.contains(pastYearId))

    // 2. Linked TEACHER receives ONLY scoped current academic year (no past/archived leak)
    sessionManager.switchRole(SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, s.schoolId)
    awaitState {
      val st = vm.uiState.value
      st.activeRole == SchoolRole.TEACHER &&
        st.activeProfileId == P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID &&
        st.academicYears.isNotEmpty()
    }
    assertEquals(listOf(IraqiDemoSchoolSeeder.DEMO_YEAR_ID), vm.uiState.value.academicYears.map { it.id })
    assertFalse(vm.uiState.value.academicYears.any { it.id == pastYearId })

    // 3. Unlinked TEACHER receives EMPTY academicYears and denied message
    sessionManager.switchRole(SchoolRole.TEACHER, unlinkedProfileId, s.schoolId)
    awaitState {
      val st = vm.uiState.value
      st.activeRole == SchoolRole.TEACHER &&
        st.activeProfileId == unlinkedProfileId &&
        !st.deniedMessageAr.isNullOrBlank()
    }
    assertTrue(vm.uiState.value.academicYears.isEmpty())
  }
}
