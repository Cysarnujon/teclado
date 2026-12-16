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

    /** Resultado de um segmento de arraste no Espaço: passos com sinal por eixo + restos. */
    data class CursorStepResult(
        val rightSteps: Int,
        val downSteps: Int,
        val remainderX: Float,
        val remainderY: Float
    )

    /**
     * Converte um segmento de arraste em passos de cursor: o eixo dominante
     * (maior deslocamento acumulado) vence naquele trecho; o resto do outro
     * eixo é preservado p/ o próximo segmento. Máx. 8 passos por evento.
     */
    fun cursorSteps(
        segmentDx: Float,
        segmentDy: Float,
        remainderX: Float,
        remainderY: Float,
        stepPx: Float
    ): CursorStepResult {
        if (stepPx <= 0f) return CursorStepResult(0, 0, remainderX + segmentDx, remainderY + segmentDy)
        val accumulatedX = remainderX + segmentDx
        val accumulatedY = remainderY + segmentDy
        return if (kotlin.math.abs(accumulatedX) >= kotlin.math.abs(accumulatedY)) {
            val steps = (kotlin.math.abs(accumulatedX) / stepPx).toInt().coerceAtMost(8)
            val signed = if (accumulatedX < 0) -steps else steps
            CursorStepResult(signed, 0, accumulatedX - signed * stepPx, accumulatedY)
        } else {
            val steps = (kotlin.math.abs(accumulatedY) / stepPx).toInt().coerceAtMost(8)
            val signed = if (accumulatedY < 0) -steps else steps
            CursorStepResult(0, signed, accumulatedX, accumulatedY - signed * stepPx)
        }
    }
}
