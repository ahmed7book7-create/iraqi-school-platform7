package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.RoomLocalTransactionRunner
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.SystemWorkspaceSection
import com.iraqischool.platform.local.ui.screens.LocalAuditSystemTab
import com.iraqischool.platform.local.ui.students.StudentManagementUiState
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase2PrivacyAndDiagnosticsTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val openDbs = mutableListOf<LocalSchoolDatabase>()

  @After
  fun tearDown() {
    openDbs.forEach { it.close() }
    openDbs.clear()
  }

  private suspend fun createSeededEnv(): TestEnv {
    val context: Context = ApplicationProvider.getApplicationContext()
    val db = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { openDbs.add(it) }
    val seed = IraqiDemoSchoolSeeder(db.localSchoolDao(), { 1_766_307_600_000L }).ensureSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao(), { 1_766_307_600_000L }).ensureSeeded(seed.schoolId)
    P32TeacherLinksDemoSeeder(db).ensureSeeded(seed.schoolId)
    val scopeResolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())
    val studentRepo = StudentManagementRepository(
      schoolDao = db.localSchoolDao(),
      structureDao = db.schoolStructureDao(),
      studentDao = db.studentDao(),
      teacherScopeResolver = scopeResolver,
      enrollmentDao = db.studentEnrollmentDao(),
      changeLogDao = db.academicChangeLogDao(),
      transactionRunner = RoomLocalTransactionRunner(db),
    )
    return TestEnv(db, seed.schoolId, seed.defaultPrincipalProfileId, studentRepo)
  }

  private data class TestEnv(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val principalId: String,
    val studentRepo: StudentManagementRepository,
  )

  @Test
  fun `teacher observeStudents and getStudentById redact guardianPhone address and notes while keeping academic identity`() = runBlocking {
    val env = createSeededEnv()
    val teacherProfileId = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID // assigned std_demo_05, 06, 08

    // Confirm raw seeded record has non-blank PII before asserting redaction
    val rawStd05 = env.db.studentDao().getStudentById(env.schoolId, "std_demo_05")!!
    assertTrue(rawStd05.dateOfBirthIso.isNotBlank())
    assertTrue(rawStd05.guardianPhone.isNotBlank())
    assertTrue(rawStd05.address.isNotBlank())

    // Update std_demo_05 to ensure notes is also populated
    env.db.studentDao().updateStudent(rawStd05.copy(notes = "ملاحظة حساسة لا يجب ظهورها للمعلم"))

    // 1. observeStudents for TEACHER returns only assigned students with PII blanked out
    val teacherListRes = env.studentRepo.observeStudents(env.schoolId, SchoolRole.TEACHER, teacherProfileId).first()
    assertTrue(teacherListRes is LocalRepositoryResult.Success)
    val teacherStudents = (teacherListRes as LocalRepositoryResult.Success).data
    assertEquals(setOf("std_demo_05", "std_demo_06", "std_demo_08"), teacherStudents.map { it.id }.toSet())
    teacherStudents.forEach { student ->
      assertEquals("dateOfBirthIso must be redacted for ${student.id}", "", student.dateOfBirthIso)
      assertEquals("guardianName must be redacted for ${student.id}", "", student.guardianName)
      assertEquals("guardianPhone must be redacted for ${student.id}", "", student.guardianPhone)
      assertEquals("address must be redacted for ${student.id}", "", student.address)
      assertEquals("notes must be redacted for ${student.id}", "", student.notes)
      assertTrue(student.fullName.isNotBlank())
      assertTrue(student.studentCode.isNotBlank())
    }

    // 2. getStudentById for TEACHER on in-scope student redacts PII including guardianName (R2)
    val inScopeRes = env.studentRepo.getStudentById(env.schoolId, SchoolRole.TEACHER, teacherProfileId, "std_demo_05")
    assertTrue(inScopeRes is LocalRepositoryResult.Success)
    val inScopeStudent = (inScopeRes as LocalRepositoryResult.Success).data
    assertEquals("std_demo_05", inScopeStudent.id)
    assertEquals("", inScopeStudent.dateOfBirthIso)
    assertEquals("", inScopeStudent.guardianName)
    assertEquals("", inScopeStudent.guardianPhone)
    assertEquals("", inScopeStudent.address)
    assertEquals("", inScopeStudent.notes)
    assertEquals(rawStd05.fullName, inScopeStudent.fullName)

    // 3. getStudentById for TEACHER on out-of-scope student returns Denied
    val outOfScopeRes = env.studentRepo.getStudentById(env.schoolId, SchoolRole.TEACHER, teacherProfileId, "std_demo_01")
    assertTrue(outOfScopeRes is LocalRepositoryResult.Denied)

    // 4. Search by phone or guardianName via StudentManagementUiState does NOT leak std_demo_05 to TEACHER
    val teacherSearch = StudentManagementUiState(
      activeRole = SchoolRole.TEACHER,
      students = teacherStudents,
      searchQuery = rawStd05.guardianPhone,
    ).filteredStudents
    assertTrue(teacherSearch.isEmpty())
    val teacherGuardianSearch = StudentManagementUiState(
      activeRole = SchoolRole.TEACHER,
      students = teacherStudents,
      searchQuery = rawStd05.guardianName,
    ).filteredStudents
    assertTrue(teacherGuardianSearch.isEmpty())

    // 5. PRINCIPAL, VICE_PRINCIPAL, and ADMIN_STAFF retain full PII access and phone search works
    for (role in listOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.ADMIN_STAFF)) {
      val profileId = env.db.localSchoolDao().getStaffProfileByRole(env.schoolId, role.name)?.id ?: env.principalId
      val listRes = env.studentRepo.observeStudents(env.schoolId, role, profileId).first()
      assertTrue(listRes is LocalRepositoryResult.Success)
      val list = (listRes as LocalRepositoryResult.Success).data
      val std05Model = list.first { it.id == "std_demo_05" }
      assertEquals(rawStd05.dateOfBirthIso, std05Model.dateOfBirthIso)
      assertEquals(rawStd05.guardianName, std05Model.guardianName)
      assertEquals(rawStd05.guardianPhone, std05Model.guardianPhone)
      assertEquals(rawStd05.address, std05Model.address)
      assertEquals("ملاحظة حساسة لا يجب ظهورها للمعلم", std05Model.notes)

      val detailRes = env.studentRepo.getStudentById(env.schoolId, role, profileId, "std_demo_05")
      assertTrue(detailRes is LocalRepositoryResult.Success)
      val detail = (detailRes as LocalRepositoryResult.Success).data
      assertEquals(rawStd05.dateOfBirthIso, detail.dateOfBirthIso)
      assertEquals(rawStd05.guardianName, detail.guardianName)
      assertEquals(rawStd05.guardianPhone, detail.guardianPhone)
      assertEquals(rawStd05.address, detail.address)
      assertEquals("ملاحظة حساسة لا يجب ظهورها للمعلم", detail.notes)

      if (role == SchoolRole.PRINCIPAL) {
        val principalSearch = StudentManagementUiState(
          activeRole = role,
          students = list,
          searchQuery = rawStd05.guardianPhone,
        ).filteredStudents
        assertEquals(listOf("std_demo_05"), principalSearch.map { it.id })
      }
    }

    // 6. Underlying database record keeps original dateOfBirthIso untouched
    val persistedStd05 = env.db.studentDao().getStudentById(env.schoolId, "std_demo_05")!!
    assertEquals(rawStd05.dateOfBirthIso, persistedStd05.dateOfBirthIso)
  }

  @Test
  fun `teacher without valid scope or resolver fails closed on observeStudents and getStudentById`() = runBlocking {
    val env = createSeededEnv()

    // Unlinked / missing profile -> Denied on both reads
    assertTrue(env.studentRepo.observeStudents(env.schoolId, SchoolRole.TEACHER, "non_existent_profile").first() is LocalRepositoryResult.Denied)
    assertTrue(env.studentRepo.getStudentById(env.schoolId, SchoolRole.TEACHER, "non_existent_profile", "std_demo_05") is LocalRepositoryResult.Denied)

    // Null TeacherScopeResolver -> fail-closed Denied on both reads
    val noResolverRepo = StudentManagementRepository(
      schoolDao = env.db.localSchoolDao(),
      structureDao = env.db.schoolStructureDao(),
      studentDao = env.db.studentDao(),
      teacherScopeResolver = null,
    )
    assertTrue(noResolverRepo.observeStudents(env.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID).first() is LocalRepositoryResult.Denied)
    assertTrue(noResolverRepo.getStudentById(env.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID, "std_demo_05") is LocalRepositoryResult.Denied)
  }

  @Test
  fun `diagnostics quick principal actions are visible strictly for PRINCIPAL and diagnostics text cites MIGRATION_7_8`() {
    val sampleSchool = LocalSchoolInfo(
      id = "school_demo_iraq_001",
      code = "IRQ-DEMO-001",
      name = "مدرسة النور التجريبية",
      governorate = "بغداد",
      district = "الكرخ",
      educationDirectorate = "تربية الكرخ",
      stageType = "ابتدائية",
      principalDisplayName = "مدير المدرسة",
      isDemoData = true,
      seedVersion = 1,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L,
    )
    val roleState = androidx.compose.runtime.mutableStateOf(SchoolRole.PRINCIPAL)

    composeRule.setContent {
      IraqiSchoolPlatformTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          LocalAuditSystemTab(
            state = LocalFoundationUiState(
              isLoading = false,
              school = sampleSchool,
              activeSession = LocalSessionSnapshot(activeRole = roleState.value),
            ),
            onSelectRole = {},
            onEditSchoolClick = {},
            onAddYearClick = {},
            onTestGuard = { _, _ -> },
            onOpenLegacyCloudFlow = {},
            onDismissBanner = {},
            selectedSection = SystemWorkspaceSection.DIAGNOSTICS,
            onSelectSection = {},
            showDeveloperTools = true,
          )
        }
      }
    }

    // PRINCIPAL sees quick actions AND updated Schema v9 / MIGRATION_8_9 diagnostics text
    composeRule.onNodeWithTag("action_edit_school_profile").assertIsDisplayed()
    composeRule.onNodeWithTag("action_add_academic_year").assertIsDisplayed()
    composeRule.onNodeWithTag("local_system_list").performScrollToNode(hasTestTag("system_diagnostics_toggle"))
    composeRule.onNodeWithTag("system_diagnostics_toggle").performClick()
    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.waitForIdle()
    composeRule.onNode(hasText("الإصدار 9", substring = true)).assertIsDisplayed()
    composeRule.onNode(hasText("MIGRATION_8_9", substring = true)).assertIsDisplayed()
    composeRule.onNode(hasText("MIGRATION_1_2", substring = true)).assertIsDisplayed()

    // Every non-PRINCIPAL role MUST NOT see quick principal actions
    for (role in SchoolRole.entries.filter { it != SchoolRole.PRINCIPAL }) {
      composeRule.runOnUiThread { roleState.value = role }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("action_edit_school_profile").assertDoesNotExist()
      composeRule.onNodeWithTag("action_add_academic_year").assertDoesNotExist()
    }
  }
}
