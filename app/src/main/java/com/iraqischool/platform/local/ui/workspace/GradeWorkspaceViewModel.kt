package com.iraqischool.platform.local.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.TeacherDao
import com.iraqischool.platform.local.data.repository.AnalyticsDataQualityRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.model.HierarchicalAcademicAnalyticsSnapshot
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolAdminSnapshot
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.session.LocalSessionSnapshot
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

/**
 * ViewModel powering the Central Grade & Section Workspace (Phase 2).
 *
 * Strictly reuses existing Room-backed repositories, [LocalPermissionPolicy], and fail-closed
 * [TeacherScopeResolver]. Creates NO parallel storage, NO schema changes, and exposes ZERO
 * financial data.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GradeWorkspaceViewModel(
  private val schoolAdminRepo: SchoolAdminRepository,
  private val studentRepo: StudentManagementRepository,
  private val structureDao: SchoolStructureDao,
  private val teacherDao: TeacherDao,
  private val teacherScopeResolver: TeacherScopeResolver,
  private val sessionManager: LocalSessionManager,
  private val analyticsRepo: AnalyticsDataQualityRepository? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(GradeWorkspaceUiState())
  val uiState: StateFlow<GradeWorkspaceUiState> = _uiState.asStateFlow()
  private val mutationGuard = AtomicBoolean(false)

  private data class CombinedWorkspacePayload(
    val session: LocalSessionSnapshot,
    val snapResult: LocalRepositoryResult<SchoolAdminSnapshot>?,
    val studentsResult: LocalRepositoryResult<List<StudentModel>>?,
    val scope: TeacherScope?,
    val assignedSubjectsBySection: Map<String, List<SectionSubjectTag>>,
    val teacherAnalytics: HierarchicalAcademicAnalyticsSnapshot? = null,
  )

  init {
    launchSafeObservation(
      operation = "grade_workspace_observe",
      onError = { err ->
        _uiState.update {
          it.copy(
            isLoading = false,
            banner = UserFeedbackBanner(err.userMessageAr, err.tone),
          )
        }
      },
    ) {
      sessionManager.sessionFlow.flatMapLatest { session ->
        val schoolId = session.activeSchoolId
        if (schoolId.isNullOrBlank()) {
          return@flatMapLatest flowOf(
            CombinedWorkspacePayload(
              session = session,
              snapResult = null,
              studentsResult = null,
              scope = null,
              assignedSubjectsBySection = emptyMap(),
            ),
          )
        }

        val role = session.activeRole
        val profileId = session.activeProfileId.orEmpty()
        val canViewStudents = LocalPermissionPolicy.isAllowed(role, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.VIEW)

        val snapFlow = schoolAdminRepo.observeSchoolAdminSnapshot(schoolId, role, profileId)
        val studentsFlow = if (canViewStudents) {
          studentRepo.observeStudents(schoolId, role, profileId)
        } else {
          flowOf(null)
        }
        val scopeFlow = teacherScopeResolver.observeScope(schoolId, role, profileId)
        val subjectsFlow = structureDao.observeSubjects(schoolId)
        val assignmentsFlow = teacherDao.observeAssignments(schoolId)
        val teacherAnalyticsFlow = if (role == SchoolRole.TEACHER && analyticsRepo != null) {
          analyticsRepo.observeTeacherScopedAcademicAnalytics(schoolId, role, profileId)
        } else {
          flowOf(null)
        }

        val coreCombined = combine(snapFlow, studentsFlow, scopeFlow, subjectsFlow, assignmentsFlow) { snapRes, studentsRes, scope, subjects, assignments ->
          val subjectMap = subjects.filter { !it.isArchived }.associateBy { it.id }
          val assignedBySection: Map<String, List<SectionSubjectTag>> = when (scope) {
            is TeacherScope.Scoped -> {
              val activePairs = assignments
                .filter { it.teacherId == scope.linkedTeacherId && it.academicYearId == scope.academicYearId }
              activePairs
                .groupBy { it.sectionId }
                .mapValues { (_, list) ->
                  list.mapNotNull { a ->
                    subjectMap[a.subjectId]?.let { subj ->
                      SectionSubjectTag(id = subj.id, nameAr = subj.nameAr, code = subj.code)
                    }
                  }.distinctBy { it.id }.sortedBy { it.nameAr }
                }
            }
            else -> emptyMap()
          }
          CombinedWorkspacePayload(
            session = session,
            snapResult = snapRes,
            studentsResult = studentsRes,
            scope = scope,
            assignedSubjectsBySection = assignedBySection,
          )
        }

        combine(coreCombined, teacherAnalyticsFlow) { basePayload, teacherAnalyticsRes ->
          val scopedSnap = (teacherAnalyticsRes as? LocalRepositoryResult.Success)?.data
          basePayload.copy(teacherAnalytics = scopedSnap)
        }
      }.collect { payload ->
        applyPayload(payload)
      }
    }
  }

  private fun applyPayload(payload: CombinedWorkspacePayload) {
    val session = payload.session
    val role = session.activeRole
    val canCreateSection = LocalPermissionPolicy.isAllowed(role, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.CREATE)
    val canViewStudents = LocalPermissionPolicy.isAllowed(role, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.VIEW)
    val canCreateStudent = LocalPermissionPolicy.isAllowed(role, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.CREATE)
    val canOpenAttendance = LocalPermissionPolicy.isAllowed(role, SchoolModule.ATTENDANCE_ABSENCE, ModuleAction.VIEW)
    val canOpenGrades = LocalPermissionPolicy.isAllowed(role, SchoolModule.GRADES_EXAMS, ModuleAction.VIEW)
    val isTeacher = role == SchoolRole.TEACHER
    val teacherBlockedMsg = (payload.scope as? TeacherScope.EmptyBlockedScope)?.messageAr

    _uiState.update { current ->
      val base = current.copy(
        schoolId = session.activeSchoolId.orEmpty(),
        activeRole = role,
        activeProfileId = session.activeProfileId.orEmpty(),
        activeProfileName = "",
        canCreateSection = canCreateSection,
        canViewStudents = canViewStudents,
        canCreateStudent = canCreateStudent,
        canOpenAttendance = canOpenAttendance,
        canOpenGrades = canOpenGrades,
        isTeacherRole = isTeacher,
        teacherScopeBlockedMessageAr = teacherBlockedMsg,
        teacherScopedAnalytics = if (isTeacher) payload.teacherAnalytics else null,
      )

      when (val snapRes = payload.snapResult) {
        null -> base.copy(
          isLoading = false,
          grades = emptyList(),
          allSections = emptyList(),
          sectionSummariesByGrade = emptyMap(),
          studentsBySection = emptyMap(),
          teacherAssignedSubjectsBySection = emptyMap(),
        )

        is LocalRepositoryResult.Denied -> base.copy(
          isLoading = false,
          deniedMessageAr = snapRes.decision.reasonAr,
          grades = emptyList(),
          allSections = emptyList(),
          sectionSummariesByGrade = emptyMap(),
          studentsBySection = emptyMap(),
          teacherAssignedSubjectsBySection = emptyMap(),
        )

        is LocalRepositoryResult.NotFound -> base.copy(
          isLoading = false,
          banner = UserFeedbackBanner(snapRes.messageAr, FeedbackTone.WARNING),
          grades = emptyList(),
          allSections = emptyList(),
          sectionSummariesByGrade = emptyMap(),
          studentsBySection = emptyMap(),
        )

        is LocalRepositoryResult.ValidationError -> base.copy(
          isLoading = false,
          banner = UserFeedbackBanner(snapRes.messageAr, FeedbackTone.WARNING),
        )

        is LocalRepositoryResult.Failure -> base.copy(
          isLoading = false,
          banner = UserFeedbackBanner(snapRes.messageAr, FeedbackTone.ERROR),
        )

        is LocalRepositoryResult.Success -> {
          val snap = snapRes.data
          val activeYears = snap.academicYears.filter { !it.isArchived }
          val currentYear = activeYears.firstOrNull { it.isCurrent } ?: activeYears.firstOrNull()

          val orderedGrades = GradeOrderingHelper.sortGradeLevels(
            snap.gradeLevels.filter { !it.isArchived },
          )
          val activeSections = GradeOrderingHelper.sortSections(
            snap.sections.filter { !it.isArchived },
          )

          val sectionSummariesByGrade = activeSections
            .groupBy { it.gradeLevelId }
            .mapValues { (_, list) ->
              GradeOrderingHelper.sortSections(list).map { sec ->
                WorkspaceSectionSummary(
                  section = sec,
                  assignedSubjects = payload.assignedSubjectsBySection[sec.id].orEmpty(),
                )
              }
            }

          val studentsBySection: Map<String, List<StudentModel>> = if (!canViewStudents) {
            emptyMap()
          } else {
            when (val sRes = payload.studentsResult) {
              is LocalRepositoryResult.Success -> sRes.data
                .filter { !it.isArchived }
                .groupBy { it.sectionId }
                .mapValues { (_, list) -> GradeOrderingHelper.sortStudents(list) }
              else -> emptyMap()
            }
          }

          base.copy(
            isLoading = false,
            deniedMessageAr = null,
            schoolName = snap.school.name,
            academicYears = snap.academicYears,
            currentYear = currentYear,
            grades = orderedGrades,
            allSections = activeSections,
            sectionSummariesByGrade = sectionSummariesByGrade,
            teacherAssignedSubjectsBySection = payload.assignedSubjectsBySection,
            studentsBySection = studentsBySection,
          )
        }
      }
    }
  }

  /**
   * Resolves fail-closed access to a single section.
   * Even if a caller manually passes an arbitrary/unassigned [sectionId], teachers are strictly
   * blocked from viewing any section outside their active assignments in the current year.
   */
  fun resolveSectionAccess(sectionId: String?): SectionAccessState {
    val state = _uiState.value
    if (state.isLoading) return SectionAccessState.Loading
    if (state.deniedMessageAr != null) return SectionAccessState.Denied(state.deniedMessageAr)
    if (sectionId.isNullOrBlank()) {
      return SectionAccessState.NotFound("لم يتم تحديد الشعبة المطلوبة.")
    }
    if (state.isTeacherRole && state.teacherScopeBlockedMessageAr != null) {
      return SectionAccessState.Denied(state.teacherScopeBlockedMessageAr)
    }

    val section = state.allSections.firstOrNull { it.id == sectionId }
      ?: return if (state.isTeacherRole) {
        SectionAccessState.Denied("مرفوض: هذه الشعبة غير مسندة إليك في العام الدراسي الحالي.")
      } else {
        SectionAccessState.NotFound("لم يتم العثور على الشعبة المطلوبة أو أنها مؤرشفة.")
      }

    // Extra defense-in-depth for teacher role: confirm section matches current year & has assignment entry
    if (state.isTeacherRole) {
      val currentYearId = state.currentYear?.id
      if (currentYearId == null || section.academicYearId != currentYearId) {
        return SectionAccessState.Denied("مرفوض: لا يُسمح للمعلم بالوصول إلى شعبة من عام دراسي غير حالي.")
      }
      if (section.id !in state.teacherAssignedSubjectsBySection.keys && section.assignmentCount == 0) {
        return SectionAccessState.Denied("مرفوض: هذه الشعبة غير مسندة إليك في العام الدراسي الحالي.")
      }
    }

    val students = if (state.canViewStudents) {
      state.studentsBySection[section.id].orEmpty()
    } else {
      emptyList()
    }

    return SectionAccessState.Allowed(
      section = section,
      gradeNameAr = section.gradeLevelNameAr,
      academicYearLabel = section.academicYearLabel,
      students = students,
      assignedSubjects = state.teacherAssignedSubjectsBySection[section.id].orEmpty(),
    )
  }

  fun dismissBanner() = _uiState.update { it.copy(banner = null) }

  fun createSection(
    academicYearId: String,
    gradeLevelId: String,
    nameAr: String,
    capacity: Int,
    roomLabel: String,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {},
  ) {
    val state = _uiState.value
    if (state.schoolId.isBlank()) return
    launchSafeMutation(
      operation = "workspace_create_section",
      inFlightGuard = mutationGuard,
      successMessage = "تمت إضافة الشعبة الدراسية بنجاح.",
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { onSuccess() },
      onFailure = onFailure,
    ) {
      schoolAdminRepo.createSection(
        schoolId = state.schoolId,
        actorRole = state.activeRole,
        actorProfileId = state.activeProfileId,
        academicYearId = academicYearId,
        gradeLevelId = gradeLevelId,
        nameAr = nameAr,
        capacity = capacity,
        roomLabel = roomLabel,
      )
    }
  }

  fun createStudentInSection(
    section: SectionModel,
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
  ) {
    val state = _uiState.value
    if (state.schoolId.isBlank()) return
    launchSafeMutation(
      operation = "workspace_create_student",
      inFlightGuard = mutationGuard,
      successMessage = "تم تسجيل الطالب في الشعبة بنجاح.",
      onSavingChanged = { saving -> _uiState.update { it.copy(isSaving = saving) } },
      onBanner = { banner -> _uiState.update { it.copy(banner = banner) } },
      onSuccess = { onSuccess() },
      onFailure = onFailure,
    ) {
      studentRepo.createStudent(
        schoolId = state.schoolId,
        actorRole = state.activeRole,
        actorProfileId = state.activeProfileId,
        sectionId = section.id,
        studentCode = studentCode,
        fullName = fullName,
        gender = gender,
        dateOfBirthIso = dateOfBirthIso,
        guardianName = guardianName,
        guardianPhone = guardianPhone,
        address = address,
        enrollmentStatus = status,
        notes = notes,
        expectedGradeLevelId = section.gradeLevelId,
        expectedAcademicYearId = section.academicYearId,
      )
    }
  }

  class Factory(private val container: LocalAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      GradeWorkspaceViewModel(
        schoolAdminRepo = container.schoolAdminRepository,
        studentRepo = container.studentRepository,
        structureDao = container.localDatabase.schoolStructureDao(),
        teacherDao = container.localDatabase.teacherDao(),
        teacherScopeResolver = container.teacherScopeResolver,
        sessionManager = container.sessionManager,
        analyticsRepo = container.analyticsDataQualityRepository,
      ) as T
  }
}
