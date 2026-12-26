package com.iraqischool.platform.local.ui.office

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.iraqischool.platform.local.ui.ArabicDatePickerMath
import com.iraqischool.platform.local.ui.SafeAlertDialogFrame
import com.iraqischool.platform.local.ui.UnifiedArabicDateField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton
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
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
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
  var localErrorAr by remember { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("إنشاء معاملة أو تعميم جديد") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        OfficeDropdownField(
          label = "نوع الوثيقة",
          selectedText = selectedType.labelAr,
          options = OfficeDocumentType.entries,
          optionLabel = { it.labelAr },
          onSelected = { selectedType = it },
          testTag = "office_dialog_type",
          enabled = !isSaving,
        )
        OutlinedTextField(
          value = subject,
          onValueChange = { subject = it },
          enabled = !isSaving,
          label = { Text("الموضوع") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("office_dialog_subject"),
        )
        OutlinedTextField(
          value = counterparty,
          onValueChange = { counterparty = it },
          enabled = !isSaving,
          label = { Text("الجهة المرسِلة / المستلِمة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("office_dialog_counterparty"),
        )
        OutlinedTextField(
          value = refNumber,
          onValueChange = { refNumber = it },
          enabled = !isSaving,
          label = { Text("الرقم المرجعي (اختياري للتوليد التلقائي)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("office_dialog_ref"),
        )
        OutlinedTextField(
          value = body,
          onValueChange = { body = it },
          enabled = !isSaving,
          label = { Text("ملخص النص أو التوجيه") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("office_dialog_body"),
        )
        UnifiedArabicDateField(
          value = docDateIso,
          onValueChange = { docDateIso = it; localErrorAr = null },
          enabled = !isSaving,
          label = "تاريخ الوثيقة",
          fieldTestTag = "office_dialog_date",
        )
        UnifiedArabicDateField(
          value = dueDateIso,
          onValueChange = { dueDateIso = it; localErrorAr = null },
          enabled = !isSaving,
          isOptional = true,
          label = "تاريخ الاستحقاق (اختياري)",
          placeholder = "بدون تاريخ استحقاق",
          minDateIso = docDateIso,
          fieldTestTag = "office_dialog_due",
        )
        OfficeDropdownField(
          label = "الأولوية",
          selectedText = selectedPriority.labelAr,
          options = OfficePriority.entries,
          optionLabel = { it.labelAr },
          onSelected = { selectedPriority = it },
          testTag = "office_dialog_priority",
          enabled = !isSaving,
        )
        if (academicYears.isNotEmpty()) {
          OfficeDropdownField(
            label = "العام الدراسي",
            selectedText = academicYears.firstOrNull { it.id == selectedYearId }?.label ?: "اختر العام",
            options = academicYears,
            optionLabel = { it.label },
            onSelected = { selectedYearId = it.id },
            testTag = "office_dialog_year",
            enabled = !isSaving,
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
            enabled = !isSaving,
          )
        }
        if (canCreateConfidential) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
              checked = isConfidential,
              enabled = !isSaving,
              onCheckedChange = { isConfidential = it },
              modifier = Modifier.testTag("office_dialog_confidential"),
            )
            Text("وثيقة سرية (محصورة بالمدير والمعاون فقط)", style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ كمسودة",
        isSaving = isSaving,
        enabled = selectedYearId.isNotBlank() && subject.trim().length >= 3 && counterparty.trim().length >= 2,
        onClick = {
          if (isSaving) return@SafeDialogSaveButton
          val docDateErr = ArabicDatePickerMath.buildValidationErrorAr(docDateIso)
          val dueDateErr = if (dueDateIso.isNotBlank()) {
            ArabicDatePickerMath.buildValidationErrorAr(dueDateIso, minDateIso = docDateIso)
          } else {
            null
          }
          when {
            docDateIso.isBlank() -> localErrorAr = "يرجى اختيار تاريخ الوثيقة."
            docDateErr != null -> localErrorAr = docDateErr
            dueDateErr != null -> localErrorAr = "تاريخ الاستحقاق غير صالح: $dueDateErr"
            else -> {
              localErrorAr = null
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
            }
          }
        },
        modifier = Modifier.testTag("office_dialog_submit"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@Composable
fun TransitionOfficeStatusDialog(
  document: OfficeDocumentModel,
  allowedTargets: List<OfficeDocumentStatus>,
  onDismiss: () -> Unit,
  onConfirm: (OfficeDocumentStatus, String) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var selectedTarget by remember(document.id, allowedTargets) {
    mutableStateOf(allowedTargets.firstOrNull())
  }
  var noteAr by remember(document.id) { mutableStateOf("") }
  val emptyTargetsError = if (allowedTargets.isEmpty()) {
    "لا توجد حالات انتقال متاحة لهذه المعاملة حالياً."
  } else {
    null
  }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("تحديث حالة المعاملة") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SafeDialogErrorBanner(emptyTargetsError ?: externalErrorAr)
        Text("${document.referenceNumber} — ${document.subject}", style = MaterialTheme.typography.bodyMedium)
        Text("الحالة الحالية: ${document.status.labelAr}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (allowedTargets.isNotEmpty()) {
          OfficeDropdownField(
            label = "الحالة الجديدة",
            selectedText = selectedTarget?.labelAr ?: "اختر الحالة",
            options = allowedTargets,
            optionLabel = { it.labelAr },
            onSelected = { selectedTarget = it },
            testTag = "office_transition_target",
            enabled = !isSaving,
          )
        }
        OutlinedTextField(
          value = noteAr,
          onValueChange = { noteAr = it },
          enabled = !isSaving,
          label = { Text("ملاحظة سير العمل (اختياري)") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("office_transition_note"),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "تنفيذ الانتقال",
        isSaving = isSaving,
        enabled = selectedTarget != null,
        onClick = {
          val target = selectedTarget ?: return@SafeDialogSaveButton
          onConfirm(target, noteAr)
        },
        modifier = Modifier.testTag("office_transition_confirm"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@Composable
fun AssignOfficeDocumentDialog(
  document: OfficeDocumentModel,
  staffProfiles: List<LocalRoleProfile>,
  onDismiss: () -> Unit,
  onConfirm: (String, String) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var selectedProfileId by remember(document.id) {
    mutableStateOf(document.assignedProfileId ?: staffProfiles.firstOrNull()?.id.orEmpty())
  }
  var noteAr by remember(document.id) { mutableStateOf("") }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("إحالة المعاملة لمسؤول") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SafeDialogErrorBanner(externalErrorAr)
        Text(document.referenceNumber, style = MaterialTheme.typography.titleSmall)
        OfficeDropdownField(
          label = "المسؤول المستلم",
          selectedText = staffProfiles.firstOrNull { it.id == selectedProfileId }?.let { "${it.displayName} (${it.role.arabicLabel()})" } ?: "اختر مسؤولاً",
          options = staffProfiles,
          optionLabel = { "${it.displayName} (${it.role.arabicLabel()})" },
          onSelected = { selectedProfileId = it.id },
          testTag = "office_assign_profile",
          enabled = !isSaving,
        )
        OutlinedTextField(
          value = noteAr,
          onValueChange = { noteAr = it },
          enabled = !isSaving,
          label = { Text("توجيه الإحالة (اختياري)") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("office_assign_note"),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "إحالة",
        isSaving = isSaving,
        enabled = selectedProfileId.isNotBlank(),
        onClick = { onConfirm(selectedProfileId, noteAr) },
        modifier = Modifier.testTag("office_assign_confirm"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@Composable
fun AddOfficeAttachmentDialog(
  document: OfficeDocumentModel,
  onDismiss: () -> Unit,
  onConfirm: (fileName: String, mimeLabel: String, storageRefNote: String, sizeKb: Int) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var fileName by remember(document.id) { mutableStateOf("") }
  var mimeLabel by remember(document.id) { mutableStateOf("PDF") }
  var storageRefNote by remember(document.id) { mutableStateOf("") }
  var sizeKbText by remember(document.id) { mutableStateOf("240") }
  var localErrorAr by remember(document.id) { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("تسجيل بيانات مرفق محلي") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        Text(
          "المعاملة: ${document.referenceNumber}\nملاحظة: يتم تسجيل البيانات الوصفية للمرفق محلياً فقط دون رفع سحابي أو صلاحيات تخزين واسعة.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = fileName,
          onValueChange = { fileName = it; localErrorAr = null },
          enabled = !isSaving,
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
            onSelected = { mimeLabel = it; localErrorAr = null },
            testTag = "office_att_mime",
            modifier = Modifier.weight(1f),
            enabled = !isSaving,
          )
          OutlinedTextField(
            value = sizeKbText,
            onValueChange = { sizeKbText = it.filter(Char::isDigit); localErrorAr = null },
            enabled = !isSaving,
            label = { Text("الحجم (KB)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).testTag("office_att_size"),
          )
        }
        OutlinedTextField(
          value = storageRefNote,
          onValueChange = { storageRefNote = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("مرجع الحفظ أو الملاحظة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("office_att_note"),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "تسجيل المرفق",
        isSaving = isSaving,
        onClick = {
          val parsedSize = sizeKbText.trim().toIntOrNull()
          when {
            fileName.trim().length < 2 ->
              localErrorAr = "يرجى إدخال اسم ملف واضح (حرفان على الأقل)."
            parsedSize == null || parsedSize !in 1..512_000 ->
              localErrorAr = "حجم المرفق يجب أن يكون عدداً صحيحاً بين 1 و 512000 كيلوبايت."
            else -> {
              localErrorAr = null
              onConfirm(fileName, mimeLabel, storageRefNote, parsedSize)
            }
          }
        },
        modifier = Modifier.testTag("office_att_confirm"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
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
  enabled: Boolean = true,
) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(
    expanded = expanded && enabled,
    onExpandedChange = { if (enabled) expanded = !expanded },
    modifier = modifier.fillMaxWidth(),
  ) {
    OutlinedTextField(
      value = selectedText,
      onValueChange = {},
      readOnly = true,
      enabled = enabled,
      label = { Text(label) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      modifier = Modifier
        .fillMaxWidth()
        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        .testTag(testTag),
    )
    ExposedDropdownMenu(
      expanded = expanded && enabled,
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
