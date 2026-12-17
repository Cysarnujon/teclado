package com.meueditor.app

import java.text.Normalizer
import java.util.Locale

/** Regras puras para nomes, categorias e ícones dos comandos da faixa. */
internal object RibbonCommandCatalog {
    fun categoryLabel(categoryId: String): String = when (categoryId) {
        "texto" -> "Texto"
        "paragrafo" -> "Parágrafo"
        "blocos" -> "Blocos"
        "inserir" -> "Inserir"
        "conexoes" -> "Conexões"
        "markdown" -> "Markdown"
        "referencias" -> "Referências"
        "revisao" -> "Revisão"
        else -> "Texto"
    }

    fun dedupKey(label: String): String {
        val raw = label.trim()
        val withoutDecoration = raw.replace(Regex("^[^\\p{L}\\p{N}]+"), "").trim()
        val candidate = if (withoutDecoration.isBlank()) raw else withoutDecoration
        return Normalizer.normalize(candidate.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("\\s+"), " ").trim()
            .ifBlank { raw }
    }

    fun iconKind(label: String): String {
        val raw = label.trim()
        val v = dedupKey(raw)
        return when {
            raw in setOf("Ω", "©", "®", "™", "€", "±", "≠", "≤", "≥", "≈", "∞", "→", "←", "★", "✓", "✖") -> "symbol"
            v == "todos os comandos" -> "all"
            v.contains("mover linha para cima") -> "move_line_up"
            v.contains("mover linha para baixo") -> "move_line_down"
            v.contains("primeira maiuscula") || v.contains("capitalizar") -> "title_case"
            v == "inverter" || v.contains("inverter maiusculas") -> "case_invert"
            v.contains("maiusculas") -> "upper"
            v.contains("minusculas") -> "lower"
            v.contains("selecionar tudo") -> "select_all"
            v.contains("selecionar palavra") || v.contains("selecionar linha") || v.contains("selecionar inicio") || v.contains("selecionar fim") -> "select_text"
            v.contains("copiar") -> "copy"
            v.contains("recortar") -> "cut"
            v.contains("colar") -> "paste"
            v.contains("copiados") -> "copy"
            v.contains("historico") -> "history"
            v.contains("negrito") -> "bold"
            v.contains("italico") -> "italic"
            v.contains("sublinhado") -> "underline"
            v.contains("tachado") || v.contains("riscado") -> "strike"
            v.contains("sobrescrito") -> "sup"
            v.contains("subscrito") -> "sub"
            v.contains("destaque") || v.contains("realce") -> "highlight"
            v.contains("cor da letra") || v.contains("cor do texto") -> "text_color"
            v.contains("cor de fundo") || v.contains("fundo") -> "background_color"
            v.contains("limpar estilo") || v == "texto normal" -> "clear"
            v.contains("tamanho da fonte") || v == "tamanho" -> "font_size"
            v == "fontes" || v.contains("familia tipografica") || v == "sans serif" || v == "serifada" || v == "monoespacada" || v == "condensada" || v == "cursiva" || v == "casual" || v == "leve" || v == "media" || v == "preta" -> "font"
            v.contains("titulo") || Regex("\\bh[1-6]\\b").containsMatchIn(v) -> "heading"
            v.contains("codigo inline") -> "code_inline"
            v.contains("bloco codigo") || v == "codigo" -> "code_block"
            v.contains("virar lista") -> "list"
            v.contains("saudacao formal") -> "greeting"
            v.contains("numerada") || v.contains("numeracao") -> "numbered"
            v.contains("marcador") || v.contains("lista com") || v == "lista" -> "list"
            v.contains("pendente") -> "task_pending"
            v.contains("feita") || v.contains("concluida") -> "task_done"
            v.contains("andamento") -> "task_progress"
            v.contains("cancelada") -> "task_cancelled"
            v.contains("adiada") -> "task_deferred"
            v.contains("importante") -> "task_important"
            v.contains("duvida") -> "task_question"
            v.contains("aumentar recuo") -> "indent"
            v.contains("diminuir recuo") -> "outdent"
            v.contains("espacamento") || v.contains("espaco entre") -> "spacing"
            v.contains("alinhar a esquerda") -> "left"
            v.contains("centralizar") -> "center"
            v.contains("alinhar a direita") -> "right"
            v.contains("justificar") -> "justify"
            v.contains("citacao") -> "quote"
            v.contains("nova linha") || v.contains("quebra de linha") -> "line_break"
            v.contains("divisor") || v.contains("separador") -> "divider"
            v.contains("secao") || v.contains("toggle") || v.contains("recolhivel") -> "toggle"
            v.contains("colunas") -> "columns"
            v.contains("callout") || v.startsWith("nota ") || v == "nota" || v.contains("modelo") -> "callout"
            v.contains("kanban") -> "kanban"
            v.contains("timeline") -> "timeline"
            v.contains("calendario") -> "calendar"
            v.contains("contar selecao") -> "selection_count"
            v.contains("contar palavras") || v.contains("palavras") -> "count"
            v.contains("localizar") || v.contains("buscar") || v.contains("substituir") -> "search"
            v.contains("ler em voz") || v.contains("ler texto") || v == "voz" -> "voice"
            v.contains("parar leitura") || v == "parar" -> "stop"
            v.contains("comentario") -> "comment"
            v == "desfazer" -> "undo"
            v == "refazer" -> "redo"
            v.contains("revisar palavra") || v.contains("correcao") -> "spellcheck"
            v.contains("atualizar sugestoes") || v.contains("sugestoes") -> "suggestions"
            v.contains("dicionario") -> "dictionary"
            v.contains("cursor a esquerda") -> "cursor_left"
            v.contains("cursor a direita") -> "cursor_right"
            v.contains("cursor acima") -> "cursor_up"
            v.contains("cursor abaixo") -> "cursor_down"
            v.contains("inicio da linha") -> "line_start"
            v.contains("fim da linha") -> "line_end"
            v.contains("imagem") || v.contains("foto") -> "image"
            v.contains("video") -> "video"
            v.contains("audio") -> "audio"
            v.contains("arquivo") || v.contains("anexo") -> "attach"
            v.contains("marcador da web") || v.contains("favorito") -> "bookmark"
            v.contains("tabela") -> "table"
            v.contains("data e hora") -> "datetime"
            v.contains("data hoje") || v == "hoje" -> "date"
            v.contains("quebra de pagina") -> "page"
            v.contains("equacao") || v.contains("integral") || v.contains("bhaskara") -> "equation"
            v.contains("simbolo") -> "symbol"
            v.contains("mermaid") || v.contains("diagrama") || v.contains("fluxo") -> "diagram"
            v.contains("nota diaria") -> "daily_note"
            v.contains("zettel") -> "zettel"
            v.contains("ata reuniao") -> "meeting"
            v.contains("oculto") -> "hidden"
            v.contains("dataview") -> "database"
            v.contains("embed") -> "embed"
            v.contains("tag") -> "tag"
            v.contains("bloco") && v.contains("id") || v == "id bloco" -> "block_id"
            v.contains("yaml") || v.contains("metadado") -> "metadata"
            v.contains("nota") || v.contains("link") || v.contains("hiperlink") -> "link"
            v.contains("rodape") -> "footnote"
            v.contains("traduzir") -> "translate"
            v.contains("editar") -> "edit"
            v.contains("inteligencia") || v == "ia" -> "ai"
            v.contains("faixa") -> "ribbon"
            v.contains("ajustes") || v.contains("configura") -> "settings"
            v.contains("adicionar") -> "add"
            v.contains("proxima") -> "next"
            v.contains("cor") -> "palette"
            else -> "unknown"
        }
    }

    /**
     * Indica se uma ação substituiu o conteúdo do dropdown, comparando o
     * instante antes/depois dela: título diferente, primeiro filho do grid
     * trocado (outra instância) ou contagem de filhos diferente. Ações
     * puramente textuais não alteram nenhum dos três sinais.
     */
    fun replacedDropdownContent(
        titleBefore: String,
        titleAfter: String,
        firstChildBefore: Any?,
        firstChildAfter: Any?,
        childCountBefore: Int,
        childCountAfter: Int
    ): Boolean =
        titleBefore != titleAfter ||
            firstChildBefore !== firstChildAfter ||
            childCountBefore != childCountAfter

    /**
     * Abas da Faixa expandida (visual estilo Word), mapeadas para os ids
     * internos atuais das categorias — nenhum id ou chave de comando muda.
     * Sem abas fictícias: só entram abas exibidas com comandos reais atrás.
     */
    data class WordTab(val id: String, val label: String, val categoryIds: List<String>)

    val wordTabs: List<WordTab> = listOf(
        WordTab("inicio", "Página Inicial", listOf("texto", "paragrafo")),
        WordTab("inserir", "Inserir", listOf("inserir")),
        WordTab("blocos", "Blocos prontos", listOf("blocos")),
        WordTab("conexoes", "Links e notas", listOf("conexoes")),
        WordTab("documentos", "Documentos e citações", listOf("markdown", "referencias")),
        WordTab("revisao", "Revisão e ajuda", listOf("revisao")),
    )

    fun wordTabForCategory(categoryId: String): WordTab =
        wordTabs.firstOrNull { categoryId in it.categoryIds } ?: wordTabs.first()

    fun wordTabLabel(categoryId: String): String = wordTabForCategory(categoryId).label

    // ----- Comandos atribuíveis a direções/ao segurar (valor persistido com sentinela).

    /** Valor de um slot: texto digitado pelo dono, comando da Faixa ou tecla especial (Esc/Tab). */
    sealed class ShortcutValue {
        data class Texto(val text: String) : ShortcutValue()
        data class Comando(val id: String) : ShortcutValue()
        data class Key(val keyCode: Int) : ShortcutValue()
    }

    /** Prefixo em Private Use Area: texto comum digitado nunca colide. */
    const val COMMAND_SENTINEL_PREFIX = "\uE000cmd:"

    /** Prefixo (mesma família PUA) dos valores sintéticos de tecla especial (Esc/Tab). */
    const val KEY_SENTINEL_PREFIX = "\uE000key:"

    fun encodeCommandValue(id: String): String = COMMAND_SENTINEL_PREFIX + id

    fun encodeKeyValue(keyCode: Int): String = KEY_SENTINEL_PREFIX + keyCode.toString()

    fun resolveShortcutValue(value: String): ShortcutValue = when {
        value.startsWith(COMMAND_SENTINEL_PREFIX) ->
            ShortcutValue.Comando(value.removePrefix(COMMAND_SENTINEL_PREFIX))
        value.startsWith(KEY_SENTINEL_PREFIX) ->
            ShortcutValue.Key(value.removePrefix(KEY_SENTINEL_PREFIX).toIntOrNull() ?: -1)
        else -> ShortcutValue.Texto(value)
    }

    /** ID estável do comando: categoria interna + grupo (sem sufixo ▾) + rótulo atual. */
    fun commandId(categoryId: String, groupTitle: String, label: String): String =
        "$categoryId|${groupTitle.replace(" ▾", "").trim()}|${label.trim()}"

    /** Glifo curto (1-2 caracteres) desenhado na direção/popup para um rótulo de comando. */
    fun shortGlyphFor(label: String): String {
        val cleaned = label.dropWhile { !it.isLetterOrDigit() }.trim()
        return when {
            cleaned.startsWith("Copiados") -> "📋"
            cleaned.startsWith("Copiar") -> "📋"
            cleaned.startsWith("Colar") -> "📄"
            cleaned.startsWith("Recortar") -> "✂️"
            cleaned.startsWith("Desfazer") -> "↩"
            cleaned.startsWith("Refazer") -> "↪"
            cleaned.startsWith("Selecionar") -> "☑"
            cleaned.startsWith("Localizar") -> "🔍"
            cleaned.startsWith("Voz") -> "🎤"
            cleaned.startsWith("Traduzir") -> "🌐"
            cleaned == "IA" || cleaned.startsWith("IA ") -> "✨"
            cleaned.startsWith("Limpar") -> "×"
            cleaned.startsWith("Salvar") -> "💾"
            cleaned.startsWith("Imprimir") -> "🖨"
            cleaned.startsWith("Novo") -> "＋"
            cleaned.startsWith("Abrir") -> "📂"
            cleaned.startsWith("Fechar") -> "✕"
            cleaned.startsWith("Negrito") -> "B"
            cleaned.startsWith("Itálico") -> "I"
            cleaned.startsWith("Sublinhado") -> "U"
            cleaned.startsWith("Tachado") || cleaned.startsWith("Riscado") -> "S\u0336"
            cleaned.contains("Cor da letra") -> "A"
            cleaned.contains("Cor de fundo") -> "◼"
            cleaned.startsWith("Realce") -> "🖍"
            cleaned.isBlank() -> "•"
            else -> cleaned.split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "•" }
        }
    }

    /** Glifo exibido para um valor salvo: curto do comando (fallback •), Esc/Tab ou o próprio texto. */
    fun displayGlyphForValue(value: String, glyphsById: Map<String, String>): String =
        when (val resolved = resolveShortcutValue(value)) {
            is ShortcutValue.Comando -> glyphsById[resolved.id] ?: "•"
            is ShortcutValue.Key -> when (resolved.keyCode) {
                android.view.KeyEvent.KEYCODE_ESCAPE -> "Esc"
                android.view.KeyEvent.KEYCODE_TAB -> "→|"
                else -> "•"
            }
            is ShortcutValue.Texto -> resolved.text
        }
}
