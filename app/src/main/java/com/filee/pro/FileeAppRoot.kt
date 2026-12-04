package com.filee.pro

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.filee.pro.core.common.text.PersianNumberFormatter
import com.filee.pro.core.domain.conversion.JobStatus
import com.filee.pro.core.domain.preferences.AppearancePreferences
import com.filee.pro.core.domain.preferences.AppearanceThemeMode
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.ui.components.FiloBrandMark
import com.filee.pro.core.ui.theme.FileeTheme
import com.filee.pro.core.ui.theme.ThemePreference
import com.filee.pro.core.ui.theme.resolveDarkTheme
import com.filee.pro.di.FileeServiceContainer
import com.filee.pro.feature.convert.ConvertScreen
import com.filee.pro.feature.engines.EnginesDiagnosticsScreen
import com.filee.pro.feature.filepicker.FormatExplorerScreen
import com.filee.pro.feature.history.HistoryScreen
import com.filee.pro.feature.home.HomeScreen
import com.filee.pro.feature.presets.PresetsScreen
import com.filee.pro.feature.queue.QueueScreen
import com.filee.pro.feature.settings.SettingsScreen
import com.filee.pro.navigation.ConvertRoute
import com.filee.pro.navigation.DoubleBackAction
import com.filee.pro.navigation.DoubleBackExitController
import com.filee.pro.navigation.EnginesRoute
import com.filee.pro.navigation.FormatsRoute
import com.filee.pro.navigation.HistoryRoute
import com.filee.pro.navigation.HomeRoute
import com.filee.pro.navigation.PresetsRoute
import com.filee.pro.navigation.QueueRoute
import com.filee.pro.navigation.SettingsRoute
import com.filee.pro.splash.AnimatedSplashOverlay
import com.filee.pro.splash.SplashDefaults
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TopTab(
    val labelFa: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("خانه", Icons.Filled.Home, Icons.Outlined.Home, "nav_tab_home"),
    CONVERT("تبدیل", Icons.Filled.Transform, Icons.Outlined.Transform, "nav_tab_convert"),
    QUEUE("صف", Icons.Filled.Queue, Icons.Outlined.Queue, "nav_tab_queue"),
    PRESETS("پریست‌ها", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "nav_tab_presets"),
    HISTORY("تاریخچه", Icons.Filled.History, Icons.Outlined.History, "nav_tab_history")
}

@Composable
fun FileeAppRoot(
    appVersionName: String,
    onExitApp: () -> Unit,
    modifier: Modifier = Modifier,
    appearancePreferences: AppearancePreferences = AppearancePreferences(),
    onThemeModeChange: ((AppearanceThemeMode) -> Unit)? = null,
    onDynamicColorChange: ((Boolean) -> Unit)? = null,
    onSystemBarDarkThemeChanged: (Boolean) -> Unit = {},
    splashDurationMs: Long = SplashDefaults.DURATION_MS,
    doubleBackWindowMs: Long = DoubleBackExitController.DEFAULT_WINDOW_MS,
    timeProviderMs: () -> Long = { System.nanoTime() / 1_000_000L },
    reduceMotionOverride: Boolean? = null,
    serviceContainer: FileeServiceContainer? = null
) {
    val context = LocalContext.current
    val container = remember(context, serviceContainer) {
        serviceContainer ?: FileeServiceContainer.getInstance(context.applicationContext)
    }

    LaunchedEffect(container) {
        container.presetRepository.seedBuiltInPresetsIfNeeded()
    }

    val jobs by container.queueRepository.jobs.collectAsStateWithLifecycle(initialValue = emptyList())
    val presets by container.presetRepository.presets.collectAsStateWithLifecycle(initialValue = emptyList())
    val history by container.historyRepository.history.collectAsStateWithLifecycle(initialValue = emptyList())
    val recentFiles by container.recentFilesRepository.recentFiles.collectAsStateWithLifecycle(initialValue = emptyList())

    val activeJobsCount = remember(jobs) {
        jobs.count { it.status == JobStatus.PENDING || it.status == JobStatus.RUNNING }
    }

    var pendingConvertUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    var fallbackPrefs by remember { mutableStateOf(appearancePreferences) }
    val activePrefs = if (onThemeModeChange != null) appearancePreferences else fallbackPrefs
    val themePreference = activePrefs.themeMode.toUiThemePreference()

    var showSplash by rememberSaveable { mutableStateOf(true) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isOnHome = currentDestination?.hasRoute<HomeRoute>() == true
    val activeTopTab = remember(currentDestination) { currentDestination.resolveTopTab() }
    val showPrimaryNavigation = !showSplash && activeTopTab != null

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val doubleBackController = remember(doubleBackWindowMs, timeProviderMs) {
        DoubleBackExitController(
            windowMs = doubleBackWindowMs,
            timeProviderMs = timeProviderMs
        )
    }
    var resetJob by remember { mutableStateOf<Job?>(null) }
    val exitMessage = stringResource(id = R.string.double_back_exit_message)

    LaunchedEffect(isOnHome) {
        if (!isOnHome) {
            resetJob?.cancel()
            doubleBackController.reset()
        }
    }

    val isDarkThemeActive = resolveDarkTheme(
        themePreference = themePreference,
        systemInDarkTheme = isSystemInDarkTheme()
    )
    val useDarkSystemBars = showSplash || isDarkThemeActive
    LaunchedEffect(useDarkSystemBars) {
        onSystemBarDarkThemeChanged(useDarkSystemBars)
    }

    fun navigateTopTab(tab: TopTab) {
        val route: Any = when (tab) {
            TopTab.HOME -> HomeRoute
            TopTab.CONVERT -> ConvertRoute()
            TopTab.QUEUE -> QueueRoute
            TopTab.PRESETS -> PresetsRoute
            TopTab.HISTORY -> HistoryRoute
        }
        navController.navigate(route) {
            popUpTo(HomeRoute) { saveState = true }
            launchSingleTop = true
            restoreState = tab != TopTab.CONVERT
        }
    }

    FileeTheme(
        themePreference = themePreference,
        dynamicColor = activePrefs.useDynamicColor
    ) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            val navHostContent: @Composable (Modifier) -> Unit = { hostModifier ->
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    modifier = hostModifier
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            appVersionName = appVersionName,
                            onOpenSettings = {
                                navController.navigate(SettingsRoute) {
                                    launchSingleTop = true
                                }
                            },
                            recentFiles = recentFiles,
                            activeJobsCount = activeJobsCount,
                            onOpenConvert = { category ->
                                navController.navigate(
                                    ConvertRoute(initialCategoryName = category?.name)
                                ) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenFormats = {
                                navController.navigate(FormatsRoute) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenQueue = { navigateTopTab(TopTab.QUEUE) },
                            onOpenPresets = { navigateTopTab(TopTab.PRESETS) },
                            onOpenHistory = { navigateTopTab(TopTab.HISTORY) },
                            onOpenEngines = {
                                navController.navigate(EnginesRoute) {
                                    launchSingleTop = true
                                }
                            },
                            onSelectRecentFile = { entry ->
                                pendingConvertUris = listOf(Uri.parse(entry.uriString))
                                navController.navigate(ConvertRoute()) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable<ConvertRoute> { entry ->
                        val route = entry.toRoute<ConvertRoute>()
                        val preset = remember(route.presetId, presets) {
                            route.presetId?.let { pid -> presets.firstOrNull { it.id == pid } }
                        }
                        val initialCategory = remember(route.initialCategoryName) {
                            route.initialCategoryName?.let { name ->
                                FormatCategory.entries.firstOrNull { it.name == name }
                            }
                        }
                        ConvertScreen(
                            safFileManager = container.safFileManager,
                            coordinator = container.coordinator,
                            recentFiles = recentFiles,
                            preselectedPreset = preset,
                            preselectedUris = pendingConvertUris,
                            initialCategory = initialCategory,
                            onConversionStarted = {
                                pendingConvertUris = emptyList()
                                navigateTopTab(TopTab.QUEUE)
                            },
                            onSavePreset = { newPreset ->
                                container.presetRepository.savePreset(newPreset)
                            },
                            onOpenFormatMatrix = {
                                navController.navigate(FormatsRoute) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable<QueueRoute> {
                        QueueScreen(
                            jobs = jobs,
                            safFileManager = container.safFileManager,
                            onCancelJob = { id -> container.coordinator.cancelJob(id) },
                            onRetryJob = { id -> container.coordinator.retryJob(id) },
                            onRemoveJob = { id -> container.queueRepository.removeJob(id) },
                            onClearCompleted = { container.queueRepository.clearCompleted() },
                            onGoToConvert = { navigateTopTab(TopTab.CONVERT) }
                        )
                    }

                    composable<PresetsRoute> {
                        PresetsScreen(
                            presets = presets,
                            onApplyPreset = { preset ->
                                navController.navigate(
                                    ConvertRoute(
                                        presetId = preset.id,
                                        initialCategoryName = preset.categoryName
                                    )
                                ) {
                                    launchSingleTop = true
                                }
                            },
                            onSavePreset = { container.presetRepository.savePreset(it) },
                            onDeletePreset = { container.presetRepository.deleteUserPreset(it) },
                            onExportPresetsJson = { container.presetRepository.exportPresetsJson() },
                            onImportPresetsJson = { container.presetRepository.importPresetsJson(it) }
                        )
                    }

                    composable<HistoryRoute> {
                        HistoryScreen(
                            history = history,
                            safFileManager = container.safFileManager,
                            onDeleteEntry = { container.historyRepository.deleteEntry(it) },
                            onClearAll = { container.historyRepository.clearAll() }
                        )
                    }

                    composable<FormatsRoute> {
                        FormatExplorerScreen(
                            onBack = { navController.popBackStack() },
                            onConvertCategory = { category ->
                                navController.navigate(
                                    ConvertRoute(initialCategoryName = category.name)
                                ) {
                                    launchSingleTop = true
                                }
                            },
                            safFileManager = container.safFileManager,
                            recentFiles = recentFiles,
                            onPickFilesForConvert = { uris ->
                                pendingConvertUris = uris
                                navController.navigate(ConvertRoute()) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable<EnginesRoute> {
                        EnginesDiagnosticsScreen(
                            engines = container.engineRegistry.allDescriptors(),
                            hardwareCodecs = container.hardwareCodecs,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            currentTheme = themePreference,
                            onThemeChange = { selected ->
                                val domainMode = selected.toDomainMode()
                                if (onThemeModeChange != null) {
                                    onThemeModeChange(domainMode)
                                } else {
                                    fallbackPrefs = fallbackPrefs.copy(themeMode = domainMode)
                                }
                            },
                            useDynamicColor = activePrefs.useDynamicColor,
                            onDynamicColorChange = { enabled ->
                                if (onDynamicColorChange != null) {
                                    onDynamicColorChange(enabled)
                                } else {
                                    fallbackPrefs = fallbackPrefs.copy(useDynamicColor = enabled)
                                }
                            },
                            appVersionName = appVersionName,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }

            if (useNavigationRail) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showPrimaryNavigation) {
                        NavigationRail(
                            modifier = Modifier
                                .fillMaxHeight()
                                .testTag("main_navigation_rail"),
                            containerColor = MaterialTheme.colorScheme.surface,
                            header = {
                                Spacer(modifier = Modifier.height(8.dp))
                                FiloBrandMark(size = 38.dp)
                            }
                        ) {
                            Spacer(modifier = Modifier.height(8.dp))
                            TopTab.entries.forEach { tab ->
                                val selected = activeTopTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopTab(tab) },
                                    icon = {
                                        TabIconWithBadge(
                                            tab = tab,
                                            selected = selected,
                                            activeJobsCount = activeJobsCount
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.labelFa,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    navHostContent(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    navHostContent(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                    if (showPrimaryNavigation) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("main_navigation_bar"),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            TopTab.entries.forEach { tab ->
                                val selected = activeTopTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopTab(tab) },
                                    icon = {
                                        TabIconWithBadge(
                                            tab = tab,
                                            selected = selected,
                                            activeJobsCount = activeJobsCount
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.labelFa,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            }

            BackHandler(enabled = !showSplash && isOnHome) {
                when (doubleBackController.onBackPressed()) {
                    DoubleBackAction.SHOW_HINT -> {
                        resetJob?.cancel()
                        resetJob = scope.launch {
                            launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    message = exitMessage,
                                    duration = SnackbarDuration.Short
                                )
                            }
                            delay(doubleBackWindowMs)
                            doubleBackController.reset()
                            snackbarHostState.currentSnackbarData?.dismiss()
                        }
                    }

                    DoubleBackAction.EXIT_APP -> {
                        resetJob?.cancel()
                        snackbarHostState.currentSnackbarData?.dismiss()
                        onExitApp()
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (showPrimaryNavigation && !useNavigationRail) 80.dp else 0.dp)
                    .testTag("double_back_snackbar_host")
            )

            if (showSplash) {
                AnimatedSplashOverlay(
                    appVersionName = appVersionName,
                    onFinished = { showSplash = false },
                    durationMs = splashDurationMs,
                    reduceMotionOverride = reduceMotionOverride
                )
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: TopTab,
    selected: Boolean,
    activeJobsCount: Int
) {
    val iconVector = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == TopTab.QUEUE && activeJobsCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Text(PersianNumberFormatter.formatInteger(activeJobsCount.toLong()))
                }
            }
        ) {
            Icon(imageVector = iconVector, contentDescription = tab.labelFa)
        }
    } else {
        Icon(imageVector = iconVector, contentDescription = tab.labelFa)
    }
}

private fun NavDestination?.resolveTopTab(): TopTab? {
    if (this == null) return null
    return when {
        hasRoute<HomeRoute>() -> TopTab.HOME
        hasRoute<ConvertRoute>() -> TopTab.CONVERT
        hasRoute<QueueRoute>() -> TopTab.QUEUE
        hasRoute<PresetsRoute>() -> TopTab.PRESETS
        hasRoute<HistoryRoute>() -> TopTab.HISTORY
        else -> null
    }
}

private fun AppearanceThemeMode.toUiThemePreference(): ThemePreference = when (this) {
    AppearanceThemeMode.SYSTEM -> ThemePreference.SYSTEM
    AppearanceThemeMode.LIGHT -> ThemePreference.LIGHT
    AppearanceThemeMode.DARK -> ThemePreference.DARK
}

private fun ThemePreference.toDomainMode(): AppearanceThemeMode = when (this) {
    ThemePreference.SYSTEM -> AppearanceThemeMode.SYSTEM
    ThemePreference.LIGHT -> AppearanceThemeMode.LIGHT
    ThemePreference.DARK -> AppearanceThemeMode.DARK
}
