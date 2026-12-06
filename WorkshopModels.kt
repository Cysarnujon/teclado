package com.meueditor.app

/**
 * Estrutura de uma área ajustável no Modo Oficina.
 * Mantém os identificadores persistidos e os textos apresentados na interface.
 */
internal data class WorkshopSizeComponent(
    val key: String,
    val label: String,
    val description: String
)

/** Catálogo estático das áreas que podem ter largura e altura ajustadas. */
internal object WorkshopCatalog {
    val sizeComponents = listOf(
        WorkshopSizeComponent("toolbar", "Barra horizontal", "Barra real de comandos da categoria selecionada"),
        WorkshopSizeComponent("access", "Teclas de acesso", "Linha real de sugestões e atalhos"),
        WorkshopSizeComponent("keyboard", "Teclado", "Layout atual de letras, números ou símbolos"),
        WorkshopSizeComponent("tabs", "Seletor de categorias", "Botão de categoria e lista vertical da Faixa")
    )
}
