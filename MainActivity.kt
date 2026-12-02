package com.meueditor.app

import android.Manifest
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.text.*
import android.text.style.*
import android.util.TypedValue
import android.view.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.text.HtmlCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*

class MainActivity : AppCompatActivity() {

    // ==================== ESTRUTURA DE DADOS DO COFRE ====================
    data class NoteItem(val id: String, var title: String, var htmlContent: String, var updatedAt: Long)

    private val vault = mutableListOf<NoteItem>()
    private var currentNoteId = ""
    private val customFonts = mutableListOf<Pair<String, Typeface>>()

    // ==================== ESTADO DA INTERFACE ====================
    private var activeTabId = "texto"
    private var viewModeSelects = true
    private var trackChanges = false
    private var isInternalEdit = false
    private var pageLocked = false
    private var zoomScale = 1.0f
    private var lastCtxType = ""
    private var copiedStyle: Triple<Int?, Typeface?, Float?>? = null
    private var painterArmed = false

    // ==================== COMPONENTES NATIVOS ====================
    private lateinit var rootLayout: LinearLayout
    private lateinit var titleEdit: EditText
    private lateinit var statsText: TextView
    private lateinit var rulerView: TextView
    private lateinit var pageContainer: LinearLayout
    private lateinit var headerView: EditText
    private lateinit var footerView: EditText
    private lateinit var editor: RichEditText
    private lateinit var toolbarContainer: LinearLayout
    private lateinit var ctxBar: LinearLayout
    private lateinit var ctxScroll: HorizontalScrollView
    private lateinit var tabsBar: LinearLayout
    private lateinit var toolsRow: LinearLayout
    private lateinit var btnMode: Button

    private var tts: TextToSpeech? = null
    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var currentRecordingPath: String? = null
    private var pendingExportContent: String = ""

    // ==================== SELETORES NATIVOS DO ANDROID ====================
    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) insertImageFromUri(uri)
    }

    private val fontPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importFontFromUri(uri)
    }

    private val exportPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
            contentResolver.openOutputStream(uri)?.use { it.write(pendingExportContent.toByteArray()) }
            toast("Arquivo exportado!")
        }
    }

    private val micPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showAudioRecorderDialog() else toast("Permissão de microfone negada.")
    }

    // ==================== EDITOR COM DETECÇÃO DE SELEÇÃO E CLIQUES ====================
    inner class RichEditText(ctx: Context) : androidx.appcompat.widget.AppCompatEditText(ctx) {
        var onSelChanged: ((Int, Int) -> Unit)? = null
        private var downX = 0f
        private var downY = 0f

        override fun onSelectionChanged(selStart: Int, selEnd: Int) {
            super.onSelectionChanged(selStart, selEnd)
            onSelChanged?.invoke(selStart, selEnd)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { downX = event.x; downY = event.y }
                MotionEvent.ACTION_UP -> {
                    val moved = hypot(event.x - downX, event.y - downY)
                    if (moved < dp(10).toFloat() && layout != null) {
                        val x = (event.x - totalPaddingLeft + scrollX).toInt()
                        val y = (event.y - totalPaddingTop + scrollY).toInt()
                        val line = layout.getLineForVertical(y)
                        val offset = layout.getOffsetForHorizontal(line, x.toFloat())
                        val spans = text?.getSpans(offset, offset, ClickableSpan::class.java)
                        if (!spans.isNullOrEmpty() && selectionStart == selectionEnd) {
                            spans[0].onClick(this)
                            return true
                        }
                    }
                }
            }
            return super.onTouchEvent(event)
        }
    }

    class CustomTypefaceSpan(private val tf: Typeface) : MetricAffectingSpan() {
        override fun updateDrawState(ds: TextPaint) {
            val old = ds.typeface?.style ?: 0
            ds.typeface = Typeface.create(tf, old)
        }
        override fun updateMeasureState(paint: TextPaint) {
            val old = paint.typeface?.style ?: 0
            paint.typeface = Typeface.create(tf, old)
        }
    }

    // ==================== CRIAÇÃO DA TELA ====================
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Modo edge-to-edge controlado para posicionar a barra exatamente acima do teclado em qualquer Android
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale("pt", "BR")
        }

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F0F12"))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // 1. Barra Superior (Notas, Título, Contagem)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#18181B"))
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val btnVault = makeBtn("☰ Notas", "#27272A") { showVaultDialog() }
        titleEdit = EditText(this).apply {
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            hint = "Título da nota"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            background = null
            setSingleLine(true)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(8), 0, dp(8), 0)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) { if (!isInternalEdit) saveCurrentNote() }
            })
        }
        statsText = TextView(this).apply {
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 11f
            text = "0 pal"
        }
        topBar.addView(btnVault)
        topBar.addView(titleEdit)
        topBar.addView(statsText)
        rootLayout.addView(topBar)

        // Régua opcional
        rulerView = TextView(this).apply {
            text = "0cm   |   3cm   |   6cm   |   9cm   |   12cm   |   15cm   |   18cm"
            setTextColor(Color.parseColor("#A1A1AA"))
            setBackgroundColor(Color.parseColor("#27272A"))
            textSize = 10f
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(2))
            visibility = View.GONE
        }
        rootLayout.addView(rulerView)

        // 2. Área de Edição Rolável
        val editorScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            isFillViewport = true
        }
        pageContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#141418"))
            setPadding(dp(16), dp(16), dp(16), dp(24))
            setOnClickListener { focusEditorAndShowKeyboard() }
        }
        headerView = EditText(this).apply {
            setText("Cabeçalho do Documento — Página 1")
            setTextColor(Color.parseColor("#71717A"))
            textSize = 11f
            background = null
            visibility = View.GONE
        }
        footerView = EditText(this).apply {
            setText("Rodapé — Documento")
            setTextColor(Color.parseColor("#71717A"))
            textSize = 11f
            background = null
            visibility = View.GONE
        }
        editor = RichEditText(this).apply {
            hint = "Toque aqui para digitar e abrir a barra acima do teclado..."
            setHintTextColor(Color.parseColor("#52525B"))
            setTextColor(Color.parseColor("#E4E4E7"))
            textSize = 16f
            gravity = Gravity.TOP or Gravity.START
            background = null
            setLineSpacing(0f, 1.35f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        pageContainer.addView(headerView)
        pageContainer.addView(editor, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        pageContainer.addView(footerView)
        editorScroll.addView(pageContainer)
        rootLayout.addView(editorScroll)

        // 3. Container da Barra de Ferramentas (COMEÇA OCULTO — só aparece quando o teclado abre!)
        toolbarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }

        // Faixa Contextual (Aparece ao selecionar texto)
        ctxScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor("#172554"))
            visibility = View.GONE
        }
        ctxBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        ctxScroll.addView(ctxBar)
        toolbarContainer.addView(ctxScroll)

        // Barra Mestre
        val masterScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor("#141417"))
        }
        val masterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        masterRow.addView(makeBtn("🔍 Buscar", "#27272A") { showSearchDialog() })
        masterRow.addView(makeBtn("/", "#27272A") { showSearchDialog() })
        btnMode = makeBtn("📦 Caixas", "#2563EB") { toggleViewMode() }
        masterRow.addView(btnMode)
        masterRow.addView(makeBtn("⌨⌄", "#991B1B") { hideKeyboard() })
        masterScroll.addView(masterRow)
        toolbarContainer.addView(masterScroll)

        // Abas Funcionais Unificadas (7 Abas)
        val tabsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor("#18181B"))
        }
        tabsBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        tabsScroll.addView(tabsBar)
        toolbarContainer.addView(tabsScroll)

        // Linha de Ferramentas da Aba Ativa
        val toolsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor("#1C1C1F"))
        }
        toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        toolsScroll.addView(toolsRow)
        toolbarContainer.addView(toolsScroll)

        rootLayout.addView(toolbarContainer)
        setContentView(rootLayout)

        setupKeyboardAndInsetsListener()
        setupEditorListeners()
        initVault()
        renderTabs()
        renderToolsRow()
    }

    // ==================== DETECÇÃO DO TECLADO E ANCORAGEM ACIMA DELE ====================
    private fun setupKeyboardAndInsetsListener() {
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { v, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomPad = max(sys.bottom, ime.bottom)
            v.setPadding(sys.left, sys.top, sys.right, bottomPad)

            val keyboardOpen = ime.bottom > sys.bottom + dp(40)
            updateToolbarVisibilityForKeyboard(keyboardOpen)
            insets
        }

        // Animação suave acompanhando a subida e descida do teclado do Android
        ViewCompat.setWindowInsetsAnimationCallback(
            rootLayout,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: MutableList<WindowInsetsAnimationCompat>
                ): WindowInsetsCompat {
                    val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                    val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
                    rootLayout.setPadding(sys.left, sys.top, sys.right, max(sys.bottom, ime.bottom))
                    if (ime.bottom > sys.bottom + dp(40) && editor.hasFocus()) {
                        toolbarContainer.visibility = View.VISIBLE
                    }
                    return insets
                }

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    val rootInsets = ViewCompat.getRootWindowInsets(rootLayout) ?: return
                    val sys = rootInsets.getInsets(WindowInsetsCompat.Type.systemBars())
                    val ime = rootInsets.getInsets(WindowInsetsCompat.Type.ime())
                    val keyboardOpen = ime.bottom > sys.bottom + dp(40)
                    updateToolbarVisibilityForKeyboard(keyboardOpen)
                }
            }
        )
    }

    private fun updateToolbarVisibilityForKeyboard(keyboardOpen: Boolean) {
        if (keyboardOpen && !titleEdit.hasFocus()) {
            if (toolbarContainer.visibility != View.VISIBLE) {
                toolbarContainer.visibility = View.VISIBLE
                editor.post { editor.bringPointIntoView(editor.selectionStart.coerceAtLeast(0)) }
            }
        } else {
            toolbarContainer.visibility = View.GONE
            if (!keyboardOpen && editor.hasFocus()) {
                editor.clearFocus()
            }
        }
    }

    private fun focusEditorAndShowKeyboard() {
        editor.requestFocus()
        WindowCompat.getInsetsController(window, editor).show(WindowInsetsCompat.Type.ime())
    }

    private fun hideKeyboard() {
        WindowCompat.getInsetsController(window, editor).hide(WindowInsetsCompat.Type.ime())
        editor.clearFocus()
        toolbarContainer.visibility = View.GONE
    }

    // ==================== LISTENERS DO EDITOR (SELEÇÃO + ALTERAÇÕES + LINKS) ====================
    private fun setupEditorListeners() {
        editor.onSelChanged = { start, end ->
            if (end > start) {
                showContextBar("text")
            } else {
                showContextBar("none")
                if (painterArmed && copiedStyle != null) {
                    applyFormatPainterOnWord(start)
                }
            }
        }

        editor.addTextChangedListener(object : TextWatcher {
            private var deletedText = ""
            private var delStart = 0

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                if (trackChanges && !isInternalEdit && count > 0 && s != null) {
                    deletedText = s.subSequence(start, start + count).toString()
                    delStart = start
                } else {
                    deletedText = ""
                }
            }

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (!isInternalEdit && count > 0 && s != null) {
                    val typed = s.subSequence(start, start + count).toString()
                    if (typed == "/") {
                        editor.post { showSearchDialog() }
                    }
                    if (trackChanges && s is Spannable) {
                        s.setSpan(ForegroundColorSpan(Color.parseColor("#4ADE80")), start, start + count, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        s.setSpan(UnderlineSpan(), start, start + count, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }

            override fun afterTextChanged(s: Editable?) {
                if (isInternalEdit || s == null) return
                if (trackChanges && deletedText.isNotEmpty()) {
                    isInternalEdit = true
                    s.insert(delStart, deletedText)
                    s.setSpan(ForegroundColorSpan(Color.parseColor("#F87171")), delStart, delStart + deletedText.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    s.setSpan(StrikethroughSpan(), delStart, delStart + deletedText.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    editor.setSelection(delStart)
                    deletedText = ""
                    isInternalEdit = false
                }
                saveCurrentNote()
            }
        })
    }

    // ==================== FAIXA CONTEXTUAL AO SELECIONAR TEXTO ====================
    private fun showContextBar(type: String) {
        if (lastCtxType == type) return
        lastCtxType = type
        ctxBar.removeAllViews()
        if (type == "none") {
            ctxScroll.visibility = View.GONE
            return
        }
        ctxScroll.visibility = View.VISIBLE

        val badge = TextView(this).apply {
            text = "✦ Seleção"
            setTextColor(Color.parseColor("#93C5FD"))
            setBackgroundColor(Color.parseColor("#1E3A8A"))
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        ctxBar.addView(badge)

        ctxBar.addView(makeBtn("N", "#27272A") { toggleStyleSpan(Typeface.BOLD) })
        ctxBar.addView(makeBtn("I", "#27272A") { toggleStyleSpan(Typeface.ITALIC) })
        ctxBar.addView(makeBtn("S", "#27272A") { toggleSpan<UnderlineSpan> { UnderlineSpan() } })
        ctxBar.addView(makeBtn("abc", "#27272A") { toggleSpan<StrikethroughSpan> { StrikethroughSpan() } })
        ctxBar.addView(makeBtn("====", "#CA8A04") { applySpan(BackgroundColorSpan(Color.parseColor("#FDE047"))); applySpan(ForegroundColorSpan(Color.BLACK)) })
        ctxBar.addView(makeBtn("[[Nota]]", "#4C1D95") { wrapSelectionAsWikilink() })
        ctxBar.addView(makeBtn("#Tag", "#312E81") { wrapSelectionAsTag() })
        ctxBar.addView(makeBtn("💬", "#7C2D12") { applySpan(BackgroundColorSpan(Color.parseColor("#7C2D12"))) })
        ctxBar.addView(makeBtn("Limpar", "#27272A") { clearSelectionFormatting() })

        ctxBar.addView(makeSpinner("Tam pt ▾", listOf(8,9,10,11,12,14,16,18,20,24,28,36,48,72).map { pt ->
            "$pt pt" to { applySpan(AbsoluteSizeSpan(pt, true)) }
        }))
        ctxBar.addView(makeSpinner("Cor ▾", listOf(
            "Vermelho" to { applySpan(ForegroundColorSpan(Color.parseColor("#EF4444"))) },
            "Azul" to { applySpan(ForegroundColorSpan(Color.parseColor("#3B82F6"))) },
            "Verde" to { applySpan(ForegroundColorSpan(Color.parseColor("#22C55E"))) },
            "Amarelo" to { applySpan(ForegroundColorSpan(Color.parseColor("#FACC15"))) },
            "Roxo" to { applySpan(ForegroundColorSpan(Color.parseColor("#A855F7"))) },
            "Branco" to { applySpan(ForegroundColorSpan(Color.WHITE)) },
            "Marca Amarelo" to { applySpan(BackgroundColorSpan(Color.parseColor("#FACC15"))) },
            "Marca Verde" to { applySpan(BackgroundColorSpan(Color.parseColor("#4ADE80"))) },
            "Marca Azul" to { applySpan(BackgroundColorSpan(Color.parseColor("#60A5FA"))) }
        )))
        ctxBar.addView(makeSpinner("Transformar ▾", listOf(
            "Título 1 (H1)" to { applyHeading(26) },
            "Título 2 (H2)" to { applyHeading(21) },
            "Título 3 (H3)" to { applyHeading(18) },
            "Parágrafo Normal" to { clearSelectionFormatting() },
            "Citação \"" to { applySpan(QuoteSpan(Color.parseColor("#60A5FA"))) },
            "MAIÚSCULAS" to { convertCase("upper") },
            "minúsculas" to { convertCase("lower") },
            "Primeira Maiúscula" to { convertCase("cap") },
            "Virar Lista •" to { convertSelectionToBullets() },
            "Resumir ✨" to { summarizeSelection() }
        )))
    }

    // ==================== DEFINIÇÃO DAS 7 ABAS FUNCIONAIS UNIFICADAS ====================
    data class ToolGroup(val title: String, val items: List<Pair<String, () -> Unit>>)
    data class FuncTab(val id: String, val name: String, val quickBtns: List<Pair<String, () -> Unit>>, val groups: List<ToolGroup>)

    private fun getTabs(): List<FuncTab> = listOf(
        FuncTab("texto", "Texto",
            listOf(
                "N" to { toggleStyleSpan(Typeface.BOLD) },
                "I" to { toggleStyleSpan(Typeface.ITALIC) },
                "S" to { toggleSpan<UnderlineSpan> { UnderlineSpan() } },
                "abc" to { toggleSpan<StrikethroughSpan> { StrikethroughSpan() } }
            ),
            listOf(
                ToolGroup("Transferência ▾", listOf(
                    "📋 Copiar" to { copySelection() },
                    "✂ Recortar" to { cutSelection() },
                    "📥 Colar" to { pasteClipboard() },
                    "🖌 Pincel Formatação" to { armFormatPainter() },
                    "☑ Selecionar Tudo" to { editor.selectAll() }
                )),
                ToolGroup("Fonte ▾", buildFontMenuItems()),
                ToolGroup("Tam (pt) ▾", listOf(
                    "A+ Aumentar" to { stepFontSize(2) },
                    "A- Diminuir" to { stepFontSize(-2) }
                ) + listOf(8,9,10,11,12,14,16,18,20,24,28,36,48,72).map { pt ->
                    "$pt pt" to { applySpan(AbsoluteSizeSpan(pt, true)) }
                }),
                ToolGroup("Texto+ ▾", listOf(
                    "x² Sobrescrito" to { toggleSpan<SuperscriptSpan> { SuperscriptSpan() } },
                    "x₂ Subscrito" to { toggleSpan<SubscriptSpan> { SubscriptSpan() } },
                    "MAIÚSCULAS" to { convertCase("upper") },
                    "minúsculas" to { convertCase("lower") },
                    "Primeira Maiúscula" to { convertCase("cap") },
                    "iNVERTER" to { convertCase("invert") },
                    "==Destaque==" to { applySpan(BackgroundColorSpan(Color.parseColor("#FDE047"))); applySpan(ForegroundColorSpan(Color.BLACK)) },
                    "🧹 Limpar Formatação" to { clearSelectionFormatting() }
                )),
                ToolGroup("Cores ▾", listOf(
                    "Texto Padrão" to { applySpan(ForegroundColorSpan(Color.parseColor("#E4E4E7"))) },
                    "Texto Vermelho" to { applySpan(ForegroundColorSpan(Color.parseColor("#EF4444"))) },
                    "Texto Laranja" to { applySpan(ForegroundColorSpan(Color.parseColor("#F97316"))) },
                    "Texto Amarelo" to { applySpan(ForegroundColorSpan(Color.parseColor("#FACC15"))) },
                    "Texto Verde" to { applySpan(ForegroundColorSpan(Color.parseColor("#22C55E"))) },
                    "Texto Azul" to { applySpan(ForegroundColorSpan(Color.parseColor("#3B82F6"))) },
                    "Texto Roxo" to { applySpan(ForegroundColorSpan(Color.parseColor("#A855F7"))) },
                    "Texto Rosa" to { applySpan(ForegroundColorSpan(Color.parseColor("#EC4899"))) },
                    "Marca Amarelo" to { applySpan(BackgroundColorSpan(Color.parseColor("#FACC15"))) },
                    "Marca Verde" to { applySpan(BackgroundColorSpan(Color.parseColor("#4ADE80"))) },
                    "Marca Azul" to { applySpan(BackgroundColorSpan(Color.parseColor("#60A5FA"))) },
                    "Marca Rosa" to { applySpan(BackgroundColorSpan(Color.parseColor("#F472B6"))) },
                    "Sem Marca-Texto" to { removeSpanType(BackgroundColorSpan::class.java) }
                )),
                ToolGroup("Parágrafo ▾", listOf(
                    "⫷ Esquerda" to { applyParagraphAlign(Layout.Alignment.ALIGN_NORMAL) },
                    "☰ Centro" to { applyParagraphAlign(Layout.Alignment.ALIGN_CENTER) },
                    "⫸ Direita" to { applyParagraphAlign(Layout.Alignment.ALIGN_OPPOSITE) },
                    "→ Aumentar Recuo" to { applySpan(LeadingMarginSpan.Standard(dp(24))) },
                    "← Remover Recuo" to { removeSpanType(LeadingMarginSpan.Standard::class.java) },
                    "Espaço 1.0" to { editor.setLineSpacing(0f, 1.0f) },
                    "Espaço 1.35" to { editor.setLineSpacing(0f, 1.35f) },
                    "Espaço 1.8" to { editor.setLineSpacing(0f, 1.8f) }
                )),
                ToolGroup("Estilos ▾", listOf(
                    "Normal" to { clearSelectionFormatting() },
                    "Título 1 (H1)" to { applyHeading(26) },
                    "Título 2 (H2)" to { applyHeading(21) },
                    "Título 3 (H3)" to { applyHeading(18) },
                    "Citação \"" to { applySpan(QuoteSpan(Color.parseColor("#60A5FA"))) },
                    "`Código`" to { applySpan(CustomTypefaceSpan(Typeface.MONOSPACE)); applySpan(BackgroundColorSpan(Color.parseColor("#27272A"))) }
                )),
                ToolGroup("Listas & Tarefas ▾", listOf(
                    "• Lista Marcadores" to { toggleSpan<BulletSpan> { BulletSpan(dp(12), Color.parseColor("#60A5FA")) } },
                    "1. Lista Numerada" to { insertTextAtCursor("\n1. Item 1\n2. Item 2\n") },
                    "☐ Tarefa Pendente" to { insertTextAtCursor("\n☐ Tarefa\n") },
                    "☑ Tarefa Concluída" to { insertTextAtCursor("\n☑ Concluída\n") },
                    "[/] Em Andamento" to { insertTextAtCursor("\n[/] Em andamento\n") },
                    "[-] Cancelada" to { insertTextAtCursor("\n[-] Cancelada\n") },
                    "[>] Adiada" to { insertTextAtCursor("\n[>] Adiada\n") },
                    "[!] Importante" to { insertTextAtCursor("\n[!] Importante\n") },
                    "[?] Dúvida" to { insertTextAtCursor("\n[?] Dúvida\n") }
                )),
                ToolGroup("Assistente ▾", listOf(
                    "🔍 Localizar e Substituir" to { showFindReplaceDialog() },
                    "👔 Tom Profissional" to { insertTextAtCursor("Prezado(a), conforme alinhado: ") },
                    "📝 Resumir Seleção" to { summarizeSelection() },
                    "• Virar Lista" to { convertSelectionToBullets() }
                ))
            )
        ),
        FuncTab("blocos", "Blocos", emptyList(), listOf(
            ToolGroup("Estruturas ▾", listOf(
                "— Divisor" to { insertTextAtCursor("\n────────────────────────\n") },
                "▶ Seção / Toggle" to { insertTextAtCursor("\n▶ [Seção Expansível]\n   Conteúdo oculto...\n") },
                "◫ 2 Colunas" to { insertTextAtCursor("\n[Coluna 1]          |          [Coluna 2]\n") },
                "🍞 Breadcrumb" to { insertTextAtCursor("Cofre / Projetos / ${titleEdit.text}\n") }
            )),
            ToolGroup("Callouts (13) ▾", listOf(
                "📘 NOTE" to { insertCallout("📘 NOTE", "#1E3A8A") },
                "📄 ABSTRACT" to { insertCallout("📄 ABSTRACT", "#164E63") },
                "ℹ️ INFO" to { insertCallout("ℹ️ INFO", "#1D4ED8") },
                "☑️ TODO" to { insertCallout("☑️ TODO", "#312E81") },
                "🔥 TIP" to { insertCallout("🔥 TIP", "#134E4A") },
                "✅ SUCCESS" to { insertCallout("✅ SUCCESS", "#14532D") },
                "❓ QUESTION" to { insertCallout("❓ QUESTION", "#713F12") },
                "⚠️ WARNING" to { insertCallout("⚠️ WARNING", "#7C2D12") },
                "❌ FAILURE" to { insertCallout("❌ FAILURE", "#7F1D1D") },
                "⚡ DANGER" to { insertCallout("⚡ DANGER", "#881337") },
                "🐛 BUG" to { insertCallout("🐛 BUG", "#7F1D1D") },
                "📋 EXAMPLE" to { insertCallout("📋 EXAMPLE", "#4C1D95") },
                "💬 QUOTE" to { insertCallout("💬 QUOTE", "#27272A") }
            )),
            ToolGroup("Databases ▾", listOf(
                "🗂 Quadro Kanban (Interativo)" to { showKanbanDialog() },
                "⊞ Tabela Database" to { insertFormattedTable(3, 3) },
                "📅 Calendário" to { insertTextAtCursor("\n📅 CALENDÁRIO\nDom | Seg | Ter | Qua | Qui | Sex | Sáb\n 1  |  2  |  3  |  4  |  5  |  6  |  7\n") },
                "⏳ Timeline" to { insertTextAtCursor("\n⏳ TIMELINE\n[████ Fase 1 ████] 01/12 - 10/12\n          [████ Fase 2 ████] 08/12 - 20/12\n") },
                "🔖 Bookmark / Link" to { insertLinkPrompt() }
            )),
            ToolGroup("Props DB ▾", listOf(
                "Aa Texto","# Número","◉ Select","📊 Status","📅 Data","👤 Pessoa","☑ Checkbox","🔗 URL","𝑓 Fórmula","∑ Rollup"
            ).map { p -> p to { insertTextAtCursor("[$p] ") } })
        )),
        FuncTab("inserir", "Inserir", emptyList(), listOf(
            ToolGroup("Tabelas ▾", listOf(
                "Tabela 2×2" to { insertFormattedTable(2, 2) },
                "Tabela 3×3" to { insertFormattedTable(3, 3) },
                "Tabela 4×4" to { insertFormattedTable(4, 4) },
                "| Tabela Markdown" to { insertTextAtCursor("\n| Col A | Col B |\n| :--- | :---: |\n| Val 1 | Val 2 |\n") }
            )),
            ToolGroup("Mídia & Desenho ▾", listOf(
                "📷 Imagem da Galeria" to { imagePicker.launch("image/*") },
                "🎙 Gravar Áudio Real (Mic)" to { requestMicAndRecord() },
                "🎨 Desenho Livre (Canvas)" to { showDrawingDialog() }
            )),
            ToolGroup("Páginas & Formas ▾", listOf(
                "📕 Folha de Rosto" to { insertTextAtCursor("\n═══════════════════════\n   TÍTULO DO TRABALHO\n   Autor · 2026\n═══════════════════════\n") },
                "✂ Quebra de Página" to { insertTextAtCursor("\n════════ Quebra de Página ════════\n") },
                "⬆ Cabeçalho On/Off" to { headerView.visibility = if (headerView.visibility == View.VISIBLE) View.GONE else View.VISIBLE },
                "⬇ Rodapé On/Off" to { footerView.visibility = if (footerView.visibility == View.VISIBLE) View.GONE else View.VISIBLE },
                "# Nº Página" to { insertTextAtCursor("[Pág. 1] ") },
                "🕒 Data e Hora" to { insertTextAtCursor(SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date()) + " ") },
                "▭ Caixa / Forma" to { insertCallout("▭ CAIXA DE TEXTO", "#1E293B") }
            )),
            ToolGroup("Eq & Símbolos ▾", listOf(
                "Bhaskara" to { insertTextAtCursor("x = (-b ± √(b² - 4ac)) / 2a ") },
                "Integral ∫" to { insertTextAtCursor("∫ f(x) dx = F(b) - F(a) ") },
                "Relatividade" to { insertTextAtCursor("E = mc² ") },
                "Somatório ∑" to { insertTextAtCursor("∑(xᵢ) ") }
            ) + listOf("Ω","©","®","™","€","±","≠","≤","≥","≈","∞","→","★","✓").map { s ->
                s to { insertTextAtCursor(s) }
            })
        )),
        FuncTab("conexoes", "Conexões", emptyList(), listOf(
            ToolGroup("Links & Tags ▾", listOf(
                "[[Link para Nota]]" to { showWikilinkDialog() },
                "![[Incorporar Nota Real]]" to { showEmbedNoteDialog() },
                "#Tag" to { showTagDialog() },
                "^ID de Bloco" to { insertTextAtCursor(" ^" + UUID.randomUUID().toString().take(6)) },
                "@Pessoa" to { insertTextAtCursor("@Você ") },
                "@Hoje" to { insertTextAtCursor("@" + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) + " ") },
                "🔗 Hiperlink URL" to { insertLinkPrompt() }
            )),
            ToolGroup("Grafo & Consultas ▾", listOf(
                "🕸 Grafo Global (Todas Notas)" to { showGraphDialog() },
                "↩ Ver Backlinks" to { showBacklinksDialog() },
                "🔎 Consulta Dataview (Ao Vivo)" to { showDataviewDialog() }
            )),
            ToolGroup("YAML & Modelos ▾", listOf(
                "--- Bloco YAML" to { insertTextAtCursor("---\ntitle: ${titleEdit.text}\ndate: ${SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())}\ntags: [nota]\n---\n") },
                "📅 Nota Diária" to { insertTextAtCursor("Nota Diária — ${SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())}\n☐ Prioridade 1\n") },
                "🪪 Zettel ID" to {
                    val id = SimpleDateFormat("yyyyMMddHHmm", Locale.getDefault()).format(Date())
                    insertWikilink("$id Nota Atômica")
                },
                "🤝 Ata de Reunião" to { insertTextAtCursor("ATA DE REUNIÃO\nParticipantes:\nDecisões:\n• \n") },
                "📚 Resumo de Livro" to { insertTextAtCursor("RESUMO DE LIVRO\nAutor:\nIdeia Central:\n") }
            ))
        )),
        FuncTab("pagina", "Página", emptyList(), listOf(
            ToolGroup("Arquivo & Exportar ▾", listOf(
                "📄 Nova Nota" to { createNewNote() },
                "📘 Exportar .doc" to { exportNote("doc") },
                "📝 Exportar .md" to { exportNote("md") },
                "📄 Exportar .txt" to { exportNote("txt") },
                "ℹ Estatísticas" to { showStatsDialog() }
            )),
            ToolGroup("Design & Layout ▾", listOf(
                "Tema Escuro Padrão" to { applyPageTheme("#141418", "#E4E4E7", Typeface.SANS_SERIF) },
                "Tema Papel Creme" to { applyPageTheme("#FEFCE8", "#18181B", Typeface.SERIF) },
                "Tema Azul Noite" to { applyPageTheme("#0F172A", "#E2E8F0", Typeface.SANS_SERIF) },
                "Margem Normal" to { pageContainer.setPadding(dp(16), dp(16), dp(16), dp(24)) },
                "Margem Estreita" to { pageContainer.setPadding(dp(6), dp(8), dp(6), dp(12)) },
                "Margem Larga" to { pageContainer.setPadding(dp(32), dp(24), dp(32), dp(24)) }
            ))
        )),
        FuncTab("referencias", "Referências", emptyList(), listOf(
            ToolGroup("Sumário & Citações ▾", listOf(
                "📑 Sumário Automático" to { insertTOC() },
                "¹ Nota de Rodapé" to { insertTextAtCursor("[Nota¹] ") },
                "📚 Citação ABNT" to { insertTextAtCursor("(AUTOR, 2026, p. 12) ") },
                "📚 Citação APA" to { insertTextAtCursor("(Author, 2026) ") },
                "📖 Bibliografia" to { insertTextAtCursor("\nREFERÊNCIAS\nSOBRENOME, Nome. Título. Editora, 2026.\n") }
            )),
            ToolGroup("Mala Direta ▾", listOf(
                "+ {{Nome}}" to { insertTextAtCursor("{{Nome}} ") },
                "+ {{Sobrenome}}" to { insertTextAtCursor("{{Sobrenome}} ") },
                "+ {{Email}}" to { insertTextAtCursor("{{Email}} ") },
                "+ {{Empresa}}" to { insertTextAtCursor("{{Empresa}} ") },
                "👁 Visualizar Mesclagem" to { previewMailMerge() }
            ))
        )),
        FuncTab("revisao", "Revisão", emptyList(), listOf(
            ToolGroup("Alterações & Voz ▾", listOf(
                "📝 Controlar Alterações On/Off" to { toggleTrackChanges() },
                "✔ Aceitar Alterações" to { resolveTrackChanges(true) },
                "✖ Rejeitar Alterações" to { resolveTrackChanges(false) },
                "💬 Novo Comentário" to { insertCallout("💬 COMENTÁRIO", "#7C2D12") },
                "🔊 Ler em Voz Alta" to { speakText() },
                "⏹ Parar Leitura" to { tts?.stop() },
                "🔒 Bloquear/Desbloquear Edição" to { toggleLock() }
            )),
            ToolGroup("Exibir & Zoom ▾", listOf(
                "📏 Régua On/Off" to { rulerView.visibility = if (rulerView.visibility == View.VISIBLE) View.GONE else View.VISIBLE },
                "🧭 Navegação por Títulos" to { showNavigationDialog() },
                "🔎 Zoom +" to { zoomScale = min(1.8f, zoomScale + 0.15f); editor.textSize = 16f * zoomScale },
                "🔎 Zoom -" to { zoomScale = max(0.7f, zoomScale - 0.15f); editor.textSize = 16f * zoomScale },
                "🔎 Zoom 100%" to { zoomScale = 1.0f; editor.textSize = 16f }
            ))
        ))
    )

    private fun buildFontMenuItems(): List<Pair<String, () -> Unit>> {
        val base = mutableListOf<Pair<String, () -> Unit>>(
            "➕ Importar Fonte (.ttf/.otf)" to { fontPicker.launch(arrayOf("*/*")) },
            "Sans-Serif (Padrão)" to { applySpan(CustomTypefaceSpan(Typeface.SANS_SERIF)) },
            "Serif (Acadêmica)" to { applySpan(CustomTypefaceSpan(Typeface.SERIF)) },
            "Monospace (Código)" to { applySpan(CustomTypefaceSpan(Typeface.MONOSPACE)) },
            "Sans-Serif Condensed" to { applySpan(CustomTypefaceSpan(Typeface.create("sans-serif-condensed", Typeface.NORMAL))) },
            "Sans-Serif Light" to { applySpan(CustomTypefaceSpan(Typeface.create("sans-serif-light", Typeface.NORMAL))) },
            "Sans-Serif Medium" to { applySpan(CustomTypefaceSpan(Typeface.create("sans-serif-medium", Typeface.NORMAL))) },
            "Sans-Serif Black" to { applySpan(CustomTypefaceSpan(Typeface.create("sans-serif-black", Typeface.NORMAL))) },
            "Cursiva" to { applySpan(CustomTypefaceSpan(Typeface.create("cursive", Typeface.NORMAL))) },
            "Casual" to { applySpan(CustomTypefaceSpan(Typeface.create("casual", Typeface.NORMAL))) }
        )
        customFonts.forEach { (name, tf) ->
            base.add("⭐ $name" to { applySpan(CustomTypefaceSpan(tf)) })
        }
        return base
    }

    // ==================== RENDERIZADOR DOS 2 MODELOS ====================
    private fun renderTabs() {
        tabsBar.removeAllViews()
        getTabs().forEach { tab ->
            val active = tab.id == activeTabId
            val b = makeBtn(tab.name, if (active) "#2563EB" else "#18181B") {
                activeTabId = tab.id
                renderTabs()
                renderToolsRow()
            }
            tabsBar.addView(b)
        }
    }

    private fun renderToolsRow() {
        toolsRow.removeAllViews()
        val tab = getTabs().find { it.id == activeTabId } ?: return

        tab.quickBtns.forEach { (lbl, fn) -> toolsRow.addView(makeBtn(lbl, "#27272A", fn)) }

        if (viewModeSelects) {
            tab.groups.forEach { grp ->
                toolsRow.addView(makeSpinner(grp.title, grp.items))
            }
        } else {
            tab.groups.forEach { grp ->
                grp.items.forEach { (lbl, fn) ->
                    toolsRow.addView(makeBtn(lbl, "#27272A", fn))
                }
            }
        }
    }

    private fun toggleViewMode() {
        viewModeSelects = !viewModeSelects
        btnMode.text = if (viewModeSelects) "📦 Caixas" else "🔘 Botões"
        renderToolsRow()
    }

    // ==================== MANIPULAÇÃO DE TEXTO E SPANS NATIVOS ====================
    private fun ensureSelectionOrZeroWidth(): Pair<Int, Int> {
        val text = editor.text ?: return 0 to 0
        var s = editor.selectionStart.coerceAtLeast(0)
        var e = editor.selectionEnd.coerceAtLeast(0)
        if (s > e) { val tmp = s; s = e; e = tmp }
        if (s == e) {
            isInternalEdit = true
            text.insert(s, "\u200B")
            isInternalEdit = false
            editor.setSelection(s + 1)
            e = s + 1
        }
        return s to e
    }

    private fun applySpan(span: Any) {
        val (s, e) = ensureSelectionOrZeroWidth()
        editor.text?.setSpan(span, s, e, Spannable.SPAN_EXCLUSIVE_INCLUSIVE)
        saveCurrentNote()
    }

    private fun toggleStyleSpan(style: Int) {
        val text = editor.text ?: return
        val (s, e) = ensureSelectionOrZeroWidth()
        val existing = text.getSpans(s, e, StyleSpan::class.java).filter { it.style == style }
        if (existing.isNotEmpty() && e - s > 1) {
            existing.forEach { text.removeSpan(it) }
        } else {
            text.setSpan(StyleSpan(style), s, e, Spannable.SPAN_EXCLUSIVE_INCLUSIVE)
        }
        saveCurrentNote()
    }

    private inline fun <reified T> toggleSpan(factory: () -> T) {
        val text = editor.text ?: return
        val (s, e) = ensureSelectionOrZeroWidth()
        val existing = text.getSpans(s, e, T::class.java)
        if (existing.isNotEmpty() && e - s > 1) {
            existing.forEach { text.removeSpan(it) }
        } else {
            text.setSpan(factory(), s, e, Spannable.SPAN_EXCLUSIVE_INCLUSIVE)
        }
        saveCurrentNote()
    }

    private fun <T> removeSpanType(clazz: Class<T>) {
        val text = editor.text ?: return
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        if (e > s) text.getSpans(s, e, clazz).forEach { text.removeSpan(it) }
        saveCurrentNote()
    }

    private fun clearSelectionFormatting() {
        val text = editor.text ?: return
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        if (e <= s) return
        text.getSpans(s, e, CharacterStyle::class.java).forEach { text.removeSpan(it) }
        text.getSpans(s, e, ParagraphStyle::class.java).forEach { text.removeSpan(it) }
        saveCurrentNote()
    }

    private fun applyHeading(sp: Int) {
        applySpan(AbsoluteSizeSpan(sp, true))
        applySpan(StyleSpan(Typeface.BOLD))
    }

    private fun applyParagraphAlign(align: Layout.Alignment) {
        val text = editor.text ?: return
        val pos = editor.selectionStart.coerceAtLeast(0)
        var lineStart = text.lastIndexOf('\n', pos - 1) + 1
        if (lineStart < 0) lineStart = 0
        var lineEnd = text.indexOf('\n', pos)
        if (lineEnd < 0) lineEnd = text.length
        text.getSpans(lineStart, lineEnd, AlignmentSpan.Standard::class.java).forEach { text.removeSpan(it) }
        text.setSpan(AlignmentSpan.Standard(align), lineStart, lineEnd, Spannable.SPAN_INCLUSIVE_INCLUSIVE)
        saveCurrentNote()
    }

    private fun stepFontSize(delta: Int) {
        val text = editor.text ?: return
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        val spans = text.getSpans(s, e, AbsoluteSizeSpan::class.java)
        val cur = spans.lastOrNull()?.size ?: 16
        val next = (cur + delta).coerceIn(8, 72)
        applySpan(AbsoluteSizeSpan(next, true))
    }

    private fun convertCase(mode: String) {
        val text = editor.text ?: return
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        if (e <= s) return
        val str = text.subSequence(s, e).toString()
        val conv = when (mode) {
            "upper" -> str.uppercase()
            "lower" -> str.lowercase()
            "cap" -> str.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            else -> str.map { if (it.isUpperCase()) it.lowercaseChar() else it.uppercaseChar() }.joinToString("")
        }
        text.replace(s, e, conv)
        editor.setSelection(s, s + conv.length)
        saveCurrentNote()
    }

    private fun convertSelectionToBullets() {
        val text = editor.text ?: return
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        if (e <= s) return
        val lines = text.subSequence(s, e).toString().split("\n").joinToString("\n") { "• ${it.trim()}" }
        text.replace(s, e, lines)
        saveCurrentNote()
    }

    private fun summarizeSelection() {
        val text = editor.text ?: return
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        val raw = if (e > s) text.subSequence(s, e).toString() else text.toString()
        insertCallout("✨ RESUMO: ${raw.take(80)}...", "#1E3A8A")
    }

    private fun insertTextAtCursor(str: String) {
        val text = editor.text ?: return
        val pos = editor.selectionStart.coerceAtLeast(0)
        text.insert(pos, str)
        editor.setSelection((pos + str.length).coerceAtMost(text.length))
        saveCurrentNote()
    }

    private fun insertCallout(header: String, bgHex: String) {
        val text = editor.text ?: return
        val pos = editor.selectionStart.coerceAtLeast(0)
        val block = "\n$header\nEscreva aqui...\n"
        text.insert(pos, block)
        text.setSpan(BackgroundColorSpan(Color.parseColor(bgHex)), pos + 1, pos + block.length - 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        saveCurrentNote()
    }

    private fun insertFormattedTable(rows: Int, cols: Int) {
        val sb = StringBuilder("\n")
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                sb.append(if (r == 0) " Col ${c + 1} " else " Dado  ")
                if (c < cols - 1) sb.append("|")
            }
            sb.append("\n")
            if (r == 0) sb.append("-".repeat(cols * 8)).append("\n")
        }
        insertTextAtCursor(sb.toString())
    }

    // ==================== PINCEL, TRANSFERÊNCIA & REVISÃO ====================
    private fun copySelection() {
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        if (e <= s) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("texto", editor.text?.subSequence(s, e)))
        toast("Copiado")
    }

    private fun cutSelection() {
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        if (e <= s) return
        copySelection()
        editor.text?.delete(s, e)
    }

    private fun pasteClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val txt = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: return
        insertTextAtCursor(txt)
    }

    private fun armFormatPainter() {
        val pos = editor.selectionStart.coerceAtLeast(0)
        val text = editor.text ?: return
        val fg = text.getSpans(pos, pos, ForegroundColorSpan::class.java).lastOrNull()?.foregroundColor
        val sz = text.getSpans(pos, pos, AbsoluteSizeSpan::class.java).lastOrNull()?.size?.toFloat()
        copiedStyle = Triple(fg, null, sz)
        painterArmed = true
        toast("Pincel ativo: selecione o texto alvo")
    }

    private fun applyFormatPainterOnWord(pos: Int) {
        painterArmed = false
        val style = copiedStyle ?: return
        style.first?.let { applySpan(ForegroundColorSpan(it)) }
        style.third?.let { applySpan(AbsoluteSizeSpan(it.toInt(), true)) }
    }

    private fun toggleTrackChanges() {
        trackChanges = !trackChanges
        toast(if (trackChanges) "Controle de Alterações: LIGADO" else "Controle de Alterações: DESLIGADO")
    }

    private fun resolveTrackChanges(accept: Boolean) {
        val text = editor.text ?: return
        val green = Color.parseColor("#4ADE80")
        val red = Color.parseColor("#F87171")
        text.getSpans(0, text.length, ForegroundColorSpan::class.java).forEach { sp ->
            val s = text.getSpanStart(sp)
            val e = text.getSpanEnd(sp)
            if (s < 0 || e < s) return@forEach
            if (sp.foregroundColor == green) {
                text.removeSpan(sp)
                text.getSpans(s, e, UnderlineSpan::class.java).forEach { text.removeSpan(it) }
                if (!accept) text.delete(s, e)
            } else if (sp.foregroundColor == red) {
                text.removeSpan(sp)
                text.getSpans(s, e, StrikethroughSpan::class.java).forEach { text.removeSpan(it) }
                if (accept) text.delete(s, e)
            }
        }
        saveCurrentNote()
    }

    private fun speakText() {
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        val txt = if (e > s) editor.text?.subSequence(s, e).toString() else editor.text.toString()
        if (txt.isNotBlank()) tts?.speak(txt, TextToSpeech.QUEUE_FLUSH, null, "read")
    }

    private fun toggleLock() {
        pageLocked = !pageLocked
        editor.isEnabled = !pageLocked
        toast(if (pageLocked) "Edição bloqueada" else "Edição liberada")
    }

    // ==================== IMAGENS, FONTES, ÁUDIO REAL & CANVAS NATIVO ====================
    private fun insertImageFromUri(uri: Uri) {
        try {
            val stream = contentResolver.openInputStream(uri) ?: return
            val bmp = BitmapFactory.decodeStream(stream) ?: return
            insertBitmapIntoEditor(bmp)
        } catch (e: Exception) {
            toast("Erro ao carregar imagem")
        }
    }

    private fun insertBitmapIntoEditor(raw: Bitmap) {
        val maxW = 700
        val scale = if (raw.width > maxW) maxW.toFloat() / raw.width else 1f
        val bmp = Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt(), (raw.height * scale).toInt(), true)

        val dir = File(filesDir, "media").apply { mkdirs() }
        val file = File(dir, "img_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }

        val drawable = BitmapDrawable(resources, bmp)
        drawable.setBounds(0, 0, bmp.width, bmp.height)
        val pos = editor.selectionStart.coerceAtLeast(0)
        editor.text?.insert(pos, "\n￼\n")
        editor.text?.setSpan(ImageSpan(drawable, file.absolutePath), pos + 1, pos + 2, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        saveCurrentNote()
    }

    private fun importFontFromUri(uri: Uri) {
        try {
            val dir = File(filesDir, "fonts").apply { mkdirs() }
            val name = "Fonte_${System.currentTimeMillis() % 10000}"
            val file = File(dir, "$name.ttf")
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output) }
            }
            val tf = Typeface.createFromFile(file)
            customFonts.add(name to tf)
            applySpan(CustomTypefaceSpan(tf))
            renderToolsRow()
            toast("Fonte importada!")
        } catch (e: Exception) {
            toast("Selecione um arquivo .ttf ou .otf válido")
        }
    }

    private fun requestMicAndRecord() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) showAudioRecorderDialog()
        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun showAudioRecorderDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        val status = TextView(this).apply { text = "Toque em Gravar para iniciar"; setTextColor(Color.WHITE) }
        val btnRec = makeBtn("● Gravar", "#DC2626") {}
        val btnStop = makeBtn("⏹ Parar e Inserir na Nota", "#2563EB") {}
        btnStop.isEnabled = false
        layout.addView(status)
        layout.addView(btnRec)
        layout.addView(btnStop)

        val dlg = AlertDialog.Builder(this).setTitle("Gravador de Áudio").setView(layout).create()

        btnRec.setOnClickListener {
            try {
                val dir = File(filesDir, "audio").apply { mkdirs() }
                val file = File(dir, "rec_${System.currentTimeMillis()}.m4a")
                currentRecordingPath = file.absolutePath
                mediaRecorder = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()).apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setOutputFile(file.absolutePath)
                    prepare()
                    start()
                }
                btnRec.isEnabled = false
                btnStop.isEnabled = true
                status.text = "Gravando..."
            } catch (e: Exception) {
                status.text = "Erro ao iniciar microfone"
            }
        }

        btnStop.setOnClickListener {
            try {
                mediaRecorder?.stop()
                mediaRecorder?.release()
            } catch (_: Exception) {}
            mediaRecorder = null
            currentRecordingPath?.let { path ->
                val label = " ▶ [Áudio Gravado] "
                val pos = editor.selectionStart.coerceAtLeast(0)
                editor.text?.insert(pos, "\n$label\n")
                editor.text?.setSpan(object : ClickableSpan() {
                    override fun onClick(widget: View) { playAudio(path) }
                }, pos + 1, pos + label.length + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                saveCurrentNote()
            }
            dlg.dismiss()
        }
        dlg.show()
    }

    private fun playAudio(path: String) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                start()
            }
            toast("Reproduzindo áudio...")
        } catch (e: Exception) {
            toast("Arquivo de áudio não encontrado")
        }
    }

    private fun showDrawingDialog() {
        var penColor = Color.parseColor("#60A5FA")
        var penWidth = 6f
        val strokes = mutableListOf<Triple<Path, Int, Float>>()
        var curPath = Path()

        val canvasView = object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.parseColor("#09090B"))
                strokes.forEach { (p, c, w) ->
                    paint.color = c; paint.strokeWidth = w
                    canvas.drawPath(p, paint)
                }
                paint.color = penColor; paint.strokeWidth = penWidth
                canvas.drawPath(curPath, paint)
            }
            override fun onTouchEvent(ev: MotionEvent): Boolean {
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { curPath = Path(); curPath.moveTo(ev.x, ev.y) }
                    MotionEvent.ACTION_MOVE -> curPath.lineTo(ev.x, ev.y)
                    MotionEvent.ACTION_UP -> { strokes.add(Triple(curPath, penColor, penWidth)); curPath = Path() }
                }
                invalidate()
                return true
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(240))
        }

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        controls.addView(makeBtn("🔵", "#1E3A8A") { penColor = Color.parseColor("#60A5FA"); penWidth = 6f })
        controls.addView(makeBtn("🔴", "#7F1D1D") { penColor = Color.parseColor("#F87171"); penWidth = 6f })
        controls.addView(makeBtn("🟢", "#14532D") { penColor = Color.parseColor("#4ADE80"); penWidth = 6f })
        controls.addView(makeBtn("🟡", "#713F12") { penColor = Color.argb(140, 250, 204, 21); penWidth = 22f })
        controls.addView(makeBtn("🧹", "#27272A") { strokes.clear(); canvasView.invalidate() })

        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(10), dp(10), dp(10)) }
        box.addView(canvasView)
        box.addView(controls)

        AlertDialog.Builder(this)
            .setTitle("Desenho Livre")
            .setView(box)
            .setPositiveButton("Inserir na Nota") { _, _ ->
                val bmp = Bitmap.createBitmap(canvasView.width.coerceAtLeast(100), canvasView.height.coerceAtLeast(100), Bitmap.Config.ARGB_8888)
                canvasView.draw(Canvas(bmp))
                insertBitmapIntoEditor(bmp)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ==================== WIKILINKS, GRAFO, BACKLINKS, DATAVIEW & KANBAN ====================
    private fun wrapSelectionAsWikilink() {
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        val title = if (e > s) editor.text?.subSequence(s, e).toString() else "Nova Nota"
        if (e > s) editor.text?.delete(s, e)
        insertWikilink(title)
    }

    private fun insertWikilink(title: String) {
        val tag = "[[$title]]"
        val pos = editor.selectionStart.coerceAtLeast(0)
        editor.text?.insert(pos, "$tag ")
        reapplySemanticSpans()
        saveCurrentNote()
    }

    private fun wrapSelectionAsTag() {
        val s = editor.selectionStart.coerceAtLeast(0)
        val e = editor.selectionEnd.coerceAtLeast(0)
        val txt = (if (e > s) editor.text?.subSequence(s, e).toString() else "tag").trim().replace(" ", "-")
        if (e > s) editor.text?.delete(s, e)
        val pos = editor.selectionStart.coerceAtLeast(0)
        editor.text?.insert(pos, "#${txt.removePrefix("#")} ")
        reapplySemanticSpans()
        saveCurrentNote()
    }

    private fun reapplySemanticSpans() {
        val editable = editor.text ?: return
        val full = editable.toString()

        val wikiRegex = Regex("\\[\\[([^\\]]+)]]")
        wikiRegex.findAll(full).forEach { m ->
            val noteName = m.groupValues[1]
            editable.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) { openOrCreateNoteByTitle(noteName) }
                override fun updateDrawState(ds: TextPaint) {
                    ds.color = Color.parseColor("#A78BFA")
                    ds.isUnderlineText = true
                }
            }, m.range.first, m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        val tagRegex = Regex("#[\\p{L}0-9_-]+")
        tagRegex.findAll(full).forEach { m ->
            editable.setSpan(ForegroundColorSpan(Color.parseColor("#93C5FD")), m.range.first, m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun showWikilinkDialog() {
        val titles = vault.map { it.title }.toTypedArray()
        val input = EditText(this).apply { hint = "Ou digite o nome de uma nova nota..." }
        val list = ListView(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_list_item_1, titles)
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(8)) }
        box.addView(input)
        box.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(180)))

        val dlg = AlertDialog.Builder(this).setTitle("Ligar Nota [[ ]]").setView(box)
            .setPositiveButton("Inserir") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) insertWikilink(name)
            }.create()
        list.setOnItemClickListener { _, _, pos, _ -> insertWikilink(titles[pos]); dlg.dismiss() }
        dlg.show()
    }

    private fun showEmbedNoteDialog() {
        val titles = vault.map { it.title }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Incorporar Conteúdo de Nota")
            .setItems(titles) { _, which ->
                val target = vault[which]
                val plain = HtmlCompat.fromHtml(target.htmlContent, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
                insertCallout("![[${target.title}]]\n$plain", "#2E1065")
            }.show()
    }

    private fun showTagDialog() {
        val inp = EditText(this).apply { setText("projeto") }
        AlertDialog.Builder(this).setTitle("Inserir #Tag").setView(inp)
            .setPositiveButton("Inserir") { _, _ ->
                val t = inp.text.toString().trim().removePrefix("#").replace(" ", "-")
                if (t.isNotEmpty()) {
                    insertTextAtCursor("#$t ")
                    reapplySemanticSpans()
                }
            }.show()
    }

    private fun showGraphDialog() {
        lateinit var dlg: AlertDialog
        val graphView = object : View(this) {
            private val positions = mutableListOf<Triple<NoteItem, Float, Float>>()
            private val pNode = Paint(Paint.ANTI_ALIAS_FLAG)
            private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#7C3AED"); strokeWidth = 3f }
            private val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = dp(11).toFloat() }

            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.parseColor("#09090B"))
                positions.clear()
                val cx = width / 2f; val cy = height / 2f
                val rx = width * 0.34f; val ry = height * 0.32f
                vault.forEachIndexed { i, n ->
                    val ang = (i.toDouble() / max(1, vault.size)) * Math.PI * 2
                    val nx = if (vault.size == 1) cx else cx + (cos(ang) * rx).toFloat()
                    val ny = if (vault.size == 1) cy else cy + (sin(ang) * ry).toFloat()
                    positions.add(Triple(n, nx, ny))
                }
                positions.forEach { (src, sx, sy) ->
                    Regex("\\[\\[([^\\]]+)]]").findAll(src.htmlContent).forEach { m ->
                        val tgtName = m.groupValues[1].lowercase()
                        val tgt = positions.find { it.first.title.lowercase() == tgtName }
                        if (tgt != null) canvas.drawLine(sx, sy, tgt.second, tgt.third, pLine)
                    }
                }
                positions.forEach { (n, x, y) ->
                    pNode.color = if (n.id == currentNoteId) Color.parseColor("#3B82F6") else Color.parseColor("#A78BFA")
                    canvas.drawCircle(x, y, dp(10).toFloat(), pNode)
                    canvas.drawText(n.title.take(14), x + dp(12), y + dp(4), pText)
                }
            }

            override fun onTouchEvent(ev: MotionEvent): Boolean {
                if (ev.action == MotionEvent.ACTION_UP) {
                    val hit = positions.find { hypot(it.second - ev.x, it.third - ev.y) < dp(24) }
                    if (hit != null) {
                        saveCurrentNote()
                        openNoteById(hit.first.id)
                        dlg.dismiss()
                    }
                }
                return true
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)) }

        dlg = AlertDialog.Builder(this).setTitle("Grafo Global (Toque num nó)").setView(graphView)
            .setNegativeButton("Fechar", null).create()
        dlg.show()
    }

    private fun showBacklinksDialog() {
        val cur = titleEdit.text.toString().lowercase()
        val matches = vault.filter { it.id != currentNoteId && it.htmlContent.lowercase().contains("[[$cur]]") }
        if (matches.isEmpty()) { toast("Nenhuma outra nota cita esta página."); return }
        val titles = matches.map { "↩ ${it.title}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Backlinks")
            .setItems(titles) { _, i -> saveCurrentNote(); openNoteById(matches[i].id) }.show()
    }

    private fun showDataviewDialog() {
        val inp = EditText(this).apply { hint = "Filtrar por #tag ou palavra"; setText("#") }
        val list = ListView(this)
        val refresh = {
            val q = inp.text.toString().lowercase()
            val hits = vault.filter { (it.title + " " + it.htmlContent).lowercase().contains(q) }
            list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, hits.map { "📄 ${it.title}" })
            list.setOnItemClickListener { _, _, i, _ -> saveCurrentNote(); openNoteById(hits[i].id) }
        }
        inp.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { refresh() }
        })
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        box.addView(inp); box.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)))
        refresh()
        AlertDialog.Builder(this).setTitle("Consulta no Cofre (Dataview)").setView(box).setNegativeButton("Fechar", null).show()
    }

    private fun showKanbanDialog() {
        val prefs = getSharedPreferences("kanban_db", Context.MODE_PRIVATE)
        val key = "kb_$currentNoteId"
        val json = JSONObject(prefs.getString(key, """{"todo":["Definir metas"],"doing":["Em execução"],"done":["Concluído"]}""")!!)
        val cols = listOf("todo" to "🔴 A Fazer", "doing" to "🟡 Fazendo", "done" to "🟢 Feito")

        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(10), dp(10), dp(10)) }
        lateinit var renderBoard: () -> Unit
        renderBoard = {
            container.removeAllViews()
            prefs.edit().putString(key, json.toString()).apply()
            cols.forEachIndexed { colIdx, (k, title) ->
                val arr = json.optJSONArray(k) ?: JSONArray()
                val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                head.addView(TextView(this).apply { text = title; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
                head.addView(makeBtn("+ Card", "#2563EB") {
                    val inp = EditText(this)
                    AlertDialog.Builder(this).setTitle("Novo Card").setView(inp).setPositiveButton("Adicionar") { _, _ ->
                        if (inp.text.isNotBlank()) { arr.put(inp.text.toString()); json.put(k, arr); renderBoard() }
                    }.show()
                })
                container.addView(head)
                for (i in 0 until arr.length()) {
                    val cardRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Color.parseColor("#27272A")); setPadding(dp(8), dp(4), dp(8), dp(4)) }
                    cardRow.addView(TextView(this).apply { text = arr.getString(i); setTextColor(Color.WHITE); layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
                    if (colIdx > 0) cardRow.addView(makeBtn("◀", "#3F3F46") {
                        val txt = arr.remove(i).toString()
                        json.getJSONArray(cols[colIdx - 1].first).put(txt); renderBoard()
                    })
                    if (colIdx < 2) cardRow.addView(makeBtn("▶", "#3F3F46") {
                        val txt = arr.remove(i).toString()
                        json.getJSONArray(cols[colIdx + 1].first).put(txt); renderBoard()
                    })
                    cardRow.addView(makeBtn("✕", "#7F1D1D") { arr.remove(i); renderBoard() })
                    container.addView(cardRow)
                }
            }
        }
        renderBoard()
        val scroll = ScrollView(this).apply { addView(container) }
        AlertDialog.Builder(this).setTitle("Quadro Kanban").setView(scroll)
            .setPositiveButton("Inserir na Nota") { _, _ ->
                val sb = StringBuilder("\n🗂 QUADRO KANBAN\n")
                cols.forEach { (k, t) -> sb.append("$t: ${json.optJSONArray(k)}\n") }
                insertTextAtCursor(sb.toString())
            }.setNegativeButton("Fechar", null).show()
    }

    // ==================== DIÁLOGOS AUXILIARES ====================
    private fun showSearchDialog() {
        val all = mutableListOf<Triple<String, String, () -> Unit>>()
        getTabs().forEach { tab ->
            tab.groups.forEach { grp ->
                grp.items.forEach { (lbl, fn) -> all.add(Triple(tab.name, lbl, fn)) }
            }
        }
        val inp = EditText(this).apply { hint = "Buscar recurso (fonte, áudio, kanban, grafo...)" }
        val list = ListView(this)
        var currentFiltered = all.toList()
        val update = { q: String ->
            currentFiltered = all.filter { (it.first + " " + it.second).contains(q, ignoreCase = true) }.take(35)
            list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, currentFiltered.map { "[${it.first}] ${it.second}" })
        }
        inp.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { update(s.toString()) }
        })
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        box.addView(inp); box.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(240)))
        update("")
        val dlg = AlertDialog.Builder(this).setTitle("Buscar Ferramenta").setView(box).create()
        list.setOnItemClickListener { _, _, pos, _ -> dlg.dismiss(); currentFiltered[pos].third() }
        dlg.show()
    }

    private fun showFindReplaceDialog() {
        val f = EditText(this).apply { hint = "Localizar..." }
        val r = EditText(this).apply { hint = "Substituir por..." }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(8)) }
        box.addView(f); box.addView(r)
        AlertDialog.Builder(this).setTitle("Localizar e Substituir").setView(box)
            .setPositiveButton("Substituir Tudo") { _, _ ->
                val findStr = f.text.toString()
                val repStr = r.text.toString()
                val ed = editor.text ?: return@setPositiveButton
                if (findStr.isEmpty()) return@setPositiveButton
                var idx = ed.indexOf(findStr)
                while (idx >= 0) {
                    ed.replace(idx, idx + findStr.length, repStr)
                    idx = ed.indexOf(findStr, idx + repStr.length)
                }
                saveCurrentNote()
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun showNavigationDialog() {
        val lines = editor.text.toString().split("\n").filter { it.isNotBlank() }.take(25)
        if (lines.isEmpty()) { toast("Documento vazio"); return }
        AlertDialog.Builder(this).setTitle("Navegação por Linhas")
            .setItems(lines.map { it.take(40) }.toTypedArray()) { _, i ->
                val idx = editor.text.toString().indexOf(lines[i])
                if (idx >= 0) editor.setSelection(idx)
            }.show()
    }

    private fun insertLinkPrompt() {
        val inp = EditText(this).apply { setText("https://") }
        AlertDialog.Builder(this).setTitle("Inserir Link").setView(inp)
            .setPositiveButton("Aplicar") { _, _ ->
                val url = inp.text.toString().trim()
                val s = editor.selectionStart.coerceAtLeast(0)
                val e = editor.selectionEnd.coerceAtLeast(0)
                if (e > s) editor.text?.setSpan(URLSpan(url), s, e, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                else insertTextAtCursor("$url ")
                saveCurrentNote()
            }.show()
    }

    private fun insertTOC() {
        val headings = editor.text.toString().split("\n").filter { it.length in 3..45 }
        val toc = "\n📑 SUMÁRIO\n" + (if (headings.isEmpty()) "(Sem títulos)" else headings.joinToString("\n") { "• $it" }) + "\n"
        insertTextAtCursor(toc)
    }

    private fun previewMailMerge() {
        val preview = editor.text.toString()
            .replace("{{Nome}}", "Maria")
            .replace("{{Sobrenome}}", "Silva")
            .replace("{{Email}}", "maria@empresa.com")
            .replace("{{Empresa}}", "Tech Brasil")
            .replace("{{Data}}", SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()))
        AlertDialog.Builder(this).setTitle("Prévia Mala Direta").setMessage(preview).setPositiveButton("OK", null).show()
    }

    private fun applyPageTheme(bg: String, fg: String, tf: Typeface) {
        pageContainer.setBackgroundColor(Color.parseColor(bg))
        editor.setTextColor(Color.parseColor(fg))
        editor.typeface = tf
    }

    private fun showStatsDialog() {
        val txt = editor.text.toString().trim()
        val words = if (txt.isEmpty()) 0 else txt.split(Regex("\\s+")).size
        AlertDialog.Builder(this).setTitle("Estatísticas")
            .setMessage("Título: ${titleEdit.text}\nPalavras: $words\nCaracteres: ${txt.length}\nNotas no Cofre: ${vault.size}")
            .setPositiveButton("OK", null).show()
    }

    private fun exportNote(ext: String) {
        val name = (titleEdit.text.toString().ifBlank { "nota" }) + ".$ext"
        pendingExportContent = when (ext) {
            "doc" -> "<html xmlns:w='urn:schemas-microsoft-com:office:word'><body>${HtmlCompat.toHtml(editor.text!!, HtmlCompat.TO_HTML_PARAGRAPH_LINES_CONSECUTIVE)}</body></html>"
            else -> editor.text.toString()
        }
        exportPicker.launch(name)
    }

    // ==================== PERSISTÊNCIA OFFLINE DO COFRE ====================
    private fun initVault() {
        val prefs = getSharedPreferences("native_vault", Context.MODE_PRIVATE)
        val raw = prefs.getString("notes_json", null)
        if (raw != null) {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                vault.add(NoteItem(o.getString("id"), o.getString("title"), o.getString("html"), o.getLong("updatedAt")))
            }
        }
        if (vault.isEmpty()) {
            vault.add(NoteItem("n1", "Nota Principal", "Bem-vindo ao Editor Nativo!<br>Toque na tela para abrir o teclado e a barra acima dele. Você também pode abrir [[Guia Rápido]] #inicio", System.currentTimeMillis()))
            vault.add(NoteItem("n2", "Guia Rápido", "Esta é uma nota real salva offline no Android. Volte para [[Nota Principal]]", System.currentTimeMillis()))
            persistVault()
        }
        openNoteById(vault[0].id)
    }

    private fun persistVault() {
        val arr = JSONArray()
        vault.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id); put("title", n.title); put("html", n.htmlContent); put("updatedAt", n.updatedAt)
            })
        }
        getSharedPreferences("native_vault", Context.MODE_PRIVATE).edit().putString("notes_json", arr.toString()).apply()
    }

    private fun saveCurrentNote() {
        val note = vault.find { it.id == currentNoteId } ?: return
        note.title = titleEdit.text.toString().ifBlank { "Sem Título" }
        note.htmlContent = HtmlCompat.toHtml(editor.text ?: SpannableString(""), HtmlCompat.TO_HTML_PARAGRAPH_LINES_CONSECUTIVE)
        note.updatedAt = System.currentTimeMillis()
        persistVault()
        val txt = editor.text.toString().trim()
        val words = if (txt.isEmpty()) 0 else txt.split(Regex("\\s+")).size
        statsText.text = "$words pal · ✓"
    }

    private fun openNoteById(id: String) {
        val note = vault.find { it.id == id } ?: return
        currentNoteId = note.id
        isInternalEdit = true
        titleEdit.setText(note.title)
        val imageGetter = Html.ImageGetter { src ->
            val bmp = BitmapFactory.decodeFile(src)
            if (bmp != null) BitmapDrawable(resources, bmp).apply { setBounds(0, 0, bmp.width, bmp.height) }
            else null
        }
        editor.setText(HtmlCompat.fromHtml(note.htmlContent, HtmlCompat.FROM_HTML_MODE_COMPACT, imageGetter, null))
        reapplySemanticSpans()
        isInternalEdit = false
        val txt = editor.text.toString().trim()
        statsText.text = "${if (txt.isEmpty()) 0 else txt.split(Regex("\\s+")).size} pal"
    }

    private fun openOrCreateNoteByTitle(name: String) {
        saveCurrentNote()
        val existing = vault.find { it.title.equals(name.trim(), ignoreCase = true) }
        if (existing != null) openNoteById(existing.id)
        else {
            val n = NoteItem("n_${System.currentTimeMillis()}", name.trim(), name.trim(), System.currentTimeMillis())
            vault.add(0, n); persistVault(); openNoteById(n.id)
        }
    }

    private fun createNewNote() {
        saveCurrentNote()
        val n = NoteItem("n_${System.currentTimeMillis()}", "Nova Nota ${vault.size + 1}", "", System.currentTimeMillis())
        vault.add(0, n); persistVault(); openNoteById(n.id)
    }

    private fun showVaultDialog() {
        val items = vault.map { "📄 ${it.title}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Minhas Notas")
            .setItems(items) { _, i -> saveCurrentNote(); openNoteById(vault[i].id) }
            .setPositiveButton("+ Nova Nota") { _, _ -> createNewNote() }
            .setNegativeButton("Fechar", null).show()
    }

    // ==================== FÁBRICA DE BOTÕES E CAIXAS DE SELEÇÃO ====================
    private fun makeBtn(label: String, bgHex: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        textSize = 11.5f
        minimumWidth = 0; minWidth = 0
        minimumHeight = 0; minHeight = 0
        setPadding(dp(9), dp(5), dp(9), dp(5))
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(6).toFloat()
            setStroke(1, Color.parseColor("#3F3F46"))
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 0, dp(4), 0)
        }
        setOnClickListener { onClick() }
    }

    private fun makeSpinner(title: String, items: List<Pair<String, () -> Unit>>): Spinner {
        val labels = listOf(title) + items.map { it.first }
        return Spinner(this, Spinner.MODE_DROPDOWN).apply {
            adapter = object : ArrayAdapter<String>(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, labels) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    return (super.getView(position, convertView, parent) as TextView).apply {
                        setTextColor(Color.WHITE)
                        textSize = 11.5f
                        setPadding(dp(6), dp(4), dp(6), dp(4))
                    }
                }
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#27272A"))
                cornerRadius = dp(6).toFloat()
                setStroke(1, Color.parseColor("#3F3F46"))
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, dp(4), 0)
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    if (pos > 0) {
                        items[pos - 1].second()
                        setSelection(0)
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        tts?.shutdown()
        mediaPlayer?.release()
        mediaRecorder?.release()
        super.onDestroy()
    }
}
