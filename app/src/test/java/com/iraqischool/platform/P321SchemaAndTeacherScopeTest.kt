package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolEntity
import com.iraqischool.platform.local.data.db.LocalStaffProfileEntity
import com.iraqischool.platform.local.data.db.LocalTeacherAssignmentEntity
import com.iraqischool.platform.local.data.db.LocalTeacherEntity
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.security.StaffTeacherLinkManager
import com.iraqischool.platform.local.security.TeacherAccessMode
import com.iraqischool.platform.local.security.TeacherAssignmentPair
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeBlockReason
import com.iraqischool.platform.local.security.TeacherScopeResolver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P321SchemaAndTeacherScopeTest {

  private lateinit var context: Context
  private lateinit var db: LocalSchoolDatabase
  private lateinit var linkManager: StaffTeacherLinkManager
  private lateinit var scopeResolver: TeacherScopeResolver
  private lateinit var schoolSeeder: IraqiDemoSchoolSeeder
  private lateinit var p22Seeder: P22AcademicDemoSeeder
  private lateinit var p32Seeder: P32TeacherLinksDemoSeeder

  private val schoolId = IraqiDemoSchoolSeeder.DEMO_SCHOOL_ID
  private val principalId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID
  private val now = 1_700_000_000_000L

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    linkManager = StaffTeacherLinkManager(
      schoolDao = db.localSchoolDao(),
      teacherDao = db.teacherDao(),
      nowEpochMsProvider = { now },
    )
    scopeResolver = TeacherScopeResolver(
      schoolDao = db.localSchoolDao(),
      teacherDao = db.teacherDao(),
    )
    schoolSeeder = IraqiDemoSchoolSeeder(db.localSchoolDao(), { now })
    p22Seeder = P22AcademicDemoSeeder(db.p22SeedDao(), { now })
    p32Seeder = P32TeacherLinksDemoSeeder(db, { now })
  }

  @After
  fun tearDown() {
    db.close()
  }

  private suspend fun seedDemoSchoolAndAcademicData() {
    schoolSeeder.ensureSeeded()
    p22Seeder.ensureSeeded(schoolId)
  }

  // ==================== Seeder Tests ====================

  @Test
  fun `seeder creates explicit links for tchr_demo_01 and tchr_demo_02 idempotently and never touches tchr_demo_03 or tchr_demo_04`() = runBlocking {
    seedDemoSchoolAndAcademicData()

    val first = p32Seeder.ensureSeeded(schoolId)
    assertEquals(1, first.createdProfiles)
    assertEquals(2, first.createdLinks)
    assertTrue(first.completed)

    // Verify explicit links
    val link1 = db.localSchoolDao().getTeacherLinkByProfileId(schoolId, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID)
    assertNotNull(link1)
    assertEquals(P32TeacherLinksDemoSeeder.TEACHER_1_ID, link1?.teacherId)
    assertEquals(principalId, link1?.linkedByProfileId)

    val link2 = db.localSchoolDao().getTeacherLinkByProfileId(schoolId, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID)
    assertNotNull(link2)
    assertEquals(P32TeacherLinksDemoSeeder.TEACHER_2_ID, link2?.teacherId)
    assertEquals(principalId, link2?.linkedByProfileId)

    val profile2 = db.localSchoolDao().getStaffProfileById(schoolId, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID)
    assertNotNull(profile2)
    assertEquals(SchoolRole.TEACHER.name, profile2?.roleName)

    // Never auto-link tchr_demo_03 or tchr_demo_04
    assertNull(db.localSchoolDao().getTeacherLinkByTeacherId(schoolId, "tchr_demo_03"))
    assertNull(db.localSchoolDao().getTeacherLinkByTeacherId(schoolId, "tchr_demo_04"))

    val profilesAfterFirst = db.localSchoolDao().countStaffProfiles(schoolId)
    val linksAfterFirst = db.localSchoolDao().countTeacherLinks(schoolId)
    val auditsAfterFirst = db.localSchoolDao().countAuditLogs(schoolId)

    // Re-running seeder multiple times must not duplicate profiles, links, or audit logs
    repeat(3) {
      val rerun = p32Seeder.ensureSeeded(schoolId)
      assertEquals(0, rerun.createdProfiles)
      assertEquals(0, rerun.createdLinks)
      assertTrue(rerun.completed)
    }

    assertEquals(profilesAfterFirst, db.localSchoolDao().countStaffProfiles(schoolId))
    assertEquals(linksAfterFirst, db.localSchoolDao().countTeacherLinks(schoolId))
    assertEquals(auditsAfterFirst, db.localSchoolDao().countAuditLogs(schoolId))
  }

  @Test
  fun `seeder handles partial data safely without creating wrong links or premature completion marker`() = runBlocking {
    // Only base school exists (no P2.2 teachers yet)
    schoolSeeder.ensureSeeded()

    val partialRun = p32Seeder.ensureSeeded(schoolId)
    assertEquals(0, partialRun.createdProfiles)
    assertEquals(0, partialRun.createdLinks)
    assertFalse(partialRun.completed)
    assertNull(db.localSchoolDao().getSeedMetadata(P32TeacherLinksDemoSeeder.SEED_KEY_P32_V1))
    assertEquals(0, db.localSchoolDao().countTeacherLinks(schoolId))
    assertNull(db.localSchoolDao().getStaffProfileById(schoolId, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID))

    // Insert ONLY tchr_demo_01 — teacher 2 must NOT be created or linked
    db.teacherDao().insertTeacher(
      LocalTeacherEntity(
        id = "tchr_demo_01",
        schoolId = schoolId,
        employeeCode = "TCH-01",
        fullName = "أ. علي الحسيني (تجريبي)",
        specialization = "رياضيات",
        hireDateIso = "2020-01-01",
        employmentStatus = TeacherEmploymentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )

    val halfRun = p32Seeder.ensureSeeded(schoolId)
    assertEquals(0, halfRun.createdProfiles)
    assertEquals(1, halfRun.createdLinks)
    assertFalse(halfRun.completed)
    assertNull(db.localSchoolDao().getSeedMetadata(P32TeacherLinksDemoSeeder.SEED_KEY_P32_V1))
    assertNotNull(db.localSchoolDao().getTeacherLinkByTeacherId(schoolId, "tchr_demo_01"))
    assertNull(db.localSchoolDao().getStaffProfileById(schoolId, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID))

    // Now add tchr_demo_02 — next run finishes cleanly without duplicating link 1
    db.teacherDao().insertTeacher(
      LocalTeacherEntity(
        id = "tchr_demo_02",
        schoolId = schoolId,
        employeeCode = "TCH-02",
        fullName = "أ. زينب التميمي (تجريبي)",
        specialization = "عربي",
        hireDateIso = "2020-01-01",
        employmentStatus = TeacherEmploymentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )

    val finalRun = p32Seeder.ensureSeeded(schoolId)
    assertEquals(1, finalRun.createdProfiles)
    assertEquals(1, finalRun.createdLinks)
    assertTrue(finalRun.completed)
    assertNotNull(db.localSchoolDao().getSeedMetadata(P32TeacherLinksDemoSeeder.SEED_KEY_P32_V1))
    assertEquals(2, db.localSchoolDao().countTeacherLinks(schoolId))
  }

  // ==================== Link Validation & Security Tests ====================

  @Test
  fun `link manager binds profile_demo_teacher and profile_demo_teacher_2 and blocks duplicate principal logically`() = runBlocking {
    seedDemoSchoolAndAcademicData()

    // Logical guard rejects creating a second PRINCIPAL in the same school
    val dupPrincipal = linkManager.canCreateStaffProfile(schoolId, SchoolRole.PRINCIPAL)
    assertTrue(dupPrincipal is LocalRepositoryResult.ValidationError)
    // Multiple TEACHER profiles are allowed logically
    val allowTeacher = linkManager.canCreateStaffProfile(schoolId, SchoolRole.TEACHER)
    assertTrue(allowTeacher is LocalRepositoryResult.Success)

    // Create second teacher profile
    db.localSchoolDao().insertStaffProfile(
      LocalStaffProfileEntity(
        id = P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID,
        schoolId = schoolId,
        roleName = SchoolRole.TEACHER.name,
        displayName = "أ. زينب التميمي (تجريبي)",
        jobTitleAr = "معلمة اللغة العربية",
        isActive = true,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )

    val res1 = linkManager.linkTeacherProfile(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalId,
      targetProfileId = "profile_demo_teacher",
      targetTeacherId = "tchr_demo_01",
    )
    assertTrue(res1 is LocalRepositoryResult.Success)

    val res2 = linkManager.linkTeacherProfile(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalId,
      targetProfileId = "profile_demo_teacher_2",
      targetTeacherId = "tchr_demo_02",
    )
    assertTrue(res2 is LocalRepositoryResult.Success)

    assertEquals(2, db.localSchoolDao().countTeacherLinks(schoolId))
  }

  @Test
  fun `link manager rejects cross-school links, non-TEACHER profiles, archived teachers, and non-PRINCIPAL actors`() = runBlocking {
    seedDemoSchoolAndAcademicData()

    // Second school + teacher in another school
    db.localSchoolDao().insertSchool(
      LocalSchoolEntity(
        id = "school_other",
        code = "IRQ-OTHER",
        name = "مدرسة أخرى",
        governorate = "البصرة",
        district = "المركز",
        educationDirectorate = "تربية البصرة",
        stageType = "MIXED",
        principalDisplayName = "مدير آخر",
        isDemoData = true,
        seedVersion = 1,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )
    db.teacherDao().insertTeacher(
      LocalTeacherEntity(
        id = "tchr_other_school",
        schoolId = "school_other",
        employeeCode = "TCH-OTH-1",
        fullName = "معلم مدرسة أخرى",
        specialization = "علوم",
        hireDateIso = "2020-01-01",
        employmentStatus = TeacherEmploymentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )

    // 1. Cross-school link rejected
    val crossSchool = linkManager.linkTeacherProfile(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalId,
      targetProfileId = "profile_demo_teacher",
      targetTeacherId = "tchr_other_school",
    )
    assertTrue(crossSchool is LocalRepositoryResult.ValidationError)

    // 2. Non-TEACHER profiles rejected
    val nonTeacherRoles = listOf("profile_demo_vice_principal", "profile_demo_admin_staff", "profile_demo_accountant", "profile_demo_tech_admin", principalId)
    for (badProf in nonTeacherRoles) {
      val nonTeacherRes = linkManager.linkTeacherProfile(
        schoolId = schoolId,
        actorRole = SchoolRole.PRINCIPAL,
        actorProfileId = principalId,
        targetProfileId = badProf,
        targetTeacherId = "tchr_demo_01",
      )
      assertTrue("Expected ValidationError for non-TEACHER profile $badProf", nonTeacherRes is LocalRepositoryResult.ValidationError)
    }

    // 3. Archived teacher rejected
    db.teacherDao().setTeacherArchived(schoolId, "tchr_demo_04", archived = true, updatedAt = now + 5)
    val archivedRes = linkManager.linkTeacherProfile(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalId,
      targetProfileId = "profile_demo_teacher",
      targetTeacherId = "tchr_demo_04",
    )
    assertTrue(archivedRes is LocalRepositoryResult.ValidationError)

    // 4. Non-PRINCIPAL actors denied link and unlink
    val nonPrincipals = listOf(
      SchoolRole.VICE_PRINCIPAL to "profile_demo_vice_principal",
      SchoolRole.TEACHER to "profile_demo_teacher",
      SchoolRole.ADMIN_STAFF to "profile_demo_admin_staff",
      SchoolRole.ACCOUNTANT to "profile_demo_accountant",
      SchoolRole.TECH_ADMIN to "profile_demo_tech_admin",
    )
    for ((role, actorId) in nonPrincipals) {
      val deniedLink = linkManager.linkTeacherProfile(
        schoolId = schoolId,
        actorRole = role,
        actorProfileId = actorId,
        targetProfileId = "profile_demo_teacher",
        targetTeacherId = "tchr_demo_01",
      )
      assertTrue("Role $role must be denied linkTeacherProfile", deniedLink is LocalRepositoryResult.Denied)

      val deniedUnlink = linkManager.unlinkTeacherProfile(
        schoolId = schoolId,
        actorRole = role,
        actorProfileId = actorId,
        targetProfileId = "profile_demo_teacher",
      )
      assertTrue("Role $role must be denied unlinkTeacherProfile", deniedUnlink is LocalRepositoryResult.Denied)
    }

    assertEquals(0, db.localSchoolDao().countTeacherLinks(schoolId))
  }

  // ==================== TeacherScopeResolver Tests ====================

  @Test
  fun `resolver grants FullSchoolScope to PRINCIPAL and VICE_PRINCIPAL and no extra permissions to TECH_ADMIN or others`() = runBlocking {
    seedDemoSchoolAndAcademicData()

    val principalScope = scopeResolver.resolve(schoolId, SchoolRole.PRINCIPAL, principalId)
    assertTrue(principalScope is TeacherScope.FullSchoolScope)

    val vpScope = scopeResolver.resolve(schoolId, SchoolRole.VICE_PRINCIPAL, "profile_demo_vice_principal")
    assertTrue(vpScope is TeacherScope.FullSchoolScope)

    for (otherRole in listOf(SchoolRole.TECH_ADMIN, SchoolRole.ACCOUNTANT, SchoolRole.ADMIN_STAFF)) {
      val otherScope = scopeResolver.resolve(schoolId, otherRole, "any_id")
      assertTrue("Role $otherRole must not receive FullSchoolScope or Scoped", otherScope is TeacherScope.RoleWithoutTeacherScope)
    }
  }

  @Test
  fun `resolver returns Scoped READ_WRITE for active linked teacher and isolates past academic years`() = runBlocking {
    seedDemoSchoolAndAcademicData()
    p32Seeder.ensureSeeded(schoolId)

    // Add a past academic year with a historical assignment for tchr_demo_01
    db.localSchoolDao().insertAcademicYear(
      LocalAcademicYearEntity(
        id = "year_past_2024",
        schoolId = schoolId,
        label = "2024-2025",
        startDateIso = "2024-09-21",
        endDateIso = "2025-06-15",
        isCurrent = false,
        isArchived = true,
        createdAtEpochMs = now - 10_000,
      ),
    )
    db.teacherDao().insertAssignment(
      LocalTeacherAssignmentEntity(
        id = "asg_past_01",
        schoolId = schoolId,
        academicYearId = "year_past_2024",
        teacherId = "tchr_demo_01",
        sectionId = "sec_demo_p1_b",
        subjectId = "subj_demo_isl",
        weeklyPeriods = 2,
        createdAtEpochMs = now - 10_000,
      ),
    )

    val scope = scopeResolver.resolve(schoolId, SchoolRole.TEACHER, "profile_demo_teacher")
    assertTrue(scope is TeacherScope.Scoped)
    scope as TeacherScope.Scoped
    assertEquals("tchr_demo_01", scope.linkedTeacherId)
    assertEquals(IraqiDemoSchoolSeeder.DEMO_YEAR_ID, scope.academicYearId)
    assertEquals(setOf("sec_demo_i1_a", "sec_demo_s4_a"), scope.assignedSectionIds)
    assertEquals(setOf("subj_demo_math"), scope.assignedSubjectIds)
    assertEquals(
      setOf(
        TeacherAssignmentPair("sec_demo_i1_a", "subj_demo_math"),
        TeacherAssignmentPair("sec_demo_s4_a", "subj_demo_math"),
      ),
      scope.assignedPairs,
    )
    assertEquals(TeacherAccessMode.READ_WRITE, scope.accessMode)
    assertTrue(scope.canWrite)
    assertFalse(scope.isEmpty)
    // Past year section MUST NOT leak into current year scope
    assertFalse("sec_demo_p1_b" in scope.assignedSectionIds)

    // Explicitly requesting past/archived academic year must fail closed
    val pastReqScope = scopeResolver.resolve(
      schoolId = schoolId,
      actorRole = SchoolRole.TEACHER,
      actorProfileId = "profile_demo_teacher",
      requestedAcademicYearId = "year_past_2024",
    )
    assertTrue(pastReqScope is TeacherScope.EmptyBlockedScope)
    assertEquals(TeacherScopeBlockReason.INVALID_ACADEMIC_YEAR, (pastReqScope as TeacherScope.EmptyBlockedScope).reason)
  }

  @Test
  fun `resolver fails closed for unlinked teacher, blank profileId, archived teacher, and empty assignments`() = runBlocking {
    seedDemoSchoolAndAcademicData()

    // 1. Blank / null actorProfileId
    val nullScope = scopeResolver.resolve(schoolId, SchoolRole.TEACHER, null)
    assertTrue(nullScope is TeacherScope.EmptyBlockedScope)
    assertEquals(TeacherScopeBlockReason.MISSING_PROFILE_ID, (nullScope as TeacherScope.EmptyBlockedScope).reason)

    val blankScope = scopeResolver.resolve(schoolId, SchoolRole.TEACHER, "   ")
    assertTrue(blankScope is TeacherScope.EmptyBlockedScope)
    assertEquals(TeacherScopeBlockReason.MISSING_PROFILE_ID, (blankScope as TeacherScope.EmptyBlockedScope).reason)

    // 2. Unlinked TEACHER profile
    val unlinkedScope = scopeResolver.resolve(schoolId, SchoolRole.TEACHER, "profile_demo_teacher")
    assertTrue(unlinkedScope is TeacherScope.EmptyBlockedScope)
    assertEquals(TeacherScopeBlockReason.LINK_NOT_FOUND, (unlinkedScope as TeacherScope.EmptyBlockedScope).reason)

    // 3. Linked teacher with ZERO assignments in current year -> empty Scoped
    db.teacherDao().insertTeacher(
      LocalTeacherEntity(
        id = "tchr_no_assign",
        schoolId = schoolId,
        employeeCode = "TCH-EMPTY",
        fullName = "معلم بلا إسناد",
        specialization = "فنية",
        hireDateIso = "2023-01-01",
        employmentStatus = TeacherEmploymentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )
    val linkEmptyRes = linkManager.linkTeacherProfile(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalId,
      targetProfileId = "profile_demo_teacher",
      targetTeacherId = "tchr_no_assign",
    )
    assertTrue(linkEmptyRes is LocalRepositoryResult.Success)
    val emptyScope = scopeResolver.resolve(schoolId, SchoolRole.TEACHER, "profile_demo_teacher")
    assertTrue(emptyScope is TeacherScope.Scoped)
    emptyScope as TeacherScope.Scoped
    assertTrue(emptyScope.isEmpty)
    assertTrue(emptyScope.assignedSectionIds.isEmpty())
    assertTrue(emptyScope.assignedSubjectIds.isEmpty())
    assertTrue(emptyScope.assignedPairs.isEmpty())

    // 4. Archived linked teacher -> EmptyBlockedScope (TEACHER_ARCHIVED)
    db.teacherDao().setTeacherArchived(schoolId, "tchr_no_assign", archived = true, updatedAt = now + 10)
    val archivedScope = scopeResolver.resolve(schoolId, SchoolRole.TEACHER, "profile_demo_teacher")
    assertTrue(archivedScope is TeacherScope.EmptyBlockedScope)
    assertEquals(TeacherScopeBlockReason.TEACHER_ARCHIVED, (archivedScope as TeacherScope.EmptyBlockedScope).reason)
  }

  @Test
  fun `resolver returns READ_ONLY Scoped for ON_LEAVE teacher`() = runBlocking {
    seedDemoSchoolAndAcademicData()

    db.localSchoolDao().insertStaffProfile(
      LocalStaffProfileEntity(
        id = "profile_on_leave_teacher",
        schoolId = schoolId,
        roleName = SchoolRole.TEACHER.name,
        displayName = "أ. محمد الدليمي (تجريبي)",
        jobTitleAr = "مدرس لغة إنكليزية",
        isActive = true,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )

    val linkRes = linkManager.linkTeacherProfile(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalId,
      targetProfileId = "profile_on_leave_teacher",
      targetTeacherId = "tchr_demo_03",
    )
    assertTrue(linkRes is LocalRepositoryResult.Success)

    val scope = scopeResolver.resolve(schoolId, SchoolRole.TEACHER, "profile_on_leave_teacher")
    assertTrue(scope is TeacherScope.Scoped)
    scope as TeacherScope.Scoped
    assertEquals("tchr_demo_03", scope.linkedTeacherId)
    assertEquals(TeacherEmploymentStatus.ON_LEAVE, scope.teacherStatus)
    assertEquals(TeacherAccessMode.READ_ONLY, scope.accessMode)
    assertFalse(scope.canWrite)
    assertEquals(setOf("sec_demo_i1_b"), scope.assignedSectionIds)
    assertEquals(setOf("subj_demo_eng"), scope.assignedSubjectIds)
  }
}
