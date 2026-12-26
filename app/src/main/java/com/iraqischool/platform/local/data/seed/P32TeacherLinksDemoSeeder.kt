package com.iraqischool.platform.local.data.seed

import androidx.room.withTransaction
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSeedMetadataEntity
import com.iraqischool.platform.local.data.db.LocalStaffProfileEntity
import com.iraqischool.platform.local.data.db.LocalStaffTeacherLinkEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class P32SeedResult(
  val createdProfiles: Int,
  val createdLinks: Int,
  val completed: Boolean,
)

/**
 * Idempotent P3.2.1 demo seeder creating:
 * 1. Explicit link: `profile_demo_teacher` <-> `tchr_demo_01`
 * 2. Second synthetic teacher profile: `profile_demo_teacher_2` + explicit link <-> `tchr_demo_02`
 *
 * Strict safety guarantees:
 * - ZERO speculative matching by `displayName` or `fullName`.
 * - NEVER links `tchr_demo_03` (`ON_LEAVE`) or `tchr_demo_04`.
 * - On partial data (missing/archived/wrong-school/wrong-role records), skips invalid links cleanly
 *   and never writes a premature completion marker so a later run can finish safely.
 * - Protected by BOTH a coroutine [Mutex] and a Room `withTransaction` atomic block.
 */
class P32TeacherLinksDemoSeeder(
  private val database: LocalSchoolDatabase,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  private val mutex = Mutex()

  suspend fun ensureSeeded(schoolId: String): P32SeedResult = mutex.withLock {
    database.withTransaction {
      val schoolDao = database.localSchoolDao()
      val teacherDao = database.teacherDao()

      if (schoolDao.getSeedMetadata(SEED_KEY_P32_V1) != null) {
        return@withTransaction P32SeedResult(createdProfiles = 0, createdLinks = 0, completed = true)
      }

      if (schoolDao.getSchoolById(schoolId) == null) {
        return@withTransaction P32SeedResult(createdProfiles = 0, createdLinks = 0, completed = false)
      }

      val now = nowEpochMsProvider()
      val principalProfile = schoolDao.getStaffProfileById(schoolId, IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID)
        ?.takeIf { it.isActive && it.roleName == SchoolRole.PRINCIPAL.name }
      val linkedById = principalProfile?.id

      var createdProfiles = 0
      var createdLinks = 0

      // 1. Explicit link: profile_demo_teacher <-> tchr_demo_01
      val teacher1LinkReady = ensureExplicitTeacherLink(
        schoolId = schoolId,
        profileId = TEACHER_1_PROFILE_ID,
        teacherId = TEACHER_1_ID,
        linkedByProfileId = linkedById,
        now = now,
      )
      if (teacher1LinkReady.createdLink) createdLinks++

      // 2. Second synthetic demo teacher profile + explicit link: profile_demo_teacher_2 <-> tchr_demo_02
      val teacher2 = teacherDao.getTeacherByIdAnySchool(TEACHER_2_ID)
      val teacher2Valid = teacher2 != null && teacher2.schoolId == schoolId && !teacher2.isArchived
      val existingLinkForTeacher2 = schoolDao.getTeacherLinkByTeacherIdAnySchool(TEACHER_2_ID)

      var teacher2LinkReady = false
      if (teacher2Valid && (existingLinkForTeacher2 == null || existingLinkForTeacher2.profileId == TEACHER_2_PROFILE_ID)) {
        val existingProfile2 = schoolDao.getStaffProfileByIdAnySchool(TEACHER_2_PROFILE_ID)
        if (existingProfile2 == null) {
          schoolDao.insertStaffProfile(
            LocalStaffProfileEntity(
              id = TEACHER_2_PROFILE_ID,
              schoolId = schoolId,
              roleName = SchoolRole.TEACHER.name,
              displayName = "أ. زينب التميمي (تجريبي)",
              jobTitleAr = "معلمة اللغة العربية",
              isActive = true,
              isDemoData = true,
              createdAtEpochMs = now,
              updatedAtEpochMs = now,
            ),
          )
          createdProfiles++
        }

        val link2Result = ensureExplicitTeacherLink(
          schoolId = schoolId,
          profileId = TEACHER_2_PROFILE_ID,
          teacherId = TEACHER_2_ID,
          linkedByProfileId = linkedById,
          now = now + 1,
        )
        if (link2Result.createdLink) createdLinks++
        teacher2LinkReady = link2Result.linkedCorrectly
      }

      val completed = teacher1LinkReady.linkedCorrectly && teacher2LinkReady
      if (completed) {
        schoolDao.insertSeedMetadata(
          LocalSeedMetadataEntity(
            seedKey = SEED_KEY_P32_V1,
            schoolId = schoolId,
            seedRevision = SEED_REVISION,
            seededAtEpochMs = now,
          ),
        )
        schoolDao.insertAuditLog(
          LocalAuditLogEntity(
            id = "audit_seed_p32_v1",
            schoolId = schoolId,
            actorProfileId = linkedById ?: TEACHER_1_PROFILE_ID,
            actorRole = if (linkedById != null) SchoolRole.PRINCIPAL.name else SchoolRole.TEACHER.name,
            module = "TEACHER_IDENTITY",
            action = "SEED_TEACHER_LINKS",
            allowed = true,
            summaryAr = "تم ربط ملفَّي المعلمين التجريبيين الصريحَين (profile_demo_teacher ↔ tchr_demo_01، profile_demo_teacher_2 ↔ tchr_demo_02) دون ربط تلقائي لبقية المعلمين.",
            createdAtEpochMs = now,
          ),
        )
      }

      P32SeedResult(
        createdProfiles = createdProfiles,
        createdLinks = createdLinks,
        completed = completed,
      )
    }
  }

  private data class LinkStepOutcome(
    val createdLink: Boolean,
    val linkedCorrectly: Boolean,
  )

  private suspend fun ensureExplicitTeacherLink(
    schoolId: String,
    profileId: String,
    teacherId: String,
    linkedByProfileId: String?,
    now: Long,
  ): LinkStepOutcome {
    val schoolDao = database.localSchoolDao()
    val teacherDao = database.teacherDao()

    val profile = schoolDao.getStaffProfileByIdAnySchool(profileId) ?: return LinkStepOutcome(false, false)
    if (profile.schoolId != schoolId || !profile.isActive || profile.roleName != SchoolRole.TEACHER.name) {
      return LinkStepOutcome(false, false)
    }

    val teacher = teacherDao.getTeacherByIdAnySchool(teacherId) ?: return LinkStepOutcome(false, false)
    if (teacher.schoolId != schoolId || teacher.isArchived) {
      return LinkStepOutcome(false, false)
    }

    val existingByProfile = schoolDao.getTeacherLinkByProfileIdAnySchool(profileId)
    if (existingByProfile != null) {
      val exactMatch = existingByProfile.schoolId == schoolId && existingByProfile.teacherId == teacherId
      return LinkStepOutcome(createdLink = false, linkedCorrectly = exactMatch)
    }

    val existingByTeacher = schoolDao.getTeacherLinkByTeacherIdAnySchool(teacherId)
    if (existingByTeacher != null) {
      return LinkStepOutcome(createdLink = false, linkedCorrectly = false)
    }

    schoolDao.insertTeacherLink(
      LocalStaffTeacherLinkEntity(
        profileId = profileId,
        schoolId = schoolId,
        teacherId = teacherId,
        linkedByProfileId = linkedByProfileId,
        linkedAtEpochMs = now,
      ),
    )
    return LinkStepOutcome(createdLink = true, linkedCorrectly = true)
  }

  companion object {
    const val SEED_KEY_P32_V1 = "iraqi_demo_p32_teacher_links_v1"
    const val SEED_REVISION = 1
    const val TEACHER_1_PROFILE_ID = "profile_demo_teacher"
    const val TEACHER_1_ID = "tchr_demo_01"
    const val TEACHER_2_PROFILE_ID = "profile_demo_teacher_2"
    const val TEACHER_2_ID = "tchr_demo_02"
  }
}
