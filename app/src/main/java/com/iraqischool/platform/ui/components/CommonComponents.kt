package com.iraqischool.platform.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.R
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.UserFeedbackBanner
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

/**
 * Optional local-mode disclosure text rendered once by [PlatformTopBar] when non-blank.
 * Defaults to null so legacy cloud screens remain unaffected.
 */
val LocalModeDisclosureText = staticCompositionLocalOf<String?> { null }

/**
 * Calm, compact institutional pill strip for local demo mode disclosure.
 */
@Composable
fun CompactModeDisclosureStrip(
  disclosureText: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(AppRadii.pill),
    modifier = modifier
      .fillMaxWidth()
      .testTag("persistent_demo_disclaimer_banner"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs + 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs + AppSpacing.xxs),
    ) {
      Icon(
        imageVector = AppIcons.info,
        contentDescription = "تنويه نسخة محلية تجريبية",
        tint = MaterialTheme.colorScheme.tertiary,
        modifier = Modifier.size(AppComponentSizes.iconSm),
      )
      Text(
        text = disclosureText,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlatformTopBar(
  title: String,
  onBackClick: (() -> Unit)? = null,
  actions: @Composable () -> Unit = {},
) {
  val disclosureText = LocalModeDisclosureText.current
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.background),
  ) {
    CenterAlignedTopAppBar(
      title = {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      navigationIcon = {
        if (onBackClick != null) {
          IconButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("top_bar_back_button"),
          ) {
            Icon(
              imageVector = AppIcons.back,
              contentDescription = stringResource(R.string.cd_back),
              modifier = Modifier.size(AppComponentSizes.iconLg),
            )
          }
        }
      },
      actions = { actions() },
      colors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.background,
      ),
    )
    if (!disclosureText.isNullOrBlank()) {
      CompactModeDisclosureStrip(
        disclosureText = disclosureText,
        modifier = Modifier.padding(
          start = AppSpacing.screenHorizontal,
          end = AppSpacing.screenHorizontal,
          bottom = AppSpacing.xs,
        ),
      )
    }
  }
}

@Composable
fun FeedbackBannerCard(
  banner: UserFeedbackBanner?,
  onDismiss: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(visible = banner != null, modifier = modifier) {
    if (banner == null) return@AnimatedVisibility
    val status = IraqiThemeTokens.statusColors
    val (bg, fg, icon) = when (banner.tone) {
      FeedbackTone.INFO -> Triple(
        status.infoContainer,
        status.onInfoContainer,
        AppIcons.info,
      )
      FeedbackTone.SUCCESS -> Triple(
        status.successContainer,
        status.onSuccessContainer,
        AppIcons.success,
      )
      FeedbackTone.WARNING -> Triple(
        status.warningContainer,
        status.onWarningContainer,
        AppIcons.warning,
      )
      FeedbackTone.ERROR -> Triple(
        status.errorContainer,
        status.onErrorContainer,
        AppIcons.error,
      )
    }

    Surface(
      color = bg,
      contentColor = fg,
      shape = MaterialTheme.shapes.medium,
      border = BorderStroke(AppBorderWidth.hairline, fg.copy(alpha = 0.22f)),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("feedback_banner_${banner.tone.name.lowercase()}"),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(
            start = AppSpacing.md,
            top = AppSpacing.itemGap,
            bottom = AppSpacing.itemGap,
            end = if (onDismiss != null) AppSpacing.xs else AppSpacing.md,
          ),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = fg,
          modifier = Modifier.size(AppComponentSizes.iconMd),
        )
        Spacer(Modifier.width(AppSpacing.itemGap))
        Text(
          text = banner.message,
          style = MaterialTheme.typography.bodyMedium,
          color = fg,
          modifier = Modifier.weight(1f),
        )
        if (onDismiss != null) {
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("dismiss_banner_button"),
          ) {
            Icon(
              imageVector = AppIcons.close,
              contentDescription = "إغلاق التنبيه",
              tint = fg,
              modifier = Modifier.size(AppComponentSizes.iconMd),
            )
          }
        }
      }
    }
  }
}

@Composable
fun SecurityNoticeCard(
  text: String,
  icon: ImageVector = AppIcons.security,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
  contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = containerColor,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = AppSpacing.xxs).size(AppComponentSizes.iconMd),
      )
      Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = contentColor,
      )
    }
  }
}

@Composable
fun RoleBadgePill(
  label: String,
  containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = containerColor,
    contentColor = contentColor,
    shape = MaterialTheme.shapes.small,
    modifier = modifier,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(
        horizontal = AppSpacing.badgeHorizontal,
        vertical = AppSpacing.badgeVertical,
      ),
    )
  }
}

@Composable
fun SectionHeader(
  title: String,
  subtitle: String? = null,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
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
}
