package com.iraqischool.platform.local.ui.school

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.model.SchoolAdminSnapshot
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

data class SchoolAdminUiState(
  val isLoading: Boolean = true,
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val snapshot: SchoolAdminSnapshot? = null,
  val deniedMessageAr: String? = null,
  val searchQuery: String = "",
  val showArchived: Boolean = false,
  val isSaving: Boolean = false,
  val banner: UserFeedbackBanner? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SchoolAdminViewModel(
  private val schoolAdminRepo: SchoolAdminRepository,
  private val foundationRepo: LocalSchoolFoundationRepository,
  private val sessionManager: LocalSessionManager,
) : ViewModel() {

  private val _uiState = MutableStateFlow(SchoolAdminUiState())
  val uiState: StateFlow<SchoolAdminUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)

  init {
    launchSafeObservation(
      operation = "school_admin_observe",
      onError = { err ->
        _uiState.update { it.copy(isLoading = false, banner = UserFeedbackBanner(err.userMessageAr, err.tone)) }
      },
    ) {
      sessionManager.sessionFlow.flatMapLatest { session ->
        val schoolId = session.activeSchoolId
        if (schoolId.isNullOrBlank()) {
          flowOf(session to null)
        } else {
          schoolAdminRepo.observeSchoolAdminSnapshot(schoolId, session.activeRole, session.activeProfileId)
            .let { flow ->
              kotlinx.coroutines.flow.combine(flowOf(session), flow) { s, r -> s to r }
            }
        }
      }.collect { (session, result) ->
        _uiState.update { current ->
          when (result) {
            null -> current.copy(isLoading = true, activeRole = session.activeRole)
            is LocalRepositoryResult.Success -> current.copy(
              isLoading = false,
              activeRole = session.activeRole,
              activeProfileId = session.activeProfileId ?: "",
              snapshot = result.data,
              deniedMessageAr = null,
            )
            is LocalRepositoryResult.Denied -> current.copy(
              isLoading = false,
              activeRole = session.activeRole,
              activeProfileId = session.activeProfileId ?: "",
              snapshot = null,
              deniedMessageAr = result.decision.reasonAr,
            )
            is LocalRepositoryResult.NotFound -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(result.messageAr, FeedbackTone.WARNING),
            )
            is LocalRepositoryResult.ValidationError -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(result.messageAr, FeedbackTone.WARNING),
            )
            is LocalRepositoryResult.Failure -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(result.messageAr, FeedbackTone.ERROR),
            )
          }
        }
      }
    }
  }

  fun updateSearch(query: String) = _uiState.update { it.copy(searchQuery = query) }
  fun toggleShowArchived() = _uiState.update { it.copy(showArchived = !it.showArchived) }
  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  private fun schoolIdOrNull(): String? = _uiState.value.snapshot?.school?.id

  fun updateSchoolProfile(
    name: String,
    district: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("school_admin_update_profile", "تم تحديث بيانات المدرسة بنجاح.", onSuccess, onFailure) { id, s ->
    foundationRepo.updateSchoolProfile(id, s.activeRole, s.activeProfileId, name, district)
  }

  fun addAcademicYear(
    label: String,
    startIso: String,
    endIso: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("school_admin_add_year", "تمت إضافة العام الدراسي بنجاح.", onSuccess, onFailure) { id, s ->
    foundationRepo.addAcademicYear(id, s.activeRole, s.activeProfileId, label, startIso, endIso)
  }

  fun setCurrentYear(yearId: String) =
    runMutation("school_admin_set_current_year", "تم تفعيل العام الدراسي المحدد.") { id, s ->
      schoolAdminRepo.setCurrentAcademicYear(id, s.activeRole, s.activeProfileId, yearId)
    }

  fun setYearArchived(yearId: String, archived: Boolean) =
    runMutation(
      "school_admin_archive_year",
      if (archived) "تمت أرشفة العام الدراسي." else "تمت استعادة العام الدراسي.",
    ) { id, s ->
      schoolAdminRepo.setAcademicYearArchived(id, s.activeRole, s.activeProfileId, yearId, archived)
    }

  fun deleteYear(
    yearId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) =
    runMutation("school_admin_delete_year", "تم حذف العام الدراسي.", onSuccess, onFailure) { id, s ->
      schoolAdminRepo.deleteAcademicYear(id, s.activeRole, s.activeProfileId, yearId)
    }

  fun createGradeLevel(
    nameAr: String,
    stageType: SchoolStageType,
    sortOrder: Int,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("school_admin_create_grade", "تمت إضافة الصف الدراسي.", onSuccess, onFailure) { id, s ->
    schoolAdminRepo.createGradeLevel(id, s.activeRole, s.activeProfileId, nameAr, stageType, sortOrder)
  }

  fun updateGradeLevel(
    id: String,
    nameAr: String,
    stageType: SchoolStageType,
    sortOrder: Int,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("school_admin_update_grade", "تم تعديل الصف الدراسي.", onSuccess, onFailure) { schoolId, s ->
    schoolAdminRepo.updateGradeLevel(schoolId, s.activeRole, s.activeProfileId, id, nameAr, stageType, sortOrder)
  }

  fun setGradeArchived(id: String, archived: Boolean) =
    runMutation(
      "school_admin_archive_grade",
      if (archived) "تمت أرشفة الصف." else "تمت استعادة الصف.",
    ) { schoolId, s ->
      schoolAdminRepo.setGradeLevelArchived(schoolId, s.activeRole, s.activeProfileId, id, archived)
    }

  fun deleteGradeLevel(
    id: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) =
    runMutation("school_admin_delete_grade", "تم حذف الصف الدراسي.", onSuccess, onFailure) { schoolId, s ->
      schoolAdminRepo.deleteGradeLevel(schoolId, s.activeRole, s.activeProfileId, id)
    }

  fun createSection(
    yearId: String,
    gradeId: String,
    nameAr: String,
    capacity: Int,
    roomLabel: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("school_admin_create_section", "تمت إضافة الشعبة الدراسية.", onSuccess, onFailure) { schoolId, s ->
    schoolAdminRepo.createSection(schoolId, s.activeRole, s.activeProfileId, yearId, gradeId, nameAr, capacity, roomLabel)
  }

  fun updateSection(
    id: String,
    nameAr: String,
    capacity: Int,
    roomLabel: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("school_admin_update_section", "تم تعديل بيانات الشعبة.", onSuccess, onFailure) { schoolId, s ->
    schoolAdminRepo.updateSection(schoolId, s.activeRole, s.activeProfileId, id, nameAr, capacity, roomLabel)
  }

  fun setSectionArchived(id: String, archived: Boolean) =
    runMutation(
      "school_admin_archive_section",
      if (archived) "تمت أرشفة الشعبة." else "تمت استعادة الشعبة.",
    ) { schoolId, s ->
      schoolAdminRepo.setSectionArchived(schoolId, s.activeRole, s.activeProfileId, id, archived)
    }

  fun deleteSection(
    id: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) =
    runMutation("school_admin_delete_section", "تم حذف الشعبة الدراسية.", onSuccess, onFailure) { schoolId, s ->
      schoolAdminRepo.deleteSection(schoolId, s.activeRole, s.activeProfileId, id)
    }

  fun createSubject(
    nameAr: String,
    code: String,
    weeklyHours: Int,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("school_admin_create_subject", "تمت إضافة المادة الدراسية.", onSuccess, onFailure) { schoolId, s ->
    schoolAdminRepo.createSubject(schoolId, s.activeRole, s.activeProfileId, nameAr, code, weeklyHours)
  }

  fun updateSubject(
    id: String,
    nameAr: String,
    code: String,
    weeklyHours: Int,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("school_admin_update_subject", "تم تعديل المادة الدراسية.", onSuccess, onFailure) { schoolId, s ->
    schoolAdminRepo.updateSubject(schoolId, s.activeRole, s.activeProfileId, id, nameAr, code, weeklyHours)
  }

  fun setSubjectArchived(id: String, archived: Boolean) =
    runMutation(
      "school_admin_archive_subject",
      if (archived) "تمت أرشفة المادة." else "تمت استعادة المادة.",
    ) { schoolId, s ->
      schoolAdminRepo.setSubjectArchived(schoolId, s.activeRole, s.activeProfileId, id, archived)
    }

  fun deleteSubject(
    id: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) =
    runMutation("school_admin_delete_subject", "تم حذف المادة الدراسية.", onSuccess, onFailure) { schoolId, s ->
      schoolAdminRepo.deleteSubject(schoolId, s.activeRole, s.activeProfileId, id)
    }

  private fun <T> runMutation(
    operation: String,
    successMessage: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
    block: suspend (schoolId: String, state: SchoolAdminUiState) -> LocalRepositoryResult<T>,
  ) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    launchSafeMutation(
      operation = operation,
      inFlightGuard = mutationGuard,
      successMessage = successMessage,
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { onSuccess() },
      onFailure = onFailure,
    ) {
      block(schoolId, state)
    }
  }

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      SchoolAdminViewModel(
        schoolAdminRepo = container.schoolAdminRepository,
        foundationRepo = container.foundationRepository,
        sessionManager = container.sessionManager,
      ) as T
  }
}
