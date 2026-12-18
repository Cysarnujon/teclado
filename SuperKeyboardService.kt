package com.meueditor.app

import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.speech.RecognizerIntent
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.RectF
import android.graphics.Matrix
import android.graphics.PointF
import android.content.Intent
import android.content.ClipDescription
import android.net.Uri
import android.media.AudioManager
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.os.VibrationEffect
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.text.TextUtils
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.BackgroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.CursorAnchorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import android.view.textservice.TextServicesManager
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.TextInfo
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.wordkeyboard.ime.WordKeyboardBridge
import com.wordkeyboard.ime.WordRichEditText
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.text.SimpleDateFormat
import java.text.Normalizer
import java.util.*
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.pow

// ==================== SISTEMA VISUAL (tokens fechados, PROFISSIONAL §2) ====================
/** Grade de espaçamento 4dp. Exceções declaradas: hairline 1dp, inset de tecla 2dp. */
internal object VisualSpacing {
    const val S1 = 4
    const val S2 = 8
    const val S3 = 12
    const val S4 = 16
    const val S6 = 24
    const val S8 = 32
}

/** Escala única de raios: tecla/chip 8, painel/cartão/cápsula 12, pill stadium 24. */
internal object VisualRadius {
    const val KEY = 8
    const val CHIP = 8
    const val PANEL = 12
    const val PILL = 24
}

/** Pesos medium/semibold via família do sistema (sem fonte externa). */
internal object VisualType {
    // create(família, peso, itálico) não está exposta no stub do SDK de
    // compilação usado pelo CI — aproximações seguras preservam a hierarquia.
    fun medium(): Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    fun semibold(): Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
}

// ==================== TECLADO NATIVO + BARRA DE FERRAMENTAS INTEGRADA ====================
class SuperKeyboardService : InputMethodService() {

    private val mediaAttachReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val uri = intent?.getStringExtra("media_uri")?.let { Uri.parse(it) } ?: return
            val mime = intent.getStringExtra("media_mime").orEmpty().ifBlank { "application/octet-stream" }
            if (android.os.Build.VERSION.SDK_INT < 25) {
                Toast.makeText(this@SuperKeyboardService, "Este aplicativo precisa aceitar anexos pelo teclado (Android 7.1+).", Toast.LENGTH_LONG).show()
                return
            }
            val connection = currentInputConnection
            if (connection == null) {
                Toast.makeText(this@SuperKeyboardService, "Não há campo de texto ativo para receber o anexo.", Toast.LENGTH_SHORT).show()
                return
            }
            try {
                val description = ClipDescription(intent.getStringExtra("media_name").orEmpty().ifBlank { "Anexo" }, arrayOf(mime))
                val content = InputContentInfo(uri, description, null)
                val accepted = connection.commitContent(content, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, Bundle())
                if (!accepted) Toast.makeText(this@SuperKeyboardService, "O aplicativo aberto não aceita anexos enviados pelo teclado. Tente pelo botão de anexo dele.", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(this@SuperKeyboardService, "Não foi possível inserir este anexo neste aplicativo.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val workshopConfigReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            reloadWorkshopPreferences()
            if (::keysContainer.isInitialized) renderKeyboardKeys()
            if (::toolsRow.isInitialized) renderToolsRow()
            if (::candidateRow.isInitialized) updateSuggestions()
        }
    }

    private lateinit var dropdownPanel: LinearLayout
    private lateinit var dpHead: FrameLayout
    private lateinit var dropdownGrid: LinearLayout
    private lateinit var dropdownTitle: TextView
    private lateinit var ribbonBody: FrameLayout
    private lateinit var ribbonCategoryRail: LinearLayout
    private lateinit var ribbonCategoryScroll: ScrollView
    private lateinit var ribbonCommandsScroll: ScrollView
    private lateinit var ribbonCategorySelector: Button
    private lateinit var ribbonUndoButton: Button
    private lateinit var ribbonRedoButton: Button
    private lateinit var ribbonCloseButton: Button
    private var ribbonHeaderPillApplied = false
    private var expandedRibbonSubpanel: String? = null
    private lateinit var ribbonFontSelector: Button
    private lateinit var ribbonSizeSelector: Button
    private lateinit var ribbonPickerControls: LinearLayout
    private lateinit var ribbonOptionScroll: ScrollView
    private lateinit var ribbonOptionRail: LinearLayout
    private var activeRibbonPicker = ""
    private lateinit var ctxScroll: HorizontalScrollView
    private lateinit var ctxBar: LinearLayout
    private lateinit var tabsBar: LinearLayout
    private lateinit var tabsScroll: HorizontalScrollView
    private lateinit var toolsScroll: HorizontalScrollView
    private lateinit var toolsRow: LinearLayout
    private var toolbarSurfaceDrawable: GradientDrawable? = null
    private lateinit var extraToolbarRows: LinearLayout
    private val toolbarUndoStack = mutableListOf<String>()
    private val toolbarRedoStack = mutableListOf<String>()
    private lateinit var keysContainer: LinearLayout
    private lateinit var candidateRow: LinearLayout
    private lateinit var candidateScroll: HorizontalScrollView
    private val swipeKeyRects = mutableMapOf<String, RectF>()
    private val swipePath = mutableListOf<PointF>()
    private var swipeDeleteTriggered = false
    private var activeFormatButton = ""
    private var richTextHost = false
    private val suggestionHandler = Handler(Looper.getMainLooper())
    private var autoCorrectEnabled = true
    private var doubleSpacePeriodEnabled = true
    private var lastSpaceTapTime = 0L
    private var suggestionsEnabled = true
    private var numberRowEnabled = true
    private var clipboardManager: android.content.ClipboardManager? = null
    private val voiceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val spoken = intent?.getStringExtra("spoken_text").orEmpty()
            if (spoken.isNotBlank()) { commitTypedText(spoken); commitText(" "); updateSuggestions() }
        }
    }
    // Página inicial do app (MainActivity) pede pra abrir o controle de
    // TV: o controle vive neste painel do IME, então ela manda este
    // broadcast (e grava um pedido com horário nas prefs, caso o IME
    // ainda vá abrir) e foca o campo de teste pra mostrar o teclado.
    private val tvOpenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (::dropdownPanel.isInitialized && inputRootView != null) {
                tvPrefs().edit().remove("tv_open_requested_at").apply()
                inputRootView?.post { showTvRemotePanel() }
            }
        }
    }
    private val clipboardListener = android.content.ClipboardManager.OnPrimaryClipChangedListener { captureClipboardText() }

    private var activeTabId = "texto"
    private var activeRibbonCategory = "texto"
    private var openDropdownTitle = ""
    private var settingsPageActive = false
    private var settingsExpandedSection = ""
    // Controle de TV dedicado (Philips/Android TV): cliente e estado da tela própria.
    private var tvClient: TvRemoteClient? = null
    private var tvDiscovery: TvDiscovery? = null
    private var tvStatusText = ""
    private var tvPairingHost = ""
    private var tvAwaitingCode = false
    // Guardas anti-recursão/loop: render nunca dispara conexão nem descoberta;
    // conectar/parear são ações únicas disparadas ao abrir o painel ou por botão.
    private var tvConnecting = false
    private var tvPairingInProgress = false
    private val tvFound = linkedMapOf<String, String>()
    // Endurecimento anti-travamento: um Handler só, no máximo um render
    // pendente (eventos da TV em rajada não reconstruem a tela várias
    // vezes), status atualizado sem render completo e transição
    // "conectado" anunciada uma vez (onState + onConnected duplicavam).
    private val tvHandler = Handler(Looper.getMainLooper())
    private val tvRenderCoalescer = TvRenderCoalescer()
    private var tvStatusView: TextView? = null
    private var tvUiConnected = false
    private var tvMenuOpen = false
    private var tvNumericPadOpen = false
    // Mini teclado de texto pra TV aberto por cima da área do direcional
    // (botão de teclado na fileira de mídia, entre pause e play).
    private var tvTextPadOpen = false
    private var tvFooterStatusView: TextView? = null
    // Texto pra TV digitado no mini teclado sobre o direcional
    // (o painel ocupa o IME, então EditText não abre teclado nenhum).
    private var tvTextDraft = ""
    private var tvTextShift = false
    private var viewModeSelects = true
    // Ribbon expandida: ocupa a janela do IME e oculta completamente o teclado de digitação.
    private var ribbonExpanded = false
    // Altura medida antes de abrir a Faixa, preservada para a janela do teclado não encolher.
    private var ribbonExpandedHeightPx = 0
    private var ribbonCategoriesExpanded = false
    private var lastHasSelection = false
    private var inputRootView: View? = null
    private var floatingSelectionPopup: PopupWindow? = null
    private var floatingSelectionContent: LinearLayout? = null
    private var floatingSelectionMorePanel: ScrollView? = null
    private var floatingSelectionExpanded = false
    private var latestCursorAnchor: CursorAnchorInfo? = null

    // Estado das teclas QWERTY
    private var keyLayer = 0 // 0=letras, 1=símbolos, 2=acentos, 3=símbolos extras, 4=teclado numérico
    private var shiftState = 1 // 0=minúscula, 1=shift 1 letra, 2=caps lock
    private var keyboardLayout = "QWERTY"
    private var keyboardLanguage = "Português"
    private var keyboardTheme = "CinzaEscuro"
    private val customKeyColors = mutableMapOf<String, String>()
    private val customPaletteComponents = mutableMapOf<String, String>()
    private var customKeyboardBackground = ""
    private var customKeyboardTextColor = ""
    private var paletteGradientEnabled = false
    private var paletteGradientEnd = "#2563EB"
    private var keyHeight = 46
    private var keyFontScale = 130
    // Personalização de disposição: editável somente dentro das Configurações.
    private val customKeyWidths = mutableMapOf<String, Int>()
    private val customKeyHeights = mutableMapOf<String, Int>()
    private val layoutEditorWidths = mutableMapOf<String, Int>()
    private val layoutEditorHeights = mutableMapOf<String, Int>()
    private var layoutEditorActive = false
    private var layoutEditorHasPendingChanges = false
    private var layoutEditorOriginalLayer = 0
    private var layoutEditorLayer = 0
    private var layoutEditorRows = mutableListOf<MutableList<String>>()
    private val pendingKeyLayouts = mutableMapOf<Int, MutableList<MutableList<String>>>()
    private val layoutEditorCustomKeyActions = mutableMapOf<String, WorkshopCustomKeyAction>()
    private val layoutEditorHistory = WorkshopLayoutHistory()
    private var selectedLayoutPosition: Pair<Int, Int>? = null
    private var keyVibrationEnabled = true
    private var keySoundEnabled = false
    private var keySoundStyle = "Suave"
    private var keySoundVolume = 65
    private val keySoundStyles = KeyboardPreferenceCatalog.keySoundStyles
    private val soundBufferCache = mutableMapOf<Pair<Int, Int>, ShortArray>()
    private val favoriteFontStyles = linkedSetOf<String>()
    private val favoriteOpenFonts = linkedSetOf<String>()
    private var activeOpenFontName = ""
    private var activeOpenFontAsset = ""
    private var showOnlyFavoriteOpenFonts = false
    private val fontStyleUsage = mutableMapOf<String, Int>()
    private var activeFontStyleName = ""
    private val activeInlineStyles = linkedSetOf<String>()
    private val fontCategories = KeyboardPreferenceCatalog.fontCategories
    private var activeFontCategory = "Mais usados"
    // Catálogo completo das 100 famílias TTF exclusivas do Teclado Barra Pro.
    private val openFontFamilies = FontCatalog.openFontFamilies
    private val fontStyles: List<FontStyle> by lazy { buildFontStyles() }
    private var showAccentKey = false
    private var showLanguageKey = false
    private var emojiPanelActive = false
    private var selectedEmojiCategory = "Rostos e emoções"
    private var characterCollection = "Emojis"
    private var selectedCharacterCategory = "Rostos e emoções"
    private val favoriteCharacters = mutableListOf<String>()
    /** Textos customizados das 8 direções por tecla (slots = direções 0-7), editáveis na Oficina. */
    private val gestureShortcutOverrides = mutableMapOf<String, MutableList<String>>()
    /** Roda circular por tecla: 24 slots (0-11 externos, 12-23 internos), editáveis na Oficina. */
    private val wheelShortcutOverrides = mutableMapOf<String, MutableList<String>>()
    /** Lista customizada do long-press (Tipo 1) por tecla; ausente = padrão do mapa. */
    private val longPressShortcutOverrides = mutableMapOf<String, MutableList<String>>()
    private var ctrlArmed = false
    private var fnArmed = false
    private val recentCharacters = mutableListOf<String>()
    private val characterUsage = mutableMapOf<String, Int>()
    // Catálogo Unicode completo, carregado sob demanda e fora da thread da interface.
    private val unicodeCatalogEntries = mutableListOf<UnicodeCharacterCatalog.Entry>()
    private var unicodeCatalogLoading = false
    private var unicodeCatalogError: String? = null
    private var unicodeSearchQuery = ""
    private var unicodePageIndex = 0
    private var unicodeGroupByScript = false
    private var unicodeBlockGroups: List<String> = emptyList()
    private var unicodeScriptGroups: List<String> = emptyList()
    private var unicodeBlockCategories: List<UnicodeCharacterCatalog.Category> = emptyList()
    private var unicodeScriptCategories: List<UnicodeCharacterCatalog.Category> = emptyList()
    // Navegação da aba Símbolos: grupo aberto no seletor, índice A–Z e última categoria usada.
    private var symbolCategoryGroup = "Unicode"
    private var symbolCategoryBrowserOpen = false
    private var symbolCategoryInitial = ""
    private var symbolCategorySearchQuery = ""
    private var symbolCategorySearchOpen = false
    private var symbolCategorySectionFilter = ""
    private var lastSymbolCategory = "Unicode • Basic Latin"

    private fun currentUnicodeGroups(): List<String> =
        if (unicodeGroupByScript) unicodeScriptGroups else unicodeBlockGroups
    private var tts: TextToSpeech? = null
    private val repeatHandler = Handler(Looper.getMainLooper())
    private var activeAlternativePopup: PopupWindow? = null
    private var activeWheelView: ShortcutWheelView? = null
    private var activeWheelOuterValues: List<String?> = emptyList()
    private var activeWheelMiddleValues: List<String?> = emptyList()
    private var activeWheelInnerValues: List<String?> = emptyList()
    private var activeGridPopup: PopupWindow? = null
    private var activeWheelCenterX = 0
    private var activeWheelCenterY = 0
    private var activeWheelDeadZonePx = 0f
    private var activeWheelRingSplitPx = 0f
    private var activeWheelOuterRadiusPx = 0f
    private var activeWheelSelected = -1
    private var gesturePopupStyle = WorkshopGesturePolicy.DEFAULT_GESTURE_POPUP_STYLE
    private var activeAlternativeViews: List<TextView> = emptyList()
    private var activeAlternativeValues: List<String> = emptyList()
    private var activeAlternativeBounds: List<RectF> = emptyList()
    private var activeAlternativeIndex: Int = -1
    private var activeAlternativeEditKey: String? = null
    private var spellCheckerSession: SpellCheckerSession? = null
    private var lastSpellQuery = ""
    private var spellRequestSequence = 0
    private val spellRequestCookie = 7412
    private var systemSpellWord = ""
    private var systemSpellSuggestions = emptyList<String>()
    private var lastCorrection: Pair<String, String>? = null
    private val learnedWords = linkedMapOf<String, Int>()
    private val learnedNextWords = mutableMapOf<String, MutableList<String>>()
    private companion object {
        /** Teto de palavras aprendidas por idioma (as mais usadas ficam). */
        const val MAX_LEARNED_WORDS = 2000
        /** Teto de palavras-fonte de bigramas por idioma (até 6 próximas cada). */
        const val MAX_LEARNED_BIGRAM_KEYS = 800
        /** Teto de candidatos de prefixo coletados antes do ranking (evita varrer 50k). */
        const val PREFIX_SCAN_CAP = 200
    }
    private val spellListener = object : SpellCheckerSession.SpellCheckerSessionListener {
        override fun onGetSuggestions(results: Array<SuggestionsInfo>?) {
            val info = results?.firstOrNull() ?: return
            if (info.cookie != spellRequestCookie || info.sequence != spellRequestSequence) return
            val values = (0 until info.suggestionsCount).mapNotNull { index ->
                info.getSuggestionAt(index)?.takeIf { it.isNotBlank() }
            }.distinct()
            val requestedWord = lastSpellQuery
            val current = currentWord().lowercase(TypingLanguageCatalog.localeFor(keyboardLanguage))
            if (requestedWord.isBlank() || current != requestedWord) return
            systemSpellWord = requestedWord
            systemSpellSuggestions = values
            correctionCache.remove(systemSpellWord)
            if (::candidateRow.isInitialized) renderSuggestionsNow()
        }
        override fun onGetSentenceSuggestions(results: Array<SentenceSuggestionsInfo>?) {}
    }

    private fun isSensitiveInputField(info: EditorInfo? = currentInputEditorInfo): Boolean {
        val inputType = info?.inputType ?: 0
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return (inputClass == InputType.TYPE_CLASS_TEXT && variation in setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        )) || (inputClass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
    }

    private fun isNoPersonalizedLearningField(info: EditorInfo? = currentInputEditorInfo): Boolean =
        isSensitiveInputField(info) || ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0

    private fun refreshLanguageServices() {
        // Idioma mudou: o aprendizado também é por idioma.
        loadLearnedForLanguage(getSharedPreferences("teclado_config", Context.MODE_PRIVATE))
        invalidateDictionaryCache()
        lastSpellQuery = ""
        systemSpellWord = ""
        systemSpellSuggestions = emptyList()
        val locale = TypingLanguageCatalog.localeFor(keyboardLanguage)
        runCatching {
            spellCheckerSession?.close()
            val textServices = getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
            spellCheckerSession = textServices?.newSpellCheckerSession(null, locale, spellListener, true)
        }
        runCatching { tts?.language = locale }
    }

    private fun requestSystemSpellCheck(word: String) {
        if (isSensitiveInputField() || word.length < 3) {
            spellRequestSequence++
            lastSpellQuery = ""
            systemSpellWord = ""
            systemSpellSuggestions = emptyList()
            return
        }
        if (lastSpellQuery == word) return
        lastSpellQuery = word
        systemSpellSuggestions = emptyList()
        val requestSequence = ++spellRequestSequence
        runCatching {
            spellCheckerSession?.getSuggestions(TextInfo(word, spellRequestCookie, requestSequence), 5)
        }
    }


    override fun onCreate() {
        super.onCreate()
        val mediaFilter = IntentFilter("com.meueditor.app.ACTION_MEDIA_ATTACH_RESULT")
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(mediaAttachReceiver, mediaFilter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(mediaAttachReceiver, mediaFilter)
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
        keyboardTheme = prefs.getString("theme", "CinzaEscuro") ?: "CinzaEscuro"
        customKeyboardBackground = prefs.getString("custom_keyboard_background", "") ?: ""
        customKeyboardTextColor = prefs.getString("custom_keyboard_text", "") ?: ""
        paletteGradientEnabled = prefs.getBoolean("palette_gradient_enabled", false)
        paletteGradientEnd = prefs.getString("palette_gradient_end", "#2563EB") ?: "#2563EB"
        prefs.getStringSet("custom_key_colors", emptySet())?.forEach { entry ->
            val split = entry.indexOf('|')
            if (split > 0) customKeyColors[entry.substring(0, split)] = entry.substring(split + 1)
        }
        prefs.getStringSet("palette_component_colors", emptySet())?.forEach { entry ->
            val split = entry.indexOf('|')
            if (split > 0) {
                val savedName = entry.substring(0, split)
                val componentName = if (savedName == "Barra superior") "Barra de ferramentas" else savedName
                val savedColor = entry.substring(split + 1)
                if (savedName != "Barra superior" || !customPaletteComponents.containsKey(componentName)) {
                    customPaletteComponents[componentName] = savedColor
                }
            }
        }
        val savedKeyHeight = prefs.getInt("key_height", 46)
        keyHeight = (if (savedKeyHeight == 42) 46 else savedKeyHeight).coerceIn(36, 60)
        if (savedKeyHeight == 42 || !prefs.contains("key_height")) {
            prefs.edit().putInt("key_height", keyHeight).apply()
        }
        keyFontScale = prefs.getInt("key_font_scale", 130).coerceIn(85, 200)
        loadCustomKeySizesFromPrefs()
        keyVibrationEnabled = prefs.getBoolean("key_vibration", true)
        keySoundEnabled = prefs.getBoolean("key_sound", false)
        keySoundStyle = prefs.getString("key_sound_style", "Suave") ?: "Suave"
        if (keySoundStyle !in keySoundStyles) keySoundStyle = "Suave"
        keySoundVolume = prefs.getInt("key_sound_volume", 65).coerceIn(0, 100)
        favoriteFontStyles.addAll(prefs.getStringSet("font_favorites", emptySet()) ?: emptySet())
        favoriteOpenFonts.addAll(prefs.getStringSet("open_font_favorites", emptySet()) ?: emptySet())
        activeOpenFontName = prefs.getString("active_open_font_name", "") ?: ""
        activeOpenFontAsset = prefs.getString("active_open_font_asset", "") ?: ""
        activeFontStyleName = prefs.getString("active_font_style", "") ?: ""
        activeInlineStyles.addAll(prefs.getStringSet("active_inline_styles", emptySet()) ?: emptySet())
        getSharedPreferences("teclado_fontes", Context.MODE_PRIVATE).getStringSet("usage", emptySet())?.forEach { entry ->
            val parts = entry.split("|")
            if (parts.size == 2) parts[1].toIntOrNull()?.let { fontStyleUsage[parts[0]] = it }
        }
        showAccentKey = prefs.getBoolean("show_accent_key", false)
        autoCorrectEnabled = prefs.getBoolean("auto_correct", true)
        doubleSpacePeriodEnabled = prefs.getBoolean("double_space_period", true)
        suggestionsEnabled = prefs.getBoolean("suggestions_enabled", true)
        personalWords.addAll(prefs.getStringSet("personal_words_pt", emptySet()) ?: emptySet())
        favoriteCharacters.addAll(
            KeyboardCharacterCatalog.decodeFavoriteCharacters(
                prefs.getStringSet("favorite_characters_v1", emptySet())
            )
        )
        loadGestureShortcutOverrides(prefs)
        loadLongPressShortcutOverrides(prefs)
        loadWheelShortcutOverrides(prefs)
        gesturePopupStyle = prefs.getString("workshop_gesture_popup_style_v1", WorkshopGesturePolicy.DEFAULT_GESTURE_POPUP_STYLE) ?: WorkshopGesturePolicy.DEFAULT_GESTURE_POPUP_STYLE
        loadLearnedForLanguage(prefs)
        numberRowEnabled = prefs.getBoolean("number_row_enabled", true)
        showLanguageKey = prefs.getBoolean("show_language_key", false)
        val initialLocale = TypingLanguageCatalog.localeFor(keyboardLanguage)
        val textServices = getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
        spellCheckerSession = runCatching {
            textServices?.newSpellCheckerSession(null, initialLocale, spellListener, true)
        }.getOrNull()
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = TypingLanguageCatalog.localeFor(keyboardLanguage)
        }
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        androidx.core.content.ContextCompat.registerReceiver(this, voiceReceiver, IntentFilter("com.meueditor.app.VOICE_TEXT"), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        androidx.core.content.ContextCompat.registerReceiver(this, workshopConfigReceiver, IntentFilter(WorkshopBackupActivity.ACTION_CONFIG_RESTORED), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        androidx.core.content.ContextCompat.registerReceiver(this, tvOpenReceiver, IntentFilter("com.meueditor.app.OPEN_TV_REMOTE"), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(mediaAttachReceiver) }
        runCatching { unregisterReceiver(voiceReceiver) }
        runCatching { unregisterReceiver(workshopConfigReceiver) }
        runCatching { unregisterReceiver(tvOpenReceiver) }
        spellCheckerSession?.close()
        spellCheckerSession = null
        tts?.shutdown()
        soundBufferCache.clear()
        repeatHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#121215"))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        // Conteúdo normal do IME. Os seletores ficam em uma camada sobreposta,
        // para abrir por cima das teclas sem alterar a altura ou deslocar o teclado.
        val keyboardColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        root.addView(keyboardColumn)

        // Em aparelhos com navegação por três botões, o IME pode receber a área
        // da navigation bar como parte da janela. Reservamos esse espaço no rodapé
        // para que a última fileira de teclas nunca fique atrás dos botões do Android.
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, navInsets.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)
        inputRootView = root
        // 1. Sub-painel expansível das caixas de seleção
        dropdownPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#141418"))
            setPadding(dp(VisualSpacing.S2), dp(VisualSpacing.S1), dp(VisualSpacing.S2), dp(VisualSpacing.S1))
            visibility = View.GONE
        }
        // Cabeçalho em FrameLayout: START e END são posições físicas claras,
        // sem depender da ordem/medição de uma LinearLayout ou do idioma do aparelho.
        dpHead = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(6), dp(3), dp(6), dp(3))
            background = GradientDrawable().apply {
                setColor(if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.parseColor("#F7F8FA") else Color.parseColor("#202127"))
                setStroke(dp(1), if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.parseColor("#DADCE0") else Color.parseColor("#383B43"))
                cornerRadius = dp(10).toFloat()
            }
        }
        dropdownTitle = TextView(this).apply {
            visibility = View.GONE
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setPadding(dp(8), 0, dp(48), 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
        }
        ribbonCategorySelector = Button(this).apply {
            text = "Texto ▾"
            visibility = View.GONE
            isAllCaps = false
            textSize = 13f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
            contentDescription = "Selecionar categoria: Texto"
            minHeight = dp(36)
            layoutParams = LinearLayout.LayoutParams(dp(104), dp(38)).apply {
                setMargins(dp(1), dp(1), dp(1), dp(2))
            }
            setOnClickListener {
                ribbonCategoriesExpanded = !ribbonCategoriesExpanded
                ribbonCategoryScroll.visibility = if (ribbonCategoriesExpanded) View.VISIBLE else View.GONE
                ribbonCommandsScroll.visibility = View.VISIBLE
                text = (if (ribbonExpanded) RibbonCommandCatalog.wordTabLabel(activeRibbonCategory)
                    else ribbonCategoryLabel(activeRibbonCategory)) +
                    if (ribbonCategoriesExpanded) " ▴" else " ▾"
                contentDescription = (if (ribbonExpanded) "Selecionar aba: " else "Selecionar categoria: ") +
                    (if (ribbonExpanded) RibbonCommandCatalog.wordTabLabel(activeRibbonCategory)
                    else ribbonCategoryLabel(activeRibbonCategory))
                // A lista fica por cima dos comandos; o botão permanece na frente.
                ribbonCategoryScroll.bringToFront()
                bringToFront()
                ribbonBody.requestLayout()
            }
        }
        // Seletores recolhíveis de categoria, fontes e tamanho.
        dpHead.addView(ribbonCategorySelector, FrameLayout.LayoutParams(
            dp(112), dp(38), Gravity.LEFT or Gravity.CENTER_VERTICAL
        ))
        dropdownTitle.visibility = View.INVISIBLE
        dpHead.addView(dropdownTitle, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(38), Gravity.CENTER_VERTICAL
        ))
        val closeRibbonButton = makeBarBtn("✕", "#00000000", pageMutedColor()) {
            if (ribbonExpanded) {
                toggleRibbonExpanded()
            } else {
                // Com o Editor ativo e pendências, o ✕ pede confirmação de
                // descarte (mesmo fluxo do "Voltar às configurações").
                confirmDiscardLayoutEditorChanges { closeDropdown() }
            }
        }.apply {
            textSize = 17f
            minWidth = dp(40)
            minimumWidth = dp(40)
            minHeight = dp(38)
            setPadding(dp(8), 0, dp(8), 0)
        }
        dpHead.addView(closeRibbonButton, FrameLayout.LayoutParams(
            dp(40), dp(38), Gravity.RIGHT or Gravity.CENTER_VERTICAL
        ))
        ribbonCloseButton = closeRibbonButton
        // Desfazer/refazer do topo da Faixa expandida (mesmos atalhos atuais).
        ribbonRedoButton = makeBarBtn("↷", if (keyboardTheme == "CinzaEscuro") "#2E3238" else "#292C33") { sendEditorShortcut(KeyEvent.KEYCODE_Y) }.apply {
            applyFluentGlyphOnly(this, "Refazer", "↷")
            contentDescription = "Refazer"
            visibility = View.GONE
            textSize = 17f
            minWidth = dp(40); minimumWidth = dp(40); minHeight = dp(38)
            setPadding(dp(8), 0, dp(8), 0)
        }
        dpHead.addView(ribbonRedoButton, FrameLayout.LayoutParams(
            dp(40), dp(38), Gravity.RIGHT or Gravity.CENTER_VERTICAL
        ).apply { rightMargin = dp(44) })
        ribbonUndoButton = makeBarBtn("↶", if (keyboardTheme == "CinzaEscuro") "#2E3238" else "#292C33") { sendEditorShortcut(KeyEvent.KEYCODE_Z) }.apply {
            applyFluentGlyphOnly(this, "Desfazer", "↶")
            contentDescription = "Desfazer"
            visibility = View.GONE
            textSize = 17f
            minWidth = dp(40); minimumWidth = dp(40); minHeight = dp(38)
            setPadding(dp(8), 0, dp(8), 0)
        }
        dpHead.addView(ribbonUndoButton, FrameLayout.LayoutParams(
            dp(40), dp(38), Gravity.RIGHT or Gravity.CENTER_VERTICAL
        ).apply { rightMargin = dp(88) })
        dropdownPanel.addView(dpHead)

        // A lista de categorias e os comandos usam a mesma área útil.
        // Assim os comandos ocupam toda a largura e abrir categorias não aumenta a Faixa.
        // FrameLayout mantém os comandos com 100% da área. A lista de categorias
        // é uma camada flutuante à esquerda, por cima dos comandos, sem reduzir seu espaço.
        ribbonBody = FrameLayout(this)
        ribbonCommandsScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            isVerticalFadingEdgeEnabled = true
            visibility = View.VISIBLE
        }
        dropdownGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(VisualSpacing.S1), dp(VisualSpacing.S1), dp(VisualSpacing.S1), dp(VisualSpacing.S1))
            // A grade precisa ocupar a largura inteira do ScrollView; sem isso,
            // o Android pode medir o conteúdo pela largura dos filhos e deixar
            // os comandos concentrados somente no lado direito.
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        ribbonCommandsScroll.addView(dropdownGrid, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        ribbonBody.addView(ribbonCommandsScroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        ribbonCommandsScroll.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )

        ribbonCategoryScroll = ScrollView(this).apply {
            // Categorias em lista vertical, rolável independentemente dos comandos.
            isVerticalScrollBarEnabled = true
            isSmoothScrollingEnabled = true
            isFillViewport = false
            isNestedScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_ALWAYS
            visibility = View.GONE
            // Menu flutuante: sobrepõe os comandos sem reservar largura para si.
            elevation = dp(2).toFloat()
            background = GradientDrawable().apply {
                setColor(if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.WHITE else Color.parseColor("#202127"))
                cornerRadius = dp(VisualRadius.PANEL).toFloat()
            }
        }
        ribbonCategoryRail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        ribbonCategoryScroll.addView(ribbonCategoryRail)
        // O menu abre como sobreposição, abaixo do seletor, sem empurrar nem
        // diminuir a área dos comandos que continuam ocupando toda a largura.
        ribbonBody.addView(ribbonCategoryScroll, FrameLayout.LayoutParams(
            dp(210), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START or Gravity.TOP
        ).apply { topMargin = 0 })
        ribbonOptionScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            visibility = View.GONE
            elevation = dp(2).toFloat()
            background = GradientDrawable().apply {
                setColor(if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.WHITE else Color.parseColor("#202127"))
                cornerRadius = dp(VisualRadius.PANEL).toFloat()
            }
        }
        ribbonOptionRail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        ribbonOptionScroll.addView(ribbonOptionRail)
        // A lista vertical é anexada ao grupo "Estilos do texto" ao abrir esse grupo.

        // Fontes e tamanho ficam lado a lado; cada menu continua abrindo em lista vertical.
        // O grupo permanece à esquerda e sobrepõe os comandos sem reduzir sua largura.
        ribbonPickerControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP or Gravity.CENTER_VERTICAL
            visibility = View.GONE
            elevation = dp(2).toFloat()
            setPadding(dp(2), dp(3), dp(2), dp(3))
            background = GradientDrawable().apply {
                setColor(if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.WHITE else Color.parseColor("#202127"))
                cornerRadius = dp(VisualRadius.PANEL).toFloat()
            }
        }
        ribbonFontSelector = makeBarBtn("Fontes ▾", "#00000000", pageInkColor()) {
            toggleRibbonPicker("fontes")
        }.apply {
            textSize = 10f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                rightMargin = dp(3)
            }
        }
        ribbonSizeSelector = makeBarBtn("Tamanho ▾", "#00000000", pageInkColor()) {
            toggleRibbonPicker("tamanho")
        }.apply {
            textSize = 9f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
        }
        ribbonPickerControls.addView(ribbonFontSelector)
        ribbonPickerControls.addView(ribbonSizeSelector)
        // Os seletores são exibidos dentro do grupo "Estilos do texto", não como flutuantes na Faixa.
        ribbonCategorySelector.elevation = dp(2).toFloat()
        dropdownPanel.addView(ribbonBody, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        dropdownPanel.elevation = dp(2).toFloat()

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
        keyboardColumn.addView(ctxScroll)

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
        // Mantém o componente legado inicializado, mas fora da tela:
        // os controles foram reunidos na única barra horizontal principal.

        // 4. Linha de Ferramentas
        toolsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#1C1C1F"))
        }
        toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        toolsScroll.addView(toolsRow, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
        keyboardColumn.addView(toolsScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)))

        // Linhas adicionais personalizáveis; a barra original permanece intacta.
        extraToolbarRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        keyboardColumn.addView(extraToolbarRows)

        candidateScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            // Reserva sempre a mesma faixa para sugestões, mesmo quando vazia.
            visibility = View.VISIBLE
            setBackgroundColor(Color.parseColor("#141417"))
        }
        candidateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(2), dp(5), dp(2))
        }
        candidateScroll.addView(candidateRow, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        keyboardColumn.addView(candidateScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp((42 * workshopSizeValue("access", "v") / 100f).toInt().coerceAtLeast(24))))

        // 5. Corpo do Teclado QWERTY Nativo
        keysContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D0D10"))
            setPadding(dp(VisualSpacing.S1), dp(6), dp(VisualSpacing.S1), dp(VisualSpacing.S2))
        }
        keyboardColumn.addView(keysContainer)

        renderTabs()
        renderToolsRow()
        renderExtraToolbarRows()
        applyWorkshopSize("tabs", "h", workshopSizeValue("tabs", "h"))
        applyWorkshopSize("tabs", "v", workshopSizeValue("tabs", "v"))

        // Adiciona o painel por último, diretamente no FrameLayout raiz.
        // Assim ele fica acima de todas as linhas do teclado e não participa
        // do cálculo da altura da coluna de teclas.
        dropdownPanel.elevation = dp(2).toFloat()
        root.addView(dropdownPanel, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(210), Gravity.TOP
        ))
        root.clipChildren = false
        root.clipToPadding = false
        root.post {
            alignDropdownToToolbar()
            dropdownPanel.bringToFront()
        }

        // As teclas são montadas em onStartInputView, já com o estado correto
        // de maiúsculas do campo atual. Evita criar a árvore inteira duas vezes.
        return root
    }

    private fun refreshDropdownHeaderTheme() {
        if (!::dpHead.isInitialized) return
        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        // Cabeçalho no mesmo fundo da página (estilo Gboard): sem caixa
        // clara, sem contorno e com título grande, como em Configurações.
        dpHead.background = GradientDrawable().apply {
            setColor(
                when {
                    keyboardTheme == "CinzaEscuro" -> Color.parseColor("#24272E")
                    light -> Color.WHITE
                    else -> Color.parseColor("#141418")
                }
            )
        }
        dropdownTitle.setTextColor(if (light) Color.parseColor("#202124") else Color.WHITE)
        dropdownTitle.textSize = 20f
        dropdownTitle.typeface = VisualType.semibold()
        dropdownPanel.setBackgroundColor(
            when {
                keyboardTheme == "CinzaEscuro" -> Color.parseColor("#24272E")
                light -> Color.WHITE
                else -> Color.parseColor("#141418")
            }
        )
    }

    private fun alignDropdownToToolbar() {
        val root = inputRootView ?: return
        if (!::toolsScroll.isInitialized || !::dropdownPanel.isInitialized) return
        if (settingsPageActive) {
            dropdownPanel.translationY = 0f
            return
        }
        val rootLocation = IntArray(2)
        val toolbarLocation = IntArray(2)
        root.getLocationOnScreen(rootLocation)
        toolsScroll.getLocationOnScreen(toolbarLocation)
        dropdownPanel.translationY = (toolbarLocation[1] - rootLocation[1]).coerceAtLeast(0).toFloat()
    }

    private fun prepareDropdownHeader(showTitle: Boolean) {
        if (::dpHead.isInitialized) dpHead.visibility = View.VISIBLE
        refreshDropdownHeaderTheme()
        dropdownTitle.visibility = if (showTitle) View.VISIBLE else View.INVISIBLE
        ribbonCategorySelector.visibility = if (showTitle) View.GONE else View.VISIBLE
        // Desfazer/refazer só no topo da Faixa expandida (páginas de categoria).
        if (::ribbonUndoButton.isInitialized) {
            val showRibbonTools = ribbonExpanded && !showTitle
            ribbonUndoButton.visibility = if (showRibbonTools) View.VISIBLE else View.GONE
            ribbonRedoButton.visibility = if (showRibbonTools) View.VISIBLE else View.GONE
            // Topo da Faixa: botões de 48dp; demais painéis voltam a 38dp.
            val headerHeight = if (showRibbonTools) dp(48) else dp(38)
            listOf(ribbonUndoButton, ribbonRedoButton, ribbonCloseButton).forEach { button ->
                (button.layoutParams as? FrameLayout.LayoutParams)?.height = headerHeight
            }
            (ribbonCategorySelector.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                params.height = headerHeight
                params.width = if (showRibbonTools) dp(190) else dp(112)
            }
            // Um botão no slot END por modo: recolher (Faixa) ou fechar (painéis).
            ribbonCloseButton.text = if (showRibbonTools) "⌄" else "✕"
            ribbonCloseButton.contentDescription = if (showRibbonTools) "Recolher Faixa" else "Fechar"
            // Título da aba (só Faixa): 15sp bold na cor do token do tema.
            if (showRibbonTools) {
                ribbonCategorySelector.textSize = 16f
                ribbonCategorySelector.typeface = VisualType.semibold()
                // Word: nome da aba em azul, sem caixa.
                ribbonCategorySelector.setTextColor(
                    if (keyboardTheme == "Claro" || keyboardTheme == "Google") {
                        Color.parseColor("#185ABD")
                    } else {
                        Color.parseColor("#6CB2F5")
                    }
                )
            } else {
                ribbonCategorySelector.textSize = 13f
                ribbonCategorySelector.setTypeface(null, Typeface.NORMAL)
            }
            // Células do topo: 48×48 com pill só na Faixa; sólidos ao sair.
            if (showRibbonTools != ribbonHeaderPillApplied) {
                ribbonHeaderPillApplied = showRibbonTools
                val headerLight = keyboardTheme == "Claro" || keyboardTheme == "Google"
                val strokeColor = if (headerLight) Color.parseColor("#DADCE0") else Color.parseColor("#3F3F46")
                fun solidBackground(fillHex: String): GradientDrawable = GradientDrawable().apply {
                    setColor(Color.parseColor(fillHex))
                    cornerRadius = dp(11).toFloat()
                    setStroke(dp(1), strokeColor)
                }
                fun pillBackground(): android.graphics.drawable.StateListDrawable =
                    android.graphics.drawable.StateListDrawable().apply {
                        addState(
                            intArrayOf(android.R.attr.state_pressed),
                            GradientDrawable().apply {
                                setColor(
                                    Color.parseColor(
                                        when (keyboardTheme) {
                                            "Claro" -> "#DBEAFE"
                                            "Google" -> "#DCE8FC"
                                            "CinzaEscuro" -> "#3A4048"
                                            "Azul" -> "#1E40AF"
                                            "Roxo" -> "#4C1D95"
                                            else -> "#3F4756"
                                        }
                                    )
                                )
                                cornerRadius = dp(12).toFloat()
                            }
                        )
                        addState(
                            intArrayOf(),
                            GradientDrawable().apply {
                                setColor(Color.TRANSPARENT)
                                cornerRadius = dp(12).toFloat()
                            }
                        )
                    }
                val cellWidth = if (showRibbonTools) dp(48) else dp(40)
                listOf(ribbonUndoButton, ribbonRedoButton, ribbonCloseButton).forEach { button ->
                    (button.layoutParams as? FrameLayout.LayoutParams)?.width = cellWidth
                }
                (ribbonRedoButton.layoutParams as? FrameLayout.LayoutParams)?.rightMargin =
                    if (showRibbonTools) dp(52) else dp(44)
                (ribbonUndoButton.layoutParams as? FrameLayout.LayoutParams)?.rightMargin =
                    if (showRibbonTools) dp(104) else dp(88)
                if (showRibbonTools) {
                    ribbonUndoButton.background = pillBackground()
                    ribbonRedoButton.background = pillBackground()
                    ribbonCloseButton.background = pillBackground()
                    ribbonCloseButton.setTextColor(
                        if (headerLight) Color.parseColor("#202124") else Color.WHITE
                    )
                } else {
                    ribbonUndoButton.background = solidBackground("#292C33")
                    ribbonRedoButton.background = solidBackground("#292C33")
                    // Fechar ghost nos painéis: transparente, ✕ muted, pill ao pressionar.
                    ribbonCloseButton.background = stateListBg(
                        normal = Color.TRANSPARENT,
                        pressed = ribbonPressedSoftColor(),
                        radiusDp = VisualRadius.PANEL
                    )
                    ribbonCloseButton.setTextColor(
                        when {
                            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#A7AEBA")
                            headerLight -> Color.parseColor("#5F6368")
                            else -> Color.parseColor("#B8BBC3")
                        }
                    )
                    ribbonCloseButton.textSize = 16f
                }
            }
            dpHead.requestLayout()
        }
        if (showTitle) ribbonCategoryScroll.visibility = View.GONE
        if (!ribbonExpanded && !settingsPageActive) {
            alignDropdownToToolbar()
        }
    }

    private fun reloadWorkshopPreferences() {
        cachedAssignableCommands = null
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        keyboardLayout = prefs.getString("layout", "QWERTY") ?: "QWERTY"
        keyboardLanguage = prefs.getString("language", "Português") ?: "Português"
        keyboardTheme = prefs.getString("theme", "CinzaEscuro") ?: "CinzaEscuro"
        customKeyboardBackground = prefs.getString("custom_keyboard_background", "") ?: ""
        customKeyboardTextColor = prefs.getString("custom_keyboard_text", "") ?: ""
        paletteGradientEnabled = prefs.getBoolean("palette_gradient_enabled", false)
        paletteGradientEnd = prefs.getString("palette_gradient_end", "#2563EB") ?: "#2563EB"

        customKeyColors.clear()
        prefs.getStringSet("custom_key_colors", emptySet())?.forEach { entry ->
            val split = entry.indexOf('|')
            if (split > 0) customKeyColors[entry.substring(0, split)] = entry.substring(split + 1)
        }
        customPaletteComponents.clear()
        prefs.getStringSet("palette_component_colors", emptySet())?.forEach { entry ->
            val split = entry.indexOf('|')
            if (split > 0) {
                val savedName = entry.substring(0, split)
                val name = if (savedName == "Barra superior") "Barra de ferramentas" else savedName
                customPaletteComponents[name] = entry.substring(split + 1)
            }
        }

        keyHeight = (prefs.getInt("key_height", 46).let { if (it == 42) 46 else it }).coerceIn(36, 60)
        keyFontScale = prefs.getInt("key_font_scale", 130).coerceIn(85, 200)
        keyVibrationEnabled = prefs.getBoolean("key_vibration", true)
        keySoundEnabled = prefs.getBoolean("key_sound", false)
        keySoundStyle = prefs.getString("key_sound_style", "Suave") ?: "Suave"
        if (keySoundStyle !in keySoundStyles) keySoundStyle = "Suave"
        keySoundVolume = prefs.getInt("key_sound_volume", 65).coerceIn(0, 100)
        showAccentKey = prefs.getBoolean("show_accent_key", false)
        showLanguageKey = prefs.getBoolean("show_language_key", false)
        numberRowEnabled = prefs.getBoolean("number_row_enabled", true)
        autoCorrectEnabled = prefs.getBoolean("auto_correct", true)
        doubleSpacePeriodEnabled = prefs.getBoolean("double_space_period", true)
        suggestionsEnabled = prefs.getBoolean("suggestions_enabled", true)

        favoriteFontStyles.clear()
        favoriteFontStyles.addAll(prefs.getStringSet("font_favorites", emptySet()) ?: emptySet())
        favoriteOpenFonts.clear()
        favoriteOpenFonts.addAll(prefs.getStringSet("open_font_favorites", emptySet()) ?: emptySet())
        activeOpenFontName = prefs.getString("active_open_font_name", "") ?: ""
        activeOpenFontAsset = prefs.getString("active_open_font_asset", "") ?: ""
        activeFontStyleName = prefs.getString("active_font_style", "") ?: ""
        activeInlineStyles.clear()
        activeInlineStyles.addAll(prefs.getStringSet("active_inline_styles", emptySet()) ?: emptySet())
        fontStyleUsage.clear()
        getSharedPreferences("teclado_fontes", Context.MODE_PRIVATE).getStringSet("usage", emptySet())?.forEach { entry ->
            val parts = entry.split("|")
            if (parts.size == 2) parts[1].toIntOrNull()?.let { fontStyleUsage[parts[0]] = it }
        }

        personalWords.clear()
        personalWords.addAll(prefs.getStringSet("personal_words_pt", emptySet()) ?: emptySet())
        favoriteCharacters.clear()
        favoriteCharacters.addAll(
            KeyboardCharacterCatalog.decodeFavoriteCharacters(
                prefs.getStringSet("favorite_characters_v1", emptySet())
            )
        )
        loadGestureShortcutOverrides(prefs)
        loadLongPressShortcutOverrides(prefs)
        loadWheelShortcutOverrides(prefs)
        gesturePopupStyle = prefs.getString("workshop_gesture_popup_style_v1", WorkshopGesturePolicy.DEFAULT_GESTURE_POPUP_STYLE) ?: WorkshopGesturePolicy.DEFAULT_GESTURE_POPUP_STYLE
        loadLearnedForLanguage(prefs)
        loadCustomKeySizesFromPrefs()

        val locale = TypingLanguageCatalog.localeFor(keyboardLanguage)
        spellCheckerSession?.close()
        val textServices = getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
        spellCheckerSession = runCatching {
            textServices?.newSpellCheckerSession(null, locale, spellListener, true)
        }.getOrNull()
        runCatching { tts?.language = locale }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Editor interno: ao focar um EditText dentro do nosso próprio painel
        // (campos da Oficina), o framework chama onStartInputView para esse
        // editor. Fechar o dropdown aqui destruiria o painel que contém o
        // campo antes de qualquer digitação.
        if (isInternalEditorStart(info)) return
        richTextHost = info?.privateImeOptions?.contains(WordKeyboardBridge.RICH_FLAG) == true
        lastHasSelection = false
        ribbonExpanded = false
        ribbonCategoriesExpanded = false
        emojiPanelActive = false
        symbolCategoryBrowserOpen = false
        symbolCategoryInitial = ""
        latestCursorAnchor = null
        lastSpaceTapTime = 0L
        hideFloatingSelectionToolbar()
        lastSpellQuery = ""
        systemSpellWord = ""
        systemSpellSuggestions = emptyList()
        lastCorrection = null
        closeDropdown()
        keysContainer.layoutParams = (keysContainer.layoutParams as? LinearLayout.LayoutParams
            ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)).apply {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            height = ViewGroup.LayoutParams.WRAP_CONTENT
            weight = 0f
        }
        val inputClass = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        keyLayer = if (inputClass == InputType.TYPE_CLASS_NUMBER || inputClass == InputType.TYPE_CLASS_PHONE) 4 else 0
        shiftState = if (keyLayer == 0 && currentInputConnection?.getCursorCapsMode(info?.inputType ?: 0) != 0) 1 else 0
        renderKeyboardKeys()
        updateSelectionContext()
        clipboardManager?.removePrimaryClipChangedListener(clipboardListener)
        clipboardManager?.addPrimaryClipChangedListener(clipboardListener)
        updateSuggestions()
        // Pedido da página inicial pra abrir direto no controle de TV
        // (válido por 5 minutos; consumido uma vez só).
        val tvRequestedAt = tvPrefs().getLong("tv_open_requested_at", 0L)
        if (tvRequestedAt > 0L &&
            System.currentTimeMillis() - tvRequestedAt < 5 * 60 * 1000L
        ) {
            tvPrefs().edit().remove("tv_open_requested_at").apply()
            inputRootView?.post { showTvRemotePanel() }
        }
    }

    /** True quando o início de entrada é um EditText focado dentro do nosso painel. */
    private fun isInternalEditorStart(info: EditorInfo?): Boolean {
        if (!::dropdownPanel.isInitialized) return false
        val focused = dropdownPanel.findFocus()
        if (focused !is EditText) return false
        val infoPackage = info?.packageName
        return infoPackage == null || infoPackage == packageName
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        repeatHandler.removeCallbacksAndMessages(null)
        suggestionHandler.removeCallbacksAndMessages(null)
        clipboardManager?.removePrimaryClipChangedListener(clipboardListener)
        dismissAlternativeStrip()
        lastHasSelection = false
        hideFloatingSelectionToolbar()
        latestCursorAnchor = null
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // Os índices do editor detectam a seleção mesmo quando getSelectedText() não é suportado.
        lastHasSelection = newSelStart != newSelEnd
        updateSelectionContext()
        updateSuggestions()
        if (lastHasSelection) {
            runCatching {
                currentInputConnection?.requestCursorUpdates(
                    InputConnection.CURSOR_UPDATE_IMMEDIATE or InputConnection.CURSOR_UPDATE_MONITOR
                )
            }
            inputRootView?.post { if (lastHasSelection) showFloatingSelectionToolbar(latestCursorAnchor) }
        } else {
            hideFloatingSelectionToolbar()
        }
        if (keyLayer == 0 && shiftState == 0 && newSelStart == newSelEnd) {
            val caps = currentInputConnection?.getCursorCapsMode(currentInputEditorInfo?.inputType ?: 0) ?: 0
            if (caps != 0) {
                shiftState = 1
                renderKeyboardKeys()
            }
        }
    }

    override fun onUpdateCursorAnchorInfo(cursorAnchorInfo: CursorAnchorInfo?) {
        super.onUpdateCursorAnchorInfo(cursorAnchorInfo)
        latestCursorAnchor = cursorAnchorInfo
        if (lastHasSelection) showFloatingSelectionToolbar(cursorAnchorInfo)
        else hideFloatingSelectionToolbar()
    }

    private fun showFloatingSelectionToolbar(anchor: CursorAnchorInfo?) {
        val root = inputRootView ?: return
        if (!lastHasSelection) { hideFloatingSelectionToolbar(); return }
        val content = floatingSelectionContent ?: LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = GradientDrawable().apply {
                setColor(pageCardColor())
                cornerRadius = dp(13).toFloat()
                setStroke(dp(1), pageLineColor())
            }
            val mainRow = LinearLayout(this@SuperKeyboardService).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            mainRow.addView(stylePageButton(makeBarBtn("Copiar", "#00000000", pageInkColor()) { copySelectedText() }).apply {
                applyFluentCommandIcon(this, "Copiar", pageInkColor())
                gravity = Gravity.CENTER
            })
            mainRow.addView(stylePageButton(makeBarBtn("Recortar", "#00000000", pageInkColor()) { cutSelectedText() }).apply {
                applyFluentCommandIcon(this, "Recortar", pageInkColor())
                gravity = Gravity.CENTER
            })
            mainRow.addView(stylePageButton(makeBarBtn("Colar", "#00000000", pageInkColor()) { pasteClipboardText() }).apply {
                applyFluentCommandIcon(this, "Colar", pageInkColor())
                gravity = Gravity.CENTER
            })
            mainRow.addView(stylePageButton(makeBarBtn("Mais ▾", "#00000000", pageInkColor()) {
                floatingSelectionExpanded = !floatingSelectionExpanded
                floatingSelectionMorePanel?.visibility = if (floatingSelectionExpanded) View.VISIBLE else View.GONE
                inputRootView?.post { showFloatingSelectionToolbar(latestCursorAnchor) }
            }).apply { gravity = Gravity.CENTER })
            addView(mainRow)
            val scroll = ScrollView(this@SuperKeyboardService).apply {
                visibility = if (floatingSelectionExpanded) View.VISIBLE else View.GONE
                isFillViewport = false
            }
            val tools = LinearLayout(this@SuperKeyboardService).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(5), 0, 0)
            }
            fun section(title: String, actions: List<Pair<String, () -> Unit>>) {
                tools.addView(TextView(this@SuperKeyboardService).apply {
                    text = title; setTextColor(pageMutedColor())
                    textSize = 12f; typeface = VisualType.semibold()
                    setPadding(dp(5), dp(7), dp(5), dp(3))
                })
                var row: LinearLayout? = null
                actions.forEachIndexed { index, entry ->
                    if (index % 2 == 0) {
                        row = LinearLayout(this@SuperKeyboardService).apply { orientation = LinearLayout.HORIZONTAL }
                        tools.addView(row)
                    }
                    row?.addView(stylePageButton(makeBarBtn(entry.first, "#00000000", pageInkColor()) {
                        hideFloatingSelectionToolbar()
                        entry.second()
                    }).apply {
                        applyFluentCommandIcon(this, entry.first, pageInkColor(), 16)
                        setPadding(dp(8), dp(6), dp(8), dp(6))
                        textSize = 10f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                            setMargins(dp(2), dp(2), dp(2), dp(2))
                        }
                    })
                }
                if (actions.size % 2 != 0) row?.addView(View(this@SuperKeyboardService), LinearLayout.LayoutParams(0, dp(36), 1f))
            }
            section("Seleção e edição", listOf(
                "Selecionar tudo" to { currentInputConnection?.performContextMenuAction(android.R.id.selectAll) },
                "Duplicar" to { transformSel { it + it } },
                "Apagar seleção" to { currentInputConnection?.commitText("", 1) },
                "Desfazer" to { sendEditorShortcut(KeyEvent.KEYCODE_Z) },
                "Refazer" to { sendEditorShortcut(KeyEvent.KEYCODE_Y) },
                "Localizar / trocar" to { showFindReplaceDialog() }
            ))
            section("Formatação", listOf(
                "Negrito" to { transformSel { toUnicodeBold(it) } },
                "Itálico" to { transformSel { toUnicodeItalic(it) } },
                "Sublinhado" to { transformSel { addCombining(it, '\u0332') } },
                "Tachado" to { transformSel { addCombining(it, '\u0336') } },
                "🟨 Marcar amarelo" to { transformSel { "🟨$it🟨" }; Toast.makeText(this@SuperKeyboardService, "Marcador amarelo inserido", Toast.LENGTH_SHORT).show() },
                "🟩 Marcar verde" to { transformSel { "🟩$it🟩" } },
                "🟦 Marcar azul" to { transformSel { "🟦$it🟦" } },
                "Limpar estilos" to { transformSel { stripUnicodeStyles(it) } }
            ))
            section("Organização", listOf(
                "Lista com marcadores" to { transformSel { it.lines().joinToString("\n") { line -> "• $line" } } },
                "Lista numerada" to { transformSel { it.lines().mapIndexed { i, line -> "${i + 1}. $line" }.joinToString("\n") } },
                "Transformar em citação" to { transformSel { it.lines().joinToString("\n") { line -> "> $line" } } },
                "Remover marcadores" to { transformSel { it.lines().joinToString("\n") { line -> line.removePrefix("• ").removePrefix("* ").removePrefix("- ").replaceFirst(Regex("^\\d+[.)]\\s*"), "") } } }
            ))
            section("Transformação e utilidades", listOf(
                "MAIÚSCULAS" to { transformSel { it.uppercase(Locale("pt", "BR")) } },
                "minúsculas" to { transformSel { it.lowercase(Locale("pt", "BR")) } },
                "Primeira maiúscula" to { transformSel { it.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } } } },
                "Inverter letras" to { transformSel { it.map { c -> if (c.isUpperCase()) c.lowercaseChar() else c.uppercaseChar() }.joinToString("") } },
                "Contar palavras" to { showSelectedTextCount() },
                "Salvar trecho" to { saveSelectedSnippet() },
                "Compartilhar" to { shareSelectedText() }
            ))
            section("Revisão e inteligência", listOf(
                "Corrigir texto" to { runAiAction("Corrigir", "Corrija ortografia, gramática e pontuação. Preserve o sentido e o estilo. Retorne somente o texto corrigido.") },
                "Melhorar escrita" to { runAiAction("Melhorar", "Reescreva para ficar mais claro, natural e fluido. Preserve o significado. Retorne somente o texto.") },
                "Tom profissional" to { runAiAction("Profissional", "Reescreva em tom profissional, educado e objetivo. Preserve os fatos. Retorne somente o texto.") },
                "Simplificar" to { runAiAction("Simplificar", "Reescreva em português simples e fácil de entender, sem perder informações importantes. Retorne somente o texto.") },
                "Resumir" to { runAiAction("Resumir", "Faça um resumo fiel e conciso do texto. Retorne somente o resumo.") },
                "Expandir" to { runAiAction("Expandir", "Expanda o texto mantendo a ideia original e acrescentando detalhes úteis. Retorne somente o texto.") },
                "Tom informal" to { runAiAction("Informal", "Reescreva em tom informal, natural e próximo, preservando o sentido.") },
                "Transformar em tópicos" to { runAiAction("Tópicos", "Organize as informações em tópicos claros e objetivos.") },
                "Adaptar para e-mail" to { runAiAction("E-mail", "Adapte o texto para um e-mail bem estruturado, com tom adequado.") },
                "Explicar texto" to { runAiAction("Explicar", "Explique o texto em português simples, sem alterar seu sentido.") },
                "Traduzir" to { translateCurrentText() },
                "Sinônimos" to { showSynonymOptions(false) },
                "Antônimos" to { showSynonymOptions(true) }
            ))
            scroll.addView(tools)
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)))
            floatingSelectionMorePanel = scroll
        }.also { floatingSelectionContent = it }
        val popup = floatingSelectionPopup ?: PopupWindow(content, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false).apply {
            isClippingEnabled = false; isOutsideTouchable = false
            setBackgroundDrawable(GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = dp(13).toFloat() })
            elevation = dp(2).toFloat()
        }.also { floatingSelectionPopup = it }
        content.measure(
            View.MeasureSpec.makeMeasureSpec((resources.displayMetrics.widthPixels - dp(16)).coerceAtLeast(dp(220)), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(dp(290), View.MeasureSpec.AT_MOST)
        )
        val popupWidth = content.measuredWidth.coerceAtMost(resources.displayMetrics.widthPixels - dp(8))
        val popupHeight = content.measuredHeight
        val rootLocation = IntArray(2); root.getLocationOnScreen(rootLocation)
        var x = (root.width - popupWidth) / 2
        var y = -popupHeight - dp(8)
        val marker = anchor ?: latestCursorAnchor
        if (marker != null && marker.insertionMarkerHorizontal.isFinite() && marker.insertionMarkerTop.isFinite()) {
            runCatching {
                val matrix = marker.getMatrix()
                val point = floatArrayOf(marker.insertionMarkerHorizontal, marker.insertionMarkerTop)
                matrix.mapPoints(point)
                if (point[0].isFinite() && point[1].isFinite()) {
                    x = point[0].toInt() - rootLocation[0] - popupWidth / 2
                    y = point[1].toInt() - rootLocation[1] - popupHeight - dp(8)
                }
            }
        }
        x = x.coerceIn(0, (root.width - popupWidth).coerceAtLeast(0))
        if (popup.isShowing) popup.update(x, y, popupWidth, popupHeight)
        else {
            popup.width = popupWidth; popup.height = popupHeight
            popup.showAtLocation(root, Gravity.TOP or Gravity.START, x, y)
        }
    }

    private fun showSelectedTextCount() {
        val selected = currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
        if (selected.isBlank()) { Toast.makeText(this, "Selecione um texto primeiro.", Toast.LENGTH_SHORT).show(); return }
        val words = selected.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        android.app.AlertDialog.Builder(this).setTitle("Texto selecionado")
            .setMessage("$words palavras · ${selected.length} caracteres · ${selected.lines().size} linhas")
            .setPositiveButton("OK", null).show()
    }

    private fun saveSelectedSnippet() {
        val selected = currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
        if (selected.isBlank()) { Toast.makeText(this, "Não foi possível acessar o texto selecionado neste aplicativo.", Toast.LENGTH_SHORT).show(); return }
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val saved = prefs.getStringSet("floating_saved_snippets_v1", emptySet()).orEmpty().toMutableSet()
        saved.add(selected)
        prefs.edit().putStringSet("floating_saved_snippets_v1", saved).apply()
        Toast.makeText(this, "Trecho salvo no teclado.", Toast.LENGTH_SHORT).show()
    }

    private fun shareSelectedText() {
        val selected = currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
        if (selected.isBlank()) { Toast.makeText(this, "Não foi possível acessar o texto selecionado neste aplicativo.", Toast.LENGTH_SHORT).show(); return }
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, selected); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            startActivity(Intent.createChooser(intent, "Compartilhar texto").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Toast.makeText(this, "Não foi possível compartilhar o texto.", Toast.LENGTH_SHORT).show() }
    }

    private fun showSynonymOptions(antonyms: Boolean) {
        val selected = currentInputConnection?.getSelectedText(0)?.toString().orEmpty().trim()
        if (selected.isBlank()) { Toast.makeText(this, "Selecione uma palavra ou texto curto.", Toast.LENGTH_SHORT).show(); return }
        val dictionary = if (antonyms) mapOf(
            "bom" to listOf("ruim", "mau"), "bonito" to listOf("feio", "desagradável"),
            "feliz" to listOf("triste", "infeliz"), "grande" to listOf("pequeno", "menor"),
            "rápido" to listOf("lento", "devagar"), "fácil" to listOf("difícil", "complicado")
        ) else mapOf(
            "bom" to listOf("ótimo", "excelente", "positivo"), "bonito" to listOf("belo", "lindo", "formoso"),
            "feliz" to listOf("contente", "alegre", "satisfeito"), "grande" to listOf("enorme", "amplo", "vasto"),
            "rápido" to listOf("veloz", "ligeiro", "ágil"), "fácil" to listOf("simples", "prático", "acessível"),
            "importante" to listOf("relevante", "essencial", "significativo"), "inteligente" to listOf("esperto", "sagaz", "perspicaz")
        )
        val options = dictionary[selected.lowercase(Locale("pt", "BR"))]
        if (options.isNullOrEmpty()) {
            runAiAction(if (antonyms) "Antônimos" else "Sinônimos",
                if (antonyms) "Sugira antônimos adequados para a palavra ou expressão selecionada. Apresente opções curtas em português brasileiro."
                else "Sugira sinônimos adequados para a palavra ou expressão selecionada. Apresente opções curtas em português brasileiro.")
            return
        }
        android.app.AlertDialog.Builder(this).setTitle(if (antonyms) "Antônimos de $selected" else "Sinônimos de $selected")
            .setItems(options.toTypedArray()) { _, which -> transformSel { options[which] } }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun hideFloatingSelectionToolbar() {
        floatingSelectionPopup?.dismiss()
        floatingSelectionExpanded = false
        floatingSelectionMorePanel?.visibility = View.GONE
    }

    private fun copySelectedText(): String? {
        val selected = currentInputConnection?.getSelectedText(0)?.toString()?.takeIf { it.isNotEmpty() } ?: return null
        clipboardManager?.setPrimaryClip(android.content.ClipData.newPlainText("Texto selecionado", selected))
        Toast.makeText(this, "Texto copiado", Toast.LENGTH_SHORT).show()
        hideFloatingSelectionToolbar()
        return selected
    }

    private fun cutSelectedText() {
        val selected = copySelectedText() ?: return
        currentInputConnection?.commitText("", 1)
        updateSelectionContext()
        updateSuggestions()
    }

    private fun pasteClipboardText() {
        val manager = clipboardManager ?: return
        val text = runCatching {
            if (manager.hasPrimaryClip() && manager.primaryClip!!.itemCount > 0)
                manager.primaryClip!!.getItemAt(0).coerceToText(this).toString()
            else ""
        }.getOrDefault("")
        if (text.isNotEmpty()) {
            currentInputConnection?.commitText(text, 1)
            hideFloatingSelectionToolbar()
            updateSuggestions()
        } else {
            Toast.makeText(this, "A área de transferência está vazia", Toast.LENGTH_SHORT).show()
        }
    }

    // ==================== MANIPULAÇÃO DIRETA NO CAMPO DE QUALQUER APP ====================
    private fun updateSelectionContext() {
        // A seleção é controlada pelos índices de onUpdateSelection; alguns editores
        // não retornam o texto selecionado via getSelectedText().
        ctxBar.removeAllViews()
        ctxScroll.visibility = View.GONE
        if (!lastHasSelection) {
            hideFloatingSelectionToolbar()
            return
        }
        runCatching {
            currentInputConnection?.requestCursorUpdates(
                InputConnection.CURSOR_UPDATE_IMMEDIATE or InputConnection.CURSOR_UPDATE_MONITOR
            )
        }
    }

    private fun transformSel(fn: (String) -> String) {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        if (selected.isNullOrEmpty()) {
            Toast.makeText(this, "Selecione um texto primeiro para usar este comando", Toast.LENGTH_SHORT).show()
            return
        }
        ic.commitText(fn(selected), 1)
    }

    private fun commitText(txt: String) {
        currentInputConnection?.commitText(txt, 1)
    }

    // Aplica o estilo ativo somente às teclas digitadas; outras ferramentas
    // continuam inserindo texto normalmente.
    private fun inlineTransform(style: String, value: String): String = when (style) {
        "Negrito" -> toUnicodeBold(value)
        "Itálico" -> toUnicodeItalic(value)
        "Sublinhado" -> addCombining(value, '\u0332')
        "Riscado" -> addCombining(value, '\u0336')
        else -> value
    }

    private fun toggleInlineStyle(style: String) {
        val selected = currentInputConnection?.getSelectedText(0)?.toString()
        val wasActive = activeInlineStyles.contains(style)
        if (!selected.isNullOrEmpty()) {
            val command = when (style) {
                "Negrito" -> "bold"
                "Itálico" -> "italic"
                "Sublinhado" -> "underline"
                "Riscado" -> "strike"
                else -> ""
            }
            if (command.isNotBlank()) {
                sendRichTextCommand(command) {
                    if (!wasActive) transformSel { inlineTransform(style, it) }
                }
            } else if (!wasActive) {
                transformSel { inlineTransform(style, it) }
            }
        }
        if (wasActive) activeInlineStyles.remove(style) else activeInlineStyles.add(style)
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
            .putStringSet("active_inline_styles", activeInlineStyles.toSet()).apply()
        activeFormatButton = style
        renderToolsRow()
    }

    private fun commitTypedText(txt: String) {
        var output = txt
        fontStyles.firstOrNull { it.name == activeFontStyleName }?.let { output = it.transform(output) }
        activeInlineStyles.forEach { style -> output = inlineTransform(style, output) }

        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val textColor = prefs.getString("last_text_color", null)
        val backgroundColor = prefs.getString("last_text_background_color", null)
        if (textColor.isNullOrBlank() && (backgroundColor.isNullOrBlank() || backgroundColor == "transparent")) {
            commitText(output)
            return
        }

        val styled = SpannableString(output)
        if (output.isNotEmpty()) {
            textColor?.let { hex ->
                runCatching { Color.parseColor(hex) }.getOrNull()?.let { color ->
                    styled.setSpan(ForegroundColorSpan(color), 0, styled.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            backgroundColor?.takeIf { it != "transparent" }?.let { hex ->
                runCatching { Color.parseColor(hex) }.getOrNull()?.let { color ->
                    styled.setSpan(BackgroundColorSpan(color), 0, styled.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        }
        currentInputConnection?.commitText(styled, 1)
    }

    private fun showTrackChangesCompatibilityInfo() {
        AlertDialog.Builder(this)
            .setTitle("Controle de alterações")
            .setMessage(
                "O teclado consegue enviar comandos de edição, mas registrar, comparar, aceitar e rejeitar revisões exige que o aplicativo de texto hospede esse histórico.\n\n" +
                "Essa função será integrada no editor de teste primeiro. Em outros aplicativos, depende do suporte deles."
            )
            .setPositiveButton("Entendi", null)
            .show()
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

    private fun enterActionDisplay(): Pair<String, String> {
        val info = currentInputEditorInfo
        val multiLine = info != null && (info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        if (multiLine || keyLayer == 4) return "↵" to "Enter"
        return when (info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE) {
            EditorInfo.IME_ACTION_SEARCH -> "🔍" to "Pesquisar"
            EditorInfo.IME_ACTION_SEND -> "➤" to "Enviar"
            EditorInfo.IME_ACTION_NEXT -> "⇥" to "Próximo"
            EditorInfo.IME_ACTION_GO -> "→" to "Ir"
            EditorInfo.IME_ACTION_DONE -> "✓" to "Concluir"
            else -> "↵" to "Enter"
        }
    }

    /**
     * Tecla do teclado com os glifos secundários (Tipo B, estilo Unexpected
     * Keyboard) desenhados nos cantos/bordas, nas posições das direções do
     * gesto. Os glifos são pré-calculados no render (mesmo mapa do gesto) e
     * apenas desenhados aqui — sem lookup no onDraw e sem nós focáveis novos.
     */
    private inner class ShortcutKeyButton(context: Context) : Button(context) {
        var cornerGlyphs: List<Pair<Int, String>> = emptyList()
            set(value) {
                field = value
                invalidate()
            }

        private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }

        /** Clip arredondado da tecla (inset 2dp), cacheado e refeito só no resize. */
        private var cornerClipPath: Path? = null

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val inset = dp(2).toFloat()
            cornerClipPath = Path().apply {
                addRoundRect(
                    inset, inset,
                    (w - inset).coerceAtLeast(inset), (h - inset).coerceAtLeast(inset),
                    dp(VisualRadius.KEY).toFloat(), dp(VisualRadius.KEY).toFloat(),
                    Path.Direction.CW
                )
            }
        }

        fun configureCornerPaint(color: Int, sizeSp: Float) {
            cornerPaint.color = color
            cornerPaint.alpha = 165 // ~65% da cor do texto principal
            cornerPaint.textSize = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, sizeSp, resources.displayMetrics
            )
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (cornerGlyphs.isEmpty()) return
            // Glifos nunca vazam da caixa arredondada da tecla.
            val clip = cornerClipPath
            val savedState = if (clip != null) {
                val state = canvas.save()
                canvas.clipPath(clip)
                state
            } else -1
            try {
                val padX = dp(5).toFloat()
                val metrics = cornerPaint.fontMetrics
                val halfHeight = (metrics.descent - metrics.ascent) / 2f
                cornerGlyphs.forEach { (direction, glyph) ->
                    // Tecla estreita: suprime ↑/↓ em vez de espremer sobre o rótulo.
                    if (width < dp(90) && (glyph == "↑" || glyph == "↓")) return@forEach
                    // Fonte grande do app: glifos de centro mais discretos.
                    cornerPaint.alpha = if (keyFontScale >= 170 && (direction == 0 || direction == 4)) 110 else 165
                    val halfW = cornerPaint.measureText(glyph) / 2f
                    val insetX = maxOf(dp(VisualSpacing.S2).toFloat(), halfW + dp(VisualSpacing.S1).toFloat())
                    val desiredX = when (direction) {
                        1, 2, 3 -> width - padX
                        5, 6, 7 -> padX
                        else -> width / 2f
                    }
                    val x = desiredX.coerceIn(insetX, (width - insetX).coerceAtLeast(insetX))
                    val desiredCenterY = when (direction) {
                        0, 1, 7 -> dp(3).toFloat() + halfHeight
                        3, 4, 5 -> height - dp(3).toFloat() - halfHeight
                        else -> height / 2f
                    }
                    val insetY = maxOf(dp(VisualSpacing.S2).toFloat(), halfHeight + dp(VisualSpacing.S1).toFloat())
                    val centerY = desiredCenterY.coerceIn(insetY, (height - insetY).coerceAtLeast(insetY))
                    val baseline = centerY - (metrics.ascent + metrics.descent) / 2f
                    canvas.drawText(glyph, x, baseline, cornerPaint)
                }
                cornerPaint.alpha = 165
            } finally {
                if (savedState >= 0) canvas.restoreToCount(savedState)
            }
        }
    }

    // ==================== RENDERIZAÇÃO DAS TECLAS QWERTY ====================
    // A árvore das teclas só é reconstruída quando o layout/estado visual realmente muda.
    private fun renderKeyboardKeys() {
        keysContainer.removeAllViews()
        swipeKeyRects.clear()
        if (emojiPanelActive) {
            renderEmojiKeyboard()
            return
        }

        val rows = defaultKeyRowsForLayer(keyLayer)

        // Glifos curtos dos comandos atribuíveis (pré-calculados; onDraw não busca mapa).
        val assignableGlyphs = currentAssignableCommands().associate { it.id to it.glyph }
        // Espaço customizado salvo mantém o desenho que já tinha (sem setas novas).
        val spaceHasCustomLayout = !getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
            .getString(layoutProfileKey(keyLayer), "").isNullOrBlank()
        val displayRows = loadCustomKeyRows(rows)
        val (enterLabel, enterDescription) = enterActionDisplay()
        displayRows.forEach { rowKeys ->
            val defaultLayerHeight = keyHeight
            val rowHeight = ((rowKeys.maxOfOrNull {
                WorkshopKeySizePolicy.resolve(keyLayer, it, customKeyHeights, defaultLayerHeight)
            } ?: defaultLayerHeight) * workshopSizeValue("keyboard", "v") / 100f).toInt().coerceAtLeast(24)
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(rowHeight)).apply {
                    bottomMargin = dp(4)
                }
            }

            rowKeys.forEach { key ->
                // Peso único por papel (catálogo); a Oficina aplica percentuais sobre ele.
                val weight = KeyboardKeyCatalog.weightFor(key, keyLayer)
                val widthPercent = WorkshopKeySizePolicy.resolve(keyLayer, key, customKeyWidths, 100).coerceIn(50, 200)
                val adjustedWeight = weight * widthPercent / 100f * workshopSizeValue("keyboard", "h") / 100f
                val isSpecial = key in KeyboardKeyCatalog.specialKeys
                val palette = KeyboardThemeCatalog.keyPalette(keyboardTheme)
                val defaultBg = when {
                    key == "↵" -> palette.third
                    key == "⇪" -> palette.third
                    (key == "CTRL" && ctrlArmed) || (key == "FN" && fnArmed) -> palette.third
                    key == "⇧" && shiftState == 1 -> palette.first
                    keyboardTheme == "CinzaEscuro" && isSpecial -> "#26292F"
                    isSpecial -> palette.first
                    else -> palette.second
                }
                val colorGroup = if (isSpecial) "Especiais" else "Comuns"
                val normalizedKeyId = WorkshopPaletteCatalog.normalizeKeyId(key)
                val legacyUppercaseKeyId = key.uppercase(Locale.ROOT)
                val bg = customKeyColors[normalizedKeyId]
                    ?: customKeyColors[key]
                    ?: customKeyColors[legacyUppercaseKeyId]
                    ?: customKeyColors[colorGroup]
                    ?: defaultBg
                val textColor = runCatching {
                    Color.parseColor(customKeyboardTextColor.ifBlank {
                        when {
                            keyboardTheme == "CinzaEscuro" && (key == "↵" || key == "⇪") -> "#FFFFFF"
                            keyboardTheme == "CinzaEscuro" -> "#F1F3F5"
                            keyboardTheme == "Claro" || keyboardTheme == "Google" -> "#202124"
                            else -> "#FFFFFF"
                        }
                    })
                }.getOrDefault(Color.WHITE)
                val effectiveTextColor = if ((key == "CTRL" && ctrlArmed) || (key == "FN" && fnArmed)) {
                    if (keyboardTheme == "Google") Color.parseColor("#202124") else Color.WHITE
                } else {
                    textColor
                }
                val keyboardBg = runCatching {
                    Color.parseColor(customKeyboardBackground.ifBlank { palette.first })
                }.getOrDefault(Color.DKGRAY)
                keysContainer.setBackgroundColor(keyboardBg)

                val btn = ShortcutKeyButton(this).apply {
                    tag = key
                    text = when (key) {
                        "ESPAÇO" -> "Espaço"
                        "1234" -> "1 2\n3 4"
                        "SHIFT" -> "⇧"
                        "CTRL" -> "Ctrl"
                        "FN" -> "Fn"
                        "↵" -> enterLabel
                        else -> key
                    }
                    contentDescription = when (key) {
                        "↵" -> enterDescription
                        "CTRL" -> if (ctrlArmed) "Ctrl ligado" else "Ctrl"
                        "FN" -> if (fnArmed) "Fn ligado" else "Fn"
                        else -> key
                    }
                    if (key.isBlank()) {
                        visibility = View.INVISIBLE
                        isClickable = false
                        isFocusable = false
                    }
                    isAllCaps = false
                    setTextColor(effectiveTextColor)
                    val baseFontSize = when {
                        // Exceção da grade calculada: dígitos maiores na camada 4.
                        keyLayer == 4 && key in listOf("1","2","3","4","5","6","7","8","9","0") -> 24f
                        // Rótulos textuais de acesso (inclui "123" e o Enter) em tamanho único.
                        key == "ESPAÇO" || key == "?123" || key == "123" || key == "ABC" || key == "1234" || key == "!?#" || key == "↵" -> 13f
                        else -> 17f
                    }
                    textSize = baseFontSize * keyFontScale / 100f
                    typeface = VisualType.medium()
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                    // Glifos secundários do mesmo mapa do gesto (vazio sem mapa);
                    // tamanho com piso de 8sp e teto de 9sp sobre a escala do app.
                    cornerGlyphs = when (key) {
                        // Acesso nos cantos (não-editável): ?123 inf. esq., emoji inf. dir.
                        "CTRL" -> listOf(5 to "?123", 3 to "😀")
                        "FN" -> if (showAccentKey) listOf(1 to "áé") else emptyList()
                        // Setas do cursor nas 4 bordas — só no espaço padrão.
                        "ESPAÇO" -> if (spaceHasCustomLayout) {
                            UnexpectedGestureEngine.effectiveGlyphs(key, gestureShortcutOverrides)
                                .map { (direction, value) ->
                                    direction to RibbonCommandCatalog.displayGlyphForValue(value, assignableGlyphs)
                                }
                        } else {
                            listOf(6 to "←", 2 to "→", 0 to "↑", 4 to "↓")
                        }
                        else -> UnexpectedGestureEngine.effectiveGlyphs(key, gestureShortcutOverrides)
                            .map { (direction, value) ->
                                direction to RibbonCommandCatalog.displayGlyphForValue(value, assignableGlyphs)
                            }
                    }
                    configureCornerPaint(
                        effectiveTextColor,
                        (baseFontSize * keyFontScale / 100f * 0.5f).coerceIn(8f, 9f)
                    )
                    minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0
                    setPadding(0, 0, 0, 0)
                    // Aumenta a área real de toque sem alterar o tamanho visual da tecla.
                    val keyStartColor = runCatching { Color.parseColor(bg) }.getOrDefault(Color.DKGRAY)
                    val gradientOrientation = when (getSharedPreferences("teclado_config", Context.MODE_PRIVATE).getString("palette_gradient_direction", "Horizontal")) {
                        "Vertical" -> GradientDrawable.Orientation.TOP_BOTTOM
                        "Diagonal" -> GradientDrawable.Orientation.TL_BR
                        else -> GradientDrawable.Orientation.LEFT_RIGHT
                    }
                    val keyDrawable = if (paletteGradientEnabled) {
                        GradientDrawable(
                            gradientOrientation,
                            intArrayOf(
                                keyStartColor,
                                runCatching { Color.parseColor(paletteGradientEnd) }.getOrDefault(Color.BLUE)
                            )
                        )
                    } else {
                        GradientDrawable().apply { setColor(keyStartColor) }
                    }
                    val keyRadius = dp(VisualRadius.KEY).toFloat()
                    keyDrawable.cornerRadius = keyRadius
                    val outline = customPaletteComponents["Contorno das teclas"]
                    if (!outline.isNullOrBlank()) runCatching { keyDrawable.setStroke(dp(1), Color.parseColor(outline)) }
                    val normalDrawable = InsetDrawable(keyDrawable, dp(2))
                    val pressedHex = customPaletteComponents["Teclas pressionadas"]
                    background = if (!pressedHex.isNullOrBlank()) {
                        val states = android.graphics.drawable.StateListDrawable()
                        val pressed = GradientDrawable().apply { setColor(runCatching { Color.parseColor(pressedHex) }.getOrDefault(Color.BLUE)); cornerRadius = keyRadius }
                        states.addState(intArrayOf(android.R.attr.state_pressed), InsetDrawable(pressed, dp(2)))
                        states.addState(intArrayOf(), normalDrawable)
                        states
                    } else if (keyboardTheme == "CinzaEscuro") {
                        // Pressionada default do preset (custom continua vencendo acima).
                        val states = android.graphics.drawable.StateListDrawable()
                        val pressedColor = if (key == "↵" || key == "⇪") "#1D4ED8" else "#3A4048"
                        val pressed = GradientDrawable().apply { setColor(Color.parseColor(pressedColor)); cornerRadius = keyRadius }
                        states.addState(intArrayOf(android.R.attr.state_pressed), InsetDrawable(pressed, dp(2)))
                        states.addState(intArrayOf(), normalDrawable)
                        states
                    } else normalDrawable
                    elevation = 0f
                    stateListAnimator = null
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        dp((WorkshopKeySizePolicy.resolve(keyLayer, key, customKeyHeights, rowHeight) *
                            workshopSizeValue("keyboard", "v") / 100f).toInt().coerceAtLeast(24)),
                        adjustedWeight
                    ).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        setMargins(0, 0, 0, 0)
                    }
                }

                if (key == "⌫") {
                    setupBackspaceRepeat(btn)
                } else {
                    btn.isClickable = true
                    btn.isFocusable = false
                    btn.isSoundEffectsEnabled = false
                    var spacePrevX = 0f
                    var spacePrevY = 0f
                    var spaceRemainderX = 0f
                    var spaceRemainderY = 0f
                    var touchStartX = 0f
                    var touchStartY = 0f
                    var spaceGesture = false
                    val letterKey = key.length == 1 && key[0].isLetter()
                    var longPressTriggered = false
                    var touchCancelled = false
                    val longPressAction = Runnable {
                        // Fonte única: mapa do engine (+ overrides dos dois tipos);
                        // Ctrl/Fn têm popup próprio de acessos nomeados.
                        val alternatives = when (key) {
                            "CTRL" -> listOf("?123 Símbolos", "😀 Emoji")
                            "FN" -> if (showAccentKey) listOf("áé Acentos") else emptyList()
                            else -> UnexpectedGestureEngine.longPressAlternativesFor(
                                key, gestureShortcutOverrides, longPressShortcutOverrides
                            )
                        }
                        if (alternatives.isNotEmpty()) {
                            longPressTriggered = true
                            when (gesturePopupStyle) {
                                "roda" -> showAlternativeWheel(btn, alternatives)
                                "grade" -> showAlternativeGrid(btn, alternatives)
                                else -> showAlternativeStrip(btn, alternatives)
                            }
                        }
                    }
                    if (letterKey) btn.post {
                        val loc = IntArray(2)
                        btn.getLocationOnScreen(loc)
                        swipeKeyRects[key.lowercase()] = RectF(loc[0].toFloat(),loc[1].toFloat(),(loc[0]+btn.width).toFloat(),(loc[1]+btn.height).toFloat())
                    }
                    btn.setOnTouchListener { v, event ->
                        val slop = dp(10).toFloat()
                        val cursorStepPx = dp(workshopGestureValue("cursor_step_dp"))
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                v.isPressed = true
                                playKeyFeedback(v)
                                touchCancelled = false
                                longPressTriggered = false
                                touchStartX = event.rawX
                                touchStartY = event.rawY
                                if (letterKey || key == "CTRL" || key == "FN" ||
                                    UnexpectedGestureEngine.hasAlternatives(key) ||
                                    gestureShortcutOverrides.containsKey(key.lowercase()) ||
                                    longPressShortcutOverrides.containsKey(key.lowercase())
                                ) {
                                    repeatHandler.postDelayed(longPressAction, workshopGestureValue("long_press_ms").toLong())
                                }
                                if (key == "ESPAÇO") {
                                    spacePrevX = event.rawX; spacePrevY = event.rawY
                                    spaceRemainderX = 0f; spaceRemainderY = 0f
                                    spaceGesture = false
                                }
                                if (key.length == 1 || key == "CTRL" || key == "FN") { swipePath.clear(); swipePath.add(PointF(event.rawX,event.rawY)) }
                                true
                            }
                            MotionEvent.ACTION_MOVE -> {
                                if (longPressTriggered) {
                                    if (activeGridPopup != null) {
                                        return@setOnTouchListener true
                                    } else if (activeWheelView != null) {
                                        updateWheelSelection(event.rawX, event.rawY)
                                    } else {
                                        updateAlternativeSelection(event.rawX, event.rawY)
                                    }
                                    return@setOnTouchListener true
                                }
                                if (kotlin.math.hypot((event.rawX - touchStartX).toDouble(), (event.rawY - touchStartY).toDouble()) > dp(12)) repeatHandler.removeCallbacks(longPressAction)
                                if (key == "ESPAÇO") {
                                    // Arraste nas 4 direções: eixo dominante por trecho,
                                    // mesmo passo configurável do cursor horizontal.
                                    val segmentDx = event.rawX - spacePrevX
                                    val segmentDy = event.rawY - spacePrevY
                                    spacePrevX = event.rawX
                                    spacePrevY = event.rawY
                                    if (segmentDx != 0f || segmentDy != 0f) {
                                        val result = WorkshopGesturePolicy.cursorSteps(
                                            segmentDx, segmentDy,
                                            spaceRemainderX, spaceRemainderY,
                                            cursorStepPx.toFloat()
                                        )
                                        spaceRemainderX = result.remainderX
                                        spaceRemainderY = result.remainderY
                                        if (result.rightSteps != 0 || result.downSteps != 0) {
                                            spaceGesture = true
                                            v.isPressed = false
                                            repeat(kotlin.math.abs(result.rightSteps)) {
                                                sendDownUpKeyEvents(
                                                    if (result.rightSteps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
                                                )
                                            }
                                            repeat(kotlin.math.abs(result.downSteps)) {
                                                sendDownUpKeyEvents(
                                                    if (result.downSteps > 0) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP
                                                )
                                            }
                                        }
                                    }
                                }
                                if (key.length == 1 || key == "CTRL" || key == "FN") {
                                    val last = swipePath.lastOrNull()
                                    if (last == null || kotlin.math.hypot((event.rawX-last.x).toDouble(),(event.rawY-last.y).toDouble()) > dp(12)) swipePath.add(PointF(event.rawX,event.rawY))
                                }
                                val inside = event.x >= -slop && event.x <= v.width + slop && event.y >= -slop && event.y <= v.height + slop
                                if (!inside) { v.isPressed = false; touchCancelled = true }
                                true
                            }
                            MotionEvent.ACTION_UP -> {
                                repeatHandler.removeCallbacks(longPressAction)
                                if (longPressTriggered && activeGridPopup != null) {
                                    // Grade em tela inteira: soltar não escolhe;
                                    // a escolha é tocando na casa.
                                    v.isPressed = false
                                    swipePath.clear()
                                    return@setOnTouchListener true
                                }
                                if (longPressTriggered && activeWheelView != null) {
                                    val selectedWheel = activeWheelSelected
                                    val wheelOuterValues = activeWheelOuterValues
                                    val wheelMiddleValues = activeWheelMiddleValues
                                    val wheelInnerValues = activeWheelInnerValues
                                    val wheelEditKey = activeAlternativeEditKey ?: key
                                    dismissAlternativeStrip()
                                    when {
                                        selectedWheel == WorkshopGesturePolicy.WHEEL_CENTER_EDIT ->
                                            openShortcutEditorActivity(wheelEditKey)
                                        selectedWheel in 0..11 ->
                                            executeWheelValue(wheelInnerValues.getOrNull(selectedWheel), wheelEditKey)
                                        selectedWheel in 100..123 ->
                                            executeWheelValue(wheelMiddleValues.getOrNull(selectedWheel - 100), wheelEditKey)
                                        selectedWheel in 200..235 ->
                                            executeWheelValue(wheelOuterValues.getOrNull(selectedWheel - 200), wheelEditKey)
                                        else -> Unit // fora da roda/fatia vazia: cancela sem digitar
                                    }
                                    v.isPressed = false
                                    swipePath.clear()
                                    return@setOnTouchListener true
                                }
                                if (longPressTriggered) {
                                    val editIndex = activeAlternativeValues.lastIndex.takeIf { it >= 0 }
                                    if (activeAlternativeEditKey != null && editIndex != null && UnexpectedGestureEngine.isEditPopupIndex(activeAlternativeIndex, activeAlternativeValues.size)) {
                                        val editKey = activeAlternativeEditKey ?: key
                                        dismissAlternativeStrip()
                                        openShortcutEditorActivity(editKey)
                                    } else {
                                        val chosen = activeAlternativeValues.getOrNull(activeAlternativeIndex)
                                            ?: activeAlternativeValues.firstOrNull()
                                        dismissAlternativeStrip()
                                        val resolvedChosen = chosen?.let { RibbonCommandCatalog.resolveShortcutValue(it) }
                                        if ((key == "CTRL" && (chosen == "?123 Símbolos" || chosen == "😀 Emoji")) ||
                                            (key == "FN" && chosen == "áé Acentos")
                                        ) {
                                            val accessDirection = when (chosen) {
                                                "?123 Símbolos" -> 5
                                                "😀 Emoji" -> 3
                                                else -> 1
                                            }
                                            executeCtrlFnCornerAction(key, accessDirection)
                                        } else if (resolvedChosen is RibbonCommandCatalog.ShortcutValue.Key) {
                                            sendDownUpKeyEvents(resolvedChosen.keyCode)
                                        } else if (resolvedChosen is RibbonCommandCatalog.ShortcutValue.Comando) {
                                            executeAssignableCommand(resolvedChosen.id)
                                        } else if (!chosen.isNullOrBlank()) {
                                            commitTypedText(chosen)
                                            updateSuggestions()
                                        }
                                    }
                                    v.isPressed = false
                                    swipePath.clear()
                                    return@setOnTouchListener true
                                }
                                if (key == "CTRL" || key == "FN") {
                                    // Deslize pro canto = acesso; toque curto = alterna o modificador.
                                    var handledByCorner = false
                                    val firstPoint = swipePath.firstOrNull()
                                    val lastPoint = swipePath.lastOrNull()
                                    if (firstPoint != null && lastPoint != null) {
                                        val dx = lastPoint.x - firstPoint.x
                                        val dy = lastPoint.y - firstPoint.y
                                        if (kotlin.math.hypot(dx.toDouble(), dy.toDouble()) >= dp(24)) {
                                            val direction = UnexpectedGestureEngine.directionOf(dx, dy)
                                            val isAccessCorner = (key == "CTRL" && (direction == 5 || direction == 3)) ||
                                                (key == "FN" && direction == 1 && showAccentKey)
                                            if (isAccessCorner) {
                                                executeCtrlFnCornerAction(key, direction)
                                                handledByCorner = true
                                            }
                                        }
                                    }
                                    if (!handledByCorner) onKeyTap(key)
                                    v.isPressed = false
                                    swipePath.clear()
                                    return@setOnTouchListener true
                                }
                                if (key == "ESPAÇO" && spaceGesture) {
                                    v.isPressed = false
                                    return@setOnTouchListener true
                                }
                                val path = swipePath.toList()
                                val distance = path.zipWithNext().sumOf { kotlin.math.hypot((it.second.x-it.first.x).toDouble(),(it.second.y-it.first.y).toDouble()) }
                                val swiped = letterKey && keyLayer == 0 && path.size >= 4 &&
                                    distance > dp(workshopGestureValue("swipe_distance_dp"))
                                val directionalAlternative = if (key.length == 1 && path.size >= 2 && !swiped) {
                                    val first = path.first()
                                    val last = path.last()
                                    // 8 direções: override do dono (verbatim) vence o
                                    // padrão; sem override, Q-dir5/A-dir6 valem Esc/Tab.
                                    val gestureDirection = UnexpectedGestureEngine.directionOf(
                                        last.x - first.x, last.y - first.y
                                    )
                                    val specialCode = if (
                                        UnexpectedGestureEngine.customGlyphFor(key, gestureDirection, gestureShortcutOverrides) == null
                                    ) {
                                        UnexpectedGestureEngine.specialDirectionKeyCode(key, gestureDirection)
                                    } else {
                                        null
                                    }
                                    if (specialCode != null) {
                                        RibbonCommandCatalog.encodeKeyValue(specialCode)
                                    } else {
                                        UnexpectedGestureEngine.resolveGestureValue(
                                            key, first.x, first.y, last.x, last.y, dp(24).toFloat(),
                                            gestureShortcutOverrides, uppercaseResult = shiftState > 0
                                        )
                                    }
                                } else null
                                v.isPressed = false
                                if (directionalAlternative != null) {
                                    val resolvedDirection = RibbonCommandCatalog.resolveShortcutValue(directionalAlternative)
                                    if (resolvedDirection is RibbonCommandCatalog.ShortcutValue.Key) {
                                        // Esc/Tab impressos: tecla especial, nunca texto.
                                        sendDownUpKeyEvents(resolvedDirection.keyCode)
                                    } else if (resolvedDirection is RibbonCommandCatalog.ShortcutValue.Comando) {
                                        // Comando atribuído: executa, não digita nada.
                                        executeAssignableCommand(resolvedDirection.id)
                                    } else {
                                        commitTypedText(directionalAlternative)
                                        shiftState = 0
                                        renderKeyboardKeys()
                                        updateSuggestions()
                                    }
                                } else if (swiped) {
                                    val word = decodeSwipePath(path)
                                    if (word.length >= 2) {
                                        commitTypedText(if (shiftState > 0) word.replaceFirstChar { it.uppercase() } else word)
                                        commitText(" ")
                                        shiftState = 0
                                        renderKeyboardKeys()
                                        updateSuggestions()
                                    } else onKeyTap(key)
                                } else {
                                    val inside = event.x >= -slop && event.x <= v.width + slop && event.y >= -slop && event.y <= v.height + slop
                                    if (!touchCancelled && inside) onKeyTap(key)
                                }
                                swipePath.clear()
                                true
                            }
                            MotionEvent.ACTION_CANCEL -> { repeatHandler.removeCallbacks(longPressAction); v.isPressed = false; swipePath.clear(); touchCancelled = true; true }
                            else -> true
                        }
                    }
                }
                rowLayout.addView(btn)
            }
            keysContainer.addView(rowLayout)
        }
    }

    /**
     * Descompacta e publica o Unicode em lotes. A primeira página aparece assim
     * que o primeiro lote chega; o restante continua sendo carregado em segundo plano.
     */
    private fun ensureUnicodeCatalogLoaded() {
        if (unicodeCatalogEntries.isNotEmpty() || unicodeCatalogLoading) return
        unicodeCatalogLoading = true
        unicodeCatalogError = null
        unicodeCatalogEntries.clear()
        unicodeBlockGroups = emptyList()
        unicodeScriptGroups = emptyList()
        unicodeBlockCategories = emptyList()
        unicodeScriptCategories = emptyList()

        // Todo o trabalho pesado (descompactação, parsing e agrupamentos) ocorre
        // no worker. Publicar cada lote no Main thread fazia a UI ficar ocupada
        // concatenando/sortendo centenas de milhares de itens antes de desenhar.
        thread(name = "teclado-unicode-catalogo", isDaemon = true) {
            val result = runCatching {
                val entries = ArrayList<UnicodeCharacterCatalog.Entry>(320_000)
                // O AAPT descompacta assets .gz ao montar o APK e tira o .gz do
                // nome: dentro do APK o catálogo é unicode-18.0.tsv (TSV puro).
                // O fallback .gz cobre ambientes sem AAPT (testes locais).
                val catalogStream = try {
                    assets.open("unicode/unicode-18.0.tsv")
                } catch (notFound: java.io.FileNotFoundException) {
                    assets.open("unicode/unicode-18.0.tsv.gz")
                }
                catalogStream.use { input ->
                    // Sem os nomes residentes: são 310 mil registros e o processo
                    // do IME tem heap limitado.
                    UnicodeCharacterCatalog.loadBatches(input, 8192, retainNames = false) { batch, _ ->
                        if (batch.isNotEmpty()) entries.addAll(batch)
                    }
                }
                val blocks = UnicodeCharacterCatalog.groupCounts(entries, byScript = false)
                val scripts = UnicodeCharacterCatalog.groupCounts(entries, byScript = true)
                Triple(entries, blocks, scripts)
            }

            Handler(Looper.getMainLooper()).post {
                result.onSuccess { (entries, blocks, scripts) ->
                    unicodeCatalogEntries.addAll(entries)
                    unicodeBlockCategories = blocks
                    unicodeScriptCategories = scripts
                    unicodeBlockGroups = blocks.map { it.name }
                    unicodeScriptGroups = scripts.map { it.name }
                    // Abre Símbolos em uma categoria Unicode real, sem atropelar uma
                    // categoria antiga que a pessoa já tenha escolhido antes do fim da carga.
                    if (characterCollection == "Símbolos" && symbolCategoryGroup != "Antigas" &&
                        (selectedCharacterCategory !in unicodeBlockGroups.map { "Unicode • $it" } &&
                         selectedCharacterCategory !in unicodeScriptGroups.map { "Escrita • $it" })) {
                        selectedCharacterCategory = when {
                            unicodeBlockGroups.contains("Basic Latin") -> "Unicode • Basic Latin"
                            unicodeBlockGroups.isNotEmpty() -> "Unicode • ${unicodeBlockGroups.first()}"
                            else -> selectedCharacterCategory
                        }
                        lastSymbolCategory = selectedCharacterCategory
                        symbolCategoryGroup = "Unicode"
                    }
                    unicodeCatalogLoading = false
                    if (emojiPanelActive && characterCollection in setOf("Unicode", "Símbolos")) renderKeyboardKeys()
                }.onFailure { error ->
                    unicodeCatalogLoading = false
                    android.util.Log.e("TecladoUnicode", "Falha ao carregar catálogo Unicode", error)
                    unicodeCatalogError = error.javaClass.simpleName +
                        (error.message?.let { ": $it" } ?: "")
                    if (emojiPanelActive && characterCollection in setOf("Unicode", "Símbolos")) renderKeyboardKeys()
                }
            }
        }
    }

    /** Grava os favoritos de caracteres; retorna true somente se a escrita foi confirmada. */
    private fun persistFavoriteCharacters(): Boolean =
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
            .putStringSet(
                "favorite_characters_v1",
                KeyboardCharacterCatalog.encodeFavoriteCharacters(favoriteCharacters)
            ).commit()

    /**
     * Carrega os atalhos das direções: lê o v2 atual e o v1 legado de cantos
     * (convertido p/ direções), mescla com prioridade ao v2 e, havendo legado,
     * grava o v2 com commit() antes de apagar a chave antiga.
     */
    private fun loadGestureShortcutOverrides(prefs: android.content.SharedPreferences) {
        val legacy = UnexpectedGestureEngine.decodeCornerOverrides(
            prefs.getStringSet("workshop_corner_shortcuts_v1", emptySet())
        )
        val current = UnexpectedGestureEngine.decodeDirectionOverrides(
            prefs.getStringSet("workshop_gesture_shortcuts_v1", emptySet())
        )
        val merged = mutableMapOf<String, MutableList<String>>()
        UnexpectedGestureEngine.migrateCornerOverrides(legacy).forEach { (key, dirs) ->
            merged[key] = dirs.toMutableList()
        }
        current.forEach { (key, dirs) ->
            val target = merged.getOrPut(key) { MutableList(UnexpectedGestureEngine.DIRECTION_COUNT) { "" } }
            dirs.forEachIndexed { direction, text ->
                if (text.isNotBlank()) target[direction] = text
            }
        }
        gestureShortcutOverrides.clear()
        gestureShortcutOverrides.putAll(merged)
        if (legacy.isNotEmpty()) {
            val saved = prefs.edit()
                .putStringSet(
                    "workshop_gesture_shortcuts_v1",
                    UnexpectedGestureEngine.encodeDirectionOverrides(merged)
                ).commit()
            if (saved) prefs.edit().remove("workshop_corner_shortcuts_v1").apply()
        }
    }

    /** Persiste os atalhos das direções; true somente se a escrita foi confirmada. */
    private fun persistGestureShortcuts(): Boolean =
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
            .putStringSet(
                "workshop_gesture_shortcuts_v1",
                UnexpectedGestureEngine.encodeDirectionOverrides(gestureShortcutOverrides)
            ).commit()

    private fun loadLongPressShortcutOverrides(prefs: android.content.SharedPreferences) {
        longPressShortcutOverrides.clear()
        longPressShortcutOverrides.putAll(
            UnexpectedGestureEngine.decodeLongPressOverrides(
                prefs.getStringSet("workshop_longpress_alternatives_v1", emptySet())
            ).mapValues { it.value.toMutableList() }
        )
    }

    private fun loadWheelShortcutOverrides(prefs: android.content.SharedPreferences) {
        wheelShortcutOverrides.clear()
        wheelShortcutOverrides.putAll(
            UnexpectedGestureEngine.decodeWheelOverrides(
                prefs.getStringSet("workshop_wheel_overrides_v1", emptySet())
            ).mapValues { it.value.toMutableList() }
        )
    }

    /** Persiste as listas do long-press; true somente se a escrita foi confirmada. */
    private fun persistLongPressShortcuts(): Boolean =
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
            .putStringSet(
                "workshop_longpress_alternatives_v1",
                UnexpectedGestureEngine.encodeLongPressOverrides(longPressShortcutOverrides)
            ).commit()

    private val cachedIconTypefaces = mutableMapOf<String, android.graphics.Typeface?>()

    /** Fonte de ícones da biblioteca, embutida no APK (assets/fonts). */
    private fun iconTypeface(library: String): android.graphics.Typeface? {
        if (library !in cachedIconTypefaces) {
            val file = when (library) {
                "Simple" -> "fonts/Fonte Simple Icons.ttf"
                "Remix" -> "fonts/Fonte Remix Icons.ttf"
                "Font Awesome" -> "fonts/Fonte Font Awesome.ttf"
                "Lucide" -> "fonts/Fonte Lucide.ttf"
                "Iconoir" -> "fonts/Fonte Iconoir.ttf"
                "Tabler" -> "fonts/Fonte Tabler.ttf"
                "Phosphor" -> "fonts/Fonte Phosphor.ttf"
                "Heroicons outline" -> "fonts/Fonte Heroicons Outline.ttf"
                "Heroicons solid" -> "fonts/Fonte Heroicons Solid.ttf"
                "Fluent" -> "fonts/Fonte Fluent.ttf"
                "Material" -> "fonts/Fonte Material.ttf"
                else -> "fonts/Fonte Bootstrap Icons.ttf"
            }
            cachedIconTypefaces[library] = runCatching {
                android.graphics.Typeface.createFromAsset(assets, file)
            }.getOrNull()
        }
        return cachedIconTypefaces[library]
    }

    private fun renderEmojiKeyboard() {
        keysContainer.removeAllViews()
        // A biblioteca acompanha o tema atualmente selecionado no teclado.
        val panelPalette = when (keyboardTheme) {
            "Google" -> Triple("#D3D9E3", "#FFFFFF", "#AECBFA")
            "Claro" -> Triple("#E5E7EB", "#FFFFFF", "#2563EB")
            "CinzaEscuro" -> Triple("#202226", "#2E3238", "#2563EB")
            "Azul" -> Triple("#172554", "#1E40AF", "#38BDF8")
            "Roxo" -> Triple("#2E1065", "#4C1D95", "#A78BFA")
            else -> Triple("#0D0D10", "#2C2C34", "#2563EB")
        }
        val panelTextColor = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#F1F3F5")
            keyboardTheme == "Claro" || keyboardTheme == "Google" -> Color.parseColor("#202124")
            else -> Color.WHITE
        }
        val panelMutedTextColor = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#A7AEBA")
            keyboardTheme == "Claro" || keyboardTheme == "Google" -> Color.parseColor("#5F6368")
            else -> Color.LTGRAY
        }
        keysContainer.setBackgroundColor(Color.parseColor(panelPalette.first))
        // A biblioteca fica cerca de um dedo mais alta que a área normal das teclas.
        // As barras funcionais externas são ocultadas enquanto o painel de caracteres está aberto.
        tabsScroll.visibility = View.GONE
        toolsScroll.visibility = View.GONE
        if (::ctxScroll.isInitialized) ctxScroll.visibility = View.GONE
        if (::candidateScroll.isInitialized) candidateScroll.visibility = View.GONE
        // Painel em tela inteira útil: desconta barra de status e navegação
        // do Android, para ver muitas fileiras de caracteres de uma vez.
        fun systemBarHeight(name: String): Int {
            val id = resources.getIdentifier(name, "dimen", "android")
            return if (id > 0) resources.getDimensionPixelSize(id) else 0
        }
        val panelHeight = (resources.displayMetrics.heightPixels -
            systemBarHeight("status_bar_height") -
            systemBarHeight("navigation_bar_height"))
            .coerceAtLeast(dp(keyHeight * 5 + 64))
        keysContainer.layoutParams = (keysContainer.layoutParams as? LinearLayout.LayoutParams
            ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)).apply {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            height = panelHeight
            weight = 0f
        }
        // Barra fixa do painel: ABC, espaço, apagar (segurar repete) e enter,
        // visível em todas as coleções, inclusive na lista de categorias.
        fun closeCharacterPanel() {
            emojiPanelActive = false
            symbolCategoryBrowserOpen = false
            symbolCategoryInitial = ""
            symbolCategorySearchOpen = false
            tabsScroll.visibility = View.VISIBLE
            toolsScroll.visibility = View.VISIBLE
            if (::ctxScroll.isInitialized) ctxScroll.visibility = View.VISIBLE
            keysContainer.layoutParams = (keysContainer.layoutParams as? LinearLayout.LayoutParams
                ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)).apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                weight = 0f
            }
            keyLayer = 0
            renderKeyboardKeys()
            updateSuggestions()
        }
        fun addPanelBottomBar() {
            val bottomRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(3), dp(3), dp(3), dp(4))
                setBackgroundColor(Color.parseColor(panelPalette.first))
            }
            fun panelKey(label: String, weight: Float, description: String, action: () -> Unit): Button =
                makeBarBtn(label, panelPalette.second, panelTextColor, action).apply {
                    textSize = 13f
                    contentDescription = description
                    layoutParams = LinearLayout.LayoutParams(0, dp(42), weight).apply {
                        setMargins(dp(1), 0, dp(1), 0)
                    }
                }
            bottomRow.addView(panelKey("ABC", 1f, "Voltar ao teclado") { closeCharacterPanel() })
            bottomRow.addView(panelKey("espaço", 2.2f, "Espaço") { commitText(" ") })
            val backspace = panelKey("⌫", 1f, "Apagar") {}
            setupBackspaceRepeat(backspace)
            bottomRow.addView(backspace)
            val (enterLabel, enterDescription) = enterActionDisplay()
            bottomRow.addView(panelKey(enterLabel, 1f, enterDescription) { handleEnterKey() })
            keysContainer.addView(bottomRow)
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
            // ESCRITAS E ALFABETOS HISTÓRICOS
                        "Egípcios — hieróglifos" to """𓀀 𓀁 𓀂 𓀃 𓀄 𓀅 𓀆 𓀇 𓀈 𓀉 𓀊 𓀋 𓀌 𓀍 𓀎 𓀏 𓀐 𓀑 𓀒 𓀓 𓀔 𓀕 𓀖 𓀗 𓀘 𓀙 𓀚 𓀛 𓀜 𓀝 𓀞 𓀟 𓀠 𓀡 𓀢 𓀣 𓀤 𓀥 𓀦 𓀧 𓀨 𓀩 𓀪 𓀫 𓀬 𓀭 𓀮 𓀯 𓀰 𓀱 𓀲 𓀳 𓀴 𓀵 𓀶 𓀷 𓀸 𓀹 𓀺 𓀻 𓀼 𓀽 𓀾 𓀿 𓁀 𓁁 𓁂 𓁃 𓁄 𓁅 𓁆 𓁇 𓁈 𓁉 𓁊 𓁋 𓁌 𓁍 𓁎 𓁏 𓁐 𓁑 𓁒 𓁓 𓁔 𓁕 𓁖 𓁗 𓁘 𓁙 𓁚 𓁛 𓁜 𓁝 𓁞 𓁟 𓁠 𓁡 𓁢 𓁣 𓁤 𓁥 𓁦 𓁧 𓁨 𓁩 𓁪 𓁫 𓁬 𓁭 𓁮 𓁯 𓁰 𓁱 𓁲 𓁳 𓁴 𓁵 𓁶 𓁷 𓁸 𓁹 𓁺 𓁻 𓁼 𓁽 𓁾 𓁿 𓂀 𓂁 𓂂 𓂃 𓂄 𓂅 𓂆 𓂇 𓂈 𓂉 𓂊 𓂋 𓂌 𓂍 𓂎 𓂏 𓂐 𓂑 𓂒 𓂓 𓂔 𓂕 𓂖 𓂗 𓂘 𓂙 𓂚 𓂛 𓂜 𓂝 𓂞 𓂟 𓂠 𓂡 𓂢 𓂣 𓂤 𓂥 𓂦 𓂧 𓂨 𓂩 𓂪 𓂫 𓂬 𓂭 𓂮 𓂯 𓂰 𓂱 𓂲 𓂳 𓂴 𓂵 𓂶 𓂷 𓂸 𓂹 𓂺 𓂻 𓂼 𓂽 𓂾 𓂿 𓃀 𓃁 𓃂 𓃃 𓃄 𓃅 𓃆 𓃇 𓃈 𓃉 𓃊 𓃋 𓃌 𓃍 𓃎 𓃏 𓃐 𓃑 𓃒 𓃓 𓃔 𓃕 𓃖 𓃗 𓃘 𓃙 𓃚 𓃛 𓃜 𓃝 𓃞 𓃟 𓃠 𓃡 𓃢 𓃣 𓃤 𓃥 𓃦 𓃧 𓃨 𓃩 𓃪 𓃫 𓃬 𓃭 𓃮 𓃯 𓃰 𓃱 𓃲 𓃳 𓃴 𓃵 𓃶 𓃷 𓃸 𓃹 𓃺 𓃻 𓃼 𓃽 𓃾 𓃿 𓄀 𓄁 𓄂 𓄃 𓄄 𓄅 𓄆 𓄇 𓄈 𓄉 𓄊 𓄋 𓄌 𓄍 𓄎 𓄏 𓄐 𓄑 𓄒 𓄓 𓄔 𓄕 𓄖 𓄗 𓄘 𓄙 𓄚 𓄛 𓄜 𓄝 𓄞 𓄟 𓄠 𓄡 𓄢 𓄣 𓄤 𓄥 𓄦 𓄧 𓄨 𓄩 𓄪 𓄫 𓄬 𓄭 𓄮 𓄯 𓄰 𓄱 𓄲 𓄳 𓄴 𓄵 𓄶 𓄷 𓄸 𓄹 𓄺 𓄻 𓄼 𓄽 𓄾 𓄿 𓅀 𓅁 𓅂 𓅃 𓅄 𓅅 𓅆 𓅇 𓅈 𓅉 𓅊 𓅋 𓅌 𓅍 𓅎 𓅏 𓅐 𓅑 𓅒 𓅓 𓅔 𓅕 𓅖 𓅗 𓅘 𓅙 𓅚 𓅛 𓅜 𓅝 𓅞 𓅟 𓅠 𓅡 𓅢 𓅣 𓅤 𓅥 𓅦 𓅧 𓅨 𓅩 𓅪 𓅫 𓅬 𓅭 𓅮 𓅯 𓅰 𓅱 𓅲 𓅳 𓅴 𓅵 𓅶 𓅷 𓅸 𓅹 𓅺 𓅻 𓅼 𓅽 𓅾 𓅿 𓆀 𓆁 𓆂 𓆃 𓆄 𓆅 𓆆 𓆇 𓆈 𓆉 𓆊 𓆋 𓆌 𓆍 𓆎 𓆏 𓆐 𓆑 𓆒 𓆓 𓆔 𓆕 𓆖 𓆗 𓆘 𓆙 𓆚 𓆛 𓆜 𓆝 𓆞 𓆟 𓆠 𓆡 𓆢 𓆣 𓆤 𓆥 𓆦 𓆧 𓆨 𓆩 𓆪 𓆫 𓆬 𓆭 𓆮 𓆯 𓆰 𓆱 𓆲 𓆳 𓆴 𓆵 𓆶 𓆷 𓆸 𓆹 𓆺 𓆻 𓆼 𓆽 𓆾 𓆿 𓇀 𓇁 𓇂 𓇃 𓇄 𓇅 𓇆 𓇇 𓇈 𓇉 𓇊 𓇋 𓇌 𓇍 𓇎 𓇏 𓇐 𓇑 𓇒 𓇓 𓇔 𓇕 𓇖 𓇗 𓇘 𓇙 𓇚 𓇛 𓇜 𓇝 𓇞 𓇟 𓇠 𓇡 𓇢 𓇣 𓇤 𓇥 𓇦 𓇧 𓇨 𓇩 𓇪 𓇫 𓇬 𓇭 𓇮 𓇯 𓇰 𓇱 𓇲 𓇳 𓇴 𓇵 𓇶 𓇷 𓇸 𓇹 𓇺 𓇻 𓇼 𓇽 𓇾 𓇿 𓈀 𓈁 𓈂 𓈃 𓈄 𓈅 𓈆 𓈇 𓈈 𓈉 𓈊 𓈋 𓈌 𓈍 𓈎 𓈏 𓈐 𓈑 𓈒 𓈓 𓈔 𓈕 𓈖 𓈗 𓈘 𓈙 𓈚 𓈛 𓈜 𓈝 𓈞 𓈟 𓈠 𓈡 𓈢 𓈣 𓈤 𓈥 𓈦 𓈧 𓈨 𓈩 𓈪 𓈫 𓈬 𓈭 𓈮 𓈯 𓈰 𓈱 𓈲 𓈳 𓈴 𓈵 𓈶 𓈷 𓈸 𓈹 𓈺 𓈻 𓈼 𓈽 𓈾 𓈿 𓉀 𓉁 𓉂 𓉃 𓉄 𓉅 𓉆 𓉇 𓉈 𓉉 𓉊 𓉋 𓉌 𓉍 𓉎 𓉏 𓉐 𓉑 𓉒 𓉓 𓉔 𓉕 𓉖 𓉗 𓉘 𓉙 𓉚 𓉛 𓉜 𓉝 𓉞 𓉟 𓉠 𓉡 𓉢 𓉣 𓉤 𓉥 𓉦 𓉧 𓉨 𓉩 𓉪 𓉫 𓉬 𓉭 𓉮 𓉯 𓉰 𓉱 𓉲 𓉳 𓉴 𓉵 𓉶 𓉷 𓉸 𓉹 𓉺 𓉻 𓉼 𓉽 𓉾 𓉿 𓊀 𓊁 𓊂 𓊃 𓊄 𓊅 𓊆 𓊇 𓊈 𓊉 𓊊 𓊋 𓊌 𓊍 𓊎 𓊏 𓊐 𓊑 𓊒 𓊓 𓊔 𓊕 𓊖 𓊗 𓊘 𓊙 𓊚 𓊛 𓊜 𓊝 𓊞 𓊟 𓊠 𓊡 𓊢 𓊣 𓊤 𓊥 𓊦 𓊧 𓊨 𓊩 𓊪 𓊫 𓊬 𓊭 𓊮 𓊯 𓊰 𓊱 𓊲 𓊳 𓊴 𓊵 𓊶 𓊷 𓊸 𓊹 𓊺 𓊻 𓊼 𓊽 𓊾 𓊿 𓋀 𓋁 𓋂 𓋃 𓋄 𓋅 𓋆 𓋇 𓋈 𓋉 𓋊 𓋋 𓋌 𓋍 𓋎 𓋏 𓋐 𓋑 𓋒 𓋓 𓋔 𓋕 𓋖 𓋗 𓋘 𓋙 𓋚 𓋛 𓋜 𓋝 𓋞 𓋟 𓋠 𓋡 𓋢 𓋣 𓋤 𓋥 𓋦 𓋧 𓋨 𓋩 𓋪 𓋫 𓋬 𓋭 𓋮 𓋯 𓋰 𓋱 𓋲 𓋳 𓋴 𓋵 𓋶 𓋷 𓋸 𓋹 𓋺 𓋻 𓋼 𓋽 𓋾 𓋿 𓌀 𓌁 𓌂 𓌃 𓌄 𓌅 𓌆 𓌇 𓌈 𓌉 𓌊 𓌋 𓌌 𓌍 𓌎 𓌏 𓌐 𓌑 𓌒 𓌓 𓌔 𓌕 𓌖 𓌗 𓌘 𓌙 𓌚 𓌛 𓌜 𓌝 𓌞 𓌟 𓌠 𓌡 𓌢 𓌣 𓌤 𓌥 𓌦 𓌧 𓌨 𓌩 𓌪 𓌫 𓌬 𓌭 𓌮 𓌯 𓌰 𓌱 𓌲 𓌳 𓌴 𓌵 𓌶 𓌷 𓌸 𓌹 𓌺 𓌻 𓌼 𓌽 𓌾 𓌿 𓍀 𓍁 𓍂 𓍃 𓍄 𓍅 𓍆 𓍇 𓍈 𓍉 𓍊 𓍋 𓍌 𓍍 𓍎 𓍏 𓍐 𓍑 𓍒 𓍓 𓍔 𓍕 𓍖 𓍗 𓍘 𓍙 𓍚 𓍛 𓍜 𓍝 𓍞 𓍟 𓍠 𓍡 𓍢 𓍣 𓍤 𓍥 𓍦 𓍧 𓍨 𓍩 𓍪 𓍫 𓍬 𓍭 𓍮 𓍯 𓍰 𓍱 𓍲 𓍳 𓍴 𓍵 𓍶 𓍷 𓍸 𓍹 𓍺 𓍻 𓍼 𓍽 𓍾 𓍿 𓎀 𓎁 𓎂 𓎃 𓎄 𓎅 𓎆 𓎇 𓎈 𓎉 𓎊 𓎋 𓎌 𓎍 𓎎 𓎏 𓎐 𓎑 𓎒 𓎓 𓎔 𓎕 𓎖 𓎗 𓎘 𓎙 𓎚 𓎛 𓎜 𓎝 𓎞 𓎟 𓎠 𓎡 𓎢 𓎣 𓎤 𓎥 𓎦 𓎧 𓎨 𓎩 𓎪 𓎫 𓎬 𓎭 𓎮 𓎯 𓎰 𓎱 𓎲 𓎳 𓎴 𓎵 𓎶 𓎷 𓎸 𓎹 𓎺 𓎻 𓎼 𓎽 𓎾 𓎿 𓏀 𓏁 𓏂 𓏃 𓏄 𓏅 𓏆 𓏇 𓏈 𓏉 𓏊 𓏋 𓏌 𓏍 𓏎 𓏏 𓏐 𓏑 𓏒 𓏓 𓏔 𓏕 𓏖 𓏗 𓏘 𓏙 𓏚 𓏛 𓏜 𓏝 𓏞 𓏟 𓏠 𓏡 𓏢 𓏣 𓏤 𓏥 𓏦 𓏧 𓏨 𓏩 𓏪 𓏫 𓏬 𓏭 𓏮 𓏯 𓏰 𓏱 𓏲 𓏳 𓏴 𓏵 𓏶 𓏷 𓏸 𓏹 𓏺 𓏻 𓏼 𓏽 𓏾 𓏿 𓐀 𓐁 𓐂 𓐃 𓐄 𓐅 𓐆 𓐇 𓐈 𓐉 𓐊 𓐋 𓐌 𓐍 𓐎 𓐏 𓐐 𓐑 𓐒 𓐓 𓐔 𓐕 𓐖 𓐗 𓐘 𓐙 𓐚 𓐛 𓐜 𓐝 𓐞 𓐟 𓐠 𓐡 𓐢 𓐣 𓐤 𓐥 𓐦 𓐧 𓐨 𓐩 𓐪 𓐫 𓐬 𓐭 𓐮 𓐯""",
                        "Egípcios — extensão A" to buildString { for (codePoint in 78944..82943) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
                        "Cuneiformes — bloco Unicode" to buildString { for (codePoint in 73728..74751) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') }; for (codePoint in 74752..74879) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
                        "Fenícios — bloco Unicode" to buildString { for (codePoint in 67840..67871) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
                        "Persas antigos — bloco Unicode" to buildString { for (codePoint in 66464..66527) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
                        "Gregos — variantes" to "Α Β Γ Δ Ε Ζ Η Θ Ι Κ Λ Μ Ν Ξ Ο Π Ρ Σ Τ Υ Φ Χ Ψ Ω α β γ δ ε ζ η θ ι κ λ μ ν ξ ο π ρ σ τ υ φ χ ψ ω ς ϐ ϑ ϕ ϖ ϱ ϵ ϰ ϒ Ϝ ϝ Ϟ ϟ Ϡ ϡ",
                        "Gregos politônicos — bloco Unicode" to buildString { for (codePoint in 7936..8191) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
                        "Gregos e lógica" to "α β γ δ ε ζ η θ ι κ λ μ ν ξ ο π ρ σ τ υ φ χ ψ ω Γ Δ Θ Λ Ξ Π Σ Φ Ψ Ω ∀ ∃ ∄ ∴ ∵ ∧ ∨ ⇒ ⇔",
                        "Hebraicos" to "א ב ג ד ה ו ז ח ט י כ ל מ נ ס ע פ צ ק ר ש ת ך ם ן ף ץ א׳ ב׳ ג׳ ד׳ ה׳ ו׳ ז׳ ח׳ ט׳ י׳ כ׳ ל׳ מ׳ נ׳ ס׳ ע׳ פ׳ צ׳ ק׳ ר׳ ש׳ ת׳",
                        "Árabes" to "ء آ أ ؤ إ ئ ا ب ة ت ث ج ح خ د ذ ر ز س ش ص ض ط ظ ع غ ف ق ك ل م ن ه و ى ي لا",
                        "Cirílicos" to "А Б В Г Д Е Ё Ж З И Й К Л М Н О П Р С Т У Ф Х Ц Ч Ш Щ Ъ Ы Ь Э Ю Я а б в г д е ё ж з и й к л м н о п р с т у ф х ц ч ш щ ъ ы ь э ю я",
                        "Japoneses e chineses" to "々 〆 〒 〄 〇 卍 中 文 龙 福 々 〻 〼 ヶ ヵ 〽 〓",
                        "Runas nórdicas" to "ᚠ ᚢ ᚦ ᚨ ᚱ ᚲ ᚷ ᚹ ᚺ ᚾ ᛁ ᛃ ᛇ ᛈ ᛉ ᛊ ᛏ ᛒ ᛖ ᛗ ᛚ ᛜ ᛞ ᛟ",
                        "Runas — bloco Unicode" to buildString { for (codePoint in 5792..5887) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
                        "IPA — extensões Unicode" to buildString { for (codePoint in 592..687) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') }; for (codePoint in 7424..7551) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') }; for (codePoint in 7552..7615) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
                        "Letras especiais" to "Æ æ Œ œ Ð ð Þ þ Ł ł Đ đ Ħ ħ Ŋ ŋ Ŧ ŧ Ə ə Ɛ ɛ Ɔ ɔ Ʒ ʒ Ɵ ɵ Ƣ ƣ ƿ Ƿ",
                        "Braille" to "⠀ ⠁ ⠂ ⠃ ⠄ ⠅ ⠆ ⠇ ⠈ ⠉ ⠊ ⠋ ⠌ ⠍ ⠎ ⠏ ⠐ ⠑ ⠒ ⠓ ⠔ ⠕ ⠖ ⠗ ⠘ ⠙ ⠚ ⠛ ⠜ ⠝ ⠞ ⠟ ⠠ ⠡ ⠢ ⠣ ⠤ ⠥ ⠦ ⠧ ⠨ ⠩ ⠪ ⠫ ⠬ ⠭ ⠮ ⠯ ⠰ ⠱ ⠲ ⠳ ⠴ ⠵ ⠶ ⠷ ⠸ ⠹ ⠺ ⠻ ⠼ ⠽ ⠾ ⠿",
            // MATEMÁTICA, CIÊNCIA E TECNOLOGIA
                        "Matemática" to "± × ÷ ≠ ≈ ≤ ≥ ∞ √ ∑ ∏ π ∆ ∇ ∫ ∮ ∂ ∴ ∵ ∝ ∠ ⊥ ∥ ∧ ∨ ∩ ∪ ⊂ ⊃ ⊆ ⊇ ∈ ∉ ∅ ℕ ℤ ℚ ℝ ℂ ℵ ℏ ℓ",
                        "Operadores matemáticos — bloco Unicode" to buildString { for (codePoint in 8704..8959) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
                        "Operadores avançados" to "∓ ∔ ∸ ∹ ∺ ∻ ∼ ∽ ≁ ≂ ≃ ≄ ≅ ≆ ≇ ≈ ≉ ≊ ≋ ≌ ≍ ≎ ≏ ≐ ≑ ≒ ≓ ≔ ≕ ≖ ≗ ≘ ≙ ≚ ≛",
                        "Ciências e química" to "∆ ∇ ∂ ∫ ∮ ∑ ∏ √ ∛ ∜ ℏ ℓ ℮ µ Ω ω ° ℃ ℉ Å mol pH H₂O CO₂ O₂ N₂ Na⁺ Cl⁻ →",
                        "Informática e programação" to "⌘ ⌥ ⌃ ⇧ ⎋ ⏎ ⌫ ⌦ ⇥ ⇤ ⌧ ⏏ ⌨ ⎗ ⎘ ⎙ ⎚ ⌖ ⌗ ⌑ ⌬ ⌭ ⌮ ⌯ ⌰ ⌱ ⌲ ⌳ ⌴ ⌵",
            // ASTRONOMIA E NATUREZA
                        "Astronômicos e planetários" to "☉ ☽ ☿ ♀ ♂ ♃ ♄ ♅ ♆ ♇ ♈ ♉ ♊ ♋ ♌ ♍ ♎ ♏ ♐ ♑ ♒ ♓",
                        "Meteorologia" to "☀ ☼ ☁ ☂ ☔ ☃ ❄ ❅ ❆ 🌙 ☾ ☽ 🌈 ⚡ 🌩 🌧 🌨 🌪 🌫",
                        "Cartografia e navegação" to "⌖ ⊕ ⊗ ⊙ ⊚ ⊛ ⊜ ⊝ ↑ ↗ → ↘ ↓ ↙ ← ↖ ⤒ ⤓ ⤴ ⤵ ⛯ ⚑ ⚐",
            // HISTÓRIA, RELIGIÃO E CULTURA
                        "Religiosos e espirituais" to "☯ ☮ ☸ ✡ ☪ ॐ ✝ ☦ ☥ ⚛ 卍 卐 ☼ ☾ ✧ ۞",
                        "Medievais e heráldicos" to "⚔ ⚜ ⚒ ⚖ ⚚ ♜ ♞ ♝ ♛ ♚ ♠ ♣ ♥ ♦ ♧ ♤ ♡ ♢",
                        "Xadrez e jogos" to "♔ ♕ ♖ ♗ ♘ ♙ ♚ ♛ ♜ ♝ ♞ ♟ ⚀ ⚁ ⚂ ⚃ ⚄ ⚅ ♠ ♣ ♥ ♦",
                        "Musicais" to "𝄞 𝄢 𝄡 𝄪 𝄫 𝄐 𝄑 𝄒 𝅝 𝅗𝅥 𝅘𝅥 𝅘𝅥𝅮 𝅘𝅥𝅯 𝅘𝅥𝅰",
                        "Alquímicos" to "🜁 🜂 🜃 🜄 🜅 🜆 🜇 🜈 🜉 🜊 🜋 🜌 🜍 🜎 🜏 🜐 🜑 🜒 🜓 🜔",
                        "Alquímicos — bloco Unicode" to buildString { for (codePoint in 128768..128895) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
            // FORMAS, NAVEGAÇÃO E SINAIS
                        "Geométricos" to "◈ ◉ ◎ ◌ ◍ ◐ ◑ ◒ ◓ ○ ● ◯ □ ■ ▢ ▣ △ ▲ ▽ ▼ ◆ ◇ ◊ ⬟ ⬠ ⬡ ⬢ ⬣",
                        "Setas avançadas" to "← → ↑ ↓ ↔ ↕ ↖ ↗ ↘ ↙ ⇐ ⇒ ⇑ ⇓ ⇔ ⇕ ↩ ↪ ↻ ↺ ⤴ ⤵ ⟵ ⟶ ⟷ ⟸ ⟹ ⟺",
                        "Setas e direção extra" to "⇖ ⇗ ⇘ ⇙ ⇚ ⇛ ⇜ ⇝ ⇞ ⇟ ⇠ ⇡ ⇢ ⇣ ⇤ ⇥ ⇦ ⇧ ⇨ ⇩ ⇪ ⬅ ⬆ ⬇ ⬈ ⬉ ⬊ ⬋ ⬌ ⬍ ⬎ ⬏ ⬐ ⬑",
                        "Decorativos" to "❖ ❂ ❈ ❉ ❊ ❋ ✦ ✧ ✩ ✪ ✫ ✬ ✭ ✮ ✯ ✰ ༺ ༻ ༼ ༽ ❮ ❯ ❰ ❱ ❲ ❳ ❴ ❵ ⟦ ⟧ ⟨ ⟩ ⟪ ⟫",
                        "Símbolos de aviso" to "⚠ ⛔ 🚫 ⛐ ☢ ☣ ⚕ ⚖ ⚒ ⚙ ⚓ ⛭ ⛨ ⛑ ⛏ ⛓ ⛒",
            // USO GERAL, MEDIDAS E TIPOGRAFIA
                        "Moedas" to "R$ $ € £ ¥ ₿ ¢ ₣ ₩ ₪ ₹ ₽ ₺ ₴ ₦ ₱ ₲ ₡ ₫ ₭ ₮ ₸ ₼ ₾",
                        "Unidades e medidas" to "° ′ ″ ‴ ℃ ℉ Å Å µ Ω Ω № % ‰ ‱ m² m³ km² ha L ml kg mg g t s ms Hz kHz MHz GHz W kW V A Pa bar",
                        "Frações e ordinais" to "¼ ½ ¾ ⅓ ⅔ ⅕ ⅖ ⅗ ⅘ ⅙ ⅚ ⅛ ⅜ ⅝ ⅞ ¹ ² ³ ⁴ ⁵ ⁶ ⁷ ⁸ ⁹ ⁰ ₀ ₁ ₂ ₃ ₄ ₅ ₆ ₇ ₈ ₉",
                        "Frações adicionais" to "⅐ ⅑ ⅒ ⅟ ↉ ⅕ ⅖ ⅗ ⅘ ⅙ ⅚ ⅛ ⅜ ⅝ ⅞",
                        "Números especiais" to "⓪ ① ② ③ ④ ⑤ ⑥ ⑦ ⑧ ⑨ ⑩ ⑪ ⑫ ⑬ ⑭ ⑮ ⑯ ⑰ ⑱ ⑲ ⑳ ㉑ ㉒ ㉓ ㉔ ㉕ ㉖ ㉗ ㉘ ㉙ ㉚ ⓵ ⓶ ⓷ ⓸ ⓹ ⓺ ⓻ ⓼ ⓽ ⓾",
                        "Números maias — bloco Unicode" to buildString { for (codePoint in 119520..119551) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
                        "Algarismos romanos — bloco Unicode" to buildString { for (codePoint in 8544..8584) if (Character.isDefined(codePoint)) { append(String(Character.toChars(codePoint))); append(' ') } },
                        "Pontuação" to "¡ ¿ ‽ ؟ ؟ ؛ ، ۔ 。 、 〃 ″ ′ ‴ ⁇ ⁈ ⁉ ※ ‼ ⁂ ⁎ ⁕ ⁖ ⁘ ⁙ ⁚ ⁛ ⁜ ⁝ ⁞",
                        "Direitos e marcas" to "© ® ™ ℠ ℗ § ¶ † ‡ № ℃ ℉ ° ‰ ‱ ℅ ℆ ℮",
                        "Letras circuladas e quadradas" to "Ⓐ Ⓑ Ⓒ Ⓓ Ⓔ Ⓕ Ⓖ Ⓗ Ⓘ Ⓙ Ⓚ Ⓛ Ⓜ Ⓝ Ⓞ Ⓟ Ⓠ Ⓡ Ⓢ Ⓣ Ⓤ Ⓥ Ⓦ Ⓧ Ⓨ Ⓩ ⓐ ⓑ ⓒ ⓓ ⓔ ⓕ ⓖ ⓗ ⓘ ⓙ ⓚ ⓛ ⓜ ⓝ ⓞ ⓟ ⓠ ⓡ ⓢ ⓣ ⓤ ⓥ ⓦ ⓧ ⓨ ⓩ",
        )
        // As categorias Unicode aparecem primeiro na faixa horizontal de Símbolos.
        // As categorias que já existiam são recolocadas depois, sem perder conteúdo.
        val previousSymbolCategories = symbolCategories.toMap()
        symbolCategories.clear()
        unicodeBlockGroups.forEach { group -> symbolCategories["Unicode • $group"] = "" }
        unicodeScriptGroups.forEach { group -> symbolCategories["Escrita • $group"] = "" }
        symbolCategories.putAll(previousSymbolCategories)

        val elementCategories = linkedMapOf(
            "Formas" to "○ ● ◯ ◉ ◎ ◌ ◍ ◐ ◑ ◒ ◓ ◔ ◕ □ ■ ▢ ▣ ▤ ▥ ▦ ▧ ▨ ▩ ▪ ▫ ▬ ▲ △ ▴ ▵ ▼ ▽ ▾ ▿ ▶ ▷ ▸ ▹ ◀ ◁ ◂ ◃ ◆ ◇ ◈ ◊ ⬟ ⬠ ⬡ ⬢ ⬣",
            "Estrelas e marcas" to "★ ☆ ✦ ✧ ✩ ✪ ✫ ✬ ✭ ✮ ✯ ✰ ❂ ❉ ❊ ❋ ✱ ✲ ✳ ✴ ✵ ✶ ✷ ✸ ✹ ✺ ✻ ✼ ✽ ✾ ✿ ❀ ❁ ❃ ❇ ❈ ✓ ✔ ✕ ✖ ✗ ✘ ☑ ☒ ☐",
            "Corações e naipes" to "♡ ♥ ❤ ❥ ❣ ღ ❦ ❧ ♠ ♤ ♣ ♧ ♦ ♢",
            "Linhas" to "─ ━ │ ┃ ┄ ┅ ┆ ┇ ┈ ┉ ┊ ┋ ╌ ╍ ╎ ╏ ═ ║ ╒ ╓ ╔ ╕ ╖ ╗ ╘ ╙ ╚ ╛ ╜ ╝ ╞ ╟ ╠ ╡ ╢ ╣ ╤ ╥ ╦ ╧ ╨ ╩ ╪ ╫ ╬",
            "Molduras" to "┏ ┓ ┗ ┛ ┌ ┐ └ ┘ ╔ ╗ ╚ ╝ ╭ ╮ ╰ ╯ ╒ ╕ ╘ ╛ ╓ ╖ ╙ ╜ ╱ ╲ ╳",
            "Ornamentos" to "༺ ༻ ༼ ༽ ༾ ༿ ❮ ❯ ❰ ❱ ❲ ❳ ❴ ❵ ⟦ ⟧ ⟨ ⟩ ⟪ ⟫ ⌜ ⌝ ⌞ ⌟ ⁕ ⁂ ⁎ ⁑"
        )
        val kaomojiCategories = linkedMapOf(
            "Carinhosos" to "(｡♥‿♥｡)|(づ｡◕‿‿◕｡)づ|(っ˘з(˘⌣˘ )|(♡˙︶˙♡)|(｡･ω･｡)",
            "Reações" to "¯\\_(ツ)_/¯|(¬‿¬)|(・_・ヾ|(⊙_⊙)|(ﾟДﾟ;)|(；￣Д￣)",
            "Ações" to "(ง'̀-'́)ง|(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧|ᕕ( ᐛ )ᕗ|(☞ﾟヮﾟ)☞|٩(◕‿◕｡)۶",
            "Tristes" to "(╥﹏╥)|(ಥ﹏ಥ)|(ಥ_ಥ)|(｡•́︿•̀｡)|(つ﹏⊂)"
        )
        val textCategories = linkedMapOf(
            "Cumprimentos" to "Bom dia! ☀️|Boa tarde! 😊|Boa noite! 🌙|Tudo bem por aí?|Que bom falar com você!",
            "Respostas" to "Perfeito, combinado! 🤝|Pode deixar comigo.|Já estou verificando.|Obrigado pela atenção! 🙏|Desculpe pela demora.",
            "Carinho" to "Gosto muito de você! ❤️|Você é especial! ✨|Um abraço apertado! 🤗|Saudades! 🥰",
            "Reações" to "Eu não aguento 😂|Ficou incrível! 🔥|É isso! 💯|Partiu! 🚀|Que notícia maravilhosa! 🎉"
        )
        val collections = linkedMapOf(
            "Emojis" to emojiCategories,
            "Símbolos" to symbolCategories,
            "Ícones" to KeyboardCharacterCatalog.iconLibraries
                .associateTo(linkedMapOf()) { it.first to "" },
            "Elementos" to elementCategories,
            "Kaomojis" to kaomojiCategories,
            "Textos" to textCategories,
            "GIFs" to linkedMapOf("Pesquisar GIFs" to ""),
            "Figurinhas" to linkedMapOf("Pesquisar figurinhas" to ""),
            "Copiados" to linkedMapOf("Histórico" to "")
        )
        val collectionNames = KeyboardCharacterCatalog.collections
        val activeMap = collections[characterCollection]
        val activeCategory = activeMap?.get(selectedCharacterCategory).orEmpty()
        val unicodeBlock = selectedCharacterCategory.removePrefix("Unicode • ").takeIf { selectedCharacterCategory.startsWith("Unicode • ") }
        val unicodeScript = selectedCharacterCategory.removePrefix("Escrita • ").takeIf { selectedCharacterCategory.startsWith("Escrita • ") }
        val isUnicodeCategory = characterCollection == "Símbolos" && (unicodeBlock != null || unicodeScript != null)
        val unicodeTotalForCategory = if (isUnicodeCategory) unicodeCatalogEntries.count {
            if (unicodeScript != null) it.script == unicodeScript else it.block == unicodeBlock
        } else 0
        val unicodeMatches = if (isUnicodeCategory) unicodeCatalogEntries.asSequence().filter {
            if (unicodeScript != null) it.script == unicodeScript else it.block == unicodeBlock
        }.drop(unicodePageIndex * UnicodeCharacterCatalog.PAGE_SIZE)
            .take(UnicodeCharacterCatalog.PAGE_SIZE).toList() else emptyList()
        val chars = when (characterCollection) {
            "★ Mais usados" -> characterUsage.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }
            "★ Favoritos" -> favoriteCharacters.toList()
            "Unicode" -> emptyList()
            "Símbolos" -> if (isUnicodeCategory) unicodeMatches.map { it.value } else activeCategory.split(Regex("\\s+")).filter { it.isNotBlank() }
            "Ícones" -> {
                val library = KeyboardCharacterCatalog.iconLibraries
                    .firstOrNull { it.first == selectedCharacterCategory }
                    ?: KeyboardCharacterCatalog.iconLibraries.first()
                val start = unicodePageIndex * 200
                library.third.indices
                    .drop(start).take(200)
                    .map { String(Character.toChars(library.second + it)) }
            }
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
        collectionNames.forEach { name ->
            val tabLabel = when (name) {
                "★ Mais usados" -> "★ Usados"
                "★ Favoritos" -> "★ Favoritos"
                "Emojis" -> "Emojis"
                "Símbolos" -> "▦ Símbolos"
                "Ícones" -> "✦ Ícones"
                "Elementos" -> "◆ Elementos"
                "Vetores" -> "➤ Vetores"
                "GIFs" -> "🎞 GIFs"
                "Figurinhas" -> "🧩 Figurinhas"
                "Kaomojis" -> "😊 Kaomojis"
                "Textos" -> "💬 Textos"
                "Copiados" -> "Copiados"
                else -> name
            }
            collectionRow.addView(compactLibraryTab(tabLabel, name == characterCollection) {
                characterCollection = name
                unicodePageIndex = 0
                symbolCategoryBrowserOpen = false
                symbolCategoryInitial = ""
                if (name == "Símbolos") {
                    ensureUnicodeCatalogLoaded()
                    // Volta para a última categoria de Símbolos em vez de recomeçar sempre.
                    selectedCharacterCategory = when {
                        collections[name]!!.containsKey(lastSymbolCategory) -> lastSymbolCategory
                        lastSymbolCategory.startsWith("Unicode • ") -> lastSymbolCategory
                        collections[name]!!.containsKey("Unicode • Basic Latin") -> "Unicode • Basic Latin"
                        else -> collections[name]!!.keys.first()
                    }
                    symbolCategoryGroup =
                        if (selectedCharacterCategory.startsWith("Unicode • ")) "Unicode"
                        else "Antigas"
                } else if (collections.containsKey(name)) {
                    selectedCharacterCategory = collections[name]!!.keys.first()
                }
                renderKeyboardKeys()
            })
        }
        collectionScroll.addView(collectionRow)
        keysContainer.addView(collectionScroll)

        if (characterCollection == "Símbolos") {
            // Símbolos segue a página oficial de code charts do Unicode: uma única
            // lista de categorias, na ordem e agrupamento da página (sem abas
            // Blocos/Escritas). As categorias antigas do teclado ficam no fim.
            if (unicodeCatalogEntries.isEmpty() && !unicodeCatalogLoading && unicodeCatalogError == null) {
                ensureUnicodeCatalogLoaded()
            }
            fun formatCount(count: Int): String = String.format(Locale("pt", "BR"), "%,d", count)
            fun selectSymbolCategory(group: String, plainName: String) {
                selectedCharacterCategory =
                    if (group == "Unicode") "Unicode • $plainName" else plainName
                lastSymbolCategory = selectedCharacterCategory
                symbolCategoryGroup = group
                symbolCategoryBrowserOpen = false
                symbolCategoryInitial = ""
                symbolCategorySearchOpen = false
                unicodePageIndex = 0
                // Recentes: últimas categorias usadas, para acesso rápido no topo da lista.
                val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                val entry = "$group|$plainName"
                val recents = (listOf(entry) + prefs.getString("recent_symbol_categories", "")
                    .orEmpty().split("\n").filter { it.isNotBlank() && it != entry })
                    .take(8)
                prefs.edit().putString("recent_symbol_categories", recents.joinToString("\n")).apply()
                renderKeyboardKeys()
            }
            val oldSymbolCategories = previousSymbolCategories.map { (name, value) ->
                UnicodeCharacterCatalog.Category(
                    name,
                    value.split(Regex("\\s+")).count { it.isNotBlank() }
                )
            }
            // Categorias dos charts com contagem real; blocos sem caracteres
            // inseríveis (surrogates) ficam de fora.
            val blockCounts = unicodeBlockCategories.associate { it.name to it.count }
            val chartCategories = UnicodeChartCatalog.categories.mapNotNull { chart ->
                val count = blockCounts[chart.block] ?: 0
                if (count > 0) chart to count else null
            }
            val selectedSymbolGroup =
                if (selectedCharacterCategory.startsWith("Unicode • ")) "Unicode" else "Antigas"
            val selectedPlainName = selectedCharacterCategory.removePrefix("Unicode • ")
            val selectedDisplayName = if (selectedSymbolGroup == "Unicode") {
                UnicodeChartCatalog.chartNameForBlock(selectedPlainName)
            } else selectedPlainName
            val selectedGroupCategories = if (selectedSymbolGroup == "Unicode") {
                chartCategories.map { (chart, count) ->
                    UnicodeCharacterCatalog.Category(chart.block, count)
                }
            } else oldSymbolCategories
            val selectedCategoryCount = selectedGroupCategories
                .firstOrNull { it.name == selectedPlainName }?.count ?: unicodeTotalForCategory

            if (symbolCategoryBrowserOpen) {
                val browserHeader = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(3), dp(3), dp(3), dp(3))
                }
                browserHeader.addView(makeBarBtn("← Caracteres", panelPalette.second, panelTextColor) {
                    symbolCategoryBrowserOpen = false
                    symbolCategoryInitial = ""
                    renderKeyboardKeys()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply {
                        setMargins(dp(1), 0, dp(4), 0)
                    }
                })
                browserHeader.addView(TextView(this).apply {
                    text = when {
                        unicodeCatalogLoading -> "Carregando catálogo Unicode…"
                        unicodeCatalogError != null -> "Catálogo Unicode indisponível"
                        else -> "Unicode ${UnicodeCharacterCatalog.VERSION} · " +
                            "${formatCount(chartCategories.size)} categorias"
                    }
                    textSize = 12f
                    setTextColor(panelMutedTextColor)
                    gravity = Gravity.CENTER_VERTICAL
                }, LinearLayout.LayoutParams(0, dp(38), 1f))
                keysContainer.addView(browserHeader)

                // Busca + chips de seção: com centenas de categorias, rolar a
                // lista inteira não é o caminho principal.
                val searchRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(3), 0, dp(3), dp(2))
                }
                searchRow.addView(makeBarBtn(
                    if (symbolCategorySearchQuery.isBlank()) "🔍 Buscar categoria"
                    else "🔍 ${symbolCategorySearchQuery}",
                    if (symbolCategorySearchOpen) panelPalette.third else panelPalette.second,
                    panelTextColor
                ) {
                    symbolCategorySearchOpen = !symbolCategorySearchOpen
                    renderKeyboardKeys()
                }.apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    contentDescription = "Buscar categoria pelo nome"
                    layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                        setMargins(dp(1), 0, dp(1), 0)
                    }
                })
                if (symbolCategorySearchQuery.isNotBlank() || symbolCategorySectionFilter.isNotBlank()) {
                    searchRow.addView(makeBarBtn("Limpar", panelPalette.second, panelTextColor) {
                        symbolCategorySearchQuery = ""
                        symbolCategorySectionFilter = ""
                        renderKeyboardKeys()
                    }.apply {
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply {
                            setMargins(dp(1), 0, dp(1), 0)
                        }
                    })
                }
                keysContainer.addView(searchRow)

                if (symbolCategorySearchOpen) {
                    // Mini teclado da busca (o painel não recebe digitação do IME).
                    listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").forEach { letters ->
                        val letterRow = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER
                            setPadding(dp(3), 0, dp(3), dp(2))
                        }
                        letters.forEach { letter ->
                            letterRow.addView(compactLibraryTab(letter.toString(), false) {
                                symbolCategorySearchQuery += letter
                                renderKeyboardKeys()
                            }.apply {
                                textSize = 12f
                                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                                    setMargins(dp(1), 0, dp(1), 0)
                                }
                            })
                        }
                        if (letters == "zxcvbnm") {
                            letterRow.addView(compactLibraryTab("⌫", false) {
                                symbolCategorySearchQuery = symbolCategorySearchQuery.dropLast(1)
                                renderKeyboardKeys()
                            }.apply {
                                textSize = 12f
                                contentDescription = "Apagar letra da busca"
                                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1.4f).apply {
                                    setMargins(dp(1), 0, dp(1), 0)
                                }
                            })
                        }
                        keysContainer.addView(letterRow)
                    }
                }

                val sectionScroll = HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                }
                val sectionRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dp(3), 0, dp(3), dp(3))
                }
                sectionRow.addView(compactLibraryTab("Todas", symbolCategorySectionFilter.isBlank()) {
                    symbolCategorySectionFilter = ""
                    renderKeyboardKeys()
                })
                chartCategories.map { it.first.section }.distinct().forEach { section ->
                    sectionRow.addView(compactLibraryTab(
                        section, section == symbolCategorySectionFilter
                    ) {
                        symbolCategorySectionFilter =
                            if (symbolCategorySectionFilter == section) "" else section
                        renderKeyboardKeys()
                    }.apply { contentDescription = "Seção $section" })
                }
                sectionScroll.addView(sectionRow)
                keysContainer.addView(sectionScroll)

                val categoryScroll = ScrollView(this).apply {
                    isFillViewport = true
                    isVerticalScrollBarEnabled = true
                }
                val categoryList = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(4), dp(2), dp(4), dp(6))
                }
                fun addSectionHeader(title: String) {
                    categoryList.addView(TextView(this).apply {
                        text = title
                        textSize = 12f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        setTextColor(panelTextColor)
                        setPadding(dp(6), dp(12), dp(6), dp(4))
                    })
                }
                fun addCategoryButton(
                    group: String, plainName: String, displayName: String, count: Int
                ) {
                    val isSelected = group == selectedSymbolGroup && plainName == selectedPlainName
                    categoryList.addView(Button(this).apply {
                        text = "$displayName   ·   ${formatCount(count)}"
                        isAllCaps = false
                        textSize = 12f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0
                        setPadding(dp(12), dp(6), dp(12), dp(6))
                        setTextColor(panelTextColor)
                        contentDescription = "$displayName, ${formatCount(count)} caracteres"
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor(if (isSelected) panelPalette.third else panelPalette.second))
                            cornerRadius = dp(8).toFloat()
                        }
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(44)
                        ).apply { setMargins(0, dp(2), 0, dp(2)) }
                        setOnClickListener { selectSymbolCategory(group, plainName) }
                    })
                }
                when {
                    unicodeCatalogLoading -> {
                        categoryList.addView(TextView(this).apply {
                            text = "Carregando categorias do Unicode ${UnicodeCharacterCatalog.VERSION}…"
                            textSize = 12f
                            setTextColor(panelMutedTextColor)
                            gravity = Gravity.CENTER
                            setPadding(dp(12), dp(24), dp(12), dp(24))
                        })
                    }
                    unicodeCatalogError != null -> {
                        categoryList.addView(TextView(this).apply {
                            text = "Não foi possível carregar o catálogo Unicode.\n" +
                                (unicodeCatalogError ?: "")
                            textSize = 12f
                            setTextColor(panelMutedTextColor)
                            gravity = Gravity.CENTER
                            setPadding(dp(12), dp(20), dp(12), dp(8))
                        })
                        categoryList.addView(makeBarBtn("Tentar novamente", panelPalette.third, panelTextColor) {
                            ensureUnicodeCatalogLoaded()
                            renderKeyboardKeys()
                        }.apply {
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)
                            ).apply { setMargins(dp(8), dp(4), dp(8), dp(8)) }
                        })
                    }
                    else -> {
                        val query = UnicodeCharacterCatalog.normalizeForSearch(symbolCategorySearchQuery)
                        fun matches(vararg names: String): Boolean =
                            query.isBlank() || names.any {
                                UnicodeCharacterCatalog.normalizeForSearch(it).contains(query)
                            }
                        val visibleCharts = chartCategories.filter { (chart, _) ->
                            (symbolCategorySectionFilter.isBlank() ||
                                chart.section == symbolCategorySectionFilter) &&
                                matches(chart.chartName, chart.block, chart.section)
                        }
                        val visibleOld = if (symbolCategorySectionFilter.isBlank()) {
                            oldSymbolCategories.filter { matches(it.name) }
                        } else emptyList()
                        if (visibleCharts.isEmpty() && visibleOld.isEmpty()) {
                            categoryList.addView(TextView(this).apply {
                                text = "Nenhuma categoria encontrada."
                                textSize = 12f
                                setTextColor(panelMutedTextColor)
                                gravity = Gravity.CENTER
                                setPadding(dp(12), dp(24), dp(12), dp(24))
                            })
                        }
                        // Recentes no topo quando não há busca nem filtro de seção.
                        if (query.isBlank() && symbolCategorySectionFilter.isBlank()) {
                            val recentEntries = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                                .getString("recent_symbol_categories", "").orEmpty()
                                .split("\n").filter { it.contains("|") }
                            val recentButtons = recentEntries.mapNotNull { entry ->
                                val group = entry.substringBefore("|")
                                val plainName = entry.substringAfter("|")
                                if (group == "Unicode") {
                                    chartCategories.firstOrNull { it.first.block == plainName }
                                        ?.let { (chart, count) ->
                                            Triple("Unicode", chart.block, chart.chartName) to count
                                        }
                                } else {
                                    oldSymbolCategories.firstOrNull { it.name == plainName }
                                        ?.let { Triple("Antigas", it.name, it.name) to it.count }
                                }
                            }
                            if (recentButtons.isNotEmpty()) {
                                addSectionHeader("Recentes")
                                recentButtons.forEach { (info, count) ->
                                    addCategoryButton(info.first, info.second, info.third, count)
                                }
                            }
                        }
                        var currentSection = ""
                        visibleCharts.forEach { (chart, count) ->
                            if (chart.section != currentSection) {
                                currentSection = chart.section
                                addSectionHeader(currentSection)
                            }
                            addCategoryButton("Unicode", chart.block, chart.chartName, count)
                        }
                        if (visibleOld.isNotEmpty()) {
                            addSectionHeader("Categorias do teclado")
                            visibleOld.forEach { category ->
                                addCategoryButton("Antigas", category.name, category.name, category.count)
                            }
                        }
                    }
                }
                categoryScroll.addView(categoryList)
                keysContainer.addView(
                    categoryScroll,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                )
                addPanelBottomBar()
                return
            }

            val currentRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(3), dp(3), dp(3), dp(3))
            }
            val previousCategory = UnicodeCharacterCatalog.adjacentCategory(
                selectedGroupCategories, selectedPlainName, -1
            )
            val nextCategory = UnicodeCharacterCatalog.adjacentCategory(
                selectedGroupCategories, selectedPlainName, 1
            )
            currentRow.addView(makeBarBtn(
                "‹",
                if (previousCategory == null) panelPalette.second else panelPalette.third,
                panelTextColor
            ) {
                previousCategory?.let { selectSymbolCategory(selectedSymbolGroup, it.name) }
            }.apply {
                textSize = 18f
                alpha = if (previousCategory == null) 0.45f else 1f
                contentDescription = previousCategory?.let { "Categoria anterior: ${it.name}" }
                    ?: "Sem categoria anterior"
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(38)).apply {
                    setMargins(dp(1), 0, dp(2), 0)
                }
            })
            val currentLabel = when {
                isUnicodeCategory && unicodeCatalogLoading -> "Carregando catálogo Unicode…"
                isUnicodeCategory && unicodeCatalogError != null -> "Catálogo indisponível · tentar novamente"
                selectedCategoryCount > 0 ->
                    "▦ $selectedDisplayName · ${formatCount(selectedCategoryCount)} caracteres ▾"
                else -> "▦ $selectedDisplayName ▾"
            }
            currentRow.addView(makeBarBtn(currentLabel, panelPalette.second, panelTextColor) {
                if (isUnicodeCategory && unicodeCatalogError != null) {
                    ensureUnicodeCatalogLoaded()
                } else {
                    symbolCategoryGroup = selectedSymbolGroup
                    symbolCategoryBrowserOpen = true
                    symbolCategoryInitial = ""
                }
                renderKeyboardKeys()
            }.apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                contentDescription = "Escolher categoria de símbolos. Atual: $selectedDisplayName"
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                    setMargins(dp(1), 0, dp(1), 0)
                }
            })
            currentRow.addView(makeBarBtn(
                "›",
                if (nextCategory == null) panelPalette.second else panelPalette.third,
                panelTextColor
            ) {
                nextCategory?.let { selectSymbolCategory(selectedSymbolGroup, it.name) }
            }.apply {
                textSize = 18f
                alpha = if (nextCategory == null) 0.45f else 1f
                contentDescription = nextCategory?.let { "Próxima categoria: ${it.name}" }
                    ?: "Sem próxima categoria"
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(38)).apply {
                    setMargins(dp(2), 0, dp(1), 0)
                }
            })
            keysContainer.addView(currentRow)

            if (isUnicodeCategory && unicodeTotalForCategory > UnicodeCharacterCatalog.PAGE_SIZE) {
                val pageCount = (unicodeTotalForCategory + UnicodeCharacterCatalog.PAGE_SIZE - 1) /
                    UnicodeCharacterCatalog.PAGE_SIZE
                val safePage = unicodePageIndex.coerceIn(0, pageCount - 1)
                val firstShown = safePage * UnicodeCharacterCatalog.PAGE_SIZE + 1
                val lastShown = minOf(
                    unicodeTotalForCategory,
                    (safePage + 1) * UnicodeCharacterCatalog.PAGE_SIZE
                )
                val pageRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(3), 0, dp(3), dp(3))
                }
                pageRow.addView(compactLibraryTab("‹ Anterior", false) {
                    if (unicodePageIndex > 0) {
                        unicodePageIndex--
                        renderKeyboardKeys()
                    }
                }.apply {
                    alpha = if (safePage == 0) 0.45f else 1f
                    layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply {
                        setMargins(dp(1), 0, dp(1), 0)
                    }
                })
                pageRow.addView(TextView(this).apply {
                    text = "Página ${safePage + 1}/$pageCount · ${formatCount(firstShown)}–${formatCount(lastShown)} de ${formatCount(unicodeTotalForCategory)}"
                    textSize = 10.5f
                    setTextColor(panelMutedTextColor)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, dp(32), 2f))
                pageRow.addView(compactLibraryTab("Próxima ›", false) {
                    if ((unicodePageIndex + 1) * UnicodeCharacterCatalog.PAGE_SIZE < unicodeTotalForCategory) {
                        unicodePageIndex++
                        renderKeyboardKeys()
                    }
                }.apply {
                    alpha = if (safePage >= pageCount - 1) 0.45f else 1f
                    layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply {
                        setMargins(dp(1), 0, dp(1), 0)
                    }
                })
                keysContainer.addView(pageRow)
            }
        } else if (activeMap != null) {
            val categoryScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val categoryRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(3), dp(3), dp(3), dp(3))
            }
            activeMap.keys.forEach { category ->
                categoryRow.addView(makeBarBtn(category, if (category == selectedCharacterCategory) panelPalette.third else panelPalette.second, panelTextColor) {
                    selectedCharacterCategory = category
                    unicodePageIndex = 0
                    renderKeyboardKeys()
                })
            }
            categoryScroll.addView(categoryRow)
            keysContainer.addView(categoryScroll)
        }

        if (characterCollection == "GIFs" || characterCollection == "Figurinhas") {
            val isSticker = characterCollection == "Figurinhas"
            val browserRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(3), dp(2), dp(3), dp(2))
            }
            val webView = android.webkit.WebView(this).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadsImagesAutomatically = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.setSupportZoom(false)
                isFocusable = true
                isFocusableInTouchMode = true
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                        val scheme = request?.url?.scheme.orEmpty()
                        return scheme != "https" && scheme != "http"
                    }
                }
                setBackgroundColor(Color.parseColor(panelPalette.first))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                }
            }
            fun loadCatalog(provider: String) {
                val url = when (provider) {
                    "GIPHY" -> if (isSticker) "https://giphy.com/stickers/" else "https://giphy.com/"
                    else -> if (isSticker) "https://tenor.com/search/stickers" else "https://tenor.com/search/gifs"
                }
                webView.loadUrl(url)
            }
            listOf("Tenor", "GIPHY").forEach { provider ->
                browserRow.addView(compactLibraryTab(provider, provider == "Tenor") { loadCatalog(provider) })
            }
            keysContainer.addView(browserRow)
            keysContainer.addView(webView)
            loadCatalog("Tenor")
            addPanelBottomBar()
            return
        }

        if (characterCollection == "Kaomojis" || characterCollection == "Textos" || characterCollection == "Copiados") {
            val items = when (characterCollection) {
                "Kaomojis" -> activeCategory.split("|").filter { it.isNotBlank() }
                "Textos" -> activeCategory.split("|").filter { it.isNotBlank() }
                else -> {
                    val prefs = getSharedPreferences("teclado_midia", Context.MODE_PRIVATE)
                    (0 until 20).mapNotNull { prefs.getString("clip_$it", null) }.filter { it.isNotBlank() }
                }
            }
            val contentScroll = ScrollView(this).apply {
                isFillViewport = true
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(3), dp(2), dp(3), dp(2))
            }
            items.chunked(2).forEach { group ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                group.forEach { item ->
                    row.addView(compactLibraryTab(item.replace("\n", " ").take(34), false) {
                        commitText(if (characterCollection == "Textos" || characterCollection == "Copiados") item else "$item ")
                    }.apply {
                        textSize = 11f
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(dp(2), dp(2), dp(2), dp(2))
                        }
                    })
                }
                content.addView(row)
            }
            if (items.isEmpty()) content.addView(TextView(this).apply {
                text = "Ainda não há textos salvos. Use a função de salvar texto na área de ferramentas."
                setTextColor(panelMutedTextColor); textSize = 11f; setPadding(dp(8), dp(12), dp(8), dp(8))
            })
            contentScroll.addView(content)
            keysContainer.addView(contentScroll)
            addPanelBottomBar()
            return
        }

        if (characterCollection == "Ícones") {
            val iconLibrary = KeyboardCharacterCatalog.iconLibraries
                .firstOrNull { it.first == selectedCharacterCategory }
                ?: KeyboardCharacterCatalog.iconLibraries.first()
            val totalPages = (iconLibrary.third.size + 199) / 200
            val pageRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(3), dp(2), dp(3), dp(2))
            }
            pageRow.addView(compactLibraryTab("‹ Anterior", false) {
                if (unicodePageIndex > 0) { unicodePageIndex--; renderKeyboardKeys() }
            })
            pageRow.addView(TextView(this).apply {
                text = "${iconLibrary.first} · página ${unicodePageIndex + 1}/$totalPages · " +
                    "${iconLibrary.third.size} ícones"
                textSize = 11f
                setTextColor(panelMutedTextColor)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            pageRow.addView(compactLibraryTab("Próxima ›", false) {
                if (unicodePageIndex < totalPages - 1) { unicodePageIndex++; renderKeyboardKeys() }
            })
            keysContainer.addView(pageRow)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = true }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(2), dp(5), dp(2), dp(5)) }
        if (chars.isEmpty()) {
            grid.addView(TextView(this).apply {
                text = when {
                    isUnicodeCategory && unicodeCatalogLoading -> "Carregando catálogo Unicode…"
                    isUnicodeCategory && unicodeCatalogError != null ->
                        "Não foi possível carregar o catálogo Unicode. Toque na categoria acima para tentar novamente.\n" +
                            (unicodeCatalogError ?: "")
                    isUnicodeCategory -> "Nenhum caractere nesta categoria."
                    characterCollection == "★ Favoritos" ->
                        "Toque e segure um caractere para adicioná-lo aos favoritos."
                    else -> "Os caracteres mais usados aparecerão aqui conforme você digitar."
                }
                setTextColor(panelMutedTextColor); textSize = 13f; gravity = Gravity.CENTER; setPadding(dp(12), dp(20), dp(12), dp(20))
            })
        }
        // No Unicode, o botão mostra um glifo legível (controle/combinante/uso privado),
        // mas o toque continua inserindo o caractere real.
        val displayItems: List<Triple<String, String, String>> = if (isUnicodeCategory) {
            unicodeMatches.map { entry ->
                Triple(
                    entry.displayGlyph,
                    entry.value,
                    if (entry.name.isNotBlank()) "${entry.name}, U+${entry.hex}"
                    else "U+${entry.hex}, ${entry.block}"
                )
            }
        } else if (characterCollection == "Ícones") {
            val library = KeyboardCharacterCatalog.iconLibraries
                .firstOrNull { it.first == selectedCharacterCategory }
                ?: KeyboardCharacterCatalog.iconLibraries.first()
            val start = unicodePageIndex * 200
            chars.mapIndexed { offset, symbol ->
                val name = library.third.getOrNull(start + offset).orEmpty()
                Triple(symbol, symbol, "Ícone $name")
            }
        } else {
            chars.map { Triple(it, it, it) }
        }
        displayItems.chunked(8).forEach { group ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEach { (display, symbol, description) ->
                val button = Button(this).apply {
                    text = display; textSize = if (display.length > 2) 13f else 24f; isAllCaps = false
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    contentDescription = description
                    minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0
                    setPadding(0, 0, 0, 0); setTextColor(panelTextColor)
                    if (characterCollection == "Ícones") {
                        iconTypeface(selectedCharacterCategory)?.let { typeface = it }
                    }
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
                        val favoriteIndex = favoriteCharacters.indexOf(symbol)
                        val wasFavorite = favoriteIndex >= 0
                        if (wasFavorite) favoriteCharacters.removeAt(favoriteIndex) else favoriteCharacters.add(symbol)
                        if (persistFavoriteCharacters()) {
                            android.widget.Toast.makeText(
                                this@SuperKeyboardService,
                                if (wasFavorite) "Removido dos favoritos" else "Adicionado aos favoritos",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            if (wasFavorite) {
                                favoriteCharacters.add(favoriteIndex.coerceAtMost(favoriteCharacters.size), symbol)
                            } else {
                                favoriteCharacters.remove(symbol)
                            }
                            android.widget.Toast.makeText(
                                this@SuperKeyboardService,
                                "Não foi possível salvar os favoritos",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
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
        addPanelBottomBar()
    }

    // Pré-visualizações vetoriais decorativas: não recebem toque e não executam ações.
    private fun createVectorPreview(kind: String): View = object : View(this@SuperKeyboardService) {
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.parseColor("#202124") else Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stroke.color
            style = Paint.Style.FILL
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val save = canvas.save()
            val scale = minOf(width, height) / 100f
            canvas.translate((width - 100f * scale) / 2f, (height - 100f * scale) / 2f)
            canvas.scale(scale, scale)
            val p = Path()
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) = canvas.drawLine(x1, y1, x2, y2, stroke)
            fun circle(x: Float, y: Float, r: Float) = canvas.drawCircle(x, y, r, stroke)
            fun rect(l: Float, t: Float, r: Float, b: Float, radius: Float = 5f) = canvas.drawRoundRect(l, t, r, b, radius, radius, stroke)
            when (kind) {
                "arrow", "arrow-double", "arrow-diagonal", "arrow-curve" -> {
                    if (kind == "arrow-curve") {
                        p.moveTo(22f, 72f); p.cubicTo(22f, 24f, 72f, 20f, 76f, 58f); canvas.drawPath(p, stroke)
                        line(62f, 48f, 76f, 60f); line(76f, 60f, 88f, 46f)
                    } else {
                        val x1 = if (kind == "arrow-diagonal") 24f else 16f
                        val y1 = if (kind == "arrow-diagonal") 76f else 50f
                        val x2 = if (kind == "arrow-diagonal") 76f else 84f
                        val y2 = if (kind == "arrow-diagonal") 24f else 50f
                        line(x1, y1, x2, y2); line(x2 - 20f, y2 - 16f, x2, y2); line(x2, y2, x2 - 20f, y2 + 16f)
                        if (kind == "arrow-double") { line(x2, y2, x1, y1); line(x1 + 20f, y1 - 16f, x1, y1); line(x1, y1, x1 + 20f, y1 + 16f) }
                    }
                }
                "circle", "target", "rosette" -> { circle(50f, 50f, 34f); if (kind != "circle") { circle(50f, 50f, 19f); circle(50f, 50f, 5f) } }
                "square", "rectangle", "frame", "process" -> rect(17f, 25f, 83f, 75f, if (kind == "square") 3f else 8f)
                "diamond", "decision" -> { p.moveTo(50f, 12f); p.lineTo(88f, 50f); p.lineTo(50f, 88f); p.lineTo(12f, 50f); p.close(); canvas.drawPath(p, stroke) }
                "triangle" -> { p.moveTo(50f, 14f); p.lineTo(88f, 82f); p.lineTo(12f, 82f); p.close(); canvas.drawPath(p, stroke) }
                "hexagon" -> { p.moveTo(28f, 15f); p.lineTo(72f, 15f); p.lineTo(91f, 50f); p.lineTo(72f, 85f); p.lineTo(28f, 85f); p.lineTo(9f, 50f); p.close(); canvas.drawPath(p, stroke) }
                "star", "sparkle" -> { p.moveTo(50f, 8f); p.lineTo(60f, 38f); p.lineTo(91f, 39f); p.lineTo(66f, 57f); p.lineTo(75f, 88f); p.lineTo(50f, 69f); p.lineTo(25f, 88f); p.lineTo(34f, 57f); p.lineTo(9f, 39f); p.lineTo(40f, 38f); p.close(); canvas.drawPath(p, stroke); if (kind == "sparkle") { line(50f, 0f, 50f, 100f); line(0f, 50f, 100f, 50f) } }
                "sun", "flower" -> { circle(50f, 50f, 20f); for (a in 0 until 8) { val angle = Math.PI * a / 4; val x = 50f + kotlin.math.cos(angle).toFloat() * 36f; val y = 50f + kotlin.math.sin(angle).toFloat() * 36f; if (kind == "flower") circle(x, y, 10f) else { val x1 = 50f + kotlin.math.cos(angle).toFloat() * 27f; val y1 = 50f + kotlin.math.sin(angle).toFloat() * 27f; line(x1, y1, x, y) } } }
                "check" -> { line(18f, 52f, 40f, 74f); line(40f, 74f, 84f, 25f) }
                "cross" -> { line(24f, 24f, 76f, 76f); line(76f, 24f, 24f, 76f) }
                "plus", "plus-minus" -> { line(50f, 18f, 50f, 82f); line(18f, 50f, 82f, 50f); if (kind == "plus-minus") line(65f, 82f, 90f, 82f) }
                "minus" -> line(18f, 50f, 82f, 50f)
                "heart" -> { p.moveTo(50f, 82f); p.cubicTo(5f, 52f, 12f, 18f, 36f, 24f); p.cubicTo(46f, 26f, 50f, 38f, 50f, 38f); p.cubicTo(62f, 14f, 91f, 23f, 88f, 47f); p.cubicTo(86f, 61f, 67f, 75f, 50f, 82f); canvas.drawPath(p, stroke) }
                "bookmark" -> { p.moveTo(28f, 15f); p.lineTo(72f, 15f); p.lineTo(72f, 86f); p.lineTo(50f, 68f); p.lineTo(28f, 86f); p.close(); canvas.drawPath(p, stroke) }
                "equals" -> { line(22f, 40f, 78f, 40f); line(22f, 60f, 78f, 60f) }
                "divide" -> { line(20f, 50f, 80f, 50f); canvas.drawCircle(50f, 25f, 5f, fill); canvas.drawCircle(50f, 75f, 5f, fill) }
                "multiply" -> { line(25f, 25f, 75f, 75f); line(75f, 25f, 25f, 75f) }
                "infinity" -> { p.moveTo(50f, 50f); p.cubicTo(12f, 5f, 5f, 80f, 50f, 50f); p.cubicTo(95f, 20f, 88f, 95f, 50f, 50f); canvas.drawPath(p, stroke) }
                "root" -> { p.moveTo(12f, 55f); p.lineTo(30f, 72f); p.lineTo(48f, 20f); p.lineTo(88f, 20f); canvas.drawPath(p, stroke) }
                "parentheses", "brackets", "braces", "quotes" -> { p.moveTo(40f, 15f); p.quadTo(18f, 50f, 40f, 85f); p.moveTo(60f, 15f); p.quadTo(82f, 50f, 60f, 85f); canvas.drawPath(p, stroke) }
                "node", "network", "hierarchy", "connector" -> { circle(50f, 20f, 9f); circle(20f, 78f, 9f); circle(80f, 78f, 9f); line(50f, 29f, 20f, 69f); line(50f, 29f, 80f, 69f); if (kind == "network") { circle(50f, 78f, 8f); line(29f, 78f, 42f, 78f); line(58f, 78f, 71f, 78f) } }
                "blocks", "layers" -> { rect(15f, 15f, 65f, 55f); rect(35f, 40f, 85f, 80f) }
                "chart-bar", "spreadsheet" -> { line(15f, 85f, 88f, 85f); rect(22f, 55f, 35f, 84f); rect(45f, 35f, 58f, 84f); rect(68f, 18f, 81f, 84f) }
                "chart-line", "trend" -> { line(15f, 85f, 15f, 15f); line(15f, 85f, 88f, 85f); p.moveTo(20f, 70f); p.lineTo(42f, 52f); p.lineTo(58f, 61f); p.lineTo(82f, 25f); canvas.drawPath(p, stroke) }
                "chart-pie", "progress" -> { canvas.drawArc(15f, 15f, 85f, 85f, -90f, 260f, false, stroke); line(50f, 50f, 50f, 15f); line(50f, 50f, 84f, 50f) }
                "file", "document", "pdf", "text-lines", "clipboard" -> { rect(25f, 12f, 75f, 88f); line(36f, 35f, 64f, 35f); line(36f, 50f, 64f, 50f); line(36f, 65f, 60f, 65f) }
                "folder" -> { p.moveTo(12f, 30f); p.lineTo(42f, 30f); p.lineTo(50f, 40f); p.lineTo(88f, 40f); p.lineTo(84f, 78f); p.lineTo(16f, 78f); p.close(); canvas.drawPath(p, stroke) }
                "play" -> { p.moveTo(32f, 18f); p.lineTo(78f, 50f); p.lineTo(32f, 82f); p.close(); canvas.drawPath(p, stroke) }
                "pause" -> { rect(28f, 20f, 42f, 80f); rect(58f, 20f, 72f, 80f) }
                "stop" -> rect(22f, 22f, 78f, 78f)
                "image" -> { rect(12f, 18f, 88f, 82f); circle(35f, 38f, 7f); p.moveTo(18f, 74f); p.lineTo(43f, 50f); p.lineTo(57f, 64f); p.lineTo(70f, 48f); p.lineTo(84f, 70f); canvas.drawPath(p, stroke) }
                "audio" -> { line(25f, 40f, 45f, 40f); line(45f, 25f, 45f, 75f); line(45f, 25f, 78f, 15f); line(45f, 75f, 78f, 65f); line(78f, 15f, 78f, 65f) }
                "video" -> { rect(12f, 25f, 88f, 75f); p.moveTo(43f, 38f); p.lineTo(65f, 50f); p.lineTo(43f, 62f); p.close(); canvas.drawPath(p, stroke) }
                "pin" -> { p.moveTo(50f, 88f); p.cubicTo(18f, 50f, 22f, 20f, 50f, 20f); p.cubicTo(78f, 20f, 82f, 50f, 50f, 88f); canvas.drawPath(p, stroke); circle(50f, 45f, 10f) }
                "map", "route" -> { rect(10f, 18f, 90f, 82f); line(37f, 18f, 37f, 82f); line(64f, 18f, 64f, 82f); p.moveTo(18f, 65f); p.lineTo(30f, 42f); p.lineTo(50f, 55f); p.lineTo(76f, 30f); canvas.drawPath(p, stroke) }
                "globe", "compass" -> { circle(50f, 50f, 36f); canvas.drawOval(34f, 14f, 66f, 86f, stroke); line(14f, 50f, 86f, 50f); line(22f, 32f, 78f, 32f); line(22f, 68f, 78f, 68f) }
                "chat", "mail", "bell", "megaphone", "share" -> { rect(12f, 20f, 88f, 70f); line(28f, 40f, 70f, 40f); line(28f, 53f, 58f, 53f); if (kind == "share") { circle(24f, 25f, 6f); circle(76f, 25f, 6f); circle(50f, 78f, 6f); line(30f, 29f, 45f, 70f); line(70f, 29f, 55f, 70f) } }
                "calendar", "date", "agenda" -> { rect(15f, 20f, 85f, 84f); line(15f, 38f, 85f, 38f); line(32f, 12f, 32f, 28f); line(68f, 12f, 68f, 28f); line(32f, 52f, 42f, 52f); line(58f, 52f, 68f, 52f); line(32f, 68f, 42f, 68f) }
                "clock", "alarm", "stopwatch" -> { circle(50f, 54f, 32f); line(50f, 54f, 50f, 32f); line(50f, 54f, 68f, 64f); line(42f, 12f, 58f, 12f) }
                "gear" -> { circle(50f, 50f, 22f); circle(50f, 50f, 8f); for (a in 0 until 8) { val angle = Math.PI * a / 4; val x1 = 50f + kotlin.math.cos(angle).toFloat() * 27f; val y1 = 50f + kotlin.math.sin(angle).toFloat() * 27f; val x2 = 50f + kotlin.math.cos(angle).toFloat() * 39f; val y2 = 50f + kotlin.math.sin(angle).toFloat() * 39f; line(x1, y1, x2, y2) } }
                "monitor", "phone" -> { rect(18f, 18f, 82f, 72f); line(40f, 83f, 60f, 83f); line(50f, 72f, 50f, 83f) }
                "wifi" -> { p.moveTo(12f, 35f); p.quadTo(50f, 0f, 88f, 35f); p.moveTo(27f, 52f); p.quadTo(50f, 30f, 73f, 52f); p.moveTo(42f, 68f); p.quadTo(50f, 60f, 58f, 68f); canvas.drawPath(p, stroke); circle(50f, 82f, 3f) }
                "battery", "chip" -> { rect(18f, 28f, 82f, 76f); rect(82f, 42f, 90f, 62f); for (x in 30..70 step 20) { line(x.toFloat(), 18f, x.toFloat(), 28f); line(x.toFloat(), 76f, x.toFloat(), 86f) } }
                "warning", "info", "help" -> { p.moveTo(50f, 12f); p.lineTo(90f, 84f); p.lineTo(10f, 84f); p.close(); canvas.drawPath(p, stroke); line(50f, 35f, 50f, 58f); circle(50f, 70f, 2f) }
                "lock", "unlock", "shield" -> { rect(20f, 42f, 80f, 86f); p.moveTo(32f, 42f); p.lineTo(32f, 30f); p.quadTo(50f, 5f, 68f, 30f); p.lineTo(68f, 42f); canvas.drawPath(p, stroke) }
                "leaf", "tree", "mountain" -> { p.moveTo(18f, 78f); p.cubicTo(18f, 25f, 72f, 10f, 84f, 18f); p.cubicTo(88f, 72f, 48f, 92f, 18f, 78f); p.close(); canvas.drawPath(p, stroke); line(22f, 76f, 70f, 30f) }
                "cloud", "rain", "moon", "drop" -> { p.moveTo(22f, 66f); p.cubicTo(4f, 42f, 24f, 25f, 40f, 34f); p.cubicTo(50f, 5f, 82f, 22f, 78f, 47f); p.cubicTo(98f, 55f, 85f, 75f, 70f, 75f); p.lineTo(28f, 75f); p.close(); canvas.drawPath(p, stroke) }
                "pencil", "brush", "eraser", "ruler", "scissors" -> { p.moveTo(22f, 76f); p.lineTo(68f, 30f); p.lineTo(82f, 44f); p.lineTo(36f, 90f); p.close(); canvas.drawPath(p, stroke); line(18f, 88f, 35f, 85f) }
                "palette" -> { circle(50f, 50f, 36f); canvas.drawCircle(36f, 38f, 5f, fill); canvas.drawCircle(58f, 30f, 5f, fill); canvas.drawCircle(70f, 52f, 5f, fill); }
                "grid", "table", "blocks" -> { rect(15f, 15f, 85f, 85f); line(38f, 15f, 38f, 85f); line(62f, 15f, 62f, 85f); line(15f, 38f, 85f, 38f); line(15f, 62f, 85f, 62f) }
                "list" -> { for (y in listOf(28f, 50f, 72f)) { circle(22f, y, 3f); line(34f, y, 82f, y) } }
                "tag" -> { p.moveTo(12f, 28f); p.lineTo(58f, 28f); p.lineTo(88f, 58f); p.lineTo(58f, 88f); p.lineTo(12f, 88f); p.close(); canvas.drawPath(p, stroke); circle(30f, 46f, 4f) }
                "filter", "sort" -> { line(15f, 25f, 85f, 25f); line(25f, 50f, 75f, 50f); line(38f, 75f, 62f, 75f) }
                else -> { circle(50f, 50f, 32f); line(20f, 50f, 80f, 50f); line(50f, 20f, 50f, 80f) }
            }
            canvas.restoreToCount(save)
        }
    }

    private fun playVibrationFeedback(view: View? = null): Boolean {
        if (!keyVibrationEnabled) return false
        return runCatching {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator != null && vibrator.hasVibrator()) {
                if (android.os.Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createOneShot(24, 180))
                else vibrator.vibrate(24)
                true
            } else {
                val target = view ?: if (::keysContainer.isInitialized) keysContainer else null
                target?.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP) ?: false
            }
        }.getOrDefault(false)
    }

    private fun playKeyFeedback(view: View) {
        if (keyVibrationEnabled) playVibrationFeedback(view)
        if (keySoundEnabled) playKeyboardSound()
    }

    // Sons curtos sintetizados localmente. Usa o canal de mídia para não depender
    // do volume de sons do sistema/toques, que pode estar desativado no aparelho.
    private fun playKeyboardSound() {
        if (keySoundVolume <= 0) return
        val styleIndex = keySoundStyles.indexOf(keySoundStyle).coerceAtLeast(0)
        val sampleRate = 44100
        val duration = if (styleIndex == 4) 0.075 else 0.050
        val cacheKey = styleIndex to keySoundVolume
        val samples = soundBufferCache.getOrPut(cacheKey) {
            val count = (sampleRate * duration).toInt()
            val generated = ShortArray(count)
            val frequencies = doubleArrayOf(1150.0, 760.0, 260.0, 520.0, 980.0, 1650.0, 430.0, 620.0, 700.0, 1900.0, 340.0, 880.0, 1250.0, 1450.0, 980.0, 500.0, 1050.0, 390.0, 1350.0, 820.0)
            val frequency = frequencies[styleIndex]
            val random = java.util.Random(styleIndex.toLong() * 31L + 7L)
            val amplitude = (if (styleIndex == 15) 0.16 else 0.72) * (keySoundVolume / 100.0)
            for (i in generated.indices) {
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
                generated[i] = (wave * envelope * amplitude * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
            }
            generated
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
        prepareDropdownHeader(true)
        openDropdownTitle = "Volume dos sons"
        dropdownTitle.text = "Volume dos sons"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()

        val initialVolume = keySoundVolume
        val label = TextView(this).apply {
            text = "Volume: ${initialVolume}%"
            setTextColor(pageInkColor())
            textSize = 15f
            setPadding(dp(76), dp(10), dp(16), dp(2))
        }
        val bar = SeekBar(this).apply {
            max = 100
            progress = initialVolume
            contentDescription = "Volume dos sons do teclado"
            val accentList = android.content.res.ColorStateList.valueOf(pageAccentColor())
            progressTintList = accentList
            thumbTintList = accentList
            setPadding(dp(76), 0, dp(16), 0)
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
        actions.addView(stylePageButton(makeBarBtn("Cancelar", "#00000000", pageMutedColor()) {
            keySoundVolume = initialVolume
            showKeyboardSettings()
        }))
        actions.addView(stylePageButton(makeBarBtn("Salvar", "#00000000", pageInkColor()) {
            keySoundVolume = bar.progress.coerceIn(0, 100)
            saveKeyboardSetting("key_sound_volume", keySoundVolume)
            if (keySoundEnabled) playKeyboardSound()
            showKeyboardSettings()
        }, primary = true))
        dropdownGrid.addView(actions)
        dropdownPanel.visibility = View.VISIBLE
        renderToolsRow()
    }

    private fun toggleCtrlModifier() {
        fnArmed = false
        ctrlArmed = !ctrlArmed
        renderKeyboardKeys()
    }

    private fun toggleFnModifier() {
        ctrlArmed = false
        fnArmed = !fnArmed
        renderKeyboardKeys()
    }

    private fun sendCtrlKeyEvent(keyCode: Int) {
        val connection = currentInputConnection ?: return
        val downTime = android.os.SystemClock.uptimeMillis()
        val down = KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, 0, KeyEvent.META_CTRL_ON)
        val up = KeyEvent(downTime, android.os.SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, keyCode, 0, KeyEvent.META_CTRL_ON)
        connection.sendKeyEvent(down)
        connection.sendKeyEvent(up)
    }

    /** Ações dos cantos das teclas Ctrl/Fn (direção do gesto ou item do popup). */
    private fun executeCtrlFnCornerAction(key: String, direction: Int) {
        when {
            key == "CTRL" && direction == 5 -> { keyLayer = 1; renderKeyboardKeys() }
            key == "CTRL" && direction == 3 -> {
                emojiPanelActive = true
                selectedEmojiCategory = "Rostos e emoções"
                characterCollection = "★ Mais usados"
                selectedCharacterCategory = "Rostos e emoções"
                renderKeyboardKeys()
            }
            key == "FN" && direction == 1 && showAccentKey -> {
                keyLayer = if (keyLayer == 2) 0 else 2
                renderKeyboardKeys()
            }
        }
    }

    private fun onKeyTap(key: String) {
        if (key != "ESPAÇO") lastSpaceTapTime = 0L
        if (executeCustomKeyAction(key)) return
        if (key == "CTRL") { toggleCtrlModifier(); return }
        if (key == "FN") { toggleFnModifier(); return }
        var renderAfterModifierPassthrough = false
        if (ctrlArmed) {
            ctrlArmed = false
            val passthrough = key in listOf("ESPAÇO", "↵", "⇧", "⇪", "SHIFT")
            val ctrlCode = if (passthrough) null else UnexpectedGestureEngine.ctrlKeyCodeFor(key)
            if (ctrlCode != null) {
                sendCtrlKeyEvent(ctrlCode)
                renderKeyboardKeys()
                return
            }
            renderAfterModifierPassthrough = true
        } else if (fnArmed) {
            fnArmed = false
            val fnCode = UnexpectedGestureEngine.fnKeyCodeFor(key)
            if (fnCode != null) {
                sendDownUpKeyEvents(fnCode)
                renderKeyboardKeys()
                return
            }
            renderAfterModifierPassthrough = true
        }
        when (key) {
            "⇧", "⇪", "SHIFT" -> {
                shiftState = (shiftState + 1) % 3
                renderKeyboardKeys()
            }
            "?123" -> { keyLayer = 1; renderKeyboardKeys() }
            "1234" -> { keyLayer = 4; renderKeyboardKeys() }
            "!?#" -> { keyLayer = 1; renderKeyboardKeys() }
            "ABC" -> { keyLayer = 0; renderKeyboardKeys() }
            "áé" -> { keyLayer = if (keyLayer == 2) 0 else 2; renderKeyboardKeys() }
            "123" -> { keyLayer = 1; renderKeyboardKeys() }
            "=\\<" -> { keyLayer = 3; renderKeyboardKeys() }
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
            "ESPAÇO" -> commitSpaceWithCorrection()
            "↵" -> handleEnterKey()
            else -> {
                commitTypedText(key)
                updateSuggestions()
                if (keyLayer == 0 && shiftState == 1) {
                    shiftState = 0
                    renderKeyboardKeys()
                }
            }
        }
        if (renderAfterModifierPassthrough) renderKeyboardKeys()
    }

    private fun currentWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(100, 0)?.toString().orEmpty()
        return Regex("[\\p{L}]+$").find(before)?.value.orEmpty()
    }

    // Wrappers mantêm os pontos de chamada existentes durante a extração modular.
    private fun foldWord(value: String): String = TypingTextAlgorithms.foldWord(value)

    private fun matchWordCase(source: String, target: String): String =
        TypingTextAlgorithms.matchWordCase(source, target)

    private fun editDistance(a: String, b: String): Int =
        TypingTextAlgorithms.editDistance(a, b)

    private val correctionCache = LinkedHashMap<String, String?>()
    private val personalWords = linkedSetOf<String>()
    // Dicionário PT-BR grande embutido nos assets (FrequencyWords/CC-BY-SA):
    // lido e indexado em SEGUNDO PLANO, 1×; enquanto não carrega, o dicionário
    // pequeno continua valendo (nada de I/O/fold massivo na thread principal).
    private var bundledPortugueseWords: Map<String, Int>? = null
    private var bundledPortugueseAcceptable: Set<String>? = null
    private var bundledPortugueseByFold: Map<String, List<String>>? = null
    private var bundledLoadStarted = false
    private var foldedCoreDictionaryCache: List<Pair<String, String>>? = null

    private fun invalidateDictionaryCache() {
        foldedCoreDictionaryCache = null
        correctionCache.clear()
    }

    /** Dispara 1× a leitura/indexação do dicionário grande em segundo plano. */
    private fun requestBundledPortugueseDictionary() {
        if (bundledLoadStarted) return
        bundledLoadStarted = true
        thread(name = "teclado-dicionario", isDaemon = true) {
            val parsed = runCatching {
                assets.open("dictionaries/ptbr_gelocci.tsv").bufferedReader().useLines { lines ->
                    TypingLanguageCatalog.parsePortugueseCorpus(lines)
                }
            }.getOrDefault(emptyList())
            val words = LinkedHashMap<String, Int>(parsed.size)
            val acceptable = HashSet<String>()
            parsed.forEach { entry ->
                words[entry.word] = entry.frequency
                if (!entry.correct) acceptable.add(entry.word)
            }
            val byFold = runCatching { TypingLanguageCatalog.foldedIndex(words.keys) }
                .getOrDefault(emptyMap())
            Handler(Looper.getMainLooper()).post {
                bundledPortugueseWords = words
                bundledPortugueseAcceptable = acceptable
                bundledPortugueseByFold = byFold
                // Resultados calculados sem o dicionário grande deixam de valer.
                invalidateDictionaryCache()
                if (::candidateRow.isInitialized) updateSuggestions()
            }
        }
    }

    /** Índice dobrado do dicionário grande: vazio até carregar; nunca bloqueia. */
    private fun bundledByFoldIndex(): Map<String, List<String>> {
        if (keyboardLanguage == "Português") requestBundledPortugueseDictionary()
        return bundledPortugueseByFold ?: emptyMap()
    }

    private fun frequencyOf(word: String): Int =
        bundledPortugueseWords?.get(word.lowercase(Locale.ROOT)) ?: 0

    /** Nível "aceitavel": pode sugerir, nunca ser alvo de correção automática. */
    private fun isAcceptableBundledWord(word: String): Boolean =
        bundledPortugueseAcceptable?.contains(word.lowercase(Locale.ROOT)) == true

    /**
     * Candidato exibível: existe de fato no dicionário PT-BR (núcleo ou lista
     * embutida, qualquer nível), no mapa de correções, ou é pessoal/aprendida.
     * Barra variantes inventadas pelo corretor do sistema ("nâo", "estâ").
     */
    private fun isKnownSuggestion(candidate: String): Boolean {
        val low = candidate.lowercase(Locale.ROOT)
        val corrections = TypingLanguageCatalog.correctionsFor(keyboardLanguage)
        if (corrections.containsKey(low)) return true
        if (corrections.values.any { it.equals(candidate, ignoreCase = true) }) return true
        if (foldedCoreDictionaryWords().any { it.first.equals(candidate, ignoreCase = true) }) return true
        val folded = foldWord(low)
        return bundledByFoldIndex()[folded]?.any { it.equals(candidate, ignoreCase = true) } == true
    }

    // Núcleo curado + pessoal/aprendido: a correção por distância usa só ele
    // (rápida e sem ruído); o dicionário grande alimenta validade, acentos e
    // sugestões de prefixo.
    private fun foldedCoreDictionaryWords(): List<Pair<String, String>> {
        foldedCoreDictionaryCache?.let { return it }
        return (
            TypingLanguageCatalog.commonWordsFor(keyboardLanguage) +
                TypingLanguageCatalog.extendedWordsFor(keyboardLanguage) +
                personalWords +
                learnedWords.keys
            ).map { it to foldWord(it) }.also { foldedCoreDictionaryCache = it }
    }

    private fun previousWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(180, 0)?.toString().orEmpty().trimEnd()
        val withoutCurrent = currentWord().let { current ->
            if (current.isNotEmpty() && before.endsWith(current)) before.dropLast(current.length).trimEnd() else before
        }
        return Regex("[\\p{L}]+$").find(withoutCurrent)?.value.orEmpty()
    }

    private fun candidatesFor(word: String): List<String> {
        if (word.isBlank()) return emptyList()
        val locale = TypingLanguageCatalog.localeFor(keyboardLanguage)
        val low = word.lowercase(locale)
        val folded = foldWord(low)
        val result = linkedSetOf<String>()
        // Ordem de qualidade: mapa explícito → match dobrado exato (acento
        // faltando) → corretor do sistema → prefixo → distância de edição.
        TypingLanguageCatalog.correctionsFor(keyboardLanguage)[low]?.let { result.add(matchWordCase(word, it)) }
        val core = foldedCoreDictionaryWords()
        val byFold = bundledByFoldIndex()
        core.asSequence().filter { it.second == folded }
            .forEach { result.add(matchWordCase(word, it.first)) }
        // Índice O(1) do dicionário grande: nada de varrer 50k por tecla.
        byFold[folded]?.forEach { result.add(matchWordCase(word, it)) }
        // Corretor do sistema só entra se for palavra conhecida do PT-BR
        // (nada de variantes inventadas "nâo"/"estâ").
        if (systemSpellWord == low) systemSpellSuggestions.filter { isKnownSuggestion(it) }
            .forEach { result.add(matchWordCase(word, it)) }
        // Prefixo com teto de coleta: não materializa o dicionário inteiro antes
        // do ranking (o índice guarda as formas mais frequentes primeiro).
        val prefixMatches = linkedSetOf<String>()
        core.asSequence()
            .filter { it.second.startsWith(folded) && it.second != folded }
            .forEach { prefixMatches.add(it.first) }
        if (prefixMatches.size < PREFIX_SCAN_CAP) {
            for ((foldedKey, originals) in byFold) {
                if (foldedKey == folded || !foldedKey.startsWith(folded)) continue
                for (original in originals) {
                    prefixMatches.add(original)
                    if (prefixMatches.size >= PREFIX_SCAN_CAP) break
                }
                if (prefixMatches.size >= PREFIX_SCAN_CAP) break
            }
        }
        TypingTextAlgorithms.rankSuggestions(
            prefixMatches.toList(),
            { learnedWords[it.lowercase(Locale.ROOT)] ?: 0 },
            { frequencyOf(it) }
        ).take(8).forEach { result.add(matchWordCase(word, it)) }
        if (result.size < 5 && folded.length >= 3) {
            val maxDistance = if (folded.length >= 6) 2 else 1
            foldedCoreDictionaryWords().asSequence()
                .filter { kotlin.math.abs(it.second.length - folded.length) <= maxDistance && it.second != folded }
                .map { it.first to editDistance(folded, it.second) }
                .filter { it.second in 1..maxDistance }
                .sortedWith(compareBy<Pair<String, Int>> { it.second }
                    .thenByDescending { learnedWords[it.first.lowercase(Locale.ROOT)] ?: 0 })
                .take(6).forEach { result.add(matchWordCase(word, it.first)) }
        }
        // Nunca sugerir a própria palavra digitada e só formas conhecidas.
        return result.filter { !it.equals(word, ignoreCase = true) && isKnownSuggestion(it) }.take(12)
    }

    private fun confidentCorrection(
        typed: String,
        candidate: String,
        knownCandidate: Boolean = false
    ): Boolean {
        val low = typed.lowercase(TypingLanguageCatalog.localeFor(keyboardLanguage))
        if (TypingLanguageCatalog.correctionsFor(keyboardLanguage).containsKey(low)) return true
        val folded = foldWord(low)
        // Palavra válida (núcleo ou índice O(1) do dicionário grande): não corrige.
        if (foldedCoreDictionaryWords().any { it.second == folded }) return false
        if (bundledByFoldIndex().containsKey(folded)) return false
        val target = foldWord(candidate)
        val distance = editDistance(folded, target)
        return folded.length >= 3 && distance == 1 &&
            (systemSpellWord == low || knownCandidate || candidate in candidatesFor(typed))
    }

    private fun bestCorrection(word: String): String? {
        val w = word.lowercase(TypingLanguageCatalog.localeFor(keyboardLanguage))
        if (correctionCache.containsKey(w)) {
            return correctionCache[w]?.let { matchWordCase(word, it) }
        }
        // A correção automática usa apenas substituições explícitas e confiáveis.
        // A busca aproximada só troca sozinha quando há UM candidato a uma edição
        // de distância, fora do dicionário e confirmado: nunca troca uma palavra
        // válida do dicionário nem escolhe entre alternativas igualmente plausíveis.
        val fromMap = TypingLanguageCatalog.autoCorrectionsFor(keyboardLanguage)[w]
        if (fromMap == null && TypingLanguageCatalog.correctionsFor(keyboardLanguage).containsKey(w)) {
            // Abreviação conhecida (vc, pq, tb...): vira sugestão, mas nunca
            // troca sozinha ao apertar espaço.
            correctionCache[w] = null
            return null
        }
        // Sugestão do corretor do sistema só entra se também for confiável:
        // evita trocar palavra por palpite de dicionário de outro idioma.
        // knownCandidate: o corretor já entra em candidatesFor (sem reentrar).
        val fromSpell = if (systemSpellWord == w) {
            systemSpellSuggestions.firstOrNull()?.takeIf { confidentCorrection(word, it, knownCandidate = true) }
        } else null
        val fromDistance = if (fromMap == null && fromSpell == null) {
            TypingTextAlgorithms.uniqueCloseCandidate(w, candidatesFor(word))
                ?.takeIf { confidentCorrection(word, it, knownCandidate = true) }
        } else null
        // Nível "aceitavel" nunca é alvo de correção automática (só sugestão).
        val result = (fromMap ?: fromSpell ?: fromDistance)
            ?.takeIf { !isAcceptableBundledWord(it) }
        if (correctionCache.size > 500) correctionCache.clear()
        // O cache guarda a forma canônica; a capitalização é aplicada em cada consulta.
        correctionCache[w] = result?.lowercase(Locale.ROOT)
        return result?.let { matchWordCase(word, it) }
    }

    private fun learnWord(word: String) {
        if (isNoPersonalizedLearningField()) return
        val clean = word.trim()
        if (clean.length < 2 || !clean.all { it.isLetter() }) return
        val key = clean.lowercase(Locale.ROOT)
        learnedWords[key] = (learnedWords[key] ?: 0) + 1
        // Limite alto, mas finito: descarta a menos usada p/ não crescer sem fim.
        if (learnedWords.size > MAX_LEARNED_WORDS) {
            learnedWords.entries.minByOrNull { it.value }?.let { learnedWords.remove(it.key) }
        }
        invalidateDictionaryCache()
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("learned_words_${languageKey()}", learnedWords.entries
            .sortedByDescending { it.value }.take(MAX_LEARNED_WORDS).map { it.key }.toSet()).apply()
    }

    private fun learnBigram(previous: String, next: String) {
        if (isNoPersonalizedLearningField()) return
        val key = foldWord(previous)
        if (key.length < 2 || next.length < 2) return
        val list = learnedNextWords.getOrPut(key) { mutableListOf() }
        list.remove(next)
        list.add(0, next)
        while (list.size > 6) list.removeAt(list.lastIndex)
        while (learnedNextWords.size > MAX_LEARNED_BIGRAM_KEYS) learnedNextWords.remove(learnedNextWords.keys.first())
        val saved = learnedNextWords.flatMap { (word, values) -> values.map { "$word|$it" } }.toSet()
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
            .putStringSet("learned_bigrams_${languageKey()}", saved).apply()
    }

    /** Sufixo das preferências de aprendizado do idioma atual. */
    private fun languageKey(): String = when (keyboardLanguage) {
        "Inglês" -> "en"
        "Espanhol" -> "es"
        else -> "pt"
    }

    /**
     * Carrega aprendizado (palavras + bigramas) do idioma atual. Em Português a
     * chave nova é a mesma legada (`_pt`), então dados antigos continuam valendo;
     * EN/ES começam do zero (o legado era rotulado pt e não é copiado).
     */
    private fun loadLearnedForLanguage(prefs: android.content.SharedPreferences) {
        learnedWords.clear()
        learnedNextWords.clear()
        val langKey = languageKey()
        prefs.getStringSet("learned_words_$langKey", emptySet())?.forEach { learnedWords[it] = 1 }
        prefs.getStringSet("learned_bigrams_$langKey", emptySet())?.forEach { entry ->
            val parts = entry.split("|", limit = 2)
            if (parts.size == 2) learnedNextWords.getOrPut(parts[0]) { mutableListOf() }.add(parts[1])
        }
    }


    private fun updateSuggestions() {
        if (!::candidateRow.isInitialized) return
        suggestionHandler.removeCallbacksAndMessages(null)
        suggestionHandler.postDelayed({ renderSuggestionsNow() }, 40)
    }

    private fun renderSuggestionsNow() {
        if (!::candidateRow.isInitialized || !::candidateScroll.isInitialized) return
        candidateRow.removeAllViews()
        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val suggestionSurface = runCatching {
            Color.parseColor(customPaletteComponents["Barra de sugestões"] ?: when (keyboardTheme) {
                "Google" -> "#D3D9E3"
                "Claro" -> "#E5E7EB"
                "CinzaEscuro" -> "#202226"
                "Azul" -> "#172554"
                "Roxo" -> "#2E1065"
                else -> "#15161B"
            })
        }.getOrDefault(if (light) Color.LTGRAY else Color.DKGRAY)
        val suggestionButton = when (keyboardTheme) {
            "Google", "Claro" -> "#FFFFFF"
            "CinzaEscuro" -> "#2E3238"
            "Azul" -> "#1E40AF"
            "Roxo" -> "#4C1D95"
            else -> "#292C34"
        }
        val suggestionAccent = when (keyboardTheme) {
            "Google" -> "#AECBFA"
            "Claro" -> "#2563EB"
            "CinzaEscuro" -> "#2563EB"
            "Azul" -> "#38BDF8"
            "Roxo" -> "#A78BFA"
            else -> "#2563EB"
        }
        val suggestionText = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#F1F3F5")
            light -> Color.parseColor("#202124")
            else -> Color.WHITE
        }
        val suggestionSeparatorColor = Color.parseColor(
            when {
                keyboardTheme == "CinzaEscuro" -> "#363C44"
                light -> "#DADCE0"
                else -> "#41444D"
            }
        )
        fun addSuggestionSeparator() {
            if (candidateRow.childCount == 0) return
            candidateRow.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(1), dp(20)).apply {
                    setMargins(dp(4), 0, dp(4), 0)
                }
                setBackgroundColor(suggestionSeparatorColor)
                contentDescription = null
            })
        }
        // Item de texto integrado (sem caixa): correção em semibold sublinhado na tinta principal.
        fun styleSuggestionItem(button: Button, emphasized: Boolean, underline: Boolean) {
            button.background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
            button.textSize = 14f
            if (emphasized) button.typeface = VisualType.semibold()
            if (underline) button.paintFlags = button.paintFlags or Paint.UNDERLINE_TEXT_FLAG
            button.setTextColor(suggestionText)
            button.setPadding(dp(VisualSpacing.S3), 0, dp(VisualSpacing.S3), 0)
            button.minHeight = dp(42)
            button.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)
            )
        }
        candidateScroll.setBackgroundColor(suggestionSurface)
        candidateRow.setBackgroundColor(suggestionSurface)
        if (settingsPageActive) {
            candidateScroll.visibility = View.GONE
            return
        }
        if (emojiPanelActive) {
            // Painel de caracteres aberto: sem faixa de sugestões de palavras;
            // o painel começa onde a faixa ficava e ganha essa altura.
            candidateScroll.visibility = View.GONE
            return
        }
        if (!suggestionsEnabled) {
            // Não recolhe a faixa: mantém o espaço fixo acima das teclas.
            candidateScroll.visibility = View.VISIBLE
            return
        }
        candidateScroll.visibility = View.VISIBLE
        if (isSensitiveInputField()) {
            val shield = TextView(this).apply {
                text = "Campo protegido"
                gravity = Gravity.CENTER
                setTextColor(
                    when {
                        keyboardTheme == "CinzaEscuro" -> Color.parseColor("#A7AEBA")
                        light -> Color.parseColor("#5F6368")
                        else -> Color.parseColor("#B8BBC3")
                    }
                )
                textSize = 12f
                minHeight = dp(42)
                setPadding(dp(VisualSpacing.S3), 0, dp(VisualSpacing.S3), 0)
                isClickable = false
                isFocusable = false
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)
                )
            }
            candidateRow.addView(shield)
            return
        }
        val ic = currentInputConnection
        val before = ic?.getTextBeforeCursor(220, 0)?.toString().orEmpty()
        TypingMathEvaluator.evaluateTrailing(before)?.let { (rawExpr, resultText) ->
            val mathChip = makeBarBtn("= $resultText", suggestionAccent, suggestionText) {
                val connection = currentInputConnection ?: return@makeBarBtn
                connection.beginBatchEdit()
                try {
                    connection.deleteSurroundingText(rawExpr.length, 0)
                    commitTypedText(resultText)
                } finally {
                    connection.endBatchEdit()
                }
                updateSuggestions()
            }.apply {
                setOnLongClickListener {
                    val connection = currentInputConnection ?: return@setOnLongClickListener true
                    val baseExpr = rawExpr.removeSuffix("=").trimEnd()
                    connection.beginBatchEdit()
                    try {
                        connection.deleteSurroundingText(rawExpr.length, 0)
                        commitTypedText("$baseExpr = $resultText")
                    } finally {
                        connection.endBatchEdit()
                    }
                    updateSuggestions()
                    true
                }
            }
            styleSuggestionItem(mathChip, emphasized = true, underline = false)
            addSuggestionSeparator()
            candidateRow.addView(mathChip)
        }
        val locale = TypingLanguageCatalog.localeFor(keyboardLanguage)
        val trimmed = before.trimEnd()
        // Uma única leitura do campo fornece palavra atual e anterior. Antes,
        // currentWord() e previousWord() faziam chamadas IPC adicionais ao app.
        val rawWord = Regex("[\\p{L}]+$").find(trimmed)?.value.orEmpty()
        val word = rawWord.lowercase(locale)
        requestSystemSpellCheck(word)
        val previous = run {
            val withoutCurrent = if (rawWord.isNotEmpty() && trimmed.endsWith(rawWord))
                trimmed.dropLast(rawWord.length).trimEnd() else trimmed
            Regex("[\\p{L}]+$").find(withoutCurrent)?.value.orEmpty()
        }
        val langCorrections = TypingLanguageCatalog.correctionsFor(keyboardLanguage)
        val langPredictions = TypingLanguageCatalog.nextWordPredictionsFor(keyboardLanguage)
        val langFallback = TypingLanguageCatalog.nextWordFallbackFor(keyboardLanguage)
        val choices = linkedSetOf<String>()
        var candidatePool: List<String> = emptyList()
        if (word.isBlank()) {
            learnedNextWords[foldWord(previous)]?.forEach { choices.add(it) }
            langPredictions[foldWord(previous)]?.forEach { choices.add(it) }
            if (choices.isEmpty()) langPredictions[previous.lowercase(locale)]?.forEach { choices.add(it) }
            langFallback.take(8).forEach { choices.add(it) }
        } else {
            // Pool calculado 1× e reaproveitado na ênfase de cada sugestão.
            candidatePool = candidatesFor(rawWord)
            candidatePool.forEach { if (!it.equals(rawWord, true)) choices.add(it) }
            if (choices.size < 8) langFallback.filter { foldWord(it).startsWith(foldWord(word)) }.forEach { choices.add(it) }
        }

        // Só sinaliza correção com o cursor NA palavra (depois do espaço, não).
        val flaggedWord = when {
            word.isNotBlank() && (langCorrections.containsKey(word) || bestCorrection(word) != null || (systemSpellWord == word && systemSpellSuggestions.isNotEmpty())) -> word
            else -> ""
        }
        if (flaggedWord.isNotBlank()) {
            val best = bestCorrection(flaggedWord)
            val warningLabel = if (best != null && best != flaggedWord) "⚠ " + flaggedWord + " → " + best else "⚠ " + flaggedWord
            val warning = makeBarBtn(warningLabel, suggestionAccent) {
                showWordCorrections(flaggedWord)
            }.apply {
                setOnLongClickListener {
                    personalWords.add(flaggedWord)
                    invalidateDictionaryCache()
                    getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                        .putStringSet("personal_words_pt", personalWords.toSet()).apply()
                    correctionCache.remove(flaggedWord)
                    Toast.makeText(this@SuperKeyboardService, "Palavra adicionada ao dicionário pessoal", Toast.LENGTH_SHORT).show()
                    updateSuggestions()
                    true
                }
            }
            styleSuggestionItem(warning, emphasized = true, underline = false)
            addSuggestionSeparator()
            candidateRow.addView(warning)
        }

        if (word.isBlank() && choices.isEmpty()) langFallback.take(6).forEach { choices.add(it) }
        // A faixa permanece visível mesmo sem palavras sugeridas.
        candidateScroll.visibility = View.VISIBLE
        choices.take(6).forEach { candidate ->
            val isCorrection = word.isNotBlank() &&
                confidentCorrection(rawWord, candidate, knownCandidate = candidate in candidatePool)
            val button = makeBarBtn(candidate, if (isCorrection) suggestionAccent else suggestionButton, if (isCorrection && (keyboardTheme == "Claro" || keyboardTheme == "CinzaEscuro")) Color.WHITE else suggestionText) {
                val connection = currentInputConnection ?: return@makeBarBtn
                val previousWord = previous
                connection.beginBatchEdit()
                try {
                    if (word.isNotBlank()) connection.deleteSurroundingText(rawWord.length, 0)
                    commitTypedText(candidate)
                    learnWord(candidate)
                    learnBigram(previousWord, candidate)
                    lastCorrection = null
                    // A substituição e o espaço são uma única edição para evitar cursor intermediário.
                    commitText(" ")
                } finally {
                    connection.endBatchEdit()
                }
                updateSuggestions()
            }
            styleSuggestionItem(button, emphasized = isCorrection, underline = isCorrection)
            addSuggestionSeparator()
            candidateRow.addView(button)
        }
    }

    /**
     * Troca a palavra SOB o cursor por [chosen], atomicamente e pelo tamanho
     * real do texto antes do cursor. Se o cursor já estiver depois de um
     * espaço/pontuação (palavra completada), não mexe em nada: correção só
     * com o cursor na palavra. Retorna false quando nada foi alterado.
     */
    private fun replaceWordBeforeCursor(word: String, chosen: String): Boolean {
        val ic = currentInputConnection ?: return false
        val before = ic.getTextBeforeCursor(word.length, 0)?.toString().orEmpty()
        if (before.isEmpty() || !before.equals(word, ignoreCase = true)) return false
        ic.beginBatchEdit()
        try {
            ic.deleteSurroundingText(before.length, 0)
            ic.commitText(chosen, 1)
        } finally {
            ic.endBatchEdit()
        }
        return true
    }

    private fun showWordCorrections(word: String) {
        val normalized = word.lowercase(TypingLanguageCatalog.localeFor(keyboardLanguage))
        val options = linkedSetOf<String>()
        if (systemSpellWord == normalized) {
            systemSpellSuggestions.forEach { options.add(matchWordCase(word, it)) }
        }
        TypingLanguageCatalog.correctionsFor(keyboardLanguage)[normalized]?.let { options.add(matchWordCase(word, it)) }
        bestCorrection(word)?.let { if (!it.equals(word, true)) options.add(it) }
        candidatesFor(word).filter { !it.equals(word, true) }.forEach { options.add(it) }
        // Só palavras conhecidas (dicionário/mapa/aprendidas/pessoais): nada de
        // variantes inventadas pelo corretor do sistema ("nâo", "estâ"...).
        val known = options.filter { isKnownSuggestion(it) }
        if (known.isEmpty()) {
            Toast.makeText(this, "Não encontrei uma correção segura para essa palavra.", Toast.LENGTH_SHORT).show()
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Corrigir “$word”")
            .setItems(known.toTypedArray()) { _, index ->
                val chosen = known.elementAt(index)
                if (replaceWordBeforeCursor(word, chosen)) {
                    learnWord(chosen)
                    learnBigram(previousWord(), chosen)
                    correctionCache.remove(normalized)
                }
                updateSuggestions()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun commitSpaceWithCorrection() {
        val ic = currentInputConnection
        val word = currentWord()
        val previous = previousWord()
        val now = System.currentTimeMillis()
        if (doubleSpacePeriodEnabled && !isSensitiveInputField() && word.isBlank() && (now - lastSpaceTapTime) in 1..450) {
            val before = ic?.getTextBeforeCursor(3, 0)?.toString().orEmpty()
            if (before.length >= 2 && before.endsWith(" ") && before[before.length - 2].isLetterOrDigit()) {
                ic?.deleteSurroundingText(1, 0)
                commitText(". ")
                lastSpaceTapTime = 0L
                updateSuggestions()
                return
            }
        }

        // Corrige somente a palavra atual; não reescreve frases automaticamente.
        val corrected = if (autoCorrectEnabled && !isSensitiveInputField() && word.isNotBlank()) {
            bestCorrection(word)?.takeIf { !it.equals(word, true) }
        } else null
        if (corrected != null && ic != null) {
            // Substituição + espaço numa única edição atômica: sem estado
            // intermediário (nem região de composição do app) entre o delete e
            // o commit, que duplicava letra ("vvocê").
            ic.beginBatchEdit()
            try {
                ic.deleteSurroundingText(word.length, 0)
                ic.commitText(corrected, 1)
                ic.commitText(" ", 1)
            } finally {
                ic.endBatchEdit()
            }
            lastCorrection = word to (corrected + " ")
            learnWord(corrected)
        } else {
            if (word.isNotBlank()) learnWord(word)
            lastCorrection = null
            commitText(" ")
        }

        lastSpaceTapTime = now
        val completed = lastCorrection?.second?.removeSuffix(" ") ?: word
        if (completed.isNotBlank()) learnBigram(previous, completed)
        updateSuggestions()
    }

    private fun launchVoiceInput() {
        runCatching { startActivity(Intent(this, SpeechCaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Toast.makeText(this, "Não foi possível abrir o reconhecimento de voz.", Toast.LENGTH_SHORT).show() }
    }
    private fun translateCurrentText() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        val source = selected?.takeIf { it.isNotBlank() } ?: ic.getTextBeforeCursor(500, 0)?.toString().orEmpty()
        if (source.isBlank()) { Toast.makeText(this, "Digite ou selecione um texto para traduzir.", Toast.LENGTH_SHORT).show(); return }
        val languages = arrayOf("Inglês", "Espanhol", "Português")
        val codes = arrayOf("en", "es", "pt")
        android.app.AlertDialog.Builder(this).setTitle("Traduzir texto")
            .setMessage("O texto será enviado ao serviço MyMemory para tradução. Escolha o idioma de destino.")
            .setItems(languages) { _, index ->
                Thread {
                    try {
                        val encoded = java.net.URLEncoder.encode(source, "UTF-8")
                        val url = java.net.URL("https://api.mymemory.translated.net/get?q=" + encoded + "&langpair=pt%7C" + codes[index])
                        val conn = url.openConnection() as java.net.HttpURLConnection
                        conn.connectTimeout = 10000
                        conn.readTimeout = 10000
                        val translated = org.json.JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getJSONObject("responseData").getString("translatedText")
                        conn.disconnect()
                        Handler(Looper.getMainLooper()).post {
                            android.app.AlertDialog.Builder(this).setTitle("Tradução · " + languages[index]).setMessage(translated)
                                .setPositiveButton("Inserir") { _, _ -> if (!selected.isNullOrBlank()) ic.commitText(translated, 1) else commitTypedText(translated) }
                                .setNegativeButton("Fechar", null).show()
                        }
                    } catch (_: Exception) { Handler(Looper.getMainLooper()).post { Toast.makeText(this, "Falha na tradução. Verifique a conexão.", Toast.LENGTH_LONG).show() } }
                }.start()
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun captureClipboardText() {
        val manager = clipboardManager ?: return
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val isSensitive = runCatching {
                manager.primaryClipDescription?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false)
            }.getOrDefault(false) ?: false
            if (isSensitive) return
        }
        val value = runCatching { if (manager.hasPrimaryClip() && manager.primaryClip!!.itemCount > 0) manager.primaryClip!!.getItemAt(0).coerceToText(this).toString() else "" }.getOrDefault("")
        if (value.isNotBlank() && getSharedPreferences("teclado_midia", Context.MODE_PRIVATE).getString("clip_0", null) != value) saveMediaHistory(value)
    }

    private fun undoLastCorrection(): Boolean {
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

    private fun deletePreviousWord() {
        val before = currentInputConnection?.getTextBeforeCursor(100,0)?.toString().orEmpty()
        val count = before.takeLastWhile { !it.isWhitespace() }.length
        if (count > 0) currentInputConnection?.deleteSurroundingText(count,0)
        updateSuggestions()
    }
    private fun decodeSwipePath(path: List<PointF>): String {
        if (path.isEmpty() || swipeKeyRects.isEmpty()) return ""
        val out = StringBuilder()
        var previous = ""
        val maxDistance = dp(31).toFloat()

        // Interpola os pontos para não perder letras quando o Android entrega
        // poucos eventos ACTION_MOVE durante um deslize rápido.
        val sampled = ArrayList<PointF>()
        sampled.add(path.first())
        path.zipWithNext().forEach { (a, b) ->
            val dx = b.x - a.x
            val dy = b.y - a.y
            val length = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
            val steps = (length / dp(7).toFloat()).toInt().coerceAtLeast(1)
            for (i in 1..steps) {
                val t = i.toFloat() / steps
                sampled.add(PointF(a.x + dx * t, a.y + dy * t))
            }
        }

        sampled.forEach { point ->
            val nearest = swipeKeyRects.entries.minByOrNull { (_, rect) ->
                val dx = point.x - rect.centerX()
                val dy = point.y - rect.centerY()
                dx * dx + dy * dy
            } ?: return@forEach
            val rect = nearest.value
            val distance = kotlin.math.hypot(
                (point.x - rect.centerX()).toDouble(),
                (point.y - rect.centerY()).toDouble()
            )
            // O limite menor evita que espaços entre teclas sejam classificados
            // como letras distantes e gerem sequências aleatórias.
            if (distance <= maxDistance && nearest.key != previous) {
                out.append(nearest.key)
                previous = nearest.key
            }
        }
        val raw = out.toString().lowercase(TypingLanguageCatalog.localeFor(keyboardLanguage))
        if (raw.length < 2) return raw
        val match = TypingLanguageCatalog.commonWordsFor(keyboardLanguage).asSequence()
            .filter { kotlin.math.abs(it.length - raw.length) <= 2 }
            .map { it to editDistance(raw, it) }
            .filter { it.second <= maxOf(1, raw.length / 3) }
            .sortedWith(compareBy<Pair<String, Int>> { it.second }.thenBy { kotlin.math.abs(it.first.length - raw.length) })
            .firstOrNull()
        return match?.first ?: raw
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
                val selected = runCatching { ic.getSelectedText(0)?.toString() }.getOrNull()
                if (!selected.isNullOrEmpty()) {
                    ic.beginBatchEdit()
                    try { ic.commitText("", 1) } finally { ic.endBatchEdit() }
                    lastCorrection = null
                } else if (!undoLastCorrection()) {
                    // Apaga um ponto de código Unicode inteiro (inclusive emojis).
                    val deleted = runCatching { ic.deleteSurroundingTextInCodePoints(1, 0) }.getOrDefault(false)
                    if (!deleted) {
                        val fallback = runCatching { ic.deleteSurroundingText(1, 0) }.getOrDefault(false)
                        if (!fallback) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                    }
                }
                updateSuggestions()
            }
        }
        val repeater = object : Runnable {
            override fun run() { deleteOne(); repeatHandler.postDelayed(this, 85) }
        }
        var downX = 0f
        var downY = 0f
        var swipeDeleted = false
        btn.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    downX = ev.rawX
                    downY = ev.rawY
                    swipeDeleted = false
                    lastSpaceTapTime = 0L
                    playKeyFeedback(v)
                    deleteOne()
                    repeatHandler.postDelayed(repeater, 420)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!swipeDeleted && (ev.rawX - downX) < -dp(36) && kotlin.math.abs(ev.rawY - downY) < dp(32)) {
                        swipeDeleted = true
                        repeatHandler.removeCallbacks(repeater)
                        deletePreviousWord()
                        playVibrationFeedback(v)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    repeatHandler.removeCallbacks(repeater)
                    if (!swipeDeleted) v.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    repeatHandler.removeCallbacks(repeater)
                    true
                }
                else -> true
            }
        }
    }

    private fun sendEditorShortcut(keyCode: Int) {
        val ic = currentInputConnection ?: return
        ic.sendKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0, KeyEvent.META_CTRL_ON))
        ic.sendKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0, KeyEvent.META_CTRL_ON))
    }

    private fun showFindReplaceDialog() {
        prepareDropdownHeader(true)
        openDropdownTitle = "Localizar / substituir"
        dropdownTitle.text = "Localizar e substituir"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        dropdownGrid.addView(gboardNote("Substitui todas as ocorrências encontradas no trecho de texto disponibilizado pelo aplicativo", indentDp = 16))
        val findInput = stylePageField(EditText(this).apply {
            this.hint = "Texto para localizar"
            setSingleLine(true)
        })
        val replaceInput = stylePageField(EditText(this).apply {
            this.hint = "Substituir por"
            setSingleLine(true)
        })
        dropdownGrid.addView(findInput)
        dropdownGrid.addView(replaceInput)
        dropdownGrid.addView(gboardPageRow(0x103F63, "Substituir tudo") { // search_24_regular
            val needle = findInput.text.toString()
            val replacement = replaceInput.text.toString()
            val ic = currentInputConnection
            val extracted = ic?.getExtractedText(ExtractedTextRequest(), 0)
            if (ic == null || extracted?.text == null || needle.isEmpty()) {
                Toast.makeText(this, "Informe um texto para localizar", Toast.LENGTH_SHORT).show()
            } else {
                val source = extracted.text.toString()
                val updated = source.replace(needle, replacement)
                if (updated == source) {
                    Toast.makeText(this, "Nenhuma ocorrência encontrada", Toast.LENGTH_SHORT).show()
                } else {
                    ic.beginBatchEdit()
                    ic.setSelection(extracted.startOffset, extracted.startOffset + source.length)
                    ic.commitText(updated, 1)
                    ic.endBatchEdit()
                    Toast.makeText(this, "Substituições aplicadas", Toast.LENGTH_SHORT).show()
                }
            }
        })
        dropdownGrid.addView(gboardPageRow(0x101B23, "Fechar") { // dismiss_24_regular
            if (ribbonExpanded) openWordRibbonCategory(activeRibbonCategory) else closeDropdown()
        })
        dropdownPanel.visibility = View.VISIBLE
        renderToolsRow()
    }

    private fun showEditorPanel() {
        prepareDropdownHeader(true)
        dropdownTitle.text = "Painel de edição"
        dropdownGrid.removeAllViews()
        val hint = TextView(this).apply {
            text = "Cursor, seleção precisa e ações de texto — separado da tecla apagar"
            setTextColor(Color.LTGRAY)
            textSize = 11f
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }
        dropdownGrid.addView(hint)
        var row: LinearLayout? = null
        fun addAction(label: String, callback: () -> Unit) {
            if (row == null || row!!.childCount >= 3) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                dropdownGrid.addView(row)
            }
            val button = makeBarBtn(label, "#263449", callback).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
            }
            row?.addView(button)
        }
        fun moveCursor(key: Int) = sendDownUpKeyEvents(key)
        fun selectRange(toStart: Boolean) {
            val ic = currentInputConnection ?: return
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0) ?: return
            val cursor = extracted.startOffset + extracted.selectionEnd
            val before = ic.getTextBeforeCursor(100000, 0)?.length ?: extracted.selectionEnd
            val target = if (toStart) (cursor - before).coerceAtLeast(0) else cursor + (ic.getTextAfterCursor(100000, 0)?.length ?: 0)
            ic.setSelection(if (toStart) target else cursor, if (toStart) cursor else target)
        }
        addAction("← Cursor", { moveCursor(KeyEvent.KEYCODE_DPAD_LEFT) })
        addAction("Cursor →", { moveCursor(KeyEvent.KEYCODE_DPAD_RIGHT) })
        addAction("↑ Linha", { moveCursor(KeyEvent.KEYCODE_DPAD_UP) })
        addAction("↓ Linha", { moveCursor(KeyEvent.KEYCODE_DPAD_DOWN) })
        addAction("Selecionar início", { selectRange(true) })
        addAction("Selecionar fim", { selectRange(false) })
        addAction("Selecionar palavra", {
            val ic = currentInputConnection
            val extracted = ic?.getExtractedText(ExtractedTextRequest(), 0)
            if (ic != null && extracted != null) {
                val text = extracted.text?.toString().orEmpty()
                val cursor = extracted.selectionEnd.coerceIn(0, text.length)
                var start = cursor
                var end = cursor
                while (start > 0 && text[start - 1].isLetterOrDigit()) start--
                while (end < text.length && text[end].isLetterOrDigit()) end++
                if (end > start) ic.setSelection(extracted.startOffset + start, extracted.startOffset + end)
            }
        })
        addAction("Selecionar linha", {
            val ic = currentInputConnection
            val extracted = ic?.getExtractedText(ExtractedTextRequest(), 0)
            if (ic != null && extracted != null) {
                val text = extracted.text?.toString().orEmpty()
                val cursor = extracted.selectionEnd.coerceIn(0, text.length)
                val start = (text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)) + 1).coerceAtLeast(0)
                val nextBreak = text.indexOf('\n', cursor)
                val end = if (nextBreak >= 0) nextBreak else text.length
                if (end > start) ic.setSelection(extracted.startOffset + start, extracted.startOffset + end)
            }
        })
        addAction("Apagar seleção", { currentInputConnection?.commitText("", 1) })
        addAction("Localizar / substituir", { showFindReplaceDialog() })
        addAction("Contar palavras", {
            val txt = getFullFieldText()
            val count = if (txt.isBlank()) 0 else txt.trim().split(Regex("\\s+")).size
            Toast.makeText(this, "$count palavras · ${txt.length} caracteres", Toast.LENGTH_SHORT).show()
        })
        addAction("Fechar", {
            if (ribbonExpanded) openWordRibbonCategory(activeRibbonCategory) else closeDropdown()
        })
        dropdownPanel.visibility = View.VISIBLE
        renderToolsRow()
    }

    
// ==================== ABAS E FERRAMENTAS DA BARRA ====================
    private fun getTabs(): List<FuncTab> = listOf(
        FuncTab("texto", "Texto",
            listOf(
                "Negrito" to { toggleInlineStyle("Negrito") },
                "Itálico" to { toggleInlineStyle("Itálico") },
                "Sublinhado" to { toggleInlineStyle("Sublinhado") },
                "Tachado" to { toggleInlineStyle("Riscado") }
            ),
            listOf(
                ToolGroup("Transferência ▾", listOf(
                    "📋 Copiar" to { currentInputConnection?.performContextMenuAction(android.R.id.copy) },
                    "✂ Recortar" to { currentInputConnection?.performContextMenuAction(android.R.id.cut) },
                    "📥 Colar" to { currentInputConnection?.performContextMenuAction(android.R.id.paste) },
                    "☑ Selecionar Tudo" to { currentInputConnection?.performContextMenuAction(android.R.id.selectAll) }
                )),
                ToolGroup("Estilos do texto ▾", listOf(
                    "Aa Fontes" to { showRibbonPickerPanel("fontes") },
                    "↕ Tamanho da fonte" to { showRibbonPickerPanel("tamanho") },
                    "Limpar estilo" to { sendRichTextCommand("clear") { transformSel { stripUnicodeStyles(it) } } }
                )),
                ToolGroup("Família tipográfica ▾", listOf(
                    "Sans-serif" to { applyNativeFontFamily("sans-serif") },
                    "Serifada" to { applyNativeFontFamily("serif") },
                    "Monoespaçada" to { applyNativeFontFamily("monospace") },
                    "Condensada" to { applyNativeFontFamily("condensed") },
                    "Leve" to { applyNativeFontFamily("light") },
                    "Média" to { applyNativeFontFamily("medium") },
                    "Preta" to { applyNativeFontFamily("black") },
                    "Cursiva" to { applyNativeFontFamily("cursive") },
                    "Casual" to { applyNativeFontFamily("casual") }
                )),
                ToolGroup("Cor ▾", listOf(
                    "🅰 Cor da letra" to { showTextColorPicker("text_color") },
                    "🅰 Cor de fundo" to { showTextColorPicker("background_color") }
                )),
                ToolGroup("Texto+ ▾", listOf(
                    "ˣ² Sobrescrito" to { sendRichTextCommand("sup") { transformSel { toSuperscript(it) } } },
                    "ₓ₂ Subscrito" to { sendRichTextCommand("sub") { transformSel { toSubscript(it) } } },
                    "MAIÚSCULAS" to { transformSel { it.uppercase() } },
                    "minúsculas" to { transformSel { it.lowercase() } },
                    "Primeira Maiúscula" to { transformSel { it.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } } } },
                    "iNVERTER" to { transformSel { it.map { c -> if (c.isUpperCase()) c.lowercaseChar() else c.uppercaseChar() }.joinToString("") } },
                    "==Destaque==" to { transformSel { "==$it==" } }
                )),
                ToolGroup("Títulos e código ▾", listOf(
                    "H1 (# )" to { commitText("# ") },
                    "H2 (## )" to { commitText("## ") },
                    "H3 (### )" to { commitText("### ") },
                    "H4 (#### )" to { commitText("#### ") },
                    "`Código Inline`" to { transformSel { "`$it`" } },
                    "```Bloco Código" to { commitText("```javascript\n// código\n```\n") }
                )),
                ToolGroup("Textos rápidos ▾", listOf(
                    "• Virar Lista" to { transformSel { it.split("\n").joinToString("\n") { l -> "• ${l.trim()}" } } },
                    "👔 Saudação Formal" to { commitText("Prezado(a), conforme alinhado:\n") }
                ))
            )
        ),
        FuncTab("paragrafo", "Parágrafo", emptyList(), listOf(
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
            ToolGroup("Alinhamento ▾", listOf(
                "Alinhar à esquerda" to { applyParagraphCommand("align", "left") { applyHtmlAlignment("left") } },
                "Centralizar" to { applyParagraphCommand("align", "center") { applyHtmlAlignment("center") } },
                "Alinhar à direita" to { applyParagraphCommand("align", "right") { applyHtmlAlignment("right") } }
            )),
            ToolGroup("Recuo & Organização ▾", listOf(
                "↦ Aumentar recuo" to { applyParagraphCommand("indent") { commitText("    ") } },
                "↤ Diminuir recuo" to { applyParagraphCommand("outdent") { transformSel { it.lines().joinToString("\n") { line -> line.removePrefix("    ") } } } },
                "• Lista com marcadores" to { applyParagraphCommand("bullet") { applyListFallback("• ") } },
                "❝ Citação" to { applyParagraphCommand("quote") { applyListFallback("> ") } },
                "↵ Nova linha" to { commitText("\n") },
                "Espaço entre blocos" to { commitText("\n\n") }
            )),
            ToolGroup("Espaçamento entre linhas ▾", listOf(
                "Espaçamento 1,0" to { applyParagraphCommand("line_spacing", "1.0") { showNativeParagraphOnlyMessage() } },
                "Espaçamento 1,5" to { applyParagraphCommand("line_spacing", "1.5") { showNativeParagraphOnlyMessage() } },
                "Espaçamento 2,0" to { applyParagraphCommand("line_spacing", "2.0") { showNativeParagraphOnlyMessage() } }
            )),
            ToolGroup("Títulos de parágrafo ▾", listOf(
                "Título 1" to { applyParagraphCommand("heading", "26") { applyMarkdownHeading(1) } },
                "Título 2" to { applyParagraphCommand("heading", "21") { applyMarkdownHeading(2) } },
                "Título 3" to { applyParagraphCommand("heading", "18") { applyMarkdownHeading(3) } },
                "Título 4" to { applyParagraphCommand("heading", "16") { applyMarkdownHeading(4) } },
                "Texto normal" to { applyParagraphCommand("clear") { applyMarkdownHeading(0) } }
            )),
            ToolGroup("Estrutura e separação ▾", listOf(
                "Centralizar (HTML)" to { applyHtmlAlignment("center") }
            ))
        )),
        FuncTab("blocos", "Blocos", emptyList(), listOf(
            // Blocos do menu do Notion que faltavam (fotos de Fernando).
            // Modelos de texto estruturados: funcionam hoje como
            // Markdown/HTML e os comentários <!-- nexus:... --> marcam o
            // tipo do bloco para o app de anotação dele interpretar depois.
            ToolGroup("Blocos básicos ▾", listOf(
                "Título 4" to { commitText("#### ") },
                "Página" to { commitText("<!-- nexus:pagina -->\n[[Nova página]]\n") },
                "Link para a página" to { commitText("[[Página]] ") }
            )),
            ToolGroup("Estrutura de blocos ▾", listOf(
                "— Divisor" to { commitText("\n────────────────────────\n") },
                "▶ Seção / Toggle" to { commitText("<details>\n<summary>Título</summary>\nConteúdo...\n</details>\n") },
                "◫ 2 Colunas" to { commitText("[Coluna 1]  |  [Coluna 2]\n") }
            )),
            ToolGroup("Callouts (13) ▾", listOf(
                "note","abstract","info","todo","tip","success","question","warning","failure","danger","bug","example","quote"
            ).map { t -> "[!$t]" to { commitText("> [!$t]+ ${t.uppercase()}\n> Conteúdo...\n") } }),
            ToolGroup("Quadros e cronogramas ▾", listOf(
                "🗂 Kanban" to { commitText("🔴 A Fazer:\n- [ ] Tarefa 1\n\n🟡 Fazendo:\n- [/] Tarefa 2\n\n🟢 Feito:\n- [x] Tarefa 3\n") },
                "📅 Calendário" to { commitText("📅 Dom | Seg | Ter | Qua | Qui | Sex | Sáb\n") },
                "⏳ Timeline" to { commitText("⏳ [████ Fase 1 ████] → [████ Fase 2 ████]\n") }
            )),
            ToolGroup("Base de dados ▾", listOf(
                "Base de dados" to { commitText("<!-- nexus:base-de-dados -->\n| Nome | Status | Data |\n| :--- | :--- | :--- |\n| Item 1 | A fazer |  |\n| Item 2 | Fazendo |  |\n| Item 3 | Feito |  |\n") },
                "Visualização em tabela" to { commitText("<!-- nexus:visualizacao tipo=\"tabela\" -->\n| Nome | Status |\n| :--- | :--- |\n| Item 1 | A fazer |\n| Item 2 | Feito |\n") },
                "Visualização em quadro" to { commitText("<!-- nexus:visualizacao tipo=\"quadro\" -->\n🔴 A Fazer:\n- [ ] Item 1\n\n🟡 Fazendo:\n- [/] Item 2\n\n🟢 Feito:\n- [x] Item 3\n") },
                "Visualização em galeria" to { commitText("<!-- nexus:visualizacao tipo=\"galeria\" -->\n| 🖼 Cartão 1 | 🖼 Cartão 2 |\n| :--- | :--- |\n| Descrição | Descrição |\n") },
                "Visualização em lista" to { commitText("<!-- nexus:visualizacao tipo=\"lista\" -->\n- **Item 1** · A fazer\n- **Item 2** · Fazendo\n- **Item 3** · Feito\n") },
                "Visualização em calendário" to { commitText("<!-- nexus:visualizacao tipo=\"calendario\" -->\n📅 Dom | Seg | Ter | Qua | Qui | Sex | Sáb\n| :--- | :--- | :--- | :--- | :--- | :--- | :--- |\n|  |  |  |  |  |  |  |\n") },
                "Visualização em linha do tempo" to { commitText("<!-- nexus:visualizacao tipo=\"linha-do-tempo\" -->\n⏳ [████ Fase 1 ████] → [████ Fase 2 ████] → [████ Fase 3 ████]\n") },
                "Visualização em mapa" to { commitText("<!-- nexus:visualizacao tipo=\"mapa\" -->\n📍 Local 1 — endereço\n📍 Local 2 — endereço\n") },
                "Visualização vinculada" to { commitText("<!-- nexus:visualizacao-vinculada fonte=\"Base de dados\" -->\n```dataview\nTABLE status, data FROM [[Base de dados]]\n```\n") },
                "Gráfico de barras" to { commitText("<!-- nexus:grafico tipo=\"barras\" -->\n```mermaid\nxychart-beta\n  title \"Gráfico de barras\"\n  x-axis [Item 1, Item 2, Item 3]\n  bar [10, 20, 15]\n```\n") },
                "Gráfico de barras horizontais" to { commitText("<!-- nexus:grafico tipo=\"barras-horizontais\" -->\nItem 1 ██████████ 10\nItem 2 ████████████████████ 20\nItem 3 ███████████████ 15\n") },
                "Gráfico de linhas" to { commitText("<!-- nexus:grafico tipo=\"linhas\" -->\n```mermaid\nxychart-beta\n  title \"Gráfico de linhas\"\n  x-axis [Jan, Fev, Mar]\n  line [10, 20, 15]\n```\n") },
                "Gráfico de rosca" to { commitText("<!-- nexus:grafico tipo=\"rosca\" -->\n```mermaid\npie title Gráfico de rosca\n  \"Parte 1\" : 40\n  \"Parte 2\" : 35\n  \"Parte 3\" : 25\n```\n") },
                "Gráfico de número" to { commitText("<!-- nexus:grafico tipo=\"numero\" -->\n# 0\n**Total**\n") }
            )),
            ToolGroup("Blocos avançados ▾", listOf(
                "Índice" to { commitText("## Índice\n- [[#Seção 1]]\n- [[#Seção 2]]\n- [[#Seção 3]]\n") },
                "Botão" to { commitText("<!-- nexus:botao acao=\"\" -->\n[**Botão**](#)\n") },
                "Trilha" to { commitText("Início / Seção / Página\n") },
                "Guias" to { commitText("<!-- nexus:guias -->\n**Guia 1** | Guia 2 | Guia 3\n\nConteúdo da guia 1...\n") },
                "Bloco sincronizado" to { commitText("<!-- nexus:bloco-sincronizado id=\"sync-" + UUID.randomUUID().toString().take(6) + "\" -->\nConteúdo sincronizado...\n<!-- /nexus:bloco-sincronizado -->\n") },
                "Título alternante 1" to { commitText("<details>\n<summary><h1>Título</h1></summary>\nConteúdo...\n</details>\n") },
                "Título alternante 2" to { commitText("<details>\n<summary><h2>Título</h2></summary>\nConteúdo...\n</details>\n") },
                "Título alternante 3" to { commitText("<details>\n<summary><h3>Título</h3></summary>\nConteúdo...\n</details>\n") },
                "Anotador" to { commitText("> [!note]+ Anotação — " + SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date()) + "\n> \n") }
            ))
        )),
        FuncTab("revisao", "Revisão", emptyList(), listOf(
            ToolGroup("Contagem & Localização ▾", listOf(
                "Contar palavras" to {
                    val value = getFullFieldText()
                    val words = value.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                    AlertDialog.Builder(this)
                        .setTitle("Estatísticas do texto")
                        .setMessage("$words palavras · ${value.length} caracteres · ${value.lines().size} linhas")
                        .setPositiveButton("OK", null).show()
                },
                "Contar seleção" to { showSelectedTextCount() },
                "Localizar / substituir" to { showFindReplaceDialog() }
            )),
            ToolGroup("Leitura & Comentários ▾", listOf(
                "Ler em voz alta" to { speakActiveText() },
                "Parar leitura" to { tts?.stop() },
                "Inserir comentário" to { commitText("[💬 Comentário: ] ") }
            )),
            ToolGroup("Desfazer & Refazer ▾", listOf(
                "Desfazer" to { sendEditorShortcut(KeyEvent.KEYCODE_Z) },
                "Refazer" to { sendEditorShortcut(KeyEvent.KEYCODE_Y) }
            )),
            ToolGroup("Correção inteligente ▾", listOf(
                "🔎 Revisar palavra atual" to {
                    val word = currentWord()
                    if (word.isBlank()) Toast.makeText(this, "Posicione o cursor em uma palavra", Toast.LENGTH_SHORT).show()
                    else showWordCorrections(word)
                },
                "💡 Atualizar sugestões" to { updateSuggestions() },
                "✓ Adicionar ao dicionário" to {
                    val word = currentWord()
                    if (word.isNotBlank()) {
                        personalWords.add(word)
                        invalidateDictionaryCache()
                        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                            .putStringSet("personal_words_pt", personalWords.toSet()).apply()
                        Toast.makeText(this, "Palavra adicionada ao dicionário", Toast.LENGTH_SHORT).show()
                    }
                }
            )),
            ToolGroup("Navegação do cursor ▾", listOf(
                "Cursor à esquerda" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT) },
                "Cursor à direita" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT) },
                "Cursor acima" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_UP) },
                "Cursor abaixo" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN) },
                "Início da linha" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_HOME) },
                "Fim da linha" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_END) }
            )),
            ToolGroup("Controle de alterações ▾", listOf(
                "Como funciona" to { showTrackChangesCompatibilityInfo() }
            ))
        )),
        FuncTab("inserir", "Inserir", emptyList(), listOf(
            ToolGroup("Mídia ▾", listOf(
                "🖼 Imagem" to { launchMediaPicker("image/*") },
                "🎬 Vídeo" to { launchMediaPicker("video/*") },
                "🎵 Áudio" to { launchMediaPicker("audio/*") },
                "{ } Código" to { commitText("```\n\n```\n") },
                "📎 Arquivo" to { launchMediaPicker("*/*") },
                "🔖 Marcador da web" to { showWebBookmarkPanel() }
            )),
            ToolGroup("Tabelas Markdown ▾", listOf(
                "Tabela Markdown 2×2" to { commitText("| Col 1 | Col 2 |\n| :--- | :--- |\n| Dado | Dado |\n") },
                "Tabela Markdown 3×3" to { commitText("| Col 1 | Col 2 | Col 3 |\n| :--- | :---: | ---: |\n| A | B | C |\n| D | E | F |\n") }
            )),
            ToolGroup("Data & Página ▾", listOf(
                "📅 Data Hoje" to { commitText(SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) + " ") },
                "🕒 Data e Hora" to { commitText(SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date()) + " ") },
                "✂ Quebra de Página" to { commitText("\n═══════ Quebra de Página ═══════\n") }
            )),
            ToolGroup("Equações ▾", listOf(
                "Equação LaTeX" to { commitText("$$\nE = mc^2\n$$\n") },
                "Bhaskara" to { commitText("x = (-b ± √(b² - 4ac)) / 2a ") },
                "Integral ∫" to { commitText("∫ f(x) dx = F(b) - F(a) ") }
            )),
            ToolGroup("Símbolos especiais ▾", listOf("Ω","©","®","™","€","±","≠","≤","≥","≈","∞","→","←","★","✓","✖").map { s ->
                s to { commitText(s) }
            }),
            ToolGroup("Diagramas Mermaid ▾", listOf(
                "📊 Mermaid Fluxo" to { commitText("```mermaid\ngraph TD;\n  Inicio-->Fim;\n```\n") },
                "📊 Mermaid Seq" to { commitText("```mermaid\nsequenceDiagram\n  A->>B: Olá\n```\n") }
            ))
        )),
        FuncTab("conexoes", "Conexões", emptyList(), listOf(
            ToolGroup("Notas e links ▾", listOf(
                "[[Nota]]" to { commitText("[[Nova Nota]] ") },
                "[[Nota#Seção]]" to { commitText("[[Nota#Seção]] ") },
                "![[Embed]]" to { commitText("![[Nota]] ") },
                "#Tag" to { commitText("#projeto ") },
                "^ID Bloco" to { commitText(" ^" + UUID.randomUUID().toString().take(6)) },
                "@Hoje" to { commitText("@" + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) + " ") }
            )),
            ToolGroup("Metadados YAML ▾", listOf(
                "--- YAML" to { commitText("---\ntitle: Nota\ndate: ${SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())}\ntags: [nota]\n---\n") }
            )),
            ToolGroup("Modelos de notas ▾", listOf(
                "📅 Nota Diária" to { commitText("# Nota Diária — ${SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())}\n- [ ] Prioridade 1\n") },
                "🪪 Zettel ID" to { commitText("[[${SimpleDateFormat("yyyyMMddHHmm", Locale.getDefault()).format(Date())} Nota]] ") },
                "🤝 Ata Reunião" to { commitText("## Ata de Reunião\n**Participantes:** \n**Decisões:**\n- \n") },
                "%% Oculto %%" to { commitText("%% comentário %% ") }
            )),
            ToolGroup("Consultas Dataview ▾", listOf(
                "Consulta Dataview (LIST)" to { commitText("```dataview\nLIST FROM #projeto\n```\n") }
            ))
        )),
        FuncTab("markdown", "Markdown", emptyList(), listOf(
            ToolGroup("Títulos e formatação ▾", listOf(
                "H1 · Muito grande" to { applyMarkdownHeading(1) },
                "H2 · Grande" to { applyMarkdownHeading(2) },
                "H3 · Médio" to { applyMarkdownHeading(3) },
                "H4 · Pequeno" to { applyMarkdownHeading(4) },
                "Texto normal" to { applyMarkdownHeading(0) },
                "Negrito **texto**" to { transformSel { "**$it**" } },
                "Itálico *texto*" to { transformSel { "*$it*" } },
                "Tachado ~~texto~~" to { transformSel { "~~$it~~" } },
                "Destaque ==texto==" to { transformSel { "==$it==" } },
                "`Código inline`" to { transformSel { "`$it`" } },
                "Bloco de código" to { commitText("```\n\n```\n") }
            )),
            ToolGroup("Listas e tarefas ▾", listOf(
                "• Marcador" to { commitText("- ") },
                "1. Numerada" to { commitText("1. ") },
                "[ ] Pendente" to { commitText("- [ ] ") },
                "[x] Concluída" to { commitText("- [x] ") },
                "[/] Em andamento" to { commitText("- [/] ") },
                "[-] Cancelada" to { commitText("- [-] ") },
                "[>] Adiada" to { commitText("- [>] ") },
                "[!] Importante" to { commitText("- [!] ") },
                "[?] Dúvida" to { commitText("- [?] ") }
            )),
            ToolGroup("Blocos e citações ▾", listOf(
                "> Citação" to { commitText("> ") },
                "— Divisor" to { commitText("\n---\n") },
                "Callout · Nota" to { commitText("> [!note]+ Nota\n> Conteúdo...\n") },
                "Callout · Dica" to { commitText("> [!tip]+ Dica\n> Conteúdo...\n") },
                "Callout · Aviso" to { commitText("> [!warning]+ Aviso\n> Conteúdo...\n") },
                "Callout · Tarefa" to { commitText("> [!todo]+ Tarefa\n> Conteúdo...\n") },
                "Seção recolhível" to { commitText("<details>\n<summary>Título</summary>\nConteúdo...\n</details>\n") },
                "Duas colunas" to { commitText("[Coluna 1]  |  [Coluna 2]\n") }
            )),
            ToolGroup("Tabelas e diagramas ▾", listOf(
                "Tabela Markdown 2×2" to { commitText("| Col 1 | Col 2 |\n| :--- | :--- |\n| Dado | Dado |\n") },
                "Tabela Markdown 3×3" to { commitText("| Col 1 | Col 2 | Col 3 |\n| :--- | :---: | ---: |\n| A | B | C |\n| D | E | F |\n") },
                "Mermaid · Fluxo" to { commitText("```mermaid\ngraph TD;\n  Inicio-->Fim;\n```\n") },
                "Mermaid · Sequência" to { commitText("```mermaid\nsequenceDiagram\n  A->>B: Olá\n```\n") },
                "Kanban" to { commitText("🔴 A Fazer:\n- [ ] Tarefa 1\n\n🟡 Fazendo:\n- [/] Tarefa 2\n\n🟢 Feito:\n- [x] Tarefa 3\n") },
                "Calendário" to { commitText("📅 Dom | Seg | Ter | Qua | Qui | Sex | Sáb\n") },
                "Timeline" to { commitText("⏳ [████ Fase 1 ████] → [████ Fase 2 ████]\n") }
            )),
            ToolGroup("Notas e extensões ▾", listOf(
                "[[Nota]]" to { commitText("[[Nova Nota]] ") },
                "[[Nota#Seção]]" to { commitText("[[Nota#Seção]] ") },
                "![[Embed]]" to { commitText("![[Nota]] ") },
                "#Tag" to { commitText("#projeto ") },
                "^ID Bloco" to { commitText(" ^" + UUID.randomUUID().toString().take(6)) },
                "@Hoje" to { commitText("@" + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) + " ") },
                "Metadados YAML" to { commitText("---\ntitle: Nota\ndate: " + SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) + "\ntags: [nota]\n---\n") },
                "Nota diária" to { commitText("# Nota Diária — " + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) + "\n- [ ] Prioridade 1\n") },
                "Zettelkasten ID" to { commitText("[[" + SimpleDateFormat("yyyyMMddHHmm", Locale.getDefault()).format(Date()) + " Nota]] ") },
                "Ata de reunião" to { commitText("## Ata de Reunião\n**Participantes:** \n**Decisões:**\n- \n") },
                "Comentário oculto" to { commitText("%% comentário %% ") },
                "Consulta Dataview" to { commitText("```dataview\nLIST FROM #projeto\n```\n") },
                "Nota de rodapé" to { commitText("[^1]") }
            ))
        )),
        FuncTab("referencias", "Referências", emptyList(), listOf(
            ToolGroup("Citações e modelos ▾", listOf(
                "📚 ABNT" to { commitText("(AUTOR, 2026, p. 12) ") },
                "📚 APA" to { commitText("(Author, 2026) ") },
                "[^1] Rodapé" to { commitText("[^1]") },
                "+ {{Nome}}" to { commitText("{{Nome}} ") },
                "+ {{Sobrenome}}" to { commitText("{{Sobrenome}} ") },
                "+ {{Email}}" to { commitText("{{Email}} ") },
                "+ {{Empresa}}" to { commitText("{{Empresa}} ") }
            ))
        ))
    )

    // ==================== CENTRAL DE CONTEÚDO ====================
    private fun showMediaHub(section: String = "Início") {
        prepareDropdownHeader(true)
        openDropdownTitle = "Central de conteúdo"
        dropdownTitle.text = "Central de conteúdo · $section"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        fun heading(value: String) {
            // Título de seção sem emoji decorativo, no padrão das páginas.
            val clean = value.replace(Regex("^[\\p{So}\\p{Sk}️\\s]+"), "").trim()
            dropdownGrid.addView(gboardSectionHeader(clean.ifBlank { value }, indentDp = 16))
        }
        fun note(value: String) {
            dropdownGrid.addView(gboardNote(value, indentDp = 16))
        }
        fun action(label: String, color: String = "#00000000", fn: () -> Unit) {
            // Linha simples estilo Gboard; o rótulo é o conteúdo a inserir,
            // por isso nenhum ícone é acrescentado aqui.
            dropdownGrid.addView(stylePageButton(makeBarBtn(label, "#00000000", pageInkColor(), fn)).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            })
        }
        val sections = KeyboardCharacterCatalog.mediaSections
        val navScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val navRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sections.forEach { item ->
            navRow.addView(stylePageButton(makeBarBtn(
                if (item == section) "✓ $item" else item, "#00000000", pageInkColor()
            ) {
                showMediaHub(item)
            }, selected = item == section).apply {
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(8), dp(14), dp(8))
            })
        }
        navScroll.addView(navRow)
        dropdownGrid.addView(navScroll)

        when (section) {
            "GIFs" -> {
                heading("🎞 Encontre GIFs para compartilhar")
                note("A busca abre o catálogo externo. Escolha um GIF e use Compartilhar no aplicativo desejado.")
                val query = EditText(this).apply {
                    hint = "Pesquisar GIF: feliz, amor, reação..."
                    setTextColor(pageInkColor()); setHintTextColor(pageMutedColor()); textSize = 15f; isSingleLine = true
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    background = GradientDrawable().apply {
                        setColor(pageCardColor()); cornerRadius = dp(12).toFloat()
                    }
                }
                dropdownGrid.addView(query)
                val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                buttons.addView(stylePageButton(makeBarBtn("Buscar no Tenor", "#00000000", pageInkColor()) {
                    openMediaUrl("https://tenor.com/search/" + android.net.Uri.encode(query.text.toString().ifBlank { "reactions" }) + "-gifs")
                }), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                buttons.addView(stylePageButton(makeBarBtn("Buscar no GIPHY", "#00000000", pageInkColor()) {
                    openMediaUrl("https://giphy.com/search/" + android.net.Uri.encode(query.text.toString().ifBlank { "reactions" }))
                }), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                dropdownGrid.addView(buttons)
                heading("Pesquisas rápidas")
                val quick = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                listOf("Bom dia", "Obrigado", "Rindo", "Amor", "Parabéns", "Surpreso").forEach { value ->
                    quick.addView(stylePageButton(makeBarBtn(value, "#00000000", pageInkColor()) { query.setText(value) }).apply { gravity = Gravity.CENTER })
                }
                dropdownGrid.addView(quick)
            }
            "Figurinhas" -> {
                heading("🧩 Figurinhas e stickers")
                note("Pesquise coleções externas. O envio de imagem depende do suporte do aplicativo de destino.")
                val query = EditText(this).apply {
                    hint = "Pesquisar figurinha: amor, engraçada..."
                    setTextColor(pageInkColor()); setHintTextColor(pageMutedColor()); textSize = 15f; isSingleLine = true
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    background = GradientDrawable().apply {
                        setColor(pageCardColor()); cornerRadius = dp(12).toFloat()
                    }
                }
                dropdownGrid.addView(query)
                action("Buscar stickers no Tenor") {
                    openMediaUrl("https://tenor.com/search/" + android.net.Uri.encode(query.text.toString().ifBlank { "funny" }) + "-stickers")
                }
                action("Buscar stickers no GIPHY") {
                    openMediaUrl("https://giphy.com/stickers/search/" + android.net.Uri.encode(query.text.toString().ifBlank { "funny" }))
                }
                heading("Figurinhas de texto para inserir")
                listOf("😂 EU NÃO AGUENTO 😂", "❤️ TE ADORO ❤️", "🔥 FICOU INCRÍVEL 🔥", "👏 BOA!", "🥹 QUE FOFO!", "🚀 PARTIU!", "💯 É ISSO!", "🤝 FECHOU!").forEach { sticker ->
                    action(sticker) { commitText(sticker + " ") }
                }
            }
            "Emojis" -> {
                heading("Biblioteca de emojis")
                val groups = linkedMapOf(
                    "Rostos" to "😀 😃 😄 😁 😆 😅 😂 🤣 🥲 🥹 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😜 🤪 🤨 🧐 🤓 😎 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 ☹️",
                    "Corações" to "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟",
                    "Gestos" to "👋 🤚 🖐️ ✋ 🖖 👌 🤌 🤏 ✌️ 🤞 🫰 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 👏 🙌 👐 🤲 🙏",
                    "Animais" to "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🐔 🐧 🐦 🦄 🐝 🦋 🐢 🐬 🐳",
                    "Comida" to "🍎 🍊 🍋 🍉 🍇 🍓 🫐 🍒 🍍 🥭 🍌 🍕 🍔 🍟 🌭 🍿 🥐 🥖 🧀 🍰 🎂 🍫 ☕ 🧋",
                    "Símbolos" to "✨ ⭐ 🌟 💫 🔥 💥 💯 🎉 🎊 🎁 🏆 ✅ ☑️ ❌ ⚠️ 💡 ❤️‍🔥 ♻️ 🔔"
                )
                groups.forEach { (name, values) ->
                    heading(name)
                    values.split(" ").chunked(6).forEach { group ->
                        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                        group.forEach { emoji ->
                            row.addView(makeBarBtn(emoji, "#00000000", pageInkColor()) { commitText(emoji) }.apply {
                                background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
                                textSize = 20f; setPadding(dp(5), dp(5), dp(5), dp(5))
                                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                    setMargins(dp(1), dp(1), dp(1), dp(1))
                                }
                            })
                        }
                        dropdownGrid.addView(row)
                    }
                }
            }
            "Kaomojis" -> {
                heading("😊 Expressões japonesas")
                note("Toque para inserir. São caracteres de texto compatíveis com a maioria dos aplicativos.")
                listOf(
                    "(｡♥‿♥｡)", "(づ｡◕‿‿◕｡)づ", "¯\\_(ツ)_/¯", "(╥﹏╥)", "(ง'̀-'́)ง",
                    "(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧", "(¬‿¬)", "(ಥ﹏ಥ)", "(☞ﾟヮﾟ)☞", "ᕕ( ᐛ )ᕗ",
                    "(づ￣ ³￣)づ", "(っ˘з(˘⌣˘ )", "(•̀ᴗ•́)و", "(๑˃ᴗ˂)ﻭ", "(ಥ_ಥ)",
                    "٩(◕‿◕｡)۶", "(ﾉಥ益ಥ)ﾉ", "ʕ•ᴥ•ʔ", "(=^･ω･^=)", "ヽ(・∀・)ﾉ",
                    "(☞ ͡° ͜ʖ ͡°)☞", "(｡•̀ᴗ-)✧", "(￣▽￣)"
                ).forEach { face -> action(face) { commitText(face + " ") } }
            }
            "Textos" -> {
                heading("💬 Respostas rápidas e textos prontos")
                note("Toque em uma frase para inserir no campo em que está digitando.")
                listOf(
                    "Bom dia! Que seu dia seja incrível. ☀️", "Boa tarde! Tudo bem por aí? 😊",
                    "Boa noite! Descanse bem. 🌙", "Obrigado pela atenção! 🙏",
                    "Perfeito, combinado! 🤝", "Já estou verificando e te retorno.",
                    "Pode deixar, vou resolver isso.", "Parabéns! Muitas felicidades! 🎉",
                    "Fiquei muito feliz com a notícia! ❤️", "Desculpe pela demora em responder.",
                    "Estou a caminho! 🚗", "Até mais! Tenha um ótimo dia!"
                ).forEach { phrase -> action(phrase) { commitText(phrase) } }
                val custom = stylePageField(EditText(this).apply {
                    hint = "Escreva uma frase personalizada..."
                })
                dropdownGrid.addView(custom)
                action("Inserir meu texto") { if (custom.text.isNotBlank()) commitText(custom.text.toString()) }
                val snippetPrefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                val savedSnippets = snippetPrefs.getStringSet("floating_saved_snippets_v1", emptySet()).orEmpty().sorted()
                heading("📌 Trechos salvos")
                if (savedSnippets.isEmpty()) {
                    note("Nenhum trecho salvo ainda. Selecione um texto e toque em Salvar trecho na barra flutuante.")
                } else {
                    savedSnippets.forEach { snippet ->
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        row.addView(stylePageButton(makeBarBtn(snippet.replace("\n", " ").take(46), "#00000000", pageInkColor()) {
                            commitText(snippet)
                        }.apply {
                            gravity = Gravity.CENTER_VERTICAL or Gravity.START
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        }))
                        row.addView(makeBarBtn("Remover", "#00000000") {
                            val updated = snippetPrefs.getStringSet("floating_saved_snippets_v1", emptySet()).orEmpty().toMutableSet()
                            updated.remove(snippet)
                            snippetPrefs.edit().putStringSet("floating_saved_snippets_v1", updated).apply()
                            showMediaHub("Textos")
                        }.apply {
                            styleDestructiveGhost(this)
                            layoutParams = LinearLayout.LayoutParams(dp(72), dp(40)).apply {
                                setMargins(dp(2), dp(2), dp(4), dp(2))
                            }
                        })
                        dropdownGrid.addView(row)
                    }
                }
            }
            "Copiados" -> {
                heading("Histórico local de textos")
                note("Pesquise, fixe itens importantes ou toque para colar no campo ativo.")
                val selected = currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
                action("Salvar texto selecionado") {
                    if (selected.isBlank()) Toast.makeText(this, "Selecione um texto primeiro.", Toast.LENGTH_SHORT).show()
                    else { saveMediaHistory(selected); showMediaHub("Copiados") }
                }
                action("Importar área de transferência") {
                    val manager = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    val isSensitive = if (android.os.Build.VERSION.SDK_INT >= 33) {
                        runCatching { manager.primaryClipDescription?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) }.getOrDefault(false) ?: false
                    } else false
                    if (isSensitive) {
                        Toast.makeText(this, "Conteúdo protegido não é salvo no histórico.", Toast.LENGTH_SHORT).show()
                        return@action
                    }
                    val clip = manager.primaryClip
                    val value = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(this).toString() else ""
                    if (value.isBlank()) Toast.makeText(this, "A área de transferência está vazia.", Toast.LENGTH_SHORT).show()
                    else { saveMediaHistory(value); showMediaHub("Copiados") }
                }
                val prefs = getSharedPreferences("teclado_midia", Context.MODE_PRIVATE)
                val pinnedSet = prefs.getStringSet("pinned_clips", emptySet()).orEmpty()
                val rawHistory = (0 until 20).mapNotNull { prefs.getString("clip_$it", null) }.filter { it.isNotBlank() }
                val orderedHistory = (rawHistory.filter { it in pinnedSet } + rawHistory.filter { it !in pinnedSet }).distinct()
                val searchInput = EditText(this).apply {
                    hint = "Filtrar copiados..."
                    setTextColor(pageInkColor()); setHintTextColor(pageMutedColor()); textSize = 15f; isSingleLine = true
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    background = GradientDrawable().apply {
                        setColor(pageCardColor()); cornerRadius = dp(12).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    }
                }
                dropdownGrid.addView(searchInput)
                val listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                dropdownGrid.addView(listContainer)
                fun renderClipRows(filter: String) {
                    listContainer.removeAllViews()
                    val needle = filter.trim()
                    val filtered = if (needle.isEmpty()) orderedHistory else orderedHistory.filter { it.contains(needle, ignoreCase = true) }
                    if (filtered.isEmpty()) {
                        listContainer.addView(TextView(this).apply {
                            text = if (orderedHistory.isEmpty()) "Ainda não há textos salvos." else "Nenhum item encontrado para \"$needle\"."
                            setTextColor(pageMutedColor()); textSize = 13f; setPadding(dp(76), dp(10), dp(16), dp(10))
                        })
                        return
                    }
                    filtered.forEach { value ->
                        val isPinned = value in pinnedSet
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        val prefix = if (isPinned) "Fixado · " else ""
                        row.addView(stylePageButton(makeBarBtn(prefix + value.replace("\n", " ").take(48), "#00000000", pageInkColor()) {
                            commitText(value)
                        }.apply {
                            gravity = Gravity.CENTER_VERTICAL or Gravity.START
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        }))
                        row.addView(stylePageButton(makeBarBtn(
                            String(Character.toChars(0x104571)), "#00000000", // star_24_regular
                            if (isPinned) pageAccentColor() else pageMutedColor()
                        ) {
                            val nextPinned = prefs.getStringSet("pinned_clips", emptySet()).orEmpty().toMutableSet()
                            if (isPinned) nextPinned.remove(value) else nextPinned.add(value)
                            prefs.edit().putStringSet("pinned_clips", nextPinned).apply()
                            showMediaHub("Copiados")
                        }, selected = isPinned).apply {
                            iconTypeface("Fluent")?.let { typeface = it }
                            gravity = Gravity.CENTER
                            layoutParams = LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT)
                        })
                        row.addView(makeBarBtn("Remover", "#00000000") {
                            val remaining = (0 until 20).mapNotNull { prefs.getString("clip_$it", null) }
                                .filter { it.isNotBlank() && it != value }
                            val edit = prefs.edit()
                            (0 until 20).forEach { edit.remove("clip_$it") }
                            remaining.forEachIndexed { idx, txt -> edit.putString("clip_$idx", txt) }
                            val nextPinned = prefs.getStringSet("pinned_clips", emptySet()).orEmpty().toMutableSet()
                            nextPinned.remove(value)
                            edit.putStringSet("pinned_clips", nextPinned)
                            edit.apply()
                            showMediaHub("Copiados")
                        }.apply {
                            styleDestructiveGhost(this)
                            layoutParams = LinearLayout.LayoutParams(dp(72), dp(40)).apply {
                                setMargins(dp(1), dp(2), dp(4), dp(2))
                            }
                        })
                        listContainer.addView(row)
                    }
                }
                renderClipRows("")
                searchInput.addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        renderClipRows(s?.toString().orEmpty())
                    }
                    override fun afterTextChanged(s: android.text.Editable?) {}
                })
                if (orderedHistory.isNotEmpty()) action("Limpar histórico (não fixados)") {
                    val kept = orderedHistory.filter { it in pinnedSet }
                    val edit = prefs.edit()
                    (0 until 20).forEach { edit.remove("clip_$it") }
                    kept.forEachIndexed { idx, txt -> edit.putString("clip_$idx", txt) }
                    edit.apply()
                    showMediaHub("Copiados")
                }
            }
            else -> {
                heading("Central de conteúdo")
                note("Escolha uma categoria na faixa acima: GIFs, figurinhas, emojis, kaomojis, textos prontos ou copiados.")
            }
        }
        dropdownPanel.visibility = View.VISIBLE
        renderToolsRow()
    }

    private fun saveMediaHistory(value: String) {
        val clean = value.trim()
        if (clean.isBlank()) return
        val prefs = getSharedPreferences("teclado_midia", Context.MODE_PRIVATE)
        val old = (0 until 20).mapNotNull { prefs.getString("clip_$it", null) }.filter { it.isNotBlank() }
        val updated = (listOf(clean) + old.filter { it != clean }).take(20)
        val edit = prefs.edit()
        (0 until 20).forEach { edit.remove("clip_$it") }
        updated.forEachIndexed { index, text -> edit.putString("clip_$index", text) }
        edit.apply()
    }

    private fun launchMediaPicker(mimeType: String) {
        try {
            val intent = Intent(this, MediaAttachActivity::class.java).apply {
                putExtra("media_type", mimeType)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Não foi possível abrir o seletor de arquivos.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showWebBookmarkPanel() {
        prepareDropdownHeader(true)
        dropdownTitle.text = "Marcador da web"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        fun field(hintText: String): EditText = stylePageField(EditText(this).apply {
            hint = hintText
            setSingleLine(true)
        })
        dropdownGrid.addView(gboardNote("Adicione um link como cartão, no estilo Notion.", indentDp = 16))
        val titleField = field("Título do marcador")
        val urlField = field("https://")
        dropdownGrid.addView(titleField)
        dropdownGrid.addView(urlField)
        dropdownGrid.addView(gboardPageRow(0x100987, "Inserir marcador") { // bookmark_24_regular
            val rawUrl = urlField.text.toString().trim()
            val title = titleField.text.toString().trim().ifBlank { rawUrl }
            val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
            val valid = runCatching { Uri.parse(normalized).takeIf { it.host?.contains(".") == true } }.getOrNull()
            if (valid == null) {
                Toast.makeText(this, "Digite um endereço válido, como https://exemplo.com", Toast.LENGTH_SHORT).show()
            } else {
                commitText("[🔖 $title]($normalized)\n")
                openWordRibbonCategory("inserir")
            }
        })
        dropdownPanel.visibility = View.VISIBLE
        ribbonExpanded = false
        renderToolsRow()
    }

    private fun openMediaUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            Toast.makeText(this, "Não foi possível abrir o catálogo. Verifique sua conexão.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveKeyboardSetting(key: String, value: String) {
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putString(key, value).apply()
    }

    private fun saveKeyboardSetting(key: String, value: Boolean) {
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putBoolean(key, value).apply()
    }

    private fun saveKeyboardSetting(key: String, value: Int) {
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putInt(key, value).apply()
    }


    // ==================== ESTILO GBOARD DAS PÁGINAS ====================
    // Mesmo visual de showKeyboardSettings() para todas as superfícies que
    // abrem outra página (Modo Oficina, Temas/paleta, seletores, histórico
    // etc.): fundo conforme o tema, lista simples com ícone Fluent à
    // esquerda, título + subtítulo cinza, sem caixas claras nem texto azul
    // em maiúsculas. Só apresentação: nenhum comportamento muda.

    private fun pageLightTheme(): Boolean = keyboardTheme == "Claro" || keyboardTheme == "Google"

    private fun pageInkColor(): Int = when {
        keyboardTheme == "CinzaEscuro" -> Color.parseColor("#F1F3F5")
        pageLightTheme() -> Color.parseColor("#202124")
        else -> Color.WHITE
    }

    private fun pageMutedColor(): Int = when {
        keyboardTheme == "CinzaEscuro" -> Color.parseColor("#A7AEBA")
        pageLightTheme() -> Color.parseColor("#5F6368")
        else -> Color.parseColor("#9AA0A6")
    }

    /** Fundo da página, igual ao painel das Configurações. */
    private fun pageSurfaceColor(): Int = when {
        keyboardTheme == "CinzaEscuro" -> Color.parseColor("#24272E")
        pageLightTheme() -> Color.WHITE
        else -> Color.parseColor("#141418")
    }

    /** Superfície discreta para campos e áreas de prévia (não é caixa clara). */
    private fun pageCardColor(): Int = when {
        keyboardTheme == "CinzaEscuro" -> Color.parseColor("#2E3238")
        pageLightTheme() -> Color.parseColor("#F1F3F4")
        else -> Color.parseColor("#202127")
    }

    private fun pageLineColor(): Int =
        if (pageLightTheme()) Color.parseColor("#DADCE0") else Color.parseColor("#3F3F46")

    /** Destaque discreto do item selecionado (sem bloco azul sólido). */
    private fun pageAccentColor(): Int =
        if (pageLightTheme()) Color.parseColor("#1A73E8") else Color.parseColor("#8AB4F8")

    private fun pageAccentSoftColor(): Int = when {
        keyboardTheme == "CinzaEscuro" -> Color.parseColor("#3A4048")
        pageLightTheme() -> Color.parseColor("#E8F0FE")
        else -> Color.parseColor("#263449")
    }

    /** Ícone Fluent (código da fonte, ver fluent-mapa.tsv) na coluna de 40dp. */
    private fun fluentPageIcon(iconCode: Int, color: Int = pageInkColor()): TextView =
        TextView(this).apply {
            text = String(Character.toChars(iconCode))
            iconTypeface("Fluent")?.let { typeface = it }
            setTextColor(color)
            textSize = 24f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT)
        }

    /**
     * Linha de lista estilo Gboard: ícone Fluent à esquerda (quando houver),
     * título e subtítulo cinza, fundo transparente e pressionado discreto.
     * O título leva a tag "gboard_row_title" para quem precisa atualizá-lo.
     */
    private fun gboardPageRow(
        iconCode: Int?,
        title: String,
        subtitle: String = "",
        selected: Boolean = false,
        chevron: Boolean = false,
        action: (() -> Unit)? = null
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(if (subtitle.isBlank()) 56 else 68)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            isClickable = action != null
            isFocusable = action != null
            if (action != null) {
                background = stateListBg(
                    normal = if (selected) pageAccentSoftColor() else Color.TRANSPARENT,
                    pressed = ribbonPressedSoftColor(),
                    radiusDp = 12
                )
                setOnClickListener { action() }
            } else if (selected) {
                background = GradientDrawable().apply {
                    setColor(pageAccentSoftColor())
                    cornerRadius = dp(12).toFloat()
                }
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        if (iconCode != null) {
            row.addView(fluentPageIcon(iconCode, if (selected) pageAccentColor() else pageInkColor()))
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = if (iconCode != null) dp(20) else 0
            }
        }
        texts.addView(TextView(this).apply {
            tag = "gboard_row_title"
            text = title
            setTextColor(if (selected) pageAccentColor() else pageInkColor())
            textSize = 17f
        })
        if (subtitle.isNotBlank()) {
            texts.addView(TextView(this).apply {
                text = subtitle
                setTextColor(pageMutedColor())
                textSize = 13f
                setPadding(0, dp(2), 0, 0)
            })
        }
        row.addView(texts)
        if (chevron) {
            row.addView(TextView(this).apply {
                text = "›"
                textSize = 20f
                setTextColor(pageMutedColor())
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
        }
        return row
    }

    /** Cabeçalho de seção dentro da página: texto simples, sem azul/maiúsculas. */
    private fun gboardSectionHeader(title: String, subtitle: String = "", indentDp: Int = 76): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(indentDp), dp(18), dp(16), dp(4))
            addView(TextView(this@SuperKeyboardService).apply {
                text = title
                textSize = 14f
                typeface = VisualType.semibold()
                setTextColor(pageMutedColor())
            })
            if (subtitle.isNotBlank()) {
                addView(TextView(this@SuperKeyboardService).apply {
                    text = subtitle
                    textSize = 12f
                    setTextColor(pageMutedColor())
                    setPadding(0, dp(2), 0, 0)
                })
            }
        }

    /** Texto explicativo cinza alinhado à coluna de texto das linhas. */
    private fun gboardNote(value: String, indentDp: Int = 76): TextView = TextView(this).apply {
        text = value
        textSize = 13f
        setTextColor(pageMutedColor())
        setLineSpacing(dp(3).toFloat(), 1f)
        setPadding(dp(indentDp), dp(6), dp(16), dp(10))
    }

    /** Campo de texto no fundo do tema, sem caixa clara. */
    private fun stylePageField(field: EditText): EditText = field.apply {
        setTextColor(pageInkColor())
        setHintTextColor(pageMutedColor())
        textSize = 15f
        setPadding(dp(16), dp(12), dp(16), dp(12))
        background = GradientDrawable().apply {
            setColor(pageCardColor())
            cornerRadius = dp(12).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(8), dp(6), dp(8), dp(6)) }
    }

    /** Seletor (Spinner) sobre a superfície discreta do tema. */
    private fun stylePageSpinner(spinner: Spinner): Spinner = spinner.apply {
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = GradientDrawable().apply {
            setColor(pageCardColor())
            cornerRadius = dp(12).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(8), dp(4), dp(8), dp(8)) }
    }

    /**
     * Botão de página como linha simples: transparente, texto na cor do tema
     * (destaque discreto só na ação principal/selecionada), sem caixa colorida.
     */
    private fun stylePageButton(button: Button, primary: Boolean = false, selected: Boolean = false): Button =
        button.apply {
            isAllCaps = false
            textSize = 15f
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setTextColor(if (primary || selected) pageAccentColor() else pageInkColor())
            setPadding(dp(16), dp(10), dp(16), dp(10))
            minHeight = dp(48)
            background = stateListBg(
                normal = if (selected) pageAccentSoftColor() else Color.TRANSPARENT,
                pressed = ribbonPressedSoftColor(),
                radiusDp = 12
            )
        }

    /** Ícone Fluent derivado do rótulo, para linhas sem ícone explícito. */
    private fun pageIconForLabel(label: String): Int {
        val text = label.lowercase(Locale.ROOT)
        return when {
            text.startsWith("voltar") -> 0x100495 // arrow_left_24_regular
            "pendente" in text || "atenção" in text -> 0x1052AC // warning_24_regular
            text.startsWith("adicionar") || text.startsWith("criar") || text.startsWith("novo") ||
                text.startsWith("nova") -> 0x100040 // add_24_regular
            "restaurar" in text || "redefinir" in text -> 0x100697 // arrow_undo_24_regular
            "excluir" in text || "remover" in text || "apagar" in text || "limpar" in text -> 0x101999 // delete_24_regular
            "salvar" in text -> 0x103E80 // save_24_regular
            "exportar" in text -> 0x1006DE // arrow_upload_24_regular
            "importar" in text -> 0x1003A9 // arrow_download_24_regular
            "copiar" in text -> 0x101774 // copy_24_regular
            "compartilhar" in text -> 0x104078 // share_24_regular
            "pesquisar" in text || "buscar" in text || "localizar" in text -> 0x103F63 // search_24_regular
            "editar" in text || "renomear" in text -> 0x101FA3 // edit_24_regular
            "dicionário" in text || "palavra" in text -> 0x1008D0 // book_24_regular
            "gestos" in text || "atalho" in text -> 0x1026D9 // hand_right_24_regular
            "tamanho" in text || "dimens" in text -> 0x103D8E // resize_24_regular
            "fonte" in text -> 0x104C6D // text_font_24_regular
            "cor" in text || "paleta" in text || "tema" in text || "aparência" in text -> 0x103459 // paint_brush_24_regular
            "ícone" in text -> 0x1046C2 // symbols_24_regular
            "categoria" in text || "catálogo" in text || "comando" in text -> 0x102D9B // list_24_regular
            "macro" in text || "automação" in text -> 0x1022AD // flash_24_regular
            "perfil" in text -> 0x103735 // person_24_regular
            "backup" in text -> 0x101939 // database_24_regular
            "diagnóstico" in text -> 0x10460B // stethoscope_24_regular
            "histórico" in text -> 0x102801 // history_24_regular
            "favorit" in text -> 0x104571 // star_24_regular
            "aplicar" in text || "confirmar" in text -> 0x101120 // checkmark_24_regular
            "cancelar" in text || "fechar" in text -> 0x101B23 // dismiss_24_regular
            "barra" in text || "ferramenta" in text -> 0x104F4D // toolbox_24_regular
            "teclado" in text || "disposição" in text || "layout" in text -> 0x102650 // grid_24_regular
            else -> 0x1033EA // options_24_regular
        }
    }

    private fun showKeyboardSettings() {
        settingsPageActive = true
        ribbonExpanded = false
        ribbonCategoriesExpanded = false
        prepareDropdownHeader(true)
        dropdownPanel.translationY = 0f
        openDropdownTitle = "Configurações"
        dropdownTitle.text = "Configurações do teclado"
        dropdownGrid.removeAllViews()

        // A página ocupa toda a janela do teclado; as teclas e barras ficam ocultas
        // até o usuário fechar as configurações.
        ctxScroll.visibility = View.GONE
        tabsScroll.visibility = View.GONE
        toolsScroll.visibility = View.GONE
        candidateScroll.visibility = View.GONE
        keysContainer.visibility = View.GONE
        dropdownPanel.visibility = View.VISIBLE
        val root = dropdownPanel.parent as? ViewGroup
        root?.layoutParams = root?.layoutParams?.apply { height = ViewGroup.LayoutParams.MATCH_PARENT }
        inputRootView?.layoutParams = inputRootView?.layoutParams?.apply {
            height = ViewGroup.LayoutParams.MATCH_PARENT
        }
        // A página de ajustes usa todo o espaço abaixo do cabeçalho.
        // Antes, o corpo herdava a altura fixa da Faixa (210dp), cortando os ajustes.
        dropdownPanel.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        ribbonBody.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        ribbonCommandsScroll.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        ribbonCommandsScroll.visibility = View.VISIBLE
        dropdownTitle.visibility = View.VISIBLE
        dropdownTitle.text = "Configurações do teclado"
        // dropdownGrid está dentro de um ScrollView (FrameLayout); usar
        // LinearLayout.LayoutParams aqui provoca ClassCastException no Android.
        ribbonCommandsScroll.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        dropdownGrid.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        inputRootView?.requestLayout()
        dropdownPanel.requestLayout()

        // Visual estilo Gboard: fundo do tema, título grande no cabeçalho e
        // lista simples — ícone Fluent à esquerda, título e subtítulo cinza,
        // sem caixas coloridas. Tocar num item expande a seção (accordion);
        // os controles de cada seção são os mesmos de antes.
        dropdownTitle.textSize = 20f
        val settingsLight = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val settingsInk = if (settingsLight) Color.parseColor("#202124") else Color.WHITE
        val settingsMuted = if (settingsLight) Color.parseColor("#5F6368") else Color.parseColor("#9AA0A6")
        val settingsSurface = when {
            keyboardTheme == "CinzaEscuro" -> "#24272E"
            settingsLight -> "#FFFFFF"
            else -> "#141418"
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(24))
        }
        var activeCategory: LinearLayout? = null
        fun settingsRow(iconCode: Int, title: String, subtitle: String, onTap: () -> Unit): LinearLayout {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                isClickable = true
                isFocusable = true
                setOnClickListener { onTap() }
            }
            row.addView(TextView(this).apply {
                text = String(Character.toChars(iconCode))
                iconTypeface("Fluent")?.let { typeface = it }
                setTextColor(settingsInk)
                textSize = 24f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = dp(20)
                }
            }
            texts.addView(TextView(this).apply {
                text = title
                setTextColor(settingsInk)
                textSize = 17f
            })
            if (subtitle.isNotBlank()) {
                texts.addView(TextView(this).apply {
                    text = subtitle
                    setTextColor(settingsMuted)
                    textSize = 13f
                    setPadding(0, dp(2), 0, 0)
                })
            }
            row.addView(texts)
            return row
        }
        fun section(iconCode: Int, title: String, subtitle: String) {
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = if (title == settingsExpandedSection) View.VISIBLE else View.GONE
                setPadding(dp(76), dp(2), dp(16), dp(14))
                tag = "settings_content:$title"
            }
            val header = settingsRow(iconCode, title, subtitle) {
                settingsExpandedSection = if (settingsExpandedSection == title) "" else title
                for (i in 0 until page.childCount) {
                    val child = page.getChildAt(i)
                    val childTag = child.tag?.toString().orEmpty()
                    if (childTag.startsWith("settings_content:")) {
                        child.visibility =
                            if (childTag == "settings_content:$settingsExpandedSection") View.VISIBLE else View.GONE
                    }
                }
            }
            header.tag = "settings_header:$title"
            page.addView(header)
            page.addView(content)
            activeCategory = content
        }
        fun directItem(iconCode: Int, title: String, subtitle: String, action: () -> Unit) {
            page.addView(settingsRow(iconCode, title, subtitle, action))
            activeCategory = null
        }
        fun setting(label: String, action: () -> Unit) {
            val selected = label.contains("✓") || label.endsWith(": Ligada") || label.endsWith(": Ligado") || label.endsWith(": Visível") || label.endsWith(": Claro")
            val button = makeBarBtn(label, settingsSurface, if (selected) pageAccentColor() else settingsInk) { action() }
            button.gravity = Gravity.CENTER_VERTICAL or Gravity.START
            button.textSize = 15f
            button.background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
            button.setPadding(dp(4), dp(8), dp(4), dp(8))
            button.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
            (activeCategory ?: page).addView(button)
        }

        section(0x1025CA, "Idiomas", "$keyboardLanguage · $keyboardLayout")
        KeyboardLayoutCatalog.layouts.forEach { option ->
            setting("Layout: $option" + if (keyboardLayout == option) " ✓" else "") {
                keyboardLayout = option; saveKeyboardSetting("layout", option); renderKeyboardKeys(); showKeyboardSettings()
            }
        }
        KeyboardLayoutCatalog.languages.forEach { option ->
            setting("Idioma: $option" + if (keyboardLanguage == option) " ✓" else "") {
                keyboardLanguage = option
                saveKeyboardSetting("language", option)
                refreshLanguageServices()
                renderKeyboardKeys()
                updateSuggestions()
                showKeyboardSettings()
            }
        }

        section(0x1033EA, "Preferências", "Restaurar padrões e outras opções")
        setting("Restaurar padrões iniciais") {
            android.app.AlertDialog.Builder(this).setTitle("Restaurar padrões iniciais")
                .setMessage("Restaurar tema claro, letras em 130%, vibração ligada e altura padrão das teclas? As demais preferências serão mantidas.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Restaurar") { _, _ ->
                    keyboardTheme = "Claro"; keyFontScale = 130; keyHeight = 46; keyVibrationEnabled = true
                    saveKeyboardSetting("theme", keyboardTheme)
                    saveKeyboardSetting("key_font_scale", keyFontScale)
                    saveKeyboardSetting("key_height", keyHeight)
                    saveKeyboardSetting("key_vibration", keyVibrationEnabled)
                    renderKeyboardKeys(); showKeyboardSettings()
                }.show()
        }

        section(0x103459, "Tema", if (keyboardTheme == "CinzaEscuro") "Cinza escuro" else keyboardTheme)
        listOf("CinzaEscuro", "Google", "Escuro", "Claro", "Azul", "Roxo").forEach { option ->
            val displayName = if (option == "CinzaEscuro") "Cinza escuro" else option
            setting("Tema: $displayName" + if (keyboardTheme == option) " ✓" else "") {
                keyboardTheme = option; saveKeyboardSetting("theme", option); renderKeyboardKeys(); showKeyboardSettings()
            }
        }
        setting("Paleta universal de cores") { openUniversalColorPalette() }
        listOf(85, 100, 115, 130, 150, 180, 200).forEach { scale ->
            setting("Tamanho das letras: $scale%" + if (keyFontScale == scale) " ✓" else "") {
                keyFontScale = scale; saveKeyboardSetting("key_font_scale", scale); renderKeyboardKeys(); showKeyboardSettings()
            }
        }
        listOf(36, 42, 46, 50, 60).forEach { height ->
            setting("Altura das teclas: ${height}dp" + if (keyHeight == height) " ✓" else "") {
                keyHeight = height; saveKeyboardSetting("key_height", height); renderKeyboardKeys(); showKeyboardSettings()
            }
        }

        section(0x104DE0, "Correções e sugestões", "Sugestões, correção automática e dicionário")
        val typingSettingsCategory = activeCategory
        setting("Sugestões: " + if (suggestionsEnabled) "Ligadas" else "Desligadas") {
            suggestionsEnabled = !suggestionsEnabled; saveKeyboardSetting("suggestions_enabled", suggestionsEnabled); showKeyboardSettings()
        }
        setting("Correção automática: " + if (autoCorrectEnabled) "Ligada" else "Desligada") {
            autoCorrectEnabled = !autoCorrectEnabled; saveKeyboardSetting("auto_correct", autoCorrectEnabled); showKeyboardSettings()
        }
        setting("Ponto final com espaço duplo: " + if (doubleSpacePeriodEnabled) "Ligado" else "Desligado") {
            doubleSpacePeriodEnabled = !doubleSpacePeriodEnabled; saveKeyboardSetting("double_space_period", doubleSpacePeriodEnabled); showKeyboardSettings()
        }
        setting("Linha numérica permanente: " + if (numberRowEnabled) "Ligada" else "Desligada") {
            numberRowEnabled = !numberRowEnabled; saveKeyboardSetting("number_row_enabled", numberRowEnabled); renderKeyboardKeys(); showKeyboardSettings()
        }
        var dictionaryDetailsView: TextView? = null
        setting("Dicionário e sugestões de palavras") {
            val container = typingSettingsCategory ?: page
            val currentDetails = dictionaryDetailsView
            if (currentDetails != null) {
                container.removeView(currentDetails)
                dictionaryDetailsView = null
            } else {
                val details = TextView(this).apply {
                    text = "As sugestões aparecem na faixa acima das teclas enquanto você digita. Toque em uma palavra para inseri-la e continuar escrevendo. Quando uma palavra for marcada para correção, toque nela para ver alternativas. Para ensinar uma palavra nova, use a opção “Adicionar ao dicionário” no menu de ferramentas."
                    setTextColor(settingsMuted)
                    textSize = 13f
                    setLineSpacing(dp(3).toFloat(), 1f)
                    setPadding(dp(4), dp(8), dp(4), dp(12))
                }
                container.addView(details)
                dictionaryDetailsView = details
            }
        }

        section(0x102650, "Personalizar disposição", "Posições, fileiras e tamanho das teclas")
        setting("Organizar posições, fileiras e tamanho das teclas") { openKeyLayoutEditor() }

        section(0x1001F8, "Teclas e acesso rápido", "Tecla de acentos e tecla de idiomas")
        setting("Tecla de acentos: " + if (showAccentKey) "Visível" else "Oculta") {
            showAccentKey = !showAccentKey; saveKeyboardSetting("show_accent_key", showAccentKey); renderKeyboardKeys(); showKeyboardSettings()
        }
        setting("Tecla de idiomas: " + if (showLanguageKey) "Visível" else "Oculta") {
            showLanguageKey = !showLanguageKey; saveKeyboardSetting("show_language_key", showLanguageKey); renderKeyboardKeys(); showKeyboardSettings()
        }

        section(0x1043F8, "Sons e vibração", "Som e vibração ao digitar")
        setting("Vibração: " + if (keyVibrationEnabled) "Ligada" else "Desligada") {
            keyVibrationEnabled = !keyVibrationEnabled; saveKeyboardSetting("key_vibration", keyVibrationEnabled); showKeyboardSettings()
        }
        setting("Testar vibração") {
            if (!keyVibrationEnabled) {
                keyVibrationEnabled = true
                saveKeyboardSetting("key_vibration", true)
            }
            val sent = playVibrationFeedback()
            Toast.makeText(this@SuperKeyboardService, if (sent) "Comando de vibração enviado" else "Vibração indisponível: confira o aparelho", Toast.LENGTH_SHORT).show()
            showKeyboardSettings()
        }
        setting("Som das teclas: " + if (keySoundEnabled) "Ligado" else "Desligado") {
            keySoundEnabled = !keySoundEnabled; saveKeyboardSetting("key_sound", keySoundEnabled); showKeyboardSettings()
        }
        setting("Volume do som: $keySoundVolume%") { showSoundVolumeDialog() }
        setting("Testar som") {
            if (!keySoundEnabled) { keySoundEnabled = true; saveKeyboardSetting("key_sound", true) }
            playKeyboardSound(); showKeyboardSettings()
        }
        keySoundStyles.forEach { style ->
            setting((if (keySoundStyle == style) "✓ " else "") + "Som: " + style) {
                keySoundStyle = style; saveKeyboardSetting("key_sound_style", style); playKeyboardSound(); showKeyboardSettings()
            }
        }

        section(0x104F4D, "Modo Oficina", "Painel completo de personalização")
        setting("Abrir painel completo de personalização") { openWorkshop() }
        directItem(0x105020, "Controle de TV", "Controle dedicado da sua Android TV") {
            showTvRemotePanel()
        }
        directItem(0x101762, "Conversor", "Converter áudios, vídeos e imagens") {
            startActivity(Intent(this@SuperKeyboardService, ConverterActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        dropdownGrid.addView(page, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        renderToolsRow()
        // Garante que o painel recém-montado seja exibido imediatamente em tela cheia.
        dropdownPanel.visibility = View.VISIBLE
        ribbonBody.requestLayout()
        dropdownGrid.requestLayout()
        inputRootView?.requestLayout()
    }


    // ==================== CONTROLE DE TV DEDICADO ====================
    // Tela separada, espelhando o controle Philips Ambilight de Fernando.
    // NÃO é comando atribuível: entrada própria nas Configurações.

    private fun tvPrefs() = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)

    private fun tvIdentity(): TvIdentity {
        val prefs = tvPrefs()
        val cert = prefs.getString("tv_cert_der", null)
        val key = prefs.getString("tv_key_pkcs8", null)
        if (cert != null && key != null) {
            runCatching {
                return TvIdentity(
                    android.util.Base64.decode(cert, android.util.Base64.NO_WRAP),
                    android.util.Base64.decode(key, android.util.Base64.NO_WRAP)
                )
            }
        }
        val identity = TvCertificate.generate()
        prefs.edit()
            .putString("tv_cert_der", android.util.Base64.encodeToString(identity.certificateDer, android.util.Base64.NO_WRAP))
            .putString("tv_key_pkcs8", android.util.Base64.encodeToString(identity.privateKeyPkcs8, android.util.Base64.NO_WRAP))
            .apply()
        return identity
    }

    private fun tvPost(block: () -> Unit) {
        // Exceção em callback postado não pode derrubar o IME.
        tvHandler.post {
            try { block() } catch (_: Exception) { }
        }
    }

    /** Atualiza só o texto de status, sem reconstruir o controle. */
    private fun tvUpdateStatus(text: String) {
        if (tvStatusText == text) return
        tvStatusText = text
        val view = tvStatusView
        if (view != null && view.isAttachedToWindow) {
            view.text = text
            view.visibility = if (text.isBlank()) View.GONE else View.VISIBLE
        }
        // No controle não há texto de status acima: volume/erros aparecem
        // temporariamente no rodapé, no lugar do estado da conexão.
        val footer = tvFooterStatusView
        if (footer != null && footer.isAttachedToWindow && text.isNotBlank()) {
            footer.text = text
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && openDropdownTitle == "Controle de TV" &&
            dropdownPanel.visibility == View.VISIBLE
        ) {
            if (tvTextPadOpen && !tvMenuOpen) {
                tvTextPadOpen = false
                renderTvRemotePage()
            } else if (tvMenuOpen) {
                tvMenuOpen = false
                renderTvRemotePage()
            } else {
                closeDropdown()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun showTvRemotePanel() {
        settingsPageActive = true
        ribbonExpanded = false
        ribbonCategoriesExpanded = false
        prepareDropdownHeader(true)
        // Controle em tela cheia, sem cabeçalho: nada de título, X ou
        // "Conectado" acima. Sai pelo botão voltar do Android ou pelo
        // menu ☰ > Sair do controle.
        dpHead.visibility = View.GONE
        dropdownPanel.setPadding(0, 0, 0, 0)
        dropdownGrid.setPadding(0, 0, 0, 0)
        dropdownPanel.translationY = 0f
        openDropdownTitle = "Controle de TV"
        dropdownTitle.text = "Controle de TV"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        ctxScroll.visibility = View.GONE
        tabsScroll.visibility = View.GONE
        toolsScroll.visibility = View.GONE
        candidateScroll.visibility = View.GONE
        keysContainer.visibility = View.GONE
        dropdownPanel.visibility = View.VISIBLE
        inputRootView?.layoutParams = inputRootView?.layoutParams?.apply {
            height = ViewGroup.LayoutParams.MATCH_PARENT
        }
        dropdownPanel.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        ribbonBody.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        )
        ribbonCommandsScroll.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        ribbonCommandsScroll.visibility = View.VISIBLE
        dropdownGrid.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        // Ação única ao abrir (fora do render): já pareado conecta uma vez;
        // sem pareamento, procura TVs uma vez. Renders posteriores são puros.
        val pairedHost = tvPrefs().getString("tv_host", "") ?: ""
        when {
            tvAwaitingCode || tvPairingInProgress -> renderTvRemotePage()
            pairedHost.isNotBlank() -> if (tvClient?.isConnected == true || tvConnecting) {
                renderTvRemotePage()
            } else {
                connectTv()
            }
            else -> {
                if (tvDiscovery == null) startTvDiscovery()
                renderTvRemotePage()
            }
        }
        inputRootView?.requestLayout()
    }

    private fun tvButton(
        label: String,
        weight: Float = 1f,
        heightDp: Int = 56,
        textSp: Float = 15f,
        color: Int = pageInkColor(),
        bg: Int = pageCardColor(),
        radiusDp: Int = 16,
        description: String = label,
        action: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = textSp
        setTextColor(color)
        gravity = Gravity.CENTER
        contentDescription = description
        setPadding(dp(4), dp(2), dp(4), dp(2))
        minHeight = 0
        minimumHeight = 0
        background = stateListBg(normal = bg, pressed = pageAccentSoftColor(), radiusDp = radiusDp)
        layoutParams = LinearLayout.LayoutParams(0, dp(heightDp), weight).apply {
            setMargins(dp(4), dp(4), dp(4), dp(4))
        }
        setOnClickListener {
            try { playKeyFeedback(this); action() } catch (_: Exception) { }
        }
    }

    /** Botão de ícone Fluent (fonte do APK); sem a fonte, cai pro texto. */
    private fun tvIconButton(
        iconCode: Int,
        fallback: String,
        weight: Float = 1f,
        heightDp: Int = 56,
        textSp: Float = 24f,
        color: Int = Color.WHITE,
        bg: Int = Color.parseColor("#26282E"),
        radiusDp: Int = 14,
        action: () -> Unit
    ): Button {
        val face = iconTypeface("Fluent")
        return tvButton(
            label = if (face != null) String(Character.toChars(iconCode)) else fallback,
            weight = weight, heightDp = heightDp,
            textSp = if (face != null) textSp else 13f,
            color = color, bg = bg, radiusDp = radiusDp,
            description = fallback, action = action
        ).apply { if (face != null) typeface = face }
    }

    private fun tvRow(vararg buttons: Button): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        buttons.forEach { addView(it) }
    }

    private fun tvKey(code: Int) {
        // sendKey só enfileira (escrita na thread do cliente): clique
        // nunca bloqueia a main thread esperando a TV.
        val client = tvClient
        if (client == null || !client.sendKey(code)) {
            tvUpdateStatus("Sem conexão com a TV. Toque em Reconectar.")
        }
    }

    private fun tvAppLink(link: String, name: String) {
        if (tvClient?.launchAppLink(link) != true) {
            tvUpdateStatus("Sem conexão com a TV. Toque em Reconectar.")
        } else {
            tvUpdateStatus("Abrindo $name na TV…")
        }
    }

    /**
     * Agenda um render coalescido: rajadas de callbacks (conectado,
     * volume, descoberta) viram no máximo um redesenho por vez, em vez
     * de reconstruir ~40 botões a cada evento na main thread.
     */
    private fun renderTvRemotePage() {
        if (!tvRenderCoalescer.request()) return
        tvHandler.post {
            tvRenderCoalescer.onRenderStarted()
            try { doRenderTvRemotePage() } catch (_: Exception) { }
        }
    }

    private fun doRenderTvRemotePage() {
        if (openDropdownTitle != "Controle de TV") return
        tvStatusView = null
        tvFooterStatusView = null
        dropdownGrid.removeAllViews()
        val prefs = tvPrefs()
        val pairedHost = prefs.getString("tv_host", "") ?: ""
        val pairedName = prefs.getString("tv_name", "") ?: ""
        val isRemote = !tvAwaitingCode && !tvPairingInProgress &&
            pairedHost.isNotBlank() && !tvMenuOpen
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        if (!isRemote) {
            page.addView(TextView(this).apply {
                text = tvStatusText
                setTextColor(pageMutedColor())
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(4), dp(8), dp(8))
                visibility = if (tvStatusText.isBlank()) View.GONE else View.VISIBLE
                tvStatusView = this
            })
        }
        when {
            tvAwaitingCode -> renderTvPairingCode(page)
            tvPairingInProgress -> page.addView(gboardNote(
                "Conectando na TV… o código de pareamento vai aparecer nela.",
                indentDp = 16
            ))
            pairedHost.isBlank() -> renderTvDiscovery(page)
            else -> renderTvRemoteLayout(page, pairedName, pairedHost)
        }
        dropdownGrid.addView(
            page,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                // Altura exata da área visível: os pesos internos dividem
                // esse espaço e o controle inteiro cabe sem rolagem.
                if (isRemote) tvAvailableHeightPx()
                else ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun tvAvailableHeightPx(): Int {
        fun barHeight(name: String): Int {
            val id = resources.getIdentifier(name, "dimen", "android")
            return if (id > 0) resources.getDimensionPixelSize(id) else 0
        }
        val root = inputRootView
        if (root != null && root.height > 0) {
            return (root.height - root.paddingTop - root.paddingBottom)
                .coerceAtLeast(dp(320))
        }
        return (resources.displayMetrics.heightPixels -
            barHeight("status_bar_height") - barHeight("navigation_bar_height"))
            .coerceAtLeast(dp(320))
    }

    private fun renderTvDiscovery(page: LinearLayout) {
        page.addView(gboardNote(
            "Sua TV Philips precisa estar ligada e na mesma rede Wi-Fi do celular. " +
                "Toque nela quando aparecer, ou digite o IP manualmente.",
            indentDp = 16
        ))
        if (tvFound.isEmpty()) {
            page.addView(gboardNote("Procurando TVs na rede…", indentDp = 16))
        }
        tvFound.forEach { (host, name) ->
            page.addView(gboardPageRow(0x105020, name.ifBlank { "Android TV" }, host, chevron = true) {
                startTvPairing(host, name)
            })
        }
        val ipField = stylePageField(EditText(this).apply {
            hint = "IP da TV (ex.: 192.168.0.10)"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
        })
        page.addView(ipField)
        page.addView(tvRow(
            tvButton("Parear pelo IP", heightDp = 52) {
                val host = ipField.text.toString().trim()
                if (host.isBlank()) {
                    tvStatusText = "Digite o IP da TV primeiro."
                    renderTvRemotePage()
                } else {
                    startTvPairing(host, "")
                }
            },
            tvButton("Procurar de novo", heightDp = 52) {
                tvFound.clear()
                tvStatusText = ""
                startTvDiscovery()
                renderTvRemotePage()
            }
        ))
        page.addView(tvRow(tvButton("Voltar", heightDp = 48) { closeDropdown() }))
        // Render puro: a descoberta é iniciada ao abrir o painel ou pelo
        // botão "Procurar de novo", nunca daqui (evita loop em erro).
    }

    private fun startTvDiscovery() {
        tvDiscovery?.stop()
        tvDiscovery = TvDiscovery(this, onFound = { name, host, _ ->
            tvPost {
                if (tvFound[host] != name && tvFound.size < 12) {
                    tvFound[host] = name
                    renderTvRemotePage()
                }
            }
        }, onError = { message ->
            tvPost {
                tvDiscovery?.stop()
                tvDiscovery = null
                tvStatusText = "Não consegui procurar na rede ($message). Digite o IP da TV manualmente."
                renderTvRemotePage()
            }
        }).also { it.start() }
    }

    private fun startTvPairing(host: String, name: String) {
        if (tvPairingInProgress) return
        tvPairingInProgress = true
        tvDiscovery?.stop()
        tvDiscovery = null
        tvClient?.disconnect()
        tvPairingHost = host
        tvStatusText = "Conectando na TV…"
        val client = TvRemoteClient(
            onError = { message -> tvPost { tvStatusText = message; renderTvRemotePage() } }
        )
        // Atribuir ANTES de renderizar: render com client null disparava
        // conexão/descoberta de novo (recursão que travava e fechava o APK).
        tvClient = client
        renderTvRemotePage()
        thread {
            val identity = runCatching { tvIdentity() }.getOrElse {
                tvPost {
                    tvPairingInProgress = false
                    if (tvClient === client) tvClient = null
                    tvStatusText = "Não consegui gerar a identidade do controle. Tente de novo."
                    renderTvRemotePage()
                }
                return@thread
            }
            client.startPairing(
                host = host,
                identity = identity,
                clientName = "Teclado Barra Pro",
                onCodeRequested = {
                    tvPost {
                        tvAwaitingCode = true
                        tvStatusText = "Digite o código de 6 caracteres que apareceu na TV."
                        renderTvRemotePage()
                    }
                },
                onPaired = {
                    tvPrefs().edit()
                        .putString("tv_host", host)
                        .putString("tv_name", name.ifBlank { "Philips TV" })
                        .apply()
                    tvPost {
                        tvAwaitingCode = false
                        tvPairingInProgress = false
                        tvStatusText = "Pareado! Conectando…"
                        // connectTv substitui o cliente do pareamento e
                        // renderiza uma vez; não renderizar antes dele.
                        connectTv(force = true)
                    }
                },
                onError = { message ->
                    tvPost {
                        tvAwaitingCode = false
                        tvPairingInProgress = false
                        if (tvClient === client) tvClient = null
                        tvStatusText = "Não deu pra parear: $message Confira se a TV está ligada e na mesma rede Wi-Fi."
                        renderTvRemotePage()
                    }
                }
            )
        }
    }

    private fun renderTvPairingCode(page: LinearLayout) {
        val codeField = stylePageField(EditText(this).apply {
            hint = "Código da TV (6 caracteres)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            setSingleLine(true)
            gravity = Gravity.CENTER
            textSize = 22f
        })
        page.addView(codeField)
        // Mini teclado hexadecimal: o painel ocupa o teclado, então o código
        // é digitado aqui mesmo, sem depender do campo de texto do app.
        val hexRows = listOf("123456", "7890AB", "CDEF")
        hexRows.forEach { rowChars ->
            page.addView(tvRow(*rowChars.map { ch ->
                tvButton(ch.toString(), heightDp = 52, textSp = 18f) {
                    if (codeField.text.length < 6) codeField.append(ch.toString())
                }
            }.toTypedArray()))
        }
        page.addView(tvRow(
            tvButton("Apagar", heightDp = 52) {
                val current = codeField.text.toString()
                if (current.isNotEmpty()) codeField.setText(current.dropLast(1))
            },
            tvButton("Confirmar código", heightDp = 52, color = pageAccentColor()) {
                val code = codeField.text.toString().trim().uppercase(Locale.ROOT)
                if (code.length != 6) {
                    tvStatusText = "O código tem 6 caracteres."
                    renderTvRemotePage()
                } else if (tvClient?.submitPairingCode(code) != true) {
                    tvStatusText = "Código errado. Confira o código na TV e tente de novo."
                    renderTvRemotePage()
                } else {
                    tvStatusText = "Código aceito, finalizando o pareamento…"
                    renderTvRemotePage()
                }
            },
            tvButton("Cancelar", heightDp = 52) {
                tvClient?.disconnect()
                tvClient = null
                tvPairingInProgress = false
                tvAwaitingCode = false
                tvStatusText = ""
                renderTvRemotePage()
            }
        ))
    }

    private fun connectTv(force: Boolean = false) {
        val host = tvPrefs().getString("tv_host", "") ?: ""
        // Idempotente: uma conexão por vez; já conectado não reconecta
        // (exceto Reconectar manual / pós-pareamento, com force).
        if (!TvConnectGuard.shouldConnect(
                hostBlank = host.isBlank(),
                pairingInProgress = tvPairingInProgress,
                connecting = tvConnecting,
                alreadyConnected = tvClient?.isConnected == true,
                force = force
            )
        ) return
        tvConnecting = true
        tvUiConnected = false
        tvClient?.disconnect()
        tvStatusText = "Conectando na TV…"
        val client = TvRemoteClient(
            onState = { state ->
                tvPost {
                    if (state == TvConnectionState.CONNECTED && !tvUiConnected) {
                        tvConnecting = false
                        tvUiConnected = true
                        tvStatusText = "Conectado"
                        renderTvRemotePage()
                    }
                }
            },
            onError = { message ->
                tvPost {
                    tvConnecting = false
                    tvUiConnected = false
                    tvStatusText = "Conexão com a TV caiu: $message"
                    renderTvRemotePage()
                }
            },
            onVolume = { volume ->
                // Volume pode vir em rajada: só o texto de status muda,
                // nunca um render completo do controle.
                tvPost {
                    tvUpdateStatus(
                        if (volume.muted) "Mudo" else "Volume ${volume.level}/${volume.max}"
                    )
                }
            }
        )
        // Atribuir ANTES de renderizar (era a recursão: render via client
        // null, chamava connectTv, que renderizava de novo… até fechar).
        tvClient = client
        renderTvRemotePage()
        thread {
            val identity = runCatching { tvIdentity() }.getOrElse {
                tvPost {
                    tvConnecting = false
                    if (tvClient === client) tvClient = null
                    tvStatusText = "Não consegui gerar a identidade do controle. Toque em Reconectar."
                    renderTvRemotePage()
                }
                return@thread
            }
            client.connect(
                host = host,
                identity = identity,
                packageName = packageName,
                onConnected = {
                    tvPost {
                        // onState(CONNECTED) já renderizou; não duplicar.
                        tvConnecting = false
                        if (!tvUiConnected) {
                            tvUiConnected = true
                            tvStatusText = "Conectado"
                            renderTvRemotePage()
                        }
                    }
                },
                onError = { message ->
                    tvPost {
                        // Sem retry automático: erro mostra Reconectar e para.
                        tvConnecting = false
                        tvUiConnected = false
                        tvStatusText = "Não consegui conectar: $message Confira se a TV está ligada e na mesma rede Wi-Fi."
                        renderTvRemotePage()
                    }
                }
            )
        }
    }

    // Códigos Fluent (fluent-mapa.tsv) — nada de glifo que a fonte do
    // aparelho não tem (o ⏻ virava caixa com X no realme do Fernando).
    private object TvIcons {
        const val POWER = 0x103B0F        // power_24_regular
        const val SOURCE = 0x1003C6       // arrow_enter_left_24_regular
        const val VIDEO = 0x103A7E        // play_24_regular
        const val MIC = 0x1030D9          // mic_24_regular
        const val SETTINGS = 0x10402C     // settings_24_regular
        const val BACK = 0x100495         // arrow_left_24_regular
        const val HOME = 0x102820         // home_24_regular
        const val UP = 0x1011FB           // chevron_up_24_regular
        const val DOWN = 0x1011CB         // chevron_down_24_regular
        const val LEFT = 0x1011DF         // chevron_left_24_regular
        const val RIGHT = 0x1011ED        // chevron_right_24_regular
        const val MUTE = 0x104416         // speaker_mute_24_regular
        const val LIST = 0x102D9B         // list_24_regular
        const val APPS = 0x1001F8         // apps_24_regular
        const val PLAY_PAUSE = 0x10356A   // pause_24_regular
        const val REWIND = 0x103DBF       // rewind_24_regular
        const val FAST_FORWARD = 0x1021D7 // fast_forward_24_regular
        const val PREVIOUS = 0x103B8A     // previous_24_regular
        const val NEXT = 0x103285         // next_24_regular
        const val PLAY = 0x103A7E         // play_24_regular
        const val PAUSE = 0x10356A        // pause_24_regular
        const val KEYBOARD = 0x102A26     // keyboard_24_filled
    }

    private fun tvText(
        value: String,
        sp: Float,
        color: Int,
        bold: Boolean = false,
        gravity: Int = Gravity.CENTER
    ): TextView = TextView(this).apply {
        text = value
        textSize = sp
        setTextColor(color)
        this.gravity = gravity
        if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    /** Hambúrguer desenhado (3 barrinhas), sem depender de glifo. */
    private fun tvMenuButton(action: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            contentDescription = "Opções do controle"
            isClickable = true
            setPadding(dp(10), dp(14), dp(10), dp(14))
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
            repeat(3) { index ->
                addView(View(this@SuperKeyboardService).apply {
                    setBackgroundColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(dp(24), dp(3)).apply {
                        if (index > 0) topMargin = dp(5)
                    }
                })
            }
            setOnClickListener {
                try { playKeyFeedback(this); action() } catch (_: Exception) { }
            }
        }

    /**
     * Configuração do controle (menu ☰): direcional botões/gestos,
     * reconectar, esquecer/reparear e sair. O texto pra TV NÃO fica
     * aqui: abre pelo botão de teclado na fileira de mídia, por cima
     * da área do direcional (ver renderTvTextPad).
     */
    private fun renderTvConfig(page: LinearLayout, tvName: String, tvHost: String) {
        val ink = Color.WHITE
        val muted = Color.parseColor("#A7AEBA")
        val btnBg = Color.parseColor("#26282E")
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        page.addView(panel)
        panel.addView(tvText("Configuração do controle", 18f, ink, bold = true))
        panel.addView(tvText(
            "${tvName.ifBlank { "Philips TV" }} · $tvHost", 12f, muted
        ).apply { setPadding(0, dp(2), 0, dp(12)) })
        panel.addView(tvRow(
            tvButton("Reconectar", heightDp = 48, textSp = 14f, color = ink, bg = btnBg) {
                connectTv(force = true)
            },
            tvButton("Esquecer TV / reparear", heightDp = 48, textSp = 14f,
                color = ink, bg = btnBg) { forgetTv() }
        ))
        // Direcional: botões (losango) ou gestos (touchpad).
        val gestureMode = tvPrefs().getString("tv_dpad_mode", "botoes") == "gestos"
        panel.addView(tvText("Direcional", 15f, ink, bold = true,
            gravity = Gravity.START).apply { setPadding(dp(6), dp(12), 0, dp(2)) })
        panel.addView(tvRow(
            tvButton("Botões", heightDp = 48, textSp = 14f,
                color = if (!gestureMode) Color.parseColor("#7FD4FF") else ink,
                bg = btnBg) {
                tvPrefs().edit().putString("tv_dpad_mode", "botoes").apply()
                renderTvRemotePage()
            },
            tvButton("Gestos", heightDp = 48, textSp = 14f,
                color = if (gestureMode) Color.parseColor("#7FD4FF") else ink,
                bg = btnBg) {
                tvPrefs().edit().putString("tv_dpad_mode", "gestos").apply()
                renderTvRemotePage()
            }
        ))
        panel.addView(tvText(
            "Nos gestos, arrastar move o foco na TV e tocar confirma. " +
                "O círculo mostra seu dedo aqui no celular; a TV recebe " +
                "movimentos do direcional (o protocolo não tem cursor de mouse).",
            12f, muted, gravity = Gravity.START
        ).apply { setPadding(dp(6), dp(2), dp(6), dp(8)) })
        panel.addView(tvRow(
            tvButton("Voltar ao controle", heightDp = 52, textSp = 15f,
                color = ink, bg = btnBg) {
                tvMenuOpen = false
                renderTvRemotePage()
            },
            tvButton("Sair do controle", heightDp = 52, textSp = 15f,
                color = ink, bg = btnBg) { closeDropdown() }
        ))
    }

    /**
     * Mini teclado de texto pra TV, aberto pelo botão de teclado da
     * fileira de mídia por cima da área do direcional (mesmo espaço,
     * peso 252 — o controle continua inteiro sem rolar). É o caminho
     * confiável num IME: o painel ocupa a janela do teclado e as
     * teclas estão escondidas, então um EditText nunca abriria
     * teclado. Enviar manda o texto e volta ao direcional; o
     * rascunho fica preservado se fechar sem enviar.
     */
    private fun renderTvTextPad(
        ink: Int, muted: Int, btnBg: Int,
        sp: (Float) -> Float,
        wRow: (Float, Array<Button>) -> LinearLayout
    ): LinearLayout {
        val pad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 252f
            ).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) }
        }
        // Campo de texto (exibição; quem digita é o mini teclado).
        pad.addView(TextView(this).apply {
            text = tvTextDraft.ifBlank { "Texto pra enviar pra TV (busca, login…)" }
            setTextColor(if (tvTextDraft.isBlank()) muted else ink)
            textSize = sp(15f)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = GradientDrawable().apply {
                setColor(btnBg)
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.8f
            ).apply { setMargins(dp(3), dp(2), dp(3), dp(4)) }
        })
        val rows = listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm")
        rows.forEach { rowChars ->
            pad.addView(wRow(1f, rowChars.map { ch ->
                val shown = if (tvTextShift) ch.uppercaseChar() else ch
                tvButton(shown.toString(), heightDp = 48, textSp = sp(16f),
                    color = ink, bg = btnBg) {
                    tvTextDraft += shown
                    renderTvRemotePage()
                }
            }.toTypedArray()))
        }
        pad.addView(wRow(1f, arrayOf(
            tvButton(if (tvTextShift) "ABC" else "abc", heightDp = 48,
                textSp = sp(14f), color = ink, bg = btnBg) {
                tvTextShift = !tvTextShift
                renderTvRemotePage()
            },
            tvButton("Espaço", weight = 2f, heightDp = 48, textSp = sp(14f),
                color = ink, bg = btnBg) {
                tvTextDraft += " "
                renderTvRemotePage()
            },
            tvButton("Apagar", heightDp = 48, textSp = sp(14f),
                color = ink, bg = btnBg) {
                if (tvTextDraft.isNotEmpty()) {
                    tvTextDraft = tvTextDraft.dropLast(1)
                    renderTvRemotePage()
                }
            },
            tvButton("Limpar", heightDp = 48, textSp = sp(14f),
                color = ink, bg = btnBg) {
                tvTextDraft = ""
                renderTvRemotePage()
            }
        )))
        pad.addView(wRow(1f, arrayOf(
            tvButton("Fechar", heightDp = 48, textSp = sp(14f),
                color = ink, bg = btnBg) {
                tvTextPadOpen = false
                renderTvRemotePage()
            },
            tvButton("Enviar texto pra TV", weight = 2f, heightDp = 48,
                textSp = sp(15f),
                color = Color.parseColor("#7FD4FF"), bg = btnBg) {
                when {
                    tvTextDraft.isBlank() -> tvUpdateStatus("Digite o texto primeiro.")
                    tvClient?.sendText(tvTextDraft) == true -> {
                        tvTextDraft = ""
                        tvTextPadOpen = false
                        renderTvRemotePage()
                        // Depois do redesenho, mostra a confirmação no rodapé.
                        tvHandler.postDelayed({
                            tvStatusText = ""
                            tvUpdateStatus("Texto enviado.")
                        }, 200)
                    }
                    else -> tvUpdateStatus("Sem conexão com a TV. Toque em Reconectar.")
                }
            }
        )))
        return pad
    }

    private fun renderTvRemoteLayout(page: LinearLayout, tvName: String, tvHost: String) {
        if (tvMenuOpen) {
            renderTvConfig(page, tvName, tvHost)
            return
        }
        val connected = tvClient?.isConnected == true
        val ink = Color.WHITE
        val muted = Color.parseColor("#A7AEBA")
        val btnBg = Color.parseColor("#26282E")
        // Controle inteiro na altura disponível, sem rolar: cada seção
        // recebe peso proporcional ao desenho de referência (~1080dp) e
        // encolhe/estica com a tela; fontes escalam junto.
        val density = resources.displayMetrics.density
        val availableDp = (tvAvailableHeightPx() / density).toInt()
        val scale = (availableDp / 900f).coerceIn(0.5f, 1f)
        fun sp(v: Float): Float = v * (0.72f + 0.28f * scale)
        fun sd(v: Int): Int = (v * scale).toInt().coerceAtLeast(20)
        // Linha com peso vertical; botões preenchem a altura da linha.
        fun wRow(weight: Float, vararg buttons: Button): LinearLayout =
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, weight
                )
                buttons.forEach { btn ->
                    val w = (btn.layoutParams as? LinearLayout.LayoutParams)?.weight ?: 1f
                    btn.layoutParams = LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.MATCH_PARENT, if (w > 0f) w else 1f)
                        .apply { setMargins(dp(3), dp(2), dp(3), dp(2)) }
                    addView(btn)
                }
            }
        // Sem fundo/cartão: botões direto sobre a página, tela cheia.
        val remote = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(2), dp(6), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        page.addView(remote)

        // Topo: menu ☰ | PHILIPS / AMBILIGHT | power vermelho circular.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 50f
            )
        }
        header.addView(tvMenuButton {
            tvMenuOpen = true
            renderTvRemotePage()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(sd(52)), dp(sd(52)))
        })
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(tvText("PHILIPS", sp(20f), ink, bold = true))
            addView(tvText("AMBILIGHT", sp(13f), Color.parseColor("#7FD4FF"), bold = true))
        })
        header.addView(tvIconButton(
            TvIcons.POWER, "Ligar/Desligar", weight = 0f, heightDp = sd(52),
            textSp = sp(24f),
            color = Color.parseColor("#FF5252"), bg = btnBg, radiusDp = sd(26)
        ) { tvKey(26) }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(sd(52)), dp(sd(52))).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            }
        })
        remote.addView(header)

        if (!connected) {
            remote.addView(wRow(44f, tvButton(
                "Reconectar", heightDp = 44, textSp = sp(14f),
                color = Color.parseColor("#7FD4FF"), bg = btnBg
            ) { connectTv(force = true) }))
        }

        // Fileira: Fonte, vídeo/play, microfone, engrenagem.
        remote.addView(wRow(46f,
            tvIconButton(TvIcons.SOURCE, "Fonte", bg = btnBg, textSp = sp(24f)) { tvKey(178) },
            tvIconButton(TvIcons.VIDEO, "Play/Pause", bg = btnBg, textSp = sp(24f)) { tvKey(85) },
            tvIconButton(
                TvIcons.MIC, "Assistente", bg = btnBg, textSp = sp(24f),
                color = Color.parseColor("#7FD4FF")
            ) { tvKey(219) },
            tvIconButton(TvIcons.SETTINGS, "Configurações da TV", bg = btnBg,
                textSp = sp(24f)) { tvKey(176) }
        ))

        // Cores como barrinhas (vermelho/verde/amarelo/azul).
        remote.addView(wRow(24f,
            tvButton("", heightDp = 34, bg = Color.parseColor("#E53935"),
                description = "Vermelho") { tvKey(183) },
            tvButton("", heightDp = 34, bg = Color.parseColor("#43A047"),
                description = "Verde") { tvKey(184) },
            tvButton("", heightDp = 34, bg = Color.parseColor("#FDD835"),
                description = "Amarelo") { tvKey(185) },
            tvButton("", heightDp = 34, bg = Color.parseColor("#1E88E5"),
                description = "Azul") { tvKey(186) }
        ))

        // Atalhos brancos grandes, 2 por fileira, como no controle físico.
        fun appButton(label: String, color: Int, action: () -> Unit): Button =
            tvButton(label, heightDp = 62, textSp = sp(17f), color = color,
                bg = Color.WHITE, radiusDp = 12, action = action)
        remote.addView(wRow(50f,
            appButton("NETFLIX", Color.parseColor("#E50914")) {
                tvAppLink("netflix://", "Netflix")
            },
            appButton("YouTube", Color.parseColor("#202124")) {
                tvAppLink("https://www.youtube.com", "YouTube")
            }
        ))
        remote.addView(wRow(50f,
            appButton("prime video", Color.parseColor("#00A8E1")) {
                tvAppLink("https://app.primevideo.com", "Prime Video")
            },
            tvIconButton(
                TvIcons.APPS, "Apps", heightDp = 62, textSp = sp(24f),
                color = Color.parseColor("#202124"), bg = Color.WHITE, radiusDp = 12
            ) { tvKey(284) }
        ))

        // Balancins verticais: volume (esq.) e canal (dir.), 123 no centro.
        fun rocker(
            upLabel: String, upCode: Int,
            midIcon: Int, midLabel: String, midCode: Int,
            downLabel: String, downCode: Int
        ): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(btnBg)
                cornerRadius = dp(18).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                setMargins(dp(3), dp(4), dp(3), dp(4))
            }
            addView(tvButton(upLabel, heightDp = 52, textSp = sp(22f), color = ink,
                bg = Color.TRANSPARENT, description = "$midLabel mais") { tvKey(upCode) }
                .apply { layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) })
            addView(tvIconButton(midIcon, midLabel, heightDp = 48, textSp = sp(24f),
                color = muted, bg = Color.TRANSPARENT) { tvKey(midCode) }
                .apply { layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) })
            addView(tvButton(downLabel, heightDp = 52, textSp = sp(22f), color = ink,
                bg = Color.TRANSPARENT, description = "$midLabel menos") { tvKey(downCode) }
                .apply { layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) })
        }
        val rockers = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 132f
            )
        }
        rockers.addView(rocker("+", 24, TvIcons.MUTE, "Mudo", 164, "−", 25))
        rockers.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            addView(tvButton("123", heightDp = sd(76), textSp = sp(17f), color = ink,
                bg = btnBg, radiusDp = sd(38), description = "Teclado numérico") {
                tvNumericPadOpen = !tvNumericPadOpen
                if (tvNumericPadOpen) tvTextPadOpen = false
                renderTvRemotePage()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(dp(sd(76)), dp(sd(76)))
            })
            addView(tvIconButton(TvIcons.PLAY_PAUSE, "Play/Pause", heightDp = sd(52),
                textSp = sp(24f),
                color = ink, bg = Color.TRANSPARENT) { tvKey(85) }
                .apply { layoutParams = LinearLayout.LayoutParams(dp(sd(64)), dp(sd(52))) })
        })
        rockers.addView(rocker("+", 166, TvIcons.LIST, "Lista de canais", 165, "−", 167))
        remote.addView(rockers)

        // Voltar / TV-EXIT / Home.
        remote.addView(wRow(46f,
            tvIconButton(TvIcons.BACK, "Voltar", bg = btnBg, textSp = sp(24f)) { tvKey(4) },
            tvButton("TV / EXIT", heightDp = 56, textSp = sp(14f), color = ink, bg = btnBg) {
                tvKey(4)
            },
            tvIconButton(TvIcons.HOME, "Home", bg = btnBg, textSp = sp(24f)) { tvKey(3) }
        ))

        if (tvTextPadOpen) {
            // Mini teclado de texto por cima da área do direcional.
            remote.addView(renderTvTextPad(ink, muted, btnBg, ::sp) { weight, buttons ->
                wRow(weight, *buttons)
            })
        } else if (tvNumericPadOpen) {
            // Numérico ocupa o lugar do direcional (sem empurrar o resto).
            val pad = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 252f
                )
            }
            listOf("123", "456", "789", " 0 ").forEach { rowChars ->
                pad.addView(wRow(1f, *rowChars.map { ch ->
                    if (ch == ' ') {
                        tvButton("", heightDp = 52, bg = Color.TRANSPARENT) { }
                    } else {
                        tvButton(ch.toString(), heightDp = 52, textSp = sp(20f),
                            color = ink, bg = btnBg) { tvKey(7 + (ch - '0')) }
                    }
                }.toTypedArray()))
            }
            remote.addView(pad)
        } else {
            // Direcional desenhado por geometria calculada (losango
            // simétrico, setas iguais nas 4 pontas, OK central) ou, no
            // modo gestos, touchpad com cursor seguindo o dedo.
            val gestureMode = tvPrefs().getString("tv_dpad_mode", "botoes") == "gestos"
            val dpad = TvDpadView(this, gestureMode) { code -> tvKey(code) }
            dpad.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 252f
            ).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) }
            remote.addView(dpad)
        }
        // Mídia (retroceder/pause/[teclado]/play/avançar + anterior/próxima).
        // O botão de teclado, no meio entre pause e play, abre o mini
        // teclado de texto pra TV por cima da área do direcional.
        remote.addView(wRow(46f,
            tvIconButton(TvIcons.REWIND, "Retroceder", bg = btnBg, textSp = sp(24f)) { tvKey(89) },
            tvIconButton(TvIcons.PAUSE, "Pause", bg = btnBg, textSp = sp(24f)) { tvKey(127) },
            tvIconButton(
                TvIcons.KEYBOARD, "Teclado de texto pra TV", bg = btnBg,
                textSp = sp(24f),
                color = if (tvTextPadOpen) Color.parseColor("#7FD4FF") else ink
            ) {
                tvTextPadOpen = !tvTextPadOpen
                if (tvTextPadOpen) tvNumericPadOpen = false
                renderTvRemotePage()
            },
            tvIconButton(TvIcons.PLAY, "Play", bg = btnBg, textSp = sp(24f)) { tvKey(126) },
            tvIconButton(TvIcons.FAST_FORWARD, "Avançar", bg = btnBg, textSp = sp(24f)) { tvKey(90) }
        ))
        remote.addView(wRow(40f,
            tvIconButton(TvIcons.PREVIOUS, "Anterior", heightDp = 48, bg = btnBg,
                textSp = sp(24f)) { tvKey(88) },
            tvIconButton(TvIcons.NEXT, "Próxima", heightDp = 48, bg = btnBg,
                textSp = sp(24f)) { tvKey(87) }
        ))

        // Rodapé: PHILIPS + estado com pontinhos azuis.
        remote.addView(tvText("PHILIPS", sp(15f), ink, bold = true).apply {
            setPadding(0, dp(3), 0, 0)
        })
        val stateLabel = if (connected) {
            "Conectado · ${tvName.ifBlank { "Philips TV" }} · $tvHost"
        } else {
            "Desconectado · ${tvName.ifBlank { "Philips TV" }} · $tvHost"
        }
        remote.addView(tvText("●  $stateLabel  ●", sp(11f),
            Color.parseColor("#7FD4FF")).apply { tvFooterStatusView = this })
        // Render puro: conectar é ação de abrir o painel / botão Reconectar.
    }


    /**
     * Direcional do controle desenhado por geometria calculada:
     * losango simétrico centrado, 4 setas do mesmo tamanho nas pontas,
     * OK circular central e cantos alinhados. No modo gestos vira
     * touchpad: arrastar gera passos do direcional (limiar fixo, ver
     * TvGestureSteps), tocar confirma, toque longo/dois dedos volta;
     * um círculo mostra o dedo na tela do celular.
     */
    private inner class TvDpadView(
        context: Context,
        private val gestureMode: Boolean,
        private val onKey: (Int) -> Unit
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private fun px(v: Float): Float = v * density
        private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1B1C20")
        }
        private val diamondPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#26282E")
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = px(1f)
            color = Color.parseColor("#3A3D44")
        }
        private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        private val okPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#33363E")
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A7AEBA")
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7FD4FF")
        }
        private val cursorRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = px(2f)
            color = Color.parseColor("#7FD4FF")
        }
        private var fingerX = -1f
        private var fingerY = -1f
        private var downX = 0f
        private var downY = 0f
        private var downTime = 0L
        private var accX = 0f
        private var accY = 0f
        private var moved = false
        private var longFired = false
        private var cancelled = false
        private val longPressRunnable = Runnable {
            if (!moved && fingerX >= 0f) {
                longFired = true
                onKey(4) // voltar
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            }
        }

        init {
            contentDescription = if (gestureMode) {
                "Touchpad do direcional: arraste para mover, toque para confirmar"
            } else {
                "Direcional: cima, baixo, esquerda, direita e OK"
            }
            isClickable = true
        }

        private fun centerX(): Float = width / 2f
        private fun centerY(): Float = height / 2f
        private fun radius(): Float = minOf(width, height) * 0.44f
        private fun okRadius(): Float = minOf(width, height) * 0.115f

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = centerX(); val cy = centerY(); val r = radius()
            // Painel do direcional (sem cartão atrás do controle inteiro).
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(),
                px(20f), px(20f), panelPaint)
            // Losango simétrico: vértices nas 4 pontas.
            val diamond = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r, cy)
                lineTo(cx, cy + r)
                lineTo(cx - r, cy)
                close()
            }
            canvas.drawPath(diamond, diamondPaint)
            canvas.drawPath(diamond, strokePaint)
            // Setas iguais nas 4 pontas (mesma distância e tamanho).
            val arrowDist = r * 0.68f
            val arrowSize = minOf(width, height) * 0.045f
            arrowPaint.strokeWidth = px(3f)
            drawChevron(canvas, cx, cy - arrowDist, arrowSize, 0)
            drawChevron(canvas, cx, cy + arrowDist, arrowSize, 1)
            drawChevron(canvas, cx - arrowDist, cy, arrowSize, 2)
            drawChevron(canvas, cx + arrowDist, cy, arrowSize, 3)
            // OK circular central.
            canvas.drawCircle(cx, cy, okRadius(), okPaint)
            textPaint.textSize = okRadius() * 0.62f
            val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText("OK", cx, baseline, textPaint)
            // Cantos alinhados.
            cornerPaint.textSize = px(11f)
            cornerPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("TV GUIDE", px(14f), px(22f), cornerPaint)
            canvas.drawText("OPTIONS", px(14f), height - px(12f), cornerPaint)
            cornerPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("MENU", width - px(14f), px(22f), cornerPaint)
            canvas.drawText("CC", width - px(14f), height - px(12f), cornerPaint)
            // Cursor do modo gestos seguindo o dedo.
            if (gestureMode && fingerX >= 0f) {
                canvas.drawCircle(fingerX, fingerY, px(26f), cursorRingPaint)
                canvas.drawCircle(fingerX, fingerY, px(7f), cursorPaint)
            }
        }

        private fun drawChevron(canvas: Canvas, x: Float, y: Float, size: Float, dir: Int) {
            val path = Path()
            when (dir) {
                0 -> { // cima
                    path.moveTo(x - size, y + size * 0.6f)
                    path.lineTo(x, y - size * 0.6f)
                    path.lineTo(x + size, y + size * 0.6f)
                }
                1 -> { // baixo
                    path.moveTo(x - size, y - size * 0.6f)
                    path.lineTo(x, y + size * 0.6f)
                    path.lineTo(x + size, y - size * 0.6f)
                }
                2 -> { // esquerda
                    path.moveTo(x + size * 0.6f, y - size)
                    path.lineTo(x - size * 0.6f, y)
                    path.lineTo(x + size * 0.6f, y + size)
                }
                else -> { // direita
                    path.moveTo(x - size * 0.6f, y - size)
                    path.lineTo(x + size * 0.6f, y)
                    path.lineTo(x - size * 0.6f, y + size)
                }
            }
            canvas.drawPath(path, arrowPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x; downY = event.y
                    fingerX = event.x; fingerY = event.y
                    fingerPrevX = event.x; fingerPrevY = event.y
                    downTime = event.eventTime
                    accX = 0f; accY = 0f
                    moved = false; longFired = false; cancelled = false
                    if (gestureMode) postDelayed(longPressRunnable, 550L)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (gestureMode && !cancelled) {
                        cancelled = true
                        removeCallbacks(longPressRunnable)
                        onKey(4) // dois dedos = voltar
                    }
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!gestureMode) return true
                    fingerX = event.x; fingerY = event.y
                    val dx = event.x - downX
                    val dy = event.y - downY
                    if (kotlin.math.hypot(dx, dy) > px(12f)) {
                        moved = true
                        removeCallbacks(longPressRunnable)
                    }
                    if (!cancelled) {
                        // Passos proporcionais ao arrasto desde o último passo.
                        accX += event.x - (fingerPrevX ?: event.x)
                        accY += event.y - (fingerPrevY ?: event.y)
                        val result = TvGestureSteps.steps(accX, accY, px(30f))
                        accX = result.remainingX
                        accY = result.remainingY
                        result.keys.forEach { onKey(it) }
                    }
                    fingerPrevX = event.x; fingerPrevY = event.y
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    removeCallbacks(longPressRunnable)
                    val wasGesture = gestureMode
                    fingerX = -1f; fingerY = -1f
                    fingerPrevX = null; fingerPrevY = null
                    invalidate()
                    if (cancelled || longFired) return true
                    if (wasGesture) {
                        val dist = kotlin.math.hypot(event.x - downX, event.y - downY)
                        if (!moved && dist <= px(12f) &&
                            event.eventTime - downTime <= 400L
                        ) {
                            onKey(23) // toque = OK
                        }
                    } else {
                        onKey(tapKey(event.x, event.y))
                    }
                    performClick()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(longPressRunnable)
                    fingerX = -1f; fingerY = -1f
                    fingerPrevX = null; fingerPrevY = null
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private var fingerPrevX: Float? = null
        private var fingerPrevY: Float? = null

        private fun tapKey(x: Float, y: Float): Int {
            val cx = centerX(); val cy = centerY()
            // Cantos primeiro (zonas alinhadas com os rótulos).
            val cornerW = width * 0.30f
            val cornerH = height * 0.20f
            if (y < cornerH && x < cornerW) return 172 // TV GUIDE
            if (y < cornerH && x > width - cornerW) return 82 // MENU
            if (y > height - cornerH && x < cornerW) return 165 // OPTIONS
            if (y > height - cornerH && x > width - cornerW) return 175 // CC
            val dx = x - cx; val dy = y - cy
            if (kotlin.math.hypot(dx, dy) <= okRadius() * 1.25f) return 23
            return if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                if (dx > 0) 22 else 21
            } else {
                if (dy > 0) 20 else 19
            }
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }

    private fun forgetTv() {
        tvClient?.disconnect()
        tvClient = null
        tvConnecting = false
        tvUiConnected = false
        tvPairingInProgress = false
        tvAwaitingCode = false
        tvMenuOpen = false
        tvNumericPadOpen = false
        tvTextPadOpen = false
        tvPrefs().edit().remove("tv_host").remove("tv_name").apply()
        tvFound.clear()
        tvStatusText = ""
        startTvDiscovery()
        renderTvRemotePage()
    }

    // ==================== MODO OFICINA ====================

    private fun runWorkshopAction(label: String, action: () -> Unit) {
        try {
            action()
        } catch (error: Exception) {
            android.util.Log.e("TecladoModoOficina", "Falha ao executar: $label", error)
            Toast.makeText(this, "Não foi possível aplicar \"$label\". O ajuste foi interrompido sem fechar o teclado.", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Item do Modo Oficina como linha estilo Gboard (mesmo visual das
     * Configurações): ícone Fluent à esquerda, título + subtítulo cinza,
     * sem caixa. Prefixos decorativos antigos (‹, ＋, ⚠, › final) saem do
     * texto porque o ícone/chevron já cumprem esse papel.
     */
    private fun workshopButton(
        label: String,
        detail: String = "",
        iconCode: Int? = null,
        chevron: Boolean = false,
        action: (() -> Unit)? = null
    ): View {
        val title = label
            .removePrefix("‹ ").removePrefix("＋ ").removePrefix("⚠ ")
            .removeSuffix(" ›").trim()
        val row = gboardPageRow(
            iconCode = iconCode ?: pageIconForLabel(title),
            title = title,
            subtitle = detail,
            chevron = chevron,
            action = action?.let { callback -> { runWorkshopAction(title, callback) } }
        )
        return row
    }

    private fun workshopPage(title: String, back: Boolean = true): LinearLayout {
        showKeyboardSettings()
        dropdownTitle.text = title
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(24))
        }
        if (back) page.addView(workshopButton("Voltar ao Modo Oficina") { openWorkshop() })
        dropdownGrid.addView(page, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return page
    }

    private fun openWorkshop() {
        val page = workshopPage("Modo Oficina", false)
        page.addView(workshopButton("Voltar às configurações", "Retornar ao painel principal do teclado") {
            showKeyboardSettings()
        })
        if (layoutEditorHasPendingChanges) {
            page.addView(workshopButton("Alterações pendentes", "Retomar o editor para aplicar ou cancelar") {
                openKeyLayoutEditor()
            })
        }
        page.addView(gboardNote("Personalize, organize e administre seu teclado em um espaço separado da digitação."))

        fun tool(iconCode: Int, title: String, description: String, action: () -> Unit) {
            page.addView(workshopButton(title, description, iconCode = iconCode, chevron = true, action = action))
        }

        page.addView(gboardSectionHeader("Personalização", "Ajuste o visual e a estrutura das teclas"))
        tool(0x102650, "Editor do teclado", "Mover, trocar, redimensionar e salvar layouts") { openKeyLayoutEditor() } // grid_24_regular
        tool(0x101872, "Aparência e temas", "Temas, tipografia, escala e altura das teclas") { showKeyboardSettings() } // dark_theme_24_regular
        tool(0x103459, "Paleta Universal", "Cores gerais e individuais, favoritos e prévia") { openUniversalColorPalette() } // paint_brush_24_regular
        tool(0x104C6D, "Fontes", "Explorar e aplicar as 100 famílias tipográficas") { showFontLibrary() } // text_font_24_regular
        tool(0x1008D0, "Dicionário pessoal", "Adicionar, editar, excluir e importar palavras") { openWorkshopDictionary() } // book_24_regular
        tool(0x103E64, "Dimensões", "Largura e altura da barra, sugestões, abas e teclado") { openWorkshopSizes() } // ruler_24_regular
        tool(0x1026D9, "Gestos e interação", "Configurar pressão longa, digitação por deslize e cursor") { openWorkshopGestures() } // hand_right_24_regular

        page.addView(gboardSectionHeader("Organização", "Gerencie ferramentas, categorias e acesso rápido"))
        tool(0x102D9B, "Categorias e comandos", "Pesquisar, executar, organizar e renomear comandos") { openWorkshopCatalog() } // list_24_regular
        tool(0x104F4D, "Barra horizontal", "Adicionar e organizar ferramentas existentes") { showToolbarAddPanel() } // toolbox_24_regular
        tool(0x1046C2, "Ícones internos", "Escolher símbolos leves ou restaurar ícones automáticos") { openWorkshopIcons() } // symbols_24_regular

        page.addView(gboardSectionHeader("Automação", "Monte sequências reutilizando comandos disponíveis"))
        tool(0x1022AD, "Criador de macros", "Criar, editar, executar e acompanhar sequências") { openWorkshopMacros() } // flash_24_regular

        page.addView(gboardSectionHeader("Administração", "Salve, restaure e verifique suas configurações"))
        tool(0x103735, "Perfis", "Salvar, aplicar, renomear e duplicar configurações") { openWorkshopProfiles() } // person_24_regular
        tool(0x101939, "Backup e restauração", "Exportar e importar personalizações com validação") { openWorkshopBackup() } // database_24_regular
        tool(0x10460B, "Central de diagnóstico", "Verificar comandos, atalhos e integridade") { openWorkshopDiagnostics() } // stethoscope_24_regular
    }

    // ==================== AJUSTE VISUAL DO MODO OFICINA ====================

    private fun workshopGestureValue(key: String): Int {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        return when (key) {
            "long_press_ms" -> WorkshopGesturePolicy.longPressMillis(
                prefs.getInt("workshop_gesture_long_press_ms_v1", WorkshopGesturePolicy.DEFAULT_LONG_PRESS_MS)
            )
            "swipe_distance_dp" -> WorkshopGesturePolicy.swipeDistanceDp(
                prefs.getInt("workshop_gesture_swipe_distance_dp_v1", WorkshopGesturePolicy.DEFAULT_SWIPE_DISTANCE_DP)
            )
            "cursor_step_dp" -> WorkshopGesturePolicy.cursorStepDp(
                prefs.getInt("workshop_gesture_cursor_step_dp_v1", WorkshopGesturePolicy.DEFAULT_CURSOR_STEP_DP)
            )
            else -> 0
        }
    }

    private fun openWorkshopDictionary() {
        val page = workshopPage("Dicionário pessoal")
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val search = stylePageField(EditText(this).apply {
            hint = "Pesquisar palavras..."
            setSingleLine(true)
        })
        val summary = TextView(this).apply {
            textSize = 13f
            setTextColor(pageMutedColor())
            setPadding(dp(76), dp(10), dp(16), dp(6))
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun persist() {
            val cleaned = personalWords.map { WorkshopDictionaryPolicy.normalize(it) }
                .filter { WorkshopDictionaryPolicy.isValidWord(it) }
                .toCollection(linkedSetOf())
            personalWords.clear()
            personalWords.addAll(cleaned)
            prefs.edit().putStringSet("personal_words_pt", personalWords.toSet()).apply()
            invalidateDictionaryCache()
            updateSuggestions()
        }
        var render: (String) -> Unit = {}
        fun editWord(existing: String? = null) {
            val field = EditText(this).apply {
                hint = "Uma palavra, sem espaços"
                setSingleLine(true)
                if (existing != null) setText(existing)
            }
            android.app.AlertDialog.Builder(this)
                .setTitle(if (existing == null) "Adicionar palavra" else "Editar palavra")
                .setView(field)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar") { _, _ ->
                    val word = WorkshopDictionaryPolicy.normalize(field.text.toString())
                    if (!WorkshopDictionaryPolicy.isValidWord(word)) {
                        Toast.makeText(this, "Digite uma palavra válida, com até 48 caracteres.", Toast.LENGTH_LONG).show()
                        return@setPositiveButton
                    }
                    if (existing != null && existing != word) personalWords.remove(existing)
                    personalWords.add(word)
                    persist()
                    render(search.text.toString())
                }.show()
        }
        render = { filter: String ->
            list.removeAllViews()
            val matches = personalWords.sorted().filter { it.contains(filter.trim(), ignoreCase = true) }
            summary.text = "${matches.size} palavra(s) encontrada(s) · ${personalWords.size} cadastrada(s)"
            if (matches.isEmpty()) {
                list.addView(TextView(this).apply {
                    text = if (personalWords.isEmpty()) "Seu dicionário pessoal está vazio." else "Nenhuma palavra corresponde à pesquisa."
                    textSize = 13f
                    setTextColor(pageMutedColor())
                    setPadding(dp(76), dp(14), dp(16), dp(14))
                })
            }
            matches.forEach { word ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(16), dp(2), dp(8), dp(2))
                }
                row.addView(fluentPageIcon(0x1008D0)) // book_24_regular
                row.addView(TextView(this).apply {
                    text = word
                    textSize = 16f
                    setTextColor(pageInkColor())
                    setPadding(dp(20), dp(12), dp(8), dp(12))
                    setOnClickListener { editWord(word) }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(TextView(this).apply {
                    text = String(Character.toChars(0x101FA3)) // edit_24_regular
                    iconTypeface("Fluent")?.let { typeface = it }
                    setTextColor(pageMutedColor())
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    contentDescription = "Editar $word"
                    setOnClickListener { editWord(word) }
                })
                row.addView(TextView(this).apply {
                    text = String(Character.toChars(0x101999)) // delete_24_regular
                    iconTypeface("Fluent")?.let { typeface = it }
                    setTextColor(pageMutedColor())
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    contentDescription = "Excluir $word"
                    setOnClickListener {
                        personalWords.remove(word)
                        persist()
                        render(search.text.toString())
                    }
                })
                list.addView(row)
            }
        }

        page.addView(search)
        page.addView(workshopButton("＋ Adicionar palavra", "Cadastrar uma palavra aceita pelas sugestões") {
            editWord()
        })
        page.addView(workshopButton("Importar lista", "Cole palavras separadas por vírgula, ponto e vírgula ou linha") {
            val input = EditText(this).apply {
                hint = "ação, teclado; dicionário"
                minLines = 3
                maxLines = 8
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                setPadding(dp(10), dp(8), dp(10), dp(8))
            }
            android.app.AlertDialog.Builder(this)
                .setTitle("Importar palavras")
                .setView(input)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Importar") { _, _ ->
                    val imported = WorkshopDictionaryPolicy.parseImport(input.text.toString())
                    val before = personalWords.size
                    personalWords.addAll(imported)
                    persist()
                    val added = personalWords.size - before
                    Toast.makeText(this, "$added palavra(s) importada(s).", Toast.LENGTH_SHORT).show()
                    render(search.text.toString())
                }.show()
        })
        page.addView(workshopButton("Copiar lista", "Copiar todas as palavras para a área de transferência") {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(
                android.content.ClipData.newPlainText("Dicionário pessoal", personalWords.sorted().joinToString("\n"))
            )
            Toast.makeText(this, "Lista copiada.", Toast.LENGTH_SHORT).show()
        })
        page.addView(summary)
        page.addView(list)
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                render(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        render("")
    }

    private fun openWorkshopGestures() {
        val page = workshopPage("Gestos e interação")
        page.addView(gboardNote("Ajuste a resposta dos gestos sem alterar a disposição das teclas. As mudanças são salvas automaticamente."))
        page.addView(TextView(this).apply {
            val shortcutMap = ('a'..'z').joinToString("  ·  ") { letter ->
                "$letter → ${UnexpectedGestureEngine.alternativesFor(letter.toString()).joinToString(" ")}"
            }
            text = "Atalhos por gesto direcional ou pressão longa na tecla (mova o dedo para o lado do caractere desejado):\n$shortcutMap\n" +
                "Pontuação: pressione . , ? ! ou 0 para alternativas. Deslize contínuo sobre as letras digita por deslize; deslize no espaço move o cursor."
            textSize = 13f
            setTextColor(pageMutedColor())
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(76), dp(4), dp(16), dp(12))
        })
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)

        fun slider(
            title: String,
            key: String,
            min: Int,
            max: Int,
            step: Int,
            unit: String,
            normalize: (Int) -> Int
        ) {
            val prefKey = "workshop_gesture_${key}_v1"
            val current = workshopGestureValue(key)
            val label = TextView(this).apply {
                text = "$title · $current $unit"
                textSize = 15f
                setTextColor(pageInkColor())
                setPadding(dp(76), dp(14), dp(16), dp(2))
            }
            val seek = SeekBar(this).apply {
                this.max = ((max - min) / step).coerceAtLeast(1)
                progress = ((current - min) / step).coerceIn(0, this.max)
                val accentList = android.content.res.ColorStateList.valueOf(ribbonAccentColor())
                progressTintList = accentList
                thumbTintList = accentList
                setPadding(dp(76), 0, dp(16), 0)
            }
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = normalize(min + progress * step)
                    label.text = "$title · $value $unit"
                    if (fromUser) prefs.edit().putInt(prefKey, value).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
            page.addView(label)
            page.addView(seek)
        }

        slider(
            "Duração da pressão longa", "long_press_ms", 250, 1000, 10, "ms",
            { WorkshopGesturePolicy.longPressMillis(it) }
        )
        slider(
            "Distância para digitação por deslize", "swipe_distance_dp", 30, 150, 5, "dp",
            { WorkshopGesturePolicy.swipeDistanceDp(it) }
        )
        slider(
            "Sensibilidade do cursor ao deslizar no espaço", "cursor_step_dp", 6, 30, 1, "dp",
            { WorkshopGesturePolicy.cursorStepDp(it) }
        )

        // Estilo do popup ao segurar (barra atual ou roda circular).
        page.addView(gboardSectionHeader("Mostrar atalhos ao segurar"))
        val popupStyleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(76), dp(6), dp(16), dp(8))
        }
        listOf("barra" to "Barra", "roda" to "Roda 12/24/36", "grade" to "Grade tela inteira").forEach { (value, label) ->
            val selected = gesturePopupStyle == value
            popupStyleRow.addView(stylePageButton(makeBarBtn(
                (if (selected) "✓ " else "") + label,
                "#00000000",
                pageInkColor()
            ) {
                if (gesturePopupStyle != value) {
                    gesturePopupStyle = value
                    prefs.edit().putString("workshop_gesture_popup_style_v1", value).apply()
                    Toast.makeText(
                        this@SuperKeyboardService,
                        when (value) {
                            "roda" -> "Estilo: Roda circular 12/24/36"
                            "grade" -> "Estilo: Grade em tela inteira"
                            else -> "Estilo: Barra horizontal"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                    openWorkshopGestures()
                }
            }, selected = selected).apply {
                gravity = Gravity.CENTER
                textSize = 14f
                minHeight = dp(48)
                layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
            })
        }
        page.addView(popupStyleRow)

        // ----- Atalhos das teclas: texto livre nas 8 direções de cada letra.
        page.addView(gboardSectionHeader("Atalhos das teclas"))
        page.addView(TextView(this).apply {
            text = "Escolha uma tecla (letra, dígito ou símbolo) e toque em Editar atalhos para escrever o texto de cada direção (vazio mantém o símbolo padrão, mostrado como dica no campo). " +
                "Vale para o gesto na direção, para a pressão longa e para o desenho na tecla."
            textSize = 13f
            setTextColor(pageMutedColor())
            setPadding(dp(76), dp(2), dp(16), dp(8))
        })
        var selectedShortcutKey = "a"
        val directionLabels = listOf(
            "↑ Cima", "↗ Sup. direito", "→ Direita", "↘ Inf. direito",
            "↓ Baixo", "↙ Inf. esquerdo", "← Esquerda", "↖ Sup. esquerdo"
        )
        fun defaultDirectionHint(letter: String, direction: Int): String =
            UnexpectedGestureEngine.alternativesFor(letter).getOrNull(direction).orEmpty()
        fun refreshKeyboardAfterCornerChange() {
            if (::keysContainer.isInitialized) renderKeyboardKeys()
        }
        // ----- Tipo 1: lista do long-press (popup por cima), editável por letra.
        val longPressListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(76), 0, dp(16), dp(4))
        }
        val longPressModeLabel = TextView(this).apply {
            textSize = 13f
            setTextColor(pageMutedColor())
            setPadding(dp(76), 0, dp(16), dp(4))
        }
        fun currentLongPressList(): MutableList<String> =
            longPressShortcutOverrides[selectedShortcutKey]?.toMutableList()
                ?: UnexpectedGestureEngine.longPressAlternativesFor(
                    selectedShortcutKey, gestureShortcutOverrides, emptyMap()
                ).toMutableList()
        var refreshLongPressEditorList: () -> Unit = {}
        fun saveLongPressList(work: List<String>) {
            val previous = longPressShortcutOverrides[selectedShortcutKey]?.toList()
            if (work.isEmpty()) {
                longPressShortcutOverrides.remove(selectedShortcutKey)
            } else {
                longPressShortcutOverrides[selectedShortcutKey] = work.toMutableList()
            }
            if (persistLongPressShortcuts()) {
                refreshLongPressEditorList()
            } else {
                if (previous == null) longPressShortcutOverrides.remove(selectedShortcutKey)
                else longPressShortcutOverrides[selectedShortcutKey] = previous.toMutableList()
                refreshLongPressEditorList()
                Toast.makeText(this@SuperKeyboardService, "Não foi possível salvar a lista", Toast.LENGTH_SHORT).show()
            }
        }
        refreshLongPressEditorList = {
            longPressListContainer.removeAllViews()
            val isCustom = longPressShortcutOverrides.containsKey(selectedShortcutKey)
            longPressModeLabel.text = if (isCustom) {
                "Sua lista (salva) para segurar '${selectedShortcutKey.uppercase()}':"
            } else {
                "Lista padrão do mapa para segurar '${selectedShortcutKey.uppercase()}' (remover ou adicionar salva a sua própria lista):"
            }
            val items = currentLongPressList()
            if (items.isEmpty()) {
                longPressListContainer.addView(TextView(this@SuperKeyboardService).apply {
                    text = "Nenhum item."
                    textSize = 13f
                    setTextColor(pageMutedColor())
                })
            }
            items.forEachIndexed { index, item ->
                val row = LinearLayout(this@SuperKeyboardService).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4), dp(2), dp(4), dp(2))
                }
                row.addView(TextView(this@SuperKeyboardService).apply {
                    text = item
                    textSize = 16f
                    setTextColor(pageInkColor())
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                row.addView(makeBarBtn("Remover", "#00000000") {
                    saveLongPressList(currentLongPressList().apply { removeAt(index) })
                }.apply {
                    styleDestructiveGhost(this)
                    layoutParams = LinearLayout.LayoutParams(dp(72), dp(40))
                })
                longPressListContainer.addView(row)
            }
        }
        /**
         * Edição de texto em AlertDialog (janela separada): dentro do painel do
         * próprio IME o painel ocupa a janela inteira e as fileiras somem — no
         * diálogo, o teclado sobe normalmente ao tocar nos campos.
         */
        val letterButtons = mutableListOf<Pair<String, Button>>()
        fun refreshLetterButtons() {
            letterButtons.forEach { (letter, button) ->
                val selected = letter == selectedShortcutKey
                button.background = GradientDrawable().apply {
                    setColor(if (selected) pageAccentSoftColor() else Color.TRANSPARENT)
                    cornerRadius = dp(VisualRadius.CHIP).toFloat()
                }
                button.setTextColor(if (selected) pageAccentColor() else pageInkColor())
            }
        }
        val editShortcutsButton = workshopButton("Editar atalhos de 'A'", "8 direções e novo item ao segurar") {
            openShortcutEditorActivity(selectedShortcutKey)
        }
        fun refreshEditButtonLabel() {
            (editShortcutsButton.findViewWithTag<TextView>("gboard_row_title"))?.text =
                "Editar atalhos de '${selectedShortcutKey.uppercase()}'"
        }
        val letterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), 0, dp(8), dp(8))
        }
        // Seletor: letras A-Z, dígitos e símbolos únicos dos catálogos (sem
        // lista fixa): camadas de símbolos 1/3/4 + pontuação/dígitos da camada 0.
        val selectorKeys = linkedSetOf<String>()
        ('a'..'z').forEach { selectorKeys.add(it.toString()) }
        ('0'..'9').forEach { selectorKeys.add(it.toString()) }
        for (symbolLayer in listOf(1, 3, 4)) {
            KeyboardSymbolLayoutCatalog.rows(symbolLayer, false, false)?.forEach { row ->
                row.filter { it.length == 1 && it !in KeyboardKeyCatalog.accessKeys }
                    .forEach { selectorKeys.add(it) }
            }
        }
        KeyboardLayoutRowsCatalog.defaults(
            layer = 0,
            keyboardLayout = keyboardLayout,
            keyboardLanguage = keyboardLanguage,
            showAccentKey = showAccentKey,
            showLanguageKey = showLanguageKey,
            numberRowEnabled = numberRowEnabled,
            shiftState = 0
        ).flatten()
            .filter { it.length == 1 && it !in KeyboardKeyCatalog.accessKeys }
            .forEach { selectorKeys.add(it) }
        selectorKeys.forEach { key ->
            val chip = makeBarBtn(key.uppercase(), "#00000000", pageInkColor()) {
                selectedShortcutKey = key
                refreshLetterButtons()
                refreshEditButtonLabel()
                refreshLongPressEditorList()
            }.apply {
                textSize = 15f
                typeface = VisualType.semibold()
                minHeight = dp(48)
                minWidth = dp(42)
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(48)).apply { setMargins(dp(2), 0, dp(2), 0) }
            }
            letterButtons.add(key to chip)
            letterRow.addView(chip)
        }
        page.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(letterRow)
        })
        page.addView(editShortcutsButton)
        refreshLetterButtons()
        refreshEditButtonLabel()
        refreshLongPressEditorList()
        page.addView(workshopButton("Restaurar atalhos desta tecla", "Voltar as 8 direções ao padrão") {
            val previous = gestureShortcutOverrides[selectedShortcutKey]?.toList()
            gestureShortcutOverrides.remove(selectedShortcutKey)
            if (persistGestureShortcuts()) {
                refreshEditButtonLabel()
                refreshKeyboardAfterCornerChange()
                Toast.makeText(
                    this@SuperKeyboardService,
                    "Atalhos de '${selectedShortcutKey.uppercase()}' restaurados",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                if (previous != null) gestureShortcutOverrides[selectedShortcutKey] = previous.toMutableList()
                refreshEditButtonLabel()
                Toast.makeText(this@SuperKeyboardService, "Não foi possível salvar os atalhos", Toast.LENGTH_SHORT).show()
            }
        })
        page.addView(workshopButton("Restaurar todos os atalhos", "Apagar todos os atalhos customizados") {
            android.app.AlertDialog.Builder(this@SuperKeyboardService)
                .setTitle("Restaurar todos os atalhos?")
                .setMessage("Todos os textos customizados das direções serão apagados e os símbolos padrão voltarão.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Restaurar") { _, _ ->
                    val backup = gestureShortcutOverrides.mapValues { it.value.toMutableList() }
                    gestureShortcutOverrides.clear()
                    if (persistGestureShortcuts()) {
                        refreshEditButtonLabel()
                        refreshKeyboardAfterCornerChange()
                        Toast.makeText(this@SuperKeyboardService, "Todos os atalhos restaurados", Toast.LENGTH_SHORT).show()
                    } else {
                        gestureShortcutOverrides.clear()
                        gestureShortcutOverrides.putAll(backup)
                        refreshEditButtonLabel()
                        Toast.makeText(this@SuperKeyboardService, "Não foi possível salvar os atalhos", Toast.LENGTH_SHORT).show()
                    }
                }
                .show()
        })
        page.addView(gboardSectionHeader("Ao segurar a tecla"))
        page.addView(TextView(this).apply {
            text = "Esta é a lista que abre por cima da tecla ao pressionar e segurar. Edite os itens da sua lista; esvaziar por completo volta ao padrão do mapa."
            textSize = 13f
            setTextColor(pageMutedColor())
            setPadding(dp(76), dp(2), dp(16), dp(8))
        })
        page.addView(longPressModeLabel)
        page.addView(longPressListContainer)
        page.addView(TextView(this).apply {
            text = "Para adicionar um item, toque em Editar atalhos da tecla acima e use o campo “Novo item ao segurar”."
            textSize = 13f
            setTextColor(pageMutedColor())
            setPadding(dp(76), dp(2), dp(16), dp(8))
        })
        page.addView(workshopButton("Restaurar acentos desta tecla", "Voltar a lista padrão do mapa") {
            val previous = longPressShortcutOverrides[selectedShortcutKey]?.toList()
            longPressShortcutOverrides.remove(selectedShortcutKey)
            if (persistLongPressShortcuts()) {
                refreshLongPressEditorList()
                Toast.makeText(
                    this@SuperKeyboardService,
                    "Lista de '${selectedShortcutKey.uppercase()}' restaurada",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                if (previous != null) longPressShortcutOverrides[selectedShortcutKey] = previous.toMutableList()
                refreshLongPressEditorList()
                Toast.makeText(this@SuperKeyboardService, "Não foi possível salvar a lista", Toast.LENGTH_SHORT).show()
            }
        })
        page.addView(workshopButton("Restaurar gestos padrão", "Voltar aos valores originais") {
            prefs.edit()
                .remove("workshop_gesture_long_press_ms_v1")
                .remove("workshop_gesture_swipe_distance_dp_v1")
                .remove("workshop_gesture_cursor_step_dp_v1")
                .apply()
            openWorkshopGestures()
        })
    }

    private fun workshopSizeValue(component: String, axis: String): Int {
        val stored = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
            .getInt("workshop_size_${component}_${axis}_v1", WorkshopDimensionPolicy.DEFAULT_PERCENT)
        return WorkshopDimensionPolicy.normalize(stored)
    }

    private fun applyWorkshopSize(component: String, axis: String, value: Int) {
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
            .putInt("workshop_size_${component}_${axis}_v1", WorkshopDimensionPolicy.normalize(value)).apply()
        when (component) {
            "toolbar" -> {
                if (::toolsScroll.isInitialized) {
                    val lp = toolsScroll.layoutParams
                    lp.height = dp((50 * workshopSizeValue("toolbar", "v") / 100f).toInt().coerceAtLeast(30))
                    toolsScroll.layoutParams = lp
                    if (::toolsRow.isInitialized) renderToolsRow()
                }
            }
            "keyboard" -> if (::keysContainer.isInitialized) renderKeyboardKeys()
            "access" -> if (::candidateScroll.isInitialized) {
                val lp = candidateScroll.layoutParams
                lp.height = dp((42 * workshopSizeValue("access", "v") / 100f).toInt().coerceAtLeast(24))
                candidateScroll.layoutParams = lp
                if (::candidateRow.isInitialized) {
                    candidateRow.scaleX = workshopSizeValue("access", "h") / 100f
                    candidateRow.pivotX = 0f
                }
                candidateScroll.requestLayout()
            }
            "tabs" -> if (::ribbonCategorySelector.isInitialized) {
                val selectorParams = ribbonCategorySelector.layoutParams
                selectorParams.width = dp((112 * workshopSizeValue("tabs", "h") / 100f).toInt().coerceAtLeast(72))
                selectorParams.height = dp((38 * workshopSizeValue("tabs", "v") / 100f).toInt().coerceAtLeast(28))
                ribbonCategorySelector.layoutParams = selectorParams
                if (::ribbonCategoryScroll.isInitialized) {
                    val railParams = ribbonCategoryScroll.layoutParams
                    railParams.width = dp((176 * workshopSizeValue("tabs", "h") / 100f).toInt().coerceAtLeast(120))
                    ribbonCategoryScroll.layoutParams = railParams
                    ribbonCategoryScroll.requestLayout()
                }
                ribbonCategorySelector.requestLayout()
            }
        }
    }

    private fun openWorkshopSizes() {
        val page = workshopPage("Tamanhos")
        val ink = pageInkColor()
        val surface = pageCardColor()
        val tile = pageCardColor()
        page.addView(gboardNote("Prévia nativa baseada na barra, nas teclas e nos atalhos atuais. Toque em uma área para ajustar."))

        val previewContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = GradientDrawable().apply {
                setColor(surface); cornerRadius = dp(9).toFloat()
                setStroke(dp(1), pageLineColor())
            }
        }
        val previewFrame = FrameLayout(this)
        previewFrame.addView(previewContent, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        var marksEnabled = false
        var horizontalMark = 50
        var verticalMark = 50
        val marksLayer = object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.RED; strokeWidth = dp(2).toFloat()
                style = Paint.Style.STROKE; pathEffect = android.graphics.DashPathEffect(floatArrayOf(dp(6).toFloat(), dp(4).toFloat()), 0f)
            }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                if (!marksEnabled) return
                val x = width * horizontalMark / 100f
                val y = height * verticalMark / 100f
                canvas.drawLine(x, 0f, x, height.toFloat(), paint)
                canvas.drawLine(0f, y, width.toFloat(), y, paint)
            }
        }
        previewFrame.addView(marksLayer, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        page.addView(previewFrame)

        val components = WorkshopCatalog.sizeComponents
        var selected = "toolbar"
        val selectedLabel = TextView(this).apply {
            textSize = 15f; setTextColor(ink)
            setPadding(dp(76), dp(14), dp(16), dp(6))
        }
        page.addView(selectedLabel)
        val widthLabel = TextView(this).apply { setTextColor(ink); textSize = 14f; setPadding(dp(76), dp(6), dp(16), 0) }
        val widthSeek = SeekBar(this).apply { max = 130 }
        val heightLabel = TextView(this).apply { setTextColor(ink); textSize = 14f; setPadding(dp(76), dp(6), dp(16), 0) }
        val heightSeek = SeekBar(this).apply { max = 130 }
        page.addView(widthLabel); page.addView(widthSeek)
        page.addView(heightLabel); page.addView(heightSeek)

        var refreshPreview: (() -> Unit)? = null
        var refreshControls: (() -> Unit)? = null
        fun chip(parent: LinearLayout, label: String, component: String, weight: Float = 1f) {
            val selectedColor = if (selected == component) pageAccentSoftColor() else tile
            val button = TextView(this).apply {
                text = label; gravity = Gravity.CENTER; textSize = 10f; setTextColor(ink)
                setPadding(dp(3), dp(5), dp(3), dp(5))
                background = GradientDrawable().apply {
                    setColor(selectedColor); cornerRadius = dp(4).toFloat()
                    setStroke(dp(1), if (selected == component) pageAccentColor() else pageLineColor())
                }
                isClickable = true
                setOnClickListener { selected = component; refreshControls?.invoke(); refreshPreview?.invoke() }
                layoutParams = LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(1), dp(2), dp(1), dp(2))
                }
            }
            parent.addView(button)
        }
        fun currentKeyboardRows(): List<List<String>> =
            loadCustomKeyRows(defaultKeyRowsForLayer(keyLayer), keyLayer)
        fun renderPreview() {
            previewContent.removeAllViews()
            val header = TextView(this).apply {
                text = "Prévia real · camada ${keyLayer}"; textSize = 11f
                setTextColor(ink); setTypeface(null, Typeface.BOLD)
            }
            previewContent.addView(header)
            val categorySelectorPreview = TextView(this).apply {
                text = ribbonCategoryLabel(activeRibbonCategory) + " ▾"
                gravity = Gravity.CENTER_VERTICAL
                textSize = 11f
                setTextColor(ink)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply {
                    setColor(pageSurfaceColor())
                    setStroke(dp(1), pageLineColor())
                    cornerRadius = dp(6).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    dp((112 * workshopSizeValue("tabs", "h") / 100f).toInt().coerceAtLeast(72)),
                    dp((38 * workshopSizeValue("tabs", "v") / 100f).toInt().coerceAtLeast(28))
                ).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) }
                setOnClickListener {
                    selected = "tabs"
                    refreshControls?.invoke()
                    refreshPreview?.invoke()
                }
            }
            previewContent.addView(categorySelectorPreview)
            // Clona visualmente os botões nativos já renderizados na barra real.
            val toolbarScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val toolbarLine = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            if (::toolsRow.isInitialized && toolsRow.childCount > 0) {
                for (index in 0 until toolsRow.childCount) {
                    val source = toolsRow.getChildAt(index)
                    val sourceText = source as? TextView ?: continue
                    val copy = TextView(this).apply {
                        text = sourceText.text
                        textSize = sourceText.textSize / resources.displayMetrics.scaledDensity
                        setTextColor(sourceText.currentTextColor)
                        typeface = sourceText.typeface
                        gravity = sourceText.gravity
                        isAllCaps = false
                        includeFontPadding = sourceText.includeFontPadding
                        maxLines = sourceText.maxLines
                        compoundDrawablePadding = sourceText.compoundDrawablePadding
                        val originalDrawables = sourceText.compoundDrawables
                        setCompoundDrawables(
                            originalDrawables[0]?.constantState?.newDrawable()?.mutate(),
                            originalDrawables[1]?.constantState?.newDrawable()?.mutate(),
                            originalDrawables[2]?.constantState?.newDrawable()?.mutate(),
                            originalDrawables[3]?.constantState?.newDrawable()?.mutate()
                        )
                        background = sourceText.background?.constantState?.newDrawable()?.mutate()
                        setPadding(sourceText.paddingLeft, sourceText.paddingTop, sourceText.paddingRight, sourceText.paddingBottom)
                        contentDescription = sourceText.contentDescription
                        layoutParams = LinearLayout.LayoutParams(
                            (source.layoutParams as? LinearLayout.LayoutParams)?.width?.takeIf { it > 0 } ?: dp(46),
                            dp((42 * workshopSizeValue("toolbar","v") / 100f).toInt().coerceAtLeast(24))
                        ).apply { setMargins(dp(1), dp(1), dp(1), dp(1)) }
                        setOnClickListener { selected = "toolbar"; refreshControls?.invoke(); refreshPreview?.invoke() }
                    }
                    toolbarLine.addView(copy)
                }
            }
            toolbarScroll.addView(toolbarLine)
            previewContent.addView(toolbarScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp((50 * workshopSizeValue("toolbar","v") / 100f).toInt().coerceAtLeast(30))))

            // Clona os itens atualmente presentes na linha real de acesso/sugestões.
            val accessScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val accessLine = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            if (::candidateRow.isInitialized && candidateRow.childCount > 0) {
                for (index in 0 until candidateRow.childCount) {
                    val source = candidateRow.getChildAt(index)
                    val sourceText = source as? TextView ?: continue
                    val copy = TextView(this).apply {
                        text = sourceText.text; textSize = sourceText.textSize / resources.displayMetrics.scaledDensity
                        setTextColor(sourceText.currentTextColor); typeface = sourceText.typeface; gravity = sourceText.gravity
                        background = sourceText.background?.constantState?.newDrawable()?.mutate()
                        setPadding(sourceText.paddingLeft, sourceText.paddingTop, sourceText.paddingRight, sourceText.paddingBottom)
                        layoutParams = LinearLayout.LayoutParams(
                            (source.layoutParams as? LinearLayout.LayoutParams)?.width?.takeIf { it > 0 } ?: dp(48),
                            ViewGroup.LayoutParams.MATCH_PARENT
                        ).apply { setMargins(dp(1), 0, dp(1), 0) }
                        setOnClickListener { selected = "access"; refreshControls?.invoke(); refreshPreview?.invoke() }
                    }
                    accessLine.addView(copy)
                }
            } else {
                listOf("Sugestões", "Área de transferência", "Emojis", "Idioma").forEach { label ->
                    val item = TextView(this).apply {
                        text = label; gravity = Gravity.CENTER; textSize = 10f; setTextColor(ink)
                        layoutParams = LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.MATCH_PARENT)
                        setOnClickListener { selected = "access"; refreshControls?.invoke(); refreshPreview?.invoke() }
                    }
                    accessLine.addView(item)
                }
            }
            accessScroll.addView(accessLine)
            previewContent.addView(accessScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp((42 * workshopSizeValue("access","v") / 100f).toInt().coerceAtLeast(24))))

            // Copia todas as linhas e teclas reais do teclado já montado pelo IME.
            val keyboardPanel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(pageSurfaceColor())
            }
            if (::keysContainer.isInitialized && keysContainer.childCount > 0) {
                for (rowIndex in 0 until keysContainer.childCount) {
                    val sourceRow = keysContainer.getChildAt(rowIndex) as? LinearLayout ?: continue
                    val rowCopy = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = sourceRow.gravity
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, sourceRow.layoutParams.height)
                    }
                    for (keyIndex in 0 until sourceRow.childCount) {
                        val sourceKey = sourceRow.getChildAt(keyIndex)
                        val sourceButton = sourceKey as? Button ?: continue
                        val lp = sourceButton.layoutParams as? LinearLayout.LayoutParams
                        val copy = Button(this).apply {
                            text = sourceButton.text; textSize = sourceButton.textSize / resources.displayMetrics.scaledDensity
                            setTextColor(sourceButton.currentTextColor); typeface = sourceButton.typeface
                            gravity = sourceButton.gravity; isAllCaps = sourceButton.isAllCaps
                            background = sourceButton.background?.constantState?.newDrawable()?.mutate()
                            setPadding(sourceButton.paddingLeft, sourceButton.paddingTop, sourceButton.paddingRight, sourceButton.paddingBottom)
                            minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
                            isClickable = true
                            layoutParams = LinearLayout.LayoutParams(0, lp?.height ?: dp(keyHeight), lp?.weight ?: 1f).apply {
                                setMargins(lp?.leftMargin ?: 0, lp?.topMargin ?: 0, lp?.rightMargin ?: 0, lp?.bottomMargin ?: 0)
                            }
                            setOnClickListener { selected = "keyboard"; refreshControls?.invoke(); refreshPreview?.invoke() }
                        }
                        rowCopy.addView(copy)
                    }
                    keyboardPanel.addView(rowCopy)
                }
            } else {
                currentKeyboardRows().forEach { keys ->
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                    keys.forEach { key ->
                        val tv = TextView(this).apply {
                            text = key; gravity = Gravity.CENTER; textSize = 10f; setTextColor(ink)
                            background = GradientDrawable().apply { setColor(tile); cornerRadius = dp(4).toFloat(); setStroke(dp(1), Color.GRAY) }
                            layoutParams = LinearLayout.LayoutParams(0, dp(keyHeight), 1f).apply { setMargins(dp(1), dp(1), dp(1), dp(1)) }
                            setOnClickListener { selected = "keyboard"; refreshControls?.invoke(); refreshPreview?.invoke() }
                        }
                        row.addView(tv)
                    }
                    keyboardPanel.addView(row)
                }
            }
            previewContent.addView(keyboardPanel)
            marksLayer.invalidate()
        }
        fun updateControls() {
            val item = components.first { it.key == selected }
            selectedLabel.text = item.label
            widthLabel.text = "Largura: ${workshopSizeValue(selected,"h")}%"
            heightLabel.text = "Altura: ${workshopSizeValue(selected,"v")}%"
            widthSeek.progress = workshopSizeValue(selected,"h") - 50
            heightSeek.progress = workshopSizeValue(selected,"v") - 50
            widthSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = progress + 50; widthLabel.text = "Largura: ${value}%"
                    if (fromUser) runWorkshopAction("Ajustar largura") { applyWorkshopSize(selected, "h", value); renderPreview() }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
            heightSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = progress + 50; heightLabel.text = "Altura: ${value}%"
                    if (fromUser) runWorkshopAction("Ajustar altura") { applyWorkshopSize(selected, "v", value); renderPreview() }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        val marksButton = TextView(this).apply {
            text = "Marcações: desativadas"; textSize = 14f; gravity = Gravity.CENTER
            setTextColor(ink); setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = dp(12).toFloat() }
            setOnClickListener {
                marksEnabled = !marksEnabled
                text = if (marksEnabled) "Marcações: ativadas" else "Marcações: desativadas"
                marksLayer.invalidate()
            }
        }
        page.addView(marksButton)
        val markHorizontalLabel = TextView(this).apply { text = "Posição da linha vertical: 50%"; textSize = 13f; setTextColor(pageMutedColor()); setPadding(dp(76), dp(8), dp(16), 0) }
        val markHorizontalSeek = SeekBar(this).apply { max = 100; progress = horizontalMark }
        val markVerticalLabel = TextView(this).apply { text = "Posição da linha horizontal: 50%"; textSize = 13f; setTextColor(pageMutedColor()); setPadding(dp(76), dp(8), dp(16), 0) }
        val markVerticalSeek = SeekBar(this).apply { max = 100; progress = verticalMark }
        page.addView(markHorizontalLabel); page.addView(markHorizontalSeek)
        page.addView(markVerticalLabel); page.addView(markVerticalSeek)
        markHorizontalSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                horizontalMark = progress; markHorizontalLabel.text = "Posição da linha vertical: ${progress}%"; marksLayer.invalidate()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        markVerticalSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                verticalMark = progress; markVerticalLabel.text = "Posição da linha horizontal: ${progress}%"; marksLayer.invalidate()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        refreshPreview = { renderPreview() }
        refreshControls = { updateControls() }
        runWorkshopAction("Abrir prévia dos tamanhos") { renderPreview(); updateControls() }
        page.addView(workshopButton("Restaurar tamanhos padrão", "Voltar os quatro componentes para 100%") {
            components.forEach { item ->
                getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                    .remove("workshop_size_${item.key}_h_v1").remove("workshop_size_${item.key}_v_v1").apply()
                applyWorkshopSize(item.key, "h", 100); applyWorkshopSize(item.key, "v", 100)
            }
            selected = "toolbar"; renderPreview(); updateControls()
        })
        page.addView(workshopButton("Aplicar e atualizar", "Atualizar a barra e o teclado com os tamanhos escolhidos") {
            renderToolsRow(); renderKeyboardKeys()
            Toast.makeText(this, "Ajustes aplicados.", Toast.LENGTH_SHORT).show()
        })
    }

    private fun openWorkshopCommandSize(item: ToolbarActionItem) {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val sizes = extraToolbarObject("toolbar_item_dimensions_v1")
        val current = sizes.optJSONObject(item.key)
        var widthPercent = WorkshopToolbarItemSizePolicy.widthPercent(current?.optInt("width", 100) ?: 100)
        var heightPercent = WorkshopToolbarItemSizePolicy.heightPercent(current?.optInt("height", 100) ?: 100)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(4))
        }
        val widthLabel = TextView(this).apply { textSize = 13f; setTypeface(null, Typeface.BOLD) }
        val heightLabel = TextView(this).apply { textSize = 13f; setTypeface(null, Typeface.BOLD) }
        fun makeSlider(
            label: TextView,
            min: Int,
            max: Int,
            step: Int,
            initial: Int,
            update: (Int) -> Unit
        ): SeekBar {
            val slider = SeekBar(this).apply {
                this.max = (max - min) / step
                progress = ((initial - min) / step).coerceIn(0, this.max)
                setPadding(0, 0, 0, dp(8))
            }
            fun show(value: Int) { label.text = "$value%" }
            show(initial)
            slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = min + progress * step
                    show(value)
                    if (fromUser) update(value)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
            return slider
        }
        form.addView(TextView(this).apply {
            text = "Largura individual"; textSize = 12f; setPadding(0, 0, 0, dp(2))
        })
        form.addView(widthLabel)
        form.addView(makeSlider(widthLabel, 50, 200, 5, widthPercent) {
            widthPercent = WorkshopToolbarItemSizePolicy.widthPercent(it)
        })
        form.addView(TextView(this).apply {
            text = "Altura individual"; textSize = 12f; setPadding(0, dp(8), 0, dp(2))
        })
        form.addView(heightLabel)
        form.addView(makeSlider(heightLabel, 50, 180, 5, heightPercent) {
            heightPercent = WorkshopToolbarItemSizePolicy.heightPercent(it)
        })

        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("Tamanho: ${item.label}")
            .setView(form)
            .setNegativeButton("Cancelar", null)
            .setNeutralButton("Restaurar", null)
            .setPositiveButton("Salvar", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                rememberToolbarChange()
                sizes.put(item.key, org.json.JSONObject()
                    .put("width", widthPercent)
                    .put("height", heightPercent))
                prefs.edit().putString("toolbar_item_dimensions_v1", sizes.toString()).apply()
                dialog.dismiss()
                renderToolsRow()
                renderExtraToolbarRows()
            }
            dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                rememberToolbarChange()
                sizes.remove(item.key)
                prefs.edit().putString("toolbar_item_dimensions_v1", sizes.toString()).apply()
                dialog.dismiss()
                renderToolsRow()
                renderExtraToolbarRows()
            }
        }
        dialog.show()
    }

    private fun openWorkshopCatalog(query: String = "") {
        val page = workshopPage("Catálogo de comandos")
        val search = stylePageField(EditText(this).apply {
            hint = "Pesquisar comandos..."; setSingleLine(true); setText(query)
        })
        page.addView(search)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(results)
        fun render(filter: String) {
            results.removeAllViews()
            toolbarCatalogCategories().forEach { pair ->
                val matches = pair.second.filter { it.label.contains(filter, true) || pair.first.contains(filter, true) }
                if (matches.isEmpty() && filter.isNotBlank()) return@forEach
                results.addView(gboardSectionHeader(pair.first, pair.second.size.toString() + " comandos"))
                matches.forEach { item ->
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    val command = workshopButton(item.label, "Toque para executar · mantenha pressionado para organizar") { item.action() }
                    command.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    command.setOnLongClickListener {
                        val choices = arrayOf(
                            "Adicionar à barra horizontal",
                            "Mover para categoria",
                            "Renomear na barra",
                            "Remover da barra horizontal",
                            "Ajustar tamanho do botão"
                        )
                        android.app.AlertDialog.Builder(this@SuperKeyboardService).setTitle(item.label).setItems(choices) { _, which ->
                            when (which) {
                                0 -> {
                                    rememberToolbarChange()
                                    val rows = loadExtraToolbarRows()
                                    if (rows.isEmpty()) rows.add(mutableListOf())
                                    if (rows.flatten().none { it == item.key }) rows[0].add(item.key)
                                    saveExtraToolbarRows(rows)
                                }
                                1 -> {
                                    val cats = toolbarCatalogCategories().map { it.first }.toTypedArray()
                                    android.app.AlertDialog.Builder(this@SuperKeyboardService).setTitle("Mover comando")
                                        .setItems(cats) { _, index ->
                                            val map = extraToolbarObject("workshop_command_categories_v1")
                                            map.put(item.key, cats[index])
                                            getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                                                .putString("workshop_command_categories_v1", map.toString()).apply()
                                            openWorkshopCatalog()
                                        }.show()
                                }
                                2 -> openWorkshopRename(item)
                                3 -> {
                                    rememberToolbarChange()
                                    val rows = loadExtraToolbarRows()
                                    rows.forEach { it.remove(item.key) }
                                    saveExtraToolbarRows(rows.filter { it.isNotEmpty() })
                                }
                                4 -> openWorkshopCommandSize(item)
                            }
                        }.show()
                        true
                    }
                    row.addView(command)
                    row.addView(TextView(this).apply {
                        text = String(Character.toChars(0x101FA3)) // edit_24_regular
                        iconTypeface("Fluent")?.let { typeface = it }
                        setTextColor(pageMutedColor())
                        textSize = 20f; gravity = Gravity.CENTER; setPadding(dp(8), dp(8), dp(8), dp(8))
                        setOnClickListener { openWorkshopIconFor(item.label) }
                    }, LinearLayout.LayoutParams(dp(42), dp(48)))
                    results.addView(row)
                }
            }
            if (results.childCount == 0) results.addView(gboardNote("Nenhum comando encontrado."))
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        render(query)
        page.addView(workshopButton("＋ Criar categoria personalizada") { openWorkshopCreateCategory() })
        page.addView(workshopButton("Gerenciar categorias") { openWorkshopCategories() })
    }

    private fun openWorkshopCategories() {
        val page = workshopPage("Gerenciar categorias")
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val custom = prefs.getStringSet("workshop_custom_categories_v1", emptySet())?.toMutableSet() ?: mutableSetOf()
        toolbarCatalogCategories().forEach { pair ->
            page.addView(workshopButton(pair.first + " · " + pair.second.size,
                if (custom.contains(pair.first)) "Personalizada · toque para renomear ou excluir" else "Categoria original · comandos preservados") {
                if (custom.contains(pair.first)) {
                    val options = arrayOf("Renomear", "Excluir")
                    android.app.AlertDialog.Builder(this).setTitle(pair.first).setItems(options) { _, choice ->
                        if (choice == 0) {
                            val field = EditText(this).apply { setSingleLine(true); setText(pair.first); setSelection(text.length) }
                            android.app.AlertDialog.Builder(this).setTitle("Renomear categoria").setView(field)
                                .setNegativeButton("Cancelar", null).setPositiveButton("Salvar") { _, _ ->
                                    val name = field.text.toString().trim()
                                    if (name.isNotBlank() && name != pair.first) {
                                        val overrides = extraToolbarObject("workshop_command_categories_v1")
                                        pair.second.forEach { overrides.put(it.key, name) }
                                        custom.remove(pair.first); custom.add(name)
                                        prefs.edit().putString("workshop_command_categories_v1", overrides.toString())
                                            .putStringSet("workshop_custom_categories_v1", custom).apply()
                                        openWorkshopCategories()
                                    }
                                }.show()
                        } else {
                            android.app.AlertDialog.Builder(this).setTitle("Excluir categoria?")
                                .setMessage("Os comandos serão devolvidos às categorias originais.")
                                .setNegativeButton("Cancelar", null).setPositiveButton("Excluir") { _, _ ->
                                    val overrides = extraToolbarObject("workshop_command_categories_v1")
                                    pair.second.forEach { overrides.remove(it.key) }
                                    custom.remove(pair.first)
                                    prefs.edit().putString("workshop_command_categories_v1", overrides.toString())
                                        .putStringSet("workshop_custom_categories_v1", custom).apply()
                                    openWorkshopCategories()
                                }.show()
                        }
                    }.show()
                }
            })
        }
    }

    private fun openWorkshopCreateCategory() {
        val field = EditText(this).apply { hint = "Nome da categoria"; setSingleLine(true) }
        android.app.AlertDialog.Builder(this).setTitle("Nova categoria").setView(field)
            .setNegativeButton("Cancelar", null).setPositiveButton("Criar") { _, _ ->
                val name = field.text.toString().trim()
                if (name.isNotBlank()) {
                    val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                    val names = prefs.getStringSet("workshop_custom_categories_v1", emptySet())?.toMutableSet() ?: mutableSetOf()
                    names.add(name); prefs.edit().putStringSet("workshop_custom_categories_v1", names).apply()
                    openWorkshopCatalog()
                }
            }.show()
    }

    private fun openWorkshopRename(item: ToolbarActionItem) {
        val field = EditText(this).apply { setSingleLine(true); setText(item.label); setSelection(text.length) }
        android.app.AlertDialog.Builder(this).setTitle("Nome personalizado na barra").setView(field)
            .setNegativeButton("Cancelar", null).setPositiveButton("Salvar") { _, _ ->
                if (loadExtraToolbarRows().flatten().contains(item.key)) {
                    rememberToolbarChange()
                    val labels = extraToolbarObject("toolbar_extra_labels_v1")
                    labels.put(item.key, field.text.toString().trim().ifBlank { item.label })
                    getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                        .putString("toolbar_extra_labels_v1", labels.toString()).apply()
                    renderExtraToolbarRows()
                } else Toast.makeText(this, "Adicione primeiro o comando à barra.", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun openWorkshopMacros() {
        val page = workshopPage("Criador de ações e macros")
        page.addView(gboardNote("Monte uma sequência usando comandos já existentes. As etapas são executadas na ordem escolhida. Macros não criam funções novas nem executam código externo."))
        page.addView(workshopButton("＋ Criar nova macro") {
            val nameField = EditText(this).apply { hint = "Nome da macro"; setSingleLine(true) }
            android.app.AlertDialog.Builder(this).setTitle("Nome da nova macro").setView(nameField)
                .setNegativeButton("Cancelar", null).setPositiveButton("Continuar") { _, _ ->
                    val name = nameField.text.toString().trim()
                    if (name.isNotBlank()) {
                        val available = toolbarCatalogCategories().flatMap { it.second }.filter { it.kind != "macro" }
                        val labels = available.map { it.label }.toTypedArray()
                        val selected = BooleanArray(labels.size)
                        android.app.AlertDialog.Builder(this).setTitle("Escolha as etapas de " + name)
                            .setMultiChoiceItems(labels, selected) { _, index, checked -> selected[index] = checked }
                            .setNegativeButton("Cancelar", null).setPositiveButton("Salvar") { _, _ ->
                                val steps = org.json.JSONArray()
                                available.forEachIndexed { index, item -> if (selected[index]) steps.put(item.key) }
                                if (steps.length() > 0) {
                                    val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                                    val data = runCatching { org.json.JSONObject(prefs.getString("workshop_macros_v1", "{}").orEmpty()) }
                                        .getOrDefault(org.json.JSONObject())
                                    data.put(name, steps)
                                    prefs.edit().putString("workshop_macros_v1", data.toString()).apply()
                                    openWorkshopMacros()
                                } else Toast.makeText(this, "Selecione ao menos um comando.", Toast.LENGTH_SHORT).show()
                            }.show()
                    }
                }.show()
        })
        val data = runCatching {
            org.json.JSONObject(getSharedPreferences("teclado_config", Context.MODE_PRIVATE).getString("workshop_macros_v1", "{}").orEmpty())
        }.getOrDefault(org.json.JSONObject())
        val keys = data.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val count = data.optJSONArray(name)?.length() ?: 0
            page.addView(workshopButton(name, count.toString() + " etapas · toque para executar · pressione para editar/excluir") {
                runWorkshopMacro(name)
            }.apply {
                setOnLongClickListener {
                    val options = arrayOf("Editar sequência", "Excluir macro")
                    android.app.AlertDialog.Builder(this@SuperKeyboardService).setTitle(name).setItems(options) { _, which ->
                        if (which == 0) editWorkshopMacro(name) else {
                            val latest = runCatching { org.json.JSONObject(getSharedPreferences("teclado_config", Context.MODE_PRIVATE).getString("workshop_macros_v1", "{}").orEmpty()) }.getOrDefault(org.json.JSONObject())
                            latest.remove(name)
                            getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putString("workshop_macros_v1", latest.toString()).apply()
                            openWorkshopMacros()
                        }
                    }.show()
                    true
                }
            })
        }
    }

    private fun editWorkshopMacro(name: String) {
        val available = toolbarCatalogCategories().flatMap { it.second }.filter { it.kind != "macro" }
        val labels = available.map { it.label }.toTypedArray()
        val data = runCatching { org.json.JSONObject(getSharedPreferences("teclado_config", Context.MODE_PRIVATE).getString("workshop_macros_v1", "{}").orEmpty()) }.getOrDefault(org.json.JSONObject())
        val saved = data.optJSONArray(name) ?: org.json.JSONArray()
        val oldKeys = (0 until saved.length()).map { saved.optString(it) }.toSet()
        val checked = BooleanArray(available.size) { available[it].key in oldKeys }
        android.app.AlertDialog.Builder(this).setTitle("Editar macro: " + name)
            .setMultiChoiceItems(labels, checked) { _, index, value -> checked[index] = value }
            .setNegativeButton("Cancelar", null).setPositiveButton("Salvar") { _, _ ->
                val steps = org.json.JSONArray()
                available.forEachIndexed { index, item -> if (checked[index]) steps.put(item.key) }
                if (steps.length() > 0) data.put(name, steps)
                else data.remove(name)
                getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putString("workshop_macros_v1", data.toString()).apply()
                openWorkshopMacros()
            }.show()
    }

    private fun runWorkshopMacro(name: String) {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val data = runCatching {
            org.json.JSONObject(prefs.getString("workshop_macros_v1", "{}").orEmpty())
        }.getOrDefault(org.json.JSONObject())
        val savedSteps = data.optJSONArray(name)
        if (savedSteps == null || savedSteps.length() == 0) {
            Toast.makeText(this, "Esta macro não possui etapas.", Toast.LENGTH_LONG).show()
            return
        }

        val commandKeys = (0 until savedSteps.length()).map { savedSteps.optString(it) }
        val actions = toolbarCatalogCategories()
            .flatMap { it.second }
            .filter { it.kind != "macro" }
            .associate { item -> item.key to item.action }

        val report = WorkshopMacroEngine.execute(commandKeys, actions)
        val summary = "Executadas: ${report.executedCount} de ${report.steps.size}" +
            "\\nComandos ausentes: ${report.missingCount}" +
            "\\nFalhas: ${report.failedCount}"
        android.app.AlertDialog.Builder(this)
            .setTitle("Resultado da macro: $name")
            .setMessage(summary + "\\n\\n" + report.toUserMessage())
            .setPositiveButton("OK", null)
            .show()
    }

    private fun openWorkshopIcons() {
        val page = workshopPage("Biblioteca de ícones")
        page.addView(gboardNote("No catálogo, toque no lápis ao lado de um comando para escolher um símbolo interno leve. A cor acompanha o tema; nenhuma biblioteca vetorial externa é necessária."))
        page.addView(workshopButton("Abrir catálogo de comandos") { openWorkshopCatalog() })
        page.addView(workshopButton("Restaurar ícones automáticos") {
            getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().remove("workshop_icon_overrides_v1").apply()
            renderToolsRow(); openWorkshopIcons()
        })
    }

    private fun openWorkshopIconFor(label: String) {
        val choices = linkedMapOf(
            "Automático" to "", "Título" to "heading", "Todos" to "all", "Selecionar texto" to "select_text",
            "Histórico" to "history", "Negrito" to "bold", "Itálico" to "italic", "Sublinhado" to "underline",
            "Lista" to "list", "Checklist" to "check", "Alinhamento" to "center", "Fonte" to "font",
            "Tamanho" to "font_size", "Cor" to "palette", "Copiar" to "copy", "Recortar" to "cut",
            "Colar" to "paste", "Desfazer" to "undo", "Refazer" to "redo", "Imagem" to "image",
            "Vídeo" to "video", "Áudio" to "audio", "Anexo" to "attach", "Link" to "link",
            "Tabela" to "table", "Calendário" to "calendar", "Equação" to "equation",
            "Diagrama" to "diagram", "Nota" to "note", "Data e hora" to "datetime",
            "Kanban" to "kanban", "Linha do tempo" to "timeline"
        )
        val labels = choices.keys.toTypedArray()
        val current = extraToolbarObject("workshop_icon_overrides_v1").optString(commandDedupKey(label), "")
        val selected = choices.values.indexOf(current).coerceAtLeast(0)
        android.app.AlertDialog.Builder(this).setTitle("Ícone: " + label)
            .setSingleChoiceItems(labels, selected) { dialog, index ->
                val map = extraToolbarObject("workshop_icon_overrides_v1")
                val key = commandDedupKey(label)
                if (choices.values.elementAt(index).isBlank()) map.remove(key) else map.put(key, choices.values.elementAt(index))
                getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                    .putString("workshop_icon_overrides_v1", map.toString()).apply()
                dialog.dismiss(); renderToolsRow()
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun workshopConfigJson(includeProfileData: Boolean = true): org.json.JSONObject {
        val result = org.json.JSONObject()
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).all.forEach { entry ->
            val key = entry.key
            val value = entry.value
            if (key == "workshop_pre_restore_backup_v1" ||
                WorkshopConfigPolicy.isSensitiveKey(key) ||
                (!includeProfileData && WorkshopConfigPolicy.isProfileManagedKey(key))) return@forEach
            when (value) {
                is String -> result.put(key, value)
                is Boolean -> result.put(key, value)
                is Int -> result.put(key, value)
                is Long -> result.put(key, value)
                is Float -> result.put(key, value.toDouble())
                is Set<*> -> result.put(key, org.json.JSONArray(value.filterIsInstance<String>()))
            }
        }
        result.put("_format", "teclado-oficina-v1")
        result.put("_version", 1)
        result.put("_exported_at", System.currentTimeMillis())
        return result
    }

    private fun applyWorkshopConfigJson(
        raw: String,
        preserveProfileData: Boolean = false
    ): Boolean = runCatching {
        val data = org.json.JSONObject(raw)
        require(data.optString("_format") == "teclado-oficina-v1")
        val version = data.optInt("_version", 0)
        require(version in 0..1) { "Versão de backup não suportada" }

        val metadataKeys = setOf("_format", "_version", "_exported_at", "_checksum", "workshop_pre_restore_backup_v1")
        val keys = data.keys().asSequence().toList()
        val importedKeys = keys.filter { key ->
            if (key in metadataKeys || WorkshopConfigPolicy.isSensitiveKey(key)) return@filter false
            when (val value = data.get(key)) {
                is String, is Boolean, is Number -> true
                is org.json.JSONArray -> {
                    for (index in 0 until value.length()) {
                        require(value.get(index) is String) { "Coleção contém valor incompatível: $key" }
                    }
                    true
                }
                org.json.JSONObject.NULL -> false
                else -> error("Campo incompatível no backup: $key")
            }
        }.toSet()

        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val currentBackup = workshopConfigJson().toString()
        val editor = prefs.edit()
        WorkshopConfigPolicy.keysToRemove(
            existingKeys = prefs.all.keys,
            importedKeys = importedKeys,
            preserveProfileData = preserveProfileData
        ).forEach(editor::remove)

        keys.forEach { key ->
            if (key in metadataKeys || WorkshopConfigPolicy.isSensitiveKey(key)) return@forEach
            when (val value = data.get(key)) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Number -> editor.putFloat(key, value.toFloat())
                is org.json.JSONArray -> {
                    val values = mutableSetOf<String>()
                    for (index in 0 until value.length()) values.add(value.getString(index))
                    editor.putStringSet(key, values)
                }
                org.json.JSONObject.NULL -> Unit
            }
        }
        editor.putString("workshop_pre_restore_backup_v1", currentBackup)
        require(editor.commit()) { "Não foi possível persistir as configurações restauradas." }
        loadCustomKeySizesFromPrefs()
        true
    }.getOrDefault(false)

    private fun openWorkshopProfiles() {
        val page = workshopPage("Perfis")
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val names = prefs.getStringSet("workshop_profile_names_v1", emptySet())?.toMutableSet() ?: mutableSetOf()

        fun askProfileName(title: String, initial: String = "", onSave: (String) -> Unit) {
            val field = EditText(this).apply {
                hint = "Nome do perfil"
                setSingleLine(true)
                setText(initial)
                setSelection(text.length)
            }
            android.app.AlertDialog.Builder(this).setTitle(title).setView(field)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar") { _, _ ->
                    val name = field.text.toString().trim()
                    when {
                        name.isBlank() -> Toast.makeText(this, "Informe um nome válido.", Toast.LENGTH_SHORT).show()
                        name != initial && names.contains(name) -> Toast.makeText(this, "Já existe um perfil com esse nome.", Toast.LENGTH_LONG).show()
                        else -> onSave(name)
                    }
                }.show()
        }

        page.addView(workshopButton("＋ Salvar configuração atual", "Criar um novo perfil com as preferências atuais") {
            askProfileName("Salvar perfil") { name ->
                if (names.contains(name)) {
                    Toast.makeText(this, "Já existe um perfil com esse nome.", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putString("workshop_profile_" + name, workshopConfigJson(includeProfileData = false).toString()).apply()
                    names.add(name)
                    prefs.edit().putStringSet("workshop_profile_names_v1", names).apply()
                    openWorkshopProfiles()
                }
            }
        })

        names.sorted().forEach { name ->
            val button = workshopButton(name, "Toque para aplicar · mantenha pressionado para gerenciar") {
                val raw = prefs.getString("workshop_profile_" + name, null)
                if (raw == null) {
                    Toast.makeText(this, "O conteúdo deste perfil não foi encontrado.", Toast.LENGTH_LONG).show()
                } else {
                    android.app.AlertDialog.Builder(this).setTitle("Aplicar perfil: $name")
                        .setMessage("As configurações atuais serão substituídas pelas configurações salvas neste perfil. Deseja continuar?")
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Aplicar") { _, _ ->
                            if (applyWorkshopConfigJson(raw, preserveProfileData = true)) {
                                reloadWorkshopPreferences()
                                renderKeyboardKeys()
                                renderToolsRow()
                                updateSuggestions()
                                openWorkshopProfiles()
                                Toast.makeText(this, "Perfil aplicado", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(this, "Perfil inválido ou incompatível.", Toast.LENGTH_LONG).show()
                            }
                        }.show()
                }
            }
            button.setOnLongClickListener {
                val options = arrayOf("Renomear", "Duplicar", "Excluir")
                android.app.AlertDialog.Builder(this).setTitle("Gerenciar perfil: $name")
                    .setItems(options) { _, choice ->
                        when (choice) {
                            0 -> askProfileName("Renomear perfil", name) { newName ->
                                if (newName != name) {
                                    val raw = prefs.getString("workshop_profile_" + name, null)
                                    if (raw != null) {
                                        prefs.edit()
                                            .putString("workshop_profile_" + newName, raw)
                                            .remove("workshop_profile_" + name)
                                            .apply()
                                        names.remove(name)
                                        names.add(newName)
                                        prefs.edit().putStringSet("workshop_profile_names_v1", names).apply()
                                        openWorkshopProfiles()
                                    }
                                }
                            }
                            1 -> askProfileName("Duplicar perfil") { newName ->
                                val raw = prefs.getString("workshop_profile_" + name, null)
                                if (raw != null) {
                                    prefs.edit().putString("workshop_profile_" + newName, raw).apply()
                                    names.add(newName)
                                    prefs.edit().putStringSet("workshop_profile_names_v1", names).apply()
                                    openWorkshopProfiles()
                                }
                            }
                            2 -> android.app.AlertDialog.Builder(this).setTitle("Excluir perfil $name?")
                                .setMessage("Essa ação remove somente o perfil salvo. As configurações atuais não serão alteradas.")
                                .setNegativeButton("Cancelar", null)
                                .setPositiveButton("Excluir") { _, _ ->
                                    names.remove(name)
                                    prefs.edit().remove("workshop_profile_" + name)
                                        .putStringSet("workshop_profile_names_v1", names).apply()
                                    openWorkshopProfiles()
                                }.show()
                        }
                    }.show()
                true
            }
            page.addView(button)
        }
    }

    private fun openWorkshopBackup() {
        val page = workshopPage("Backup e restauração")
        page.addView(gboardNote("Exporte um arquivo JSON para guardar suas personalizações. A importação valida a versão e a integridade, exclui dados sensíveis e cria um backup automático antes de restaurar."))
        page.addView(workshopButton("Exportar backup para arquivo", "Salvar um arquivo JSON no dispositivo") {
            startActivity(Intent(this, WorkshopBackupActivity::class.java)
                .putExtra(WorkshopBackupActivity.EXTRA_MODE, "export")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        page.addView(workshopButton("Importar backup de arquivo", "Selecionar e validar um arquivo JSON") {
            startActivity(Intent(this, WorkshopBackupActivity::class.java)
                .putExtra(WorkshopBackupActivity.EXTRA_MODE, "import")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        page.addView(workshopButton("Copiar backup para área de transferência", "Compatibilidade com o formato anterior") {
            val clip = android.content.ClipData.newPlainText("Backup Teclado", workshopConfigJson().toString())
            (getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(clip)
            Toast.makeText(this, "Backup copiado para a área de transferência", Toast.LENGTH_LONG).show()
        })
        page.addView(workshopButton("Importar backup da área de transferência", "Restaurar um backup antigo") {
            val manager = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val raw = manager.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            if (raw.isBlank()) Toast.makeText(this, "Área de transferência vazia", Toast.LENGTH_SHORT).show()
            else android.app.AlertDialog.Builder(this).setTitle("Restaurar backup?")
                .setMessage("As preferências presentes no backup serão aplicadas. Um backup das configurações atuais será salvo antes da restauração.")
                .setNegativeButton("Cancelar", null).setPositiveButton("Restaurar") { _, _ ->
                    if (applyWorkshopConfigJson(raw)) {
                        reloadWorkshopPreferences()
                        renderKeyboardKeys()
                        renderToolsRow()
                        openWorkshop()
                        Toast.makeText(this, "Backup restaurado", Toast.LENGTH_SHORT).show()
                    } else Toast.makeText(this, "Backup inválido ou incompatível", Toast.LENGTH_LONG).show()
                }.show()
        })
    }

    private fun openWorkshopDiagnostics() {
        val page = workshopPage("Central de diagnóstico")
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val categories = toolbarCatalogCategories()
        val commands = categories.flatMap { (category, items) ->
            items.map { item ->
                WorkshopDiagnosticCommand(
                    key = item.key,
                    label = item.label,
                    category = category,
                    hasAction = WorkshopActionPolicy.isActionable(item.action)
                )
            }
        }
        val macroObject = runCatching {
            org.json.JSONObject(prefs.getString("workshop_macros_v1", "{}").orEmpty())
        }.getOrDefault(org.json.JSONObject())
        val macros = linkedMapOf<String, List<String>>()
        val macroNames = macroObject.keys()
        while (macroNames.hasNext()) {
            val name = macroNames.next()
            val steps = macroObject.optJSONArray(name) ?: org.json.JSONArray()
            macros[name] = (0 until steps.length()).map { steps.optString(it) }
        }

        val sizeValues = linkedMapOf<String, Int>()
        WorkshopCatalog.sizeComponents.forEach { component ->
            listOf("h", "v").forEach { axis ->
                sizeValues["${component.key}.$axis"] =
                    prefs.getInt("workshop_size_${component.key}_${axis}_v1", 100)
            }
        }
        val invalidLayouts = (0..4).filter { layer ->
            val raw = prefs.getString(layoutProfileKey(layer), "").orEmpty()
            raw.isNotBlank() && runCatching {
                val rows = jsonToRows(org.json.JSONArray(raw))
                !WorkshopLayoutEditor.acceptsSavedLayout(rows)
            }.getOrDefault(true)
        }
        val paletteValues = customKeyColors.values + customPaletteComponents.values +
            listOf(customKeyboardBackground, customKeyboardTextColor).filter { it.isNotBlank() }
        val invalidPalette = paletteValues.count { value ->
            runCatching { Color.parseColor(value) }.isFailure
        }

        val findings = WorkshopDiagnosticsEngine.inspect(
            WorkshopDiagnosticInput(
                commands = commands,
                categories = categories.map { (name, items) ->
                    WorkshopDiagnosticCategory(name, items.map { it.key })
                },
                shortcutKeys = loadExtraToolbarRows().flatten(),
                macros = macros,
                theme = keyboardTheme,
                validThemes = setOf("CinzaEscuro", "Claro", "Escuro", "Google", "Azul", "Roxo"),
                sizeValues = sizeValues,
                invalidLayoutLayers = invalidLayouts,
                invalidPaletteEntries = invalidPalette
            )
        )

        findings.forEach { finding ->
            val statusLabel = when (finding.status) {
                WorkshopDiagnosticStatus.FUNCTIONING -> "Funcionando"
                WorkshopDiagnosticStatus.ATTENTION -> "Atenção"
                WorkshopDiagnosticStatus.ERROR -> "Erro"
                WorkshopDiagnosticStatus.FIXABLE -> "Corrigível"
            }
            val action: (() -> Unit)? = when (finding.code) {
                "orphan_shortcuts" -> {
                    val known = commands.map { it.key }.toSet()
                    val orphaned = loadExtraToolbarRows().flatten().distinct().filterNot { it in known }
                    val repair: () -> Unit = {
                        android.app.AlertDialog.Builder(this).setTitle("Corrigir atalhos órfãos?")
                            .setMessage("Somente os atalhos sem comando correspondente serão removidos.")
                            .setNegativeButton("Cancelar", null)
                            .setPositiveButton("Corrigir") { _, _ ->
                                val rows = loadExtraToolbarRows()
                                rows.forEach { it.removeAll(orphaned.toSet()) }
                                saveExtraToolbarRows(rows.filter { it.isNotEmpty() })
                                openWorkshopDiagnostics()
                            }.show()
                    }
                    repair
                }
                "missing_macro_steps" -> ({ openWorkshopMacros() })
                "empty_categories" -> ({ openWorkshopCategories() })
                "invalid_dimensions" -> ({
                    android.app.AlertDialog.Builder(this).setTitle("Restaurar dimensões seguras?")
                        .setMessage("Os controles de largura e altura fora do intervalo serão redefinidos para 100%.")
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Restaurar") { _, _ ->
                            sizeValues.filterValues { it !in 50..180 }.keys.forEach { key ->
                                val parts = key.split(".")
                                if (parts.size == 2) applyWorkshopSize(parts[0], parts[1], 100)
                            }
                            openWorkshopDiagnostics()
                        }.show()
                })
                "invalid_layouts" -> ({ openKeyLayoutEditor() })
                "invalid_palette" -> ({ openUniversalColorPalette() })
                "invalid_theme" -> ({
                    android.app.AlertDialog.Builder(this).setTitle("Restaurar tema?")
                        .setMessage("O tema será alterado para Claro, mantendo as demais personalizações.")
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Restaurar") { _, _ ->
                            keyboardTheme = "Claro"
                            saveKeyboardSetting("theme", keyboardTheme)
                            renderKeyboardKeys()
                            openWorkshopDiagnostics()
                        }.show()
                })
                "duplicate_keys", "duplicate_labels", "missing_actions" -> ({ openWorkshopCatalog() })
                else -> null
            }
            page.addView(
                workshopButton(
                    "${finding.title} · $statusLabel",
                    finding.description,
                    iconCode = when (finding.status) {
                        WorkshopDiagnosticStatus.FUNCTIONING -> 0x101120 // checkmark_24_regular
                        WorkshopDiagnosticStatus.ATTENTION -> 0x1052AC // warning_24_regular
                        WorkshopDiagnosticStatus.ERROR -> 0x101B23 // dismiss_24_regular
                        WorkshopDiagnosticStatus.FIXABLE -> 0x105489 // wrench_24_regular
                    },
                    chevron = action != null,
                    action = action
                )
            )
        }
    }

    // ==================== EDITOR DE DISPOSIÇÃO DAS TECLAS ====================
    // ==================== EDITOR DE DISPOSIÇÃO DAS TECLAS ====================

    private fun layoutProfileKey(layer: Int): String =
        "custom_key_layout_${keyboardLayout}_${keyboardLanguage}_${layer}"

    private fun normalizeLayoutKey(key: String): String = KeyboardLayoutRowsCodec.normalizeKey(key)

    private fun defaultKeyRowsForLayer(layer: Int): List<List<String>> =
        KeyboardLayoutRowsCatalog.defaults(
            layer = layer,
            keyboardLayout = keyboardLayout,
            keyboardLanguage = keyboardLanguage,
            showAccentKey = showAccentKey,
            showLanguageKey = showLanguageKey,
            numberRowEnabled = numberRowEnabled,
            shiftState = shiftState
        )

    private fun loadCustomKeySizesFromPrefs() {
        customKeyWidths.clear()
        customKeyHeights.clear()
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        prefs.getStringSet("custom_key_widths", emptySet())?.forEach { entry ->
            val split = entry.lastIndexOf('|')
            if (split > 0) entry.substring(split + 1).toIntOrNull()?.let {
                customKeyWidths[normalizeLayoutKey(entry.substring(0, split))] = it.coerceIn(50, 200)
            }
        }
        prefs.getStringSet("custom_key_heights", emptySet())?.forEach { entry ->
            val split = entry.lastIndexOf('|')
            if (split > 0) entry.substring(split + 1).toIntOrNull()?.let {
                customKeyHeights[normalizeLayoutKey(entry.substring(0, split))] = it.coerceIn(24, 72)
            }
        }
    }

    private fun persistCustomKeySizes() {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        prefs.edit()
            .putStringSet("custom_key_widths", customKeyWidths.map { "${it.key}|${it.value}" }.toSet())
            .putStringSet("custom_key_heights", customKeyHeights.map { "${it.key}|${it.value}" }.toSet())
            .apply()
    }

    private fun rowsToJson(rows: List<List<String>>): org.json.JSONArray = KeyboardLayoutRowsCodec.toJson(rows)

    private fun jsonToRows(json: org.json.JSONArray): MutableList<MutableList<String>> = KeyboardLayoutRowsCodec.fromJson(json)

    private fun loadCustomKeyRows(
        defaultRows: List<List<String>>,
        layer: Int = keyLayer
    ): List<List<String>> {
        val raw = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
            .getString(layoutProfileKey(layer), "") ?: ""
        if (raw.isBlank()) return defaultRows
        return runCatching {
            val parsed = jsonToRows(org.json.JSONArray(raw))
            // Layouts salvos pelo Editor podem ter cardinalidade diferente do
            // padrão (inserir/duplicar/remover/tecla customizada). A contagem
            // exata antiga (ver WorkshopLayoutEditor.preservesKeys) segue apenas
            // como compatibilidade de legado — layouts válidos com contagem
            // exata continuam carregando — e não é mais requisito de aceitação.
            // Somente dado corrompido/ilegível volta ao padrão.
            WorkshopLayoutEditor.resolveSavedLayout(defaultRows, parsed).map { row ->
                row.map { key ->
                    if (layer == 0 && key.length == 1 && key[0].isLetter() && shiftState > 0)
                        key.uppercase(Locale.ROOT) else key
                }
            }
        }.getOrDefault(defaultRows)
    }

    private fun captureRenderedKeyRows(): MutableList<MutableList<String>> {
        val result = mutableListOf<MutableList<String>>()
        for (i in 0 until keysContainer.childCount) {
            val rowView = keysContainer.getChildAt(i) as? LinearLayout ?: continue
            val row = mutableListOf<String>()
            for (j in 0 until rowView.childCount) {
                val button = rowView.getChildAt(j) as? Button ?: continue
                val label = button.text?.toString().orEmpty()
                if (label.isNotBlank()) {
                    row.add(normalizeLayoutKey(if (label == "Espaço") "ESPAÇO" else label))
                }
            }
            if (row.isNotEmpty()) result.add(row)
        }
        return result
    }

    private fun saveCustomKeyRows(layer: Int, rows: List<List<String>>) {
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
            .putString(layoutProfileKey(layer), rowsToJson(rows).toString())
            .apply()
    }

    private fun openKeyLayoutEditor() {
        val resumePendingSession = layoutEditorActive &&
            WorkshopLayoutEditor.shouldResumeSession(layoutEditorHasPendingChanges)
        layoutEditorActive = true
        if (!resumePendingSession) {
            layoutEditorHistory.clear()
            layoutEditorHasPendingChanges = false
            layoutEditorOriginalLayer = keyLayer
            layoutEditorLayer = keyLayer.coerceIn(0, 4)
            pendingKeyLayouts.clear()
            layoutEditorCustomKeyActions.clear()
            val savedCustomActions = extraToolbarObject("workshop_custom_key_actions_v1")
            val savedActionKeys = savedCustomActions.keys()
            while (savedActionKeys.hasNext()) {
                val customKey = savedActionKeys.next()
                val entry = savedCustomActions.optJSONObject(customKey) ?: continue
                val type = entry.optString("type")
                val value = entry.optString("value")
                if (type in WorkshopCustomKeyPolicy.supportedTypes) {
                    layoutEditorCustomKeyActions[customKey] = WorkshopCustomKeyAction(type, value)
                }
            }
            layoutEditorWidths.clear()
            layoutEditorWidths.putAll(customKeyWidths)
            layoutEditorHeights.clear()
            layoutEditorHeights.putAll(customKeyHeights)
            layoutEditorRows = loadCustomKeyRows(
                defaultKeyRowsForLayer(layoutEditorLayer),
                layoutEditorLayer
            ).map { it.toMutableList() }.toMutableList()
        }
        selectedLayoutPosition = null
        renderKeyLayoutEditor()
    }

    private fun renderKeyLayoutEditor() {
        dropdownGrid.removeAllViews()
        dropdownTitle.text = "Personalizar disposição"
        dropdownTitle.textSize = 20f
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(24))
        }
        val intro = TextView(this).apply {
            text = (if (layoutEditorHasPendingChanges) "⚠ Alterações pendentes. " else "") + "Mantenha uma tecla pressionada para arrastar. Toque em duas teclas para trocar suas posições. Tudo aqui é uma prévia: nada muda no teclado até confirmar Aplicar."
            setTextColor(pageMutedColor())
            textSize = 13f
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(76), dp(8), dp(16), dp(12))
        }
        page.addView(intro)

        val modes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0 to "Letras", 1 to "Números e símbolos", 2 to "Acentos", 3 to "Símbolos extras", 4 to "Numérico dedicado").forEach { (layer, label) ->
            val b = stylePageButton(makeBarBtn(label, "#00000000", pageInkColor()) { }, selected = layoutEditorLayer == layer)
            b.layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { setMargins(dp(2), 0, dp(2), dp(6)) }
            b.setOnClickListener {
                pendingKeyLayouts[layoutEditorLayer] = layoutEditorRows.map { it.toMutableList() }.toMutableList()
                layoutEditorLayer = layer
                layoutEditorRows = pendingKeyLayouts[layer]?.map { it.toMutableList() }?.toMutableList()
                    ?: loadCustomKeyRows(defaultKeyRowsForLayer(layer), layer)
                        .map { it.toMutableList() }.toMutableList()
                selectedLayoutPosition = null
                renderKeyLayoutEditor()
            }
            modes.addView(b)
        }
        page.addView(modes)

        val previewTitle = TextView(this).apply {
            text = "Prévia do teclado — ${listOf("Letras", "Números e símbolos", "Acentos", "Símbolos extras", "Numérico dedicado")[layoutEditorLayer]}"
            setTextColor(pageMutedColor())
            textSize = 13f
            typeface = VisualType.semibold()
            setPadding(dp(76), dp(10), dp(16), dp(4))
        }
        page.addView(previewTitle)

        layoutEditorRows.forEachIndexed { rowIndex, rowKeys ->
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(2), dp(3), dp(2), dp(3))
                background = GradientDrawable().apply {
                    setColor(pageCardColor())
                    cornerRadius = dp(8).toFloat()
                }
                setOnDragListener { _, event ->
                    when (event.action) {
                        android.view.DragEvent.ACTION_DRAG_STARTED -> true
                        android.view.DragEvent.ACTION_DROP -> {
                            val source = event.localState as? Pair<*, *>
                            val fromRow = source?.first as? Int
                            val fromIndex = source?.second as? Int
                            if (fromRow != null && fromIndex != null) moveLayoutKey(fromRow, fromIndex, rowIndex, rowKeys.size)
                            true
                        }
                        else -> true
                    }
                }
            }
            rowKeys.forEachIndexed { keyIndex, key ->
                val selected = selectedLayoutPosition == (rowIndex to keyIndex)
                val isCustom = layoutEditorCustomKeyActions.containsKey(key)
                val defaultLayerHeight = keyHeight
                val chipLabel = when {
                    key == "ESPAÇO" -> "Espaço"
                    selected -> "$key  [${WorkshopKeySizePolicy.resolve(layoutEditorLayer, key, layoutEditorWidths, 100)}%w × ${WorkshopKeySizePolicy.resolve(layoutEditorLayer, key, layoutEditorHeights, defaultLayerHeight)}%h]"
                    else -> key
                }
                val chipLabelColor = if (isCustom) "#DC2626" else if (selected) if (pageLightTheme()) "#1A73E8" else "#8AB4F8" else if (pageLightTheme()) "#202124" else "#FFFFFF"
                val chip = makeBarBtn(
                    chipLabel,
                    if (selected) if (pageLightTheme()) "#E8F0FE" else "#263449" else if (pageLightTheme()) "#FFFFFF" else "#202127",
                    Color.parseColor(chipLabelColor)
                ) { }
                val width = WorkshopKeySizePolicy.resolve(layoutEditorLayer, key, layoutEditorWidths, 100)
                    .coerceIn(50, 200) / 100f * KeyboardKeyCatalog.weightFor(key, layoutEditorLayer)
                val height = WorkshopKeySizePolicy.resolve(layoutEditorLayer, key, layoutEditorHeights, defaultLayerHeight)
                chip.layoutParams = LinearLayout.LayoutParams(0, dp(height), width).apply {
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                }
                chip.setOnClickListener {
                    runWorkshopAction("Selecionar tecla") {
                    val first = selectedLayoutPosition
                    if (first == null) {
                        selectedLayoutPosition = rowIndex to keyIndex
                    } else if (first == (rowIndex to keyIndex)) {
                        selectedLayoutPosition = null
                    } else {
                        swapLayoutKeys(first.first, first.second, rowIndex, keyIndex)
                        selectedLayoutPosition = null
                    }
                    renderKeyLayoutEditor()
                    }
                }
                chip.setOnLongClickListener {
                    val clip = android.content.ClipData.newPlainText("keyboard-key", key)
                    runWorkshopAction("Mover tecla") { chip.startDragAndDrop(clip, View.DragShadowBuilder(chip), rowIndex to keyIndex, 0) }
                    true
                }
                chip.setOnDragListener { _, event ->
                    when (event.action) {
                        android.view.DragEvent.ACTION_DRAG_STARTED -> true
                        android.view.DragEvent.ACTION_DROP -> {
                            val source = event.localState as? Pair<*, *>
                            val fromRow = source?.first as? Int
                            val fromIndex = source?.second as? Int
                            if (fromRow != null && fromIndex != null) moveLayoutKey(fromRow, fromIndex, rowIndex, keyIndex)
                            true
                        }
                        else -> true
                    }
                }
                rowView.addView(chip)
            }
            page.addView(rowView)
        }

        val selectedKey = selectedLayoutPosition?.let { pos ->
            layoutEditorRows.getOrNull(pos.first)?.getOrNull(pos.second)
        }
        val selectedLabel = TextView(this).apply {
            text = selectedKey?.let { "Selecionada: ${if (it == "ESPAÇO") "Espaço" else it}" }
                ?: "Selecione uma tecla para ajustar tamanho ou mover de fileira."
            setTextColor(pageMutedColor())
            textSize = 13f
            setPadding(dp(76), dp(10), dp(16), dp(4))
        }
        page.addView(selectedLabel)

        fun control(label: String, action: () -> Unit) {
            page.addView(workshopButton(label) { runWorkshopAction(label, action) })
        }
        control("Desfazer última alteração") { undoLayoutEditorChange() }
        control("Refazer alteração") { redoLayoutEditorChange() }
        control("Mover selecionada para outra fileira") { moveSelectedKeyToRow() }
        control("Inserir tecla nesta fileira") { showInsertKeyDialog() }
        control("Duplicar tecla selecionada") { duplicateSelectedKey() }
        control("Remover tecla selecionada") { removeSelectedKey() }
        control("Ajustar largura da tecla selecionada") { adjustSelectedKeySize(width = true) }
        control("Ajustar altura da tecla selecionada") { adjustSelectedKeySize(width = false) }
        control("Salvar como layout personalizado") { saveNamedKeyLayout() }
        control("Meus layouts salvos") { showSavedKeyLayouts() }
        control("Adicionar tecla personalizada") { showAddCustomKeyDialog() }
        control("Editar ação da tecla personalizada") { editSelectedCustomKeyAction() }
        control("Remover tecla personalizada") { removeSelectedCustomKey() }
        control("Restaurar disposição original do Gboard") { restoreOriginalKeyLayout() }
        control("Aplicar alterações") { applyKeyLayoutChanges() }
        control("Voltar às configurações") {
            confirmDiscardLayoutEditorChanges {
                discardLayoutEditorSession()
                showKeyboardSettings()
            }
        }
        dropdownGrid.addView(page, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun editSelectedCustomKeyAction() {
        val selected = selectedLayoutPosition ?: run {
            Toast.makeText(this, "Selecione uma tecla personalizada primeiro.", Toast.LENGTH_SHORT).show()
            return
        }
        val key = layoutEditorRows.getOrNull(selected.first)?.getOrNull(selected.second) ?: return
        val current = layoutEditorCustomKeyActions[key] ?: run {
            Toast.makeText(this, "A tecla selecionada não é personalizada.", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = listOf(
            "Inserir texto", "Espaço", "Apagar", "Enter", "Shift",
            "Mudar camada", "Cursor à esquerda", "Cursor à direita", "Executar macro"
        )
        val actionTypes = listOf(
            "insert_text", "space", "backspace", "enter", "shift",
            "layer", "cursor_left", "cursor_right", "macro"
        )
        val actionSpinner = Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(
                this@SuperKeyboardService,
                android.R.layout.simple_spinner_dropdown_item,
                labels
            )
            setSelection(actionTypes.indexOf(current.type).coerceAtLeast(0))
        }
        val valueInput = EditText(this).apply {
            hint = "Texto, camada (0 a 4) ou nome da macro"
            setSingleLine(true)
            setText(current.value)
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(4))
            addView(TextView(this@SuperKeyboardService).apply {
                text = "Tecla: $key"; textSize = 14f; setTypeface(null, Typeface.BOLD)
            })
            addView(actionSpinner)
            addView(valueInput)
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Editar ação da tecla")
            .setView(form)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Salvar", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val action = WorkshopCustomKeyAction(
                            actionTypes[actionSpinner.selectedItemPosition.coerceIn(actionTypes.indices)],
                            valueInput.text.toString().trim()
                        )
                        val otherKeys = layoutEditorRows.flatten().filterNot { it == key }.toSet() +
                            layoutEditorCustomKeyActions.keys.filterNot { it == key }
                        val error = WorkshopCustomKeyPolicy.validationError(key, action, otherKeys)
                        if (error != null) {
                            Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        layoutEditorHistory.record(captureLayoutEditorSnapshot())
                        layoutEditorCustomKeyActions[key] = action
                        layoutEditorHasPendingChanges = true
                        dialog.dismiss()
                        renderKeyLayoutEditor()
                    }
                }
                dialog.show()
            }
    }

    private fun removeSelectedCustomKey() {
        val selected = selectedLayoutPosition ?: run {
            Toast.makeText(this, "Selecione uma tecla personalizada primeiro.", Toast.LENGTH_SHORT).show()
            return
        }
        val row = layoutEditorRows.getOrNull(selected.first) ?: return
        val key = row.getOrNull(selected.second) ?: return
        if (key !in layoutEditorCustomKeyActions) {
            Toast.makeText(this, "Somente teclas criadas no Modo Oficina podem ser removidas.", Toast.LENGTH_SHORT).show()
            return
        }
        layoutEditorHistory.record(captureLayoutEditorSnapshot())
        row.removeAt(selected.second)
        val usedInOtherLayer = (0..4).filterNot { it == layoutEditorLayer }.any { layer ->
            val rows = pendingKeyLayouts[layer] ?: loadCustomKeyRows(defaultKeyRowsForLayer(layer), layer)
            rows.flatten().contains(key)
        }
        if (!usedInOtherLayer) layoutEditorCustomKeyActions.remove(key)
        if (row.isEmpty() && layoutEditorRows.size > 1) layoutEditorRows.removeAt(selected.first)
        pendingKeyLayouts[layoutEditorLayer] = layoutEditorRows.map { it.toMutableList() }.toMutableList()
        layoutEditorHasPendingChanges = true
        selectedLayoutPosition = null
        renderKeyLayoutEditor()
    }

    private fun showInsertKeyDialog() {
        if (layoutEditorRows.isEmpty()) layoutEditorRows.add(mutableListOf())
        val labelInput = EditText(this).apply {
            hint = "Rótulo da tecla (máx. 12 caracteres)"
            filters = arrayOf(android.text.InputFilter.LengthFilter(12))
            setSingleLine(true)
        }
        val rowSpinner = Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(
                this@SuperKeyboardService,
                android.R.layout.simple_spinner_dropdown_item,
                layoutEditorRows.indices.map { "Fileira ${it + 1}" }
            )
            setSelection((selectedLayoutPosition?.first ?: layoutEditorRows.lastIndex)
                .coerceIn(layoutEditorRows.indices))
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(4))
            addView(labelInput)
            addView(TextView(this@SuperKeyboardService).apply {
                text = "Adicionar na fileira"; textSize = 12f; setPadding(0, dp(8), 0, 0)
            })
            addView(rowSpinner)
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Inserir tecla")
            .setMessage("A tecla será adicionada à prévia e só ficará ativa depois de Aplicar alterações.")
            .setView(form)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Inserir", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val label = WorkshopCustomKeyPolicy.normalizeLabel(labelInput.text.toString())
                        if (label.isBlank()) {
                            Toast.makeText(this, "Informe um rótulo para a tecla.", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        if (label.length > 12) {
                            Toast.makeText(this, "O rótulo pode ter no máximo 12 caracteres.", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        val allKeys = layoutEditorRows.flatten().toSet() + layoutEditorCustomKeyActions.keys
                        if (allKeys.any { it.equals(label, ignoreCase = true) }) {
                            Toast.makeText(this, "Já existe uma tecla com esse rótulo.", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        val targetRow = rowSpinner.selectedItemPosition.coerceIn(layoutEditorRows.indices)
                        layoutEditorHistory.record(captureLayoutEditorSnapshot())
                        layoutEditorRows[targetRow].add(label)
                        selectedLayoutPosition = targetRow to (layoutEditorRows[targetRow].lastIndex)
                        layoutEditorHasPendingChanges = true
                        dialog.dismiss()
                        renderKeyLayoutEditor()
                    }
                }
                dialog.show()
            }
    }

    private fun duplicateSelectedKey() {
        val selected = selectedLayoutPosition ?: run {
            Toast.makeText(this, "Selecione uma tecla primeiro.", Toast.LENGTH_SHORT).show()
            return
        }
        val key = layoutEditorRows.getOrNull(selected.first)?.getOrNull(selected.second) ?: return
        val allKeys = layoutEditorRows.flatten().toSet() + layoutEditorCustomKeyActions.keys
        if (allKeys.any { it.equals(key, ignoreCase = true) && it != key }) {
            Toast.makeText(this, "Já existe uma tecla com esse rótulo.", Toast.LENGTH_SHORT).show()
            return
        }
        layoutEditorHistory.record(captureLayoutEditorSnapshot())
        val moved = WorkshopLayoutEditor.duplicate(layoutEditorRows, selected.first, selected.second)
        if (moved == null) {
            Toast.makeText(this, "Não foi possível duplicar a tecla.", Toast.LENGTH_SHORT).show()
            return
        }
        layoutEditorRows = moved.map { it.toMutableList() }.toMutableList()
        selectedLayoutPosition = selected.first to (selected.second + 1)
        layoutEditorHasPendingChanges = true
        renderKeyLayoutEditor()
    }

    private fun removeSelectedKey() {
        val selected = selectedLayoutPosition ?: run {
            Toast.makeText(this, "Selecione uma tecla primeiro.", Toast.LENGTH_SHORT).show()
            return
        }
        val row = layoutEditorRows.getOrNull(selected.first) ?: return
        val key = row.getOrNull(selected.second) ?: return
        if (row.size <= 1) {
            Toast.makeText(this, "Não é possível remover a última tecla de uma fileira.", Toast.LENGTH_SHORT).show()
            return
        }
        layoutEditorHistory.record(captureLayoutEditorSnapshot())
        val removed = WorkshopLayoutEditor.remove(layoutEditorRows, selected.first, selected.second)
        if (removed == null) {
            Toast.makeText(this, "Não foi possível remover a tecla.", Toast.LENGTH_SHORT).show()
            return
        }
        layoutEditorRows = removed.map { it.toMutableList() }.toMutableList()
        layoutEditorCustomKeyActions.remove(key)
        selectedLayoutPosition = null
        layoutEditorHasPendingChanges = true
        renderKeyLayoutEditor()
    }

    private fun showAddCustomKeyDialog() {
        if (layoutEditorRows.isEmpty()) layoutEditorRows.add(mutableListOf())
        val labels = listOf(
            "Inserir texto", "Espaço", "Apagar", "Enter", "Shift",
            "Mudar camada", "Cursor à esquerda", "Cursor à direita", "Executar macro"
        )
        val actionTypes = listOf(
            "insert_text", "space", "backspace", "enter", "shift",
            "layer", "cursor_left", "cursor_right", "macro"
        )
        val labelInput = EditText(this).apply {
            hint = "Rótulo da tecla (máx. 12 caracteres)"
            filters = arrayOf(android.text.InputFilter.LengthFilter(12))
            setSingleLine(true)
        }
        val actionSpinner = Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(
                this@SuperKeyboardService,
                android.R.layout.simple_spinner_dropdown_item,
                labels
            )
        }
        val valueInput = EditText(this).apply {
            hint = "Texto, camada (0 a 4) ou nome da macro"
            setSingleLine(true)
        }
        val rowSpinner = Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(
                this@SuperKeyboardService,
                android.R.layout.simple_spinner_dropdown_item,
                layoutEditorRows.indices.map { "Fileira ${it + 1}" }
            )
            setSelection((selectedLayoutPosition?.first ?: layoutEditorRows.lastIndex)
                .coerceIn(layoutEditorRows.indices))
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(4))
            addView(labelInput)
            addView(TextView(this@SuperKeyboardService).apply {
                text = "Ação da tecla"; textSize = 12f; setPadding(0, dp(8), 0, 0)
            })
            addView(actionSpinner)
            addView(valueInput)
            addView(TextView(this@SuperKeyboardService).apply {
                text = "Adicionar na fileira"; textSize = 12f; setPadding(0, dp(8), 0, 0)
            })
            addView(rowSpinner)
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Criar tecla personalizada")
            .setMessage("A tecla será adicionada à prévia e só ficará ativa depois de Aplicar alterações.")
            .setView(form)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Adicionar", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val label = WorkshopCustomKeyPolicy.normalizeLabel(labelInput.text.toString())
                        val action = WorkshopCustomKeyAction(
                            actionTypes[actionSpinner.selectedItemPosition.coerceIn(actionTypes.indices)],
                            valueInput.text.toString().trim()
                        )
                        val error = WorkshopCustomKeyPolicy.validationError(
                            label,
                            action,
                            layoutEditorRows.flatten().toSet() + layoutEditorCustomKeyActions.keys
                        )
                        if (error != null) {
                            Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        val targetRow = rowSpinner.selectedItemPosition.coerceIn(layoutEditorRows.indices)
                        layoutEditorHistory.record(captureLayoutEditorSnapshot())
                        layoutEditorRows[targetRow].add(label)
                        layoutEditorCustomKeyActions[label] = action
                        selectedLayoutPosition = targetRow to (layoutEditorRows[targetRow].lastIndex)
                        layoutEditorHasPendingChanges = true
                        dialog.dismiss()
                        renderKeyLayoutEditor()
                    }
                }
                dialog.show()
            }
    }

    private fun executeCustomKeyAction(key: String): Boolean {
        val entry = extraToolbarObject("workshop_custom_key_actions_v1").optJSONObject(key) ?: return false
        val value = entry.optString("value")
        when (entry.optString("type")) {
            "insert_text" -> {
                if (value.isBlank()) return false
                commitTypedText(value)
                updateSuggestions()
            }
            "space" -> commitSpaceWithCorrection()
            "backspace" -> {
                currentInputConnection?.deleteSurroundingText(1, 0)
                updateSuggestions()
            }
            "enter" -> handleEnterKey()
            "shift" -> {
                shiftState = (shiftState + 1) % 3
                renderKeyboardKeys()
            }
            "layer" -> {
                keyLayer = value.toIntOrNull()?.coerceIn(0, 4) ?: return false
                renderKeyboardKeys()
            }
            "cursor_left" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            "cursor_right" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
            "macro" -> {
                if (value.isBlank()) return false
                runWorkshopMacro(value)
            }
            "key_ctrl" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_CTRL_LEFT)
            "key_alt" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_ALT_LEFT)
            "key_tab" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_TAB)
            "key_esc" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_ESCAPE)
            "key_arrow_up" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_UP)
            "key_arrow_down" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN)
            "key_arrow_left" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            "key_arrow_right" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
            "key_home" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_HOME)
            "key_end" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_END)
            "key_delete" -> currentInputConnection?.deleteSurroundingText(0, 1)
            "key_insert" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_INSERT)
            "key_page_up" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_PAGE_UP)
            "key_page_down" -> sendDownUpKeyEvents(KeyEvent.KEYCODE_PAGE_DOWN)
            else -> return false
        }
        return true
    }

    private fun captureLayoutEditorSnapshot() = WorkshopLayoutSnapshot(
        layer = layoutEditorLayer,
        rows = layoutEditorRows.map { it.toList() },
        widths = layoutEditorWidths.toMap(),
        heights = layoutEditorHeights.toMap(),
        customActions = layoutEditorCustomKeyActions.toMap()
    )

    private fun restoreLayoutEditorSnapshot(snapshot: WorkshopLayoutSnapshot) {
        layoutEditorLayer = snapshot.layer.coerceIn(0, 4)
        layoutEditorRows = snapshot.rows.map { it.toMutableList() }.toMutableList()
        layoutEditorWidths.clear()
        layoutEditorWidths.putAll(snapshot.widths)
        layoutEditorHeights.clear()
        layoutEditorHeights.putAll(snapshot.heights)
        layoutEditorCustomKeyActions.clear()
        layoutEditorCustomKeyActions.putAll(snapshot.customActions)
        pendingKeyLayouts[layoutEditorLayer] = layoutEditorRows.map { it.toMutableList() }.toMutableList()
        layoutEditorHasPendingChanges = true
        selectedLayoutPosition = null
        renderKeyLayoutEditor()
    }

    private fun undoLayoutEditorChange() {
        val restored = layoutEditorHistory.undo(captureLayoutEditorSnapshot())
        if (restored == null) {
            Toast.makeText(this, "Não há alterações para desfazer.", Toast.LENGTH_SHORT).show()
            return
        }
        restoreLayoutEditorSnapshot(restored)
    }

    private fun redoLayoutEditorChange() {
        val restored = layoutEditorHistory.redo(captureLayoutEditorSnapshot())
        if (restored == null) {
            Toast.makeText(this, "Não há alterações para refazer.", Toast.LENGTH_SHORT).show()
            return
        }
        restoreLayoutEditorSnapshot(restored)
    }

    private fun moveLayoutKey(fromRow: Int, fromIndex: Int, toRow: Int, toIndex: Int) {
        val moved = WorkshopLayoutEditor.move(layoutEditorRows, fromRow, fromIndex, toRow, toIndex)
        if (moved == null) {
            Toast.makeText(this, "Posição de destino inválida.", Toast.LENGTH_SHORT).show()
            return
        }
        layoutEditorHistory.record(captureLayoutEditorSnapshot())
        layoutEditorRows = moved.map { it.toMutableList() }.toMutableList()
        layoutEditorHasPendingChanges = true
        selectedLayoutPosition = null
        renderKeyLayoutEditor()
    }

    private fun swapLayoutKeys(rowA: Int, indexA: Int, rowB: Int, indexB: Int) {
        val swapped = WorkshopLayoutEditor.swap(layoutEditorRows, rowA, indexA, rowB, indexB)
        if (swapped == null) {
            Toast.makeText(this, "Não foi possível trocar essas teclas.", Toast.LENGTH_SHORT).show()
            return
        }
        layoutEditorHistory.record(captureLayoutEditorSnapshot())
        layoutEditorRows = swapped.map { it.toMutableList() }.toMutableList()
        layoutEditorHasPendingChanges = true
    }

    private fun moveSelectedKeyToRow() {
        val selected = selectedLayoutPosition ?: run {
            Toast.makeText(this, "Selecione uma tecla primeiro.", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = layoutEditorRows.indices.map { "Fileira ${it + 1}" }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Mover tecla para")
            .setItems(labels) { _, which ->
                if (which == selected.first) {
                    Toast.makeText(this, "A tecla já está nessa fileira.", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                val destination = layoutEditorRows.getOrNull(which) ?: return@setItems
                moveLayoutKey(selected.first, selected.second, which, destination.size)
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun adjustSelectedKeySize(width: Boolean) {
        val selected = selectedLayoutPosition ?: run {
            Toast.makeText(this, "Selecione uma tecla primeiro.", Toast.LENGTH_SHORT).show()
            return
        }
        val key = layoutEditorRows.getOrNull(selected.first)?.getOrNull(selected.second) ?: return
        val sizeKey = WorkshopKeySizePolicy.key(layoutEditorLayer, key)
        val defaultHeight = keyHeight
        val current = WorkshopKeySizePolicy.resolve(
            layoutEditorLayer,
            key,
            if (width) layoutEditorWidths else layoutEditorHeights,
            if (width) 100 else defaultHeight
        )
        val options = if (width) listOf(50, 75, 90, 100, 110, 125, 150, 175, 200)
            else (listOf(28, 32, 36, 40, 42, 46, 50, 56, 60, 64, 72) + defaultHeight).distinct().sorted()
        val labels = options.map { if (width) "$it%" else "$it dp" }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle(if (width) "Largura de $key" else "Altura de $key")
            .setSingleChoiceItems(labels, options.indexOf(current)) { dialog, which ->
                layoutEditorHistory.record(captureLayoutEditorSnapshot())
                if (width) layoutEditorWidths[sizeKey] = options[which] else layoutEditorHeights[sizeKey] = options[which]
                layoutEditorHasPendingChanges = true
                dialog.dismiss()
                renderKeyLayoutEditor()
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun saveNamedKeyLayout() {
        val input = EditText(this).apply { hint = "Nome do layout"; setSingleLine(true) }
        android.app.AlertDialog.Builder(this).setTitle("Salvar layout personalizado")
            .setView(input)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Salvar") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isBlank()) {
                    Toast.makeText(this, "Informe um nome para o layout.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                pendingKeyLayouts[layoutEditorLayer] = layoutEditorRows.map { it.toMutableList() }.toMutableList()
                val completeLayouts = linkedMapOf<Int, MutableList<MutableList<String>>>()
                for (layer in 0..4) {
                    val rows = pendingKeyLayouts[layer]?.map { it.toMutableList() }?.toMutableList()
                        ?: loadCustomKeyRows(defaultKeyRowsForLayer(layer), layer)
                            .map { it.toMutableList() }.toMutableList()
                    completeLayouts[layer] = rows
                }

                val snapshot = org.json.JSONObject()
                completeLayouts.forEach { (layer, rows) -> snapshot.put(layer.toString(), rowsToJson(rows)) }
                val savedWidths = org.json.JSONObject()
                layoutEditorWidths.forEach { (key, value) -> savedWidths.put(key, value) }
                val savedHeights = org.json.JSONObject()
                layoutEditorHeights.forEach { (key, value) -> savedHeights.put(key, value) }
                snapshot.put("_widths", savedWidths)
                snapshot.put("_heights", savedHeights)
                val savedCustomActions = org.json.JSONObject()
                layoutEditorCustomKeyActions.forEach { (key, action) ->
                    savedCustomActions.put(key, org.json.JSONObject().put("type", action.type).put("value", action.value))
                }
                snapshot.put("_customActions", savedCustomActions)

                val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                val names = prefs.getStringSet("custom_layout_names", emptySet())?.toMutableSet() ?: mutableSetOf()
                val persist = {
                    names.add(name)
                    prefs.edit().putStringSet("custom_layout_names", names)
                        .putString("custom_named_layout_$name", snapshot.toString()).apply()
                    Toast.makeText(this, "Layout completo de cinco camadas salvo.", Toast.LENGTH_SHORT).show()
                }
                if (names.contains(name)) {
                    android.app.AlertDialog.Builder(this).setTitle("Substituir layout?")
                        .setMessage("Já existe um layout com esse nome. Deseja substituir suas cinco camadas?")
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Substituir") { _, _ -> persist() }.show()
                } else persist()
            }.show()
    }

    private fun showSavedKeyLayouts() {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val names = prefs.getStringSet("custom_layout_names", emptySet())?.sorted().orEmpty()
        if (names.isEmpty()) {
            Toast.makeText(this, "Você ainda não salvou layouts.", Toast.LENGTH_SHORT).show()
            return
        }
        val items = names.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Meus layouts")
            .setItems(items) { _, which ->
                val selectedName = items[which]
                val actionLabels = arrayOf("Abrir", "Duplicar", "Renomear", "Excluir")
                android.app.AlertDialog.Builder(this).setTitle(selectedName)
                    .setItems(actionLabels) { _, action ->
                        when (action) {
                            0 -> openNamedLayout(selectedName)
                            1 -> duplicateNamedLayout(selectedName)
                            2 -> renameNamedLayout(selectedName)
                            3 -> deleteNamedLayout(selectedName)
                        }
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun openNamedLayout(name: String) {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        runCatching {
            layoutEditorHistory.record(captureLayoutEditorSnapshot())
            val snapshot = org.json.JSONObject(prefs.getString("custom_named_layout_$name", "{}") ?: "{}")
            pendingKeyLayouts.clear()
            for (layer in 0..4) {
                val rows = if (snapshot.has(layer.toString())) {
                    jsonToRows(snapshot.getJSONArray(layer.toString()))
                } else {
                    loadCustomKeyRows(defaultKeyRowsForLayer(layer), layer)
                        .map { it.toMutableList() }.toMutableList()
                }
                pendingKeyLayouts[layer] = rows
            }
            layoutEditorWidths.clear()
            val savedWidths = snapshot.optJSONObject("_widths")
            savedWidths?.keys()?.forEach { key ->
                layoutEditorWidths[normalizeLayoutKey(key)] = savedWidths.optInt(key, 100).coerceIn(50, 200)
            }
            layoutEditorHeights.clear()
            val savedHeights = snapshot.optJSONObject("_heights")
            savedHeights?.keys()?.forEach { key ->
                layoutEditorHeights[normalizeLayoutKey(key)] = savedHeights.optInt(key, keyHeight).coerceIn(24, 72)
            }
            if (snapshot.has("_customActions")) {
                layoutEditorCustomKeyActions.clear()
                val savedActions = snapshot.optJSONObject("_customActions") ?: org.json.JSONObject()
                val actionKeys = savedActions.keys()
                while (actionKeys.hasNext()) {
                    val key = actionKeys.next()
                    val action = savedActions.optJSONObject(key) ?: continue
                    val type = action.optString("type")
                    if (type in WorkshopCustomKeyPolicy.supportedTypes) {
                        layoutEditorCustomKeyActions[key] = WorkshopCustomKeyAction(type, action.optString("value"))
                    }
                }
            }
            layoutEditorRows = pendingKeyLayouts[layoutEditorLayer]?.map { it.toMutableList() }?.toMutableList()
                ?: layoutEditorRows
            layoutEditorHasPendingChanges = true
            selectedLayoutPosition = null
            renderKeyLayoutEditor()
        }.onFailure {
            Toast.makeText(this, "Não foi possível abrir esse layout.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun duplicateNamedLayout(originalName: String) {
        val input = EditText(this).apply { hint = "Nome da cópia"; setSingleLine(true) }
        android.app.AlertDialog.Builder(this).setTitle("Duplicar layout")
            .setView(input)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Duplicar") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isBlank()) {
                    Toast.makeText(this, "Informe um nome para a cópia.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                val names = prefs.getStringSet("custom_layout_names", emptySet())?.toMutableSet() ?: mutableSetOf()
                if (names.contains(newName)) {
                    Toast.makeText(this, "Já existe um layout com esse nome.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val json = prefs.getString("custom_named_layout_$originalName", null)
                if (json.isNullOrBlank()) {
                    Toast.makeText(this, "Layout original não encontrado.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                prefs.edit()
                    .putStringSet("custom_layout_names", names + newName)
                    .putString("custom_named_layout_$newName", json)
                    .apply()
                Toast.makeText(this, "Layout duplicado como '$newName'.", Toast.LENGTH_SHORT).show()
                showSavedKeyLayouts()
            }.show()
    }

    private fun renameNamedLayout(oldName: String) {
        val input = EditText(this).apply { hint = "Novo nome"; setText(oldName); setSingleLine(true) }
        android.app.AlertDialog.Builder(this).setTitle("Renomear layout")
            .setView(input)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Renomear") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isBlank()) {
                    Toast.makeText(this, "Informe um nome para o layout.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (newName == oldName) return@setPositiveButton
                val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                val names = prefs.getStringSet("custom_layout_names", emptySet())?.toMutableSet() ?: mutableSetOf()
                if (names.contains(newName)) {
                    Toast.makeText(this, "Já existe um layout com esse nome.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val json = prefs.getString("custom_named_layout_$oldName", null)
                if (json.isNullOrBlank()) {
                    Toast.makeText(this, "Layout original não encontrado.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                prefs.edit()
                    .putStringSet("custom_layout_names", names - oldName + newName)
                    .putString("custom_named_layout_$newName", json)
                    .remove("custom_named_layout_$oldName")
                    .apply()
                Toast.makeText(this, "Layout renomeado para '$newName'.", Toast.LENGTH_SHORT).show()
                showSavedKeyLayouts()
            }.show()
    }

    private fun deleteNamedLayout(name: String) {
        android.app.AlertDialog.Builder(this).setTitle("Excluir layout")
            .setMessage("Tem certeza que deseja excluir '$name'? Esta ação não pode ser desfeita.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Excluir") { _, _ ->
                val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                val names = prefs.getStringSet("custom_layout_names", emptySet())?.toMutableSet() ?: mutableSetOf()
                prefs.edit()
                    .putStringSet("custom_layout_names", names - name)
                    .remove("custom_named_layout_$name")
                    .apply()
                Toast.makeText(this, "Layout '$name' excluído.", Toast.LENGTH_SHORT).show()
                showSavedKeyLayouts()
            }.show()
    }

    private fun restoreOriginalKeyLayout() {
        android.app.AlertDialog.Builder(this).setTitle("Restaurar Gboard")
            .setMessage("Restaurar a ordem e os tamanhos originais das teclas desta tela?")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Restaurar") { _, _ ->
                layoutEditorHistory.record(captureLayoutEditorSnapshot())
                val defaultRows = defaultKeyRowsForLayer(layoutEditorLayer)
                val removedCustomKeys = layoutEditorRows.flatten().toSet() - defaultRows.flatten().toSet()
                removedCustomKeys.forEach { key ->
                    val usedInOtherLayer = (0..4).filterNot { it == layoutEditorLayer }.any { layer ->
                        val rows = pendingKeyLayouts[layer] ?: loadCustomKeyRows(defaultKeyRowsForLayer(layer), layer)
                        rows.flatten().contains(key)
                    }
                    if (!usedInOtherLayer) layoutEditorCustomKeyActions.remove(key)
                }
                val keys = (layoutEditorRows.flatten() + defaultRows.flatten())
                    .map(::normalizeLayoutKey).toSet()
                val defaultLayerHeight = keyHeight
                keys.forEach { key ->
                    val scopedKey = WorkshopKeySizePolicy.key(layoutEditorLayer, key)
                    layoutEditorWidths[scopedKey] = 100
                    layoutEditorHeights[scopedKey] = defaultLayerHeight
                }
                val previewRows = defaultRows.map { it.map(::normalizeLayoutKey).toMutableList() }.toMutableList()
                pendingKeyLayouts[layoutEditorLayer] = previewRows.map { it.toMutableList() }.toMutableList()
                layoutEditorHasPendingChanges = true
                layoutEditorRows = previewRows
                selectedLayoutPosition = null
                renderKeyLayoutEditor()
            }.show()
    }

    private fun applyKeyLayoutChanges() {
        val layerCount = pendingKeyLayouts.size + if (pendingKeyLayouts.containsKey(layoutEditorLayer)) 0 else 1
        android.app.AlertDialog.Builder(this).setTitle("Aplicar disposição personalizada?")
            .setMessage("As alterações serão gravadas em $layerCount camada(s) do teclado. A disposição atual será substituída.")
            .setNegativeButton("Continuar editando", null)
            .setPositiveButton("Aplicar alterações") { _, _ ->
                pendingKeyLayouts[layoutEditorLayer] = layoutEditorRows.map { it.toMutableList() }.toMutableList()
                pendingKeyLayouts.forEach { (layer, rows) -> saveCustomKeyRows(layer, rows) }
                val customActionsJson = org.json.JSONObject()
                layoutEditorCustomKeyActions.forEach { (key, action) ->
                    customActionsJson.put(
                        key,
                        org.json.JSONObject().put("type", action.type).put("value", action.value)
                    )
                }
                getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                    .putString("workshop_custom_key_actions_v1", customActionsJson.toString()).apply()
                customKeyWidths.clear()
                customKeyWidths.putAll(layoutEditorWidths)
                customKeyHeights.clear()
                customKeyHeights.putAll(layoutEditorHeights)
                persistCustomKeySizes()
                layoutEditorActive = false
                layoutEditorHasPendingChanges = false
                layoutEditorHistory.clear()
                pendingKeyLayouts.clear()
                selectedLayoutPosition = null
                keyLayer = layoutEditorOriginalLayer
                renderKeyboardKeys()
                Toast.makeText(this, "Disposição personalizada aplicada.", Toast.LENGTH_SHORT).show()
                showKeyboardSettings()
            }.show()
    }

    private fun openUniversalColorPalette() {
        val targets = WorkshopPaletteCatalog.targets
        val families = WorkshopPaletteCatalog.families
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val favorites = prefs.getStringSet("palette_favorites", emptySet())?.toMutableSet() ?: mutableSetOf()
        val recent = prefs.getStringSet("palette_recent", emptySet())?.toMutableList() ?: mutableListOf()
        val namedPalettes = WorkshopPaletteCatalog.namedPalettes
        val collectionNames = families + listOf("Favoritos","Recentes") + namedPalettes.map { it.first }
        val formats = listOf("HEX","RGB","HSL","HSV")
        val harmonies = listOf("Complementares","Análogas","Tríade","Tetrádica","Monocromática")
        val directions = listOf("Horizontal","Vertical","Diagonal")
        var selectedTarget = prefs.getString("palette_selected_target", "Todas as teclas")
            ?.let { if (it == "Barra superior") "Barra de ferramentas" else it }
            ?.takeIf { it in targets } ?: "Todas as teclas"
        var selectedFamily = prefs.getString("palette_selected_family", "Todas as cores")
            ?.takeIf { it in collectionNames } ?: "Todas as cores"
        val storedColor = prefs.getString("palette_selected_color", "#2563EB") ?: "#2563EB"
        var selectedColor = storedColor.takeIf {
            it.matches(Regex("#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})"))
        }?.uppercase(Locale.US) ?: "#2563EB"
        var selectedFormat = prefs.getString("palette_selected_format", "HEX")
            ?.takeIf { it in formats } ?: "HEX"
        var selectedHarmony = prefs.getString("palette_selected_harmony", "Complementares")
            ?.takeIf { it in harmonies } ?: "Complementares"
        var alphaValue = prefs.getInt("palette_alpha", 255).coerceIn(0, 255)
        var gradientDirection = prefs.getString("palette_gradient_direction", "Horizontal")
            ?.takeIf { it in directions } ?: "Horizontal"

        dropdownTitle.text = "Paleta universal"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        dropdownGrid.orientation = LinearLayout.VERTICAL
        fun label(value: String) {
            dropdownGrid.addView(gboardSectionHeader(value))
        }
        fun field(value: String = "") = stylePageField(EditText(this).apply {
            setSingleLine(true); setText(value)
        })
        fun hsv(hex: String): FloatArray {
            val c = Color.parseColor(hex)
            return FloatArray(3).also { Color.colorToHSV(c, it) }
        }
        fun hexFromHsv(h: Float, sat: Float, value: Float): String =
            String.format(Locale.US, "#%06X", 0xFFFFFF and Color.HSVToColor(floatArrayOf((h % 360f + 360f) % 360f, sat.coerceIn(0f,1f), value.coerceIn(0f,1f))))
        fun parseColorValue(raw: String, format: String): String? {
            val v = raw.trim()
            return runCatching {
                when (format) {
                    "HEX" -> {
                        val normalized = if (v.startsWith("#")) v else "#$v"
                        require(normalized.matches(Regex("#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})")))
                        normalized.uppercase(Locale.US)
                    }
                    "RGB" -> {
                        val n = v.replace(Regex("[^0-9,]"), "").split(",").map { it.trim().toInt() }
                        require(n.size == 3 && n.all { it in 0..255 })
                        String.format(Locale.US,"#%02X%02X%02X",n[0],n[1],n[2])
                    }
                    "HSL" -> {
                        val n = v.replace(Regex("[^0-9.,-]"), "").split(",").map { it.toFloat() }
                        require(n.size == 3 && n[0] in 0f..360f && n[1] in 0f..100f && n[2] in 0f..100f)
                        val s=n[1]/100f; val l=n[2]/100f
                        val c=(1-kotlin.math.abs(2*l-1))*s; val x=c*(1-kotlin.math.abs((n[0]/60f)%2-1)); val m=l-c/2
                        val (r,g,b)=when(n[0]) { in 0f..<60f -> Triple(c,x,0f); in 60f..<120f -> Triple(x,c,0f); in 120f..<180f -> Triple(0f,c,x); in 180f..<240f -> Triple(0f,x,c); in 240f..<300f -> Triple(x,0f,c); else -> Triple(c,0f,x) }
                        String.format(Locale.US,"#%02X%02X%02X",((r+m)*255).toInt(),((g+m)*255).toInt(),((b+m)*255).toInt())
                    }
                    "HSV" -> {
                        val n = v.replace(Regex("[^0-9.,-]"), "").split(",").map { it.toFloat() }
                        require(n.size == 3 && n[0] in 0f..360f && n[1] in 0f..100f && n[2] in 0f..100f)
                        hexFromHsv(n[0],n[1]/100f,n[2]/100f)
                    }
                    else -> null
                }
            }.getOrNull()
        }
        fun toFormat(hex: String, format: String): String {
            val c = Color.parseColor(hex)
            return when(format) {
                "RGB" -> "${Color.red(c)}, ${Color.green(c)}, ${Color.blue(c)}"
                "HSV" -> hsv(hex).let { "${it[0].toInt()}, ${(it[1]*100).toInt()}, ${(it[2]*100).toInt()}" }
                "HSL" -> {
                    val a=Color.red(c)/255f; val b=Color.green(c)/255f; val d=Color.blue(c)/255f
                    val mx=maxOf(a,b,d); val mn=minOf(a,b,d); val delta=mx-mn; val l=(mx+mn)/2f
                    val sat=if(delta==0f) 0f else delta/(1-kotlin.math.abs(2*l-1))
                    val h=when { delta==0f -> 0f; mx==a -> 60f*(((b-d)/delta)%6); mx==b -> 60f*((d-a)/delta+2); else -> 60f*((a-b)/delta+4) }
                    "${((h+360)%360).toInt()}, ${(sat*100).toInt()}, ${(l*100).toInt()}"
                }
                else -> hex
            }
        }
        val targetSpinner = stylePageSpinner(Spinner(this))
        targetSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, targets)
        label("Aplicar em")
        dropdownGrid.addView(targetSpinner)
        val familySpinner = stylePageSpinner(Spinner(this))
        familySpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, families)
        label("Biblioteca de cores · famílias e tonalidades")
        dropdownGrid.addView(familySpinner)
        val formatSpinner = stylePageSpinner(Spinner(this))
        formatSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("HEX","RGB","HSL","HSV"))
        label("Formato de edição")
        dropdownGrid.addView(formatSpinner)
        val colorInput = field("#2563EB")
        dropdownGrid.addView(colorInput)
        val preview = TextView(this).apply {
            text="Prévia da cor"; gravity=Gravity.CENTER; setTextColor(Color.WHITE); textSize=13f
            setPadding(dp(8),dp(14),dp(8),dp(14))
        }
        dropdownGrid.addView(preview)
        val alphaLabel = TextView(this).apply {
            text = "Opacidade: ${(alphaValue * 100 / 255)}%"
            setTextColor(pageMutedColor()); textSize = 13f; setPadding(dp(76), dp(8), dp(16), dp(2))
        }
        dropdownGrid.addView(alphaLabel)
        val alphaSeek = SeekBar(this).apply { max = 100; progress = alphaValue * 100 / 255 }
        dropdownGrid.addView(alphaSeek)
        val swatchArea = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        dropdownGrid.addView(swatchArea)
        fun rememberColor(hex: String) {
            recent.remove(hex); recent.add(0,hex)
            while(recent.size>24) recent.removeAt(recent.lastIndex)
            prefs.edit().putStringSet("palette_recent",recent.toSet()).apply()
        }
        var refreshHarmony: (() -> Unit)? = null
        fun updatePreview(hex: String) {
            val base = Color.parseColor(hex)
            preview.background = GradientDrawable().apply {
                setColor(Color.argb(alphaValue, Color.red(base), Color.green(base), Color.blue(base)))
                cornerRadius = dp(8).toFloat()
            }
            preview.alpha = 1f
        }
        fun selectHex(hex: String) {
            val normalized = hex.uppercase(Locale.US)
            selectedColor = normalized
            colorInput.setText(toFormat(normalized, selectedFormat))
            preview.text = "${normalized}   •   ${toFormat(normalized,"RGB")} RGB"
            updatePreview(normalized)
            rememberColor(normalized)
            prefs.edit().putString("palette_selected_color", normalized).apply()
            refreshHarmony?.invoke()
        }
        fun addChip(parent: LinearLayout, hex: String, caption: String = "") {
            val chip=LinearLayout(this).apply {
                orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER
                layoutParams=LinearLayout.LayoutParams(dp(48),dp(58)).apply { setMargins(dp(2),dp(2),dp(2),dp(2)) }
            }
            val swatch=View(this).apply {
                background=GradientDrawable().apply { setColor(Color.parseColor(hex)); cornerRadius=dp(7).toFloat(); setStroke(dp(1),Color.parseColor("#777777")) }
                layoutParams=LinearLayout.LayoutParams(dp(38),dp(34))
                setOnClickListener { selectHex(hex) }
                setOnLongClickListener {
                    if(favorites.contains(hex)) favorites.remove(hex) else favorites.add(hex)
                    prefs.edit().putStringSet("palette_favorites",favorites).apply()
                    Toast.makeText(this@SuperKeyboardService,if(favorites.contains(hex)) "Cor adicionada aos favoritos" else "Favorito removido",Toast.LENGTH_SHORT).show()
                    true
                }
            }
            chip.addView(swatch)
            if(caption.isNotBlank()) chip.addView(TextView(this).apply { text=caption; textSize=9f; setTextColor(pageMutedColor()) })
            parent.addView(chip)
        }
        fun renderSwatches(family: String) {
            swatchArea.removeAllViews()
            val rows=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
            val colors=mutableListOf<String>()
            when(family) {
                "Favoritos" -> colors.addAll(favorites)
                "Recentes" -> colors.addAll(recent)
                "Ocean" -> colors.addAll(namedPalettes[0].second)
                "Sunset" -> colors.addAll(namedPalettes[1].second)
                "Forest" -> colors.addAll(namedPalettes[2].second)
                "Lavanda" -> colors.addAll(namedPalettes[3].second)
                "Minimal" -> colors.addAll(namedPalettes[4].second)
                "Candy" -> colors.addAll(namedPalettes[5].second)
                else -> {
                    val hueRanges=mapOf(
                        "Vermelhos" to (345f..360f),"Rosas" to (320f..345f),"Magenta" to (290f..320f),"Roxos" to (265f..290f),
                        "Violetas" to (245f..275f),"Azuis" to (195f..245f),"Cianos" to (175f..205f),"Turquesas" to (155f..185f),
                        "Verdes" to (90f..155f),"Limas" to (65f..100f),"Amarelos" to (45f..65f),"Laranjas" to (20f..45f),
                        "Marrons" to (10f..35f)
                    )
                    val standard = when (family) {
                        "Básicas" -> listOf("#F44336","#E91E63","#9C27B0","#673AB7","#3F51B5","#2196F3","#03A9F4","#00BCD4","#009688","#4CAF50","#8BC34A","#CDDC39","#FFEB3B","#FFC107","#FF9800","#FF5722","#795548","#607D8B","#000000","#FFFFFF")
                        "Material Design" -> listOf("#F44336","#E91E63","#9C27B0","#673AB7","#3F51B5","#2196F3","#03A9F4","#00BCD4","#009688","#4CAF50","#8BC34A","#CDDC39","#FFEB3B","#FFC107","#FF9800","#FF5722","#795548","#607D8B")
                        "CSS/Web" -> listOf("#FF0000","#800000","#FFA500","#FFFF00","#808000","#008000","#00FFFF","#008080","#0000FF","#000080","#FF00FF","#800080","#FFFFFF","#C0C0C0","#808080","#000000")
                        else -> emptyList()
                    }
                    if (standard.isNotEmpty()) {
                        colors.addAll(standard)
                    } else {
                        val hues: List<Float> = when (family) {
                            "Todas as cores" -> (0..345 step 15).map { it.toFloat() }
                            "Frias" -> (150..270 step 10).map { it.toFloat() }
                            "Quentes" -> (0..60 step 5).map { it.toFloat() } + (300..355 step 5).map { it.toFloat() }
                            "Cinzas", "Pretos e brancos" -> emptyList()
                            "Terrosas" -> (10..45 step 5).map { it.toFloat() }
                            "Pastel", "Neon", "Metalizadas" -> (0..345 step 15).map { it.toFloat() }
                            else -> {
                                val range = hueRanges[family] ?: (0f..360f)
                                generateSequence(range.start) { previous -> if (previous + 5f <= range.endInclusive) previous + 5f else null }.toList()
                            }
                        }
                        if (family == "Cinzas" || family == "Pretos e brancos") {
                            val values = if (family == "Cinzas") listOf(0.18f,0.28f,0.38f,0.48f,0.58f,0.68f,0.78f,0.88f) else listOf(0.04f,0.10f,0.18f,0.30f,0.45f,0.60f,0.75f,0.90f,1f)
                            values.forEach { value -> colors.add(hexFromHsv(0f, 0f, value)) }
                        } else {
                            hues.forEach { hue ->
                                val sats = when (family) {
                                    "Pastel" -> listOf(0.22f,0.34f,0.46f)
                                    "Neon" -> listOf(0.88f,1f)
                                    "Metalizadas" -> listOf(0.28f,0.42f,0.56f)
                                    "Terrosas" -> listOf(0.34f,0.48f,0.62f)
                                    else -> listOf(0.55f,0.72f,0.90f)
                                }
                                val values = when (family) {
                                    "Pastel" -> listOf(0.82f,0.92f,1f)
                                    "Neon" -> listOf(0.72f,0.88f,1f)
                                    "Metalizadas" -> listOf(0.42f,0.62f,0.82f)
                                    "Terrosas" -> listOf(0.30f,0.46f,0.62f,0.78f)
                                    else -> listOf(0.35f,0.50f,0.65f,0.80f,0.95f)
                                }
                                sats.forEach { sat -> values.forEach { value ->
                                    colors.add(hexFromHsv(hue, sat, value))
                                } }
                            }
                        }
                    }
                }
            }
            if (colors.isEmpty()) {
                rows.addView(TextView(this).apply {
                    text = "Nenhuma cor nesta coleção ainda. Toque longo em uma cor para favoritar."
                    setTextColor(pageMutedColor()); textSize = 13f; setPadding(dp(76), dp(8), dp(16), dp(2))
                })
            } else {
                val availableWidth = (resources.displayMetrics.widthPixels - dp(32)).coerceAtLeast(dp(156))
                val columns = (availableWidth / dp(52)).coerceIn(3, 6)
                WorkshopPaletteCatalog.swatchRows(colors, columns).forEach { chunk ->
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    chunk.forEach { addChip(row, it) }
                    rows.addView(row)
                }
            }
            swatchArea.addView(rows)
        }
        familySpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, collectionNames)
        val alphaText=gboardNote("O gradiente aceita uma segunda cor; direção e harmonia podem ser escolhidas abaixo.")
        dropdownGrid.addView(alphaText)
        alphaSeek.setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar:SeekBar?, progress:Int, fromUser:Boolean) {
                alphaValue = progress * 255 / 100
                alphaLabel.text = "Opacidade: ${progress}%"
                updatePreview(selectedColor)
                if (fromUser) prefs.edit().putInt("palette_alpha", alphaValue).apply()
            }
            override fun onStartTrackingTouch(seekBar:SeekBar?) {}
            override fun onStopTrackingTouch(seekBar:SeekBar?) {}
        })
        formatSpinner.onItemSelectedListener=object: android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent:android.widget.AdapterView<*>?,view:View?,position:Int,id:Long) {
                selectedFormat = formats[position]
                prefs.edit().putString("palette_selected_format", selectedFormat).apply()
                colorInput.setText(toFormat(selectedColor, selectedFormat))
            }
        }
        formatSpinner.setSelection(formats.indexOf(selectedFormat).coerceAtLeast(0))
        colorInput.addTextChangedListener(object: android.text.TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {
                val parsed=parseColorValue(s?.toString().orEmpty(),selectedFormat)
                if (parsed != null) {
                    colorInput.error = null
                    selectedColor = parsed
                    prefs.edit().putString("palette_selected_color", parsed).apply()
                    preview.text = "${parsed}   •   ${toFormat(parsed,"RGB")} RGB"
                    updatePreview(parsed)
                    refreshHarmony?.invoke()
                }
            }
            override fun afterTextChanged(s:android.text.Editable?) {}
        })
        targetSpinner.onItemSelectedListener=object: android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent:android.widget.AdapterView<*>?, view:View?, position:Int, id:Long) {
                selectedTarget = targets[position]
                prefs.edit().putString("palette_selected_target", selectedTarget).apply()
            }
        }
        targetSpinner.setSelection(targets.indexOf(selectedTarget).coerceAtLeast(0))
        familySpinner.onItemSelectedListener=object: android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent:android.widget.AdapterView<*>?, view:View?, position:Int, id:Long) {
                selectedFamily = collectionNames[position]
                prefs.edit().putString("palette_selected_family", selectedFamily).apply()
                renderSwatches(selectedFamily)
            }
        }
        familySpinner.setSelection(collectionNames.indexOf(selectedFamily).coerceAtLeast(0))
        label("Gradiente e harmonias")
        val endInput=field(paletteGradientEnd); dropdownGrid.addView(endInput)
        val gradientCheck=CheckBox(this).apply { text="Ativar gradiente nas teclas"; setTextColor(pageInkColor()); textSize=15f; setPadding(dp(60), dp(10), dp(16), dp(10)); isChecked=paletteGradientEnabled }
        dropdownGrid.addView(gradientCheck)
        val harmonySpinner = stylePageSpinner(Spinner(this).apply {
            adapter = ArrayAdapter(this@SuperKeyboardService, android.R.layout.simple_spinner_dropdown_item, harmonies)
        })
        dropdownGrid.addView(harmonySpinner)
        val harmonyRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        dropdownGrid.addView(harmonyRow)
        fun renderHarmony() {
            harmonyRow.removeAllViews()
            val base = hsv(selectedColor)
            val offsets = when (selectedHarmony) {
                "Análogas" -> listOf(-30f, 0f, 30f)
                "Tríade" -> listOf(0f, 120f, 240f)
                "Tetrádica" -> listOf(0f, 90f, 180f, 270f)
                "Monocromática" -> listOf(0f)
                else -> listOf(0f, 180f)
            }
            offsets.forEach { offset -> addChip(harmonyRow, hexFromHsv(base[0] + offset, base[1], base[2])) }
            if (selectedHarmony == "Monocromática") {
                for (value in listOf(0.35f, 0.55f, 0.75f, 0.95f)) {
                    addChip(harmonyRow, hexFromHsv(base[0], base[1], value))
                }
            }
        }
        refreshHarmony = { renderHarmony() }
        harmonySpinner.onItemSelectedListener=object: android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent:android.widget.AdapterView<*>?, view:View?, position:Int, id:Long) {
                selectedHarmony = harmonies[position]
                prefs.edit().putString("palette_selected_harmony", selectedHarmony).apply()
                renderHarmony()
            }
        }
        harmonySpinner.setSelection(harmonies.indexOf(selectedHarmony).coerceAtLeast(0))
        val directionSpinner = stylePageSpinner(Spinner(this).apply {
            adapter = ArrayAdapter(this@SuperKeyboardService, android.R.layout.simple_spinner_dropdown_item, directions)
        })
        dropdownGrid.addView(directionSpinner)
        directionSpinner.onItemSelectedListener=object: android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent:android.widget.AdapterView<*>?, view:View?, position:Int, id:Long) {
                gradientDirection = directions[position]
                prefs.edit().putString("palette_gradient_direction", gradientDirection).apply()
            }
        }
        directionSpinner.setSelection(directions.indexOf(gradientDirection).coerceAtLeast(0))
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(8), 0, dp(4))
        }
        actions.addView(stylePageButton(makeBarBtn("Restaurar", "#00000000", pageInkColor()) {
            when (selectedTarget) {
                "Fundo do teclado" -> customKeyboardBackground = ""
                "Texto das teclas" -> customKeyboardTextColor = ""
                "Barra de ferramentas" -> customPaletteComponents.remove("Barra de ferramentas")
                "Barra de sugestões", "Teclas pressionadas", "Contorno das teclas" ->
                    customPaletteComponents.remove(selectedTarget)
                "Todas as teclas" -> {
                    customKeyColors.clear()
                    paletteGradientEnabled = false
                }
                "Comuns", "Especiais" -> {
                    val includeSpecial = selectedTarget == "Especiais"
                    val groupIds = WorkshopPaletteCatalog.keyIdsInGroup(
                        KeyboardKeyCatalog.specialKeys, includeSpecial
                    )
                    customKeyColors.remove(selectedTarget)
                    customKeyColors.keys
                        .filter { WorkshopPaletteCatalog.normalizeKeyId(it) in groupIds }
                        .toList()
                        .forEach { customKeyColors.remove(it) }
                }
                else -> WorkshopPaletteCatalog.keyIdForTarget(selectedTarget)?.let { keyId ->
                    customKeyColors.remove(keyId)
                    if (keyId.length == 1 && keyId[0].isLetter()) {
                        customKeyColors.remove(keyId.uppercase(Locale.ROOT))
                    }
                }
            }
            persistPaletteSettings()
            renderKeyboardKeys()
            renderToolsRow()
            updateSuggestions()
            openUniversalColorPalette()
        }))
        actions.addView(stylePageButton(makeBarBtn("Aplicar e salvar", "#00000000", pageInkColor()) {
            val parsed = parseColorValue(colorInput.text.toString(), selectedFormat) ?: run {
                colorInput.error = "Informe uma cor válida."
                Toast.makeText(this@SuperKeyboardService, "Confira o formato e os valores da cor.", Toast.LENGTH_SHORT).show()
                return@makeBarBtn
            }
            val endColor = parseColorValue(endInput.text.toString(), "HEX")
            if (gradientCheck.isChecked && endColor == null) {
                endInput.error = "Informe uma segunda cor HEX válida."
                Toast.makeText(this@SuperKeyboardService, "Confira a segunda cor HEX.", Toast.LENGTH_SHORT).show()
                return@makeBarBtn
            }
            endInput.error = null
            val colorInt=Color.parseColor(parsed)
            val applied=String.format(Locale.US,"#%02X%02X%02X%02X",alphaValue,Color.red(colorInt),Color.green(colorInt),Color.blue(colorInt))
            when(selectedTarget) {
                "Fundo do teclado"->customKeyboardBackground=applied
                "Texto das teclas"->customKeyboardTextColor=applied
                "Barra de ferramentas" -> customPaletteComponents["Barra de ferramentas"] = applied
                "Barra de sugestões", "Teclas pressionadas", "Contorno das teclas" ->
                    customPaletteComponents[selectedTarget] = applied
                "Todas as teclas"->{
                    customKeyColors.clear()
                    customKeyColors["Comuns"]=applied
                    customKeyColors["Especiais"]=applied
                }
                "Comuns","Especiais"->customKeyColors[selectedTarget]=applied
                else -> WorkshopPaletteCatalog.keyIdForTarget(selectedTarget)?.let { keyId ->
                    customKeyColors[keyId] = applied
                }
            }
            paletteGradientEnabled = gradientCheck.isChecked
            paletteGradientEnd = endColor ?: paletteGradientEnd
            prefs.edit()
                .putString("palette_gradient_direction", gradientDirection)
                .putString("palette_selected_target", selectedTarget)
                .putString("palette_selected_family", selectedFamily)
                .putString("palette_selected_color", parsed)
                .putString("palette_selected_format", selectedFormat)
                .putString("palette_selected_harmony", selectedHarmony)
                .putInt("palette_alpha", alphaValue)
                .apply()
            persistPaletteSettings()
            renderKeyboardKeys()
            renderToolsRow()
            updateSuggestions()
            Toast.makeText(this@SuperKeyboardService, "Paleta aplicada e salva!", Toast.LENGTH_SHORT).show()
            openUniversalColorPalette()
        }, primary = true))
        dropdownGrid.addView(actions)
        val utilityRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.END }
        utilityRow.addView(stylePageButton(makeBarBtn("Copiar HEX","#00000000", pageInkColor()) {
            val clip=android.content.ClipData.newPlainText("Paleta",selectedColor)
            (getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(clip)
            Toast.makeText(this@SuperKeyboardService,"HEX copiado",Toast.LENGTH_SHORT).show()
        }))
        utilityRow.addView(stylePageButton(makeBarBtn("Exportar","#00000000", pageInkColor()) {
            val export = buildString {
                appendLine("NEXUS_PALETTE_V2")
                appendLine("target=$selectedTarget")
                appendLine("color=$selectedColor")
                appendLine("opacity=$alphaValue")
                appendLine("gradientEnabled=$paletteGradientEnabled")
                appendLine("gradientEnd=${endInput.text}")
                appendLine("gradientDirection=$gradientDirection")
                appendLine("keyboardBackground=$customKeyboardBackground")
                appendLine("keyboardText=$customKeyboardTextColor")
                customKeyColors.toSortedMap().forEach { (key,value) -> appendLine("key.$key=$value") }
                customPaletteComponents.toSortedMap().forEach { (key,value) -> appendLine("component.$key=$value") }
            }
            (getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("Paleta exportada",export))
            Toast.makeText(this@SuperKeyboardService,"Paleta copiada para compartilhar",Toast.LENGTH_SHORT).show()
        }))
        utilityRow.addView(stylePageButton(makeBarBtn("Favoritar cor","#00000000", pageInkColor()) {
            if(favorites.contains(selectedColor)) favorites.remove(selectedColor) else favorites.add(selectedColor)
            prefs.edit().putStringSet("palette_favorites",favorites).apply()
            Toast.makeText(this@SuperKeyboardService,"Favoritos atualizados",Toast.LENGTH_SHORT).show()
            renderSwatches(selectedFamily)
        }))
        dropdownGrid.addView(utilityRow)
        renderSwatches(selectedFamily)
        selectHex(selectedColor)
        renderHarmony()
        dropdownPanel.visibility=View.VISIBLE
        renderToolsRow()
    }

    private fun persistPaletteSettings() {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
        prefs.putString("custom_keyboard_background", customKeyboardBackground)
        prefs.putString("custom_keyboard_text", customKeyboardTextColor)
        prefs.putBoolean("palette_gradient_enabled", paletteGradientEnabled)
        prefs.putString("palette_gradient_end", paletteGradientEnd)
        prefs.putStringSet("custom_key_colors", customKeyColors.map { (key, value) -> "$key|$value" }.toSet())
        prefs.putStringSet("palette_component_colors", customPaletteComponents.map { (key, value) -> "$key|$value" }.toSet())
        prefs.apply()
    }


    // ==================== ASSISTENTE DE IA ====================
    // Usa endpoint compatível com OpenAI Chat Completions. A chave é cifrada
    // com uma chave AES protegida pelo Android Keystore; nunca fica no código.
    private fun showAiPanel() {
        prepareDropdownHeader(true)
        dropdownTitle.text = "Assistente de IA"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        dropdownGrid.addView(gboardNote("Selecione um texto ou use o texto próximo ao cursor. A IA online só é chamada quando você escolhe uma ação."))
        val actions = listOf(
            "Corrigir" to "Corrija ortografia, gramática e pontuação. Preserve o sentido e o estilo do texto. Retorne somente o texto corrigido.",
            "Melhorar" to "Reescreva para ficar mais claro, natural e fluido. Preserve o significado. Retorne somente o texto.",
            "Profissional" to "Reescreva em tom profissional, educado e objetivo. Preserve os fatos. Retorne somente o texto.",
            "Simplificar" to "Reescreva em português simples e fácil de entender, sem perder informações importantes. Retorne somente o texto.",
            "Resumir" to "Faça um resumo fiel e conciso do texto. Retorne somente o resumo.",
            "Espanhol" to "Traduza o texto para espanhol natural. Preserve o tom e o significado. Retorne somente a tradução.",
            "Português" to "Traduza o texto para português brasileiro natural. Retorne somente a tradução."
        )
        actions.forEach { pair ->
            dropdownGrid.addView(gboardPageRow(0x10439C, pair.first) { // sparkle_24_regular
                closeDropdown()
                runAiAction(pair.first, pair.second)
            })
        }
        dropdownGrid.addView(gboardPageRow(
            0x10402C, "Configurar provedor de IA", chevron = true // settings_24_regular
        ) { showAiSettings() })
        dropdownPanel.visibility = View.VISIBLE
    }

    private fun showAiSettings() {
        val prefs = getSharedPreferences("teclado_ia_prefs", Context.MODE_PRIVATE)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
        }
        fun field(hintText: String, value: String, inputType: Int = android.text.InputType.TYPE_CLASS_TEXT): android.widget.EditText {
            return android.widget.EditText(this).apply {
                hint = hintText; setText(value); setSingleLine(true); this.inputType = inputType
                textSize = 14f
                setPadding(dp(10), dp(8), dp(10), dp(8))
            }
        }
        val endpoint = field("Endpoint HTTPS", prefs.getString("endpoint", "https://api.openai.com/v1/chat/completions") ?: "")
        val model = field("Modelo", prefs.getString("model", "gpt-4o-mini") ?: "")
        val existingKey = decryptAiKey(prefs.getString("api_key_enc", null)).orEmpty()
        val key = field("Chave API (fica cifrada neste aparelho)", existingKey,
            android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        container.addView(TextView(this).apply {
            text = "Compatível com APIs no formato OpenAI Chat Completions. Use somente HTTPS. A chave é guardada cifrada pelo Android Keystore. O texto selecionado será enviado ao provedor quando você executar uma ação."
            textSize = 13f
        })
        listOf(endpoint, model, key).forEach { edit ->
            container.addView(edit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Configurar IA online")
            .setView(container)
            .setPositiveButton("Salvar") { _, _ ->
                val url = endpoint.text.toString().trim()
                val modelName = model.text.toString().trim()
                val apiKey = key.text.toString().trim()
                if (!url.startsWith("https://", true) || modelName.isBlank()) {
                    Toast.makeText(this, "Informe um endpoint HTTPS e um modelo.", Toast.LENGTH_LONG).show()
                } else {
                    try {
                        val editor = prefs.edit().putString("endpoint", url).putString("model", modelName)
                        if (apiKey.isNotBlank()) editor.putString("api_key_enc", encryptAiKey(apiKey))
                        editor.apply()
                        Toast.makeText(this, "Configuração da IA salva.", Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {
                        Toast.makeText(this, "Não foi possível proteger a chave neste aparelho.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNeutralButton("Apagar chave") { _, _ ->
                prefs.edit().remove("api_key_enc").apply()
                Toast.makeText(this, "Chave removida. A IA online ficou desativada.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun runAiAction(actionName: String, instruction: String) {
        val info = currentInputEditorInfo
        val inputType = info?.inputType ?: 0
        val inputClass = inputType and android.text.InputType.TYPE_MASK_CLASS
        val variation = inputType and android.text.InputType.TYPE_MASK_VARIATION
        val sensitive = (inputClass == android.text.InputType.TYPE_CLASS_TEXT &&
            variation in setOf(
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD,
                android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                android.text.InputType.TYPE_TEXT_VARIATION_URI
            )) || (inputClass == android.text.InputType.TYPE_CLASS_NUMBER &&
            variation == android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        if (sensitive) {
            Toast.makeText(this, "Por segurança, a IA não funciona em campos de senha, e-mail ou endereço.", Toast.LENGTH_LONG).show()
            return
        }
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        val hadSelection = selected.isNotBlank()
        val source = if (hadSelection) selected else ic.getTextBeforeCursor(500, 0)?.toString().orEmpty()
        if (source.isBlank()) {
            Toast.makeText(this, "Digite ou selecione um texto primeiro.", Toast.LENGTH_SHORT).show()
            return
        }
        val prefs = getSharedPreferences("teclado_ia_prefs", Context.MODE_PRIVATE)
        val endpoint = prefs.getString("endpoint", "https://api.openai.com/v1/chat/completions").orEmpty()
        val model = prefs.getString("model", "gpt-4o-mini").orEmpty()
        val apiKey = decryptAiKey(prefs.getString("api_key_enc", null)).orEmpty()
        if (apiKey.isBlank()) {
            android.app.AlertDialog.Builder(this)
                .setTitle("IA ainda não configurada")
                .setMessage("Para usar a IA online, configure um endpoint compatível e sua chave de API. A digitação normal continua funcionando sem IA.")
                .setPositiveButton("Configurar") { _, _ -> showAiSettings() }
                .setNegativeButton("Agora não", null).show()
            return
        }
        Toast.makeText(this, "Processando com IA…", Toast.LENGTH_SHORT).show()
        Thread {
            var resultText: String? = null
            var failure: String? = null
            var connection: java.net.HttpURLConnection? = null
            try {
                if (!endpoint.startsWith("https://", true)) throw IllegalArgumentException("O endpoint precisa usar HTTPS.")
                val url = java.net.URL(endpoint)
                connection = (url.openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
                val messages = org.json.JSONArray()
                    .put(org.json.JSONObject().put("role", "system").put("content", instruction))
                    .put(org.json.JSONObject().put("role", "user").put("content", source))
                val payload = org.json.JSONObject()
                    .put("model", model)
                    .put("messages", messages)
                    .put("temperature", 0.2)
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (status !in 200..299) throw IllegalStateException("O provedor retornou HTTP $status.")
                val choices = org.json.JSONObject(response).getJSONArray("choices")
                resultText = choices.getJSONObject(0).getJSONObject("message").getString("content").trim()
                if (resultText.isNullOrBlank()) throw IllegalStateException("A IA retornou uma resposta vazia.")
            } catch (e: Exception) {
                failure = e.message ?: "Falha ao conectar com o provedor de IA."
            } finally {
                connection?.disconnect()
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                val output = resultText
                if (output.isNullOrBlank()) {
                    Toast.makeText(this, failure ?: "Falha na IA.", Toast.LENGTH_LONG).show()
                    return@post
                }
                android.app.AlertDialog.Builder(this)
                    .setTitle("IA · $actionName")
                    .setMessage(output)
                    .setPositiveButton("Aplicar") { _, _ ->
                        val unchanged = if (hadSelection) {
                            ic.getSelectedText(0)?.toString() == source
                        } else {
                            ic.getTextBeforeCursor(source.length, 0)?.toString() == source
                        }
                        if (!unchanged) {
                            Toast.makeText(this, "O texto mudou durante o processamento. Selecione-o novamente.", Toast.LENGTH_LONG).show()
                        } else {
                            ic.beginBatchEdit()
                            try {
                                if (!hadSelection) ic.deleteSurroundingText(source.length, 0)
                                ic.commitText(output, 1)
                            } finally { ic.endBatchEdit() }
                            updateSuggestions()
                        }
                    }
                    .setNegativeButton("Fechar", null)
                    .show()
            }
        }.start()
    }

    private fun encryptAiKey(value: String): String {
        val alias = "teclado_barra_pro_ai_key"
        val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias(alias)) {
            val generator = javax.crypto.KeyGenerator.getInstance(
                android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
            )
            generator.init(
                android.security.keystore.KeyGenParameterSpec.Builder(
                    alias,
                    android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT
                ).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            generator.generateKey()
        }
        val secret = store.getKey(alias, null) as javax.crypto.SecretKey
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, secret)
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + encrypted
        return android.util.Base64.encodeToString(combined, android.util.Base64.NO_WRAP)
    }

    private fun decryptAiKey(encoded: String?): String? {
        if (encoded.isNullOrBlank()) return null
        return try {
            val combined = android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP)
            if (combined.size <= 12) return null
            val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val secret = store.getKey("teclado_barra_pro_ai_key", null) as? javax.crypto.SecretKey ?: return null
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, secret, javax.crypto.spec.GCMParameterSpec(128, combined.copyOfRange(0, 12)))
            String(cipher.doFinal(combined.copyOfRange(12, combined.size)), Charsets.UTF_8)
        } catch (_: Exception) { null }
    }

    private fun toggleRibbonExpanded() {
        if (ribbonExpanded) {
            ribbonExpanded = false
            ribbonCategoriesExpanded = false
            ribbonCategoryScroll.visibility = View.GONE
            if (::ribbonUndoButton.isInitialized) {
                ribbonUndoButton.visibility = View.GONE
                ribbonRedoButton.visibility = View.GONE
            }
            closeDropdown()
            renderTabs()
            return
        }

        // A abertura da Faixa é isolada para que uma falha ao montar algum
        // comando não derrube o serviço de teclado nem feche o aplicativo.
        try {
            // Guarda a altura real da janela antes de ocultar as teclas. Como a raiz usa WRAP_CONTENT,
            // sem esta reserva o Android mede apenas a Faixa e reduz a janela do IME.
            ribbonExpandedHeightPx = inputRootView?.height?.takeIf { it > 0 }
                ?: (toolsScroll.height + keysContainer.height + (inputRootView?.paddingTop ?: 0) + (inputRootView?.paddingBottom ?: 0))
            if (ribbonExpandedHeightPx > 0) inputRootView?.minimumHeight = ribbonExpandedHeightPx
            ribbonExpanded = true
            ribbonCategoriesExpanded = false
            activeRibbonCategory = "texto"
            ribbonCategorySelector.visibility = View.VISIBLE
            ribbonCategoryScroll.visibility = View.GONE
            ribbonCommandsScroll.visibility = View.VISIBLE
            ctxScroll.visibility = View.GONE
            candidateScroll.visibility = View.GONE
            tabsScroll.visibility = View.GONE
            // INVISIBLE mantém a altura real das linhas no layout do IME.
            // GONE fazia a coluna raiz encolher mesmo com minimumHeight no FrameLayout.
            toolsScroll.visibility = View.INVISIBLE
            keysContainer.visibility = View.INVISIBLE
            extraToolbarRows.visibility = View.INVISIBLE

            openWordRibbonCategory("texto")
            renderTabs()
            dropdownPanel.visibility = View.VISIBLE
            // A Faixa substitui temporariamente as teclas, mas preserva a altura
            // total da janela do IME. Sem reaplicar esta geometria, o painel fica
            // somente com a altura padrão do submenu e parece encolher.
            enforceRibbonGeometry()
            dropdownPanel.requestLayout()
            ribbonBody.requestLayout()
            inputRootView?.requestLayout()
        } catch (error: Throwable) {
            android.util.Log.e("TecladoFaixa", "Falha ao abrir a Faixa na categoria Texto", error)
            ribbonExpanded = false
            ribbonCategoriesExpanded = false
            ribbonExpandedHeightPx = 0
            inputRootView?.minimumHeight = 0
            ribbonCategoryScroll.visibility = View.GONE
            dropdownPanel.visibility = View.GONE
            tabsScroll.visibility = View.GONE
            toolsScroll.visibility = View.VISIBLE
            keysContainer.visibility = View.VISIBLE
            extraToolbarRows.visibility = if (loadExtraToolbarRows().isNotEmpty()) View.VISIBLE else View.GONE
            renderToolsRow()
            updateSuggestions()
            Toast.makeText(
                this,
                "Não foi possível abrir a Faixa: ${error.message ?: error.javaClass.simpleName}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    /**
     * Move a linha do cursor para cima (-1) ou para baixo (+1), preservando
     * a posição relativa do cursor dentro da linha movida.
     */
    private fun moveCurrentLine(direction: Int) {
        val connection = currentInputConnection ?: return
        val extracted = runCatching {
            connection.getExtractedText(ExtractedTextRequest().apply {
                hintMaxChars = 50000
                hintMaxLines = 5000
            }, 0)
        }.getOrNull()
        val content = extracted?.text?.toString()
        if (content == null) {
            Toast.makeText(this, "Este campo não permite reorganizar linhas.", Toast.LENGTH_SHORT).show()
            return
        }
        if (extracted.selectionStart != extracted.selectionEnd) {
            Toast.makeText(this, "Posicione o cursor sem selecionar texto para mover a linha.", Toast.LENGTH_SHORT).show()
            return
        }
        val cursor = extracted.selectionStart.coerceIn(0, content.length)
        val lineStart = content.lastIndexOf('\n', cursor - 1) + 1
        val lineEnd = content.indexOf('\n', cursor).let { if (it < 0) content.length else it }
        val currentLine = content.substring(lineStart, lineEnd)

        val regionStart: Int
        val regionEnd: Int
        val replacement: String
        val newCursor: Int

        if (direction < 0) {
            if (lineStart == 0) {
                Toast.makeText(this, "Esta já é a primeira linha.", Toast.LENGTH_SHORT).show()
                return
            }
            val previousLineStart = content.lastIndexOf('\n', lineStart - 2) + 1
            val previousLine = content.substring(previousLineStart, lineStart - 1)
            regionStart = previousLineStart
            regionEnd = lineEnd
            replacement = currentLine + "\n" + previousLine
            newCursor = regionStart + (cursor - lineStart)
        } else {
            if (lineEnd >= content.length) {
                Toast.makeText(this, "Esta já é a última linha.", Toast.LENGTH_SHORT).show()
                return
            }
            val nextLineStart = lineEnd + 1
            val nextLineEnd = content.indexOf('\n', nextLineStart).let { if (it < 0) content.length else it }
            val nextLine = content.substring(nextLineStart, nextLineEnd)
            regionStart = lineStart
            regionEnd = nextLineEnd
            replacement = nextLine + "\n" + currentLine
            newCursor = regionStart + nextLine.length + 1 + (cursor - lineStart)
        }

        val absoluteStart = extracted.startOffset + regionStart
        val absoluteEnd = extracted.startOffset + regionEnd
        val absoluteCursor = extracted.startOffset + newCursor
        connection.beginBatchEdit()
        try {
            connection.setSelection(absoluteStart, absoluteEnd)
            connection.commitText(replacement, 1)
            connection.setSelection(absoluteCursor, absoluteCursor)
        } finally {
            connection.endBatchEdit()
        }
    }

    private fun ribbonCategoryLabel(categoryId: String): String = RibbonCommandCatalog.categoryLabel(categoryId)

    // Ícones compactos para os comandos; o nome completo fica na descrição acessível.
    // Chave semântica conservadora para evitar duplicações visuais causadas por emojis
    // ou símbolos decorativos no início do rótulo. Símbolos isolados continuam únicos.
    private fun commandDedupKey(label: String): String = RibbonCommandCatalog.dedupKey(label)

    private fun ribbonIconKind(label: String): String {
        val custom = extraToolbarObject("workshop_icon_overrides_v1").optString(commandDedupKey(label), "")
        return if (custom.isNotBlank()) custom else RibbonCommandCatalog.iconKind(label)
    }

    // Quando não existe um desenho vetorial específico, o comando é exibido
    // somente pelo nome para evitar ícones genéricos ou ambíguos.
    private fun hasSpecificRibbonIcon(label: String): Boolean =
        ribbonIconKind(label) != "unknown"

    // Mantém um desenho apenas quando ele identifica um único comando no conjunto visível.
    // Se vários comandos compartilham o mesmo desenho, todos eles ficam somente com texto.
    private fun uniqueRibbonIconKeys(labels: Collection<String>): Set<String> {
        val counts = labels.filter { hasSpecificRibbonIcon(it) }
            .groupingBy { ribbonIconKind(it) }
            .eachCount()
        return labels.filter {
            hasSpecificRibbonIcon(it) && counts[ribbonIconKind(it)] == 1
        }.map { commandDedupKey(it) }.toSet()
    }

    private fun hasUniqueRibbonIcon(label: String, uniqueKeys: Set<String>): Boolean =
        hasSpecificRibbonIcon(label) && commandDedupKey(label) in uniqueKeys


    // ----- Ícones Fluent nos comandos: só identificação visual, em tudo
    // onde o comando já aparece (barra trocada, faixa e atalhos ao segurar).
    // Regular no normal, filled com o comando ativo; sem ícone mapeado ou
    // sem a fonte, cada tela mantém o visual atual.

    /** Span de fonte próprio: TypefaceSpan(Typeface) só existe na API 28 e o minSdk é 24. */
    private class FluentTypefaceSpan(private val face: Typeface) :
        android.text.style.MetricAffectingSpan() {
        override fun updateDrawState(textPaint: android.text.TextPaint) {
            textPaint.typeface = face
        }

        override fun updateMeasureState(textPaint: android.text.TextPaint) {
            textPaint.typeface = face
        }
    }

    /** Estilo inline ligado agora (Negrito/Itálico/Sublinhado/Tachado), se o kind for um deles. */
    private fun commandIconActive(kind: String): Boolean {
        val style = when (kind) {
            "bold" -> "Negrito"
            "italic" -> "Itálico"
            "underline" -> "Sublinhado"
            "strike" -> "Riscado"
            else -> return false
        }
        return activeInlineStyles.contains(style)
    }

    private fun isInlineStyleCommand(label: String): Boolean =
        ribbonIconKind(label) in setOf("bold", "italic", "underline", "strike")

    /** Caractere do ícone Fluent do comando; null = manter o visual atual. */
    private fun fluentCommandGlyph(label: String): String? {
        if (iconTypeface("Fluent") == null) return null
        val kind = ribbonIconKind(label)
        val code = RibbonCommandCatalog.fluentIconCode(kind, commandIconActive(kind))
            ?: return null
        return String(Character.toChars(code))
    }

    /** Ícone Fluent + texto (nome do comando), com a fonte só no ícone. */
    private fun fluentIconText(
        glyph: String,
        rest: String,
        iconScale: Float = 1f
    ): CharSequence {
        val face = iconTypeface("Fluent") ?: return rest
        return SpannableString(glyph + rest).apply {
            setSpan(
                FluentTypefaceSpan(face), 0, glyph.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            if (iconScale != 1f) {
                setSpan(
                    android.text.style.RelativeSizeSpan(iconScale),
                    0, glyph.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
    }

    /** Drawable do glifo Fluent (compound drawable / ImageView); null sem ícone. */
    private fun fluentIconDrawable(label: String, color: Int, size: Int): Drawable? {
        val glyph = fluentCommandGlyph(label) ?: return null
        val face = iconTypeface("Fluent") ?: return null
        return object : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                typeface = face
                textAlign = Paint.Align.CENTER
                textSize = size.toFloat()
            }

            override fun draw(canvas: Canvas) {
                val b = bounds
                if (b.width() <= 0 || b.height() <= 0) return
                paint.textSize = minOf(b.width(), b.height()).toFloat()
                val metrics = paint.fontMetrics
                canvas.drawText(
                    glyph,
                    b.exactCenterX(),
                    b.exactCenterY() - (metrics.ascent + metrics.descent) / 2f,
                    paint
                )
            }

            override fun getIntrinsicWidth(): Int = size
            override fun getIntrinsicHeight(): Int = size
            override fun setAlpha(alpha: Int) { paint.alpha = alpha }
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
                paint.colorFilter = colorFilter
            }
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
        }
    }

    /** Botão só de ícone (desfazer/refazer): glifo Fluent ou o símbolo atual. */
    private fun applyFluentGlyphOnly(button: Button, label: String, fallback: String) {
        val glyph = fluentCommandGlyph(label)
        val face = if (glyph != null) iconTypeface("Fluent") else null
        if (glyph == null || face == null) {
            button.text = fallback
            return
        }
        button.text = glyph
        button.typeface = face
        if (button.contentDescription.isNullOrBlank()) {
            button.contentDescription = label
        }
    }

    /** Ícone Fluent à esquerda do botão, mantendo texto e clique como estão. */
    private fun applyFluentCommandIcon(button: Button, label: String, color: Int, sizeDp: Int = 18) {
        val drawable = fluentIconDrawable(label, color, dp(sizeDp)) ?: return
        button.setCompoundDrawablesWithIntrinsicBounds(drawable, null, null, null)
        button.compoundDrawablePadding = dp(4)
        if (button.contentDescription.isNullOrBlank()) {
            button.contentDescription = label
        }
    }

    private fun ribbonIconDrawable(label: String, color: Int, size: Int = dp(22)): Drawable {
        val kind = ribbonIconKind(label)
        // Fluent primeiro; o desenho vetorial abaixo é o fallback.
        fluentIconDrawable(label, color, size)?.let { return it }
        return object : Drawable() {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = 1.9f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
            private val path = Path()
            override fun draw(canvas: Canvas) {
                val bounds = bounds
                // 1,6 unidades da grade de 24: o canvas.scale abaixo torna o
                // traço proporcional ao tamanho do desenho em px de tela.
                p.strokeWidth = 1.6f
                val save = canvas.save()
                canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
                canvas.scale(bounds.width()/24f, bounds.height()/24f)
                fun l(x:Float,y:Float,x2:Float,y2:Float)=canvas.drawLine(x,y,x2,y2,p)
                fun r(x:Float,y:Float,x2:Float,y2:Float)=canvas.drawRoundRect(x,y,x2,y2,1.5f,1.5f,p)
                fun c(x:Float,y:Float,rad:Float)=canvas.drawCircle(x,y,rad,p)
                fun t(value:String,x:Float,y:Float,sz:Float=16f){fill.textSize=sz;fill.typeface=Typeface.DEFAULT_BOLD;canvas.drawText(value,x,y,fill)}
                when(kind) {
                    "unknown" -> { c(12f,12f,9f); t("?",7f,18f,17f) }
                    "move_line_up" -> { l(4f,7f,20f,7f);l(4f,13f,20f,13f);l(4f,19f,15f,19f);l(12f,5f,16f,1f);l(16f,1f,20f,5f);l(16f,1f,16f,9f) }
                    "move_line_down" -> { l(4f,5f,20f,5f);l(4f,11f,20f,11f);l(4f,17f,15f,17f);l(12f,15f,16f,19f);l(16f,19f,20f,15f);l(16f,11f,16f,19f) }
                    "title_case" -> { t("Aa",1f,17f,15f);l(3f,20f,21f,20f) }
                    "case_invert" -> { t("aA",1f,17f,15f);l(4f,20f,20f,20f) }
                    "text_color" -> { t("A",3f,17f,17f);l(3f,21f,21f,21f);l(12f,18f,12f,22f) }
                    "background_color" -> { r(3f,3f,21f,18f);canvas.drawRect(4f,15f,20f,20f,fill) }
                    "code_inline" -> { t("<>",1f,17f,15f) }
                    "code_block" -> { r(2f,4f,22f,20f);t("</>",4f,16f,10f) }
                    "greeting" -> { c(8f,8f,3f);path.reset();path.moveTo(3f,20f);path.cubicTo(3f,13f,13f,13f,13f,20f);canvas.drawPath(path,p);l(16f,8f,21f,8f);l(18.5f,5.5f,18.5f,10.5f) }
                    "task_pending" -> { r(3f,4f,20f,20f);l(7f,12f,16f,12f) }
                    "task_done" -> { r(3f,4f,20f,20f);l(7f,12f,10f,15f);l(10f,15f,16f,8f) }
                    "task_progress" -> { c(12f,12f,9f);path.reset();path.moveTo(12f,3f);path.lineTo(12f,12f);path.lineTo(20f,12f);canvas.drawPath(path,p) }
                    "task_cancelled" -> { r(3f,4f,20f,20f);l(7f,8f,16f,16f);l(16f,8f,7f,16f) }
                    "task_deferred" -> { r(3f,4f,20f,20f);c(12f,12f,5f);l(12f,12f,12f,8f);l(12f,12f,15f,14f) }
                    "task_important" -> { r(3f,4f,20f,20f);l(12f,7f,12f,14f);c(12f,17f,0.8f) }
                    "task_question" -> { r(3f,4f,20f,20f);t("?",8f,16f,11f) }
                    "outdent" -> { l(10f,5f,21f,5f);l(10f,12f,21f,12f);l(10f,19f,21f,19f);l(7f,9f,3f,12f);l(3f,12f,7f,15f) }
                    "justify" -> { for(y in 5..20 step 5) l(3f,y.toFloat(),21f,y.toFloat()) }
                    "line_break" -> { l(3f,5f,3f,17f);l(3f,17f,18f,17f);l(14f,13f,18f,17f);l(14f,21f,18f,17f) }
                    "toggle" -> { l(5f,5f,19f,5f);l(5f,12f,19f,12f);l(5f,19f,19f,19f);path.reset();path.moveTo(3f,9f);path.lineTo(8f,12f);path.lineTo(3f,15f);canvas.drawPath(path,p) }
                    "columns" -> { r(3f,3f,10f,21f);r(14f,3f,21f,21f) }
                    "callout" -> { r(3f,3f,21f,21f);t("!",9f,17f,14f) }
                    "selection_count" -> { r(3f,3f,21f,21f);t("1",8f,17f,13f) }
                    "spellcheck" -> { t("Ab",1f,16f,13f);l(5f,20f,9f,23f);l(9f,23f,20f,17f) }
                    "suggestions" -> { c(12f,10f,6f);l(12f,2f,12f,4f);l(5f,17f,19f,17f);l(8f,21f,16f,21f) }
                    "dictionary" -> { r(3f,3f,21f,21f);l(8f,3f,8f,21f);l(12f,8f,18f,8f);l(12f,13f,18f,13f) }
                    "cursor_left" -> { l(20f,12f,4f,12f);l(10f,6f,4f,12f);l(4f,12f,10f,18f) }
                    "cursor_right" -> { l(4f,12f,20f,12f);l(14f,6f,20f,12f);l(20f,12f,14f,18f) }
                    "cursor_up" -> { l(12f,20f,12f,4f);l(6f,10f,12f,4f);l(12f,4f,18f,10f) }
                    "cursor_down" -> { l(12f,4f,12f,20f);l(6f,14f,12f,20f);l(12f,20f,18f,14f) }
                    "line_start" -> { l(5f,4f,5f,20f);l(9f,6f,21f,6f);l(9f,12f,18f,12f);l(9f,18f,21f,18f) }
                    "line_end" -> { l(19f,4f,19f,20f);l(3f,6f,15f,6f);l(6f,12f,15f,12f);l(3f,18f,15f,18f) }
                    "bookmark" -> { path.reset();path.moveTo(5f,3f);path.lineTo(19f,3f);path.lineTo(19f,21f);path.lineTo(12f,16f);path.lineTo(5f,21f);path.close();canvas.drawPath(path,p) }
                    "date" -> { r(3f,5f,21f,21f);l(3f,9f,21f,9f);t("D",8f,18f,10f) }
                    "daily_note" -> { r(3f,3f,21f,21f);t("24",5f,16f,11f) }
                    "zettel" -> { r(3f,3f,21f,21f);t("Z",8f,17f,13f) }
                    "meeting" -> { c(8f,8f,3f);c(17f,8f,3f);path.reset();path.moveTo(2f,20f);path.cubicTo(2f,13f,14f,13f,14f,20f);path.moveTo(11f,20f);path.cubicTo(11f,13f,22f,13f,22f,20f);canvas.drawPath(path,p) }
                    "hidden" -> { path.reset();path.moveTo(2f,12f);path.cubicTo(7f,4f,17f,4f,22f,12f);path.cubicTo(17f,20f,7f,20f,2f,12f);canvas.drawPath(path,p);l(4f,4f,20f,20f) }
                    "database" -> { r(3f,4f,21f,20f);l(3f,9f,21f,9f);l(3f,15f,21f,15f);l(9f,4f,9f,20f) }
                    "embed" -> { l(8f,5f,3f,12f);l(3f,12f,8f,19f);l(16f,5f,21f,12f);l(21f,12f,16f,19f) }
                    "block_id" -> { r(3f,4f,21f,20f);t("#",7f,16f,12f) }
                    "bold" -> t("B",5f,19f,19f)
                    "italic" -> { p.textSize=18f;p.typeface=Typeface.create(Typeface.DEFAULT,Typeface.ITALIC);canvas.drawText("I",9f,19f,p);p.textSize=0f }
                    "underline" -> { t("U",5f,17f);l(5f,20f,19f,20f) }
                    "strike" -> { t("S",5f,18f);l(4f,12f,20f,12f) }
                    "copy" -> { r(7f,4f,19f,17f);r(4f,8f,16f,21f) }
                    "select_all" -> { r(3f,3f,21f,21f);l(7f,7f,17f,7f);l(7f,17f,17f,17f);l(7f,7f,7f,17f);l(17f,7f,17f,17f);path.reset();path.moveTo(9f,12f);path.lineTo(11f,14f);path.lineTo(15f,10f);canvas.drawPath(path,p) }
                    "cut" -> { c(6f,17f,2.5f);c(17f,17f,2.5f);l(8f,15f,19f,5f);l(8f,5f,17f,15f) }
                    "paste" -> { r(5f,6f,19f,21f);r(9f,3f,15f,8f);l(8f,12f,16f,12f);l(8f,16f,16f,16f) }
                    "undo","redo" -> { path.reset();if(kind=="undo"){path.moveTo(8f,6f);path.lineTo(3f,6f);path.lineTo(7f,2f);path.moveTo(3f,6f);path.cubicTo(19f,3f,22f,12f,17f,20f)}else{path.moveTo(16f,6f);path.lineTo(21f,6f);path.lineTo(17f,2f);path.moveTo(21f,6f);path.cubicTo(5f,3f,2f,12f,7f,20f)};canvas.drawPath(path,p) }
                    "list","numbered","check" -> { for(i in 0..2){val y=5f+i*7f;if(kind=="numbered")t((i+1).toString(),2f,y+5f,8f)else if(kind=="check"){r(2f,y,7f,y+5f);l(3f,y+2f,4f,y+4f);l(4f,y+4f,6f,y+1f)}else c(4f,y+2.5f,1f);l(10f,y+2.5f,21f,y+2.5f)} }
                    "indent" -> { l(10f,5f,21f,5f);l(10f,12f,21f,12f);l(10f,19f,21f,19f);l(3f,9f,7f,12f);l(7f,12f,3f,15f) }
                    "spacing" -> { l(12f,3f,12f,21f);l(8f,7f,12f,3f);l(12f,3f,16f,7f);l(8f,17f,12f,21f);l(12f,21f,16f,17f) }
                    "font_size" -> { t("A",1f,18f,16f);l(19f,4f,19f,20f);l(16f,7f,19f,4f);l(19f,4f,22f,7f);l(16f,17f,19f,20f);l(19f,20f,22f,17f) }
                    "quote" -> t("“ ”",1f,18f,15f)
                    "center","left","right","justify" -> { for(i in 0..3){val w=if(kind=="justify")18f else listOf(18f,13f,16f,10f)[i];val x=when(kind){"center"->(24f-w)/2f;"right"->24f-w;else->3f};l(x,5f+i*5f,x+w,5f+i*5f)} }
                    "font","upper","lower" -> { t(if(kind=="upper")"AA" else if(kind=="lower")"aa" else "A",2f,18f,if(kind=="font")19f else 13f);if(kind=="font")l(4f,21f,19f,21f) }
                    "clear" -> { t("T",3f,18f,18f);l(15f,5f,21f,11f);l(21f,5f,15f,11f) }
                    "sup","sub" -> { t("x",3f,19f,17f);t("2",14f,if(kind=="sup")9f else 22f,9f) }
                    "highlight" -> { r(3f,5f,21f,18f);l(4f,20f,20f,20f) }
                    "code" -> { t("<",1f,17f,16f);t("/",9f,19f,13f);t(">",16f,17f,16f) }
                    "image" -> { r(2f,4f,22f,20f);path.reset();path.moveTo(4f,17f);path.lineTo(9f,11f);path.lineTo(13f,15f);path.lineTo(17f,9f);path.lineTo(21f,15f);canvas.drawPath(path,p);c(17f,8f,1.3f) }
                    "video" -> { r(2f,5f,22f,19f);path.reset();path.moveTo(9f,8f);path.lineTo(17f,12f);path.lineTo(9f,16f);path.close();canvas.drawPath(path,fill) }
                    "audio" -> { val hs=floatArrayOf(5f,11f,17f,9f,14f,6f);hs.forEachIndexed{i,h->l(3f+i*3.5f,12f-h/2,3f+i*3.5f,12f+h/2)} }
                    "attach" -> { path.reset();path.moveTo(15f,6f);path.lineTo(8f,14f);path.cubicTo(4f,18f,10f,22f,14f,18f);path.lineTo(20f,11f);path.cubicTo(24f,7f,19f,2f,15f,6f);canvas.drawPath(path,p) }
                    "link" -> { canvas.drawOval(android.graphics.RectF(2f,7f,14f,17f),p);canvas.drawOval(android.graphics.RectF(10f,7f,22f,17f),p);l(8f,12f,16f,12f) }
                    "table" -> { r(2f,4f,22f,20f);l(2f,10f,22f,10f);l(2f,15f,22f,15f);l(9f,4f,9f,20f);l(16f,4f,16f,20f) }
                    "calendar" -> { r(3f,5f,21f,21f);l(3f,9f,21f,9f);l(8f,3f,8f,7f);l(16f,3f,16f,7f);c(8f,14f,1f);c(13f,14f,1f);c(18f,14f,1f) }
                    "equation" -> { t("∑",2f,19f,19f) }
                    "symbol" -> { t("Ω",2f,19f,19f) }
                    "all" -> { r(2f,2f,10f,10f);r(14f,2f,22f,10f);r(2f,14f,10f,22f);r(14f,14f,22f,22f);l(6f,6f,6f,6f) }
                    "select_text" -> { l(5f,3f,5f,21f);l(5f,3f,19f,3f);l(5f,21f,19f,21f);l(16f,7f,21f,12f);l(21f,12f,16f,17f) }
                    "heading" -> { t("H",2f,18f,17f);l(17f,6f,17f,20f);l(17f,6f,21f,6f);l(17f,20f,21f,20f) }
                    "kanban" -> { r(2f,3f,8f,21f);r(10f,3f,16f,21f);r(18f,3f,22f,21f);l(3f,8f,7f,8f);l(11f,12f,15f,12f);l(19f,7f,21f,7f) }
                    "timeline" -> { l(4f,12f,20f,12f);c(4f,12f,2f);c(12f,12f,2f);c(20f,12f,2f);l(12f,5f,12f,19f) }
                    "note" -> { path.reset();path.moveTo(4f,2f);path.lineTo(16f,2f);path.lineTo(21f,7f);path.lineTo(21f,22f);path.lineTo(4f,22f);path.close();canvas.drawPath(path,p);l(16f,2f,16f,7f);l(16f,7f,21f,7f);l(7f,12f,18f,12f);l(7f,16f,18f,16f) }
                    "datetime" -> { r(3f,5f,21f,21f);l(3f,9f,21f,9f);l(8f,3f,8f,7f);l(16f,3f,16f,7f);c(12f,15f,4f);l(12f,15f,12f,12f);l(12f,15f,15f,17f) }
                    "diagram" -> { r(2f,3f,10f,9f);r(14f,15f,22f,21f);r(2f,15f,10f,21f);l(6f,9f,6f,12f);l(6f,12f,18f,12f);l(18f,12f,18f,15f) }
                    "tag" -> { path.reset();path.moveTo(3f,5f);path.lineTo(14f,5f);path.lineTo(22f,12f);path.lineTo(14f,20f);path.lineTo(3f,20f);path.close();canvas.drawPath(path,p);c(7f,9f,1f) }
                    "metadata" -> { t("{",1f,18f,18f);t("}",14f,18f,18f) }
                    "footnote" -> { t("T",2f,18f,17f);t("1",15f,9f,9f) }
                    "page" -> { l(3f,5f,21f,5f);l(3f,19f,21f,19f);l(12f,8f,12f,16f);l(9f,13f,12f,16f);l(15f,13f,12f,16f) }
                    "comment" -> { r(2f,3f,22f,17f);l(7f,17f,5f,21f);l(5f,21f,12f,17f);c(8f,10f,0.7f);c(12f,10f,0.7f);c(16f,10f,0.7f) }
                    "review" -> { path.reset();path.moveTo(3f,12f);path.lineTo(9f,18f);path.lineTo(21f,5f);canvas.drawPath(path,p) }
                    "voice" -> { r(8f,3f,16f,15f);path.reset();path.moveTo(5f,11f);path.cubicTo(5f,22f,19f,22f,19f,11f);canvas.drawPath(path,p);l(12f,19f,12f,22f) }
                    "translate" -> { c(12f,12f,9f);l(3f,12f,21f,12f);path.reset();path.moveTo(12f,3f);path.cubicTo(6f,8f,6f,16f,12f,21f);path.moveTo(12f,3f);path.cubicTo(18f,8f,18f,16f,12f,21f);canvas.drawPath(path,p) }
                    "edit" -> { path.reset();path.moveTo(4f,17f);path.lineTo(16f,5f);path.lineTo(20f,9f);path.lineTo(8f,21f);path.lineTo(3f,22f);path.close();canvas.drawPath(path,p) }
                    "ai" -> { path.reset(); path.moveTo(12f,2f); path.lineTo(14.5f,9.5f); path.lineTo(22f,12f); path.lineTo(14.5f,14.5f); path.lineTo(12f,22f); path.lineTo(9.5f,14.5f); path.lineTo(2f,12f); path.lineTo(9.5f,9.5f); path.close(); canvas.drawPath(path, fill) }
                    "history" -> { c(12f,12f,9f);l(12f,6f,12f,12f);l(12f,12f,17f,15f) }
                    "arrow_up" -> { l(12f,20f,12f,4f);l(5f,11f,12f,4f);l(12f,4f,19f,11f) }
                    "arrow_down" -> { l(12f,4f,12f,20f);l(5f,13f,12f,20f);l(12f,20f,19f,13f) }
                    "divider" -> { l(4f,5f,4f,19f);l(12f,5f,12f,19f);l(20f,5f,20f,19f) }
                    "swap" -> { l(3f,8f,20f,8f);l(16f,4f,20f,8f);l(16f,12f,20f,8f);l(21f,16f,4f,16f);l(8f,12f,4f,16f);l(8f,20f,4f,16f) }
                    "count" -> { for(i in 0..3)l(4f,5f+i*5f,20f-(i%2)*5f,5f+i*5f) }
                    "stop" -> canvas.drawRect(5f,5f,19f,19f,fill)
                    "ribbon" -> { l(4f,5f,20f,5f);l(4f,11f,20f,11f);l(7f,16f,12f,20f);l(12f,20f,17f,16f) }
                    "settings" -> { c(12f,12f,7f);c(12f,12f,2.5f);for(i in 0..7){val a=i*Math.PI/4;l((12+9*kotlin.math.cos(a)).toFloat(),(12+9*kotlin.math.sin(a)).toFloat(),(12+11*kotlin.math.cos(a)).toFloat(),(12+11*kotlin.math.sin(a)).toFloat())} }
                    "add" -> { l(12f,4f,12f,20f);l(4f,12f,20f,12f) }
                    "search" -> { c(10f,10f,6f);l(14f,14f,21f,21f) }
                    "palette" -> { c(12f,12f,9f);c(8f,8f,1f);c(15f,7f,1f);c(17f,13f,1f) }
                    "next" -> { path.reset();path.moveTo(8f,4f);path.lineTo(17f,12f);path.lineTo(8f,20f);canvas.drawPath(path,p) }
                    else -> { /* Sem ícone específico: a interface mostra apenas o nome. */ }
                }
                canvas.restoreToCount(save)
            }
            override fun setAlpha(alpha:Int){p.alpha=alpha;fill.alpha=alpha;invalidateSelf()}
            override fun setColorFilter(filter:android.graphics.ColorFilter?){p.colorFilter=filter;fill.colorFilter=filter;invalidateSelf()}
            @Deprecated("Deprecated in Java") override fun getOpacity():Int=android.graphics.PixelFormat.TRANSLUCENT
            override fun getIntrinsicWidth():Int=size
            override fun getIntrinsicHeight():Int=size
        }
    }
    // Mantém uma única geometria para a Faixa em todos os estados e categorias.
    // A área de comandos ocupa 100% do FrameLayout; o seletor é desenhado por cima.
    private fun enforceRibbonGeometry() {
        val root = inputRootView
        val rootLocation = IntArray(2)
        val toolbarLocation = IntArray(2)
        var toolbarTop = 0
        if (root != null) {
            root.getLocationOnScreen(rootLocation)
            toolsScroll.getLocationOnScreen(toolbarLocation)
            toolbarTop = (toolbarLocation[1] - rootLocation[1]).coerceAtLeast(0)
        }
        // A Faixa ocupa somente o espaço a partir do topo da barra horizontal
        // até o limite inferior original do teclado; não desloca o conteúdo para baixo.
        val preservedWindowHeight = if (ribbonExpandedHeightPx > 0) {
            (ribbonExpandedHeightPx - toolbarTop - (root?.paddingBottom ?: 0)).coerceAtLeast(dp(180))
        } else dp(258)
        if (ribbonExpanded) dropdownPanel.translationY = toolbarTop.toFloat()
        val ribbonHeaderHeight = dp(48)
        dropdownPanel.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            preservedWindowHeight,
            Gravity.TOP
        )
        ribbonBody.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (preservedWindowHeight - ribbonHeaderHeight).coerceAtLeast(dp(132))
        )
        ribbonCommandsScroll.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        dropdownGrid.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        ribbonCategoryScroll.layoutParams = FrameLayout.LayoutParams(
            dp(if (ribbonExpanded) 216 else 156), dp(220), Gravity.START or Gravity.TOP
        ).apply { topMargin = if (ribbonExpanded) dp(48) else dp(42) }
        ribbonOptionScroll.layoutParams = FrameLayout.LayoutParams(
            dp(190), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START or Gravity.TOP
        ).apply { leftMargin = dp(56) }
        ribbonCategoryScroll.visibility = if (ribbonCategoriesExpanded) View.VISIBLE else View.GONE
        ribbonOptionScroll.visibility = if (activeRibbonPicker.isNotEmpty()) View.VISIBLE else View.GONE
        ribbonCommandsScroll.visibility = View.VISIBLE
        ribbonCategoryScroll.bringToFront()
        ribbonOptionScroll.bringToFront()
        ribbonCategorySelector.bringToFront()
        ribbonPickerControls.visibility = View.GONE
    }

    // Faixa nativa com seletor de categorias recolhível.
    /** Grupos de comandos de uma categoria interna (lógica atual da Faixa, sem render). */
    private fun ribbonGroupsForCategory(categoryId: String): List<ToolGroup> {
        val selectedTab = getTabs().firstOrNull { it.id == categoryId }
        val sourceGroups = (selectedTab?.groups ?: emptyList()).toMutableList()
        // Os quatro atalhos de formatação rápida pertencem à categoria Texto,
        // não à barra horizontal principal.
        if (categoryId == "texto" && selectedTab != null && selectedTab.quickBtns.isNotEmpty()) {
            sourceGroups.add(0, ToolGroup("Formatação rápida", selectedTab.quickBtns))
        }
        // Atalhos que antes ocupavam a barra horizontal agora ficam agrupados
        // na categoria correspondente da Faixa.
        when (categoryId) {
            "texto" -> sourceGroups.add(0, ToolGroup("Transferência e área de transferência", listOf(
                "📋 Copiar" to { currentInputConnection?.performContextMenuAction(android.R.id.copy) },
                "✂ Recortar" to { currentInputConnection?.performContextMenuAction(android.R.id.cut) },
                "📥 Colar" to { currentInputConnection?.performContextMenuAction(android.R.id.paste) },
                "☑ Selecionar Tudo" to { currentInputConnection?.performContextMenuAction(android.R.id.selectAll) },
                "📋 Copiados" to { showMediaHub("Copiados") }
            )))
            "paragrafo" -> sourceGroups.add(0, ToolGroup("Organização de linhas", listOf(
                "Mover linha para cima" to { moveCurrentLine(-1) },
                "Mover linha para baixo" to { moveCurrentLine(1) }
            )))
            "revisao" -> sourceGroups.add(0, ToolGroup("Ações e assistência", listOf(
                "✎ Editar" to { showEditorPanel() },
                "↶ Desfazer" to { sendEditorShortcut(KeyEvent.KEYCODE_Z) },
                "↷ Refazer" to { sendEditorShortcut(KeyEvent.KEYCODE_Y) },
                "🎙 Voz" to { launchVoiceInput() },
                "🌐 Traduzir" to { translateCurrentText() },
                "✨ IA" to { showAiPanel() }
            )))
        }
        // Reúne também os comandos que antes ficavam no organizador da chave.
        // Cada ferramenta passa a pertencer à categoria correspondente da Faixa.
        val catalogCategories = when (categoryId) {
            "texto" -> setOf("Edição e formatação", "Edição e navegação")
            "paragrafo" -> setOf("Parágrafos e listas")
            "blocos" -> setOf("Blocos e estruturas")
            "inserir" -> setOf("Inserção e símbolos", "Símbolos e caracteres")
            "conexoes" -> setOf("Conexões e produtividade", "Produtividade e textos rápidos")
            "referencias" -> setOf("Documentos e referências")
            "revisao" -> setOf("Revisão e acessibilidade", "Inteligência artificial")
            "markdown" -> setOf("Markdown")
            else -> emptySet()
        }
        toolbarCatalogCategories().filter { it.first in catalogCategories }.forEach { (title, items) ->
            if (items.isNotEmpty()) sourceGroups.add(ToolGroup(title, items.map { it.label to it.action }))
        }
        val seenRibbonCommands = mutableSetOf<String>()
        return sourceGroups.mapNotNull { group ->
            val uniqueItems = group.items.filter { seenRibbonCommands.add(commandDedupKey(it.first)) }
            if (uniqueItems.isEmpty()) null else ToolGroup(group.title, uniqueItems)
        }
    }

    // ----- Faixa expandida estilo Word: lista por aba (só ribbonExpanded).

    private fun ribbonMergedGroups(tab: RibbonCommandCatalog.WordTab): List<ToolGroup> {
        val seen = mutableSetOf<String>()
        return tab.categoryIds.flatMap { ribbonGroupsForCategory(it) }.mapNotNull { group ->
            val items = group.items.filter { seen.add(commandDedupKey(it.first)) }
            if (items.isEmpty()) null else ToolGroup(group.title, items)
        }
    }

    private fun ribbonRichOnlyGroup(title: String): Boolean =
        title.startsWith("Família tipográfica") || title.startsWith("Espaçamento entre linhas")

    private fun ribbonCellColor(): Int = Color.parseColor(
        when (keyboardTheme) {
            "Claro", "Google" -> "#F1F3F4"
            "CinzaEscuro" -> "#2E3238"
            "Azul" -> "#1E40AF"
            "Roxo" -> "#4C1D95"
            else -> "#292C33"
        }
    )

    private fun ribbonAccentColor(): Int = Color.parseColor(
        when (keyboardTheme) {
            "Google" -> "#AECBFA"
            "Azul" -> "#38BDF8"
            "Roxo" -> "#A78BFA"
            else -> "#2563EB"
        }
    )

    private fun ribbonAccentTextColor(): Int = when (keyboardTheme) {
        "Google", "Roxo" -> Color.parseColor("#202124")
        "Azul" -> Color.parseColor("#0F172A")
        else -> Color.WHITE
    }

    /** Accent pressionado por tema (hex `*` calculados por luminância WCAG na F3). */
    private fun ribbonAccentPressedColor(): Int = Color.parseColor(
        when (keyboardTheme) {
            "Google" -> "#93C5FD"
            "CinzaEscuro" -> "#1D4ED8"
            "Azul" -> "#0EA5E9"
            "Roxo" -> "#C4B5FD"
            else -> "#1D4ED8"
        }
    )

    private fun ribbonPressedSoftColor(): Int = Color.parseColor(
        when (keyboardTheme) {
            "Claro", "Google" -> "#E8EEF7"
            "CinzaEscuro" -> "#2A2E35"
            else -> "#262A33"
        }
    )

    private fun ribbonSeparator(lineColor: Int, startMarginDp: Int = 12): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            setMargins(dp(startMarginDp), 0, dp(12), 0)
        }
        setBackgroundColor(lineColor)
    }

    private fun ribbonRowIcon(label: String, uniqueKeys: Set<String>, ink: Int): View {
        val box = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            // Word: ícone plano à esquerda, sem caixa/chip atrás.
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
        }
        if (hasUniqueRibbonIcon(label, uniqueKeys)) {
            ribbonIconDrawable(label, ink, dp(24))?.let { drawable ->
                box.addView(ImageView(this@SuperKeyboardService).apply {
                    setImageDrawable(drawable)
                    scaleType = ImageView.ScaleType.CENTER
                    contentDescription = null
                }, LinearLayout.LayoutParams(dp(24), dp(24)))
                return box
            }
        }
        // Sem ícone desenhado: marcador neutro (emoji fora do chrome).
        val glyph = "•"
        box.addView(TextView(this).apply {
            text = glyph
            textSize = 15f
            setTextColor(ink)
            gravity = Gravity.CENTER
        })
        return box
    }

    private fun ribbonListRow(
        title: String,
        iconView: View? = null,
        subtitle: String? = null,
        chevron: Boolean = false,
        enabled: Boolean = true,
        titleBold: Boolean = false,
        contentDescription: String = title,
        action: (() -> Unit)? = null
    ): LinearLayout {
        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val isCinzaEscuro = keyboardTheme == "CinzaEscuro"
        val ink = when {
            isCinzaEscuro -> Color.parseColor("#F1F3F5")
            light -> Color.parseColor("#202124")
            else -> Color.WHITE
        }
        val muted = when {
            isCinzaEscuro -> Color.parseColor("#A7AEBA")
            light -> Color.parseColor("#5F6368")
            else -> Color.parseColor("#B8BBC3")
        }
        val disabledText = when {
            isCinzaEscuro -> Color.parseColor("#9AA3AF")
            light -> Color.parseColor("#6B7280")
            else -> Color.parseColor("#8A8F98")
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(if (subtitle != null) 62 else 56)
            setPadding(dp(16), dp(8), dp(12), dp(8))
            isClickable = enabled && action != null
            isFocusable = false
            alpha = 1f
            if (enabled && action != null) {
                setOnClickListener { action() }
                // Pressionado sutil: inset horizontal que não come a altura de toque.
                background = android.graphics.drawable.StateListDrawable().apply {
                    addState(
                        intArrayOf(android.R.attr.state_pressed),
                        GradientDrawable().apply {
                            setColor(ribbonPressedSoftColor())
                        }
                    )
                    addState(
                        intArrayOf(),
                        GradientDrawable().apply {
                            setColor(Color.TRANSPARENT)
                        }
                    )
                }
            }
            this.contentDescription = if (enabled) contentDescription
                else "$contentDescription indisponível neste aplicativo"
        }
        if (iconView != null) row.addView(iconView)
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = if (iconView != null) dp(14) else 0
            }
        }
        texts.addView(TextView(this).apply {
            text = title
            textSize = 16f
            if (titleBold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (enabled) ink else disabledText)
        })
        if (subtitle != null) {
            texts.addView(TextView(this@SuperKeyboardService).apply {
                text = subtitle
                textSize = 11f
                setTextColor(disabledText)
            })
        }
        row.addView(texts)
        if (chevron) {
            row.addView(TextView(this).apply {
                text = "›"
                textSize = 18f
                setTextColor(muted)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
        }
        return row
    }

    /** Comando atribuível resolvido em runtime a partir dos grupos atuais da Faixa. */
    private data class AssignableCommand(
        val id: String,
        val label: String,
        val group: String,
        val categoryId: String,
        val glyph: String,
        val action: () -> Unit
    )

    /**
     * Registro id→ação derivado na hora de `ribbonGroupsForCategory` (sem tabela
     * paralela de lambdas): item não encontrado = comando não atribuído agora.
     */
    private var cachedAssignableCommands: List<AssignableCommand>? = null

    private fun currentAssignableCommands(): List<AssignableCommand> {
        cachedAssignableCommands?.let { return it }
        val byId = linkedMapOf<String, AssignableCommand>()
        for (categoryId in listOf("texto", "paragrafo", "blocos", "inserir", "conexoes", "markdown", "referencias", "revisao")) {
            for (group in ribbonGroupsForCategory(categoryId)) {
                for ((label, action) in group.items) {
                    val id = RibbonCommandCatalog.commandId(categoryId, group.title, label)
                    if (id !in byId) {
                        byId[id] = AssignableCommand(
                            id = id,
                            label = label,
                            group = group.title.replace(" ▾", "").trim(),
                            categoryId = categoryId,
                            glyph = RibbonCommandCatalog.shortGlyphFor(label),
                            action = action
                        )
                    }
                }
            }
        }
        return byId.values.toList().also { cachedAssignableCommands = it }
    }

    /** Executa comando atribuído pelo mesmo runner protegido da Faixa Word. */
    private fun executeAssignableCommand(id: String) {
        val command = currentAssignableCommands().firstOrNull { it.id == id }
        if (command == null) {
            Toast.makeText(this, "Comando indisponível no momento", Toast.LENGTH_SHORT).show()
            return
        }
        runExpandedRibbonAction(command.action)
    }

    private fun runExpandedRibbonAction(action: () -> Unit) {
        val titleBefore = dropdownTitle.text?.toString().orEmpty()
        val firstChildBefore = dropdownGrid.getChildAt(0)
        val childCountBefore = dropdownGrid.childCount
        try {
            action()
        } catch (error: Throwable) {
            // Nunca derrubar o teclado/painel por um toque: motivo visível.
            Toast.makeText(
                this,
                "Não foi possível executar: ${error.message ?: error.javaClass.simpleName}",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val replaced = RibbonCommandCatalog.replacedDropdownContent(
            titleBefore,
            dropdownTitle.text?.toString().orEmpty(),
            firstChildBefore,
            dropdownGrid.getChildAt(0),
            childCountBefore,
            dropdownGrid.childCount
        )
        if (!replaced && ribbonExpanded) renderExpandedRibbonPage()
    }

    private fun renderExpandedSubpanel(
        tab: RibbonCommandCatalog.WordTab,
        heading: String,
        sections: List<Pair<String?, List<Triple<String, () -> Unit, Boolean>>>>
    ) {
        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val muted = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#A7AEBA")
            light -> Color.parseColor("#5F6368")
            else -> Color.parseColor("#B8BBC3")
        }
        val line = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#363C44")
            light -> Color.parseColor("#DADCE0")
            else -> Color.parseColor("#41444D")
        }
        dropdownGrid.addView(ribbonListRow(
            title = "‹ ${tab.label}",
            titleBold = true,
            contentDescription = "Voltar para ${tab.label}"
        ) {
            expandedRibbonSubpanel = null
            renderExpandedRibbonPage()
        })
        dropdownGrid.addView(ribbonSeparator(line))
        dropdownGrid.addView(TextView(this).apply {
            text = heading
            setTextColor(muted)
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(12), dp(10), dp(12), dp(4))
        })
        sections.forEach { (sectionTitle, items) ->
            if (sectionTitle != null) {
                dropdownGrid.addView(TextView(this@SuperKeyboardService).apply {
                    text = sectionTitle
                    setTextColor(muted)
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    letterSpacing = 0.04f
                    setPadding(dp(12), dp(10), dp(12), dp(4))
                })
            }
            val uniqueKeys = uniqueRibbonIconKeys(items.map { it.first })
            items.forEach { (label, action, disabled) ->
                val icon = ribbonRowIcon(label, uniqueKeys, if (light) Color.parseColor("#202124") else Color.WHITE)
                val cleanTitle = label.dropWhile { !it.isLetterOrDigit() }.trim().ifBlank { label }
                dropdownGrid.addView(ribbonListRow(
                    title = cleanTitle,
                    iconView = icon,
                    subtitle = if (disabled) "Requer editor rico" else null,
                    enabled = !disabled,
                    contentDescription = label
                ) { runExpandedRibbonAction(action) })
                dropdownGrid.addView(ribbonSeparator(line, 54))
            }
        }
    }

    private fun renderExpandedRibbonPage() {
        val tab = RibbonCommandCatalog.wordTabForCategory(activeRibbonCategory)
        val groups = ribbonMergedGroups(tab)
        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val ink = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#F1F3F5")
            light -> Color.parseColor("#202124")
            else -> Color.WHITE
        }
        val muted = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#A7AEBA")
            light -> Color.parseColor("#5F6368")
            else -> Color.parseColor("#B8BBC3")
        }
        val line = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#363C44")
            light -> Color.parseColor("#DADCE0")
            else -> Color.parseColor("#41444D")
        }
        dropdownGrid.removeAllViews()

        fun groupByPrefix(prefix: String): ToolGroup? = groups.firstOrNull { it.title.startsWith(prefix) }
        fun itemsTriples(groupTitles: List<String>): List<Triple<String, () -> Unit, Boolean>> =
            groupTitles.flatMap { prefix ->
                val group = groupByPrefix(prefix) ?: return@flatMap emptyList()
                val disabled = ribbonRichOnlyGroup(group.title) && !richTextHost
                group.items.map { Triple(it.first, it.second, disabled) }
            }
        fun findItemOrNull(prefix: String, vararg parts: String): Pair<String, () -> Unit>? =
            groupByPrefix(prefix)?.items?.firstOrNull { item ->
                parts.any { part -> item.first.contains(part) }
            }

        when (val subpanel = expandedRibbonSubpanel) {
            null -> {
                if (tab.id == "inicio") {
                    // Fonte + tamanho (56dp): estilo Unicode ativo ou padrão; último tamanho escolhido.
                    val lastSize = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                        .getInt("ribbon_last_size_pt_v1", 12)
                    val fontName = activeFontStyleName.ifBlank { "Padrão do sistema" }
                    // Word: linha plana fonte à esquerda, tamanho à direita.
                    val fontRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(16), dp(4), dp(16), dp(4))
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(56)
                        )
                    }
                    fontRow.addView(TextView(this).apply {
                        text = fontName
                        textSize = 16f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(ink)
                        contentDescription = "Fonte atual: $fontName. Trocar fonte"
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                        setOnClickListener { showRibbonPickerPanel("fontes") }
                    })
                    fontRow.addView(TextView(this@SuperKeyboardService).apply {
                        text = "$lastSize"
                        textSize = 16f
                        gravity = Gravity.CENTER
                        val enabled = richTextHost
                        setTextColor(
                            when {
                                enabled -> ink
                                keyboardTheme == "CinzaEscuro" -> Color.parseColor("#9AA3AF")
                                light -> Color.parseColor("#6B7280")
                                else -> Color.parseColor("#8A8F98")
                            }
                        )
                        background = null
                        contentDescription = if (enabled) {
                            "Tamanho da fonte: último escolhido, $lastSize pt. Trocar tamanho"
                        } else {
                            "Tamanho da fonte: último escolhido, $lastSize pt. Indisponível neste aplicativo"
                        }
                        alpha = 1f
                        layoutParams = LinearLayout.LayoutParams(dp(56), dp(48))
                        if (enabled) setOnClickListener { showRibbonPickerPanel("tamanho") }
                    })
                    dropdownGrid.addView(fontRow)
                    if (!richTextHost) {
                        dropdownGrid.addView(TextView(this@SuperKeyboardService).apply {
                            text = "Só muda em apps com formatação rica"
                            textSize = 11f
                            setTextColor(Color.parseColor(if (light) "#6B7280" else "#8A8F98"))
                            setPadding(dp(16), 0, dp(16), dp(6))
                        })
                    }
                    dropdownGrid.addView(ribbonSeparator(line))

                    // Negrito / Itálico / Sublinhado / Tachado (estado real: activeInlineStyles).
                    // Word: 4 células planas largura toda, divisórias finas.
                    val formatRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(56)
                        )
                    }
                    val formatCells = listOf(
                        Triple("N", "Negrito", Typeface.BOLD),
                        Triple("I", "Itálico", Typeface.BOLD_ITALIC),
                        Triple("S", "Sublinhado", Typeface.BOLD),
                        Triple("S", "Riscado", Typeface.BOLD)
                    )
                    formatCells.forEach { (glyph, style, faceStyle) ->
                        val extraFlags = when (style) {
                            "Sublinhado" -> Paint.UNDERLINE_TEXT_FLAG
                            "Riscado" -> Paint.STRIKE_THRU_TEXT_FLAG
                            else -> 0
                        }
                        val active = activeInlineStyles.contains(style)
                        val cellLabel = if (style == "Riscado") "Tachado" else style
                        // Ícone Fluent: regular desligado, filled ligado
                        // (fallback: letra N/I/S/S como antes).
                        val fluentGlyph = fluentCommandGlyph(cellLabel)
                        val fluentFace = if (fluentGlyph != null) iconTypeface("Fluent") else null
                        formatRow.addView(TextView(this@SuperKeyboardService).apply {
                            text = fluentGlyph ?: glyph
                            textSize = 20f
                            typeface = fluentFace ?: Typeface.create(Typeface.DEFAULT, faceStyle)
                            if (fluentGlyph == null && extraFlags != 0) paintFlags = paintFlags or extraFlags
                            gravity = Gravity.CENTER
                            setTextColor(ink)
                            contentDescription = if (active) "$cellLabel ligado" else "$cellLabel desligado"
                            background = android.graphics.drawable.StateListDrawable().apply {
                                val pressedColor = if (active) ribbonAccentPressedColor() else ribbonPressedSoftColor()
                                addState(
                                    intArrayOf(android.R.attr.state_pressed),
                                    GradientDrawable().apply { setColor(pressedColor) }
                                )
                                addState(
                                    intArrayOf(),
                                    GradientDrawable().apply {
                                        // Ativo: fundo mais claro (Word), ícone filled.
                                        setColor(if (active) ribbonPressedSoftColor() else Color.TRANSPARENT)
                                    }
                                )
                            }
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                            setOnClickListener {
                                runExpandedRibbonAction { toggleInlineStyle(style) }
                            }
                        })
                    }
                    dropdownGrid.addView(formatRow)

                    // Realce / Cor da Fonte / Limpar Formatação (handlers atuais).
                    fun cleanLabel(label: String): Pair<String, String> {
                        if (label.isEmpty()) return "•" to label
                        val cp = label.codePointAt(0)
                        return if (!Character.isLetterOrDigit(cp)) {
                            String(Character.toChars(cp)) to label.substring(Character.charCount(cp)).trim().ifBlank { label }
                        } else {
                            "•" to label
                        }
                    }
                    fun directRow(found: Pair<String, () -> Unit>?, fallbackTitle: String, fallbackAction: () -> Unit, chevron: Boolean) {
                        val label = found?.first ?: fallbackTitle
                        val action = found?.second ?: fallbackAction
                        val (icon, clean) = cleanLabel(label)
                        dropdownGrid.addView(ribbonListRow(
                            title = fallbackTitle,
                            iconView = ribbonRowIcon(label, uniqueRibbonIconKeys(listOf(label)), ink),
                            chevron = chevron,
                            contentDescription = label
                        ) { runExpandedRibbonAction(action) })
                        if (icon.isEmpty()) Unit
                    }
                    directRow(findItemOrNull("Cor", "Cor de fundo"), "Realce", { showTextColorPicker("background_color") }, chevron = true)
                    dropdownGrid.addView(ribbonSeparator(line))
                    directRow(findItemOrNull("Cor", "Cor de letra"), "Cor da Fonte", { showTextColorPicker("text_color") }, chevron = true)
                    dropdownGrid.addView(ribbonSeparator(line))
                    directRow(findItemOrNull("Estilos do texto", "Limpar estilo"), "Limpar Formatação", { sendRichTextCommand("clear") { transformSel { stripUnicodeStyles(it) } } }, chevron = false)

                    dropdownGrid.addView(ribbonSeparator(line))
                    dropdownGrid.addView(ribbonListRow(
                        title = "Mais Formatação", chevron = true, contentDescription = "Mais Formatação"
                    ) { expandedRibbonSubpanel = "mais-formatacao"; renderExpandedRibbonPage() })
                    dropdownGrid.addView(ribbonListRow(
                        title = "Marcadores", chevron = true, contentDescription = "Marcadores"
                    ) { expandedRibbonSubpanel = "marcadores"; renderExpandedRibbonPage() })
                    dropdownGrid.addView(ribbonSeparator(line))
                    dropdownGrid.addView(ribbonListRow(
                        title = "Numeração", chevron = true, contentDescription = "Numeração"
                    ) { expandedRibbonSubpanel = "numeracao"; renderExpandedRibbonPage() })

                    // Segmentado de recuo (2 células reais) e alinhamento (3, sem justificar).
                    fun segmentedRow(cells: List<Triple<String, String, () -> Unit>>) {
                        val container = LinearLayout(this@SuperKeyboardService).apply {
                            orientation = LinearLayout.HORIZONTAL
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
                            )
                        }
                        cells.forEachIndexed { index, (iconLabel, desc, action) ->
                            val cell = LinearLayout(this@SuperKeyboardService).apply {
                                gravity = Gravity.CENTER
                                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                                contentDescription = desc
                                isClickable = true
                                // Pressionado efêmero (sem pré-marca: sem readback).
                                background = android.graphics.drawable.StateListDrawable().apply {
                                    addState(
                                        intArrayOf(android.R.attr.state_pressed),
                                        GradientDrawable().apply {
                                            setColor(ribbonPressedSoftColor())
                                        }
                                    )
                                    addState(
                                        intArrayOf(),
                                        GradientDrawable().apply {
                                            setColor(Color.TRANSPARENT)
                                        }
                                    )
                                }
                                setOnClickListener { runExpandedRibbonAction(action) }
                            }
                            val drawable = ribbonIconDrawable(iconLabel, ink, dp(22))
                            if (drawable != null) {
                                cell.addView(ImageView(this@SuperKeyboardService).apply {
                                    setImageDrawable(drawable)
                                    scaleType = ImageView.ScaleType.CENTER
                                    contentDescription = null
                                }, LinearLayout.LayoutParams(dp(22), dp(22)))
                            } else {
                                cell.addView(TextView(this@SuperKeyboardService).apply {
                                    text = iconLabel
                                    textSize = 15f
                                    setTextColor(ink)
                                    gravity = Gravity.CENTER
                                })
                            }
                            container.addView(cell)
                            if (index < cells.lastIndex) {
                                container.addView(View(this@SuperKeyboardService).apply {
                                    layoutParams = LinearLayout.LayoutParams(dp(1), ViewGroup.LayoutParams.MATCH_PARENT)
                                    setBackgroundColor(line)
                                })
                            }
                        }
                        dropdownGrid.addView(container)
                    }
                    val indentGroup = groupByPrefix("Recuo & Organização")
                    val decreaseIndent = indentGroup?.items?.firstOrNull { it.first.contains("Diminuir recuo") }
                        ?: ("Diminuir recuo" to { applyParagraphCommand("outdent") { transformSel { it.lines().joinToString("\n") { line -> line.removePrefix("    ") } } } })
                    val increaseIndent = indentGroup?.items?.firstOrNull { it.first.contains("Aumentar recuo") }
                        ?: ("Aumentar recuo" to { applyParagraphCommand("indent") { commitText("    ") } })
                    segmentedRow(listOf(
                        Triple(decreaseIndent.first, "Diminuir recuo", decreaseIndent.second),
                        Triple(increaseIndent.first, "Aumentar recuo", increaseIndent.second)
                    ))
                    val alignGroup = groupByPrefix("Alinhamento")
                    fun alignItem(part: String, fallbackLabel: String, fallback: () -> Unit): Pair<String, () -> Unit> =
                        alignGroup?.items?.firstOrNull { it.first.contains(part) } ?: (fallbackLabel to fallback)
                    segmentedRow(listOf(
                        alignItem("esquerda", "Alinhar à esquerda") { applyParagraphCommand("align", "left") { applyHtmlAlignment("left") } }
                            .let { Triple(it.first, "Alinhar à esquerda", it.second) },
                        alignItem("Centralizar", "Centralizar") { applyParagraphCommand("align", "center") { applyHtmlAlignment("center") } }
                            .let { Triple(it.first, "Centralizar", it.second) },
                        alignItem("direita", "Alinhar à direita") { applyParagraphCommand("align", "right") { applyHtmlAlignment("right") } }
                            .let { Triple(it.first, "Alinhar à direita", it.second) },
                        Triple("Justificar", "Justificar") {
                            applyParagraphCommand("align", "justify") { applyHtmlAlignment("justify") }
                        }
                    ))

                    dropdownGrid.addView(ribbonSeparator(line))
                    dropdownGrid.addView(ribbonListRow(
                        title = "Formatação de Parágrafo", chevron = true, contentDescription = "Formatação de Parágrafo"
                    ) { expandedRibbonSubpanel = "formatacao-paragrafo"; renderExpandedRibbonPage() })
                    dropdownGrid.addView(ribbonListRow(
                        title = "Estilos", chevron = true, contentDescription = "Estilos"
                    ) { expandedRibbonSubpanel = "estilos"; renderExpandedRibbonPage() })
                    dropdownGrid.addView(ribbonListRow(
                        title = "Localizar", contentDescription = "Localizar e substituir"
                    ) { runExpandedRibbonAction { showFindReplaceDialog() } })

                    // Grupos restantes continuam alcançáveis em 1 toque (subpainel próprio).
                    val consumedPrefixes = listOf(
                        "Formatação rápida", "Estilos do texto", "Texto+", "Listas & Tarefas",
                        "Recuo & Organização", "Alinhamento", "Espaçamento entre linhas",
                        "Títulos de parágrafo", "Família tipográfica", "Cor",
                        "Organização de linhas", "Estrutura e separação"
                    )
                    val remaining = groups.filter { group -> consumedPrefixes.none { group.title.startsWith(it) } }
                    if (remaining.isNotEmpty()) {
                        dropdownGrid.addView(ribbonSeparator(line))
                        remaining.forEach { group ->
                            val disabled = ribbonRichOnlyGroup(group.title) && !richTextHost
                            dropdownGrid.addView(ribbonListRow(
                                title = group.title.replace(" ▾", ""),
                                iconView = ribbonRowIcon(group.title, emptySet(), ink),
                                subtitle = if (disabled) "Requer editor rico" else null,
                                chevron = true,
                                enabled = !disabled,
                                contentDescription = group.title.replace(" ▾", "")
                            ) { expandedRibbonSubpanel = group.title; renderExpandedRibbonPage() })
                        }
                    }
                } else {
                    // Demais abas: uma linha por grupo atual.
                    groups.forEach { group ->
                        val disabled = ribbonRichOnlyGroup(group.title) && !richTextHost
                        dropdownGrid.addView(ribbonListRow(
                            title = group.title.replace(" ▾", ""),
                            iconView = ribbonRowIcon(group.title, emptySet(), ink),
                            subtitle = if (disabled) "Requer editor rico" else null,
                            chevron = true,
                            enabled = !disabled,
                            contentDescription = group.title.replace(" ▾", "")
                        ) { expandedRibbonSubpanel = group.title; renderExpandedRibbonPage() })
                        dropdownGrid.addView(ribbonSeparator(line))
                    }
                    if (groups.isEmpty()) {
                        dropdownGrid.addView(TextView(this).apply {
                            text = "Use o modo de seleção ou navegação para ajustar a visualização do teclado."
                            setTextColor(muted)
                            textSize = 13f
                            setPadding(dp(12), dp(18), dp(12), dp(18))
                        })
                    }
                }
            }
            "marcadores" -> renderExpandedSubpanel(
                tab, "Marcadores",
                listOf(null to itemsTriples(listOf("Listas & Tarefas")).filter {
                    !it.first.contains("Numerada", ignoreCase = true)
                })
            )
            "numeracao" -> renderExpandedSubpanel(
                tab, "Numeração",
                listOf(null to itemsTriples(listOf("Listas & Tarefas")).filter {
                    it.first.contains("Numerada", ignoreCase = true) ||
                        it.first.contains("Pendente") || it.first.contains("Feita")
                })
            )
            "mais-formatacao" -> renderExpandedSubpanel(
                tab, "Mais Formatação",
                listOf(
                    "Texto+" to itemsTriples(listOf("Texto+")),
                    "Família do texto" to itemsTriples(listOf("Família tipográfica"))
                )
            )
            "formatacao-paragrafo" -> renderExpandedSubpanel(
                tab, "Formatação de Parágrafo",
                listOf(
                    "Alinhamento" to itemsTriples(listOf("Alinhamento")),
                    "Recuo e organização" to itemsTriples(listOf("Recuo & Organização", "Organização de linhas")),
                    "Espaçamento entre linhas" to itemsTriples(listOf("Espaçamento entre linhas")),
                    "Títulos de parágrafo" to itemsTriples(listOf("Títulos de parágrafo", "Estrutura e separação"))
                )
            )
            "estilos" -> renderExpandedSubpanel(
                tab, "Estilos",
                listOf(
                    "Títulos de parágrafo" to itemsTriples(listOf("Títulos de parágrafo")),
                    "Títulos e código" to itemsTriples(listOf("Títulos e código"))
                )
            )
            else -> {
                val group = groups.firstOrNull { it.title == subpanel }
                if (group == null) {
                    expandedRibbonSubpanel = null
                    renderExpandedRibbonPage()
                    return
                }
                val disabled = ribbonRichOnlyGroup(group.title) && !richTextHost
                renderExpandedSubpanel(
                    tab, group.title.replace(" ▾", ""),
                    listOf(null to group.items.map { Triple(it.first, it.second, disabled) })
                )
            }
        }

        dropdownPanel.visibility = View.VISIBLE
        enforceRibbonGeometry()
        ribbonBody.requestLayout()
        dropdownGrid.requestLayout()
        ctxScroll.visibility = View.GONE
        candidateScroll.visibility = View.GONE
        tabsScroll.visibility = View.GONE
        toolsScroll.visibility = View.INVISIBLE
        keysContainer.visibility = View.INVISIBLE
        extraToolbarRows.visibility = View.INVISIBLE
    }

    private fun openWordRibbonCategory(categoryId: String) {
        val previousWordTabId = RibbonCommandCatalog.wordTabForCategory(activeRibbonCategory).id
        activeRibbonCategory = categoryId
        if (RibbonCommandCatalog.wordTabForCategory(categoryId).id != previousWordTabId) {
            expandedRibbonSubpanel = null
        }
        activeRibbonPicker = ""
        ribbonOptionScroll.visibility = View.GONE
        ribbonPickerControls.visibility = View.GONE
        prepareDropdownHeader(false)
        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val ink = if (light) Color.parseColor("#202124") else Color.WHITE
        val muted = if (light) Color.parseColor("#5F6368") else Color.parseColor("#B8BBC3")
        val line = if (light) Color.parseColor("#DADCE0") else Color.parseColor("#41444D")
        val surface = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#24272E")
            light -> Color.WHITE
            else -> Color.parseColor("#202127")
        }
        dropdownTitle.text = ""
        dropdownGrid.removeAllViews()
        dropdownPanel.setBackgroundColor(
            if (ribbonExpanded && !light) Color.parseColor("#161616") else surface
        )
        if (ribbonExpanded) {
            dropdownPanel.setPadding(0, 0, 0, 0)
            dropdownGrid.setPadding(0, 0, 0, 0)
        } else {
            dropdownPanel.setPadding(dp(VisualSpacing.S2), dp(VisualSpacing.S1), dp(VisualSpacing.S2), dp(VisualSpacing.S1))
            dropdownGrid.setPadding(dp(VisualSpacing.S1), dp(VisualSpacing.S1), dp(VisualSpacing.S1), dp(VisualSpacing.S1))
        }
        dropdownTitle.setTextColor(ink)
        ribbonCategorySelector.text = (
            if (ribbonExpanded) RibbonCommandCatalog.wordTabLabel(activeRibbonCategory)
            else ribbonCategoryLabel(activeRibbonCategory)
            ) + if (ribbonCategoriesExpanded) " ▴" else " ▾"
        ribbonCategorySelector.contentDescription =
            (if (ribbonExpanded) "Selecionar aba: " else "Selecionar categoria: ") +
                (if (ribbonExpanded) RibbonCommandCatalog.wordTabLabel(activeRibbonCategory)
                else ribbonCategoryLabel(activeRibbonCategory))
        ribbonFontSelector.text = "Fontes ▾"
        ribbonSizeSelector.text = "Tamanho ▾"
        listOf(ribbonFontSelector, ribbonSizeSelector).forEach { selector ->
            selector.setTextColor(ink)
            selector.background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = dp(12).toFloat()
            }
        }
        ribbonCategoryScroll.visibility = if (ribbonCategoriesExpanded) View.VISIBLE else View.GONE
        ribbonOptionScroll.visibility = if (activeRibbonPicker.isNotEmpty()) View.VISIBLE else View.GONE
        ribbonCategorySelector.bringToFront()
        ribbonCommandsScroll.visibility = View.VISIBLE
        ribbonCategoryScroll.setBackgroundColor(surface)
        ribbonCategorySelector.bringToFront()
        ribbonCategorySelector.setTextColor(
            if (ribbonExpanded) ribbonCategorySelector.currentTextColor else ink
        )
        ribbonCategorySelector.background = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            cornerRadius = dp(12).toFloat()
        }
        ribbonCategoryRail.removeAllViews()
        // Expandido: menu vertical das abas estilo Word (ids internos intactos).
        // Compacto: lista interna de categorias atual, sem mudança.
        val railEntries: List<Triple<String, String, Boolean>> = if (ribbonExpanded) {
            val activeTabId = RibbonCommandCatalog.wordTabForCategory(activeRibbonCategory).id
            RibbonCommandCatalog.wordTabs.map { Triple(it.categoryIds.first(), it.label, it.id == activeTabId) }
        } else {
            listOf(
                "texto" to "Texto",
                "paragrafo" to "Parágrafo",
                "blocos" to "Blocos",
                "inserir" to "Inserir",
                "conexoes" to "Conexões",
                "markdown" to "Markdown",
                "referencias" to "Referências",
                "revisao" to "Revisão"
            ).map { Triple(it.first, it.second, it.first == activeRibbonCategory) }
        }
        railEntries.forEach { (id, label, selected) ->
            val categoryButton = makeBarBtn(
                label,
                if (ribbonExpanded) "#00000000"
                else if (selected) (if (light) "#DCE8FC" else "#29466F") else (if (light) "#F3F4F6" else "#292C33"),
                if (ribbonExpanded && selected) {
                    if (light) Color.parseColor("#185ABD") else Color.parseColor("#6CB2F5")
                } else ink
            ) {
                activeRibbonCategory = id
                ribbonCategoriesExpanded = false
                openWordRibbonCategory(id)
            }.apply {
                gravity = Gravity.CENTER_VERTICAL
                textSize = if (ribbonExpanded) 16f else 13f
                setTypeface(null, Typeface.NORMAL)
                maxLines = 1
                minHeight = dp(34)
                setPadding(dp(if (ribbonExpanded) 16 else 10), dp(2), dp(10), dp(2))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(if (ribbonExpanded) 52 else 36)
                ).apply {
                    if (!ribbonExpanded) setMargins(dp(1), dp(1), dp(1), dp(1))
                }
            }
            ribbonCategoryRail.addView(categoryButton)
        }
        val organizedGroups = ribbonGroupsForCategory(categoryId)

        // Faixa expandida: lista estilo Word (a compacta continua nos tiles).
        if (ribbonExpanded) {
            renderExpandedRibbonPage()
            return
        }

        if (organizedGroups.isEmpty()) {
            val message = when (categoryId) {
                "draw" -> "Desenho à mão livre ainda não possui ferramentas nativas implementadas."
                "layout" -> "Os controles nativos de margens, orientação e tamanho de página ainda precisam ser implementados."
                else -> "Use o modo de seleção ou navegação para ajustar a visualização do teclado."
            }
            dropdownGrid.addView(TextView(this).apply {
                text = message
                setTextColor(muted)
                textSize = 13f
                setPadding(dp(12), dp(18), dp(12), dp(18))
            })
            if (categoryId == "view") {
                dropdownGrid.addView(makeBarBtn(if (viewModeSelects) "Modo de seleção ✓" else "Modo de navegação ✓", if (light) "#E8F0FE" else "#263B61", ink) {
                    viewModeSelects = !viewModeSelects
                    openWordRibbonCategory("view")
                    renderTabs()
                })
            }
        } else {
            organizedGroups.forEach { group ->
                val heading = TextView(this).apply {
                    text = group.title.replace(" ▾", "")
                    setTextColor(if (light) Color.parseColor("#5F6368") else Color.parseColor("#B8C0CC"))
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    letterSpacing = 0.04f
                    setPadding(dp(5), dp(10), dp(5), dp(5))
                }
                dropdownGrid.addView(heading)

                // Os seletores pertencem visualmente ao grupo Estilos do texto.
                if (group.title.startsWith("Estilos do texto")) {
                    val selectorRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, 0, 0, dp(4))
                    }
                    val selectorBg = if (light) "#F1F3F4" else "#292C33"
                    val fontesButton = makeBarBtn("Aa  Fontes ▾", selectorBg, ink) {
                        toggleRibbonPicker("fontes")
                    }.apply {
                        layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                            setMargins(dp(2), 0, dp(3), 0)
                        }
                    }
                    val tamanhoButton = makeBarBtn("↕  Tamanho ▾", selectorBg, ink) {
                        toggleRibbonPicker("tamanho")
                    }.apply {
                        layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                            setMargins(dp(3), 0, dp(2), 0)
                        }
                    }
                    selectorRow.addView(fontesButton)
                    selectorRow.addView(tamanhoButton)
                    dropdownGrid.addView(selectorRow)

                    (ribbonOptionScroll.parent as? ViewGroup)?.removeView(ribbonOptionScroll)
                    ribbonOptionScroll.visibility = View.GONE
                    dropdownGrid.addView(ribbonOptionScroll, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(150)
                    ))
                }

                val uniqueIconKeys = uniqueRibbonIconKeys(group.items.map { it.first })
                group.items.chunked(4).forEach { entries ->
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    }
                    entries.forEach { (label, action) ->
                        val tile = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER
                            isClickable = true
                            isFocusable = true
                            contentDescription = label
                            tooltipText = label
                            setPadding(dp(2), dp(2), dp(2), dp(2))
                            background = GradientDrawable().apply {
                                setColor(if (light) Color.WHITE else Color.parseColor("#292D36"))
                                cornerRadius = dp(12).toFloat()
                                setStroke(dp(1), line)
                            }
                            layoutParams = LinearLayout.LayoutParams(0, dp(60), 1f).apply {
                                setMargins(dp(3), dp(3), dp(3), dp(3))
                            }
                            if (hasUniqueRibbonIcon(label, uniqueIconKeys)) {
                                addView(ImageView(this@SuperKeyboardService).apply {
                                    setImageDrawable(ribbonIconDrawable(label, ink, dp(22)))
                                    scaleType = ImageView.ScaleType.CENTER
                                    contentDescription = label
                                }, LinearLayout.LayoutParams(
                                    dp(28), dp(25)
                                ).apply { gravity = Gravity.CENTER_HORIZONTAL })
                            }
                            addView(TextView(this@SuperKeyboardService).apply {
                                text = label
                                gravity = Gravity.CENTER
                                textSize = 12f
                                maxLines = if (hasUniqueRibbonIcon(label, uniqueIconKeys)) 2 else 3
                                ellipsize = TextUtils.TruncateAt.END
                                setTextColor(ink)
                            }, LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
                            ))
                            setOnClickListener {
                                val titleBefore = dropdownTitle.text?.toString().orEmpty()
                                val firstChildBefore = dropdownGrid.getChildAt(0)
                                val childCountBefore = dropdownGrid.childCount
                                action()
                                val replacedContent = RibbonCommandCatalog.replacedDropdownContent(
                                    titleBefore,
                                    dropdownTitle.text?.toString().orEmpty(),
                                    firstChildBefore,
                                    dropdownGrid.getChildAt(0),
                                    childCountBefore,
                                    dropdownGrid.childCount
                                )
                                // Ação que abriu/substituiu um painel (IA, Copiados,
                                // Fontes...) não deve ser sobrescrita pela categoria.
                                if (!replacedContent) openWordRibbonCategory(categoryId)
                            }
                        }
                        row.addView(tile)
                    }
                    repeat(4 - entries.size) {
                        row.addView(View(this), LinearLayout.LayoutParams(0, dp(60), 1f))
                    }
                    dropdownGrid.addView(row)
                }
            }
        }
        dropdownPanel.visibility = View.VISIBLE
        // Reaplica a geometria única da Faixa após reconstruir qualquer categoria.
        // O seletor é uma sobreposição: nunca participa da medição dos comandos.
        enforceRibbonGeometry()
        ribbonBody.requestLayout()
        dropdownGrid.requestLayout()
        ctxScroll.visibility = View.GONE
        candidateScroll.visibility = View.GONE
        tabsScroll.visibility = View.GONE
        // Enquanto a Faixa está aberta, não remover as linhas do fluxo:
        // mantê-las invisíveis reserva a altura original da janela do teclado.
        toolsScroll.visibility = if (ribbonExpanded) View.INVISIBLE else View.GONE
        keysContainer.visibility = if (ribbonExpanded) View.INVISIBLE else View.GONE
        extraToolbarRows.visibility = if (ribbonExpanded) View.INVISIBLE else View.GONE
    }

    private fun renderTabs() {
        // A antiga barra de abas foi eliminada visualmente.
        // Configurações e alternância de modo agora ficam na barra principal.
        tabsScroll.visibility = View.GONE
        tabsBar.removeAllViews()
    }

    private fun toolbarCatalogCategories(): List<Pair<String, List<ToolbarActionItem>>> {
        val categories = linkedMapOf<String, MutableList<ToolbarActionItem>>()
        fun add(category: String, item: ToolbarActionItem) {
            val list = categories.getOrPut(category) { mutableListOf() }
            if (list.none { it.key == item.key }) list.add(item)
        }
        getTabs().forEach { tab ->
            val category = when (tab.id) {
                "texto" -> "Edição e formatação"
                "paragrafo" -> "Parágrafos e listas"
                "blocos" -> "Blocos e estruturas"
                "inserir" -> "Inserção e símbolos"
                "conexoes" -> "Conexões e produtividade"
                "referencias" -> "Documentos e referências"
                "revisao" -> "Revisão e acessibilidade"
                "markdown" -> "Markdown"
                else -> "Outras ferramentas"
            }
            // Atalhos rápidos ficam exclusivamente em "Comandos".
            // As categorias funcionais recebem somente os itens dos seus grupos.
            tab.groups.forEach { group ->
                group.items.forEach { (label, action) ->
                    add(category, ToolbarActionItem("tool:${group.title}:$label", label, action))
                }
            }
        }
        // Os comandos de reorganização também precisam existir no catálogo da barra
        // horizontal, não apenas nos grupos exibidos dentro da Faixa.
        add("Parágrafos e listas", ToolbarActionItem(
            "tool:Organização de linhas:Mover linha para cima",
            "Mover linha para cima",
            { moveCurrentLine(-1) }
        ))
        add("Parágrafos e listas", ToolbarActionItem(
            "tool:Organização de linhas:Mover linha para baixo",
            "Mover linha para baixo",
            { moveCurrentLine(1) }
        ))
        toolbarActionItems().filter { it.kind == "fixed" || it.kind == "ai" }.forEach { item ->
            val category = when (item.key) {
                "fixed:voice" -> "Revisão e acessibilidade"
                "fixed:translate" -> "Revisão e acessibilidade"
                "fixed:clipboard" -> "Produtividade e textos rápidos"
                "fixed:edit", "fixed:undo", "fixed:redo" -> "Edição e navegação"
                else -> "Inteligência artificial"
            }
            add(category, item)
        }
        val allCommands = getTabs().flatMap { tab ->
            tab.quickBtns.map { (label, action) ->
                ToolbarActionItem("quick:$label", label, action)
            }
        }.distinctBy { commandDedupKey(it.label) }
        val controls = toolbarActionItems()
            .filter { it.kind == "fixed" || it.kind == "ai" }
            .distinctBy { it.label.trim().lowercase(Locale("pt", "BR")) }
        // Evita que um mesmo comando apareça em duas categorias/grupos.
        // A primeira categoria funcional em que aparece é a sua categoria oficial.
        val seenLabels = (allCommands + controls).map {
            it.label.trim().lowercase(Locale("pt", "BR"))
        }.toMutableSet()
        val uniqueCategories = categories.mapNotNull { (title, items) ->
            val unique = items.filter { item ->
                seenLabels.add(commandDedupKey(item.label))
            }
            if (unique.isEmpty()) null else title to unique.toList()
        }
        val baseCategories = listOf("Comandos" to allCommands, "Controle" to controls) + uniqueCategories
        val overrides = extraToolbarObject("workshop_command_categories_v1")
        val customNames = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
            .getStringSet("workshop_custom_categories_v1", emptySet())?.filter { it.isNotBlank() }.orEmpty()
        val regrouped = linkedMapOf<String, MutableList<ToolbarActionItem>>()
        baseCategories.forEach { pair -> pair.second.forEach { item ->
            val target = overrides.optString(item.key, pair.first).ifBlank { pair.first }
            regrouped.getOrPut(target) { mutableListOf() }.add(item)
        } }
        customNames.forEach { regrouped.putIfAbsent(it, mutableListOf()) }
        val macros = runCatching {
            org.json.JSONObject(getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
                .getString("workshop_macros_v1", "{}").orEmpty())
        }.getOrDefault(org.json.JSONObject())
        val macroKeys = macros.keys()
        while (macroKeys.hasNext()) {
            val macroName = macroKeys.next()
            regrouped.getOrPut("Automação e macros") { mutableListOf() }.add(
                ToolbarActionItem("macro:" + macroName, macroName, { runWorkshopMacro(macroName) }, "macro")
            )
        }
        return regrouped.map { it.key to it.value.toList() }
    }

    private fun toolbarActionItems(): List<ToolbarActionItem> {
        val tab = getTabs().find { it.id == activeTabId } ?: return emptyList()
        val items = mutableListOf<ToolbarActionItem>()
        tab.quickBtns.forEach { (lbl, fn) ->
            items.add(ToolbarActionItem("quick:$lbl", lbl, fn))
        }
        if (viewModeSelects) {
            tab.groups.forEach { grp ->
                items.add(ToolbarActionItem("group:${grp.title}", grp.title, {
                    val isOpen = grp.title == openDropdownTitle && dropdownPanel.visibility == View.VISIBLE
                    if (isOpen) { if (ribbonExpanded) toggleRibbonExpanded() else closeDropdown() } else openDropdown(grp)
                }))
            }
        } else {
            tab.groups.forEach { grp ->
                grp.items.forEach { (lbl, fn) ->
                    items.add(ToolbarActionItem("tool:${grp.title}:$lbl", lbl, {
                        activeFormatButton = lbl
                        fn()
                        renderToolsRow()
                    }))
                }
            }
        }
        items.add(ToolbarActionItem("fixed:edit", "✎ Editar", { showEditorPanel() }, "fixed"))
        items.add(ToolbarActionItem("fixed:undo", "↶", { sendEditorShortcut(KeyEvent.KEYCODE_Z) }, "fixed"))
        items.add(ToolbarActionItem("fixed:redo", "↷", { sendEditorShortcut(KeyEvent.KEYCODE_Y) }, "fixed"))
        items.add(ToolbarActionItem("fixed:voice", "🎙 Voz", { launchVoiceInput() }, "fixed"))
        items.add(ToolbarActionItem("fixed:translate", "🌐 Traduzir", { translateCurrentText() }, "fixed"))
        items.add(ToolbarActionItem("fixed:clipboard", "📋 Copiados", { showMediaHub("Copiados") }, "fixed"))
        items.add(ToolbarActionItem("fixed:ai", "✨ IA", { showAiPanel() }, "ai"))
        return items
    }

    private fun savedToolbarOrder(items: List<ToolbarActionItem>): MutableList<String> {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val saved = prefs.getString("toolbar_order_v1", "").orEmpty()
            .split("|||").filter { it.isNotBlank() }
        val valid = items.map { it.key }.toSet()
        return (saved.filter { it in valid } + items.map { it.key }.filter { it !in saved }).toMutableList()
    }

    private var activeToolbarCategoryIndex = 0

    private fun renderToolsRow() {
        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val palette = KeyboardThemeCatalog.keyPalette(keyboardTheme)
        val surface = runCatching {
            Color.parseColor(customPaletteComponents["Barra de ferramentas"] ?: palette.first)
        }.getOrDefault(if (light) Color.parseColor("#E8EAED") else Color.parseColor("#1B1D23"))
        val labelColor = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#F1F3F5")
            light -> Color.parseColor("#202124")
            else -> Color.WHITE
        }
        val buttonBg = when {
            keyboardTheme == "CinzaEscuro" -> "#2E3238"
            light -> "#FFFFFF"
            else -> "#292C34"
        }
        val accentBg = if (light) "#DCE8FC" else "#29466F"
        // Pill compartilhado por render (pressionado / accent-suave dos globais).
        val separatorColor = Color.parseColor(
            when (keyboardTheme) {
                "Claro", "Google" -> "#DADCE0"
                "CinzaEscuro" -> "#363C44"
                else -> "#41444D"
            }
        )
        val pillPressedDrawable = GradientDrawable().apply {
            setColor(
                Color.parseColor(
                    when (keyboardTheme) {
                        "Claro" -> "#DBEAFE"
                        "Google" -> "#DCE8FC"
                        "CinzaEscuro" -> "#3A4048"
                        "Azul" -> "#1E40AF"
                        "Roxo" -> "#4C1D95"
                        else -> "#3F4756"
                    }
                )
            )
            cornerRadius = dp(VisualRadius.PILL).toFloat()
        }
        val pillAccentDrawable = GradientDrawable().apply {
            setColor(
                Color.parseColor(
                    when (keyboardTheme) {
                        "Claro", "Google" -> "#DCE8FC"
                        "Azul" -> "#1E40AF"
                        "Roxo" -> "#4C1D95"
                        else -> "#29466F"
                    }
                )
            )
            cornerRadius = dp(VisualRadius.PILL).toFloat()
        }
        val pillTransparentDrawable = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            cornerRadius = dp(VisualRadius.PILL).toFloat()
        }
        fun shortToolbarLabel(description: String): String {
            val cleaned = description.dropWhile { !it.isLetterOrDigit() }.trim()
            val known = mapOf(
                "Copiados" to "Copiados", "Voz" to "Voz", "Traduzir" to "Traduzir",
                "IA" to "IA", "Converter" to "Converter", "Faixa" to "Faixa",
                "Ajustes" to "Ajustes", "Editar" to "Editar", "Fontes" to "Fontes",
                "Tamanho da fonte" to "Tamanho", "Todos os comandos" to "Comandos"
            )
            return known[cleaned] ?: known[description] ?: cleaned.ifBlank { description }
        }

        // Viewport e altura da barra são fixos; somente o conteúdo interno rola.
        toolsScroll.layoutParams = (toolsScroll.layoutParams as? LinearLayout.LayoutParams
            ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56))).apply {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            height = dp((56 * workshopSizeValue("toolbar", "v") / 100f).toInt().coerceAtLeast(30))
        }
        toolsScroll.isFillViewport = true
        toolsRow.setBackgroundColor(surface)
        // Hairline via drawable cacheado (stroke ao redor do viewport).
        val surfaceDrawable = toolbarSurfaceDrawable ?: GradientDrawable().also { toolbarSurfaceDrawable = it }
        surfaceDrawable.setColor(surface)
        surfaceDrawable.setStroke(dp(1), separatorColor)
        toolsScroll.background = surfaceDrawable
        toolsRow.orientation = LinearLayout.HORIZONTAL
        toolsRow.gravity = Gravity.CENTER_VERTICAL
        toolsRow.clipToPadding = false
        toolsRow.clipChildren = false
        toolsRow.setPadding(dp(4), dp(4), dp(4), dp(4))
        toolsRow.removeAllViews()

        fun addAction(
            icon: String,
            description: String,
            background: String,
            width: Int = 46,
            iconAllowed: Boolean = true,
            itemKey: String? = null,
            action: () -> Unit
        ) {
            val isGlobalAccent = background == accentBg
            val button = makeBarBtn("", background) { action() }.apply {
                setTextColor(labelColor)
                textSize = 12f
                typeface = VisualType.medium()
                letterSpacing = 0.02f
                gravity = Gravity.CENTER
                val hasIcon = iconAllowed && hasSpecificRibbonIcon(description)
                // < e + ficam glifo-quadrado; "/" ganha rótulo "Comandos" (DV-01 da fatia).
                val navGlyph = when (description) {
                    "Próxima categoria de comandos" -> "<"
                    "Adicionar ferramentas" -> "+"
                    "Faixa" -> "⌄"
                    else -> null
                }
                val shortLabel = shortToolbarLabel(description)
                if (navGlyph != null) {
                    setCompoundDrawablesWithIntrinsicBounds(null, null, null, null)
                    text = navGlyph
                    textSize = 18f
                    maxLines = 1
                } else if (hasIcon) {
                    setCompoundDrawablesWithIntrinsicBounds(null, ribbonIconDrawable(description, labelColor, dp(20)), null, null)
                    compoundDrawablePadding = dp(2)
                    text = shortLabel
                    textSize = 11f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                } else {
                    setCompoundDrawablesWithIntrinsicBounds(null, null, null, null)
                    text = description
                    compoundDrawablePadding = 0
                    textSize = 11f
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                }
                includeFontPadding = false
                minWidth = 0
                minimumWidth = 0
                minHeight = 0
                minimumHeight = 0
                contentDescription = description
                tooltipText = description
                setPadding(dp(2), dp(2), dp(2), dp(2))
                val itemWidth = when {
                    navGlyph != null -> 48
                    hasIcon -> (28 + shortLabel.length * 6).coerceIn(60, 124)
                    else -> maxOf(width, (description.length * 5.5f + 18f).toInt().coerceIn(76, 136))
                }
                val itemDimensions = itemKey?.let { extraToolbarObject("toolbar_item_dimensions_v1").optJSONObject(it) }
                val itemWidthScale = WorkshopToolbarItemSizePolicy.widthPercent(itemDimensions?.optInt("width", 100) ?: 100)
                val itemHeightScale = WorkshopToolbarItemSizePolicy.heightPercent(itemDimensions?.optInt("height", 100) ?: 100)
                val finalWidth = (itemWidth * workshopSizeValue("toolbar", "h") * itemWidthScale / 10000f).toInt().coerceAtLeast(24)
                val finalHeight = (48 * workshopSizeValue("toolbar", "v") * itemHeightScale / 10000f).toInt().coerceAtLeast(36)
                layoutParams = LinearLayout.LayoutParams(dp(finalWidth), dp(finalHeight)).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
                // Sem caixa: transparente (ou accent-suave nos globais); pill só ao pressionar.
                this.background = android.graphics.drawable.StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), pillPressedDrawable)
                    addState(intArrayOf(), if (isGlobalAccent) pillAccentDrawable else pillTransparentDrawable)
                }
            }
            button.setOnClickListener { action() }
            toolsRow.addView(button)
        }

        val categories = toolbarCatalogCategories()
        if (categories.isNotEmpty()) activeToolbarCategoryIndex =
            activeToolbarCategoryIndex.coerceIn(0, categories.lastIndex)

        // Ordem solicitada: alternar categoria, comandos diretos, adicionar ferramentas.
        addAction("<", "Próxima categoria de comandos", accentBg) {
            val available = toolbarCatalogCategories()
            if (available.isNotEmpty()) {
                activeToolbarCategoryIndex = (activeToolbarCategoryIndex + 1) % available.size
                renderToolsRow()
            }
        }
        addAction("/", "Todos os comandos", buttonBg) { showAllToolbarCommands() }
        addAction("+", "Adicionar ferramentas", accentBg) { showToolbarAddPanel() }
        // Os quatro seletores de texto pertencem somente à categoria
        // "Edição e formatação". Ao alternar com "<", não se repetem nas outras barras.
        fun addColorAction(background: String, foreground: Int, description: String, type: String) {
            val button = makeBarBtn("A", background, foreground) {
                showTextColorPicker(type)
            }.apply {
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                (background as? GradientDrawable)?.cornerRadius = dp(12).toFloat()
                minWidth = 0
                minimumWidth = 0
                minHeight = dp(48)
                contentDescription = description
                tooltipText = description
                setPadding(dp(2), dp(2), dp(2), dp(2))
                layoutParams = LinearLayout.LayoutParams(dp((48 * workshopSizeValue("toolbar", "h") / 100f).toInt().coerceAtLeast(36)), dp((48 * workshopSizeValue("toolbar", "v") / 100f).toInt().coerceAtLeast(36))).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
            }
            toolsRow.addView(button)
        }
        if (categories.getOrNull(activeToolbarCategoryIndex)?.first == "Edição e formatação") {
            addAction("Aa", "Fontes", buttonBg, 54) { showRibbonPickerPanel("fontes") }
            addAction("↕", "Tamanho da fonte", buttonBg, 48) { showRibbonPickerPanel("tamanho") }
            addColorAction("#FFFFFF", Color.RED, "Cor da letra", "text_color")
            addColorAction("#E53935", Color.BLACK, "Cor de fundo do texto", "background_color")
        }

        // Mostra os comandos da categoria ativa; a faixa continua rolável horizontalmente.
        val activeItems = categories.getOrNull(activeToolbarCategoryIndex)?.second.orEmpty()
        val uniqueToolbarIconKeys = uniqueRibbonIconKeys(activeItems.map { it.label })
        activeItems.forEach { item ->
            addAction(
                item.label, item.label, buttonBg, 48,
                iconAllowed = hasUniqueRibbonIcon(item.label, uniqueToolbarIconKeys),
                itemKey = item.key
            ) {
                item.action()
                // Negrito/Itálico/etc.: redesenha p/ o ícone virar filled/regular.
                if (isInlineStyleCommand(item.label)) renderToolsRow()
            }
        }

        val defaults = linkedSetOf("ribbon", "settings")
        val visible = (getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
            .getStringSet("toolbar_main_visible_actions_v1", null)?.toSet() ?: defaults)
            .minus("organize").minus("organizer").minus("mode").minus("hide")
        if (visible.any { it in defaults }) {
            toolsRow.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(1), dp(42)).apply {
                    setMargins(dp(6), 0, dp(6), 0)
                }
                setBackgroundColor(separatorColor)
                contentDescription = null
            })
        }
        if ("ribbon" in visible) addAction("⌄", "Faixa", buttonBg) { toggleRibbonExpanded() }
        if ("convert" in visible) addAction("⇄", "Converter", buttonBg) {
            startActivity(Intent(this@SuperKeyboardService, ConverterActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if ("settings" in visible) addAction("⚙", "Ajustes", buttonBg) { showKeyboardSettings() }

        // O conteúdo interno precisa ter largura natural para permitir rolagem lateral.
        toolsRow.layoutParams = (toolsRow.layoutParams as? FrameLayout.LayoutParams
            ?: ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)).apply {
            width = ViewGroup.LayoutParams.WRAP_CONTENT
            height = ViewGroup.LayoutParams.MATCH_PARENT
        }
        extraToolbarRows.visibility = if (!ribbonExpanded && loadExtraToolbarRows().isNotEmpty()) View.VISIBLE else View.GONE
    }

    // Atalho "/" abre todos os comandos diretamente, agrupados por assunto.
    private fun showAllToolbarCommands() {
        val categories = toolbarCatalogCategories()
        val ink = pageInkColor()
        prepareDropdownHeader(true)
        dropdownTitle.text = "Todos os comandos"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        dropdownGrid.setPadding(dp(8), dp(6), dp(8), dp(24))

        val uniqueAllIconKeys = uniqueRibbonIconKeys(categories.flatMap { it.second }.map { it.label })
        categories.forEach { (category, items) ->
            if (items.isEmpty()) return@forEach
            dropdownGrid.addView(gboardSectionHeader(category))
            items.forEach { item ->
                val showIcon = hasUniqueRibbonIcon(item.label, uniqueAllIconKeys)
                val button = stylePageButton(makeBarBtn(item.label, "#00000000", ink) {
                    item.action()
                }).apply {
                    if (showIcon) {
                        setCompoundDrawablesWithIntrinsicBounds(ribbonIconDrawable(item.label, ink, dp(24)), null, null, null)
                        compoundDrawablePadding = dp(20)
                    } else {
                        setCompoundDrawablesWithIntrinsicBounds(null, null, null, null)
                        compoundDrawablePadding = 0
                    }
                    textSize = 16f
                    maxLines = 2
                    setPadding(dp(16), dp(10), dp(16), dp(10))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                dropdownGrid.addView(button)
            }
        }
        dropdownPanel.visibility = View.VISIBLE
        ribbonExpanded = false
        renderToolsRow()
    }

    // O seletor é desenhado dentro do painel nativo do teclado; não usa AlertDialog,
    // que pode não receber uma janela válida quando chamado pelo serviço de IME.
    private fun showToolbarAddPanel(categoryIndex: Int? = null) {
        val categories = toolbarCatalogCategories()
        prepareDropdownHeader(true)
        dropdownTitle.text = if (categoryIndex == null) "Adicionar ferramentas" else categories.getOrNull(categoryIndex)?.first ?: "Adicionar ferramentas"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        dropdownGrid.setPadding(dp(8), dp(6), dp(8), dp(24))

        if (categoryIndex == null) {
            dropdownGrid.addView(gboardNote("Escolha uma categoria para ver os comandos disponíveis"))
            categories.forEachIndexed { index, entry ->
                val count = entry.second.count { item -> item.key !in loadExtraToolbarRows().flatten().toSet() }
                dropdownGrid.addView(gboardPageRow(
                    0x102D9B, entry.first, "$count comandos disponíveis", chevron = true // list_24_regular
                ) {
                    showToolbarAddPanel(index)
                })
            }
        } else {
            dropdownGrid.addView(gboardPageRow(0x100495, "Categorias") { showToolbarAddPanel() }) // arrow_left_24_regular
            val items = categories.getOrNull(categoryIndex)?.second.orEmpty()
            val existing = loadExtraToolbarRows().flatten().toSet()
            val available = items.filter { it.key !in existing }
            if (available.isEmpty()) {
                dropdownGrid.addView(gboardNote("Todos os comandos desta categoria já estão na barra."))
            } else {
                available.forEach { item ->
                    val button = gboardPageRow(0x100040, item.label) { // add_24_regular
                        val rows = loadExtraToolbarRows()
                        if (rows.isEmpty()) rows.add(mutableListOf())
                        if (rows.flatten().none { it == item.key }) {
                            rows[0].add(item.key)
                            saveExtraToolbarRows(rows)
                            Toast.makeText(this, "Comando adicionado: ${item.label}", Toast.LENGTH_SHORT).show()
                            showToolbarAddPanel(categoryIndex)
                        }
                    }
                    dropdownGrid.addView(button)
                }
            }
        }
        dropdownPanel.visibility = View.VISIBLE
        ribbonExpanded = false
        renderToolsRow()
    }

    private fun loadExtraToolbarRows(): MutableList<MutableList<String>> {
        val raw = getSharedPreferences("teclado_config", Context.MODE_PRIVATE).getString("toolbar_extra_rows_v2", "[]").orEmpty()
        return runCatching {
            val data = org.json.JSONArray(raw)
            MutableList(data.length()) { i ->
                val row = data.getJSONArray(i)
                MutableList(row.length()) { j -> row.getString(j) }
            }
        }.getOrDefault(mutableListOf())
    }

    private fun saveExtraToolbarRows(rows: List<List<String>>) {
        val data = org.json.JSONArray()
        rows.forEach { values ->
            val row = org.json.JSONArray()
            values.forEach { row.put(it) }
            data.put(row)
        }
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit().putString("toolbar_extra_rows_v2", data.toString()).apply()
        renderExtraToolbarRows()
    }

    private fun extraToolbarObject(key: String): org.json.JSONObject {
        val raw = getSharedPreferences("teclado_config", Context.MODE_PRIVATE).getString(key, "{}").orEmpty()
        return runCatching { org.json.JSONObject(raw) }.getOrDefault(org.json.JSONObject())
    }

    private fun toolbarSnapshot(): String {
        val state = org.json.JSONObject()
        state.put("rows", org.json.JSONArray(getSharedPreferences("teclado_config", Context.MODE_PRIVATE).getString("toolbar_extra_rows_v2", "[]")))
        state.put("labels", extraToolbarObject("toolbar_extra_labels_v1"))
        state.put("groups", extraToolbarObject("toolbar_extra_groups_v1"))
        state.put("dimensions", extraToolbarObject("toolbar_item_dimensions_v1"))
        return state.toString()
    }

    private fun rememberToolbarChange() {
        toolbarUndoStack.add(toolbarSnapshot())
        if (toolbarUndoStack.size > 30) toolbarUndoStack.removeAt(0)
        toolbarRedoStack.clear()
    }

    private fun restoreToolbarSnapshot(value: String) {
        runCatching {
            val state = org.json.JSONObject(value)
            getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                .putString("toolbar_extra_rows_v2", state.optJSONArray("rows")?.toString() ?: "[]")
                .putString("toolbar_extra_labels_v1", state.optJSONObject("labels")?.toString() ?: "{}")
                .putString("toolbar_extra_groups_v1", state.optJSONObject("groups")?.toString() ?: "{}")
                .putString("toolbar_item_dimensions_v1", state.optJSONObject("dimensions")?.toString() ?: "{}")
                .apply()
        }
        renderExtraToolbarRows()
        if (::toolsScroll.isInitialized && ::toolsRow.isInitialized) renderToolsRow()
    }

    private fun renderExtraToolbarRows() {
        if (!::extraToolbarRows.isInitialized) return
        val rows = loadExtraToolbarRows()
        val actions = toolbarCatalogCategories().flatMap { it.second }.associateBy { it.key }
        val labels = extraToolbarObject("toolbar_extra_labels_v1")
        val groups = extraToolbarObject("toolbar_extra_groups_v1")
        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val surface = if (light) Color.parseColor("#E8EAED") else Color.parseColor("#1B1D23")
        val idle = if (light) "#FFFFFF" else "#292C34"
        val ink = if (light) Color.parseColor("#202124") else Color.WHITE
        extraToolbarRows.removeAllViews()
        extraToolbarRows.setBackgroundColor(surface)
        extraToolbarRows.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
        rows.forEach { line ->
            val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; setBackgroundColor(surface) }
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(3), dp(8), dp(3))
                setOnDragListener { _, event ->
                    if (event.action == android.view.DragEvent.ACTION_DROP) {
                        val dragged = event.localState as? String
                        if (!dragged.isNullOrBlank()) {
                            val latest = loadExtraToolbarRows()
                            val from = latest.indexOfFirst { dragged in it }
                            if (from >= 0 && rows.indexOf(line) in latest.indices) {
                                latest[from].remove(dragged)
                                latest[rows.indexOf(line)].add(dragged)
                                saveExtraToolbarRows(latest)
                            }
                        }
                    }
                    true
                }
            }
            line.forEach { key ->
                val action = actions[key] ?: return@forEach
                val group = groups.optString(key, "")
                val label = labels.optString(key, action.label)
                val display = if (group.isBlank()) label else group + " · " + label
                val scale = getSharedPreferences("teclado_config", Context.MODE_PRIVATE).getFloat("toolbar_extra_button_scale_v1", 11.5f)
                val itemDimensions = extraToolbarObject("toolbar_item_dimensions_v1").optJSONObject(key)
                val widthScale = WorkshopToolbarItemSizePolicy.widthPercent(itemDimensions?.optInt("width", 100) ?: 100)
                val heightScale = WorkshopToolbarItemSizePolicy.heightPercent(itemDimensions?.optInt("height", 100) ?: 100)
                val hasFluentIcon = fluentCommandGlyph(action.label) != null
                val baseWidth = (display.length * scale * 0.62f + 28f + if (hasFluentIcon) 24f else 0f)
                    .toInt().coerceIn(64, 184)
                val baseHeight = (34f * scale / 11.5f).toInt().coerceIn(28, 52)
                val buttonWidth = (baseWidth * widthScale / 100f).toInt().coerceIn(32, 240)
                val buttonHeight = (baseHeight * heightScale / 100f).toInt().coerceIn(24, 80)
                val button = makeBarBtn(display, idle, ink) { action.action(); renderExtraToolbarRows() }.apply {
                    // Ícone do comando (rótulo original), texto exibido intacto.
                    applyFluentCommandIcon(this, action.label, ink)
                    contentDescription = display
                    textSize = scale
                    minHeight = dp(buttonHeight)
                    layoutParams = LinearLayout.LayoutParams(dp(buttonWidth), dp(buttonHeight)).apply {
                        setMargins(dp(2), 0, dp(2), 0)
                    }
                    setOnLongClickListener {
                        val clip = android.content.ClipData.newPlainText("toolbar_key", key)
                        startDragAndDrop(clip, View.DragShadowBuilder(this), key, 0)
                    }
                    setOnDragListener { _, event ->
                        if (event.action == android.view.DragEvent.ACTION_DROP) {
                            val dragged = event.localState as? String
                            if (!dragged.isNullOrBlank() && dragged != key) {
                                val latest = loadExtraToolbarRows()
                                val from = latest.indexOfFirst { dragged in it }
                                val to = latest.indexOfFirst { key in it }
                                if (from >= 0 && to >= 0) {
                                    latest[from].remove(dragged)
                                    val target = latest[to]
                                    target.add(target.indexOf(key).coerceAtLeast(0), dragged)
                                    saveExtraToolbarRows(latest)
                                }
                            }
                        }
                        true
                    }
                }
                content.addView(button)
            }
            scroll.addView(content)
            extraToolbarRows.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun openDropdown(grp: ToolGroup) {
        prepareDropdownHeader(true)
        openDropdownTitle = grp.title
        dropdownTitle.text = grp.title.replace(" ▾", "")
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        activeRibbonPicker = ""
        ribbonOptionScroll.visibility = View.GONE

        if (grp.title.startsWith("Estilos do texto")) {
            val ink = pageInkColor()
            val buttonBg = "#00000000"
            val selectorRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(5))
            }
            selectorRow.addView(stylePageButton(makeBarBtn("Fontes ▾", buttonBg, ink) {
                toggleRibbonPicker("fontes")
            }).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                    rightMargin = dp(4)
                }
            })
            selectorRow.addView(stylePageButton(makeBarBtn("Tamanho ▾", buttonBg, ink) {
                toggleRibbonPicker("tamanho")
            }).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
            })
            dropdownGrid.addView(selectorRow)
            (ribbonOptionScroll.parent as? ViewGroup)?.removeView(ribbonOptionScroll)
            dropdownGrid.addView(ribbonOptionScroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(150)
            ))
            grp.items.forEach { (lbl, fn) ->
                dropdownGrid.addView(stylePageButton(makeBarBtn(lbl, buttonBg, ink) {
                    if (ribbonExpanded) {
                        fn()
                        openDropdown(grp)
                    } else {
                        closeDropdown()
                        fn()
                    }
                }).apply {
                    applyFluentCommandIcon(this, lbl, ink, 24)
                    compoundDrawablePadding = dp(20)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                })
            }
        } else {
            (ribbonOptionScroll.parent as? ViewGroup)?.removeView(ribbonOptionScroll)
        }

        var row: LinearLayout? = null
        if (!grp.title.startsWith("Estilos do texto")) grp.items.forEachIndexed { idx, (lbl, fn) ->
            if (idx % 3 == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(4)) }
                dropdownGrid.addView(row)
            }
            val b = stylePageButton(makeBarBtn(lbl, "#00000000", pageInkColor()) {
                if (ribbonExpanded) {
                    fn()
                    openDropdown(grp)
                } else {
                    closeDropdown()
                    fn()
                }
            }).apply {
                applyFluentCommandIcon(this, lbl, pageInkColor(), 20)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(10), dp(8), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(0, 0, dp(4), 0)
                }
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            row?.addView(b)
        }
        dropdownPanel.visibility = View.VISIBLE
        if (ribbonExpanded) {
            ctxScroll.visibility = View.GONE
            candidateScroll.visibility = View.GONE
            tabsScroll.visibility = View.GONE
            toolsScroll.visibility = View.GONE
            keysContainer.visibility = View.GONE
            extraToolbarRows.visibility = View.GONE
            // Nunca expande a janela do IME nem troca a altura fixa por peso.
            enforceRibbonGeometry()
        }
        renderToolsRow()
    }

    /**
     * Descarta a sessão do Editor de layout, limpando também as alterações
     * pendentes e o histórico — sem isso, o banner "Alterações pendentes" da
     * Oficina apontaria para uma sessão já encerrada.
     */
    private fun discardLayoutEditorSession() {
        layoutEditorActive = false
        layoutEditorHasPendingChanges = false
        layoutEditorHistory.clear()
        pendingKeyLayouts.clear()
        selectedLayoutPosition = null
        keyLayer = layoutEditorOriginalLayer
        loadCustomKeySizesFromPrefs()
        renderKeyboardKeys()
    }

    /**
     * Fluxo único de confirmação de descarte do Editor, usado pelo
     * "Voltar às configurações" e pelo ✕ do cabeçalho: com sessão ativa e
     * alterações pendentes, nada é descartado antes da confirmação.
     */
    private fun confirmDiscardLayoutEditorChanges(onDiscarded: () -> Unit) {
        if (WorkshopLayoutEditor.shouldConfirmDiscard(layoutEditorActive, layoutEditorHasPendingChanges)) {
            android.app.AlertDialog.Builder(this)
                .setTitle("Descartar alterações?")
                .setMessage("Existem mudanças que ainda não foram aplicadas. Deseja descartá-las?")
                .setNegativeButton("Continuar editando", null)
                .setPositiveButton("Descartar") { _, _ -> onDiscarded() }
                .show()
        } else {
            onDiscarded()
        }
    }

    /**
     * Fecha um subpainel aberto a partir da Faixa: no expandido, volta à lista
     * da aba atual (nunca deixa a janela em branco); no compacto, só esconde.
     */
    private fun dismissPanelOrReturnToExpandedRibbon() {
        if (ribbonExpanded) {
            openWordRibbonCategory(activeRibbonCategory)
        } else {
            dropdownPanel.visibility = View.GONE
        }
    }

    private fun closeDropdown() {
        tvDiscovery?.stop()
        tvDiscovery = null
        if (::dpHead.isInitialized) dpHead.visibility = View.VISIBLE
        dropdownPanel.setPadding(dp(3), dp(3), dp(3), dp(3))
        dropdownGrid.setPadding(dp(VisualSpacing.S1), dp(VisualSpacing.S1),
            dp(VisualSpacing.S1), dp(VisualSpacing.S1))
        if (layoutEditorActive) {
            discardLayoutEditorSession()
        }
        openDropdownTitle = ""
        settingsPageActive = false
        dropdownPanel.visibility = View.GONE
        if (!ribbonExpanded) {
            ribbonExpandedHeightPx = 0
            inputRootView?.minimumHeight = 0
            inputRootView?.layoutParams = inputRootView?.layoutParams?.apply {
                height = ViewGroup.LayoutParams.WRAP_CONTENT
            }
            dropdownPanel.layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(210),
                Gravity.TOP
            )
            ribbonBody.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            ribbonCommandsScroll.layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            dropdownGrid.layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            inputRootView?.post { alignDropdownToToolbar() }
        } else {
            // Ações internas podem fechar um submenu, mas não podem deformar a Faixa.
            enforceRibbonGeometry()
        }
        ctxScroll.visibility = if (lastHasSelection && !ribbonExpanded) View.VISIBLE else View.GONE
        tabsScroll.visibility = View.VISIBLE
        toolsScroll.visibility = if (ribbonExpanded) View.GONE else View.VISIBLE
        extraToolbarRows.visibility = if (!ribbonExpanded && loadExtraToolbarRows().isNotEmpty()) View.VISIBLE else View.GONE
        keysContainer.visibility = if (ribbonExpanded) View.GONE else View.VISIBLE
        renderToolsRow()
        updateSuggestions()
    }

    // ==================== CONVERSORES UNICODE ====================

    private fun buildFontStyles(): List<FontStyle> = listOf(
        FontStyle("Negrito", "Negrito", ::toUnicodeBold),
        FontStyle("Sans-serif", "Modernas", { mapUnicode(it, 0x1D5A0, 0x1D5BA, null) }),
        FontStyle("Sans-serif negrito", "Negrito", { mapUnicode(it, 0x1D5D4, 0x1D5EE, 0x1D7EC) }),
        FontStyle("Sans-serif itálico", "Itálico", { mapUnicode(it, 0x1D608, 0x1D622, null) }),
        FontStyle("Sans-serif negrito itálico", "Itálico", { mapUnicode(it, 0x1D63C, 0x1D656, null) }),
        FontStyle("Fraktur negrito", "Decorativas", { mapUnicode(it, 0x1D56C, 0x1D586, null) }),
        FontStyle("Duplo traço negrito", "Decorativas", { mapUnicode(it, 0x1D538, 0x1D552, 0x1D7D8) }),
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
        // Novos estilos Unicode decorativos e de composição.
        FontStyle("Letras circuladas", "Circundadas", { mapUnicode(it, 0x24B6, 0x24D0, 0x2460) }),
        FontStyle("Letras quadradas", "Circundadas", ::toSquared),
        FontStyle("Letras quadradas negativas", "Circundadas", ::toNegativeSquared),
        FontStyle("Letras circuladas negativas", "Circundadas", ::toNegativeCircled),
        FontStyle("Letras entre parênteses", "Circundadas", ::toParenthesized),
        FontStyle("Números circulados", "Circundadas", ::toCircledNumbers),
        FontStyle("Números entre parênteses", "Circundadas", ::toParenthesizedNumbers),
        FontStyle("Números em círculo negro", "Circundadas", ::toNegativeNumbers),
        FontStyle("Texto em largura completa", "Espaçadas", ::toFullWidth),
        FontStyle("Texto espaçado", "Espaçadas", ::toSpaced),
        FontStyle("Texto muito espaçado", "Espaçadas", { toSpaced(it, 2) }),
        FontStyle("Maiúsculas alternadas", "Espaçadas", ::toAlternatingCase),
        FontStyle("Texto invertido", "Invertidas", ::toUpsideDown),
        FontStyle("Texto espelhado aproximado", "Invertidas", ::toMirror),
        FontStyle("Texto com pontos", "Símbolos", { addCombining(it, '\u0307') }),
        FontStyle("Texto com til", "Símbolos", { addCombining(it, '\u0303') }),
        FontStyle("Texto com anel", "Símbolos", { addCombining(it, '\u030A') }),
        FontStyle("Texto com traço superior", "Símbolos", { addCombining(it, '\u0305') }),
        FontStyle("Texto com barras", "Símbolos", ::toSlashed),
        FontStyle("Texto glitch leve", "Símbolos", ::toGlitch),
        FontStyle("Texto em colchetes", "Símbolos", ::toBracketed),
        FontStyle("Texto em chaves", "Símbolos", ::toBraced),
        FontStyle("Texto em estrelas", "Símbolos", ::toStarred),
        FontStyle("Texto em pequenos blocos", "Símbolos", ::toBlockLetters),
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

    private fun toSquared(s: String): String = mapUnicode(s, 0x1F130, 0x1F130, null)
    private fun toNegativeSquared(s: String): String = mapUnicode(s, 0x1F170, 0x1F170, null)
    private fun toNegativeCircled(s: String): String = mapUnicode(s, 0x1F150, 0x1F150, null)
    private fun toParenthesized(s: String): String = mapUnicode(s, 0x249C, 0x249C, null)
    private fun toCircledNumbers(s: String): String {
        val out = StringBuilder()
        s.forEach { ch ->
            when (ch) {
                in '1'..'9' -> out.appendCodePoint(0x2460 + (ch - '1'))
                '0' -> out.appendCodePoint(0x24EA)
                else -> out.append(ch)
            }
        }
        return out.toString()
    }
    private fun toParenthesizedNumbers(s: String): String {
        val out = StringBuilder()
        s.forEach { ch ->
            if (ch in '1'..'9') out.appendCodePoint(0x2474 + (ch - '1')) else out.append(ch)
        }
        return out.toString()
    }
    private fun toNegativeNumbers(s: String): String {
        val out = StringBuilder()
        s.forEach { ch ->
            when (ch) { '0' -> out.appendCodePoint(0x24FF); in '1'..'9' -> out.appendCodePoint(0x24F5 + (ch - '1')); else -> out.append(ch) }
        }
        return out.toString()
    }
    private fun toFullWidth(s: String): String = s.map { ch ->
        when {
            ch == ' ' -> '　'
            ch in '!'..'~' -> (ch.code + 0xFEE0).toChar()
            else -> ch
        }
    }.joinToString("")
    private fun toSpaced(s: String, spaces: Int = 1): String =
        s.filterNot { it == '\u2009' || it == '\u200A' }.toList().joinToString("\u2009".repeat(spaces))
    private fun toAlternatingCase(s: String): String {
        var upper = true
        return s.map { ch ->
            if (ch.isLetter()) {
                val result = if (upper) ch.uppercaseChar() else ch.lowercaseChar()
                upper = !upper
                result
            } else ch
        }.joinToString("")
    }
    private fun toUpsideDown(s: String): String {
        val map = mapOf(
            'a' to "ɐ", 'b' to "q", 'c' to "ɔ", 'd' to "p", 'e' to "ǝ",
            'f' to "ɟ", 'g' to "ƃ", 'h' to "ɥ", 'i' to "ᴉ", 'j' to "ɾ",
            'k' to "ʞ", 'l' to "ן", 'm' to "ɯ", 'n' to "u", 'r' to "ɹ",
            't' to "ʇ", 'v' to "ʌ", 'w' to "ʍ", 'y' to "ʎ",
            'A' to "∀", 'B' to "𐐒", 'C' to "Ɔ", 'D' to "◖", 'E' to "Ǝ",
            'F' to "Ⅎ", 'G' to "פ", 'J' to "ſ", 'L' to "˥", 'M' to "W",
            'P' to "Ԁ", 'R' to "ᴚ", 'T' to "┴", 'U' to "∩", 'V' to "ᴧ",
            'Y' to "⅄", '1' to "Ɩ", '2' to "ᄅ", '3' to "Ɛ", '4' to "ㄣ",
            '5' to "ϛ", '6' to "9", '7' to "ㄥ", '9' to "6", '.' to "˙",
            ',' to "‘", '?' to "¿", '!' to "¡", '(' to ")", ')' to "(",
            '[' to "]", ']' to "["
        )
        return s.reversed().map { map[it] ?: it.toString() }.joinToString("")
    }
    private fun toMirror(s: String): String {
        val map = mapOf('A' to 'A','B' to 'ᗺ','C' to 'Ɔ','D' to 'ᗡ','E' to 'Ǝ','H' to 'H','I' to 'I','K' to '⋊','M' to 'M','O' to 'O','T' to 'T','U' to 'U','V' to 'V','W' to 'W','X' to 'X','Y' to 'Y','b' to 'd','d' to 'b','p' to 'q','q' to 'p')
        return s.reversed().map { map[it] ?: it }.joinToString("")
    }
    private fun toSlashed(s: String): String = addCombining(s, '\u0338')
    private fun toGlitch(s: String): String {
        val marks = listOf('\u0307','\u0334','\u0323')
        return s.mapIndexed { index, ch ->
            if (ch.isWhitespace()) ch.toString() else ch.toString() + marks[index % marks.size]
        }.joinToString("")
    }
    private fun toBracketed(s: String): String = s.map { if (it.isLetterOrDigit()) "[$it]" else it.toString() }.joinToString("")
    private fun toBraced(s: String): String = s.map { if (it.isLetterOrDigit()) "{$it}" else it.toString() }.joinToString("")
    private fun toStarred(s: String): String = s.map { if (it.isLetterOrDigit()) "✦$it" else it.toString() }.joinToString("")
    private fun toBlockLetters(s: String): String = s.map { if (it.isLetterOrDigit()) "▰$it" else it.toString() }.joinToString("")

    private fun smallCaps(value: String): String {
        val map = mapOf('a' to 'ᴀ','b' to 'ʙ','c' to 'ᴄ','d' to 'ᴅ','e' to 'ᴇ','f' to 'ғ','g' to 'ɢ','h' to 'ʜ','i' to 'ɪ','j' to 'ᴊ','k' to 'ᴋ','l' to 'ʟ','m' to 'ᴍ','n' to 'ɴ','o' to 'ᴏ','p' to 'ᴘ','q' to 'ǫ','r' to 'ʀ','s' to 's','t' to 'ᴛ','u' to 'ᴜ','v' to 'ᴠ','w' to 'ᴡ','x' to 'x','y' to 'ʏ','z' to 'ᴢ')
        return value.map { map[it.lowercaseChar()] ?: it }.joinToString("")
    }

    private fun applyMarkdownHeading(level: Int) {
        val prefix = if (level <= 0) "" else "#".repeat(level.coerceIn(1, 6)) + " "
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        if (!selected.isNullOrEmpty()) {
            val cleaned = selected.lines().joinToString("\n") { it.replace(Regex("^\\s{0,3}#{1,6}\\s*"), "") }
            val updated = if (level <= 0) cleaned else cleaned.lines().joinToString("\n") { prefix + it }
            ic.commitText(updated, 1)
        } else {
            val before = ic.getTextBeforeCursor(500, 0)?.toString().orEmpty()
            val lineStart = before.substringAfterLast('\n')
            val oldPrefix = Regex("^\\s{0,3}#{1,6}\\s*").find(lineStart)?.value
            if (oldPrefix != null) ic.deleteSurroundingText(oldPrefix.length, 0)
            if (prefix.isNotEmpty()) ic.commitText(prefix, 1)
        }
        updateSuggestions()
    }

    private fun sendRichTextCommand(
        type: String,
        value: String = "",
        fallback: (() -> Unit)? = null
    ): Boolean {
        if (!richTextHost) {
            fallback?.invoke()
            return false
        }
        val payload = Bundle().apply {
            putString(WordKeyboardBridge.KEY_TYPE, type)
            putString(WordKeyboardBridge.KEY_VALUE, value)
        }
        val handled = currentInputConnection?.performPrivateCommand(
            WordKeyboardBridge.ACTION_CMD, payload
        ) == true
        if (!handled) fallback?.invoke()
        return handled
    }

    private fun applyNativeFontFamily(family: String) {
        if (!sendRichTextCommand("font_family", family)) {
            Toast.makeText(
                this,
                "A família tipográfica nativa exige um campo de texto compatível com formatação rica.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun applyParagraphCommand(
        type: String,
        value: String = "",
        fallback: (() -> Unit)? = null
    ) {
        sendRichTextCommand(type, value, fallback)
    }

    private fun applyHtmlAlignment(alignment: String) {
        val selected = currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
        if (selected.isNotEmpty()) {
            transformSel { "<div align=\"$alignment\">\n$it\n</div>" }
        } else {
            commitText("<div align=\"$alignment\"></div>")
        }
    }

    private fun applyListFallback(prefix: String) {
        val selected = currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
        if (selected.isNotEmpty()) {
            transformSel { it.lines().joinToString("\n") { line -> prefix + line } }
        } else {
            commitText(prefix)
        }
    }

    private fun showNativeParagraphOnlyMessage() {
        Toast.makeText(
            this,
            "O espaçamento nativo depende de um editor compatível com formatação rica.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun applyRichTextSize(sizePt: Int) {
        // Último tamanho escolhido (exibido na Faixa; não é leitura do host).
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
            .putInt("ribbon_last_size_pt_v1", sizePt).apply()
        if (!sendRichTextCommand("size_pt", sizePt.toString())) {
            Toast.makeText(
                this,
                "O aplicativo atual não aceita alteração nativa do tamanho da fonte pelo teclado.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun applyTextColor(type: String, value: String) {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val key = if (type == "text_color") "last_text_color" else "last_text_background_color"
        prefs.edit().putString(key, value).apply()

        val ic = currentInputConnection
        val selected = ic?.getSelectedText(0)?.toString()
        if (!selected.isNullOrEmpty()) {
            val nativeType = if (type == "text_color") "fg_color" else "bg_color"
            if (sendRichTextCommand(nativeType, value)) return
            val styled = SpannableString(selected)
            if (value != "transparent" || type != "background_color") {
                val color = runCatching { Color.parseColor(value) }.getOrNull()
                if (color != null) {
                    val span = if (type == "text_color") ForegroundColorSpan(color) else BackgroundColorSpan(color)
                    styled.setSpan(span, 0, styled.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            ic.commitText(styled, 1)
            val payload = Bundle().apply {
                putString("type", type)
                putString("value", value)
            }
            ic.performPrivateCommand("com.wordkeyboard.ACTION_CMD", payload)
            return
        }

        Toast.makeText(
            this,
            if (value == "transparent" && type == "background_color")
                "Fundo removido para as próximas letras."
            else "Cor definida para as próximas letras.",
            Toast.LENGTH_SHORT
        ).show()
    }

    // Paleta nativa: cores básicas, pastéis, escuras, recentes, favoritas e HEX personalizado.
    private fun showTextColorPicker(type: String) {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        val isBackground = type == "background_color"
        val ink = pageInkColor()
        val muted = pageMutedColor()
        val title = if (isBackground) "Cor de fundo do texto" else "Cor da letra"
        prepareDropdownHeader(true)
        dropdownTitle.text = title
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()

        val paletteGroups = linkedMapOf(
            "Cores básicas" to listOf(
                "#000000", "#FFFFFF", "#FF0000", "#E91E63", "#9C27B0", "#673AB7",
                "#3F51B5", "#2196F3", "#03A9F4", "#009688", "#4CAF50", "#8BC34A",
                "#FFEB3B", "#FFC107", "#FF9800", "#795548", "#808080", "#BDBDBD"
            ),
            "Tons pastéis" to listOf(
                "#FFCDD2", "#F8BBD0", "#E1BEE7", "#D1C4E9", "#C5CAE9", "#BBDEFB",
                "#B3E5FC", "#B2DFDB", "#C8E6C9", "#DCEDC8", "#FFF9C4", "#FFE0B2",
                "#FFCCBC", "#D7CCC8", "#CFD8DC", "#F5F5F5"
            ),
            "Tons escuros" to listOf(
                "#B71C1C", "#880E4F", "#4A148C", "#311B92", "#1A237E", "#0D47A1",
                "#01579B", "#006064", "#004D40", "#1B5E20", "#33691E", "#827717",
                "#F57F17", "#E65100", "#BF360C", "#3E2723", "#263238", "#424242"
            )
        )

        fun addSection(label: String) {
            dropdownGrid.addView(gboardSectionHeader(label))
        }

        fun addColorList(label: String, colors: List<String>) {
            if (colors.isEmpty()) return
            addSection(label)
            colors.distinct().forEach { hex ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(56)
                    setPadding(dp(16), dp(8), dp(16), dp(8))
                    background = stateListBg(
                        normal = Color.TRANSPARENT,
                        pressed = ribbonPressedSoftColor(),
                        radiusDp = 12
                    )
                    isClickable = true
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                val swatch = View(this).apply {
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(hex))
                        cornerRadius = dp(6).toFloat()
                        setStroke(dp(1), Color.parseColor("#777777"))
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                        rightMargin = dp(20)
                    }
                }
                val labelView = TextView(this).apply {
                    text = hex
                    setTextColor(ink)
                    textSize = 16f
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val favorite = prefs.getStringSet("text_color_favorites_v1", emptySet()).orEmpty().contains(hex)
                val star = TextView(this).apply {
                    text = String(Character.toChars(0x104571)) // star_24_regular
                    iconTypeface("Fluent")?.let { typeface = it }
                    setTextColor(if (favorite) Color.parseColor("#F59E0B") else muted)
                    textSize = 22f
                    gravity = Gravity.CENTER
                    setPadding(dp(8), 0, dp(4), 0)
                    setOnClickListener {
                        val updated = prefs.getStringSet("text_color_favorites_v1", emptySet()).orEmpty().toMutableSet()
                        if (updated.contains(hex)) updated.remove(hex) else updated.add(hex)
                        prefs.edit().putStringSet("text_color_favorites_v1", updated).apply()
                        showTextColorPicker(type)
                    }
                }
                row.addView(swatch)
                row.addView(labelView)
                row.addView(star)
                row.setOnClickListener {
                    val recentKey = "text_color_recent_v1"
                    val recent = prefs.getString(recentKey, "").orEmpty().split("|").filter { it.isNotBlank() }
                        .filterNot { it == hex }
                    prefs.edit().putString(recentKey, (listOf(hex) + recent).take(12).joinToString("|")).apply()
                    applyTextColor(type, hex)
                    dismissPanelOrReturnToExpandedRibbon()
                    renderToolsRow()
                }
                row.setOnLongClickListener {
                    val updated = prefs.getStringSet("text_color_favorites_v1", emptySet()).orEmpty().toMutableSet()
                    if (updated.contains(hex)) updated.remove(hex) else updated.add(hex)
                    prefs.edit().putStringSet("text_color_favorites_v1", updated).apply()
                    showTextColorPicker(type)
                    true
                }
                dropdownGrid.addView(row)
            }
        }

        val recent = prefs.getString("text_color_recent_v1", "").orEmpty()
            .split("|").filter { it.matches(Regex("#[0-9A-Fa-f]{6}")) }
        val favorites = prefs.getStringSet("text_color_favorites_v1", emptySet()).orEmpty().toList().sorted()
        addColorList("Usadas recentemente", recent)
        addColorList("Favoritas · toque na estrela ou segure uma cor", favorites)
        paletteGroups.forEach { (name, colors) -> addColorList(name, colors) }

        if (isBackground) {
            addSection("Fundo transparente")
            dropdownGrid.addView(gboardPageRow(0x101F1D, "Sem cor de fundo") { // drop_24_regular
                applyTextColor(type, "transparent")
                dismissPanelOrReturnToExpandedRibbon()
                renderToolsRow()
            })
        }

        addSection("Cor personalizada")
        val hexInput = stylePageField(EditText(this).apply {
            hint = "#RRGGBB"
            setSingleLine(true)
        })
        dropdownGrid.addView(hexInput)
        dropdownGrid.addView(gboardPageRow(0x101120, "Aplicar cor personalizada") { // checkmark_24_regular
            val raw = hexInput.text?.toString()?.trim().orEmpty().uppercase()
            val hex = if (raw.startsWith("#")) raw else "#$raw"
            if (!hex.matches(Regex("#[0-9A-F]{6}"))) {
                Toast.makeText(this, "Digite uma cor HEX válida, por exemplo #FF0000.", Toast.LENGTH_SHORT).show()
            } else {
                val recentColors = prefs.getString("text_color_recent_v1", "").orEmpty().split("|")
                    .filter { it.isNotBlank() && it != hex }
                prefs.edit().putString("text_color_recent_v1", (listOf(hex) + recentColors).take(12).joinToString("|")).apply()
                applyTextColor(type, hex)
                dismissPanelOrReturnToExpandedRibbon()
                renderToolsRow()
            }
        })
        dropdownGrid.addView(gboardPageRow(0x101B23, "Fechar") { // dismiss_24_regular
            dismissPanelOrReturnToExpandedRibbon()
        })
        dropdownPanel.visibility = View.VISIBLE
        dropdownPanel.bringToFront()
        renderToolsRow()
    }

    // Menus verticais acessíveis tanto pela barra horizontal quanto pela Faixa.
    private fun showRibbonPickerPanel(type: String) {
        val ink = pageInkColor()
        prepareDropdownHeader(true)
        dropdownTitle.text = if (type == "fontes") "Fontes" else "Tamanho da fonte"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        dropdownGrid.addView(gboardNote(if (type == "fontes") "Escolha uma fonte" else "Escolha o tamanho", indentDp = 16))
        if (type == "fontes") {
            fontStyles.forEach { style ->
                val selected = activeFontStyleName == style.name
                val button = stylePageButton(makeBarBtn(
                    (if (selected) "✓ " else "") + style.name + " · " + style.transform("Aa"),
                    "#00000000",
                    ink
                ) {
                    activeFontStyleName = style.name
                    getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                        .putString("active_font_style", activeFontStyleName).apply()
                    fontStyleUsage[style.name] = (fontStyleUsage[style.name] ?: 0) + 1
                    getSharedPreferences("teclado_fontes", Context.MODE_PRIVATE).edit()
                        .putStringSet("usage", fontStyleUsage.map { it.key + "|" + it.value }.toSet()).apply()
                    val selectedText = currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
                    if (selectedText.isNotEmpty()) transformSel(style.transform)
                    dismissPanelOrReturnToExpandedRibbon()
                    renderToolsRow()
                }, selected = selected).apply {
                    textSize = 15f
                    maxLines = 1
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                button.setOnLongClickListener {
                    if (favoriteFontStyles.contains(style.name)) favoriteFontStyles.remove(style.name)
                    else favoriteFontStyles.add(style.name)
                    getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                        .putStringSet("font_favorites", favoriteFontStyles.toSet()).apply()
                    showRibbonPickerPanel("fontes")
                    true
                }
                dropdownGrid.addView(button)
            }
        } else {
            listOf(8, 9, 10, 11, 12, 14, 16, 18, 20, 22, 24, 28, 32, 36).forEach { size ->
                dropdownGrid.addView(gboardPageRow(0x10240E, "$size pt") { // font_increase_24_regular
                    applyRichTextSize(size)
                    dismissPanelOrReturnToExpandedRibbon()
                })
            }
        }
        dropdownGrid.addView(gboardPageRow(0x101B23, "Fechar") { // dismiss_24_regular
            dismissPanelOrReturnToExpandedRibbon()
        })
        dropdownPanel.visibility = View.VISIBLE
        dropdownPanel.bringToFront()
        renderToolsRow()
    }

    private fun showFontSizePanel(returnToLibrary: Boolean = false) {
        prepareDropdownHeader(true)
        dropdownTitle.text = "Tamanho da letra"
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        dropdownGrid.addView(gboardNote("Escolha o tamanho em pontos. A alteração nativa depende do aplicativo aceitar comandos de texto rico.", indentDp = 16))
        listOf(8, 9, 10, 11, 12, 14, 16, 18, 20, 22, 24, 28, 32, 36).chunked(3).forEach { values ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            values.forEach { size ->
                row.addView(stylePageButton(makeBarBtn("$size pt", "#00000000", pageInkColor()) { applyRichTextSize(size) }).apply {
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                        setMargins(dp(3), dp(2), dp(3), dp(2))
                    }
                })
            }
            repeat(3 - values.size) { row.addView(View(this), LinearLayout.LayoutParams(0, dp(42), 1f)) }
            dropdownGrid.addView(row)
        }
        dropdownGrid.addView(gboardPageRow(0x100495, "Voltar") { // arrow_left_24_regular
            if (returnToLibrary) showFontLibrary(activeFontCategory) else openWordRibbonCategory("texto")
        })
        dropdownPanel.visibility = View.VISIBLE
        renderToolsRow()
    }

    private fun toggleRibbonPicker(type: String) {
        // Os botões da barra horizontal devem abrir o mesmo painel flutuante
        // usado pela Faixa. O painel legado ribbonOptionScroll ficava no fluxo
        // vertical do teclado e, por isso, aparecia abaixo das teclas.
        if (activeRibbonPicker == type && dropdownPanel.visibility == View.VISIBLE) {
            activeRibbonPicker = ""
            dropdownPanel.visibility = View.GONE
            ribbonOptionScroll.visibility = View.GONE
            return
        }
        activeRibbonPicker = type
        ribbonOptionScroll.visibility = View.GONE
        showRibbonPickerPanel(type)
    }

    private fun renderRibbonPicker() {
        val ink = pageInkColor()
        val muted = pageMutedColor()
        ribbonOptionRail.removeAllViews()
        ribbonOptionScroll.setBackgroundColor(pageSurfaceColor())
        ribbonOptionRail.addView(TextView(this).apply {
            text = if (activeRibbonPicker == "fontes") "Fontes" else "Tamanho da letra"
            setTextColor(muted); textSize = 11f; setTypeface(null, Typeface.BOLD)
            setPadding(dp(8), dp(8), dp(6), dp(6))
        })

        fun addOption(label: String, selected: Boolean = false, action: () -> Unit) {
            ribbonOptionRail.addView(stylePageButton(makeBarBtn(
                (if (selected) "✓ " else "") + label,
                "#00000000",
                ink
            ) { action() }, selected = selected).apply {
                textSize = 14f; maxLines = 1
                setPadding(dp(12), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            })
        }

        if (activeRibbonPicker == "fontes") {
            // Lista única: sem categorias, abas ou subdivisões de fontes.
            fontStyles.forEach { style ->
                    val isActive = activeFontStyleName == style.name
                    val button = stylePageButton(makeBarBtn(
                        (if (isActive) "✓ " else "") + style.name + " · " + style.transform("Aa"),
                        "#00000000",
                        ink
                    ) {
                        activeFontStyleName = style.name
                        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                            .putString("active_font_style", activeFontStyleName).apply()
                        fontStyleUsage[style.name] = (fontStyleUsage[style.name] ?: 0) + 1
                        getSharedPreferences("teclado_fontes", Context.MODE_PRIVATE).edit()
                            .putStringSet("usage", fontStyleUsage.map { it.key + "|" + it.value }.toSet()).apply()
                        activeRibbonPicker = ""
                        ribbonOptionScroll.visibility = View.GONE
                    }, selected = isActive).apply {
                        textSize = 14f; maxLines = 1
                        setPadding(dp(12), dp(8), dp(8), dp(8))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    }
                    button.setOnLongClickListener {
                        if (favoriteFontStyles.contains(style.name)) favoriteFontStyles.remove(style.name)
                        else favoriteFontStyles.add(style.name)
                        getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                            .putStringSet("font_favorites", favoriteFontStyles.toSet()).apply()
                        renderRibbonPicker()
                        true
                    }
                    ribbonOptionRail.addView(button)
            }
        } else if (activeRibbonPicker == "tamanho") {
            listOf(8, 9, 10, 11, 12, 14, 16, 18, 20, 22, 24, 28, 32, 36).forEach { size ->
                addOption("$size pt") {
                    applyRichTextSize(size)
                    activeRibbonPicker = ""
                    ribbonOptionScroll.visibility = View.GONE
                    ribbonOptionScroll.visibility = View.GONE
                }
            }
        }
        ribbonOptionScroll.visibility = View.VISIBLE
        // A lista permanece no fluxo vertical do grupo "Estilos do texto".
    }

    private fun showFontLibrary(category: String = "Mais usados") {
        activeFontCategory = category
        prepareDropdownHeader(true)
        dropdownTitle.text = "Biblioteca de fontes · " + category
        dropdownTitle.textSize = 20f
        dropdownGrid.removeAllViews()
        val fontNav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
        val categoryScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; layoutParams = LinearLayout.LayoutParams(0, dp(118), 1f) }
        val categoryColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fontCategories.forEach { item ->
            val categoryButton = stylePageButton(makeBarBtn(
                if (item == category) "✓ " + item else item, "#00000000", pageInkColor()
            ) {
                showFontLibrary(item)
            }, selected = item == category).apply {
                textSize = 14f
                setPadding(dp(12), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            categoryColumn.addView(categoryButton)
        }
        categoryScroll.addView(categoryColumn)
        fontNav.addView(categoryScroll)
        fontNav.addView(stylePageButton(makeBarBtn("Tamanho", "#00000000", pageInkColor()) {
            showFontSizePanel(returnToLibrary = true)
        }).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(88), dp(118)).apply { setMargins(dp(5), 0, dp(3), 0) }
            textSize = 14f
        })
        dropdownGrid.addView(fontNav)

        if (category == "Fontes reais") {
            showOpenFontLibraryContent()
            dropdownPanel.visibility = View.VISIBLE
            renderToolsRow()
            return
        }

        val activeLabel = if (activeFontStyleName.isBlank()) "Digitação: Normal" else "Digitação: $activeFontStyleName"
        dropdownGrid.addView(gboardNote(activeLabel, indentDp = 16))
        dropdownGrid.addView(gboardPageRow(0x104B87, "Usar texto normal") { // text_case_title_24_regular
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
            dropdownGrid.addView(gboardNote("Nenhuma fonte favorita. Pressione e segure uma fonte para favoritar.", indentDp = 16))
        }
        filtered.forEach { style ->
            val isActive = activeFontStyleName == style.name
            val button = stylePageButton(makeBarBtn(
                (if (isActive) "✓ " else "") + style.name + "  " + style.transform("Aa Bb 123") +
                    (if (favoriteFontStyles.contains(style.name)) "  ·  Favorita" else ""),
                "#00000000",
                pageInkColor()
            ) {
                activeFontStyleName = style.name
                getSharedPreferences("teclado_config", Context.MODE_PRIVATE).edit()
                    .putString("active_font_style", activeFontStyleName).apply()
                fontStyleUsage[style.name] = (fontStyleUsage[style.name] ?: 0) + 1
                getSharedPreferences("teclado_fontes", Context.MODE_PRIVATE).edit()
                    .putStringSet("usage", fontStyleUsage.map { it.key + "|" + it.value }.toSet()).apply()
                showFontLibrary(category)
            }, selected = isActive).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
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
            dropdownGrid.addView(gboardPageRow(0x101120, "Aplicar ao texto selecionado", style.name) { // checkmark_24_regular
                transformSel(style.transform)
                android.widget.Toast.makeText(this@SuperKeyboardService, "Estilo aplicado ao texto selecionado", android.widget.Toast.LENGTH_SHORT).show()
            })
        }
        dropdownPanel.visibility = View.VISIBLE
        renderToolsRow()
    }

    private fun showOpenFontLibraryContent() {
        val prefs = getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
        dropdownGrid.addView(gboardSectionHeader("100 fontes exclusivas", "Arquivos TTF", indentDp = 16))
        dropdownGrid.addView(gboardNote("Coleção de 100 arquivos TTF gerados para esta biblioteca. Cada família possui uma interpretação geométrica própria e pode ser pré-visualizada aqui. Os estilos Unicode continuam disponíveis para inserir formatação em outros aplicativos."))
        val search = stylePageField(EditText(this).apply {
            hint = "Pesquisar entre 100 fontes..."
            setSingleLine(true)
        })
        dropdownGrid.addView(search)
        val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        filterRow.addView(stylePageButton(makeBarBtn(
            if (showOnlyFavoriteOpenFonts) "Todas as fontes" else "Todas ✓", "#00000000", pageInkColor()
        ) {
            showOnlyFavoriteOpenFonts = false
            showFontLibrary("Fontes reais")
        }, selected = !showOnlyFavoriteOpenFonts).apply { gravity = Gravity.CENTER })
        filterRow.addView(stylePageButton(makeBarBtn(
            if (showOnlyFavoriteOpenFonts) "Favoritas ✓" else "Favoritas", "#00000000", pageInkColor()
        ) {
            showOnlyFavoriteOpenFonts = true
            showFontLibrary("Fontes reais")
        }, selected = showOnlyFavoriteOpenFonts).apply { gravity = Gravity.CENTER })
        filterRow.addView(stylePageButton(makeBarBtn("Limpar seleção", "#00000000", pageInkColor()) {
            activeOpenFontName = ""
            activeOpenFontAsset = ""
            prefs.edit().remove("active_open_font_name").remove("active_open_font_asset").apply()
            showFontLibrary("Fontes reais")
        }).apply { gravity = Gravity.CENTER })
        dropdownGrid.addView(filterRow)
        val preview = TextView(this).apply {
            text = "ABCÇDEFGHIJKLMN\nabcdefghijklmn\n0123456789 @&!?%#"
            setTextColor(pageInkColor())
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(18), dp(16), dp(18))
            background = GradientDrawable().apply {
                setColor(pageCardColor())
                cornerRadius = dp(12).toFloat()
            }
        }
        dropdownGrid.addView(preview)
        val selected = TextView(this).apply {
            text = if (activeOpenFontName.isBlank()) "Selecione uma fonte para visualizar o arquivo tipográfico real" else "Selecionada: $activeOpenFontName · prévia TTF"
            setTextColor(pageMutedColor())
            textSize = 13f
            setPadding(dp(76), dp(8), dp(16), dp(8))
        }
        dropdownGrid.addView(selected)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        dropdownGrid.addView(results)
        fun render(query: String) {
            results.removeAllViews()
            val matches = openFontFamilies.filter { family ->
                (family.name.contains(query, ignoreCase = true) || family.category.contains(query, ignoreCase = true)) &&
                    (!showOnlyFavoriteOpenFonts || favoriteOpenFonts.contains(family.name))
            }
            matches.forEach { family ->
                val face = try {
                    Typeface.createFromAsset(assets, family.asset)
                } catch (_: Exception) {
                    null
                }
                val isSelected = activeOpenFontName == family.name
                val itemRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val button = stylePageButton(makeBarBtn(
                    (if (isSelected) "✓ " else "") + family.name + "  ·  " + family.category + "   Aa 123",
                    "#00000000",
                    pageInkColor()
                ) {
                    if (face != null) {
                        activeOpenFontName = family.name
                        activeOpenFontAsset = family.asset
                        prefs.edit().putString("active_open_font_name", family.name)
                            .putString("active_open_font_asset", family.asset).apply()
                        preview.typeface = face
                        selected.text = "Selecionada: " + family.name + " · prévia TTF real. Disponível nesta biblioteca."
                        render(search.text?.toString().orEmpty())
                    } else {
                        selected.text = "Arquivo não encontrado: " + family.asset
                    }
                }, selected = isSelected)
                button.typeface = face ?: Typeface.DEFAULT
                button.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                button.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    rightMargin = dp(4)
                    bottomMargin = dp(4)
                }
                itemRow.addView(button)
                itemRow.addView(stylePageButton(makeBarBtn(
                    String(Character.toChars(0x104571)), "#00000000", // star_24_regular
                    if (favoriteOpenFonts.contains(family.name)) Color.parseColor("#F59E0B") else pageMutedColor()
                ) {
                    if (favoriteOpenFonts.contains(family.name)) favoriteOpenFonts.remove(family.name) else favoriteOpenFonts.add(family.name)
                    prefs.edit().putStringSet("open_font_favorites", favoriteOpenFonts.toSet()).apply()
                    render(search.text?.toString().orEmpty())
                }).apply {
                    iconTypeface("Fluent")?.let { typeface = it }
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                results.addView(itemRow)
                if (isSelected && face != null) preview.typeface = face
            }
            if (matches.isEmpty()) {
                results.addView(gboardNote(
                    if (showOnlyFavoriteOpenFonts) "Nenhuma fonte TTF favoritada ainda." else "Nenhuma família encontrada."
                ))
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
        if (activeOpenFontName.isNotBlank() && activeOpenFontAsset.isNotBlank()) {
            try {
                preview.typeface = Typeface.createFromAsset(assets, activeOpenFontAsset)
            } catch (_: Exception) {
                selected.text = "A fonte selecionada não foi encontrada nos assets: $activeOpenFontName"
            }
        }
    }

    private fun toUnicodeBold(s: String) = mapUnicode(s, 0x1D400, 0x1D41A, 0x1D7CE)
    private fun toUnicodeItalic(s: String) = mapUnicode(s, 0x1D434, 0x1D44E, null, mapOf('h' to 0x210E))
    private fun toUnicodeBoldItalic(s: String) = mapUnicode(s, 0x1D468, 0x1D482, null)
    private fun toUnicodeMono(s: String) = mapUnicode(s, 0x1D670, 0x1D68A, 0x1D7F6)
    private fun toUnicodeScript(s: String) = mapUnicode(s, 0x1D4D0, 0x1D4EA, null)

    // Normaliza letras acentuadas em base + marca combinante antes de mapear
    // o alfabeto matemático. Assim á, ã, ç, é, ô etc. acompanham o estilo
    // Unicode sempre que o caractere-base possui equivalente nesse alfabeto.
    private fun mapUnicode(s: String, upperStart: Int, lowerStart: Int, digitStart: Int?, special: Map<Char, Int> = emptyMap()): String {
        val sb = StringBuilder()
        val normalized = Normalizer.normalize(s, Normalizer.Form.NFD)
        var index = 0
        while (index < normalized.length) {
            val cp = normalized.codePointAt(index)
            index += Character.charCount(cp)
            val c = cp.toChar()
            when {
                cp <= Char.MAX_VALUE.code && special.containsKey(c) -> sb.appendCodePoint(special[c]!!)
                c in 'A'..'Z' -> sb.appendCodePoint(upperStart + (c - 'A'))
                c in 'a'..'z' -> sb.appendCodePoint(lowerStart + (c - 'a'))
                digitStart != null && c in '0'..'9' -> sb.appendCodePoint(digitStart + (c - '0'))
                else -> sb.appendCodePoint(cp)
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
                in 0x1D504..0x1D51D -> ('A' + (cp - 0x1D504))
                in 0x1D51E..0x1D537 -> ('a' + (cp - 0x1D51E))
                in 0x1D538..0x1D551 -> ('A' + (cp - 0x1D538))
                in 0x1D552..0x1D56B -> ('a' + (cp - 0x1D552))
                in 0x1D56C..0x1D585 -> ('A' + (cp - 0x1D56C))
                in 0x1D586..0x1D59F -> ('a' + (cp - 0x1D586))
                in 0x1D5A0..0x1D5B9 -> ('A' + (cp - 0x1D5A0))
                in 0x1D5BA..0x1D5D3 -> ('a' + (cp - 0x1D5BA))
                in 0x1D5D4..0x1D5ED -> ('A' + (cp - 0x1D5D4))
                in 0x1D5EE..0x1D607 -> ('a' + (cp - 0x1D5EE))
                in 0x1D608..0x1D621 -> ('A' + (cp - 0x1D608))
                in 0x1D622..0x1D63B -> ('a' + (cp - 0x1D622))
                in 0x1D63C..0x1D655 -> ('A' + (cp - 0x1D63C))
                in 0x1D656..0x1D66F -> ('a' + (cp - 0x1D656))
                in 0x1D670..0x1D689 -> ('A' + (cp - 0x1D670))
                in 0x1D68A..0x1D6A3 -> ('a' + (cp - 0x1D68A))
                in 0x1D7CE..0x1D7D7 -> ('0' + (cp - 0x1D7CE))
                in 0x1D7D8..0x1D7E1 -> ('0' + (cp - 0x1D7D8))
                in 0x1D7EC..0x1D7F5 -> ('0' + (cp - 0x1D7EC))
                in 0x1D7F6..0x1D7FF -> ('0' + (cp - 0x1D7F6))
                0x0332, 0x0336 -> null
                else -> null
            }
            if (mapped != null) sb.append(mapped)
            else if (cp != 0x0332 && cp != 0x0336) sb.appendCodePoint(cp)
            i += charCount
        }
        return Normalizer.normalize(sb.toString(), Normalizer.Form.NFC)
    }

    /**
     * Roda dupla de 2 camadas (apresentação alternativa da mesma lista do popup):
     * 2 anéis de 12 fatias alinhadas angularmente (mesma fatia = mesmo ângulo);
     * seleção é estado desenhado aqui, sem lookup de mapa no draw
     * (slots/glifos pré-montados pelo serviço).
     */
    private inner class ShortcutWheelView(context: Context) : View(context) {
        // Roda tripla: interno 12 (atalhos da tecla), meio 24 e externo 36
        // (comandos da Faixa). Seleção: -2 centro, 0-11 interno,
        // 100-123 meio, 200-235 externo.
        var outerValues: List<String?> = emptyList()
        var outerDisplays: List<String?> = emptyList()
        var middleValues: List<String?> = emptyList()
        var middleDisplays: List<String?> = emptyList()
        var innerValues: List<String?> = emptyList()
        var innerDisplays: List<String?> = emptyList()
        var editAtCenter: Boolean = true
        var selectedIndex: Int = -1
            set(value) {
                field = value
                invalidate()
            }
        var deadRadiusPx: Float = 0f
        var ringSplitPx: Float = 0f
        // Centro/raio explícitos em coordenadas desta View (overlay sobre o
        // teclado): o raio pode passar da metade da largura da tela — as
        // laterais são recortadas pelo canvas, como Fernando pediu.
        var wheelCenterXPx: Float = 0f
        var wheelCenterYPx: Float = 0f
        var wheelRadiusPx: Float = 0f
        var surfaceColor: Int = Color.WHITE
        var inkColor: Int = Color.BLACK
        var accentColor: Int = Color.BLUE
        var accentTextColor: Int = Color.WHITE
        var separatorColor: Int = Color.GRAY
        // Fonte Fluent p/ desenhar os ícones dos comandos nas fatias.
        var iconTypeface: Typeface? = null

        private val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = VisualType.medium()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val centerX = wheelCenterXPx
            val centerY = wheelCenterYPx
            val radius = wheelRadiusPx
            if (radius <= 0f) return
            // Raios externos de cada anel (interno, meio, externo).
            val ringRadii = listOf(radius * 0.38f, radius * 0.64f, radius)
            val rings = listOf(
                Triple(innerValues, innerDisplays, 0),
                Triple(middleValues, middleDisplays, 100),
                Triple(outerValues, outerDisplays, 200)
            )
            wheelPaint.style = Paint.Style.FILL
            wheelPaint.alpha = 255
            wheelPaint.color = surfaceColor
            canvas.drawCircle(centerX, centerY, radius, wheelPaint)
            // Fatias de fora para dentro (cada anel cobre o miolo do anterior).
            for (ringIndex in rings.indices.reversed()) {
                val (values, _, base) = rings[ringIndex]
                val count = WorkshopGesturePolicy.wheelTripleRingCounts[ringIndex]
                val ringRadius = ringRadii[ringIndex]
                val rect = RectF(
                    centerX - ringRadius, centerY - ringRadius,
                    centerX + ringRadius, centerY + ringRadius
                )
                val sweep = 360f / count
                for (slot in 0 until count) {
                    val value = values.getOrNull(slot)
                    val selected = selectedIndex == base + slot
                    wheelPaint.color = when {
                        value == null -> separatorColor
                        selected -> accentColor
                        else -> Color.TRANSPARENT
                    }
                    wheelPaint.alpha = if (value == null) 70 else 255
                    canvas.drawArc(rect, -90f + slot * sweep + 0.4f, sweep - 0.8f, true, wheelPaint)
                    if (selected && value != null) {
                        // Contraste maior: contorno grosso na fatia selecionada.
                        wheelPaint.style = Paint.Style.STROKE
                        wheelPaint.strokeWidth = dp(3).toFloat()
                        wheelPaint.color = accentTextColor
                        wheelPaint.alpha = 255
                        canvas.drawArc(rect, -90f + slot * sweep + 0.4f, sweep - 0.8f, true, wheelPaint)
                        wheelPaint.style = Paint.Style.FILL
                    }
                }
            }
            wheelPaint.alpha = 255
            // Separadores: círculos dos anéis + linhas radiais de cada anel.
            wheelPaint.style = Paint.Style.STROKE
            wheelPaint.strokeWidth = dp(1).toFloat()
            wheelPaint.color = separatorColor
            ringRadii.forEach { canvas.drawCircle(centerX, centerY, it, wheelPaint) }
            var innerEdge = deadRadiusPx
            rings.forEachIndexed { ringIndex, _ ->
                val count = WorkshopGesturePolicy.wheelTripleRingCounts[ringIndex]
                val sweep = 360.0 / count
                for (slot in 0 until count) {
                    val angle = Math.toRadians(-90.0 + slot * sweep)
                    canvas.drawLine(
                        centerX + (innerEdge * kotlin.math.cos(angle)).toFloat(),
                        centerY + (innerEdge * kotlin.math.sin(angle)).toFloat(),
                        centerX + (ringRadii[ringIndex] * kotlin.math.cos(angle)).toFloat(),
                        centerY + (ringRadii[ringIndex] * kotlin.math.sin(angle)).toFloat(),
                        wheelPaint
                    )
                }
                innerEdge = ringRadii[ringIndex]
            }
            // Miolo: Editar.
            wheelPaint.style = Paint.Style.FILL
            wheelPaint.color = if (selectedIndex == -2) accentColor else separatorColor
            wheelPaint.alpha = if (selectedIndex == -2) 255 else 60
            canvas.drawCircle(centerX, centerY, deadRadiusPx, wheelPaint)
            wheelPaint.alpha = 255
            // Rótulos no meio de cada anel.
            var labelInner = deadRadiusPx
            rings.forEachIndexed { ringIndex, (_, displays, base) ->
                val count = WorkshopGesturePolicy.wheelTripleRingCounts[ringIndex]
                val middleRadius = (labelInner + ringRadii[ringIndex]) / 2f
                val sweep = 360.0 / count
                for (slot in 0 until count) {
                    val display = displays.getOrNull(slot) ?: continue
                    val selected = selectedIndex == base + slot
                    wheelPaint.color = if (selected) accentTextColor else inkColor
                    // Ícone Fluent (PUA-B, antes da faixa da Material):
                    // desenha com a fonte de ícones, um pouco maior.
                    val fluentFace = iconTypeface
                    val isFluentIcon = fluentFace != null && display.length == 2 &&
                        display.codePointAt(0) in 0x100000 until 0x106000
                    wheelPaint.typeface = if (isFluentIcon) fluentFace else VisualType.medium()
                    // Roda maior = ícone/nome maiores (escala pelo raio,
                    // com teto p/ não estourar a fatia).
                    val labelScale = (radius / dp(160).toFloat()).coerceIn(1f, 1.55f)
                    wheelPaint.textSize = TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_SP,
                        when {
                            isFluentIcon -> 22f
                            display.length <= 2 -> 16f
                            display.length <= 4 -> 14f
                            else -> 11f
                        } * labelScale,
                        resources.displayMetrics
                    )
                    val angle = Math.toRadians(-90.0 + slot * sweep + sweep / 2)
                    val lx = centerX + (middleRadius * kotlin.math.cos(angle)).toFloat()
                    val ly = centerY + (middleRadius * kotlin.math.sin(angle)).toFloat()
                    val metrics = wheelPaint.fontMetrics
                    canvas.drawText(display, lx, ly - (metrics.ascent + metrics.descent) / 2f, wheelPaint)
                }
                labelInner = ringRadii[ringIndex]
            }
            if (editAtCenter) {
                wheelPaint.typeface = VisualType.medium()
                wheelPaint.color = if (selectedIndex == -2) accentTextColor else inkColor
                wheelPaint.textSize = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP,
                    14f * (radius / dp(160).toFloat()).coerceIn(1f, 1.55f),
                    resources.displayMetrics
                )
                val metrics = wheelPaint.fontMetrics
                canvas.drawText(
                    "Editar", centerX,
                    centerY - (metrics.ascent + metrics.descent) / 2f,
                    wheelPaint
                )
            }
        }
    }

    private fun showAlternativeWheel(anchor: View, alternatives: List<String>) {
        dismissAlternativeStrip()
        // Roda do tamanho pedido e fixa: diâmetro = altura do início da
        // barra horizontal (topo da toolsScroll) até os botões do Android,
        // mesmo passando da largura da tela (laterais recortadas).
        // Desenhada como overlay dentro da hierarquia do IME: PopupWindow
        // maior que a largura é recortado pelo WindowManager e a roda não
        // crescia no aparelho (CI #713). Sempre no mesmo lugar, qualquer
        // que seja a tecla.
        //
        // A área é derivada da própria raiz do IME, em coordenadas
        // relativas a ela — nada de displayMetrics.heightPixels (que pode
        // já excluir a barra de navegação, descontando-a duas vezes e
        // encolhendo a roda, como no CI #714) nem de coordenadas de tela
        // misturadas com a conversão p/ a raiz. A raiz inclui o padding
        // inferior da navigation bar (insets), então a base útil é
        // root.height - root.paddingBottom: logo acima dos botões.
        val root = inputRootView as? FrameLayout
        if (root == null || root.width <= 0 || root.height <= 0) {
            showAlternativeStrip(anchor, alternatives)
            return
        }
        val rootLocation = IntArray(2)
        root.getLocationOnScreen(rootLocation)
        val toolsLocation = IntArray(2)
        val areaTop = if (::toolsScroll.isInitialized &&
            toolsScroll.visibility == View.VISIBLE && toolsScroll.height > 0
        ) {
            toolsScroll.getLocationOnScreen(toolsLocation)
            toolsLocation[1] - rootLocation[1]
        } else {
            // Sem barra visível: começa no topo útil da raiz.
            root.paddingTop
        }
        val areaBottom = root.height - root.paddingBottom
        val placement = WorkshopGesturePolicy.fixedWheelPlacement(
            areaTopPx = areaTop.coerceIn(root.paddingTop, areaBottom),
            areaBottomPx = areaBottom,
            screenWidthPx = root.width,
            minDiameterPx = dp(168),
            marginPx = dp(1)
        )
        if (placement == null) {
            // Não coube legível: volta p/ a barra em vez de não mostrar nada.
            showAlternativeStrip(anchor, alternatives)
            return
        }
        val anchorKey = anchor.tag?.toString()
        if (anchorKey == null || !UnexpectedGestureEngine.hasAlternatives(anchorKey)) {
            // Tecla de acesso (Ctrl/Fn): a roda dupla é de comandos/atalhos — volta p/ a barra.
            showAlternativeStrip(anchor, alternatives)
            return
        }
        // Camada externa: 12 comandos da Faixa por tecla, em grupos disjuntos:
        // a tecla ocupa um bloco de 12 na ordem estável das teclas (sem repetir
        // comando entre teclas; lista esgotada = fatia vazia/desabilitada).
        val commands = currentAssignableCommands()
        val glyphsById = commands.associate { it.id to it.glyph }
        // Override da roda (24 slots: 0-11 externos, 12-23 internos) vence os
        // defaults calculados; sem override, o comportamento atual permanece.
        val wheelOverride = wheelShortcutOverrides[anchorKey.lowercase()]
        val outerValues: List<String?>
        val middleValues: List<String?>
        val innerValues: MutableList<String?>
        if (wheelOverride != null) {
            // Override antigo (24 slots): externos viram o começo do anel do meio.
            middleValues = List(24) { slot ->
                if (slot < 12) wheelOverride.getOrNull(slot)?.takeIf { it.isNotBlank() } else null
            }
            outerValues = List(36) { null }
            innerValues = MutableList(12) { wheelOverride.getOrNull(12 + it)?.takeIf { value -> value.isNotBlank() } }
        } else {
            val keyOrder = WorkshopGesturePolicy.wheelKeyOrder(
                defaultKeyRowsForLayer(0),
                UnexpectedGestureEngine.mappedKeys
            )
            // Anéis do meio (24) e externo (36): comandos da Faixa em sequência,
            // começando no bloco da tecla e continuando pela lista (com volta).
            val keyIndex = keyOrder.indexOfFirst { it.equals(anchorKey, ignoreCase = true) }
                .coerceAtLeast(0)
            val commandValues = commands.map { RibbonCommandCatalog.encodeCommandValue(it.id) }
            val rotated = if (commandValues.isEmpty()) emptyList() else {
                val start = (keyIndex * 12) % commandValues.size
                commandValues.drop(start) + commandValues.take(start)
            }
            middleValues = List(24) { rotated.getOrNull(it) }
            outerValues = List(36) { rotated.getOrNull(24 + it) }
            // Camada interna: as 8 direções efetivas da tecla nas fatias fixas do
            // mapeamento 8→12 (cardinais 0/3/6/9, diagonais 2/5/8/11; resto vazio).
            innerValues = MutableList(12) { null }
            for (direction in 0..7) {
                val value = UnexpectedGestureEngine.customGlyphFor(anchorKey, direction, gestureShortcutOverrides)
                    ?: UnexpectedGestureEngine.specialDirectionKeyCode(anchorKey, direction)
                        ?.let { RibbonCommandCatalog.encodeKeyValue(it) }
                    ?: UnexpectedGestureEngine.alternativesFor(anchorKey).getOrNull(direction)
                        ?.takeIf { it.isNotBlank() }
                if (value != null) {
                    innerValues[WorkshopGesturePolicy.wheelDirectionSlice(direction)] = value
                }
            }
        }
        // Comando da Faixa vira ícone Fluent na fatia; texto do dono e
        // teclas especiais continuam como estão.
        val labelsById = commands.associate { it.id to it.label }
        fun wheelDisplay(value: String?): String? {
            if (value == null) return null
            val resolved = RibbonCommandCatalog.resolveShortcutValue(value)
            if (resolved is RibbonCommandCatalog.ShortcutValue.Comando) {
                labelsById[resolved.id]?.let { label ->
                    fluentCommandGlyph(label)?.let { return it }
                }
            }
            return RibbonCommandCatalog.displayGlyphForValue(value, glyphsById)
        }
        val outerDisplays = outerValues.map { wheelDisplay(it) }
        val middleDisplays = middleValues.map { wheelDisplay(it) }
        val innerDisplays = innerValues.map { wheelDisplay(it) }
        val deadRadius = placement.radius * 0.16f
        val ringSplit = placement.radius * 0.60f
        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val wheelView = ShortcutWheelView(this).apply {
            this.outerValues = outerValues
            this.outerDisplays = outerDisplays
            this.middleValues = middleValues
            this.middleDisplays = middleDisplays
            this.innerValues = innerValues
            this.innerDisplays = innerDisplays
            this.editAtCenter = true
            deadRadiusPx = deadRadius
            ringSplitPx = ringSplit
            surfaceColor = when {
                keyboardTheme == "CinzaEscuro" -> Color.parseColor("#24272E")
                light -> Color.WHITE
                else -> Color.parseColor("#202127")
            }
            inkColor = when {
                keyboardTheme == "CinzaEscuro" -> Color.parseColor("#F1F3F5")
                light -> Color.parseColor("#202124")
                else -> Color.WHITE
            }
            accentColor = ribbonAccentColor()
            accentTextColor = ribbonAccentTextColor()
            iconTypeface = iconTypeface("Fluent")
            separatorColor = when {
                keyboardTheme == "CinzaEscuro" -> Color.parseColor("#363C44")
                light -> Color.parseColor("#DADCE0")
                else -> Color.parseColor("#41444D")
            }
        }
        // Overlay sobre o teclado (sem PopupWindow): cobre só a área de
        // conteúdo da raiz (altura sem os paddings) e desenha com
        // centro/raio explícitos. Altura exata do conteúdo — e não
        // root.height inteiro — p/ a overlay não inflar a medição
        // WRAP_CONTENT da raiz pelo padding da navegação e deslocar o
        // teclado (e a roda) p/ cima ao abrir, como no CI #714.
        // placement já está em coordenadas da raiz; a View nasce em
        // (paddingLeft, paddingTop) da raiz, daí a subtração.
        wheelView.wheelCenterXPx = (placement.centerX - root.paddingLeft).toFloat()
        wheelView.wheelCenterYPx = (placement.centerY - root.paddingTop).toFloat()
        wheelView.wheelRadiusPx = placement.radius.toFloat()
        // Não clicável/focável: quem detém o toque em andamento é a tecla
        // (deslizar/soltar chegam pelo listener dela); a overlay só desenha.
        wheelView.isClickable = false
        wheelView.isFocusable = false
        wheelView.elevation = dp(2).toFloat()
        activeWheelView = wheelView
        activeWheelOuterValues = outerValues
        activeWheelMiddleValues = middleValues
        activeWheelInnerValues = innerValues
        // Seleção usa rawX/rawY (tela): centro da raiz + centro relativo.
        activeWheelCenterX = rootLocation[0] + placement.centerX
        activeWheelCenterY = rootLocation[1] + placement.centerY
        activeWheelDeadZonePx = deadRadius
        activeWheelRingSplitPx = ringSplit
        activeWheelOuterRadiusPx = placement.radius.toFloat()
        activeWheelSelected = -1
        activeAlternativeEditKey = anchor.tag?.toString()
        activeAlternativeValues = outerValues.filterNotNull()
        root.addView(
            wheelView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (root.height - root.paddingTop - root.paddingBottom).coerceAtLeast(1),
                Gravity.TOP or Gravity.START
            )
        )
        wheelView.bringToFront()
    }

    private fun wheelSelectionAt(rawX: Float, rawY: Float): Int {
        val dx = rawX - activeWheelCenterX
        val dy = rawY - activeWheelCenterY
        return WorkshopGesturePolicy.wheelTripleSelection(
            dx, dy, activeWheelDeadZonePx,
            listOf(
                activeWheelOuterRadiusPx * 0.38f,
                activeWheelOuterRadiusPx * 0.64f,
                activeWheelOuterRadiusPx
            )
        )
    }

    private fun updateWheelSelection(rawX: Float, rawY: Float) {
        val selected = wheelSelectionAt(rawX, rawY)
        if (selected != activeWheelSelected) {
            activeWheelSelected = selected
            activeWheelView?.selectedIndex = selected
            // Vibração curta ao trocar de fatia (respeita a config. de vibração).
            if (selected != WorkshopGesturePolicy.WHEEL_OUTSIDE) {
                playVibrationFeedback(activeWheelView)
            }
        }
    }

    private fun executeWheelValue(value: String?, editKey: String) {
        if (value.isNullOrBlank()) return
        if (value == UnexpectedGestureEngine.EDIT_POPUP_LABEL) {
            openShortcutEditorActivity(editKey)
            return
        }
        when (val resolved = RibbonCommandCatalog.resolveShortcutValue(value)) {
            is RibbonCommandCatalog.ShortcutValue.Key -> sendDownUpKeyEvents(resolved.keyCode)
            is RibbonCommandCatalog.ShortcutValue.Comando -> executeAssignableCommand(resolved.id)
            is RibbonCommandCatalog.ShortcutValue.Texto -> {
                if (resolved.text.isNotBlank()) {
                    commitTypedText(resolved.text)
                    updateSuggestions()
                }
            }
        }
    }

    /**
     * Grade em tela inteira (9 colunas × 18 linhas = 160 casas + 2 espaços
     * invisíveis no fim p/ alinhar), respeitando a barra de
     * status e os botões de navegação do Android. Segurar abre; a escolha é
     * tocando na casa. Conteúdo: atalhos da tecla, comandos da Faixa e
     * caracteres favoritos/mais usados, nessa ordem.
     */
    private fun showAlternativeGrid(anchor: View, alternatives: List<String>) {
        dismissAlternativeStrip()
        val anchorKey = anchor.tag?.toString()
        if (anchorKey == null || !UnexpectedGestureEngine.hasAlternatives(anchorKey)) {
            // Tecla de acesso (Ctrl/Fn): volta para a barra.
            showAlternativeStrip(anchor, alternatives)
            return
        }
        val commands = currentAssignableCommands()
        val glyphsById = commands.associate { it.id to it.glyph }
        val labelsById = commands.associate { it.id to it.label }
        val values = mutableListOf<String?>()
        values += alternatives
        values += commands.map { RibbonCommandCatalog.encodeCommandValue(it.id) }
        values += favoriteCharacters
        values += recentCharacters
        val gridOverride = UnexpectedGestureEngine.decodeGridOverrides(
            getSharedPreferences("teclado_config", MODE_PRIVATE)
                .getStringSet("workshop_grid_overrides_v1", emptySet())
        )[anchorKey.lowercase()]
        val cells = List(160) { index ->
            gridOverride?.getOrNull(index)?.takeIf { it.isNotBlank() }
                ?: values.getOrNull(index)
        }

        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val surface = when {
            keyboardTheme == "CinzaEscuro" -> "#202226"
            light -> "#E5E7EB"
            else -> "#15161B"
        }
        val cellBg = when {
            keyboardTheme == "CinzaEscuro" -> "#2E3238"
            light -> "#FFFFFF"
            else -> "#2C2C34"
        }
        val ink = when {
            keyboardTheme == "CinzaEscuro" -> Color.parseColor("#F1F3F5")
            light -> Color.parseColor("#202124")
            else -> Color.WHITE
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(surface))
            setPadding(dp(6), dp(6), dp(6), dp(6))
            // Sem isto as linhas com peso colapsam (altura wrap) e a grade some.
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "Atalhos de '${anchorKey.uppercase()}'"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ink)
            gravity = Gravity.CENTER_VERTICAL
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        header.addView(makeBarBtn("✎ Editar", cellBg, ink) {
            dismissAlternativeStrip()
            openShortcutEditorActivity(anchorKey)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
        })
        header.addView(makeBarBtn("✕ Fechar", cellBg, ink) {
            dismissAlternativeStrip()
        }.apply {
            contentDescription = "Fechar grade de atalhos"
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
        })
        root.addView(header)
        // Alturas explícitas: PopupWindow mede o conteúdo como wrap, então
        // linhas com peso colapsam — cada linha recebe altura fixa calculada.
        val gridMetrics = resources.displayMetrics
        fun gridSystemBarHeight(name: String): Int {
            val id = resources.getIdentifier(name, "dimen", "android")
            return if (id > 0) resources.getDimensionPixelSize(id) else 0
        }
        val gridStatusBar = gridSystemBarHeight("status_bar_height")
        val gridNavBar = gridSystemBarHeight("navigation_bar_height")
        val gridPopupHeight = (gridMetrics.heightPixels - gridStatusBar - gridNavBar)
            .coerceAtLeast(dp(200))
        // Casas maiores (9 colunas = casas mais largas; altura confortável
        // pro dedo, ícone + nome em 2 linhas): altura fixa por linha e a
        // grade rola pra caber tudo, em vez de espremer na altura da tela.
        val gridRowHeight = dp(84)
        val gridRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        for (rowIndex in 0 until 18) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (colIndex in 0 until 9) {
                // Índice da casa continua 0..159 (overrides intactos); só a
                // distribuição visual muda. Última linha: 7 casas + 2 espaços.
                val cellIndex = rowIndex * 9 + colIndex
                val value = cells.getOrNull(cellIndex)
                // Comando: ícone Fluent + nome (fallback glifo curto + nome);
                // texto do dono/casa editada continua exatamente como está.
                var gridContentDescription: String? = null
                val display: CharSequence? = value?.let { item ->
                    val resolved = RibbonCommandCatalog.resolveShortcutValue(item)
                    if (resolved is RibbonCommandCatalog.ShortcutValue.Comando) {
                        val rawLabel = labelsById[resolved.id].orEmpty()
                        val label = rawLabel
                            .dropWhile { !it.isLetterOrDigit() }.trim()
                        gridContentDescription = rawLabel.ifBlank { label }
                        val fluentGlyph = if (rawLabel.isBlank()) null
                            else fluentCommandGlyph(rawLabel)
                        when {
                            fluentGlyph != null && label.isNotBlank() ->
                                fluentIconText(fluentGlyph, "\n" + label, iconScale = 2.4f)
                            fluentGlyph != null -> fluentIconText(fluentGlyph, "", iconScale = 2.4f)
                            label.isBlank() -> glyphsById[resolved.id] ?: "•"
                            else -> "${glyphsById[resolved.id] ?: "•"}\n$label"
                        }
                    } else {
                        RibbonCommandCatalog.displayGlyphForValue(item, glyphsById)
                    }
                }
                row.addView(Button(this).apply {
                    text = display ?: ""
                    isAllCaps = false
                    textSize = if ((display?.length ?: 0) > 4) 12f else 22f
                    // Ícone + nome em até 2 linhas (3 no total).
                    maxLines = 3
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0
                    setPadding(dp(1), dp(1), dp(1), dp(1))
                    setTextColor(ink)
                    isEnabled = value != null
                    alpha = when {
                        cellIndex >= 160 -> 0f
                        value == null -> 0.35f
                        else -> 1f
                    }
                    contentDescription = gridContentDescription ?: display?.toString()
                    // Contraste maior ao pressionar: fundo de destaque.
                    background = StateListDrawable().apply {
                        addState(
                            intArrayOf(android.R.attr.state_pressed),
                            GradientDrawable().apply {
                                setColor(ribbonAccentColor())
                                cornerRadius = dp(8).toFloat()
                            }
                        )
                        addState(
                            intArrayOf(),
                            GradientDrawable().apply {
                                setColor(Color.parseColor(cellBg))
                                cornerRadius = dp(8).toFloat()
                            }
                        )
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
                    ).apply {
                        setMargins(dp(2), dp(2), dp(2), dp(2))
                    }
                    setOnClickListener {
                        if (value != null) {
                            dismissAlternativeStrip()
                            executeWheelValue(value, anchorKey)
                        }
                    }
                })
            }
            gridRows.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, gridRowHeight)
            )
        }
        // Só as casas rolam (arrastar pra cima/baixo); cabeçalho fica fixo.
        // Alturas explícitas das linhas evitam o colapso já visto no popup.
        root.addView(
            ScrollView(this).apply {
                isVerticalScrollBarEnabled = true
                isScrollbarFadingEnabled = true
                addView(gridRows)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        // Tela inteira útil: desconta barra de status e navegação do Android.
        val metrics = gridMetrics
        val statusBar = gridStatusBar
        val popup = PopupWindow(root, metrics.widthPixels, gridPopupHeight, false).apply {
            isClippingEnabled = false
            isOutsideTouchable = false
            isTouchable = true
            elevation = dp(2).toFloat()
            setBackgroundDrawable(GradientDrawable().apply { setColor(Color.parseColor(surface)) })
        }
        activeGridPopup = popup
        activeAlternativeEditKey = anchorKey
        val anchorScreen = IntArray(2)
        anchor.getLocationOnScreen(anchorScreen)
        val windowLocation = IntArray(2)
        anchor.getLocationInWindow(windowLocation)
        val offsetX = anchorScreen[0] - windowLocation[0]
        val offsetY = anchorScreen[1] - windowLocation[1]
        popup.showAtLocation(anchor, Gravity.TOP or Gravity.START, -offsetX, statusBar - offsetY)
    }

    private fun showAlternativeStrip(anchor: View, alternatives: List<String>) {
        dismissAlternativeStrip()
        // Último item é ação (abrir o editor da tecla), nunca texto digitado.
        // Ctrl/Fn são acesso (fora do editor): popup deles não ganha o item Editar.
        val anchorKey = anchor.tag?.toString()
        val hasEditItem = anchorKey != "CTRL" && anchorKey != "FN"
        val displayAlternatives = if (hasEditItem) {
            alternatives + UnexpectedGestureEngine.EDIT_POPUP_LABEL
        } else {
            alternatives
        }
        activeAlternativeValues = displayAlternatives
        activeAlternativeEditKey = if (hasEditItem) anchorKey else null
        activeAlternativeIndex = -1
        // Largura por item p/ a faixa inteira caber na tela (8 alternativas em
        // telas estreitas não podem estourar/clipar o lado direito).
        val itemWidthDp = WorkshopGesturePolicy.alternativeItemWidthDp(
            (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt(),
            displayAlternatives.size
        )
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = GradientDrawable().apply {
                setColor(if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.WHITE else Color.parseColor("#202127"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.parseColor("#DADCE0") else Color.parseColor("#52525B"))
            }
        }
        val assignableCommands = currentAssignableCommands()
        val assignableGlyphs = assignableCommands.associate { it.id to it.glyph }
        val assignableLabels = assignableCommands.associate { it.id to it.label }
        activeAlternativeViews = displayAlternatives.mapIndexed { index, value ->
            val isEditItem = UnexpectedGestureEngine.isEditPopupIndex(index, displayAlternatives.size)
            val resolvedItem = RibbonCommandCatalog.resolveShortcutValue(value)
            TextView(this).apply {
                // Comando: ícone Fluent + nome (fallback glifo curto + nome);
                // texto do dono continua exatamente como está.
                text = when {
                    isEditItem -> value
                    resolvedItem is RibbonCommandCatalog.ShortcutValue.Key &&
                        resolvedItem.keyCode == android.view.KeyEvent.KEYCODE_TAB -> "→| Tab"
                    resolvedItem is RibbonCommandCatalog.ShortcutValue.Comando -> {
                        val rawLabel = assignableLabels[resolvedItem.id].orEmpty()
                        val commandLabel = rawLabel
                            .dropWhile { !it.isLetterOrDigit() }.trim()
                        contentDescription = rawLabel.ifBlank { commandLabel }
                        val fluentGlyph = if (rawLabel.isBlank()) null
                            else fluentCommandGlyph(rawLabel)
                        when {
                            fluentGlyph != null && commandLabel.isNotBlank() ->
                                fluentIconText(fluentGlyph, " " + commandLabel, iconScale = 1.25f)
                            fluentGlyph != null -> fluentIconText(fluentGlyph, "", iconScale = 1.25f)
                            commandLabel.isBlank() -> assignableGlyphs[resolvedItem.id] ?: "•"
                            else -> "${assignableGlyphs[resolvedItem.id] ?: "•"} $commandLabel"
                        }
                    }
                    else -> RibbonCommandCatalog.displayGlyphForValue(value, assignableGlyphs)
                }
                gravity = Gravity.CENTER
                textSize = 20f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.parseColor("#202124") else Color.WHITE)
                minWidth = dp(itemWidthDp)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                background = GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    cornerRadius = dp(9).toFloat()
                }
                setOnClickListener {
                    if (hasEditItem && UnexpectedGestureEngine.isEditPopupIndex(index, displayAlternatives.size)) {
                        val editKey = anchor.tag?.toString().orEmpty()
                        dismissAlternativeStrip()
                        openShortcutEditorActivity(editKey)
                    } else if ((anchorKey == "CTRL" && (value == "?123 Símbolos" || value == "😀 Emoji")) ||
                        (anchorKey == "FN" && value == "áé Acentos")
                    ) {
                        val accessDirection = when (value) {
                            "?123 Símbolos" -> 5
                            "😀 Emoji" -> 3
                            else -> 1
                        }
                        dismissAlternativeStrip()
                        executeCtrlFnCornerAction(anchorKey.orEmpty(), accessDirection)
                    } else {
                        val resolvedTap = RibbonCommandCatalog.resolveShortcutValue(value)
                        dismissAlternativeStrip()
                        if (resolvedTap is RibbonCommandCatalog.ShortcutValue.Key) {
                            sendDownUpKeyEvents(resolvedTap.keyCode)
                        } else if (resolvedTap is RibbonCommandCatalog.ShortcutValue.Comando) {
                            executeAssignableCommand(resolvedTap.id)
                        } else {
                            commitTypedText(value)
                            updateSuggestions()
                        }
                    }
                }
            }.also { row.addView(it) }
        }
        val popup = PopupWindow(row, ViewGroup.LayoutParams.WRAP_CONTENT, dp(48), false).apply {
            // Sem clipping na janela do IME: a faixa abre por cima das fileiras.
            isClippingEnabled = false
            isOutsideTouchable = false
            isTouchable = true
            elevation = dp(2).toFloat()
            setBackgroundDrawable(GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = dp(14).toFloat()
            })
        }
        activeAlternativePopup = popup
        val screenWidth = resources.displayMetrics.widthPixels
        row.measure(View.MeasureSpec.makeMeasureSpec(screenWidth, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(dp(56), View.MeasureSpec.AT_MOST))
        val popupWidth = row.measuredWidth.coerceAtMost(screenWidth - dp(8)).coerceAtLeast(dp(48))
        popup.width = popupWidth
        // Ancoragem direta à tecla (mecanismo original): offsets calculados do
        // clamp já testado — centralizado na tecla, preso às bordas da tela e
        // acima dela. (showAtLocation com coordenadas de tela nascia fora da
        // janela do IME; não reutilizar.)
        val popupHeight = dp(48)
        val anchorLocation = IntArray(2)
        anchor.getLocationOnScreen(anchorLocation)
        val desiredX = WorkshopGesturePolicy.clampPopupX(
            anchorLocation[0] + anchor.width / 2, popupWidth, screenWidth
        )
        val xoff = desiredX - anchorLocation[0]
        val yoff = -(anchor.height + popupHeight + dp(6))
        popup.showAsDropDown(anchor, xoff, yoff, Gravity.TOP or Gravity.START)
        row.post {
            activeAlternativeBounds = activeAlternativeViews.map { item ->
                val p = IntArray(2)
                item.getLocationOnScreen(p)
                RectF(p[0].toFloat(), p[1].toFloat(), (p[0] + item.width).toFloat(), (p[1] + item.height).toFloat())
            }
        }
    }

    private fun updateAlternativeSelection(rawX: Float, rawY: Float) {
        val index = activeAlternativeBounds.indexOfFirst { rawX >= it.left && rawX <= it.right && rawY >= it.top - dp(8) && rawY <= it.bottom + dp(8) }
        if (index < 0 || index == activeAlternativeIndex) return
        activeAlternativeIndex = index
        activeAlternativeViews.forEachIndexed { i, view ->
            val selected = i == index
            view.background = GradientDrawable().apply {
                setColor(if (selected) Color.parseColor("#2563EB") else Color.TRANSPARENT)
                cornerRadius = dp(9).toFloat()
            }
            view.setTextColor(if (selected) Color.WHITE else if (keyboardTheme == "Claro" || keyboardTheme == "Google") Color.parseColor("#202124") else Color.WHITE)
        }
    }

    private fun dismissAlternativeStrip() {
        activeAlternativePopup?.dismiss()
        activeAlternativePopup = null
        // Roda é overlay na raiz do IME: fechar = tirar da hierarquia.
        activeWheelView?.let { (it.parent as? ViewGroup)?.removeView(it) }
        activeWheelView = null
        activeWheelOuterValues = emptyList()
        activeWheelMiddleValues = emptyList()
        activeWheelInnerValues = emptyList()
        activeGridPopup?.dismiss()
        activeGridPopup = null
        activeWheelRingSplitPx = 0f
        activeWheelOuterRadiusPx = 0f
        activeWheelSelected = -1
        activeAlternativeViews = emptyList()
        activeAlternativeValues = emptyList()
        activeAlternativeBounds = emptyList()
        activeAlternativeIndex = -1
        activeAlternativeEditKey = null
    }

    /** Abre o editor de atalhos da tecla em Activity própria (janela separada). */
    private fun openShortcutEditorActivity(key: String) {
        if (key.isBlank()) return
        try {
            val pickerData = currentAssignableCommands().map { command ->
                listOf(command.id, command.label, command.group, RibbonCommandCatalog.wordTabLabel(command.categoryId))
                    .joinToString("\u0001")
            }
            startActivity(
                Intent(this, ShortcutEditorActivity::class.java)
                    .putExtra(ShortcutEditorActivity.EXTRA_KEY, key)
                    .putStringArrayListExtra(
                        ShortcutEditorActivity.EXTRA_PICKER_COMMANDS,
                        ArrayList(pickerData)
                    )
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (error: Throwable) {
            Toast.makeText(
                this,
                "Não foi possível abrir o editor de atalhos: ${error.message ?: error.javaClass.simpleName}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun makeBarBtn(label: String, bgHex: String, onClick: () -> Unit): Button =
        makeBarBtn(label, bgHex, Color.WHITE, onClick)

    private fun makeBarBtn(label: String, bgHex: String, textColor: Int, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(textColor)
        textSize = 11.5f
        minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0
        minHeight = dp(34)
        setPadding(dp(10), dp(6), dp(10), dp(6))
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(11).toFloat()
            setStroke(dp(1), Color.parseColor(if (keyboardTheme == "Claro" || keyboardTheme == "Google") "#DADCE0" else "#3F3F46"))
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 0, dp(4), 0)
        }
        setOnClickListener { onClick() }
    }

    /** Botão destrutivo ghost: texto “Remover” vermelho discreto, sólido só ao pressionar. */
    private fun styleDestructiveGhost(button: Button) {
        val light = keyboardTheme == "Claro" || keyboardTheme == "Google"
        val destructive = Color.parseColor(if (light) "#DC2626" else "#F87171")
        button.background = stateListBg(
            normal = Color.TRANSPARENT,
            pressed = Color.parseColor("#DC2626"),
            radiusDp = VisualRadius.PANEL
        )
        button.setTextColor(
            android.content.res.ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                intArrayOf(Color.WHITE, destructive)
            )
        )
        button.text = "Remover"
        button.textSize = 13f
        button.typeface = VisualType.medium()
        button.minHeight = dp(40)
        button.minWidth = dp(72)
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    /**
     * Estado visual único (PROFISSIONAL §5): normal → pressionado sólido;
     * focado (onde o elemento já é focável) ganha stroke accent de 2dp.
     * Troca instantânea por estado do View — zero animação temporal nova.
     */
    private fun stateListBg(normal: Int, pressed: Int, radiusDp: Int, insetDp: Int = 0): android.graphics.drawable.StateListDrawable =
        android.graphics.drawable.StateListDrawable().apply {
            fun rounded(color: Int, strokeWidthDp: Int = 0, strokeColor: Int = 0): android.graphics.drawable.Drawable {
                val drawable = GradientDrawable().apply {
                    setColor(color)
                    cornerRadius = dp(radiusDp).toFloat()
                    if (strokeWidthDp > 0) setStroke(dp(strokeWidthDp), strokeColor)
                }
                return if (insetDp > 0) InsetDrawable(drawable, dp(insetDp)) else drawable
            }
            addState(intArrayOf(android.R.attr.state_pressed), rounded(pressed))
            addState(intArrayOf(android.R.attr.state_focused), rounded(Color.TRANSPARENT, 2, ribbonAccentColor()))
            addState(intArrayOf(), rounded(normal))
        }
}
