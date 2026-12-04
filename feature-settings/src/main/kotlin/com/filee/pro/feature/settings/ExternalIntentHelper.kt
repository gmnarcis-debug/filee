package com.filee.pro.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.filee.pro.core.common.config.SupportConfig

internal object ExternalIntentHelper {
    fun launchIntent(context: Context, intent: Intent): Result<Unit> = try {
        context.startActivity(intent)
        Result.success(Unit)
    } catch (e: ActivityNotFoundException) {
        Result.failure(e)
    } catch (e: SecurityException) {
        Result.failure(e)
    }

    fun createSupportEmailIntent(
        subject: String,
        body: String
    ): Intent {
        val mailtoUri = Uri.parse(
            SupportConfig.buildMailtoUriString(
                subject = subject,
                body = body
            )
        )
        return Intent(Intent.ACTION_SENDTO, mailtoUri)
    }

    fun createViewUrlIntent(url: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url))
}
