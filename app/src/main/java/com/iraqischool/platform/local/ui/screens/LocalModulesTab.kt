package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalModuleRegistry
import com.iraqischool.platform.local.ui.ModuleCategory
import com.iraqischool.platform.local.ui.ModuleDisplaySpec
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.DomainIconBadge
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.StandardStatusBadge
import com.iraqischool.platform.ui.components.StatusTone
import com.iraqischool.platform.ui.components.TactileCard
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

private enum class ModulesAccessFilter(val labelAr: String, val testTag: String) {
  ALL("الكل", "modules_filter_all"),
  ALLOWED("المتاحة", "modules_filter_allowed"),
  RESTRICTED("المقيّدة", "modules_filter_restricted"),
}

private fun categoryIcon(category: ModuleCategory): ImageVector = when (category) {
  ModuleCategory.ACADEMIC_SCHOOL -> Icons.Outlined.School
  ModuleCategory.DAILY_FOLLOWUP_CALENDAR -> Icons.Outlined.CalendarMonth
  ModuleCategory.ADMIN_FINANCE -> Icons.Outlined.FolderOpen
  ModuleCategory.OVERSIGHT_ANALYTICS -> Icons.Outlined.Analytics
}

@Composable
fun LocalModulesTab(
  state: LocalFoundationUiState,
  onOpenModule: (SchoolModule) -> Unit,
  onDismissBanner: () -> Unit,
) {
  val role = state.activeSession.activeRole
  val domains = IraqiThemeTokens.domainColors

  var searchQuery by rememberSaveable { mutableStateOf("") }
  var selectedFilter by rememberSaveable { mutableStateOf(ModulesAccessFilter.ALL) }

  val allCount = LocalModuleRegistry.ALL_MODULES.size
  val allowedCount = remember(role) {
    LocalModuleRegistry.ALL_MODULES.count { LocalPermissionPolicy.canViewModule(role, it.module) }
  }
  val restrictedCount = allCount - allowedCount

  val normalizedQuery = searchQuery.trim()
  val filteredCategories = remember(role, normalizedQuery, selectedFilter) {
    LocalModuleRegistry.MODULES_BY_CATEGORY.mapNotNull { (category, modules) ->
      val visible = modules.filter { spec ->
        val isAllowed = LocalPermissionPolicy.canViewModule(role, spec.module)
        val matchesAccess = when (selectedFilter) {
          ModulesAccessFilter.ALL -> true
          ModulesAccessFilter.ALLOWED -> isAllowed
          ModulesAccessFilter.RESTRICTED -> !isAllowed
        }
        val matchesSearch = normalizedQuery.isEmpty() ||
          spec.module.titleAr.contains(normalizedQuery, ignoreCase = true) ||
          spec.module.subtitleAr.contains(normalizedQuery, ignoreCase = true) ||
          category.titleAr.contains(normalizedQuery, ignoreCase = true)
        matchesAccess && matchesSearch
      }
      if (visible.isEmpty()) null else category to visible
    }
  }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .widthIn(max = AppComponentSizes.contentMaxWidth)
      .testTag("local_modules_list"),
    contentPadding = PaddingValues(
      horizontal = AppSpacing.screenHorizontal,
      vertical = AppSpacing.screenVertical,
    ),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
  ) {
    item { FeedbackBannerCard(banner = state.banner, onDismiss = onDismissBanner) }

    // Role-aware Hub Summary Strip
    item {
      ModulesHubRoleSummaryCard(
        roleLabel = role.arabicLabel(),
        allCount = allCount,
        allowedCount = allowedCount,
        restrictedCount = restrictedCount,
      )
    }

    // Client-side search & access filter bar
    item {
      Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = {
            Text(
              text = "ابحث عن قسم أو مهمة…",
              style = MaterialTheme.typography.bodyMedium,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Outlined.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(
                onClick = { searchQuery = "" },
                modifier = Modifier.testTag("modules_clear_search_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Close,
                  contentDescription = "مسح البحث",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(AppRadii.input),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("modules_search_input"),
        )

        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          items(ModulesAccessFilter.entries) { filter ->
            val count = when (filter) {
              ModulesAccessFilter.ALL -> allCount
              ModulesAccessFilter.ALLOWED -> allowedCount
              ModulesAccessFilter.RESTRICTED -> restrictedCount
            }
            val selected = selectedFilter == filter
            FilterChip(
              selected = selected,
              onClick = { selectedFilter = filter },
              label = {
                Text(
                  text = "${filter.labelAr} ($count)",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
              },
              shape = RoundedCornerShape(AppRadii.pill),
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
              modifier = Modifier
                .heightIn(min = AppComponentSizes.minTouchTarget)
                .testTag(filter.testTag),
            )
          }
        }
      }
    }

    if (filteredCategories.isEmpty()) {
      item {
        GamifiedEmptyState(
          title = "لا توجد أقسام مطابقة",
          description = "جرّب تعديل عبارة البحث أو تغيير مرشّح الصلاحية لاستعراض جميع الأقسام العشرة.",
          icon = Icons.Outlined.SearchOff,
          actionLabel = "إعادة تعيين البحث",
          onActionClick = {
            searchQuery = ""
            selectedFilter = ModulesAccessFilter.ALL
          },
        )
      }
    } else {
      filteredCategories.forEach { (category, modules) ->
        val domainPalette = domainPaletteForCategory(category, domains)
        val allowedInDomain = modules.count { LocalPermissionPolicy.canViewModule(role, it.module) }

        item(key = "header_${category.name}") {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = AppSpacing.md, bottom = AppSpacing.xs)
              .clip(RoundedCornerShape(AppRadii.card))
              .background(domainPalette.softContainer.copy(alpha = 0.45f))
              .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
          ) {
            DomainSectionHeader(
              title = category.titleAr,
              subtitle = category.subtitleAr,
              icon = categoryIcon(category),
              domainPalette = domainPalette,
              trailingCountLabel = "$allowedInDomain/${modules.size}",
              modifier = Modifier.testTag("module_category_${category.name.lowercase(Locale.ROOT)}"),
            )
          }
        }

        items(modules, key = { it.module.name }) { spec ->
          val allowed = LocalPermissionPolicy.canViewModule(role, spec.module)
          val isFeaturedWide = category == ModuleCategory.OVERSIGHT_ANALYTICS
          ModuleDirectoryCard(
            spec = spec,
            category = category,
            allowed = allowed,
            featuredWide = isFeaturedWide,
            onClick = { onOpenModule(spec.module) },
          )
        }
      }
    }

    item { Spacer(Modifier.height(AppSpacing.md)) }
  }
}

@Composable
private fun ModulesHubRoleSummaryCard(
  roleLabel: String,
  allCount: Int,
  allowedCount: Int,
  restrictedCount: Int,
) {
  val statusColors = IraqiThemeTokens.statusColors
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.domainCard),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("modules_role_summary_card"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.lg),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Text(
        text = "أقسام المنصة لدور «$roleLabel»",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "الأقسام العشرة منظمة ضمن أربعة مجالات لونية ومحمية بصلاحيات كل دور.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        SummaryCountChip(
          label = "الإجمالي",
          count = allCount,
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          contentColor = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        SummaryCountChip(
          label = "متاح",
          count = allowedCount,
          containerColor = statusColors.successContainer,
          contentColor = statusColors.onSuccessContainer,
          modifier = Modifier.weight(1f),
        )
        SummaryCountChip(
          label = "مقيّد",
          count = restrictedCount,
          containerColor = statusColors.restrictedContainer,
          contentColor = statusColors.onRestrictedContainer,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun SummaryCountChip(
  label: String,
  count: Int,
  containerColor: androidx.compose.ui.graphics.Color,
  contentColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = containerColor,
    shape = RoundedCornerShape(AppRadii.medium),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs + AppSpacing.xxs),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = count.toString(),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = contentColor,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun ModuleDirectoryCard(
  spec: ModuleDisplaySpec,
  category: ModuleCategory,
  allowed: Boolean,
  featuredWide: Boolean,
  onClick: () -> Unit,
) {
  val implemented = spec.module.isImplementedInP21
  val palette = domainPaletteForCategory(category, IraqiThemeTokens.domainColors)
  val isFinancial = spec.module == SchoolModule.FINANCIAL_MANAGEMENT
  val statusColors = IraqiThemeTokens.statusColors

  val cardBorderColor = when {
    !allowed -> MaterialTheme.colorScheme.outlineVariant
    isFinancial -> palette.accent.copy(alpha = 0.28f)
    else -> palette.accent.copy(alpha = 0.34f)
  }

  TactileCard(
    onClick = if (implemented) onClick else null,
    enabled = implemented,
    enableTactileDepth = allowed && !isFinancial,
    containerColor = when {
      !allowed -> MaterialTheme.colorScheme.surfaceContainerLow
      featuredWide -> palette.softContainer.copy(alpha = 0.55f)
      else -> MaterialTheme.colorScheme.surfaceContainerLowest
    },
    borderColor = cardBorderColor,
    lipColor = palette.softContainer,
    cornerRadius = if (featuredWide) AppRadii.domainCard else AppRadii.card,
    contentPadding = if (featuredWide) AppSpacing.lg else AppSpacing.cardPaddingCompact,
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = AppComponentSizes.moduleCardMinHeight)
      .testTag("module_card_${spec.module.name.lowercase(Locale.ROOT)}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      if (allowed) {
        DomainIconBadge(
          icon = spec.icon,
          domainPalette = palette,
          badgeSize = if (featuredWide) 52.dp else AppComponentSizes.iconBadgeMd,
          iconSize = if (featuredWide) AppComponentSizes.iconHero else AppComponentSizes.iconLg,
        )
      } else {
        Surface(
          color = statusColors.restrictedContainer,
          shape = RoundedCornerShape(AppRadii.pill),
          modifier = Modifier.size(AppComponentSizes.iconBadgeMd),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = spec.icon,
              contentDescription = null,
              tint = statusColors.onRestrictedContainer,
              modifier = Modifier.size(AppComponentSizes.iconMd),
            )
          }
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = spec.module.titleAr,
            style = if (featuredWide) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (allowed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          StandardStatusBadge(
            label = if (allowed) "متاح" else "مقيّد",
            tone = if (allowed) StatusTone.SUCCESS else StatusTone.RESTRICTED,
          )
        }
        Text(
          text = spec.module.subtitleAr,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = if (featuredWide) 3 else 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (allowed) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.NavigateNext,
          contentDescription = "فتح ${spec.module.titleAr}",
          tint = palette.text,
        )
      } else {
        Icon(
          imageVector = Icons.Outlined.Lock,
          contentDescription = "مقيّد عن دورك الحالي",
          tint = statusColors.error,
          modifier = Modifier.size(AppComponentSizes.iconMd),
        )
      }
    }
  }
}
