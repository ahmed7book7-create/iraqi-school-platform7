package com.iraqischool.platform.local.ui.grades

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
import androidx.compose.material.icons.automirrored.outlined.Grading
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGradeModel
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
import java.util.Locale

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
  var pendingDeleteExam by remember { mutableStateOf<ExamModel?>(null) }
  var deleteErrorAr by remember { mutableStateOf<String?>(null) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }

  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val statusColors = IraqiThemeTokens.statusColors

  val canCreate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.GRADES_EXAMS, ModuleAction.CREATE)
  val canUpdate = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.GRADES_EXAMS, ModuleAction.UPDATE)
  val canApproveLock = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.GRADES_EXAMS, ModuleAction.APPROVE_LOCK)
  val canDelete = LocalPermissionPolicy.isAllowed(state.activeRole, SchoolModule.GRADES_EXAMS, ModuleAction.DELETE)

  val selectedExam = state.selectedExam
  val activeCountBySection = remember(state.students) {
    state.students
      .filter { !it.isArchived && it.enrollmentStatus == StudentEnrollmentStatus.ACTIVE }
      .groupingBy { it.sectionId }
      .eachCount()
  }
  val hasExamFilters = state.searchQuery.isNotBlank() || state.statusFilter != null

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
          FloatingActionButton(
            onClick = { dialogErrorAr = null; showCreateExam = true },
            containerColor = domain.text,
            contentColor = domain.onFilled,
            modifier = Modifier.testTag("add_exam_fab"),
          ) {
            Icon(Icons.Outlined.Add, contentDescription = "إنشاء امتحان")
          }
        } else if (selectedExam != null && !selectedExam.isLocked) {
          FloatingActionButton(
            onClick = { dialogErrorAr = null; showAddGrade = true },
            containerColor = domain.text,
            contentColor = domain.onFilled,
            modifier = Modifier.testTag("add_grade_fab"),
          ) {
            Icon(Icons.Outlined.Add, contentDescription = "إدخال درجة")
          }
        }
      }
    },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
      Column(Modifier.fillMaxSize().widthIn(max = AppComponentSizes.contentMaxWidth)) {
        Column(
          Modifier.padding(horizontal = AppSpacing.screenHorizontal, vertical = AppSpacing.sm),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          PersistentDemoDisclaimerBanner(LocalSessionManager.LOCAL_MODE_DISCLOSURE_AR)
          FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner)
        }
        if (state.isLoading) {
          StandardLoadingState(message = "جارٍ تحميل الامتحانات والدرجات…")
        } else if (state.deniedMessageAr != null) {
          Surface(
            color = statusColors.restrictedContainer,
            shape = RoundedCornerShape(AppRadii.card),
            border = BorderStroke(AppBorderWidth.hairline, statusColors.restricted.copy(alpha = 0.35f)),
            modifier = Modifier
              .fillMaxWidth()
              .padding(AppSpacing.screenHorizontal)
              .testTag("grades_access_denied"),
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
        } else if (selectedExam != null) {
          val eligibleCount = activeCountBySection[selectedExam.sectionId] ?: 0
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
              start = AppSpacing.screenHorizontal,
              end = AppSpacing.screenHorizontal,
              top = AppSpacing.sm,
              bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
          ) {
            item {
              ExamDetailHeaderCard(
                exam = selectedExam,
                eligibleActiveStudentsCount = eligibleCount,
                canUpdate = canUpdate,
                canApproveLock = canApproveLock,
                onSubmitReview = { viewModel.submitForReview(selectedExam.id) },
                onApproveLock = { viewModel.approveAndLock(selectedExam.id) },
                onReturnDraft = { dialogErrorAr = null; returnDraftTargetExam = selectedExam },
                onReopenLocked = { dialogErrorAr = null; reopenTargetExam = selectedExam },
              )
            }
            item {
              DomainSectionHeader(
                title = "درجات الطلاب",
                subtitle = if (selectedExam.isLocked) "القائمة مقفلة بعد الاعتماد" else "اضغط أيقونة التعديل لتحديث درجة طالب",
                icon = Icons.AutoMirrored.Outlined.Grading,
                domainPalette = domain,
                trailingCountLabel = "${state.selectedExamGrades.size} درجة",
              )
            }
            if (state.selectedExamGrades.isEmpty()) {
              item {
                GamifiedEmptyState(
                  title = "لا توجد درجات مرصودة بعد",
                  description = "ابدأ بإدخال درجات الطلاب لهذا الامتحان لاحتساب المعدل ونسبة النجاح بدقة.",
                  icon = Icons.AutoMirrored.Outlined.Grading,
                  domainPalette = domain,
                  actionLabel = if (canCreate && !selectedExam.isLocked) "إدخال درجة طالب" else null,
                  onActionClick = if (canCreate && !selectedExam.isLocked) {
                    { dialogErrorAr = null; showAddGrade = true }
                  } else {
                    null
                  },
                )
              }
            } else {
              items(state.selectedExamGrades, key = { it.id }) { g ->
                Surface(
                  color = MaterialTheme.colorScheme.surfaceContainerLowest,
                  shape = RoundedCornerShape(AppRadii.medium),
                  border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("grade_row_${g.studentCode}"),
                ) {
                  Row(
                    modifier = Modifier.padding(
                      start = AppSpacing.md,
                      end = AppSpacing.xs,
                      top = AppSpacing.sm,
                      bottom = AppSpacing.sm,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                      Row(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text(
                          text = "${g.studentName} (${g.studentCode})",
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.SemiBold,
                          color = MaterialTheme.colorScheme.onSurface,
                          modifier = Modifier.weight(1f, fill = false),
                        )
                        GradePassFailBadge(
                          passed = g.passed,
                          label = if (g.passed) "ناجح • ${g.gradeBandAr}" else "راسب • ${g.gradeBandAr}",
                        )
                      }
                      Text(
                        text = "الدرجة: ${g.score} / ${g.maxScore} • ${String.format(Locale.US, "%.1f%%", g.percentage)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      if (g.note.isNotBlank()) {
                        Text(
                          text = "ملاحظة: ${g.note}",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                    if (g.isLocked) {
                      Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "درجة مقفلة",
                        tint = domain.text,
                        modifier = Modifier.padding(end = AppSpacing.sm).size(AppComponentSizes.iconMd),
                      )
                    } else if (canUpdate) {
                      IconButton(
                        onClick = { dialogErrorAr = null; editingGrade = g },
                        modifier = Modifier.testTag("edit_grade_${g.studentCode}"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Edit,
                          contentDescription = "تعديل درجة ${g.studentName}",
                          modifier = Modifier.size(AppComponentSizes.iconMd),
                        )
                      }
                    }
                  }
                }
              }
            }
            item { Spacer(Modifier.height(AppSpacing.md)) }
          }
        } else {
          SecondaryTabRow(selectedTabIndex = tabIndex) {
            Tab(
              selected = tabIndex == 0,
              onClick = { tabIndex = 0 },
              text = { Text("الامتحانات") },
              modifier = Modifier.testTag("grades_tab_exams"),
            )
            Tab(
              selected = tabIndex == 1,
              onClick = { tabIndex = 1 },
              text = { Text("ملخص الطلاب") },
              modifier = Modifier.testTag("grades_tab_summaries"),
            )
          }
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
              start = AppSpacing.screenHorizontal,
              end = AppSpacing.screenHorizontal,
              top = AppSpacing.md,
              bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
          ) {
            if (tabIndex == 0) {
              item { ExamsOverviewSummaryCard(exams = state.exams) }
              item {
                OutlinedTextField(
                  value = state.searchQuery,
                  onValueChange = viewModel::updateSearch,
                  placeholder = { Text("بحث بالعنوان أو المادة أو الشعبة…") },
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
                  modifier = Modifier.fillMaxWidth().testTag("exam_search_input"),
                )
              }
              item {
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                  verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                  FilterChip(
                    selected = state.statusFilter == null,
                    onClick = { viewModel.selectStatusFilter(null) },
                    label = { Text("الكل") },
                    modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
                  )
                  GradeWorkflowStatus.entries.forEach { st ->
                    val visual = examStatusVisual(st)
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
                        .testTag("exam_status_filter_${st.name}"),
                    )
                  }
                }
              }
              item {
                DomainSectionHeader(
                  title = "قائمة الامتحانات",
                  subtitle = "اضغط أي امتحان لعرض الدرجات ودورة الاعتماد",
                  icon = Icons.Outlined.AssignmentTurnedIn,
                  domainPalette = domain,
                  trailingCountLabel = "${state.filteredExams.size} امتحان",
                )
              }
              if (state.filteredExams.isEmpty()) {
                item {
                  GamifiedEmptyState(
                    title = if (hasExamFilters) "لا توجد امتحانات مطابقة" else "لا توجد امتحانات مسجلة بعد",
                    description = if (hasExamFilters) {
                      "جرّب تعديل عبارة البحث أو حالة الاعتماد لعرض الامتحانات."
                    } else {
                      "أنشئ أول امتحان لتبدأ برصد درجات الطلاب ومتابعة اعتمادها."
                    },
                    icon = Icons.Outlined.AssignmentTurnedIn,
                    domainPalette = domain,
                    actionLabel = when {
                      hasExamFilters -> "مسح التصفية"
                      canCreate -> "إنشاء امتحان جديد"
                      else -> null
                    },
                    onActionClick = when {
                      hasExamFilters -> {
                        {
                          viewModel.updateSearch("")
                          viewModel.selectStatusFilter(null)
                        }
                      }
                      canCreate -> {
                        { dialogErrorAr = null; showCreateExam = true }
                      }
                      else -> null
                    },
                  )
                }
              } else {
                items(state.filteredExams, key = { it.id }) { exam ->
                  ExamListRowCard(
                    exam = exam,
                    eligibleActiveStudentsCount = activeCountBySection[exam.sectionId] ?: 0,
                    canDelete = canDelete && !exam.isLocked && exam.gradedCount == 0,
                    deleteBlockedByGrades = canDelete && !exam.isLocked && exam.gradedCount > 0,
                    isBusy = state.isSaving,
                    onOpen = { viewModel.selectExam(exam.id) },
                    onDeleteRequest = {
                      deleteErrorAr = null
                      pendingDeleteExam = exam
                    },
                  )
                }
              }
            } else {
              item {
                DomainSectionHeader(
                  title = "ملخص أداء الطلاب",
                  subtitle = "محتسب من جميع الدرجات المرصودة فعلياً في المدرسة",
                  icon = Icons.Outlined.PeopleOutline,
                  domainPalette = domain,
                  trailingCountLabel = "${state.studentSummaries.size} طالب",
                )
              }
              if (state.studentSummaries.isEmpty()) {
                item {
                  GamifiedEmptyState(
                    title = "لا توجد ملخصات طلاب بعد",
                    description = "تظهر ملخصات الأداء تلقائياً بعد رصد درجات الامتحانات.",
                    icon = Icons.Outlined.PeopleOutline,
                    domainPalette = domain,
                  )
                }
              } else {
                items(state.studentSummaries, key = { it.studentId }) { summary ->
                  Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(AppRadii.medium),
                    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("student_summary_${summary.studentCode}"),
                  ) {
                    Row(
                      modifier = Modifier.padding(AppSpacing.md),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
                        Text(
                          text = "${summary.studentName} (${summary.studentCode})",
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.Bold,
                          color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                          text = "المجموع: ${summary.totalEarned} / ${summary.totalMax} • الامتحانات: ${summary.examsCount}",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                          text = "النسبة: ${if (summary.examsCount > 0) String.format(Locale.US, "%.1f%%", summary.overallPercent) else "—"}",
                          style = MaterialTheme.typography.labelLarge,
                          color = domain.text,
                        )
                      }
                      GradePassFailBadge(
                        passed = summary.passedAll,
                        label = summary.resultBandAr,
                      )
                    }
                  }
                }
              }
            }
            item { Spacer(Modifier.height(AppSpacing.md)) }
          }
        }
      }
    }
  }

  // Dialogs invoked after Scaffold so inline LocalAlertDialogRenderer tests stack cleanly on top.
  if (showCreateExam) {
    CreateExamDialog(
      sections = state.sections,
      subjects = state.subjects,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreateExam = false
          dialogErrorAr = null
        }
      },
      onSave = { secId, subjId, title, type, date, max, pass ->
        dialogErrorAr = null
        viewModel.createExam(
          secId,
          subjId,
          title,
          type,
          date,
          max,
          pass,
          onSuccess = {
            showCreateExam = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  if ((showAddGrade || editingGrade != null) && selectedExam != null) {
    val sectionStudents = state.students.filter { it.sectionId == selectedExam.sectionId }
    RecordGradeDialog(
      exam = selectedExam,
      sectionStudents = sectionStudents,
      existing = editingGrade,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showAddGrade = false
          editingGrade = null
          dialogErrorAr = null
        }
      },
      onSave = { stdId, score, note ->
        dialogErrorAr = null
        viewModel.saveGrade(
          selectedExam.id,
          stdId,
          score,
          note,
          onSuccess = {
            showAddGrade = false
            editingGrade = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  reopenTargetExam?.let { exam ->
    ReasonConfirmDialog(
      title = "إعادة فتح امتحان معتمد ومقفل",
      label = "السبب الرسمي لإعادة الفتح (إلزامي، 5 أحرف على الأقل)",
      confirmText = "إعادة فتح للمراجعة",
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          reopenTargetExam = null
          dialogErrorAr = null
        }
      },
      onConfirm = { reason ->
        dialogErrorAr = null
        viewModel.reopenLockedExam(
          exam.id,
          reason,
          onSuccess = {
            reopenTargetExam = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  returnDraftTargetExam?.let { exam ->
    ReasonConfirmDialog(
      title = "إرجاع الامتحان إلى مسودة",
      label = "ملاحظة المراجعة",
      confirmText = "إرجاع إلى مسودة",
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          returnDraftTargetExam = null
          dialogErrorAr = null
        }
      },
      onConfirm = { reason ->
        dialogErrorAr = null
        viewModel.returnToDraft(
          exam.id,
          reason,
          onSuccess = {
            returnDraftTargetExam = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  pendingDeleteExam?.let { exam ->
    ConfirmDeleteDialog(
      title = "تأكيد حذف الامتحان",
      recordTypeLabel = "امتحان (${exam.examType.labelAr} — ${exam.subjectNameAr})",
      recordName = "${exam.title} • ${exam.sectionDisplayLabel}",
      warningMessage = "سيُحذف الامتحان نهائياً ولا يمكن التراجع. في حال وجود درجات مرتبطة به سيُرفض الحذف لحماية سجل الدرجات.",
      isDeleting = state.isSaving,
      errorMessage = deleteErrorAr,
      warningTone = DeleteWarningTone.HIGH_IMPACT,
      confirmLabel = "حذف",
      dialogTestTag = "exam_delete_dialog",
      confirmButtonTestTag = "exam_confirm_delete_button",
      cancelButtonTestTag = "exam_cancel_delete_button",
      errorTestTag = "exam_delete_error",
      onDismiss = {
        pendingDeleteExam = null
        deleteErrorAr = null
      },
      onConfirm = {
        deleteErrorAr = null
        viewModel.deleteExam(
          examId = exam.id,
          onSuccess = {
            pendingDeleteExam = null
            deleteErrorAr = null
          },
          onFailure = { err -> deleteErrorAr = err },
        )
      },
    )
  }
}
