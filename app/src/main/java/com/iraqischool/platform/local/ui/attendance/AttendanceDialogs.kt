package com.iraqischool.platform.local.ui.attendance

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
import com.iraqischool.platform.local.model.AttendanceRecordModel
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordAttendanceDialog(
  sections: List<SectionModel>,
  students: List<StudentModel>,
  onDismiss: () -> Unit,
  onSave: (sectionId: String, studentId: String, dateIso: String, status: AttendanceStatus, note: String) -> Unit,
) {
  var selectedSectionId by remember { mutableStateOf(sections.firstOrNull()?.id.orEmpty()) }
  val sectionStudents = remember(students, selectedSectionId) {
    students.filter { it.sectionId == selectedSectionId }
  }
  var selectedStudentId by remember(sectionStudents) {
    mutableStateOf(sectionStudents.firstOrNull()?.id.orEmpty())
  }
  var dateIso by remember { mutableStateOf("2026-12-21") }
  var status by remember { mutableStateOf(AttendanceStatus.PRESENT) }
  var note by remember { mutableStateOf("") }
  var secExpanded by remember { mutableStateOf(false) }
  var stdExpanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تسجيل حضور / غياب") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ExposedDropdownMenuBox(expanded = secExpanded, onExpandedChange = { secExpanded = !secExpanded }) {
          OutlinedTextField(
            value = sections.firstOrNull { it.id == selectedSectionId }?.displayLabel ?: "اختر الشعبة",
            onValueChange = {},
            readOnly = true,
            label = { Text("الشعبة الدراسية") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = secExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = secExpanded, onDismissRequest = { secExpanded = false }) {
            sections.forEach { s ->
              DropdownMenuItem(text = { Text(s.displayLabel) }, onClick = { selectedSectionId = s.id; secExpanded = false })
            }
          }
        }
        ExposedDropdownMenuBox(expanded = stdExpanded, onExpandedChange = { stdExpanded = !stdExpanded }) {
          OutlinedTextField(
            value = sectionStudents.firstOrNull { it.id == selectedStudentId }?.fullName ?: "لا يوجد طلاب في الشعبة",
            onValueChange = {},
            readOnly = true,
            label = { Text("الطالب") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = stdExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = stdExpanded, onDismissRequest = { stdExpanded = false }) {
            sectionStudents.forEach { st ->
              DropdownMenuItem(
                text = { Text("${st.fullName} (${st.studentCode})") },
                onClick = { selectedStudentId = st.id; stdExpanded = false },
              )
            }
          }
        }
        OutlinedTextField(
          value = dateIso,
          onValueChange = { dateIso = it },
          label = { Text("التاريخ (YYYY-MM-DD)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("attendance_date_input"),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          AttendanceStatus.entries.forEach { st ->
            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.labelAr) })
          }
        }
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
        enabled = selectedSectionId.isNotBlank() && selectedStudentId.isNotBlank(),
        onClick = { onSave(selectedSectionId, selectedStudentId, dateIso, status, note) },
        modifier = Modifier.testTag("attendance_save_button"),
      ) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditAttendanceDialog(
  existing: AttendanceRecordModel,
  onDismiss: () -> Unit,
  onSave: (AttendanceStatus, String) -> Unit,
) {
  var status by remember { mutableStateOf(existing.status) }
  var note by remember { mutableStateOf(existing.note) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تعديل حضور: ${existing.studentName}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("التاريخ: ${existing.attendanceDateIso} • ${existing.sectionDisplayLabel}")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          AttendanceStatus.entries.forEach { st ->
            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.labelAr) })
          }
        }
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("ملاحظة") },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(onClick = { onSave(status, note) }, modifier = Modifier.testTag("attendance_edit_save_button")) {
        Text("تحديث")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
