package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalTeacherAssignmentEntity
import com.iraqischool.platform.local.data.db.LocalTeacherEntity
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.TeacherDao
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.TeacherAssignmentModel
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.TeacherModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.Locale
import java.util.UUID

/**
 * Operational repository for Section 3: Teacher Management & Teaching Assignments.
 * Enforces [LocalAuthorizationGuard] on ALL reads, writes, archiving, deleting, and assignments.
 */
class TeacherManagementRepository(
  private val schoolDao: LocalSchoolDao,
  private val structureDao: SchoolStructureDao,
  private val teacherDao: TeacherDao,
  private val authGuard: LocalAuthorizationGuard = DefaultLocalAuthorizationGuard,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
  private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : TeacherManagementRepositoryContract {

  fun observeTeachers(
    schoolId: String,
    actorRole: SchoolRole,
  ): Flow<LocalRepositoryResult<List<TeacherModel>>> {
    val decision = authGuard.check(actorRole, SchoolModule.TEACHER_MANAGEMENT, ModuleAction.VIEW)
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
      teacherDao.observeTeachers(schoolId),
      teacherDao.observeAssignments(schoolId),
      lookupsFlow,
    ) { teachers, assignments, lookups ->
      val yearMap = lookups.years.associateBy { it.id }
      val gradeMap = lookups.grades.associateBy { it.id }
      val sectionMap = lookups.sections.associateBy { it.id }
      val subjectMap = lookups.subjects.associateBy { it.id }
      val teacherNameMap = teachers.associate { it.id to it.fullName }

      val assignmentsByTeacher = assignments.groupBy { it.teacherId }.mapValues { (_, list) ->
        list.map { asg ->
          val section = sectionMap[asg.sectionId]
          val gradeName = section?.let { gradeMap[it.gradeLevelId]?.nameAr } ?: "غير محدد"
          val sectionLabel = section?.let { "$gradeName — شعبة ${it.nameAr}" } ?: "شعبة غير محددة"
          TeacherAssignmentModel(
            id = asg.id,
            schoolId = asg.schoolId,
            academicYearId = asg.academicYearId,
            academicYearLabel = yearMap[asg.academicYearId]?.label ?: "غير محدد",
            teacherId = asg.teacherId,
            teacherName = teacherNameMap[asg.teacherId] ?: "",
            sectionId = asg.sectionId,
            sectionDisplayLabel = sectionLabel,
            subjectId = asg.subjectId,
            subjectNameAr = subjectMap[asg.subjectId]?.nameAr ?: "غير محدد",
            weeklyPeriods = asg.weeklyPeriods,
          )
        }
      }

      LocalRepositoryResult.Success(
        teachers.map { t ->
          TeacherModel(
            id = t.id,
            schoolId = t.schoolId,
            employeeCode = t.employeeCode,
            fullName = t.fullName,
            specialization = t.specialization,
            phone = t.phone,
            email = t.email,
            hireDateIso = t.hireDateIso,
            employmentStatus = TeacherEmploymentStatus.fromWire(t.employmentStatus),
            isArchived = t.isArchived,
            isDemoData = t.isDemoData,
            assignments = assignmentsByTeacher[t.id].orEmpty(),
          )
        }
      )
    }
  }

  suspend fun getTeacherById(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    teacherId: String,
  ): LocalRepositoryResult<LocalTeacherEntity> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.VIEW)?.let { return it }
    val teacher = teacherDao.getTeacherById(schoolId, teacherId)
      ?: return LocalRepositoryResult.NotFound("لم يتم العثور على المعلم.")
    return LocalRepositoryResult.Success(teacher)
  }

  suspend fun createTeacher(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    employeeCode: String,
    fullName: String,
    specialization: String,
    phone: String,
    email: String,
    hireDateIso: String,
    status: TeacherEmploymentStatus,
  ): LocalRepositoryResult<String> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return it }
    val cleanCode = employeeCode.trim().uppercase(Locale.ROOT)
    val cleanName = fullName.trim()
    val cleanSpec = specialization.trim()
    if (cleanCode.length < 2) return LocalRepositoryResult.ValidationError("الرمز الوظيفي مطلوب.")
    if (cleanName.length < 3) return LocalRepositoryResult.ValidationError("اسم المعلم يجب أن يتكون من 3 أحرف على الأقل.")
    if (cleanSpec.length < 2) return LocalRepositoryResult.ValidationError("الاختصاص مطلوب.")

    val id = "tchr_${idGenerator()}"
    val now = nowEpochMsProvider()
    return runSafeDbWrite(
      operation = "createTeacher",
      onConstraint = { LocalRepositoryResult.ValidationError("الرمز الوظيفي «$cleanCode» مستخدم مسبقاً.") },
    ) {
      teacherDao.insertTeacher(
        LocalTeacherEntity(
          id = id,
          schoolId = schoolId,
          employeeCode = cleanCode,
          fullName = cleanName,
          specialization = cleanSpec,
          phone = phone.trim(),
          email = email.trim(),
          hireDateIso = hireDateIso.trim().ifEmpty { "2025-09-21" },
          employmentStatus = status.name,
          isArchived = false,
          isDemoData = false,
          createdAtEpochMs = now,
          updatedAtEpochMs = now,
        )
      )
      audit(schoolId, actorProfileId, actorRole, "CREATE_TEACHER", true, "إضافة معلم: $cleanName ($cleanCode).")
      LocalRepositoryResult.Success(id)
    }
  }

  suspend fun updateTeacher(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    teacherId: String,
    employeeCode: String,
    fullName: String,
    specialization: String,
    phone: String,
    email: String,
    hireDateIso: String,
    status: TeacherEmploymentStatus,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    val cleanCode = employeeCode.trim().uppercase(Locale.ROOT)
    val cleanName = fullName.trim()
    val cleanSpec = specialization.trim()
    if (cleanCode.length < 2 || cleanName.length < 3 || cleanSpec.length < 2) {
      return LocalRepositoryResult.ValidationError("يرجى التحقق من الرمز الوظيفي والاسم والاختصاص.")
    }
    return runSafeDbWrite(
      operation = "updateTeacher",
      onConstraint = { LocalRepositoryResult.ValidationError("الرمز الوظيفي «$cleanCode» مستخدم لمعلم آخر.") },
    ) {
      val existing = teacherDao.getTeacherById(schoolId, teacherId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المعلم غير موجود.")
      teacherDao.updateTeacher(
        existing.copy(
          employeeCode = cleanCode,
          fullName = cleanName,
          specialization = cleanSpec,
          phone = phone.trim(),
          email = email.trim(),
          hireDateIso = hireDateIso.trim().ifEmpty { existing.hireDateIso },
          employmentStatus = status.name,
          updatedAtEpochMs = nowEpochMsProvider(),
        )
      )
      audit(schoolId, actorProfileId, actorRole, "UPDATE_TEACHER", true, "تعديل بيانات المعلم: $cleanName.")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun setTeacherArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    teacherId: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.ARCHIVE)?.let { return it }
    return runSafeDbWrite(operation = "setTeacherArchived") {
      val existing = teacherDao.getTeacherById(schoolId, teacherId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المعلم غير موجود.")
      teacherDao.setTeacherArchived(schoolId, teacherId, archived, nowEpochMsProvider())
      val verb = if (archived) "أرشفة" else "استعادة"
      audit(schoolId, actorProfileId, actorRole, "ARCHIVE_TEACHER", true, "$verb المعلم: ${existing.fullName}.")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun deleteTeacher(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    teacherId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    return runSafeDbWrite(
      operation = "deleteTeacher",
      constraintMessageAr = "لا يمكن حذف المعلم لارتباطه بسجلات تابعة. قم بإلغاء الإسنادات أو أرشفة السجل.",
    ) {
      val existing = teacherDao.getTeacherById(schoolId, teacherId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المعلم غير موجود.")
      val asgCount = teacherDao.countAssignmentsForTeacher(schoolId, teacherId)
      if (asgCount > 0) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن حذف المعلم «${existing.fullName}» لوجود $asgCount إسناد تدريس مرتبط به. قم بإلغاء الإسنادات أو أرشفة السجل.")
      }
      val deletedRows = teacherDao.deleteTeacher(schoolId, teacherId)
      if (deletedRows == 0) {
        return@runSafeDbWrite LocalRepositoryResult.NotFound("المعلم غير موجود.")
      }
      audit(schoolId, actorProfileId, actorRole, "DELETE_TEACHER", true, "حذف المعلم: ${existing.fullName}.")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun assignTeacherToSectionSubject(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    academicYearId: String,
    teacherId: String,
    sectionId: String,
    subjectId: String,
    weeklyPeriods: Int,
  ): LocalRepositoryResult<String> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    if (weeklyPeriods !in 1..30) {
      return LocalRepositoryResult.ValidationError("عدد الحصص الأسبوعية يجب أن يكون بين 1 و 30.")
    }
    return runSafeDbWrite(
      operation = "assignTeacherToSectionSubject",
      onConstraint = {
        LocalRepositoryResult.ValidationError(
          "يوجد معلم مسؤول مسند مسبقاً لهذه المادة والشعبة في هذا العام الدراسي.",
        )
      },
    ) {
      val year = schoolDao.getAcademicYearById(schoolId, academicYearId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي المحدد لا ينتمي إلى هذه المدرسة.")
      val teacher = teacherDao.getTeacherById(schoolId, teacherId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("المعلم المحدد غير موجود أو يتبع مدرسة أخرى.")
      if (teacher.isArchived) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن إسناد شعبة إلى معلم مؤرشف.")
      }
      val section = structureDao.getSectionById(schoolId, sectionId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("الشعبة المحددة غير موجودة أو تتبع مدرسة أخرى.")
      if (section.academicYearId != year.id) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("الشعبة لا تتبع للعام الدراسي المحدد.")
      }
      val subject = structureDao.getSubjectById(schoolId, subjectId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("المادة الدراسية غير موجودة أو تتبع مدرسة أخرى.")

      val id = "asg_${idGenerator()}"
      teacherDao.insertAssignment(
        LocalTeacherAssignmentEntity(
          id = id,
          schoolId = schoolId,
          academicYearId = academicYearId,
          teacherId = teacherId,
          sectionId = sectionId,
          subjectId = subjectId,
          weeklyPeriods = weeklyPeriods,
          createdAtEpochMs = nowEpochMsProvider(),
        )
      )
      audit(
        schoolId,
        actorProfileId,
        actorRole,
        "ASSIGN_TEACHER",
        true,
        "إسناد «${subject.nameAr}» للشعبة «${section.nameAr}» إلى ${teacher.fullName}.",
      )
      LocalRepositoryResult.Success(id)
    }
  }

  suspend fun removeAssignment(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    assignmentId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    return runSafeDbWrite(operation = "removeAssignment") {
      val existing = teacherDao.getAssignmentById(schoolId, assignmentId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("الإسناد غير موجود.")
      val teacherName = teacherDao.getTeacherById(schoolId, existing.teacherId)?.fullName ?: existing.teacherId
      val subjectName = structureDao.getSubjectById(schoolId, existing.subjectId)?.nameAr ?: existing.subjectId
      val sectionName = structureDao.getSectionById(schoolId, existing.sectionId)?.nameAr ?: existing.sectionId
      val deletedRows = teacherDao.deleteAssignment(schoolId, assignmentId)
      if (deletedRows == 0) {
        return@runSafeDbWrite LocalRepositoryResult.NotFound("الإسناد غير موجود.")
      }
      audit(
        schoolId,
        actorProfileId,
        actorRole,
        "REMOVE_ASSIGNMENT",
        true,
        "إلغاء إسناد «$subjectName» للشعبة «$sectionName» من المعلم $teacherName.",
      )
      LocalRepositoryResult.Success(Unit)
    }
  }

  private suspend fun denyIfNotAllowed(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
  ): LocalRepositoryResult.Denied? {
    val decision = authGuard.check(actorRole, SchoolModule.TEACHER_MANAGEMENT, action)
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
    safeAuditWrite(operation = "teacherAudit:$action") {
      schoolDao.insertAuditLog(
        LocalAuditLogEntity(
          id = "audit_${idGenerator()}",
          schoolId = schoolId,
          actorProfileId = actorProfileId,
          actorRole = actorRole.name,
          module = SchoolModule.TEACHER_MANAGEMENT.name,
          action = action,
          allowed = allowed,
          summaryAr = summaryAr,
          createdAtEpochMs = nowEpochMsProvider(),
        )
      )
    }
  }

  private data class LookupBundle(
    val years: List<com.iraqischool.platform.local.data.db.LocalAcademicYearEntity>,
    val grades: List<com.iraqischool.platform.local.data.db.LocalGradeLevelEntity>,
    val sections: List<com.iraqischool.platform.local.data.db.LocalSectionEntity>,
    val subjects: List<com.iraqischool.platform.local.data.db.LocalSubjectEntity>,
  )
}
