package com.iraqischool.platform.local.ui.students

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel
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

data class StudentManagementUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val students: List<StudentModel> = emptyList(),
  val gradeLevels: List<GradeLevelModel> = emptyList(),
  val sections: List<SectionModel> = emptyList(),
  val deniedMessageAr: String? = null,
  val searchQuery: String = "",
  val gradeFilterId: String? = null,
  val sectionFilterId: String? = null,
  val statusFilter: StudentEnrollmentStatus? = null,
  val showArchived: Boolean = false,
  val isSaving: Boolean = false,
  val banner: UserFeedbackBanner? = null,
) {
  val filteredStudents: List<StudentModel>
    get() = students.filter { s ->
      val archiveOk = showArchived || !s.isArchived
      val gradeOk = gradeFilterId == null || s.gradeLevelId == gradeFilterId
      val sectionOk = sectionFilterId == null || s.sectionId == sectionFilterId
      val statusOk = statusFilter == null || s.enrollmentStatus == statusFilter
      val q = searchQuery.trim()
      val queryOk = q.isEmpty() ||
        s.fullName.contains(q, ignoreCase = true) ||
        s.studentCode.contains(q, ignoreCase = true) ||
        s.guardianName.contains(q, ignoreCase = true) ||
        s.guardianPhone.contains(q, ignoreCase = true)
      archiveOk && gradeOk && sectionOk && statusOk && queryOk
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class StudentManagementViewModel(
  private val studentRepo: StudentManagementRepository,
  private val schoolAdminRepo: SchoolAdminRepository,
  private val sessionManager: LocalSessionManager,
) : ViewModel() {

  private val _uiState = MutableStateFlow(StudentManagementUiState())
  val uiState: StateFlow<StudentManagementUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)

  init {
    launchSafeObservation(
      operation = "students_observe",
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
            studentRepo.observeStudents(schoolId, session.activeRole, session.activeProfileId),
            schoolAdminRepo.observeSchoolAdminSnapshot(schoolId, session.activeRole, session.activeProfileId),
          ) { studentRes, schoolRes ->
            Triple(session, studentRes, schoolRes)
          }
        }
      }.collect { payload ->
        if (payload == null) return@collect
        val (session, studentRes, schoolRes) = payload
        val schoolSnap = (schoolRes as? LocalRepositoryResult.Success)?.data
        _uiState.update { current ->
          when (studentRes) {
            is LocalRepositoryResult.Success -> current.copy(
              isLoading = false,
              schoolId = session.activeSchoolId ?: "",
              activeRole = session.activeRole,
              activeProfileId = session.activeProfileId ?: "",
              students = studentRes.data,
              gradeLevels = schoolSnap?.gradeLevels.orEmpty().filter { !it.isArchived },
              sections = schoolSnap?.sections.orEmpty().filter { !it.isArchived },
              deniedMessageAr = null,
            )
            is LocalRepositoryResult.Denied -> current.copy(
              isLoading = false,
              schoolId = session.activeSchoolId ?: "",
              activeRole = session.activeRole,
              activeProfileId = session.activeProfileId ?: "",
              students = emptyList(),
              deniedMessageAr = studentRes.decision.reasonAr,
            )
            is LocalRepositoryResult.NotFound -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(studentRes.messageAr, FeedbackTone.WARNING),
            )
            is LocalRepositoryResult.ValidationError -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(studentRes.messageAr, FeedbackTone.WARNING),
            )
            is LocalRepositoryResult.Failure -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(studentRes.messageAr, FeedbackTone.ERROR),
            )
          }
        }
      }
    }
  }

  fun updateSearch(q: String) = _uiState.update { it.copy(searchQuery = q) }
  fun selectGradeFilter(gradeId: String?) = _uiState.update { it.copy(gradeFilterId = gradeId, sectionFilterId = null) }
  fun selectSectionFilter(sectionId: String?) = _uiState.update { it.copy(sectionFilterId = sectionId) }
  fun selectStatusFilter(status: StudentEnrollmentStatus?) = _uiState.update { it.copy(statusFilter = status) }
  fun toggleShowArchived() = _uiState.update { it.copy(showArchived = !it.showArchived) }
  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun createStudent(
    sectionId: String,
    studentCode: String,
    fullName: String,
    gender: StudentGender,
    dateOfBirthIso: String,
    guardianName: String,
    guardianPhone: String,
    address: String,
    status: StudentEnrollmentStatus,
    notes: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("students_create", "تم تسجيل الطالب بنجاح.", onSuccess, onFailure) { state ->
    studentRepo.createStudent(
      state.schoolId, state.activeRole, state.activeProfileId,
      sectionId, studentCode, fullName, gender, dateOfBirthIso,
      guardianName, guardianPhone, address, status, notes,
    )
  }

  fun updateStudent(
    studentId: String,
    sectionId: String,
    studentCode: String,
    fullName: String,
    gender: StudentGender,
    dateOfBirthIso: String,
    guardianName: String,
    guardianPhone: String,
    address: String,
    status: StudentEnrollmentStatus,
    notes: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("students_update", "تم تعديل بيانات الطالب بنجاح.", onSuccess, onFailure) { state ->
    studentRepo.updateStudent(
      state.schoolId, state.activeRole, state.activeProfileId,
      studentId, sectionId, studentCode, fullName, gender, dateOfBirthIso,
      guardianName, guardianPhone, address, status, notes,
    )
  }

  fun transferStudent(
    studentId: String,
    targetSectionId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("students_transfer", "تم نقل الطالب إلى الشعبة الجديدة.", onSuccess, onFailure) { state ->
    studentRepo.transferStudentToSection(
      state.schoolId, state.activeRole, state.activeProfileId, studentId, targetSectionId,
    )
  }

  fun setStudentArchived(studentId: String, archived: Boolean) = runMutation(
    "students_archive",
    if (archived) "تمت أرشفة سجل الطالب." else "تمت استعادة سجل الطالب.",
  ) { state ->
    studentRepo.setStudentArchived(state.schoolId, state.activeRole, state.activeProfileId, studentId, archived)
  }

  fun deleteStudent(
    studentId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("students_delete", "تم حذف سجل الطالب.", onSuccess, onFailure) { state ->
    studentRepo.deleteStudent(state.schoolId, state.activeRole, state.activeProfileId, studentId)
  }

  private fun <T> runMutation(
    operation: String,
    successMessage: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
    block: suspend (StudentManagementUiState) -> LocalRepositoryResult<T>,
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
      StudentManagementViewModel(
        studentRepo = container.studentRepository,
        schoolAdminRepo = container.schoolAdminRepository,
        sessionManager = container.sessionManager,
      ) as T
  }
}
