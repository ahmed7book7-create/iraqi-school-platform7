package com.iraqischool.platform.local.ui.grades

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.ExamModel
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentGradeModel
import com.iraqischool.platform.local.model.StudentGradeSummary
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.local.security.TeacherAssignmentPair
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeResolver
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
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class GradesExamsUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val todayIso: String = CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()),
  val academicYears: List<LocalAcademicYear> = emptyList(),
  val selectedAcademicYearId: String? = null,
  val exams: List<ExamModel> = emptyList(),
  val selectedExamId: String? = null,
  val selectedExamGrades: List<StudentGradeModel> = emptyList(),
  val studentSummaries: List<StudentGradeSummary> = emptyList(),
  val sections: List<SectionModel> = emptyList(),
  val subjects: List<SubjectModel> = emptyList(),
  val students: List<StudentModel> = emptyList(),
  val deniedMessageAr: String? = null,
  val statusFilter: GradeWorkflowStatus? = null,
  val subjectFilterId: String? = null,
  val sectionFilterId: String? = null,
  val termFilter: AcademicTerm? = null,
  val examTypeFilter: ExamType? = null,
  val searchQuery: String = "",
  val isTeacherScoped: Boolean = false,
  val assignedPairs: Set<TeacherAssignmentPair> = emptySet(),
  val isSaving: Boolean = false,
  val banner: UserFeedbackBanner? = null,
) {
  val selectedExam: ExamModel?
    get() = exams.firstOrNull { it.id == selectedExamId }

  val selectedAcademicYear: LocalAcademicYear?
    get() = academicYears.firstOrNull { it.id == selectedAcademicYearId }
      ?: academicYears.firstOrNull { it.isCurrent && !it.isArchived }
      ?: academicYears.firstOrNull()

  val canSelectAcademicYear: Boolean
    get() = activeRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL) && academicYears.size > 1

  val activeSheetFilterCount: Int
    get() = (if (statusFilter != null) 1 else 0) +
      (if (subjectFilterId != null) 1 else 0) +
      (if (sectionFilterId != null) 1 else 0) +
      (if (termFilter != null) 1 else 0) +
      (if (examTypeFilter != null) 1 else 0)

  val hasExamFilters: Boolean
    get() = searchQuery.isNotBlank() || activeSheetFilterCount > 0

  fun filterExams(
    status: GradeWorkflowStatus? = statusFilter,
    subjectId: String? = subjectFilterId,
    sectionId: String? = sectionFilterId,
    term: AcademicTerm? = termFilter,
    examType: ExamType? = examTypeFilter,
    query: String = searchQuery,
  ): List<ExamModel> = exams.filter { e ->
    val statusOk = status == null || e.workflowStatus == status
    val subjectOk = subjectId == null || e.subjectId == subjectId
    val sectionOk = sectionId == null || e.sectionId == sectionId
    val termOk = term == null || e.academicTerm == term
    val typeOk = examType == null || e.examType == examType
    val q = query.trim()
    val queryOk = q.isEmpty() ||
      e.title.contains(q, ignoreCase = true) ||
      e.subjectNameAr.contains(q, ignoreCase = true) ||
      e.sectionDisplayLabel.contains(q, ignoreCase = true) ||
      e.academicTerm.labelAr.contains(q, ignoreCase = true) ||
      e.examType.labelAr.contains(q, ignoreCase = true)
    statusOk && subjectOk && sectionOk && termOk && typeOk && queryOk
  }

  val filteredExams: List<ExamModel>
    get() = filterExams()

  val availableCreateSections: List<SectionModel>
    get() = if (activeRole == SchoolRole.TEACHER) {
      val allowedSectionIds = assignedPairs.map { it.sectionId }.toSet()
      sections.filter { it.id in allowedSectionIds }
    } else {
      sections
    }

  fun availableCreateSubjectsForSection(sectionId: String): List<SubjectModel> =
    if (activeRole == SchoolRole.TEACHER) {
      val allowedSubjectIds = assignedPairs
        .filter { it.sectionId == sectionId }
        .map { it.subjectId }
        .toSet()
      subjects.filter { it.id in allowedSubjectIds }
    } else {
      subjects
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class GradesExamsViewModel(
  private val gradesRepo: GradesExamsRepository,
  private val schoolAdminRepo: SchoolAdminRepository,
  private val studentRepo: StudentManagementRepository,
  private val sessionManager: LocalSessionManager,
  private val teacherScopeResolver: TeacherScopeResolver? = null,
  private val todayIsoProvider: () -> String = { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) },
) : ViewModel() {

  private val _uiState = MutableStateFlow(GradesExamsUiState(todayIso = todayIsoProvider()))
  val uiState: StateFlow<GradesExamsUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)

  private val selectedExamIdFlow = MutableStateFlow<String?>(null)
  private val selectedYearOverrideFlow = MutableStateFlow<String?>(null)

  init {
    launchSafeObservation(
      operation = "grades_exams_observe",
      onError = { err ->
        _uiState.update { it.copy(isLoading = false, banner = UserFeedbackBanner(err.userMessageAr, err.tone)) }
      },
    ) {
      combine(
        sessionManager.sessionFlow,
        selectedExamIdFlow,
        selectedYearOverrideFlow,
      ) { session, examId, yearOverride ->
        Triple(session, examId, yearOverride)
      }.flatMapLatest { (session, examId, yearOverride) ->
        val schoolId = session.activeSchoolId
        if (schoolId.isNullOrBlank()) {
          flowOf(null)
        } else {
          val schoolFlow = schoolAdminRepo.observeSchoolAdminSnapshot(
            schoolId,
            session.activeRole,
            session.activeProfileId,
          )
          val scopeFlow = TeacherScopeResolver.observeOrFailClosed(
            resolver = teacherScopeResolver,
            schoolId = schoolId,
            actorRole = session.activeRole,
            actorProfileId = session.activeProfileId,
          )
          val gradesFlow = if (examId.isNullOrBlank()) {
            flowOf(LocalRepositoryResult.Success(emptyList()))
          } else {
            gradesRepo.observeGradesForExam(schoolId, session.activeRole, examId, session.activeProfileId)
          }
          combine(schoolFlow, scopeFlow) { schoolRes, scope -> schoolRes to scope }
            .flatMapLatest { (schoolRes, scope) ->
              val schoolSnap = (schoolRes as? LocalRepositoryResult.Success)?.data
              val years = schoolSnap?.academicYears.orEmpty()
              val defaultYearId = years.firstOrNull { it.isCurrent && !it.isArchived }?.id
                ?: years.filter { !it.isArchived }.maxByOrNull { it.startDateIso }?.id
                ?: years.maxByOrNull { it.startDateIso }?.id
              val isLeadership = session.activeRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
              val effectiveYearId = when {
                scope is TeacherScope.Scoped -> scope.academicYearId
                isLeadership && !yearOverride.isNullOrBlank() && years.any { it.id == yearOverride } -> yearOverride
                else -> defaultYearId
              }
              combine(
                gradesRepo.observeExams(
                  schoolId = schoolId,
                  actorRole = session.activeRole,
                  actorProfileId = session.activeProfileId,
                  academicYearId = effectiveYearId,
                ),
                gradesFlow,
                gradesRepo.observeStudentGradeSummaries(
                  schoolId = schoolId,
                  actorRole = session.activeRole,
                  actorProfileId = session.activeProfileId,
                  academicYearId = effectiveYearId,
                ),
                studentRepo.observeStudents(schoolId, session.activeRole, session.activeProfileId),
              ) { examsRes, gradesRes, summariesRes, stdRes ->
                Payload(
                  session = session,
                  selectedExamId = examId,
                  effectiveYearId = effectiveYearId,
                  examsRes = examsRes,
                  gradesRes = gradesRes,
                  summariesRes = summariesRes,
                  schoolRes = schoolRes,
                  stdRes = stdRes,
                  teacherScope = scope,
                )
              }
            }
        }
      }.collect { p ->
        if (p == null) return@collect
        val schoolSnap = (p.schoolRes as? LocalRepositoryResult.Success)?.data
        val students = (p.stdRes as? LocalRepositoryResult.Success)?.data.orEmpty().filter { !it.isArchived }
        val summaries = (p.summariesRes as? LocalRepositoryResult.Success)?.data.orEmpty()
        val grades = (p.gradesRes as? LocalRepositoryResult.Success)?.data.orEmpty()
        val resolvedScoped = p.teacherScope as? TeacherScope.Scoped
        val assignedPairs = if (p.session.activeRole == SchoolRole.TEACHER) {
          resolvedScoped?.takeIf { it.canWrite }?.assignedPairs.orEmpty()
        } else {
          emptySet()
        }
        val activeSections = schoolSnap?.sections.orEmpty().filter { section ->
          !section.isArchived && when {
            resolvedScoped != null -> section.academicYearId == resolvedScoped.academicYearId
            p.effectiveYearId != null -> section.academicYearId == p.effectiveYearId
            else -> true
          }
        }
        val visibleYears = if (p.session.activeRole == SchoolRole.TEACHER && resolvedScoped != null) {
          schoolSnap?.academicYears.orEmpty().filter { it.id == resolvedScoped.academicYearId }
        } else {
          schoolSnap?.academicYears.orEmpty()
        }
        _uiState.update { current ->
          when (val examsRes = p.examsRes) {
            is LocalRepositoryResult.Success -> {
              val validSelectedExamId = p.selectedExamId?.takeIf { id -> examsRes.data.any { it.id == id } }
              if (p.selectedExamId != null && validSelectedExamId == null) {
                selectedExamIdFlow.value = null
              }
              current.copy(
                isLoading = false,
                schoolId = p.session.activeSchoolId ?: "",
                activeRole = p.session.activeRole,
                activeProfileId = p.session.activeProfileId ?: "",
                todayIso = todayIsoProvider(),
                academicYears = visibleYears,
                selectedAcademicYearId = p.effectiveYearId,
                exams = examsRes.data,
                selectedExamId = validSelectedExamId,
                selectedExamGrades = if (validSelectedExamId != null) grades else emptyList(),
                studentSummaries = summaries,
                sections = activeSections,
                subjects = schoolSnap?.subjects.orEmpty().filter { !it.isArchived },
                students = students,
                isTeacherScoped = p.session.activeRole == SchoolRole.TEACHER,
                assignedPairs = assignedPairs,
                deniedMessageAr = null,
              )
            }
            is LocalRepositoryResult.Denied -> current.copy(
              isLoading = false,
              schoolId = p.session.activeSchoolId ?: "",
              activeRole = p.session.activeRole,
              activeProfileId = p.session.activeProfileId ?: "",
              todayIso = todayIsoProvider(),
              academicYears = visibleYears,
              selectedAcademicYearId = p.effectiveYearId,
              exams = emptyList(),
              selectedExamId = null,
              selectedExamGrades = emptyList(),
              studentSummaries = emptyList(),
              isTeacherScoped = p.session.activeRole == SchoolRole.TEACHER,
              assignedPairs = emptySet(),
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

  fun selectAcademicYear(yearId: String) {
    if (_uiState.value.activeRole !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)) return
    if (yearId.isBlank()) return
    selectedExamIdFlow.value = null
    selectedYearOverrideFlow.value = yearId
    _uiState.update {
      it.copy(
        selectedAcademicYearId = yearId,
        selectedExamId = null,
        sectionFilterId = null,
      )
    }
  }

  fun updateSearch(query: String) = _uiState.update { it.copy(searchQuery = query) }
  fun selectSectionFilter(sectionId: String?) = _uiState.update { it.copy(sectionFilterId = sectionId) }
  fun selectStatusFilter(status: GradeWorkflowStatus?) = _uiState.update { it.copy(statusFilter = status) }

  fun applyExamFilters(
    status: GradeWorkflowStatus?,
    subjectId: String?,
    sectionId: String?,
    term: AcademicTerm?,
    examType: ExamType?,
  ) = _uiState.update {
    it.copy(
      statusFilter = status,
      subjectFilterId = subjectId,
      sectionFilterId = sectionId,
      termFilter = term,
      examTypeFilter = examType,
    )
  }

  fun clearExamFilters() = _uiState.update {
    it.copy(
      statusFilter = null,
      subjectFilterId = null,
      sectionFilterId = null,
      termFilter = null,
      examTypeFilter = null,
    )
  }

  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun createExam(
    sectionId: String,
    subjectId: String,
    title: String,
    examType: ExamType,
    dateIso: String,
    maxScore: Double,
    passingScore: Double,
    academicTerm: AcademicTerm = AcademicTerm.UNSPECIFIED,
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
      academicTerm = academicTerm,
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

  /**
   * Saves multiple unrecorded grades sequentially through the single authoritative
   * [GradesExamsRepository.recordOrUpdateStudentGrade] path so every row passes
   * RBAC, TeacherScopeResolver, lock state, bounds, enrollment, and audit checks.
   */
  fun saveGradesBatch(
    examId: String,
    entries: List<Pair<String, Double>>,
    onComplete: (savedStudentIds: Set<String>, failuresByStudentId: Map<String, String>) -> Unit = { _, _ -> },
  ) {
    val state = _uiState.value
    if (state.schoolId.isBlank() || entries.isEmpty()) return
    if (!mutationGuard.compareAndSet(false, true)) return
    _uiState.update { it.copy(isSaving = true) }
    viewModelScope.launch {
      val savedIds = linkedSetOf<String>()
      val failures = linkedMapOf<String, String>()
      try {
        for ((studentId, score) in entries) {
          when (
            val res = gradesRepo.recordOrUpdateStudentGrade(
              schoolId = state.schoolId,
              actorRole = state.activeRole,
              actorProfileId = state.activeProfileId,
              examId = examId,
              studentId = studentId,
              score = score,
              note = "",
            )
          ) {
            is LocalRepositoryResult.Success -> savedIds.add(studentId)
            is LocalRepositoryResult.Denied -> failures[studentId] = res.decision.reasonAr
            is LocalRepositoryResult.ValidationError -> failures[studentId] = res.messageAr
            is LocalRepositoryResult.NotFound -> failures[studentId] = res.messageAr
            is LocalRepositoryResult.Failure -> failures[studentId] = res.messageAr
          }
        }
        val banner = when {
          savedIds.isNotEmpty() && failures.isEmpty() -> UserFeedbackBanner(
            "تم حفظ ${savedIds.size} درجة بنجاح.",
            FeedbackTone.SUCCESS,
          )
          savedIds.isNotEmpty() && failures.isNotEmpty() -> UserFeedbackBanner(
            "تم حفظ ${savedIds.size} درجة وتعذّر حفظ ${failures.size}. راجع الملاحظات بجانب الصفوف.",
            FeedbackTone.WARNING,
          )
          else -> UserFeedbackBanner(
            failures.values.firstOrNull() ?: "تعذّر حفظ الدرجات المدخلة.",
            FeedbackTone.ERROR,
          )
        }
        _uiState.update { it.copy(isSaving = false, banner = banner) }
        onComplete(savedIds, failures)
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            isSaving = false,
            banner = UserFeedbackBanner("حدث خطأ غير متوقع أثناء حفظ الدرجات.", FeedbackTone.ERROR),
          )
        }
        onComplete(savedIds, failures)
      } finally {
        mutationGuard.set(false)
      }
    }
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
    val effectiveYearId: String?,
    val examsRes: LocalRepositoryResult<List<ExamModel>>,
    val gradesRes: LocalRepositoryResult<List<StudentGradeModel>>,
    val summariesRes: LocalRepositoryResult<List<StudentGradeSummary>>,
    val schoolRes: LocalRepositoryResult<com.iraqischool.platform.local.model.SchoolAdminSnapshot>,
    val stdRes: LocalRepositoryResult<List<StudentModel>>,
    val teacherScope: TeacherScope,
  )

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      GradesExamsViewModel(
        gradesRepo = container.gradesExamsRepository,
        schoolAdminRepo = container.schoolAdminRepository,
        studentRepo = container.studentRepository,
        sessionManager = container.sessionManager,
        teacherScopeResolver = container.teacherScopeResolver,
      ) as T
  }
}
