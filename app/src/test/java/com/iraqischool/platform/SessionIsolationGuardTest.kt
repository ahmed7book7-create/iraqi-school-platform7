package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.auth.AuthSessionController
import com.iraqischool.platform.core.auth.SessionGateDecision
import com.iraqischool.platform.core.auth.SessionIsolationGuard
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.firestore.FirestoreLifecycleController
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.sync.DraftEntityType
import com.iraqischool.platform.core.sync.PendingWritesOutcome
import com.iraqischool.platform.core.sync.TeardownStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SessionIsolationGuardTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context
  private lateinit var db: DraftDatabase
  private lateinit var storeScope: CoroutineScope
  private lateinit var sessionStore: SessionStateStore
  private lateinit var repository: DraftRepository
  private lateinit var fakeCacheDir: File

  private class FakeFirestoreLifecycle(
    var nextOutcome: PendingWritesOutcome = PendingWritesOutcome.CONFIRMED,
  ) : FirestoreLifecycleController {
    val events = mutableListOf<String>()
    override var isAcceptingOperations: Boolean = true

    override fun beginClosing() {
      isAcceptingOperations = false
      events.add("beginClosing")
    }

    override suspend fun awaitPendingWritesAndTerminate(waitTimeoutMs: Long): PendingWritesOutcome {
      events.add("awaitPendingWritesAndTerminate:$waitTimeoutMs")
      isAcceptingOperations = false
      return nextOutcome
    }

    override fun reopenSession() {
      isAcceptingOperations = true
      events.add("reopenSession")
    }
  }

  private class FakeAuthController(
    override var currentUid: String? = "uid_a",
    override var currentNormalizedEmail: String? = "a@school.iq",
    override var isCurrentEmailVerified: Boolean = true,
  ) : AuthSessionController {
    var signOutCalls = 0
    override suspend fun clearCredentialsAndSignOut(context: Context): Boolean {
      signOutCalls++
      currentUid = null
      currentNormalizedEmail = null
      isCurrentEmailVerified = false
      return true
    }
  }

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    sessionStore = createTempSessionStore(tempFolder.root, storeScope)
    repository = DraftRepository(
      draftDao = db.draftDao(),
      cipher = TestAesGcmDraftCipher(),
      sessionStore = sessionStore,
    )
    fakeCacheDir = tempFolder.newFolder("temp_cache")
    File(fakeCacheDir, "preview.tmp").writeText("sensitive-temp")
  }

  @After
  fun tearDown() {
    db.close()
    storeScope.cancel()
  }

  @Test
  fun `cold start with wipePending fails closed until recovery completes`() = runBlocking {
    val firestore = FakeFirestoreLifecycle()
    val auth = FakeAuthController("uid_a")
    val guard = SessionIsolationGuard(
      sessionStore = sessionStore,
      firestoreController = firestore,
      authController = auth,
      localDraftWiper = repository,
      cacheDirProvider = { fakeCacheDir },
    )

    sessionStore.setSharedDeviceMode(false)
    repository.createDraft(
      ownerUid = "uid_a",
      schoolId = "school_1",
      academicYearId = "2026_2027",
      entityType = DraftEntityType.QUESTION_DRAFT,
      payloadJson = """{"prompt":"Q1"}""",
    ).getOrThrow()
    sessionStore.markWipePending(true)

    assertEquals(
      SessionGateDecision.REQUIRE_WIPE_RECOVERY,
      guard.evaluateSessionGate("uid_a", "school_1"),
    )
    assertFalse(guard.openAuthorizedSession("uid_a", "school_1"))

    val report = guard.runWipePendingRecovery(context, waitTimeoutMs = 1_500L)
    assertEquals(TeardownStatus.COMPLETED_CONFIRMED, report.status)
    assertTrue(report.draftsPurged)
    assertTrue(report.tempCacheCleared)
    assertTrue(report.authSignedOut)
    assertEquals(0, db.draftDao().countAllUnsynced())
    assertFalse(sessionStore.readSnapshot().wipePending)
    assertEquals(0, fakeCacheDir.listFiles()?.size ?: 0)
  }

  @Test
  fun `sign-out blocks ops first and records INDETERMINATE_PENDING_WRITES on timeout`() = runBlocking {
    val firestore = FakeFirestoreLifecycle(
      nextOutcome = PendingWritesOutcome.INDETERMINATE_PENDING_WRITES,
    )
    val auth = FakeAuthController("uid_a")
    val guard = SessionIsolationGuard(
      sessionStore = sessionStore,
      firestoreController = firestore,
      authController = auth,
      localDraftWiper = repository,
      cacheDirProvider = { fakeCacheDir },
    )

    assertTrue(guard.openAuthorizedSession("uid_a", "school_1"))
    assertTrue(guard.isSessionOpen)
    firestore.events.clear()

    val report = guard.signOutAndIsolate(context, waitTimeoutMs = 800L)
    assertFalse(guard.isSessionOpen)
    assertEquals(TeardownStatus.COMPLETED_INDETERMINATE_WRITES, report.status)
    assertEquals(PendingWritesOutcome.INDETERMINATE_PENDING_WRITES, report.pendingWritesOutcome)
    assertEquals(listOf("beginClosing", "awaitPendingWritesAndTerminate:800"), firestore.events)
    assertEquals(1, auth.signOutCalls)
    assertTrue(report.draftsPurged) // sharedDeviceMode defaults to true

    val postMeta = sessionStore.readSnapshot()
    assertTrue(postMeta.hasIndeterminatePendingWrites)
    assertFalse(postMeta.wipePending)
    assertNull(postMeta.lastAuthorizedUid)
    assertNull(postMeta.lastAuthorizedSchoolId)
    assertTrue("sharedDeviceMode preference stays protected", postMeta.sharedDeviceMode)
  }

  @Test
  fun `account and school switches require explicit teardown isolation`() = runBlocking {
    val firestore = FakeFirestoreLifecycle(PendingWritesOutcome.CONFIRMED)
    val auth = FakeAuthController("uid_a")
    val guard = SessionIsolationGuard(
      sessionStore = sessionStore,
      firestoreController = firestore,
      authController = auth,
      localDraftWiper = repository,
      cacheDirProvider = { fakeCacheDir },
    )

    assertTrue(guard.openAuthorizedSession("uid_a", "school_1"))

    assertEquals(
      SessionGateDecision.REQUIRE_ACCOUNT_SWITCH_TEARDOWN,
      guard.evaluateSessionGate("uid_b", "school_1"),
    )
    assertEquals(
      SessionGateDecision.REQUIRE_SCHOOL_SWITCH_TEARDOWN,
      guard.evaluateSessionGate("uid_a", "school_2"),
    )

    val switchReport = guard.switchSchoolAndIsolate(context, "school_2", waitTimeoutMs = 1_000L)
    assertEquals(TeardownStatus.COMPLETED_CONFIRMED, switchReport.status)
    assertEquals(0, auth.signOutCalls) // Same user remains authenticated
    assertTrue(guard.isSessionOpen)
    assertEquals("school_2", sessionStore.readSnapshot().lastAuthorizedSchoolId)
    assertEquals("uid_a", sessionStore.readSnapshot().lastAuthorizedUid)
  }
}
