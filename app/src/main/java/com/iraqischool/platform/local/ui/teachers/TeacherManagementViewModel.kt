package com.iraqischool.platform.local.ui.teachers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.TeacherManagementRepository
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.TeacherModel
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

data class TeacherManagementUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val teachers: List<TeacherModel> = emptyList(),
  val academicYears: List<LocalAcademicYear> = emptyList(),
  val sections: List<SectionModel> = emptyList(),
  val subjects: List<SubjectModel> = emptyList(),
  val deniedMessageAr: String? = null,
  val searchQuery: String = "",
  val statusFilter: TeacherEmploymentStatus? = null,
  val showArchived: Boolean = false,
  val isSaving: Boolean = false,
  val banner: UserFeedbackBanner? = null,
) {
  val filteredTeachers: List<TeacherModel>
    get() = teachers.filter { t ->
      val archiveOk = showArchived || !t.isArchived
      val statusOk = statusFilter == null || t.employmentStatus == statusFilter
      val q = searchQuery.trim()
      val queryOk = q.isEmpty() ||
        t.fullName.contains(q, ignoreCase = true) ||
        t.employeeCode.contains(q, ignoreCase = true) ||
        t.specialization.contains(q, ignoreCase = true)
      archiveOk && statusOk && queryOk
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TeacherManagementViewModel(
  private val teacherRepo: TeacherManagementRepository,
  private val schoolAdminRepo: SchoolAdminRepository,
  private val sessionManager: LocalSessionManager,
) : ViewModel() {

  private val _uiState = MutableStateFlow(TeacherManagementUiState())
  val uiState: StateFlow<TeacherManagementUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)

  init {
    launchSafeObservation(
      operation = "teachers_observe",
      onError = { err ->
        _uiState.update { it.copy(isLoading = false, banner = UserFeedbackBanner(err.userMessageAr, err.tone)) }
      },
    ) {
      sessionManager.sessionFlow.flatMapLatest { session ->
        val schoolId = session.activeSchoolId
        if (schoolId.isNullOrBlank()) {
          flowOf(null)
        } else {
          combine(
            teacherRepo.observeTeachers(schoolId, session.activeRole),
            schoolAdminRepo.observeSchoolAdminSnapshot(schoolId, session.activeRole),
          ) { teacherRes, schoolRes ->
            Triple(session, teacherRes, schoolRes)
          }
        }
      }.collect { payload ->
        if (payload == null) return@collect
        val (session, teacherRes, schoolRes) = payload
        val schoolSnap = (schoolRes as? LocalRepositoryResult.Success)?.data
        _uiState.update { current ->
          when (teacherRes) {
            is LocalRepositoryResult.Success -> current.copy(
              isLoading = false,
              schoolId = session.activeSchoolId ?: "",
              activeRole = session.activeRole,
              activeProfileId = session.activeProfileId ?: "",
              teachers = teacherRes.data,
              academicYears = schoolSnap?.academicYears.orEmpty(),
              sections = schoolSnap?.sections.orEmpty().filter { !it.isArchived },
              subjects = schoolSnap?.subjects.orEmpty().filter { !it.isArchived },
              deniedMessageAr = null,
            )
            is LocalRepositoryResult.Denied -> current.copy(
              isLoading = false,
              schoolId = session.activeSchoolId ?: "",
              activeRole = session.activeRole,
              activeProfileId = session.activeProfileId ?: "",
              teachers = emptyList(),
              deniedMessageAr = teacherRes.decision.reasonAr,
            )
            is LocalRepositoryResult.NotFound -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(teacherRes.messageAr, FeedbackTone.WARNING),
            )
            is LocalRepositoryResult.ValidationError -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(teacherRes.messageAr, FeedbackTone.WARNING),
            )
            is LocalRepositoryResult.Failure -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(teacherRes.messageAr, FeedbackTone.ERROR),
            )
          }
        }
      }
    }
  }

  fun updateSearch(q: String) = _uiState.update { it.copy(searchQuery = q) }
  fun selectStatusFilter(status: TeacherEmploymentStatus?) = _uiState.update { it.copy(statusFilter = status) }
  fun toggleShowArchived() = _uiState.update { it.copy(showArchived = !it.showArchived) }
  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun createTeacher(
    code: String,
    name: String,
    specialization: String,
    phone: String,
    email: String,
    hireDateIso: String,
    status: TeacherEmploymentStatus,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("teachers_create", "تمت إضافة المعلم بنجاح.", onSuccess, onFailure) { state ->
    teacherRepo.createTeacher(
      state.schoolId, state.activeRole, state.activeProfileId,
      code, name, specialization, phone, email, hireDateIso, status,
    )
  }

  fun updateTeacher(
    teacherId: String,
    code: String,
    name: String,
    specialization: String,
    phone: String,
    email: String,
    hireDateIso: String,
    status: TeacherEmploymentStatus,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("teachers_update", "تم تحديث بيانات المعلم.", onSuccess, onFailure) { state ->
    teacherRepo.updateTeacher(
      state.schoolId, state.activeRole, state.activeProfileId,
      teacherId, code, name, specialization, phone, email, hireDateIso, status,
    )
  }

  fun setTeacherArchived(teacherId: String, archived: Boolean) = runMutation(
    "teachers_archive",
    if (archived) "تمت أرشفة سجل المعلم." else "تمت استعادة سجل المعلم.",
  ) { state ->
    teacherRepo.setTeacherArchived(state.schoolId, state.activeRole, state.activeProfileId, teacherId, archived)
  }

  fun deleteTeacher(
    teacherId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("teachers_delete", "تم حذف سجل المعلم.", onSuccess, onFailure) { state ->
    teacherRepo.deleteTeacher(state.schoolId, state.activeRole, state.activeProfileId, teacherId)
  }

  fun assignTeacher(
    academicYearId: String,
    teacherId: String,
    sectionId: String,
    subjectId: String,
    weeklyPeriods: Int,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("teachers_assign", "تم حفظ إسناد التدريس للمعلم.", onSuccess, onFailure) { state ->
    teacherRepo.assignTeacherToSectionSubject(
      state.schoolId, state.activeRole, state.activeProfileId,
      academicYearId, teacherId, sectionId, subjectId, weeklyPeriods,
    )
  }

  fun removeAssignment(
    assignmentId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("teachers_remove_assignment", "تم إلغاء الإسناد.", onSuccess, onFailure) { state ->
    teacherRepo.removeAssignment(state.schoolId, state.activeRole, state.activeProfileId, assignmentId)
  }

  private fun <T> runMutation(
    operation: String,
    successMessage: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
    block: suspend (TeacherManagementUiState) -> LocalRepositoryResult<T>,
  ) {
    val state = _uiState.value
    if (state.schoolId.isBlank()) return
    launchSafeMutation(
      operation = operation,
      inFlightGuard = mutationGuard,
      successMessage = successMessage,
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { onSuccess() },
      onFailure = onFailure,
    ) {
      block(state)
    }
  }

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      TeacherManagementViewModel(
        teacherRepo = container.teacherRepository,
        schoolAdminRepo = container.schoolAdminRepository,
        sessionManager = container.sessionManager,
      ) as T
  }
}
