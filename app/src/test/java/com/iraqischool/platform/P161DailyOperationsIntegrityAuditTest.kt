package com.iraqischool.platform

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.db.LocalStudentEntity
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.CalendarEventInput
import com.iraqischool.platform.local.data.repository.CalendarRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.SchoolTaskInput
import com.iraqischool.platform.local.data.repository.SchoolTaskRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.CalendarEventStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.CalendarViewMode
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeCalculator
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.model.ReminderUrgency
import com.iraqischool.platform.local.model.SchoolTaskModel
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.model.TaskSummaryStats
import com.iraqischool.platform.local.ui.attendance.AttendanceUiState
import com.iraqischool.platform.local.ui.calendar.CalendarTasksUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P161DailyOperationsIntegrityAuditTest {

  private val openedDbs = mutableListOf<LocalSchoolDatabase>()
  private val fixedNowEpochMs = 1797840000000L // ~2026-12-21
  private val fixedTodayIso = "2026-12-21"
  private val asciiIsoRegex = Regex("""^[0-9]{4}-[0-9]{2}-[0-9]{2}$""")

  @After
  fun tearDown() {
    openedDbs.forEach { if (it.isOpen) it.close() }
    openedDbs.clear()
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

  private data class AuditStack(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val yearId: String,
    val attendanceRepo: AttendanceRepository,
    val gradesRepo: GradesExamsRepository,
    val calendarRepo: CalendarRepository,
    val taskRepo: SchoolTaskRepository,
    val profileByRole: Map<SchoolRole, String>,
  )

  private suspend fun createSeededStack(dbName: String = "p161_${System.nanoTime()}.db"): AuditStack {
    val db = openDiskDb(dbName)
    val seed = IraqiDemoSchoolSeeder(db.localSchoolDao(), { fixedNowEpochMs }).ensureSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao(), { fixedNowEpochMs }).ensureSeeded(seed.schoolId)
    P23AcademicRecordsDemoSeeder(db.p23SeedDao(), { fixedNowEpochMs }).ensureSeeded(seed.schoolId)
    P24CalendarTasksDemoSeeder(db.p24SeedDao(), { fixedNowEpochMs }).ensureSeeded(seed.schoolId)
    P32TeacherLinksDemoSeeder(db, { fixedNowEpochMs }).ensureSeeded(seed.schoolId)

    val profiles = db.localSchoolDao().observeStaffProfiles(seed.schoolId).first()
      .associate { SchoolRole.valueOf(it.roleName) to it.id }
      .toMutableMap()
      .apply { this[SchoolRole.TEACHER] = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID }
    val scopeResolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())

    return AuditStack(
      db = db,
      schoolId = seed.schoolId,
      yearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID,
      attendanceRepo = AttendanceRepository(
        schoolDao = db.localSchoolDao(),
        structureDao = db.schoolStructureDao(),
        studentDao = db.studentDao(),
        attendanceDao = db.attendanceDao(),
        teacherScopeResolver = scopeResolver,
        nowEpochMsProvider = { fixedNowEpochMs },
      ),
      gradesRepo = GradesExamsRepository(
        schoolDao = db.localSchoolDao(),
        structureDao = db.schoolStructureDao(),
        studentDao = db.studentDao(),
        gradesDao = db.gradesExamsDao(),
        teacherScopeResolver = scopeResolver,
        nowEpochMsProvider = { fixedNowEpochMs },
      ),
      calendarRepo = CalendarRepository(
        schoolDao = db.localSchoolDao(),
        structureDao = db.schoolStructureDao(),
        calendarDao = db.calendarEventDao(),
        gradesDao = db.gradesExamsDao(),
        teacherScopeResolver = scopeResolver,
        nowEpochMsProvider = { fixedNowEpochMs },
      ),
      taskRepo = SchoolTaskRepository(
        schoolDao = db.localSchoolDao(),
        taskDao = db.schoolTaskDao(),
        teacherScopeResolver = scopeResolver,
        nowEpochMsProvider = { fixedNowEpochMs },
      ),
      profileByRole = profiles,
    )
  }

  private inline fun withLocale(locale: Locale, block: () -> Unit) {
    val previous = Locale.getDefault()
    Locale.setDefault(locale)
    try {
      block()
    } finally {
      Locale.setDefault(previous)
    }
  }

  private suspend fun seedActiveStudents(
    stack: AuditStack,
    sectionId: String,
    gradeLevelId: String,
    count: Int,
    prefix: String = "p161_std",
  ): List<LocalStudentEntity> {
    val students = (1..count).map { idx ->
      LocalStudentEntity(
        id = "${prefix}_$idx",
        schoolId = stack.schoolId,
        academicYearId = stack.yearId,
        gradeLevelId = gradeLevelId,
        sectionId = sectionId,
        studentCode = "P161-${prefix.uppercase(Locale.US)}-${String.format(Locale.US, "%03d", idx)}",
        fullName = "طالب تدقيق رقم $idx",
        gender = if (idx % 2 == 0) StudentGender.MALE.name else StudentGender.FEMALE.name,
        dateOfBirthIso = "2015-05-10",
        guardianName = "ولي أمر $idx",
        guardianPhone = "07700000${String.format(Locale.US, "%03d", idx)}",
        enrollmentStatus = StudentEnrollmentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = false,
        createdAtEpochMs = fixedNowEpochMs,
        updatedAtEpochMs = fixedNowEpochMs,
      )
    }
    stack.db.studentDao().insertStudents(students)
    return students
  }

  // ==================== 1. ATTENDANCE AUDIT ====================

  @Test
  fun att_01_preventsDuplicateStudentSessionRecordAndDoesNotChangeMetricsOnFailure() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { !it.isArchived }
    val student = seedActiveStudents(s, section.id, section.gradeLevelId, 1, "dup").first()
    val dateIso = "2026-12-22"

    val firstRes = s.attendanceRepo.recordAttendance(
      s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, student.id, dateIso, AttendanceStatus.PRESENT, "أول تسجيل",
    )
    assertTrue(firstRes is LocalRepositoryResult.Success)
    val afterFirst = (s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val statsAfterFirst = GradeCalculator.computeAttendanceStats(afterFirst.filter { it.sectionId == section.id && it.attendanceDateIso == dateIso })
    assertEquals(1, statsAfterFirst.totalRecords)
    assertEquals(1, statsAfterFirst.presentCount)

    // Attempt duplicate for same student & same date with different status
    val dupRes = s.attendanceRepo.recordAttendance(
      s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, student.id, dateIso, AttendanceStatus.ABSENT, "تكرار",
    )
    assertTrue(dupRes is LocalRepositoryResult.ValidationError)

    val afterDup = (s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val sessionAfterDup = afterDup.filter { it.sectionId == section.id && it.attendanceDateIso == dateIso }
    val statsAfterDup = GradeCalculator.computeAttendanceStats(sessionAfterDup)
    assertEquals(1, statsAfterDup.totalRecords)
    assertEquals(1, statsAfterDup.presentCount)
    assertEquals(0, statsAfterDup.absentCount)
  }

  @Test
  fun att_02_metricsUpdateOnlyAfterSuccessfulSaveAndStayUnchangedOnInvalidOrDeniedWrite() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val adminStaffId = s.profileByRole.getValue(SchoolRole.ADMIN_STAFF)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { !it.isArchived }
    val student = seedActiveStudents(s, section.id, section.gradeLevelId, 1, "metric").first()
    val countBefore = s.db.attendanceDao().countAttendanceRecords(s.schoolId)

    // Invalid date fails -> count unchanged
    val invalidRes = s.attendanceRepo.recordAttendance(
      s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, student.id, "2026-02-29", AttendanceStatus.PRESENT,
    )
    assertTrue(invalidRes is LocalRepositoryResult.ValidationError)
    assertEquals(countBefore, s.db.attendanceDao().countAttendanceRecords(s.schoolId))

    // Unauthorized role fails -> count unchanged
    val deniedRes = s.attendanceRepo.recordAttendance(
      s.schoolId, SchoolRole.ADMIN_STAFF, adminStaffId, section.id, student.id, "2026-12-23", AttendanceStatus.ABSENT,
    )
    assertTrue(deniedRes is LocalRepositoryResult.Denied)
    assertEquals(countBefore, s.db.attendanceDao().countAttendanceRecords(s.schoolId))

    // Valid write succeeds -> count increases by exactly 1
    val okRes = s.attendanceRepo.recordAttendance(
      s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, student.id, "2026-12-23", AttendanceStatus.LATE,
    )
    assertTrue(okRes is LocalRepositoryResult.Success)
    assertEquals(countBefore + 1, s.db.attendanceDao().countAttendanceRecords(s.schoolId))
  }

  @Test
  fun att_03_fastEntryScaleWith35StudentsProducesExactSessionCountsAndRate() = runBlocking {
    val s = createSeededStack()
    val teacherId = s.profileByRole.getValue(SchoolRole.TEACHER)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { it.id == "sec_demo_i1_a" }
    val students35 = seedActiveStudents(s, section.id, section.gradeLevelId, 35, "scale35")
    val sessionDate = "2026-12-24"

    // 25 PRESENT, 5 LATE, 3 ABSENT, 2 EXCUSED = 35 total
    students35.forEachIndexed { idx, std ->
      val status = when {
        idx < 25 -> AttendanceStatus.PRESENT
        idx < 30 -> AttendanceStatus.LATE
        idx < 33 -> AttendanceStatus.ABSENT
        else -> AttendanceStatus.EXCUSED
      }
      val res = s.attendanceRepo.recordAttendance(
        s.schoolId, SchoolRole.TEACHER, teacherId, section.id, std.id, sessionDate, status,
      )
      assertTrue("Failed for index $idx: $res", res is LocalRepositoryResult.Success)
    }

    val allRecords = (s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.TEACHER, teacherId).first() as LocalRepositoryResult.Success).data
    val sessionRecords = allRecords.filter { it.sectionId == section.id && it.attendanceDateIso == sessionDate }
    val stats = GradeCalculator.computeAttendanceStats(sessionRecords)
    assertEquals(35, stats.totalRecords)
    assertEquals(25, stats.presentCount)
    assertEquals(5, stats.lateCount)
    assertEquals(3, stats.absentCount)
    assertEquals(2, stats.excusedCount)
    // (25 + 5) / 35 = 85.7%
    assertEquals(85.7, stats.attendanceRatePercent, 0.01)
    assertEquals(8.6, stats.absenceRatePercent, 0.01)
  }

  @Test
  fun att_04_filterAndDateChangesNeverLoseSavedAttendanceRecords() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { !it.isArchived }
    val students = seedActiveStudents(s, section.id, section.gradeLevelId, 3, "flt")

    assertTrue(s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, students[0].id, "2026-12-20", AttendanceStatus.PRESENT) is LocalRepositoryResult.Success)
    assertTrue(s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, students[1].id, "2026-12-21", AttendanceStatus.ABSENT) is LocalRepositoryResult.Success)
    assertTrue(s.attendanceRepo.recordAttendance(s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, students[2].id, "2026-12-21", AttendanceStatus.LATE) is LocalRepositoryResult.Success)

    val observed = (s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val baseState = AttendanceUiState(isLoading = false, records = observed, sectionFilterId = section.id)

    val filteredByDate = baseState.copy(dateFilterIso = "2026-12-21").filteredRecords
    assertEquals(2, filteredByDate.size)

    val filteredByStatus = baseState.copy(dateFilterIso = "2026-12-21", statusFilter = AttendanceStatus.ABSENT).filteredRecords
    assertEquals(1, filteredByStatus.size)

    val filteredBySearch = baseState.copy(searchQuery = "غير موجود إطلاقاً").filteredRecords
    assertTrue(filteredBySearch.isEmpty())

    // Clearing filters restores all 3 newly saved records untouched
    val restored = baseState.copy(dateFilterIso = "", statusFilter = null, searchQuery = "").filteredRecords
      .filter { it.studentId in students.map { st -> st.id }.toSet() }
    assertEquals(3, restored.size)
  }

  @Test
  fun att_05_repositoryEnforcesRbacIsolationForAllSixRoles() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { !it.isArchived }
    val student = seedActiveStudents(s, section.id, section.gradeLevelId, 1, "rbac").first()
    val recId = (s.attendanceRepo.recordAttendance(
      s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, student.id, "2026-12-25", AttendanceStatus.PRESENT,
    ) as LocalRepositoryResult.Success).data

    // VIEW denied for ACCOUNTANT and TECH_ADMIN
    assertTrue(s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.ACCOUNTANT).first() is LocalRepositoryResult.Denied)
    assertTrue(s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.TECH_ADMIN).first() is LocalRepositoryResult.Denied)

    // CREATE/UPDATE denied for ADMIN_STAFF, ACCOUNTANT, TECH_ADMIN
    listOf(SchoolRole.ADMIN_STAFF, SchoolRole.ACCOUNTANT, SchoolRole.TECH_ADMIN).forEach { role ->
      val actorId = s.profileByRole.getValue(role)
      assertTrue(
        s.attendanceRepo.recordAttendance(s.schoolId, role, actorId, section.id, student.id, "2026-12-26", AttendanceStatus.PRESENT) is LocalRepositoryResult.Denied,
      )
      assertTrue(
        s.attendanceRepo.updateAttendanceRecord(s.schoolId, role, actorId, recId, AttendanceStatus.ABSENT, "غير مصرح") is LocalRepositoryResult.Denied,
      )
    }

    // DELETE denied for everyone except PRINCIPAL
    listOf(SchoolRole.VICE_PRINCIPAL, SchoolRole.TEACHER, SchoolRole.ADMIN_STAFF, SchoolRole.ACCOUNTANT, SchoolRole.TECH_ADMIN).forEach { role ->
      val actorId = s.profileByRole.getValue(role)
      assertTrue(
        s.attendanceRepo.deleteAttendanceRecord(s.schoolId, role, actorId, recId) is LocalRepositoryResult.Denied,
      )
    }

    // Original record remains intact
    val saved = s.db.attendanceDao().getRecordById(s.schoolId, recId)
    assertNotNull(saved)
    assertEquals(AttendanceStatus.PRESENT.name, saved?.status)
  }

  @Test
  fun att_06_concurrentDuplicateWritesProduceExactlyOneRecordAndSafeUniqueWrites() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { !it.isArchived }
    val raceStudent = seedActiveStudents(s, section.id, section.gradeLevelId, 1, "race").first()
    val uniqueStudents = seedActiveStudents(s, section.id, section.gradeLevelId, 15, "cuniq")

    val duplicateRaceResults = (1..8).map {
      async(Dispatchers.IO) {
        s.attendanceRepo.recordAttendance(
          s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, raceStudent.id, "2026-12-27", AttendanceStatus.PRESENT,
        )
      }
    }.awaitAll()

    assertEquals(1, duplicateRaceResults.count { it is LocalRepositoryResult.Success })
    assertEquals(7, duplicateRaceResults.count { it is LocalRepositoryResult.ValidationError })

    val uniqueRaceResults = uniqueStudents.map { std ->
      async(Dispatchers.IO) {
        s.attendanceRepo.recordAttendance(
          s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, std.id, "2026-12-27", AttendanceStatus.PRESENT,
        )
      }
    }.awaitAll()
    assertEquals(15, uniqueRaceResults.count { it is LocalRepositoryResult.Success })
  }

  // ==================== 2. GRADES & EXAMS AUDIT ====================

  @Test
  fun grd_01_repositoryRejectsNegativeNanInfinityAndScoresAboveMaxScore() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { !it.isArchived }
    val subject = s.db.schoolStructureDao().observeSubjects(s.schoolId).first().first { !it.isArchived }
    val student = seedActiveStudents(s, section.id, section.gradeLevelId, 1, "gval").first()

    val examId = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, subject.id,
      "امتحان تدقيق الدرجات", ExamType.MONTHLY, "2026-12-22", 100.0, 50.0,
    ) as LocalRepositoryResult.Success).data

    val badScores = listOf(-0.1, -50.0, 100.01, 150.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
    badScores.forEach { bad ->
      val res = s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.PRINCIPAL, principalId, examId, student.id, bad,
      )
      assertTrue("Score $bad must be rejected, got $res", res is LocalRepositoryResult.ValidationError)
    }
    assertEquals(0, s.db.gradesExamsDao().countGradesForExam(s.schoolId, examId))
  }

  @Test
  fun grd_02_multiGradeSequenceIntegrityKeepsValidGradesWhenOneScoreFails() = runBlocking {
    val s = createSeededStack()
    val teacherId = s.profileByRole.getValue(SchoolRole.TEACHER)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { it.id == "sec_demo_i1_a" }
    val subject = s.db.schoolStructureDao().observeSubjects(s.schoolId).first().first { it.id == "subj_demo_math" }
    val students = seedActiveStudents(s, section.id, section.gradeLevelId, 3, "gseq")

    val examId = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.TEACHER, teacherId, section.id, subject.id,
      "امتحان سلسلة درجات", ExamType.DAILY_QUIZ, "2026-12-22", 20.0, 10.0,
    ) as LocalRepositoryResult.Success).data

    val r1 = s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacherId, examId, students[0].id, 18.0)
    val r2 = s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacherId, examId, students[1].id, 25.0) // invalid > 20
    val r3 = s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacherId, examId, students[2].id, 14.0)

    assertTrue(r1 is LocalRepositoryResult.Success)
    assertTrue(r2 is LocalRepositoryResult.ValidationError)
    assertTrue(r3 is LocalRepositoryResult.Success)

    val savedGrades = s.db.gradesExamsDao().observeGradesForExam(s.schoolId, examId).first()
    assertEquals(2, savedGrades.size)
    assertEquals(setOf(students[0].id, students[2].id), savedGrades.map { it.studentId }.toSet())
    assertEquals(GradeWorkflowStatus.DRAFT.name, s.db.gradesExamsDao().getExamById(s.schoolId, examId)?.workflowStatus)
  }

  @Test
  fun grd_03_lockApproveAndReopenWorkflowIsAtomicAndBlocksLockedEdits() = runBlocking {
    val s = createSeededStack()
    val teacherId = s.profileByRole.getValue(SchoolRole.TEACHER)
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { it.id == "sec_demo_i1_a" }
    val subject = s.db.schoolStructureDao().observeSubjects(s.schoolId).first().first { it.id == "subj_demo_math" }
    val student = seedActiveStudents(s, section.id, section.gradeLevelId, 1, "glock").first()

    val examId = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.TEACHER, teacherId, section.id, subject.id,
      "امتحان قفل واعتماد", ExamType.MID_TERM, "2026-12-23", 100.0, 50.0,
    ) as LocalRepositoryResult.Success).data

    // Cannot submit or approve empty exam
    assertTrue(s.gradesRepo.submitExamForReview(s.schoolId, SchoolRole.TEACHER, teacherId, examId) is LocalRepositoryResult.ValidationError)
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacherId, examId, student.id, 88.0) is LocalRepositoryResult.Success)
    // Cannot approve directly from DRAFT
    assertTrue(s.gradesRepo.approveAndLockExam(s.schoolId, SchoolRole.PRINCIPAL, principalId, examId) is LocalRepositoryResult.ValidationError)

    assertTrue(s.gradesRepo.submitExamForReview(s.schoolId, SchoolRole.TEACHER, teacherId, examId) is LocalRepositoryResult.Success)
    assertTrue(s.gradesRepo.approveAndLockExam(s.schoolId, SchoolRole.PRINCIPAL, principalId, examId) is LocalRepositoryResult.Success)

    val lockedExam = s.db.gradesExamsDao().getExamById(s.schoolId, examId)!!
    val lockedGrade = s.db.gradesExamsDao().getGradeByExamAndStudent(s.schoolId, examId, student.id)!!
    assertEquals(GradeWorkflowStatus.APPROVED_LOCKED.name, lockedExam.workflowStatus)
    assertTrue(lockedGrade.isLocked)

    // Locked edits rejected even by PRINCIPAL
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.PRINCIPAL, principalId, examId, student.id, 95.0) is LocalRepositoryResult.ValidationError,
    )
    // Short reason rejected
    assertTrue(s.gradesRepo.reopenLockedExam(s.schoolId, SchoolRole.PRINCIPAL, principalId, examId, "خطأ") is LocalRepositoryResult.ValidationError)

    // Valid reason atomically unlocks exam & grades
    assertTrue(s.gradesRepo.reopenLockedExam(s.schoolId, SchoolRole.PRINCIPAL, principalId, examId, "تصحيح خطأ رصد موثق") is LocalRepositoryResult.Success)
    assertEquals(GradeWorkflowStatus.UNDER_REVIEW.name, s.db.gradesExamsDao().getExamById(s.schoolId, examId)?.workflowStatus)
    assertFalse(s.db.gradesExamsDao().getGradeByExamAndStudent(s.schoolId, examId, student.id)!!.isLocked)
  }

  @Test
  fun grd_04_deleteExamWithLinkedGradesIsBlockedWithClearArabicCountMessage() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { !it.isArchived }
    val subject = s.db.schoolStructureDao().observeSubjects(s.schoolId).first().first { !it.isArchived }
    val students = seedActiveStudents(s, section.id, section.gradeLevelId, 2, "gdel")

    val examId = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, subject.id,
      "امتحان محمي من الحذف", ExamType.MONTHLY, "2026-12-23", 100.0, 50.0,
    ) as LocalRepositoryResult.Success).data
    students.forEach {
      assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.PRINCIPAL, principalId, examId, it.id, 75.0) is LocalRepositoryResult.Success)
    }

    val delRes = s.gradesRepo.deleteExam(s.schoolId, SchoolRole.PRINCIPAL, principalId, examId)
    assertTrue(delRes is LocalRepositoryResult.ValidationError)
    val msg = (delRes as LocalRepositoryResult.ValidationError).messageAr
    assertTrue("Expected count '2' in message: $msg", msg.contains("2") && msg.contains("درجة مرتبطة"))
    assertNotNull(s.db.gradesExamsDao().getExamById(s.schoolId, examId))
  }

  @Test
  fun grd_05_unauthorizedRolesBlockedFromApprovingReturningOrReopeningDirectlyInRepo() = runBlocking {
    val s = createSeededStack()
    val teacherId = s.profileByRole.getValue(SchoolRole.TEACHER)
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { it.id == "sec_demo_i1_a" }
    val subject = s.db.schoolStructureDao().observeSubjects(s.schoolId).first().first { it.id == "subj_demo_math" }
    val student = seedActiveStudents(s, section.id, section.gradeLevelId, 1, "grbac").first()

    val examId = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.TEACHER, teacherId, section.id, subject.id,
      "امتحان عزل اعتماد الدرجات", ExamType.FINAL, "2026-12-28", 100.0, 50.0,
    ) as LocalRepositoryResult.Success).data
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.TEACHER, teacherId, examId, student.id, 90.0) is LocalRepositoryResult.Success)
    assertTrue(s.gradesRepo.submitExamForReview(s.schoolId, SchoolRole.TEACHER, teacherId, examId) is LocalRepositoryResult.Success)

    listOf(SchoolRole.TEACHER, SchoolRole.ADMIN_STAFF, SchoolRole.ACCOUNTANT, SchoolRole.TECH_ADMIN).forEach { role ->
      val actorId = s.profileByRole.getValue(role)
      assertTrue(s.gradesRepo.approveAndLockExam(s.schoolId, role, actorId, examId) is LocalRepositoryResult.Denied)
      assertTrue(s.gradesRepo.returnExamToDraft(s.schoolId, role, actorId, examId, "محاولة غير مصرح بها") is LocalRepositoryResult.Denied)
    }

    // Principal locks exam; unauthorized roles still denied reopening
    assertTrue(s.gradesRepo.approveAndLockExam(s.schoolId, SchoolRole.PRINCIPAL, principalId, examId) is LocalRepositoryResult.Success)
    listOf(SchoolRole.TEACHER, SchoolRole.ADMIN_STAFF, SchoolRole.ACCOUNTANT, SchoolRole.TECH_ADMIN).forEach { role ->
      val actorId = s.profileByRole.getValue(role)
      assertTrue(s.gradesRepo.reopenLockedExam(s.schoolId, role, actorId, examId, "محاولة إعادة فتح غير مصرح بها") is LocalRepositoryResult.Denied)
    }
    assertEquals(GradeWorkflowStatus.APPROVED_LOCKED.name, s.db.gradesExamsDao().getExamById(s.schoolId, examId)?.workflowStatus)
  }

  @Test
  fun grd_06_databaseForeignKeyRestrictPreventsRawExamDeletionWithLinkedGrades() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { !it.isArchived }
    val subject = s.db.schoolStructureDao().observeSubjects(s.schoolId).first().first { !it.isArchived }
    val student = seedActiveStudents(s, section.id, section.gradeLevelId, 1, "gfk").first()

    val examId = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, subject.id,
      "امتحان حماية FK", ExamType.DAILY_QUIZ, "2026-12-28", 10.0, 5.0,
    ) as LocalRepositoryResult.Success).data
    assertTrue(s.gradesRepo.recordOrUpdateStudentGrade(s.schoolId, SchoolRole.PRINCIPAL, principalId, examId, student.id, 8.0) is LocalRepositoryResult.Success)

    var fkBlocked = false
    try {
      s.db.gradesExamsDao().deleteExam(s.schoolId, examId)
    } catch (_: SQLiteConstraintException) {
      fkBlocked = true
    }
    assertTrue("DB FOREIGN KEY ON DELETE RESTRICT must block raw exam deletion", fkBlocked)
  }

  // ==================== 3. CALENDAR & TASKS AUDIT ====================

  @Test
  fun cal_01_eventsAndVisibleItemsAreStrictlyOrderedByDateTimeAndTitle() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)

    val inputs = listOf(
      CalendarEventInput(s.yearId, title = "ج - حدث متأخر", eventType = CalendarEventType.SCHOOL_EVENT, startDateIso = "2026-12-29", endDateIso = "2026-12-29", isAllDay = false, startTimeHm = "10:00", endTimeHm = "11:00"),
      CalendarEventInput(s.yearId, title = "ب - اجتماع صباحي", eventType = CalendarEventType.MEETING, startDateIso = "2026-12-22", endDateIso = "2026-12-22", isAllDay = false, startTimeHm = "08:30", endTimeHm = "09:30"),
      CalendarEventInput(s.yearId, title = "أ - اجتماع مبكر", eventType = CalendarEventType.MEETING, startDateIso = "2026-12-22", endDateIso = "2026-12-22", isAllDay = false, startTimeHm = "08:00", endTimeHm = "08:30"),
    )
    inputs.forEach {
      assertTrue(s.calendarRepo.createEvent(s.schoolId, SchoolRole.PRINCIPAL, principalId, it) is LocalRepositoryResult.Success)
    }
    val events = (s.calendarRepo.observeEvents(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val uiState = CalendarTasksUiState(
      isLoading = false,
      anchorDateIso = "2026-12-22",
      todayIso = fixedTodayIso,
      viewMode = CalendarViewMode.MONTH,
      events = events.filter { it.title.startsWith("أ -") || it.title.startsWith("ب -") || it.title.startsWith("ج -") },
      showLinkedExams = false,
    )
    assertEquals(
      listOf("أ - اجتماع مبكر", "ب - اجتماع صباحي", "ج - حدث متأخر"),
      uiState.visibleCalendarItems.map { it.title },
    )
  }

  @Test
  fun cal_02_overdueTaskCalculationUsesStrictLocalDateBoundary() = runBlocking {
    val base = SchoolTaskModel(
      id = "t", schoolId = "s", academicYearId = "y", academicYearLabel = "2026-2027",
      title = "مهمة", description = "", assigneeProfileId = "p", assigneeName = "مدير",
      assigneeRole = SchoolRole.PRINCIPAL, createdDateIso = "2026-12-01", dueDateIso = "2026-12-20",
      dueTimeHm = null, priority = TaskPriority.MEDIUM, status = TaskStatus.NEW,
      reminderMinutesBefore = 60, reminderDismissed = false, isArchived = false,
      completedAtEpochMs = null, createdByProfileId = "p", createdByRole = SchoolRole.PRINCIPAL,
      isDemoData = false, createdAtEpochMs = fixedNowEpochMs, updatedAtEpochMs = fixedNowEpochMs,
    )
    assertTrue(base.copy(dueDateIso = "2026-12-20").isOverdue("2026-12-21"))
    assertFalse(base.copy(dueDateIso = "2026-12-21").isOverdue("2026-12-21"))
    assertFalse(base.copy(dueDateIso = "2026-12-22").isOverdue("2026-12-21"))
    assertFalse(base.copy(dueDateIso = "2026-12-20", status = TaskStatus.COMPLETED).isOverdue("2026-12-21"))
    assertFalse(base.copy(dueDateIso = "2026-12-20", status = TaskStatus.CANCELLED).isOverdue("2026-12-21"))
    assertFalse(base.copy(dueDateIso = "2026-12-20", isArchived = true).isOverdue("2026-12-21"))
  }

  @Test
  fun cal_03_archivedAndCancelledTasksExcludedFromEligibleCompletionWhileDocumentingSummaryStatsBehavior() {
    fun task(id: String, status: TaskStatus, archived: Boolean, due: String = "2026-12-25") = SchoolTaskModel(
      id = id, schoolId = "s", academicYearId = "y", academicYearLabel = "2026-2027",
      title = id, description = "", assigneeProfileId = "p", assigneeName = "مدير",
      assigneeRole = SchoolRole.PRINCIPAL, createdDateIso = "2026-12-01", dueDateIso = due,
      dueTimeHm = null, priority = TaskPriority.MEDIUM, status = status,
      reminderMinutesBefore = 60, reminderDismissed = false, isArchived = archived,
      completedAtEpochMs = if (status == TaskStatus.COMPLETED) fixedNowEpochMs else null,
      createdByProfileId = "p", createdByRole = SchoolRole.PRINCIPAL,
      isDemoData = false, createdAtEpochMs = fixedNowEpochMs, updatedAtEpochMs = fixedNowEpochMs,
    )

    val list = listOf(
      task("t1", TaskStatus.NEW, archived = false, due = "2026-12-19"),
      task("t2", TaskStatus.COMPLETED, archived = false),
      task("t3", TaskStatus.COMPLETED, archived = true),
      task("t4", TaskStatus.CANCELLED, archived = false),
      task("t5", TaskStatus.NEW, archived = true, due = "2026-12-19"),
    )

    // Eligible formula used in CalendarTasksScreen TaskStatsCard ProgressRing (Rev.2 / P1.5.1)
    val eligible = list.count { !it.isArchived && it.status in setOf(TaskStatus.NEW, TaskStatus.IN_PROGRESS, TaskStatus.COMPLETED) }
    val completedEligible = list.count { !it.isArchived && it.status == TaskStatus.COMPLETED }
    assertEquals(2, eligible) // t1, t2 only
    assertEquals(1, completedEligible) // t2 only

    // Actual TaskSummaryStats.compute behavior (audited finding: completedCount & cancelledCount include archived!)
    val stats = TaskSummaryStats.compute(list, fixedTodayIso)
    assertEquals(5, stats.totalCount)
    assertEquals(1, stats.newCount) // excludes archived t5
    assertEquals(1, stats.overdueCount) // excludes archived t5
    assertEquals(2, stats.completedCount) // INCLUDES archived t3! (documented audit finding)
    assertEquals(1, stats.cancelledCount)
  }

  @Test
  fun cal_04_documentsActualDuplicateBehaviorForEventsAndTasksWithoutUniqueConstraint() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)

    val evtInput = CalendarEventInput(
      academicYearId = s.yearId,
      title = "اجتماع مكرر تدقيقي",
      eventType = CalendarEventType.MEETING,
      startDateIso = "2026-12-26",
      endDateIso = "2026-12-26",
    )
    val e1 = s.calendarRepo.createEvent(s.schoolId, SchoolRole.PRINCIPAL, principalId, evtInput)
    val e2 = s.calendarRepo.createEvent(s.schoolId, SchoolRole.PRINCIPAL, principalId, evtInput)
    assertTrue(e1 is LocalRepositoryResult.Success && e2 is LocalRepositoryResult.Success)
    val matchedEvents = (s.calendarRepo.observeEvents(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success)
      .data.filter { it.title == "اجتماع مكرر تدقيقي" }
    // Finding: neither DB schema nor CalendarRepository blocks identical event creation directly
    assertEquals(2, matchedEvents.size)

    val taskInput = SchoolTaskInput(
      academicYearId = s.yearId,
      title = "مهمة مكررة تدقيقية",
      assigneeProfileId = principalId,
      createdDateIso = fixedTodayIso,
      dueDateIso = "2026-12-26",
    )
    val t1 = s.taskRepo.createTask(s.schoolId, SchoolRole.PRINCIPAL, principalId, taskInput)
    val t2 = s.taskRepo.createTask(s.schoolId, SchoolRole.PRINCIPAL, principalId, taskInput)
    assertTrue(t1 is LocalRepositoryResult.Success && t2 is LocalRepositoryResult.Success)
    val matchedTasks = (s.taskRepo.observeTasks(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success)
      .data.filter { it.title == "مهمة مكررة تدقيقية" }
    // Finding: neither DB schema nor SchoolTaskRepository blocks identical task creation directly
    assertEquals(2, matchedTasks.size)
  }

  @Test
  fun cal_05_deletingCalendarEventNeverDeletesOrModifiesLinkedExams() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val examsBefore = s.db.gradesExamsDao().countExams(s.schoolId)
    assertTrue(examsBefore > 0)

    val evtId = (s.calendarRepo.createEvent(
      s.schoolId, SchoolRole.PRINCIPAL, principalId,
      CalendarEventInput(s.yearId, title = "موعد امتحان توضيحي", eventType = CalendarEventType.EXAM_DEADLINE, startDateIso = "2026-12-24", endDateIso = "2026-12-24"),
    ) as LocalRepositoryResult.Success).data

    assertTrue(s.calendarRepo.deleteEvent(s.schoolId, SchoolRole.PRINCIPAL, principalId, evtId) is LocalRepositoryResult.Success)
    assertEquals(examsBefore, s.db.gradesExamsDao().countExams(s.schoolId))
  }

  @Test
  fun cal_06_localRemindersRespect7DayHorizonAndExcludeArchivedCompletedCancelledDismissed() {
    fun evt(id: String, date: String, status: CalendarEventStatus = CalendarEventStatus.ACTIVE, dismissed: Boolean = false) =
      com.iraqischool.platform.local.model.CalendarEventModel(
        id = id, schoolId = "s", academicYearId = "y", academicYearLabel = "2026-2027",
        gradeLevelId = null, gradeLevelName = null, sectionId = null, sectionName = null,
        title = id, description = "", eventType = CalendarEventType.SCHOOL_EVENT, location = "",
        startDateIso = date, endDateIso = date, startTimeHm = "09:00", endTimeHm = "10:00",
        isAllDay = false, recurrenceRule = RecurrenceRule.NONE, recurrenceEndDateIso = null,
        status = status, reminderMinutesBefore = 60, reminderDismissed = dismissed,
        createdByProfileId = "p", createdByRole = SchoolRole.PRINCIPAL,
        isDemoData = false, createdAtEpochMs = fixedNowEpochMs, updatedAtEpochMs = fixedNowEpochMs,
      )

    fun task(id: String, due: String, status: TaskStatus = TaskStatus.NEW, archived: Boolean = false, dismissed: Boolean = false) =
      SchoolTaskModel(
        id = id, schoolId = "s", academicYearId = "y", academicYearLabel = "2026-2027",
        title = id, description = "", assigneeProfileId = "p", assigneeName = "مدير",
        assigneeRole = SchoolRole.PRINCIPAL, createdDateIso = "2026-12-01", dueDateIso = due,
        dueTimeHm = "10:00", priority = TaskPriority.HIGH, status = status,
        reminderMinutesBefore = 60, reminderDismissed = dismissed, isArchived = archived,
        completedAtEpochMs = null, createdByProfileId = "p", createdByRole = SchoolRole.PRINCIPAL,
        isDemoData = false, createdAtEpochMs = fixedNowEpochMs, updatedAtEpochMs = fixedNowEpochMs,
      )

    val reminders = CalendarDateUtils.computeLocalReminders(
      events = listOf(
        evt("e_today", "2026-12-21"),
        evt("e_day7", "2026-12-28"),
        evt("e_day8_out", "2026-12-29"),
        evt("e_arch", "2026-12-22", status = CalendarEventStatus.ARCHIVED),
        evt("e_dism", "2026-12-22", dismissed = true),
      ),
      tasks = listOf(
        task("t_over", "2026-12-19"),
        task("t_day8_out", "2026-12-29"),
        task("t_done", "2026-12-22", status = TaskStatus.COMPLETED),
        task("t_cancel", "2026-12-22", status = TaskStatus.CANCELLED),
        task("t_arch", "2026-12-22", archived = true),
        task("t_dism", "2026-12-22", dismissed = true),
      ),
      todayIso = "2026-12-21",
      windowDaysAhead = 7L,
    )

    assertEquals(listOf("t_over", "e_today", "e_day7"), reminders.map { it.sourceId })
    assertEquals(ReminderUrgency.OVERDUE, reminders[0].urgency)
    assertEquals(ReminderUrgency.TODAY, reminders[1].urgency)
    assertEquals(ReminderUrgency.UPCOMING, reminders[2].urgency)
  }

  // ==================== 4. DATE & LOCALE AUDIT ====================

  @Test
  fun date_01_lastDayOfMonthHandlesLeapAndNonLeapFebruaryAnd30Or31DayMonths() {
    listOf(Locale.forLanguageTag("ar-IQ"), Locale.US).forEach { locale ->
      withLocale(locale) {
        assertEquals(29, CalendarDateUtils.daysInMonth(2024, 2))
        assertEquals(28, CalendarDateUtils.daysInMonth(2026, 2))
        assertEquals(30, CalendarDateUtils.daysInMonth(2026, 4))
        assertEquals(31, CalendarDateUtils.daysInMonth(2026, 12))
        assertTrue(LocalDateValidator.isValidIsoDate("2024-02-29"))
        assertFalse(LocalDateValidator.isValidIsoDate("2026-02-29"))
        assertTrue(LocalDateValidator.isValidIsoDate("2026-04-30"))
        assertFalse(LocalDateValidator.isValidIsoDate("2026-04-31"))
      }
    }
  }

  @Test
  fun date_02_monthAndYearRolloversHandleJan31AndDec31AcrossLocales() {
    listOf(Locale.forLanguageTag("ar-IQ"), Locale.US).forEach { locale ->
      withLocale(locale) {
        assertEquals("2026-02-28", CalendarDateUtils.addMonths("2026-01-31", 1))
        assertEquals("2024-02-29", CalendarDateUtils.addMonths("2024-01-31", 1))
        assertEquals("2027-01-01", CalendarDateUtils.addDays("2026-12-31", 1))
        assertEquals("2026-12-31", CalendarDateUtils.addDays("2027-01-01", -1))
        assertEquals("2027-01-15", CalendarDateUtils.addMonths("2026-12-15", 1))
        assertEquals("2026-12-15", CalendarDateUtils.addMonths("2027-01-15", -1))
      }
    }
  }

  @Test
  fun date_03_invalidDatesAndArabicIndicDigitsAreRejectedUnderArIqAndUsLocales() {
    val invalidDates = listOf(
      "2026-02-29",
      "2026-13-01",
      "2026-00-10",
      "2026-04-31",
      "٢٠٢٦-١٢-٢١",
      "2026/12/21",
      "21-12-2026",
      "",
      "not-a-date",
    )
    listOf(Locale.forLanguageTag("ar-IQ"), Locale.US).forEach { locale ->
      withLocale(locale) {
        invalidDates.forEach { bad ->
          assertFalse("LocalDateValidator must reject '$bad' under $locale", LocalDateValidator.isValidIsoDate(bad))
          assertNull("CalendarDateUtils must reject '$bad' under $locale", CalendarDateUtils.parseIsoDateOrNull(bad))
        }
      }
    }
  }

  @Test
  fun date_04_storedAndDisplayedIsoDatesMatchByteForByteWithAsciiDigitsAcrossLocales() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val section = s.db.schoolStructureDao().observeSections(s.schoolId).first().first { !it.isArchived }
    val student = seedActiveStudents(s, section.id, section.gradeLevelId, 1, "iso").first()
    val storedTarget = "2026-12-31"

    listOf(Locale.forLanguageTag("ar-IQ"), Locale.US).forEach { locale ->
      withLocale(locale) {
        val formatted = CalendarDateUtils.formatIsoDate(2026, 12, 31)
        assertTrue("Expected ASCII ISO under $locale: $formatted", asciiIsoRegex.matches(formatted))
        assertEquals(storedTarget, formatted)

        val dayTitle = CalendarDateUtils.dayTitleAr(storedTarget)
        assertTrue("Day title must embed exact ASCII ISO date under $locale: $dayTitle", dayTitle.endsWith(storedTarget))
      }
    }

    withLocale(Locale.forLanguageTag("ar-IQ")) {
      val attId = (s.attendanceRepo.recordAttendance(
        s.schoolId, SchoolRole.PRINCIPAL, principalId, section.id, student.id, storedTarget, AttendanceStatus.PRESENT,
      ) as LocalRepositoryResult.Success).data
      val rawDbDate = s.db.attendanceDao().getRecordById(s.schoolId, attId)!!.attendanceDateIso
      val uiDate = (s.attendanceRepo.observeAttendanceRecords(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success)
        .data.first { it.id == attId }.attendanceDateIso
      assertEquals(storedTarget, rawDbDate)
      assertEquals(rawDbDate, uiDate)
      assertTrue(asciiIsoRegex.matches(uiDate))
    }
  }
}
