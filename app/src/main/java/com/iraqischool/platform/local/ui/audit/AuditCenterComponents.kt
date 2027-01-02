package com.iraqischool.platform.local.ui.audit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.StandardBottomSheetFrame
import com.iraqischool.platform.ui.components.StandardFilterChip
import com.iraqischool.platform.ui.components.StandardSearchField
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing

/**
 * Three-metric summary header for the Central Audit & Accountability Experience.
 *
 * Honestly distinguishes [totalCount] (real `COUNT(*)` in Room) from [loadedCount]
 * (latest capped window) and explicitly notes when [allowedCount]/[deniedCount] cover
 * only the loaded window.
 */
@Composable
fun AuditSummaryStrip(
  totalCount: Int,
  loadedCount: Int,
  allowedCount: Int,
  deniedCount: Int,
  modifier: Modifier = Modifier,
) {
  val isTruncated = totalCount > loadedCount
  val scopeCaption = if (isTruncated) "ضمن أحدث $loadedCount" else "ضمن السجل المحمّل"

  Row(
    modifier = modifier
      .fillMaxWidth()
      .testTag("audit_summary_strip"),
    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
  ) {
    AuditMetricCard(
      label = "إجمالي السجلات",
      value = totalCount.toString(),
      caption = if (isTruncated) "محمّل: $loadedCount" else "الكل محمّل",
      testTag = "audit_summary_total",
      modifier = Modifier.weight(1f),
    )
    AuditMetricCard(
      label = "المسموح",
      value = allowedCount.toString(),
      caption = scopeCaption,
      valueColor = MaterialTheme.colorScheme.primary,
      testTag = "audit_summary_allowed",
      modifier = Modifier.weight(1f),
    )
    AuditMetricCard(
      label = "المرفوض",
      value = deniedCount.toString(),
      caption = scopeCaption,
      valueColor = if (deniedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
      testTag = "audit_summary_denied",
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun AuditMetricCard(
  label: String,
  value: String,
  caption: String,
  testTag: String,
  modifier: Modifier = Modifier,
  valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.md),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = valueColor,
        maxLines = 1,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = caption,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun AuditCapNoticeCard(
  totalCount: Int,
  loadedCount: Int,
  filteredCount: Int,
  hasActiveFilter: Boolean,
  modifier: Modifier = Modifier,
) {
  val isTruncated = totalCount > loadedCount
  if (!isTruncated && !hasActiveFilter) return

  val message = buildString {
    if (isTruncated) {
      append("يُعرض أحدث $loadedCount سجل من أصل $totalCount سجل فعلي على هذا الجهاز. ")
      append("تعمل التصفية والبحث محلياً ضمن هذه السجلات المحمّلة فقط.")
    } else {
      append("تعمل التصفية والبحث محلياً ضمن $loadedCount سجل محمّل.")
    }
    if (hasActiveFilter) {
      append(" النتائج المطابقة حالياً: $filteredCount.")
    }
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(AppRadii.medium),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .fillMaxWidth()
      .testTag("audit_scope_notice"),
  ) {
    Row(
      modifier = Modifier.padding(AppSpacing.md),
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = Icons.Outlined.Info,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier
          .padding(top = 2.dp)
          .size(AppComponentSizes.iconSm),
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuditFilterPanel(
  criteria: AuditFilterCriteria,
  availableSectors: List<AuditSector>,
  onCriteriaChange: (AuditFilterCriteria) -> Unit,
  onClearFilters: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var sectorMenuExpanded by remember { mutableStateOf(false) }
  var roleMenuExpanded by remember { mutableStateOf(false) }
  var dateMenuExpanded by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("audit_filter_panel"),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
  ) {
    StandardSearchField(
      query = criteria.query,
      onQueryChange = { onCriteriaChange(criteria.copy(query = it)) },
      placeholder = "ابحث بالوصف أو اسم المنفّذ أو القطاع…",
      testTagPrefix = "audit_search",
    )

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      AuditOutcomeFilter.entries.forEach { outcome ->
        StandardFilterChip(
          label = outcome.labelAr,
          selected = criteria.outcome == outcome,
          onClick = { onCriteriaChange(criteria.copy(outcome = outcome)) },
          modifier = Modifier.testTag("audit_filter_outcome_${outcome.name.lowercase()}"),
        )
      }
    }

    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      // Sector dropdown filter
      Box {
        OutlinedButton(
          onClick = { sectorMenuExpanded = true },
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("audit_filter_sector_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.FilterList,
            contentDescription = null,
            modifier = Modifier.size(AppComponentSizes.iconSm),
          )
          Spacer(Modifier.width(AppSpacing.xs))
          Text(
            text = criteria.sector?.labelAr ?: "كل القطاعات",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        DropdownMenu(
          expanded = sectorMenuExpanded,
          onDismissRequest = { sectorMenuExpanded = false },
        ) {
          DropdownMenuItem(
            text = { Text("كل القطاعات") },
            onClick = {
              onCriteriaChange(criteria.copy(sector = null))
              sectorMenuExpanded = false
            },
            modifier = Modifier
              .heightIn(min = AppComponentSizes.minTouchTarget)
              .testTag("audit_filter_sector_all"),
          )
          availableSectors.forEach { sector ->
            DropdownMenuItem(
              text = { Text(sector.labelAr) },
              onClick = {
                onCriteriaChange(criteria.copy(sector = sector))
                sectorMenuExpanded = false
              },
              modifier = Modifier
                .heightIn(min = AppComponentSizes.minTouchTarget)
                .testTag("audit_filter_sector_${sector.name.lowercase()}"),
            )
          }
        }
      }

      // Role dropdown filter
      Box {
        OutlinedButton(
          onClick = { roleMenuExpanded = true },
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("audit_filter_role_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Person,
            contentDescription = null,
            modifier = Modifier.size(AppComponentSizes.iconSm),
          )
          Spacer(Modifier.width(AppSpacing.xs))
          Text(
            text = criteria.role?.arabicLabel() ?: "كل الأدوار",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        DropdownMenu(
          expanded = roleMenuExpanded,
          onDismissRequest = { roleMenuExpanded = false },
        ) {
          DropdownMenuItem(
            text = { Text("كل الأدوار") },
            onClick = {
              onCriteriaChange(criteria.copy(role = null))
              roleMenuExpanded = false
            },
            modifier = Modifier
              .heightIn(min = AppComponentSizes.minTouchTarget)
              .testTag("audit_filter_role_all"),
          )
          SchoolRole.entries.forEach { role ->
            DropdownMenuItem(
              text = { Text(role.arabicLabel()) },
              onClick = {
                onCriteriaChange(criteria.copy(role = role))
                roleMenuExpanded = false
              },
              modifier = Modifier
                .heightIn(min = AppComponentSizes.minTouchTarget)
                .testTag("audit_filter_role_${role.name.lowercase()}"),
            )
          }
        }
      }

      // Date range dropdown filter
      Box {
        OutlinedButton(
          onClick = { dateMenuExpanded = true },
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("audit_filter_date_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Schedule,
            contentDescription = null,
            modifier = Modifier.size(AppComponentSizes.iconSm),
          )
          Spacer(Modifier.width(AppSpacing.xs))
          Text(
            text = criteria.dateRange.labelAr,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        DropdownMenu(
          expanded = dateMenuExpanded,
          onDismissRequest = { dateMenuExpanded = false },
        ) {
          AuditDateRangeFilter.entries.forEach { range ->
            DropdownMenuItem(
              text = { Text(range.labelAr) },
              onClick = {
                onCriteriaChange(criteria.copy(dateRange = range))
                dateMenuExpanded = false
              },
              modifier = Modifier
                .heightIn(min = AppComponentSizes.minTouchTarget)
                .testTag("audit_filter_date_${range.name.lowercase()}"),
            )
          }
        }
      }

      if (criteria.hasActiveFilter) {
        TextButton(
          onClick = onClearFilters,
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("audit_filter_clear_all"),
        ) {
          Icon(
            imageVector = Icons.Outlined.ClearAll,
            contentDescription = null,
            modifier = Modifier.size(AppComponentSizes.iconSm),
          )
          Spacer(Modifier.width(AppSpacing.xs))
          Text("مسح الفلاتر")
        }
      }
    }
  }
}

@Composable
fun AuditAccessDeniedCard(
  currentRole: SchoolRole,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
    modifier = modifier
      .fillMaxWidth()
      .testTag("audit_access_denied_card"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.xl),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = Icons.Outlined.Lock,
        contentDescription = "وصول مقيد",
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.size(32.dp),
      )
      Text(
        text = "الوصول إلى السجل الشامل مقيّد",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "مركز التدقيق والمساءلة الشامل للمدرسة متاح فقط لمدير المدرسة، ومعاون المدير، ومدير النظام. الدور الحالي (${currentRole.arabicLabel()}) غير مخوّل لاستعراض هذا السجل.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/**
 * Detail bottom sheet showing ONLY actual fields stored in `local_audit_logs`
 * (never fabricating before/after values).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AuditEntryDetailSheet(
  item: AuditEntryDisplay,
  onDismiss: () -> Unit,
) {
  val outcomeColor = if (item.entry.allowed) {
    MaterialTheme.colorScheme.primary
  } else {
    MaterialTheme.colorScheme.error
  }
  val outcomeIcon = if (item.entry.allowed) {
    Icons.Outlined.CheckCircle
  } else {
    Icons.Outlined.ErrorOutline
  }

  StandardBottomSheetFrame(
    title = "تفاصيل العملية",
    subtitle = item.sectorLabelAr,
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("audit_detail_sheet"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      // Outcome badge row
      Surface(
        color = outcomeColor.copy(alpha = 0.1f),
        shape = RoundedCornerShape(AppRadii.medium),
        border = BorderStroke(AppBorderWidth.hairline, outcomeColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(AppSpacing.md),
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = outcomeIcon,
            contentDescription = item.outcomeLabelAr,
            tint = outcomeColor,
            modifier = Modifier.size(AppComponentSizes.iconMd),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = item.outcomeLabelAr,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = outcomeColor,
            )
            Text(
              text = item.summaryDisplayAr,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      AuditDetailRow(label = "المنفّذ", value = item.actor.nameAr, testTag = "audit_detail_actor")
      AuditDetailRow(label = "الدور", value = item.actor.roleAr, testTag = "audit_detail_role")
      AuditDetailRow(label = "القطاع", value = item.sectorLabelAr, testTag = "audit_detail_sector")
      AuditDetailRow(label = "نوع العملية", value = item.actionLabelAr, testTag = "audit_detail_action")
      AuditDetailRow(label = "الوقت الكامل", value = item.fullTimestampAr, testTag = "audit_detail_time")

      // Honest disclosure about dynamic actor lookup and absence of before/after snapshots
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(AppRadii.medium),
        border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("audit_detail_honesty_note"),
      ) {
        Row(
          modifier = Modifier.padding(AppSpacing.md),
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = AppIcons.info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
              .padding(top = 2.dp)
              .size(AppComponentSizes.iconSm),
          )
          Text(
            text = buildString {
              append(item.actor.noteAr)
              append(" ")
              append("لا يخزّن سجل النشاط العام قيم قبل/بعد التعديل.")
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun AuditDetailRow(
  label: String,
  value: String,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .testTag(testTag),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.width(AppSpacing.md))
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
