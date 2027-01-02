package com.iraqischool.platform

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.data.db.AcademicChangeLogDao
import com.iraqischool.platform.local.data.db.LocalAcademicChangeLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalStudentEnrollmentEntity
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.RoomLocalTransactionRunner
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.repository.TeacherManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeEventType
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeLogEntry
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeVisibilityPolicy
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeVisibilityScope
import com.iraqischool.platform.local.model.academicprofile.EnrollmentRecordStatus
import com.iraqischool.platform.local.security.TeacherScopeResolver
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * PHASE C4.3 — Enrollment Lifecycle & Academic Change Log Integration Suite.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class C43EnrollmentAndChangeLogTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val openDbs = mutableListOf<LocalSchoolDatabase>()
  private val context: Context get() = ApplicationProvider.getApplicationContext()

  @After
  fun tearDown() {
    openDbs.forEach { it.close() }
    openDbs.clear()
  }

  private class FailingAcademicChangeLogDao(
    private val delegate: AcademicChangeLogDao,
    private val shouldFail: AtomicBoolean,
    private val failMessage: String = "Simulated change log failure",
  ) : AcademicChangeLogDao {
    override suspend fun insertLog(entity: LocalAcademicChangeLogEntity) {
      if (shouldFail.get()) throw SQLiteException(failMessage)
      delegate.insertLog(entity)
    }

    override suspend fun insertLogs(entities: List<LocalAcademicChangeLogEntity>) {
      if (shouldFail.get()) throw SQLiteException(failMessage)
      delegate.insertLogs(entities)
    }

    override fun observeDirectLogsForStudent(
      schoolId: String,
      studentId: String,
    ): Flow<List<LocalAcademicChangeLogEntity>> = delegate.observeDirectLogsForStudent(schoolId, studentId)

    override fun observeTimelineForStudentInYear(
      schoolId: String,
      studentId: String,
      academicYearId: String,
    ): Flow<List<LocalAcademicChangeLogEntity>> =
      delegate.observeTimelineForStudentInYear(schoolId, studentId, academicYearId)

    override fun observeLogsForExam(
      schoolId: String,
      examId: String,
    ): Flow<List<LocalAcademicChangeLogEntity>> = delegate.observeLogsForExam(schoolId, examId)

    override suspend fun countLogs(schoolId: String): Int = delegate.countLogs(schoolId)
  }

  private data class TestStack(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val yearId: String,
    val principalId: String,
    val clock: AtomicLong,
    val failChangeLog: AtomicBoolean,
    val foundationRepo: LocalSchoolFoundationRepository,
    val schoolRepo: SchoolAdminRepository,
    val teacherRepo: TeacherManagementRepository,
    val studentRepo: StudentManagementRepository,
    val attendanceRepo: AttendanceRepository,
    val gradesRepo: GradesExamsRepository,
    val scopeResolver: TeacherScopeResolver,
  )

  private suspend fun createSeededStack(todayIso: String = "2026-10-15"): TestStack {
    val db = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .addCallback(
        object : androidx.room.RoomDatabase.Callback() {
          override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            super.onCreate(db)
            com.iraqischool.platform.local.data.db.LocalSchoolMigrations
              .ensureSchemaV8IntegrityObjects(db)
          }
        },
      )
      .build()
      .also { openDbs.add(it) }

    val clock = AtomicLong(1_760_486_400_000L) // 2025-10-15 UTC; we pass explicit dates in tests
    val failChangeLog = AtomicBoolean(false)
    val txRunner = RoomLocalTransactionRunner(db)
    val wrappedChangeLogDao = FailingAcademicChangeLogDao(db.academicChangeLogDao(), failChangeLog)

    val seeder = IraqiDemoSchoolSeeder(db.localSchoolDao())
    seeder.ensureSeeded()
    val schoolId = IraqiDemoSchoolSeeder.DEMO_SCHOOL_ID
    P22AcademicDemoSeeder(db.p22SeedDao()).ensureSeeded(schoolId)
    P32TeacherLinksDemoSeeder(db).ensureSeeded(schoolId)

    val scopeResolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())

    return TestStack(
      db = db,
      schoolId = schoolId,
      yearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID,
      principalId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      clock = clock,
      failChangeLog = failChangeLog,
      foundationRepo = LocalSchoolFoundationRepository(db.localSchoolDao(), seeder),
      schoolRepo = SchoolAdminRepository(
        db.localSchoolDao(),
        db.schoolStructureDao(),
        db.teacherDao(),
        db.studentDao(),
        teacherScopeResolver = scopeResolver,
      ),
      teacherRepo = TeacherManagementRepository(
        db.localSchoolDao(),
        db.schoolStructureDao(),
        db.teacherDao(),
      ),
      studentRepo = StudentManagementRepository(
        schoolDao = db.localSchoolDao(),
        structureDao = db.schoolStructureDao(),
        studentDao = db.studentDao(),
        nowEpochMsProvider = { clock.incrementAndGet() },
        teacherScopeResolver = scopeResolver,
        enrollmentDao = db.studentEnrollmentDao(),
        changeLogDao = wrappedChangeLogDao,
        transactionRunner = txRunner,
      ),
      attendanceRepo = AttendanceRepository(
        schoolDao = db.localSchoolDao(),
        structureDao = db.schoolStructureDao(),
        studentDao = db.studentDao(),
        attendanceDao = db.attendanceDao(),
        teacherScopeResolver = scopeResolver,
      ),
      gradesRepo = GradesExamsRepository(
        schoolDao = db.localSchoolDao(),
        structureDao = db.schoolStructureDao(),
        studentDao = db.studentDao(),
        gradesDao = db.gradesExamsDao(),
        nowEpochMsProvider = { clock.incrementAndGet() },
        teacherScopeResolver = scopeResolver,
        enrollmentDao = db.studentEnrollmentDao(),
        changeLogDao = wrappedChangeLogDao,
        transactionRunner = txRunner,
      ),
      scopeResolver = scopeResolver,
    )
  }

  private fun LocalAcademicChangeLogEntity.toDomain(): AcademicChangeLogEntry =
    AcademicChangeLogEntry(
      id = id,
      schoolId = schoolId,
      academicYearId = academicYearId,
      studentId = studentId,
      sectionId = sectionId,
      subjectId = subjectId,
      examId = examId,
      eventType = requireNotNull(AcademicChangeEventType.fromWire(eventType)),
      visibilityScope = AcademicChangeVisibilityScope.valueOf(visibilityScope),
      previousValue = previousValue,
      newValue = newValue,
      reasonAr = reasonAr,
      actorProfileId = actorProfileId,
      actorRole = actorRole,
      createdAtEpochMs = createdAtEpochMs,
    )

  private fun schemaFile(version: Int): File =
    File("schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/$version.json")
      .takeIf { it.exists() }
      ?: File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/$version.json")

  @Test
  fun `enrollment lifecycle covers create, transfer, promote, routine update, and history preservation`() = runBlocking {
    val s = createSeededStack()

    val secA = (s.schoolRepo.createSection(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId, "grade_demo_p6", "ج-أ", 20, "301",
    ) as LocalRepositoryResult.Success).data
    val secB = (s.schoolRepo.createSection(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId, "grade_demo_p6", "ج-ب", 20, "302",
    ) as LocalRepositoryResult.Success).data
    val nextYearId = (s.foundationRepo.addAcademicYear(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, "2027-2028", "2027-09-21", "2028-06-15",
    ) as LocalRepositoryResult.Success).data.id
    val nextGradeId = (s.schoolRepo.createGradeLevel(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, "الأول متوسط — ترقية",
      SchoolStageType.INTERMEDIATE, 99,
    ) as LocalRepositoryResult.Success).data
    val secNextYear = (s.schoolRepo.createSection(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, nextYearId, nextGradeId, "أ-2027", 25, "401",
    ) as LocalRepositoryResult.Success).data

    // 1. Create student -> initial ACTIVE enrollment + STUDENT_ENROLLED log
    val studentId = (s.studentRepo.createStudent(
      schoolId = s.schoolId,
      actorRole = SchoolRole.ADMIN_STAFF,
      actorProfileId = "prof_admin",
      sectionId = secA,
      studentCode = "C43-001",
      fullName = "أحمد سلام عبد",
      gender = StudentGender.MALE,
      dateOfBirthIso = "2014-05-12",
      guardianName = "سلام عبد",
      guardianPhone = "07701112233",
      address = "بغداد - الكرادة",
      enrollmentStatus = StudentEnrollmentStatus.ACTIVE,
      notes = "حساسية موسمية",
      effectiveDateIso = "2026-09-21",
    ) as LocalRepositoryResult.Success).data

    val afterCreate = s.db.studentEnrollmentDao().getEnrollmentsForStudent(s.schoolId, studentId)
    assertEquals(1, afterCreate.size)
    assertEquals(EnrollmentRecordStatus.ACTIVE.name, afterCreate[0].enrollmentStatus)
    assertEquals("2026-09-21", afterCreate[0].startDateIso)
    assertNull(afterCreate[0].endDateIso)
    assertTrue(afterCreate[0].isCurrent)
    assertEquals("prof_admin", afterCreate[0].recordedByProfileId)
    assertEquals("ADMIN_STAFF", afterCreate[0].recordedByRole)
    assertEquals(1, s.db.studentEnrollmentDao().countCurrentEnrollmentsForStudent(s.schoolId, studentId))

    val createLogs = s.db.academicChangeLogDao().observeDirectLogsForStudent(s.schoolId, studentId).first()
    assertEquals(1, createLogs.size)
    assertEquals(AcademicChangeEventType.STUDENT_ENROLLED.name, createLogs[0].eventType)
    assertEquals(AcademicChangeVisibilityScope.ADMIN_ONLY.name, createLogs[0].visibilityScope)

    // Record grade & attendance in secA BEFORE transfer
    val examA = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, secA, "subj_demo_math",
      "امتحان قبل النقل", ExamType.MONTHLY, "2026-10-10", 100.0,
    ) as LocalRepositoryResult.Success).data
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examA, studentId, 88.0, "ملاحظة خاصة بالمعلم",
      ) is LocalRepositoryResult.Success,
    )
    assertTrue(
      s.attendanceRepo.recordAttendance(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, secA, studentId, "2026-10-10",
        AttendanceStatus.PRESENT,
      ) is LocalRepositoryResult.Success,
    )

    // 2. Routine metadata edit creates NO new enrollment and leaves dates untouched
    assertTrue(
      s.studentRepo.updateStudent(
        s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin", studentId, secA,
        "C43-001", "أحمد سلام عبد", StudentGender.MALE, "2014-05-12",
        "سلام عبد", "07709998877", "بغداد - المنصور", StudentEnrollmentStatus.ACTIVE, "تحديث هاتف",
      ) is LocalRepositoryResult.Success,
    )
    val afterRoutineEdit = s.db.studentEnrollmentDao().getEnrollmentsForStudent(s.schoolId, studentId)
    assertEquals(1, afterRoutineEdit.size)
    assertEquals("2026-09-21", afterRoutineEdit[0].startDateIso)
    assertNull(afterRoutineEdit[0].endDateIso)

    // Silent section change or grade/year change via updateStudent MUST be rejected
    assertTrue(
      s.studentRepo.updateStudent(
        s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin", studentId, secB,
        "C43-001", "أحمد سلام عبد", StudentGender.MALE, "2014-05-12",
        "سلام عبد", "07709998877", "بغداد - المنصور", StudentEnrollmentStatus.ACTIVE, "",
      ) is LocalRepositoryResult.ValidationError,
    )
    assertTrue(
      s.studentRepo.updateStudent(
        s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin", studentId, secNextYear,
        "C43-001", "أحمد سلام عبد", StudentGender.MALE, "2014-05-12",
        "سلام عبد", "07709998877", "بغداد - المنصور", StudentEnrollmentStatus.ACTIVE, "",
      ) is LocalRepositoryResult.ValidationError,
    )

    // Reject sensitive PII inside transfer reasonAr
    assertTrue(
      s.studentRepo.transferStudentToSection(
        s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp", studentId, secB,
        effectiveDateIso = "2026-10-15",
        reasonAr = "تواصل على الرقم 07709998877",
      ) is LocalRepositoryResult.ValidationError,
    )

    // 3. Explicit transfer to secB closes old enrollment & creates new ACTIVE enrollment atomically
    assertTrue(
      s.studentRepo.transferStudentToSection(
        s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp", studentId, secB,
        effectiveDateIso = "2026-10-15",
        reasonAr = "توازن أعداد الشعب",
      ) is LocalRepositoryResult.Success,
    )
    assertEquals(1, s.db.studentEnrollmentDao().countCurrentEnrollmentsForStudent(s.schoolId, studentId))
    val afterTransfer = s.db.studentEnrollmentDao().getEnrollmentsForStudent(s.schoolId, studentId)
    assertEquals(2, afterTransfer.size)
    val currentAfterTransfer = afterTransfer.first { it.isCurrent }
    val closedAfterTransfer = afterTransfer.first { !it.isCurrent }
    assertEquals(secB, currentAfterTransfer.sectionId)
    assertEquals("2026-10-15", currentAfterTransfer.startDateIso)
    assertNull(currentAfterTransfer.endDateIso)
    assertEquals(secA, closedAfterTransfer.sectionId)
    assertEquals(EnrollmentRecordStatus.TRANSFERRED_OUT.name, closedAfterTransfer.enrollmentStatus)
    assertEquals("2026-10-15", closedAfterTransfer.endDateIso)

    // Historical grade and attendance in secA MUST remain intact
    val oldGrade = s.db.gradesExamsDao().getGradeByExamAndStudent(s.schoolId, examA, studentId)
    assertNotNull(oldGrade)
    assertEquals(88.0, oldGrade!!.score, 0.001)
    val attHistory = s.db.attendanceDao().findByStudentAndDate(s.schoolId, studentId, "2026-10-10")
    assertNotNull(attHistory)
    assertEquals(secA, attHistory!!.sectionId)
    assertEquals(AttendanceStatus.PRESENT.name, attHistory.status)

    // 4. Promote to next academic year & grade level
    assertTrue(
      s.studentRepo.promoteStudentToYear(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, studentId, secNextYear,
        effectiveDateIso = "2027-09-21",
        reasonAr = "نجاح وترقية للعام الجديد",
      ) is LocalRepositoryResult.Success,
    )
    assertEquals(1, s.db.studentEnrollmentDao().countCurrentEnrollmentsForStudent(s.schoolId, studentId))
    val afterPromote = s.db.studentEnrollmentDao().getEnrollmentsForStudent(s.schoolId, studentId)
    assertEquals(3, afterPromote.size)
    val promotedCurrent = afterPromote.first { it.isCurrent }
    val promotedClosed = afterPromote.first { it.sectionId == secB }
    assertEquals(nextYearId, promotedCurrent.academicYearId)
    assertEquals(nextGradeId, promotedCurrent.gradeLevelId)
    assertEquals(secNextYear, promotedCurrent.sectionId)
    assertEquals(EnrollmentRecordStatus.PROMOTED.name, promotedClosed.enrollmentStatus)
    assertEquals("2027-09-21", promotedClosed.endDateIso)

    val eventTypes = s.db.academicChangeLogDao().observeDirectLogsForStudent(s.schoolId, studentId).first()
      .map { it.eventType }
    assertTrue(eventTypes.contains(AcademicChangeEventType.STUDENT_ENROLLED.name))
    assertTrue(eventTypes.contains(AcademicChangeEventType.STUDENT_TRANSFERRED.name))
    assertTrue(eventTypes.contains(AcademicChangeEventType.STUDENT_PROMOTED.name))
  }

  @Test
  fun `archive does not fabricate endDate or status and restore respects v7 migrated archived ACTIVE rows`() = runBlocking {
    val s = createSeededStack()

    val studentId = (s.studentRepo.createStudent(
      s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin",
      "sec_demo_p6_a", "C43-ARC", "سارة علي حسين", StudentGender.FEMALE, "2014-01-01",
      "علي حسين", "07801234567", "بغداد", StudentEnrollmentStatus.ACTIVE, "",
      effectiveDateIso = "2026-09-21",
    ) as LocalRepositoryResult.Success).data

    // Archive -> must NOT change enrollmentStatus or fabricate endDateIso
    assertTrue(s.studentRepo.setStudentArchived(s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp", studentId, true) is LocalRepositoryResult.Success)
    val studentArchived = s.db.studentDao().getStudentById(s.schoolId, studentId)!!
    assertTrue(studentArchived.isArchived)
    assertEquals(StudentEnrollmentStatus.ACTIVE.name, studentArchived.enrollmentStatus)
    val enrAfterArchive = s.db.studentEnrollmentDao().getEnrollmentsForStudent(s.schoolId, studentId)
    assertEquals(1, enrAfterArchive.size)
    assertEquals(EnrollmentRecordStatus.ACTIVE.name, enrAfterArchive[0].enrollmentStatus)
    assertNull(enrAfterArchive[0].endDateIso)

    // Restore -> still single current enrollment, no duplicates
    assertTrue(s.studentRepo.setStudentArchived(s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp", studentId, false) is LocalRepositoryResult.Success)
    assertFalse(s.db.studentDao().getStudentById(s.schoolId, studentId)!!.isArchived)
    assertEquals(1, s.db.studentEnrollmentDao().countCurrentEnrollmentsForStudent(s.schoolId, studentId))
    assertEquals(1, s.db.studentEnrollmentDao().getEnrollmentsForStudent(s.schoolId, studentId).size)

    // Migrate a real v7 DB containing an archived ACTIVE student and a WITHDRAWN archived student
    val schema7 = schemaFile(7)
    val db7Obj = JSONObject(schema7.readText()).getJSONObject("database")
    val entities7 = db7Obj.getJSONArray("entities")
    val dbFile = tempFolder.newFile("c43_migrated_restore.db")
    val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    rawDb.execSQL("PRAGMA foreign_keys = ON")
    for (i in 0 until entities7.length()) {
      val e = entities7.getJSONObject(i)
      val tbl = e.getString("tableName")
      rawDb.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", tbl))
      val idx = e.optJSONArray("indices")
      if (idx != null) {
        for (j in 0 until idx.length()) {
          rawDb.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tbl))
        }
      }
    }
    rawDb.execSQL("INSERT INTO local_schools VALUES ('sm', 'IRQ-M', 'مدرسة استعادة', 'بغداد', 'الرصافة', 'تربية', 'MIXED', 'مدير', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_academic_years VALUES ('ym', 'sm', '2026-2027', '2026-09-21', '2027-06-15', 1, 0, 1000)")
    rawDb.execSQL("INSERT INTO local_grade_levels VALUES ('gm', 'sm', 'السادس', 'PRIMARY', 1, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_sections VALUES ('secm', 'sm', 'ym', 'gm', 'أ', 30, '101', 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_students VALUES ('st_m_act', 'sm', 'ym', 'gm', 'secm', 'M-1', 'مؤرشف نشط', 'MALE', '2014-01-01', 'ولي', '0770', 'بغداد', 'ACTIVE', '', 1, 0, 1000, 2000)")
    rawDb.execSQL("INSERT INTO local_students VALUES ('st_m_wdr', 'sm', 'ym', 'gm', 'secm', 'M-2', 'مؤرشف منسحب', 'MALE', '2014-01-01', 'ولي', '0771', 'بغداد', 'WITHDRAWN', '', 1, 0, 1000, 2000)")
    rawDb.version = 7
    rawDb.close()

    val migratedDb = LocalSchoolDatabase.buildDatabase(context, dbFile.absolutePath).also { openDbs.add(it) }
    val migratedRepo = StudentManagementRepository(
      schoolDao = migratedDb.localSchoolDao(),
      structureDao = migratedDb.schoolStructureDao(),
      studentDao = migratedDb.studentDao(),
      enrollmentDao = migratedDb.studentEnrollmentDao(),
      changeLogDao = migratedDb.academicChangeLogDao(),
      transactionRunner = RoomLocalTransactionRunner(migratedDb),
    )

    // Pre-restore: migrated archived ACTIVE student has isCurrent = 0, endDateIso = NULL
    val beforeRestore = migratedDb.studentEnrollmentDao().getEnrollmentsForStudent("sm", "st_m_act")
    assertEquals(1, beforeRestore.size)
    assertFalse(beforeRestore[0].isCurrent)
    assertNull(beforeRestore[0].endDateIso)

    // Restore archived ACTIVE student -> reactivates unambiguous existing row without duplicating
    assertTrue(migratedRepo.setStudentArchived("sm", SchoolRole.PRINCIPAL, "p_m", "st_m_act", false) is LocalRepositoryResult.Success)
    val afterRestore = migratedDb.studentEnrollmentDao().getEnrollmentsForStudent("sm", "st_m_act")
    assertEquals(1, afterRestore.size)
    assertTrue(afterRestore[0].isCurrent)
    assertNull(afterRestore[0].endDateIso)

    // Restore WITHDRAWN archived student -> rejected clearly instead of fabricating ACTIVE enrollment
    assertTrue(migratedRepo.setStudentArchived("sm", SchoolRole.PRINCIPAL, "p_m", "st_m_wdr", false) is LocalRepositoryResult.ValidationError)
  }

  @Test
  fun `change log failure rolls back create, transfer, grade write, approve, and reopen atomically`() = runBlocking {
    val s = createSeededStack()
    val baselineEnrollments = s.db.studentEnrollmentDao().countEnrollments(s.schoolId)
    assertEquals(17, baselineEnrollments)

    // 1. Failing change log rolls back createStudent completely
    s.failChangeLog.set(true)
    val failedCreate = s.studentRepo.createStudent(
      s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin",
      "sec_demo_p6_a", "C43-RBK", "طالب اختبار تراجع", StudentGender.MALE, "2014-01-01",
      "ولي أمر", "07701231234", "بغداد", StudentEnrollmentStatus.ACTIVE, "",
      effectiveDateIso = "2026-09-21",
    )
    assertTrue(failedCreate is LocalRepositoryResult.Failure)
    assertTrue(s.db.studentDao().observeStudents(s.schoolId).first().none { it.studentCode == "C43-RBK" })
    assertEquals(baselineEnrollments, s.db.studentEnrollmentDao().countEnrollments(s.schoolId))

    // Re-enable logging and create two students + exam
    s.failChangeLog.set(false)
    val std1 = (s.studentRepo.createStudent(
      s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin",
      "sec_demo_p6_a", "C43-G1", "طالب أول", StudentGender.MALE, "2014-01-01",
      "ولي أمر 1", "07701111111", "بغداد", StudentEnrollmentStatus.ACTIVE, "",
      effectiveDateIso = "2026-09-21",
    ) as LocalRepositoryResult.Success).data
    val std2 = (s.studentRepo.createStudent(
      s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin",
      "sec_demo_p6_a", "C43-G2", "طالب ثانٍ", StudentGender.FEMALE, "2014-02-01",
      "ولي أمر 2", "07702222222", "بغداد", StudentEnrollmentStatus.ACTIVE, "",
      effectiveDateIso = "2026-09-21",
    ) as LocalRepositoryResult.Success).data
    val secTarget = (s.schoolRepo.createSection(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId, "grade_demo_p6", "نقل-تراجع", 20, "309",
    ) as LocalRepositoryResult.Success).data

    // 2. Failing change log rolls back transferStudentToSection completely
    s.failChangeLog.set(true)
    val failedTransfer = s.studentRepo.transferStudentToSection(
      s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp", std1, secTarget, effectiveDateIso = "2026-10-15",
    )
    assertTrue(failedTransfer is LocalRepositoryResult.Failure)
    assertEquals("sec_demo_p6_a", s.db.studentDao().getStudentById(s.schoolId, std1)!!.sectionId)
    val enrAfterFailedTransfer = s.db.studentEnrollmentDao().getEnrollmentsForStudent(s.schoolId, std1)
    assertEquals(1, enrAfterFailedTransfer.size)
    assertTrue(enrAfterFailedTransfer[0].isCurrent)
    assertNull(enrAfterFailedTransfer[0].endDateIso)

    // 3. Failing change log rolls back grade create and grade update
    s.failChangeLog.set(false)
    val examId = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, "sec_demo_p6_a", "subj_demo_math",
      "امتحان تراجع الدرجات", ExamType.MONTHLY, "2026-10-10", 100.0,
    ) as LocalRepositoryResult.Success).data

    s.failChangeLog.set(true)
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId, std1, 75.0, "ملاحظة سرية",
      ) is LocalRepositoryResult.Failure,
    )
    assertNull(s.db.gradesExamsDao().getGradeByExamAndStudent(s.schoolId, examId, std1))

    s.failChangeLog.set(false)
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId, std1, 80.0, "ملاحظة خاصة بالصف",
      ) is LocalRepositoryResult.Success,
    )
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId, std2, 90.0, "",
      ) is LocalRepositoryResult.Success,
    )

    s.failChangeLog.set(true)
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId, std1, 95.0, "تعديل فاشل",
      ) is LocalRepositoryResult.Failure,
    )
    assertEquals(80.0, s.db.gradesExamsDao().getGradeByExamAndStudent(s.schoolId, examId, std1)!!.score, 0.001)

    // Succeeding update records previousValue/newValue and leaves reasonAr null (no note leak)
    s.failChangeLog.set(false)
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId, std1, 85.0, "ملاحظة داخلية ممنوع تسريبها",
      ) is LocalRepositoryResult.Success,
    )
    val std1Logs = s.db.academicChangeLogDao().observeDirectLogsForStudent(s.schoolId, std1).first()
    val updateLog = std1Logs.first { it.eventType == AcademicChangeEventType.GRADE_UPDATED.name }
    assertEquals("80/100", updateLog.previousValue)
    assertEquals("85/100", updateLog.newValue)
    assertNull(updateLog.reasonAr)
    assertEquals(AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY.name, updateLog.visibilityScope)

    // 4. Exam workflow logs are exam-wide (studentId = null, ZERO duplication per student) + rollback on failure
    assertTrue(s.gradesRepo.submitExamForReview(s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId) is LocalRepositoryResult.Success)
    assertTrue(s.gradesRepo.returnExamToDraft(s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId, "مراجعة المجموع") is LocalRepositoryResult.Success)
    assertTrue(s.gradesRepo.submitExamForReview(s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId) is LocalRepositoryResult.Success)

    s.failChangeLog.set(true)
    assertTrue(s.gradesRepo.approveAndLockExam(s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId) is LocalRepositoryResult.Failure)
    assertEquals(GradeWorkflowStatus.UNDER_REVIEW.name, s.db.gradesExamsDao().getExamById(s.schoolId, examId)!!.workflowStatus)
    assertFalse(s.db.gradesExamsDao().getGradeByExamAndStudent(s.schoolId, examId, std1)!!.isLocked)

    s.failChangeLog.set(false)
    assertTrue(s.gradesRepo.approveAndLockExam(s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId) is LocalRepositoryResult.Success)

    s.failChangeLog.set(true)
    assertTrue(
      s.gradesRepo.reopenLockedExam(s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId, "تصحيح خطأ رصد") is LocalRepositoryResult.Failure,
    )
    assertEquals(GradeWorkflowStatus.APPROVED_LOCKED.name, s.db.gradesExamsDao().getExamById(s.schoolId, examId)!!.workflowStatus)

    s.failChangeLog.set(false)
    assertTrue(
      s.gradesRepo.reopenLockedExam(s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examId, "تصحيح خطأ رصد") is LocalRepositoryResult.Success,
    )

    val examLogs = s.db.academicChangeLogDao().observeLogsForExam(s.schoolId, examId).first()
    val approveLogs = examLogs.filter { it.eventType == AcademicChangeEventType.EXAM_APPROVED_LOCKED.name }
    val reopenLogs = examLogs.filter { it.eventType == AcademicChangeEventType.EXAM_REOPENED.name }
    assertEquals("Exam approval must produce exactly ONE shared row", 1, approveLogs.size)
    assertNull(approveLogs[0].studentId)
    assertEquals(AcademicChangeVisibilityScope.OFFICIAL_LOCKED.name, approveLogs[0].visibilityScope)
    assertEquals("Exam reopen must produce exactly ONE shared row", 1, reopenLogs.size)
    assertNull(reopenLogs[0].studentId)
    assertEquals(AcademicChangeVisibilityScope.OFFICIAL_LOCKED.name, reopenLogs[0].visibilityScope)

    // Verify cross-subject visibility isolation via AcademicChangeVisibilityPolicy
    val timelineStd1 = s.db.academicChangeLogDao().observeTimelineForStudentInYear(s.schoolId, std1, s.yearId).first()
    assertTrue(timelineStd1.any { it.eventType == AcademicChangeEventType.GRADE_UPDATED.name })
    assertTrue(timelineStd1.any { it.eventType == AcademicChangeEventType.EXAM_APPROVED_LOCKED.name })
    assertTrue(timelineStd1.any { it.eventType == AcademicChangeEventType.EXAM_REOPENED.name })

    val projectedForOtherTeacher = timelineStd1.mapNotNull {
      AcademicChangeVisibilityPolicy.projectForViewer(
        role = SchoolRole.TEACHER,
        entry = it.toDomain(),
        isOwnerOfSubjectInCurrentYear = false,
        isCurrentAcademicYear = true,
        isStudentInTeacherSection = true,
      )
    }
    assertTrue(projectedForOtherTeacher.none { it.eventType == AcademicChangeEventType.GRADE_CREATED })
    assertTrue(projectedForOtherTeacher.none { it.eventType == AcademicChangeEventType.GRADE_UPDATED })
    assertTrue(projectedForOtherTeacher.none { it.eventType == AcademicChangeEventType.EXAM_SUBMITTED_FOR_REVIEW })
    val otherTeacherApprove = projectedForOtherTeacher.first { it.eventType == AcademicChangeEventType.EXAM_APPROVED_LOCKED }
    assertNull(otherTeacherApprove.previousValue)
    assertNull(otherTeacherApprove.newValue)
    assertNull(otherTeacherApprove.reasonAr)
  }

  @Test
  fun `assigning a second teacher to same year-section-subject fails with clear single-owner Arabic message`() = runBlocking {
    val s = createSeededStack()
    val secId = (s.schoolRepo.createSection(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId, "grade_demo_p6", "ملكية-أ", 25, "315",
    ) as LocalRepositoryResult.Success).data
    val t1 = (s.teacherRepo.createTeacher(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, "OWN-1", "أ. معلم أول", "رياضيات", "07701001001", "", "2022-01-01", TeacherEmploymentStatus.ACTIVE,
    ) as LocalRepositoryResult.Success).data
    val t2 = (s.teacherRepo.createTeacher(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, "OWN-2", "أ. معلم ثانٍ", "رياضيات", "07701001002", "", "2022-01-01", TeacherEmploymentStatus.ACTIVE,
    ) as LocalRepositoryResult.Success).data

    val firstAsgId = (s.teacherRepo.assignTeacherToSectionSubject(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId, t1, secId, "subj_demo_math", 5,
    ) as LocalRepositoryResult.Success).data

    val conflict = s.teacherRepo.assignTeacherToSectionSubject(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId, t2, secId, "subj_demo_math", 4,
    )
    assertTrue(conflict is LocalRepositoryResult.ValidationError)
    assertEquals(
      "يوجد معلم مسؤول مسند مسبقاً لهذه المادة والشعبة في هذا العام الدراسي.",
      (conflict as LocalRepositoryResult.ValidationError).messageAr,
    )

    val assignments = s.db.teacherDao().observeAssignments(s.schoolId).first()
      .filter { it.academicYearId == s.yearId && it.sectionId == secId && it.subjectId == "subj_demo_math" }
    assertEquals(1, assignments.size)
    assertEquals(firstAsgId, assignments[0].id)
    assertEquals(t1, assignments[0].teacherId)
  }

  @Test
  fun `historical exams allow valid transferred-student access within enrollment window and keep teacher scope strict`() = runBlocking {
    val s = createSeededStack()

    val secA = (s.schoolRepo.createSection(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId, "grade_demo_p6", "تاريخ-أ", 20, "321",
    ) as LocalRepositoryResult.Success).data
    val secB = (s.schoolRepo.createSection(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId, "grade_demo_p6", "تاريخ-ب", 20, "322",
    ) as LocalRepositoryResult.Success).data
    val secC = (s.schoolRepo.createSection(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId, "grade_demo_p6", "تاريخ-ج", 20, "323",
    ) as LocalRepositoryResult.Success).data

    // Assign teacher 1 to (secA, math) and teacher 2 to (secB, math) in current year
    assertTrue(
      s.teacherRepo.assignTeacherToSectionSubject(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId,
        P32TeacherLinksDemoSeeder.TEACHER_1_ID, secA, "subj_demo_math", 5,
      ) is LocalRepositoryResult.Success,
    )
    assertTrue(
      s.teacherRepo.assignTeacherToSectionSubject(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, s.yearId,
        P32TeacherLinksDemoSeeder.TEACHER_2_ID, secB, "subj_demo_math", 5,
      ) is LocalRepositoryResult.Success,
    )

    // Create student in secA on 2026-09-21, transfer to secB on 2026-10-15
    val studentId = (s.studentRepo.createStudent(
      s.schoolId, SchoolRole.ADMIN_STAFF, "prof_admin",
      secA, "C43-HST", "زينب كاظم", StudentGender.FEMALE, "2014-03-01",
      "كاظم جواد", "07705556666", "بغداد", StudentEnrollmentStatus.ACTIVE, "",
      effectiveDateIso = "2026-09-21",
    ) as LocalRepositoryResult.Success).data
    assertTrue(
      s.studentRepo.transferStudentToSection(
        s.schoolId, SchoolRole.VICE_PRINCIPAL, "prof_vp", studentId, secB,
        effectiveDateIso = "2026-10-15",
      ) is LocalRepositoryResult.Success,
    )

    val examADuring = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
      secA, "subj_demo_math", "امتحان ضمن فترة القيد", ExamType.MONTHLY, "2026-10-10", 100.0,
    ) as LocalRepositoryResult.Success).data
    val examAAfter = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
      secA, "subj_demo_math", "امتحان بعد النقل", ExamType.MONTHLY, "2026-10-20", 100.0,
    ) as LocalRepositoryResult.Success).data
    val examC = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId,
      secC, "subj_demo_math", "امتحان شعبة أخرى", ExamType.MONTHLY, "2026-10-10", 100.0,
    ) as LocalRepositoryResult.Success).data

    // Allowed: secA owner teacher records grade on examADuring (student was enrolled in secA on 2026-10-10)
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
        examADuring, studentId, 87.0,
      ) is LocalRepositoryResult.Success,
    )
    // Allowed: Principal updates grade on examADuring
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examADuring, studentId, 89.0,
      ) is LocalRepositoryResult.Success,
    )

    // Rejected: examAAfter occurred after student transferred out of secA
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
        examAAfter, studentId, 70.0,
      ) is LocalRepositoryResult.ValidationError,
    )
    // Denied: secB teacher does NOT own secA exam
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID,
        examADuring, studentId, 60.0,
      ) is LocalRepositoryResult.Denied,
    )
    // Rejected: student was NEVER enrolled in secC
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.PRINCIPAL, s.principalId, examC, studentId, 50.0,
      ) is LocalRepositoryResult.ValidationError,
    )

    // Denied: teacher scope MUST NOT expand to a previous academic year exam
    val prevYearId = (s.foundationRepo.addAcademicYear(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, "2024-2025", "2024-09-21", "2025-06-15",
    ) as LocalRepositoryResult.Success).data.id
    val prevSec = (s.schoolRepo.createSection(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, prevYearId, "grade_demo_p6", "سابق-أ", 20, "111",
    ) as LocalRepositoryResult.Success).data
    val prevExam = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.PRINCIPAL, s.principalId, prevSec, "subj_demo_math",
      "امتحان عام سابق", ExamType.MONTHLY, "2025-01-10", 100.0,
    ) as LocalRepositoryResult.Success).data
    s.db.studentEnrollmentDao().insertEnrollment(
      LocalStudentEnrollmentEntity(
        id = "enr_prev_year_test",
        schoolId = s.schoolId,
        studentId = studentId,
        academicYearId = prevYearId,
        gradeLevelId = "grade_demo_p6",
        sectionId = prevSec,
        enrollmentStatus = EnrollmentRecordStatus.PROMOTED.name,
        startDateIso = "2024-09-21",
        endDateIso = "2025-06-15",
        isCurrent = false,
        reasonAr = "قيد سابق",
        recordedByProfileId = s.principalId,
        recordedByRole = SchoolRole.PRINCIPAL.name,
        createdAtEpochMs = 1_700_000_000_000L,
        updatedAtEpochMs = 1_700_000_000_000L,
      )
    )
    assertTrue(
      s.gradesRepo.recordOrUpdateStudentGrade(
        s.schoolId, SchoolRole.TEACHER, P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID,
        prevExam, studentId, 90.0,
      ) is LocalRepositoryResult.Denied,
    )
  }

  @Test
  fun `P22 demo seeder creates valid enrollments for all 8 students preserves std_demo_07 TRANSFERRED and stays idempotent`() = runBlocking {
    val s = createSeededStack()
    val enrollmentDao = s.db.studentEnrollmentDao()
    val studentDao = s.db.studentDao()

    assertEquals(17, studentDao.countStudents(s.schoolId))
    assertEquals(17, enrollmentDao.countEnrollments(s.schoolId))

    val expectedYearStart = s.db.localSchoolDao().observeAcademicYears(s.schoolId).first()
      .first { it.id == s.yearId }.startDateIso

    for (index in 1..17) {
      val studentId = "std_demo_%02d".format(index)
      val student = studentDao.getStudentById(s.schoolId, studentId)!!
      val rows = enrollmentDao.getEnrollmentsForStudent(s.schoolId, studentId)
      assertEquals("Exactly one enrollment expected for $studentId", 1, rows.size)
      val enr = rows.single()
      assertEquals(student.academicYearId, enr.academicYearId)
      assertEquals(student.gradeLevelId, enr.gradeLevelId)
      assertEquals(student.sectionId, enr.sectionId)
      assertEquals(expectedYearStart, enr.startDateIso)
      assertNull("Seeder must never fabricate endDateIso for $studentId", enr.endDateIso)
      if (studentId == "std_demo_07") {
        assertEquals(StudentEnrollmentStatus.TRANSFERRED.name, student.enrollmentStatus)
        assertEquals(EnrollmentRecordStatus.TRANSFERRED_OUT.name, enr.enrollmentStatus)
        assertFalse(enr.isCurrent)
      } else {
        assertEquals(StudentEnrollmentStatus.ACTIVE.name, student.enrollmentStatus)
        assertEquals(EnrollmentRecordStatus.ACTIVE.name, enr.enrollmentStatus)
        assertTrue(enr.isCurrent)
      }
    }

    // Re-running seeder MUST be idempotent (0 duplicates, returns false)
    val rerunSeeder = P22AcademicDemoSeeder(s.db.p22SeedDao(), { 1_766_307_600_000L })
    assertFalse(rerunSeeder.ensureSeeded(s.schoolId))
    assertEquals(17, enrollmentDao.countEnrollments(s.schoolId))

    // Simulate legacy v1-seeded DB (seed metadata present, 0 enrollment rows) -> backfill repairs once
    val sqlite = s.db.openHelper.writableDatabase
    sqlite.execSQL("DELETE FROM local_student_enrollments WHERE schoolId = ?", arrayOf(s.schoolId))
    assertEquals(0, enrollmentDao.countEnrollments(s.schoolId))
    assertTrue(rerunSeeder.ensureSeeded(s.schoolId))
    assertEquals(17, enrollmentDao.countEnrollments(s.schoolId))
    val backfilled07 = enrollmentDao.getEnrollmentsForStudent(s.schoolId, "std_demo_07").single()
    assertEquals(EnrollmentRecordStatus.TRANSFERRED_OUT.name, backfilled07.enrollmentStatus)
    assertFalse(backfilled07.isCurrent)
    assertNull(backfilled07.endDateIso)
    assertFalse(rerunSeeder.ensureSeeded(s.schoolId))
    assertEquals(17, enrollmentDao.countEnrollments(s.schoolId))

    // Transferring seeded ACTIVE student std_demo_01 preserves historical enrollment
    assertTrue(
      s.studentRepo.transferStudentToSection(
        schoolId = s.schoolId,
        actorRole = SchoolRole.PRINCIPAL,
        actorProfileId = s.principalId,
        studentId = "std_demo_01",
        targetSectionId = "sec_demo_p1_b",
        effectiveDateIso = "2026-10-15",
        reasonAr = "نقل تجريبي بين الشعب",
      ) is LocalRepositoryResult.Success,
    )
    val std01History = enrollmentDao.getEnrollmentsForStudent(s.schoolId, "std_demo_01")
    assertEquals(2, std01History.size)
    assertEquals(1, enrollmentDao.countCurrentEnrollmentsForStudent(s.schoolId, "std_demo_01"))
    val closedOld = std01History.first { !it.isCurrent }
    assertEquals("sec_demo_p1_a", closedOld.sectionId)
    assertEquals(EnrollmentRecordStatus.TRANSFERRED_OUT.name, closedOld.enrollmentStatus)
    assertEquals("2026-10-15", closedOld.endDateIso)
    val activeNew = std01History.first { it.isCurrent }
    assertEquals("sec_demo_p1_b", activeNew.sectionId)
    assertEquals("2026-10-15", activeNew.startDateIso)
    assertNull(activeNew.endDateIso)

    // Silent enrollmentStatus edit via updateStudent MUST be rejected without mutating either table
    val std02Before = studentDao.getStudentById(s.schoolId, "std_demo_02")!!
    val enr02Before = enrollmentDao.getEnrollmentsForStudent(s.schoolId, "std_demo_02").single()
    assertTrue(
      s.studentRepo.updateStudent(
        schoolId = s.schoolId,
        actorRole = SchoolRole.PRINCIPAL,
        actorProfileId = s.principalId,
        studentId = "std_demo_02",
        sectionId = std02Before.sectionId,
        studentCode = std02Before.studentCode,
        fullName = std02Before.fullName,
        gender = StudentGender.fromWire(std02Before.gender),
        dateOfBirthIso = std02Before.dateOfBirthIso,
        guardianName = std02Before.guardianName,
        guardianPhone = std02Before.guardianPhone,
        address = std02Before.address,
        enrollmentStatus = StudentEnrollmentStatus.WITHDRAWN,
        notes = "محاولة تغيير حالة صامتة",
      ) is LocalRepositoryResult.ValidationError,
    )
    assertEquals(StudentEnrollmentStatus.ACTIVE.name, studentDao.getStudentById(s.schoolId, "std_demo_02")!!.enrollmentStatus)
    assertEquals(enr02Before, enrollmentDao.getEnrollmentsForStudent(s.schoolId, "std_demo_02").single())
  }
}
