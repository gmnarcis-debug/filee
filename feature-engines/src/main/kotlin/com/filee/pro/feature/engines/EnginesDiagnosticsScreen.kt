package com.filee.pro.feature.engines

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.filee.pro.core.common.text.PersianNumberFormatter
import com.filee.pro.core.engineapi.EngineDescriptor
import com.filee.pro.core.engineapi.EngineRuntimeStatus
import com.filee.pro.core.formats.FormatRegistry
import com.filee.pro.core.formats.SupportLevel
import com.filee.pro.core.ui.components.BidiFormatChip
import com.filee.pro.core.ui.components.FiloGlassCard
import com.filee.pro.core.ui.components.FiloOutlinedButton
import com.filee.pro.core.ui.components.FiloStatusBanner
import com.filee.pro.core.ui.components.FiloStatusPill
import com.filee.pro.core.ui.components.FiloStatusTone
import com.filee.pro.core.ui.components.FiloSurfaceCard
import com.filee.pro.core.ui.components.FiloTopAppBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnginesDiagnosticsScreen(
    engines: List<EngineDescriptor>,
    hardwareCodecs: List<String> = emptyList(),
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showCodecs by rememberSaveable { mutableStateOf(false) }
    val desktopOnlyFormats = remember {
        FormatRegistry.allFormats.filter { it.supportLevel == SupportLevel.DESKTOP_ONLY }
    }
    val readyCount = remember(engines) {
        engines.count { it.status == EngineRuntimeStatus.READY }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            FiloTopAppBar(
                title = "موتورهای پردازش و کدک‌ها",
                subtitle = "وضعیت موتورهای آفلاین و محدودیت‌های فنی",
                onBack = onBack,
                backButtonTestTag = "engines_back_button"
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("engines_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                FiloGlassCard(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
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
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "${PersianNumberFormatter.formatInteger(engines.size.toLong())} موتور محلی و آفلاین",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FiloStatusPill(
                            label = "${PersianNumberFormatter.formatInteger(readyCount.toLong())} آماده",
                            tone = FiloStatusTone.COMPLETED
                        )
                    }
                    Text(
                        text = "تمامی موتورها بدون نیاز به اینترنت و بدون ارسال فایل به سرور، مستقیماً روی پردازنده دستگاه اجرا می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(engines, key = { it.id }) { engine ->
                EngineCard(
                    engine = engine,
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                )
            }

            item {
                FiloSurfaceCard(
                    onClick = { showCodecs = !showCodecs },
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .testTag("hardware_codecs_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "کدک‌های سخت‌افزاری MediaCodec (${PersianNumberFormatter.formatInteger(hardwareCodecs.size.toLong())})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FiloOutlinedButton(
                            text = if (showCodecs) "بستن" else "مشاهده",
                            icon = if (showCodecs) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            onClick = { showCodecs = !showCodecs },
                            modifier = Modifier.testTag("hardware_codecs_toggle_button")
                        )
                    }

                    AnimatedVisibility(visible = showCodecs) {
                        if (hardwareCodecs.isEmpty()) {
                            Text(
                                text = "کدک سخت‌افزاری فعالی گزارش نشد یا روی شبیه‌ساز اجرا شده است.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                hardwareCodecs.forEach { mime ->
                                    BidiFormatChip(label = mime)
                                }
                            }
                        }
                    }
                }
            }

            item {
                FiloSurfaceCard(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .testTag("desktop_limitations_card"),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DesktopWindows,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "فرمت‌های نیازمند نسخه دسکتاپ",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FiloStatusPill(
                            label = "عدم پشتیبانی موبایل",
                            tone = FiloStatusTone.WARNING
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    desktopOnlyFormats.forEach { fmt ->
                        Text(
                            text = "• ${fmt.extension.uppercase()}: ${fmt.noteFa}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EngineCard(
    engine: EngineDescriptor,
    modifier: Modifier = Modifier
) {
    val isReady = engine.status == EngineRuntimeStatus.READY
    FiloSurfaceCard(
        modifier = modifier.testTag("engine_card_${engine.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = engine.nameFa,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.size(8.dp))
            FiloStatusPill(
                label = engine.status.labelFa,
                tone = if (isReady) FiloStatusTone.COMPLETED else FiloStatusTone.WARNING
            )
        }

        Text(
            text = engine.descriptionFa,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BidiFormatChip(label = engine.licenseSpdx)
            BidiFormatChip(label = "v${engine.libraryVersion}")
            BidiFormatChip(
                label = "${engine.supportedInputFormats.size} In / ${engine.supportedOutputFormats.size} Out"
            )
        }

        if (engine.limitationsFa.isNotBlank()) {
            FiloStatusBanner(
                title = "محدودیت فنی",
                message = engine.limitationsFa,
                tone = FiloStatusTone.INFO
            )
        }
    }
}
