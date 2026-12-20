package com.iraqischool.platform.core.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.iraqischool.platform.core.sync.DraftEntityType
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and decrypts sensitive local draft fields using AES-256-GCM with AAD binding.
 *
 * AAD binds every ciphertext to `ownerUid|schoolId|clientOperationId|entityType` so encrypted
 * blobs cannot be swapped across accounts, schools, rows, or draft types.
 */
interface DraftPayloadCipher {
  fun encrypt(plaintext: String, aad: String): String
  fun decrypt(encodedCiphertext: String, aad: String): String

  companion object {
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val GCM_TAG_BITS = 128
    const val GCM_IV_BYTES = 12

    fun buildDraftAad(
      ownerUid: String,
      schoolId: String,
      clientOperationId: String,
      entityType: DraftEntityType,
    ): String = "$ownerUid|$schoolId|$clientOperationId|${entityType.name}"

    fun buildRejectionAad(
      ownerUid: String,
      schoolId: String,
      clientOperationId: String,
      entityType: DraftEntityType,
    ): String = "${buildDraftAad(ownerUid, schoolId, clientOperationId, entityType)}|rejection"
  }
}

/**
 * Shared binary framing helper: `[1-byte ivLength][IV bytes][ciphertext + 16-byte GCM tag]`,
 * Base64 encoded with `NO_WRAP`.
 */
object AesGcmWireCodec {
  fun encode(iv: ByteArray, ciphertext: ByteArray): String {
    require(iv.size in 12..16) { "Unexpected GCM IV length: ${iv.size}" }
    val combined = ByteArray(1 + iv.size + ciphertext.size)
    combined[0] = iv.size.toByte()
    System.arraycopy(iv, 0, combined, 1, iv.size)
    System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
    return Base64.encodeToString(combined, Base64.NO_WRAP)
  }

  fun decode(encoded: String): Pair<ByteArray, ByteArray> {
    val combined = Base64.decode(encoded, Base64.NO_WRAP)
    require(combined.size > 1 + DraftPayloadCipher.GCM_IV_BYTES + 16) {
      "Encrypted payload is truncated or invalid."
    }
    val ivLength = combined[0].toInt() and 0xFF
    require(ivLength in 12..16 && combined.size > 1 + ivLength + 16) {
      "Encrypted payload IV header is invalid."
    }
    val iv = combined.copyOfRange(1, 1 + ivLength)
    val ciphertext = combined.copyOfRange(1 + ivLength, combined.size)
    return iv to ciphertext
  }
}

/**
 * Production Android Keystore AES-256-GCM cipher.
 *
 * Security notes:
 * - Key material is generated and stored inside `AndroidKeyStore` (hardware-backed where supported).
 * - `setRandomizedEncryptionRequired(true)` guarantees a fresh random IV on every write.
 * - Field-level encryption protects sensitive educational drafts without native `.so` SQLite
 *   libraries (avoiding 16KB page-size risks on targetSdk 37). Full-database SQLite encryption
 *   can be evaluated separately on physical devices in a later hardening phase.
 */
class AndroidKeystoreDraftCipher(
  private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : DraftPayloadCipher {

  @Synchronized
  private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(keyAlias, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec = KeyGenParameterSpec.Builder(
      keyAlias,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .setRandomizedEncryptionRequired(true)
      .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  override fun encrypt(plaintext: String, aad: String): String {
    val cipher = Cipher.getInstance(DraftPayloadCipher.TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
    cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
    return AesGcmWireCodec.encode(iv, ciphertext)
  }

  override fun decrypt(encodedCiphertext: String, aad: String): String {
    val (iv, ciphertext) = AesGcmWireCodec.decode(encodedCiphertext)
    val cipher = Cipher.getInstance(DraftPayloadCipher.TRANSFORMATION)
    val spec = GCMParameterSpec(DraftPayloadCipher.GCM_TAG_BITS, iv)
    cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
    cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
    val plaintextBytes = cipher.doFinal(ciphertext)
    return String(plaintextBytes, Charsets.UTF_8)
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    const val DEFAULT_KEY_ALIAS = "iraqi_school_drafts_aes256_gcm_v1"
  }
}

/**
 * Utility factory for generating explicit random IVs when encrypting with a software key in JVM tests.
 */
object RandomIvGenerator {
  private val secureRandom = SecureRandom()

  fun nextGcmIv(): ByteArray = ByteArray(DraftPayloadCipher.GCM_IV_BYTES).also {
    secureRandom.nextBytes(it)
  }
}
