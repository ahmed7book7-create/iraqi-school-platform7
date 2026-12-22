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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.CircularProgressIndicator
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
import com.iraqischool.platform.ui.components.PlatformTopBar

private enum class LocalShellTab(
  val labelAr: String,
  val icon: ImageVector,
  val testTag: String,
) {
  HOME("الأساس", Icons.Outlined.Dashboard, "local_tab_home"),
  MODULES("الأقسام العشرة", Icons.Outlined.ViewModule, "local_tab_modules"),
  AUDIT("السجل والنظام", Icons.Outlined.History, "local_tab_audit"),
}

@Composable
fun LocalDemoShellScreen(
  state: LocalFoundationUiState,
  onSelectRole: (SchoolRole) -> Unit,
  onUpdateSchoolProfile: (String, String) -> Unit,
  onAddAcademicYear: (String, String, String) -> Unit,
  onOpenModule: (SchoolModule) -> Unit = {},
  onTestGuard: (SchoolModule, ModuleAction) -> Unit,
  onOpenLegacyCloudFlow: () -> Unit,
  onDismissBanner: () -> Unit,
) {
  var activeTab by rememberSaveable { mutableStateOf(LocalShellTab.HOME) }
  var showEditSchoolDialog by remember { mutableStateOf(false) }
  var showAddYearDialog by remember { mutableStateOf(false) }

  if (showEditSchoolDialog && state.school != null) {
    EditSchoolDialog(
      initialName = state.school.name,
      initialDistrict = state.school.district,
      onDismiss = { showEditSchoolDialog = false },
      onConfirm = { name, district ->
        showEditSchoolDialog = false
        onUpdateSchoolProfile(name, district)
      },
    )
  }

  if (showAddYearDialog) {
    AddAcademicYearDialog(
      onDismiss = { showAddYearDialog = false },
      onConfirm = { label, start, end ->
        showAddYearDialog = false
        onAddAcademicYear(label, start, end)
      },
    )
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.navigationBars,
      topBar = { PlatformTopBar(title = "منصة المدرسة • P2.6 المحلي") },
      bottomBar = {
        if (!useNavRail) {
          NavigationBar(windowInsets = WindowInsets.navigationBars) {
            LocalShellTab.entries.forEach { tab ->
              NavigationBarItem(
                selected = activeTab == tab,
                onClick = { activeTab = tab },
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
                onClick = { activeTab = tab },
                icon = { Icon(tab.icon, contentDescription = tab.labelAr) },
                label = { Text(tab.labelAr) },
                modifier = Modifier.testTag(tab.testTag),
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
          if (state.isLoading || state.school == null) {
            Column(
              modifier = Modifier.align(Alignment.Center),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator()
              Text("جارٍ تهيئة قاعدة البيانات المحلية…", style = MaterialTheme.typography.bodyMedium)
            }
          } else {
            when (activeTab) {
              LocalShellTab.HOME -> LocalHomeTab(
                state = state,
                onSelectRole = onSelectRole,
                onEditSchoolClick = { showEditSchoolDialog = true },
                onAddYearClick = { showAddYearDialog = true },
                onOpenModule = onOpenModule,
                onTestGuard = onTestGuard,
                onDismissBanner = onDismissBanner,
              )
              LocalShellTab.MODULES -> LocalModulesTab(
                state = state,
                onOpenModule = onOpenModule,
                onTestGuard = onTestGuard,
                onDismissBanner = onDismissBanner,
              )
              LocalShellTab.AUDIT -> LocalAuditSystemTab(
                state = state,
                onOpenLegacyCloudFlow = onOpenLegacyCloudFlow,
                onDismissBanner = onDismissBanner,
              )
            }
          }
        }
      }
    }
  }
}
