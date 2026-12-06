package com.meueditor.app

internal enum class WorkshopDiagnosticStatus {
    FUNCTIONING, ATTENTION, ERROR, FIXABLE
}

internal data class WorkshopDiagnosticCommand(
    val key: String,
    val label: String,
    val category: String,
    val hasAction: Boolean
)

internal data class WorkshopDiagnosticCategory(
    val name: String,
    val commandKeys: List<String>
)

internal data class WorkshopDiagnosticFinding(
    val code: String,
    val status: WorkshopDiagnosticStatus,
    val title: String,
    val description: String
)

internal data class WorkshopDiagnosticInput(
    val commands: List<WorkshopDiagnosticCommand>,
    val categories: List<WorkshopDiagnosticCategory>,
    val shortcutKeys: List<String>,
    val macros: Map<String, List<String>>,
    val theme: String,
    val validThemes: Set<String>,
    val sizeValues: Map<String, Int>,
    val invalidLayoutLayers: List<Int>,
    val invalidPaletteEntries: Int
)

/** Auditoria determinística das referências e configurações do Modo Oficina. */
internal object WorkshopDiagnosticsEngine {
    fun inspect(input: WorkshopDiagnosticInput): List<WorkshopDiagnosticFinding> {
        val findings = mutableListOf<WorkshopDiagnosticFinding>()
        val knownKeys = input.commands.map { it.key }.toSet()

        val missingActions = input.commands.filterNot { it.hasAction }
        if (missingActions.isNotEmpty()) findings += finding(
            "missing_actions", WorkshopDiagnosticStatus.ERROR,
            "Comandos sem ação",
            "${missingActions.size} comando(s) não possuem uma ação executável: " +
                missingActions.joinToString { it.label }
        )

        val duplicateKeys = input.commands.groupBy { it.key }.filterValues { it.size > 1 }.keys
        if (duplicateKeys.isNotEmpty()) findings += finding(
            "duplicate_keys", WorkshopDiagnosticStatus.ERROR,
            "Identificadores duplicados",
            "${duplicateKeys.size} identificador(es) aparecem mais de uma vez no catálogo."
        )

        val duplicateLabels = input.commands.groupBy { it.label.trim().lowercase() }
            .filter { it.key.isNotBlank() && it.value.size > 1 }.keys
        if (duplicateLabels.isNotEmpty()) findings += finding(
            "duplicate_labels", WorkshopDiagnosticStatus.ATTENTION,
            "Nomes de comandos repetidos",
            "${duplicateLabels.size} nome(s) aparecem em mais de um comando. Confira se são ações distintas."
        )

        val emptyCategories = input.categories.filter { it.commandKeys.isEmpty() }.map { it.name }
        if (emptyCategories.isNotEmpty()) findings += finding(
            "empty_categories", WorkshopDiagnosticStatus.ATTENTION,
            "Categorias vazias",
            "Categorias sem comandos: ${emptyCategories.joinToString()}."
        )

        val orphaned = input.shortcutKeys.distinct().filterNot { it in knownKeys }
        if (orphaned.isNotEmpty()) findings += finding(
            "orphan_shortcuts", WorkshopDiagnosticStatus.FIXABLE,
            "Atalhos sem correspondência",
            "${orphaned.size} atalho(s) apontam para comandos que não existem mais."
        )

        val missingMacroSteps = input.macros.flatMap { (name, steps) ->
            steps.filterNot { it in knownKeys }.map { step -> "$name → $step" }
        }
        if (missingMacroSteps.isNotEmpty()) findings += finding(
            "missing_macro_steps", WorkshopDiagnosticStatus.FIXABLE,
            "Etapas de macros inexistentes",
            "${missingMacroSteps.size} etapa(s) precisam ser revisadas: " +
                missingMacroSteps.take(5).joinToString()
        )

        if (input.theme !in input.validThemes) findings += finding(
            "invalid_theme", WorkshopDiagnosticStatus.FIXABLE,
            "Tema incompatível",
            "O tema salvo (${input.theme}) não pertence ao catálogo de temas disponíveis."
        )

        val invalidSizes = input.sizeValues.filterValues { !WorkshopDimensionPolicy.isValid(it) }.keys
        if (invalidSizes.isNotEmpty()) findings += finding(
            "invalid_dimensions", WorkshopDiagnosticStatus.FIXABLE,
            "Dimensões fora dos limites",
            "Há valores fora do intervalo seguro em: ${invalidSizes.joinToString()}."
        )

        if (input.invalidLayoutLayers.isNotEmpty()) findings += finding(
            "invalid_layouts", WorkshopDiagnosticStatus.FIXABLE,
            "Layouts salvos inválidos",
            "As camadas ${input.invalidLayoutLayers.joinToString()} possuem dados de layout que precisam ser revisados."
        )

        if (input.invalidPaletteEntries > 0) findings += finding(
            "invalid_palette", WorkshopDiagnosticStatus.FIXABLE,
            "Cores inválidas",
            "${input.invalidPaletteEntries} valor(es) de cor não puderam ser interpretados."
        )

        if (findings.isEmpty()) findings += finding(
            "healthy", WorkshopDiagnosticStatus.FUNCTIONING,
            "Verificações concluídas",
            "Nenhum problema foi encontrado nas referências e configurações verificadas."
        )
        return findings
    }

    private fun finding(
        code: String,
        status: WorkshopDiagnosticStatus,
        title: String,
        description: String
    ) = WorkshopDiagnosticFinding(code, status, title, description)
}
