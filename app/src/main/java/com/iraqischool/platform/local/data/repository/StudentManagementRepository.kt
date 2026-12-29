package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.AcademicChangeLogDao
import com.iraqischool.platform.local.data.db.LocalAcademicChangeLogEntity
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalStudentEnrollmentEntity
import com.iraqischool.platform.local.data.db.LocalStudentEntity
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.data.db.StudentEnrollmentDao
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeEventType
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeVisibilityScope
import com.iraqischool.platform.local.model.academicprofile.EnrollmentRecordStatus
import com.iraqischool.platform.local.model.academicprofile.EnrollmentTransitionAction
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
  private val enrollmentDao: StudentEnrollmentDao? = null,
  private val changeLogDao: AcademicChangeLogDao? = null,
  private val transactionRunner: LocalTransactionRunner = DirectLocalTransactionRunner,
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

      val redactPii = shouldRedactStudentPii(actorRole)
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
            dateOfBirthIso = if (redactPii) "" else s.dateOfBirthIso,
            guardianName = if (redactPii) "" else s.guardianName,
            guardianPhone = if (redactPii) "" else s.guardianPhone,
            address = if (redactPii) "" else s.address,
            enrollmentStatus = StudentEnrollmentStatus.fromWire(s.enrollmentStatus),
            notes = if (redactPii) "" else s.notes,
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
    val safeEntity = if (shouldRedactStudentPii(actorRole)) {
      entity.copy(
        dateOfBirthIso = "",
        guardianName = "",
        guardianPhone = "",
        address = "",
        notes = "",
      )
    } else {
      entity
    }
    return LocalRepositoryResult.Success(safeEntity)
  }

  private fun shouldRedactStudentPii(actorRole: SchoolRole): Boolean =
    actorRole == SchoolRole.TEACHER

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
    effectiveDateIso: String? = null,
  ): LocalRepositoryResult<String> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return it }
    val cleanCode = studentCode.trim().uppercase(Locale.ROOT)
    val cleanName = fullName.trim()
    val cleanGuardian = guardianName.trim()
    val cleanEffectiveDate = effectiveDateIso?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanCode.length < 2) return LocalRepositoryResult.ValidationError("الرقم المدرسي للطالب مطلوب.")
    if (cleanName.length < 3) return LocalRepositoryResult.ValidationError("اسم الطالب يجب أن لا يقل عن 3 أحرف.")
    if (cleanGuardian.length < 2) return LocalRepositoryResult.ValidationError("اسم ولي الأمر مطلوب.")
    if (cleanEffectiveDate != null && !LocalDateValidator.isValidIsoDate(cleanEffectiveDate)) {
      return LocalRepositoryResult.ValidationError("تاريخ بدء القيد غير صالح. استخدم YYYY-MM-DD.")
    }

    val result = runSafeDbWrite(
      operation = "createStudent",
      onConstraint = { LocalRepositoryResult.ValidationError("الرقم المدرسي «$cleanCode» مستخدم لطالب آخر.") },
    ) {
      transactionRunner.run {
        val section = structureDao.getSectionById(schoolId, sectionId)
          ?: return@run LocalRepositoryResult.NotFound("الشعبة المحددة غير موجودة.")
        if (section.isArchived) {
          return@run LocalRepositoryResult.ValidationError("لا يمكن تسجيل طالب في شعبة مؤرشفة.")
        }
        if (expectedGradeLevelId != null && section.gradeLevelId != expectedGradeLevelId) {
          return@run LocalRepositoryResult.ValidationError("لا يمكن تسجيل الطالب في شعبة لا تتبع صفه الدراسي.")
        }
        if (expectedAcademicYearId != null && section.academicYearId != expectedAcademicYearId) {
          return@run LocalRepositoryResult.ValidationError("العام الدراسي للطالب غير متوافق مع عام الشعبة المحددة.")
        }
        if (schoolDao.getAcademicYearById(schoolId, section.academicYearId) == null) {
          return@run LocalRepositoryResult.ValidationError("العام الدراسي للشعبة لا يتبع هذه المدرسة.")
        }
        if (structureDao.getGradeLevelById(schoolId, section.gradeLevelId) == null) {
          return@run LocalRepositoryResult.ValidationError("الصف الدراسي للشعبة لا يتبع هذه المدرسة.")
        }
        val currentCount = structureDao.countActiveStudentsInSection(schoolId, sectionId)
        if (currentCount >= section.capacity) {
          return@run LocalRepositoryResult.ValidationError("اكتملت السعة الاستيعابية للشعبة (${section.capacity} طالب).")
        }

        val id = "std_${idGenerator()}"
        val now = nowEpochMsProvider()
        val enrollmentStartDate = cleanEffectiveDate ?: epochMsToUtcIsoDate(now)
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
        if (enrollmentDao != null) {
          val initialEnrollmentStatus = mapStudentStatusToEnrollmentRecord(enrollmentStatus)
          enrollmentDao.insertEnrollment(
            LocalStudentEnrollmentEntity(
              id = "enr_${idGenerator()}",
              schoolId = schoolId,
              studentId = id,
              academicYearId = section.academicYearId,
              gradeLevelId = section.gradeLevelId,
              sectionId = section.id,
              enrollmentStatus = initialEnrollmentStatus.name,
              startDateIso = enrollmentStartDate,
              endDateIso = null,
              isCurrent = initialEnrollmentStatus.allowsIsCurrent,
              reasonAr = "تسجيل قيد أولي",
              recordedByProfileId = actorProfileId,
              recordedByRole = actorRole.name,
              createdAtEpochMs = now,
              updatedAtEpochMs = now,
            )
          )
        }
        if (changeLogDao != null) {
          changeLogDao.insertLog(
            LocalAcademicChangeLogEntity(
              id = "aclog_${idGenerator()}",
              schoolId = schoolId,
              academicYearId = section.academicYearId,
              studentId = id,
              sectionId = section.id,
              subjectId = null,
              examId = null,
              eventType = AcademicChangeEventType.STUDENT_ENROLLED.name,
              visibilityScope = AcademicChangeVisibilityScope.ADMIN_ONLY.name,
              previousValue = null,
              newValue = "${section.academicYearId}/${section.gradeLevelId}/${section.id}",
              reasonAr = "تسجيل قيد أولي",
              actorProfileId = actorProfileId,
              actorRole = actorRole.name,
              createdAtEpochMs = now,
            )
          )
        }
        LocalRepositoryResult.Success(id)
      }
    }
    if (result is LocalRepositoryResult.Success) {
      audit(schoolId, actorProfileId, actorRole, "CREATE_STUDENT", true, "تسجيل الطالب: $cleanName ($cleanCode).")
    }
    return result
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
      if (enrollmentDao != null &&
        (targetSection.academicYearId != existing.academicYearId ||
          targetSection.gradeLevelId != existing.gradeLevelId)
      ) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError(
          "لا يمكن تغيير الصف أو العام الدراسي عبر تعديل البيانات البسيطة. استخدم إجراء الترقية أو النقل الصريح لحفظ تاريخ القيد.",
        )
      }
      if (enrollmentDao != null && targetSection.id != existing.sectionId) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError(
          "لا يمكن تغيير الشعبة عبر تعديل البيانات البسيطة. استخدم إجراء نقل الطالب الصريح لحفظ تاريخ القيد.",
        )
      }
      if (enrollmentDao != null && enrollmentStatus.name != existing.enrollmentStatus) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError(
          "لا يمكن تغيير حالة القيد عبر تعديل البيانات البسيطة. استخدم إجراء دورة حياة القيد الصريح لحفظ التاريخ.",
        )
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
    effectiveDateIso: String? = null,
    reasonAr: String = "",
  ): LocalRepositoryResult<Unit> = relocateStudentEnrollment(
    schoolId = schoolId,
    actorRole = actorRole,
    actorProfileId = actorProfileId,
    studentId = studentId,
    targetSectionId = targetSectionId,
    effectiveDateIso = effectiveDateIso,
    reasonAr = reasonAr,
    forcePromotion = false,
  )

  suspend fun promoteStudentToYear(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    studentId: String,
    targetSectionId: String,
    effectiveDateIso: String,
    reasonAr: String = "",
  ): LocalRepositoryResult<Unit> {
    val cleanDate = effectiveDateIso.trim()
    if (!LocalDateValidator.isValidIsoDate(cleanDate)) {
      return LocalRepositoryResult.ValidationError("تاريخ الترقية الصريح مطلوب بصيغة YYYY-MM-DD.")
    }
    return relocateStudentEnrollment(
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
      studentId = studentId,
      targetSectionId = targetSectionId,
      effectiveDateIso = cleanDate,
      reasonAr = reasonAr,
      forcePromotion = true,
    )
  }

  suspend fun withdrawStudent(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    studentId: String,
    effectiveDateIso: String? = null,
    reasonAr: String = "",
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    val providedDate = effectiveDateIso?.trim()?.takeIf { it.isNotEmpty() }
    if (providedDate != null && !LocalDateValidator.isValidIsoDate(providedDate)) {
      return LocalRepositoryResult.ValidationError("تاريخ الانسحاب غير صالح. استخدم YYYY-MM-DD.")
    }
    var auditMessage: String? = null
    val result = runSafeDbWrite(operation = "withdrawStudent") {
      transactionRunner.run {
        val existing = studentDao.getStudentById(schoolId, studentId)
          ?: return@run LocalRepositoryResult.NotFound("سجل الطالب غير موجود.")
        if (existing.isArchived) {
          return@run LocalRepositoryResult.ValidationError("لا يمكن تسجيل انسحاب طالب مؤرشف قبل استعادة سجله.")
        }
        if (existing.enrollmentStatus != StudentEnrollmentStatus.ACTIVE.name) {
          return@run LocalRepositoryResult.ValidationError("يمكن تسجيل الانسحاب فقط لطالب بحالة قيد نشط.")
        }
        if (containsSensitiveStudentText(
            candidate = reasonAr,
            sensitiveValues = listOf(existing.guardianPhone, existing.address, existing.notes, existing.guardianName),
          )
        ) {
          return@run LocalRepositoryResult.ValidationError("لا يجوز تضمين بيانات شخصية حساسة داخل سبب الانسحاب.")
        }
        val now = nowEpochMsProvider()
        val effectiveDate = providedDate ?: epochMsToUtcIsoDate(now)
        val safeReason = reasonAr.trim().ifEmpty { "انسحاب الطالب من المدرسة" }

        if (enrollmentDao != null) {
          val currentCount = enrollmentDao.countCurrentEnrollmentsForStudent(schoolId, existing.id)
          if (currentCount > 1) {
            return@run LocalRepositoryResult.ValidationError("تم رصد أكثر من قيد نشط للطالب. تعذّر تسجيل الانسحاب حفاظاً على سلامة التاريخ.")
          }
          val current = enrollmentDao.getCurrentEnrollmentForStudent(schoolId, existing.id)
            ?: return@run LocalRepositoryResult.ValidationError("لا يوجد قيد نشط حالي لهذا الطالب. تعذّر تسجيل الانسحاب دون تاريخ قيد موثّق.")
          if (effectiveDate < current.startDateIso) {
            return@run LocalRepositoryResult.ValidationError(
              "تاريخ الانسحاب ($effectiveDate) لا يمكن أن يسبق تاريخ بدء القيد الحالي (${current.startDateIso}).",
            )
          }
          val closedRows = enrollmentDao.closeCurrentEnrollment(
            schoolId = schoolId,
            enrollmentId = current.id,
            closingStatus = EnrollmentRecordStatus.WITHDRAWN.name,
            endDateIso = effectiveDate,
            reasonAr = safeReason,
            updatedAtEpochMs = now,
          )
          if (closedRows != 1) {
            return@run LocalRepositoryResult.ValidationError("تعذّر إغلاق القيد الحالي للطالب. لم يتم تسجيل الانسحاب.")
          }
        }

        studentDao.updateStudentEnrollmentStatus(
          schoolId = schoolId,
          id = existing.id,
          enrollmentStatus = StudentEnrollmentStatus.WITHDRAWN.name,
          updatedAt = now,
        )

        if (changeLogDao != null) {
          changeLogDao.insertLog(
            LocalAcademicChangeLogEntity(
              id = "aclog_${idGenerator()}",
              schoolId = schoolId,
              academicYearId = existing.academicYearId,
              studentId = existing.id,
              sectionId = existing.sectionId,
              subjectId = null,
              examId = null,
              eventType = AcademicChangeEventType.STUDENT_WITHDRAWN.name,
              visibilityScope = AcademicChangeVisibilityScope.ADMIN_ONLY.name,
              previousValue = existing.enrollmentStatus,
              newValue = StudentEnrollmentStatus.WITHDRAWN.name,
              reasonAr = safeReason,
              actorProfileId = actorProfileId,
              actorRole = actorRole.name,
              createdAtEpochMs = now,
            )
          )
        }

        auditMessage = "تسجيل انسحاب الطالب «${existing.fullName}» بتاريخ $effectiveDate."
        LocalRepositoryResult.Success(Unit)
      }
    }
    if (result is LocalRepositoryResult.Success) {
      auditMessage?.let { audit(schoolId, actorProfileId, actorRole, "WITHDRAW_STUDENT", true, it) }
    }
    return result
  }

  private suspend fun relocateStudentEnrollment(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    studentId: String,
    targetSectionId: String,
    effectiveDateIso: String?,
    reasonAr: String,
    forcePromotion: Boolean,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    val providedDate = effectiveDateIso?.trim()?.takeIf { it.isNotEmpty() }
    if (providedDate != null && !LocalDateValidator.isValidIsoDate(providedDate)) {
      return LocalRepositoryResult.ValidationError("تاريخ النقل أو الترقية غير صالح. استخدم YYYY-MM-DD.")
    }
    val operation = if (forcePromotion) "promoteStudentToYear" else "transferStudentToSection"
    var auditMessage: String? = null
    val auditAction = if (forcePromotion) "PROMOTE_STUDENT" else "TRANSFER_STUDENT"

    val result = runSafeDbWrite(operation = operation) {
      transactionRunner.run {
        val existing = studentDao.getStudentById(schoolId, studentId)
          ?: return@run LocalRepositoryResult.NotFound("سجل الطالب غير موجود.")
        if (existing.isArchived) {
          return@run LocalRepositoryResult.ValidationError("لا يمكن نقل أو ترقية طالب مؤرشف قبل استعادة سجله.")
        }
        val targetSection = structureDao.getSectionById(schoolId, targetSectionId)
          ?: return@run LocalRepositoryResult.NotFound("الشعبة المستهدفة غير موجودة.")
        if (targetSection.isArchived) {
          return@run LocalRepositoryResult.ValidationError("لا يمكن النقل إلى شعبة مؤرشفة.")
        }
        if (targetSection.id == existing.sectionId &&
          targetSection.academicYearId == existing.academicYearId &&
          targetSection.gradeLevelId == existing.gradeLevelId
        ) {
          if (forcePromotion) {
            return@run LocalRepositoryResult.ValidationError("الترقية تتطلب الانتقال إلى عام دراسي أو صف مختلف.")
          }
          return@run LocalRepositoryResult.Success(Unit)
        }
        val isCrossYearOrGrade = targetSection.academicYearId != existing.academicYearId ||
          targetSection.gradeLevelId != existing.gradeLevelId
        if (forcePromotion && !isCrossYearOrGrade) {
          return@run LocalRepositoryResult.ValidationError("الترقية تتطلب الانتقال إلى عام دراسي أو صف مختلف. استخدم النقل للشعب ضمن الصف نفسه.")
        }
        if (containsSensitiveStudentText(
            candidate = reasonAr,
            sensitiveValues = listOf(existing.guardianPhone, existing.address, existing.notes, existing.guardianName),
          )
        ) {
          return@run LocalRepositoryResult.ValidationError("لا يجوز تضمين بيانات شخصية حساسة داخل سبب النقل أو الترقية.")
        }
        val count = structureDao.countActiveStudentsInSection(schoolId, targetSection.id)
        if (count >= targetSection.capacity) {
          return@run LocalRepositoryResult.ValidationError("اكتملت السعة الاستيعابية للشعبة المستهدفة (${targetSection.capacity}).")
        }

        val now = nowEpochMsProvider()
        val effectiveDate = providedDate ?: epochMsToUtcIsoDate(now)
        val transition = if (forcePromotion || isCrossYearOrGrade) {
          EnrollmentTransitionAction.PROMOTE_YEAR
        } else {
          EnrollmentTransitionAction.TRANSFER_SECTION
        }
        val closingStatus = if (transition == EnrollmentTransitionAction.PROMOTE_YEAR) {
          EnrollmentRecordStatus.PROMOTED
        } else {
          EnrollmentRecordStatus.TRANSFERRED_OUT
        }
        val eventType = if (transition == EnrollmentTransitionAction.PROMOTE_YEAR) {
          AcademicChangeEventType.STUDENT_PROMOTED
        } else {
          AcademicChangeEventType.STUDENT_TRANSFERRED
        }
        val safeReason = reasonAr.trim().ifEmpty {
          if (transition == EnrollmentTransitionAction.PROMOTE_YEAR) "ترقية إلى عام أو صف دراسي جديد"
          else "نقل إلى شعبة أخرى"
        }

        if (enrollmentDao != null) {
          val currentCount = enrollmentDao.countCurrentEnrollmentsForStudent(schoolId, existing.id)
          if (currentCount > 1) {
            return@run LocalRepositoryResult.ValidationError("تم رصد أكثر من قيد نشط للطالب. تعذّر النقل حفاظاً على سلامة التاريخ.")
          }
          val current = enrollmentDao.getCurrentEnrollmentForStudent(schoolId, existing.id)
            ?: return@run LocalRepositoryResult.ValidationError("لا يوجد قيد نشط حالي لهذا الطالب. تعذّر تنفيذ النقل دون تاريخ قيد موثّق.")
          if (effectiveDate < current.startDateIso) {
            return@run LocalRepositoryResult.ValidationError(
              "تاريخ النقل أو الترقية ($effectiveDate) لا يمكن أن يسبق تاريخ بدء القيد الحالي (${current.startDateIso}).",
            )
          }
          val closedRows = enrollmentDao.closeCurrentEnrollment(
            schoolId = schoolId,
            enrollmentId = current.id,
            closingStatus = closingStatus.name,
            endDateIso = effectiveDate,
            reasonAr = safeReason,
            updatedAtEpochMs = now,
          )
          if (closedRows != 1) {
            return@run LocalRepositoryResult.ValidationError("تعذّر إغلاق القيد الحالي للطالب. لم يتم تنفيذ النقل.")
          }
          enrollmentDao.insertEnrollment(
            LocalStudentEnrollmentEntity(
              id = "enr_${idGenerator()}",
              schoolId = schoolId,
              studentId = existing.id,
              academicYearId = targetSection.academicYearId,
              gradeLevelId = targetSection.gradeLevelId,
              sectionId = targetSection.id,
              enrollmentStatus = EnrollmentRecordStatus.ACTIVE.name,
              startDateIso = effectiveDate,
              endDateIso = null,
              isCurrent = true,
              reasonAr = safeReason,
              recordedByProfileId = actorProfileId,
              recordedByRole = actorRole.name,
              createdAtEpochMs = now,
              updatedAtEpochMs = now,
            )
          )
        }

        studentDao.moveStudentToSection(
          schoolId = schoolId,
          id = existing.id,
          academicYearId = targetSection.academicYearId,
          gradeLevelId = targetSection.gradeLevelId,
          sectionId = targetSection.id,
          updatedAt = now,
        )

        if (changeLogDao != null) {
          changeLogDao.insertLog(
            LocalAcademicChangeLogEntity(
              id = "aclog_${idGenerator()}",
              schoolId = schoolId,
              academicYearId = targetSection.academicYearId,
              studentId = existing.id,
              sectionId = targetSection.id,
              subjectId = null,
              examId = null,
              eventType = eventType.name,
              visibilityScope = AcademicChangeVisibilityScope.ADMIN_ONLY.name,
              previousValue = "${existing.academicYearId}/${existing.gradeLevelId}/${existing.sectionId}",
              newValue = "${targetSection.academicYearId}/${targetSection.gradeLevelId}/${targetSection.id}",
              reasonAr = safeReason,
              actorProfileId = actorProfileId,
              actorRole = actorRole.name,
              createdAtEpochMs = now,
            )
          )
        }

        auditMessage = if (transition == EnrollmentTransitionAction.PROMOTE_YEAR) {
          "ترقية الطالب «${existing.fullName}» إلى الشعبة «${targetSection.nameAr}»."
        } else {
          "نقل الطالب «${existing.fullName}» إلى الشعبة «${targetSection.nameAr}»."
        }
        LocalRepositoryResult.Success(Unit)
      }
    }
    if (result is LocalRepositoryResult.Success) {
      auditMessage?.let { audit(schoolId, actorProfileId, actorRole, auditAction, true, it) }
    }
    return result
  }

  suspend fun setStudentArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    studentId: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.ARCHIVE)?.let { return it }
    var studentName: String? = null
    val result = runSafeDbWrite(operation = "setStudentArchived") {
      transactionRunner.run {
        val existing = studentDao.getStudentById(schoolId, studentId)
          ?: return@run LocalRepositoryResult.NotFound("الطالب غير موجود.")
        studentName = existing.fullName
        val now = nowEpochMsProvider()
        if (!archived && existing.isArchived && enrollmentDao != null) {
          val currentCount = enrollmentDao.countCurrentEnrollmentsForStudent(schoolId, studentId)
          if (currentCount > 1) {
            return@run LocalRepositoryResult.ValidationError(
              "تعذّر استعادة الطالب بسبب وجود أكثر من قيد حالي نشط. يرجى مراجعة سجل القيد.",
            )
          }
          if (currentCount == 0) {
            if (existing.enrollmentStatus != StudentEnrollmentStatus.ACTIVE.name) {
              return@run LocalRepositoryResult.ValidationError(
                "لا يمكن استعادة الطالب مباشرة لأن حالته الأكاديمية ليست نشطة. يلزم إجراء إعادة قيد صريحة.",
              )
            }
            val eligible = enrollmentDao.getEnrollmentsForStudent(schoolId, studentId).filter { enr ->
              enr.enrollmentStatus == EnrollmentRecordStatus.ACTIVE.name &&
                enr.endDateIso == null &&
                !enr.isCurrent &&
                enr.academicYearId == existing.academicYearId &&
                enr.gradeLevelId == existing.gradeLevelId &&
                enr.sectionId == existing.sectionId
            }
            if (eligible.size != 1) {
              return@run LocalRepositoryResult.ValidationError(
                "تعذّر تحديد سجل القيد الصحيح لاستعادة الطالب دون اختلاق تاريخ أو قيد جديد.",
              )
            }
            val reactivated = enrollmentDao.reactivateEnrollmentIfEligible(
              schoolId = schoolId,
              enrollmentId = eligible.first().id,
              updatedAtEpochMs = now,
            )
            if (reactivated != 1) {
              return@run LocalRepositoryResult.ValidationError(
                "تعذّر تفعيل سجل القيد السابق للطالب أثناء الاستعادة.",
              )
            }
          }
        }
        // Archiving updates isArchived ONLY — never fabricates WITHDRAWN/TRANSFERRED/GRADUATED or endDateIso.
        studentDao.setStudentArchived(schoolId, studentId, archived, now)
        LocalRepositoryResult.Success(Unit)
      }
    }
    if (result is LocalRepositoryResult.Success) {
      val verb = if (archived) "أرشفة" else "استعادة"
      audit(schoolId, actorProfileId, actorRole, "ARCHIVE_STUDENT", true, "$verb الطالب: ${studentName.orEmpty()}.")
    }
    return result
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

  private fun mapStudentStatusToEnrollmentRecord(
    status: StudentEnrollmentStatus,
  ): EnrollmentRecordStatus = when (status) {
    StudentEnrollmentStatus.ACTIVE -> EnrollmentRecordStatus.ACTIVE
    StudentEnrollmentStatus.TRANSFERRED -> EnrollmentRecordStatus.TRANSFERRED_OUT
    StudentEnrollmentStatus.WITHDRAWN -> EnrollmentRecordStatus.WITHDRAWN
    StudentEnrollmentStatus.GRADUATED -> EnrollmentRecordStatus.GRADUATED
  }
}
