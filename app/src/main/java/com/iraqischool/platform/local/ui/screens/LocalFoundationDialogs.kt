package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.iraqischool.platform.local.ui.ArabicDatePickerMath
import com.iraqischool.platform.local.ui.SafeAlertDialogFrame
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
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton
import com.iraqischool.platform.local.ui.UnifiedArabicDateField

@Composable
fun EditSchoolDialog(
  initialName: String,
  initialDistrict: String,
  onDismiss: () -> Unit,
  onConfirm: (String, String) -> Unit,
  recordKey: String = "",
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var name by remember(recordKey) { mutableStateOf(initialName) }
  var district by remember(recordKey) { mutableStateOf(initialDistrict) }
  var localErrorAr by remember(recordKey) { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("تعديل بيانات المدرسة المحلية") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        OutlinedTextField(
          value = name,
          onValueChange = { name = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("اسم المدرسة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("dialog_school_name_input"),
        )
        OutlinedTextField(
          value = district,
          onValueChange = { district = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("القضاء أو المنطقة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("dialog_school_district_input"),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ",
        isSaving = isSaving,
        onClick = {
          if (name.trim().isEmpty()) {
            localErrorAr = "يرجى إدخال اسم المدرسة."
            return@SafeDialogSaveButton
          }
          localErrorAr = null
          onConfirm(name, district)
        },
        modifier = Modifier.testTag("dialog_school_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@Composable
fun AddAcademicYearDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, String, String) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var label by remember { mutableStateOf("2026-2027") }
  var startDate by remember { mutableStateOf("2026-09-20") }
  var endDate by remember { mutableStateOf("2027-06-15") }
  var localErrorAr by remember { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("إضافة عام دراسي محلي") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        OutlinedTextField(
          value = label,
          onValueChange = { label = it; localErrorAr = null },
          enabled = !isSaving,
          label = { Text("العام الدراسي (مثال: 2026-2027)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("dialog_year_label_input"),
        )
        UnifiedArabicDateField(
          value = startDate,
          onValueChange = { startDate = it; localErrorAr = null },
          enabled = !isSaving,
          label = "تاريخ البداية",
          fieldTestTag = "dialog_year_start_date_input",
        )
        UnifiedArabicDateField(
          value = endDate,
          onValueChange = { endDate = it; localErrorAr = null },
          enabled = !isSaving,
          label = "تاريخ النهاية",
          minDateIso = startDate,
          fieldTestTag = "dialog_year_end_date_input",
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "إضافة",
        isSaving = isSaving,
        onClick = {
          if (isSaving) return@SafeDialogSaveButton
          val startErr = ArabicDatePickerMath.buildValidationErrorAr(startDate)
          val endErr = ArabicDatePickerMath.buildValidationErrorAr(endDate, minDateIso = startDate)
          when {
            label.trim().isEmpty() -> localErrorAr = "يرجى إدخال تسمية العام الدراسي."
            startDate.isBlank() -> localErrorAr = "يرجى اختيار تاريخ بداية العام الدراسي."
            startErr != null -> localErrorAr = startErr
            endDate.isBlank() -> localErrorAr = "يرجى اختيار تاريخ نهاية العام الدراسي."
            endErr != null -> localErrorAr = endErr
            else -> {
              localErrorAr = null
              onConfirm(label, startDate, endDate)
            }
          }
        },
        modifier = Modifier.testTag("dialog_year_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}
