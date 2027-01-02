package com.iraqischool.platform.local.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.iraqischool.platform.local.ui.SafeAlertDialogFrame
import com.iraqischool.platform.local.ui.UnifiedArabicDateField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.data.repository.BillingStudentOption
import com.iraqischool.platform.local.model.FinanceCategoryModel
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> FinDropdownField(
  label: String,
  selectedLabel: String,
  items: List<T>,
  itemLabel: (T) -> String,
  onSelect: (T) -> Unit,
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
      value = selectedLabel,
      onValueChange = {},
      readOnly = true,
      enabled = enabled,
      singleLine = true,
      label = { Text(label) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      modifier = Modifier
        .fillMaxWidth()
        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
    )
    ExposedDropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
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
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
  allowedCategoryTypes: List<FinanceCategoryType> = FinanceCategoryType.entries,
) {
  val safeTypes = remember(allowedCategoryTypes) {
    allowedCategoryTypes.ifEmpty { listOf(FinanceCategoryType.INCOME, FinanceCategoryType.EXPENSE) }
  }
  var code by remember { mutableStateOf("") }
  var nameAr by remember { mutableStateOf("") }
  var type by remember(safeTypes) {
    mutableStateOf(
      if (FinanceCategoryType.EXPENSE in safeTypes) FinanceCategoryType.EXPENSE else safeTypes.first(),
    )
  }
  var desc by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("إضافة بند مالي جديد") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SafeDialogErrorBanner(errorText ?: externalErrorAr)
        OutlinedTextField(
          value = code,
          onValueChange = { code = it; errorText = null },
          enabled = !isSaving,
          label = { Text("رمز البند (مثال: EXP-03)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_cat_code_input"),
        )
        OutlinedTextField(
          value = nameAr,
          onValueChange = { nameAr = it; errorText = null },
          enabled = !isSaving,
          label = { Text("اسم البند بالعربية") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_cat_name_input"),
        )
        FinDropdownField(
          label = "نوع البند",
          selectedLabel = type.labelAr,
          items = safeTypes,
          itemLabel = { it.labelAr },
          onSelect = { type = it; errorText = null },
          enabled = !isSaving,
          modifier = Modifier.testTag("fin_cat_type_dropdown"),
        )
        OutlinedTextField(
          value = desc,
          onValueChange = { desc = it; errorText = null },
          enabled = !isSaving,
          label = { Text("وصف مختصر") },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ البند",
        isSaving = isSaving,
        onClick = {
          if (code.trim().length < 2 || nameAr.trim().length < 2) {
            errorText = "أدخل رمزاً واسماً واضحين للبند المالي."
          } else {
            errorText = null
            onConfirm(code, nameAr, type, desc)
          }
        },
        modifier = Modifier.testTag("fin_cat_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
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
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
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

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("إصدار فاتورة قسط دراسي") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SafeDialogErrorBanner(errorText ?: externalErrorAr)
        FinDropdownField(
          label = "العام الدراسي",
          selectedLabel = academicYears.firstOrNull { it.id == yearId }?.label ?: "اختر العام",
          items = academicYears,
          itemLabel = { it.label },
          onSelect = { yearId = it.id; errorText = null },
          enabled = !isSaving,
        )
        FinDropdownField(
          label = "الطالب",
          selectedLabel = students.firstOrNull { it.id == studentId }?.fullName ?: "اختر الطالب",
          items = students,
          itemLabel = { "${it.fullName} (${it.studentCode})" },
          onSelect = { studentId = it.id; errorText = null },
          enabled = !isSaving,
        )
        FinDropdownField(
          label = "بند الرسوم والأقساط",
          selectedLabel = feeCategories.firstOrNull { it.id == categoryId }?.nameAr ?: "لا توجد بنود أقساط",
          items = feeCategories,
          itemLabel = { it.nameAr },
          onSelect = { categoryId = it.id; errorText = null },
          enabled = !isSaving,
        )
        OutlinedTextField(
          value = title,
          onValueChange = { title = it; errorText = null },
          enabled = !isSaving,
          label = { Text("عنوان الفاتورة / القسط") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_inv_title_input"),
        )
        UnifiedArabicDateField(
          value = dueDateIso,
          onValueChange = { dueDateIso = it; errorText = null },
          enabled = !isSaving,
          label = "تاريخ الاستحقاق",
          fieldTestTag = "fin_inv_due_date_input",
        )
        OutlinedTextField(
          value = grossText,
          onValueChange = { grossText = it; errorText = null },
          enabled = !isSaving,
          label = { Text("المبلغ الإجمالي (د.ع صحيح)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_inv_amount_input"),
        )
        OutlinedTextField(
          value = discountText,
          onValueChange = { discountText = it; errorText = null },
          enabled = !isSaving,
          label = { Text("الخصم (د.ع صحيح)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "إصدار الفاتورة",
        isSaving = isSaving,
        onClick = {
          val gross = IqdMoneyUtils.parsePositiveIqd(grossText)
          val disc = IqdMoneyUtils.parseNonNegativeIqd(discountText)
          when {
            yearId.isBlank() || studentId.isBlank() || categoryId.isBlank() || title.trim().length < 2 ->
              errorText = "أكمل العام والطالب وبند الأقساط وعنوان الفاتورة."
            gross == null -> errorText = "المبلغ يجب أن يكون عدداً صحيحاً موجباً بالدينار العراقي."
            disc == null || !IqdMoneyUtils.isValidDiscount(gross, disc) ->
              errorText = "الخصم غير صالح أو يتجاوز المبلغ الإجمالي."
            else -> {
              errorText = null
              onConfirm(yearId, studentId, categoryId, title, dueDateIso, gross, disc)
            }
          }
        },
        modifier = Modifier.testTag("fin_inv_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@Composable
fun RecordPaymentDialog(
  invoice: StudentInvoiceModel,
  defaultDateIso: String,
  onDismiss: () -> Unit,
  onConfirm: (amountIqd: Long, method: PaymentMethod, dateIso: String, partyName: String, note: String) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var amountText by remember(invoice.id) { mutableStateOf(invoice.remainingIqd.toString()) }
  var method by remember(invoice.id) { mutableStateOf(PaymentMethod.CASH) }
  var dateIso by remember(invoice.id) { mutableStateOf(defaultDateIso) }
  var partyName by remember(invoice.id) { mutableStateOf("ولي أمر ${invoice.studentName}") }
  var note by remember(invoice.id) { mutableStateOf("") }
  var errorText by remember(invoice.id) { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("تسجيل دفعة — ${invoice.invoiceNumber}") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SafeDialogErrorBanner(errorText ?: externalErrorAr)
        Text(
          "الطالب: ${invoice.studentName}\nالمتبقي حالياً: ${IqdMoneyUtils.formatIqd(invoice.remainingIqd)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it; errorText = null },
          enabled = !isSaving,
          label = { Text("مبلغ الدفعة (د.ع صحيح)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_pay_amount_input"),
        )
        FinDropdownField(
          label = "طريقة الدفع (توثيق محلي فقط)",
          selectedLabel = method.labelAr,
          items = PaymentMethod.entries,
          itemLabel = { it.labelAr },
          onSelect = { method = it; errorText = null },
          enabled = !isSaving,
        )
        UnifiedArabicDateField(
          value = dateIso,
          onValueChange = { dateIso = it; errorText = null },
          enabled = !isSaving,
          label = "تاريخ السند",
          fieldTestTag = "fin_pay_date_input",
        )
        OutlinedTextField(
          value = partyName,
          onValueChange = { partyName = it; errorText = null },
          enabled = !isSaving,
          label = { Text("الدافع / ولي الأمر") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it; errorText = null },
          enabled = !isSaving,
          label = { Text("ملاحظة مرجعية") },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "ترحيل سند القبض",
        isSaving = isSaving,
        onClick = {
          val amount = IqdMoneyUtils.parsePositiveIqd(amountText)
          when {
            amount == null -> errorText = "أدخل مبلغاً صحيحاً موجباً بالدينار العراقي."
            amount > invoice.remainingIqd -> errorText = "المبلغ يتجاوز الرصيد المتبقي (${IqdMoneyUtils.formatIqd(invoice.remainingIqd)})."
            else -> {
              errorText = null
              onConfirm(amount, method, dateIso, partyName, note)
            }
          }
        },
        modifier = Modifier.testTag("fin_pay_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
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
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
  allowTuitionCategories: Boolean = true,
) {
  var yearId by remember { mutableStateOf(academicYears.firstOrNull { it.isCurrent }?.id ?: academicYears.firstOrNull()?.id.orEmpty()) }
  var vType by remember { mutableStateOf(VoucherType.PAYMENT) }
  val validCats = remember(categories, vType, allowTuitionCategories) {
    categories.filter {
      !it.isArchived && if (vType == VoucherType.PAYMENT) {
        it.categoryType == FinanceCategoryType.EXPENSE
      } else {
        it.categoryType != FinanceCategoryType.EXPENSE &&
          (allowTuitionCategories || it.categoryType != FinanceCategoryType.TUITION_FEE)
      }
    }
  }
  var categoryId by remember(validCats) { mutableStateOf(validCats.firstOrNull()?.id.orEmpty()) }
  var partyName by remember { mutableStateOf("") }
  var amountText by remember { mutableStateOf("") }
  var method by remember { mutableStateOf(PaymentMethod.CASH) }
  var dateIso by remember { mutableStateOf(defaultDateIso) }
  var note by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("سند مالي جديد (قبض / صرف)") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SafeDialogErrorBanner(errorText ?: externalErrorAr)
        FinDropdownField(
          label = "نوع السند",
          selectedLabel = vType.labelAr,
          items = listOf(VoucherType.RECEIPT, VoucherType.PAYMENT),
          itemLabel = { it.labelAr },
          onSelect = { vType = it; errorText = null },
          enabled = !isSaving,
        )
        FinDropdownField(
          label = "العام الدراسي",
          selectedLabel = academicYears.firstOrNull { it.id == yearId }?.label ?: "اختر العام",
          items = academicYears,
          itemLabel = { it.label },
          onSelect = { yearId = it.id; errorText = null },
          enabled = !isSaving,
        )
        FinDropdownField(
          label = "البند المالي",
          selectedLabel = validCats.firstOrNull { it.id == categoryId }?.nameAr ?: "لا يوجد بند متوافق",
          items = validCats,
          itemLabel = { it.nameAr },
          onSelect = { categoryId = it.id; errorText = null },
          enabled = !isSaving,
        )
        OutlinedTextField(
          value = partyName,
          onValueChange = { partyName = it; errorText = null },
          enabled = !isSaving,
          label = { Text("الجهة / المستلم أو الدافع") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_vch_party_input"),
        )
        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it; errorText = null },
          enabled = !isSaving,
          label = { Text("المبلغ (د.ع صحيح)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("fin_vch_amount_input"),
        )
        FinDropdownField(
          label = "طريقة الدفع (محلي يدوي)",
          selectedLabel = method.labelAr,
          items = PaymentMethod.entries,
          itemLabel = { it.labelAr },
          onSelect = { method = it; errorText = null },
          enabled = !isSaving,
        )
        UnifiedArabicDateField(
          value = dateIso,
          onValueChange = { dateIso = it; errorText = null },
          enabled = !isSaving,
          label = "التاريخ",
          fieldTestTag = "fin_vch_date_input",
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it; errorText = null },
          enabled = !isSaving,
          label = { Text("البيان / الملاحظة") },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "ترحيل السند",
        isSaving = isSaving,
        onClick = {
          val amount = IqdMoneyUtils.parsePositiveIqd(amountText)
          when {
            yearId.isBlank() || categoryId.isBlank() || partyName.trim().length < 2 ->
              errorText = "أكمل العام والبند واسم الجهة."
            amount == null -> errorText = "أدخل مبلغاً صحيحاً موجباً بالدينار العراقي."
            else -> {
              errorText = null
              onConfirm(yearId, vType, categoryId, partyName, amount, method, dateIso, note)
            }
          }
        },
        modifier = Modifier.testTag("fin_vch_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}

@Composable
fun ReasonConfirmDialog(
  title: String,
  description: String,
  confirmLabel: String,
  onDismiss: () -> Unit,
  onConfirm: (reason: String) -> Unit,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  var reason by remember(title) { mutableStateOf("") }
  var errorText by remember(title) { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SafeDialogErrorBanner(errorText ?: externalErrorAr)
        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it; errorText = null },
          enabled = !isSaving,
          label = { Text("السبب الموثق (5 أحرف على الأقل)") },
          modifier = Modifier.fillMaxWidth().testTag("fin_reason_input"),
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = confirmLabel,
        isSaving = isSaving,
        onClick = {
          if (reason.trim().length < 5) {
            errorText = "يجب كتابة سبب واضح لا يقل عن 5 أحرف."
          } else {
            errorText = null
            onConfirm(reason.trim())
          }
        },
        modifier = Modifier.testTag("fin_reason_confirm_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
  )
}
