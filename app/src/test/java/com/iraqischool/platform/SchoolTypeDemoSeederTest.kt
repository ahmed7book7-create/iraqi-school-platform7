package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.SchoolType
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SchoolTypeDemoSeederTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val openedDbs = mutableListOf<LocalSchoolDatabase>()

  @After
  fun tearDown() {
    openedDbs.forEach { it.close() }
    openedDbs.clear()
  }

  private fun openDb(name: String): LocalSchoolDatabase {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    return Room.databaseBuilder(ctx, LocalSchoolDatabase::class.java, File(tempFolder.root, name).absolutePath)
      .addMigrations(*LocalSchoolMigrations.ALL_MIGRATIONS)
      .addCallback(object : androidx.room.RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
          super.onCreate(db)
          LocalSchoolMigrations.ensureSchemaV8IntegrityObjects(db)
        }

        override fun onOpen(db: SupportSQLiteDatabase) {
          super.onOpen(db)
          db.execSQL("PRAGMA foreign_keys = ON")
        }
      })
      .allowMainThreadQueries()
      .build()
      .also { openedDbs += it }
  }

  @Test
  fun `GOVERNMENT demo seed inserts zero TUITION_FEE categories, zero invoices, and accurate audit summary`() = runBlocking {
    val db = openDb("m4_gov_seed.db")
    val seed = IraqiDemoSchoolSeeder(db.localSchoolDao()).ensureSeeded(
      schoolType = SchoolType.GOVERNMENT,
      lockSchoolType = true,
    )
    P22AcademicDemoSeeder(db.p22SeedDao()).ensureSeeded(seed.schoolId)
    assertTrue(P25DemoSeeder(db.p25SeedDao()).ensureSeeded(seed.schoolId, SchoolType.GOVERNMENT))
    assertFalse(P25DemoSeeder(db.p25SeedDao()).ensureSeeded(seed.schoolId, SchoolType.GOVERNMENT))

    val school = db.localSchoolDao().getSchoolById(seed.schoolId)!!
    assertEquals("GOVERNMENT", school.schoolType)
    assertTrue(school.schoolTypeLocked)

    val categories = db.financeDao().observeCategories(seed.schoolId).first()
    assertEquals(3, categories.size)
    assertTrue(categories.none { it.categoryType == FinanceCategoryType.TUITION_FEE.name })
    assertTrue(db.financeDao().observeInvoices(seed.schoolId).first().isEmpty())
    val vouchers = db.financeDao().observeVouchers(seed.schoolId).first()
    assertEquals(5, vouchers.size)
    assertTrue(vouchers.all { it.invoiceId == null })

    val auditLogs = db.localSchoolDao().observeRecentAuditLogs(seed.schoolId, 20).first()
    val p25Log = auditLogs.first { it.id == "audit_seed_p25_v1" }
    assertTrue(p25Log.summaryAr.contains("مدرسة حكومية"))
    assertTrue(p25Log.summaryAr.contains("0 فواتير"))
  }

  @Test
  fun `PRIVATE demo seed preserves 5 categories, 7 invoices, and 8 vouchers`() = runBlocking {
    val db = openDb("m4_priv_seed.db")
    val seed = IraqiDemoSchoolSeeder(db.localSchoolDao()).ensureSeeded(
      schoolType = SchoolType.PRIVATE,
      lockSchoolType = true,
    )
    P22AcademicDemoSeeder(db.p22SeedDao()).ensureSeeded(seed.schoolId)
    assertTrue(P25DemoSeeder(db.p25SeedDao()).ensureSeeded(seed.schoolId, SchoolType.PRIVATE))

    assertEquals(5, db.financeDao().observeCategories(seed.schoolId).first().size)
    assertEquals(7, db.financeDao().observeInvoices(seed.schoolId).first().size)
    assertEquals(8, db.financeDao().observeVouchers(seed.schoolId).first().size)
  }
}
