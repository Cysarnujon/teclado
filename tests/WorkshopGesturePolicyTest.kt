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

    @Test
    fun clampPopupXCentersOnKeyAndClampsToScreenEdges() {
        // Tecla no meio: centralizado (400 - 300/2 = 250)
        assertEquals(250, WorkshopGesturePolicy.clampPopupX(400, 300, 800))
        // Tecla esquerda (Q/A): não estoura a borda esquerda
        assertEquals(0, WorkshopGesturePolicy.clampPopupX(20, 300, 800))
        // Tecla direita (P/M): não estoura a borda direita
        assertEquals(500, WorkshopGesturePolicy.clampPopupX(780, 300, 800))
        // Popup maior que a tela: fica em 0
        assertEquals(0, WorkshopGesturePolicy.clampPopupX(200, 900, 800))
    }

    @Test
    fun alternativeItemWidthFitsCountOnScreen() {
        assertEquals(62, WorkshopGesturePolicy.alternativeItemWidthDp(360, 4))
        assertEquals(45, WorkshopGesturePolicy.alternativeItemWidthDp(360, 8))
        assertEquals(51, WorkshopGesturePolicy.alternativeItemWidthDp(411, 8))
        assertEquals(34, WorkshopGesturePolicy.alternativeItemWidthDp(240, 8))
        assertEquals(62, WorkshopGesturePolicy.alternativeItemWidthDp(360, 0))
    }

    @Test
    fun cursorStepsBelowThresholdAndPureHorizontal() {
        val below = WorkshopGesturePolicy.cursorSteps(20f, 0f, 0f, 0f, 36f)
        assertEquals(0, below.rightSteps)
        assertEquals(0, below.downSteps)
        assertEquals(20f, below.remainderX)

        val right = WorkshopGesturePolicy.cursorSteps(100f, 0f, 0f, 0f, 36f)
        assertEquals(2, right.rightSteps)
        assertEquals(0, right.downSteps)
        assertEquals(28f, right.remainderX)

        val left = WorkshopGesturePolicy.cursorSteps(-80f, 0f, 0f, 0f, 36f)
        assertEquals(-2, left.rightSteps)
        assertEquals(-8f, left.remainderX)
    }

    @Test
    fun cursorStepsVerticalUpDownSymmetry() {
        val down = WorkshopGesturePolicy.cursorSteps(0f, 80f, 0f, 0f, 36f)
        assertEquals(-0, down.rightSteps)
        assertEquals(2, down.downSteps)
        val up = WorkshopGesturePolicy.cursorSteps(0f, -80f, 0f, 0f, 36f)
        assertEquals(-2, up.downSteps)
        assertEquals(-8f, up.remainderY)
    }

    @Test
    fun cursorStepsDiagonalUsesDominantAxisAndKeepsRemainder() {
        val horizontal = WorkshopGesturePolicy.cursorSteps(100f, 10f, 0f, 0f, 36f)
        assertEquals(2, horizontal.rightSteps)
        assertEquals(0, horizontal.downSteps)
        assertEquals(10f, horizontal.remainderY)

        val vertical = WorkshopGesturePolicy.cursorSteps(10f, -100f, 0f, 0f, 36f)
        assertEquals(0, vertical.rightSteps)
        assertEquals(-2, vertical.downSteps)
        assertEquals(10f, vertical.remainderX)

        // Resto acumulado entre eventos não se perde.
        val first = WorkshopGesturePolicy.cursorSteps(20f, 0f, 0f, 0f, 36f)
        val second = WorkshopGesturePolicy.cursorSteps(20f, 0f, first.remainderX, first.remainderY, 36f)
        assertEquals(1, second.rightSteps)
        assertEquals(4f, second.remainderX)
    }
}
