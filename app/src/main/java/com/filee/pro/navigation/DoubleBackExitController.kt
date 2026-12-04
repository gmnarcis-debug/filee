package com.filee.pro.navigation

enum class DoubleBackAction {
    SHOW_HINT,
    EXIT_APP
}

/**
 * کنترلر منطق خروج دوگانه با دکمه بازگشت (بازه ۲۰۰۰ میلی‌ثانیه‌ای)
 * با تکیه بر ساعت یکنواخت (Monotonic) برای مصونیت در برابر تغییر ساعت سیستم.
 */
class DoubleBackExitController(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val timeProviderMs: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    private var armedAtMs: Long? = null

    fun onBackPressed(): DoubleBackAction {
        val now = timeProviderMs()
        val previous = armedAtMs
        return if (previous != null && (now - previous) in 0L..windowMs) {
            armedAtMs = null
            DoubleBackAction.EXIT_APP
        } else {
            armedAtMs = now
            DoubleBackAction.SHOW_HINT
        }
    }

    fun reset() {
        armedAtMs = null
    }

    fun isArmed(): Boolean = armedAtMs != null

    companion object {
        const val DEFAULT_WINDOW_MS: Long = 2000L
    }
}
