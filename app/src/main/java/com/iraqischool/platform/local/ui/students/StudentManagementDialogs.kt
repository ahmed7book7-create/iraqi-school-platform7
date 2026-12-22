package com.iraqischool.platform.local.ui.students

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
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExposedDropdownMenuAnchorType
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
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudentFormDialog(
  existing: StudentModel?,
  sections: List<SectionModel>,
  onDismiss: () -> Unit,
  onSave: (
    sectionId: String,
    studentCode: String,
    fullName: String,
    gender: StudentGender,
    dateOfBirthIso: String,
    guardianName: String,
    guardianPhone: String,
    address: String,
    status: StudentEnrollmentStatus,
    notes: String,
  ) -> Unit,
) {
  var sectionId by remember { mutableStateOf(existing?.sectionId ?: sections.firstOrNull()?.id.orEmpty()) }
  var code by remember { mutableStateOf(existing?.studentCode ?: "") }
  var name by remember { mutableStateOf(existing?.fullName ?: "") }
  var gender by remember { mutableStateOf(existing?.gender ?: StudentGender.MALE) }
  var dob by remember { mutableStateOf(existing?.dateOfBirthIso ?: "2015-01-01") }
  var guardianName by remember { mutableStateOf(existing?.guardianName ?: "") }
  var guardianPhone by remember { mutableStateOf(existing?.guardianPhone ?: "") }
  var address by remember { mutableStateOf(existing?.address ?: "") }
  var status by remember { mutableStateOf(existing?.enrollmentStatus ?: StudentEnrollmentStatus.ACTIVE) }
  var notes by remember { mutableStateOf(existing?.notes ?: "") }
  var secExpanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "تسجيل طالب جديد" else "تعديل بيانات الطالب") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("الرقم المدرسي") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("student_code_input"))
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم الكامل للطالب") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("student_name_input"))
        ExposedDropdownMenuBox(expanded = secExpanded, onExpandedChange = { secExpanded = !secExpanded }) {
          val selectedSec = sections.firstOrNull { it.id == sectionId }
          OutlinedTextField(
            value = selectedSec?.let { "${it.displayLabel} (${it.activeStudentCount}/${it.capacity})" } ?: "لا توجد شعب متاحة",
            onValueChange = {},
            readOnly = true,
            label = { Text("الشعبة الدراسية") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = secExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = secExpanded, onDismissRequest = { secExpanded = false }) {
            sections.forEach { s ->
              DropdownMenuItem(
                text = { Text("${s.displayLabel} (${s.activeStudentCount}/${s.capacity})") },
                onClick = { sectionId = s.id; secExpanded = false },
              )
            }
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StudentGender.entries.forEach { g ->
            FilterChip(selected = gender == g, onClick = { gender = g }, label = { Text(g.labelAr) })
          }
        }
        OutlinedTextField(value = dob, onValueChange = { dob = it }, label = { Text("تاريخ الميلاد (ISO)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = guardianName, onValueChange = { guardianName = it }, label = { Text("اسم ولي الأمر") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("student_guardian_input"))
        OutlinedTextField(value = guardianPhone, onValueChange = { guardianPhone = it }, label = { Text("هاتف ولي الأمر") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StudentEnrollmentStatus.entries.forEach { st ->
            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.labelAr) })
          }
        }
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات (اختياري)") }, modifier = Modifier.fillMaxWidth())
      }
    },
    confirmButton = {
      Button(
        enabled = sectionId.isNotBlank(),
        onClick = { onSave(sectionId, code, name, gender, dob, guardianName, guardianPhone, address, status, notes) },
        modifier = Modifier.testTag("student_save_button"),
      ) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferStudentDialog(
  student: StudentModel,
  sections: List<SectionModel>,
  onDismiss: () -> Unit,
  onTransfer: (targetSectionId: String) -> Unit,
) {
  var targetId by remember { mutableStateOf(sections.firstOrNull { it.id != student.sectionId }?.id ?: student.sectionId) }
  var expanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("نقل الطالب: ${student.fullName}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("الشعبة الحالية: ${student.sectionDisplayLabel}")
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
          val selected = sections.firstOrNull { it.id == targetId }
          OutlinedTextField(
            value = selected?.let { "${it.displayLabel} (${it.activeStudentCount}/${it.capacity})" } ?: "اختر الشعبة",
            onValueChange = {},
            readOnly = true,
            label = { Text("الشعبة الجديدة") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            sections.forEach { s ->
              DropdownMenuItem(
                text = { Text("${s.displayLabel} (${s.activeStudentCount}/${s.capacity})") },
                onClick = { targetId = s.id; expanded = false },
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        enabled = targetId.isNotBlank() && targetId != student.sectionId,
        onClick = { onTransfer(targetId) },
        modifier = Modifier.testTag("student_transfer_confirm_button"),
      ) { Text("تأكيد النقل") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
