package com.filee.pro.feature.filepicker

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.ui.theme.FileeTheme
import com.filee.pro.core.ui.theme.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FormatExplorerScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun searchFiltersFormatsAndShowsDesktopOnlyDisclosureForDwg() {
        var convertedCategory: FormatCategory? = null

        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.LIGHT, dynamicColor = false) {
                FormatExplorerScreen(
                    onBack = {},
                    onConvertCategory = { convertedCategory = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("formats_explorer_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("formats_search_input").performTextInput("DWG")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("format_card_DWG").assertIsDisplayed()
        composeRule.onNodeWithText("نیازمند نسخه دسکتاپ").assertIsDisplayed()

        composeRule.onNodeWithTag("category_chip_image").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("format_card_DWG").fetchSemanticsNodes().size)
    }
}
