package com.iraqischool.platform.core.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Isolated local Room database storing ONLY the 6 approved encrypted draft types.
 * Never stores financial data, permissions, memberships, invites, pilotGrants, activityLogs,
 * or approved/locked grades.
 */
@Database(
  entities = [DraftEntity::class],
  version = 1,
  exportSchema = false,
)
@TypeConverters(DraftTypeConverters::class)
abstract class DraftDatabase : RoomDatabase() {
  abstract fun draftDao(): DraftDao

  companion object {
    const val DATABASE_NAME = "iraqi_school_drafts.db"

    @Volatile
    private var instance: DraftDatabase? = null

    fun getInstance(context: Context): DraftDatabase =
      instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          DraftDatabase::class.java,
          DATABASE_NAME,
        ).build().also { instance = it }
      }
  }
}
