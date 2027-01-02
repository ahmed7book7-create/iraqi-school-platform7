package com.iraqischool.platform.local.ui.finance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.StudentFinancialStatement
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.LocalModeDisclosureText
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppNumericTypography
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

/**
 * Per-student financial statement screen (P-01).
 *
 * Strictly scoped to [SchoolModule.FINANCIAL_MANAGEMENT] VIEW permissions (PRINCIPAL / ACCOUNTANT)
 * and [SchoolTypePolicy] (PRIVATE active ledger; GOVERNMENT displays no new tuition fees and
 * only shows legacy tuition history as read-only when present).
 * Reuses [RecordPaymentDialog], [FinancialInvoiceCard], and [FinancialVoucherCard].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentFinancialStatementScreen(
  state: StudentFinancialStatementUiState,
  onBackClick: () -> Unit,
  viewModel: StudentFinancialStatementViewModel,
) {
  BackHandler(onBack = onBackClick)
  var payingInvoice by remember { mutableStateOf<StudentInvoiceModel?>(null) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }

  val domain = IraqiThemeTokens.domainColors.adminFinance
  val statusColors = IraqiThemeTokens.statusColors
  val disclosure = LocalModeDisclosureText.current

  if (payingInvoice != null && state.canCreatePayment) {
    val inv = payingInvoice!!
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
          invoiceId = inv.id,
          amountIqd = amount,
          paymentMethod = method,
          transactionDateIso = dateIso,
          partyName = party,
          referenceNote = note,
          onSuccess = {
            payingInvoice = null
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
    topBar = {
      PlatformTopBar(
        title = "الكشف المالي للطالب",
        onBackClick = onBackClick,
      )
    },
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = AppComponentSizes.contentMaxWidth)
          .testTag("student_financial_statement_list"),
        contentPadding = PaddingValues(
          start = AppSpacing.screenHorizontal,
          end = AppSpacing.screenHorizontal,
          top = AppSpacing.sm,
          bottom = AppSpacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
      ) {
        item {
          FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner)
        }

        when {
          state.isLoading -> {
            item { StandardLoadingState(message = "جارٍ تحميل الكشف المالي للطالب…") }
          }

          state.deniedMessageAr != null -> {
            item {
              StatementStatusMessageCard(
                title = "تم رفض الوصول",
                message = state.deniedMessageAr,
                isError = true,
                testTag = "student_finance_state_denied",
              )
            }
          }

          state.notFoundMessageAr != null || state.statement == null -> {
            item {
              StatementStatusMessageCard(
                title = "السجل غير متوفر",
                message = state.notFoundMessageAr ?: "تعذّر العثور على الكشف المالي للطالب.",
                isError = false,
                testTag = "student_finance_state_not_found",
              )
            }
          }

          else -> {
            val stmt = state.statement

            item {
              StudentStatementHeaderCard(
                statement = stmt,
                localDisclosure = disclosure,
              )
            }

            if (stmt.isTuitionUnavailableForGovernment) {
              item {
                SecurityNoticeCard(
                  icon = Icons.Outlined.Lock,
                  text = "هذه مدرسة حكومية: نظام الأقساط والفواتير الدراسية الفردية غير مفعّل ولا تُعرض مستحقات أو أقساط أهلية.",
                )
              }
            } else {
              if (stmt.isGovernmentLegacyArchive) {
                item {
                  SecurityNoticeCard(
                    icon = Icons.Outlined.Lock,
                    text = "أرشيف أقساط تاريخي (للقراءة فقط): لا يُسمح بإصدار فواتير أو تسجيل دفعات جديدة في المدارس الحكومية.",
                  )
                }
              }

              item {
                StudentStatementSummaryCard(statement = stmt)
              }

              item {
                DomainSectionHeader(
                  title = if (stmt.isGovernmentLegacyArchive) "الفواتير التاريخية" else "فواتير وأقساط الطالب",
                  subtitle = "تُستبعد الفواتير الملغاة من المجاميع المستحقة وتبقى ظاهرة لأغراض التدقيق.",
                  icon = AppIcons.receipt,
                  domainPalette = domain,
                  trailingCountLabel = "${stmt.invoices.size} فاتورة",
                )
              }

              if (stmt.invoices.isEmpty()) {
                item {
                  GamifiedEmptyState(
                    title = "لا توجد فواتير مسجلة لهذا الطالب",
                    description = "ستظهر هنا فواتير الأقساط الدراسية وحالات سدادها بمجرد إصدارها من شاشة المالية.",
                    icon = AppIcons.receipt,
                    domainPalette = domain,
                  )
                }
              } else {
                items(stmt.invoices, key = { "stmt_inv_${it.id}" }) { inv ->
                  FinancialInvoiceCard(
                    invoice = inv,
                    canPay = state.canCreatePayment,
                    canCancel = false,
                    canArchive = false,
                    showStudentName = false,
                    onPay = {
                      dialogErrorAr = null
                      payingInvoice = inv
                    },
                  )
                }
              }

              item {
                DomainSectionHeader(
                  title = "سندات القبض والدفعات المرتبطة",
                  subtitle = "السندات المعكوسة والقيود العكسية ظاهرة للتوثيق ولا تُضاعَف في إجمالي المدفوع.",
                  icon = Icons.Outlined.ReceiptLong,
                  domainPalette = domain,
                  trailingCountLabel = "${stmt.vouchers.size} سند",
                )
              }

              if (stmt.vouchers.isEmpty()) {
                item {
                  GamifiedEmptyState(
                    title = "لا توجد سندات أو دفعات مرتبطة",
                    description = "سيظهر هنا سجل سندات القبض والحركات العكسية المرتبطة بفواتير الطالب.",
                    icon = Icons.Outlined.ReceiptLong,
                    domainPalette = domain,
                  )
                }
              } else {
                items(stmt.vouchers, key = { "stmt_vch_${it.id}" }) { v ->
                  FinancialVoucherCard(
                    voucher = v,
                    canUpdate = false,
                    canArchive = false,
                  )
                }
              }
            }

            if (stmt.schoolType.name == "PRIVATE") {
              item {
                Surface(
                  color = statusColors.infoContainer.copy(alpha = 0.45f),
                  shape = RoundedCornerShape(AppRadii.medium),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(AppSpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.AccountBalanceWallet,
                      contentDescription = null,
                      tint = statusColors.onInfoContainer,
                      modifier = Modifier.size(AppComponentSizes.iconMd),
                    )
                    Text(
                      text = "يُعرض هذا الكشف بالدينار العراقي الصحيح (د.ع) ضمن البيئة المحلية فقط؛ تُنفَّذ عمليات العكس والتعديل والأرشفة من شاشة الإدارة المالية.",
                      style = MaterialTheme.typography.bodySmall,
                      color = statusColors.onInfoContainer,
                    )
                  }
                }
              }
            }
          }
        }

        item { Spacer(Modifier.height(AppSpacing.sm)) }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudentStatementHeaderCard(
  statement: StudentFinancialStatement,
  localDisclosure: String?,
) {
  val domain = IraqiThemeTokens.domainColors.adminFinance
  val initial = statement.studentName.trim().firstOrNull()?.toString() ?: "ط"

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.domainCard),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("student_finance_header_card"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(domain.softContainer),
        ) {
          Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = domain.text,
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
          Text(
            text = statement.studentName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          if (statement.studentCode.isNotBlank()) {
            Text(
              text = "الرقم المدرسي: ${statement.studentCode}",
              style = AppNumericTypography.dateChip,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        RoleBadgePill(statement.schoolType.labelAr)
        if (!localDisclosure.isNullOrBlank()) {
          RoleBadgePill(
            label = "عرض محلي • بيانات تجريبية",
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudentStatementSummaryCard(statement: StudentFinancialStatement) {
  val statusColors = IraqiThemeTokens.statusColors

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("student_finance_summary_card"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Text(
        text = "ملخص الوضع المالي",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        maxItemsInEachRow = 3,
      ) {
        FinanceAmountMetric(
          label = "إجمالي الرسوم",
          value = IqdMoneyUtils.formatIqd(statement.totalGrossIqd),
          modifier = Modifier
            .weight(1f)
            .testTag("stmt_total_gross"),
        )
        FinanceAmountMetric(
          label = "الخصومات",
          value = IqdMoneyUtils.formatIqd(statement.totalDiscountIqd),
          valueColor = if (statement.totalDiscountIqd > 0L) statusColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier
            .weight(1f)
            .testTag("stmt_total_discount"),
        )
        FinanceAmountMetric(
          label = "صافي المستحقات",
          value = IqdMoneyUtils.formatIqd(statement.totalNetDueIqd),
          modifier = Modifier
            .weight(1f)
            .testTag("stmt_total_net"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        FinanceAmountMetric(
          label = "إجمالي المدفوع",
          value = IqdMoneyUtils.formatIqd(statement.totalPaidIqd),
          valueColor = statusColors.success,
          modifier = Modifier
            .weight(1f)
            .testTag("stmt_total_paid"),
        )
        FinanceAmountMetric(
          label = "المبلغ المتبقي",
          value = IqdMoneyUtils.formatIqd(statement.totalRemainingIqd),
          valueColor = if (statement.totalRemainingIqd > 0L) statusColors.warning else statusColors.success,
          emphasize = true,
          modifier = Modifier
            .weight(1f)
            .testTag("stmt_total_remaining"),
        )
      }

      if (statement.totalPaidIqd > statement.totalNetDueIqd) {
        val excessIqd = statement.totalPaidIqd - statement.totalNetDueIqd
        Text(
          text = "تنبيه: إجمالي المدفوع الفعلي يتجاوز صافي المستحقات بمقدار ${IqdMoneyUtils.formatIqd(excessIqd)} (لا يتوفر نظام رصيد دائن أو استرداد في النسخة الحالية).",
          style = MaterialTheme.typography.bodySmall,
          color = statusColors.warning,
          modifier = Modifier.testTag("stmt_overpaid_notice"),
        )
      }
    }
  }
}

@Composable
private fun StatementStatusMessageCard(
  title: String,
  message: String,
  isError: Boolean,
  testTag: String,
) {
  Surface(
    color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(AppRadii.card),
    modifier = Modifier
      .fillMaxWidth()
      .testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
