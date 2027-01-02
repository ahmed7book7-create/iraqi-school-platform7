package com.iraqischool.platform.local.ui.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.BillingStudentOption
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.FinanceCategoryModel
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.FinancialReportSummary
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.HierarchicalFinancialOverviewSnapshot
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.security.SchoolCapabilities
import com.iraqischool.platform.local.security.SchoolTypePolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAppContainer
import com.iraqischool.platform.local.ui.launchSafeMutation
import com.iraqischool.platform.local.ui.launchSafeObservation
import com.iraqischool.platform.ui.UserFeedbackBanner
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

enum class FinancialTab(val labelAr: String, val testTag: String) {
  REPORT("التقرير والأرصدة", "fin_tab_report"),
  INVOICES("الفواتير والأقساط", "fin_tab_invoices"),
  VOUCHERS("السندات", "fin_tab_vouchers"),
  CATEGORIES("البنود", "fin_tab_categories"),
  HIERARCHICAL("التحصيل الهرمي", "fin_tab_hierarchical"),
}

enum class FinancialHierarchyMode {
  SCHOOL,
  GRADE,
  SECTION,
}

data class FinancialUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.ACCOUNTANT,
  val activeProfileId: String = "",
  val todayIso: String = CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()),
  val activeTab: FinancialTab = FinancialTab.REPORT,
  val searchQuery: String = "",
  val selectedInvoiceStatus: InvoiceStatus? = null,
  val selectedVoucherType: VoucherType? = null,
  val showArchived: Boolean = false,
  val academicYears: List<LocalAcademicYear> = emptyList(),
  val billingStudents: List<BillingStudentOption> = emptyList(),
  val categories: List<FinanceCategoryModel> = emptyList(),
  val invoices: List<StudentInvoiceModel> = emptyList(),
  val vouchers: List<FinancialVoucherModel> = emptyList(),
  val report: FinancialReportSummary = FinancialReportSummary(),
  val schoolType: SchoolType = SchoolType.PRIVATE,
  val capabilities: SchoolCapabilities = SchoolTypePolicy.capabilitiesFor(SchoolType.PRIVATE),
  val hasLegacyTuitionHistory: Boolean = false,
  val hierarchicalFinance: HierarchicalFinancialOverviewSnapshot? = null,
  val selectedFinYearId: String? = null,
  val finHierarchyMode: FinancialHierarchyMode = FinancialHierarchyMode.SCHOOL,
  val selectedFinGradeId: String? = null,
  val selectedFinSectionId: String? = null,
  val deniedMessageAr: String? = null,
  val isSaving: Boolean = false,
  val banner: UserFeedbackBanner? = null,
) {
  val canCreate: Boolean
    get() = LocalPermissionPolicy.isAllowed(activeRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE)

  val canUpdate: Boolean
    get() = LocalPermissionPolicy.isAllowed(activeRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.UPDATE)

  val canArchive: Boolean
    get() = LocalPermissionPolicy.isAllowed(activeRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.ARCHIVE)

  val isGovernmentLegacyArchive: Boolean
    get() = !capabilities.studentInvoicesEnabled && hasLegacyTuitionHistory

  val visibleTabs: List<FinancialTab>
    get() = when {
      capabilities.tuitionReportsEnabled -> listOf(
        FinancialTab.REPORT,
        FinancialTab.HIERARCHICAL,
        FinancialTab.INVOICES,
        FinancialTab.VOUCHERS,
        FinancialTab.CATEGORIES,
      )
      capabilities.studentInvoicesEnabled || hasLegacyTuitionHistory -> listOf(
        FinancialTab.REPORT,
        FinancialTab.INVOICES,
        FinancialTab.VOUCHERS,
        FinancialTab.CATEGORIES,
      )
      else -> listOf(
        FinancialTab.REPORT,
        FinancialTab.VOUCHERS,
        FinancialTab.CATEGORIES,
      )
    }

  val canCancelInvoice: Boolean
    get() = if (capabilities.studentInvoicesEnabled) canUpdate else activeRole == SchoolRole.PRINCIPAL

  val filteredInvoices: List<StudentInvoiceModel>
    get() {
      val q = searchQuery.trim()
      return invoices.filter { inv ->
        val matchesArch = showArchived || !inv.isArchived
        val matchesStatus = selectedInvoiceStatus == null || inv.status == selectedInvoiceStatus
        val matchesQ = q.isEmpty() ||
          inv.title.contains(q, ignoreCase = true) ||
          inv.invoiceNumber.contains(q, ignoreCase = true) ||
          inv.studentName.contains(q, ignoreCase = true)
        matchesArch && matchesStatus && matchesQ
      }
    }

  val filteredVouchers: List<FinancialVoucherModel>
    get() {
      val q = searchQuery.trim()
      return vouchers.filter { v ->
        val matchesArch = showArchived || !v.isArchived
        val matchesType = selectedVoucherType == null || v.voucherType == selectedVoucherType
        val matchesQ = q.isEmpty() ||
          v.voucherNumber.contains(q, ignoreCase = true) ||
          v.partyName.contains(q, ignoreCase = true) ||
          v.categoryNameAr.contains(q, ignoreCase = true) ||
          (v.studentName?.contains(q, ignoreCase = true) == true)
        matchesArch && matchesType && matchesQ
      }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class FinancialViewModel(
  private val foundationRepository: LocalSchoolFoundationRepository,
  private val financialRepository: FinancialRepository,
  private val sessionManager: LocalSessionManager,
  private val todayIsoProvider: () -> String = { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) },
) : ViewModel() {

  private val _uiState = MutableStateFlow(FinancialUiState(todayIso = todayIsoProvider()))
  val uiState: StateFlow<FinancialUiState> = _uiState.asStateFlow()
  private val selectedFinYearIdFlow = MutableStateFlow<String?>(null)
  private val mutationGuard = AtomicBoolean(false)

  init {
    observe()
  }

  private fun observe() {
    launchSafeObservation(
      operation = "finance_observe",
      onError = { err ->
        _uiState.update { it.copy(isLoading = false, banner = UserFeedbackBanner(err.userMessageAr, err.tone)) }
      },
    ) {
      combine(
        foundationRepository.observePrimarySchool().filterNotNull(),
        sessionManager.sessionFlow,
        selectedFinYearIdFlow,
      ) { school, session, yearId -> Triple(school, session, yearId) }
        .flatMapLatest { (school, session, yearId) ->
          val role = session.activeRole
          val profileId = session.activeProfileId ?: ""
          combine(
            foundationRepository.observeAcademicYears(school.id),
            financialRepository.observeFinancialSnapshot(school.id, role),
            financialRepository.observeHierarchicalFinancialOverview(school.id, role, yearId),
            foundationRepository.observeRoleProfiles(school.id),
          ) { years, finRes, hierRes, profiles ->
            val snap = (finRes as? LocalRepositoryResult.Success)?.data
            val hierSnap = (hierRes as? LocalRepositoryResult.Success)?.data
            val denied = (finRes as? LocalRepositoryResult.Denied)?.decision?.reasonAr
              ?: (hierRes as? LocalRepositoryResult.Denied)?.decision?.reasonAr
            val resolvedSchoolType = snap?.schoolType ?: school.schoolType
            val resolvedCaps = snap?.capabilities ?: SchoolTypePolicy.capabilitiesFor(resolvedSchoolType)
            ObservedFinanceBundle(
              schoolId = school.id,
              role = role,
              profileId = profileId.ifBlank { profiles.firstOrNull { it.role == role }?.id ?: "unknown" },
              years = years,
              billingStudents = snap?.billingStudents.orEmpty(),
              categories = snap?.categories.orEmpty(),
              invoices = snap?.invoices.orEmpty(),
              vouchers = snap?.vouchers.orEmpty(),
              report = snap?.report ?: FinancialReportSummary(),
              hierarchicalFinance = hierSnap,
              selectedFinYearId = yearId,
              schoolType = resolvedSchoolType,
              capabilities = resolvedCaps,
              hasLegacyTuitionHistory = snap?.hasLegacyTuitionHistory ?: false,
              deniedAr = denied,
            )
          }
        }
        .collect { b ->
          _uiState.update { current ->
            val scopeChanged = current.schoolId.isNotBlank() &&
              (current.schoolId != b.schoolId || current.activeRole != b.role)
            val hier = b.hierarchicalFinance
            val validGradeId = if (scopeChanged) null else current.selectedFinGradeId?.takeIf { gid ->
              hier?.grades?.any { it.gradeLevelId == gid } == true
            }
            val validSectionId = if (scopeChanged || validGradeId == null) null else current.selectedFinSectionId?.takeIf { sid ->
              hier?.grades?.firstOrNull { it.gradeLevelId == validGradeId }?.sections?.any { it.sectionId == sid } == true
            }
            val validMode = when {
              scopeChanged -> FinancialHierarchyMode.SCHOOL
              current.finHierarchyMode == FinancialHierarchyMode.SECTION && validSectionId != null -> FinancialHierarchyMode.SECTION
              current.finHierarchyMode != FinancialHierarchyMode.SCHOOL && validGradeId != null -> FinancialHierarchyMode.GRADE
              else -> FinancialHierarchyMode.SCHOOL
            }
            val updated = current.copy(
              isLoading = false,
              schoolId = b.schoolId,
              activeRole = b.role,
              activeProfileId = b.profileId,
              todayIso = todayIsoProvider(),
              academicYears = b.years,
              billingStudents = b.billingStudents,
              categories = b.categories,
              invoices = b.invoices,
              vouchers = b.vouchers,
              report = b.report,
              hierarchicalFinance = hier,
              selectedFinYearId = b.selectedFinYearId,
              finHierarchyMode = validMode,
              selectedFinGradeId = validGradeId,
              selectedFinSectionId = validSectionId,
              schoolType = b.schoolType,
              capabilities = b.capabilities,
              hasLegacyTuitionHistory = b.hasLegacyTuitionHistory,
              deniedMessageAr = b.deniedAr,
            )
            if (updated.activeTab !in updated.visibleTabs) {
              updated.copy(activeTab = FinancialTab.REPORT)
            } else {
              updated
            }
          }
        }
    }
  }

  fun selectTab(tab: FinancialTab) = _uiState.update { current ->
    val target = if (tab in current.visibleTabs) tab else FinancialTab.REPORT
    current.copy(activeTab = target)
  }

  fun openHierarchicalOverview() = _uiState.update { current ->
    if (FinancialTab.HIERARCHICAL in current.visibleTabs) {
      current.copy(activeTab = FinancialTab.HIERARCHICAL)
    } else {
      current
    }
  }

  fun selectFinAcademicYear(yearId: String?) {
    selectedFinYearIdFlow.value = yearId
    _uiState.update { current ->
      current.copy(
        selectedFinYearId = yearId,
        finHierarchyMode = FinancialHierarchyMode.SCHOOL,
        selectedFinGradeId = null,
        selectedFinSectionId = null,
      )
    }
  }

  fun drillIntoFinGrade(gradeId: String) = _uiState.update { current ->
    current.copy(
      finHierarchyMode = FinancialHierarchyMode.GRADE,
      selectedFinGradeId = gradeId,
      selectedFinSectionId = null,
    )
  }

  fun drillIntoFinSection(sectionId: String) = _uiState.update { current ->
    val resolvedGradeId = current.hierarchicalFinance
      ?.grades
      ?.firstOrNull { g -> g.sections.any { it.sectionId == sectionId } }
      ?.gradeLevelId
      ?: current.selectedFinGradeId
    current.copy(
      finHierarchyMode = FinancialHierarchyMode.SECTION,
      selectedFinGradeId = resolvedGradeId,
      selectedFinSectionId = sectionId,
    )
  }

  fun openFinSchoolOverview() = _uiState.update { current ->
    current.copy(
      finHierarchyMode = FinancialHierarchyMode.SCHOOL,
      selectedFinGradeId = null,
      selectedFinSectionId = null,
    )
  }

  fun navigateFinHierarchyUp(): Boolean {
    val current = _uiState.value
    if (current.activeTab != FinancialTab.HIERARCHICAL) return false
    return when (current.finHierarchyMode) {
      FinancialHierarchyMode.SECTION -> {
        _uiState.update {
          it.copy(
            finHierarchyMode = if (it.selectedFinGradeId != null) FinancialHierarchyMode.GRADE else FinancialHierarchyMode.SCHOOL,
            selectedFinSectionId = null,
          )
        }
        true
      }
      FinancialHierarchyMode.GRADE -> {
        openFinSchoolOverview()
        true
      }
      FinancialHierarchyMode.SCHOOL -> false
    }
  }

  fun selectTabById(tabId: String?) {
    if (tabId.isNullOrBlank()) return
    _uiState.update { current ->
      val matched = current.visibleTabs.firstOrNull { it.testTag == tabId }
      if (matched != null) current.copy(activeTab = matched) else current
    }
  }

  fun updateSearch(query: String) = _uiState.update { it.copy(searchQuery = query) }
  fun selectInvoiceStatus(status: InvoiceStatus?) = _uiState.update { it.copy(selectedInvoiceStatus = status) }
  fun selectVoucherType(type: VoucherType?) = _uiState.update { it.copy(selectedVoucherType = type) }
  fun toggleShowArchived(show: Boolean) = _uiState.update { it.copy(showArchived = show) }
  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun createCategory(
    code: String,
    nameAr: String,
    type: FinanceCategoryType,
    description: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تمت إضافة البند المالي بنجاح.", onSuccess, onFailure) { s ->
    financialRepository.createCategory(s.schoolId, s.activeRole, s.activeProfileId, code, nameAr, type, description)
  }

  fun createInvoice(
    academicYearId: String,
    studentId: String,
    categoryId: String,
    title: String,
    dueDateIso: String,
    grossAmountIqd: Long,
    discountIqd: Long,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم إصدار فاتورة القسط بنجاح.", onSuccess, onFailure) { s ->
    financialRepository.createInvoice(
      s.schoolId, s.activeRole, s.activeProfileId,
      academicYearId, studentId, categoryId, title, dueDateIso, grossAmountIqd, discountIqd,
    )
  }

  fun recordPayment(
    invoiceId: String,
    amountIqd: Long,
    paymentMethod: PaymentMethod,
    transactionDateIso: String,
    partyName: String,
    referenceNote: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم تسجيل الدفعة وإصدار سند قبض معتمد.", onSuccess, onFailure) { s ->
    financialRepository.recordInvoicePayment(
      s.schoolId, s.activeRole, s.activeProfileId,
      invoiceId, amountIqd, paymentMethod, transactionDateIso, partyName, referenceNote,
    )
  }

  fun createGeneralVoucher(
    academicYearId: String,
    voucherType: VoucherType,
    categoryId: String,
    partyName: String,
    amountIqd: Long,
    paymentMethod: PaymentMethod,
    transactionDateIso: String,
    referenceNote: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم اعتماد ${voucherType.labelAr} وترحيله إلى الدفتر.", onSuccess, onFailure) { s ->
    financialRepository.createGeneralVoucher(
      s.schoolId, s.activeRole, s.activeProfileId,
      academicYearId, voucherType, categoryId, partyName, amountIqd, paymentMethod, transactionDateIso, referenceNote,
    )
  }

  fun reverseVoucher(
    voucherId: String,
    reasonAr: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم إنشاء القيد العكسي الموثق وتحديث الأرصدة.", onSuccess, onFailure) { s ->
    financialRepository.reverseVoucher(s.schoolId, s.activeRole, s.activeProfileId, voucherId, reasonAr)
  }

  fun attemptDeleteVoucher(voucherId: String) =
    runMutation("تمت العملية.") { s ->
      financialRepository.attemptDeleteVoucher(s.schoolId, s.activeRole, s.activeProfileId, voucherId)
    }

  fun cancelInvoice(
    invoiceId: String,
    reasonAr: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم إلغاء الفاتورة وتوثيق السبب.", onSuccess, onFailure) { s ->
    financialRepository.cancelInvoice(s.schoolId, s.activeRole, s.activeProfileId, invoiceId, reasonAr)
  }

  fun setInvoiceArchived(invoiceId: String, archived: Boolean) =
    runMutation(if (archived) "تمت أرشفة الفاتورة." else "تمت استعادة الفاتورة.") { s ->
      financialRepository.setInvoiceArchived(s.schoolId, s.activeRole, s.activeProfileId, invoiceId, archived)
    }

  fun setVoucherArchived(voucherId: String, archived: Boolean) =
    runMutation(if (archived) "تمت أرشفة السند." else "تمت استعادة السند.") { s ->
      financialRepository.setVoucherArchived(s.schoolId, s.activeRole, s.activeProfileId, voucherId, archived)
    }

  private fun <T> runMutation(
    successMsg: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
    block: suspend (FinancialUiState) -> LocalRepositoryResult<T>,
  ) {
    val snap = _uiState.value
    if (snap.schoolId.isBlank()) return
    launchSafeMutation(
      operation = "finance_mutation",
      inFlightGuard = mutationGuard,
      successMessage = successMsg,
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { onSuccess() },
      onFailure = onFailure,
    ) {
      block(snap)
    }
  }

  private data class ObservedFinanceBundle(
    val schoolId: String,
    val role: SchoolRole,
    val profileId: String,
    val years: List<LocalAcademicYear>,
    val billingStudents: List<BillingStudentOption>,
    val categories: List<FinanceCategoryModel>,
    val invoices: List<StudentInvoiceModel>,
    val vouchers: List<FinancialVoucherModel>,
    val report: FinancialReportSummary,
    val hierarchicalFinance: HierarchicalFinancialOverviewSnapshot?,
    val selectedFinYearId: String?,
    val schoolType: SchoolType,
    val capabilities: SchoolCapabilities,
    val hasLegacyTuitionHistory: Boolean,
    val deniedAr: String?,
  )

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(FinancialViewModel::class.java)) {
        "Unsupported ViewModel class: ${modelClass.name}"
      }
      return FinancialViewModel(
        foundationRepository = container.foundationRepository,
        financialRepository = container.financialRepository,
        sessionManager = container.sessionManager,
      ) as T
    }
  }
}
