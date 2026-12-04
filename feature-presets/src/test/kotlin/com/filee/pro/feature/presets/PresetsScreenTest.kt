package com.filee.pro.feature.presets

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.filee.pro.core.domain.conversion.PresetDefinition
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.ui.theme.FileeTheme
import com.filee.pro.core.ui.theme.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PresetsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun displaysPresetsAppliesPresetAndCreatesUserPreset() {
        var appliedPreset: PresetDefinition? = null
        val savedPresets = mutableListOf<PresetDefinition>()

        val builtIn = PresetDefinition(
            id = "builtin_webp",
            nameFa = "تبدیل سریع وب",
            descriptionFa = "خروجی WebP با کیفیت ۹۰",
            categoryName = FormatCategory.IMAGE.name,
            inputFormatId = "PNG",
            targetFormatId = "WEBP",
            isBuiltIn = true
        )

        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.LIGHT, dynamicColor = false) {
                PresetsScreen(
                    presets = listOf(builtIn),
                    onApplyPreset = { appliedPreset = it },
                    onSavePreset = { savedPresets.add(it) },
                    onDeletePreset = {},
                    onExportPresetsJson = { "{}" },
                    onImportPresetsJson = { Result.success(0) }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("preset_card_builtin_webp").assertIsDisplayed()
        composeRule.onNodeWithTag("apply_preset_builtin_webp").performClick()
        composeRule.waitForIdle()
        assertEquals("builtin_webp", appliedPreset?.id)

        composeRule.onNodeWithTag("presets_create_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("preset_name_input").performTextInput("پریست سفارشی من")
        composeRule.onNodeWithTag("preset_save_confirm_button").performClick()
        composeRule.waitForIdle()

        assertTrue(savedPresets.any { it.nameFa == "پریست سفارشی من" })
    }
}
