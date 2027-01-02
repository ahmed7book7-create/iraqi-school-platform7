package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.data.repository.AnalyticsDataQualityRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.seed.DemoSeedDates
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.academicprofile.EnrollmentRecordStatus
import com.iraqischool.platform.local.security.TeacherScopeResolver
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PromotionalPhaseBCompletenessTest {

  private var db: LocalSchoolDatabase? = null

  private suspend fun createFullSeededDb(fixedNowMs: Long = FIXED_NOW_MS): Pair<LocalSchoolDatabase, String> {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val schoolId = IraqiDemoSchoolSeeder(localDb.localSchoolDao(), { fixedNowMs }).ensureSeeded().schoolId
    assertTrue(P22AcademicDemoSeeder(localDb.p22SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))
    assertTrue(P32TeacherLinksDemoSeeder(localDb, { fixedNowMs }).ensureSeeded(schoolId).completed)
    assertTrue(P23AcademicRecordsDemoSeeder(localDb.p23SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))
    assertTrue(P24CalendarTasksDemoSeeder(localDb.p24SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))
    assertTrue(P25DemoSeeder(localDb.p25SeedDao(), { fixedNowMs }).ensureSeeded(schoolId, SchoolType.PRIVATE))
    assertTrue(P26DemoSeeder(localDb.p26SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))
    return localDb to schoolId
  }

  @After
  fun tearDown() {
    db?.close()
    db = null
  }

  @Test
  fun `primary stage has all 6 Iraqi grades in order alongside intermediate and preparatory`() = runBlocking {
    val (localDb, schoolId) = createFullSeededDb()
    val grades = localDb.schoolStructureDao().observeGradeLevels(schoolId).first().sortedBy { it.sortOrder }

    assertEquals(8, grades.size)
    assertEquals(
      listOf(
        "الأول الابتدائي",
        "الثاني الابتدائي",
        "الثالث الابتدائي",
        "الرابع الابتدائي",
        "الخامس الابتدائي",
        "السادس الابتدائي",
        "الأول المتوسط",
        "الرابع العلمي",
      ),
      grades.map { it.nameAr },
    )
    assertEquals(6, grades.count { it.stageType == SchoolStageType.PRIMARY.name })
    assertEquals(1, grades.count { it.stageType == SchoolStageType.INTERMEDIATE.name })
    assertEquals(1, grades.count { it.stageType == SchoolStageType.PREPARATORY.name })
    assertEquals((1..8).toList(), grades.map { it.sortOrder })
  }

  @Test
  fun `all active sections have students while transferred section stays intact for P32`() = runBlocking {
    val (localDb, schoolId) = createFullSeededDb()
    val sections = localDb.schoolStructureDao().observeSections(schoolId).first()
    val students = localDb.studentDao().observeStudents(schoolId).first()

    assertEquals(10, sections.size)
    assertEquals(17, students.size)
    assertEquals(16, students.count { it.enrollmentStatus == StudentEnrollmentStatus.ACTIVE.name })
    assertEquals(1, students.count { it.enrollmentStatus == StudentEnrollmentStatus.TRANSFERRED.name })

    sections.forEach { sec ->
      val secStudents = students.filter { it.sectionId == sec.id }
      if (sec.id == "sec_demo_i1_b") {
        assertEquals(listOf("std_demo_07"), secStudents.map { it.id })
        assertEquals(StudentEnrollmentStatus.TRANSFERRED.name, secStudents.single().enrollmentStatus)
      } else {
        assertTrue(
          "Section ${sec.id} must have at least one active student",
          secStudents.any { it.enrollmentStatus == StudentEnrollmentStatus.ACTIVE.name },
        )
      }
    }
  }

  @Test
  fun `all relational links across enrollments assignments attendance and grades stay consistent`() = runBlocking {
    val (localDb, schoolId) = createFullSeededDb()
    val yearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID
    val gradesById = localDb.schoolStructureDao().observeGradeLevels(schoolId).first().associateBy { it.id }
    val sectionsById = localDb.schoolStructureDao().observeSections(schoolId).first().associateBy { it.id }
    val subjectsById = localDb.schoolStructureDao().observeSubjects(schoolId).first().associateBy { it.id }
    val teachersById = localDb.teacherDao().observeTeachers(schoolId).first().associateBy { it.id }
    val assignments = localDb.teacherDao().observeAssignments(schoolId).first()
    val students = localDb.studentDao().observeStudents(schoolId).first()
    val studentsById = students.associateBy { it.id }
    val enrollments = students.flatMap { localDb.studentEnrollmentDao().observeEnrollmentsForStudent(schoolId, it.id).first() }
    val attendance = localDb.attendanceDao().observeAttendanceRecords(schoolId).first()
    val exams = localDb.gradesExamsDao().observeExams(schoolId).first()
    val examsById = exams.associateBy { it.id }
    val gradeEntries = exams.flatMap { localDb.gradesExamsDao().observeGradesForExam(schoolId, it.id).first() }

    assertEquals(17, enrollments.size)
    enrollments.forEach { enr ->
      val student = requireNotNull(studentsById[enr.studentId])
      assertEquals(student.academicYearId, enr.academicYearId)
      assertEquals(student.gradeLevelId, enr.gradeLevelId)
      assertEquals(student.sectionId, enr.sectionId)
      if (student.enrollmentStatus == StudentEnrollmentStatus.ACTIVE.name) {
        assertEquals(EnrollmentRecordStatus.ACTIVE.name, enr.enrollmentStatus)
        assertTrue(enr.isCurrent)
      } else {
        assertEquals(EnrollmentRecordStatus.TRANSFERRED_OUT.name, enr.enrollmentStatus)
        assertFalse(enr.isCurrent)
      }
    }

    assertEquals(13, assignments.size)
    assignments.forEach { asg ->
      assertEquals(yearId, asg.academicYearId)
      assertNotNull(teachersById[asg.teacherId])
      assertNotNull(sectionsById[asg.sectionId])
      assertNotNull(subjectsById[asg.subjectId])
    }

    attendance.forEach { att ->
      val student = requireNotNull(studentsById[att.studentId])
      assertEquals(student.academicYearId, att.academicYearId)
      assertEquals(student.gradeLevelId, att.gradeLevelId)
      assertEquals(student.sectionId, att.sectionId)
      assertNotNull(gradesById[att.gradeLevelId])
      assertNotNull(sectionsById[att.sectionId])
    }

    gradeEntries.forEach { entry ->
      val exam = requireNotNull(examsById[entry.examId])
      val student = requireNotNull(studentsById[entry.studentId])
      assertEquals(exam.gradeLevelId, student.gradeLevelId)
      assertEquals(exam.sectionId, student.sectionId)
      assertEquals(exam.academicYearId, student.academicYearId)
    }
  }

  @Test
  fun `islamic studies is active across assignments exams grades lesson plans and question bank`() = runBlocking {
    val (localDb, schoolId) = createFullSeededDb()
    val islamicId = "subj_demo_isl"

    val islAssignments = localDb.teacherDao().observeAssignments(schoolId).first().filter { it.subjectId == islamicId }
    assertEquals(3, islAssignments.size)
    assertTrue(islAssignments.all { it.teacherId == "tchr_demo_05" })

    val islExams = localDb.gradesExamsDao().observeExams(schoolId).first().filter { it.subjectId == islamicId }
    assertEquals(2, islExams.size)
    assertTrue(islExams.all { it.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name })

    val islGrades = islExams.flatMap { localDb.gradesExamsDao().observeGradesForExam(schoolId, it.id).first() }
    assertEquals(4, islGrades.size)

    val islPlans = localDb.educationalToolsDao().observeLessonPlans(schoolId).first().filter { it.subjectId == islamicId }
    assertEquals(1, islPlans.size)
    assertEquals("lp_demo_03", islPlans.single().id)

    val islQuestions = localDb.educationalToolsDao().observeQuestions(schoolId).first().filter { it.subjectId == islamicId }
    assertEquals(1, islQuestions.size)
    assertEquals("qb_demo_04", islQuestions.single().id)
  }

  @Test
  fun `attendance spans 10 distinct days across 16 active students with zero transferred entries`() = runBlocking {
    val (localDb, schoolId) = createFullSeededDb()
    val expectedToday = DemoSeedDates.todayIso(FIXED_NOW_MS)
    val yearWindow = DemoSeedDates.currentIraqiAcademicYear(expectedToday)
    val profilesById = localDb.localSchoolDao().observeStaffProfiles(schoolId).first().associateBy { it.id }
    val attendance = localDb.attendanceDao().observeAttendanceRecords(schoolId).first()

    assertEquals(160, attendance.size)
    assertEquals(10, attendance.map { it.attendanceDateIso }.toSet().size)
    assertEquals(16, attendance.map { it.studentId }.toSet().size)
    assertTrue(attendance.none { it.studentId == "std_demo_07" })
    assertEquals(attendance.size, attendance.map { it.studentId to it.attendanceDateIso }.toSet().size)
    attendance.forEach { row ->
      assertTrue(row.attendanceDateIso >= yearWindow.startDateIso && row.attendanceDateIso <= yearWindow.endDateIso)
      val profile = requireNotNull(profilesById[row.recordedByProfileId])
      assertEquals(profile.roleName, row.recordedByRole)
    }
  }

  @Test
  fun `exams and grades mix approved locked review and draft with exact pass fail rollup`() = runBlocking {
    val (localDb, schoolId) = createFullSeededDb()
    val exams = localDb.gradesExamsDao().observeExams(schoolId).first()
    assertEquals(8, exams.size)

    val locked = exams.filter { it.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name }
    val review = exams.filter { it.workflowStatus == GradeWorkflowStatus.UNDER_REVIEW.name }
    val draft = exams.filter { it.workflowStatus == GradeWorkflowStatus.DRAFT.name }
    assertEquals(6, locked.size)
    assertEquals(1, review.size)
    assertEquals(1, draft.size)

    val lockedGrades = locked.flatMap { localDb.gradesExamsDao().observeGradesForExam(schoolId, it.id).first() }
    assertEquals(12, lockedGrades.size)
    assertEquals(10, lockedGrades.count { it.score >= 50.0 })
    assertEquals(2, lockedGrades.count { it.score < 50.0 })
    assertEquals(73.0, lockedGrades.map { it.score }.average(), 0.001)

    val analyticsRepo = AnalyticsDataQualityRepository(
      schoolDao = localDb.localSchoolDao(),
      structureDao = localDb.schoolStructureDao(),
      teacherDao = localDb.teacherDao(),
      studentDao = localDb.studentDao(),
      attendanceDao = localDb.attendanceDao(),
      gradesDao = localDb.gradesExamsDao(),
      calendarDao = localDb.calendarEventDao(),
      taskDao = localDb.schoolTaskDao(),
      financeDao = localDb.financeDao(),
      toolsDao = localDb.educationalToolsDao(),
      officeDao = localDb.digitalOfficeDao(),
      teacherScopeResolver = TeacherScopeResolver(localDb.localSchoolDao(), localDb.teacherDao()),
    )
    val snap = (analyticsRepo.observeHierarchicalAcademicAnalytics(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val gradeRollup = checkNotNull(snap.grades)

    assertEquals(16, snap.activeStudentsCount)
    assertEquals(8, gradeRollup.activeExamsCount)
    assertEquals(6, gradeRollup.approvedLockedExamsCount)
    assertEquals(1, gradeRollup.underReviewExamsCount)
    assertEquals(1, gradeRollup.draftExamsCount)
    // Only the 12 APPROVED_LOCKED grades enter main indicators; review (91, 46) and draft (17.5) are excluded!
    assertEquals(12, gradeRollup.recordedGradesCount)
    assertEquals(10, gradeRollup.passedGradesCount)
    assertEquals(2, gradeRollup.failedGradesCount)
    assertEquals(73.0, checkNotNull(gradeRollup.averagePercentage), 0.01)
    assertEquals(83.33, checkNotNull(gradeRollup.passRatePercent), 0.02)
  }

  @Test
  fun `P32 teacher link boundaries and seed idempotency stay intact`() = runBlocking {
    val (localDb, schoolId) = createFullSeededDb()
    val schoolDao = localDb.localSchoolDao()

    assertNotNull(schoolDao.getTeacherLinkByTeacherId(schoolId, "tchr_demo_01"))
    assertNotNull(schoolDao.getTeacherLinkByTeacherId(schoolId, "tchr_demo_02"))
    listOf("tchr_demo_03", "tchr_demo_04", "tchr_demo_05", "tchr_demo_06").forEach { teacherId ->
      assertNull("Teacher $teacherId must remain unlinked", schoolDao.getTeacherLinkByTeacherId(schoolId, teacherId))
    }

    assertFalse(P22AcademicDemoSeeder(localDb.p22SeedDao(), { FIXED_NOW_MS }).ensureSeeded(schoolId))
    assertFalse(P23AcademicRecordsDemoSeeder(localDb.p23SeedDao(), { FIXED_NOW_MS }).ensureSeeded(schoolId))
    assertFalse(P25DemoSeeder(localDb.p25SeedDao(), { FIXED_NOW_MS }).ensureSeeded(schoolId, SchoolType.PRIVATE))
    assertEquals(2, schoolDao.getSeedMetadata(P22AcademicDemoSeeder.SEED_KEY_P22_V1)?.seedRevision)
    assertEquals(3, schoolDao.getSeedMetadata(P23AcademicRecordsDemoSeeder.SEED_KEY_P23_V1)?.seedRevision)
    assertEquals(4, schoolDao.getSeedMetadata(P25DemoSeeder.SEED_KEY_P25_V1)?.seedRevision)
  }

  companion object {
    // 2027-01-02T12:00:00Z
    private const val FIXED_NOW_MS = 1798891200000L
  }
}
