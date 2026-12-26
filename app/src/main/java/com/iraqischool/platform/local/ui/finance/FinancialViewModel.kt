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
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.security.LocalPermissionPolicy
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
      ) { school, session -> school to session }
        .flatMapLatest { (school, session) ->
          val role = session.activeRole
          val profileId = session.activeProfileId ?: ""
          combine(
            foundationRepository.observeAcademicYears(school.id),
            financialRepository.observeFinancialSnapshot(school.id, role),
            foundationRepository.observeRoleProfiles(school.id),
          ) { years, finRes, profiles ->
            val snap = (finRes as? LocalRepositoryResult.Success)?.data
            val denied = (finRes as? LocalRepositoryResult.Denied)?.decision?.reasonAr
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
              billingStudents = b.billingStudents,
              categories = b.categories,
              invoices = b.invoices,
              vouchers = b.vouchers,
              report = b.report,
              deniedMessageAr = b.deniedAr,
            )
          }
        }
    }
  }

  fun selectTab(tab: FinancialTab) = _uiState.update { it.copy(activeTab = tab) }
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
