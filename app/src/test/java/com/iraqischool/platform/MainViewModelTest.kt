package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.auth.AuthSessionController
import com.iraqischool.platform.core.auth.GoogleSignInResult
import com.iraqischool.platform.core.auth.SessionIsolationGuard
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.auth.VerifiedGoogleIdentity
import com.iraqischool.platform.core.firestore.FirestoreLifecycleController
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.model.GrantStatus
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
import com.iraqischool.platform.core.sync.TeardownStatus
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.GoogleAuthGateway
import com.iraqischool.platform.ui.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainViewModelTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val testDispatcher = StandardTestDispatcher()
  private lateinit var context: Context
  private lateinit var db: DraftDatabase
  private lateinit var storeScope: CoroutineScope
  private lateinit var sessionStore: SessionStateStore
  private lateinit var fakeFirestore: FakeLifecycle
  private lateinit var fakeAuthController: FakeAuthController
  private lateinit var fakeAuthGateway: FakeAuthGateway
  private lateinit var fakeOnboarding: FakeOnboardingDataSource
  private lateinit var guard: SessionIsolationGuard

  private class FakeLifecycle(
    var nextOutcome: PendingWritesOutcome = PendingWritesOutcome.CONFIRMED,
  ) : FirestoreLifecycleController {
    override var isAcceptingOperations: Boolean = true
    override fun beginClosing() { isAcceptingOperations = false }
    override suspend fun awaitPendingWritesAndTerminate(waitTimeoutMs: Long): PendingWritesOutcome {
      isAcceptingOperations = false
      return nextOutcome
    }
    override fun reopenSession() { isAcceptingOperations = true }
  }

  private class FakeAuthController(
    override var currentUid: String? = null,
    override var currentNormalizedEmail: String? = null,
    override var isCurrentEmailVerified: Boolean = false,
  ) : AuthSessionController {
    override suspend fun clearCredentialsAndSignOut(context: Context): Boolean {
      currentUid = null
      currentNormalizedEmail = null
      isCurrentEmailVerified = false
      return true
    }
  }

  private class FakeAuthGateway(
    var current: VerifiedGoogleIdentity? = null,
    var nextSignInResult: GoogleSignInResult = GoogleSignInResult.Cancelled,
  ) : GoogleAuthGateway {
    override fun currentVerifiedIdentity(): VerifiedGoogleIdentity? = current
    override suspend fun signInInteractive(context: Context): GoogleSignInResult = nextSignInResult
  }

  private class FakeOnboardingDataSource : OnboardingDataSource {
    var linksResult: OnboardingResult<List<UserSchoolLink>> = OnboardingResult.Success(emptyList())
    var verifyMemberResult: OnboardingResult<VerifiedSchoolSession> =
      OnboardingResult.Error(OnboardingError.NotFound())
    var verifyGrantResult: OnboardingResult<PilotGrant> =
      OnboardingResult.Error(OnboardingError.NotFound())
    var createSchoolCalls = 0
    var createSchoolResult: OnboardingResult<VerifiedSchoolSession> =
      OnboardingResult.Error(OnboardingError.PermissionDenied())

    override suspend fun fetchSchoolDiscoveryLinks(uid: String) = linksResult
    override suspend fun verifySchoolMembershipFromServer(schoolId: String, uid: String) =
      verifyMemberResult
    override suspend fun verifyPilotGrantFromServer(grantId: String, verifiedEmailLower: String) =
      verifyGrantResult
    override suspend fun createSchoolWithGrant(
      request: CreateSchoolRequest,
      ownerUid: String,
      ownerEmailLower: String,
      ownerDisplayName: String,
    ): OnboardingResult<VerifiedSchoolSession> {
      createSchoolCalls++
      return createSchoolResult
    }
    override suspend fun updateAllowTechAdminInvites(school: School, actor: SchoolMember, allow: Boolean) =
      OnboardingResult.Success(school.copy(allowTechAdminInvites = allow))
    override suspend fun fetchSchoolInvites(schoolId: String, actor: SchoolMember) =
      OnboardingResult.Success(emptyList<SchoolInvite>())
    override suspend fun createInvite(
      request: CreateInviteRequest,
      schoolAllowTechAdminInvites: Boolean,
      actor: SchoolMember,
    ) = OnboardingResult.Success(CreatedInviteOutput("inv1", "IRQ-AAAA-BBBB", request.targetEmail, request.role, 9999L))
    override suspend fun revokeInvite(schoolId: String, invite: SchoolInvite, actor: SchoolMember) =
      OnboardingResult.Success(Unit)
    override suspend fun verifyInviteFromServer(schoolId: String, plaintextInviteCode: String, verifiedEmailLower: String) =
      OnboardingResult.Error(OnboardingError.NotFound())
    override suspend fun redeemInvite(preview: VerifiedInvitePreview, userUid: String, verifiedEmailLower: String, displayName: String) =
      OnboardingResult.Error(OnboardingError.PermissionDenied())
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    sessionStore = createTempSessionStore(tempFolder.root, storeScope)
    fakeFirestore = FakeLifecycle()
    fakeAuthController = FakeAuthController()
    fakeAuthGateway = FakeAuthGateway()
    fakeOnboarding = FakeOnboardingDataSource()
    val repo = DraftRepository(db.draftDao(), TestAesGcmDraftCipher(), sessionStore)
    guard = SessionIsolationGuard(
      sessionStore = sessionStore,
      firestoreController = fakeFirestore,
      authController = fakeAuthController,
      localDraftWiper = repo,
      cacheDirProvider = { tempFolder.newFolder("vm_cache_${System.nanoTime()}") },
    )
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    db.close()
    storeScope.cancel()
  }

  private fun createViewModel() = MainViewModel(
    onboarding = fakeOnboarding,
    authGateway = fakeAuthGateway,
    sessionIsolationGuard = guard,
    sessionStateStore = sessionStore,
  )

  private fun awaitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      testDispatcher.scheduler.advanceUntilIdle()
      if (predicate()) return
      Thread.sleep(15L)
    }
    testDispatcher.scheduler.advanceUntilIdle()
  }

  @Test
  fun `wipePending blocks sign-in until recovery finishes`() = runTest(testDispatcher) {
    sessionStore.markWipePending(true)
    val vm = createViewModel()
    awaitUntil { !vm.uiState.value.isBootstrapping && vm.uiState.value.sessionMetadata.wipePending }

    vm.signInWithGoogle(context)
    awaitUntil { vm.uiState.value.banner != null }
    assertNull(vm.uiState.value.identity)
    assertEquals(FeedbackTone.WARNING, vm.uiState.value.banner?.tone)

    vm.runWipePendingRecovery(context)
    awaitUntil { vm.uiState.value.lastTeardownReport != null }
    assertEquals(TeardownStatus.COMPLETED_CONFIRMED, vm.uiState.value.lastTeardownReport?.status)
    assertEquals(FeedbackTone.SUCCESS, vm.uiState.value.banner?.tone)
  }

  @Test
  fun `cancelled and unverified Google sign-in show clear Arabic feedback without auth`() = runTest(testDispatcher) {
    fakeAuthGateway.nextSignInResult = GoogleSignInResult.Cancelled
    val vm = createViewModel()
    awaitUntil { !vm.uiState.value.isBootstrapping }

    vm.signInWithGoogle(context)
    awaitUntil { vm.uiState.value.banner != null }
    assertNull(vm.uiState.value.identity)
    assertEquals(FeedbackTone.INFO, vm.uiState.value.banner?.tone)

    fakeAuthGateway.nextSignInResult = GoogleSignInResult.UnverifiedEmail("uid_unv")
    vm.signInWithGoogle(context)
    awaitUntil { vm.uiState.value.banner?.tone == FeedbackTone.ERROR }
    assertNull(vm.uiState.value.identity)
    assertEquals(FeedbackTone.ERROR, vm.uiState.value.banner?.tone)
  }

  @Test
  fun `schoolLinks do not grant access when server membership verification rejects`() = runTest(testDispatcher) {
    val identity = VerifiedGoogleIdentity("uid_1", "user@school.iq", "أحمد", true)
    fakeAuthGateway.nextSignInResult = GoogleSignInResult.Success(identity)
    fakeOnboarding.linksResult = OnboardingResult.Success(
      listOf(UserSchoolLink("sch_1", "sch_1", "ثانوية النور", SchoolRole.PRINCIPAL.name, MemberStatus.ACTIVE.name))
    )
    fakeOnboarding.verifyMemberResult = OnboardingResult.Error(OnboardingError.MembershipInactive())

    val vm = createViewModel()
    awaitUntil { !vm.uiState.value.isBootstrapping }
    vm.signInWithGoogle(context)
    awaitUntil { vm.uiState.value.discoveryLinks.isNotEmpty() }
    assertEquals(1, vm.uiState.value.discoveryLinks.size)

    vm.selectAndVerifySchool(context, "sch_1")
    awaitUntil { !vm.uiState.value.isVerifyingMembership && vm.uiState.value.banner != null }
    assertNull("Stale schoolLink MUST NOT open role home when server denies membership", vm.uiState.value.activeSchoolSession)
    assertEquals(FeedbackTone.ERROR, vm.uiState.value.banner?.tone)
  }

  @Test
  fun `create school requires verified PilotGrant and TECH_ADMIN invite roles respect gate`() = runTest(testDispatcher) {
    val identity = VerifiedGoogleIdentity("uid_p", "principal@school.iq", "مدير", true)
    fakeAuthGateway.nextSignInResult = GoogleSignInResult.Success(identity)
    val vm = createViewModel()
    awaitUntil { !vm.uiState.value.isBootstrapping }
    vm.signInWithGoogle(context)
    awaitUntil { vm.uiState.value.identity != null }

    // Cannot submit without server-verified PilotGrant
    vm.submitCreateSchool {}
    awaitUntil { vm.uiState.value.createSchoolForm.errorMessage != null }
    assertEquals(0, fakeOnboarding.createSchoolCalls)
    assertNotNull(vm.uiState.value.createSchoolForm.errorMessage)

    // Verify grant unlocks submission
    fakeOnboarding.verifyGrantResult = OnboardingResult.Success(
      PilotGrant(grantId = "grant_1", allowedEmail = "principal@school.iq", status = GrantStatus.AVAILABLE.name)
    )
    vm.updateGrantIdInput("grant_1")
    vm.verifyPilotGrant()
    awaitUntil { vm.uiState.value.createSchoolForm.verifiedGrant != null }
    assertNotNull(vm.uiState.value.createSchoolForm.verifiedGrant)

    val techClosed = VerifiedSchoolSession(
      school = School(schoolId = "sch_1", name = "ثانوية", allowTechAdminInvites = false),
      member = SchoolMember(uid = "uid_t", role = SchoolRole.TECH_ADMIN.name, status = MemberStatus.ACTIVE.name),
    )
    val techOpen = techClosed.copy(school = techClosed.school.copy(allowTechAdminInvites = true))
    assertTrue(vm.allowedInviteRolesFor(techClosed).isEmpty())
    assertEquals(setOf(SchoolRole.TEACHER, SchoolRole.ADMIN_STAFF), vm.allowedInviteRolesFor(techOpen).toSet())
  }

  @Test
  fun `sign-out clears state and surfaces INDETERMINATE_PENDING_WRITES warning`() = runTest(testDispatcher) {
    val identity = VerifiedGoogleIdentity("uid_p", "principal@school.iq", "مدير", true)
    fakeAuthGateway.nextSignInResult = GoogleSignInResult.Success(identity)
    fakeFirestore.nextOutcome = PendingWritesOutcome.INDETERMINATE_PENDING_WRITES
    val vm = createViewModel()
    awaitUntil { !vm.uiState.value.isBootstrapping }
    vm.signInWithGoogle(context)
    awaitUntil { vm.uiState.value.identity != null }

    vm.signOut(context)
    awaitUntil { vm.uiState.value.lastTeardownReport != null }
    assertNull(vm.uiState.value.identity)
    assertNull(vm.uiState.value.activeSchoolSession)
    assertEquals(TeardownStatus.COMPLETED_INDETERMINATE_WRITES, vm.uiState.value.lastTeardownReport?.status)
    assertEquals(FeedbackTone.WARNING, vm.uiState.value.banner?.tone)
  }
}
