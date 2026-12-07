package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkshopGesturePolicyTest {
    @Test
    fun exposesStableDefaults() {
        assertEquals(430, WorkshopGesturePolicy.DEFAULT_LONG_PRESS_MS)
        assertEquals(65, WorkshopGesturePolicy.DEFAULT_SWIPE_DISTANCE_DP)
        assertEquals(12, WorkshopGesturePolicy.DEFAULT_CURSOR_STEP_DP)
    }

    @Test
    fun clampsLongPressToSafeRange() {
        assertEquals(250, WorkshopGesturePolicy.longPressMillis(100))
        assertEquals(430, WorkshopGesturePolicy.longPressMillis(430))
        assertEquals(1000, WorkshopGesturePolicy.longPressMillis(1500))
    }

    @Test
    fun clampsSwipeDistanceAndCursorSensitivity() {
        assertEquals(30, WorkshopGesturePolicy.swipeDistanceDp(0))
        assertEquals(150, WorkshopGesturePolicy.swipeDistanceDp(200))
        assertEquals(6, WorkshopGesturePolicy.cursorStepDp(1))
        assertEquals(30, WorkshopGesturePolicy.cursorStepDp(80))
    }
}
