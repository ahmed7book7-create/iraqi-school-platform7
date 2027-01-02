package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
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
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.ui.LocalAppRouterState
import com.iraqischool.platform.local.ui.workspace.GradeOrderingHelper
import com.iraqischool.platform.local.ui.workspace.GradeWorkspaceScreen
import com.iraqischool.platform.local.ui.workspace.GradeWorkspaceUiState
import com.iraqischool.platform.local.ui.workspace.SectionSubjectTag
import com.iraqischool.platform.local.ui.workspace.SectionWorkspaceScreen
import com.iraqischool.platform.local.ui.workspace.WorkspaceSectionSummary
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class Phase2CentralWorkspaceTest {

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
    P32TeacherLinksDemoSeeder(localDb).ensureSeeded(schoolId)
    localDb to schoolId
  }

  @After
  fun tearDown() {
    db?.close()
    db = null
  }

  @Test
  fun `schema version stays 9 and permission policy unchanged for all roles`() {
    assertEquals(9, LocalSchoolDatabase.SCHEMA_VERSION)
    assertTrue(LocalPermissionPolicy.isAllowed(SchoolRole.PRINCIPAL, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.CREATE))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.VICE_PRINCIPAL, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.CREATE))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.ADMIN_STAFF, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.CREATE))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.TEACHER, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.CREATE))
    assertTrue(LocalPermissionPolicy.isAllowed(SchoolRole.ADMIN_STAFF, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.CREATE))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.ACCOUNTANT, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.VIEW))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.TECH_ADMIN, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.VIEW))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.TEACHER, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.VIEW))
  }

  @Test
  fun `grade ordering puts primary 1 to 6 in order and keeps extra grades beyond 6`() {
    val input = listOf(
      GradeLevelModel("g_custom", "s1", "الصف الخاص بالمتميزين", SchoolStageType.PREPARATORY.name, 99, false),
      GradeLevelModel("g_s4", "s1", "الرابع العلمي", SchoolStageType.PREPARATORY.name, 10, false),
      GradeLevelModel("g_i1", "s1", "الأول المتوسط", SchoolStageType.INTERMEDIATE.name, 7, false),
      GradeLevelModel("g_p6", "s1", "السادس الابتدائي", SchoolStageType.PRIMARY.name, 6, false),
      GradeLevelModel("g_p3", "s1", "الثالث الابتدائي", SchoolStageType.PRIMARY.name, 3, false),
      GradeLevelModel("g_p1", "s1", "الأول الابتدائي", SchoolStageType.PRIMARY.name, 1, false),
      GradeLevelModel("g_p5", "s1", "الخامس الابتدائي", SchoolStageType.PRIMARY.name, 5, false),
      GradeLevelModel("g_p2", "s1", "الثاني الابتدائي", SchoolStageType.PRIMARY.name, 2, false),
      GradeLevelModel("g_p4", "s1", "الرابع الابتدائي", SchoolStageType.PRIMARY.name, 4, false),
    )

    val sorted = GradeOrderingHelper.sortGradeLevels(input)
    assertEquals(9, sorted.size)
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
        "الصف الخاص بالمتميزين",
      ),
      sorted.map { it.nameAr },
    )
  }

  @Test
  fun `principal can add section inside grade and duplicate name in same grade and year is rejected`() = runBlocking {
    val (localDb, schoolId) = newSeededDb()
    val resolver = TeacherScopeResolver(localDb.localSchoolDao(), localDb.teacherDao())
    val repo = SchoolAdminRepository(
      schoolDao = localDb.localSchoolDao(),
      structureDao = localDb.schoolStructureDao(),
      teacherDao = localDb.teacherDao(),
      studentDao = localDb.studentDao(),
      teacherScopeResolver = resolver,
    )
    val year = localDb.localSchoolDao().observeAcademicYears(schoolId).first().first { it.isCurrent }

    // Create new section 'ج' inside grade_demo_p1
    val created = repo.createSection(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      academicYearId = year.id,
      gradeLevelId = "grade_demo_p1",
      nameAr = "ج",
      capacity = 30,
      roomLabel = "قاعة 103",
    )
    assertTrue("Expected Success but got $created", created is LocalRepositoryResult.Success)

    // Duplicate section 'ج' in same grade & year must fail
    val duplicate = repo.createSection(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      academicYearId = year.id,
      gradeLevelId = "grade_demo_p1",
      nameAr = "ج",
      capacity = 30,
      roomLabel = "قاعة 104",
    )
    assertTrue("Expected ValidationError for duplicate section but got $duplicate", duplicate is LocalRepositoryResult.ValidationError)

    // Non-principal (ADMIN_STAFF) cannot create a section
    val denied = repo.createSection(
      schoolId = schoolId,
      actorRole = SchoolRole.ADMIN_STAFF,
      actorProfileId = "profile_demo_admin_staff",
      academicYearId = year.id,
      gradeLevelId = "grade_demo_p1",
      nameAr = "د",
      capacity = 28,
      roomLabel = "",
    )
    assertTrue("Expected Denied for ADMIN_STAFF createSection but got $denied", denied is LocalRepositoryResult.Denied)
  }

  @Test
  fun `adding student binds to exact section grade and year and rejects duplicate student code`() = runBlocking {
    val (localDb, schoolId) = newSeededDb()
    val resolver = TeacherScopeResolver(localDb.localSchoolDao(), localDb.teacherDao())
    val studentRepo = StudentManagementRepository(
      schoolDao = localDb.localSchoolDao(),
      structureDao = localDb.schoolStructureDao(),
      studentDao = localDb.studentDao(),
      teacherScopeResolver = resolver,
      enrollmentDao = localDb.studentEnrollmentDao(),
      changeLogDao = localDb.academicChangeLogDao(),
    )
    val year = localDb.localSchoolDao().observeAcademicYears(schoolId).first().first { it.isCurrent }

    // Authorized ADMIN_STAFF adds student directly into sec_demo_p1_a
    val ok = studentRepo.createStudent(
      schoolId = schoolId,
      actorRole = SchoolRole.ADMIN_STAFF,
      actorProfileId = "profile_demo_admin_staff",
      sectionId = "sec_demo_p1_a",
      studentCode = "STD-P2-901",
      fullName = "علي حسين جواد",
      gender = StudentGender.MALE,
      dateOfBirthIso = "2019-06-15",
      guardianName = "حسين جواد",
      guardianPhone = "07701234567",
      address = "بغداد",
      enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
      notes = "",
      expectedGradeLevelId = "grade_demo_p1",
      expectedAcademicYearId = year.id,
    )
    assertTrue("Expected Success adding student but got $ok", ok is LocalRepositoryResult.Success)
    val insertedId = (ok as LocalRepositoryResult.Success).data
    val stored = localDb.studentDao().getStudentById(schoolId, insertedId)!!
    assertEquals("sec_demo_p1_a", stored.sectionId)
    assertEquals("grade_demo_p1", stored.gradeLevelId)
    assertEquals(year.id, stored.academicYearId)

    // Duplicate student code rejected
    val dup = studentRepo.createStudent(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      sectionId = "sec_demo_p1_b",
      studentCode = "STD-P2-901",
      fullName = "طالب مكرر الرمز",
      gender = StudentGender.MALE,
      dateOfBirthIso = "2019-04-01",
      guardianName = "ولي أمر",
      guardianPhone = "07700000000",
      address = "بغداد",
      enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
      notes = "",
      expectedGradeLevelId = "grade_demo_p1",
      expectedAcademicYearId = year.id,
    )
    assertTrue("Expected ValidationError for duplicate studentCode but got $dup", dup is LocalRepositoryResult.ValidationError)

    // Mismatched grade rejected
    val mismatch = studentRepo.createStudent(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      sectionId = "sec_demo_p1_a",
      studentCode = "STD-P2-902",
      fullName = "طالب بصف خاطئ",
      gender = StudentGender.MALE,
      dateOfBirthIso = "2019-04-01",
      guardianName = "ولي أمر",
      guardianPhone = "07700000000",
      address = "بغداد",
      enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
      notes = "",
      expectedGradeLevelId = "grade_demo_i1",
      expectedAcademicYearId = year.id,
    )
    assertTrue("Expected ValidationError for grade mismatch but got $mismatch", mismatch is LocalRepositoryResult.ValidationError)
  }

  @Test
  fun `teacher repository scope exposes only assigned sections and denies accountant and tech admin`() = runBlocking {
    val (localDb, schoolId) = newSeededDb()
    val resolver = TeacherScopeResolver(localDb.localSchoolDao(), localDb.teacherDao())
    val schoolRepo = SchoolAdminRepository(
      schoolDao = localDb.localSchoolDao(),
      structureDao = localDb.schoolStructureDao(),
      teacherDao = localDb.teacherDao(),
      studentDao = localDb.studentDao(),
      teacherScopeResolver = resolver,
    )
    val studentRepo = StudentManagementRepository(
      schoolDao = localDb.localSchoolDao(),
      structureDao = localDb.schoolStructureDao(),
      studentDao = localDb.studentDao(),
      teacherScopeResolver = resolver,
    )

    // Teacher 1 (linked to tchr_demo_01 -> sec_demo_i1_a and sec_demo_s4_a only)
    val scope = resolver.observeScope(schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID).first()
    assertTrue(scope is TeacherScope.Scoped)
    val teacherSnap = schoolRepo.observeSchoolAdminSnapshot(
      schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
    ).first() as LocalRepositoryResult.Success
    val visibleSectionIds = teacherSnap.data.sections.map { it.id }.toSet()
    assertEquals(setOf("sec_demo_i1_a", "sec_demo_s4_a"), visibleSectionIds)
    assertFalse("sec_demo_p1_a" in visibleSectionIds)

    // Teacher student lookup on unassigned student is denied fail-closed
    val deniedStudent = studentRepo.getStudentById(
      schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, "std_demo_01",
    )
    assertTrue("Expected Denied for student in unassigned section but got $deniedStudent", deniedStudent is LocalRepositoryResult.Denied)

    // Accountant and TechAdmin cannot observe students
    val accStudents = studentRepo.observeStudents(schoolId, SchoolRole.ACCOUNTANT, "profile_demo_accountant").first()
    assertTrue(accStudents is LocalRepositoryResult.Denied)
    val techStudents = studentRepo.observeStudents(schoolId, SchoolRole.TECH_ADMIN, "profile_demo_tech_admin").first()
    assertTrue(techStudents is LocalRepositoryResult.Denied)
  }

  @Test
  fun `grade workspace screen opens grade sections and shows add section only for principal`() {
    val grade1 = GradeLevelModel("g_p1", "s1", "الأول الابتدائي", SchoolStageType.PRIMARY.name, 1, false, 1, 2)
    val secA = SectionModel("sec_1", "s1", "y1", "2026-2027", "g_p1", "الأول الابتدائي", "أ", 30, "101", false, 2, 1)
    val year = LocalAcademicYear("y1", "s1", "2026-2027", "2026-09-01", "2027-06-30", true, false, 1L)

    var selectedGrade: String? = null
    var openedSection: String? = null
    val state = GradeWorkspaceUiState(
      schoolId = "s1",
      schoolName = "مدرسة النخبة",
      activeRole = SchoolRole.PRINCIPAL,
      isLoading = false,
      academicYears = listOf(year),
      currentYear = year,
      grades = listOf(grade1),
      allSections = listOf(secA),
      sectionSummariesByGrade = mapOf("g_p1" to listOf(WorkspaceSectionSummary(secA))),
      canCreateSection = true,
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          GradeWorkspaceScreen(
            state = state,
            selectedGradeId = "g_p1",
            onSelectGrade = { selectedGrade = it },
            onOpenSection = { openedSection = it },
            onBackToSchoolAdmin = {},
            onCreateSection = { _, _, _, _, _, _, _ -> },
            onDismissBanner = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("workspace_add_section_button").assertIsDisplayed()
    composeRule.onNodeWithTag("section_card_sec_1").assertIsDisplayed().performClick()
    assertEquals("sec_1", openedSection)
    assertNull(selectedGrade)
  }

  @Test
  fun `section workspace screen displays student table and routes attendance grades and profile with sectionId`() {
    val sec = SectionModel("sec_demo_i1_a", "s1", "y1", "2026-2027", "g_i1", "الأول المتوسط", "أ", 34, "قاعة 201", false, 2, 1)
    val st1 = StudentModel("std_1", "s1", "y1", "2026-2027", "g_i1", "الأول المتوسط", "sec_demo_i1_a", "أ", "STD-105", "حيدر قاسم", StudentGender.MALE, "", "", "", "", StudentEnrollmentStatus.ACTIVE, "", false, true)
    val st2 = StudentModel("std_2", "s1", "y1", "2026-2027", "g_i1", "الأول المتوسط", "sec_demo_i1_a", "أ", "STD-106", "نور الهدى طارق", StudentGender.FEMALE, "", "", "", "", StudentEnrollmentStatus.ACTIVE, "", false, true)
    val year = LocalAcademicYear("y1", "s1", "2026-2027", "2026-09-01", "2027-06-30", true, false, 1L)

    var openedAttendanceSection: String? = null
    var openedGradesSection: String? = null
    var openedProfileStudent: Pair<String, String>? = null

    val teacherState = GradeWorkspaceUiState(
      schoolId = "s1",
      activeRole = SchoolRole.TEACHER,
      isLoading = false,
      currentYear = year,
      allSections = listOf(sec),
      teacherAssignedSubjectsBySection = mapOf(
        "sec_demo_i1_a" to listOf(SectionSubjectTag("subj_math", "الرياضيات", "MATH")),
      ),
      studentsBySection = mapOf("sec_demo_i1_a" to listOf(st1, st2)),
      canCreateSection = false,
      canViewStudents = true,
      canCreateStudent = false,
      canOpenAttendance = true,
      canOpenGrades = true,
      isTeacherRole = true,
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          SectionWorkspaceScreen(
            state = teacherState,
            sectionId = "sec_demo_i1_a",
            onBackClick = {},
            onOpenAttendance = { openedAttendanceSection = it },
            onOpenGrades = { openedGradesSection = it },
            onOpenStudentProfile = { id, yId -> openedProfileStudent = id to yId },
            onCreateStudent = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
            onDismissBanner = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("section_teacher_subjects").assertIsDisplayed()
    composeRule.onNodeWithText("الرياضيات").assertIsDisplayed()
    composeRule.onNodeWithTag("section_students_table_header").assertIsDisplayed()
    composeRule.onNodeWithTag("section_student_row_std_1").assertIsDisplayed()
    composeRule.onNodeWithTag("section_student_row_std_2").assertIsDisplayed()
    composeRule.onAllNodesWithTag("section_add_student_button").assertCountEquals(0)

    composeRule.onNodeWithTag("section_open_attendance_button").performClick()
    assertEquals("sec_demo_i1_a", openedAttendanceSection)

    composeRule.onNodeWithTag("section_open_grades_button").performClick()
    assertEquals("sec_demo_i1_a", openedGradesSection)

    composeRule.onNodeWithTag("section_student_profile_std_1").performClick()
    assertEquals("std_1" to "y1", openedProfileStudent)
  }

  @Test
  fun `section workspace denies teacher on unassigned sectionId fail closed`() {
    val assigned = SectionModel("sec_demo_i1_a", "s1", "y1", "2026-2027", "g_i1", "الأول المتوسط", "أ", 34, "201", false, 1, 1)
    val year = LocalAcademicYear("y1", "s1", "2026-2027", "2026-09-01", "2027-06-30", true, false, 1L)

    val teacherState = GradeWorkspaceUiState(
      schoolId = "s1",
      activeRole = SchoolRole.TEACHER,
      isLoading = false,
      currentYear = year,
      allSections = listOf(assigned),
      teacherAssignedSubjectsBySection = mapOf(
        "sec_demo_i1_a" to listOf(SectionSubjectTag("subj_math", "الرياضيات", "MATH")),
      ),
      canViewStudents = true,
      isTeacherRole = true,
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          SectionWorkspaceScreen(
            state = teacherState,
            sectionId = "sec_demo_p1_a", // Unassigned sectionId passed manually
            onBackClick = {},
            onOpenAttendance = {},
            onOpenGrades = {},
            onOpenStudentProfile = { _, _ -> },
            onCreateStudent = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
            onDismissBanner = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("section_workspace_denied").assertIsDisplayed()
    composeRule.onAllNodesWithTag("section_students_table_header").assertCountEquals(0)
  }

  @Test
  fun `section workspace hides student table from accountant`() {
    val sec = SectionModel("sec_demo_p1_a", "s1", "y1", "2026-2027", "g_p1", "الأول الابتدائي", "أ", 32, "101", false, 2, 1)
    val year = LocalAcademicYear("y1", "s1", "2026-2027", "2026-09-01", "2027-06-30", true, false, 1L)

    val accountantState = GradeWorkspaceUiState(
      schoolId = "s1",
      activeRole = SchoolRole.ACCOUNTANT,
      isLoading = false,
      currentYear = year,
      allSections = listOf(sec),
      canViewStudents = false,
      canCreateSection = false,
      canCreateStudent = false,
      canOpenAttendance = false,
      canOpenGrades = false,
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          SectionWorkspaceScreen(
            state = accountantState,
            sectionId = "sec_demo_p1_a",
            onBackClick = {},
            onOpenAttendance = {},
            onOpenGrades = {},
            onOpenStudentProfile = { _, _ -> },
            onCreateStudent = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
            onDismissBanner = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("section_students_restricted").assertIsDisplayed()
    composeRule.onAllNodesWithTag("section_students_table_header").assertCountEquals(0)
    composeRule.onAllNodesWithTag("section_open_attendance_button").assertCountEquals(0)
    composeRule.onAllNodesWithTag("section_open_grades_button").assertCountEquals(0)
    composeRule.onAllNodesWithTag("section_add_student_button").assertCountEquals(0)
  }

  @Test
  fun `router preserves school management beneath attendance and grades opened with sectionId`() {
    val router = LocalAppRouterState()
    router.openModule(SchoolModule.SCHOOL_MANAGEMENT)
    assertEquals(SchoolModule.SCHOOL_MANAGEMENT, router.activeModuleRequest?.module)

    // Open Attendance from inside SectionWorkspaceScreen with sectionId
    router.openModule(SchoolModule.ATTENDANCE_ABSENCE, filterEntityId = "sec_demo_i1_a")
    assertEquals(SchoolModule.ATTENDANCE_ABSENCE, router.activeModuleRequest?.module)
    assertEquals("sec_demo_i1_a", router.activeModuleRequest?.filterEntityId)

    // Navigating back pops Attendance and restores SCHOOL_MANAGEMENT beneath it
    assertTrue(router.navigateBack())
    assertEquals(SchoolModule.SCHOOL_MANAGEMENT, router.activeModuleRequest?.module)

    // Open Grades with sectionId and navigate back cleanly
    router.openModule(SchoolModule.GRADES_EXAMS, filterEntityId = "sec_demo_i1_a")
    assertEquals(SchoolModule.GRADES_EXAMS, router.activeModuleRequest?.module)
    assertEquals("sec_demo_i1_a", router.activeModuleRequest?.filterEntityId)
    assertTrue(router.navigateBack())
    assertEquals(SchoolModule.SCHOOL_MANAGEMENT, router.activeModuleRequest?.module)
  }
}
