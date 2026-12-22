package com.iraqischool.platform.local.ui.attendance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.model.AttendanceRecordModel
import com.iraqischool.platform.local.model.AttendanceStats
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.GradeCalculator
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAppContainer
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
import kotlinx.coroutines.launch

data class AttendanceUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val records: List<AttendanceRecordModel> = emptyList(),
  val sections: List<SectionModel> = emptyList(),
  val students: List<StudentModel> = emptyList(),
  val deniedMessageAr: String? = null,
  val searchQuery: String = "",
  val sectionFilterId: String? = null,
  val dateFilterIso: String = "",
  val statusFilter: AttendanceStatus? = null,
  val banner: UserFeedbackBanner? = null,
) {
  val filteredRecords: List<AttendanceRecordModel>
    get() = records.filter { r ->
      val secOk = sectionFilterId == null || r.sectionId == sectionFilterId
      val dateOk = dateFilterIso.isBlank() || r.attendanceDateIso.contains(dateFilterIso.trim())
      val statusOk = statusFilter == null || r.status == statusFilter
      val q = searchQuery.trim()
      val queryOk = q.isEmpty() ||
        r.studentName.contains(q, ignoreCase = true) ||
        r.studentCode.contains(q, ignoreCase = true) ||
        r.sectionDisplayLabel.contains(q, ignoreCase = true)
      secOk && dateOk && statusOk && queryOk
    }

  val stats: AttendanceStats
    get() = GradeCalculator.computeAttendanceStats(filteredRecords)
}

@OptIn(ExperimentalCoroutinesApi::class)
class AttendanceViewModel(
  private val attendanceRepo: AttendanceRepository,
  private val schoolAdminRepo: SchoolAdminRepository,
  private val studentRepo: StudentManagementRepository,
  private val sessionManager: LocalSessionManager,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AttendanceUiState())
  val uiState: StateFlow<AttendanceUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      sessionManager.sessionFlow.flatMapLatest { session ->
        val schoolId = session.activeSchoolId
        if (schoolId.isNullOrBlank()) {
          flowOf(null)
        } else {
          combine(
            attendanceRepo.observeAttendanceRecords(schoolId, session.activeRole),
            schoolAdminRepo.observeSchoolAdminSnapshot(schoolId, session.activeRole),
            studentRepo.observeStudents(schoolId, session.activeRole),
          ) { attRes, schoolRes, stdRes ->
            Payload(session, attRes, schoolRes, stdRes)
          }
        }
      }.collect { payload ->
        if (payload == null) return@collect
        val schoolSnap = (payload.schoolRes as? LocalRepositoryResult.Success)?.data
        val students = (payload.stdRes as? LocalRepositoryResult.Success)?.data.orEmpty().filter { !it.isArchived }
        _uiState.update { current ->
          when (val attRes = payload.attRes) {
            is LocalRepositoryResult.Success -> current.copy(
              isLoading = false,
              schoolId = payload.session.activeSchoolId ?: "",
              activeRole = payload.session.activeRole,
              activeProfileId = payload.session.activeProfileId ?: "",
              records = attRes.data,
              sections = schoolSnap?.sections.orEmpty().filter { !it.isArchived },
              students = students,
              deniedMessageAr = null,
            )
            is LocalRepositoryResult.Denied -> current.copy(
              isLoading = false,
              schoolId = payload.session.activeSchoolId ?: "",
              activeRole = payload.session.activeRole,
              activeProfileId = payload.session.activeProfileId ?: "",
              records = emptyList(),
              deniedMessageAr = attRes.decision.reasonAr,
            )
            is LocalRepositoryResult.NotFound -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(attRes.messageAr, FeedbackTone.WARNING),
            )
            is LocalRepositoryResult.ValidationError -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(attRes.messageAr, FeedbackTone.WARNING),
            )
            is LocalRepositoryResult.Failure -> current.copy(
              isLoading = false,
              banner = UserFeedbackBanner(attRes.messageAr, FeedbackTone.ERROR),
            )
          }
        }
      }
    }
  }

  fun updateSearch(query: String) = _uiState.update { it.copy(searchQuery = query) }
  fun selectSectionFilter(sectionId: String?) = _uiState.update { it.copy(sectionFilterId = sectionId) }
  fun updateDateFilter(dateIso: String) = _uiState.update { it.copy(dateFilterIso = dateIso) }
  fun selectStatusFilter(status: AttendanceStatus?) = _uiState.update { it.copy(statusFilter = status) }
  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun recordAttendance(
    sectionId: String,
    studentId: String,
    dateIso: String,
    status: AttendanceStatus,
    note: String,
  ) {
    val state = _uiState.value
    if (state.schoolId.isBlank()) return
    viewModelScope.launch {
      handleResult(
        attendanceRepo.recordAttendance(
          schoolId = state.schoolId,
          actorRole = state.activeRole,
          actorProfileId = state.activeProfileId,
          sectionId = sectionId,
          studentId = studentId,
          attendanceDateIso = dateIso,
          status = status,
          note = note,
        ),
        "تم تسجيل حالة الحضور بنجاح.",
      )
    }
  }

  fun updateRecord(recordId: String, newStatus: AttendanceStatus, note: String) {
    val state = _uiState.value
    if (state.schoolId.isBlank()) return
    viewModelScope.launch {
      handleResult(
        attendanceRepo.updateAttendanceRecord(
          schoolId = state.schoolId,
          actorRole = state.activeRole,
          actorProfileId = state.activeProfileId,
          recordId = recordId,
          newStatus = newStatus,
          note = note,
        ),
        "تم تحديث سجل الحضور بنجاح.",
      )
    }
  }

  fun deleteRecord(recordId: String) {
    val state = _uiState.value
    if (state.schoolId.isBlank()) return
    viewModelScope.launch {
      handleResult(
        attendanceRepo.deleteAttendanceRecord(
          schoolId = state.schoolId,
          actorRole = state.activeRole,
          actorProfileId = state.activeProfileId,
          recordId = recordId,
        ),
        "تم حذف سجل الحضور.",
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

  private data class Payload(
    val session: com.iraqischool.platform.local.session.LocalSessionSnapshot,
    val attRes: LocalRepositoryResult<List<AttendanceRecordModel>>,
    val schoolRes: LocalRepositoryResult<com.iraqischool.platform.local.model.SchoolAdminSnapshot>,
    val stdRes: LocalRepositoryResult<List<StudentModel>>,
  )

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      AttendanceViewModel(
        attendanceRepo = container.attendanceRepository,
        schoolAdminRepo = container.schoolAdminRepository,
        studentRepo = container.studentRepository,
        sessionManager = container.sessionManager,
      ) as T
  }
}
