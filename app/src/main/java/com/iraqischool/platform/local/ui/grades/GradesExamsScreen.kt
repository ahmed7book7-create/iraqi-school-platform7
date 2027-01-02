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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Grading
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.ExamModel
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGradeModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.StandardFilterChip
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.StandardSearchField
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
  onOpenAcademicProfile: ((studentId: String, academicYearId: String?) -> Unit)? = null,
) {
  BackHandler(onBack = {
    if (state.selectedExamId != null) viewModel.selectExam(null) else onBackClick()
  })

  var tabIndex by rememberSaveable { mutableIntStateOf(0) }
  var showCreateExam by remember { mutableStateOf(false) }
  var showAddGrade by remember { mutableStateOf(false) }
  var showFiltersSheet by remember { mutableStateOf(false) }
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
  val canViewAcademicProfile = LocalPermissionPolicy.isAllowed(
    state.activeRole,
    SchoolModule.STUDENT_MANAGEMENT,
    ModuleAction.VIEW,
  )
  val isLeadershipRole = state.activeRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
  val openProfileAction: ((String) -> Unit)? =
    if (canViewAcademicProfile && onOpenAcademicProfile != null) {
      { studentId ->
        onOpenAcademicProfile(studentId, if (isLeadershipRole) state.selectedAcademicYearId else null)
      }
    } else {
      null
    }

  val selectedExam = state.selectedExam
  val activeCountBySection = remember(state.students) {
    state.students
      .filter { !it.isArchived && it.enrollmentStatus == StudentEnrollmentStatus.ACTIVE }
      .groupingBy { it.sectionId }
      .eachCount()
  }
  val hasExamFilters = state.hasExamFilters
  val filterSections = remember(state.sections, state.assignedPairs, state.isTeacherScoped) {
    if (state.isTeacherScoped) state.availableCreateSections else state.sections
  }
  val filterSubjects = remember(state.subjects, state.assignedPairs, state.isTeacherScoped) {
    if (state.isTeacherScoped) {
      val allowedSubjectIds = state.assignedPairs.map { it.subjectId }.toSet()
      state.subjects.filter { it.id in allowedSubjectIds }
    } else {
      state.subjects
    }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = {
      PlatformTopBar(
        title = selectedExam?.title ?: "الإحصاء الدراسي",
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
          val recordedStudentIds = remember(state.selectedExamGrades) {
            state.selectedExamGrades.map { it.studentId }.toSet()
          }
          val unrecordedStudents = remember(state.students, selectedExam.sectionId, recordedStudentIds) {
            state.students
              .filter {
                !it.isArchived &&
                  it.enrollmentStatus == StudentEnrollmentStatus.ACTIVE &&
                  it.sectionId == selectedExam.sectionId &&
                  it.id !in recordedStudentIds
              }
              .sortedBy { it.fullName }
          }
          var inlineScores by remember(selectedExam.id) { mutableStateOf<Map<String, String>>(emptyMap()) }
          var inlineErrors by remember(selectedExam.id) { mutableStateOf<Map<String, String>>(emptyMap()) }
          val unrecordedIds = remember(unrecordedStudents) { unrecordedStudents.map { it.id }.toSet() }
          val enteredEntries = remember(inlineScores, unrecordedIds) {
            inlineScores.filter { (id, text) -> id in unrecordedIds && text.isNotBlank() }
          }
          val validBatchEntries = remember(enteredEntries, selectedExam.maxScore) {
            enteredEntries.mapNotNull { (id, text) ->
              parseScoreInputOrNull(text, selectedExam.maxScore)?.let { score -> id to score }
            }
          }
          val invalidBatchCount = enteredEntries.size - validBatchEntries.size
          val rangeHint = "أدخل درجة رقمية صحيحة بين 0 و ${formatExamMaxScore(selectedExam.maxScore)}"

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
            if (!selectedExam.isLocked && canCreate && unrecordedStudents.isNotEmpty()) {
              item {
                DomainSectionHeader(
                  title = "طلاب غير مرصودة درجاتهم",
                  subtitle = "أدخل الدرجة مباشرة بجانب الطالب واحفظها منفردة أو دفعة واحدة",
                  icon = Icons.AutoMirrored.Outlined.Grading,
                  domainPalette = domain,
                  trailingCountLabel = "${unrecordedStudents.size} طالب",
                )
              }
              item {
                InlineBatchGradeBar(
                  unrecordedCount = unrecordedStudents.size,
                  enteredCount = enteredEntries.size,
                  validCount = validBatchEntries.size,
                  invalidCount = invalidBatchCount,
                  isSaving = state.isSaving,
                  onSaveAllEntered = {
                    val invalidMap = enteredEntries
                      .filter { (_, text) -> parseScoreInputOrNull(text, selectedExam.maxScore) == null }
                      .mapValues { rangeHint }
                    if (validBatchEntries.isEmpty()) {
                      inlineErrors = inlineErrors + invalidMap
                    } else {
                      viewModel.saveGradesBatch(
                        examId = selectedExam.id,
                        entries = validBatchEntries,
                      ) { savedIds, failuresByStudentId ->
                        inlineScores = inlineScores.filterKeys { it !in savedIds }
                        inlineErrors = (inlineErrors.filterKeys { it !in savedIds } + invalidMap + failuresByStudentId)
                      }
                    }
                  },
                  onClearAll = {
                    inlineScores = emptyMap()
                    inlineErrors = emptyMap()
                  },
                )
              }
              items(unrecordedStudents, key = { "unrecorded_${it.id}" }) { student ->
                val rawText = inlineScores[student.id].orEmpty()
                UnrecordedStudentGradeRow(
                  student = student,
                  maxScore = selectedExam.maxScore,
                  scoreText = rawText,
                  errorText = inlineErrors[student.id],
                  canWrite = canCreate && !selectedExam.isLocked,
                  isSaving = state.isSaving,
                  onScoreChange = { newText ->
                    inlineScores = inlineScores + (student.id to newText)
                    inlineErrors = if (newText.isBlank()) {
                      inlineErrors - student.id
                    } else if (parseScoreInputOrNull(newText, selectedExam.maxScore) == null) {
                      inlineErrors + (student.id to rangeHint)
                    } else {
                      inlineErrors - student.id
                    }
                  },
                  onSaveSingle = {
                    val parsed = parseScoreInputOrNull(rawText, selectedExam.maxScore)
                    if (parsed == null) {
                      inlineErrors = inlineErrors + (student.id to rangeHint)
                    } else {
                      inlineErrors = inlineErrors - student.id
                      viewModel.saveGrade(
                        examId = selectedExam.id,
                        studentId = student.id,
                        score = parsed,
                        note = "",
                        onSuccess = {
                          inlineScores = inlineScores - student.id
                          inlineErrors = inlineErrors - student.id
                        },
                        onFailure = { err ->
                          inlineErrors = inlineErrors + (student.id to err)
                        },
                      )
                    }
                  },
                  onOpenProfile = openProfileAction?.let { open -> { open(student.id) } },
                )
              }
            }
            item {
              DomainSectionHeader(
                title = "درجات الطلاب المرصودة",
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
                  description = if (!selectedExam.isLocked && canCreate && unrecordedStudents.isNotEmpty()) {
                    "استخدم صفوف الرصد المباشر أعلاه لإدخال درجات الطلاب بسرعة."
                  } else {
                    "ابدأ بإدخال درجات الطلاب لهذا الامتحان لاحتساب المعدل ونسبة النجاح بدقة."
                  },
                  icon = Icons.AutoMirrored.Outlined.Grading,
                  domainPalette = domain,
                  actionLabel = if (canCreate && !selectedExam.isLocked && unrecordedStudents.isEmpty()) "إدخال درجة طالب" else null,
                  onActionClick = if (canCreate && !selectedExam.isLocked && unrecordedStudents.isEmpty()) {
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
                    if (openProfileAction != null) {
                      IconButton(
                        onClick = { openProfileAction(g.studentId) },
                        modifier = Modifier.testTag("grade_open_profile_${g.studentCode}"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Badge,
                          contentDescription = "عرض الملف الأكاديمي للطالب ${g.studentName}",
                          tint = domain.text,
                          modifier = Modifier.size(AppComponentSizes.iconMd),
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
              item {
                AcademicYearScopeBar(
                  state = state,
                  onSelectYear = viewModel::selectAcademicYear,
                )
              }
              item { ExamsOverviewSummaryCard(exams = state.exams) }
              item {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                  StandardSearchField(
                    query = state.searchQuery,
                    onQueryChange = viewModel::updateSearch,
                    placeholder = "بحث بالعنوان أو المادة أو الشعبة…",
                    testTagPrefix = "exam_search",
                    modifier = Modifier.weight(1f),
                  )
                  StandardFilterChip(
                    label = "تصفية",
                    selected = state.activeSheetFilterCount > 0,
                    leadingIcon = Icons.Outlined.Tune,
                    countText = state.activeSheetFilterCount.takeIf { it > 0 }?.toString(),
                    onClick = { showFiltersSheet = true },
                    modifier = Modifier.testTag("exams_open_filters_button"),
                  )
                }
              }
              item {
                LazyRow(
                  horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                  contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                  item {
                    StandardFilterChip(
                      label = "الكل",
                      selected = state.statusFilter == null,
                      onClick = { viewModel.selectStatusFilter(null) },
                      modifier = Modifier.testTag("exam_status_filter_ALL"),
                    )
                  }
                  items(GradeWorkflowStatus.entries, key = { it.name }) { st ->
                    val visual = examStatusVisual(st)
                    StandardFilterChip(
                      label = st.labelAr,
                      selected = state.statusFilter == st,
                      leadingIcon = visual.icon,
                      onClick = { viewModel.selectStatusFilter(st) },
                      modifier = Modifier.testTag("exam_status_filter_${st.name}"),
                    )
                  }
                }
              }
              if (state.activeSheetFilterCount > 0) {
                item {
                  ActiveExamFiltersRow(
                    state = state,
                    subjects = filterSubjects,
                    sections = filterSections,
                    onRemoveStatus = {
                      viewModel.applyExamFilters(null, state.subjectFilterId, state.sectionFilterId, state.termFilter, state.examTypeFilter)
                    },
                    onRemoveSubject = {
                      viewModel.applyExamFilters(state.statusFilter, null, state.sectionFilterId, state.termFilter, state.examTypeFilter)
                    },
                    onRemoveSection = {
                      viewModel.applyExamFilters(state.statusFilter, state.subjectFilterId, null, state.termFilter, state.examTypeFilter)
                    },
                    onRemoveTerm = {
                      viewModel.applyExamFilters(state.statusFilter, state.subjectFilterId, state.sectionFilterId, null, state.examTypeFilter)
                    },
                    onRemoveType = {
                      viewModel.applyExamFilters(state.statusFilter, state.subjectFilterId, state.sectionFilterId, state.termFilter, null)
                    },
                    onClearFiltersOnly = viewModel::clearExamFilters,
                  )
                }
              }
              item {
                DomainSectionHeader(
                  title = "قائمة الامتحانات",
                  subtitle = "اضغط أي امتحان لعرض الدرجات والرصد المباشر ودورة الاعتماد",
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
                      "جرّب تعديل عبارة البحث أو فلاتر التصفية لعرض الامتحانات."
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
                          viewModel.clearExamFilters()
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
                AcademicYearScopeBar(
                  state = state,
                  onSelectYear = viewModel::selectAcademicYear,
                )
              }
              item {
                DomainSectionHeader(
                  title = "ملخص أداء الطلاب (المعتمد فقط)",
                  subtitle = if (state.activeRole == SchoolRole.TEACHER) {
                    "ملخص درجات موادك المسندة فقط (المعتمدة وغير موزونة) — لعرض الملخص الكامل لجميع المواد المعتمدة افتح الملف الأكاديمي للطالب."
                  } else {
                    "ملخص الأداء للعام الدراسي المحدد فقط (المعتمدة وغير موزونة) — لا يُعد معدلاً وزارياً رسمياً."
                  },
                  icon = Icons.Outlined.PeopleOutline,
                  domainPalette = domain,
                  trailingCountLabel = "${state.studentSummaries.size} طالب",
                )
              }
              if (state.studentSummaries.isEmpty()) {
                item {
                  GamifiedEmptyState(
                    title = "لا توجد ملخصات طلاب بعد",
                    description = "تظهر ملخصات الأداء تلقائياً بعد اعتماد وقفل درجات الامتحانات أو تسجيل مسودات.",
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
                    Column(
                      modifier = Modifier.padding(AppSpacing.md),
                      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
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
                            text = if (summary.hasApprovedResults) {
                              "مواد معتمدة: ${summary.approvedSubjectsCount} • امتحانات معتمدة: ${summary.examsCount} (ناجح: ${summary.passedApprovedExamsCount} • راسب: ${summary.failedApprovedExamsCount})"
                            } else {
                              "لا توجد نتائج معتمدة ومقفلة بعد"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                          Text(
                            text = if (summary.hasApprovedResults) {
                              "النسبة المعتمدة (غير موزونة): ${String.format(Locale.US, "%.1f%%", summary.overallPercent)}"
                            } else {
                              "النسبة المعتمدة: —"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = domain.text,
                          )
                          if (summary.draftOrReviewCount > 0) {
                            Text(
                              text = "غير داخلة في النسبة — مسودة/قيد المراجعة: ${summary.draftOrReviewCount}",
                              style = MaterialTheme.typography.labelSmall,
                              color = statusColors.onWarningContainer,
                              modifier = Modifier.testTag("student_summary_pending_${summary.studentCode}"),
                            )
                          }
                        }
                        if (summary.hasApprovedResults) {
                          GradePassFailBadge(
                            passed = summary.passedAll,
                            label = summary.resultBandAr,
                          )
                        } else {
                          Surface(
                            color = statusColors.warningContainer,
                            shape = RoundedCornerShape(AppRadii.pill),
                          ) {
                            Text(
                              text = "بانتظار الاعتماد",
                              style = MaterialTheme.typography.labelSmall,
                              fontWeight = FontWeight.SemiBold,
                              color = statusColors.onWarningContainer,
                              modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                            )
                          }
                        }
                      }
                      if (openProfileAction != null) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.End,
                        ) {
                          TextButton(
                            onClick = { openProfileAction(summary.studentId) },
                            modifier = Modifier
                              .heightIn(min = AppComponentSizes.minTouchTarget)
                              .testTag("summary_open_profile_${summary.studentCode}"),
                          ) {
                            Icon(
                              imageVector = Icons.Outlined.Badge,
                              contentDescription = null,
                              modifier = Modifier.size(AppComponentSizes.iconSm),
                            )
                            Text("  الملف الأكاديمي")
                          }
                        }
                      }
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
  if (showFiltersSheet && selectedExam == null && tabIndex == 0) {
    ExamsFilterBottomSheet(
      state = state,
      subjects = filterSubjects,
      sections = filterSections,
      onDismiss = { showFiltersSheet = false },
      onApply = viewModel::applyExamFilters,
    )
  }

  if (showCreateExam) {
    CreateExamDialog(
      sections = state.availableCreateSections,
      subjects = state.subjects,
      subjectsForSection = state::availableCreateSubjectsForSection,
      isTeacherScoped = state.isTeacherScoped,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      defaultDateIso = state.todayIso,
      onDismiss = {
        if (!state.isSaving) {
          showCreateExam = false
          dialogErrorAr = null
        }
      },
      onSave = { secId, subjId, title, type, date, max, pass, term ->
        dialogErrorAr = null
        viewModel.createExam(
          secId,
          subjId,
          title,
          type,
          date,
          max,
          pass,
          academicTerm = term,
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

@Composable
private fun AcademicYearScopeBar(
  state: GradesExamsUiState,
  onSelectYear: (String) -> Unit,
) {
  val selectedYear = state.selectedAcademicYear ?: return
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  if (state.canSelectAcademicYear) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
      Text(
        text = "نطاق العام الدراسي",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        contentPadding = PaddingValues(vertical = 2.dp),
      ) {
        items(state.academicYears, key = { it.id }) { year ->
          val label = if (year.isArchived) "${year.label} (مؤرشف)" else year.label
          StandardFilterChip(
            label = label,
            selected = selectedYear.id == year.id,
            leadingIcon = Icons.Outlined.CalendarMonth,
            onClick = { onSelectYear(year.id) },
            modifier = Modifier.testTag("grades_year_chip_${year.id}"),
          )
        }
      }
    }
  } else {
    Surface(
      color = domain.softContainer.copy(alpha = 0.5f),
      shape = RoundedCornerShape(AppRadii.pill),
      border = BorderStroke(AppBorderWidth.hairline, domain.accent.copy(alpha = 0.3f)),
      modifier = Modifier.testTag("grades_active_year_badge"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        Icon(
          imageVector = Icons.Outlined.CalendarMonth,
          contentDescription = null,
          tint = domain.text,
          modifier = Modifier.size(AppComponentSizes.iconSm),
        )
        Text(
          text = "العام الدراسي: ${selectedYear.label}",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = domain.text,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveExamFiltersRow(
  state: GradesExamsUiState,
  subjects: List<com.iraqischool.platform.local.model.SubjectModel>,
  sections: List<com.iraqischool.platform.local.model.SectionModel>,
  onRemoveStatus: () -> Unit,
  onRemoveSubject: () -> Unit,
  onRemoveSection: () -> Unit,
  onRemoveTerm: () -> Unit,
  onRemoveType: () -> Unit,
  onClearFiltersOnly: () -> Unit,
) {
  val statusLabel = state.statusFilter?.labelAr
  val subjectLabel = state.subjectFilterId?.let { id -> subjects.firstOrNull { it.id == id }?.nameAr }
  val sectionLabel = state.sectionFilterId?.let { id -> sections.firstOrNull { it.id == id }?.displayLabel }
  val termLabel = state.termFilter?.labelAr
  val typeLabel = state.examTypeFilter?.labelAr

  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("exams_active_filters_row"),
  ) {
    statusLabel?.let {
      StandardFilterChip(
        label = it,
        selected = true,
        leadingIcon = Icons.Outlined.Close,
        onClick = onRemoveStatus,
        modifier = Modifier.testTag("active_filter_status"),
      )
    }
    subjectLabel?.let {
      StandardFilterChip(
        label = it,
        selected = true,
        leadingIcon = Icons.Outlined.Close,
        onClick = onRemoveSubject,
        modifier = Modifier.testTag("active_filter_subject"),
      )
    }
    sectionLabel?.let {
      StandardFilterChip(
        label = it,
        selected = true,
        leadingIcon = Icons.Outlined.Close,
        onClick = onRemoveSection,
        modifier = Modifier.testTag("active_filter_section"),
      )
    }
    termLabel?.let {
      StandardFilterChip(
        label = it,
        selected = true,
        leadingIcon = Icons.Outlined.Close,
        onClick = onRemoveTerm,
        modifier = Modifier.testTag("active_filter_term"),
      )
    }
    typeLabel?.let {
      StandardFilterChip(
        label = it,
        selected = true,
        leadingIcon = Icons.Outlined.Close,
        onClick = onRemoveType,
        modifier = Modifier.testTag("active_filter_type"),
      )
    }
    TextButton(
      onClick = onClearFiltersOnly,
      modifier = Modifier
        .heightIn(min = AppComponentSizes.minTouchTarget)
        .testTag("exams_clear_filters_button"),
    ) {
      Text("مسح الفلاتر")
    }
  }
}

private fun formatExamMaxScore(value: Double): String =
  if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

