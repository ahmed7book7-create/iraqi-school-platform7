package com.iraqischool.platform.core.security

/**
 * Client-side input validators mirroring the exact bounds enforced in firestore.rules Rev 3.2.
 * Always complemented by authoritative server-side rules.
 */
object InputValidators {
  private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
  private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

  const val ID_MIN_LEN = 1
  const val ID_MAX_LEN = 128
  const val EMAIL_MIN_LEN = 5
  const val EMAIL_MAX_LEN = 254
  const val SCHOOL_NAME_MIN_LEN = 2
  const val SCHOOL_NAME_MAX_LEN = 120
  const val GOVERNORATE_MIN_LEN = 2
  const val GOVERNORATE_MAX_LEN = 60
  const val DISTRICT_MAX_LEN = 60
  const val DISPLAY_NAME_MIN_LEN = 1
  const val DISPLAY_NAME_MAX_LEN = 100
  const val INVITE_EXPIRY_MIN_DAYS = 1
  const val INVITE_EXPIRY_MAX_DAYS = 14
  const val ACTIVITY_ACTION_MIN_LEN = 2
  const val ACTIVITY_ACTION_MAX_LEN = 80
  const val OPERATION_ID_MIN_LEN = 4
  const val OPERATION_ID_MAX_LEN = 128
  const val ENTITY_TYPE_MIN_LEN = 2
  const val ENTITY_TYPE_MAX_LEN = 60
  const val SUMMARY_MAX_LEN = 300
  const val DRAFT_PAYLOAD_MAX_BYTES = 16 * 1024 // 16 KB hard limit for data minimization

  /**
   * Key fragments forbidden inside local Room draft payloads to prevent accidental storage of
   * financial records, approved/locked grades, credentials, permissions, or grants.
   */
  val FORBIDDEN_DRAFT_KEY_PATTERNS: Set<String> = setOf(
    "\"password\"",
    "\"idtoken\"",
    "\"accesstoken\"",
    "\"payment\"",
    "\"receipt\"",
    "\"ledger\"",
    "\"tuition\"",
    "\"salary\"",
    "\"bankaccount\"",
    "\"approvedgrade\"",
    "\"lockedgrade\"",
    "\"finalizedgrade\"",
    "\"pilotgrant\"",
    "\"invitecode\"",
    "\"role\"",
    "\"permissions\"",
    "\"allowtechadmininvites\"",
  )

  fun isValidId(id: String?): Boolean =
    !id.isNullOrEmpty() &&
      id.length in ID_MIN_LEN..ID_MAX_LEN &&
      ID_REGEX.matches(id)

  fun isValidEmail(email: String?): Boolean {
    if (email.isNullOrBlank()) return false
    val normalized = EmailHasher.normalizeEmail(email)
    return normalized.length in EMAIL_MIN_LEN..EMAIL_MAX_LEN &&
      EMAIL_REGEX.matches(normalized)
  }

  fun isValidSchoolName(name: String?): Boolean =
    name != null && name.trim().length in SCHOOL_NAME_MIN_LEN..SCHOOL_NAME_MAX_LEN

  fun isValidGovernorate(governorate: String?): Boolean =
    governorate != null && governorate.trim().length in GOVERNORATE_MIN_LEN..GOVERNORATE_MAX_LEN

  fun isValidDistrict(district: String?): Boolean =
    district == null || district.trim().length <= DISTRICT_MAX_LEN

  fun isValidDisplayName(displayName: String?): Boolean =
    displayName != null && displayName.trim().length in DISPLAY_NAME_MIN_LEN..DISPLAY_NAME_MAX_LEN

  fun isValidInviteExpiryDays(days: Int): Boolean =
    days in INVITE_EXPIRY_MIN_DAYS..INVITE_EXPIRY_MAX_DAYS

  fun isValidActivityAction(action: String?): Boolean =
    action != null && action.trim().length in ACTIVITY_ACTION_MIN_LEN..ACTIVITY_ACTION_MAX_LEN

  fun isValidOperationId(operationId: String?): Boolean =
    !operationId.isNullOrBlank() &&
      operationId.length in OPERATION_ID_MIN_LEN..OPERATION_ID_MAX_LEN &&
      ID_REGEX.matches(operationId)

  fun isValidEntityType(entityType: String?): Boolean =
    entityType != null && entityType.trim().length in ENTITY_TYPE_MIN_LEN..ENTITY_TYPE_MAX_LEN

  fun isValidSummary(summary: String?): Boolean =
    summary == null || summary.length <= SUMMARY_MAX_LEN

  /**
   * Checks that a draft JSON payload is non-blank, within the minimized size limit,
   * and does not contain forbidden sensitive domain keys.
   */
  fun validateDraftPayload(payloadJson: String): Result<Unit> {
    if (payloadJson.isBlank()) {
      return Result.failure(IllegalArgumentException("Draft payload must not be blank."))
    }
    val byteSize = payloadJson.toByteArray(Charsets.UTF_8).size
    if (byteSize > DRAFT_PAYLOAD_MAX_BYTES) {
      return Result.failure(
        IllegalArgumentException(
          "Draft payload exceeds data-minimization limit ($byteSize > $DRAFT_PAYLOAD_MAX_BYTES bytes)."
        )
      )
    }
    val compactLower = payloadJson.replace("\\s+".toRegex(), "").lowercase()
    val matchedForbidden = FORBIDDEN_DRAFT_KEY_PATTERNS.firstOrNull { compactLower.contains(it) }
    if (matchedForbidden != null) {
      return Result.failure(
        SecurityException("Draft payload contains forbidden sensitive key pattern: $matchedForbidden")
      )
    }
    return Result.success(Unit)
  }
}
