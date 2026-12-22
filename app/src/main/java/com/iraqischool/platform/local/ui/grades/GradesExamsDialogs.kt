package com.iraqischool.platform.local.ui.grades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إنشاء امتحان جديد") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("عنوان الامتحان") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("exam_title_input"),
        )
        ExposedDropdownMenuBox(expanded = secExpanded, onExpandedChange = { secExpanded = !secExpanded }) {
          OutlinedTextField(
            value = sections.firstOrNull { it.id == sectionId }?.displayLabel ?: "اختر الشعبة",
            onValueChange = {},
            readOnly = true,
            label = { Text("الشعبة") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = secExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = secExpanded, onDismissRequest = { secExpanded = false }) {
            sections.forEach { s ->
              DropdownMenuItem(text = { Text(s.displayLabel) }, onClick = { sectionId = s.id; secExpanded = false })
            }
          }
        }
        ExposedDropdownMenuBox(expanded = subjExpanded, onExpandedChange = { subjExpanded = !subjExpanded }) {
          OutlinedTextField(
            value = subjects.firstOrNull { it.id == subjectId }?.nameAr ?: "اختر المادة",
            onValueChange = {},
            readOnly = true,
            label = { Text("المادة الدراسية") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = subjExpanded, onDismissRequest = { subjExpanded = false }) {
            subjects.forEach { subj ->
              DropdownMenuItem(text = { Text(subj.nameAr) }, onClick = { subjectId = subj.id; subjExpanded = false })
            }
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ExamType.entries.forEach { t ->
            FilterChip(selected = examType == t, onClick = { examType = t }, label = { Text(t.labelAr) })
          }
        }
        OutlinedTextField(value = dateIso, onValueChange = { dateIso = it }, label = { Text("التاريخ (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = maxScoreText, onValueChange = { maxScoreText = it }, label = { Text("الدرجة القصوى") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("exam_max_score_input"))
        OutlinedTextField(value = passScoreText, onValueChange = { passScoreText = it }, label = { Text("درجة النجاح") }, singleLine = true, modifier = Modifier.fillMaxWidth())
      }
    },
    confirmButton = {
      Button(
        enabled = sectionId.isNotBlank() && subjectId.isNotBlank(),
        onClick = {
          onSave(
            sectionId,
            subjectId,
            title,
            examType,
            dateIso,
            maxScoreText.toDoubleOrNull() ?: 0.0,
            passScoreText.toDoubleOrNull() ?: 0.0,
          )
        },
        modifier = Modifier.testTag("exam_save_button"),
      ) { Text("إنشاء") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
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
) {
  var studentId by remember { mutableStateOf(existing?.studentId ?: sectionStudents.firstOrNull()?.id.orEmpty()) }
  var scoreText by remember { mutableStateOf(existing?.score?.toString() ?: "") }
  var note by remember { mutableStateOf(existing?.note ?: "") }
  var expanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "إدخال درجة" else "تعديل درجة: ${existing.studentName}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("الامتحان: ${exam.title} (القصوى: ${exam.maxScore})")
        if (existing == null) {
          ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
            OutlinedTextField(
              value = sectionStudents.firstOrNull { it.id == studentId }?.fullName ?: "لا يوجد طلاب في الشعبة",
              onValueChange = {},
              readOnly = true,
              label = { Text("الطالب") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
              modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
              sectionStudents.forEach { st ->
                DropdownMenuItem(text = { Text("${st.fullName} (${st.studentCode})") }, onClick = { studentId = st.id; expanded = false })
              }
            }
          }
        }
        OutlinedTextField(
          value = scoreText,
          onValueChange = { scoreText = it },
          label = { Text("الدرجة (0 - ${exam.maxScore})") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("grade_score_input"),
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("ملاحظة (اختياري)") },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        enabled = studentId.isNotBlank() && scoreText.toDoubleOrNull() != null,
        onClick = { onSave(studentId, scoreText.toDoubleOrNull() ?: Double.NaN, note) },
        modifier = Modifier.testTag("grade_save_button"),
      ) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
fun ReasonConfirmDialog(
  title: String,
  label: String,
  confirmText: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var reason by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      OutlinedTextField(
        value = reason,
        onValueChange = { reason = it },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth().testTag("reason_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(reason) },
        modifier = Modifier.testTag("reason_confirm_button"),
      ) { Text(confirmText) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
