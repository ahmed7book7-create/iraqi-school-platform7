package com.iraqischool.platform.local.ui.grades

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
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
import com.iraqischool.platform.local.model.ExamModel
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentGradeModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GradesExamsScreen(
  state: GradesExamsUiState,
  onBackClick: () -> Unit,
  viewModel: GradesExamsViewModel,
) {
  BackHandler(onBack = {
    if (state.selectedExamId != null) viewModel.selectExam(null) else onBackClick()
  })

  var tabIndex by rememberSaveable { mutableIntStateOf(0) }
  var showCreateExam by remember { mutableStateOf(false) }
  var showAddGrade by remember { mutableStateOf(false) }
  var editingGrade by remember { mutableStateOf<StudentGradeModel?>(null) }
  var reopenTargetExam by remember { mutableStateOf<ExamModel?>(null) }
  var returnDraftTargetExam by remember { mutableStateOf<ExamModel?>(null) }

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.GRADES_EXAMS, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.GRADES_EXAMS, ModuleAction.UPDATE)
  val canApproveLock = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.GRADES_EXAMS, ModuleAction.APPROVE_LOCK)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.GRADES_EXAMS, ModuleAction.DELETE)

  val selectedExam = state.selectedExam

  if (showCreateExam) {
    CreateExamDialog(
      sections = state.sections,
      subjects = state.subjects,
      onDismiss = { showCreateExam = false },
      onSave = { secId, subjId, title, type, date, max, pass ->
        showCreateExam = false
        viewModel.createExam(secId, subjId, title, type, date, max, pass)
      },
    )
  }

  if ((showAddGrade || editingGrade != null) && selectedExam != null) {
    val sectionStudents = state.students.filter { it.sectionId == selectedExam.sectionId }
    RecordGradeDialog(
      exam = selectedExam,
      sectionStudents = sectionStudents,
      existing = editingGrade,
      onDismiss = { showAddGrade = false; editingGrade = null },
      onSave = { stdId, score, note ->
        showAddGrade = false; editingGrade = null
        viewModel.saveGrade(selectedExam.id, stdId, score, note)
      },
    )
  }

  reopenTargetExam?.let { exam ->
    ReasonConfirmDialog(
      title = "إعادة فتح امتحان معتمد ومقفل",
      label = "السبب الرسمي لإعادة الفتح (إلزامي، 5 أحرف على الأقل)",
      confirmText = "إعادة فتح للمراجعة",
      onDismiss = { reopenTargetExam = null },
      onConfirm = { reason -> reopenTargetExam = null; viewModel.reopenLockedExam(exam.id, reason) },
    )
  }

  returnDraftTargetExam?.let { exam ->
    ReasonConfirmDialog(
      title = "إرجاع الامتحان إلى مسودة",
      label = "ملاحظة المراجعة",
      confirmText = "إرجاع إلى مسودة",
      onDismiss = { returnDraftTargetExam = null },
      onConfirm = { reason -> returnDraftTargetExam = null; viewModel.returnToDraft(exam.id, reason) },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = {
      PlatformTopBar(
        title = selectedExam?.title ?: "الدرجات والامتحانات",
        onBackClick = { if (selectedExam != null) viewModel.selectExam(null) else onBackClick() },
      )
    },
    floatingActionButton = {
      if (canCreate && state.deniedMessageAr == null) {
        if (selectedExam == null && tabIndex == 0) {
          FloatingActionButton(onClick = { showCreateExam = true }, modifier = Modifier.testTag("add_exam_fab")) {
            Icon(Icons.Outlined.Add, contentDescription = "إنشاء امتحان")
          }
        } else if (selectedExam != null && !selectedExam.isLocked) {
          FloatingActionButton(onClick = { showAddGrade = true }, modifier = Modifier.testTag("add_grade_fab")) {
            Icon(Icons.Outlined.Add, contentDescription = "إدخال درجة")
          }
        }
      }
    },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
      Column(Modifier.fillMaxSize().widthIn(max = 680.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR)
          FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner)
        }
        if (state.isLoading) {
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (state.deniedMessageAr != null) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("grades_access_denied"),
          ) {
            Text(state.deniedMessageAr, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(16.dp))
          }
        } else if (selectedExam != null) {
          ExamDetailContent(
            exam = selectedExam,
            grades = state.selectedExamGrades,
            canUpdate = canUpdate,
            canApproveLock = canApproveLock,
            onEditGrade = { editingGrade = it },
            onSubmitReview = { viewModel.submitForReview(selectedExam.id) },
            onApproveLock = { viewModel.approveAndLock(selectedExam.id) },
            onReturnDraft = { returnDraftTargetExam = selectedExam },
            onReopenLocked = { reopenTargetExam = selectedExam },
          )
        } else {
          SecondaryTabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("الامتحانات") }, modifier = Modifier.testTag("grades_tab_exams"))
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("ملخص الطلاب") }, modifier = Modifier.testTag("grades_tab_summaries"))
          }
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (tabIndex == 0) {
              item {
                OutlinedTextField(
                  value = state.searchQuery,
                  onValueChange = viewModel::updateSearch,
                  placeholder = { Text("بحث بالعنوان أو المادة أو الشعبة…") },
                  leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("exam_search_input"),
                )
              }
              item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  FilterChip(selected = state.statusFilter == null, onClick = { viewModel.selectStatusFilter(null) }, label = { Text("الكل") })
                  GradeWorkflowStatus.entries.forEach { st ->
                    FilterChip(selected = state.statusFilter == st, onClick = { viewModel.selectStatusFilter(st) }, label = { Text(st.labelAr) })
                  }
                }
              }
              items(state.filteredExams, key = { it.id }) { exam ->
                ExamCard(
                  exam = exam,
                  canDelete = canDelete && !exam.isLocked,
                  onOpen = { viewModel.selectExam(exam.id) },
                  onDelete = { viewModel.deleteExam(exam.id) },
                )
              }
            } else {
              items(state.studentSummaries, key = { it.studentId }) { summary ->
                Surface(
                  color = MaterialTheme.colorScheme.surfaceContainerLowest,
                  shape = MaterialTheme.shapes.medium,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text("${summary.studentName} (${summary.studentCode})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                      Text("المجموع: ${summary.totalEarned}/${summary.totalMax} • الامتحانات: ${summary.examsCount}", style = MaterialTheme.typography.bodySmall)
                      Text("النسبة: ${summary.overallPercent}% • التقدير: ${summary.resultBandAr}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    RoleBadgePill(summary.resultBandAr)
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
private fun ExamCard(
  exam: ExamModel,
  canDelete: Boolean,
  onOpen: () -> Unit,
  onDelete: () -> Unit,
) {
  val (bg, fg) = when (exam.workflowStatus) {
    GradeWorkflowStatus.DRAFT -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    GradeWorkflowStatus.UNDER_REVIEW -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    GradeWorkflowStatus.APPROVED_LOCKED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
  }
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).testTag("exam_card_${exam.id}"),
  ) {
    Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(exam.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          RoleBadgePill(exam.workflowStatus.labelAr, containerColor = bg, contentColor = fg)
        }
        Text("${exam.subjectNameAr} • ${exam.sectionDisplayLabel} • ${exam.examType.labelAr}", style = MaterialTheme.typography.bodySmall)
        Text("التاريخ: ${exam.examDateIso} • القصوى: ${exam.maxScore} • المرصودون: ${exam.gradedCount} • المعدل: ${exam.averagePercent}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      if (exam.isLocked) Icon(Icons.Outlined.Lock, contentDescription = "مقفل", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp).size(20.dp))
      if (canDelete) {
        IconButton(onClick = onDelete) {
          Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الامتحان", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
        }
      }
    }
  }
}

@Composable
private fun ExamDetailContent(
  exam: ExamModel,
  grades: List<StudentGradeModel>,
  canUpdate: Boolean,
  canApproveLock: Boolean,
  onEditGrade: (StudentGradeModel) -> Unit,
  onSubmitReview: () -> Unit,
  onApproveLock: () -> Unit,
  onReturnDraft: () -> Unit,
  onReopenLocked: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("exam_detail_header"),
      ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${exam.subjectNameAr} — ${exam.examType.labelAr}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            RoleBadgePill(exam.workflowStatus.labelAr)
          }
          Text("${exam.sectionDisplayLabel} • ${exam.examDateIso}", style = MaterialTheme.typography.bodySmall)
          Text("الدرجة القصوى: ${exam.maxScore} • النجاح: ${exam.passingScore} • المعدل: ${exam.averagePercent}% • ناجح: ${exam.passCount} / راسب: ${exam.failCount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canUpdate && exam.workflowStatus == GradeWorkflowStatus.DRAFT) {
              OutlinedButton(onClick = onSubmitReview, modifier = Modifier.testTag("submit_exam_review_button")) {
                Text("إرسال للمراجعة")
              }
            }
            if (canApproveLock && exam.workflowStatus == GradeWorkflowStatus.UNDER_REVIEW) {
              OutlinedButton(onClick = onApproveLock, modifier = Modifier.testTag("approve_lock_exam_button")) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("  اعتماد وقفل")
              }
              TextButton(onClick = onReturnDraft) { Text("إرجاع لمسودة") }
            }
            if (canApproveLock && exam.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED) {
              OutlinedButton(onClick = onReopenLocked, modifier = Modifier.testTag("reopen_exam_button")) {
                Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("  إعادة فتح موثقة")
              }
            }
          }
        }
      }
    }
    if (grades.isEmpty()) {
      item { Text("لا توجد درجات مرصودة لهذا الامتحان بعد.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp)) }
    } else {
      items(grades, key = { it.id }) { g ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().testTag("grade_row_${g.studentCode}"),
        ) {
          Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text("${g.studentName} (${g.studentCode})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
              Text("الدرجة: ${g.score}/${g.maxScore} • ${g.percentage}% • ${g.gradeBandAr}", style = MaterialTheme.typography.bodySmall, color = if (g.passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
              if (g.note.isNotBlank()) Text("ملاحظة: ${g.note}", style = MaterialTheme.typography.labelSmall)
            }
            if (g.isLocked) {
              Icon(Icons.Outlined.Lock, contentDescription = "مقفلة", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp).size(18.dp))
            } else if (canUpdate) {
              IconButton(onClick = { onEditGrade(g) }) {
                Icon(Icons.Outlined.Edit, contentDescription = "تعديل الدرجة", modifier = Modifier.size(20.dp))
              }
            }
          }
        }
      }
    }
  }
}
