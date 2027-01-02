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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.CalendarRepository
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.SchoolTaskRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.repository.TeacherManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.CalendarEventStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.TaskFilterPreset
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.attendance.AttendanceScreen
import com.iraqischool.platform.local.ui.attendance.AttendanceViewModel
import com.iraqischool.platform.local.ui.calendar.CalendarTasksScreen
import com.iraqischool.platform.local.ui.calendar.CalendarTasksViewModel
import com.iraqischool.platform.local.ui.finance.FinancialScreen
import com.iraqischool.platform.local.ui.finance.FinancialViewModel
import com.iraqischool.platform.local.ui.students.StudentManagementScreen
import com.iraqischool.platform.local.ui.students.StudentManagementViewModel
import com.iraqischool.platform.local.ui.teachers.TeacherManagementScreen
import com.iraqischool.platform.local.ui.teachers.TeacherManagementViewModel
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class BatchB1SearchFilterTest {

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
    val localDb: LocalSchoolDatabase,
    val seeder: IraqiDemoSchoolSeeder,
    val session: LocalSessionManager,
    val scopeResolver: TeacherScopeResolver,
  )

  private fun createHarness(role: SchoolRole = SchoolRole.PRINCIPAL): Harness {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "b1_${System.nanoTime()}.preferences_pb") },
    )
    val seeder = IraqiDemoSchoolSeeder(localDb.localSchoolDao())
    val session = LocalSessionManager(dataStore)
    runBlocking {
      val s = seeder.ensureSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(s.schoolId)
      P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(s.schoolId)
      P24CalendarTasksDemoSeeder(localDb.p24SeedDao()).ensureSeeded(s.schoolId)
      P25DemoSeeder(localDb.p25SeedDao()).ensureSeeded(s.schoolId)
      P32TeacherLinksDemoSeeder(localDb).ensureSeeded(s.schoolId)
      session.switchRole(role, s.defaultPrincipalProfileId, s.schoolId)
    }
    return Harness(
      localDb = localDb,
      seeder = seeder,
      session = session,
      scopeResolver = TeacherScopeResolver(localDb.localSchoolDao(), localDb.teacherDao()),
    )
  }

  private fun waitUntil(timeoutMs: Long = 8_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.waitForIdle()
      if (predicate()) return
      Thread.sleep(20L)
    }
    org.robolectric.shadows.ShadowLooper.idleMainLooper()
    composeRule.waitForIdle()
    check(predicate()) { "Timed out waiting for Compose UI state." }
  }

  @Test
  fun `AttendanceScreen sheet combines date, section, status, active chip removal, and search clear`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = AttendanceViewModel(
      attendanceRepo = AttendanceRepository(h.localDb.localSchoolDao(), h.localDb.schoolStructureDao(), h.localDb.studentDao(), h.localDb.attendanceDao(), teacherScopeResolver = h.scopeResolver),
      schoolAdminRepo = SchoolAdminRepository(h.localDb.localSchoolDao(), h.localDb.schoolStructureDao(), h.localDb.teacherDao(), h.localDb.studentDao(), teacherScopeResolver = h.scopeResolver),
      studentRepo = StudentManagementRepository(h.localDb.localSchoolDao(), h.localDb.schoolStructureDao(), h.localDb.studentDao(), teacherScopeResolver = h.scopeResolver),
      sessionManager = h.session,
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          AttendanceScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.records.isNotEmpty() }

    composeRule.onNodeWithTag("attendance_search_input").performScrollTo().performTextInput("STD")
    waitUntil { vm.uiState.value.searchQuery == "STD" }
    composeRule.onNodeWithTag("attendance_search_clear").performClick()
    waitUntil { vm.uiState.value.searchQuery.isEmpty() }

    val targetDate = vm.uiState.value.records.first().attendanceDateIso
    val targetSectionId = vm.uiState.value.sections.first().id

    composeRule.onNodeWithTag("attendance_open_filters_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("attendance_quick_date_$targetDate").performScrollTo().performClick()
    composeRule.onNodeWithTag("attendance_sheet_section_chip_$targetSectionId").performScrollTo().performClick()
    composeRule.onNodeWithTag("attendance_status_chip_PRESENT").performScrollTo().performClick()
    composeRule.onNodeWithTag("attendance_sheet_apply_button").performClick()
    composeRule.waitForIdle()

    assertEquals(targetDate, vm.uiState.value.dateFilterIso)
    assertEquals(targetSectionId, vm.uiState.value.sectionFilterId)
    assertEquals(AttendanceStatus.PRESENT, vm.uiState.value.statusFilter)

    composeRule.onNodeWithTag("attendance_active_date_chip").assertIsDisplayed()
    composeRule.onNodeWithTag("attendance_active_status_chip").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    assertNull(vm.uiState.value.statusFilter)

    composeRule.onNodeWithTag("attendance_reset_filters_button").performClick()
    composeRule.waitForIdle()
    assertEquals("", vm.uiState.value.dateFilterIso)
    assertNull(vm.uiState.value.sectionFilterId)
    assertNull(vm.uiState.value.statusFilter)
  }

  @Test
  fun `StudentManagementScreen sheet combines grade, status, archived, search clear, and reset`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = StudentManagementViewModel(
      studentRepo = StudentManagementRepository(h.localDb.localSchoolDao(), h.localDb.schoolStructureDao(), h.localDb.studentDao(), teacherScopeResolver = h.scopeResolver),
      schoolAdminRepo = SchoolAdminRepository(h.localDb.localSchoolDao(), h.localDb.schoolStructureDao(), h.localDb.teacherDao(), h.localDb.studentDao(), teacherScopeResolver = h.scopeResolver),
      sessionManager = h.session,
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          StudentManagementScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.students.isNotEmpty() }
    val initialCount = vm.uiState.value.filteredStudents.size

    composeRule.onNodeWithTag("student_search_input").performTextInput("STD")
    waitUntil { vm.uiState.value.searchQuery == "STD" }
    composeRule.onNodeWithTag("student_search_clear").performClick()
    waitUntil { vm.uiState.value.searchQuery.isEmpty() }

    val targetGradeId = vm.uiState.value.gradeLevels.first().id
    composeRule.onNodeWithTag("student_open_filters_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("student_grade_chip_$targetGradeId").performScrollTo().performClick()
    composeRule.onNodeWithTag("student_status_chip_ACTIVE").performScrollTo().performClick()
    composeRule.onNodeWithTag("student_archived_chip").performScrollTo().performClick()
    composeRule.onNodeWithTag("student_sheet_apply_button").performClick()
    composeRule.waitForIdle()

    assertEquals(targetGradeId, vm.uiState.value.gradeFilterId)
    assertEquals(StudentEnrollmentStatus.ACTIVE, vm.uiState.value.statusFilter)
    assertTrue(vm.uiState.value.showArchived)
    composeRule.onNodeWithTag("student_active_grade_chip").assertIsDisplayed()
    composeRule.onNodeWithTag("student_active_status_chip").assertIsDisplayed()
    composeRule.onNodeWithTag("student_active_archived_chip").assertIsDisplayed()

    composeRule.onNodeWithTag("student_reset_filters_button").performClick()
    composeRule.waitForIdle()
    assertNull(vm.uiState.value.gradeFilterId)
    assertNull(vm.uiState.value.statusFilter)
    assertFalse(vm.uiState.value.showArchived)
    assertEquals(initialCount, vm.uiState.value.filteredStudents.size)
  }

  @Test
  fun `TeacherManagementScreen supports search clear, single-row chips, and reset`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = TeacherManagementViewModel(
      teacherRepo = TeacherManagementRepository(h.localDb.localSchoolDao(), h.localDb.schoolStructureDao(), h.localDb.teacherDao()),
      schoolAdminRepo = SchoolAdminRepository(h.localDb.localSchoolDao(), h.localDb.schoolStructureDao(), h.localDb.teacherDao(), h.localDb.studentDao()),
      sessionManager = h.session,
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          TeacherManagementScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.teachers.isNotEmpty() }

    composeRule.onNodeWithTag("teacher_search_input").performTextInput("TCH")
    waitUntil { vm.uiState.value.searchQuery == "TCH" }
    composeRule.onNodeWithTag("teacher_search_clear").performClick()
    waitUntil { vm.uiState.value.searchQuery.isEmpty() }

    composeRule.onNodeWithTag("teacher_status_chip_ACTIVE").performClick()
    composeRule.waitForIdle()
    assertEquals(TeacherEmploymentStatus.ACTIVE, vm.uiState.value.statusFilter)

    composeRule.onNodeWithTag("teacher_reset_filters_button").performClick()
    composeRule.waitForIdle()
    assertNull(vm.uiState.value.statusFilter)
    assertFalse(vm.uiState.value.showArchived)
  }

  @Test
  fun `CalendarTasksScreen supports event filter sheet, task preset row, and task priority sheet`() {
    val h = createHarness(SchoolRole.PRINCIPAL)
    val vm = CalendarTasksViewModel(
      foundationRepository = LocalSchoolFoundationRepository(h.localDb.localSchoolDao(), h.seeder),
      schoolAdminRepository = SchoolAdminRepository(h.localDb.localSchoolDao(), h.localDb.schoolStructureDao(), h.localDb.teacherDao(), h.localDb.studentDao()),
      calendarRepository = CalendarRepository(h.localDb.localSchoolDao(), h.localDb.schoolStructureDao(), h.localDb.calendarEventDao(), h.localDb.gradesExamsDao()),
      taskRepository = SchoolTaskRepository(h.localDb.localSchoolDao(), h.localDb.schoolTaskDao()),
      sessionManager = h.session,
      todayIsoProvider = { "2026-12-21" },
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          CalendarTasksScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    waitUntil { !vm.uiState.value.isLoading }

    // Calendar tab event filter sheet
    composeRule.onNodeWithTag("calendar_open_event_filters_button").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("calendar_event_status_all").performScrollTo().performClick()
    composeRule.onNodeWithTag("calendar_event_type_HOLIDAY").performScrollTo().performClick()
    composeRule.onNodeWithTag("calendar_event_sheet_apply_button").performClick()
    composeRule.waitForIdle()

    assertNull(vm.uiState.value.selectedEventStatus)
    assertEquals(CalendarEventType.HOLIDAY, vm.uiState.value.selectedEventType)
    composeRule.onNodeWithTag("calendar_active_status_chip").assertIsDisplayed()
    composeRule.onNodeWithTag("calendar_active_type_chip").assertIsDisplayed()
    composeRule.onNodeWithTag("calendar_reset_event_filters_button").performClick()
    composeRule.waitForIdle()
    assertEquals(CalendarEventStatus.ACTIVE, vm.uiState.value.selectedEventStatus)
    assertNull(vm.uiState.value.selectedEventType)

    // Tasks tab preset + priority sheet
    composeRule.onNodeWithTag("calendar_tab_tasks").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("task_filter_overdue").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    assertEquals(TaskFilterPreset.OVERDUE, vm.uiState.value.taskFilterPreset)

    composeRule.onNodeWithTag("task_open_priority_filters_button").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("task_priority_chip_HIGH").performScrollTo().performClick()
    composeRule.onNodeWithTag("task_priority_sheet_apply_button").performClick()
    composeRule.waitForIdle()
    assertEquals(TaskPriority.HIGH, vm.uiState.value.selectedTaskPriority)

    composeRule.onNodeWithTag("task_reset_filters_button").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals(TaskFilterPreset.ALL, vm.uiState.value.taskFilterPreset)
    assertNull(vm.uiState.value.selectedTaskPriority)
  }

  @Test
  fun `FinancialScreen supports StandardSearchField clear and single-row invoice and voucher chips`() {
    val h = createHarness(SchoolRole.ACCOUNTANT)
    val vm = FinancialViewModel(
      foundationRepository = LocalSchoolFoundationRepository(h.localDb.localSchoolDao(), h.seeder),
      financialRepository = FinancialRepository(h.localDb.localSchoolDao(), h.localDb.studentDao(), h.localDb.financeDao()),
      sessionManager = h.session,
      todayIsoProvider = { "2026-12-21" },
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsStateWithLifecycle()
          FinancialScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    waitUntil { !vm.uiState.value.isLoading }

    // Invoices tab
    composeRule.onNodeWithTag("fin_tab_invoices").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fin_search_input").performTextInput("INV")
    waitUntil { vm.uiState.value.searchQuery == "INV" }
    composeRule.onNodeWithTag("fin_search_clear").performClick()
    waitUntil { vm.uiState.value.searchQuery.isEmpty() }

    composeRule.onNodeWithTag("fin_invoice_status_chip_PAID").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals(InvoiceStatus.PAID, vm.uiState.value.selectedInvoiceStatus)
    composeRule.onNodeWithTag("fin_invoice_reset_filters_button").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertNull(vm.uiState.value.selectedInvoiceStatus)

    // Vouchers tab
    composeRule.onNodeWithTag("fin_tab_vouchers").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fin_voucher_type_chip_RECEIPT").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals(VoucherType.RECEIPT, vm.uiState.value.selectedVoucherType)
    composeRule.onNodeWithTag("fin_voucher_reset_filters_button").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertNull(vm.uiState.value.selectedVoucherType)
  }
}
