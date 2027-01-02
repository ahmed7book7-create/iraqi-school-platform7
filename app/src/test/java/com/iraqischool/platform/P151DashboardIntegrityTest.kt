package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalFinanceCategoryEntity
import com.iraqischool.platform.local.data.db.LocalFinancialVoucherEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolTaskEntity
import com.iraqischool.platform.local.data.db.LocalStudentInvoiceEntity
import com.iraqischool.platform.local.data.repository.LocalDashboardRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.model.DashboardAttendanceSummary
import com.iraqischool.platform.local.model.DashboardGradesSummary
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.LocalDashboardSnapshot
import com.iraqischool.platform.local.model.LocalDashboardState
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalFoundationViewModel
import com.iraqischool.platform.local.ui.screens.LocalHomeTab
import com.iraqischool.platform.local.ui.screens.computeProvableSeals
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P151DashboardIntegrityTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var db: LocalSchoolDatabase? = null
  private var scope: CoroutineScope? = null

  @After
  fun tearDown() {
    db?.close()
    scope?.cancel()
  }

  private fun newInMemoryDb(): LocalSchoolDatabase =
    Room.inMemoryDatabaseBuilder(
      ApplicationProvider.getApplicationContext<Context>(),
      LocalSchoolDatabase::class.java,
    ).allowMainThreadQueries().build().also { db = it }

  private fun buildRepo(localDb: LocalSchoolDatabase, todayIso: String = "2026-12-23"): LocalDashboardRepository =
    LocalDashboardRepository(
      schoolDao = localDb.localSchoolDao(),
      structureDao = localDb.schoolStructureDao(),
      teacherDao = localDb.teacherDao(),
      studentDao = localDb.studentDao(),
      attendanceDao = localDb.attendanceDao(),
      gradesDao = localDb.gradesExamsDao(),
      calendarDao = localDb.calendarEventDao(),
      taskDao = localDb.schoolTaskDao(),
      financeDao = localDb.financeDao(),
      toolsDao = localDb.educationalToolsDao(),
      officeDao = localDb.digitalOfficeDao(),
      todayIsoProvider = { todayIso },
    )

  private fun taskEntity(
    id: String,
    schoolId: String,
    yearId: String,
    status: TaskStatus,
    dueDateIso: String,
    isArchived: Boolean = false,
  ) = LocalSchoolTaskEntity(
    id = id,
    schoolId = schoolId,
    academicYearId = yearId,
    title = "مهمة $id",
    description = "وصف",
    assigneeProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
    assigneeRole = SchoolRole.PRINCIPAL.name,
    createdDateIso = "2026-12-01",
    dueDateIso = dueDateIso,
    dueTimeHm = null,
    priority = TaskPriority.MEDIUM.name,
    status = status.name,
    reminderMinutesBefore = null,
    reminderDismissed = false,
    isArchived = isArchived,
    completedAtEpochMs = if (status == TaskStatus.COMPLETED) 10L else null,
    createdByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
    createdByRole = SchoolRole.PRINCIPAL.name,
    isDemoData = true,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L,
  )

  private fun invoiceEntity(
    id: String,
    schoolId: String,
    yearId: String,
    studentId: String,
    categoryId: String,
    dueDateIso: String,
    netAmountIqd: Long = 250_000L,
    status: InvoiceStatus = InvoiceStatus.UNPAID,
    isArchived: Boolean = false,
  ) = LocalStudentInvoiceEntity(
    id = id,
    schoolId = schoolId,
    academicYearId = yearId,
    studentId = studentId,
    categoryId = categoryId,
    invoiceNumber = "INV-$id",
    title = "قسط $id",
    dueDateIso = dueDateIso,
    grossAmountIqd = netAmountIqd,
    discountIqd = 0L,
    netAmountIqd = netAmountIqd,
    status = status.name,
    cancelReasonAr = if (status == InvoiceStatus.CANCELLED) "إلغاء تجريبي" else null,
    isArchived = isArchived,
    isDemoData = true,
    createdByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
    createdByRole = SchoolRole.ACCOUNTANT.name,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L,
  )

  private fun receiptVoucher(
    id: String,
    schoolId: String,
    yearId: String,
    categoryId: String,
    invoiceId: String,
    studentId: String,
    amountIqd: Long,
  ) = LocalFinancialVoucherEntity(
    id = id,
    schoolId = schoolId,
    academicYearId = yearId,
    voucherNumber = "VCH-$id",
    voucherType = VoucherType.RECEIPT.name,
    categoryId = categoryId,
    invoiceId = invoiceId,
    studentId = studentId,
    partyName = "ولي أمر تجريبي",
    amountIqd = amountIqd,
    paymentMethod = PaymentMethod.CASH.name,
    transactionDateIso = "2026-12-10",
    referenceNote = "",
    status = VoucherStatus.POSTED.name,
    reversedByVoucherId = null,
    reversesVoucherId = null,
    reversalReasonAr = null,
    isArchived = false,
    isDemoData = true,
    createdByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
    createdByRole = SchoolRole.ACCOUNTANT.name,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L,
  )

  @Test
  fun `zero overdue tasks seal follows Rev2 D formula across completed, open on-time, overdue, and excluded tasks`() {
    runBlocking {
      val localDb = newInMemoryDb()
      val seed = IraqiDemoSchoolSeeder(localDb.localSchoolDao()).ensureSeeded()
      val yearId = localDb.localSchoolDao().observeAcademicYears(seed.schoolId).first().first().id
      val repo = buildRepo(localDb, todayIso = "2026-12-23")

      // Excluded-only (CANCELLED + ARCHIVED): D == 0 -> seal HIDDEN
      localDb.schoolTaskDao().insertTasks(
        listOf(
          taskEntity("t_cancel", seed.schoolId, yearId, TaskStatus.CANCELLED, "2026-12-01"),
          taskEntity("t_arch", seed.schoolId, yearId, TaskStatus.NEW, "2026-12-01", isArchived = true),
        ),
      )
      val onlyExcluded = repo.observeDashboard(seed.schoolId, SchoolRole.PRINCIPAL).first()
      assertEquals(0, onlyExcluded.tasks!!.eligibleTasksCount)
      assertEquals(0, onlyExcluded.tasks!!.openTasks)
      assertEquals(0, onlyExcluded.tasks!!.overdueTasks)
      assertTrue(computeProvableSeals(onlyExcluded).none { it.testTag == "dashboard_seal_zero_overdue_tasks" })

      // Case 1: ALL eligible tasks COMPLETED (0 open, 0 overdue, D == 1) -> seal SHOWN
      localDb.schoolTaskDao().insertTask(
        taskEntity("t_done", seed.schoolId, yearId, TaskStatus.COMPLETED, "2026-12-01"),
      )
      val allCompleted = repo.observeDashboard(seed.schoolId, SchoolRole.PRINCIPAL).first()
      assertEquals(1, allCompleted.tasks!!.eligibleTasksCount)
      assertEquals(0, allCompleted.tasks!!.openTasks)
      assertEquals(0, allCompleted.tasks!!.overdueTasks)
      val doneSeal = computeProvableSeals(allCompleted).firstOrNull { it.testTag == "dashboard_seal_zero_overdue_tasks" }
      assertNotNull("All-completed tasks must award zero-overdue seal under Rev.2", doneSeal)
      assertTrue(doneSeal!!.evidenceSummary.contains("مكتملة"))

      // Case 2: Open tasks on time + completed (D == 3, open == 2, overdue == 0) -> seal SHOWN
      localDb.schoolTaskDao().insertTasks(
        listOf(
          taskEntity("t_new_ok", seed.schoolId, yearId, TaskStatus.NEW, "2026-12-23"),
          taskEntity("t_prog_ok", seed.schoolId, yearId, TaskStatus.IN_PROGRESS, "2026-12-30"),
        ),
      )
      val openOnTime = repo.observeDashboard(seed.schoolId, SchoolRole.PRINCIPAL).first()
      assertEquals(3, openOnTime.tasks!!.eligibleTasksCount)
      assertEquals(2, openOnTime.tasks!!.openTasks)
      assertEquals(0, openOnTime.tasks!!.overdueTasks)
      assertTrue(computeProvableSeals(openOnTime).any { it.testTag == "dashboard_seal_zero_overdue_tasks" })

      // Case 3: One overdue open task (D == 4, open == 3, overdue == 1) -> seal HIDDEN
      localDb.schoolTaskDao().insertTask(
        taskEntity("t_late", seed.schoolId, yearId, TaskStatus.IN_PROGRESS, "2026-12-10"),
      )
      val withOverdue = repo.observeDashboard(seed.schoolId, SchoolRole.PRINCIPAL).first()
      assertEquals(4, withOverdue.tasks!!.eligibleTasksCount)
      assertEquals(3, withOverdue.tasks!!.openTasks)
      assertEquals(1, withOverdue.tasks!!.overdueTasks)
      assertTrue(computeProvableSeals(withOverdue).none { it.testTag == "dashboard_seal_zero_overdue_tasks" })
    }
  }

  @Test
  fun `disciplined finance period seal follows Rev2 activeInvoicesCount scoped to current year across all-paid, unpaid on-time, overdue, and excluded`() {
    runBlocking {
      val localDb = newInMemoryDb()
      val seed = IraqiDemoSchoolSeeder(localDb.localSchoolDao()).ensureSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(seed.schoolId)
      val currentYearId = localDb.localSchoolDao().observeAcademicYears(seed.schoolId).first().first().id
      val studentId = localDb.studentDao().observeStudents(seed.schoolId).first().first().id
      val repo = buildRepo(localDb, todayIso = "2026-12-23")

      // Add a previous (non-current) academic year and an overdue invoice in it to prove year scoping.
      val oldYearId = "year_prev_2024_2025"
      localDb.localSchoolDao().insertAcademicYear(
        LocalAcademicYearEntity(
          id = oldYearId,
          schoolId = seed.schoolId,
          label = "2024-2025",
          startDateIso = "2024-09-01",
          endDateIso = "2025-06-30",
          isCurrent = false,
          isArchived = false,
          createdAtEpochMs = 1L,
        ),
      )
      val catId = "cat_tuition_test"
      localDb.financeDao().insertCategory(
        LocalFinanceCategoryEntity(
          id = catId,
          schoolId = seed.schoolId,
          code = "TUI-01",
          nameAr = "أقساط دراسية",
          categoryType = FinanceCategoryType.TUITION_FEE.name,
          description = "",
          isArchived = false,
          isDemoData = true,
          createdAtEpochMs = 1L,
          updatedAtEpochMs = 1L,
        ),
      )

      // Excluded-only in current year (cancelled + archived) + overdue invoice in OLD year -> activeInvoicesCount == 0 -> HIDDEN
      localDb.financeDao().insertInvoices(
        listOf(
          invoiceEntity("inv_old_late", seed.schoolId, oldYearId, studentId, catId, "2025-01-01", status = InvoiceStatus.UNPAID),
          invoiceEntity("inv_cancel", seed.schoolId, currentYearId, studentId, catId, "2026-10-01", status = InvoiceStatus.CANCELLED),
          invoiceEntity("inv_arch", seed.schoolId, currentYearId, studentId, catId, "2026-10-01", status = InvoiceStatus.UNPAID, isArchived = true),
        ),
      )
      val noEligible = repo.observeDashboard(seed.schoolId, SchoolRole.ACCOUNTANT).first()
      assertEquals(0, noEligible.finance!!.activeInvoicesCount)
      assertTrue(computeProvableSeals(noEligible).none { it.testTag == "dashboard_seal_disciplined_finance" })

      // Case 1: ALL active invoices in current year are PAID (0 unpaid/partial, 0 overdue) -> seal SHOWN
      localDb.financeDao().insertInvoice(
        invoiceEntity("inv_paid", seed.schoolId, currentYearId, studentId, catId, "2026-11-01", netAmountIqd = 300_000L, status = InvoiceStatus.PAID),
      )
      localDb.financeDao().insertVoucher(
        receiptVoucher("vch_paid", seed.schoolId, currentYearId, catId, "inv_paid", studentId, 300_000L),
      )
      val allPaid = repo.observeDashboard(seed.schoolId, SchoolRole.ACCOUNTANT).first()
      assertEquals(1, allPaid.finance!!.activeInvoicesCount)
      assertEquals(0, allPaid.finance!!.activeInvoicesUnpaidOrPartialCount)
      assertEquals(0, allPaid.finance!!.activeInvoicesOverdueCount)
      val paidSeal = computeProvableSeals(allPaid).firstOrNull { it.testTag == "dashboard_seal_disciplined_finance" }
      assertNotNull("All-paid current-year invoices must award disciplined-finance seal under Rev.2", paidSeal)
      assertTrue(paidSeal!!.evidenceSummary.contains("مسددة"))

      // Case 2: Unpaid invoice due in the future -> seal SHOWN
      localDb.financeDao().insertInvoice(
        invoiceEntity("inv_future", seed.schoolId, currentYearId, studentId, catId, "2027-01-15", netAmountIqd = 200_000L, status = InvoiceStatus.UNPAID),
      )
      val unpaidOnTime = repo.observeDashboard(seed.schoolId, SchoolRole.PRINCIPAL).first()
      assertEquals(2, unpaidOnTime.finance!!.activeInvoicesCount)
      assertEquals(1, unpaidOnTime.finance!!.activeInvoicesUnpaidOrPartialCount)
      assertEquals(0, unpaidOnTime.finance!!.activeInvoicesOverdueCount)
      assertTrue(computeProvableSeals(unpaidOnTime).any { it.testTag == "dashboard_seal_disciplined_finance" })

      // Case 3: Overdue unpaid invoice in current year -> seal HIDDEN
      localDb.financeDao().insertInvoice(
        invoiceEntity("inv_late", seed.schoolId, currentYearId, studentId, catId, "2026-12-01", netAmountIqd = 150_000L, status = InvoiceStatus.UNPAID),
      )
      val withOverdue = repo.observeDashboard(seed.schoolId, SchoolRole.ACCOUNTANT).first()
      assertEquals(3, withOverdue.finance!!.activeInvoicesCount)
      assertEquals(1, withOverdue.finance!!.activeInvoicesOverdueCount)
      assertTrue(computeProvableSeals(withOverdue).none { it.testTag == "dashboard_seal_disciplined_finance" })

      // Non-finance roles NEVER see the finance seal.
      val vice = repo.observeDashboard(seed.schoolId, SchoolRole.VICE_PRINCIPAL).first()
      assertNull(vice.finance)
      assertTrue(computeProvableSeals(vice).none { it.testTag == "dashboard_seal_disciplined_finance" })
    }
  }

  @Test
  fun `HomeTab distinguishes attendance rate from coverage and prevents false exam stepper completion on inconsistent counts`() {
    val school = LocalSchoolInfo(
      id = "school_p151",
      code = "BGW-151",
      name = "مدرسة الرصافة التجريبية",
      governorate = "بغداد",
      district = "الرصافة",
      educationDirectorate = "الرصافة الأولى",
      stageType = "ابتدائية",
      principalDisplayName = "أ. زينب كريم",
      isDemoData = true,
      seedVersion = 1,
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L,
    )
    // Inconsistent exam counts (activeExams=3, draft+review+locked=1) must NOT claim COMPLETED.
    val snapshot = LocalDashboardSnapshot(
      role = SchoolRole.PRINCIPAL,
      schoolId = school.id,
      todayIso = "2026-12-23",
      attendance = DashboardAttendanceSummary(
        todayTotal = 6,
        todayPresent = 3,
        todayLate = 1,
        todayAbsent = 1,
        todayExcused = 1,
        todayRatePercent = 66.7,
        latestRecordedDateIso = "2026-12-23",
      ),
      grades = DashboardGradesSummary(
        activeExams = 3,
        draftExams = 0,
        underReviewExams = 0,
        approvedLockedExams = 1,
      ),
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LocalHomeTab(
            state = LocalFoundationUiState(
              isLoading = false,
              school = school,
              activeSession = LocalSessionSnapshot(activeRole = SchoolRole.PRINCIPAL),
              dashboardState = LocalDashboardState.Ready(snapshot),
            ),
            onOpenModule = {},
            onBrowseAllModules = {},
            onDismissBanner = {},
          )
        }
      }
    }

    // Explicit attendance rate labels (never coverage wording) + EXCUSED policy disclosed
    composeRule.onNodeWithText("معدل الحضور").assertIsDisplayed()
    composeRule.onNodeWithText("معدل الحضور اليوم").assertIsDisplayed()
    composeRule.onAllNodesWithText("تغطية تسجيل الحضور", substring = true).assertCountEquals(0)
    composeRule.onNodeWithText("مجاز 1 بالمقام", substring = true).assertIsDisplayed()

    // Exam stepper uses exact Arabic enum labels, shows live summary, and avoids false semester claim
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("dashboard_exams_progress_card"))
    composeRule.onNodeWithText("مسار اعتماد الامتحانات").assertIsDisplayed()
    composeRule.onNodeWithText("معتمد ومقفل: 1 من أصل 3 امتحان نشط").assertIsDisplayed()
    composeRule.onNodeWithText("قيد المراجعة (0)").assertIsDisplayed()
    composeRule.onNodeWithText("معتمد ومقفل (1)").assertIsDisplayed()
    composeRule.onAllNodesWithText("الفصل", substring = true).assertCountEquals(0)
  }

  @Test
  fun `rapid cycling across all six roles clears stale snapshots immediately, blocks unauthorized fields, and preserves Room data`() {
    runBlocking {
      val localDb = newInMemoryDb()
      val seed = IraqiDemoSchoolSeeder(localDb.localSchoolDao()).ensureSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(seed.schoolId)
      P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(seed.schoolId)
      P24CalendarTasksDemoSeeder(localDb.p24SeedDao()).ensureSeeded(seed.schoolId)
      P25DemoSeeder(localDb.p25SeedDao()).ensureSeeded(seed.schoolId)
      P26DemoSeeder(localDb.p26SeedDao()).ensureSeeded(seed.schoolId)

      val initialSchoolName = localDb.localSchoolDao().observePrimarySchool().first()!!.name
      val initialStudentsCount = localDb.studentDao().observeStudents(seed.schoolId).first().size
      val initialTeachersCount = localDb.teacherDao().observeTeachers(seed.schoolId).first().size
      val initialInvoicesCount = localDb.financeDao().observeInvoices(seed.schoolId).first().size
      val initialTasksCount = localDb.schoolTaskDao().observeTasks(seed.schoolId).first().size

      val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
      val dataStore = PreferenceDataStoreFactory.create(
        scope = dsScope,
        produceFile = { File(tempFolder.root, "p151_roles_${System.nanoTime()}.preferences_pb") },
      )
      val vm = LocalFoundationViewModel(
        repository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), IraqiDemoSchoolSeeder(localDb.localSchoolDao())),
        sessionManager = LocalSessionManager(dataStore),
        dashboardRepository = buildRepo(localDb, todayIso = "2026-12-20"),
      )

      fun waitForRole(expectedRole: SchoolRole) {
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
          org.robolectric.shadows.ShadowLooper.idleMainLooper()
          val st = vm.uiState.value
          val ds = st.dashboardState
          if (!st.isSwitchingRole &&
            st.school != null &&
            st.activeSession.activeRole == expectedRole &&
            ds is LocalDashboardState.Ready &&
            ds.snapshot.role == expectedRole
          ) return
          Thread.sleep(15L)
        }
        error("Timed out waiting for settled role $expectedRole; current=${vm.uiState.value.activeSession.activeRole}, dash=${vm.uiState.value.dashboardState}")
      }

      waitForRole(SchoolRole.PRINCIPAL)

      val roleSequence = listOf(
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
        SchoolRole.ADMIN_STAFF,
        SchoolRole.ACCOUNTANT,
        SchoolRole.TECH_ADMIN,
        SchoolRole.PRINCIPAL,
      )

      for (nextRole in roleSequence) {
        vm.switchRole(nextRole)
        // Immediately after invoking switchRole, stale previous-role snapshot MUST NOT be shown.
        val afterClick = vm.uiState.value.dashboardState
        assertTrue(
          "Expected Loading or $nextRole immediately after switchRole($nextRole), got $afterClick",
          afterClick is LocalDashboardState.Loading ||
            (afterClick is LocalDashboardState.Ready && afterClick.snapshot.role == nextRole),
        )
        waitForRole(nextRole)
        val snap = (vm.uiState.value.dashboardState as LocalDashboardState.Ready).snapshot
        assertEquals(nextRole, snap.role)

        when (nextRole) {
          SchoolRole.PRINCIPAL -> {
            assertNotNull(snap.finance)
            assertNotNull(snap.people?.activeStudents)
          }
          SchoolRole.VICE_PRINCIPAL -> {
            assertNull(snap.finance)
            assertNotNull(snap.grades)
          }
          SchoolRole.TEACHER -> {
            assertNull(snap.finance)
            assertNull(snap.office)
            assertNull(snap.people?.activeTeachers)
          }
          SchoolRole.ADMIN_STAFF -> {
            assertNull(snap.finance)
            assertNull(snap.grades)
            assertNull(snap.education)
          }
          SchoolRole.ACCOUNTANT -> {
            assertNotNull(snap.finance)
            assertNull(snap.people)
            assertNull(snap.attendance)
            assertNull(snap.grades)
            assertNull(snap.education)
          }
          SchoolRole.TECH_ADMIN -> {
            assertNull(snap.finance)
            assertNull(snap.people?.activeStudents)
            assertNull(snap.attendance)
            assertNull(snap.grades)
            assertNull(snap.education)
            assertNotNull(snap.system)
          }
        }
      }

      // Concurrent back-to-back taps must NOT corrupt pendingRole or leave ViewModel stuck in Loading.
      vm.switchRole(SchoolRole.ACCOUNTANT)
      vm.switchRole(SchoolRole.TECH_ADMIN)
      val settleDeadline = System.currentTimeMillis() + 5_000L
      while (System.currentTimeMillis() < settleDeadline) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val st = vm.uiState.value
        val ds = st.dashboardState
        if (!st.isSwitchingRole && ds is LocalDashboardState.Ready && ds.snapshot.role == st.activeSession.activeRole) break
        Thread.sleep(15L)
      }
      val finalState = vm.uiState.value
      assertTrue(finalState.dashboardState is LocalDashboardState.Ready)
      assertEquals(
        finalState.activeSession.activeRole,
        (finalState.dashboardState as LocalDashboardState.Ready).snapshot.role,
      )

      // Room data MUST remain completely unaffected.
      assertEquals(initialSchoolName, localDb.localSchoolDao().observePrimarySchool().first()!!.name)
      assertEquals(initialStudentsCount, localDb.studentDao().observeStudents(seed.schoolId).first().size)
      assertEquals(initialTeachersCount, localDb.teacherDao().observeTeachers(seed.schoolId).first().size)
      assertEquals(initialInvoicesCount, localDb.financeDao().observeInvoices(seed.schoolId).first().size)
      assertEquals(initialTasksCount, localDb.schoolTaskDao().observeTasks(seed.schoolId).first().size)
    }
  }
}
