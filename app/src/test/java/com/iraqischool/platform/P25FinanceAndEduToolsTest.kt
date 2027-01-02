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
import com.iraqischool.platform.local.data.repository.EducationalToolsRepository
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.model.AssessmentNoteCategory
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LessonPlanStatus
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.QuestionDifficulty
import com.iraqischool.platform.local.model.QuestionType
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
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
class P25FinanceAndEduToolsTest {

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

  private suspend fun seedAll(db: LocalSchoolDatabase): String {
    val s = IraqiDemoSchoolSeeder(db.localSchoolDao()).ensureSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao()).ensureSeeded(s.schoolId)
    P23AcademicRecordsDemoSeeder(db.p23SeedDao()).ensureSeeded(s.schoolId)
    P24CalendarTasksDemoSeeder(db.p24SeedDao()).ensureSeeded(s.schoolId)
    assertTrue(P25DemoSeeder(db.p25SeedDao()).ensureSeeded(s.schoolId))
    assertFalse("P25DemoSeeder must be idempotent", P25DemoSeeder(db.p25SeedDao()).ensureSeeded(s.schoolId))
    P32TeacherLinksDemoSeeder(db).ensureSeeded(s.schoolId)
    return s.schoolId
  }

  @Test
  fun `exact IQD validator rejects negatives, zero, decimals, non-numeric, and overflow`() {
    assertEquals(750_000L, IqdMoneyUtils.parsePositiveIqd("750,000"))
    assertNull(IqdMoneyUtils.parsePositiveIqd("0"))
    assertNull(IqdMoneyUtils.parsePositiveIqd("-5000"))
    assertNull(IqdMoneyUtils.parsePositiveIqd("1250.5"))
    assertNull(IqdMoneyUtils.parsePositiveIqd("abc"))
    assertNull(IqdMoneyUtils.parsePositiveIqd("999999999999999999999"))
    assertEquals(0L, IqdMoneyUtils.parseNonNegativeIqd(""))
    assertNull(IqdMoneyUtils.parseNonNegativeIqd("-1"))
    assertFalse(IqdMoneyUtils.isValidDiscount(100_000L, 100_001L))
    assertTrue(IqdMoneyUtils.isValidDiscount(100_000L, 25_000L))
    assertEquals("1,350,000 د.ع", IqdMoneyUtils.formatIqd(1_350_000L))
  }

  @Test
  fun `financial seed totals are exact and persist across DB reopen`() = runBlocking {
    val dbName = "p25_seed_totals_${System.nanoTime()}.db"
    val db1 = openDiskDb(dbName)
    val schoolId = seedAll(db1)
    val finRepo1 = FinancialRepository(db1.localSchoolDao(), db1.studentDao(), db1.financeDao())
    val res1 = finRepo1.observeFinancialSnapshot(schoolId, SchoolRole.ACCOUNTANT).first() as LocalRepositoryResult.Success
    assertEquals(5, res1.data.categories.size)
    assertEquals(7, res1.data.invoices.size)
    assertEquals(8, res1.data.vouchers.size)
    assertEquals(2_350_000L, res1.data.report.totalRevenueIqd)
    assertEquals(450_000L, res1.data.report.totalExpensesIqd)
    assertEquals(1_900_000L, res1.data.report.netBalanceIqd)
    assertEquals(3_550_000L, res1.data.report.totalInvoicedNetIqd)
    assertEquals(2_100_000L, res1.data.report.totalCollectedOnInvoicesIqd)
    assertEquals(1_450_000L, res1.data.report.totalOutstandingIqd)
    assertTrue("ACCOUNTANT must receive minimal billingStudents list", res1.data.billingStudents.isNotEmpty())
    db1.close()

    val db2 = openDiskDb(dbName)
    val finRepo2 = FinancialRepository(db2.localSchoolDao(), db2.studentDao(), db2.financeDao())
    val res2 = finRepo2.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success
    assertEquals(1_900_000L, res2.data.report.netBalanceIqd)
    assertEquals(1_450_000L, res2.data.report.totalOutstandingIqd)
  }

  @Test
  fun `strict financial RBAC blocks TECH_ADMIN and unauthorized roles on all reads and writes`() = runBlocking {
    val db = openDiskDb("p25_fin_rbac_${System.nanoTime()}.db")
    val schoolId = seedAll(db)
    val repo = FinancialRepository(db.localSchoolDao(), db.studentDao(), db.financeDao())
    val deniedRoles = listOf(
      SchoolRole.TECH_ADMIN,
      SchoolRole.VICE_PRINCIPAL,
      SchoolRole.TEACHER,
      SchoolRole.ADMIN_STAFF,
    )
    deniedRoles.forEach { role ->
      assertTrue(
        "Read must be denied for $role",
        repo.observeFinancialSnapshot(schoolId, role).first() is LocalRepositoryResult.Denied,
      )
      assertTrue(
        "createCategory must be denied for $role",
        repo.createCategory(schoolId, role, "prof_x", "BAD-${role.ordinal}", "بند ممنوع", FinanceCategoryType.EXPENSE) is LocalRepositoryResult.Denied,
      )
      assertTrue(
        "createInvoice must be denied for $role",
        repo.createInvoice(schoolId, role, "prof_x", IraqiDemoSchoolSeeder.DEMO_YEAR_ID, "std_demo_01", "fcat_tuition", "فاتورة", "2026-12-25", 100_000L) is LocalRepositoryResult.Denied,
      )
      assertTrue(
        "recordInvoicePayment must be denied for $role",
        repo.recordInvoicePayment(schoolId, role, "prof_x", "inv_demo_03", 50_000L, PaymentMethod.CASH, "2026-12-25", "دافع") is LocalRepositoryResult.Denied,
      )
      assertTrue(
        "reverseVoucher must be denied for $role",
        repo.reverseVoucher(schoolId, role, "prof_x", "vch_demo_pay_01", "محاولة غير مصرح بها") is LocalRepositoryResult.Denied,
      )
    }

    // ACCOUNTANT can create/update but CANNOT archive or delete
    assertTrue(
      repo.setInvoiceArchived(schoolId, SchoolRole.ACCOUNTANT, "prof_acc", "inv_demo_01", true) is LocalRepositoryResult.Denied,
    )
    assertTrue(
      repo.attemptDeleteVoucher(schoolId, SchoolRole.ACCOUNTANT, "prof_acc", "vch_demo_pay_01") is LocalRepositoryResult.Denied,
    )
  }

  @Test
  fun `invoice payment, overpayment guard, reversal without hard delete, and cancel guard work atomically`() = runBlocking {
    val db = openDiskDb("p25_fin_flow_${System.nanoTime()}.db")
    val schoolId = seedAll(db)
    val repo = FinancialRepository(db.localSchoolDao(), db.studentDao(), db.financeDao())
    val yearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID

    // Create invoice linked to expense category -> rejected
    assertTrue(
      repo.createInvoice(schoolId, SchoolRole.ACCOUNTANT, "p_acc", yearId, "std_demo_02", "fcat_utilities", "خطأ", "2026-12-30", 100_000L)
        is LocalRepositoryResult.ValidationError,
    )

    // Create valid invoice: 500,000 - 50,000 = 450,000 IQD
    val invId = (repo.createInvoice(
      schoolId, SchoolRole.ACCOUNTANT, "p_acc", yearId, "std_demo_02", "fcat_tuition",
      "قسط الفصل الثاني", "2027-02-01", 500_000L, 50_000L,
    ) as LocalRepositoryResult.Success).data

    // Overpayment rejected
    assertTrue(
      repo.recordInvoicePayment(schoolId, SchoolRole.ACCOUNTANT, "p_acc", invId, 450_001L, PaymentMethod.CASH, "2026-12-21", "ولي الأمر")
        is LocalRepositoryResult.ValidationError,
    )

    // Partial payment 200,000 -> PARTIALLY_PAID
    val v1 = (repo.recordInvoicePayment(schoolId, SchoolRole.ACCOUNTANT, "p_acc", invId, 200_000L, PaymentMethod.CASH, "2026-12-21", "ولي الأمر")
      as LocalRepositoryResult.Success).data
    var snap = (repo.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    var inv = snap.invoices.first { it.id == invId }
    assertEquals(InvoiceStatus.PARTIALLY_PAID, inv.status)
    assertEquals(250_000L, inv.remainingIqd)

    // Cancel blocked while posted payment exists
    assertTrue(repo.cancelInvoice(schoolId, SchoolRole.PRINCIPAL, "p_pr", invId, "إلغاء قبل العكس") is LocalRepositoryResult.ValidationError)

    // Hard delete explicitly refused even for PRINCIPAL
    assertTrue(repo.attemptDeleteVoucher(schoolId, SchoolRole.PRINCIPAL, "p_pr", v1) is LocalRepositoryResult.ValidationError)
    assertNotNull(db.financeDao().getVoucherById(schoolId, v1))

    // Reversal marks original REVERSED, creates REVERSAL entry, recomputes invoice to UNPAID
    val revId = (repo.reverseVoucher(schoolId, SchoolRole.PRINCIPAL, "p_pr", v1, "خطأ في تسجيل قيمة الدفعة")
      as LocalRepositoryResult.Success).data
    assertTrue(repo.reverseVoucher(schoolId, SchoolRole.PRINCIPAL, "p_pr", v1, "تكرار عكس") is LocalRepositoryResult.ValidationError)
    snap = (repo.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    inv = snap.invoices.first { it.id == invId }
    assertEquals(InvoiceStatus.UNPAID, inv.status)
    assertEquals(0L, inv.paidIqd)
    assertEquals(VoucherStatus.REVERSED, snap.vouchers.first { it.id == v1 }.status)
    assertEquals(VoucherType.REVERSAL, snap.vouchers.first { it.id == revId }.voucherType)

    // Now cancellation succeeds, and paying cancelled invoice fails
    assertTrue(repo.cancelInvoice(schoolId, SchoolRole.PRINCIPAL, "p_pr", invId, "انسحاب الطالب بموافقة الإدارة") is LocalRepositoryResult.Success)
    assertTrue(
      repo.recordInvoicePayment(schoolId, SchoolRole.ACCOUNTANT, "p_acc", invId, 100_000L, PaymentMethod.CASH, "2026-12-22", "ولي الأمر")
        is LocalRepositoryResult.ValidationError,
    )
    // Archiving cancelled invoice succeeds for PRINCIPAL
    assertTrue(repo.setInvoiceArchived(schoolId, SchoolRole.PRINCIPAL, "p_pr", invId, true) is LocalRepositoryResult.Success)
  }

  @Test
  fun `educational tools enforce 3 approved tools, relational checks, and RBAC`() = runBlocking {
    val db = openDiskDb("p25_edu_${System.nanoTime()}.db")
    val schoolId = seedAll(db)
    val scopeResolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())
    val repo = EducationalToolsRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.educationalToolsDao(), teacherScopeResolver = scopeResolver)
    val yearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID
    val teacher1Id = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID

    // Unauthorized roles denied on reads & writes
    listOf(SchoolRole.ACCOUNTANT, SchoolRole.ADMIN_STAFF, SchoolRole.TECH_ADMIN).forEach { role ->
      assertTrue(repo.observeToolsSnapshot(schoolId, role).first() is LocalRepositoryResult.Denied)
    }

    // PRINCIPAL sees full seeded counts (3/4/2)
    val principalSeeded = (repo.observeToolsSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(3, principalSeeded.lessonPlans.size)
    assertEquals(4, principalSeeded.questions.size)
    assertEquals(2, principalSeeded.classroomNotes.size)

    // Teacher 1 (tchr_demo_01, Math) sees strictly scoped records (1/1/1)
    val seeded = (repo.observeToolsSnapshot(schoolId, SchoolRole.TEACHER, teacher1Id).first() as LocalRepositoryResult.Success).data
    assertEquals(listOf("lp_demo_01"), seeded.lessonPlans.map { it.id })
    assertEquals(listOf("qb_demo_01"), seeded.questions.map { it.id })
    assertEquals(listOf("cn_demo_01"), seeded.classroomNotes.map { it.id })

    // Section-grade mismatch rejected on lesson plan
    assertTrue(
      repo.createLessonPlan(
        schoolId, SchoolRole.TEACHER, teacher1Id, yearId, "grade_demo_p1", "subj_demo_math", "sec_demo_i1_a",
        "خطة غير متطابقة", "", "2026-12-23", 45, "", "", "",
      ) is LocalRepositoryResult.ValidationError,
    )
    val lpId = (repo.createLessonPlan(
      schoolId, SchoolRole.TEACHER, teacher1Id, yearId, "grade_demo_i1", "subj_demo_math", "sec_demo_i1_a",
      "المتباينات الخطية", "الجبر", "2026-12-24", 45, "فهم المتباينات", "حل تمارين", "ص 70", LessonPlanStatus.DRAFT,
    ) as LocalRepositoryResult.Success).data
    assertTrue(repo.updateLessonPlanStatus(schoolId, SchoolRole.TEACHER, teacher1Id, lpId, LessonPlanStatus.READY) is LocalRepositoryResult.Success)
    assertTrue(repo.deleteLessonPlan(schoolId, SchoolRole.TEACHER, teacher1Id, lpId) is LocalRepositoryResult.Denied)
    assertTrue(repo.deleteLessonPlan(schoolId, SchoolRole.VICE_PRINCIPAL, "p_vp", lpId) is LocalRepositoryResult.Success)

    // Question bank rejects NaN / <=0 / >100
    assertTrue(
      repo.createQuestion(schoolId, SchoolRole.TEACHER, teacher1Id, yearId, "grade_demo_i1", "subj_demo_math", "سؤال غير صالح", QuestionType.ESSAY, QuestionDifficulty.HARD, "", "جواب", Double.NaN)
        is LocalRepositoryResult.ValidationError,
    )
    assertTrue(
      repo.createQuestion(schoolId, SchoolRole.TEACHER, teacher1Id, yearId, "grade_demo_i1", "subj_demo_math", "سؤال بدرجة زائدة", QuestionType.ESSAY, QuestionDifficulty.HARD, "", "جواب", 150.0)
        is LocalRepositoryResult.ValidationError,
    )

    // Classroom note rejects wrong student/section & rating outside 1..5
    assertTrue(
      repo.createClassroomNote(schoolId, SchoolRole.TEACHER, teacher1Id, "sec_demo_i1_a", "subj_demo_math", "std_demo_01", "2026-12-22", AssessmentNoteCategory.PARTICIPATION, 4, "طالب بشعبة مختلفة", "")
        is LocalRepositoryResult.ValidationError,
    )
    assertTrue(
      repo.createClassroomNote(schoolId, SchoolRole.TEACHER, teacher1Id, "sec_demo_i1_a", "subj_demo_math", "std_demo_05", "2026-12-22", AssessmentNoteCategory.PARTICIPATION, 6, "تقييم خارج النطاق", "")
        is LocalRepositoryResult.ValidationError,
    )
  }

  @Test
  fun `purging DraftDatabase never affects P2_5 finance or educational tools data`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = openDiskDb("p25_iso_${System.nanoTime()}.db")
    val schoolId = seedAll(localDb)

    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val sessionStore = createTempSessionStore(tempFolder.root, dsScope)
    sessionStore.setSharedDeviceMode(false)
    val dDb = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { draftDb = it }
    val draftRepo = DraftRepository(dDb.draftDao(), TestAesGcmDraftCipher(), sessionStore)
    draftRepo.createDraft("uid_1", schoolId, IraqiDemoSchoolSeeder.DEMO_YEAR_ID, DraftEntityType.TASK_DRAFT, "{}")
    draftRepo.purgeAllDrafts()

    assertEquals(7, localDb.financeDao().countInvoices(schoolId))
    assertEquals(8, localDb.financeDao().countVouchers(schoolId))
    assertEquals(3, localDb.educationalToolsDao().observeLessonPlans(schoolId).first().size)
    assertEquals(4, localDb.educationalToolsDao().observeQuestions(schoolId).first().size)
    assertEquals(2, localDb.educationalToolsDao().observeClassroomNotes(schoolId).first().size)
  }
}
