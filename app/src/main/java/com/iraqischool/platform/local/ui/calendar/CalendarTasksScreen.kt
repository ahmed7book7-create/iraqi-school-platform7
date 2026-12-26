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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FiberNew
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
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
import com.iraqischool.platform.core.model.SchoolRole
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
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.ProgressRing
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.TactileCard
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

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
  var pendingDeleteEvent by remember { mutableStateOf<CalendarEventModel?>(null) }
  var showCreateTask by remember { mutableStateOf(false) }
  var editingTask by remember { mutableStateOf<SchoolTaskModel?>(null) }
  var pendingDeleteTask by remember { mutableStateOf<SchoolTaskModel?>(null) }
  var deleteErrorAr by remember { mutableStateOf<String?>(null) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }

  val domain = IraqiThemeTokens.domainColors.dailyFollowup

  val canCreateEvent = remember(state.activeRole) {
    CalendarEventType.entries.any { CalendarTasksPermissionRules.canCreateOrManageEventType(state.activeRole, it) }
  }
  val canCreateTask = remember(state.activeRole, state.staffProfiles) {
    state.staffProfiles.any { CalendarTasksPermissionRules.canAssignTaskTo(state.activeRole, it.role) }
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
              onClick = { dialogErrorAr = null; showCreateEvent = true },
              containerColor = domain.text,
              contentColor = domain.onFilled,
              modifier = Modifier.testTag("add_calendar_event_fab"),
            ) { Icon(Icons.Outlined.Add, contentDescription = "إضافة حدث مدرسي") }
          }
          state.activeTab == CalendarTasksTab.TASKS && canCreateTask -> {
            FloatingActionButton(
              onClick = { dialogErrorAr = null; showCreateTask = true },
              containerColor = domain.text,
              contentColor = domain.onFilled,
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
            modifier = Modifier.testTag("calendar_tab_${tab.name.lowercase(Locale.ROOT)}"),
          )
        }
      }

      Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        if (state.isLoading) {
          StandardLoadingState(message = "جارٍ تحميل التقويم والمهام…")
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = AppComponentSizes.contentMaxWidth).testTag("calendar_tasks_list"),
            contentPadding = PaddingValues(
              start = AppSpacing.screenHorizontal,
              end = AppSpacing.screenHorizontal,
              top = AppSpacing.sm,
              bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
          ) {
            item { PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR) }
            item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }

            if (state.deniedMessageAr != null) {
              item {
                SecurityNoticeCard(icon = Icons.Outlined.Lock, text = state.deniedMessageAr)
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
                    trailingIcon = if (state.eventSearchQuery.isNotBlank()) {
                      {
                        IconButton(onClick = { viewModel.updateEventSearch("") }) {
                          Icon(Icons.Outlined.Clear, contentDescription = "مسح البحث")
                        }
                      }
                    } else {
                      null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadii.input),
                    modifier = Modifier.fillMaxWidth().testTag("calendar_search_input"),
                  )
                }
                item {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                  ) {
                    FilterChip(
                      selected = state.selectedEventStatus == CalendarEventStatus.ACTIVE,
                      onClick = { viewModel.selectEventStatus(CalendarEventStatus.ACTIVE) },
                      label = { Text("نشطة") },
                      modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                    )
                    FilterChip(
                      selected = state.selectedEventStatus == CalendarEventStatus.ARCHIVED,
                      onClick = { viewModel.selectEventStatus(CalendarEventStatus.ARCHIVED) },
                      label = { Text("مؤرشفة") },
                      modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                    )
                    FilterChip(
                      selected = state.selectedEventStatus == null,
                      onClick = { viewModel.selectEventStatus(null) },
                      label = { Text("الكل") },
                      modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                    )
                  }
                }
                item {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                  ) {
                    FilterChip(
                      selected = state.selectedEventType == null,
                      onClick = { viewModel.selectEventType(null) },
                      label = { Text("كل الأنواع") },
                      modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                    )
                    CalendarEventType.entries.forEach { t ->
                      FilterChip(
                        selected = state.selectedEventType == t,
                        onClick = { viewModel.selectEventType(t) },
                        label = { Text(t.labelAr) },
                        modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                      )
                    }
                  }
                }
                val displayed = state.visibleCalendarItems
                item {
                  DomainSectionHeader(
                    title = "أحداث وامتحانات الفترة",
                    icon = Icons.Outlined.CalendarMonth,
                    domainPalette = domain,
                    trailingCountLabel = "${displayed.size} عنصر",
                  )
                }
                if (displayed.isEmpty()) {
                  item {
                    val hasFilters = state.eventSearchQuery.isNotBlank() ||
                      state.selectedEventType != null ||
                      state.selectedEventStatus != CalendarEventStatus.ACTIVE
                    GamifiedEmptyState(
                      title = "لا توجد أحداث أو امتحانات في هذه الفترة",
                      description = if (hasFilters) {
                        "جرّب تعديل عوامل التصفية أو مسح البحث لعرض جميع العناصر."
                      } else {
                        "يمكنك التنقل بين الأشهر أو إضافة حدث مدرسي جديد."
                      },
                      icon = Icons.Outlined.CalendarMonth,
                      domainPalette = domain,
                      actionLabel = when {
                        hasFilters -> "مسح التصفية"
                        canCreateEvent -> "إضافة حدث مدرسي"
                        else -> null
                      },
                      onActionClick = when {
                        hasFilters -> {
                          {
                            viewModel.updateEventSearch("")
                            viewModel.selectEventType(null)
                            viewModel.selectEventStatus(CalendarEventStatus.ACTIVE)
                          }
                        }
                        canCreateEvent -> {
                          { dialogErrorAr = null; showCreateEvent = true }
                        }
                        else -> null
                      },
                    )
                  }
                } else {
                  items(displayed, key = { it.key }) { item ->
                    when (item) {
                      is CalendarDisplayItem.SchoolEventItem -> CalendarEventCard(
                        item = item,
                        actorRole = state.activeRole,
                        isBusy = state.isSaving,
                        onEdit = { dialogErrorAr = null; editingEvent = it },
                        onToggleArchive = { evt, archive -> viewModel.setEventArchived(evt.id, archive) },
                        onDeleteRequest = {
                          deleteErrorAr = null
                          pendingDeleteEvent = it
                        },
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
                    trailingIcon = if (state.taskSearchQuery.isNotBlank()) {
                      {
                        IconButton(onClick = { viewModel.updateTaskSearch("") }) {
                          Icon(Icons.Outlined.Clear, contentDescription = "مسح البحث")
                        }
                      }
                    } else {
                      null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadii.input),
                    modifier = Modifier.fillMaxWidth().testTag("task_search_input"),
                  )
                }
                item {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                  ) {
                    TaskFilterPreset.entries.forEach { preset ->
                      val presetIcon = when (preset) {
                        TaskFilterPreset.ALL -> Icons.Outlined.TaskAlt
                        TaskFilterPreset.OVERDUE -> Icons.Outlined.WarningAmber
                        TaskFilterPreset.ACTIVE -> Icons.Outlined.PendingActions
                        TaskFilterPreset.COMPLETED -> Icons.Outlined.CheckCircle
                        TaskFilterPreset.CANCELLED -> Icons.Outlined.Block
                      }
                      FilterChip(
                        selected = state.taskFilterPreset == preset,
                        onClick = { viewModel.selectTaskPreset(preset) },
                        leadingIcon = {
                          Icon(
                            imageVector = presetIcon,
                            contentDescription = null,
                            modifier = Modifier.size(AppComponentSizes.iconSm),
                          )
                        },
                        label = { Text(preset.labelAr) },
                        modifier = Modifier
                          .heightIn(min = AppComponentSizes.minTouchTarget)
                          .testTag("task_filter_${preset.name.lowercase(Locale.ROOT)}"),
                      )
                    }
                  }
                }
                item {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                  ) {
                    FilterChip(
                      selected = state.selectedTaskPriority == null,
                      onClick = { viewModel.selectTaskPriority(null) },
                      label = { Text("كل الأولويات") },
                      modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                    )
                    TaskPriority.entries.forEach { p ->
                      FilterChip(
                        selected = state.selectedTaskPriority == p,
                        onClick = { viewModel.selectTaskPriority(p) },
                        leadingIcon = {
                          Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            modifier = Modifier.size(AppComponentSizes.iconSm),
                          )
                        },
                        label = { Text(p.labelAr) },
                        modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                      )
                    }
                  }
                }
                val tasks = state.filteredTasks
                item {
                  DomainSectionHeader(
                    title = if (CalendarTasksPermissionRules.canViewAllSchoolTasks(state.activeRole)) {
                      "قائمة مهام المدرسة"
                    } else {
                      "المهام المتاحة لدورك"
                    },
                    subtitle = "نطاق المدرسة الكامل وفق صلاحيات الدور الحالي (ليست مهاماً شخصية فقط)",
                    icon = Icons.Outlined.TaskAlt,
                    domainPalette = domain,
                    trailingCountLabel = "${tasks.size} مهمة",
                  )
                }
                if (tasks.isEmpty()) {
                  item {
                    val hasFilters = state.taskSearchQuery.isNotBlank() ||
                      state.taskFilterPreset != TaskFilterPreset.ALL ||
                      state.selectedTaskPriority != null
                    GamifiedEmptyState(
                      title = "لا توجد مهام مطابقة للتصفية الحالية",
                      description = if (hasFilters) {
                        "جرّب تغيير الفلتر أو مسح عبارة البحث لإظهار المهام."
                      } else {
                        "أنشئ مهمة مدرسية جديدة وأسندها إلى أحد أعضاء الكادر."
                      },
                      icon = Icons.Outlined.TaskAlt,
                      domainPalette = domain,
                      actionLabel = when {
                        hasFilters -> "مسح التصفية"
                        canCreateTask -> "إضافة مهمة جديدة"
                        else -> null
                      },
                      onActionClick = when {
                        hasFilters -> {
                          {
                            viewModel.updateTaskSearch("")
                            viewModel.selectTaskPreset(TaskFilterPreset.ALL)
                            viewModel.selectTaskPriority(null)
                          }
                        }
                        canCreateTask -> {
                          { dialogErrorAr = null; showCreateTask = true }
                        }
                        else -> null
                      },
                    )
                  }
                } else {
                  items(tasks, key = { it.id }) { task ->
                    SchoolTaskCard(
                      task = task,
                      todayIso = state.todayIso,
                      actorRole = state.activeRole,
                      isBusy = state.isSaving,
                      onEdit = { dialogErrorAr = null; editingTask = task },
                      onChangeStatus = { viewModel.updateTaskStatus(task.id, it) },
                      onToggleArchive = { viewModel.setTaskArchived(task.id, !task.isArchived) },
                      onDeleteRequest = {
                        deleteErrorAr = null
                        pendingDeleteTask = task
                      },
                    )
                  }
                }
              }

              CalendarTasksTab.REMINDERS -> {
                item {
                  SecurityNoticeCard(
                    icon = Icons.Outlined.NotificationsActive,
                    text = "التذكيرات تعمل محلياً بالكامل داخل التطبيق دون حاجة للاتصال بالإنترنت أو خدمات خارجية.",
                  )
                }
                if (state.reminders.isEmpty()) {
                  item {
                    GamifiedEmptyState(
                      title = "لا توجد تذكيرات نشطة",
                      description = "لا توجد تذكيرات للأحداث أو المهام خلال الأيام السبعة القادمة.",
                      icon = Icons.Outlined.NotificationsActive,
                      domainPalette = domain,
                    )
                  }
                } else {
                  items(state.reminders, key = { it.id }) { rem ->
                    ReminderCard(item = rem, onDismiss = { viewModel.dismissReminder(rem) })
                  }
                }
              }
            }
            item { Spacer(Modifier.height(AppSpacing.md)) }
          }
        }
      }
    }
  }

  // Dialogs invoked after Scaffold so inline LocalAlertDialogRenderer tests stack cleanly on top.
  if (showCreateEvent) {
    CalendarEventFormDialog(
      existing = null,
      defaultDateIso = state.anchorDateIso,
      actorRole = state.activeRole,
      academicYears = state.academicYears,
      gradeLevels = state.gradeLevels,
      sections = state.sections,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreateEvent = false
          dialogErrorAr = null
        }
      },
      onSave = {
        dialogErrorAr = null
        viewModel.createEvent(
          it,
          onSuccess = {
            showCreateEvent = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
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
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          editingEvent = null
          dialogErrorAr = null
        }
      },
      onSave = {
        dialogErrorAr = null
        viewModel.updateEvent(
          evt.id,
          it,
          onSuccess = {
            editingEvent = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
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
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreateTask = false
          dialogErrorAr = null
        }
      },
      onSave = {
        dialogErrorAr = null
        viewModel.createTask(
          it,
          onSuccess = {
            showCreateTask = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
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
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          editingTask = null
          dialogErrorAr = null
        }
      },
      onSave = {
        dialogErrorAr = null
        viewModel.updateTask(
          task.id,
          it,
          onSuccess = {
            editingTask = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  pendingDeleteEvent?.let { evt ->
    val isRecurring = evt.recurrenceRule != RecurrenceRule.NONE
    val recurrenceSuffix = evt.recurrenceEndDateIso?.let { " حتى $it" } ?: ""
    ConfirmDeleteDialog(
      title = if (isRecurring) "تأكيد حذف سلسلة الحدث المتكرر" else "تأكيد حذف الحدث",
      recordTypeLabel = if (isRecurring) "حدث متكرر (${evt.recurrenceRule.labelAr}$recurrenceSuffix)" else "حدث مدرسي (${evt.eventType.labelAr})",
      recordName = evt.title,
      warningMessage = if (isRecurring) {
        "هذا حدث متكرر (${evt.recurrenceRule.labelAr}$recurrenceSuffix). حذفه سيزيل السلسلة المتكررة بالكامل وليس هذا الموعد فقط، ولا يمكن التراجع عن هذا الإجراء."
      } else {
        "سيُحذف الحدث «${evt.title}» نهائياً من التقويم المدرسي ولا يمكن التراجع عن هذا الإجراء."
      },
      isDeleting = state.isSaving,
      errorMessage = deleteErrorAr,
      warningTone = if (isRecurring) DeleteWarningTone.HIGH_IMPACT else DeleteWarningTone.STANDARD,
      confirmLabel = if (isRecurring) "حذف السلسلة بالكامل" else "حذف",
      dialogTestTag = "calendar_delete_event_dialog",
      confirmButtonTestTag = "confirm_delete_event_button",
      cancelButtonTestTag = "cancel_delete_event_button",
      errorTestTag = "delete_event_error",
      onDismiss = {
        pendingDeleteEvent = null
        deleteErrorAr = null
      },
      onConfirm = {
        deleteErrorAr = null
        viewModel.deleteEvent(
          eventId = evt.id,
          onSuccess = {
            pendingDeleteEvent = null
            deleteErrorAr = null
          },
          onFailure = { err -> deleteErrorAr = err },
        )
      },
    )
  }

  pendingDeleteTask?.let { task ->
    ConfirmDeleteDialog(
      title = "تأكيد حذف المهمة",
      recordTypeLabel = "مهمة مدرسية (${task.priority.labelAr})",
      recordName = task.title,
      warningMessage = "ستُحذف المهمة «${task.title}» نهائياً ولا يمكن التراجع عن هذا الإجراء.",
      isDeleting = state.isSaving,
      errorMessage = deleteErrorAr,
      warningTone = DeleteWarningTone.STANDARD,
      confirmLabel = "حذف",
      dialogTestTag = "calendar_delete_task_dialog",
      confirmButtonTestTag = "confirm_delete_task_button",
      cancelButtonTestTag = "cancel_delete_task_button",
      errorTestTag = "delete_task_error",
      onDismiss = {
        pendingDeleteTask = null
        deleteErrorAr = null
      },
      onConfirm = {
        deleteErrorAr = null
        viewModel.deleteTask(
          taskId = task.id,
          onSuccess = {
            pendingDeleteTask = null
            deleteErrorAr = null
          },
          onFailure = { err -> deleteErrorAr = err },
        )
      },
    )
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
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  TactileCard(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    borderColor = domain.accent.copy(alpha = 0.3f),
    lipColor = domain.lip.copy(alpha = 0.4f),
    contentPadding = AppSpacing.md,
    modifier = Modifier.fillMaxWidth(),
  ) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      CalendarViewMode.entries.forEach { mode ->
        FilterChip(
          selected = state.viewMode == mode,
          onClick = { onModeChange(mode) },
          label = { Text(mode.labelAr) },
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("calendar_mode_${mode.name.lowercase(Locale.ROOT)}"),
        )
      }
      if (state.canViewLinkedExams) {
        FilterChip(
          selected = state.showLinkedExams,
          onClick = { onToggleExams(!state.showLinkedExams) },
          label = { Text("إظهار الامتحانات") },
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("toggle_linked_exams"),
        )
      }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      IconButton(onClick = { onShift(-1) }, modifier = Modifier.testTag("calendar_prev")) {
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "الفترة السابقة")
      }
      val heading = when (state.viewMode) {
        CalendarViewMode.MONTH -> CalendarDateUtils.monthTitleArOrNull(state.anchorDateIso) ?: "تاريخ غير صالح"
        CalendarViewMode.WEEK -> {
          val range = CalendarDateUtils.weekRangeSatFirstOrNull(state.anchorDateIso)
          if (range != null) "${range.first} ← ${range.second}" else "تاريخ غير صالح"
        }
        CalendarViewMode.DAY -> CalendarDateUtils.dayTitleArOrNull(state.anchorDateIso) ?: "تاريخ غير صالح"
      }
      Text(heading, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
      TextButton(
        onClick = onToday,
        modifier = Modifier
          .heightIn(min = AppComponentSizes.minTouchTarget)
          .testTag("calendar_today"),
      ) { Text("اليوم") }
      IconButton(onClick = { onShift(1) }, modifier = Modifier.testTag("calendar_next")) {
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "الفترة التالية")
      }
    }
  }
}

@Composable
private fun TaskStatsCard(state: CalendarTasksUiState) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val st = state.taskStats
  val eligibleTasks = state.tasks.count {
    !it.isArchived && (it.status == TaskStatus.NEW || it.status == TaskStatus.IN_PROGRESS || it.status == TaskStatus.COMPLETED)
  }
  val completedEligible = state.tasks.count { !it.isArchived && it.status == TaskStatus.COMPLETED }

  TactileCard(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    borderColor = domain.accent.copy(alpha = 0.35f),
    lipColor = domain.lip.copy(alpha = 0.45f),
    modifier = Modifier.fillMaxWidth().testTag("task_stats_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      ProgressRing(
        numerator = if (eligibleTasks > 0) completedEligible.toDouble() else null,
        denominator = if (eligibleTasks > 0) eligibleTasks.toDouble() else null,
        size = AppComponentSizes.progressRingSm,
        strokeWidth = 6.dp,
        activeColor = domain.text,
        trackColor = domain.softContainer,
        accessibilityLabel = if (eligibleTasks > 0) {
          "نسبة إكمال المهام المؤهلة: $completedEligible من أصل $eligibleTasks"
        } else {
          "لا توجد مهام مؤهلة بعد"
        },
        modifier = Modifier.testTag("tasks_completion_ring"),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "ملخص مهام المدرسة",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = if (eligibleTasks > 0) {
            "المكتمل: $completedEligible من $eligibleTasks مهمة مؤهلة (مستبعد المؤرشف والملغى)"
          } else {
            "لا توجد مهام مؤهلة مسجلة حالياً"
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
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
  val statusColors = IraqiThemeTokens.statusColors
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      "$count",
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = if (highlightError) statusColors.error else IraqiThemeTokens.domainColors.dailyFollowup.text,
    )
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchoolTaskCard(
  task: SchoolTaskModel,
  todayIso: String,
  actorRole: SchoolRole,
  isBusy: Boolean = false,
  onEdit: () -> Unit,
  onChangeStatus: (TaskStatus) -> Unit,
  onToggleArchive: () -> Unit,
  onDeleteRequest: () -> Unit,
) {
  val statusColors = IraqiThemeTokens.statusColors
  val overdue = task.isOverdue(todayIso)
  val canEdit = CalendarTasksPermissionRules.canUpdateTaskDetails(actorRole, task.assigneeRole, task.createdByRole)
  val canStatus = CalendarTasksPermissionRules.canUpdateTaskStatus(actorRole, task.assigneeRole, task.createdByRole)
  val canArchive = CalendarTasksPermissionRules.canArchiveTask(actorRole)
  val canDelete = CalendarTasksPermissionRules.canDeleteTask(actorRole)

  val (badgeBg, badgeFg, statusIcon) = when {
    overdue -> Triple(statusColors.errorContainer, statusColors.onErrorContainer, Icons.Outlined.WarningAmber)
    task.isArchived -> Triple(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Outlined.Archive)
    task.status == TaskStatus.COMPLETED -> Triple(statusColors.successContainer, statusColors.onSuccessContainer, Icons.Outlined.CheckCircle)
    task.status == TaskStatus.IN_PROGRESS -> Triple(statusColors.infoContainer, statusColors.onInfoContainer, Icons.Outlined.PendingActions)
    task.status == TaskStatus.CANCELLED -> Triple(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Outlined.Block)
    else -> Triple(IraqiThemeTokens.domainColors.dailyFollowup.softContainer, IraqiThemeTokens.domainColors.dailyFollowup.text, Icons.Outlined.FiberNew)
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(
      AppBorderWidth.hairline,
      if (overdue) statusColors.error.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier.fillMaxWidth().testTag("task_card_${task.id}"),
  ) {
    Column(modifier = Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
      Text(task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Surface(
          color = badgeBg,
          shape = RoundedCornerShape(AppRadii.pill),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          ) {
            Icon(imageVector = statusIcon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(AppComponentSizes.iconSm))
            Text(task.statusLabelAr(todayIso), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = badgeFg)
          }
        }
        RoleBadgePill(task.priority.labelAr, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        RoleBadgePill("${task.assigneeName} (${task.assigneeRole.arabicLabel()})")
      }
      Text(
        "الإنشاء: ${task.createdDateIso} • الاستحقاق: ${task.dueDateIso}${task.dueTimeHm?.let { " $it" } ?: ""}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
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
            enabled = !isBusy,
            modifier = Modifier
              .heightIn(min = AppComponentSizes.minTouchTarget)
              .testTag("task_advance_${task.id}"),
          ) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(AppComponentSizes.iconSm))
            Text(if (task.status == TaskStatus.NEW) " بدء التنفيذ" else " إكمال")
          }
        }
        if (canEdit) {
          IconButton(onClick = onEdit, enabled = !isBusy, modifier = Modifier.testTag("edit_task_${task.id}")) {
            Icon(Icons.Outlined.Edit, contentDescription = "تعديل المهمة ${task.title}")
          }
        }
        if (canArchive) {
          IconButton(onClick = onToggleArchive, enabled = !isBusy) {
            Icon(Icons.Outlined.Archive, contentDescription = if (task.isArchived) "استعادة المهمة ${task.title}" else "أرشفة المهمة ${task.title}")
          }
        }
        if (canDelete) {
          IconButton(onClick = onDeleteRequest, enabled = !isBusy, modifier = Modifier.testTag("delete_task_${task.id}")) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف المهمة ${task.title}", tint = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }
}

@Composable
private fun ReminderCard(item: LocalReminderItem, onDismiss: () -> Unit) {
  val statusColors = IraqiThemeTokens.statusColors
  val isOverdue = item.urgency == ReminderUrgency.OVERDUE
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(
      AppBorderWidth.hairline,
      if (isOverdue) statusColors.error else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier.fillMaxWidth().testTag("reminder_card_${item.id}"),
  ) {
    Row(
      modifier = Modifier.padding(AppSpacing.md),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Icon(
        imageVector = if (isOverdue) Icons.Outlined.WarningAmber else Icons.Outlined.NotificationsActive,
        contentDescription = null,
        tint = if (isOverdue) statusColors.error else IraqiThemeTokens.domainColors.dailyFollowup.text,
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
          "${item.sourceType.labelAr} • ${item.urgency.labelAr} • ${item.targetDateIso}${item.targetTimeHm?.let { " $it" } ?: ""}",
          style = MaterialTheme.typography.bodySmall,
          color = if (isOverdue) statusColors.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          "${item.subtitleAr} • ${CalendarDateUtils.formatReminderOffsetAr(item.reminderMinutesBefore)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IconButton(onClick = onDismiss, modifier = Modifier.testTag("dismiss_reminder_${item.id}")) {
        Icon(Icons.Outlined.Close, contentDescription = "إغلاق التذكير")
      }
    }
  }
}
