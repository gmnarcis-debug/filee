package com.filee.pro

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val systemSplashScreen = installSplashScreen()
        var isFirstFrameDrawn by mutableStateOf(false)
        systemSplashScreen.setKeepOnScreenCondition { !isFirstFrameDrawn }

        super.onCreate(savedInstanceState)
        applySystemBars(useDarkBackground = true)

        setContent {
            SideEffect {
                if (!isFirstFrameDrawn) {
                    isFirstFrameDrawn = true
                }
            }

            val appearancePrefs by mainViewModel.appearancePreferences.collectAsStateWithLifecycle()

            FileeAppRoot(
                appVersionName = BuildConfig.VERSION_NAME,
                appearancePreferences = appearancePrefs,
                onThemeModeChange = mainViewModel::updateThemeMode,
                onDynamicColorChange = mainViewModel::updateUseDynamicColor,
                onSystemBarDarkThemeChanged = ::applySystemBars,
                onExitApp = { finish() }
            )
        }
    }

    private fun applySystemBars(useDarkBackground: Boolean) {
        val barStyle = if (useDarkBackground) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle
        )
    }
}
