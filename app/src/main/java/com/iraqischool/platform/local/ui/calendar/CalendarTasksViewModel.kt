package com.iraqischool.platform.local.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.CalendarEventInput
import com.iraqischool.platform.local.data.repository.CalendarRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.SchoolTaskInput
import com.iraqischool.platform.local.data.repository.SchoolTaskRepository
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.CalendarDisplayItem
import com.iraqischool.platform.local.model.CalendarEventModel
import com.iraqischool.platform.local.model.CalendarEventStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.CalendarViewMode
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.LocalReminderItem
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.ReminderSourceType
import com.iraqischool.platform.local.model.SchoolTaskModel
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.TaskFilterPreset
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.model.TaskSummaryStats
import com.iraqischool.platform.local.security.CalendarTasksPermissionRules
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAppContainer
import com.iraqischool.platform.local.ui.LocalErrorHandler
import com.iraqischool.platform.local.ui.launchSafeMutation
import com.iraqischool.platform.local.ui.launchSafeObservation
import com.iraqischool.platform.ui.UserFeedbackBanner
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

enum class CalendarTasksTab(val labelAr: String) {
  CALENDAR("التقويم"),
  TASKS("المهام"),
  REMINDERS("التذكيرات"),
}

data class CalendarTasksUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val todayIso: String = CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()),
  val anchorDateIso: String = CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()),
  val viewMode: CalendarViewMode = CalendarViewMode.MONTH,
  val activeTab: CalendarTasksTab = CalendarTasksTab.CALENDAR,
  val showLinkedExams: Boolean = true,
  val canViewLinkedExams: Boolean = true,
  val eventSearchQuery: String = "",
  val selectedEventType: CalendarEventType? = null,
  val selectedEventStatus: CalendarEventStatus? = CalendarEventStatus.ACTIVE,
  val taskSearchQuery: String = "",
  val taskFilterPreset: TaskFilterPreset = TaskFilterPreset.ALL,
  val selectedTaskPriority: TaskPriority? = null,
  val selectedAssigneeProfileId: String? = null,
  val academicYears: List<LocalAcademicYear> = emptyList(),
  val gradeLevels: List<GradeLevelModel> = emptyList(),
  val sections: List<SectionModel> = emptyList(),
  val staffProfiles: List<LocalRoleProfile> = emptyList(),
  val events: List<CalendarEventModel> = emptyList(),
  val linkedExams: List<CalendarDisplayItem.LinkedExamItem> = emptyList(),
  val tasks: List<SchoolTaskModel> = emptyList(),
  val taskStats: TaskSummaryStats = TaskSummaryStats(),
  val reminders: List<LocalReminderItem> = emptyList(),
  val deniedMessageAr: String? = null,
  val isSaving: Boolean = false,
  val banner: UserFeedbackBanner? = null,
) {
  val visibleRangeIso: Pair<String, String>
    get() = when (viewMode) {
      CalendarViewMode.DAY -> anchorDateIso to anchorDateIso
      CalendarViewMode.WEEK -> CalendarDateUtils.weekRangeSatFirst(anchorDateIso)
      CalendarViewMode.MONTH -> CalendarDateUtils.monthRange(anchorDateIso)
    }

  val filteredEvents: List<CalendarEventModel>
    get() {
      val q = eventSearchQuery.trim()
      return events.filter { evt ->
        val matchesType = selectedEventType == null || evt.eventType == selectedEventType
        val matchesStatus = selectedEventStatus == null || evt.status == selectedEventStatus
        val matchesQuery = q.isEmpty() ||
          evt.title.contains(q, ignoreCase = true) ||
          evt.description.contains(q, ignoreCase = true) ||
          evt.location.contains(q, ignoreCase = true)
        matchesType && matchesStatus && matchesQuery
      }
    }

  val visibleCalendarItems: List<CalendarDisplayItem>
    get() {
      val (rangeStart, rangeEnd) = when (viewMode) {
        CalendarViewMode.DAY ->
          if (CalendarDateUtils.parseIsoDateOrNull(anchorDateIso) != null) anchorDateIso to anchorDateIso else return emptyList()
        CalendarViewMode.WEEK -> CalendarDateUtils.weekRangeSatFirstOrNull(anchorDateIso) ?: return emptyList()
        CalendarViewMode.MONTH -> CalendarDateUtils.monthRangeOrNull(anchorDateIso) ?: return emptyList()
      }
      val q = eventSearchQuery.trim()
      val items = mutableListOf<CalendarDisplayItem>()
      filteredEvents.forEach { evt ->
        items.addAll(CalendarDateUtils.expandEventOccurrences(evt, rangeStart, rangeEnd))
      }
      if (showLinkedExams && canViewLinkedExams && selectedEventStatus != CalendarEventStatus.ARCHIVED) {
        val typeAllowsExams = selectedEventType == null || selectedEventType == CalendarEventType.EXAM_DEADLINE
        if (typeAllowsExams) {
          linkedExams
            .filter { ex ->
              ex.displayDateIso in rangeStart..rangeEnd &&
                (q.isEmpty() ||
                  ex.title.contains(q, ignoreCase = true) ||
                  ex.subjectName.contains(q, ignoreCase = true) ||
                  ex.gradeLevelName.contains(q, ignoreCase = true))
            }
            .forEach { items.add(it) }
        }
      }
      return items.sortedWith(
        compareBy<CalendarDisplayItem> { it.displayDateIso }
          .thenBy { it.sortTimeHm }
          .thenBy { it.title },
      )
    }

  val filteredTasks: List<SchoolTaskModel>
    get() {
      val q = taskSearchQuery.trim()
      return tasks.filter { task ->
        val matchesPreset = when (taskFilterPreset) {
          TaskFilterPreset.ALL -> true
          TaskFilterPreset.OVERDUE -> task.isOverdue(todayIso)
          TaskFilterPreset.ACTIVE -> !task.isArchived && (task.status == TaskStatus.NEW || task.status == TaskStatus.IN_PROGRESS)
          TaskFilterPreset.COMPLETED -> task.status == TaskStatus.COMPLETED
          TaskFilterPreset.CANCELLED -> task.status == TaskStatus.CANCELLED
        }
        val matchesPriority = selectedTaskPriority == null || task.priority == selectedTaskPriority
        val matchesAssignee = selectedAssigneeProfileId == null || task.assigneeProfileId == selectedAssigneeProfileId
        val matchesQuery = q.isEmpty() ||
          task.title.contains(q, ignoreCase = true) ||
          task.description.contains(q, ignoreCase = true) ||
          task.assigneeName.contains(q, ignoreCase = true)
        matchesPreset && matchesPriority && matchesAssignee && matchesQuery
      }.sortedWith(
        compareByDescending<SchoolTaskModel> { it.isOverdue(todayIso) }
          .thenBy { it.isArchived }
          .thenBy { it.dueDateIso }
          .thenBy { it.priority.sortWeight },
      )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarTasksViewModel(
  private val foundationRepository: LocalSchoolFoundationRepository,
  private val schoolAdminRepository: SchoolAdminRepository,
  private val calendarRepository: CalendarRepository,
  private val taskRepository: SchoolTaskRepository,
  private val sessionManager: LocalSessionManager,
  private val todayIsoProvider: () -> String = { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) },
) : ViewModel() {

  private val _uiState = MutableStateFlow(CalendarTasksUiState(todayIso = todayIsoProvider(), anchorDateIso = todayIsoProvider()))
  val uiState: StateFlow<CalendarTasksUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)

  init {
    observe()
  }

  private fun observe() {
    launchSafeObservation(
      operation = "calendar_tasks_observe",
      onError = { err ->
        _uiState.update { it.copy(isLoading = false, banner = UserFeedbackBanner(err.userMessageAr, err.tone)) }
      },
    ) {
      combine(
        foundationRepository.observePrimarySchool().filterNotNull(),
        sessionManager.sessionFlow,
      ) { school, session -> school to session }
        .flatMapLatest { (school, session) ->
          val role = session.activeRole
          val profileId = session.activeProfileId?.takeIf { it.isNotBlank() }
          combine(
            schoolAdminRepository.observeSchoolAdminSnapshot(school.id, role, profileId),
            foundationRepository.observeRoleProfiles(school.id),
            calendarRepository.observeEvents(school.id, role, profileId),
            calendarRepository.observeLinkedExams(school.id, role, profileId),
            taskRepository.observeTasks(school.id, role, profileId),
          ) { snapshotRes, profiles, eventsRes, linkedExams, tasksRes ->
            val snapshot = (snapshotRes as? LocalRepositoryResult.Success)?.data
            ObservedBundle(
              schoolId = school.id,
              role = role,
              profileId = profileId.orEmpty(),
              years = snapshot?.academicYears.orEmpty(),
              grades = snapshot?.gradeLevels.orEmpty(),
              sections = snapshot?.sections.orEmpty(),
              profiles = profiles,
              eventsRes = eventsRes,
              linkedExams = linkedExams,
              tasksRes = tasksRes,
            )
          }
        }
        .collect { b ->
          val today = todayIsoProvider()
          val events = (b.eventsRes as? LocalRepositoryResult.Success)?.data.orEmpty()
          val tasks = (b.tasksRes as? LocalRepositoryResult.Success)?.data.orEmpty()
          val denied = (b.eventsRes as? LocalRepositoryResult.Denied)?.decision?.reasonAr
            ?: (b.tasksRes as? LocalRepositoryResult.Denied)?.decision?.reasonAr
          _uiState.update { current ->
            current.copy(
              isLoading = false,
              schoolId = b.schoolId,
              activeRole = b.role,
              activeProfileId = b.profileId.ifBlank {
                if (b.role == SchoolRole.TEACHER) "" else b.profiles.firstOrNull { it.role == b.role }?.id ?: "unknown"
              },
              todayIso = today,
              canViewLinkedExams = CalendarTasksPermissionRules.canViewLinkedExams(b.role),
              academicYears = b.years,
              gradeLevels = b.grades,
              sections = b.sections,
              staffProfiles = b.profiles,
              events = events,
              linkedExams = b.linkedExams,
              tasks = tasks,
              taskStats = TaskSummaryStats.compute(tasks, today),
              reminders = CalendarDateUtils.computeLocalReminders(events, tasks, today),
              deniedMessageAr = denied,
            )
          }
        }
    }
  }

  fun selectTab(tab: CalendarTasksTab) = _uiState.update { it.copy(activeTab = tab) }
  fun selectViewMode(mode: CalendarViewMode) = _uiState.update { it.copy(viewMode = mode) }
  fun selectAnchorDate(dateIso: String) = _uiState.update { it.copy(anchorDateIso = dateIso) }
  fun toggleLinkedExams(show: Boolean) = _uiState.update { it.copy(showLinkedExams = show) }
  fun updateEventSearch(query: String) = _uiState.update { it.copy(eventSearchQuery = query) }
  fun selectEventType(type: CalendarEventType?) = _uiState.update { it.copy(selectedEventType = type) }
  fun selectEventStatus(status: CalendarEventStatus?) = _uiState.update { it.copy(selectedEventStatus = status) }
  fun updateTaskSearch(query: String) = _uiState.update { it.copy(taskSearchQuery = query) }
  fun selectTaskPreset(preset: TaskFilterPreset) = _uiState.update { it.copy(taskFilterPreset = preset) }
  fun selectTaskPriority(priority: TaskPriority?) = _uiState.update { it.copy(selectedTaskPriority = priority) }
  fun selectTaskAssignee(profileId: String?) = _uiState.update { it.copy(selectedAssigneeProfileId = profileId) }
  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun shiftAnchorDate(step: Int) {
    _uiState.update { state ->
      try {
        val next = when (state.viewMode) {
          CalendarViewMode.DAY -> CalendarDateUtils.addDays(state.anchorDateIso, step.toLong())
          CalendarViewMode.WEEK -> CalendarDateUtils.addDays(state.anchorDateIso, step * 7L)
          CalendarViewMode.MONTH -> CalendarDateUtils.addMonths(state.anchorDateIso, step)
        }
        state.copy(anchorDateIso = next)
      } catch (t: Throwable) {
        val classified = LocalErrorHandler.handleThrowable("calendar_shift_anchor_date", t)
        state.copy(banner = UserFeedbackBanner(classified.userMessageAr, classified.tone))
      }
    }
  }

  fun jumpToToday() = _uiState.update { it.copy(anchorDateIso = todayIsoProvider()) }

  fun createEvent(
    input: CalendarEventInput,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تمت إضافة الحدث المدرسي إلى التقويم المحلي.", onSuccess, onFailure) { s ->
    calendarRepository.createEvent(s.schoolId, s.activeRole, s.activeProfileId, input)
  }

  fun updateEvent(
    eventId: String,
    input: CalendarEventInput,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم حفظ تعديلات الحدث المدرسي.", onSuccess, onFailure) { s ->
    calendarRepository.updateEvent(s.schoolId, s.activeRole, s.activeProfileId, eventId, input)
  }

  fun setEventArchived(eventId: String, archived: Boolean) = runMutation(
    if (archived) "تمت أرشفة الحدث." else "تمت استعادة الحدث إلى التقويم النشط.",
  ) { s ->
    calendarRepository.setEventArchived(s.schoolId, s.activeRole, s.activeProfileId, eventId, archived)
  }

  fun deleteEvent(
    eventId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم حذف الحدث المدرسي نهائياً.", onSuccess, onFailure) { s ->
    calendarRepository.deleteEvent(s.schoolId, s.activeRole, s.activeProfileId, eventId)
  }

  fun createTask(
    input: SchoolTaskInput,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم إنشاء المهمة وإسنادها بنجاح.", onSuccess, onFailure) { s ->
    taskRepository.createTask(s.schoolId, s.activeRole, s.activeProfileId, input)
  }

  fun updateTask(
    taskId: String,
    input: SchoolTaskInput,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم حفظ تعديلات المهمة.", onSuccess, onFailure) { s ->
    taskRepository.updateTask(s.schoolId, s.activeRole, s.activeProfileId, taskId, input)
  }

  fun updateTaskStatus(taskId: String, status: TaskStatus) = runMutation("تم تحديث حالة المهمة إلى «${status.labelAr}».") { s ->
    taskRepository.updateTaskStatus(s.schoolId, s.activeRole, s.activeProfileId, taskId, status)
  }

  fun setTaskArchived(taskId: String, archived: Boolean) = runMutation(
    if (archived) "تمت أرشفة المهمة." else "تمت استعادة المهمة.",
  ) { s ->
    taskRepository.setTaskArchived(s.schoolId, s.activeRole, s.activeProfileId, taskId, archived)
  }

  fun deleteTask(
    taskId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم حذف المهمة نهائياً.", onSuccess, onFailure) { s ->
    taskRepository.deleteTask(s.schoolId, s.activeRole, s.activeProfileId, taskId)
  }

  fun dismissReminder(item: LocalReminderItem) = runMutation("تم إغلاق التذكير المحلي.") { s ->
    when (item.sourceType) {
      ReminderSourceType.CALENDAR_EVENT ->
        calendarRepository.dismissEventReminder(s.schoolId, s.activeRole, s.activeProfileId, item.sourceId)
      ReminderSourceType.SCHOOL_TASK ->
        taskRepository.dismissTaskReminder(s.schoolId, s.activeRole, s.activeProfileId, item.sourceId)
    }
  }

  private fun <T> runMutation(
    successMsg: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
    block: suspend (CalendarTasksUiState) -> LocalRepositoryResult<T>,
  ) {
    val snap = _uiState.value
    if (snap.schoolId.isBlank()) return
    launchSafeMutation(
      operation = "calendar_tasks_mutation",
      inFlightGuard = mutationGuard,
      successMessage = successMsg,
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { onSuccess() },
      onFailure = onFailure,
    ) {
      block(snap)
    }
  }

  private data class ObservedBundle(
    val schoolId: String,
    val role: SchoolRole,
    val profileId: String,
    val years: List<LocalAcademicYear>,
    val grades: List<GradeLevelModel>,
    val sections: List<SectionModel>,
    val profiles: List<LocalRoleProfile>,
    val eventsRes: LocalRepositoryResult<List<CalendarEventModel>>,
    val linkedExams: List<CalendarDisplayItem.LinkedExamItem>,
    val tasksRes: LocalRepositoryResult<List<SchoolTaskModel>>,
  )

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(CalendarTasksViewModel::class.java)) {
        "Unsupported ViewModel class: ${modelClass.name}"
      }
      return CalendarTasksViewModel(
        foundationRepository = container.foundationRepository,
        schoolAdminRepository = container.schoolAdminRepository,
        calendarRepository = container.calendarRepository,
        taskRepository = container.schoolTaskRepository,
        sessionManager = container.sessionManager,
      ) as T
    }
  }
}
