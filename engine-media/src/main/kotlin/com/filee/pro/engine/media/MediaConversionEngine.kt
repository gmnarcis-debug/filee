package com.filee.pro.engine.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MediaConversionEngine(
    private val context: Context
) : ConversionEngine {

    private val videoInputs = setOf("MP4", "WEBM", "THREE_GP", "MKV", "MOV", "AVI")
    private val videoOutputs = setOf("MP4", "WEBM", "THREE_GP")
    private val audioInputs = setOf("MP3", "M4A", "WAV", "FLAC", "OGG")
    private val audioOutputs = setOf("M4A", "WAV")
    private val frameImageOutputs = setOf("PNG", "JPG", "WEBP")
    private val subtitleFormats = setOf("SRT", "VTT", "ASS", "LRC", "TXT")

    override val descriptor: EngineDescriptor = EngineDescriptor(
        id = EngineIds.MEDIA,
        nameFa = "موتور ویدیو، صدا و زیرنویس (Media3)",
        descriptionFa = "تبدیل سخت‌افزاری ویدیو و صدا با Media3 Transformer، استخراج فریم، خروجی WAV و تبدیل زیرنویس",
        categories = listOf(FormatCategory.VIDEO, FormatCategory.AUDIO, FormatCategory.SUBTITLE),
        libraryName = "AndroidX Media3 Transformer + MediaCodec + SubtitleEngine",
        libraryVersion = "1.9.0",
        licenseSpdx = "Apache-2.0",
        status = EngineRuntimeStatus.HARDWARE_DEPENDENT,
        supportedInputFormats = (videoInputs + audioInputs + subtitleFormats).toList(),
        supportedOutputFormats = (videoOutputs + audioOutputs + frameImageOutputs + subtitleFormats).toList(),
        limitationsFa = "کدگذاری ویدیو و صدا از کدک‌های سخت‌افزاری MediaCodec دستگاه استفاده می‌کند؛ خروجی MP3 به دلیل نبود رمزگذار نرم‌افزاری به M4A/AAC یا WAV هدایت می‌شود."
    )

    override fun supports(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions
    ): Boolean {
        return when {
            input.id in subtitleFormats && target.id in subtitleFormats ->
                !(input.id == "TXT" && target.id == "TXT")
            input.id in videoInputs && target.id in (videoOutputs + audioOutputs + frameImageOutputs) -> true
            input.id in audioInputs && target.id in audioOutputs -> true
            else -> false
        }
    }

    override suspend fun convert(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit
    ): ConversionResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        try {
            val input = request.inputs.firstOrNull()
                ?: return@withContext ConversionResult.Failure("NO_INPUT", "فایل رسانه‌ای انتخاب نشده است.")
            val target = request.targetFormat

            // 1. Subtitles (pure Kotlin, zero native codec dependency)
            if (input.format.id in subtitleFormats && target.id in subtitleFormats) {
                onProgress(ConversionProgress(30, "در حال خواندن و همگام‌سازی زیرنویس..."))
                val raw = input.file.readText(StandardCharsets.UTF_8)
                val cues = SubtitleConverter.parse(input.format.id, raw)
                if (cues.isEmpty()) {
                    return@withContext ConversionResult.Failure(
                        "EMPTY_SUBTITLE",
                        "هیچ خط زیرنویس معتبری در فایل ${input.displayName} یافت نشد."
                    )
                }
                val converted = SubtitleConverter.format(target.id, cues)
                val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
                outFile.writeText(converted, StandardCharsets.UTF_8)
                onProgress(ConversionProgress(100, "تبدیل زیرنویس کامل شد"))
                return@withContext singleSuccess(
                    outFile,
                    target,
                    startMs,
                    "${cues.size} خط زیرنویس به فرمت ${target.id} تبدیل شد."
                )
            }

            // 2. Video Frame Extraction -> PNG/JPG/WEBP
            if (input.format.id in videoInputs && target.id in frameImageOutputs) {
                return@withContext extractVideoFrame(input.file, target, request, onProgress, startMs)
            }

            // 3. Direct WAV -> WAV normalization / PCM audio decode -> WAV
            if (target.id == "WAV" && (input.format.id in audioInputs || input.format.id in videoInputs)) {
                return@withContext decodeMediaToWav(input.file, target, request, onProgress, startMs)
            }

            // 4. Video/Audio Hardware Transcode & Audio Extraction via Media3 Transformer
            if ((input.format.id in videoInputs && target.id in (videoOutputs + audioOutputs)) ||
                (input.format.id in audioInputs && target.id in audioOutputs)
            ) {
                return@withContext runMedia3Transformer(input.file, input.format, target, request, onProgress, startMs)
            }

            ConversionResult.Failure(
                "UNSUPPORTED_MEDIA_ROUTE",
                "مسیر تبدیل ${input.format.id} به ${target.id} پشتیبانی نمی‌شود."
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ConversionResult.Failure(
                errorCode = "MEDIA_ENGINE_ERROR",
                messageFa = t.message ?: "خطا در پردازش رسانه رخ داد.",
                cause = t
            )
        }
    }

    private suspend fun extractVideoFrame(
        videoFile: File,
        target: FormatDescriptor,
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        onProgress(ConversionProgress(25, "در حال باز کردن جریان ویدیو و استخراج فریم..."))
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val frameUs = request.options.frameTimestampMs.coerceAtLeast(0L) * 1000L
            val bitmap = retriever.getFrameAtTime(frameUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return ConversionResult.Failure(
                    "FRAME_EXTRACTION_FAILED",
                    "امکان استخراج فریم از ویدیو وجود ندارد (کدک پشتیبانی نشد یا فایل ناقص است)."
                )

            val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
            val quality = request.options.quality.coerceIn(20, 100)
            outFile.outputStream().use { out ->
                val fmt = when (target.id) {
                    "JPG" -> Bitmap.CompressFormat.JPEG
                    "WEBP" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    else -> Bitmap.CompressFormat.PNG
                }
                bitmap.compress(fmt, quality, out)
            }
            bitmap.recycle()
            onProgress(ConversionProgress(100, "فریم ویدیو استخراج شد"))
            return singleSuccess(outFile, target, startMs, "فریم ویدیو با فرمت ${target.id} ذخیره شد.")
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun decodeMediaToWav(
        mediaFile: File,
        target: FormatDescriptor,
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        // Fast path if valid RIFF WAVE input -> clean pass-through copy
        val header = mediaFile.inputStream().use { s ->
            ByteArray(12).also { s.read(it) }
        }
        if (header.size >= 12 &&
            String(header, 0, 4, StandardCharsets.ISO_8859_1) == "RIFF" &&
            String(header, 8, 4, StandardCharsets.ISO_8859_1) == "WAVE"
        ) {
            onProgress(ConversionProgress(60, "در حال بازنویسی هدر استاندارد WAV..."))
            val outFile = File(request.outputDir, "${request.outputBaseName}.wav")
            mediaFile.copyTo(outFile, overwrite = true)
            onProgress(ConversionProgress(100, "تکمیل شد"))
            return singleSuccess(outFile, target, startMs, "فایل صوتی WAV آماده شد.")
        }

        onProgress(ConversionProgress(20, "در حال رمزگشایی صدا به PCM بدون افت..."))
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(mediaFile.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                return ConversionResult.Failure("NO_AUDIO_TRACK", "هیچ ترک صوتی در فایل ورودی یافت نشد.")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val outFile = File(request.outputDir, "${request.outputBaseName}.wav")
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val maxPcmLimit = Int.MAX_VALUE.toLong() - 36L

            val totalPcmBytes = try {
                streamPcmToWav(outFile, sampleRate, channels, 16) { writeChunk ->
                    var writtenSoFar = 0L
                    while (!outputDone) {
                        currentCoroutineContext().ensureActive()
                        if (!inputDone) {
                            val inIdx = codec.dequeueInputBuffer(10_000L)
                            if (inIdx >= 0) {
                                val buf = codec.getInputBuffer(inIdx)!!
                                val sampleSize = extractor.readSampleData(buf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                        val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                        if (outIdx >= 0) {
                            if (bufferInfo.size > 0) {
                                val outBuf = codec.getOutputBuffer(outIdx)!!
                                val chunk = ByteArray(bufferInfo.size)
                                outBuf.get(chunk)
                                outBuf.clear()
                                writtenSoFar += chunk.size
                                if (writtenSoFar > maxPcmLimit) {
                                    throw IllegalStateException("حجم فایل WAV از حداکثر ظرفیت استاندارد RIFF (۲ گیگابایت) بیشتر است.")
                                }
                                writeChunk(chunk, chunk.size)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                runCatching { outFile.delete() }
                throw t
            }

            if (totalPcmBytes <= 0L) {
                runCatching { outFile.delete() }
                return ConversionResult.Failure("EMPTY_AUDIO", "هیچ داده صوتی قابل رمزگشایی در فایل یافت نشد.")
            }

            onProgress(ConversionProgress(100, "فایل WAV ساخته شد"))
            return singleSuccess(outFile, target, startMs, "صدای PCM با موفقیت به WAV تبدیل شد.")
        } finally {
            runCatching { codec?.stop(); codec?.release() }
            runCatching { extractor.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runMedia3Transformer(
        inputFile: File,
        sourceFormat: FormatDescriptor,
        target: FormatDescriptor,
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
        val extractAudioOnly = target.id == "M4A"

        return withContext(Dispatchers.Main) {
            onProgress(ConversionProgress(10, "آماده‌سازی موتور سخت‌افزاری Media3..."))
            val mediaItem = MediaItem.fromUri(Uri.fromFile(inputFile))
            val editedBuilder = EditedMediaItem.Builder(mediaItem)

            if (extractAudioOnly) {
                editedBuilder.setRemoveVideo(true)
            } else {
                if (!request.options.preserveAudio) {
                    editedBuilder.setRemoveAudio(true)
                }
                request.options.targetVideoHeightPx?.takeIf { it > 0 }?.let { targetH ->
                    editedBuilder.setEffects(
                        Effects(
                            emptyList(),
                            listOf(Presentation.createForHeight(targetH))
                        )
                    )
                }
            }

            val videoMime = when (target.id) {
                "WEBM" -> MimeTypes.VIDEO_VP9
                "MP4", "THREE_GP" -> MimeTypes.VIDEO_H264
                else -> null
            }
            val audioMime = when (target.id) {
                "WEBM" -> MimeTypes.AUDIO_OPUS
                "MP4", "THREE_GP", "M4A" -> MimeTypes.AUDIO_AAC
                else -> null
            }

            suspendCancellableCoroutine<ConversionResult> { cont ->
                var transformer: Transformer? = null
                val progressJob = launch {
                    val holder = ProgressHolder()
                    while (isActive) {
                        val t = transformer
                        if (t != null) {
                            val state = t.getProgress(holder)
                            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                                val pct = holder.progress.coerceIn(10, 95)
                                onProgress(
                                    ConversionProgress(
                                        percent = pct,
                                        stageFa = if (extractAudioOnly) "در حال استخراج و کدگذاری صدا..." else "در حال تبدیل ویدیو (${pct}٪)..."
                                    )
                                )
                            }
                        }
                        delay(250L)
                    }
                }

                val builder = Transformer.Builder(context.applicationContext)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            progressJob.cancel()
                            if (cont.isActive) {
                                cont.resume(
                                    singleSuccess(
                                        outFile,
                                        target,
                                        startMs,
                                        if (extractAudioOnly) {
                                            "صدا با فرمت ${target.id} استخراج شد."
                                        } else {
                                            "ویدیو با موفقیت به ${target.id} تبدیل شد."
                                        }
                                    )
                                )
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            progressJob.cancel()
                            if (cont.isActive) {
                                cont.resume(
                                    ConversionResult.Failure(
                                        errorCode = "MEDIA3_TRANSFORM_ERROR",
                                        messageFa = "کدک سخت‌افزاری دستگاه نتوانست ${sourceFormat.id} را به ${target.id} تبدیل کند: ${exportException.localizedMessage ?: exportException.errorCodeName}",
                                        cause = exportException
                                    )
                                )
                            }
                        }
                    })

                if (!extractAudioOnly && videoMime != null) {
                    builder.setVideoMimeType(videoMime)
                }
                if (audioMime != null && (extractAudioOnly || request.options.preserveAudio)) {
                    builder.setAudioMimeType(audioMime)
                }

                try {
                    transformer = builder.build()
                    cont.invokeOnCancellation {
                        progressJob.cancel()
                        runCatching { transformer?.cancel() }
                    }
                    transformer.start(editedBuilder.build(), outFile.absolutePath)
                } catch (err: Throwable) {
                    progressJob.cancel()
                    if (cont.isActive) {
                        cont.resumeWithException(err)
                    }
                }
            }
        }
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

    companion object {
        fun buildWavHeader(
            dataSizeBytes: Int,
            sampleRate: Int,
            channels: Int,
            bitsPerSample: Int
        ): ByteArray {
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = (channels * bitsPerSample / 8).toShort()
            return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(StandardCharsets.US_ASCII))
                putInt(36 + dataSizeBytes)
                put("WAVE".toByteArray(StandardCharsets.US_ASCII))
                put("fmt ".toByteArray(StandardCharsets.US_ASCII))
                putInt(16)
                putShort(1) // PCM
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(byteRate)
                putShort(blockAlign)
                putShort(bitsPerSample.toShort())
                put("data".toByteArray(StandardCharsets.US_ASCII))
                putInt(dataSizeBytes)
            }.array()
        }

        suspend fun streamPcmToWav(
            outFile: File,
            sampleRate: Int,
            channels: Int,
            bitsPerSample: Int,
            producer: suspend (writeChunk: suspend (ByteArray, Int) -> Unit) -> Unit
        ): Long {
            var totalPcmBytes = 0L
            BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                out.write(buildWavHeader(0, sampleRate, channels, bitsPerSample))
                producer { chunk, length ->
                    if (length > 0) {
                        out.write(chunk, 0, length)
                        totalPcmBytes += length
                    }
                }
                out.flush()
            }
            RandomAccessFile(outFile, "rw").use { raf ->
                raf.seek(0L)
                raf.write(buildWavHeader(totalPcmBytes.toInt(), sampleRate, channels, bitsPerSample))
            }
            return totalPcmBytes
        }

        fun writeWavFile(
            outFile: File,
            pcmData: ByteArray,
            sampleRate: Int,
            channels: Int,
            bitsPerSample: Int
        ) {
            val header = buildWavHeader(pcmData.size, sampleRate, channels, bitsPerSample)
            outFile.outputStream().use { out ->
                out.write(header)
                out.write(pcmData)
                out.flush()
            }
        }

        fun probeSupportedCodecs(): List<String> {
            return runCatching {
                val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
                list.codecInfos
                    .filter { it.isEncoder }
                    .flatMap { info -> info.supportedTypes.toList() }
                    .distinct()
                    .sorted()
            }.getOrDefault(emptyList())
        }
    }
}
