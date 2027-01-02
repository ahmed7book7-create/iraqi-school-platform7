package com.iraqischool.platform.local.ui.finance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.ui.components.StandardStatusBadge
import com.iraqischool.platform.ui.components.StatusTone
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppNumericTypography
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

internal fun invoiceStatusTone(status: InvoiceStatus): StatusTone = when (status) {
  InvoiceStatus.PAID -> StatusTone.SUCCESS
  InvoiceStatus.PARTIALLY_PAID -> StatusTone.WARNING
  InvoiceStatus.UNPAID -> StatusTone.INFO
  InvoiceStatus.WAIVED -> StatusTone.NEUTRAL
  InvoiceStatus.CANCELLED -> StatusTone.ERROR
}

internal fun voucherStatusTone(voucher: FinancialVoucherModel): StatusTone = when {
  voucher.status == VoucherStatus.REVERSED -> StatusTone.NEUTRAL
  voucher.voucherType == VoucherType.REVERSAL -> StatusTone.ERROR
  voucher.voucherType == VoucherType.RECEIPT -> StatusTone.SUCCESS
  else -> StatusTone.WARNING
}

@Composable
internal fun FinanceAmountMetric(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  valueColor: Color = MaterialTheme.colorScheme.onSurface,
  emphasize: Boolean = false,
) {
  Surface(
    color = if (emphasize) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
      MaterialTheme.colorScheme.surfaceContainerLow
    },
    shape = RoundedCornerShape(AppRadii.small),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs + AppSpacing.xxs),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (emphasize) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = AppNumericTypography.tableCell,
        fontWeight = if (emphasize) FontWeight.Bold else FontWeight.SemiBold,
        color = if (emphasize) MaterialTheme.colorScheme.onPrimaryContainer else valueColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * Shared polished invoice card reused by [FinancialScreen] and [StudentFinancialStatementScreen].
 * Clearly separates gross, discount, net, paid, and remaining amounts using tabular numerals.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FinancialInvoiceCard(
  invoice: StudentInvoiceModel,
  canPay: Boolean,
  canCancel: Boolean,
  canArchive: Boolean,
  onPay: () -> Unit,
  onCancel: (() -> Unit)? = null,
  onToggleArchive: (() -> Unit)? = null,
  onOpenStudentStatement: (() -> Unit)? = null,
  showStudentName: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val statusColors = IraqiThemeTokens.statusColors
  val isCancelled = invoice.status == InvoiceStatus.CANCELLED

  Surface(
    color = if (isCancelled) {
      MaterialTheme.colorScheme.surfaceContainerLow
    } else {
      MaterialTheme.colorScheme.surfaceContainerLowest
    },
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(
      AppBorderWidth.hairline,
      if (isCancelled) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("fin_invoice_card_${invoice.id}"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Text(
          text = invoice.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        StandardStatusBadge(
          label = if (invoice.isArchived) "${invoice.status.labelAr} • مؤرشف" else invoice.status.labelAr,
          tone = invoiceStatusTone(invoice.status),
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Text(
          text = invoice.invoiceNumber,
          style = AppNumericTypography.dateChip,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (showStudentName) {
          Text(
            text = "• ${invoice.studentName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = "• الاستحقاق: ${invoice.dueDateIso}",
          style = AppNumericTypography.dateChip,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        maxItemsInEachRow = 3,
      ) {
        FinanceAmountMetric(
          label = "الإجمالي",
          value = IqdMoneyUtils.formatIqd(invoice.grossAmountIqd),
          modifier = Modifier.weight(1f),
        )
        FinanceAmountMetric(
          label = "الخصم",
          value = IqdMoneyUtils.formatIqd(invoice.discountIqd),
          valueColor = if (invoice.discountIqd > 0L) statusColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        FinanceAmountMetric(
          label = "الصافي",
          value = IqdMoneyUtils.formatIqd(invoice.netAmountIqd),
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        FinanceAmountMetric(
          label = "المدفوع",
          value = IqdMoneyUtils.formatIqd(invoice.paidIqd),
          valueColor = statusColors.success,
          modifier = Modifier.weight(1f),
        )
        FinanceAmountMetric(
          label = if (isCancelled) "المتبقي (ملغاة)" else "المتبقي",
          value = IqdMoneyUtils.formatIqd(if (isCancelled) 0L else invoice.remainingIqd),
          valueColor = if (invoice.remainingIqd > 0L && !isCancelled) statusColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
          emphasize = invoice.remainingIqd > 0L && !isCancelled,
          modifier = Modifier.weight(1f),
        )
      }

      if (!isCancelled && invoice.paidIqd > invoice.netAmountIqd) {
        val excessIqd = invoice.paidIqd - invoice.netAmountIqd
        Text(
          text = "تنبيه: المدفوع الفعلي يتجاوز صافي الفاتورة بمقدار ${IqdMoneyUtils.formatIqd(excessIqd)} (لا يتوفر نظام رصيد دائن أو استرداد في النسخة الحالية).",
          style = MaterialTheme.typography.bodySmall,
          color = statusColors.warning,
          modifier = Modifier.testTag("fin_invoice_overpaid_notice_${invoice.id}"),
        )
      }

      invoice.cancelReasonAr?.let {
        Text(
          text = "سبب الإلغاء: $it",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      val hasPay = canPay && invoice.remainingIqd > 0L && !isCancelled
      val hasStatement = onOpenStudentStatement != null
      val hasCancel = canCancel && onCancel != null && invoice.paidIqd == 0L && !isCancelled
      val hasArchive = canArchive && onToggleArchive != null &&
        (invoice.isArchived || invoice.status in setOf(InvoiceStatus.PAID, InvoiceStatus.WAIVED, InvoiceStatus.CANCELLED))

      if (hasPay || hasStatement || hasCancel || hasArchive) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          if (hasPay) {
            Button(
              onClick = onPay,
              shape = RoundedCornerShape(AppRadii.button),
              modifier = Modifier
                .heightIn(min = AppComponentSizes.buttonMinHeight)
                .testTag("fin_invoice_pay_${invoice.id}"),
            ) {
              Text("تسجيل دفعة", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          if (hasStatement) {
            OutlinedButton(
              onClick = onOpenStudentStatement!!,
              shape = RoundedCornerShape(AppRadii.button),
              modifier = Modifier
                .heightIn(min = AppComponentSizes.buttonMinHeight)
                .testTag("fin_invoice_statement_${invoice.id}"),
            ) {
              Icon(
                imageVector = Icons.Outlined.AccountBalanceWallet,
                contentDescription = null,
                modifier = Modifier.size(AppComponentSizes.iconSm),
              )
              Spacer(Modifier.width(AppSpacing.xs))
              Text("كشف الطالب", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          if (hasCancel) {
            TextButton(
              onClick = onCancel!!,
              modifier = Modifier
                .heightIn(min = AppComponentSizes.buttonMinHeight)
                .testTag("fin_invoice_cancel_${invoice.id}"),
            ) {
              Text("إلغاء الفاتورة", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          if (hasArchive) {
            IconButton(
              onClick = onToggleArchive!!,
              modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
            ) {
              Icon(
                imageVector = Icons.Outlined.Archive,
                contentDescription = if (invoice.isArchived) "استعادة" else "أرشفة",
                modifier = Modifier.size(AppComponentSizes.iconMd),
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Shared polished voucher card reused by [FinancialScreen] and [StudentFinancialStatementScreen].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FinancialVoucherCard(
  voucher: FinancialVoucherModel,
  canUpdate: Boolean,
  canArchive: Boolean,
  onReverse: (() -> Unit)? = null,
  onToggleArchive: (() -> Unit)? = null,
  onOpenStudentStatement: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val statusColors = IraqiThemeTokens.statusColors
  val isReversed = voucher.status == VoucherStatus.REVERSED
  val amountColor = when {
    isReversed -> MaterialTheme.colorScheme.onSurfaceVariant
    voucher.voucherType == VoucherType.RECEIPT -> statusColors.success
    voucher.voucherType == VoucherType.REVERSAL -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.primary
  }

  Surface(
    color = if (isReversed) {
      MaterialTheme.colorScheme.surfaceContainerLow
    } else {
      MaterialTheme.colorScheme.surfaceContainerLowest
    },
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .fillMaxWidth()
      .testTag("fin_voucher_card_${voucher.id}"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs + AppSpacing.xxs),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
          Text(
            text = voucher.voucherType.labelAr,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = voucher.voucherNumber,
            style = AppNumericTypography.dateChip,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        StandardStatusBadge(
          label = if (voucher.isArchived) "${voucher.status.labelAr} • مؤرشف" else voucher.status.labelAr,
          tone = voucherStatusTone(voucher),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = IqdMoneyUtils.formatIqd(voucher.amountIqd),
          style = AppNumericTypography.kpiMedium,
          fontWeight = FontWeight.Bold,
          color = amountColor,
        )
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(AppRadii.small),
        ) {
          Text(
            text = voucher.transactionDateIso,
            style = AppNumericTypography.dateChip,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
          )
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Text(
          text = voucher.categoryNameAr,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "• ${voucher.partyName}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "• ${voucher.paymentMethod.labelAr}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        voucher.invoiceNumber?.let { invNum ->
          Text(
            text = "• فاتورة: $invNum",
            style = AppNumericTypography.dateChip,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (voucher.referenceNote.isNotBlank()) {
        Text(
          text = voucher.referenceNote,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      voucher.reversalReasonAr?.let {
        Text(
          text = "سبب القيد العكسي: $it",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      val hasReverse = canUpdate && onReverse != null &&
        voucher.voucherType != VoucherType.REVERSAL &&
        voucher.status == VoucherStatus.POSTED
      val hasStatement = onOpenStudentStatement != null
      val hasArchive = canArchive && onToggleArchive != null

      if (hasReverse || hasStatement || hasArchive) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          if (hasReverse) {
            OutlinedButton(
              onClick = onReverse!!,
              shape = RoundedCornerShape(AppRadii.button),
              modifier = Modifier.heightIn(min = AppComponentSizes.buttonMinHeight),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.Undo,
                contentDescription = null,
                modifier = Modifier.size(AppComponentSizes.iconSm),
              )
              Spacer(Modifier.width(AppSpacing.xs))
              Text("عكس موثق", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          if (hasStatement) {
            TextButton(
              onClick = onOpenStudentStatement!!,
              modifier = Modifier
                .heightIn(min = AppComponentSizes.buttonMinHeight)
                .testTag("fin_voucher_statement_${voucher.id}"),
            ) {
              Text("كشف الطالب", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          if (hasArchive) {
            IconButton(
              onClick = onToggleArchive!!,
              modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
            ) {
              Icon(
                imageVector = Icons.Outlined.Archive,
                contentDescription = if (voucher.isArchived) "استعادة" else "أرشفة",
                modifier = Modifier.size(AppComponentSizes.iconMd),
              )
            }
          }
        }
      }
    }
  }
}
