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
            // Blocos do menu do Notion (base de dados, gráficos, avançados).
            v.contains("titulo alternante") -> "toggle_heading"
            v == "pagina" -> "page_doc"
            v.contains("link para a pagina") -> "link"
            v.contains("base de dados") -> "database"
            v.contains("visualizacao vinculada") -> "view_linked"
            v.contains("visualizacao em quadro") -> "view_board"
            v.contains("visualizacao em galeria") -> "view_gallery"
            v.contains("visualizacao em lista") -> "view_list"
            v.contains("visualizacao em mapa") -> "view_map"
            v.contains("linha do tempo") -> "timeline"
            v.contains("grafico de barras horizontais") -> "chart_bar_h"
            v.contains("grafico de barras") -> "chart_bar_v"
            v.contains("grafico de linhas") -> "chart_line"
            v.contains("grafico de rosca") -> "chart_donut"
            v.contains("grafico de numero") -> "chart_number"
            v == "indice" -> "toc"
            v == "botao" -> "button"
            v == "trilha" -> "breadcrumb"
            v == "guias" -> "tabs"
            v.contains("bloco sincronizado") -> "synced_block"
            v == "anotador" -> "annotator"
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

    // ----- Ícones Fluent dos comandos (identificação visual; função intacta).
    //
    // Code points extraídos do mapa da fonte convertida
    // (fluent-mapa.tsv da conversão das 11 bibliotecas): Fluent começa em
    // U+100000 (PUA-B) e entra no APK como assets/fonts/Fonte Fluent.ttf.
    // Par = (regular, filled); filled marca o comando ativo. Quase tudo é
    // tamanho 24; exceções onde a biblioteca não tem o par em 24 (só filled
    // ou só regular): strike, font_size, selection_count, list, indent e
    // outdent usam o 20 do lado que falta. Negrito/Sublinhado usam as
    // variantes localizadas pt- (letra N / S). Kind sem entrada ("unknown"
    // ou override personalizado fora do mapa) devolve null e a tela mantém
    // o visual atual.
    private val fluentIconCodes: Map<String, Pair<Int, Int>> = mapOf(
        "symbol" to (0x1046C2 to 0x1046C1), // symbols_24_regular / symbols_24_filled
        "all" to (0x100228 to 0x100227), // apps_list_detail_24_regular / apps_list_detail_24_filled
        "move_line_up" to (0x1006A6 to 0x1006A5), // arrow_up_24_regular / arrow_up_24_filled
        "move_line_down" to (0x100380 to 0x10037F), // arrow_down_24_regular / arrow_down_24_filled
        "title_case" to (0x104B87 to 0x104B86), // text_case_title_24_regular / text_case_title_24_filled
        "case_invert" to (0x104B93 to 0x104B92), // text_change_case_24_regular / text_change_case_24_filled
        "upper" to (0x104B8D to 0x104B8C), // text_case_uppercase_24_regular / text_case_uppercase_24_filled
        "lower" to (0x104B81 to 0x104B80), // text_case_lowercase_24_regular / text_case_lowercase_24_filled
        "select_all" to (0x103FB6 to 0x103FB5), // select_all_on_24_regular / select_all_on_24_filled
        "select_text" to (0x101822 to 0x101821), // cursor_24_regular / cursor_24_filled
        "copy" to (0x101774 to 0x101773), // copy_24_regular / copy_24_filled
        "cut" to (0x10184B to 0x10184A), // cut_24_regular / cut_24_filled
        "paste" to (0x101369 to 0x101368), // clipboard_paste_24_regular / clipboard_paste_24_filled
        "history" to (0x102801 to 0x102800), // history_24_regular / history_24_filled
        "bold" to (0x103BFB to 0x103BFA), // pt-text_bold_24_regular / pt-text_bold_24_filled
        "italic" to (0x104D3F to 0x104D3E), // text_italic_24_regular / text_italic_24_filled
        "underline" to (0x103C03 to 0x103C02), // pt-text_underline_24_regular / pt-text_underline_24_filled
        "strike" to (0x104E0A to 0x104E0B), // text_strikethrough_20_regular / text_strikethrough_24_filled
        "sup" to (0x104E17 to 0x104E16), // text_superscript_24_regular / text_superscript_24_filled
        "sub" to (0x104E11 to 0x104E10), // text_subscript_24_regular / text_subscript_24_filled
        "highlight" to (0x1027EF to 0x1027EE), // highlight_24_regular / highlight_24_filled
        "text_color" to (0x104BAD to 0x104BAC), // text_color_24_regular / text_color_24_filled
        "background_color" to (0x10347C to 0x10347B), // paint_bucket_24_regular / paint_bucket_24_filled
        "clear" to (0x104B99 to 0x104B98), // text_clear_formatting_24_regular / text_clear_formatting_24_filled
        "font_size" to (0x104C77 to 0x104C78), // text_font_size_20_regular / text_font_size_24_filled
        "font" to (0x104C6D to 0x104C6C), // text_font_24_regular / text_font_24_filled
        "heading" to (0x104CB0 to 0x104CAF), // text_header_1_24_regular / text_header_1_24_filled
        "code_inline" to (0x101504 to 0x101503), // code_24_regular / code_24_filled
        "code_block" to (0x10150D to 0x10150C), // code_block_24_regular / code_block_24_filled
        "list" to (0x104B2B to 0x104B2A), // text_bullet_list_ltr_20_regular / text_bullet_list_ltr_20_filled
        "greeting" to (0x1026E9 to 0x1026E8), // hand_wave_24_regular / hand_wave_24_filled
        "numbered" to (0x104D66 to 0x104D65), // text_number_list_ltr_24_regular / text_number_list_ltr_24_filled
        "task_pending" to (0x10120F to 0x10120E), // circle_24_regular / circle_24_filled
        "task_done" to (0x101132 to 0x101131), // checkmark_circle_24_regular / checkmark_circle_24_filled
        "task_progress" to (0x1013B8 to 0x1013B7), // clock_24_regular / clock_24_filled
        "task_cancelled" to (0x101B35 to 0x101B34), // dismiss_circle_24_regular / dismiss_circle_24_filled
        "task_deferred" to (0x100CD8 to 0x100CD7), // calendar_clock_24_regular / calendar_clock_24_filled
        "task_important" to (0x10296A to 0x102969), // important_24_regular / important_24_filled
        "task_question" to (0x103C5D to 0x103C5C), // question_circle_24_regular / question_circle_24_filled
        "indent" to (0x104D1E to 0x104D1C), // text_indent_increase_ltr_24_regular / text_indent_increase_ltr_20_filled
        "outdent" to (0x104CF6 to 0x104CF5), // text_indent_decrease_ltr_20_regular / text_indent_decrease_ltr_20_filled
        "spacing" to (0x104D47 to 0x104D46), // text_line_spacing_24_regular / text_line_spacing_24_filled
        "left" to (0x104AD7 to 0x104AD6), // text_align_left_24_regular / text_align_left_24_filled
        "center" to (0x104A9D to 0x104A9C), // text_align_center_24_regular / text_align_center_24_filled
        "right" to (0x104AE9 to 0x104AE8), // text_align_right_24_regular / text_align_right_24_filled
        "justify" to (0x104AB9 to 0x104AB8), // text_align_justify_24_regular / text_align_justify_24_filled
        "quote" to (0x104DEC to 0x104DEB), // text_quote_24_regular / text_quote_24_filled
        "line_break" to (0x1003C6 to 0x1003C5), // arrow_enter_left_24_regular / arrow_enter_left_24_filled
        "divider" to (0x102D02 to 0x102D01), // line_horizontal_1_24_regular / line_horizontal_1_24_filled
        "toggle" to (0x1011D7 to 0x1011D6), // chevron_down_up_24_regular / chevron_down_up_24_filled
        "columns" to (0x104BCA to 0x104BC9), // text_column_three_24_regular / text_column_three_24_filled
        "callout" to (0x101674 to 0x101673), // comment_note_24_regular / comment_note_24_filled
        "kanban" to (0x1008AE to 0x1008AD), // board_24_regular / board_24_filled
        "timeline" to (0x104F06 to 0x104F05), // timeline_24_regular / timeline_24_filled
        "calendar" to (0x100C3D to 0x100C3C), // calendar_24_regular / calendar_24_filled
        "selection_count" to (0x104D5F to 0x104D60), // text_number_format_20_regular / text_number_format_24_filled
        "count" to (0x1033A1 to 0x1033A0), // number_symbol_24_regular / number_symbol_24_filled
        "search" to (0x103F63 to 0x103F62), // search_24_regular / search_24_filled
        "voice" to (0x1030D9 to 0x1030D8), // mic_24_regular / mic_24_filled
        "stop" to (0x104622 to 0x104621), // stop_24_regular / stop_24_filled
        "comment" to (0x1015DE to 0x1015DD), // comment_24_regular / comment_24_filled
        "undo" to (0x100697 to 0x100696), // arrow_undo_24_regular / arrow_undo_24_filled
        "redo" to (0x1004FC to 0x1004FB), // arrow_redo_24_regular / arrow_redo_24_filled
        "spellcheck" to (0x104CA8 to 0x104CA7), // text_grammar_wand_24_regular / text_grammar_wand_24_filled
        "suggestions" to (0x102C99 to 0x102C98), // lightbulb_24_regular / lightbulb_24_filled
        "dictionary" to (0x1008D0 to 0x1008CF), // book_24_regular / book_24_filled
        "cursor_left" to (0x100495 to 0x100494), // arrow_left_24_regular / arrow_left_24_filled
        "cursor_right" to (0x10054C to 0x10054B), // arrow_right_24_regular / arrow_right_24_filled
        "cursor_up" to (0x1006A6 to 0x1006A5), // arrow_up_24_regular / arrow_up_24_filled
        "cursor_down" to (0x100380 to 0x10037F), // arrow_down_24_regular / arrow_down_24_filled
        "line_start" to (0x104AD7 to 0x104AD6), // text_align_left_24_regular / text_align_left_24_filled
        "line_end" to (0x104AE9 to 0x104AE8), // text_align_right_24_regular / text_align_right_24_filled
        "image" to (0x1028B2 to 0x1028B1), // image_24_regular / image_24_filled
        "video" to (0x10511B to 0x10511A), // video_24_regular / video_24_filled
        "audio" to (0x1043F8 to 0x1043F7), // speaker_2_24_regular / speaker_2_24_filled
        "attach" to (0x1006F6 to 0x1006F5), // attach_24_regular / attach_24_filled
        "bookmark" to (0x100987 to 0x100986), // bookmark_24_regular / bookmark_24_filled
        "table" to (0x10474A to 0x104749), // table_24_regular / table_24_filled
        "datetime" to (0x100CD8 to 0x100CD7), // calendar_clock_24_regular / calendar_clock_24_filled
        "date" to (0x100DF8 to 0x100DF7), // calendar_today_24_regular / calendar_today_24_filled
        "page" to (0x101D72 to 0x101D71), // document_page_break_24_regular / document_page_break_24_filled
        "equation" to (0x103054 to 0x103053), // math_format_linear_24_regular / math_format_linear_24_filled
        "diagram" to (0x102300 to 0x1022FF), // flow_24_regular / flow_24_filled
        "daily_note" to (0x1032B0 to 0x1032AF), // note_add_24_regular / note_add_24_filled
        "zettel" to (0x1032A5 to 0x1032A4), // note_24_regular / note_24_filled
        "meeting" to (0x10370B to 0x10370A), // people_team_24_regular / people_team_24_filled
        "hidden" to (0x1021AC to 0x1021AB), // eye_off_24_regular / eye_off_24_filled
        "database" to (0x101939 to 0x101938), // database_24_regular / database_24_filled
        "embed" to (0x101504 to 0x101503), // code_24_regular / code_24_filled
        "tag" to (0x10495A to 0x104959), // tag_24_regular / tag_24_filled
        "block_id" to (0x1033A1 to 0x1033A0), // number_symbol_24_regular / number_symbol_24_filled
        "metadata" to (0x102985 to 0x102984), // info_24_regular / info_24_filled
        "link" to (0x102D54 to 0x102D53), // link_24_regular / link_24_filled
        "footnote" to (0x104C82 to 0x104C81), // text_footnote_24_regular / text_footnote_24_filled
        "translate" to (0x104F93 to 0x104F92), // translate_24_regular / translate_24_filled
        "edit" to (0x101FA3 to 0x101FA2), // edit_24_regular / edit_24_filled
        "ai" to (0x10439C to 0x10439B), // sparkle_24_regular / sparkle_24_filled
        "ribbon" to (0x103541 to 0x103540), // panel_top_gallery_24_regular / panel_top_gallery_24_filled
        "settings" to (0x10402C to 0x10402B), // settings_24_regular / settings_24_filled
        "add" to (0x100040 to 0x10003F), // add_24_regular / add_24_filled
        "next" to (0x1011ED to 0x1011EC), // chevron_right_24_regular / chevron_right_24_filled
        "palette" to (0x10157A to 0x101579), // color_24_regular / color_24_filled
        "page_doc" to (0x101BA1 to 0x101BA0), // document_add_24_regular / document_add_24_filled
        "view_board" to (0x1008AE to 0x1008AD), // board_24_regular / board_24_filled
        "view_gallery" to (0x102650 to 0x10264F), // grid_24_regular / grid_24_filled
        "view_list" to (0x102DA6 to 0x102DA5), // list_bar_24_regular / list_bar_24_filled
        "view_map" to (0x10303C to 0x10303B), // map_24_regular / map_24_filled
        "view_linked" to (0x101959 to 0x101958), // database_link_24_regular / database_link_24_filled
        "chart_bar_v" to (0x101889 to 0x101888), // data_bar_vertical_24_regular / data_bar_vertical_24_filled
        "chart_bar_h" to (0x101881 to 0x101880), // data_bar_horizontal_24_regular / data_bar_horizontal_24_filled
        "chart_line" to (0x1018C7 to 0x1018C6), // data_line_24_regular / data_line_24_filled
        "chart_donut" to (0x1018D2 to 0x1018D1), // data_pie_24_regular / data_pie_24_filled
        "chart_number" to (0x1033A1 to 0x1033A0), // number_symbol_24_regular / number_symbol_24_filled
        "toc" to (0x101BE3 to 0x101BE2), // document_bullet_list_24_regular / document_bullet_list_24_filled
        "button" to (0x103D19 to 0x103D18), // rectangle_landscape_24_regular / rectangle_landscape_24_filled
        "breadcrumb" to (0x102820 to 0x10281F), // home_24_regular / home_24_filled
        "tabs" to (0x1046D4 to 0x1046D3), // tab_24_regular / tab_24_filled
        "synced_block" to (0x10060F to 0x10060E), // arrow_sync_24_regular / arrow_sync_24_filled
        "toggle_heading" to (0x104F2A to 0x104F29), // toggle_left_24_regular / toggle_left_24_filled
        "annotator" to (0x1035A8 to 0x1035A7), // pen_24_regular / pen_24_filled
    )

    /** Code point Fluent do kind (regular ou filled se ativo); null sem ícone. */
    fun fluentIconCode(kind: String, active: Boolean = false): Int? =
        fluentIconCodes[kind]?.let { if (active) it.second else it.first }

    /** Quantos kinds têm ícone Fluent (para teste/diagnóstico). */
    val fluentIconKindCount: Int get() = fluentIconCodes.size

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

    // Abas com os nomes da faixa do Word mobile (fotos de Fernando).
    // Mapeamento das categorias internas (nenhum comando removido):
    // Página Inicial = texto + parágrafo; Inserir = inserir + blocos
    // (callouts/quadros entram no texto); Desenhar = conexões (notas,
    // modelos e consultas visuais); Layout = markdown (estrutura do
    // documento); Revisão = revisão; Exibir = referências (citações e
    // modelos). Cada categoria interna aparece exatamente uma vez.
    val wordTabs: List<WordTab> = listOf(
        WordTab("inicio", "Página Inicial", listOf("texto", "paragrafo")),
        WordTab("inserir", "Inserir", listOf("inserir", "blocos")),
        WordTab("desenhar", "Desenhar", listOf("conexoes")),
        WordTab("layout", "Layout", listOf("markdown")),
        WordTab("revisao", "Revisão", listOf("revisao")),
        WordTab("exibir", "Exibir", listOf("referencias")),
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
