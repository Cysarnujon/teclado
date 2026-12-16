package com.meueditor.app

/** Limites e valores padrão para os gestos do teclado. */
internal object WorkshopGesturePolicy {
    const val DEFAULT_LONG_PRESS_MS = 430
    const val DEFAULT_SWIPE_DISTANCE_DP = 65
    const val DEFAULT_CURSOR_STEP_DP = 12

    fun longPressMillis(value: Int): Int = value.coerceIn(250, 1000)
    fun swipeDistanceDp(value: Int): Int = value.coerceIn(30, 150)
    fun cursorStepDp(value: Int): Int = value.coerceIn(6, 30)

    /**
     * X do popup de alternativas: centralizado na tecla, clampado às bordas
     * da tela (teclas das pontas não empurram o popup para fora).
     */
    fun clampPopupX(anchorCenterX: Int, popupWidth: Int, screenWidth: Int): Int {
        val maxX = (screenWidth - popupWidth).coerceAtLeast(0)
        return (anchorCenterX - popupWidth / 2).coerceIn(0, maxX)
    }

    /** Largura (dp) de cada item da faixa, p/ caber `[count]` itens na tela. */
    fun alternativeItemWidthDp(screenWidthDp: Int, count: Int): Int {
        if (count <= 0) return 62
        return (screenWidthDp / count).coerceIn(34, 62)
    }
}
