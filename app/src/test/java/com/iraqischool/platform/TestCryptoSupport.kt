package com.iraqischool.platform

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.local.AesGcmWireCodec
import com.iraqischool.platform.core.local.DraftPayloadCipher
import com.iraqischool.platform.core.local.RandomIvGenerator
import kotlinx.coroutines.CoroutineScope
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Software AES-256-GCM cipher implementing the exact wire format and AAD binding of
 * [com.iraqischool.platform.core.local.AndroidKeystoreDraftCipher] for JVM/Robolectric tests.
 *
 * NOTE: Hardware-backed Android Keystore itself MUST still be verified on a physical Android device.
 */
class TestAesGcmDraftCipher : DraftPayloadCipher {
  private val key: SecretKey = KeyGenerator.getInstance("AES").apply {
    init(256)
  }.generateKey()

  override fun encrypt(plaintext: String, aad: String): String {
    val iv = RandomIvGenerator.nextGcmIv()
    val cipher = Cipher.getInstance(DraftPayloadCipher.TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(DraftPayloadCipher.GCM_TAG_BITS, iv))
    cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
    val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
    return AesGcmWireCodec.encode(iv, ciphertext)
  }

  override fun decrypt(encodedCiphertext: String, aad: String): String {
    val (iv, ciphertext) = AesGcmWireCodec.decode(encodedCiphertext)
    val cipher = Cipher.getInstance(DraftPayloadCipher.TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(DraftPayloadCipher.GCM_TAG_BITS, iv))
    cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
    val plaintext = cipher.doFinal(ciphertext)
    return String(plaintext, Charsets.UTF_8)
  }
}

fun createTempSessionStore(
  tempDir: File,
  scope: CoroutineScope,
  name: String = "test_session_${System.nanoTime()}.preferences_pb",
): SessionStateStore {
  val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
    scope = scope,
    produceFile = { File(tempDir, name) },
  )
  return SessionStateStore(dataStore)
}
