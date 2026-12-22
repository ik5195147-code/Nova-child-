package com.novaguard.child

import com.novaguard.child.domain.model.TimeWindow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeWindowTest {

    @Test
    fun daytimeWindow_includesStart_excludesEnd() {
        val window = TimeWindow(16 * 60, 18 * 60)
        assertTrue(window.contains(16 * 60))
        assertTrue(window.contains(17 * 60 + 59))
        assertFalse(window.contains(18 * 60))
        assertFalse(window.contains(9 * 60))
        assertFalse(window.crossesMidnight)
    }

    @Test
    fun overnightWindow_wrapsAroundMidnight() {
        val window = TimeWindow(22 * 60, 7 * 60)
        assertTrue(window.crossesMidnight)
        assertTrue(window.contains(23 * 60))
        assertTrue(window.contains(0))
        assertTrue(window.contains(6 * 60 + 59))
        assertFalse(window.contains(7 * 60))
        assertFalse(window.contains(12 * 60))
    }

    @Test
    fun emptyWindow_neverContainsAnything() {
        val window = TimeWindow(8 * 60, 8 * 60)
        assertFalse(window.contains(8 * 60))
        assertFalse(window.contains(0))
    }
}
