package com.iraqischool.platform.local.ui.education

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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import com.iraqischool.platform.local.model.AssessmentNoteCategory
import com.iraqischool.platform.local.model.BankQuestionModel
import com.iraqischool.platform.local.model.ClassroomAssessmentNoteModel
import com.iraqischool.platform.local.model.LessonPlanModel
import com.iraqischool.platform.local.model.LessonPlanStatus
import com.iraqischool.platform.local.model.QuestionDifficulty
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EducationalToolsScreen(
  state: EducationalToolsUiState,
  onBackClick: () -> Unit,
  viewModel: EducationalToolsViewModel,
) {
  BackHandler(onBack = onBackClick)
  var showCreatePlan by remember { mutableStateOf(false) }
  var showCreateQuestion by remember { mutableStateOf(false) }
  var showCreateNote by remember { mutableStateOf(false) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }
  var pendingDelete by remember { mutableStateOf<EduPendingDelete?>(null) }
  var deleteErrorAr by remember { mutableStateOf<String?>(null) }
  val domain = IraqiThemeTokens.domainColors.academicSchool

  pendingDelete?.let { target ->
    val (title, typeLabel, recordName, warning, confirmTag) = when (target) {
      is EduPendingDelete.LessonPlan -> EduDeleteMeta(
        title = "تأكيد حذف خطة الدرس",
        typeLabel = "خطة درس",
        recordName = "${target.plan.title} (${target.plan.subjectNameAr})",
        warning = "ستُحذف خطة الدرس ومحتواها نهائياً ولا يمكن التراجع عن هذا الإجراء.",
        confirmTag = "edu_confirm_delete_plan_button",
      )
      is EduPendingDelete.Question -> EduDeleteMeta(
        title = "تأكيد حذف السؤال",
        typeLabel = "سؤال في بنك الأسئلة",
        recordName = target.question.questionText.take(80),
        warning = "سيُحذف السؤال وإجابته النموذجية من بنك الأسئلة نهائياً ولا يمكن التراجع.",
        confirmTag = "edu_confirm_delete_question_button",
      )
      is EduPendingDelete.ClassroomNote -> EduDeleteMeta(
        title = "تأكيد حذف الملاحظة الصفية",
        typeLabel = "ملاحظة تقييم صفي",
        recordName = "${target.note.studentName} — ${target.note.category.labelAr} (${target.note.noteDateIso})",
        warning = "ستُحذف ملاحظة التقييم الصفي نهائياً ولا يمكن التراجع عن هذا الإجراء.",
        confirmTag = "edu_confirm_delete_note_button",
      )
    }
    ConfirmDeleteDialog(
      title = title,
      recordTypeLabel = typeLabel,
      recordName = recordName,
      warningMessage = warning,
      isDeleting = state.isSaving,
      errorMessage = deleteErrorAr,
      warningTone = DeleteWarningTone.STANDARD,
      dialogTestTag = "edu_delete_dialog",
      confirmButtonTestTag = confirmTag,
      cancelButtonTestTag = "edu_cancel_delete_button",
      errorTestTag = "edu_delete_error",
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
          is EduPendingDelete.LessonPlan -> viewModel.deleteLessonPlan(target.plan.id, onSuccess = onOk, onFailure = onErr)
          is EduPendingDelete.Question -> viewModel.deleteQuestion(target.question.id, onSuccess = onOk, onFailure = onErr)
          is EduPendingDelete.ClassroomNote -> viewModel.deleteClassroomNote(target.note.id, onSuccess = onOk, onFailure = onErr)
        }
      },
    )
  }

  if (showCreatePlan) {
    CreateLessonPlanDialog(
      defaultDateIso = state.todayIso,
      academicYears = state.academicYears,
      gradeLevels = state.gradeLevels,
      sections = state.sections,
      subjects = state.subjects,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreatePlan = false
          dialogErrorAr = null
        }
      },
      onConfirm = { yearId, gradeId, subjectId, sectionId, title, unit, dateIso, dur, obj, act, hw, status ->
        dialogErrorAr = null
        viewModel.createLessonPlan(
          yearId,
          gradeId,
          subjectId,
          sectionId,
          title,
          unit,
          dateIso,
          dur,
          obj,
          act,
          hw,
          status,
          onSuccess = {
            showCreatePlan = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  if (showCreateQuestion) {
    CreateQuestionDialog(
      academicYears = state.academicYears,
      gradeLevels = state.gradeLevels,
      subjects = state.subjects,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreateQuestion = false
          dialogErrorAr = null
        }
      },
      onConfirm = { yearId, gradeId, subjectId, qText, qType, diff, options, ans, marks ->
        dialogErrorAr = null
        viewModel.createQuestion(
          yearId,
          gradeId,
          subjectId,
          qText,
          qType,
          diff,
          options,
          ans,
          marks,
          onSuccess = {
            showCreateQuestion = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  if (showCreateNote) {
    CreateClassroomNoteDialog(
      defaultDateIso = state.todayIso,
      sections = state.sections,
      subjects = state.subjects,
      students = state.students,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreateNote = false
          dialogErrorAr = null
        }
      },
      onConfirm = { sectionId, subjectId, studentId, dateIso, cat, rating, obs, action ->
        dialogErrorAr = null
        viewModel.createClassroomNote(
          sectionId,
          subjectId,
          studentId,
          dateIso,
          cat,
          rating,
          obs,
          action,
          onSuccess = {
            showCreateNote = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = { PlatformTopBar(title = "الأدوات التعليمية • ${state.activeRole.arabicLabel()}", onBackClick = onBackClick) },
    floatingActionButton = {
      if (state.deniedMessageAr == null && !state.isLoading && state.canCreate) {
        FloatingActionButton(
          onClick = {
            dialogErrorAr = null
            when (state.activeTab) {
              EducationalToolTab.LESSON_PLANS -> showCreatePlan = true
              EducationalToolTab.QUESTION_BANK -> showCreateQuestion = true
              EducationalToolTab.CLASSROOM_NOTES -> showCreateNote = true
            }
          },
          modifier = Modifier.testTag("edu_fab_add"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = "إضافة")
        }
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
      when {
        state.isLoading -> StandardLoadingState(
          message = "جارٍ تحميل الأدوات التعليمية…",
          modifier = Modifier.align(Alignment.Center),
        )
        state.deniedMessageAr != null -> {
          Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            PersistentDemoDisclaimerBanner(LocalSessionManager.LOCAL_MODE_DISCLOSURE_AR)
            SecurityNoticeCard(icon = Icons.Outlined.Lock, text = state.deniedMessageAr)
            OutlinedButton(
              onClick = onBackClick,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("edu_denied_back_button"),
            ) { Text("العودة إلى الرئيسية") }
          }
        }
        else -> {
          Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
            PrimaryTabRow(selectedTabIndex = state.activeTab.ordinal) {
              EducationalToolTab.entries.forEach { tab ->
                Tab(
                  selected = state.activeTab == tab,
                  onClick = { viewModel.selectTab(tab) },
                  text = { Text(tab.labelAr) },
                  modifier = Modifier.testTag(tab.testTag),
                )
              }
            }

            LazyColumn(
              modifier = Modifier.fillMaxSize().testTag("edu_list"),
              contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              item { PersistentDemoDisclaimerBanner(LocalSessionManager.LOCAL_MODE_DISCLOSURE_AR) }
              item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }
              item {
                OutlinedTextField(
                  value = state.searchQuery,
                  onValueChange = viewModel::updateSearch,
                  singleLine = true,
                  leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                  trailingIcon = if (state.searchQuery.isNotEmpty()) {
                    {
                      IconButton(onClick = { viewModel.updateSearch("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "مسح البحث")
                      }
                    }
                  } else null,
                  label = { Text("بحث في ${state.activeTab.labelAr}") },
                  modifier = Modifier.fillMaxWidth().testTag("edu_search_input"),
                )
              }

              when (state.activeTab) {
                EducationalToolTab.LESSON_PLANS -> {
                  item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      FilterChip(
                        selected = state.selectedPlanStatus == null,
                        onClick = { viewModel.selectPlanStatus(null) },
                        label = { Text("الكل (${state.lessonPlans.size})") },
                        modifier = Modifier.height(48.dp),
                      )
                      LessonPlanStatus.entries.forEach { st ->
                        FilterChip(
                          selected = state.selectedPlanStatus == st,
                          onClick = { viewModel.selectPlanStatus(st) },
                          label = { Text(st.labelAr) },
                          modifier = Modifier.height(48.dp),
                        )
                      }
                    }
                  }
                  val hasPlanFilters = state.searchQuery.isNotBlank() || state.selectedPlanStatus != null
                  item {
                    DomainSectionHeader(
                      title = "خطط الدروس",
                      domainPalette = domain,
                      icon = AppIcons.lessonBook,
                      trailingCountLabel = "${state.filteredPlans.size} خطة",
                    )
                  }
                  if (state.filteredPlans.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد خطط دروس مطابقة",
                        description = if (hasPlanFilters) {
                          "جرّب مسح البحث أو تغيير حالة الخطة المختارة."
                        } else {
                          "أنشئ خطة درس جديدة لتوثيق الأهداف والأنشطة والواجبات."
                        },
                        icon = AppIcons.lessonBook,
                        domainPalette = domain,
                        actionLabel = when {
                          hasPlanFilters -> "مسح التصفية"
                          state.canCreate -> "إضافة خطة درس"
                          else -> null
                        },
                        onActionClick = when {
                          hasPlanFilters -> {
                            {
                              viewModel.updateSearch("")
                              viewModel.selectPlanStatus(null)
                            }
                          }
                          state.canCreate -> {
                            { dialogErrorAr = null; showCreatePlan = true }
                          }
                          else -> null
                        },
                      )
                    }
                  } else {
                    items(state.filteredPlans, key = { it.id }) { plan ->
                      LessonPlanCard(
                        plan = plan,
                        canUpdate = state.canUpdate,
                        canDelete = state.canDelete,
                        isBusy = state.isSaving,
                        onChangeStatus = { next -> viewModel.updateLessonPlanStatus(plan.id, next) },
                        onDelete = {
                          deleteErrorAr = null
                          pendingDelete = EduPendingDelete.LessonPlan(plan)
                        },
                      )
                    }
                  }
                }
                EducationalToolTab.QUESTION_BANK -> {
                  item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      FilterChip(
                        selected = state.selectedDifficulty == null,
                        onClick = { viewModel.selectDifficulty(null) },
                        label = { Text("الكل (${state.questions.size})") },
                        modifier = Modifier.height(48.dp),
                      )
                      QuestionDifficulty.entries.forEach { diff ->
                        FilterChip(
                          selected = state.selectedDifficulty == diff,
                          onClick = { viewModel.selectDifficulty(diff) },
                          label = { Text(diff.labelAr) },
                          modifier = Modifier.height(48.dp),
                        )
                      }
                    }
                  }
                  val hasQuestionFilters = state.searchQuery.isNotBlank() || state.selectedDifficulty != null
                  item {
                    DomainSectionHeader(
                      title = "بنك الأسئلة",
                      domainPalette = domain,
                      icon = Icons.Outlined.Quiz,
                      trailingCountLabel = "${state.filteredQuestions.size} سؤال",
                    )
                  }
                  if (state.filteredQuestions.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد أسئلة مطابقة",
                        description = if (hasQuestionFilters) {
                          "جرّب مسح البحث أو اختيار مستوى صعوبة آخر."
                        } else {
                          "أضف أسئلة مصنفة حسب الصعوبة لبناء بنك أسئلة المدرسة."
                        },
                        icon = Icons.Outlined.Quiz,
                        domainPalette = domain,
                        actionLabel = when {
                          hasQuestionFilters -> "مسح التصفية"
                          state.canCreate -> "إضافة سؤال"
                          else -> null
                        },
                        onActionClick = when {
                          hasQuestionFilters -> {
                            {
                              viewModel.updateSearch("")
                              viewModel.selectDifficulty(null)
                            }
                          }
                          state.canCreate -> {
                            { dialogErrorAr = null; showCreateQuestion = true }
                          }
                          else -> null
                        },
                      )
                    }
                  } else {
                    items(state.filteredQuestions, key = { it.id }) { question ->
                      QuestionCard(
                        question = question,
                        canDelete = state.canDelete,
                        isBusy = state.isSaving,
                        onDelete = {
                          deleteErrorAr = null
                          pendingDelete = EduPendingDelete.Question(question)
                        },
                      )
                    }
                  }
                }
                EducationalToolTab.CLASSROOM_NOTES -> {
                  item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      FilterChip(
                        selected = state.selectedNoteCategory == null,
                        onClick = { viewModel.selectNoteCategory(null) },
                        label = { Text("الكل (${state.classroomNotes.size})") },
                        modifier = Modifier.height(48.dp),
                      )
                      AssessmentNoteCategory.entries.forEach { cat ->
                        FilterChip(
                          selected = state.selectedNoteCategory == cat,
                          onClick = { viewModel.selectNoteCategory(cat) },
                          label = { Text(cat.labelAr) },
                          modifier = Modifier.height(48.dp),
                        )
                      }
                    }
                  }
                  val hasNoteFilters = state.searchQuery.isNotBlank() || state.selectedNoteCategory != null
                  item {
                    DomainSectionHeader(
                      title = "ملاحظات التقييم الصفي",
                      domainPalette = domain,
                      icon = Icons.Outlined.EditNote,
                      trailingCountLabel = "${state.filteredNotes.size} ملاحظة",
                    )
                  }
                  if (state.filteredNotes.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد ملاحظات صفية مطابقة",
                        description = if (hasNoteFilters) {
                          "جرّب مسح البحث أو تغيير تصنيف الملاحظات."
                        } else {
                          "سجّل أول ملاحظة تقييم صفي لمتابعة تقدم الطلبة."
                        },
                        icon = Icons.Outlined.EditNote,
                        domainPalette = domain,
                        actionLabel = when {
                          hasNoteFilters -> "مسح التصفية"
                          state.canCreate -> "إضافة ملاحظة صفية"
                          else -> null
                        },
                        onActionClick = when {
                          hasNoteFilters -> {
                            {
                              viewModel.updateSearch("")
                              viewModel.selectNoteCategory(null)
                            }
                          }
                          state.canCreate -> {
                            { dialogErrorAr = null; showCreateNote = true }
                          }
                          else -> null
                        },
                      )
                    }
                  } else {
                    items(state.filteredNotes, key = { it.id }) { note ->
                      ClassroomNoteCard(
                        note = note,
                        canDelete = state.canDelete,
                        isBusy = state.isSaving,
                        onDelete = {
                          deleteErrorAr = null
                          pendingDelete = EduPendingDelete.ClassroomNote(note)
                        },
                      )
                    }
                  }
                }
              }
              item { Spacer(Modifier.height(72.dp)) }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonPlanCard(
  plan: LessonPlanModel,
  canUpdate: Boolean,
  canDelete: Boolean,
  isBusy: Boolean,
  onChangeStatus: (LessonPlanStatus) -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("plan_card_${plan.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(plan.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        RoleBadgePill(plan.status.labelAr)
      }
      Text(
        "${plan.subjectNameAr} • ${plan.gradeLevelNameAr}${plan.sectionNameAr?.let { " — $it" } ?: ""} • ${plan.lessonDateIso} (${plan.durationMinutes} د)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (plan.unitName.isNotBlank()) Text("الوحدة: ${plan.unitName}", style = MaterialTheme.typography.bodySmall)
      if (plan.objectives.isNotBlank()) Text("الأهداف: ${plan.objectives}", style = MaterialTheme.typography.bodySmall)
      if (plan.homework.isNotBlank()) Text("الواجب: ${plan.homework}", style = MaterialTheme.typography.bodySmall)
      if (canUpdate || canDelete) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
          if (canUpdate) {
            val next = when (plan.status) {
              LessonPlanStatus.DRAFT -> LessonPlanStatus.READY
              LessonPlanStatus.READY -> LessonPlanStatus.DELIVERED
              LessonPlanStatus.DELIVERED -> LessonPlanStatus.DRAFT
            }
            TextButton(onClick = { onChangeStatus(next) }, enabled = !isBusy, modifier = Modifier.height(48.dp)) {
              Text("تحويل إلى: ${next.labelAr}")
            }
          }
          if (canDelete) {
            IconButton(
              onClick = onDelete,
              enabled = !isBusy,
              modifier = Modifier.testTag("delete_lesson_plan_${plan.id}"),
            ) {
              Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف خطة الدرس ${plan.title}", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QuestionCard(
  question: BankQuestionModel,
  canDelete: Boolean,
  isBusy: Boolean,
  onDelete: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("question_card_${question.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "${question.subjectNameAr} • ${question.gradeLevelNameAr}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
        RoleBadgePill(question.difficulty.labelAr)
      }
      Text(question.questionText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      Text("${question.questionType.labelAr} • الدرجة: ${question.marks}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      if (question.optionsText.isNotBlank()) Text("الخيارات: ${question.optionsText}", style = MaterialTheme.typography.bodySmall)
      Text("الإجابة النموذجية: ${question.correctAnswer}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
      if (canDelete) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          IconButton(
            onClick = onDelete,
            enabled = !isBusy,
            modifier = Modifier.testTag("delete_question_${question.id}"),
          ) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف السؤال ${question.questionText.take(40)}", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun ClassroomNoteCard(
  note: ClassroomAssessmentNoteModel,
  canDelete: Boolean,
  isBusy: Boolean,
  onDelete: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("note_card_${note.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(note.studentName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        RoleBadgePill("${note.rating}/5")
      }
      Text(
        "${note.category.labelAr} • ${note.subjectNameAr} • ${note.gradeLevelNameAr} — ${note.sectionNameAr} • ${note.noteDateIso}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(note.observation, style = MaterialTheme.typography.bodyMedium)
      if (note.recommendedAction.isNotBlank()) {
        Text("التوصية: ${note.recommendedAction}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
      }
      if (canDelete) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          IconButton(
            onClick = onDelete,
            enabled = !isBusy,
            modifier = Modifier.testTag("delete_note_${note.id}"),
          ) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف ملاحظة الطالب ${note.studentName}", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
          }
        }
      }
    }
  }
}

private sealed interface EduPendingDelete {
  data class LessonPlan(val plan: LessonPlanModel) : EduPendingDelete
  data class Question(val question: BankQuestionModel) : EduPendingDelete
  data class ClassroomNote(val note: ClassroomAssessmentNoteModel) : EduPendingDelete
}

private data class EduDeleteMeta(
  val title: String,
  val typeLabel: String,
  val recordName: String,
  val warning: String,
  val confirmTag: String,
)
