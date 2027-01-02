package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.DashboardAttendanceSummary
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.LocalDashboardSnapshot
import com.iraqischool.platform.local.model.LocalDashboardState
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.model.buildStudentFinancialStatement
import com.iraqischool.platform.local.security.SchoolTypePolicy
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalModuleRegistry
import com.iraqischool.platform.local.ui.attendance.AttendanceScreen
import com.iraqischool.platform.local.ui.attendance.AttendanceViewModel
import com.iraqischool.platform.local.ui.finance.FinancialScreen
import com.iraqischool.platform.local.ui.finance.FinancialTab
import com.iraqischool.platform.local.ui.finance.FinancialViewModel
import com.iraqischool.platform.local.ui.finance.StudentFinancialStatementScreen
import com.iraqischool.platform.local.ui.finance.StudentFinancialStatementViewModel
import com.iraqischool.platform.local.ui.screens.LocalDemoShellScreen
import com.iraqischool.platform.local.ui.screens.buildTodayPriorities
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
import org.robolectric.shadows.ShadowLooper
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class PromotionalRefinementBatchTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var db: LocalSchoolDatabase? = null
  private var scope: CoroutineScope? = null

  @After
  fun tearDown() {
    scope?.cancel()
    db?.close()
    db = null
    scope = null
  }

  private data class Harness(
    val schoolId: String,
    val yearId: String,
    val db: LocalSchoolDatabase,
    val session: LocalSessionManager,
    val foundationRepo: LocalSchoolFoundationRepository,
    val financialRepo: FinancialRepository,
    val attendanceRepo: AttendanceRepository,
    val schoolAdminRepo: SchoolAdminRepository,
    val studentRepo: StudentManagementRepository,
  )

  private fun createHarness(
    role: SchoolRole,
    schoolType: SchoolType = SchoolType.PRIVATE,
    seedP25: Boolean = true,
  ): Harness {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val database = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val testScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val store = PreferenceDataStoreFactory.create(
      scope = testScope,
      produceFile = { File(tempFolder.root, "promo_${System.nanoTime()}.preferences_pb") },
    )
    val session = LocalSessionManager(store)
    val resolver = TeacherScopeResolver(database.localSchoolDao(), database.teacherDao())
    val foundationSeeder = IraqiDemoSchoolSeeder(database.localSchoolDao())
    val foundationRepo = LocalSchoolFoundationRepository(database.localSchoolDao(), foundationSeeder)
    val financialRepo = FinancialRepository(database.localSchoolDao(), database.studentDao(), database.financeDao())
    val attendanceRepo = AttendanceRepository(
      database.localSchoolDao(),
      database.schoolStructureDao(),
      database.studentDao(),
      database.attendanceDao(),
      teacherScopeResolver = resolver,
    )
    val schoolAdminRepo = SchoolAdminRepository(
      database.localSchoolDao(),
      database.schoolStructureDao(),
      database.teacherDao(),
      database.studentDao(),
      teacherScopeResolver = resolver,
    )
    val studentRepo = StudentManagementRepository(
      database.localSchoolDao(),
      database.schoolStructureDao(),
      database.studentDao(),
      teacherScopeResolver = resolver,
    )

    lateinit var schoolId: String
    lateinit var yearId: String
    runBlocking {
      val s = foundationSeeder.ensureSeeded()
      schoolId = s.schoolId
      database.openHelper.writableDatabase.execSQL(
        "UPDATE local_schools SET schoolType = '${schoolType.name}', schoolTypeLocked = 1 WHERE id = '$schoolId'",
      )
      yearId = database.localSchoolDao().getCurrentActiveAcademicYear(schoolId)!!.id
      P22AcademicDemoSeeder(database.p22SeedDao()).ensureSeeded(schoolId)
      P23AcademicRecordsDemoSeeder(database.p23SeedDao()).ensureSeeded(schoolId)
      P24CalendarTasksDemoSeeder(database.p24SeedDao()).ensureSeeded(schoolId)
      if (seedP25) {
        P25DemoSeeder(database.p25SeedDao()).ensureSeeded(schoolId)
      }
      P32TeacherLinksDemoSeeder(database).ensureSeeded(schoolId)
      val profileId = if (role == SchoolRole.TEACHER) {
        P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID
      } else {
        database.localSchoolDao().getStaffProfileByRole(schoolId, role.name)?.id ?: s.defaultPrincipalProfileId
      }
      session.switchRole(role, profileId, schoolId)
    }

    return Harness(
      schoolId = schoolId,
      yearId = yearId,
      db = database,
      session = session,
      foundationRepo = foundationRepo,
      financialRepo = financialRepo,
      attendanceRepo = attendanceRepo,
      schoolAdminRepo = schoolAdminRepo,
      studentRepo = studentRepo,
    )
  }

  private fun waitUntil(timeoutMs: Long = 8_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      ShadowLooper.idleMainLooper()
      composeRule.waitForIdle()
      if (predicate()) return
      Thread.sleep(20L)
    }
    ShadowLooper.idleMainLooper()
    composeRule.waitForIdle()
    assertTrue("Timed out waiting for condition", predicate())
  }

  @Test
  fun `buildStudentFinancialStatement aggregates multi-invoice discounts and deduplicates vouchers without counting cancelled invoices`() {
    val inv1 = StudentInvoiceModel(
      id = "inv_1", schoolId = "s1", academicYearId = "y1", academicYearLabel = "2025-2026",
      studentId = "st_1", studentName = "أحمد علي", studentCode = "STD-01",
      categoryId = "c1", categoryNameAr = "أقساط", invoiceNumber = "INV-001", title = "القسط الأول",
      dueDateIso = "2026-01-10", grossAmountIqd = 500_000L, discountIqd = 50_000L,
      netAmountIqd = 450_000L, paidIqd = 200_000L, remainingIqd = 250_000L,
      status = InvoiceStatus.PARTIALLY_PAID, cancelReasonAr = null, isArchived = false, isDemoData = true,
    )
    val inv2 = inv1.copy(
      id = "inv_2", invoiceNumber = "INV-002", title = "القسط الثاني",
      dueDateIso = "2026-03-10", grossAmountIqd = 400_000L, discountIqd = 0L,
      netAmountIqd = 400_000L, paidIqd = 0L, remainingIqd = 400_000L,
      status = InvoiceStatus.UNPAID,
    )
    val cancelledInv = inv1.copy(
      id = "inv_3", invoiceNumber = "INV-003", title = "فاتورة ملغاة",
      dueDateIso = "2026-02-01", grossAmountIqd = 300_000L, discountIqd = 25_000L,
      netAmountIqd = 275_000L, paidIqd = 0L, remainingIqd = 275_000L,
      status = InvoiceStatus.CANCELLED, cancelReasonAr = "خطأ إدخال",
    )
    val otherStudentInv = inv1.copy(id = "inv_other", studentId = "st_2", studentName = "طالب آخر")

    val v1 = FinancialVoucherModel(
      id = "vch_1", schoolId = "s1", academicYearId = "y1", academicYearLabel = "2025-2026",
      voucherNumber = "RCV-001", voucherType = VoucherType.RECEIPT, categoryId = "c1",
      categoryNameAr = "أقساط", invoiceId = "inv_1", invoiceNumber = "INV-001",
      studentId = "st_1", studentName = "أحمد علي", partyName = "ولي أمر أحمد",
      amountIqd = 200_000L, paymentMethod = PaymentMethod.CASH, transactionDateIso = "2026-01-12",
      referenceNote = "", status = VoucherStatus.POSTED, reversedByVoucherId = null,
      reversesVoucherId = null, reversalReasonAr = null, isArchived = false,
      createdByRole = SchoolRole.ACCOUNTANT, isDemoData = true,
    )
    val otherVoucher = v1.copy(id = "vch_other", invoiceId = "inv_other", studentId = "st_2")

    val stmt = buildStudentFinancialStatement(
      studentId = "st_1",
      studentName = "أحمد علي",
      studentCode = "STD-01",
      allInvoices = listOf(inv1, inv2, cancelledInv, otherStudentInv),
      allVouchers = listOf(v1, v1, otherVoucher), // intentional duplicate to verify distinctBy
      schoolType = SchoolType.PRIVATE,
      capabilities = SchoolTypePolicy.capabilitiesFor(SchoolType.PRIVATE),
    )

    assertEquals(3, stmt.invoices.size) // includes cancelled for audit visibility
    assertEquals(1, stmt.vouchers.size) // deduplicated and excludes other student
    assertEquals(900_000L, stmt.totalGrossIqd) // excludes cancelled 300k
    assertEquals(50_000L, stmt.totalDiscountIqd) // excludes cancelled 25k
    assertEquals(850_000L, stmt.totalNetDueIqd)
    assertEquals(200_000L, stmt.totalPaidIqd)
    assertEquals(650_000L, stmt.totalRemainingIqd)
    assertTrue(stmt.canRecordPayments)
    assertFalse(stmt.isTuitionUnavailableForGovernment)
  }

  @Test
  fun `observeStudentFinancialStatement enforces RBAC and records payments atomically`() = runBlocking {
    val h = createHarness(SchoolRole.PRINCIPAL, SchoolType.PRIVATE)
    val student = h.db.studentDao().observeStudents(h.schoolId).first().first()
    val tuitionCat = h.db.financeDao().observeCategories(h.schoolId).first()
      .first { it.categoryType == FinanceCategoryType.TUITION_FEE.name }

    val invRes = h.financialRepo.createInvoice(
      schoolId = h.schoolId,
      actorRole = SchoolRole.ACCOUNTANT,
      actorProfileId = "acc_1",
      academicYearId = h.yearId,
      studentId = student.id,
      categoryId = tuitionCat.id,
      title = "قسط اختبار",
      dueDateIso = "2026-04-01",
      grossAmountIqd = 600_000L,
      discountIqd = 100_000L,
    )
    assertTrue(invRes is LocalRepositoryResult.Success)
    val invId = (invRes as LocalRepositoryResult.Success).data

    // Denied roles must NEVER read student financial statement
    for (deniedRole in listOf(SchoolRole.TEACHER, SchoolRole.VICE_PRINCIPAL, SchoolRole.ADMIN_STAFF, SchoolRole.TECH_ADMIN)) {
      val denied = h.financialRepo.observeStudentFinancialStatement(h.schoolId, deniedRole, student.id).first()
      assertTrue("Expected Denied for $deniedRole", denied is LocalRepositoryResult.Denied)
    }

    // Record partial payment through existing repository method
    val payRes = h.financialRepo.recordInvoicePayment(
      schoolId = h.schoolId,
      actorRole = SchoolRole.ACCOUNTANT,
      actorProfileId = "acc_1",
      invoiceId = invId,
      amountIqd = 150_000L,
      paymentMethod = PaymentMethod.CASH,
      transactionDateIso = "2026-04-02",
      partyName = "ولي أمر الطالب",
    )
    assertTrue(payRes is LocalRepositoryResult.Success)

    val stmtRes = h.financialRepo.observeStudentFinancialStatement(h.schoolId, SchoolRole.PRINCIPAL, student.id).first()
    assertTrue(stmtRes is LocalRepositoryResult.Success)
    val stmt = (stmtRes as LocalRepositoryResult.Success).data
    assertTrue(stmt.invoices.any { it.id == invId })
    assertTrue(stmt.vouchers.any { it.invoiceId == invId && it.amountIqd == 150_000L })
    assertEquals(stmt.totalGrossIqd - stmt.totalDiscountIqd, stmt.totalNetDueIqd)
    assertEquals(stmt.totalNetDueIqd - stmt.totalPaidIqd, stmt.totalRemainingIqd)
  }

  @Test
  fun `GOVERNMENT school without legacy tuition returns unavailable statement and blocks payments`() = runBlocking {
    val h = createHarness(SchoolRole.PRINCIPAL, SchoolType.GOVERNMENT, seedP25 = false)
    val student = h.db.studentDao().observeStudents(h.schoolId).first().first()
    val stmtRes = h.financialRepo.observeStudentFinancialStatement(h.schoolId, SchoolRole.PRINCIPAL, student.id).first()
    assertTrue(stmtRes is LocalRepositoryResult.Success)
    val stmt = (stmtRes as LocalRepositoryResult.Success).data
    assertTrue(stmt.isTuitionUnavailableForGovernment)
    assertFalse(stmt.isGovernmentLegacyArchive)
    assertFalse(stmt.canRecordPayments)
    assertEquals(0L, stmt.totalGrossIqd)
    assertEquals(0L, stmt.totalNetDueIqd)
    assertEquals(0L, stmt.totalPaidIqd)
    assertEquals(0L, stmt.totalRemainingIqd)
    assertTrue(stmt.invoices.isEmpty())
  }

  @Test
  fun `GOVERNMENT school with legacy tuition invoices renders read-only archive`() = runBlocking {
    val h = createHarness(SchoolRole.PRINCIPAL, SchoolType.GOVERNMENT, seedP25 = true)
    val legacyInv = h.db.financeDao().observeInvoices(h.schoolId).first().first()
    val stmtRes = h.financialRepo.observeStudentFinancialStatement(h.schoolId, SchoolRole.PRINCIPAL, legacyInv.studentId).first()
    assertTrue(stmtRes is LocalRepositoryResult.Success)
    val stmt = (stmtRes as LocalRepositoryResult.Success).data
    assertTrue(stmt.isGovernmentLegacyArchive)
    assertFalse(stmt.isTuitionUnavailableForGovernment)
    assertFalse(stmt.canRecordPayments)
    assertTrue(stmt.invoices.isNotEmpty())
  }

  @Test
  fun `AttendanceScreen quick Today chip and section prompt enable fast bulk attendance access`() {
    val h = createHarness(SchoolRole.TEACHER, SchoolType.PRIVATE)
    val fixedToday = "2026-10-15"
    val vm = AttendanceViewModel(
      attendanceRepo = h.attendanceRepo,
      schoolAdminRepo = h.schoolAdminRepo,
      studentRepo = h.studentRepo,
      sessionManager = h.session,
      todayIsoProvider = { fixedToday },
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          AttendanceScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.sections.isNotEmpty() }

    val sectionId = vm.uiState.value.sections.first().id
    composeRule.onNodeWithTag("attendance_section_chip_$sectionId").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("attendance_use_today_for_bulk_button").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    assertEquals(fixedToday, vm.uiState.value.dateFilterIso)

    // Toggle back off via quick Today chip
    composeRule.onNodeWithTag("attendance_today_date_chip").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals("", vm.uiState.value.dateFilterIso)
  }

  @Test
  fun `PRINCIPAL dashboard shortcuts prioritize finance on PRIVATE and digital office on GOVERNMENT`() {
    val privateShortcuts = LocalModuleRegistry.quickShortcutsForRole(SchoolRole.PRINCIPAL, SchoolType.PRIVATE)
      .map { it.module }
    assertEquals(
      listOf(
        SchoolModule.ATTENDANCE_ABSENCE,
        SchoolModule.STUDENT_MANAGEMENT,
        SchoolModule.GRADES_EXAMS,
        SchoolModule.FINANCIAL_MANAGEMENT,
      ),
      privateShortcuts,
    )

    val govShortcuts = LocalModuleRegistry.quickShortcutsForRole(SchoolRole.PRINCIPAL, SchoolType.GOVERNMENT)
      .map { it.module }
    assertEquals(
      listOf(
        SchoolModule.ATTENDANCE_ABSENCE,
        SchoolModule.STUDENT_MANAGEMENT,
        SchoolModule.GRADES_EXAMS,
        SchoolModule.DIGITAL_OFFICE,
      ),
      govShortcuts,
    )

    val missingSnapshot = LocalDashboardSnapshot(
      role = SchoolRole.PRINCIPAL,
      schoolId = "s1",
      todayIso = "2026-10-15",
      schoolType = SchoolType.PRIVATE,
      attendance = DashboardAttendanceSummary(
        todayTotal = 0, todayPresent = 0, todayLate = 0, todayAbsent = 0, todayExcused = 0,
        todayRatePercent = null, latestRecordedDateIso = "2026-10-14",
      ),
    )
    assertTrue(buildTodayPriorities(missingSnapshot).any { it.id == "principal_today_attendance_missing" })

    val absentSnapshot = missingSnapshot.copy(
      attendance = DashboardAttendanceSummary(
        todayTotal = 10, todayPresent = 8, todayLate = 0, todayAbsent = 2, todayExcused = 0,
        todayRatePercent = 80.0, latestRecordedDateIso = "2026-10-15",
      ),
    )
    assertTrue(buildTodayPriorities(absentSnapshot).any { it.id == "principal_today_absent" })
  }

  @Test
  fun `FinancialScreen uses scrollable tabs and links invoices to student statement`() {
    val h = createHarness(SchoolRole.PRINCIPAL, SchoolType.PRIVATE)
    val finVm = FinancialViewModel(h.foundationRepo, h.financialRepo, h.session)
    var openedStudentId: String? = null
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by finVm.uiState.collectAsStateWithLifecycle()
          FinancialScreen(
            state = state,
            onBackClick = {},
            viewModel = finVm,
            onOpenStudentStatement = { openedStudentId = it },
          )
        }
      }
    }
    waitUntil { !finVm.uiState.value.isLoading && finVm.uiState.value.invoices.isNotEmpty() }
    composeRule.onNodeWithTag("fin_tabs_row").assertIsDisplayed()
    composeRule.onNodeWithTag(FinancialTab.INVOICES.testTag).performClick()
    composeRule.waitForIdle()
    val firstInv = finVm.uiState.value.filteredInvoices.first()
    composeRule.onNodeWithTag("fin_invoice_statement_${firstInv.id}").performScrollTo().performClick()
    assertEquals(firstInv.studentId, openedStudentId)
  }

  @Test
  fun `StudentFinancialStatementScreen renders 5 summary totals`() {
    val h = createHarness(SchoolRole.PRINCIPAL, SchoolType.PRIVATE)
    val studentId = runBlocking { h.db.financeDao().observeInvoices(h.schoolId).first().first().studentId }
    val stmtVm = StudentFinancialStatementViewModel(studentId, h.foundationRepo, h.financialRepo, h.session)
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by stmtVm.uiState.collectAsStateWithLifecycle()
          StudentFinancialStatementScreen(state = state, onBackClick = {}, viewModel = stmtVm)
        }
      }
    }
    waitUntil { !stmtVm.uiState.value.isLoading && stmtVm.uiState.value.statement != null }
    composeRule.onNodeWithTag("stmt_total_gross").assertIsDisplayed()
    composeRule.onNodeWithTag("stmt_total_discount").assertIsDisplayed()
    composeRule.onNodeWithTag("stmt_total_net").assertIsDisplayed()
    composeRule.onNodeWithTag("stmt_total_paid").assertIsDisplayed()
    composeRule.onNodeWithTag("stmt_total_remaining").assertIsDisplayed()
  }

  @Test
  fun `LocalDemoShellScreen opens role switcher sheet from top bar and hero badge`() {
    val schoolInfo = LocalSchoolInfo(
      id = "s_demo",
      code = "SCH-01",
      name = "مدرسة النور الأهلية",
      governorate = "بغداد",
      district = "الكرخ",
      educationDirectorate = "الكرخ الأولى",
      stageType = "ثانوية",
      principalDisplayName = "أحمد المدير",
      isDemoData = true,
      seedVersion = 1,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L,
      schoolType = SchoolType.PRIVATE,
      schoolTypeLocked = true,
    )
    val shellState = LocalFoundationUiState(
      isLoading = false,
      school = schoolInfo,
      roleProfiles = listOf(
        LocalRoleProfile("p1", "s_demo", SchoolRole.PRINCIPAL, "أحمد المدير", "مدير المدرسة", true, true),
        LocalRoleProfile("p2", "s_demo", SchoolRole.TEACHER, "علي المعلم", "معلم", true, true),
      ),
      activeSession = LocalSessionSnapshot(
        activeRole = SchoolRole.PRINCIPAL,
        activeProfileId = "p1",
        activeSchoolId = "s_demo",
      ),
      dashboardState = LocalDashboardState.Ready(
        LocalDashboardSnapshot(
          role = SchoolRole.PRINCIPAL,
          schoolId = "s_demo",
          todayIso = "2026-10-15",
          schoolType = SchoolType.PRIVATE,
        ),
      ),
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LocalDemoShellScreen(
            state = shellState,
            onSelectRole = {},
            onUpdateSchoolProfile = { _, _ -> },
            onAddAcademicYear = { _, _, _ -> },
            onTestGuard = { _, _ -> },
            onOpenLegacyCloudFlow = {},
            onDismissBanner = {},
          )
        }
      }
    }
    composeRule.onNodeWithTag("top_bar_role_switcher_button").assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("local_role_switcher_sheet").assertIsDisplayed()
  }
}
