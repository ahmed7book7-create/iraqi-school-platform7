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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.screens.AddAcademicYearDialog
import com.iraqischool.platform.local.ui.screens.EditSchoolDialog
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill

@Composable
fun SchoolAdminScreen(
  state: SchoolAdminUiState,
  onBackClick: () -> Unit,
  viewModel: SchoolAdminViewModel,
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

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.UPDATE)
  val canArchive = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.ARCHIVE)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.DELETE)
  val snap = state.snapshot

  if (showEditSchool && snap != null) {
    EditSchoolDialog(
      initialName = snap.school.name,
      initialDistrict = snap.school.district,
      onDismiss = { showEditSchool = false },
      onConfirm = { n, d -> showEditSchool = false; viewModel.updateSchoolProfile(n, d) },
    )
  }
  if (showAddYear) {
    AddAcademicYearDialog(
      onDismiss = { showAddYear = false },
      onConfirm = { l, s, e -> showAddYear = false; viewModel.addAcademicYear(l, s, e) },
    )
  }
  if (showCreateGrade || editingGrade != null) {
    GradeLevelFormDialog(
      existing = editingGrade,
      onDismiss = { showCreateGrade = false; editingGrade = null },
      onSave = { name, stage, order ->
        val target = editingGrade
        showCreateGrade = false; editingGrade = null
        if (target == null) viewModel.createGradeLevel(name, stage, order)
        else viewModel.updateGradeLevel(target.id, name, stage, order)
      },
    )
  }
  if ((showCreateSection || editingSection != null) && snap != null) {
    SectionFormDialog(
      existing = editingSection,
      years = snap.academicYears,
      grades = snap.gradeLevels,
      onDismiss = { showCreateSection = false; editingSection = null },
      onSave = { yearId, gradeId, name, cap, room ->
        val target = editingSection
        showCreateSection = false; editingSection = null
        if (target == null) viewModel.createSection(yearId, gradeId, name, cap, room)
        else viewModel.updateSection(target.id, name, cap, room)
      },
    )
  }
  if (showCreateSubject || editingSubject != null) {
    SubjectFormDialog(
      existing = editingSubject,
      onDismiss = { showCreateSubject = false; editingSubject = null },
      onSave = { name, code, hours ->
        val target = editingSubject
        showCreateSubject = false; editingSubject = null
        if (target == null) viewModel.createSubject(name, code, hours)
        else viewModel.updateSubject(target.id, name, code, hours)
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
              0 -> showAddYear = true
              1 -> showCreateGrade = true
              2 -> showCreateSection = true
              3 -> showCreateSubject = true
            }
          },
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
          PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR)
          FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner)
        }
        SecondaryTabRow(selectedTabIndex = tabIndex) {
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
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (state.deniedMessageAr != null || snap == null) {
          Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(state.deniedMessageAr ?: "لا توجد بيانات مدرسة متاحة.", color = MaterialTheme.colorScheme.error)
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
                  Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                      Text(snap.school.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                      Text("${snap.school.governorate} • ${snap.school.district} • الرمز: ${snap.school.code}", style = MaterialTheme.typography.bodySmall)
                      Text("المعلمون النشطون: ${snap.activeTeacherCount} • الطلاب النشطون: ${snap.activeStudentCount}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                      if (canUpdate) {
                        OutlinedButton(onClick = { showEditSchool = true }, modifier = Modifier.fillMaxWidth()) {
                          Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                          Text("  تعديل بيانات المدرسة")
                        }
                      }
                    }
                  }
                }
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
                          TextButton(onClick = { viewModel.deleteYear(year.id) }) {
                            Text("حذف", color = MaterialTheme.colorScheme.error)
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
                items(list, key = { it.id }) { g ->
                  StructureRowCard(
                    title = g.nameAr,
                    subtitle = "المرحلة: ${com.iraqischool.platform.core.model.SchoolStageType.fromWireValue(g.stageType)?.arabicLabel() ?: g.stageType} • الشعب: ${g.activeSectionCount} • الطلاب: ${g.activeStudentCount}",
                    isArchived = g.isArchived,
                    canUpdate = canUpdate,
                    canArchive = canArchive,
                    canDelete = canDelete,
                    onEdit = { editingGrade = g },
                    onToggleArchive = { viewModel.setGradeArchived(g.id, !g.isArchived) },
                    onDelete = { viewModel.deleteGradeLevel(g.id) },
                  )
                }
              }
              2 -> {
                val list = snap.sections.filter {
                  (state.showArchived || !it.isArchived) &&
                    (state.searchQuery.isBlank() || it.displayLabel.contains(state.searchQuery.trim(), true) || it.roomLabel.contains(state.searchQuery.trim(), true))
                }
                items(list, key = { it.id }) { s ->
                  StructureRowCard(
                    title = s.displayLabel,
                    subtitle = "السعة: ${s.activeStudentCount}/${s.capacity} • الإسنادات: ${s.assignmentCount} • ${s.roomLabel.ifBlank { "دون قاعة محددة" }} • ${s.academicYearLabel}",
                    isArchived = s.isArchived,
                    canUpdate = canUpdate,
                    canArchive = canArchive,
                    canDelete = canDelete,
                    onEdit = { editingSection = s },
                    onToggleArchive = { viewModel.setSectionArchived(s.id, !s.isArchived) },
                    onDelete = { viewModel.deleteSection(s.id) },
                  )
                }
              }
              3 -> {
                val list = snap.subjects.filter {
                  (state.showArchived || !it.isArchived) &&
                    (state.searchQuery.isBlank() || it.nameAr.contains(state.searchQuery.trim(), true) || it.code.contains(state.searchQuery.trim(), true))
                }
                items(list, key = { it.id }) { subj ->
                  StructureRowCard(
                    title = "${subj.nameAr} (${subj.code})",
                    subtitle = "الحصص الأسبوعية: ${subj.weeklyHours} • الإسنادات المرتبطة: ${subj.assignmentCount}",
                    isArchived = subj.isArchived,
                    canUpdate = canUpdate,
                    canArchive = canArchive,
                    canDelete = canDelete,
                    onEdit = { editingSubject = subj },
                    onToggleArchive = { viewModel.setSubjectArchived(subj.id, !subj.isArchived) },
                    onDelete = { viewModel.deleteSubject(subj.id) },
                  )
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
  onEdit: () -> Unit,
  onToggleArchive: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    color = if (isArchived) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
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
        IconButton(onClick = onEdit) {
          Icon(Icons.Outlined.Edit, contentDescription = "تعديل", modifier = Modifier.size(20.dp))
        }
      }
      if (canArchive) {
        IconButton(onClick = onToggleArchive) {
          Icon(
            if (isArchived) Icons.Outlined.RestoreFromTrash else Icons.Outlined.Archive,
            contentDescription = if (isArchived) "استعادة" else "أرشفة",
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
