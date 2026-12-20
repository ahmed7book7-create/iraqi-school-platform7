package com.iraqischool.platform.core.security

import java.security.MessageDigest
import java.util.Locale

/**
 * Normalizes emails and invite codes and computes SHA-256 hex digests.
 * Matches the normalization used in firestore.test.js and firestore.rules (`email.lower()`).
 */
object EmailHasher {
  private const val SHA_256 = "SHA-256"

  fun normalizeEmail(email: String): String =
    email.trim().lowercase(Locale.ROOT)

  fun normalizeInviteCode(code: String): String =
    code.trim().lowercase(Locale.ROOT)

  fun sha256Hex(raw: String): String {
    val digest = MessageDigest.getInstance(SHA_256).digest(raw.toByteArray(Charsets.UTF_8))
    return buildString(digest.size * 2) {
      for (byte in digest) {
        val hex = (byte.toInt() and 0xFF).toString(16)
        if (hex.length == 1) append('0')
        append(hex)
      }
    }
  }

  fun hashEmail(email: String): String {
    val normalized = normalizeEmail(email)
    require(normalized.isNotEmpty()) { "Email must not be blank when hashing." }
    return sha256Hex(normalized)
  }

  fun hashInviteCode(code: String): String {
    val normalized = normalizeInviteCode(code)
    require(normalized.isNotEmpty()) { "Invite code must not be blank when hashing." }
    return sha256Hex(normalized)
  }

  fun emailsMatch(first: String?, second: String?): Boolean {
    if (first.isNullOrBlank() || second.isNullOrBlank()) return false
    return normalizeEmail(first) == normalizeEmail(second)
  }
}
