package com.iraqischool.platform.local.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.localUiPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "iraqi_school_ui_prefs",
)

/**
 * Pure client-side visual preference store backed by DataStore.
 * Strictly isolated from [LocalSessionManager], RBAC permissions, and Room databases.
 * Toggling Calm Mode only softens visual presentation and motion — never alters data or access.
 */
class LocalUiPreferencesManager(
  private val dataStore: DataStore<Preferences>,
) {
  constructor(context: Context) : this(context.applicationContext.localUiPreferencesDataStore)

  val calmModeFlow: Flow<Boolean> = dataStore.data.map { prefs ->
    prefs[KEY_CALM_MODE_ENABLED] ?: false
  }

  suspend fun isCalmModeEnabled(): Boolean = calmModeFlow.first()

  suspend fun setCalmModeEnabled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_CALM_MODE_ENABLED] = enabled
    }
  }

  companion object {
    val KEY_CALM_MODE_ENABLED = booleanPreferencesKey("ui_calm_mode_enabled")
  }
}
