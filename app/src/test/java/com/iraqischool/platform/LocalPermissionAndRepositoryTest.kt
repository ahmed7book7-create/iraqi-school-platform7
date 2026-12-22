package com.iraqischool.platform

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.session.LocalSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalPermissionAndRepositoryTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var db: LocalSchoolDatabase? = null
  private var scope: CoroutineScope? = null

  @After
  fun tearDown() {
    db?.close()
    scope?.cancel()
  }

  private fun setupEnv(): Triple<LocalSchoolFoundationRepository, LocalSessionManager, LocalSchoolDatabase> {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val repo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), IraqiDemoSchoolSeeder(localDb.localSchoolDao()))
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "local_session_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    return Triple(repo, sessionManager, localDb)
  }

  @Test
  fun `financial module is strictly restricted to PRINCIPAL and ACCOUNTANT across all 6 roles`() {
    SchoolRole.entries.forEach { role ->
      val expectedAllowed = role == SchoolRole.PRINCIPAL || role == SchoolRole.ACCOUNTANT
      assertEquals(
        "Finance VIEW access mismatch for $role",
        expectedAllowed,
        LocalPermissionPolicy.isAllowed(role, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.VIEW),
      )
      assertEquals(
        "Finance CREATE access mismatch for $role",
        expectedAllowed,
        LocalPermissionPolicy.isAllowed(role, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE),
      )
    }
  }

  @Test
  fun `TECH_ADMIN is strictly blocked from finance and grade approval`() {
    assertFalse(LocalPermissionPolicy.canViewModule(SchoolRole.TECH_ADMIN, SchoolModule.FINANCIAL_MANAGEMENT))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.TECH_ADMIN, SchoolModule.GRADES_EXAMS, ModuleAction.APPROVE_LOCK))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.TECH_ADMIN, SchoolModule.GRADES_EXAMS, ModuleAction.UPDATE))
    assertFalse(LocalPermissionPolicy.isAllowed(SchoolRole.TECH_ADMIN, SchoolModule.SCHOOL_MANAGEMENT, ModuleAction.UPDATE))
  }

  @Test
  fun `repository enforces RBAC on protected mutations and logs denials to audit table`() = runBlocking {
    val (repo, _, localDb) = setupEnv()
    val seed = repo.ensureDemoSchoolSeeded()

    // Non-principal attempts to edit school profile -> DENIED inside Repository
    val unauthorizedRoles = listOf(
      SchoolRole.VICE_PRINCIPAL,
      SchoolRole.TEACHER,
      SchoolRole.ADMIN_STAFF,
      SchoolRole.ACCOUNTANT,
      SchoolRole.TECH_ADMIN,
    )
    for (role in unauthorizedRoles) {
      val result = repo.updateSchoolProfile(
        schoolId = seed.schoolId,
        actorRole = role,
        actorProfileId = "profile_${role.name.lowercase()}",
        newName = "محاولة غير مخولة",
        newDistrict = "منطقة",
      )
      assertTrue("Role $role must be denied school update", result is LocalRepositoryResult.Denied)
    }

    // Verify school name remained unchanged
    assertEquals(
      "مدرسة النهرين النموذجية (تجريبية)",
      localDb.localSchoolDao().getSchoolById(seed.schoolId)!!.name,
    )

    // Verify TECH_ADMIN denied Finance in Repository
    val techFinance = repo.verifyProtectedAccess(
      schoolId = seed.schoolId,
      actorRole = SchoolRole.TECH_ADMIN,
      actorProfileId = "profile_tech",
      module = SchoolModule.FINANCIAL_MANAGEMENT,
      action = ModuleAction.VIEW,
    )
    assertTrue(techFinance is LocalRepositoryResult.Denied)
    assertTrue(
      (techFinance as LocalRepositoryResult.Denied).decision.reasonAr.contains("محصورة"),
    )

    // Verify ACCOUNTANT allowed Finance in Repository
    val accFinance = repo.verifyProtectedAccess(
      schoolId = seed.schoolId,
      actorRole = SchoolRole.ACCOUNTANT,
      actorProfileId = "profile_accountant",
      module = SchoolModule.FINANCIAL_MANAGEMENT,
      action = ModuleAction.VIEW,
    )
    assertTrue(accFinance is LocalRepositoryResult.Success)

    // Verify duplicate academic year rejected cleanly
    val add1 = repo.addAcademicYear(
      schoolId = seed.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = seed.defaultPrincipalProfileId,
      label = "2026-2027",
      startDateIso = "2026-09-20",
      endDateIso = "2027-06-15",
    )
    assertTrue(add1 is LocalRepositoryResult.Success)
    val dup = repo.addAcademicYear(
      schoolId = seed.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = seed.defaultPrincipalProfileId,
      label = "2026-2027",
      startDateIso = "2026-09-20",
      endDateIso = "2027-06-15",
    )
    assertTrue(dup is LocalRepositoryResult.ValidationError)

    // Verify unauthorized audit denials were persisted
    val logs = localDb.localSchoolDao().observeRecentAuditLogs(seed.schoolId, limit = 50).first()
    assertTrue(logs.count { !it.allowed } >= 6)
  }

  @Test
  fun `switching across all 6 local roles never wipes or modifies school records`() = runBlocking {
    val (repo, sessionManager, localDb) = setupEnv()
    val seed = repo.ensureDemoSchoolSeeded()
    sessionManager.initializeIfMissing(seed.schoolId, seed.defaultPrincipalProfileId)

    val addedYear = repo.addAcademicYear(
      schoolId = seed.schoolId,
      actorRole = SchoolRole.PRINCIPAL,
      actorProfileId = seed.defaultPrincipalProfileId,
      label = "2027-2028",
      startDateIso = "2027-09-20",
      endDateIso = "2028-06-15",
    )
    assertTrue(addedYear is LocalRepositoryResult.Success)

    var prev = SchoolRole.PRINCIPAL
    for (role in SchoolRole.entries) {
      val profile = repo.getProfileForRole(seed.schoolId, role)!!
      sessionManager.switchRole(role, profile.id, seed.schoolId)
      repo.recordRoleSwitch(seed.schoolId, prev, role, profile.id)
      prev = role
    }

    assertEquals(1, localDb.localSchoolDao().countSchools())
    assertEquals(6, localDb.localSchoolDao().countStaffProfiles(seed.schoolId))
    assertEquals(2, localDb.localSchoolDao().observeAcademicYears(seed.schoolId).first().size)
    assertEquals(SchoolRole.TECH_ADMIN, sessionManager.currentSession().activeRole)
    assertEquals(
      "وضع محلي تجريبي — ليس مصادقة خادمية آمنة",
      LocalSessionManager.DEMO_MODE_DISCLAIMER_AR,
    )
  }
}
