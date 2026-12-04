package com.filee.pro.di

import android.content.Context
import com.filee.pro.core.conversion.ConversionCoordinator
import com.filee.pro.core.conversion.ConversionWorkerRegistry
import com.filee.pro.core.conversion.WorkerCoordinatorProvider
import com.filee.pro.core.data.engine.DefaultEngineRegistry
import com.filee.pro.core.data.repository.FileeRepositoriesBundle
import com.filee.pro.core.domain.conversion.ConversionQueueRepository
import com.filee.pro.core.domain.conversion.HistoryRepository
import com.filee.pro.core.domain.conversion.PresetRepository
import com.filee.pro.core.domain.conversion.RecentFilesRepository
import com.filee.pro.core.engineapi.EngineRegistry
import com.filee.pro.core.storage.SafFileManager
import com.filee.pro.engine.archive.ArchiveConversionEngine
import com.filee.pro.engine.cad3d.Cad3dFontConversionEngine
import com.filee.pro.engine.data.DataConversionEngine
import com.filee.pro.engine.documents.DocumentConversionEngine
import com.filee.pro.engine.ebook.EbookConversionEngine
import com.filee.pro.engine.image.ImageConversionEngine
import com.filee.pro.engine.media.MediaConversionEngine
import com.filee.pro.engine.pdf.PdfConversionEngine

class FileeServiceContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    private val repositories: FileeRepositoriesBundle = FileeRepositoriesBundle.create(appContext)
    val safFileManager: SafFileManager = SafFileManager(appContext)

    val queueRepository: ConversionQueueRepository get() = repositories.queueRepository
    val presetRepository: PresetRepository get() = repositories.presetRepository
    val historyRepository: HistoryRepository get() = repositories.historyRepository
    val recentFilesRepository: RecentFilesRepository get() = repositories.recentFilesRepository

    val engineRegistry: EngineRegistry = DefaultEngineRegistry(
        listOf(
            ImageConversionEngine(appContext),
            PdfConversionEngine(appContext),
            MediaConversionEngine(appContext),
            DocumentConversionEngine(),
            ArchiveConversionEngine(),
            DataConversionEngine(),
            EbookConversionEngine(),
            Cad3dFontConversionEngine()
        )
    )

    val coordinator: ConversionCoordinator = ConversionCoordinator(
        safFileManager = safFileManager,
        engineRegistry = engineRegistry,
        queueRepository = queueRepository,
        historyRepository = historyRepository,
        recentFilesRepository = recentFilesRepository
    )

    val hardwareCodecs: List<String> by lazy {
        MediaConversionEngine.probeSupportedCodecs()
    }

    init {
        ConversionWorkerRegistry.provider = object : WorkerCoordinatorProvider {
            override fun coordinator(context: Context): ConversionCoordinator {
                return getInstance(context).coordinator
            }
        }
    }

    companion object {
        @Volatile
        private var instance: FileeServiceContainer? = null

        fun getInstance(context: Context): FileeServiceContainer {
            return instance ?: synchronized(this) {
                instance ?: FileeServiceContainer(context.applicationContext).also { instance = it }
            }
        }
    }
}
