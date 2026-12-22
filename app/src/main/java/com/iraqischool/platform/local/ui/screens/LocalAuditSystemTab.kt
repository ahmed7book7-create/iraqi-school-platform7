package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.SecurityNoticeCard

@Composable
fun LocalAuditSystemTab(
  state: LocalFoundationUiState,
  onOpenLegacyCloudFlow: () -> Unit,
  onDismissBanner: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item { PersistentDemoDisclaimerBanner(state.demoDisclaimerAr) }
    item { FeedbackBannerCard(banner = state.banner, onDismiss = onDismissBanner) }
    item {
      SecurityNoticeCard(
        icon = Icons.Outlined.Shield,
        text = buildString {
          append("قاعدة المدرسة: ${LocalSchoolDatabase.DATABASE_NAME} (الإصدار ${LocalSchoolDatabase.SCHEMA_VERSION}، exportSchema = true، MIGRATION_1_2 وMIGRATION_2_3 وMIGRATION_3_4 وMIGRATION_4_5 وMIGRATION_5_6، بدون fallbackToDestructiveMigration).\n")
          append("منفصلة تماماً عن DraftDatabase ومسارات المسح التلقائي.\n")
          state.seedStatus?.let {
            append("معرّف التهيئة: ${it.seedKey} (نسخة ${it.seedRevision}) — ")
            append(if (state.lastSeedInsertedNow) "أُنشئت في هذا التشغيل" else "موجودة مسبقاً دون تكرار")
          }
        },
      )
    }
    item {
      OutlinedButton(
        onClick = onOpenLegacyCloudFlow,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_legacy_cloud_flow_button"),
      ) {
        Icon(Icons.Outlined.CloudQueue, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("فتح شاشات المرحلة P1.x السحابية (محفوظة دون تغيير)")
      }
    }
    item {
      SectionHeader(
        title = "سجل النشاط المحلي (${state.auditLogs.size})",
        subtitle = "يُحفظ داخل SQLite ويستمر بعد إغلاق التطبيق أو تبديل الدور.",
      )
    }
    items(state.auditLogs, key = { it.id }) { entry ->
      LocalAuditLogRow(entry)
    }
    item { Spacer(Modifier.height(12.dp)) }
  }
}
