package com.iraqischool.platform

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.CalendarRepository
import com.iraqischool.platform.local.data.repository.DigitalOfficeRepository
import com.iraqischool.platform.local.data.repository.EducationalToolsRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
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
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficePriority
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.local.ui.LocalAlertDialogRenderer
import com.iraqischool.platform.local.ui.calendar.CalendarTasksScreen
import com.iraqischool.platform.local.ui.calendar.CalendarTasksViewModel
import com.iraqischool.platform.local.ui.grades.GradesExamsScreen
import com.iraqischool.platform.local.ui.grades.GradesExamsViewModel
import com.iraqischool.platform.local.ui.office.DigitalOfficeScreen
import com.iraqischool.platform.local.ui.office.DigitalOfficeViewModel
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
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class A1DeletionSafetyTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val openedDbs = mutableListOf<LocalSchoolDatabase>()
  private var dsScope: CoroutineScope? = null

  @After
  fun tearDown() {
    dsScope?.cancel()
    dsScope = null
    openedDbs.forEach { if (it.isOpen) it.close() }
    openedDbs.clear()
  }

  @Composable
  private fun InlineDialogTestHost(content: @Composable () -> Unit) {
    CompositionLocalProvider(
      LocalLayoutDirection provides LayoutDirection.Rtl,
      LocalAlertDialogRenderer provides { _, title, text, confirmButton, dismissButton ->
        Surface(modifier = Modifier.zIndex(10f)) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            title()
            text()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              dismissButton()
              confirmButton()
            }
          }
        }
      },
    ) {
      IraqiSchoolPlatformTheme { content() }
    }
  }

  private data class TestStack(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val seeder: IraqiDemoSchoolSeeder,
    val session: LocalSessionManager,
    val foundationRepo: LocalSchoolFoundationRepository,
    val schoolRepo: SchoolAdminRepository,
    val teacherRepo: TeacherManagementRepository,
    val studentRepo: StudentManagementRepository,
    val attendanceRepo: AttendanceRepository,
    val gradesRepo: GradesExamsRepository,
    val calendarRepo: CalendarRepository,
    val taskRepo: SchoolTaskRepository,
    val toolsRepo: EducationalToolsRepository,
    val officeRepo: DigitalOfficeRepository,
  )

  private fun createFullStack(role: SchoolRole = SchoolRole.PRINCIPAL): TestStack {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .addMigrations(*LocalSchoolMigrations.ALL_MIGRATIONS)
      .addCallback(object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
          super.onOpen(db)
          db.execSQL("PRAGMA foreign_keys = ON")
        }
      })
      .build()
      .also { openedDbs.add(it) }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { dsScope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = scope,
      produceFile = { File(tempFolder.root, "a1_${System.nanoTime()}.preferences_pb") },
    )
    val session = LocalSessionManager(dataStore)
    val seeder = IraqiDemoSchoolSeeder(db.localSchoolDao())
    val foundationRepo = LocalSchoolFoundationRepository(db.localSchoolDao(), seeder)

    val schoolId = runBlocking {
      val seed = foundationRepo.ensureDemoSchoolSeeded()
      P22AcademicDemoSeeder(db.p22SeedDao()).ensureSeeded(seed.schoolId)
      P23AcademicRecordsDemoSeeder(db.p23SeedDao()).ensureSeeded(seed.schoolId)
      P24CalendarTasksDemoSeeder(db.p24SeedDao()).ensureSeeded(seed.schoolId)
      P25DemoSeeder(db.p25SeedDao()).ensureSeeded(seed.schoolId)
      P26DemoSeeder(db.p26SeedDao()).ensureSeeded(seed.schoolId)
      session.switchRole(role, seed.defaultPrincipalProfileId, seed.schoolId)
      seed.schoolId
    }

    return TestStack(
      db = db,
      schoolId = schoolId,
      seeder = seeder,
      session = session,
      foundationRepo = foundationRepo,
      schoolRepo = SchoolAdminRepository(db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao(), db.studentDao()),
      teacherRepo = TeacherManagementRepository(db.localSchoolDao(), db.schoolStructureDao(), db.teacherDao()),
      studentRepo = StudentManagementRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao()),
      attendanceRepo = AttendanceRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.attendanceDao()),
      gradesRepo = GradesExamsRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.gradesExamsDao()),
      calendarRepo = CalendarRepository(db.localSchoolDao(), db.schoolStructureDao(), db.calendarEventDao(), db.gradesExamsDao()),
      taskRepo = SchoolTaskRepository(db.localSchoolDao(), db.schoolTaskDao()),
      toolsRepo = EducationalToolsRepository(db.localSchoolDao(), db.schoolStructureDao(), db.studentDao(), db.educationalToolsDao()),
      officeRepo = DigitalOfficeRepository(db.localSchoolDao(), db.digitalOfficeDao()),
    )
  }

  private fun waitUntil(
    timeoutMs: Long = 8_000L,
    label: () -> String = { "A1DeletionSafetyTest condition" },
    predicate: () -> Boolean,
  ) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.mainClock.advanceTimeByFrame()
      composeRule.waitForIdle()
      if (predicate()) return
      Thread.sleep(20L)
    }
    org.robolectric.shadows.ShadowLooper.idleMainLooper()
    composeRule.waitForIdle()
    check(predicate()) { "Timed out waiting for: ${label()}" }
  }

  private fun principalId() = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID

  // 1. Opening screens never triggers any deletion.
  @Test
  fun `criterion_01_opening_screens_performs_no_deletion`() {
    val s = createFullStack(SchoolRole.PRINCIPAL)
    val initialEvents = runBlocking { s.db.calendarEventDao().observeEvents(s.schoolId).first().size }
    val initialTasks = runBlocking { s.db.schoolTaskDao().observeTasks(s.schoolId).first().size }
    val initialExams = runBlocking { s.db.gradesExamsDao().observeExams(s.schoolId).first().size }
    val initialDocs = runBlocking { s.db.digitalOfficeDao().observeDocuments(s.schoolId).first().size }

    val calVm = CalendarTasksViewModel(s.foundationRepo, s.schoolRepo, s.calendarRepo, s.taskRepo, s.session, todayIsoProvider = { "2026-12-21" })
    composeRule.setContent {
      InlineDialogTestHost {
        val state by calVm.uiState.collectAsStateWithLifecycle()
        CalendarTasksScreen(state = state, onBackClick = {}, viewModel = calVm)
      }
    }
    waitUntil { !calVm.uiState.value.isLoading && calVm.uiState.value.events.isNotEmpty() }

    runBlocking {
      assertEquals(initialEvents, s.db.calendarEventDao().observeEvents(s.schoolId).first().size)
      assertEquals(initialTasks, s.db.schoolTaskDao().observeTasks(s.schoolId).first().size)
      assertEquals(initialExams, s.db.gradesExamsDao().observeExams(s.schoolId).first().size)
      assertEquals(initialDocs, s.db.digitalOfficeDao().observeDocuments(s.schoolId).first().size)
    }
  }

  // 2. Cancelling confirmation leaves target record untouched.
  @Test
  fun `criterion_02_cancel_confirmation_keeps_record`() {
    val s = createFullStack(SchoolRole.PRINCIPAL)
    val vm = CalendarTasksViewModel(s.foundationRepo, s.schoolRepo, s.calendarRepo, s.taskRepo, s.session, todayIsoProvider = { "2026-12-21" })
    composeRule.setContent {
      InlineDialogTestHost {
        val state by vm.uiState.collectAsStateWithLifecycle()
        CalendarTasksScreen(state = state, onBackClick = {}, viewModel = vm)
      }
    }
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.events.any { it.id == "evt_demo_weekly_assembly" } }
    val weeklyTitle = vm.uiState.value.events.first { it.id == "evt_demo_weekly_assembly" }.title
    composeRule.runOnIdle { vm.updateEventSearch(weeklyTitle) }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("calendar_tasks_list").performScrollToNode(hasTestTag("delete_event_evt_demo_weekly_assembly"))
    composeRule.onAllNodesWithTag("delete_event_evt_demo_weekly_assembly").onFirst().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("calendar_delete_event_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("cancel_delete_event_button").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("calendar_delete_event_dialog").assertDoesNotExist()
    runBlocking {
      assertNotNull(s.db.calendarEventDao().getEventById(s.schoolId, "evt_demo_weekly_assembly"))
    }
  }

  // 3. Confirming deletion removes ONLY the target record.
  @Test
  fun `criterion_03_confirm_deletes_only_target_record`() = runBlocking {
    val s = createFullStack(SchoolRole.PRINCIPAL)
    val beforeEvents = s.db.calendarEventDao().observeEvents(s.schoolId).first().map { it.id }.toSet()
    assertTrue("evt_demo_parents_day" in beforeEvents)
    assertTrue("evt_demo_science_fair" in beforeEvents)

    val result = s.calendarRepo.deleteEvent(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "evt_demo_parents_day")
    assertTrue(result is LocalRepositoryResult.Success)

    val afterEvents = s.db.calendarEventDao().observeEvents(s.schoolId).first().map { it.id }.toSet()
    assertEquals(beforeEvents - "evt_demo_parents_day", afterEvents)
    assertNull(s.db.calendarEventDao().getEventById(s.schoolId, "evt_demo_parents_day"))
    assertNotNull(s.db.calendarEventDao().getEventById(s.schoolId, "evt_demo_science_fair"))

    // Deleting the same record a second time returns NotFound (row count == 0 check).
    val second = s.calendarRepo.deleteEvent(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "evt_demo_parents_day")
    assertTrue(second is LocalRepositoryResult.NotFound)
  }

  // 4. Rapid double-tap executes deletion once and button is disabled while deleting.
  @Test
  fun `criterion_04_rapid_tap_and_busy_state_prevent_double_delete`() {
    val confirmCalls = AtomicInteger(0)
    var isDeleting by mutableStateOf(false)
    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      InlineDialogTestHost {
        ConfirmDeleteDialog(
          title = "تأكيد الحذف",
          recordTypeLabel = "سجل",
          recordName = "سجل تجريبي",
          warningMessage = "لا يمكن التراجع عن هذا الإجراء.",
          isDeleting = isDeleting,
          errorMessage = null,
          onConfirm = {
            confirmCalls.incrementAndGet()
            isDeleting = true
          },
          onDismiss = {},
        )
      }
    }
    composeRule.mainClock.advanceTimeBy(100L)
    composeRule.onNodeWithTag("confirm_delete_button").performClick()
    composeRule.mainClock.advanceTimeBy(100L)
    composeRule.onNodeWithTag("confirm_delete_button").assertIsNotEnabled()
    composeRule.onNodeWithTag("cancel_delete_button").assertIsNotEnabled()
    composeRule.onNodeWithTag("confirm_delete_button_progress").assertIsDisplayed()
    assertEquals(1, confirmCalls.get())
  }

  // 5. Repository RBAC enforced (including removeAssignment now requiring ModuleAction.DELETE).
  @Test
  fun `criterion_05_repository_rbac_enforces_delete_including_removeAssignment`() = runBlocking {
    val s = createFullStack(SchoolRole.PRINCIPAL)
    val asg = s.db.teacherDao().observeAssignments(s.schoolId).first().first()

    for (role in SchoolRole.entries) {
      if (role == SchoolRole.PRINCIPAL) continue
      assertTrue(
        "removeAssignment must deny $role under ModuleAction.DELETE",
        s.teacherRepo.removeAssignment(s.schoolId, role, "actor_$role", asg.id) is LocalRepositoryResult.Denied,
      )
      assertTrue(
        "deleteDraftDocument must deny $role",
        s.officeRepo.deleteDraftDocument(s.schoolId, role, "actor_$role", "missing_doc") is LocalRepositoryResult.Denied,
      )
    }

    // PRINCIPAL still succeeds on removeAssignment.
    assertTrue(s.teacherRepo.removeAssignment(s.schoolId, SchoolRole.PRINCIPAL, principalId(), asg.id) is LocalRepositoryResult.Success)
    // Repeated delete returns NotFound (affected row count check).
    assertTrue(s.teacherRepo.removeAssignment(s.schoolId, SchoolRole.PRINCIPAL, principalId(), asg.id) is LocalRepositoryResult.NotFound)

    // EDUCATIONAL_TOOLS keeps PRINCIPAL and VICE_PRINCIPAL exception intact.
    assertTrue(s.toolsRepo.deleteLessonPlan(s.schoolId, SchoolRole.TEACHER, "p_t", "lp_demo_01") is LocalRepositoryResult.Denied)
    assertTrue(s.toolsRepo.deleteLessonPlan(s.schoolId, SchoolRole.VICE_PRINCIPAL, "p_vp", "missing_lp") is LocalRepositoryResult.NotFound)
    assertTrue(s.toolsRepo.deleteLessonPlan(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "lp_demo_01") is LocalRepositoryResult.Success)
  }

  // 6. Referential integrity (ForeignKey.RESTRICT + dependency checks) preserved.
  @Test
  fun `criterion_06_referential_integrity_blocks_deletes_with_dependencies`() = runBlocking {
    val s = createFullStack(SchoolRole.PRINCIPAL)
    assertTrue(s.schoolRepo.deleteGradeLevel(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "grade_demo_p1") is LocalRepositoryResult.ValidationError)
    assertTrue(s.schoolRepo.deleteSection(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "sec_demo_p1_a") is LocalRepositoryResult.ValidationError)
    assertTrue(s.schoolRepo.deleteSubject(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "subj_demo_math") is LocalRepositoryResult.ValidationError)
    assertTrue(s.teacherRepo.deleteTeacher(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "tchr_demo_01") is LocalRepositoryResult.ValidationError)
    assertTrue(s.gradesRepo.deleteExam(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "exam_demo_arab_review") is LocalRepositoryResult.ValidationError)
    assertTrue(s.studentRepo.deleteStudent(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "std_demo_01") is LocalRepositoryResult.ValidationError)
  }

  // 7 & 8. Dialog stays open with inline error on failure, and closes ONLY on confirmed success.
  @Test
  fun `criterion_07_and_08_dialog_stays_open_on_failure_and_closes_only_on_success`() {
    var open by mutableStateOf(true)
    var isDeleting by mutableStateOf(false)
    var errorMsg by mutableStateOf<String?>(null)
    var shouldFail = true
    var finishAsync: (() -> Unit)? = null

    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      InlineDialogTestHost {
        if (open) {
          ConfirmDeleteDialog(
            title = "تأكيد حذف السجل",
            recordTypeLabel = "امتحان",
            recordName = "امتحان اللغة العربية",
            warningMessage = "لا يمكن التراجع عن هذا الإجراء.",
            isDeleting = isDeleting,
            errorMessage = errorMsg,
            onDismiss = { if (!isDeleting) open = false },
            onConfirm = {
              errorMsg = null
              isDeleting = true
              finishAsync = {
                isDeleting = false
                if (shouldFail) {
                  errorMsg = "تعذّر الحذف لوجود درجات مرتبطة."
                } else {
                  open = false
                }
              }
            },
          )
        }
      }
    }

    // Attempt 1: Failure
    composeRule.mainClock.advanceTimeBy(100L)
    composeRule.onNodeWithTag("confirm_delete_button").performClick()
    composeRule.mainClock.advanceTimeBy(100L)
    assertTrue("Dialog must stay open while deleting", open)

    composeRule.runOnIdle { finishAsync?.invoke() }
    composeRule.mainClock.advanceTimeBy(100L)
    assertTrue("Dialog must stay open on failure", open)
    composeRule.onNodeWithTag("confirm_delete_error").assertIsDisplayed()
    composeRule.onNodeWithText("تعذّر الحذف لوجود درجات مرتبطة.").assertIsDisplayed()

    // Attempt 2: Success
    shouldFail = false
    composeRule.onNodeWithTag("confirm_delete_button").performClick()
    composeRule.mainClock.advanceTimeBy(100L)
    assertTrue("Dialog must stay open until success callback completes", open)

    composeRule.runOnIdle { finishAsync?.invoke() }
    composeRule.mainClock.advanceTimeBy(100L)
    assertFalse("Dialog must close on success", open)
  }

  // 9. Recurring calendar event displays entire-series warning.
  @Test
  fun `criterion_09_recurring_calendar_event_warns_entire_series`() {
    val s = createFullStack(SchoolRole.PRINCIPAL)
    val vm = CalendarTasksViewModel(s.foundationRepo, s.schoolRepo, s.calendarRepo, s.taskRepo, s.session, todayIsoProvider = { "2026-12-21" })
    composeRule.setContent {
      InlineDialogTestHost {
        val state by vm.uiState.collectAsStateWithLifecycle()
        CalendarTasksScreen(state = state, onBackClick = {}, viewModel = vm)
      }
    }
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.events.any { it.id == "evt_demo_weekly_assembly" } }
    val weeklyTitle = vm.uiState.value.events.first { it.id == "evt_demo_weekly_assembly" }.title
    composeRule.runOnIdle { vm.updateEventSearch(weeklyTitle) }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("calendar_tasks_list").performScrollToNode(hasTestTag("delete_event_evt_demo_weekly_assembly"))
    composeRule.onAllNodesWithTag("delete_event_evt_demo_weekly_assembly").onFirst().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("calendar_delete_event_dialog_warning").assertIsDisplayed()
    composeRule.onNodeWithTag("calendar_delete_event_dialog_warning").assertTextContains("السلسلة المتكررة بالكامل", substring = true)
    composeRule.onNodeWithTag("calendar_delete_event_dialog_warning").assertTextContains(RecurrenceRule.WEEKLY.labelAr, substring = true)
    composeRule.onNodeWithText("حذف السلسلة بالكامل").assertIsDisplayed()
  }

  // 10. Exam with recorded grades hides delete button and shows explicit reason notice.
  @Test
  fun `criterion_10_exam_with_grades_hides_delete_and_explains_why`() {
    val s = createFullStack(SchoolRole.PRINCIPAL)
    val vm = GradesExamsViewModel(s.gradesRepo, s.schoolRepo, s.studentRepo, s.session)
    composeRule.setContent {
      InlineDialogTestHost {
        val state by vm.uiState.collectAsStateWithLifecycle()
        GradesExamsScreen(state = state, onBackClick = {}, viewModel = vm)
      }
    }
    waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.exams.isNotEmpty() }

    val reviewExam = vm.uiState.value.exams.first { it.id == "exam_demo_arab_review" }
    assertTrue("Precondition: exam_demo_arab_review must have grades", reviewExam.gradedCount > 0)
    composeRule.onNodeWithTag("exam_delete_blocked_exam_demo_arab_review", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("delete_exam_exam_demo_arab_review", useUnmergedTree = true).assertDoesNotExist()
  }

  // 11. Digital Office draft delete warns about Workflow Logs and deletes atomically without touching other docs/logs.
  @Test
  fun `criterion_11_digital_office_draft_warns_workflow_logs_and_deletes_atomically`() {
    val s = createFullStack(SchoolRole.PRINCIPAL)
    val draftIdA: String
    val draftIdB: String
    val refA: String
    runBlocking {
      draftIdA = (s.officeRepo.createDocument(
        schoolId = s.schoolId,
        actorRole = SchoolRole.PRINCIPAL,
        actorProfileId = principalId(),
        academicYearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID,
        documentType = OfficeDocumentType.INCOMING,
        subject = "مسودة أ للحذف الآمن",
        body = "نص المسودة أ",
        counterparty = "قسم الإدارة",
        documentDateIso = "2026-12-21",
        dueDateIso = null,
        priority = OfficePriority.NORMAL,
        assignedProfileId = null,
        isConfidential = false,
      ) as LocalRepositoryResult.Success).data
      draftIdB = (s.officeRepo.createDocument(
        schoolId = s.schoolId,
        actorRole = SchoolRole.PRINCIPAL,
        actorProfileId = principalId(),
        academicYearId = IraqiDemoSchoolSeeder.DEMO_YEAR_ID,
        documentType = OfficeDocumentType.INCOMING,
        subject = "مسودة ب بمرفق",
        body = "نص المسودة ب",
        counterparty = "قسم المتابعة",
        documentDateIso = "2026-12-21",
        dueDateIso = null,
        priority = OfficePriority.NORMAL,
        assignedProfileId = null,
        isConfidential = false,
      ) as LocalRepositoryResult.Success).data
      // Add attachment metadata to draft B -> atomic check must block deletion.
      assertTrue(
        s.officeRepo.addAttachmentMetadata(
          s.schoolId, SchoolRole.PRINCIPAL, principalId(), draftIdB,
          "scan.pdf", "PDF", "local://scan.pdf", 120,
        ) is LocalRepositoryResult.Success,
      )
      refA = s.db.digitalOfficeDao().getDocumentById(s.schoolId, draftIdA)!!.referenceNumber
      assertTrue(s.db.digitalOfficeDao().listWorkflowLogsForDocument(s.schoolId, draftIdA).isNotEmpty())
    }

    // Verify atomic check blocks draft with attachments and non-draft seeded doc.
    runBlocking {
      assertTrue(s.officeRepo.deleteDraftDocument(s.schoolId, SchoolRole.PRINCIPAL, principalId(), draftIdB) is LocalRepositoryResult.ValidationError)
      assertTrue(s.officeRepo.deleteDraftDocument(s.schoolId, SchoolRole.PRINCIPAL, principalId(), "doc_demo_in_01") is LocalRepositoryResult.ValidationError)
    }

    // Verify UI dialog warns explicitly about Workflow Logs and no Undo.
    val vm = DigitalOfficeViewModel(s.foundationRepo, s.officeRepo, s.session, todayIsoProvider = { "2026-12-21" })
    composeRule.setContent {
      InlineDialogTestHost {
        val state by vm.uiState.collectAsStateWithLifecycle()
        DigitalOfficeScreen(state = state, onBackClick = {}, viewModel = vm)
      }
    }
    waitUntil {
      !vm.uiState.value.isLoading && vm.uiState.value.correspondenceDocs.any { it.id == draftIdA }
    }

    composeRule.onNodeWithTag("office_content_list")
      .performScrollToNode(hasTestTag("office_doc_card_$refA"))
    composeRule.onNodeWithTag("delete_draft_$refA").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("office_delete_dialog_warning").assertIsDisplayed()
    composeRule.onNodeWithTag("office_delete_dialog_warning").assertTextContains("سجلات متابعتها", substring = true)
    composeRule.onNodeWithTag("office_delete_dialog_warning").assertTextContains("لا يتوفر تراجع", substring = true)

    // Confirm delete -> removes draft A + its logs ONLY, leaves draft B + its logs intact.
    composeRule.onNodeWithTag("office_confirm_delete_button").performClick()
    waitUntil(
      label = { "draftA deleted (isSaving=${vm.uiState.value.isSaving}, banner=${vm.uiState.value.banner}, docExists=${runBlocking { s.db.digitalOfficeDao().getDocumentById(s.schoolId, draftIdA) != null }})" },
    ) {
      runBlocking { s.db.digitalOfficeDao().getDocumentById(s.schoolId, draftIdA) == null }
    }

    runBlocking {
      assertEquals(0, s.db.digitalOfficeDao().listWorkflowLogsForDocument(s.schoolId, draftIdA).size)
      assertNotNull(s.db.digitalOfficeDao().getDocumentById(s.schoolId, draftIdB))
      assertTrue(s.db.digitalOfficeDao().listWorkflowLogsForDocument(s.schoolId, draftIdB).isNotEmpty())
      assertEquals(OfficeDocumentStatus.DRAFT.name, s.db.digitalOfficeDao().getDocumentById(s.schoolId, draftIdB)!!.status)
    }
  }

  // 12. No unintended permission policy changes (LocalPermissionPolicy intact).
  @Test
  fun `criterion_12_permission_policy_remains_unchanged`() {
    for (module in SchoolModule.entries) {
      val allowedDeleters = SchoolRole.entries.filter { LocalPermissionPolicy.isAllowed(it, module, ModuleAction.DELETE) }.toSet()
      if (module == SchoolModule.EDUCATIONAL_TOOLS) {
        assertEquals(setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL), allowedDeleters)
      } else {
        assertEquals("Only PRINCIPAL may DELETE in $module", setOf(SchoolRole.PRINCIPAL), allowedDeleters)
      }
    }
    // Financial isolation untouched.
    val financeViewers = SchoolRole.entries.filter { LocalPermissionPolicy.isAllowed(it, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.VIEW) }.toSet()
    assertEquals(setOf(SchoolRole.PRINCIPAL, SchoolRole.ACCOUNTANT), financeViewers)
  }
}
