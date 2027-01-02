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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.FinanceCategoryModel
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardFilterChip
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.StandardSearchField
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppNumericTypography
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinancialScreen(
  state: FinancialUiState,
  onBackClick: () -> Unit,
  viewModel: FinancialViewModel,
  onOpenStudentStatement: ((studentId: String) -> Unit)? = null,
) {
  val handleBack: () -> Unit = {
    if (!viewModel.navigateFinHierarchyUp()) {
      onBackClick()
    }
  }
  BackHandler(onBack = handleBack)
  var showCreateCategory by remember { mutableStateOf(false) }
  var showCreateInvoice by remember { mutableStateOf(false) }
  var showCreateVoucher by remember { mutableStateOf(false) }
  var payingInvoice by remember { mutableStateOf<StudentInvoiceModel?>(null) }
  var cancellingInvoice by remember { mutableStateOf<StudentInvoiceModel?>(null) }
  var reversingVoucher by remember { mutableStateOf<FinancialVoucherModel?>(null) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }
  var hierStudentSearch by remember { mutableStateOf("") }
  var hierStudentFilter by remember { mutableStateOf(FinancialStudentFilter.ALL) }
  val domain = IraqiThemeTokens.domainColors.adminFinance

  if (showCreateCategory) {
    CreateCategoryDialog(
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      allowedCategoryTypes = state.capabilities.allowedNewCategoryTypes,
      onDismiss = {
        if (!state.isSaving) {
          showCreateCategory = false
          dialogErrorAr = null
        }
      },
      onConfirm = { code, name, type, desc ->
        dialogErrorAr = null
        viewModel.createCategory(
          code,
          name,
          type,
          desc,
          onSuccess = {
            showCreateCategory = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }
  if (showCreateInvoice) {
    CreateInvoiceDialog(
      defaultDateIso = state.todayIso,
      academicYears = state.academicYears,
      students = state.billingStudents,
      categories = state.categories,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreateInvoice = false
          dialogErrorAr = null
        }
      },
      onConfirm = { yearId, studentId, catId, title, due, gross, disc ->
        dialogErrorAr = null
        viewModel.createInvoice(
          yearId,
          studentId,
          catId,
          title,
          due,
          gross,
          disc,
          onSuccess = {
            showCreateInvoice = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }
  if (showCreateVoucher) {
    CreateGeneralVoucherDialog(
      defaultDateIso = state.todayIso,
      academicYears = state.academicYears,
      categories = state.categories,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      allowTuitionCategories = state.capabilities.tuitionFeesEnabled,
      onDismiss = {
        if (!state.isSaving) {
          showCreateVoucher = false
          dialogErrorAr = null
        }
      },
      onConfirm = { yearId, vType, catId, party, amount, method, dateIso, note ->
        dialogErrorAr = null
        viewModel.createGeneralVoucher(
          yearId,
          vType,
          catId,
          party,
          amount,
          method,
          dateIso,
          note,
          onSuccess = {
            showCreateVoucher = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }
  payingInvoice?.let { inv ->
    RecordPaymentDialog(
      invoice = inv,
      defaultDateIso = state.todayIso,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          payingInvoice = null
          dialogErrorAr = null
        }
      },
      onConfirm = { amount, method, dateIso, party, note ->
        dialogErrorAr = null
        viewModel.recordPayment(
          inv.id,
          amount,
          method,
          dateIso,
          party,
          note,
          onSuccess = {
            payingInvoice = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }
  cancellingInvoice?.let { inv ->
    ReasonConfirmDialog(
      title = "إلغاء الفاتورة ${inv.invoiceNumber}",
      description = "يُلغى المستحق مع الاحتفاظ بالسجل لأغراض التدقيق. لا يمكن إلغاء فاتورة لها دفعات معتمدة.",
      confirmLabel = "تأكيد الإلغاء",
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          cancellingInvoice = null
          dialogErrorAr = null
        }
      },
      onConfirm = { reason ->
        dialogErrorAr = null
        viewModel.cancelInvoice(
          inv.id,
          reason,
          onSuccess = {
            cancellingInvoice = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }
  reversingVoucher?.let { vch ->
    ReasonConfirmDialog(
      title = "عكس السند ${vch.voucherNumber}",
      description = "لا تُحذف السندات المعتمدة نهائياً؛ سيتم إنشاء قيد عكسي موثق وتحديث الأرصدة تلقائياً.",
      confirmLabel = "إنشاء قيد عكسي",
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          reversingVoucher = null
          dialogErrorAr = null
        }
      },
      onConfirm = { reason ->
        dialogErrorAr = null
        viewModel.reverseVoucher(
          vch.id,
          reason,
          onSuccess = {
            reversingVoucher = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = { PlatformTopBar(title = "الإدارة المالية", onBackClick = handleBack) },
    floatingActionButton = {
      val fabAllowedForTab = when (state.activeTab) {
        FinancialTab.REPORT, FinancialTab.HIERARCHICAL -> false
        FinancialTab.INVOICES -> state.capabilities.studentInvoicesEnabled
        FinancialTab.VOUCHERS, FinancialTab.CATEGORIES -> true
      }
      if (state.deniedMessageAr == null && !state.isLoading && state.canCreate && fabAllowedForTab) {
        FloatingActionButton(
          onClick = {
            dialogErrorAr = null
            when (state.activeTab) {
              FinancialTab.INVOICES -> showCreateInvoice = true
              FinancialTab.VOUCHERS -> showCreateVoucher = true
              FinancialTab.CATEGORIES -> showCreateCategory = true
              FinancialTab.REPORT, FinancialTab.HIERARCHICAL -> Unit
            }
          },
          containerColor = domain.text,
          contentColor = domain.onFilled,
          modifier = Modifier.testTag("fin_fab_add"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = "إضافة")
        }
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
      when {
        state.isLoading -> StandardLoadingState(
          message = "جارٍ تحميل البيانات المالية…",
          modifier = Modifier.align(Alignment.Center),
        )
        state.deniedMessageAr != null -> {
          Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SecurityNoticeCard(icon = Icons.Outlined.Lock, text = state.deniedMessageAr)
            OutlinedButton(
              onClick = onBackClick,
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("fin_denied_back_button"),
            ) { Text("العودة إلى الرئيسية") }
          }
        }
        else -> {
          Column(modifier = Modifier.fillMaxSize().widthIn(max = AppComponentSizes.contentMaxWidth)) {
            val selectedTabIdx = state.visibleTabs.indexOf(state.activeTab).coerceAtLeast(0)
            PrimaryScrollableTabRow(
              selectedTabIndex = selectedTabIdx,
              edgePadding = AppSpacing.screenHorizontal,
              modifier = Modifier.fillMaxWidth().testTag("fin_tabs_row"),
            ) {
              state.visibleTabs.forEach { tab ->
                val tabLabel = if (tab == FinancialTab.INVOICES && state.isGovernmentLegacyArchive) {
                  "أرشيف الأقساط"
                } else {
                  tab.labelAr
                }
                Tab(
                  selected = state.activeTab == tab,
                  onClick = { viewModel.selectTab(tab) },
                  text = {
                    Text(
                      text = tabLabel,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  modifier = Modifier
                    .heightIn(min = AppComponentSizes.minTouchTarget)
                    .testTag(tab.testTag),
                )
              }
            }

            LazyColumn(
              modifier = Modifier.fillMaxSize().testTag("fin_list"),
              contentPadding = PaddingValues(
                horizontal = AppSpacing.screenHorizontal,
                vertical = AppSpacing.screenVertical,
              ),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
              item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }
              item {
                SecurityNoticeCard(
                  icon = Icons.Outlined.Lock,
                  text = "${state.schoolType.labelAr} • العملة المعتمدة: الدينار العراقي (د.ع) • لا تُحذف السندات المعتمدة؛ تُصحَّح بسند عكسي موثق.",
                )
              }

              when (state.activeTab) {
                FinancialTab.REPORT -> {
                  item {
                    FinancialReportCards(
                      state = state,
                      onOpenHierarchical = if (state.capabilities.tuitionReportsEnabled) {
                        { viewModel.openHierarchicalOverview() }
                      } else {
                        null
                      },
                    )
                  }
                  item {
                    DomainSectionHeader(
                      title = "تفصيل المجاميع حسب البنود المالية",
                      domainPalette = domain,
                      icon = Icons.Outlined.AccountBalanceWallet,
                      trailingCountLabel = "${state.report.categoryTotals.size} بند",
                    )
                  }
                  if (state.report.categoryTotals.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد حركات مرحلة بعد",
                        description = "ستظهر مجاميع البنود المالية تلقائياً فور اعتماد سندات قبض أو صرف.",
                        icon = Icons.Outlined.AccountBalanceWallet,
                        domainPalette = domain,
                      )
                    }
                  } else {
                    items(state.report.categoryTotals, key = { it.categoryId }) { row ->
                      Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(AppRadii.medium),
                        border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                      ) {
                        Row(
                          modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        ) {
                          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
                            Text(
                              text = row.categoryNameAr,
                              style = MaterialTheme.typography.titleSmall,
                              fontWeight = FontWeight.SemiBold,
                              maxLines = 1,
                              overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                              text = "${row.categoryType.labelAr} • ${row.entriesCount} سند معتمد",
                              style = MaterialTheme.typography.bodySmall,
                              color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                          }
                          Text(
                            text = IqdMoneyUtils.formatIqd(row.postedTotalIqd),
                            style = AppNumericTypography.tableCell,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                          )
                        }
                      }
                    }
                  }
                }
                FinancialTab.HIERARCHICAL -> {
                  hierarchicalFinancialOverviewItems(
                    snapshot = state.hierarchicalFinance,
                    mode = state.finHierarchyMode,
                    selectedGradeId = state.selectedFinGradeId,
                    selectedSectionId = state.selectedFinSectionId,
                    studentSearchQuery = hierStudentSearch,
                    studentFilter = hierStudentFilter,
                    onSelectYear = { yearId ->
                      hierStudentSearch = ""
                      hierStudentFilter = FinancialStudentFilter.ALL
                      viewModel.selectFinAcademicYear(yearId)
                    },
                    onOpenSchool = {
                      hierStudentSearch = ""
                      hierStudentFilter = FinancialStudentFilter.ALL
                      viewModel.openFinSchoolOverview()
                    },
                    onOpenGrade = { gradeId ->
                      hierStudentSearch = ""
                      hierStudentFilter = FinancialStudentFilter.ALL
                      viewModel.drillIntoFinGrade(gradeId)
                    },
                    onOpenSection = { sectionId ->
                      hierStudentSearch = ""
                      hierStudentFilter = FinancialStudentFilter.ALL
                      viewModel.drillIntoFinSection(sectionId)
                    },
                    onNavigateUp = {
                      hierStudentSearch = ""
                      hierStudentFilter = FinancialStudentFilter.ALL
                      viewModel.navigateFinHierarchyUp()
                    },
                    onStudentSearchChange = { hierStudentSearch = it },
                    onSelectStudentFilter = { hierStudentFilter = it },
                    onOpenStudentStatement = onOpenStudentStatement,
                  )
                }
                FinancialTab.INVOICES -> {
                  if (state.isGovernmentLegacyArchive) {
                    item {
                      SecurityNoticeCard(
                        icon = Icons.Outlined.Lock,
                        text = "أرشيف الأقساط التاريخي (للقراءة فقط): تُحفظ جميع الفواتير السابقة كما هي دون السماح بإصدار فواتير أو دفعات جديدة. يقتصر إلغاء الفاتورة غير المدفوعة على المدير فقط مع ذكر السبب، بينما يبقى العكس المحاسبي للسندات متاحاً وفق الصلاحيات.",
                        modifier = Modifier.testTag("fin_legacy_archive_notice"),
                      )
                    }
                  }
                  item {
                    StandardSearchField(
                      query = state.searchQuery,
                      onQueryChange = viewModel::updateSearch,
                      placeholder = "بحث برقم الفاتورة أو اسم الطالب…",
                      testTagPrefix = "fin_search",
                    )
                  }
                  item {
                    val hasInvoiceChipFilters = state.selectedInvoiceStatus != null || state.showArchived
                    LazyRow(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      item(key = "inv_all") {
                        StandardFilterChip(
                          label = "الكل",
                          selected = state.selectedInvoiceStatus == null,
                          onClick = { viewModel.selectInvoiceStatus(null) },
                          modifier = Modifier.testTag("fin_invoice_status_chip_all"),
                        )
                      }
                      items(InvoiceStatus.entries, key = { it.name }) { st ->
                        StandardFilterChip(
                          label = st.labelAr,
                          selected = state.selectedInvoiceStatus == st,
                          onClick = { viewModel.selectInvoiceStatus(st) },
                          modifier = Modifier.testTag("fin_invoice_status_chip_${st.name}"),
                        )
                      }
                      item(key = "inv_archived") {
                        StandardFilterChip(
                          label = "المؤرشفة",
                          selected = state.showArchived,
                          leadingIcon = Icons.Outlined.Archive,
                          onClick = { viewModel.toggleShowArchived(!state.showArchived) },
                          modifier = Modifier.testTag("fin_invoice_archived_chip"),
                        )
                      }
                      if (hasInvoiceChipFilters) {
                        item(key = "inv_reset") {
                          TextButton(
                            onClick = {
                              viewModel.selectInvoiceStatus(null)
                              if (state.showArchived) viewModel.toggleShowArchived(false)
                            },
                            modifier = Modifier
                              .heightIn(min = AppComponentSizes.minTouchTarget)
                              .testTag("fin_invoice_reset_filters_button"),
                          ) {
                            Text("مسح الفلاتر")
                          }
                        }
                      }
                    }
                  }
                  val hasInvoiceFilters = state.searchQuery.isNotBlank() || state.selectedInvoiceStatus != null || state.showArchived
                  val canCreateNewInvoice = state.canCreate && state.capabilities.studentInvoicesEnabled
                  item {
                    DomainSectionHeader(
                      title = if (state.isGovernmentLegacyArchive) "أرشيف الأقساط التاريخي" else "الفواتير والأقساط",
                      domainPalette = domain,
                      icon = AppIcons.receipt,
                      trailingCountLabel = "${state.filteredInvoices.size} فاتورة",
                    )
                  }
                  if (state.filteredInvoices.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد فواتير مطابقة",
                        description = if (hasInvoiceFilters) {
                          "جرّب مسح البحث أو تغيير حالة الفاتورة المعروضة."
                        } else if (state.isGovernmentLegacyArchive) {
                          "لا توجد فواتير مؤرشفة مطابقة للتصفية الحالية."
                        } else {
                          "ابدأ بإصدار أول فاتورة أو قسط دراسي للطلاب."
                        },
                        icon = AppIcons.receipt,
                        domainPalette = domain,
                        actionLabel = when {
                          hasInvoiceFilters -> "مسح التصفية"
                          canCreateNewInvoice -> "إصدار فاتورة"
                          else -> null
                        },
                        onActionClick = when {
                          hasInvoiceFilters -> {
                            {
                              viewModel.updateSearch("")
                              viewModel.selectInvoiceStatus(null)
                              if (state.showArchived) viewModel.toggleShowArchived(false)
                            }
                          }
                          canCreateNewInvoice -> {
                            { dialogErrorAr = null; showCreateInvoice = true }
                          }
                          else -> null
                        },
                      )
                    }
                  } else {
                    items(state.filteredInvoices, key = { it.id }) { inv ->
                      FinancialInvoiceCard(
                        invoice = inv,
                        canPay = canCreateNewInvoice,
                        canCancel = state.canCancelInvoice,
                        canArchive = state.canArchive,
                        onPay = { dialogErrorAr = null; payingInvoice = inv },
                        onCancel = { dialogErrorAr = null; cancellingInvoice = inv },
                        onToggleArchive = { viewModel.setInvoiceArchived(inv.id, !inv.isArchived) },
                        onOpenStudentStatement = onOpenStudentStatement?.let { open -> { open(inv.studentId) } },
                      )
                    }
                  }
                }
                FinancialTab.VOUCHERS -> {
                  item {
                    StandardSearchField(
                      query = state.searchQuery,
                      onQueryChange = viewModel::updateSearch,
                      placeholder = "بحث برقم السند أو الجهة أو البند…",
                      testTagPrefix = "fin_search",
                    )
                  }
                  item {
                    LazyRow(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      item(key = "vch_all") {
                        StandardFilterChip(
                          label = "الكل",
                          selected = state.selectedVoucherType == null,
                          onClick = { viewModel.selectVoucherType(null) },
                          modifier = Modifier.testTag("fin_voucher_type_chip_all"),
                        )
                      }
                      items(VoucherType.entries, key = { it.name }) { vt ->
                        StandardFilterChip(
                          label = vt.labelAr,
                          selected = state.selectedVoucherType == vt,
                          onClick = { viewModel.selectVoucherType(vt) },
                          modifier = Modifier.testTag("fin_voucher_type_chip_${vt.name}"),
                        )
                      }
                      if (state.selectedVoucherType != null) {
                        item(key = "vch_reset") {
                          TextButton(
                            onClick = { viewModel.selectVoucherType(null) },
                            modifier = Modifier
                              .heightIn(min = AppComponentSizes.minTouchTarget)
                              .testTag("fin_voucher_reset_filters_button"),
                          ) {
                            Text("مسح الفلاتر")
                          }
                        }
                      }
                    }
                  }
                  val hasVoucherFilters = state.searchQuery.isNotBlank() || state.selectedVoucherType != null
                  item {
                    DomainSectionHeader(
                      title = "السندات المالية",
                      domainPalette = domain,
                      icon = Icons.Outlined.Payments,
                      trailingCountLabel = "${state.filteredVouchers.size} سند",
                    )
                  }
                  if (state.filteredVouchers.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد سندات مطابقة",
                        description = if (hasVoucherFilters) {
                          "جرّب تعديل عبارة البحث أو عرض جميع أنواع السندات."
                        } else {
                          "لم تُسجّل سندات مالية بعد. يمكنك إنشاء سند قبض أو صرف جديد."
                        },
                        icon = Icons.Outlined.Payments,
                        domainPalette = domain,
                        actionLabel = when {
                          hasVoucherFilters -> "مسح التصفية"
                          state.canCreate -> "إنشاء سند مالي"
                          else -> null
                        },
                        onActionClick = when {
                          hasVoucherFilters -> {
                            {
                              viewModel.updateSearch("")
                              viewModel.selectVoucherType(null)
                            }
                          }
                          state.canCreate -> {
                            { dialogErrorAr = null; showCreateVoucher = true }
                          }
                          else -> null
                        },
                      )
                    }
                  } else {
                    items(state.filteredVouchers, key = { it.id }) { vch ->
                      val canLinkStudent = vch.studentId != null &&
                        (state.capabilities.studentInvoicesEnabled || state.hasLegacyTuitionHistory)
                      FinancialVoucherCard(
                        voucher = vch,
                        canUpdate = state.canUpdate,
                        canArchive = state.canArchive,
                        onReverse = { dialogErrorAr = null; reversingVoucher = vch },
                        onToggleArchive = { viewModel.setVoucherArchived(vch.id, !vch.isArchived) },
                        onOpenStudentStatement = if (canLinkStudent) {
                          onOpenStudentStatement?.let { open -> { open(vch.studentId!!) } }
                        } else {
                          null
                        },
                      )
                    }
                  }
                }
                FinancialTab.CATEGORIES -> {
                  item {
                    DomainSectionHeader(
                      title = "البنود المالية",
                      domainPalette = domain,
                      icon = Icons.Outlined.Category,
                      trailingCountLabel = "${state.categories.size} بند",
                    )
                  }
                  if (state.categories.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد بنود مالية مسجلة",
                        description = if (state.capabilities.studentInvoicesEnabled) {
                          "أضف بنود الإيرادات والمصروفات لتصنيف الفواتير والسندات."
                        } else {
                          "أضف بنود الإيرادات والمصروفات العامة لتصنيف السندات."
                        },
                        icon = Icons.Outlined.Category,
                        domainPalette = domain,
                        actionLabel = if (state.canCreate) "إضافة بند مالي" else null,
                        onActionClick = if (state.canCreate) {
                          { dialogErrorAr = null; showCreateCategory = true }
                        } else null,
                      )
                    }
                  } else {
                    items(state.categories, key = { it.id }) { cat -> CategoryCard(cat) }
                  }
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
private fun FinancialReportCards(
  state: FinancialUiState,
  onOpenHierarchical: (() -> Unit)? = null,
) {
  val r = state.report
  val showTuition = state.capabilities.tuitionReportsEnabled
  Column(
    verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
    modifier = Modifier.testTag("fin_report_summary"),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.itemGap), modifier = Modifier.fillMaxWidth()) {
      MetricCard("إجمالي الإيرادات", IqdMoneyUtils.formatIqd(r.totalRevenueIqd), Modifier.weight(1f))
      MetricCard("إجمالي المصروفات", IqdMoneyUtils.formatIqd(r.totalExpensesIqd), Modifier.weight(1f))
    }
    MetricCard("صافي الرصيد التشغيلي", IqdMoneyUtils.formatIqd(r.netBalanceIqd), Modifier.fillMaxWidth(), emphasize = true)
    if (showTuition) {
      Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.itemGap), modifier = Modifier.fillMaxWidth()) {
        MetricCard("المستحق (صافي الفواتير)", IqdMoneyUtils.formatIqd(r.totalInvoicedNetIqd), Modifier.weight(1f))
        MetricCard("المتبقي غير المحصّل", IqdMoneyUtils.formatIqd(r.totalOutstandingIqd), Modifier.weight(1f))
      }
      Text(
        "السندات المعتمدة النشطة: ${r.activeVouchersCount} • المعكوسة محاسبياً: ${r.reversedVouchersCount} • المحصّل من الفواتير: ${IqdMoneyUtils.formatIqd(r.totalCollectedOnInvoicesIqd)}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (onOpenHierarchical != null) {
        OutlinedButton(
          onClick = onOpenHierarchical,
          shape = RoundedCornerShape(AppRadii.button),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentSizes.buttonMinHeight)
            .testTag("fin_open_hierarchical_button"),
        ) {
          Text(
            text = "استعراض التحصيل الهرمي (صف ← شعبة ← طالب)",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    } else {
      Text(
        "السندات المعتمدة النشطة: ${r.activeVouchersCount} • المعكوسة محاسبياً: ${r.reversedVouchersCount}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun MetricCard(title: String, value: String, modifier: Modifier = Modifier, emphasize: Boolean = false) {
  Surface(
    color = if (emphasize) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(
      AppBorderWidth.hairline,
      if (emphasize) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = if (emphasize) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = AppNumericTypography.kpiMedium,
        fontWeight = FontWeight.Bold,
        color = if (emphasize) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CategoryCard(category: FinanceCategoryModel) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.medium),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("fin_category_card_${category.code}"),
  ) {
    Row(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
        Text(
          text = "${category.nameAr} (${category.code})",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        if (category.description.isNotBlank()) {
          Text(
            text = category.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      RoleBadgePill(category.categoryType.labelAr)
    }
  }
}
