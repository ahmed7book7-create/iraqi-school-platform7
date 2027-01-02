package com.iraqischool.platform.local.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.AnalyticsDataQualityRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.model.AnalyticsDataQualitySnapshot
import com.iraqischool.platform.local.model.DataQualityIssue
import com.iraqischool.platform.local.model.DataQualitySeverity
import com.iraqischool.platform.local.model.HierarchicalAcademicAnalyticsSnapshot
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
import kotlinx.coroutines.flow.update

enum class AnalyticsTab(val labelAr: String, val testTag: String) {
  METRICS("المؤشرات الحية", "analytics_tab_metrics"),
  DATA_QUALITY("جودة البيانات", "analytics_tab_quality"),
  HIERARCHICAL("التحليلات الهرمية", "analytics_tab_hierarchical"),
}

enum class HierarchyViewMode {
  SCHOOL,
  GRADE,
  SECTION,
  SUBJECT,
  TEACHERS,
}

data class AnalyticsDataQualityUiState(
  val isLoading: Boolean = true,
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeTab: AnalyticsTab = AnalyticsTab.METRICS,
  val selectedSeverity: DataQualitySeverity? = null,
  val snapshot: AnalyticsDataQualitySnapshot? = null,
  val hierarchical: HierarchicalAcademicAnalyticsSnapshot? = null,
  val selectedAcademicYearId: String? = null,
  val hierarchyMode: HierarchyViewMode = HierarchyViewMode.SCHOOL,
  val selectedGradeId: String? = null,
  val selectedSectionId: String? = null,
  val selectedSubjectId: String? = null,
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
  private val selectedYearOverride = MutableStateFlow<String?>(null)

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
        selectedYearOverride,
      ) { school, session, yearId -> Triple(school, session, yearId) }
        .flatMapLatest { (school, session, yearId) ->
          combine(
            analyticsRepository.observeAnalytics(school.id, session.activeRole),
            analyticsRepository.observeHierarchicalAcademicAnalytics(
              schoolId = school.id,
              actorRole = session.activeRole,
              actorProfileId = session.activeProfileId,
              selectedAcademicYearId = yearId,
            ),
          ) { baseRes, hierRes -> Triple(session.activeRole, baseRes, hierRes) }
        }
        .collect { (role, baseRes, hierRes) ->
          when (baseRes) {
            is LocalRepositoryResult.Success -> _uiState.update { cur ->
              val hierSnap = (hierRes as? LocalRepositoryResult.Success)?.data
              cur.copy(
                isLoading = false,
                activeRole = role,
                snapshot = baseRes.data,
                hierarchical = hierSnap,
                selectedAcademicYearId = hierSnap?.academicYearId ?: cur.selectedAcademicYearId,
                deniedMessageAr = null,
              )
            }
            is LocalRepositoryResult.Denied -> _uiState.update {
              it.copy(
                isLoading = false,
                activeRole = role,
                snapshot = null,
                hierarchical = null,
                deniedMessageAr = baseRes.decision.reasonAr,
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

  fun selectAcademicYear(yearId: String) {
    selectedYearOverride.value = yearId
    _uiState.update {
      it.copy(
        selectedAcademicYearId = yearId,
        hierarchyMode = HierarchyViewMode.SCHOOL,
        selectedGradeId = null,
        selectedSectionId = null,
        selectedSubjectId = null,
      )
    }
  }

  fun openSchoolHierarchy() = _uiState.update {
    it.copy(
      hierarchyMode = HierarchyViewMode.SCHOOL,
      selectedGradeId = null,
      selectedSectionId = null,
      selectedSubjectId = null,
    )
  }

  fun openTeachersHierarchy() = _uiState.update {
    it.copy(
      hierarchyMode = HierarchyViewMode.TEACHERS,
      selectedGradeId = null,
      selectedSectionId = null,
      selectedSubjectId = null,
    )
  }

  fun drillIntoGrade(gradeId: String) = _uiState.update {
    it.copy(
      hierarchyMode = HierarchyViewMode.GRADE,
      selectedGradeId = gradeId,
      selectedSectionId = null,
      selectedSubjectId = null,
    )
  }

  fun drillIntoSection(sectionId: String, gradeId: String? = null) = _uiState.update { cur ->
    val resolvedGradeId = gradeId ?: cur.hierarchical?.sectionById(sectionId)?.gradeLevelId ?: cur.selectedGradeId
    cur.copy(
      hierarchyMode = HierarchyViewMode.SECTION,
      selectedGradeId = resolvedGradeId,
      selectedSectionId = sectionId,
      selectedSubjectId = null,
    )
  }

  fun drillIntoSubject(subjectId: String) = _uiState.update {
    it.copy(
      hierarchyMode = HierarchyViewMode.SUBJECT,
      selectedSubjectId = subjectId,
    )
  }

  fun navigateHierarchyUp(): Boolean {
    val cur = _uiState.value
    return when (cur.hierarchyMode) {
      HierarchyViewMode.SUBJECT -> {
        _uiState.update {
          it.copy(
            hierarchyMode = when {
              it.selectedSectionId != null -> HierarchyViewMode.SECTION
              it.selectedGradeId != null -> HierarchyViewMode.GRADE
              else -> HierarchyViewMode.SCHOOL
            },
            selectedSubjectId = null,
          )
        }
        true
      }
      HierarchyViewMode.SECTION -> {
        _uiState.update {
          it.copy(
            hierarchyMode = if (it.selectedGradeId != null) HierarchyViewMode.GRADE else HierarchyViewMode.SCHOOL,
            selectedSectionId = null,
          )
        }
        true
      }
      HierarchyViewMode.GRADE,
      HierarchyViewMode.TEACHERS -> {
        openSchoolHierarchy()
        true
      }
      HierarchyViewMode.SCHOOL -> false
    }
  }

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
