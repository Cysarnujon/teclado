package com.meueditor.app

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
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
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max
import kotlin.math.pow

// ==================== TELA DE ATIVAÇÃO E TESTE ====================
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
            text = "Teclado Barra Pro"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })
        topBar.addView(TextView(this).apply {
            text = "Teclado completo com barra de ferramentas integrada"
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 12f
        })
        rootLayout.addView(topBar)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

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

        body.addView(makeActionBtn("1. Ativar Teclado Barra Pro nas Configurações", "#2563EB") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })

        body.addView(makeActionBtn("2. Selecionar como Teclado Atual (🌐)", "#27272A") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })

        body.addView(TextView(this).apply {
            text = "\nCampo de teste (toque abaixo para usar o teclado com a barra):"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        })

        body.addView(EditText(this).apply {
            hint = "Toque aqui para digitar e testar..."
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
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val enabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        statusText.text = if (enabled) {
            "✔ ATIVADO — Toque no botão 2 para escolhê-lo e use em qualquer app."
        } else {
            "⚠ DESATIVADO — Toque no botão 1 e ative \"Teclado Barra Pro\"."
        }
        statusText.setTextColor(Color.parseColor(if (enabled) "#4ADE80" else "#FACC15"))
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

// ==================== TECLADO NATIVO + BARRA DE FERRAMENTAS INTEGRADA ====================
class SuperKeyboardService : InputMethodService() {

    private lateinit var dropdownPanel: LinearLayout
    private lateinit var dropdownGrid: LinearLayout
    private lateinit var dropdownTitle: TextView
    private lateinit var ctxScroll: HorizontalScrollView
    private lateinit var ctxBar: LinearLayout
    private lateinit var tabsBar: LinearLayout
    private lateinit var tabsScroll: HorizontalScrollView
    private lateinit var toolsScroll: HorizontalScrollView
    private lateinit var toolsRow: LinearLayout
    private lateinit var keysContainer: LinearLayout

    private var activeTabId = "texto"
    private var openDropdownTitle = ""
    private var viewModeSelects = true
    private var lastHasSelection = false

    // Estado das teclas QWERTY
    private var keyLayer = 0 // 0=letras, 1=símbolos(?123), 2=acentos(áé)
    private var shiftState = 1 // 0=minúscula, 1=shift 1 letra, 2=caps lock
    private var keyboardLayout = "QWERTY"
    private var keyboardLanguage = "Português"
    private var keyboardTheme = "Escuro"
    private val customKeyColors = mutableMapOf<String, String>()
    private var customKeyboardBackground = ""
    private var customKeyboardTextColor = ""
    private var paletteGradientEnabled = false
    private var paletteGradientEnd = "#2563EB"
    private var keyHeight = 42
    private var keyFontScale = 100
    private var keyVibrationEnabled = false
    private var keySoundEnabled = false
    private var keySoundStyle = "Suave"
    private var keySoundVolume = 65
    private val keySoundStyles = listOf("Suave", "Mecânico", "Cremoso (Thock)", "Retro", "Máquina de escrever", "Clicky", "Linear", "Membrana", "Laptop", "Vidro", "Madeira", "Bolhas", "Futurista", "Digital", "Arcade", "Minimalista", "Metálico", "Orgânico", "Robótico", "Personalizado")
    private val favoriteFontStyles = linkedSetOf<String>()
    private val fontStyleUsage = mutableMapOf<String, Int>()
    private var activeFontStyleName = ""
    private val fontCategories = listOf("Mais usados", "Favoritos", "Fontes reais", "Negrito", "Itálico", "Manuscritas", "Decorativas", "Monoespaçadas", "Pequenas", "Efeitos", "Clássicas", "Modernas", "Fontes do Word")
    data class FontStyle(val name: String, val category: String, val transform: (String) -> String)
    data class OpenFontFamily(val name: String, val asset: String, val category: String)
    // Arquivos TTF originais, baixados do repositório oficial Google Fonts pelo workflow.
    // As fontes do sistema Android continuam disponíveis como fallback separado.
    private val openFontFamilies = listOf(
        OpenFontFamily("Roboto", "fonts/roboto.ttf", "Sans-serif"),
        OpenFontFamily("Open Sans", "fonts/opensans.ttf", "Sans-serif"),
        OpenFontFamily("Lato", "fonts/lato.ttf", "Sans-serif"),
        OpenFontFamily("Montserrat", "fonts/montserrat.ttf", "Sans-serif"),
        OpenFontFamily("Oswald", "fonts/oswald.ttf", "Condensadas"),
        OpenFontFamily("Raleway", "fonts/raleway.ttf", "Sans-serif"),
        OpenFontFamily("Playfair Display", "fonts/playfairdisplay.ttf", "Serifadas"),
        OpenFontFamily("Merriweather", "fonts/merriweather.ttf", "Serifadas"),
        OpenFontFamily("Poppins", "fonts/poppins.ttf", "Sans-serif"),
        OpenFontFamily("Nunito", "fonts/nunito.ttf", "Sans-serif"),
        OpenFontFamily("Ubuntu", "fonts/ubuntu.ttf", "Sans-serif"),
        OpenFontFamily("Rubik", "fonts/rubik.ttf", "Sans-serif"),
        OpenFontFamily("Lora", "fonts/lora.ttf", "Serifadas"),
        OpenFontFamily("Fira Sans", "fonts/firasans.ttf", "Sans-serif"),
        OpenFontFamily("Dancing Script", "fonts/dancingscript.ttf", "Manuscritas"),
        OpenFontFamily("Pacifico", "fonts/pacifico.ttf", "Manuscritas"),
        OpenFontFamily("Lobster", "fonts/lobster.ttf", "Decorativas"),
        OpenFontFamily("Caveat", "fonts/caveat.ttf", "Manuscritas"),
        OpenFontFamily("IBM Plex Mono", "fonts/ibmplexmono.ttf", "Monoespaçadas"),
        OpenFontFamily("Inconsolata", "fonts/inconsolata.ttf", "Monoespaçadas")
    )
    private val fontStyles: List<FontStyle> by lazy { buildFontStyles() }
    private var showAccentKey = false
    private var showLanguageKey = false
    private var emojiPanelActive = false
    private var selectedEmojiCategory = "Rostos e emoções"
    private var characterCollection = "Emojis"
    private var selectedCharacterCategory = "Rostos e emoções"
    private val favoriteCharacters = mutableListOf<String>()
    private val recentCharacters = mutableListOf<String>()
    private val characterUsage = mutableMapOf<String, Int>()
    private var tts: TextToSpeech? = null
    private val repeatHandler = Handler(Looper.getMainLooper())

    data class ToolGroup(val title: String, val items: List<Pair<String, () -> Unit>>)
    data class FuncTab(val id: String, val name: String, val quickBtns: List<Pair<String, () -> Unit>>, val groups: List<ToolGroup>)

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        getSharedPreferences("teclado_uso", Context.MODE_PRIVATE)
            .getStringSet("contagem", emptySet())?.forEach { entry ->
                val split = entry.lastIndexOf('|')
                if (split > 0) entry.substring(0, split).let { symbol ->
                    entry.substring(split + 1).toIntOrNull()?.let { count -> characterUsage[symbol] = count }
                }
            }
        keyboardLayout = prefs.getString("layout", "QWERTY") ?: "QWERTY"
        keyboardLanguage = prefs.getString("language", "Português") ?: "Português"
        keyboardTheme = prefs.getString("theme", "Google") ?: "Google"
        customKeyboardBackground = prefs.getString("custom_keyboard_background", "") ?: ""
        customKeyboardTextColor = prefs.getString("custom_keyboard_text", "") ?: ""
        paletteGradientEnabled = prefs.getBoolean("palette_gradient_enabled", false)
        paletteGradientEnd = prefs.getString("palette_gradient_end", "#2563EB") ?: "#2563EB"
        prefs.getStringSet("custom_key_colors", emptySet())?.forEach { entry ->
            val split = entry.indexOf('|')
            if (split > 0) customKeyColors[entry.substring(0, split)] = entry.substring(split + 1)
        }
        val savedKeyHeight = prefs.getInt("key_height", 46)
        keyHeight = (if (savedKeyHeight == 42) 46 else savedKeyHeight).coerceIn(36, 60)
        if (savedKeyHeight == 42 || !prefs.contains("key_height")) {
            prefs.edit().putInt("key_height", keyHeight).apply()
        }
        keyFontScale = prefs.getInt("key_font_scale", 100).coerceIn(85, 200)
        keyVibrationEnabled = prefs.getBoolean("key_vibration", false)
        keySoundEnabled = prefs.getBoolean("key_sound", false)
        keySoundStyle = prefs.getString("key_sound_style", "Suave") ?: "Suave"
        if (keySoundStyle !in keySoundStyles) keySoundStyle = "Suave"
        keySoundVolume = prefs.getInt("key_sound_volume", 65).coerceIn(0, 100)
        favoriteFontStyles.addAll(prefs.getStringSet("font_favorites", emptySet()) ?: emptySet())
        activeFontStyleName = prefs.getString("active_font_style", "") ?: ""
        getSharedPreferences("teclado_fontes", Context.MODE_PRIVATE).getStringSet("usage", emptySet())?.forEach { entry ->
            val parts = entry.split("|")
            if (parts.size == 2) parts[1].toIntOrNull()?.let { fontStyleUsage[parts[0]] = it }
        }
        showAccentKey = prefs.getBoolean("show_accent_key", false)
        showLanguageKey = prefs.getBoolean("show_language_key", false)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale("pt", "BR")
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        repeatHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121215"))
            // Mantém o teclado dentro da área útil da janela, acima da barra de navegação.
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        // Em aparelhos com navegação por três botões, o IME pode receber a área
        // da navigation bar como parte da janela. Reservamos esse espaço no rodapé
        // para que a última fileira de teclas nunca fique atrás dos botões do Android.
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, navInsets.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)

        // 1. Sub-painel expansível das caixas de seleção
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
        dpHead.addView(makeBarBtn("✕", "#7F1D1D") { closeDropdown() })
        dropdownPanel.addView(dpHead)

        val dpScroll = ScrollView(this)
        dropdownGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(4), 0, dp(2)) }
        dpScroll.addView(dropdownGrid)
        dropdownPanel.addView(dpScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(135)))
        root.addView(dropdownPanel)

        // 2. Faixa Contextual (Aparece ao selecionar texto em qualquer app)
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
        root.addView(ctxScroll)

        // 3. Abas Funcionais
        tabsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor("#141417"))
        }
        tabsBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        tabsScroll.addView(tabsBar)
        root.addView(tabsScroll)

        // 4. Linha de Ferramentas
        toolsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor("#1C1C1F"))
        }
        toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
        }
        toolsScroll.addView(toolsRow)
        root.addView(toolsScroll)

        // 5. Corpo do Teclado QWERTY Nativo
        keysContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D0D10"))
            setPadding(dp(3), dp(6), dp(3), dp(8))
        }
        root.addView(keysContainer)

        renderTabs()
        renderToolsRow()
        renderKeyboardKeys()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        closeDropdown()
        keyLayer = 0
        shiftState = if (currentInputConnection?.getCursorCapsMode(info?.inputType ?: 0) != 0) 1 else 0
        renderKeyboardKeys()
        updateSelectionContext()
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updateSelectionContext()
        if (keyLayer == 0 && shiftState == 0 && newSelStart == newSelEnd) {
            val caps = currentInputConnection?.getCursorCapsMode(currentInputEditorInfo?.inputType ?: 0) ?: 0
            if (caps != 0) {
                shiftState = 1
                renderKeyboardKeys()
            }
        }
    }

    // ==================== MANIPULAÇÃO DIRETA NO CAMPO DE QUALQUER APP ====================
    private fun updateSelectionContext() {
        val sel = currentInputConnection?.getSelectedText(0)
        val hasSel = !sel.isNullOrEmpty()
        if (hasSel == lastHasSelection) return
        lastHasSelection = hasSel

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
        ctxBar.addView(makeBarBtn("N", "#27272A") { transformSel { toUnicodeBold(it) } })
        ctxBar.addView(makeBarBtn("I", "#27272A") { transformSel { toUnicodeItalic(it) } })
        ctxBar.addView(makeBarBtn("S", "#27272A") { transformSel { addCombining(it, '\u0332') } })
        ctxBar.addView(makeBarBtn("abc", "#27272A") { transformSel { addCombining(it, '\u0336') } })
        ctxBar.addView(makeBarBtn("MAIÚS", "#27272A") { transformSel { it.uppercase() } })
        ctxBar.addView(makeBarBtn("minús", "#27272A") { transformSel { it.lowercase() } })
        ctxBar.addView(makeBarBtn("====", "#CA8A04") { transformSel { "==$it==" } })
        ctxBar.addView(makeBarBtn("[[Nota]]", "#4C1D95") { transformSel { "[[$it]]" } })
        ctxBar.addView(makeBarBtn("#Tag", "#312E81") { transformSel { "#${it.trim().replace(" ", "-")}" } })
        ctxBar.addView(makeBarBtn("Copiar", "#27272A") { currentInputConnection?.performContextMenuAction(android.R.id.copy) })
        ctxBar.addView(makeBarBtn("Limpar", "#27272A") { transformSel { stripUnicodeStyles(it) } })
    }

    private fun transformSel(fn: (String) -> String) {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString() ?: return
        ic.commitText(fn(selected), 1)
    }

    private fun commitText(txt: String) {
        currentInputConnection?.commitText(txt, 1)
    }

    // Aplica o estilo ativo somente às teclas digitadas; outras ferramentas
    // continuam inserindo texto normalmente.
    private fun commitTypedText(txt: String) {
        val transform = fontStyles.firstOrNull { it.name == activeFontStyleName }?.transform
        commitText(if (transform != null) transform(txt) else txt)
    }

    private fun getFullFieldText(): String {
        val et = currentInputConnection?.getExtractedText(ExtractedTextRequest(), 0)
        return et?.text?.toString() ?: ""
    }

    private fun speakActiveText() {
        val ic = currentInputConnection ?: return
        val txt = ic.getSelectedText(0)?.toString() ?: getFullFieldText()
        if (txt.isNotBlank()) tts?.speak(txt, TextToSpeech.QUEUE_FLUSH, null, "tts_read")
    }

    // ==================== RENDERIZAÇÃO DAS TECLAS QWERTY ====================
    private fun renderKeyboardKeys() {
        keysContainer.removeAllViews()
        if (emojiPanelActive) {
            renderEmojiKeyboard()
            return
        }

        val rows: List<List<String>> = when (keyLayer) {
            1 -> listOf(
                listOf("1","2","3","4","5","6","7","8","9","0"),
                listOf("@","#","$","_","&","-","+","(",")","/"),
                listOf("=\\<","*","\"","'",":",";","!","?","⌫"),
                listOf("ABC", if (showAccentKey) "áé" else "😀", if (showLanguageKey) "🌐" else ",", "ESPAÇO", ".", "↵")
            )
            2 -> listOf(
                listOf("á","à","â","ã","é","ê","í","ó","ô","õ"),
                listOf("ú","ü","ç","Á","À","Â","Ã","É","Ê","Í"),
                listOf("Ó","Ô","Õ","Ú","Ü","Ç","°","º","⌫"),
                listOf("ABC", if (showAccentKey) "áé" else "😀", if (showLanguageKey) "🌐" else ",", "ESPAÇO", ".", "↵")
            )
            else -> {
                val upper = shiftState > 0
                val letterRows = when (keyboardLayout) {
                    "AZERTY" -> listOf("a z e r t y u i o p".split(" "), "q s d f g h j k l m".split(" "), "w x c v b n".split(" "))
                    "QWERTZ" -> listOf("q w e r t z u i o p".split(" "), "a s d f g h j k l".split(" "), "y x c v b n m".split(" "))
                    "DVORAK" -> listOf("p y f g c r l a o e".split(" "), "a o e u i d h t n s".split(" "), "q j k x b m w v z".split(" "))
                    else -> listOf("q w e r t y u i o p".split(" "), "a s d f g h j k l".split(" "), "z x c v b n m".split(" "))
                }
                val extra = when (keyboardLanguage) {
                    "Espanhol" -> "ñ"
                    "Inglês" -> ""
                    else -> "ç"
                }
                val l1 = letterRows[0].map { if (upper) it.uppercase() else it }
                val l2Base = letterRows[1] + if (extra.isNotEmpty()) listOf(extra) else emptyList()
                val l2 = l2Base.map { if (upper) it.uppercase() else it }
                val l3 = listOf(if (shiftState == 2) "⇪" else "⇧") +
                    letterRows[2].map { if (upper) it.uppercase() else it } + listOf("⌫")
                val l4 = listOf("?123", if (showAccentKey) "áé" else "😀", if (showLanguageKey) "🌐" else ",", "ESPAÇO", ".", "↵")
                listOf(l1, l2, l3, l4)
            }
        }

        rows.forEach { rowKeys ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(keyHeight)).apply {
                    bottomMargin = dp(4)
                }
            }

            rowKeys.forEach { key ->
                val weight = when (key) {
                    "ESPAÇO" -> 3.6f
                    "⇧", "⇪", "⌫", "?123", "ABC", "↵" -> 1.45f
                    else -> 1f
                }
                val isSpecial = key in listOf("⇧","⇪","⌫","?123","ABC","áé","🌐","😀","↵","=\\<")
                val palette = when (keyboardTheme) {
                    "Google" -> Triple("#D3D9E3", "#FFFFFF", "#AECBFA")
                    "Claro" -> Triple("#E5E7EB", "#FFFFFF", "#2563EB")
                    "Azul" -> Triple("#172554", "#1E40AF", "#38BDF8")
                    "Roxo" -> Triple("#2E1065", "#4C1D95", "#A78BFA")
                    else -> Triple("#0D0D10", "#2C2C34", "#2563EB")
                }
                val defaultBg = when {
                    key == "↵" -> palette.third
                    key == "⇪" -> palette.third
                    key == "⇧" && shiftState == 1 -> palette.first
                    isSpecial -> palette.first
                    else -> palette.second
                }
                val colorGroup = if (isSpecial) "Especiais" else "Comuns"
                val bg = customKeyColors[key]
                    ?: customKeyColors[colorGroup]
                    ?: defaultBg
                val textColor = runCatching {
                    Color.parseColor(customKeyboardTextColor.ifBlank {
                        if (keyboardTheme == "Claro" || keyboardTheme == "Google") "#202124" else "#FFFFFF"
                    })
                }.getOrDefault(Color.WHITE)
                val keyboardBg = runCatching {
                    Color.parseColor(customKeyboardBackground.ifBlank { palette.first })
                }.getOrDefault(Color.DKGRAY)
                keysContainer.setBackgroundColor(keyboardBg)

                val btn = Button(this).apply {
                    text = if (key == "ESPAÇO") "Espaço" else key
                    isAllCaps = false
                    setTextColor(textColor)
                    val baseFontSize = if (key == "ESPAÇO" || key == "?123" || key == "ABC") 12f else 16f
                    textSize = baseFontSize * keyFontScale / 100f
                    minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0
                    setPadding(0, 0, 0, 0)
                    // Aumenta a área real de toque sem alterar o tamanho visual da tecla.
                    val keyStartColor = runCatching { Color.parseColor(bg) }.getOrDefault(Color.DKGRAY)
                    val keyDrawable = if (paletteGradientEnabled) {
                        GradientDrawable(
                            GradientDrawable.Orientation.LEFT_RIGHT,
                            intArrayOf(
                                keyStartColor,
                                runCatching { Color.parseColor(paletteGradientEnd) }.getOrDefault(Color.BLUE)
                            )
                        )
                    } else {
                        GradientDrawable().apply { setColor(keyStartColor) }
                    }
                    keyDrawable.cornerRadius = dp(6).toFloat()
                    background = InsetDrawable(keyDrawable, dp(2))
                    if (keyboardTheme == "Google") {
                        elevation = dp(1).toFloat()
                        stateListAnimator = null
                    }
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
                        setMargins(0, 0, 0, 0)
                    }
                }

                if (key == "⌫") {
                    setupBackspaceRepeat(btn)
                } else {
                    // Confirma a tecla somente ao soltar, se o dedo permaneceu
                    // dentro da área de toque. Isso evita letras acidentais ao
                    // deslizar para uma tecla vizinha ou retirar o dedo.
                    btn.isClickable = true
                    btn.isFocusable = false
                    btn.isSoundEffectsEnabled = false
                    btn.setOnTouchListener { v, event ->
                        val slop = dp(10).toFloat()
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                v.isPressed = true
                                playKeyFeedback(v)
                                v.setTag(false)
                                true
                            }
                            MotionEvent.ACTION_MOVE -> {
                                val inside = event.x >= -slop && event.x <= v.width + slop &&
                                    event.y >= -slop && event.y <= v.height + slop
                                if (!inside) {
                                    v.isPressed = false
                                    v.setTag(true)
                                }
                                true
                            }
                            MotionEvent.ACTION_UP -> {
                                val cancelled = v.getTag() as? Boolean ?: false
                                val inside = event.x >= -slop && event.x <= v.width + slop &&
                                    event.y >= -slop && event.y <= v.height + slop
                                v.isPressed = false
                                if (!cancelled && inside) onKeyTap(key)
                                true
                            }
                            MotionEvent.ACTION_CANCEL -> {
                                v.isPressed = false
                                v.setTag(true)
                                true
                            }
                            else -> true
                        }
                    }
                }
                rowLayout.addView(btn)
            }
            keysContainer.addView(rowLayout)
        }
    }

    private fun renderEmojiKeyboard() {
        keysContainer.removeAllViews()
        // A biblioteca acompanha o tema atualmente selecionado no teclado.
        val panelPalette = when (keyboardTheme) {
            "Google" -> Triple("#D3D9E3", "#FFFFFF", "#AECBFA")
            "Claro" -> Triple("#E5E7EB", "#FFFFFF", "#2563EB")
            "Azul" -> Triple("#172554", "#1E40AF", "#38BDF8")
            "Roxo" -> Triple("#2E1065", "#4C1D95", "#A78BFA")
            else -> Triple("#0D0D10", "#2C2C34", "#2563EB")
        }
        val panelTextColor = if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.parseColor("#202124") else Color.WHITE
        val panelMutedTextColor = if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.parseColor("#5F6368") else Color.LTGRAY
        keysContainer.setBackgroundColor(Color.parseColor(panelPalette.first))
        // A biblioteca fica cerca de um dedo mais alta que a área normal das teclas.
        // As barras funcionais externas são ocultadas enquanto o painel de caracteres está aberto.
        tabsScroll.visibility = View.GONE
        toolsScroll.visibility = View.GONE
        keysContainer.layoutParams = (keysContainer.layoutParams as? LinearLayout.LayoutParams
            ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)).apply {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            height = dp(keyHeight * 5 + 64)
            weight = 0f
        }
        val emojiCategories = linkedMapOf(
            "Rostos e emoções" to """😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 🫠 🫫 😉 😊 😇 🥰 😍 🤩 😘 😗 ☺️ 😚 😙 🥲 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🫢 🫣 🤫 🤔 🫡 🤐 🤨 😐 😑 😶 🫥 😶‍🌫️ 😏 😒 🙄 😬 😮‍💨 🤥 🫨 🙂‍↔️ 🙂‍↕️ 😌 😔 😪 🤤 😴 🫩 😷 🤒 🤕 🤢 🤮 🤧 🥵 🥶 🥴 😵 😵‍💫 🤯 🤠 🥳 🥸 😎 🤓 🧐 😕 🫤 😟 🙁 ☹️ 😮 😯 😲 😳 🫪 🥺 🥹 😦 😧 😨 😰 😥 😢 😭 😱 😖 😣 😞 😓 😩 😫 🥱 😤 😡 😠 🤬 😈 👿 💀 ☠️ 💩 🤡 👹 👺 👻 👽 👾 🤖 😺 😸 😹 😻 😼 😽 🙀 😿 😾 🙈 🙉 🙊 💌 💘 💝 💖 💗 💓 💞 💕 💟 ❣️ 💔 ❤️‍🔥 ❤️‍🩹 ❤️ 🩷 🧡 💛 💚 💙 🩵 💜 🤎 🖤 🩶 🤍 💋 💯 💢 🫯 💥 💫 💦 💨 🕳️ 💬 👁️‍🗨️ 🗨️ 🗯️ 💭 💤""",
            "Pessoas e corpo" to """👋 👋🏻 👋🏼 👋🏽 👋🏾 👋🏿 🤚 🤚🏻 🤚🏼 🤚🏽 🤚🏾 🤚🏿 🖐️ 🖐🏻 🖐🏼 🖐🏽 🖐🏾 🖐🏿 ✋ ✋🏻 ✋🏼 ✋🏽 ✋🏾 ✋🏿 🖖 🖖🏻 🖖🏼 🖖🏽 🖖🏾 🖖🏿 🫱 🫱🏻 🫱🏼 🫱🏽 🫱🏾 🫱🏿 🫲 🫲🏻 🫲🏼 🫲🏽 🫲🏾 🫲🏿 🫳 🫳🏻 🫳🏼 🫳🏽 🫳🏾 🫳🏿 🫴 🫴🏻 🫴🏼 🫴🏽 🫴🏾 🫴🏿 🫷 🫷🏻 🫷🏼 🫷🏽 🫷🏾 🫷🏿 🫸 🫸🏻 🫸🏼 🫸🏽 🫸🏾 🫸🏿 👌 👌🏻 👌🏼 👌🏽 👌🏾 👌🏿 🤌 🤌🏻 🤌🏼 🤌🏽 🤌🏾 🤌🏿 🤏 🤏🏻 🤏🏼 🤏🏽 🤏🏾 🤏🏿 ✌️ ✌🏻 ✌🏼 ✌🏽 ✌🏾 ✌🏿 🤞 🤞🏻 🤞🏼 🤞🏽 🤞🏾 🤞🏿 🫰 🫰🏻 🫰🏼 🫰🏽 🫰🏾 🫰🏿 🤟 🤟🏻 🤟🏼 🤟🏽 🤟🏾 🤟🏿 🤘 🤘🏻 🤘🏼 🤘🏽 🤘🏾 🤘🏿 🤙 🤙🏻 🤙🏼 🤙🏽 🤙🏾 🤙🏿 👈 👈🏻 👈🏼 👈🏽 👈🏾 👈🏿 👉 👉🏻 👉🏼 👉🏽 👉🏾 👉🏿 👆 👆🏻 👆🏼 👆🏽 👆🏾 👆🏿 🖕 🖕🏻 🖕🏼 🖕🏽 🖕🏾 🖕🏿 👇 👇🏻 👇🏼 👇🏽 👇🏾 👇🏿 ☝️ ☝🏻 ☝🏼 ☝🏽 ☝🏾 ☝🏿 🫵 🫵🏻 🫵🏼 🫵🏽 🫵🏾 🫵🏿 👍 👍🏻 👍🏼 👍🏽 👍🏾 👍🏿 👎 👎🏻 👎🏼 👎🏽 👎🏾 👎🏿 🫹 🫹🏻 🫹🏼 🫹🏽 🫹🏾 🫹🏿 🫺 🫺🏻 🫺🏼 🫺🏽 🫺🏾 🫺🏿 ✊ ✊🏻 ✊🏼 ✊🏽 ✊🏾 ✊🏿 👊 👊🏻 👊🏼 👊🏽 👊🏾 👊🏿 🤛 🤛🏻 🤛🏼 🤛🏽 🤛🏾 🤛🏿 🤜 🤜🏻 🤜🏼 🤜🏽 🤜🏾 🤜🏿 👏 👏🏻 👏🏼 👏🏽 👏🏾 👏🏿 🙌 🙌🏻 🙌🏼 🙌🏽 🙌🏾 🙌🏿 🫶 🫶🏻 🫶🏼 🫶🏽 🫶🏾 🫶🏿 👐 👐🏻 👐🏼 👐🏽 👐🏾 👐🏿 🤲 🤲🏻 🤲🏼 🤲🏽 🤲🏾 🤲🏿 🤝 🤝🏻 🤝🏼 🤝🏽 🤝🏾 🤝🏿 🫱🏻‍🫲🏼 🫱🏻‍🫲🏽 🫱🏻‍🫲🏾 🫱🏻‍🫲🏿 🫱🏼‍🫲🏻 🫱🏼‍🫲🏽 🫱🏼‍🫲🏾 🫱🏼‍🫲🏿 🫱🏽‍🫲🏻 🫱🏽‍🫲🏼 🫱🏽‍🫲🏾 🫱🏽‍🫲🏿 🫱🏾‍🫲🏻 🫱🏾‍🫲🏼 🫱🏾‍🫲🏽 🫱🏾‍🫲🏿 🫱🏿‍🫲🏻 🫱🏿‍🫲🏼 🫱🏿‍🫲🏽 🫱🏿‍🫲🏾 🙏 🙏🏻 🙏🏼 🙏🏽 🙏🏾 🙏🏿 ✍️ ✍🏻 ✍🏼 ✍🏽 ✍🏾 ✍🏿 💅 💅🏻 💅🏼 💅🏽 💅🏾 💅🏿 🤳 🤳🏻 🤳🏼 🤳🏽 🤳🏾 🤳🏿 💪 💪🏻 💪🏼 💪🏽 💪🏾 💪🏿 🦾 🦿 🦵 🦵🏻 🦵🏼 🦵🏽 🦵🏾 🦵🏿 🦶 🦶🏻 🦶🏼 🦶🏽 🦶🏾 🦶🏿 👂 👂🏻 👂🏼 👂🏽 👂🏾 👂🏿 🦻 🦻🏻 🦻🏼 🦻🏽 🦻🏾 🦻🏿 👃 👃🏻 👃🏼 👃🏽 👃🏾 👃🏿 🧠 🫀 🫁 🦷 🦴 👀 👁️ 👅 👄 🫦 👶 👶🏻 👶🏼 👶🏽 👶🏾 👶🏿 🧒 🧒🏻 🧒🏼 🧒🏽 🧒🏾 🧒🏿 👦 👦🏻 👦🏼 👦🏽 👦🏾 👦🏿 👧 👧🏻 👧🏼 👧🏽 👧🏾 👧🏿 🧑 🧑🏻 🧑🏼 🧑🏽 🧑🏾 🧑🏿 👱 👱🏻 👱🏼 👱🏽 👱🏾 👱🏿 👨 👨🏻 👨🏼 👨🏽 👨🏾 👨🏿 🧔 🧔🏻 🧔🏼 🧔🏽 🧔🏾 🧔🏿 🧔‍♂️ 🧔🏻‍♂️ 🧔🏼‍♂️ 🧔🏽‍♂️ 🧔🏾‍♂️ 🧔🏿‍♂️ 🧔‍♀️ 🧔🏻‍♀️ 🧔🏼‍♀️ 🧔🏽‍♀️ 🧔🏾‍♀️ 🧔🏿‍♀️ 👨‍🦰 👨🏻‍🦰 👨🏼‍🦰 👨🏽‍🦰 👨🏾‍🦰 👨🏿‍🦰 👨‍🦱 👨🏻‍🦱 👨🏼‍🦱 👨🏽‍🦱 👨🏾‍🦱 👨🏿‍🦱 👨‍🦳 👨🏻‍🦳 👨🏼‍🦳 👨🏽‍🦳 👨🏾‍🦳 👨🏿‍🦳 👨‍🦲 👨🏻‍🦲 👨🏼‍🦲 👨🏽‍🦲 👨🏾‍🦲 👨🏿‍🦲 👩 👩🏻 👩🏼 👩🏽 👩🏾 👩🏿 👩‍🦰 👩🏻‍🦰 👩🏼‍🦰 👩🏽‍🦰 👩🏾‍🦰 👩🏿‍🦰 🧑‍🦰 🧑🏻‍🦰 🧑🏼‍🦰 🧑🏽‍🦰 🧑🏾‍🦰 🧑🏿‍🦰 👩‍🦱 👩🏻‍🦱 👩🏼‍🦱 👩🏽‍🦱 👩🏾‍🦱 👩🏿‍🦱 🧑‍🦱 🧑🏻‍🦱 🧑🏼‍🦱 🧑🏽‍🦱 🧑🏾‍🦱 🧑🏿‍🦱 👩‍🦳 👩🏻‍🦳 👩🏼‍🦳 👩🏽‍🦳 👩🏾‍🦳 👩🏿‍🦳 🧑‍🦳 🧑🏻‍🦳 🧑🏼‍🦳 🧑🏽‍🦳 🧑🏾‍🦳 🧑🏿‍🦳 👩‍🦲 👩🏻‍🦲 👩🏼‍🦲 👩🏽‍🦲 👩🏾‍🦲 👩🏿‍🦲 🧑‍🦲 🧑🏻‍🦲 🧑🏼‍🦲 🧑🏽‍🦲 🧑🏾‍🦲 🧑🏿‍🦲 👱‍♀️ 👱🏻‍♀️ 👱🏼‍♀️ 👱🏽‍♀️ 👱🏾‍♀️ 👱🏿‍♀️ 👱‍♂️ 👱🏻‍♂️ 👱🏼‍♂️ 👱🏽‍♂️ 👱🏾‍♂️ 👱🏿‍♂️ 🧓 🧓🏻 🧓🏼 🧓🏽 🧓🏾 🧓🏿 👴 👴🏻 👴🏼 👴🏽 👴🏾 👴🏿 👵 👵🏻 👵🏼 👵🏽 👵🏾 👵🏿 🙍 🙍🏻 🙍🏼 🙍🏽 🙍🏾 🙍🏿 🙍‍♂️ 🙍🏻‍♂️ 🙍🏼‍♂️ 🙍🏽‍♂️ 🙍🏾‍♂️ 🙍🏿‍♂️ 🙍‍♀️ 🙍🏻‍♀️ 🙍🏼‍♀️ 🙍🏽‍♀️ 🙍🏾‍♀️ 🙍🏿‍♀️ 🙎 🙎🏻 🙎🏼 🙎🏽 🙎🏾 🙎🏿 🙎‍♂️ 🙎🏻‍♂️ 🙎🏼‍♂️ 🙎🏽‍♂️ 🙎🏾‍♂️ 🙎🏿‍♂️ 🙎‍♀️ 🙎🏻‍♀️ 🙎🏼‍♀️ 🙎🏽‍♀️ 🙎🏾‍♀️ 🙎🏿‍♀️ 🙅 🙅🏻 🙅🏼 🙅🏽 🙅🏾 🙅🏿 🙅‍♂️ 🙅🏻‍♂️ 🙅🏼‍♂️ 🙅🏽‍♂️ 🙅🏾‍♂️ 🙅🏿‍♂️ 🙅‍♀️ 🙅🏻‍♀️ 🙅🏼‍♀️ 🙅🏽‍♀️ 🙅🏾‍♀️ 🙅🏿‍♀️ 🙆 🙆🏻 🙆🏼 🙆🏽 🙆🏾 🙆🏿 🙆‍♂️ 🙆🏻‍♂️ 🙆🏼‍♂️ 🙆🏽‍♂️ 🙆🏾‍♂️ 🙆🏿‍♂️ 🙆‍♀️ 🙆🏻‍♀️ 🙆🏼‍♀️ 🙆🏽‍♀️ 🙆🏾‍♀️ 🙆🏿‍♀️ 💁 💁🏻 💁🏼 💁🏽 💁🏾 💁🏿 💁‍♂️ 💁🏻‍♂️ 💁🏼‍♂️ 💁🏽‍♂️ 💁🏾‍♂️ 💁🏿‍♂️ 💁‍♀️ 💁🏻‍♀️ 💁🏼‍♀️ 💁🏽‍♀️ 💁🏾‍♀️ 💁🏿‍♀️ 🙋 🙋🏻 🙋🏼 🙋🏽 🙋🏾 🙋🏿 🙋‍♂️ 🙋🏻‍♂️ 🙋🏼‍♂️ 🙋🏽‍♂️ 🙋🏾‍♂️ 🙋🏿‍♂️ 🙋‍♀️ 🙋🏻‍♀️ 🙋🏼‍♀️ 🙋🏽‍♀️ 🙋🏾‍♀️ 🙋🏿‍♀️ 🧏 🧏🏻 🧏🏼 🧏🏽 🧏🏾 🧏🏿 🧏‍♂️ 🧏🏻‍♂️ 🧏🏼‍♂️ 🧏🏽‍♂️ 🧏🏾‍♂️ 🧏🏿‍♂️ 🧏‍♀️ 🧏🏻‍♀️ 🧏🏼‍♀️ 🧏🏽‍♀️ 🧏🏾‍♀️ 🧏🏿‍♀️ 🙇 🙇🏻 🙇🏼 🙇🏽 🙇🏾 🙇🏿 🙇‍♂️ 🙇🏻‍♂️ 🙇🏼‍♂️ 🙇🏽‍♂️ 🙇🏾‍♂️ 🙇🏿‍♂️ 🙇‍♀️ 🙇🏻‍♀️ 🙇🏼‍♀️ 🙇🏽‍♀️ 🙇🏾‍♀️ 🙇🏿‍♀️ 🤦 🤦🏻 🤦🏼 🤦🏽 🤦🏾 🤦🏿 🤦‍♂️ 🤦🏻‍♂️ 🤦🏼‍♂️ 🤦🏽‍♂️ 🤦🏾‍♂️ 🤦🏿‍♂️ 🤦‍♀️ 🤦🏻‍♀️ 🤦🏼‍♀️ 🤦🏽‍♀️ 🤦🏾‍♀️ 🤦🏿‍♀️ 🤷 🤷🏻 🤷🏼 🤷🏽 🤷🏾 🤷🏿 🤷‍♂️ 🤷🏻‍♂️ 🤷🏼‍♂️ 🤷🏽‍♂️ 🤷🏾‍♂️ 🤷🏿‍♂️ 🤷‍♀️ 🤷🏻‍♀️ 🤷🏼‍♀️ 🤷🏽‍♀️ 🤷🏾‍♀️ 🤷🏿‍♀️ 🧑‍⚕️ 🧑🏻‍⚕️ 🧑🏼‍⚕️ 🧑🏽‍⚕️ 🧑🏾‍⚕️ 🧑🏿‍⚕️ 👨‍⚕️ 👨🏻‍⚕️ 👨🏼‍⚕️ 👨🏽‍⚕️ 👨🏾‍⚕️ 👨🏿‍⚕️ 👩‍⚕️ 👩🏻‍⚕️ 👩🏼‍⚕️ 👩🏽‍⚕️ 👩🏾‍⚕️ 👩🏿‍⚕️ 🧑‍🎓 🧑🏻‍🎓 🧑🏼‍🎓 🧑🏽‍🎓 🧑🏾‍🎓 🧑🏿‍🎓 👨‍🎓 👨🏻‍🎓 👨🏼‍🎓 👨🏽‍🎓 👨🏾‍🎓 👨🏿‍🎓 👩‍🎓 👩🏻‍🎓 👩🏼‍🎓 👩🏽‍🎓 👩🏾‍🎓 👩🏿‍🎓 🧑‍🏫 🧑🏻‍🏫 🧑🏼‍🏫 🧑🏽‍🏫 🧑🏾‍🏫 🧑🏿‍🏫 👨‍🏫 👨🏻‍🏫 👨🏼‍🏫 👨🏽‍🏫 👨🏾‍🏫 👨🏿‍🏫 👩‍🏫 👩🏻‍🏫 👩🏼‍🏫 👩🏽‍🏫 👩🏾‍🏫 👩🏿‍🏫 🧑‍⚖️ 🧑🏻‍⚖️ 🧑🏼‍⚖️ 🧑🏽‍⚖️ 🧑🏾‍⚖️ 🧑🏿‍⚖️ 👨‍⚖️ 👨🏻‍⚖️ 👨🏼‍⚖️ 👨🏽‍⚖️ 👨🏾‍⚖️ 👨🏿‍⚖️ 👩‍⚖️ 👩🏻‍⚖️ 👩🏼‍⚖️ 👩🏽‍⚖️ 👩🏾‍⚖️ 👩🏿‍⚖️ 🧑‍🌾 🧑🏻‍🌾 🧑🏼‍🌾 🧑🏽‍🌾 🧑🏾‍🌾 🧑🏿‍🌾 👨‍🌾 👨🏻‍🌾 👨🏼‍🌾 👨🏽‍🌾 👨🏾‍🌾 👨🏿‍🌾 👩‍🌾 👩🏻‍🌾 👩🏼‍🌾 👩🏽‍🌾 👩🏾‍🌾 👩🏿‍🌾 🧑‍🍳 🧑🏻‍🍳 🧑🏼‍🍳 🧑🏽‍🍳 🧑🏾‍🍳 🧑🏿‍🍳 👨‍🍳 👨🏻‍🍳 👨🏼‍🍳 👨🏽‍🍳 👨🏾‍🍳 👨🏿‍🍳 👩‍🍳 👩🏻‍🍳 👩🏼‍🍳 👩🏽‍🍳 👩🏾‍🍳 👩🏿‍🍳 🧑‍🔧 🧑🏻‍🔧 🧑🏼‍🔧 🧑🏽‍🔧 🧑🏾‍🔧 🧑🏿‍🔧 👨‍🔧 👨🏻‍🔧 👨🏼‍🔧 👨🏽‍🔧 👨🏾‍🔧 👨🏿‍🔧 👩‍🔧 👩🏻‍🔧 👩🏼‍🔧 👩🏽‍🔧 👩🏾‍🔧 👩🏿‍🔧 🧑‍🏭 🧑🏻‍🏭 🧑🏼‍🏭 🧑🏽‍🏭 🧑🏾‍🏭 🧑🏿‍🏭 👨‍🏭 👨🏻‍🏭 👨🏼‍🏭 👨🏽‍🏭 👨🏾‍🏭 👨🏿‍🏭 👩‍🏭 👩🏻‍🏭 👩🏼‍🏭 👩🏽‍🏭 👩🏾‍🏭 👩🏿‍🏭 🧑‍💼 🧑🏻‍💼 🧑🏼‍💼 🧑🏽‍💼 🧑🏾‍💼 🧑🏿‍💼 👨‍💼 👨🏻‍💼 👨🏼‍💼 👨🏽‍💼 👨🏾‍💼 👨🏿‍💼 👩‍💼 👩🏻‍💼 👩🏼‍💼 👩🏽‍💼 👩🏾‍💼 👩🏿‍💼 🧑‍🔬 🧑🏻‍🔬 🧑🏼‍🔬 🧑🏽‍🔬 🧑🏾‍🔬 🧑🏿‍🔬 👨‍🔬 👨🏻‍🔬 👨🏼‍🔬 👨🏽‍🔬 👨🏾‍🔬 👨🏿‍🔬 👩‍🔬 👩🏻‍🔬 👩🏼‍🔬 👩🏽‍🔬 👩🏾‍🔬 👩🏿‍🔬 🧑‍💻 🧑🏻‍💻 🧑🏼‍💻 🧑🏽‍💻 🧑🏾‍💻 🧑🏿‍💻 👨‍💻 👨🏻‍💻 👨🏼‍💻 👨🏽‍💻 👨🏾‍💻 👨🏿‍💻 👩‍💻 👩🏻‍💻 👩🏼‍💻 👩🏽‍💻 👩🏾‍💻 👩🏿‍💻 🧑‍🎤 🧑🏻‍🎤 🧑🏼‍🎤 🧑🏽‍🎤 🧑🏾‍🎤 🧑🏿‍🎤 👨‍🎤 👨🏻‍🎤 👨🏼‍🎤 👨🏽‍🎤 👨🏾‍🎤 👨🏿‍🎤 👩‍🎤 👩🏻‍🎤 👩🏼‍🎤 👩🏽‍🎤 👩🏾‍🎤 👩🏿‍🎤 🧑‍🎨 🧑🏻‍🎨 🧑🏼‍🎨 🧑🏽‍🎨 🧑🏾‍🎨 🧑🏿‍🎨 👨‍🎨 👨🏻‍🎨 👨🏼‍🎨 👨🏽‍🎨 👨🏾‍🎨 👨🏿‍🎨 👩‍🎨 👩🏻‍🎨 👩🏼‍🎨 👩🏽‍🎨 👩🏾‍🎨 👩🏿‍🎨 🧑‍✈️ 🧑🏻‍✈️ 🧑🏼‍✈️ 🧑🏽‍✈️ 🧑🏾‍✈️ 🧑🏿‍✈️ 👨‍✈️ 👨🏻‍✈️ 👨🏼‍✈️ 👨🏽‍✈️ 👨🏾‍✈️ 👨🏿‍✈️ 👩‍✈️ 👩🏻‍✈️ 👩🏼‍✈️ 👩🏽‍✈️ 👩🏾‍✈️ 👩🏿‍✈️ 🧑‍🚀 🧑🏻‍🚀 🧑🏼‍🚀 🧑🏽‍🚀 🧑🏾‍🚀 🧑🏿‍🚀 👨‍🚀 👨🏻‍🚀 👨🏼‍🚀 👨🏽‍🚀 👨🏾‍🚀 👨🏿‍🚀 👩‍🚀 👩🏻‍🚀 👩🏼‍🚀 👩🏽‍🚀 👩🏾‍🚀 👩🏿‍🚀 🧑‍🚒 🧑🏻‍🚒 🧑🏼‍🚒 🧑🏽‍🚒 🧑🏾‍🚒 🧑🏿‍🚒 👨‍🚒 👨🏻‍🚒 👨🏼‍🚒 👨🏽‍🚒 👨🏾‍🚒 👨🏿‍🚒 👩‍🚒 👩🏻‍🚒 👩🏼‍🚒 👩🏽‍🚒 👩🏾‍🚒 👩🏿‍🚒 👮 👮🏻 👮🏼 👮🏽 👮🏾 👮🏿 👮‍♂️ 👮🏻‍♂️ 👮🏼‍♂️ 👮🏽‍♂️ 👮🏾‍♂️ 👮🏿‍♂️ 👮‍♀️ 👮🏻‍♀️ 👮🏼‍♀️ 👮🏽‍♀️ 👮🏾‍♀️ 👮🏿‍♀️ 🕵️ 🕵🏻 🕵🏼 🕵🏽 🕵🏾 🕵🏿 🕵️‍♂️ 🕵🏻‍♂️ 🕵🏼‍♂️ 🕵🏽‍♂️ 🕵🏾‍♂️ 🕵🏿‍♂️ 🕵️‍♀️ 🕵🏻‍♀️ 🕵🏼‍♀️ 🕵🏽‍♀️ 🕵🏾‍♀️ 🕵🏿‍♀️ 💂 💂🏻 💂🏼 💂🏽 💂🏾 💂🏿 💂‍♂️ 💂🏻‍♂️ 💂🏼‍♂️ 💂🏽‍♂️ 💂🏾‍♂️ 💂🏿‍♂️ 💂‍♀️ 💂🏻‍♀️ 💂🏼‍♀️ 💂🏽‍♀️ 💂🏾‍♀️ 💂🏿‍♀️ 🥷 🥷🏻 🥷🏼 🥷🏽 🥷🏾 🥷🏿 👷 👷🏻 👷🏼 👷🏽 👷🏾 👷🏿 👷‍♂️ 👷🏻‍♂️ 👷🏼‍♂️ 👷🏽‍♂️ 👷🏾‍♂️ 👷🏿‍♂️ 👷‍♀️ 👷🏻‍♀️ 👷🏼‍♀️ 👷🏽‍♀️ 👷🏾‍♀️ 👷🏿‍♀️ 🫅 🫅🏻 🫅🏼 🫅🏽 🫅🏾 🫅🏿 🤴 🤴🏻 🤴🏼 🤴🏽 🤴🏾 🤴🏿 👸 👸🏻 👸🏼 👸🏽 👸🏾 👸🏿 👳 👳🏻 👳🏼 👳🏽 👳🏾 👳🏿 👳‍♂️ 👳🏻‍♂️ 👳🏼‍♂️ 👳🏽‍♂️ 👳🏾‍♂️ 👳🏿‍♂️ 👳‍♀️ 👳🏻‍♀️ 👳🏼‍♀️ 👳🏽‍♀️ 👳🏾‍♀️ 👳🏿‍♀️ 👲 👲🏻 👲🏼 👲🏽 👲🏾 👲🏿 🧕 🧕🏻 🧕🏼 🧕🏽 🧕🏾 🧕🏿 🤵 🤵🏻 🤵🏼 🤵🏽 🤵🏾 🤵🏿 🤵‍♂️ 🤵🏻‍♂️ 🤵🏼‍♂️ 🤵🏽‍♂️ 🤵🏾‍♂️ 🤵🏿‍♂️ 🤵‍♀️ 🤵🏻‍♀️ 🤵🏼‍♀️ 🤵🏽‍♀️ 🤵🏾‍♀️ 🤵🏿‍♀️ 👰 👰🏻 👰🏼 👰🏽 👰🏾 👰🏿 👰‍♂️ 👰🏻‍♂️ 👰🏼‍♂️ 👰🏽‍♂️ 👰🏾‍♂️ 👰🏿‍♂️ 👰‍♀️ 👰🏻‍♀️ 👰🏼‍♀️ 👰🏽‍♀️ 👰🏾‍♀️ 👰🏿‍♀️ 🤰 🤰🏻 🤰🏼 🤰🏽 🤰🏾 🤰🏿 🫃 🫃🏻 🫃🏼 🫃🏽 🫃🏾 🫃🏿 🫄 🫄🏻 🫄🏼 🫄🏽 🫄🏾 🫄🏿 🤱 🤱🏻 🤱🏼 🤱🏽 🤱🏾 🤱🏿 👩‍🍼 👩🏻‍🍼 👩🏼‍🍼 👩🏽‍🍼 👩🏾‍🍼 👩🏿‍🍼 👨‍🍼 👨🏻‍🍼 👨🏼‍🍼 👨🏽‍🍼 👨🏾‍🍼 👨🏿‍🍼 🧑‍🍼 🧑🏻‍🍼 🧑🏼‍🍼 🧑🏽‍🍼 🧑🏾‍🍼 🧑🏿‍🍼 👼 👼🏻 👼🏼 👼🏽 👼🏾 👼🏿 🎅 🎅🏻 🎅🏼 🎅🏽 🎅🏾 🎅🏿 🤶 🤶🏻 🤶🏼 🤶🏽 🤶🏾 🤶🏿 🧑‍🎄 🧑🏻‍🎄 🧑🏼‍🎄 🧑🏽‍🎄 🧑🏾‍🎄 🧑🏿‍🎄 🦸 🦸🏻 🦸🏼 🦸🏽 🦸🏾 🦸🏿 🦸‍♂️ 🦸🏻‍♂️ 🦸🏼‍♂️ 🦸🏽‍♂️ 🦸🏾‍♂️ 🦸🏿‍♂️ 🦸‍♀️ 🦸🏻‍♀️ 🦸🏼‍♀️ 🦸🏽‍♀️ 🦸🏾‍♀️ 🦸🏿‍♀️ 🦹 🦹🏻 🦹🏼 🦹🏽 🦹🏾 🦹🏿 🦹‍♂️ 🦹🏻‍♂️ 🦹🏼‍♂️ 🦹🏽‍♂️ 🦹🏾‍♂️ 🦹🏿‍♂️ 🦹‍♀️ 🦹🏻‍♀️ 🦹🏼‍♀️ 🦹🏽‍♀️ 🦹🏾‍♀️ 🦹🏿‍♀️ 🧙 🧙🏻 🧙🏼 🧙🏽 🧙🏾 🧙🏿 🧙‍♂️ 🧙🏻‍♂️ 🧙🏼‍♂️ 🧙🏽‍♂️ 🧙🏾‍♂️ 🧙🏿‍♂️ 🧙‍♀️ 🧙🏻‍♀️ 🧙🏼‍♀️ 🧙🏽‍♀️ 🧙🏾‍♀️ 🧙🏿‍♀️ 🧚 🧚🏻 🧚🏼 🧚🏽 🧚🏾 🧚🏿 🧚‍♂️ 🧚🏻‍♂️ 🧚🏼‍♂️ 🧚🏽‍♂️ 🧚🏾‍♂️ 🧚🏿‍♂️ 🧚‍♀️ 🧚🏻‍♀️ 🧚🏼‍♀️ 🧚🏽‍♀️ 🧚🏾‍♀️ 🧚🏿‍♀️ 🧛 🧛🏻 🧛🏼 🧛🏽 🧛🏾 🧛🏿 🧛‍♂️ 🧛🏻‍♂️ 🧛🏼‍♂️ 🧛🏽‍♂️ 🧛🏾‍♂️ 🧛🏿‍♂️ 🧛‍♀️ 🧛🏻‍♀️ 🧛🏼‍♀️ 🧛🏽‍♀️ 🧛🏾‍♀️ 🧛🏿‍♀️ 🧜 🧜🏻 🧜🏼 🧜🏽 🧜🏾 🧜🏿 🧜‍♂️ 🧜🏻‍♂️ 🧜🏼‍♂️ 🧜🏽‍♂️ 🧜🏾‍♂️ 🧜🏿‍♂️ 🧜‍♀️ 🧜🏻‍♀️ 🧜🏼‍♀️ 🧜🏽‍♀️ 🧜🏾‍♀️ 🧜🏿‍♀️ 🧝 🧝🏻 🧝🏼 🧝🏽 🧝🏾 🧝🏿 🧝‍♂️ 🧝🏻‍♂️ 🧝🏼‍♂️ 🧝🏽‍♂️ 🧝🏾‍♂️ 🧝🏿‍♂️ 🧝‍♀️ 🧝🏻‍♀️ 🧝🏼‍♀️ 🧝🏽‍♀️ 🧝🏾‍♀️ 🧝🏿‍♀️ 🧞 🧞‍♂️ 🧞‍♀️ 🧟 🧟‍♂️ 🧟‍♀️ 🧌 🫈 💆 💆🏻 💆🏼 💆🏽 💆🏾 💆🏿 💆‍♂️ 💆🏻‍♂️ 💆🏼‍♂️ 💆🏽‍♂️ 💆🏾‍♂️ 💆🏿‍♂️ 💆‍♀️ 💆🏻‍♀️ 💆🏼‍♀️ 💆🏽‍♀️ 💆🏾‍♀️ 💆🏿‍♀️ 💇 💇🏻 💇🏼 💇🏽 💇🏾 💇🏿 💇‍♂️ 💇🏻‍♂️ 💇🏼‍♂️ 💇🏽‍♂️ 💇🏾‍♂️ 💇🏿‍♂️ 💇‍♀️ 💇🏻‍♀️ 💇🏼‍♀️ 💇🏽‍♀️ 💇🏾‍♀️ 💇🏿‍♀️ 🚶 🚶🏻 🚶🏼 🚶🏽 🚶🏾 🚶🏿 🚶‍♂️ 🚶🏻‍♂️ 🚶🏼‍♂️ 🚶🏽‍♂️ 🚶🏾‍♂️ 🚶🏿‍♂️ 🚶‍♀️ 🚶🏻‍♀️ 🚶🏼‍♀️ 🚶🏽‍♀️ 🚶🏾‍♀️ 🚶🏿‍♀️ 🚶‍➡️ 🚶🏻‍➡️ 🚶🏼‍➡️ 🚶🏽‍➡️ 🚶🏾‍➡️ 🚶🏿‍➡️ 🚶‍♀️‍➡️ 🚶🏻‍♀️‍➡️ 🚶🏼‍♀️‍➡️ 🚶🏽‍♀️‍➡️ 🚶🏾‍♀️‍➡️ 🚶🏿‍♀️‍➡️ 🚶‍♂️‍➡️ 🚶🏻‍♂️‍➡️ 🚶🏼‍♂️‍➡️ 🚶🏽‍♂️‍➡️ 🚶🏾‍♂️‍➡️ 🚶🏿‍♂️‍➡️ 🧍 🧍🏻 🧍🏼 🧍🏽 🧍🏾 🧍🏿 🧍‍♂️ 🧍🏻‍♂️ 🧍🏼‍♂️ 🧍🏽‍♂️ 🧍🏾‍♂️ 🧍🏿‍♂️ 🧍‍♀️ 🧍🏻‍♀️ 🧍🏼‍♀️ 🧍🏽‍♀️ 🧍🏾‍♀️ 🧍🏿‍♀️ 🧎 🧎🏻 🧎🏼 🧎🏽 🧎🏾 🧎🏿 🧎‍♂️ 🧎🏻‍♂️ 🧎🏼‍♂️ 🧎🏽‍♂️ 🧎🏾‍♂️ 🧎🏿‍♂️ 🧎‍♀️ 🧎🏻‍♀️ 🧎🏼‍♀️ 🧎🏽‍♀️ 🧎🏾‍♀️ 🧎🏿‍♀️ 🧎‍➡️ 🧎🏻‍➡️ 🧎🏼‍➡️ 🧎🏽‍➡️ 🧎🏾‍➡️ 🧎🏿‍➡️ 🧎‍♀️‍➡️ 🧎🏻‍♀️‍➡️ 🧎🏼‍♀️‍➡️ 🧎🏽‍♀️‍➡️ 🧎🏾‍♀️‍➡️ 🧎🏿‍♀️‍➡️ 🧎‍♂️‍➡️ 🧎🏻‍♂️‍➡️ 🧎🏼‍♂️‍➡️ 🧎🏽‍♂️‍➡️ 🧎🏾‍♂️‍➡️ 🧎🏿‍♂️‍➡️ 🧑‍🦯 🧑🏻‍🦯 🧑🏼‍🦯 🧑🏽‍🦯 🧑🏾‍🦯 🧑🏿‍🦯 🧑‍🦯‍➡️ 🧑🏻‍🦯‍➡️ 🧑🏼‍🦯‍➡️ 🧑🏽‍🦯‍➡️ 🧑🏾‍🦯‍➡️ 🧑🏿‍🦯‍➡️ 👨‍🦯 👨🏻‍🦯 👨🏼‍🦯 👨🏽‍🦯 👨🏾‍🦯 👨🏿‍🦯 👨‍🦯‍➡️ 👨🏻‍🦯‍➡️ 👨🏼‍🦯‍➡️ 👨🏽‍🦯‍➡️ 👨🏾‍🦯‍➡️ 👨🏿‍🦯‍➡️ 👩‍🦯 👩🏻‍🦯 👩🏼‍🦯 👩🏽‍🦯 👩🏾‍🦯 👩🏿‍🦯 👩‍🦯‍➡️ 👩🏻‍🦯‍➡️ 👩🏼‍🦯‍➡️ 👩🏽‍🦯‍➡️ 👩🏾‍🦯‍➡️ 👩🏿‍🦯‍➡️ 🧑‍🦼 🧑🏻‍🦼 🧑🏼‍🦼 🧑🏽‍🦼 🧑🏾‍🦼 🧑🏿‍🦼 🧑‍🦼‍➡️ 🧑🏻‍🦼‍➡️ 🧑🏼‍🦼‍➡️ 🧑🏽‍🦼‍➡️ 🧑🏾‍🦼‍➡️ 🧑🏿‍🦼‍➡️ 👨‍🦼 👨🏻‍🦼 👨🏼‍🦼 👨🏽‍🦼 👨🏾‍🦼 👨🏿‍🦼 👨‍🦼‍➡️ 👨🏻‍🦼‍➡️ 👨🏼‍🦼‍➡️ 👨🏽‍🦼‍➡️ 👨🏾‍🦼‍➡️ 👨🏿‍🦼‍➡️ 👩‍🦼 👩🏻‍🦼 👩🏼‍🦼 👩🏽‍🦼 👩🏾‍🦼 👩🏿‍🦼 👩‍🦼‍➡️ 👩🏻‍🦼‍➡️ 👩🏼‍🦼‍➡️ 👩🏽‍🦼‍➡️ 👩🏾‍🦼‍➡️ 👩🏿‍🦼‍➡️ 🧑‍🦽 🧑🏻‍🦽 🧑🏼‍🦽 🧑🏽‍🦽 🧑🏾‍🦽 🧑🏿‍🦽 🧑‍🦽‍➡️ 🧑🏻‍🦽‍➡️ 🧑🏼‍🦽‍➡️ 🧑🏽‍🦽‍➡️ 🧑🏾‍🦽‍➡️ 🧑🏿‍🦽‍➡️ 👨‍🦽 👨🏻‍🦽 👨🏼‍🦽 👨🏽‍🦽 👨🏾‍🦽 👨🏿‍🦽 👨‍🦽‍➡️ 👨🏻‍🦽‍➡️ 👨🏼‍🦽‍➡️ 👨🏽‍🦽‍➡️ 👨🏾‍🦽‍➡️ 👨🏿‍🦽‍➡️ 👩‍🦽 👩🏻‍🦽 👩🏼‍🦽 👩🏽‍🦽 👩🏾‍🦽 👩🏿‍🦽 👩‍🦽‍➡️ 👩🏻‍🦽‍➡️ 👩🏼‍🦽‍➡️ 👩🏽‍🦽‍➡️ 👩🏾‍🦽‍➡️ 👩🏿‍🦽‍➡️ 🏃 🏃🏻 🏃🏼 🏃🏽 🏃🏾 🏃🏿 🏃‍♂️ 🏃🏻‍♂️ 🏃🏼‍♂️ 🏃🏽‍♂️ 🏃🏾‍♂️ 🏃🏿‍♂️ 🏃‍♀️ 🏃🏻‍♀️ 🏃🏼‍♀️ 🏃🏽‍♀️ 🏃🏾‍♀️ 🏃🏿‍♀️ 🏃‍➡️ 🏃🏻‍➡️ 🏃🏼‍➡️ 🏃🏽‍➡️ 🏃🏾‍➡️ 🏃🏿‍➡️ 🏃‍♀️‍➡️ 🏃🏻‍♀️‍➡️ 🏃🏼‍♀️‍➡️ 🏃🏽‍♀️‍➡️ 🏃🏾‍♀️‍➡️ 🏃🏿‍♀️‍➡️ 🏃‍♂️‍➡️ 🏃🏻‍♂️‍➡️ 🏃🏼‍♂️‍➡️ 🏃🏽‍♂️‍➡️ 🏃🏾‍♂️‍➡️ 🏃🏿‍♂️‍➡️ 🧑‍🩰 🧑🏻‍🩰 🧑🏼‍🩰 🧑🏽‍🩰 🧑🏾‍🩰 🧑🏿‍🩰 💃 💃🏻 💃🏼 💃🏽 💃🏾 💃🏿 🕺 🕺🏻 🕺🏼 🕺🏽 🕺🏾 🕺🏿 🕴️ 🕴🏻 🕴🏼 🕴🏽 🕴🏾 🕴🏿 👯 👯🏻 👯🏼 👯🏽 👯🏾 👯🏿 👯‍♂️ 👯🏻‍♂️ 👯🏼‍♂️ 👯🏽‍♂️ 👯🏾‍♂️ 👯🏿‍♂️ 👯‍♀️ 👯🏻‍♀️ 👯🏼‍♀️ 👯🏽‍♀️ 👯🏾‍♀️ 👯🏿‍♀️ 🧑🏻‍🐰‍🧑🏼 🧑🏻‍🐰‍🧑🏽 🧑🏻‍🐰‍🧑🏾 🧑🏻‍🐰‍🧑🏿 🧑🏼‍🐰‍🧑🏻 🧑🏼‍🐰‍🧑🏽 🧑🏼‍🐰‍🧑🏾 🧑🏼‍🐰‍🧑🏿 🧑🏽‍🐰‍🧑🏻 🧑🏽‍🐰‍🧑🏼 🧑🏽‍🐰‍🧑🏾 🧑🏽‍🐰‍🧑🏿 🧑🏾‍🐰‍🧑🏻 🧑🏾‍🐰‍🧑🏼 🧑🏾‍🐰‍🧑🏽 🧑🏾‍🐰‍🧑🏿 🧑🏿‍🐰‍🧑🏻 🧑🏿‍🐰‍🧑🏼 🧑🏿‍🐰‍🧑🏽 🧑🏿‍🐰‍🧑🏾 👨🏻‍🐰‍👨🏼 👨🏻‍🐰‍👨🏽 👨🏻‍🐰‍👨🏾 👨🏻‍🐰‍👨🏿 👨🏼‍🐰‍👨🏻 👨🏼‍🐰‍👨🏽 👨🏼‍🐰‍👨🏾 👨🏼‍🐰‍👨🏿 👨🏽‍🐰‍👨🏻 👨🏽‍🐰‍👨🏼 👨🏽‍🐰‍👨🏾 👨🏽‍🐰‍👨🏿 👨🏾‍🐰‍👨🏻 👨🏾‍🐰‍👨🏼 👨🏾‍🐰‍👨🏽 👨🏾‍🐰‍👨🏿 👨🏿‍🐰‍👨🏻 👨🏿‍🐰‍👨🏼 👨🏿‍🐰‍👨🏽 👨🏿‍🐰‍👨🏾 👩🏻‍🐰‍👩🏼 👩🏻‍🐰‍👩🏽 👩🏻‍🐰‍👩🏾 👩🏻‍🐰‍👩🏿 👩🏼‍🐰‍👩🏻 👩🏼‍🐰‍👩🏽 👩🏼‍🐰‍👩🏾 👩🏼‍🐰‍👩🏿 👩🏽‍🐰‍👩🏻 👩🏽‍🐰‍👩🏼 👩🏽‍🐰‍👩🏾 👩🏽‍🐰‍👩🏿 👩🏾‍🐰‍👩🏻 👩🏾‍🐰‍👩🏼 👩🏾‍🐰‍👩🏽 👩🏾‍🐰‍👩🏿 👩🏿‍🐰‍👩🏻 👩🏿‍🐰‍👩🏼 👩🏿‍🐰‍👩🏽 👩🏿‍🐰‍👩🏾 🧖 🧖🏻 🧖🏼 🧖🏽 🧖🏾 🧖🏿 🧖‍♂️ 🧖🏻‍♂️ 🧖🏼‍♂️ 🧖🏽‍♂️ 🧖🏾‍♂️ 🧖🏿‍♂️ 🧖‍♀️ 🧖🏻‍♀️ 🧖🏼‍♀️ 🧖🏽‍♀️ 🧖🏾‍♀️ 🧖🏿‍♀️ 🧗 🧗🏻 🧗🏼 🧗🏽 🧗🏾 🧗🏿 🧗‍♂️ 🧗🏻‍♂️ 🧗🏼‍♂️ 🧗🏽‍♂️ 🧗🏾‍♂️ 🧗🏿‍♂️ 🧗‍♀️ 🧗🏻‍♀️ 🧗🏼‍♀️ 🧗🏽‍♀️ 🧗🏾‍♀️ 🧗🏿‍♀️ 🤺 🏇 🏇🏻 🏇🏼 🏇🏽 🏇🏾 🏇🏿 ⛷️ 🏂 🏂🏻 🏂🏼 🏂🏽 🏂🏾 🏂🏿 🏌️ 🏌🏻 🏌🏼 🏌🏽 🏌🏾 🏌🏿 🏌️‍♂️ 🏌🏻‍♂️ 🏌🏼‍♂️ 🏌🏽‍♂️ 🏌🏾‍♂️ 🏌🏿‍♂️ 🏌️‍♀️ 🏌🏻‍♀️ 🏌🏼‍♀️ 🏌🏽‍♀️ 🏌🏾‍♀️ 🏌🏿‍♀️ 🏄 🏄🏻 🏄🏼 🏄🏽 🏄🏾 🏄🏿 🏄‍♂️ 🏄🏻‍♂️ 🏄🏼‍♂️ 🏄🏽‍♂️ 🏄🏾‍♂️ 🏄🏿‍♂️ 🏄‍♀️ 🏄🏻‍♀️ 🏄🏼‍♀️ 🏄🏽‍♀️ 🏄🏾‍♀️ 🏄🏿‍♀️ 🚣 🚣🏻 🚣🏼 🚣🏽 🚣🏾 🚣🏿 🚣‍♂️ 🚣🏻‍♂️ 🚣🏼‍♂️ 🚣🏽‍♂️ 🚣🏾‍♂️ 🚣🏿‍♂️ 🚣‍♀️ 🚣🏻‍♀️ 🚣🏼‍♀️ 🚣🏽‍♀️ 🚣🏾‍♀️ 🚣🏿‍♀️ 🏊 🏊🏻 🏊🏼 🏊🏽 🏊🏾 🏊🏿 🏊‍♂️ 🏊🏻‍♂️ 🏊🏼‍♂️ 🏊🏽‍♂️ 🏊🏾‍♂️ 🏊🏿‍♂️ 🏊‍♀️ 🏊🏻‍♀️ 🏊🏼‍♀️ 🏊🏽‍♀️ 🏊🏾‍♀️ 🏊🏿‍♀️ ⛹️ ⛹🏻 ⛹🏼 ⛹🏽 ⛹🏾 ⛹🏿 ⛹️‍♂️ ⛹🏻‍♂️ ⛹🏼‍♂️ ⛹🏽‍♂️ ⛹🏾‍♂️ ⛹🏿‍♂️ ⛹️‍♀️ ⛹🏻‍♀️ ⛹🏼‍♀️ ⛹🏽‍♀️ ⛹🏾‍♀️ ⛹🏿‍♀️ 🏋️ 🏋🏻 🏋🏼 🏋🏽 🏋🏾 🏋🏿 🏋️‍♂️ 🏋🏻‍♂️ 🏋🏼‍♂️ 🏋🏽‍♂️ 🏋🏾‍♂️ 🏋🏿‍♂️ 🏋️‍♀️ 🏋🏻‍♀️ 🏋🏼‍♀️ 🏋🏽‍♀️ 🏋🏾‍♀️ 🏋🏿‍♀️ 🚴 🚴🏻 🚴🏼 🚴🏽 🚴🏾 🚴🏿 🚴‍♂️ 🚴🏻‍♂️ 🚴🏼‍♂️ 🚴🏽‍♂️ 🚴🏾‍♂️ 🚴🏿‍♂️ 🚴‍♀️ 🚴🏻‍♀️ 🚴🏼‍♀️ 🚴🏽‍♀️ 🚴🏾‍♀️ 🚴🏿‍♀️ 🚵 🚵🏻 🚵🏼 🚵🏽 🚵🏾 🚵🏿 🚵‍♂️ 🚵🏻‍♂️ 🚵🏼‍♂️ 🚵🏽‍♂️ 🚵🏾‍♂️ 🚵🏿‍♂️ 🚵‍♀️ 🚵🏻‍♀️ 🚵🏼‍♀️ 🚵🏽‍♀️ 🚵🏾‍♀️ 🚵🏿‍♀️ 🤸 🤸🏻 🤸🏼 🤸🏽 🤸🏾 🤸🏿 🤸‍♂️ 🤸🏻‍♂️ 🤸🏼‍♂️ 🤸🏽‍♂️ 🤸🏾‍♂️ 🤸🏿‍♂️ 🤸‍♀️ 🤸🏻‍♀️ 🤸🏼‍♀️ 🤸🏽‍♀️ 🤸🏾‍♀️ 🤸🏿‍♀️ 🤼 🤼🏻 🤼🏼 🤼🏽 🤼🏾 🤼🏿 🤼‍♂️ 🤼🏻‍♂️ 🤼🏼‍♂️ 🤼🏽‍♂️ 🤼🏾‍♂️ 🤼🏿‍♂️ 🤼‍♀️ 🤼🏻‍♀️ 🤼🏼‍♀️ 🤼🏽‍♀️ 🤼🏾‍♀️ 🤼🏿‍♀️ 🧑🏻‍🫯‍🧑🏼 🧑🏻‍🫯‍🧑🏽 🧑🏻‍🫯‍🧑🏾 🧑🏻‍🫯‍🧑🏿 🧑🏼‍🫯‍🧑🏻 🧑🏼‍🫯‍🧑🏽 🧑🏼‍🫯‍🧑🏾 🧑🏼‍🫯‍🧑🏿 🧑🏽‍🫯‍🧑🏻 🧑🏽‍🫯‍🧑🏼 🧑🏽‍🫯‍🧑🏾 🧑🏽‍🫯‍🧑🏿 🧑🏾‍🫯‍🧑🏻 🧑🏾‍🫯‍🧑🏼 🧑🏾‍🫯‍🧑🏽 🧑🏾‍🫯‍🧑🏿 🧑🏿‍🫯‍🧑🏻 🧑🏿‍🫯‍🧑🏼 🧑🏿‍🫯‍🧑🏽 🧑🏿‍🫯‍🧑🏾 👨🏻‍🫯‍👨🏼 👨🏻‍🫯‍👨🏽 👨🏻‍🫯‍👨🏾 👨🏻‍🫯‍👨🏿 👨🏼‍🫯‍👨🏻 👨🏼‍🫯‍👨🏽 👨🏼‍🫯‍👨🏾 👨🏼‍🫯‍👨🏿 👨🏽‍🫯‍👨🏻 👨🏽‍🫯‍👨🏼 👨🏽‍🫯‍👨🏾 👨🏽‍🫯‍👨🏿 👨🏾‍🫯‍👨🏻 👨🏾‍🫯‍👨🏼 👨🏾‍🫯‍👨🏽 👨🏾‍🫯‍👨🏿 👨🏿‍🫯‍👨🏻 👨🏿‍🫯‍👨🏼 👨🏿‍🫯‍👨🏽 👨🏿‍🫯‍👨🏾 👩🏻‍🫯‍👩🏼 👩🏻‍🫯‍👩🏽 👩🏻‍🫯‍👩🏾 👩🏻‍🫯‍👩🏿 👩🏼‍🫯‍👩🏻 👩🏼‍🫯‍👩🏽 👩🏼‍🫯‍👩🏾 👩🏼‍🫯‍👩🏿 👩🏽‍🫯‍👩🏻 👩🏽‍🫯‍👩🏼 👩🏽‍🫯‍👩🏾 👩🏽‍🫯‍👩🏿 👩🏾‍🫯‍👩🏻 👩🏾‍🫯‍👩🏼 👩🏾‍🫯‍👩🏽 👩🏾‍🫯‍👩🏿 👩🏿‍🫯‍👩🏻 👩🏿‍🫯‍👩🏼 👩🏿‍🫯‍👩🏽 👩🏿‍🫯‍👩🏾 🤽 🤽🏻 🤽🏼 🤽🏽 🤽🏾 🤽🏿 🤽‍♂️ 🤽🏻‍♂️ 🤽🏼‍♂️ 🤽🏽‍♂️ 🤽🏾‍♂️ 🤽🏿‍♂️ 🤽‍♀️ 🤽🏻‍♀️ 🤽🏼‍♀️ 🤽🏽‍♀️ 🤽🏾‍♀️ 🤽🏿‍♀️ 🤾 🤾🏻 🤾🏼 🤾🏽 🤾🏾 🤾🏿 🤾‍♂️ 🤾🏻‍♂️ 🤾🏼‍♂️ 🤾🏽‍♂️ 🤾🏾‍♂️ 🤾🏿‍♂️ 🤾‍♀️ 🤾🏻‍♀️ 🤾🏼‍♀️ 🤾🏽‍♀️ 🤾🏾‍♀️ 🤾🏿‍♀️ 🤹 🤹🏻 🤹🏼 🤹🏽 🤹🏾 🤹🏿 🤹‍♂️ 🤹🏻‍♂️ 🤹🏼‍♂️ 🤹🏽‍♂️ 🤹🏾‍♂️ 🤹🏿‍♂️ 🤹‍♀️ 🤹🏻‍♀️ 🤹🏼‍♀️ 🤹🏽‍♀️ 🤹🏾‍♀️ 🤹🏿‍♀️ 🧘 🧘🏻 🧘🏼 🧘🏽 🧘🏾 🧘🏿 🧘‍♂️ 🧘🏻‍♂️ 🧘🏼‍♂️ 🧘🏽‍♂️ 🧘🏾‍♂️ 🧘🏿‍♂️ 🧘‍♀️ 🧘🏻‍♀️ 🧘🏼‍♀️ 🧘🏽‍♀️ 🧘🏾‍♀️ 🧘🏿‍♀️ 🛀 🛀🏻 🛀🏼 🛀🏽 🛀🏾 🛀🏿 🛌 🛌🏻 🛌🏼 🛌🏽 🛌🏾 🛌🏿 🧑‍🤝‍🧑 🧑🏻‍🤝‍🧑🏻 🧑🏻‍🤝‍🧑🏼 🧑🏻‍🤝‍🧑🏽 🧑🏻‍🤝‍🧑🏾 🧑🏻‍🤝‍🧑🏿 🧑🏼‍🤝‍🧑🏻 🧑🏼‍🤝‍🧑🏼 🧑🏼‍🤝‍🧑🏽 🧑🏼‍🤝‍🧑🏾 🧑🏼‍🤝‍🧑🏿 🧑🏽‍🤝‍🧑🏻 🧑🏽‍🤝‍🧑🏼 🧑🏽‍🤝‍🧑🏽 🧑🏽‍🤝‍🧑🏾 🧑🏽‍🤝‍🧑🏿 🧑🏾‍🤝‍🧑🏻 🧑🏾‍🤝‍🧑🏼 🧑🏾‍🤝‍🧑🏽 🧑🏾‍🤝‍🧑🏾 🧑🏾‍🤝‍🧑🏿 🧑🏿‍🤝‍🧑🏻 🧑🏿‍🤝‍🧑🏼 🧑🏿‍🤝‍🧑🏽 🧑🏿‍🤝‍🧑🏾 🧑🏿‍🤝‍🧑🏿 👭 👭🏻 👩🏻‍🤝‍👩🏼 👩🏻‍🤝‍👩🏽 👩🏻‍🤝‍👩🏾 👩🏻‍🤝‍👩🏿 👩🏼‍🤝‍👩🏻 👭🏼 👩🏼‍🤝‍👩🏽 👩🏼‍🤝‍👩🏾 👩🏼‍🤝‍👩🏿 👩🏽‍🤝‍👩🏻 👩🏽‍🤝‍👩🏼 👭🏽 👩🏽‍🤝‍👩🏾 👩🏽‍🤝‍👩🏿 👩🏾‍🤝‍👩🏻 👩🏾‍🤝‍👩🏼 👩🏾‍🤝‍👩🏽 👭🏾 👩🏾‍🤝‍👩🏿 👩🏿‍🤝‍👩🏻 👩🏿‍🤝‍👩🏼 👩🏿‍🤝‍👩🏽 👩🏿‍🤝‍👩🏾 👭🏿 👫 👫🏻 👩🏻‍🤝‍👨🏼 👩🏻‍🤝‍👨🏽 👩🏻‍🤝‍👨🏾 👩🏻‍🤝‍👨🏿 👩🏼‍🤝‍👨🏻 👫🏼 👩🏼‍🤝‍👨🏽 👩🏼‍🤝‍👨🏾 👩🏼‍🤝‍👨🏿 👩🏽‍🤝‍👨🏻 👩🏽‍🤝‍👨🏼 👫🏽 👩🏽‍🤝‍👨🏾 👩🏽‍🤝‍👨🏿 👩🏾‍🤝‍👨🏻 👩🏾‍🤝‍👨🏼 👩🏾‍🤝‍👨🏽 👫🏾 👩🏾‍🤝‍👨🏿 👩🏿‍🤝‍👨🏻 👩🏿‍🤝‍👨🏼 👩🏿‍🤝‍👨🏽 👩🏿‍🤝‍👨🏾 👫🏿 👬 👬🏻 👨🏻‍🤝‍👨🏼 👨🏻‍🤝‍👨🏽 👨🏻‍🤝‍👨🏾 👨🏻‍🤝‍👨🏿 👨🏼‍🤝‍👨🏻 👬🏼 👨🏼‍🤝‍👨🏽 👨🏼‍🤝‍👨🏾 👨🏼‍🤝‍👨🏿 👨🏽‍🤝‍👨🏻 👨🏽‍🤝‍👨🏼 👬🏽 👨🏽‍🤝‍👨🏾 👨🏽‍🤝‍👨🏿 👨🏾‍🤝‍👨🏻 👨🏾‍🤝‍👨🏼 👨🏾‍🤝‍👨🏽 👬🏾 👨🏾‍🤝‍👨🏿 👨🏿‍🤝‍👨🏻 👨🏿‍🤝‍👨🏼 👨🏿‍🤝‍👨🏽 👨🏿‍🤝‍👨🏾 👬🏿 💏 💏🏻 💏🏼 💏🏽 💏🏾 💏🏿 🧑🏻‍❤️‍💋‍🧑🏼 🧑🏻‍❤️‍💋‍🧑🏽 🧑🏻‍❤️‍💋‍🧑🏾 🧑🏻‍❤️‍💋‍🧑🏿 🧑🏼‍❤️‍💋‍🧑🏻 🧑🏼‍❤️‍💋‍🧑🏽 🧑🏼‍❤️‍💋‍🧑🏾 🧑🏼‍❤️‍💋‍🧑🏿 🧑🏽‍❤️‍💋‍🧑🏻 🧑🏽‍❤️‍💋‍🧑🏼 🧑🏽‍❤️‍💋‍🧑🏾 🧑🏽‍❤️‍💋‍🧑🏿 🧑🏾‍❤️‍💋‍🧑🏻 🧑🏾‍❤️‍💋‍🧑🏼 🧑🏾‍❤️‍💋‍🧑🏽 🧑🏾‍❤️‍💋‍🧑🏿 🧑🏿‍❤️‍💋‍🧑🏻 🧑🏿‍❤️‍💋‍🧑🏼 🧑🏿‍❤️‍💋‍🧑🏽 🧑🏿‍❤️‍💋‍🧑🏾 👩‍❤️‍💋‍👨 👩🏻‍❤️‍💋‍👨🏻 👩🏻‍❤️‍💋‍👨🏼 👩🏻‍❤️‍💋‍👨🏽 👩🏻‍❤️‍💋‍👨🏾 👩🏻‍❤️‍💋‍👨🏿 👩🏼‍❤️‍💋‍👨🏻 👩🏼‍❤️‍💋‍👨🏼 👩🏼‍❤️‍💋‍👨🏽 👩🏼‍❤️‍💋‍👨🏾 👩🏼‍❤️‍💋‍👨🏿 👩🏽‍❤️‍💋‍👨🏻 👩🏽‍❤️‍💋‍👨🏼 👩🏽‍❤️‍💋‍👨🏽 👩🏽‍❤️‍💋‍👨🏾 👩🏽‍❤️‍💋‍👨🏿 👩🏾‍❤️‍💋‍👨🏻 👩🏾‍❤️‍💋‍👨🏼 👩🏾‍❤️‍💋‍👨🏽 👩🏾‍❤️‍💋‍👨🏾 👩🏾‍❤️‍💋‍👨🏿 👩🏿‍❤️‍💋‍👨🏻 👩🏿‍❤️‍💋‍👨🏼 👩🏿‍❤️‍💋‍👨🏽 👩🏿‍❤️‍💋‍👨🏾 👩🏿‍❤️‍💋‍👨🏿 👨‍❤️‍💋‍👨 👨🏻‍❤️‍💋‍👨🏻 👨🏻‍❤️‍💋‍👨🏼 👨🏻‍❤️‍💋‍👨🏽 👨🏻‍❤️‍💋‍👨🏾 👨🏻‍❤️‍💋‍👨🏿 👨🏼‍❤️‍💋‍👨🏻 👨🏼‍❤️‍💋‍👨🏼 👨🏼‍❤️‍💋‍👨🏽 👨🏼‍❤️‍💋‍👨🏾 👨🏼‍❤️‍💋‍👨🏿 👨🏽‍❤️‍💋‍👨🏻 👨🏽‍❤️‍💋‍👨🏼 👨🏽‍❤️‍💋‍👨🏽 👨🏽‍❤️‍💋‍👨🏾 👨🏽‍❤️‍💋‍👨🏿 👨🏾‍❤️‍💋‍👨🏻 👨🏾‍❤️‍💋‍👨🏼 👨🏾‍❤️‍💋‍👨🏽 👨🏾‍❤️‍💋‍👨🏾 👨🏾‍❤️‍💋‍👨🏿 👨🏿‍❤️‍💋‍👨🏻 👨🏿‍❤️‍💋‍👨🏼 👨🏿‍❤️‍💋‍👨🏽 👨🏿‍❤️‍💋‍👨🏾 👨🏿‍❤️‍💋‍👨🏿 👩‍❤️‍💋‍👩 👩🏻‍❤️‍💋‍👩🏻 👩🏻‍❤️‍💋‍👩🏼 👩🏻‍❤️‍💋‍👩🏽 👩🏻‍❤️‍💋‍👩🏾 👩🏻‍❤️‍💋‍👩🏿 👩🏼‍❤️‍💋‍👩🏻 👩🏼‍❤️‍💋‍👩🏼 👩🏼‍❤️‍💋‍👩🏽 👩🏼‍❤️‍💋‍👩🏾 👩🏼‍❤️‍💋‍👩🏿 👩🏽‍❤️‍💋‍👩🏻 👩🏽‍❤️‍💋‍👩🏼 👩🏽‍❤️‍💋‍👩🏽 👩🏽‍❤️‍💋‍👩🏾 👩🏽‍❤️‍💋‍👩🏿 👩🏾‍❤️‍💋‍👩🏻 👩🏾‍❤️‍💋‍👩🏼 👩🏾‍❤️‍💋‍👩🏽 👩🏾‍❤️‍💋‍👩🏾 👩🏾‍❤️‍💋‍👩🏿 👩🏿‍❤️‍💋‍👩🏻 👩🏿‍❤️‍💋‍👩🏼 👩🏿‍❤️‍💋‍👩🏽 👩🏿‍❤️‍💋‍👩🏾 👩🏿‍❤️‍💋‍👩🏿 💑 💑🏻 💑🏼 💑🏽 💑🏾 💑🏿 🧑🏻‍❤️‍🧑🏼 🧑🏻‍❤️‍🧑🏽 🧑🏻‍❤️‍🧑🏾 🧑🏻‍❤️‍🧑🏿 🧑🏼‍❤️‍🧑🏻 🧑🏼‍❤️‍🧑🏽 🧑🏼‍❤️‍🧑🏾 🧑🏼‍❤️‍🧑🏿 🧑🏽‍❤️‍🧑🏻 🧑🏽‍❤️‍🧑🏼 🧑🏽‍❤️‍🧑🏾 🧑🏽‍❤️‍🧑🏿 🧑🏾‍❤️‍🧑🏻 🧑🏾‍❤️‍🧑🏼 🧑🏾‍❤️‍🧑🏽 🧑🏾‍❤️‍🧑🏿 🧑🏿‍❤️‍🧑🏻 🧑🏿‍❤️‍🧑🏼 🧑🏿‍❤️‍🧑🏽 🧑🏿‍❤️‍🧑🏾 👩‍❤️‍👨 👩🏻‍❤️‍👨🏻 👩🏻‍❤️‍👨🏼 👩🏻‍❤️‍👨🏽 👩🏻‍❤️‍👨🏾 👩🏻‍❤️‍👨🏿 👩🏼‍❤️‍👨🏻 👩🏼‍❤️‍👨🏼 👩🏼‍❤️‍👨🏽 👩🏼‍❤️‍👨🏾 👩🏼‍❤️‍👨🏿 👩🏽‍❤️‍👨🏻 👩🏽‍❤️‍👨🏼 👩🏽‍❤️‍👨🏽 👩🏽‍❤️‍👨🏾 👩🏽‍❤️‍👨🏿 👩🏾‍❤️‍👨🏻 👩🏾‍❤️‍👨🏼 👩🏾‍❤️‍👨🏽 👩🏾‍❤️‍👨🏾 👩🏾‍❤️‍👨🏿 👩🏿‍❤️‍👨🏻 👩🏿‍❤️‍👨🏼 👩🏿‍❤️‍👨🏽 👩🏿‍❤️‍👨🏾 👩🏿‍❤️‍👨🏿 👨‍❤️‍👨 👨🏻‍❤️‍👨🏻 👨🏻‍❤️‍👨🏼 👨🏻‍❤️‍👨🏽 👨🏻‍❤️‍👨🏾 👨🏻‍❤️‍👨🏿 👨🏼‍❤️‍👨🏻 👨🏼‍❤️‍👨🏼 👨🏼‍❤️‍👨🏽 👨🏼‍❤️‍👨🏾 👨🏼‍❤️‍👨🏿 👨🏽‍❤️‍👨🏻 👨🏽‍❤️‍👨🏼 👨🏽‍❤️‍👨🏽 👨🏽‍❤️‍👨🏾 👨🏽‍❤️‍👨🏿 👨🏾‍❤️‍👨🏻 👨🏾‍❤️‍👨🏼 👨🏾‍❤️‍👨🏽 👨🏾‍❤️‍👨🏾 👨🏾‍❤️‍👨🏿 👨🏿‍❤️‍👨🏻 👨🏿‍❤️‍👨🏼 👨🏿‍❤️‍👨🏽 👨🏿‍❤️‍👨🏾 👨🏿‍❤️‍👨🏿 👩‍❤️‍👩 👩🏻‍❤️‍👩🏻 👩🏻‍❤️‍👩🏼 👩🏻‍❤️‍👩🏽 👩🏻‍❤️‍👩🏾 👩🏻‍❤️‍👩🏿 👩🏼‍❤️‍👩🏻 👩🏼‍❤️‍👩🏼 👩🏼‍❤️‍👩🏽 👩🏼‍❤️‍👩🏾 👩🏼‍❤️‍👩🏿 👩🏽‍❤️‍👩🏻 👩🏽‍❤️‍👩🏼 👩🏽‍❤️‍👩🏽 👩🏽‍❤️‍👩🏾 👩🏽‍❤️‍👩🏿 👩🏾‍❤️‍👩🏻 👩🏾‍❤️‍👩🏼 👩🏾‍❤️‍👩🏽 👩🏾‍❤️‍👩🏾 👩🏾‍❤️‍👩🏿 👩🏿‍❤️‍👩🏻 👩🏿‍❤️‍👩🏼 👩🏿‍❤️‍👩🏽 👩🏿‍❤️‍👩🏾 👩🏿‍❤️‍👩🏿 👨‍👩‍👦 👨‍👩‍👧 👨‍👩‍👧‍👦 👨‍👩‍👦‍👦 👨‍👩‍👧‍👧 👨‍👨‍👦 👨‍👨‍👧 👨‍👨‍👧‍👦 👨‍👨‍👦‍👦 👨‍👨‍👧‍👧 👩‍👩‍👦 👩‍👩‍👧 👩‍👩‍👧‍👦 👩‍👩‍👦‍👦 👩‍👩‍👧‍👧 👨‍👦 👨‍👦‍👦 👨‍👧 👨‍👧‍👦 👨‍👧‍👧 👩‍👦 👩‍👦‍👦 👩‍👧 👩‍👧‍👦 👩‍👧‍👧 🗣️ 👤 👥 🫂 👪 🧑‍🧑‍🧒 🧑‍🧑‍🧒‍🧒 🧑‍🧒 🧑‍🧒‍🧒 👣 🫆""",
            "Animais e natureza" to """🐵 🐒 🦍 🦧 🐶 🐕 🦮 🐕‍🦺 🐩 🐺 🦊 🦝 🐱 🐈 🐈‍⬛ 🦁 🐯 🐅 🐆 🐴 🫎 🫏 🐎 🦄 🦓 🦌 🦬 🐮 🐂 🐃 🐄 🐷 🐖 🐗 🐽 🐏 🐑 🐐 🐪 🐫 🦙 🦒 🐘 🦣 🦏 🦛 🐭 🐁 🐀 🐹 🐰 🐇 🐿️ 🦫 🦔 🦇 🐻 🐻‍❄️ 🐨 🐼 🦥 🦦 🦨 🦘 🦡 🐾 🦃 🐔 🐓 🐣 🐤 🐥 🐦 🐧 🕊️ 🦅 🦆 🦢 🦉 🦤 🪶 🦩 🦚 🦜 🪽 🐦‍⬛ 🪿 🐦‍🔥 🐸 🐊 🐢 🦎 🐍 🐲 🐉 🦕 🦖 🐳 🐋 🐬 🫍 🦭 🐟 🐠 🐡 🦈 🐙 🐚 🪸 🪼 🦀 🦞 🦐 🦑 🦪 🐌 🦋 🫌 🐛 🐜 🐝 🪲 🐞 🦗 🪳 🕷️ 🕸️ 🦂 🦟 🪰 🪱 🦠 💐 🌸 💮 🪷 🏵️ 🌹 🥀 🌺 🌻 🌼 🌷 🪻 🌱 🪴 🌲 🌳 🌴 🌵 🌾 🌿 ☘️ 🍀 🍁 🍂 🍃 🪹 🪺 🍄 🪾""",
            "Comidas e bebidas" to """🍇 🍈 🍉 🍊 🍋 🍋‍🟩 🍌 🍍 🥭 🍎 🍏 🍐 🍑 🍒 🍓 🫐 🥝 🍅 🫒 🥥 🥑 🍆 🥔 🥕 🌽 🌶️ 🫑 🥒 🫝 🥬 🥦 🧄 🧅 🥜 🫘 🌰 🫚 🫛 🍄‍🟫 🫜 🍞 🥐 🥖 🫓 🥨 🥯 🥞 🧇 🧀 🍖 🍗 🥩 🥓 🍔 🍟 🍕 🌭 🥪 🌮 🌯 🫔 🥙 🧆 🥚 🍳 🥘 🍲 🫕 🥣 🥗 🍿 🧈 🧂 🥫 🍱 🍘 🍙 🍚 🍛 🍜 🍝 🍠 🍢 🍣 🍤 🍥 🥮 🍡 🥟 🥠 🥡 🍦 🍧 🍨 🍩 🍪 🎂 🍰 🧁 🥧 🍫 🍬 🍭 🍮 🍯 🍼 🥛 ☕ 🫖 🍵 🍶 🍾 🍷 🍸 🍹 🍺 🍻 🥂 🥃 🫗 🥤 🧋 🧃 🧉 🧊 🥢 🍽️ 🍴 🥄 🔪 🫙 🏺""",
            "Viagens e lugares" to """🌍 🌎 🌏 🌐 🗺️ 🗾 🧭 🏔️ ⛰️ 🛘 🌋 🗻 🏕️ 🏖️ 🏜️ 🏝️ 🏞️ 🏟️ 🏛️ 🏗️ 🧱 🪨 🪵 🛖 🏘️ 🏚️ 🏠 🏡 🏢 🏣 🏤 🏥 🏦 🏨 🏩 🏪 🏫 🏬 🏭 🏯 🏰 💒 🗼 🗽 ⛪ 🕌 🛕 🕍 ⛩️ 🕋 ⛲ ⛺ 🌁 🌃 🏙️ 🌄 🌅 🌆 🌇 🌉 ♨️ 🎠 🛝 🎡 🎢 💈 🎪 🚂 🚃 🚄 🚅 🚆 🚇 🚈 🚉 🚊 🚝 🚞 🚋 🚌 🚍 🚎 🚐 🚑 🚒 🚓 🚔 🚕 🚖 🚗 🚘 🚙 🛻 🚚 🚛 🚜 🏎️ 🏍️ 🛵 🦽 🦼 🛺 🚲 🛴 🛹 🛼 🚏 🛣️ 🛤️ 🛢️ ⛽ 🛞 🚨 🚥 🚦 🛑 🚧 🛙 ⚓ 🛟 ⛵ 🛶 🚤 🛳️ ⛴️ 🛥️ 🚢 ✈️ 🛩️ 🛫 🛬 🪂 💺 🚁 🚟 🚠 🚡 🛰️ 🚀 🛸 🛎️ 🧳 ⌛ ⏳ ⌚ ⏰ ⏱️ ⏲️ 🕰️ 🕛 🕧 🕐 🕜 🕑 🕝 🕒 🕞 🕓 🕟 🕔 🕠 🕕 🕡 🕖 🕢 🕗 🕣 🕘 🕤 🕙 🕥 🕚 🕦 🌑 🌒 🌓 🌔 🌕 🌖 🌗 🌘 🌙 🌚 🌛 🌜 🌡️ ☀️ 🌝 🌞 🪐 ⭐ 🌟 🌠 🌌 ☁️ ⛅ ⛈️ 🌤️ 🌥️ 🌦️ 🌧️ 🌨️ 🌩️ 🌪️ 🌫️ 🌬️ 🌀 🌈 🌂 ☂️ ☔ ⛱️ ⚡ ❄️ ☃️ ⛄ ☄️ 🪋 🔥 💧 🌊""",
            "Atividades" to """🎃 🎄 🎆 🎇 🧨 ✨ 🎈 🎉 🎊 🎋 🎍 🎎 🎏 🎐 🎑 🧧 🎀 🎁 🎗️ 🎟️ 🎫 🎖️ 🏆 🏅 🥇 🥈 🥉 ⚽ ⚾ 🥎 🏀 🏐 🏈 🏉 🎾 🥏 🎳 🏏 🏑 🏒 🥍 🏓 🏸 🥊 🥋 🥅 ⛳ ⛸️ 🎣 🤿 🎽 🎿 🛷 🥌 🎯 🪀 🪁 🔫 🎱 🔮 🪄 🎮 🕹️ 🎰 🎲 🧩 🧸 🪅 🪩 🪆 ♠️ ♥️ ♦️ ♣️ ♟️ 🃏 🀄 🎴 🎭 🖼️ 🎨 🧵 🪡 🧶 🪢""",
            "Objetos" to """👓 🕶️ 🥽 🥼 🦺 👔 👕 👖 🧣 🧤 🧥 🧦 👗 👘 🥻 🩱 🩲 🩳 👙 👚 🪭 👛 👜 👝 🛍️ 🎒 🩴 👞 👟 🥾 🥿 👠 👡 🩰 👢 🪮 👑 👒 🎩 🎓 🧢 🪖 ⛑️ 📿 💄 💍 💎 🔇 🔈 🔉 🔊 📢 📣 📯 🔔 🔕 🎼 🎵 🎶 🎙️ 🎚️ 🎛️ 🎤 🎧 📻 🎷 🎺 🪊 🪗 🎸 🎹 🎻 🪕 🥁 🪘 🪇 🪈 🪉 📱 📲 ☎️ 📞 📟 📠 🔋 🪫 🔌 💻 🖥️ 🖨️ ⌨️ 🖱️ 🖲️ 💽 💾 💿 📀 🧮 🎥 🎞️ 📽️ 🎬 📺 📷 📸 📹 📼 🔍 🔎 🕯️ 💡 🔦 🏮 🪔 📔 📕 📖 📗 📘 📙 📚 📓 📒 📃 📜 📄 📰 🗞️ 📑 🔖 🏷️ 🪙 💰 🪎 💴 💵 💶 💷 💸 💳 🧾 💹 ✉️ 📧 📨 📩 📤 📥 📦 📫 📪 📬 📭 📮 🗳️ ✏️ ✒️ 🖋️ 🖊️ 🖌️ 🖍️ 📝 🪌 💼 📁 📂 🗂️ 📅 📆 🗒️ 🗓️ 📇 📈 📉 📊 📋 📌 📍 📎 🖇️ 📏 📐 ✂️ 🗃️ 🗄️ 🗑️ 🔒 🔓 🔏 🔐 🔑 🗝️ 🪍 🔨 🪓 ⛏️ ⚒️ 🛠️ 🗡️ ⚔️ 💣 🪃 🏹 🛡️ 🪚 🔧 🪛 🔩 ⚙️ 🗜️ ⚖️ 🦯 🔗 ⛓️‍💥 ⛓️ 🪝 🧰 🧲 🪜 🪏 ⚗️ 🧪 🧫 🧬 🔬 🔭 📡 💉 🩸 💊 🩹 🩼 🩺 🩻 🚪 🛗 🪞 🪟 🛏️ 🛋️ 🪑 🚽 🪠 🚿 🛁 🪤 🪒 🧴 🧷 🧹 🧺 🧻 🪣 🧼 🫧 🪥 🧽 🧯 🛒 🚬 ⚰️ 🪦 ⚱️ 🧿 🪬 🗿 🪧 🪪""",
            "Símbolos" to """🏧 🚮 🚰 ♿ 🚹 🚺 🚻 🚼 🚾 🛂 🛃 🛄 🛅 ⚠️ 🚸 ⛔ 🚫 🚳 🚭 🚯 🚱 🚷 📵 🔞 ☢️ ☣️ ⬆️ ↗️ ➡️ ↘️ ⬇️ ↙️ ⬅️ ↖️ ↕️ ↔️ ↩️ ↪️ ⤴️ ⤵️ 🔃 🔄 🔙 🔚 🔛 🔜 🔝 🛐 ⚛️ 🕉️ ✡️ ☸️ ☯️ ✝️ ☦️ ☪️ ☮️ 🕎 🔯 🪯 ♈ ♉ ♊ ♋ ♌ ♍ ♎ ♏ ♐ ♑ ♒ ♓ ⛎ 🔀 🔁 🔂 ▶️ ⏩ ⏭️ ⏯️ ◀️ ⏪ ⏮️ 🔼 ⏫ 🔽 ⏬ ⏸️ ⏹️ ⏺️ ⏏️ 🎦 🔅 🔆 📶 🛜 📳 📴 ♀️ ♂️ ⚧️ ✖️ ➕ ➖ ➗ 🟰 ♾️ ‼️ ⁉️ ❓ ❔ ❕ ❗ 〰️ 💱 💲 ⚕️ ♻️ ⚜️ 🔱 📛 🔰 ⭕ ✅ ☑️ ✔️ ❌ ❎ ➰ ➿ 〽️ ✳️ ✴️ ❇️ ©️ ®️ ™️ 🫟 #️⃣ *️⃣ 0️⃣ 1️⃣ 2️⃣ 3️⃣ 4️⃣ 5️⃣ 6️⃣ 7️⃣ 8️⃣ 9️⃣ 🔟 🔠 🔡 🔢 🔣 🔤 🅰️ 🆎 🅱️ 🆑 🆒 🆓 ℹ️ 🆔 Ⓜ️ 🆕 🆖 🅾️ 🆗 🅿️ 🆘 🆙 🆚 🈁 🈂️ 🈷️ 🈶 🈯 🉐 🈹 🈚 🈲 🉑 🈸 🈴 🈳 ㊗️ ㊙️ 🈺 🈵 🔴 🟠 🟡 🟢 🔵 🟣 🟤 ⚫ ⚪ 🟥 🟧 🟨 🟩 🟦 🟪 🟫 ⬛ ⬜ ◼️ ◻️ ◾ ◽ ▪️ ▫️ 🔶 🔷 🔸 🔹 🔺 🔻 💠 🔘 🔳 🔲""",
            "Bandeiras" to """🏁 🚩 🎌 🏴 🏳️ 🏳️‍🌈 🏳️‍⚧️ 🏴‍☠️ 🇦🇨 🇦🇩 🇦🇪 🇦🇫 🇦🇬 🇦🇮 🇦🇱 🇦🇲 🇦🇴 🇦🇶 🇦🇷 🇦🇸 🇦🇹 🇦🇺 🇦🇼 🇦🇽 🇦🇿 🇧🇦 🇧🇧 🇧🇩 🇧🇪 🇧🇫 🇧🇬 🇧🇭 🇧🇮 🇧🇯 🇧🇱 🇧🇲 🇧🇳 🇧🇴 🇧🇶 🇧🇷 🇧🇸 🇧🇹 🇧🇻 🇧🇼 🇧🇾 🇧🇿 🇨🇦 🇨🇨 🇨🇩 🇨🇫 🇨🇬 🇨🇭 🇨🇮 🇨🇰 🇨🇱 🇨🇲 🇨🇳 🇨🇴 🇨🇵 🇨🇶 🇨🇷 🇨🇺 🇨🇻 🇨🇼 🇨🇽 🇨🇾 🇨🇿 🇩🇪 🇩🇬 🇩🇯 🇩🇰 🇩🇲 🇩🇴 🇩🇿 🇪🇦 🇪🇨 🇪🇪 🇪🇬 🇪🇭 🇪🇷 🇪🇸 🇪🇹 🇪🇺 🇫🇮 🇫🇯 🇫🇰 🇫🇲 🇫🇴 🇫🇷 🇬🇦 🇬🇧 🇬🇩 🇬🇪 🇬🇫 🇬🇬 🇬🇭 🇬🇮 🇬🇱 🇬🇲 🇬🇳 🇬🇵 🇬🇶 🇬🇷 🇬🇸 🇬🇹 🇬🇺 🇬🇼 🇬🇾 🇭🇰 🇭🇲 🇭🇳 🇭🇷 🇭🇹 🇭🇺 🇮🇨 🇮🇩 🇮🇪 🇮🇱 🇮🇲 🇮🇳 🇮🇴 🇮🇶 🇮🇷 🇮🇸 🇮🇹 🇯🇪 🇯🇲 🇯🇴 🇯🇵 🇰🇪 🇰🇬 🇰🇭 🇰🇮 🇰🇲 🇰🇳 🇰🇵 🇰🇷 🇰🇼 🇰🇾 🇰🇿 🇱🇦 🇱🇧 🇱🇨 🇱🇮 🇱🇰 🇱🇷 🇱🇸 🇱🇹 🇱🇺 🇱🇻 🇱🇾 🇲🇦 🇲🇨 🇲🇩 🇲🇪 🇲🇫 🇲🇬 🇲🇭 🇲🇰 🇲🇱 🇲🇲 🇲🇳 🇲🇴 🇲🇵 🇲🇶 🇲🇷 🇲🇸 🇲🇹 🇲🇺 🇲🇻 🇲🇼 🇲🇽 🇲🇾 🇲🇿 🇳🇦 🇳🇨 🇳🇪 🇳🇫 🇳🇬 🇳🇮 🇳🇱 🇳🇴 🇳🇵 🇳🇷 🇳🇺 🇳🇿 🇴🇲 🇵🇦 🇵🇪 🇵🇫 🇵🇬 🇵🇭 🇵🇰 🇵🇱 🇵🇲 🇵🇳 🇵🇷 🇵🇸 🇵🇹 🇵🇼 🇵🇾 🇶🇦 🇷🇪 🇷🇴 🇷🇸 🇷🇺 🇷🇼 🇸🇦 🇸🇧 🇸🇨 🇸🇩 🇸🇪 🇸🇬 🇸🇭 🇸🇮 🇸🇯 🇸🇰 🇸🇱 🇸🇲 🇸🇳 🇸🇴 🇸🇷 🇸🇸 🇸🇹 🇸🇻 🇸🇽 🇸🇾 🇸🇿 🇹🇦 🇹🇨 🇹🇩 🇹🇫 🇹🇬 🇹🇭 🇹🇯 🇹🇰 🇹🇱 🇹🇲 🇹🇳 🇹🇴 🇹🇷 🇹🇹 🇹🇻 🇹🇼 🇹🇿 🇺🇦 🇺🇬 🇺🇲 🇺🇳 🇺🇸 🇺🇾 🇺🇿 🇻🇦 🇻🇨 🇻🇪 🇻🇬 🇻🇮 🇻🇳 🇻🇺 🇼🇫 🇼🇸 🇽🇰 🇾🇪 🇾🇹 🇿🇦 🇿🇲 🇿🇼 🏴󠁧󠁢󠁥󠁮󠁧󠁿 🏴󠁧󠁢󠁳󠁣󠁴󠁿 🏴󠁧󠁢󠁷󠁬󠁳󠁿"""
        )

        val symbolCategories = linkedMapOf(
            "Matemática" to "± × ÷ ≠ ≈ ≤ ≥ ∞ √ ∑ ∏ π ∆ ∇ ∫ ∮ ∂ ∴ ∵ ∝ ∠ ⊥ ∥ ∧ ∨ ∩ ∪ ⊂ ⊃ ⊆ ⊇ ∈ ∉ ∅ ℕ ℤ ℚ ℝ ℂ ℵ ℏ ℓ",
            "Moedas" to "R$ $ € £ ¥ ₿ ¢ ₣ ₩ ₪ ₹ ₽ ₺ ₴ ₦ ₱ ₲ ₡ ₫ ₭ ₮ ₸ ₼ ₾",
            "Pontuação" to "¡ ¿ ‽ ؟ ؟ ؛ ، ۔ 。 、 〃 ″ ′ ‴ ⁇ ⁈ ⁉ ※ ‼ ⁂ ⁎ ⁕ ⁖ ⁘ ⁙ ⁚ ⁛ ⁜ ⁝ ⁞",
            "Direitos e marcas" to "© ® ™ ℠ ℗ § ¶ † ‡ № ℃ ℉ ° ‰ ‱ ℅ ℆ ℮",
            "Frações e ordinais" to "¼ ½ ¾ ⅓ ⅔ ⅕ ⅖ ⅗ ⅘ ⅙ ⅚ ⅛ ⅜ ⅝ ⅞ ¹ ² ³ ⁴ ⁵ ⁶ ⁷ ⁸ ⁹ ⁰ ₀ ₁ ₂ ₃ ₄ ₅ ₆ ₇ ₈ ₉"
        )
        val elementCategories = linkedMapOf(
            "Formas" to "○ ● ◯ ◉ ◎ ◌ ◍ ◐ ◑ ◒ ◓ ◔ ◕ □ ■ ▢ ▣ ▤ ▥ ▦ ▧ ▨ ▩ ▪ ▫ ▬ ▲ △ ▴ ▵ ▼ ▽ ▾ ▿ ▶ ▷ ▸ ▹ ◀ ◁ ◂ ◃ ◆ ◇ ◈ ◊ ⬟ ⬠ ⬡ ⬢ ⬣",
            "Estrelas e marcas" to "★ ☆ ✦ ✧ ✩ ✪ ✫ ✬ ✭ ✮ ✯ ✰ ❂ ❉ ❊ ❋ ✱ ✲ ✳ ✴ ✵ ✶ ✷ ✸ ✹ ✺ ✻ ✼ ✽ ✾ ✿ ❀ ❁ ❃ ❇ ❈ ✓ ✔ ✕ ✖ ✗ ✘ ☑ ☒ ☐",
            "Corações e naipes" to "♡ ♥ ❤ ❥ ❣ ღ ❦ ❧ ♠ ♤ ♣ ♧ ♦ ♢",
            "Linhas" to "─ ━ │ ┃ ┄ ┅ ┆ ┇ ┈ ┉ ┊ ┋ ╌ ╍ ╎ ╏ ═ ║ ╒ ╓ ╔ ╕ ╖ ╗ ╘ ╙ ╚ ╛ ╜ ╝ ╞ ╟ ╠ ╡ ╢ ╣ ╤ ╥ ╦ ╧ ╨ ╩ ╪ ╫ ╬"
        )
        val vectorCategories = linkedMapOf(
            "Setas" to "← ↑ → ↓ ↔ ↕ ↖ ↗ ↘ ↙ ↚ ↛ ↜ ↝ ↞ ↟ ↠ ↡ ↢ ↣ ↤ ↥ ↦ ↧ ↩ ↪ ↫ ↬ ↭ ↮ ↯ ↰ ↱ ↲ ↳ ↴ ↵ ↶ ↷ ↸ ↹ ↺ ↻ ⇐ ⇑ ⇒ ⇓ ⇔ ⇕ ⇖ ⇗ ⇘ ⇙ ⇚ ⇛ ⇜ ⇝ ⇢ ⇠ ⇡ ⇣ ➔ ➜ ➝ ➞ ➟ ➠ ➤ ➥ ➦ ➧ ➨",
            "Diagramas" to "┌ ┬ ┐ ├ ┼ ┤ └ ┴ ┘ ╔ ╦ ╗ ╠ ╬ ╣ ╚ ╩ ╝ ╭ ╮ ╯ ╰ ╱ ╲ ╳ ╴ ╵ ╶ ╷ ╸ ╹ ╺ ╻ ╼ ╽ ╾ ╿",
            "Interface" to "☰ ☷ ☲ ☱ ⚙ ⌕ ⌂ ⌘ ⌥ ⎋ ⏻ ⏼ ⏽ ⏵ ⏴ ⏸ ⏹ ⏺ ⏏ ⌦ ⌫ ⌧ ⌨ ⌖ ⌗ ⌑ ⌬ ⌭ ⌮ ⌯ ⌰ ⌱ ⌲ ⌳",
            "Fluxos" to "⟶ ⟵ ⟷ ⟹ ⟸ ⟺ ⟻ ⟼ ⟽ ⟾ ⤀ ⤁ ⤂ ⤃ ⤄ ⤅ ⤆ ⤇ ⤈ ⤉ ⤊ ⤋ ⤌ ⤍ ⤎ ⤏ ⤐ ⤑ ⤒ ⤓"
        )
        val collections = linkedMapOf(
            "Emojis" to emojiCategories,
            "Símbolos" to symbolCategories,
            "Elementos" to elementCategories,
            "Vetores" to vectorCategories
        )
        val collectionNames = listOf("★ Mais usados", "Emojis", "Símbolos", "Elementos", "Vetores", "★ Favoritos")
        val activeMap = collections[characterCollection]
        val activeCategory = activeMap?.get(selectedCharacterCategory).orEmpty()
        val chars = when (characterCollection) {
            "★ Mais usados" -> characterUsage.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }
            "★ Favoritos" -> favoriteCharacters.toList()
            else -> activeCategory.split(Regex("\\s+")).filter { it.isNotBlank() }
        }

        fun compactLibraryTab(label: String, selected: Boolean, onClick: () -> Unit): Button =
            Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 9f
                maxLines = 1
                minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0
                setPadding(dp(4), dp(2), dp(4), dp(2))
                setTextColor(panelTextColor)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(if (selected) panelPalette.third else panelPalette.second))
                    cornerRadius = dp(5).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)).apply {
                    setMargins(dp(1), 0, dp(1), 0)
                }
                setOnClickListener { onClick() }
            }

        val collectionScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor(panelPalette.first))
        }
        val collectionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(3), dp(4), dp(3), dp(4))
        }
        collectionRow.addView(compactLibraryTab("ABC", false) {
            emojiPanelActive = false
            tabsScroll.visibility = View.VISIBLE
            toolsScroll.visibility = View.VISIBLE
            keysContainer.layoutParams = (keysContainer.layoutParams as? LinearLayout.LayoutParams
                ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)).apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                weight = 0f
            }
            keyLayer = 0
            renderKeyboardKeys()
        })
        collectionNames.forEach { name ->
            val tabLabel = when (name) {
                "★ Mais usados" -> "★ Usados"
                "★ Favoritos" -> "★ Favoritos"
                "Emojis" -> "😀 Emojis"
                "Símbolos" -> "▦ Símbolos"
                "Elementos" -> "◆ Elementos"
                "Vetores" -> "➤ Vetores"
                else -> name
            }
            collectionRow.addView(compactLibraryTab(tabLabel, name == characterCollection) {
                characterCollection = name
                if (collections.containsKey(name)) selectedCharacterCategory = collections[name]!!.keys.first()
                renderKeyboardKeys()
            })
        }
        collectionScroll.addView(collectionRow)
        keysContainer.addView(collectionScroll)

        if (activeMap != null) {
            val categoryScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val categoryRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(3), dp(3), dp(3), dp(3))
            }
            activeMap.keys.forEach { category ->
                categoryRow.addView(makeBarBtn(category, if (category == selectedCharacterCategory) panelPalette.third else panelPalette.second, panelTextColor) {
                    selectedCharacterCategory = category
                    renderKeyboardKeys()
                })
            }
            categoryScroll.addView(categoryRow)
            keysContainer.addView(categoryScroll)
        }

        val scroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = true }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(2), dp(5), dp(2), dp(5)) }
        if (chars.isEmpty()) {
            grid.addView(TextView(this).apply {
                text = if (characterCollection == "★ Favoritos") "Toque e segure um caractere para adicioná-lo aos favoritos." else "Os caracteres mais usados aparecerão aqui conforme você digitar."
                setTextColor(panelMutedTextColor); textSize = 13f; gravity = Gravity.CENTER; setPadding(dp(12), dp(20), dp(12), dp(20))
            })
        }
        chars.chunked(8).forEach { group ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEach { symbol ->
                val button = Button(this).apply {
                    text = symbol; textSize = 24f; isAllCaps = false
                    minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0
                    setPadding(0, 0, 0, 0); setTextColor(panelTextColor)
                    background = GradientDrawable().apply { setColor(Color.parseColor(panelPalette.second)); cornerRadius = dp(6).toFloat() }
                    layoutParams = LinearLayout.LayoutParams(0, dp(43), 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
                    setOnClickListener {
                        commitText(symbol)
                        recentCharacters.remove(symbol)
                        recentCharacters.add(0, symbol)
                        while (recentCharacters.size > 80) recentCharacters.removeAt(recentCharacters.lastIndex)
                        characterUsage[symbol] = (characterUsage[symbol] ?: 0) + 1
                        getSharedPreferences("teclado_uso", Context.MODE_PRIVATE).edit()
                            .putStringSet("contagem", characterUsage.map { (char, count) -> "$char|$count" }.toSet()).apply()
                    }
                    setOnLongClickListener {
                        if (favoriteCharacters.contains(symbol)) favoriteCharacters.remove(symbol) else favoriteCharacters.add(symbol)
                        android.widget.Toast.makeText(this@SuperKeyboardService, if (favoriteCharacters.contains(symbol)) "Adicionado aos favoritos" else "Removido dos favoritos", android.widget.Toast.LENGTH_SHORT).show()
                        true
                    }
                }
                line.addView(button)
            }
            repeat(8 - group.size) { line.addView(View(this), LinearLayout.LayoutParams(0, dp(43), 1f)) }
            grid.addView(line)
        }
        scroll.addView(grid)
        keysContainer.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun playKeyFeedback(view: View) {
        if (keyVibrationEnabled) {
            // LONG_PRESS gera um retorno tátil mais perceptível que KEYBOARD_TAP.
            view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        }
        if (keySoundEnabled) playKeyboardSound()
    }

    // Sons curtos sintetizados localmente. Usa o canal de mídia para não depender
    // do volume de sons do sistema/toques, que pode estar desativado no aparelho.
    private fun playKeyboardSound() {
        if (keySoundVolume <= 0) return
        val styleIndex = keySoundStyles.indexOf(keySoundStyle).coerceAtLeast(0)
        val sampleRate = 44100
        val duration = if (styleIndex == 4) 0.075 else 0.050
        val count = (sampleRate * duration).toInt()
        val samples = ShortArray(count)
        val frequencies = doubleArrayOf(1150.0, 760.0, 260.0, 520.0, 980.0, 1650.0, 430.0, 620.0, 700.0, 1900.0, 340.0, 880.0, 1250.0, 1450.0, 980.0, 500.0, 1050.0, 390.0, 1350.0, 820.0)
        val frequency = frequencies[styleIndex]
        val random = java.util.Random()
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            val progress = i.toDouble() / count
            val envelope = kotlin.math.sin(Math.PI * progress).coerceAtLeast(0.0).pow(1.35)
            val wave = when (styleIndex) {
                1, 5, 16 -> if (kotlin.math.sin(2.0 * Math.PI * frequency * t) >= 0) 1.0 else -1.0
                3, 12, 13, 14, 18 -> kotlin.math.sin(2.0 * Math.PI * frequency * t) * 0.65 + kotlin.math.sin(2.0 * Math.PI * frequency * 2.4 * t) * 0.25
                9, 11 -> (random.nextDouble() * 2.0 - 1.0) * 0.45 + kotlin.math.sin(2.0 * Math.PI * frequency * t) * 0.55
                10, 17 -> kotlin.math.sin(2.0 * Math.PI * frequency * t) * 0.55 + kotlin.math.sin(2.0 * Math.PI * frequency * 0.48 * t) * 0.35
                else -> kotlin.math.sin(2.0 * Math.PI * frequency * t)
            }
            val amplitude = (if (styleIndex == 15) 0.16 else 0.72) * (keySoundVolume / 100.0)
            samples[i] = (wave * envelope * amplitude * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
        }
        try {
            val track = android.media.AudioTrack(
                AudioManager.STREAM_MUSIC, sampleRate,
                android.media.AudioFormat.CHANNEL_OUT_MONO,
                android.media.AudioFormat.ENCODING_PCM_16BIT,
                samples.size * 2,
                android.media.AudioTrack.MODE_STATIC
            )
            val written = track.write(samples, 0, samples.size)
            if (written > 0 && track.state == android.media.AudioTrack.STATE_INITIALIZED) {
                track.setVolume(1.0f)
                track.play()
                repeatHandler.postDelayed({
                    try {
                        if (track.playState == android.media.AudioTrack.PLAYSTATE_PLAYING) track.stop()
                    } catch (_: Exception) { }
                    try { track.release() } catch (_: Exception) { }
                }, (duration * 1000).toLong() + 100L)
            } else {
                track.release()
            }
        } catch (_: Exception) {
            // Falha de áudio não pode derrubar o teclado.
        }
    }

    private fun showSoundVolumeDialog() {
        // O controle fica dentro da própria janela do teclado. Evita abrir AlertDialog
        // a partir do InputMethodService, o que pode causar BadTokenException em alguns aparelhos.
        openDropdownTitle = "Volume dos sons"
        dropdownTitle.text = "Volume dos sons"
        dropdownGrid.removeAllViews()

        val initialVolume = keySoundVolume
        val label = TextView(this).apply {
            text = "Volume: ${initialVolume}%"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(dp(8), dp(6), dp(8), dp(2))
        }
        val bar = SeekBar(this).apply {
            max = 100
            progress = initialVolume
            contentDescription = "Volume dos sons do teclado"
        }
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                label.text = "Volume: ${progress}%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        dropdownGrid.addView(label)
        dropdownGrid.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(6), 0, dp(6), dp(4)) })

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(4), 0, 0)
        }
        actions.addView(makeBarBtn("Cancelar", "#3F3F46") {
            keySoundVolume = initialVolume
            showKeyboardSettings()
        })
        actions.addView(makeBarBtn("Salvar", "#1D4ED8") {
            keySoundVolume = bar.progress.coerceIn(0, 100)
            saveKeyboardSetting("key_sound_volume", keySoundVolume)
            if (keySoundEnabled) playKeyboardSound()
            showKeyboardSettings()
        })
        dropdownGrid.addView(actions)
        dropdownPanel.visibility = View.VISIBLE
        renderToolsRow()
    }

    private fun onKeyTap(key: String) {
        when (key) {
            "⇧", "⇪" -> {
                shiftState = (shiftState + 1) % 3
                renderKeyboardKeys()
            }
            "?123" -> { keyLayer = 1; renderKeyboardKeys() }
            "ABC" -> { keyLayer = 0; renderKeyboardKeys() }
            "áé" -> { keyLayer = if (keyLayer == 2) 0 else 2; renderKeyboardKeys() }
            "=\\<" -> { keyLayer = 2; renderKeyboardKeys() }
            "🌐" -> {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
            "😀" -> {
                emojiPanelActive = true
                selectedEmojiCategory = "Rostos e emoções"
                characterCollection = "★ Mais usados"
                selectedCharacterCategory = "Rostos e emoções"
                renderKeyboardKeys()
            }
            "ESPAÇO" -> commitText(" ")
            "↵" -> handleEnterKey()
            else -> {
                commitTypedText(key)
                if (keyLayer == 0 && shiftState == 1) {
                    shiftState = 0
                    renderKeyboardKeys()
                }
            }
        }
    }

    private fun handleEnterKey() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val multiLine = info != null && (info.inputType and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (!multiLine && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    private fun setupBackspaceRepeat(btn: Button) {
        val deleteOne = {
            val ic = currentInputConnection
            if (ic != null) {
                val sel = ic.getSelectedText(0)
                if (!sel.isNullOrEmpty()) ic.commitText("", 1)
                else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
        }
        val repeater = object : Runnable {
            override fun run() {
                deleteOne()
                repeatHandler.postDelayed(this, 55)
            }
        }
        btn.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    playKeyFeedback(v)
                    deleteOne()
                    repeatHandler.postDelayed(repeater, 250)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    repeatHandler.removeCallbacks(repeater)
                    true
                }
                else -> false
            }
        }
    }

    // ==================== ABAS E FERRAMENTAS DA BARRA ====================
    private fun getTabs(): List<FuncTab> = listOf(
        FuncTab("texto", "Texto",
            listOf(
                "N" to { transformSel { toUnicodeBold(it) } },
                "I" to { transformSel { toUnicodeItalic(it) } },
                "S" to { transformSel { addCombining(it, '\u0332') } },
                "abc" to { transformSel { addCombining(it, '\u0336') } }
            ),
            listOf(
                ToolGroup("Transferência ▾", listOf(
                    "📋 Copiar" to { currentInputConnection?.performContextMenuAction(android.R.id.copy) },
                    "✂ Recortar" to { currentInputConnection?.performContextMenuAction(android.R.id.cut) },
                    "📥 Colar" to { currentInputConnection?.performContextMenuAction(android.R.id.paste) },
                    "☑ Selecionar Tudo" to { currentInputConnection?.performContextMenuAction(android.R.id.selectAll) }
                )),
                ToolGroup("Fontes/Estilo ▾", listOf(
                    "🔤 Biblioteca de fontes" to { showFontLibrary() },
                    "Limpar estilo" to { transformSel { stripUnicodeStyles(it) } }
                )),
                ToolGroup("Texto+ ▾", listOf(
                    "ˣ² Sobrescrito" to { transformSel { toSuperscript(it) } },
                    "ₓ₂ Subscrito" to { transformSel { toSubscript(it) } },
                    "MAIÚSCULAS" to { transformSel { it.uppercase() } },
                    "minúsculas" to { transformSel { it.lowercase() } },
                    "Primeira Maiúscula" to { transformSel { it.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } } } },
                    "iNVERTER" to { transformSel { it.map { c -> if (c.isUpperCase()) c.lowercaseChar() else c.uppercaseChar() }.joinToString("") } },
                    "==Destaque==" to { transformSel { "==$it==" } }
                )),
                ToolGroup("Títulos & Código ▾", listOf(
                    "H1 (# )" to { commitText("# ") },
                    "H2 (## )" to { commitText("## ") },
                    "H3 (### )" to { commitText("### ") },
                    "Citação (> )" to { commitText("> ") },
                    "`Código Inline`" to { transformSel { "`$it`" } },
                    "```Bloco Código" to { commitText("```javascript\n// código\n```\n") }
                )),
                ToolGroup("Listas & Tarefas ▾", listOf(
                    "• Marcador" to { commitText("• ") },
                    "1. Numerada" to { commitText("1. ") },
                    "[ ] Pendente" to { commitText("- [ ] ") },
                    "[x] Feita" to { commitText("- [x] ") },
                    "[/] Em andamento" to { commitText("- [/] ") },
                    "[-] Cancelada" to { commitText("- [-] ") },
                    "[>] Adiada" to { commitText("- [>] ") },
                    "[!] Importante" to { commitText("- [!] ") },
                    "[?] Dúvida" to { commitText("- [?] ") }
                )),
                ToolGroup("Assistente ▾", listOf(
                    "• Virar Lista" to { transformSel { it.split("\n").joinToString("\n") { l -> "• ${l.trim()}" } } },
                    "👔 Saudação Formal" to { commitText("Prezado(a), conforme alinhado:\n") }
                ))
            )
        ),
        FuncTab("blocos", "Blocos", emptyList(), listOf(
            ToolGroup("Estruturas ▾", listOf(
                "— Divisor" to { commitText("\n────────────────────────\n") },
                "▶ Seção / Toggle" to { commitText("<details>\n<summary>Título</summary>\nConteúdo...\n</details>\n") },
                "◫ 2 Colunas" to { commitText("[Coluna 1]  |  [Coluna 2]\n") }
            )),
            ToolGroup("Callouts (13) ▾", listOf(
                "note","abstract","info","todo","tip","success","question","warning","failure","danger","bug","example","quote"
            ).map { t -> "[!$t]" to { commitText("> [!$t]+ ${t.uppercase()}\n> Conteúdo...\n") } }),
            ToolGroup("Databases ▾", listOf(
                "🗂 Kanban" to { commitText("🔴 A Fazer:\n- [ ] Tarefa 1\n\n🟡 Fazendo:\n- [/] Tarefa 2\n\n🟢 Feito:\n- [x] Tarefa 3\n") },
                "📅 Calendário" to { commitText("📅 Dom | Seg | Ter | Qua | Qui | Sex | Sáb\n") },
                "⏳ Timeline" to { commitText("⏳ [████ Fase 1 ████] → [████ Fase 2 ████]\n") }
            ))
        )),
        FuncTab("inserir", "Inserir", emptyList(), listOf(
            ToolGroup("Tabelas ▾", listOf(
                "Tabela 2×2" to { commitText("| Col 1 | Col 2 |\n| :--- | :--- |\n| Dado | Dado |\n") },
                "Tabela 3×3" to { commitText("| Col 1 | Col 2 | Col 3 |\n| :--- | :---: | ---: |\n| A | B | C |\n| D | E | F |\n") }
            )),
            ToolGroup("Data & Página ▾", listOf(
                "📅 Data Hoje" to { commitText(SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) + " ") },
                "🕒 Data e Hora" to { commitText(SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date()) + " ") },
                "✂ Quebra de Página" to { commitText("\n═══════ Quebra de Página ═══════\n") }
            )),
            ToolGroup("Eq & Símbolos ▾", listOf(
                "LaTeX $$ $$" to { commitText("$$\nE = mc^2\n$$\n") },
                "Bhaskara" to { commitText("x = (-b ± √(b² - 4ac)) / 2a ") },
                "Integral ∫" to { commitText("∫ f(x) dx = F(b) - F(a) ") }
            ) + listOf("Ω","©","®","™","€","±","≠","≤","≥","≈","∞","→","←","★","✓","✖").map { s ->
                s to { commitText(s) }
            }),
            ToolGroup("Diagramas ▾", listOf(
                "📊 Mermaid Fluxo" to { commitText("```mermaid\ngraph TD;\n  Inicio-->Fim;\n```\n") },
                "📊 Mermaid Seq" to { commitText("```mermaid\nsequenceDiagram\n  A->>B: Olá\n```\n") },
                "🔎 Dataview LIST" to { commitText("```dataview\nLIST FROM #projeto\n```\n") }
            ))
        )),
        FuncTab("conexoes", "Conexões", emptyList(), listOf(
            ToolGroup("Links & Tags ▾", listOf(
                "[[Nota]]" to { commitText("[[Nova Nota]] ") },
                "[[Nota#Seção]]" to { commitText("[[Nota#Seção]] ") },
                "![[Embed]]" to { commitText("![[Nota]] ") },
                "#Tag" to { commitText("#projeto ") },
                "^ID Bloco" to { commitText(" ^" + UUID.randomUUID().toString().take(6)) },
                "@Hoje" to { commitText("@" + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) + " ") }
            )),
            ToolGroup("YAML & Templates ▾", listOf(
                "--- YAML" to { commitText("---\ntitle: Nota\ndate: ${SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())}\ntags: [nota]\n---\n") },
                "📅 Nota Diária" to { commitText("# Nota Diária — ${SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())}\n- [ ] Prioridade 1\n") },
                "🪪 Zettel ID" to { commitText("[[${SimpleDateFormat("yyyyMMddHHmm", Locale.getDefault()).format(Date())} Nota]] ") },
                "🤝 Ata Reunião" to { commitText("## Ata de Reunião\n**Participantes:** \n**Decisões:**\n- \n") },
                "%% Oculto %%" to { commitText("%% comentário %% ") }
            ))
        )),
        FuncTab("referencias", "Referências", emptyList(), listOf(
            ToolGroup("Citações & Mala ▾", listOf(
                "📚 ABNT" to { commitText("(AUTOR, 2026, p. 12) ") },
                "📚 APA" to { commitText("(Author, 2026) ") },
                "[^1] Rodapé" to { commitText("[^1]") },
                "+ {{Nome}}" to { commitText("{{Nome}} ") },
                "+ {{Sobrenome}}" to { commitText("{{Sobrenome}} ") },
                "+ {{Email}}" to { commitText("{{Email}} ") },
                "+ {{Empresa}}" to { commitText("{{Empresa}} ") }
            ))
        )),
        FuncTab("revisao", "Revisão", emptyList(), listOf(
            ToolGroup("Voz & Contagem ▾", listOf(
                "🔊 Ler Texto" to { speakActiveText() },
                "⏹ Parar Voz" to { tts?.stop() },
                "💬 Comentário" to { commitText("[💬 Comentário: ] ") },
                "📊 Contar Palavras" to {
                    val txt = getFullFieldText()
                    val w = if (txt.isBlank()) 0 else txt.trim().split(Regex("\\s+")).size
                    Toast.makeText(this, "$w palavras · ${txt.length} caracteres", Toast.LENGTH_SHORT).show()
                }
            ))
        ))
    )

    private fun saveKeyboardSetting(key: String, value: String) {
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putString(key, value).apply()
    }

    private fun saveKeyboardSetting(key: String, value: Boolean) {
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putBoolean(key, value).apply()
    }

    private fun saveKeyboardSetting(key: String, value: Int) {
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putInt(key, value).apply()
    }

    private fun showKeyboardSettings() {
        val options = mutableListOf<Pair<String, () -> Unit>>()
        listOf("QWERTY", "AZERTY", "QWERTZ", "DVORAK").forEach { option ->
            options.add("Layout: $option" to {
                keyboardLayout = option
                saveKeyboardSetting("layout", option)
                renderKeyboardKeys()
            })
        }
        listOf("Português", "Espanhol", "Inglês").forEach { option ->
            options.add("Idioma: $option" to {
                keyboardLanguage = option
                saveKeyboardSetting("language", option)
                renderKeyboardKeys()
            })
        }
        listOf("Google", "Escuro", "Claro", "Azul", "Roxo").forEach { option ->
            options.add("Tema: $option" to {
                keyboardTheme = option
                saveKeyboardSetting("theme", option)
                renderKeyboardKeys()
            })
        }
        options.add("🎨 Paleta universal de cores" to {
            openUniversalColorPalette()
        })
        listOf(85, 100, 115, 130, 150, 180, 200).forEach { scale ->
            options.add(("Tamanho das letras: ${scale}%" + if (keyFontScale == scale) " ✓" else "") to {
                keyFontScale = scale
                getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putInt("key_font_scale", scale).apply()
                renderKeyboardKeys()
                showKeyboardSettings()
            })
        }
        listOf(36, 42, 46, 50, 60).forEach { height ->
            options.add("Altura: ${height}dp" to {
                keyHeight = height
                getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putInt("key_height", height).apply()
                renderKeyboardKeys()
            })
        }
        options.add("Tecla áé: ${if (showAccentKey) "Visível" else "Oculta"}" to {
            showAccentKey = !showAccentKey
            saveKeyboardSetting("show_accent_key", showAccentKey)
            renderKeyboardKeys()
            showKeyboardSettings()
        })
        options.add("Tecla 🌐: ${if (showLanguageKey) "Visível" else "Oculta"}" to {
            showLanguageKey = !showLanguageKey
            saveKeyboardSetting("show_language_key", showLanguageKey)
            renderKeyboardKeys()
            showKeyboardSettings()
        })
        options.add("Vibração: ${if (keyVibrationEnabled) "Ligada" else "Desligada"}" to {
            keyVibrationEnabled = !keyVibrationEnabled
            saveKeyboardSetting("key_vibration", keyVibrationEnabled)
            showKeyboardSettings()
        })
        options.add("Som: ${if (keySoundEnabled) "Ligado" else "Desligado"}" to {
            keySoundEnabled = !keySoundEnabled
            saveKeyboardSetting("key_sound", keySoundEnabled)
            if (keySoundEnabled) playKeyboardSound()
            showKeyboardSettings()
        })
        options.add("🔊 Volume: ${keySoundVolume}%" to { showSoundVolumeDialog() })
        options.add("▶ Testar som" to {
            if (!keySoundEnabled) {
                keySoundEnabled = true
                saveKeyboardSetting("key_sound", true)
            }
            playKeyboardSound()
            showKeyboardSettings()
        })
        keySoundStyles.forEach { style ->
            options.add("${if (keySoundStyle == style) "✓ " else "▶ "}$style" to {
                keySoundStyle = style
                saveKeyboardSetting("key_sound_style", style)
                playKeyboardSound()
                showKeyboardSettings()
            })
        }
        openDropdown(ToolGroup("Personalizar teclado", options))
    }

    private fun openUniversalColorPalette() {
        val targets = listOf("Todas as teclas", "Comuns", "Especiais", "Fundo do teclado", "Texto das teclas") +
            listOf("A","B","C","D","E","F","G","H","I","J","K","L","M","N","O","P","Q","R","S","T","U","V","W","X","Y","Z",
                "0","1","2","3","4","5","6","7","8","9","?123","⇧","⇪","⌫","↵","😀",",",".","ESPAÇO")
                .map { "Tecla: $it" }
        val families = listOf(
            "Básicas", "Pastel", "Neon", "Terrosas", "Metalizadas", "Frios", "Quentes", "Cinzas"
        )
        var selectedTarget = "Todas as teclas"
        var selectedColor = "#2563EB"
        var selectedEnd = paletteGradientEnd
        var selectedFamily = "Básicas"

        dropdownTitle.text = "🎨 Paleta universal"
        dropdownGrid.removeAllViews()
        dropdownGrid.orientation = LinearLayout.VERTICAL

        val intro = TextView(this).apply {
            text = "Escolha onde aplicar, selecione uma cor ou informe um código HEX. As alterações são salvas no aparelho."
            setTextColor(Color.LTGRAY); textSize = 11f
            setPadding(dp(6), dp(4), dp(6), dp(8))
        }
        dropdownGrid.addView(intro)

        fun addLabel(value: String) {
            dropdownGrid.addView(TextView(this).apply {
                text = value; setTextColor(Color.WHITE); textSize = 12f
                setTypeface(null, Typeface.BOLD); setPadding(dp(6), dp(8), dp(6), dp(4))
            })
        }

        addLabel("Aplicar em")
        val targetSpinner = Spinner(this)
        targetSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, targets)
        dropdownGrid.addView(targetSpinner)

        addLabel("Família de cores")
        val familySpinner = Spinner(this)
        familySpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, families)
        dropdownGrid.addView(familySpinner)

        val swatchScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val swatches = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }
        swatchScroll.addView(swatches)
        dropdownGrid.addView(swatchScroll)

        val colorPreview = TextView(this).apply {
            text = "Prévia da cor selecionada"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE); textSize = 13f
            setPadding(dp(8), dp(12), dp(8), dp(12))
        }
        dropdownGrid.addView(colorPreview)

        addLabel("Cor principal · HEX")
        val hexInput = EditText(this).apply {
            setSingleLine(true); setText("#2563EB"); textSize = 14f
            setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#27272A")); cornerRadius = dp(7).toFloat()
                setStroke(dp(1), Color.parseColor("#52525B"))
            }
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }
        dropdownGrid.addView(hexInput)

        addLabel("Segunda cor do gradiente · HEX")
        val endInput = EditText(this).apply {
            setSingleLine(true); setText(paletteGradientEnd); textSize = 14f
            setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#27272A")); cornerRadius = dp(7).toFloat()
                setStroke(dp(1), Color.parseColor("#52525B"))
            }
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }
        dropdownGrid.addView(endInput)

        val gradientCheck = CheckBox(this).apply {
            text = "Ativar gradiente nas teclas"
            setTextColor(Color.WHITE); isChecked = paletteGradientEnabled
        }
        dropdownGrid.addView(gradientCheck)

        fun updatePreview() {
            selectedColor = hexInput.text.toString().trim()
            selectedEnd = endInput.text.toString().trim()
            val valid = selectedColor.matches(Regex("^#[0-9A-Fa-f]{6}$"))
            colorPreview.text = if (valid) "Prévia  $selectedColor" else "HEX inválido — use #RRGGBB"
            colorPreview.background = GradientDrawable().apply {
                setColor(if (valid) Color.parseColor(selectedColor) else Color.DKGRAY)
                cornerRadius = dp(8).toFloat()
            }
        }

        fun renderSwatches(family: String) {
            swatches.removeAllViews()
            val base = when (family) {
                "Pastel" -> listOf("#F8BBD0","#E1BEE7","#D1C4E9","#C5CAE9","#BBDEFB","#B2EBF2","#B2DFDB","#C8E6C9","#DCEDC8","#FFF9C4","#FFE0B2","#FFCCBC")
                "Neon" -> listOf("#FF1744","#F50057","#D500F9","#651FFF","#3D5AFE","#2979FF","#00B0FF","#00E5FF","#1DE9B6","#00E676","#C6FF00","#FFEA00")
                "Terrosas" -> listOf("#4E342E","#6D4C41","#8D6E63","#A1887F","#BCAAA4","#D7CCC8","#795548","#A0522D","#CD853F","#D2B48C","#C19A6B","#F5DEB3")
                "Metalizadas" -> listOf("#757575","#9E9E9E","#BDBDBD","#E0E0E0","#CFB53B","#D4AF37","#C0C0C0","#A7A7AD","#B87333","#CD7F32","#E5E4E2","#F2F0E6")
                "Frios" -> listOf("#0D47A1","#1565C0","#1976D2","#0288D1","#0097A7","#00838F","#00695C","#2E7D32","#3949AB","#5E35B1","#4527A0","#283593")
                "Quentes" -> listOf("#B71C1C","#D32F2F","#F44336","#E64A19","#F4511E","#EF6C00","#FB8C00","#F9A825","#FDD835","#AD1457","#880E4F","#6D1B1B")
                "Cinzas" -> listOf("#000000","#212121","#424242","#616161","#757575","#9E9E9E","#BDBDBD","#D6D6D6","#EEEEEE","#FFFFFF")
                else -> listOf("#F44336","#E91E63","#9C27B0","#673AB7","#3F51B5","#2196F3","#03A9F4","#00BCD4","#009688","#4CAF50","#8BC34A","#CDDC39","#FFEB3B","#FFC107","#FF9800","#FF5722","#795548","#607D8B","#000000","#FFFFFF")
            }
            base.forEach { hex ->
                val chip = View(this).apply {
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(hex)); cornerRadius = dp(8).toFloat()
                        setStroke(dp(1), Color.parseColor("#777777"))
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply {
                        setMargins(dp(3), dp(2), dp(3), dp(2))
                    }
                    setOnClickListener {
                        hexInput.setText(hex)
                        updatePreview()
                    }
                }
                swatches.addView(chip)
            }
        }
        targetSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedTarget = targets[position]
            }
        }
        familySpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedFamily = families[position]
                renderSwatches(selectedFamily)
            }
        }
        hexInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updatePreview() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        renderSwatches(selectedFamily)
        updatePreview()

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END
            setPadding(0, dp(8), 0, dp(4))
        }
        actions.addView(makeBarBtn("Restaurar", "#52525B") {
            when (selectedTarget) {
                "Fundo do teclado" -> customKeyboardBackground = ""
                "Texto das teclas" -> customKeyboardTextColor = ""
                "Todas as teclas" -> customKeyColors.clear()
                "Comuns", "Especiais" -> customKeyColors.remove(selectedTarget)
                else -> if (selectedTarget.startsWith("Tecla: ")) customKeyColors.remove(selectedTarget.removePrefix("Tecla: "))
            }
            persistPaletteSettings()
            renderKeyboardKeys()
            openUniversalColorPalette()
        })
        actions.addView(makeBarBtn("Aplicar e salvar", "#1D4ED8") {
            val color = hexInput.text.toString().trim()
            val end = endInput.text.toString().trim()
            if (!color.matches(Regex("^#[0-9A-Fa-f]{6}$")) ||
                (gradientCheck.isChecked && !end.matches(Regex("^#[0-9A-Fa-f]{6}$")))) {
                Toast.makeText(this@SuperKeyboardService, "Confira os códigos HEX.", Toast.LENGTH_SHORT).show()
                return@makeBarBtn
            }
            when (selectedTarget) {
                "Fundo do teclado" -> customKeyboardBackground = color
                "Texto das teclas" -> customKeyboardTextColor = color
                "Todas as teclas" -> {
                    customKeyColors["Comuns"] = color
                    customKeyColors["Especiais"] = color
                }
                "Comuns", "Especiais" -> customKeyColors[selectedTarget] = color
                else -> if (selectedTarget.startsWith("Tecla: ")) {
                    customKeyColors[selectedTarget.removePrefix("Tecla: ")] = color
                }
            }
            paletteGradientEnabled = gradientCheck.isChecked
            paletteGradientEnd = end
            persistPaletteSettings()
            renderKeyboardKeys()
            Toast.makeText(this@SuperKeyboardService, "Paleta salva!", Toast.LENGTH_SHORT).show()
            openUniversalColorPalette()
        })
        dropdownGrid.addView(actions)
        dropdownPanel.visibility = View.VISIBLE
        renderToolsRow()
    }

    private fun persistPaletteSettings() {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
        prefs.putString("custom_keyboard_background", customKeyboardBackground)
        prefs.putString("custom_keyboard_text", customKeyboardTextColor)
        prefs.putBoolean("palette_gradient_enabled", paletteGradientEnabled)
        prefs.putString("palette_gradient_end", paletteGradientEnd)
        prefs.putStringSet("custom_key_colors", customKeyColors.map { (key, value) -> "$key|$value" }.toSet())
        prefs.apply()
    }

    private fun renderTabs() {
        tabsBar.removeAllViews()
        tabsBar.addView(makeBarBtn(if (viewModeSelects) "📦" else "🔘", "#2563EB") {
            viewModeSelects = !viewModeSelects
            closeDropdown()
            renderTabs()
            renderToolsRow()
        })

        getTabs().forEach { tab ->
            val active = tab.id == activeTabId
            tabsBar.addView(makeBarBtn(tab.name, if (active) "#2563EB" else "#18181B") {
                activeTabId = tab.id
                closeDropdown()
                renderTabs()
                renderToolsRow()
            })
        }

        tabsBar.addView(makeBarBtn("⚙ Teclado", "#374151") { showKeyboardSettings() })
        tabsBar.addView(makeBarBtn("⌨⌄", "#991B1B") { requestHideSelf(0) })
    }

    private fun renderToolsRow() {
        toolsRow.removeAllViews()
        val tab = getTabs().find { it.id == activeTabId } ?: return
        tab.quickBtns.forEach { (lbl, fn) -> toolsRow.addView(makeBarBtn(lbl, "#27272A", fn)) }

        if (viewModeSelects) {
            tab.groups.forEach { grp ->
                val isOpen = grp.title == openDropdownTitle && dropdownPanel.visibility == View.VISIBLE
                toolsRow.addView(makeBarBtn(grp.title, if (isOpen) "#2563EB" else "#27272A") {
                    if (isOpen) closeDropdown() else openDropdown(grp)
                })
            }
        } else {
            tab.groups.forEach { grp ->
                grp.items.forEach { (lbl, fn) -> toolsRow.addView(makeBarBtn(lbl, "#27272A", fn)) }
            }
        }
    }

    private fun openDropdown(grp: ToolGroup) {
        openDropdownTitle = grp.title
        dropdownTitle.text = grp.title.replace(" ▾", "")
        dropdownGrid.removeAllViews()

        var row: LinearLayout? = null
        grp.items.forEachIndexed { idx, (lbl, fn) ->
            if (idx % 3 == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(4)) }
                dropdownGrid.addView(row)
            }
            val b = makeBarBtn(lbl, "#27272A") {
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
    }

    private fun closeDropdown() {
        openDropdownTitle = ""
        dropdownPanel.visibility = View.GONE
        renderToolsRow()
    }

    // ==================== CONVERSORES UNICODE ====================

    private fun buildFontStyles(): List<FontStyle> = listOf(
        FontStyle("Negrito", "Negrito", ::toUnicodeBold),
        FontStyle("Negrito sem serifa", "Negrito", { mapUnicode(it, 0x1D5D4, 0x1D5EE, 0x1D7EC) }),
        FontStyle("Negrito fraktur", "Negrito", { mapUnicode(it, 0x1D56C, 0x1D586, null) }),
        FontStyle("Itálico", "Itálico", ::toUnicodeItalic),
        FontStyle("Itálico sem serifa", "Itálico", { mapUnicode(it, 0x1D608, 0x1D622, null) }),
        FontStyle("Negrito itálico", "Itálico", ::toUnicodeBoldItalic),
        FontStyle("Negrito itálico sem serifa", "Itálico", { mapUnicode(it, 0x1D63C, 0x1D656, null) }),
        FontStyle("Cursiva", "Manuscritas", ::toUnicodeScript),
        FontStyle("Fraktur", "Decorativas", { mapUnicode(it, 0x1D504, 0x1D51E, null, mapOf('C' to 0x212D, 'H' to 0x210C, 'I' to 0x2111, 'R' to 0x211C, 'Z' to 0x2128)) }),
        FontStyle("Duplo traço", "Decorativas", { mapUnicode(it, 0x1D538, 0x1D552, 0x1D7D8, mapOf('C' to 0x2102, 'H' to 0x210D, 'N' to 0x2115, 'P' to 0x2119, 'Q' to 0x211A, 'R' to 0x211D, 'Z' to 0x2124)) }),
        FontStyle("Circundado", "Decorativas", { mapUnicode(it, 0x24B6, 0x24D0, 0x2460) }),
        FontStyle("Monoespaçado", "Monoespaçadas", ::toUnicodeMono),
        FontStyle("Largura completa", "Monoespaçadas", { it.map { c -> if (c == ' ') '　' else if (c in '!'..'~') (c.code + 0xFEE0).toChar() else c }.joinToString("") }),
        FontStyle("Sobrescrito", "Pequenas", ::toSuperscript),
        FontStyle("Subscrito", "Pequenas", ::toSubscript),
        FontStyle("Versalete", "Pequenas", ::smallCaps),
        FontStyle("Sublinhado", "Efeitos", { addCombining(it, '\u0332') }),
        FontStyle("Tachado", "Efeitos", { addCombining(it, '\u0336') }),
        FontStyle("Duplo sublinhado", "Efeitos", { addCombining(it, '\u0333') }),
        FontStyle("Invertido", "Efeitos", { it.reversed() }),
        FontStyle("Limpar formatação", "Efeitos", ::stripUnicodeStyles),
        // Fontes adicionais inspiradas no catálogo do Microsoft Word.
        // Como o teclado envia texto, estas opções usam aproximações Unicode;
        // não instalam nem aplicam arquivos de fontes tipográficas nos outros apps.
        FontStyle("Arial (aproximação)", "Clássicas", { it }),
        FontStyle("Calibri (aproximação)", "Clássicas", ::toUnicodeItalic),
        FontStyle("Aptos (aproximação)", "Clássicas", { mapUnicode(it, 0x1D5A0, 0x1D5BA, null) }),
        FontStyle("Times New Roman (aproximação)", "Clássicas", { mapUnicode(it, 0x1D400, 0x1D41A, 0x1D7CE) }),
        FontStyle("Georgia (aproximação)", "Clássicas", { mapUnicode(it, 0x1D56C, 0x1D586, null) }),
        FontStyle("Cambria (aproximação)", "Clássicas", ::toUnicodeBold),
        FontStyle("Garamond (aproximação)", "Clássicas", ::toUnicodeScript),
        FontStyle("Segoe UI (aproximação)", "Modernas", { mapUnicode(it, 0x1D5A0, 0x1D5BA, null) }),
        FontStyle("Bahnschrift (aproximação)", "Modernas", { mapUnicode(it, 0x1D5D4, 0x1D5EE, 0x1D7EC) }),
        FontStyle("Century Gothic (aproximação)", "Modernas", ::toUnicodeMono),
        FontStyle("Verdana (aproximação)", "Modernas", { mapUnicode(it, 0x1D5A0, 0x1D5BA, null) }),
        FontStyle("Tahoma (aproximação)", "Modernas", ::toUnicodeBold),
        FontStyle("Trebuchet MS (aproximação)", "Modernas", ::toUnicodeItalic),
        FontStyle("Algerian (aproximação)", "Decorativas", { mapUnicode(it, 0x1D56C, 0x1D586, null) }),
        FontStyle("Broadway (aproximação)", "Decorativas", { mapUnicode(it, 0x1D538, 0x1D552, 0x1D7D8) }),
        FontStyle("Bauhaus 93 (aproximação)", "Decorativas", { mapUnicode(it, 0x1D5D4, 0x1D5EE, 0x1D7EC) }),
        FontStyle("Jokerman (aproximação)", "Decorativas", { addCombining(it, '\u0336') }),
        FontStyle("Ravie (aproximação)", "Decorativas", ::toUnicodeBoldItalic),
        FontStyle("Showcard Gothic (aproximação)", "Decorativas", { mapUnicode(it, 0x1D504, 0x1D51E, null) }),
        FontStyle("Brush Script MT (aproximação)", "Manuscritas", ::toUnicodeScript),
        FontStyle("Edwardian Script (aproximação)", "Manuscritas", ::toUnicodeScript),
        FontStyle("Freestyle Script (aproximação)", "Manuscritas", ::toUnicodeScript),
        FontStyle("Monotype Corsiva (aproximação)", "Manuscritas", ::toUnicodeItalic),
        FontStyle("Vivaldi (aproximação)", "Manuscritas", ::toUnicodeScript),
        FontStyle("Consolas (aproximação)", "Monoespaçadas", ::toUnicodeMono),
        FontStyle("Courier New (aproximação)", "Monoespaçadas", ::toUnicodeMono),
        FontStyle("Lucida Console (aproximação)", "Monoespaçadas", ::toUnicodeMono),
        FontStyle("OCR A Extended (aproximação)", "Monoespaçadas", { mapUnicode(it, 0x1D670, 0x1D68A, 0x1D7F6) })
    )

    private fun smallCaps(value: String): String {
        val map = mapOf('a' to 'ᴀ','b' to 'ʙ','c' to 'ᴄ','d' to 'ᴅ','e' to 'ᴇ','f' to 'ғ','g' to 'ɢ','h' to 'ʜ','i' to 'ɪ','j' to 'ᴊ','k' to 'ᴋ','l' to 'ʟ','m' to 'ᴍ','n' to 'ɴ','o' to 'ᴏ','p' to 'ᴘ','q' to 'ǫ','r' to 'ʀ','s' to 's','t' to 'ᴛ','u' to 'ᴜ','v' to 'ᴠ','w' to 'ᴡ','x' to 'x','y' to 'ʏ','z' to 'ᴢ')
        return value.map { map[it.lowercaseChar()] ?: it }.joinToString("")
    }

    private fun showFontLibrary(category: String = "Mais usados") {
        dropdownTitle.text = "Biblioteca de fontes · " + category
        dropdownGrid.removeAllViews()
        val categoryScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val categoryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fontCategories.forEach { item ->
            categoryRow.addView(makeBarBtn(if (item == category) "✓ " + item else item, if (item == category) "#1D4ED8" else "#27272A") {
                showFontLibrary(item)
            })
        }
        categoryScroll.addView(categoryRow)
        dropdownGrid.addView(categoryScroll)

        if (category == "Fontes reais") {
            showOpenFontLibraryContent()
            dropdownPanel.visibility = View.VISIBLE
            renderToolsRow()
            return
        }

        val activeLabel = if (activeFontStyleName.isBlank()) "Digitação: Normal" else "Digitação: $activeFontStyleName"
        dropdownGrid.addView(TextView(this).apply {
            text = activeLabel
            setTextColor(Color.parseColor("#93C5FD"))
            textSize = 12f
            setPadding(dp(8), dp(8), dp(8), dp(4))
        })
        dropdownGrid.addView(makeBarBtn("Usar texto normal", "#7F1D1D") {
            activeFontStyleName = ""
            getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putString("active_font_style", "").apply()
            showFontLibrary(category)
        })

        val filtered = when (category) {
            "Mais usados" -> fontStyles.sortedByDescending { fontStyleUsage[it.name] ?: 0 }.filter { (fontStyleUsage[it.name] ?: 0) > 0 }.ifEmpty { fontStyles.take(8) }
            "Favoritos" -> fontStyles.filter { favoriteFontStyles.contains(it.name) }
            "Fontes do Word" -> fontStyles.filter { it.name.endsWith("(aproximação)") }
            else -> fontStyles.filter { it.category == category }
        }
        if (filtered.isEmpty()) {
            dropdownGrid.addView(TextView(this).apply {
                text = "Nenhuma fonte favorita. Pressione e segure uma fonte para favoritar."
                setTextColor(Color.LTGRAY)
                setPadding(dp(8), dp(10), dp(8), dp(10))
                textSize = 12f
            })
        }
        filtered.forEach { style ->
            val isActive = activeFontStyleName == style.name
            val button = makeBarBtn(
                (if (favoriteFontStyles.contains(style.name)) "★ " else "") +
                    (if (isActive) "✓ " else "") + style.name + "  " + style.transform("Aa Bb 123"),
                if (isActive) "#1D4ED8" else "#27272A"
            ) {
                activeFontStyleName = style.name
                getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                    .putString("active_font_style", activeFontStyleName).apply()
                fontStyleUsage[style.name] = (fontStyleUsage[style.name] ?: 0) + 1
                getSharedPreferences("teclado_fontes", Context.MODE_PRIVATE).edit()
                    .putStringSet("usage", fontStyleUsage.map { it.key + "|" + it.value }.toSet()).apply()
                showFontLibrary(category)
            }
            button.setOnLongClickListener {
                transformSel(style.transform)
                android.widget.Toast.makeText(this@SuperKeyboardService, "Estilo aplicado ao texto selecionado", android.widget.Toast.LENGTH_SHORT).show()
                true
            }
            button.setOnLongClickListener {
                if (favoriteFontStyles.contains(style.name)) favoriteFontStyles.remove(style.name) else favoriteFontStyles.add(style.name)
                getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                    .putStringSet("font_favorites", favoriteFontStyles.toSet()).apply()
                android.widget.Toast.makeText(this@SuperKeyboardService, if (favoriteFontStyles.contains(style.name)) "Fonte adicionada aos favoritos" else "Fonte removida dos favoritos", android.widget.Toast.LENGTH_SHORT).show()
                showFontLibrary(category)
                true
            }
            dropdownGrid.addView(button)
            dropdownGrid.addView(makeBarBtn("Aplicar ao texto selecionado · " + style.name, "#374151") {
                transformSel(style.transform)
                android.widget.Toast.makeText(this@SuperKeyboardService, "Estilo aplicado ao texto selecionado", android.widget.Toast.LENGTH_SHORT).show()
            })
        }
        dropdownPanel.visibility = View.VISIBLE
        renderToolsRow()
    }

    private fun showOpenFontLibraryContent() {
        dropdownGrid.addView(TextView(this).apply {
            text = "Fontes tipográficas reais · arquivos TTF"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(8), dp(8), dp(8), dp(4))
        })
        dropdownGrid.addView(TextView(this).apply {
            text = "Famílias incorporadas ao APK a partir do Google Fonts. Estas são fontes reais para pré-visualização; os estilos Unicode continuam disponíveis para digitação em outros aplicativos."
            setTextColor(Color.LTGRAY)
            textSize = 11f
            setPadding(dp(8), 0, dp(8), dp(8))
        })
        val search = EditText(this).apply {
            hint = "Pesquisar família tipográfica..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            textSize = 13f
            setSingleLine(true)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#18181B"))
                cornerRadius = dp(7).toFloat()
                setStroke(dp(1), Color.parseColor("#3F3F46"))
            }
        }
        dropdownGrid.addView(search)
        val preview = TextView(this).apply {
            text = "ABCÇDEFGHIJKLMN\nabcdefghijklmn\n0123456789 @&!?%#"
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(14), dp(8), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#18181B"))
                cornerRadius = dp(8).toFloat()
            }
        }
        dropdownGrid.addView(preview)
        val selected = TextView(this).apply {
            text = "Selecione uma fonte para visualizar o arquivo tipográfico real"
            setTextColor(Color.LTGRAY)
            textSize = 11f
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }
        dropdownGrid.addView(selected)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        dropdownGrid.addView(results)
        fun render(query: String) {
            results.removeAllViews()
            val matches = openFontFamilies.filter {
                it.name.contains(query, ignoreCase = true) || it.category.contains(query, ignoreCase = true)
            }
            matches.forEach { family ->
                val face = try {
                    Typeface.createFromAsset(assets, family.asset)
                } catch (_: Exception) {
                    null
                }
                val button = makeBarBtn(
                    family.name + "  ·  " + family.category + "   Aa 123",
                    "#27272A"
                ) {
                    if (face != null) {
                        preview.typeface = face
                        selected.text = family.name + " · arquivo TTF real carregado"
                    } else {
                        selected.text = "Arquivo não encontrado: " + family.asset
                    }
                }
                button.typeface = face ?: Typeface.DEFAULT
                button.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                button.layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(4) }
                results.addView(button)
            }
            if (matches.isEmpty()) {
                results.addView(TextView(this).apply {
                    text = "Nenhuma família encontrada."
                    setTextColor(Color.LTGRAY)
                    textSize = 12f
                    setPadding(dp(8), dp(10), dp(8), dp(10))
                })
            }
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                render(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        render("")
    }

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

    private fun makeBarBtn(label: String, bgHex: String, onClick: () -> Unit): Button =
        makeBarBtn(label, bgHex, Color.WHITE, onClick)

    private fun makeBarBtn(label: String, bgHex: String, textColor: Int, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(textColor)
        textSize = 11f
        minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0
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
