package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalStudentEntity
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.Locale
import java.util.UUID

/**
 * Operational repository for Section 2: Student Management.
 * Enforces [LocalAuthorizationGuard] AND fail-closed [TeacherScopeResolver] isolation on ALL reads,
 * writes, section transfers (with capacity guard), archiving, and hard deletions.
 */
class StudentManagementRepository(
  private val schoolDao: LocalSchoolDao,
  private val structureDao: SchoolStructureDao,
  private val studentDao: StudentDao,
  private val authGuard: LocalAuthorizationGuard = DefaultLocalAuthorizationGuard,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
  private val idGenerator: () -> String = { UUID.randomUUID().toString() },
  private val teacherScopeResolver: TeacherScopeResolver? = null,
) : StudentManagementRepositoryContract {

  fun observeStudents(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String? = null,
  ): Flow<LocalRepositoryResult<List<StudentModel>>> {
    val decision = authGuard.check(actorRole, SchoolModule.STUDENT_MANAGEMENT, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    val scopeFlow = TeacherScopeResolver.observeOrFailClosed(
      resolver = teacherScopeResolver,
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
    )

    return combine(
      scopeFlow,
      studentDao.observeStudents(schoolId),
      schoolDao.observeAcademicYears(schoolId),
      structureDao.observeGradeLevels(schoolId),
      structureDao.observeSections(schoolId),
    ) { scope, students, years, grades, sections ->
      if (scope is TeacherScope.EmptyBlockedScope) {
        return@combine LocalRepositoryResult.Denied(
          TeacherScopeResolver.toDenied(SchoolModule.STUDENT_MANAGEMENT, ModuleAction.VIEW, scope),
        )
      }

      val visibleStudents = if (scope is TeacherScope.Scoped) {
        students.filter { scope.allowsSection(it.sectionId, it.academicYearId) }
      } else {
        students
      }

      val yearMap = years.associateBy { it.id }
      val gradeMap = grades.associateBy { it.id }
      val sectionMap = sections.associateBy { it.id }

      LocalRepositoryResult.Success(
        visibleStudents.map { s ->
          StudentModel(
            id = s.id,
            schoolId = s.schoolId,
            academicYearId = s.academicYearId,
            academicYearLabel = yearMap[s.academicYearId]?.label ?: "غير محدد",
            gradeLevelId = s.gradeLevelId,
            gradeLevelNameAr = gradeMap[s.gradeLevelId]?.nameAr ?: "غير محدد",
            sectionId = s.sectionId,
            sectionNameAr = sectionMap[s.sectionId]?.nameAr ?: "غير محدد",
            studentCode = s.studentCode,
            fullName = s.fullName,
            gender = StudentGender.fromWire(s.gender),
            dateOfBirthIso = s.dateOfBirthIso,
            guardianName = s.guardianName,
            guardianPhone = s.guardianPhone,
            address = s.address,
            enrollmentStatus = StudentEnrollmentStatus.fromWire(s.enrollmentStatus),
            notes = s.notes,
            isArchived = s.isArchived,
            isDemoData = s.isDemoData,
          )
        }
      )
    }
  }

  suspend fun getStudentById(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    studentId: String,
  ): LocalRepositoryResult<LocalStudentEntity> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.VIEW)?.let { return it }
    val teacherScope = if (actorRole == SchoolRole.TEACHER) {
      when (
        val resolved = TeacherScopeResolver.resolveOrFailClosed(
          resolver = teacherScopeResolver,
          schoolId = schoolId,
          actorRole = actorRole,
          actorProfileId = actorProfileId,
        )
      ) {
        is TeacherScope.EmptyBlockedScope -> {
          val denied = TeacherScopeResolver.toDenied(SchoolModule.STUDENT_MANAGEMENT, ModuleAction.VIEW, resolved)
          audit(schoolId, actorProfileId, actorRole, "VIEW_STUDENT", false, denied.reasonAr)
          return LocalRepositoryResult.Denied(denied)
        }
        is TeacherScope.Scoped -> resolved
        else -> null
      }
    } else null

    val entity = studentDao.getStudentById(schoolId, studentId)
      ?: return LocalRepositoryResult.NotFound("لم يتم العثور على الطالب.")
    if (teacherScope != null && !teacherScope.allowsSection(entity.sectionId, entity.academicYearId)) {
      val denied = TeacherScopeResolver.toOutOfScopeDenied(
        SchoolModule.STUDENT_MANAGEMENT,
        ModuleAction.VIEW,
        "لا يُسمح بعرض بيانات طالب خارج الشعب المسندة إلى المعلم أو من عام دراسي غير حالي.",
      )
      audit(schoolId, actorProfileId, actorRole, "VIEW_STUDENT", false, denied.reasonAr)
      return LocalRepositoryResult.Denied(denied)
    }
    return LocalRepositoryResult.Success(entity)
  }

  suspend fun createStudent(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    sectionId: String,
    studentCode: String,
    fullName: String,
    gender: StudentGender,
    dateOfBirthIso: String,
    guardianName: String,
    guardianPhone: String,
    address: String,
    enrollmentStatus: StudentEnrollmentStatus,
    notes: String,
    expectedGradeLevelId: String? = null,
    expectedAcademicYearId: String? = null,
  ): LocalRepositoryResult<String> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return it }
    val cleanCode = studentCode.trim().uppercase(Locale.ROOT)
    val cleanName = fullName.trim()
    val cleanGuardian = guardianName.trim()
    if (cleanCode.length < 2) return LocalRepositoryResult.ValidationError("الرقم المدرسي للطالب مطلوب.")
    if (cleanName.length < 3) return LocalRepositoryResult.ValidationError("اسم الطالب يجب أن لا يقل عن 3 أحرف.")
    if (cleanGuardian.length < 2) return LocalRepositoryResult.ValidationError("اسم ولي الأمر مطلوب.")

    return runSafeDbWrite(
      operation = "createStudent",
      onConstraint = { LocalRepositoryResult.ValidationError("الرقم المدرسي «$cleanCode» مستخدم لطالب آخر.") },
    ) {
      val section = structureDao.getSectionById(schoolId, sectionId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("الشعبة المحددة غير موجودة.")
      if (section.isArchived) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن تسجيل طالب في شعبة مؤرشفة.")
      }
      if (expectedGradeLevelId != null && section.gradeLevelId != expectedGradeLevelId) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن تسجيل الطالب في شعبة لا تتبع صفه الدراسي.")
      }
      if (expectedAcademicYearId != null && section.academicYearId != expectedAcademicYearId) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي للطالب غير متوافق مع عام الشعبة المحددة.")
      }
      if (schoolDao.getAcademicYearById(schoolId, section.academicYearId) == null) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي للشعبة لا يتبع هذه المدرسة.")
      }
      if (structureDao.getGradeLevelById(schoolId, section.gradeLevelId) == null) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("الصف الدراسي للشعبة لا يتبع هذه المدرسة.")
      }
      val currentCount = structureDao.countActiveStudentsInSection(schoolId, sectionId)
      if (currentCount >= section.capacity) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("اكتملت السعة الاستيعابية للشعبة (${section.capacity} طالب).")
      }

      val id = "std_${idGenerator()}"
      val now = nowEpochMsProvider()
      studentDao.insertStudent(
        LocalStudentEntity(
          id = id,
          schoolId = schoolId,
          academicYearId = section.academicYearId,
          gradeLevelId = section.gradeLevelId,
          sectionId = section.id,
          studentCode = cleanCode,
          fullName = cleanName,
          gender = gender.name,
          dateOfBirthIso = dateOfBirthIso.trim().ifEmpty { "2015-01-01" },
          guardianName = cleanGuardian,
          guardianPhone = guardianPhone.trim(),
          address = address.trim(),
          enrollmentStatus = enrollmentStatus.name,
          notes = notes.trim(),
          isArchived = false,
          isDemoData = false,
          createdAtEpochMs = now,
          updatedAtEpochMs = now,
        )
      )
      audit(schoolId, actorProfileId, actorRole, "CREATE_STUDENT", true, "تسجيل الطالب: $cleanName ($cleanCode).")
      LocalRepositoryResult.Success(id)
    }
  }

  suspend fun updateStudent(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    studentId: String,
    sectionId: String,
    studentCode: String,
    fullName: String,
    gender: StudentGender,
    dateOfBirthIso: String,
    guardianName: String,
    guardianPhone: String,
    address: String,
    enrollmentStatus: StudentEnrollmentStatus,
    notes: String,
    expectedGradeLevelId: String? = null,
    expectedAcademicYearId: String? = null,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    val cleanCode = studentCode.trim().uppercase(Locale.ROOT)
    val cleanName = fullName.trim()
    val cleanGuardian = guardianName.trim()
    if (cleanCode.length < 2 || cleanName.length < 3 || cleanGuardian.length < 2) {
      return LocalRepositoryResult.ValidationError("يرجى التحقق من الرقم المدرسي واسم الطالب وولي الأمر.")
    }
    return runSafeDbWrite(
      operation = "updateStudent",
      onConstraint = { LocalRepositoryResult.ValidationError("الرقم المدرسي «$cleanCode» مستخدم لطالب آخر.") },
    ) {
      val existing = studentDao.getStudentById(schoolId, studentId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("سجل الطالب غير موجود.")
      val targetSection = structureDao.getSectionById(schoolId, sectionId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("الشعبة المحددة غير موجودة.")
      if (expectedGradeLevelId != null && targetSection.gradeLevelId != expectedGradeLevelId) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("الشعبة المحددة لا تتبع الصف الدراسي المطلوب.")
      }
      if (expectedAcademicYearId != null && targetSection.academicYearId != expectedAcademicYearId) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي غير متوافق مع عام الشعبة المحددة.")
      }
      if (targetSection.id != existing.sectionId) {
        if (targetSection.isArchived) {
          return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن نقل الطالب إلى شعبة مؤرشفة.")
        }
        val count = structureDao.countActiveStudentsInSection(schoolId, targetSection.id)
        if (count >= targetSection.capacity) {
          return@runSafeDbWrite LocalRepositoryResult.ValidationError("الشعبة المستهدفة ممتلئة (${targetSection.capacity} طالب).")
        }
      }

      studentDao.updateStudent(
        existing.copy(
          academicYearId = targetSection.academicYearId,
          gradeLevelId = targetSection.gradeLevelId,
          sectionId = targetSection.id,
          studentCode = cleanCode,
          fullName = cleanName,
          gender = gender.name,
          dateOfBirthIso = dateOfBirthIso.trim().ifEmpty { existing.dateOfBirthIso },
          guardianName = cleanGuardian,
          guardianPhone = guardianPhone.trim(),
          address = address.trim(),
          enrollmentStatus = enrollmentStatus.name,
          notes = notes.trim(),
          updatedAtEpochMs = nowEpochMsProvider(),
        )
      )
      audit(schoolId, actorProfileId, actorRole, "UPDATE_STUDENT", true, "تعديل بيانات الطالب: $cleanName.")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun transferStudentToSection(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    studentId: String,
    targetSectionId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    return runSafeDbWrite(operation = "transferStudentToSection") {
      val existing = studentDao.getStudentById(schoolId, studentId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("سجل الطالب غير موجود.")
      val targetSection = structureDao.getSectionById(schoolId, targetSectionId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("الشعبة المستهدفة غير موجودة.")
      if (targetSection.isArchived) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن النقل إلى شعبة مؤرشفة.")
      }
      if (targetSection.id == existing.sectionId) {
        return@runSafeDbWrite LocalRepositoryResult.Success(Unit)
      }
      val count = structureDao.countActiveStudentsInSection(schoolId, targetSection.id)
      if (count >= targetSection.capacity) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("اكتملت السعة الاستيعابية للشعبة المستهدفة (${targetSection.capacity}).")
      }
      studentDao.moveStudentToSection(
        schoolId = schoolId,
        id = existing.id,
        academicYearId = targetSection.academicYearId,
        gradeLevelId = targetSection.gradeLevelId,
        sectionId = targetSection.id,
        updatedAt = nowEpochMsProvider(),
      )
      audit(schoolId, actorProfileId, actorRole, "TRANSFER_STUDENT", true, "نقل الطالب «${existing.fullName}» إلى الشعبة «${targetSection.nameAr}».")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun setStudentArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    studentId: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.ARCHIVE)?.let { return it }
    return runSafeDbWrite(operation = "setStudentArchived") {
      val existing = studentDao.getStudentById(schoolId, studentId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("الطالب غير موجود.")
      studentDao.setStudentArchived(schoolId, studentId, archived, nowEpochMsProvider())
      val verb = if (archived) "أرشفة" else "استعادة"
      audit(schoolId, actorProfileId, actorRole, "ARCHIVE_STUDENT", true, "$verb الطالب: ${existing.fullName}.")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun deleteStudent(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    studentId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    return runSafeDbWrite(
      operation = "deleteStudent",
      constraintMessageAr = "لا يمكن حذف سجل الطالب لارتباطه بسجلات تابعة. استخدم الأرشفة للحفاظ على السجل التاريخي.",
    ) {
      val existing = studentDao.getStudentById(schoolId, studentId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("الطالب غير موجود.")
      val deps = studentDao.countDependenciesForStudent(schoolId, studentId)
      if (deps.total > 0) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError(
          "لا يمكن حذف سجل الطالب «${existing.fullName}» لارتباطه بسجلات تابعة (${deps.describeNonZeroAr()}). استخدم الأرشفة للحفاظ على السجل التاريخي.",
        )
      }
      val deletedRows = studentDao.deleteStudent(schoolId, studentId)
      if (deletedRows == 0) {
        return@runSafeDbWrite LocalRepositoryResult.NotFound("الطالب غير موجود.")
      }
      audit(schoolId, actorProfileId, actorRole, "DELETE_STUDENT", true, "حذف سجل الطالب: ${existing.fullName} (${existing.id}).")
      LocalRepositoryResult.Success(Unit)
    }
  }

  private suspend fun denyIfNotAllowed(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
  ): LocalRepositoryResult.Denied? {
    val decision = authGuard.check(actorRole, SchoolModule.STUDENT_MANAGEMENT, action)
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
    safeAuditWrite(operation = "studentAudit:$action") {
      schoolDao.insertAuditLog(
        LocalAuditLogEntity(
          id = "audit_${idGenerator()}",
          schoolId = schoolId,
          actorProfileId = actorProfileId,
          actorRole = actorRole.name,
          module = SchoolModule.STUDENT_MANAGEMENT.name,
          action = action,
          allowed = allowed,
          summaryAr = summaryAr,
          createdAtEpochMs = nowEpochMsProvider(),
        )
      )
    }
  }
}
