package com.iraqischool.platform.local.ui.grades

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.ui.components.StandardBottomSheetFrame
import com.iraqischool.platform.ui.components.StandardFilterChip
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

internal fun parseScoreInputOrNull(raw: String, maxScore: Double): Double? {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return null
  val parsed = trimmed.toDoubleOrNull() ?: return null
  if (!parsed.isFinite() || parsed !in 0.0..maxScore) return null
  return parsed
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InlineBatchGradeBar(
  unrecordedCount: Int,
  enteredCount: Int,
  validCount: Int,
  invalidCount: Int,
  isSaving: Boolean,
  onSaveAllEntered: () -> Unit,
  onClearAll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val statusColors = IraqiThemeTokens.statusColors
  val hasEntries = enteredCount > 0

  Surface(
    color = if (hasEntries) domain.softContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(AppRadii.medium),
    border = BorderStroke(
      AppBorderWidth.hairline,
      if (hasEntries) domain.accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("inline_grades_batch_bar"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.md),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "رصد سريع مباشر",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = when {
              invalidCount > 0 ->
                "جاهز للحفظ: $validCount • قيم تحتاج تصحيحاً: $invalidCount"
              hasEntries ->
                "أُدخلت درجات لـ $validCount من أصل $unrecordedCount طالب غير مرصود."
              else ->
                "أدخل درجات الطلاب في الصفوف أدناه واحفظ كل صف أو احفظ الكل معاً."
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (invalidCount > 0) statusColors.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (hasEntries) {
          TextButton(
            onClick = onClearAll,
            enabled = !isSaving,
            modifier = Modifier
              .heightIn(min = AppComponentSizes.minTouchTarget)
              .testTag("inline_grades_clear_button"),
          ) {
            Text("مسح")
          }
        }
      }
      if (hasEntries) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          Button(
            onClick = onSaveAllEntered,
            enabled = !isSaving && validCount > 0,
            colors = ButtonDefaults.buttonColors(
              containerColor = domain.text,
              contentColor = domain.onFilled,
            ),
            modifier = Modifier
              .heightIn(min = AppComponentSizes.minTouchTarget)
              .testTag("inline_grades_save_all_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Save,
              contentDescription = null,
              modifier = Modifier.size(AppComponentSizes.iconSm),
            )
            Text("  حفظ الدرجات المدخلة ($validCount)")
          }
        }
      }
    }
  }
}

@Composable
internal fun UnrecordedStudentGradeRow(
  student: StudentModel,
  maxScore: Double,
  scoreText: String,
  errorText: String?,
  canWrite: Boolean,
  isSaving: Boolean,
  onScoreChange: (String) -> Unit,
  onSaveSingle: () -> Unit,
  onOpenProfile: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val statusColors = IraqiThemeTokens.statusColors
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val hasError = !errorText.isNullOrBlank()
  val isValidReady = parseScoreInputOrNull(scoreText, maxScore) != null

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.medium),
    border = BorderStroke(
      AppBorderWidth.hairline,
      if (hasError) statusColors.error.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("unrecorded_grade_row_${student.studentCode}"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.md),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = student.fullName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "الرمز: ${student.studentCode}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          color = statusColors.warningContainer,
          shape = RoundedCornerShape(AppRadii.pill),
        ) {
          Text(
            text = "غير مرصودة",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = statusColors.onWarningContainer,
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
          )
        }
        if (onOpenProfile != null) {
          IconButton(
            onClick = onOpenProfile,
            enabled = !isSaving,
            modifier = Modifier.testTag("unrecorded_grade_open_profile_${student.studentCode}"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Badge,
              contentDescription = "عرض الملف الأكاديمي للطالب ${student.fullName}",
              tint = domain.text,
              modifier = Modifier.size(AppComponentSizes.iconMd),
            )
          }
        }
      }

      if (canWrite) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          OutlinedTextField(
            value = scoreText,
            onValueChange = onScoreChange,
            enabled = !isSaving,
            isError = hasError,
            singleLine = true,
            label = { Text("الدرجة (0 - ${formatMaxScore(maxScore)})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(AppRadii.input),
            modifier = Modifier
              .weight(1f)
              .widthIn(min = 120.dp)
              .testTag("inline_grade_input_${student.studentCode}"),
          )
          Button(
            onClick = onSaveSingle,
            enabled = !isSaving && scoreText.isNotBlank(),
            colors = ButtonDefaults.buttonColors(
              containerColor = if (isValidReady) domain.text else MaterialTheme.colorScheme.secondary,
              contentColor = if (isValidReady) domain.onFilled else MaterialTheme.colorScheme.onSecondary,
            ),
            modifier = Modifier
              .heightIn(min = AppComponentSizes.minTouchTarget)
              .testTag("inline_grade_save_${student.studentCode}"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Check,
              contentDescription = null,
              modifier = Modifier.size(AppComponentSizes.iconSm),
            )
            Text("  حفظ")
          }
        }
      }

      if (hasError) {
        Text(
          text = errorText.orEmpty(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag("inline_grade_error_${student.studentCode}"),
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ExamsFilterBottomSheet(
  state: GradesExamsUiState,
  subjects: List<SubjectModel>,
  sections: List<SectionModel>,
  onDismiss: () -> Unit,
  onApply: (
    status: GradeWorkflowStatus?,
    subjectId: String?,
    sectionId: String?,
    term: AcademicTerm?,
    examType: ExamType?,
  ) -> Unit,
) {
  var draftStatus by remember(state.statusFilter) { mutableStateOf(state.statusFilter) }
  var draftSubjectId by remember(state.subjectFilterId) { mutableStateOf(state.subjectFilterId) }
  var draftSectionId by remember(state.sectionFilterId) { mutableStateOf(state.sectionFilterId) }
  var draftTerm by remember(state.termFilter) { mutableStateOf(state.termFilter) }
  var draftExamType by remember(state.examTypeFilter) { mutableStateOf(state.examTypeFilter) }

  val draftCount = (if (draftStatus != null) 1 else 0) +
    (if (draftSubjectId != null) 1 else 0) +
    (if (draftSectionId != null) 1 else 0) +
    (if (draftTerm != null) 1 else 0) +
    (if (draftExamType != null) 1 else 0)

  val previewCount = remember(state.exams, state.searchQuery, draftStatus, draftSubjectId, draftSectionId, draftTerm, draftExamType) {
    state.filterExams(
      status = draftStatus,
      subjectId = draftSubjectId,
      sectionId = draftSectionId,
      term = draftTerm,
      examType = draftExamType,
      query = state.searchQuery,
    ).size
  }

  StandardBottomSheetFrame(
    title = "تصفية الامتحانات",
    subtitle = "حدّد المادة أو الشعبة أو الفصل الدراسي أو نوع الامتحان وحالة الاعتماد.",
    onDismissRequest = onDismiss,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f, fill = false)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      FilterChipGroup(title = "حالة الاعتماد") {
        StandardFilterChip(
          label = "الكل",
          selected = draftStatus == null,
          onClick = { draftStatus = null },
        )
        GradeWorkflowStatus.entries.forEach { st ->
          val visual = examStatusVisual(st)
          StandardFilterChip(
            label = st.labelAr,
            selected = draftStatus == st,
            leadingIcon = visual.icon,
            onClick = { draftStatus = st },
            modifier = Modifier.testTag("exam_sheet_status_${st.name}"),
          )
        }
      }

      if (subjects.isNotEmpty()) {
        FilterChipGroup(title = "المادة الدراسية") {
          StandardFilterChip(
            label = "كل المواد",
            selected = draftSubjectId == null,
            onClick = { draftSubjectId = null },
          )
          subjects.forEach { subj ->
            StandardFilterChip(
              label = subj.nameAr,
              selected = draftSubjectId == subj.id,
              onClick = { draftSubjectId = subj.id },
              modifier = Modifier.testTag("exam_sheet_subject_${subj.id}"),
            )
          }
        }
      }

      if (sections.isNotEmpty()) {
        FilterChipGroup(title = "الشعبة الدراسية") {
          StandardFilterChip(
            label = "كل الشعب",
            selected = draftSectionId == null,
            onClick = { draftSectionId = null },
          )
          sections.forEach { sec ->
            StandardFilterChip(
              label = sec.displayLabel,
              selected = draftSectionId == sec.id,
              onClick = { draftSectionId = sec.id },
              modifier = Modifier.testTag("exam_sheet_section_${sec.id}"),
            )
          }
        }
      }

      FilterChipGroup(title = "الفصل الدراسي") {
        StandardFilterChip(
          label = "كل الفصول",
          selected = draftTerm == null,
          onClick = { draftTerm = null },
        )
        AcademicTerm.entries.forEach { term ->
          StandardFilterChip(
            label = term.labelAr,
            selected = draftTerm == term,
            onClick = { draftTerm = term },
            modifier = Modifier.testTag("exam_sheet_term_${term.name}"),
          )
        }
      }

      FilterChipGroup(title = "نوع الامتحان") {
        StandardFilterChip(
          label = "كل الأنواع",
          selected = draftExamType == null,
          onClick = { draftExamType = null },
        )
        ExamType.entries.forEach { type ->
          StandardFilterChip(
            label = type.labelAr,
            selected = draftExamType == type,
            onClick = { draftExamType = type },
            modifier = Modifier.testTag("exam_sheet_type_${type.name}"),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(
        onClick = {
          draftStatus = null
          draftSubjectId = null
          draftSectionId = null
          draftTerm = null
          draftExamType = null
        },
        enabled = draftCount > 0,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = AppComponentSizes.minTouchTarget)
          .testTag("exam_sheet_reset_button"),
      ) {
        Text("مسح الكل")
      }
      Button(
        onClick = {
          onApply(draftStatus, draftSubjectId, draftSectionId, draftTerm, draftExamType)
          onDismiss()
        },
        modifier = Modifier
          .weight(1f)
          .heightIn(min = AppComponentSizes.minTouchTarget)
          .testTag("exam_sheet_apply_button"),
      ) {
        Text("عرض النتائج ($previewCount)")
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChipGroup(
  title: String,
  content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      content()
    }
  }
}

private fun formatMaxScore(value: Double): String =
  if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
