package com.iraqischool.platform

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.sync.DraftEntityType
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalSchoolDatabaseAndMigrationTest {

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
      .addMigrations(*com.iraqischool.platform.local.data.db.LocalSchoolMigrations.ALL_MIGRATIONS)
      .addCallback(object : androidx.room.RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
          super.onOpen(db)
          db.execSQL("PRAGMA foreign_keys = ON")
        }
      })
      .build()
      .also { openedDbs.add(it) }
  }

  @Test
  fun `seeder creates exactly one Iraqi demo school and never duplicates on repeat or concurrent calls`() =
    runBlocking {
      val dbName = "test_seed_idempotent_${System.nanoTime()}.db"
      val db = openDiskDb(dbName)
      val dao = db.localSchoolDao()
      val seeder = IraqiDemoSchoolSeeder(dao)

      val first = seeder.ensureSeeded()
      assertTrue("First seed run must insert rows", first.insertedNow)

      val second = seeder.ensureSeeded()
      assertFalse("Second seed run must be a no-op", second.insertedNow)

      val concurrent = (1..5).map {
        async(Dispatchers.Default) { seeder.ensureSeeded() }
      }.awaitAll()
      assertTrue(concurrent.none { it.insertedNow })

      assertEquals(1, dao.countSchools())
      assertEquals(6, dao.countStaffProfiles(first.schoolId))
      assertEquals(1, dao.observeAcademicYears(first.schoolId).first().size)
      assertNotNull(dao.getSeedMetadata(IraqiDemoSchoolSeeder.SEED_KEY_V1))
      assertEquals(1, dao.countAuditLogs(first.schoolId))
    }

  @Test
  fun `data persists across database close and reopen on disk`() = runBlocking {
    val dbName = "test_persist_reopen_${System.nanoTime()}.db"

    // Session 1: seed, update school name, add academic year
    val db1 = openDiskDb(dbName)
    val repo1 = LocalSchoolFoundationRepository(db1.localSchoolDao(), IraqiDemoSchoolSeeder(db1.localSchoolDao()))
    val seed = repo1.ensureDemoSchoolSeeded()
    val updated = repo1.updateSchoolProfile(
      schoolId = seed.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = seed.defaultPrincipalProfileId,
      newName = "ثانوية دجلة التجريبية",
      newDistrict = "المنصور",
    )
    assertTrue(updated is LocalRepositoryResult.Success)
    val yearAdded = repo1.addAcademicYear(
      schoolId = seed.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = seed.defaultPrincipalProfileId,
      label = "2026-2027",
      startDateIso = "2026-09-20",
      endDateIso = "2027-06-15",
    )
    assertTrue(yearAdded is LocalRepositoryResult.Success)
    db1.close()

    // Session 2: reopen fresh instance against same file and re-run seeder
    val db2 = openDiskDb(dbName)
    val repo2 = LocalSchoolFoundationRepository(db2.localSchoolDao(), IraqiDemoSchoolSeeder(db2.localSchoolDao()))
    val reseed = repo2.ensureDemoSchoolSeeded()
    assertFalse("Seeder must NOT overwrite or duplicate existing school after reopen", reseed.insertedNow)

    val school = db2.localSchoolDao().getSchoolById(seed.schoolId)
    assertNotNull(school)
    assertEquals("ثانوية دجلة التجريبية", school!!.name)
    assertEquals("المنصور", school.district)
    assertEquals(2, db2.localSchoolDao().observeAcademicYears(seed.schoolId).first().size)
    assertEquals(3, db2.localSchoolDao().countAuditLogs(seed.schoolId))
  }

  @Test
  fun `purging DraftDatabase never affects LocalSchoolDatabase`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = openDiskDb("test_isolation_local_${System.nanoTime()}.db")
    val repo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), IraqiDemoSchoolSeeder(localDb.localSchoolDao()))
    val seed = repo.ensureDemoSchoolSeeded()

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { storeScope = it }
    val sessionStore = createTempSessionStore(tempFolder.root, scope)
    sessionStore.setSharedDeviceMode(false)

    val dDb = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { draftDb = it }
    val draftRepo = DraftRepository(dDb.draftDao(), TestAesGcmDraftCipher(), sessionStore)

    val createdDraft = draftRepo.createDraft(
      ownerUid = "uid_test",
      schoolId = seed.schoolId,
      academicYearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID,
      entityType = DraftEntityType.TASK_DRAFT,
      payloadJson = """{"title":"مهمة اختبار"}""",
    )
    assertTrue(createdDraft.isSuccess)
    assertEquals(1, draftRepo.countUnsyncedDrafts(null))

    // Purge drafts completely
    draftRepo.purgeAllDrafts()
    assertEquals(0, draftRepo.countUnsyncedDrafts(null))

    // Verify LocalSchoolDatabase is 100% untouched
    assertEquals(1, localDb.localSchoolDao().countSchools())
    assertEquals(6, localDb.localSchoolDao().countStaffProfiles(seed.schoolId))
    assertEquals(1, localDb.localSchoolDao().observeAcademicYears(seed.schoolId).first().size)
    assertEquals(1, localDb.localSchoolDao().countAuditLogs(seed.schoolId))
  }

  @Test
  fun `exported Room schema 1 json migrates to v2 via real MIGRATION_1_2 preserving all P2_1 rows and enforcing FKs`() {
    val schema1File = File(
      "schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/1.json"
    ).takeIf { it.exists() }
      ?: File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/1.json")

    assertTrue("Room exported schema 1.json must exist at ${schema1File.absolutePath}", schema1File.exists())

    val schema1Json = JSONObject(schema1File.readText())
    val db1Obj = schema1Json.getJSONObject("database")
    assertEquals(1, db1Obj.getInt("version"))

    val v1Entities = db1Obj.getJSONArray("entities")
    val v1Tables = (0 until v1Entities.length()).map { v1Entities.getJSONObject(it).getString("tableName") }.toSet()
    assertEquals(
      setOf(
        "local_schools",
        "local_academic_years",
        "local_staff_profiles",
        "local_audit_logs",
        "local_seed_metadata",
      ),
      v1Tables,
    )

    // Create real SQLite v1 file from exact exported schema 1.json statements
    val sqliteFile = tempFolder.newFile("migration_real_1_to_2.db")
    val rawDb = SQLiteDatabase.openOrCreateDatabase(sqliteFile, null)
    rawDb.execSQL("PRAGMA foreign_keys = ON")
    for (i in 0 until v1Entities.length()) {
      val entity = v1Entities.getJSONObject(i)
      val tableName = entity.getString("tableName")
      val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
      rawDb.execSQL(createSql)
      val indices = entity.optJSONArray("indices")
      if (indices != null) {
        for (j in 0 until indices.length()) {
          val indexSql = indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tableName)
          rawDb.execSQL(indexSql)
        }
      }
    }
    rawDb.version = 1

    // Seed P2.1 v1 rows across all 5 tables
    rawDb.execSQL(
      """
      INSERT INTO local_schools VALUES (
        'school_m1', 'IRQ-M1', 'مدرسة الترحيل التجريبية', 'بغداد', 'الرصافة',
        'تربية الرصافة', 'PRIMARY', 'مدير افتراضي', 1, 1, 1000, 1000
      )
      """.trimIndent()
    )
    rawDb.execSQL(
      """
      INSERT INTO local_academic_years VALUES (
        'year_m1', 'school_m1', '2025-2026', '2025-09-21', '2026-06-15', 1, 0, 1000
      )
      """.trimIndent()
    )
    rawDb.execSQL(
      """
      INSERT INTO local_staff_profiles VALUES (
        'prof_m1', 'school_m1', 'PRINCIPAL', 'مدير تجريبي', 'مدير', 1, 1, 1000, 1000
      )
      """.trimIndent()
    )
    rawDb.execSQL(
      """
      INSERT INTO local_audit_logs VALUES (
        'audit_m1', 'school_m1', 'prof_m1', 'PRINCIPAL', 'FOUNDATION', 'SEED', 1, 'تهيئة أولية', 1000
      )
      """.trimIndent()
    )
    rawDb.execSQL(
      """
      INSERT INTO local_seed_metadata VALUES (
        'seed_v1', 'school_m1', 1, 1000
      )
      """.trimIndent()
    )
    val setupQueries = db1Obj.optJSONArray("setupQueries")
    if (setupQueries != null) {
      for (i in 0 until setupQueries.length()) {
        rawDb.execSQL(setupQueries.getString(i))
      }
    }

    // Verify foreign key RESTRICT prevents orphan child row on v1
    var fkBlockedV1 = false
    try {
      rawDb.execSQL(
        """
        INSERT INTO local_academic_years VALUES (
          'year_orphan', 'missing_school', '2026-2027', '2026-09-20', '2027-06-15', 0, 0, 1001
        )
        """.trimIndent()
      )
    } catch (_: Exception) {
      fkBlockedV1 = true
    }
    assertTrue("PRAGMA foreign_keys = ON must reject orphan academic year rows", fkBlockedV1)
    rawDb.close()

    // Upgrade the REAL v1 file using production LocalSchoolDatabase + MIGRATION_1_2
    val migratedDb = openDiskDb(sqliteFile.absolutePath)
    runBlocking {
      val school = migratedDb.localSchoolDao().getSchoolById("school_m1")
      assertNotNull("School row from v1 must survive MIGRATION_1_2", school)
      assertEquals("مدرسة الترحيل التجريبية", school!!.name)
      assertEquals(1, migratedDb.localSchoolDao().observeAcademicYears("school_m1").first().size)
      assertEquals(1, migratedDb.localSchoolDao().countStaffProfiles("school_m1"))
      assertEquals(1, migratedDb.localSchoolDao().countAuditLogs("school_m1"))
      assertNotNull(migratedDb.localSchoolDao().getSeedMetadata("seed_v1"))

      // Verify new P2.2 tables work and enforce FK RESTRICT
      val seeder = com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder(migratedDb.p22SeedDao())
      assertTrue("P2.2 seeder must populate migrated v1->v2 DB once", seeder.ensureSeeded("school_m1"))
      assertFalse("P2.2 seeder must be idempotent on repeat", seeder.ensureSeeded("school_m1"))
      assertEquals(4, migratedDb.schoolStructureDao().observeGradeLevels("school_m1").first().size)
      assertEquals(6, migratedDb.schoolStructureDao().observeSections("school_m1").first().size)
      assertEquals(5, migratedDb.schoolStructureDao().observeSubjects("school_m1").first().size)
      assertEquals(4, migratedDb.teacherDao().observeTeachers("school_m1").first().size)
      assertEquals(6, migratedDb.teacherDao().observeAssignments("school_m1").first().size)
      assertEquals(8, migratedDb.studentDao().observeStudents("school_m1").first().size)

      // Orphan insert into new P2.2 table must fail via ON DELETE RESTRICT / FK
      var fkBlockedV2 = false
      try {
        migratedDb.openHelper.writableDatabase.execSQL(
          """
          INSERT INTO local_students VALUES (
            'std_orphan', 'school_m1', 'year_m1', 'missing_grade', 'missing_sec',
            'BAD-1', 'طالب يتيم', 'MALE', '2015-01-01', 'ولي أمر', '0770', '', 'ACTIVE', '', 0, 0, 1000, 1000
          )
          """.trimIndent()
        )
      } catch (_: Exception) {
        fkBlockedV2 = true
      }
      assertTrue("PRAGMA foreign_keys = ON must reject orphan student rows after MIGRATION_1_2", fkBlockedV2)
    }
    migratedDb.close()
  }

  @Test
  fun `exported Room schema 2 json migrates to v3 via real MIGRATION_2_3 preserving all P2_1 and P2_2 rows`() {
    val schema2File = File(
      "schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/2.json"
    ).takeIf { it.exists() }
      ?: File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/2.json")

    assertTrue("Room exported schema 2.json must exist at ${schema2File.absolutePath}", schema2File.exists())

    val schema2Json = JSONObject(schema2File.readText())
    val db2Obj = schema2Json.getJSONObject("database")
    assertEquals(2, db2Obj.getInt("version"))

    val entities = db2Obj.getJSONArray("entities")
    val tableNames = (0 until entities.length()).map { entities.getJSONObject(it).getString("tableName") }.toSet()
    assertEquals(
      setOf(
        "local_schools",
        "local_academic_years",
        "local_staff_profiles",
        "local_audit_logs",
        "local_seed_metadata",
        "local_grade_levels",
        "local_sections",
        "local_subjects",
        "local_teachers",
        "local_teacher_assignments",
        "local_students",
      ),
      tableNames,
    )

    // Create real SQLite v2 file from exact exported 2.json DDL
    val sqliteFile = tempFolder.newFile("migration_real_2_to_3.db")
    val rawDb = SQLiteDatabase.openOrCreateDatabase(sqliteFile, null)
    rawDb.execSQL("PRAGMA foreign_keys = ON")
    for (i in 0 until entities.length()) {
      val entity = entities.getJSONObject(i)
      val tableName = entity.getString("tableName")
      val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
      rawDb.execSQL(createSql)
      val indices = entity.optJSONArray("indices")
      if (indices != null) {
        for (j in 0 until indices.length()) {
          val indexSql = indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tableName)
          rawDb.execSQL(indexSql)
        }
      }
    }
    rawDb.execSQL("INSERT INTO local_schools VALUES ('s2', 'IRQ-2', 'مدرسة ترحيل P2.2', 'بغداد', 'الكرخ', 'تربية الكرخ', 'PRIMARY', 'مدير', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_academic_years VALUES ('y2', 's2', '2025-2026', '2025-09-21', '2026-06-15', 1, 0, 1000)")
    rawDb.execSQL("INSERT INTO local_grade_levels VALUES ('g2', 's2', 'الأول الابتدائي', 'PRIMARY', 1, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_sections VALUES ('sec2', 's2', 'y2', 'g2', 'أ', 30, '101', 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_subjects VALUES ('sub2', 's2', 'رياضيات', 'MATH', 5, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_students VALUES ('std2', 's2', 'y2', 'g2', 'sec2', 'STD-2', 'طالب باقي', 'MALE', '2019-01-01', 'ولي', '0770', '', 'ACTIVE', '', 0, 1, 1000, 1000)")
    val setupQueries = db2Obj.optJSONArray("setupQueries")
    if (setupQueries != null) {
      for (i in 0 until setupQueries.length()) rawDb.execSQL(setupQueries.getString(i))
    }
    rawDb.version = 2
    rawDb.close()

    // Open with production v3 LocalSchoolDatabase + MIGRATION_2_3
    val migratedDb = openDiskDb(sqliteFile.absolutePath)
    runBlocking {
      assertEquals("مدرسة ترحيل P2.2", migratedDb.localSchoolDao().getSchoolById("s2")?.name)
      assertEquals(1, migratedDb.studentDao().countStudents("s2"))
      assertEquals(0, migratedDb.attendanceDao().countAttendanceRecords("s2"))
      assertEquals(0, migratedDb.gradesExamsDao().countExams("s2"))

      val seeder = com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder(migratedDb.p22SeedDao())
      assertFalse("P2.2 seeder must not duplicate into existing migrated grade levels", seeder.ensureSeeded("s2"))

      // Verify FK RESTRICT blocks orphan attendance record after migration
      var fkBlocked = false
      try {
        migratedDb.openHelper.writableDatabase.execSQL(
          """
          INSERT INTO local_attendance_records VALUES (
            'att_bad', 's2', 'y2', 'g2', 'sec2', 'missing_student', '2026-12-21', 'PRESENT', '', 'p', 'TEACHER', 0, 1000, 1000
          )
          """.trimIndent()
        )
      } catch (_: Exception) {
        fkBlocked = true
      }
      assertTrue("PRAGMA foreign_keys = ON must reject orphan attendance rows after MIGRATION_2_3", fkBlocked)
    }
    migratedDb.close()
  }

  @Test
  fun `exported Room schema 3 json migrates to v4 via real MIGRATION_3_4 preserving all P2_1 to P2_3 rows`() {
    val schema3File = File(
      "schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/3.json"
    ).takeIf { it.exists() }
      ?: File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/3.json")

    assertTrue("Room exported schema 3.json must exist at ${schema3File.absolutePath}", schema3File.exists())

    val schema3Json = JSONObject(schema3File.readText())
    val db3Obj = schema3Json.getJSONObject("database")
    assertEquals(3, db3Obj.getInt("version"))

    val entities = db3Obj.getJSONArray("entities")
    val sqliteFile = tempFolder.newFile("migration_real_3_to_4.db")
    val rawDb = SQLiteDatabase.openOrCreateDatabase(sqliteFile, null)
    rawDb.execSQL("PRAGMA foreign_keys = ON")
    for (i in 0 until entities.length()) {
      val entity = entities.getJSONObject(i)
      val tableName = entity.getString("tableName")
      val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
      rawDb.execSQL(createSql)
      val indices = entity.optJSONArray("indices")
      if (indices != null) {
        for (j in 0 until indices.length()) {
          val indexSql = indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tableName)
          rawDb.execSQL(indexSql)
        }
      }
    }
    rawDb.execSQL("INSERT INTO local_schools VALUES ('s3', 'IRQ-3', 'مدرسة ترحيل P2.3', 'بغداد', 'الكرخ', 'تربية الكرخ', 'PRIMARY', 'مدير', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_academic_years VALUES ('y3', 's3', '2025-2026', '2025-09-21', '2026-06-15', 1, 0, 1000)")
    rawDb.execSQL("INSERT INTO local_staff_profiles VALUES ('p3', 's3', 'PRINCIPAL', 'مدير تجريبي', 'مدير', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_grade_levels VALUES ('g3', 's3', 'الأول الابتدائي', 'PRIMARY', 1, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_sections VALUES ('sec3', 's3', 'y3', 'g3', 'أ', 30, '101', 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_subjects VALUES ('sub3', 's3', 'رياضيات', 'MATH', 5, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_students VALUES ('std3', 's3', 'y3', 'g3', 'sec3', 'STD-3', 'طالب محفوظ', 'MALE', '2019-01-01', 'ولي', '0770', '', 'ACTIVE', '', 0, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_exams VALUES ('ex3', 's3', 'y3', 'g3', 'sec3', 'sub3', 'امتحان محفوظ', 'MONTHLY', '2026-12-22', 100.0, 50.0, 'DRAFT', 0, NULL, NULL, NULL, 1, 1000, 1000)")
    val setupQueries = db3Obj.optJSONArray("setupQueries")
    if (setupQueries != null) {
      for (i in 0 until setupQueries.length()) rawDb.execSQL(setupQueries.getString(i))
    }
    rawDb.version = 3
    rawDb.close()

    val migratedDb = openDiskDb(sqliteFile.absolutePath)
    runBlocking {
      assertEquals("مدرسة ترحيل P2.3", migratedDb.localSchoolDao().getSchoolById("s3")?.name)
      assertEquals(1, migratedDb.studentDao().countStudents("s3"))
      assertEquals(1, migratedDb.gradesExamsDao().countExams("s3"))
      assertEquals(0, migratedDb.calendarEventDao().countEvents("s3"))
      assertEquals(0, migratedDb.schoolTaskDao().countTasks("s3"))

      // Verify FK RESTRICT blocks orphan calendar event and task rows
      var eventFkBlocked = false
      try {
        migratedDb.openHelper.writableDatabase.execSQL(
          """
          INSERT INTO local_calendar_events VALUES (
            'evt_bad', 's3', 'missing_year', NULL, NULL, 'حدث يتيم', '', 'SCHOOL_EVENT', '',
            '2026-12-25', '2026-12-25', NULL, NULL, 1, 'NONE', NULL, 'ACTIVE', NULL, 0,
            'p3', 'PRINCIPAL', 0, 1000, 1000
          )
          """.trimIndent(),
        )
      } catch (_: Exception) {
        eventFkBlocked = true
      }
      assertTrue("PRAGMA foreign_keys = ON must reject orphan calendar events after MIGRATION_3_4", eventFkBlocked)

      var taskFkBlocked = false
      try {
        migratedDb.openHelper.writableDatabase.execSQL(
          """
          INSERT INTO local_school_tasks VALUES (
            'task_bad', 's3', 'y3', 'مهمة يتيمة', '', 'missing_profile', 'TEACHER',
            '2026-12-21', '2026-12-25', NULL, 'MEDIUM', 'NEW', NULL, 0, 0, NULL,
            'p3', 'PRINCIPAL', 0, 1000, 1000
          )
          """.trimIndent(),
        )
      } catch (_: Exception) {
        taskFkBlocked = true
      }
      assertTrue("PRAGMA foreign_keys = ON must reject orphan tasks after MIGRATION_3_4", taskFkBlocked)
    }
    migratedDb.close()
  }

  @Test
  fun `exported Room schema 4 json migrates to v5 via real MIGRATION_4_5 preserving all P2_1 to P2_4 rows and enforcing FKs`() {
    val schema4File = File(
      "schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/4.json"
    ).takeIf { it.exists() }
      ?: File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/4.json")

    assertTrue("Room exported schema 4.json must exist at ${schema4File.absolutePath}", schema4File.exists())

    val schema4Json = JSONObject(schema4File.readText())
    val db4Obj = schema4Json.getJSONObject("database")
    assertEquals(4, db4Obj.getInt("version"))

    val entities = db4Obj.getJSONArray("entities")
    assertEquals(16, entities.length())
    val sqliteFile = tempFolder.newFile("migration_real_4_to_5.db")
    val rawDb = SQLiteDatabase.openOrCreateDatabase(sqliteFile, null)
    rawDb.execSQL("PRAGMA foreign_keys = ON")
    for (i in 0 until entities.length()) {
      val entity = entities.getJSONObject(i)
      val tableName = entity.getString("tableName")
      val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
      rawDb.execSQL(createSql)
      val indices = entity.optJSONArray("indices")
      if (indices != null) {
        for (j in 0 until indices.length()) {
          val indexSql = indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tableName)
          rawDb.execSQL(indexSql)
        }
      }
    }
    rawDb.execSQL("INSERT INTO local_schools VALUES ('s4', 'IRQ-4', 'مدرسة ترحيل P2.4', 'بغداد', 'الكرخ', 'تربية الكرخ', 'PRIMARY', 'مدير', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_academic_years VALUES ('y4', 's4', '2025-2026', '2025-09-21', '2026-06-15', 1, 0, 1000)")
    rawDb.execSQL("INSERT INTO local_staff_profiles VALUES ('p4', 's4', 'PRINCIPAL', 'مدير تجريبي', 'مدير', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_grade_levels VALUES ('g4', 's4', 'الأول الابتدائي', 'PRIMARY', 1, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_sections VALUES ('sec4', 's4', 'y4', 'g4', 'أ', 30, '101', 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_subjects VALUES ('sub4', 's4', 'رياضيات', 'MATH', 5, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_students VALUES ('std4', 's4', 'y4', 'g4', 'sec4', 'STD-4', 'طالب محفوظ 4', 'MALE', '2019-01-01', 'ولي', '0770', '', 'ACTIVE', '', 0, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_calendar_events VALUES ('evt4', 's4', 'y4', NULL, NULL, 'فعالية محفوظة', '', 'SCHOOL_EVENT', '', '2026-12-25', '2026-12-25', NULL, NULL, 1, 'NONE', NULL, 'ACTIVE', NULL, 0, 'p4', 'PRINCIPAL', 1, 1000, 1000)")
    val setupQueries = db4Obj.optJSONArray("setupQueries")
    if (setupQueries != null) {
      for (i in 0 until setupQueries.length()) rawDb.execSQL(setupQueries.getString(i))
    }
    rawDb.version = 4
    rawDb.close()

    val migratedDb = openDiskDb(sqliteFile.absolutePath)
    runBlocking {
      assertEquals("مدرسة ترحيل P2.4", migratedDb.localSchoolDao().getSchoolById("s4")?.name)
      assertEquals(1, migratedDb.studentDao().countStudents("s4"))
      assertEquals(1, migratedDb.calendarEventDao().countEvents("s4"))
      assertEquals(0, migratedDb.financeDao().countInvoices("s4"))
      assertEquals(0, migratedDb.financeDao().countVouchers("s4"))

      var invFkBlocked = false
      try {
        migratedDb.openHelper.writableDatabase.execSQL(
          """
          INSERT INTO local_student_invoices VALUES (
            'inv_bad', 's4', 'y4', 'missing_student', 'missing_cat', 'INV-BAD', 'فاتورة يتيمة',
            '2026-12-25', 100000, 0, 100000, 'UNPAID', NULL, 0, 0, 'p4', 'PRINCIPAL', 1000, 1000
          )
          """.trimIndent(),
        )
      } catch (_: Exception) {
        invFkBlocked = true
      }
      assertTrue("PRAGMA foreign_keys = ON must reject orphan invoices after MIGRATION_4_5", invFkBlocked)

      var lpFkBlocked = false
      try {
        migratedDb.openHelper.writableDatabase.execSQL(
          """
          INSERT INTO local_lesson_plans VALUES (
            'lp_bad', 's4', 'y4', 'missing_grade', 'sub4', NULL, 'خطة يتيمة', '', '2026-12-25', 45,
            '', '', '', 'DRAFT', 0, 0, 'p4', 'PRINCIPAL', 1000, 1000
          )
          """.trimIndent(),
        )
      } catch (_: Exception) {
        lpFkBlocked = true
      }
      assertTrue("PRAGMA foreign_keys = ON must reject orphan lesson plans after MIGRATION_4_5", lpFkBlocked)
    }
    migratedDb.close()
  }

  @Test
  fun `exported Room schema 5 json migrates to v6 via real MIGRATION_5_6 preserving all P2_1 to P2_5 rows and enforcing FKs`() {
    val schema5File = File(
      "schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/5.json"
    ).takeIf { it.exists() }
      ?: File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/5.json")

    assertTrue("Room exported schema 5.json must exist at ${schema5File.absolutePath}", schema5File.exists())

    val schema5Json = JSONObject(schema5File.readText())
    val db5Obj = schema5Json.getJSONObject("database")
    assertEquals(5, db5Obj.getInt("version"))

    val entities = db5Obj.getJSONArray("entities")
    assertEquals(22, entities.length())
    val sqliteFile = tempFolder.newFile("migration_real_5_to_6.db")
    val rawDb = SQLiteDatabase.openOrCreateDatabase(sqliteFile, null)
    rawDb.execSQL("PRAGMA foreign_keys = ON")
    for (i in 0 until entities.length()) {
      val entity = entities.getJSONObject(i)
      val tableName = entity.getString("tableName")
      val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
      rawDb.execSQL(createSql)
      val indices = entity.optJSONArray("indices")
      if (indices != null) {
        for (j in 0 until indices.length()) {
          val indexSql = indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tableName)
          rawDb.execSQL(indexSql)
        }
      }
    }
    rawDb.execSQL("INSERT INTO local_schools VALUES ('s5', 'IRQ-5', 'مدرسة ترحيل P2.5', 'بغداد', 'الكرخ', 'تربية الكرخ', 'PRIMARY', 'مدير', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_academic_years VALUES ('y5', 's5', '2025-2026', '2025-09-21', '2026-06-15', 1, 0, 1000)")
    rawDb.execSQL("INSERT INTO local_staff_profiles VALUES ('p5', 's5', 'PRINCIPAL', 'مدير تجريبي', 'مدير', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_grade_levels VALUES ('g5', 's5', 'الأول الابتدائي', 'PRIMARY', 1, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_sections VALUES ('sec5', 's5', 'y5', 'g5', 'أ', 30, '101', 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_subjects VALUES ('sub5', 's5', 'رياضيات', 'MATH', 5, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_students VALUES ('std5', 's5', 'y5', 'g5', 'sec5', 'STD-5', 'طالب محفوظ 5', 'MALE', '2019-01-01', 'ولي', '0770', '', 'ACTIVE', '', 0, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_finance_categories VALUES ('fc5', 's5', 'FEE-5', 'رسوم دراسية', 'INCOME', '', 0, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_student_invoices VALUES ('inv5', 's5', 'y5', 'std5', 'fc5', 'INV-5', 'قسط محفوظ', '2026-12-25', 500000, 0, 500000, 'UNPAID', NULL, 0, 1, 'p5', 'PRINCIPAL', 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_lesson_plans VALUES ('lp5', 's5', 'y5', 'g5', 'sub5', NULL, 'خطة محفوظة', '', '2026-12-25', 45, '', '', '', 'DRAFT', 0, 1, 'p5', 'PRINCIPAL', 1000, 1000)")
    val setupQueries = db5Obj.optJSONArray("setupQueries")
    if (setupQueries != null) {
      for (i in 0 until setupQueries.length()) rawDb.execSQL(setupQueries.getString(i))
    }
    rawDb.version = 5
    rawDb.close()

    val migratedDb = openDiskDb(sqliteFile.absolutePath)
    runBlocking {
      assertEquals("مدرسة ترحيل P2.5", migratedDb.localSchoolDao().getSchoolById("s5")?.name)
      assertEquals(1, migratedDb.studentDao().countStudents("s5"))
      assertEquals(1, migratedDb.financeDao().countInvoices("s5"))
      assertEquals(0, migratedDb.digitalOfficeDao().countDocuments("s5"))

      var docFkBlocked = false
      try {
        migratedDb.openHelper.writableDatabase.execSQL(
          """
          INSERT INTO local_office_documents VALUES (
            'doc_bad', 's5', 'missing_year', 'IN-BAD-1', 'INCOMING', 'موضوع', '', 'جهة',
            '2026-12-20', NULL, 'NORMAL', 'DRAFT', NULL, 0, 0, 0, 'p5', 'PRINCIPAL',
            NULL, NULL, NULL, 1000, 1000
          )
          """.trimIndent(),
        )
      } catch (_: Exception) {
        docFkBlocked = true
      }
      assertTrue("PRAGMA foreign_keys = ON must reject orphan office documents after MIGRATION_5_6", docFkBlocked)

      var attFkBlocked = false
      try {
        migratedDb.openHelper.writableDatabase.execSQL(
          """
          INSERT INTO local_office_attachments VALUES (
            'att_bad', 's5', 'missing_doc', 'bad.pdf', 'PDF', 'note', 10, 'p5', 'PRINCIPAL', 0, 1000
          )
          """.trimIndent(),
        )
      } catch (_: Exception) {
        attFkBlocked = true
      }
      assertTrue("PRAGMA foreign_keys = ON must reject orphan office attachments after MIGRATION_5_6", attFkBlocked)
    }
    migratedDb.close()
  }

  @Test
  fun `exported Room schema 6 json contains all 25 tables and v8 DB mismatch throws instead of wiping data`() {
    val schema6File = File(
      "schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/6.json"
    ).takeIf { it.exists() }
      ?: File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/6.json")

    assertTrue("Room exported schema 6.json must exist at ${schema6File.absolutePath}", schema6File.exists())

    val schema6Json = JSONObject(schema6File.readText())
    val db6Obj = schema6Json.getJSONObject("database")
    assertEquals(6, db6Obj.getInt("version"))

    val entities = db6Obj.getJSONArray("entities")
    val tableNames = (0 until entities.length()).map { entities.getJSONObject(it).getString("tableName") }.toSet()
    assertEquals(
      setOf(
        "local_schools",
        "local_academic_years",
        "local_staff_profiles",
        "local_audit_logs",
        "local_seed_metadata",
        "local_grade_levels",
        "local_sections",
        "local_subjects",
        "local_teachers",
        "local_teacher_assignments",
        "local_students",
        "local_attendance_records",
        "local_exams",
        "local_student_grades",
        "local_calendar_events",
        "local_school_tasks",
        "local_finance_categories",
        "local_student_invoices",
        "local_financial_vouchers",
        "local_lesson_plans",
        "local_question_bank",
        "local_classroom_notes",
        "local_office_documents",
        "local_office_attachments",
        "local_office_workflow_logs",
      ),
      tableNames,
    )

    val v8File = tempFolder.newFile("future_version_v8.db")
    val v8Raw = SQLiteDatabase.openOrCreateDatabase(v8File, null)
    v8Raw.execSQL("CREATE TABLE future_table (id TEXT PRIMARY KEY)")
    v8Raw.execSQL("INSERT INTO future_table VALUES ('keep_v8')")
    v8Raw.version = 8
    v8Raw.close()

    val mismatchDb = openDiskDb(v8File.absolutePath)
    try {
      runBlocking { mismatchDb.localSchoolDao().countSchools() }
      fail("Opening a v8 DB with v7 LocalSchoolDatabase without migration must throw instead of destructively wiping data")
    } catch (_: IllegalStateException) {
      // Expected: NO fallbackToDestructiveMigration() configured
    } finally {
      if (mismatchDb.isOpen) mismatchDb.close()
    }

    val checkRaw = SQLiteDatabase.openDatabase(v8File.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    checkRaw.rawQuery("SELECT id FROM future_table", null).use { c ->
      assertTrue(c.moveToFirst())
      assertEquals("keep_v8", c.getString(0))
    }
    checkRaw.close()
  }

  @Test
  fun `exported Room schema 6 json migrates to v7 via real MIGRATION_6_7 preserving all rows and enforcing FKs without speculative linking`() {
    val schema6File = File(
      "schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/6.json"
    ).takeIf { it.exists() }
      ?: File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/6.json")
    val schema7File = File(
      "schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/7.json"
    ).takeIf { it.exists() }
      ?: File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/7.json")

    assertTrue("6.json must exist at ${schema6File.absolutePath}", schema6File.exists())
    assertTrue("7.json must exist at ${schema7File.absolutePath}", schema7File.exists())

    val db6Obj = JSONObject(schema6File.readText()).getJSONObject("database")
    val entities6 = db6Obj.getJSONArray("entities")
    assertEquals(25, entities6.length())

    val sqliteFile = tempFolder.newFile("migration_real_6_to_7.db")
    val rawDb = SQLiteDatabase.openOrCreateDatabase(sqliteFile, null)
    rawDb.execSQL("PRAGMA foreign_keys = ON")
    for (i in 0 until entities6.length()) {
      val entity = entities6.getJSONObject(i)
      val tableName = entity.getString("tableName")
      rawDb.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", tableName))
      val indices = entity.optJSONArray("indices")
      if (indices != null) {
        for (j in 0 until indices.length()) {
          rawDb.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tableName))
        }
      }
    }

    // Seed realistic v6 rows across all tables referenced by P3.2.1 requirements
    rawDb.execSQL("INSERT INTO local_schools VALUES ('s6', 'IRQ-6', 'مدرسة ترحيل P3.2.1', 'بغداد', 'الكرخ', 'تربية الكرخ', 'MIXED', 'مدير 6', 1, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_academic_years VALUES ('y6', 's6', '2025-2026', '2025-09-21', '2026-06-15', 1, 0, 1000)")
    rawDb.execSQL("INSERT INTO local_staff_profiles VALUES ('p6_principal', 's6', 'PRINCIPAL', 'مدير 6', 'مدير', 1, 1, 1000, 1000)")
    // Legacy TEACHER profile whose displayName matches fullName identically — MUST remain unlinked after migration!
    rawDb.execSQL("INSERT INTO local_staff_profiles VALUES ('p6_teacher_legacy', 's6', 'TEACHER', 'أ. علي الحسيني (تجريبي)', 'مدرس رياضيات', 1, 1, 1001, 1001)")
    rawDb.execSQL("INSERT INTO local_grade_levels VALUES ('g6', 's6', 'الأول المتوسط', 'INTERMEDIATE', 1, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_sections VALUES ('sec6', 's6', 'y6', 'g6', 'أ', 30, '201', 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_subjects VALUES ('sub6', 's6', 'الرياضيات', 'MATH', 5, 0, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_teachers VALUES ('t6_01', 's6', 'TCH-6-01', 'أ. علي الحسيني (تجريبي)', 'رياضيات', '0770', 't@example.invalid', '2020-01-01', 'ACTIVE', 0, 1, 1000, 1000)")
    rawDb.execSQL("INSERT INTO local_teacher_assignments VALUES ('asg6_01', 's6', 'y6', 't6_01', 'sec6', 'sub6', 5, 1000)")
    rawDb.execSQL(
      """
      INSERT INTO local_school_tasks (
        id, schoolId, academicYearId, title, description, assigneeProfileId, assigneeRole,
        createdDateIso, dueDateIso, dueTimeHm, priority, status, reminderMinutesBefore,
        reminderDismissed, isArchived, completedAtEpochMs, createdByProfileId, createdByRole,
        isDemoData, createdAtEpochMs, updatedAtEpochMs
      ) VALUES (
        'task6_01', 's6', 'y6', 'مهمة محفوظة', 'تفاصيل', 'p6_teacher_legacy', 'TEACHER',
        '2026-12-20', '2026-12-25', NULL, 'HIGH', 'OPEN', NULL,
        0, 0, NULL, 'p6_principal', 'PRINCIPAL',
        1, 1000, 1000
      )
      """.trimIndent(),
    )
    rawDb.execSQL("INSERT INTO local_office_documents VALUES ('doc6_01', 's6', 'y6', 'IN-6-001', 'INCOMING', 'كتاب محفوظ', 'نص', 'المديرية', '2026-12-20', NULL, 'NORMAL', 'DRAFT', 'p6_teacher_legacy', 0, 0, 1, 'p6_principal', 'PRINCIPAL', NULL, NULL, NULL, 1000, 1000)")

    val setupQueries = db6Obj.optJSONArray("setupQueries")
    if (setupQueries != null) {
      for (i in 0 until setupQueries.length()) rawDb.execSQL(setupQueries.getString(i))
    }
    rawDb.version = 6
    rawDb.close()

    val migratedDb = openDiskDb(sqliteFile.absolutePath)
    runBlocking {
      val sqlDb = migratedDb.openHelper.writableDatabase

      // 1. All v6 rows preserved intact
      assertEquals(2, migratedDb.localSchoolDao().countStaffProfiles("s6"))
      assertEquals("أ. علي الحسيني (تجريبي)", migratedDb.localSchoolDao().getStaffProfileById("s6", "p6_teacher_legacy")?.displayName)
      assertEquals(1, migratedDb.teacherDao().countTeachers("s6"))
      assertEquals("t6_01", migratedDb.teacherDao().getTeacherById("s6", "t6_01")?.id)
      assertEquals(1, migratedDb.teacherDao().countAssignmentsForTeacher("s6", "t6_01"))
      assertEquals(1, migratedDb.schoolTaskDao().countTasks("s6"))
      assertEquals(1, migratedDb.digitalOfficeDao().countDocuments("s6"))

      // 2. Legacy TEACHER profile MUST remain unlinked (zero speculative displayName matching!)
      assertEquals(0, migratedDb.localSchoolDao().countTeacherLinks("s6"))
      assertNull(migratedDb.localSchoolDao().getTeacherLinkByProfileId("s6", "p6_teacher_legacy"))

      // 3. PRAGMA foreign_keys = ON and zero FK violations
      sqlDb.query("PRAGMA foreign_keys").use { c ->
        assertTrue(c.moveToFirst())
        assertEquals(1, c.getInt(0))
      }
      sqlDb.query("PRAGMA foreign_key_check").use { c ->
        assertEquals(0, c.count)
      }

      // 4. Exported 7.json has 26 tables and non-unique index on local_staff_profiles(schoolId, roleName)
      val db7Obj = JSONObject(schema7File.readText()).getJSONObject("database")
      assertEquals(7, db7Obj.getInt("version"))
      assertEquals(26, db7Obj.getJSONArray("entities").length())
      var foundNonUniqueIdx = false
      sqlDb.query("PRAGMA index_list(`local_staff_profiles`)").use { c ->
        while (c.moveToNext()) {
          if (c.getString(1) == "index_local_staff_profiles_schoolId_roleName") {
            assertEquals("index_local_staff_profiles_schoolId_roleName must be non-unique after MIGRATION_6_7", 0, c.getInt(2))
            foundNonUniqueIdx = true
          }
        }
      }
      assertTrue("Non-unique index_local_staff_profiles_schoolId_roleName must exist after MIGRATION_6_7", foundNonUniqueIdx)

      // 5. Inserting a SECOND TEACHER profile in the same school now succeeds
      migratedDb.localSchoolDao().insertStaffProfile(
        com.iraqischool.platform.local.data.db.LocalStaffProfileEntity(
          id = "p6_teacher_second",
          schoolId = "s6",
          roleName = "TEACHER",
          displayName = "معلم ثانٍ تجريبي",
          jobTitleAr = "مدرس لغة عربية",
          isActive = true,
          isDemoData = true,
          createdAtEpochMs = 2000L,
          updatedAtEpochMs = 2000L,
        ),
      )
      assertEquals(2, migratedDb.localSchoolDao().countStaffProfilesByRole("s6", "TEACHER"))

      // 6. Orphan links rejected by FK constraints
      fun assertInsertRejected(label: String, sql: String) {
        var rejected = false
        try {
          sqlDb.execSQL(sql)
        } catch (_: Exception) {
          rejected = true
        }
        assertTrue(label, rejected)
      }
      assertInsertRejected(
        "Orphan profileId must be rejected",
        "INSERT INTO local_staff_teacher_links VALUES ('missing_prof', 's6', 't6_01', NULL, 2000)",
      )
      assertInsertRejected(
        "Orphan teacherId must be rejected",
        "INSERT INTO local_staff_teacher_links VALUES ('p6_teacher_legacy', 's6', 'missing_tchr', NULL, 2000)",
      )
      assertInsertRejected(
        "Orphan schoolId must be rejected",
        "INSERT INTO local_staff_teacher_links VALUES ('p6_teacher_legacy', 'missing_school', 't6_01', NULL, 2000)",
      )
      assertInsertRejected(
        "Orphan linkedByProfileId must be rejected",
        "INSERT INTO local_staff_teacher_links VALUES ('p6_teacher_legacy', 's6', 't6_01', 'missing_actor', 2000)",
      )

      // 7. Valid explicit link succeeds; duplicate profileId and duplicate teacherId are rejected
      sqlDb.execSQL("INSERT INTO local_staff_teacher_links VALUES ('p6_teacher_legacy', 's6', 't6_01', 'p6_principal', 2000)")
      assertInsertRejected(
        "Duplicate profileId PK must be rejected",
        "INSERT INTO local_staff_teacher_links VALUES ('p6_teacher_legacy', 's6', 't6_01', NULL, 2001)",
      )
      assertInsertRejected(
        "Duplicate teacherId UNIQUE must be rejected",
        "INSERT INTO local_staff_teacher_links VALUES ('p6_teacher_second', 's6', 't6_01', NULL, 2001)",
      )

      sqlDb.query("PRAGMA foreign_key_check").use { c ->
        assertEquals(0, c.count)
      }
    }
    migratedDb.close()
  }
}
