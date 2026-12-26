package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalSchoolTaskEntity
import com.iraqischool.platform.local.data.db.SchoolTaskDao
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SchoolTaskModel
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.security.CalendarTasksPermissionRules
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

data class SchoolTaskInput(
  val academicYearId: String? = null,
  val title: String,
  val description: String = "",
  val assigneeProfileId: String,
  val createdDateIso: String? = null,
  val dueDateIso: String,
  val dueTimeHm: String? = null,
  val priority: TaskPriority = TaskPriority.MEDIUM,
  val status: TaskStatus = TaskStatus.NEW,
  val reminderMinutesBefore: Int? = null,
)

class SchoolTaskRepository(
  private val schoolDao: LocalSchoolDao,
  private val taskDao: SchoolTaskDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
  private val teacherScopeResolver: TeacherScopeResolver? = null,
) {

  fun observeTasks(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String? = null,
  ): Flow<LocalRepositoryResult<List<SchoolTaskModel>>> {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.CALENDAR_TASKS, ModuleAction.VIEW)
    if (decision is com.iraqischool.platform.local.model.LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }
    val scopeFlow = TeacherScopeResolver.observeOrFailClosed(teacherScopeResolver, schoolId, actorRole, actorProfileId)
    return combine(
      scopeFlow,
      taskDao.observeTasks(schoolId),
      schoolDao.observeAcademicYears(schoolId),
      schoolDao.observeStaffProfiles(schoolId),
    ) { scope, entities, years, profiles ->
      if (scope is TeacherScope.EmptyBlockedScope) {
        return@combine LocalRepositoryResult.Denied(
          TeacherScopeResolver.toDenied(SchoolModule.CALENDAR_TASKS, ModuleAction.VIEW, scope),
        )
      }
      val yearMap = years.associateBy { it.id }
      val profileMap = profiles.associateBy { it.id }
      val visible = entities.filter { entity ->
        val profileAllowed = CalendarTasksPermissionRules.canAccessTaskByProfile(
          actorRole = actorRole,
          actorProfileId = actorProfileId,
          assigneeProfileId = entity.assigneeProfileId,
          createdByProfileId = entity.createdByProfileId,
        )
        val yearAllowed = scope !is TeacherScope.Scoped ||
          entity.academicYearId == null ||
          entity.academicYearId == scope.academicYearId
        profileAllowed && yearAllowed
      }
      val models = visible.map { e ->
        val assigneeProfile = profileMap[e.assigneeProfileId]
        SchoolTaskModel(
          id = e.id,
          schoolId = e.schoolId,
          academicYearId = e.academicYearId,
          academicYearLabel = e.academicYearId?.let { yearMap[it]?.label },
          title = e.title,
          description = e.description,
          assigneeProfileId = e.assigneeProfileId,
          assigneeName = assigneeProfile?.displayName ?: e.assigneeProfileId,
          assigneeRole = runCatching { SchoolRole.valueOf(e.assigneeRole) }.getOrDefault(SchoolRole.ADMIN_STAFF),
          createdDateIso = e.createdDateIso,
          dueDateIso = e.dueDateIso,
          dueTimeHm = e.dueTimeHm,
          priority = runCatching { TaskPriority.valueOf(e.priority) }.getOrDefault(TaskPriority.MEDIUM),
          status = runCatching { TaskStatus.valueOf(e.status) }.getOrDefault(TaskStatus.NEW),
          reminderMinutesBefore = e.reminderMinutesBefore,
          reminderDismissed = e.reminderDismissed,
          isArchived = e.isArchived,
          completedAtEpochMs = e.completedAtEpochMs,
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

  suspend fun createTask(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    input: SchoolTaskInput,
  ): LocalRepositoryResult<String> {
    if (input.title.trim().length < 2) {
      return LocalRepositoryResult.ValidationError("يرجى إدخال عنوان واضح للمهمة (حرفان على الأقل).")
    }
    val now = nowEpochMsProvider()
    val createdDate = input.createdDateIso?.trim()?.takeIf { it.isNotEmpty() }
      ?: CalendarDateUtils.todayIsoFromEpochMs(now)
    val dueDate = input.dueDateIso.trim()
    if (!LocalDateValidator.isValidIsoDate(createdDate) || !LocalDateValidator.isValidIsoDate(dueDate)) {
      return LocalRepositoryResult.ValidationError("صيغة تاريخ الإنشاء أو الاستحقاق غير صالحة (YYYY-MM-DD).")
    }
    if (dueDate < createdDate) {
      return LocalRepositoryResult.ValidationError("تاريخ استحقاق المهمة لا يمكن أن يسبق تاريخ إنشائها.")
    }
    val cleanDueTime = input.dueTimeHm?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanDueTime != null && !CalendarDateUtils.isValidTimeHm(cleanDueTime)) {
      return LocalRepositoryResult.ValidationError("صيغة وقت الاستحقاق غير صالحة (استخدم HH:mm).")
    }
    if (input.reminderMinutesBefore != null && input.reminderMinutesBefore < 0) {
      return LocalRepositoryResult.ValidationError("مدة التذكير لا يمكن أن تكون سالبة.")
    }

    return runSafeDbWrite(operation = "createTask") {
      val assignee = schoolDao.getStaffProfileByRoleOrId(schoolId, input.assigneeProfileId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("المسؤول المحدد غير موجود ضمن ملفات هذه المدرسة.")
      if (!assignee.isActive) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن إسناد مهمة إلى حساب غير فعّال.")
      }
      val targetRole = runCatching { SchoolRole.valueOf(assignee.roleName) }.getOrNull()
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("دور المسؤول غير صالح.")

      if (!CalendarTasksPermissionRules.canAssignTaskTo(actorRole, targetRole)) {
        val denied = CalendarTasksPermissionRules.denied(
          role = actorRole,
          action = ModuleAction.CREATE,
          reasonAr = "لا تملك صلاحية إنشاء أو إسناد مهمة إلى هذا الدور.",
        )
        audit(schoolId, actorProfileId, actorRole, "CREATE_TASK", false, denied.reasonAr)
        return@runSafeDbWrite LocalRepositoryResult.Denied(denied)
      }

      val cleanYearId = input.academicYearId?.takeIf { it.isNotBlank() }
      if (cleanYearId != null) {
        schoolDao.getAcademicYearById(schoolId, cleanYearId)
          ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي المحدد غير موجود ضمن هذه المدرسة.")
      }

      checkTeacherTaskWriteScope(
        schoolId = schoolId,
        actorRole = actorRole,
        actorProfileId = actorProfileId,
        action = ModuleAction.CREATE,
        academicYearId = cleanYearId,
      )?.let { return@runSafeDbWrite it }

      if (actorRole == SchoolRole.TEACHER && assignee.id != actorProfileId) {
        val denied = CalendarTasksPermissionRules.denied(
          role = actorRole,
          action = ModuleAction.CREATE,
          reasonAr = "لا يُسمح للمعلم بإسناد المهام إلا لنفسه فقط.",
        )
        audit(schoolId, actorProfileId, actorRole, "CREATE_TASK", false, denied.reasonAr)
        return@runSafeDbWrite LocalRepositoryResult.Denied(denied)
      }

      val id = "task_${UUID.randomUUID().toString().take(12)}"
      val completedAt = if (input.status == TaskStatus.COMPLETED) now else null
      val entity = LocalSchoolTaskEntity(
        id = id,
        schoolId = schoolId,
        academicYearId = cleanYearId,
        title = input.title.trim(),
        description = input.description.trim(),
        assigneeProfileId = assignee.id,
        assigneeRole = assignee.roleName,
        createdDateIso = createdDate,
        dueDateIso = dueDate,
        dueTimeHm = cleanDueTime,
        priority = input.priority.name,
        status = input.status.name,
        reminderMinutesBefore = input.reminderMinutesBefore,
        reminderDismissed = false,
        isArchived = false,
        completedAtEpochMs = completedAt,
        createdByProfileId = actorProfileId,
        createdByRole = actorRole.name,
        isDemoData = false,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      )
      taskDao.insertTask(entity)
      audit(schoolId, actorProfileId, actorRole, "CREATE_TASK", true, "تم إنشاء المهمة «${entity.title}» وإسنادها إلى ${assignee.displayName} بتاريخ استحقاق $dueDate.")
      LocalRepositoryResult.Success(id)
    }
  }

  suspend fun updateTask(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    taskId: String,
    input: SchoolTaskInput,
  ): LocalRepositoryResult<Unit> = runSafeDbWrite(operation = "updateTask") {
    val existing = taskDao.getTaskById(schoolId, taskId)
      ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المهمة المطلوبة غير موجودة.")
    val existingAssigneeRole = runCatching { SchoolRole.valueOf(existing.assigneeRole) }.getOrDefault(SchoolRole.PRINCIPAL)

    if (!CalendarTasksPermissionRules.canUpdateTaskDetailsByProfile(
        actorRole = actorRole,
        actorProfileId = actorProfileId,
        existingAssigneeRole = existingAssigneeRole,
        existingAssigneeProfileId = existing.assigneeProfileId,
        createdByProfileId = existing.createdByProfileId,
      )
    ) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.UPDATE,
        reasonAr = "لا تملك صلاحية تعديل تفاصيل هذه المهمة.",
      )
      audit(schoolId, actorProfileId, actorRole, "UPDATE_TASK", false, "${denied.reasonAr} (${existing.title})")
      return@runSafeDbWrite LocalRepositoryResult.Denied(denied)
    }

    checkTeacherTaskWriteScope(
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
      action = ModuleAction.UPDATE,
      academicYearId = existing.academicYearId,
    )?.let { return@runSafeDbWrite it }

    if (input.title.trim().length < 2) {
      return@runSafeDbWrite LocalRepositoryResult.ValidationError("يرجى إدخال عنوان واضح للمهمة (حرفان على الأقل).")
    }
    val dueDate = input.dueDateIso.trim()
    if (!LocalDateValidator.isValidIsoDate(dueDate)) {
      return@runSafeDbWrite LocalRepositoryResult.ValidationError("صيغة تاريخ الاستحقاق غير صالحة (YYYY-MM-DD).")
    }
    if (dueDate < existing.createdDateIso) {
      return@runSafeDbWrite LocalRepositoryResult.ValidationError("تاريخ الاستحقاق لا يمكن أن يسبق تاريخ إنشاء المهمة (${existing.createdDateIso}).")
    }
    val cleanDueTime = input.dueTimeHm?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanDueTime != null && !CalendarDateUtils.isValidTimeHm(cleanDueTime)) {
      return@runSafeDbWrite LocalRepositoryResult.ValidationError("صيغة وقت الاستحقاق غير صالحة (استخدم HH:mm).")
    }
    if (input.reminderMinutesBefore != null && input.reminderMinutesBefore < 0) {
      return@runSafeDbWrite LocalRepositoryResult.ValidationError("مدة التذكير لا يمكن أن تكون سالبة.")
    }

    val assignee = schoolDao.getStaffProfileByRoleOrId(schoolId, input.assigneeProfileId)
      ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("المسؤول المحدد غير موجود ضمن ملفات هذه المدرسة.")
    val targetRole = runCatching { SchoolRole.valueOf(assignee.roleName) }.getOrNull()
      ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("دور المسؤول غير صالح.")

    if (!CalendarTasksPermissionRules.canAssignTaskTo(actorRole, targetRole)) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.UPDATE,
        reasonAr = "لا تملك صلاحية إعادة إسناد المهمة إلى هذا الدور.",
      )
      audit(schoolId, actorProfileId, actorRole, "REASSIGN_TASK", false, denied.reasonAr)
      return@runSafeDbWrite LocalRepositoryResult.Denied(denied)
    }

    val cleanYearId = input.academicYearId?.takeIf { it.isNotBlank() }
    if (cleanYearId != null) {
      schoolDao.getAcademicYearById(schoolId, cleanYearId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي المحدد غير موجود.")
    }

    checkTeacherTaskWriteScope(
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
      action = ModuleAction.UPDATE,
      academicYearId = cleanYearId,
    )?.let { return@runSafeDbWrite it }

    if (actorRole == SchoolRole.TEACHER && assignee.id != actorProfileId) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.UPDATE,
        reasonAr = "لا يُسمح للمعلم بإعادة إسناد المهمة إلى معلم أو موظف آخر.",
      )
      audit(schoolId, actorProfileId, actorRole, "REASSIGN_TASK", false, denied.reasonAr)
      return@runSafeDbWrite LocalRepositoryResult.Denied(denied)
    }

    val now = nowEpochMsProvider()
    val completedAt = when (input.status) {
      TaskStatus.COMPLETED -> existing.completedAtEpochMs ?: now
      else -> null
    }
    val updated = existing.copy(
      academicYearId = cleanYearId,
      title = input.title.trim(),
      description = input.description.trim(),
      assigneeProfileId = assignee.id,
      assigneeRole = assignee.roleName,
      dueDateIso = dueDate,
      dueTimeHm = cleanDueTime,
      priority = input.priority.name,
      status = input.status.name,
      reminderMinutesBefore = input.reminderMinutesBefore,
      reminderDismissed = false,
      completedAtEpochMs = completedAt,
      updatedAtEpochMs = now,
    )
    taskDao.updateTask(updated)
    val statusChanged = existing.status != updated.status
    val summary = buildString {
      append("تم تحديث المهمة «${updated.title}»")
      if (statusChanged) append(" وتغيير الحالة إلى ${input.status.labelAr}")
      if (existing.assigneeProfileId != updated.assigneeProfileId) append(" وإسنادها إلى ${assignee.displayName}")
      append(".")
    }
    audit(schoolId, actorProfileId, actorRole, "UPDATE_TASK", true, summary)
    LocalRepositoryResult.Success(Unit)
  }

  suspend fun updateTaskStatus(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    taskId: String,
    newStatus: TaskStatus,
  ): LocalRepositoryResult<Unit> = runSafeDbWrite(operation = "updateTaskStatus") {
    val existing = taskDao.getTaskById(schoolId, taskId)
      ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المهمة المطلوبة غير موجودة.")
    val assigneeRole = runCatching { SchoolRole.valueOf(existing.assigneeRole) }.getOrDefault(SchoolRole.PRINCIPAL)

    if (!CalendarTasksPermissionRules.canUpdateTaskStatusByProfile(
        actorRole = actorRole,
        actorProfileId = actorProfileId,
        assigneeRole = assigneeRole,
        assigneeProfileId = existing.assigneeProfileId,
        createdByProfileId = existing.createdByProfileId,
      )
    ) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.UPDATE,
        reasonAr = "لا تملك صلاحية تغيير حالة هذه المهمة.",
      )
      audit(schoolId, actorProfileId, actorRole, "TASK_STATUS_CHANGE", false, "${denied.reasonAr} (${existing.title})")
      return@runSafeDbWrite LocalRepositoryResult.Denied(denied)
    }

    checkTeacherTaskWriteScope(
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
      action = ModuleAction.UPDATE,
      academicYearId = existing.academicYearId,
    )?.let { return@runSafeDbWrite it }

    val now = nowEpochMsProvider()
    val oldStatus = runCatching { TaskStatus.valueOf(existing.status) }.getOrDefault(TaskStatus.NEW)
    val updated = existing.copy(
      status = newStatus.name,
      completedAtEpochMs = if (newStatus == TaskStatus.COMPLETED) now else null,
      reminderDismissed = if (newStatus == TaskStatus.COMPLETED || newStatus == TaskStatus.CANCELLED) true else existing.reminderDismissed,
      updatedAtEpochMs = now,
    )
    taskDao.updateTask(updated)
    audit(
      schoolId = schoolId,
      actorProfileId = actorProfileId,
      actorRole = actorRole,
      action = "TASK_STATUS_CHANGE",
      allowed = true,
      summaryAr = "تم تغيير حالة المهمة «${existing.title}» من «${oldStatus.labelAr}» إلى «${newStatus.labelAr}».",
    )
    LocalRepositoryResult.Success(Unit)
  }

  suspend fun setTaskArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    taskId: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    if (!CalendarTasksPermissionRules.canArchiveTask(actorRole)) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.ARCHIVE,
        reasonAr = "أرشفة المهام محصورة بالمدير والمعاون والموظف الإداري.",
      )
      audit(schoolId, actorProfileId, actorRole, "ARCHIVE_TASK", false, denied.reasonAr)
      return LocalRepositoryResult.Denied(denied)
    }
    return runSafeDbWrite(operation = "setTaskArchived") {
      val existing = taskDao.getTaskById(schoolId, taskId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المهمة المطلوبة غير موجودة.")
      taskDao.updateTaskArchived(schoolId, taskId, archived, nowEpochMsProvider())
      val verb = if (archived) "أرشفة" else "استعادة"
      audit(schoolId, actorProfileId, actorRole, "ARCHIVE_TASK", true, "تمت $verb المهمة «${existing.title}».")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun deleteTask(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    taskId: String,
  ): LocalRepositoryResult<Unit> {
    if (!CalendarTasksPermissionRules.canDeleteTask(actorRole)) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.DELETE,
        reasonAr = "حذف المهام نهائياً محصور بمدير المدرسة فقط.",
      )
      audit(schoolId, actorProfileId, actorRole, "DELETE_TASK", false, denied.reasonAr)
      return LocalRepositoryResult.Denied(denied)
    }
    return runSafeDbWrite(operation = "deleteTask") {
      val existing = taskDao.getTaskById(schoolId, taskId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المهمة المطلوبة غير موجودة.")
      val deletedRows = taskDao.deleteTask(schoolId, taskId)
      if (deletedRows == 0) {
        return@runSafeDbWrite LocalRepositoryResult.NotFound("المهمة المطلوبة غير موجودة.")
      }
      audit(schoolId, actorProfileId, actorRole, "DELETE_TASK", true, "تم حذف المهمة «${existing.title}» (${existing.id}) نهائياً.")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun dismissTaskReminder(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    taskId: String,
  ): LocalRepositoryResult<Unit> = runSafeDbWrite(operation = "dismissTaskReminder") {
    val existing = taskDao.getTaskById(schoolId, taskId)
      ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المهمة المطلوبة غير موجودة.")
    val canSee = CalendarTasksPermissionRules.canAccessTaskByProfile(
      actorRole = actorRole,
      actorProfileId = actorProfileId,
      assigneeProfileId = existing.assigneeProfileId,
      createdByProfileId = existing.createdByProfileId,
    )
    if (!canSee) {
      val denied = CalendarTasksPermissionRules.denied(
        role = actorRole,
        action = ModuleAction.UPDATE,
        reasonAr = "لا يمكنك إدارة تذكير مهمة خارج نطاق صلاحيتك.",
      )
      audit(schoolId, actorProfileId, actorRole, "DISMISS_TASK_REMINDER", false, "${denied.reasonAr} (${existing.title})")
      return@runSafeDbWrite LocalRepositoryResult.Denied(denied)
    }
    checkTeacherTaskWriteScope(
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
      action = ModuleAction.UPDATE,
      academicYearId = existing.academicYearId,
    )?.let { return@runSafeDbWrite it }
    taskDao.updateReminderDismissed(schoolId, taskId, true, nowEpochMsProvider())
    audit(schoolId, actorProfileId, actorRole, "DISMISS_TASK_REMINDER", true, "تم إغلاق التذكير المحلي للمهمة «${existing.title}».")
    LocalRepositoryResult.Success(Unit)
  }

  private suspend fun checkTeacherTaskWriteScope(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
    academicYearId: String?,
  ): LocalRepositoryResult.Denied? {
    if (actorRole != SchoolRole.TEACHER) return null
    val scope = TeacherScopeResolver.resolveOrFailClosed(
      resolver = teacherScopeResolver,
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
      requestedAcademicYearId = academicYearId,
    )
    val denied = when (scope) {
      is TeacherScope.EmptyBlockedScope ->
        TeacherScopeResolver.toDenied(SchoolModule.CALENDAR_TASKS, action, scope)
      is TeacherScope.Scoped -> if (!scope.canWrite) {
        TeacherScopeResolver.toReadOnlyDenied(SchoolModule.CALENDAR_TASKS, action)
      } else null
      is TeacherScope.FullSchoolScope,
      is TeacherScope.RoleWithoutTeacherScope -> null
    }
    if (denied != null) {
      audit(schoolId, actorProfileId, actorRole, "TEACHER_SCOPE_DENIED_${action.name}", false, denied.reasonAr)
      return LocalRepositoryResult.Denied(denied)
    }
    return null
  }

  private suspend fun LocalSchoolDao.getStaffProfileByRoleOrId(schoolId: String, profileId: String) =
    getStaffProfileById(schoolId, profileId)

  private suspend fun audit(
    schoolId: String,
    actorProfileId: String,
    actorRole: SchoolRole,
    action: String,
    allowed: Boolean,
    summaryAr: String,
  ) {
    safeAuditWrite(operation = "taskAudit:$action") {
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
}
