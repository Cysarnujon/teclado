package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnexpectedGestureEngineTest {
    @Test fun selectsVowelAccentBySwipeDirection() {
        assertEquals("á", UnexpectedGestureEngine.resolve("a", 0f, 0f, 0f, -50f, 20f))
        assertEquals("à", UnexpectedGestureEngine.resolve("a", 0f, 0f, 50f, 0f, 20f))
        assertEquals("â", UnexpectedGestureEngine.resolve("a", 0f, 0f, 0f, 50f, 20f))
        assertEquals("ã", UnexpectedGestureEngine.resolve("a", 0f, 0f, -50f, 0f, 20f))
    }

    @Test fun ignoresShortGesturesAndUnsupportedKeys() {
        assertNull(UnexpectedGestureEngine.resolve("a", 0f, 0f, 5f, 5f, 20f))
        assertNull(UnexpectedGestureEngine.resolve("q", 0f, 0f, 50f, 0f, 20f))
    }
}
