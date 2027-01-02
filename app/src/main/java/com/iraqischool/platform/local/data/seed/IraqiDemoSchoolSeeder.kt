package com.iraqischool.platform.local.data.seed

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalSchoolEntity
import com.iraqischool.platform.local.data.db.LocalSeedMetadataEntity
import com.iraqischool.platform.local.data.db.LocalStaffProfileEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SeedExecutionResult(
  val insertedNow: Boolean,
  val schoolId: String,
  val defaultPrincipalProfileId: String,
)

/**
 * Idempotent one-time seeder creating ONE virtual Iraqi school with purely synthetic demo data.
 *
 * Guarantees:
 * - Contains ZERO real student, parent, or employee data.
 * - Protected by BOTH a coroutine [Mutex] and Room's atomic `@Transaction` check on
 *   `local_seed_metadata` so concurrent or repeated invocations insert exactly once.
 */
class IraqiDemoSchoolSeeder(
  private val dao: LocalSchoolDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  private val seedMutex = Mutex()

  suspend fun ensureSeeded(
    schoolType: com.iraqischool.platform.local.model.SchoolType = com.iraqischool.platform.local.model.SchoolType.PRIVATE,
    lockSchoolType: Boolean = true,
  ): SeedExecutionResult = seedMutex.withLock {
    val now = nowEpochMsProvider()
    val seedMeta = LocalSeedMetadataEntity(
      seedKey = SEED_KEY_V1,
      schoolId = DEMO_SCHOOL_ID,
      seedRevision = SEED_REVISION,
      seededAtEpochMs = now,
    )
    val school = LocalSchoolEntity(
      id = DEMO_SCHOOL_ID,
      code = DEMO_SCHOOL_CODE,
      name = "مدرسة النهرين النموذجية (تجريبية)",
      governorate = "بغداد",
      district = "الكرخ الثانية",
      educationDirectorate = "تربية الكرخ الثانية (بيانات افتراضية)",
      stageType = SchoolStageType.MIXED.name,
      principalDisplayName = "د. خالد الوائلي (تجريبي)",
      isDemoData = true,
      seedVersion = SEED_REVISION,
      createdAtEpochMs = now,
      updatedAtEpochMs = now,
      schoolType = schoolType.name,
      schoolTypeLocked = lockSchoolType,
      schoolTypeConfiguredAtEpochMs = if (lockSchoolType) now else null,
    )
    val yearWindow = DemoSeedDates.currentIraqiAcademicYear(DemoSeedDates.todayIso(now))
    val academicYear = LocalAcademicYearEntity(
      id = DEMO_YEAR_ID,
      schoolId = DEMO_SCHOOL_ID,
      label = yearWindow.label,
      startDateIso = yearWindow.startDateIso,
      endDateIso = yearWindow.endDateIso,
      isCurrent = true,
      isArchived = false,
      createdAtEpochMs = now,
    )
    val profiles = buildSyntheticProfiles(now)
    val initialLog = LocalAuditLogEntity(
      id = "audit_seed_initial_v1",
      schoolId = DEMO_SCHOOL_ID,
      actorProfileId = PRINCIPAL_PROFILE_ID,
      actorRole = SchoolRole.PRINCIPAL.name,
      module = "FOUNDATION",
      action = "SEED_SCHOOL",
      allowed = true,
      summaryAr = "تم إنشاء المدرسة العراقية الافتراضية (تجريبية) و6 أدوار محلية مرة واحدة.",
      createdAtEpochMs = now,
    )

    val inserted = dao.seedInitialSchoolIfAbsent(
      seedMeta = seedMeta,
      school = school,
      academicYear = academicYear,
      profiles = profiles,
      initialAuditLog = initialLog,
    )
    SeedExecutionResult(
      insertedNow = inserted,
      schoolId = DEMO_SCHOOL_ID,
      defaultPrincipalProfileId = PRINCIPAL_PROFILE_ID,
    )
  }

  private fun buildSyntheticProfiles(now: Long): List<LocalStaffProfileEntity> = listOf(
    LocalStaffProfileEntity(
      id = PRINCIPAL_PROFILE_ID,
      schoolId = DEMO_SCHOOL_ID,
      roleName = SchoolRole.PRINCIPAL.name,
      displayName = "د. خالد الوائلي (تجريبي)",
      jobTitleAr = "مدير المدرسة",
      isActive = true,
      isDemoData = true,
      createdAtEpochMs = now,
      updatedAtEpochMs = now + 1,
    ),
    LocalStaffProfileEntity(
      id = "profile_demo_vice_principal",
      schoolId = DEMO_SCHOOL_ID,
      roleName = SchoolRole.VICE_PRINCIPAL.name,
      displayName = "أ. سارة العامري (تجريبي)",
      jobTitleAr = "معاون المدير للشؤون العلمية",
      isActive = true,
      isDemoData = true,
      createdAtEpochMs = now + 2,
      updatedAtEpochMs = now + 2,
    ),
    LocalStaffProfileEntity(
      id = "profile_demo_teacher",
      schoolId = DEMO_SCHOOL_ID,
      roleName = SchoolRole.TEACHER.name,
      displayName = "أ. علي الحسيني (تجريبي)",
      jobTitleAr = "مدرس رياضيات",
      isActive = true,
      isDemoData = true,
      createdAtEpochMs = now + 3,
      updatedAtEpochMs = now + 3,
    ),
    LocalStaffProfileEntity(
      id = "profile_demo_admin_staff",
      schoolId = DEMO_SCHOOL_ID,
      roleName = SchoolRole.ADMIN_STAFF.name,
      displayName = "نور محمود (تجريبي)",
      jobTitleAr = "موظفة إدارية وشؤون طلبة",
      isActive = true,
      isDemoData = true,
      createdAtEpochMs = now + 4,
      updatedAtEpochMs = now + 4,
    ),
    LocalStaffProfileEntity(
      id = "profile_demo_accountant",
      schoolId = DEMO_SCHOOL_ID,
      roleName = SchoolRole.ACCOUNTANT.name,
      displayName = "حسن الجبوري (تجريبي)",
      jobTitleAr = "محاسب مالي",
      isActive = true,
      isDemoData = true,
      createdAtEpochMs = now + 5,
      updatedAtEpochMs = now + 5,
    ),
    LocalStaffProfileEntity(
      id = "profile_demo_tech_admin",
      schoolId = DEMO_SCHOOL_ID,
      roleName = SchoolRole.TECH_ADMIN.name,
      displayName = "مصطفى الكرخي (تجريبي)",
      jobTitleAr = "مسؤول تقني (نطاق المدرسة)",
      isActive = true,
      isDemoData = true,
      createdAtEpochMs = now + 6,
      updatedAtEpochMs = now + 6,
    ),
  )

  companion object {
    const val SEED_KEY_V1 = "iraqi_demo_school_seed_v1"
    const val SEED_REVISION = 1
    const val DEMO_SCHOOL_ID = "school_demo_iraq_001"
    const val DEMO_SCHOOL_CODE = "IRQ-DEMO-001"
    const val DEMO_YEAR_ID = "year_demo_2025_2026"
    const val PRINCIPAL_PROFILE_ID = "profile_demo_principal"
    const val VICE_PRINCIPAL_PROFILE_ID = "profile_demo_vice_principal"
    const val TEACHER_PROFILE_ID = "profile_demo_teacher"
  }
}
