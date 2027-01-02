package com.iraqischool.platform

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.FinanceCategoryModel
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAlertDialogRenderer
import com.iraqischool.platform.local.ui.LocalFoundationViewModel
import com.iraqischool.platform.local.ui.finance.CreateCategoryDialog
import com.iraqischool.platform.local.ui.finance.CreateGeneralVoucherDialog
import com.iraqischool.platform.local.ui.finance.FinancialScreen
import com.iraqischool.platform.local.ui.finance.FinancialTab
import com.iraqischool.platform.local.ui.finance.FinancialViewModel
import com.iraqischool.platform.local.ui.school.SchoolAdminScreen
import com.iraqischool.platform.local.ui.school.SchoolAdminViewModel
import com.iraqischool.platform.local.ui.screens.LocalDemoShellScreen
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class SchoolTypeUiTest {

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

  private fun createHarness(): Triple<LocalSchoolDatabase, IraqiDemoSchoolSeeder, LocalSessionManager> {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "st_ui_${System.nanoTime()}.preferences_pb") },
    )
    return Triple(localDb, IraqiDemoSchoolSeeder(localDb.localSchoolDao()), LocalSessionManager(dataStore))
  }

  private fun prepareSeeded(
    schoolType: SchoolType,
    role: SchoolRole,
    seedFinanceAsPrivate: Boolean = false,
  ): Triple<LocalSchoolDatabase, IraqiDemoSchoolSeeder, LocalSessionManager> {
    val (localDb, seeder, session) = createHarness()
    runBlocking {
      val s = seeder.ensureSeeded(schoolType = if (seedFinanceAsPrivate) SchoolType.PRIVATE else schoolType, lockSchoolType = true)
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(s.schoolId)
      P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(s.schoolId)
      P24CalendarTasksDemoSeeder(localDb.p24SeedDao()).ensureSeeded(s.schoolId)
      P25DemoSeeder(localDb.p25SeedDao()).ensureSeeded(
        schoolId = s.schoolId,
        schoolType = if (seedFinanceAsPrivate) SchoolType.PRIVATE else schoolType,
      )
      P32TeacherLinksDemoSeeder(localDb).ensureSeeded(s.schoolId)
      if (seedFinanceAsPrivate && schoolType == SchoolType.GOVERNMENT) {
        localDb.openHelper.writableDatabase.execSQL(
          "UPDATE local_schools SET schoolType = 'GOVERNMENT', schoolTypeLocked = 1 WHERE id = '${s.schoolId}'",
        )
      }
      session.switchRole(role, s.defaultPrincipalProfileId, s.schoolId)
    }
    return Triple(localDb, seeder, session)
  }

  private fun awaitCondition(label: String, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + 10_000
    while (!condition() && System.currentTimeMillis() < deadline) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.mainClock.advanceTimeByFrame()
      Thread.sleep(20)
    }
    if (!condition()) throw AssertionError("Timed out waiting for: $label")
    composeRule.waitForIdle()
  }

  @Test
  fun `Fresh launch shows SchoolTypeSetupScreen before dashboard and locks GOVERNMENT`() {
    val (localDb, seeder, session) = createHarness()
    val foundationRepo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder)
    val vm = LocalFoundationViewModel(
      repository = foundationRepo,
      sessionManager = session,
      p22AcademicSeeder = P22AcademicDemoSeeder(localDb.p22SeedDao()),
      p25DemoSeeder = P25DemoSeeder(localDb.p25SeedDao()),
      requireInitialSchoolTypeSelection = true,
    )

    composeRule.setContent {
      IraqiSchoolPlatformTheme(darkTheme = false, dynamicColor = false) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          val state by vm.uiState.collectAsState()
          LocalDemoShellScreen(
            state = state,
            onSelectRole = vm::switchRole,
            onUpdateSchoolProfile = vm::updateSchoolProfile,
            onAddAcademicYear = vm::addAcademicYear,
            onTestGuard = vm::testRepositoryGuard,
            onOpenLegacyCloudFlow = {},
            onDismissBanner = vm::dismissBanner,
            onConfirmSchoolType = vm::confirmInitialSchoolType,
          )
        }
      }
    }

    awaitCondition("setup screen visible") { vm.uiState.value.needsSchoolTypeSetup }
    composeRule.onNodeWithTag("setup_school_type_government").assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("setup_school_type_confirm_button").assertIsDisplayed().performClick()

    awaitCondition("school locked as GOVERNMENT") {
      val s = vm.uiState.value.school
      s != null && s.schoolTypeLocked && s.schoolType == SchoolType.GOVERNMENT
    }
    awaitCondition("finance seeded for GOVERNMENT") {
      runBlocking {
        val schoolId = vm.uiState.value.school!!.id
        localDb.financeDao().observeCategories(schoolId).first().isNotEmpty()
      }
    }

    val schoolId = vm.uiState.value.school!!.id
    val categories = runBlocking { localDb.financeDao().observeCategories(schoolId).first() }
    val invoices = runBlocking { localDb.financeDao().observeInvoices(schoolId).first() }
    assertTrue(categories.none { it.categoryType == FinanceCategoryType.TUITION_FEE.name })
    assertTrue(invoices.isEmpty())
    assertEquals(0, composeRule.onAllNodesWithTag("setup_school_type_confirm_button").fetchSemanticsNodes().size)
  }

  @Test
  fun `GOVERNMENT FinancialScreen without legacy history hides invoices tab and tuition report cards`() {
    val (localDb, seeder, session) = prepareSeeded(SchoolType.GOVERNMENT, SchoolRole.ACCOUNTANT)
    val vm = FinancialViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      financialRepository = FinancialRepository(localDb.localSchoolDao(), localDb.studentDao(), localDb.financeDao()),
      sessionManager = session,
    )

    composeRule.setContent {
      IraqiSchoolPlatformTheme(darkTheme = false, dynamicColor = false) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          val state by vm.uiState.collectAsState()
          FinancialScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    awaitCondition("finance loaded") { !vm.uiState.value.isLoading && vm.uiState.value.schoolId.isNotBlank() }
    assertEquals(SchoolType.GOVERNMENT, vm.uiState.value.schoolType)
    assertFalse(vm.uiState.value.hasLegacyTuitionHistory)
    assertEquals(
      listOf(FinancialTab.REPORT, FinancialTab.VOUCHERS, FinancialTab.CATEGORIES),
      vm.uiState.value.visibleTabs,
    )
    assertEquals(0, composeRule.onAllNodesWithTag("fin_tab_invoices").fetchSemanticsNodes().size)
    composeRule.onNodeWithTag("fin_tab_vouchers").assertIsDisplayed()
    composeRule.onNodeWithTag("fin_tab_categories").assertIsDisplayed()
    assertEquals(0, composeRule.onAllNodesWithText("المستحق (صافي الفواتير)").fetchSemanticsNodes().size)
  }

  @Test
  fun `GOVERNMENT legacy archive hides pay button and restricts cancel to PRINCIPAL`() {
    val (localDb, seeder, session) = prepareSeeded(
      schoolType = SchoolType.GOVERNMENT,
      role = SchoolRole.ACCOUNTANT,
      seedFinanceAsPrivate = true,
    )
    val vm = FinancialViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      financialRepository = FinancialRepository(localDb.localSchoolDao(), localDb.studentDao(), localDb.financeDao()),
      sessionManager = session,
    )

    composeRule.setContent {
      IraqiSchoolPlatformTheme(darkTheme = false, dynamicColor = false) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          val state by vm.uiState.collectAsState()
          FinancialScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    awaitCondition("legacy finance loaded") { !vm.uiState.value.isLoading && vm.uiState.value.hasLegacyTuitionHistory }
    assertTrue(vm.uiState.value.isGovernmentLegacyArchive)
    assertFalse(vm.uiState.value.canCancelInvoice)
    composeRule.onNodeWithTag("fin_tab_invoices").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fin_legacy_archive_notice").assertIsDisplayed()
    assertEquals(0, composeRule.onAllNodesWithText("تسجيل دفعة").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("إلغاء الفاتورة").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithTag("fin_fab_add").fetchSemanticsNodes().size)

    // Switch to PRINCIPAL -> unpaid invoice cancel action becomes visible, pay button stays hidden
    runBlocking {
      val sId = vm.uiState.value.schoolId
      val p = localDb.localSchoolDao().getStaffProfileByRole(sId, SchoolRole.PRINCIPAL.name)!!
      session.switchRole(SchoolRole.PRINCIPAL, p.id, sId)
    }
    awaitCondition("switched to PRINCIPAL") { vm.uiState.value.activeRole == SchoolRole.PRINCIPAL }
    composeRule.waitForIdle()
    assertTrue(vm.uiState.value.canCancelInvoice)
    assertEquals(0, composeRule.onAllNodesWithText("تسجيل دفعة").fetchSemanticsNodes().size)
    assertTrue(composeRule.onAllNodesWithText("إلغاء الفاتورة").fetchSemanticsNodes().isNotEmpty())
  }

  @Test
  fun `CreateCategoryDialog hides TUITION_FEE option when restricted to GOVERNMENT types`() {
    composeRule.setContent {
      IraqiSchoolPlatformTheme(darkTheme = false, dynamicColor = false) {
        CompositionLocalProvider(
          LocalLayoutDirection provides LayoutDirection.Rtl,
          LocalAlertDialogRenderer provides { _, title, text, confirmButton, dismissButton ->
            Column {
              title()
              text()
              Row {
                confirmButton()
                dismissButton()
              }
            }
          },
        ) {
          CreateCategoryDialog(
            onDismiss = {},
            onConfirm = { _, _, _, _ -> },
            allowedCategoryTypes = listOf(FinanceCategoryType.INCOME, FinanceCategoryType.EXPENSE),
          )
        }
      }
    }
    composeRule.onNodeWithTag("fin_cat_type_dropdown").performClick()
    composeRule.waitForIdle()
    assertEquals(0, composeRule.onAllNodesWithText(FinanceCategoryType.TUITION_FEE.labelAr).fetchSemanticsNodes().size)
    composeRule.onNodeWithText(FinanceCategoryType.INCOME.labelAr).assertIsDisplayed()
  }

  @Test
  fun `CreateGeneralVoucherDialog excludes TUITION_FEE categories in GOVERNMENT mode`() {
    val years = listOf(
      LocalAcademicYear(
        id = "yr_1",
        schoolId = "sch_1",
        label = "2026-2027",
        startDateIso = "2026-09-01",
        endDateIso = "2027-06-30",
        isCurrent = true,
        isArchived = false,
        createdAtEpochMs = 0L,
      ),
    )
    val categories = listOf(
      FinanceCategoryModel(
        id = "cat_inc",
        schoolId = "sch_1",
        code = "INC-01",
        nameAr = "منحة حكومية",
        categoryType = FinanceCategoryType.INCOME,
        description = "",
        isArchived = false,
        isDemoData = false,
      ),
      FinanceCategoryModel(
        id = "cat_tui",
        schoolId = "sch_1",
        code = "TUI-01",
        nameAr = "قسط دراسي قديم",
        categoryType = FinanceCategoryType.TUITION_FEE,
        description = "",
        isArchived = false,
        isDemoData = false,
      ),
    )
    composeRule.setContent {
      IraqiSchoolPlatformTheme(darkTheme = false, dynamicColor = false) {
        CompositionLocalProvider(
          LocalLayoutDirection provides LayoutDirection.Rtl,
          LocalAlertDialogRenderer provides { _, title, text, confirmButton, dismissButton ->
            Column {
              title()
              text()
              Row {
                confirmButton()
                dismissButton()
              }
            }
          },
        ) {
          CreateGeneralVoucherDialog(
            defaultDateIso = "2026-10-01",
            academicYears = years,
            categories = categories,
            allowTuitionCategories = false,
            onDismiss = {},
            onConfirm = { _, _, _, _, _, _, _, _ -> },
          )
        }
      }
    }
    // Switch voucher type from PAYMENT to RECEIPT
    composeRule.onNodeWithText("سند صرف").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("سند قبض").performClick()
    composeRule.waitForIdle()
    // RECEIPT auto-selects first eligible category: must be general income, never legacy TUITION_FEE
    composeRule.onNodeWithText("منحة حكومية").assertIsDisplayed()
    assertEquals(0, composeRule.onAllNodesWithText("قسط دراسي قديم").fetchSemanticsNodes().size)
  }

  @Test
  fun `SchoolAdminScreen displays read-only locked school type badge`() {
    val (localDb, seeder, session) = prepareSeeded(SchoolType.GOVERNMENT, SchoolRole.PRINCIPAL)
    val vm = SchoolAdminViewModel(
      schoolAdminRepo = SchoolAdminRepository(
        schoolDao = localDb.localSchoolDao(),
        structureDao = localDb.schoolStructureDao(),
        teacherDao = localDb.teacherDao(),
        studentDao = localDb.studentDao(),
      ),
      foundationRepo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      sessionManager = session,
    )

    composeRule.setContent {
      IraqiSchoolPlatformTheme(darkTheme = false, dynamicColor = false) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          val state by vm.uiState.collectAsState()
          SchoolAdminScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }

    awaitCondition("school admin loaded") { !vm.uiState.value.isLoading && vm.uiState.value.snapshot != null }
    composeRule.onNodeWithTag("school_profile_type_locked_row").assertIsDisplayed()
    composeRule.onNodeWithText("نوع المدرسة: مدرسة حكومية (مقفول بعد التأسيس)").assertIsDisplayed()
  }
}
