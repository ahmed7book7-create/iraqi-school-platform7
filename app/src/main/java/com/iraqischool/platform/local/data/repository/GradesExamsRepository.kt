package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.AcademicChangeLogDao
import com.iraqischool.platform.local.data.db.GradesExamsDao
import com.iraqischool.platform.local.data.db.LocalAcademicChangeLogEntity
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.data.db.StudentEnrollmentDao
import com.iraqischool.platform.local.model.ExamModel
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeCalculator
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentGradeModel
import com.iraqischool.platform.local.model.StudentGradeSummary
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeEventType
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeVisibilityScope
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

/**
 * Operational repository for Section 5: Grades & Examinations Management.
 * Enforces [LocalAuthorizationGuard] on ALL reads (blocking TECH_ADMIN, ADMIN_STAFF, ACCOUNTANT)
 * and mutations, validates score bounds and exam-section-year-grade consistency,
 * implements DRAFT -> UNDER_REVIEW -> APPROVED_LOCKED workflow, and restricts final approval/reopen
 * strictly to PRINCIPAL and VICE_PRINCIPAL with atomic locking and audit trails.
 */
class GradesExamsRepository(
  private val schoolDao: LocalSchoolDao,
  private val structureDao: SchoolStructureDao,
  private val studentDao: StudentDao,
  private val gradesDao: GradesExamsDao,
  private val authGuard: LocalAuthorizationGuard = DefaultLocalAuthorizationGuard,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
  private val idGenerator: () -> String = { UUID.randomUUID().toString() },
  private val teacherScopeResolver: TeacherScopeResolver? = null,
  private val enrollmentDao: StudentEnrollmentDao? = null,
  private val changeLogDao: AcademicChangeLogDao? = null,
  private val transactionRunner: LocalTransactionRunner = DirectLocalTransactionRunner,
) : GradesExamsRepositoryContract {

  fun observeExams(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String? = null,
    academicYearId: String? = null,
  ): Flow<LocalRepositoryResult<List<ExamModel>>> {
    val decision = authGuard.check(actorRole, SchoolModule.GRADES_EXAMS, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    val scopeFlow = TeacherScopeResolver.observeOrFailClosed(teacherScopeResolver, schoolId, actorRole, actorProfileId)

    val lookupsFlow = combine(
      schoolDao.observeAcademicYears(schoolId),
      structureDao.observeGradeLevels(schoolId),
      structureDao.observeSections(schoolId),
      structureDao.observeSubjects(schoolId),
    ) { years, grades, sections, subjects ->
      LookupBundle(years, grades, sections, subjects)
    }

    return combine(
      scopeFlow,
      gradesDao.observeExams(schoolId),
      gradesDao.observeAllGrades(schoolId),
      lookupsFlow,
    ) { scope, exams, allGrades, lookups ->
      if (scope is TeacherScope.EmptyBlockedScope) {
        return@combine LocalRepositoryResult.Denied(
          TeacherScopeResolver.toDenied(SchoolModule.GRADES_EXAMS, ModuleAction.VIEW, scope),
        )
      }
      val requestedYearFilter = academicYearId?.trim()?.takeIf { it.isNotEmpty() }
      val visibleExams = if (scope is TeacherScope.Scoped) {
        exams.filter { scope.allowsPair(it.sectionId, it.subjectId, it.academicYearId) }
      } else if (requestedYearFilter != null) {
        exams.filter { it.academicYearId == requestedYearFilter }
      } else {
        exams
      }
      val yearMap = lookups.years.associateBy { it.id }
      val gradeMap = lookups.grades.associateBy { it.id }
      val sectionMap = lookups.sections.associateBy { it.id }
      val subjectMap = lookups.subjects.associateBy { it.id }
      val gradesByExam = allGrades.groupBy { it.examId }

      LocalRepositoryResult.Success(
        visibleExams.map { e ->
          val eGrades = gradesByExam[e.id].orEmpty()
          val summary = GradeCalculator.computeExamSummary(eGrades.map { it.score }, e.maxScore, e.passingScore)
          val gName = gradeMap[e.gradeLevelId]?.nameAr ?: "غير محدد"
          val secName = sectionMap[e.sectionId]?.nameAr ?: "غير محدد"
          ExamModel(
            id = e.id,
            schoolId = e.schoolId,
            academicYearId = e.academicYearId,
            academicYearLabel = yearMap[e.academicYearId]?.label ?: "غير محدد",
            gradeLevelId = e.gradeLevelId,
            gradeLevelNameAr = gName,
            sectionId = e.sectionId,
            sectionDisplayLabel = "$gName — شعبة $secName",
            subjectId = e.subjectId,
            subjectNameAr = subjectMap[e.subjectId]?.nameAr ?: "غير محدد",
            title = e.title,
            examType = ExamType.fromWire(e.examType),
            academicTerm = AcademicTerm.fromWire(e.academicTerm),
            examDateIso = e.examDateIso,
            maxScore = e.maxScore,
            passingScore = e.passingScore,
            workflowStatus = GradeWorkflowStatus.fromWire(e.workflowStatus),
            isArchived = e.isArchived,
            approvedByProfileId = e.approvedByProfileId,
            approvedByRole = e.approvedByRole,
            approvedAtEpochMs = e.approvedAtEpochMs,
            isDemoData = e.isDemoData,
            gradedCount = summary.gradedCount,
            averagePercent = summary.averagePercent,
            passCount = summary.passCount,
            failCount = summary.failCount,
          )
        }
      )
    }
  }

  fun observeGradesForExam(
    schoolId: String,
    actorRole: SchoolRole,
    examId: String,
    actorProfileId: String? = null,
  ): Flow<LocalRepositoryResult<List<StudentGradeModel>>> {
    val decision = authGuard.check(actorRole, SchoolModule.GRADES_EXAMS, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    val scopeFlow = TeacherScopeResolver.observeOrFailClosed(teacherScopeResolver, schoolId, actorRole, actorProfileId)

    return combine(
      scopeFlow,
      gradesDao.observeExams(schoolId),
      gradesDao.observeGradesForExam(schoolId, examId),
      studentDao.observeStudents(schoolId),
    ) { scope, exams, grades, students ->
      if (scope is TeacherScope.EmptyBlockedScope) {
        return@combine LocalRepositoryResult.Denied(
          TeacherScopeResolver.toDenied(SchoolModule.GRADES_EXAMS, ModuleAction.VIEW, scope),
        )
      }
      val exam = exams.firstOrNull { it.id == examId }
        ?: return@combine LocalRepositoryResult.NotFound("الامتحان غير موجود.")
      if (scope is TeacherScope.Scoped && !scope.allowsPair(exam.sectionId, exam.subjectId, exam.academicYearId)) {
        return@combine LocalRepositoryResult.Denied(
          TeacherScopeResolver.toOutOfScopeDenied(
            SchoolModule.GRADES_EXAMS,
            ModuleAction.VIEW,
            "الامتحان خارج نطاق الشعب والمواد المسندة للمعلم.",
          ),
        )
      }
      val studentMap = students.associateBy { it.id }

      LocalRepositoryResult.Success(
        grades.map { g ->
          val st = studentMap[g.studentId]
          val pct = GradeCalculator.percentage(g.score, exam.maxScore)
          StudentGradeModel(
            id = g.id,
            schoolId = g.schoolId,
            examId = g.examId,
            studentId = g.studentId,
            studentCode = st?.studentCode ?: "—",
            studentName = st?.fullName ?: "طالب غير معروف",
            score = g.score,
            maxScore = exam.maxScore,
            passingScore = exam.passingScore,
            percentage = pct,
            passed = g.score >= exam.passingScore,
            gradeBandAr = GradeCalculator.gradeBandAr(pct),
            note = g.note,
            isLocked = g.isLocked || exam.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name,
            recordedByRole = g.recordedByRole,
          )
        }
      )
    }
  }

  fun observeStudentGradeSummaries(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String? = null,
    academicYearId: String? = null,
  ): Flow<LocalRepositoryResult<List<StudentGradeSummary>>> {
    val decision = authGuard.check(actorRole, SchoolModule.GRADES_EXAMS, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    val scopeFlow = TeacherScopeResolver.observeOrFailClosed(teacherScopeResolver, schoolId, actorRole, actorProfileId)

    return combine(
      scopeFlow,
      schoolDao.observeAcademicYears(schoolId),
      gradesDao.observeExams(schoolId),
      gradesDao.observeAllGrades(schoolId),
      studentDao.observeStudents(schoolId),
    ) { scope, years, exams, grades, students ->
      if (scope is TeacherScope.EmptyBlockedScope) {
        return@combine LocalRepositoryResult.Denied(
          TeacherScopeResolver.toDenied(SchoolModule.GRADES_EXAMS, ModuleAction.VIEW, scope),
        )
      }
      val resolvedYearId = if (scope is TeacherScope.Scoped) {
        scope.academicYearId
      } else {
        academicYearId?.trim()?.takeIf { it.isNotEmpty() }
          ?: years.firstOrNull { it.isCurrent && !it.isArchived }?.id
          ?: years.filter { !it.isArchived }.maxByOrNull { it.startDateIso }?.id
          ?: years.maxByOrNull { it.startDateIso }?.id
      }
      val visibleExams = if (scope is TeacherScope.Scoped) {
        exams.filter { !it.isArchived && scope.allowsPair(it.sectionId, it.subjectId, it.academicYearId) }
      } else {
        exams.filter { !it.isArchived && (resolvedYearId == null || it.academicYearId == resolvedYearId) }
      }
      val visibleStudents = if (scope is TeacherScope.Scoped) {
        students.filter { scope.allowsSection(it.sectionId, it.academicYearId) }
      } else {
        students
      }
      val examMap = visibleExams.associateBy { it.id }
      val gradesByStudent = grades.groupBy { it.studentId }
      val summaries = visibleStudents.mapNotNull { st ->
        val relevantEntries = gradesByStudent[st.id].orEmpty().mapNotNull { g ->
          val exam = examMap[g.examId] ?: return@mapNotNull null
          exam to g
        }
        val approvedEntries = relevantEntries.filter { (exam, g) ->
          GradeCalculator.isStrictlyApprovedGrade(
            isExamArchived = exam.isArchived,
            examWorkflowStatus = GradeWorkflowStatus.fromWire(exam.workflowStatus),
            isGradeLocked = g.isLocked,
            maxScore = exam.maxScore,
            score = g.score,
          )
        }
        val draftOrReviewCount = relevantEntries.count { (exam, _) ->
          val stFlow = GradeWorkflowStatus.fromWire(exam.workflowStatus)
          stFlow == GradeWorkflowStatus.DRAFT || stFlow == GradeWorkflowStatus.UNDER_REVIEW
        }
        if (approvedEntries.isEmpty() && draftOrReviewCount == 0) {
          return@mapNotNull null
        }

        val approvedModels = approvedEntries.map { (exam, g) ->
          val pct = GradeCalculator.percentage(g.score, exam.maxScore)
          StudentGradeModel(
            id = g.id,
            schoolId = g.schoolId,
            examId = g.examId,
            studentId = g.studentId,
            studentCode = st.studentCode,
            studentName = st.fullName,
            score = g.score,
            maxScore = exam.maxScore,
            passingScore = exam.passingScore,
            percentage = pct,
            passed = g.score >= exam.passingScore,
            gradeBandAr = GradeCalculator.gradeBandAr(pct),
            note = g.note,
            isLocked = g.isLocked,
            recordedByRole = g.recordedByRole,
          )
        }
        val subjectApprovedPercents = approvedEntries
          .groupBy { (exam, _) -> exam.subjectId }
          .values
          .mapNotNull { pairs ->
            GradeCalculator.computeUnweightedApprovedPercent(
              pairs.map { (exam, g) -> g.score to exam.maxScore },
            )
          }
        GradeCalculator.computeStudentSummary(
          studentId = st.id,
          studentName = st.fullName,
          studentCode = st.studentCode,
          grades = approvedModels,
          approvedSubjectsCount = subjectApprovedPercents.size,
          unweightedSubjectPercents = subjectApprovedPercents,
          draftOrReviewCount = draftOrReviewCount,
        )
      }
      LocalRepositoryResult.Success(summaries)
    }
  }

  suspend fun createExam(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    sectionId: String,
    subjectId: String,
    title: String,
    examType: ExamType,
    examDateIso: String,
    maxScore: Double,
    passingScore: Double = maxScore * 0.5,
    expectedAcademicYearId: String? = null,
    expectedGradeLevelId: String? = null,
    academicTerm: AcademicTerm = AcademicTerm.UNSPECIFIED,
  ): LocalRepositoryResult<String> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return it }
    val cleanTitle = title.trim()
    val cleanDate = examDateIso.trim()
    if (cleanTitle.length < 3) return LocalRepositoryResult.ValidationError("عنوان الامتحان يجب أن لا يقل عن 3 أحرف.")
    if (!LocalDateValidator.isValidIsoDate(cleanDate)) {
      return LocalRepositoryResult.ValidationError("تاريخ الامتحان غير صالح. استخدم YYYY-MM-DD.")
    }
    if (!maxScore.isFinite() || maxScore <= 0.0 || maxScore > 1000.0) {
      return LocalRepositoryResult.ValidationError("الدرجة القصوى يجب أن تكون رقماً موجباً بين 1 و 1000.")
    }
    if (!passingScore.isFinite() || passingScore < 0.0 || passingScore > maxScore) {
      return LocalRepositoryResult.ValidationError("درجة النجاح يجب أن تكون بين 0 والدرجة القصوى.")
    }

    return runSafeDbWrite(
      operation = "createExam",
      onConstraint = {
        LocalRepositoryResult.ValidationError("يوجد امتحان بنفس العنوان والتاريخ والمادة والشعبة.")
      },
    ) {
      val section = structureDao.getSectionById(schoolId, sectionId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("الشعبة المحددة غير موجودة أو تتبع مدرسة أخرى.")
      if (section.isArchived) return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن إنشاء امتحان لشعبة مؤرشفة.")
      if (expectedAcademicYearId != null && section.academicYearId != expectedAcademicYearId) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي للامتحان غير متوافق مع عام الشعبة.")
      }
      if (expectedGradeLevelId != null && section.gradeLevelId != expectedGradeLevelId) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("الصف الدراسي للامتحان غير متوافق مع صف الشعبة.")
      }

      val subject = structureDao.getSubjectById(schoolId, subjectId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("المادة المحددة غير موجودة أو تتبع مدرسة أخرى.")
      if (subject.isArchived) return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن إنشاء امتحان لمادة مؤرشفة.")

      checkTeacherPairWriteScope(
        schoolId = schoolId,
        actorRole = actorRole,
        actorProfileId = actorProfileId,
        action = ModuleAction.CREATE,
        sectionId = section.id,
        subjectId = subject.id,
        academicYearId = section.academicYearId,
      )?.let { return@runSafeDbWrite it }

      val id = "exam_${idGenerator()}"
      val now = nowEpochMsProvider()
      gradesDao.insertExam(
        LocalExamEntity(
          id = id,
          schoolId = schoolId,
          academicYearId = section.academicYearId,
          gradeLevelId = section.gradeLevelId,
          sectionId = section.id,
          subjectId = subject.id,
          title = cleanTitle,
          examType = examType.name,
          academicTerm = academicTerm.name,
          examDateIso = cleanDate,
          maxScore = maxScore,
          passingScore = passingScore,
          workflowStatus = GradeWorkflowStatus.DRAFT.name,
          isArchived = false,
          isDemoData = false,
          createdAtEpochMs = now,
          updatedAtEpochMs = now,
        )
      )
      val termSuffix = if (academicTerm != AcademicTerm.UNSPECIFIED) " — ${academicTerm.labelAr}" else ""
      audit(schoolId, actorProfileId, actorRole, "CREATE_EXAM", true, "إنشاء امتحان «$cleanTitle» (${subject.nameAr}$termSuffix) بدرجة قصوى $maxScore.")
      LocalRepositoryResult.Success(id)
    }
  }

  suspend fun recordOrUpdateStudentGrade(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    examId: String,
    studentId: String,
    score: Double,
    note: String = "",
  ): LocalRepositoryResult<String> {
    var auditAction: String? = null
    var auditSummary: String? = null
    var auditAllowed = true
    val result = runSafeDbWrite(operation = "recordOrUpdateStudentGrade") {
      transactionRunner.run {
        val exam = gradesDao.getExamById(schoolId, examId)
        if (exam == null) {
          denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return@run it }
          return@run LocalRepositoryResult.NotFound("الامتحان غير موجود.")
        }
        val existing = gradesDao.getGradeByExamAndStudent(schoolId, examId, studentId)
        val action = if (existing == null) ModuleAction.CREATE else ModuleAction.UPDATE
        denyIfNotAllowed(schoolId, actorRole, actorProfileId, action)?.let { return@run it }
        checkTeacherPairWriteScope(
          schoolId = schoolId,
          actorRole = actorRole,
          actorProfileId = actorProfileId,
          action = action,
          sectionId = exam.sectionId,
          subjectId = exam.subjectId,
          academicYearId = exam.academicYearId,
        )?.let { return@run it }

        if (exam.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name || existing?.isLocked == true) {
          auditAction = "MODIFY_LOCKED_GRADE_BLOCKED"
          auditAllowed = false
          auditSummary = "رفض تعديل درجة في امتحان معتمد ومقفل (${exam.title})."
          return@run LocalRepositoryResult.ValidationError("الامتحان معتمد ومقفل ولا يمكن تعديل درجاته دون إعادة فتح رسمية من المدير أو المعاون.")
        }
        if (!score.isFinite() || score < 0.0) {
          return@run LocalRepositoryResult.ValidationError("الدرجة يجب أن تكون رقماً صالحاً غير سالب.")
        }
        if (score > exam.maxScore) {
          return@run LocalRepositoryResult.ValidationError("لا يمكن إدخال درجة ($score) تتجاوز الدرجة القصوى للامتحان (${exam.maxScore}).")
        }

        val student = studentDao.getStudentById(schoolId, studentId)
          ?: return@run LocalRepositoryResult.ValidationError("الطالب غير موجود أو يتبع مدرسة أخرى.")
        if (student.isArchived) return@run LocalRepositoryResult.ValidationError("لا يمكن إدخال درجة لطالب مؤرشف.")
        val matchesCurrentPlacement =
          student.academicYearId == exam.academicYearId && student.sectionId == exam.sectionId
        val matchesHistoricalEnrollment = if (!matchesCurrentPlacement && enrollmentDao != null) {
          enrollmentDao.getEnrollmentsForStudentInYearAndSection(
            schoolId = schoolId,
            studentId = student.id,
            academicYearId = exam.academicYearId,
            sectionId = exam.sectionId,
          ).any { enrollment ->
            isDateWithinEnrollment(exam.examDateIso, enrollment.startDateIso, enrollment.endDateIso)
          }
        } else {
          false
        }
        if (!matchesCurrentPlacement && !matchesHistoricalEnrollment) {
          return@run LocalRepositoryResult.ValidationError("الطالب لا ينتمي إلى الشعبة المرتبطة بهذا الامتحان خلال تاريخه.")
        }

        val now = nowEpochMsProvider()
        if (existing == null) {
          val id = "grd_${idGenerator()}"
          gradesDao.insertGrade(
            LocalStudentGradeEntity(
              id = id,
              schoolId = schoolId,
              examId = exam.id,
              studentId = student.id,
              score = score,
              note = note.trim(),
              isLocked = false,
              recordedByProfileId = actorProfileId,
              recordedByRole = actorRole.name,
              createdAtEpochMs = now,
              updatedAtEpochMs = now,
            )
          )
          if (changeLogDao != null) {
            changeLogDao.insertLog(
              LocalAcademicChangeLogEntity(
                id = "aclog_${idGenerator()}",
                schoolId = schoolId,
                academicYearId = exam.academicYearId,
                studentId = student.id,
                sectionId = exam.sectionId,
                subjectId = exam.subjectId,
                examId = exam.id,
                eventType = AcademicChangeEventType.GRADE_CREATED.name,
                visibilityScope = AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY.name,
                previousValue = null,
                newValue = formatScoreRatio(score, exam.maxScore),
                reasonAr = null,
                actorProfileId = actorProfileId,
                actorRole = actorRole.name,
                createdAtEpochMs = now,
              )
            )
          }
          auditAction = "RECORD_GRADE"
          auditSummary = "رصد درجة $score/${exam.maxScore} للطالب ${student.fullName} في «${exam.title}»."
          LocalRepositoryResult.Success(id)
        } else {
          gradesDao.updateGrade(
            existing.copy(
              score = score,
              note = note.trim(),
              recordedByProfileId = actorProfileId,
              recordedByRole = actorRole.name,
              updatedAtEpochMs = now,
            )
          )
          if (changeLogDao != null) {
            changeLogDao.insertLog(
              LocalAcademicChangeLogEntity(
                id = "aclog_${idGenerator()}",
                schoolId = schoolId,
                academicYearId = exam.academicYearId,
                studentId = student.id,
                sectionId = exam.sectionId,
                subjectId = exam.subjectId,
                examId = exam.id,
                eventType = AcademicChangeEventType.GRADE_UPDATED.name,
                visibilityScope = AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY.name,
                previousValue = formatScoreRatio(existing.score, exam.maxScore),
                newValue = formatScoreRatio(score, exam.maxScore),
                reasonAr = null,
                actorProfileId = actorProfileId,
                actorRole = actorRole.name,
                createdAtEpochMs = now,
              )
            )
          }
          auditAction = "UPDATE_GRADE"
          auditSummary = "تعديل درجة الطالب ${student.fullName} إلى $score/${exam.maxScore} في «${exam.title}»."
          LocalRepositoryResult.Success(existing.id)
        }
      }
    }
    if (auditAction != null && auditSummary != null) {
      if (result is LocalRepositoryResult.Success || !auditAllowed) {
        audit(schoolId, actorProfileId, actorRole, auditAction, auditAllowed, auditSummary)
      }
    }
    return result
  }

  suspend fun submitExamForReview(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    examId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    var examTitle: String? = null
    val result = runSafeDbWrite(operation = "submitExamForReview") {
      transactionRunner.run {
        val exam = gradesDao.getExamById(schoolId, examId)
          ?: return@run LocalRepositoryResult.NotFound("الامتحان غير موجود.")
        checkTeacherPairWriteScope(
          schoolId = schoolId,
          actorRole = actorRole,
          actorProfileId = actorProfileId,
          action = ModuleAction.UPDATE,
          sectionId = exam.sectionId,
          subjectId = exam.subjectId,
          academicYearId = exam.academicYearId,
        )?.let { return@run it }
        if (exam.workflowStatus != GradeWorkflowStatus.DRAFT.name) {
          return@run LocalRepositoryResult.ValidationError("يمكن إرسال المسودات فقط إلى المراجعة.")
        }
        if (gradesDao.countGradesForExam(schoolId, examId) == 0) {
          return@run LocalRepositoryResult.ValidationError("يرجى إدخال درجة واحدة على الأقل قبل الإرسال للمراجعة.")
        }
        val now = nowEpochMsProvider()
        gradesDao.updateExamApprovalState(
          schoolId = schoolId,
          examId = examId,
          status = GradeWorkflowStatus.UNDER_REVIEW.name,
          approvedByProfileId = null,
          approvedByRole = null,
          approvedAtEpochMs = null,
          updatedAt = now,
        )
        if (changeLogDao != null) {
          changeLogDao.insertLog(
            LocalAcademicChangeLogEntity(
              id = "aclog_${idGenerator()}",
              schoolId = schoolId,
              academicYearId = exam.academicYearId,
              studentId = null,
              sectionId = exam.sectionId,
              subjectId = exam.subjectId,
              examId = exam.id,
              eventType = AcademicChangeEventType.EXAM_SUBMITTED_FOR_REVIEW.name,
              visibilityScope = AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY.name,
              previousValue = GradeWorkflowStatus.DRAFT.name,
              newValue = GradeWorkflowStatus.UNDER_REVIEW.name,
              reasonAr = null,
              actorProfileId = actorProfileId,
              actorRole = actorRole.name,
              createdAtEpochMs = now,
            )
          )
        }
        examTitle = exam.title
        LocalRepositoryResult.Success(Unit)
      }
    }
    if (result is LocalRepositoryResult.Success) {
      audit(schoolId, actorProfileId, actorRole, "SUBMIT_EXAM_REVIEW", true, "إرسال امتحان «${examTitle.orEmpty()}» إلى المراجعة.")
    }
    return result
  }

  suspend fun returnExamToDraft(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    examId: String,
    reasonAr: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.APPROVE_LOCK)?.let { return it }
    val cleanReason = reasonAr.trim()
    var examTitle: String? = null
    val result = runSafeDbWrite(operation = "returnExamToDraft") {
      transactionRunner.run {
        val exam = gradesDao.getExamById(schoolId, examId)
          ?: return@run LocalRepositoryResult.NotFound("الامتحان غير موجود.")
        if (exam.workflowStatus != GradeWorkflowStatus.UNDER_REVIEW.name) {
          return@run LocalRepositoryResult.ValidationError("يمكن إرجاع الامتحانات قيد المراجعة فقط إلى مسودة.")
        }
        val now = nowEpochMsProvider()
        gradesDao.updateExamApprovalState(
          schoolId = schoolId,
          examId = examId,
          status = GradeWorkflowStatus.DRAFT.name,
          approvedByProfileId = null,
          approvedByRole = null,
          approvedAtEpochMs = null,
          updatedAt = now,
        )
        if (changeLogDao != null) {
          changeLogDao.insertLog(
            LocalAcademicChangeLogEntity(
              id = "aclog_${idGenerator()}",
              schoolId = schoolId,
              academicYearId = exam.academicYearId,
              studentId = null,
              sectionId = exam.sectionId,
              subjectId = exam.subjectId,
              examId = exam.id,
              eventType = AcademicChangeEventType.EXAM_RETURNED_TO_DRAFT.name,
              visibilityScope = AcademicChangeVisibilityScope.SUBJECT_OWNER_ONLY.name,
              previousValue = GradeWorkflowStatus.UNDER_REVIEW.name,
              newValue = GradeWorkflowStatus.DRAFT.name,
              reasonAr = cleanReason.ifBlank { null },
              actorProfileId = actorProfileId,
              actorRole = actorRole.name,
              createdAtEpochMs = now,
            )
          )
        }
        examTitle = exam.title
        LocalRepositoryResult.Success(Unit)
      }
    }
    if (result is LocalRepositoryResult.Success) {
      audit(
        schoolId,
        actorProfileId,
        actorRole,
        "RETURN_EXAM_DRAFT",
        true,
        "إرجاع «${examTitle.orEmpty()}» إلى مسودة. السبب: ${cleanReason.ifBlank { "دون ملاحظة" }}.",
      )
    }
    return result
  }

  suspend fun approveAndLockExam(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    examId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.APPROVE_LOCK)?.let { return it }
    var examTitle: String? = null
    val result = runSafeDbWrite(operation = "approveAndLockExam") {
      transactionRunner.run {
        val exam = gradesDao.getExamById(schoolId, examId)
          ?: return@run LocalRepositoryResult.NotFound("الامتحان غير موجود.")
        if (exam.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name) {
          return@run LocalRepositoryResult.ValidationError("الامتحان معتمد ومقفل مسبقاً.")
        }
        if (exam.workflowStatus != GradeWorkflowStatus.UNDER_REVIEW.name) {
          return@run LocalRepositoryResult.ValidationError("يجب إرسال الامتحان للمراجعة أولاً قبل الاعتماد النهائي والقفل.")
        }
        if (gradesDao.countGradesForExam(schoolId, examId) == 0) {
          return@run LocalRepositoryResult.ValidationError("لا يمكن اعتماد امتحان دون درجات مسجلة.")
        }
        val now = nowEpochMsProvider()
        gradesDao.approveAndLockExamAtomically(
          schoolId = schoolId,
          examId = examId,
          approvedStatus = GradeWorkflowStatus.APPROVED_LOCKED.name,
          approvedByProfileId = actorProfileId,
          approvedByRole = actorRole.name,
          nowEpochMs = now,
        )
        if (changeLogDao != null) {
          changeLogDao.insertLog(
            LocalAcademicChangeLogEntity(
              id = "aclog_${idGenerator()}",
              schoolId = schoolId,
              academicYearId = exam.academicYearId,
              studentId = null,
              sectionId = exam.sectionId,
              subjectId = exam.subjectId,
              examId = exam.id,
              eventType = AcademicChangeEventType.EXAM_APPROVED_LOCKED.name,
              visibilityScope = AcademicChangeVisibilityScope.OFFICIAL_LOCKED.name,
              previousValue = GradeWorkflowStatus.UNDER_REVIEW.name,
              newValue = GradeWorkflowStatus.APPROVED_LOCKED.name,
              reasonAr = null,
              actorProfileId = actorProfileId,
              actorRole = actorRole.name,
              createdAtEpochMs = now,
            )
          )
        }
        examTitle = exam.title
        LocalRepositoryResult.Success(Unit)
      }
    }
    if (result is LocalRepositoryResult.Success) {
      audit(schoolId, actorProfileId, actorRole, "APPROVE_LOCK_EXAM", true, "اعتماد وقفل درجات امتحان «${examTitle.orEmpty()}» نهائياً.")
    }
    return result
  }

  suspend fun reopenLockedExam(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    examId: String,
    reasonAr: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.APPROVE_LOCK)?.let { return it }
    val cleanReason = reasonAr.trim()
    if (cleanReason.length < 5) {
      return LocalRepositoryResult.ValidationError("يجب توثيق سبب إعادة فتح الدرجات المقفلة (5 أحرف على الأقل).")
    }
    var examTitle: String? = null
    val result = runSafeDbWrite(operation = "reopenLockedExam") {
      transactionRunner.run {
        val exam = gradesDao.getExamById(schoolId, examId)
          ?: return@run LocalRepositoryResult.NotFound("الامتحان غير موجود.")
        if (exam.workflowStatus != GradeWorkflowStatus.APPROVED_LOCKED.name) {
          return@run LocalRepositoryResult.ValidationError("الامتحان ليس في حالة مقفلة.")
        }
        val now = nowEpochMsProvider()
        gradesDao.reopenLockedExamAtomically(
          schoolId = schoolId,
          examId = examId,
          targetStatus = GradeWorkflowStatus.UNDER_REVIEW.name,
          nowEpochMs = now,
        )
        if (changeLogDao != null) {
          changeLogDao.insertLog(
            LocalAcademicChangeLogEntity(
              id = "aclog_${idGenerator()}",
              schoolId = schoolId,
              academicYearId = exam.academicYearId,
              studentId = null,
              sectionId = exam.sectionId,
              subjectId = exam.subjectId,
              examId = exam.id,
              eventType = AcademicChangeEventType.EXAM_REOPENED.name,
              visibilityScope = AcademicChangeVisibilityScope.OFFICIAL_LOCKED.name,
              previousValue = GradeWorkflowStatus.APPROVED_LOCKED.name,
              newValue = GradeWorkflowStatus.UNDER_REVIEW.name,
              reasonAr = cleanReason,
              actorProfileId = actorProfileId,
              actorRole = actorRole.name,
              createdAtEpochMs = now,
            )
          )
        }
        examTitle = exam.title
        LocalRepositoryResult.Success(Unit)
      }
    }
    if (result is LocalRepositoryResult.Success) {
      audit(
        schoolId,
        actorProfileId,
        actorRole,
        "REOPEN_LOCKED_EXAM",
        true,
        "إعادة فتح امتحان «${examTitle.orEmpty()}» للمراجعة. السبب الموثق: $cleanReason",
      )
    }
    return result
  }

  suspend fun deleteExam(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    examId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    return runSafeDbWrite(
      operation = "deleteExam",
      constraintMessageAr = "لا يمكن حذف الامتحان لوجود درجات مرتبطة به.",
    ) {
      val exam = gradesDao.getExamById(schoolId, examId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("الامتحان غير موجود.")
      if (exam.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن حذف امتحان معتمد ومقفل.")
      }
      val gradeCount = gradesDao.countGradesForExam(schoolId, examId)
      if (gradeCount > 0) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن حذف الامتحان لوجود $gradeCount درجة مرتبطة به.")
      }
      val deletedRows = gradesDao.deleteExam(schoolId, examId)
      if (deletedRows == 0) {
        return@runSafeDbWrite LocalRepositoryResult.NotFound("الامتحان غير موجود.")
      }
      audit(schoolId, actorProfileId, actorRole, "DELETE_EXAM", true, "حذف امتحان «${exam.title}» (${exam.id}).")
      LocalRepositoryResult.Success(Unit)
    }
  }

  private suspend fun denyIfNotAllowed(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
  ): LocalRepositoryResult.Denied? {
    val decision = authGuard.check(actorRole, SchoolModule.GRADES_EXAMS, action)
    if (decision is LocalAccessDecision.Denied) {
      audit(schoolId, actorProfileId, actorRole, action.name, false, decision.reasonAr)
      return LocalRepositoryResult.Denied(decision)
    }
    return null
  }

  private suspend fun checkTeacherPairWriteScope(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
    sectionId: String,
    subjectId: String,
    academicYearId: String,
  ): LocalRepositoryResult.Denied? {
    if (actorRole != SchoolRole.TEACHER) return null
    val scope = TeacherScopeResolver.resolveOrFailClosed(
      resolver = teacherScopeResolver,
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
      requestedAcademicYearId = academicYearId,
    )
    val denied = when (scope) {
      is TeacherScope.EmptyBlockedScope ->
        TeacherScopeResolver.toDenied(SchoolModule.GRADES_EXAMS, action, scope)
      is TeacherScope.Scoped -> when {
        !scope.canWrite -> TeacherScopeResolver.toReadOnlyDenied(SchoolModule.GRADES_EXAMS, action)
        !scope.allowsPair(sectionId, subjectId, academicYearId) ->
          TeacherScopeResolver.toOutOfScopeDenied(
            SchoolModule.GRADES_EXAMS,
            action,
            "الشعبة أو المادة المحددة خارج نطاق إسنادات المعلم للعام الدراسي الحالي.",
          )
        else -> null
      }
      is TeacherScope.FullSchoolScope,
      is TeacherScope.RoleWithoutTeacherScope -> null
    }
    if (denied != null) {
      audit(schoolId, actorProfileId, actorRole, "TEACHER_SCOPE_DENIED_${action.name}", false, denied.reasonAr)
      return LocalRepositoryResult.Denied(denied)
    }
    return null
  }

  private suspend fun audit(
    schoolId: String,
    actorProfileId: String,
    actorRole: SchoolRole,
    action: String,
    allowed: Boolean,
    summaryAr: String,
  ) {
    safeAuditWrite(operation = "gradesAudit:$action") {
      schoolDao.insertAuditLog(
        LocalAuditLogEntity(
          id = "audit_${idGenerator()}",
          schoolId = schoolId,
          actorProfileId = actorProfileId,
          actorRole = actorRole.name,
          module = SchoolModule.GRADES_EXAMS.name,
          action = action,
          allowed = allowed,
          summaryAr = summaryAr,
          createdAtEpochMs = nowEpochMsProvider(),
        )
      )
    }
  }

  private fun isDateWithinEnrollment(
    examDateIso: String,
    startDateIso: String,
    endDateIso: String?,
  ): Boolean {
    if (!LocalDateValidator.isValidIsoDate(examDateIso) || !LocalDateValidator.isValidIsoDate(startDateIso)) {
      return false
    }
    if (examDateIso < startDateIso) return false
    return endDateIso == null || (LocalDateValidator.isValidIsoDate(endDateIso) && examDateIso <= endDateIso)
  }

  private fun formatScoreRatio(score: Double, maxScore: Double): String {
    fun fmt(value: Double): String =
      if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
    return "${fmt(score)}/${fmt(maxScore)}"
  }

  private data class LookupBundle(
    val years: List<com.iraqischool.platform.local.data.db.LocalAcademicYearEntity>,
    val grades: List<com.iraqischool.platform.local.data.db.LocalGradeLevelEntity>,
    val sections: List<com.iraqischool.platform.local.data.db.LocalSectionEntity>,
    val subjects: List<com.iraqischool.platform.local.data.db.LocalSubjectEntity>,
  )
}
