package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.WarningAmber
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
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.LocalAuditEntry
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.RoleBadgePill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Always-visible, non-dismissible disclaimer badge required for P2.1 Local-First demo mode.
 */
@Composable
fun PersistentDemoDisclaimerBanner(
  disclaimerText: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
    shape = MaterialTheme.shapes.medium,
    modifier = modifier
      .fillMaxWidth()
      .testTag("persistent_demo_disclaimer_banner"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.WarningAmber,
        contentDescription = "تنبيه وضع محلي تجريبي",
        tint = MaterialTheme.colorScheme.tertiary,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = disclaimerText,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
      )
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
) {
  Surface(
    color = MaterialTheme.colorScheme.primary,
    contentColor = MaterialTheme.colorScheme.onPrimary,
    shape = MaterialTheme.shapes.extraLarge,
    modifier = modifier
      .fillMaxWidth()
      .testTag("local_school_header_card"),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RoleBadgePill(
          label = activeRole.arabicLabel(),
          containerColor = MaterialTheme.colorScheme.tertiaryContainer,
          contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        RoleBadgePill(
          label = "تخزين محلي SQLite",
          containerColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
          contentColor = MaterialTheme.colorScheme.onPrimary,
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.School,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.size(28.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = school.name,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Text(
            text = "${school.governorate} • ${school.district} • الرمز: ${school.code}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
          )
        }
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Outlined.Storage,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = buildString {
            append("الملف النشط: ")
            append(activeProfile?.displayName ?: activeRole.arabicLabel())
            if (!currentYearLabel.isNullOrBlank()) {
              append(" • العام الدراسي: $currentYearLabel")
            }
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
        )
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
) {
  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    maxItemsInEachRow = 2,
  ) {
    SchoolRole.entries.forEach { role ->
      val profile = profiles.firstOrNull { it.role == role }
      val selected = role == activeRole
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
          .testTag("switch_role_${role.name.lowercase()}"),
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
}

@Composable
fun LocalAuditLogRow(
  entry: LocalAuditEntry,
  modifier: Modifier = Modifier,
) {
  val icon = if (entry.allowed) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline
  val tint = if (entry.allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
  val timeText = SimpleDateFormat("HH:mm:ss • dd/MM", Locale.getDefault()).format(Date(entry.createdAtEpochMs))

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth(),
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
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = entry.summaryAr,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = entry.actorRole.arabicLabel(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = timeText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
