package com.filee.pro.feature.filepicker

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.filee.pro.core.common.text.PersianNumberFormatter
import com.filee.pro.core.domain.conversion.RecentFileEntry
import com.filee.pro.core.formats.ConversionRoutePlanner
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import com.filee.pro.core.formats.FormatRegistry
import com.filee.pro.core.formats.SupportLevel
import com.filee.pro.core.storage.SafFileManager
import com.filee.pro.core.ui.components.BidiFormatChip
import com.filee.pro.core.ui.components.BidiLtrText
import com.filee.pro.core.ui.components.FiloEmptyState
import com.filee.pro.core.ui.components.FiloGlassCard
import com.filee.pro.core.ui.components.FiloPrimaryButton
import com.filee.pro.core.ui.components.FiloSearchField
import com.filee.pro.core.ui.components.FiloSectionHeader
import com.filee.pro.core.ui.components.FiloStatusBanner
import com.filee.pro.core.ui.components.FiloStatusPill
import com.filee.pro.core.ui.components.FiloStatusTone
import com.filee.pro.core.ui.components.FiloSurfaceCard
import com.filee.pro.core.ui.components.FiloTopAppBar
import kotlinx.coroutines.launch

private enum class FormatSortMode(val labelFa: String) {
    DEFAULT("ترتیب دسته"),
    OFFLINE_FIRST("آفلاین‌ها ابتدا"),
    ALPHABETICAL("حروف الفبا")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormatExplorerScreen(
    onBack: (() -> Unit)? = null,
    onConvertCategory: (FormatCategory) -> Unit = {},
    initialCategory: FormatCategory? = null,
    modifier: Modifier = Modifier,
    safFileManager: SafFileManager? = null,
    recentFiles: List<RecentFileEntry> = emptyList(),
    onPickFilesForConvert: (List<Uri>) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategoryName by rememberSaveable { mutableStateOf(initialCategory?.name) }
    var onlyOffline by rememberSaveable { mutableStateOf(false) }
    var sortModeName by rememberSaveable { mutableStateOf(FormatSortMode.DEFAULT.name) }
    var expandedFormatId by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerFeedbackFa by remember { mutableStateOf<String?>(null) }

    val selectedCategory = remember(selectedCategoryName) {
        selectedCategoryName?.let { name -> FormatCategory.entries.firstOrNull { it.name == name } }
    }
    val sortMode = remember(sortModeName) {
        FormatSortMode.entries.firstOrNull { it.name == sortModeName } ?: FormatSortMode.DEFAULT
    }

    val safPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val validUris = mutableListOf<Uri>()
            val desktopOnlyNames = mutableListOf<String>()
            var unreadableCount = 0

            for (uri in uris) {
                safFileManager?.takePersistableReadPermissionIfPossible(uri)
                val meta = safFileManager?.inspectUri(uri)?.getOrNull()
                if (safFileManager != null && meta == null) {
                    unreadableCount++
                    continue
                }
                if (meta?.detectedFormat?.supportLevel == SupportLevel.DESKTOP_ONLY) {
                    desktopOnlyNames.add(meta.displayName)
                }
                validUris.add(uri)
            }

            when {
                validUris.isEmpty() && unreadableCount > 0 -> {
                    pickerFeedbackFa = "امکان خواندن فایل‌های انتخاب‌شده وجود ندارد یا مجوز دسترسی منقضی شده است."
                }
                desktopOnlyNames.isNotEmpty() -> {
                    pickerFeedbackFa = "فایل «${desktopOnlyNames.first()}» فرمت دسکتاپی است و امکان تبدیل آفلاین در موبایل ندارد."
                }
                validUris.isNotEmpty() -> {
                    pickerFeedbackFa = null
                    onPickFilesForConvert(validUris)
                }
            }
        }
    }

    val filteredFormats = remember(searchQuery, selectedCategory, onlyOffline, sortMode) {
        val base = if (searchQuery.isBlank()) FormatRegistry.allFormats else FormatRegistry.search(searchQuery)
        val byCat = if (selectedCategory == null) base else base.filter { it.category == selectedCategory }
        val bySupport = if (!onlyOffline) byCat else byCat.filter { it.supportLevel != SupportLevel.DESKTOP_ONLY }
        when (sortMode) {
            FormatSortMode.DEFAULT -> bySupport
            FormatSortMode.OFFLINE_FIRST -> bySupport.sortedBy { it.supportLevel.ordinal }
            FormatSortMode.ALPHABETICAL -> bySupport.sortedBy { it.extension.lowercase() }
        }
    }

    val offlineCount = remember { FormatRegistry.allFormats.count { it.supportLevel != SupportLevel.DESKTOP_ONLY } }
    val desktopOnlyCount = remember { FormatRegistry.allFormats.count { it.supportLevel == SupportLevel.DESKTOP_ONLY } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            FiloTopAppBar(
                title = "انتخاب فایل و ماتریس فرمت‌ها",
                subtitle = "${PersianNumberFormatter.formatInteger(FormatCategory.entries.size.toLong())} دسته‌بندی • ${PersianNumberFormatter.formatInteger(offlineCount.toLong())} فرمت آفلاین",
                onBack = onBack,
                backButtonTestTag = "formats_back_button"
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("formats_explorer_screen")
        ) {
            val maxContentWidth = if (maxWidth >= 600.dp) 800.dp else 720.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = maxContentWidth)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (safFileManager != null) {
                        FiloGlassCard(contentPadding = 14.dp) {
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
                                        text = "انتخاب مستقیم از حافظه (SAF)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "انتخاب امن بدون نیاز به دسترسی همه‌جانبه حافظه",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                FiloPrimaryButton(
                                    text = "انتخاب فایل",
                                    icon = Icons.Outlined.FileOpen,
                                    onClick = { safPickerLauncher.launch(arrayOf("*/*")) },
                                    modifier = Modifier.testTag("formats_pick_file_button")
                                )
                            }

                            if (recentFiles.isNotEmpty()) {
                                FiloSectionHeader(title = "فایل‌های اخیر در دسترس")
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(recentFiles.take(8), key = { it.uriString }) { recent ->
                                        AssistChip(
                                            onClick = {
                                                scope.launch {
                                                    val uri = Uri.parse(recent.uriString)
                                                    val meta = safFileManager.inspectUri(uri).getOrNull()
                                                    if (meta == null) {
                                                        pickerFeedbackFa = "دسترسی به «${recent.displayName}» منقضی شده است؛ لطفاً از دکمه «انتخاب فایل» دوباره برگزینید."
                                                    } else {
                                                        pickerFeedbackFa = null
                                                        onPickFilesForConvert(listOf(uri))
                                                    }
                                                }
                                            },
                                            leadingIcon = {
                                                BidiFormatChip(label = recent.formatId)
                                            },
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

                            if (pickerFeedbackFa != null) {
                                FiloStatusBanner(
                                    message = pickerFeedbackFa!!,
                                    tone = FiloStatusTone.WARNING
                                )
                            }
                        }
                    } else {
                        FiloGlassCard(contentPadding = 14.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${PersianNumberFormatter.formatInteger(FormatCategory.entries.size.toLong())} دسته • ${PersianNumberFormatter.formatInteger(offlineCount.toLong())} فرمت آفلاین",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${PersianNumberFormatter.formatInteger(desktopOnlyCount.toLong())} فرمت نیازمند دسکتاپ با شفافیت کامل مشخص شده‌اند",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    FiloSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "جستجوی فرمت (مثلاً PDF، JPG، DXF، EPUB...)",
                        inputTestTag = "formats_search_input"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = onlyOffline,
                            onClick = { onlyOffline = !onlyOffline },
                            leadingIcon = {
                                Icon(Icons.Outlined.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("فقط قابل‌اجرا روی موبایل") }
                        )
                        FormatSortMode.entries.forEach { mode ->
                            FilterChip(
                                selected = sortMode == mode,
                                onClick = { sortModeName = mode.name },
                                label = { Text(mode.labelFa) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategoryName = null },
                            label = { Text("همه (${PersianNumberFormatter.formatInteger(FormatRegistry.allFormats.size.toLong())})") },
                            modifier = Modifier.testTag("category_chip_all")
                        )
                        FormatCategory.entries.forEach { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = {
                                    selectedCategoryName = if (selectedCategory == category) null else category.name
                                },
                                label = { Text(category.titleFa) },
                                modifier = Modifier.testTag("category_chip_${category.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredFormats.isEmpty()) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        FiloEmptyState(
                            icon = Icons.Outlined.SearchOff,
                            title = "فرمتی با این مشخصات یافت نشد",
                            subtitle = "عبارت جستجو یا فیلتر دسته‌بندی را تغییر دهید.",
                            actionLabel = "نمایش همه فرمت‌ها",
                            actionIcon = Icons.Outlined.FolderOpen,
                            onAction = {
                                searchQuery = ""
                                selectedCategoryName = null
                                onlyOffline = false
                            },
                            modifier = Modifier
                                .widthIn(max = maxContentWidth)
                                .fillMaxWidth()
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("formats_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        items(filteredFormats, key = { it.id }) { format ->
                            val isExpanded = expandedFormatId == format.id
                            FormatMatrixCard(
                                format = format,
                                isExpanded = isExpanded,
                                onToggleExpand = {
                                    expandedFormatId = if (isExpanded) null else format.id
                                },
                                onStartConvert = { onConvertCategory(format.category) },
                                modifier = Modifier
                                    .widthIn(max = maxContentWidth)
                                    .fillMaxWidth()
                            )
                        }
                        item { Spacer(modifier = Modifier.height(72.dp)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormatMatrixCard(
    format: FormatDescriptor,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onStartConvert: () -> Unit,
    modifier: Modifier = Modifier
) {
    val compatibleTargets = remember(format.id) {
        ConversionRoutePlanner.compatibleTargetsFor(format)
    }
    val (statusTone, statusIcon) = when (format.supportLevel) {
        SupportLevel.FULL_OFFLINE -> FiloStatusTone.COMPLETED to Icons.Outlined.CheckCircle
        SupportLevel.READ_ONLY -> FiloStatusTone.INFO to Icons.Outlined.Visibility
        SupportLevel.HARDWARE_DEPENDENT -> FiloStatusTone.WARNING to Icons.Outlined.Memory
        SupportLevel.DESKTOP_ONLY -> FiloStatusTone.FAILED to Icons.Outlined.DesktopWindows
    }

    FiloSurfaceCard(
        onClick = onToggleExpand,
        modifier = modifier.testTag("format_card_${format.id}"),
        borderColor = if (isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                BidiFormatChip(label = format.extension.uppercase())
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = format.displayNameFa,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = format.category.titleFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FiloStatusPill(
                    label = format.supportLevel.labelFa,
                    tone = statusTone,
                    iconOverride = statusIcon
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (format.noteFa.isNotBlank()) {
            Text(
                text = format.noteFa,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (compatibleTargets.isEmpty()) {
                    FiloStatusBanner(
                        message = "تبدیل آفلاین برای این فرمت روی موبایل فعال نیست و نیازمند نسخه دسکتاپ است.",
                        tone = FiloStatusTone.FAILED
                    )
                } else {
                    Text(
                        text = "خروجی‌های مجاز (${PersianNumberFormatter.formatInteger(compatibleTargets.size.toLong())} فرمت):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        compatibleTargets.forEach { target ->
                            AssistChip(
                                onClick = onStartConvert,
                                label = { Text(target.extension.uppercase()) }
                            )
                        }
                    }
                    FiloPrimaryButton(
                        text = "انتخاب فایل و تبدیل در این دسته",
                        icon = Icons.Outlined.FileOpen,
                        onClick = onStartConvert,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
