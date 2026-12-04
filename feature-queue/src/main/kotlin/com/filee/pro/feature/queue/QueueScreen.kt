package com.filee.pro.feature.queue

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.filee.pro.core.common.text.PersianNumberFormatter
import com.filee.pro.core.domain.conversion.ConversionJob
import com.filee.pro.core.domain.conversion.JobStatus
import com.filee.pro.core.storage.SafFileManager
import com.filee.pro.core.ui.components.BidiFormatChip
import com.filee.pro.core.ui.components.BidiLtrText
import com.filee.pro.core.ui.components.FiloEmptyState
import com.filee.pro.core.ui.components.FiloGlassCard
import com.filee.pro.core.ui.components.FiloOutlinedButton
import com.filee.pro.core.ui.components.FiloPrimaryButton
import com.filee.pro.core.ui.components.FiloStatusBanner
import com.filee.pro.core.ui.components.FiloStatusPill
import com.filee.pro.core.ui.components.FiloStatusTone
import com.filee.pro.core.ui.components.FiloSurfaceCard
import com.filee.pro.core.ui.components.FiloTopAppBar
import com.filee.pro.core.ui.theme.FiloThemeTokens
import kotlinx.coroutines.launch
import java.io.File

private enum class QueueFilter(val labelFa: String) {
    ALL("همه"),
    ACTIVE("در حال پردازش"),
    COMPLETED("تکمیل‌شده"),
    TERMINATED_OTHER("ناموفق / لغوشده")
}

@Composable
fun QueueScreen(
    jobs: List<ConversionJob>,
    safFileManager: SafFileManager,
    onCancelJob: suspend (String) -> Unit,
    onRetryJob: suspend (String) -> Unit,
    onRemoveJob: suspend (String) -> Unit,
    onClearCompleted: suspend () -> Unit,
    onGoToConvert: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    var selectedFilterName by rememberSaveable { mutableStateOf(QueueFilter.ALL.name) }
    var pendingSaveJob by remember { mutableStateOf<ConversionJob?>(null) }

    val selectedFilter = remember(selectedFilterName) {
        QueueFilter.entries.firstOrNull { it.name == selectedFilterName } ?: QueueFilter.ALL
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        val job = pendingSaveJob
        pendingSaveJob = null
        if (uri != null && job != null) {
            scope.launch {
                val outFile = job.outputFilePath?.let(::File)
                if (outFile != null && outFile.exists()) {
                    val result = safFileManager.copyFileToSafUri(outFile, uri)
                    val msg = result.fold(
                        onSuccess = { "فایل خروجی با موفقیت ذخیره شد." },
                        onFailure = { it.message ?: "خطا در ذخیره‌سازی فایل." }
                    )
                    snackbarHostState.showSnackbar(msg)
                } else {
                    snackbarHostState.showSnackbar("فایل خروجی روی حافظه موقت برنامه یافت نشد.")
                }
            }
        }
    }

    val activeCount = remember(jobs) {
        jobs.count { it.status == JobStatus.PENDING || it.status == JobStatus.RUNNING }
    }
    val completedCount = remember(jobs) {
        jobs.count { it.status == JobStatus.COMPLETED }
    }
    val failedCount = remember(jobs) {
        jobs.count { it.status == JobStatus.FAILED || it.status == JobStatus.CANCELLED }
    }
    val terminalCount = remember(completedCount, failedCount) {
        completedCount + failedCount
    }

    val filteredJobs = remember(jobs, selectedFilter) {
        when (selectedFilter) {
            QueueFilter.ALL -> jobs
            QueueFilter.ACTIVE -> jobs.filter { it.status == JobStatus.PENDING || it.status == JobStatus.RUNNING }
            QueueFilter.COMPLETED -> jobs.filter { it.status == JobStatus.COMPLETED }
            QueueFilter.TERMINATED_OTHER -> jobs.filter { it.status == JobStatus.FAILED || it.status == JobStatus.CANCELLED }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            FiloTopAppBar(
                title = "صف تبدیل فایل‌ها",
                subtitle = "پردازش آفلاین و مدیریت خروجی‌ها",
                actions = {
                    if (terminalCount > 0) {
                        IconButton(
                            onClick = { scope.launch { onClearCompleted() } },
                            modifier = Modifier.testTag("queue_clear_completed")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "پاک‌سازی کارهای پایان‌یافته"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            QueueSummaryBanner(
                totalCount = jobs.size,
                activeCount = activeCount,
                completedCount = completedCount,
                failedCount = failedCount,
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QueueFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        QueueFilter.ALL -> jobs.size
                        QueueFilter.ACTIVE -> activeCount
                        QueueFilter.COMPLETED -> completedCount
                        QueueFilter.TERMINATED_OTHER -> failedCount
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilterName = filter.name },
                        label = {
                            Text(
                                text = if (count > 0) {
                                    "${filter.labelFa} (${PersianNumberFormatter.formatInteger(count.toLong())})"
                                } else {
                                    filter.labelFa
                                },
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("queue_filter_${filter.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredJobs.isEmpty()) {
                FiloEmptyState(
                    icon = Icons.Outlined.HourglassEmpty,
                    title = if (jobs.isEmpty()) "صف تبدیل در حال حاضر خالی است" else "موردی با این فیلتر یافت نشد",
                    subtitle = if (jobs.isEmpty()) {
                        "از بخش تبدیل می‌توانید یک یا چند فایل را هم‌زمان در صف آفلاین فیلو پرو قرار دهید."
                    } else {
                        "برای مشاهده سایر وظایف تبدیل، فیلتر «همه» را انتخاب کنید."
                    },
                    actionLabel = "شروع تبدیل جدید",
                    actionIcon = Icons.Outlined.Transform,
                    actionTestTag = "queue_go_to_convert_button",
                    onAction = onGoToConvert,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .testTag("queue_empty_card")
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("queue_lazy_column"),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredJobs, key = { it.id }) { job ->
                        QueueJobCard(
                            job = job,
                            reduceMotion = reduceMotion,
                            onCancel = { scope.launch { onCancelJob(job.id) } },
                            onRetry = { scope.launch { onRetryJob(job.id) } },
                            onRemove = { scope.launch { onRemoveJob(job.id) } },
                            onSave = {
                                pendingSaveJob = job
                                saveLauncher.launch(job.outputName ?: "filo_pro_output")
                            },
                            onOpen = {
                                val intent = resolveExportIntent(
                                    safFileManager = safFileManager,
                                    job = job,
                                    forShare = false
                                )
                                if (intent != null) {
                                    runCatching { context.startActivity(intent) }
                                        .onFailure {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("برنامه‌ای برای باز کردن این فرمت روی دستگاه یافت نشد.")
                                            }
                                        }
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("فایل خروجی برای باز کردن در دسترس نیست.")
                                    }
                                }
                            },
                            onShare = {
                                val intent = resolveExportIntent(
                                    safFileManager = safFileManager,
                                    job = job,
                                    forShare = true
                                )
                                if (intent != null) {
                                    runCatching { context.startActivity(intent) }
                                        .onFailure {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("خطا در اشتراک‌گذاری فایل خروجی.")
                                            }
                                        }
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("فایل خروجی برای اشتراک‌گذاری یافت نشد.")
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueSummaryBanner(
    totalCount: Int,
    activeCount: Int,
    completedCount: Int,
    failedCount: Int,
    modifier: Modifier = Modifier
) {
    val semantic = FiloThemeTokens.colors
    FiloGlassCard(
        modifier = modifier,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "مجموع وظایف: ${PersianNumberFormatter.formatInteger(totalCount.toLong())}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "پردازش هم‌زمان حداکثر ۲ فایل کاملاً آفلاین",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QueueCountMetricChip(
                    label = "فعال: ${PersianNumberFormatter.formatInteger(activeCount.toLong())}",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                QueueCountMetricChip(
                    label = "موفق: ${PersianNumberFormatter.formatInteger(completedCount.toLong())}",
                    containerColor = semantic.successContainer,
                    contentColor = semantic.onSuccessContainer
                )
                if (failedCount > 0) {
                    QueueCountMetricChip(
                        label = "خطا: ${PersianNumberFormatter.formatInteger(failedCount.toLong())}",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueCountMetricChip(
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun QueueJobCard(
    job: ConversionJob,
    reduceMotion: Boolean,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onSave: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit
) {
    val isActive = job.status == JobStatus.RUNNING || job.status == JobStatus.PENDING
    val isCompleted = job.status == JobStatus.COMPLETED

    val pulseAlpha = if (job.status == JobStatus.RUNNING && !reduceMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "queue_pulse_${job.id}")
        val animated by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse
            ),
            label = "queue_dot_alpha"
        )
        animated
    } else {
        1f
    }

    FiloSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("queue_job_card_${job.id}"),
        borderColor = when (job.status) {
            JobStatus.RUNNING -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            JobStatus.FAILED -> MaterialTheme.colorScheme.error.copy(alpha = 0.38f)
            else -> MaterialTheme.colorScheme.outlineVariant
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BidiLtrText(
                    text = job.outputName?.takeIf { isCompleted } ?: job.inputName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BidiFormatChip(label = job.inputFormatId)
                    Text(
                        text = "←",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    BidiFormatChip(label = job.targetFormatId)
                }
            }

            Spacer(modifier = Modifier.size(8.dp))

            FiloStatusPill(
                label = job.status.labelFa,
                tone = job.status.toFiloTone()
            )
        }

        if (isActive) {
            val fraction = (job.progressPercent.coerceIn(0, 100)) / 100f
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp)),
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (job.status == JobStatus.RUNNING) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Text(
                        text = job.stageFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${PersianNumberFormatter.formatInteger(job.progressPercent.toLong())}٪",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (job.status == JobStatus.FAILED || job.status == JobStatus.CANCELLED) {
            FiloStatusBanner(
                message = job.errorMessageFa ?: job.stageFa,
                tone = if (job.status == JobStatus.FAILED) FiloStatusTone.FAILED else FiloStatusTone.CANCELLED
            )
        }

        val sizeLine = buildString {
            if (job.inputSizeBytes > 0L) {
                append("ورودی: ")
                append(PersianNumberFormatter.formatFileSize(job.inputSizeBytes))
            }
            if (isCompleted && job.outputSizeBytes > 0L) {
                if (isNotEmpty()) append("  •  ")
                append("خروجی: ")
                append(PersianNumberFormatter.formatFileSize(job.outputSizeBytes))
            }
        }
        if (sizeLine.isNotEmpty()) {
            Text(
                text = sizeLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isActive) {
                FiloOutlinedButton(
                    text = "لغو",
                    icon = Icons.Outlined.Close,
                    onClick = onCancel,
                    modifier = Modifier.testTag("queue_cancel_${job.id}")
                )
            }

            if (isCompleted) {
                FiloPrimaryButton(
                    text = "باز کردن",
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    onClick = onOpen,
                    modifier = Modifier.testTag("queue_open_${job.id}")
                )
                FiloOutlinedButton(
                    text = "ذخیره",
                    icon = Icons.Outlined.SaveAlt,
                    onClick = onSave,
                    modifier = Modifier.testTag("queue_save_${job.id}")
                )
                FiloOutlinedButton(
                    text = "اشتراک‌گذاری",
                    icon = Icons.Outlined.Share,
                    onClick = onShare,
                    modifier = Modifier.testTag("queue_share_${job.id}")
                )
            }

            if (job.status == JobStatus.FAILED || job.status == JobStatus.CANCELLED) {
                FiloPrimaryButton(
                    text = "تلاش مجدد",
                    icon = Icons.Outlined.Refresh,
                    onClick = onRetry,
                    modifier = Modifier.testTag("queue_retry_${job.id}")
                )
            }

            if (!isActive) {
                TextButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("queue_remove_${job.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("حذف")
                }
            }
        }
    }
}

private fun JobStatus.toFiloTone(): FiloStatusTone = when (this) {
    JobStatus.PENDING -> FiloStatusTone.WAITING
    JobStatus.RUNNING -> FiloStatusTone.PROCESSING
    JobStatus.COMPLETED -> FiloStatusTone.COMPLETED
    JobStatus.FAILED -> FiloStatusTone.FAILED
    JobStatus.CANCELLED -> FiloStatusTone.CANCELLED
}

private fun resolveExportIntent(
    safFileManager: SafFileManager,
    job: ConversionJob,
    forShare: Boolean
): Intent? {
    val mime = job.outputMimeType ?: "*/*"
    val file = job.outputFilePath?.let(::File)
    val uri: Uri = when {
        file != null && file.exists() -> runCatching { safFileManager.uriForExportedFile(file) }.getOrNull()
            ?: job.outputUri?.let(Uri::parse)
        !job.outputUri.isNullOrBlank() -> Uri.parse(job.outputUri)
        else -> null
    } ?: return null

    return if (forShare) {
        safFileManager.createShareIntent(uri, mime, job.outputName ?: "اشتراک‌گذاری فایل")
    } else {
        safFileManager.createViewIntent(uri, mime)
    }
}
