package com.filee.pro.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubleBackExitControllerTest {

    @Test
    fun firstBackArmsAndReturnsShowHint() {
        var now = 10_000L
        val controller = DoubleBackExitController(windowMs = 2000L, timeProviderMs = { now })

        val action = controller.onBackPressed()
        assertEquals(DoubleBackAction.SHOW_HINT, action)
        assertTrue(controller.isArmed())
    }

    @Test
    fun secondBackWithin2000MsExitsApp() {
        var now = 10_000L
        val controller = DoubleBackExitController(windowMs = 2000L, timeProviderMs = { now })

        assertEquals(DoubleBackAction.SHOW_HINT, controller.onBackPressed())
        now += 1500L
        assertEquals(DoubleBackAction.EXIT_APP, controller.onBackPressed())
        assertFalse(controller.isArmed())
    }

    @Test
    fun secondBackAfter2000MsReArmsInsteadOfExiting() {
        var now = 10_000L
        val controller = DoubleBackExitController(windowMs = 2000L, timeProviderMs = { now })

        assertEquals(DoubleBackAction.SHOW_HINT, controller.onBackPressed())
        now += 2001L
        assertEquals(DoubleBackAction.SHOW_HINT, controller.onBackPressed())
        assertTrue(controller.isArmed())
    }

    @Test
    fun resetDisarmsController() {
        var now = 10_000L
        val controller = DoubleBackExitController(windowMs = 2000L, timeProviderMs = { now })

        controller.onBackPressed()
        controller.reset()
        assertFalse(controller.isArmed())

        now += 500L
        assertEquals(DoubleBackAction.SHOW_HINT, controller.onBackPressed())
    }
}
