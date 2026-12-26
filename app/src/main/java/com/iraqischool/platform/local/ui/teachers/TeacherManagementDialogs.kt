package com.iraqischool.platform.local.ui.teachers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import com.iraqischool.platform.local.ui.UnifiedArabicDateField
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
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.TeacherModel
import com.iraqischool.platform.local.ui.SafeAlertDialogFrame
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton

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
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  val recordKey = existing?.id ?: "new"
  var code by remember(recordKey) { mutableStateOf(existing?.employeeCode ?: "") }
  var name by remember(recordKey) { mutableStateOf(existing?.fullName ?: "") }
  var spec by remember(recordKey) { mutableStateOf(existing?.specialization ?: "") }
  var phone by remember(recordKey) { mutableStateOf(existing?.phone ?: "") }
  var email by remember(recordKey) { mutableStateOf(existing?.email ?: "") }
  var hireDate by remember(recordKey) { mutableStateOf(existing?.hireDateIso ?: "2025-09-21") }
  var status by remember(recordKey) { mutableStateOf(existing?.employmentStatus ?: TeacherEmploymentStatus.ACTIVE) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (existing == null) "إضافة معلم جديد" else "تعديل بيانات المعلم") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SafeDialogErrorBanner(externalErrorAr)
        OutlinedTextField(value = code, onValueChange = { code = it }, enabled = !isSaving, label = { Text("الرمز الوظيفي") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("teacher_code_input"))
        OutlinedTextField(value = name, onValueChange = { name = it }, enabled = !isSaving, label = { Text("الاسم الكامل") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("teacher_name_input"))
        OutlinedTextField(value = spec, onValueChange = { spec = it }, enabled = !isSaving, label = { Text("الاختصاص") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("teacher_spec_input"))
        OutlinedTextField(value = phone, onValueChange = { phone = it }, enabled = !isSaving, label = { Text("رقم الهاتف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = email, onValueChange = { email = it }, enabled = !isSaving, label = { Text("البريد الإلكتروني (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        UnifiedArabicDateField(
          value = hireDate,
          onValueChange = { hireDate = it },
          enabled = !isSaving,
          label = "تاريخ التعيين",
          fieldTestTag = "teacher_hire_date_input",
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          TeacherEmploymentStatus.entries.forEach { st ->
            FilterChip(selected = status == st, enabled = !isSaving, onClick = { status = st }, label = { Text(st.labelAr) })
          }
        }
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ",
        isSaving = isSaving,
        onClick = {
          if (!isSaving) {
            onSave(code, name, spec, phone, email, hireDate, status)
          }
        },
        modifier = Modifier.testTag("teacher_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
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
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  val activeYears = remember(years) { years.filter { !it.isArchived } }
  var selectedYearId by remember(teacher.id) {
    mutableStateOf(activeYears.firstOrNull { it.isCurrent }?.id ?: activeYears.firstOrNull()?.id.orEmpty())
  }
  val yearSections = remember(sections, selectedYearId) {
    sections.filter { it.academicYearId == selectedYearId }
  }
  var selectedSectionId by remember(teacher.id, yearSections) {
    mutableStateOf(yearSections.firstOrNull()?.id.orEmpty())
  }
  var selectedSubjectId by remember(teacher.id) { mutableStateOf(subjects.firstOrNull()?.id.orEmpty()) }
  var periodsText by remember(teacher.id) { mutableStateOf("4") }
  var localErrorAr by remember(teacher.id) { mutableStateOf<String?>(null) }

  var yearExpanded by remember(teacher.id) { mutableStateOf(false) }
  var sectionExpanded by remember(teacher.id) { mutableStateOf(false) }
  var subjectExpanded by remember(teacher.id) { mutableStateOf(false) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("إسناد مادة وشعبة: ${teacher.fullName}") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        ExposedDropdownMenuBox(
          expanded = yearExpanded && !isSaving,
          onExpandedChange = { if (!isSaving) yearExpanded = !yearExpanded },
        ) {
          OutlinedTextField(
            value = activeYears.firstOrNull { it.id == selectedYearId }?.label ?: "اختر العام",
            onValueChange = {},
            readOnly = true,
            enabled = !isSaving,
            label = { Text("العام الدراسي") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = yearExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = yearExpanded && !isSaving, onDismissRequest = { yearExpanded = false }) {
            activeYears.forEach { y ->
              DropdownMenuItem(text = { Text(y.label) }, onClick = { selectedYearId = y.id; yearExpanded = false; localErrorAr = null })
            }
          }
        }
        ExposedDropdownMenuBox(
          expanded = sectionExpanded && !isSaving,
          onExpandedChange = { if (!isSaving) sectionExpanded = !sectionExpanded },
        ) {
          OutlinedTextField(
            value = yearSections.firstOrNull { it.id == selectedSectionId }?.displayLabel ?: "لا توجد شعب",
            onValueChange = {},
            readOnly = true,
            enabled = !isSaving,
            label = { Text("الشعبة") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sectionExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = sectionExpanded && !isSaving, onDismissRequest = { sectionExpanded = false }) {
            yearSections.forEach { s ->
              DropdownMenuItem(text = { Text(s.displayLabel) }, onClick = { selectedSectionId = s.id; sectionExpanded = false; localErrorAr = null })
            }
          }
        }
        ExposedDropdownMenuBox(
          expanded = subjectExpanded && !isSaving,
          onExpandedChange = { if (!isSaving) subjectExpanded = !subjectExpanded },
        ) {
          OutlinedTextField(
            value = subjects.firstOrNull { it.id == selectedSubjectId }?.nameAr ?: "اختر المادة",
            onValueChange = {},
            readOnly = true,
            enabled = !isSaving,
            label = { Text("المادة الدراسية") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectExpanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = subjectExpanded && !isSaving, onDismissRequest = { subjectExpanded = false }) {
            subjects.forEach { subj ->
              DropdownMenuItem(text = { Text(subj.nameAr) }, onClick = { selectedSubjectId = subj.id; subjectExpanded = false; localErrorAr = null })
            }
          }
        }
        OutlinedTextField(
          value = periodsText,
          onValueChange = { periodsText = it.filter(Char::isDigit); localErrorAr = null },
          enabled = !isSaving,
          label = { Text("الحصص الأسبوعية") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("assign_periods_input"),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "إسناد",
        isSaving = isSaving,
        enabled = selectedYearId.isNotBlank() && selectedSectionId.isNotBlank() && selectedSubjectId.isNotBlank(),
        onClick = {
          if (isSaving) return@SafeDialogSaveButton
          val parsedPeriods = periodsText.trim().toIntOrNull()
          if (parsedPeriods == null || parsedPeriods !in 1..40) {
            localErrorAr = "عدد الحصص الأسبوعية يجب أن يكون بين 1 و 40."
            return@SafeDialogSaveButton
          }
          localErrorAr = null
          onAssign(selectedYearId, selectedSectionId, selectedSubjectId, parsedPeriods)
        },
        modifier = Modifier.testTag("assign_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}
