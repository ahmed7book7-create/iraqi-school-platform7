package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.core.sync.DraftEntityType
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.repository.TeacherManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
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
class P22RepositoriesAndRbacTest {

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

  private data class TestStack(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val foundationRepo: LocalSchoolFoundationRepository,
    val schoolRepo: SchoolAdminRepository,
    val teacherRepo: TeacherManagementRepository,
    val studentRepo: StudentManagementRepository,
    val p22Seeder: P22AcademicDemoSeeder,
  )

  private suspend fun createSeededStack(dbName: String = "p22_${System.nanoTime()}.db"): TestStack {
    val db = openDiskDb(dbName)
    val foundationRepo = LocalSchoolFoundationRepository(db.localSchoolDao(), IraqiDemoSchoolSeeder(db.localSchoolDao()))
    val seed = foundationRepo.ensureDemoSchoolSeeded()
    val p22Seeder = P22AcademicDemoSeeder(db.p22SeedDao())
    p22Seeder.ensureSeeded(seed.schoolId)
    P32TeacherLinksDemoSeeder(db).ensureSeeded(seed.schoolId)
    val scopeResolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())
    return TestStack(
      db = db,
      schoolId = seed.schoolId,
      foundationRepo = foundationRepo,
      schoolRepo = SchoolAdminRepository(db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao(), db.studentDao(), teacherScopeResolver = scopeResolver),
      teacherRepo = TeacherManagementRepository(db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao()),
      studentRepo = StudentManagementRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), teacherScopeResolver = scopeResolver),
      p22Seeder = p22Seeder,
    )
  }

  private fun principalId() = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID

  @Test
  fun `P22 academic demo seeder is idempotent across repeated and concurrent invocations`() = runBlocking {
    val db = openDiskDb("p22_seed_${System.nanoTime()}.db")
    val seed = IraqiDemoSchoolSeeder(db.localSchoolDao()).ensureSeeded()
    val p22Seeder = P22AcademicDemoSeeder(db.p22SeedDao())

    assertTrue(p22Seeder.ensureSeeded(seed.schoolId))
    assertFalse(p22Seeder.ensureSeeded(seed.schoolId))

    val concurrent = (1..5).map {
      async(Dispatchers.Default) { p22Seeder.ensureSeeded(seed.schoolId) }
    }.awaitAll()
    assertTrue(concurrent.none { it })

    assertEquals(8, db.schoolStructureDao().observeGradeLevels(seed.schoolId).first().size)
    assertEquals(10, db.schoolStructureDao().observeSections(seed.schoolId).first().size)
    assertEquals(5, db.schoolStructureDao().observeSubjects(seed.schoolId).first().size)
    assertEquals(6, db.teacherDao().observeTeachers(seed.schoolId).first().size)
    assertEquals(13, db.teacherDao().observeAssignments(seed.schoolId).first().size)
    assertEquals(17, db.studentDao().observeStudents(seed.schoolId).first().size)
  }

  @Test
  fun `SchoolAdminRepository supports full CRUD, uniqueness, capacity guard, and referential delete protection`() =
    runBlocking {
      val s = createSeededStack()

      // Duplicate grade rejected
      val dupGrade = s.schoolRepo.createGradeLevel(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "الأول الابتدائي", SchoolStageType.PRIMARY, 1)
      assertTrue(dupGrade is LocalRepositoryResult.ValidationError)

      // Cannot delete seeded grade/section/subject that has linked rows
      assertTrue(s.schoolRepo.deleteGradeLevel(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "grade_demo_p1") is LocalRepositoryResult.ValidationError)
      assertTrue(s.schoolRepo.deleteSection(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "sec_demo_p1_a") is LocalRepositoryResult.ValidationError)
      assertTrue(s.schoolRepo.deleteSubject(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "subj_demo_math") is LocalRepositoryResult.ValidationError)

      // Cannot reduce section capacity below active students (sec_demo_p1_a has 2 active students)
      val badCap = s.schoolRepo.updateSection(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "sec_demo_p1_a", "أ", 1, "قاعة 101")
      assertTrue(badCap is LocalRepositoryResult.ValidationError)

      // Create unlinked grade, section, subject -> archive -> restore -> delete in safe order
      val newGradeRes = s.schoolRepo.createGradeLevel(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "الثاني المتوسط", SchoolStageType.INTERMEDIATE, 5)
      val newGradeId = (newGradeRes as LocalRepositoryResult.Success).data
      assertTrue(s.schoolRepo.updateGradeLevel(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newGradeId, "الثاني المتوسط المطور", SchoolStageType.INTERMEDIATE, 6) is LocalRepositoryResult.Success)

      val newSecRes = s.schoolRepo.createSection(s.schoolId, SchoolRole.PRINCIPAL, principalId(), IraqiDemoSchoolSeeder.DEMO_YEAR_ID, newGradeId, "ج", 25, "قاعة 209")
      val newSecId = (newSecRes as LocalRepositoryResult.Success).data
      // Deleting grade blocked while section exists
      assertTrue(s.schoolRepo.deleteGradeLevel(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newGradeId) is LocalRepositoryResult.ValidationError)
      // Deleting section succeeds, then grade delete succeeds
      assertTrue(s.schoolRepo.deleteSection(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newSecId) is LocalRepositoryResult.Success)
      assertTrue(s.schoolRepo.deleteGradeLevel(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newGradeId) is LocalRepositoryResult.Success)

      val newSubjId = (s.schoolRepo.createSubject(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "الحاسوب", "cs", 2) as LocalRepositoryResult.Success).data
      assertTrue(s.schoolRepo.createSubject(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "حاسوب آخر", "CS", 2) is LocalRepositoryResult.ValidationError)
      assertTrue(s.schoolRepo.setSubjectArchived(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newSubjId, true) is LocalRepositoryResult.Success)
      assertTrue(s.schoolRepo.deleteSubject(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newSubjId) is LocalRepositoryResult.Success)

      // Academic year lifecycle: cannot archive or delete current year
      assertTrue(s.schoolRepo.setAcademicYearArchived(s.schoolId, SchoolRole.PRINCIPAL, principalId(), IraqiDemoSchoolSeeder.DEMO_YEAR_ID, true) is LocalRepositoryResult.ValidationError)
      assertTrue(s.schoolRepo.deleteAcademicYear(s.schoolId, SchoolRole.PRINCIPAL, principalId(), IraqiDemoSchoolSeeder.DEMO_YEAR_ID) is LocalRepositoryResult.ValidationError)

      val seededYear = s.db.localSchoolDao().observeAcademicYears(s.schoolId).first().first { it.id == IraqiDemoSchoolSeeder.DEMO_YEAR_ID }
      val nextStartYear = seededYear.startDateIso.take(4).toInt() + 1
      val nextYearLabel = "$nextStartYear-${nextStartYear + 1}"
      val newYearId = (s.foundationRepo.addAcademicYear(
        s.schoolId,
        SchoolRole.PRINCIPAL,
        principalId(),
        nextYearLabel,
        "$nextStartYear-09-20",
        "${nextStartYear + 1}-06-15",
      ) as LocalRepositoryResult.Success).data.id
      assertTrue(s.schoolRepo.setCurrentAcademicYear(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newYearId) is LocalRepositoryResult.Success)
      assertTrue(s.schoolRepo.setAcademicYearArchived(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newYearId, true) is LocalRepositoryResult.ValidationError)
      // Restore original year as current, then archive and delete unlinked new year
      assertTrue(s.schoolRepo.setCurrentAcademicYear(s.schoolId, SchoolRole.PRINCIPAL, principalId(), IraqiDemoSchoolSeeder.DEMO_YEAR_ID) is LocalRepositoryResult.Success)
      assertTrue(s.schoolRepo.setAcademicYearArchived(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newYearId, true) is LocalRepositoryResult.Success)
      assertTrue(s.schoolRepo.setCurrentAcademicYear(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newYearId) is LocalRepositoryResult.ValidationError)
      assertTrue(s.schoolRepo.setAcademicYearArchived(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newYearId, false) is LocalRepositoryResult.Success)
      assertTrue(s.schoolRepo.deleteAcademicYear(s.schoolId, SchoolRole.PRINCIPAL, principalId(), newYearId) is LocalRepositoryResult.Success)
    }

  @Test
  fun `TeacherManagementRepository handles CRUD, assignments, uniqueness, and delete guard`() = runBlocking {
    val s = createSeededStack()

    val dupCode = s.teacherRepo.createTeacher(
      s.schoolId, SchoolRole.PRINCIPAL, principalId(),
      "tch-demo-01", "معلم مكرر", "رياضيات", "0770", "", "2025-09-01", TeacherEmploymentStatus.ACTIVE,
    )
    assertTrue(dupCode is LocalRepositoryResult.ValidationError)

    val tId = (s.teacherRepo.createTeacher(
      s.schoolId, SchoolRole.PRINCIPAL, principalId(),
      "TCH-999", "أ. حسن الجبوري", "فيزياء", "07711112222", "h@example.invalid", "2024-09-15", TeacherEmploymentStatus.ACTIVE,
    ) as LocalRepositoryResult.Success).data

    assertTrue(
      s.teacherRepo.updateTeacher(
        s.schoolId, SchoolRole.PRINCIPAL, principalId(),
        tId, "TCH-999", "أ. حسن كريم الجبوري", "فيزياء", "07711112222", "", "2024-09-15", TeacherEmploymentStatus.ON_LEAVE,
      ) is LocalRepositoryResult.Success
    )

    val asgId = (s.teacherRepo.assignTeacherToSectionSubject(
      s.schoolId, SchoolRole.PRINCIPAL, principalId(),
      IraqiDemoSchoolSeeder.DEMO_YEAR_ID, tId, "sec_demo_s4_a", "subj_demo_sci", 4,
    ) as LocalRepositoryResult.Success).data

    // Duplicate assignment blocked
    assertTrue(
      s.teacherRepo.assignTeacherToSectionSubject(
        s.schoolId, SchoolRole.PRINCIPAL, principalId(),
        IraqiDemoSchoolSeeder.DEMO_YEAR_ID, tId, "sec_demo_s4_a", "subj_demo_sci", 4,
      ) is LocalRepositoryResult.ValidationError
    )

    // Delete teacher blocked while assignment exists
    assertTrue(s.teacherRepo.deleteTeacher(s.schoolId, SchoolRole.PRINCIPAL, principalId(), tId) is LocalRepositoryResult.ValidationError)

    // Remove assignment -> delete succeeds
    assertTrue(s.teacherRepo.removeAssignment(s.schoolId, SchoolRole.PRINCIPAL, principalId(), asgId) is LocalRepositoryResult.Success)
    assertTrue(s.teacherRepo.deleteTeacher(s.schoolId, SchoolRole.PRINCIPAL, principalId(), tId) is LocalRepositoryResult.Success)
  }

  @Test
  fun `StudentManagementRepository handles CRUD, transfer, capacity guard, and archive lifecycle`() = runBlocking {
    val s = createSeededStack()

    // Create a tiny section with capacity = 1
    val tinySecId = (s.schoolRepo.createSection(
      s.schoolId, SchoolRole.PRINCIPAL, principalId(),
      IraqiDemoSchoolSeeder.DEMO_YEAR_ID, "grade_demo_p6", "محدودة", 1, "قاعة صغيرة",
    ) as LocalRepositoryResult.Success).data

    // Duplicate student code blocked
    val dup = s.studentRepo.createStudent(
      s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin",
      "sec_demo_p6_a", "std-demo-101", "طالب مكرر", StudentGender.MALE, "2014-01-01",
      "ولي أمر", "0780", "بغداد", StudentEnrollmentStatus.ACTIVE, "",
    )
    assertTrue(dup is LocalRepositoryResult.ValidationError)

    // Fill tiny section with 1 student (ADMIN_STAFF is allowed CREATE)
    val stdId = (s.studentRepo.createStudent(
      s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin",
      tinySecId, "STD-900", "مصطفى كامل", StudentGender.MALE, "2014-03-01",
      "كامل حميد", "07809998888", "الكرخ", StudentEnrollmentStatus.ACTIVE, "",
    ) as LocalRepositoryResult.Success).data

    // Enrolling a second student into full section must fail
    assertTrue(
      s.studentRepo.createStudent(
        s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin",
        tinySecId, "STD-901", "آية خالد", StudentGender.FEMALE, "2014-04-01",
        "خالد محمد", "07807776666", "المنصور", StudentEnrollmentStatus.ACTIVE, "",
      ) is LocalRepositoryResult.ValidationError
    )

    // Transferring an existing student into full section must also fail
    assertTrue(
      s.studentRepo.transferStudentToSection(
        s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp",
        "std_demo_04", tinySecId,
      ) is LocalRepositoryResult.ValidationError
    )

    // Transfer out succeeds, freeing capacity
    assertTrue(
      s.studentRepo.transferStudentToSection(
        s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp",
        stdId, "sec_demo_p6_a",
      ) is LocalRepositoryResult.Success
    )
    val moved = s.studentRepo.getStudentById(s.schoolId, SchoolRole.PRINCIPAL, principalId(), stdId) as LocalRepositoryResult.Success
    assertEquals("sec_demo_p6_a", moved.data.sectionId)

    // Archive by VICE_PRINCIPAL allowed; DELETE by VICE_PRINCIPAL denied; DELETE by PRINCIPAL allowed
    assertTrue(s.studentRepo.setStudentArchived(s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp", stdId, true) is LocalRepositoryResult.Success)
    assertTrue(s.studentRepo.deleteStudent(s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp", stdId) is LocalRepositoryResult.Denied)
    assertTrue(s.studentRepo.deleteStudent(s.schoolId, SchoolRole.PRINCIPAL, principalId(), stdId) is LocalRepositoryResult.Success)
  }

  @Test
  fun `Repository RBAC strictly enforces READ and mutation permissions across all 6 roles`() = runBlocking {
    val s = createSeededStack()

    // 1. SCHOOL_MANAGEMENT: all 6 roles can VIEW; only PRINCIPAL can mutate
    for (role in SchoolRole.entries) {
      val actorId = if (role == SchoolRole.TEACHER) P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID else "p_$role"
      val read = s.schoolRepo.observeSchoolAdminSnapshot(s.schoolId, role, actorId).first()
      assertTrue("Expected VIEW allowed for $role on SCHOOL_MANAGEMENT", read is LocalRepositoryResult.Success)
      val create = s.schoolRepo.createGradeLevel(s.schoolId, role, actorId, "صف $role", SchoolStageType.PRIMARY, 20)
      if (role == SchoolRole.PRINCIPAL) {
        assertTrue(create is LocalRepositoryResult.Success)
      } else {
        assertTrue("Expected CREATE denied for $role on SCHOOL_MANAGEMENT", create is LocalRepositoryResult.Denied)
      }
    }

    // 2. TEACHER_MANAGEMENT: TEACHER & ACCOUNTANT denied on VIEW; only PRINCIPAL can mutate
    val teacherViewAllowed = setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.ADMIN_STAFF, SchoolRole.TECH_ADMIN)
    for (role in SchoolRole.entries) {
      val read = s.teacherRepo.observeTeachers(s.schoolId, role).first()
      val single = s.teacherRepo.getTeacherById(s.schoolId, role, "p_$role", "tchr_demo_01")
      if (role in teacherViewAllowed) {
        assertTrue("Expected VIEW allowed for $role on TEACHER_MANAGEMENT", read is LocalRepositoryResult.Success)
        assertTrue(single is LocalRepositoryResult.Success)
      } else {
        assertTrue("Expected VIEW denied for $role on TEACHER_MANAGEMENT", read is LocalRepositoryResult.Denied)
        assertTrue(single is LocalRepositoryResult.Denied)
      }
      val create = s.teacherRepo.createTeacher(
        s.schoolId, role, "p_$role", "TCH-R-${role.ordinal}", "معلم اختبار", "علوم", "", "", "2025-09-01", TeacherEmploymentStatus.ACTIVE,
      )
      if (role == SchoolRole.PRINCIPAL) {
        assertTrue(create is LocalRepositoryResult.Success)
      } else {
        assertTrue("Expected CREATE denied for $role on TEACHER_MANAGEMENT", create is LocalRepositoryResult.Denied)
      }
    }

    // 3. STUDENT_MANAGEMENT: ACCOUNTANT & TECH_ADMIN denied on VIEW; TEACHER read-only; ADMIN_STAFF no archive/delete; VP no delete
    val studentViewAllowed = setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.TEACHER, SchoolRole.ADMIN_STAFF)
    val studentCreateAllowed = setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.ADMIN_STAFF)
    for (role in SchoolRole.entries) {
      val actorId = if (role == SchoolRole.TEACHER) P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID else "p_$role"
      val targetStudentId = if (role == SchoolRole.TEACHER) "std_demo_05" else "std_demo_01"
      val read = s.studentRepo.observeStudents(s.schoolId, role, actorId).first()
      val single = s.studentRepo.getStudentById(s.schoolId, role, actorId, targetStudentId)
      if (role in studentViewAllowed) {
        assertTrue("Expected VIEW allowed for $role on STUDENT_MANAGEMENT", read is LocalRepositoryResult.Success)
        assertTrue(single is LocalRepositoryResult.Success)
      } else {
        assertTrue("Expected VIEW denied for $role on STUDENT_MANAGEMENT", read is LocalRepositoryResult.Denied)
        assertTrue(single is LocalRepositoryResult.Denied)
      }

      val create = s.studentRepo.createStudent(
        s.schoolId, role, "p_$role", "sec_demo_p1_b", "STD-R-${role.ordinal}", "طالب اختبار",
        StudentGender.MALE, "2019-01-01", "ولي أمر", "", "", StudentEnrollmentStatus.ACTIVE, "",
      )
      if (role in studentCreateAllowed) {
        assertTrue("Expected CREATE allowed for $role on STUDENT_MANAGEMENT", create is LocalRepositoryResult.Success)
      } else {
        assertTrue("Expected CREATE denied for $role on STUDENT_MANAGEMENT", create is LocalRepositoryResult.Denied)
      }

      val archive = s.studentRepo.setStudentArchived(s.schoolId, role, "p_$role", "std_demo_02", false)
      if (role == SchoolRole.PRINCIPAL || role == SchoolRole.VICE_PRINCIPAL) {
        assertTrue(archive is LocalRepositoryResult.Success)
      } else {
        assertTrue("Expected ARCHIVE denied for $role on STUDENT_MANAGEMENT", archive is LocalRepositoryResult.Denied)
      }

      val delete = s.studentRepo.deleteStudent(s.schoolId, role, "p_$role", "missing_id")
      if (role == SchoolRole.PRINCIPAL) {
        assertTrue(delete is LocalRepositoryResult.NotFound)
      } else {
        assertTrue("Expected DELETE denied for $role on STUDENT_MANAGEMENT", delete is LocalRepositoryResult.Denied)
      }
    }
  }

  @Test
  fun `P22 data survives close-reopen, role switching, and purging DraftDatabase`() = runBlocking {
    val dbName = "p22_persist_${System.nanoTime()}.db"
    val s1 = createSeededStack(dbName)
    val createdTeacherId = (s1.teacherRepo.createTeacher(
      s1.schoolId, SchoolRole.PRINCIPAL, principalId(),
      "TCH-PERSIST", "أ. عمر البصري", "تاريخ", "07799990000", "", "2023-09-01", TeacherEmploymentStatus.ACTIVE,
    ) as LocalRepositoryResult.Success).data
    val createdStudentId = (s1.studentRepo.createStudent(
      s1.schoolId, SchoolRole.PRINCIPAL, principalId(),
      "sec_demo_p1_a", "STD-PERSIST", "زينب علي", StudentGender.FEMALE, "2019-02-02",
      "علي حسين", "07811112222", "البصرة", StudentEnrollmentStatus.ACTIVE, "",
    ) as LocalRepositoryResult.Success).data

    // Read under a denied role (ACCOUNTANT) and confirm it does NOT wipe anything
    assertTrue(s1.studentRepo.observeStudents(s1.schoolId, SchoolRole.ACCOUNTANT).first() is LocalRepositoryResult.Denied)
    s1.db.close()

    // Purge DraftDatabase completely
    val context = ApplicationProvider.getApplicationContext<Context>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { storeScope = it }
    val sessionStore = createTempSessionStore(tempFolder.root, scope)
    sessionStore.setSharedDeviceMode(false)
    val dDb = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { draftDb = it }
    val draftRepo = DraftRepository(dDb.draftDao(), TestAesGcmDraftCipher(), sessionStore)
    draftRepo.createDraft("uid_1", s1.schoolId, IraqiDemoSchoolSeeder.DEMO_YEAR_ID, DraftEntityType.TASK_DRAFT, "{}")
    draftRepo.purgeAllDrafts()
    assertEquals(0, draftRepo.countUnsyncedDrafts(null))

    // Reopen LocalSchoolDatabase and verify everything persisted
    val db2 = openDiskDb(dbName)
    val p22Seeder2 = P22AcademicDemoSeeder(db2.p22SeedDao())
    assertFalse("Seeder must not duplicate or overwrite on reopen", p22Seeder2.ensureSeeded(s1.schoolId))

    val teacherRepo2 = TeacherManagementRepository(db2.localSchoolDao(), db2.schoolStructureDao(), db2.teacherDao())
    val studentRepo2 = StudentManagementRepository(db2.localSchoolDao(), db2.schoolStructureDao(), db2.studentDao())

    assertTrue(teacherRepo2.getTeacherById(s1.schoolId, SchoolRole.PRINCIPAL, principalId(), createdTeacherId) is LocalRepositoryResult.Success)
    assertTrue(studentRepo2.getStudentById(s1.schoolId, SchoolRole.PRINCIPAL, principalId(), createdStudentId) is LocalRepositoryResult.Success)
    assertEquals(7, db2.teacherDao().observeTeachers(s1.schoolId).first().size)
    assertEquals(18, db2.studentDao().observeStudents(s1.schoolId).first().size)
  }
}
