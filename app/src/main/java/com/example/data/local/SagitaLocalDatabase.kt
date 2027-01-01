package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PendingWriteEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SagitaLocalDatabase : RoomDatabase() {
    abstract fun pendingWriteDao(): PendingWriteDao

    companion object {
        @Volatile
        private var instance: SagitaLocalDatabase? = null

        fun getInstance(context: Context): SagitaLocalDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SagitaLocalDatabase::class.java,
                    "sagita_offline_queue.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
