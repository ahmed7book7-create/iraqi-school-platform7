package com.iraqischool.platform.local.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.AnalyticsDataQualityRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.model.AnalyticsDataQualitySnapshot
import com.iraqischool.platform.local.model.DataQualityIssue
import com.iraqischool.platform.local.model.DataQualitySeverity
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAppContainer
import com.iraqischool.platform.local.ui.launchSafeObservation
import com.iraqischool.platform.ui.UserFeedbackBanner
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

enum class AnalyticsTab(val labelAr: String, val testTag: String) {
  METRICS("المؤشرات الحية", "analytics_tab_metrics"),
  DATA_QUALITY("جودة البيانات", "analytics_tab_quality"),
}

data class AnalyticsDataQualityUiState(
  val isLoading: Boolean = true,
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeTab: AnalyticsTab = AnalyticsTab.METRICS,
  val selectedSeverity: DataQualitySeverity? = null,
  val snapshot: AnalyticsDataQualitySnapshot? = null,
  val deniedMessageAr: String? = null,
  val banner: UserFeedbackBanner? = null,
) {
  val filteredIssues: List<DataQualityIssue>
    get() {
      val list = snapshot?.issues.orEmpty()
      val sev = selectedSeverity ?: return list
      return list.filter { it.severity == sev }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsDataQualityViewModel(
  private val foundationRepository: LocalSchoolFoundationRepository,
  private val analyticsRepository: AnalyticsDataQualityRepository,
  private val sessionManager: LocalSessionManager,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AnalyticsDataQualityUiState())
  val uiState: StateFlow<AnalyticsDataQualityUiState> = _uiState.asStateFlow()

  init {
    observe()
  }

  private fun observe() {
    launchSafeObservation(
      operation = "analytics_observe",
      onError = { err ->
        _uiState.update {
          it.copy(
            isLoading = false,
            banner = UserFeedbackBanner(err.userMessageAr, err.tone),
          )
        }
      },
    ) {
      combine(
        foundationRepository.observePrimarySchool().filterNotNull(),
        sessionManager.sessionFlow,
      ) { school, session -> school to session }
        .flatMapLatest { (school, session) ->
          analyticsRepository.observeAnalytics(school.id, session.activeRole)
            .map { res -> res to session.activeRole }
        }
        .collect { (res, role) ->
          when (res) {
            is LocalRepositoryResult.Success -> _uiState.update {
              it.copy(
                isLoading = false,
                activeRole = role,
                snapshot = res.data,
                deniedMessageAr = null,
              )
            }
            is LocalRepositoryResult.Denied -> _uiState.update {
              it.copy(
                isLoading = false,
                activeRole = role,
                snapshot = null,
                deniedMessageAr = res.decision.reasonAr,
              )
            }
            else -> _uiState.update { it.copy(isLoading = false, activeRole = role) }
          }
        }
    }
  }

  fun selectTab(tab: AnalyticsTab) = _uiState.update { it.copy(activeTab = tab) }
  fun selectSeverity(severity: DataQualitySeverity?) = _uiState.update { it.copy(selectedSeverity = severity) }
  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(AnalyticsDataQualityViewModel::class.java)) {
        "Unsupported ViewModel class: ${modelClass.name}"
      }
      return AnalyticsDataQualityViewModel(
        foundationRepository = container.foundationRepository,
        analyticsRepository = container.analyticsDataQualityRepository,
        sessionManager = container.sessionManager,
      ) as T
    }
  }
}
