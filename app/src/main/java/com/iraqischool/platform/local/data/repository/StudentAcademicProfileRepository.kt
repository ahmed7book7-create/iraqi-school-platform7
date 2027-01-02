package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.AcademicChangeLogDao
import com.iraqischool.platform.local.data.db.AttendanceDao
import com.iraqischool.platform.local.data.db.EducationalToolsDao
import com.iraqischool.platform.local.data.db.GradesExamsDao
import com.iraqischool.platform.local.data.db.LocalAcademicChangeLogEntity
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalAttendanceRecordEntity
import com.iraqischool.platform.local.data.db.LocalClassroomNoteEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalGradeLevelEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalSectionEntity
import com.iraqischool.platform.local.data.db.LocalStudentEnrollmentEntity
import com.iraqischool.platform.local.data.db.LocalStudentEntity
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.db.LocalSubjectEntity
import com.iraqischool.platform.local.data.db.LocalTeacherAssignmentEntity
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.data.db.StudentEnrollmentDao
import com.iraqischool.platform.local.data.db.TeacherDao
import com.iraqischool.platform.local.model.AttendanceRecordModel
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.ExamModel
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeCalculator
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentGradeModel
import com.iraqischool.platform.local.model.academicprofile.AcademicCalculationPolicyContract
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeEventType
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeLogEntry
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeVisibilityPolicy
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeVisibilityScope
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileAccessResult
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileBasicIdentity
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileSensitiveContact
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileSubjectEntry
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.local.model.academicprofile.AssignmentOwnershipConflict
import com.iraqischool.platform.local.model.academicprofile.CrossSubjectApprovedSummary
import com.iraqischool.platform.local.model.academicprofile.DerivedAnalyticalIndicators
import com.iraqischool.platform.local.model.academicprofile.EnrollmentRecordStatus
import com.iraqischool.platform.local.model.academicprofile.OfficialApprovedMetrics
import com.iraqischool.platform.local.model.academicprofile.ScopedClassroomNoteSummary
import com.iraqischool.platform.local.model.academicprofile.StudentAcademicProfileContract
import com.iraqischool.platform.local.model.academicprofile.StudentAcademicProfileQuery
import com.iraqischool.platform.local.model.academicprofile.StudentAcademicProfileSnapshot
import com.iraqischool.platform.local.model.academicprofile.StudentEnrollmentRecord
import com.iraqischool.platform.local.model.academicprofile.TermAnalyticalPoint
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlin.math.roundToInt

/**
 * Reactive, read-only repository implementing the Unified Student Academic Profile (Phase 3 / C4.4).
 *
 * Enforces all approved C4.1 invariants, R2 Option (أ), DEC-02 Option (أ), and DEC-03 at the Repository layer:
 * - Fail-closed authorization via [LocalAuthorizationGuard] and [TeacherScopeResolver].
 * - `ACCOUNTANT` and `TECH_ADMIN` are always denied.
 * - `ADMIN_STAFF` receives identity, sensitive contact, full enrollment history, and allowed admin change logs only
 *   (NO grades, exams, classroom notes, official metrics, or analytical indicators).
 * - `TEACHER` is restricted to the current active academic year (Decision E), assigned sections only,
 *   `sensitiveContact = null` including `guardianName` (R2 Option أ), current placement only in `enrollmentHistory`
 *   (DEC-02 Option أ), full details only for owned subjects, and [AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry]
 *   strictly from `APPROVED_LOCKED` & `isLocked == true` & `!isArchived` records for other subjects (Decision A).
 * - Ownership conflict detection halts ambiguous views with [AcademicProfileAccessResult.Conflict] (Decision C).
 * - `officialFinalGpaPercent` is always `null`, derived indicators are always `isOfficial = false` and `isWeighted = false`,
 *   and `AcademicTerm.UNSPECIFIED` is excluded from `termProgression` (Decision D & DEC-03).
 */
class StudentAcademicProfileRepository(
  private val schoolDao: LocalSchoolDao,
  private val structureDao: SchoolStructureDao,
  private val teacherDao: TeacherDao,
  private val studentDao: StudentDao,
  private val enrollmentDao: StudentEnrollmentDao,
  private val attendanceDao: AttendanceDao,
  private val gradesDao: GradesExamsDao,
  private val toolsDao: EducationalToolsDao,
  private val changeLogDao: AcademicChangeLogDao,
  private val authGuard: LocalAuthorizationGuard = DefaultLocalAuthorizationGuard,
  private val teacherScopeResolver: TeacherScopeResolver? = null,
) : StudentAcademicProfileContract, AcademicCalculationPolicyContract {

  override fun observeStudentProfile(
    query: StudentAcademicProfileQuery,
  ): Flow<AcademicProfileAccessResult<StudentAcademicProfileSnapshot>> {
    if (query.schoolId.isBlank() || query.studentId.isBlank() || query.academicYearId.isBlank()) {
      return flowOf(AcademicProfileAccessResult.Denied("بيانات الطلب غير مكتملة. تعذّر فتح الملف الأكاديمي."))
    }

    val viewDecision = authGuard.check(query.actorRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.VIEW)
    if (viewDecision is LocalAccessDecision.Denied) {
      return flowOf(AcademicProfileAccessResult.Denied(viewDecision.reasonAr))
    }

    if (query.actorRole == SchoolRole.ACCOUNTANT || query.actorRole == SchoolRole.TECH_ADMIN) {
      return flowOf(
        AcademicProfileAccessResult.Denied("مرفوض: لا يملك هذا الدور صلاحية الوصول إلى الملف الأكاديمي للطالب."),
      )
    }

    if (query.actorRole == SchoolRole.ADMIN_STAFF) {
      return observeAdminStaffProfile(query)
    }

    return observeAcademicProfile(query)
  }

  private fun observeAdminStaffProfile(
    query: StudentAcademicProfileQuery,
  ): Flow<AcademicProfileAccessResult<StudentAcademicProfileSnapshot>> {
    val referenceFlow = combine(
      schoolDao.observeAcademicYears(query.schoolId),
      structureDao.observeGradeLevels(query.schoolId),
      structureDao.observeSections(query.schoolId),
    ) { years, grades, sections ->
      AdminReferenceBundle(years = years, gradeLevels = grades, sections = sections)
    }

    return combine(
      referenceFlow,
      studentDao.observeStudents(query.schoolId),
      enrollmentDao.observeEnrollmentsForStudent(query.schoolId, query.studentId),
      changeLogDao.observeTimelineForStudentInYear(query.schoolId, query.studentId, query.academicYearId),
    ) { refs, students, enrollments, rawLogs ->
      val student = students.firstOrNull { it.id == query.studentId }
        ?: return@combine AcademicProfileAccessResult.NotFound("لم يتم العثور على سجل الطالب.")
      val requestedYear = refs.years.firstOrNull { it.id == query.academicYearId }
        ?: return@combine AcademicProfileAccessResult.NotFound("لم يتم العثور على العام الدراسي المحدد.")

      val yearMap = refs.years.associateBy { it.id }
      val gradeMap = refs.gradeLevels.associateBy { it.id }
      val sectionMap = refs.sections.associateBy { it.id }

      val placement = resolvePlacementForYear(
        student = student,
        requestedYearId = requestedYear.id,
        enrollments = enrollments,
      ) ?: return@combine AcademicProfileAccessResult.NotFound("لا يوجد قيد للطالب في العام الدراسي المحدد.")

      val isHistoricalYear = !(requestedYear.isCurrent && !requestedYear.isArchived)
      val enrollmentRecords = enrollments.map {
        it.toDomainRecord(yearMap, gradeMap, sectionMap, redactReason = false)
      }
      val visibleLogs = rawLogs.mapNotNull { raw ->
        raw.toDomainEntry()?.let { entry ->
          AcademicChangeVisibilityPolicy.projectForViewer(
            role = SchoolRole.ADMIN_STAFF,
            entry = entry,
            isOwnerOfSubjectInCurrentYear = false,
            isCurrentAcademicYear = !isHistoricalYear,
            isStudentInTeacherSection = false,
          )?.formatForDisplay(yearMap, gradeMap, sectionMap)
        }
      }

      AcademicProfileAccessResult.Success(
        StudentAcademicProfileSnapshot(
          viewerRole = SchoolRole.ADMIN_STAFF,
          academicYearId = requestedYear.id,
          isHistoricalYear = isHistoricalYear,
          basicIdentity = buildBasicIdentity(student, requestedYear, placement, gradeMap, sectionMap),
          sensitiveContact = buildSensitiveContact(student),
          subjectEntries = emptyList(),
          officialMetrics = null,
          derivedIndicators = null,
          enrollmentHistory = enrollmentRecords,
          changeLogs = visibleLogs,
        ),
      )
    }
  }

  private fun observeAcademicProfile(
    query: StudentAcademicProfileQuery,
  ): Flow<AcademicProfileAccessResult<StudentAcademicProfileSnapshot>> {
    val scopeFlow = TeacherScopeResolver.observeOrFailClosed(
      resolver = teacherScopeResolver,
      schoolId = query.schoolId,
      actorRole = query.actorRole,
      actorProfileId = query.actorProfileId,
    )

    val referenceFlow = combine(
      schoolDao.observeAcademicYears(query.schoolId),
      structureDao.observeGradeLevels(query.schoolId),
      structureDao.observeSections(query.schoolId),
      structureDao.observeSubjects(query.schoolId),
      teacherDao.observeAssignments(query.schoolId),
    ) { years, gradeLevels, sections, subjects, assignments ->
      ReferenceBundle(years, gradeLevels, sections, subjects, assignments)
    }

    val recordsFlow = combine(
      studentDao.observeStudents(query.schoolId),
      enrollmentDao.observeEnrollmentsForStudent(query.schoolId, query.studentId),
      attendanceDao.observeAttendanceRecords(query.schoolId),
      changeLogDao.observeTimelineForStudentInYear(query.schoolId, query.studentId, query.academicYearId),
    ) { students, enrollments, attendance, logs ->
      StudentRecordsBundle(students, enrollments, attendance, logs)
    }

    val academicFlow = combine(
      gradesDao.observeExams(query.schoolId),
      gradesDao.observeAllGrades(query.schoolId),
      toolsDao.observeClassroomNotes(query.schoolId),
    ) { exams, grades, notes ->
      AcademicRecordsBundle(exams, grades, notes)
    }

    return combine(
      scopeFlow,
      referenceFlow,
      recordsFlow,
      academicFlow,
    ) { scope, refs, records, academic ->
      val teacherScope: TeacherScope.Scoped? = when (query.actorRole) {
        SchoolRole.TEACHER -> when (scope) {
          is TeacherScope.EmptyBlockedScope -> {
            return@combine AcademicProfileAccessResult.Denied(scope.messageAr)
          }
          is TeacherScope.Scoped -> {
            if (scope.isEmpty) {
              return@combine AcademicProfileAccessResult.Denied(
                "مرفوض: لا توجد شعب أو مواد مسندة للمعلم ضمن العام الدراسي الحالي.",
              )
            }
            if (query.academicYearId != scope.academicYearId) {
              return@combine AcademicProfileAccessResult.Denied(
                "مرفوض: لا يُسمح للمعلم بالاطلاع على الأعوام الدراسية السابقة أو غير الحالية.",
              )
            }
            scope
          }
          else -> {
            return@combine AcademicProfileAccessResult.Denied(
              "مرفوض: تعذّر التحقق من نطاق المعلم. تم حجب الوصول احترازياً.",
            )
          }
        }
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        -> null
        else -> {
          return@combine AcademicProfileAccessResult.Denied(
            "مرفوض: هذا الدور غير مخول بعرض الملف الأكاديمي.",
          )
        }
      }

      val student = records.students.firstOrNull { it.id == query.studentId }
        ?: return@combine AcademicProfileAccessResult.NotFound("لم يتم العثور على سجل الطالب.")
      val requestedYear = refs.years.firstOrNull { it.id == query.academicYearId }
        ?: return@combine AcademicProfileAccessResult.NotFound("لم يتم العثور على العام الدراسي المحدد.")

      val placement = resolvePlacementForYear(
        student = student,
        requestedYearId = requestedYear.id,
        enrollments = records.enrollments,
      ) ?: return@combine AcademicProfileAccessResult.NotFound("لا يوجد قيد للطالب في العام الدراسي المحدد.")

      if (teacherScope != null && !teacherScope.allowsSection(placement.sectionId, requestedYear.id)) {
        return@combine AcademicProfileAccessResult.Denied(
          "مرفوض: الطالب خارج نطاق الشعب المسندة إلى المعلم في العام الدراسي الحالي.",
        )
      }

      // Decision C: detect conflicting teacher assignments for the student's placement (year, section).
      val conflicts = detectSectionOwnershipConflicts(
        schoolId = query.schoolId,
        academicYearId = requestedYear.id,
        sectionId = placement.sectionId,
        assignments = refs.assignments,
      )
      if (conflicts.isNotEmpty()) {
        return@combine AcademicProfileAccessResult.Conflict(
          reasonAr = "تم رصد تعارض في ملكية مادة أو أكثر ضمن شعبة الطالب. يرجى حسم التعارض من إدارة المدرسة قبل عرض الملف الأكاديمي.",
          conflicts = conflicts,
        )
      }

      val yearMap = refs.years.associateBy { it.id }
      val gradeMap = refs.gradeLevels.associateBy { it.id }
      val sectionMap = refs.sections.associateBy { it.id }
      val subjectMap = refs.subjects.associateBy { it.id }
      val isHistoricalYear = !(requestedYear.isCurrent && !requestedYear.isArchived)

      val activeExamsForYear = academic.exams.filter {
        it.academicYearId == requestedYear.id && !it.isArchived
      }
      val studentGradesByExamId = academic.grades
        .filter { it.studentId == student.id }
        .associateBy { it.examId }

      // Relevant exams: those where the student has a grade OR those scheduled for the student's placement section.
      val relevantExams = activeExamsForYear.filter { exam ->
        exam.id in studentGradesByExamId || exam.sectionId == placement.sectionId
      }

      val authorizedExamsForViewer = if (teacherScope == null) {
        relevantExams
      } else {
        relevantExams.filter { exam ->
          exam.sectionId == placement.sectionId ||
            teacherScope.allowsPair(exam.sectionId, exam.subjectId, requestedYear.id)
        }
      }

      val subjectIds = buildSet {
        authorizedExamsForViewer.forEach { add(it.subjectId) }
        if (teacherScope == null) {
          academic.notes
            .filter { it.studentId == student.id && it.academicYearId == requestedYear.id && !it.isArchived }
            .forEach { add(it.subjectId) }
        } else {
          academic.notes
            .filter {
              it.studentId == student.id &&
                it.academicYearId == requestedYear.id &&
                !it.isArchived &&
                teacherScope.allowsPair(it.sectionId, it.subjectId, requestedYear.id)
            }
            .forEach { add(it.subjectId) }
        }
      }

      val isLeadership = teacherScope == null
      val includedApprovedPairs = mutableListOf<Pair<LocalExamEntity, LocalStudentGradeEntity>>()
      val subjectEntries = subjectIds.mapNotNull { subjectId ->
        val subjectNameAr = subjectMap[subjectId]?.nameAr ?: return@mapNotNull null
        val subjectExams = authorizedExamsForViewer.filter { it.subjectId == subjectId }
        val isOwner = teacherScope != null &&
          teacherScope.allowsPair(placement.sectionId, subjectId, requestedYear.id)

        if (isLeadership || isOwner) {
          val visibleExams = if (isLeadership) {
            subjectExams
          } else {
            subjectExams.filter { teacherScope.allowsPair(it.sectionId, subjectId, requestedYear.id) }
          }
          val approvedPairs = visibleExams.mapNotNull { exam ->
            val grade = studentGradesByExamId[exam.id] ?: return@mapNotNull null
            if (isStrictlyApprovedAndLocked(exam, grade)) exam to grade else null
          }
          includedApprovedPairs.addAll(approvedPairs)
          val approvedSummary = buildCrossSubjectSummary(subjectId, subjectNameAr, approvedPairs)
          val examModels = visibleExams.map { exam ->
            exam.toExamModel(
              yearMap = yearMap,
              gradeMap = gradeMap,
              sectionMap = sectionMap,
              subjectNameAr = subjectNameAr,
              studentGrade = studentGradesByExamId[exam.id],
            )
          }
          val gradeModels = visibleExams.mapNotNull { exam ->
            val grade = studentGradesByExamId[exam.id] ?: return@mapNotNull null
            grade.toStudentGradeModel(student, exam)
          }
          val scopedNotes = academic.notes
            .filter { note ->
              note.studentId == student.id &&
                note.academicYearId == requestedYear.id &&
                note.subjectId == subjectId &&
                !note.isArchived &&
                (isLeadership || teacherScope.allowsPair(note.sectionId, note.subjectId, requestedYear.id))
            }
            .map { note ->
              ScopedClassroomNoteSummary(
                noteId = note.id,
                subjectId = note.subjectId,
                sectionId = note.sectionId,
                noteDateIso = note.noteDateIso,
                category = note.category,
                rating = note.rating,
                observation = note.observation,
                recommendedAction = note.recommendedAction,
              )
            }
          val draftOrReviewCount = visibleExams.count {
            val status = GradeWorkflowStatus.fromWire(it.workflowStatus)
            status == GradeWorkflowStatus.DRAFT || status == GradeWorkflowStatus.UNDER_REVIEW
          }

          AcademicProfileSubjectEntry.OwnedOrLeadershipEntry(
            subjectId = subjectId,
            subjectNameAr = subjectNameAr,
            isCurrentViewerOwner = isOwner,
            exams = examModels,
            grades = gradeModels,
            approvedSummary = approvedSummary,
            classroomNotes = scopedNotes,
            draftOrReviewCount = draftOrReviewCount,
          )
        } else {
          // Decision A + DEC-02 Option (أ): non-owner teacher sees strictly APPROVED_LOCKED summary
          // for the student's current placement section only (zero drafts/scores/notes/prior sections).
          val eligibleExams = subjectExams.filter { it.sectionId == placement.sectionId }
          val approvedPairs = eligibleExams.mapNotNull { exam ->
            val grade = studentGradesByExamId[exam.id] ?: return@mapNotNull null
            if (isStrictlyApprovedAndLocked(exam, grade)) exam to grade else null
          }
          val summary = buildCrossSubjectSummary(subjectId, subjectNameAr, approvedPairs)
            ?: return@mapNotNull null
          includedApprovedPairs.addAll(approvedPairs)

          AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry(
            subjectId = subjectId,
            subjectNameAr = subjectNameAr,
            summary = summary,
          )
        }
      }.sortedBy { it.subjectNameAr }

      // C-01: Single source of truth — metrics & derived indicators derive strictly from the same
      // authorized approvedPairs included in subjectEntries (no divergence after same-year transfer).
      val allStrictlyApprovedPairs = includedApprovedPairs.toList()

      val attendanceModels = records.attendance
        .filter { it.studentId == student.id && it.academicYearId == requestedYear.id }
        .map { it.toAttendanceModel(student, yearMap, gradeMap, sectionMap) }

      val approvedSummariesForMetrics = subjectEntries.mapNotNull { entry ->
        when (entry) {
          is AcademicProfileSubjectEntry.OwnedOrLeadershipEntry -> entry.approvedSummary
          is AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry -> entry.summary
        }
      }

      val officialMetrics = OfficialApprovedMetrics(
        approvedSubjectsCount = approvedSummariesForMetrics.size,
        approvedExamsCount = allStrictlyApprovedPairs.size,
        passedApprovedExamsCount = allStrictlyApprovedPairs.count { (exam, grade) ->
          grade.score >= exam.passingScore
        },
        failedApprovedExamsCount = allStrictlyApprovedPairs.count { (exam, grade) ->
          grade.score < exam.passingScore
        },
        officialFinalGpaPercent = null,
        attendance = GradeCalculator.computeAttendanceStats(attendanceModels),
      )

      val derivedIndicators = buildDerivedIndicators(
        approvedSummaries = approvedSummariesForMetrics,
        approvedPairs = allStrictlyApprovedPairs,
      )

      // DEC-02 Option (أ): TEACHER sees current placement row in current academic year only.
      val enrollmentHistory = if (teacherScope != null) {
        records.enrollments
          .filter {
            it.academicYearId == requestedYear.id &&
              it.isCurrent &&
              it.sectionId == placement.sectionId
          }
          .map { it.toDomainRecord(yearMap, gradeMap, sectionMap, redactReason = true) }
      } else {
        records.enrollments.map {
          it.toDomainRecord(yearMap, gradeMap, sectionMap, redactReason = false)
        }
      }

      val visibleLogs = records.logs.mapNotNull { raw ->
        raw.toDomainEntry()?.let { entry ->
          val isOwnerOfSubject = teacherScope != null && entry.subjectId != null && (
            if (entry.sectionId != null) {
              teacherScope.allowsPair(entry.sectionId, entry.subjectId, requestedYear.id)
            } else {
              teacherScope.allowsSubject(entry.subjectId, requestedYear.id)
            }
            )
          AcademicChangeVisibilityPolicy.projectForViewer(
            role = query.actorRole,
            entry = entry,
            isOwnerOfSubjectInCurrentYear = isOwnerOfSubject,
            isCurrentAcademicYear = !isHistoricalYear,
            isStudentInTeacherSection = teacherScope == null ||
              teacherScope.allowsSection(placement.sectionId, requestedYear.id),
          )?.formatForDisplay(yearMap, gradeMap, sectionMap)
        }
      }

      AcademicProfileAccessResult.Success(
        StudentAcademicProfileSnapshot(
          viewerRole = query.actorRole,
          academicYearId = requestedYear.id,
          isHistoricalYear = isHistoricalYear,
          basicIdentity = buildBasicIdentity(student, requestedYear, placement, gradeMap, sectionMap),
          // R2 Option (أ): sensitiveContact (including guardianName) MUST be null for TEACHER.
          sensitiveContact = if (teacherScope != null) null else buildSensitiveContact(student),
          subjectEntries = subjectEntries,
          officialMetrics = officialMetrics,
          derivedIndicators = derivedIndicators,
          enrollmentHistory = enrollmentHistory,
          changeLogs = visibleLogs,
        ),
      )
    }
  }

  private fun isStrictlyApprovedAndLocked(
    exam: LocalExamEntity,
    grade: LocalStudentGradeEntity,
  ): Boolean = GradeCalculator.isStrictlyApprovedGrade(
    isExamArchived = exam.isArchived,
    examWorkflowStatus = GradeWorkflowStatus.fromWire(exam.workflowStatus),
    isGradeLocked = grade.isLocked,
    maxScore = exam.maxScore,
    score = grade.score,
  )

  private fun buildCrossSubjectSummary(
    subjectId: String,
    subjectNameAr: String,
    approvedPairs: List<Pair<LocalExamEntity, LocalStudentGradeEntity>>,
  ): CrossSubjectApprovedSummary? {
    val unweightedMean = GradeCalculator.computeUnweightedApprovedPercent(
      approvedPairs.map { (exam, grade) -> grade.score to exam.maxScore },
    ) ?: return null
    val passCount = approvedPairs.count { (exam, grade) -> grade.score >= exam.passingScore }
    val failCount = approvedPairs.size - passCount
    return CrossSubjectApprovedSummary(
      subjectId = subjectId,
      subjectNameAr = subjectNameAr,
      approvedExamsCount = approvedPairs.size,
      passedApprovedExamsCount = passCount,
      failedApprovedExamsCount = failCount,
      unweightedApprovedPercent = unweightedMean,
      resultBandAr = GradeCalculator.gradeBandAr(unweightedMean),
      isWeighted = false,
      sourceStatus = GradeWorkflowStatus.APPROVED_LOCKED,
    )
  }

  private fun buildDerivedIndicators(
    approvedSummaries: List<CrossSubjectApprovedSummary>,
    approvedPairs: List<Pair<LocalExamEntity, LocalStudentGradeEntity>>,
  ): DerivedAnalyticalIndicators {
    val meanAcrossSubjects = if (approvedSummaries.isEmpty()) {
      null
    } else {
      ((approvedSummaries.map { it.unweightedApprovedPercent }.average() * 10.0).roundToInt()) / 10.0
    }
    val strengthSubjects = approvedSummaries
      .filter { it.unweightedApprovedPercent >= strengthThresholdPercent }
      .map { it.subjectNameAr }
    val improvementSubjects = approvedSummaries
      .filter { it.unweightedApprovedPercent < improvementThresholdPercent }
      .map { it.subjectNameAr }

    // DEC-03: exclude UNSPECIFIED terms from progression comparisons.
    val termPoints = approvedPairs
      .mapNotNull { (exam, grade) ->
        val term = AcademicTerm.fromWire(exam.academicTerm)
        if (term == AcademicTerm.UNSPECIFIED || term.chronologicalOrder == null) null
        else term to GradeCalculator.percentage(grade.score, exam.maxScore)
      }
      .groupBy({ it.first }, { it.second })
      .entries
      .sortedBy { it.key.chronologicalOrder }
      .map { (term, percents) ->
        TermAnalyticalPoint(
          term = term,
          approvedExamsCount = percents.size,
          unweightedPercent = ((percents.average() * 10.0).roundToInt()) / 10.0,
        )
      }

    return DerivedAnalyticalIndicators(
      isOfficial = false,
      isWeighted = false,
      unweightedMeanPercentAcrossAuthorizedSubjects = meanAcrossSubjects,
      strengthSubjectNames = strengthSubjects,
      improvementFocusSubjectNames = improvementSubjects,
      termProgression = computeTrend(termPoints),
      termAverages = termPoints,
    )
  }

  internal fun detectSectionOwnershipConflicts(
    schoolId: String,
    academicYearId: String,
    sectionId: String,
    assignments: List<LocalTeacherAssignmentEntity>,
  ): List<AssignmentOwnershipConflict> = assignments
    .filter { it.academicYearId == academicYearId && it.sectionId == sectionId }
    .groupBy { it.subjectId }
    .mapNotNull { (subjectId, group) ->
      val teacherIds = group.map { it.teacherId }.distinct()
      if (teacherIds.size > 1) {
        AssignmentOwnershipConflict(
          schoolId = schoolId,
          academicYearId = academicYearId,
          sectionId = sectionId,
          subjectId = subjectId,
          conflictingAssignmentIds = group.map { it.id },
          conflictingTeacherIds = teacherIds,
        )
      } else {
        null
      }
    }

  private fun resolvePlacementForYear(
    student: LocalStudentEntity,
    requestedYearId: String,
    enrollments: List<LocalStudentEnrollmentEntity>,
  ): StudentPlacement? {
    val forYear = enrollments.filter { it.academicYearId == requestedYearId }
    val picked = forYear.firstOrNull { it.isCurrent } ?: forYear.firstOrNull()
    if (picked != null) {
      return StudentPlacement(
        gradeLevelId = picked.gradeLevelId,
        sectionId = picked.sectionId,
        enrollmentStatus = mapEnrollmentStatusToStudentStatus(
          EnrollmentRecordStatus.fromWire(picked.enrollmentStatus),
        ),
      )
    }
    if (student.academicYearId == requestedYearId) {
      return StudentPlacement(
        gradeLevelId = student.gradeLevelId,
        sectionId = student.sectionId,
        enrollmentStatus = StudentEnrollmentStatus.fromWire(student.enrollmentStatus),
      )
    }
    return null
  }

  private fun mapEnrollmentStatusToStudentStatus(
    status: EnrollmentRecordStatus,
  ): StudentEnrollmentStatus = when (status) {
    EnrollmentRecordStatus.ACTIVE -> StudentEnrollmentStatus.ACTIVE
    EnrollmentRecordStatus.TRANSFERRED_OUT -> StudentEnrollmentStatus.TRANSFERRED
    EnrollmentRecordStatus.PROMOTED -> StudentEnrollmentStatus.ACTIVE
    EnrollmentRecordStatus.WITHDRAWN -> StudentEnrollmentStatus.WITHDRAWN
    EnrollmentRecordStatus.GRADUATED -> StudentEnrollmentStatus.GRADUATED
  }

  private fun buildBasicIdentity(
    student: LocalStudentEntity,
    requestedYear: LocalAcademicYearEntity,
    placement: StudentPlacement,
    gradeMap: Map<String, LocalGradeLevelEntity>,
    sectionMap: Map<String, LocalSectionEntity>,
  ): AcademicProfileBasicIdentity = AcademicProfileBasicIdentity(
    studentId = student.id,
    schoolId = student.schoolId,
    studentCode = student.studentCode,
    fullName = student.fullName,
    gender = StudentGender.fromWire(student.gender),
    academicYearId = requestedYear.id,
    academicYearLabel = requestedYear.label,
    gradeLevelId = placement.gradeLevelId,
    gradeLevelNameAr = gradeMap[placement.gradeLevelId]?.nameAr ?: "غير محدد",
    sectionId = placement.sectionId,
    sectionNameAr = sectionMap[placement.sectionId]?.nameAr ?: "غير محدد",
    enrollmentStatus = placement.enrollmentStatus,
    isArchived = student.isArchived,
  )

  private fun buildSensitiveContact(
    student: LocalStudentEntity,
  ): AcademicProfileSensitiveContact = AcademicProfileSensitiveContact(
    guardianName = student.guardianName,
    guardianPhone = student.guardianPhone,
    address = student.address,
    studentNotes = student.notes,
    dateOfBirthIso = student.dateOfBirthIso,
  )

  private fun LocalStudentEnrollmentEntity.toDomainRecord(
    yearMap: Map<String, LocalAcademicYearEntity>,
    gradeMap: Map<String, LocalGradeLevelEntity>,
    sectionMap: Map<String, LocalSectionEntity>,
    redactReason: Boolean,
  ): StudentEnrollmentRecord = StudentEnrollmentRecord(
    id = id,
    schoolId = schoolId,
    studentId = studentId,
    academicYearId = academicYearId,
    academicYearLabel = yearMap[academicYearId]?.label ?: "غير محدد",
    gradeLevelId = gradeLevelId,
    gradeLevelNameAr = gradeMap[gradeLevelId]?.nameAr ?: "غير محدد",
    sectionId = sectionId,
    sectionNameAr = sectionMap[sectionId]?.nameAr ?: "غير محدد",
    status = EnrollmentRecordStatus.fromWire(enrollmentStatus),
    startDateIso = startDateIso,
    endDateIso = endDateIso,
    isCurrent = isCurrent,
    reasonAr = if (redactReason) "" else reasonAr,
    recordedByProfileId = recordedByProfileId,
    recordedByRole = recordedByRole,
    createdAtEpochMs = createdAtEpochMs,
  )

  private fun LocalAcademicChangeLogEntity.toDomainEntry(): AcademicChangeLogEntry? {
    val parsedType = AcademicChangeEventType.fromWire(eventType) ?: return null
    val parsedScope = AcademicChangeVisibilityScope.entries.firstOrNull {
      it.name.equals(visibilityScope, ignoreCase = true)
    } ?: parsedType.defaultVisibilityScope
    return AcademicChangeLogEntry(
      id = id,
      schoolId = schoolId,
      academicYearId = academicYearId,
      studentId = studentId,
      sectionId = sectionId,
      subjectId = subjectId,
      examId = examId,
      eventType = parsedType,
      visibilityScope = parsedScope,
      previousValue = previousValue,
      newValue = newValue,
      reasonAr = reasonAr,
      actorProfileId = actorProfileId,
      actorRole = actorRole,
      createdAtEpochMs = createdAtEpochMs,
    )
  }

  /**
   * Read-time display projection for transfer/promotion logs so raw DB IDs (`year/grade/section`)
   * are resolved into readable Arabic labels for authorized viewers without altering the stored audit row.
   */
  private fun AcademicChangeLogEntry.formatForDisplay(
    yearMap: Map<String, LocalAcademicYearEntity>,
    gradeMap: Map<String, LocalGradeLevelEntity>,
    sectionMap: Map<String, LocalSectionEntity>,
  ): AcademicChangeLogEntry {
    if (eventType != AcademicChangeEventType.STUDENT_TRANSFERRED &&
      eventType != AcademicChangeEventType.STUDENT_PROMOTED
    ) {
      return this
    }
    return copy(
      previousValue = previousValue?.let { formatPlacementRefForDisplay(it, yearMap, gradeMap, sectionMap) },
      newValue = newValue?.let { formatPlacementRefForDisplay(it, yearMap, gradeMap, sectionMap) },
    )
  }

  private fun formatPlacementRefForDisplay(
    raw: String,
    yearMap: Map<String, LocalAcademicYearEntity>,
    gradeMap: Map<String, LocalGradeLevelEntity>,
    sectionMap: Map<String, LocalSectionEntity>,
  ): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return trimmed
    val parts = trimmed.split('/')
    if (parts.size == 3) {
      val yearLabel = yearMap[parts[0]]?.label?.takeIf { it.isNotBlank() }
      val gradeName = gradeMap[parts[1]]?.nameAr?.takeIf { it.isNotBlank() }
      val sectionName = sectionMap[parts[2]]?.nameAr?.takeIf { it.isNotBlank() }
      val classLabel = listOfNotNull(gradeName, sectionName?.let { "شعبة $it" }).joinToString(" - ")
      return when {
        classLabel.isNotBlank() && yearLabel != null -> "$classLabel ($yearLabel)"
        classLabel.isNotBlank() -> classLabel
        yearLabel != null -> "العام الدراسي $yearLabel"
        else -> "بيانات صف/شعبة غير متاحة"
      }
    }
    val looksLikeRawId = parts.any { segment ->
      RAW_ID_PREFIXES.any { prefix -> segment.startsWith(prefix) }
    }
    return if (looksLikeRawId) "بيانات صف/شعبة غير متاحة" else trimmed
  }

  private companion object {
    val RAW_ID_PREFIXES = listOf("year_", "grade_", "sec_", "std_", "enr_", "aclog_", "exam_", "subj_")
  }

  private fun LocalExamEntity.toExamModel(
    yearMap: Map<String, LocalAcademicYearEntity>,
    gradeMap: Map<String, LocalGradeLevelEntity>,
    sectionMap: Map<String, LocalSectionEntity>,
    subjectNameAr: String,
    studentGrade: LocalStudentGradeEntity?,
  ): ExamModel {
    val gradeName = gradeMap[gradeLevelId]?.nameAr ?: "غير محدد"
    val sectionName = sectionMap[sectionId]?.nameAr ?: "غير محدد"
    val pct = studentGrade?.let { GradeCalculator.percentage(it.score, maxScore) } ?: 0.0
    val passed = studentGrade?.let { it.score >= passingScore } == true
    return ExamModel(
      id = id,
      schoolId = schoolId,
      academicYearId = academicYearId,
      academicYearLabel = yearMap[academicYearId]?.label ?: "غير محدد",
      gradeLevelId = gradeLevelId,
      gradeLevelNameAr = gradeName,
      sectionId = sectionId,
      sectionDisplayLabel = "$gradeName - $sectionName",
      subjectId = subjectId,
      subjectNameAr = subjectNameAr,
      title = title,
      examType = ExamType.fromWire(examType),
      academicTerm = AcademicTerm.fromWire(academicTerm),
      examDateIso = examDateIso,
      maxScore = maxScore,
      passingScore = passingScore,
      workflowStatus = GradeWorkflowStatus.fromWire(workflowStatus),
      isArchived = isArchived,
      approvedByProfileId = approvedByProfileId,
      approvedByRole = approvedByRole,
      approvedAtEpochMs = approvedAtEpochMs,
      isDemoData = isDemoData,
      gradedCount = if (studentGrade != null) 1 else 0,
      averagePercent = pct,
      passCount = if (studentGrade != null && passed) 1 else 0,
      failCount = if (studentGrade != null && !passed) 1 else 0,
    )
  }

  private fun LocalStudentGradeEntity.toStudentGradeModel(
    student: LocalStudentEntity,
    exam: LocalExamEntity,
  ): StudentGradeModel {
    val pct = GradeCalculator.percentage(score, exam.maxScore)
    return StudentGradeModel(
      id = id,
      schoolId = schoolId,
      examId = examId,
      studentId = studentId,
      studentCode = student.studentCode,
      studentName = student.fullName,
      score = score,
      maxScore = exam.maxScore,
      passingScore = exam.passingScore,
      percentage = pct,
      passed = score >= exam.passingScore,
      gradeBandAr = GradeCalculator.gradeBandAr(pct),
      note = note,
      isLocked = isLocked,
      recordedByRole = recordedByRole,
    )
  }

  private fun LocalAttendanceRecordEntity.toAttendanceModel(
    student: LocalStudentEntity,
    yearMap: Map<String, LocalAcademicYearEntity>,
    gradeMap: Map<String, LocalGradeLevelEntity>,
    sectionMap: Map<String, LocalSectionEntity>,
  ): AttendanceRecordModel {
    val gradeName = gradeMap[gradeLevelId]?.nameAr ?: "غير محدد"
    val sectionName = sectionMap[sectionId]?.nameAr ?: "غير محدد"
    return AttendanceRecordModel(
      id = id,
      schoolId = schoolId,
      academicYearId = academicYearId,
      academicYearLabel = yearMap[academicYearId]?.label ?: "غير محدد",
      gradeLevelId = gradeLevelId,
      gradeLevelNameAr = gradeName,
      sectionId = sectionId,
      sectionDisplayLabel = "$gradeName - $sectionName",
      studentId = studentId,
      studentCode = student.studentCode,
      studentName = student.fullName,
      attendanceDateIso = attendanceDateIso,
      status = AttendanceStatus.fromWire(status),
      note = note,
      recordedByRole = recordedByRole,
      isDemoData = isDemoData,
    )
  }

  private data class StudentPlacement(
    val gradeLevelId: String,
    val sectionId: String,
    val enrollmentStatus: StudentEnrollmentStatus,
  )

  private data class AdminReferenceBundle(
    val years: List<LocalAcademicYearEntity>,
    val gradeLevels: List<LocalGradeLevelEntity>,
    val sections: List<LocalSectionEntity>,
  )

  private data class ReferenceBundle(
    val years: List<LocalAcademicYearEntity>,
    val gradeLevels: List<LocalGradeLevelEntity>,
    val sections: List<LocalSectionEntity>,
    val subjects: List<LocalSubjectEntity>,
    val assignments: List<LocalTeacherAssignmentEntity>,
  )

  private data class StudentRecordsBundle(
    val students: List<LocalStudentEntity>,
    val enrollments: List<LocalStudentEnrollmentEntity>,
    val attendance: List<LocalAttendanceRecordEntity>,
    val logs: List<LocalAcademicChangeLogEntity>,
  )

  private data class AcademicRecordsBundle(
    val exams: List<LocalExamEntity>,
    val grades: List<LocalStudentGradeEntity>,
    val notes: List<LocalClassroomNoteEntity>,
  )
}
