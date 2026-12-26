package com.iraqischool.platform.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure Jetpack Compose Canvas circular progress ring.
 *
 * Truthfulness invariant: when [denominator] is null or <= 0, no percentage is invented —
 * the ring stays neutral and renders `"—"` so unavailable data is never disguised as `0%`.
 */
@Composable
fun ProgressRing(
  numerator: Double?,
  denominator: Double?,
  modifier: Modifier = Modifier,
  size: Dp = AppComponentSizes.progressRingMd,
  strokeWidth: Dp = 8.dp,
  activeColor: Color = MaterialTheme.colorScheme.primary,
  trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
  centerLabelOverride: String? = null,
  accessibilityLabel: String? = null,
) {
  val hasValidDenominator = numerator != null && denominator != null && denominator > 0.0
  val targetFraction = if (hasValidDenominator) {
    (numerator / denominator).toFloat().coerceIn(0f, 1f)
  } else {
    0f
  }
  val experienceMode = IraqiThemeTokens.experienceMode
  val animatedFraction by animateFloatAsState(
    targetValue = targetFraction,
    animationSpec = tween(
      durationMillis = if (experienceMode.disableCelebrations) 0 else MotionTokens.ringDurationMs,
    ),
    label = "progress_ring_fraction",
  )

  val displayText = centerLabelOverride ?: if (hasValidDenominator) {
    "${(targetFraction * 100f).roundToInt()}%"
  } else {
    "—"
  }
  val semanticText = accessibilityLabel ?: if (hasValidDenominator) {
    "نسبة الإنجاز $displayText"
  } else {
    "النسبة غير متاحة"
  }

  Box(
    modifier = modifier
      .size(size)
      .semantics { contentDescription = semanticText },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val strokePx = strokeWidth.toPx()
      val inset = strokePx / 2f
      val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
      val topLeft = Offset(inset, inset)

      drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )
      if (hasValidDenominator && animatedFraction > 0f) {
        drawArc(
          color = activeColor,
          startAngle = -90f,
          sweepAngle = 360f * animatedFraction,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
      }
    }
    Text(
      text = displayText,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      color = if (hasValidDenominator) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Clip,
      modifier = Modifier.testTag("progress_ring_label"),
    )
  }
}

enum class JourneyStepStatus {
  COMPLETED,
  CURRENT,
  PENDING,
  BLOCKED,
}

@Immutable
data class JourneyStep(
  val id: String,
  val label: String,
  val status: JourneyStepStatus,
)

/**
 * Horizontal RTL-friendly workflow stepper backed by real database workflow states
 * (e.g., exam lifecycle: DRAFT -> UNDER_REVIEW -> APPROVED_LOCKED).
 */
@Composable
fun JourneyStepper(
  steps: List<JourneyStep>,
  modifier: Modifier = Modifier,
  activeColor: Color = MaterialTheme.colorScheme.primary,
) {
  if (steps.isEmpty()) return
  val statusColors = IraqiThemeTokens.statusColors

  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = AppSpacing.xs),
    verticalAlignment = Alignment.Top,
  ) {
    steps.forEachIndexed { index, step ->
      val nodeColor = when (step.status) {
        JourneyStepStatus.COMPLETED -> statusColors.success
        JourneyStepStatus.CURRENT -> activeColor
        JourneyStepStatus.BLOCKED -> statusColors.error
        JourneyStepStatus.PENDING -> MaterialTheme.colorScheme.outlineVariant
      }
      val nodeContentColor = when (step.status) {
        JourneyStepStatus.COMPLETED -> statusColors.onSuccess
        JourneyStepStatus.CURRENT -> MaterialTheme.colorScheme.onPrimary
        JourneyStepStatus.BLOCKED -> statusColors.onError
        JourneyStepStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
      }
      val stateLabel = when (step.status) {
        JourneyStepStatus.COMPLETED -> "مكتمل"
        JourneyStepStatus.CURRENT -> "حالي"
        JourneyStepStatus.BLOCKED -> "متوقف"
        JourneyStepStatus.PENDING -> "قادم"
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .semantics { contentDescription = "${step.label}: $stateLabel" }
          .testTag("journey_step_${step.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Connector before node (in RTL this draws on the right/start side)
          Box(
            modifier = Modifier
              .weight(1f)
              .height(3.dp)
              .background(
                when {
                  index == 0 -> Color.Transparent
                  steps[index - 1].status == JourneyStepStatus.COMPLETED -> statusColors.success
                  else -> MaterialTheme.colorScheme.outlineVariant
                },
              ),
          )
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(nodeColor),
            contentAlignment = Alignment.Center,
          ) {
            when (step.status) {
              JourneyStepStatus.COMPLETED -> Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = nodeContentColor,
                modifier = Modifier.size(AppComponentSizes.iconSm),
              )
              JourneyStepStatus.BLOCKED -> Icon(
                imageVector = Icons.Outlined.Block,
                contentDescription = null,
                tint = nodeContentColor,
                modifier = Modifier.size(AppComponentSizes.iconSm),
              )
              JourneyStepStatus.CURRENT -> Box(
                modifier = Modifier
                  .size(10.dp)
                  .clip(CircleShape)
                  .background(nodeContentColor),
              )
              JourneyStepStatus.PENDING -> Text(
                text = String.format(Locale.US, "%d", index + 1),
                style = MaterialTheme.typography.labelSmall,
                color = nodeContentColor,
              )
            }
          }
          // Connector after node
          Box(
            modifier = Modifier
              .weight(1f)
              .height(3.dp)
              .background(
                when {
                  index == steps.lastIndex -> Color.Transparent
                  step.status == JourneyStepStatus.COMPLETED -> statusColors.success
                  else -> MaterialTheme.colorScheme.outlineVariant
                },
              ),
          )
        }
        Text(
          text = step.label,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = if (step.status == JourneyStepStatus.CURRENT) FontWeight.SemiBold else FontWeight.Normal,
          color = if (step.status == JourneyStepStatus.PENDING) {
            MaterialTheme.colorScheme.onSurfaceVariant
          } else {
            MaterialTheme.colorScheme.onSurface
          },
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

enum class InstitutionalSealTone {
  GOLD,
  EMERALD,
  INFO,
}

/**
 * Dignified institutional seal rendered using pure Jetpack Compose [Canvas] geometry (0 KB assets).
 *
 * Honesty invariant: renders NOTHING when [isEligible] is false so unproven or unearned seals
 * are never displayed. Respects Calm Mode by removing the outer lip and keeping colors muted.
 */
@Composable
fun InstitutionalSealBadge(
  title: String,
  evidenceSummary: String,
  isEligible: Boolean,
  modifier: Modifier = Modifier,
  tone: InstitutionalSealTone = InstitutionalSealTone.EMERALD,
  icon: ImageVector = Icons.Outlined.Verified,
) {
  if (!isEligible) return

  val statusColors = IraqiThemeTokens.statusColors
  val experienceMode = IraqiThemeTokens.experienceMode
  val (accent, container, onContainer) = when (tone) {
    InstitutionalSealTone.GOLD -> Triple(
      MaterialTheme.colorScheme.tertiary,
      MaterialTheme.colorScheme.tertiaryContainer,
      MaterialTheme.colorScheme.onTertiaryContainer,
    )
    InstitutionalSealTone.EMERALD -> Triple(
      statusColors.success,
      statusColors.successContainer,
      statusColors.onSuccessContainer,
    )
    InstitutionalSealTone.INFO -> Triple(
      statusColors.info,
      statusColors.infoContainer,
      statusColors.onInfoContainer,
    )
  }

  Surface(
    shape = RoundedCornerShape(AppRadii.card),
    color = container,
    border = BorderStroke(
      width = if (experienceMode.calmMode) AppBorderWidth.hairline else AppBorderWidth.cardStroke,
      color = accent.copy(alpha = 0.45f),
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("institutional_seal_badge"),
  ) {
    Row(
      modifier = Modifier.padding(AppSpacing.md),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      Box(
        modifier = Modifier.size(AppComponentSizes.iconBadgeMd),
        contentAlignment = Alignment.Center,
      ) {
        // Geometric hexagonal shield outline drawn purely on Canvas (zero external assets).
        Canvas(modifier = Modifier.matchParentSize()) {
          val w = size.width
          val h = size.height
          val path = Path().apply {
            moveTo(w * 0.5f, h * 0.04f)
            lineTo(w * 0.92f, h * 0.24f)
            lineTo(w * 0.92f, h * 0.62f)
            lineTo(w * 0.5f, h * 0.96f)
            lineTo(w * 0.08f, h * 0.62f)
            lineTo(w * 0.08f, h * 0.24f)
            close()
          }
          drawPath(path = path, color = accent.copy(alpha = 0.16f))
          drawPath(path = path, color = accent, style = Stroke(width = 2.dp.toPx()))
        }
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(AppComponentSizes.iconMd),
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
          color = onContainer,
        )
        Text(
          text = evidenceSummary,
          style = MaterialTheme.typography.bodySmall,
          color = onContainer.copy(alpha = 0.9f),
        )
      }
    }
  }
}

/**
 * Friendly yet institutional empty state featuring a lightweight geometric ring motif and an
 * optional primary [TactileActionButton] action.
 */
@Composable
fun GamifiedEmptyState(
  title: String,
  description: String,
  modifier: Modifier = Modifier,
  icon: ImageVector = Icons.Outlined.Inbox,
  domainPalette: DomainColorPalette? = null,
  actionLabel: String? = null,
  onActionClick: (() -> Unit)? = null,
) {
  val accentColor = domainPalette?.text ?: MaterialTheme.colorScheme.primary
  val containerColor = domainPalette?.softContainer ?: MaterialTheme.colorScheme.primaryContainer

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.large),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .fillMaxWidth()
      .testTag("gamified_empty_state"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xxl),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Box(
        modifier = Modifier.size(80.dp),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.matchParentSize()) {
          drawCircle(
            color = containerColor,
            radius = size.minDimension * 0.48f,
          )
          drawCircle(
            color = accentColor.copy(alpha = 0.25f),
            radius = size.minDimension * 0.48f,
            style = Stroke(width = 2.dp.toPx()),
          )
        }
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(AppComponentSizes.emptyStateIcon),
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (!actionLabel.isNullOrBlank() && onActionClick != null) {
        Spacer(Modifier.height(AppSpacing.xs))
        TactileActionButton(
          label = actionLabel,
          onClick = onActionClick,
          containerColor = if (domainPalette != null) domainPalette.text else MaterialTheme.colorScheme.primary,
          contentColor = if (domainPalette != null) domainPalette.onFilled else MaterialTheme.colorScheme.onPrimary,
          lipColor = if (domainPalette != null) domainPalette.lip else MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("gamified_empty_state_action"),
        )
      }
    }
  }
}
