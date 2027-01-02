package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.repository.AnalyticsDataQualityRepository
import com.iraqischool.platform.local.data.repository.LocalDashboardRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.model.SchoolType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SchoolTypeDashboardAndAnalyticsTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var activeDb: LocalSchoolDatabase? = null

  @After
  fun tearDown() {
    activeDb?.close()
    activeDb = null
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
      .also { activeDb = it }
  }

  private suspend fun seedAll(db: LocalSchoolDatabase): String {
    val s = IraqiDemoSchoolSeeder(db.localSchoolDao()).ensureSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao()).ensureSeeded(s.schoolId)
    P23AcademicRecordsDemoSeeder(db.p23SeedDao()).ensureSeeded(s.schoolId)
    P24CalendarTasksDemoSeeder(db.p24SeedDao()).ensureSeeded(s.schoolId)
    P25DemoSeeder(db.p25SeedDao()).ensureSeeded(s.schoolId)
    P26DemoSeeder(db.p26SeedDao()).ensureSeeded(s.schoolId)
    return s.schoolId
  }

  @Test
  fun `Dashboard and Analytics separate tuition metrics cleanly for PRIVATE vs GOVERNMENT`() = runBlocking {
    val db = openDb("m3_dash_analytics.db")
    val schoolId = seedAll(db)
    val dashRepo = LocalDashboardRepository(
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
      todayIsoProvider = { "2027-01-15" }, // after demo due dates so overdue triggers in PRIVATE
    )
    val analyticsRepo = AnalyticsDataQualityRepository(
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
      todayIsoProvider = { "2027-01-15" },
    )

    // PRIVATE assertions
    val privDash = dashRepo.observeDashboard(schoolId, SchoolRole.PRINCIPAL).first()
    assertEquals(SchoolType.PRIVATE, privDash.schoolType)
    assertTrue(privDash.finance!!.tuitionEnabled)
    assertTrue(privDash.finance!!.overdueInvoicesCount > 0)
    assertEquals(2_350_000L, privDash.finance!!.totalRevenueIqd) // 700k + 400k + 1,000k + 250k
    val overdueAlert = privDash.alerts.firstOrNull { it.id == "alert_overdue_invoices" }
    assertNotNull(overdueAlert)
    assertEquals("fin_tab_invoices", overdueAlert!!.targetTabId)

    val privAnRes = analyticsRepo.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first()
    val privAn = (privAnRes as LocalRepositoryResult.Success).data
    assertEquals(SchoolType.PRIVATE, privAn.schoolType)
    assertTrue(privAn.tuitionReportsEnabled)
    assertNotNull(privAn.financial!!.tuitionSummary)
    assertTrue(privAn.issues.any { it.id == "dq_finance_overdue_invoices" })

    // Switch to GOVERNMENT (preserving historical records)
    db.openHelper.writableDatabase.execSQL(
      "UPDATE local_schools SET schoolType = 'GOVERNMENT' WHERE id = '$schoolId'",
    )

    val govDash = dashRepo.observeDashboard(schoolId, SchoolRole.PRINCIPAL).first()
    assertEquals(SchoolType.GOVERNMENT, govDash.schoolType)
    assertFalse(govDash.finance!!.tuitionEnabled)
    assertEquals(0, govDash.finance!!.overdueInvoicesCount)
    assertEquals(0L, govDash.finance!!.totalOutstandingIqd)
    // Only non-tuition general revenue (250k) & expenses (450k)
    assertEquals(250_000L, govDash.finance!!.totalRevenueIqd)
    assertEquals(450_000L, govDash.finance!!.totalExpensesIqd)
    assertEquals(-200_000L, govDash.finance!!.netBalanceIqd)
    assertTrue(govDash.alerts.none { it.id == "alert_overdue_invoices" })

    val govAnRes = analyticsRepo.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first()
    val govAn = (govAnRes as LocalRepositoryResult.Success).data
    assertEquals(SchoolType.GOVERNMENT, govAn.schoolType)
    assertFalse(govAn.tuitionReportsEnabled)
    assertNull(govAn.financial!!.tuitionSummary)
    assertEquals(250_000L, govAn.financial!!.totalRevenueIqd)
    assertEquals(450_000L, govAn.financial!!.totalExpensesIqd)
    assertTrue(govAn.issues.none { it.id == "dq_finance_overdue_invoices" })
  }
}
