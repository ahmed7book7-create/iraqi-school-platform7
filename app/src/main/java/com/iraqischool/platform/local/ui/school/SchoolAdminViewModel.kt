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
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.UserFeedbackBanner
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SchoolAdminUiState(
  val isLoading: Boolean = true,
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val snapshot: SchoolAdminSnapshot? = null,
  val deniedMessageAr: String? = null,
  val searchQuery: String = "",
  val showArchived: Boolean = false,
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

  init {
    viewModelScope.launch {
      sessionManager.sessionFlow.flatMapLatest { session ->
        val schoolId = session.activeSchoolId
        if (schoolId.isNullOrBlank()) {
          flowOf(session to null)
        } else {
          schoolAdminRepo.observeSchoolAdminSnapshot(schoolId, session.activeRole)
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

  fun updateSchoolProfile(name: String, district: String) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        foundationRepo.updateSchoolProfile(schoolId, state.activeRole, state.activeProfileId, name, district),
        "تم تحديث بيانات المدرسة بنجاح.",
      )
    }
  }

  fun addAcademicYear(label: String, startIso: String, endIso: String) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        foundationRepo.addAcademicYear(schoolId, state.activeRole, state.activeProfileId, label, startIso, endIso),
        "تمت إضافة العام الدراسي بنجاح.",
      )
    }
  }

  fun setCurrentYear(yearId: String) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.setCurrentAcademicYear(schoolId, state.activeRole, state.activeProfileId, yearId),
        "تم تفعيل العام الدراسي المحدد.",
      )
    }
  }

  fun setYearArchived(yearId: String, archived: Boolean) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.setAcademicYearArchived(schoolId, state.activeRole, state.activeProfileId, yearId, archived),
        if (archived) "تمت أرشفة العام الدراسي." else "تمت استعادة العام الدراسي.",
      )
    }
  }

  fun deleteYear(yearId: String) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.deleteAcademicYear(schoolId, state.activeRole, state.activeProfileId, yearId),
        "تم حذف العام الدراسي.",
      )
    }
  }

  fun createGradeLevel(nameAr: String, stageType: SchoolStageType, sortOrder: Int) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.createGradeLevel(schoolId, state.activeRole, state.activeProfileId, nameAr, stageType, sortOrder),
        "تمت إضافة الصف الدراسي.",
      )
    }
  }

  fun updateGradeLevel(id: String, nameAr: String, stageType: SchoolStageType, sortOrder: Int) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.updateGradeLevel(schoolId, state.activeRole, state.activeProfileId, id, nameAr, stageType, sortOrder),
        "تم تعديل الصف الدراسي.",
      )
    }
  }

  fun setGradeArchived(id: String, archived: Boolean) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.setGradeLevelArchived(schoolId, state.activeRole, state.activeProfileId, id, archived),
        if (archived) "تمت أرشفة الصف." else "تمت استعادة الصف.",
      )
    }
  }

  fun deleteGradeLevel(id: String) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.deleteGradeLevel(schoolId, state.activeRole, state.activeProfileId, id),
        "تم حذف الصف الدراسي.",
      )
    }
  }

  fun createSection(yearId: String, gradeId: String, nameAr: String, capacity: Int, roomLabel: String) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.createSection(schoolId, state.activeRole, state.activeProfileId, yearId, gradeId, nameAr, capacity, roomLabel),
        "تمت إضافة الشعبة الدراسية.",
      )
    }
  }

  fun updateSection(id: String, nameAr: String, capacity: Int, roomLabel: String) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.updateSection(schoolId, state.activeRole, state.activeProfileId, id, nameAr, capacity, roomLabel),
        "تم تعديل بيانات الشعبة.",
      )
    }
  }

  fun setSectionArchived(id: String, archived: Boolean) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.setSectionArchived(schoolId, state.activeRole, state.activeProfileId, id, archived),
        if (archived) "تمت أرشفة الشعبة." else "تمت استعادة الشعبة.",
      )
    }
  }

  fun deleteSection(id: String) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.deleteSection(schoolId, state.activeRole, state.activeProfileId, id),
        "تم حذف الشعبة الدراسية.",
      )
    }
  }

  fun createSubject(nameAr: String, code: String, weeklyHours: Int) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.createSubject(schoolId, state.activeRole, state.activeProfileId, nameAr, code, weeklyHours),
        "تمت إضافة المادة الدراسية.",
      )
    }
  }

  fun updateSubject(id: String, nameAr: String, code: String, weeklyHours: Int) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.updateSubject(schoolId, state.activeRole, state.activeProfileId, id, nameAr, code, weeklyHours),
        "تم تعديل المادة الدراسية.",
      )
    }
  }

  fun setSubjectArchived(id: String, archived: Boolean) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.setSubjectArchived(schoolId, state.activeRole, state.activeProfileId, id, archived),
        if (archived) "تمت أرشفة المادة." else "تمت استعادة المادة.",
      )
    }
  }

  fun deleteSubject(id: String) {
    val schoolId = schoolIdOrNull() ?: return
    val state = _uiState.value
    viewModelScope.launch {
      handleResult(
        schoolAdminRepo.deleteSubject(schoolId, state.activeRole, state.activeProfileId, id),
        "تم حذف المادة الدراسية.",
      )
    }
  }

  private fun <T> handleResult(result: LocalRepositoryResult<T>, successMessage: String) {
    val banner = when (result) {
      is LocalRepositoryResult.Success -> UserFeedbackBanner(successMessage, FeedbackTone.SUCCESS)
      is LocalRepositoryResult.Denied -> UserFeedbackBanner(result.decision.reasonAr, FeedbackTone.ERROR)
      is LocalRepositoryResult.ValidationError -> UserFeedbackBanner(result.messageAr, FeedbackTone.WARNING)
      is LocalRepositoryResult.NotFound -> UserFeedbackBanner(result.messageAr, FeedbackTone.WARNING)
      is LocalRepositoryResult.Failure -> UserFeedbackBanner(result.messageAr, FeedbackTone.ERROR)
    }
    _uiState.update { it.copy(banner = banner) }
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
