package com.iraqischool.platform.local.ui.students

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.FinanceDao
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.repository.StudentAcademicProfileRepository
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileAccessResult
import com.iraqischool.platform.local.model.academicprofile.StudentAcademicProfileQuery
import com.iraqischool.platform.local.model.academicprofile.StudentAcademicProfileSnapshot
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.security.SchoolTypePolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAppContainer
import com.iraqischool.platform.local.ui.launchSafeObservation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

data class AcademicYearOption(
  val id: String,
  val label: String,
  val isCurrent: Boolean,
)

sealed interface StudentAcademicProfileUiState {
  data object Loading : StudentAcademicProfileUiState

  data class Ready(
    val snapshot: StudentAcademicProfileSnapshot,
    val availableYears: List<AcademicYearOption>,
    val selectedYearId: String,
    val canSelectAcademicYear: Boolean,
    val canOpenFinancialStatement: Boolean = false,
  ) : StudentAcademicProfileUiState

  data class Denied(val reasonAr: String) : StudentAcademicProfileUiState

  data class NotFound(val reasonAr: String) : StudentAcademicProfileUiState

  data class Conflict(
    val reasonAr: String,
    val conflictCount: Int,
  ) : StudentAcademicProfileUiState

  data class Error(val messageAr: String) : StudentAcademicProfileUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class StudentAcademicProfileViewModel(
  private val studentId: String,
  private val profileRepository: StudentAcademicProfileRepository,
  private val schoolDao: LocalSchoolDao,
  private val sessionManager: LocalSessionManager,
  initialAcademicYearId: String? = null,
  private val financeDao: FinanceDao? = null,
) : ViewModel() {

  private val selectedYearOverride = MutableStateFlow(initialAcademicYearId)
  private var activeRole: SchoolRole? = null

  private val _uiState = MutableStateFlow<StudentAcademicProfileUiState>(StudentAcademicProfileUiState.Loading)
  val uiState: StateFlow<StudentAcademicProfileUiState> = _uiState.asStateFlow()

  init {
    launchSafeObservation(
      operation = "student_academic_profile_observe",
      onError = { err ->
        _uiState.value = StudentAcademicProfileUiState.Error(err.userMessageAr)
      },
    ) {
      combine(
        sessionManager.sessionFlow,
        selectedYearOverride,
      ) { session, yearOverride ->
        session to yearOverride
      }.flatMapLatest { (session, yearOverride) ->
        activeRole = session.activeRole
        val schoolId = session.activeSchoolId
        if (schoolId.isNullOrBlank()) {
          return@flatMapLatest flowOf(
            StudentAcademicProfileUiState.Denied("لا توجد مدرسة نشطة لعرض الملف الأكاديمي."),
          )
        }
        val canSelectYear = session.activeRole in YEAR_SWITCHER_ROLES
        val roleCanViewFinance = LocalPermissionPolicy.canViewModule(session.activeRole, SchoolModule.FINANCIAL_MANAGEMENT)
        val financeAllowedFlow = if (roleCanViewFinance && financeDao != null) {
          combine(
            schoolDao.observeSchoolById(schoolId),
            financeDao.observeInvoices(schoolId),
          ) { schoolEntity, allInvoices ->
            val caps = schoolEntity?.let { SchoolTypePolicy.resolveOrNull(it.schoolType) }
            caps != null && (caps.studentInvoicesEnabled || allInvoices.any { it.studentId == studentId })
          }
        } else {
          flowOf(false)
        }
        combine(
          schoolDao.observeAcademicYears(schoolId),
          financeAllowedFlow,
        ) { years, canOpenFinance -> years to canOpenFinance }.flatMapLatest { (years, canOpenFinance) ->
          val currentYear = years.firstOrNull { it.isCurrent && !it.isArchived }
            ?: years.firstOrNull()
          val targetYearId = if (canSelectYear && !yearOverride.isNullOrBlank()) {
            yearOverride
          } else {
            currentYear?.id
          }
          if (targetYearId.isNullOrBlank()) {
            return@flatMapLatest flowOf(
              StudentAcademicProfileUiState.NotFound("لا يوجد عام دراسي نشط حالياً."),
            )
          }
          val yearOptions = if (canSelectYear) {
            years.map { AcademicYearOption(id = it.id, label = it.label, isCurrent = it.isCurrent && !it.isArchived) }
          } else {
            listOfNotNull(
              currentYear?.let {
                AcademicYearOption(id = it.id, label = it.label, isCurrent = it.isCurrent && !it.isArchived)
              },
            )
          }
          profileRepository.observeStudentProfile(
            StudentAcademicProfileQuery(
              schoolId = schoolId,
              studentId = studentId,
              academicYearId = targetYearId,
              actorRole = session.activeRole,
              actorProfileId = session.activeProfileId,
            ),
          ).flatMapLatest { result ->
            flowOf(
              when (result) {
                is AcademicProfileAccessResult.Success -> StudentAcademicProfileUiState.Ready(
                  snapshot = result.data,
                  availableYears = yearOptions,
                  selectedYearId = targetYearId,
                  canSelectAcademicYear = canSelectYear,
                  canOpenFinancialStatement = canOpenFinance,
                )
                is AcademicProfileAccessResult.Denied -> StudentAcademicProfileUiState.Denied(result.reasonAr)
                is AcademicProfileAccessResult.NotFound -> StudentAcademicProfileUiState.NotFound(result.reasonAr)
                is AcademicProfileAccessResult.Conflict -> StudentAcademicProfileUiState.Conflict(
                  reasonAr = result.reasonAr,
                  conflictCount = result.conflicts.size,
                )
              },
            )
          }
        }
      }.collect { state ->
        _uiState.value = state
      }
    }
  }

  /**
   * Switches the viewed academic year for leadership/ADMIN_STAFF only.
   * TEACHER is locked to the current active year (Decision E enforced in Repository too).
   */
  fun selectAcademicYear(yearId: String) {
    if (activeRole !in YEAR_SWITCHER_ROLES) return
    if (yearId.isBlank()) return
    selectedYearOverride.value = yearId
  }

  companion object {
    private val YEAR_SWITCHER_ROLES = setOf(
      SchoolRole.PRINCIPAL,
      SchoolRole.VICE_PRINCIPAL,
      SchoolRole.ADMIN_STAFF,
    )
  }

  class Factory(
    private val container: LocalAppContainer,
    private val studentId: String,
    private val initialAcademicYearId: String? = null,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      StudentAcademicProfileViewModel(
        studentId = studentId,
        profileRepository = container.studentAcademicProfileRepository,
        schoolDao = container.localDatabase.localSchoolDao(),
        sessionManager = container.sessionManager,
        initialAcademicYearId = initialAcademicYearId,
        financeDao = container.localDatabase.financeDao(),
      ) as T
  }
}
