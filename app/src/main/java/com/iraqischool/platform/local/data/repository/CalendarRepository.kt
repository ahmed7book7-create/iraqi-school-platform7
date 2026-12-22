package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.CalendarEventDao
import com.iraqischool.platform.local.data.db.GradesExamsDao
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalCalendarEventEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.model.CalendarDisplayItem
import com.iraqischool.platform.local.model.CalendarEventModel
import com.iraqischool.platform.local.model.CalendarEventStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.CalendarTasksPermissionRules
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

data class CalendarEventInput(
  val academicYearId: String,
  val gradeLevelId: String? = null,
  val sectionId: String? = null,
  val title: String,
  val description: String = "",
  val eventType: CalendarEventType,
  val location: String = "",
  val startDateIso: String,
  val endDateIso: String,
  val startTimeHm: String? = null,
  val endTimeHm: String? = null,
  val isAllDay: Boolean = true,
  val recurrenceRule: RecurrenceRule = RecurrenceRule.NONE,
  val recurrenceEndDateIso: String? = null,
  val reminderMinutesBefore: Int? = null,
)

class CalendarRepository(
  private val schoolDao: LocalSchoolDao,
  private val structureDao: SchoolStructureDao,
  private val calendarDao: CalendarEventDao,
  private val gradesDao: GradesExamsDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {

  fun observeEvents(
    schoolId: String,
    actorRole: SchoolRole,
  ): Flow<LocalRepositoryResult<List<CalendarEventModel>>> {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.CALENDAR_TASKS, ModuleAction.VIEW)
    if (decision is com.iraqischool.platform.local.model.LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }
    return combine(
      calendarDao.observeEvents(schoolId),
      schoolDao.observeAcademicYears(schoolId),
      structureDao.observeGradeLevels(schoolId),
      structureDao.observeSections(schoolId),
    ) { entities, years, grades, sections ->
      val yearMap = years.associateBy { it.id }
      val gradeMap = grades.associateBy { it.id }
      val sectionMap = sections.associateBy { it.id }
      val models = entities.map { e ->
        CalendarEventModel(
          id = e.id,
          schoolId = e.schoolId,
          academicYearId = e.academicYearId,
          academicYearLabel = yearMap[e.academicYearId]?.label ?: e.academicYearId,
          gradeLevelId = e.gradeLevelId,
          gradeLevelName = e.gradeLevelId?.let { gradeMap[it]?.nameAr },
          sectionId = e.sectionId,
          sectionName = e.sectionId?.let { sectionMap[it]?.nameAr },
          title = e.title,
          description = e.description,
          eventType = runCatching { CalendarEventType.valueOf(e.eventType) }.getOrDefault(CalendarEventType.SCHOOL_EVENT),
          location = e.location,
          startDateIso = e.startDateIso,
          endDateIso = e.endDateIso,
          startTimeHm = e.startTimeHm,
          endTimeHm = e.endTimeHm,
          isAllDay = e.isAllDay,
          recurrenceRule = runCatching { RecurrenceRule.valueOf(e.recurrenceRule) }.getOrDefault(RecurrenceRule.NONE),
          recurrenceEndDateIso = e.recurrenceEndDateIso,
          status = runCatching { CalendarEventStatus.valueOf(e.status) }.getOrDefault(CalendarEventStatus.ACTIVE),
          reminderMinutesBefore = e.reminderMinutesBefore,
          reminderDismissed = e.reminderDismissed,
          createdByProfileId = e.createdByProfileId,
          createdByRole = runCatching { SchoolRole.valueOf(e.createdByRole) }.getOrDefault(SchoolRole.PRINCIPAL),
          isDemoData = e.isDemoData,
          createdAtEpochMs = e.createdAtEpochMs,
          updatedAtEpochMs = e.updatedAtEpochMs,
        )
      }
      LocalRepositoryResult.Success(models)
    }
  }

  /**
   * Projects Section 5 exams live from `local_exams` without duplicating rows inside `local_calendar_events`.
   * Strictly honors P2.3 RBAC: roles disallowed from viewing `GRADES_EXAMS` (including `TECH_ADMIN`,
   * `ADMIN_STAFF`, `ACCOUNTANT`) receive an empty list and never see exam data through the calendar.
   */
  fun observeLinkedExams(
    schoolId: String,
    actorRole: SchoolRole,
  ): Flow<List<CalendarDisplayItem.LinkedExamItem>> {
    if (!CalendarTasksPermissionRules.canViewLinkedExams(actorRole)) {
      return flowOf(emptyList())
    }
    return combine(
      gradesDao.observeExams(schoolId),
      structureDao.observeGradeLevels(schoolId),
      structureDao.observeSections(schoolId),
      structureDao.observeSubjects(schoolId),
    ) { exams, grades, sections, subjects ->
      val gradeMap = grades.associateBy { it.id }
      val sectionMap = sections.associateBy { it.id }
      val subjectMap = subjects.associateBy { it.id }
      exams
        .filter { !it.isArchived }
        .map { ex ->
          CalendarDisplayItem.LinkedExamItem(
            examId = ex.id,
            title = ex.title,
            examType = runCatching { ExamType.valueOf(ex.examType) }.getOrDefault(ExamType.MONTHLY),
            displayDateIso = ex.examDateIso,
            academicYearId = ex.academicYearId,
            gradeLevelId = ex.gradeLevelId,
            gradeLevelName = gradeMap[ex.gradeLevelId]?.nameAr ?: ex.gradeLevelId,
            sectionId = ex.sectionId,
            sectionName = sectionMap[ex.sectionId]?.nameAr ?: ex.sectionId,
            subjectName = subjectMap[ex.subjectId]?.nameAr ?: ex.subjectId,
            maxScore = ex.maxScore,
            workflowStatus = runCatching { GradeWorkflowStatus.valueOf(ex.workflowStatus) }.getOrDefault(GradeWorkflowStatus.DRAFT),
          )
        }
    }
  }

  suspend fun createEvent(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    input: CalendarEventInput,
  ): LocalRepositoryResult<String> {
    if (!CalendarTasksPermissionRules.canCreateOrManageEventType(actorRole, input.eventType)) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.CREATE,
        reasonAr = "لا تملك صلاحية إنشاء حدث من نوع «${input.eventType.labelAr}».",
      )
      audit(schoolId, actorProfileId, actorRole, "CREATE_EVENT", false, denied.reasonAr)
      return LocalRepositoryResult.Denied(denied)
    }

    val validation = validateEventInput(schoolId, input)
    if (validation is LocalRepositoryResult.ValidationError) return validation
    val resolvedGradeId = (validation as LocalRepositoryResult.Success).data

    val now = nowEpochMsProvider()
    val id = "evt_${UUID.randomUUID().toString().take(12)}"
    val cleanStartTime = if (input.isAllDay) null else input.startTimeHm?.trim()?.takeIf { it.isNotEmpty() }
    val cleanEndTime = if (input.isAllDay) null else input.endTimeHm?.trim()?.takeIf { it.isNotEmpty() }
    val cleanRecurrenceEnd = if (input.recurrenceRule == RecurrenceRule.NONE) null else input.recurrenceEndDateIso?.trim()?.takeIf { it.isNotEmpty() }

    val entity = LocalCalendarEventEntity(
      id = id,
      schoolId = schoolId,
      academicYearId = input.academicYearId,
      gradeLevelId = resolvedGradeId,
      sectionId = input.sectionId?.takeIf { it.isNotBlank() },
      title = input.title.trim(),
      description = input.description.trim(),
      eventType = input.eventType.name,
      location = input.location.trim(),
      startDateIso = input.startDateIso.trim(),
      endDateIso = input.endDateIso.trim(),
      startTimeHm = cleanStartTime,
      endTimeHm = cleanEndTime,
      isAllDay = input.isAllDay,
      recurrenceRule = input.recurrenceRule.name,
      recurrenceEndDateIso = cleanRecurrenceEnd,
      status = CalendarEventStatus.ACTIVE.name,
      reminderMinutesBefore = input.reminderMinutesBefore,
      reminderDismissed = false,
      createdByProfileId = actorProfileId,
      createdByRole = actorRole.name,
      isDemoData = false,
      createdAtEpochMs = now,
      updatedAtEpochMs = now,
    )
    calendarDao.insertEvent(entity)
    audit(schoolId, actorProfileId, actorRole, "CREATE_EVENT", true, "تم إنشاء الحدث «${entity.title}» (${input.eventType.labelAr}) بتاريخ ${entity.startDateIso}.")
    return LocalRepositoryResult.Success(id)
  }

  suspend fun updateEvent(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    eventId: String,
    input: CalendarEventInput,
  ): LocalRepositoryResult<Unit> {
    val existing = calendarDao.getEventById(schoolId, eventId)
      ?: return LocalRepositoryResult.NotFound("الحدث المطلوب غير موجود.")

    val existingType = runCatching { CalendarEventType.valueOf(existing.eventType) }.getOrDefault(CalendarEventType.SCHOOL_EVENT)
    val creatorRole = runCatching { SchoolRole.valueOf(existing.createdByRole) }.getOrDefault(SchoolRole.PRINCIPAL)

    if (!CalendarTasksPermissionRules.canEditExistingEvent(actorRole, existingType, creatorRole) ||
      !CalendarTasksPermissionRules.canCreateOrManageEventType(actorRole, input.eventType)
    ) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.UPDATE,
        reasonAr = "لا تملك صلاحية تعديل هذا الحدث المدرسي.",
      )
      audit(schoolId, actorProfileId, actorRole, "UPDATE_EVENT", false, "${denied.reasonAr} (${existing.title})")
      return LocalRepositoryResult.Denied(denied)
    }

    val validation = validateEventInput(schoolId, input)
    if (validation is LocalRepositoryResult.ValidationError) return validation
    val resolvedGradeId = (validation as LocalRepositoryResult.Success).data

    val now = nowEpochMsProvider()
    val cleanStartTime = if (input.isAllDay) null else input.startTimeHm?.trim()?.takeIf { it.isNotEmpty() }
    val cleanEndTime = if (input.isAllDay) null else input.endTimeHm?.trim()?.takeIf { it.isNotEmpty() }
    val cleanRecurrenceEnd = if (input.recurrenceRule == RecurrenceRule.NONE) null else input.recurrenceEndDateIso?.trim()?.takeIf { it.isNotEmpty() }

    val updated = existing.copy(
      academicYearId = input.academicYearId,
      gradeLevelId = resolvedGradeId,
      sectionId = input.sectionId?.takeIf { it.isNotBlank() },
      title = input.title.trim(),
      description = input.description.trim(),
      eventType = input.eventType.name,
      location = input.location.trim(),
      startDateIso = input.startDateIso.trim(),
      endDateIso = input.endDateIso.trim(),
      startTimeHm = cleanStartTime,
      endTimeHm = cleanEndTime,
      isAllDay = input.isAllDay,
      recurrenceRule = input.recurrenceRule.name,
      recurrenceEndDateIso = cleanRecurrenceEnd,
      reminderMinutesBefore = input.reminderMinutesBefore,
      reminderDismissed = false,
      updatedAtEpochMs = now,
    )
    calendarDao.updateEvent(updated)
    audit(schoolId, actorProfileId, actorRole, "UPDATE_EVENT", true, "تم تعديل الحدث «${updated.title}» (${updated.startDateIso}).")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun setEventArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    eventId: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    if (!CalendarTasksPermissionRules.canArchiveEvent(actorRole)) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.ARCHIVE,
        reasonAr = "أرشفة أو استعادة الأحداث محصورة بالمدير والمعاون والموظف الإداري.",
      )
      audit(schoolId, actorProfileId, actorRole, "ARCHIVE_EVENT", false, denied.reasonAr)
      return LocalRepositoryResult.Denied(denied)
    }
    val existing = calendarDao.getEventById(schoolId, eventId)
      ?: return LocalRepositoryResult.NotFound("الحدث المطلوب غير موجود.")

    val status = if (archived) CalendarEventStatus.ARCHIVED else CalendarEventStatus.ACTIVE
    calendarDao.updateEventStatus(schoolId, eventId, status.name, nowEpochMsProvider())
    val verb = if (archived) "أرشفة" else "استعادة"
    audit(schoolId, actorProfileId, actorRole, "ARCHIVE_EVENT", true, "تمت $verb الحدث «${existing.title}».")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun deleteEvent(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    eventId: String,
  ): LocalRepositoryResult<Unit> {
    if (!CalendarTasksPermissionRules.canDeleteEvent(actorRole)) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.DELETE,
        reasonAr = "حذف الأحداث نهائياً محصور بمدير المدرسة فقط.",
      )
      audit(schoolId, actorProfileId, actorRole, "DELETE_EVENT", false, denied.reasonAr)
      return LocalRepositoryResult.Denied(denied)
    }
    val existing = calendarDao.getEventById(schoolId, eventId)
      ?: return LocalRepositoryResult.NotFound("الحدث المطلوب غير موجود.")
    calendarDao.deleteEvent(schoolId, eventId)
    audit(schoolId, actorProfileId, actorRole, "DELETE_EVENT", true, "تم حذف الحدث «${existing.title}» نهائياً.")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun dismissEventReminder(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    eventId: String,
  ): LocalRepositoryResult<Unit> {
    val existing = calendarDao.getEventById(schoolId, eventId)
      ?: return LocalRepositoryResult.NotFound("الحدث المطلوب غير موجود.")
    calendarDao.updateReminderDismissed(schoolId, eventId, true, nowEpochMsProvider())
    audit(schoolId, actorProfileId, actorRole, "DISMISS_EVENT_REMINDER", true, "تم إغلاق التذكير المحلي للحدث «${existing.title}».")
    return LocalRepositoryResult.Success(Unit)
  }

  private suspend fun validateEventInput(
    schoolId: String,
    input: CalendarEventInput,
  ): LocalRepositoryResult<String?> {
    if (input.title.trim().length < 2) {
      return LocalRepositoryResult.ValidationError("يرجى إدخال عنوان واضح للحدث (حرفان على الأقل).")
    }
    val startDate = input.startDateIso.trim()
    val endDate = input.endDateIso.trim()
    if (!LocalDateValidator.isValidIsoDate(startDate) || !LocalDateValidator.isValidIsoDate(endDate)) {
      return LocalRepositoryResult.ValidationError("صيغة تاريخ الحدث غير صالحة (استخدم YYYY-MM-DD).")
    }
    if (endDate < startDate) {
      return LocalRepositoryResult.ValidationError("تاريخ نهاية الحدث لا يمكن أن يسبق تاريخ البداية.")
    }
    if (!input.isAllDay) {
      val st = input.startTimeHm?.trim().orEmpty()
      val et = input.endTimeHm?.trim().orEmpty()
      if (!CalendarDateUtils.isValidTimeHm(st) || !CalendarDateUtils.isValidTimeHm(et)) {
        return LocalRepositoryResult.ValidationError("يرجى إدخال وقت بداية ونهاية صالحين بصيغة HH:mm.")
      }
      if (startDate == endDate && !CalendarDateUtils.isTimeAfter(st, et)) {
        return LocalRepositoryResult.ValidationError("وقت نهاية الحدث يجب أن يكون بعد وقت البداية في اليوم نفسه.")
      }
    }
    if (input.recurrenceRule != RecurrenceRule.NONE && !input.recurrenceEndDateIso.isNullOrBlank()) {
      val recEnd = input.recurrenceEndDateIso.trim()
      if (!LocalDateValidator.isValidIsoDate(recEnd)) {
        return LocalRepositoryResult.ValidationError("تاريخ نهاية التكرار غير صالح.")
      }
      if (recEnd < startDate) {
        return LocalRepositoryResult.ValidationError("تاريخ نهاية التكرار يجب أن يساوي أو يلي تاريخ بداية الحدث.")
      }
    }
    if (input.reminderMinutesBefore != null && input.reminderMinutesBefore < 0) {
      return LocalRepositoryResult.ValidationError("مدة التذكير لا يمكن أن تكون سالبة.")
    }

    val year = schoolDao.getAcademicYearById(schoolId, input.academicYearId)
      ?: return LocalRepositoryResult.ValidationError("العام الدراسي المحدد غير موجود ضمن هذه المدرسة.")

    val requestedGradeId = input.gradeLevelId?.takeIf { it.isNotBlank() }
    val requestedSectionId = input.sectionId?.takeIf { it.isNotBlank() }

    if (requestedGradeId != null) {
      structureDao.getGradeLevelById(schoolId, requestedGradeId)
        ?: return LocalRepositoryResult.ValidationError("الصف المحدد لا ينتمي إلى هذه المدرسة.")
    }

    var resolvedGradeId = requestedGradeId
    if (requestedSectionId != null) {
      val section = structureDao.getSectionById(schoolId, requestedSectionId)
        ?: return LocalRepositoryResult.ValidationError("الشعبة المحددة لا تنتمي إلى هذه المدرسة.")
      if (section.academicYearId != year.id) {
        return LocalRepositoryResult.ValidationError("الشعبة المحددة لا تتبع العام الدراسي المختار للحدث.")
      }
      if (requestedGradeId != null && section.gradeLevelId != requestedGradeId) {
        return LocalRepositoryResult.ValidationError("الشعبة المحددة لا تتبع الصف المختار للحدث.")
      }
      resolvedGradeId = section.gradeLevelId
    }

    return LocalRepositoryResult.Success(resolvedGradeId)
  }

  private suspend fun audit(
    schoolId: String,
    actorProfileId: String,
    actorRole: SchoolRole,
    action: String,
    allowed: Boolean,
    summaryAr: String,
  ) {
    schoolDao.insertAuditLog(
      LocalAuditLogEntity(
        id = "audit_${UUID.randomUUID().toString().take(12)}",
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole.name,
        module = SchoolModule.CALENDAR_TASKS.name,
        action = action,
        allowed = allowed,
        summaryAr = summaryAr,
        createdAtEpochMs = nowEpochMsProvider(),
      ),
    )
  }
}
