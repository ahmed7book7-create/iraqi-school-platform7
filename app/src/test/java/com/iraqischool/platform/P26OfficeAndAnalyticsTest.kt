package com.iraqischool.platform

import android.content.Context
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
import com.iraqischool.platform.local.data.repository.DigitalOfficeRepository
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.seed.DemoSeedDates
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficePriority
import com.iraqischool.platform.local.model.SchoolModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P26OfficeAndAnalyticsTest {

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

  private fun openDiskDb(name: String): LocalSchoolDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.databaseBuilder(context, LocalSchoolDatabase::class.java, name)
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
    assertTrue(P26DemoSeeder(db.p26SeedDao()).ensureSeeded(s.schoolId))
    assertFalse("P26DemoSeeder must be idempotent", P26DemoSeeder(db.p26SeedDao()).ensureSeeded(s.schoolId))
    return Triple(s.schoolId, s.defaultPrincipalProfileId, IraqiDemoSchoolSeeder.DEMO_YEAR_ID)
  }

  private fun buildAnalyticsRepo(db: LocalSchoolDatabase, todayIso: String = "2026-12-21") =
    AnalyticsDataQualityRepository(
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
    )

  @Test
  fun `DigitalOffice CRUD workflow state machine duplicate ref confidential filtering and attachment guard`() = runBlocking {
    val db = openDiskDb("p26_office_workflow_${System.nanoTime()}.db")
    val (schoolId, principalId, yearId) = seedAll(db)
    val repo = DigitalOfficeRepository(db.localSchoolDao(), db.digitalOfficeDao())
    val profiles = db.localSchoolDao().observeStaffProfiles(schoolId).first()
    val adminStaff = profiles.first { it.roleName == SchoolRole.ADMIN_STAFF.name }
    val vicePrincipal = profiles.first { it.roleName == SchoolRole.VICE_PRINCIPAL.name }

    // Confidential filtering: PRINCIPAL & VICE_PRINCIPAL see 6 docs; ADMIN_STAFF sees only 5
    val pSnap = (repo.observeOfficeSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val vpSnap = (repo.observeOfficeSnapshot(schoolId, SchoolRole.VICE_PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val staffSnap = (repo.observeOfficeSnapshot(schoolId, SchoolRole.ADMIN_STAFF).first() as LocalRepositoryResult.Success).data
    assertEquals(6, pSnap.documents.size)
    assertEquals(6, vpSnap.documents.size)
    assertEquals(5, staffSnap.documents.size)
    assertTrue(staffSnap.documents.none { it.isConfidential })

    // TEACHER is strictly denied on read & write
    assertTrue(repo.observeOfficeSnapshot(schoolId, SchoolRole.TEACHER).first() is LocalRepositoryResult.Denied)
    assertTrue(
      repo.createDocument(
        schoolId, SchoolRole.TEACHER, principalId, yearId,
        OfficeDocumentType.MEMO, "مذكرة مرفوضة", "نص", "الإدارة", "2026-12-21", null,
        OfficePriority.NORMAL, null, false,
      ) is LocalRepositoryResult.Denied,
    )

    // ADMIN_STAFF cannot create confidential doc or touch existing confidential doc
    assertTrue(
      repo.createDocument(
        schoolId, SchoolRole.ADMIN_STAFF, adminStaff.id, yearId,
        OfficeDocumentType.DECISION, "قرار سري غير مصرح", "نص", "الإدارة", "2026-12-21", null,
        OfficePriority.HIGH, null, true,
      ) is LocalRepositoryResult.Denied,
    )
    assertTrue(
      repo.transitionDocumentStatus(
        schoolId, SchoolRole.ADMIN_STAFF, adminStaff.id, "doc_demo_dec_01", OfficeDocumentStatus.CLOSED,
      ) is LocalRepositoryResult.Denied,
    )

    // Duplicate reference number rejected
    assertTrue(
      repo.createDocument(
        schoolId, SchoolRole.PRINCIPAL, principalId, yearId,
        OfficeDocumentType.INCOMING, "كتاب مكرر", "نص", "المديرية", "2026-12-21", null,
        OfficePriority.NORMAL, null, false, initialReferenceNumber = "in-2026-001",
      ) is LocalRepositoryResult.ValidationError,
    )

    // Full valid workflow: DRAFT -> REGISTERED -> IN_REVIEW -> APPROVED -> DISPATCHED -> CLOSED -> ARCHIVED
    val created = repo.createDocument(
      schoolId, SchoolRole.ADMIN_STAFF, adminStaff.id, yearId,
      OfficeDocumentType.OUTGOING, "كتاب إشعار اجتماع", "تفاصيل الاجتماع", "مجلس الآباء",
      "2026-12-21", "2026-12-30", OfficePriority.HIGH, vicePrincipal.id, false, "OUT-TEST-99",
    ) as LocalRepositoryResult.Success
    val docId = created.data

    // ADMIN_STAFF cannot skip directly to APPROVED
    assertTrue(
      repo.transitionDocumentStatus(schoolId, SchoolRole.ADMIN_STAFF, adminStaff.id, docId, OfficeDocumentStatus.APPROVED)
        is LocalRepositoryResult.Denied,
    )
    assertTrue(
      repo.transitionDocumentStatus(schoolId, SchoolRole.ADMIN_STAFF, adminStaff.id, docId, OfficeDocumentStatus.REGISTERED)
        is LocalRepositoryResult.Success,
    )
    assertTrue(
      repo.transitionDocumentStatus(schoolId, SchoolRole.ADMIN_STAFF, adminStaff.id, docId, OfficeDocumentStatus.IN_REVIEW)
        is LocalRepositoryResult.Success,
    )
    // ADMIN_STAFF cannot approve even from IN_REVIEW
    assertTrue(
      repo.transitionDocumentStatus(schoolId, SchoolRole.ADMIN_STAFF, adminStaff.id, docId, OfficeDocumentStatus.APPROVED)
        is LocalRepositoryResult.Denied,
    )
    assertTrue(
      repo.transitionDocumentStatus(schoolId, SchoolRole.VICE_PRINCIPAL, vicePrincipal.id, docId, OfficeDocumentStatus.APPROVED, "موافقة المعاون")
        is LocalRepositoryResult.Success,
    )
    assertTrue(
      repo.transitionDocumentStatus(schoolId, SchoolRole.PRINCIPAL, principalId, docId, OfficeDocumentStatus.DISPATCHED)
        is LocalRepositoryResult.Success,
    )
    assertTrue(
      repo.transitionDocumentStatus(schoolId, SchoolRole.PRINCIPAL, principalId, docId, OfficeDocumentStatus.CLOSED)
        is LocalRepositoryResult.Success,
    )
    assertTrue(
      repo.transitionDocumentStatus(schoolId, SchoolRole.PRINCIPAL, principalId, docId, OfficeDocumentStatus.ARCHIVED)
        is LocalRepositoryResult.Success,
    )

    // Cannot delete non-draft document
    assertTrue(
      repo.deleteDraftDocument(schoolId, SchoolRole.PRINCIPAL, principalId, docId)
        is LocalRepositoryResult.ValidationError,
    )

    // Draft with attachment cannot be deleted
    val draftId = (repo.createDocument(
      schoolId, SchoolRole.PRINCIPAL, principalId, yearId,
      OfficeDocumentType.MEMO, "مسودة بمرفق", "نص", "الشعبة الإدارية", "2026-12-21", null,
      OfficePriority.LOW, null, false, "MEM-TEST-1",
    ) as LocalRepositoryResult.Success).data
    assertTrue(
      repo.addAttachmentMetadata(schoolId, SchoolRole.PRINCIPAL, principalId, draftId, "memo_scan.pdf", "PDF", "أرشيف محلي", 150)
        is LocalRepositoryResult.Success,
    )
    assertTrue(
      repo.deleteDraftDocument(schoolId, SchoolRole.PRINCIPAL, principalId, draftId)
        is LocalRepositoryResult.ValidationError,
    )

    // Clean draft without attachments CAN be deleted by PRINCIPAL
    val cleanDraftId = (repo.createDocument(
      schoolId, SchoolRole.PRINCIPAL, principalId, yearId,
      OfficeDocumentType.MEMO, "مسودة للحذف", "نص", "الإدارة", "2026-12-21", null,
      OfficePriority.LOW, null, false, "MEM-DEL-1",
    ) as LocalRepositoryResult.Success).data
    assertTrue(repo.deleteDraftDocument(schoolId, SchoolRole.PRINCIPAL, principalId, cleanDraftId) is LocalRepositoryResult.Success)
  }

  @Test
  fun `Analytics strictly gates every source section per role with zero cross-module leakage`() = runBlocking {
    val db = openDiskDb("p26_analytics_rbac_${System.nanoTime()}.db")
    val (schoolId, _, _) = seedAll(db)
    val analyticsRepo = buildAnalyticsRepo(db)

    // Denied roles
    assertTrue(analyticsRepo.observeAnalytics(schoolId, SchoolRole.TEACHER).first() is LocalRepositoryResult.Denied)
    assertTrue(analyticsRepo.observeAnalytics(schoolId, SchoolRole.ADMIN_STAFF).first() is LocalRepositoryResult.Denied)
    assertTrue(analyticsRepo.observeAnalytics(schoolId, SchoolRole.ACCOUNTANT).first() is LocalRepositoryResult.Denied)

    // PRINCIPAL sees ALL 9 source sections + confidential office count + financials
    val p = (analyticsRepo.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertNotNull(p.schoolStructure)
    assertNotNull(p.teachers)
    assertNotNull(p.students)
    assertNotNull(p.attendance)
    assertNotNull(p.grades)
    assertNotNull(p.financial)
    assertNotNull(p.educationalTools)
    assertNotNull(p.tasksEvents)
    assertNotNull(p.digitalOffice)
    assertEquals(1, p.digitalOffice!!.confidentialCount)
    assertTrue(p.restrictedModuleTitlesAr.isEmpty())

    // Financial figures in Analytics MUST identically match FinancialRepository report
    val finRepo = FinancialRepository(db.localSchoolDao(), db.studentDao(), db.financeDao())
    val finSnap = (finRepo.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val pFin = requireNotNull(p.financial)
    assertEquals(finSnap.report.totalRevenueIqd, pFin.totalRevenueIqd)
    assertEquals(finSnap.report.totalExpensesIqd, pFin.totalExpensesIqd)
    assertEquals(finSnap.report.netBalanceIqd, pFin.netBalanceIqd)
    assertEquals(finSnap.report.totalOutstandingIqd, pFin.totalOutstandingIqd)

    // VICE_PRINCIPAL must NOT see FINANCIAL_MANAGEMENT metrics or issues
    val vp = (analyticsRepo.observeAnalytics(schoolId, SchoolRole.VICE_PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertNull(vp.financial)
    assertTrue(vp.issues.none { it.sourceModule == SchoolModule.FINANCIAL_MANAGEMENT })
    assertTrue(vp.restrictedModuleTitlesAr.contains(SchoolModule.FINANCIAL_MANAGEMENT.titleAr))
    assertEquals(1, vp.digitalOffice!!.confidentialCount)

    // TECH_ADMIN must NOT see students, attendance, grades, finance, eduTools, or confidential count
    val tech = (analyticsRepo.observeAnalytics(schoolId, SchoolRole.TECH_ADMIN).first() as LocalRepositoryResult.Success).data
    assertNotNull(tech.schoolStructure)
    assertNotNull(tech.teachers)
    assertNotNull(tech.tasksEvents)
    assertNotNull(tech.digitalOffice)
    assertNull(tech.students)
    assertNull(tech.attendance)
    assertNull(tech.grades)
    assertNull(tech.financial)
    assertNull(tech.educationalTools)
    val techOffice = requireNotNull(tech.digitalOffice)
    assertNull(techOffice.confidentialCount)
    assertEquals(5, techOffice.visibleDocuments)
    val hiddenModules = setOf(
      SchoolModule.STUDENT_MANAGEMENT,
      SchoolModule.ATTENDANCE_ABSENCE,
      SchoolModule.GRADES_EXAMS,
      SchoolModule.FINANCIAL_MANAGEMENT,
      SchoolModule.EDUCATIONAL_TOOLS,
    )
    assertTrue(tech.issues.none { it.sourceModule in hiddenModules })
  }

  @Test
  fun `Analytics updates live without duplicate tables and distinguishes demo vs operational records`() = runBlocking {
    val dbName = "p26_live_persist_${System.nanoTime()}.db"
    val db1 = openDiskDb(dbName)
    val (schoolId, principalId, yearId) = seedAll(db1)
    val today = DemoSeedDates.todayIso(System.currentTimeMillis())
    val analytics1 = buildAnalyticsRepo(db1, todayIso = today)
    val officeRepo1 = DigitalOfficeRepository(db1.localSchoolDao(), db1.digitalOfficeDao())

    val before = (analytics1.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(6, before.digitalOffice!!.visibleDocuments)
    assertTrue(before.demoRecordsCount > 0)
    assertEquals(0, before.operationalRecordsCount)
    // Demo IN-2026-001 has dueDate = today - 2 and status IN_REVIEW -> detected overdue!
    assertTrue(before.issues.any { it.id == "dq_office_overdue_docs" })

    // Add 1 real operational office document -> metrics and operational count must update live
    assertTrue(
      officeRepo1.createDocument(
        schoolId, SchoolRole.PRINCIPAL, principalId, yearId,
        OfficeDocumentType.CIRCULAR, "تعميم تشغيلي جديد", "نص", "الكادر",
        today, null, OfficePriority.NORMAL, null, false, "CIR-OP-001",
      ) is LocalRepositoryResult.Success,
    )
    val after = (analytics1.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(7, after.digitalOffice!!.visibleDocuments)
    assertEquals(1, after.operationalRecordsCount)
    assertEquals(before.demoRecordsCount, after.demoRecordsCount)
    db1.close()

    // Reopen disk DB and verify persistence & DraftDatabase isolation
    val db2 = openDiskDb(dbName)
    val analytics2 = buildAnalyticsRepo(db2, todayIso = today)
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val sessionStore = createTempSessionStore(tempFolder.root, dsScope).apply { setSharedDeviceMode(false) }
    val dDb = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { draftDb = it }
    val draftRepo = DraftRepository(dDb.draftDao(), TestAesGcmDraftCipher(), sessionStore)
    draftRepo.createDraft("uid_p26", schoolId, yearId, DraftEntityType.TASK_DRAFT, "{}")
    draftRepo.purgeAllDrafts()

    val reopened = (analytics2.observeAnalytics(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(7, reopened.digitalOffice!!.visibleDocuments)
    assertEquals(1, reopened.operationalRecordsCount)
  }
}
