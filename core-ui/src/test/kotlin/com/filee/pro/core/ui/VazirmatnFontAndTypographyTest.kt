package com.filee.pro.core.ui

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.filee.pro.core.ui.theme.FileeLightColorScheme
import com.filee.pro.core.ui.theme.FileeTheme
import com.filee.pro.core.ui.theme.FileeTypography
import com.filee.pro.core.ui.theme.ThemePreference
import com.filee.pro.core.ui.theme.VazirmatnFontFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34, 36])
class VazirmatnFontAndTypographyTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allFourVazirmatnWeightsContainFullPersianDigitsAndZwnjGlyphs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val weightResources = listOf(
            "regular" to R.font.vazirmatn_regular,
            "medium" to R.font.vazirmatn_medium,
            "semibold" to R.font.vazirmatn_semibold,
            "bold" to R.font.vazirmatn_bold
        )

        val requiredCodePoints = listOf(
            0x0041, 0x005A, 0x0061, 0x007A, // Latin A-Z, a-z
            0x0627, 0x0628, 0x067E, 0x062A, 0x062B, 0x062C, 0x0686, 0x062D, 0x062E,
            0x062F, 0x0630, 0x0631, 0x0632, 0x0698, 0x0633, 0x0634, 0x0635, 0x0636,
            0x0637, 0x0638, 0x0639, 0x063A, 0x0641, 0x0642, 0x06A9, 0x06AF, 0x0644,
            0x0645, 0x0646, 0x0648, 0x0647, 0x06CC, // Full Persian alphabet
            0x06F0, 0x06F1, 0x06F2, 0x06F3, 0x06F4, 0x06F5, 0x06F6, 0x06F7, 0x06F8, 0x06F9, // Persian digits 0-9
            0x200C, // ZWNJ
            0x066B, // Persian decimal separator ٫
            0x066C  // Persian thousands separator ٬
        )

        for ((weightName, resId) in weightResources) {
            val bytes = context.resources.openRawResource(resId).use { it.readBytes() }
            assertTrue("Font $weightName must be full bundle (>100KB), got ${bytes.size}", bytes.size > 100_000)

            val supportedCodePoints = extractTtfCmapCodePoints(bytes)
            val missing = requiredCodePoints.filter { it !in supportedCodePoints }
            assertTrue(
                "Font weight $weightName missing codepoints: ${missing.joinToString { "U+%04X".format(it) }}",
                missing.isEmpty()
            )
        }
    }

    @Test
    fun allFifteenMaterial3TypographyStylesUseVazirmatnFontFamily() {
        val styles = listOf(
            FileeTypography.displayLarge,
            FileeTypography.displayMedium,
            FileeTypography.displaySmall,
            FileeTypography.headlineLarge,
            FileeTypography.headlineMedium,
            FileeTypography.headlineSmall,
            FileeTypography.titleLarge,
            FileeTypography.titleMedium,
            FileeTypography.titleSmall,
            FileeTypography.bodyLarge,
            FileeTypography.bodyMedium,
            FileeTypography.bodySmall,
            FileeTypography.labelLarge,
            FileeTypography.labelMedium,
            FileeTypography.labelSmall
        )
        assertEquals(15, styles.size)
        styles.forEachIndexed { idx, style ->
            assertEquals("Style #$idx must use VazirmatnFontFamily", VazirmatnFontFamily, style.fontFamily)
        }
    }

    @Test
    fun fileeThemePreservesBrandColorSchemeByDefaultEvenOnAndroid12Plus() {
        var activeColorScheme: ColorScheme? = null

        composeRule.setContent {
            FileeTheme(themePreference = ThemePreference.LIGHT) {
                activeColorScheme = MaterialTheme.colorScheme
            }
        }

        composeRule.waitForIdle()
        assertEquals(FileeLightColorScheme.primary, activeColorScheme?.primary)
        assertEquals(FileeLightColorScheme.secondary, activeColorScheme?.secondary)
    }

    private fun extractTtfCmapCodePoints(ttfBytes: ByteArray): Set<Int> {
        val buffer = ByteBuffer.wrap(ttfBytes).order(ByteOrder.BIG_ENDIAN)
        val numTables = buffer.getShort(4).toInt() and 0xFFFF
        var cmapOffset = -1
        for (i in 0 until numTables) {
            val entryOffset = 12 + i * 16
            val tag = String(ttfBytes, entryOffset, 4, Charsets.US_ASCII)
            if (tag == "cmap") {
                cmapOffset = buffer.getInt(entryOffset + 8)
                break
            }
        }
        require(cmapOffset >= 0) { "Missing cmap table in TTF" }

        val numSubtables = buffer.getShort(cmapOffset + 2).toInt() and 0xFFFF
        val result = HashSet<Int>(1024)
        for (i in 0 until numSubtables) {
            val subHeader = cmapOffset + 4 + i * 8
            val subOffset = cmapOffset + buffer.getInt(subHeader + 4)
            val format = buffer.getShort(subOffset).toInt() and 0xFFFF
            if (format == 4) {
                val segCount = (buffer.getShort(subOffset + 6).toInt() and 0xFFFF) / 2
                val endOffset = subOffset + 14
                val startOffset = endOffset + 2 + segCount * 2
                for (seg in 0 until segCount) {
                    val start = buffer.getShort(startOffset + seg * 2).toInt() and 0xFFFF
                    val end = buffer.getShort(endOffset + seg * 2).toInt() and 0xFFFF
                    if (start != 0xFFFF) {
                        for (cp in start..end) result.add(cp)
                    }
                }
            } else if (format == 12) {
                val numGroups = buffer.getInt(subOffset + 12)
                for (g in 0 until numGroups) {
                    val gOff = subOffset + 16 + g * 12
                    val start = buffer.getInt(gOff)
                    val end = buffer.getInt(gOff + 4)
                    for (cp in start..end) result.add(cp)
                }
            }
        }
        return result
    }
}
