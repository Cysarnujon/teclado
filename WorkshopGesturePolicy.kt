package com.meueditor.app

/** Limites e valores padrão para os gestos do teclado. */
internal object WorkshopGesturePolicy {
    const val DEFAULT_LONG_PRESS_MS = 430
    const val DEFAULT_SWIPE_DISTANCE_DP = 65
    const val DEFAULT_CURSOR_STEP_DP = 12

    fun longPressMillis(value: Int): Int = value.coerceIn(250, 1000)
    fun swipeDistanceDp(value: Int): Int = value.coerceIn(30, 150)
    fun cursorStepDp(value: Int): Int = value.coerceIn(6, 30)
}
