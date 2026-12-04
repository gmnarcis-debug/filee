package com.filee.pro.feature.presets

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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import com.filee.pro.core.common.text.PersianNumberFormatter
import com.filee.pro.core.domain.conversion.PresetDefinition
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatRegistry
import com.filee.pro.core.ui.components.BidiFormatChip
import com.filee.pro.core.ui.components.FiloEmptyState
import com.filee.pro.core.ui.components.FiloOutlinedButton
import com.filee.pro.core.ui.components.FiloPrimaryButton
import com.filee.pro.core.ui.components.FiloStatusBanner
import com.filee.pro.core.ui.components.FiloStatusPill
import com.filee.pro.core.ui.components.FiloStatusTone
import com.filee.pro.core.ui.components.FiloSurfaceCard
import com.filee.pro.core.ui.components.FiloTopAppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.util.UUID

@Composable
fun PresetsScreen(
    presets: List<PresetDefinition>,
    onApplyPreset: (PresetDefinition) -> Unit,
    onSavePreset: suspend (PresetDefinition) -> Unit,
    onDeletePreset: suspend (String) -> Unit,
    onExportPresetsJson: suspend () -> String,
    onImportPresetsJson: suspend (String) -> Result<Int>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }

    val filteredPresets = remember(presets, selectedCategoryName) {
        if (selectedCategoryName == null) presets else presets.filter { it.categoryName == selectedCategoryName }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val msg = runCatching {
                    val json = onExportPresetsJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(json.toByteArray(StandardCharsets.UTF_8))
                        } ?: error("خطا در باز کردن مسیر ذخیره‌سازی")
                    }
                    "پریست‌ها با موفقیت به فایل JSON صادر شدند."
                }.getOrElse { it.message ?: "خطا در خروجی گرفتن از پریست‌ها" }
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val msg = runCatching {
                    val raw = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(StandardCharsets.UTF_8)?.readText()
                            ?: error("فایل قابل خواندن نبود")
                    }
                    val count = onImportPresetsJson(raw).getOrThrow()
                    "${PersianNumberFormatter.formatInteger(count.toLong())} پریست معتبر وارد شد."
                }.getOrElse { it.message ?: "ساختار فایل پریست نامعتبر است." }
                snackbarHostState.showSnackbar(msg)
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
                title = "پریست‌های تبدیل",
                subtitle = "پروفیل‌های آماده و تنظیمات دلخواه",
                actions = {
                    IconButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                        modifier = Modifier.testTag("presets_import_button")
                    ) {
                        Icon(Icons.Outlined.FileUpload, contentDescription = "ورود JSON")
                    }
                    IconButton(
                        onClick = { exportLauncher.launch("filo_pro_presets.json") },
                        modifier = Modifier.testTag("presets_export_button")
                    ) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = "خروج JSON")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("presets_create_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "ساخت پریست جدید")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("presets_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategoryName == null,
                    onClick = { selectedCategoryName = null },
                    label = { Text("همه (${PersianNumberFormatter.formatInteger(presets.size.toLong())})") }
                )
                listOf(
                    FormatCategory.IMAGE,
                    FormatCategory.DOCUMENT,
                    FormatCategory.VIDEO,
                    FormatCategory.AUDIO,
                    FormatCategory.ARCHIVE,
                    FormatCategory.DATA,
                    FormatCategory.EBOOK
                ).forEach { cat ->
                    FilterChip(
                        selected = selectedCategoryName == cat.name,
                        onClick = {
                            selectedCategoryName = if (selectedCategoryName == cat.name) null else cat.name
                        },
                        label = { Text(cat.titleFa) }
                    )
                }
            }

            if (filteredPresets.isEmpty()) {
                FiloEmptyState(
                    icon = Icons.Outlined.Tune,
                    title = "پریستی در این دسته ثبت نشده است",
                    subtitle = "با دکمه + می‌توانید تنظیمات دلخواه خود را برای تبدیل‌های پرتکرار ذخیره کنید.",
                    actionLabel = "ساخت پریست جدید",
                    actionIcon = Icons.Outlined.Add,
                    onAction = { showCreateDialog = true },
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
                        .testTag("presets_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredPresets, key = { it.id }) { preset ->
                        PresetCard(
                            preset = preset,
                            onApply = { onApplyPreset(preset) },
                            onDelete = {
                                scope.launch {
                                    onDeletePreset(preset.id)
                                    snackbarHostState.showSnackbar("پریست حذف شد.")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePresetDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { newPreset ->
                scope.launch {
                    onSavePreset(newPreset)
                    showCreateDialog = false
                    snackbarHostState.showSnackbar("پریست «${newPreset.nameFa}» ذخیره شد.")
                }
            }
        )
    }
}

@Composable
private fun PresetCard(
    preset: PresetDefinition,
    onApply: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val categoryTitle = remember(preset.categoryName) {
        FormatCategory.entries.firstOrNull { it.name == preset.categoryName }?.titleFa ?: preset.categoryName
    }
    FiloSurfaceCard(
        modifier = modifier.testTag("preset_card_${preset.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = preset.nameFa,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = categoryTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FiloStatusPill(
                        label = if (preset.isBuiltIn) "پیش‌فرض سیستم" else "سفارشی",
                        tone = if (preset.isBuiltIn) FiloStatusTone.INFO else FiloStatusTone.COMPLETED
                    )
                }
            }
            Spacer(modifier = Modifier.size(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!preset.inputFormatId.isNullOrBlank()) {
                    BidiFormatChip(label = preset.inputFormatId!!)
                    Text("←", style = MaterialTheme.typography.labelMedium)
                }
                BidiFormatChip(label = preset.targetFormatId)
            }
        }

        Text(
            text = preset.descriptionFa,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FiloPrimaryButton(
                text = "اجرا و انتخاب فایل",
                icon = Icons.Outlined.PlayArrow,
                onClick = onApply,
                modifier = Modifier
                    .weight(1f)
                    .testTag("apply_preset_${preset.id}")
            )
            if (!preset.isBuiltIn) {
                FiloOutlinedButton(
                    text = "حذف",
                    icon = Icons.Outlined.DeleteOutline,
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_preset_${preset.id}")
                )
            }
        }
    }
}

@Composable
private fun CreatePresetDialog(
    onDismiss: () -> Unit,
    onConfirm: (PresetDefinition) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var targetId by rememberSaveable { mutableStateOf("WEBP") }
    var quality by rememberSaveable { mutableIntStateOf(82) }
    var stripExif by rememberSaveable { mutableStateOf(true) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    val quickTargets = listOf("JPG", "PNG", "WEBP", "PDF", "MP4", "MP3", "M4A", "ZIP", "JSON")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "ساخت پریست جدید",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("نام پریست (مثلاً فشرده‌سازی وب)") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preset_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("توضیحات اختیاری") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "فرمت هدف:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickTargets.forEach { id ->
                        FilterChip(
                            selected = targetId == id,
                            onClick = { targetId = id },
                            label = { Text(id) }
                        )
                    }
                }
                Text(
                    text = "کیفیت خروجی: ${PersianNumberFormatter.formatInteger(quality.toLong())}٪",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                Slider(
                    value = quality.toFloat(),
                    onValueChange = { quality = it.toInt() },
                    valueRange = 20f..100f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("حذف متادیتای EXIF", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = stripExif, onCheckedChange = { stripExif = it })
                }
                if (errorText != null) {
                    FiloStatusBanner(
                        message = errorText!!,
                        tone = FiloStatusTone.FAILED
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorText = "نام پریست نمی‌تواند خالی باشد."
                        return@Button
                    }
                    val targetFmt = FormatRegistry.findById(targetId)
                    if (targetFmt == null || !targetFmt.canWrite) {
                        errorText = "فرمت هدف انتخاب‌شده معتبر نیست."
                        return@Button
                    }
                    val opts = ConversionOptions(
                        quality = quality,
                        stripExifMetadata = stripExif
                    )
                    onConfirm(
                        PresetDefinition(
                            id = "user_${UUID.randomUUID()}",
                            nameFa = trimmed,
                            descriptionFa = description.trim().ifBlank { "تبدیل سریع به ${targetFmt.id}" },
                            categoryName = targetFmt.category.name,
                            targetFormatId = targetFmt.id,
                            optionsJson = opts.toJsonString(),
                            isBuiltIn = false,
                            createdAtEpochMs = System.currentTimeMillis()
                        )
                    )
                },
                modifier = Modifier.testTag("preset_save_confirm_button")
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
