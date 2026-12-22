package com.iraqischool.platform.local.ui.office

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.OfficeDocumentModel
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficePriority
import com.iraqischool.platform.ui.arabicLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateOfficeDocumentDialog(
  defaultDateIso: String,
  defaultType: OfficeDocumentType,
  canCreateConfidential: Boolean,
  academicYears: List<LocalAcademicYear>,
  staffProfiles: List<LocalRoleProfile>,
  onDismiss: () -> Unit,
  onConfirm: (
    academicYearId: String,
    documentType: OfficeDocumentType,
    subject: String,
    body: String,
    counterparty: String,
    documentDateIso: String,
    dueDateIso: String?,
    priority: OfficePriority,
    assignedProfileId: String?,
    isConfidential: Boolean,
    referenceNumber: String?,
  ) -> Unit,
) {
  val currentYear = academicYears.firstOrNull { it.isCurrent } ?: academicYears.firstOrNull()
  var selectedYearId by remember { mutableStateOf(currentYear?.id.orEmpty()) }
  var selectedType by remember { mutableStateOf(defaultType) }
  var selectedPriority by remember { mutableStateOf(OfficePriority.NORMAL) }
  var selectedAssigneeId by remember { mutableStateOf<String?>(null) }
  var subject by remember { mutableStateOf("") }
  var counterparty by remember { mutableStateOf("") }
  var refNumber by remember { mutableStateOf("") }
  var body by remember { mutableStateOf("") }
  var docDateIso by remember { mutableStateOf(defaultDateIso) }
  var dueDateIso by remember { mutableStateOf("") }
  var isConfidential by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إنشاء معاملة أو تعميم جديد") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OfficeDropdownField(
          label = "نوع الوثيقة",
          selectedText = selectedType.labelAr,
          options = OfficeDocumentType.entries,
          optionLabel = { it.labelAr },
          onSelected = { selectedType = it },
          testTag = "office_dialog_type",
        )
        OutlinedTextField(
          value = subject,
          onValueChange = { subject = it },
          label = { Text("الموضوع") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("office_dialog_subject"),
        )
        OutlinedTextField(
          value = counterparty,
          onValueChange = { counterparty = it },
          label = { Text("الجهة المرسِلة / المستلِمة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("office_dialog_counterparty"),
        )
        OutlinedTextField(
          value = refNumber,
          onValueChange = { refNumber = it },
          label = { Text("الرقم المرجعي (اختياري للتوليد التلقائي)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("office_dialog_ref"),
        )
        OutlinedTextField(
          value = body,
          onValueChange = { body = it },
          label = { Text("ملخص النص أو التوجيه") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("office_dialog_body"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = docDateIso,
            onValueChange = { docDateIso = it },
            label = { Text("تاريخ الوثيقة") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("office_dialog_date"),
          )
          OutlinedTextField(
            value = dueDateIso,
            onValueChange = { dueDateIso = it },
            label = { Text("الاستحقاق (اختياري)") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("office_dialog_due"),
          )
        }
        OfficeDropdownField(
          label = "الأولوية",
          selectedText = selectedPriority.labelAr,
          options = OfficePriority.entries,
          optionLabel = { it.labelAr },
          onSelected = { selectedPriority = it },
          testTag = "office_dialog_priority",
        )
        if (academicYears.isNotEmpty()) {
          OfficeDropdownField(
            label = "العام الدراسي",
            selectedText = academicYears.firstOrNull { it.id == selectedYearId }?.label ?: "اختر العام",
            options = academicYears,
            optionLabel = { it.label },
            onSelected = { selectedYearId = it.id },
            testTag = "office_dialog_year",
          )
        }
        if (staffProfiles.isNotEmpty()) {
          val noneOption: LocalRoleProfile? = null
          OfficeDropdownField(
            label = "إحالة مبدئية إلى",
            selectedText = staffProfiles.firstOrNull { it.id == selectedAssigneeId }?.let { "${it.displayName} (${it.role.arabicLabel()})" } ?: "بدون إحالة حالياً",
            options = listOf(noneOption) + staffProfiles,
            optionLabel = { it?.let { p -> "${p.displayName} (${p.role.arabicLabel()})" } ?: "بدون إحالة حالياً" },
            onSelected = { selectedAssigneeId = it?.id },
            testTag = "office_dialog_assignee",
          )
        }
        if (canCreateConfidential) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
              checked = isConfidential,
              onCheckedChange = { isConfidential = it },
              modifier = Modifier.testTag("office_dialog_confidential"),
            )
            Text("وثيقة سرية (محصورة بالمدير والمعاون فقط)", style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onConfirm(
            selectedYearId,
            selectedType,
            subject,
            body,
            counterparty,
            docDateIso,
            dueDateIso.takeIf { it.isNotBlank() },
            selectedPriority,
            selectedAssigneeId,
            isConfidential,
            refNumber.takeIf { it.isNotBlank() },
          )
        },
        enabled = selectedYearId.isNotBlank() && subject.trim().length >= 3 && counterparty.trim().length >= 2,
        modifier = Modifier.height(48.dp).testTag("office_dialog_submit"),
      ) { Text("حفظ كمسودة") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
    },
  )
}

@Composable
fun TransitionOfficeStatusDialog(
  document: OfficeDocumentModel,
  allowedTargets: List<OfficeDocumentStatus>,
  onDismiss: () -> Unit,
  onConfirm: (OfficeDocumentStatus, String) -> Unit,
) {
  var selectedTarget by remember { mutableStateOf(allowedTargets.first()) }
  var noteAr by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تحديث حالة المعاملة") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("${document.referenceNumber} — ${document.subject}", style = MaterialTheme.typography.bodyMedium)
        Text("الحالة الحالية: ${document.status.labelAr}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OfficeDropdownField(
          label = "الحالة الجديدة",
          selectedText = selectedTarget.labelAr,
          options = allowedTargets,
          optionLabel = { it.labelAr },
          onSelected = { selectedTarget = it },
          testTag = "office_transition_target",
        )
        OutlinedTextField(
          value = noteAr,
          onValueChange = { noteAr = it },
          label = { Text("ملاحظة سير العمل (اختياري)") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("office_transition_note"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(selectedTarget, noteAr) },
        modifier = Modifier.height(48.dp).testTag("office_transition_confirm"),
      ) { Text("تنفيذ الانتقال") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
    },
  )
}

@Composable
fun AssignOfficeDocumentDialog(
  document: OfficeDocumentModel,
  staffProfiles: List<LocalRoleProfile>,
  onDismiss: () -> Unit,
  onConfirm: (String, String) -> Unit,
) {
  var selectedProfileId by remember {
    mutableStateOf(document.assignedProfileId ?: staffProfiles.firstOrNull()?.id.orEmpty())
  }
  var noteAr by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إحالة المعاملة لمسؤول") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(document.referenceNumber, style = MaterialTheme.typography.titleSmall)
        OfficeDropdownField(
          label = "المسؤول المستلم",
          selectedText = staffProfiles.firstOrNull { it.id == selectedProfileId }?.let { "${it.displayName} (${it.role.arabicLabel()})" } ?: "اختر مسؤولاً",
          options = staffProfiles,
          optionLabel = { "${it.displayName} (${it.role.arabicLabel()})" },
          onSelected = { selectedProfileId = it.id },
          testTag = "office_assign_profile",
        )
        OutlinedTextField(
          value = noteAr,
          onValueChange = { noteAr = it },
          label = { Text("توجيه الإحالة (اختياري)") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("office_assign_note"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(selectedProfileId, noteAr) },
        enabled = selectedProfileId.isNotBlank(),
        modifier = Modifier.height(48.dp).testTag("office_assign_confirm"),
      ) { Text("إحالة") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
    },
  )
}

@Composable
fun AddOfficeAttachmentDialog(
  document: OfficeDocumentModel,
  onDismiss: () -> Unit,
  onConfirm: (fileName: String, mimeLabel: String, storageRefNote: String, sizeKb: Int) -> Unit,
) {
  var fileName by remember { mutableStateOf("") }
  var mimeLabel by remember { mutableStateOf("PDF") }
  var storageRefNote by remember { mutableStateOf("") }
  var sizeKbText by remember { mutableStateOf("240") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تسجيل بيانات مرفق محلي") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          "المعاملة: ${document.referenceNumber}\nملاحظة: يتم تسجيل البيانات الوصفية للمرفق محلياً فقط دون رفع سحابي أو صلاحيات تخزين واسعة.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = fileName,
          onValueChange = { fileName = it },
          label = { Text("اسم الملف (مثال: كتاب_التربية.pdf)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("office_att_name"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OfficeDropdownField(
            label = "الصيغة",
            selectedText = mimeLabel,
            options = listOf("PDF", "PNG", "JPG", "DOCX", "XLSX"),
            optionLabel = { it },
            onSelected = { mimeLabel = it },
            testTag = "office_att_mime",
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = sizeKbText,
            onValueChange = { sizeKbText = it.filter(Char::isDigit) },
            label = { Text("الحجم (KB)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).testTag("office_att_size"),
          )
        }
        OutlinedTextField(
          value = storageRefNote,
          onValueChange = { storageRefNote = it },
          label = { Text("مرجع الحفظ أو الملاحظة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("office_att_note"),
        )
      }
    },
    confirmButton = {
      val parsedSize = sizeKbText.toIntOrNull() ?: 0
      Button(
        onClick = { onConfirm(fileName, mimeLabel, storageRefNote, parsedSize) },
        enabled = fileName.trim().length >= 2 && parsedSize in 1..512_000,
        modifier = Modifier.height(48.dp).testTag("office_att_confirm"),
      ) { Text("تسجيل المرفق") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> OfficeDropdownField(
  label: String,
  selectedText: String,
  options: List<T>,
  optionLabel: (T) -> String,
  onSelected: (T) -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = !expanded },
    modifier = modifier.fillMaxWidth(),
  ) {
    OutlinedTextField(
      value = selectedText,
      onValueChange = {},
      readOnly = true,
      label = { Text(label) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      modifier = Modifier
        .fillMaxWidth()
        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        .testTag(testTag),
    )
    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      options.forEach { opt ->
        DropdownMenuItem(
          text = { Text(optionLabel(opt)) },
          onClick = {
            onSelected(opt)
            expanded = false
          },
        )
      }
    }
  }
}
