package com.filee.pro.core.conversion

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.filee.pro.core.engineapi.ConversionResult

interface WorkerCoordinatorProvider {
    fun coordinator(context: Context): ConversionCoordinator
}

object ConversionWorkerRegistry {
    @Volatile
    var provider: WorkerCoordinatorProvider? = null
}

class ConversionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val coordinator = ConversionWorkerRegistry.provider?.coordinator(applicationContext)
            ?: return Result.failure()

        return when (coordinator.executeJob(jobId)) {
            is ConversionResult.Success -> Result.success()
            is ConversionResult.Failure -> Result.failure()
        }
    }

    companion object {
        const val KEY_JOB_ID = "filee_conversion_job_id"

        fun enqueue(context: Context, jobId: String) {
            val request = OneTimeWorkRequestBuilder<ConversionWorker>()
                .setInputData(Data.Builder().putString(KEY_JOB_ID, jobId).build())
                .build()
            WorkManager.getInstance(context.applicationContext).enqueue(request)
        }
    }
}
