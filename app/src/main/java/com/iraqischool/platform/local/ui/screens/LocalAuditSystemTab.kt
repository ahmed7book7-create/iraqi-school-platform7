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
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.SystemWorkspaceSection
import com.iraqischool.platform.local.ui.audit.AuditAccessDeniedCard
import com.iraqischool.platform.local.ui.audit.AuditAccessPolicy
import com.iraqischool.platform.local.ui.audit.AuditCapNoticeCard
import com.iraqischool.platform.local.ui.audit.AuditDisplayMapper
import com.iraqischool.platform.local.ui.audit.AuditEntryDetailSheet
import com.iraqischool.platform.local.ui.audit.AuditEntryDisplay
import com.iraqischool.platform.local.ui.audit.AuditFilterCriteria
import com.iraqischool.platform.local.ui.audit.AuditFilterPanel
import com.iraqischool.platform.local.ui.audit.AuditSector
import com.iraqischool.platform.local.ui.audit.AuditSummaryStrip
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardEmptyState
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppSpacing

/**
 * Phase C3 separated System workspace.
 *
 * Strictly isolates four concerns into dedicated single-purpose tabs:
 * 1. [SystemWorkspaceSection.AUDIT_LOG] — Central Audit & Accountability center (authorized roles only).
 * 2. [SystemWorkspaceSection.LOCAL_ROLES] — Local role & teacher profile switcher only.
 * 3. [SystemWorkspaceSection.APPEARANCE] — Calm Mode & display preferences only.
 * 4. [SystemWorkspaceSection.DIAGNOSTICS] — RBAC guard checks, technical DB diagnostics, legacy cloud link,
 *    and principal-only quick school actions.
 */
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
  selectedSection: SystemWorkspaceSection? = null,
  onSelectSection: ((SystemWorkspaceSection) -> Unit)? = null,
  showDeveloperTools: Boolean = false,
) {
  val activeRole = state.activeSession.activeRole
  val canViewAuditLog = AuditAccessPolicy.canViewSchoolAuditLog(activeRole)
  val visibleSections = remember(canViewAuditLog) {
    if (canViewAuditLog) {
      SystemWorkspaceSection.entries
    } else {
      SystemWorkspaceSection.entries.filter { it != SystemWorkspaceSection.AUDIT_LOG }
    }
  }
  val defaultSection = if (canViewAuditLog) SystemWorkspaceSection.AUDIT_LOG else SystemWorkspaceSection.LOCAL_ROLES
  var localSection by rememberSaveable { mutableStateOf(defaultSection) }
  val activeSection = selectedSection ?: localSection
  val selectSection: (SystemWorkspaceSection) -> Unit = { target ->
    val safeTarget = if (target == SystemWorkspaceSection.AUDIT_LOG && !canViewAuditLog) {
      SystemWorkspaceSection.LOCAL_ROLES
    } else {
      target
    }
    if (onSelectSection != null) onSelectSection(safeTarget) else localSection = safeTarget
  }
  var showDiagnostics by rememberSaveable { mutableStateOf(false) }

  // Local audit center state (operates strictly on the loaded capped list).
  var filterCriteria by remember { mutableStateOf(AuditFilterCriteria()) }
  var selectedAuditDetail by remember { mutableStateOf<AuditEntryDisplay?>(null) }
  val nowSnapshotMs = remember(state.auditLogs) { System.currentTimeMillis() }
  val displayAuditItems = remember(state.auditLogs, state.roleProfiles, nowSnapshotMs) {
    if (canViewAuditLog) {
      AuditDisplayMapper.toDisplayModels(
        entries = state.auditLogs,
        profiles = state.roleProfiles,
        nowEpochMs = nowSnapshotMs,
      )
    } else {
      emptyList()
    }
  }
  val availableSectors = remember(displayAuditItems) {
    val present = displayAuditItems.map { it.sector }.toSet()
    AuditSector.entries.filter { it in present }
  }
  val filteredAuditItems by remember(displayAuditItems, filterCriteria, nowSnapshotMs) {
    derivedStateOf {
      AuditDisplayMapper.filter(displayAuditItems, filterCriteria, nowSnapshotMs)
    }
  }
  val allowedLoadedCount = remember(displayAuditItems) { displayAuditItems.count { it.entry.allowed } }
  val deniedLoadedCount = remember(displayAuditItems) { displayAuditItems.count { !it.entry.allowed } }
  val totalRealAuditCount = remember(state.totalAuditLogsCount, state.auditLogs.size, canViewAuditLog) {
    if (!canViewAuditLog) 0 else maxOf(state.totalAuditLogsCount, state.auditLogs.size)
  }

  if (canViewAuditLog && selectedAuditDetail != null) {
    AuditEntryDetailSheet(
      item = selectedAuditDetail!!,
      onDismiss = { selectedAuditDetail = null },
    )
  }

  val selectedTabIndex = visibleSections.indexOf(activeSection).coerceAtLeast(0)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .widthIn(max = AppComponentSizes.contentMaxWidth),
  ) {
    SecondaryScrollableTabRow(
      selectedTabIndex = selectedTabIndex,
      edgePadding = AppSpacing.screenHorizontal,
      modifier = Modifier.testTag("system_sections_tab_row"),
    ) {
      visibleSections.forEach { section ->
        Tab(
          selected = activeSection == section,
          onClick = { selectSection(section) },
          text = {
            Text(
              text = section.labelAr,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag(section.testTag),
        )
      }
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .testTag("local_system_list"),
      contentPadding = PaddingValues(
        horizontal = AppSpacing.screenHorizontal,
        vertical = AppSpacing.screenVertical,
      ),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      item { FeedbackBannerCard(banner = state.banner, onDismiss = onDismissBanner) }

      when (activeSection) {
        SystemWorkspaceSection.AUDIT_LOG -> {
          item {
            SectionHeader(
              title = "مركز التدقيق والمساءلة",
              subtitle = "يعرض سجل النشاط المحلي على هذا الجهاز بوضوح، بما في ذلك العمليات المسموحة والمحاولات المرفوضة.",
            )
          }

          if (!canViewAuditLog) {
            item {
              AuditAccessDeniedCard(currentRole = activeRole)
            }
          } else {
            item {
              AuditSummaryStrip(
                totalCount = totalRealAuditCount,
                loadedCount = state.auditLogs.size,
                allowedCount = allowedLoadedCount,
                deniedCount = deniedLoadedCount,
              )
            }

            if (state.auditLogs.isNotEmpty()) {
              item {
                AuditFilterPanel(
                  criteria = filterCriteria,
                  availableSectors = availableSectors,
                  onCriteriaChange = { filterCriteria = it },
                  onClearFilters = { filterCriteria = AuditFilterCriteria() },
                )
              }
            }

            item {
              AuditCapNoticeCard(
                totalCount = totalRealAuditCount,
                loadedCount = state.auditLogs.size,
                filteredCount = filteredAuditItems.size,
                hasActiveFilter = filterCriteria.hasActiveFilter,
              )
            }

            when {
              state.auditLogs.isEmpty() -> {
                item {
                  StandardEmptyState(
                    title = "لا توجد أنشطة مسجلة حتى الآن.",
                    description = "ستظهر هنا عمليات التعديل وفحص الصلاحيات فور تنفيذها.",
                  )
                }
              }
              filteredAuditItems.isEmpty() -> {
                item {
                  StandardEmptyState(
                    title = "لا توجد نتائج مطابقة للفلاتر الحالية.",
                    description = "جرّب تعديل كلمة البحث أو مسح الفلاتر لعرض جميع السجلات المحمّلة.",
                  )
                }
              }
              else -> {
                items(filteredAuditItems, key = { it.entry.id }) { item ->
                  LocalAuditLogRow(
                    item = item,
                    onClick = { selectedAuditDetail = item },
                  )
                }
              }
            }
          }
        }

        SystemWorkspaceSection.LOCAL_ROLES -> {
          item {
            SectionHeader(
              title = "تبديل الدور المحلي",
              subtitle = "غيّر الدور النشط لاستعراض الواجهات والصلاحيات الخاصة بكل مستخدم دون التأثير على البيانات.",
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
        }

        SystemWorkspaceSection.APPEARANCE -> {
          item {
            SectionHeader(
              title = "المظهر والتفضيلات",
              subtitle = "خصّص تجربة العرض البصري بما يناسب راحتك.",
            )
          }
          item {
            CalmModePreferenceCard(
              calmMode = calmMode,
              onToggleCalmMode = onToggleCalmMode,
            )
          }
        }

        SystemWorkspaceSection.DIAGNOSTICS -> {
          item {
            SectionHeader(
              title = "أدوات التشخيص والفحص",
              subtitle = "فحوصات التحقق من الصلاحيات والمعلومات التشغيلية للنظام.",
            )
          }

          item {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = MaterialTheme.shapes.large,
              border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
              ) {
                Text(
                  text = "فحص حماية الصلاحيات",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                  OutlinedButton(
                    onClick = { onTestGuard(SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.VIEW) },
                    modifier = Modifier
                      .weight(1f)
                      .heightIn(min = AppComponentSizes.minTouchTarget)
                      .testTag("guard_test_finance"),
                  ) {
                    Icon(
                      imageVector = AppIcons.security,
                      contentDescription = null,
                      modifier = Modifier.size(AppComponentSizes.iconSm),
                    )
                    Spacer(Modifier.width(AppSpacing.xs))
                    Text("فحص المالية")
                  }
                  OutlinedButton(
                    onClick = { onTestGuard(SchoolModule.GRADES_EXAMS, ModuleAction.APPROVE_LOCK) },
                    modifier = Modifier
                      .weight(1f)
                      .heightIn(min = AppComponentSizes.minTouchTarget)
                      .testTag("guard_test_grade_lock"),
                  ) {
                    Text("فحص اعتماد الدرجات")
                  }
                }
              }
            }
          }

          if (state.activeSession.activeRole == SchoolRole.PRINCIPAL) {
            item {
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
                  verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                  Text(
                    text = "إدارة سريعة لبيانات المدرسة (للمدير فقط)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  OutlinedButton(
                    onClick = onEditSchoolClick,
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = AppComponentSizes.minTouchTarget)
                      .testTag("action_edit_school_profile"),
                  ) {
                    Icon(
                      imageVector = AppIcons.edit,
                      contentDescription = null,
                      modifier = Modifier.size(AppComponentSizes.iconMd),
                    )
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("تعديل سريع لبيانات المدرسة")
                  }
                  OutlinedButton(
                    onClick = onAddYearClick,
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = AppComponentSizes.minTouchTarget)
                      .testTag("action_add_academic_year"),
                  ) {
                    Icon(
                      imageVector = AppIcons.calendar,
                      contentDescription = null,
                      modifier = Modifier.size(AppComponentSizes.iconMd),
                    )
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("إضافة سريعة لعام دراسي")
                  }
                }
              }
            }
          }

          if (showDeveloperTools) {
            item {
              OutlinedButton(
                onClick = onOpenLegacyCloudFlow,
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = AppComponentSizes.minTouchTarget)
                  .testTag("open_legacy_cloud_flow_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.CloudQueue,
                  contentDescription = null,
                  modifier = Modifier.size(AppComponentSizes.iconMd),
                )
                Spacer(Modifier.width(AppSpacing.sm))
                Text("فتح شاشات الوضع السحابي السابقة")
              }
            }

            item {
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { showDiagnostics = !showDiagnostics }
                  .testTag("system_diagnostics_toggle"),
              ) {
                Column(
                  modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
                  verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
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
                      icon = AppIcons.security,
                      text = buildString {
                        append("قاعدة المدرسة: ${LocalSchoolDatabase.DATABASE_NAME} (الإصدار ${LocalSchoolDatabase.SCHEMA_VERSION}، exportSchema = true، MIGRATION_1_2 إلى MIGRATION_8_9، بدون fallbackToDestructiveMigration).\n")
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
        }
      }

      item { Spacer(Modifier.height(AppSpacing.md)) }
    }
  }
}
