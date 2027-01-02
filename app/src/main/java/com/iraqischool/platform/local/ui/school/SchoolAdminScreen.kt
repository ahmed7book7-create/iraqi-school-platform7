package com.iraqischool.platform.local.ui.school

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Class
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.local.ui.screens.AddAcademicYearDialog
import com.iraqischool.platform.local.ui.screens.EditSchoolDialog
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardErrorState
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

@Composable
fun SchoolAdminScreen(
  state: SchoolAdminUiState,
  onBackClick: () -> Unit,
  viewModel: SchoolAdminViewModel,
  onOpenGradeWorkspace: ((initialGradeId: String?) -> Unit)? = null,
) {
  BackHandler(onBack = onBackClick)
  var tabIndex by rememberSaveable { mutableIntStateOf(0) }
  var showEditSchool by remember { mutableStateOf(false) }
  var showAddYear by remember { mutableStateOf(false) }
  var editingGrade by remember { mutableStateOf<GradeLevelModel?>(null) }
  var showCreateGrade by remember { mutableStateOf(false) }
  var editingSection by remember { mutableStateOf<SectionModel?>(null) }
  var showCreateSection by remember { mutableStateOf(false) }
  var editingSubject by remember { mutableStateOf<SubjectModel?>(null) }
  var showCreateSubject by remember { mutableStateOf(false) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }
  var pendingDelete by remember { mutableStateOf<SchoolAdminPendingDelete?>(null) }
  var deleteErrorAr by remember { mutableStateOf<String?>(null) }

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.UPDATE)
  val canArchive = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.ARCHIVE)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.DELETE)
  val snap = state.snapshot
  val domain = IraqiThemeTokens.domainColors.academicSchool

  pendingDelete?.let { target ->
    val (title, typeLabel, warning, confirmTag) = when (target) {
      is SchoolAdminPendingDelete.Year -> DeleteMeta(
        title = "تأكيد حذف العام الدراسي",
        typeLabel = "عام دراسي",
        warning = "سيُحذف العام الدراسي نهائياً إن لم يكن مرتبطاً بسجلات تابعة. في حال وجود بيانات مرتبطة، سيُرفض الحذف ويمكنك استخدام الأرشفة بدلاً منه.",
        confirmTag = "school_confirm_delete_year_button",
      )
      is SchoolAdminPendingDelete.Grade -> DeleteMeta(
        title = "تأكيد حذف الصف الدراسي",
        typeLabel = "صف دراسي",
        warning = "سيُحذف الصف الدراسي نهائياً إن لم يكن مرتبطاً بشعب أو طلاب أو سجلات أخرى. عند وجود تبعيات، يُنصح بالأرشفة للحفاظ على سلامة البيانات.",
        confirmTag = "school_confirm_delete_grade_button",
      )
      is SchoolAdminPendingDelete.Section -> DeleteMeta(
        title = "تأكيد حذف الشعبة الدراسية",
        typeLabel = "شعبة دراسية",
        warning = "ستُحذف الشعبة نهائياً إن لم تكن مرتبطة بطلاب أو إسنادات أو امتحانات. عند وجود تبعيات، استخدم الأرشفة.",
        confirmTag = "school_confirm_delete_section_button",
      )
      is SchoolAdminPendingDelete.Subject -> DeleteMeta(
        title = "تأكيد حذف المادة الدراسية",
        typeLabel = "مادة دراسية",
        warning = "ستُحذف المادة نهائياً إن لم تكن مرتبطة بإسنادات أو امتحانات أو خطط دروس. عند وجود تبعيات، يمكنك أرشفتها.",
        confirmTag = "school_confirm_delete_subject_button",
      )
    }
    ConfirmDeleteDialog(
      title = title,
      recordTypeLabel = typeLabel,
      recordName = target.displayName,
      warningMessage = warning,
      isDeleting = state.isSaving,
      errorMessage = deleteErrorAr,
      warningTone = DeleteWarningTone.HIGH_IMPACT,
      dialogTestTag = "school_delete_dialog",
      confirmButtonTestTag = confirmTag,
      cancelButtonTestTag = "school_cancel_delete_button",
      errorTestTag = "school_delete_error",
      onDismiss = {
        pendingDelete = null
        deleteErrorAr = null
      },
      onConfirm = {
        deleteErrorAr = null
        val onOk = {
          pendingDelete = null
          deleteErrorAr = null
        }
        val onErr: (String) -> Unit = { err -> deleteErrorAr = err }
        when (target) {
          is SchoolAdminPendingDelete.Year -> viewModel.deleteYear(target.id, onSuccess = onOk, onFailure = onErr)
          is SchoolAdminPendingDelete.Grade -> viewModel.deleteGradeLevel(target.id, onSuccess = onOk, onFailure = onErr)
          is SchoolAdminPendingDelete.Section -> viewModel.deleteSection(target.id, onSuccess = onOk, onFailure = onErr)
          is SchoolAdminPendingDelete.Subject -> viewModel.deleteSubject(target.id, onSuccess = onOk, onFailure = onErr)
        }
      },
    )
  }

  if (showEditSchool && snap != null) {
    EditSchoolDialog(
      initialName = snap.school.name,
      initialDistrict = snap.school.district,
      recordKey = snap.school.id,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showEditSchool = false
          dialogErrorAr = null
        }
      },
      onConfirm = { n, d ->
        dialogErrorAr = null
        viewModel.updateSchoolProfile(
          n,
          d,
          onSuccess = {
            showEditSchool = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }
  if (showAddYear) {
    AddAcademicYearDialog(
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showAddYear = false
          dialogErrorAr = null
        }
      },
      onConfirm = { l, s, e ->
        dialogErrorAr = null
        viewModel.addAcademicYear(
          l,
          s,
          e,
          onSuccess = {
            showAddYear = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }
  if (showCreateGrade || editingGrade != null) {
    val target = editingGrade
    GradeLevelFormDialog(
      existing = target,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreateGrade = false
          editingGrade = null
          dialogErrorAr = null
        }
      },
      onSave = { name, stage, order ->
        dialogErrorAr = null
        val onOk = {
          showCreateGrade = false
          editingGrade = null
          dialogErrorAr = null
        }
        val onErr: (String) -> Unit = { err -> dialogErrorAr = err }
        if (target == null) viewModel.createGradeLevel(name, stage, order, onSuccess = onOk, onFailure = onErr)
        else viewModel.updateGradeLevel(target.id, name, stage, order, onSuccess = onOk, onFailure = onErr)
      },
    )
  }
  if ((showCreateSection || editingSection != null) && snap != null) {
    val target = editingSection
    SectionFormDialog(
      existing = target,
      years = snap.academicYears,
      grades = snap.gradeLevels,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreateSection = false
          editingSection = null
          dialogErrorAr = null
        }
      },
      onSave = { yearId, gradeId, name, cap, room ->
        dialogErrorAr = null
        val onOk = {
          showCreateSection = false
          editingSection = null
          dialogErrorAr = null
        }
        val onErr: (String) -> Unit = { err -> dialogErrorAr = err }
        if (target == null) viewModel.createSection(yearId, gradeId, name, cap, room, onSuccess = onOk, onFailure = onErr)
        else viewModel.updateSection(target.id, name, cap, room, onSuccess = onOk, onFailure = onErr)
      },
    )
  }
  if (showCreateSubject || editingSubject != null) {
    val target = editingSubject
    SubjectFormDialog(
      existing = target,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreateSubject = false
          editingSubject = null
          dialogErrorAr = null
        }
      },
      onSave = { name, code, hours ->
        dialogErrorAr = null
        val onOk = {
          showCreateSubject = false
          editingSubject = null
          dialogErrorAr = null
        }
        val onErr: (String) -> Unit = { err -> dialogErrorAr = err }
        if (target == null) viewModel.createSubject(name, code, hours, onSuccess = onOk, onFailure = onErr)
        else viewModel.updateSubject(target.id, name, code, hours, onSuccess = onOk, onFailure = onErr)
      },
    )
  }

  val tabTitles = listOf("المدرسة والأعوام", "الصفوف", "الشعب", "المواد")

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = { PlatformTopBar(title = "إدارة المدرسة", onBackClick = onBackClick) },
    floatingActionButton = {
      if (canCreate && snap != null) {
        FloatingActionButton(
          onClick = {
            when (tabIndex) {
              0 -> { dialogErrorAr = null; showAddYear = true }
              1 -> { dialogErrorAr = null; showCreateGrade = true }
              2 -> { dialogErrorAr = null; showCreateSection = true }
              3 -> { dialogErrorAr = null; showCreateSubject = true }
            }
          },
          containerColor = domain.text,
          contentColor = domain.onFilled,
          modifier = Modifier.testTag("school_admin_fab"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = "إضافة سجل جديد")
        }
      }
    },
  ) { padding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner)
        }
        SecondaryScrollableTabRow(
          selectedTabIndex = tabIndex,
          edgePadding = 16.dp,
        ) {
          tabTitles.forEachIndexed { idx, label ->
            Tab(
              selected = tabIndex == idx,
              onClick = { tabIndex = idx },
              text = { Text(label) },
              modifier = Modifier.testTag("school_tab_$idx"),
            )
          }
        }
        if (state.isLoading) {
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            StandardLoadingState(message = "جارٍ تحميل بيانات المدرسة…")
          }
        } else if (state.deniedMessageAr != null) {
          Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SecurityNoticeCard(
              icon = Icons.Outlined.Lock,
              text = state.deniedMessageAr,
              modifier = Modifier.testTag("school_access_denied"),
            )
            OutlinedButton(
              onClick = onBackClick,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("school_denied_back"),
            ) {
              Text("العودة إلى الرئيسية")
            }
          }
        } else if (snap == null) {
          Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.TopCenter) {
            StandardErrorState(
              title = "تعذّر تحميل بيانات المدرسة",
              message = "لم تكتمل قراءة بيانات المدرسة الحالية. تحقّق من رسالة التنبيه أعلاه أو عُد إلى الصفحة السابقة ثم أعد فتح الشاشة.",
              retryLabel = "العودة إلى الرئيسية",
              onRetry = onBackClick,
              modifier = Modifier.testTag("school_load_error_state"),
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (tabIndex > 0) {
              item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                  OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::updateSearch,
                    placeholder = { Text("بحث…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("school_search_input"),
                  )
                  FilterChip(
                    selected = state.showArchived,
                    onClick = viewModel::toggleShowArchived,
                    label = { Text("المؤرشف") },
                  )
                }
              }
            }

            when (tabIndex) {
              0 -> {
                item {
                  DomainSectionHeader(
                    title = "ملف المدرسة",
                    domainPalette = domain,
                    icon = Icons.Outlined.School,
                  )
                }
                item {
                  Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                      Text(snap.school.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                      Text("${snap.school.governorate} • ${snap.school.district} • الرمز: ${snap.school.code}", style = MaterialTheme.typography.bodySmall)
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("school_profile_type_locked_row"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Lock,
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.size(16.dp),
                        )
                        Text(
                          text = if (snap.school.schoolTypeLocked) {
                            "نوع المدرسة: ${snap.school.schoolType.labelAr} (مقفول بعد التأسيس)"
                          } else {
                            "نوع المدرسة: ${snap.school.schoolType.labelAr}"
                          },
                          style = MaterialTheme.typography.bodySmall,
                          fontWeight = FontWeight.Medium,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      Text("المعلمون النشطون: ${snap.activeTeacherCount} • الطلاب النشطون: ${snap.activeStudentCount}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                      if (canUpdate) {
                        OutlinedButton(onClick = { dialogErrorAr = null; showEditSchool = true }, modifier = Modifier.fillMaxWidth()) {
                          Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                          Text("  تعديل بيانات المدرسة")
                        }
                      }
                    }
                  }
                }
                if (onOpenGradeWorkspace != null) {
                  item {
                    Surface(
                      color = domain.softContainer,
                      shape = MaterialTheme.shapes.large,
                      border = BorderStroke(1.dp, domain.text.copy(alpha = 0.25f)),
                      modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { onOpenGradeWorkspace(null) }
                        .testTag("open_grade_workspace_card"),
                    ) {
                      Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Class,
                          contentDescription = null,
                          tint = domain.text,
                          modifier = Modifier.size(28.dp),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                          Text(
                            text = "مركز الصفوف والشعب والطلاب",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = domain.text,
                          )
                          Text(
                            text = "المدرسة ← الصفوف ← الشعب ← الطلاب",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                        Icon(
                          imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                          contentDescription = null,
                          tint = domain.text,
                        )
                      }
                    }
                  }
                }
                item {
                  DomainSectionHeader(
                    title = "الأعوام الدراسية",
                    domainPalette = domain,
                    icon = Icons.Outlined.CalendarMonth,
                    trailingCountLabel = "${snap.academicYears.size} عام",
                  )
                }
                if (snap.academicYears.isEmpty()) {
                  item {
                    GamifiedEmptyState(
                      title = "لا توجد أعوام دراسية مسجلة",
                      description = "أضف عاماً دراسياً لبدء تنظيم الشعب والخطط والتسجيل.",
                      icon = Icons.Outlined.CalendarMonth,
                      domainPalette = domain,
                      actionLabel = if (canCreate) "إضافة عام دراسي" else null,
                      onActionClick = if (canCreate) {
                        { dialogErrorAr = null; showAddYear = true }
                      } else null,
                    )
                  }
                } else {
                  items(snap.academicYears, key = { it.id }) { year ->
                    Surface(
                      color = MaterialTheme.colorScheme.surfaceContainerLowest,
                      shape = MaterialTheme.shapes.medium,
                      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                          Text(year.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                          RoleBadgePill(if (year.isCurrent) "الحالي" else if (year.isArchived) "مؤرشف" else "مسجل")
                        }
                        Text("${year.startDateIso} ← ${year.endDateIso}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                          if (canUpdate && !year.isCurrent && !year.isArchived) {
                            TextButton(onClick = { viewModel.setCurrentYear(year.id) }) { Text("تعيين كحالي") }
                          }
                          if (canArchive && !year.isCurrent) {
                            TextButton(onClick = { viewModel.setYearArchived(year.id, !year.isArchived) }) {
                              Text(if (year.isArchived) "استعادة" else "أرشفة")
                            }
                          }
                          if (canDelete && !year.isCurrent) {
                            TextButton(
                              enabled = !state.isSaving,
                              onClick = {
                                deleteErrorAr = null
                                pendingDelete = SchoolAdminPendingDelete.Year(year.id, year.label)
                              },
                              modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("delete_year_${year.id}")
                                .semantics { contentDescription = "حذف العام الدراسي ${year.label}" },
                            ) {
                              Text("حذف", color = MaterialTheme.colorScheme.error)
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
              1 -> {
                val list = snap.gradeLevels.filter {
                  (state.showArchived || !it.isArchived) &&
                    (state.searchQuery.isBlank() || it.nameAr.contains(state.searchQuery.trim(), true))
                }
                val hasFilters = state.searchQuery.isNotBlank() || state.showArchived
                item {
                  DomainSectionHeader(
                    title = "الصفوف الدراسية",
                    domainPalette = domain,
                    icon = Icons.Outlined.Class,
                    trailingCountLabel = "${list.size} صف",
                  )
                }
                if (onOpenGradeWorkspace != null) {
                  item {
                    Button(
                      onClick = { onOpenGradeWorkspace(null) },
                      modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_grade_workspace_button"),
                    ) {
                      Icon(Icons.Outlined.Class, contentDescription = null, modifier = Modifier.size(18.dp))
                      Text("  فتح مركز الصفوف والشعب")
                    }
                  }
                }
                if (list.isEmpty()) {
                  item {
                    GamifiedEmptyState(
                      title = "لا توجد صفوف دراسية مطابقة",
                      description = if (hasFilters) {
                        "جرّب تعديل عبارة البحث أو عرض السجلات النشطة فقط."
                      } else {
                        "أضف الصفوف الدراسية لبناء هيكل المدرسة."
                      },
                      icon = Icons.Outlined.Class,
                      domainPalette = domain,
                      actionLabel = when {
                        hasFilters -> "مسح البحث والتصفية"
                        canCreate -> "إضافة صف دراسي"
                        else -> null
                      },
                      onActionClick = when {
                        hasFilters -> {
                          {
                            viewModel.updateSearch("")
                            if (state.showArchived) viewModel.toggleShowArchived()
                          }
                        }
                        canCreate -> {
                          { dialogErrorAr = null; showCreateGrade = true }
                        }
                        else -> null
                      },
                    )
                  }
                } else {
                  items(list, key = { it.id }) { g ->
                    StructureRowCard(
                      title = g.nameAr,
                      subtitle = "المرحلة: ${com.iraqischool.platform.core.model.SchoolStageType.fromWireValue(g.stageType)?.arabicLabel() ?: g.stageType} • الشعب: ${g.activeSectionCount} • الطلاب: ${g.activeStudentCount}",
                      isArchived = g.isArchived,
                      canUpdate = canUpdate,
                      canArchive = canArchive,
                      canDelete = canDelete,
                      isBusy = state.isSaving,
                      deleteTestTag = "delete_grade_${g.id}",
                      onEdit = { dialogErrorAr = null; editingGrade = g },
                      onToggleArchive = { viewModel.setGradeArchived(g.id, !g.isArchived) },
                      onDelete = {
                        deleteErrorAr = null
                        pendingDelete = SchoolAdminPendingDelete.Grade(g.id, g.nameAr)
                      },
                      onClick = if (onOpenGradeWorkspace != null && !g.isArchived) {
                        { onOpenGradeWorkspace(g.id) }
                      } else null,
                    )
                  }
                }
              }
              2 -> {
                val list = snap.sections.filter {
                  (state.showArchived || !it.isArchived) &&
                    (state.searchQuery.isBlank() || it.displayLabel.contains(state.searchQuery.trim(), true) || it.roomLabel.contains(state.searchQuery.trim(), true))
                }
                val hasFilters = state.searchQuery.isNotBlank() || state.showArchived
                item {
                  DomainSectionHeader(
                    title = "الشعب الدراسية",
                    domainPalette = domain,
                    icon = Icons.Outlined.MeetingRoom,
                    trailingCountLabel = "${list.size} شعبة",
                  )
                }
                if (list.isEmpty()) {
                  item {
                    GamifiedEmptyState(
                      title = "لا توجد شعب دراسية مطابقة",
                      description = if (hasFilters) {
                        "جرّب تعديل عبارة البحث أو عرض الشعب النشطة فقط."
                      } else {
                        "أضف شعباً دراسية مرتبطة بالصفوف والأعوام الحالية."
                      },
                      icon = Icons.Outlined.MeetingRoom,
                      domainPalette = domain,
                      actionLabel = when {
                        hasFilters -> "مسح البحث والتصفية"
                        canCreate -> "إضافة شعبة دراسية"
                        else -> null
                      },
                      onActionClick = when {
                        hasFilters -> {
                          {
                            viewModel.updateSearch("")
                            if (state.showArchived) viewModel.toggleShowArchived()
                          }
                        }
                        canCreate -> {
                          { dialogErrorAr = null; showCreateSection = true }
                        }
                        else -> null
                      },
                    )
                  }
                } else {
                  items(list, key = { it.id }) { s ->
                    StructureRowCard(
                      title = s.displayLabel,
                      subtitle = "السعة: ${s.activeStudentCount}/${s.capacity} • الإسنادات: ${s.assignmentCount} • ${s.roomLabel.ifBlank { "دون قاعة محددة" }} • ${s.academicYearLabel}",
                      isArchived = s.isArchived,
                      canUpdate = canUpdate,
                      canArchive = canArchive,
                      canDelete = canDelete,
                      isBusy = state.isSaving,
                      deleteTestTag = "delete_section_${s.id}",
                      onEdit = { dialogErrorAr = null; editingSection = s },
                      onToggleArchive = { viewModel.setSectionArchived(s.id, !s.isArchived) },
                      onDelete = {
                        deleteErrorAr = null
                        pendingDelete = SchoolAdminPendingDelete.Section(s.id, s.displayLabel)
                      },
                    )
                  }
                }
              }
              3 -> {
                val list = snap.subjects.filter {
                  (state.showArchived || !it.isArchived) &&
                    (state.searchQuery.isBlank() || it.nameAr.contains(state.searchQuery.trim(), true) || it.code.contains(state.searchQuery.trim(), true))
                }
                val hasFilters = state.searchQuery.isNotBlank() || state.showArchived
                item {
                  DomainSectionHeader(
                    title = "المواد الدراسية",
                    domainPalette = domain,
                    icon = Icons.Outlined.Book,
                    trailingCountLabel = "${list.size} مادة",
                  )
                }
                if (list.isEmpty()) {
                  item {
                    GamifiedEmptyState(
                      title = "لا توجد مواد دراسية مطابقة",
                      description = if (hasFilters) {
                        "جرّب تعديل عبارة البحث أو عرض المواد النشطة فقط."
                      } else {
                        "أضف المواد الدراسية لتسهيل إسناد المعلمين وإعداد الامتحانات."
                      },
                      icon = Icons.Outlined.Book,
                      domainPalette = domain,
                      actionLabel = when {
                        hasFilters -> "مسح البحث والتصفية"
                        canCreate -> "إضافة مادة دراسية"
                        else -> null
                      },
                      onActionClick = when {
                        hasFilters -> {
                          {
                            viewModel.updateSearch("")
                            if (state.showArchived) viewModel.toggleShowArchived()
                          }
                        }
                        canCreate -> {
                          { dialogErrorAr = null; showCreateSubject = true }
                        }
                        else -> null
                      },
                    )
                  }
                } else {
                  items(list, key = { it.id }) { subj ->
                    StructureRowCard(
                      title = "${subj.nameAr} (${subj.code})",
                      subtitle = "الحصص الأسبوعية: ${subj.weeklyHours} • الإسنادات المرتبطة: ${subj.assignmentCount}",
                      isArchived = subj.isArchived,
                      canUpdate = canUpdate,
                      canArchive = canArchive,
                      canDelete = canDelete,
                      isBusy = state.isSaving,
                      deleteTestTag = "delete_subject_${subj.id}",
                      onEdit = { dialogErrorAr = null; editingSubject = subj },
                      onToggleArchive = { viewModel.setSubjectArchived(subj.id, !subj.isArchived) },
                      onDelete = {
                        deleteErrorAr = null
                        pendingDelete = SchoolAdminPendingDelete.Subject(subj.id, "${subj.nameAr} (${subj.code})")
                      },
                    )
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

@Composable
private fun StructureRowCard(
  title: String,
  subtitle: String,
  isArchived: Boolean,
  canUpdate: Boolean,
  canArchive: Boolean,
  canDelete: Boolean,
  isBusy: Boolean,
  deleteTestTag: String,
  onEdit: () -> Unit,
  onToggleArchive: () -> Unit,
  onDelete: () -> Unit,
  onClick: (() -> Unit)? = null,
) {
  Surface(
    color = if (isArchived) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
  ) {
    Row(
      modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
          if (isArchived) RoleBadgePill("مؤرشف")
        }
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      if (canUpdate) {
        IconButton(onClick = onEdit, enabled = !isBusy) {
          Icon(Icons.Outlined.Edit, contentDescription = "تعديل $title", modifier = Modifier.size(20.dp))
        }
      }
      if (canArchive) {
        IconButton(onClick = onToggleArchive, enabled = !isBusy) {
          Icon(
            if (isArchived) Icons.Outlined.RestoreFromTrash else Icons.Outlined.Archive,
            contentDescription = if (isArchived) "استعادة $title" else "أرشفة $title",
            modifier = Modifier.size(20.dp),
          )
        }
      }
      if (canDelete) {
        IconButton(
          onClick = onDelete,
          enabled = !isBusy,
          modifier = Modifier.testTag(deleteTestTag),
        ) {
          Icon(
            Icons.Outlined.DeleteOutline,
            contentDescription = "حذف $title",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

private sealed interface SchoolAdminPendingDelete {
  val id: String
  val displayName: String

  data class Year(override val id: String, override val displayName: String) : SchoolAdminPendingDelete
  data class Grade(override val id: String, override val displayName: String) : SchoolAdminPendingDelete
  data class Section(override val id: String, override val displayName: String) : SchoolAdminPendingDelete
  data class Subject(override val id: String, override val displayName: String) : SchoolAdminPendingDelete
}

private data class DeleteMeta(
  val title: String,
  val typeLabel: String,
  val warning: String,
  val confirmTag: String,
)
