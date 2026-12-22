package com.iraqischool.platform.local.ui.finance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.FinanceCategoryModel
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.SecurityNoticeCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinancialScreen(
  state: FinancialUiState,
  onBackClick: () -> Unit,
  viewModel: FinancialViewModel,
) {
  BackHandler(onBack = onBackClick)
  var showCreateCategory by remember { mutableStateOf(false) }
  var showCreateInvoice by remember { mutableStateOf(false) }
  var showCreateVoucher by remember { mutableStateOf(false) }
  var payingInvoice by remember { mutableStateOf<StudentInvoiceModel?>(null) }
  var cancellingInvoice by remember { mutableStateOf<StudentInvoiceModel?>(null) }
  var reversingVoucher by remember { mutableStateOf<FinancialVoucherModel?>(null) }

  if (showCreateCategory) {
    CreateCategoryDialog(
      onDismiss = { showCreateCategory = false },
      onConfirm = { code, name, type, desc ->
        showCreateCategory = false
        viewModel.createCategory(code, name, type, desc)
      },
    )
  }
  if (showCreateInvoice) {
    CreateInvoiceDialog(
      defaultDateIso = state.todayIso,
      academicYears = state.academicYears,
      students = state.billingStudents,
      categories = state.categories,
      onDismiss = { showCreateInvoice = false },
      onConfirm = { yearId, studentId, catId, title, due, gross, disc ->
        showCreateInvoice = false
        viewModel.createInvoice(yearId, studentId, catId, title, due, gross, disc)
      },
    )
  }
  if (showCreateVoucher) {
    CreateGeneralVoucherDialog(
      defaultDateIso = state.todayIso,
      academicYears = state.academicYears,
      categories = state.categories,
      onDismiss = { showCreateVoucher = false },
      onConfirm = { yearId, vType, catId, party, amount, method, dateIso, note ->
        showCreateVoucher = false
        viewModel.createGeneralVoucher(yearId, vType, catId, party, amount, method, dateIso, note)
      },
    )
  }
  payingInvoice?.let { inv ->
    RecordPaymentDialog(
      invoice = inv,
      defaultDateIso = state.todayIso,
      onDismiss = { payingInvoice = null },
      onConfirm = { amount, method, dateIso, party, note ->
        payingInvoice = null
        viewModel.recordPayment(inv.id, amount, method, dateIso, party, note)
      },
    )
  }
  cancellingInvoice?.let { inv ->
    ReasonConfirmDialog(
      title = "إلغاء الفاتورة ${inv.invoiceNumber}",
      description = "يُلغى المستحق مع الاحتفاظ بالسجل لأغراض التدقيق. لا يمكن إلغاء فاتورة لها دفعات معتمدة.",
      confirmLabel = "تأكيد الإلغاء",
      onDismiss = { cancellingInvoice = null },
      onConfirm = { reason ->
        cancellingInvoice = null
        viewModel.cancelInvoice(inv.id, reason)
      },
    )
  }
  reversingVoucher?.let { vch ->
    ReasonConfirmDialog(
      title = "عكس السند ${vch.voucherNumber}",
      description = "لا تُحذف السندات المعتمدة نهائياً؛ سيتم إنشاء قيد عكسي موثق وتحديث الأرصدة تلقائياً.",
      confirmLabel = "إنشاء قيد عكسي",
      onDismiss = { reversingVoucher = null },
      onConfirm = { reason ->
        reversingVoucher = null
        viewModel.reverseVoucher(vch.id, reason)
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = { PlatformTopBar(title = "الإدارة المالية • ${state.activeRole.arabicLabel()}", onBackClick = onBackClick) },
    floatingActionButton = {
      if (state.deniedMessageAr == null && !state.isLoading && state.canCreate && state.activeTab != FinancialTab.REPORT) {
        FloatingActionButton(
          onClick = {
            when (state.activeTab) {
              FinancialTab.INVOICES -> showCreateInvoice = true
              FinancialTab.VOUCHERS -> showCreateVoucher = true
              FinancialTab.CATEGORIES -> showCreateCategory = true
              FinancialTab.REPORT -> Unit
            }
          },
          modifier = Modifier.testTag("fin_fab_add"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = "إضافة")
        }
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
      when {
        state.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        state.deniedMessageAr != null -> {
          Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR)
            SecurityNoticeCard(icon = Icons.Outlined.Lock, text = state.deniedMessageAr)
            OutlinedButton(
              onClick = onBackClick,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fin_denied_back_button"),
            ) { Text("العودة إلى الرئيسية") }
          }
        }
        else -> {
          Column(modifier = Modifier.fillMaxSize().widthIn(max = 700.dp)) {
            PrimaryTabRow(selectedTabIndex = state.activeTab.ordinal) {
              FinancialTab.entries.forEach { tab ->
                Tab(
                  selected = state.activeTab == tab,
                  onClick = { viewModel.selectTab(tab) },
                  text = { Text(tab.labelAr) },
                  modifier = Modifier.testTag(tab.testTag),
                )
              }
            }

            LazyColumn(
              modifier = Modifier.fillMaxSize().testTag("fin_list"),
              contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              item { PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR) }
              item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }
              item {
                SecurityNoticeCard(
                  icon = Icons.Outlined.Lock,
                  text = "محاسبة محلية بالدينار العراقي (IQD صحيح دون تقريب عشري) • لا توجد بوابات دفع إلكتروني • ممنوع حذف السندات المعتمدة (العكس الموثق فقط).",
                )
              }

              when (state.activeTab) {
                FinancialTab.REPORT -> {
                  item { FinancialReportCards(state) }
                  item { SectionHeader(title = "تفصيل المجاميع حسب البنود المالية") }
                  if (state.report.categoryTotals.isEmpty()) {
                    item { Text("لا توجد حركات مرحلة بعد.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                  } else {
                    items(state.report.categoryTotals, key = { it.categoryId }) { row ->
                      Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                      ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                          Column(modifier = Modifier.weight(1f)) {
                            Text(row.categoryNameAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("${row.categoryType.labelAr} • ${row.entriesCount} سند معتمد", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                          }
                          Text(IqdMoneyUtils.formatIqd(row.postedTotalIqd), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                      }
                    }
                  }
                }
                FinancialTab.INVOICES -> {
                  item { FinanceSearchField(state.searchQuery, viewModel::updateSearch, "بحث برقم الفاتورة أو اسم الطالب") }
                  item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      FilterChip(
                        selected = state.selectedInvoiceStatus == null,
                        onClick = { viewModel.selectInvoiceStatus(null) },
                        label = { Text("الكل") },
                        modifier = Modifier.height(48.dp),
                      )
                      InvoiceStatus.entries.forEach { st ->
                        FilterChip(
                          selected = state.selectedInvoiceStatus == st,
                          onClick = { viewModel.selectInvoiceStatus(st) },
                          label = { Text(st.labelAr) },
                          modifier = Modifier.height(48.dp),
                        )
                      }
                      FilterChip(
                        selected = state.showArchived,
                        onClick = { viewModel.toggleShowArchived(!state.showArchived) },
                        label = { Text("المؤرشفة") },
                        modifier = Modifier.height(48.dp),
                      )
                    }
                  }
                  if (state.filteredInvoices.isEmpty()) {
                    item { Text("لا توجد فواتير مطابقة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                  } else {
                    items(state.filteredInvoices, key = { it.id }) { inv ->
                      InvoiceCard(
                        invoice = inv,
                        canCreate = state.canCreate,
                        canUpdate = state.canUpdate,
                        canArchive = state.canArchive,
                        onPay = { payingInvoice = inv },
                        onCancel = { cancellingInvoice = inv },
                        onToggleArchive = { viewModel.setInvoiceArchived(inv.id, !inv.isArchived) },
                      )
                    }
                  }
                }
                FinancialTab.VOUCHERS -> {
                  item { FinanceSearchField(state.searchQuery, viewModel::updateSearch, "بحث برقم السند أو الجهة أو البند") }
                  item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      FilterChip(
                        selected = state.selectedVoucherType == null,
                        onClick = { viewModel.selectVoucherType(null) },
                        label = { Text("الكل") },
                        modifier = Modifier.height(48.dp),
                      )
                      VoucherType.entries.forEach { vt ->
                        FilterChip(
                          selected = state.selectedVoucherType == vt,
                          onClick = { viewModel.selectVoucherType(vt) },
                          label = { Text(vt.labelAr) },
                          modifier = Modifier.height(48.dp),
                        )
                      }
                    }
                  }
                  if (state.filteredVouchers.isEmpty()) {
                    item { Text("لا توجد سندات مطابقة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                  } else {
                    items(state.filteredVouchers, key = { it.id }) { vch ->
                      VoucherCard(
                        voucher = vch,
                        canUpdate = state.canUpdate,
                        canArchive = state.canArchive,
                        onReverse = { reversingVoucher = vch },
                        onToggleArchive = { viewModel.setVoucherArchived(vch.id, !vch.isArchived) },
                      )
                    }
                  }
                }
                FinancialTab.CATEGORIES -> {
                  items(state.categories, key = { it.id }) { cat -> CategoryCard(cat) }
                }
              }
              item { Spacer(Modifier.height(72.dp)) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FinanceSearchField(query: String, onQueryChange: (String) -> Unit, label: String) {
  OutlinedTextField(
    value = query,
    onValueChange = onQueryChange,
    singleLine = true,
    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
    trailingIcon = if (query.isNotEmpty()) {
      {
        IconButton(onClick = { onQueryChange("") }) {
          Icon(Icons.Outlined.Close, contentDescription = "مسح")
        }
      }
    } else null,
    label = { Text(label) },
    modifier = Modifier.fillMaxWidth().testTag("fin_search_input"),
  )
}

@Composable
private fun FinancialReportCards(state: FinancialUiState) {
  val r = state.report
  Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("fin_report_summary")) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      MetricCard("إجمالي الإيرادات", IqdMoneyUtils.formatIqd(r.totalRevenueIqd), Modifier.weight(1f))
      MetricCard("إجمالي المصروفات", IqdMoneyUtils.formatIqd(r.totalExpensesIqd), Modifier.weight(1f))
    }
    MetricCard("صافي الرصيد التشغيلي", IqdMoneyUtils.formatIqd(r.netBalanceIqd), Modifier.fillMaxWidth(), emphasize = true)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      MetricCard("المستحق (صافي الفواتير)", IqdMoneyUtils.formatIqd(r.totalInvoicedNetIqd), Modifier.weight(1f))
      MetricCard("المتبقي غير المحصّل", IqdMoneyUtils.formatIqd(r.totalOutstandingIqd), Modifier.weight(1f))
    }
    Text(
      "السندات المعتمدة النشطة: ${r.activeVouchersCount} • المعكوسة محاسبياً: ${r.reversedVouchersCount} • المحصّل من الفواتير: ${IqdMoneyUtils.formatIqd(r.totalCollectedOnInvoicesIqd)}",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun MetricCard(title: String, value: String, modifier: Modifier = Modifier, emphasize: Boolean = false) {
  Surface(
    color = if (emphasize) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, if (emphasize) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(title, style = MaterialTheme.typography.labelMedium, color = if (emphasize) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
      Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (emphasize) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InvoiceCard(
  invoice: StudentInvoiceModel,
  canCreate: Boolean,
  canUpdate: Boolean,
  canArchive: Boolean,
  onPay: () -> Unit,
  onCancel: () -> Unit,
  onToggleArchive: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("fin_invoice_card_${invoice.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(invoice.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        RoleBadgePill(invoice.status.labelAr)
      }
      Text("${invoice.invoiceNumber} • ${invoice.studentName} • الاستحقاق: ${invoice.dueDateIso}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(
        "الصافي: ${IqdMoneyUtils.formatIqd(invoice.netAmountIqd)} • المدفوع: ${IqdMoneyUtils.formatIqd(invoice.paidIqd)} • المتبقي: ${IqdMoneyUtils.formatIqd(invoice.remainingIqd)}",
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
      )
      invoice.cancelReasonAr?.let {
        Text("سبب الإلغاء: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
        if (canCreate && invoice.remainingIqd > 0L && invoice.status != InvoiceStatus.CANCELLED) {
          Button(onClick = onPay, modifier = Modifier.height(48.dp)) { Text("تسجيل دفعة") }
        }
        if (canUpdate && invoice.paidIqd == 0L && invoice.status != InvoiceStatus.CANCELLED) {
          TextButton(onClick = onCancel, modifier = Modifier.height(48.dp)) { Text("إلغاء الفاتورة") }
        }
        if (canArchive && (invoice.isArchived || invoice.status in setOf(InvoiceStatus.PAID, InvoiceStatus.CANCELLED))) {
          IconButton(onClick = onToggleArchive) {
            Icon(Icons.Outlined.Archive, contentDescription = if (invoice.isArchived) "استعادة" else "أرشفة", modifier = Modifier.size(20.dp))
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoucherCard(
  voucher: FinancialVoucherModel,
  canUpdate: Boolean,
  canArchive: Boolean,
  onReverse: () -> Unit,
  onToggleArchive: () -> Unit,
) {
  Surface(
    color = if (voucher.status == VoucherStatus.REVERSED) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("fin_voucher_card_${voucher.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${voucher.voucherType.labelAr} • ${voucher.voucherNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        RoleBadgePill(voucher.status.labelAr)
      }
      Text(IqdMoneyUtils.formatIqd(voucher.amountIqd), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
      Text("${voucher.categoryNameAr} • ${voucher.partyName} • ${voucher.paymentMethod.labelAr} • ${voucher.transactionDateIso}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      if (voucher.referenceNote.isNotBlank()) Text(voucher.referenceNote, style = MaterialTheme.typography.bodySmall)
      voucher.reversalReasonAr?.let {
        Text("سبب القيد العكسي: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
        if (canUpdate && voucher.voucherType != VoucherType.REVERSAL && voucher.status == VoucherStatus.POSTED) {
          OutlinedButton(onClick = onReverse, modifier = Modifier.height(48.dp)) {
            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(" عكس موثق")
          }
        }
        if (canArchive) {
          IconButton(onClick = onToggleArchive) {
            Icon(Icons.Outlined.Archive, contentDescription = if (voucher.isArchived) "استعادة" else "أرشفة", modifier = Modifier.size(20.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun CategoryCard(category: FinanceCategoryModel) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("fin_category_card_${category.code}"),
  ) {
    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(modifier = Modifier.weight(1f)) {
        Text("${category.nameAr} (${category.code})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (category.description.isNotBlank()) {
          Text(category.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      RoleBadgePill(category.categoryType.labelAr)
    }
  }
}
