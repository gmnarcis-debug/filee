package com.filee.pro.engine.archive

import com.filee.pro.core.engineapi.ArchiveOperation
import com.filee.pro.core.engineapi.ConversionEngine
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.ConversionOutputArtifact
import com.filee.pro.core.engineapi.ConversionProgress
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.engineapi.EngineDescriptor
import com.filee.pro.core.engineapi.EngineRuntimeStatus
import com.filee.pro.core.formats.EngineIds
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import com.filee.pro.core.formats.FormatDetector
import com.filee.pro.core.storage.SafFileManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.ArchiveEntry
import org.apache.commons.compress.archivers.ArchiveInputStream
import org.apache.commons.compress.archivers.ArchiveOutputStream
import org.apache.commons.compress.archivers.jar.JarArchiveInputStream
import org.apache.commons.compress.archivers.jar.JarArchiveOutputStream
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.UnsupportedZipFeatureException
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipParameters
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class ArchiveConversionEngine : ConversionEngine {

    internal var maxExtractedBytes: Long = MAX_EXTRACTED_BYTES

    private val readableArchives = setOf("ZIP", "TAR", "TAR_GZ", "GZ", "TAR_BZ2", "TAR_XZ", "JAR", "CBZ", "SEVEN_Z")
    private val writableArchives = setOf("ZIP", "TAR", "TAR_GZ", "GZ", "TAR_BZ2", "TAR_XZ", "JAR", "CBZ")

    override val descriptor: EngineDescriptor = EngineDescriptor(
        id = EngineIds.ARCHIVE,
        nameFa = "موتور بایگانی و فشرده‌سازی",
        descriptionFa = "ایجاد، استخراج و تبدیل امن بین ZIP، TAR، TAR.GZ، TAR.BZ2، TAR.XZ، JAR، CBZ و استخراج 7Z",
        categories = listOf(FormatCategory.ARCHIVE, FormatCategory.PACKAGE_DISK),
        libraryName = "Apache Commons Compress + Tukaani XZ",
        libraryVersion = "1.27.1 + XZ 1.10",
        licenseSpdx = "Apache-2.0",
        status = EngineRuntimeStatus.READY,
        supportedInputFormats = readableArchives.toList(),
        supportedOutputFormats = writableArchives.toList(),
        limitationsFa = "فرمت اختصاصی RAR و ساخت فایل جدید 7Z پشتیبانی نمی‌شوند (استخراج 7Z فعال است)."
    )

    override fun supports(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions
    ): Boolean {
        if (options.archiveOperation == ArchiveOperation.CREATE_ARCHIVE) {
            return target.id in writableArchives
        }
        return input.id in readableArchives && target.id in writableArchives
    }

    override suspend fun convert(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit
    ): ConversionResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        try {
            if (request.inputs.isEmpty()) {
                return@withContext ConversionResult.Failure("NO_INPUT", "هیچ فایلی برای بایگانی انتخاب نشده است.")
            }
            val target = request.targetFormat
            val firstInput = request.inputs.first()

            // Multi-file packing OR explicit CREATE_ARCHIVE on non-archive file
            if (request.inputs.size > 1 ||
                request.options.archiveOperation == ArchiveOperation.CREATE_ARCHIVE ||
                firstInput.format.id !in readableArchives
            ) {
                return@withContext createArchiveFromFiles(request, onProgress, startMs)
            }

            // Explicit EXTRACT_ARCHIVE -> extracts entries cleanly (or packs into target if archive-to-archive)
            if (request.options.archiveOperation == ArchiveOperation.EXTRACT_ARCHIVE) {
                return@withContext extractArchiveToArtifacts(firstInput.file, firstInput.format, request, onProgress, startMs)
            }

            // GZ single-file handling
            if (firstInput.format.id == "GZ" && target.id == "GZ") {
                val outFile = File(request.outputDir, "${request.outputBaseName}.gz")
                firstInput.file.copyTo(outFile, overwrite = true)
                return@withContext singleSuccess(outFile, target, startMs, "فایل GZIP بازبینی و ذخیره شد.")
            }

            // Extract first archive safely to staging dir, then re-pack into target archive format
            val stageDir = File(request.outputDir, "_archive_stage_${System.nanoTime()}").apply { mkdirs() }
            try {
                onProgress(ConversionProgress(15, "در حال استخراج امن محتوای بایگانی ورودی..."))
                val extractedCount = extractArchiveSafely(firstInput.file, firstInput.format, stageDir)
                if (extractedCount == 0) {
                    return@withContext ConversionResult.Failure(
                        "EMPTY_ARCHIVE",
                        "بایگانی ورودی خالی است یا فایل قابل استخراجی ندارد."
                    )
                }

                onProgress(ConversionProgress(60, "در حال بسته‌بندی مجدد با فرمت ${target.id}..."))
                val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
                val level = request.options.compressionLevel.coerceIn(1, 9)
                packDirectoryToArchive(stageDir, target, outFile, level)

                onProgress(ConversionProgress(100, "تبدیل بایگانی کامل شد"))
                return@withContext singleSuccess(
                    outFile,
                    target,
                    startMs,
                    "$extractedCount فایل به فرمت ${target.id} تبدیل و بسته‌بندی شد."
                )
            } finally {
                stageDir.deleteRecursively()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ConversionResult.Failure(
                errorCode = "ARCHIVE_ERROR",
                messageFa = mapArchiveErrorMessage(t),
                cause = t
            )
        }
    }

    private suspend fun createArchiveFromFiles(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        val target = request.targetFormat
        val stageDir = File(request.outputDir, "_pack_stage_${System.nanoTime()}").apply { mkdirs() }
        try {
            request.inputs.forEachIndexed { idx, input ->
                currentCoroutineContext().ensureActive()
                onProgress(
                    ConversionProgress(
                        percent = ((idx * 45) / request.inputs.size).coerceIn(5, 45),
                        stageFa = "آماده‌سازی فایل ${idx + 1} از ${request.inputs.size}..."
                    )
                )
                val dest = SafFileManager.uniqueFileInDir(
                    stageDir,
                    SafFileManager.sanitizeFileName(input.displayName)
                )
                input.file.copyTo(dest, overwrite = true)
            }

            onProgress(ConversionProgress(65, "در حال فشرده‌سازی با فرمت ${target.id}..."))
            val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
            val level = request.options.compressionLevel.coerceIn(1, 9)
            if (target.id == "GZ") {
                val singleFile = stageDir.listFiles()?.firstOrNull()
                    ?: return ConversionResult.Failure("EMPTY_INPUT", "فایلی برای فشرده‌سازی GZ یافت نشد.")
                val gzParams = GzipParameters().apply { compressionLevel = level }
                GzipCompressorOutputStream(BufferedOutputStream(outFile.outputStream()), gzParams).use { gzOut ->
                    singleFile.inputStream().use { it.copyTo(gzOut) }
                }
            } else {
                packDirectoryToArchive(stageDir, target, outFile, level)
            }
            onProgress(ConversionProgress(100, "فایل فشرده ساخته شد"))
            return singleSuccess(
                outFile,
                target,
                startMs,
                "${request.inputs.size} فایل در بایگانی ${target.id} بسته‌بندی شد."
            )
        } finally {
            stageDir.deleteRecursively()
        }
    }

    private suspend fun extractArchiveToArtifacts(
        archiveFile: File,
        format: FormatDescriptor,
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        val extractDir = File(request.outputDir, "extracted").apply { mkdirs() }
        onProgress(ConversionProgress(30, "در حال استخراج امن فایل‌ها..."))
        val count = extractArchiveSafely(archiveFile, format, extractDir)
        if (count == 0) {
            return ConversionResult.Failure("EMPTY_ARCHIVE", "فایلی داخل این بایگانی یافت نشد.")
        }
        val files = extractDir.walkTopDown().filter { it.isFile }.toList()
        val artifacts = files.map { f ->
            val fmt = FormatDetector.detectFile(f).format ?: request.targetFormat
            ConversionOutputArtifact(
                file = f,
                displayName = f.name,
                format = fmt,
                sizeBytes = f.length(),
                mimeType = fmt.primaryMimeType
            )
        }
        onProgress(ConversionProgress(100, "استخراج کامل شد"))
        return ConversionResult.Success(
            artifacts = artifacts,
            engineId = descriptor.id,
            durationMs = System.currentTimeMillis() - startMs,
            summaryFa = "${artifacts.size} فایل با موفقیت از بایگانی استخراج شد."
        )
    }

    private suspend fun extractArchiveSafely(
        archiveFile: File,
        format: FormatDescriptor,
        destDir: File
    ): Int {
        val canonicalRoot = destDir.canonicalPath + File.separator
        var fileCount = 0
        var totalExtractedBytes = 0L

        if (format.id == "GZ") {
            val innerName = SafFileManager.sanitizeFileName(
                archiveFile.name.removeSuffix(".gz").ifBlank { "extracted_data" }
            )
            val target = safeResolveOutputFile(destDir, canonicalRoot, innerName)
            GzipCompressorInputStream(BufferedInputStream(archiveFile.inputStream())).use { gzIn ->
                target.outputStream().use { out ->
                    totalExtractedBytes += copyWithByteLimit(gzIn, out, maxExtractedBytes - totalExtractedBytes)
                }
            }
            return 1
        }

        if (format.id == "SEVEN_Z") {
            SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry = sevenZ.nextEntry ?: break
                    if (entry.isDirectory) continue
                    fileCount++
                    if (fileCount > MAX_ARCHIVE_ENTRIES) {
                        throw IOException("تعداد فایل‌های داخل بایگانی از حد مجاز امنیتی بیشتر است.")
                    }
                    val target = safeResolveOutputFile(destDir, canonicalRoot, entry.name)
                    target.parentFile?.mkdirs()
                    target.outputStream().use { out ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = sevenZ.read(buf)
                            if (read <= 0) break
                            totalExtractedBytes += read
                            if (totalExtractedBytes > maxExtractedBytes) {
                                throw IOException("حجم استخراج‌شده از بایگانی از حد مجاز امنیتی فراتر رفت.")
                            }
                            out.write(buf, 0, read)
                        }
                    }
                }
            }
            return fileCount
        }

        openArchiveInputStream(archiveFile, format).use { archiveIn ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val entry: ArchiveEntry = archiveIn.nextEntry ?: break
                if (entry.isDirectory) continue
                fileCount++
                if (fileCount > MAX_ARCHIVE_ENTRIES) {
                    throw IOException("تعداد فایل‌های داخل بایگانی از حد مجاز امنیتی بیشتر است.")
                }
                val target = safeResolveOutputFile(destDir, canonicalRoot, entry.name)
                target.parentFile?.mkdirs()
                target.outputStream().use { out ->
                    totalExtractedBytes += copyWithByteLimit(archiveIn, out, maxExtractedBytes - totalExtractedBytes)
                }
            }
        }
        return fileCount
    }

    private suspend fun copyWithByteLimit(
        input: InputStream,
        output: OutputStream,
        remainingBytes: Long
    ): Long {
        val buf = ByteArray(32 * 1024)
        var copied = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buf)
            if (read <= 0) break
            copied += read
            if (copied > remainingBytes) {
                throw IOException("حجم استخراج‌شده از بایگانی از حد مجاز امنیتی فراتر رفت.")
            }
            output.write(buf, 0, read)
        }
        return copied
    }

    private suspend fun packDirectoryToArchive(
        sourceDir: File,
        targetFormat: FormatDescriptor,
        outFile: File,
        compressionLevel: Int
    ) {
        val files = sourceDir.walkTopDown().filter { it.isFile }.toList()
        if (targetFormat.id == "GZ") {
            val first = files.firstOrNull() ?: throw IOException("فایلی برای فشرده‌سازی GZ وجود ندارد.")
            val gzParams = GzipParameters().apply { this.compressionLevel = compressionLevel }
            GzipCompressorOutputStream(BufferedOutputStream(outFile.outputStream()), gzParams).use { gzOut ->
                first.inputStream().use { it.copyTo(gzOut) }
            }
            return
        }

        openArchiveOutputStream(outFile, targetFormat, compressionLevel).use { archiveOut ->
            for (file in files) {
                currentCoroutineContext().ensureActive()
                val relPath = file.relativeTo(sourceDir).invariantSeparatorsPath
                val entry = createEntry(archiveOut, file, relPath)
                archiveOut.putArchiveEntry(entry)
                file.inputStream().use { it.copyTo(archiveOut) }
                archiveOut.closeArchiveEntry()
            }
            archiveOut.finish()
        }
    }

    private fun openArchiveInputStream(file: File, format: FormatDescriptor): ArchiveInputStream<*> {
        val buffered = BufferedInputStream(file.inputStream())
        return when (format.id) {
            "ZIP", "CBZ" -> ZipArchiveInputStream(buffered)
            "JAR" -> JarArchiveInputStream(buffered)
            "TAR" -> TarArchiveInputStream(buffered)
            "TAR_GZ" -> TarArchiveInputStream(GzipCompressorInputStream(buffered))
            "TAR_BZ2" -> TarArchiveInputStream(BZip2CompressorInputStream(buffered))
            "TAR_XZ" -> TarArchiveInputStream(XZCompressorInputStream(buffered))
            else -> throw IOException("فرمت بایگانی ورودی (${format.id}) پشتیبانی نمی‌شود.")
        }
    }

    private fun openArchiveOutputStream(
        file: File,
        format: FormatDescriptor,
        compressionLevel: Int
    ): ArchiveOutputStream<ArchiveEntry> {
        val buffered = BufferedOutputStream(file.outputStream())
        val level = compressionLevel.coerceIn(1, 9)
        @Suppress("UNCHECKED_CAST")
        return when (format.id) {
            "ZIP", "CBZ" -> ZipArchiveOutputStream(buffered).apply { setLevel(level) }
            "JAR" -> JarArchiveOutputStream(buffered).apply { setLevel(level) }
            "TAR" -> TarArchiveOutputStream(buffered).apply {
                setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            }
            "TAR_GZ" -> {
                val gzParams = GzipParameters().apply { this.compressionLevel = level }
                TarArchiveOutputStream(GzipCompressorOutputStream(buffered, gzParams)).apply {
                    setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                    setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                }
            }
            "TAR_BZ2" -> TarArchiveOutputStream(BZip2CompressorOutputStream(buffered)).apply {
                setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            }
            "TAR_XZ" -> TarArchiveOutputStream(XZCompressorOutputStream(buffered)).apply {
                setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            }
            else -> throw IOException("فرمت بایگانی خروجی (${format.id}) پشتیبانی نمی‌شود.")
        } as ArchiveOutputStream<ArchiveEntry>
    }

    private fun createEntry(
        archiveOut: ArchiveOutputStream<ArchiveEntry>,
        file: File,
        entryName: String
    ): ArchiveEntry {
        return when (archiveOut) {
            is TarArchiveOutputStream -> TarArchiveEntry(file, entryName)
            is JarArchiveOutputStream -> ZipArchiveEntry(file, entryName)
            is ZipArchiveOutputStream -> ZipArchiveEntry(file, entryName)
            else -> archiveOut.createArchiveEntry(file, entryName)
        }
    }

    private fun safeResolveOutputFile(destDir: File, canonicalRoot: String, rawEntryName: String): File {
        val cleanName = rawEntryName.replace('\\', '/').trimStart('/')
        val candidate = File(destDir, cleanName)
        val canonicalPath = candidate.canonicalPath
        if (!canonicalPath.startsWith(canonicalRoot)) {
            throw SecurityException("تلاش مشکوک برای پیمایش مسیر خارج از پوشه مقصد (Zip-Slip) مسدود شد: $rawEntryName")
        }
        return candidate
    }

    private fun singleSuccess(
        outFile: File,
        target: FormatDescriptor,
        startMs: Long,
        summaryFa: String
    ): ConversionResult.Success = ConversionResult.Success(
        artifacts = listOf(
            ConversionOutputArtifact(
                file = outFile,
                displayName = outFile.name,
                format = target,
                sizeBytes = outFile.length(),
                mimeType = target.primaryMimeType
            )
        ),
        engineId = descriptor.id,
        durationMs = System.currentTimeMillis() - startMs,
        summaryFa = summaryFa
    )

    private fun mapArchiveErrorMessage(t: Throwable): String {
        val msg = t.message.orEmpty()
        return when {
            t is PasswordRequiredException ||
                t is UnsupportedZipFeatureException ||
                msg.contains("password", ignoreCase = true) ||
                msg.contains("encryption", ignoreCase = true) ->
                "بایگانی رمزگذاری‌شده است؛ بازگشایی آفلاین فایل‌های دارای رمز پشتیبانی نمی‌شود."
            else -> t.message ?: "خطا در پردازش فایل فشرده رخ داد."
        }
    }

    companion object {
        private const val MAX_ARCHIVE_ENTRIES = 5000
        private const val MAX_EXTRACTED_BYTES = 512L * 1024L * 1024L
    }
}
