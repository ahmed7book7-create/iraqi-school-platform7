package com.iraqischool.platform.local.ui.attendance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.BulkAttendanceEntry
import com.iraqischool.platform.local.data.repository.BulkAttendanceResult
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.model.AttendanceRecordModel
import com.iraqischool.platform.local.model.AttendanceStats
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.GradeCalculator
import com.iraqischool.platform.local.model.SectionModel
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

data class AttendanceUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val todayIso: String = CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()),
  val records: List<AttendanceRecordModel> = emptyList(),
  val sections: List<SectionModel> = emptyList(),
  val students: List<StudentModel> = emptyList(),
  val deniedMessageAr: String? = null,
  val searchQuery: String = "",
  val sectionFilterId: String? = null,
  val dateFilterIso: String = "",
  val statusFilter: AttendanceStatus? = null,
  val isSaving: Boolean = false,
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
  private val todayIsoProvider: () -> String = { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) },
) : ViewModel() {

  private val _uiState = MutableStateFlow(AttendanceUiState(todayIso = todayIsoProvider()))
  val uiState: StateFlow<AttendanceUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)

  init {
    launchSafeObservation(
      operation = "attendance_observe",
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
            attendanceRepo.observeAttendanceRecords(schoolId, session.activeRole, session.activeProfileId),
            schoolAdminRepo.observeSchoolAdminSnapshot(schoolId, session.activeRole, session.activeProfileId),
            studentRepo.observeStudents(schoolId, session.activeRole, session.activeProfileId),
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
              todayIso = todayIsoProvider(),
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
              todayIso = todayIsoProvider(),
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
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("attendance_record", "تم تسجيل حالة الحضور بنجاح.", onSuccess, onFailure) { state ->
    attendanceRepo.recordAttendance(
      schoolId = state.schoolId,
      actorRole = state.activeRole,
      actorProfileId = state.activeProfileId,
      sectionId = sectionId,
      studentId = studentId,
      attendanceDateIso = dateIso,
      status = status,
      note = note,
    )
  }

  fun recordAttendanceBatch(
    sectionId: String,
    dateIso: String,
    entries: List<BulkAttendanceEntry>,
    onSuccess: (BulkAttendanceResult) -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) {
    val state = _uiState.value
    if (state.schoolId.isBlank()) return
    launchSafeMutation(
      operation = "attendance_record_batch",
      inFlightGuard = mutationGuard,
      successMessage = "تم حفظ جلسة الحضور الجماعي بنجاح.",
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { res ->
        val msg = when {
          res.insertedCount == 0 && res.skippedExistingCount > 0 ->
            "جميع الطلاب المحددين (${res.skippedExistingCount}) مسجلون مسبقاً لهذا التاريخ ولم يُستبدل أي سجل."
          res.skippedExistingCount > 0 ->
            "تم حفظ حضور ${res.insertedCount} طالب وتُرك ${res.skippedExistingCount} سجل مسجل مسبقاً دون تعديل."
          else ->
            "تم حفظ جلسة الحضور الجماعي بنجاح (${res.insertedCount} طالب)."
        }
        val tone = if (res.insertedCount == 0 && res.skippedExistingCount > 0) FeedbackTone.INFO else FeedbackTone.SUCCESS
        _uiState.update { it.copy(banner = UserFeedbackBanner(msg, tone)) }
        onSuccess(res)
      },
      onFailure = onFailure,
    ) {
      attendanceRepo.recordAttendanceBatch(
        schoolId = state.schoolId,
        actorRole = state.activeRole,
        actorProfileId = state.activeProfileId,
        sectionId = sectionId,
        attendanceDateIso = dateIso,
        entries = entries,
      )
    }
  }

  fun updateRecord(
    recordId: String,
    newStatus: AttendanceStatus,
    note: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("attendance_update", "تم تحديث سجل الحضور بنجاح.", onSuccess, onFailure) { state ->
    attendanceRepo.updateAttendanceRecord(
      schoolId = state.schoolId,
      actorRole = state.activeRole,
      actorProfileId = state.activeProfileId,
      recordId = recordId,
      newStatus = newStatus,
      note = note,
    )
  }

  fun deleteRecord(
    recordId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("attendance_delete", "تم حذف سجل الحضور.", onSuccess, onFailure) { state ->
    attendanceRepo.deleteAttendanceRecord(
      schoolId = state.schoolId,
      actorRole = state.activeRole,
      actorProfileId = state.activeProfileId,
      recordId = recordId,
    )
  }

  private fun <T> runMutation(
    operation: String,
    successMessage: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
    block: suspend (AttendanceUiState) -> LocalRepositoryResult<T>,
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
