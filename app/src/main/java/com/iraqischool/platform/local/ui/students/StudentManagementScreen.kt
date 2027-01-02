package com.iraqischool.platform.local.ui.students

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.StandardBottomSheetFrame
import com.iraqischool.platform.ui.components.StandardFilterChip
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.StandardSearchField
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
  var showFiltersSheet by remember { mutableStateOf(false) }

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.UPDATE)
  val canArchive = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.ARCHIVE)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.DELETE)
  val domain = IraqiThemeTokens.domainColors.academicSchool
  val selectedGrade = state.gradeLevels.firstOrNull { it.id == state.gradeFilterId }
  val activeSheetFilterCount =
    (if (state.gradeFilterId != null) 1 else 0) +
      (if (state.statusFilter != null) 1 else 0) +
      (if (state.showArchived) 1 else 0)

  if (showFiltersSheet) {
    StandardBottomSheetFrame(
      title = "تصفية الطلاب",
      subtitle = "اختر الصف الدراسي أو حالة القيد أو إظهار السجلات المؤرشفة.",
      onDismissRequest = { showFiltersSheet = false },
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
            text = "الصف الدراسي",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          ) {
            StandardFilterChip(
              label = "كل الصفوف",
              selected = state.gradeFilterId == null,
              onClick = { viewModel.selectGradeFilter(null) },
              modifier = Modifier.testTag("student_grade_chip_all"),
            )
            state.gradeLevels.forEach { g ->
              StandardFilterChip(
                label = g.nameAr,
                selected = state.gradeFilterId == g.id,
                onClick = { viewModel.selectGradeFilter(g.id) },
                modifier = Modifier.testTag("student_grade_chip_${g.id}"),
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
          Text(
            text = "حالة القيد",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          ) {
            StandardFilterChip(
              label = "كل الحالات",
              selected = state.statusFilter == null,
              onClick = { viewModel.selectStatusFilter(null) },
              modifier = Modifier.testTag("student_status_chip_all"),
            )
            StudentEnrollmentStatus.entries.forEach { st ->
              StandardFilterChip(
                label = st.labelAr,
                selected = state.statusFilter == st,
                onClick = { viewModel.selectStatusFilter(st) },
                modifier = Modifier.testTag("student_status_chip_${st.name}"),
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
          Text(
            text = "الأرشفة",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          StandardFilterChip(
            label = "المؤرشف",
            selected = state.showArchived,
            leadingIcon = Icons.Outlined.Archive,
            onClick = viewModel::toggleShowArchived,
            modifier = Modifier.testTag("student_archived_chip"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = {
            viewModel.selectGradeFilter(null)
            viewModel.selectStatusFilter(null)
            if (state.showArchived) viewModel.toggleShowArchived()
          },
          enabled = activeSheetFilterCount > 0,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("student_sheet_reset_button"),
        ) {
          Text("مسح الكل")
        }
        Button(
          onClick = { showFiltersSheet = false },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("student_sheet_apply_button"),
        ) {
          Text("عرض النتائج (${state.filteredStudents.size})")
        }
      }
    }
  }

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
          containerColor = domain.text,
          contentColor = domain.onFilled,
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
            StandardSearchField(
              query = state.searchQuery,
              onQueryChange = viewModel::updateSearch,
              placeholder = "بحث باسم الطالب أو الرقم المدرسي أو ولي الأمر…",
              testTagPrefix = "student_search",
            )
          }
          item {
            LazyRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              item(key = "open_filters") {
                StandardFilterChip(
                  label = "تصفية",
                  selected = activeSheetFilterCount > 0,
                  onClick = { showFiltersSheet = true },
                  leadingIcon = AppIcons.filter,
                  countText = if (activeSheetFilterCount > 0) "$activeSheetFilterCount" else null,
                  modifier = Modifier.testTag("student_open_filters_button"),
                )
              }
              if (selectedGrade != null) {
                item(key = "active_grade") {
                  FilterChip(
                    selected = true,
                    onClick = { viewModel.selectGradeFilter(null) },
                    label = { Text("الصف: ${selectedGrade.nameAr}") },
                    trailingIcon = {
                      Icon(
                        imageVector = AppIcons.close,
                        contentDescription = "إزالة تصفية الصف",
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
                      .testTag("student_active_grade_chip"),
                  )
                }
              }
              if (state.statusFilter != null) {
                val activeStatus = state.statusFilter
                item(key = "active_status") {
                  FilterChip(
                    selected = true,
                    onClick = { viewModel.selectStatusFilter(null) },
                    label = { Text("الحالة: ${activeStatus.labelAr}") },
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
                      .testTag("student_active_status_chip"),
                  )
                }
              }
              if (state.showArchived) {
                item(key = "active_archived") {
                  FilterChip(
                    selected = true,
                    onClick = viewModel::toggleShowArchived,
                    label = { Text("المؤرشف") },
                    trailingIcon = {
                      Icon(
                        imageVector = AppIcons.close,
                        contentDescription = "إخفاء المؤرشف",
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
                      .testTag("student_active_archived_chip"),
                  )
                }
              }
              if (activeSheetFilterCount > 0) {
                item(key = "reset_filters") {
                  TextButton(
                    onClick = {
                      viewModel.selectGradeFilter(null)
                      viewModel.selectStatusFilter(null)
                      if (state.showArchived) viewModel.toggleShowArchived()
                    },
                    modifier = Modifier
                      .heightIn(min = AppComponentSizes.minTouchTarget)
                      .testTag("student_reset_filters_button"),
                  ) {
                    Text("مسح الفلاتر")
                  }
                }
              }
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
  var menuExpanded by remember { mutableStateOf(false) }
  val domain = IraqiThemeTokens.domainColors.academicSchool
  val canTransfer = canUpdate && !student.isArchived
  val hasOverflowActions = canTransfer || canUpdate || canArchive || canDelete
  val initials = remember(student.fullName) { studentInitials(student.fullName) }

  Surface(
    color = if (student.isArchived) {
      MaterialTheme.colorScheme.surfaceContainerLow
    } else {
      MaterialTheme.colorScheme.surfaceContainerLowest
    },
    tonalElevation = if (student.isArchived) 0.dp else 1.dp,
    shape = RoundedCornerShape(AppRadii.card),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("student_card_${student.studentCode}"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
      ) {
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(
              if (student.isArchived) {
                MaterialTheme.colorScheme.surfaceContainerHigh
              } else {
                domain.softContainer
              },
            ),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = initials,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (student.isArchived) {
              MaterialTheme.colorScheme.onSurfaceVariant
            } else {
              domain.text
            },
          )
        }
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = student.fullName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${student.sectionDisplayLabel} • الرقم: ${student.studentCode}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (student.guardianName.isNotBlank() || student.guardianPhone.isNotBlank()) {
            val guardianDisplay = buildString {
              if (student.guardianName.isNotBlank()) append(student.guardianName)
              if (student.guardianPhone.isNotBlank()) {
                if (isNotEmpty()) append(" (${student.guardianPhone})") else append(student.guardianPhone)
              }
            }
            Text(
              text = "ولي الأمر: $guardianDisplay",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        RoleBadgePill(if (student.isArchived) "مؤرشف" else student.enrollmentStatus.labelAr)
      }

      if (onOpenProfile != null || hasOverflowActions) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = if (onOpenProfile != null) Arrangement.SpaceBetween else Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (onOpenProfile != null) {
            FilledTonalButton(
              onClick = onOpenProfile,
              enabled = !isBusy,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
              modifier = Modifier
                .heightIn(min = AppComponentSizes.minTouchTarget)
                .testTag("open_student_profile_${student.studentCode}"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Badge,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.size(6.dp))
              Text(
                text = "عرض الملف الأكاديمي",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          if (hasOverflowActions) {
            Box {
              IconButton(
                onClick = { menuExpanded = true },
                enabled = !isBusy,
                modifier = Modifier.testTag("student_actions_menu_${student.studentCode}"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.MoreVert,
                  contentDescription = "خيارات إضافية للطالب ${student.fullName}",
                )
              }
              DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
              ) {
                if (canTransfer) {
                  DropdownMenuItem(
                    text = { Text("نقل شعبة") },
                    leadingIcon = {
                      Icon(
                        imageVector = Icons.Outlined.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                      )
                    },
                    onClick = {
                      menuExpanded = false
                      onTransfer()
                    },
                    modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                  )
                }
                if (canUpdate) {
                  DropdownMenuItem(
                    text = { Text("تعديل") },
                    leadingIcon = {
                      Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                      )
                    },
                    onClick = {
                      menuExpanded = false
                      onEdit()
                    },
                    modifier = Modifier
                      .heightIn(min = AppComponentSizes.minTouchTarget)
                      .semantics { contentDescription = "تعديل ${student.fullName}" },
                  )
                }
                if (canArchive) {
                  val archiveLabel = if (student.isArchived) "استعادة" else "أرشفة"
                  DropdownMenuItem(
                    text = { Text(archiveLabel) },
                    leadingIcon = {
                      Icon(
                        imageVector = if (student.isArchived) Icons.Outlined.RestoreFromTrash else Icons.Outlined.Archive,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                      )
                    },
                    onClick = {
                      menuExpanded = false
                      onToggleArchive()
                    },
                    modifier = Modifier
                      .heightIn(min = AppComponentSizes.minTouchTarget)
                      .semantics {
                        contentDescription = if (student.isArchived) {
                          "استعادة ${student.fullName}"
                        } else {
                          "أرشفة ${student.fullName}"
                        }
                      },
                  )
                }
                if (canDelete) {
                  if (canTransfer || canUpdate || canArchive) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                  }
                  DropdownMenuItem(
                    text = {
                      Text(
                        text = "حذف",
                        color = MaterialTheme.colorScheme.error,
                      )
                    },
                    leadingIcon = {
                      Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                      )
                    },
                    onClick = {
                      menuExpanded = false
                      onDelete()
                    },
                    modifier = Modifier
                      .heightIn(min = AppComponentSizes.minTouchTarget)
                      .testTag("delete_student_${student.studentCode}")
                      .semantics { contentDescription = "حذف الطالب ${student.fullName}" },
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

private fun studentInitials(fullName: String): String {
  val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
  if (parts.isEmpty()) return "ط"
  return if (parts.size == 1) {
    parts.first().take(1)
  } else {
    "${parts.first().first()}${parts.last().first()}"
  }
}
