package com.iraqischool.platform.local.ui.students

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.iraqischool.platform.local.model.CalendarDateUtils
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
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton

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
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
  preselectedSectionId: String? = null,
) {
  val recordKey = existing?.id ?: "new_${preselectedSectionId.orEmpty()}"
  var sectionId by remember(recordKey) {
    mutableStateOf(
      existing?.sectionId
        ?: preselectedSectionId?.takeIf { id -> sections.any { it.id == id } }
        ?: sections.firstOrNull()?.id.orEmpty(),
    )
  }
  var code by remember(recordKey) { mutableStateOf(existing?.studentCode ?: "") }
  var name by remember(recordKey) { mutableStateOf(existing?.fullName ?: "") }
  var gender by remember(recordKey) { mutableStateOf(existing?.gender ?: StudentGender.MALE) }
  var dob by remember(recordKey) { mutableStateOf(existing?.dateOfBirthIso ?: "2015-01-01") }
  var guardianName by remember(recordKey) { mutableStateOf(existing?.guardianName ?: "") }
  var guardianPhone by remember(recordKey) { mutableStateOf(existing?.guardianPhone ?: "") }
  var address by remember(recordKey) { mutableStateOf(existing?.address ?: "") }
  var status by remember(recordKey) { mutableStateOf(existing?.enrollmentStatus ?: StudentEnrollmentStatus.ACTIVE) }
  var notes by remember(recordKey) { mutableStateOf(existing?.notes ?: "") }
  var secExpanded by remember(recordKey) { mutableStateOf(false) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (existing == null) "تسجيل طالب جديد" else "تعديل بيانات الطالب") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SafeDialogErrorBanner(externalErrorAr)
        OutlinedTextField(value = code, onValueChange = { code = it }, enabled = !isSaving, label = { Text("الرقم المدرسي") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("student_code_input"))
        OutlinedTextField(value = name, onValueChange = { name = it }, enabled = !isSaving, label = { Text("الاسم الكامل للطالب") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("student_name_input"))
        ExposedDropdownMenuBox(
          expanded = secExpanded && !isSaving,
          onExpandedChange = { if (!isSaving) secExpanded = !secExpanded },
        ) {
          val selectedSec = sections.firstOrNull { it.id == sectionId }
          OutlinedTextField(
            value = selectedSec?.let { "${it.displayLabel} (${it.activeStudentCount}/${it.capacity})" } ?: "لا توجد شعب متاحة",
            onValueChange = {},
            readOnly = true,
            enabled = !isSaving,
            label = { Text("الشعبة الدراسية") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = secExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = secExpanded && !isSaving, onDismissRequest = { secExpanded = false }) {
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
            FilterChip(selected = gender == g, enabled = !isSaving, onClick = { gender = g }, label = { Text(g.labelAr) })
          }
        }
        val todayIso = remember { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) }
        UnifiedArabicDateField(
          value = dob,
          onValueChange = { dob = it },
          enabled = !isSaving,
          label = "تاريخ الميلاد",
          maxDateIso = todayIso,
          todayIso = todayIso,
          fieldTestTag = "student_dob_input",
        )
        OutlinedTextField(value = guardianName, onValueChange = { guardianName = it }, enabled = !isSaving, label = { Text("اسم ولي الأمر") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("student_guardian_input"))
        OutlinedTextField(value = guardianPhone, onValueChange = { guardianPhone = it }, enabled = !isSaving, label = { Text("هاتف ولي الأمر") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = address, onValueChange = { address = it }, enabled = !isSaving, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StudentEnrollmentStatus.entries.forEach { st ->
            FilterChip(selected = status == st, enabled = !isSaving, onClick = { status = st }, label = { Text(st.labelAr) })
          }
        }
        OutlinedTextField(value = notes, onValueChange = { notes = it }, enabled = !isSaving, label = { Text("ملاحظات (اختياري)") }, modifier = Modifier.fillMaxWidth())
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ",
        isSaving = isSaving,
        enabled = sectionId.isNotBlank(),
        onClick = { onSave(sectionId, code, name, gender, dob, guardianName, guardianPhone, address, status, notes) },
        modifier = Modifier.testTag("student_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferStudentDialog(
  student: StudentModel,
  sections: List<SectionModel>,
  onDismiss: () -> Unit,
  onTransfer: (targetSectionId: String) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var targetId by remember(student.id) { mutableStateOf(sections.firstOrNull { it.id != student.sectionId }?.id ?: student.sectionId) }
  var expanded by remember(student.id) { mutableStateOf(false) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("نقل الطالب: ${student.fullName}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SafeDialogErrorBanner(externalErrorAr)
        Text("الشعبة الحالية: ${student.sectionDisplayLabel}")
        ExposedDropdownMenuBox(
          expanded = expanded && !isSaving,
          onExpandedChange = { if (!isSaving) expanded = !expanded },
        ) {
          val selected = sections.firstOrNull { it.id == targetId }
          OutlinedTextField(
            value = selected?.let { "${it.displayLabel} (${it.activeStudentCount}/${it.capacity})" } ?: "اختر الشعبة",
            onValueChange = {},
            readOnly = true,
            enabled = !isSaving,
            label = { Text("الشعبة الجديدة") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = expanded && !isSaving, onDismissRequest = { expanded = false }) {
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
      SafeDialogSaveButton(
        label = "تأكيد النقل",
        isSaving = isSaving,
        enabled = targetId.isNotBlank() && targetId != student.sectionId,
        onClick = { onTransfer(targetId) },
        modifier = Modifier.testTag("student_transfer_confirm_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}
