package com.iraqischool.platform.local.ui.teachers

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
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.RestoreFromTrash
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
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.TeacherModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherManagementScreen(
  state: TeacherManagementUiState,
  onBackClick: () -> Unit,
  viewModel: TeacherManagementViewModel,
) {
  BackHandler(onBack = onBackClick)
  var showCreate by remember { mutableStateOf(false) }
  var editing by remember { mutableStateOf<TeacherModel?>(null) }
  var assigningTo by remember { mutableStateOf<TeacherModel?>(null) }

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.TEACHER_MANAGEMENT, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.TEACHER_MANAGEMENT, ModuleAction.UPDATE)
  val canArchive = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.TEACHER_MANAGEMENT, ModuleAction.ARCHIVE)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.TEACHER_MANAGEMENT, ModuleAction.DELETE)

  if (showCreate || editing != null) {
    TeacherFormDialog(
      existing = editing,
      onDismiss = { showCreate = false; editing = null },
      onSave = { code, name, spec, phone, email, hire, status ->
        val target = editing
        showCreate = false; editing = null
        if (target == null) viewModel.createTeacher(code, name, spec, phone, email, hire, status)
        else viewModel.updateTeacher(target.id, code, name, spec, phone, email, hire, status)
      },
    )
  }

  assigningTo?.let { teacher ->
    AssignTeacherDialog(
      teacher = teacher,
      years = state.academicYears,
      sections = state.sections,
      subjects = state.subjects,
      onDismiss = { assigningTo = null },
      onAssign = { yId, secId, subjId, periods ->
        assigningTo = null
        viewModel.assignTeacher(yId, teacher.id, secId, subjId, periods)
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = { PlatformTopBar(title = "إدارة المعلمين", onBackClick = onBackClick) },
    floatingActionButton = {
      if (canCreate && state.deniedMessageAr == null) {
        FloatingActionButton(
          onClick = { showCreate = true },
          modifier = Modifier.testTag("add_teacher_fab"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = "إضافة معلم")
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
              modifier = Modifier.fillMaxWidth().testTag("teachers_access_denied"),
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
          item {
            OutlinedTextField(
              value = state.searchQuery,
              onValueChange = viewModel::updateSearch,
              placeholder = { Text("بحث بالاسم أو الرمز الوظيفي أو الاختصاص…") },
              leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("teacher_search_input"),
            )
          }
          item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(
                selected = state.statusFilter == null,
                onClick = { viewModel.selectStatusFilter(null) },
                label = { Text("الكل") },
              )
              TeacherEmploymentStatus.entries.forEach { st ->
                FilterChip(
                  selected = state.statusFilter == st,
                  onClick = { viewModel.selectStatusFilter(st) },
                  label = { Text(st.labelAr) },
                )
              }
              FilterChip(
                selected = state.showArchived,
                onClick = viewModel::toggleShowArchived,
                label = { Text("إظهار المؤرشف") },
              )
            }
          }
          val list = state.filteredTeachers
          if (list.isEmpty()) {
            item {
              Text(
                text = "لا توجد سجلات معلمين مطابقة للبحث أو التصفية.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
              )
            }
          } else {
            items(list, key = { it.id }) { t ->
              TeacherCard(
                teacher = t,
                canUpdate = canUpdate,
                canArchive = canArchive,
                canDelete = canDelete,
                onEdit = { editing = t },
                onAssign = { assigningTo = t },
                onRemoveAssignment = viewModel::removeAssignment,
                onToggleArchive = { viewModel.setTeacherArchived(t.id, !t.isArchived) },
                onDelete = { viewModel.deleteTeacher(t.id) },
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
private fun TeacherCard(
  teacher: TeacherModel,
  canUpdate: Boolean,
  canArchive: Boolean,
  canDelete: Boolean,
  onEdit: () -> Unit,
  onAssign: () -> Unit,
  onRemoveAssignment: (String) -> Unit,
  onToggleArchive: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    color = if (teacher.isArchived) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("teacher_card_${teacher.employeeCode}"),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
          Text(teacher.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          Text("${teacher.specialization} • الرمز: ${teacher.employeeCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          if (teacher.phone.isNotBlank()) {
            Text("الهاتف: ${teacher.phone}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
        RoleBadgePill(if (teacher.isArchived) "مؤرشف" else teacher.employmentStatus.labelAr)
      }

      if (teacher.assignments.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          teacher.assignments.forEach { asg ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.small) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${asg.subjectNameAr} • ${asg.sectionDisplayLabel} (${asg.weeklyPeriods} حصص)",
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.weight(1f),
                )
                if (canUpdate) {
                  IconButton(onClick = { onRemoveAssignment(asg.id) }) {
                    Icon(Icons.Outlined.Close, contentDescription = "إلغاء الإسناد", modifier = Modifier.size(16.dp))
                  }
                }
              }
            }
          }
        }
      }

      if (canUpdate || canArchive || canDelete) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (canUpdate && !teacher.isArchived) {
            TextButton(onClick = onAssign) {
              Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
              Text("  إسناد شعبة")
            }
          }
          Spacer(Modifier.weight(1f))
          if (canUpdate) {
            IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = "تعديل", modifier = Modifier.size(20.dp)) }
          }
          if (canArchive) {
            IconButton(onClick = onToggleArchive) {
              Icon(
                if (teacher.isArchived) Icons.Outlined.RestoreFromTrash else Icons.Outlined.Archive,
                contentDescription = if (teacher.isArchived) "استعادة" else "أرشفة",
                modifier = Modifier.size(20.dp),
              )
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
  }
}
