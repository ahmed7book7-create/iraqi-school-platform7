package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalModuleRequest
import com.iraqischool.platform.local.ui.LocalShellTabKey
import com.iraqischool.platform.local.ui.OverflowAction
import com.iraqischool.platform.local.ui.PrimaryNavDestination
import com.iraqischool.platform.local.ui.PrimaryNavTarget
import com.iraqischool.platform.local.ui.RoleWorkspaceConfig
import com.iraqischool.platform.local.ui.SystemWorkspaceSection
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.LocalModeDisclosureText
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.StandardBottomSheetFrame
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.StandardNavigationBarItem
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalDemoShellScreen(
  state: LocalFoundationUiState,
  onSelectRole: (SchoolRole) -> Unit,
  onSelectProfile: ((String) -> Unit)? = null,
  onUpdateSchoolProfile: (String, String) -> Unit,
  onAddAcademicYear: (String, String, String) -> Unit,
  onUpdateSchoolProfileWithResult: ((String, String, () -> Unit, (String) -> Unit) -> Unit)? = null,
  onAddAcademicYearWithResult: ((String, String, String, () -> Unit, (String) -> Unit) -> Unit)? = null,
  onOpenModule: (SchoolModule) -> Unit = {},
  onOpenModuleRequest: ((LocalModuleRequest) -> Unit)? = null,
  onRetryDashboard: () -> Unit = {},
  onTestGuard: (SchoolModule, ModuleAction) -> Unit,
  onOpenLegacyCloudFlow: () -> Unit,
  onDismissBanner: () -> Unit,
  selectedTabKey: LocalShellTabKey? = null,
  onSelectTabKey: ((LocalShellTabKey) -> Unit)? = null,
  calmMode: Boolean = false,
  onToggleCalmMode: (Boolean) -> Unit = {},
  onConfirmSchoolType: ((SchoolType) -> Unit)? = null,
) {
  val effectiveDisclosure = LocalModeDisclosureText.current ?: state.demoDisclaimerAr
  CompositionLocalProvider(LocalModeDisclosureText provides effectiveDisclosure) {
    if (state.needsSchoolTypeSetup && onConfirmSchoolType != null) {
      SchoolTypeSetupScreen(
        schoolName = state.school?.name.orEmpty(),
        isSaving = state.isSaving,
        banner = state.banner,
        onDismissBanner = onDismissBanner,
        onConfirmSchoolType = onConfirmSchoolType,
      )
      return@CompositionLocalProvider
    }

  val activeRole = state.activeSession.activeRole
  val workspaceSpec = remember(activeRole) { RoleWorkspaceConfig.specFor(activeRole) }

  var localTab by rememberSaveable { mutableStateOf(LocalShellTabKey.HOME) }
  val activeTab = selectedTabKey ?: localTab
  val selectTab: (LocalShellTabKey) -> Unit = { target ->
    if (onSelectTabKey != null) onSelectTabKey(target) else localTab = target
  }

  var activeSystemSection by rememberSaveable { mutableStateOf(SystemWorkspaceSection.AUDIT_LOG) }
  var overflowExpanded by remember { mutableStateOf(false) }
  var showAppearanceSheet by remember { mutableStateOf(false) }
  var showRoleSwitcherSheet by remember { mutableStateOf(false) }
  var showEditSchoolDialog by remember { mutableStateOf(false) }
  var showAddYearDialog by remember { mutableStateOf(false) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }

  val navigateToModuleRequest: (LocalModuleRequest) -> Unit = { req ->
    if (onOpenModuleRequest != null) onOpenModuleRequest(req) else onOpenModule(req.module)
  }

  val handlePrimaryDestinationClick: (PrimaryNavDestination) -> Unit = { dest ->
    when (val target = dest.target) {
      is PrimaryNavTarget.ShellTab -> {
        target.systemSection?.let { activeSystemSection = it }
        selectTab(target.tabKey)
      }
      is PrimaryNavTarget.DirectModule -> navigateToModuleRequest(target.request)
    }
  }

  val isDestinationSelected: (PrimaryNavDestination) -> Boolean = { dest ->
    when (val target = dest.target) {
      is PrimaryNavTarget.ShellTab -> {
        if (activeTab != target.tabKey) {
          false
        } else if (target.tabKey == LocalShellTabKey.SYSTEM && target.systemSection != null) {
          // On TECH_ADMIN both AUDIT_LOG and DIAGNOSTICS are primary tabs; highlight the matching one.
          if (activeRole == SchoolRole.TECH_ADMIN) {
            activeSystemSection == target.systemSection
          } else {
            true
          }
        } else {
          true
        }
      }
      is PrimaryNavTarget.DirectModule -> false
    }
  }

  if (showAppearanceSheet) {
    StandardBottomSheetFrame(
      title = "المظهر والوضع الهادئ",
      subtitle = "تفضيلات عرض منفصلة عن إدارة المدرسة وصلاحيات الأدوار.",
      onDismissRequest = { showAppearanceSheet = false },
      modifier = Modifier.testTag("appearance_preferences_sheet"),
    ) {
      CalmModePreferenceCard(
        calmMode = calmMode,
        onToggleCalmMode = onToggleCalmMode,
      )
    }
  }

  if (showRoleSwitcherSheet) {
    StandardBottomSheetFrame(
      title = "تبديل الدور المحلي",
      subtitle = "تبديل الجلسة المحلية على هذا الجهاز دون مسح أو تعديل بيانات المدرسة.",
      onDismissRequest = { showRoleSwitcherSheet = false },
      modifier = Modifier.testTag("local_role_switcher_sheet"),
    ) {
      LocalRoleSwitcherGrid(
        profiles = state.roleProfiles,
        activeRole = activeRole,
        activeProfileId = state.activeSession.activeProfileId,
        enabled = !state.isSwitchingRole,
        onSelectRole = { role ->
          onSelectRole(role)
          selectTab(LocalShellTabKey.HOME)
          showRoleSwitcherSheet = false
        },
        onSelectProfile = onSelectProfile?.let { callback ->
          { profileId ->
            callback(profileId)
            showRoleSwitcherSheet = false
          }
        },
      )
    }
  }

  if (showEditSchoolDialog && state.school != null) {
    EditSchoolDialog(
      initialName = state.school.name,
      initialDistrict = state.school.district,
      recordKey = state.school.id,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showEditSchoolDialog = false
          dialogErrorAr = null
        }
      },
      onConfirm = { name, district ->
        dialogErrorAr = null
        val withResult = onUpdateSchoolProfileWithResult
        if (withResult != null) {
          withResult(
            name,
            district,
            {
              showEditSchoolDialog = false
              dialogErrorAr = null
            },
            { err -> dialogErrorAr = err },
          )
        } else {
          showEditSchoolDialog = false
          onUpdateSchoolProfile(name, district)
        }
      },
    )
  }

  if (showAddYearDialog) {
    AddAcademicYearDialog(
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showAddYearDialog = false
          dialogErrorAr = null
        }
      },
      onConfirm = { label, start, end ->
        dialogErrorAr = null
        val withResult = onAddAcademicYearWithResult
        if (withResult != null) {
          withResult(
            label,
            start,
            end,
            {
              showAddYearDialog = false
              dialogErrorAr = null
            },
            { err -> dialogErrorAr = err },
          )
        } else {
          showAddYearDialog = false
          onAddAcademicYear(label, start, end)
        }
      },
    )
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.navigationBars,
      topBar = {
        PlatformTopBar(
          title = workspaceSpec.topBarTitleAr,
          actions = {
            IconButton(
              onClick = { showRoleSwitcherSheet = true },
              modifier = Modifier.testTag("top_bar_role_switcher_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.SwapHoriz,
                contentDescription = "تبديل الدور المحلي (وضع العرض التجريبي)",
                modifier = Modifier.size(AppComponentSizes.iconLg),
              )
            }
            Box {
              IconButton(
                onClick = { overflowExpanded = true },
                modifier = Modifier.testTag("top_bar_overflow_button"),
              ) {
                Icon(
                  imageVector = AppIcons.overflow,
                  contentDescription = "قائمة الخيارات الثانوية",
                  modifier = Modifier.size(AppComponentSizes.iconLg),
                )
              }
              DropdownMenu(
                expanded = overflowExpanded,
                onDismissRequest = { overflowExpanded = false },
                modifier = Modifier.testTag("top_bar_overflow_menu"),
              ) {
                workspaceSpec.overflowItems.forEach { item ->
                  if (item.dividerBefore) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.xxs))
                  }
                  DropdownMenuItem(
                    text = {
                      Text(
                        text = item.labelAr,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    },
                    leadingIcon = {
                      Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        modifier = Modifier.size(AppComponentSizes.iconMd),
                      )
                    },
                    onClick = {
                      overflowExpanded = false
                      when (val action = item.action) {
                        is OverflowAction.OpenModule -> navigateToModuleRequest(action.request)
                        OverflowAction.OpenAllModules -> selectTab(LocalShellTabKey.MODULES)
                        is OverflowAction.OpenSystemSection -> {
                          activeSystemSection = if (
                            action.section == SystemWorkspaceSection.AUDIT_LOG &&
                            !com.iraqischool.platform.local.ui.audit.AuditAccessPolicy.canViewSchoolAuditLog(activeRole)
                          ) {
                            SystemWorkspaceSection.LOCAL_ROLES
                          } else {
                            action.section
                          }
                          selectTab(LocalShellTabKey.SYSTEM)
                        }
                        OverflowAction.OpenAppearanceSheet -> showAppearanceSheet = true
                        OverflowAction.OpenRoleSwitcherSheet -> showRoleSwitcherSheet = true
                        OverflowAction.OpenEditSchool -> {
                          dialogErrorAr = null
                          showEditSchoolDialog = true
                        }
                        OverflowAction.OpenAddAcademicYear -> {
                          dialogErrorAr = null
                          showAddYearDialog = true
                        }
                        OverflowAction.OpenLegacyCloud -> onOpenLegacyCloudFlow()
                      }
                    },
                    modifier = Modifier
                      .heightIn(min = AppComponentSizes.minTouchTarget)
                      .testTag(item.testTag),
                  )
                }
              }
            }
          },
        )
      },
      bottomBar = {
        if (!useNavRail) {
          NavigationBar(
            windowInsets = WindowInsets.navigationBars,
            modifier = Modifier.testTag("role_bottom_navigation_bar"),
          ) {
            workspaceSpec.primaryDestinations.forEach { dest ->
              StandardNavigationBarItem(
                label = dest.labelAr,
                icon = dest.icon,
                selected = isDestinationSelected(dest),
                onClick = { handlePrimaryDestinationClick(dest) },
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useNavRail) {
          NavigationRail(
            modifier = Modifier
              .fillMaxHeight()
              .testTag("role_navigation_rail"),
          ) {
            Spacer(Modifier.height(AppSpacing.md))
            workspaceSpec.primaryDestinations.forEach { dest ->
              val selected = isDestinationSelected(dest)
              NavigationRailItem(
                selected = selected,
                onClick = { handlePrimaryDestinationClick(dest) },
                icon = {
                  Icon(
                    imageVector = dest.icon,
                    contentDescription = dest.labelAr,
                    modifier = Modifier.size(AppComponentSizes.iconLg),
                  )
                },
                label = {
                  Text(
                    text = dest.labelAr,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                colors = NavigationRailItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  selectedTextColor = MaterialTheme.colorScheme.onSurface,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier
                  .heightIn(min = AppComponentSizes.minTouchTarget)
                  .testTag(dest.testTag),
              )
            }
          }
        }

        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight(),
        ) {
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
          ) {
            if (state.isLoading || state.school == null) {
              StandardLoadingState(
                message = "جارٍ تهيئة بيانات المدرسة…",
                modifier = Modifier.align(Alignment.Center),
              )
            } else {
              when (activeTab) {
                LocalShellTabKey.HOME -> LocalHomeTab(
                  state = state,
                  onOpenModule = onOpenModule,
                  onBrowseAllModules = { selectTab(LocalShellTabKey.MODULES) },
                  onDismissBanner = onDismissBanner,
                  onOpenModuleRequest = onOpenModuleRequest,
                  onRetryDashboard = onRetryDashboard,
                  workspaceSubtitle = workspaceSpec.heroWorkspaceSubtitleAr,
                  onSwitchRoleClick = { showRoleSwitcherSheet = true },
                )
                LocalShellTabKey.MODULES -> LocalModulesTab(
                  state = state,
                  onOpenModule = onOpenModule,
                  onDismissBanner = onDismissBanner,
                )
                LocalShellTabKey.SYSTEM -> LocalAuditSystemTab(
                  state = state,
                  onSelectRole = onSelectRole,
                  onSelectProfile = onSelectProfile,
                  onEditSchoolClick = {
                    dialogErrorAr = null
                    showEditSchoolDialog = true
                  },
                  onAddYearClick = {
                    dialogErrorAr = null
                    showAddYearDialog = true
                  },
                  onTestGuard = onTestGuard,
                  onOpenLegacyCloudFlow = onOpenLegacyCloudFlow,
                  onDismissBanner = onDismissBanner,
                  calmMode = calmMode,
                  onToggleCalmMode = onToggleCalmMode,
                  selectedSection = activeSystemSection,
                  onSelectSection = { activeSystemSection = it },
                )
              }
            }
          }
        }
      }
    }
  }
  }
}

@Composable
internal fun CalmModePreferenceCard(
  calmMode: Boolean,
  onToggleCalmMode: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .fillMaxWidth()
      .testTag("calm_mode_preference_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = AppComponentSizes.cardMinHeight)
        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      Icon(
        imageVector = AppIcons.settings,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(AppComponentSizes.iconLg),
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Text(
          text = "الوضع الهادئ (Calm Mode)",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "يُخفف التشبع اللوني والظلال والحركات دون تغيير أي وظيفة أو صلاحية.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(
        checked = calmMode,
        onCheckedChange = onToggleCalmMode,
        modifier = Modifier.testTag("calm_mode_toggle_switch"),
      )
    }
  }
}
