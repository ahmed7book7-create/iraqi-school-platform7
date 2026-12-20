package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.firestore.FirebaseFirestoreException
import com.iraqischool.platform.core.auth.AuthSessionController
import com.iraqischool.platform.core.auth.AuthStateEvent
import com.iraqischool.platform.core.auth.CredentialManagerAuthHelper
import com.iraqischool.platform.core.auth.GoogleSignInResult
import com.iraqischool.platform.core.auth.SessionIsolationGuard
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.auth.VerifiedGoogleIdentity
import com.iraqischool.platform.core.firestore.FirestoreLifecycleController
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.model.ActivityEntityType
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
import com.iraqischool.platform.core.onboarding.SchoolOnboardingRepository
import com.iraqischool.platform.core.onboarding.SchoolOnboardingRepository.ErrorContext
import com.iraqischool.platform.core.onboarding.VerifiedInvitePreview
import com.iraqischool.platform.core.onboarding.VerifiedSchoolSession
import com.iraqischool.platform.core.security.InputValidators
import com.iraqischool.platform.core.sync.PendingWritesOutcome
import com.iraqischool.platform.core.sync.TeardownReport
import com.iraqischool.platform.core.sync.TeardownStatus
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.GoogleAuthGateway
import com.iraqischool.platform.ui.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class TargetedFixesTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val testDispatcher = StandardTestDispatcher()
  private lateinit var context: Context
  private lateinit var db: DraftDatabase
  private lateinit var storeScope: CoroutineScope
  private lateinit var sessionStore: SessionStateStore
  private lateinit var fakeFirestore: TrackingLifecycle
  private lateinit var fakeAuthController: FakeAuthController
  private lateinit var fakeAuthGateway: ListenerAuthGateway
  private lateinit var fakeOnboarding: TrackingOnboarding
  private lateinit var guard: SessionIsolationGuard

  private class TrackingLifecycle : FirestoreLifecycleController {
    val events = mutableListOf<String>()
    override var isAcceptingOperations: Boolean = true
    override fun beginClosing() {
      isAcceptingOperations = false
      events.add("beginClosing")
    }
    override suspend fun awaitPendingWritesAndTerminate(waitTimeoutMs: Long): PendingWritesOutcome {
      isAcceptingOperations = false
      events.add("terminate")
      return PendingWritesOutcome.CONFIRMED
    }
    override fun reopenSession() {
      isAcceptingOperations = true
      events.add("reopen")
    }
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

  private class ListenerAuthGateway(
    var current: VerifiedGoogleIdentity? = null,
    var nextSignInResult: GoogleSignInResult = GoogleSignInResult.Cancelled,
  ) : GoogleAuthGateway {
    var listener: ((AuthStateEvent) -> Unit)? = null
    var removeCount = 0

    override fun currentVerifiedIdentity(): VerifiedGoogleIdentity? = current
    override suspend fun signInInteractive(context: Context): GoogleSignInResult = nextSignInResult
    override fun observeAuthState(onStateChanged: (AuthStateEvent) -> Unit): () -> Unit {
      listener = onStateChanged
      return {
        removeCount++
        listener = null
      }
    }

    fun emit(event: AuthStateEvent) {
      listener?.invoke(event)
    }
  }

  private class TrackingOnboarding : OnboardingDataSource {
    val callLog = mutableListOf<String>()
    var verifyMembershipHandler: (String, String) -> OnboardingResult<VerifiedSchoolSession> = { _, _ ->
      OnboardingResult.Error(OnboardingError.NotFound())
    }

    override suspend fun fetchSchoolDiscoveryLinks(uid: String) =
      OnboardingResult.Success(emptyList<UserSchoolLink>())

    override suspend fun verifySchoolMembershipFromServer(schoolId: String, uid: String): OnboardingResult<VerifiedSchoolSession> {
      callLog.add("verify:$schoolId")
      return verifyMembershipHandler(schoolId, uid)
    }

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
    ) = OnboardingResult.Success(CreatedInviteOutput("inv", "IRQ-AAAA-BBBB", request.targetEmail, request.role, 9999L))

    override suspend fun revokeInvite(schoolId: String, invite: SchoolInvite, actor: SchoolMember) =
      OnboardingResult.Success(Unit)

    override suspend fun verifyInviteFromServer(schoolId: String, plaintextInviteCode: String, verifiedEmailLower: String) =
      OnboardingResult.Error(OnboardingError.NotFound())

    override suspend fun redeemInvite(
      preview: VerifiedInvitePreview,
      userUid: String,
      verifiedEmailLower: String,
      displayName: String,
    ) = OnboardingResult.Error(OnboardingError.PermissionDenied())
  }

  private fun sessionFor(schoolId: String, uid: String = "uid_1") = VerifiedSchoolSession(
    school = School(schoolId = schoolId, name = "مدرسة $schoolId", governorate = "بغداد"),
    member = SchoolMember(uid = uid, role = SchoolRole.PRINCIPAL.name, status = MemberStatus.ACTIVE.name, displayName = "مدير"),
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

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    sessionStore = createTempSessionStore(tempFolder.root, storeScope)
    fakeFirestore = TrackingLifecycle()
    fakeAuthController = FakeAuthController(currentUid = "uid_1", currentNormalizedEmail = "u@school.iq", isCurrentEmailVerified = true)
    fakeAuthGateway = ListenerAuthGateway()
    fakeOnboarding = TrackingOnboarding()
    val repo = DraftRepository(db.draftDao(), TestAesGcmDraftCipher(), sessionStore)
    guard = SessionIsolationGuard(
      sessionStore = sessionStore,
      firestoreController = fakeFirestore,
      authController = fakeAuthController,
      localDraftWiper = repo,
      cacheDirProvider = { tempFolder.newFolder("fix_cache_${System.nanoTime()}") },
    )
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    db.close()
    storeScope.cancel()
  }

  // --- R2: 14-day invite clock-skew buffer ---

  @Test
  fun `R2 14-day invite expiry subtracts 5-minute safety buffer while shorter durations stay exact`() {
    val serverNowMs = 1_800_000_000_000L
    val fourteenDaysMs = 14L * SchoolOnboardingRepository.DAY_MS

    // Device clock ahead by +1s, +60s, +4m59s, +5m00s
    for (skewMs in listOf(1_000L, 60_000L, 299_000L, 300_000L)) {
      val expiresAt = SchoolOnboardingRepository.computeInviteExpiresAtEpochMs(
        expiryDays = 14,
        nowEpochMs = serverNowMs + skewMs,
      )
      assertTrue("ExpiresAt must remain strictly in the future for skew=$skewMs", expiresAt > serverNowMs)
      assertTrue(
        "ExpiresAt must be <= serverNow + 14d for skew=$skewMs",
        expiresAt <= serverNowMs + fourteenDaysMs,
      )
    }

    // Shorter durations do not subtract buffer
    val sevenDayExpiry = SchoolOnboardingRepository.computeInviteExpiresAtEpochMs(7, serverNowMs)
    assertEquals(serverNowMs + 7L * SchoolOnboardingRepository.DAY_MS, sevenDayExpiry)
    val threeDayExpiry = SchoolOnboardingRepository.computeInviteExpiresAtEpochMs(3, serverNowMs)
    assertEquals(serverNowMs + 3L * SchoolOnboardingRepository.DAY_MS, threeDayExpiry)

    // Extreme skew beyond buffer (> +5m) exceeds server window as expected
    val extremeSkewExpiry = SchoolOnboardingRepository.computeInviteExpiresAtEpochMs(
      expiryDays = 14,
      nowEpochMs = serverNowMs + 6 * 60 * 1000L,
    )
    assertTrue(extremeSkewExpiry > serverNowMs + fourteenDaysMs)
  }

  // --- R5: selectAndVerifySchool must NOT persist lastAuthorizedSchoolId before server verification ---

  @Test
  fun `R5 failed school switch never persists unauthorized schoolId in DataStore`() = runTest(testDispatcher) {
    val identity = VerifiedGoogleIdentity("uid_1", "u@school.iq", "مدير", true)
    fakeAuthGateway.nextSignInResult = GoogleSignInResult.Success(identity)
    fakeOnboarding.verifyMembershipHandler = { schoolId, uid ->
      if (schoolId == "school_1") OnboardingResult.Success(sessionFor("school_1", uid))
      else OnboardingResult.Error(OnboardingError.PermissionDenied())
    }

    val vm = MainViewModel(fakeOnboarding, fakeAuthGateway, guard, sessionStore)
    awaitUntil { !vm.uiState.value.isBootstrapping }
    vm.signInWithGoogle(context)
    awaitUntil { vm.uiState.value.identity != null }

    // Authorize school_1 first
    vm.selectAndVerifySchool(context, "school_1")
    awaitUntil { vm.uiState.value.activeSchoolSession?.school?.schoolId == "school_1" }
    assertEquals("school_1", runBlocking { sessionStore.readSnapshot().lastAuthorizedSchoolId })

    // Attempt switch to unauthorized school_2 -> MUST NOT overwrite lastAuthorizedSchoolId
    fakeFirestore.events.clear()
    vm.selectAndVerifySchool(context, "school_2")
    awaitUntil { !vm.uiState.value.isVerifyingMembership && vm.uiState.value.banner != null }

    assertEquals(
      "Unauthorized school_2 MUST NEVER be recorded in lastAuthorizedSchoolId",
      "school_1",
      runBlocking { sessionStore.readSnapshot().lastAuthorizedSchoolId },
    )
    assertEquals(
      "Teardown must NOT run before server membership verification succeeds",
      emptyList<String>(),
      fakeFirestore.events,
    )
    assertEquals(FeedbackTone.ERROR, vm.uiState.value.banner?.tone)

    // Leave school_1 to selector, then fail verification on school_2 -> marker stays school_1
    vm.leaveActiveSchoolToSelector()
    awaitUntil { vm.uiState.value.activeSchoolSession == null }
    vm.selectAndVerifySchool(context, "school_2")
    awaitUntil { !vm.uiState.value.isVerifyingMembership && vm.uiState.value.banner != null }
    assertEquals("school_1", runBlocking { sessionStore.readSnapshot().lastAuthorizedSchoolId })
    assertNull(vm.uiState.value.activeSchoolSession)

    // Now verify authorized school_3 -> verifies FIRST, THEN isolates school_1, THEN records school_3
    fakeOnboarding.verifyMembershipHandler = { schoolId, uid ->
      OnboardingResult.Success(sessionFor(schoolId, uid))
    }
    fakeOnboarding.callLog.clear()
    fakeFirestore.events.clear()
    vm.selectAndVerifySchool(context, "school_3")
    awaitUntil { vm.uiState.value.activeSchoolSession?.school?.schoolId == "school_3" }
    assertEquals("school_3", runBlocking { sessionStore.readSnapshot().lastAuthorizedSchoolId })
    assertTrue(fakeOnboarding.callLog.contains("verify:school_3"))
    assertTrue(fakeFirestore.events.contains("beginClosing"))
    assertTrue(fakeFirestore.events.contains("terminate"))
  }

  // --- R7: tailored anti-enumeration PERMISSION_DENIED error messages ---

  @Test
  fun `R7 PERMISSION_DENIED returns tailored non-enumerating Arabic messages without leaking internals`() {
    val grantMsg = SchoolOnboardingRepository.mapFirestoreErrorCode(
      code = FirebaseFirestoreException.Code.PERMISSION_DENIED,
      context = ErrorContext.PILOT_GRANT_LOOKUP,
    ).arabicMessage
    val inviteLookupMsg = SchoolOnboardingRepository.mapFirestoreErrorCode(
      code = FirebaseFirestoreException.Code.PERMISSION_DENIED,
      context = ErrorContext.INVITE_LOOKUP,
    ).arabicMessage
    val inviteCreateMsg = SchoolOnboardingRepository.mapFirestoreErrorCode(
      code = FirebaseFirestoreException.Code.PERMISSION_DENIED,
      context = ErrorContext.INVITE_CREATE,
    ).arabicMessage
    val inviteRedeemMsg = SchoolOnboardingRepository.mapFirestoreErrorCode(
      code = FirebaseFirestoreException.Code.PERMISSION_DENIED,
      context = ErrorContext.INVITE_REDEEM,
    ).arabicMessage

    assertNotEquals(grantMsg, inviteLookupMsg)
    assertTrue(grantMsg.contains("التصريح"))
    assertTrue(inviteLookupMsg.contains("الدعوة"))
    assertTrue(inviteCreateMsg.contains("14"))
    assertTrue(inviteRedeemMsg.contains("قبول الدعوة"))

    for (msg in listOf(grantMsg, inviteLookupMsg, inviteCreateMsg, inviteRedeemMsg)) {
      assertFalse(msg.contains("pilotGrants"))
      assertFalse(msg.contains("schools/"))
      assertFalse(msg.contains("@"))
    }

    assertTrue(
      SchoolOnboardingRepository.mapFirestoreErrorCode(FirebaseFirestoreException.Code.UNAVAILABLE)
        is OnboardingError.NetworkUnavailable
    )
    assertTrue(
      SchoolOnboardingRepository.mapFirestoreErrorCode(FirebaseFirestoreException.Code.ABORTED)
        is OnboardingError.ConflictOrUsed
    )
    assertTrue(
      SchoolOnboardingRepository.mapFirestoreErrorCode(FirebaseFirestoreException.Code.UNAUTHENTICATED)
        is OnboardingError.PermissionDenied
    )
  }

  // --- R8: AuthStateListener monitoring & fail-closed revocation / account switch ---

  @Test
  fun `R8 AuthStateListener revokes session safely on sign-out, unverified email, and background account switch`() = runTest(testDispatcher) {
    var revocationCalls = 0
    var revocationCompleted = 0
    val identity = VerifiedGoogleIdentity("uid_1", "u@school.iq", "مدير", true)
    fakeAuthGateway.nextSignInResult = GoogleSignInResult.Success(identity)
    fakeOnboarding.verifyMembershipHandler = { schoolId, uid ->
      OnboardingResult.Success(sessionFor(schoolId, uid))
    }

    val vm = MainViewModel(
      onboarding = fakeOnboarding,
      authGateway = fakeAuthGateway,
      sessionIsolationGuard = guard,
      sessionStateStore = sessionStore,
      externalRevocationHandler = {
        revocationCalls++
        val report = guard.signOutAndIsolate(context)
        revocationCompleted++
        report
      },
    )
    awaitUntil { !vm.uiState.value.isBootstrapping }
    vm.signInWithGoogle(context)
    awaitUntil { vm.uiState.value.identity != null }
    vm.selectAndVerifySchool(context, "school_1")
    awaitUntil { vm.uiState.value.activeSchoolSession != null }

    // 1. Background sign-out / revocation
    fakeAuthGateway.emit(AuthStateEvent.SignedOut)
    awaitUntil { revocationCompleted == 1 && vm.uiState.value.lastTeardownReport != null }
    assertEquals(1, revocationCalls)
    assertNull(vm.uiState.value.identity)
    assertNull(vm.uiState.value.activeSchoolSession)
    assertEquals(FeedbackTone.WARNING, vm.uiState.value.banner?.tone)
    assertEquals(TeardownStatus.COMPLETED_CONFIRMED, vm.uiState.value.lastTeardownReport?.status)

    // 2. Re-enter and simulate background account switch (uid_1 -> uid_2)
    fakeAuthController.currentUid = "uid_1"
    vm.signInWithGoogle(context)
    awaitUntil { vm.uiState.value.identity?.uid == "uid_1" }
    val otherAccount = VerifiedGoogleIdentity("uid_2", "other@school.iq", "حساب آخر", true)
    fakeAuthGateway.emit(AuthStateEvent.Authenticated(otherAccount))
    awaitUntil { revocationCompleted == 2 && vm.uiState.value.banner?.message?.contains("تبديل حساب") == true }
    assertEquals(2, revocationCalls)
    assertNull(vm.uiState.value.identity)
    assertEquals(FeedbackTone.WARNING, vm.uiState.value.banner?.tone)
    assertTrue(vm.uiState.value.banner?.message?.contains("تبديل حساب") == true)

    // 3. Re-enter and simulate email verification loss
    fakeAuthController.currentUid = "uid_1"
    vm.signInWithGoogle(context)
    awaitUntil { vm.uiState.value.identity?.uid == "uid_1" }
    fakeAuthGateway.emit(AuthStateEvent.UnverifiedSession("uid_1"))
    awaitUntil { revocationCompleted == 3 && vm.uiState.value.banner?.tone == FeedbackTone.ERROR }
    assertEquals(3, revocationCalls)
    assertNull(vm.uiState.value.identity)
    assertEquals(FeedbackTone.ERROR, vm.uiState.value.banner?.tone)

    // Verify listener unregisters cleanly on ViewModel.onCleared()
    val clearedMethod = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("onCleared")
    clearedMethod.isAccessible = true
    clearedMethod.invoke(vm)
    assertEquals(1, fakeAuthGateway.removeCount)
  }

  @Test
  fun `R8 CredentialManagerAuthHelper addAuthStateListener fails safe when FirebaseApp is uninitialized`() {
    val helper = CredentialManagerAuthHelper()
    val unsubscribe = helper.addAuthStateListener {}
    assertNotNull(unsubscribe)
    unsubscribe()
    assertEquals(AuthStateEvent.SignedOut, helper.mapUserToAuthStateEvent(null))
  }

  // --- R10: fetchSchoolInvites bounded limit ---

  @Test
  fun `R10 MAX_FETCH_INVITES_LIMIT is strictly bounded`() {
    assertEquals(50L, SchoolOnboardingRepository.MAX_FETCH_INVITES_LIMIT)
    assertTrue(SchoolOnboardingRepository.MAX_FETCH_INVITES_LIMIT in 1L..100L)
  }

  // --- R11: canonical entityType & legacy compatibility ---

  @Test
  fun `R11 ActivityEntityType standardizes UPPER_SNAKE_CASE and canonicalizes legacy values`() {
    assertEquals("SCHOOL", ActivityEntityType.SCHOOL)
    assertEquals("SCHOOL_MEMBER", ActivityEntityType.SCHOOL_MEMBER)
    assertEquals("SCHOOL_INVITE", ActivityEntityType.SCHOOL_INVITE)

    assertTrue(InputValidators.isValidEntityType(ActivityEntityType.SCHOOL))
    assertTrue(InputValidators.isValidEntityType(ActivityEntityType.SCHOOL_MEMBER))
    assertTrue(InputValidators.isValidEntityType(ActivityEntityType.SCHOOL_INVITE))

    assertEquals(ActivityEntityType.SCHOOL, ActivityEntityType.canonicalize("School"))
    assertEquals(ActivityEntityType.SCHOOL_MEMBER, ActivityEntityType.canonicalize("SchoolMember"))
    assertEquals(ActivityEntityType.SCHOOL_MEMBER, ActivityEntityType.canonicalize("MEMBER"))
    assertEquals(ActivityEntityType.SCHOOL_INVITE, ActivityEntityType.canonicalize("INVITE"))
    assertEquals(ActivityEntityType.SCHOOL_INVITE, ActivityEntityType.canonicalize("SchoolInvite"))
    assertEquals("ATTENDANCE_DRAFT", ActivityEntityType.canonicalize("attendance_draft"))
  }
}
