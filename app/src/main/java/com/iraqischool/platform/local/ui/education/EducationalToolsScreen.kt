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
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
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
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SecurityNoticeCard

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

  if (showCreatePlan) {
    CreateLessonPlanDialog(
      defaultDateIso = state.todayIso,
      academicYears = state.academicYears,
      gradeLevels = state.gradeLevels,
      sections = state.sections,
      subjects = state.subjects,
      onDismiss = { showCreatePlan = false },
      onConfirm = { yearId, gradeId, subjectId, sectionId, title, unit, dateIso, dur, obj, act, hw, status ->
        showCreatePlan = false
        viewModel.createLessonPlan(yearId, gradeId, subjectId, sectionId, title, unit, dateIso, dur, obj, act, hw, status)
      },
    )
  }

  if (showCreateQuestion) {
    CreateQuestionDialog(
      academicYears = state.academicYears,
      gradeLevels = state.gradeLevels,
      subjects = state.subjects,
      onDismiss = { showCreateQuestion = false },
      onConfirm = { yearId, gradeId, subjectId, qText, qType, diff, options, ans, marks ->
        showCreateQuestion = false
        viewModel.createQuestion(yearId, gradeId, subjectId, qText, qType, diff, options, ans, marks)
      },
    )
  }

  if (showCreateNote) {
    CreateClassroomNoteDialog(
      defaultDateIso = state.todayIso,
      sections = state.sections,
      subjects = state.subjects,
      students = state.students,
      onDismiss = { showCreateNote = false },
      onConfirm = { sectionId, subjectId, studentId, dateIso, cat, rating, obs, action ->
        showCreateNote = false
        viewModel.createClassroomNote(sectionId, subjectId, studentId, dateIso, cat, rating, obs, action)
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
        state.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        state.deniedMessageAr != null -> {
          Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR)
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
              item { PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR) }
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
                  if (state.filteredPlans.isEmpty()) {
                    item { Text("لا توجد خطط دروس مطابقة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                  } else {
                    items(state.filteredPlans, key = { it.id }) { plan ->
                      LessonPlanCard(
                        plan = plan,
                        canUpdate = state.canUpdate,
                        canDelete = state.canDelete,
                        onChangeStatus = { next -> viewModel.updateLessonPlanStatus(plan.id, next) },
                        onDelete = { viewModel.deleteLessonPlan(plan.id) },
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
                  if (state.filteredQuestions.isEmpty()) {
                    item { Text("لا توجد أسئلة مطابقة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                  } else {
                    items(state.filteredQuestions, key = { it.id }) { question ->
                      QuestionCard(
                        question = question,
                        canDelete = state.canDelete,
                        onDelete = { viewModel.deleteQuestion(question.id) },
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
                  if (state.filteredNotes.isEmpty()) {
                    item { Text("لا توجد ملاحظات صفية مطابقة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                  } else {
                    items(state.filteredNotes, key = { it.id }) { note ->
                      ClassroomNoteCard(
                        note = note,
                        canDelete = state.canDelete,
                        onDelete = { viewModel.deleteClassroomNote(note.id) },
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
            TextButton(onClick = { onChangeStatus(next) }, modifier = Modifier.height(48.dp)) {
              Text("تحويل إلى: ${next.labelAr}")
            }
          }
          if (canDelete) {
            IconButton(onClick = onDelete) {
              Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الخطة", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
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
          IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف السؤال", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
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
          IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الملاحظة", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
          }
        }
      }
    }
  }
}
