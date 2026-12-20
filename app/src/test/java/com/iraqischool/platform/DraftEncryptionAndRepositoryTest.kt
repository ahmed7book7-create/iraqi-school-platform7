package com.iraqischool.platform

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftPersistenceBlockedException
import com.iraqischool.platform.core.local.DraftReadResult
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.sync.DraftEntityType
import com.iraqischool.platform.core.sync.SyncState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
class DraftEncryptionAndRepositoryTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var db: DraftDatabase
  private lateinit var cipher: TestAesGcmDraftCipher
  private lateinit var storeScope: CoroutineScope
  private lateinit var sessionStore: SessionStateStore
  private lateinit var repository: DraftRepository
  private var opCounter = 0

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, DraftDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    cipher = TestAesGcmDraftCipher()
    storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    sessionStore = createTempSessionStore(tempFolder.root, storeScope)
    opCounter = 0
    repository = DraftRepository(
      draftDao = db.draftDao(),
      cipher = cipher,
      sessionStore = sessionStore,
      nowEpochMsProvider = { 1_760_000_000_000L },
      operationIdGenerator = { "op_test_${++opCounter}" },
    )
  }

  @After
  fun tearDown() {
    db.close()
    storeScope.cancel()
  }

  @Test
  fun `shared device mode defaults to true and blocks local draft persistence`() = runBlocking {
    val snapshot = sessionStore.readSnapshot()
    assertTrue("sharedDeviceMode must default to true", snapshot.sharedDeviceMode)

    val result = repository.createDraft(
      ownerUid = "uid_teacher_1",
      schoolId = "school_baghdad_1",
      academicYearId = "2026_2027",
      entityType = DraftEntityType.ATTENDANCE_DRAFT,
      payloadJson = """{"sectionId":"1A","absentIds":["s1"]}""",
    )
    assertTrue(result.isFailure)
    assertTrue(result.exceptionOrNull() is DraftPersistenceBlockedException)
    assertEquals(0, db.draftDao().countAllUnsynced())
  }

  @Test
  fun `draft payload is encrypted with fresh random IV and isolated per user and school`() = runBlocking {
    sessionStore.setSharedDeviceMode(false)
    val plaintext = """{"sectionId":"2B","absentIds":["student_101"]}"""

    val op1 = repository.createDraft(
      ownerUid = "uid_teacher_a",
      schoolId = "school_1",
      academicYearId = "2026_2027",
      entityType = DraftEntityType.ATTENDANCE_DRAFT,
      payloadJson = plaintext,
    ).getOrThrow()

    val op2 = repository.createDraft(
      ownerUid = "uid_teacher_a",
      schoolId = "school_1",
      academicYearId = "2026_2027",
      entityType = DraftEntityType.ATTENDANCE_DRAFT,
      payloadJson = plaintext,
    ).getOrThrow()

    val raw1 = db.draftDao().getByIdInScope(op1, "uid_teacher_a", "school_1")!!
    val raw2 = db.draftDao().getByIdInScope(op2, "uid_teacher_a", "school_1")!!

    assertFalse(raw1.encryptedPayloadBase64.contains("student_101"))
    assertNotEquals("Fresh random IV must produce distinct ciphertexts", raw1.encryptedPayloadBase64, raw2.encryptedPayloadBase64)
    assertEquals(SyncState.LOCAL, raw1.syncState)
    assertNull(raw1.serverConfirmedAtEpochMs)

    // Same user reads decrypted draft
    val readOk = repository.readDraft(op1, "uid_teacher_a", "school_1")
    assertTrue(readOk is DraftReadResult.Success)
    assertEquals(plaintext, (readOk as DraftReadResult.Success).draft.payloadJson)

    // Different user or different school sees NotFound
    assertTrue(repository.readDraft(op1, "uid_teacher_b", "school_1") is DraftReadResult.NotFound)
    assertTrue(repository.readDraft(op1, "uid_teacher_a", "school_2") is DraftReadResult.NotFound)
  }

  @Test
  fun `AAD swap attack and bit-flip tampering fail closed`() = runBlocking {
    sessionStore.setSharedDeviceMode(false)
    val opA = repository.createDraft(
      ownerUid = "uid_a",
      schoolId = "school_1",
      academicYearId = "2026_2027",
      entityType = DraftEntityType.GRADE_DRAFT,
      payloadJson = """{"examId":"midterm","score":88}""",
    ).getOrThrow()
    val rawA = db.draftDao().getByIdInScope(opA, "uid_a", "school_1")!!

    // Swap User A's ciphertext directly into User B's row (with different ownerUid AAD)
    val swapped = rawA.copy(
      clientOperationId = "op_swapped",
      ownerUid = "uid_b",
    )
    db.draftDao().insertDraft(swapped)
    val swapRead = repository.readDraft("op_swapped", "uid_b", "school_1")
    assertTrue("Swapped ciphertext across users must fail AAD check", swapRead is DraftReadResult.IntegrityFailure)

    // Flip one byte in ciphertext
    val bytes = Base64.decode(rawA.encryptedPayloadBase64, Base64.NO_WRAP)
    bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0xFF).toByte()
    val tampered = rawA.copy(
      clientOperationId = "op_tampered",
      encryptedPayloadBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
    )
    db.draftDao().insertDraft(tampered)
    val tamperRead = repository.readDraft("op_tampered", "uid_a", "school_1")
    assertTrue("Tampered ciphertext must fail GCM tag verification", tamperRead is DraftReadResult.IntegrityFailure)
  }

  @Test
  fun `clientOperationId cannot be overwritten and forbidden keys are blocked`() = runBlocking {
    sessionStore.setSharedDeviceMode(false)
    val forbidden = repository.createDraft(
      ownerUid = "uid_a",
      schoolId = "school_1",
      academicYearId = "2026_2027",
      entityType = DraftEntityType.CORRESPONDENCE_DRAFT,
      payloadJson = """{"title":"Receipt","payment":1000}""",
    )
    assertTrue(forbidden.isFailure)
    assertTrue(forbidden.exceptionOrNull() is SecurityException)

    val opId = repository.createDraft(
      ownerUid = "uid_a",
      schoolId = "school_1",
      academicYearId = "2026_2027",
      entityType = DraftEntityType.LESSON_PLAN_DRAFT,
      payloadJson = """{"unit":"1","topic":"Fractions"}""",
    ).getOrThrow()

    val original = db.draftDao().getByIdInScope(opId, "uid_a", "school_1")!!
    var constraintTriggered = false
    try {
      db.draftDao().insertDraft(original.copy(updatedAtEpochMs = 999L))
    } catch (_: SQLiteConstraintException) {
      constraintTriggered = true
    }
    assertTrue("Duplicate clientOperationId insert must ABORT", constraintTriggered)

    // Updating content preserves the exact same clientOperationId
    repository.updateDraftContent(
      clientOperationId = opId,
      ownerUid = "uid_a",
      schoolId = "school_1",
      payloadJson = """{"unit":"1","topic":"Decimals"}""",
    ).getOrThrow()

    val afterEdit = repository.readDraft(opId, "uid_a", "school_1") as DraftReadResult.Success
    assertEquals(opId, afterEdit.draft.clientOperationId)
    assertEquals("""{"unit":"1","topic":"Decimals"}""", afterEdit.draft.payloadJson)

    // Status flow reports counts properly
    val status = repository.observeStatusInScope("uid_a", "school_1").first()
    assertEquals(1, status.localCount)
    assertEquals(0, status.syncedCount)
  }
}
