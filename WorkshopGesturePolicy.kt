package com.meueditor.app

/** Limites e valores padrão para os gestos do teclado. */
internal object WorkshopGesturePolicy {
    const val DEFAULT_LONG_PRESS_MS = 430
    const val DEFAULT_SWIPE_DISTANCE_DP = 65
    const val DEFAULT_CURSOR_STEP_DP = 12

    /** Estilo padrão do popup ao segurar a tecla (quem já escolheu mantém a chave salva). */
    const val DEFAULT_GESTURE_POPUP_STYLE = "roda"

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

    /** Colocação da roda: centro clampado p/ caber na tela com margem; null se não couber legível. */
    data class WheelPlacement(val centerX: Int, val centerY: Int, val radius: Int)

    fun wheelPlacement(
        anchorCenterX: Int,
        anchorCenterY: Int,
        desiredDiameterPx: Int,
        minDiameterPx: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        marginPx: Int
    ): WheelPlacement? {
        val maxDiameter = minOf(screenWidthPx, screenHeightPx) - 2 * marginPx
        val diameter = minOf(desiredDiameterPx, maxDiameter)
        if (diameter < minDiameterPx || diameter <= 0) return null
        val radius = diameter / 2
        val minCenterX = marginPx + radius
        val maxCenterX = screenWidthPx - marginPx - radius
        val minCenterY = marginPx + radius
        val maxCenterY = screenHeightPx - marginPx - radius
        if (minCenterX > maxCenterX || minCenterY > maxCenterY) return null
        return WheelPlacement(
            centerX = anchorCenterX.coerceIn(minCenterX, maxCenterX),
            centerY = anchorCenterY.coerceIn(minCenterY, maxCenterY),
            radius = radius
        )
    }

    /**
     * Índice do setor (0-11, horário desde o topo) p/ um deslocamento do centro;
     * -1 na zona morta central. Setor `i` centrado em `i * 30°` a partir do topo.
     */
    fun wheelSectorIndex(dx: Float, dy: Float, deadZonePx: Float): Int {
        if (kotlin.math.hypot(dx.toDouble(), dy.toDouble()) < deadZonePx.toDouble()) return -1
        var degrees = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), -dy.toDouble()))
        if (degrees < 0) degrees += 360.0
        return (((degrees + 15.0) / 30.0).toInt()) % 12
    }

    /**
     * Monta os 12 slots da roda a partir da lista efetiva (ordem preservada, topo+horário):
     * até 11 itens → Editar é o próximo slot; 12 itens → Editar vai ao centro.
     * Retorna (slots com nulls nos vazios, editarNoCentro).
     */
    fun wheelSlots(items: List<String>, editLabel: String): Pair<List<String?>, Boolean> =
        if (items.size >= 12) {
            items.take(12) to true
        } else {
            (items + editLabel + List(11 - items.size) { null }) to false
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
