package com.filee.pro.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.filee.pro.core.common.calendar.JalaliCalendarService
import com.filee.pro.core.common.config.AppIdentityConfig
import com.filee.pro.core.common.text.PersianNumberFormatter
import com.filee.pro.core.domain.conversion.RecentFileEntry
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatRegistry
import com.filee.pro.core.ui.components.BidiFormatChip
import com.filee.pro.core.ui.components.BidiLtrText
import com.filee.pro.core.ui.components.FiloBrandMark
import com.filee.pro.core.ui.components.FiloEmptyState
import com.filee.pro.core.ui.components.FiloGlassCard
import com.filee.pro.core.ui.components.FiloOutlinedButton
import com.filee.pro.core.ui.components.FiloSectionHeader
import com.filee.pro.core.ui.components.FiloSurfaceCard
import com.filee.pro.core.ui.theme.FiloThemeTokens
import kotlinx.coroutines.delay

private data class HomeToolItem(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val accentTint: Color,
    val testTag: String,
    val category: FormatCategory
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    appVersionName: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    epochMillisProvider: () -> Long = { System.currentTimeMillis() },
    recentFiles: List<RecentFileEntry> = emptyList(),
    activeJobsCount: Int = 0,
    onOpenConvert: (FormatCategory?) -> Unit = {},
    onOpenFormats: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenPresets: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenEngines: () -> Unit = {},
    onSelectRecentFile: (RecentFileEntry) -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentEpochMillis by remember { mutableLongStateOf(epochMillisProvider()) }

    DisposableEffect(lifecycleOwner, epochMillisProvider) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentEpochMillis = epochMillisProvider()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(epochMillisProvider) {
        while (true) {
            delay(60_000L)
            currentEpochMillis = epochMillisProvider()
        }
    }

    val todayJalali = remember(currentEpochMillis) {
        JalaliCalendarService.formatDateFa(currentEpochMillis)
    }
    val persianVersion = remember(appVersionName) {
        PersianNumberFormatter.formatVersion(appVersionName)
    }

    val semantic = FiloThemeTokens.colors
    val toolCategories = listOf(
        HomeToolItem(
            icon = Icons.Outlined.Image,
            title = "تصویر",
            subtitle = "تبدیل فرمت، تغییر سایز و حذف پس‌زمینه",
            accentTint = MaterialTheme.colorScheme.primary,
            testTag = "home_tool_image",
            category = FormatCategory.IMAGE
        ),
        HomeToolItem(
            icon = Icons.Outlined.PictureAsPdf,
            title = "PDF و اسناد",
            subtitle = "ادغام، تفکیک، چرخش و استخراج متن",
            accentTint = MaterialTheme.colorScheme.error,
            testTag = "home_tool_pdf",
            category = FormatCategory.DOCUMENT
        ),
        HomeToolItem(
            icon = Icons.Outlined.Movie,
            title = "ویدیو و صدا",
            subtitle = "تبدیل Media3، استخراج صدا و فریم",
            accentTint = MaterialTheme.colorScheme.secondary,
            testTag = "home_tool_media",
            category = FormatCategory.VIDEO
        ),
        HomeToolItem(
            icon = Icons.Outlined.Description,
            title = "نشانه‌گذاری و متن",
            subtitle = "Markdown، HTML، RTF و TXT",
            accentTint = MaterialTheme.colorScheme.tertiary,
            testTag = "home_tool_documents",
            category = FormatCategory.MARKUP
        ),
        HomeToolItem(
            icon = Icons.Outlined.Archive,
            title = "آرشیو و فشرده‌سازی",
            subtitle = "ZIP، TAR، TGZ، ۷Z و بازکردن امن",
            accentTint = semantic.warning,
            testTag = "home_tool_archive",
            category = FormatCategory.ARCHIVE
        ),
        HomeToolItem(
            icon = Icons.Outlined.Code,
            title = "داده‌های ساختاریافته",
            subtitle = "JSON، YAML، XML، CSV و GeoJSON",
            accentTint = semantic.success,
            testTag = "home_tool_data",
            category = FormatCategory.DATA
        ),
        HomeToolItem(
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            title = "کتاب الکترونیک",
            subtitle = "تبدیل EPUB، FB2، CBZ به PDF و متن",
            accentTint = MaterialTheme.colorScheme.primary,
            testTag = "home_tool_ebook",
            category = FormatCategory.EBOOK
        ),
        HomeToolItem(
            icon = Icons.Outlined.ViewInAr,
            title = "CAD و سه‌بعدی",
            subtitle = "DXF، OBJ، STL، PLY و فونت‌ها",
            accentTint = MaterialTheme.colorScheme.secondary,
            testTag = "home_tool_cad3d",
            category = FormatCategory.CAD
        )
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FiloBrandMark(size = 36.dp)
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = AppIdentityConfig.APP_DISPLAY_NAME_FA,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                BidiFormatChip(
                                    label = stringResource(R.string.home_version_chip, persianVersion),
                                    accessibilityLabel = stringResource(
                                        R.string.home_version_accessibility,
                                        persianVersion
                                    )
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("top_bar_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.home_settings_cd)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 600.dp
            val maxContentWidth = if (isWide) 840.dp else 600.dp
            val toolColumns = if (isWide) 4 else 2

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("home_lazy_column"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    HomeHeroBanner(
                        todayJalali = todayJalali,
                        onPickAndConvert = { onOpenConvert(null) },
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                    )
                }

                item {
                    QuickAccessStrip(
                        activeJobsCount = activeJobsCount,
                        onOpenQueue = onOpenQueue,
                        onOpenPresets = onOpenPresets,
                        onOpenHistory = onOpenHistory,
                        onOpenEngines = onOpenEngines,
                        onOpenFormats = onOpenFormats,
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                    )
                }

                item {
                    Column(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                            .testTag("home_quick_tools_hub"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FiloSectionHeader(
                            title = "دسته‌بندی ابزارهای آفلاین",
                            subtitle = "تمام تبدیل‌ها با موتورهای بومی روی دستگاه انجام می‌شوند",
                            trailing = {
                                BidiFormatChip(
                                    label = "${PersianNumberFormatter.formatInteger(FormatRegistry.allFormats.size.toLong())} فرمت"
                                )
                            }
                        )

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            maxItemsInEachRow = toolColumns
                        ) {
                            toolCategories.forEach { item ->
                                HomeToolCategoryCard(
                                    item = item,
                                    onClick = { onOpenConvert(item.category) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(item.testTag)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FiloSurfaceCard(
                                onClick = { onOpenConvert(null) },
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                contentPadding = 14.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_tool_convert_all")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Transform,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            text = "تبدیل همه فایل‌ها",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "تشخیص هوشمند فرمت",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            FiloSurfaceCard(
                                onClick = onOpenFormats,
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentPadding = 14.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_tool_formats")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Apps,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Column {
                                        Text(
                                            text = "ماتریس ۱۸ دسته",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "مسیرها و انتخاب فایل",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    RecentFilesBlock(
                        recentFiles = recentFiles,
                        onSelectRecentFile = onSelectRecentFile,
                        onPickNewFile = { onOpenConvert(null) },
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                    )
                }

                item {
                    FiloGlassCard(
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.home_card_offline_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.home_card_offline_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.home_card_persian_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                item {
                    FiloOutlinedButton(
                        text = stringResource(R.string.home_open_settings_cta),
                        onClick = onOpenSettings,
                        icon = Icons.Outlined.Settings,
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                            .testTag("open_settings_button")
                    )
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun HomeHeroBanner(
    todayJalali: String,
    onPickAndConvert: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = FiloThemeTokens.colors
    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            tokens.heroGradientStart,
            tokens.heroGradientMiddle,
            tokens.heroGradientEnd
        )
    )

    Surface(
        modifier = modifier.testTag("home_hero_banner"),
        shape = RoundedCornerShape(26.dp),
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradientBrush)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.minDimension * 0.48f,
                    center = Offset(size.width * 0.12f, size.height * 0.14f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = size.minDimension * 0.36f,
                    center = Offset(size.width * 0.90f, size.height * 0.88f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                ) {
                    Text(
                        text = stringResource(R.string.home_today_jalali, todayJalali),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("home_jalali_date")
                    )
                }

                Text(
                    text = stringResource(R.string.home_hero_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.onHero
                )

                Text(
                    text = stringResource(R.string.home_hero_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onHeroMuted
                )

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = onPickAndConvert,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("home_hero_cta_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = tokens.heroGradientStart
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileOpen,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "انتخاب فایل و شروع تبدیل",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAccessStrip(
    activeJobsCount: Int,
    onOpenQueue: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenEngines: () -> Unit,
    onOpenFormats: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AssistChip(
            onClick = onOpenQueue,
            label = {
                val suffix = if (activeJobsCount > 0) {
                    " (${PersianNumberFormatter.formatInteger(activeJobsCount.toLong())})"
                } else ""
                Text("صف کارها$suffix")
            },
            leadingIcon = {
                Icon(Icons.Outlined.Queue, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = if (activeJobsCount > 0) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            modifier = Modifier.testTag("home_chip_queue")
        )
        AssistChip(
            onClick = onOpenPresets,
            label = { Text("پریست‌ها") },
            leadingIcon = {
                Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("home_chip_presets")
        )
        AssistChip(
            onClick = onOpenHistory,
            label = { Text("تاریخچه") },
            leadingIcon = {
                Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("home_chip_history")
        )
        AssistChip(
            onClick = onOpenEngines,
            label = { Text("موتورها") },
            leadingIcon = {
                Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("home_chip_engines")
        )
        AssistChip(
            onClick = onOpenFormats,
            label = { Text("فرمت‌ها") },
            leadingIcon = {
                Icon(Icons.Outlined.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("home_chip_formats")
        )
    }
}

@Composable
private fun HomeToolCategoryCard(
    item: HomeToolItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FiloSurfaceCard(
        onClick = onClick,
        modifier = modifier,
        contentPadding = 14.dp
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(item.accentTint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = item.accentTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RecentFilesBlock(
    recentFiles: List<RecentFileEntry>,
    onSelectRecentFile: (RecentFileEntry) -> Unit,
    onPickNewFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FiloSectionHeader(
            title = "فایل‌های اخیر",
            subtitle = if (recentFiles.isEmpty()) null else "دسترسی سریع به آخرین فایل‌های انتخاب‌شده"
        )

        if (recentFiles.isEmpty()) {
            FiloEmptyState(
                icon = Icons.Outlined.FolderOpen,
                title = "هنوز فایلی انتخاب نشده است",
                subtitle = "فایل‌های واقعی که از حافظه دستگاه انتخاب کنید برای دسترسی سریع در اینجا نمایش داده می‌شوند.",
                actionLabel = "انتخاب اولین فایل",
                actionIcon = Icons.Outlined.FileOpen,
                onAction = onPickNewFile
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                lazyRowItems(recentFiles, key = { it.uriString }) { entry ->
                    FiloSurfaceCard(
                        onClick = { onSelectRecentFile(entry) },
                        modifier = Modifier.widthIn(min = 160.dp, max = 210.dp),
                        contentPadding = 12.dp
                    ) {
                        BidiFormatChip(label = entry.formatId)
                        BidiLtrText(
                            text = entry.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = PersianNumberFormatter.formatFileSize(entry.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
