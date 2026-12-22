package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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

@Composable
fun EditSchoolDialog(
  initialName: String,
  initialDistrict: String,
  onDismiss: () -> Unit,
  onConfirm: (String, String) -> Unit,
) {
  var name by remember { mutableStateOf(initialName) }
  var district by remember { mutableStateOf(initialDistrict) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تعديل بيانات المدرسة المحلية") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("اسم المدرسة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("dialog_school_name_input"),
        )
        OutlinedTextField(
          value = district,
          onValueChange = { district = it },
          label = { Text("القضاء أو المنطقة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("dialog_school_district_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(name, district) },
        modifier = Modifier.testTag("dialog_school_save_button"),
      ) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
fun AddAcademicYearDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, String, String) -> Unit,
) {
  var label by remember { mutableStateOf("2026-2027") }
  var startDate by remember { mutableStateOf("2026-09-20") }
  var endDate by remember { mutableStateOf("2027-06-15") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إضافة عام دراسي محلي") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = label,
          onValueChange = { label = it },
          label = { Text("العام الدراسي (مثال: 2026-2027)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("dialog_year_label_input"),
        )
        OutlinedTextField(
          value = startDate,
          onValueChange = { startDate = it },
          label = { Text("تاريخ البداية (ISO)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = endDate,
          onValueChange = { endDate = it },
          label = { Text("تاريخ النهاية (ISO)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(label, startDate, endDate) },
        modifier = Modifier.testTag("dialog_year_save_button"),
      ) { Text("إضافة") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
