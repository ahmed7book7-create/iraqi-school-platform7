package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalSchoolEntity
import com.iraqischool.platform.local.data.db.LocalSeedMetadataEntity
import com.iraqischool.platform.local.data.db.LocalStaffProfileEntity
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.LocalAuditEntry
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.model.LocalSeedStatus
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.ui.arabicLabel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Repository for the P2.1 Local-First foundation.
 *
 * Enforces [LocalAuthorizationGuard] INSIDE every protected mutation/verification method
 * and logs authorization outcomes to `local_audit_logs` in Room.
 */
class LocalSchoolFoundationRepository(
  private val dao: LocalSchoolDao,
  private val seeder: IraqiDemoSchoolSeeder,
  private val authGuard: LocalAuthorizationGuard = DefaultLocalAuthorizationGuard,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
  private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {

  suspend fun ensureDemoSchoolSeeded(
    schoolType: com.iraqischool.platform.local.model.SchoolType = com.iraqischool.platform.local.model.SchoolType.PRIVATE,
    lockSchoolType: Boolean = true,
  ) = seeder.ensureSeeded(schoolType = schoolType, lockSchoolType = lockSchoolType)

  fun observePrimarySchool(): Flow<LocalSchoolInfo?> =
    dao.observePrimarySchool().map { it?.toDomain() }

  fun observeAcademicYears(schoolId: String): Flow<List<LocalAcademicYear>> =
    dao.observeAcademicYears(schoolId).map { list -> list.map { it.toDomain() } }

  fun observeRoleProfiles(schoolId: String): Flow<List<LocalRoleProfile>> =
    dao.observeStaffProfiles(schoolId).map { list -> list.mapNotNull { it.toDomainOrNull() } }

  fun observeRecentAuditLogs(schoolId: String, limit: Int = 40): Flow<List<LocalAuditEntry>> =
    dao.observeRecentAuditLogs(schoolId, limit).map { list -> list.map { it.toDomain() } }

  suspend fun countAuditLogs(schoolId: String): Int =
    dao.countAuditLogs(schoolId)

  fun observeLatestSeedStatus(): Flow<LocalSeedStatus?> =
    dao.observeLatestSeedMetadata().map { it?.toDomain() }

  suspend fun getProfileForRole(schoolId: String, role: SchoolRole): LocalRoleProfile? =
    dao.getStaffProfileByRole(schoolId, role.name)?.toDomainOrNull()

  suspend fun getProfileById(schoolId: String, profileId: String): LocalRoleProfile? =
    dao.getStaffProfileById(schoolId, profileId)?.toDomainOrNull()

  /**
   * Persists a role-switch operational event without modifying any school records.
   */
  suspend fun recordRoleSwitch(
    schoolId: String,
    previousRole: SchoolRole,
    nextRole: SchoolRole,
    nextProfileId: String,
  ) {
    if (previousRole == nextRole) return
    insertAudit(
      schoolId = schoolId,
      actorProfileId = nextProfileId,
      actorRole = nextRole,
      module = "ROLE_SWITCHER",
      action = "SWITCH_ROLE",
      allowed = true,
      summaryAr = "تبديل الدور المحلي من «${previousRole.arabicLabel()}» إلى «${nextRole.arabicLabel()}» دون المساس ببيانات المدرسة.",
    )
  }

  suspend fun recordProfileSwitch(
    schoolId: String,
    previousProfileId: String?,
    nextProfile: LocalRoleProfile,
  ) {
    if (previousProfileId == nextProfile.id) return
    insertAudit(
      schoolId = schoolId,
      actorProfileId = nextProfile.id,
      actorRole = nextProfile.role,
      module = "ROLE_SWITCHER",
      action = "SWITCH_PROFILE",
      allowed = true,
      summaryAr = "تبديل الملف المحلي إلى «${nextProfile.displayName}» (${nextProfile.role.arabicLabel()}) دون المساس ببيانات المدرسة.",
    )
  }

  /**
   * Protected school profile update — enforced inside the Repository layer (`PRINCIPAL` only).
   */
  suspend fun updateSchoolProfile(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    newName: String,
    newDistrict: String,
  ): LocalRepositoryResult<LocalSchoolInfo> {
    val decision = authGuard.check(actorRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.UPDATE)
    if (decision is LocalAccessDecision.Denied) {
      insertAudit(
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole,
        module = SchoolModule.SCHOOL_MANAGEMENT.name,
        action = ModuleAction.UPDATE.name,
        allowed = false,
        summaryAr = decision.reasonAr,
      )
      return LocalRepositoryResult.Denied(decision)
    }

    val cleanName = newName.trim()
    val cleanDistrict = newDistrict.trim()
    if (cleanName.length < 3) {
      return LocalRepositoryResult.ValidationError("يجب أن يتكون اسم المدرسة من 3 أحرف على الأقل.")
    }
    if (cleanDistrict.length < 2) {
      return LocalRepositoryResult.ValidationError("يجب إدخال القضاء أو المنطقة بشكل صحيح.")
    }

    return runSafeDbWrite(operation = "updateSchoolProfile") {
      val existing = dao.getSchoolById(schoolId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("لم يتم العثور على المدرسة المحلية.")
      val now = nowEpochMsProvider()
      dao.updateSchoolProfile(
        schoolId = existing.id,
        name = cleanName,
        district = cleanDistrict,
        updatedAtEpochMs = now,
      )
      val updated = dao.getSchoolById(schoolId)?.toDomain()
        ?: return@runSafeDbWrite LocalRepositoryResult.Failure("تعذّرت قراءة بيانات المدرسة بعد التحديث.")
      insertAudit(
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole,
        module = SchoolModule.SCHOOL_MANAGEMENT.name,
        action = ModuleAction.UPDATE.name,
        allowed = true,
        summaryAr = "تحديث بيانات المدرسة المحلية إلى «$cleanName» ($cleanDistrict).",
      )
      LocalRepositoryResult.Success(updated)
    }
  }

  /**
   * One-time initial school type configuration (`PRINCIPAL` only).
   * Atomically locks `schoolTypeLocked = true` in SQLite so subsequent changes are rejected.
   * Normal [updateSchoolProfile] intentionally excludes `schoolType`.
   */
  suspend fun configureSchoolTypeInitial(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    schoolType: com.iraqischool.platform.local.model.SchoolType,
  ): LocalRepositoryResult<LocalSchoolInfo> {
    val decision = authGuard.check(actorRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.UPDATE)
    if (decision is LocalAccessDecision.Denied) {
      insertAudit(
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole,
        module = SchoolModule.SCHOOL_MANAGEMENT.name,
        action = "CONFIGURE_SCHOOL_TYPE",
        allowed = false,
        summaryAr = decision.reasonAr,
      )
      return LocalRepositoryResult.Denied(decision)
    }

    return runSafeDbWrite(operation = "configureSchoolTypeInitial") {
      val existing = dao.getSchoolById(schoolId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("لم يتم العثور على المدرسة المحلية.")
      if (existing.schoolTypeLocked) {
        val reason = "نوع المدرسة مقفول بعد التأسيس ولا يمكن تغييره من هذا المسار."
        insertAudit(
          schoolId = schoolId,
          actorProfileId = actorProfileId,
          actorRole = actorRole,
          module = SchoolModule.SCHOOL_MANAGEMENT.name,
          action = "CONFIGURE_SCHOOL_TYPE_LOCKED",
          allowed = false,
          summaryAr = reason,
        )
        return@runSafeDbWrite LocalRepositoryResult.ValidationError(reason)
      }
      val now = nowEpochMsProvider()
      val updatedRows = dao.configureSchoolTypeLocked(
        schoolId = existing.id,
        schoolType = schoolType.name,
        configuredAtEpochMs = now,
        updatedAtEpochMs = now,
      )
      if (updatedRows == 0) {
        val reason = "تعذّر تهيئة نوع المدرسة لأن الإعداد مقفول مسبقاً."
        insertAudit(
          schoolId = schoolId,
          actorProfileId = actorProfileId,
          actorRole = actorRole,
          module = SchoolModule.SCHOOL_MANAGEMENT.name,
          action = "CONFIGURE_SCHOOL_TYPE_LOCKED",
          allowed = false,
          summaryAr = reason,
        )
        return@runSafeDbWrite LocalRepositoryResult.ValidationError(reason)
      }
      val updated = dao.getSchoolById(schoolId)?.toDomain()
        ?: return@runSafeDbWrite LocalRepositoryResult.Failure("تعذّرت قراءة بيانات المدرسة بعد تهيئة النوع.")
      insertAudit(
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole,
        module = SchoolModule.SCHOOL_MANAGEMENT.name,
        action = "CONFIGURE_SCHOOL_TYPE",
        allowed = true,
        summaryAr = "تم تحديد نوع المدرسة إلى «${schoolType.labelAr}» وقفله بعد التأسيس.",
      )
      LocalRepositoryResult.Success(updated)
    }
  }

  /**
   * Protected academic year creation — enforced inside the Repository layer (`PRINCIPAL` only).
   */
  suspend fun addAcademicYear(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    label: String,
    startDateIso: String,
    endDateIso: String,
  ): LocalRepositoryResult<LocalAcademicYear> {
    val decision = authGuard.check(actorRole, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.CREATE)
    if (decision is LocalAccessDecision.Denied) {
      insertAudit(
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole,
        module = SchoolModule.SCHOOL_MANAGEMENT.name,
        action = ModuleAction.CREATE.name,
        allowed = false,
        summaryAr = decision.reasonAr,
      )
      return LocalRepositoryResult.Denied(decision)
    }

    val cleanLabel = label.trim()
    if (!ACADEMIC_YEAR_REGEX.matches(cleanLabel)) {
      return LocalRepositoryResult.ValidationError("صيغة العام الدراسي يجب أن تكون مثل: 2026-2027")
    }
    val cleanStart = startDateIso.trim()
    val cleanEnd = endDateIso.trim()
    if (!LocalDateValidator.isValidIsoDate(cleanStart) || !LocalDateValidator.isValidIsoDate(cleanEnd)) {
      return LocalRepositoryResult.ValidationError("يرجى تحديد تاريخَي البداية والنهاية بصيغة صالحة (YYYY-MM-DD).")
    }
    if (cleanStart >= cleanEnd) {
      return LocalRepositoryResult.ValidationError("تاريخ نهاية العام الدراسي يجب أن يكون بعد تاريخ البداية.")
    }

    val now = nowEpochMsProvider()
    val entity = LocalAcademicYearEntity(
      id = "year_${idGenerator()}",
      schoolId = schoolId,
      label = cleanLabel,
      startDateIso = cleanStart,
      endDateIso = cleanEnd,
      isCurrent = false,
      isArchived = false,
      createdAtEpochMs = now,
    )
    return runSafeDbWrite(
      operation = "addAcademicYear",
      onConstraint = {
        LocalRepositoryResult.ValidationError("العام الدراسي «$cleanLabel» موجود مسبقاً في قاعدة البيانات.")
      },
    ) {
      dao.insertAcademicYear(entity)
      insertAudit(
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole,
        module = SchoolModule.SCHOOL_MANAGEMENT.name,
        action = ModuleAction.CREATE.name,
        allowed = true,
        summaryAr = "إضافة عام دراسي محلي جديد: $cleanLabel.",
      )
      LocalRepositoryResult.Success(entity.toDomain())
    }
  }

  /**
   * Repository-level access guard verification for protected modules (used in P2.1 to prove
   * real Repository enforcement before P2.2–P2.6 full screens are built).
   */
  suspend fun verifyProtectedAccess(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    module: SchoolModule,
    action: ModuleAction,
  ): LocalRepositoryResult<String> {
    val decision = authGuard.check(actorRole, module, action)
    return when (decision) {
      LocalAccessDecision.Allowed -> {
        val message = "مسموح: الدور «${actorRole.arabicLabel()}» مخوّل للوصول إلى «${module.titleAr}» (${action.arabicLabel()})."
        insertAudit(
          schoolId = schoolId,
          actorProfileId = actorProfileId,
          actorRole = actorRole,
          module = module.name,
          action = action.name,
          allowed = true,
          summaryAr = message,
        )
        LocalRepositoryResult.Success(message)
      }
      is LocalAccessDecision.Denied -> {
        insertAudit(
          schoolId = schoolId,
          actorProfileId = actorProfileId,
          actorRole = actorRole,
          module = module.name,
          action = action.name,
          allowed = false,
          summaryAr = decision.reasonAr,
        )
        LocalRepositoryResult.Denied(decision)
      }
    }
  }

  private suspend fun insertAudit(
    schoolId: String,
    actorProfileId: String,
    actorRole: SchoolRole,
    module: String,
    action: String,
    allowed: Boolean,
    summaryAr: String,
  ) {
    safeAuditWrite(operation = "audit:$module:$action") {
      dao.insertAuditLog(
        LocalAuditLogEntity(
          id = "audit_${idGenerator()}",
          schoolId = schoolId,
          actorProfileId = actorProfileId,
          actorRole = actorRole.name,
          module = module,
          action = action,
          allowed = allowed,
          summaryAr = summaryAr,
          createdAtEpochMs = nowEpochMsProvider(),
        )
      )
    }
  }

  private fun LocalSchoolEntity.toDomain() = LocalSchoolInfo(
    id = id,
    code = code,
    name = name,
    governorate = governorate,
    district = district,
    educationDirectorate = educationDirectorate,
    stageType = stageType,
    principalDisplayName = principalDisplayName,
    isDemoData = isDemoData,
    seedVersion = seedVersion,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    schoolType = com.iraqischool.platform.local.model.SchoolType.fromWireValue(schoolType)
      ?: com.iraqischool.platform.local.model.SchoolType.GOVERNMENT,
    schoolTypeLocked = schoolTypeLocked,
    schoolTypeConfiguredAtEpochMs = schoolTypeConfiguredAtEpochMs,
  )

  private fun LocalAcademicYearEntity.toDomain() = LocalAcademicYear(
    id = id,
    schoolId = schoolId,
    label = label,
    startDateIso = startDateIso,
    endDateIso = endDateIso,
    isCurrent = isCurrent,
    isArchived = isArchived,
    createdAtEpochMs = createdAtEpochMs,
  )

  private fun LocalStaffProfileEntity.toDomainOrNull(): LocalRoleProfile? {
    val parsedRole = SchoolRole.fromWireValue(roleName) ?: return null
    return LocalRoleProfile(
      id = id,
      schoolId = schoolId,
      role = parsedRole,
      displayName = displayName,
      jobTitleAr = jobTitleAr,
      isActive = isActive,
      isDemoData = isDemoData,
    )
  }

  private fun LocalAuditLogEntity.toDomain() = LocalAuditEntry(
    id = id,
    schoolId = schoolId,
    actorProfileId = actorProfileId,
    actorRole = SchoolRole.fromWireValue(actorRole) ?: SchoolRole.TEACHER,
    module = module,
    action = action,
    allowed = allowed,
    summaryAr = summaryAr,
    createdAtEpochMs = createdAtEpochMs,
  )

  private fun LocalSeedMetadataEntity.toDomain() = LocalSeedStatus(
    seedKey = seedKey,
    schoolId = schoolId,
    seedRevision = seedRevision,
    seededAtEpochMs = seededAtEpochMs,
  )

  private fun ModuleAction.arabicLabel(): String = when (this) {
    ModuleAction.VIEW -> "عرض"
    ModuleAction.CREATE -> "إنشاء"
    ModuleAction.UPDATE -> "تعديل"
    ModuleAction.ARCHIVE -> "أرشفة"
    ModuleAction.DELETE -> "حذف"
    ModuleAction.APPROVE_LOCK -> "اعتماد وقفل"
    ModuleAction.EXPORT -> "تصدير"
  }

  companion object {
    private val ACADEMIC_YEAR_REGEX = Regex("""^\d{4}-\d{4}$""")
  }
}
