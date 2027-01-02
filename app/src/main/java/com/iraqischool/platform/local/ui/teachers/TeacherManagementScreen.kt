package com.iraqischool.platform.local.ui.teachers

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.iraqischool.platform.local.model.TeacherAssignmentModel
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.TeacherModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.StandardFilterChip
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.StandardSearchField
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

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
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }
  var pendingDeleteTeacher by remember { mutableStateOf<TeacherModel?>(null) }
  var pendingRemoveAssignment by remember { mutableStateOf<Pair<TeacherModel, TeacherAssignmentModel>?>(null) }
  var deleteErrorAr by remember { mutableStateOf<String?>(null) }

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.TEACHER_MANAGEMENT, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.TEACHER_MANAGEMENT, ModuleAction.UPDATE)
  val canArchive = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.TEACHER_MANAGEMENT, ModuleAction.ARCHIVE)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.TEACHER_MANAGEMENT, ModuleAction.DELETE)
  val domain = IraqiThemeTokens.domainColors.academicSchool

  if (showCreate || editing != null) {
    val target = editing
    TeacherFormDialog(
      existing = target,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreate = false
          editing = null
          dialogErrorAr = null
        }
      },
      onSave = { code, name, spec, phone, email, hire, status ->
        dialogErrorAr = null
        val onOk = {
          showCreate = false
          editing = null
          dialogErrorAr = null
        }
        val onErr: (String) -> Unit = { err -> dialogErrorAr = err }
        if (target == null) viewModel.createTeacher(code, name, spec, phone, email, hire, status, onSuccess = onOk, onFailure = onErr)
        else viewModel.updateTeacher(target.id, code, name, spec, phone, email, hire, status, onSuccess = onOk, onFailure = onErr)
      },
    )
  }

  assigningTo?.let { teacher ->
    AssignTeacherDialog(
      teacher = teacher,
      years = state.academicYears,
      sections = state.sections,
      subjects = state.subjects,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          assigningTo = null
          dialogErrorAr = null
        }
      },
      onAssign = { yId, secId, subjId, periods ->
        dialogErrorAr = null
        viewModel.assignTeacher(
          yId,
          teacher.id,
          secId,
          subjId,
          periods,
          onSuccess = {
            assigningTo = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  pendingDeleteTeacher?.let { teacher ->
    ConfirmDeleteDialog(
      title = "تأكيد حذف سجل المعلم",
      recordTypeLabel = "سجل معلم",
      recordName = "${teacher.fullName} (${teacher.employeeCode})",
      warningMessage = "سيُحذف سجل المعلم نهائياً ولا يمكن التراجع. في حال وجود إسنادات تدريس مرتبطة به، سيُرفض الحذف ويُنصح بإلغاء الإسنادات أو أرشفة السجل.",
      isDeleting = state.isSaving,
      errorMessage = deleteErrorAr,
      warningTone = DeleteWarningTone.HIGH_IMPACT,
      dialogTestTag = "teacher_delete_dialog",
      confirmButtonTestTag = "teacher_confirm_delete_button",
      cancelButtonTestTag = "teacher_cancel_delete_button",
      errorTestTag = "teacher_delete_error",
      onDismiss = {
        pendingDeleteTeacher = null
        deleteErrorAr = null
      },
      onConfirm = {
        deleteErrorAr = null
        viewModel.deleteTeacher(
          teacherId = teacher.id,
          onSuccess = {
            pendingDeleteTeacher = null
            deleteErrorAr = null
          },
          onFailure = { err -> deleteErrorAr = err },
        )
      },
    )
  }

  pendingRemoveAssignment?.let { (teacher, asg) ->
    ConfirmDeleteDialog(
      title = "تأكيد إلغاء إسناد التدريس",
      recordTypeLabel = "إسناد تدريس",
      recordName = "المعلم: ${teacher.fullName} • المادة: ${asg.subjectNameAr} • الشعبة: ${asg.sectionDisplayLabel}",
      warningMessage = "سيُلغى إسناد «${asg.subjectNameAr}» للشعبة «${asg.sectionDisplayLabel}» من المعلم ${teacher.fullName} نهائياً (${asg.weeklyPeriods} حصص أسبوعية).",
      isDeleting = state.isSaving,
      errorMessage = deleteErrorAr,
      warningTone = DeleteWarningTone.STANDARD,
      confirmLabel = "إلغاء الإسناد",
      deletingLabel = "جارٍ الإلغاء...",
      dialogTestTag = "assignment_remove_dialog",
      confirmButtonTestTag = "assignment_confirm_remove_button",
      cancelButtonTestTag = "assignment_cancel_remove_button",
      errorTestTag = "assignment_remove_error",
      onDismiss = {
        pendingRemoveAssignment = null
        deleteErrorAr = null
      },
      onConfirm = {
        deleteErrorAr = null
        viewModel.removeAssignment(
          assignmentId = asg.id,
          onSuccess = {
            pendingRemoveAssignment = null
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
    topBar = { PlatformTopBar(title = "إدارة المعلمين", onBackClick = onBackClick) },
    floatingActionButton = {
      if (canCreate && state.deniedMessageAr == null) {
        FloatingActionButton(
          onClick = { dialogErrorAr = null; showCreate = true },
          containerColor = domain.text,
          contentColor = domain.onFilled,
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
        item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }

        if (state.isLoading) {
          item { StandardLoadingState(message = "جارٍ تحميل سجلات المعلمين…") }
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
            StandardSearchField(
              query = state.searchQuery,
              onQueryChange = viewModel::updateSearch,
              placeholder = "بحث بالاسم أو الرمز الوظيفي أو الاختصاص…",
              testTagPrefix = "teacher_search",
            )
          }
          item {
            val hasChipFilters = state.statusFilter != null || state.showArchived
            LazyRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              item(key = "status_all") {
                StandardFilterChip(
                  label = "الكل",
                  selected = state.statusFilter == null,
                  onClick = { viewModel.selectStatusFilter(null) },
                  modifier = Modifier.testTag("teacher_status_chip_all"),
                )
              }
              items(TeacherEmploymentStatus.entries, key = { it.name }) { st ->
                StandardFilterChip(
                  label = st.labelAr,
                  selected = state.statusFilter == st,
                  onClick = { viewModel.selectStatusFilter(st) },
                  modifier = Modifier.testTag("teacher_status_chip_${st.name}"),
                )
              }
              item(key = "archived") {
                StandardFilterChip(
                  label = "إظهار المؤرشف",
                  selected = state.showArchived,
                  leadingIcon = Icons.Outlined.Archive,
                  onClick = viewModel::toggleShowArchived,
                  modifier = Modifier.testTag("teacher_archived_chip"),
                )
              }
              if (hasChipFilters) {
                item(key = "reset_filters") {
                  TextButton(
                    onClick = {
                      viewModel.selectStatusFilter(null)
                      if (state.showArchived) viewModel.toggleShowArchived()
                    },
                    modifier = Modifier
                      .heightIn(min = AppComponentSizes.minTouchTarget)
                      .testTag("teacher_reset_filters_button"),
                  ) {
                    Text("مسح الفلاتر")
                  }
                }
              }
            }
          }
          val list = state.filteredTeachers
          val hasFilters = state.searchQuery.isNotBlank() ||
            state.statusFilter != null ||
            state.showArchived
          item {
            DomainSectionHeader(
              title = "سجلات المعلمين",
              domainPalette = domain,
              icon = Icons.Outlined.Badge,
              trailingCountLabel = "${list.size} معلم",
            )
          }
          if (list.isEmpty()) {
            item {
              GamifiedEmptyState(
                title = "لا توجد سجلات معلمين مطابقة",
                description = if (hasFilters) {
                  "جرّب تعديل البحث أو عوامل التصفية لعرض جميع المعلمين."
                } else {
                  "ابدأ بإضافة الكادر التدريسي وإسناد الشعب والمواد."
                },
                icon = Icons.Outlined.Badge,
                domainPalette = domain,
                actionLabel = when {
                  hasFilters -> "مسح التصفية"
                  canCreate -> "إضافة معلم جديد"
                  else -> null
                },
                onActionClick = when {
                  hasFilters -> {
                    {
                      viewModel.updateSearch("")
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
            items(list, key = { it.id }) { t ->
              TeacherCard(
                teacher = t,
                canUpdate = canUpdate,
                canArchive = canArchive,
                canDelete = canDelete,
                isBusy = state.isSaving,
                onEdit = { dialogErrorAr = null; editing = t },
                onAssign = { dialogErrorAr = null; assigningTo = t },
                onRemoveAssignment = { asg ->
                  deleteErrorAr = null
                  pendingRemoveAssignment = t to asg
                },
                onToggleArchive = { viewModel.setTeacherArchived(t.id, !t.isArchived) },
                onDelete = {
                  deleteErrorAr = null
                  pendingDeleteTeacher = t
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
private fun TeacherCard(
  teacher: TeacherModel,
  canUpdate: Boolean,
  canArchive: Boolean,
  canDelete: Boolean,
  isBusy: Boolean,
  onEdit: () -> Unit,
  onAssign: () -> Unit,
  onRemoveAssignment: (TeacherAssignmentModel) -> Unit,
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
                if (canDelete) {
                  IconButton(
                    onClick = { onRemoveAssignment(asg) },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("remove_assignment_${asg.id}"),
                  ) {
                    Icon(
                      Icons.Outlined.Close,
                      contentDescription = "إلغاء إسناد ${asg.subjectNameAr} — ${asg.sectionDisplayLabel} للمعلم ${teacher.fullName}",
                      modifier = Modifier.size(18.dp),
                    )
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
            TextButton(onClick = onAssign, enabled = !isBusy) {
              Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
              Text("  إسناد شعبة")
            }
          }
          Spacer(Modifier.weight(1f))
          if (canUpdate) {
            IconButton(onClick = onEdit, enabled = !isBusy) {
              Icon(Icons.Outlined.Edit, contentDescription = "تعديل ${teacher.fullName}", modifier = Modifier.size(20.dp))
            }
          }
          if (canArchive) {
            IconButton(onClick = onToggleArchive, enabled = !isBusy) {
              Icon(
                if (teacher.isArchived) Icons.Outlined.RestoreFromTrash else Icons.Outlined.Archive,
                contentDescription = if (teacher.isArchived) "استعادة ${teacher.fullName}" else "أرشفة ${teacher.fullName}",
                modifier = Modifier.size(20.dp),
              )
            }
          }
          if (canDelete) {
            IconButton(
              onClick = onDelete,
              enabled = !isBusy,
              modifier = Modifier.testTag("delete_teacher_${teacher.employeeCode}"),
            ) {
              Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "حذف المعلم ${teacher.fullName}",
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
