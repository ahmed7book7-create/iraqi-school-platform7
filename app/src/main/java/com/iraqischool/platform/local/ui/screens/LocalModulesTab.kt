package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalModuleRegistry
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SectionHeader

@Composable
fun LocalModulesTab(
  state: LocalFoundationUiState,
  onOpenModule: (SchoolModule) -> Unit,
  onTestGuard: (SchoolModule, ModuleAction) -> Unit,
  onDismissBanner: () -> Unit,
) {
  val role = state.activeSession.activeRole
  LazyColumn(
    modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item { PersistentDemoDisclaimerBanner(state.demoDisclaimerAr) }
    item { FeedbackBannerCard(banner = state.banner, onDismiss = onDismissBanner) }
    item {
      SectionHeader(
        title = "الأقسام العشرة لدور «${role.arabicLabel()}»",
        subtitle = "جميع الأقسام العشرة (P2.2–P2.6) فعّالة بالكامل ومحمية داخل طبقة المستودعات.",
      )
    }
    items(LocalModuleRegistry.ALL_MODULES, key = { it.module.name }) { spec ->
      val allowed = LocalPermissionPolicy.canViewModule(role, spec.module)
      val implemented = spec.module.isImplementedInP21
      val clickable = implemented
      Surface(
        color = if (allowed) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
          width = 1.dp,
          color = if (implemented && allowed) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
          else if (allowed) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
          else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .then(if (clickable) Modifier.clickable { onOpenModule(spec.module) } else Modifier)
          .testTag("module_card_${spec.module.name.lowercase()}"),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            imageVector = spec.icon,
            contentDescription = null,
            tint = if (allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Text(spec.module.titleAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
              RoleBadgePill(
                label = if (implemented) "مفعّل • ${spec.module.targetPhase}" else spec.module.targetPhase,
                containerColor = if (implemented) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (implemented) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
            Text(spec.module.subtitleAr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          if (implemented && allowed) {
            Icon(Icons.AutoMirrored.Outlined.NavigateNext, contentDescription = "فتح القسم", tint = MaterialTheme.colorScheme.primary)
          } else {
            Icon(
              imageVector = if (allowed) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
              contentDescription = if (allowed) "مسموح لاحقاً" else "محجوب عن دورك",
              tint = if (allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
    item {
      OutlinedButton(
        onClick = { onTestGuard(SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.VIEW) },
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("modules_verify_finance_guard"),
      ) {
        Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("التحقق من عزل الإدارة المالية عبر المستودع")
      }
    }
    item { Spacer(Modifier.height(12.dp)) }
  }
}
