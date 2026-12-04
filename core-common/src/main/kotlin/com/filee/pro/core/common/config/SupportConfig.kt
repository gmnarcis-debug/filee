package com.filee.pro.core.common.config

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * پیکربندی ارتباط پشتیبانی؛ نشانی ایمیل صرفاً برای ساخت Intent ارسال ایمیل است
 * و نباید هیچ‌جا به‌صورت متن قابل مشاهده در رابط کاربری نمایش داده شود.
 */
object SupportConfig {
    private const val SUPPORT_EMAIL_INTERNAL: String = "gmnarcis@gmail.com"

    fun supportRecipientForIntent(): Array<String> = arrayOf(SUPPORT_EMAIL_INTERNAL)

    fun buildMailtoUriString(
        subject: String = "پشتیبانی اپلیکیشن فیلو پرو",
        body: String = ""
    ): String {
        val encodedSubject = URLEncoder.encode(subject, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        val encodedBody = URLEncoder.encode(body, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        return "mailto:$SUPPORT_EMAIL_INTERNAL?subject=$encodedSubject&body=$encodedBody"
    }
}
