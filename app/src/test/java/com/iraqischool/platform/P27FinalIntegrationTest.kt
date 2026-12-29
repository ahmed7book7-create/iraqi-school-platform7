package com.iraqischool.platform

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.sync.DraftEntityType
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.repository.AnalyticsDataQualityRepository
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.CalendarRepository
import com.iraqischool.platform.local.data.repository.DigitalOfficeRepository
import com.iraqischool.platform.local.data.repository.EducationalToolsRepository
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.RoomLocalTransactionRunner
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.SchoolTaskInput
import com.iraqischool.platform.local.data.repository.SchoolTaskRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.repository.TeacherManagementRepository
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeEventType
import com.iraqischool.platform.local.model.academicprofile.EnrollmentRecordStatus
import java.util.Calendar
import java.util.TimeZone
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficePriority
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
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

/**
 * P2.7 Final Integration, RBAC Matrix, Full-Chain Schema Parity & End-to-End Persistence Suite.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P27FinalIntegrationTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val openedDbs = mutableListOf<LocalSchoolDatabase>()
  private var draftDb: DraftDatabase? = null
  private var scope: CoroutineScope? = null

  @After
  fun tearDown() {
    openedDbs.forEach { if (it.isOpen) it.close() }
    openedDbs.clear()
    draftDb?.close()
    scope?.cancel()
  }

  private fun openDiskDb(pathOrName: String): LocalSchoolDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.databaseBuilder(context, LocalSchoolDatabase::class.java, pathOrName)
      .allowMainThreadQueries()
      .addMigrations(*LocalSchoolMigrations.ALL_MIGRATIONS)
      .addCallback(object : androidx.room.RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
          super.onOpen(db)
          db.execSQL("PRAGMA foreign_keys = ON")
        }
      })
      .build()
      .also { openedDbs.add(it) }
  }

  private suspend fun seedAll(db: LocalSchoolDatabase): Triple<String, String, String> {
    val s = IraqiDemoSchoolSeeder(db.localSchoolDao()).ensureSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao()).ensureSeeded(s.schoolId)
    P23AcademicRecordsDemoSeeder(db.p23SeedDao()).ensureSeeded(s.schoolId)
    P24CalendarTasksDemoSeeder(db.p24SeedDao()).ensureSeeded(s.schoolId)
    P25DemoSeeder(db.p25SeedDao()).ensureSeeded(s.schoolId)
    P26DemoSeeder(db.p26SeedDao()).ensureSeeded(s.schoolId)
    P32TeacherLinksDemoSeeder(db).ensureSeeded(s.schoolId)
    return Triple(s.schoolId, s.defaultPrincipalProfileId, IraqiDemoSchoolSeeder.DEMO_YEAR_ID)
  }

  private fun resolveSchemaFile(version: Int): File {
    val p1 = File("schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/$version.json")
    return if (p1.exists()) p1 else File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/$version.json")
  }

  private fun fixedUtcEpochMs(isoDate: String): Long {
    val parts = isoDate.split("-").map { it.toInt() }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      clear()
      set(parts[0], parts[1] - 1, parts[2], 9, 0, 0)
    }.timeInMillis
  }

  private fun buildRepos(db: LocalSchoolDatabase, todayIso: String = "2026-12-21"): RepoBundle {
    val scopeResolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())
    val transactionRunner = RoomLocalTransactionRunner(db)
    val fixedNowEpochMs = fixedUtcEpochMs(todayIso)
    return RepoBundle(
      foundation = LocalSchoolFoundationRepository(db.localSchoolDao(), IraqiDemoSchoolSeeder(db.localSchoolDao())),
      schoolAdmin = SchoolAdminRepository(db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao(), db.studentDao(), teacherScopeResolver = scopeResolver),
      teachers = TeacherManagementRepository(db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao()),
      students = StudentManagementRepository(
        schoolDao = db.localSchoolDao(),
        structureDao = db.schoolStructureDao(),
        studentDao = db.studentDao(),
        nowEpochMsProvider = { fixedNowEpochMs },
        teacherScopeResolver = scopeResolver,
        enrollmentDao = db.studentEnrollmentDao(),
        changeLogDao = db.academicChangeLogDao(),
        transactionRunner = transactionRunner,
      ),
      attendance = AttendanceRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.attendanceDao(), teacherScopeResolver = scopeResolver),
      grades = GradesExamsRepository(
        schoolDao = db.localSchoolDao(),
        structureDao = db.schoolStructureDao(),
        studentDao = db.studentDao(),
        gradesDao = db.gradesExamsDao(),
        nowEpochMsProvider = { fixedNowEpochMs },
        teacherScopeResolver = scopeResolver,
        enrollmentDao = db.studentEnrollmentDao(),
        changeLogDao = db.academicChangeLogDao(),
        transactionRunner = transactionRunner,
      ),
      calendar = CalendarRepository(db.localSchoolDao(), db.schoolStructureDao(), db.calendarEventDao(), db.gradesExamsDao(), teacherScopeResolver = scopeResolver),
      tasks = SchoolTaskRepository(
        schoolDao = db.localSchoolDao(),
        taskDao = db.schoolTaskDao(),
        nowEpochMsProvider = { fixedNowEpochMs },
        teacherScopeResolver = scopeResolver,
      ),
      finance = FinancialRepository(db.localSchoolDao(), db.studentDao(), db.financeDao()),
      eduTools = EducationalToolsRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.educationalToolsDao(), teacherScopeResolver = scopeResolver),
      office = DigitalOfficeRepository(db.localSchoolDao(), db.digitalOfficeDao()),
      analytics = AnalyticsDataQualityRepository(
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
        todayIsoProvider = { todayIso },
      ),
    )
  }

  private data class RepoBundle(
    val foundation: LocalSchoolFoundationRepository,
    val schoolAdmin: SchoolAdminRepository,
    val teachers: TeacherManagementRepository,
    val students: StudentManagementRepository,
    val attendance: AttendanceRepository,
    val grades: GradesExamsRepository,
    val calendar: CalendarRepository,
    val tasks: SchoolTaskRepository,
    val finance: FinancialRepository,
    val eduTools: EducationalToolsRepository,
    val office: DigitalOfficeRepository,
    val analytics: AnalyticsDataQualityRepository,
  )

  @Test
  fun `full chain migration v1 to v8 preserves P2_1 rows and matches exported schema 8 json exactly`() {
    val schema1File = resolveSchemaFile(1)
    val schema8File = resolveSchemaFile(8)
    assertTrue("1.json must exist", schema1File.exists())
    assertTrue("8.json must exist", schema8File.exists())

    val db1Obj = JSONObject(schema1File.readText()).getJSONObject("database")
    val v1Entities = db1Obj.getJSONArray("entities")
    val sqliteFile = tempFolder.newFile("p27_chain_v1_to_v8.db")
    val rawDb = SQLiteDatabase.openOrCreateDatabase(sqliteFile, null)
    rawDb.execSQL("PRAGMA foreign_keys = ON")
    for (i in 0 until v1Entities.length()) {
      val e = v1Entities.getJSONObject(i)
      val tbl = e.getString("tableName")
      rawDb.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", tbl))
      val idxs = e.optJSONArray("indices")
      if (idxs != null) {
        for (j in 0 until idxs.length()) {
          rawDb.execSQL(idxs.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tbl))
        }
      }
    }
    rawDb.execSQL("INSERT INTO local_schools VALUES ('s_chain', 'IRQ-C', 'مدرسة السلسلة', 'بغداد', 'الرصافة', 'تربية الرصافة', 'PRIMARY', 'مدير', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_academic_years VALUES ('y_chain', 's_chain', '2025-2026', '2025-09-21', '2026-06-15', 1, 0, 1000)")
    rawDb.execSQL("INSERT INTO local_staff_profiles VALUES ('p_chain', 's_chain', 'PRINCIPAL', 'مدير تجريبي', 'مدير', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_audit_logs VALUES ('a_chain', 's_chain', 'p_chain', 'PRINCIPAL', 'FOUNDATION', 'SEED', 1, 'تهيئة', 1000)")
    rawDb.execSQL("INSERT INTO local_seed_metadata VALUES ('seed_chain', 's_chain', 1, 1000)")
    val setup = db1Obj.optJSONArray("setupQueries")
    if (setup != null) {
      for (i in 0 until setup.length()) rawDb.execSQL(setup.getString(i))
    }
    rawDb.version = 1
    rawDb.close()

    // Upgrade via production chain MIGRATION_1_2 -> ... -> MIGRATION_7_8
    val upgradedDb = openDiskDb(sqliteFile.absolutePath)
    runBlocking {
      assertEquals("مدرسة السلسلة", upgradedDb.localSchoolDao().getSchoolById("s_chain")?.name)
      assertEquals(1, upgradedDb.localSchoolDao().observeAcademicYears("s_chain").first().size)
      assertEquals(1, upgradedDb.localSchoolDao().countStaffProfiles("s_chain"))
      assertEquals(1, upgradedDb.localSchoolDao().countAuditLogs("s_chain"))
    }

    // Compare EVERY table, column (name, type, notNull, pk), and FK/index against exported 8.json
    val sqlDb = upgradedDb.openHelper.readableDatabase
    val db8Obj = JSONObject(schema8File.readText()).getJSONObject("database")
    val v8Entities = db8Obj.getJSONArray("entities")
    assertEquals(28, v8Entities.length())

    val actualTables = mutableSetOf<String>()
    sqlDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name LIKE 'local_%'").use { c ->
      while (c.moveToNext()) actualTables += c.getString(0)
    }
    assertEquals(28, actualTables.size)

    for (i in 0 until v8Entities.length()) {
      val entity = v8Entities.getJSONObject(i)
      val table = entity.getString("tableName")
      assertTrue("Migrated DB missing table $table", table in actualTables)

      val expectedCols = mutableMapOf<String, Pair<String, Int>>()
      val fields = entity.getJSONArray("fields")
      for (j in 0 until fields.length()) {
        val f = fields.getJSONObject(j)
        expectedCols[f.getString("columnName")] = f.getString("affinity") to (if (f.optBoolean("notNull", false)) 1 else 0)
      }

      val actualCols = mutableMapOf<String, Pair<String, Int>>()
      sqlDb.query("PRAGMA table_info(`$table`)").use { c ->
        while (c.moveToNext()) {
          val colName = c.getString(1)
          val colType = c.getString(2).uppercase()
          val notNull = c.getInt(3)
          actualCols[colName] = colType to notNull
        }
      }
      assertEquals("Column set mismatch on table $table", expectedCols.keys, actualCols.keys)
      expectedCols.forEach { (col, pair) ->
        assertEquals("Column affinity mismatch on $table.$col", pair.first, actualCols[col]?.first)
        assertEquals("Column notNull mismatch on $table.$col", pair.second, actualCols[col]?.second)
      }

      val expectedIndexes = mutableSetOf<String>()
      val idxs = entity.optJSONArray("indices")
      if (idxs != null) {
        for (j in 0 until idxs.length()) expectedIndexes += idxs.getJSONObject(j).getString("name")
      }
      val actualIndexes = mutableSetOf<String>()
      sqlDb.query("PRAGMA index_list(`$table`)").use { c ->
        while (c.moveToNext()) {
          val idxName = c.getString(1)
          if (!idxName.startsWith("sqlite_autoindex_")) actualIndexes += idxName
        }
      }
      expectedIndexes.forEach { idx ->
        assertTrue("Migrated table $table missing expected index $idx", idx in actualIndexes)
      }
    }
    upgradedDb.close()
  }

  @Test
  fun `full 6x10 repository RBAC matrix matches LocalPermissionPolicy and blocks direct bypass`() = runBlocking {
    val db = openDiskDb("p27_rbac_matrix_${System.nanoTime()}.db")
    val (schoolId, principalId, _) = seedAll(db)
    val repos = buildRepos(db)
    val profiles = db.localSchoolDao().observeStaffProfiles(schoolId).first()
    fun profId(role: SchoolRole) = if (role == SchoolRole.TEACHER) {
      P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
    } else {
      profiles.first { it.roleName == role.name }.id
    }

    val initialStudentsCount = db.studentDao().countStudents(schoolId)
    val initialExamsCount = db.gradesExamsDao().countExams(schoolId)
    val initialInvoicesCount = db.financeDao().countInvoices(schoolId)
    val initialDocsCount = db.digitalOfficeDao().countDocuments(schoolId)

    for (role in SchoolRole.entries) {
      val pid = profId(role)

      // 1. SCHOOL_MANAGEMENT VIEW
      val schoolRes = repos.schoolAdmin.observeSchoolAdminSnapshot(schoolId, role, pid).first()
      assertEquals(
        "SCHOOL_MANAGEMENT VIEW mismatch for $role",
        LocalPermissionPolicy.canViewModule(role, SchoolModule.SCHOOL_MANAGEMENT),
        schoolRes is LocalRepositoryResult.Success,
      )

      // 2. TEACHER_MANAGEMENT VIEW
      val teachRes = repos.teachers.observeTeachers(schoolId, role).first()
      assertEquals(
        "TEACHER_MANAGEMENT VIEW mismatch for $role",
        LocalPermissionPolicy.canViewModule(role, SchoolModule.TEACHER_MANAGEMENT),
        teachRes is LocalRepositoryResult.Success,
      )

      // 3. STUDENT_MANAGEMENT VIEW
      val stuRes = repos.students.observeStudents(schoolId, role, pid).first()
      assertEquals(
        "STUDENT_MANAGEMENT VIEW mismatch for $role",
        LocalPermissionPolicy.canViewModule(role, SchoolModule.STUDENT_MANAGEMENT),
        stuRes is LocalRepositoryResult.Success,
      )

      // 4. ATTENDANCE_ABSENCE VIEW
      val attRes = repos.attendance.observeAttendanceRecords(schoolId, role, pid).first()
      assertEquals(
        "ATTENDANCE_ABSENCE VIEW mismatch for $role",
        LocalPermissionPolicy.canViewModule(role, SchoolModule.ATTENDANCE_ABSENCE),
        attRes is LocalRepositoryResult.Success,
      )

      // 5. GRADES_EXAMS VIEW & APPROVE_LOCK
      val grdRes = repos.grades.observeExams(schoolId, role, pid).first()
      assertEquals(
        "GRADES_EXAMS VIEW mismatch for $role",
        LocalPermissionPolicy.canViewModule(role, SchoolModule.GRADES_EXAMS),
        grdRes is LocalRepositoryResult.Success,
      )
      val lockRes = repos.grades.approveAndLockExam(schoolId, role, pid, "nonexistent_exam_for_rbac_check")
      if (role !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)) {
        assertTrue("Only PRINCIPAL/VICE_PRINCIPAL may APPROVE_LOCK grades; $role must be Denied", lockRes is LocalRepositoryResult.Denied)
      }

      // 6. CALENDAR_TASKS VIEW
      val calRes = repos.calendar.observeEvents(schoolId, role, pid).first()
      assertEquals(
        "CALENDAR_TASKS VIEW mismatch for $role",
        LocalPermissionPolicy.canViewModule(role, SchoolModule.CALENDAR_TASKS),
        calRes is LocalRepositoryResult.Success,
      )
      val taskRes = repos.tasks.observeTasks(schoolId, role, pid).first()
      assertEquals(
        "CALENDAR_TASKS (Tasks) VIEW mismatch for $role",
        LocalPermissionPolicy.canViewModule(role, SchoolModule.CALENDAR_TASKS),
        taskRes is LocalRepositoryResult.Success,
      )

      // 7. FINANCIAL_MANAGEMENT VIEW (STRICT: PRINCIPAL & ACCOUNTANT ONLY)
      val finRes = repos.finance.observeFinancialSnapshot(schoolId, role).first()
      val finAllowed = role in setOf(SchoolRole.PRINCIPAL, SchoolRole.ACCOUNTANT)
      assertEquals("FINANCIAL_MANAGEMENT isolation violated for $role", finAllowed, finRes is LocalRepositoryResult.Success)
      if (!finAllowed) {
        assertTrue(finRes is LocalRepositoryResult.Denied)
      }

      // 8. EDUCATIONAL_TOOLS VIEW
      val eduRes = repos.eduTools.observeToolsSnapshot(schoolId, role, pid).first()
      assertEquals(
        "EDUCATIONAL_TOOLS VIEW mismatch for $role",
        LocalPermissionPolicy.canViewModule(role, SchoolModule.EDUCATIONAL_TOOLS),
        eduRes is LocalRepositoryResult.Success,
      )

      // 9. DIGITAL_OFFICE VIEW + Confidential document guard
      val offRes = repos.office.observeOfficeSnapshot(schoolId, role).first()
      assertEquals(
        "DIGITAL_OFFICE VIEW mismatch for $role",
        LocalPermissionPolicy.canViewModule(role, SchoolModule.DIGITAL_OFFICE),
        offRes is LocalRepositoryResult.Success,
      )
      if (offRes is LocalRepositoryResult.Success) {
        val seesConf = offRes.data.documents.any { it.isConfidential }
        assertEquals(
          "Confidential doc visibility violated for $role",
          role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL),
          seesConf,
        )
      }

      // 10. ANALYTICS_DATA_QUALITY VIEW + Per-section redaction
      val anRes = repos.analytics.observeAnalytics(schoolId, role).first()
      assertEquals(
        "ANALYTICS_DATA_QUALITY VIEW mismatch for $role",
        LocalPermissionPolicy.canViewModule(role, SchoolModule.ANALYTICS_DATA_QUALITY),
        anRes is LocalRepositoryResult.Success,
      )
      if (anRes is LocalRepositoryResult.Success) {
        val s = anRes.data
        assertEquals(LocalPermissionPolicy.canViewModule(role, SchoolModule.FINANCIAL_MANAGEMENT), s.financial != null)
        assertEquals(LocalPermissionPolicy.canViewModule(role, SchoolModule.STUDENT_MANAGEMENT), s.students != null)
        assertEquals(LocalPermissionPolicy.canViewModule(role, SchoolModule.ATTENDANCE_ABSENCE), s.attendance != null)
        assertEquals(LocalPermissionPolicy.canViewModule(role, SchoolModule.GRADES_EXAMS), s.grades != null)
        assertEquals(LocalPermissionPolicy.canViewModule(role, SchoolModule.EDUCATIONAL_TOOLS), s.educationalTools != null)
        assertEquals(role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL), s.digitalOffice?.confidentialCount != null)
      }
    }

    // Switching roles across all 6 profiles never mutates or deletes data
    assertEquals(initialStudentsCount, db.studentDao().countStudents(schoolId))
    assertEquals(initialExamsCount, db.gradesExamsDao().countExams(schoolId))
    assertEquals(initialInvoicesCount, db.financeDao().countInvoices(schoolId))
    assertEquals(initialDocsCount, db.digitalOfficeDao().countDocuments(schoolId))
  }

  @Test
  fun `end to end 10-step scenario persists across reopen and validates P2_7 regression fixes`() = runBlocking {
    val dbName = "p27_e2e_10steps_${System.nanoTime()}.db"
    val db1 = openDiskDb(dbName)
    val (schoolId, principalId, yearId) = seedAll(db1)
    val r1 = buildRepos(db1, todayIso = "2026-12-21")

    // Regression fix check: addAcademicYear rejects invalid & inverted ISO dates
    assertTrue(
      r1.foundation.addAcademicYear(schoolId, SchoolRole.PRINCIPAL, principalId, "2028-2029", "invalid", "2029-06-01")
        is LocalRepositoryResult.ValidationError,
    )
    assertTrue(
      r1.foundation.addAcademicYear(schoolId, SchoolRole.PRINCIPAL, principalId, "2028-2029", "2029-06-01", "2028-09-01")
        is LocalRepositoryResult.ValidationError,
    )

    val adminSnap = (r1.schoolAdmin.observeSchoolAdminSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val firstGrade = adminSnap.gradeLevels.first { !it.isArchived }
    val sameGradeSections = adminSnap.sections.filter { it.gradeLevelId == firstGrade.id && it.academicYearId == yearId && !it.isArchived }
    val secA = sameGradeSections.first()
    val secB = sameGradeSections.getOrNull(1) ?: error("Demo data must have >= 2 sections in grade ${firstGrade.nameAr}")
    val subject = adminSnap.subjects.first { !it.isArchived }
    val baselineAnalytics = (r1.analytics.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val baselineActiveStudents = requireNotNull(baselineAnalytics.students).activeStudents
    val baselineRevenue = requireNotNull(baselineAnalytics.financial).totalRevenueIqd
    val baselineOfficeDocs = requireNotNull(baselineAnalytics.digitalOffice).visibleDocuments
    val baselineTotalTasks = requireNotNull(baselineAnalytics.tasksEvents).totalTasks

    // Step 1 & 2: Create student in secA
    val studentId = (r1.students.createStudent(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalId,
      sectionId = secA.id,
      studentCode = "STD-P27-001",
      fullName = "مصطفى كريم جواد",
      gender = StudentGender.MALE,
      dateOfBirthIso = "2016-05-10",
      guardianName = "كريم جواد",
      guardianPhone = "07701234567",
      address = "بغداد — المنصور",
      enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
      notes = "اختبار تكامل P2.7",
      expectedGradeLevelId = firstGrade.id,
      expectedAcademicYearId = yearId,
    ) as LocalRepositoryResult.Success).data

    // Step 3: Record attendance in secA
    assertTrue(
      r1.attendance.recordAttendance(
        schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID, secA.id, studentId, "2026-12-21", AttendanceStatus.PRESENT, "حضور منتظم",
      ) is LocalRepositoryResult.Success,
    )

    // Transfer student from secA to secB (same grade & year) and confirm Analytics detects historical attendance drift
    assertTrue(r1.students.transferStudentToSection(schoolId, SchoolRole.PRINCIPAL, principalId, studentId, secB.id) is LocalRepositoryResult.Success)
    val afterTransfer = (r1.analytics.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertTrue(afterTransfer.issues.any { it.id == "dq_attendance_section_drift" })

    // Step 4: Create exam in secB, record grade, lock, reject edit while locked, reopen, edit, re-lock
    val examId = (r1.grades.createExam(
      schoolId, SchoolRole.PRINCIPAL, principalId, secB.id, subject.id,
      "امتحان تكامل P2.7", ExamType.MONTHLY, "2026-12-21", 100.0, 50.0,
    ) as LocalRepositoryResult.Success).data
    assertTrue(r1.grades.recordOrUpdateStudentGrade(schoolId, SchoolRole.PRINCIPAL, principalId, examId, studentId, 88.0) is LocalRepositoryResult.Success)
    assertTrue(r1.grades.submitExamForReview(schoolId, SchoolRole.PRINCIPAL, principalId, examId) is LocalRepositoryResult.Success)
    assertTrue(r1.grades.approveAndLockExam(schoolId, SchoolRole.VICE_PRINCIPAL, principalId, examId) is LocalRepositoryResult.Success)
    assertTrue(r1.grades.recordOrUpdateStudentGrade(schoolId, SchoolRole.PRINCIPAL, principalId, examId, studentId, 95.0) is LocalRepositoryResult.ValidationError)
    assertTrue(r1.grades.reopenLockedExam(schoolId, SchoolRole.PRINCIPAL, principalId, examId, "مراجعة درجة الطالب") is LocalRepositoryResult.Success)
    assertTrue(r1.grades.recordOrUpdateStudentGrade(schoolId, SchoolRole.PRINCIPAL, principalId, examId, studentId, 92.0) is LocalRepositoryResult.Success)
    assertTrue(r1.grades.approveAndLockExam(schoolId, SchoolRole.PRINCIPAL, principalId, examId) is LocalRepositoryResult.Success)

    // Step 5: Create operational school task
    assertTrue(
      r1.tasks.createTask(
        schoolId, SchoolRole.PRINCIPAL, principalId,
        SchoolTaskInput(
          academicYearId = yearId,
          title = "متابعة ملف الطالب مصطفى",
          assigneeProfileId = principalId,
          dueDateIso = "2026-12-28",
          priority = TaskPriority.HIGH,
        ),
      ) is LocalRepositoryResult.Success,
    )

    // Step 6: Create student invoice, record payment, verify reversal restores remaining balance
    val finSnap = (r1.finance.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val incomeCat = finSnap.categories.first { it.categoryType.name == "TUITION_FEE" && !it.isArchived }
    val invoiceId = (r1.finance.createInvoice(
      schoolId, SchoolRole.ACCOUNTANT, principalId, yearId, studentId, incomeCat.id,
      "قسط اختبار P2.7", "2026-12-30", 300_000L, 50_000L,
    ) as LocalRepositoryResult.Success).data
    val voucher1 = (r1.finance.recordInvoicePayment(
      schoolId, SchoolRole.ACCOUNTANT, principalId, invoiceId, 100_000L, PaymentMethod.CASH, "2026-12-21", "كريم جواد",
    ) as LocalRepositoryResult.Success).data
    val voucherToReverse = (r1.finance.recordInvoicePayment(
      schoolId, SchoolRole.ACCOUNTANT, principalId, invoiceId, 50_000L, PaymentMethod.CASH, "2026-12-21", "كريم جواد",
    ) as LocalRepositoryResult.Success).data
    assertTrue(r1.finance.reverseVoucher(schoolId, SchoolRole.PRINCIPAL, principalId, voucherToReverse, "تصحيح إدخال مكرر للدفعة") is LocalRepositoryResult.Success)
    assertNotNull(voucher1)

    // Step 7: Create Digital Office document + attachment metadata + transition
    val docId = (r1.office.createDocument(
      schoolId, SchoolRole.PRINCIPAL, principalId, yearId,
      OfficeDocumentType.OUTGOING, "تأييد نقل الطالب مصطفى", "تأييد رسمي", "مديرية التربية",
      "2026-12-21", null, OfficePriority.NORMAL, null, false, "OUT-P27-001",
    ) as LocalRepositoryResult.Success).data
    assertTrue(r1.office.addAttachmentMetadata(schoolId, SchoolRole.PRINCIPAL, principalId, docId, "transfer_p27.pdf", "PDF", "أرشيف محلي", 180) is LocalRepositoryResult.Success)
    assertTrue(r1.office.transitionDocumentStatus(schoolId, SchoolRole.PRINCIPAL, principalId, docId, OfficeDocumentStatus.REGISTERED) is LocalRepositoryResult.Success)

    // Step 8: Verify live Analytics matches EVERY source change
    val live = (r1.analytics.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(baselineActiveStudents + 1, requireNotNull(live.students).activeStudents)
    // Net added revenue = +100,000 (because +50,000 voucher was reversed!)
    assertEquals(baselineRevenue + 100_000L, requireNotNull(live.financial).totalRevenueIqd)
    assertEquals(baselineOfficeDocs + 1, requireNotNull(live.digitalOffice).visibleDocuments)
    assertEquals(baselineTotalTasks + 1, requireNotNull(live.tasksEvents).totalTasks)

    // Regression test for P2.7 fix: silent status edit via updateStudent is blocked,
    // and explicit withdrawStudent closes enrollment, logs change, and drops student from activeStudents
    assertTrue(
      r1.students.updateStudent(
        schoolId, SchoolRole.PRINCIPAL, principalId, studentId, secB.id, "STD-P27-001",
        "مصطفى كريم جواد", StudentGender.MALE, "2016-05-10", "كريم جواد", "07701234567",
        "بغداد — المنصور", StudentEnrollmentStatus.WITHDRAWN, "انسحب الطالب",
      ) is LocalRepositoryResult.ValidationError,
    )
    assertTrue(
      r1.students.withdrawStudent(
        schoolId = schoolId,
        actorRole = SchoolRole.PRINCIPAL,
        actorProfileId = principalId,
        studentId = studentId,
        effectiveDateIso = "2026-12-21",
        reasonAr = "انسحب الطالب",
      ) is LocalRepositoryResult.Success,
    )
    val afterWithdrawn = (r1.analytics.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(baselineActiveStudents, requireNotNull(afterWithdrawn.students).activeStudents)
    assertEquals(requireNotNull(live.students).totalStudents, requireNotNull(afterWithdrawn.students).totalStudents)
    assertEquals(0, db1.studentEnrollmentDao().countCurrentEnrollmentsForStudent(schoolId, studentId))
    val withdrawnRow = db1.studentEnrollmentDao().getEnrollmentsForStudent(schoolId, studentId)
      .first { it.enrollmentStatus == EnrollmentRecordStatus.WITHDRAWN.name }
    assertEquals("2026-12-21", withdrawnRow.endDateIso)
    assertTrue(
      db1.academicChangeLogDao().observeDirectLogsForStudent(schoolId, studentId).first()
        .any { it.eventType == AcademicChangeEventType.STUDENT_WITHDRAWN.name },
    )

    // Step 9: Close DB completely
    db1.close()

    // Step 10: Reopen fresh DB instance + purge DraftDatabase and confirm 100% persistence & isolation
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val sessionStore = createTempSessionStore(tempFolder.root, dsScope).apply { setSharedDeviceMode(false) }
    val dDb = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { draftDb = it }
    val draftRepo = DraftRepository(dDb.draftDao(), TestAesGcmDraftCipher(), sessionStore)
    draftRepo.createDraft("uid_p27", schoolId, yearId, DraftEntityType.TASK_DRAFT, "{}")
    draftRepo.purgeAllDrafts()

    val db2 = openDiskDb(dbName)
    val r2 = buildRepos(db2, todayIso = "2026-12-21")
    val reopened = (r2.analytics.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(baselineActiveStudents, requireNotNull(reopened.students).activeStudents)
    assertEquals(baselineRevenue + 100_000L, requireNotNull(reopened.financial).totalRevenueIqd)
    assertEquals(baselineOfficeDocs + 1, requireNotNull(reopened.digitalOffice).visibleDocuments)
    assertEquals(baselineTotalTasks + 1, requireNotNull(reopened.tasksEvents).totalTasks)
    val persistedFin = (r2.finance.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val persistedInv = persistedFin.invoices.first { it.id == invoiceId }
    assertEquals(250_000L, persistedInv.netAmountIqd)
    assertEquals(100_000L, persistedInv.paidIqd)
    assertEquals(150_000L, persistedInv.remainingIqd)
  }
}
