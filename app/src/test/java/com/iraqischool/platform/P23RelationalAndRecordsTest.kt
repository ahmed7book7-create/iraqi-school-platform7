package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.sync.DraftEntityType
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolEntity
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.db.LocalSubjectEntity
import com.iraqischool.platform.local.data.db.LocalTeacherEntity
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.repository.TeacherManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeCalculator
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P23RelationalAndRecordsTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val openedDbs = mutableListOf<LocalSchoolDatabase>()
  private var draftDb: DraftDatabase? = null
  private var storeScope: CoroutineScope? = null

  @After
  fun tearDown() {
    openedDbs.forEach { if (it.isOpen) it.close() }
    openedDbs.clear()
    draftDb?.close()
    storeScope?.cancel()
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

  private data class Stack(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val foundationRepo: LocalSchoolFoundationRepository,
    val schoolRepo: SchoolAdminRepository,
    val teacherRepo: TeacherManagementRepository,
    val studentRepo: StudentManagementRepository,
    val attendanceRepo: AttendanceRepository,
    val gradesRepo: GradesExamsRepository,
    val p23Seeder: P23AcademicRecordsDemoSeeder,
  )

  private suspend fun createSeededStack(dbName: String = "p23_${System.nanoTime()}.db"): Stack {
    val db = openDiskDb(dbName)
    val foundationRepo = LocalSchoolFoundationRepository(db.localSchoolDao(), IraqiDemoSchoolSeeder(db.localSchoolDao()))
    val seed = foundationRepo.ensureDemoSchoolSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao()).ensureSeeded(seed.schoolId)
    val p23Seeder = P23AcademicRecordsDemoSeeder(db.p23SeedDao())
    p23Seeder.ensureSeeded(seed.schoolId)
    P32TeacherLinksDemoSeeder(db).ensureSeeded(seed.schoolId)
    val scopeResolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())
    return Stack(
      db = db,
      schoolId = seed.schoolId,
      foundationRepo = foundationRepo,
      schoolRepo = SchoolAdminRepository(db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao(), db.studentDao(), teacherScopeResolver = scopeResolver),
      teacherRepo = TeacherManagementRepository(db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao()),
      studentRepo = StudentManagementRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), teacherScopeResolver = scopeResolver),
      attendanceRepo = AttendanceRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.attendanceDao(), teacherScopeResolver = scopeResolver),
      gradesRepo = GradesExamsRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.gradesExamsDao(), teacherScopeResolver = scopeResolver),
      p23Seeder = p23Seeder,
    )
  }

  private fun principalId() = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID

  @Test
  fun `relational integrity rejects mismatched grade, academic year, and cross-school entities`() = runBlocking {
    val s = createSeededStack()

    // Insert a second school + teacher + subject directly to simulate cross-school attack
    val otherSchoolId = "school_other"
    s.db.localSchoolDao().insertSchool(
      LocalSchoolEntity(otherSchoolId, "IRQ-OTHER", "مدرسة أخرى", "البصرة", "المركز", "البصرة", "PRIMARY", "مدير", true, 1, 1000L, 1000L)
    )
    s.db.teacherDao().insertTeacher(
      LocalTeacherEntity("tchr_other", otherSchoolId, "TCH-OTH-1", "معلم خارجي", "علوم", "", "", "2024-09-01", TeacherEmploymentStatus.ACTIVE.name, false, true, 1000L, 1000L)
    )
    s.db.schoolStructureDao().insertSubject(
      LocalSubjectEntity("subj_other", otherSchoolId, "مادة خارجية", "OTH", 2, false, 1000L, 1000L)
    )

    val otherYearId = (s.foundationRepo.addAcademicYear(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "2027-2028", "2027-09-20", "2028-06-15") as LocalRepositoryResult.Success).data.id

    // 1. Registering student in a section NOT belonging to student's expected grade level -> BLOCKED
    val badGrade = s.studentRepo.createStudent(
      schoolId = s.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalId(),
      sectionId = "sec_demo_p1_a",
      studentCode = "STD-BAD-GRD",
      fullName = "طالب صف مخالف",
      gender = StudentGender.MALE,
      dateOfBirthIso = "2019-01-01",
      guardianName = "ولي",
      guardianPhone = "0770",
      address = "",
      enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
      notes = "",
      expectedGradeLevelId = "grade_demo_p6",
    )
    assertTrue(badGrade is LocalRepositoryResult.ValidationError)

    // 2. Linking student to an academic year incompatible with section's academic year -> BLOCKED
    val badYear = s.studentRepo.createStudent(
      schoolId = s.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalId(),
      sectionId = "sec_demo_p1_a",
      studentCode = "STD-BAD-YR",
      fullName = "طالب عام مخالف",
      gender = StudentGender.MALE,
      dateOfBirthIso = "2019-01-01",
      guardianName = "ولي",
      guardianPhone = "0770",
      address = "",
      enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
      notes = "",
      expectedAcademicYearId = otherYearId,
    )
    assertTrue(badYear is LocalRepositoryResult.ValidationError)

    // 3. Creating assignment with teacher OR subject from a DIFFERENT school -> BLOCKED
    val badTeacherSchool = s.teacherRepo.assignTeacherToSectionSubject(
      s.schoolId, SchoolRole.PRINCIPAL, principalId(),
      IraqiDemoSchoolSeeder.DEMO_YEAR_ID, "tchr_other", "sec_demo_p1_a", "subj_demo_math", 4,
    )
    assertTrue(badTeacherSchool is LocalRepositoryResult.ValidationError)

    val badSubjectSchool = s.teacherRepo.assignTeacherToSectionSubject(
      s.schoolId, SchoolRole.PRINCIPAL, principalId(),
      IraqiDemoSchoolSeeder.DEMO_YEAR_ID, "tchr_demo_01", "sec_demo_p1_a", "subj_other", 4,
    )
    assertTrue(badSubjectSchool is LocalRepositoryResult.ValidationError)

    // 4. Creating assignment with academic year incompatible with section's year -> BLOCKED
    val badAsgYear = s.teacherRepo.assignTeacherToSectionSubject(
      s.schoolId, SchoolRole.PRINCIPAL, principalId(),
      otherYearId, "tchr_demo_01", "sec_demo_p1_a", "subj_demo_math", 4,
    )
    assertTrue(badAsgYear is LocalRepositoryResult.ValidationError)

    // Also block recording attendance/grades for student in wrong section
    assertTrue(
      s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, "sec_demo_s4_a", "std_demo_01", "2026-12-22", AttendanceStatus.PRESENT)
        is LocalRepositoryResult.ValidationError
    )
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, "exam_demo_math_locked", "std_demo_01", 15.0)
        is LocalRepositoryResult.ValidationError
    )
  }

  @Test
  fun `attendance supports all 4 statuses, prevents duplicates, validates dates, and computes stats`() = runBlocking {
    val s = createSeededStack()

    val teacher2Id = P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID
    // Invalid date rejected
    assertTrue(
      s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.TEACHER, teacher2Id, "sec_demo_p1_a", "std_demo_01", "2026-02-30", AttendanceStatus.PRESENT)
        is LocalRepositoryResult.ValidationError
    )

    // Record all 4 statuses on a fresh day
    val r1 = s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.TEACHER, teacher2Id, "sec_demo_p1_a", "std_demo_01", "2026-11-17", AttendanceStatus.PRESENT)
    val r2 = s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.TEACHER, teacher2Id, "sec_demo_p1_a", "std_demo_02", "2026-11-17", AttendanceStatus.LATE, "تأخر 15 دقيقة")
    val r3 = s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "sec_demo_p1_b", "std_demo_03", "2026-11-17", AttendanceStatus.ABSENT)
    val r4 = s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp", "sec_demo_p6_a", "std_demo_04", "2026-11-17", AttendanceStatus.EXCUSED, "إجازة")
    assertTrue(r1 is LocalRepositoryResult.Success && r2 is LocalRepositoryResult.Success && r3 is LocalRepositoryResult.Success && r4 is LocalRepositoryResult.Success)

    // Duplicate same student + same day -> BLOCKED
    val dup = s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.TEACHER, teacher2Id, "sec_demo_p1_a", "std_demo_01", "2026-11-17", AttendanceStatus.ABSENT)
    assertTrue(dup is LocalRepositoryResult.ValidationError)

    // Update status allowed for assigned TEACHER
    val id1 = (r1 as LocalRepositoryResult.Success).data
    assertTrue(s.attendanceRepo.updateAttendanceRecord(s.schoolId, SchoolRole.TEACHER, teacher2Id, id1, AttendanceStatus.EXCUSED, "عذر رسمي") is LocalRepositoryResult.Success)

    val dayRecords = (s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
      .filter { it.attendanceDateIso == "2026-11-17" }
    val stats = GradeCalculator.computeAttendanceStats(dayRecords)
    assertEquals(4, stats.totalRecords)
    assertEquals(0, stats.presentCount)
    assertEquals(1, stats.lateCount)
    assertEquals(1, stats.absentCount)
    assertEquals(2, stats.excusedCount)
    assertEquals(25.0, stats.attendanceRatePercent, 0.01)
    assertEquals(25.0, stats.absenceRatePercent, 0.01)
  }

  @Test
  fun `grades workflow validates score bounds, calculates totals accurately, locks atomically, and enforces documented reopen`() = runBlocking {
    val s = createSeededStack()

    val teacher1Id = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
    val examId = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.TEACHER, teacher1Id,
      "sec_demo_i1_a", "subj_demo_math", "اختبار الفصل الأول", ExamType.MONTHLY, "2026-12-24", 50.0, 25.0,
    ) as LocalRepositoryResult.Success).data

    // Invalid scores blocked (over max, negative, NaN, Infinity)
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacher1Id, examId, "std_demo_05", 50.5) is LocalRepositoryResult.ValidationError)
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacher1Id, examId, "std_demo_05", -1.0) is LocalRepositoryResult.ValidationError)
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacher1Id, examId, "std_demo_05", Double.NaN) is LocalRepositoryResult.ValidationError)
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacher1Id, examId, "std_demo_05", Double.POSITIVE_INFINITY) is LocalRepositoryResult.ValidationError)

    // Cannot approve straight from DRAFT
    assertTrue(s.gradesRepo.approveAndLockExam(s.schoolId, SchoolRole.PRINCIPAL, principalId(), examId) is LocalRepositoryResult.ValidationError)

    // Enter valid scores (std_demo_05 = 45/50 -> 90% امتياز, std_demo_06 = 20/50 -> 40% راسب)
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacher1Id, examId, "std_demo_05", 45.0) is LocalRepositoryResult.Success)
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacher1Id, examId, "std_demo_06", 20.0) is LocalRepositoryResult.Success)

    // Verify math calculations
    val grades = (s.gradesRepo.observeGradesForExam(s.schoolId, SchoolRole.PRINCIPAL, examId).first() as LocalRepositoryResult.Success).data
    val summary = GradeCalculator.computeExamSummary(grades.map { it.score }, 50.0, 25.0)
    assertEquals(2, summary.gradedCount)
    assertEquals(65.0, summary.totalScoreSum, 0.01)
    assertEquals(32.5, summary.averageScore, 0.01)
    assertEquals(65.0, summary.averagePercent, 0.01)
    assertEquals(1, summary.passCount)
    assertEquals(1, summary.failCount)
    assertEquals("امتياز", GradeCalculator.gradeBandAr(90.0))
    assertEquals("راسب", GradeCalculator.gradeBandAr(40.0))

    // Submit for review -> TEACHER CANNOT approve/lock
    assertTrue(s.gradesRepo.submitExamForReview(s.schoolId, SchoolRole.TEACHER, teacher1Id, examId) is LocalRepositoryResult.Success)
    assertTrue(s.gradesRepo.approveAndLockExam(s.schoolId, SchoolRole.TEACHER, teacher1Id, examId) is LocalRepositoryResult.Denied)

    // VICE_PRINCIPAL approves and locks atomically
    assertTrue(s.gradesRepo.approveAndLockExam(s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp", examId) is LocalRepositoryResult.Success)
    val lockedExam = s.db.gradesExamsDao().getExamById(s.schoolId, examId)!!
    assertEquals(GradeWorkflowStatus.APPROVED_LOCKED.name, lockedExam.workflowStatus)

    // Editing or deleting locked exam/grade MUST be blocked even for PRINCIPAL
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.PRINCIPAL, principalId(), examId, "std_demo_05", 49.0) is LocalRepositoryResult.ValidationError)
    assertTrue(s.gradesRepo.deleteExam(s.schoolId, SchoolRole.PRINCIPAL, principalId(), examId) is LocalRepositoryResult.ValidationError)

    // Reopen requires PRINCIPAL/VICE_PRINCIPAL AND non-blank reason >= 5 chars
    assertTrue(s.gradesRepo.reopenLockedExam(s.schoolId, SchoolRole.TEACHER, teacher1Id, examId, "تصحيح خطأ مطبعي") is LocalRepositoryResult.Denied)
    assertTrue(s.gradesRepo.reopenLockedExam(s.schoolId, SchoolRole.PRINCIPAL, principalId(), examId, "لا") is LocalRepositoryResult.ValidationError)
    assertTrue(s.gradesRepo.reopenLockedExam(s.schoolId, SchoolRole.PRINCIPAL, principalId(), examId, "تصحيح درجة وفق قرار لجنة الامتحان") is LocalRepositoryResult.Success)

    // Now editing works again
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.PRINCIPAL, principalId(), examId, "std_demo_05", 48.0) is LocalRepositoryResult.Success)
  }

  @Test
  fun `six-role RBAC strictly enforces repository access and blocks TECH_ADMIN from grades`() = runBlocking {
    val s = createSeededStack()

    val attViewAllowed = setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.TEACHER, SchoolRole.ADMIN_STAFF)
    val attWriteAllowed = setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.TEACHER)
    val grdViewAllowed = setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.TEACHER)
    val grdApproveAllowed = setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)

    for (role in SchoolRole.entries) {
      val actorT1 = if (role == SchoolRole.TEACHER) P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID else "p_$role"
      val actorT2 = if (role == SchoolRole.TEACHER) P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID else "p_$role"
      val attRead = s.attendanceRepo.observeAttendanceRecords(s.schoolId, role, actorT1).first()
      assertEquals("Attendance VIEW mismatch for $role", role in attViewAllowed, attRead is LocalRepositoryResult.Success)

      val uniqueDate = "2026-11-${10 + role.ordinal}"
      val attCreate = s.attendanceRepo.recordAttendance(s.schoolId, role, actorT2, "sec_demo_p1_a", "std_demo_01", uniqueDate, AttendanceStatus.PRESENT)
      assertEquals("Attendance CREATE mismatch for $role", role in attWriteAllowed, attCreate is LocalRepositoryResult.Success)
      if (role !in attWriteAllowed) {
        assertTrue("Attendance CREATE must be Denied for $role", attCreate is LocalRepositoryResult.Denied)
      }

      val grdRead = s.gradesRepo.observeExams(s.schoolId, role, actorT1).first()
      val grdDetail = s.gradesRepo.observeGradesForExam(s.schoolId, role, "exam_demo_math_locked", actorT1).first()
      val grdSum = s.gradesRepo.observeStudentGradeSummaries(s.schoolId, role, actorT1).first()
      assertEquals("Grades VIEW mismatch for $role", role in grdViewAllowed, grdRead is LocalRepositoryResult.Success)
      assertEquals("Locked grades VIEW mismatch for $role", role in grdViewAllowed, grdDetail is LocalRepositoryResult.Success)
      assertEquals("Grades summaries VIEW mismatch for $role", role in grdViewAllowed, grdSum is LocalRepositoryResult.Success)

      val approve = s.gradesRepo.approveAndLockExam(s.schoolId, role, actorT2, "exam_demo_arab_review")
      if (role in grdApproveAllowed) {
        assertFalse("Approve must not be Denied for $role", approve is LocalRepositoryResult.Denied)
      } else {
        assertTrue("Approve must be Denied for $role", approve is LocalRepositoryResult.Denied)
      }
    }

    // Explicitly double-check TECH_ADMIN cannot see approved grades
    assertTrue(s.gradesRepo.observeExams(s.schoolId, SchoolRole.TECH_ADMIN).first() is LocalRepositoryResult.Denied)
    assertTrue(s.gradesRepo.observeGradesForExam(s.schoolId, SchoolRole.TECH_ADMIN, "exam_demo_math_locked").first() is LocalRepositoryResult.Denied)
  }

  @Test
  fun `P23 seeder is idempotent and data persists across reopen and DraftDatabase purge`() = runBlocking {
    val dbName = "p23_persist_${System.nanoTime()}.db"
    val s1 = createSeededStack(dbName)

    assertFalse(s1.p23Seeder.ensureSeeded(s1.schoolId))
    val concurrent = (1..5).map { async(Dispatchers.Default) { s1.p23Seeder.ensureSeeded(s1.schoolId) } }.awaitAll()
    assertTrue(concurrent.none { it })

    val attId = (s1.attendanceRepo.recordAttendance(s1.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID, "sec_demo_p1_a", "std_demo_01", "2026-11-15", AttendanceStatus.LATE, "تأخر") as LocalRepositoryResult.Success).data
    s1.db.close()

    val context = ApplicationProvider.getApplicationContext<Context>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { storeScope = it }
    val sessionStore = createTempSessionStore(tempFolder.root, scope)
    sessionStore.setSharedDeviceMode(false)
    val dDb = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java).allowMainThreadQueries().build().also { draftDb = it }
    val draftRepo = DraftRepository(dDb.draftDao(), TestAesGcmDraftCipher(), sessionStore)
    draftRepo.createDraft("uid_1", s1.schoolId, IraqiDemoSchoolSeeder.DEMO_YEAR_ID, DraftEntityType.TASK_DRAFT, "{}")
    draftRepo.purgeAllDrafts()

    val db2 = openDiskDb(dbName)
    assertFalse(P23AcademicRecordsDemoSeeder(db2.p23SeedDao()).ensureSeeded(s1.schoolId))
    assertEquals(161, db2.attendanceDao().countAttendanceRecords(s1.schoolId))
    assertEquals(8, db2.gradesExamsDao().countExams(s1.schoolId))
    assertEquals(15, db2.gradesExamsDao().countAllGrades(s1.schoolId))
    assertTrue(db2.attendanceDao().getRecordById(s1.schoolId, attId) != null)
  }
}
