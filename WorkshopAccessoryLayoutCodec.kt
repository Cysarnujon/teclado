package com.meueditor.app

import org.json.JSONArray
import org.json.JSONObject

/** Painéis acessórios declarativos; arquivos nunca executam scripts ou código arbitrário. */
internal data class WorkshopAccessoryAction(val type: String, val value: String = "")
internal data class WorkshopAccessoryItem(
    val id: String, val label: String, val action: WorkshopAccessoryAction,
    val widthWeight: Float = 1f, val enabled: Boolean = true
)
internal data class WorkshopAccessoryRow(val id: String, val items: List<WorkshopAccessoryItem>)
internal data class WorkshopAccessoryLayout(
    val id: String, val name: String, val rows: List<WorkshopAccessoryRow>, val version: Int = 1
) {
    val itemCount: Int get() = rows.sumOf { it.items.size }
}

/** Codec próprio inspirado em layouts declarativos do Infinikey, com validação estrita. */
internal object WorkshopAccessoryLayoutCodec {
    const val FORMAT = "teclado-workshop-accessory-v1"
    const val MAX_JSON_LENGTH = 16_384
    const val MAX_ROWS = 4
    const val MAX_ITEMS = 20

    fun decode(raw: String): WorkshopAccessoryLayout {
        require(raw.length <= MAX_JSON_LENGTH) { "O painel excede o limite de 16 KB." }
        val root = JSONObject(raw)
        require(root.optString("format") == FORMAT) { "Formato de painel não reconhecido." }
        require(root.optInt("version", -1) == 1) { "Versão de painel não suportada." }
        val id = root.optString("id").trim()
        val name = root.optString("name").trim()
        require(id.matches(Regex("[a-z0-9][a-z0-9_-]{1,39}"))) { "Identificador de painel inválido." }
        require(name.isNotBlank() && name.length <= 40) { "O nome deve ter de 1 a 40 caracteres." }
        val rowsJson = root.optJSONArray("rows") ?: error("O painel precisa conter linhas.")
        require(rowsJson.length() in 1..MAX_ROWS) { "O painel deve conter de 1 a $MAX_ROWS linhas." }
        val rowIds = mutableSetOf<String>()
        val itemIds = mutableSetOf<String>()
        var totalItems = 0
        val rows = (0 until rowsJson.length()).map { rowIndex ->
            val rowJson = rowsJson.optJSONObject(rowIndex) ?: error("A linha ${rowIndex + 1} é inválida.")
            val rowId = rowJson.optString("id").trim()
            require(rowId.matches(Regex("[a-z0-9][a-z0-9_-]{1,39}")) && rowIds.add(rowId)) {
                "Identificador de linha inválido ou duplicado."
            }
            val itemsJson = rowJson.optJSONArray("items") ?: error("A linha '${rowId}' não contém itens.")
            require(itemsJson.length() in 1..8) { "Cada linha deve conter de 1 a 8 itens." }
            val items = (0 until itemsJson.length()).map { itemIndex ->
                val itemJson = itemsJson.optJSONObject(itemIndex) ?: error("Item inválido na linha '${rowId}'.")
                val itemId = itemJson.optString("id").trim()
                val label = itemJson.optString("label").trim()
                require(itemId.matches(Regex("[a-z0-9][a-z0-9_-]{1,39}")) && itemIds.add(itemId)) {
                    "Identificador de item inválido ou duplicado."
                }
                require(label.isNotBlank() && label.length <= 8 && !label.any { it.isISOControl() }) {
                    "O rótulo de cada item deve ter de 1 a 8 caracteres."
                }
                val actionJson = itemJson.optJSONObject("action") ?: error("O item '${itemId}' não possui uma ação.")
                val action = WorkshopAccessoryAction(actionJson.optString("type").trim(), actionJson.optString("value"))
                val actionError = WorkshopCustomKeyPolicy.validationError(label, WorkshopCustomKeyAction(action.type, action.value), emptySet())
                require(actionError == null) { actionError ?: "Ação inválida." }
                val width = itemJson.optDouble("width", 1.0).toFloat()
                require(width.isFinite() && width in 0.5f..3f) {
                    "A largura do item '${itemId}' deve estar entre 0,5 e 3."
                }
                WorkshopAccessoryItem(itemId, label, action, width, itemJson.optBoolean("enabled", true))
            }
            totalItems += items.size
            WorkshopAccessoryRow(rowId, items)
        }
        require(totalItems <= MAX_ITEMS) { "O painel excede o limite de $MAX_ITEMS itens." }
        return WorkshopAccessoryLayout(id, name, rows)
    }

    fun encode(layout: WorkshopAccessoryLayout): String {
        val rows = JSONArray()
        layout.rows.forEach { row ->
            val items = JSONArray()
            row.items.forEach { item ->
                items.put(JSONObject().put("id", item.id).put("label", item.label)
                    .put("action", JSONObject().put("type", item.action.type).put("value", item.action.value))
                    .put("width", item.widthWeight.toDouble()).put("enabled", item.enabled))
            }
            rows.put(JSONObject().put("id", row.id).put("items", items))
        }
        return JSONObject().put("format", FORMAT).put("version", 1).put("id", layout.id)
            .put("name", layout.name).put("rows", rows).toString()
    }

    fun builtInQuickActions() = WorkshopAccessoryLayout(
        "quick-actions", "Ações rápidas", listOf(
            WorkshopAccessoryRow("navigation", listOf(
                WorkshopAccessoryItem("cursor-left", "←", WorkshopAccessoryAction("cursor_left")),
                WorkshopAccessoryItem("cursor-right", "→", WorkshopAccessoryAction("cursor_right")),
                WorkshopAccessoryItem("select-all", "Tudo", WorkshopAccessoryAction("select_all"))
            )),
            WorkshopAccessoryRow("editing", listOf(
                WorkshopAccessoryItem("undo", "Desfazer", WorkshopAccessoryAction("undo")),
                WorkshopAccessoryItem("redo", "Refazer", WorkshopAccessoryAction("redo")),
                WorkshopAccessoryItem("paste", "Colar", WorkshopAccessoryAction("paste"))
            ))
        )
    )
}
