package com.iraqischool.platform.local.ui.education

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.EducationalToolsRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.model.AssessmentNoteCategory
import com.iraqischool.platform.local.model.BankQuestionModel
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.ClassroomAssessmentNoteModel
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.LessonPlanModel
import com.iraqischool.platform.local.model.LessonPlanStatus
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.QuestionDifficulty
import com.iraqischool.platform.local.model.QuestionType
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.SubjectModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalAppContainer
import com.iraqischool.platform.local.ui.launchSafeMutation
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
import java.util.concurrent.atomic.AtomicBoolean

enum class EducationalToolTab(val labelAr: String, val testTag: String) {
  LESSON_PLANS("خطط الدروس", "edu_tab_plans"),
  QUESTION_BANK("بنك الأسئلة", "edu_tab_questions"),
  CLASSROOM_NOTES("التقييم الصفي", "edu_tab_notes"),
}

data class EducationalToolsUiState(
  val isLoading: Boolean = true,
  val schoolId: String = "",
  val activeRole: SchoolRole = SchoolRole.TEACHER,
  val activeProfileId: String = "",
  val todayIso: String = CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()),
  val activeTab: EducationalToolTab = EducationalToolTab.LESSON_PLANS,
  val searchQuery: String = "",
  val selectedDifficulty: QuestionDifficulty? = null,
  val selectedNoteCategory: AssessmentNoteCategory? = null,
  val selectedPlanStatus: LessonPlanStatus? = null,
  val academicYears: List<LocalAcademicYear> = emptyList(),
  val gradeLevels: List<GradeLevelModel> = emptyList(),
  val sections: List<SectionModel> = emptyList(),
  val subjects: List<SubjectModel> = emptyList(),
  val students: List<StudentModel> = emptyList(),
  val lessonPlans: List<LessonPlanModel> = emptyList(),
  val questions: List<BankQuestionModel> = emptyList(),
  val classroomNotes: List<ClassroomAssessmentNoteModel> = emptyList(),
  val deniedMessageAr: String? = null,
  val isSaving: Boolean = false,
  val banner: UserFeedbackBanner? = null,
) {
  val canCreate: Boolean
    get() = LocalPermissionPolicy.isAllowed(activeRole, SchoolModule.EDUCATIONAL_TOOLS, ModuleAction.CREATE)

  val canUpdate: Boolean
    get() = LocalPermissionPolicy.isAllowed(activeRole, SchoolModule.EDUCATIONAL_TOOLS, ModuleAction.UPDATE)

  val canDelete: Boolean
    get() = LocalPermissionPolicy.isAllowed(activeRole, SchoolModule.EDUCATIONAL_TOOLS, ModuleAction.DELETE)

  val filteredPlans: List<LessonPlanModel>
    get() {
      val q = searchQuery.trim()
      return lessonPlans.filter { p ->
        val matchesStatus = selectedPlanStatus == null || p.status == selectedPlanStatus
        val matchesQ = q.isEmpty() ||
          p.title.contains(q, ignoreCase = true) ||
          p.subjectNameAr.contains(q, ignoreCase = true) ||
          p.unitName.contains(q, ignoreCase = true) ||
          p.gradeLevelNameAr.contains(q, ignoreCase = true)
        matchesStatus && matchesQ
      }
    }

  val filteredQuestions: List<BankQuestionModel>
    get() {
      val q = searchQuery.trim()
      return questions.filter { item ->
        val matchesDiff = selectedDifficulty == null || item.difficulty == selectedDifficulty
        val matchesQ = q.isEmpty() ||
          item.questionText.contains(q, ignoreCase = true) ||
          item.subjectNameAr.contains(q, ignoreCase = true) ||
          item.gradeLevelNameAr.contains(q, ignoreCase = true)
        matchesDiff && matchesQ
      }
    }

  val filteredNotes: List<ClassroomAssessmentNoteModel>
    get() {
      val q = searchQuery.trim()
      return classroomNotes.filter { n ->
        val matchesCat = selectedNoteCategory == null || n.category == selectedNoteCategory
        val matchesQ = q.isEmpty() ||
          n.studentName.contains(q, ignoreCase = true) ||
          n.subjectNameAr.contains(q, ignoreCase = true) ||
          n.observation.contains(q, ignoreCase = true) ||
          n.sectionNameAr.contains(q, ignoreCase = true)
        matchesCat && matchesQ
      }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class EducationalToolsViewModel(
  private val foundationRepository: LocalSchoolFoundationRepository,
  private val schoolAdminRepository: SchoolAdminRepository,
  private val studentRepository: StudentManagementRepository,
  private val toolsRepository: EducationalToolsRepository,
  private val sessionManager: LocalSessionManager,
  private val todayIsoProvider: () -> String = { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) },
) : ViewModel() {

  private val _uiState = MutableStateFlow(EducationalToolsUiState(todayIso = todayIsoProvider()))
  val uiState: StateFlow<EducationalToolsUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)

  init {
    observe()
  }

  private fun observe() {
    launchSafeObservation(
      operation = "education_tools_observe",
      onError = { err ->
        _uiState.update { it.copy(isLoading = false, banner = UserFeedbackBanner(err.userMessageAr, err.tone)) }
      },
    ) {
      combine(
        foundationRepository.observePrimarySchool().filterNotNull(),
        sessionManager.sessionFlow,
      ) { school, session -> school to session }
        .flatMapLatest { (school, session) ->
          val role = session.activeRole
          val profileId = session.activeProfileId?.takeIf { it.isNotBlank() }
          combine(
            schoolAdminRepository.observeSchoolAdminSnapshot(school.id, role, profileId),
            studentRepository.observeStudents(school.id, role, profileId),
            toolsRepository.observeToolsSnapshot(school.id, role, profileId),
            foundationRepository.observeRoleProfiles(school.id),
          ) { adminRes, studentsRes, toolsRes, profiles ->
            val admin = (adminRes as? LocalRepositoryResult.Success)?.data
            val students = (studentsRes as? LocalRepositoryResult.Success)?.data.orEmpty()
            val tools = (toolsRes as? LocalRepositoryResult.Success)?.data
            val denied = (toolsRes as? LocalRepositoryResult.Denied)?.decision?.reasonAr
            ObservedToolsBundle(
              schoolId = school.id,
              role = role,
              profileId = profileId ?: if (role == SchoolRole.TEACHER) "" else {
                profiles.firstOrNull { it.role == role }?.id ?: "unknown"
              },
              years = admin?.academicYears.orEmpty(),
              grades = admin?.gradeLevels.orEmpty(),
              sections = admin?.sections.orEmpty(),
              subjects = admin?.subjects.orEmpty(),
              students = students,
              plans = tools?.lessonPlans.orEmpty(),
              questions = tools?.questions.orEmpty(),
              notes = tools?.classroomNotes.orEmpty(),
              deniedAr = denied,
            )
          }
        }
        .collect { b ->
          _uiState.update { current ->
            current.copy(
              isLoading = false,
              schoolId = b.schoolId,
              activeRole = b.role,
              activeProfileId = b.profileId,
              todayIso = todayIsoProvider(),
              academicYears = b.years,
              gradeLevels = b.grades,
              sections = b.sections,
              subjects = b.subjects,
              students = b.students,
              lessonPlans = b.plans,
              questions = b.questions,
              classroomNotes = b.notes,
              deniedMessageAr = b.deniedAr,
            )
          }
        }
    }
  }

  fun selectTab(tab: EducationalToolTab) = _uiState.update { it.copy(activeTab = tab) }
  fun updateSearch(query: String) = _uiState.update { it.copy(searchQuery = query) }
  fun selectPlanStatus(status: LessonPlanStatus?) = _uiState.update { it.copy(selectedPlanStatus = status) }
  fun selectDifficulty(difficulty: QuestionDifficulty?) = _uiState.update { it.copy(selectedDifficulty = difficulty) }
  fun selectNoteCategory(category: AssessmentNoteCategory?) = _uiState.update { it.copy(selectedNoteCategory = category) }
  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun createLessonPlan(
    academicYearId: String,
    gradeLevelId: String,
    subjectId: String,
    sectionId: String?,
    title: String,
    unitName: String,
    lessonDateIso: String,
    durationMinutes: Int,
    objectives: String,
    activities: String,
    homework: String,
    status: LessonPlanStatus,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم حفظ خطة الدرس بنجاح.", onSuccess, onFailure) { s ->
    toolsRepository.createLessonPlan(
      schoolId = s.schoolId,
      actorRole = s.activeRole,
      actorProfileId = s.activeProfileId,
      academicYearId = academicYearId,
      gradeLevelId = gradeLevelId,
      subjectId = subjectId,
      sectionId = sectionId,
      title = title,
      unitName = unitName,
      lessonDateIso = lessonDateIso,
      durationMinutes = durationMinutes,
      objectives = objectives,
      activities = activities,
      homework = homework,
      status = status,
    )
  }

  fun updateLessonPlanStatus(planId: String, status: LessonPlanStatus) =
    runMutation("تم تحديث حالة خطة الدرس إلى «${status.labelAr}».") { s ->
      toolsRepository.updateLessonPlanStatus(s.schoolId, s.activeRole, s.activeProfileId, planId, status)
    }

  fun deleteLessonPlan(
    planId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم حذف خطة الدرس.", onSuccess, onFailure) { s ->
    toolsRepository.deleteLessonPlan(s.schoolId, s.activeRole, s.activeProfileId, planId)
  }

  fun createQuestion(
    academicYearId: String,
    gradeLevelId: String,
    subjectId: String,
    questionText: String,
    questionType: QuestionType,
    difficulty: QuestionDifficulty,
    optionsText: String,
    correctAnswer: String,
    marks: Double,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تمت إضافة السؤال إلى بنك الأسئلة.", onSuccess, onFailure) { s ->
    toolsRepository.createQuestion(
      schoolId = s.schoolId,
      actorRole = s.activeRole,
      actorProfileId = s.activeProfileId,
      academicYearId = academicYearId,
      gradeLevelId = gradeLevelId,
      subjectId = subjectId,
      questionText = questionText,
      questionType = questionType,
      difficulty = difficulty,
      optionsText = optionsText,
      correctAnswer = correctAnswer,
      marks = marks,
    )
  }

  fun deleteQuestion(
    questionId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم حذف السؤال من بنك الأسئلة.", onSuccess, onFailure) { s ->
    toolsRepository.deleteQuestion(s.schoolId, s.activeRole, s.activeProfileId, questionId)
  }

  fun createClassroomNote(
    sectionId: String,
    subjectId: String,
    studentId: String,
    noteDateIso: String,
    category: AssessmentNoteCategory,
    rating: Int,
    observation: String,
    recommendedAction: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم تسجيل ملاحظة التقييم الصفي.", onSuccess, onFailure) { s ->
    toolsRepository.createClassroomNote(
      schoolId = s.schoolId,
      actorRole = s.activeRole,
      actorProfileId = s.activeProfileId,
      sectionId = sectionId,
      subjectId = subjectId,
      studentId = studentId,
      noteDateIso = noteDateIso,
      category = category,
      rating = rating,
      observation = observation,
      recommendedAction = recommendedAction,
    )
  }

  fun deleteClassroomNote(
    noteId: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) = runMutation("تم حذف ملاحظة التقييم الصفي.", onSuccess, onFailure) { s ->
    toolsRepository.deleteClassroomNote(s.schoolId, s.activeRole, s.activeProfileId, noteId)
  }

  private fun <T> runMutation(
    successMsg: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
    block: suspend (EducationalToolsUiState) -> LocalRepositoryResult<T>,
  ) {
    val snap = _uiState.value
    if (snap.schoolId.isBlank()) return
    launchSafeMutation(
      operation = "education_tools_mutation",
      inFlightGuard = mutationGuard,
      successMessage = successMsg,
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { onSuccess() },
      onFailure = onFailure,
    ) {
      block(snap)
    }
  }

  private data class ObservedToolsBundle(
    val schoolId: String,
    val role: SchoolRole,
    val profileId: String,
    val years: List<LocalAcademicYear>,
    val grades: List<GradeLevelModel>,
    val sections: List<SectionModel>,
    val subjects: List<SubjectModel>,
    val students: List<StudentModel>,
    val plans: List<LessonPlanModel>,
    val questions: List<BankQuestionModel>,
    val notes: List<ClassroomAssessmentNoteModel>,
    val deniedAr: String?,
  )

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(EducationalToolsViewModel::class.java)) {
        "Unsupported ViewModel class: ${modelClass.name}"
      }
      return EducationalToolsViewModel(
        foundationRepository = container.foundationRepository,
        schoolAdminRepository = container.schoolAdminRepository,
        studentRepository = container.studentRepository,
        toolsRepository = container.educationalToolsRepository,
        sessionManager = container.sessionManager,
      ) as T
    }
  }
}
