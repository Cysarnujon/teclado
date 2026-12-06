package com.meueditor.app

/** Resultado de cada etapa executada pelo Modo Oficina. */
internal data class WorkshopMacroStepResult(
    val index: Int,
    val commandKey: String,
    val status: Status,
    val message: String? = null
) {
    enum class Status { EXECUTED, MISSING, FAILED }
}

/** Relatório completo: nenhuma etapa inválida ou com erro é silenciosamente descartada. */
internal data class WorkshopMacroExecutionReport(
    val steps: List<WorkshopMacroStepResult>
) {
    val executedCount: Int get() = steps.count { it.status == WorkshopMacroStepResult.Status.EXECUTED }
    val missingCount: Int get() = steps.count { it.status == WorkshopMacroStepResult.Status.MISSING }
    val failedCount: Int get() = steps.count { it.status == WorkshopMacroStepResult.Status.FAILED }
    val isSuccessful: Boolean get() = steps.isNotEmpty() && missingCount == 0 && failedCount == 0

    fun toUserMessage(): String = steps.joinToString("\\n") { result ->
        val state = when (result.status) {
            WorkshopMacroStepResult.Status.EXECUTED -> "✓ Executada"
            WorkshopMacroStepResult.Status.MISSING -> "⚠ Comando não encontrado"
            WorkshopMacroStepResult.Status.FAILED -> "✕ Falhou"
        }
        "${result.index + 1}. $state — ${result.commandKey}" +
            (result.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
    }
}

/** Executor puro e testável. Executa estritamente na ordem recebida e registra cada falha. */
internal object WorkshopMacroEngine {
    fun execute(
        commandKeys: List<String>,
        actions: Map<String, () -> Unit>
    ): WorkshopMacroExecutionReport {
        val results = commandKeys.mapIndexed { index, key ->
            val action = actions[key]
            when {
                key.isBlank() || action == null -> WorkshopMacroStepResult(
                    index, key, WorkshopMacroStepResult.Status.MISSING,
                    "A etapa não referencia um comando disponível"
                )
                else -> try {
                    action()
                    WorkshopMacroStepResult(index, key, WorkshopMacroStepResult.Status.EXECUTED)
                } catch (error: Exception) {
                    WorkshopMacroStepResult(
                        index, key, WorkshopMacroStepResult.Status.FAILED,
                        error.message ?: error::class.java.simpleName
                    )
                }
            }
        }
        return WorkshopMacroExecutionReport(results)
    }
}
