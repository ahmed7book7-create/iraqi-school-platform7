package com.iraqischool.platform.local.ui.students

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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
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
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentManagementScreen(
  state: StudentManagementUiState,
  onBackClick: () -> Unit,
  viewModel: StudentManagementViewModel,
) {
  BackHandler(onBack = onBackClick)
  var showCreate by remember { mutableStateOf(false) }
  var editing by remember { mutableStateOf<StudentModel?>(null) }
  var transferring by remember { mutableStateOf<StudentModel?>(null) }

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.UPDATE)
  val canArchive = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.ARCHIVE)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.DELETE)

  if (showCreate || editing != null) {
    StudentFormDialog(
      existing = editing,
      sections = state.sections,
      onDismiss = { showCreate = false; editing = null },
      onSave = { sectionId, code, name, gender, dob, gName, gPhone, addr, status, notes ->
        val target = editing
        showCreate = false; editing = null
        if (target == null) {
          viewModel.createStudent(sectionId, code, name, gender, dob, gName, gPhone, addr, status, notes)
        } else {
          viewModel.updateStudent(target.id, sectionId, code, name, gender, dob, gName, gPhone, addr, status, notes)
        }
      },
    )
  }

  transferring?.let { student ->
    TransferStudentDialog(
      student = student,
      sections = state.sections,
      onDismiss = { transferring = null },
      onTransfer = { targetSecId ->
        transferring = null
        viewModel.transferStudent(student.id, targetSecId)
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = { PlatformTopBar(title = "إدارة الطلاب", onBackClick = onBackClick) },
    floatingActionButton = {
      if (canCreate && state.deniedMessageAr == null) {
        FloatingActionButton(
          onClick = { showCreate = true },
          modifier = Modifier.testTag("add_student_fab"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = "تسجيل طالب جديد")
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
              modifier = Modifier.fillMaxWidth().testTag("students_access_denied"),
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
              placeholder = { Text("بحث باسم الطالب أو الرقم المدرسي أو ولي الأمر…") },
              leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("student_search_input"),
            )
          }
          item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(
                selected = state.gradeFilterId == null,
                onClick = { viewModel.selectGradeFilter(null) },
                label = { Text("كل الصفوف") },
              )
              state.gradeLevels.forEach { g ->
                FilterChip(
                  selected = state.gradeFilterId == g.id,
                  onClick = { viewModel.selectGradeFilter(g.id) },
                  label = { Text(g.nameAr) },
                )
              }
            }
          }
          item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(
                selected = state.statusFilter == null,
                onClick = { viewModel.selectStatusFilter(null) },
                label = { Text("كل الحالات") },
              )
              StudentEnrollmentStatus.entries.forEach { st ->
                FilterChip(
                  selected = state.statusFilter == st,
                  onClick = { viewModel.selectStatusFilter(st) },
                  label = { Text(st.labelAr) },
                )
              }
              FilterChip(
                selected = state.showArchived,
                onClick = viewModel::toggleShowArchived,
                label = { Text("المؤرشف") },
              )
            }
          }

          val list = state.filteredStudents
          if (list.isEmpty()) {
            item {
              Text(
                text = "لا توجد سجلات طلاب مطابقة لمعايير البحث الحالية.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
              )
            }
          } else {
            item {
              Text(
                text = "إجمالي النتائج: ${list.size} طالب",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            items(list, key = { it.id }) { student ->
              StudentCard(
                student = student,
                canUpdate = canUpdate,
                canArchive = canArchive,
                canDelete = canDelete,
                onEdit = { editing = student },
                onTransfer = { transferring = student },
                onToggleArchive = { viewModel.setStudentArchived(student.id, !student.isArchived) },
                onDelete = { viewModel.deleteStudent(student.id) },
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
private fun StudentCard(
  student: StudentModel,
  canUpdate: Boolean,
  canArchive: Boolean,
  canDelete: Boolean,
  onEdit: () -> Unit,
  onTransfer: () -> Unit,
  onToggleArchive: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    color = if (student.isArchived) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("student_card_${student.studentCode}"),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
          Text(student.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          Text("${student.sectionDisplayLabel} • الرقم: ${student.studentCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text("ولي الأمر: ${student.guardianName}${student.guardianPhone.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RoleBadgePill(if (student.isArchived) "مؤرشف" else student.enrollmentStatus.labelAr)
      }
      if (student.address.isNotBlank() || student.notes.isNotBlank()) {
        Text(
          text = listOfNotNull(student.address.takeIf { it.isNotBlank() }, student.notes.takeIf { it.isNotBlank() }).joinToString(" • "),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (canUpdate || canArchive || canDelete) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (canUpdate && !student.isArchived) {
            TextButton(onClick = onTransfer) {
              Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
              Text("  نقل شعبة")
            }
          }
          Spacer(Modifier.weight(1f))
          if (canUpdate) {
            IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = "تعديل", modifier = Modifier.size(20.dp)) }
          }
          if (canArchive) {
            IconButton(onClick = onToggleArchive) {
              Icon(
                if (student.isArchived) Icons.Outlined.RestoreFromTrash else Icons.Outlined.Archive,
                contentDescription = if (student.isArchived) "استعادة" else "أرشفة",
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
