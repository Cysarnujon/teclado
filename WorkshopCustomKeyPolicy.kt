package com.meueditor.app

/** Ação segura associada a uma tecla criada pelo usuário no Modo Oficina. */
internal data class WorkshopCustomKeyAction(
    val type: String,
    val value: String = ""
)

/** Validação pura das teclas personalizadas; não executa código arbitrário. */
internal object WorkshopCustomKeyPolicy {
    val supportedTypes = setOf(
        "insert_text", "space", "backspace", "enter", "shift",
        "layer", "cursor_left", "cursor_right", "macro",
        "key_ctrl", "key_alt", "key_tab", "key_esc",
        "key_arrow_up", "key_arrow_down", "key_arrow_left", "key_arrow_right",
        "key_home", "key_end", "key_delete", "key_insert",
        "key_page_up", "key_page_down"
    )

    /** Tipos que não utilizam valor adicional. */
    val noValueTypes = setOf(
        "space", "backspace", "enter", "shift", "cursor_left", "cursor_right",
        "key_ctrl", "key_alt", "key_tab", "key_esc",
        "key_arrow_up", "key_arrow_down", "key_arrow_left", "key_arrow_right",
        "key_home", "key_end", "key_delete", "key_insert",
        "key_page_up", "key_page_down"
    )

    fun normalizeLabel(label: String): String = label.trim()

    fun validationError(
        label: String,
        action: WorkshopCustomKeyAction,
        existingKeys: Set<String>
    ): String? {
        val normalized = normalizeLabel(label)
        if (normalized.isBlank()) return "Informe um rótulo para a tecla."
        if (normalized.length > 12) return "O rótulo pode ter no máximo 12 caracteres."
        if (normalized.any { it.isWhitespace() }) {
            return "O rótulo não pode conter espaços ou quebras de linha."
        }
        if (existingKeys.any { it.equals(normalized, ignoreCase = true) }) {
            return "Já existe uma tecla com esse rótulo."
        }
        if (reservedKeys.any { it.equals(normalized, ignoreCase = true) }) return "Esse rótulo é reservado pelo teclado."
        if (action.type !in supportedTypes) return "Ação não reconhecida."
        when (action.type) {
            "insert_text" -> if (action.value.isBlank() || action.value.length > 120)
                return "Informe um texto de 1 a 120 caracteres."
            "layer" -> if (action.value.toIntOrNull()?.let { it in 0..4 } != true)
                return "Escolha uma camada entre 0 e 4."
            "macro" -> if (action.value.isBlank() || action.value.length > 64)
                return "Informe o nome de uma macro válida."
            else -> if (action.type !in noValueTypes && action.value.isNotEmpty()) {
                return "Esta ação não utiliza um valor adicional."
            }
        }
        return null
    }

    private val reservedKeys = setOf(
        "⇧", "⇪", "⌫", "?123", "123", "1234", "!?#", "SHIFT",
        "ABC", "áé", "🌐", "😀", "↵", "ESPAÇO", "=\\<"
    )
}
