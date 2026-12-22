package com.iraqischool.platform.local.ui.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.CalendarDisplayItem
import com.iraqischool.platform.local.model.CalendarEventModel
import com.iraqischool.platform.local.model.CalendarEventStatus
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.CalendarViewMode
import com.iraqischool.platform.local.model.LocalReminderItem
import com.iraqischool.platform.local.model.ReminderUrgency
import com.iraqischool.platform.local.model.SchoolTaskModel
import com.iraqischool.platform.local.model.TaskFilterPreset
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.security.CalendarTasksPermissionRules
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SecurityNoticeCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarTasksScreen(
  state: CalendarTasksUiState,
  onBackClick: () -> Unit,
  viewModel: CalendarTasksViewModel,
) {
  BackHandler(onBack = onBackClick)
  var showCreateEvent by remember { mutableStateOf(false) }
  var editingEvent by remember { mutableStateOf<CalendarEventModel?>(null) }
  var showCreateTask by remember { mutableStateOf(false) }
  var editingTask by remember { mutableStateOf<SchoolTaskModel?>(null) }

  val canCreateEvent = remember(state.activeRole) {
    CalendarEventType.entries.any { CalendarTasksPermissionRules.canCreateOrManageEventType(state.activeRole, it) }
  }
  val canCreateTask = remember(state.activeRole, state.staffProfiles) {
    state.staffProfiles.any { CalendarTasksPermissionRules.canAssignTaskTo(state.activeRole, it.role) }
  }

  if (showCreateEvent) {
    CalendarEventFormDialog(
      existing = null,
      defaultDateIso = state.anchorDateIso,
      actorRole = state.activeRole,
      academicYears = state.academicYears,
      gradeLevels = state.gradeLevels,
      sections = state.sections,
      onDismiss = { showCreateEvent = false },
      onSave = {
        showCreateEvent = false
        viewModel.createEvent(it)
      },
    )
  }

  editingEvent?.let { evt ->
    CalendarEventFormDialog(
      existing = evt,
      defaultDateIso = evt.startDateIso,
      actorRole = state.activeRole,
      academicYears = state.academicYears,
      gradeLevels = state.gradeLevels,
      sections = state.sections,
      onDismiss = { editingEvent = null },
      onSave = {
        editingEvent = null
        viewModel.updateEvent(evt.id, it)
      },
    )
  }

  if (showCreateTask) {
    SchoolTaskFormDialog(
      existing = null,
      defaultDateIso = state.anchorDateIso,
      actorRole = state.activeRole,
      academicYears = state.academicYears,
      staffProfiles = state.staffProfiles,
      onDismiss = { showCreateTask = false },
      onSave = {
        showCreateTask = false
        viewModel.createTask(it)
      },
    )
  }

  editingTask?.let { task ->
    SchoolTaskFormDialog(
      existing = task,
      defaultDateIso = task.dueDateIso,
      actorRole = state.activeRole,
      academicYears = state.academicYears,
      staffProfiles = state.staffProfiles,
      onDismiss = { editingTask = null },
      onSave = {
        editingTask = null
        viewModel.updateTask(task.id, it)
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = { PlatformTopBar(title = "التقويم والمهام", onBackClick = onBackClick) },
    floatingActionButton = {
      if (state.deniedMessageAr == null) {
        when {
          state.activeTab == CalendarTasksTab.CALENDAR && canCreateEvent -> {
            FloatingActionButton(
              onClick = { showCreateEvent = true },
              modifier = Modifier.testTag("add_calendar_event_fab"),
            ) { Icon(Icons.Outlined.Add, contentDescription = "إضافة حدث مدرسي") }
          }
          state.activeTab == CalendarTasksTab.TASKS && canCreateTask -> {
            FloatingActionButton(
              onClick = { showCreateTask = true },
              modifier = Modifier.testTag("add_task_fab"),
            ) { Icon(Icons.Outlined.Add, contentDescription = "إضافة مهمة") }
          }
        }
      }
    },
  ) { padding ->
    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
      PrimaryTabRow(selectedTabIndex = state.activeTab.ordinal) {
        CalendarTasksTab.entries.forEach { tab ->
          val label = if (tab == CalendarTasksTab.REMINDERS && state.reminders.isNotEmpty()) {
            "${tab.labelAr} (${state.reminders.size})"
          } else tab.labelAr
          Tab(
            selected = state.activeTab == tab,
            onClick = { viewModel.selectTab(tab) },
            text = { Text(label) },
            modifier = Modifier.testTag("calendar_tab_${tab.name.lowercase()}"),
          )
        }
      }

      Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        if (state.isLoading) {
          CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).testTag("calendar_tasks_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            item { PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR) }
            item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }

            if (state.deniedMessageAr != null) {
              item {
                SecurityNoticeCard(icon = Icons.Outlined.NotificationsActive, text = state.deniedMessageAr)
              }
            } else when (state.activeTab) {
              CalendarTasksTab.CALENDAR -> {
                item {
                  CalendarToolbar(
                    state = state,
                    onModeChange = viewModel::selectViewMode,
                    onShift = viewModel::shiftAnchorDate,
                    onToday = viewModel::jumpToToday,
                    onToggleExams = viewModel::toggleLinkedExams,
                  )
                }
                when (state.viewMode) {
                  CalendarViewMode.MONTH -> item {
                    MonthCalendarGrid(
                      anchorDateIso = state.anchorDateIso,
                      todayIso = state.todayIso,
                      items = state.visibleCalendarItems,
                      onSelectDay = viewModel::selectAnchorDate,
                    )
                  }
                  CalendarViewMode.WEEK -> item {
                    WeekCalendarStrip(
                      anchorDateIso = state.anchorDateIso,
                      todayIso = state.todayIso,
                      items = state.visibleCalendarItems,
                      onSelectDay = viewModel::selectAnchorDate,
                    )
                  }
                  CalendarViewMode.DAY -> Unit
                }
                item {
                  OutlinedTextField(
                    value = state.eventSearchQuery,
                    onValueChange = viewModel::updateEventSearch,
                    label = { Text("بحث في الأحداث والامتحانات") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("calendar_search_input"),
                  )
                }
                item {
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                      selected = state.selectedEventStatus == CalendarEventStatus.ACTIVE,
                      onClick = { viewModel.selectEventStatus(CalendarEventStatus.ACTIVE) },
                      label = { Text("نشطة") },
                    )
                    FilterChip(
                      selected = state.selectedEventStatus == CalendarEventStatus.ARCHIVED,
                      onClick = { viewModel.selectEventStatus(CalendarEventStatus.ARCHIVED) },
                      label = { Text("مؤرشفة") },
                    )
                    FilterChip(
                      selected = state.selectedEventStatus == null,
                      onClick = { viewModel.selectEventStatus(null) },
                      label = { Text("الكل") },
                    )
                  }
                }
                item {
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                      selected = state.selectedEventType == null,
                      onClick = { viewModel.selectEventType(null) },
                      label = { Text("كل الأنواع") },
                    )
                    CalendarEventType.entries.forEach { t ->
                      FilterChip(
                        selected = state.selectedEventType == t,
                        onClick = { viewModel.selectEventType(t) },
                        label = { Text(t.labelAr) },
                      )
                    }
                  }
                }
                val displayed = state.visibleCalendarItems
                if (displayed.isEmpty()) {
                  item { Text("لا توجد أحداث أو امتحانات في هذه الفترة.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                  items(displayed, key = { it.key }) { item ->
                    when (item) {
                      is CalendarDisplayItem.SchoolEventItem -> CalendarEventCard(
                        item = item,
                        actorRole = state.activeRole,
                        onEdit = { editingEvent = it },
                        onToggleArchive = { evt, archive -> viewModel.setEventArchived(evt.id, archive) },
                        onDelete = { viewModel.deleteEvent(it.id) },
                      )
                      is CalendarDisplayItem.LinkedExamItem -> LinkedExamCalendarCard(exam = item)
                    }
                  }
                }
              }

              CalendarTasksTab.TASKS -> {
                item { TaskStatsCard(state) }
                item {
                  OutlinedTextField(
                    value = state.taskSearchQuery,
                    onValueChange = viewModel::updateTaskSearch,
                    label = { Text("بحث في المهام أو المسؤول") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("task_search_input"),
                  )
                }
                item {
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskFilterPreset.entries.forEach { preset ->
                      FilterChip(
                        selected = state.taskFilterPreset == preset,
                        onClick = { viewModel.selectTaskPreset(preset) },
                        label = { Text(preset.labelAr) },
                        modifier = Modifier.testTag("task_filter_${preset.name.lowercase()}"),
                      )
                    }
                  }
                }
                item {
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                      selected = state.selectedTaskPriority == null,
                      onClick = { viewModel.selectTaskPriority(null) },
                      label = { Text("كل الأولويات") },
                    )
                    TaskPriority.entries.forEach { p ->
                      FilterChip(
                        selected = state.selectedTaskPriority == p,
                        onClick = { viewModel.selectTaskPriority(p) },
                        label = { Text(p.labelAr) },
                      )
                    }
                  }
                }
                val tasks = state.filteredTasks
                if (tasks.isEmpty()) {
                  item { Text("لا توجد مهام مطابقة للتصفية الحالية.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                  items(tasks, key = { it.id }) { task ->
                    SchoolTaskCard(
                      task = task,
                      todayIso = state.todayIso,
                      actorRole = state.activeRole,
                      onEdit = { editingTask = task },
                      onChangeStatus = { viewModel.updateTaskStatus(task.id, it) },
                      onToggleArchive = { viewModel.setTaskArchived(task.id, !task.isArchived) },
                      onDelete = { viewModel.deleteTask(task.id) },
                    )
                  }
                }
              }

              CalendarTasksTab.REMINDERS -> {
                item {
                  SecurityNoticeCard(
                    icon = Icons.Outlined.NotificationsActive,
                    text = "التذكيرات تعمل محلياً بالكامل داخل التطبيق دون Firebase أو إنترنت أو إشعارات خلفية (لم يُضف WorkManager لعدم وجود اعتماد خارجي مطلوب لهذا النطاق).",
                  )
                }
                if (state.reminders.isEmpty()) {
                  item { Text("لا توجد تذكيرات نشطة للأيام السبعة القادمة.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                  items(state.reminders, key = { it.id }) { rem ->
                    ReminderCard(item = rem, onDismiss = { viewModel.dismissReminder(rem) })
                  }
                }
              }
            }
            item { Spacer(Modifier.height(12.dp)) }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarToolbar(
  state: CalendarTasksUiState,
  onModeChange: (CalendarViewMode) -> Unit,
  onShift: (Int) -> Unit,
  onToday: () -> Unit,
  onToggleExams: (Boolean) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      CalendarViewMode.entries.forEach { mode ->
        FilterChip(
          selected = state.viewMode == mode,
          onClick = { onModeChange(mode) },
          label = { Text(mode.labelAr) },
          modifier = Modifier.testTag("calendar_mode_${mode.name.lowercase()}"),
        )
      }
      if (state.canViewLinkedExams) {
        FilterChip(
          selected = state.showLinkedExams,
          onClick = { onToggleExams(!state.showLinkedExams) },
          label = { Text("إظهار الامتحانات") },
          modifier = Modifier.testTag("toggle_linked_exams"),
        )
      }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      IconButton(onClick = { onShift(-1) }, modifier = Modifier.testTag("calendar_prev")) {
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "الفترة السابقة")
      }
      val heading = when (state.viewMode) {
        CalendarViewMode.MONTH -> CalendarDateUtils.monthTitleAr(state.anchorDateIso)
        CalendarViewMode.WEEK -> {
          val (ws, we) = CalendarDateUtils.weekRangeSatFirst(state.anchorDateIso)
          "$ws ← $we"
        }
        CalendarViewMode.DAY -> CalendarDateUtils.dayTitleAr(state.anchorDateIso)
      }
      Text(heading, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
      TextButton(onClick = onToday, modifier = Modifier.testTag("calendar_today")) { Text("اليوم") }
      IconButton(onClick = { onShift(1) }, modifier = Modifier.testTag("calendar_next")) {
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "الفترة التالية")
      }
    }
  }
}

@Composable
private fun TaskStatsCard(state: CalendarTasksUiState) {
  val st = state.taskStats
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
      StatCell("الكل", st.totalCount)
      StatCell("جديدة", st.newCount)
      StatCell("تنفيذ", st.inProgressCount)
      StatCell("متأخرة", st.overdueCount, highlightError = st.overdueCount > 0)
      StatCell("مكتملة", st.completedCount)
    }
  }
}

@Composable
private fun StatCell(label: String, count: Int, highlightError: Boolean = false) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      "$count",
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = if (highlightError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchoolTaskCard(
  task: SchoolTaskModel,
  todayIso: String,
  actorRole: com.iraqischool.platform.core.model.SchoolRole,
  onEdit: () -> Unit,
  onChangeStatus: (TaskStatus) -> Unit,
  onToggleArchive: () -> Unit,
  onDelete: () -> Unit,
) {
  val overdue = task.isOverdue(todayIso)
  val canEdit = CalendarTasksPermissionRules.canUpdateTaskDetails(actorRole, task.assigneeRole, task.createdByRole)
  val canStatus = CalendarTasksPermissionRules.canUpdateTaskStatus(actorRole, task.assigneeRole, task.createdByRole)
  val canArchive = CalendarTasksPermissionRules.canArchiveTask(actorRole)
  val canDelete = CalendarTasksPermissionRules.canDeleteTask(actorRole)

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(
      1.dp,
      if (overdue) MaterialTheme.colorScheme.error.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier.fillMaxWidth().testTag("task_card_${task.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RoleBadgePill(
          label = task.statusLabelAr(todayIso),
          containerColor = if (overdue) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
          contentColor = if (overdue) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        )
        RoleBadgePill(task.priority.labelAr, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        RoleBadgePill("${task.assigneeName} (${task.assigneeRole.arabicLabel()})")
      }
      Text("الإنشاء: ${task.createdDateIso} • الاستحقاق: ${task.dueDateIso}${task.dueTimeHm?.let { " $it" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      if (task.description.isNotBlank()) {
        Text(task.description, style = MaterialTheme.typography.bodySmall)
      }
      Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (canStatus && task.status != TaskStatus.COMPLETED && !task.isArchived) {
          TextButton(
            onClick = {
              val next = if (task.status == TaskStatus.NEW) TaskStatus.IN_PROGRESS else TaskStatus.COMPLETED
              onChangeStatus(next)
            },
            modifier = Modifier.testTag("task_advance_${task.id}"),
          ) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(if (task.status == TaskStatus.NEW) " بدء التنفيذ" else " إكمال")
          }
        }
        if (canEdit) {
          IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_task_${task.id}")) {
            Icon(Icons.Outlined.Edit, contentDescription = "تعديل المهمة")
          }
        }
        if (canArchive) {
          IconButton(onClick = onToggleArchive) {
            Icon(Icons.Outlined.Archive, contentDescription = if (task.isArchived) "استعادة المهمة" else "أرشفة المهمة")
          }
        }
        if (canDelete) {
          IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_task_${task.id}")) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف المهمة", tint = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }
}

@Composable
private fun ReminderCard(item: LocalReminderItem, onDismiss: () -> Unit) {
  val isOverdue = item.urgency == ReminderUrgency.OVERDUE
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("reminder_card_${item.id}"),
  ) {
    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Icon(
        Icons.Outlined.NotificationsActive,
        contentDescription = null,
        tint = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text("${item.sourceType.labelAr} • ${item.urgency.labelAr} • ${item.targetDateIso}${item.targetTimeHm?.let { " $it" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${item.subtitleAr} • ${CalendarDateUtils.formatReminderOffsetAr(item.reminderMinutesBefore)}", style = MaterialTheme.typography.labelSmall)
      }
      IconButton(onClick = onDismiss, modifier = Modifier.testTag("dismiss_reminder_${item.id}")) {
        Icon(Icons.Outlined.Close, contentDescription = "إغلاق التذكير")
      }
    }
  }
}
