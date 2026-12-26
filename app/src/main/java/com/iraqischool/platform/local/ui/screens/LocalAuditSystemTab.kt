package com.iraqischool.platform.local.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardEmptyState
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppSpacing

@Composable
fun LocalAuditSystemTab(
  state: LocalFoundationUiState,
  onSelectRole: (SchoolRole) -> Unit,
  onSelectProfile: ((String) -> Unit)? = null,
  onEditSchoolClick: () -> Unit,
  onAddYearClick: () -> Unit,
  onTestGuard: (SchoolModule, ModuleAction) -> Unit,
  onOpenLegacyCloudFlow: () -> Unit,
  onDismissBanner: () -> Unit,
  calmMode: Boolean = false,
  onToggleCalmMode: (Boolean) -> Unit = {},
) {
  var subTabIndex by rememberSaveable { mutableIntStateOf(0) }
  var showDiagnostics by rememberSaveable { mutableStateOf(false) }

  Column(
    modifier = Modifier.fillMaxSize().widthIn(max = AppComponentSizes.contentMaxWidth),
  ) {
    SecondaryTabRow(selectedTabIndex = subTabIndex) {
      Tab(
        selected = subTabIndex == 0,
        onClick = { subTabIndex = 0 },
        text = { Text("سجل النشاط") },
        modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget).testTag("system_tab_audit_log"),
      )
      Tab(
        selected = subTabIndex == 1,
        onClick = { subTabIndex = 1 },
        text = { Text("إعدادات النظام ووضع التجربة") },
        modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget).testTag("system_tab_demo_settings"),
      )
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize().testTag("local_system_list"),
      contentPadding = PaddingValues(
        horizontal = AppSpacing.screenHorizontal,
        vertical = AppSpacing.screenVertical,
      ),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      item { FeedbackBannerCard(banner = state.banner, onDismiss = onDismissBanner) }

      if (subTabIndex == 0) {
        item {
          SectionHeader(
            title = "سجل النشاط المحلي (${state.auditLogs.size})",
            subtitle = "يُحفظ داخل الجهاز ويستمر بعد إغلاق التطبيق أو تبديل الدور.",
          )
        }
        if (state.auditLogs.isEmpty()) {
          item {
            StandardEmptyState(
              title = "لا توجد أنشطة مسجلة حتى الآن.",
              description = "ستظهر هنا عمليات التعديل وفحص الصلاحيات فور تنفيذها.",
            )
          }
        } else {
          items(state.auditLogs, key = { it.id }) { entry ->
            LocalAuditLogRow(entry)
          }
        }
      } else {
        item {
          SectionHeader(
            title = "إعدادات النظام ووضع التجربة",
            subtitle = "أدوات مخصصة لمراجعة الأدوار والصلاحيات وفحص جاهزية النظام دون خلطها بلوحة العمل اليومية.",
          )
        }

        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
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
                imageVector = Icons.Outlined.Spa,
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
                  text = "يُوقف الحواف الملموسة والحركات الاحتفالية ويخفف التشبع اللوني دون تغيير أي وظيفة أو صلاحية.",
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

        item {
          SectionHeader(
            title = "مبدّل الأدوار المحلية الستة",
            subtitle = "تبديل الدور يغيّر صلاحيات الجلسة التجريبية فقط ولا يمسح أي بيانات محفوظة.",
          )
        }

        item {
          LocalRoleSwitcherGrid(
            profiles = state.roleProfiles,
            activeRole = state.activeSession.activeRole,
            activeProfileId = state.activeSession.activeProfileId,
            enabled = !state.isSwitchingRole,
            onSelectRole = onSelectRole,
            onSelectProfile = onSelectProfile,
          )
        }

        item {
          SectionHeader(
            title = "فحص حماية الصلاحيات",
            subtitle = "تُنفَّذ الفحوصات داخل طبقة المستودع وتُسجَّل تلقائياً في سجل النشاط.",
          )
        }

        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = { onTestGuard(SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.VIEW) },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guard_test_finance"),
                ) {
                  Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("فحص المالية")
                }
                OutlinedButton(
                  onClick = { onTestGuard(SchoolModule.GRADES_EXAMS, ModuleAction.APPROVE_LOCK) },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guard_test_grade_lock"),
                ) {
                  Text("فحص اعتماد الدرجات")
                }
              }
              OutlinedButton(
                onClick = onEditSchoolClick,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("action_edit_school_profile"),
              ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("تعديل سريع لبيانات المدرسة (للمدير فقط)")
              }
              OutlinedButton(
                onClick = onAddYearClick,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("action_add_academic_year"),
              ) {
                Text("إضافة سريعة لعام دراسي (للمدير فقط)")
              }
            }
          }
        }

        item {
          OutlinedButton(
            onClick = onOpenLegacyCloudFlow,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_legacy_cloud_flow_button"),
          ) {
            Icon(Icons.Outlined.CloudQueue, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("فتح شاشات الوضع السحابي السابقة (محفوظة دون تغيير)")
          }
        }

        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { showDiagnostics = !showDiagnostics }
              .testTag("system_diagnostics_toggle"),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "تفاصيل تقنية وتشخيصية (للمراجعة الهندسية)",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.weight(1f),
                )
                Icon(
                  imageVector = if (showDiagnostics) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                  contentDescription = if (showDiagnostics) "إخفاء التفاصيل التقنية" else "عرض التفاصيل التقنية",
                )
              }
              AnimatedVisibility(visible = showDiagnostics) {
                SecurityNoticeCard(
                  icon = Icons.Outlined.Shield,
                  text = buildString {
                    append("قاعدة المدرسة: ${LocalSchoolDatabase.DATABASE_NAME} (الإصدار ${LocalSchoolDatabase.SCHEMA_VERSION}، exportSchema = true، MIGRATION_1_2 وMIGRATION_2_3 وMIGRATION_3_4 وMIGRATION_4_5 وMIGRATION_5_6 وMIGRATION_6_7، بدون fallbackToDestructiveMigration).\n")
                    append("منفصلة تماماً عن DraftDatabase ومسارات المسح التلقائي.\n")
                    state.seedStatus?.let {
                      append("معرّف التهيئة: ${it.seedKey} (نسخة ${it.seedRevision}) — ")
                      append(if (state.lastSeedInsertedNow) "أُنشئت في هذا التشغيل" else "موجودة مسبقاً دون تكرار")
                    }
                  },
                )
              }
            }
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}
