package com.filee.pro.core.data.repository

import android.content.Context
import com.filee.pro.core.database.FileeDatabase
import com.filee.pro.core.domain.conversion.ConversionQueueRepository
import com.filee.pro.core.domain.conversion.HistoryRepository
import com.filee.pro.core.domain.conversion.PresetRepository
import com.filee.pro.core.domain.conversion.RecentFilesRepository

data class FileeRepositoriesBundle(
    val queueRepository: ConversionQueueRepository,
    val presetRepository: PresetRepository,
    val historyRepository: HistoryRepository,
    val recentFilesRepository: RecentFilesRepository
) {
    companion object {
        fun create(context: Context): FileeRepositoriesBundle {
            val database = FileeDatabase.getInstance(context.applicationContext)
            return FileeRepositoriesBundle(
                queueRepository = RoomQueueRepository(database.queueDao()),
                presetRepository = RoomPresetRepository(database.presetDao()),
                historyRepository = RoomHistoryRepository(database.historyDao()),
                recentFilesRepository = RoomRecentFilesRepository(database.recentFileDao())
            )
        }
    }
}
