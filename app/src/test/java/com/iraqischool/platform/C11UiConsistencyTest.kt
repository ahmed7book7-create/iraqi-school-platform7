package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.AnalyticsDataQualityRepository
import com.iraqischool.platform.local.data.repository.DigitalOfficeRepository
import com.iraqischool.platform.local.data.repository.EducationalToolsRepository
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.repository.TeacherManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.model.AnalyticsDataQualitySnapshot
import com.iraqischool.platform.local.model.DataQualitySeverity
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.analytics.AnalyticsDataQualityScreen
import com.iraqischool.platform.local.ui.analytics.AnalyticsDataQualityUiState
import com.iraqischool.platform.local.ui.analytics.AnalyticsDataQualityViewModel
import com.iraqischool.platform.local.ui.analytics.AnalyticsTab
import com.iraqischool.platform.local.ui.education.EducationalToolsScreen
import com.iraqischool.platform.local.ui.education.EducationalToolsUiState
import com.iraqischool.platform.local.ui.education.EducationalToolsViewModel
import com.iraqischool.platform.local.ui.finance.FinancialScreen
import com.iraqischool.platform.local.ui.finance.FinancialTab
import com.iraqischool.platform.local.ui.finance.FinancialUiState
import com.iraqischool.platform.local.ui.finance.FinancialViewModel
import com.iraqischool.platform.local.ui.office.DigitalOfficeScreen
import com.iraqischool.platform.local.ui.office.DigitalOfficeUiState
import com.iraqischool.platform.local.ui.office.DigitalOfficeViewModel
import com.iraqischool.platform.local.ui.school.SchoolAdminScreen
import com.iraqischool.platform.local.ui.school.SchoolAdminUiState
import com.iraqischool.platform.local.ui.school.SchoolAdminViewModel
import com.iraqischool.platform.local.ui.students.StudentManagementScreen
import com.iraqischool.platform.local.ui.students.StudentManagementUiState
import com.iraqischool.platform.local.ui.students.StudentManagementViewModel
import com.iraqischool.platform.local.ui.teachers.TeacherManagementScreen
import com.iraqischool.platform.local.ui.teachers.TeacherManagementUiState
import com.iraqischool.platform.local.ui.teachers.TeacherManagementViewModel
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.UserFeedbackBanner
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class C11UiConsistencyTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var db: LocalSchoolDatabase? = null
  private var scope: CoroutineScope? = null

  @After
  fun tearDown() {
    scope?.cancel()
    db?.close()
    db = null
    scope = null
  }

  private fun prepare(role: SchoolRole): Triple<LocalSchoolDatabase, IraqiDemoSchoolSeeder, LocalSessionManager> {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "c11_ui_${System.nanoTime()}.preferences_pb") },
    )
    val seeder = IraqiDemoSchoolSeeder(localDb.localSchoolDao())
    val session = LocalSessionManager(dataStore)
    runBlocking {
      val s = seeder.ensureSeeded()
      P22AcademicDemoSeeder(localDb.p22SeedDao()).ensureSeeded(s.schoolId)
      P23AcademicRecordsDemoSeeder(localDb.p23SeedDao()).ensureSeeded(s.schoolId)
      P24CalendarTasksDemoSeeder(localDb.p24SeedDao()).ensureSeeded(s.schoolId)
      P25DemoSeeder(localDb.p25SeedDao()).ensureSeeded(s.schoolId)
      P26DemoSeeder(localDb.p26SeedDao()).ensureSeeded(s.schoolId)
      session.switchRole(role, s.defaultPrincipalProfileId, s.schoolId)
    }
    return Triple(localDb, seeder, session)
  }

  private fun awaitLoaded(label: String, isLoaded: () -> Boolean) {
    val deadline = System.currentTimeMillis() + 10_000
    while (!isLoaded() && System.currentTimeMillis() < deadline) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.mainClock.advanceTimeByFrame()
      Thread.sleep(20)
    }
    if (!isLoaded()) {
      throw AssertionError("Timed out waiting for $label to load.")
    }
    composeRule.waitForIdle()
  }

  private fun buildAnalyticsRepo(localDb: LocalSchoolDatabase) = AnalyticsDataQualityRepository(
    localDb.localSchoolDao(),
    localDb.schoolStructureDao(),
    localDb.teacherDao(),
    localDb.studentDao(),
    localDb.attendanceDao(),
    localDb.gradesExamsDao(),
    localDb.calendarEventDao(),
    localDb.schoolTaskDao(),
    localDb.financeDao(),
    localDb.educationalToolsDao(),
    localDb.digitalOfficeDao(),
  )

  @Test
  fun `AnalyticsDataQualityScreen separates null snapshot load error from permission denied and shows banner`() {
    val (localDb, seeder, session) = prepare(SchoolRole.PRINCIPAL)
    val vm = AnalyticsDataQualityViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      analyticsRepository = buildAnalyticsRepo(localDb),
      sessionManager = session,
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          AnalyticsDataQualityScreen(
            state = AnalyticsDataQualityUiState(
              isLoading = false,
              activeRole = SchoolRole.PRINCIPAL,
              snapshot = null,
              deniedMessageAr = null,
              banner = UserFeedbackBanner("حدث خطأ تجريبي في القراءة", FeedbackTone.ERROR),
            ),
            onBackClick = {},
            viewModel = vm,
          )
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("analytics_load_error_state").assertIsDisplayed()
    composeRule.onNodeWithText("تعذّر تحميل بيانات التحليلات").assertIsDisplayed()
    composeRule.onNodeWithText("حدث خطأ تجريبي في القراءة").assertIsDisplayed()
    composeRule.onNodeWithTag("analytics_denied_back").assertDoesNotExist()
  }

  @Test
  fun `SchoolAdminScreen separates null snapshot load error from permission denied`() {
    val (localDb, seeder, session) = prepare(SchoolRole.PRINCIPAL)
    val vm = SchoolAdminViewModel(
      schoolAdminRepo = SchoolAdminRepository(
        localDb.localSchoolDao(),
        localDb.schoolStructureDao(),
        localDb.teacherDao(),
        localDb.studentDao(),
      ),
      foundationRepo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      sessionManager = session,
    )
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          SchoolAdminScreen(
            state = SchoolAdminUiState(
              isLoading = false,
              activeRole = SchoolRole.PRINCIPAL,
              snapshot = null,
              deniedMessageAr = null,
            ),
            onBackClick = {},
            viewModel = vm,
          )
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("school_load_error_state").assertIsDisplayed()
    composeRule.onNodeWithText("تعذّر تحميل بيانات المدرسة").assertIsDisplayed()
    composeRule.onNodeWithTag("school_access_denied").assertDoesNotExist()
  }

  @Test
  fun `All seven screens display unified StandardLoadingState when loading`() {
    val (localDb, seeder, session) = prepare(SchoolRole.PRINCIPAL)
    val foundation = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder)
    val schoolRepo = SchoolAdminRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao(), localDb.studentDao())
    val studentRepo = StudentManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao())
    val teacherRepo = TeacherManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao())
    val financeRepo = FinancialRepository(localDb.localSchoolDao(), localDb.studentDao(), localDb.financeDao())
    val eduRepo = EducationalToolsRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao(), localDb.educationalToolsDao())
    val officeRepo = DigitalOfficeRepository(localDb.localSchoolDao(), localDb.digitalOfficeDao())
    val analyticsRepo = buildAnalyticsRepo(localDb)

    val schoolVm = SchoolAdminViewModel(schoolRepo, foundation, session)
    val studentVm = StudentManagementViewModel(studentRepo, schoolRepo, session)
    val teacherVm = TeacherManagementViewModel(teacherRepo, schoolRepo, session)
    val financeVm = FinancialViewModel(foundation, financeRepo, session, todayIsoProvider = { "2026-12-21" })
    val eduVm = EducationalToolsViewModel(foundation, schoolRepo, studentRepo, eduRepo, session, todayIsoProvider = { "2026-12-21" })
    val officeVm = DigitalOfficeViewModel(foundation, officeRepo, session, todayIsoProvider = { "2026-12-21" })
    val analyticsVm = AnalyticsDataQualityViewModel(foundation, analyticsRepo, session)

    val activeScreen = androidx.compose.runtime.mutableIntStateOf(0)
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          when (activeScreen.intValue) {
            0 -> SchoolAdminScreen(SchoolAdminUiState(isLoading = true), {}, schoolVm)
            1 -> StudentManagementScreen(StudentManagementUiState(isLoading = true), {}, studentVm)
            2 -> TeacherManagementScreen(TeacherManagementUiState(isLoading = true), {}, teacherVm)
            3 -> FinancialScreen(FinancialUiState(isLoading = true), {}, financeVm)
            4 -> EducationalToolsScreen(EducationalToolsUiState(isLoading = true), {}, eduVm)
            5 -> DigitalOfficeScreen(DigitalOfficeUiState(isLoading = true), {}, officeVm)
            else -> AnalyticsDataQualityScreen(AnalyticsDataQualityUiState(isLoading = true), {}, analyticsVm)
          }
        }
      }
    }

    val expectedMessages = listOf(
      "جارٍ تحميل بيانات المدرسة…",
      "جارٍ تحميل سجلات الطلاب…",
      "جارٍ تحميل سجلات المعلمين…",
      "جارٍ تحميل البيانات المالية…",
      "جارٍ تحميل الأدوات التعليمية…",
      "جارٍ تحميل مكتب المدرسة الرقمي…",
      "جارٍ تحميل التحليلات وجودة البيانات…",
    )
    expectedMessages.forEachIndexed { idx, msg ->
      composeRule.runOnIdle { activeScreen.intValue = idx }
      composeRule.waitForIdle()
      composeRule.onNodeWithText(msg).assertIsDisplayed()
    }
  }

  @Test
  fun `StudentManagementScreen shows GamifiedEmptyState on empty search and clears filter`() {
    val (localDb, seeder, session) = prepare(SchoolRole.PRINCIPAL)
    val foundation = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder)
    val schoolRepo = SchoolAdminRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao(), localDb.studentDao())
    val studentRepo = StudentManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.studentDao())
    val vm = StudentManagementViewModel(studentRepo, schoolRepo, session)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          StudentManagementScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("StudentManagementScreen") { !vm.uiState.value.isLoading }
    composeRule.onNodeWithText("سجلات الطلاب").assertIsDisplayed()

    composeRule.runOnIdle { vm.updateSearch("__لا_يوجد_طالب__") }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("gamified_empty_state").assertIsDisplayed()
    composeRule.onNodeWithTag("gamified_empty_state_action").performClick()
    composeRule.waitForIdle()
    assertEquals("", vm.uiState.value.searchQuery)
    composeRule.onNodeWithTag("gamified_empty_state").assertDoesNotExist()
  }

  @Test
  fun `TeacherManagementScreen shows GamifiedEmptyState on empty search and clears filter`() {
    val (localDb, seeder, session) = prepare(SchoolRole.PRINCIPAL)
    val foundation = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder)
    val schoolRepo = SchoolAdminRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao(), localDb.studentDao())
    val teacherRepo = TeacherManagementRepository(localDb.localSchoolDao(), localDb.schoolStructureDao(), localDb.teacherDao())
    val vm = TeacherManagementViewModel(teacherRepo, schoolRepo, session)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by vm.uiState.collectAsState()
          TeacherManagementScreen(state = state, onBackClick = {}, viewModel = vm)
        }
      }
    }
    awaitLoaded("TeacherManagementScreen") { !vm.uiState.value.isLoading }
    composeRule.onNodeWithText("سجلات المعلمين").assertIsDisplayed()

    composeRule.runOnIdle { vm.updateSearch("__لا_يوجد_معلم__") }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("gamified_empty_state").assertIsDisplayed()
    composeRule.onNodeWithTag("gamified_empty_state_action").performClick()
    composeRule.waitForIdle()
    assertEquals("", vm.uiState.value.searchQuery)
    composeRule.onNodeWithTag("gamified_empty_state").assertDoesNotExist()
  }

  @Test
  fun `Financial and DigitalOffice screens show GamifiedEmptyState and clear filters`() {
    val (localDb, seeder, session) = prepare(SchoolRole.PRINCIPAL)
    val foundation = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder)
    val financeRepo = FinancialRepository(localDb.localSchoolDao(), localDb.studentDao(), localDb.financeDao())
    val officeRepo = DigitalOfficeRepository(localDb.localSchoolDao(), localDb.digitalOfficeDao())
    val finVm = FinancialViewModel(foundation, financeRepo, session, todayIsoProvider = { "2026-12-21" })
    val officeVm = DigitalOfficeViewModel(foundation, officeRepo, session, todayIsoProvider = { "2026-12-21" })

    val showOffice = androidx.compose.runtime.mutableStateOf(false)
    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          if (!showOffice.value) {
            val state by finVm.uiState.collectAsState()
            FinancialScreen(state = state, onBackClick = {}, viewModel = finVm)
          } else {
            val state by officeVm.uiState.collectAsState()
            DigitalOfficeScreen(state = state, onBackClick = {}, viewModel = officeVm)
          }
        }
      }
    }

    awaitLoaded("FinancialScreen") { !finVm.uiState.value.isLoading }
    composeRule.runOnIdle {
      finVm.selectTab(FinancialTab.INVOICES)
      finVm.updateSearch("__غير_موجود__")
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fin_list").performScrollToNode(hasText("مسح التصفية"))
    composeRule.onNodeWithTag("gamified_empty_state").assertIsDisplayed()
    composeRule.onNodeWithTag("gamified_empty_state_action").performClick()
    composeRule.waitForIdle()
    assertEquals("", finVm.uiState.value.searchQuery)

    composeRule.runOnIdle { showOffice.value = true }
    awaitLoaded("DigitalOfficeScreen") { !officeVm.uiState.value.isLoading }
    composeRule.runOnIdle { officeVm.updateSearch("__غير_موجود__") }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("office_content_list").performScrollToNode(hasText("مسح التصفية"))
    composeRule.onNodeWithTag("gamified_empty_state").assertIsDisplayed()
    composeRule.onNodeWithTag("gamified_empty_state_action").performClick()
    composeRule.waitForIdle()
    assertEquals("", officeVm.uiState.value.searchQuery)
  }

  @Test
  fun `AnalyticsDataQualityScreen renders FeedbackBannerCard, empty severity state, and supports dark calm 2x fontScale`() {
    val (localDb, seeder, session) = prepare(SchoolRole.PRINCIPAL)
    val vm = AnalyticsDataQualityViewModel(
      foundationRepository = LocalSchoolFoundationRepository(localDb.localSchoolDao(), seeder),
      analyticsRepository = buildAnalyticsRepo(localDb),
      sessionManager = session,
    )
    val emptySnap = AnalyticsDataQualitySnapshot(
      todayIso = "2026-12-21",
      activeRole = SchoolRole.PRINCIPAL,
      dataQualityScore = 100,
      demoRecordsCount = 0,
      operationalRecordsCount = 0,
      schoolStructure = null,
      teachers = null,
      students = null,
      attendance = null,
      grades = null,
      tasksEvents = null,
      financial = null,
      educationalTools = null,
      digitalOffice = null,
      issues = emptyList(),
      restrictedModuleTitlesAr = emptyList(),
    )
    composeRule.setContent {
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(density = LocalDensity.current.density, fontScale = 2.0f),
      ) {
        IraqiSchoolPlatformTheme(darkTheme = true, calmMode = true) {
          AnalyticsDataQualityScreen(
            state = AnalyticsDataQualityUiState(
              isLoading = false,
              activeRole = SchoolRole.PRINCIPAL,
              activeTab = AnalyticsTab.DATA_QUALITY,
              selectedSeverity = DataQualitySeverity.CRITICAL,
              snapshot = emptySnap,
              banner = UserFeedbackBanner("تنبيه تجريبي للتحديث", FeedbackTone.INFO),
            ),
            onBackClick = {},
            viewModel = vm,
          )
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("تنبيه تجريبي للتحديث").assertIsDisplayed()
    composeRule.onNodeWithText("نتائج فحص نقص واتساق البيانات").assertIsDisplayed()
    composeRule.onNodeWithTag("analytics_content_list").performScrollToNode(hasText("عرض كل المستويات"))
    composeRule.onNodeWithTag("gamified_empty_state").assertIsDisplayed()
  }
}
