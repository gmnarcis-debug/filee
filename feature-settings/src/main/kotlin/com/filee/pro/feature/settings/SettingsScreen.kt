package com.filee.pro.feature.settings

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.filee.pro.core.common.config.AppIdentityConfig
import com.filee.pro.core.common.config.MyketConfig
import com.filee.pro.core.common.text.PersianNumberFormatter
import com.filee.pro.core.ui.components.BidiFormatChip
import com.filee.pro.core.ui.components.BidiLtrText
import com.filee.pro.core.ui.components.FiloBrandMark
import com.filee.pro.core.ui.components.FiloGlassCard
import com.filee.pro.core.ui.components.FiloOutlinedButton
import com.filee.pro.core.ui.components.FiloPrimaryButton
import com.filee.pro.core.ui.components.FiloStatusPill
import com.filee.pro.core.ui.components.FiloStatusTone
import com.filee.pro.core.ui.components.FiloSurfaceCard
import com.filee.pro.core.ui.components.FiloTonalButton
import com.filee.pro.core.ui.components.FiloTopAppBar
import com.filee.pro.core.ui.theme.ThemePreference
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    currentTheme: ThemePreference,
    onThemeChange: (ThemePreference) -> Unit,
    useDynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    appVersionName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onLaunchIntent: ((Intent) -> Result<Unit>)? = null
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showLicensesDialog by remember { mutableStateOf(false) }

    val intentDispatcher: (Intent) -> Result<Unit> = remember(context, onLaunchIntent) {
        onLaunchIntent ?: { intent -> ExternalIntentHelper.launchIntent(context, intent) }
    }

    val emailSubject = stringResource(R.string.settings_support_email_subject, appVersionName)
    val emailBody = stringResource(R.string.settings_support_email_body)
    val emailMissingMsg = stringResource(R.string.settings_support_email_missing)
    val myketCommentMissingMsg = stringResource(R.string.settings_myket_comment_missing)
    val myketAppsMissingMsg = stringResource(R.string.settings_myket_apps_missing)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            FiloTopAppBar(
                title = stringResource(R.string.settings_title),
                subtitle = "شخصی‌سازی ظاهر، حریم خصوصی و اطلاعات نسخه",
                onBack = onBack,
                backContentDescription = stringResource(R.string.settings_back_cd),
                backButtonTestTag = "settings_back_button"
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("settings_lazy_column"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                ThemeSelectorCard(
                    currentTheme = currentTheme,
                    onThemeChange = onThemeChange,
                    useDynamicColor = useDynamicColor,
                    onDynamicColorChange = onDynamicColorChange,
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                )
            }

            item {
                AboutIdentityCard(
                    appVersionName = appVersionName,
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                )
            }

            item {
                SupportAndMyketCard(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    onSupportClick = {
                        val result = intentDispatcher(
                            ExternalIntentHelper.createSupportEmailIntent(
                                subject = emailSubject,
                                body = emailBody
                            )
                        )
                        if (result.isFailure) {
                            scope.launch {
                                snackbarHostState.showSnackbar(emailMissingMsg)
                            }
                        }
                    },
                    onMyketCommentClick = {
                        val result = intentDispatcher(
                            ExternalIntentHelper.createViewUrlIntent(MyketConfig.MYKET_COMMENT_DEEP_LINK)
                        )
                        if (result.isFailure) {
                            scope.launch {
                                snackbarHostState.showSnackbar(myketCommentMissingMsg)
                            }
                        }
                    },
                    onDeveloperAppsClick = {
                        val result = intentDispatcher(
                            ExternalIntentHelper.createViewUrlIntent(MyketConfig.DEVELOPER_PAGE_URL)
                        )
                        if (result.isFailure) {
                            scope.launch {
                                snackbarHostState.showSnackbar(myketAppsMissingMsg)
                            }
                        }
                    }
                )
            }

            item {
                OpenSourceLicensesCard(
                    onOpenLicenses = { showLicensesDialog = true },
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                )
            }
        }
    }

    if (showLicensesDialog) {
        OpenSourceLicensesDialog(onDismiss = { showLicensesDialog = false })
    }
}

@Composable
private fun ThemeSelectorCard(
    currentTheme: ThemePreference,
    onThemeChange: (ThemePreference) -> Unit,
    useDynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = listOf(
        Triple(ThemePreference.SYSTEM, stringResource(R.string.settings_theme_system), Icons.Outlined.Contrast),
        Triple(ThemePreference.LIGHT, stringResource(R.string.settings_theme_light), Icons.Outlined.LightMode),
        Triple(ThemePreference.DARK, stringResource(R.string.settings_theme_dark), Icons.Outlined.DarkMode)
    )

    FiloSurfaceCard(
        modifier = modifier,
        contentPadding = 18.dp
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Palette,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.settings_theme_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.settings_theme_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("theme_selector_row")
        ) {
            options.forEachIndexed { index, (pref, label, icon) ->
                SegmentedButton(
                    selected = currentTheme == pref,
                    onClick = { onThemeChange(pref) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = options.size
                    ),
                    modifier = Modifier.testTag("theme_option_${pref.name.lowercase()}"),
                    icon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_dynamic_color_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_dynamic_color_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = useDynamicColor,
                    onCheckedChange = onDynamicColorChange,
                    modifier = Modifier.testTag("dynamic_color_switch")
                )
            }
        }
    }
}

@Composable
private fun AboutIdentityCard(
    appVersionName: String,
    modifier: Modifier = Modifier
) {
    val persianVersion = PersianNumberFormatter.formatVersion(appVersionName)

    FiloGlassCard(
        modifier = modifier.testTag("about_identity_card"),
        contentPadding = 18.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                FiloBrandMark(size = 44.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = AppIdentityConfig.APP_DISPLAY_NAME_FA,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    BidiLtrText(
                        text = "Filo Pro",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            FiloStatusPill(
                label = "آفلاین محلی",
                tone = FiloStatusTone.COMPLETED,
                iconOverride = Icons.Outlined.OfflineBolt
            )
        }

        Text(
            text = stringResource(R.string.settings_about_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        InfoKeyValueRow(
            label = stringResource(R.string.settings_label_version),
            value = persianVersion,
            tag = "about_version_fa"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_label_package),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            BidiFormatChip(
                label = AppIdentityConfig.APPLICATION_ID,
                accessibilityLabel = stringResource(R.string.settings_package_cd)
            )
        }
    }
}

@Composable
private fun InfoKeyValueRow(
    label: String,
    value: String,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun SupportAndMyketCard(
    onSupportClick: () -> Unit,
    onMyketCommentClick: () -> Unit,
    onDeveloperAppsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FiloSurfaceCard(
        modifier = modifier,
        contentPadding = 18.dp
    ) {
        Text(
            text = stringResource(R.string.settings_support_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.settings_support_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FiloPrimaryButton(
            text = stringResource(R.string.settings_support_email_btn),
            icon = Icons.Outlined.MailOutline,
            onClick = onSupportClick,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("support_email_button")
        )

        FiloTonalButton(
            text = stringResource(R.string.settings_myket_comment_btn),
            icon = Icons.Outlined.RateReview,
            onClick = onMyketCommentClick,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("myket_comment_button")
        )

        FiloOutlinedButton(
            text = stringResource(R.string.settings_myket_apps_btn),
            icon = Icons.Outlined.Apps,
            onClick = onDeveloperAppsClick,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("myket_developer_apps_button")
        )
    }
}

@Composable
private fun OpenSourceLicensesCard(
    onOpenLicenses: () -> Unit,
    modifier: Modifier = Modifier
) {
    FiloSurfaceCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        contentPadding = 18.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Gavel,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = stringResource(R.string.settings_licenses_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = stringResource(R.string.settings_licenses_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FiloOutlinedButton(
            text = stringResource(R.string.settings_licenses_btn),
            icon = Icons.Outlined.Gavel,
            onClick = onOpenLicenses,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_source_licenses_button")
        )
    }
}
