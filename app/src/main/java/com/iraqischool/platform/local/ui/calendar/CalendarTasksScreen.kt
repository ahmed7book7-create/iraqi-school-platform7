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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FiberNew
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.ProgressRing
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardBottomSheetFrame
import com.iraqischool.platform.ui.components.StandardFilterChip
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.StandardSearchField
import com.iraqischool.platform.ui.components.TactileCard
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
  var showEventFiltersSheet by remember { mutableStateOf(false) }
  var showTaskPrioritySheet by remember { mutableStateOf(false) }

  val domain = IraqiThemeTokens.domainColors.dailyFollowup

  val canCreateEvent = remember(state.activeRole) {
    CalendarEventType.entries.any { CalendarTasksPermissionRules.canCreateOrManageEventType(state.activeRole, it) }
  }
  val canCreateTask = remember(state.activeRole, state.staffProfiles) {
    state.staffProfiles.any { CalendarTasksPermissionRules.canAssignTaskTo(state.activeRole, it.role) }
  }

  val activeEventFilterCount =
    (if (state.selectedEventStatus != CalendarEventStatus.ACTIVE) 1 else 0) +
      (if (state.selectedEventType != null) 1 else 0)

  if (showEventFiltersSheet) {
    StandardBottomSheetFrame(
      title = "تصفية الأحداث",
      subtitle = "حدّد حالة الأحداث أو نوعها لتضييق عناصر التقويم المعروضة.",
      onDismissRequest = { showEventFiltersSheet = false },
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f, fill = false)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
          Text(
            text = "حالة الحدث",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          ) {
            StandardFilterChip(
              label = "نشطة",
              selected = state.selectedEventStatus == CalendarEventStatus.ACTIVE,
              onClick = { viewModel.selectEventStatus(CalendarEventStatus.ACTIVE) },
              modifier = Modifier.testTag("calendar_event_status_active"),
            )
            StandardFilterChip(
              label = "مؤرشفة",
              selected = state.selectedEventStatus == CalendarEventStatus.ARCHIVED,
              onClick = { viewModel.selectEventStatus(CalendarEventStatus.ARCHIVED) },
              modifier = Modifier.testTag("calendar_event_status_archived"),
            )
            StandardFilterChip(
              label = "الكل",
              selected = state.selectedEventStatus == null,
              onClick = { viewModel.selectEventStatus(null) },
              modifier = Modifier.testTag("calendar_event_status_all"),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
          Text(
            text = "نوع الحدث",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          ) {
            StandardFilterChip(
              label = "كل الأنواع",
              selected = state.selectedEventType == null,
              onClick = { viewModel.selectEventType(null) },
              modifier = Modifier.testTag("calendar_event_type_all"),
            )
            CalendarEventType.entries.forEach { t ->
              StandardFilterChip(
                label = t.labelAr,
                selected = state.selectedEventType == t,
                onClick = { viewModel.selectEventType(t) },
                modifier = Modifier.testTag("calendar_event_type_${t.name}"),
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = {
            viewModel.selectEventStatus(CalendarEventStatus.ACTIVE)
            viewModel.selectEventType(null)
          },
          enabled = activeEventFilterCount > 0,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("calendar_event_sheet_reset_button"),
        ) {
          Text("مسح الكل")
        }
        Button(
          onClick = { showEventFiltersSheet = false },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("calendar_event_sheet_apply_button"),
        ) {
          Text("عرض النتائج (${state.visibleCalendarItems.size})")
        }
      }
    }
  }

  if (showTaskPrioritySheet) {
    StandardBottomSheetFrame(
      title = "تصفية أولوية المهام",
      subtitle = "اختر أولوية واحدة أو اعرض جميع الأولويات.",
      onDismissRequest = { showTaskPrioritySheet = false },
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f, fill = false)
          .verticalScroll(rememberScrollState()),
      ) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          StandardFilterChip(
            label = "كل الأولويات",
            selected = state.selectedTaskPriority == null,
            onClick = { viewModel.selectTaskPriority(null) },
            modifier = Modifier.testTag("task_priority_chip_all"),
          )
          TaskPriority.entries.forEach { p ->
            StandardFilterChip(
              label = p.labelAr,
              selected = state.selectedTaskPriority == p,
              leadingIcon = Icons.Outlined.Flag,
              onClick = { viewModel.selectTaskPriority(p) },
              modifier = Modifier.testTag("task_priority_chip_${p.name}"),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = { viewModel.selectTaskPriority(null) },
          enabled = state.selectedTaskPriority != null,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("task_priority_sheet_reset_button"),
        ) {
          Text("مسح الكل")
        }
        Button(
          onClick = { showTaskPrioritySheet = false },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("task_priority_sheet_apply_button"),
        ) {
          Text("عرض النتائج (${state.filteredTasks.size})")
        }
      }
    }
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
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                  ) {
                    StandardSearchField(
                      query = state.eventSearchQuery,
                      onQueryChange = viewModel::updateEventSearch,
                      placeholder = "بحث في الأحداث والامتحانات…",
                      testTagPrefix = "calendar_search",
                      modifier = Modifier.weight(1f),
                    )
                    StandardFilterChip(
                      label = "تصفية",
                      selected = activeEventFilterCount > 0,
                      onClick = { showEventFiltersSheet = true },
                      leadingIcon = AppIcons.filter,
                      countText = if (activeEventFilterCount > 0) "$activeEventFilterCount" else null,
                      modifier = Modifier.testTag("calendar_open_event_filters_button"),
                    )
                  }
                }
                if (activeEventFilterCount > 0) {
                  item {
                    LazyRow(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      if (state.selectedEventStatus != CalendarEventStatus.ACTIVE) {
                        val statusLabel = when (state.selectedEventStatus) {
                          CalendarEventStatus.ARCHIVED -> "مؤرشفة"
                          CalendarEventStatus.ACTIVE -> "نشطة"
                          null -> "الكل"
                        }
                        item(key = "evt_active_status") {
                          FilterChip(
                            selected = true,
                            onClick = { viewModel.selectEventStatus(CalendarEventStatus.ACTIVE) },
                            label = { Text("الحالة: $statusLabel") },
                            trailingIcon = {
                              Icon(
                                imageVector = AppIcons.close,
                                contentDescription = "إزالة تصفية الحالة",
                                modifier = Modifier.size(AppComponentSizes.iconSm),
                              )
                            },
                            shape = RoundedCornerShape(AppRadii.small),
                            colors = FilterChipDefaults.filterChipColors(
                              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                              selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier
                              .heightIn(min = AppComponentSizes.chipMinHeight)
                              .testTag("calendar_active_status_chip"),
                          )
                        }
                      }
                      if (state.selectedEventType != null) {
                        val activeType = state.selectedEventType
                        item(key = "evt_active_type") {
                          FilterChip(
                            selected = true,
                            onClick = { viewModel.selectEventType(null) },
                            label = { Text("النوع: ${activeType.labelAr}") },
                            trailingIcon = {
                              Icon(
                                imageVector = AppIcons.close,
                                contentDescription = "إزالة تصفية النوع",
                                modifier = Modifier.size(AppComponentSizes.iconSm),
                              )
                            },
                            shape = RoundedCornerShape(AppRadii.small),
                            colors = FilterChipDefaults.filterChipColors(
                              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                              selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier
                              .heightIn(min = AppComponentSizes.chipMinHeight)
                              .testTag("calendar_active_type_chip"),
                          )
                        }
                      }
                      item(key = "evt_reset_filters") {
                        TextButton(
                          onClick = {
                            viewModel.selectEventStatus(CalendarEventStatus.ACTIVE)
                            viewModel.selectEventType(null)
                          },
                          modifier = Modifier
                            .heightIn(min = AppComponentSizes.minTouchTarget)
                            .testTag("calendar_reset_event_filters_button"),
                        ) {
                          Text("مسح الفلاتر")
                        }
                      }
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
                  StandardSearchField(
                    query = state.taskSearchQuery,
                    onQueryChange = viewModel::updateTaskSearch,
                    placeholder = "بحث في المهام أو المسؤول…",
                    testTagPrefix = "task_search",
                  )
                }
                item {
                  val hasTaskChipFilters =
                    state.taskFilterPreset != TaskFilterPreset.ALL || state.selectedTaskPriority != null
                  LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    items(TaskFilterPreset.entries, key = { it.name }) { preset ->
                      val presetIcon = when (preset) {
                        TaskFilterPreset.ALL -> Icons.Outlined.TaskAlt
                        TaskFilterPreset.OVERDUE -> Icons.Outlined.WarningAmber
                        TaskFilterPreset.ACTIVE -> Icons.Outlined.PendingActions
                        TaskFilterPreset.COMPLETED -> Icons.Outlined.CheckCircle
                        TaskFilterPreset.CANCELLED -> Icons.Outlined.Block
                      }
                      StandardFilterChip(
                        label = preset.labelAr,
                        selected = state.taskFilterPreset == preset,
                        leadingIcon = presetIcon,
                        onClick = { viewModel.selectTaskPreset(preset) },
                        modifier = Modifier.testTag("task_filter_${preset.name.lowercase(Locale.ROOT)}"),
                      )
                    }
                    item(key = "task_priority_trigger") {
                      StandardFilterChip(
                        label = state.selectedTaskPriority?.let { "الأولوية: ${it.labelAr}" } ?: "الأولوية",
                        selected = state.selectedTaskPriority != null,
                        leadingIcon = Icons.Outlined.Flag,
                        countText = if (state.selectedTaskPriority != null) "1" else null,
                        onClick = { showTaskPrioritySheet = true },
                        modifier = Modifier.testTag("task_open_priority_filters_button"),
                      )
                    }
                    if (hasTaskChipFilters) {
                      item(key = "task_reset_filters") {
                        TextButton(
                          onClick = {
                            viewModel.selectTaskPreset(TaskFilterPreset.ALL)
                            viewModel.selectTaskPriority(null)
                          },
                          modifier = Modifier
                            .heightIn(min = AppComponentSizes.minTouchTarget)
                            .testTag("task_reset_filters_button"),
                        ) {
                          Text("مسح الفلاتر")
                        }
                      }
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
                    subtitle = "تشمل مهام المدرسة المتاحة وفق صلاحيات دورك الحالي.",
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
        Icon(AppIcons.previousPeriod, contentDescription = "الفترة السابقة")
      }
      val heading = when (state.viewMode) {
        CalendarViewMode.MONTH -> CalendarDateUtils.monthTitleArOrNull(state.anchorDateIso) ?: "تاريخ غير صالح"
        CalendarViewMode.WEEK -> {
          val range = CalendarDateUtils.weekRangeSatFirstOrNull(state.anchorDateIso)
          if (range != null) "${range.first} – ${range.second}" else "تاريخ غير صالح"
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
        Icon(AppIcons.nextPeriod, contentDescription = "الفترة التالية")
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
