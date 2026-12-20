package com.iraqischool.platform.core.auth

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sessionPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "iraqi_school_session_prefs",
)

data class SessionMetadata(
  val lastAuthorizedUid: String? = null,
  val lastAuthorizedSchoolId: String? = null,
  val wipePending: Boolean = false,
  /**
   * Shared Device Mode is TRUE by default (Amendment 1):
   * prevents local Room persistence of sensitive educational drafts until the user
   * explicitly confirms this is a personal device.
   */
  val sharedDeviceMode: Boolean = true,
  val hasIndeterminatePendingWrites: Boolean = false,
  val lastTeardownAtEpochMs: Long? = null,
)

/**
 * DataStore-backed session markers used for account/school isolation and fail-closed recovery.
 * Never stores tokens, emails, roles, permissions, or educational/financial records.
 */
class SessionStateStore(
  private val dataStore: DataStore<Preferences>,
) {
  constructor(context: Context) : this(context.applicationContext.sessionPrefsDataStore)

  val metadataFlow: Flow<SessionMetadata> = dataStore.data.map { prefs ->
    SessionMetadata(
      lastAuthorizedUid = prefs[KEY_LAST_UID],
      lastAuthorizedSchoolId = prefs[KEY_LAST_SCHOOL_ID],
      wipePending = prefs[KEY_WIPE_PENDING] ?: false,
      sharedDeviceMode = prefs[KEY_SHARED_DEVICE_MODE] ?: true,
      hasIndeterminatePendingWrites = prefs[KEY_INDETERMINATE_PENDING_WRITES] ?: false,
      lastTeardownAtEpochMs = prefs[KEY_LAST_TEARDOWN_AT_MS],
    )
  }

  suspend fun readSnapshot(): SessionMetadata = metadataFlow.first()

  suspend fun recordAuthorizedSession(uid: String, schoolId: String?) {
    require(uid.isNotBlank()) { "Authorized uid must not be blank." }
    dataStore.edit { prefs ->
      prefs[KEY_LAST_UID] = uid
      if (schoolId.isNullOrBlank()) {
        prefs.remove(KEY_LAST_SCHOOL_ID)
      } else {
        prefs[KEY_LAST_SCHOOL_ID] = schoolId
      }
      prefs[KEY_WIPE_PENDING] = false
    }
  }

  suspend fun setSharedDeviceMode(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_SHARED_DEVICE_MODE] = enabled
    }
  }

  suspend fun markWipePending(pending: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_WIPE_PENDING] = pending
    }
  }

  suspend fun recordIndeterminatePendingWrites(hasIndeterminate: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_INDETERMINATE_PENDING_WRITES] = hasIndeterminate
    }
  }

  suspend fun clearSessionMarkersAfterTeardown(
    teardownAtEpochMs: Long,
    hasIndeterminatePendingWrites: Boolean,
    preserveSharedDeviceMode: Boolean = true,
  ) {
    dataStore.edit { prefs ->
      val currentSharedMode = prefs[KEY_SHARED_DEVICE_MODE] ?: true
      prefs.remove(KEY_LAST_UID)
      prefs.remove(KEY_LAST_SCHOOL_ID)
      prefs[KEY_WIPE_PENDING] = false
      prefs[KEY_INDETERMINATE_PENDING_WRITES] = hasIndeterminatePendingWrites
      prefs[KEY_LAST_TEARDOWN_AT_MS] = teardownAtEpochMs
      prefs[KEY_SHARED_DEVICE_MODE] = if (preserveSharedDeviceMode) currentSharedMode else true
    }
  }

  companion object {
    val KEY_LAST_UID = stringPreferencesKey("last_authorized_uid")
    val KEY_LAST_SCHOOL_ID = stringPreferencesKey("last_authorized_school_id")
    val KEY_WIPE_PENDING = booleanPreferencesKey("wipe_pending")
    val KEY_SHARED_DEVICE_MODE = booleanPreferencesKey("shared_device_mode")
    val KEY_INDETERMINATE_PENDING_WRITES = booleanPreferencesKey("indeterminate_pending_writes")
    val KEY_LAST_TEARDOWN_AT_MS = longPreferencesKey("last_teardown_at_epoch_ms")
  }
}
