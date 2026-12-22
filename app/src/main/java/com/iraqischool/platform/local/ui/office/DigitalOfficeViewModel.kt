package com.iraqischool.platform.local.ui.office

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.DigitalOfficeRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.OfficeAttachmentModel
import com.iraqischool.platform.local.model.OfficeDocumentModel
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficePriority
import com.iraqischool.platform.local.model.OfficeWorkflowLogModel
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAppContainer
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.UserFeedbackBanner
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DigitalOfficeTab(val labelAr: String, val testTag: String) {
  CORRESPONDENCE("المعاملات والمراسلات", "office_tab_correspondence"),
  CIRCULARS("التعاميم والقرارات", "office_tab_circulars"),
  ATTACHMENTS_ARCHIVE("المرفقات والأرشيف", "office_tab_archive"),
}

data class DigitalOfficeUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val todayIso: String = CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()),
  val activeTab: DigitalOfficeTab = DigitalOfficeTab.CORRESPONDENCE,
  val searchQuery: String = "",
  val selectedStatus: OfficeDocumentStatus? = null,
  val selectedType: OfficeDocumentType? = null,
  val academicYears: List<LocalAcademicYear> = emptyList(),
  val staffProfiles: List<LocalRoleProfile> = emptyList(),
  val documents: List<OfficeDocumentModel> = emptyList(),
  val attachments: List<OfficeAttachmentModel> = emptyList(),
  val workflowLogs: List<OfficeWorkflowLogModel> = emptyList(),
  val deniedMessageAr: String? = null,
  val banner: UserFeedbackBanner? = null,
) {
  val canCreate: Boolean
    get() = LocalPermissionPolicy.isAllowed(activeRole, SchoolModule.DIGITAL_OFFICE, ModuleAction.CREATE)

  val canUpdate: Boolean
    get() = LocalPermissionPolicy.isAllowed(activeRole, SchoolModule.DIGITAL_OFFICE, ModuleAction.UPDATE)

  val canDelete: Boolean
    get() = LocalPermissionPolicy.isAllowed(activeRole, SchoolModule.DIGITAL_OFFICE, ModuleAction.DELETE)

  val canSeeConfidential: Boolean
    get() = activeRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)

  val correspondenceDocs: List<OfficeDocumentModel>
    get() = filterDocs(
      documents.filter {
        !it.isArchived && it.status != OfficeDocumentStatus.ARCHIVED &&
          it.documentType in setOf(OfficeDocumentType.INCOMING, OfficeDocumentType.OUTGOING, OfficeDocumentType.MEMO)
      },
    )

  val circularDocs: List<OfficeDocumentModel>
    get() = filterDocs(
      documents.filter {
        !it.isArchived && it.status != OfficeDocumentStatus.ARCHIVED &&
          it.documentType in setOf(OfficeDocumentType.CIRCULAR, OfficeDocumentType.DECISION)
      },
    )

  val archivedDocs: List<OfficeDocumentModel>
    get() = filterDocs(
      documents.filter { it.isArchived || it.status == OfficeDocumentStatus.ARCHIVED },
    )

  val filteredAttachments: List<OfficeAttachmentModel>
    get() {
      val q = searchQuery.trim()
      if (q.isEmpty()) return attachments
      return attachments.filter {
        it.fileName.contains(q, ignoreCase = true) ||
          it.documentRef.contains(q, ignoreCase = true) ||
          it.documentSubject.contains(q, ignoreCase = true) ||
          it.mimeLabel.contains(q, ignoreCase = true)
      }
    }

  fun logsForDocument(documentId: String): List<OfficeWorkflowLogModel> =
    workflowLogs.filter { it.documentId == documentId }.take(6)

  private fun filterDocs(source: List<OfficeDocumentModel>): List<OfficeDocumentModel> {
    val q = searchQuery.trim()
    return source.filter { d ->
      val matchStatus = selectedStatus == null || d.status == selectedStatus
      val matchType = selectedType == null || d.documentType == selectedType
      val matchQ = q.isEmpty() ||
        d.subject.contains(q, ignoreCase = true) ||
        d.referenceNumber.contains(q, ignoreCase = true) ||
        d.counterparty.contains(q, ignoreCase = true) ||
        (d.assignedName?.contains(q, ignoreCase = true) == true)
      matchStatus && matchType && matchQ
    }
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DigitalOfficeViewModel(
  private val foundationRepository: LocalSchoolFoundationRepository,
  private val officeRepository: DigitalOfficeRepository,
  private val sessionManager: LocalSessionManager,
  private val todayIsoProvider: () -> String = { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) },
) : ViewModel() {

  private val _uiState = MutableStateFlow(DigitalOfficeUiState(todayIso = todayIsoProvider()))
  val uiState: StateFlow<DigitalOfficeUiState> = _uiState.asStateFlow()

  init {
    observe()
  }

  private fun observe() {
    viewModelScope.launch {
      combine(
        foundationRepository.observePrimarySchool().filterNotNull(),
        sessionManager.sessionFlow,
      ) { school, session -> school to session }
        .flatMapLatest { (school, session) ->
          val role = session.activeRole
          val profileId = session.activeProfileId ?: ""
          combine(
            foundationRepository.observeAcademicYears(school.id),
            foundationRepository.observeRoleProfiles(school.id),
            officeRepository.observeOfficeSnapshot(school.id, role),
          ) { years, profiles, officeRes ->
            val snap = (officeRes as? LocalRepositoryResult.Success)?.data
            val denied = (officeRes as? LocalRepositoryResult.Denied)?.decision?.reasonAr
            ObservedOfficeBundle(
              schoolId = school.id,
              role = role,
              profileId = profileId.ifBlank { profiles.firstOrNull { it.role == role }?.id ?: "unknown" },
              years = years,
              profiles = profiles.filter { it.isActive },
              documents = snap?.documents.orEmpty(),
              attachments = snap?.attachments.orEmpty(),
              logs = snap?.workflowLogs.orEmpty(),
              deniedAr = denied,
            )
          }
        }
        .collect { b ->
          _uiState.update { current ->
            current.copy(
              isLoading = false,
              schoolId = b.schoolId,
              activeRole = b.role,
              activeProfileId = b.profileId,
              todayIso = todayIsoProvider(),
              academicYears = b.years,
              staffProfiles = b.profiles,
              documents = b.documents,
              attachments = b.attachments,
              workflowLogs = b.logs,
              deniedMessageAr = b.deniedAr,
            )
          }
        }
    }
  }

  fun selectTab(tab: DigitalOfficeTab) = _uiState.update { it.copy(activeTab = tab, selectedStatus = null) }
  fun updateSearch(query: String) = _uiState.update { it.copy(searchQuery = query) }
  fun selectStatus(status: OfficeDocumentStatus?) = _uiState.update { it.copy(selectedStatus = status) }
  fun selectType(type: OfficeDocumentType?) = _uiState.update { it.copy(selectedType = type) }
  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun createDocument(
    academicYearId: String,
    documentType: OfficeDocumentType,
    subject: String,
    body: String,
    counterparty: String,
    documentDateIso: String,
    dueDateIso: String?,
    priority: OfficePriority,
    assignedProfileId: String?,
    isConfidential: Boolean,
    referenceNumber: String?,
  ) = runMutation("تم إنشاء الوثيقة وإدراجها كمسودة في سجل المكتب الرقمي.") { s ->
    officeRepository.createDocument(
      schoolId = s.schoolId,
      actorRole = s.activeRole,
      actorProfileId = s.activeProfileId,
      academicYearId = academicYearId,
      documentType = documentType,
      subject = subject,
      body = body,
      counterparty = counterparty,
      documentDateIso = documentDateIso,
      dueDateIso = dueDateIso,
      priority = priority,
      assignedProfileId = assignedProfileId,
      isConfidential = isConfidential,
      initialReferenceNumber = referenceNumber,
    )
  }

  fun transitionStatus(
    documentId: String,
    targetStatus: OfficeDocumentStatus,
    noteAr: String,
  ) = runMutation("تم تحديث حالة المعاملة إلى «${targetStatus.labelAr}».") { s ->
    officeRepository.transitionDocumentStatus(
      schoolId = s.schoolId,
      actorRole = s.activeRole,
      actorProfileId = s.activeProfileId,
      documentId = documentId,
      targetStatus = targetStatus,
      noteAr = noteAr,
    )
  }

  fun assignDocument(
    documentId: String,
    assigneeProfileId: String,
    noteAr: String,
  ) = runMutation("تمت إحالة المعاملة إلى المسؤول المحدد.") { s ->
    officeRepository.assignDocument(
      schoolId = s.schoolId,
      actorRole = s.activeRole,
      actorProfileId = s.activeProfileId,
      documentId = documentId,
      assigneeProfileId = assigneeProfileId,
      noteAr = noteAr,
    )
  }

  fun addAttachmentMetadata(
    documentId: String,
    fileName: String,
    mimeLabel: String,
    storageRefNote: String,
    sizeKb: Int,
  ) = runMutation("تم تسجيل بيانات المرفق محلياً بنجاح.") { s ->
    officeRepository.addAttachmentMetadata(
      schoolId = s.schoolId,
      actorRole = s.activeRole,
      actorProfileId = s.activeProfileId,
      documentId = documentId,
      fileName = fileName,
      mimeLabel = mimeLabel,
      storageRefNote = storageRefNote,
      sizeKb = sizeKb,
    )
  }

  fun deleteDraftDocument(documentId: String) =
    runMutation("تم حذف المسودة من سجل المكتب الرقمي.") { s ->
      officeRepository.deleteDraftDocument(
        schoolId = s.schoolId,
        actorRole = s.activeRole,
        actorProfileId = s.activeProfileId,
        documentId = documentId,
      )
    }

  private fun <T> runMutation(
    successMsg: String,
    block: suspend (DigitalOfficeUiState) -> LocalRepositoryResult<T>,
  ) {
    val snap = _uiState.value
    if (snap.schoolId.isBlank()) return
    viewModelScope.launch {
      val banner = when (val res = block(snap)) {
        is LocalRepositoryResult.Success -> UserFeedbackBanner(successMsg, FeedbackTone.SUCCESS)
        is LocalRepositoryResult.Denied -> UserFeedbackBanner(res.decision.reasonAr, FeedbackTone.ERROR)
        is LocalRepositoryResult.ValidationError -> UserFeedbackBanner(res.messageAr, FeedbackTone.WARNING)
        is LocalRepositoryResult.NotFound -> UserFeedbackBanner(res.messageAr, FeedbackTone.WARNING)
        is LocalRepositoryResult.Failure -> UserFeedbackBanner(res.messageAr, FeedbackTone.ERROR)
      }
      _uiState.update { it.copy(banner = banner) }
    }
  }

  private data class ObservedOfficeBundle(
    val schoolId: String,
    val role: SchoolRole,
    val profileId: String,
    val years: List<LocalAcademicYear>,
    val profiles: List<LocalRoleProfile>,
    val documents: List<OfficeDocumentModel>,
    val attachments: List<OfficeAttachmentModel>,
    val logs: List<OfficeWorkflowLogModel>,
    val deniedAr: String?,
  )

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(DigitalOfficeViewModel::class.java)) {
        "Unsupported ViewModel class: ${modelClass.name}"
      }
      return DigitalOfficeViewModel(
        foundationRepository = container.foundationRepository,
        officeRepository = container.digitalOfficeRepository,
        sessionManager = container.sessionManager,
      ) as T
    }
  }
}
