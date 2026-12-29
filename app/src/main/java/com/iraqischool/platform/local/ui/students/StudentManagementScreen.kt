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
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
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
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentManagementScreen(
  state: StudentManagementUiState,
  onBackClick: () -> Unit,
  viewModel: StudentManagementViewModel,
  onOpenAcademicProfile: ((StudentModel) -> Unit)? = null,
) {
  BackHandler(onBack = onBackClick)
  var showCreate by remember { mutableStateOf(false) }
  var editing by remember { mutableStateOf<StudentModel?>(null) }
  var transferring by remember { mutableStateOf<StudentModel?>(null) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }
  var pendingDeleteStudent by remember { mutableStateOf<StudentModel?>(null) }
  var deleteErrorAr by remember { mutableStateOf<String?>(null) }

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.UPDATE)
  val canArchive = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.ARCHIVE)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.DELETE)
  val domain = IraqiThemeTokens.domainColors.academicSchool

  if (showCreate || editing != null) {
    val target = editing
    StudentFormDialog(
      existing = target,
      sections = state.sections,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreate = false
          editing = null
          dialogErrorAr = null
        }
      },
      onSave = { sectionId, code, name, gender, dob, gName, gPhone, addr, status, notes ->
        dialogErrorAr = null
        val onOk = {
          showCreate = false
          editing = null
          dialogErrorAr = null
        }
        val onErr: (String) -> Unit = { err -> dialogErrorAr = err }
        if (target == null) {
          viewModel.createStudent(sectionId, code, name, gender, dob, gName, gPhone, addr, status, notes, onSuccess = onOk, onFailure = onErr)
        } else {
          viewModel.updateStudent(target.id, sectionId, code, name, gender, dob, gName, gPhone, addr, status, notes, onSuccess = onOk, onFailure = onErr)
        }
      },
    )
  }

  transferring?.let { student ->
    TransferStudentDialog(
      student = student,
      sections = state.sections,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          transferring = null
          dialogErrorAr = null
        }
      },
      onTransfer = { targetSecId ->
        dialogErrorAr = null
        viewModel.transferStudent(
          student.id,
          targetSecId,
          onSuccess = {
            transferring = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  pendingDeleteStudent?.let { student ->
    ConfirmDeleteDialog(
      title = "تأكيد حذف سجل الطالب",
      recordTypeLabel = "سجل طالب",
      recordName = "${student.fullName} (${student.studentCode})",
      warningMessage = "سيُحذف سجل الطالب نهائياً ولا يمكن التراجع. في حال وجود حضور أو درجات أو فواتير مرتبطة به، سيُرفض الحذف ويُنصح باستخدام الأرشفة للحفاظ على السجل التاريخي.",
      isDeleting = state.isSaving,
      errorMessage = deleteErrorAr,
      warningTone = DeleteWarningTone.HIGH_IMPACT,
      dialogTestTag = "student_delete_dialog",
      confirmButtonTestTag = "student_confirm_delete_button",
      cancelButtonTestTag = "student_cancel_delete_button",
      errorTestTag = "student_delete_error",
      onDismiss = {
        pendingDeleteStudent = null
        deleteErrorAr = null
      },
      onConfirm = {
        deleteErrorAr = null
        viewModel.deleteStudent(
          studentId = student.id,
          onSuccess = {
            pendingDeleteStudent = null
            deleteErrorAr = null
          },
          onFailure = { err -> deleteErrorAr = err },
        )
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
          onClick = { dialogErrorAr = null; showCreate = true },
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
        item { PersistentDemoDisclaimerBanner(LocalSessionManager.LOCAL_MODE_DISCLOSURE_AR) }
        item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }

        if (state.isLoading) {
          item { StandardLoadingState(message = "جارٍ تحميل سجلات الطلاب…") }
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
          val hasFilters = state.searchQuery.isNotBlank() ||
            state.gradeFilterId != null ||
            state.statusFilter != null ||
            state.showArchived
          item {
            DomainSectionHeader(
              title = "سجلات الطلاب",
              domainPalette = domain,
              icon = Icons.Outlined.Groups,
              trailingCountLabel = "${list.size} طالب",
            )
          }
          if (list.isEmpty()) {
            item {
              GamifiedEmptyState(
                title = "لا توجد سجلات طلاب مطابقة",
                description = if (hasFilters) {
                  "جرّب تعديل معايير البحث أو التصفية لعرض جميع الطلاب."
                } else {
                  "ابدأ بتسجيل أول طالب لتنظيم الشعب والمتابعة اليومية."
                },
                icon = Icons.Outlined.Groups,
                domainPalette = domain,
                actionLabel = when {
                  hasFilters -> "مسح التصفية"
                  canCreate -> "تسجيل طالب جديد"
                  else -> null
                },
                onActionClick = when {
                  hasFilters -> {
                    {
                      viewModel.updateSearch("")
                      viewModel.selectGradeFilter(null)
                      viewModel.selectStatusFilter(null)
                      if (state.showArchived) viewModel.toggleShowArchived()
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
            items(list, key = { it.id }) { student ->
              StudentCard(
                student = student,
                canUpdate = canUpdate,
                canArchive = canArchive,
                canDelete = canDelete,
                isBusy = state.isSaving,
                onOpenProfile = onOpenAcademicProfile?.let { callback -> { callback(student) } },
                onEdit = { dialogErrorAr = null; editing = student },
                onTransfer = { dialogErrorAr = null; transferring = student },
                onToggleArchive = { viewModel.setStudentArchived(student.id, !student.isArchived) },
                onDelete = {
                  deleteErrorAr = null
                  pendingDeleteStudent = student
                },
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
  isBusy: Boolean,
  onOpenProfile: (() -> Unit)?,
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
          if (student.guardianName.isNotBlank() || student.guardianPhone.isNotBlank()) {
            val guardianDisplay = buildString {
              if (student.guardianName.isNotBlank()) append(student.guardianName)
              if (student.guardianPhone.isNotBlank()) {
                if (isNotEmpty()) append(" (${student.guardianPhone})") else append(student.guardianPhone)
              }
            }
            Text("ولي الأمر: $guardianDisplay", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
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
      if (onOpenProfile != null || canUpdate || canArchive || canDelete) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          if (onOpenProfile != null || (canUpdate && !student.isArchived)) {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalArrangement = Arrangement.spacedBy(0.dp),
              itemVerticalAlignment = Alignment.CenterVertically,
            ) {
              if (onOpenProfile != null) {
                TextButton(
                  onClick = onOpenProfile,
                  enabled = !isBusy,
                  modifier = Modifier.testTag("open_student_profile_${student.studentCode}"),
                ) {
                  Icon(Icons.Outlined.Badge, contentDescription = null, modifier = Modifier.size(16.dp))
                  Text("  عرض الملف الأكاديمي")
                }
              }
              if (canUpdate && !student.isArchived) {
                TextButton(onClick = onTransfer, enabled = !isBusy) {
                  Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                  Text("  نقل شعبة")
                }
              }
            }
          }
          if (canUpdate || canArchive || canDelete) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.End,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (canUpdate) {
                IconButton(onClick = onEdit, enabled = !isBusy) {
                  Icon(Icons.Outlined.Edit, contentDescription = "تعديل ${student.fullName}", modifier = Modifier.size(20.dp))
                }
              }
              if (canArchive) {
                IconButton(onClick = onToggleArchive, enabled = !isBusy) {
                  Icon(
                    if (student.isArchived) Icons.Outlined.RestoreFromTrash else Icons.Outlined.Archive,
                    contentDescription = if (student.isArchived) "استعادة ${student.fullName}" else "أرشفة ${student.fullName}",
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
              if (canDelete) {
                IconButton(
                  onClick = onDelete,
                  enabled = !isBusy,
                  modifier = Modifier.testTag("delete_student_${student.studentCode}"),
                ) {
                  Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "حذف الطالب ${student.fullName}",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
