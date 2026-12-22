package com.iraqischool.platform.local.ui.school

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
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.ui.arabicLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GradeLevelFormDialog(
  existing: GradeLevelModel?,
  onDismiss: () -> Unit,
  onSave: (nameAr: String, stageType: SchoolStageType, sortOrder: Int) -> Unit,
) {
  var name by remember { mutableStateOf(existing?.nameAr ?: "") }
  var stage by remember {
    mutableStateOf(SchoolStageType.fromWireValue(existing?.stageType) ?: SchoolStageType.PRIMARY)
  }
  var orderText by remember { mutableStateOf((existing?.sortOrder ?: 1).toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "إضافة صف دراسي" else "تعديل الصف الدراسي") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("اسم الصف (مثال: الثاني المتوسط)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("grade_name_input"),
        )
        OutlinedTextField(
          value = orderText,
          onValueChange = { orderText = it.filter(Char::isDigit) },
          label = { Text("ترتيب العرض") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("المرحلة الدراسية")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(SchoolStageType.PRIMARY, SchoolStageType.INTERMEDIATE, SchoolStageType.PREPARATORY).forEach { st ->
            FilterChip(
              selected = stage == st,
              onClick = { stage = st },
              label = { Text(st.arabicLabel()) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(name, stage, orderText.toIntOrNull() ?: 1) },
        modifier = Modifier.testTag("grade_save_button"),
      ) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionFormDialog(
  existing: SectionModel?,
  years: List<LocalAcademicYear>,
  grades: List<GradeLevelModel>,
  onDismiss: () -> Unit,
  onSave: (yearId: String, gradeId: String, nameAr: String, capacity: Int, roomLabel: String) -> Unit,
) {
  val activeYears = remember(years) { years.filter { !it.isArchived } }
  val activeGrades = remember(grades) { grades.filter { !it.isArchived } }
  var selectedYearId by remember {
    mutableStateOf(existing?.academicYearId ?: activeYears.firstOrNull { it.isCurrent }?.id ?: activeYears.firstOrNull()?.id.orEmpty())
  }
  var selectedGradeId by remember {
    mutableStateOf(existing?.gradeLevelId ?: activeGrades.firstOrNull()?.id.orEmpty())
  }
  var name by remember { mutableStateOf(existing?.nameAr ?: "") }
  var capacityText by remember { mutableStateOf((existing?.capacity ?: 32).toString()) }
  var room by remember { mutableStateOf(existing?.roomLabel ?: "") }
  var yearExpanded by remember { mutableStateOf(false) }
  var gradeExpanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "إضافة شعبة دراسية" else "تعديل الشعبة") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (existing == null) {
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
          ExposedDropdownMenuBox(expanded = gradeExpanded, onExpandedChange = { gradeExpanded = !gradeExpanded }) {
            OutlinedTextField(
              value = activeGrades.firstOrNull { it.id == selectedGradeId }?.nameAr ?: "اختر الصف",
              onValueChange = {},
              readOnly = true,
              label = { Text("الصف الدراسي") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = gradeExpanded) },
              modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = gradeExpanded, onDismissRequest = { gradeExpanded = false }) {
              activeGrades.forEach { g ->
                DropdownMenuItem(text = { Text(g.nameAr) }, onClick = { selectedGradeId = g.id; gradeExpanded = false })
              }
            }
          }
        }
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("اسم الشعبة (مثال: أ أو ج)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("section_name_input"),
        )
        OutlinedTextField(
          value = capacityText,
          onValueChange = { capacityText = it.filter(Char::isDigit) },
          label = { Text("السعة الاستيعابية") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("section_capacity_input"),
        )
        OutlinedTextField(
          value = room,
          onValueChange = { room = it },
          label = { Text("القاعة / المختبر (اختياري)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(selectedYearId, selectedGradeId, name, capacityText.toIntOrNull() ?: 30, room) },
        modifier = Modifier.testTag("section_save_button"),
      ) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
fun SubjectFormDialog(
  existing: SubjectModel?,
  onDismiss: () -> Unit,
  onSave: (nameAr: String, code: String, weeklyHours: Int) -> Unit,
) {
  var name by remember { mutableStateOf(existing?.nameAr ?: "") }
  var code by remember { mutableStateOf(existing?.code ?: "") }
  var hoursText by remember { mutableStateOf((existing?.weeklyHours ?: 4).toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "إضافة مادة دراسية" else "تعديل المادة الدراسية") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("اسم المادة (مثال: الأحياء)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("subject_name_input"),
        )
        OutlinedTextField(
          value = code,
          onValueChange = { code = it },
          label = { Text("الرمز (مثال: BIO)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("subject_code_input"),
        )
        OutlinedTextField(
          value = hoursText,
          onValueChange = { hoursText = it.filter(Char::isDigit) },
          label = { Text("الحصص الأسبوعية") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(name, code, hoursText.toIntOrNull() ?: 4) },
        modifier = Modifier.testTag("subject_save_button"),
      ) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
