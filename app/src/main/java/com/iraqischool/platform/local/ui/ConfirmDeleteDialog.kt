package com.iraqischool.platform.local.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

enum class DeleteWarningTone {
  STANDARD,
  HIGH_IMPACT,
}

/**
 * Shared confirmation dialog for all irreversible operational deletions (A1).
 *
 * Guarantees:
 * - Built on [SafeAlertDialogFrame] for production M3 [androidx.compose.material3.AlertDialog]
 *   and deadlock-free Robolectric UI testing.
 * - Shows record type and name explicitly alongside an impact-tailored warning.
 * - Blocks dismissal and duplicate taps while [isDeleting] is true.
 * - Stays open on failure and displays [errorMessage] inline via [SafeDialogErrorBanner].
 * - Enforces >= 48.dp touch targets on confirm and cancel buttons.
 */
@Composable
fun ConfirmDeleteDialog(
  title: String,
  recordTypeLabel: String,
  recordName: String,
  warningMessage: String,
  isDeleting: Boolean,
  errorMessage: String?,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  confirmLabel: String = "حذف نهائي",
  deletingLabel: String = "جارٍ الحذف...",
  cancelLabel: String = "إلغاء",
  warningTone: DeleteWarningTone = DeleteWarningTone.STANDARD,
  dialogTestTag: String = "confirm_delete_dialog",
  confirmButtonTestTag: String = "confirm_delete_button",
  cancelButtonTestTag: String = "cancel_delete_button",
  errorTestTag: String = "confirm_delete_error",
) {
  val statusColors = IraqiThemeTokens.statusColors
  val isHighImpact = warningTone == DeleteWarningTone.HIGH_IMPACT
  val warningContainer = if (isHighImpact) statusColors.errorContainer else statusColors.warningContainer
  val warningContent = if (isHighImpact) statusColors.onErrorContainer else statusColors.onWarningContainer
  val warningBorder = if (isHighImpact) statusColors.error else statusColors.warning

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isDeleting) onDismiss() },
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        modifier = Modifier.testTag(dialogTestTag),
      ) {
        Icon(
          imageVector = Icons.Outlined.DeleteForever,
          contentDescription = null,
          tint = statusColors.error,
          modifier = Modifier.size(AppComponentSizes.iconMd),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          shape = RoundedCornerShape(AppRadii.small),
          border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
          ) {
            Text(
              text = recordTypeLabel,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = recordName,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.testTag("${dialogTestTag}_record_name"),
            )
          }
        }

        Surface(
          color = warningContainer,
          shape = RoundedCornerShape(AppRadii.small),
          border = BorderStroke(AppBorderWidth.hairline, warningBorder.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          ) {
            Icon(
              imageVector = Icons.Outlined.WarningAmber,
              contentDescription = null,
              tint = warningContent,
              modifier = Modifier.size(AppComponentSizes.iconSm),
            )
            Text(
              text = warningMessage,
              style = MaterialTheme.typography.bodySmall,
              color = warningContent,
              modifier = Modifier
                .weight(1f)
                .testTag("${dialogTestTag}_warning"),
            )
          }
        }

        SafeDialogErrorBanner(
          message = errorMessage,
          testTag = errorTestTag,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { if (!isDeleting) onConfirm() },
        enabled = !isDeleting,
        colors = ButtonDefaults.buttonColors(
          containerColor = statusColors.error,
          contentColor = MaterialTheme.colorScheme.onError,
        ),
        modifier = Modifier
          .heightIn(min = AppComponentSizes.minTouchTarget)
          .testTag(confirmButtonTestTag),
      ) {
        if (isDeleting) {
          CircularProgressIndicator(
            modifier = Modifier
              .size(16.dp)
              .testTag("${confirmButtonTestTag}_progress"),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onError,
          )
          Spacer(Modifier.width(AppSpacing.xs))
          Text(deletingLabel)
        } else {
          Text(confirmLabel)
        }
      }
    },
    dismissButton = {
      SafeDialogCancelButton(
        isSaving = isDeleting,
        onDismiss = onDismiss,
        label = cancelLabel,
        modifier = Modifier.testTag(cancelButtonTestTag),
      )
    },
  )
}
