package com.iraqischool.platform

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.security.SchoolTypePolicy
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SchoolTypeSchemaV9Test {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private fun schemaFile(version: Int): File {
    val candidates = listOf(
      File("schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/$version.json"),
      File("app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/$version.json"),
    )
    return candidates.firstOrNull { it.exists() } ?: candidates.first()
  }

  private fun createRawV8DatabaseFromSchema(dbFile: File) {
    val schema8 = JSONObject(schemaFile(8).readText()).getJSONObject("database")
    val entities = schema8.getJSONArray("entities")
    val sql = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    try {
      sql.execSQL("PRAGMA foreign_keys = OFF")
      for (i in 0 until entities.length()) {
        val entity = entities.getJSONObject(i)
        val table = entity.getString("tableName")
        val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", table)
        sql.execSQL(createSql)
        val indices = entity.optJSONArray("indices")
        if (indices != null) {
          for (j in 0 until indices.length()) {
            val idxSql = indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table)
            sql.execSQL(idxSql)
          }
        }
      }
      sql.execSQL(
        """
        INSERT INTO local_schools (
          id, code, name, governorate, district, educationDirectorate, stageType,
          principalDisplayName, isDemoData, seedVersion, createdAtEpochMs, updatedAtEpochMs
        ) VALUES (
          's8_legacy', 'IRQ-LEG-08', 'مدرسة قديمة تجريبية', 'بغداد', 'الرصافة', 'تربية الرصافة',
          'MIXED', 'المدير', 1, 1, 1700000000000, 1700000000000
        )
        """.trimIndent(),
      )
      sql.execSQL(
        """
        INSERT INTO local_academic_years (
          id, schoolId, label, startDateIso, endDateIso, isCurrent, isArchived, createdAtEpochMs
        ) VALUES ('y8', 's8_legacy', '2025-2026', '2025-09-21', '2026-06-15', 1, 0, 1700000000000)
        """.trimIndent(),
      )
      sql.execSQL(
        """
        INSERT INTO local_finance_categories (
          id, schoolId, code, nameAr, categoryType, description, isArchived, isDemoData, createdAtEpochMs, updatedAtEpochMs
        ) VALUES ('fc8', 's8_legacy', 'FEE-101', 'الأقساط الدراسية', 'TUITION_FEE', 'أقساط', 0, 1, 1700000000000, 1700000000000)
        """.trimIndent(),
      )
      sql.execSQL(
        """
        INSERT INTO local_grade_levels (id, schoolId, nameAr, stageType, sortOrder, isArchived, createdAtEpochMs, updatedAtEpochMs)
        VALUES ('gl8', 's8_legacy', 'الأول', 'PRIMARY', 1, 0, 1700000000000, 1700000000000)
        """.trimIndent(),
      )
      sql.execSQL(
        """
        INSERT INTO local_sections (id, schoolId, academicYearId, gradeLevelId, nameAr, capacity, roomLabel, isArchived, createdAtEpochMs, updatedAtEpochMs)
        VALUES ('sec8', 's8_legacy', 'y8', 'gl8', 'أ', 30, '101', 0, 1700000000000, 1700000000000)
        """.trimIndent(),
      )
      sql.execSQL(
        """
        INSERT INTO local_students (
          id, schoolId, academicYearId, gradeLevelId, sectionId, studentCode, fullName,
          gender, dateOfBirthIso, guardianName, guardianPhone, address, enrollmentStatus,
          notes, isArchived, isDemoData, createdAtEpochMs, updatedAtEpochMs
        ) VALUES (
          'st8', 's8_legacy', 'y8', 'gl8', 'sec8', 'ST-01', 'طالب تجريبي',
          'MALE', '2015-01-01', 'ولي أمر', '07700000000', 'بغداد', 'ACTIVE',
          '', 0, 1, 1700000000000, 1700000000000
        )
        """.trimIndent(),
      )
      sql.execSQL(
        """
        INSERT INTO local_student_invoices (
          id, schoolId, academicYearId, studentId, categoryId, invoiceNumber, title,
          dueDateIso, grossAmountIqd, discountIqd, netAmountIqd, status, cancelReasonAr,
          isArchived, isDemoData, createdByProfileId, createdByRole, createdAtEpochMs, updatedAtEpochMs
        ) VALUES (
          'inv8', 's8_legacy', 'y8', 'st8', 'fc8', 'INV-V8-001', 'قسط قديم',
          '2026-10-01', 500000, 50000, 450000, 'UNPAID', NULL,
          0, 1, 'prof8', 'ACCOUNTANT', 1700000000000, 1700000000000
        )
        """.trimIndent(),
      )
      sql.version = 8
    } finally {
      sql.close()
    }
  }

  @Test
  fun `SchoolTypePolicy exposes exact capabilities and fails closed on unknown values`() {
    val priv = SchoolTypePolicy.capabilitiesFor(SchoolType.PRIVATE)
    assertTrue(priv.financialModuleEnabled)
    assertTrue(priv.generalIncomeAndExpensesEnabled)
    assertTrue(priv.vouchersAndReversalsEnabled)
    assertTrue(priv.tuitionFeesEnabled)
    assertTrue(priv.studentInvoicesEnabled)
    assertTrue(priv.tuitionDiscountsEnabled)
    assertTrue(priv.installmentPlansEnabled)
    assertTrue(priv.tuitionReportsEnabled)
    assertTrue(priv.isCategoryTypeAllowedForNewEntries(FinanceCategoryType.TUITION_FEE))

    val gov = SchoolTypePolicy.capabilitiesFor(SchoolType.GOVERNMENT)
    assertTrue(gov.financialModuleEnabled)
    assertTrue(gov.generalIncomeAndExpensesEnabled)
    assertTrue(gov.vouchersAndReversalsEnabled)
    assertFalse(gov.tuitionFeesEnabled)
    assertFalse(gov.studentInvoicesEnabled)
    assertFalse(gov.tuitionDiscountsEnabled)
    assertFalse(gov.installmentPlansEnabled)
    assertFalse(gov.tuitionReportsEnabled)
    assertFalse(gov.isCategoryTypeAllowedForNewEntries(FinanceCategoryType.TUITION_FEE))
    assertTrue(gov.isCategoryTypeAllowedForNewEntries(FinanceCategoryType.INCOME))
    assertTrue(gov.isCategoryTypeAllowedForNewEntries(FinanceCategoryType.EXPENSE))

    assertNull(SchoolType.fromWireValue(null))
    assertNull(SchoolType.fromWireValue(""))
    assertNull(SchoolType.fromWireValue("private"))
    assertNull(SchoolType.fromWireValue("CHARTER"))
    assertNull(SchoolTypePolicy.resolveOrNull("UNKNOWN"))
    assertEquals(SchoolType.GOVERNMENT, SchoolTypePolicy.resolveRestrictive("UNKNOWN").schoolType)
  }

  @Test
  fun `MIGRATION_8_9 upgrades v8 database non-destructively defaulting legacy school to PRIVATE and locked`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = File(tempFolder.root, "legacy_v8_to_v9.db")
    createRawV8DatabaseFromSchema(dbFile)

    val migrated = Room.databaseBuilder(context, LocalSchoolDatabase::class.java, dbFile.absolutePath)
      .addMigrations(*LocalSchoolMigrations.ALL_MIGRATIONS)
      .addCallback(object : androidx.room.RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
          super.onOpen(db)
          db.execSQL("PRAGMA foreign_keys = ON")
        }
      })
      .allowMainThreadQueries()
      .build()

    try {
      val school = migrated.localSchoolDao().getSchoolById("s8_legacy")
      assertNotNull(school)
      assertEquals("PRIVATE", school!!.schoolType)
      assertTrue(school.schoolTypeLocked)
      assertNull(school.schoolTypeConfiguredAtEpochMs)
      assertEquals("مدرسة قديمة تجريبية", school.name)

      // Legacy financial records are completely preserved
      val invoice = migrated.financeDao().getInvoiceById("s8_legacy", "inv8")
      assertNotNull(invoice)
      assertEquals(450_000L, invoice!!.netAmountIqd)
      val cat = migrated.financeDao().getCategoryById("s8_legacy", "fc8")
      assertNotNull(cat)
      assertEquals("TUITION_FEE", cat!!.categoryType)

      // Schema v9 exported snapshot exists and matches version 9
      assertEquals(9, LocalSchoolDatabase.SCHEMA_VERSION)
      assertTrue(LocalSchoolMigrations.ALL_MIGRATIONS.any { it.startVersion == 8 && it.endVersion == 9 })
      val s9 = schemaFile(9)
      assertTrue("Exported schema 9.json must exist at ${s9.absolutePath}", s9.exists())
      val db9Obj = JSONObject(s9.readText()).getJSONObject("database")
      assertEquals(9, db9Obj.getInt("version"))

      // Foreign key integrity clean
      migrated.openHelper.readableDatabase.query("PRAGMA foreign_key_check").use { c ->
        assertEquals(0, c.count)
      }
      // Verify no SQLite trigger was added on local_student_invoices (deferred per owner decision)
      migrated.openHelper.readableDatabase.query(
        "SELECT name FROM sqlite_master WHERE type='trigger' AND tbl_name='local_student_invoices'",
      ).use { c ->
        assertEquals(0, c.count)
      }
    } finally {
      migrated.close()
    }
  }
}
