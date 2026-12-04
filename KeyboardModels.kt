package com.meueditor.app

/**
 * Modelos compartilhados da interface do Teclado Barra Pro.
 * Mantidos fora do serviço para reduzir o tamanho de MainActivity.kt.
 */
data class FontStyle(
    val name: String,
    val category: String,
    val transform: (String) -> String
)

data class OpenFontFamily(
    val name: String,
    val asset: String,
    val category: String
)

data class ToolGroup(
    val title: String,
    val items: List<Pair<String, () -> Unit>>
)

data class FuncTab(
    val id: String,
    val name: String,
    val quickBtns: List<Pair<String, () -> Unit>>,
    val groups: List<ToolGroup>
)

/** Item de comando da barra de ferramentas e das categorias. */
data class ToolbarActionItem(
    val key: String,
    val label: String,
    val action: () -> Unit,
    val kind: String = "normal"
)


/** Opções estáticas de idioma e disposição do teclado. */
internal object KeyboardLayoutCatalog {
    val layouts = listOf("QWERTY", "AZERTY", "QWERTZ", "DVORAK")
    val languages = listOf("Português", "Espanhol", "Inglês")
}
