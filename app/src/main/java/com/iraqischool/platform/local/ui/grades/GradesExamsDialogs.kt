package com.iraqischool.platform.local.ui.grades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.iraqischool.platform.local.ui.SafeAlertDialogFrame
import com.iraqischool.platform.local.ui.UnifiedArabicDateField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.ExamModel
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentGradeModel
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton
import com.iraqischool.platform.ui.theme.AppComponentSizes

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateExamDialog(
  sections: List<SectionModel>,
  subjects: List<SubjectModel>,
  onDismiss: () -> Unit,
  onSave: (
    sectionId: String,
    subjectId: String,
    title: String,
    examType: ExamType,
    dateIso: String,
    maxScore: Double,
    passingScore: Double,
  ) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var sectionId by remember { mutableStateOf(sections.firstOrNull()?.id.orEmpty()) }
  var subjectId by remember { mutableStateOf(subjects.firstOrNull()?.id.orEmpty()) }
  var title by remember { mutableStateOf("") }
  var examType by remember { mutableStateOf(ExamType.MONTHLY) }
  var dateIso by remember { mutableStateOf("2026-12-21") }
  var maxScoreText by remember { mutableStateOf("100") }
  var passScoreText by remember { mutableStateOf("50") }
  var secExpanded by remember { mutableStateOf(false) }
  var subjExpanded by remember { mutableStateOf(false) }
  var localErrorAr by remember { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("إنشاء امتحان جديد") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        OutlinedTextField(
          value = title,
          onValueChange = { title = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("عنوان الامتحان") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("exam_title_input"),
        )
        ExposedDropdownMenuBox(
          expanded = secExpanded && !isSaving,
          onExpandedChange = { if (!isSaving) secExpanded = !secExpanded },
        ) {
          OutlinedTextField(
            value = sections.firstOrNull { it.id == sectionId }?.displayLabel ?: "اختر الشعبة",
            onValueChange = {},
            readOnly = true,
            enabled = !isSaving,
            label = { Text("الشعبة") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = secExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = secExpanded && !isSaving, onDismissRequest = { secExpanded = false }) {
            sections.forEach { s ->
              DropdownMenuItem(text = { Text(s.displayLabel) }, onClick = { sectionId = s.id; secExpanded = false; localErrorAr = null })
            }
          }
        }
        ExposedDropdownMenuBox(
          expanded = subjExpanded && !isSaving,
          onExpandedChange = { if (!isSaving) subjExpanded = !subjExpanded },
        ) {
          OutlinedTextField(
            value = subjects.firstOrNull { it.id == subjectId }?.nameAr ?: "اختر المادة",
            onValueChange = {},
            readOnly = true,
            enabled = !isSaving,
            label = { Text("المادة الدراسية") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = subjExpanded && !isSaving, onDismissRequest = { subjExpanded = false }) {
            subjects.forEach { subj ->
              DropdownMenuItem(text = { Text(subj.nameAr) }, onClick = { subjectId = subj.id; subjExpanded = false; localErrorAr = null })
            }
          }
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ExamType.entries.forEach { t ->
            FilterChip(
              selected = examType == t,
              enabled = !isSaving,
              onClick = { examType = t; localErrorAr = null },
              label = { Text(t.labelAr) },
              modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
            )
          }
        }
        UnifiedArabicDateField(
          value = dateIso,
          onValueChange = { dateIso = it; localErrorAr = null },
          enabled = !isSaving,
          label = "تاريخ الامتحان",
          fieldTestTag = "exam_date_input",
        )
        OutlinedTextField(value = maxScoreText, onValueChange = { maxScoreText = it; localErrorAr = null }, enabled = !isSaving, label = { Text("الدرجة القصوى") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("exam_max_score_input"))
        OutlinedTextField(value = passScoreText, onValueChange = { passScoreText = it; localErrorAr = null }, enabled = !isSaving, label = { Text("درجة النجاح") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("exam_pass_score_input"))
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "إنشاء",
        isSaving = isSaving,
        enabled = sectionId.isNotBlank() && subjectId.isNotBlank(),
        onClick = {
          val maxScore = maxScoreText.trim().toDoubleOrNull()
          val passScore = passScoreText.trim().toDoubleOrNull()
          when {
            title.trim().isEmpty() ->
              localErrorAr = "يرجى إدخال عنوان الامتحان."
            maxScore == null || !maxScore.isFinite() || maxScore <= 0.0 ->
              localErrorAr = "الدرجة القصوى يجب أن تكون رقماً موجباً أكبر من صفر."
            passScore == null || !passScore.isFinite() || passScore !in 0.0..maxScore ->
              localErrorAr = "درجة النجاح يجب أن تكون رقماً بين 0 والدرجة القصوى."
            else -> {
              localErrorAr = null
              onSave(sectionId, subjectId, title, examType, dateIso, maxScore, passScore)
            }
          }
        },
        modifier = Modifier.testTag("exam_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordGradeDialog(
  exam: ExamModel,
  sectionStudents: List<StudentModel>,
  existing: StudentGradeModel?,
  onDismiss: () -> Unit,
  onSave: (studentId: String, score: Double, note: String) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  val recordKey = existing?.id ?: "new_${exam.id}"
  var studentId by remember(recordKey) { mutableStateOf(existing?.studentId ?: sectionStudents.firstOrNull()?.id.orEmpty()) }
  var scoreText by remember(recordKey) { mutableStateOf(existing?.score?.toString() ?: "") }
  var note by remember(recordKey) { mutableStateOf(existing?.note ?: "") }
  var expanded by remember(recordKey) { mutableStateOf(false) }
  var localErrorAr by remember(recordKey) { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (existing == null) "إدخال درجة" else "تعديل درجة: ${existing.studentName}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        Text("الامتحان: ${exam.title} (القصوى: ${exam.maxScore})")
        if (existing == null) {
          ExposedDropdownMenuBox(
            expanded = expanded && !isSaving,
            onExpandedChange = { if (!isSaving) expanded = !expanded },
          ) {
            OutlinedTextField(
              value = sectionStudents.firstOrNull { it.id == studentId }?.fullName ?: "لا يوجد طلاب في الشعبة",
              onValueChange = {},
              readOnly = true,
              enabled = !isSaving,
              label = { Text("الطالب") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
              modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = expanded && !isSaving, onDismissRequest = { expanded = false }) {
              sectionStudents.forEach { st ->
                DropdownMenuItem(text = { Text("${st.fullName} (${st.studentCode})") }, onClick = { studentId = st.id; expanded = false; localErrorAr = null })
              }
            }
          }
        }
        OutlinedTextField(
          value = scoreText,
          onValueChange = { scoreText = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("الدرجة (0 - ${exam.maxScore})") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("grade_score_input"),
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("ملاحظة (اختياري)") },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ",
        isSaving = isSaving,
        enabled = studentId.isNotBlank(),
        onClick = {
          val parsedScore = scoreText.trim().toDoubleOrNull()
          if (parsedScore == null || !parsedScore.isFinite() || parsedScore !in 0.0..exam.maxScore) {
            localErrorAr = "الدرجة يجب أن تكون رقماً صالحاً بين 0 و ${exam.maxScore}."
            return@SafeDialogSaveButton
          }
          localErrorAr = null
          onSave(studentId, parsedScore, note)
        },
        modifier = Modifier.testTag("grade_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@Composable
fun ReasonConfirmDialog(
  title: String,
  label: String,
  confirmText: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var reason by remember(title) { mutableStateOf("") }
  var localErrorAr by remember(title) { mutableStateOf<String?>(null) }
  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text(label) },
          modifier = Modifier.fillMaxWidth().testTag("reason_input"),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = confirmText,
        isSaving = isSaving,
        onClick = {
          if (reason.trim().isEmpty()) {
            localErrorAr = "يرجى إدخال السبب قبل المتابعة."
            return@SafeDialogSaveButton
          }
          localErrorAr = null
          onConfirm(reason)
        },
        modifier = Modifier.testTag("reason_confirm_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}
