package com.iraqischool.platform.local.ui.teachers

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
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.TeacherModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherFormDialog(
  existing: TeacherModel?,
  onDismiss: () -> Unit,
  onSave: (
    code: String,
    name: String,
    specialization: String,
    phone: String,
    email: String,
    hireDateIso: String,
    status: TeacherEmploymentStatus,
  ) -> Unit,
) {
  var code by remember { mutableStateOf(existing?.employeeCode ?: "") }
  var name by remember { mutableStateOf(existing?.fullName ?: "") }
  var spec by remember { mutableStateOf(existing?.specialization ?: "") }
  var phone by remember { mutableStateOf(existing?.phone ?: "") }
  var email by remember { mutableStateOf(existing?.email ?: "") }
  var hireDate by remember { mutableStateOf(existing?.hireDateIso ?: "2025-09-21") }
  var status by remember { mutableStateOf(existing?.employmentStatus ?: TeacherEmploymentStatus.ACTIVE) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "إضافة معلم جديد" else "تعديل بيانات المعلم") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("الرمز الوظيفي") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("teacher_code_input"))
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم الكامل") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("teacher_name_input"))
        OutlinedTextField(value = spec, onValueChange = { spec = it }, label = { Text("الاختصاص") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("teacher_spec_input"))
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الهاتف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("البريد الإلكتروني (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = hireDate, onValueChange = { hireDate = it }, label = { Text("تاريخ التعيين (ISO)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          TeacherEmploymentStatus.entries.forEach { st ->
            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.labelAr) })
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(code, name, spec, phone, email, hireDate, status) },
        modifier = Modifier.testTag("teacher_save_button"),
      ) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignTeacherDialog(
  teacher: TeacherModel,
  years: List<LocalAcademicYear>,
  sections: List<SectionModel>,
  subjects: List<SubjectModel>,
  onDismiss: () -> Unit,
  onAssign: (yearId: String, sectionId: String, subjectId: String, weeklyPeriods: Int) -> Unit,
) {
  val activeYears = remember(years) { years.filter { !it.isArchived } }
  var selectedYearId by remember {
    mutableStateOf(activeYears.firstOrNull { it.isCurrent }?.id ?: activeYears.firstOrNull()?.id.orEmpty())
  }
  val yearSections = remember(sections, selectedYearId) {
    sections.filter { it.academicYearId == selectedYearId }
  }
  var selectedSectionId by remember(yearSections) {
    mutableStateOf(yearSections.firstOrNull()?.id.orEmpty())
  }
  var selectedSubjectId by remember { mutableStateOf(subjects.firstOrNull()?.id.orEmpty()) }
  var periodsText by remember { mutableStateOf("4") }

  var yearExpanded by remember { mutableStateOf(false) }
  var sectionExpanded by remember { mutableStateOf(false) }
  var subjectExpanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إسناد مادة وشعبة: ${teacher.fullName}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ExposedDropdownMenuBox(expanded = yearExpanded, onExpandedChange = { yearExpanded = !yearExpanded }) {
          OutlinedTextField(
            value = activeYears.firstOrNull { it.id == selectedYearId }?.label ?: "اختر العام",
            onValueChange = {},
            readOnly = true,
            label = { Text("العام الدراسي") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = yearExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = yearExpanded, onDismissRequest = { yearExpanded = false }) {
            activeYears.forEach { y ->
              DropdownMenuItem(text = { Text(y.label) }, onClick = { selectedYearId = y.id; yearExpanded = false })
            }
          }
        }
        ExposedDropdownMenuBox(expanded = sectionExpanded, onExpandedChange = { sectionExpanded = !sectionExpanded }) {
          OutlinedTextField(
            value = yearSections.firstOrNull { it.id == selectedSectionId }?.displayLabel ?: "لا توجد شعب",
            onValueChange = {},
            readOnly = true,
            label = { Text("الشعبة") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sectionExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = sectionExpanded, onDismissRequest = { sectionExpanded = false }) {
            yearSections.forEach { s ->
              DropdownMenuItem(text = { Text(s.displayLabel) }, onClick = { selectedSectionId = s.id; sectionExpanded = false })
            }
          }
        }
        ExposedDropdownMenuBox(expanded = subjectExpanded, onExpandedChange = { subjectExpanded = !subjectExpanded }) {
          OutlinedTextField(
            value = subjects.firstOrNull { it.id == selectedSubjectId }?.nameAr ?: "اختر المادة",
            onValueChange = {},
            readOnly = true,
            label = { Text("المادة الدراسية") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = subjectExpanded, onDismissRequest = { subjectExpanded = false }) {
            subjects.forEach { subj ->
              DropdownMenuItem(text = { Text(subj.nameAr) }, onClick = { selectedSubjectId = subj.id; subjectExpanded = false })
            }
          }
        }
        OutlinedTextField(
          value = periodsText,
          onValueChange = { periodsText = it.filter(Char::isDigit) },
          label = { Text("الحصص الأسبوعية") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        enabled = selectedYearId.isNotBlank() && selectedSectionId.isNotBlank() && selectedSubjectId.isNotBlank(),
        onClick = { onAssign(selectedYearId, selectedSectionId, selectedSubjectId, periodsText.toIntOrNull() ?: 4) },
        modifier = Modifier.testTag("assign_save_button"),
      ) { Text("إسناد") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
