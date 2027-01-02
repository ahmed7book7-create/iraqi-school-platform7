package com.iraqischool.platform.local.data.seed

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalCalendarEventEntity
import com.iraqischool.platform.local.data.db.LocalSchoolTaskEntity
import com.iraqischool.platform.local.data.db.LocalSeedMetadataEntity
import com.iraqischool.platform.local.data.db.P24SeedDao
import com.iraqischool.platform.local.model.CalendarEventStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Idempotent P2.4 demo seeder populating realistic Iraqi school calendar events
 * (holidays, school events, recurring meetings, activities, academic leave, archived)
 * and operational tasks assigned across the 6 local roles (including an overdue task
 * and active local reminders).
 */
class P24CalendarTasksDemoSeeder(
  private val seedDao: P24SeedDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  private val mutex = Mutex()

  suspend fun ensureSeeded(schoolId: String): Boolean = mutex.withLock {
    val yearId = seedDao.findCurrentAcademicYearId(schoolId) ?: return@withLock false
    val profiles = seedDao.listActiveStaffProfiles(schoolId)
    if (profiles.isEmpty()) return@withLock false

    fun profileFor(role: SchoolRole) =
      profiles.firstOrNull { it.roleName == role.name } ?: profiles.first()

    val principal = profileFor(SchoolRole.PRINCIPAL)
    val vicePrincipal = profileFor(SchoolRole.VICE_PRINCIPAL)
    val teacher = profileFor(SchoolRole.TEACHER)
    val adminStaff = profileFor(SchoolRole.ADMIN_STAFF)
    val accountant = profileFor(SchoolRole.ACCOUNTANT)
    val techAdmin = profileFor(SchoolRole.TECH_ADMIN)

    val now = nowEpochMsProvider()
    val today = DemoSeedDates.todayIso(now)
    val yearWindow = DemoSeedDates.currentIraqiAcademicYear(today)

    val holidayDateIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, 1), yearWindow.startDateIso, yearWindow.endDateIso)
    val assemblyStartIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, -7), yearWindow.startDateIso, yearWindow.endDateIso)
    val assemblyRecurrenceEndIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, 120), assemblyStartIso, yearWindow.endDateIso)
    val parentsDayIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, 2), yearWindow.startDateIso, yearWindow.endDateIso)
    val scienceFairStartIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, 5), yearWindow.startDateIso, yearWindow.endDateIso)
    val scienceFairEndIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, 6), scienceFairStartIso, yearWindow.endDateIso)
    val breakStartIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, 21), yearWindow.startDateIso, yearWindow.endDateIso)
    val breakEndIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, 32), breakStartIso, yearWindow.endDateIso)

    val events = listOf(
      LocalCalendarEventEntity(
        id = "evt_demo_holiday_newyear",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = null,
        sectionId = null,
        title = "عطلة مدرسية تجريبية",
        description = "عطلة تجريبية محلية للعرض الترويجي ضمن العام الدراسي الحالي (ليست تاريخ عطلة رسمية).",
        eventType = CalendarEventType.HOLIDAY.name,
        location = "عموم المدرسة",
        startDateIso = holidayDateIso,
        endDateIso = holidayDateIso,
        startTimeHm = null,
        endTimeHm = null,
        isAllDay = true,
        recurrenceRule = RecurrenceRule.NONE.name,
        recurrenceEndDateIso = null,
        status = CalendarEventStatus.ACTIVE.name,
        reminderMinutesBefore = 1440,
        reminderDismissed = false,
        createdByProfileId = principal.id,
        createdByRole = principal.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalCalendarEventEntity(
        id = "evt_demo_weekly_assembly",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = null,
        sectionId = null,
        title = "الاجتماع الأسبوعي للهيئة الإدارية",
        description = "متابعة الحضور الأسبوعي وسير الخطة الدراسية وتوزيع المهام.",
        eventType = CalendarEventType.MEETING.name,
        location = "قاعة الإدارة",
        startDateIso = assemblyStartIso,
        endDateIso = assemblyStartIso,
        startTimeHm = "09:00",
        endTimeHm = "10:00",
        isAllDay = false,
        recurrenceRule = RecurrenceRule.WEEKLY.name,
        recurrenceEndDateIso = assemblyRecurrenceEndIso,
        status = CalendarEventStatus.ACTIVE.name,
        reminderMinutesBefore = 30,
        reminderDismissed = false,
        createdByProfileId = principal.id,
        createdByRole = principal.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalCalendarEventEntity(
        id = "evt_demo_parents_day",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        title = "لقاء أولياء أمور الأول المتوسط",
        description = "استعراض نتائج الشهر الأول ومتابعة مواظبة الطلبة.",
        eventType = CalendarEventType.SCHOOL_EVENT.name,
        location = "القاعة متعددة الأغراض",
        startDateIso = parentsDayIso,
        endDateIso = parentsDayIso,
        startTimeHm = "11:00",
        endTimeHm = "13:00",
        isAllDay = false,
        recurrenceRule = RecurrenceRule.NONE.name,
        recurrenceEndDateIso = null,
        status = CalendarEventStatus.ACTIVE.name,
        reminderMinutesBefore = 60,
        reminderDismissed = false,
        createdByProfileId = vicePrincipal.id,
        createdByRole = vicePrincipal.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalCalendarEventEntity(
        id = "evt_demo_science_fair",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = "grade_demo_p6",
        sectionId = null,
        title = "معرض الأنشطة العلمية والبيئية",
        description = "عرض مشاريع طلاب السادس الابتدائي وإبداعاتهم العملية (بتنسيق مشترك مع لجنة الأنشطة المدرسية).",
        eventType = CalendarEventType.ACTIVITY.name,
        location = "ساحة المدرسة",
        startDateIso = scienceFairStartIso,
        endDateIso = scienceFairEndIso,
        startTimeHm = "08:30",
        endTimeHm = "12:30",
        isAllDay = false,
        recurrenceRule = RecurrenceRule.NONE.name,
        recurrenceEndDateIso = null,
        status = CalendarEventStatus.ACTIVE.name,
        reminderMinutesBefore = 1440,
        reminderDismissed = false,
        createdByProfileId = teacher.id,
        createdByRole = teacher.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalCalendarEventEntity(
        id = "evt_demo_spring_leave",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = null,
        sectionId = null,
        title = "استراحة فصلية تجريبية",
        description = "فترة استراحة تجريبية محلية للعرض الترويجي بين الفترتين الدراسيتين (ليست موعد عطلة رسمية).",
        eventType = CalendarEventType.ACADEMIC_LEAVE.name,
        location = "عموم المدرسة",
        startDateIso = breakStartIso,
        endDateIso = breakEndIso,
        startTimeHm = null,
        endTimeHm = null,
        isAllDay = true,
        recurrenceRule = RecurrenceRule.NONE.name,
        recurrenceEndDateIso = null,
        status = CalendarEventStatus.ACTIVE.name,
        reminderMinutesBefore = null,
        reminderDismissed = false,
        createdByProfileId = principal.id,
        createdByRole = principal.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalCalendarEventEntity(
        id = "evt_demo_archived_opening",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = null,
        sectionId = null,
        title = "حفل انطلاق العام الدراسي",
        description = "حدث مؤرشف من بداية الفصل الأول.",
        eventType = CalendarEventType.SCHOOL_EVENT.name,
        location = "الساحة الرئيسية",
        startDateIso = yearWindow.startDateIso,
        endDateIso = yearWindow.startDateIso,
        startTimeHm = "08:00",
        endTimeHm = "09:30",
        isAllDay = false,
        recurrenceRule = RecurrenceRule.NONE.name,
        recurrenceEndDateIso = null,
        status = CalendarEventStatus.ARCHIVED.name,
        reminderMinutesBefore = null,
        reminderDismissed = false,
        createdByProfileId = adminStaff.id,
        createdByRole = adminStaff.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )

    val tasks = listOf(
      LocalSchoolTaskEntity(
        id = "task_demo_overdue_audit",
        schoolId = schoolId,
        academicYearId = yearId,
        title = "مطابقة سجلات غياب الأسبوع الماضي",
        description = "مراجعة أعذار الطلبة الغائبين وتحديث الملاحظات الإدارية.",
        assigneeProfileId = adminStaff.id,
        assigneeRole = adminStaff.roleName,
        createdDateIso = DemoSeedDates.offset(today, -12),
        dueDateIso = DemoSeedDates.offset(today, -3),
        dueTimeHm = "13:00",
        priority = TaskPriority.URGENT.name,
        status = TaskStatus.IN_PROGRESS.name,
        reminderMinutesBefore = 60,
        reminderDismissed = false,
        isArchived = false,
        completedAtEpochMs = null,
        createdByProfileId = principal.id,
        createdByRole = principal.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalSchoolTaskEntity(
        id = "task_demo_vp_review_exams",
        schoolId = schoolId,
        academicYearId = yearId,
        title = "تدقيق جداول امتحانات نصف السنة",
        description = "التأكد من عدم تعارض القاعات والمواد قبل الإعلان الرسمي.",
        assigneeProfileId = vicePrincipal.id,
        assigneeRole = vicePrincipal.roleName,
        createdDateIso = DemoSeedDates.offset(today, -3),
        dueDateIso = DemoSeedDates.offset(today, 2),
        dueTimeHm = "12:00",
        priority = TaskPriority.HIGH.name,
        status = TaskStatus.NEW.name,
        reminderMinutesBefore = 60,
        reminderDismissed = false,
        isArchived = false,
        completedAtEpochMs = null,
        createdByProfileId = principal.id,
        createdByRole = principal.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalSchoolTaskEntity(
        id = "task_demo_teacher_quiz",
        schoolId = schoolId,
        academicYearId = yearId,
        title = "إعداد أسئلة اختبار الرياضيات اليومي",
        description = "تجهيز نسختين للاختبار اليومي للصف الأول المتوسط.",
        assigneeProfileId = teacher.id,
        assigneeRole = teacher.roleName,
        createdDateIso = DemoSeedDates.offset(today, -2),
        dueDateIso = DemoSeedDates.offset(today, 4),
        dueTimeHm = "08:00",
        priority = TaskPriority.MEDIUM.name,
        status = TaskStatus.IN_PROGRESS.name,
        reminderMinutesBefore = 1440,
        reminderDismissed = false,
        isArchived = false,
        completedAtEpochMs = null,
        createdByProfileId = vicePrincipal.id,
        createdByRole = vicePrincipal.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalSchoolTaskEntity(
        id = "task_demo_accountant_report",
        schoolId = schoolId,
        academicYearId = yearId,
        title = "إرسال ملخص الالتزامات الفصلية للمدير",
        description = "مهمة تنسيقية عامة دون تضمين أرقام مالية في التقويم.",
        assigneeProfileId = accountant.id,
        assigneeRole = accountant.roleName,
        createdDateIso = DemoSeedDates.offset(today, -3),
        dueDateIso = DemoSeedDates.offset(today, 6),
        dueTimeHm = "11:00",
        priority = TaskPriority.HIGH.name,
        status = TaskStatus.NEW.name,
        reminderMinutesBefore = 1440,
        reminderDismissed = false,
        isArchived = false,
        completedAtEpochMs = null,
        createdByProfileId = principal.id,
        createdByRole = principal.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalSchoolTaskEntity(
        id = "task_demo_tech_backup",
        schoolId = schoolId,
        academicYearId = yearId,
        title = "فحص النسخة الاحتياطية المحلية للنظام",
        description = "التأكد من سلامة ملفات قاعدة البيانات وتصدير المخطط.",
        assigneeProfileId = techAdmin.id,
        assigneeRole = techAdmin.roleName,
        createdDateIso = DemoSeedDates.offset(today, -6),
        dueDateIso = DemoSeedDates.offset(today, -2),
        dueTimeHm = "14:00",
        priority = TaskPriority.MEDIUM.name,
        status = TaskStatus.COMPLETED.name,
        reminderMinutesBefore = null,
        reminderDismissed = false,
        isArchived = false,
        completedAtEpochMs = now,
        createdByProfileId = techAdmin.id,
        createdByRole = techAdmin.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalSchoolTaskEntity(
        id = "task_demo_cancelled_trip",
        schoolId = schoolId,
        academicYearId = yearId,
        title = "تنظيم سفرة علمية مؤجلة",
        description = "أُلغيت المهمة لحين تحسّن الأحوال الجوية في الفصل الثاني.",
        assigneeProfileId = adminStaff.id,
        assigneeRole = adminStaff.roleName,
        createdDateIso = DemoSeedDates.offset(today, -18),
        dueDateIso = DemoSeedDates.offset(today, -4),
        dueTimeHm = null,
        priority = TaskPriority.LOW.name,
        status = TaskStatus.CANCELLED.name,
        reminderMinutesBefore = null,
        reminderDismissed = false,
        isArchived = false,
        completedAtEpochMs = null,
        createdByProfileId = principal.id,
        createdByRole = principal.roleName,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )

    val seedMeta = LocalSeedMetadataEntity(
      seedKey = SEED_KEY_P24_V1,
      schoolId = schoolId,
      seedRevision = SEED_REVISION,
      seededAtEpochMs = now,
    )
    val audit = LocalAuditLogEntity(
      id = "audit_seed_p24_v1",
      schoolId = schoolId,
      actorProfileId = principal.id,
      actorRole = principal.roleName,
      module = "P24_FOUNDATION",
      action = "SEED_CALENDAR_AND_TASKS",
      allowed = true,
      summaryAr = "تمت تهيئة بيانات التقويم والمهام التجريبية لمرة واحدة: 6 أحداث مدرسية (بينها متكرر ومؤرشف وعطلة) و6 مهام موزّعة على الأدوار الستة.",
      createdAtEpochMs = now,
    )

    seedDao.seedP24IfAbsent(
      seedMeta = seedMeta,
      events = events,
      tasks = tasks,
      auditLog = audit,
    )
  }

  companion object {
    const val SEED_KEY_P24_V1 = "iraqi_demo_p24_calendar_tasks_seed_v1"
    const val SEED_REVISION = 2
  }
}
