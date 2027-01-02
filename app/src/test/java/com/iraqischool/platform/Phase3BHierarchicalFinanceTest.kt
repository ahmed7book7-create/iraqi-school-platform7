package com.iraqischool.platform

import android.content.Context
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.analytics.HierarchicalFinancialOverviewCalculator
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.model.FinancialStudentDirectoryRef
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.model.buildStudentFinancialStatement
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.security.SchoolTypePolicy
import com.iraqischool.platform.local.ui.finance.FinancialHierarchyMode
import com.iraqischool.platform.local.ui.finance.FinancialInvoiceCard
import com.iraqischool.platform.local.ui.finance.FinancialStudentFilter
import com.iraqischool.platform.local.ui.finance.FinancialTab
import com.iraqischool.platform.local.ui.finance.FinancialUiState
import com.iraqischool.platform.local.ui.finance.hierarchicalFinancialOverviewItems
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class Phase3BHierarchicalFinanceTest {

  @get:Rule
  val composeRule = createComposeRule()

  private var db: LocalSchoolDatabase? = null

  private fun newSeededDb(schoolType: SchoolType = SchoolType.PRIVATE): Pair<LocalSchoolDatabase, String> = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val seed = IraqiDemoSchoolSeeder(localDb.localSchoolDao()).ensureSeeded(schoolType = schoolType)
    val schoolId = seed.schoolId
    P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(schoolId)
    P25DemoSeeder(localDb.p25SeedDao()).ensureSeeded(schoolId, schoolType = schoolType)
    localDb to schoolId
  }

  private fun buildRepo(localDb: LocalSchoolDatabase): FinancialRepository =
    FinancialRepository(
      schoolDao = localDb.localSchoolDao(),
      studentDao = localDb.studentDao(),
      financeDao = localDb.financeDao(),
      structureDao = localDb.schoolStructureDao(),
    )

  @After
  fun tearDown() {
    db?.close()
    db = null
  }

  @Test
  fun seededPrivateSchool_reconcilesWithReportAndEveryStudentStatement() = runBlocking {
    val (localDb, schoolId) = newSeededDb(SchoolType.PRIVATE)
    val repo = buildRepo(localDb)

    val finSnap = (repo.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val hierSnap = (repo.observeHierarchicalFinancialOverview(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data

    assertTrue(hierSnap.isTuitionOverviewEnabled)
    assertEquals(finSnap.report.totalInvoicedNetIqd, hierSnap.schoolMoney.netDueIqd)
    assertEquals(finSnap.report.totalCollectedOnInvoicesIqd, hierSnap.schoolMoney.paidIqd)
    assertEquals(finSnap.report.totalOutstandingIqd, hierSnap.schoolMoney.remainingIqd)

    // Sum of grades + unassigned == schoolMoney (zero duplication, zero silent loss)
    val gradesNet = hierSnap.grades.sumOf { it.money.netDueIqd }
    val gradesPaid = hierSnap.grades.sumOf { it.money.paidIqd }
    val gradesRemaining = hierSnap.grades.sumOf { it.money.remainingIqd }
    val gradesGross = hierSnap.grades.sumOf { it.money.grossIqd }
    val gradesDiscount = hierSnap.grades.sumOf { it.money.discountIqd }
    val gradesActive = hierSnap.grades.sumOf { it.money.activeInvoicesCount }

    assertEquals(hierSnap.schoolMoney.grossIqd, gradesGross + hierSnap.unassignedMoney.grossIqd)
    assertEquals(hierSnap.schoolMoney.discountIqd, gradesDiscount + hierSnap.unassignedMoney.discountIqd)
    assertEquals(hierSnap.schoolMoney.netDueIqd, gradesNet + hierSnap.unassignedMoney.netDueIqd)
    assertEquals(hierSnap.schoolMoney.paidIqd, gradesPaid + hierSnap.unassignedMoney.paidIqd)
    assertEquals(hierSnap.schoolMoney.remainingIqd, gradesRemaining + hierSnap.unassignedMoney.remainingIqd)
    assertEquals(hierSnap.schoolMoney.activeInvoicesCount, gradesActive + hierSnap.unassignedMoney.activeInvoicesCount)

    // Every single student row in hierarchy matches P-01 buildStudentFinancialStatement exactly
    val allRows = hierSnap.grades.flatMap { g -> g.sections.flatMap { s -> s.students } } + hierSnap.unassignedStudents
    assertTrue(allRows.isNotEmpty())
    for (row in allRows) {
      val stmt = buildStudentFinancialStatement(
        studentId = row.studentId,
        studentName = row.studentName,
        studentCode = row.studentCode,
        allInvoices = finSnap.invoices,
        allVouchers = finSnap.vouchers,
        schoolType = finSnap.schoolType,
        capabilities = finSnap.capabilities,
      )
      assertEquals("Gross mismatch for ${row.studentId}", stmt.totalGrossIqd, row.money.grossIqd)
      assertEquals("Discount mismatch for ${row.studentId}", stmt.totalDiscountIqd, row.money.discountIqd)
      assertEquals("Net due mismatch for ${row.studentId}", stmt.totalNetDueIqd, row.money.netDueIqd)
      assertEquals("Paid mismatch for ${row.studentId}", stmt.totalPaidIqd, row.money.paidIqd)
      assertEquals("Remaining mismatch for ${row.studentId}", stmt.totalRemainingIqd, row.money.remainingIqd)
    }
  }

  @Test
  fun calculator_excludesCancelled_preventsDoubleCountAndDiscount_derivesStatusFromPostedReceipts() {
    val caps = SchoolTypePolicy.capabilitiesFor(SchoolType.PRIVATE)
    val year = LocalAcademicYear("y1", "s1", "2026-2027", "2026-09-01", "2027-06-30", isCurrent = true, isArchived = false, createdAtEpochMs = 0L)
    val grade1 = GradeLevelModel("g1", "s1", "الأول الابتدائي", "PRIMARY", 1, false)
    val secA = SectionModel("secA", "s1", "y1", "2026-2027", "g1", "الأول الابتدائي", "أ", 30, "101", false)
    val st1 = FinancialStudentDirectoryRef("st1", "ST-001", "أحمد علي", "y1", "g1", "secA", false)
    val st2 = FinancialStudentDirectoryRef("st2", "ST-002", "زينب حسن", "y1", "g1", "secA", false)

    // Invoice 1: gross 500k, discount 100k, net 400k; stale stored status = UNPAID, actual receipt = 400k -> PAID
    val inv1 = sampleInvoice("inv1", "y1", "st1", gross = 500_000L, discount = 100_000L, net = 400_000L, status = InvoiceStatus.UNPAID)
    // Invoice 2: gross 300k, discount 50k, net 250k; stale stored status = PAID, actual receipt = 100k -> PARTIALLY_PAID
    val inv2 = sampleInvoice("inv2", "y1", "st1", gross = 300_000L, discount = 50_000L, net = 250_000L, status = InvoiceStatus.PAID)
    // Invoice 3: gross 200k, discount 0, net 200k; stale stored status = PAID, zero valid receipts -> UNPAID
    val inv3 = sampleInvoice("inv3", "y1", "st2", gross = 200_000L, discount = 0L, net = 200_000L, status = InvoiceStatus.PAID)
    // Invoice 4: CANCELLED 1,000k -> MUST be excluded from all monetary sums and PAID/PARTIAL/UNPAID counts
    val inv4 = sampleInvoice("inv4", "y1", "st2", gross = 1_000_000L, discount = 0L, net = 1_000_000L, status = InvoiceStatus.CANCELLED)

    val v1 = sampleVoucher("v1", "y1", VoucherType.RECEIPT, VoucherStatus.POSTED, invoiceId = "inv1", studentId = "st1", amount = 400_000L)
    val v1Dup = v1.copy() // Duplicate voucher id must be deduplicated
    val v2 = sampleVoucher("v2", "y1", VoucherType.RECEIPT, VoucherStatus.POSTED, invoiceId = "inv2", studentId = "st1", amount = 100_000L)
    val v2Reversed = sampleVoucher("v2r", "y1", VoucherType.RECEIPT, VoucherStatus.REVERSED, invoiceId = "inv2", studentId = "st1", amount = 150_000L)
    val v3Reversal = sampleVoucher("v3r", "y1", VoucherType.REVERSAL, VoucherStatus.POSTED, invoiceId = "inv3", studentId = "st2", amount = 200_000L)
    val v3Payment = sampleVoucher("v3p", "y1", VoucherType.PAYMENT, VoucherStatus.POSTED, invoiceId = "inv3", studentId = "st2", amount = 200_000L)
    val standaloneReceipt = sampleVoucher("vsa", "y1", VoucherType.RECEIPT, VoucherStatus.POSTED, invoiceId = null, studentId = null, amount = 75_000L)
    val standaloneExpense = sampleVoucher("vsb", "y1", VoucherType.PAYMENT, VoucherStatus.POSTED, invoiceId = null, studentId = null, amount = 30_000L)

    val result = HierarchicalFinancialOverviewCalculator.compute(
      schoolType = SchoolType.PRIVATE,
      capabilities = caps,
      academicYears = listOf(year),
      selectedAcademicYearId = "y1",
      grades = listOf(grade1),
      sections = listOf(secA),
      students = listOf(st1, st2),
      invoices = listOf(inv1, inv2, inv3, inv4, inv1), // includes duplicate invoice id too
      vouchers = listOf(v1, v1Dup, v2, v2Reversed, v3Reversal, v3Payment, standaloneReceipt, standaloneExpense),
      hasLegacyTuitionHistory = false,
    )

    assertEquals(1_000_000L, result.schoolMoney.grossIqd)
    assertEquals(150_000L, result.schoolMoney.discountIqd)
    assertEquals(850_000L, result.schoolMoney.netDueIqd) // discount NOT deducted twice
    assertEquals(500_000L, result.schoolMoney.paidIqd) // standalone/reversed/reversal/payment/dup excluded
    assertEquals(350_000L, result.schoolMoney.remainingIqd)
    assertEquals(2, result.schoolMoney.studentsWithRecordsCount)
    assertEquals(3, result.schoolMoney.activeInvoicesCount)
    assertEquals(1, result.schoolMoney.statusBreakdown.paidCount) // inv1
    assertEquals(1, result.schoolMoney.statusBreakdown.partialCount) // inv2
    assertEquals(1, result.schoolMoney.statusBreakdown.unpaidCount) // inv3
    assertEquals(1, result.schoolMoney.statusBreakdown.cancelledCount) // inv4
    assertNotNull(result.schoolMoney.collectionRatePercent)
    assertEquals((500_000.0 / 850_000.0) * 100.0, result.schoolMoney.collectionRatePercent!!, 0.0001)

    // Standalone vouchers remain isolated
    assertEquals(75_000L, result.standaloneReceiptsIqd)
    assertEquals(1, result.standaloneReceiptsCount)
    assertEquals(30_000L, result.standalonePaymentsIqd)
    assertEquals(1, result.standalonePaymentsCount)
    assertEquals(1, result.reversedVouchersCount)

    // Reconciles with IqdMoneyUtils.computeReport when using derived active amounts
    val reportCheck = IqdMoneyUtils.computeReport(
      categories = emptyList(),
      invoices = listOf(
        inv1.copy(paidIqd = 400_000L, remainingIqd = 0L, status = InvoiceStatus.PAID),
        inv2.copy(paidIqd = 100_000L, remainingIqd = 150_000L, status = InvoiceStatus.PARTIALLY_PAID),
        inv3.copy(paidIqd = 0L, remainingIqd = 200_000L, status = InvoiceStatus.UNPAID),
        inv4.copy(paidIqd = 0L, remainingIqd = 0L, status = InvoiceStatus.CANCELLED),
      ),
      vouchers = listOf(v1, v2, standaloneReceipt, standaloneExpense),
      includeTuitionMetrics = true,
    )
    assertEquals(reportCheck.totalInvoicedNetIqd, result.schoolMoney.netDueIqd)
    assertEquals(reportCheck.totalCollectedOnInvoicesIqd, result.schoolMoney.paidIqd)
    assertEquals(reportCheck.totalOutstandingIqd, result.schoolMoney.remainingIqd)
  }

  @Test
  fun emptyRecords_andStudentTransferPlacement_andUnassignedInvoiceReconciliation() {
    val caps = SchoolTypePolicy.capabilitiesFor(SchoolType.PRIVATE)
    val year = LocalAcademicYear("y1", "s1", "2026-2027", "2026-09-01", "2027-06-30", isCurrent = true, isArchived = false, createdAtEpochMs = 0L)
    val grade1 = GradeLevelModel("g1", "s1", "الأول الابتدائي", "PRIMARY", 1, false)
    val secA = SectionModel("secA", "s1", "y1", "2026-2027", "g1", "الأول الابتدائي", "أ", 30, "101", false)
    val secB = SectionModel("secB", "s1", "y1", "2026-2027", "g1", "الأول الابتدائي", "ب", 30, "102", false)

    // 1. Empty financial data -> hasData = false, collectionRatePercent = null (NOT 0.0%)
    val empty = HierarchicalFinancialOverviewCalculator.compute(
      schoolType = SchoolType.PRIVATE,
      capabilities = caps,
      academicYears = listOf(year),
      selectedAcademicYearId = "y1",
      grades = listOf(grade1),
      sections = listOf(secA, secB),
      students = emptyList(),
      invoices = emptyList(),
      vouchers = emptyList(),
      hasLegacyTuitionHistory = false,
    )
    assertFalse(empty.schoolMoney.hasData)
    assertNull(empty.schoolMoney.collectionRatePercent)

    // 2. Student transferred from secA to secB: invoice follows CURRENT placement (secB) with zero duplication
    val movedStudent = FinancialStudentDirectoryRef("st1", "ST-001", "محمد كريم", "y1", "g1", "secB", false)
    val invMoved = sampleInvoice("invM", "y1", "st1", gross = 600_000L, discount = 0L, net = 600_000L, status = InvoiceStatus.UNPAID)
    val orphanInv = sampleInvoice("invOrphan", "y1", "missing_student", gross = 200_000L, discount = 0L, net = 200_000L, status = InvoiceStatus.UNPAID)

    val afterTransfer = HierarchicalFinancialOverviewCalculator.compute(
      schoolType = SchoolType.PRIVATE,
      capabilities = caps,
      academicYears = listOf(year),
      selectedAcademicYearId = "y1",
      grades = listOf(grade1),
      sections = listOf(secA, secB),
      students = listOf(movedStudent),
      invoices = listOf(invMoved, orphanInv),
      vouchers = emptyList(),
      hasLegacyTuitionHistory = false,
    )
    val oldSection = afterTransfer.grades.first().sections.first { it.sectionId == "secA" }
    val newSection = afterTransfer.grades.first().sections.first { it.sectionId == "secB" }
    assertFalse(oldSection.money.hasData)
    assertEquals(600_000L, newSection.money.netDueIqd)
    assertEquals(200_000L, afterTransfer.unassignedMoney.netDueIqd)
    assertEquals(800_000L, afterTransfer.schoolMoney.netDueIqd)
    assertTrue(afterTransfer.placementNoteAr.contains("الحالية"))
  }

  @Test
  fun rbac_allowsPrincipalAndAccountant_deniesOthers_withoutGrantingStudentManagement() = runBlocking {
    val (localDb, schoolId) = newSeededDb(SchoolType.PRIVATE)
    val repo = buildRepo(localDb)

    // ACCOUNTANT allowed for hierarchical finance & P-01 statement, still DENIED STUDENT_MANAGEMENT
    assertTrue(repo.observeHierarchicalFinancialOverview(schoolId, SchoolRole.ACCOUNTANT).first() is LocalRepositoryResult.Success)
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.ACCOUNTANT, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.VIEW))
    assertTrue(repo.observeHierarchicalFinancialOverview(schoolId, SchoolRole.PRINCIPAL).first() is LocalRepositoryResult.Success)

    // All other roles strictly denied
    val deniedRoles = listOf(
      SchoolRole.VICE_PRINCIPAL,
      SchoolRole.TEACHER,
      SchoolRole.ADMIN_STAFF,
      SchoolRole.TECH_ADMIN,
    )
    for (role in deniedRoles) {
      val res = repo.observeHierarchicalFinancialOverview(schoolId, role).first()
      assertTrue("Expected $role to be denied", res is LocalRepositoryResult.Denied)
    }
  }

  @Test
  fun governmentSchool_hidesHierarchicalTab_andReturnsEmptyTuitionOverview() = runBlocking {
    val (localDb, schoolId) = newSeededDb(SchoolType.GOVERNMENT)
    val repo = buildRepo(localDb)

    val hierSnap = (repo.observeHierarchicalFinancialOverview(schoolId, SchoolRole.ACCOUNTANT).first() as LocalRepositoryResult.Success).data
    assertFalse(hierSnap.isTuitionOverviewEnabled)
    assertFalse(hierSnap.schoolMoney.hasData)
    assertNull(hierSnap.schoolMoney.collectionRatePercent)
    assertTrue(hierSnap.grades.isEmpty())
    assertTrue(hierSnap.unassignedStudents.isEmpty())

    val govState = FinancialUiState(
      schoolType = SchoolType.GOVERNMENT,
      capabilities = SchoolTypePolicy.capabilitiesFor(SchoolType.GOVERNMENT),
      hasLegacyTuitionHistory = false,
    )
    assertEquals(
      listOf(FinancialTab.REPORT, FinancialTab.VOUCHERS, FinancialTab.CATEGORIES),
      govState.visibleTabs,
    )
    assertFalse(FinancialTab.HIERARCHICAL in govState.visibleTabs)

    val privateState = FinancialUiState(
      schoolType = SchoolType.PRIVATE,
      capabilities = SchoolTypePolicy.capabilitiesFor(SchoolType.PRIVATE),
    )
    assertTrue(FinancialTab.HIERARCHICAL in privateState.visibleTabs)
  }

  @Test
  fun composeUi_drillsSchoolToGradeToSectionToStudentStatement_andHandlesEmptyAndGovStates() {
    val caps = SchoolTypePolicy.capabilitiesFor(SchoolType.PRIVATE)
    val year = LocalAcademicYear("y1", "s1", "2026-2027", "2026-09-01", "2027-06-30", isCurrent = true, isArchived = false, createdAtEpochMs = 0L)
    val grade1 = GradeLevelModel("g1", "s1", "الأول الابتدائي", "PRIMARY", 1, false)
    val secA = SectionModel("secA", "s1", "y1", "2026-2027", "g1", "الأول الابتدائي", "أ", 30, "101", false)
    val st1 = FinancialStudentDirectoryRef("st1", "ST-001", "علي حسن", "y1", "g1", "secA", false)
    val inv1 = sampleInvoice("inv1", "y1", "st1", gross = 500_000L, discount = 0L, net = 500_000L, status = InvoiceStatus.PARTIALLY_PAID)
    val v1 = sampleVoucher("v1", "y1", VoucherType.RECEIPT, VoucherStatus.POSTED, invoiceId = "inv1", studentId = "st1", amount = 250_000L)

    val snap = HierarchicalFinancialOverviewCalculator.compute(
      schoolType = SchoolType.PRIVATE,
      capabilities = caps,
      academicYears = listOf(year),
      selectedAcademicYearId = "y1",
      grades = listOf(grade1),
      sections = listOf(secA),
      students = listOf(st1),
      invoices = listOf(inv1),
      vouchers = listOf(v1),
      hasLegacyTuitionHistory = false,
    )

    var mode by mutableStateOf(FinancialHierarchyMode.SCHOOL)
    var selectedGradeId by mutableStateOf<String?>(null)
    var selectedSectionId by mutableStateOf<String?>(null)
    var openedStatementStudentId by mutableStateOf<String?>(null)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LazyColumn {
            hierarchicalFinancialOverviewItems(
              snapshot = snap,
              mode = mode,
              selectedGradeId = selectedGradeId,
              selectedSectionId = selectedSectionId,
              studentSearchQuery = "",
              studentFilter = FinancialStudentFilter.ALL,
              onSelectYear = {},
              onOpenSchool = {
                mode = FinancialHierarchyMode.SCHOOL
                selectedGradeId = null
                selectedSectionId = null
              },
              onOpenGrade = { gid ->
                mode = FinancialHierarchyMode.GRADE
                selectedGradeId = gid
                selectedSectionId = null
              },
              onOpenSection = { sid ->
                mode = FinancialHierarchyMode.SECTION
                selectedSectionId = sid
              },
              onNavigateUp = {
                if (mode == FinancialHierarchyMode.SECTION) {
                  mode = FinancialHierarchyMode.GRADE
                  selectedSectionId = null
                } else {
                  mode = FinancialHierarchyMode.SCHOOL
                  selectedGradeId = null
                }
              },
              onStudentSearchChange = {},
              onSelectStudentFilter = {},
              onOpenStudentStatement = { openedStatementStudentId = it },
            )
          }
        }
      }
    }

    composeRule.onNodeWithTag("fin_hier_school_summary_card").assertIsDisplayed()
    composeRule.onNodeWithTag("fin_hier_placement_note").assertIsDisplayed()
    composeRule.onNodeWithTag("fin_hier_grade_g1").performScrollTo().performClick()

    composeRule.onNodeWithTag("fin_hier_grade_summary_card").assertIsDisplayed()
    composeRule.onNodeWithTag("fin_hier_section_secA").performScrollTo().performClick()

    composeRule.onNodeWithTag("fin_hier_section_summary_card").assertIsDisplayed()
    composeRule.onNodeWithTag("fin_hier_student_st1").performScrollTo().performClick()

    assertEquals("st1", openedStatementStudentId)

    composeRule.onNodeWithTag("fin_hier_back_button").performClick()
    composeRule.onNodeWithTag("fin_hier_grade_summary_card").assertIsDisplayed()
  }

  @Test
  fun composeUi_showsEmptyStateAndGovernmentRestrictionClearly() {
    val emptyPrivate = HierarchicalFinancialOverviewCalculator.compute(
      schoolType = SchoolType.PRIVATE,
      capabilities = SchoolTypePolicy.capabilitiesFor(SchoolType.PRIVATE),
      academicYears = emptyList(),
      selectedAcademicYearId = null,
      grades = emptyList(),
      sections = emptyList(),
      students = emptyList(),
      invoices = emptyList(),
      vouchers = emptyList(),
      hasLegacyTuitionHistory = false,
    )
    val govDisabled = HierarchicalFinancialOverviewCalculator.compute(
      schoolType = SchoolType.GOVERNMENT,
      capabilities = SchoolTypePolicy.capabilitiesFor(SchoolType.GOVERNMENT),
      academicYears = emptyList(),
      selectedAcademicYearId = null,
      grades = emptyList(),
      sections = emptyList(),
      students = emptyList(),
      invoices = emptyList(),
      vouchers = emptyList(),
      hasLegacyTuitionHistory = false,
    )
    var currentSnap by mutableStateOf(emptyPrivate)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LazyColumn {
            hierarchicalFinancialOverviewItems(
              snapshot = currentSnap,
              mode = FinancialHierarchyMode.SCHOOL,
              selectedGradeId = null,
              selectedSectionId = null,
              studentSearchQuery = "",
              studentFilter = FinancialStudentFilter.ALL,
              onSelectYear = {},
              onOpenSchool = {},
              onOpenGrade = {},
              onOpenSection = {},
              onNavigateUp = {},
              onStudentSearchChange = {},
              onSelectStudentFilter = {},
              onOpenStudentStatement = null,
            )
          }
        }
      }
    }

    composeRule.onNodeWithTag("fin_hier_school_summary_card").assertIsDisplayed()
    composeRule.onNodeWithText("لا توجد بيانات مالية").assertIsDisplayed()
    composeRule.runOnIdle { currentSnap = govDisabled }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fin_hier_government_notice").assertIsDisplayed()
  }

  @Test
  fun phase3b1_zeroNetWaivedInvoice_andCancelledRemaining_andArchivingPolicy_reconcileAcrossAllLayers() = runBlocking {
    // 1. Direct computeInvoiceStatus truth table
    assertEquals(InvoiceStatus.WAIVED, IqdMoneyUtils.computeInvoiceStatus(0L, 0L, isCancelled = false))
    assertEquals(InvoiceStatus.PAID, IqdMoneyUtils.computeInvoiceStatus(0L, 50_000L, isCancelled = false))
    assertEquals(InvoiceStatus.UNPAID, IqdMoneyUtils.computeInvoiceStatus(500_000L, 0L, isCancelled = false))
    assertEquals(InvoiceStatus.PARTIALLY_PAID, IqdMoneyUtils.computeInvoiceStatus(500_000L, 200_000L, isCancelled = false))
    assertEquals(InvoiceStatus.PAID, IqdMoneyUtils.computeInvoiceStatus(500_000L, 500_000L, isCancelled = false))
    assertEquals(InvoiceStatus.CANCELLED, IqdMoneyUtils.computeInvoiceStatus(500_000L, 0L, isCancelled = true))

    val (localDb, schoolId) = newSeededDb(SchoolType.PRIVATE)
    val repo = buildRepo(localDb)
    val yearId = localDb.localSchoolDao().observeAcademicYears(schoolId).first().first { it.isCurrent }.id
    val principalProfile = localDb.p25SeedDao().listActiveProfiles(schoolId).first { it.roleName == SchoolRole.PRINCIPAL.name }
    val beforeSnap = (repo.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val beforeHier = (repo.observeHierarchicalFinancialOverview(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data

    // 2. Create 100%-discount invoice (gross 400k, discount 400k, net 0, paid 0)
    val waivedId = (repo.createInvoice(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalProfile.id,
      academicYearId = yearId,
      studentId = "std_demo_01",
      categoryId = "fcat_tuition",
      title = "منحة إعفاء كامل",
      dueDateIso = "2026-10-15",
      grossAmountIqd = 400_000L,
      discountIqd = 400_000L,
    ) as LocalRepositoryResult.Success).data

    assertEquals(InvoiceStatus.WAIVED.name, localDb.financeDao().getInvoiceById(schoolId, waivedId)!!.status)

    // Recording payment on waived invoice returns clear non-contradictory message
    val payAttempt = repo.recordInvoicePayment(
      schoolId = schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = principalProfile.id,
      invoiceId = waivedId,
      amountIqd = 50_000L,
      paymentMethod = PaymentMethod.CASH,
      transactionDateIso = "2026-10-16",
      partyName = "ولي الأمر",
    )
    assertTrue(payAttempt is LocalRepositoryResult.ValidationError)
    assertTrue((payAttempt as LocalRepositoryResult.ValidationError).messageAr.contains("معفاة"))

    // Simulate legacy pre-3B.1 zero-net row stored as "UNPAID" in Room (zero DB migration)
    val legacyWaivedId = "inv_legacy_waived"
    localDb.financeDao().insertInvoice(
      com.iraqischool.platform.local.data.db.LocalStudentInvoiceEntity(
        id = legacyWaivedId,
        schoolId = schoolId,
        academicYearId = yearId,
        studentId = "std_demo_01",
        categoryId = "fcat_tuition",
        invoiceNumber = "INV-LEGACY-000",
        title = "فاتورة إعفاء قديمة",
        dueDateIso = "2026-10-10",
        grossAmountIqd = 250_000L,
        discountIqd = 250_000L,
        netAmountIqd = 0L,
        status = InvoiceStatus.UNPAID.name,
        cancelReasonAr = null,
        isArchived = false,
        isDemoData = false,
        createdByProfileId = principalProfile.id,
        createdByRole = SchoolRole.PRINCIPAL.name,
        createdAtEpochMs = 0L,
        updatedAtEpochMs = 0L,
      ),
    )

    // Cancel existing unpaid seeded invoice inv_demo_03 to verify remainingIqd == 0L on cancelled invoice
    val cancelRes = repo.cancelInvoice(schoolId, SchoolRole.PRINCIPAL, principalProfile.id, "inv_demo_03", "إلغاء لغرض التحقق")
    assertTrue(cancelRes is LocalRepositoryResult.Success)

    val afterSnap = (repo.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val afterHier = (repo.observeHierarchicalFinancialOverview(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data

    val waivedModel = afterSnap.invoices.first { it.id == waivedId }
    val legacyWaivedModel = afterSnap.invoices.first { it.id == legacyWaivedId }
    val cancelledModel = afterSnap.invoices.first { it.id == "inv_demo_03" }

    assertEquals(InvoiceStatus.WAIVED, waivedModel.status)
    assertEquals(0L, waivedModel.remainingIqd)
    assertEquals(InvoiceStatus.WAIVED, legacyWaivedModel.status)
    assertEquals(0L, legacyWaivedModel.remainingIqd)
    assertEquals(InvoiceStatus.CANCELLED, cancelledModel.status)
    assertEquals(0L, cancelledModel.remainingIqd)
    assertEquals(300_000L, cancelledModel.grossAmountIqd) // historical amount preserved

    // Hierarchical counts & totals: 2 waived invoices kept in gross/discount/history, excluded from unpaid & remaining
    assertEquals(beforeHier.schoolMoney.statusBreakdown.waivedCount + 2, afterHier.schoolMoney.statusBreakdown.waivedCount)
    assertEquals(beforeHier.schoolMoney.statusBreakdown.unpaidCount - 1, afterHier.schoolMoney.statusBreakdown.unpaidCount) // only inv_demo_03 removed
    assertEquals(beforeHier.schoolMoney.statusBreakdown.cancelledCount + 1, afterHier.schoolMoney.statusBreakdown.cancelledCount)
    assertEquals(beforeHier.schoolMoney.grossIqd + 650_000L - 300_000L, afterHier.schoolMoney.grossIqd)
    assertEquals(beforeHier.schoolMoney.discountIqd + 650_000L, afterHier.schoolMoney.discountIqd)
    assertEquals(beforeHier.schoolMoney.netDueIqd - 300_000L, afterHier.schoolMoney.netDueIqd)
    assertEquals(beforeHier.schoolMoney.remainingIqd - 300_000L, afterHier.schoolMoney.remainingIqd)
    assertEquals(beforeSnap.report.totalCollectedOnInvoicesIqd, afterSnap.report.totalCollectedOnInvoicesIqd)

    // P-01 statement matches hierarchical totals for std_demo_01
    val std01Stmt = buildStudentFinancialStatement(
      studentId = "std_demo_01",
      studentName = "std_demo_01",
      studentCode = "CODE",
      allInvoices = afterSnap.invoices,
      allVouchers = afterSnap.vouchers,
      schoolType = afterSnap.schoolType,
      capabilities = afterSnap.capabilities,
    )
    val std01Hier = afterHier.grades.flatMap { it.sections }.flatMap { it.students }.first { it.studentId == "std_demo_01" }
    assertEquals(std01Stmt.totalGrossIqd, std01Hier.money.grossIqd)
    assertEquals(std01Stmt.totalDiscountIqd, std01Hier.money.discountIqd)
    assertEquals(std01Stmt.totalNetDueIqd, std01Hier.money.netDueIqd)
    assertEquals(std01Stmt.totalPaidIqd, std01Hier.money.paidIqd)
    assertEquals(std01Stmt.totalRemainingIqd, std01Hier.money.remainingIqd)
    assertEquals(InvoiceStatus.PAID, std01Hier.money.dominantStatus) // 1 paid + 2 waived, remaining == 0

    // Both new WAIVED and legacy stored-as-UNPAID zero-net invoices are archivable
    assertTrue(repo.setInvoiceArchived(schoolId, SchoolRole.PRINCIPAL, principalProfile.id, waivedId, true) is LocalRepositoryResult.Success)
    assertTrue(repo.setInvoiceArchived(schoolId, SchoolRole.PRINCIPAL, principalProfile.id, legacyWaivedId, true) is LocalRepositoryResult.Success)
  }

  @Test
  fun phase3b1_composeUi_displaysWaivedStatus_cancelledZeroRemaining_andAnomalousOverpaymentNotice() {
    val waivedInv = sampleInvoice("w1", "y1", "st1", gross = 400_000L, discount = 400_000L, net = 0L, status = InvoiceStatus.WAIVED)
    val cancelledInv = sampleInvoice("c1", "y1", "st1", gross = 300_000L, discount = 0L, net = 300_000L, status = InvoiceStatus.CANCELLED)
    val overpaidInv = sampleInvoice("o1", "y1", "st1", gross = 200_000L, discount = 0L, net = 200_000L, status = InvoiceStatus.PAID)
      .copy(paidIqd = 250_000L, remainingIqd = 0L)

    val year = LocalAcademicYear("y1", "s1", "2026-2027", "2026-09-01", "2027-06-30", isCurrent = true, isArchived = false, createdAtEpochMs = 0L)
    val grade1 = GradeLevelModel("g1", "s1", "الأول الابتدائي", "PRIMARY", 1, false)
    val secA = SectionModel("secA", "s1", "y1", "2026-2027", "g1", "الأول الابتدائي", "أ", 30, "101", false)
    val st1 = FinancialStudentDirectoryRef("st1", "ST-001", "علي حسن", "y1", "g1", "secA", false)
    val waivedOnlySnap = HierarchicalFinancialOverviewCalculator.compute(
      schoolType = SchoolType.PRIVATE,
      capabilities = SchoolTypePolicy.capabilitiesFor(SchoolType.PRIVATE),
      academicYears = listOf(year),
      selectedAcademicYearId = "y1",
      grades = listOf(grade1),
      sections = listOf(secA),
      students = listOf(st1),
      invoices = listOf(waivedInv),
      vouchers = emptyList(),
      hasLegacyTuitionHistory = false,
    )
    assertEquals(InvoiceStatus.WAIVED, waivedOnlySnap.schoolMoney.dominantStatus)
    assertEquals(1, waivedOnlySnap.schoolMoney.statusBreakdown.waivedCount)
    assertEquals(0, waivedOnlySnap.schoolMoney.statusBreakdown.unpaidCount)
    assertNull(waivedOnlySnap.schoolMoney.collectionRatePercent)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LazyColumn {
            hierarchicalFinancialOverviewItems(
              snapshot = waivedOnlySnap,
              mode = FinancialHierarchyMode.SCHOOL,
              selectedGradeId = null,
              selectedSectionId = null,
              studentSearchQuery = "",
              studentFilter = FinancialStudentFilter.ALL,
              onSelectYear = {},
              onOpenSchool = {},
              onOpenGrade = {},
              onOpenSection = {},
              onNavigateUp = {},
              onStudentSearchChange = {},
              onSelectStudentFilter = {},
              onOpenStudentStatement = null,
            )
            item {
              FinancialInvoiceCard(
                invoice = waivedInv,
                canPay = true,
                canCancel = false,
                canArchive = true,
                onPay = {},
                onToggleArchive = {},
              )
            }
            item {
              FinancialInvoiceCard(
                invoice = cancelledInv,
                canPay = false,
                canCancel = false,
                canArchive = false,
                onPay = {},
              )
            }
            item {
              FinancialInvoiceCard(
                invoice = overpaidInv,
                canPay = false,
                canCancel = false,
                canArchive = false,
                onPay = {},
              )
            }
          }
        }
      }
    }

    composeRule.onNodeWithText("لا يوجد صافي مستحق (خصم كامل)").assertIsDisplayed()
    composeRule.onNodeWithText("معفاة بخصم كامل: 1").assertIsDisplayed()
    composeRule.onNodeWithTag("fin_invoice_card_c1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("المتبقي (ملغاة)").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("fin_invoice_overpaid_notice_o1").performScrollTo().assertIsDisplayed()
  }

  private fun sampleInvoice(
    id: String,
    yearId: String,
    studentId: String,
    gross: Long,
    discount: Long,
    net: Long,
    status: InvoiceStatus,
  ) = StudentInvoiceModel(
    id = id,
    schoolId = "s1",
    academicYearId = yearId,
    academicYearLabel = "2026-2027",
    studentId = studentId,
    studentName = "طالب $studentId",
    studentCode = "CODE-$studentId",
    categoryId = "cat_tuition",
    categoryNameAr = "أقساط دراسية",
    invoiceNumber = "INV-$id",
    title = "قسط دراسي",
    dueDateIso = "2026-10-01",
    grossAmountIqd = gross,
    discountIqd = discount,
    netAmountIqd = net,
    paidIqd = 0L,
    remainingIqd = net,
    status = status,
    cancelReasonAr = if (status == InvoiceStatus.CANCELLED) "إلغاء تجريبي" else null,
    isArchived = false,
    isDemoData = true,
  )

  private fun sampleVoucher(
    id: String,
    yearId: String,
    type: VoucherType,
    status: VoucherStatus,
    invoiceId: String?,
    studentId: String?,
    amount: Long,
  ) = FinancialVoucherModel(
    id = id,
    schoolId = "s1",
    academicYearId = yearId,
    academicYearLabel = "2026-2027",
    voucherNumber = "VCH-$id",
    voucherType = type,
    categoryId = if (invoiceId != null) "cat_tuition" else "cat_general",
    categoryNameAr = if (invoiceId != null) "أقساط دراسية" else "عام",
    invoiceId = invoiceId,
    invoiceNumber = invoiceId?.let { "INV-$it" },
    studentId = studentId,
    studentName = studentId?.let { "طالب $it" },
    partyName = "جهة تجريبية",
    amountIqd = amount,
    paymentMethod = PaymentMethod.CASH,
    transactionDateIso = "2026-10-02",
    referenceNote = "",
    status = status,
    reversedByVoucherId = null,
    reversesVoucherId = null,
    reversalReasonAr = null,
    isArchived = false,
    createdByRole = SchoolRole.ACCOUNTANT,
    isDemoData = true,
  )
}
