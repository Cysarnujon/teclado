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
        val v = label.lowercase(Locale("pt", "BR")).replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
        return when {
            raw in setOf("Ω", "©", "®", "™", "€", "±", "≠", "≤", "≥", "≈", "∞", "→", "←", "★", "✓", "✖") -> "symbol"
            "todos os comandos" in v -> "all"
            "selecionar palavra" in v || "selecionar linha" in v || "selecionar início" in v || "selecionar inicio" in v || "selecionar fim" in v -> "select_text"
            "copiados" in v || "histórico" in v || "historico" in v -> "history"
            "título" in v || "titulo" in v || Regex("\\\\bh[1-6]\\\\b").containsMatchIn(v) -> "heading"
            "kanban" in v -> "kanban"
            "timeline" in v -> "timeline"
            "callout" in v || "nota" in v || "modelo" in v -> "note"
            "data e hora" in v || "data hoje" in v -> "datetime"
            "quebra de página" in v || "quebra de pagina" in v -> "page"
            "negrito" in v -> "bold"
            "itálico" in v || "italico" in v -> "italic"
            "sublinhado" in v -> "underline"
            "tachado" in v || "riscado" in v -> "strike"
            "selecionar tudo" in v -> "select_all"
            "copiar" in v -> "copy"
            "recortar" in v -> "cut"
            "colar" in v -> "paste"
            "desfazer" in v -> "undo"
            "refazer" in v -> "redo"
            "numerada" in v || "numeração" in v || "numeracao" in v -> "numbered"
            "lista" in v || "marcador" in v -> "list"
            "checklist" in v || "pendente" in v || "feita" in v || "andamento" in v -> "check"
            "recuo" in v -> "indent"
            "tamanho da fonte" in v || v == "tamanho" -> "font_size"
            "espaço" in v || "espaco" in v -> "spacing"
            "citação" in v || "citacao" in v -> "quote"
            "centralizar" in v || "centraliz" in v -> "center"
            "esquerda" in v -> "left"
            "direita" in v -> "right"
            "justificar" in v -> "justify"
            "fonte" in v || v == "fontes" -> "font"
            "limpar estilo" in v -> "clear"
            "sobrescrito" in v -> "sup"
            "subscrito" in v -> "sub"
            "maiúscula" in v || "maiuscula" in v -> "upper"
            "minúscula" in v || "minuscula" in v -> "lower"
            "destaque" in v -> "highlight"
            "código" in v || "codigo" in v -> "code"
            "imagem" in v || "foto" in v -> "image"
            "vídeo" in v || "video" in v -> "video"
            "áudio" in v || "audio" in v -> "audio"
            "arquivo" in v || "anexo" in v -> "attach"
            "link" in v || "hiperlink" in v -> "link"
            "tabela" in v -> "table"
            "calendário" in v || "calendario" in v -> "calendar"
            "equação" in v || "equacao" in v || "integral" in v || "bhaskara" in v -> "equation"
            "símbolo" in v || "simbolo" in v -> "symbol"
            "diagrama" in v || "mermaid" in v -> "diagram"
            "tag" in v -> "tag"
            "yaml" in v || "metadado" in v -> "metadata"
            "rodapé" in v || "rodape" in v -> "footnote"
            "quebra de página" in v || "quebra de pagina" in v -> "page"
            "comentário" in v || "comentario" in v -> "comment"
            "revisar" in v || "correção" in v || "correcao" in v -> "review"
            "ler texto" in v || "voz" in v -> "voice"
            "traduzir" in v -> "translate"
            "editar" in v -> "edit"
            "inteligência" in v || "inteligencia" in v || v == "ia" -> "ai"
            "copiados" in v || "histórico" in v || "historico" in v -> "history"
            "linha" in v || "separador" in v || "divisor" in v -> "divider"
            "inverter" in v || "alternar" in v || "trocar" in v || "converter" in v -> "swap"
            "contar" in v || "palavras" in v -> "count"
            "parar" in v -> "stop"
            "faixa" in v -> "ribbon"
            "ajustes" in v || "configura" in v -> "settings"
            "adicionar" in v -> "add"
            "buscar" in v -> "search"
            "próxima" in v || "proxima" in v -> "next"
            "cor" in v -> "palette"
            else -> "tool"
        }
    }
}
