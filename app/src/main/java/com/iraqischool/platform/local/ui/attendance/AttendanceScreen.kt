package com.iraqischool.platform.local.ui.attendance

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
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.Add
import com.iraqischool.platform.local.ui.UnifiedArabicDateField
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAddAlt1
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.iraqischool.platform.local.model.AttendanceRecordModel
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceScreen(
  state: AttendanceUiState,
  onBackClick: () -> Unit,
  viewModel: AttendanceViewModel,
) {
  BackHandler(onBack = onBackClick)
  var showCreate by remember { mutableStateOf(false) }
  var editing by remember { mutableStateOf<AttendanceRecordModel?>(null) }
  var pendingDelete by remember { mutableStateOf<AttendanceRecordModel?>(null) }
  var deleteErrorAr by remember { mutableStateOf<String?>(null) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }

  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val statusColors = IraqiThemeTokens.statusColors

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.ATTENDANCE_ABSENCE, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.ATTENDANCE_ABSENCE, ModuleAction.UPDATE)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.ATTENDANCE_ABSENCE, ModuleAction.DELETE)

  val exactDate = state.dateFilterIso.trim().takeIf { LocalDateValidator.isValidIsoDate(it) }
  val selectedSection = state.sections.firstOrNull { it.id == state.sectionFilterId }
  val exactSessionSelected = selectedSection != null && exactDate != null

  val sectionActiveStudents = remember(state.students, selectedSection) {
    if (selectedSection == null) {
      emptyList()
    } else {
      state.students.filter {
        it.sectionId == selectedSection.id &&
          !it.isArchived &&
          it.enrollmentStatus == StudentEnrollmentStatus.ACTIVE
      }
    }
  }
  val recordedStudentIdsForSession = remember(state.records, selectedSection, exactDate) {
    if (selectedSection == null || exactDate == null) {
      emptySet()
    } else {
      state.records
        .filter { it.sectionId == selectedSection.id && it.attendanceDateIso == exactDate }
        .map { it.studentId }
        .toSet()
    }
  }
  val sessionRecordedCount = remember(sectionActiveStudents, recordedStudentIdsForSession) {
    sectionActiveStudents.count { it.id in recordedStudentIdsForSession }
  }
  val unrecordedStudents = remember(sectionActiveStudents, recordedStudentIdsForSession, state.searchQuery) {
    val q = state.searchQuery.trim()
    sectionActiveStudents.filter { std ->
      std.id !in recordedStudentIdsForSession && (
        q.isEmpty() ||
          std.fullName.contains(q, ignoreCase = true) ||
          std.studentCode.contains(q, ignoreCase = true)
        )
    }
  }
  val sessionUnrecordedTotal = (sectionActiveStudents.size - sessionRecordedCount).coerceAtLeast(0)

  val availableDates = remember(state.records) {
    state.records.map { it.attendanceDateIso }.distinct().sortedDescending().take(6)
  }

  val hasActiveFilters = state.searchQuery.isNotBlank() ||
    state.sectionFilterId != null ||
    state.dateFilterIso.isNotBlank() ||
    state.statusFilter != null

  val scopeLabel = buildString {
    append(selectedSection?.displayLabel ?: "كل الشعب")
    append(" • ")
    append(
      when {
        exactDate != null -> exactDate
        state.dateFilterIso.isNotBlank() -> "بحث بتاريخ: ${state.dateFilterIso.trim()}"
        else -> "كل التواريخ"
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = { PlatformTopBar(title = "الحضور والغياب", onBackClick = onBackClick) },
    floatingActionButton = {
      if (canCreate && state.deniedMessageAr == null) {
        FloatingActionButton(
          onClick = { dialogErrorAr = null; showCreate = true },
          containerColor = domain.text,
          contentColor = domain.onFilled,
          modifier = Modifier.testTag("add_attendance_fab"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = "تسجيل حضور جديد")
        }
      }
    },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = AppComponentSizes.contentMaxWidth),
        contentPadding = PaddingValues(
          start = AppSpacing.screenHorizontal,
          end = AppSpacing.screenHorizontal,
          top = AppSpacing.sm,
          bottom = 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
      ) {
        item { PersistentDemoDisclaimerBanner(LocalSessionManager.LOCAL_MODE_DISCLOSURE_AR) }
        item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }

        if (state.isLoading) {
          item { StandardLoadingState(message = "جارٍ تحميل سجلات الحضور…") }
        } else if (state.deniedMessageAr != null) {
          item {
            Surface(
              color = statusColors.restrictedContainer,
              shape = RoundedCornerShape(AppRadii.card),
              border = BorderStroke(AppBorderWidth.hairline, statusColors.restricted.copy(alpha = 0.35f)),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("attendance_access_denied"),
            ) {
              Row(
                modifier = Modifier.padding(AppSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Lock,
                  contentDescription = null,
                  tint = statusColors.onRestrictedContainer,
                  modifier = Modifier.size(AppComponentSizes.iconLg),
                )
                Text(
                  text = state.deniedMessageAr,
                  color = statusColors.onRestrictedContainer,
                  style = MaterialTheme.typography.bodyMedium,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        } else {
          item {
            AttendanceSessionSummaryCard(
              stats = state.stats,
              sessionScopeLabel = scopeLabel,
              exactSessionSelected = exactSessionSelected,
              sectionActiveCount = sectionActiveStudents.size,
              sessionRecordedCount = sessionRecordedCount,
              sessionUnrecordedCount = sessionUnrecordedTotal,
            )
          }

          item {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = RoundedCornerShape(AppRadii.card),
              border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                  OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::updateSearch,
                    placeholder = { Text("بحث باسم الطالب أو الرمز…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = if (state.searchQuery.isNotBlank()) {
                      {
                        IconButton(onClick = { viewModel.updateSearch("") }) {
                          Icon(Icons.Outlined.Clear, contentDescription = "مسح البحث")
                        }
                      }
                    } else {
                      null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadii.input),
                    modifier = Modifier.weight(1f).testTag("attendance_search_input"),
                  )
                }

                UnifiedArabicDateField(
                  value = state.dateFilterIso,
                  onValueChange = viewModel::updateDateFilter,
                  label = "تصفية حسب التاريخ",
                  isOptional = true,
                  placeholder = "كل التواريخ",
                  fieldTestTag = "attendance_date_filter_input",
                )

                if (availableDates.isNotEmpty()) {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                  ) {
                    FilterChip(
                      selected = state.dateFilterIso.isBlank(),
                      onClick = { viewModel.updateDateFilter("") },
                      label = { Text("كل التواريخ") },
                      modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                    )
                    availableDates.forEach { dateIso ->
                      FilterChip(
                        selected = state.dateFilterIso.trim() == dateIso,
                        onClick = { viewModel.updateDateFilter(dateIso) },
                        label = { Text(dateIso) },
                        modifier = Modifier
                          .heightIn(min = AppComponentSizes.minTouchTarget)
                          .testTag("attendance_quick_date_$dateIso"),
                      )
                    }
                  }
                }

                Text(
                  text = "الشعبة الدراسية",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                  verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                  FilterChip(
                    selected = state.sectionFilterId == null,
                    onClick = { viewModel.selectSectionFilter(null) },
                    leadingIcon = {
                      Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        modifier = Modifier.size(AppComponentSizes.iconSm),
                      )
                    },
                    label = { Text("كل الشعب") },
                    modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                  )
                  state.sections.forEach { sec ->
                    FilterChip(
                      selected = state.sectionFilterId == sec.id,
                      onClick = { viewModel.selectSectionFilter(sec.id) },
                      label = { Text(sec.displayLabel) },
                      modifier = Modifier
                        .heightIn(min = AppComponentSizes.minTouchTarget)
                        .testTag("attendance_section_chip_${sec.id}"),
                    )
                  }
                }

                Text(
                  text = "تصفية حسب الحالة",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                  verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                  FilterChip(
                    selected = state.statusFilter == null,
                    onClick = { viewModel.selectStatusFilter(null) },
                    label = { Text("كل الحالات") },
                    modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                  )
                  AttendanceStatus.entries.forEach { st ->
                    val visual = attendanceStatusVisual(st)
                    FilterChip(
                      selected = state.statusFilter == st,
                      onClick = { viewModel.selectStatusFilter(st) },
                      leadingIcon = {
                        Icon(
                          imageVector = visual.icon,
                          contentDescription = null,
                          modifier = Modifier.size(AppComponentSizes.iconSm),
                        )
                      },
                      label = { Text(st.labelAr) },
                      modifier = Modifier
                        .heightIn(min = AppComponentSizes.minTouchTarget)
                        .testTag("attendance_status_chip_${st.name}"),
                    )
                  }
                }
              }
            }
          }

          if (canCreate && exactDate != null && selectedSection != null && unrecordedStudents.isNotEmpty()) {
            item {
              DomainSectionHeader(
                title = "رصد سريع للطلاب غير المسجلين",
                subtitle = "اختر حالة كل طالب مباشرة لحفظها فوراً بتاريخ $exactDate",
                icon = Icons.Outlined.PersonAddAlt1,
                domainPalette = domain,
                trailingCountLabel = "${unrecordedStudents.size} غير مسجل",
              )
            }
            items(unrecordedStudents, key = { "unrec_${it.id}" }) { student ->
              UnrecordedStudentQuickRow(
                student = student,
                isSaving = state.isSaving,
                onQuickRecord = { status ->
                  viewModel.recordAttendance(
                    sectionId = selectedSection.id,
                    studentId = student.id,
                    dateIso = exactDate,
                    status = status,
                    note = "",
                  )
                },
              )
            }
          }

          val list = state.filteredRecords
          item {
            DomainSectionHeader(
              title = "سجلات الحضور المسجلة",
              subtitle = scopeLabel,
              icon = Icons.AutoMirrored.Outlined.FactCheck,
              domainPalette = domain,
              trailingCountLabel = "${list.size} سجل",
            )
          }

          if (list.isEmpty()) {
            item {
              GamifiedEmptyState(
                title = if (hasActiveFilters) "لا توجد سجلات مطابقة" else "لا توجد سجلات حضور بعد",
                description = if (hasActiveFilters) {
                  "جرّب تعديل التاريخ أو الشعبة أو الحالة أو مسح عوامل التصفية لعرض السجلات."
                } else {
                  "ابدأ بتسجيل حضور وغياب الطلاب لهذه المدرسة لبناء سجل مواظبة دقيق."
                },
                icon = Icons.AutoMirrored.Outlined.FactCheck,
                domainPalette = domain,
                actionLabel = when {
                  hasActiveFilters -> "مسح عوامل التصفية"
                  canCreate -> "تسجيل حضور جديد"
                  else -> null
                },
                onActionClick = when {
                  hasActiveFilters -> {
                    {
                      viewModel.updateSearch("")
                      viewModel.updateDateFilter("")
                      viewModel.selectSectionFilter(null)
                      viewModel.selectStatusFilter(null)
                    }
                  }
                  canCreate -> {
                    { dialogErrorAr = null; showCreate = true }
                  }
                  else -> null
                },
              )
            }
          } else {
            items(list, key = { it.id }) { rec ->
              AttendanceRowCard(
                record = rec,
                canUpdate = canUpdate,
                canDelete = canDelete,
                isBusy = state.isSaving,
                onEdit = { dialogErrorAr = null; editing = rec },
                onDeleteRequest = {
                  deleteErrorAr = null
                  pendingDelete = rec
                },
              )
            }
          }
        }
        item { Spacer(Modifier.height(AppSpacing.sm)) }
      }
    }
  }

  if (showCreate) {
    RecordAttendanceDialog(
      sections = state.sections,
      students = state.students,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      initialSectionId = state.sectionFilterId,
      initialDateIso = exactDate ?: availableDates.firstOrNull() ?: "2026-12-21",
      onDismiss = {
        if (!state.isSaving) {
          showCreate = false
          dialogErrorAr = null
        }
      },
      onSave = { secId, stdId, date, status, note ->
        dialogErrorAr = null
        viewModel.recordAttendance(
          secId,
          stdId,
          date,
          status,
          note,
          onSuccess = {
            showCreate = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  editing?.let { rec ->
    EditAttendanceDialog(
      existing = rec,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          editing = null
          dialogErrorAr = null
        }
      },
      onSave = { status, note ->
        dialogErrorAr = null
        viewModel.updateRecord(
          rec.id,
          status,
          note,
          onSuccess = {
            editing = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  pendingDelete?.let { rec ->
    ConfirmDeleteDialog(
      title = "تأكيد حذف سجل الحضور",
      recordTypeLabel = "سجل حضور يومي",
      recordName = "${rec.studentName} — ${rec.attendanceDateIso} (${rec.status.labelAr})",
      warningMessage = "سيُحذف سجل الحضور المحدد نهائياً ولا يمكن التراجع عن هذا الإجراء.",
      isDeleting = state.isSaving,
      errorMessage = deleteErrorAr,
      warningTone = DeleteWarningTone.STANDARD,
      confirmLabel = "حذف",
      dialogTestTag = "attendance_delete_dialog",
      confirmButtonTestTag = "attendance_confirm_delete_button",
      cancelButtonTestTag = "attendance_cancel_delete_button",
      errorTestTag = "attendance_delete_error",
      onDismiss = {
        pendingDelete = null
        deleteErrorAr = null
      },
      onConfirm = {
        deleteErrorAr = null
        viewModel.deleteRecord(
          recordId = rec.id,
          onSuccess = {
            pendingDelete = null
            deleteErrorAr = null
          },
          onFailure = { err -> deleteErrorAr = err },
        )
      },
    )
  }
}

@Composable
private fun AttendanceRowCard(
  record: AttendanceRecordModel,
  canUpdate: Boolean,
  canDelete: Boolean,
  isBusy: Boolean,
  onEdit: () -> Unit,
  onDeleteRequest: () -> Unit,
) {
  val visual = attendanceStatusVisual(record.status)
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.medium),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("attendance_card_${record.studentCode}_${record.attendanceDateIso}"),
  ) {
    Row(
      modifier = Modifier.padding(start = AppSpacing.md, end = AppSpacing.xs, top = AppSpacing.sm, bottom = AppSpacing.sm),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = record.studentName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = false),
          )
          AttendanceStatusBadge(record.status)
        }
        Text(
          text = "${record.attendanceDateIso} • ${record.sectionDisplayLabel} • ${record.studentCode}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (record.note.isNotBlank()) {
          Surface(
            color = visual.container.copy(alpha = 0.45f),
            shape = RoundedCornerShape(AppRadii.extraSmall),
          ) {
            Text(
              text = "ملاحظة: ${record.note}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 2.dp),
            )
          }
        }
      }
      if (canUpdate) {
        IconButton(
          onClick = onEdit,
          enabled = !isBusy,
          modifier = Modifier.testTag("attendance_edit_${record.studentCode}_${record.attendanceDateIso}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Edit,
            contentDescription = "تعديل سجل ${record.studentName}",
            modifier = Modifier.size(AppComponentSizes.iconMd),
          )
        }
      }
      if (canDelete) {
        IconButton(
          onClick = onDeleteRequest,
          enabled = !isBusy,
          modifier = Modifier.testTag("attendance_delete_${record.studentCode}_${record.attendanceDateIso}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = "حذف سجل حضور ${record.studentName} بتاريخ ${record.attendanceDateIso}",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(AppComponentSizes.iconMd),
          )
        }
      }
    }
  }
}
