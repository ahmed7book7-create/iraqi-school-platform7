package com.iraqischool.platform.local.security

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalStaffTeacherLinkEntity
import com.iraqischool.platform.local.data.db.TeacherDao
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.runSafeDbWrite
import com.iraqischool.platform.local.data.repository.safeAuditWrite
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import java.util.UUID

/**
 * Validated administrative operations for `local_staff_teacher_links` and logical single-`PRINCIPAL`
 * enforcement after relaxing `UNIQUE(schoolId, roleName)` in Schema v7 (P3.2.1).
 *
 * Security & integrity rules (enforced explicitly in Kotlin, never trusting SQLite FKs alone):
 * - Only `PRINCIPAL` with an active profile in the same school may link or unlink teacher profiles.
 * - Target profile must exist, be active, belong to `schoolId`, and have `roleName == TEACHER`.
 * - Target teacher must exist, not be archived, and belong to `schoolId`.
 * - Both `profileId` and `teacherId` must be unlinked (0..1 <-> 0..1 cardinality).
 * - At most one `PRINCIPAL` profile per school is enforced logically by [canCreateStaffProfile].
 */
class StaffTeacherLinkManager(
  private val schoolDao: LocalSchoolDao,
  private val teacherDao: TeacherDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {

  suspend fun canCreateStaffProfile(
    schoolId: String,
    role: SchoolRole,
  ): LocalRepositoryResult<Unit> {
    if (role == SchoolRole.PRINCIPAL) {
      val existingPrincipals = schoolDao.countStaffProfilesByRole(schoolId, SchoolRole.PRINCIPAL.name)
      if (existingPrincipals > 0) {
        return LocalRepositoryResult.ValidationError(
          "يوجد ملف مدير مدرسة مسجّل بالفعل لهذه المدرسة؛ لا يُسمح بتكرار دور المدير.",
        )
      }
    }
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun linkTeacherProfile(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    targetProfileId: String,
    targetTeacherId: String,
  ): LocalRepositoryResult<LocalStaffTeacherLinkEntity> {
    val now = nowEpochMsProvider()

    val actorCheck = validatePrincipalActor(
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
      action = ModuleAction.UPDATE,
      auditAction = "LINK_TEACHER_PROFILE",
      now = now,
    )
    if (actorCheck != null) return actorCheck

    val cleanProfileId = targetProfileId.trim()
    val cleanTeacherId = targetTeacherId.trim()
    if (cleanProfileId.isEmpty() || cleanTeacherId.isEmpty()) {
      return LocalRepositoryResult.ValidationError("معرّف ملف الموظف ومعرّف المعلم مطلوبان.")
    }

    val targetProfile = schoolDao.getStaffProfileByIdAnySchool(cleanProfileId)
      ?: return LocalRepositoryResult.NotFound("ملف الموظف المحدد غير موجود.")
    if (targetProfile.schoolId != schoolId) {
      return LocalRepositoryResult.ValidationError("لا يمكن ربط ملف موظف ينتمي إلى مدرسة أخرى.")
    }
    if (!targetProfile.isActive) {
      return LocalRepositoryResult.ValidationError("لا يمكن ربط ملف موظف غير فعّال.")
    }
    if (targetProfile.roleName != SchoolRole.TEACHER.name) {
      return LocalRepositoryResult.ValidationError("يُسمح بالربط لملفات المعلمين (TEACHER) فقط.")
    }

    val targetTeacher = teacherDao.getTeacherByIdAnySchool(cleanTeacherId)
      ?: return LocalRepositoryResult.NotFound("سجل المعلم المحدد غير موجود.")
    if (targetTeacher.schoolId != schoolId) {
      return LocalRepositoryResult.ValidationError("لا يمكن ربط ملف موظف بمعلم ينتمي إلى مدرسة أخرى.")
    }
    if (targetTeacher.isArchived) {
      return LocalRepositoryResult.ValidationError("لا يمكن ربط ملف موظف بمعلم مؤرشف.")
    }

    if (schoolDao.getTeacherLinkByProfileIdAnySchool(cleanProfileId) != null) {
      return LocalRepositoryResult.ValidationError("ملف المعلم مرتبط مسبقاً بسجل معلم آخر.")
    }
    if (schoolDao.getTeacherLinkByTeacherIdAnySchool(cleanTeacherId) != null) {
      return LocalRepositoryResult.ValidationError("سجل المعلم مرتبط مسبقاً بملف موظف آخر.")
    }

    val link = LocalStaffTeacherLinkEntity(
      profileId = cleanProfileId,
      schoolId = schoolId,
      teacherId = cleanTeacherId,
      linkedByProfileId = actorProfileId.trim(),
      linkedAtEpochMs = now,
    )

    return runSafeDbWrite(
      operation = "link_teacher_profile",
      constraintMessageAr = "تعذّر إنشاء الرابط لأن ملف الموظف أو سجل المعلم مرتبط مسبقاً.",
    ) {
      schoolDao.insertTeacherLink(link)
      safeAuditWrite("link_teacher_profile_audit") {
        schoolDao.insertAuditLog(
          LocalAuditLogEntity(
            id = "audit_link_${UUID.randomUUID()}",
            schoolId = schoolId,
            actorProfileId = actorProfileId.trim(),
            actorRole = actorRole.name,
            module = SchoolModule.TEACHER_MANAGEMENT.name,
            action = "LINK_TEACHER_PROFILE",
            allowed = true,
            summaryAr = "تم ربط ملف المعلم ($cleanProfileId) بسجل المعلم ($cleanTeacherId).",
            createdAtEpochMs = now,
          ),
        )
      }
      LocalRepositoryResult.Success(link)
    }
  }

  suspend fun unlinkTeacherProfile(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    targetProfileId: String,
  ): LocalRepositoryResult<Unit> {
    val now = nowEpochMsProvider()

    val actorCheck = validatePrincipalActor(
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
      action = ModuleAction.UPDATE,
      auditAction = "UNLINK_TEACHER_PROFILE",
      now = now,
    )
    if (actorCheck != null) return actorCheck

    val cleanProfileId = targetProfileId.trim()
    val existing = schoolDao.getTeacherLinkByProfileId(schoolId, cleanProfileId)
      ?: return LocalRepositoryResult.NotFound("لا يوجد رابط هوية مسجل لهذا الملف ضمن المدرسة.")

    return runSafeDbWrite(operation = "unlink_teacher_profile") {
      schoolDao.deleteTeacherLinkByProfileId(schoolId, cleanProfileId)
      safeAuditWrite("unlink_teacher_profile_audit") {
        schoolDao.insertAuditLog(
          LocalAuditLogEntity(
            id = "audit_unlink_${UUID.randomUUID()}",
            schoolId = schoolId,
            actorProfileId = actorProfileId.trim(),
            actorRole = actorRole.name,
            module = SchoolModule.TEACHER_MANAGEMENT.name,
            action = "UNLINK_TEACHER_PROFILE",
            allowed = true,
            summaryAr = "تم فك ارتباط ملف المعلم ($cleanProfileId) عن سجل المعلم (${existing.teacherId}).",
            createdAtEpochMs = now,
          ),
        )
      }
      LocalRepositoryResult.Success(Unit)
    }
  }

  private suspend fun validatePrincipalActor(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
    auditAction: String,
    now: Long,
  ): LocalRepositoryResult<Nothing>? {
    if (actorRole != SchoolRole.PRINCIPAL) {
      val denied = LocalAccessDecision.Denied(
        role = actorRole,
        module = SchoolModule.TEACHER_MANAGEMENT,
        action = action,
        reasonAr = "ربط وفك ربط هوية المعلمين محصور بمدير المدرسة فقط.",
      )
      safeAuditWrite("${auditAction}_denied_audit") {
        schoolDao.insertAuditLog(
          LocalAuditLogEntity(
            id = "audit_deny_${UUID.randomUUID()}",
            schoolId = schoolId,
            actorProfileId = actorProfileId.trim(),
            actorRole = actorRole.name,
            module = SchoolModule.TEACHER_MANAGEMENT.name,
            action = auditAction,
            allowed = false,
            summaryAr = denied.reasonAr,
            createdAtEpochMs = now,
          ),
        )
      }
      return LocalRepositoryResult.Denied(denied)
    }

    val cleanActorId = actorProfileId.trim()
    val actorProfile = if (cleanActorId.isEmpty()) null else schoolDao.getStaffProfileByIdAnySchool(cleanActorId)
    if (
      actorProfile == null ||
      actorProfile.schoolId != schoolId ||
      !actorProfile.isActive ||
      actorProfile.roleName != SchoolRole.PRINCIPAL.name
    ) {
      val denied = LocalAccessDecision.Denied(
        role = actorRole,
        module = SchoolModule.TEACHER_MANAGEMENT,
        action = action,
        reasonAr = "معرّف ملف المدير المنفّذ للعملية غير صالح أو غير فعّال ضمن هذه المدرسة.",
      )
      return LocalRepositoryResult.Denied(denied)
    }
    return null
  }
}
