package com.iraqischool.platform.local.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.LocalAuditEntry
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.LocalSeedStatus
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.UserFeedbackBanner
import com.iraqischool.platform.ui.arabicLabel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LocalFoundationUiState(
  val isLoading: Boolean = true,
  val demoDisclaimerAr: String = LocalSessionManager.DEMO_MODE_DISCLAIMER_AR,
  val school: LocalSchoolInfo? = null,
  val academicYears: List<LocalAcademicYear> = emptyList(),
  val roleProfiles: List<LocalRoleProfile> = emptyList(),
  val activeSession: LocalSessionSnapshot = LocalSessionSnapshot(),
  val auditLogs: List<LocalAuditEntry> = emptyList(),
  val seedStatus: LocalSeedStatus? = null,
  val lastSeedInsertedNow: Boolean = false,
  val isSwitchingRole: Boolean = false,
  val banner: UserFeedbackBanner? = null,
) {
  val activeProfile: LocalRoleProfile?
    get() = roleProfiles.firstOrNull { it.role == activeSession.activeRole }
}

/**
 * Dedicated ViewModel for the P2.1 Local-First Foundation shell.
 * Strictly separate from [com.iraqischool.platform.ui.MainViewModel].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocalFoundationViewModel(
  private val repository: LocalSchoolFoundationRepository,
  private val sessionManager: LocalSessionManager,
  private val p22AcademicSeeder: com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder? = null,
  private val p23RecordsSeeder: com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder? = null,
  private val p24CalendarTasksSeeder: com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder? = null,
  private val p25DemoSeeder: com.iraqischool.platform.local.data.seed.P25DemoSeeder? = null,
  private val p26DemoSeeder: com.iraqischool.platform.local.data.seed.P26DemoSeeder? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(LocalFoundationUiState())
  val uiState: StateFlow<LocalFoundationUiState> = _uiState.asStateFlow()

  init {
    bootstrapAndObserve()
  }

  private fun bootstrapAndObserve() {
    viewModelScope.launch {
      try {
        val seedResult = repository.ensureDemoSchoolSeeded()
        p22AcademicSeeder?.ensureSeeded(seedResult.schoolId)
        p23RecordsSeeder?.ensureSeeded(seedResult.schoolId)
        p24CalendarTasksSeeder?.ensureSeeded(seedResult.schoolId)
        p25DemoSeeder?.ensureSeeded(seedResult.schoolId)
        p26DemoSeeder?.ensureSeeded(seedResult.schoolId)
        sessionManager.initializeIfMissing(
          schoolId = seedResult.schoolId,
          defaultProfileId = seedResult.defaultPrincipalProfileId,
        )
        _uiState.update { it.copy(lastSeedInsertedNow = seedResult.insertedNow) }

        val schoolFlow = repository.observePrimarySchool().filterNotNull()
        val combinedFlow = schoolFlow.flatMapLatest { school ->
          combine(
            repository.observeAcademicYears(school.id),
            repository.observeRoleProfiles(school.id),
            sessionManager.sessionFlow,
            repository.observeRecentAuditLogs(school.id),
            repository.observeLatestSeedStatus(),
          ) { years, profiles, session, logs, seedStatus ->
            FoundationSnapshot(school, years, profiles, session, logs, seedStatus)
          }
        }

        combinedFlow.collect { snap ->
          _uiState.update { current ->
            current.copy(
              isLoading = false,
              school = snap.school,
              academicYears = snap.years,
              roleProfiles = snap.profiles,
              activeSession = snap.session,
              auditLogs = snap.logs,
              seedStatus = snap.seedStatus,
            )
          }
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            isLoading = false,
            banner = UserFeedbackBanner(
              message = "تعذرت تهيئة قاعدة البيانات المحلية: ${e.message ?: e.javaClass.simpleName}",
              tone = FeedbackTone.ERROR,
            ),
          )
        }
      }
    }
  }

  fun switchRole(role: SchoolRole) {
    val state = _uiState.value
    val school = state.school ?: return
    val previousRole = state.activeSession.activeRole
    if (previousRole == role) return

    viewModelScope.launch {
      _uiState.update { it.copy(isSwitchingRole = true) }
      val targetProfile = repository.getProfileForRole(school.id, role)
      val profileId = targetProfile?.id ?: "profile_demo_${role.name.lowercase()}"
      sessionManager.switchRole(
        role = role,
        profileId = profileId,
        schoolId = school.id,
      )
      repository.recordRoleSwitch(
        schoolId = school.id,
        previousRole = previousRole,
        nextRole = role,
        nextProfileId = profileId,
      )
      _uiState.update {
        it.copy(
          isSwitchingRole = false,
          banner = UserFeedbackBanner(
            message = "تم التبديل إلى دور «${role.arabicLabel()}» مع الحفاظ الكامل على بيانات المدرسة.",
            tone = FeedbackTone.INFO,
          ),
        )
      }
    }
  }

  fun updateSchoolProfile(newName: String, newDistrict: String) {
    val state = _uiState.value
    val school = state.school ?: return
    val profileId = state.activeProfile?.id ?: state.activeSession.activeProfileId ?: "unknown"
    viewModelScope.launch {
      val result = repository.updateSchoolProfile(
        schoolId = school.id,
        actorRole = state.activeSession.activeRole,
        actorProfileId = profileId,
        newName = newName,
        newDistrict = newDistrict,
      )
      applyFeedback(
        result = result,
        successMessage = "تم حفظ تعديل بيانات المدرسة في SQLite المحلية.",
      )
    }
  }

  fun addAcademicYear(label: String, startDateIso: String, endDateIso: String) {
    val state = _uiState.value
    val school = state.school ?: return
    val profileId = state.activeProfile?.id ?: state.activeSession.activeProfileId ?: "unknown"
    viewModelScope.launch {
      val result = repository.addAcademicYear(
        schoolId = school.id,
        actorRole = state.activeSession.activeRole,
        actorProfileId = profileId,
        label = label,
        startDateIso = startDateIso,
        endDateIso = endDateIso,
      )
      applyFeedback(
        result = result,
        successMessage = "تم إضافة العام الدراسي «${label.trim()}» وحفظه محلياً.",
      )
    }
  }

  fun testRepositoryGuard(module: SchoolModule, action: ModuleAction) {
    val state = _uiState.value
    val school = state.school ?: return
    val profileId = state.activeProfile?.id ?: state.activeSession.activeProfileId ?: "unknown"
    viewModelScope.launch {
      val result = repository.verifyProtectedAccess(
        schoolId = school.id,
        actorRole = state.activeSession.activeRole,
        actorProfileId = profileId,
        module = module,
        action = action,
      )
      when (result) {
        is LocalRepositoryResult.Success -> _uiState.update {
          it.copy(banner = UserFeedbackBanner(result.data, FeedbackTone.SUCCESS))
        }
        is LocalRepositoryResult.Denied -> _uiState.update {
          it.copy(banner = UserFeedbackBanner(result.decision.reasonAr, FeedbackTone.ERROR))
        }
        is LocalRepositoryResult.ValidationError -> _uiState.update {
          it.copy(banner = UserFeedbackBanner(result.messageAr, FeedbackTone.WARNING))
        }
        is LocalRepositoryResult.NotFound -> _uiState.update {
          it.copy(banner = UserFeedbackBanner(result.messageAr, FeedbackTone.WARNING))
        }
        is LocalRepositoryResult.Failure -> _uiState.update {
          it.copy(banner = UserFeedbackBanner(result.messageAr, FeedbackTone.ERROR))
        }
      }
    }
  }

  fun dismissBanner() {
    _uiState.update { it.copy(banner = null) }
  }

  private fun <T> applyFeedback(
    result: LocalRepositoryResult<T>,
    successMessage: String,
  ) {
    val banner = when (result) {
      is LocalRepositoryResult.Success -> UserFeedbackBanner(successMessage, FeedbackTone.SUCCESS)
      is LocalRepositoryResult.Denied -> UserFeedbackBanner(result.decision.reasonAr, FeedbackTone.ERROR)
      is LocalRepositoryResult.ValidationError -> UserFeedbackBanner(result.messageAr, FeedbackTone.WARNING)
      is LocalRepositoryResult.NotFound -> UserFeedbackBanner(result.messageAr, FeedbackTone.WARNING)
      is LocalRepositoryResult.Failure -> UserFeedbackBanner(result.messageAr, FeedbackTone.ERROR)
    }
    _uiState.update { it.copy(banner = banner) }
  }

  private data class FoundationSnapshot(
    val school: LocalSchoolInfo,
    val years: List<LocalAcademicYear>,
    val profiles: List<LocalRoleProfile>,
    val session: LocalSessionSnapshot,
    val logs: List<LocalAuditEntry>,
    val seedStatus: LocalSeedStatus?,
  )

  class Factory(
    private val container: LocalAppContainer,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(LocalFoundationViewModel::class.java)) {
        "Unsupported ViewModel class: ${modelClass.name}"
      }
      return LocalFoundationViewModel(
        repository = container.foundationRepository,
        sessionManager = container.sessionManager,
        p22AcademicSeeder = container.p22AcademicSeeder,
        p23RecordsSeeder = container.p23RecordsSeeder,
        p24CalendarTasksSeeder = container.p24CalendarTasksSeeder,
        p25DemoSeeder = container.p25DemoSeeder,
        p26DemoSeeder = container.p26DemoSeeder,
      ) as T
    }
  }
}
