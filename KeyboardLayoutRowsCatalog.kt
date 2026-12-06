package com.meueditor.app

import java.util.Locale

/** Fonte única das linhas padrão usadas pelo teclado real e pela prévia do editor. */
internal object KeyboardLayoutRowsCatalog {
    fun defaults(
        layer: Int,
        keyboardLayout: String,
        keyboardLanguage: String,
        showAccentKey: Boolean,
        showLanguageKey: Boolean,
        numberRowEnabled: Boolean,
        shiftState: Int
    ): List<List<String>> {
        require(layer in 0..4) { "Unknown keyboard layer: $layer" }
        return KeyboardSymbolLayoutCatalog.rows(layer, showAccentKey, showLanguageKey) ?: run {
            val upper = shiftState > 0
            val letterRows = KeyboardLetterLayoutCatalog.rows(keyboardLayout)
            val extra = if (keyboardLanguage == "Espanhol") "ñ" else ""
            val l1 = letterRows[0].map { if (upper) it.uppercase(Locale.ROOT) else it }
            val l2Base = letterRows[1] + if (extra.isNotEmpty()) listOf(extra) else emptyList()
            val l2 = l2Base.map { if (upper) it.uppercase(Locale.ROOT) else it }
            val l3 = listOf(if (shiftState == 2) "⇪" else "⇧") +
                letterRows[2].map { if (upper) it.uppercase(Locale.ROOT) else it } + listOf("⌫")
            val l4 = listOf(
                "?123",
                if (showAccentKey) "áé" else "😀",
                if (showLanguageKey) "🌐" else ",",
                "ESPAÇO",
                ".",
                "↵"
            )
            val numberRow = if (numberRowEnabled) {
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
            } else {
                emptyList()
            }
            listOfNotNull(numberRow.takeIf { it.isNotEmpty() }, l1, l2, l3, l4)
        }
    }
}
