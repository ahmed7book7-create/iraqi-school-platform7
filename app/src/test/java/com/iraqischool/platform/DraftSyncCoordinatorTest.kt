package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftReadResult
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.sync.DraftEntityType
import com.iraqischool.platform.core.sync.DraftRemoteWriteRequest
import com.iraqischool.platform.core.sync.DraftRemoteWriteResponse
import com.iraqischool.platform.core.sync.DraftRemoteWriter
import com.iraqischool.platform.core.sync.DraftSyncCoordinator
import com.iraqischool.platform.core.sync.DraftSyncResult
import com.iraqischool.platform.core.sync.SyncState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DraftSyncCoordinatorTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var db: DraftDatabase
  private lateinit var storeScope: CoroutineScope
  private lateinit var sessionStore: SessionStateStore
  private lateinit var repository: DraftRepository
  private var sessionOpen = true
  private var nextOpId = "op_sync_001"

  @Before
  fun setUp() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    sessionStore = createTempSessionStore(tempFolder.root, storeScope)
    sessionStore.setSharedDeviceMode(false)
    sessionOpen = true
    repository = DraftRepository(
      draftDao = db.draftDao(),
      cipher = TestAesGcmDraftCipher(),
      sessionStore = sessionStore,
      nowEpochMsProvider = { 1_760_000_000_000L },
      operationIdGenerator = { nextOpId },
    )
  }

  @After
  fun tearDown() {
    db.close()
    storeScope.cancel()
  }

  @Test
  fun `transient failure keeps PENDING_SYNC and identical clientOperationId with server idempotency`() = runBlocking {
    val seenOpIds = mutableListOf<String>()
    val serverCommitted = mutableMapOf<String, Long>()
    var callCount = 0

    val writer = object : DraftRemoteWriter {
      override suspend fun submitDraftIdempotently(
        request: DraftRemoteWriteRequest,
      ): DraftRemoteWriteResponse {
        callCount++
        seenOpIds.add(request.clientOperationId)
        val existingTs = serverCommitted[request.clientOperationId]
        if (existingTs != null) {
          return DraftRemoteWriteResponse.Confirmed(
            serverConfirmedAtEpochMs = existingTs,
            wasDuplicate = true,
          )
        }
        return when (callCount) {
          1 -> DraftRemoteWriteResponse.TransientFailure("UNAVAILABLE", "Network dropped")
          2 -> {
            // Simulate server committed write BEFORE response was lost!
            serverCommitted[request.clientOperationId] = 1_760_000_009_999L
            DraftRemoteWriteResponse.TransientFailure("DEADLINE_EXCEEDED", "Ack timed out")
          }
          else -> DraftRemoteWriteResponse.Confirmed(
            serverConfirmedAtEpochMs = 1_760_000_009_999L,
            wasDuplicate = false,
          )
        }
      }
    }

    val coordinator = DraftSyncCoordinator(
      draftDao = db.draftDao(),
      draftRepository = repository,
      remoteWriter = writer,
      isSessionAcceptingOperations = { sessionOpen },
    )

    val opId = repository.createDraft(
      ownerUid = "uid_t1",
      schoolId = "school_1",
      academicYearId = "2026_2027",
      entityType = DraftEntityType.ATTENDANCE_DRAFT,
      payloadJson = """{"section":"3A","present":25}""",
    ).getOrThrow()

    // Attempt 1: transient failure -> stays PENDING_SYNC
    val r1 = coordinator.syncSingleDraft(opId, "uid_t1", "school_1")
    assertTrue(r1 is DraftSyncResult.RetryingLater)
    assertEquals(1, (r1 as DraftSyncResult.RetryingLater).attemptCount)
    assertEquals(SyncState.PENDING_SYNC, db.draftDao().getByIdInScope(opId, "uid_t1", "school_1")!!.syncState)

    // Attempt 2: server committed then timed out -> stays PENDING_SYNC
    val r2 = coordinator.syncSingleDraft(opId, "uid_t1", "school_1")
    assertTrue(r2 is DraftSyncResult.RetryingLater)
    assertEquals(2, (r2 as DraftSyncResult.RetryingLater).attemptCount)

    // Attempt 3: server recognizes duplicate operationId -> executes ONCE and confirms SYNCED
    val r3 = coordinator.syncSingleDraft(opId, "uid_t1", "school_1")
    assertTrue(r3 is DraftSyncResult.Synced)
    val synced = r3 as DraftSyncResult.Synced
    assertTrue(synced.wasDuplicateOnServer)
    assertEquals(1_760_000_009_999L, synced.serverConfirmedAtEpochMs)
    assertEquals(1, serverCommitted.size)
    assertEquals(listOf(opId, opId, opId), seenOpIds)

    val stored = db.draftDao().getByIdInScope(opId, "uid_t1", "school_1")!!
    assertEquals(SyncState.SYNCED, stored.syncState)
    assertEquals(1_760_000_009_999L, stored.serverConfirmedAtEpochMs)
    assertEquals(3, stored.attemptCount)
  }

  @Test
  fun `VERSION_CONFLICT marks draft REJECTED with encrypted rejection reason`() = runBlocking {
    val writer = object : DraftRemoteWriter {
      override suspend fun submitDraftIdempotently(
        request: DraftRemoteWriteRequest,
      ): DraftRemoteWriteResponse = DraftRemoteWriteResponse.Rejected(
        code = "VERSION_CONFLICT",
        message = "Draft base version 1 is older than server version 2.",
      )
    }

    val coordinator = DraftSyncCoordinator(
      draftDao = db.draftDao(),
      draftRepository = repository,
      remoteWriter = writer,
      isSessionAcceptingOperations = { sessionOpen },
    )

    val opId = repository.createDraft(
      ownerUid = "uid_t1",
      schoolId = "school_1",
      academicYearId = "2026_2027",
      entityType = DraftEntityType.GRADE_DRAFT,
      payloadJson = """{"studentId":"s1","draftScore":18}""",
      baseVersion = 1,
    ).getOrThrow()

    val res = coordinator.syncSingleDraft(opId, "uid_t1", "school_1")
    assertTrue(res is DraftSyncResult.Rejected)
    assertEquals("VERSION_CONFLICT", (res as DraftSyncResult.Rejected).rejectionCode)

    val raw = db.draftDao().getByIdInScope(opId, "uid_t1", "school_1")!!
    assertEquals(SyncState.REJECTED, raw.syncState)
    assertTrue(raw.encryptedRejectionMessageBase64 != null)
    assertTrue(!raw.encryptedRejectionMessageBase64!!.contains("older than server"))

    val read = repository.readDraft(opId, "uid_t1", "school_1") as DraftReadResult.Success
    assertEquals("Draft base version 1 is older than server version 2.", read.draft.rejectionMessage)
  }

  @Test
  fun `cross-account, cross-school, and closing-session sync calls are blocked`() = runBlocking {
    var remoteCalls = 0
    val writer = object : DraftRemoteWriter {
      override suspend fun submitDraftIdempotently(
        request: DraftRemoteWriteRequest,
      ): DraftRemoteWriteResponse {
        remoteCalls++
        return DraftRemoteWriteResponse.Confirmed(serverConfirmedAtEpochMs = 1234L)
      }
    }
    val coordinator = DraftSyncCoordinator(
      draftDao = db.draftDao(),
      draftRepository = repository,
      remoteWriter = writer,
      isSessionAcceptingOperations = { sessionOpen },
    )

    val opId = repository.createDraft(
      ownerUid = "uid_a",
      schoolId = "school_1",
      academicYearId = "2026_2027",
      entityType = DraftEntityType.TASK_DRAFT,
      payloadJson = """{"title":"Prepare quiz"}""",
    ).getOrThrow()

    // Different user blocked
    assertTrue(coordinator.syncSingleDraft(opId, "uid_b", "school_1") is DraftSyncResult.BlockedIdentityMismatch)
    // Different school blocked
    assertTrue(coordinator.syncSingleDraft(opId, "uid_a", "school_2") is DraftSyncResult.BlockedIdentityMismatch)
    // Closing session blocked
    sessionOpen = false
    assertTrue(coordinator.syncSingleDraft(opId, "uid_a", "school_1") is DraftSyncResult.BlockedSessionClosing)
    assertEquals(0, remoteCalls)
  }
}
