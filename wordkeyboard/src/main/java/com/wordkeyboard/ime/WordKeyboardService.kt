package com.wordkeyboard.ime

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import android.view.textservice.SuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class WordKeyboardService : InputMethodService(), SpellCheckerSession.SpellCheckerSessionListener {
    private lateinit var root: LinearLayout
    private lateinit var inlineBar: LinearLayout
    private lateinit var inlineLabel: TextView
    private lateinit var fieldA: TextView
    private lateinit var fieldB: TextView
    private lateinit var actionButton: Button
    private lateinit var panel: LinearLayout
    private lateinit var panelTitle: TextView
    private lateinit var panelGrid: LinearLayout
    private lateinit var contextScroll: HorizontalScrollView
    private lateinit var contextBar: LinearLayout
    private lateinit var toolbarHeader: LinearLayout
    private lateinit var tabsBar: LinearLayout
    private lateinit var toolsRow: LinearLayout
    private lateinit var keys: LinearLayout
    private lateinit var suggestionBar: LinearLayout
    private var spellSession: SpellCheckerSession? = null
    private var lastQueriedWord = ""
    private var systemSuggestions: List<String> = emptyList()
    private var lastCorrection: Pair<String, String>? = null
    private val learnedWords = linkedMapOf<String, Int>()
    private val dictionary = listOf(
        "não","que","para","com","uma","por","mais","como","mas","foi","são","está","estão","você","vocês","também","já","só","até","então","ainda","agora","aqui","onde","quando","porque","isso","muito","bem","bom","boa","ótimo","tudo","todos","nada","ninguém","sempre","nunca","antes","depois","sobre","entre","assim","mesmo","melhor","maior","menor","tempo","forma","coisa","olá","oi","dia","tarde","noite","obrigado","obrigada","favor","desculpa","beleza","certo","verdade","fazer","fazendo","feito","pode","posso","quero","queria","preciso","tenho","tem","estou","estamos","sou","ser","vou","vai","vamos","ver","falar","dizer","saber","sei","ficar","deixar","olhar","mandar","enviar","receber","abrir","fechar","salvar","editar","criar","baixar","instalar","funciona","conseguir","consigo","ajudar","entender","lembrar","pensar","acho","esperar","chegar","voltar","sair","trabalho","projeto","documento","arquivo","pasta","texto","mensagem","nota","código","aplicativo","sistema","teclado","tela","botão","barra","ferramenta","recurso","versão","atualização","ajuste","configuração","android","celular","telefone","computador","internet","página","seção","título","lista","tabela","coluna","linha","imagem","áudio","vídeo","link","endereço","nome","empresa","pessoa","família","casa","hoje","amanhã","ontem","semana","mês","ano","hora","minuto","segunda","terça","quarta","quinta","sexta","sábado","domingo","reunião","relatório","apresentação","contrato","proposta","orçamento","valor","preço","pagamento","conta","banco","cartão","número","senha","informação","atenção","dúvida","problema","solução","exemplo","resultado","teste","erro","correto","errado","rápido","fácil","difícil","novo","nova","grande","pequeno","primeiro","segundo","último","próximo","café","água","almoço","jantar","saúde","sucesso","mensagem","trabalho","obrigado","obrigada"
    )
    private val abbreviations = mapOf(
        "vc" to "você", "vcs" to "vocês", "pq" to "porque", "tbm" to "também",
        "tb" to "também", "obg" to "obrigado", "obgd" to "obrigado", "blz" to "beleza",
        "msg" to "mensagem", "hj" to "hoje", "qtd" to "quantidade", "q" to "que",
        "n" to "não", "td" to "tudo", "cmg" to "comigo", "ctg" to "contigo",
        "mds" to "meu Deus", "pfv" to "por favor", "pf" to "por favor", "msm" to "mesmo",
        "dps" to "depois", "agr" to "agora", "aq" to "aqui", "att" to "atenciosamente",
        "abs" to "abraços", "vdd" to "verdade", "nd" to "nada", "p" to "para"
    )
    private val nextWords = mutableMapOf(
        "bom" to mutableListOf("dia","trabalho","fim","saber"),
        "boa" to mutableListOf("tarde","noite","sorte","ideia"),
        "tudo" to mutableListOf("bem","certo","ótimo","pronto"),
        "muito" to mutableListOf("obrigado","obrigada","bom","bem"),
        "por" to mutableListOf("favor","isso","aqui"),
        "até" to mutableListOf("amanhã","logo","mais"),
        "com" to mutableListOf("certeza","você","isso"),
        "como" to mutableListOf("vai","está","fazer"),
        "estou" to mutableListOf("bem","indo","aqui"),
        "obrigado" to mutableListOf("pelo","pela","por"),
        "não" to mutableListOf("sei","tenho","posso"),
        "eu" to mutableListOf("acho","quero","preciso"),
        "você" to mutableListOf("pode","está","vai")
    )

    private var activeTab = "pagina_inicial"
    private var openGroup = ""
    private var selectMode = true
    private var richHost = false
    private var lastSelection = false
    private var layer = 0
    private var shift = 1
    private var mode = "none"
    private val search = StringBuilder()
    private val find = StringBuilder()
    private val replace = StringBuilder()
    private val repeatHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null

    private data class Group(val title:String,val items:List<Pair<String,()->Unit>>)
    private data class Tab(val id:String,val label:String,val quick:List<Pair<String,()->Unit>>,val groups:List<Group>)

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale("pt","BR")
        }
        getSharedPreferences("word_keyboard_prefs", Context.MODE_PRIVATE)
            .getStringSet("learned_words", emptySet())?.forEach { learnedWords[it] = 5 }
        try {
            val manager = getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
            spellSession = manager?.newSpellCheckerSession(null, Locale("pt", "BR"), this, false)
        } catch (_: Exception) { }
    }
    override fun onDestroy() {
        repeatHandler.removeCallbacksAndMessages(null)
        tts?.shutdown()
        try { spellSession?.close() } catch (_: Exception) { }
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        root = LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(243,246,250))
            layoutParams=ViewGroup.LayoutParams(-1,-2)
        }
        inlineBar=LinearLayout(this).apply { orientation=0; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(6),dp(4),dp(6),dp(4)); setBackgroundColor(Color.rgb(219,234,254)); visibility=View.GONE }
        inlineLabel=label("",11f)
        fieldA=label("Digite...",12f).apply { setPadding(dp(7),dp(5),dp(7),dp(5)); setBackgroundColor(Color.WHITE); layoutParams=LinearLayout.LayoutParams(0,-2,1f) }
        fieldB=label("Substituir...",12f).apply { setPadding(dp(7),dp(5),dp(7),dp(5)); setBackgroundColor(Color.WHITE); layoutParams=LinearLayout.LayoutParams(0,-2,1f); visibility=View.GONE }
        actionButton=barButton("Trocar","#2563EB"){ executeReplace() }
        inlineBar.addView(inlineLabel); inlineBar.addView(fieldA); inlineBar.addView(fieldB); inlineBar.addView(actionButton); inlineBar.addView(barButton("✕","#7F1D1D"){ closeMode() })
        root.addView(inlineBar)

        // Cabeçalho nativo inspirado na faixa superior do Word Mobile.
        toolbarHeader=LinearLayout(this).apply {
            orientation=0; gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(8),dp(4),dp(6),dp(4)); setBackgroundColor(Color.rgb(24,90,189))
        }
        val brandMark=TextView(this).apply {
            text="W"; textSize=14f; gravity=Gravity.CENTER
            setTextColor(Color.rgb(24,90,189)); setTypeface(null,Typeface.BOLD)
            background=GradientDrawable().apply { setColor(Color.WHITE); cornerRadius=dp(5).toFloat() }
            layoutParams=LinearLayout.LayoutParams(dp(26),dp(26)).apply { rightMargin=dp(8) }
        }
        val brandTitle=TextView(this).apply {
            text="Word · Barra Pro"; textSize=12f; setTextColor(Color.WHITE)
            setTypeface(null,Typeface.BOLD); layoutParams=LinearLayout.LayoutParams(0,-2,1f)
        }
        toolbarHeader.addView(brandMark); toolbarHeader.addView(brandTitle)
        toolbarHeader.addView(headerIconButton("↶"){undo()})
        toolbarHeader.addView(headerIconButton("↷"){redo()})
        toolbarHeader.addView(headerIconButton("⌕"){if(mode=="search") closeMode() else openSearch()})
        toolbarHeader.addView(headerIconButton("⌨"){requestHideSelf(0)})
        root.addView(toolbarHeader,LinearLayout.LayoutParams(-1,dp(38)))

        panel=LinearLayout(this).apply { orientation=1; setPadding(dp(8),dp(6),dp(8),dp(6)); setBackgroundColor(Color.WHITE); visibility=View.GONE }
        val header=LinearLayout(this).apply { orientation=0; gravity=Gravity.CENTER_VERTICAL }
        panelTitle=label("",12f).apply { setTextColor(Color.rgb(24,90,189)); layoutParams=LinearLayout.LayoutParams(0,-2,1f) }
        header.addView(panelTitle); header.addView(barButton("✕","#7F1D1D"){ closePanel() }); panel.addView(header)
        panelGrid=LinearLayout(this).apply { orientation=1 }
        val panelScroll=ScrollView(this).apply { addView(panelGrid) }
        panel.addView(panelScroll,LinearLayout.LayoutParams(-1,dp(138))); root.addView(panel)

        contextScroll=HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled=false; setBackgroundColor(Color.rgb(232,241,251)); visibility=View.GONE }
        contextBar=LinearLayout(this).apply { orientation=0; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(5),dp(4),dp(5),dp(4)) }
        contextScroll.addView(contextBar); root.addView(contextScroll)

        val tabScroll=HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled=false; setBackgroundColor(Color.rgb(243,242,241))
            layoutParams=LinearLayout.LayoutParams(-1,dp(36))
        }
        tabsBar=LinearLayout(this).apply { orientation=0; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(6),dp(2),dp(6),0) }
        tabScroll.addView(tabsBar); root.addView(tabScroll)
        val toolScroll=HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled=false; setBackgroundColor(Color.WHITE)
            layoutParams=LinearLayout.LayoutParams(-1,dp(66))
        }
        toolsRow=LinearLayout(this).apply { orientation=0; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(6),dp(5),dp(6),dp(5)) }
        toolScroll.addView(toolsRow); root.addView(toolScroll)
        suggestionBar=LinearLayout(this).apply {
            orientation=0; gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(5),dp(2),dp(5),dp(2))
            setBackgroundColor(Color.rgb(243,242,241))
        }
        root.addView(suggestionBar, LinearLayout.LayoutParams(-1, dp(38)))
        keys=LinearLayout(this).apply { orientation=1; setPadding(dp(3),dp(5),dp(3),dp(7)); setBackgroundColor(Color.rgb(230,235,242)) }
        root.addView(keys)
        renderTabs(); renderTools(); renderKeys()
        return root
    }

    override fun onStartInputView(info:EditorInfo?,restarting:Boolean) {
        super.onStartInputView(info,restarting)
        richHost=info?.privateImeOptions?.contains(WordKeyboardBridge.RICH_FLAG)==true
        closeMode(); closePanel(); layer=0
        shift=if(currentInputConnection?.getCursorCapsMode(info?.inputType ?: 0)!=0) 1 else 0
        lastCorrection = null
        renderKeys(); updateSelection(); updateSuggestions()
    }
    override fun onUpdateSelection(oldSelStart:Int,oldSelEnd:Int,newSelStart:Int,newSelEnd:Int,candidatesStart:Int,candidatesEnd:Int) {
        super.onUpdateSelection(oldSelStart,oldSelEnd,newSelStart,newSelEnd,candidatesStart,candidatesEnd)
        updateSelection()
        if(layer==0 && shift==0 && newSelStart==newSelEnd && mode=="none" &&
            (currentInputConnection?.getCursorCapsMode(currentInputEditorInfo?.inputType ?: 0) ?: 0)!=0) {
            shift=1; renderKeys()
        }
    }

    private fun sendRich(type:String,value:String="",fallback:()->Unit={}) {
        if(!richHost) { fallback(); return }
        val data=Bundle().apply { putString(WordKeyboardBridge.KEY_TYPE,type); putString(WordKeyboardBridge.KEY_VALUE,value) }
        if(currentInputConnection?.performPrivateCommand(WordKeyboardBridge.ACTION_CMD,data)!=true) fallback()
    }
    private fun insert(value:String) { currentInputConnection?.commitText(value,1) }
    private fun selected():String=currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
    private fun transformSelection(fn:(String)->String) { val s=selected(); if(s.isNotEmpty()) insert(fn(s)) }
    private fun fullText():String=currentInputConnection?.getExtractedText(ExtractedTextRequest(),0)?.text?.toString().orEmpty()
    private fun ctrl(code:Int,shifted:Boolean=false) {
        val now=android.os.SystemClock.uptimeMillis()
        val meta=KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON or if(shifted) (KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON) else 0
        currentInputConnection?.sendKeyEvent(KeyEvent(now,now,KeyEvent.ACTION_DOWN,code,0,meta))
        currentInputConnection?.sendKeyEvent(KeyEvent(now,now,KeyEvent.ACTION_UP,code,0,meta))
    }
    private fun undo() { if(currentInputConnection?.performContextMenuAction(android.R.id.undo)!=true) ctrl(KeyEvent.KEYCODE_Z) }
    private fun redo() { if(currentInputConnection?.performContextMenuAction(android.R.id.redo)!=true) ctrl(KeyEvent.KEYCODE_Z,true) }
    private fun host(type:String,value:String="") { sendRich(type,value){ toast("Ação disponível quando conectado ao editor nativo") } }

    private fun tabs():List<Tab> {
        fun group(title:String,vararg items:Pair<String,()->Unit>)=Group(title,items.toList())
        val text=Tab("pagina_inicial","Página Inicial",listOf("↶" to {undo()},"↷" to {redo()},"N" to {sendRich("bold"){transformSelection(::unicodeBold)}},"I" to {sendRich("italic"){transformSelection(::unicodeItalic)}}),listOf(
            group("Transferência ▾","Copiar" to {currentInputConnection?.performContextMenuAction(android.R.id.copy)},"Recortar" to {currentInputConnection?.performContextMenuAction(android.R.id.cut)},"Colar" to {currentInputConnection?.performContextMenuAction(android.R.id.paste)},"Selecionar tudo" to {currentInputConnection?.performContextMenuAction(android.R.id.selectAll)}),
            Group("Fontes ▾",listOf("Sans-Serif","Serif","Monospace","Condensed","Light","Medium","Black","Cursiva","Casual","Negrito Unicode","Itálico Unicode").map { name -> name to { val v=when(name){"Serif"->"serif";"Monospace"->"monospace";"Condensed"->"condensed";"Light"->"light";"Medium"->"medium";"Black"->"black";"Cursiva"->"cursive";"Casual"->"casual";else->"sans-serif"}; if(name.endsWith("Unicode")) transformSelection(if(name.startsWith("Negrito")) ::unicodeBold else ::unicodeItalic) else sendRich("font_family",v) } }),
            Group("Tamanho (pt) ▾",listOf("Aumentar" to {sendRich("size_step","2")},"Diminuir" to {sendRich("size_step","-2")})+(listOf(8,9,10,11,12,14,16,18,20,24,28,36,48,72).map { n -> "$n pt" to {sendRich("size_pt",n.toString())} })),
            Group("Texto+ ▾",listOf("Sobrescrito" to {sendRich("sup"){transformSelection(::superscript)}},"Subscrito" to {sendRich("sub"){transformSelection(::subscript)}},"Maiúsculas" to {transformSelection{it.uppercase()}},"Minúsculas" to {transformSelection{it.lowercase()}},"Destaque" to {sendRich("bg_color","#FDE047"){transformSelection{"==$it=="}}},"Limpar formatação" to {sendRich("clear"){transformSelection(::stripUnicode)}})),
            Group("Cores ▾",listOf("#E4E4E7","#71717A","#B45309","#EA580C","#FACC15","#22C55E","#3B82F6","#A855F7","#EC4899","#EF4444").mapIndexed { i,c -> "Texto cor ${i+1}" to {sendRich("fg_color",c)} }+listOf("#FACC15","#4ADE80","#60A5FA","#F472B6").mapIndexed {i,c->"Marca ${i+1}" to {sendRich("bg_color",c)}}+listOf("Sem marca" to {sendRich("bg_color","transparent")})),
            group("Parágrafo ▾","Esquerda" to {sendRich("align","left")},"Centro" to {sendRich("align","center")},"Direita" to {sendRich("align","right")},"Aumentar recuo" to {sendRich("indent")},"Remover recuo" to {sendRich("outdent")},"Espaço 1.0" to {sendRich("line_spacing","1.0")},"Espaço 1.5" to {sendRich("line_spacing","1.5")},"Espaço 2.0" to {sendRich("line_spacing","2.0")}),
            Group("Estilos ▾",listOf("Normal" to {sendRich("clear")},"Título 1" to {sendRich("heading","26"){insert("# ")}},"Título 2" to {sendRich("heading","21"){insert("## ")}},"Título 3" to {sendRich("heading","18"){insert("### ")}},"Citação" to {sendRich("quote"){insert("> ")}},"Código inline" to {transformSelection{"`$it`"}},"Bloco Kotlin" to {insert("```kotlin\n// código\n```\n")})),
            group("Listas & Tarefas ▾","Marcadores" to {sendRich("bullet"){insert("• ")}},"Numerada" to {insert("1. ")},"Pendente" to {insert("- [ ] ")},"Feita" to {insert("- [x] ")},"Em andamento" to {insert("- [/] ")},"Importante" to {insert("- [!] ")}),
            group("Assistente ▾","Localizar/Substituir" to {openFind()},"Tom profissional" to {insert("Prezado(a), conforme alinhado:\n")},"Virar lista" to {transformSelection{it.lines().joinToString("\n"){"• $it"}}})
        ))
        val blocks=Tab("blocos","Blocos",emptyList(),listOf(
            group("Estruturas ▾","Divisor" to {insert("\n────────────────────────\n")},"Toggle H1" to {insert("<details open>\n<summary># Título</summary>\nConteúdo...\n</details>\n")},"2 Colunas" to {insert("\nColuna 1 | Coluna 2\nTexto 1 | Texto 2\n")},"Breadcrumb" to {insert("Workspace / Projetos / Página atual\n")}),
            Group("Callouts ▾",listOf("note","abstract","info","todo","tip","success","question","warning","failure","danger","bug","example","quote").map { t -> "[!$t]" to {insert("\n> [!$t]+ ${t.uppercase()}\n> Escreva aqui...\n")} }),
            group("Databases ▾","Kanban" to {insert("\n🔴 A Fazer\n- [ ] Tarefa\n🟡 Fazendo\n- [/] Tarefa\n🟢 Feito\n- [x] Tarefa\n")},"Tabela DB" to {insert("\n| Nome | Tags | Status | Data |\n|---|---|---|---|\n| Projeto | #foco | Ativo | hoje |\n")},"Calendário" to {insert("\nDom | Seg | Ter | Qua | Qui | Sex | Sáb\n")})
        ))
        val insertTab=Tab("inserir","Inserir",emptyList(),listOf(
            group("Tabelas ▾","Tabela 2x2" to {insert("\n| Coluna 1 | Coluna 2 |\n|---|---|\n| Dado | Dado |\n")},"Tabela 3x3" to {insert("\n| A | B | C |\n|---|---|---|\n| 1 | 2 | 3 |\n")},"Tabela Markdown" to {insert("\n| Campo | Valor |\n|---|---|\n")}),
            group("Mídia & Desenho ▾","Galeria imagem" to {host("host_pick_image")},"Gravar áudio" to {host("host_record_audio")},"Canvas desenho" to {host("host_open_canvas")}),
            group("Páginas & Formas ▾","Folha de rosto" to {insert("\n════════════════════\nTÍTULO DO DOCUMENTO\nAutor · ${year()}\n════════════════════\n")},"Quebra de página" to {insert("\n════════ Quebra de Página ════════\n")},"Cabeçalho" to {host("host_toggle_header")},"Rodapé" to {host("host_toggle_footer")},"Data hoje" to {insert(date("dd/MM/yyyy")+" ")},"Data e hora" to {insert(date("dd/MM/yyyy HH:mm")+" ")},"Caixa de texto" to {transformSelection{"\n╔══════════════╗\n║ $it\n╚══════════════╝\n"}}),
            group("Equações & LaTeX ▾","LaTeX Inline" to {insert("$"+"E = mc^2"+"$ ")},"LaTeX Bloco" to {insert("\n$$\n\\int_a^b f(x)\\,dx = F(b)-F(a)\n$$\n")},"Bhaskara" to {insert("x = (-b ± √(b² - 4ac)) / 2a ")},"Integral" to {insert("∫ f(x) dx ")},"Somatório" to {insert("∑(xᵢ) ")}),
            Group("Símbolos ▾",listOf("Ω","©","®","™","€","£","§","¶","±","≠","≤","≥","≈","∞","→","←","↑","↓","★","✓","✖").map { s->s to {insert(s)} }),
            group("Diagramas & Query ▾","Mermaid fluxo" to {insert("```mermaid\ngraph TD;\n Inicio-->Fim;\n```\n")},"Mermaid sequência" to {insert("```mermaid\nsequenceDiagram\n Alice->>Bob: Olá\n```\n")},"Dataview LIST" to {insert("```dataview\nLIST FROM #projeto\n```\n")},"Dataview TABLE" to {insert("```dataview\nTABLE status, date FROM \"Projetos\"\n```\n")})
        ))
        val links=Tab("conexoes","Conexões",emptyList(),listOf(
            group("Links & Tags ▾","Nova nota" to {insert("[[Nova Nota]] ")},"Nota seção" to {insert("[[Nota#Seção]] ")},"Alias" to {insert("[[Nome Real|Apelido]] ")},"Embed" to {insert("![[Nota]] ")},"Link Markdown" to {insert("[texto](https://) ")},"Tag" to {insert("#projeto ")},"ID bloco" to {insert(" ^"+UUID.randomUUID().toString().take(6))},"Pessoa" to {insert("@Pessoa ")},"Hoje" to {insert("@"+date("dd/MM/yyyy")+" ")}),
            group("Grafo & Cofre ▾","Abrir grafo" to {host("host_graph")},"Backlinks" to {host("host_backlinks")},"Dataview ao vivo" to {host("host_dataview")}),
            group("YAML & Templates ▾","Bloco YAML" to {insert("---\ntitle: Nota\ndate: ${date("yyyy-MM-dd")}\ntags: [nota]\naliases: []\n---\n")},"Nota diária" to {insert("# Nota Diária — ${date("dd/MM/yyyy")}\n- [ ] Prioridade 1\n")},"Zettel ID" to {insert("[[${date("yyyyMMddHHmm")} Nota]] ")},"Ata reunião" to {insert("## Ata de Reunião\n**Participantes:**\n**Decisões:**\n- \n")},"Resumo livro" to {insert("## Resumo de Livro\n**Autor:**\n**Ideia central:**\n")})
        ))
        val page=Tab("pagina","Página",emptyList(),listOf(
            group("Arquivo & Exportar ▾","Nova nota" to {host("host_new_note")},"Exportar DOC" to {host("host_export_doc")},"Exportar Markdown" to {host("host_export_md")},"Exportar HTML" to {host("host_export_html")},"Imprimir/PDF" to {host("host_print")}),
            group("Design & Layout ▾","Tema escuro" to {host("host_theme","dark")},"Papel creme" to {host("host_theme","cream")},"Azul noite" to {host("host_theme","blue")},"Marca d'água" to {insert("[MARCA D'ÁGUA: RASCUNHO]\n")},"Moldura dupla" to {insert("\n╔══════════════════╗\n║ Texto aqui       ║\n╚══════════════════╝\n")})
        ))
        val refs=Tab("referencias","Referências",emptyList(),listOf(
            group("Sumário & Citações ▾","Sumário modelo" to {insert("\nSUMÁRIO\n1. Introdução ........ 1\n2. Desenvolvimento .. 2\n3. Conclusão ......... 3\n")},"Nota rodapé" to {insert("¹")},"Rodapé Markdown" to {insert("[^1]")},"Citação ABNT" to {insert("(SOBRENOME, ${year()}, p. 12) ")},"Citação APA" to {insert("(Author, ${year()}) ")},"Bibliografia" to {insert("\nREFERÊNCIAS\nSOBRENOME, Nome. Título. Editora.\n")},"Legenda" to {insert("\nFigura 1 — Descrição.\n")}),
            group("Mala Direta ▾","Nome" to {insert("{{Nome}} ")},"Sobrenome" to {insert("{{Sobrenome}} ")},"Email" to {insert("{{Email}} ")},"Empresa" to {insert("{{Empresa}} ")},"Cargo" to {insert("{{Cargo}} ")},"CPF" to {insert("{{CPF}} ")},"Data" to {insert("{{Data}} ")},"Envelope" to {insert("\nREMETENTE: Sua Empresa\nDESTINATÁRIO: {{Nome}} {{Sobrenome}}\n")})
        ))
        val review=Tab("revisao","Revisão",emptyList(),listOf(
            group("Controle & Voz ▾","Track changes" to {host("host_track_changes")},"Aceitar alteração" to {host("host_accept_changes")},"Rejeitar alteração" to {host("host_reject_changes")},"Comentário" to {insert("[💬 Comentário: ] ")},"Ler em voz alta" to {speak()},"Parar voz" to {tts?.stop()},"Contar palavras" to {val t=fullText();toast("${if(t.isBlank())0 else t.trim().split(Regex("\\s+")).size} palavras · ${t.length} caracteres")}),
            group("Exibir & Cursor ▾","Régua" to {host("host_ruler")},"Navegação" to {host("host_nav")},"Zoom +" to {host("host_zoom","0.1")},"Zoom -" to {host("host_zoom","-0.1")},"Cursor esquerda" to {sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)},"Cursor direita" to {sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)},"Cursor cima" to {sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_UP)},"Cursor baixo" to {sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN)},"Início linha" to {sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_HOME)},"Fim linha" to {sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_END)})
        ))
        // Ribbon do Word: preserva os grupos e os redistribui nas sete guias padrão.
        val fileTab = Tab("arquivo","Arquivo",emptyList(),page.groups.filter { it.title.startsWith("Arquivo") })
        val layoutTab = Tab("layout","Layout",emptyList(),page.groups.filter { it.title.startsWith("Design") })
        val insertWithExtras = insertTab.copy(groups = insertTab.groups + blocks.groups + links.groups)
        val reviewTab = review.copy(groups = review.groups.filterNot { it.title.startsWith("Exibir") })
        val viewTab = Tab("exibir","Exibir",emptyList(),review.groups.filter { it.title.startsWith("Exibir") })
        return listOf(fileTab,text,insertWithExtras,layoutTab,refs,reviewTab,viewTab)
    }

    private fun updateSelection() {
        val has=selected().isNotEmpty()
        if(has==lastSelection) return
        lastSelection=has; contextBar.removeAllViews()
        if(!has) {contextScroll.visibility=View.GONE;return}
        contextScroll.visibility=View.VISIBLE
        contextBar.addView(barButton("✦ Seleção","#1E3A8A"){})
        contextBar.addView(barButton("N","#27272A"){sendRich("bold"){transformSelection(::unicodeBold)}})
        contextBar.addView(barButton("I","#27272A"){sendRich("italic"){transformSelection(::unicodeItalic)}})
        contextBar.addView(barButton("S","#27272A"){sendRich("underline"){transformSelection{it.map{c->if(c.isWhitespace()) c else "$c̲"}.joinToString("")}}})
        contextBar.addView(barButton("abc","#27272A"){sendRich("strike"){transformSelection{it.map{c->if(c.isWhitespace()) c else "$c̶"}.joinToString("")}}})
        contextBar.addView(barButton("Marca","#CA8A04"){sendRich("bg_color","#FDE047"){transformSelection{"==$it=="}}})
        contextBar.addView(barButton("[[Nota]]","#4C1D95"){transformSelection{"[[$it]]"}})
        contextBar.addView(barButton("#Tag","#312E81"){transformSelection{"#"+it.trim().replace(" ","-")}})
        contextBar.addView(barButton("MAIÚS","#27272A"){transformSelection{it.uppercase()}})
        contextBar.addView(barButton("minús","#27272A"){transformSelection{it.lowercase()}})
        contextBar.addView(barButton("Copiar","#27272A"){currentInputConnection?.performContextMenuAction(android.R.id.copy)})
        contextBar.addView(barButton("Limpar","#27272A"){sendRich("clear"){transformSelection(::stripUnicode)}})
    }

    private fun renderTabs() {
        // Faixa superior Ribbon com abas no padrão visual do Word.
        tabsBar.setBackgroundColor(Color.rgb(243,242,241))
        tabsBar.removeAllViews()
        tabsBar.addView(ribbonTabButton(if(selectMode)"Grupos" else "Tudo",false){selectMode=!selectMode;closePanel();renderTabs();renderTools()})
        tabs().forEach { tab ->
            tabsBar.addView(ribbonTabButton(tab.label,tab.id==activeTab){activeTab=tab.id;closePanel();renderTabs();renderTools()})
        }
    }
    private fun renderTools() {
        // Segunda faixa Ribbon: comandos rápidos e grupos da guia selecionada.
        toolsRow.setBackgroundColor(Color.WHITE)
        toolsRow.removeAllViews()
        val tab=tabs().firstOrNull{it.id==activeTab}?:return
        tab.quick.forEach{(name,action)->toolsRow.addView(ribbonQuickButton(name,action))}
        tab.groups.forEachIndexed { index, group ->
            if(index > 0) toolsRow.addView(View(this).apply {
                setBackgroundColor(Color.rgb(210,214,220))
                layoutParams=LinearLayout.LayoutParams(dp(1),dp(44)).apply { setMargins(dp(4),0,dp(5),0) }
            })
            if(selectMode) {
                val opened=openGroup==group.title && panel.visibility==View.VISIBLE
                toolsRow.addView(ribbonGroupButton(group.title.removeSuffix(" ▾"),opened){
                    openGroup=group.title
                    panelTitle.text=group.title.removeSuffix(" ▾")
                    populate(group.items)
                })
            } else {
                group.items.forEach{(name,action)->toolsRow.addView(ribbonQuickButton(name,action))}
            }
        }
    }
    private fun populate(items:List<Pair<String,()->Unit>>,after:(()->Unit)?=null) {
        panelGrid.removeAllViews()
        items.forEachIndexed { index,item ->
            if(index%3==0) panelGrid.addView(LinearLayout(this).apply{orientation=0})
            val row=panelGrid.getChildAt(panelGrid.childCount-1) as LinearLayout
            row.addView(barButton(item.first,"#27272A"){closePanel();after?.invoke();item.second()}.apply{
                layoutParams=LinearLayout.LayoutParams(0,-2,1f).apply{setMargins(0,0,dp(4),dp(4))}
                maxLines=1;ellipsize=TextUtils.TruncateAt.END
            })
        }
        panel.visibility=View.VISIBLE;renderTools()
    }
    private fun closePanel(){openGroup="";panel.visibility=View.GONE; if(::toolsRow.isInitialized)renderTools()}

    private fun openSearch(){mode="search";search.setLength(0);refreshInline();showSearch("")}
    private fun openFind(){mode="find_a";find.setLength(0);replace.setLength(0);closePanel();refreshInline()}
    private fun closeMode(){mode="none";if(::inlineBar.isInitialized)inlineBar.visibility=View.GONE;if(openGroup=="__SEARCH__")closePanel()}
    private fun refreshInline(){
        if(mode=="none"){inlineBar.visibility=View.GONE;return}
        inlineBar.visibility=View.VISIBLE
        if(mode=="search"){inlineLabel.text="🔍";fieldA.text=if(search.isEmpty())"Digite no teclado..." else search.toString();fieldB.visibility=View.GONE;actionButton.visibility=View.GONE}
        else{inlineLabel.text="Localizar:";fieldA.text=if(find.isEmpty())"Localizar..." else find.toString();fieldB.text=if(replace.isEmpty())"Por..." else replace.toString();fieldB.visibility=View.VISIBLE;actionButton.visibility=View.VISIBLE}
    }
    private fun showSearch(q:String){
        val matches=mutableListOf<Pair<String,()->Unit>>()
        tabs().forEach{t->t.groups.forEach{g->g.items.forEach{item->if((item.first+" "+t.label).contains(q,true))matches.add("[${t.label}] ${item.first}" to item.second)}}}
        openGroup="__SEARCH__";panelTitle.text="Resultados (${matches.size})";populate(matches.take(30)){closeMode()}
    }
    private fun executeReplace(){
        val a=find.toString();val b=replace.toString();val all=fullText()
        if(a.isEmpty()||!all.contains(a)){toast("Texto não encontrado");return}
        val ic=currentInputConnection?:return
        ic.beginBatchEdit();ic.performContextMenuAction(android.R.id.selectAll);ic.commitText(all.replace(a,b),1);ic.endBatchEdit()
        closeMode();toast("Substituição concluída")
    }

    private fun renderKeys(){
        keys.removeAllViews()
        val rows=when(layer){
            1->listOf(listOf("1","2","3","4","5","6","7","8","9","0"),listOf("@","#","$","_","&","-","+","(",")","/"),listOf("=\\<","*","\"","'",":",";","!","?","⌫"),listOf("ABC","áé","🌐","ESPAÇO",".",",","↵"))
            2->listOf(listOf("á","à","â","ã","é","ê","í","ó","ô","õ"),listOf("ú","ü","ç","Á","À","Â","Ã","É","Ê","Í"),listOf("Ó","Ô","Õ","Ú","Ü","Ç","°","º","⌫"),listOf("ABC","?123","🌐","ESPAÇO",".",",","↵"))
            else->{
                val upper=shift>0
                val a=listOf("q","w","e","r","t","y","u","i","o","p").map{if(upper)it.uppercase() else it}
                val b=listOf("a","s","d","f","g","h","j","k","l","ç").map{if(upper)it.uppercase() else it}
                val c=listOf(if(shift==2)"⇪" else "⇧")+listOf("z","x","c","v","b","n","m").map{if(upper)it.uppercase() else it}+listOf("⌫")
                listOf(a,b,c,listOf("?123","áé","🌐","ESPAÇO",".",",","↵"))
            }
        }
        rows.forEach{row->
            val line=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER;layoutParams=LinearLayout.LayoutParams(-1,dp(42)).apply{bottomMargin=dp(4)}}
            row.forEach{key->
                val weight=when(key){"ESPAÇO"->3.6f;"⇧","⇪","⌫","?123","ABC","↵"->1.45f;else->1f}
                val special=key in listOf("⇧","⇪","⌫","?123","ABC","áé","🌐","↵","=\\<")
                val bg=when(key){"↵"->"#185ABD";"⇪"->"#DCEBFA";else->if(special)"#E1EAF4" else "#FFFFFF"}
                val button=Button(this).apply{
                    text=if(key=="ESPAÇO")"Espaço" else key;isAllCaps=false
                    setTextColor(if(key=="↵")Color.WHITE else Color.rgb(31,41,55))
                    textSize=if(key in listOf("ESPAÇO","?123","ABC"))12f else 16f
                    minimumWidth=0;minWidth=0;minimumHeight=0;minHeight=0;setPadding(0,0,0,0)
                    background=GradientDrawable().apply{setColor(Color.parseColor(bg));cornerRadius=dp(6).toFloat();setStroke(dp(1),Color.rgb(203,213,225))}
                    layoutParams=LinearLayout.LayoutParams(0,-1,weight).apply{setMargins(dp(2),0,dp(2),0)}
                }
                if(key=="⌫") setupBackspace(button) else button.setOnClickListener{onKey(key)}
                line.addView(button)
            }
            keys.addView(line)
        }
    }
    private fun onKey(key:String){
        when(key){
            "⇧","⇪"->{shift=if(shift==0)1 else if(shift==1)2 else 0;renderKeys()}
            "?123"->{layer=1;renderKeys()}
            "ABC"->{layer=0;renderKeys()}
            "áé"->{layer=if(layer==2)0 else 2;renderKeys()}
            "=\\<"->{layer=2;renderKeys()}
            "🌐"->{(getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()}
            "ESPAÇO"->route(" ")
            "↵"->when(mode){"find_a"->{mode="find_b";refreshInline()} "find_b"->executeReplace();"search"->closeMode();else->enterKey()}
            else->{route(key);if(layer==0&&shift==1){shift=0;renderKeys()}}
        }
    }
    private fun route(ch:String){
        when(mode) {
            "search" -> { search.append(ch); refreshInline(); showSearch(search.toString()) }
            "find_a" -> { find.append(ch); refreshInline() }
            "find_b" -> { replace.append(ch); refreshInline() }
            else -> if (ch == " " || ch in listOf(".", ",", "!", "?", ";", ":")) {
                commitSeparator(ch)
            } else {
                lastCorrection = null
                insert(ch)
                updateSuggestions()
            }
        }
    }
    private fun enterKey(){
        val info=currentInputEditorInfo
        val multi=info!=null&&(info.inputType and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE)!=0
        val action=info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)?:EditorInfo.IME_ACTION_NONE
        if(!multi&&action!=EditorInfo.IME_ACTION_NONE&&action!=EditorInfo.IME_ACTION_UNSPECIFIED)currentInputConnection?.performEditorAction(action)
        else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
    }
    private fun setupBackspace(button:Button){
        val delete={when(mode){"search"->{if(search.isNotEmpty())search.deleteCharAt(search.length-1);refreshInline();showSearch(search.toString())};"find_a"->{if(find.isNotEmpty())find.deleteCharAt(find.length-1);refreshInline()};"find_b"->{if(replace.isNotEmpty())replace.deleteCharAt(replace.length-1);refreshInline()};else->{if(!undoCorrection() && selected().isNotEmpty())insert("") else if(lastCorrection==null)sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);updateSuggestions()}}}
        val repeat=object:Runnable{override fun run(){delete();repeatHandler.postDelayed(this,55)}}
        button.setOnTouchListener{v,event->when(event.action){MotionEvent.ACTION_DOWN->{v.isPressed=true;delete();repeatHandler.postDelayed(repeat,350);true};MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{v.isPressed=false;repeatHandler.removeCallbacks(repeat);true};else->false}}
    }

    // Motor local de sugestões, autocorreção e previsão PT-BR
    override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
        val found = mutableListOf<String>()
        results?.forEach { info ->
            for (i in 0 until min(info.suggestionsCount, 5)) {
                val word = info.getSuggestionAt(i)
                if (!word.isNullOrBlank()) found.add(word)
            }
        }
        if (found.isNotEmpty()) {
            systemSuggestions = found.distinct()
            repeatHandler.post { updateSuggestions() }
        }
    }
    override fun onGetSentenceSuggestions(results: Array<out android.view.textservice.SentenceSuggestionsInfo>?) {
        val found = mutableListOf<String>()
        results?.forEach { sentence ->
            for (i in 0 until sentence.suggestionsCount) {
                val info = sentence.getSuggestionsInfoAt(i)
                for (j in 0 until min(info.suggestionsCount, 5)) {
                    val word = info.getSuggestionAt(j)
                    if (!word.isNullOrBlank()) found.add(word)
                }
            }
        }
        if (found.isNotEmpty()) {
            systemSuggestions = found.distinct()
            repeatHandler.post { updateSuggestions() }
        }
    }
    private fun foldWord(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    private fun matchWordCase(source: String, target: String): String = when {
        source.isNotEmpty() && source.all { it.isUpperCase() } -> target.uppercase(Locale.ROOT)
        source.firstOrNull()?.isUpperCase() == true -> target.replaceFirstChar { it.uppercase(Locale.ROOT) }
        else -> target
    }
    private fun editDistance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            var best = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1])
                best = minOf(best, d[i - 2][j - 2] + 1)
            d[i][j] = best
        }
        return d[a.length][b.length]
    }
    private fun currentWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(48, 0)?.toString().orEmpty()
        return Regex("[\\p{L}]+$").find(before)?.value.orEmpty()
    }
    private fun previousWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty().trimEnd()
        return Regex("[\\p{L}]+$").find(before)?.value.orEmpty()
    }
    private fun candidatesFor(word: String): List<String> {
        if (word.isBlank()) return emptyList()
        val low = word.lowercase(Locale.ROOT)
        val folded = foldWord(low)
        val result = linkedSetOf<String>()
        abbreviations[low]?.let { result.add(matchWordCase(word, it)) }
        dictionary.filter { foldWord(it) == folded }.forEach { result.add(matchWordCase(word, it)) }
        systemSuggestions.forEach { result.add(matchWordCase(word, it)) }
        dictionary.filter { foldWord(it).startsWith(folded) && foldWord(it) != folded }
            .sortedBy { it.length }.take(5).forEach { result.add(matchWordCase(word, it)) }
        if (result.size < 3 && folded.length >= 3) {
            val maxDistance = if (folded.length >= 6) 2 else 1
            dictionary.asSequence()
                .filter { abs(foldWord(it).length - folded.length) <= maxDistance }
                .map { it to editDistance(folded, foldWord(it)) }
                .filter { it.second in 1..maxDistance }
                .sortedWith(compareBy<Pair<String,Int>> { it.second }.thenByDescending { learnedWords[it.first.lowercase(Locale.ROOT)] ?: 0 })
                .take(4).forEach { result.add(matchWordCase(word, it.first)) }
        }
        return result.take(5)
    }
    private fun confidentCorrection(typed: String, candidate: String): Boolean {
        val low = typed.lowercase(Locale.ROOT)
        if (abbreviations.containsKey(low)) return true
        if (dictionary.any { it.equals(low, true) } || learnedWords.containsKey(low)) return false
        val a = foldWord(low); val b = foldWord(candidate)
        return a == b || (a.length >= 3 && editDistance(a, b) == 1)
    }
    private fun querySpellChecker(word: String) {
        if (word.length < 2 || word == lastQueriedWord) return
        lastQueriedWord = word
        systemSuggestions = emptyList()
        try { spellSession?.getSuggestions(TextInfo(word), 5) } catch (_: Exception) { }
    }
    private fun updateSuggestions() {
        if (!::suggestionBar.isInitialized) return
        suggestionBar.removeAllViews()
        val word = currentWord()
        val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        if (word.isNotEmpty()) {
            querySpellChecker(word)
            val options = candidatesFor(word)
            val visible = (listOf(word) + options).distinct().take(3)
            visible.forEachIndexed { index, candidate ->
                val corrected = candidate != word && autoCorrectionEnabled() && confidentCorrection(word, candidate)
                suggestionBar.addView(TextView(this).apply {
                    text = candidate
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTypeface(null, if (corrected && index == 1) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(if (corrected && index == 1) Color.rgb(24,90,189) else Color.rgb(31,41,55))
                    setPadding(dp(8),dp(4),dp(8),dp(4))
                    layoutParams = LinearLayout.LayoutParams(0,-1,1f)
                    setOnClickListener { acceptSuggestion(word, candidate) }
                })
            }
        } else if (before.endsWith(" ")) {
            val previous = previousWord()
            val predicted = nextWords[foldWord(previous)]?.take(3).orEmpty()
            predicted.forEach { candidate ->
                suggestionBar.addView(TextView(this).apply {
                    text = candidate; textSize = 13f; gravity = Gravity.CENTER
                    setTextColor(Color.rgb(31,41,55)); setPadding(dp(8),dp(4),dp(8),dp(4))
                    layoutParams = LinearLayout.LayoutParams(0,-1,1f)
                    setOnClickListener { insert("$candidate "); learnBigram(previous,candidate); updateSuggestions() }
                })
            }
        }
    }
    private fun autoCorrectionEnabled(): Boolean =
        getSharedPreferences("word_keyboard_prefs", Context.MODE_PRIVATE).getBoolean("autocorrect", true)
    private fun acceptSuggestion(original: String, candidate: String) {
        val ic = currentInputConnection ?: return
        lastCorrection = null
        ic.beginBatchEdit()
        ic.deleteSurroundingText(original.length, 0)
        ic.commitText("$candidate ", 1)
        ic.endBatchEdit()
        learnWord(candidate)
        updateSuggestions()
    }
    private fun commitSeparator(separator: String) {
        val ic = currentInputConnection ?: return
        lastCorrection = null
        val word = currentWord()
        if (word.isNotEmpty() && autoCorrectionEnabled()) {
            val best = candidatesFor(word).firstOrNull { it != word && confidentCorrection(word,it) }
            if (best != null) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(word.length, 0)
                ic.commitText(best + separator, 1)
                ic.endBatchEdit()
                lastCorrection = word to (best + separator)
                learnWord(best)
                updateSuggestions()
                return
            }
        }
        if (word.isNotEmpty()) learnWord(word)
        ic.commitText(separator, 1)
        updateSuggestions()
    }
    private fun undoCorrection(): Boolean {
        val record = lastCorrection ?: return false
        val ic = currentInputConnection ?: return false
        val after = ic.getTextBeforeCursor(record.second.length, 0)?.toString().orEmpty()
        if (!after.endsWith(record.second)) { lastCorrection = null; return false }
        ic.beginBatchEdit()
        ic.deleteSurroundingText(record.second.length, 0)
        ic.commitText(record.first, 1)
        ic.endBatchEdit()
        lastCorrection = null
        updateSuggestions()
        return true
    }
    private fun learnWord(word: String) {
        val clean = word.trim()
        if (clean.length < 2 || !clean.all { it.isLetter() }) return
        val key = clean.lowercase(Locale.ROOT)
        learnedWords[key] = (learnedWords[key] ?: 0) + 1
        getSharedPreferences("word_keyboard_prefs", Context.MODE_PRIVATE).edit()
            .putStringSet("learned_words", learnedWords.keys.take(300).toSet()).apply()
    }
    private fun learnBigram(previous: String, next: String) {
        val key = foldWord(previous)
        if (key.length < 2 || next.length < 2) return
        val list = nextWords.getOrPut(key) { mutableListOf() }
        list.remove(next); list.add(0,next)
        while (list.size > 4) list.removeAt(list.lastIndex)
    }

    private fun speak(){val text=selected().ifEmpty{fullText()};if(text.isNotBlank())tts?.speak(text,TextToSpeech.QUEUE_FLUSH,null,"word_keyboard_tts")}
    private fun date(pattern:String)=SimpleDateFormat(pattern,Locale.getDefault()).format(Date())
    private fun year()=date("yyyy")
    private fun unicodeBold(s:String)=mapUnicode(s,0x1D400,0x1D41A,0x1D7CE)
    private fun unicodeItalic(s:String)=mapUnicode(s,0x1D434,0x1D44E,null,mapOf('h' to 0x210E))
    private fun mapUnicode(s:String,u:Int,l:Int,d:Int?,special:Map<Char,Int> = emptyMap()):String{
        val out=StringBuilder()
        s.forEach { c ->
            when {
                special.containsKey(c) -> out.appendCodePoint(special[c]!!)
                c in 'A'..'Z' -> out.appendCodePoint(u + (c.code - 'A'.code))
                c in 'a'..'z' -> out.appendCodePoint(l + (c.code - 'a'.code))
                d != null && c in '0'..'9' -> out.appendCodePoint(d + (c.code - '0'.code))
                else -> out.append(c)
            }
        }
        return out.toString()
    }
    private fun superscript(s:String)=s.map{mapOf('0' to '⁰','1' to '¹','2' to '²','3' to '³','4' to '⁴','5' to '⁵','6' to '⁶','7' to '⁷','8' to '⁸','9' to '⁹','a' to 'ᵃ','b' to 'ᵇ','c' to 'ᶜ','x' to 'ˣ')[it.lowercaseChar()]?:it}.joinToString("")
    private fun subscript(s:String)=s.map{mapOf('0' to '₀','1' to '₁','2' to '₂','3' to '₃','4' to '₄','5' to '₅','6' to '₆','7' to '₇','8' to '₈','9' to '₉','a' to 'ₐ','e' to 'ₑ','i' to 'ᵢ','o' to 'ₒ','x' to 'ₓ')[it.lowercaseChar()]?:it}.joinToString("")
    private fun stripUnicode(s:String):String{
        val out=StringBuilder();var i=0
        while(i<s.length){val cp=s.codePointAt(i);val mapped=when(cp){
            in 0x1D400..0x1D419 -> 'A'.code + (cp - 0x1D400)
            in 0x1D41A..0x1D433 -> 'a'.code + (cp - 0x1D41A)
            in 0x1D434..0x1D44D -> 'A'.code + (cp - 0x1D434)
            in 0x1D44E..0x1D467 -> 'a'.code + (cp - 0x1D44E)
            in 0x1D7CE..0x1D7D7 -> '0'.code + (cp - 0x1D7CE)
            0x210E -> 'h'.code
            else -> -1
        }
            if(mapped>=0)out.append(mapped.toChar()) else if(cp!=0x0332&&cp!=0x0336)out.appendCodePoint(cp)
            i+=Character.charCount(cp)
        };return out.toString()
    }
    private fun headerIconButton(glyph:String,action:()->Unit)=TextView(this).apply {
        text=glyph; textSize=19f; gravity=Gravity.CENTER; setTextColor(Color.WHITE)
        setPadding(dp(5),0,dp(5),0); background=android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        layoutParams=LinearLayout.LayoutParams(dp(34),dp(30)); setOnClickListener{action()}
    }
    private fun ribbonTabButton(title:String,active:Boolean,action:()->Unit)=TextView(this).apply {
        text=title; textSize=11f; gravity=Gravity.CENTER; isSingleLine=true
        setTypeface(null,if(active)Typeface.BOLD else Typeface.NORMAL)
        setTextColor(if(active)Color.rgb(24,90,189) else Color.rgb(55,53,52))
        setPadding(dp(9),dp(5),dp(9),dp(5))
        background=GradientDrawable().apply {
            setColor(if(active)Color.WHITE else Color.TRANSPARENT)
            cornerRadii=floatArrayOf(dp(4).toFloat(),dp(4).toFloat(),dp(4).toFloat(),dp(4).toFloat(),0f,0f,0f,0f)
            if(active)setStroke(dp(1),Color.rgb(210,214,220))
        }
        layoutParams=LinearLayout.LayoutParams(-2,dp(32)).apply { rightMargin=dp(2) }
        setOnClickListener{action()}
    }
    private fun ribbonQuickButton(title:String,action:()->Unit)=TextView(this).apply {
        text=title; textSize=11f; gravity=Gravity.CENTER; maxLines=2
        setTextColor(Color.rgb(37,36,35)); setPadding(dp(7),dp(5),dp(7),dp(5))
        background=GradientDrawable().apply { setColor(Color.WHITE); cornerRadius=dp(5).toFloat() }
        layoutParams=LinearLayout.LayoutParams(-2,dp(52)).apply { setMargins(0,0,dp(3),0) }
        setOnClickListener{action()}
    }
    private fun ribbonGroupButton(title:String,opened:Boolean,action:()->Unit)=TextView(this).apply {
        text=title+"  ▾"; textSize=10.5f; gravity=Gravity.CENTER; maxLines=2; minWidth=dp(64)
        setTextColor(if(opened)Color.rgb(24,90,189) else Color.rgb(55,53,52))
        setPadding(dp(8),dp(5),dp(8),dp(5))
        background=GradientDrawable().apply {
            setColor(if(opened)Color.rgb(231,241,252) else Color.rgb(243,242,241))
            cornerRadius=dp(5).toFloat()
            setStroke(dp(1),if(opened)Color.rgb(24,90,189) else Color.rgb(218,216,214))
        }
        layoutParams=LinearLayout.LayoutParams(-2,dp(48)).apply { setMargins(0,0,dp(4),0) }
        setOnClickListener{action()}
    }
    private fun label(text:String,size:Float)=TextView(this).apply{this.text=text;textSize=size;setTextColor(Color.rgb(31,41,55));setTypeface(null,Typeface.BOLD)}
    private fun barButton(text:String,color:String,action:()->Unit)=Button(this).apply{
        val officeFill=when(color.uppercase(Locale.ROOT)){
            "#2563EB","#1E3A8A","#1D4ED8"->"#185ABD"
            "#7F1D1D"->"#FCE8E6"
            "#CA8A04"->"#FFF4CE"
            "#4C1D95","#312E81"->"#E8EAF6"
            else->"#FFFFFF"
        }
        this.text=text;isAllCaps=false
        setTextColor(if(officeFill=="#185ABD")Color.WHITE else if(color=="#7F1D1D")Color.rgb(180,35,24) else Color.rgb(31,41,55))
        textSize=11f;minimumWidth=0;minWidth=0;minimumHeight=0;minHeight=0
        setPadding(dp(7),dp(5),dp(7),dp(5))
        background=GradientDrawable().apply{setColor(Color.parseColor(officeFill));cornerRadius=dp(6).toFloat();setStroke(dp(1),Color.rgb(203,213,225))}
        layoutParams=LinearLayout.LayoutParams(-2,-2).apply{setMargins(0,0,dp(4),0)}
        setOnClickListener{action()}
    }
    private fun dp(value:Int)=TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,value.toFloat(),resources.displayMetrics).toInt()
    private fun toast(message:String)=Toast.makeText(this,message,Toast.LENGTH_SHORT).show()
}
