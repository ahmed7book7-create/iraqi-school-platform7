package com.iraqischool.platform

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.local.data.db.LocalAcademicChangeLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.db.LocalStudentEnrollmentEntity
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeEventType
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeVisibilityScope
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.local.model.academicprofile.EnrollmentRecordStatus
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * PHASE C4.2 — Room Schema v8 & Safe Migration (MIGRATION_7_8) Verification Suite.
 *
 * Covers real v7 -> v8 migration from exported `7.json`, conservative enrollment backfill,
 * pre-flight rollback safety on duplicate teacher ownership or unknown student status,
 * partial unique current-enrollment index, single-owner subject constraint,
 * append-only triggers on `local_academic_change_logs`, exam-level timeline join,
 * foreign keys, and absence of `weightPercent` (Decision D).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class C42SchemaV8MigrationTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val context: Context get() = ApplicationProvider.getApplicationContext()

  private fun schemaFile(version: Int): File =
    File("schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/$version.json")
      .takeIf { it.exists() }
      ?: File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/$version.json")

  private fun openDiskDb(path: String): LocalSchoolDatabase =
    LocalSchoolDatabase.buildDatabase(context, path)

  private fun createRealV7Database(fileName: String): Pair<File, SQLiteDatabase> {
    val schema7 = schemaFile(7)
    assertTrue("Exported schema 7.json must exist at ${schema7.absolutePath}", schema7.exists())
    val db7Obj = JSONObject(schema7.readText()).getJSONObject("database")
    val entities7 = db7Obj.getJSONArray("entities")
    assertEquals(26, entities7.length())

    val dbFile = tempFolder.newFile(fileName)
    val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    rawDb.execSQL("PRAGMA foreign_keys = ON")
    for (i in 0 until entities7.length()) {
      val entity = entities7.getJSONObject(i)
      val tableName = entity.getString("tableName")
      rawDb.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", tableName))
      val indices = entity.optJSONArray("indices")
      if (indices != null) {
        for (j in 0 until indices.length()) {
          rawDb.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tableName))
        }
      }
    }
    val setup = db7Obj.optJSONArray("setupQueries")
    if (setup != null) {
      for (i in 0 until setup.length()) rawDb.execSQL(setup.getString(i))
    }
    rawDb.version = 7
    return dbFile to rawDb
  }

  private fun seedBaselineV7Rows(rawDb: SQLiteDatabase) {
    // School, academic year, staff, structure, teachers, assignments
    rawDb.execSQL("INSERT INTO local_schools VALUES ('s7', 'IRQ-7', 'مدرسة ترحيل C4.2', 'بغداد', 'الرصافة', 'تربية الرصافة', 'MIXED', 'مدير 7', 1, 1, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_academic_years VALUES ('y7', 's7', '2026-2027', '2026-09-21', '2027-06-15', 1, 0, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_grade_levels VALUES ('g7', 's7', 'الأول المتوسط', 'INTERMEDIATE', 1, 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_sections VALUES ('sec7_a', 's7', 'y7', 'g7', 'أ', 30, '101', 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_sections VALUES ('sec7_b', 's7', 'y7', 'g7', 'ب', 30, '102', 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_subjects VALUES ('sub7_math', 's7', 'الرياضيات', 'MATH', 5, 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_subjects VALUES ('sub7_sci', 's7', 'العلوم', 'SCI', 4, 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_teachers VALUES ('t7_1', 's7', 'TCH-1', 'معلم رياضيات', 'رياضيات', '0770', 't1@example.invalid', '2020-01-01', 'ACTIVE', 0, 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_teachers VALUES ('t7_2', 's7', 'TCH-2', 'معلم علوم', 'علوم', '0771', 't2@example.invalid', '2020-01-01', 'ACTIVE', 0, 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_teacher_assignments VALUES ('asg7_1', 's7', 'y7', 't7_1', 'sec7_a', 'sub7_math', 5, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_teacher_assignments VALUES ('asg7_2', 's7', 'y7', 't7_2', 'sec7_a', 'sub7_sci', 4, 1700000000000)")

    // Students across ALL statuses including archived ACTIVE and TRANSFERRED
    rawDb.execSQL("INSERT INTO local_students VALUES ('st_active', 's7', 'y7', 'g7', 'sec7_a', 'S-01', 'طالب نشط', 'MALE', '2013-01-01', 'ولي 1', '0780', 'بغداد', 'ACTIVE', '', 0, 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_students VALUES ('st_archived', 's7', 'y7', 'g7', 'sec7_a', 'S-02', 'طالب مؤرشف', 'FEMALE', '2013-02-01', 'ولي 2', '0781', 'بغداد', 'ACTIVE', '', 1, 0, 1700000000000, 1705000000000)")
    rawDb.execSQL("INSERT INTO local_students VALUES ('st_transferred', 's7', 'y7', 'g7', 'sec7_b', 'S-03', 'طالب منقول', 'MALE', '2013-03-01', 'ولي 3', '0782', 'بغداد', 'TRANSFERRED', '', 0, 0, 1700000000000, 1706000000000)")
    rawDb.execSQL("INSERT INTO local_students VALUES ('st_withdrawn', 's7', 'y7', 'g7', 'sec7_b', 'S-04', 'طالب منسحب', 'MALE', '2013-04-01', 'ولي 4', '0783', 'بغداد', 'WITHDRAWN', '', 0, 0, 1700000000000, 1707000000000)")
    rawDb.execSQL("INSERT INTO local_students VALUES ('st_graduated', 's7', 'y7', 'g7', 'sec7_a', 'S-05', 'طالب متخرج', 'FEMALE', '2012-05-01', 'ولي 5', '0784', 'بغداد', 'GRADUATED', '', 0, 0, 1700000000000, 1708000000000)")

    // Attendance, exams (without academicTerm in v7), grades
    rawDb.execSQL("INSERT INTO local_attendance_records VALUES ('att7_1', 's7', 'y7', 'g7', 'sec7_a', 'st_active', '2026-12-20', 'PRESENT', '', 'p_admin', 'PRINCIPAL', 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_exams VALUES ('ex7_1', 's7', 'y7', 'g7', 'sec7_a', 'sub7_math', 'الشهر الأول', 'MONTHLY', '2026-11-15', 100.0, 50.0, 'APPROVED_LOCKED', 0, 'p_admin', 'PRINCIPAL', 1700000000000, 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_exams VALUES ('ex7_2', 's7', 'y7', 'g7', 'sec7_a', 'sub7_sci', 'اختبار يومي', 'DAILY_QUIZ', '2026-12-10', 20.0, 10.0, 'DRAFT', 0, NULL, NULL, NULL, 0, 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_student_grades VALUES ('gr7_1', 's7', 'ex7_1', 'st_active', 89.0, 'ممتاز', 1, 'p_t1', 'TEACHER', 1700000000000, 1700000000000)")
    rawDb.execSQL("INSERT INTO local_student_grades VALUES ('gr7_2', 's7', 'ex7_2', 'st_active', 18.0, '', 0, 'p_t2', 'TEACHER', 1700000000000, 1700000000000)")
  }

  private fun assertSqlRejected(db: androidx.sqlite.db.SupportSQLiteDatabase, label: String, sql: String) {
    var rejected = false
    try {
      db.execSQL(sql)
    } catch (_: Exception) {
      rejected = true
    }
    assertTrue(label, rejected)
  }

  @Test
  fun `real v7 to v8 migration preserves all data, backfills conservatively, sets academicTerm, and omits weightPercent`() {
    val (dbFile, rawDb) = createRealV7Database("c42_real_7_to_8.db")
    seedBaselineV7Rows(rawDb)
    rawDb.close()

    val migratedDb = openDiskDb(dbFile.absolutePath)
    try {
      runBlocking {
        val sqlDb = migratedDb.openHelper.writableDatabase

        // 1. Existing counts fully preserved
        assertEquals(5, migratedDb.studentDao().countStudents("s7"))
        assertEquals(2, migratedDb.gradesExamsDao().countExams("s7"))
        assertEquals(2, migratedDb.gradesExamsDao().countAllGrades("s7"))
        assertEquals(1, migratedDb.attendanceDao().countAttendanceRecords("s7"))
        assertEquals(2, migratedDb.teacherDao().countTeachers("s7"))
        assertEquals(1, migratedDb.teacherDao().countAssignmentsForTeacher("s7", "t7_1"))
        assertEquals(1, migratedDb.teacherDao().countAssignmentsForTeacher("s7", "t7_2"))

        // 2. Conservative enrollment backfill (5 students -> 5 initial records, no fabricated history)
        assertEquals(5, migratedDb.studentEnrollmentDao().countEnrollments("s7"))

        val activeEnr = migratedDb.studentEnrollmentDao().getCurrentEnrollmentForStudent("s7", "st_active")
        assertNotNull(activeEnr)
        assertEquals(EnrollmentRecordStatus.ACTIVE.name, activeEnr?.enrollmentStatus)
        assertTrue(activeEnr?.isCurrent == true)
        assertNull(activeEnr?.endDateIso)
        assertEquals("sec7_a", activeEnr?.sectionId)

        // Archived ACTIVE student MUST NOT become isCurrent = true and MUST NOT fabricate endDateIso from updatedAtEpochMs
        assertNull(migratedDb.studentEnrollmentDao().getCurrentEnrollmentForStudent("s7", "st_archived"))
        val archivedList = migratedDb.studentEnrollmentDao().observeEnrollmentsForStudent("s7", "st_archived").first()
        assertEquals(1, archivedList.size)
        assertEquals(EnrollmentRecordStatus.ACTIVE.name, archivedList[0].enrollmentStatus)
        assertEquals(false, archivedList[0].isCurrent)
        assertNull(archivedList[0].endDateIso)
        assertEquals(1705000000000L, archivedList[0].updatedAtEpochMs)
        assertTrue(archivedList[0].reasonAr.contains("isArchived=1"))

        // TRANSFERRED student MUST become TRANSFERRED_OUT (never ACTIVE), isCurrent = false, and endDateIso = null
        val transferredList = migratedDb.studentEnrollmentDao().observeEnrollmentsForStudent("s7", "st_transferred").first()
        assertEquals(1, transferredList.size)
        assertEquals(EnrollmentRecordStatus.TRANSFERRED_OUT.name, transferredList[0].enrollmentStatus)
        assertEquals(false, transferredList[0].isCurrent)
        assertNull(transferredList[0].endDateIso)
        assertEquals(1706000000000L, transferredList[0].updatedAtEpochMs)

        val withdrawnList = migratedDb.studentEnrollmentDao().observeEnrollmentsForStudent("s7", "st_withdrawn").first()
        assertEquals(EnrollmentRecordStatus.WITHDRAWN.name, withdrawnList[0].enrollmentStatus)
        assertEquals(false, withdrawnList[0].isCurrent)
        assertNull(withdrawnList[0].endDateIso)

        val graduatedList = migratedDb.studentEnrollmentDao().observeEnrollmentsForStudent("s7", "st_graduated").first()
        assertEquals(EnrollmentRecordStatus.GRADUATED.name, graduatedList[0].enrollmentStatus)
        assertEquals(false, graduatedList[0].isCurrent)
        assertNull(graduatedList[0].endDateIso)

        // 3. academicTerm defaults to UNSPECIFIED on legacy exams; NO weightPercent column exists
        assertEquals(AcademicTerm.UNSPECIFIED.name, migratedDb.gradesExamsDao().getExamById("s7", "ex7_1")?.academicTerm)
        assertEquals(AcademicTerm.UNSPECIFIED.name, migratedDb.gradesExamsDao().getExamById("s7", "ex7_2")?.academicTerm)
        val examCols = mutableSetOf<String>()
        sqlDb.query("PRAGMA table_info(`local_exams`)").use { c ->
          while (c.moveToNext()) examCols += c.getString(1)
        }
        assertTrue("local_exams must contain academicTerm", "academicTerm" in examCols)
        assertTrue("local_exams must NOT contain weightPercent in C4.2 (Decision D)", "weightPercent" !in examCols)

        // 4. Schema integrity: 28 tables, PRAGMA foreign_keys = ON, zero FK violations
        assertEquals(9, LocalSchoolDatabase.SCHEMA_VERSION)
        val schema8 = schemaFile(8)
        assertTrue("Exported schema 8.json must exist at ${schema8.absolutePath}", schema8.exists())
        val db8Obj = JSONObject(schema8.readText()).getJSONObject("database")
        assertEquals(8, db8Obj.getInt("version"))
        assertEquals(28, db8Obj.getJSONArray("entities").length())
        sqlDb.query("PRAGMA foreign_keys").use { c ->
          assertTrue(c.moveToFirst())
          assertEquals(1, c.getInt(0))
        }
        sqlDb.query("PRAGMA foreign_key_check").use { c ->
          assertEquals(0, c.count)
        }

        // 5. Partial unique index blocks a SECOND isCurrent = 1 enrollment, allows historical isCurrent = 0
        assertSqlRejected(
          sqlDb,
          "Second isCurrent = 1 enrollment for same student must be rejected",
          "INSERT INTO local_student_enrollments VALUES ('enr_dup_cur', 's7', 'st_active', 'y7', 'g7', 'sec7_b', 'ACTIVE', '2026-12-01', NULL, 1, 'dup', 'p_admin', 'PRINCIPAL', 1700000000001, 1700000000001)",
        )
        migratedDb.studentEnrollmentDao().insertEnrollment(
          LocalStudentEnrollmentEntity(
            id = "enr_hist_ok",
            schoolId = "s7",
            studentId = "st_active",
            academicYearId = "y7",
            gradeLevelId = "g7",
            sectionId = "sec7_b",
            enrollmentStatus = EnrollmentRecordStatus.TRANSFERRED_OUT.name,
            startDateIso = "2026-09-21",
            endDateIso = "2026-10-01",
            isCurrent = false,
            reasonAr = "قيد تاريخي اختباري",
            recordedByProfileId = "p_admin",
            recordedByRole = "PRINCIPAL",
            createdAtEpochMs = 1700000000002L,
            updatedAtEpochMs = 1700000000002L,
          ),
        )
        assertEquals(2, migratedDb.studentEnrollmentDao().observeEnrollmentsForStudent("s7", "st_active").first().size)
        assertSqlRejected(
          sqlDb,
          "Updating historical enrollment to isCurrent = 1 while another current row exists must be rejected",
          "UPDATE local_student_enrollments SET isCurrent = 1 WHERE id = 'enr_hist_ok'",
        )

        // 6. Single-owner constraint blocks a second teacher on (academicYearId, sectionId, subjectId)
        assertSqlRejected(
          sqlDb,
          "Second teacher on same (academicYearId, sectionId, subjectId) must be rejected",
          "INSERT INTO local_teacher_assignments VALUES ('asg_conflict', 's7', 'y7', 't7_2', 'sec7_a', 'sub7_math', 3, 1700000000010)",
        )

        // 7. Foreign key RESTRICT checks on both new tables
        assertSqlRejected(
          sqlDb,
          "Orphan studentId in local_student_enrollments must be rejected",
          "INSERT INTO local_student_enrollments VALUES ('enr_orphan', 's7', 'missing_std', 'y7', 'g7', 'sec7_a', 'ACTIVE', '2026-09-21', NULL, 1, '', 'p_admin', 'PRINCIPAL', 1000, 1000)",
        )
        assertSqlRejected(
          sqlDb,
          "Orphan examId in local_academic_change_logs must be rejected",
          "INSERT INTO local_academic_change_logs VALUES ('log_orphan', 's7', 'y7', NULL, 'sec7_a', 'sub7_math', 'missing_exam', 'EXAM_APPROVED_LOCKED', 'OFFICIAL_LOCKED', NULL, NULL, NULL, 'p_admin', 'PRINCIPAL', 1000)",
        )

        // 8. Append-only enforcement (triggers block UPDATE and DELETE) + exam-level timeline join
        migratedDb.academicChangeLogDao().insertLog(
          LocalAcademicChangeLogEntity(
            id = "log_exam_lock",
            schoolId = "s7",
            academicYearId = "y7",
            studentId = null, // Exam-level event stored ONCE without per-student duplication
            sectionId = "sec7_a",
            subjectId = "sub7_math",
            examId = "ex7_1",
            eventType = AcademicChangeEventType.EXAM_APPROVED_LOCKED.name,
            visibilityScope = AcademicChangeVisibilityScope.OFFICIAL_LOCKED.name,
            previousValue = "UNDER_REVIEW",
            newValue = "APPROVED_LOCKED",
            reasonAr = "اعتماد رسمي",
            actorProfileId = "p_admin",
            actorRole = "PRINCIPAL",
            createdAtEpochMs = 1700000000100L,
          ),
        )
        assertSqlRejected(
          sqlDb,
          "UPDATE on local_academic_change_logs must be rejected by append-only trigger",
          "UPDATE local_academic_change_logs SET reasonAr = 'tampered' WHERE id = 'log_exam_lock'",
        )
        assertSqlRejected(
          sqlDb,
          "DELETE on local_academic_change_logs must be rejected by append-only trigger",
          "DELETE FROM local_academic_change_logs WHERE id = 'log_exam_lock'",
        )

        // Exam-level event joins cleanly for st_active (who has grade in ex7_1) and NOT for st_withdrawn
        val stActiveTimeline = migratedDb.academicChangeLogDao().observeTimelineForStudentInYear("s7", "st_active", "y7").first()
        assertEquals(1, stActiveTimeline.size)
        assertEquals("log_exam_lock", stActiveTimeline[0].id)
        val stWithdrawnTimeline = migratedDb.academicChangeLogDao().observeTimelineForStudentInYear("s7", "st_withdrawn", "y7").first()
        assertTrue(stWithdrawnTimeline.isEmpty())
      }
    } finally {
      migratedDb.close()
    }
  }

  @Test
  fun `MIGRATION_7_8 aborts atomically without losing or deleting rows when duplicate teacher ownership exists`() {
    val (dbFile, rawDb) = createRealV7Database("c42_conflict_abort.db")
    seedBaselineV7Rows(rawDb)
    // Inject conflicting second teacher for (y7, sec7_a, sub7_math)
    rawDb.execSQL("INSERT INTO local_teacher_assignments VALUES ('asg7_conflict', 's7', 'y7', 't7_2', 'sec7_a', 'sub7_math', 3, 1700000000099)")
    rawDb.close()

    val db = openDiskDb(dbFile.absolutePath)
    try {
      runBlocking {
        db.studentDao().countStudents("s7")
        fail("MIGRATION_7_8 MUST abort when duplicate (academicYearId, sectionId, subjectId) teacher ownership exists")
      }
    } catch (e: IllegalStateException) {
      assertTrue(
        "Error message must explain duplicate teacher ownership conflict",
        e.message.orEmpty().contains("duplicate teacher ownership"),
      )
    } finally {
      if (db.isOpen) db.close()
    }

    // Verify DB stayed at v7 and ZERO rows were modified or deleted
    val checkRaw = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    assertEquals(7, checkRaw.version)
    checkRaw.rawQuery("SELECT COUNT(*) FROM local_teacher_assignments", null).use { c ->
      assertTrue(c.moveToFirst())
      assertEquals(3, c.getInt(0))
    }
    checkRaw.rawQuery("SELECT COUNT(*) FROM local_students", null).use { c ->
      assertTrue(c.moveToFirst())
      assertEquals(5, c.getInt(0))
    }
    checkRaw.close()
  }

  @Test
  fun `MIGRATION_7_8 aborts atomically without fabricating status when unknown student enrollmentStatus exists`() {
    val (dbFile, rawDb) = createRealV7Database("c42_unknown_status_abort.db")
    seedBaselineV7Rows(rawDb)
    rawDb.execSQL("INSERT INTO local_students VALUES ('st_unknown', 's7', 'y7', 'g7', 'sec7_a', 'S-99', 'حالة مجهولة', 'MALE', '2013-01-01', 'ولي', '0789', 'بغداد', 'MYSTERY_STATE', '', 0, 0, 1700000000000, 1700000000000)")
    rawDb.close()

    val db = openDiskDb(dbFile.absolutePath)
    try {
      runBlocking {
        db.studentDao().countStudents("s7")
        fail("MIGRATION_7_8 MUST abort when unknown enrollmentStatus exists in local_students")
      }
    } catch (e: IllegalStateException) {
      assertTrue(
        "Error message must explain unrecognized enrollmentStatus",
        e.message.orEmpty().contains("unrecognized enrollmentStatus"),
      )
    } finally {
      if (db.isOpen) db.close()
    }

    val checkRaw = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    assertEquals(7, checkRaw.version)
    checkRaw.rawQuery("SELECT COUNT(*) FROM local_students", null).use { c ->
      assertTrue(c.moveToFirst())
      assertEquals(6, c.getInt(0))
    }
    checkRaw.close()
  }

  @Test
  fun `fresh v8 database created via onCreate installs partial unique index, single owner constraint, and append-only triggers`() {
    val dbFile = tempFolder.newFile("c42_fresh_v8.db")
    val freshDb = openDiskDb(dbFile.absolutePath)
    try {
      runBlocking {
        val sqlDb = freshDb.openHelper.writableDatabase
        sqlDb.execSQL("INSERT INTO local_schools VALUES ('sf', 'IRQ-F', 'مدرسة حديثة', 'بغداد', 'الكرخ', 'تربية الكرخ', 'MIXED', 'مدير', 1, 0, 1000, 1000, 'PRIVATE', 1, NULL)")
        sqlDb.execSQL("INSERT INTO local_academic_years VALUES ('yf', 'sf', '2026-2027', '2026-09-21', '2027-06-15', 1, 0, 1000)")
        sqlDb.execSQL("INSERT INTO local_grade_levels VALUES ('gf', 'sf', 'الأول المتوسط', 'INTERMEDIATE', 1, 0, 1000, 1000)")
        sqlDb.execSQL("INSERT INTO local_sections VALUES ('secf', 'sf', 'yf', 'gf', 'أ', 30, '101', 0, 1000, 1000)")
        sqlDb.execSQL("INSERT INTO local_subjects VALUES ('subf', 'sf', 'الرياضيات', 'MATH', 5, 0, 1000, 1000)")
        sqlDb.execSQL("INSERT INTO local_teachers VALUES ('tf1', 'sf', 'TF-1', 'معلم 1', 'رياضيات', '0770', 'a@b.c', '2020-01-01', 'ACTIVE', 0, 0, 1000, 1000)")
        sqlDb.execSQL("INSERT INTO local_teachers VALUES ('tf2', 'sf', 'TF-2', 'معلم 2', 'رياضيات', '0771', 'd@e.f', '2020-01-01', 'ACTIVE', 0, 0, 1000, 1000)")
        sqlDb.execSQL("INSERT INTO local_students VALUES ('stf', 'sf', 'yf', 'gf', 'secf', 'SF-01', 'طالب', 'MALE', '2013-01-01', 'ولي', '0780', 'بغداد', 'ACTIVE', '', 0, 0, 1000, 1000)")

        // Single teacher owner
        sqlDb.execSQL("INSERT INTO local_teacher_assignments VALUES ('asgf1', 'sf', 'yf', 'tf1', 'secf', 'subf', 5, 1000)")
        assertSqlRejected(
          sqlDb,
          "Fresh v8 DB must block duplicate teacher owner",
          "INSERT INTO local_teacher_assignments VALUES ('asgf2', 'sf', 'yf', 'tf2', 'secf', 'subf', 4, 1001)",
        )

        // Single isCurrent = 1 enrollment
        sqlDb.execSQL("INSERT INTO local_student_enrollments VALUES ('enrf1', 'sf', 'stf', 'yf', 'gf', 'secf', 'ACTIVE', '2026-09-21', NULL, 1, '', 'p', 'PRINCIPAL', 1000, 1000)")
        assertSqlRejected(
          sqlDb,
          "Fresh v8 DB must block second isCurrent = 1 enrollment",
          "INSERT INTO local_student_enrollments VALUES ('enrf2', 'sf', 'stf', 'yf', 'gf', 'secf', 'ACTIVE', '2026-10-01', NULL, 1, '', 'p', 'PRINCIPAL', 1001, 1001)",
        )

        // Append-only triggers
        sqlDb.execSQL("INSERT INTO local_academic_change_logs VALUES ('logf1', 'sf', 'yf', 'stf', 'secf', NULL, NULL, 'STUDENT_ENROLLED', 'ADMIN_ONLY', NULL, 'yf/gf/secf', NULL, 'p', 'PRINCIPAL', 1000)")
        assertSqlRejected(
          sqlDb,
          "Fresh v8 DB must block UPDATE on append-only change logs",
          "UPDATE local_academic_change_logs SET newValue = 'x' WHERE id = 'logf1'",
        )
        assertSqlRejected(
          sqlDb,
          "Fresh v8 DB must block DELETE on append-only change logs",
          "DELETE FROM local_academic_change_logs WHERE id = 'logf1'",
        )
      }
    } finally {
      freshDb.close()
    }
    assertTrue(LocalSchoolMigrations.ALL_MIGRATIONS.any { it.startVersion == 7 && it.endVersion == 8 })
  }
}
