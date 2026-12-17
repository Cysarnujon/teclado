package com.meueditor.app

/** Identificadores das teclas tratadas visualmente como especiais no teclado. */
internal object KeyboardKeyCatalog {
    val specialKeys = setOf(
        "⇧", "⇪", "⌫", "?123", "123", "1234", "!?#", "SHIFT", "ABC", "CTRL", "FN",
        "áé", "🌐", "😀", "↵", "=\\<", "÷", "×", "−", "+", "%"
    )

    /**
     * Teclas de acesso (alternância de camada/modo e ações de controle).
     * Todas compartilham o mesmo peso nas camadas 0-3, em qualquer fileira.
     */
    val accessKeys = setOf(
        "⇧", "⇪", "SHIFT", "⌫", "?123", "123", "1234", "!?#", "ABC", "CTRL", "FN",
        "áé", "😀", "🌐", "=\\<", "↵"
    )

    const val NORMAL_WEIGHT = 1f
    const val ACCESS_WEIGHT = 1.45f
    const val SPACE_WEIGHT = 3.6f

    /**
     * Peso de largura por papel da tecla, independente da fileira.
     * Camadas 0-3: espaço é o mais largo, acesso é intermediário, o resto é igual.
     * Camada 4 é a exceção intencional (grade de calculadora): operadores
     * estreitos e iguais, dígitos iguais entre si, "0" mais largo.
     * Percentuais individuais da Oficina são aplicados depois, sobre este peso.
     */
    fun weightFor(key: String, layer: Int): Float = when {
        layer == 4 -> when (key) {
            "+", "−", "×", "÷" -> 0.55f
            "1", "2", "3", "4", "5", "6", "7", "8", "9" -> 1.35f
            "0" -> 1.92f
            "%", "⌫", "ESPAÇO" -> 0.75f
            else -> 0.85f
        }
        key == "ESPAÇO" -> SPACE_WEIGHT
        key in accessKeys -> ACCESS_WEIGHT
        else -> NORMAL_WEIGHT
    }
}
