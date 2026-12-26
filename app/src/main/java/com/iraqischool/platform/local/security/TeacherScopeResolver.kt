package com.iraqischool.platform.local.security

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalStaffProfileEntity
import com.iraqischool.platform.local.data.db.LocalStaffTeacherLinkEntity
import com.iraqischool.platform.local.data.db.LocalTeacherAssignmentEntity
import com.iraqischool.platform.local.data.db.LocalTeacherEntity
import com.iraqischool.platform.local.data.db.TeacherDao
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * Access mode granted to a linked `TEACHER` profile within its assigned scope.
 */
enum class TeacherAccessMode {
  READ_WRITE,
  READ_ONLY,
}

/**
 * Explicit reason why a `TEACHER` scope resolution failed closed.
 */
enum class TeacherScopeBlockReason(val messageAr: String) {
  MISSING_PROFILE_ID("تعذّر التحقق من هوية المعلم: معرّف ملف الموظف مفقود."),
  PROFILE_NOT_FOUND("تعذّر العثور على ملف الموظف ضمن المدرسة المحددة."),
  PROFILE_INACTIVE("ملف المعلم غير فعّال حالياً."),
  PROFILE_SCHOOL_MISMATCH("ملف الموظف لا ينتمي إلى المدرسة المحددة."),
  PROFILE_NOT_TEACHER("ملف الموظف لا يحمل دور معلم."),
  LINK_NOT_FOUND("حساب المعلم غير مرتبط بسجل معلم في إدارة المدرسة."),
  LINK_SCHOOL_MISMATCH("رابط هوية المعلم لا يطابق المدرسة المحددة."),
  TEACHER_NOT_FOUND("تعذّر العثور على سجل المعلم المرتبط ضمن المدرسة."),
  TEACHER_SCHOOL_MISMATCH("سجل المعلم المرتبط لا ينتمي إلى المدرسة المحددة."),
  TEACHER_ARCHIVED("سجل المعلم مؤرشف ولا يُسمح له بالوصول."),
  TEACHER_TRANSFERRED("سجل المعلم بحالة منقول ولا يُسمح له بالوصول."),
  NO_CURRENT_ACADEMIC_YEAR("لا يوجد عام دراسي حالي غير مؤرشف لتحديد نطاق إسنادات المعلم."),
  INVALID_ACADEMIC_YEAR("لا يُسمح للمعلم بالوصول إلى إسنادات عام دراسي سابق أو مؤرشف."),
}

/**
 * Explicit `(sectionId, subjectId)` pair representing a teaching assignment.
 */
data class TeacherAssignmentPair(
  val sectionId: String,
  val subjectId: String,
)

/**
 * Result of resolving the effective data-access scope for a user inside a school (P3.2.1–P3.2.4).
 *
 * Design guarantees:
 * - `PRINCIPAL` and `VICE_PRINCIPAL` receive [FullSchoolScope] within existing module policies.
 * - `ADMIN_STAFF`, `ACCOUNTANT`, and `TECH_ADMIN` receive [RoleWithoutTeacherScope] — ZERO extra permissions.
 * - `TEACHER` NEVER resolves by role alone: missing/invalid/unlinked/archived/cross-school identities
 *   always fail closed with [EmptyBlockedScope].
 * - `ON_LEAVE` teachers receive [Scoped] with [TeacherAccessMode.READ_ONLY] (`canWrite == false`).
 * - Only the current, non-archived academic year is used for teacher assignments.
 */
sealed interface TeacherScope {
  data class FullSchoolScope(
    val role: SchoolRole,
    val schoolId: String,
  ) : TeacherScope

  data class RoleWithoutTeacherScope(
    val actorRole: SchoolRole,
  ) : TeacherScope

  data class Scoped(
    val schoolId: String,
    val actorProfileId: String,
    val linkedTeacherId: String,
    val academicYearId: String,
    val assignedSectionIds: Set<String>,
    val assignedSubjectIds: Set<String>,
    val assignedPairs: Set<TeacherAssignmentPair>,
    val accessMode: TeacherAccessMode,
    val teacherStatus: TeacherEmploymentStatus,
  ) : TeacherScope {
    val isEmpty: Boolean get() = assignedSectionIds.isEmpty() && assignedPairs.isEmpty()
    val canWrite: Boolean get() = accessMode == TeacherAccessMode.READ_WRITE

    fun allowsSection(sectionId: String, academicYearId: String): Boolean =
      this.academicYearId == academicYearId && sectionId in assignedSectionIds

    fun allowsPair(sectionId: String, subjectId: String, academicYearId: String): Boolean =
      this.academicYearId == academicYearId && TeacherAssignmentPair(sectionId, subjectId) in assignedPairs

    fun allowsSubject(subjectId: String, academicYearId: String): Boolean =
      this.academicYearId == academicYearId && subjectId in assignedSubjectIds
  }

  data class EmptyBlockedScope(
    val actorRole: SchoolRole,
    val reason: TeacherScopeBlockReason,
    val messageAr: String = reason.messageAr,
  ) : TeacherScope
}

/**
 * Central, fail-closed resolver computing the effective [TeacherScope] directly from persisted Room
 * records (`local_staff_profiles`, `local_staff_teacher_links`, `local_teachers`,
 * `local_academic_years`, and `local_teacher_assignments`).
 */
class TeacherScopeResolver(
  private val schoolDao: LocalSchoolDao,
  private val teacherDao: TeacherDao,
) {

  suspend fun resolveCurrentAcademicYearId(schoolId: String): String? =
    schoolDao.getCurrentActiveAcademicYear(schoolId)?.id

  fun observeScope(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String?,
  ): Flow<TeacherScope> {
    if (schoolId.isBlank()) {
      return flowOf(TeacherScope.EmptyBlockedScope(actorRole, TeacherScopeBlockReason.PROFILE_SCHOOL_MISMATCH))
    }
    return when (actorRole) {
      SchoolRole.PRINCIPAL,
      SchoolRole.VICE_PRINCIPAL -> flowOf(TeacherScope.FullSchoolScope(actorRole, schoolId))

      SchoolRole.ADMIN_STAFF,
      SchoolRole.ACCOUNTANT,
      SchoolRole.TECH_ADMIN -> flowOf(TeacherScope.RoleWithoutTeacherScope(actorRole))

      SchoolRole.TEACHER -> {
        val profileId = actorProfileId?.trim().orEmpty()
        if (profileId.isEmpty()) {
          flowOf(TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.MISSING_PROFILE_ID))
        } else {
          combine(
            schoolDao.observeAcademicYears(schoolId),
            schoolDao.observeStaffProfiles(schoolId),
            schoolDao.observeTeacherLinks(schoolId),
            teacherDao.observeTeachers(schoolId),
            teacherDao.observeAssignments(schoolId),
          ) { years, profiles, links, teachers, assignments ->
            evaluateReactiveTeacherScope(
              schoolId = schoolId,
              profileId = profileId,
              years = years,
              profiles = profiles,
              links = links,
              teachers = teachers,
              assignments = assignments,
            )
          }
        }
      }
    }
  }

  private suspend fun evaluateReactiveTeacherScope(
    schoolId: String,
    profileId: String,
    years: List<LocalAcademicYearEntity>,
    profiles: List<LocalStaffProfileEntity>,
    links: List<LocalStaffTeacherLinkEntity>,
    teachers: List<LocalTeacherEntity>,
    assignments: List<LocalTeacherAssignmentEntity>,
  ): TeacherScope {
    val profile = profiles.firstOrNull { it.id == profileId }
    if (profile == null) {
      val anyProfile = schoolDao.getStaffProfileByIdAnySchool(profileId)
      val reason = if (anyProfile != null && anyProfile.schoolId != schoolId) {
        TeacherScopeBlockReason.PROFILE_SCHOOL_MISMATCH
      } else {
        TeacherScopeBlockReason.PROFILE_NOT_FOUND
      }
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, reason)
    }
    if (!profile.isActive) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.PROFILE_INACTIVE)
    }
    if (profile.roleName != SchoolRole.TEACHER.name) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.PROFILE_NOT_TEACHER)
    }

    val link = links.firstOrNull { it.profileId == profileId }
    if (link == null) {
      val anyLink = schoolDao.getTeacherLinkByProfileIdAnySchool(profileId)
      val reason = if (anyLink != null && anyLink.schoolId != schoolId) {
        TeacherScopeBlockReason.LINK_SCHOOL_MISMATCH
      } else {
        TeacherScopeBlockReason.LINK_NOT_FOUND
      }
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, reason)
    }

    val teacher = teachers.firstOrNull { it.id == link.teacherId }
    if (teacher == null) {
      val anyTeacher = teacherDao.getTeacherByIdAnySchool(link.teacherId)
      val reason = if (anyTeacher != null && anyTeacher.schoolId != schoolId) {
        TeacherScopeBlockReason.TEACHER_SCHOOL_MISMATCH
      } else {
        TeacherScopeBlockReason.TEACHER_NOT_FOUND
      }
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, reason)
    }
    if (teacher.isArchived) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.TEACHER_ARCHIVED)
    }

    val teacherStatus = TeacherEmploymentStatus.fromWire(teacher.employmentStatus)
    val accessMode = when (teacherStatus) {
      TeacherEmploymentStatus.ACTIVE -> TeacherAccessMode.READ_WRITE
      TeacherEmploymentStatus.ON_LEAVE -> TeacherAccessMode.READ_ONLY
      TeacherEmploymentStatus.TRANSFERRED -> {
        return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.TEACHER_TRANSFERRED)
      }
    }

    val currentYear = years
      .filter { it.isCurrent && !it.isArchived }
      .maxByOrNull { it.startDateIso }
      ?: return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.NO_CURRENT_ACADEMIC_YEAR)

    val activeAssignments = assignments.filter {
      it.teacherId == teacher.id && it.academicYearId == currentYear.id
    }
    val sectionIds = activeAssignments.map { it.sectionId }.toSet()
    val subjectIds = activeAssignments.map { it.subjectId }.toSet()
    val pairs = activeAssignments.map { TeacherAssignmentPair(it.sectionId, it.subjectId) }.toSet()

    return TeacherScope.Scoped(
      schoolId = schoolId,
      actorProfileId = profile.id,
      linkedTeacherId = teacher.id,
      academicYearId = currentYear.id,
      assignedSectionIds = sectionIds,
      assignedSubjectIds = subjectIds,
      assignedPairs = pairs,
      accessMode = accessMode,
      teacherStatus = teacherStatus,
    )
  }

  suspend fun resolve(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String?,
    requestedAcademicYearId: String? = null,
  ): TeacherScope {
    if (schoolId.isBlank()) {
      return TeacherScope.EmptyBlockedScope(actorRole, TeacherScopeBlockReason.PROFILE_SCHOOL_MISMATCH)
    }

    return when (actorRole) {
      SchoolRole.PRINCIPAL,
      SchoolRole.VICE_PRINCIPAL -> TeacherScope.FullSchoolScope(actorRole, schoolId)

      SchoolRole.ADMIN_STAFF,
      SchoolRole.ACCOUNTANT,
      SchoolRole.TECH_ADMIN -> TeacherScope.RoleWithoutTeacherScope(actorRole)

      SchoolRole.TEACHER -> resolveTeacherScope(
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        requestedAcademicYearId = requestedAcademicYearId,
      )
    }
  }

  private suspend fun resolveTeacherScope(
    schoolId: String,
    actorProfileId: String?,
    requestedAcademicYearId: String?,
  ): TeacherScope {
    val profileId = actorProfileId?.trim().orEmpty()
    if (profileId.isEmpty()) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.MISSING_PROFILE_ID)
    }

    val profile = schoolDao.getStaffProfileByIdAnySchool(profileId)
      ?: return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.PROFILE_NOT_FOUND)

    if (profile.schoolId != schoolId) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.PROFILE_SCHOOL_MISMATCH)
    }
    if (!profile.isActive) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.PROFILE_INACTIVE)
    }
    if (profile.roleName != SchoolRole.TEACHER.name) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.PROFILE_NOT_TEACHER)
    }

    val link = schoolDao.getTeacherLinkByProfileIdAnySchool(profileId)
      ?: return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.LINK_NOT_FOUND)

    if (link.schoolId != schoolId) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.LINK_SCHOOL_MISMATCH)
    }

    val teacher = teacherDao.getTeacherByIdAnySchool(link.teacherId)
      ?: return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.TEACHER_NOT_FOUND)

    if (teacher.schoolId != schoolId) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.TEACHER_SCHOOL_MISMATCH)
    }
    if (teacher.isArchived) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.TEACHER_ARCHIVED)
    }

    val teacherStatus = TeacherEmploymentStatus.fromWire(teacher.employmentStatus)
    val accessMode = when (teacherStatus) {
      TeacherEmploymentStatus.ACTIVE -> TeacherAccessMode.READ_WRITE
      TeacherEmploymentStatus.ON_LEAVE -> TeacherAccessMode.READ_ONLY
      TeacherEmploymentStatus.TRANSFERRED -> {
        return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.TEACHER_TRANSFERRED)
      }
    }

    val currentYear = schoolDao.getCurrentActiveAcademicYear(schoolId)
      ?: return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.NO_CURRENT_ACADEMIC_YEAR)

    if (!requestedAcademicYearId.isNullOrBlank() && requestedAcademicYearId != currentYear.id) {
      return TeacherScope.EmptyBlockedScope(SchoolRole.TEACHER, TeacherScopeBlockReason.INVALID_ACADEMIC_YEAR)
    }

    val assignments = teacherDao.getAssignmentsForTeacherInAcademicYear(
      schoolId = schoolId,
      teacherId = teacher.id,
      academicYearId = currentYear.id,
    )

    val sectionIds = assignments.map { it.sectionId }.toSet()
    val subjectIds = assignments.map { it.subjectId }.toSet()
    val pairs = assignments.map { TeacherAssignmentPair(it.sectionId, it.subjectId) }.toSet()

    return TeacherScope.Scoped(
      schoolId = schoolId,
      actorProfileId = profile.id,
      linkedTeacherId = teacher.id,
      academicYearId = currentYear.id,
      assignedSectionIds = sectionIds,
      assignedSubjectIds = subjectIds,
      assignedPairs = pairs,
      accessMode = accessMode,
      teacherStatus = teacherStatus,
    )
  }

  companion object {
    /**
     * Resolves scope fail-closed even if [resolver] was not wired: `TEACHER` is always blocked
     * when no resolver is available, while non-teacher roles keep their exact existing policy.
     */
    suspend fun resolveOrFailClosed(
      resolver: TeacherScopeResolver?,
      schoolId: String,
      actorRole: SchoolRole,
      actorProfileId: String?,
      requestedAcademicYearId: String? = null,
    ): TeacherScope {
      if (resolver != null) {
        return resolver.resolve(schoolId, actorRole, actorProfileId, requestedAcademicYearId)
      }
      return when (actorRole) {
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL -> TeacherScope.FullSchoolScope(actorRole, schoolId)
        SchoolRole.ADMIN_STAFF,
        SchoolRole.ACCOUNTANT,
        SchoolRole.TECH_ADMIN -> TeacherScope.RoleWithoutTeacherScope(actorRole)
        SchoolRole.TEACHER -> TeacherScope.EmptyBlockedScope(
          actorRole = SchoolRole.TEACHER,
          reason = TeacherScopeBlockReason.MISSING_PROFILE_ID,
          messageAr = "تعذّر التحقق من نطاق المعلم لعدم توفر محرك العزل. تم حجب الوصول احترازياً.",
        )
      }
    }

    fun observeOrFailClosed(
      resolver: TeacherScopeResolver?,
      schoolId: String,
      actorRole: SchoolRole,
      actorProfileId: String?,
    ): Flow<TeacherScope> {
      if (resolver != null) {
        return resolver.observeScope(schoolId, actorRole, actorProfileId)
      }
      return when (actorRole) {
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL -> flowOf(TeacherScope.FullSchoolScope(actorRole, schoolId))
        SchoolRole.ADMIN_STAFF,
        SchoolRole.ACCOUNTANT,
        SchoolRole.TECH_ADMIN -> flowOf(TeacherScope.RoleWithoutTeacherScope(actorRole))
        SchoolRole.TEACHER -> flowOf(
          TeacherScope.EmptyBlockedScope(
            actorRole = SchoolRole.TEACHER,
            reason = TeacherScopeBlockReason.MISSING_PROFILE_ID,
            messageAr = "تعذّر التحقق من نطاق المعلم لعدم توفر محرك العزل. تم حجب الوصول احترازياً.",
          ),
        )
      }
    }

    fun toDenied(
      module: SchoolModule,
      action: ModuleAction,
      blocked: TeacherScope.EmptyBlockedScope,
    ): LocalAccessDecision.Denied = LocalAccessDecision.Denied(
      role = blocked.actorRole,
      module = module,
      action = action,
      reasonAr = "مرفوض: ${blocked.messageAr}",
    )

    fun toReadOnlyDenied(
      module: SchoolModule,
      action: ModuleAction,
    ): LocalAccessDecision.Denied = LocalAccessDecision.Denied(
      role = SchoolRole.TEACHER,
      module = module,
      action = action,
      reasonAr = "مرفوض: المعلم في حالة إجازة (للقراءة فقط) ولا يُسمح له بتنفيذ عمليات كتابة أو تعديل.",
    )

    fun toOutOfScopeDenied(
      module: SchoolModule,
      action: ModuleAction,
      detailAr: String,
    ): LocalAccessDecision.Denied = LocalAccessDecision.Denied(
      role = SchoolRole.TEACHER,
      module = module,
      action = action,
      reasonAr = "مرفوض: $detailAr",
    )
  }
}
