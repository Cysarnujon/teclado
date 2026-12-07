package com.meueditor.app

/** Limites únicos para dimensões ajustáveis do Modo Oficina. */
internal object WorkshopDimensionPolicy {
    const val MIN_PERCENT = 50
    const val MAX_PERCENT = 180
    const val DEFAULT_PERCENT = 100

    fun normalize(value: Int): Int = value.coerceIn(MIN_PERCENT, MAX_PERCENT)
    fun isValid(value: Int): Boolean = value in MIN_PERCENT..MAX_PERCENT
}


/** Limites para dimensões individuais dos botões da barra horizontal. */
internal object WorkshopToolbarItemSizePolicy {
    fun widthPercent(value: Int): Int = value.coerceIn(50, 200)
    fun heightPercent(value: Int): Int = value.coerceIn(50, 180)
}
