package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.LocalFoundationViewModel
import com.iraqischool.platform.local.ui.screens.LocalDemoShellScreen
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
class LocalDemoShellUiTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var db: LocalSchoolDatabase? = null
  private var scope: CoroutineScope? = null

  @After
  fun tearDown() {
    db?.close()
    scope?.cancel()
  }

  @Test
  fun `shell displays permanent demo disclaimer, switches roles safely, and enforces repository guard`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val localDb = Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
    val dataStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.root, "ui_local_session_${System.nanoTime()}.preferences_pb") },
    )
    val sessionManager = LocalSessionManager(dataStore)
    val repo = LocalSchoolFoundationRepository(localDb.localSchoolDao(), IraqiDemoSchoolSeeder(localDb.localSchoolDao()))
    val viewModel = LocalFoundationViewModel(repo, sessionManager)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val state by viewModel.uiState.collectAsStateWithLifecycle()
          LocalDemoShellScreen(
            state = state,
            onSelectRole = viewModel::switchRole,
            onUpdateSchoolProfile = viewModel::updateSchoolProfile,
            onAddAcademicYear = viewModel::addAcademicYear,
            onTestGuard = viewModel::testRepositoryGuard,
            onOpenLegacyCloudFlow = {},
            onDismissBanner = viewModel::dismissBanner,
          )
        }
      }
    }

    fun waitUntil(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
      val deadline = System.currentTimeMillis() + timeoutMs
      while (System.currentTimeMillis() < deadline) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.waitForIdle()
        if (predicate()) return
        Thread.sleep(20L)
      }
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.waitForIdle()
      check(predicate()) { "Timed out waiting for LocalFoundationViewModel state." }
    }

    waitUntil { !viewModel.uiState.value.isLoading && viewModel.uiState.value.school != null }

    // 1. Exact required permanent disclaimer badge is displayed
    composeRule.onNodeWithTag("persistent_demo_disclaimer_banner").assertIsDisplayed()
    composeRule.onNodeWithText("وضع محلي تجريبي — ليس مصادقة خادمية آمنة").assertIsDisplayed()

    // 2. Switch to TECH_ADMIN -> verify finance guard returns DENIED banner from repository
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("switch_role_tech_admin"))
    composeRule.onNodeWithTag("switch_role_tech_admin").performClick()
    waitUntil { viewModel.uiState.value.activeSession.activeRole == SchoolRole.TECH_ADMIN }

    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("guard_test_finance"))
    composeRule.onNodeWithTag("guard_test_finance").performClick()
    waitUntil { viewModel.uiState.value.banner?.message?.contains("مرفوض") == true }
    assertEquals("مدرسة النهرين النموذجية (تجريبية)", viewModel.uiState.value.school?.name)

    // 3. Switch to ACCOUNTANT -> verify finance guard returns ALLOWED banner
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("switch_role_accountant"))
    composeRule.onNodeWithTag("switch_role_accountant").performClick()
    waitUntil { viewModel.uiState.value.activeSession.activeRole == SchoolRole.ACCOUNTANT }
    composeRule.onNodeWithTag("local_home_list").performScrollToNode(hasTestTag("guard_test_finance"))
    composeRule.onNodeWithTag("guard_test_finance").performClick()
    waitUntil { viewModel.uiState.value.banner?.message?.contains("مسموح") == true }

    // 4. Verify Modules tab and Audit/System tab render cleanly
    composeRule.onNodeWithTag("local_tab_modules").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("persistent_demo_disclaimer_banner").assertIsDisplayed()

    composeRule.onNodeWithTag("local_tab_audit").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("open_legacy_cloud_flow_button").assertIsDisplayed()
  }
}
