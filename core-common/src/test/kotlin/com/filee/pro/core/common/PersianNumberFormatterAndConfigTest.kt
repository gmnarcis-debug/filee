package com.filee.pro.core.common

import com.filee.pro.core.common.config.AppIdentityConfig
import com.filee.pro.core.common.config.MyketConfig
import com.filee.pro.core.common.config.SupportConfig
import com.filee.pro.core.common.text.PersianNumberFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianNumberFormatterAndConfigTest {

    @Test
    fun `converts ASCII and Arabic digits to Persian digits while preserving technical symbols`() {
        assertEquals("نسخه ۱.۲.۳ - ۴۵%", PersianNumberFormatter.toPersianDigits("نسخه 1.2.3 - 45%"))
        assertEquals("۰۱۲۳۴۵۶۷۸۹", PersianNumberFormatter.toPersianDigits("٠١٢٣٤٥٦٧٨٩"))
        assertEquals("۱٬۲۳۴٬۵۶۷", PersianNumberFormatter.formatIntegerWithSeparators(1_234_567L))
        assertEquals("۱۲ مگابایت", PersianNumberFormatter.formatFileSize(12L * 1024L * 1024L))
    }

    @Test
    fun `verifies fixed application identity and hidden support mailto uri`() {
        assertEquals("red.line.filee", AppIdentityConfig.APPLICATION_ID)
        assertEquals("com.filee.pro", AppIdentityConfig.ROOT_NAMESPACE)
        assertEquals("https://myket.ir/developer/dev-36089", MyketConfig.DEVELOPER_PAGE_URL)
        assertNull(MyketConfig.PRODUCT_WEB_URL)

        val uri = SupportConfig.buildMailtoUriString()
        assertTrue(uri.startsWith("mailto:"))
        assertFalse(AppIdentityConfig.DEVELOPER_NAME_FA.contains("@"))
    }
}
