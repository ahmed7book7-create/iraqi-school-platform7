package com.iraqischool.platform.local.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.GradesExamsDao
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.StudentDao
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
) : GradesExamsRepositoryContract {

  fun observeExams(
    schoolId: String,
    actorRole: SchoolRole,
  ): Flow<LocalRepositoryResult<List<ExamModel>>> {
    val decision = authGuard.check(actorRole, SchoolModule.GRADES_EXAMS, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    val lookupsFlow = combine(
      schoolDao.observeAcademicYears(schoolId),
      structureDao.observeGradeLevels(schoolId),
      structureDao.observeSections(schoolId),
      structureDao.observeSubjects(schoolId),
    ) { years, grades, sections, subjects ->
      LookupBundle(years, grades, sections, subjects)
    }

    return combine(
      gradesDao.observeExams(schoolId),
      gradesDao.observeAllGrades(schoolId),
      lookupsFlow,
    ) { exams, allGrades, lookups ->
      val yearMap = lookups.years.associateBy { it.id }
      val gradeMap = lookups.grades.associateBy { it.id }
      val sectionMap = lookups.sections.associateBy { it.id }
      val subjectMap = lookups.subjects.associateBy { it.id }
      val gradesByExam = allGrades.groupBy { it.examId }

      LocalRepositoryResult.Success(
        exams.map { e ->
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
  ): Flow<LocalRepositoryResult<List<StudentGradeModel>>> {
    val decision = authGuard.check(actorRole, SchoolModule.GRADES_EXAMS, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    return combine(
      gradesDao.observeExams(schoolId),
      gradesDao.observeGradesForExam(schoolId, examId),
      studentDao.observeStudents(schoolId),
    ) { exams, grades, students ->
      val exam = exams.firstOrNull { it.id == examId }
        ?: return@combine LocalRepositoryResult.NotFound("الامتحان غير موجود.")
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
  ): Flow<LocalRepositoryResult<List<StudentGradeSummary>>> {
    val decision = authGuard.check(actorRole, SchoolModule.GRADES_EXAMS, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    return combine(
      gradesDao.observeExams(schoolId),
      gradesDao.observeAllGrades(schoolId),
      studentDao.observeStudents(schoolId),
    ) { exams, grades, students ->
      val examMap = exams.associateBy { it.id }
      val gradesByStudent = grades.groupBy { it.studentId }
      val summaries = students.mapNotNull { st ->
        val sGrades = gradesByStudent[st.id].orEmpty().mapNotNull { g ->
          val exam = examMap[g.examId] ?: return@mapNotNull null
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
        if (sGrades.isEmpty()) null
        else GradeCalculator.computeStudentSummary(st.id, st.fullName, st.studentCode, sGrades)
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

    val section = structureDao.getSectionById(schoolId, sectionId)
      ?: return LocalRepositoryResult.ValidationError("الشعبة المحددة غير موجودة أو تتبع مدرسة أخرى.")
    if (section.isArchived) return LocalRepositoryResult.ValidationError("لا يمكن إنشاء امتحان لشعبة مؤرشفة.")
    if (expectedAcademicYearId != null && section.academicYearId != expectedAcademicYearId) {
      return LocalRepositoryResult.ValidationError("العام الدراسي للامتحان غير متوافق مع عام الشعبة.")
    }
    if (expectedGradeLevelId != null && section.gradeLevelId != expectedGradeLevelId) {
      return LocalRepositoryResult.ValidationError("الصف الدراسي للامتحان غير متوافق مع صف الشعبة.")
    }

    val subject = structureDao.getSubjectById(schoolId, subjectId)
      ?: return LocalRepositoryResult.ValidationError("المادة المحددة غير موجودة أو تتبع مدرسة أخرى.")
    if (subject.isArchived) return LocalRepositoryResult.ValidationError("لا يمكن إنشاء امتحان لمادة مؤرشفة.")

    val id = "exam_${idGenerator()}"
    val now = nowEpochMsProvider()
    return try {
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
      audit(schoolId, actorProfileId, actorRole, "CREATE_EXAM", true, "إنشاء امتحان «$cleanTitle» (${subject.nameAr}) بدرجة قصوى $maxScore.")
      LocalRepositoryResult.Success(id)
    } catch (_: SQLiteConstraintException) {
      LocalRepositoryResult.ValidationError("يوجد امتحان بنفس العنوان والتاريخ والمادة والشعبة.")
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
    val exam = gradesDao.getExamById(schoolId, examId)
      ?: run {
        denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return it }
        return LocalRepositoryResult.NotFound("الامتحان غير موجود.")
      }
    val existing = gradesDao.getGradeByExamAndStudent(schoolId, examId, studentId)
    val action = if (existing == null) ModuleAction.CREATE else ModuleAction.UPDATE
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, action)?.let { return it }

    if (exam.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name || existing?.isLocked == true) {
      audit(schoolId, actorProfileId, actorRole, "MODIFY_LOCKED_GRADE_BLOCKED", false, "رفض تعديل درجة في امتحان معتمد ومقفل (${exam.title}).")
      return LocalRepositoryResult.ValidationError("الامتحان معتمد ومقفل ولا يمكن تعديل درجاته دون إعادة فتح رسمية من المدير أو المعاون.")
    }
    if (!score.isFinite() || score < 0.0) {
      return LocalRepositoryResult.ValidationError("الدرجة يجب أن تكون رقماً صالحاً غير سالب.")
    }
    if (score > exam.maxScore) {
      return LocalRepositoryResult.ValidationError("لا يمكن إدخال درجة ($score) تتجاوز الدرجة القصوى للامتحان (${exam.maxScore}).")
    }

    val student = studentDao.getStudentById(schoolId, studentId)
      ?: return LocalRepositoryResult.ValidationError("الطالب غير موجود أو يتبع مدرسة أخرى.")
    if (student.isArchived) return LocalRepositoryResult.ValidationError("لا يمكن إدخال درجة لطالب مؤرشف.")
    if (student.sectionId != exam.sectionId) {
      return LocalRepositoryResult.ValidationError("الطالب لا ينتمي إلى الشعبة المرتبطة بهذا الامتحان.")
    }

    val now = nowEpochMsProvider()
    return if (existing == null) {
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
      audit(schoolId, actorProfileId, actorRole, "RECORD_GRADE", true, "رصد درجة $score/${exam.maxScore} للطالب ${student.fullName} في «${exam.title}».")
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
      audit(schoolId, actorProfileId, actorRole, "UPDATE_GRADE", true, "تعديل درجة الطالب ${student.fullName} إلى $score/${exam.maxScore} في «${exam.title}».")
      LocalRepositoryResult.Success(existing.id)
    }
  }

  suspend fun submitExamForReview(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    examId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    val exam = gradesDao.getExamById(schoolId, examId)
      ?: return LocalRepositoryResult.NotFound("الامتحان غير موجود.")
    if (exam.workflowStatus != GradeWorkflowStatus.DRAFT.name) {
      return LocalRepositoryResult.ValidationError("يمكن إرسال المسودات فقط إلى المراجعة.")
    }
    if (gradesDao.countGradesForExam(schoolId, examId) == 0) {
      return LocalRepositoryResult.ValidationError("يرجى إدخال درجة واحدة على الأقل قبل الإرسال للمراجعة.")
    }
    gradesDao.updateExamApprovalState(
      schoolId = schoolId,
      examId = examId,
      status = GradeWorkflowStatus.UNDER_REVIEW.name,
      approvedByProfileId = null,
      approvedByRole = null,
      approvedAtEpochMs = null,
      updatedAt = nowEpochMsProvider(),
    )
    audit(schoolId, actorProfileId, actorRole, "SUBMIT_EXAM_REVIEW", true, "إرسال امتحان «${exam.title}» إلى المراجعة.")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun returnExamToDraft(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    examId: String,
    reasonAr: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.APPROVE_LOCK)?.let { return it }
    val exam = gradesDao.getExamById(schoolId, examId)
      ?: return LocalRepositoryResult.NotFound("الامتحان غير موجود.")
    if (exam.workflowStatus != GradeWorkflowStatus.UNDER_REVIEW.name) {
      return LocalRepositoryResult.ValidationError("يمكن إرجاع الامتحانات قيد المراجعة فقط إلى مسودة.")
    }
    gradesDao.updateExamApprovalState(
      schoolId = schoolId,
      examId = examId,
      status = GradeWorkflowStatus.DRAFT.name,
      approvedByProfileId = null,
      approvedByRole = null,
      approvedAtEpochMs = null,
      updatedAt = nowEpochMsProvider(),
    )
    audit(schoolId, actorProfileId, actorRole, "RETURN_EXAM_DRAFT", true, "إرجاع «${exam.title}» إلى مسودة. السبب: ${reasonAr.trim().ifBlank { "دون ملاحظة" }}.")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun approveAndLockExam(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    examId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.APPROVE_LOCK)?.let { return it }
    val exam = gradesDao.getExamById(schoolId, examId)
      ?: return LocalRepositoryResult.NotFound("الامتحان غير موجود.")
    if (exam.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name) {
      return LocalRepositoryResult.ValidationError("الامتحان معتمد ومقفل مسبقاً.")
    }
    if (exam.workflowStatus != GradeWorkflowStatus.UNDER_REVIEW.name) {
      return LocalRepositoryResult.ValidationError("يجب إرسال الامتحان للمراجعة أولاً قبل الاعتماد النهائي والقفل.")
    }
    if (gradesDao.countGradesForExam(schoolId, examId) == 0) {
      return LocalRepositoryResult.ValidationError("لا يمكن اعتماد امتحان دون درجات مسجلة.")
    }
    gradesDao.approveAndLockExamAtomically(
      schoolId = schoolId,
      examId = examId,
      approvedStatus = GradeWorkflowStatus.APPROVED_LOCKED.name,
      approvedByProfileId = actorProfileId,
      approvedByRole = actorRole.name,
      nowEpochMs = nowEpochMsProvider(),
    )
    audit(schoolId, actorProfileId, actorRole, "APPROVE_LOCK_EXAM", true, "اعتماد وقفل درجات امتحان «${exam.title}» نهائياً.")
    return LocalRepositoryResult.Success(Unit)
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
    val exam = gradesDao.getExamById(schoolId, examId)
      ?: return LocalRepositoryResult.NotFound("الامتحان غير موجود.")
    if (exam.workflowStatus != GradeWorkflowStatus.APPROVED_LOCKED.name) {
      return LocalRepositoryResult.ValidationError("الامتحان ليس في حالة مقفلة.")
    }
    gradesDao.reopenLockedExamAtomically(
      schoolId = schoolId,
      examId = examId,
      targetStatus = GradeWorkflowStatus.UNDER_REVIEW.name,
      nowEpochMs = nowEpochMsProvider(),
    )
    audit(schoolId, actorProfileId, actorRole, "REOPEN_LOCKED_EXAM", true, "إعادة فتح امتحان «${exam.title}» للمراجعة. السبب الموثق: $cleanReason")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun deleteExam(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    examId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    val exam = gradesDao.getExamById(schoolId, examId)
      ?: return LocalRepositoryResult.NotFound("الامتحان غير موجود.")
    if (exam.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name) {
      return LocalRepositoryResult.ValidationError("لا يمكن حذف امتحان معتمد ومقفل.")
    }
    val gradeCount = gradesDao.countGradesForExam(schoolId, examId)
    if (gradeCount > 0) {
      return LocalRepositoryResult.ValidationError("لا يمكن حذف الامتحان لوجود $gradeCount درجة مرتبطة به.")
    }
    gradesDao.deleteExam(schoolId, examId)
    audit(schoolId, actorProfileId, actorRole, "DELETE_EXAM", true, "حذف امتحان «${exam.title}».")
    return LocalRepositoryResult.Success(Unit)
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

  private suspend fun audit(
    schoolId: String,
    actorProfileId: String,
    actorRole: SchoolRole,
    action: String,
    allowed: Boolean,
    summaryAr: String,
  ) {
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

  private data class LookupBundle(
    val years: List<com.iraqischool.platform.local.data.db.LocalAcademicYearEntity>,
    val grades: List<com.iraqischool.platform.local.data.db.LocalGradeLevelEntity>,
    val sections: List<com.iraqischool.platform.local.data.db.LocalSectionEntity>,
    val subjects: List<com.iraqischool.platform.local.data.db.LocalSubjectEntity>,
  )
}
