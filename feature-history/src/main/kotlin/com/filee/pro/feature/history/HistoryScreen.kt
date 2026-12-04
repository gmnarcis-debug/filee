package com.filee.pro.feature.history

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.filee.pro.core.common.calendar.JalaliCalendarService
import com.filee.pro.core.common.calendar.JalaliDateTime
import com.filee.pro.core.common.text.PersianNumberFormatter
import com.filee.pro.core.domain.conversion.ConversionHistoryEntry
import com.filee.pro.core.domain.conversion.JobStatus
import com.filee.pro.core.storage.SafFileManager
import com.filee.pro.core.ui.components.BidiFormatChip
import com.filee.pro.core.ui.components.BidiLtrText
import com.filee.pro.core.ui.components.FiloEmptyState
import com.filee.pro.core.ui.components.FiloOutlinedButton
import com.filee.pro.core.ui.components.FiloSearchField
import com.filee.pro.core.ui.components.FiloStatusBanner
import com.filee.pro.core.ui.components.FiloStatusPill
import com.filee.pro.core.ui.components.FiloStatusTone
import com.filee.pro.core.ui.components.FiloSurfaceCard
import com.filee.pro.core.ui.components.FiloTopAppBar
import com.filee.pro.core.ui.theme.FiloThemeTokens
import kotlinx.coroutines.launch
import java.io.File

private enum class HistoryTemporalGroup(val titleFa: String) {
    TODAY("امروز"),
    YESTERDAY("دیروز"),
    THIS_WEEK("این هفته"),
    OLDER("قدیمی‌تر")
}

private const val ONE_DAY_MS = 86_400_000L

@Composable
fun HistoryScreen(
    history: List<ConversionHistoryEntry>,
    safFileManager: SafFileManager,
    onDeleteEntry: suspend (String) -> Unit,
    onClearAll: suspend () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteEntry by remember { mutableStateOf<ConversionHistoryEntry?>(null) }
    var pendingSaveEntry by remember { mutableStateOf<ConversionHistoryEntry?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        val entry = pendingSaveEntry
        pendingSaveEntry = null
        if (uri != null && entry != null) {
            scope.launch {
                val file = entry.outputFilePath?.let { File(it) }
                if (file == null || !file.exists()) {
                    snackbarHostState.showSnackbar("فایل خروجی دیگر در حافظه موقت برنامه موجود نیست.")
                    return@launch
                }
                val res = safFileManager.copyFileToSafUri(file, uri)
                if (res.isSuccess) {
                    snackbarHostState.showSnackbar("فایل با موفقیت در حافظه دستگاه ذخیره شد.")
                } else {
                    snackbarHostState.showSnackbar(res.exceptionOrNull()?.message ?: "خطا در ذخیره‌سازی فایل")
                }
            }
        }
    }

    val filtered = remember(history, filterStatus, searchQuery) {
        val statusFiltered = when (filterStatus) {
            "COMPLETED" -> history.filter { it.status == JobStatus.COMPLETED }
            "FAILED" -> history.filter { it.status == JobStatus.FAILED || it.status == JobStatus.CANCELLED }
            else -> history
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            statusFiltered
        } else {
            statusFiltered.filter { entry ->
                entry.outputName.contains(q, ignoreCase = true) ||
                    entry.inputName.contains(q, ignoreCase = true) ||
                    entry.inputFormatId.contains(q, ignoreCase = true) ||
                    entry.targetFormatId.contains(q, ignoreCase = true)
            }
        }
    }

    val todayStartEpochMs = remember(history.size) {
        val nowJalali = JalaliCalendarService.toJalali(System.currentTimeMillis())
        JalaliCalendarService.toEpochMillis(
            JalaliDateTime(
                year = nowJalali.year,
                month = nowJalali.month,
                day = nowJalali.day,
                hour = 0,
                minute = 0,
                second = 0
            )
        )
    }

    val groupedEntries = remember(filtered, todayStartEpochMs) {
        filtered.groupBy { entry ->
            when {
                entry.createdAtEpochMs >= todayStartEpochMs -> HistoryTemporalGroup.TODAY
                entry.createdAtEpochMs >= todayStartEpochMs - ONE_DAY_MS -> HistoryTemporalGroup.YESTERDAY
                entry.createdAtEpochMs >= todayStartEpochMs - (6 * ONE_DAY_MS) -> HistoryTemporalGroup.THIS_WEEK
                else -> HistoryTemporalGroup.OLDER
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            FiloTopAppBar(
                title = "تاریخچه تبدیل‌ها",
                subtitle = "ثبت زمان شمسی و دسترسی به خروجی‌ها",
                actions = {
                    if (history.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier.testTag("history_clear_all_button")
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = "پاک کردن کل تاریخچه")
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
                .testTag("history_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (history.isNotEmpty()) {
                FiloSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "جست‌وجو در نام فایل یا فرمت...",
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("history_search_input")
                )
            }

            Row(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterStatus == null,
                    onClick = { filterStatus = null },
                    label = { Text("همه (${PersianNumberFormatter.formatInteger(history.size.toLong())})") }
                )
                FilterChip(
                    selected = filterStatus == "COMPLETED",
                    onClick = { filterStatus = if (filterStatus == "COMPLETED") null else "COMPLETED" },
                    label = { Text("موفق") }
                )
                FilterChip(
                    selected = filterStatus == "FAILED",
                    onClick = { filterStatus = if (filterStatus == "FAILED") null else "FAILED" },
                    label = { Text("ناموفق / لغو") }
                )
            }

            if (filtered.isEmpty()) {
                FiloEmptyState(
                    icon = Icons.Outlined.History,
                    title = if (history.isEmpty()) "تاریخچه تبدیل خالی است" else "موردی مطابق فیلتر پیدا نشد",
                    subtitle = if (history.isEmpty()) {
                        "پس از انجام هر تبدیل، جزئیات زمان شمسی، حجم و فایل خروجی اینجا ثبت می‌شود."
                    } else {
                        "عبارت جست‌وجو یا فیلتر وضعیت را تغییر دهید."
                    },
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("history_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HistoryTemporalGroup.entries.forEach { group ->
                        val groupItems = groupedEntries[group].orEmpty()
                        if (groupItems.isNotEmpty()) {
                            item(key = "header_${group.name}") {
                                HistoryTemporalHeader(
                                    title = group.titleFa,
                                    count = groupItems.size
                                )
                            }
                            items(groupItems, key = { it.id }) { entry ->
                                HistoryItemCard(
                                    entry = entry,
                                    onOpen = {
                                        val file = entry.outputFilePath?.let { File(it) }
                                        if (file == null || !file.exists()) {
                                            scope.launch { snackbarHostState.showSnackbar("فایل خروجی روی دستگاه موجود نیست.") }
                                        } else {
                                            val result = runCatching {
                                                val contentUri = safFileManager.uriForExportedFile(file)
                                                val intent = safFileManager.createViewIntent(
                                                    contentUri,
                                                    entry.outputMimeType ?: "*/*"
                                                )
                                                context.startActivity(intent)
                                            }
                                            if (result.isFailure) {
                                                scope.launch { snackbarHostState.showSnackbar("برنامه‌ای برای باز کردن این فرمت نصب نیست.") }
                                            }
                                        }
                                    },
                                    onShare = {
                                        val file = entry.outputFilePath?.let { File(it) }
                                        if (file == null || !file.exists()) {
                                            scope.launch { snackbarHostState.showSnackbar("فایل خروجی برای اشتراک‌گذاری موجود نیست.") }
                                        } else {
                                            runCatching {
                                                val contentUri = safFileManager.uriForExportedFile(file)
                                                context.startActivity(
                                                    safFileManager.createShareIntent(
                                                        contentUri,
                                                        entry.outputMimeType ?: "*/*",
                                                        "اشتراک‌گذاری ${entry.outputName}"
                                                    )
                                                )
                                            }.onFailure {
                                                scope.launch { snackbarHostState.showSnackbar("امکان اشتراک‌گذاری وجود ندارد.") }
                                            }
                                        }
                                    },
                                    onSave = {
                                        pendingSaveEntry = entry
                                        saveLauncher.launch(entry.outputName)
                                    },
                                    onDelete = {
                                        pendingDeleteEntry = entry
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(76.dp)) }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("پاک کردن تاریخچه") },
            text = { Text("آیا مطمئن هستید که می‌خواهید تمام سابقه تبدیل‌ها را از فهرست تاریخچه پاک کنید؟") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            onClearAll()
                            showClearDialog = false
                            snackbarHostState.showSnackbar("تاریخچه پاک شد.")
                        }
                    },
                    modifier = Modifier.testTag("confirm_clear_history_button")
                ) {
                    Text("پاک کن")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("انصراف") }
            }
        )
    }

    val entryToDelete = pendingDeleteEntry
    if (entryToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            title = { Text("حذف از تاریخچه") },
            text = { Text("آیا مورد «${entryToDelete.outputName.ifBlank { entryToDelete.inputName }}» از تاریخچه حذف شود؟") },
            confirmButton = {
                Button(
                    onClick = {
                        val targetId = entryToDelete.id
                        pendingDeleteEntry = null
                        scope.launch {
                            onDeleteEntry(targetId)
                            snackbarHostState.showSnackbar("مورد از تاریخچه حذف شد.")
                        }
                    }
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEntry = null }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun HistoryTemporalHeader(
    title: String,
    count: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.CalendarToday,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "$title (${PersianNumberFormatter.formatInteger(count.toLong())})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun HistoryItemCard(
    entry: ConversionHistoryEntry,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = FiloThemeTokens.colors
    val jalaliTime = remember(entry.createdAtEpochMs) {
        JalaliCalendarService.formatDateTime24Fa(entry.createdAtEpochMs)
    }
    val hasLocalFile = remember(entry.outputFilePath) {
        entry.outputFilePath?.let { File(it).exists() } == true
    }

    FiloSurfaceCard(
        modifier = modifier.testTag("history_card_${entry.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                BidiLtrText(
                    text = entry.outputName.ifBlank { entry.inputName },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = jalaliTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.size(8.dp))
            FiloStatusPill(
                label = entry.status.labelFa,
                tone = when (entry.status) {
                    JobStatus.COMPLETED -> FiloStatusTone.COMPLETED
                    JobStatus.FAILED -> FiloStatusTone.FAILED
                    JobStatus.CANCELLED -> FiloStatusTone.CANCELLED
                    JobStatus.RUNNING -> FiloStatusTone.PROCESSING
                    JobStatus.PENDING -> FiloStatusTone.WAITING
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BidiFormatChip(label = "${entry.inputFormatId} -> ${entry.targetFormatId}")
            }

            val reduction = entry.sizeReductionPercent
            Column(horizontalAlignment = Alignment.End) {
                val sizeLabel = buildString {
                    append(PersianNumberFormatter.formatFileSize(entry.inputSizeBytes))
                    if (entry.status == JobStatus.COMPLETED && entry.outputSizeBytes > 0L) {
                        append(" ← ")
                        append(PersianNumberFormatter.formatFileSize(entry.outputSizeBytes))
                    }
                }
                Text(
                    text = sizeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (reduction != null && reduction > 0) {
                    Text(
                        text = "${PersianNumberFormatter.formatInteger(reduction.toLong())}٪ کاهش حجم",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.success
                    )
                }
            }
        }

        if (entry.status != JobStatus.COMPLETED && !entry.errorMessageFa.isNullOrBlank()) {
            FiloStatusBanner(
                message = entry.errorMessageFa!!,
                tone = FiloStatusTone.FAILED
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (entry.status == JobStatus.COMPLETED && hasLocalFile) {
                FiloOutlinedButton(
                    text = "باز کردن",
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    onClick = onOpen,
                    modifier = Modifier.weight(1f)
                )
                FiloOutlinedButton(
                    text = "ذخیره",
                    icon = Icons.Outlined.SaveAlt,
                    onClick = onSave,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onShare) {
                    Icon(Icons.Outlined.Share, contentDescription = "اشتراک‌گذاری")
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف مورد")
            }
        }
    }
}
