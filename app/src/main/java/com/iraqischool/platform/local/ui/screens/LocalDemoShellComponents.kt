package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.LocalAuditEntry
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.ui.audit.AuditDisplayMapper
import com.iraqischool.platform.local.ui.audit.AuditEntryDisplay
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.CompactModeDisclosureStrip
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppColors
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Always-visible, non-dismissible compact institutional badge for local demo mode.
 */
@Composable
fun PersistentDemoDisclaimerBanner(
  disclaimerText: String,
  modifier: Modifier = Modifier,
) {
  CompactModeDisclosureStrip(
    disclosureText = disclaimerText,
    modifier = modifier,
  )
}

private fun heroGradientStops(
  role: SchoolRole,
  isDarkTheme: Boolean,
  calmMode: Boolean,
  primaryFallback: Color,
): Pair<Color, Color> {
  if (calmMode) return primaryFallback to primaryFallback
  return when (role) {
    SchoolRole.TEACHER -> if (isDarkTheme) {
      AppColors.heroTeacherStartDark to AppColors.heroTeacherEndDark
    } else {
      AppColors.heroTeacherStartLight to AppColors.heroTeacherEndLight
    }
    SchoolRole.ACCOUNTANT -> if (isDarkTheme) {
      AppColors.heroAccountantStartDark to AppColors.heroAccountantEndDark
    } else {
      AppColors.heroAccountantStartLight to AppColors.heroAccountantEndLight
    }
    SchoolRole.TECH_ADMIN -> if (isDarkTheme) {
      AppColors.heroPrincipalEndDark to AppColors.heroAccountantStartDark
    } else {
      AppColors.heroAccountantEndLight to AppColors.heroAccountantStartLight
    }
    SchoolRole.PRINCIPAL,
    SchoolRole.VICE_PRINCIPAL,
    SchoolRole.ADMIN_STAFF,
    -> if (isDarkTheme) {
      AppColors.heroPrincipalStartDark to AppColors.heroPrincipalEndDark
    } else {
      AppColors.heroPrincipalStartLight to AppColors.heroPrincipalEndLight
    }
  }
}

@Composable
fun LocalSchoolHeaderCard(
  school: LocalSchoolInfo,
  activeRole: SchoolRole,
  activeProfile: LocalRoleProfile?,
  currentYearLabel: String?,
  modifier: Modifier = Modifier,
  workspaceSubtitle: String? = null,
  onRoleBadgeClick: (() -> Unit)? = null,
  trailing: (@Composable () -> Unit)? = null,
) {
  val experienceMode = IraqiThemeTokens.experienceMode
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val (startColor, endColor) = heroGradientStops(
    role = activeRole,
    isDarkTheme = isDark,
    calmMode = experienceMode.calmMode,
    primaryFallback = MaterialTheme.colorScheme.primary,
  )
  val onHeroColor = if (experienceMode.calmMode) MaterialTheme.colorScheme.onPrimary else Color.White
  val heroShape = RoundedCornerShape(AppRadii.hero)
  val roleBadgeBg = if (experienceMode.calmMode) {
    onHeroColor.copy(alpha = 0.18f)
  } else {
    Color.White.copy(alpha = 0.20f)
  }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .clip(heroShape)
      .background(
        brush = Brush.linearGradient(
          colors = listOf(startColor, endColor),
        ),
      )
      .testTag("local_school_header_card"),
  ) {
    // Pure Canvas subtle Mesopotamian geometric linework (0 KB assets, disabled in Calm Mode).
    if (!experienceMode.calmMode) {
      Canvas(modifier = Modifier.matchParentSize()) {
        val strokeColor = Color.White.copy(alpha = 0.08f)
        val stroke = Stroke(width = 1.5.dp.toPx())
        val cx = size.width * 0.14f
        val cy = size.height * 0.50f
        listOf(54.dp.toPx(), 84.dp.toPx(), 116.dp.toPx()).forEach { r ->
          val diamond = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r, cy)
            lineTo(cx, cy + r)
            lineTo(cx - r, cy)
            close()
          }
          drawPath(diamond, color = strokeColor, style = stroke)
        }
        drawCircle(
          color = Color.White.copy(alpha = 0.06f),
          radius = 72.dp.toPx(),
          center = Offset(size.width * 0.92f, size.height * 0.12f),
        )
        drawLine(
          color = AppColors.goldDecorativeFill.copy(alpha = 0.55f),
          start = Offset(0f, size.height - 2.dp.toPx()),
          end = Offset(size.width, size.height - 2.dp.toPx()),
          strokeWidth = 3.dp.toPx(),
        )
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.lg),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          if (onRoleBadgeClick != null) {
            Surface(
              onClick = onRoleBadgeClick,
              color = roleBadgeBg,
              contentColor = onHeroColor,
              shape = RoundedCornerShape(AppRadii.pill),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("hero_role_switcher_chip"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = AppSpacing.badgeHorizontal, vertical = AppSpacing.badgeVertical),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
              ) {
                Text(
                  text = "${activeRole.arabicLabel()} (عرض)",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = onHeroColor,
                  maxLines = 1,
                )
                Icon(
                  imageVector = Icons.Outlined.SwapHoriz,
                  contentDescription = "تبديل الدور التجريبي المحلي",
                  tint = onHeroColor,
                  modifier = Modifier.size(AppComponentSizes.iconSm),
                )
              }
            }
          } else {
            RoleBadgePill(
              label = activeRole.arabicLabel(),
              containerColor = roleBadgeBg,
              contentColor = onHeroColor,
            )
          }
          RoleBadgePill(
            label = school.schoolType.labelAr,
            containerColor = AppColors.goldDecorativeFill.copy(alpha = if (experienceMode.calmMode) 0.22f else 0.24f),
            contentColor = onHeroColor,
          )
          if (!currentYearLabel.isNullOrBlank()) {
            RoleBadgePill(
              label = "العام: $currentYearLabel",
              containerColor = onHeroColor.copy(alpha = 0.14f),
              contentColor = onHeroColor,
            )
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          Surface(
            color = onHeroColor.copy(alpha = 0.16f),
            shape = RoundedCornerShape(AppRadii.medium),
            modifier = Modifier.size(AppComponentSizes.iconBadgeMd),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Outlined.School,
                contentDescription = null,
                tint = onHeroColor,
                modifier = Modifier.size(AppComponentSizes.iconLg),
              )
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = school.name,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = onHeroColor,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${school.governorate} • ${school.district} • الرمز: ${school.code}",
              style = MaterialTheme.typography.bodySmall,
              color = onHeroColor.copy(alpha = 0.88f),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Text(
          text = workspaceSubtitle ?: "المستخدم النشط: ${activeProfile?.displayName ?: activeRole.arabicLabel()}",
          style = MaterialTheme.typography.labelMedium,
          color = onHeroColor.copy(alpha = 0.92f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (trailing != null) {
        trailing()
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalRoleSwitcherGrid(
  profiles: List<LocalRoleProfile>,
  activeRole: SchoolRole,
  enabled: Boolean,
  onSelectRole: (SchoolRole) -> Unit,
  modifier: Modifier = Modifier,
  activeProfileId: String? = null,
  onSelectProfile: ((String) -> Unit)? = null,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      maxItemsInEachRow = 2,
    ) {
      SchoolRole.entries.forEach { role ->
        val selected = role == activeRole
        val profile = if (selected && !activeProfileId.isNullOrBlank()) {
          profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull { it.role == role }
        } else {
          profiles.firstOrNull { it.role == role }
        }
        Surface(
          color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
          },
          contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
          } else {
            MaterialTheme.colorScheme.onSurface
          },
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.outlineVariant
            },
          ),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled) { onSelectRole(role) }
            .testTag("switch_role_${role.name.lowercase(Locale.ROOT)}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = role.arabicLabel(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              )
              profile?.let {
                Text(
                  text = it.displayName,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
                )
              }
            }
            if (selected) {
              Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = "الدور النشط حالياً",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }

    val teacherProfiles = profiles.filter { it.role == SchoolRole.TEACHER && it.isActive }
    if (activeRole == SchoolRole.TEACHER && teacherProfiles.size > 1 && onSelectProfile != null) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        teacherProfiles.forEach { tProfile ->
          val isActiveProfile = tProfile.id == activeProfileId
          Surface(
            color = if (isActiveProfile) {
              MaterialTheme.colorScheme.secondaryContainer
            } else {
              MaterialTheme.colorScheme.surfaceContainerLow
            },
            contentColor = if (isActiveProfile) {
              MaterialTheme.colorScheme.onSecondaryContainer
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(
              width = if (isActiveProfile) 1.5.dp else 1.dp,
              color = if (isActiveProfile) {
                MaterialTheme.colorScheme.secondary
              } else {
                MaterialTheme.colorScheme.outlineVariant
              },
            ),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clickable(enabled = enabled) { onSelectProfile(tProfile.id) }
              .testTag("switch_profile_${tProfile.id}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (isActiveProfile) {
                Icon(
                  imageVector = Icons.Outlined.CheckCircle,
                  contentDescription = "ملف المعلم النشط",
                  tint = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.size(16.dp),
                )
              }
              Text(
                text = tProfile.displayName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isActiveProfile) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun LocalAuditLogRow(
  entry: LocalAuditEntry,
  modifier: Modifier = Modifier,
) {
  val item = AuditDisplayMapper.toDisplayModels(listOf(entry), emptyList()).first()
  LocalAuditLogRow(item = item, onClick = null, modifier = modifier)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalAuditLogRow(
  item: AuditEntryDisplay,
  onClick: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val entry = item.entry
  val icon = if (entry.allowed) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline
  val tint = if (entry.allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
  val badgeContainer = if (entry.allowed) {
    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
  } else {
    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
  }
  val badgeContent = if (entry.allowed) {
    MaterialTheme.colorScheme.onPrimaryContainer
  } else {
    MaterialTheme.colorScheme.onErrorContainer
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clip(MaterialTheme.shapes.medium)
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
      .testTag("audit_log_row_${entry.id}"),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(modifier = Modifier.padding(top = 2.dp)) {
        Icon(
          imageVector = icon,
          contentDescription = if (entry.allowed) "عملية مسموحة" else "عملية مرفوضة",
          tint = tint,
          modifier = Modifier.size(18.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          // Sector badge
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = item.sectorLabelAr,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
          // Outcome badge
          Surface(
            color = badgeContainer,
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = item.outcomeLabelAr,
              style = MaterialTheme.typography.labelSmall,
              color = badgeContent,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
        Text(
          text = item.summaryDisplayAr,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = "${item.actor.nameAr} • ${item.actor.roleAr}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = item.listTimestampAr,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

internal fun formatAuditTimestamp(epochMs: Long): String =
  AuditDisplayMapper.formatListTimestamp(epochMs)
