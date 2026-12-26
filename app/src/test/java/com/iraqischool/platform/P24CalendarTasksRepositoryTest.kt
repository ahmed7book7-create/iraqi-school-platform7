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
import com.iraqischool.platform.local.data.repository.CalendarEventInput
import com.iraqischool.platform.local.data.repository.CalendarRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.SchoolTaskInput
import com.iraqischool.platform.local.data.repository.SchoolTaskRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.CalendarEventStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.model.TaskSummaryStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P24CalendarTasksRepositoryTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val openedDbs = mutableListOf<LocalSchoolDatabase>()
  private var draftDb: DraftDatabase? = null
  private var storeScope: CoroutineScope? = null

  private val fixedNowEpochMs = 1797840000000L // ~2026-12-21
  private val fixedTodayIso = "2026-12-21"

  @After
  fun tearDown() {
    openedDbs.forEach { if (it.isOpen) it.close() }
    openedDbs.clear()
    draftDb?.close()
    storeScope?.cancel()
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

  private data class TestStack(
    val db: LocalSchoolDatabase,
    val schoolId: String,
    val yearId: String,
    val calendarRepo: CalendarRepository,
    val taskRepo: SchoolTaskRepository,
    val gradesRepo: GradesExamsRepository,
    val p24Seeder: P24CalendarTasksDemoSeeder,
    val profileByRole: Map<SchoolRole, String>,
  )

  private suspend fun createSeededStack(dbName: String = "p24_${System.nanoTime()}.db"): TestStack {
    val db = openDiskDb(dbName)
    val seed = IraqiDemoSchoolSeeder(db.localSchoolDao(), { fixedNowEpochMs }).ensureSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao(), { fixedNowEpochMs }).ensureSeeded(seed.schoolId)
    P23AcademicRecordsDemoSeeder(db.p23SeedDao(), { fixedNowEpochMs }).ensureSeeded(seed.schoolId)
    val p24Seeder = P24CalendarTasksDemoSeeder(db.p24SeedDao(), { fixedNowEpochMs })
    p24Seeder.ensureSeeded(seed.schoolId)
    P32TeacherLinksDemoSeeder(db, { fixedNowEpochMs }).ensureSeeded(seed.schoolId)
    val profiles = db.localSchoolDao().observeStaffProfiles(seed.schoolId).first()
      .associate { SchoolRole.valueOf(it.roleName) to it.id }
      .toMutableMap()
      .apply { this[SchoolRole.TEACHER] = P32TeacherLinksDemoSeeder.TEACHER_1_PROFILE_ID }
    val scopeResolver = TeacherScopeResolver(db.localSchoolDao(), db.teacherDao())
    val calRepo = CalendarRepository(
      schoolDao = db.localSchoolDao(),
      structureDao = db.schoolStructureDao(),
      calendarDao = db.calendarEventDao(),
      gradesDao = db.gradesExamsDao(),
      teacherScopeResolver = scopeResolver,
      nowEpochMsProvider = { fixedNowEpochMs },
    )
    val taskRepo = SchoolTaskRepository(
      schoolDao = db.localSchoolDao(),
      taskDao = db.schoolTaskDao(),
      teacherScopeResolver = scopeResolver,
      nowEpochMsProvider = { fixedNowEpochMs },
    )
    val gradesRepo = GradesExamsRepository(
      schoolDao = db.localSchoolDao(),
      structureDao = db.schoolStructureDao(),
      studentDao = db.studentDao(),
      gradesDao = db.gradesExamsDao(),
      teacherScopeResolver = scopeResolver,
      nowEpochMsProvider = { fixedNowEpochMs },
    )
    return TestStack(db, seed.schoolId, IraqiDemoSchoolSeeder.DEMO_YEAR_ID, calRepo, taskRepo, gradesRepo, p24Seeder, profiles)
  }

  @Test
  fun `event CRUD validates dates, times, academic relations, recurrence expansion, and archiving`() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)

    // Invalid date range: end before start
    assertTrue(
      s.calendarRepo.createEvent(
        s.schoolId, SchoolRole.PRINCIPAL, principalId,
        CalendarEventInput(s.yearId, title = "حدث خاطئ", eventType = CalendarEventType.SCHOOL_EVENT, startDateIso = "2026-12-25", endDateIso = "2026-12-20"),
      ) is LocalRepositoryResult.ValidationError,
    )
    // Invalid time range same day
    assertTrue(
      s.calendarRepo.createEvent(
        s.schoolId, SchoolRole.PRINCIPAL, principalId,
        CalendarEventInput(
          s.yearId, title = "وقت غير منطقي", eventType = CalendarEventType.MEETING,
          startDateIso = "2026-12-25", endDateIso = "2026-12-25",
          startTimeHm = "11:00", endTimeHm = "10:00", isAllDay = false,
        ),
      ) is LocalRepositoryResult.ValidationError,
    )
    // Invalid recurrence end before start
    assertTrue(
      s.calendarRepo.createEvent(
        s.schoolId, SchoolRole.PRINCIPAL, principalId,
        CalendarEventInput(
          s.yearId, title = "تكرار غير منطقي", eventType = CalendarEventType.MEETING,
          startDateIso = "2026-12-25", endDateIso = "2026-12-25",
          recurrenceRule = RecurrenceRule.WEEKLY, recurrenceEndDateIso = "2026-12-20",
        ),
      ) is LocalRepositoryResult.ValidationError,
    )
    // Mismatched grade and section rejected
    assertTrue(
      s.calendarRepo.createEvent(
        s.schoolId, SchoolRole.PRINCIPAL, principalId,
        CalendarEventInput(
          s.yearId, gradeLevelId = "grade_demo_p1", sectionId = "sec_demo_i1_a",
          title = "تعارض شعبة وصف", eventType = CalendarEventType.ACTIVITY,
          startDateIso = "2026-12-25", endDateIso = "2026-12-25",
        ),
      ) is LocalRepositoryResult.ValidationError,
    )

    // Valid weekly recurring event
    val eventId = (s.calendarRepo.createEvent(
      s.schoolId, SchoolRole.PRINCIPAL, principalId,
      CalendarEventInput(
        academicYearId = s.yearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        title = "حلقة تقوية أسبوعية",
        eventType = CalendarEventType.ACTIVITY,
        location = "قاعة 3",
        startDateIso = "2026-12-01",
        endDateIso = "2026-12-01",
        startTimeHm = "10:00",
        endTimeHm = "11:30",
        isAllDay = false,
        recurrenceRule = RecurrenceRule.WEEKLY,
        recurrenceEndDateIso = "2026-12-29",
        reminderMinutesBefore = 30,
      ),
    ) as LocalRepositoryResult.Success).data

    val events = (s.calendarRepo.observeEvents(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val created = events.first { it.id == eventId }
    val occurrences = CalendarDateUtils.expandEventOccurrences(created, "2026-12-01", "2026-12-31")
    assertEquals(5, occurrences.size) // Dec 1, 8, 15, 22, 29

    // Update, Archive, Restore, Delete
    assertTrue(
      s.calendarRepo.updateEvent(
        s.schoolId, SchoolRole.PRINCIPAL, principalId, eventId,
        CalendarEventInput(
          academicYearId = s.yearId, title = "حلقة تقوية محدثة",
          eventType = CalendarEventType.ACTIVITY, startDateIso = "2026-12-01", endDateIso = "2026-12-01",
          isAllDay = true, recurrenceRule = RecurrenceRule.DAILY, recurrenceEndDateIso = "2026-12-03",
        ),
      ) is LocalRepositoryResult.Success,
    )
    assertTrue(s.calendarRepo.setEventArchived(s.schoolId, SchoolRole.PRINCIPAL, principalId, eventId, true) is LocalRepositoryResult.Success)
    val archived = (s.calendarRepo.observeEvents(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data.first { it.id == eventId }
    assertEquals(CalendarEventStatus.ARCHIVED, archived.status)
    assertTrue(s.calendarRepo.deleteEvent(s.schoolId, SchoolRole.PRINCIPAL, principalId, eventId) is LocalRepositoryResult.Success)
  }

  @Test
  fun `task CRUD enforces due date rules, computes overdue and stats, logs status changes, and manages local reminders`() = runBlocking {
    val s = createSeededStack()
    val principalId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val teacherId = s.profileByRole.getValue(SchoolRole.TEACHER)

    // Invalid: due date before created date
    assertTrue(
      s.taskRepo.createTask(
        s.schoolId, SchoolRole.PRINCIPAL, principalId,
        SchoolTaskInput(
          academicYearId = s.yearId,
          title = "مهمة بتاريخ عكسي",
          assigneeProfileId = teacherId,
          createdDateIso = "2026-12-20",
          dueDateIso = "2026-12-15",
        ),
      ) is LocalRepositoryResult.ValidationError,
    )

    // Valid overdue task
    val taskId = (s.taskRepo.createTask(
      s.schoolId, SchoolRole.PRINCIPAL, principalId,
      SchoolTaskInput(
        academicYearId = s.yearId,
        title = "تسليم تقرير مختبر العلوم",
        assigneeProfileId = teacherId,
        createdDateIso = "2026-12-10",
        dueDateIso = "2026-12-18",
        dueTimeHm = "12:00",
        priority = TaskPriority.URGENT,
        status = TaskStatus.NEW,
        reminderMinutesBefore = 60,
      ),
    ) as LocalRepositoryResult.Success).data

    val tasksBefore = (s.taskRepo.observeTasks(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val created = tasksBefore.first { it.id == taskId }
    assertTrue(created.isOverdue(fixedTodayIso))

    val statsBefore = TaskSummaryStats.compute(tasksBefore, fixedTodayIso)
    assertEquals(2, statsBefore.overdueCount) // seeded overdue + this one

    // Local reminders include overdue task
    val events = (s.calendarRepo.observeEvents(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val remindersBefore = CalendarDateUtils.computeLocalReminders(events, tasksBefore, fixedTodayIso)
    assertTrue(remindersBefore.any { it.sourceId == taskId })

    // Transition NEW -> IN_PROGRESS -> COMPLETED clears overdue & reminder & logs audit
    assertTrue(s.taskRepo.updateTaskStatus(s.schoolId, SchoolRole.TEACHER, teacherId, taskId, TaskStatus.IN_PROGRESS) is LocalRepositoryResult.Success)
    assertTrue(s.taskRepo.updateTaskStatus(s.schoolId, SchoolRole.TEACHER, teacherId, taskId, TaskStatus.COMPLETED) is LocalRepositoryResult.Success)

    val tasksAfter = (s.taskRepo.observeTasks(s.schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val done = tasksAfter.first { it.id == taskId }
    assertFalse(done.isOverdue(fixedTodayIso))
    assertTrue(done.completedAtEpochMs != null)
    val remindersAfter = CalendarDateUtils.computeLocalReminders(events, tasksAfter, fixedTodayIso)
    assertFalse(remindersAfter.any { it.sourceId == taskId })

    val auditLogs = s.db.localSchoolDao().observeRecentAuditLogs(s.schoolId, 50).first()
    assertTrue(auditLogs.any { it.action == "TASK_STATUS_CHANGE" && it.summaryAr.contains("مكتملة") })
  }

  @Test
  fun `differentiated six-role RBAC enforces calendar, task assignment, status updates, and hides linked exams from unauthorized roles`() = runBlocking {
    val s = createSeededStack()
    val pId = s.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val vpId = s.profileByRole.getValue(SchoolRole.VICE_PRINCIPAL)
    val tId = s.profileByRole.getValue(SchoolRole.TEACHER)
    val aId = s.profileByRole.getValue(SchoolRole.ADMIN_STAFF)
    val accId = s.profileByRole.getValue(SchoolRole.ACCOUNTANT)
    val techId = s.profileByRole.getValue(SchoolRole.TECH_ADMIN)

    // Linked exams visible ONLY to PRINCIPAL, VICE_PRINCIPAL, TEACHER
    assertTrue(s.calendarRepo.observeLinkedExams(s.schoolId, SchoolRole.PRINCIPAL, pId).first().isNotEmpty())
    assertTrue(s.calendarRepo.observeLinkedExams(s.schoolId, SchoolRole.VICE_PRINCIPAL, vpId).first().isNotEmpty())
    assertTrue(s.calendarRepo.observeLinkedExams(s.schoolId, SchoolRole.TEACHER, tId).first().isNotEmpty())
    assertTrue(s.calendarRepo.observeLinkedExams(s.schoolId, SchoolRole.ADMIN_STAFF, aId).first().isEmpty())
    assertTrue(s.calendarRepo.observeLinkedExams(s.schoolId, SchoolRole.ACCOUNTANT, accId).first().isEmpty())
    assertTrue(s.calendarRepo.observeLinkedExams(s.schoolId, SchoolRole.TECH_ADMIN, techId).first().isEmpty())

    // ACCOUNTANT cannot create events or tasks, CAN advance status of own assigned task
    assertTrue(
      s.calendarRepo.createEvent(
        s.schoolId, SchoolRole.ACCOUNTANT, accId,
        CalendarEventInput(s.yearId, title = "محاولة محاسب", eventType = CalendarEventType.SCHOOL_EVENT, startDateIso = "2026-12-25", endDateIso = "2026-12-25"),
      ) is LocalRepositoryResult.Denied,
    )
    assertTrue(
      s.taskRepo.createTask(
        s.schoolId, SchoolRole.ACCOUNTANT, accId,
        SchoolTaskInput(s.yearId, title = "مهمة محاسب", assigneeProfileId = accId, dueDateIso = "2026-12-25"),
      ) is LocalRepositoryResult.Denied,
    )
    assertTrue(
      s.taskRepo.updateTaskStatus(s.schoolId, SchoolRole.ACCOUNTANT, accId, "task_demo_accountant_report", TaskStatus.IN_PROGRESS) is LocalRepositoryResult.Success,
    )

    // TEACHER cannot create official HOLIDAY or assign task to PRINCIPAL, CAN create ACTIVITY & own task
    assertTrue(
      s.calendarRepo.createEvent(
        s.schoolId, SchoolRole.TEACHER, tId,
        CalendarEventInput(s.yearId, title = "عطلة غير مخولة", eventType = CalendarEventType.HOLIDAY, startDateIso = "2026-12-25", endDateIso = "2026-12-25"),
      ) is LocalRepositoryResult.Denied,
    )
    assertTrue(
      s.calendarRepo.createEvent(
        s.schoolId, SchoolRole.TEACHER, tId,
        CalendarEventInput(s.yearId, title = "نشاط صفي", eventType = CalendarEventType.ACTIVITY, startDateIso = "2026-12-25", endDateIso = "2026-12-25"),
      ) is LocalRepositoryResult.Success,
    )
    assertTrue(
      s.taskRepo.createTask(
        s.schoolId, SchoolRole.TEACHER, tId,
        SchoolTaskInput(s.yearId, title = "إسناد للمدير", assigneeProfileId = pId, dueDateIso = "2026-12-25"),
      ) is LocalRepositoryResult.Denied,
    )
    assertTrue(
      s.taskRepo.createTask(
        s.schoolId, SchoolRole.TEACHER, tId,
        SchoolTaskInput(s.yearId, title = "مهمة ذاتية للمعلم", assigneeProfileId = tId, dueDateIso = "2026-12-25"),
      ) is LocalRepositoryResult.Success,
    )

    // ADMIN_STAFF can assign to TEACHER but NOT to PRINCIPAL/VICE_PRINCIPAL, cannot delete
    assertTrue(
      s.taskRepo.createTask(
        s.schoolId, SchoolRole.ADMIN_STAFF, aId,
        SchoolTaskInput(s.yearId, title = "مهمة إدارية للمعلم", assigneeProfileId = tId, dueDateIso = "2026-12-25"),
      ) is LocalRepositoryResult.Success,
    )
    assertTrue(
      s.taskRepo.createTask(
        s.schoolId, SchoolRole.ADMIN_STAFF, aId,
        SchoolTaskInput(s.yearId, title = "مهمة مرفوضة للمعاون", assigneeProfileId = vpId, dueDateIso = "2026-12-25"),
      ) is LocalRepositoryResult.Denied,
    )
    assertTrue(s.calendarRepo.deleteEvent(s.schoolId, SchoolRole.VICE_PRINCIPAL, vpId, "evt_demo_parents_day") is LocalRepositoryResult.Denied)
    assertTrue(s.taskRepo.deleteTask(s.schoolId, SchoolRole.TECH_ADMIN, techId, "task_demo_tech_backup") is LocalRepositoryResult.Denied)

    // TECH_ADMIN only sees own tasks, NOT accountant/principal tasks
    val techTasks = (s.taskRepo.observeTasks(s.schoolId, SchoolRole.TECH_ADMIN, techId).first() as LocalRepositoryResult.Success).data
    assertTrue(techTasks.all { it.assigneeProfileId == techId || it.createdByProfileId == techId })
  }

  @Test
  fun `Section 5 exams appear live in calendar without duplicating rows in local_calendar_events`() = runBlocking {
    val s = createSeededStack()
    val eventsCountBefore = s.db.calendarEventDao().countEvents(s.schoolId)

    val newExamId = (s.gradesRepo.createExam(
      s.schoolId, SchoolRole.PRINCIPAL, s.profileByRole.getValue(SchoolRole.PRINCIPAL),
      "sec_demo_i1_a", "subj_demo_math", "اختبار تقويم متكامل", ExamType.MONTHLY, "2026-12-30", 100.0, 50.0,
    ) as LocalRepositoryResult.Success).data

    val eventsCountAfter = s.db.calendarEventDao().countEvents(s.schoolId)
    assertEquals("Linked exam must NOT duplicate rows into local_calendar_events", eventsCountBefore, eventsCountAfter)

    val linkedExams = s.calendarRepo.observeLinkedExams(s.schoolId, SchoolRole.PRINCIPAL).first()
    assertTrue(linkedExams.any { it.examId == newExamId && it.displayDateIso == "2026-12-30" })
  }

  @Test
  fun `P24 seeder is idempotent, data persists across reopen, and DraftDatabase purge never affects it`() = runBlocking {
    val dbName = "p24_persist_${System.nanoTime()}.db"
    val s1 = createSeededStack(dbName)

    assertFalse(s1.p24Seeder.ensureSeeded(s1.schoolId))
    val concurrent = (1..5).map { async(Dispatchers.Default) { s1.p24Seeder.ensureSeeded(s1.schoolId) } }.awaitAll()
    assertTrue(concurrent.none { it })

    val pId = s1.profileByRole.getValue(SchoolRole.PRINCIPAL)
    val evtId = (s1.calendarRepo.createEvent(
      s1.schoolId, SchoolRole.PRINCIPAL, pId,
      CalendarEventInput(s1.yearId, title = "حدث دائم", eventType = CalendarEventType.SCHOOL_EVENT, startDateIso = "2026-12-29", endDateIso = "2026-12-29"),
    ) as LocalRepositoryResult.Success).data
    s1.db.close()

    val context = ApplicationProvider.getApplicationContext<Context>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { storeScope = it }
    val sessionStore = createTempSessionStore(tempFolder.root, scope)
    sessionStore.setSharedDeviceMode(false)
    val dDb = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java).allowMainThreadQueries().build().also { draftDb = it }
    val draftRepo = DraftRepository(dDb.draftDao(), TestAesGcmDraftCipher(), sessionStore)
    draftRepo.createDraft("uid_1", s1.schoolId, s1.yearId, DraftEntityType.TASK_DRAFT, "{}")
    draftRepo.purgeAllDrafts()

    val db2 = openDiskDb(dbName)
    assertFalse(P24CalendarTasksDemoSeeder(db2.p24SeedDao()).ensureSeeded(s1.schoolId))
    assertEquals(7, db2.calendarEventDao().countEvents(s1.schoolId))
    assertEquals(6, db2.schoolTaskDao().countTasks(s1.schoolId))
    assertEquals("حدث دائم", db2.calendarEventDao().getEventById(s1.schoolId, evtId)?.title)
  }
}
