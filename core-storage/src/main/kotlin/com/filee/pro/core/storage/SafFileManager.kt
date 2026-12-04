package com.filee.pro.core.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.filee.pro.core.formats.DetectionResult
import com.filee.pro.core.formats.FormatDescriptor
import com.filee.pro.core.formats.FormatDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale

data class SafFileMetadata(
    val uriString: String,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val detection: DetectionResult
) {
    val detectedFormat: FormatDescriptor?
        get() = detection.format
}

class SafFileManager(context: Context) {

    private val appContext: Context = context.applicationContext
    private val contentResolver: ContentResolver = appContext.contentResolver

    fun workDirForJob(jobId: String): File {
        val safeId = sanitizeFileName(jobId).ifBlank { "job_${System.currentTimeMillis()}" }
        return File(appContext.cacheDir, "filee_work/$safeId").apply { mkdirs() }
    }

    fun exportsDir(): File = File(appContext.filesDir, "exports").apply { mkdirs() }

    suspend fun inspectUri(uri: Uri): Result<SafFileMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            var displayName: String? = null
            var sizeBytes: Long = -1L

            if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            } else if (uri.scheme == ContentResolver.SCHEME_FILE) {
                val file = uri.path?.let { File(it) }
                if (file != null && file.exists()) {
                    displayName = file.name
                    sizeBytes = file.length()
                }
            }

            val resolvedName = sanitizeFileName(
                displayName
                    ?: uri.lastPathSegment?.substringAfterLast('/')
                    ?: "file_${System.currentTimeMillis()}"
            )
            val mimeType = contentResolver.getType(uri)
            val header = contentResolver.openInputStream(uri)?.use { stream ->
                FormatDetector.readHeader(stream)
            } ?: ByteArray(0)

            val resolvedSize = if (sizeBytes >= 0L) sizeBytes else header.size.toLong()
            val detection = FormatDetector.detect(
                fileName = resolvedName,
                mimeType = mimeType,
                headerBytes = header
            )
            SafFileMetadata(
                uriString = uri.toString(),
                displayName = resolvedName,
                mimeType = mimeType,
                sizeBytes = resolvedSize,
                detection = detection
            )
        }
    }

    suspend fun copyUriToWorkFile(
        uri: Uri,
        jobWorkDir: File,
        preferredName: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val inspected = inspectUri(uri).getOrNull()
            val estimatedSize = inspected?.sizeBytes?.coerceAtLeast(0L) ?: 0L
            if (!StorageSpaceChecker.hasSufficientSpace(jobWorkDir, estimatedSize)) {
                throw IOException("فضای آزاد حافظه دستگاه برای کپی و پردازش این فایل کافی نیست.")
            }

            val targetName = sanitizeFileName(
                preferredName ?: inspected?.displayName ?: "input_${System.currentTimeMillis()}"
            ).ifBlank { "input_${System.currentTimeMillis()}" }

            val inputDir = File(jobWorkDir, "input").apply { mkdirs() }
            val outFile = uniqueFileInDir(inputDir, targetName)

            val inputStream = contentResolver.openInputStream(uri)
                ?: throw IOException("امکان دسترسی به فایل انتخاب‌شده وجود ندارد. لطفاً مجدداً فایل را انتخاب کنید.")

            inputStream.use { input ->
                outFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            outFile
        }
    }

    suspend fun copyFileToSafUri(sourceFile: File, destinationUri: Uri): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!sourceFile.exists() || !sourceFile.isFile) {
                    throw IOException("فایل خروجی برای ذخیره‌سازی یافت نشد.")
                }
                val outputStream = contentResolver.openOutputStream(destinationUri, "w")
                    ?: contentResolver.openOutputStream(destinationUri)
                    ?: throw IOException("امکان نوشتن در مسیر انتخاب‌شده وجود ندارد.")

                var totalWritten = 0L
                sourceFile.inputStream().use { input ->
                    outputStream.use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            totalWritten += read
                        }
                        output.flush()
                    }
                }
                totalWritten
            }
        }

    suspend fun saveFilesToDocumentTree(
        files: List<Pair<File, String>>,
        treeUri: Uri
    ): Result<List<Uri>> = withContext(Dispatchers.IO) {
        runCatching {
            val tree = DocumentFile.fromTreeUri(appContext, treeUri)
                ?: throw IOException("پوشه انتخاب‌شده معتبر نیست.")
            val savedUris = mutableListOf<Uri>()
            for ((file, mimeType) in files) {
                currentCoroutineContext().ensureActive()
                val safeName = sanitizeFileName(file.name)
                val created = tree.createFile(mimeType, safeName)
                    ?: throw IOException("امکان ایجاد فایل $safeName در پوشه انتخابی وجود ندارد.")
                copyFileToSafUri(file, created.uri).getOrThrow()
                savedUris.add(created.uri)
            }
            savedUris
        }
    }

    suspend fun persistExportFile(sourceFile: File, preferredFileName: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetDir = exportsDir()
                if (!StorageSpaceChecker.hasSufficientSpace(targetDir, sourceFile.length())) {
                    throw IOException("فضای کافی برای ذخیره نتیجه در حافظه برنامه وجود ندارد.")
                }
                val safeName = sanitizeFileName(preferredFileName)
                val destination = uniqueFileInDir(targetDir, safeName)
                sourceFile.inputStream().use { input ->
                    destination.outputStream().use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                destination
            }
        }

    fun uriForExportedFile(file: File): Uri {
        val authority = "${appContext.packageName}.fileprovider"
        return FileProvider.getUriForFile(appContext, authority, file)
    }

    fun createViewIntent(uri: Uri, mimeType: String): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createShareIntent(uri: Uri, mimeType: String, chooserTitle: String): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createShareMultipleIntent(uris: List<Uri>, mimeType: String, chooserTitle: String): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun cleanupJobWorkDir(jobId: String) {
        val dir = File(appContext.cacheDir, "filee_work/${sanitizeFileName(jobId)}")
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    fun cleanupStaleWorkDirs(maxAgeMillis: Long = 24L * 60L * 60L * 1000L) {
        val root = File(appContext.cacheDir, "filee_work")
        if (!root.exists()) return
        val threshold = System.currentTimeMillis() - maxAgeMillis
        root.listFiles()?.forEach { child ->
            if (child.lastModified() < threshold) {
                child.deleteRecursively()
            }
        }
    }

    fun takePersistableReadPermissionIfPossible(uri: Uri) {
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    companion object {
        fun sanitizeFileName(raw: String): String {
            val leaf = raw.substringAfterLast('/').substringAfterLast('\\')
            val cleaned = leaf
                .replace("..", "_")
                .replace(Regex("""[<>:"/\\|?*\u0000-\u001F]"""), "_")
                .trim()
            return if (cleaned.isBlank() || cleaned == "." || cleaned == "..") {
                "file_${System.currentTimeMillis()}"
            } else {
                cleaned
            }
        }

        fun replaceExtension(fileName: String, newExtension: String): String {
            val cleanExt = newExtension.trimStart('.').lowercase(Locale.US)
            val base = stripKnownExtensions(fileName)
            return "$base.$cleanExt"
        }

        fun stripKnownExtensions(fileName: String): String {
            val lower = fileName.lowercase(Locale.US)
            return when {
                lower.endsWith(".tar.gz") -> fileName.dropLast(7)
                lower.endsWith(".tar.bz2") -> fileName.dropLast(8)
                lower.endsWith(".tar.xz") -> fileName.dropLast(7)
                else -> fileName.substringBeforeLast('.', fileName)
            }
        }

        fun uniqueFileInDir(dir: File, desiredName: String): File {
            val candidate = File(dir, desiredName)
            if (!candidate.exists()) return candidate
            val base = stripKnownExtensions(desiredName)
            val ext = desiredName.removePrefix(base).trimStart('.')
            for (index in 1..999) {
                val suffixed = if (ext.isBlank()) "${base}_$index" else "${base}_$index.$ext"
                val file = File(dir, suffixed)
                if (!file.exists()) return file
            }
            return File(dir, "${System.currentTimeMillis()}_$desiredName")
        }
    }
}
