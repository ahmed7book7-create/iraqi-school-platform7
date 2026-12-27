package com.iraqischool.platform.local.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.iraqischool.platform.core.model.SchoolRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.localDemoSessionDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "iraqi_school_local_session_prefs",
)

data class LocalSessionSnapshot(
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String? = null,
  val activeSchoolId: String? = null,
  val lastSwitchedAtEpochMs: Long? = null,
  val isDemoLocalMode: Boolean = true,
)

/**
 * Local-only demo session manager completely independent from Firebase Auth,
 * Credential Manager, and [com.iraqischool.platform.core.auth.SessionStateStore].
 *
 * Switching roles ONLY updates the selected role/profile marker in DataStore —
 * it NEVER wipes, resets, or alters [com.iraqischool.platform.local.data.db.LocalSchoolDatabase]
 * or `DraftDatabase`.
 */
class LocalSessionManager(
  private val dataStore: DataStore<Preferences>,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  constructor(context: Context) : this(context.applicationContext.localDemoSessionDataStore)

  val sessionFlow: Flow<LocalSessionSnapshot> = dataStore.data.map { prefs ->
    val roleName = prefs[KEY_ACTIVE_ROLE]
    val role = SchoolRole.fromWireValue(roleName) ?: SchoolRole.PRINCIPAL
    LocalSessionSnapshot(
      activeRole = role,
      activeProfileId = prefs[KEY_ACTIVE_PROFILE_ID],
      activeSchoolId = prefs[KEY_ACTIVE_SCHOOL_ID],
      lastSwitchedAtEpochMs = prefs[KEY_LAST_SWITCHED_AT_MS],
      isDemoLocalMode = true,
    )
  }

  suspend fun currentSession(): LocalSessionSnapshot = sessionFlow.first()

  suspend fun initializeIfMissing(schoolId: String, defaultProfileId: String) {
    require(schoolId.isNotBlank()) { "schoolId must not be blank." }
    dataStore.edit { prefs ->
      if (prefs[KEY_ACTIVE_SCHOOL_ID].isNullOrBlank()) {
        prefs[KEY_ACTIVE_SCHOOL_ID] = schoolId
      }
      if (prefs[KEY_ACTIVE_ROLE].isNullOrBlank()) {
        prefs[KEY_ACTIVE_ROLE] = SchoolRole.PRINCIPAL.name
      }
      if (prefs[KEY_ACTIVE_PROFILE_ID].isNullOrBlank()) {
        prefs[KEY_ACTIVE_PROFILE_ID] = defaultProfileId
      }
    }
  }

  /**
   * Switches the active local demo role without deleting any school or draft data.
   */
  suspend fun switchRole(
    role: SchoolRole,
    profileId: String,
    schoolId: String,
  ): LocalSessionSnapshot {
    val now = nowEpochMsProvider()
    dataStore.edit { prefs ->
      prefs[KEY_ACTIVE_ROLE] = role.name
      prefs[KEY_ACTIVE_PROFILE_ID] = profileId
      prefs[KEY_ACTIVE_SCHOOL_ID] = schoolId
      prefs[KEY_LAST_SWITCHED_AT_MS] = now
    }
    return LocalSessionSnapshot(
      activeRole = role,
      activeProfileId = profileId,
      activeSchoolId = schoolId,
      lastSwitchedAtEpochMs = now,
      isDemoLocalMode = true,
    )
  }

  companion object {
    const val DEMO_MODE_DISCLAIMER_AR = "وضع محلي تجريبي — ليس مصادقة خادمية آمنة"
    const val LOCAL_MODE_DISCLOSURE_AR = "وضع محلي على هذا الجهاز — لا يستخدم مصادقة خادمية آمنة"

    val KEY_ACTIVE_ROLE = stringPreferencesKey("local_active_role")
    val KEY_ACTIVE_PROFILE_ID = stringPreferencesKey("local_active_profile_id")
    val KEY_ACTIVE_SCHOOL_ID = stringPreferencesKey("local_active_school_id")
    val KEY_LAST_SWITCHED_AT_MS = longPreferencesKey("local_last_switched_at_epoch_ms")
  }
}
