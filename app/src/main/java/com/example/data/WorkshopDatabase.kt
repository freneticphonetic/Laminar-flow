package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [ProjectEntity::class, ReusableComponentEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class WorkshopDatabase : RoomDatabase() {
  abstract fun workshopDao(): WorkshopDao

  companion object {
    @Volatile private var INSTANCE: WorkshopDatabase? = null

    fun getInstance(context: Context): WorkshopDatabase =
      INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                WorkshopDatabase::class.java,
                "workshop_local.db",
              )
              .build()
              .also { INSTANCE = it }
        }
  }
}
