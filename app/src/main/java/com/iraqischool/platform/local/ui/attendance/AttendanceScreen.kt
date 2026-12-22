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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.iraqischool.platform.local.model.AttendanceStats
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill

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

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.ATTENDANCE_ABSENCE, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.ATTENDANCE_ABSENCE, ModuleAction.UPDATE)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.ATTENDANCE_ABSENCE, ModuleAction.DELETE)

  if (showCreate) {
    RecordAttendanceDialog(
      sections = state.sections,
      students = state.students,
      onDismiss = { showCreate = false },
      onSave = { secId, stdId, date, status, note ->
        showCreate = false
        viewModel.recordAttendance(secId, stdId, date, status, note)
      },
    )
  }

  editing?.let { rec ->
    EditAttendanceDialog(
      existing = rec,
      onDismiss = { editing = null },
      onSave = { status, note ->
        editing = null
        viewModel.updateRecord(rec.id, status, note)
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
          onClick = { showCreate = true },
          modifier = Modifier.testTag("add_attendance_fab"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = "تسجيل حضور جديد")
        }
      }
    },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item { PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR) }
        item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }

        if (state.isLoading) {
          item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (state.deniedMessageAr != null) {
          item {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = MaterialTheme.shapes.large,
              modifier = Modifier.fillMaxWidth().testTag("attendance_access_denied"),
            ) {
              Text(
                text = state.deniedMessageAr,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
              )
            }
          }
        } else {
          item { AttendanceStatsCard(state.stats) }
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearch,
                placeholder = { Text("بحث باسم الطالب أو الرمز…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("attendance_search_input"),
              )
              OutlinedTextField(
                value = state.dateFilterIso,
                onValueChange = viewModel::updateDateFilter,
                placeholder = { Text("YYYY-MM-DD") },
                singleLine = true,
                modifier = Modifier.weight(0.65f).testTag("attendance_date_filter_input"),
              )
            }
          }
          item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(selected = state.statusFilter == null, onClick = { viewModel.selectStatusFilter(null) }, label = { Text("كل الحالات") })
              AttendanceStatus.entries.forEach { st ->
                FilterChip(
                  selected = state.statusFilter == st,
                  onClick = { viewModel.selectStatusFilter(st) },
                  label = { Text(st.labelAr) },
                )
              }
            }
          }
          item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(selected = state.sectionFilterId == null, onClick = { viewModel.selectSectionFilter(null) }, label = { Text("كل الشعب") })
              state.sections.forEach { sec ->
                FilterChip(
                  selected = state.sectionFilterId == sec.id,
                  onClick = { viewModel.selectSectionFilter(sec.id) },
                  label = { Text(sec.displayLabel) },
                )
              }
            }
          }

          val list = state.filteredRecords
          if (list.isEmpty()) {
            item {
              Text(
                text = "لا توجد سجلات حضور مطابقة لمعايير التصفية الحالية.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 20.dp),
              )
            }
          } else {
            items(list, key = { it.id }) { rec ->
              AttendanceRowCard(
                record = rec,
                canUpdate = canUpdate,
                canDelete = canDelete,
                onEdit = { editing = rec },
                onDelete = { viewModel.deleteRecord(rec.id) },
              )
            }
          }
        }
        item { Spacer(Modifier.height(8.dp)) }
      }
    }
  }
}

@Composable
private fun AttendanceStatsCard(stats: AttendanceStats) {
  Surface(
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    modifier = Modifier.fillMaxWidth().testTag("attendance_stats_card"),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = "إحصاءات المواظبة (${stats.totalRecords} سجل)",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "حاضر: ${stats.presentCount} • متأخر: ${stats.lateCount} • غائب: ${stats.absentCount} • إجازة: ${stats.excusedCount}",
        style = MaterialTheme.typography.bodySmall,
      )
      Text(
        text = "نسبة الحضور (تشمل المتأخرين): ${stats.attendanceRatePercent}% • نسبة الغياب: ${stats.absenceRatePercent}%",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun AttendanceRowCard(
  record: AttendanceRecordModel,
  canUpdate: Boolean,
  canDelete: Boolean,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val (bg, fg) = when (record.status) {
    AttendanceStatus.PRESENT -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    AttendanceStatus.ABSENT -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    AttendanceStatus.LATE -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    AttendanceStatus.EXCUSED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("attendance_card_${record.studentCode}_${record.attendanceDateIso}"),
  ) {
    Row(
      modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(record.studentName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
          RoleBadgePill(record.status.labelAr, containerColor = bg, contentColor = fg)
        }
        Text("${record.attendanceDateIso} • ${record.sectionDisplayLabel} • ${record.studentCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (record.note.isNotBlank()) {
          Text("ملاحظة: ${record.note}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      if (canUpdate) {
        IconButton(onClick = onEdit) {
          Icon(Icons.Outlined.Edit, contentDescription = "تعديل", modifier = Modifier.size(20.dp))
        }
      }
      if (canDelete) {
        IconButton(onClick = onDelete) {
          Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
        }
      }
    }
  }
}
