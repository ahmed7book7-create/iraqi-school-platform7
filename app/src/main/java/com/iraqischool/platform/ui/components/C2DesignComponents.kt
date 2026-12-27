package com.iraqischool.platform.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

/**
 * Unified RTL-friendly search field (Phase C2).
 * Reserves 48.dp minimum height and pairs [AppIcons.search] with a clear action button.
 */
@Composable
fun StandardSearchField(
  query: String,
  onQueryChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  placeholder: String = "ابحث بالاسم أو المعرّف…",
  enabled: Boolean = true,
  onSearchAction: (() -> Unit)? = null,
  testTagPrefix: String = "standard_search",
) {
  OutlinedTextField(
    value = query,
    onValueChange = onQueryChange,
    enabled = enabled,
    singleLine = true,
    placeholder = {
      Text(
        text = placeholder,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    leadingIcon = {
      Icon(
        imageVector = AppIcons.search,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(AppComponentSizes.iconMd),
      )
    },
    trailingIcon = {
      if (query.isNotEmpty()) {
        IconButton(
          onClick = { onQueryChange("") },
          enabled = enabled,
          modifier = Modifier.testTag("${testTagPrefix}_clear"),
        ) {
          Icon(
            imageVector = AppIcons.close,
            contentDescription = "مسح البحث",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(AppComponentSizes.iconMd),
          )
        }
      }
    },
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = KeyboardActions(
      onSearch = { onSearchAction?.invoke() },
    ),
    shape = RoundedCornerShape(AppRadii.input),
    colors = OutlinedTextFieldDefaults.colors(
      focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
      unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
      focusedBorderColor = MaterialTheme.colorScheme.primary,
      unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = AppComponentSizes.searchFieldMinHeight)
      .testTag("${testTagPrefix}_input"),
  )
}

/**
 * Unified accessible filter/selection chip (Phase C2).
 * Always enforces a >= 48.dp touch target and pairs selection with an explicit check icon
 * so state is never conveyed by color alone.
 */
@Composable
fun StandardFilterChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  leadingIcon: ImageVector? = null,
  countText: String? = null,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    enabled = enabled,
    label = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!countText.isNullOrBlank()) {
          Text(
            text = countText,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) {
              MaterialTheme.colorScheme.onPrimaryContainer
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
          )
        }
      }
    },
    leadingIcon = {
      val icon = if (selected) AppIcons.confirm else leadingIcon
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(AppComponentSizes.iconSm),
        )
      }
    },
    shape = RoundedCornerShape(AppRadii.small),
    colors = FilterChipDefaults.filterChipColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
      labelColor = MaterialTheme.colorScheme.onSurface,
      iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
      selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
      selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
    border = FilterChipDefaults.filterChipBorder(
      enabled = enabled,
      selected = selected,
      borderColor = MaterialTheme.colorScheme.outlineVariant,
      selectedBorderColor = MaterialTheme.colorScheme.primary,
      borderWidth = AppBorderWidth.hairline,
      selectedBorderWidth = AppBorderWidth.hairline,
    ),
    modifier = modifier.heightIn(min = AppComponentSizes.chipMinHeight),
  )
}

/**
 * Unified modal bottom sheet shell (Phase C2) with centered drag handle, clear RTL header,
 * optional close button (48.dp touch target), and safe navigation bar inset handling.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandardBottomSheetFrame(
  title: String,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  content: @Composable ColumnScope.() -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismissRequest,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    contentColor = MaterialTheme.colorScheme.onSurface,
    scrimColor = MaterialTheme.colorScheme.scrim,
    shape = RoundedCornerShape(
      topStart = AppRadii.extraLarge,
      topEnd = AppRadii.extraLarge,
    ),
    dragHandle = {
      Box(
        modifier = Modifier
          .padding(top = AppSpacing.md, bottom = AppSpacing.sm)
          .width(AppComponentSizes.sheetDragHandleWidth)
          .height(AppComponentSizes.sheetDragHandleHeight)
          .clip(RoundedCornerShape(AppRadii.pill))
          .background(MaterialTheme.colorScheme.outlineVariant),
      )
    },
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = AppComponentSizes.contentMaxWidth)
        .navigationBarsPadding()
        .padding(horizontal = AppSpacing.screenHorizontal)
        .padding(bottom = AppSpacing.xl),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!subtitle.isNullOrBlank()) {
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton(
          onClick = onDismissRequest,
          modifier = Modifier.testTag("bottom_sheet_close_button"),
        ) {
          Icon(
            imageVector = AppIcons.close,
            contentDescription = "إغلاق النافذة",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(AppComponentSizes.iconLg),
          )
        }
      }
      content()
    }
  }
}

/**
 * Compact inline success feedback card (Phase C2) combining semantic icon, status text,
 * and optional dismiss action so success is never conveyed by color alone.
 */
@Composable
fun StandardSuccessFeedback(
  message: String,
  visible: Boolean = true,
  onDismiss: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(visible = visible && message.isNotBlank(), modifier = modifier) {
    val status = IraqiThemeTokens.statusColors
    Surface(
      color = status.successContainer,
      contentColor = status.onSuccessContainer,
      shape = RoundedCornerShape(AppRadii.medium),
      border = BorderStroke(AppBorderWidth.hairline, status.success.copy(alpha = 0.35f)),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("standard_success_feedback"),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(
            start = AppSpacing.md,
            top = AppSpacing.sm,
            bottom = AppSpacing.sm,
            end = if (onDismiss != null) AppSpacing.xs else AppSpacing.md,
          ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Icon(
          imageVector = AppIcons.success,
          contentDescription = "تم بنجاح",
          tint = status.success,
          modifier = Modifier.size(AppComponentSizes.iconMd),
        )
        Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = status.onSuccessContainer,
          modifier = Modifier.weight(1f),
        )
        if (onDismiss != null) {
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("standard_success_dismiss"),
          ) {
            Icon(
              imageVector = AppIcons.close,
              contentDescription = "إغلاق الرسالة",
              tint = status.onSuccessContainer,
              modifier = Modifier.size(AppComponentSizes.iconMd),
            )
          }
        }
      }
    }
  }
}

/**
 * Reusable M3 bottom navigation destination helper (Phase C2) enforcing consistent
 * indicator colors, Outlined icon sizing, and single-line Arabic labels.
 */
@Composable
fun RowScope.StandardNavigationBarItem(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  contentDescription: String = label,
) {
  NavigationBarItem(
    selected = selected,
    onClick = onClick,
    icon = {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        modifier = Modifier.size(AppComponentSizes.iconLg),
      )
    },
    label = {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    colors = NavigationBarItemDefaults.colors(
      selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
      selectedTextColor = MaterialTheme.colorScheme.onSurface,
      indicatorColor = MaterialTheme.colorScheme.primaryContainer,
      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ),
    modifier = modifier.heightIn(min = AppComponentSizes.minTouchTarget),
  )
}

/**
 * Quiet, clickable list row for Overflow menus and settings panels (Phase C2).
 * Uses [AppIcons.nextPeriod] as the RTL-aware end chevron.
 */
@Composable
fun StandardNavigationRow(
  title: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  leadingIcon: ImageVector? = null,
  trailingBadge: String? = null,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.medium),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = AppComponentSizes.cardMinHeight)
      .clip(RoundedCornerShape(AppRadii.medium))
      .clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      if (leadingIcon != null) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(AppComponentSizes.iconLg),
        )
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (!trailingBadge.isNullOrBlank()) {
        StandardStatusBadge(label = trailingBadge, tone = StatusTone.NEUTRAL)
      }
      Icon(
        imageVector = AppIcons.nextPeriod,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(AppComponentSizes.iconMd),
      )
    }
  }
}
