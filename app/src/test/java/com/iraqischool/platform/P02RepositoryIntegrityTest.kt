package com.iraqischool.platform

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.CalendarEventInput
import com.iraqischool.platform.local.data.repository.CalendarRepository
import com.iraqischool.platform.local.data.repository.DigitalOfficeRepository
import com.iraqischool.platform.local.data.repository.EducationalToolsRepository
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryMessages
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.SchoolTaskInput
import com.iraqischool.platform.local.data.repository.SchoolTaskRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.repository.TeacherManagementRepository
import com.iraqischool.platform.local.data.repository.repositoryDiagnosticLogger
import com.iraqischool.platform.local.data.repository.resetRepositoryDiagnosticLogger
import com.iraqischool.platform.local.data.repository.runSafeDbWrite
import com.iraqischool.platform.local.data.repository.safeAuditWrite
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.model.AssessmentNoteCategory
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.LessonPlanStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficePriority
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.QuestionDifficulty
import com.iraqischool.platform.local.model.QuestionType
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.ui.LocalErrorHandler
import com.iraqischool.platform.ui.FeedbackTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy

/**
 * P0.2 verification suite:
 * - Pre-delete dependency checks across ALL Room Schema v6 RESTRICT foreign keys.
 * - Successful deletion of unlinked records.
 * - Explicit SQLiteConstraintException & SQLiteException handling without crashing,
 *   without silent swallowing, without fake success, and without data loss.
 * - Alignment between repository Failure(cause) and P0.1 LocalErrorHandler classification.
 * - Guaranteed CancellationException propagation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P02RepositoryIntegrityTest {

  private val openedDbs = mutableListOf<LocalSchoolDatabase>()

  @After
  fun tearDown() {
    resetRepositoryDiagnosticLogger()
    LocalErrorHandler.resetLogger()
    openedDbs.forEach { if (it.isOpen) it.close() }
    openedDbs.clear()
  }

  private fun openDiskDb(): LocalSchoolDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.databaseBuilder(context, LocalSchoolDatabase::class.java, "p02_${System.nanoTime()}.db")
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

  private data class TestEnv(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val principalId: String,
    val foundationRepo: LocalSchoolFoundationRepository,
    val schoolRepo: SchoolAdminRepository,
    val teacherRepo: TeacherManagementRepository,
    val studentRepo: StudentManagementRepository,
    val attendanceRepo: AttendanceRepository,
    val gradesRepo: GradesExamsRepository,
    val calendarRepo: CalendarRepository,
    val taskRepo: SchoolTaskRepository,
    val financeRepo: FinancialRepository,
    val toolsRepo: EducationalToolsRepository,
    val officeRepo: DigitalOfficeRepository,
  )

  private suspend fun createEnv(): TestEnv {
    val db = openDiskDb()
    val foundationRepo = LocalSchoolFoundationRepository(db.localSchoolDao(), IraqiDemoSchoolSeeder(db.localSchoolDao()))
    val seed = foundationRepo.ensureDemoSchoolSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao()).ensureSeeded(seed.schoolId)
    return TestEnv(
      db = db,
      schoolId = seed.schoolId,
      principalId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      foundationRepo = foundationRepo,
      schoolRepo = SchoolAdminRepository(db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao(), db.studentDao()),
      teacherRepo = TeacherManagementRepository(db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao()),
      studentRepo = StudentManagementRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao()),
      attendanceRepo = AttendanceRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.attendanceDao()),
      gradesRepo = GradesExamsRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.gradesExamsDao()),
      calendarRepo = CalendarRepository(db.localSchoolDao(), db.schoolStructureDao(), db.calendarEventDao(), db.gradesExamsDao()),
      taskRepo = SchoolTaskRepository(db.localSchoolDao(), db.schoolTaskDao()),
      financeRepo = FinancialRepository(db.localSchoolDao(), db.studentDao(), db.financeDao()),
      toolsRepo = EducationalToolsRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.educationalToolsDao()),
      officeRepo = DigitalOfficeRepository(db.localSchoolDao(), db.digitalOfficeDao()),
    )
  }

  private fun <T> LocalRepositoryResult<T>.requireData(): T =
    (this as LocalRepositoryResult.Success).data

  @Test
  fun `deleteStudent rejects deletion when linked to attendance, grades, invoices, vouchers, or classroom notes and keeps data intact`() = runBlocking {
    val env = createEnv()
    val yearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID
    val sectionId = "sec_demo_p1_a"
    val subjectId = "subj_demo_math"

    // Helper to create a clean student per FK test
    suspend fun createStudent(code: String): String = env.studentRepo.createStudent(
      schoolId = env.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = env.principalId,
      sectionId = sectionId,
      studentCode = code,
      fullName = "طالب اختبار $code",
      gender = StudentGender.MALE,
      dateOfBirthIso = "2016-05-01",
      guardianName = "ولي أمر $code",
      guardianPhone = "07700000000",
      address = "بغداد",
      enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
      notes = "",
    ).requireData()

    // 1. Attendance link
    val sAtt = createStudent("P02A1")
    env.attendanceRepo.recordAttendance(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      sectionId, sAtt, "2026-03-01", AttendanceStatus.PRESENT,
    ).requireData()
    val rAtt = env.studentRepo.deleteStudent(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, sAtt)
    assertTrue(rAtt is LocalRepositoryResult.ValidationError)
    assertTrue((rAtt as LocalRepositoryResult.ValidationError).messageAr.contains("حضور"))
    assertNotNull(env.db.studentDao().getStudentById(env.schoolId, sAtt))

    // 2. Grade link
    val sGrd = createStudent("P02G1")
    val examId = env.gradesRepo.createExam(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      sectionId, subjectId, "امتحان P02", ExamType.MONTHLY, "2026-03-02", 100.0, 50.0,
    ).requireData()
    env.gradesRepo.recordOrUpdateStudentGrade(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId, examId, sGrd, 88.0,
    ).requireData()
    val rGrd = env.studentRepo.deleteStudent(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, sGrd)
    assertTrue(rGrd is LocalRepositoryResult.ValidationError)
    assertTrue((rGrd as LocalRepositoryResult.ValidationError).messageAr.contains("درجة"))
    assertNotNull(env.db.studentDao().getStudentById(env.schoolId, sGrd))

    // 3. Invoice + Voucher links
    val sFin = createStudent("P02F1")
    val catId = env.financeRepo.createCategory(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      "P02FEE", "قسط اختبار", FinanceCategoryType.TUITION_FEE,
    ).requireData()
    val invId = env.financeRepo.createInvoice(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      yearId, sFin, catId, "قسط أول", "2026-04-01", 250_000L, 0L,
    ).requireData()
    val rInvOnly = env.studentRepo.deleteStudent(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, sFin)
    assertTrue(rInvOnly is LocalRepositoryResult.ValidationError)
    assertTrue((rInvOnly as LocalRepositoryResult.ValidationError).messageAr.contains("فاتورة"))

    env.financeRepo.recordInvoicePayment(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      invId, 100_000L, PaymentMethod.CASH, "2026-03-05", "ولي أمر",
    ).requireData()
    val rInvAndVch = env.studentRepo.deleteStudent(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, sFin)
    assertTrue(rInvAndVch is LocalRepositoryResult.ValidationError)
    val finMsg = (rInvAndVch as LocalRepositoryResult.ValidationError).messageAr
    assertTrue(finMsg.contains("فاتورة") && finMsg.contains("سند"))
    assertNotNull(env.db.studentDao().getStudentById(env.schoolId, sFin))

    // 4. Classroom note link
    val sNote = createStudent("P02N1")
    env.toolsRepo.createClassroomNote(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      sectionId, subjectId, sNote, "2026-03-06",
      AssessmentNoteCategory.PARTICIPATION, 5, "مشاركة ممتازة في الدرس", "",
    ).requireData()
    val rNote = env.studentRepo.deleteStudent(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, sNote)
    assertTrue(rNote is LocalRepositoryResult.ValidationError)
    assertTrue((rNote as LocalRepositoryResult.ValidationError).messageAr.contains("ملاحظة"))
    assertNotNull(env.db.studentDao().getStudentById(env.schoolId, sNote))

    // 5. Unlinked student deletes cleanly
    val sFree = createStudent("P02FREE")
    assertTrue(env.studentRepo.deleteStudent(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, sFree) is LocalRepositoryResult.Success)
    assertNull(env.db.studentDao().getStudentById(env.schoolId, sFree))
  }

  @Test
  fun `deleteTeacher rejects deletion when linked to assignment and succeeds once unlinked`() = runBlocking {
    val env = createEnv()
    val tId = env.teacherRepo.createTeacher(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      "P02T1", "أحمد محمود علي", "رياضيات", "07701234567", "t@school.iq", "2025-09-21", TeacherEmploymentStatus.ACTIVE,
    ).requireData()
    val asgId = env.teacherRepo.assignTeacherToSectionSubject(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      IraqiDemoSchoolSeeder.DEMO_YEAR_ID, tId, "sec_demo_p1_a", "subj_demo_math", 4,
    ).requireData()

    val blocked = env.teacherRepo.deleteTeacher(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, tId)
    assertTrue(blocked is LocalRepositoryResult.ValidationError)
    assertNotNull(env.db.teacherDao().getTeacherById(env.schoolId, tId))

    env.teacherRepo.removeAssignment(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, asgId).requireData()
    assertTrue(env.teacherRepo.deleteTeacher(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, tId) is LocalRepositoryResult.Success)
    assertNull(env.db.teacherDao().getTeacherById(env.schoolId, tId))
  }

  @Test
  fun `deleteAcademicYear, GradeLevel, Section, and Subject reject deletion when linked ONLY to P24-P26 records and delete cleanly once unlinked`() = runBlocking {
    val env = createEnv()

    // Academic year linked ONLY to a school task (no sections/students/assignments)
    val yearTask = env.foundationRepo.addAcademicYear(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId, "2028-2029", "2028-09-01", "2029-06-30",
    ).requireData()
    val taskId = env.taskRepo.createTask(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      SchoolTaskInput(
        academicYearId = yearTask.id,
        title = "مهمة مرتبطة بالعام",
        assigneeProfileId = env.principalId,
        createdDateIso = "2026-03-01",
        dueDateIso = "2026-03-10",
        priority = TaskPriority.MEDIUM,
        status = TaskStatus.NEW,
      ),
    ).requireData()
    val rYearTask = env.schoolRepo.deleteAcademicYear(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, yearTask.id)
    assertTrue(rYearTask is LocalRepositoryResult.ValidationError)
    assertTrue((rYearTask as LocalRepositoryResult.ValidationError).messageAr.contains("مهمة"))
    assertNotNull(env.db.localSchoolDao().getAcademicYearById(env.schoolId, yearTask.id))
    env.taskRepo.deleteTask(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, taskId).requireData()
    assertTrue(env.schoolRepo.deleteAcademicYear(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, yearTask.id) is LocalRepositoryResult.Success)

    // Academic year linked ONLY to a Digital Office document
    val yearDoc = env.foundationRepo.addAcademicYear(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId, "2029-2030", "2029-09-01", "2030-06-30",
    ).requireData()
    val docId = env.officeRepo.createDocument(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      yearDoc.id, OfficeDocumentType.MEMO, "مذكرة اختبار", "محتوى", "المديرية", "2026-03-01", null, OfficePriority.NORMAL, null, false,
    ).requireData()
    val rYearDoc = env.schoolRepo.deleteAcademicYear(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, yearDoc.id)
    assertTrue(rYearDoc is LocalRepositoryResult.ValidationError)
    assertTrue((rYearDoc as LocalRepositoryResult.ValidationError).messageAr.contains("معاملة"))
    assertNotNull(env.db.localSchoolDao().getAcademicYearById(env.schoolId, yearDoc.id))
    env.officeRepo.deleteDraftDocument(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, docId).requireData()
    assertTrue(env.schoolRepo.deleteAcademicYear(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, yearDoc.id) is LocalRepositoryResult.Success)

    // Grade level linked ONLY to a calendar event
    val gradeId = env.schoolRepo.createGradeLevel(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId, "صف اختباري P02", SchoolStageType.PRIMARY, 50,
    ).requireData()
    val evtId = env.calendarRepo.createEvent(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      CalendarEventInput(
        academicYearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID,
        gradeLevelId = gradeId,
        title = "حدث صف P02",
        eventType = CalendarEventType.SCHOOL_EVENT,
        startDateIso = "2026-04-10",
        endDateIso = "2026-04-10",
      ),
    ).requireData()
    val rGrade = env.schoolRepo.deleteGradeLevel(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, gradeId)
    assertTrue(rGrade is LocalRepositoryResult.ValidationError)
    assertTrue((rGrade as LocalRepositoryResult.ValidationError).messageAr.contains("تقويم"))
    assertNotNull(env.db.schoolStructureDao().getGradeLevelById(env.schoolId, gradeId))
    env.calendarRepo.deleteEvent(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, evtId).requireData()

    // Section linked ONLY to a lesson plan (no students/assignments)
    val secId = env.schoolRepo.createSection(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      IraqiDemoSchoolSeeder.DEMO_YEAR_ID, gradeId, "شعبة P02", 25, "قاعة 9",
    ).requireData()
    val subjId = env.schoolRepo.createSubject(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId, "مادة اختبار P02", "P02S", 3,
    ).requireData()
    val lpId = env.toolsRepo.createLessonPlan(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      IraqiDemoSchoolSeeder.DEMO_YEAR_ID, gradeId, subjId, secId,
      "خطة درس P02", "الوحدة 1", "2026-04-11", 45, "هدف", "نشاط", "واجب", LessonPlanStatus.DRAFT,
    ).requireData()
    val rSec = env.schoolRepo.deleteSection(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, secId)
    assertTrue(rSec is LocalRepositoryResult.ValidationError)
    assertTrue((rSec as LocalRepositoryResult.ValidationError).messageAr.contains("خطة درس"))
    assertNotNull(env.db.schoolStructureDao().getSectionById(env.schoolId, secId))

    val rSubj = env.schoolRepo.deleteSubject(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, subjId)
    assertTrue(rSubj is LocalRepositoryResult.ValidationError)
    assertTrue((rSubj as LocalRepositoryResult.ValidationError).messageAr.contains("خطة درس"))
    assertNotNull(env.db.schoolStructureDao().getSubjectById(env.schoolId, subjId))

    // Unlink lesson plan and verify question bank also blocks subject deletion
    env.toolsRepo.deleteLessonPlan(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, lpId).requireData()
    val qbId = env.toolsRepo.createQuestion(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      IraqiDemoSchoolSeeder.DEMO_YEAR_ID, gradeId, subjId,
      "ما هو ناتج 2 + 2 في اختبار P02؟", QuestionType.SHORT_ANSWER, QuestionDifficulty.EASY, "", "4", 5.0,
    ).requireData()
    val rSubjQb = env.schoolRepo.deleteSubject(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, subjId)
    assertTrue(rSubjQb is LocalRepositoryResult.ValidationError)
    assertTrue((rSubjQb as LocalRepositoryResult.ValidationError).messageAr.contains("سؤال"))
    env.toolsRepo.deleteQuestion(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, qbId).requireData()

    // Now all unlinked records delete cleanly in leaf-to-parent order
    assertTrue(env.schoolRepo.deleteSection(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, secId) is LocalRepositoryResult.Success)
    assertTrue(env.schoolRepo.deleteSubject(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, subjId) is LocalRepositoryResult.Success)
    assertTrue(env.schoolRepo.deleteGradeLevel(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, gradeId) is LocalRepositoryResult.Success)
  }

  @Test
  fun `repository handles simulated SQLiteConstraintException and SQLiteException safely without false success or data loss`() = runBlocking {
    val env = createEnv()
    val logged = mutableListOf<String>()
    repositoryDiagnosticLogger = { tag, msg, _ -> logged.add("$tag:$msg") }

    val realStudentDao = env.db.studentDao()
    val studentId = env.studentRepo.createStudent(
      env.schoolId, SchoolRole.PRINCIPAL, env.principalId,
      "sec_demo_p1_a", "P02SIM1", "طالب محاكاة الخطأ", StudentGender.MALE,
      "2016-01-01", "ولي أمر", "07701112223", "بغداد", StudentEnrollmentStatus.ACTIVE, "",
    ).requireData()

    // Dynamic proxy delegating to real Room DAO except throwing on update/delete
    var throwOnDelete: Throwable? = SQLiteConstraintException("FOREIGN KEY constraint failed (code 787)")
    val studentDaoProxy = Proxy.newProxyInstance(
      StudentDao::class.java.classLoader,
      arrayOf(StudentDao::class.java),
    ) { _, method, args ->
      if (method.name == "deleteStudent") {
        throwOnDelete?.let { throw it }
      }
      try {
        if (args == null) method.invoke(realStudentDao) else method.invoke(realStudentDao, *args)
      } catch (ite: InvocationTargetException) {
        throw ite.targetException
      }
    } as StudentDao

    val proxiedStudentRepo = StudentManagementRepository(env.db.localSchoolDao(), env.db.schoolStructureDao(), studentDaoProxy)

    // 1. Simulated SQLiteConstraintException -> Failure with cause preserved & Arabic message aligned with P0.1
    val auditCountBefore = env.db.localSchoolDao().observeRecentAuditLogs(env.schoolId, 200).first().size
    val resConstraint = proxiedStudentRepo.deleteStudent(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, studentId)
    assertTrue(resConstraint is LocalRepositoryResult.Failure)
    val failureC = resConstraint as LocalRepositoryResult.Failure
    assertTrue(failureC.cause is SQLiteConstraintException)
    val expectedConstraintMsg = "لا يمكن حذف سجل الطالب لارتباطه بسجلات تابعة. استخدم الأرشفة للحفاظ على السجل التاريخي."
    assertEquals(expectedConstraintMsg, failureC.messageAr)
    val bannerC = LocalErrorHandler.toBanner(failureC, "نجاح وهمي", "deleteStudent")
    assertEquals(FeedbackTone.ERROR, bannerC.tone)
    assertEquals(expectedConstraintMsg, bannerC.message)
    assertNotNull(realStudentDao.getStudentById(env.schoolId, studentId))
    val auditAfterConstraint = env.db.localSchoolDao().observeRecentAuditLogs(env.schoolId, 200).first()
    assertEquals("No success audit should be written on failed delete", auditCountBefore, auditAfterConstraint.size)

    // 2. Simulated SQLiteException -> Failure with cause preserved & no data loss
    throwOnDelete = SQLiteException("database is locked (code 5)")
    val resDb = proxiedStudentRepo.deleteStudent(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, studentId)
    assertTrue(resDb is LocalRepositoryResult.Failure)
    val failureDb = resDb as LocalRepositoryResult.Failure
    assertTrue(failureDb.cause is SQLiteException)
    assertEquals(LocalRepositoryMessages.DATABASE_ERROR_AR, failureDb.messageAr)
    val bannerDb = LocalErrorHandler.toBanner(failureDb, "نجاح وهمي", "deleteStudent")
    assertEquals(FeedbackTone.ERROR, bannerDb.tone)
    assertEquals(LocalRepositoryMessages.DATABASE_ERROR_AR, bannerDb.message)
    assertNotNull(realStudentDao.getStudentById(env.schoolId, studentId))

    // Diagnostics recorded both failures
    assertTrue(logged.any { it.contains("category=CONSTRAINT") })
    assertTrue(logged.any { it.contains("category=DATABASE") })

    // 3. Simulated SQLiteException inside SchoolAdminRepository.deleteSubject
    val realStructureDao = env.db.schoolStructureDao()
    val subjId = env.schoolRepo.createSubject(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, "مادة خطأ", "P02E", 2).requireData()
    val structureProxy = Proxy.newProxyInstance(
      SchoolStructureDao::class.java.classLoader,
      arrayOf(SchoolStructureDao::class.java),
    ) { _, method, args ->
      if (method.name == "deleteSubject") {
        throw SQLiteException("disk I/O error")
      }
      try {
        if (args == null) method.invoke(realStructureDao) else method.invoke(realStructureDao, *args)
      } catch (ite: InvocationTargetException) {
        throw ite.targetException
      }
    } as SchoolStructureDao
    val proxiedSchoolRepo = SchoolAdminRepository(env.db.localSchoolDao(), structureProxy, env.db.teacherDao(), env.db.studentDao())
    val resSubjFail = proxiedSchoolRepo.deleteSubject(env.schoolId, SchoolRole.PRINCIPAL, env.principalId, subjId)
    assertTrue(resSubjFail is LocalRepositoryResult.Failure)
    assertNotNull(realStructureDao.getSubjectById(env.schoolId, subjId))
  }

  @Test
  fun `runSafeDbWrite and safeAuditWrite always rethrow CancellationException and never swallow audit errors silently`() = runBlocking {
    val logged = mutableListOf<String>()
    repositoryDiagnosticLogger = { tag, msg, _ -> logged.add("$tag:$msg") }

    try {
      runSafeDbWrite<Unit>(operation = "cancelOp") {
        throw CancellationException("cancelled")
      }
      fail("CancellationException must be rethrown")
    } catch (_: CancellationException) {
      // expected
    }

    try {
      safeAuditWrite(operation = "cancelAudit") {
        throw CancellationException("cancelled")
      }
      fail("CancellationException must be rethrown from safeAuditWrite")
    } catch (_: CancellationException) {
      // expected
    }

    // Secondary audit failure logs safely without throwing
    safeAuditWrite(operation = "auditFail") {
      throw SQLiteException("audit table busy")
    }
    assertTrue(logged.any { it.contains("op=auditFail") && it.contains("category=DATABASE") })
  }
}
