package com.iraqischool.platform.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.ui.SafeAlertDialogFrame
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

/**
 * Semantic tone palette shared by status badges, metric accents, and state banners.
 */
enum class StatusTone {
  NEUTRAL,
  INFO,
  SUCCESS,
  WARNING,
  ERROR,
  RESTRICTED,
}

data class StatusTonePalette(
  val container: Color,
  val onContainer: Color,
  val accent: Color,
)

@Composable
@ReadOnlyComposable
fun statusTonePalette(tone: StatusTone): StatusTonePalette {
  val status = IraqiThemeTokens.statusColors
  return when (tone) {
    StatusTone.NEUTRAL -> StatusTonePalette(
      container = MaterialTheme.colorScheme.surfaceContainerHigh,
      onContainer = MaterialTheme.colorScheme.onSurface,
      accent = MaterialTheme.colorScheme.primary,
    )
    StatusTone.INFO -> StatusTonePalette(
      container = status.infoContainer,
      onContainer = status.onInfoContainer,
      accent = status.info,
    )
    StatusTone.SUCCESS -> StatusTonePalette(
      container = status.successContainer,
      onContainer = status.onSuccessContainer,
      accent = status.success,
    )
    StatusTone.WARNING -> StatusTonePalette(
      container = status.warningContainer,
      onContainer = status.onWarningContainer,
      accent = status.warning,
    )
    StatusTone.ERROR -> StatusTonePalette(
      container = status.errorContainer,
      onContainer = status.onErrorContainer,
      accent = status.error,
    )
    StatusTone.RESTRICTED -> StatusTonePalette(
      container = status.restrictedContainer,
      onContainer = status.onRestrictedContainer,
      accent = status.restricted,
    )
  }
}

@Composable
fun StandardScreenHeader(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  trailing: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
  ) {
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    if (trailing != null) {
      trailing()
    }
  }
}

@Composable
fun StandardSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  actionLabel: String? = null,
  onActionClick: (() -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
  ) {
    SectionHeader(
      title = title,
      subtitle = subtitle,
      modifier = Modifier.weight(1f),
    )
    if (!actionLabel.isNullOrBlank() && onActionClick != null) {
      TextButton(
        onClick = onActionClick,
        modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
      ) {
        Text(
          text = actionLabel,
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun StandardInfoCard(
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
  borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
  shape: Shape = MaterialTheme.shapes.large,
  contentPadding: androidx.compose.ui.unit.Dp = AppSpacing.cardPadding,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val clickableModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
  Surface(
    color = containerColor,
    shape = shape,
    border = BorderStroke(AppBorderWidth.hairline, borderColor),
    modifier = modifier
      .fillMaxWidth()
      .then(clickableModifier),
  ) {
    Column(
      modifier = Modifier.padding(contentPadding),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      content = content,
    )
  }
}

@Composable
fun StandardMetricCard(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  supportingText: String? = null,
  accentTone: StatusTone = StatusTone.NEUTRAL,
  emphasize: Boolean = false,
  onClick: (() -> Unit)? = null,
) {
  val palette = statusTonePalette(accentTone)
  val borderColor = if (emphasize) {
    palette.accent.copy(alpha = 0.45f)
  } else {
    MaterialTheme.colorScheme.outlineVariant
  }
  val clickableModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

  Surface(
    color = if (emphasize) palette.container.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(AppBorderWidth.hairline, borderColor),
    modifier = modifier
      .heightIn(min = AppComponentSizes.metricCardMinHeight)
      .then(clickableModifier),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = palette.accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!supportingText.isNullOrBlank()) {
        Text(
          text = supportingText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun StandardActionButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isLoading: Boolean = false,
  leadingIcon: ImageVector? = null,
  loadingLabel: String = "جارٍ التنفيذ…",
) {
  Button(
    onClick = onClick,
    enabled = enabled && !isLoading,
    shape = MaterialTheme.shapes.small,
    modifier = modifier.heightIn(min = AppComponentSizes.buttonMinHeight),
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        modifier = Modifier.size(AppComponentSizes.progressSm),
        strokeWidth = 2.dp,
        color = MaterialTheme.colorScheme.onPrimary,
      )
      Spacer(Modifier.width(AppSpacing.inlineIconGap))
      Text(
        text = loadingLabel,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    } else {
      if (leadingIcon != null) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          modifier = Modifier.size(AppComponentSizes.iconSm),
        )
        Spacer(Modifier.width(AppSpacing.inlineIconGap))
      }
      Text(
        text = label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun StandardOutlinedButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  leadingIcon: ImageVector? = null,
) {
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = MaterialTheme.shapes.small,
    border = BorderStroke(
      AppBorderWidth.hairline,
      if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = modifier.heightIn(min = AppComponentSizes.buttonMinHeight),
  ) {
    if (leadingIcon != null) {
      Icon(
        imageVector = leadingIcon,
        contentDescription = null,
        modifier = Modifier.size(AppComponentSizes.iconSm),
      )
      Spacer(Modifier.width(AppSpacing.inlineIconGap))
    }
    Text(
      text = label,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun StandardInputField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  readOnly: Boolean = false,
  singleLine: Boolean = true,
  minLines: Int = 1,
  maxLines: Int = if (singleLine) 1 else 4,
  isError: Boolean = false,
  supportingText: String? = null,
  placeholder: String? = null,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  trailingIcon: (@Composable () -> Unit)? = null,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    label = { Text(label) },
    placeholder = placeholder?.let { { Text(it) } },
    enabled = enabled,
    readOnly = readOnly,
    singleLine = singleLine,
    minLines = minLines,
    maxLines = maxLines,
    isError = isError,
    supportingText = supportingText?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
    keyboardOptions = keyboardOptions,
    trailingIcon = trailingIcon,
    shape = MaterialTheme.shapes.small,
    modifier = modifier.fillMaxWidth(),
  )
}

/**
 * Canonical ExposedDropdownMenu selector meant to consolidate module-local
 * dropdown helpers across upcoming screens (P1.4–P1.8).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> StandardDropdownField(
  label: String,
  selectedLabel: String,
  items: List<T>,
  itemLabel: (T) -> String,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isError: Boolean = false,
  supportingText: String? = null,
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
      isError = isError,
      supportingText = supportingText?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
      label = { Text(label) },
      shape = MaterialTheme.shapes.small,
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
      modifier = Modifier
        .fillMaxWidth()
        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
    )
    ExposedDropdownMenu(
      expanded = expanded && enabled,
      onDismissRequest = { expanded = false },
    ) {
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
fun StandardStatusBadge(
  label: String,
  tone: StatusTone,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
) {
  val palette = statusTonePalette(tone)
  Surface(
    color = palette.container,
    contentColor = palette.onContainer,
    shape = MaterialTheme.shapes.small,
    border = BorderStroke(AppBorderWidth.hairline, palette.accent.copy(alpha = 0.25f)),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(
        horizontal = AppSpacing.badgeHorizontal,
        vertical = AppSpacing.badgeVertical,
      ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = palette.accent,
          modifier = Modifier.size(AppComponentSizes.iconSm),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = palette.onContainer,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun StandardEmptyState(
  title: String,
  modifier: Modifier = Modifier,
  description: String? = null,
  icon: ImageVector = Icons.Outlined.Inbox,
  actionLabel: String? = null,
  onActionClick: (() -> Unit)? = null,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xxl),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(AppComponentSizes.emptyStateIcon),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
    if (!description.isNullOrBlank()) {
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
    if (!actionLabel.isNullOrBlank() && onActionClick != null) {
      Spacer(Modifier.size(AppSpacing.xs))
      StandardOutlinedButton(label = actionLabel, onClick = onActionClick)
    }
  }
}

@Composable
fun StandardErrorState(
  title: String,
  message: String,
  modifier: Modifier = Modifier,
  retryLabel: String = "إعادة المحاولة",
  onRetry: (() -> Unit)? = null,
) {
  val status = IraqiThemeTokens.statusColors
  Surface(
    color = status.errorContainer,
    contentColor = status.onErrorContainer,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(AppBorderWidth.hairline, status.error.copy(alpha = 0.3f)),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Icon(
        imageVector = Icons.Outlined.ErrorOutline,
        contentDescription = "حالة خطأ",
        tint = status.error,
        modifier = Modifier.size(AppComponentSizes.iconHero),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = status.onErrorContainer,
        textAlign = TextAlign.Center,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = status.onErrorContainer,
        textAlign = TextAlign.Center,
      )
      if (onRetry != null) {
        StandardOutlinedButton(label = retryLabel, onClick = onRetry)
      }
    }
  }
}

@Composable
fun StandardLoadingState(
  message: String = "جارٍ التحميل…",
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .padding(AppSpacing.xxl),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      CircularProgressIndicator(
        modifier = Modifier.size(AppComponentSizes.progressMd),
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

/**
 * Unified confirmation dialog reusing P0.4 [SafeAlertDialogFrame], [SafeDialogSaveButton],
 * [SafeDialogCancelButton], and [SafeDialogErrorBanner]. Optionally requires a documented
 * reason before confirming.
 */
@Composable
fun StandardConfirmDialog(
  title: String,
  description: String,
  confirmLabel: String,
  onDismiss: () -> Unit,
  onConfirm: (reason: String) -> Unit,
  requireReason: Boolean = false,
  reasonLabel: String = "السبب الموثق",
  minReasonLength: Int = 5,
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
  reasonInputTag: String = "standard_confirm_reason_input",
  confirmButtonTag: String = "standard_confirm_button",
) {
  var reason by remember(title) { mutableStateOf("") }
  var localErrorAr by remember(title) { mutableStateOf<String?>(null) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(title, style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (requireReason) {
          StandardInputField(
            value = reason,
            onValueChange = {
              reason = it
              localErrorAr = null
            },
            label = reasonLabel,
            enabled = !isSaving,
            singleLine = false,
            minLines = 2,
            modifier = Modifier.testTag(reasonInputTag),
          )
        }
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = confirmLabel,
        isSaving = isSaving,
        onClick = {
          val trimmed = reason.trim()
          if (requireReason && trimmed.length < minReasonLength) {
            localErrorAr = "يجب إدخال سبب واضح لا يقل عن $minReasonLength أحرف."
          } else {
            localErrorAr = null
            onConfirm(trimmed)
          }
        },
        modifier = Modifier.testTag(confirmButtonTag),
      )
    },
    dismissButton = {
      SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss)
    },
  )
}
