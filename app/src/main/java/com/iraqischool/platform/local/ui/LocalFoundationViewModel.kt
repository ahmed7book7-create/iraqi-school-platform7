package com.iraqischool.platform.local.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.LocalDashboardRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.LocalAuditEntry
import com.iraqischool.platform.local.model.LocalDashboardState
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.LocalSeedStatus
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.local.ui.audit.AuditAccessPolicy
import com.iraqischool.platform.local.ui.audit.AuditDisplayMapper
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.UserFeedbackBanner
import com.iraqischool.platform.ui.arabicLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class LocalFoundationUiState(
  val isLoading: Boolean = true,
  val demoDisclaimerAr: String = LocalSessionManager.LOCAL_MODE_DISCLOSURE_AR,
  val school: LocalSchoolInfo? = null,
  val academicYears: List<LocalAcademicYear> = emptyList(),
  val roleProfiles: List<LocalRoleProfile> = emptyList(),
  val activeSession: LocalSessionSnapshot = LocalSessionSnapshot(),
  val auditLogs: List<LocalAuditEntry> = emptyList(),
  val totalAuditLogsCount: Int = 0,
  val seedStatus: LocalSeedStatus? = null,
  val lastSeedInsertedNow: Boolean = false,
  val isSwitchingRole: Boolean = false,
  val isSaving: Boolean = false,
  val banner: UserFeedbackBanner? = null,
  val dashboardState: LocalDashboardState = LocalDashboardState.Loading,
) {
  val activeProfile: LocalRoleProfile?
    get() {
      val profileId = activeSession.activeProfileId?.takeIf { it.isNotBlank() } ?: return null
      return roleProfiles.firstOrNull { it.id == profileId }
    }

  val needsSchoolTypeSetup: Boolean
    get() = school != null && !school.schoolTypeLocked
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
  private val p32TeacherLinksSeeder: com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder? = null,
  private val dashboardRepository: LocalDashboardRepository? = null,
  private val requireInitialSchoolTypeSelection: Boolean = false,
) : ViewModel() {

  private val _uiState = MutableStateFlow(LocalFoundationUiState())
  val uiState: StateFlow<LocalFoundationUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)
  private var dashboardJob: Job? = null
  @Volatile private var pendingRole: SchoolRole? = null
  @Volatile private var pendingProfileId: String? = null

  init {
    bootstrapAndObserve()
  }

  private fun bootstrapAndObserve() {
    launchSafeObservation(
      operation = "foundation_bootstrap_observe",
      onError = { err ->
        _uiState.update {
          it.copy(
            isLoading = false,
            banner = UserFeedbackBanner(err.userMessageAr, err.tone),
          )
        }
      },
    ) {
      val existingSchool = repository.observePrimarySchool().first()
      val isFreshSetupRequired = requireInitialSchoolTypeSelection && existingSchool == null
      val seedResult = if (isFreshSetupRequired) {
        repository.ensureDemoSchoolSeeded(
          schoolType = SchoolType.PRIVATE,
          lockSchoolType = false,
        )
      } else {
        repository.ensureDemoSchoolSeeded()
      }
      p22AcademicSeeder?.ensureSeeded(seedResult.schoolId)
      p32TeacherLinksSeeder?.ensureSeeded(seedResult.schoolId)
      p23RecordsSeeder?.ensureSeeded(seedResult.schoolId)
      p24CalendarTasksSeeder?.ensureSeeded(seedResult.schoolId)
      val persistedSchool = repository.observePrimarySchool().first()
      val shouldDeferFinanceSeed = persistedSchool != null && !persistedSchool.schoolTypeLocked
      if (!shouldDeferFinanceSeed) {
        val activeType = persistedSchool?.schoolType ?: SchoolType.PRIVATE
        p25DemoSeeder?.ensureSeeded(seedResult.schoolId, activeType)
      }
      p26DemoSeeder?.ensureSeeded(seedResult.schoolId)
      sessionManager.initializeIfMissing(
        schoolId = seedResult.schoolId,
        defaultProfileId = seedResult.defaultPrincipalProfileId,
      )
      _uiState.update { it.copy(lastSeedInsertedNow = seedResult.insertedNow) }

      val schoolFlow = repository.observePrimarySchool().filterNotNull()
      val combinedFlow = schoolFlow.flatMapLatest { school ->
        val auditFlow = sessionManager.sessionFlow
          .map { AuditAccessPolicy.canViewSchoolAuditLog(it.activeRole) }
          .distinctUntilChanged()
          .flatMapLatest { canViewAudit ->
            if (canViewAudit) {
              repository.observeRecentAuditLogs(
                schoolId = school.id,
                limit = AuditDisplayMapper.MAX_DISPLAY_LOGS,
              ).map { logs ->
                logs to repository.countAuditLogs(school.id)
              }
            } else {
              flowOf(emptyList<LocalAuditEntry>() to 0)
            }
          }

        combine(
          repository.observeAcademicYears(school.id),
          repository.observeRoleProfiles(school.id),
          sessionManager.sessionFlow,
          auditFlow,
          repository.observeLatestSeedStatus(),
        ) { years, profiles, session, auditPair, seedStatus ->
          FoundationSnapshot(
            school = school,
            years = years,
            profiles = profiles,
            session = session,
            logs = auditPair.first,
            totalLogsCount = auditPair.second,
            seedStatus = seedStatus,
          )
        }
      }

      var dashboardStarted = false
      combinedFlow.collect { snap ->
        val canViewAudit = AuditAccessPolicy.canViewSchoolAuditLog(snap.session.activeRole)
        _uiState.update { current ->
          val nextDashboard = when (val ds = current.dashboardState) {
            is LocalDashboardState.Ready -> {
              val sameRole = ds.snapshot.role == snap.session.activeRole
              val sameProfile = pendingProfileId == null || pendingProfileId == snap.session.activeProfileId
              val profileChanged = current.activeSession.activeProfileId != snap.session.activeProfileId
              if (sameRole && sameProfile && !profileChanged) ds else LocalDashboardState.Loading
            }
            else -> ds
          }
          current.copy(
            isLoading = false,
            school = snap.school,
            academicYears = snap.years,
            roleProfiles = snap.profiles,
            activeSession = snap.session,
            auditLogs = if (canViewAudit) snap.logs else emptyList(),
            totalAuditLogsCount = if (canViewAudit) snap.totalLogsCount else 0,
            seedStatus = snap.seedStatus,
            dashboardState = nextDashboard,
          )
        }
        if (!dashboardStarted && snap.school.schoolTypeLocked) {
          dashboardStarted = true
          startDashboardObservation()
        }
      }
    }
  }

  private fun startDashboardObservation() {
    val dashRepo = dashboardRepository ?: return
    dashboardJob?.cancel()
    dashboardJob = viewModelScope.launch {
      try {
        combine(
          repository.observePrimarySchool().filterNotNull(),
          sessionManager.sessionFlow,
        ) { school, session -> Triple(school.id, session.activeRole, session.activeProfileId) }
          .distinctUntilChanged()
          .flatMapLatest { (schoolId, role, profileId) ->
            // Immediately clear previous role/profile snapshot before subscribing to the new flow.
            _uiState.update { it.copy(dashboardState = LocalDashboardState.Loading) }
            dashRepo.observeDashboard(schoolId, role, profileId)
              .catch { throwable ->
                val handled = LocalErrorHandler.handleThrowable(
                  operation = "dashboard_observe",
                  error = throwable,
                  isObservation = true,
                )
                _uiState.update { it.copy(dashboardState = LocalDashboardState.Error(handled.userMessageAr)) }
              }
              .onStart {
                _uiState.update { it.copy(dashboardState = LocalDashboardState.Loading) }
              }
          }
          .collect { snapshot ->
            val targetRole = pendingRole
            val targetProfile = pendingProfileId
            val currentRole = _uiState.value.activeSession.activeRole
            val currentProfile = _uiState.value.activeSession.activeProfileId
            if (targetRole != null && snapshot.role != targetRole) return@collect
            if (targetRole == null && snapshot.role != currentRole) return@collect
            if (targetProfile != null && currentProfile != targetProfile) return@collect
            if (targetRole == snapshot.role) pendingRole = null
            if (targetProfile != null && currentProfile == targetProfile) pendingProfileId = null
            _uiState.update { it.copy(dashboardState = LocalDashboardState.Ready(snapshot)) }
          }
      } catch (t: Throwable) {
        val handled = LocalErrorHandler.handleThrowable(
          operation = "dashboard_observe",
          error = t,
          isObservation = true,
        )
        _uiState.update { it.copy(dashboardState = LocalDashboardState.Error(handled.userMessageAr)) }
      }
    }
  }

  fun retryDashboard() {
    startDashboardObservation()
  }

  fun confirmInitialSchoolType(schoolType: SchoolType) {
    val state = _uiState.value
    val school = state.school ?: return
    if (school.schoolTypeLocked) return
    launchSafeMutation(
      operation = "foundation_confirm_school_type",
      inFlightGuard = mutationGuard,
      successMessage = "تم اعتماد نوع المدرسة «${schoolType.labelAr}» وقفله بنجاح.",
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = {
        viewModelScope.launch {
          p25DemoSeeder?.ensureSeeded(school.id, schoolType)
          startDashboardObservation()
        }
      },
    ) {
      val principalId = repository.getProfileForRole(school.id, SchoolRole.PRINCIPAL)?.id
        ?: state.activeProfile?.id
        ?: state.activeSession.activeProfileId
        ?: "profile_demo_principal"
      repository.configureSchoolTypeInitial(
        schoolId = school.id,
        actorRole = SchoolRole.PRINCIPAL,
        actorProfileId = principalId,
        schoolType = schoolType,
      )
    }
  }

  fun switchRole(role: SchoolRole) {
    val state = _uiState.value
    val school = state.school ?: return
    val previousRole = state.activeSession.activeRole
    if (previousRole == role) return

    val previousDashboardState = state.dashboardState
    launchSafeAction(
      operation = "foundation_switch_role",
      inFlightGuard = mutationGuard,
      onBusyChanged = { busy -> _uiState.update { it.copy(isSwitchingRole = busy) } },
      onError = { err ->
        pendingRole = null
        pendingProfileId = null
        _uiState.update { current ->
          current.copy(
            dashboardState = recoverDashboardState(current.dashboardState, previousDashboardState, err.userMessageAr),
            banner = UserFeedbackBanner(err.userMessageAr, err.tone),
          )
        }
      },
    ) {
      pendingRole = role
      pendingProfileId = null
      _uiState.update { it.copy(dashboardState = LocalDashboardState.Loading) }

      val targetProfile = if (role == SchoolRole.TEACHER) {
        state.roleProfiles.firstOrNull { it.role == role && it.id == "profile_demo_teacher" }
          ?: repository.getProfileForRole(school.id, role)
      } else {
        repository.getProfileForRole(school.id, role)
      }
      val profileId = targetProfile?.id ?: "profile_demo_${role.name.lowercase(Locale.ROOT)}"
      pendingProfileId = profileId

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
          banner = UserFeedbackBanner(
            message = "تم التبديل إلى دور «${role.arabicLabel()}» مع الحفاظ الكامل على بيانات المدرسة.",
            tone = FeedbackTone.INFO,
          ),
        )
      }
    }
  }

  fun switchProfile(profileId: String) {
    val state = _uiState.value
    val school = state.school ?: return
    if (state.activeSession.activeProfileId == profileId) return

    val previousDashboardState = state.dashboardState
    launchSafeAction(
      operation = "foundation_switch_profile",
      inFlightGuard = mutationGuard,
      onBusyChanged = { busy -> _uiState.update { it.copy(isSwitchingRole = busy) } },
      onError = { err ->
        pendingRole = null
        pendingProfileId = null
        _uiState.update { current ->
          current.copy(
            dashboardState = recoverDashboardState(current.dashboardState, previousDashboardState, err.userMessageAr),
            banner = UserFeedbackBanner(err.userMessageAr, err.tone),
          )
        }
      },
    ) {
      pendingProfileId = profileId
      _uiState.update { it.copy(dashboardState = LocalDashboardState.Loading) }

      val targetProfile = repository.getProfileById(school.id, profileId) ?: run {
        val message = "تعذّر العثور على الملف الشخصي المحدد ضمن هذه المدرسة."
        pendingProfileId = null
        _uiState.update { current ->
          current.copy(
            dashboardState = recoverDashboardState(current.dashboardState, previousDashboardState, message),
            banner = UserFeedbackBanner(message, FeedbackTone.ERROR),
          )
        }
        return@launchSafeAction
      }
      pendingRole = targetProfile.role

      sessionManager.switchRole(
        role = targetProfile.role,
        profileId = targetProfile.id,
        schoolId = school.id,
      )
      repository.recordProfileSwitch(
        schoolId = school.id,
        previousProfileId = state.activeSession.activeProfileId,
        nextProfile = targetProfile,
      )
      _uiState.update {
        it.copy(
          banner = UserFeedbackBanner(
            message = "تم التبديل إلى ملف «${targetProfile.displayName}» (${targetProfile.role.arabicLabel()}) مع الحفاظ الكامل على بيانات المدرسة.",
            tone = FeedbackTone.INFO,
          ),
        )
      }
    }
  }

  private fun recoverDashboardState(
    current: LocalDashboardState,
    previous: LocalDashboardState,
    fallbackErrorAr: String,
  ): LocalDashboardState = when {
    current !is LocalDashboardState.Loading -> current
    previous is LocalDashboardState.Ready -> previous
    else -> LocalDashboardState.Error(fallbackErrorAr)
  }

  fun updateSchoolProfile(
    newName: String,
    newDistrict: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) {
    val state = _uiState.value
    val school = state.school ?: return
    val profileId = state.activeProfile?.id ?: state.activeSession.activeProfileId ?: "unknown"
    launchSafeMutation(
      operation = "foundation_update_school_profile",
      inFlightGuard = mutationGuard,
      successMessage = "تم حفظ تعديل بيانات المدرسة محلياً.",
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { onSuccess() },
      onFailure = onFailure,
    ) {
      repository.updateSchoolProfile(
        schoolId = school.id,
        actorRole = state.activeSession.activeRole,
        actorProfileId = profileId,
        newName = newName,
        newDistrict = newDistrict,
      )
    }
  }

  fun addAcademicYear(
    label: String,
    startDateIso: String,
    endDateIso: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) {
    val state = _uiState.value
    val school = state.school ?: return
    val profileId = state.activeProfile?.id ?: state.activeSession.activeProfileId ?: "unknown"
    launchSafeMutation(
      operation = "foundation_add_academic_year",
      inFlightGuard = mutationGuard,
      successMessage = "تم إضافة العام الدراسي «${label.trim()}» وحفظه محلياً.",
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { onSuccess() },
      onFailure = onFailure,
    ) {
      repository.addAcademicYear(
        schoolId = school.id,
        actorRole = state.activeSession.activeRole,
        actorProfileId = profileId,
        label = label,
        startDateIso = startDateIso,
        endDateIso = endDateIso,
      )
    }
  }

  fun testRepositoryGuard(module: SchoolModule, action: ModuleAction) {
    val state = _uiState.value
    val school = state.school ?: return
    val profileId = state.activeProfile?.id ?: state.activeSession.activeProfileId ?: "unknown"
    launchSafeAction(
      operation = "foundation_verify_guard",
      inFlightGuard = mutationGuard,
      onBusyChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onError = { err -> _uiState.update { it.copy(banner = UserFeedbackBanner(err.userMessageAr, err.tone)) } },
    ) {
      val result = repository.verifyProtectedAccess(
        schoolId = school.id,
        actorRole = state.activeSession.activeRole,
        actorProfileId = profileId,
        module = module,
        action = action,
      )
      val successMsg = (result as? LocalRepositoryResult.Success)?.data ?: ""
      val banner = LocalErrorHandler.toBanner(result, successMsg, "foundation_verify_guard")
      _uiState.update { it.copy(banner = banner) }
    }
  }

  fun dismissBanner() {
    _uiState.update { it.copy(banner = null) }
  }

  private data class FoundationSnapshot(
    val school: LocalSchoolInfo,
    val years: List<LocalAcademicYear>,
    val profiles: List<LocalRoleProfile>,
    val session: LocalSessionSnapshot,
    val logs: List<LocalAuditEntry>,
    val totalLogsCount: Int,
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
        p32TeacherLinksSeeder = container.p32TeacherLinksSeeder,
        dashboardRepository = container.dashboardRepository,
        requireInitialSchoolTypeSelection = true,
      ) as T
    }
  }
}
