package com.iraqischool.platform.local.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalGradeLevelEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalSectionEntity
import com.iraqischool.platform.local.data.db.LocalSubjectEntity
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.data.db.TeacherDao
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolAdminSnapshot
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.SubjectModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

/**
 * Operational repository for Section 1: School Administration.
 * Enforces [LocalAuthorizationGuard] inside the repository for every read & mutation,
 * protects referential integrity before hard deletion, and logs operations to `local_audit_logs`.
 */
class SchoolAdminRepository(
  private val schoolDao: LocalSchoolDao,
  private val structureDao: SchoolStructureDao,
  private val teacherDao: TeacherDao,
  private val studentDao: StudentDao,
  private val authGuard: LocalAuthorizationGuard = DefaultLocalAuthorizationGuard,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
  private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : SchoolManagementRepositoryContract {

  fun observeSchoolAdminSnapshot(
    schoolId: String,
    actorRole: SchoolRole,
  ): Flow<LocalRepositoryResult<SchoolAdminSnapshot>> {
    val decision = authGuard.check(actorRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    val coreFlow = combine(
      schoolDao.observePrimarySchool(),
      schoolDao.observeAcademicYears(schoolId),
      structureDao.observeGradeLevels(schoolId),
      structureDao.observeSections(schoolId),
      structureDao.observeSubjects(schoolId),
    ) { school, years, grades, sections, subjects ->
      CoreBundle(school, years, grades, sections, subjects)
    }

    return combine(
      coreFlow,
      teacherDao.observeActiveTeacherCount(schoolId),
      studentDao.observeActiveStudentCount(schoolId),
      studentDao.observeStudents(schoolId),
      teacherDao.observeAssignments(schoolId),
    ) { core, activeTeachers, activeStudents, allStudents, allAssignments ->
      val schoolEntity = core.school
        ?: return@combine LocalRepositoryResult.NotFound("لم يتم العثور على المدرسة المحلية.")
      val yearMap = core.years.associateBy { it.id }
      val gradeMap = core.grades.associateBy { it.id }

      val activeStudentsByGrade = allStudents.filter { !it.isArchived }.groupingBy { it.gradeLevelId }.eachCount()
      val activeSectionsByGrade = core.sections.filter { !it.isArchived }.groupingBy { it.gradeLevelId }.eachCount()
      val activeStudentsBySection = allStudents.filter { !it.isArchived }.groupingBy { it.sectionId }.eachCount()
      val assignmentsBySection = allAssignments.groupingBy { it.sectionId }.eachCount()
      val assignmentsBySubject = allAssignments.groupingBy { it.subjectId }.eachCount()

      val gradeModels = core.grades.map { g ->
        GradeLevelModel(
          id = g.id,
          schoolId = g.schoolId,
          nameAr = g.nameAr,
          stageType = g.stageType,
          sortOrder = g.sortOrder,
          isArchived = g.isArchived,
          activeSectionCount = activeSectionsByGrade[g.id] ?: 0,
          activeStudentCount = activeStudentsByGrade[g.id] ?: 0,
        )
      }
      val sectionModels = core.sections.map { s ->
        SectionModel(
          id = s.id,
          schoolId = s.schoolId,
          academicYearId = s.academicYearId,
          academicYearLabel = yearMap[s.academicYearId]?.label ?: "غير محدد",
          gradeLevelId = s.gradeLevelId,
          gradeLevelNameAr = gradeMap[s.gradeLevelId]?.nameAr ?: "غير محدد",
          nameAr = s.nameAr,
          capacity = s.capacity,
          roomLabel = s.roomLabel,
          isArchived = s.isArchived,
          activeStudentCount = activeStudentsBySection[s.id] ?: 0,
          assignmentCount = assignmentsBySection[s.id] ?: 0,
        )
      }
      val subjectModels = core.subjects.map { subj ->
        SubjectModel(
          id = subj.id,
          schoolId = subj.schoolId,
          nameAr = subj.nameAr,
          code = subj.code,
          weeklyHours = subj.weeklyHours,
          isArchived = subj.isArchived,
          assignmentCount = assignmentsBySubject[subj.id] ?: 0,
        )
      }

      LocalRepositoryResult.Success(
        SchoolAdminSnapshot(
          school = LocalSchoolInfo(
            id = schoolEntity.id,
            code = schoolEntity.code,
            name = schoolEntity.name,
            governorate = schoolEntity.governorate,
            district = schoolEntity.district,
            educationDirectorate = schoolEntity.educationDirectorate,
            stageType = schoolEntity.stageType,
            principalDisplayName = schoolEntity.principalDisplayName,
            isDemoData = schoolEntity.isDemoData,
            seedVersion = schoolEntity.seedVersion,
            createdAtEpochMs = schoolEntity.createdAtEpochMs,
            updatedAtEpochMs = schoolEntity.updatedAtEpochMs,
          ),
          academicYears = core.years.map {
            LocalAcademicYear(
              id = it.id,
              schoolId = it.schoolId,
              label = it.label,
              startDateIso = it.startDateIso,
              endDateIso = it.endDateIso,
              isCurrent = it.isCurrent,
              isArchived = it.isArchived,
              createdAtEpochMs = it.createdAtEpochMs,
            )
          },
          gradeLevels = gradeModels,
          sections = sectionModels,
          subjects = subjectModels,
          activeTeacherCount = activeTeachers,
          activeStudentCount = activeStudents,
        )
      )
    }
  }

  // region Academic Years
  suspend fun setCurrentAcademicYear(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    yearId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    val year = schoolDao.getAcademicYearById(schoolId, yearId)
      ?: return LocalRepositoryResult.NotFound("العام الدراسي غير موجود.")
    if (year.isArchived) {
      return LocalRepositoryResult.ValidationError("لا يمكن تفعيل عام دراسي مؤرشف. يرجى استعادته أولاً.")
    }
    structureDao.setCurrentAcademicYear(schoolId, yearId)
    audit(schoolId, actorProfileId, actorRole, "SET_CURRENT_YEAR", true, "تعيين العام الدراسي الحالي إلى ${year.label}.")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun setAcademicYearArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    yearId: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.ARCHIVE)?.let { return it }
    val year = schoolDao.getAcademicYearById(schoolId, yearId)
      ?: return LocalRepositoryResult.NotFound("العام الدراسي غير موجود.")
    if (archived && year.isCurrent) {
      return LocalRepositoryResult.ValidationError("لا يمكن أرشفة العام الدراسي الحالي قبل اختيار عام بديل.")
    }
    schoolDao.setAcademicYearArchived(schoolId, yearId, archived)
    val verb = if (archived) "أرشفة" else "استعادة"
    audit(schoolId, actorProfileId, actorRole, "ARCHIVE_YEAR", true, "$verb العام الدراسي ${year.label}.")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun deleteAcademicYear(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    yearId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    val year = schoolDao.getAcademicYearById(schoolId, yearId)
      ?: return LocalRepositoryResult.NotFound("العام الدراسي غير موجود.")
    if (year.isCurrent) {
      return LocalRepositoryResult.ValidationError("لا يمكن حذف العام الدراسي الحالي.")
    }
    val links = structureDao.countSectionsForAcademicYear(schoolId, yearId) +
      structureDao.countStudentsForAcademicYear(schoolId, yearId) +
      structureDao.countAssignmentsForAcademicYear(schoolId, yearId)
    if (links > 0) {
      return LocalRepositoryResult.ValidationError("لا يمكن حذف العام الدراسي «${year.label}» لارتباطه بشعب أو طلاب أو إسنادات. يمكنك أرشفته.")
    }
    structureDao.deleteAcademicYear(schoolId, yearId)
    audit(schoolId, actorProfileId, actorRole, "DELETE_YEAR", true, "حذف العام الدراسي ${year.label}.")
    return LocalRepositoryResult.Success(Unit)
  }
  // endregion

  // region Grade Levels
  suspend fun createGradeLevel(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    nameAr: String,
    stageType: SchoolStageType,
    sortOrder: Int,
  ): LocalRepositoryResult<String> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return it }
    val cleanName = nameAr.trim()
    if (cleanName.length < 2) {
      return LocalRepositoryResult.ValidationError("اسم الصف يجب أن يتكون من حرفين على الأقل.")
    }
    val id = "grade_${idGenerator()}"
    val now = nowEpochMsProvider()
    return try {
      structureDao.insertGradeLevel(
        LocalGradeLevelEntity(id, schoolId, cleanName, stageType.name, sortOrder.coerceIn(1, 99), false, now, now)
      )
      audit(schoolId, actorProfileId, actorRole, "CREATE_GRADE_LEVEL", true, "إضافة صف دراسي: $cleanName.")
      LocalRepositoryResult.Success(id)
    } catch (_: SQLiteConstraintException) {
      LocalRepositoryResult.ValidationError("الصف «$cleanName» موجود مسبقاً.")
    }
  }

  suspend fun updateGradeLevel(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    id: String,
    nameAr: String,
    stageType: SchoolStageType,
    sortOrder: Int,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    val existing = structureDao.getGradeLevelById(schoolId, id)
      ?: return LocalRepositoryResult.NotFound("الصف غير موجود.")
    val cleanName = nameAr.trim()
    if (cleanName.length < 2) {
      return LocalRepositoryResult.ValidationError("اسم الصف غير صالح.")
    }
    return try {
      structureDao.updateGradeLevel(
        existing.copy(
          nameAr = cleanName,
          stageType = stageType.name,
          sortOrder = sortOrder.coerceIn(1, 99),
          updatedAtEpochMs = nowEpochMsProvider(),
        )
      )
      audit(schoolId, actorProfileId, actorRole, "UPDATE_GRADE_LEVEL", true, "تعديل الصف الدراسي إلى: $cleanName.")
      LocalRepositoryResult.Success(Unit)
    } catch (_: SQLiteConstraintException) {
      LocalRepositoryResult.ValidationError("يوجد صف آخر بنفس الاسم «$cleanName».")
    }
  }

  suspend fun setGradeLevelArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    id: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.ARCHIVE)?.let { return it }
    val existing = structureDao.getGradeLevelById(schoolId, id)
      ?: return LocalRepositoryResult.NotFound("الصف غير موجود.")
    structureDao.setGradeLevelArchived(schoolId, id, archived, nowEpochMsProvider())
    val verb = if (archived) "أرشفة" else "استعادة"
    audit(schoolId, actorProfileId, actorRole, "ARCHIVE_GRADE_LEVEL", true, "$verb الصف الدراسي: ${existing.nameAr}.")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun deleteGradeLevel(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    id: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    val existing = structureDao.getGradeLevelById(schoolId, id)
      ?: return LocalRepositoryResult.NotFound("الصف غير موجود.")
    val secCount = structureDao.countSectionsForGradeLevel(schoolId, id)
    val stdCount = structureDao.countAllStudentsForGradeLevel(schoolId, id)
    if (secCount > 0 || stdCount > 0) {
      return LocalRepositoryResult.ValidationError("لا يمكن حذف الصف «${existing.nameAr}» لوجود $secCount شعبة و$stdCount طالب مرتبطين به. استخدم الأرشفة بدلاً من الحذف.")
    }
    structureDao.deleteGradeLevel(schoolId, id)
    audit(schoolId, actorProfileId, actorRole, "DELETE_GRADE_LEVEL", true, "حذف الصف الدراسي: ${existing.nameAr}.")
    return LocalRepositoryResult.Success(Unit)
  }
  // endregion

  // region Sections
  suspend fun createSection(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    academicYearId: String,
    gradeLevelId: String,
    nameAr: String,
    capacity: Int,
    roomLabel: String,
  ): LocalRepositoryResult<String> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return it }
    val cleanName = nameAr.trim()
    if (cleanName.isEmpty()) return LocalRepositoryResult.ValidationError("يرجى إدخال اسم الشعبة (مثال: أ).")
    if (capacity !in 1..100) return LocalRepositoryResult.ValidationError("السعة الاستيعابية يجب أن تكون بين 1 و 100 طالب.")
    if (schoolDao.getAcademicYearById(schoolId, academicYearId) == null) {
      return LocalRepositoryResult.NotFound("العام الدراسي المحدد غير موجود.")
    }
    val grade = structureDao.getGradeLevelById(schoolId, gradeLevelId)
      ?: return LocalRepositoryResult.NotFound("الصف الدراسي المحدد غير موجود.")
    val id = "sec_${idGenerator()}"
    val now = nowEpochMsProvider()
    return try {
      structureDao.insertSection(
        LocalSectionEntity(id, schoolId, academicYearId, gradeLevelId, cleanName, capacity, roomLabel.trim(), false, now, now)
      )
      audit(schoolId, actorProfileId, actorRole, "CREATE_SECTION", true, "إضافة شعبة «$cleanName» للصف ${grade.nameAr}.")
      LocalRepositoryResult.Success(id)
    } catch (_: SQLiteConstraintException) {
      LocalRepositoryResult.ValidationError("الشعبة «$cleanName» موجودة مسبقاً لنفس الصف والعام الدراسي.")
    }
  }

  suspend fun updateSection(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    id: String,
    nameAr: String,
    capacity: Int,
    roomLabel: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    val existing = structureDao.getSectionById(schoolId, id)
      ?: return LocalRepositoryResult.NotFound("الشعبة غير موجودة.")
    val cleanName = nameAr.trim()
    if (cleanName.isEmpty()) return LocalRepositoryResult.ValidationError("اسم الشعبة مطلوب.")
    if (capacity !in 1..100) return LocalRepositoryResult.ValidationError("السعة يجب أن تكون بين 1 و 100.")
    val activeStudents = structureDao.countActiveStudentsInSection(schoolId, id)
    if (capacity < activeStudents) {
      return LocalRepositoryResult.ValidationError("السعة الجديدة ($capacity) أقل من عدد الطلاب المسجلين حالياً ($activeStudents).")
    }
    return try {
      structureDao.updateSection(
        existing.copy(
          nameAr = cleanName,
          capacity = capacity,
          roomLabel = roomLabel.trim(),
          updatedAtEpochMs = nowEpochMsProvider(),
        )
      )
      audit(schoolId, actorProfileId, actorRole, "UPDATE_SECTION", true, "تحديث بيانات الشعبة «$cleanName» (السعة $capacity).")
      LocalRepositoryResult.Success(Unit)
    } catch (_: SQLiteConstraintException) {
      LocalRepositoryResult.ValidationError("توجد شعبة أخرى بنفس الاسم ضمن نفس الصف والعام.")
    }
  }

  suspend fun setSectionArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    id: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.ARCHIVE)?.let { return it }
    val existing = structureDao.getSectionById(schoolId, id)
      ?: return LocalRepositoryResult.NotFound("الشعبة غير موجودة.")
    structureDao.setSectionArchived(schoolId, id, archived, nowEpochMsProvider())
    val verb = if (archived) "أرشفة" else "استعادة"
    audit(schoolId, actorProfileId, actorRole, "ARCHIVE_SECTION", true, "$verb الشعبة: ${existing.nameAr}.")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun deleteSection(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    id: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    val existing = structureDao.getSectionById(schoolId, id)
      ?: return LocalRepositoryResult.NotFound("الشعبة غير موجودة.")
    val stdCount = structureDao.countAllStudentsInSection(schoolId, id)
    val asgCount = structureDao.countAssignmentsForSection(schoolId, id)
    if (stdCount > 0 || asgCount > 0) {
      return LocalRepositoryResult.ValidationError("لا يمكن حذف الشعبة «${existing.nameAr}» لارتباطها بـ $stdCount طالب و$asgCount إسناد تدريس. استخدم الأرشفة.")
    }
    structureDao.deleteSection(schoolId, id)
    audit(schoolId, actorProfileId, actorRole, "DELETE_SECTION", true, "حذف الشعبة: ${existing.nameAr}.")
    return LocalRepositoryResult.Success(Unit)
  }
  // endregion

  // region Subjects
  suspend fun createSubject(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    nameAr: String,
    code: String,
    weeklyHours: Int,
  ): LocalRepositoryResult<String> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return it }
    val cleanName = nameAr.trim()
    val cleanCode = code.trim().uppercase()
    if (cleanName.length < 2) return LocalRepositoryResult.ValidationError("اسم المادة يجب أن لا يقل عن حرفين.")
    if (cleanCode.length < 2) return LocalRepositoryResult.ValidationError("رمز المادة مطلوب (مثال: BIO).")
    if (weeklyHours !in 1..20) return LocalRepositoryResult.ValidationError("عدد الحصص الأسبوعية يجب أن يكون بين 1 و 20.")
    val id = "subj_${idGenerator()}"
    val now = nowEpochMsProvider()
    return try {
      structureDao.insertSubject(LocalSubjectEntity(id, schoolId, cleanName, cleanCode, weeklyHours, false, now, now))
      audit(schoolId, actorProfileId, actorRole, "CREATE_SUBJECT", true, "إضافة مادة دراسية: $cleanName ($cleanCode).")
      LocalRepositoryResult.Success(id)
    } catch (_: SQLiteConstraintException) {
      LocalRepositoryResult.ValidationError("رمز المادة «$cleanCode» مستخدم مسبقاً.")
    }
  }

  suspend fun updateSubject(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    id: String,
    nameAr: String,
    code: String,
    weeklyHours: Int,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    val existing = structureDao.getSubjectById(schoolId, id)
      ?: return LocalRepositoryResult.NotFound("المادة غير موجودة.")
    val cleanName = nameAr.trim()
    val cleanCode = code.trim().uppercase()
    if (cleanName.length < 2 || cleanCode.length < 2) {
      return LocalRepositoryResult.ValidationError("يرجى إدخال اسم ورمز صالحَين للمادة.")
    }
    if (weeklyHours !in 1..20) return LocalRepositoryResult.ValidationError("عدد الحصص يجب أن يكون بين 1 و 20.")
    return try {
      structureDao.updateSubject(
        existing.copy(
          nameAr = cleanName,
          code = cleanCode,
          weeklyHours = weeklyHours,
          updatedAtEpochMs = nowEpochMsProvider(),
        )
      )
      audit(schoolId, actorProfileId, actorRole, "UPDATE_SUBJECT", true, "تحديث المادة الدراسية: $cleanName.")
      LocalRepositoryResult.Success(Unit)
    } catch (_: SQLiteConstraintException) {
      LocalRepositoryResult.ValidationError("رمز المادة «$cleanCode» مستخدم لمادة أخرى.")
    }
  }

  suspend fun setSubjectArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    id: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.ARCHIVE)?.let { return it }
    val existing = structureDao.getSubjectById(schoolId, id)
      ?: return LocalRepositoryResult.NotFound("المادة غير موجودة.")
    structureDao.setSubjectArchived(schoolId, id, archived, nowEpochMsProvider())
    val verb = if (archived) "أرشفة" else "استعادة"
    audit(schoolId, actorProfileId, actorRole, "ARCHIVE_SUBJECT", true, "$verb المادة: ${existing.nameAr}.")
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun deleteSubject(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    id: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    val existing = structureDao.getSubjectById(schoolId, id)
      ?: return LocalRepositoryResult.NotFound("المادة غير موجودة.")
    val count = structureDao.countAssignmentsForSubject(schoolId, id)
    if (count > 0) {
      return LocalRepositoryResult.ValidationError("لا يمكن حذف المادة «${existing.nameAr}» لارتباطها بـ $count إسناد تدريس. يمكنك أرشفتها.")
    }
    structureDao.deleteSubject(schoolId, id)
    audit(schoolId, actorProfileId, actorRole, "DELETE_SUBJECT", true, "حذف المادة: ${existing.nameAr}.")
    return LocalRepositoryResult.Success(Unit)
  }
  // endregion

  private suspend fun denyIfNotAllowed(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
  ): LocalRepositoryResult.Denied? {
    val decision = authGuard.check(actorRole, SchoolModule.SCHOOL_MANAGEMENT, action)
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
        module = SchoolModule.SCHOOL_MANAGEMENT.name,
        action = action,
        allowed = allowed,
        summaryAr = summaryAr,
        createdAtEpochMs = nowEpochMsProvider(),
      )
    )
  }

  private data class CoreBundle(
    val school: com.iraqischool.platform.local.data.db.LocalSchoolEntity?,
    val years: List<LocalAcademicYearEntity>,
    val grades: List<LocalGradeLevelEntity>,
    val sections: List<LocalSectionEntity>,
    val subjects: List<LocalSubjectEntity>,
  )
}
