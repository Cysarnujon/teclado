package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnexpectedGestureEngineTest {
    @Test fun selectsVowelAccentBySwipeDirection() {
        // 8 direções distintas, cada uma mapeando para um índice diferente
        assertEquals("á", UnexpectedGestureEngine.resolve("a", 0f, 0f, 0f, -50f, 20f))   // cima
        assertEquals("à", UnexpectedGestureEngine.resolve("a", 0f, 0f, 50f, -50f, 20f))  // cima-direita
        assertEquals("â", UnexpectedGestureEngine.resolve("a", 0f, 0f, 50f, 0f, 20f))    // direita
        assertEquals("ã", UnexpectedGestureEngine.resolve("a", 0f, 0f, 50f, 50f, 20f))   // baixo-direita
        assertEquals("ä", UnexpectedGestureEngine.resolve("a", 0f, 0f, 0f, 50f, 20f))    // baixo
        assertEquals("å", UnexpectedGestureEngine.resolve("a", 0f, 0f, -50f, 50f, 20f))  // baixo-esquerda
        assertEquals("æ", UnexpectedGestureEngine.resolve("a", 0f, 0f, -50f, 0f, 20f))   // esquerda
        assertEquals("ā", UnexpectedGestureEngine.resolve("a", 0f, 0f, -50f, -50f, 20f)) // cima-esquerda
    }

    @Test fun supportsUppercaseKeys() {
        assertEquals("Á", UnexpectedGestureEngine.resolve("A", 0f, 0f, 0f, -50f, 20f))
        assertEquals("À", UnexpectedGestureEngine.resolve("A", 0f, 0f, 50f, -50f, 20f))
    }

    @Test fun supportsMoreKeys() {
        assertEquals("ç", UnexpectedGestureEngine.resolve("c", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ñ", UnexpectedGestureEngine.resolve("n", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ß", UnexpectedGestureEngine.resolve("s", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ł", UnexpectedGestureEngine.resolve("l", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ż", UnexpectedGestureEngine.resolve("z", 0f, 0f, 50f, 0f, 20f))
    }

    @Test fun ignoresShortGesturesAndUnsupportedKeys() {
        assertNull(UnexpectedGestureEngine.resolve("a", 0f, 0f, 5f, 5f, 20f))
        assertNull(UnexpectedGestureEngine.resolve("q", 0f, 0f, 50f, 0f, 20f))
        assertNull(UnexpectedGestureEngine.resolve("q", 0f, 0f, 50f, 50f, 20f))
    }
}
