package com.iraqischool.platform.local.ui.grades

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.model.ExamModel
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentGradeModel
import com.iraqischool.platform.local.model.StudentGradeSummary
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.SubjectModel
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

data class GradesExamsUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val exams: List<ExamModel> = emptyList(),
  val selectedExamId: String? = null,
  val selectedExamGrades: List<StudentGradeModel> = emptyList(),
  val studentSummaries: List<StudentGradeSummary> = emptyList(),
  val sections: List<SectionModel> = emptyList(),
  val subjects: List<SubjectModel> = emptyList(),
  val students: List<StudentModel> = emptyList(),
  val deniedMessageAr: String? = null,
  val statusFilter: GradeWorkflowStatus? = null,
  val searchQuery: String = "",
  val isSaving: Boolean = false,
  val banner: UserFeedbackBanner? = null,
) {
  val selectedExam: ExamModel?
    get() = exams.firstOrNull { it.id == selectedExamId }

  val filteredExams: List<ExamModel>
    get() = exams.filter { e ->
      val statusOk = statusFilter == null || e.workflowStatus == statusFilter
      val q = searchQuery.trim()
      val queryOk = q.isEmpty() ||
        e.title.contains(q, ignoreCase = true) ||
        e.subjectNameAr.contains(q, ignoreCase = true) ||
        e.sectionDisplayLabel.contains(q, ignoreCase = true)
      statusOk && queryOk
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class GradesExamsViewModel(
  private val gradesRepo: GradesExamsRepository,
  private val schoolAdminRepo: SchoolAdminRepository,
  private val studentRepo: StudentManagementRepository,
  private val sessionManager: LocalSessionManager,
) : ViewModel() {

  private val _uiState = MutableStateFlow(GradesExamsUiState())
  val uiState: StateFlow<GradesExamsUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)

  private val selectedExamIdFlow = MutableStateFlow<String?>(null)

  init {
    launchSafeObservation(
      operation = "grades_exams_observe",
      onError = { err ->
        _uiState.update { it.copy(isLoading = false, banner = UserFeedbackBanner(err.userMessageAr, err.tone)) }
      },
    ) {
      combine(sessionManager.sessionFlow, selectedExamIdFlow) { session, examId ->
        session to examId
      }.flatMapLatest { (session, examId) ->
        val schoolId = session.activeSchoolId
        if (schoolId.isNullOrBlank()) {
          flowOf(null)
        } else {
          val gradesFlow = if (examId.isNullOrBlank()) {
            flowOf(LocalRepositoryResult.Success(emptyList()))
          } else {
            gradesRepo.observeGradesForExam(schoolId, session.activeRole, examId, session.activeProfileId)
          }
          combine(
            gradesRepo.observeExams(schoolId, session.activeRole, session.activeProfileId),
            gradesFlow,
            gradesRepo.observeStudentGradeSummaries(schoolId, session.activeRole, session.activeProfileId),
            schoolAdminRepo.observeSchoolAdminSnapshot(schoolId, session.activeRole, session.activeProfileId),
            studentRepo.observeStudents(schoolId, session.activeRole, session.activeProfileId),
          ) { examsRes, gradesRes, summariesRes, schoolRes, stdRes ->
            Payload(session, examId, examsRes, gradesRes, summariesRes, schoolRes, stdRes)
          }
        }
      }.collect { p ->
        if (p == null) return@collect
        val schoolSnap = (p.schoolRes as? LocalRepositoryResult.Success)?.data
        val students = (p.stdRes as? LocalRepositoryResult.Success)?.data.orEmpty().filter { !it.isArchived }
        val summaries = (p.summariesRes as? LocalRepositoryResult.Success)?.data.orEmpty()
        val grades = (p.gradesRes as? LocalRepositoryResult.Success)?.data.orEmpty()
        _uiState.update { current ->
          when (val examsRes = p.examsRes) {
            is LocalRepositoryResult.Success -> current.copy(
              isLoading = false,
              schoolId = p.session.activeSchoolId ?: "",
              activeRole = p.session.activeRole,
              activeProfileId = p.session.activeProfileId ?: "",
              exams = examsRes.data,
              selectedExamId = p.selectedExamId,
              selectedExamGrades = grades,
              studentSummaries = summaries,
              sections = schoolSnap?.sections.orEmpty().filter { !it.isArchived },
              subjects = schoolSnap?.subjects.orEmpty().filter { !it.isArchived },
              students = students,
              deniedMessageAr = null,
            )
            is LocalRepositoryResult.Denied -> current.copy(
              isLoading = false,
              schoolId = p.session.activeSchoolId ?: "",
              activeRole = p.session.activeRole,
              activeProfileId = p.session.activeProfileId ?: "",
              exams = emptyList(),
              selectedExamId = null,
              selectedExamGrades = emptyList(),
              studentSummaries = emptyList(),
              deniedMessageAr = examsRes.decision.reasonAr,
            )
            is LocalRepositoryResult.NotFound -> current.copy(isLoading = false, banner = UserFeedbackBanner(examsRes.messageAr, FeedbackTone.WARNING))
            is LocalRepositoryResult.ValidationError -> current.copy(isLoading = false, banner = UserFeedbackBanner(examsRes.messageAr, FeedbackTone.WARNING))
            is LocalRepositoryResult.Failure -> current.copy(isLoading = false, banner = UserFeedbackBanner(examsRes.messageAr, FeedbackTone.ERROR))
          }
        }
      }
    }
  }

  fun selectExam(examId: String?) {
    selectedExamIdFlow.value = examId
    _uiState.update { it.copy(selectedExamId = examId) }
  }

  fun updateSearch(query: String) = _uiState.update { it.copy(searchQuery = query) }
  fun selectStatusFilter(status: GradeWorkflowStatus?) = _uiState.update { it.copy(statusFilter = status) }
  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun createExam(
    sectionId: String,
    subjectId: String,
    title: String,
    examType: ExamType,
    dateIso: String,
    maxScore: Double,
    passingScore: Double,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation(
    operation = "grades_create_exam",
    successMessage = "تم إنشاء الامتحان بنجاح (بحالة مسودة).",
    onSuccess = { onSuccess() },
    onFailure = onFailure,
  ) { state ->
    gradesRepo.createExam(
      schoolId = state.schoolId,
      actorRole = state.activeRole,
      actorProfileId = state.activeProfileId,
      sectionId = sectionId,
      subjectId = subjectId,
      title = title,
      examType = examType,
      examDateIso = dateIso,
      maxScore = maxScore,
      passingScore = passingScore,
    )
  }

  fun saveGrade(
    examId: String,
    studentId: String,
    score: Double,
    note: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation(
    operation = "grades_save_grade",
    successMessage = "تم حفظ درجة الطالب بنجاح.",
    onSuccess = { onSuccess() },
    onFailure = onFailure,
  ) { state ->
    gradesRepo.recordOrUpdateStudentGrade(
      schoolId = state.schoolId,
      actorRole = state.activeRole,
      actorProfileId = state.activeProfileId,
      examId = examId,
      studentId = studentId,
      score = score,
      note = note,
    )
  }

  fun submitForReview(examId: String) =
    runMutation("grades_submit_review", "تم إرسال الامتحان للمراجعة.") { state ->
      gradesRepo.submitExamForReview(state.schoolId, state.activeRole, state.activeProfileId, examId)
    }

  fun approveAndLock(examId: String) =
    runMutation("grades_approve_lock", "تم اعتماد وقفل الدرجات نهائياً.") { state ->
      gradesRepo.approveAndLockExam(state.schoolId, state.activeRole, state.activeProfileId, examId)
    }

  fun returnToDraft(
    examId: String,
    reason: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation(
    operation = "grades_return_draft",
    successMessage = "تم إرجاع الامتحان إلى مسودة.",
    onSuccess = { onSuccess() },
    onFailure = onFailure,
  ) { state ->
    gradesRepo.returnExamToDraft(state.schoolId, state.activeRole, state.activeProfileId, examId, reason)
  }

  fun reopenLockedExam(
    examId: String,
    reason: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation(
    operation = "grades_reopen_locked",
    successMessage = "تمت إعادة فتح الامتحان للمراجعة مع توثيق السبب.",
    onSuccess = { onSuccess() },
    onFailure = onFailure,
  ) { state ->
    gradesRepo.reopenLockedExam(state.schoolId, state.activeRole, state.activeProfileId, examId, reason)
  }

  fun deleteExam(
    examId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) =
    runMutation(
      operation = "grades_delete_exam",
      successMessage = "تم حذف الامتحان.",
      onSuccess = {
        if (selectedExamIdFlow.value == examId) {
          selectExam(null)
        }
        onSuccess()
      },
      onFailure = onFailure,
    ) { state ->
      gradesRepo.deleteExam(state.schoolId, state.activeRole, state.activeProfileId, examId)
    }

  private fun <T> runMutation(
    operation: String,
    successMessage: String,
    onSuccess: (T) -> Unit = {},
    onFailure: (String) -> Unit = {},
    block: suspend (GradesExamsUiState) -> LocalRepositoryResult<T>,
  ) {
    val state = _uiState.value
    if (state.schoolId.isBlank()) return
    launchSafeMutation(
      operation = operation,
      inFlightGuard = mutationGuard,
      successMessage = successMessage,
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = onSuccess,
      onFailure = onFailure,
    ) {
      block(state)
    }
  }

  private data class Payload(
    val session: com.iraqischool.platform.local.session.LocalSessionSnapshot,
    val selectedExamId: String?,
    val examsRes: LocalRepositoryResult<List<ExamModel>>,
    val gradesRes: LocalRepositoryResult<List<StudentGradeModel>>,
    val summariesRes: LocalRepositoryResult<List<StudentGradeSummary>>,
    val schoolRes: LocalRepositoryResult<com.iraqischool.platform.local.model.SchoolAdminSnapshot>,
    val stdRes: LocalRepositoryResult<List<StudentModel>>,
  )

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      GradesExamsViewModel(
        gradesRepo = container.gradesExamsRepository,
        schoolAdminRepo = container.schoolAdminRepository,
        studentRepo = container.studentRepository,
        sessionManager = container.sessionManager,
      ) as T
  }
}
