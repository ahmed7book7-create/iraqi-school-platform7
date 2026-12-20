package com.iraqischool.platform.core.firestore

/**
 * Verified WriteBatch budgets for Phase 1 atomic operations.
 * Future bulk operations remain explicitly gated behind Emulator proof.
 */
object BatchBudget {
  const val CREATE_SCHOOL_MAX_WRITES = 5
  const val REDEEM_INVITE_MAX_WRITES = 4
  const val CREATE_INVITE_MAX_WRITES = 2
  const val REVOKE_INVITE_MAX_WRITES = 2
  const val UPDATE_MEMBER_MAX_WRITES = 2

  /** Enterprise Firestore limit: max 20 document access calls per rule evaluation. */
  const val MAX_SECURITY_RULE_ACCESS_CALLS = 20

  enum class VerificationStatus {
    VERIFIED_ON_ENTERPRISE_EMULATOR,
    UNVERIFIED_REQUIRES_EMULATOR_PROOF,
  }

  enum class OperationBudget(
    val maxWrites: Int?,
    val maxRuleAccessCallsObserved: Int?,
    val verificationStatus: VerificationStatus,
  ) {
    CREATE_SCHOOL_WITH_GRANT(
      maxWrites = CREATE_SCHOOL_MAX_WRITES,
      maxRuleAccessCallsObserved = 6,
      verificationStatus = VerificationStatus.VERIFIED_ON_ENTERPRISE_EMULATOR,
    ),
    REDEEM_STAFF_INVITE(
      maxWrites = REDEEM_INVITE_MAX_WRITES,
      maxRuleAccessCallsObserved = 5,
      verificationStatus = VerificationStatus.VERIFIED_ON_ENTERPRISE_EMULATOR,
    ),
    CREATE_STAFF_INVITE(
      maxWrites = CREATE_INVITE_MAX_WRITES,
      maxRuleAccessCallsObserved = null,
      verificationStatus = VerificationStatus.VERIFIED_ON_ENTERPRISE_EMULATOR,
    ),
    BULK_ATTENDANCE_SUBMISSION(
      maxWrites = null,
      maxRuleAccessCallsObserved = null,
      verificationStatus = VerificationStatus.UNVERIFIED_REQUIRES_EMULATOR_PROOF,
    ),
    BULK_GRADE_SUBMISSION(
      maxWrites = null,
      maxRuleAccessCallsObserved = null,
      verificationStatus = VerificationStatus.UNVERIFIED_REQUIRES_EMULATOR_PROOF,
    );

    fun assertVerifiedAndWithinBudget(plannedWrites: Int) {
      check(verificationStatus == VerificationStatus.VERIFIED_ON_ENTERPRISE_EMULATOR) {
        "Batch operation $name is not yet verified on the Firestore Enterprise Emulator."
      }
      val limit = checkNotNull(maxWrites) { "No maxWrites budget defined for $name." }
      require(plannedWrites in 1..limit) {
        "Planned writes ($plannedWrites) exceed approved budget ($limit) for $name."
      }
    }
  }
}
