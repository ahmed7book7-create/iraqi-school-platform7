package com.iraqischool.platform

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.model.LocalAuditEntry
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.LocalSchoolInfo
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.session.LocalSessionSnapshot
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalFoundationViewModel
import com.iraqischool.platform.local.ui.OverflowAction
import com.iraqischool.platform.local.ui.PrimaryNavTarget
import com.iraqischool.platform.local.ui.RoleWorkspaceConfig
import com.iraqischool.platform.local.ui.SystemWorkspaceSection
import com.iraqischool.platform.local.ui.audit.AuditAccessPolicy
import com.iraqischool.platform.local.ui.audit.AuditDateRangeFilter
import com.iraqischool.platform.local.ui.audit.AuditDisplayMapper
import com.iraqischool.platform.local.ui.audit.AuditFilterCriteria
import com.iraqischool.platform.local.ui.audit.AuditOutcomeFilter
import com.iraqischool.platform.local.ui.audit.AuditSector
import com.iraqischool.platform.local.ui.screens.LocalAuditSystemTab
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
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
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CentralAuditExperienceTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val sampleSchool = LocalSchoolInfo(
    id = "school_audit_test",
    code = "IRQ-AUD-01",
    name = "مدرسة بغداد النموذجية",
    governorate = "بغداد",
    district = "الكرخ",
    educationDirectorate = "تربية الكرخ",
    stageType = "ابتدائية",
    principalDisplayName = "أ. كاظم حسن",
    isDemoData = true,
    seedVersion = 1,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L,
  )

  private val sampleProfiles = listOf(
    LocalRoleProfile(
      id = "profile_demo_principal",
      schoolId = sampleSchool.id,
      role = SchoolRole.PRINCIPAL,
      displayName = "أ. كاظم حسن",
      jobTitleAr = "مدير المدرسة",
      isActive = true,
      isDemoData = true,
    ),
    LocalRoleProfile(
      id = "profile_demo_teacher",
      schoolId = sampleSchool.id,
      role = SchoolRole.TEACHER,
      displayName = "أ. سارة كريم",
      jobTitleAr = "معلمة رياضيات",
      isActive = true,
      isDemoData = true,
    ),
    LocalRoleProfile(
      id = "profile_demo_teacher_2",
      schoolId = sampleSchool.id,
      role = SchoolRole.TEACHER,
      displayName = "أ. محمد جاسم",
      jobTitleAr = "معلم علوم",
      isActive = true,
      isDemoData = true,
    ),
  )

  private fun nowMs(): Long = Calendar.getInstance().apply {
    set(2027, Calendar.JANUARY, 2, 12, 0, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis

  private fun daysAgoMs(base: Long, daysAgo: Int): Long = Calendar.getInstance().apply {
    timeInMillis = base
    add(Calendar.DAY_OF_YEAR, -daysAgo)
  }.timeInMillis

  private fun auditEntry(
    id: String,
    actorProfileId: String = "profile_demo_principal",
    actorRole: SchoolRole = SchoolRole.PRINCIPAL,
    module: String = "GRADES_EXAMS",
    action: String = "APPROVE_LOCK_EXAM",
    allowed: Boolean = true,
    summaryAr: String = "اعتماد وقفل درجات امتحان الرياضيات.",
    createdAtEpochMs: Long = nowMs(),
  ) = LocalAuditEntry(
    id = id,
    schoolId = sampleSchool.id,
    actorProfileId = actorProfileId,
    actorRole = actorRole,
    module = module,
    action = action,
    allowed = allowed,
    summaryAr = summaryAr,
    createdAtEpochMs = createdAtEpochMs,
  )

  // 1. Translation of known & unknown module and action keys
  @Test
  fun `AuditDisplayMapper translates known keys and hides unknown raw keys`() {
    assertEquals("المالية", AuditDisplayMapper.translateModule("FINANCIAL_MANAGEMENT"))
    assertEquals("الدرجات والامتحانات", AuditDisplayMapper.translateModule("GRADES_EXAMS"))
    assertEquals("تبديل الأدوار", AuditDisplayMapper.translateModule("ROLE_SWITCHER"))
    assertEquals("التهيئة التجريبية", AuditDisplayMapper.translateModule("P25_FOUNDATION"))
    assertEquals("عمليات أخرى", AuditDisplayMapper.translateModule("TOTALLY_UNKNOWN_MODULE_XYZ"))

    assertEquals("اعتماد وقفل امتحان", AuditDisplayMapper.translateAction("APPROVE_LOCK_EXAM"))
    assertEquals("منع حذف سند مالي", AuditDisplayMapper.translateAction("DELETE_VOUCHER_BLOCKED"))
    assertEquals("رفض نطاق المعلم (تعديل درجة)", AuditDisplayMapper.translateAction("TEACHER_SCOPE_DENIED_UPDATE_GRADE"))
    assertEquals("منع إجراء وفق نوع المدرسة", AuditDisplayMapper.translateAction("CUSTOM_OP_BLOCKED_BY_SCHOOL_TYPE"))
    assertEquals("تهيئة بيانات تجريبية", AuditDisplayMapper.translateAction("SEED_FUTURE_MODULE"))

    val unknownAction = AuditDisplayMapper.translateAction("SECRET_INTERNAL_CODE_99")
    assertEquals(AuditDisplayMapper.UNKNOWN_ACTION_LABEL_AR, unknownAction)
    assertFalse(unknownAction.contains("SECRET_INTERNAL_CODE_99"))
  }

  // 2. Dynamic actor name resolution and honest fallback
  @Test
  fun `AuditDisplayMapper resolves actor dynamically and falls back honestly when missing`() {
    val profilesById = sampleProfiles.associateBy { it.id }

    val resolved = AuditDisplayMapper.resolveActor(
      actorProfileId = "profile_demo_teacher_2",
      actorRole = SchoolRole.TEACHER,
      profilesById = profilesById,
    )
    assertTrue(resolved.isNameResolved)
    assertEquals("أ. محمد جاسم", resolved.nameAr)
    assertEquals(AuditDisplayMapper.DYNAMIC_ACTOR_NOTE_AR, resolved.noteAr)
    assertTrue(resolved.noteAr.contains("وليس لقطة تاريخية"))

    val missing = AuditDisplayMapper.resolveActor(
      actorProfileId = "deleted_profile_xyz",
      actorRole = SchoolRole.ACCOUNTANT,
      profilesById = profilesById,
    )
    assertFalse(missing.isNameResolved)
    assertEquals(AuditDisplayMapper.ACTOR_NAME_UNAVAILABLE_LABEL_AR, missing.nameAr)
    assertEquals(AuditDisplayMapper.MISSING_ACTOR_NOTE_AR, missing.noteAr)
    assertFalse(missing.nameAr.contains("deleted_profile_xyz"))
  }

  // 3 & 4. Arabic search + outcome, sector, role, date range filters
  @Test
  fun `AuditDisplayMapper filters locally by Arabic search, outcome, sector, role, and date range`() {
    val baseNow = nowMs()
    val entries = listOf(
      auditEntry(
        id = "a1",
        actorProfileId = "profile_demo_principal",
        actorRole = SchoolRole.PRINCIPAL,
        module = "GRADES_EXAMS",
        action = "APPROVE_LOCK_EXAM",
        allowed = true,
        summaryAr = "اعتماد وقفل امتحان الإدارة والأنشطة.",
        createdAtEpochMs = baseNow,
      ),
      auditEntry(
        id = "a2",
        actorProfileId = "profile_demo_teacher",
        actorRole = SchoolRole.TEACHER,
        module = "FINANCIAL_MANAGEMENT",
        action = "DELETE_VOUCHER_BLOCKED",
        allowed = false,
        summaryAr = "منع حذف السند VCH-2026-009 للمحافظة على الأثر المحاسبي.",
        createdAtEpochMs = daysAgoMs(baseNow, 3),
      ),
      auditEntry(
        id = "a3",
        actorProfileId = "profile_demo_teacher_2",
        actorRole = SchoolRole.TEACHER,
        module = "STUDENT_MANAGEMENT",
        action = "UPDATE_STUDENT",
        allowed = true,
        summaryAr = "تعديل بيانات الطالبة زينب علي.",
        createdAtEpochMs = daysAgoMs(baseNow, 20),
      ),
      auditEntry(
        id = "a4",
        actorProfileId = "profile_demo_principal",
        actorRole = SchoolRole.PRINCIPAL,
        module = "SCHOOL_MANAGEMENT",
        action = "UPDATE",
        allowed = true,
        summaryAr = "تحديث اسم المدرسة القديمة.",
        createdAtEpochMs = daysAgoMs(baseNow, 45),
      ),
    )
    val display = AuditDisplayMapper.toDisplayModels(entries, sampleProfiles, nowEpochMs = baseNow)

    // Arabic search normalizes hamza & taa marbuta
    val searchHit = AuditDisplayMapper.filter(display, AuditFilterCriteria(query = "الاداره"), baseNow)
    assertEquals(listOf("a1"), searchHit.map { it.entry.id })

    val actorSearchHit = AuditDisplayMapper.filter(display, AuditFilterCriteria(query = "ساره"), baseNow)
    assertEquals(listOf("a2"), actorSearchHit.map { it.entry.id })

    // Outcome
    assertEquals(listOf("a2"), AuditDisplayMapper.filter(display, AuditFilterCriteria(outcome = AuditOutcomeFilter.DENIED), baseNow).map { it.entry.id })
    assertEquals(listOf("a1", "a3", "a4"), AuditDisplayMapper.filter(display, AuditFilterCriteria(outcome = AuditOutcomeFilter.ALLOWED), baseNow).map { it.entry.id })

    // Sector
    assertEquals(listOf("a3"), AuditDisplayMapper.filter(display, AuditFilterCriteria(sector = AuditSector.STUDENTS), baseNow).map { it.entry.id })

    // Role
    assertEquals(listOf("a2", "a3"), AuditDisplayMapper.filter(display, AuditFilterCriteria(role = SchoolRole.TEACHER), baseNow).map { it.entry.id })

    // Date range
    assertEquals(listOf("a1"), AuditDisplayMapper.filter(display, AuditFilterCriteria(dateRange = AuditDateRangeFilter.TODAY), baseNow).map { it.entry.id })
    assertEquals(listOf("a1", "a2"), AuditDisplayMapper.filter(display, AuditFilterCriteria(dateRange = AuditDateRangeFilter.LAST_7_DAYS), baseNow).map { it.entry.id })
    assertEquals(listOf("a1", "a2", "a3"), AuditDisplayMapper.filter(display, AuditFilterCriteria(dateRange = AuditDateRangeFilter.LAST_30_DAYS), baseNow).map { it.entry.id })
    assertEquals(4, AuditDisplayMapper.filter(display, AuditFilterCriteria(dateRange = AuditDateRangeFilter.ALL), baseNow).size)
  }

  // 8. Conservative technical ID redaction without corrupting Arabic or reference numbers
  @Test
  fun `sanitizeSummaryForDisplay cleans internal IDs while preserving Arabic meaning and invoice refs`() {
    val profilesById = sampleProfiles.associateBy { it.id }

    // Trailing supplemental ID removed cleanly
    val deletedStudent = AuditDisplayMapper.sanitizeSummaryForDisplay(
      "حذف سجل الطالب: أحمد علي (stu_1234abcd).",
      profilesById,
    )
    assertEquals("حذف سجل الطالب: أحمد علي.", deletedStudent)

    // Inline dash ID removed cleanly
    val deletedQuestion = AuditDisplayMapper.sanitizeSummaryForDisplay(
      "حذف سؤال (اختيار متعدد — qst_9876zyxw) من بنك الأسئلة.",
      profilesById,
    )
    assertEquals("حذف سؤال (اختيار متعدد) من بنك الأسئلة.", deletedQuestion)

    // Longest profile ID matched before shorter prefix; unknown teacher ID replaced safely
    val linkMsg = AuditDisplayMapper.sanitizeSummaryForDisplay(
      "تم ربط ملف المعلم (profile_demo_teacher_2) بسجل المعلم (tchr_demo_02).",
      profilesById,
    )
    assertTrue(linkMsg.contains("أ. محمد جاسم"))
    assertFalse(linkMsg.contains("profile_demo_teacher_2"))
    assertFalse(linkMsg.contains("tchr_demo_02"))
    assertTrue(linkMsg.contains("معرّف داخلي"))

    // Human-readable document references and academic years are preserved untouched
    val invoiceMsg = AuditDisplayMapper.sanitizeSummaryForDisplay(
      "إنشاء فاتورة INV-2026-001 للعام الدراسي 2026-2027 بمبلغ 150,000 د.ع.",
      profilesById,
    )
    assertEquals("إنشاء فاتورة INV-2026-001 للعام الدراسي 2026-2027 بمبلغ 150,000 د.ع.", invoiceMsg)
  }

  // 5 & 6. Repository limit 200 + real total count + ViewModel role gating
  @Test
  fun `ViewModel caps audit logs at 200 with real total count and clears state for unauthorized roles`() {
    val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    val db = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    try {
      val dao = db.localSchoolDao()
      val seeder = IraqiDemoSchoolSeeder(dao)
      val repo = LocalSchoolFoundationRepository(dao, seeder)
      val seeded = runBlocking { repo.ensureDemoSchoolSeeded() }
      val schoolId = seeded.schoolId

      // Insert 230 extra audit logs (so total > 200)
      val baseTime = nowMs()
      runBlocking {
        repeat(230) { idx ->
          dao.insertAuditLog(
            LocalAuditLogEntity(
              id = "audit_cap_$idx",
              schoolId = schoolId,
              actorProfileId = seeded.defaultPrincipalProfileId,
              actorRole = SchoolRole.PRINCIPAL.name,
              module = "GRADES_EXAMS",
              action = "RECORD_GRADE",
              allowed = idx % 5 != 0,
              summaryAr = "رصد درجة تجريبية رقم $idx.",
              createdAtEpochMs = baseTime + idx * 1000L,
            ),
          )
        }
      }
      val realCount = runBlocking { repo.countAuditLogs(schoolId) }
      assertTrue("Expected > 200 total logs, got $realCount", realCount >= 230)

      val dataStore = PreferenceDataStoreFactory.create(
        scope = dsScope,
        produceFile = { File(tempFolder.root, "audit_cap_session_${System.nanoTime()}.preferences_pb") },
      )
      val sessionManager = LocalSessionManager(dataStore)
      val vm = LocalFoundationViewModel(repository = repo, sessionManager = sessionManager)
      composeRule.setContent {
        val state = vm.uiState.collectAsStateWithLifecycle().value
        // Observe active state on main dispatcher while Room + DataStore emit.
        androidx.compose.material3.Text("${state.auditLogs.size}")
      }
      val deadline = System.currentTimeMillis() + 8_000L
      while (vm.uiState.value.auditLogs.isEmpty() && System.currentTimeMillis() < deadline) {
        composeRule.waitForIdle()
        Thread.sleep(25L)
      }

      // PRINCIPAL sees capped 200 rows + true total count
      assertEquals(
        "Unexpected state: loading=${vm.uiState.value.isLoading}, role=${vm.uiState.value.activeSession.activeRole}, banner=${vm.uiState.value.banner?.message}",
        AuditDisplayMapper.MAX_DISPLAY_LOGS,
        vm.uiState.value.auditLogs.size,
      )
      assertEquals(realCount, vm.uiState.value.totalAuditLogsCount)

      // Switching to TEACHER MUST clear audit logs and count in state
      runBlocking { sessionManager.switchRole(SchoolRole.TEACHER, "profile_demo_teacher", schoolId) }
      val teacherDeadline = System.currentTimeMillis() + 8_000L
      while (
        (vm.uiState.value.activeSession.activeRole != SchoolRole.TEACHER || vm.uiState.value.auditLogs.isNotEmpty()) &&
        System.currentTimeMillis() < teacherDeadline
      ) {
        composeRule.waitForIdle()
        Thread.sleep(25L)
      }
      assertEquals(SchoolRole.TEACHER, vm.uiState.value.activeSession.activeRole)
      assertTrue(vm.uiState.value.auditLogs.isEmpty())
      assertEquals(0, vm.uiState.value.totalAuditLogsCount)
    } finally {
      dsScope.cancel()
      db.close()
    }
  }

  // 6. Navigation policy aligns strictly with PRINCIPAL, VICE_PRINCIPAL, TECH_ADMIN
  @Test
  fun `RoleWorkspaceConfig exposes AUDIT_LOG only to PRINCIPAL, VICE_PRINCIPAL, and TECH_ADMIN`() {
    val allowed = setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL, SchoolRole.TECH_ADMIN)
    SchoolRole.entries.forEach { role ->
      assertEquals(role in allowed, AuditAccessPolicy.canViewSchoolAuditLog(role))
      val spec = RoleWorkspaceConfig.specFor(role)
      val hasPrimaryAudit = spec.primaryDestinations.any {
        val target = it.target
        target is PrimaryNavTarget.ShellTab && target.systemSection == SystemWorkspaceSection.AUDIT_LOG
      }
      val hasOverflowAudit = spec.overflowItems.any {
        val action = it.action
        action is OverflowAction.OpenSystemSection && action.section == SystemWorkspaceSection.AUDIT_LOG
      }
      assertEquals(
        "Unexpected AUDIT_LOG exposure for role $role",
        role in allowed,
        hasPrimaryAudit || hasOverflowAudit,
      )
    }
  }

  // 5, 6, 7, 9. RTL Compose UI test: summary strip, cap notice, filters, detail sheet honesty, unauthorized denial
  @Test
  fun `LocalAuditSystemTab renders RTL center, cap notice, detail sheet without fake before-after, and blocks TEACHER`() {
    val baseNow = nowMs()
    val entries = listOf(
      auditEntry(
        id = "row_allowed",
        actorProfileId = "profile_demo_principal",
        actorRole = SchoolRole.PRINCIPAL,
        module = "GRADES_EXAMS",
        action = "APPROVE_LOCK_EXAM",
        allowed = true,
        summaryAr = "اعتماد وقفل درجات امتحان الرياضيات.",
        createdAtEpochMs = baseNow,
      ),
      auditEntry(
        id = "row_denied",
        actorProfileId = "profile_demo_teacher_2",
        actorRole = SchoolRole.TEACHER,
        module = "FINANCIAL_MANAGEMENT",
        action = "DELETE_VOUCHER_BLOCKED",
        allowed = false,
        summaryAr = "منع حذف السند VCH-2026-005 حفاظاً على الأثر المحاسبي.",
        createdAtEpochMs = daysAgoMs(baseNow, 1),
      ),
    )

    val uiState = androidx.compose.runtime.mutableStateOf(
      LocalFoundationUiState(
        isLoading = false,
        school = sampleSchool,
        roleProfiles = sampleProfiles,
        activeSession = LocalSessionSnapshot(activeRole = SchoolRole.PRINCIPAL),
        auditLogs = entries,
        totalAuditLogsCount = 245,
      ),
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          LocalAuditSystemTab(
            state = uiState.value,
            onSelectRole = {},
            onEditSchoolClick = {},
            onAddYearClick = {},
            onTestGuard = { _, _ -> },
            onOpenLegacyCloudFlow = {},
            onDismissBanner = {},
            selectedSection = SystemWorkspaceSection.AUDIT_LOG,
            onSelectSection = {},
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithText("مركز التدقيق والمساءلة").assertIsDisplayed()
    composeRule.onNodeWithTag("audit_summary_total").assertIsDisplayed()
    composeRule.onNode(hasText("245", substring = true)).assertIsDisplayed()
    composeRule.onNodeWithTag("local_system_list").performScrollToNode(hasTestTag("audit_scope_notice"))
    composeRule.onNodeWithTag("audit_scope_notice").assertIsDisplayed()
    composeRule.onNode(hasText("أحدث 2 سجل من أصل 245", substring = true)).assertIsDisplayed()

    // Scroll back up to filters, filter to denied only
    composeRule.onNodeWithTag("local_system_list").performScrollToNode(hasTestTag("audit_filter_panel"))
    composeRule.onNodeWithTag("audit_filter_outcome_denied").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("local_system_list").performScrollToNode(hasTestTag("audit_log_row_row_denied"))
    composeRule.onNodeWithTag("audit_log_row_row_denied").assertIsDisplayed()
    composeRule.onNodeWithTag("audit_log_row_row_allowed").assertDoesNotExist()

    // Search Arabic text
    composeRule.onNodeWithTag("local_system_list").performScrollToNode(hasTestTag("audit_search_input"))
    composeRule.onNodeWithTag("audit_search_input").performTextInput("محمد")
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("local_system_list").performScrollToNode(hasTestTag("audit_log_row_row_denied"))
    composeRule.onNodeWithTag("audit_log_row_row_denied").assertIsDisplayed()

    // Open detail sheet and confirm factual fields + honest note (zero fake before/after labels)
    composeRule.onNodeWithTag("audit_log_row_row_denied").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("audit_detail_sheet").assertIsDisplayed()
    composeRule.onNodeWithTag("audit_detail_actor").assertIsDisplayed()
    composeRule.onNodeWithTag("audit_detail_role").assertIsDisplayed()
    composeRule.onNodeWithTag("audit_detail_sector").assertIsDisplayed()
    composeRule.onNodeWithTag("audit_detail_action").assertIsDisplayed()
    composeRule.onNodeWithTag("audit_detail_time").assertIsDisplayed()
    composeRule.onAllNodesWithText("القيمة السابقة", substring = true).assertCountEquals(0)
    composeRule.onAllNodesWithText("القيمة الجديدة", substring = true).assertCountEquals(0)
    composeRule.onNodeWithTag("audit_detail_honesty_note").performScrollTo().assertIsDisplayed()
    composeRule.onNode(hasText("لا يخزّن سجل النشاط العام قيم قبل/بعد", substring = true)).assertExists()

    // Close sheet and verify TEACHER sees explicit denial card and ZERO rows/controls
    composeRule.onNodeWithTag("bottom_sheet_close_button").performClick()
    composeRule.waitForIdle()
    composeRule.runOnUiThread {
      uiState.value = uiState.value.copy(
        activeSession = LocalSessionSnapshot(activeRole = SchoolRole.TEACHER),
      )
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("system_tab_audit_log").assertDoesNotExist()
    composeRule.onNodeWithTag("audit_access_denied_card").assertIsDisplayed()
    composeRule.onNodeWithTag("audit_summary_strip").assertDoesNotExist()
    composeRule.onNodeWithTag("audit_filter_panel").assertDoesNotExist()
    composeRule.onNodeWithTag("audit_log_row_row_denied").assertDoesNotExist()
  }
}
