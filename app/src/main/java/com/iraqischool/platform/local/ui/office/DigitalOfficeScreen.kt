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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.iraqischool.platform.local.ui.ConfirmDeleteDialog
import com.iraqischool.platform.local.ui.DeleteWarningTone
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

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
  var pendingDeleteDoc by remember { mutableStateOf<OfficeDocumentModel?>(null) }
  var deleteErrorAr by remember { mutableStateOf<String?>(null) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }
  val domain = IraqiThemeTokens.domainColors.adminFinance

  if (showCreateDialog) {
    val defaultType = if (state.activeTab == DigitalOfficeTab.CIRCULARS) OfficeDocumentType.CIRCULAR else OfficeDocumentType.INCOMING
    CreateOfficeDocumentDialog(
      defaultDateIso = state.todayIso,
      defaultType = defaultType,
      canCreateConfidential = state.canSeeConfidential,
      academicYears = state.academicYears,
      staffProfiles = state.staffProfiles,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showCreateDialog = false
          dialogErrorAr = null
        }
      },
      onConfirm = { yearId, type, subject, body, counterparty, dateIso, dueIso, priority, assigneeId, isConf, ref ->
        dialogErrorAr = null
        viewModel.createDocument(
          yearId,
          type,
          subject,
          body,
          counterparty,
          dateIso,
          dueIso,
          priority,
          assigneeId,
          isConf,
          ref,
          onSuccess = {
            showCreateDialog = false
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  transitionTargetDoc?.let { doc ->
    val allowedTargets = OfficeWorkflowRules.allowedNextStatuses(doc.status, state.activeRole)
    LaunchedEffect(doc.id, allowedTargets.isEmpty()) {
      if (allowedTargets.isEmpty()) {
        transitionTargetDoc = null
        dialogErrorAr = null
      }
    }
    if (allowedTargets.isNotEmpty()) {
      TransitionOfficeStatusDialog(
        document = doc,
        allowedTargets = allowedTargets,
        isSaving = state.isSaving,
        externalErrorAr = dialogErrorAr,
        onDismiss = {
          if (!state.isSaving) {
            transitionTargetDoc = null
            dialogErrorAr = null
          }
        },
        onConfirm = { target, note ->
          dialogErrorAr = null
          viewModel.transitionStatus(
            doc.id,
            target,
            note,
            onSuccess = {
              transitionTargetDoc = null
              dialogErrorAr = null
            },
            onFailure = { err -> dialogErrorAr = err },
          )
        },
      )
    }
  }

  assignTargetDoc?.let { doc ->
    AssignOfficeDocumentDialog(
      document = doc,
      staffProfiles = state.staffProfiles,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          assignTargetDoc = null
          dialogErrorAr = null
        }
      },
      onConfirm = { profileId, note ->
        dialogErrorAr = null
        viewModel.assignDocument(
          doc.id,
          profileId,
          note,
          onSuccess = {
            assignTargetDoc = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  attachTargetDoc?.let { doc ->
    AddOfficeAttachmentDialog(
      document = doc,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          attachTargetDoc = null
          dialogErrorAr = null
        }
      },
      onConfirm = { fileName, mime, refNote, sizeKb ->
        dialogErrorAr = null
        viewModel.addAttachmentMetadata(
          doc.id,
          fileName,
          mime,
          refNote,
          sizeKb,
          onSuccess = {
            attachTargetDoc = null
            dialogErrorAr = null
          },
          onFailure = { err -> dialogErrorAr = err },
        )
      },
    )
  }

  pendingDeleteDoc?.let { doc ->
    val logsCount = state.logsForDocument(doc.id).size
    ConfirmDeleteDialog(
      title = "تأكيد حذف مسودة المعاملة",
      recordTypeLabel = "مسودة معاملة (${doc.documentType.labelAr})",
      recordName = "${doc.referenceNumber} — ${doc.subject}",
      warningMessage = "حذف هذه المسودة سيزيل نهائياً الوثيقة وجميع سجلات مسار العمل (Workflow Logs) المرتبطة بها ($logsCount سجل). هذا الإجراء غير قابل للتراجع ولا يتوفر تراجع عنه.",
      isDeleting = state.isSaving,
      errorMessage = deleteErrorAr,
      warningTone = DeleteWarningTone.HIGH_IMPACT,
      confirmLabel = "حذف المسودة وسجلاتها",
      dialogTestTag = "office_delete_dialog",
      confirmButtonTestTag = "office_confirm_delete_button",
      cancelButtonTestTag = "office_cancel_delete_button",
      errorTestTag = "office_delete_error",
      onDismiss = {
        pendingDeleteDoc = null
        deleteErrorAr = null
      },
      onConfirm = {
        deleteErrorAr = null
        viewModel.deleteDraftDocument(
          documentId = doc.id,
          onSuccess = {
            pendingDeleteDoc = null
            deleteErrorAr = null
          },
          onFailure = { err -> deleteErrorAr = err },
        )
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
          onClick = { dialogErrorAr = null; showCreateDialog = true },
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
        state.isLoading -> StandardLoadingState(
          message = "جارٍ تحميل مكتب المدرسة الرقمي…",
          modifier = Modifier.align(Alignment.Center),
        )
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
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("office_denied_back"),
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
                  modifier = Modifier.heightIn(min = 48.dp).testTag(tab.testTag),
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
                  val hasFilters = state.searchQuery.isNotBlank() || state.selectedStatus != null
                  item {
                    DomainSectionHeader(
                      title = "المراسلات والمذكرات",
                      domainPalette = domain,
                      icon = Icons.Outlined.Description,
                      trailingCountLabel = "${docs.size} معاملة",
                    )
                  }
                  if (docs.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد مراسلات أو مذكرات مطابقة",
                        description = if (hasFilters) {
                          "جرّب مسح عبارة البحث أو عرض جميع حالات المعاملات."
                        } else {
                          "يمكنك تسجيل أول كتاب وارد أو صادر أو مذكرة داخلية."
                        },
                        icon = Icons.Outlined.Description,
                        domainPalette = domain,
                        actionLabel = when {
                          hasFilters -> "مسح التصفية"
                          state.canCreate -> "إنشاء معاملة جديدة"
                          else -> null
                        },
                        onActionClick = when {
                          hasFilters -> {
                            {
                              viewModel.updateSearch("")
                              viewModel.selectStatus(null)
                            }
                          }
                          state.canCreate -> {
                            { dialogErrorAr = null; showCreateDialog = true }
                          }
                          else -> null
                        },
                      )
                    }
                  } else {
                    items(docs, key = { it.id }) { doc ->
                      OfficeDocumentCard(
                        doc = doc,
                        logs = state.logsForDocument(doc.id),
                        todayIso = state.todayIso,
                        canUpdate = state.canUpdate,
                        canDelete = state.canDelete,
                        isBusy = state.isSaving,
                        allowedNextStatuses = OfficeWorkflowRules.allowedNextStatuses(doc.status, state.activeRole),
                        onTransitionClick = { dialogErrorAr = null; transitionTargetDoc = doc },
                        onAssignClick = { dialogErrorAr = null; assignTargetDoc = doc },
                        onAttachClick = { dialogErrorAr = null; attachTargetDoc = doc },
                        onDeleteDraftClick = {
                          deleteErrorAr = null
                          pendingDeleteDoc = doc
                        },
                      )
                    }
                  }
                }
                DigitalOfficeTab.CIRCULARS -> {
                  val docs = state.circularDocs
                  val hasFilters = state.searchQuery.isNotBlank() || state.selectedStatus != null
                  item {
                    DomainSectionHeader(
                      title = "التعاميم والقرارات الإدارية",
                      domainPalette = domain,
                      icon = Icons.Outlined.Campaign,
                      trailingCountLabel = "${docs.size} تعميم",
                    )
                  }
                  if (docs.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد تعاميم داخلية مطابقة",
                        description = if (hasFilters) {
                          "جرّب مسح البحث أو تغيير حالة التعميم المحددة."
                        } else {
                          "أصدر تعميماً إدارياً لتوثيقه ومشاركته مع الكادر."
                        },
                        icon = Icons.Outlined.Campaign,
                        domainPalette = domain,
                        actionLabel = when {
                          hasFilters -> "مسح التصفية"
                          state.canCreate -> "إنشاء تعميم جديد"
                          else -> null
                        },
                        onActionClick = when {
                          hasFilters -> {
                            {
                              viewModel.updateSearch("")
                              viewModel.selectStatus(null)
                            }
                          }
                          state.canCreate -> {
                            { dialogErrorAr = null; showCreateDialog = true }
                          }
                          else -> null
                        },
                      )
                    }
                  } else {
                    items(docs, key = { it.id }) { doc ->
                      OfficeDocumentCard(
                        doc = doc,
                        logs = state.logsForDocument(doc.id),
                        todayIso = state.todayIso,
                        canUpdate = state.canUpdate,
                        canDelete = state.canDelete,
                        isBusy = state.isSaving,
                        allowedNextStatuses = OfficeWorkflowRules.allowedNextStatuses(doc.status, state.activeRole),
                        onTransitionClick = { dialogErrorAr = null; transitionTargetDoc = doc },
                        onAssignClick = { dialogErrorAr = null; assignTargetDoc = doc },
                        onAttachClick = { dialogErrorAr = null; attachTargetDoc = doc },
                        onDeleteDraftClick = {
                          deleteErrorAr = null
                          pendingDeleteDoc = doc
                        },
                      )
                    }
                  }
                }
                DigitalOfficeTab.ATTACHMENTS_ARCHIVE -> {
                  val hasSearch = state.searchQuery.isNotBlank()
                  item {
                    DomainSectionHeader(
                      title = "سجل المرفقات الوصفية",
                      subtitle = "بيانات مرجعية محلية فقط بدون رفع سحابي أو صلاحيات تخزين واسعة.",
                      domainPalette = domain,
                      icon = Icons.Outlined.AttachFile,
                      trailingCountLabel = "${state.filteredAttachments.size} مرفق",
                    )
                  }
                  if (state.filteredAttachments.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد مرفقات مسجلة مطابقة",
                        description = if (hasSearch) {
                          "جرّب مسح عبارة البحث لعرض جميع المرفقات الوصفية."
                        } else {
                          "أضف بيانات المرفقات الوصفية مباشرة من بطاقة أي معاملة."
                        },
                        icon = Icons.Outlined.AttachFile,
                        domainPalette = domain,
                        actionLabel = if (hasSearch) "مسح البحث" else null,
                        onActionClick = if (hasSearch) {
                          { viewModel.updateSearch("") }
                        } else null,
                      )
                    }
                  } else {
                    items(state.filteredAttachments, key = { it.id }) { att ->
                      OfficeAttachmentRow(att)
                    }
                  }
                  item {
                    DomainSectionHeader(
                      title = "الأرشيف",
                      subtitle = "الوثائق المؤرشفة محفوظة للسجل الإداري ولا تُحذف نهائياً.",
                      domainPalette = domain,
                      icon = Icons.Outlined.Archive,
                      trailingCountLabel = "${state.archivedDocs.size} وثيقة",
                    )
                  }
                  if (state.archivedDocs.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد وثائق مؤرشفة حالياً",
                        description = if (hasSearch) {
                          "جرّب مسح عبارة البحث لعرض جميع الوثائق المؤرشفة."
                        } else {
                          "ستظهر هنا المعاملات بعد نقل حالتها إلى الأرشيف الإداري."
                        },
                        icon = Icons.Outlined.Archive,
                        domainPalette = domain,
                        actionLabel = if (hasSearch) "مسح البحث" else null,
                        onActionClick = if (hasSearch) {
                          { viewModel.updateSearch("") }
                        } else null,
                      )
                    }
                  } else {
                    items(state.archivedDocs, key = { it.id }) { doc ->
                      OfficeDocumentCard(
                        doc = doc,
                        logs = state.logsForDocument(doc.id),
                        todayIso = state.todayIso,
                        canUpdate = state.canUpdate,
                        canDelete = false,
                        isBusy = state.isSaving,
                        allowedNextStatuses = OfficeWorkflowRules.allowedNextStatuses(doc.status, state.activeRole),
                        onTransitionClick = { dialogErrorAr = null; transitionTargetDoc = doc },
                        onAssignClick = { dialogErrorAr = null; assignTargetDoc = doc },
                        onAttachClick = { dialogErrorAr = null; attachTargetDoc = doc },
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
  isBusy: Boolean,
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
          TextButton(
            onClick = onDeleteDraftClick,
            enabled = !isBusy,
            modifier = Modifier
              .height(48.dp)
              .testTag("delete_draft_${doc.referenceNumber}")
              .semantics { contentDescription = "حذف المسودة ${doc.referenceNumber}" },
          ) {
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
