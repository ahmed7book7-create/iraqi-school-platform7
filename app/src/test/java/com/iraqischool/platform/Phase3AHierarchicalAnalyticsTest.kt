package com.iraqischool.platform

import android.content.Context
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.data.analytics.HierarchicalAcademicAnalyticsCalculator
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalAttendanceRecordEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalGradeLevelEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSectionEntity
import com.iraqischool.platform.local.data.db.LocalStudentEntity
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.db.LocalSubjectEntity
import com.iraqischool.platform.local.data.db.LocalTeacherAssignmentEntity
import com.iraqischool.platform.local.data.db.LocalTeacherEntity
import com.iraqischool.platform.local.data.repository.AnalyticsDataQualityRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeCalculator
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.security.TeacherAssignmentPair
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeBlockReason
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.ui.analytics.HierarchyViewMode
import com.iraqischool.platform.local.ui.analytics.hierarchicalAcademicAnalyticsItems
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
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class Phase3AHierarchicalAnalyticsTest {

  @get:Rule
  val composeRule = createComposeRule()

  private var db: LocalSchoolDatabase? = null

  private fun newSeededDb(): Pair<LocalSchoolDatabase, String> = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val seed = IraqiDemoSchoolSeeder(localDb.localSchoolDao()).ensureSeeded()
    val schoolId = seed.schoolId
    P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(schoolId)
    P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(schoolId)
    P32TeacherLinksDemoSeeder(localDb).ensureSeeded(schoolId)
    localDb to schoolId
  }

  private fun buildRepo(localDb: LocalSchoolDatabase): AnalyticsDataQualityRepository =
    AnalyticsDataQualityRepository(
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

  @After
  fun tearDown() {
    db?.close()
    db = null
  }

  private fun fixtureBase(): FixtureData {
    val y1 = LocalAcademicYearEntity("y1", "s1", "2026-2027", "2026-09-21", "2027-06-15", true, false, 1L)
    val y0 = LocalAcademicYearEntity("y0", "s1", "2025-2026", "2025-09-21", "2026-06-15", false, true, 1L)
    val g1 = LocalGradeLevelEntity("g1", "s1", "الأول الابتدائي", SchoolStageType.PRIMARY.name, 1, false, 1L, 1L)
    val g2 = LocalGradeLevelEntity("g2", "s1", "السادس الابتدائي", SchoolStageType.PRIMARY.name, 2, false, 1L, 1L)
    val sec1A = LocalSectionEntity("sec1a", "s1", "y1", "g1", "أ", 30, "101", false, 1L, 1L)
    val sec1B = LocalSectionEntity("sec1b", "s1", "y1", "g1", "ب", 30, "102", false, 1L, 1L)
    val sec2A = LocalSectionEntity("sec2a", "s1", "y1", "g2", "أ", 30, "201", false, 1L, 1L)
    val secOld = LocalSectionEntity("sec_old", "s1", "y0", "g1", "أ", 30, "101", false, 1L, 1L)
    val math = LocalSubjectEntity("sub_math", "s1", "الرياضيات", "MATH", 5, false, 1L, 1L)
    val arab = LocalSubjectEntity("sub_arab", "s1", "العربية", "ARAB", 5, false, 1L, 1L)
    val t1 = LocalTeacherEntity("t1", "s1", "T1", "أ. زيد", "رياضيات", "", "", "2024-09-01", TeacherEmploymentStatus.ACTIVE.name, false, false, 1L, 1L)
    val t2 = LocalTeacherEntity("t2", "s1", "T2", "أ. سلمى", "عربية", "", "", "2024-09-01", TeacherEmploymentStatus.ACTIVE.name, false, false, 1L, 1L)
    val assignments = listOf(
      LocalTeacherAssignmentEntity("a1", "s1", "y1", "t1", "sec1a", "sub_math", 5, 1L),
      LocalTeacherAssignmentEntity("a2", "s1", "y1", "t2", "sec1b", "sub_arab", 5, 1L),
      LocalTeacherAssignmentEntity("a3", "s1", "y1", "t2", "sec2a", "sub_arab", 5, 1L),
    )
    val students = listOf(
      LocalStudentEntity("st1", "s1", "y1", "g1", "sec1a", "C1", "طالب 1", StudentGender.MALE.name, "2019-01-01", "ولي 1", "", "", StudentEnrollmentStatus.ACTIVE.name, "", false, false, 1L, 1L),
      LocalStudentEntity("st2", "s1", "y1", "g1", "sec1a", "C2", "طالب 2", StudentGender.MALE.name, "2019-01-01", "ولي 2", "", "", StudentEnrollmentStatus.ACTIVE.name, "", false, false, 1L, 1L),
      LocalStudentEntity("st3", "s1", "y1", "g1", "sec1a", "C3", "طالب 3 بدون درجة", StudentGender.FEMALE.name, "2019-01-01", "ولي 3", "", "", StudentEnrollmentStatus.ACTIVE.name, "", false, false, 1L, 1L),
      LocalStudentEntity("st4", "s1", "y1", "g1", "sec1b", "C4", "طالب 4", StudentGender.MALE.name, "2019-01-01", "ولي 4", "", "", StudentEnrollmentStatus.ACTIVE.name, "", false, false, 1L, 1L),
      LocalStudentEntity("st5", "s1", "y1", "g2", "sec2a", "C5", "طالب 5", StudentGender.FEMALE.name, "2014-01-01", "ولي 5", "", "", StudentEnrollmentStatus.ACTIVE.name, "", false, false, 1L, 1L),
      // Historical student in old year y0 (must NEVER mix into y1!)
      LocalStudentEntity("st_old", "s1", "y0", "g1", "sec_old", "C99", "طالب قديم", StudentGender.MALE.name, "2018-01-01", "ولي قديم", "", "", StudentEnrollmentStatus.ACTIVE.name, "", false, false, 1L, 1L),
    )
    val attendance = listOf(
      LocalAttendanceRecordEntity("at1", "s1", "y1", "g1", "sec1a", "st1", "2027-01-01", AttendanceStatus.PRESENT.name, "", "p1", "TEACHER", false, 1L, 1L),
      LocalAttendanceRecordEntity("at2", "s1", "y1", "g1", "sec1a", "st2", "2027-01-01", AttendanceStatus.LATE.name, "", "p1", "TEACHER", false, 1L, 1L),
      LocalAttendanceRecordEntity("at3", "s1", "y1", "g1", "sec1a", "st3", "2027-01-01", AttendanceStatus.ABSENT.name, "", "p1", "TEACHER", false, 1L, 1L),
      LocalAttendanceRecordEntity("at4", "s1", "y1", "g1", "sec1b", "st4", "2027-01-01", AttendanceStatus.EXCUSED.name, "", "p1", "TEACHER", false, 1L, 1L),
      // Old year attendance (must NOT mix into y1!)
      LocalAttendanceRecordEntity("at_old", "s1", "y0", "g1", "sec_old", "st_old", "2026-01-01", AttendanceStatus.ABSENT.name, "", "p1", "TEACHER", false, 1L, 1L),
    )
    val exams = listOf(
      LocalExamEntity("ex_math", "s1", "y1", "g1", "sec1a", "sub_math", "رياضيات", ExamType.MONTHLY.name, "2026-12-10", 100.0, 50.0, GradeWorkflowStatus.APPROVED_LOCKED.name, false, null, null, null, false, 1L, 1L),
      LocalExamEntity("ex_arab_b", "s1", "y1", "g1", "sec1b", "sub_arab", "عربية", ExamType.MONTHLY.name, "2026-12-10", 100.0, 50.0, GradeWorkflowStatus.UNDER_REVIEW.name, false, null, null, null, false, 1L, 1L),
      LocalExamEntity("ex_old", "s1", "y0", "g1", "sec_old", "sub_math", "رياضيات قديم", ExamType.MONTHLY.name, "2026-01-10", 100.0, 50.0, GradeWorkflowStatus.APPROVED_LOCKED.name, false, null, null, null, false, 1L, 1L),
    )
    val grades = listOf(
      // st1 has duplicate grade rows for ex_math: older 40.0 and newer 90.0 -> MUST dedupe to 90.0 ONCE!
      LocalStudentGradeEntity("gr_dup_old", "s1", "ex_math", "st1", 40.0, "", true, "p1", "TEACHER", 10L, 10L),
      LocalStudentGradeEntity("gr_dup_new", "s1", "ex_math", "st1", 90.0, "", true, "p1", "TEACHER", 20L, 20L),
      LocalStudentGradeEntity("gr2", "s1", "ex_math", "st2", 70.0, "", true, "p1", "TEACHER", 15L, 15L),
      // st3 has NO grade -> must NOT be counted as failed!
      LocalStudentGradeEntity("gr3", "s1", "ex_arab_b", "st4", 40.0, "", false, "p2", "TEACHER", 15L, 15L),
      // Old year grade
      LocalStudentGradeEntity("gr_old", "s1", "ex_old", "st_old", 100.0, "", true, "p1", "TEACHER", 15L, 15L),
    )
    return FixtureData(
      years = listOf(y1, y0),
      grades = listOf(g1, g2),
      sections = listOf(sec1A, sec1B, sec2A, secOld),
      subjects = listOf(math, arab),
      teachers = listOf(t1, t2),
      assignments = assignments,
      students = students,
      attendance = attendance,
      exams = exams,
      gradeEntries = grades,
    )
  }

  private data class FixtureData(
    val years: List<LocalAcademicYearEntity>,
    val grades: List<LocalGradeLevelEntity>,
    val sections: List<LocalSectionEntity>,
    val subjects: List<LocalSubjectEntity>,
    val teachers: List<LocalTeacherEntity>,
    val assignments: List<LocalTeacherAssignmentEntity>,
    val students: List<LocalStudentEntity>,
    val attendance: List<LocalAttendanceRecordEntity>,
    val exams: List<LocalExamEntity>,
    val gradeEntries: List<LocalStudentGradeEntity>,
  )

  @Test
  fun `schema version stays 9 and permission policy remains unchanged`() {
    assertEquals(9, LocalSchoolDatabase.SCHEMA_VERSION)
    assertTrue(LocalPermissionPolicy.canViewModule(SchoolRole.PRINCIPAL, SchoolModule.ANALYTICS_DATA_QUALITY))
    assertTrue(LocalPermissionPolicy.canViewModule(SchoolRole.VICE_PRINCIPAL, SchoolModule.ANALYTICS_DATA_QUALITY))
    assertTrue(LocalPermissionPolicy.canViewModule(SchoolRole.TECH_ADMIN, SchoolModule.ANALYTICS_DATA_QUALITY))
    assertFalse(LocalPermissionPolicy.canViewModule(SchoolRole.TEACHER, SchoolModule.ANALYTICS_DATA_QUALITY))
    assertFalse(LocalPermissionPolicy.canViewModule(SchoolRole.ADMIN_STAFF, SchoolModule.ANALYTICS_DATA_QUALITY))
    assertFalse(LocalPermissionPolicy.canViewModule(SchoolRole.ACCOUNTANT, SchoolModule.ANALYTICS_DATA_QUALITY))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.TECH_ADMIN, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.VIEW))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.TECH_ADMIN, SchoolModule.GRADES_EXAMS, ModuleAction.VIEW))
  }

  @Test
  fun `calculator deduplicates grades excludes ungraded from failures and isolates academic year`() {
    val f = fixtureBase()
    val snapY1 = HierarchicalAcademicAnalyticsCalculator.compute(
      years = f.years,
      selectedYearId = "y1",
      grades = f.grades,
      sections = f.sections,
      subjects = f.subjects,
      teachers = f.teachers,
      assignments = f.assignments,
      students = f.students,
      attendanceRecords = f.attendance,
      exams = f.exams,
      gradeEntries = f.gradeEntries,
    )

    // Year y1 has 5 active students (st_old excluded!)
    assertEquals("y1", snapY1.academicYearId)
    assertEquals(5, snapY1.activeStudentsCount)
    // Attendance y1: 4 records (present=1, late=1, absent=1, excused=1) => (1+1)/4 = 50.0%, absent=25.0%
    val attY1 = checkNotNull(snapY1.attendance)
    assertEquals(4, attY1.totalRecords)
    assertEquals(0, attY1.unknownStatusCount)
    assertEquals(50.0, attY1.attendanceRatePercent!!, 0.01)
    assertEquals(25.0, attY1.absenceRatePercent!!, 0.01)

    // Grades y1 APPROVED_LOCKED ONLY & deduplicated:
    // ex_math (APPROVED_LOCKED): st1=90 (deduped from 40 & 90), st2=70 => 2 grades!
    // ex_arab_b (UNDER_REVIEW): gr3 (st4=40) MUST be excluded from main results!
    val gradesY1 = checkNotNull(snapY1.grades)
    assertEquals(2, gradesY1.activeExamsCount)
    assertEquals(1, gradesY1.approvedLockedExamsCount)
    assertEquals(1, gradesY1.underReviewExamsCount)
    assertEquals(0, gradesY1.draftExamsCount)
    assertEquals(2, gradesY1.recordedGradesCount)
    assertEquals(2, gradesY1.passedGradesCount)
    assertEquals(0, gradesY1.failedGradesCount)
    assertEquals(80.0, gradesY1.averagePercentage!!, 0.01)
    assertEquals(100.0, gradesY1.passRatePercent!!, 0.01)
    assertEquals(2, gradesY1.studentsWithGradesCount) // st1, st2
    assertEquals(1, gradesY1.studentsWithoutGradesCount) // st3 ONLY (in sec1a which HAS ex_math)
    assertEquals(2, gradesY1.studentsWithoutAvailableExamsCount) // st4 (sec1b UNDER_REVIEW only) & st5 (sec2a no exams)

    // Verify section-level separation (sec1a approved vs sec1b under_review)
    val sec1a = snapY1.sectionById("sec1a")!!
    assertEquals(3, sec1a.activeStudentsCount)
    assertEquals(2, sec1a.grades.recordedGradesCount)
    assertEquals(80.0, sec1a.grades.averagePercentage!!, 0.01)
    assertEquals(100.0, sec1a.grades.passRatePercent!!, 0.01) // st3 ungraded NOT failed!
    assertEquals(1, sec1a.grades.studentsWithoutGradesCount)
    assertEquals(0, sec1a.grades.studentsWithoutAvailableExamsCount)

    val sec1b = snapY1.sectionById("sec1b")!!
    assertEquals(1, sec1b.activeStudentsCount)
    assertEquals(0, sec1b.grades.recordedGradesCount)
    assertNull(sec1b.grades.averagePercentage) // UNDER_REVIEW excluded!
    assertNull(sec1b.grades.passRatePercent)
    assertEquals(1, sec1b.grades.underReviewExamsCount)
    assertEquals(0, sec1b.grades.studentsWithoutGradesCount) // No approved exam available!
    assertEquals(1, sec1b.grades.studentsWithoutAvailableExamsCount)

    // Switching to historical year y0 returns ONLY y0 records
    val snapY0 = HierarchicalAcademicAnalyticsCalculator.compute(
      years = f.years,
      selectedYearId = "y0",
      grades = f.grades,
      sections = f.sections,
      subjects = f.subjects,
      teachers = f.teachers,
      assignments = f.assignments,
      students = f.students,
      attendanceRecords = f.attendance,
      exams = f.exams,
      gradeEntries = f.gradeEntries,
    )
    assertEquals("y0", snapY0.academicYearId)
    assertEquals(1, snapY0.activeStudentsCount)
    assertEquals(100.0, snapY0.grades!!.averagePercentage!!, 0.01)
    assertEquals(0.0, snapY0.attendance!!.attendanceRatePercent!!, 0.01) // 1 absent
  }

  @Test
  fun `empty records produce null percentages instead of misleading zeros`() {
    val y1 = LocalAcademicYearEntity("y1", "s1", "2026-2027", "2026-09-21", "2027-06-15", true, false, 1L)
    val snap = HierarchicalAcademicAnalyticsCalculator.compute(
      years = listOf(y1),
      selectedYearId = "y1",
      grades = emptyList(),
      sections = emptyList(),
      subjects = emptyList(),
      teachers = emptyList(),
      assignments = emptyList(),
      students = emptyList(),
      attendanceRecords = emptyList(),
      exams = emptyList(),
      gradeEntries = emptyList(),
    )
    assertNull(checkNotNull(snap.attendance).attendanceRatePercent)
    assertNull(checkNotNull(snap.attendance).absenceRatePercent)
    assertNull(checkNotNull(snap.grades).averagePercentage)
    assertNull(checkNotNull(snap.grades).passRatePercent)
    assertFalse(snap.hasComparableGrades)
  }

  @Test
  fun `draft and under review exams never contaminate approved results or produce misleading averages`() {
    val f = fixtureBase()
    val onlyNonApprovedExams = listOf(
      LocalExamEntity("ex_d", "s1", "y1", "g1", "sec1a", "sub_math", "مسودة", ExamType.MONTHLY.name, "2026-12-10", 100.0, 50.0, GradeWorkflowStatus.DRAFT.name, false, null, null, null, false, 1L, 1L),
      LocalExamEntity("ex_r", "s1", "y1", "g1", "sec1a", "sub_arab", "مراجعة", ExamType.MONTHLY.name, "2026-12-11", 100.0, 50.0, GradeWorkflowStatus.UNDER_REVIEW.name, false, null, null, null, false, 1L, 1L),
    )
    val grades = listOf(
      LocalStudentGradeEntity("gd1", "s1", "ex_d", "st1", 20.0, "", false, "p1", "TEACHER", 1L, 1L),
      LocalStudentGradeEntity("gr1", "s1", "ex_r", "st2", 100.0, "", false, "p1", "TEACHER", 1L, 1L),
    )
    val snap = HierarchicalAcademicAnalyticsCalculator.compute(
      years = f.years, selectedYearId = "y1", grades = f.grades, sections = f.sections,
      subjects = f.subjects, teachers = f.teachers, assignments = f.assignments,
      students = f.students, attendanceRecords = f.attendance, exams = onlyNonApprovedExams, gradeEntries = grades,
    )
    val g = checkNotNull(snap.grades)
    assertEquals(1, g.draftExamsCount)
    assertEquals(1, g.underReviewExamsCount)
    assertEquals(0, g.approvedLockedExamsCount)
    assertEquals(0, g.recordedGradesCount)
    assertNull(g.averagePercentage)
    assertNull(g.passRatePercent)
    assertTrue(g.denominatorLabelAr.contains("لا توجد نتائج معتمدة"))
    assertFalse(snap.hasComparableGrades)
    // Students in sec1a have NO approved exams => NOT counted as ungraded
    assertEquals(0, g.studentsWithoutGradesCount)
    assertEquals(5, g.studentsWithoutAvailableExamsCount)
  }

  @Test
  fun `out of pool student grades are excluded from counts averages and pass rates`() {
    val f = fixtureBase()
    val transferred = LocalStudentEntity("st_tr", "s1", "y1", "g1", "sec1a", "C88", "منقول", StudentGender.MALE.name, "2019-01-01", "ولي", "", "", StudentEnrollmentStatus.TRANSFERRED.name, "", false, false, 1L, 1L)
    val archived = LocalStudentEntity("st_ar", "s1", "y1", "g1", "sec1a", "C89", "مؤرشف", StudentGender.MALE.name, "2019-01-01", "ولي", "", "", StudentEnrollmentStatus.ACTIVE.name, "", true, false, 1L, 1L)
    val extraGrades = f.gradeEntries + listOf(
      LocalStudentGradeEntity("gr_tr", "s1", "ex_math", "st_tr", 10.0, "", true, "p1", "TEACHER", 10L, 10L),
      LocalStudentGradeEntity("gr_ar", "s1", "ex_math", "st_ar", 0.0, "", true, "p1", "TEACHER", 10L, 10L),
      // Active student currently in sec1b having stale grade in sec1a exam
      LocalStudentGradeEntity("gr_moved", "s1", "ex_math", "st4", 20.0, "", true, "p1", "TEACHER", 10L, 10L),
    )
    val snap = HierarchicalAcademicAnalyticsCalculator.compute(
      years = f.years, selectedYearId = "y1", grades = f.grades, sections = f.sections,
      subjects = f.subjects, teachers = f.teachers, assignments = f.assignments,
      students = f.students + listOf(transferred, archived), attendanceRecords = f.attendance,
      exams = f.exams, gradeEntries = extraGrades,
    )
    val sec1a = checkNotNull(snap.sectionById("sec1a"))
    assertEquals(3, sec1a.activeStudentsCount)
    assertEquals(2, sec1a.grades.recordedGradesCount)
    assertEquals(3, sec1a.grades.excludedOutOfPoolGradesCount)
    assertEquals(2, sec1a.grades.studentsWithGradesCount)
    assertEquals(1, sec1a.grades.studentsWithoutGradesCount)
    assertEquals(80.0, sec1a.grades.averagePercentage!!, 0.01)
    assertEquals(100.0, sec1a.grades.passRatePercent!!, 0.01)
    // Reconciliation invariant holds strictly!
    assertEquals(
      sec1a.activeStudentsCount,
      sec1a.grades.studentsWithGradesCount + sec1a.grades.studentsWithoutGradesCount + sec1a.grades.studentsWithoutAvailableExamsCount,
    )
  }

  @Test
  fun `single grade differs from fully graded students and subject expected entry coverage`() {
    val f = fixtureBase()
    val twoApprovedMath = listOf(
      LocalExamEntity("ex_m1", "s1", "y1", "g1", "sec1a", "sub_math", "شهر 1", ExamType.MONTHLY.name, "2026-11-10", 20.0, 10.0, GradeWorkflowStatus.APPROVED_LOCKED.name, false, null, null, null, false, 1L, 1L),
      LocalExamEntity("ex_m2", "s1", "y1", "g1", "sec1a", "sub_math", "شهر 2", ExamType.MONTHLY.name, "2026-12-10", 100.0, 50.0, GradeWorkflowStatus.APPROVED_LOCKED.name, false, null, null, null, false, 1L, 1L),
    )
    val entries = listOf(
      // st1 has BOTH exams (100% complete)
      LocalStudentGradeEntity("g1_1", "s1", "ex_m1", "st1", 18.0, "", true, "p1", "TEACHER", 1L, 1L), // 90%
      LocalStudentGradeEntity("g1_2", "s1", "ex_m2", "st1", 70.0, "", true, "p1", "TEACHER", 1L, 1L), // 70%
      // st2 has ONLY 1 of 2 exams (has >=1 grade, NOT fully graded!)
      LocalStudentGradeEntity("g2_1", "s1", "ex_m1", "st2", 12.0, "", true, "p1", "TEACHER", 1L, 1L), // 60%
      // st3 has 0 grades (ungraded within available approved exams)
    )
    val snap = HierarchicalAcademicAnalyticsCalculator.compute(
      years = f.years, selectedYearId = "y1", grades = f.grades, sections = f.sections,
      subjects = f.subjects, teachers = f.teachers, assignments = f.assignments,
      students = f.students, attendanceRecords = f.attendance, exams = twoApprovedMath, gradeEntries = entries,
    )
    val math = checkNotNull(snap.subjectById("sub_math"))
    assertEquals(3, math.activeStudentPoolCount) // sec1a active students only
    assertEquals(2, math.grades.studentsWithGradesCount) // st1, st2 (>=1 grade)
    assertEquals(1, math.grades.studentsWithoutGradesCount) // st3 (available exams, 0 grades)
    assertEquals(1, math.grades.fullyGradedStudentsCount) // st1 ONLY
    assertEquals(6, math.grades.expectedGradeEntriesCount) // 2 exams * 3 active students
    assertEquals(50.0, checkNotNull(math.completionRatePercent), 0.01) // 3 recorded / 6 expected = 50%
    assertEquals((90.0 + 70.0 + 60.0) / 3.0, math.grades.averagePercentage!!, 0.01)
  }

  @Test
  fun `unknown and blank attendance statuses are excluded from numerator and denominator`() {
    val recs = listOf(
      LocalAttendanceRecordEntity("r1", "s1", "y1", "g1", "sec1a", "st1", "2027-01-01", "PRESENT", "", "p1", "TEACHER", false, 1L, 1L),
      LocalAttendanceRecordEntity("r2", "s1", "y1", "g1", "sec1a", "st2", "2027-01-01", "ABSENT", "", "p1", "TEACHER", false, 1L, 1L),
      LocalAttendanceRecordEntity("r3", "s1", "y1", "g1", "sec1a", "st3", "2027-01-01", "UNKNOWN_CORRUPT", "", "p1", "TEACHER", false, 1L, 1L),
      LocalAttendanceRecordEntity("r4", "s1", "y1", "g1", "sec1a", "st4", "2027-01-01", "   ", "", "p1", "TEACHER", false, 1L, 1L),
    )
    val rollup = HierarchicalAcademicAnalyticsCalculator.computeAttendanceRollup(recs)
    assertNull(AttendanceStatus.fromWireOrNull("UNKNOWN_CORRUPT"))
    assertNull(AttendanceStatus.fromWireOrNull(""))
    assertEquals(2, rollup.totalRecords) // Known records ONLY
    assertEquals(2, rollup.unknownStatusCount)
    assertEquals(1, rollup.presentCount)
    assertEquals(50.0, checkNotNull(rollup.attendanceRatePercent), 0.01) // 1/2, NOT 3/4!
    assertEquals(50.0, checkNotNull(rollup.absenceRatePercent), 0.01)
    assertTrue(rollup.denominatorLabelAr.contains("حالة معروفة"))
    assertTrue(rollup.denominatorLabelAr.contains("استُبعد 2"))

    val allUnknown = HierarchicalAcademicAnalyticsCalculator.computeAttendanceRollup(recs.filter { it.id in setOf("r3", "r4") })
    assertEquals(0, allUnknown.totalRecords)
    assertEquals(2, allUnknown.unknownStatusCount)
    assertNull(allUnknown.attendanceRatePercent)
    assertNull(allUnknown.absenceRatePercent)
  }

  @Test
  fun `nan and infinity scores or maxScores never propagate`() {
    val exams = listOf(
      LocalExamEntity("ex_ok", "s1", "y1", "g1", "sec1a", "sub_math", "سليم", ExamType.MONTHLY.name, "2026-12-10", 100.0, 50.0, GradeWorkflowStatus.APPROVED_LOCKED.name, false, null, null, null, false, 1L, 1L),
      LocalExamEntity("ex_nan", "s1", "y1", "g1", "sec1a", "sub_math", "تالفة", ExamType.MONTHLY.name, "2026-12-11", Double.NaN, 50.0, GradeWorkflowStatus.APPROVED_LOCKED.name, false, null, null, null, false, 1L, 1L),
      LocalExamEntity("ex_inf", "s1", "y1", "g1", "sec1a", "sub_math", "لانهاية", ExamType.MONTHLY.name, "2026-12-12", Double.POSITIVE_INFINITY, 50.0, GradeWorkflowStatus.APPROVED_LOCKED.name, false, null, null, null, false, 1L, 1L),
    )
    val grades = listOf(
      LocalStudentGradeEntity("g_ok", "s1", "ex_ok", "st1", 80.0, "", true, "p1", "TEACHER", 1L, 1L),
      LocalStudentGradeEntity("g_nan", "s1", "ex_ok", "st2", Double.NaN, "", true, "p1", "TEACHER", 1L, 1L),
      LocalStudentGradeEntity("g_inf", "s1", "ex_ok", "st3", Double.POSITIVE_INFINITY, "", true, "p1", "TEACHER", 1L, 1L),
    )
    val map = grades.groupBy { it.examId }
    val rollup = HierarchicalAcademicAnalyticsCalculator.computeGradesRollup(
      exams = exams,
      dedupedGradesByExamId = map,
      activeStudentPoolIds = setOf("st1", "st2", "st3"),
      activeStudentSectionById = mapOf("st1" to "sec1a", "st2" to "sec1a", "st3" to "sec1a"),
      allowStudents = true,
    )
    assertTrue(checkNotNull(rollup.averagePercentage).isFinite())
    assertEquals(80.0, rollup.averagePercentage!!, 0.01)
    assertEquals(1, rollup.recordedGradesCount)
    assertEquals(4, rollup.excludedInvalidGradesCount) // 2 bad exams + 2 bad scores
  }

  @Test
  fun `grade distribution buckets strictly match GradeCalculator gradeBandAr`() {
    val exam = LocalExamEntity("ex_b", "s1", "y1", "g1", "sec1a", "sub_math", "شامل", ExamType.MONTHLY.name, "2026-12-10", 100.0, 50.0, GradeWorkflowStatus.APPROVED_LOCKED.name, false, null, null, null, false, 1L, 1L)
    val scores = listOf(95.0, 85.0, 75.0, 65.0, 55.0, 45.0)
    val pool = scores.indices.map { "s_$it" }.toSet()
    val entries = scores.mapIndexed { idx, sc ->
      LocalStudentGradeEntity("g_$idx", "s1", "ex_b", "s_$idx", sc, "", true, "p1", "TEACHER", 1L, 1L)
    }
    val rollup = HierarchicalAcademicAnalyticsCalculator.computeGradesRollup(
      exams = listOf(exam),
      dedupedGradesByExamId = mapOf("ex_b" to entries),
      activeStudentPoolIds = pool,
      activeStudentSectionById = pool.associateWith { "sec1a" },
      allowStudents = true,
    )
    val expectedBands = scores.groupingBy { GradeCalculator.gradeBandAr(it) }.eachCount()
    assertEquals(expectedBands["امتياز"], rollup.distribution.excellent)
    assertEquals(expectedBands["جيد جداً"], rollup.distribution.veryGood)
    assertEquals(expectedBands["جيد"], rollup.distribution.good)
    assertEquals(expectedBands["متوسط"], rollup.distribution.fair)
    assertEquals(expectedBands["مقبول"], rollup.distribution.acceptable)
    assertEquals(expectedBands["راسب"], rollup.distribution.failed)
    assertEquals(6, rollup.distribution.total)
  }

  @Test
  fun `teacher scoped analytics isolates assigned sections and subjects and blocks other years`() {
    val f = fixtureBase()
    val scope = TeacherScope.Scoped(
      schoolId = "s1",
      actorProfileId = "prof_t1",
      linkedTeacherId = "t1",
      academicYearId = "y1",
      assignedSectionIds = setOf("sec1a"),
      assignedSubjectIds = setOf("sub_math"),
      assignedPairs = setOf(TeacherAssignmentPair("sec1a", "sub_math")),
      accessMode = com.iraqischool.platform.local.security.TeacherAccessMode.READ_WRITE,
      teacherStatus = TeacherEmploymentStatus.ACTIVE,
    )
    val snap = HierarchicalAcademicAnalyticsCalculator.compute(
      years = f.years,
      selectedYearId = "y1",
      grades = f.grades,
      sections = f.sections,
      subjects = f.subjects,
      teachers = f.teachers,
      assignments = f.assignments,
      students = f.students,
      attendanceRecords = f.attendance,
      exams = f.exams,
      gradeEntries = f.gradeEntries,
      teacherScope = scope,
    )
    assertTrue(snap.isTeacherScopedView)
    assertEquals(1, snap.activeSectionsCount)
    assertNotNull(snap.sectionById("sec1a"))
    assertNull(snap.sectionById("sec1b"))
    assertNull(snap.sectionById("sec2a"))
    assertEquals(listOf("sub_math"), snap.subjectBreakdown.map { it.subjectId })
    assertEquals(listOf("t1"), snap.teacherBreakdown.map { it.teacherId })

    // Accessing another year fails closed
    val blockedYear = HierarchicalAcademicAnalyticsCalculator.compute(
      years = f.years,
      selectedYearId = "y0",
      grades = f.grades,
      sections = f.sections,
      subjects = f.subjects,
      teachers = f.teachers,
      assignments = f.assignments,
      students = f.students,
      attendanceRecords = f.attendance,
      exams = f.exams,
      gradeEntries = f.gradeEntries,
      teacherScope = scope,
    )
    assertEquals(0, blockedYear.activeStudentsCount)
    assertTrue(blockedYear.gradeBreakdown.isEmpty())

    // Blocked teacher scope fails closed
    val blocked = HierarchicalAcademicAnalyticsCalculator.compute(
      years = f.years,
      selectedYearId = "y1",
      grades = f.grades,
      sections = f.sections,
      subjects = f.subjects,
      teachers = f.teachers,
      assignments = f.assignments,
      students = f.students,
      attendanceRecords = f.attendance,
      exams = f.exams,
      gradeEntries = f.gradeEntries,
      teacherScope = TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.LINK_NOT_FOUND),
    )
    assertEquals(0, blocked.activeSectionsCount)
    assertFalse(blocked.allowGrades)
  }

  @Test
  fun `repository enforces unchanged RBAC across all 6 roles`() = runBlocking {
    val (localDb, schoolId) = newSeededDb()
    val repo = buildRepo(localDb)

    // Principal & VP allowed full academic analytics
    val principalRes = repo.observeHierarchicalAcademicAnalytics(schoolId, SchoolRole.PRINCIPAL).first()
    assertTrue(principalRes is LocalRepositoryResult.Success)
    assertTrue((principalRes as LocalRepositoryResult.Success).data.activeStudentsCount > 0)

    val vpRes = repo.observeHierarchicalAcademicAnalytics(schoolId, SchoolRole.VICE_PRINCIPAL).first()
    assertTrue(vpRes is LocalRepositoryResult.Success)

    // Tech Admin enters module but gets ZERO student, attendance, or grade data
    val techRes = repo.observeHierarchicalAcademicAnalytics(schoolId, SchoolRole.TECH_ADMIN).first()
    assertTrue(techRes is LocalRepositoryResult.Success)
    val techSnap = (techRes as LocalRepositoryResult.Success).data
    assertFalse(techSnap.allowStudents)
    assertFalse(techSnap.allowAttendance)
    assertFalse(techSnap.allowGrades)
    assertNull(techSnap.attendance)
    assertNull(techSnap.grades)
    assertEquals(0, techSnap.activeStudentsCount)

    // Admin Staff, Accountant, and Teacher DENIED from ANALYTICS_DATA_QUALITY
    assertTrue(repo.observeHierarchicalAcademicAnalytics(schoolId, SchoolRole.ADMIN_STAFF).first() is LocalRepositoryResult.Denied)
    assertTrue(repo.observeHierarchicalAcademicAnalytics(schoolId, SchoolRole.ACCOUNTANT).first() is LocalRepositoryResult.Denied)
    assertTrue(repo.observeHierarchicalAcademicAnalytics(schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID).first() is LocalRepositoryResult.Denied)

    // Teacher scoped analytics endpoint succeeds ONLY for linked teacher and scopes to assigned sections
    val teacherScoped = repo.observeTeacherScopedAcademicAnalytics(
      schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
    ).first()
    assertTrue(teacherScoped is LocalRepositoryResult.Success)
    val tSnap = (teacherScoped as LocalRepositoryResult.Success).data
    assertTrue(tSnap.isTeacherScopedView)
    assertEquals(setOf("sec_demo_i1_a", "sec_demo_s4_a"), tSnap.gradeBreakdown.flatMap { g -> g.sections.map { it.sectionId } }.toSet())
    assertNull(tSnap.sectionById("sec_demo_p1_a"))

    // Non-linked teacher fails closed
    val unlinked = repo.observeTeacherScopedAcademicAnalytics(schoolId, SchoolRole.TEACHER, "missing_profile").first()
    assertTrue(unlinked is LocalRepositoryResult.Denied)
  }

  @Test
  fun `hierarchical analytics ui navigates school grade section subject and back`() {
    val f = fixtureBase()
    val snap = HierarchicalAcademicAnalyticsCalculator.compute(
      years = f.years,
      selectedYearId = "y1",
      grades = f.grades,
      sections = f.sections,
      subjects = f.subjects,
      teachers = f.teachers,
      assignments = f.assignments,
      students = f.students,
      attendanceRecords = f.attendance,
      exams = f.exams,
      gradeEntries = f.gradeEntries,
    )

    var mode by mutableStateOf(HierarchyViewMode.SCHOOL)
    var gradeId by mutableStateOf<String?>(null)
    var sectionId by mutableStateOf<String?>(null)
    var subjectId by mutableStateOf<String?>(null)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LazyColumn {
            hierarchicalAcademicAnalyticsItems(
              snapshot = snap,
              mode = mode,
              selectedGradeId = gradeId,
              selectedSectionId = sectionId,
              selectedSubjectId = subjectId,
              onSelectAcademicYear = {},
              onOpenSchool = { mode = HierarchyViewMode.SCHOOL; gradeId = null; sectionId = null; subjectId = null },
              onOpenTeachers = { mode = HierarchyViewMode.TEACHERS },
              onDrillGrade = { g -> gradeId = g; mode = HierarchyViewMode.GRADE },
              onDrillSection = { s, g -> sectionId = s; gradeId = g; mode = HierarchyViewMode.SECTION },
              onDrillSubject = { sub -> subjectId = sub; mode = HierarchyViewMode.SUBJECT },
              onNavigateUp = {
                when (mode) {
                  HierarchyViewMode.SUBJECT -> { mode = HierarchyViewMode.SECTION; subjectId = null }
                  HierarchyViewMode.SECTION -> { mode = HierarchyViewMode.GRADE; sectionId = null }
                  else -> { mode = HierarchyViewMode.SCHOOL; gradeId = null }
                }
              },
            )
          }
        }
      }
    }

    composeRule.onNodeWithTag("hier_school_overview_card").assertIsDisplayed()
    composeRule.onNodeWithTag("hier_grade_card_g1").performClick()
    composeRule.onNodeWithTag("hier_grade_header").assertIsDisplayed()
    composeRule.onNodeWithTag("hier_section_card_sec1a").performClick()
    composeRule.onNodeWithTag("hier_section_header").assertIsDisplayed()
    composeRule.onNodeWithTag("hier_subject_card_sub_math").performClick()
    composeRule.onNodeWithTag("hier_subject_detail_card").assertIsDisplayed()
    composeRule.onNodeWithText("توزيع الدرجات المعتمدة المرصودة").assertIsDisplayed()

    composeRule.onNodeWithTag("hier_back_button").performClick()
    composeRule.onNodeWithTag("hier_section_header").assertIsDisplayed()
    composeRule.onNodeWithTag("hier_back_button").performClick()
    composeRule.onNodeWithTag("hier_grade_header").assertIsDisplayed()
    composeRule.onNodeWithTag("hier_back_button").performClick()
    composeRule.onNodeWithTag("hier_school_overview_card").assertIsDisplayed()
  }

  @Test
  fun `tech admin ui shows restricted notice and zero attendance or grade cards`() {
    val f = fixtureBase()
    val techSnap = HierarchicalAcademicAnalyticsCalculator.compute(
      years = f.years,
      selectedYearId = "y1",
      grades = f.grades,
      sections = f.sections,
      subjects = f.subjects,
      teachers = f.teachers,
      assignments = f.assignments,
      students = emptyList(),
      attendanceRecords = emptyList(),
      exams = emptyList(),
      gradeEntries = emptyList(),
      allowStudents = false,
      allowAttendance = false,
      allowGrades = false,
      allowTeachers = true,
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LazyColumn {
            hierarchicalAcademicAnalyticsItems(
              snapshot = techSnap,
              mode = HierarchyViewMode.SCHOOL,
              selectedGradeId = null,
              selectedSectionId = null,
              selectedSubjectId = null,
              onSelectAcademicYear = {},
              onOpenSchool = {},
              onOpenTeachers = {},
              onDrillGrade = {},
              onDrillSection = { _, _ -> },
              onDrillSubject = {},
              onNavigateUp = {},
            )
          }
        }
      }
    }

    composeRule.onNodeWithTag("hier_academic_restricted").assertIsDisplayed()
    composeRule.onAllNodesWithTag("hier_school_attendance_card").assertCountEquals(0)
    composeRule.onAllNodesWithTag("hier_school_grades_card").assertCountEquals(0)
  }
}
