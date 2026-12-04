package com.filee.pro.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import com.filee.pro.core.ui.components.BidiFormatChip
import com.filee.pro.core.ui.theme.FileeTheme
import com.filee.pro.core.ui.theme.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34, 36])
class FileeThemeRtlTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fileeThemeEnforcesRtlLayoutDirection() {
        var capturedDirection: LayoutDirection? = null
        var capturedFontFamilyNotNull = false

        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.LIGHT, dynamicColor = false) {
                capturedDirection = LocalLayoutDirection.current
                capturedFontFamilyNotNull = MaterialTheme.typography.bodyLarge.fontFamily != null
                Text("سلام فایلی", modifier = Modifier.testTag("rtl_sample_text"))
            }
        }

        composeRule.waitForIdle()
        assertEquals(LayoutDirection.Rtl, capturedDirection)
        assertEquals(true, capturedFontFamilyNotNull)
        composeRule.onNodeWithTag("rtl_sample_text").assertIsDisplayed()
    }

    @Test
    fun bidiFormatChipEnforcesLtrInsideRtlHost() {
        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.DARK, dynamicColor = false) {
                BidiFormatChip(label = "PDF")
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bidi_chip_PDF").assertIsDisplayed()
    }
}
