package com.iraqischool.platform.local.ui.office

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.OfficeAttachmentModel
import com.iraqischool.platform.local.model.OfficeDocumentModel
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficeWorkflowLogModel
import com.iraqischool.platform.local.model.OfficeWorkflowRules
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.SecurityNoticeCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DigitalOfficeScreen(
  state: DigitalOfficeUiState,
  onBackClick: () -> Unit,
  viewModel: DigitalOfficeViewModel,
) {
  BackHandler(onBack = onBackClick)
  var showCreateDialog by remember { mutableStateOf(false) }
  var transitionTargetDoc by remember { mutableStateOf<OfficeDocumentModel?>(null) }
  var assignTargetDoc by remember { mutableStateOf<OfficeDocumentModel?>(null) }
  var attachTargetDoc by remember { mutableStateOf<OfficeDocumentModel?>(null) }

  if (showCreateDialog) {
    val defaultType = if (state.activeTab == DigitalOfficeTab.CIRCULARS) OfficeDocumentType.CIRCULAR else OfficeDocumentType.INCOMING
    CreateOfficeDocumentDialog(
      defaultDateIso = state.todayIso,
      defaultType = defaultType,
      canCreateConfidential = state.canSeeConfidential,
      academicYears = state.academicYears,
      staffProfiles = state.staffProfiles,
      onDismiss = { showCreateDialog = false },
      onConfirm = { yearId, type, subject, body, counterparty, dateIso, dueIso, priority, assigneeId, isConf, ref ->
        showCreateDialog = false
        viewModel.createDocument(yearId, type, subject, body, counterparty, dateIso, dueIso, priority, assigneeId, isConf, ref)
      },
    )
  }

  transitionTargetDoc?.let { doc ->
    val allowedTargets = OfficeWorkflowRules.allowedNextStatuses(doc.status, state.activeRole)
    if (allowedTargets.isNotEmpty()) {
      TransitionOfficeStatusDialog(
        document = doc,
        allowedTargets = allowedTargets,
        onDismiss = { transitionTargetDoc = null },
        onConfirm = { target, note ->
          transitionTargetDoc = null
          viewModel.transitionStatus(doc.id, target, note)
        },
      )
    } else {
      transitionTargetDoc = null
    }
  }

  assignTargetDoc?.let { doc ->
    AssignOfficeDocumentDialog(
      document = doc,
      staffProfiles = state.staffProfiles,
      onDismiss = { assignTargetDoc = null },
      onConfirm = { profileId, note ->
        assignTargetDoc = null
        viewModel.assignDocument(doc.id, profileId, note)
      },
    )
  }

  attachTargetDoc?.let { doc ->
    AddOfficeAttachmentDialog(
      document = doc,
      onDismiss = { attachTargetDoc = null },
      onConfirm = { fileName, mime, refNote, sizeKb ->
        attachTargetDoc = null
        viewModel.addAttachmentMetadata(doc.id, fileName, mime, refNote, sizeKb)
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = { PlatformTopBar(title = "مكتب المدرسة الرقمي", onBackClick = onBackClick) },
    floatingActionButton = {
      if (state.deniedMessageAr == null && state.canCreate && state.activeTab != DigitalOfficeTab.ATTACHMENTS_ARCHIVE) {
        FloatingActionButton(
          onClick = { showCreateDialog = true },
          modifier = Modifier.testTag("office_fab_add"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = "إنشاء معاملة جديدة")
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      when {
        state.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        state.deniedMessageAr != null -> {
          Column(
            modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR)
            SecurityNoticeCard(
              icon = Icons.Outlined.Lock,
              text = state.deniedMessageAr,
            )
            OutlinedButton(
              onClick = onBackClick,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("office_denied_back"),
            ) { Text("العودة إلى لوحة المنصة") }
          }
        }
        else -> {
          Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
            PrimaryTabRow(selectedTabIndex = state.activeTab.ordinal) {
              DigitalOfficeTab.entries.forEach { tab ->
                Tab(
                  selected = state.activeTab == tab,
                  onClick = { viewModel.selectTab(tab) },
                  text = { Text(tab.labelAr, maxLines = 1) },
                  modifier = Modifier.height(48.dp).testTag(tab.testTag),
                )
              }
            }

            LazyColumn(
              modifier = Modifier.fillMaxSize().testTag("office_content_list"),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              item { PersistentDemoDisclaimerBanner(LocalSessionManager.DEMO_MODE_DISCLAIMER_AR) }
              item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }
              item {
                OutlinedTextField(
                  value = state.searchQuery,
                  onValueChange = viewModel::updateSearch,
                  label = { Text("بحث بالرقم المرجعي أو الموضوع أو الجهة") },
                  leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                  trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                      IconButton(onClick = { viewModel.updateSearch("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "مسح البحث")
                      }
                    }
                  },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("office_search_input"),
                )
              }

              if (state.activeTab != DigitalOfficeTab.ATTACHMENTS_ARCHIVE) {
                item {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    FilterChip(
                      selected = state.selectedStatus == null,
                      onClick = { viewModel.selectStatus(null) },
                      label = { Text("جميع الحالات") },
                      modifier = Modifier.height(48.dp),
                    )
                    listOf(
                      OfficeDocumentStatus.DRAFT,
                      OfficeDocumentStatus.REGISTERED,
                      OfficeDocumentStatus.IN_REVIEW,
                      OfficeDocumentStatus.APPROVED,
                      OfficeDocumentStatus.DISPATCHED,
                      OfficeDocumentStatus.CLOSED,
                    ).forEach { st ->
                      FilterChip(
                        selected = state.selectedStatus == st,
                        onClick = { viewModel.selectStatus(if (state.selectedStatus == st) null else st) },
                        label = { Text(st.labelAr) },
                        modifier = Modifier.height(48.dp),
                      )
                    }
                  }
                }
              }

              if (!state.canSeeConfidential) {
                item {
                  SecurityNoticeCard(
                    icon = Icons.Outlined.Lock,
                    text = "الوثائق المصنّفة «سرية» ومرفقاتها وسجلاتها محجوبة عن دورك (${state.activeRole.arabicLabel()}) ومحصورة بالمدير والمعاون.",
                  )
                }
              }

              when (state.activeTab) {
                DigitalOfficeTab.CORRESPONDENCE -> {
                  val docs = state.correspondenceDocs
                  if (docs.isEmpty()) {
                    item { EmptyOfficeNotice("لا توجد مراسلات أو مذكرات مطابقة للفلتر الحالي.") }
                  } else {
                    items(docs, key = { it.id }) { doc ->
                      OfficeDocumentCard(
                        doc = doc,
                        logs = state.logsForDocument(doc.id),
                        todayIso = state.todayIso,
                        canUpdate = state.canUpdate,
                        canDelete = state.canDelete,
                        allowedNextStatuses = OfficeWorkflowRules.allowedNextStatuses(doc.status, state.activeRole),
                        onTransitionClick = { transitionTargetDoc = doc },
                        onAssignClick = { assignTargetDoc = doc },
                        onAttachClick = { attachTargetDoc = doc },
                        onDeleteDraftClick = { viewModel.deleteDraftDocument(doc.id) },
                      )
                    }
                  }
                }
                DigitalOfficeTab.CIRCULARS -> {
                  val docs = state.circularDocs
                  if (docs.isEmpty()) {
                    item { EmptyOfficeNotice("لا توجد تعاميم داخلية أو قرارات إدارية مطابقة.") }
                  } else {
                    items(docs, key = { it.id }) { doc ->
                      OfficeDocumentCard(
                        doc = doc,
                        logs = state.logsForDocument(doc.id),
                        todayIso = state.todayIso,
                        canUpdate = state.canUpdate,
                        canDelete = state.canDelete,
                        allowedNextStatuses = OfficeWorkflowRules.allowedNextStatuses(doc.status, state.activeRole),
                        onTransitionClick = { transitionTargetDoc = doc },
                        onAssignClick = { assignTargetDoc = doc },
                        onAttachClick = { attachTargetDoc = doc },
                        onDeleteDraftClick = { viewModel.deleteDraftDocument(doc.id) },
                      )
                    }
                  }
                }
                DigitalOfficeTab.ATTACHMENTS_ARCHIVE -> {
                  item {
                    SectionHeader(
                      title = "سجل المرفقات الوصفية (${state.filteredAttachments.size})",
                      subtitle = "بيانات مرجعية محلية فقط بدون رفع سحابي أو صلاحيات تخزين واسعة.",
                    )
                  }
                  if (state.filteredAttachments.isEmpty()) {
                    item { EmptyOfficeNotice("لا توجد مرفقات مسجلة مطابقة للبحث.") }
                  } else {
                    items(state.filteredAttachments, key = { it.id }) { att ->
                      OfficeAttachmentRow(att)
                    }
                  }
                  item {
                    SectionHeader(
                      title = "الأرشيف (${state.archivedDocs.size})",
                      subtitle = "الوثائق المؤرشفة محفوظة للسجل الإداري ولا تُحذف نهائياً.",
                    )
                  }
                  if (state.archivedDocs.isEmpty()) {
                    item { EmptyOfficeNotice("لا توجد وثائق مؤرشفة حالياً.") }
                  } else {
                    items(state.archivedDocs, key = { it.id }) { doc ->
                      OfficeDocumentCard(
                        doc = doc,
                        logs = state.logsForDocument(doc.id),
                        todayIso = state.todayIso,
                        canUpdate = state.canUpdate,
                        canDelete = false,
                        allowedNextStatuses = OfficeWorkflowRules.allowedNextStatuses(doc.status, state.activeRole),
                        onTransitionClick = { transitionTargetDoc = doc },
                        onAssignClick = { assignTargetDoc = doc },
                        onAttachClick = { attachTargetDoc = doc },
                        onDeleteDraftClick = {},
                      )
                    }
                  }
                }
              }
              item { Spacer(Modifier.height(72.dp)) }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfficeDocumentCard(
  doc: OfficeDocumentModel,
  logs: List<OfficeWorkflowLogModel>,
  todayIso: String,
  canUpdate: Boolean,
  canDelete: Boolean,
  allowedNextStatuses: List<OfficeDocumentStatus>,
  onTransitionClick: () -> Unit,
  onAssignClick: () -> Unit,
  onAttachClick: () -> Unit,
  onDeleteDraftClick: () -> Unit,
) {
  var showLogs by remember { mutableStateOf(false) }
  val isOverdue = !doc.isArchived &&
    doc.status !in setOf(OfficeDocumentStatus.CLOSED, OfficeDocumentStatus.DISPATCHED, OfficeDocumentStatus.ARCHIVED) &&
    doc.dueDateIso != null && doc.dueDateIso < todayIso

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(
      width = 1.dp,
      color = if (isOverdue) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
      else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier.fillMaxWidth().testTag("office_doc_card_${doc.referenceNumber}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = doc.referenceNumber,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (doc.isConfidential) {
            RoleBadgePill(
              label = "سري",
              containerColor = MaterialTheme.colorScheme.errorContainer,
              contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
          if (isOverdue) {
            RoleBadgePill(
              label = "متأخرة",
              containerColor = MaterialTheme.colorScheme.errorContainer,
              contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
          RoleBadgePill(doc.status.labelAr)
        }
      }

      Text(doc.subject, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      if (doc.body.isNotBlank()) {
        Text(doc.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }

      FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${doc.documentType.labelAr} • ${doc.counterparty}", style = MaterialTheme.typography.bodySmall)
        Text("الأولوية: ${doc.priority.labelAr}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("التاريخ: ${doc.documentDateIso}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        doc.dueDateIso?.let {
          Text("المتابعة: $it", style = MaterialTheme.typography.bodySmall, color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("المحالة إليه: ${doc.assignedName ?: "غير محالة"}", style = MaterialTheme.typography.bodySmall)
        Text("المرفقات: ${doc.attachmentsCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        if (doc.isDemoData) {
          RoleBadgePill(
            label = "تجريبي",
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          )
        }
      }

      HorizontalDivider()

      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (canUpdate && allowedNextStatuses.isNotEmpty()) {
          TextButton(onClick = onTransitionClick, modifier = Modifier.height(48.dp)) {
            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("تحديث الحالة")
          }
        }
        if (canUpdate) {
          TextButton(onClick = onAssignClick, modifier = Modifier.height(48.dp)) {
            Icon(Icons.Outlined.PersonAddAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("إحالة")
          }
          TextButton(onClick = onAttachClick, modifier = Modifier.height(48.dp)) {
            Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("مرفق")
          }
        }
        TextButton(onClick = { showLogs = !showLogs }, modifier = Modifier.height(48.dp)) {
          Text(if (showLogs) "إخفاء السجل" else "سجل الإجراءات (${logs.size})")
        }
        if (canDelete && doc.status == OfficeDocumentStatus.DRAFT && doc.attachmentsCount == 0) {
          TextButton(onClick = onDeleteDraftClick, modifier = Modifier.height(48.dp)) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            Text("حذف المسودة", color = MaterialTheme.colorScheme.error)
          }
        }
      }

      if (showLogs && logs.isNotEmpty()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          logs.forEach { log ->
            Text(
              "• [${log.actionType.labelAr}] ${log.noteAr} (${log.actorRole.arabicLabel()})",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OfficeAttachmentRow(att: OfficeAttachmentModel) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(Icons.Outlined.AttachFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(att.fileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
        Text("${att.documentRef} — ${att.documentSubject}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${att.storageRefNote} • ${att.addedByRole.arabicLabel()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      RoleBadgePill("${att.mimeLabel} • ${att.sizeKb}KB")
    }
  }
}

@Composable
private fun EmptyOfficeNotice(text: String) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(16.dp),
    )
  }
}
