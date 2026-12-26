package com.iraqischool.platform.local.ui.screens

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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalModuleRequest
import com.iraqischool.platform.local.ui.LocalShellTabKey
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.theme.AppSpacing

private enum class LocalShellTab(
  val key: LocalShellTabKey,
  val labelAr: String,
  val icon: ImageVector,
  val testTag: String,
) {
  HOME(LocalShellTabKey.HOME, "الرئيسية", Icons.Outlined.Dashboard, "local_tab_home"),
  MODULES(LocalShellTabKey.MODULES, "الأقسام", Icons.Outlined.ViewModule, "local_tab_modules"),
  SYSTEM(LocalShellTabKey.SYSTEM, "النظام", Icons.Outlined.Settings, "local_tab_audit"),
}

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
) {
  var localTab by rememberSaveable { mutableStateOf(LocalShellTab.HOME) }
  val activeTab = selectedTabKey?.let { key ->
    LocalShellTab.entries.firstOrNull { it.key == key }
  } ?: localTab
  val selectTab: (LocalShellTab) -> Unit = { target ->
    if (onSelectTabKey != null) onSelectTabKey(target.key) else localTab = target
  }

  var showEditSchoolDialog by remember { mutableStateOf(false) }
  var showAddYearDialog by remember { mutableStateOf(false) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }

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
      topBar = { PlatformTopBar(title = "منصة المدرسة") },
      bottomBar = {
        if (!useNavRail) {
          NavigationBar(windowInsets = WindowInsets.navigationBars) {
            LocalShellTab.entries.forEach { tab ->
              NavigationBarItem(
                selected = activeTab == tab,
                onClick = { selectTab(tab) },
                icon = { Icon(tab.icon, contentDescription = tab.labelAr) },
                label = { Text(tab.labelAr) },
                modifier = Modifier.testTag(tab.testTag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useNavRail) {
          NavigationRail(modifier = Modifier.fillMaxHeight()) {
            Spacer(Modifier.height(12.dp))
            LocalShellTab.entries.forEach { tab ->
              NavigationRailItem(
                selected = activeTab == tab,
                onClick = { selectTab(tab) },
                icon = { Icon(tab.icon, contentDescription = tab.labelAr) },
                label = { Text(tab.labelAr) },
                modifier = Modifier.testTag(tab.testTag),
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
          PersistentDemoDisclaimerBanner(
            disclaimerText = state.demoDisclaimerAr,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = AppSpacing.screenHorizontal, vertical = AppSpacing.xs + AppSpacing.xxs),
          )

          Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            if (state.isLoading || state.school == null) {
              StandardLoadingState(
                message = "جارٍ تهيئة بيانات المدرسة…",
                modifier = Modifier.align(Alignment.Center),
              )
            } else {
              when (activeTab) {
                LocalShellTab.HOME -> LocalHomeTab(
                  state = state,
                  onOpenModule = onOpenModule,
                  onBrowseAllModules = { selectTab(LocalShellTab.MODULES) },
                  onDismissBanner = onDismissBanner,
                  onOpenModuleRequest = onOpenModuleRequest,
                  onRetryDashboard = onRetryDashboard,
                )
                LocalShellTab.MODULES -> LocalModulesTab(
                  state = state,
                  onOpenModule = onOpenModule,
                  onDismissBanner = onDismissBanner,
                )
                LocalShellTab.SYSTEM -> LocalAuditSystemTab(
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
                )
              }
            }
          }
        }
      }
    }
  }
}
