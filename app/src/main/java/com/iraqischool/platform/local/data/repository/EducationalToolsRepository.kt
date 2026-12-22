package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.EducationalToolsDao
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalBankQuestionEntity
import com.iraqischool.platform.local.data.db.LocalClassroomNoteEntity
import com.iraqischool.platform.local.data.db.LocalLessonPlanEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.model.AssessmentNoteCategory
import com.iraqischool.platform.local.model.BankQuestionModel
import com.iraqischool.platform.local.model.ClassroomAssessmentNoteModel
import com.iraqischool.platform.local.model.LessonPlanModel
import com.iraqischool.platform.local.model.LessonPlanStatus
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.QuestionDifficulty
import com.iraqischool.platform.local.model.QuestionType
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

data class EducationalToolsSnapshot(
  val lessonPlans: List<LessonPlanModel>,
  val questions: List<BankQuestionModel>,
  val classroomNotes: List<ClassroomAssessmentNoteModel>,
)

/**
 * Local-First Repository for Section 8 (`EDUCATIONAL_TOOLS`), strictly covering the 3 approved tools:
 * 1. Lesson Plans (`local_lesson_plans`)
 * 2. Question Bank (`local_question_bank`)
 * 3. Classroom Assessment Notes (`local_classroom_notes`)
 *
 * RBAC: VIEW/CREATE/UPDATE/ARCHIVE restricted to `PRINCIPAL`, `VICE_PRINCIPAL`, `TEACHER`.
 * DELETE restricted to `PRINCIPAL` and `VICE_PRINCIPAL`.
 */
class EducationalToolsRepository(
  private val schoolDao: LocalSchoolDao,
  private val structureDao: SchoolStructureDao,
  private val studentDao: StudentDao,
  private val toolsDao: EducationalToolsDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) : EducationalToolsRepositoryContract {

  fun observeToolsSnapshot(
    schoolId: String,
    actorRole: SchoolRole,
  ): Flow<LocalRepositoryResult<EducationalToolsSnapshot>> {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.EDUCATIONAL_TOOLS, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }
    val refsFlow = combine(
      schoolDao.observeAcademicYears(schoolId),
      structureDao.observeGradeLevels(schoolId),
      structureDao.observeSections(schoolId),
      structureDao.observeSubjects(schoolId),
      studentDao.observeStudents(schoolId),
    ) { years, grades, sections, subjects, students ->
      RefMaps(
        years = years.associateBy { it.id },
        grades = grades.associateBy { it.id },
        sections = sections.associateBy { it.id },
        subjects = subjects.associateBy { it.id },
        students = students.associateBy { it.id },
      )
    }
    return combine(
      refsFlow,
      toolsDao.observeLessonPlans(schoolId),
      toolsDao.observeQuestions(schoolId),
      toolsDao.observeClassroomNotes(schoolId),
    ) { refs, planEntities, qEntities, noteEntities ->
      val plans = planEntities.map { p ->
        LessonPlanModel(
          id = p.id,
          schoolId = p.schoolId,
          academicYearId = p.academicYearId,
          academicYearLabel = refs.years[p.academicYearId]?.label ?: p.academicYearId,
          gradeLevelId = p.gradeLevelId,
          gradeLevelNameAr = refs.grades[p.gradeLevelId]?.nameAr ?: p.gradeLevelId,
          subjectId = p.subjectId,
          subjectNameAr = refs.subjects[p.subjectId]?.nameAr ?: p.subjectId,
          sectionId = p.sectionId,
          sectionNameAr = p.sectionId?.let { refs.sections[it]?.nameAr },
          title = p.title,
          unitName = p.unitName,
          lessonDateIso = p.lessonDateIso,
          durationMinutes = p.durationMinutes,
          objectives = p.objectives,
          activities = p.activities,
          homework = p.homework,
          status = runCatching { LessonPlanStatus.valueOf(p.status) }.getOrDefault(LessonPlanStatus.DRAFT),
          isArchived = p.isArchived,
          isDemoData = p.isDemoData,
          createdByRole = runCatching { SchoolRole.valueOf(p.createdByRole) }.getOrDefault(SchoolRole.TEACHER),
        )
      }
      val questions = qEntities.map { q ->
        BankQuestionModel(
          id = q.id,
          schoolId = q.schoolId,
          academicYearId = q.academicYearId,
          gradeLevelId = q.gradeLevelId,
          gradeLevelNameAr = refs.grades[q.gradeLevelId]?.nameAr ?: q.gradeLevelId,
          subjectId = q.subjectId,
          subjectNameAr = refs.subjects[q.subjectId]?.nameAr ?: q.subjectId,
          questionText = q.questionText,
          questionType = runCatching { QuestionType.valueOf(q.questionType) }.getOrDefault(QuestionType.SHORT_ANSWER),
          difficulty = runCatching { QuestionDifficulty.valueOf(q.difficulty) }.getOrDefault(QuestionDifficulty.MEDIUM),
          optionsText = q.optionsText,
          correctAnswer = q.correctAnswer,
          marks = q.marks,
          isArchived = q.isArchived,
          isDemoData = q.isDemoData,
          createdByRole = runCatching { SchoolRole.valueOf(q.createdByRole) }.getOrDefault(SchoolRole.TEACHER),
        )
      }
      val notes = noteEntities.map { n ->
        val st = refs.students[n.studentId]
        ClassroomAssessmentNoteModel(
          id = n.id,
          schoolId = n.schoolId,
          academicYearId = n.academicYearId,
          gradeLevelId = n.gradeLevelId,
          gradeLevelNameAr = refs.grades[n.gradeLevelId]?.nameAr ?: n.gradeLevelId,
          sectionId = n.sectionId,
          sectionNameAr = refs.sections[n.sectionId]?.nameAr ?: n.sectionId,
          subjectId = n.subjectId,
          subjectNameAr = refs.subjects[n.subjectId]?.nameAr ?: n.subjectId,
          studentId = n.studentId,
          studentName = st?.fullName ?: n.studentId,
          studentCode = st?.studentCode ?: "",
          noteDateIso = n.noteDateIso,
          category = runCatching { AssessmentNoteCategory.valueOf(n.category) }.getOrDefault(AssessmentNoteCategory.PARTICIPATION),
          rating = n.rating,
          observation = n.observation,
          recommendedAction = n.recommendedAction,
          isArchived = n.isArchived,
          isDemoData = n.isDemoData,
          createdByRole = runCatching { SchoolRole.valueOf(n.createdByRole) }.getOrDefault(SchoolRole.TEACHER),
        )
      }
      LocalRepositoryResult.Success(EducationalToolsSnapshot(plans, questions, notes))
    }
  }

  // ---------------- Lesson Plans ----------------
  suspend fun createLessonPlan(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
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
    status: LessonPlanStatus = LessonPlanStatus.DRAFT,
  ): LocalRepositoryResult<String> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "CREATE_LESSON_PLAN")?.let { return it }
    if (title.trim().length < 2) return LocalRepositoryResult.ValidationError("يرجى إدخال عنوان واضح لخطة الدرس.")
    if (!LocalDateValidator.isValidIsoDate(lessonDateIso.trim())) return LocalRepositoryResult.ValidationError("تاريخ الدرس غير صالح (YYYY-MM-DD).")
    if (durationMinutes !in 1..240) return LocalRepositoryResult.ValidationError("مدة الدرس يجب أن تكون بين 1 و240 دقيقة.")
    schoolDao.getAcademicYearById(schoolId, academicYearId) ?: return LocalRepositoryResult.ValidationError("العام الدراسي غير موجود.")
    structureDao.getGradeLevelById(schoolId, gradeLevelId) ?: return LocalRepositoryResult.ValidationError("الصف غير موجود.")
    structureDao.getSubjectById(schoolId, subjectId) ?: return LocalRepositoryResult.ValidationError("المادة غير موجودة.")
    val cleanSection = sectionId?.takeIf { it.isNotBlank() }
    if (cleanSection != null) {
      val sec = structureDao.getSectionById(schoolId, cleanSection)
        ?: return LocalRepositoryResult.ValidationError("الشعبة غير موجودة.")
      if (sec.gradeLevelId != gradeLevelId || sec.academicYearId != academicYearId) {
        return LocalRepositoryResult.ValidationError("الشعبة المختارة لا تتبع الصف أو العام الدراسي المحدد.")
      }
    }
    val now = nowEpochMsProvider()
    val id = "lp_${UUID.randomUUID().toString().take(10)}"
    toolsDao.insertLessonPlan(
      LocalLessonPlanEntity(
        id, schoolId, academicYearId, gradeLevelId, subjectId, cleanSection,
        title.trim(), unitName.trim(), lessonDateIso.trim(), durationMinutes,
        objectives.trim(), activities.trim(), homework.trim(), status.name,
        false, false, actorProfileId, actorRole.name, now, now,
      ),
    )
    audit(schoolId, actorProfileId, actorRole, "CREATE_LESSON_PLAN", true, "إنشاء خطة درس «${title.trim()}».")
    return LocalRepositoryResult.Success(id)
  }

  suspend fun updateLessonPlanStatus(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    planId: String,
    status: LessonPlanStatus,
  ): LocalRepositoryResult<Unit> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE, "UPDATE_LESSON_PLAN")?.let { return it }
    val existing = toolsDao.getLessonPlanById(schoolId, planId) ?: return LocalRepositoryResult.NotFound("خطة الدرس غير موجودة.")
    toolsDao.updateLessonPlan(existing.copy(status = status.name, updatedAtEpochMs = nowEpochMsProvider()))
    audit(schoolId, actorProfileId, actorRole, "UPDATE_LESSON_PLAN", true, "تحديث حالة خطة الدرس «${existing.title}» إلى ${status.labelAr}.")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun deleteLessonPlan(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    planId: String,
  ): LocalRepositoryResult<Unit> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.DELETE, "DELETE_LESSON_PLAN")?.let { return it }
    val existing = toolsDao.getLessonPlanById(schoolId, planId) ?: return LocalRepositoryResult.NotFound("خطة الدرس غير موجودة.")
    toolsDao.deleteLessonPlan(schoolId, planId)
    audit(schoolId, actorProfileId, actorRole, "DELETE_LESSON_PLAN", true, "حذف خطة الدرس «${existing.title}».")
    return LocalRepositoryResult.Success(Unit)
  }

  // ---------------- Question Bank ----------------
  suspend fun createQuestion(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    academicYearId: String,
    gradeLevelId: String,
    subjectId: String,
    questionText: String,
    questionType: QuestionType,
    difficulty: QuestionDifficulty,
    optionsText: String,
    correctAnswer: String,
    marks: Double,
  ): LocalRepositoryResult<String> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "CREATE_QUESTION")?.let { return it }
    if (questionText.trim().length < 5) return LocalRepositoryResult.ValidationError("يرجى إدخال نص سؤال واضح (5 أحرف على الأقل).")
    if (!marks.isFinite() || marks <= 0.0 || marks > 100.0) return LocalRepositoryResult.ValidationError("درجة السؤال يجب أن تكون أكبر من الصفر وحتى 100.")
    if (correctAnswer.trim().isEmpty()) return LocalRepositoryResult.ValidationError("يرجى إدخال الإجابة النموذجية.")
    schoolDao.getAcademicYearById(schoolId, academicYearId) ?: return LocalRepositoryResult.ValidationError("العام الدراسي غير موجود.")
    structureDao.getGradeLevelById(schoolId, gradeLevelId) ?: return LocalRepositoryResult.ValidationError("الصف غير موجود.")
    structureDao.getSubjectById(schoolId, subjectId) ?: return LocalRepositoryResult.ValidationError("المادة غير موجودة.")

    val now = nowEpochMsProvider()
    val id = "qb_${UUID.randomUUID().toString().take(10)}"
    toolsDao.insertQuestion(
      LocalBankQuestionEntity(
        id, schoolId, academicYearId, gradeLevelId, subjectId,
        questionText.trim(), questionType.name, difficulty.name,
        optionsText.trim(), correctAnswer.trim(), marks,
        false, false, actorProfileId, actorRole.name, now, now,
      ),
    )
    audit(schoolId, actorProfileId, actorRole, "CREATE_QUESTION", true, "إضافة سؤال جديد إلى بنك الأسئلة (${questionType.labelAr}).")
    return LocalRepositoryResult.Success(id)
  }

  suspend fun deleteQuestion(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    questionId: String,
  ): LocalRepositoryResult<Unit> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.DELETE, "DELETE_QUESTION")?.let { return it }
    toolsDao.getQuestionById(schoolId, questionId) ?: return LocalRepositoryResult.NotFound("السؤال غير موجود.")
    toolsDao.deleteQuestion(schoolId, questionId)
    audit(schoolId, actorProfileId, actorRole, "DELETE_QUESTION", true, "حذف سؤال من بنك الأسئلة.")
    return LocalRepositoryResult.Success(Unit)
  }

  // ---------------- Classroom Assessment Notes ----------------
  suspend fun createClassroomNote(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    sectionId: String,
    subjectId: String,
    studentId: String,
    noteDateIso: String,
    category: AssessmentNoteCategory,
    rating: Int,
    observation: String,
    recommendedAction: String,
  ): LocalRepositoryResult<String> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "CREATE_CLASSROOM_NOTE")?.let { return it }
    if (!LocalDateValidator.isValidIsoDate(noteDateIso.trim())) return LocalRepositoryResult.ValidationError("تاريخ الملاحظة غير صالح (YYYY-MM-DD).")
    if (rating !in 1..5) return LocalRepositoryResult.ValidationError("التقييم الصفي يجب أن يكون بين 1 و5.")
    if (observation.trim().length < 3) return LocalRepositoryResult.ValidationError("يرجى كتابة نص الملاحظة الصفية.")
    val sec = structureDao.getSectionById(schoolId, sectionId) ?: return LocalRepositoryResult.ValidationError("الشعبة غير موجودة.")
    structureDao.getSubjectById(schoolId, subjectId) ?: return LocalRepositoryResult.ValidationError("المادة غير موجودة.")
    val student = studentDao.getStudentById(schoolId, studentId) ?: return LocalRepositoryResult.ValidationError("الطالب غير موجود.")
    if (student.sectionId != sec.id || student.gradeLevelId != sec.gradeLevelId) {
      return LocalRepositoryResult.ValidationError("الطالب المحدد غير مسجل في هذه الشعبة أو الصف.")
    }

    val now = nowEpochMsProvider()
    val id = "cn_${UUID.randomUUID().toString().take(10)}"
    toolsDao.insertClassroomNote(
      LocalClassroomNoteEntity(
        id, schoolId, sec.academicYearId, sec.gradeLevelId, sec.id, subjectId, studentId,
        noteDateIso.trim(), category.name, rating, observation.trim(), recommendedAction.trim(),
        false, false, actorProfileId, actorRole.name, now, now,
      ),
    )
    audit(schoolId, actorProfileId, actorRole, "CREATE_CLASSROOM_NOTE", true, "إضافة ملاحظة تقييم صفي للطالب ${student.fullName} (${category.labelAr}).")
    return LocalRepositoryResult.Success(id)
  }

  suspend fun deleteClassroomNote(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    noteId: String,
  ): LocalRepositoryResult<Unit> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.DELETE, "DELETE_CLASSROOM_NOTE")?.let { return it }
    toolsDao.getClassroomNoteById(schoolId, noteId) ?: return LocalRepositoryResult.NotFound("الملاحظة الصفية غير موجودة.")
    toolsDao.deleteClassroomNote(schoolId, noteId)
    audit(schoolId, actorProfileId, actorRole, "DELETE_CLASSROOM_NOTE", true, "حذف ملاحظة تقييم صفي.")
    return LocalRepositoryResult.Success(Unit)
  }

  private suspend fun checkAccess(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
    auditAction: String,
  ): LocalRepositoryResult.Denied? {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.EDUCATIONAL_TOOLS, action)
    if (decision is LocalAccessDecision.Denied) {
      audit(schoolId, actorProfileId, actorRole, auditAction, false, decision.reasonAr)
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
        id = "audit_${UUID.randomUUID().toString().take(12)}",
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole.name,
        module = SchoolModule.EDUCATIONAL_TOOLS.name,
        action = action,
        allowed = allowed,
        summaryAr = summaryAr,
        createdAtEpochMs = nowEpochMsProvider(),
      ),
    )
  }

  private data class RefMaps(
    val years: Map<String, com.iraqischool.platform.local.data.db.LocalAcademicYearEntity>,
    val grades: Map<String, com.iraqischool.platform.local.data.db.LocalGradeLevelEntity>,
    val sections: Map<String, com.iraqischool.platform.local.data.db.LocalSectionEntity>,
    val subjects: Map<String, com.iraqischool.platform.local.data.db.LocalSubjectEntity>,
    val students: Map<String, com.iraqischool.platform.local.data.db.LocalStudentEntity>,
  )
}
