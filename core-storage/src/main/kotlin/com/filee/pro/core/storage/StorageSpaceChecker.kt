package com.filee.pro.core.storage

import android.os.StatFs
import java.io.File

object StorageSpaceChecker {

    private const val SAFETY_HEADROOM_BYTES = 8L * 1024L * 1024L

    fun availableBytes(directory: File): Long {
        val target = if (directory.exists()) directory else (directory.parentFile ?: directory)
        return runCatching {
            val stat = StatFs(target.absolutePath)
            if (stat.totalBytes > 0L) {
                stat.availableBytes
            } else {
                target.usableSpace.takeIf { it > 0L } ?: Long.MAX_VALUE
            }
        }.getOrElse {
            target.usableSpace.takeIf { it > 0L } ?: Long.MAX_VALUE
        }
    }

    fun hasSufficientSpace(directory: File, estimatedRequiredBytes: Long): Boolean {
        val avail = availableBytes(directory)
        val required = estimatedRequiredBytes.coerceAtLeast(0L) + SAFETY_HEADROOM_BYTES
        return avail >= required
    }
}
