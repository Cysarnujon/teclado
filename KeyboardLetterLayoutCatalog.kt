package com.meueditor.app

/** Disposições-base das letras; estados como maiúsculas e idioma são aplicados pelo serviço. */
internal object KeyboardLetterLayoutCatalog {
    fun rows(layout: String): List<List<String>> = when (layout) {
        "AZERTY" -> listOf(
            listOf("a", "z", "e", "r", "t", "y", "u", "i", "o", "p"),
            listOf("q", "s", "d", "f", "g", "h", "j", "k", "l", "m"),
            listOf("w", "x", "c", "v", "b", "n")
        )
        "QWERTZ" -> listOf(
            listOf("q", "w", "e", "r", "t", "z", "u", "i", "o", "p"),
            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
            listOf("y", "x", "c", "v", "b", "n", "m")
        )
        "DVORAK" -> listOf(
            listOf("p", "y", "f", "g", "c", "r", "l", "a", "o", "e"),
            listOf("a", "o", "e", "u", "i", "d", "h", "t", "n", "s"),
            listOf("q", "j", "k", "x", "b", "m", "w", "v", "z")
        )
        else -> listOf(
            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
            listOf("z", "x", "c", "v", "b", "n", "m")
        )
    }
}
