package com.filee.pro.feature.engines

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.filee.pro.core.engineapi.EngineDescriptor
import com.filee.pro.core.engineapi.EngineRuntimeStatus
import com.filee.pro.core.formats.EngineIds
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.ui.theme.FileeTheme
import com.filee.pro.core.ui.theme.ThemePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EnginesDiagnosticsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun displaysEngineDescriptorsCodecsAndDesktopLimitations() {
        val sampleEngines = listOf(
            EngineDescriptor(
                id = EngineIds.IMAGE,
                nameFa = "موتور پردازش تصویر و وکتور",
                descriptionFa = "تبدیل تصاویر آفلاین",
                categories = listOf(FormatCategory.IMAGE, FormatCategory.VECTOR),
                libraryName = "Bitmap + AndroidSVG",
                libraryVersion = "1.4",
                licenseSpdx = "Apache-2.0",
                status = EngineRuntimeStatus.READY,
                supportedInputFormats = listOf("JPG", "PNG", "SVG"),
                supportedOutputFormats = listOf("WEBP", "PNG", "PDF")
            )
        )

        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.LIGHT, dynamicColor = false) {
                EnginesDiagnosticsScreen(
                    engines = sampleEngines,
                    hardwareCodecs = listOf("OMX.google.h264.encoder (video/avc)"),
                    onBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_card_${EngineIds.IMAGE}").assertIsDisplayed()
        composeRule.onNodeWithText("Apache-2.0").assertIsDisplayed()

        composeRule.onNodeWithTag("engines_list")
            .performScrollToNode(hasTestTag("hardware_codecs_card"))
        composeRule.onNodeWithTag("hardware_codecs_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("OMX.google.h264.encoder (video/avc)").assertIsDisplayed()

        composeRule.onNodeWithTag("engines_list")
            .performScrollToNode(hasTestTag("desktop_limitations_card"))
        composeRule.onNodeWithTag("desktop_limitations_card").assertIsDisplayed()
    }
}
