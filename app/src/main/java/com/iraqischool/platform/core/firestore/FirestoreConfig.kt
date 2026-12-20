package com.iraqischool.platform.core.firestore

import android.content.Context
import com.iraqischool.platform.R

/**
 * Resolves and validates the named Firestore database ID from generated resources.
 * Fails fast if blank or pointing to "(default)" so the app can never silently drift.
 */
object FirestoreConfig {
  const val FORBIDDEN_DEFAULT_DATABASE_ID = "(default)"

  fun requireDatabaseId(context: Context): String {
    val resolved = context.getString(R.string.firestore_database_id).trim()
    return validateDatabaseId(resolved)
  }

  fun validateDatabaseId(databaseId: String?): String {
    val candidate = databaseId?.trim().orEmpty()
    check(candidate.isNotEmpty()) {
      "firestore_database_id resource is missing or blank. Refusing to fall back to (default)."
    }
    check(!candidate.equals(FORBIDDEN_DEFAULT_DATABASE_ID, ignoreCase = true)) {
      "firestore_database_id must not be '(default)'. Configured named database is required."
    }
    return candidate
  }
}
