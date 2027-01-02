package com.iraqischool.platform.local.ui.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentFinancialStatement
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAppContainer
import com.iraqischool.platform.local.ui.launchSafeMutation
import com.iraqischool.platform.local.ui.launchSafeObservation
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
import java.util.concurrent.atomic.AtomicBoolean

data class StudentFinancialStatementUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.ACCOUNTANT,
  val activeProfileId: String = "",
  val todayIso: String = CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()),
  val statement: StudentFinancialStatement? = null,
  val deniedMessageAr: String? = null,
  val notFoundMessageAr: String? = null,
  val isSaving: Boolean = false,
  val banner: UserFeedbackBanner? = null,
) {
  val canCreatePayment: Boolean
    get() = LocalPermissionPolicy.isAllowed(activeRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE) &&
      (statement?.canRecordPayments == true)
}

@OptIn(ExperimentalCoroutinesApi::class)
class StudentFinancialStatementViewModel(
  private val studentId: String,
  private val foundationRepository: LocalSchoolFoundationRepository,
  private val financialRepository: FinancialRepository,
  private val sessionManager: LocalSessionManager,
  private val todayIsoProvider: () -> String = { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) },
) : ViewModel() {

  private val _uiState = MutableStateFlow(StudentFinancialStatementUiState(todayIso = todayIsoProvider()))
  val uiState: StateFlow<StudentFinancialStatementUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)

  init {
    launchSafeObservation(
      operation = "student_financial_statement_observe",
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
            financialRepository.observeStudentFinancialStatement(school.id, role, studentId),
            foundationRepository.observeRoleProfiles(school.id),
          ) { res, profiles ->
            Triple(school.id, role to profileId.ifBlank { profiles.firstOrNull { it.role == role }?.id ?: "unknown" }, res)
          }
        }
        .collect { (schoolId, rolePair, res) ->
          val (role, profileId) = rolePair
          _uiState.update { current ->
            when (res) {
              is LocalRepositoryResult.Success -> current.copy(
                isLoading = false,
                schoolId = schoolId,
                activeRole = role,
                activeProfileId = profileId,
                todayIso = todayIsoProvider(),
                statement = res.data,
                deniedMessageAr = null,
                notFoundMessageAr = null,
              )
              is LocalRepositoryResult.Denied -> current.copy(
                isLoading = false,
                schoolId = schoolId,
                activeRole = role,
                activeProfileId = profileId,
                statement = null,
                deniedMessageAr = res.decision.reasonAr,
                notFoundMessageAr = null,
              )
              is LocalRepositoryResult.NotFound -> current.copy(
                isLoading = false,
                schoolId = schoolId,
                activeRole = role,
                activeProfileId = profileId,
                statement = null,
                deniedMessageAr = null,
                notFoundMessageAr = res.messageAr,
              )
              is LocalRepositoryResult.ValidationError -> current.copy(
                isLoading = false,
                banner = UserFeedbackBanner(res.messageAr, FeedbackTone.WARNING),
              )
              is LocalRepositoryResult.Failure -> current.copy(
                isLoading = false,
                banner = UserFeedbackBanner(res.messageAr, FeedbackTone.ERROR),
              )
            }
          }
        }
    }
  }

  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun recordPayment(
    invoiceId: String,
    amountIqd: Long,
    paymentMethod: PaymentMethod,
    transactionDateIso: String,
    partyName: String,
    referenceNote: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) {
    val snap = _uiState.value
    if (snap.schoolId.isBlank()) return
    launchSafeMutation(
      operation = "student_statement_record_payment",
      inFlightGuard = mutationGuard,
      successMessage = "تم تسجيل الدفعة وإصدار سند قبض معتمد.",
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { onSuccess() },
      onFailure = onFailure,
    ) {
      financialRepository.recordInvoicePayment(
        schoolId = snap.schoolId,
        actorRole = snap.activeRole,
        actorProfileId = snap.activeProfileId,
        invoiceId = invoiceId,
        amountIqd = amountIqd,
        paymentMethod = paymentMethod,
        transactionDateIso = transactionDateIso,
        partyName = partyName,
        referenceNote = referenceNote,
      )
    }
  }

  class Factory(
    private val container: LocalAppContainer,
    private val studentId: String,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(StudentFinancialStatementViewModel::class.java)) {
        "Unsupported ViewModel class: ${modelClass.name}"
      }
      return StudentFinancialStatementViewModel(
        studentId = studentId,
        foundationRepository = container.foundationRepository,
        financialRepository = container.financialRepository,
        sessionManager = container.sessionManager,
      ) as T
    }
  }
}
