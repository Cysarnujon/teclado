package com.meueditor.app

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Adaptador de gestos direcionais para o Teclado Barra Pro.
 *
 * Implementa a seleção por direção inspirada no modelo de gestos do
 * Unexpected Keyboard (Julow, GPL-3.0), sem iniciar um segundo IME ou View.
 * O serviço principal continua responsável por toque, edição e InputConnection.
 */
internal object UnexpectedGestureEngine {
    private val alternatives = mapOf(
        "a" to listOf("á", "à", "â", "ã", "ä"),
        "e" to listOf("é", "è", "ê", "ë"),
        "i" to listOf("í", "ì", "î", "ï"),
        "o" to listOf("ó", "ò", "ô", "õ", "ö"),
        "u" to listOf("ú", "ù", "û", "ü"),
        "c" to listOf("ç", "Ç"),
        "n" to listOf("ñ", "Ñ"),
        "s" to listOf("ß", "§")
    )

    /**
     * Direções em sentido horário, começando no topo:
     * cima, cima-direita, direita, baixo-direita, baixo, baixo-esquerda,
     * esquerda, cima-esquerda.
     *
     * Retorna null para movimentos curtos ou teclas sem alternativas.
     */
    fun resolve(
        key: String,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        minDistancePx: Float
    ): String? {
        val choices = alternatives[key.lowercase()] ?: return null
        val dx = endX - startX
        val dy = endY - startY
        if (hypot(dx.toDouble(), dy.toDouble()) < minDistancePx.toDouble()) return null

        // Ângulo normalizado para 8 setores, com zero apontando para cima.
        val angle = (atan2(dy, dx) + PI / 2.0 + 2.0 * PI) % (2.0 * PI)
        val direction = ((angle / (PI / 4.0)).roundToInt() % 8 + 8) % 8
        val choiceIndex = when (direction) {
            0 -> 0 // cima
            1, 2 -> 1 // direita
            3, 4 -> 2 // baixo
            5, 6 -> 3 // esquerda
            else -> 4 // diagonal superior esquerda
        }
        return choices.getOrNull(choiceIndex)
    }
}
