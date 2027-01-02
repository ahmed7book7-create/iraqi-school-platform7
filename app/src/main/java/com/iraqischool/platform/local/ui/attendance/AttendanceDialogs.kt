package com.iraqischool.platform.local.ui.attendance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.iraqischool.platform.local.model.AttendanceRecordModel
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.ui.UnifiedArabicDateField
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.ui.SafeAlertDialogFrame
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton
import com.iraqischool.platform.ui.theme.AppComponentSizes

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordAttendanceDialog(
  sections: List<SectionModel>,
  students: List<StudentModel>,
  onDismiss: () -> Unit,
  onSave: (sectionId: String, studentId: String, dateIso: String, status: AttendanceStatus, note: String) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
  initialSectionId: String? = null,
  initialStudentId: String? = null,
  initialDateIso: String = CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()),
  todayIso: String = CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()),
) {
  var selectedSectionId by remember(sections, initialSectionId) {
    mutableStateOf(
      initialSectionId?.takeIf { id -> sections.any { it.id == id } }
        ?: sections.firstOrNull()?.id.orEmpty(),
    )
  }
  val sectionStudents = remember(students, selectedSectionId) {
    students.filter { it.sectionId == selectedSectionId }
  }
  var selectedStudentId by remember(sectionStudents, initialStudentId) {
    mutableStateOf(
      initialStudentId?.takeIf { id -> sectionStudents.any { it.id == id } }
        ?: sectionStudents.firstOrNull()?.id.orEmpty(),
    )
  }
  var dateIso by remember(initialDateIso) { mutableStateOf(initialDateIso) }
  var status by remember { mutableStateOf(AttendanceStatus.PRESENT) }
  var note by remember { mutableStateOf("") }
  var secExpanded by remember { mutableStateOf(false) }
  var stdExpanded by remember { mutableStateOf(false) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("تسجيل حضور / غياب") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SafeDialogErrorBanner(externalErrorAr)
        ExposedDropdownMenuBox(
          expanded = secExpanded && !isSaving,
          onExpandedChange = { if (!isSaving) secExpanded = !secExpanded },
        ) {
          OutlinedTextField(
            value = sections.firstOrNull { it.id == selectedSectionId }?.displayLabel ?: "اختر الشعبة",
            onValueChange = {},
            readOnly = true,
            enabled = !isSaving,
            label = { Text("الشعبة الدراسية") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = secExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = secExpanded && !isSaving, onDismissRequest = { secExpanded = false }) {
            sections.forEach { s ->
              DropdownMenuItem(text = { Text(s.displayLabel) }, onClick = { selectedSectionId = s.id; secExpanded = false })
            }
          }
        }
        ExposedDropdownMenuBox(
          expanded = stdExpanded && !isSaving,
          onExpandedChange = { if (!isSaving) stdExpanded = !stdExpanded },
        ) {
          OutlinedTextField(
            value = sectionStudents.firstOrNull { it.id == selectedStudentId }?.fullName ?: "لا يوجد طلاب في الشعبة",
            onValueChange = {},
            readOnly = true,
            enabled = !isSaving,
            label = { Text("الطالب") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = stdExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = stdExpanded && !isSaving, onDismissRequest = { stdExpanded = false }) {
            sectionStudents.forEach { st ->
              DropdownMenuItem(
                text = { Text("${st.fullName} (${st.studentCode})") },
                onClick = { selectedStudentId = st.id; stdExpanded = false },
              )
            }
          }
        }
        UnifiedArabicDateField(
          value = dateIso,
          onValueChange = { dateIso = it },
          enabled = !isSaving,
          label = "التاريخ",
          todayIso = todayIso,
          fieldTestTag = "attendance_date_input",
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          AttendanceStatus.entries.forEach { st ->
            val visual = attendanceStatusVisual(st)
            FilterChip(
              selected = status == st,
              enabled = !isSaving,
              onClick = { status = st },
              leadingIcon = {
                Icon(
                  imageVector = visual.icon,
                  contentDescription = null,
                  modifier = Modifier.size(AppComponentSizes.iconSm),
                )
              },
              label = { Text(st.labelAr) },
              modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
            )
          }
        }
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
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
        enabled = selectedSectionId.isNotBlank() && selectedStudentId.isNotBlank(),
        onClick = { onSave(selectedSectionId, selectedStudentId, dateIso, status, note) },
        modifier = Modifier.testTag("attendance_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditAttendanceDialog(
  existing: AttendanceRecordModel,
  onDismiss: () -> Unit,
  onSave: (AttendanceStatus, String) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var status by remember(existing.id) { mutableStateOf(existing.status) }
  var note by remember(existing.id) { mutableStateOf(existing.note) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("تعديل حضور: ${existing.studentName}") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SafeDialogErrorBanner(externalErrorAr)
        Text("التاريخ: ${existing.attendanceDateIso} • ${existing.sectionDisplayLabel}")
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          AttendanceStatus.entries.forEach { st ->
            val visual = attendanceStatusVisual(st)
            FilterChip(
              selected = status == st,
              enabled = !isSaving,
              onClick = { status = st },
              leadingIcon = {
                Icon(
                  imageVector = visual.icon,
                  contentDescription = null,
                  modifier = Modifier.size(AppComponentSizes.iconSm),
                )
              },
              label = { Text(st.labelAr) },
              modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
            )
          }
        }
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          enabled = !isSaving,
          label = { Text("ملاحظة") },
          modifier = Modifier.fillMaxWidth().testTag("attendance_edit_note_input"),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "تحديث",
        isSaving = isSaving,
        onClick = { onSave(status, note) },
        modifier = Modifier.testTag("attendance_edit_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

