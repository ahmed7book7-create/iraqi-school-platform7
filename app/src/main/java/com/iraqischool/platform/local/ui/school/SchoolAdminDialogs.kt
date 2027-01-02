package com.iraqischool.platform.local.ui.school

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.iraqischool.platform.local.ui.SafeAlertDialogFrame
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
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton
import com.iraqischool.platform.ui.arabicLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GradeLevelFormDialog(
  existing: GradeLevelModel?,
  onDismiss: () -> Unit,
  onSave: (nameAr: String, stageType: SchoolStageType, sortOrder: Int) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  val recordKey = existing?.id ?: "new"
  var name by remember(recordKey) { mutableStateOf(existing?.nameAr ?: "") }
  var stage by remember(recordKey) {
    mutableStateOf(SchoolStageType.fromWireValue(existing?.stageType) ?: SchoolStageType.PRIMARY)
  }
  var orderText by remember(recordKey) { mutableStateOf((existing?.sortOrder ?: 1).toString()) }
  var localErrorAr by remember(recordKey) { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (existing == null) "إضافة صف دراسي" else "تعديل الصف الدراسي") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        OutlinedTextField(
          value = name,
          onValueChange = { name = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("اسم الصف (مثال: الثاني المتوسط)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("grade_name_input"),
        )
        OutlinedTextField(
          value = orderText,
          onValueChange = { orderText = it.filter(Char::isDigit); localErrorAr = null },
          enabled = !isSaving,
          label = { Text("ترتيب العرض") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("grade_order_input"),
        )
        Text("المرحلة الدراسية")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(SchoolStageType.PRIMARY, SchoolStageType.INTERMEDIATE, SchoolStageType.PREPARATORY).forEach { st ->
            FilterChip(
              selected = stage == st,
              enabled = !isSaving,
              onClick = { stage = st; localErrorAr = null },
              label = { Text(st.arabicLabel()) },
            )
          }
        }
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ",
        isSaving = isSaving,
        onClick = {
          val parsedOrder = orderText.trim().toIntOrNull()
          if (parsedOrder == null || parsedOrder < 1) {
            localErrorAr = "ترتيب العرض يجب أن يكون عدداً صحيحاً يبدأ من 1."
            return@SafeDialogSaveButton
          }
          localErrorAr = null
          onSave(name, stage, parsedOrder)
        },
        modifier = Modifier.testTag("grade_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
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
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
  preselectedGradeId: String? = null,
  preselectedYearId: String? = null,
) {
  val recordKey = existing?.id ?: "new_${preselectedYearId.orEmpty()}_${preselectedGradeId.orEmpty()}"
  val activeYears = remember(years) { years.filter { !it.isArchived } }
  val activeGrades = remember(grades) { grades.filter { !it.isArchived } }
  var selectedYearId by remember(recordKey) {
    mutableStateOf(
      existing?.academicYearId
        ?: preselectedYearId?.takeIf { id -> activeYears.any { it.id == id } }
        ?: activeYears.firstOrNull { it.isCurrent }?.id
        ?: activeYears.firstOrNull()?.id.orEmpty(),
    )
  }
  var selectedGradeId by remember(recordKey) {
    mutableStateOf(
      existing?.gradeLevelId
        ?: preselectedGradeId?.takeIf { id -> activeGrades.any { it.id == id } }
        ?: activeGrades.firstOrNull()?.id.orEmpty(),
    )
  }
  var name by remember(recordKey) { mutableStateOf(existing?.nameAr ?: "") }
  var capacityText by remember(recordKey) { mutableStateOf((existing?.capacity ?: 32).toString()) }
  var room by remember(recordKey) { mutableStateOf(existing?.roomLabel ?: "") }
  var yearExpanded by remember(recordKey) { mutableStateOf(false) }
  var gradeExpanded by remember(recordKey) { mutableStateOf(false) }
  var localErrorAr by remember(recordKey) { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (existing == null) "إضافة شعبة دراسية" else "تعديل الشعبة") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        if (existing == null) {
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
            expanded = gradeExpanded && !isSaving,
            onExpandedChange = { if (!isSaving) gradeExpanded = !gradeExpanded },
          ) {
            OutlinedTextField(
              value = activeGrades.firstOrNull { it.id == selectedGradeId }?.nameAr ?: "اختر الصف",
              onValueChange = {},
              readOnly = true,
              enabled = !isSaving,
              label = { Text("الصف الدراسي") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = gradeExpanded) },
              modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = gradeExpanded && !isSaving, onDismissRequest = { gradeExpanded = false }) {
              activeGrades.forEach { g ->
                DropdownMenuItem(text = { Text(g.nameAr) }, onClick = { selectedGradeId = g.id; gradeExpanded = false; localErrorAr = null })
              }
            }
          }
        }
        OutlinedTextField(
          value = name,
          onValueChange = { name = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("اسم الشعبة (مثال: أ أو ج)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("section_name_input"),
        )
        OutlinedTextField(
          value = capacityText,
          onValueChange = { capacityText = it.filter(Char::isDigit); localErrorAr = null },
          enabled = !isSaving,
          label = { Text("السعة الاستيعابية") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("section_capacity_input"),
        )
        OutlinedTextField(
          value = room,
          onValueChange = { room = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("القاعة / المختبر (اختياري)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ",
        isSaving = isSaving,
        onClick = {
          val parsedCapacity = capacityText.trim().toIntOrNull()
          if (parsedCapacity == null || parsedCapacity !in 1..200) {
            localErrorAr = "السعة الاستيعابية يجب أن تكون عدداً صحيحاً بين 1 و 200."
            return@SafeDialogSaveButton
          }
          localErrorAr = null
          onSave(selectedYearId, selectedGradeId, name, parsedCapacity, room)
        },
        modifier = Modifier.testTag("section_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@Composable
fun SubjectFormDialog(
  existing: SubjectModel?,
  onDismiss: () -> Unit,
  onSave: (nameAr: String, code: String, weeklyHours: Int) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  val recordKey = existing?.id ?: "new"
  var name by remember(recordKey) { mutableStateOf(existing?.nameAr ?: "") }
  var code by remember(recordKey) { mutableStateOf(existing?.code ?: "") }
  var hoursText by remember(recordKey) { mutableStateOf((existing?.weeklyHours ?: 4).toString()) }
  var localErrorAr by remember(recordKey) { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (existing == null) "إضافة مادة دراسية" else "تعديل المادة الدراسية") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        OutlinedTextField(
          value = name,
          onValueChange = { name = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("اسم المادة (مثال: الأحياء)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("subject_name_input"),
        )
        OutlinedTextField(
          value = code,
          onValueChange = { code = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("الرمز (مثال: BIO)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("subject_code_input"),
        )
        OutlinedTextField(
          value = hoursText,
          onValueChange = { hoursText = it.filter(Char::isDigit); localErrorAr = null },
          enabled = !isSaving,
          label = { Text("الحصص الأسبوعية") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("subject_hours_input"),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ",
        isSaving = isSaving,
        onClick = {
          val parsedHours = hoursText.trim().toIntOrNull()
          if (parsedHours == null || parsedHours !in 1..20) {
            localErrorAr = "عدد الحصص الأسبوعية يجب أن يكون بين 1 و 20."
            return@SafeDialogSaveButton
          }
          localErrorAr = null
          onSave(name, code, parsedHours)
        },
        modifier = Modifier.testTag("subject_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}
