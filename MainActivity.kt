package com.meueditor.app

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max

// ==================== TELA DE ATIVAÇÃO E TESTE DO COMPLEMENTO ====================
class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var rootLayout: LinearLayout
    private lateinit var topBar: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F0F12"))
        }

        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#18181B"))
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        topBar.addView(TextView(this).apply {
            text = "Complemento do Teclado"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })
        topBar.addView(TextView(this).apply {
            text = "Aparece automaticamente acima do seu teclado em qualquer app"
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 12f
        })
        rootLayout.addView(topBar)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        body.addView(TextView(this).apply {
            text = "PRIVACIDADE E ACESSIBILIDADE\\nA permissão é usada para detectar o teclado e oferecer ferramentas no campo editável ativo. O conteúdo do campo só é consultado quando você usa funções como transformar seleção, contar palavras ou leitura em voz alta. O app não solicita acesso à Internet nem mantém histórico de textos. A leitura em voz alta utiliza o mecanismo de voz configurado no Android."
            setTextColor(Color.parseColor("#D4D4D8"))
            textSize = 12f
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#18181B"))
                cornerRadius = dp(8).toFloat()
                setStroke(1, Color.parseColor("#3F3F46"))
            }
        })

        statusText = TextView(this).apply {
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#18181B"))
                cornerRadius = dp(8).toFloat()
                setStroke(1, Color.parseColor("#3F3F46"))
            }
        }
        body.addView(statusText)

        body.addView(makeActionBtn("1. Ativar nas Configurações de Acessibilidade", "#2563EB") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        body.addView(TextView(this).apply {
            text = "Dica (Android 13+): se a opção aparecer cinza/bloqueada, toque no botão abaixo → toque nos 3 pontinhos (⋮) no canto superior direito → \"Permitir configurações restritas\"."
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 11.5f
            setPadding(0, dp(10), 0, dp(6))
        })

        body.addView(makeActionBtn("2. Abrir Info do App (Configurações Restritas)", "#27272A") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })

        body.addView(TextView(this).apply {
            text = "\nCampo de teste (toque abaixo para testar o teclado com a barra):"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        })

        body.addView(EditText(this).apply {
            hint = "Toque aqui para abrir o teclado e testar a barra..."
            setHintTextColor(Color.parseColor("#52525B"))
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#18181B"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            minLines = 4
            gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        })

        rootLayout.addView(body)
        setContentView(rootLayout)

        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { v, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            topBar.setPadding(dp(16), dp(14) + sys.top, dp(16), dp(14))
            v.setPadding(sys.left, 0, sys.right, max(sys.bottom, ime.bottom))
            insets
        }
        ViewCompat.requestApplyInsets(rootLayout)
    }

    override fun onResume() {
        super.onResume()
        val ativo = isAccessibilityEnabled()
        statusText.text = if (ativo) {
            "✔ ATIVO — A barra já está funcionando junto com o seu teclado em todo o celular."
        } else {
            "⚠ DESATIVADO — Ative \"Barra Pro (Teclado)\" na Acessibilidade para usar."
        }
        statusText.setTextColor(Color.parseColor(if (ativo) "#4ADE80" else "#FACC15"))
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = "$packageName/${KeyboardCompanionService::class.java.name}"
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun makeActionBtn(label: String, bgHex: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        textSize = 13f
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(8).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        }
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}

// ==================== SERVIÇO GLOBAL DA BARRA ACIMA DO TECLADO ====================
class KeyboardCompanionService : AccessibilityService() {

    private lateinit var windowManager: WindowManager
    private var overlayView: LinearLayout? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var isOverlayAttached = false
    private var lastKeyboardTop = -1

    private lateinit var dropdownPanel: LinearLayout
    private lateinit var dropdownGrid: LinearLayout
    private lateinit var dropdownTitle: TextView
    private lateinit var ctxScroll: HorizontalScrollView
    private lateinit var ctxBar: LinearLayout
    private lateinit var tabsBar: LinearLayout
    private lateinit var toolsRow: LinearLayout
    private lateinit var btnMode: Button

    private var activeTabId = "texto"
    private var openDropdownTitle = ""
    private var viewModeSelects = true
    private var lastCtxSel = false
    private var tts: TextToSpeech? = null

    data class ToolGroup(val title: String, val items: List<Pair<String, () -> Unit>>)
    data class FuncTab(val id: String, val name: String, val quickBtns: List<Pair<String, () -> Unit>>, val groups: List<ToolGroup>)

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale("pt", "BR")
        }
        buildOverlayView()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        updateOverlayFromWindows()
    }

    override fun onInterrupt() {
        hideOverlay()
    }

    override fun onDestroy() {
        hideOverlay()
        tts?.shutdown()
        super.onDestroy()
    }

    // ==================== POSICIONAMENTO EXATO ACIMA DO TECLADO ====================
    private fun updateOverlayFromWindows() {
        val currentWindows = try { windows } catch (_: Exception) { null } ?: return

        var keyboardVisible = false
        var keyboardTop = 0
        val bounds = Rect()

        for (w in currentWindows) {
            if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                w.getBoundsInScreen(bounds)
                if (bounds.height() > dp(60)) {
                    keyboardVisible = true
                    keyboardTop = bounds.top
                }
                break
            }
        }

        if (keyboardVisible) {
            showOverlayAt(keyboardTop)
            checkSelectionContext()
        } else {
            hideOverlay()
        }
    }

    private fun showOverlayAt(keyboardTop: Int) {
        val view = overlayView ?: return
        val params = overlayParams ?: return

        if (!isOverlayAttached) {
            try {
                windowManager.addView(view, params)
                isOverlayAttached = true
            } catch (_: Exception) { return }
        }

        if (view.visibility != View.VISIBLE) {
            view.visibility = View.VISIBLE
        }

        lastKeyboardTop = keyboardTop
        repositionOverlay()
    }

    private fun repositionOverlay() {
        val view = overlayView ?: return
        val params = overlayParams ?: return
        if (!isOverlayAttached || lastKeyboardTop <= 0) return

        val h = if (view.height > 0) view.height else {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.heightPixels, View.MeasureSpec.AT_MOST)
            )
            view.measuredHeight
        }

        val targetY = (lastKeyboardTop - h).coerceAtLeast(0)
        if (params.y != targetY) {
            params.y = targetY
            try { windowManager.updateViewLayout(view, params) } catch (_: Exception) {}
        }
    }

    private fun hideOverlay() {
        val view = overlayView ?: return
        closeDropdown()
        if (isOverlayAttached) {
            try { windowManager.removeView(view) } catch (_: Exception) {}
            isOverlayAttached = false
        }
        lastKeyboardTop = -1
    }

    // ==================== CONSTRUÇÃO DA BARRA FLUTUANTE ====================
    private fun buildOverlayView() {
        overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#18181B"))
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                post { repositionOverlay() }
            }
        }

        // Sub-painel expansível (substitui Spinner para nunca fechar o teclado nem dar erro de token)
        dropdownPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#141418"))
            setPadding(dp(8), dp(6), dp(8), dp(6))
            visibility = View.GONE
        }
        val dpHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        dropdownTitle = TextView(this).apply {
            setTextColor(Color.parseColor("#93C5FD"))
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        dpHead.addView(dropdownTitle)
        dpHead.addView(makeBtn("✕", "#7F1D1D") { closeDropdown() })
        dropdownPanel.addView(dpHead)

        val dpScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dropdownGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(2))
        }
        dpScroll.addView(dropdownGrid)
        dropdownPanel.addView(dpScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(140)))
        container.addView(dropdownPanel)

        // Faixa Contextual (Aparece automaticamente quando há texto selecionado no app aberto)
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
        container.addView(ctxScroll)

        // Barra Mestre + Abas Funcionais
        val tabsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor("#141417"))
        }
        tabsBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        tabsScroll.addView(tabsBar)
        container.addView(tabsScroll)

        // Linha de Ferramentas
        val toolsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor("#1C1C1F"))
        }
        toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
        }
        toolsScroll.addView(toolsRow)
        container.addView(toolsScroll)

        overlayView = container
        renderTabs()
        renderToolsRow()
    }

    // ==================== DETECÇÃO DE SELEÇÃO E MANIPULAÇÃO NO APP ATIVO ====================
    private fun getFocusedInputNode(): AccessibilityNodeInfo? {
        val root = try { rootInActiveWindow } catch (_: Exception) { null }
        val focused = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.isEditable) return focused
        val wins = try { windows } catch (_: Exception) { null } ?: return focused
        for (w in wins) {
            val f = w.root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (f != null && f.isEditable) return f
        }
        // Só permite operar em campos editáveis; evita ler conteúdo de elementos comuns da tela.
        return null
    }

    private fun checkSelectionContext() {
        val node = getFocusedInputNode()
        val hasSel = node != null && node.textSelectionEnd > node.textSelectionStart && node.textSelectionStart >= 0
        if (hasSel == lastCtxSel) return
        lastCtxSel = hasSel

        ctxBar.removeAllViews()
        if (!hasSel) {
            ctxScroll.visibility = View.GONE
            return
        }
        ctxScroll.visibility = View.VISIBLE
        ctxBar.addView(TextView(this).apply {
            text = "✦ Seleção"
            setTextColor(Color.parseColor("#93C5FD"))
            setBackgroundColor(Color.parseColor("#1E3A8A"))
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(6), dp(4), dp(6), dp(4))
        })
        ctxBar.addView(makeBtn("N", "#27272A") { transformSelectedText { toUnicodeBold(it) } })
        ctxBar.addView(makeBtn("I", "#27272A") { transformSelectedText { toUnicodeItalic(it) } })
        ctxBar.addView(makeBtn("S", "#27272A") { transformSelectedText { addCombining(it, '\u0332') } })
        ctxBar.addView(makeBtn("abc", "#27272A") { transformSelectedText { addCombining(it, '\u0336') } })
        ctxBar.addView(makeBtn("MAIÚS", "#27272A") { transformSelectedText { it.uppercase() } })
        ctxBar.addView(makeBtn("minús", "#27272A") { transformSelectedText { it.lowercase() } })
        ctxBar.addView(makeBtn("====", "#CA8A04") { transformSelectedText { "==$it==" } })
        ctxBar.addView(makeBtn("[[Nota]]", "#4C1D95") { transformSelectedText { "[[$it]]" } })
        ctxBar.addView(makeBtn("#Tag", "#312E81") { transformSelectedText { "#${it.trim().replace(" ", "-")}" } })
        ctxBar.addView(makeBtn("Copiar", "#27272A") { getFocusedInputNode()?.performAction(AccessibilityNodeInfo.ACTION_COPY) })
        ctxBar.addView(makeBtn("Limpar", "#27272A") { transformSelectedText { stripUnicodeStyles(it) } })
    }

    private fun readSelectedText(node: AccessibilityNodeInfo): String? {
        val raw = getSafeNodeText(node)
        val s = node.textSelectionStart
        val e = node.textSelectionEnd
        if (s < 0 || e <= s || e > raw.length) return null
        return raw.substring(s, e)
    }

    private fun getSafeNodeText(node: AccessibilityNodeInfo): String {
        if (Build.VERSION.SDK_INT >= 26 && node.isShowingHintText) return ""
        return node.text?.toString() ?: ""
    }

    private fun transformSelectedText(transform: (String) -> String) {
        val node = getFocusedInputNode() ?: return
        val selected = readSelectedText(node) ?: return
        val result = transform(selected)
        pasteIntoNode(node, result)
    }

    private fun insertIntoActiveApp(textToInsert: String) {
        val node = getFocusedInputNode() ?: return
        pasteIntoNode(node, textToInsert)
    }

    private fun pasteIntoNode(node: AccessibilityNodeInfo, content: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("edit", content))
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        if (!ok) {
            val current = getSafeNodeText(node)
            val s = node.textSelectionStart.coerceIn(0, current.length)
            val e = node.textSelectionEnd.coerceIn(s, current.length)
            val updated = current.substring(0, s) + content + current.substring(e)
            val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated) }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }
    }

    private fun replaceAllInActiveApp(find: String, replaceWith: String) {
        val node = getFocusedInputNode() ?: return
        val current = getSafeNodeText(node)
        if (!current.contains(find)) return
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, current.replace(find, replaceWith))
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun speakActiveText() {
        val node = getFocusedInputNode() ?: return
        val txt = readSelectedText(node) ?: getSafeNodeText(node)
        if (txt.isNotBlank()) tts?.speak(txt, TextToSpeech.QUEUE_FLUSH, null, "tts_read")
    }

    // ==================== TODAS AS ABAS E FERRAMENTAS NO COMPLEMENTO ====================
    private fun getTabs(): List<FuncTab> = listOf(
        FuncTab("texto", "Texto",
            listOf(
                "N" to { transformSelectedText { toUnicodeBold(it) } },
                "I" to { transformSelectedText { toUnicodeItalic(it) } },
                "S" to { transformSelectedText { addCombining(it, '\u0332') } },
                "abc" to { transformSelectedText { addCombining(it, '\u0336') } }
            ),
            listOf(
                ToolGroup("Transferência ▾", listOf(
                    "📋 Copiar" to { getFocusedInputNode()?.performAction(AccessibilityNodeInfo.ACTION_COPY) },
                    "✂ Recortar" to { getFocusedInputNode()?.performAction(AccessibilityNodeInfo.ACTION_CUT) },
                    "📥 Colar" to { getFocusedInputNode()?.performAction(AccessibilityNodeInfo.ACTION_PASTE) },
                    "☑ Selecionar Tudo" to {
                        val n = getFocusedInputNode() ?: return@to
                        val len = getSafeNodeText(n).length
                        val b = Bundle().apply {
                            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, len)
                        }
                        n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, b)
                    }
                )),
                ToolGroup("Fontes/Estilo ▾", listOf(
                    "𝐁𝐨𝐥𝐝 𝐒𝐞𝐫𝐢𝐟" to { transformSelectedText { toUnicodeBold(it) } },
                    "𝐼𝑡𝑎𝑙𝑖𝑐" to { transformSelectedText { toUnicodeItalic(it) } },
                    "𝑩𝒐𝒍𝒅 𝑰𝒕𝒂𝒍𝒊𝒄" to { transformSelectedText { toUnicodeBoldItalic(it) } },
                    "𝙼𝚘𝚗𝚘𝚜𝚙𝚊𝚌𝚎" to { transformSelectedText { toUnicodeMono(it) } },
                    "𝒶𝒷𝒸 𝒞𝓊𝓇𝓈𝒾𝓋𝒶" to { transformSelectedText { toUnicodeScript(it) } },
                    "Limpar Estilo" to { transformSelectedText { stripUnicodeStyles(it) } }
                )),
                ToolGroup("Texto+ ▾", listOf(
                    "ˣ² Sobrescrito" to { transformSelectedText { toSuperscript(it) } },
                    "ₓ₂ Subscrito" to { transformSelectedText { toSubscript(it) } },
                    "MAIÚSCULAS" to { transformSelectedText { it.uppercase() } },
                    "minúsculas" to { transformSelectedText { it.lowercase() } },
                    "Primeira Maiúscula" to { transformSelectedText { it.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } } } },
                    "iNVERTER" to { transformSelectedText { it.map { c -> if (c.isUpperCase()) c.lowercaseChar() else c.uppercaseChar() }.joinToString("") } },
                    "==Destaque==" to { transformSelectedText { "==$it==" } }
                )),
                ToolGroup("Títulos & Código ▾", listOf(
                    "H1 (# )" to { insertIntoActiveApp("# ") },
                    "H2 (## )" to { insertIntoActiveApp("## ") },
                    "H3 (### )" to { insertIntoActiveApp("### ") },
                    "Citação (> )" to { insertIntoActiveApp("> ") },
                    "`Código Inline`" to { transformSelectedText { "`$it`" } },
                    "```Bloco Código" to { insertIntoActiveApp("```javascript\n// código\n```\n") }
                )),
                ToolGroup("Listas & Tarefas ▾", listOf(
                    "• Marcador" to { insertIntoActiveApp("• ") },
                    "1. Numerada" to { insertIntoActiveApp("1. ") },
                    "[ ] Pendente" to { insertIntoActiveApp("- [ ] ") },
                    "[x] Feita" to { insertIntoActiveApp("- [x] ") },
                    "[/] Em andamento" to { insertIntoActiveApp("- [/] ") },
                    "[-] Cancelada" to { insertIntoActiveApp("- [-] ") },
                    "[>] Adiada" to { insertIntoActiveApp("- [>] ") },
                    "[!] Importante" to { insertIntoActiveApp("- [!] ") },
                    "[?] Dúvida" to { insertIntoActiveApp("- [?] ") }
                )),
                ToolGroup("Assistente ▾", listOf(
                    "• Virar Lista" to { transformSelectedText { it.split("\n").joinToString("\n") { l -> "• ${l.trim()}" } } },
                    "👔 Saudação Formal" to { insertIntoActiveApp("Prezado(a), conforme alinhado:\n") },
                    "Limpar Espaços Extras" to { replaceAllInActiveApp("  ", " ") }
                ))
            )
        ),
        FuncTab("blocos", "Blocos", emptyList(), listOf(
            ToolGroup("Estruturas ▾", listOf(
                "— Divisor" to { insertIntoActiveApp("\n────────────────────────\n") },
                "▶ Seção / Toggle" to { insertIntoActiveApp("<details>\n<summary>Título</summary>\nConteúdo...\n</details>\n") },
                "◫ 2 Colunas" to { insertIntoActiveApp("[Coluna 1]  |  [Coluna 2]\n") }
            )),
            ToolGroup("Callouts (13) ▾", listOf(
                "note","abstract","info","todo","tip","success","question","warning","failure","danger","bug","example","quote"
            ).map { t -> "[!$t]" to { insertIntoActiveApp("> [!$t]+ ${t.uppercase()}\n> Conteúdo...\n") } }),
            ToolGroup("Databases/Kanban ▾", listOf(
                "🗂 Modelo Kanban" to { insertIntoActiveApp("🔴 A Fazer:\n- [ ] Tarefa 1\n\n🟡 Fazendo:\n- [/] Tarefa 2\n\n🟢 Feito:\n- [x] Tarefa 3\n") },
                "📅 Calendário" to { insertIntoActiveApp("📅 Dom | Seg | Ter | Qua | Qui | Sex | Sáb\n") },
                "⏳ Timeline" to { insertIntoActiveApp("⏳ [████ Fase 1 ████] → [████ Fase 2 ████]\n") }
            ))
        )),
        FuncTab("inserir", "Inserir", emptyList(), listOf(
            ToolGroup("Tabelas ▾", listOf(
                "Tabela 2×2" to { insertIntoActiveApp("| Col 1 | Col 2 |\n| :--- | :--- |\n| Dado | Dado |\n") },
                "Tabela 3×3" to { insertIntoActiveApp("| Col 1 | Col 2 | Col 3 |\n| :--- | :---: | ---: |\n| A | B | C |\n| D | E | F |\n") }
            )),
            ToolGroup("Data & Página ▾", listOf(
                "📅 Data Hoje" to { insertIntoActiveApp(SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) + " ") },
                "🕒 Data e Hora" to { insertIntoActiveApp(SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date()) + " ") },
                "✂ Quebra de Página" to { insertIntoActiveApp("\n═══════ Quebra de Página ═══════\n") }
            )),
            ToolGroup("Eq & Símbolos ▾", listOf(
                "LaTeX $$ $$" to { insertIntoActiveApp("$$\nE = mc^2\n$$\n") },
                "Bhaskara" to { insertIntoActiveApp("x = (-b ± √(b² - 4ac)) / 2a ") },
                "Integral ∫" to { insertIntoActiveApp("∫ f(x) dx = F(b) - F(a) ") }
            ) + listOf("Ω","©","®","™","€","±","≠","≤","≥","≈","∞","→","←","★","✓","✖").map { s ->
                s to { insertIntoActiveApp(s) }
            }),
            ToolGroup("Diagramas ▾", listOf(
                "📊 Mermaid Fluxograma" to { insertIntoActiveApp("```mermaid\ngraph TD;\n  Inicio-->Fim;\n```\n") },
                "📊 Mermaid Sequência" to { insertIntoActiveApp("```mermaid\nsequenceDiagram\n  A->>B: Olá\n```\n") },
                "🔎 Dataview LIST" to { insertIntoActiveApp("```dataview\nLIST FROM #projeto\n```\n") }
            ))
        )),
        FuncTab("conexoes", "Conexões", emptyList(), listOf(
            ToolGroup("Links & Tags ▾", listOf(
                "[[Nota]]" to { insertIntoActiveApp("[[Nova Nota]] ") },
                "[[Nota#Seção]]" to { insertIntoActiveApp("[[Nota#Seção]] ") },
                "![[Embed Nota]]" to { insertIntoActiveApp("![[Nota]] ") },
                "#Tag" to { insertIntoActiveApp("#projeto ") },
                "^ID Bloco" to { insertIntoActiveApp(" ^" + UUID.randomUUID().toString().take(6)) },
                "@Hoje" to { insertIntoActiveApp("@" + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) + " ") }
            )),
            ToolGroup("YAML & Templates ▾", listOf(
                "--- YAML Frontmatter" to { insertIntoActiveApp("---\ntitle: Nota\ndate: ${SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())}\ntags: [nota]\n---\n") },
                "📅 Nota Diária" to { insertIntoActiveApp("# Nota Diária — ${SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())}\n- [ ] Prioridade 1\n") },
                "🪪 Zettel ID" to { insertIntoActiveApp("[[${SimpleDateFormat("yyyyMMddHHmm", Locale.getDefault()).format(Date())} Nota]] ") },
                "🤝 Ata Reunião" to { insertIntoActiveApp("## Ata de Reunião\n**Participantes:** \n**Decisões:**\n- \n") },
                "%% Comentário Oculto %%" to { insertIntoActiveApp("%% comentário %% ") }
            ))
        )),
        FuncTab("referencias", "Referências", emptyList(), listOf(
            ToolGroup("Acadêmico & Mala Direta ▾", listOf(
                "📚 Citação ABNT" to { insertIntoActiveApp("(AUTOR, 2026, p. 12) ") },
                "📚 Citação APA" to { insertIntoActiveApp("(Author, 2026) ") },
                "[^1] Nota Rodapé" to { insertIntoActiveApp("[^1]") },
                "+ {{Nome}}" to { insertIntoActiveApp("{{Nome}} ") },
                "+ {{Sobrenome}}" to { insertIntoActiveApp("{{Sobrenome}} ") },
                "+ {{Email}}" to { insertIntoActiveApp("{{Email}} ") },
                "+ {{Empresa}}" to { insertIntoActiveApp("{{Empresa}} ") }
            ))
        )),
        FuncTab("revisao", "Revisão", emptyList(), listOf(
            ToolGroup("Voz & Texto ▾", listOf(
                "🔊 Ler Texto em Voz Alta" to { speakActiveText() },
                "⏹ Parar Leitura" to { tts?.stop() },
                "💬 Comentário" to { insertIntoActiveApp("[💬 Comentário: ] ") },
                "📊 Contar Palavras" to {
                    val txt = getFocusedInputNode()?.let { getSafeNodeText(it) } ?: ""
                    val w = if (txt.isBlank()) 0 else txt.trim().split(Regex("\\s+")).size
                    Toast.makeText(this, "$w palavras · ${txt.length} caracteres", Toast.LENGTH_SHORT).show()
                }
            ))
        ))
    )

    // ==================== RENDERIZADOR DA BARRA E SUB-PAINEL ====================
    private fun renderTabs() {
        tabsBar.removeAllViews()
        btnMode = makeBtn(if (viewModeSelects) "📦" else "🔘", "#2563EB") {
            viewModeSelects = !viewModeSelects
            closeDropdown()
            renderTabs()
            renderToolsRow()
        }
        tabsBar.addView(btnMode)

        getTabs().forEach { tab ->
            val active = tab.id == activeTabId
            tabsBar.addView(makeBtn(tab.name, if (active) "#2563EB" else "#18181B") {
                activeTabId = tab.id
                closeDropdown()
                renderTabs()
                renderToolsRow()
            })
        }

        tabsBar.addView(makeBtn("⌨⌄", "#991B1B") {
            if (Build.VERSION.SDK_INT >= 24) {
                softKeyboardController.showMode = SHOW_MODE_HIDDEN
                softKeyboardController.showMode = SHOW_MODE_AUTO
            }
            hideOverlay()
        })
    }

    private fun renderToolsRow() {
        toolsRow.removeAllViews()
        val tab = getTabs().find { it.id == activeTabId } ?: return
        tab.quickBtns.forEach { (lbl, fn) -> toolsRow.addView(makeBtn(lbl, "#27272A", fn)) }

        if (viewModeSelects) {
            tab.groups.forEach { grp ->
                val isOpen = grp.title == openDropdownTitle && dropdownPanel.visibility == View.VISIBLE
                toolsRow.addView(makeBtn(grp.title, if (isOpen) "#2563EB" else "#27272A") {
                    if (isOpen) closeDropdown() else openDropdown(grp)
                })
            }
        } else {
            tab.groups.forEach { grp ->
                grp.items.forEach { (lbl, fn) -> toolsRow.addView(makeBtn(lbl, "#27272A", fn)) }
            }
        }
    }

    private fun openDropdown(grp: ToolGroup) {
        openDropdownTitle = grp.title
        dropdownTitle.text = grp.title.replace(" ▾", "")
        dropdownGrid.removeAllViews()

        // Organiza em linhas de 3 botões para caber limpo acima do teclado
        var row: LinearLayout? = null
        grp.items.forEachIndexed { idx, (lbl, fn) ->
            if (idx % 3 == 0) {
                row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, dp(4))
                }
                dropdownGrid.addView(row)
            }
            val b = makeBtn(lbl, "#27272A") {
                closeDropdown()
                fn()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(0, 0, dp(4), 0)
                }
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            row?.addView(b)
        }
        dropdownPanel.visibility = View.VISIBLE
        renderToolsRow()
        overlayView?.post { repositionOverlay() }
    }

    private fun closeDropdown() {
        openDropdownTitle = ""
        dropdownPanel.visibility = View.GONE
        renderToolsRow()
    }

    // ==================== CONVERSORES UNICODE (FUNCIONAM EM QUALQUER APP) ====================
    private fun toUnicodeBold(s: String) = mapUnicode(s, 0x1D400, 0x1D41A, 0x1D7CE)
    private fun toUnicodeItalic(s: String) = mapUnicode(s, 0x1D434, 0x1D44E, null, mapOf('h' to 0x210E))
    private fun toUnicodeBoldItalic(s: String) = mapUnicode(s, 0x1D468, 0x1D482, null)
    private fun toUnicodeMono(s: String) = mapUnicode(s, 0x1D670, 0x1D68A, 0x1D7F6)
    private fun toUnicodeScript(s: String) = mapUnicode(s, 0x1D4D0, 0x1D4EA, null)

    private fun mapUnicode(s: String, upperStart: Int, lowerStart: Int, digitStart: Int?, special: Map<Char, Int> = emptyMap()): String {
        val sb = StringBuilder()
        for (c in s) {
            when {
                special.containsKey(c) -> sb.appendCodePoint(special[c]!!)
                c in 'A'..'Z' -> sb.appendCodePoint(upperStart + (c - 'A'))
                c in 'a'..'z' -> sb.appendCodePoint(lowerStart + (c - 'a'))
                digitStart != null && c in '0'..'9' -> sb.appendCodePoint(digitStart + (c - '0'))
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun addCombining(s: String, mark: Char): String {
        val sb = StringBuilder()
        for (c in s) {
            sb.append(c)
            if (!c.isWhitespace()) sb.append(mark)
        }
        return sb.toString()
    }

    private fun toSuperscript(s: String): String {
        val map = mapOf('0' to '⁰','1' to '¹','2' to '²','3' to '³','4' to '⁴','5' to '⁵','6' to '⁶','7' to '⁷','8' to '⁸','9' to '⁹','a' to 'ᵃ','b' to 'ᵇ','c' to 'ᶜ','d' to 'ᵈ','e' to 'ᵉ','i' to 'ⁱ','n' to 'ⁿ','o' to 'ᵒ','x' to 'ˣ','+' to '⁺','-' to '⁻')
        return s.map { map[it.lowercaseChar()] ?: it }.joinToString("")
    }

    private fun toSubscript(s: String): String {
        val map = mapOf('0' to '₀','1' to '₁','2' to '₂','3' to '₃','4' to '₄','5' to '₅','6' to '₆','7' to '₇','8' to '₈','9' to '₉','a' to 'ₐ','e' to 'ₑ','i' to 'ᵢ','o' to 'ₒ','x' to 'ₓ','+' to '₊','-' to '₋')
        return s.map { map[it.lowercaseChar()] ?: it }.joinToString("")
    }

    private fun stripUnicodeStyles(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            val charCount = Character.charCount(cp)
            val mapped: Char? = when (cp) {
                0x210E -> 'h'
                in 0x1D400..0x1D419 -> ('A' + (cp - 0x1D400))
                in 0x1D41A..0x1D433 -> ('a' + (cp - 0x1D41A))
                in 0x1D434..0x1D44D -> ('A' + (cp - 0x1D434))
                in 0x1D44E..0x1D467 -> ('a' + (cp - 0x1D44E))
                in 0x1D468..0x1D481 -> ('A' + (cp - 0x1D468))
                in 0x1D482..0x1D49B -> ('a' + (cp - 0x1D482))
                in 0x1D4D0..0x1D4E9 -> ('A' + (cp - 0x1D4D0))
                in 0x1D4EA..0x1D503 -> ('a' + (cp - 0x1D4EA))
                in 0x1D670..0x1D689 -> ('A' + (cp - 0x1D670))
                in 0x1D68A..0x1D6A3 -> ('a' + (cp - 0x1D68A))
                in 0x1D7CE..0x1D7D7 -> ('0' + (cp - 0x1D7CE))
                in 0x1D7F6..0x1D7FF -> ('0' + (cp - 0x1D7F6))
                0x0332, 0x0336 -> null
                else -> null
            }
            if (mapped != null) sb.append(mapped)
            else if (cp != 0x0332 && cp != 0x0336) sb.appendCodePoint(cp)
            i += charCount
        }
        return sb.toString()
    }

    private fun makeBtn(label: String, bgHex: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        textSize = 11f
        minimumWidth = 0; minWidth = 0
        minimumHeight = 0; minHeight = 0
        setPadding(dp(8), dp(5), dp(8), dp(5))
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

    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}
