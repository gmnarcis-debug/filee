package com.filee.pro.feature.convert

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.filee.pro.core.common.text.PersianNumberFormatter
import com.filee.pro.core.conversion.ConversionCoordinator
import com.filee.pro.core.conversion.OutputSizeEstimator
import com.filee.pro.core.domain.conversion.PresetDefinition
import com.filee.pro.core.domain.conversion.RecentFileEntry
import com.filee.pro.core.engineapi.ArchiveOperation
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.PdfOperation
import com.filee.pro.core.engineapi.PdfPageSize
import com.filee.pro.core.formats.ConversionRoutePlanner
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import com.filee.pro.core.formats.FormatRegistry
import com.filee.pro.core.formats.RoutePlanResult
import com.filee.pro.core.formats.SupportLevel
import com.filee.pro.core.storage.SafFileManager
import com.filee.pro.core.ui.components.BidiFormatChip
import com.filee.pro.core.ui.components.BidiLtrText
import com.filee.pro.core.ui.components.FiloGlassCard
import com.filee.pro.core.ui.components.FiloOutlinedButton
import com.filee.pro.core.ui.components.FiloPrimaryButton
import com.filee.pro.core.ui.components.FiloSearchField
import com.filee.pro.core.ui.components.FiloStatusBanner
import com.filee.pro.core.ui.components.FiloStatusPill
import com.filee.pro.core.ui.components.FiloStatusTone
import com.filee.pro.core.ui.components.FiloSurfaceCard
import com.filee.pro.core.ui.components.FiloTopAppBar
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

data class SelectedConvertItem(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val detectedFormat: FormatDescriptor?,
    val overrideFormatId: String? = null
) {
    val effectiveFormat: FormatDescriptor?
        get() = overrideFormatId?.let(FormatRegistry::findById) ?: detectedFormat
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConvertScreen(
    safFileManager: SafFileManager,
    coordinator: ConversionCoordinator,
    recentFiles: List<RecentFileEntry> = emptyList(),
    preselectedPreset: PresetDefinition? = null,
    preselectedUris: List<Uri> = emptyList(),
    initialCategory: FormatCategory? = null,
    onConversionStarted: () -> Unit = {},
    onSavePreset: suspend (PresetDefinition) -> Unit = {},
    onOpenFormatMatrix: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedItems by remember { mutableStateOf<List<SelectedConvertItem>>(emptyList()) }
    var selectedTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var options by remember { mutableStateOf(ConversionOptions()) }
    var combineMultiInputs by rememberSaveable { mutableStateOf(false) }
    var showOverrideDialogForIndex by remember { mutableStateOf<Int?>(null) }
    var showSavePresetDialog by rememberSaveable { mutableStateOf(false) }
    var isStarting by remember { mutableStateOf(false) }
    var fileAccessWarning by remember { mutableStateOf<String?>(null) }

    suspend fun inspectAndAppendUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val existingSet = selectedItems.mapTo(mutableSetOf()) { it.uri.toString() }
        val additions = mutableListOf<SelectedConvertItem>()
        var inaccessibleCount = 0

        for (uri in uris) {
            if (uri.toString() in existingSet) continue
            safFileManager.takePersistableReadPermissionIfPossible(uri)
            val metaResult = safFileManager.inspectUri(uri)
            val meta = metaResult.getOrNull()
            if (meta == null) {
                inaccessibleCount++
                continue
            }
            additions.add(
                SelectedConvertItem(
                    uri = uri,
                    displayName = meta.displayName,
                    sizeBytes = meta.sizeBytes.coerceAtLeast(0L),
                    detectedFormat = meta.detectedFormat
                )
            )
            existingSet.add(uri.toString())
        }

        if (additions.isNotEmpty()) {
            selectedItems = selectedItems + additions
            fileAccessWarning = null
        }
        if (inaccessibleCount > 0) {
            fileAccessWarning = "دسترسی به ${PersianNumberFormatter.formatInteger(inaccessibleCount.toLong())} فایل امکان‌پذیر نبود؛ لطفاً دوباره از حافظه انتخاب کنید."
        }
    }

    LaunchedEffect(preselectedUris) {
        if (preselectedUris.isNotEmpty()) {
            inspectAndAppendUris(preselectedUris)
        }
    }

    LaunchedEffect(preselectedPreset?.id) {
        if (preselectedPreset != null) {
            selectedTargetId = preselectedPreset.targetFormatId
            options = ConversionOptions.fromJsonString(preselectedPreset.optionsJson)
            if (options.archiveOperation == ArchiveOperation.CREATE_ARCHIVE ||
                options.pdfOperation == PdfOperation.MERGE
            ) {
                combineMultiInputs = true
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch { inspectAndAppendUris(uris) }
        }
    }

    val primarySourceFormat = selectedItems.firstNotNullOfOrNull { it.effectiveFormat }
    val desktopOnlyItem = selectedItems.firstOrNull {
        it.effectiveFormat?.supportLevel == SupportLevel.DESKTOP_ONLY
    }
    val hasUnidentifiedItem = selectedItems.any { it.effectiveFormat == null }

    val compatibleTargets = remember(selectedItems, combineMultiInputs, initialCategory) {
        val formats = selectedItems.mapNotNull { it.effectiveFormat }
        val rawTargets = if (formats.isEmpty()) {
            if (initialCategory != null) {
                FormatRegistry.byCategory(initialCategory).filter { it.canWrite }
            } else {
                emptyList()
            }
        } else if (selectedItems.size > 1 && combineMultiInputs) {
            val bundleTargets = mutableListOf<FormatDescriptor>()
            listOf("ZIP", "TAR", "TAR_GZ", "TAR_BZ2", "TAR_XZ").mapNotNullTo(bundleTargets) {
                FormatRegistry.findById(it)
            }
            if (formats.all { it.id in setOf("JPG", "PNG", "WEBP", "BMP", "GIF", "PDF") }) {
                FormatRegistry.findById("PDF")?.let { bundleTargets.add(0, it) }
            }
            bundleTargets.distinctBy { it.id }
        } else {
            var intersection: List<FormatDescriptor> = ConversionRoutePlanner.compatibleTargetsFor(formats.first())
            for (fmt in formats.drop(1)) {
                val allowedIds = ConversionRoutePlanner.compatibleTargetsFor(fmt).mapTo(mutableSetOf()) { it.id }
                intersection = intersection.filter { it.id in allowedIds }
            }
            if (selectedItems.size > 1) {
                val archiveExtras = listOf("ZIP", "TAR", "TAR_GZ").mapNotNull { FormatRegistry.findById(it) }
                (intersection + archiveExtras).distinctBy { it.id }
            } else {
                intersection
            }
        }
        rawTargets.filter { it.supportLevel != SupportLevel.DESKTOP_ONLY && it.canWrite }
    }

    LaunchedEffect(compatibleTargets) {
        if (compatibleTargets.isNotEmpty() && selectedTargetId !in compatibleTargets.map { it.id }) {
            selectedTargetId = compatibleTargets.first().id
        }
    }

    val targetFormat = remember(selectedTargetId, compatibleTargets) {
        selectedTargetId?.let(FormatRegistry::findById) ?: compatibleTargets.firstOrNull()
    }

    val activeRoutePlan = remember(primarySourceFormat, targetFormat, selectedItems.size, combineMultiInputs) {
        if (primarySourceFormat != null && targetFormat != null) {
            ConversionRoutePlanner.planRoute(primarySourceFormat, targetFormat)
        } else {
            null
        }
    }

    val readableFormats = remember(initialCategory) {
        val allReadable = FormatRegistry.allFormats.filter { it.canRead && it.supportLevel != SupportLevel.DESKTOP_ONLY }
        if (initialCategory == null) allReadable
        else allReadable.sortedBy { if (it.category == initialCategory) 0 else 1 }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            FiloTopAppBar(
                title = "استودیو تبدیل آفلاین",
                subtitle = initialCategory?.let { "دسته پیشنهادی: ${it.titleFa}" },
                actions = {
                    IconButton(
                        onClick = onOpenFormatMatrix,
                        modifier = Modifier.testTag("convert_open_matrix_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Apps,
                            contentDescription = "ماتریس فرمت‌های پشتیبانی‌شده"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val maxContentWidth = if (maxWidth >= 600.dp) 740.dp else 600.dp

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("convert_lazy_column"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (preselectedPreset != null) {
                    item {
                        FiloGlassCard(
                            modifier = Modifier
                                .widthIn(max = maxContentWidth)
                                .fillMaxWidth(),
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
                                        text = "پریست فعال: ${preselectedPreset.nameFa}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = preselectedPreset.descriptionFa,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BidiFormatChip(label = preselectedPreset.targetFormatId)
                            }
                        }
                    }
                }

                // 1. Step One: Input Files
                item {
                    FiloSurfaceCard(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth(),
                        contentPadding = 16.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StepHeaderBadge(stepNumber = "۱", title = "انتخاب فایل‌های ورودی")
                            if (selectedItems.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        selectedItems = emptyList()
                                        fileAccessWarning = null
                                    }
                                ) {
                                    Text("پاک‌کردن")
                                }
                            }
                        }

                        FiloPrimaryButton(
                            text = if (selectedItems.isEmpty()) "انتخاب فایل از حافظه دستگاه" else "افزودن فایل دیگر",
                            icon = if (selectedItems.isEmpty()) Icons.Outlined.FileOpen else Icons.Outlined.Add,
                            onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("convert_pick_files_button")
                        )

                        if (fileAccessWarning != null) {
                            FiloStatusBanner(
                                message = fileAccessWarning!!,
                                tone = FiloStatusTone.WARNING
                            )
                        }

                        if (recentFiles.isNotEmpty()) {
                            Text(
                                text = "دسترسی سریع به فایل‌های اخیر:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recentFiles.take(6).forEach { recent ->
                                    FilterChip(
                                        selected = selectedItems.any { it.uri.toString() == recent.uriString },
                                        onClick = {
                                            scope.launch {
                                                inspectAndAppendUris(listOf(Uri.parse(recent.uriString)))
                                            }
                                        },
                                        leadingIcon = { BidiFormatChip(label = recent.formatId) },
                                        label = {
                                            BidiLtrText(
                                                text = recent.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                                modifier = Modifier.widthIn(max = 150.dp)
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        if (selectedItems.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                selectedItems.forEachIndexed { index, item ->
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                BidiLtrText(
                                                    text = item.displayName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = PersianNumberFormatter.formatFileSize(item.sizeBytes),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            BidiFormatChip(
                                                label = item.effectiveFormat?.id ?: "نامشخص"
                                            )
                                            TextButton(
                                                onClick = { showOverrideDialogForIndex = index }
                                            ) {
                                                Text("فرمت")
                                            }
                                            IconButton(
                                                onClick = {
                                                    selectedItems = selectedItems.filterIndexed { i, _ -> i != index }
                                                },
                                                modifier = Modifier.testTag("convert_remove_file_$index")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = "حذف فایل از لیست"
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (selectedItems.size > 1) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp)
                                ) {
                                    Text(
                                        text = "ترکیب همه فایل‌ها در یک خروجی واحد",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "مناسب ادغام PDF و عکس‌ها یا ساخت بایگانی ZIP/TAR",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = combineMultiInputs,
                                    onCheckedChange = { combineMultiInputs = it },
                                    modifier = Modifier.testTag("convert_combine_switch")
                                )
                            }
                        }
                    }
                }

                if (desktopOnlyItem != null) {
                    item {
                        val fmt = desktopOnlyItem.effectiveFormat!!
                        FiloStatusBanner(
                            title = "محدودیت نسخه موبایل",
                            message = fmt.noteFa.ifBlank {
                                "فرمت ${fmt.id} نیازمند ابزارهای دسکتاپ است و به‌صورت آفلاین در اندروید تبدیل نمی‌شود."
                            },
                            tone = FiloStatusTone.FAILED,
                            modifier = Modifier
                                .widthIn(max = maxContentWidth)
                                .fillMaxWidth()
                        )
                    }
                }

                // 2. Step Two: Target Format Selection
                item {
                    FiloSurfaceCard(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth(),
                        contentPadding = 16.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StepHeaderBadge(stepNumber = "۲", title = "انتخاب فرمت خروجی")
                            if (primarySourceFormat != null && targetFormat != null) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BidiFormatChip(label = primarySourceFormat.id)
                                    Icon(
                                        imageVector = Icons.Outlined.SwapHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    BidiFormatChip(label = targetFormat.id)
                                }
                            }
                        }

                        if (compatibleTargets.isEmpty()) {
                            FiloStatusBanner(
                                tone = FiloStatusTone.INFO,
                                message = when {
                                    selectedItems.isEmpty() ->
                                        "ابتدا یک یا چند فایل انتخاب کنید تا فرمت‌های مقصد سازگار و قابل اجرا نمایش داده شوند."
                                    hasUnidentifiedItem ->
                                        "فرمت یکی از فایل‌ها به‌صورت خودکار تشخیص داده نشد؛ از دکمه «فرمت» کنار فایل برای تعیین دستی استفاده کنید."
                                    else ->
                                        "فرمت مقصد مشترکی برای این ترکیب فایل‌ها یافت نشد. می‌توانید گزینه «ترکیب در یک خروجی واحد» را فعال کنید."
                                }
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                compatibleTargets.forEach { target ->
                                    FilterChip(
                                        selected = targetFormat?.id == target.id,
                                        onClick = { selectedTargetId = target.id },
                                        label = { Text("${target.id} • ${target.displayNameFa}") },
                                        modifier = Modifier.testTag("target_format_chip_${target.id}")
                                    )
                                }
                            }

                            if (activeRoutePlan is RoutePlanResult.Supported && activeRoutePlan.isMultiStep) {
                                val pathText = activeRoutePlan.steps.joinToString(" ← ") {
                                    "${it.sourceFormatId} به ${it.targetFormatId}"
                                }
                                FiloStatusBanner(
                                    title = "مسیر تبدیل چندمرحله‌ای آفلاین",
                                    message = pathText,
                                    tone = FiloStatusTone.INFO
                                )
                            }
                        }
                    }
                }

                // 3. Step Three: Contextual Tool Options Panel
                if (targetFormat != null) {
                    item {
                        ConversionOptionsPanel(
                            sourceFormat = primarySourceFormat,
                            targetFormat = targetFormat,
                            options = options,
                            onOptionsChange = { options = it },
                            defaultExpanded = preselectedPreset != null,
                            modifier = Modifier
                                .widthIn(max = maxContentWidth)
                                .fillMaxWidth()
                        )
                    }
                }

                // 4. Step Four: Approximate Size Estimate & Actions
                item {
                    Column(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val canConvert = selectedItems.isNotEmpty() &&
                            targetFormat != null &&
                            desktopOnlyItem == null &&
                            !isStarting &&
                            (!hasUnidentifiedItem || combineMultiInputs)

                        if (selectedItems.isNotEmpty() && targetFormat != null && desktopOnlyItem == null) {
                            val sizeEstimate = remember(selectedItems, targetFormat, options, combineMultiInputs) {
                                OutputSizeEstimator.estimate(
                                    inputs = selectedItems.map { it.effectiveFormat to it.sizeBytes },
                                    targetFormat = targetFormat,
                                    options = options,
                                    combineIntoSingle = combineMultiInputs && selectedItems.size > 1
                                )
                            }
                            FiloGlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("convert_output_estimate_card"),
                                contentPadding = 14.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "برآورد حجم خروجی: ${
                                            PersianNumberFormatter.formatFileSize(sizeEstimate.minBytes)
                                        } تا ${
                                            PersianNumberFormatter.formatFileSize(sizeEstimate.maxBytes)
                                        }",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    FiloStatusPill(
                                        label = "تخمین تقریبی",
                                        tone = FiloStatusTone.INFO
                                    )
                                }
                                Text(
                                    text = "${sizeEstimate.noteFa} (اندازه واقعی پس از پردازش نهایی مشخص می‌شود.)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val countFa = PersianNumberFormatter.formatInteger(selectedItems.size.toLong())
                        FiloPrimaryButton(
                            text = if (selectedItems.isEmpty()) "ابتدا فایل انتخاب کنید"
                            else "شروع تبدیل آفلاین ($countFa فایل)",
                            icon = Icons.Outlined.PlayArrow,
                            enabled = canConvert,
                            isLoading = isStarting,
                            onClick = {
                                val chosenTarget = targetFormat ?: return@FiloPrimaryButton
                                scope.launch {
                                    isStarting = true
                                    try {
                                        val overrideFormat = if (selectedItems.size == 1) {
                                            selectedItems.first().effectiveFormat
                                        } else {
                                            null
                                        }
                                        val effectiveOptions = if (combineMultiInputs && selectedItems.size > 1) {
                                            when {
                                                chosenTarget.id == "PDF" -> options.copy(pdfOperation = PdfOperation.MERGE)
                                                chosenTarget.category == FormatCategory.ARCHIVE || chosenTarget.id == "JAR" ->
                                                    options.copy(archiveOperation = ArchiveOperation.CREATE_ARCHIVE)
                                                else -> options
                                            }
                                        } else {
                                            options
                                        }
                                        val jobs = coordinator.enqueueAndStart(
                                            uris = selectedItems.map { it.uri },
                                            targetFormat = chosenTarget,
                                            options = effectiveOptions,
                                            overrideSourceFormat = overrideFormat,
                                            combineMultipleInputsIntoSingleJob = combineMultiInputs && selectedItems.size > 1
                                        )
                                        if (jobs.isNotEmpty()) {
                                            onConversionStarted()
                                        } else {
                                            snackbarHostState.showSnackbar("فایل معتبری برای تبدیل پیدا نشد.")
                                        }
                                    } finally {
                                        isStarting = false
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_conversion_button")
                        )

                        if (targetFormat != null) {
                            FiloOutlinedButton(
                                text = "ذخیره تنظیمات فعلی به‌عنوان پریست",
                                icon = Icons.Outlined.BookmarkAdd,
                                onClick = { showSavePresetDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_preset_from_convert_button")
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    val overrideIndex = showOverrideDialogForIndex
    if (overrideIndex != null && overrideIndex in selectedItems.indices) {
        var formatSearch by remember { mutableStateOf("") }
        val filteredOverrideFormats = remember(readableFormats, formatSearch) {
            if (formatSearch.isBlank()) readableFormats
            else {
                val q = formatSearch.trim().lowercase()
                readableFormats.filter {
                    it.id.lowercase().contains(q) ||
                        it.extension.lowercase().contains(q) ||
                        it.displayNameFa.contains(formatSearch.trim())
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showOverrideDialogForIndex = null },
            title = { Text("انتخاب دستی فرمت فایل ورودی") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FiloSearchField(
                        value = formatSearch,
                        onValueChange = { formatSearch = it },
                        placeholder = "جستجوی پسوند یا نام فرمت..."
                    )
                    LazyColumn(
                        modifier = Modifier.height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredOverrideFormats.size) { idx ->
                            val fmt = filteredOverrideFormats[idx]
                            TextButton(
                                onClick = {
                                    selectedItems = selectedItems.mapIndexed { i, item ->
                                        if (i == overrideIndex) item.copy(overrideFormatId = fmt.id) else item
                                    }
                                    showOverrideDialogForIndex = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(fmt.displayNameFa)
                                    BidiFormatChip(label = fmt.id)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOverrideDialogForIndex = null }) {
                    Text("بستن")
                }
            }
        )
    }

    if (showSavePresetDialog && targetFormat != null) {
        var presetName by remember { mutableStateOf("") }
        var presetDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("ذخیره پریست جدید") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text("نام پریست (الزامی)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = presetDesc,
                        onValueChange = { presetDesc = it },
                        label = { Text("توضیح کوتاه") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = presetName.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch {
                                onSavePreset(
                                    PresetDefinition(
                                        id = "user_${UUID.randomUUID()}",
                                        nameFa = trimmed,
                                        descriptionFa = presetDesc.trim().ifBlank {
                                            "تنظیمات سفارشی خروجی ${targetFormat.id}"
                                        },
                                        categoryName = targetFormat.category.name,
                                        inputFormatId = primarySourceFormat?.id,
                                        targetFormatId = targetFormat.id,
                                        optionsJson = options.toJsonString(),
                                        isBuiltIn = false,
                                        createdAtEpochMs = System.currentTimeMillis()
                                    )
                                )
                                showSavePresetDialog = false
                                snackbarHostState.showSnackbar("پریست «$trimmed» ذخیره شد.")
                            }
                        }
                    },
                    enabled = presetName.isNotBlank()
                ) {
                    Text("ذخیره")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text("انصراف")
                }
            }
        )
    }
}

@Composable
private fun StepHeaderBadge(
    stepNumber: String,
    title: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stepNumber,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConversionOptionsPanel(
    sourceFormat: FormatDescriptor?,
    targetFormat: FormatDescriptor,
    options: ConversionOptions,
    onOptionsChange: (ConversionOptions) -> Unit,
    defaultExpanded: Boolean,
    modifier: Modifier = Modifier
) {
    val isImageToPdf = sourceFormat?.category == FormatCategory.IMAGE && targetFormat.id == "PDF"
    val isPdfToPdf = sourceFormat?.id == "PDF" && targetFormat.id == "PDF"
    val showImageQualitySlider = targetFormat.category == FormatCategory.IMAGE ||
        targetFormat.category == FormatCategory.VECTOR ||
        isImageToPdf
    val showImageTransformOptions = targetFormat.category == FormatCategory.IMAGE ||
        targetFormat.category == FormatCategory.VECTOR ||
        (sourceFormat?.category == FormatCategory.IMAGE && targetFormat.id != "PDF")
    val showPdfOptions = targetFormat.id == "PDF" || sourceFormat?.id == "PDF"
    val showMediaOptions = targetFormat.category == FormatCategory.VIDEO ||
        targetFormat.category == FormatCategory.AUDIO ||
        sourceFormat?.category == FormatCategory.VIDEO
    val showArchiveOptions = targetFormat.category == FormatCategory.ARCHIVE ||
        sourceFormat?.category == FormatCategory.ARCHIVE ||
        targetFormat.id == "JAR"
    val showDataOptions = targetFormat.id in setOf("JSON", "GEOJSON", "CSV", "TSV") ||
        sourceFormat?.id in setOf("CSV", "TSV", "JSON")

    val hasAnyCustomOptions = showImageQualitySlider ||
        showImageTransformOptions ||
        showPdfOptions ||
        showMediaOptions ||
        showArchiveOptions ||
        showDataOptions

    var expanded by rememberSaveable(targetFormat.id) { mutableStateOf(defaultExpanded) }

    FiloSurfaceCard(
        modifier = modifier.testTag("convert_options_panel"),
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepHeaderBadge(stepNumber = "۳", title = "تنظیمات و بهینه‌سازی خروجی")
            if (hasAnyCustomOptions) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "بستن پیشرفته" else "تنظیمات بیشتر")
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Primary quick control always cleanly visible
        if (showImageQualitySlider) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "کیفیت فشرده‌سازی: ${PersianNumberFormatter.formatInteger(options.quality.toLong())}٪",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = options.quality.toFloat(),
                    onValueChange = { onOptionsChange(options.copy(quality = it.roundToInt().coerceIn(10, 100))) },
                    valueRange = 10f..100f
                )
            }
        }

        if (!hasAnyCustomOptions) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "موتور آفلاین تنظیمات استاندارد و بهینه را برای فرمت ${targetFormat.id} اعمال می‌کند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            if (!expanded) {
                Text(
                    text = "پیکربندی پیش‌فرض بهینه فعال است؛ برای تغییر ابعاد، چرخش، محدوده صفحات یا فشرده‌سازی روی «تنظیمات بیشتر» بزنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (showImageTransformOptions) {
                        Text("تغییر اندازه (حداکثر عرض):", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(null to "اصلی", 800 to "۸۰۰px", 1080 to "۱۰۸۰px", 1920 to "۱۹۲۰px").forEach { (w, label) ->
                                FilterChip(
                                    selected = options.maxWidthPx == w,
                                    onClick = { onOptionsChange(options.copy(maxWidthPx = w, maxHeightPx = w)) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Text("نسبت برش خودکار:", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "اصلی" to Triple(0f, 1f, Pair(0f, 1f)),
                                "۱:۱ مربع" to Triple(0.1f, 0.9f, Pair(0.1f, 0.9f)),
                                "۱۶:۹ عریض" to Triple(0f, 1f, Pair(0.18f, 0.82f))
                            ).forEach { (label, coords) ->
                                val isSelected = kotlin.math.abs(options.cropLeftRatio - coords.first) < 0.01f &&
                                    kotlin.math.abs(options.cropTopRatio - coords.third.first) < 0.01f
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        onOptionsChange(
                                            options.copy(
                                                cropLeftRatio = coords.first,
                                                cropRightRatio = coords.second,
                                                cropTopRatio = coords.third.first,
                                                cropBottomRatio = coords.third.second
                                            )
                                        )
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Text("چرخش تصویر:", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0f to "۰°", 90f to "۹۰°", 180f to "۱۸۰°", 270f to "۲۷۰°").forEach { (deg, label) ->
                                FilterChip(
                                    selected = kotlin.math.abs(options.rotationDegrees - deg) < 0.1f,
                                    onClick = { onOptionsChange(options.copy(rotationDegrees = deg)) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        OptionSwitchRow(
                            title = "حذف پس‌زمینه ساده (شفاف‌سازی)",
                            checked = options.removeBackground,
                            onCheckedChange = { onOptionsChange(options.copy(removeBackground = it)) },
                            testTag = "option_remove_background_switch"
                        )
                        if (options.removeBackground) {
                            Text(
                                text = "آستانه حساسیت پس‌زمینه: ${PersianNumberFormatter.formatInteger(options.backgroundColorTolerance.toLong())}",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Slider(
                                value = options.backgroundColorTolerance.toFloat(),
                                onValueChange = { onOptionsChange(options.copy(backgroundColorTolerance = it.roundToInt())) },
                                valueRange = 15f..90f
                            )
                        }

                        OptionSwitchRow(
                            title = "سیاه‌وسفید (Grayscale)",
                            checked = options.grayscale,
                            onCheckedChange = { onOptionsChange(options.copy(grayscale = it)) }
                        )

                        OptionSwitchRow(
                            title = "حذف فراداده‌های EXIF (حفظ حریم خصوصی)",
                            checked = options.stripExifMetadata,
                            onCheckedChange = { onOptionsChange(options.copy(stripExifMetadata = it)) }
                        )
                    }

                    if (showPdfOptions) {
                        if (sourceFormat?.id == "PDF") {
                            Text("عملیات تخصصی PDF:", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PdfOperation.entries.forEach { op ->
                                    FilterChip(
                                        selected = options.pdfOperation == op,
                                        onClick = { onOptionsChange(options.copy(pdfOperation = op)) },
                                        label = { Text(op.labelFa) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = options.pageRangeSpec,
                                onValueChange = { onOptionsChange(options.copy(pageRangeSpec = it)) },
                                label = { Text("محدوده صفحات (اختیاری، مثلاً 1-3, 5)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (targetFormat.id == "PDF" && sourceFormat?.id != "PDF") {
                            Text("اندازه صفحه PDF:", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PdfPageSize.entries.forEach { pageSize ->
                                    FilterChip(
                                        selected = options.pdfPageSize == pageSize,
                                        onClick = { onOptionsChange(options.copy(pdfPageSize = pageSize)) },
                                        label = { Text(pageSize.labelFa) }
                                    )
                                }
                            }
                        }

                        if (isPdfToPdf) {
                            OptionSwitchRow(
                                title = "فشرده‌سازی تصاویر داخل PDF",
                                checked = options.compressPdfImages,
                                onCheckedChange = { onOptionsChange(options.copy(compressPdfImages = it)) }
                            )
                        }
                    }

                    if (showMediaOptions) {
                        if (targetFormat.category == FormatCategory.VIDEO) {
                            Text("کیفیت و وضوح ویدیو:", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(null to "اصلی", 480 to "۴۸۰p", 720 to "۷۲۰p", 1080 to "۱۰۸۰p").forEach { (h, label) ->
                                    FilterChip(
                                        selected = options.targetVideoHeightPx == h,
                                        onClick = { onOptionsChange(options.copy(targetVideoHeightPx = h)) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            OptionSwitchRow(
                                title = "حفظ صدای ویدیو",
                                checked = options.preserveAudio,
                                onCheckedChange = { onOptionsChange(options.copy(preserveAudio = it)) }
                            )
                        }

                        if (sourceFormat?.category == FormatCategory.VIDEO &&
                            targetFormat.category == FormatCategory.IMAGE
                        ) {
                            Text("زمان استخراج فریم تصویر:", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(500L to "۰٫۵ ثانیه", 1000L to "۱ ثانیه", 3000L to "۳ ثانیه", 5000L to "۵ ثانیه").forEach { (ms, label) ->
                                    FilterChip(
                                        selected = options.frameTimestampMs == ms,
                                        onClick = { onOptionsChange(options.copy(frameTimestampMs = ms)) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }

                    if (showArchiveOptions) {
                        Text("عملیات بایگانی:", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ArchiveOperation.entries.forEach { op ->
                                FilterChip(
                                    selected = options.archiveOperation == op,
                                    onClick = { onOptionsChange(options.copy(archiveOperation = op)) },
                                    label = { Text(op.labelFa) }
                                )
                            }
                        }
                        Text(
                            text = "سطح فشرده‌سازی ZIP: ${PersianNumberFormatter.formatInteger(options.compressionLevel.toLong())}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = options.compressionLevel.toFloat(),
                            onValueChange = { onOptionsChange(options.copy(compressionLevel = it.roundToInt().coerceIn(1, 9))) },
                            valueRange = 1f..9f,
                            steps = 7
                        )
                    }

                    if (showDataOptions) {
                        OptionSwitchRow(
                            title = "قالب‌بندی خوانا و مرتب (Pretty JSON)",
                            checked = options.prettyJson,
                            onCheckedChange = { onOptionsChange(options.copy(prettyJson = it)) }
                        )
                        Text("جداکننده CSV/TSV:", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("," to "کاما (,)", ";" to "نقطه‌ویرگول (;)", "\t" to "Tab").forEach { (delim, label) ->
                                FilterChip(
                                    selected = options.csvDelimiter == delim,
                                    onClick = { onOptionsChange(options.copy(csvDelimiter = delim)) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}
