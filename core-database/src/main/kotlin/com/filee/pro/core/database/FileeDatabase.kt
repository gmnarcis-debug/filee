package com.filee.pro.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.filee.pro.core.database.dao.HistoryDao
import com.filee.pro.core.database.dao.PresetDao
import com.filee.pro.core.database.dao.QueueDao
import com.filee.pro.core.database.dao.RecentFileDao
import com.filee.pro.core.database.entity.ConversionJobEntity
import com.filee.pro.core.database.entity.HistoryEntity
import com.filee.pro.core.database.entity.PresetEntity
import com.filee.pro.core.database.entity.RecentFileEntity

@Database(
    entities = [
        ConversionJobEntity::class,
        PresetEntity::class,
        HistoryEntity::class,
        RecentFileEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FileeDatabase : RoomDatabase() {
    abstract fun queueDao(): QueueDao
    abstract fun presetDao(): PresetDao
    abstract fun historyDao(): HistoryDao
    abstract fun recentFileDao(): RecentFileDao

    companion object {
        @Volatile
        private var instance: FileeDatabase? = null

        fun getInstance(context: Context): FileeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FileeDatabase::class.java,
                    "filee_pro_offline.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
