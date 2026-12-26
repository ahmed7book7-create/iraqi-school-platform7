package com.iraqischool.platform.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.DomainColorPalette
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import com.iraqischool.platform.ui.theme.MotionTokens
import com.iraqischool.platform.ui.theme.TactileTokens

/**
 * Tactile institutional card with an optional solid bottom lip (zero heavy GPU blur shadows).
 *
 * Press feedback runs strictly inside [graphicsLayer] (120ms) so layout bounds never jump or
 * trigger remeasurement. Set [enableTactileDepth] = false for dense data tables, financial
 * ledgers, and audit rows. Automatically flattens when Calm Mode is active.
 */
@Composable
fun TactileCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  enabled: Boolean = true,
  enableTactileDepth: Boolean = true,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
  borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
  lipColor: Color = borderColor,
  cornerRadius: Dp = AppRadii.card,
  lipHeight: Dp = TactileTokens.cardLipHeight,
  contentPadding: Dp = AppSpacing.cardPadding,
  content: @Composable ColumnScope.() -> Unit,
) {
  val experienceMode = IraqiThemeTokens.experienceMode
  val effectiveLip = if (enableTactileDepth && !experienceMode.disableTactileLip) lipHeight else TactileTokens.calmLipHeight
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressProgress by animateFloatAsState(
    targetValue = if (onClick != null && enabled && isPressed && !experienceMode.disableCelebrations) 1f else 0f,
    animationSpec = tween(durationMillis = MotionTokens.pressDurationMs),
    label = "tactile_card_press",
  )
  val density = LocalDensity.current
  val maxPressPx = with(density) { TactileTokens.pressOffsetDp.toPx() }
  val lipPx = with(density) { effectiveLip.toPx() }
  val radiusPx = with(density) { cornerRadius.toPx() }
  val shape = RoundedCornerShape(cornerRadius)

  val pressScale = if (effectiveLip > TactileTokens.calmLipHeight) {
    1f - (1f - TactileTokens.pressScale) * pressProgress
  } else {
    TactileTokens.calmPressScale
  }

  Box(
    modifier = modifier
      .graphicsLayer {
        translationY = if (lipPx > 0f) maxPressPx * pressProgress else 0f
        scaleX = pressScale
        scaleY = pressScale
      }
      .drawBehind {
        if (lipPx > 0f) {
          drawRoundRect(
            color = lipColor,
            topLeft = Offset(0f, lipPx),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
          )
        }
      }
      .semantics {
        if (onClick != null) {
          role = Role.Button
          if (!enabled) disabled()
        }
      },
  ) {
    val surfaceModifier = if (onClick != null) {
      Modifier
        .fillMaxWidth()
        .heightIn(min = AppComponentSizes.minTouchTarget)
        .clip(shape)
        .clickable(
          enabled = enabled,
          interactionSource = interactionSource,
          indication = ripple(),
          onClick = onClick,
        )
        .semantics { role = Role.Button }
    } else {
      Modifier.fillMaxWidth()
    }

    Surface(
      modifier = surfaceModifier,
      shape = shape,
      color = containerColor,
      border = BorderStroke(
        width = if (effectiveLip > TactileTokens.calmLipHeight) AppBorderWidth.cardStroke else AppBorderWidth.hairline,
        color = borderColor,
      ),
    ) {
      Column(
        modifier = Modifier.padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        content = content,
      )
    }
  }
}

/**
 * Primary tactile action button enforcing a 48.dp minimum touch target, [graphicsLayer]-only
 * 120ms press feedback, optional solid bottom lip (removed in Calm Mode), and P0.4-safe
 * [isLoading] locking. Does NOT trigger global haptic feedback on every click.
 */
@Composable
fun TactileActionButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isLoading: Boolean = false,
  leadingIcon: ImageVector? = null,
  containerColor: Color = MaterialTheme.colorScheme.primary,
  contentColor: Color = MaterialTheme.colorScheme.onPrimary,
  lipColor: Color = lerp(containerColor, Color.Black, 0.28f),
) {
  val experienceMode = IraqiThemeTokens.experienceMode
  val isInteractive = enabled && !isLoading
  val effectiveLip = if (!experienceMode.disableTactileLip && isInteractive) {
    TactileTokens.buttonLipHeight
  } else {
    TactileTokens.calmLipHeight
  }
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressProgress by animateFloatAsState(
    targetValue = if (isInteractive && isPressed && !experienceMode.disableCelebrations) 1f else 0f,
    animationSpec = tween(durationMillis = MotionTokens.pressDurationMs),
    label = "tactile_button_press",
  )

  val density = LocalDensity.current
  val lipPx = with(density) { effectiveLip.toPx() }
  val maxPressPx = with(density) { TactileTokens.pressOffsetDp.toPx() }
  val radiusPx = with(density) { AppRadii.button.toPx() }
  val shape = RoundedCornerShape(AppRadii.button)
  val actualContainer = if (isInteractive) containerColor else MaterialTheme.colorScheme.surfaceVariant
  val actualContent = if (isInteractive) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
  val scale = if (effectiveLip > TactileTokens.calmLipHeight) {
    1f - (1f - TactileTokens.buttonPressScale) * pressProgress
  } else {
    TactileTokens.calmPressScale
  }

  Box(
    modifier = modifier
      .heightIn(min = AppComponentSizes.buttonMinHeight)
      .graphicsLayer {
        translationY = if (lipPx > 0f) maxPressPx * pressProgress else 0f
        scaleX = scale
        scaleY = scale
      }
      .drawBehind {
        if (lipPx > 0f) {
          drawRoundRect(
            color = lipColor,
            topLeft = Offset(0f, lipPx),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
          )
        }
      }
      .semantics {
        role = Role.Button
        if (!isInteractive) disabled()
      },
  ) {
    Surface(
      shape = shape,
      color = actualContainer,
      contentColor = actualContent,
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = AppComponentSizes.buttonMinHeight)
        .clip(shape)
        .clickable(
          enabled = isInteractive,
          interactionSource = interactionSource,
          indication = ripple(),
          onClick = onClick,
        )
        .semantics { role = Role.Button },
    ) {
      Row(
        modifier = Modifier
          .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            modifier = Modifier.size(AppComponentSizes.progressSm),
            strokeWidth = AppBorderWidth.selected,
            color = actualContent,
          )
          Spacer(Modifier.width(AppSpacing.sm))
        } else if (leadingIcon != null) {
          Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = actualContent,
            modifier = Modifier.size(AppComponentSizes.iconMd),
          )
          Spacer(Modifier.width(AppSpacing.sm))
        }
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = actualContent,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/**
 * Circular duotone-style icon badge colored with a [DomainColorPalette].
 */
@Composable
fun DomainIconBadge(
  icon: ImageVector,
  domainPalette: DomainColorPalette,
  modifier: Modifier = Modifier,
  contentDescription: String? = null,
  badgeSize: Dp = AppComponentSizes.iconBadgeMd,
  iconSize: Dp = AppComponentSizes.iconLg,
) {
  Box(
    modifier = modifier
      .size(badgeSize)
      .clip(CircleShape)
      .background(domainPalette.softContainer),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = domainPalette.text,
      modifier = Modifier.size(iconSize),
    )
  }
}

/**
 * Distinct domain-colored header for the four P1.1 school domain wings.
 */
@Composable
fun DomainSectionHeader(
  title: String,
  domainPalette: DomainColorPalette,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  icon: ImageVector? = null,
  trailingCountLabel: String? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
  ) {
    // Leading domain color bar (RTL-friendly via Row ordering)
    Box(
      modifier = Modifier
        .width(4.dp)
        .height(if (subtitle.isNullOrBlank()) 24.dp else 36.dp)
        .clip(RoundedCornerShape(AppRadii.pill))
        .background(domainPalette.text),
    )
    if (icon != null) {
      DomainIconBadge(
        icon = icon,
        domainPalette = domainPalette,
        badgeSize = AppComponentSizes.iconBadgeSm,
        iconSize = AppComponentSizes.iconMd,
      )
    }
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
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
    if (!trailingCountLabel.isNullOrBlank()) {
      Surface(
        color = domainPalette.softContainer,
        shape = RoundedCornerShape(AppRadii.pill),
      ) {
        Text(
          text = trailingCountLabel,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = domainPalette.text,
          modifier = Modifier.padding(horizontal = AppSpacing.badgeHorizontal, vertical = AppSpacing.badgeVertical),
          maxLines = 1,
        )
      }
    }
  }
}
