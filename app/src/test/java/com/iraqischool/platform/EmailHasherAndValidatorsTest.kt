package com.iraqischool.platform

import com.iraqischool.platform.core.firestore.BatchBudget
import com.iraqischool.platform.core.firestore.FirestoreConfig
import com.iraqischool.platform.core.security.EmailHasher
import com.iraqischool.platform.core.security.InputValidators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailHasherAndValidatorsTest {

  @Test
  fun `email normalization and SHA-256 digest match canonical vector`() {
    assertEquals("teacher@school.iq", EmailHasher.normalizeEmail("  TeAcHeR@School.IQ  "))
    assertEquals(
      "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
      EmailHasher.sha256Hex("hello"),
    )
    assertEquals(
      EmailHasher.hashEmail("ADMIN@IRAQ.EDU.IQ"),
      EmailHasher.hashEmail("  admin@iraq.edu.iq\n"),
    )
    assertTrue(EmailHasher.emailsMatch("Principal@School.iq", "principal@school.iq "))
    assertFalse(EmailHasher.emailsMatch("a@b.iq", "c@b.iq"))
    assertEquals(
      EmailHasher.hashInviteCode("  AB12-CD34 "),
      EmailHasher.hashInviteCode("ab12-cd34"),
    )
  }

  @Test
  fun `validators enforce firestore rules bounds`() {
    assertTrue(InputValidators.isValidId("school_01-abc"))
    assertFalse(InputValidators.isValidId(""))
    assertFalse(InputValidators.isValidId("bad/path"))
    assertFalse(InputValidators.isValidId("a".repeat(129)))

    assertTrue(InputValidators.isValidEmail("User@Example.iq"))
    assertFalse(InputValidators.isValidEmail("invalid-email"))
    assertFalse(InputValidators.isValidEmail("a@b"))

    assertTrue(InputValidators.isValidSchoolName("ثانوية بغداد"))
    assertFalse(InputValidators.isValidSchoolName("أ"))
    assertTrue(InputValidators.isValidGovernorate("بغداد"))
    assertFalse(InputValidators.isValidGovernorate("ب"))
    assertTrue(InputValidators.isValidInviteExpiryDays(1))
    assertTrue(InputValidators.isValidInviteExpiryDays(14))
    assertFalse(InputValidators.isValidInviteExpiryDays(0))
    assertFalse(InputValidators.isValidInviteExpiryDays(15))
  }

  @Test
  fun `draft payload validator blocks forbidden sensitive keys and oversized payloads`() {
    val cleanAttendance = """{"sectionId":"sec_1a","date":"2026-10-01","presentCount":28,"absentCount":2}"""
    assertTrue(InputValidators.validateDraftPayload(cleanAttendance).isSuccess)

    assertTrue(InputValidators.validateDraftPayload("   ").isFailure)
    assertTrue(InputValidators.validateDraftPayload("""{"payment": 50000}""").isFailure)
    assertTrue(InputValidators.validateDraftPayload("""{"approvedGrade": 95}""").isFailure)
    assertTrue(InputValidators.validateDraftPayload("""{"role": "PRINCIPAL"}""").isFailure)
    assertTrue(InputValidators.validateDraftPayload("""{"password": "secret"}""").isFailure)
    assertTrue(InputValidators.validateDraftPayload("""{"pilotGrant": "g1"}""").isFailure)
    assertTrue(InputValidators.validateDraftPayload("""{"inviteCode": "xyz"}""").isFailure)

    val oversized = """{"note":"${"a".repeat(InputValidators.DRAFT_PAYLOAD_MAX_BYTES + 10)}"}"""
    assertTrue(InputValidators.validateDraftPayload(oversized).isFailure)
  }

  @Test
  fun `FirestoreConfig refuses blank or default database IDs`() {
    assertEquals(
      "ai-studio-android-b64b1a47-8408-4e3f-8613-b66124dbe5cc",
      FirestoreConfig.validateDatabaseId("ai-studio-android-b64b1a47-8408-4e3f-8613-b66124dbe5cc"),
    )
    assertThrowsState { FirestoreConfig.validateDatabaseId("") }
    assertThrowsState { FirestoreConfig.validateDatabaseId("   ") }
    assertThrowsState { FirestoreConfig.validateDatabaseId("(default)") }
    assertThrowsState { FirestoreConfig.validateDatabaseId("(DEFAULT)") }
  }

  @Test
  fun `BatchBudget enforces verified Phase 1 limits and blocks unverified bulk ops`() {
    BatchBudget.OperationBudget.CREATE_SCHOOL_WITH_GRANT.assertVerifiedAndWithinBudget(5)
    BatchBudget.OperationBudget.REDEEM_STAFF_INVITE.assertVerifiedAndWithinBudget(4)
    BatchBudget.OperationBudget.CREATE_STAFF_INVITE.assertVerifiedAndWithinBudget(2)

    assertThrowsArg {
      BatchBudget.OperationBudget.CREATE_SCHOOL_WITH_GRANT.assertVerifiedAndWithinBudget(6)
    }
    assertThrowsState {
      BatchBudget.OperationBudget.BULK_ATTENDANCE_SUBMISSION.assertVerifiedAndWithinBudget(1)
    }
    assertThrowsState {
      BatchBudget.OperationBudget.BULK_GRADE_SUBMISSION.assertVerifiedAndWithinBudget(1)
    }
  }

  private fun assertThrowsState(block: () -> Unit) {
    val failed = try {
      block()
      false
    } catch (_: IllegalStateException) {
      true
    }
    assertTrue("Expected IllegalStateException", failed)
  }

  private fun assertThrowsArg(block: () -> Unit) {
    val failed = try {
      block()
      false
    } catch (_: IllegalArgumentException) {
      true
    }
    assertTrue("Expected IllegalArgumentException", failed)
  }
}
