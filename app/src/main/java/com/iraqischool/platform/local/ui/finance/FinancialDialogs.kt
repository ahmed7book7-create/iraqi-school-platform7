package com.iraqischool.platform.local.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.data.repository.BillingStudentOption
import com.iraqischool.platform.local.model.FinanceCategoryModel
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> FinDropdownField(
  label: String,
  selectedLabel: String,
  items: List<T>,
  itemLabel: (T) -> String,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = !expanded },
    modifier = modifier.fillMaxWidth(),
  ) {
    OutlinedTextField(
      value = selectedLabel,
      onValueChange = {},
      readOnly = true,
      singleLine = true,
      label = { Text(label) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      modifier = Modifier
        .fillMaxWidth()
        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
    )
    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      items.forEach { item ->
        DropdownMenuItem(
          text = { Text(itemLabel(item)) },
          onClick = {
            onSelect(item)
            expanded = false
          },
        )
      }
    }
  }
}

@Composable
fun CreateCategoryDialog(
  onDismiss: () -> Unit,
  onConfirm: (code: String, nameAr: String, type: FinanceCategoryType, description: String) -> Unit,
) {
  var code by remember { mutableStateOf("") }
  var nameAr by remember { mutableStateOf("") }
  var type by remember { mutableStateOf(FinanceCategoryType.EXPENSE) }
  var desc by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إضافة بند مالي جديد") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = code,
          onValueChange = { code = it; errorText = null },
          label = { Text("رمز البند (مثال: EXP-03)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_cat_code_input"),
        )
        OutlinedTextField(
          value = nameAr,
          onValueChange = { nameAr = it; errorText = null },
          label = { Text("اسم البند بالعربية") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_cat_name_input"),
        )
        FinDropdownField(
          label = "نوع البند",
          selectedLabel = type.labelAr,
          items = FinanceCategoryType.entries,
          itemLabel = { it.labelAr },
          onSelect = { type = it },
        )
        OutlinedTextField(
          value = desc,
          onValueChange = { desc = it },
          label = { Text("وصف مختصر") },
          modifier = Modifier.fillMaxWidth(),
        )
        errorText?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (code.trim().length < 2 || nameAr.trim().length < 2) {
            errorText = "أدخل رمزاً واسماً واضحين للبند المالي."
          } else {
            onConfirm(code, nameAr, type, desc)
          }
        },
        modifier = Modifier.height(48.dp).testTag("fin_cat_save_button"),
      ) { Text("حفظ البند") }
    },
    dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") } },
  )
}

@Composable
fun CreateInvoiceDialog(
  defaultDateIso: String,
  academicYears: List<LocalAcademicYear>,
  students: List<BillingStudentOption>,
  categories: List<FinanceCategoryModel>,
  onDismiss: () -> Unit,
  onConfirm: (
    academicYearId: String,
    studentId: String,
    categoryId: String,
    title: String,
    dueDateIso: String,
    grossIqd: Long,
    discountIqd: Long,
  ) -> Unit,
) {
  val feeCategories = remember(categories) { categories.filter { it.categoryType == FinanceCategoryType.TUITION_FEE && !it.isArchived } }
  var yearId by remember { mutableStateOf(academicYears.firstOrNull { it.isCurrent }?.id ?: academicYears.firstOrNull()?.id.orEmpty()) }
  var studentId by remember { mutableStateOf(students.firstOrNull()?.id.orEmpty()) }
  var categoryId by remember { mutableStateOf(feeCategories.firstOrNull()?.id.orEmpty()) }
  var title by remember { mutableStateOf("") }
  var dueDateIso by remember { mutableStateOf(defaultDateIso) }
  var grossText by remember { mutableStateOf("") }
  var discountText by remember { mutableStateOf("0") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إصدار فاتورة قسط دراسي") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FinDropdownField(
          label = "العام الدراسي",
          selectedLabel = academicYears.firstOrNull { it.id == yearId }?.label ?: "اختر العام",
          items = academicYears,
          itemLabel = { it.label },
          onSelect = { yearId = it.id },
        )
        FinDropdownField(
          label = "الطالب",
          selectedLabel = students.firstOrNull { it.id == studentId }?.fullName ?: "اختر الطالب",
          items = students,
          itemLabel = { "${it.fullName} (${it.studentCode})" },
          onSelect = { studentId = it.id },
        )
        FinDropdownField(
          label = "بند الرسوم والأقساط",
          selectedLabel = feeCategories.firstOrNull { it.id == categoryId }?.nameAr ?: "لا توجد بنود أقساط",
          items = feeCategories,
          itemLabel = { it.nameAr },
          onSelect = { categoryId = it.id },
        )
        OutlinedTextField(
          value = title,
          onValueChange = { title = it; errorText = null },
          label = { Text("عنوان الفاتورة / القسط") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_inv_title_input"),
        )
        OutlinedTextField(
          value = dueDateIso,
          onValueChange = { dueDateIso = it },
          label = { Text("تاريخ الاستحقاق (YYYY-MM-DD)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = grossText,
          onValueChange = { grossText = it; errorText = null },
          label = { Text("المبلغ الإجمالي (د.ع صحيح)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_inv_amount_input"),
        )
        OutlinedTextField(
          value = discountText,
          onValueChange = { discountText = it; errorText = null },
          label = { Text("الخصم (د.ع صحيح)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        errorText?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val gross = IqdMoneyUtils.parsePositiveIqd(grossText)
          val disc = IqdMoneyUtils.parseNonNegativeIqd(discountText)
          when {
            yearId.isBlank() || studentId.isBlank() || categoryId.isBlank() || title.trim().length < 2 ->
              errorText = "أكمل العام والطالب وبند الأقساط وعنوان الفاتورة."
            gross == null -> errorText = "المبلغ يجب أن يكون عدداً صحيحاً موجباً بالدينار العراقي."
            disc == null || !IqdMoneyUtils.isValidDiscount(gross, disc) ->
              errorText = "الخصم غير صالح أو يتجاوز المبلغ الإجمالي."
            else -> onConfirm(yearId, studentId, categoryId, title, dueDateIso, gross, disc)
          }
        },
        modifier = Modifier.height(48.dp).testTag("fin_inv_save_button"),
      ) { Text("إصدار الفاتورة") }
    },
    dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") } },
  )
}

@Composable
fun RecordPaymentDialog(
  invoice: StudentInvoiceModel,
  defaultDateIso: String,
  onDismiss: () -> Unit,
  onConfirm: (amountIqd: Long, method: PaymentMethod, dateIso: String, partyName: String, note: String) -> Unit,
) {
  var amountText by remember { mutableStateOf(invoice.remainingIqd.toString()) }
  var method by remember { mutableStateOf(PaymentMethod.CASH) }
  var dateIso by remember { mutableStateOf(defaultDateIso) }
  var partyName by remember { mutableStateOf("ولي أمر ${invoice.studentName}") }
  var note by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تسجيل دفعة — ${invoice.invoiceNumber}") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          "الطالب: ${invoice.studentName}\nالمتبقي حالياً: ${IqdMoneyUtils.formatIqd(invoice.remainingIqd)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it; errorText = null },
          label = { Text("مبلغ الدفعة (د.ع صحيح)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_pay_amount_input"),
        )
        FinDropdownField(
          label = "طريقة الدفع (توثيق محلي فقط)",
          selectedLabel = method.labelAr,
          items = PaymentMethod.entries,
          itemLabel = { it.labelAr },
          onSelect = { method = it },
        )
        OutlinedTextField(
          value = dateIso,
          onValueChange = { dateIso = it },
          label = { Text("تاريخ السند (YYYY-MM-DD)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = partyName,
          onValueChange = { partyName = it },
          label = { Text("الدافع / ولي الأمر") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("ملاحظة مرجعية") },
          modifier = Modifier.fillMaxWidth(),
        )
        errorText?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val amount = IqdMoneyUtils.parsePositiveIqd(amountText)
          when {
            amount == null -> errorText = "أدخل مبلغاً صحيحاً موجباً بالدينار العراقي."
            amount > invoice.remainingIqd -> errorText = "المبلغ يتجاوز الرصيد المتبقي (${IqdMoneyUtils.formatIqd(invoice.remainingIqd)})."
            else -> onConfirm(amount, method, dateIso, partyName, note)
          }
        },
        modifier = Modifier.height(48.dp).testTag("fin_pay_save_button"),
      ) { Text("ترحيل سند القبض") }
    },
    dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") } },
  )
}

@Composable
fun CreateGeneralVoucherDialog(
  defaultDateIso: String,
  academicYears: List<LocalAcademicYear>,
  categories: List<FinanceCategoryModel>,
  onDismiss: () -> Unit,
  onConfirm: (
    academicYearId: String,
    voucherType: VoucherType,
    categoryId: String,
    partyName: String,
    amountIqd: Long,
    method: PaymentMethod,
    dateIso: String,
    note: String,
  ) -> Unit,
) {
  var yearId by remember { mutableStateOf(academicYears.firstOrNull { it.isCurrent }?.id ?: academicYears.firstOrNull()?.id.orEmpty()) }
  var vType by remember { mutableStateOf(VoucherType.PAYMENT) }
  val validCats = remember(categories, vType) {
    categories.filter {
      !it.isArchived && if (vType == VoucherType.PAYMENT) it.categoryType == FinanceCategoryType.EXPENSE
      else it.categoryType != FinanceCategoryType.EXPENSE
    }
  }
  var categoryId by remember(validCats) { mutableStateOf(validCats.firstOrNull()?.id.orEmpty()) }
  var partyName by remember { mutableStateOf("") }
  var amountText by remember { mutableStateOf("") }
  var method by remember { mutableStateOf(PaymentMethod.CASH) }
  var dateIso by remember { mutableStateOf(defaultDateIso) }
  var note by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("سند مالي جديد (قبض / صرف)") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FinDropdownField(
          label = "نوع السند",
          selectedLabel = vType.labelAr,
          items = listOf(VoucherType.RECEIPT, VoucherType.PAYMENT),
          itemLabel = { it.labelAr },
          onSelect = { vType = it },
        )
        FinDropdownField(
          label = "العام الدراسي",
          selectedLabel = academicYears.firstOrNull { it.id == yearId }?.label ?: "اختر العام",
          items = academicYears,
          itemLabel = { it.label },
          onSelect = { yearId = it.id },
        )
        FinDropdownField(
          label = "البند المالي",
          selectedLabel = validCats.firstOrNull { it.id == categoryId }?.nameAr ?: "لا يوجد بند متوافق",
          items = validCats,
          itemLabel = { it.nameAr },
          onSelect = { categoryId = it.id },
        )
        OutlinedTextField(
          value = partyName,
          onValueChange = { partyName = it; errorText = null },
          label = { Text("الجهة / المستلم أو الدافع") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_vch_party_input"),
        )
        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it; errorText = null },
          label = { Text("المبلغ (د.ع صحيح)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_vch_amount_input"),
        )
        FinDropdownField(
          label = "طريقة الدفع (محلي يدوي)",
          selectedLabel = method.labelAr,
          items = PaymentMethod.entries,
          itemLabel = { it.labelAr },
          onSelect = { method = it },
        )
        OutlinedTextField(
          value = dateIso,
          onValueChange = { dateIso = it },
          label = { Text("التاريخ (YYYY-MM-DD)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("البيان / الملاحظة") },
          modifier = Modifier.fillMaxWidth(),
        )
        errorText?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val amount = IqdMoneyUtils.parsePositiveIqd(amountText)
          when {
            yearId.isBlank() || categoryId.isBlank() || partyName.trim().length < 2 ->
              errorText = "أكمل العام والبند واسم الجهة."
            amount == null -> errorText = "أدخل مبلغاً صحيحاً موجباً بالدينار العراقي."
            else -> onConfirm(yearId, vType, categoryId, partyName, amount, method, dateIso, note)
          }
        },
        modifier = Modifier.height(48.dp).testTag("fin_vch_save_button"),
      ) { Text("ترحيل السند") }
    },
    dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") } },
  )
}

@Composable
fun ReasonConfirmDialog(
  title: String,
  description: String,
  confirmLabel: String,
  onDismiss: () -> Unit,
  onConfirm: (reason: String) -> Unit,
) {
  var reason by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it; errorText = null },
          label = { Text("السبب الموثق (5 أحرف على الأقل)") },
          modifier = Modifier.fillMaxWidth().testTag("fin_reason_input"),
        )
        errorText?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (reason.trim().length < 5) errorText = "يجب كتابة سبب واضح لا يقل عن 5 أحرف."
          else onConfirm(reason.trim())
        },
        modifier = Modifier.height(48.dp).testTag("fin_reason_confirm_button"),
      ) { Text(confirmLabel) }
    },
    dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") } },
  )
}
