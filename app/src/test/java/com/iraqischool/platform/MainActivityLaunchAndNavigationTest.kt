package com.iraqischool.platform

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.auth.AuthSessionController
import com.iraqischool.platform.core.auth.GoogleSignInResult
import com.iraqischool.platform.core.auth.SessionIsolationGuard
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.auth.VerifiedGoogleIdentity
import com.iraqischool.platform.core.firestore.FirestoreLifecycleController
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.model.MemberStatus
import com.iraqischool.platform.core.model.PilotGrant
import com.iraqischool.platform.core.model.School
import com.iraqischool.platform.core.model.SchoolInvite
import com.iraqischool.platform.core.model.SchoolMember
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.UserSchoolLink
import com.iraqischool.platform.core.onboarding.CreateInviteRequest
import com.iraqischool.platform.core.onboarding.CreateSchoolRequest
import com.iraqischool.platform.core.onboarding.CreatedInviteOutput
import com.iraqischool.platform.core.onboarding.OnboardingDataSource
import com.iraqischool.platform.core.onboarding.OnboardingError
import com.iraqischool.platform.core.onboarding.OnboardingResult
import com.iraqischool.platform.core.onboarding.RedeemInviteResult
import com.iraqischool.platform.core.onboarding.VerifiedInvitePreview
import com.iraqischool.platform.core.onboarding.VerifiedSchoolSession
import com.iraqischool.platform.core.sync.PendingWritesOutcome
import com.iraqischool.platform.ui.GoogleAuthGateway
import com.iraqischool.platform.ui.IraqiSchoolAppNav
import com.iraqischool.platform.ui.MainViewModel
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class MainActivityLaunchAndNavigationTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var storeScope: CoroutineScope? = null
  private var db: DraftDatabase? = null

  @After
  fun tearDown() {
    db?.close()
    storeScope?.cancel()
  }

  @Test
  fun `MainActivity launches cleanly without crashing on startup`() {
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        assertNotNull("MainActivity instance should be created", activity)
        assertEquals("com.iraqischool.platform", activity.packageName)
        assertEquals("منصة المدرسة", activity.getString(R.string.app_name))
      }
    }
  }

  @Test
  fun `IraqiSchoolAppNav enforces wipePending recovery then transitions across onboarding screens`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { storeScope = it }
    val sessionStore = createTempSessionStore(tempFolder.root, scope)
    val roomDb = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }

    // Start in crash-interrupted wipePending state -> must force recovery screen first
    runBlocking { sessionStore.markWipePending(true) }

    val fakeFirestore = object : FirestoreLifecycleController {
      override var isAcceptingOperations: Boolean = true
      override fun beginClosing() { isAcceptingOperations = false }
      override suspend fun awaitPendingWritesAndTerminate(waitTimeoutMs: Long) =
        PendingWritesOutcome.CONFIRMED
      override fun reopenSession() { isAcceptingOperations = true }
    }
    val fakeAuthCtrl = object : AuthSessionController {
      override var currentUid: String? = null
      override var currentNormalizedEmail: String? = null
      override var isCurrentEmailVerified: Boolean = false
      override suspend fun clearCredentialsAndSignOut(context: Context): Boolean {
        currentUid = null
        return true
      }
    }
    val verifiedIdentity = VerifiedGoogleIdentity("uid_nav", "nav@school.iq", "مدير تجريبي", true)
    val fakeGateway = object : GoogleAuthGateway {
      override fun currentVerifiedIdentity(): VerifiedGoogleIdentity? = null
      override suspend fun signInInteractive(context: Context): GoogleSignInResult =
        GoogleSignInResult.Success(verifiedIdentity)
    }
    val fakeOnboarding = object : OnboardingDataSource {
      override suspend fun fetchSchoolDiscoveryLinks(uid: String) =
        OnboardingResult.Success(emptyList<UserSchoolLink>())
      override suspend fun verifySchoolMembershipFromServer(schoolId: String, uid: String) =
        OnboardingResult.Success(
          VerifiedSchoolSession(
            school = School(schoolId = schoolId, name = "ثانوية الرافدين", governorate = "بغداد"),
            member = SchoolMember(
              uid = uid,
              role = SchoolRole.PRINCIPAL.name,
              status = MemberStatus.ACTIVE.name,
              displayName = "مدير تجريبي",
              email = "nav@school.iq",
            ),
          )
        )
      override suspend fun verifyPilotGrantFromServer(grantId: String, verifiedEmailLower: String) =
        OnboardingResult.Error(OnboardingError.NotFound())
      override suspend fun createSchoolWithGrant(
        request: CreateSchoolRequest,
        ownerUid: String,
        ownerEmailLower: String,
        ownerDisplayName: String,
      ) = OnboardingResult.Error(OnboardingError.PermissionDenied())
      override suspend fun updateAllowTechAdminInvites(school: School, actor: SchoolMember, allow: Boolean) =
        OnboardingResult.Success(school.copy(allowTechAdminInvites = allow))
      override suspend fun fetchSchoolInvites(schoolId: String, actor: SchoolMember) =
        OnboardingResult.Success(emptyList<SchoolInvite>())
      override suspend fun createInvite(
        request: CreateInviteRequest,
        schoolAllowTechAdminInvites: Boolean,
        actor: SchoolMember,
      ) = OnboardingResult.Success(CreatedInviteOutput("inv", "IRQ-1234-5678", request.targetEmail, request.role, 9999L))
      override suspend fun revokeInvite(schoolId: String, invite: SchoolInvite, actor: SchoolMember) =
        OnboardingResult.Success(Unit)
      override suspend fun verifyInviteFromServer(
        schoolId: String,
        plaintextInviteCode: String,
        verifiedEmailLower: String,
      ) = OnboardingResult.Error(OnboardingError.NotFound())
      override suspend fun redeemInvite(
        preview: VerifiedInvitePreview,
        userUid: String,
        verifiedEmailLower: String,
        displayName: String,
      ) = OnboardingResult.Error(OnboardingError.PermissionDenied())
    }

    val draftRepo = DraftRepository(roomDb.draftDao(), TestAesGcmDraftCipher(), sessionStore)
    val guard = SessionIsolationGuard(
      sessionStore = sessionStore,
      firestoreController = fakeFirestore,
      authController = fakeAuthCtrl,
      localDraftWiper = draftRepo,
      cacheDirProvider = { tempFolder.newFolder("nav_cache_${System.nanoTime()}") },
    )
    val viewModel = MainViewModel(
      onboarding = fakeOnboarding,
      authGateway = fakeGateway,
      sessionIsolationGuard = guard,
      sessionStateStore = sessionStore,
    )

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          IraqiSchoolAppNav(viewModel = viewModel)
        }
      }
    }

    fun waitForCondition(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
      val deadline = System.currentTimeMillis() + timeoutMs
      while (System.currentTimeMillis() < deadline) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.waitForIdle()
        if (condition()) return
        Thread.sleep(20L)
      }
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      composeRule.waitForIdle()
      check(condition()) { "Timed out waiting for expected navigation/session state." }
    }

    // 1. Fail-closed recovery screen appears when wipePending == true
    waitForCondition {
      !viewModel.uiState.value.isBootstrapping && viewModel.uiState.value.sessionMetadata.wipePending
    }
    composeRule.onNodeWithTag("session_recovery_button").assertIsDisplayed()

    // 2. Completing wipe recovery unlocks Welcome / Google Sign-In screen
    composeRule.onNodeWithTag("session_recovery_button").performClick()
    waitForCondition {
      !viewModel.uiState.value.isRecoveringWipe && !viewModel.uiState.value.sessionMetadata.wipePending
    }
    composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()

    // 3. Signing in routes to School Selector screen
    composeRule.onNodeWithTag("google_sign_in_button").performClick()
    waitForCondition { viewModel.uiState.value.identity != null }
    composeRule.onNodeWithTag("go_create_school_button").assertIsDisplayed()
    composeRule.onNodeWithTag("go_accept_invite_button").assertIsDisplayed()

    // 4. Navigate to Create School and back
    composeRule.onNodeWithTag("go_create_school_button").performClick()
    composeRule.onNodeWithTag("grant_id_input").assertIsDisplayed()
    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.onNodeWithTag("go_accept_invite_button").assertIsDisplayed()

    // 5. Navigate to Accept Invite and back
    composeRule.onNodeWithTag("go_accept_invite_button").performClick()
    composeRule.onNodeWithTag("accept_invite_school_id_input").assertIsDisplayed()
    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.onNodeWithTag("refresh_schools_button").assertIsDisplayed()
  }
}
