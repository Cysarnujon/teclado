package com.meueditor.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.InputFilter
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class SpeechCaptureActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Tela transitória (permissão/ditado do sistema), mas com o mesmo
        // fundo do tema e ícone Fluent das demais páginas.
        val theme = getSharedPreferences("teclado_config", MODE_PRIVATE)
            .getString("theme", "CinzaEscuro") ?: "CinzaEscuro"
        val light = theme == "Claro" || theme == "Google"
        val surface = when {
            theme == "CinzaEscuro" -> Color.parseColor("#24272E")
            light -> Color.WHITE
            else -> Color.parseColor("#141418")
        }
        val ink = if (light) Color.parseColor("#202124") else Color.WHITE
        val muted = if (light) Color.parseColor("#5F6368") else Color.parseColor("#9AA0A6")
        val fluent = runCatching {
            Typeface.createFromAsset(assets, "fonts/Fonte Fluent.ttf")
        }.getOrNull()
        window.statusBarColor = surface
        window.navigationBarColor = surface
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(surface)
            setPadding(32, 32, 32, 32)
            addView(TextView(this@SpeechCaptureActivity).apply {
                // mic_24_regular
                text = if (fluent != null) String(Character.toChars(0x1030D9)) else "●"
                fluent?.let { typeface = it }
                textSize = 40f
                setTextColor(ink)
                gravity = Gravity.CENTER
            })
            addView(TextView(this@SpeechCaptureActivity).apply {
                text = "Reconhecimento de voz"
                textSize = 20f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ink)
                gravity = Gravity.CENTER
                setPadding(0, 48, 0, 0)
            })
            addView(TextView(this@SpeechCaptureActivity).apply {
                text = "Autorize o microfone para ditar no Teclado Barra Pro."
                textSize = 13f
                setTextColor(muted)
                gravity = Gravity.CENTER
                setPadding(0, 24, 0, 0)
            })
        })
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 91)
        } else {
            startRecognition()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 91 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startRecognition()
        } else {
            Toast.makeText(this, "Permissão de microfone necessária para o ditado.", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun startRecognition() {
        val speechLang = when (getSharedPreferences("teclado_config", MODE_PRIVATE).getString("language", "Português")) {
            "Inglês" -> "en-US"
            "Espanhol" -> "es-ES"
            else -> "pt-BR"
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLang)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale para digitar")
        }
        try {
            startActivityForResult(intent, 92)
        } catch (_: Exception) {
            Toast.makeText(this, "Nenhum serviço de reconhecimento de voz disponível.", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    @Deprecated("Deprecated in Android API; retained for compatibility with the minimum SDK")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 92 && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                sendBroadcast(Intent("com.meueditor.app.VOICE_TEXT").setPackage(packageName).putExtra("spoken_text", spoken))
            }
        }
        finish()
    }
}

class MediaAttachActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mime = intent.getStringExtra("media_type").orEmpty().ifBlank { "*/*" }
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mime
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            startActivityForResult(picker, 731)
        } catch (_: Exception) {
            Toast.makeText(this, "Não foi possível abrir o seletor de arquivos.", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    @Deprecated("Deprecated in Android API; retained for compatibility with the minimum SDK")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 731 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                runCatching {
                    val takeFlags = (data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (takeFlags != 0) contentResolver.takePersistableUriPermission(uri, takeFlags)
                }
                val mime = contentResolver.getType(uri) ?: "application/octet-stream"
                val name = runCatching {
                    contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                }.getOrNull().orEmpty().ifBlank { "Anexo" }
                sendBroadcast(Intent("com.meueditor.app.ACTION_MEDIA_ATTACH_RESULT").setPackage(packageName).apply {
                    putExtra("media_uri", uri.toString())
                    putExtra("media_mime", mime)
                    putExtra("media_name", name)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    clipData = android.content.ClipData.newUri(contentResolver, name, uri)
                })
            }
        }
        finish()
    }
}

/**
 * Editor de atalhos (8 direções + lista ao segurar) em Activity própria:
 * janela separada do IME, então o teclado do sistema sobe normalmente nos
 * campos. Mesmos codecs/persistência da Oficina; ao salvar, dispara o
 * broadcast de reload que o serviço já usa.
 */
class ShortcutEditorActivity : Activity() {
    companion object {
        const val EXTRA_KEY = "shortcut_key"
        const val EXTRA_PICKER_COMMANDS = "picker_commands"
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val key = intent.getStringExtra(EXTRA_KEY).orEmpty().ifBlank { "a" }
        val normalizedKey = key.lowercase()
        val prefs = getSharedPreferences("teclado_config", MODE_PRIVATE)
        val theme = prefs.getString("theme", "CinzaEscuro") ?: "CinzaEscuro"
        val light = theme == "Claro" || theme == "Google"
        val ink = when {
            theme == "CinzaEscuro" -> Color.parseColor("#F1F3F5")
            light -> Color.parseColor("#202124")
            else -> Color.WHITE
        }
        val muted = when {
            theme == "CinzaEscuro" -> Color.parseColor("#A7AEBA")
            light -> Color.parseColor("#5F6368")
            else -> Color.parseColor("#B8BBC3")
        }
        val cellColor = when (theme) {
            "Claro", "Google" -> Color.parseColor("#F1F3F4")
            "CinzaEscuro" -> Color.parseColor("#2E3238")
            "Azul" -> Color.parseColor("#1E40AF")
            "Roxo" -> Color.parseColor("#4C1D95")
            else -> Color.parseColor("#292C33")
        }
        val surfaceColor = when {
            theme == "CinzaEscuro" -> Color.parseColor("#24272E")
            light -> Color.WHITE
            else -> Color.parseColor("#141418")
        }
        val accentColor = Color.parseColor(if (light) "#2563EB" else "#8AB4F8")
        // Ícones Fluent da mesma fonte em assets usada pelo serviço; se a
        // fonte não carregar, os ícones caem para um glifo simples.
        val fluentTypeface = runCatching {
            Typeface.createFromAsset(assets, "fonts/Fonte Fluent.ttf")
        }.getOrNull()
        window.statusBarColor = surfaceColor
        window.navigationBarColor = surfaceColor
        if (light && android.os.Build.VERSION.SDK_INT >= 23) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        val directionOverrides = UnexpectedGestureEngine.decodeDirectionOverrides(
            prefs.getStringSet("workshop_gesture_shortcuts_v1", emptySet())
        ).mapValues { it.value.toMutableList() }.toMutableMap()
        val longPressOverrides = UnexpectedGestureEngine.decodeLongPressOverrides(
            prefs.getStringSet("workshop_longpress_alternatives_v1", emptySet())
        ).mapValues { it.value.toMutableList() }.toMutableMap()
        var workingLongPress: MutableList<String> =
            longPressOverrides[normalizedKey]?.toMutableList()
                ?: UnexpectedGestureEngine.longPressAlternativesFor(
                    key, directionOverrides, emptyMap()
                ).toMutableList()
        var longPressDirty = false
        val wheelOverrides = UnexpectedGestureEngine.decodeWheelOverrides(
            prefs.getStringSet("workshop_wheel_overrides_v1", emptySet())
        ).mapValues { it.value.toMutableList() }.toMutableMap()
        val hasWheelOverride = wheelOverrides.containsKey(normalizedKey)
        val workingWheel: MutableList<String> = wheelOverrides[normalizedKey]?.toMutableList()
            ?: MutableList(UnexpectedGestureEngine.WHEEL_SLOT_COUNT) { "" }
        val gridOverrides = UnexpectedGestureEngine.decodeGridOverrides(
            prefs.getStringSet("workshop_grid_overrides_v1", emptySet())
        ).mapValues { it.value.toMutableList() }.toMutableMap()
        val workingGrid: MutableList<String> = gridOverrides[normalizedKey]?.toMutableList()
            ?: MutableList(UnexpectedGestureEngine.GRID_CELL_COUNT) { "" }

        fun fieldBackground(): GradientDrawable = GradientDrawable().apply {
            setColor(cellColor)
            cornerRadius = dp(12).toFloat()
            setStroke(
                dp(1),
                Color.parseColor(
                    when {
                        theme == "CinzaEscuro" -> "#363C44"
                        light -> "#DADCE0"
                        else -> "#41444D"
                    }
                )
            )
        }
        // Ícone Fluent 24sp numa coluna de 40dp, como nas Configurações.
        fun iconView(code: Int, fallback: String, color: Int): TextView = TextView(this).apply {
            text = if (fluentTypeface != null) String(Character.toChars(code)) else fallback
            fluentTypeface?.let { typeface = it }
            setTextColor(color)
            textSize = 24f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        // Cabeçalho de seção estilo Gboard: ícone à esquerda, título e
        // subtítulo cinza, sem caixa. Continua sendo a âncora das abas.
        fun sectionHeader(iconCode: Int, fallback: String, title: String, subtitle: String): LinearLayout {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(18), 0, dp(10))
            }
            row.addView(iconView(iconCode, fallback, ink))
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = dp(20)
                }
            }
            texts.addView(TextView(this).apply {
                text = title
                setTextColor(ink)
                textSize = 17f
            })
            if (subtitle.isNotBlank()) {
                texts.addView(TextView(this).apply {
                    text = subtitle
                    setTextColor(muted)
                    textSize = 13f
                    setPadding(0, dp(2), 0, 0)
                })
            }
            row.addView(texts)
            return row
        }
        // Ação como linha da lista (ícone + título); a principal (Salvar)
        // segue em pílula de destaque. O clique é ligado por quem chama.
        fun styledButton(iconCode: Int, fallback: String, label: String, filled: Boolean): LinearLayout {
            val contentColor = if (filled) Color.WHITE else ink
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                contentDescription = label
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = GradientDrawable().apply {
                    if (filled) setColor(Color.parseColor("#2563EB")) else setColor(Color.TRANSPARENT)
                    cornerRadius = dp(26).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, dp(4), 0, dp(4)) }
                addView(iconView(iconCode, fallback, contentColor))
                addView(TextView(this@ShortcutEditorActivity).apply {
                    text = label
                    textSize = 17f
                    setTextColor(contentColor)
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    ).apply { leftMargin = dp(20) }
                })
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
            setBackgroundColor(surfaceColor)
        }
        // Comandos atribuíveis vindos do serviço (id, rótulo, grupo, aba).
        val pickerEntries: List<List<String>> = intent.getStringArrayListExtra(EXTRA_PICKER_COMMANDS)
            .orEmpty()
            .mapNotNull { raw ->
                val parts = raw.split("\u0001")
                if (parts.size == 4) parts else null
            }
        val glyphsById: Map<String, String> = pickerEntries.associate {
            it[0] to RibbonCommandCatalog.shortGlyphFor(it[1])
        }
        val selectedCommands = MutableList<String?>(8) { direction ->
            val saved = directionOverrides[normalizedKey]?.getOrNull(direction).orEmpty()
            (RibbonCommandCatalog.resolveShortcutValue(saved) as? RibbonCommandCatalog.ShortcutValue.Comando)?.id
        }
        fun commandLabelFor(id: String?): String =
            pickerEntries.firstOrNull { it[0] == id }?.get(1) ?: "Comando salvo"
        fun showCommandPicker(onPick: (String) -> Unit) {
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(8), dp(16), dp(8))
            }
            val filter = EditText(this).apply {
                hint = "Buscar comando"
                isSingleLine = true
                textSize = 16f
                minHeight = dp(48)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = fieldBackground()
                setTextColor(ink)
                setHintTextColor(muted)
                contentDescription = "Buscar comando"
            }
            val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val scroll = ScrollView(this).apply { addView(listBox) }
            content.addView(filter)
            content.addView(scroll)
            lateinit var pickerDialog: android.app.AlertDialog
            fun rebuildPicker(filterText: String) {
                listBox.removeAllViews()
                val query = filterText.trim().lowercase()
                val filtered = pickerEntries.filter { entry ->
                    query.isEmpty() || entry[1].lowercase().contains(query)
                }
                val byTab = linkedMapOf<String, MutableList<List<String>>>()
                filtered.forEach { entry -> byTab.getOrPut(entry[3]) { mutableListOf() }.add(entry) }
                if (byTab.isEmpty()) {
                    listBox.addView(TextView(this@ShortcutEditorActivity).apply {
                        text = "Nenhum comando encontrado"
                        textSize = 14f
                        setTextColor(muted)
                        setPadding(dp(8), dp(12), dp(8), dp(12))
                    })
                    return
                }
                byTab.forEach { (tabLabel, items) ->
                    listBox.addView(TextView(this@ShortcutEditorActivity).apply {
                        text = tabLabel
                        textSize = 13f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(muted)
                        setPadding(dp(8), dp(16), dp(8), dp(4))
                    })
                    items.forEach { entry ->
                        listBox.addView(Button(this@ShortcutEditorActivity).apply {
                            text = "${entry[1]} · ${entry[2]}"
                            textSize = 14f
                            gravity = Gravity.CENTER_VERTICAL or Gravity.START
                            setTextColor(ink)
                            background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
                            isAllCaps = false
                            setPadding(dp(8), dp(8), dp(8), dp(8))
                            minHeight = dp(52)
                            contentDescription = entry[1]
                            setOnClickListener {
                                pickerDialog.dismiss()
                                onPick(entry[0])
                            }
                        })
                    }
                }
            }
            filter.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    rebuildPicker(s?.toString().orEmpty())
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
            pickerDialog = android.app.AlertDialog.Builder(this)
                .setTitle("Escolher comando")
                .setView(content)
                .setNegativeButton("Cancelar", null)
                .show()
            rebuildPicker("")
        }
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headerRow.addView(Button(this).apply {
            // arrow_left_24_regular
            text = if (fluentTypeface != null) String(Character.toChars(0x100495)) else "‹"
            fluentTypeface?.let { typeface = it }
            textSize = 24f
            setTextColor(ink)
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Voltar"
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(48), dp(52)))
        val headingTexts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        headingTexts.addView(TextView(this).apply {
            text = "Editar atalhos de '${key.uppercase()}'"
            textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ink)
        })
        headingTexts.addView(TextView(this).apply {
            text = "Organizado por modo: direções do deslize, lista ao segurar (barra), " +
                "roda circular e grade em tela inteira. Campo vazio mantém o padrão."
            textSize = 13f
            setTextColor(muted)
            setPadding(0, dp(2), 0, 0)
        })
        headerRow.addView(headingTexts)
        root.addView(headerRow)
        lateinit var editorScroll: ScrollView
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8))
        }
        root.addView(tabRow)
        fun addEditorTab(label: String, target: () -> View) {
            tabRow.addView(Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 14f
                minHeight = dp(48)
                minimumWidth = 0; minWidth = 0
                setPadding(dp(4), dp(4), dp(4), dp(4))
                setTextColor(ink)
                background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
                layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
                setOnClickListener {
                    val view = target()
                    editorScroll.post {
                        editorScroll.smoothScrollTo(0, (view.top - dp(8)).coerceAtLeast(0))
                    }
                }
            })
        }

        // directions_24_regular
        val directionsHeader = sectionHeader(0x101B0D, "•", "Direções do deslize", "Deslize a partir da tecla")
        root.addView(directionsHeader)
        val directionLabels = listOf(
            "↑ Cima", "↗ Sup. direito", "→ Direita", "↘ Inf. direito",
            "↓ Baixo", "↙ Inf. esquerdo", "← Esquerda", "↖ Sup. esquerdo"
        )
        val directionFields = mutableListOf<EditText>()
        var settingFieldProgrammatically = false
        for (row in 0..3) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            for (col in 0..1) {
                val direction = row * 2 + col
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    ).apply { setMargins(dp(3), 0, dp(3), 0) }
                }
                cell.addView(TextView(this@ShortcutEditorActivity).apply {
                    text = directionLabels[direction]
                    textSize = 12f
                    setTextColor(muted)
                    contentDescription = directionLabels[direction]
                })
                val field = EditText(this).apply {
                    isSingleLine = true
                    textSize = 16f
                    minHeight = dp(48)
                    filters = arrayOf(InputFilter.LengthFilter(6))
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                    background = fieldBackground()
                    setTextColor(ink)
                    setHintTextColor(muted)
                    val savedValue = directionOverrides[normalizedKey]?.getOrNull(direction).orEmpty()
                    val resolvedInitial = RibbonCommandCatalog.resolveShortcutValue(savedValue)
                    setText(if (resolvedInitial is RibbonCommandCatalog.ShortcutValue.Texto) resolvedInitial.text else "")
                    hint = UnexpectedGestureEngine.effectiveGlyphs(normalizedKey, emptyMap())
                        .firstOrNull { it.first == direction }
                        ?.let { entry ->
                            val glyph = RibbonCommandCatalog.displayGlyphForValue(entry.second, emptyMap())
                            if (glyph == "→|") "→| (Tab)" else glyph
                        }
                        .orEmpty()
                    setSelection(text.length)
                    contentDescription = directionLabels[direction]
                }
                lateinit var commandButton: Button
                fun updateCommandButton() {
                    val commandId = selectedCommands[direction]
                    commandButton.text = if (commandId != null) {
                        val label = commandLabelFor(commandId)
                        val icon = RibbonCommandCatalog.shortGlyphFor(label)
                        val cleanLabel = label.dropWhile { !it.isLetterOrDigit() }.trim()
                        if (cleanLabel.isBlank()) icon else "$icon $cleanLabel"
                    } else {
                        "Comando…"
                    }
                    val commandDesc = if (commandId != null) {
                        "Direção ${directionLabels[direction]} de ${key.uppercase()}: comando ${commandLabelFor(commandId)}"
                    } else {
                        "Direção ${directionLabels[direction]} de ${key.uppercase()}"
                    }
                    commandButton.contentDescription = commandDesc
                    field.contentDescription = commandDesc
                }
                field.addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        if (!settingFieldProgrammatically && !s.isNullOrBlank() && selectedCommands[direction] != null) {
                            selectedCommands[direction] = null
                            updateCommandButton()
                        }
                    }
                    override fun afterTextChanged(s: android.text.Editable?) {}
                })
                if (selectedCommands[direction] != null) {
                    field.contentDescription =
                        "Direção ${directionLabels[direction]} de ${key.uppercase()}: comando ${commandLabelFor(selectedCommands[direction])}"
                }
                commandButton = Button(this).apply {
                    textSize = 13f
                    isAllCaps = false
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    setPadding(dp(4), 0, dp(4), 0)
                    minHeight = dp(44)
                    background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
                    setTextColor(accentColor)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(40)
                    ).apply { setMargins(0, dp(4), 0, dp(4)) }
                    setOnClickListener {
                        showCommandPicker { pickedId ->
                            selectedCommands[direction] = pickedId
                            settingFieldProgrammatically = true
                            field.setText("")
                            settingFieldProgrammatically = false
                            updateCommandButton()
                        }
                    }
                }
                updateCommandButton()
                directionFields.add(field)
                cell.addView(field)
                cell.addView(commandButton)
                rowLayout.addView(cell)
            }
            root.addView(rowLayout)
        }

        // list_24_regular
        val longPressHeader = sectionHeader(0x102D9B, "•", "Ao segurar a tecla", "Lista da barra horizontal")
        root.addView(longPressHeader)
        val listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lateinit var refreshListRows: () -> Unit
        refreshListRows = {
            listContainer.removeAllViews()
            if (workingLongPress.isEmpty()) {
                listContainer.addView(TextView(this@ShortcutEditorActivity).apply {
                    text = "Nenhum item — ao salvar, volta ao padrão do mapa."
                    textSize = 12f
                    setTextColor(muted)
                })
            }
            workingLongPress.forEachIndexed { index, item ->
                val row = LinearLayout(this@ShortcutEditorActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(4), 0, dp(4))
                }
                row.addView(TextView(this@ShortcutEditorActivity).apply {
                    text = RibbonCommandCatalog.displayGlyphForValue(item, glyphsById)
                    textSize = 16f
                    setTextColor(ink)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                row.addView(Button(this@ShortcutEditorActivity).apply {
                    text = "Remover"
                    textSize = 13f
                    setTextColor(Color.parseColor(if (light) "#DC2626" else "#F87171"))
                    background = GradientDrawable().apply {
                        setColor(Color.TRANSPARENT)
                        cornerRadius = dp(12).toFloat()
                    }
                    minHeight = dp(40)
                    minWidth = dp(72)
                    contentDescription = "Remover $item"
                    setOnClickListener {
                        workingLongPress.removeAt(index)
                        longPressDirty = true
                        refreshListRows()
                    }
                })
                listContainer.addView(row)
            }
        }
        root.addView(listContainer)
        val newItemField = EditText(this).apply {
            hint = "Novo item ao segurar (opcional)"
            isSingleLine = true
            textSize = 16f
            minHeight = dp(48)
            filters = arrayOf(InputFilter.LengthFilter(6))
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = fieldBackground()
            setTextColor(ink)
            setHintTextColor(muted)
            contentDescription = "Novo item ao segurar"
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(8), 0, dp(8)) }
        }
        root.addView(newItemField)
        val addCommandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addCommandRow.addView(Button(this).apply {
            text = "Comando…"
            textSize = 14f
            isAllCaps = false
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setPadding(dp(4), 0, dp(4), 0)
            minHeight = dp(44)
            background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
            setTextColor(accentColor)
            contentDescription = "Adicionar comando à lista ao segurar"
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)
            ).apply { setMargins(dp(8), 0, 0, 0) }
            setOnClickListener {
                showCommandPicker { pickedId ->
                    val appended = UnexpectedGestureEngine.appendLongPressItem(
                        workingLongPress,
                        RibbonCommandCatalog.encodeCommandValue(pickedId)
                    )
                    if (appended == null) {
                        Toast.makeText(this@ShortcutEditorActivity, "Máximo de 12 itens ao segurar", Toast.LENGTH_SHORT).show()
                    } else {
                        workingLongPress = appended.toMutableList()
                        longPressDirty = true
                        refreshListRows()
                    }
                }
            }
        })
        root.addView(addCommandRow)
        refreshListRows()

        // ----- Roda circular: prévia + 24 slots editáveis (12 externos + 12 internos).
        // circle_24_regular
        val wheelHeader = sectionHeader(0x10120F, "•", "Roda circular", "24 setores: anéis externo e interno")
        root.addView(wheelHeader)
        root.addView(TextView(this).apply {
            text = "Os 24 setores da roda desta tecla, no sentido horário a partir do topo " +
                "(0 = topo, 3 = direita, 6 = baixo, 9 = esquerda). Sem roda salva, os setores " +
                "já vêm preenchidos com os atalhos atuais da tecla. Toque em Mover num setor " +
                "para trocá-lo com qualquer outra posição (anel interno ou externo)."
            textSize = 13f
            setTextColor(muted)
            setPadding(0, 0, 0, dp(8))
        })
        val wheelPreview = WheelPreviewView(this)
        wheelPreview.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(210)
        )
        wheelPreview.glyphsById = glyphsById
        wheelPreview.inkColor = ink
        wheelPreview.mutedColor = muted
        wheelPreview.accentColor = Color.parseColor("#2563EB")
        wheelPreview.surfaceColor = surfaceColor
        wheelPreview.borderColor = Color.parseColor(
            when {
                theme == "CinzaEscuro" -> "#363C44"
                light -> "#DADCE0"
                else -> "#41444D"
            }
        )
        root.addView(wheelPreview)
        // Sem override salvo, o editor já abre com os 24 atalhos atuais da tecla
        // (mesma conta do serviço em SuperKeyboardService: externos por bloco de
        // comandos + internos das 8 direções efetivas).
        if (!hasWheelOverride) {
            val outerIds = WorkshopGesturePolicy.wheelCommandBlock(
                pickerEntries.map { it[0] },
                WorkshopGesturePolicy.wheelKeyOrder(
                    KeyboardLayoutRowsCatalog.defaults(
                        0,
                        prefs.getString("layout", "QWERTY") ?: "QWERTY",
                        prefs.getString("language", "Português") ?: "Português",
                        prefs.getBoolean("show_accent_key", false),
                        prefs.getBoolean("show_language_key", false),
                        prefs.getBoolean("number_row_enabled", true),
                        0
                    ),
                    UnexpectedGestureEngine.mappedKeys
                ),
                normalizedKey
            )
            outerIds.forEachIndexed { slot, id ->
                workingWheel[slot] = id?.let { RibbonCommandCatalog.encodeCommandValue(it) } ?: ""
            }
            for (direction in 0..7) {
                val value = UnexpectedGestureEngine.customGlyphFor(normalizedKey, direction, directionOverrides)
                    ?: UnexpectedGestureEngine.specialDirectionKeyCode(normalizedKey, direction)
                        ?.let { RibbonCommandCatalog.encodeKeyValue(it) }
                    ?: UnexpectedGestureEngine.alternativesFor(normalizedKey).getOrNull(direction)
                        ?.takeIf { it.isNotBlank() }
                workingWheel[12 + WorkshopGesturePolicy.wheelDirectionSlice(direction)] = value ?: ""
            }
        }
        val wheelFields = MutableList<EditText?>(UnexpectedGestureEngine.WHEEL_SLOT_COUNT) { null }
        val wheelCommandButtons = MutableList<Button?>(UnexpectedGestureEngine.WHEEL_SLOT_COUNT) { null }
        val wheelCommandIds = MutableList<String?>(UnexpectedGestureEngine.WHEEL_SLOT_COUNT) { slot ->
            (RibbonCommandCatalog.resolveShortcutValue(workingWheel.getOrElse(slot) { "" })
                as? RibbonCommandCatalog.ShortcutValue.Comando)?.id
        }
        var settingWheelField = false
        val wheelArrows = listOf("↑", "·", "↗", "→", "·", "↘", "↓", "·", "↙", "←", "·", "↖")
        fun wheelSlotLabel(slot: Int): String =
            (if (slot < 12) "Ext " else "Int ") + (slot % 12) + " " + wheelArrows[slot % 12]
        val wheelDirectionNames = listOf(
            "↑ topo", "↗ topo-direita", "→ direita-cima", "→ direita",
            "↘ direita-baixo", "↘ baixo-direita", "↓ baixo", "↙ baixo-esquerda",
            "← esquerda-baixo", "← esquerda", "↖ esquerda-cima", "↖ cima-esquerda"
        )
        fun wheelSlotName(slot: Int): String =
            (if (slot < 12) "Externo " else "Interno ") + wheelDirectionNames[slot % 12]
        lateinit var refreshWheelPreview: () -> Unit
        lateinit var refreshWheelRow: (Int) -> Unit
        refreshWheelPreview = {
            wheelPreview.slots = workingWheel.toList()
            wheelPreview.invalidate()
        }
        refreshWheelRow = { slot ->
            val value = workingWheel.getOrElse(slot) { "" }
            val commandId = wheelCommandIds[slot]
            settingWheelField = true
            wheelFields[slot]?.let { field ->
                when {
                    commandId != null -> {
                        field.setText("")
                        field.hint = commandLabelFor(commandId)
                    }
                    value.isNotBlank() -> {
                        val resolved = RibbonCommandCatalog.resolveShortcutValue(value)
                        field.setText(
                            if (resolved is RibbonCommandCatalog.ShortcutValue.Texto) resolved.text else ""
                        )
                        field.hint = if (resolved is RibbonCommandCatalog.ShortcutValue.Key) {
                            RibbonCommandCatalog.displayGlyphForValue(value, glyphsById)
                        } else ""
                    }
                    else -> {
                        field.setText("")
                        field.hint = ""
                    }
                }
            }
            settingWheelField = false
            wheelCommandButtons[slot]?.let { button ->
                button.text = if (commandId != null) {
                    val label = commandLabelFor(commandId)
                    val icon = RibbonCommandCatalog.shortGlyphFor(label)
                    val cleanLabel = label.dropWhile { !it.isLetterOrDigit() }.trim()
                    if (cleanLabel.isBlank()) icon else "$icon $cleanLabel"
                } else "⌘"
                button.contentDescription = if (commandId != null) {
                    "Comando do setor ${wheelSlotLabel(slot)}: ${commandLabelFor(commandId)}"
                } else {
                    "Escolher comando do setor ${wheelSlotLabel(slot)}"
                }
            }
        }
        for (ring in 0..1) {
            root.addView(TextView(this).apply {
                text = if (ring == 0) "Anel externo (12)" else "Anel interno (12)"
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(muted)
                setPadding(0, dp(12), 0, dp(2))
            })
            for (sector in 0..11) {
                val slot = ring * 12 + sector
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(TextView(this@ShortcutEditorActivity).apply {
                    text = wheelSlotLabel(slot)
                    textSize = 11f
                    setTextColor(muted)
                    layoutParams = LinearLayout.LayoutParams(
                        dp(52), ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                })
                val field = EditText(this).apply {
                    isSingleLine = true
                    textSize = 14f
                    minHeight = dp(38)
                    filters = arrayOf(InputFilter.LengthFilter(6))
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                    background = fieldBackground()
                    setTextColor(ink)
                    setHintTextColor(muted)
                    layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f)
                    contentDescription = "Atalho do setor ${wheelSlotLabel(slot)}"
                }
                field.addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        if (settingWheelField) return
                        workingWheel[slot] = s?.toString().orEmpty()
                        if (!s.isNullOrBlank() && wheelCommandIds[slot] != null) {
                            wheelCommandIds[slot] = null
                            wheelCommandButtons[slot]?.let { button ->
                                button.text = "⌘"
                                button.contentDescription = "Escolher comando do setor ${wheelSlotLabel(slot)}"
                            }
                        }
                        refreshWheelPreview()
                    }
                    override fun afterTextChanged(s: android.text.Editable?) {}
                })
                wheelFields[slot] = field
                row.addView(field)
                val commandButton = Button(this).apply {
                    text = "⌘"
                    textSize = 14f
                    isAllCaps = false
                    minHeight = dp(42)
                    minWidth = dp(40)
                    setPadding(dp(2), 0, dp(2), 0)
                    background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
                    setTextColor(accentColor)
                    setOnClickListener {
                        showCommandPicker { pickedId ->
                            wheelCommandIds[slot] = pickedId
                            workingWheel[slot] = RibbonCommandCatalog.encodeCommandValue(pickedId)
                            refreshWheelRow(slot)
                            refreshWheelPreview()
                        }
                    }
                }
                wheelCommandButtons[slot] = commandButton
                row.addView(commandButton)
                row.addView(Button(this).apply {
                    text = "✕"
                    textSize = 13f
                    isAllCaps = false
                    minHeight = dp(42)
                    minWidth = dp(34)
                    setPadding(dp(2), 0, dp(2), 0)
                    background = GradientDrawable().apply {
                        setColor(Color.TRANSPARENT)
                        cornerRadius = dp(10).toFloat()
                    }
                    setTextColor(muted)
                    contentDescription = "Limpar setor ${wheelSlotLabel(slot)} da roda"
                    setOnClickListener {
                        wheelCommandIds[slot] = null
                        workingWheel[slot] = ""
                        refreshWheelRow(slot)
                        refreshWheelPreview()
                    }
                })
                row.addView(Button(this).apply {
                    text = "Mover"
                    textSize = 13f
                    isAllCaps = false
                    minHeight = dp(42)
                    minWidth = dp(58)
                    setPadding(dp(2), 0, dp(2), 0)
                    background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
                    setTextColor(ink)
                    contentDescription = "Mover setor ${wheelSlotLabel(slot)} para outra posição da roda"
                    setOnClickListener {
                        val destinations = Array(UnexpectedGestureEngine.WHEEL_SLOT_COUNT) { destination ->
                            wheelSlotName(destination) + if (destination == slot) " • atual" else ""
                        }
                        android.app.AlertDialog.Builder(this@ShortcutEditorActivity)
                            .setTitle("Mover ${wheelSlotName(slot)} para…")
                            .setItems(destinations) { _, destination ->
                                if (destination != slot) {
                                    val value = workingWheel[slot]
                                    workingWheel[slot] = workingWheel[destination]
                                    workingWheel[destination] = value
                                    val command = wheelCommandIds[slot]
                                    wheelCommandIds[slot] = wheelCommandIds[destination]
                                    wheelCommandIds[destination] = command
                                    refreshWheelRow(slot)
                                    refreshWheelRow(destination)
                                    refreshWheelPreview()
                                }
                            }
                            .setNegativeButton("Cancelar", null)
                            .show()
                    }
                })
                root.addView(row)
                refreshWheelRow(slot)
            }
        }
        refreshWheelPreview()

        // ----- Grade em tela inteira: 10 × 16 casas editáveis.
        // grid_24_regular
        val gridHeader = sectionHeader(0x102650, "•", "Grade em tela inteira", "10 colunas × 16 linhas")
        root.addView(gridHeader)
        root.addView(TextView(this).apply {
            text = "As 160 casas (10 colunas × 16 linhas) que aparecem ao segurar a tecla " +
                "no modo Grade. Toque numa casa para trocar o texto/comando; " +
                "casa sem edição mantém o padrão (atalhos da tecla, comandos e favoritos)."
            textSize = 13f
            setTextColor(muted)
            setPadding(0, 0, 0, dp(8))
        })
        val gridDefaults: List<String?> = run {
            val values = mutableListOf<String?>()
            values += workingLongPress
            values += pickerEntries.map { RibbonCommandCatalog.encodeCommandValue(it[0]) }
            values += prefs.getStringSet("favorite_characters_v1", emptySet()).orEmpty()
            List(UnexpectedGestureEngine.GRID_CELL_COUNT) { values.getOrNull(it) }
        }
        val gridCellButtons = mutableListOf<Button>()
        fun refreshGridCell(index: Int) {
            val button = gridCellButtons.getOrNull(index) ?: return
            val custom = workingGrid.getOrNull(index).orEmpty()
            val effective = custom.ifBlank { gridDefaults.getOrNull(index).orEmpty() }
            button.text = if (effective.isBlank()) "·"
                else RibbonCommandCatalog.displayGlyphForValue(effective, glyphsById)
            button.alpha = if (custom.isBlank()) 0.75f else 1f
            button.contentDescription = "Casa ${index + 1} da grade: ${button.text}"
        }
        for (rowIndex in 0 until 16) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (colIndex in 0 until 10) {
                val index = rowIndex * 10 + colIndex
                val button = Button(this).apply {
                    isAllCaps = false
                    textSize = 12f
                    maxLines = 1
                    minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0
                    setPadding(dp(1), dp(1), dp(1), dp(1))
                    setTextColor(ink)
                    background = GradientDrawable().apply {
                        setColor(cellColor)
                        cornerRadius = dp(8).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                        setMargins(dp(2), dp(2), dp(2), dp(2))
                    }
                    setOnClickListener {
                        val field = EditText(this@ShortcutEditorActivity).apply {
                            hint = "Texto da casa ${index + 1}"
                            isSingleLine = true
                            setText(
                                workingGrid.getOrNull(index).orEmpty()
                                    .takeIf {
                                        RibbonCommandCatalog.resolveShortcutValue(it) is
                                            RibbonCommandCatalog.ShortcutValue.Texto
                                    }.orEmpty()
                            )
                            setSelection(text.length)
                            setPadding(dp(12), dp(12), dp(12), dp(12))
                            background = fieldBackground()
                            setTextColor(ink)
                            setHintTextColor(muted)
                            contentDescription = "Texto da casa ${index + 1} da grade"
                        }
                        android.app.AlertDialog.Builder(this@ShortcutEditorActivity)
                            .setTitle("Casa ${index + 1} da grade")
                            .setView(field)
                            .setPositiveButton("Salvar casa") { _, _ ->
                                workingGrid[index] = field.text.toString().trim().take(12)
                                refreshGridCell(index)
                            }
                            .setNeutralButton("Comando…") { _, _ ->
                                showCommandPicker { pickedId ->
                                    workingGrid[index] =
                                        RibbonCommandCatalog.encodeCommandValue(pickedId)
                                    refreshGridCell(index)
                                }
                            }
                            .setNegativeButton("Padrão") { _, _ ->
                                workingGrid[index] = ""
                                refreshGridCell(index)
                            }
                            .show()
                    }
                }
                gridCellButtons += button
                row.addView(button)
            }
            root.addView(row)
        }
        gridCellButtons.indices.forEach { refreshGridCell(it) }

        addEditorTab("Direções") { directionsHeader }
        addEditorTab("Barra") { longPressHeader }
        addEditorTab("Roda") { wheelHeader }
        addEditorTab("Grade") { gridHeader }

        fun persistAndBroadcast(): Boolean {
            val savedDirections = prefs.edit()
                .putStringSet(
                    "workshop_gesture_shortcuts_v1",
                    UnexpectedGestureEngine.encodeDirectionOverrides(directionOverrides)
                ).commit()
            if (!savedDirections) return false
            if (longPressDirty) {
                val savedLongPress = prefs.edit()
                    .putStringSet(
                        "workshop_longpress_alternatives_v1",
                        UnexpectedGestureEngine.encodeLongPressOverrides(longPressOverrides)
                    ).commit()
                if (!savedLongPress) return false
            }
            val savedWheel = prefs.edit()
                .putStringSet(
                    "workshop_wheel_overrides_v1",
                    UnexpectedGestureEngine.encodeWheelOverrides(wheelOverrides)
                ).commit()
            if (!savedWheel) return false
            val savedGrid = prefs.edit()
                .putStringSet(
                    "workshop_grid_overrides_v1",
                    UnexpectedGestureEngine.encodeGridOverrides(gridOverrides)
                ).commit()
            if (!savedGrid) return false
            sendBroadcast(Intent(WorkshopBackupActivity.ACTION_CONFIG_RESTORED).setPackage(packageName))
            return true
        }

        root.addView(styledButton(0x103E80, "✓", "Salvar", filled = true).apply { // save_24_regular
            setOnClickListener {
                val previousDirections = directionOverrides[normalizedKey]?.toList()
                val previousLongPress = longPressOverrides[normalizedKey]?.toList()
                val previousWheel = wheelOverrides[normalizedKey]?.toList()
                val previousDirty = longPressDirty
                val values = directionFields.mapIndexed { direction, field ->
                    selectedCommands[direction]?.let { RibbonCommandCatalog.encodeCommandValue(it) }
                        ?: field.text.toString().trim().take(6)
                }
                if (values.all { it.isBlank() }) {
                    directionOverrides.remove(normalizedKey)
                } else {
                    directionOverrides[normalizedKey] = values.toMutableList()
                }
                if (workingWheel.all { it.isBlank() }) {
                    wheelOverrides.remove(normalizedKey)
                } else {
                    wheelOverrides[normalizedKey] = workingWheel.toMutableList()
                }
                if (workingGrid.all { it.isBlank() }) {
                    gridOverrides.remove(normalizedKey)
                } else {
                    gridOverrides[normalizedKey] = workingGrid.toMutableList()
                }
                val newItem = newItemField.text.toString().trim().take(6)
                var longPressProblem: String? = null
                if (newItem.isNotBlank()) {
                    val appended = UnexpectedGestureEngine.appendLongPressItem(workingLongPress, newItem)
                    if (appended == null) {
                        longPressProblem = "Máximo de 12 itens ao segurar"
                    } else {
                        longPressOverrides[normalizedKey] = appended.toMutableList()
                        workingLongPress = appended.toMutableList()
                        longPressDirty = true
                    }
                } else if (longPressDirty) {
                    if (workingLongPress.isEmpty()) longPressOverrides.remove(normalizedKey)
                    else longPressOverrides[normalizedKey] = workingLongPress.toMutableList()
                }
                if (persistAndBroadcast()) {
                    Toast.makeText(this@ShortcutEditorActivity, longPressProblem ?: "Atalhos salvos", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    if (previousDirections == null) directionOverrides.remove(normalizedKey)
                    else directionOverrides[normalizedKey] = previousDirections.toMutableList()
                    if (previousDirty || longPressDirty) {
                        if (previousLongPress == null) longPressOverrides.remove(normalizedKey)
                        else longPressOverrides[normalizedKey] = previousLongPress.toMutableList()
                    }
                    if (previousWheel == null) wheelOverrides.remove(normalizedKey)
                    else wheelOverrides[normalizedKey] = previousWheel.toMutableList()
                    longPressDirty = previousDirty
                    Toast.makeText(this@ShortcutEditorActivity, "Não foi possível salvar os atalhos", Toast.LENGTH_SHORT).show()
                }
            }
        })
        root.addView(styledButton(0x100697, "↩", "Restaurar atalhos desta tecla", filled = false).apply { // arrow_undo_24_regular
            setOnClickListener {
                val previousDirections = directionOverrides[normalizedKey]?.toList()
                val previousLongPress = longPressOverrides[normalizedKey]?.toList()
                val previousWheel = wheelOverrides[normalizedKey]?.toList()
                directionOverrides.remove(normalizedKey)
                longPressOverrides.remove(normalizedKey)
                wheelOverrides.remove(normalizedKey)
                gridOverrides.remove(normalizedKey)
                val wasDirty = longPressDirty
                longPressDirty = true
                if (persistAndBroadcast()) {
                    Toast.makeText(this@ShortcutEditorActivity, "Atalhos restaurados", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    if (previousDirections != null) directionOverrides[normalizedKey] = previousDirections.toMutableList()
                    if (previousLongPress != null) longPressOverrides[normalizedKey] = previousLongPress.toMutableList()
                    if (previousWheel != null) wheelOverrides[normalizedKey] = previousWheel.toMutableList()
                    longPressDirty = wasDirty
                    Toast.makeText(this@ShortcutEditorActivity, "Não foi possível salvar", Toast.LENGTH_SHORT).show()
                }
            }
        })
        root.addView(styledButton(0x101999, "✕", "Restaurar todos os atalhos", filled = false).apply { // delete_24_regular
            setOnClickListener {
                android.app.AlertDialog.Builder(this@ShortcutEditorActivity)
                    .setTitle("Restaurar todos os atalhos?")
                    .setMessage("Todos os textos customizados de direções, de long-press, da roda e da grade serão apagados.")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Restaurar") { _, _ ->
                        val backupDirections = directionOverrides.mapValues { it.value.toMutableList() }
                        val backupLongPress = longPressOverrides.mapValues { it.value.toMutableList() }
                        val backupWheel = wheelOverrides.mapValues { it.value.toMutableList() }
                        directionOverrides.clear()
                        longPressOverrides.clear()
                        wheelOverrides.clear()
                        gridOverrides.clear()
                        longPressDirty = true
                        if (persistAndBroadcast()) {
                            Toast.makeText(this@ShortcutEditorActivity, "Todos os atalhos restaurados", Toast.LENGTH_SHORT).show()
                            finish()
                        } else {
                            directionOverrides.clear()
                            directionOverrides.putAll(backupDirections)
                            longPressOverrides.clear()
                            longPressOverrides.putAll(backupLongPress)
                            wheelOverrides.clear()
                            wheelOverrides.putAll(backupWheel)
                            Toast.makeText(this@ShortcutEditorActivity, "Não foi possível salvar", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .show()
            }
        })
        root.addView(styledButton(0x101B23, "✕", "Cancelar", filled = false).apply { // dismiss_24_regular
            setOnClickListener { finish() }
        })

        editorScroll = ScrollView(this).apply { addView(root) }
        setContentView(editorScroll)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(surfaceColor))
    }
}

/** Prévia simples da roda dupla do editor: 2 anéis × 12 fatias com os 24 slots. */
private class WheelPreviewView(context: android.content.Context) : View(context) {
    var slots: List<String> = List(UnexpectedGestureEngine.WHEEL_SLOT_COUNT) { "" }
    var glyphsById: Map<String, String> = emptyMap()
    var inkColor: Int = Color.BLACK
    var mutedColor: Int = Color.GRAY
    var accentColor: Int = Color.BLUE
    var surfaceColor: Int = Color.WHITE
    var borderColor: Int = Color.GRAY

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val centerX = width / 2f
        val centerY = height / 2f
        val radius = minOf(width, height) / 2f - 6f
        if (radius <= 0f) return
        val dead = radius * 0.26f
        val split = radius * 0.60f
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.color = surfaceColor
        canvas.drawCircle(centerX, centerY, radius, paint)
        val outerRect = android.graphics.RectF(
            centerX - radius, centerY - radius, centerX + radius, centerY + radius
        )
        val innerRect = android.graphics.RectF(
            centerX - split, centerY - split, centerX + split, centerY + split
        )
        for (sector in 0..11) {
            val outerValue = slots.getOrNull(sector).orEmpty()
            paint.color = if (outerValue.isBlank()) borderColor else accentColor
            paint.alpha = if (outerValue.isBlank()) 40 else 80
            canvas.drawArc(outerRect, -90f + sector * 30f + 0.5f, 29f, true, paint)
            val innerValue = slots.getOrNull(12 + sector).orEmpty()
            paint.color = if (innerValue.isBlank()) borderColor else accentColor
            paint.alpha = if (innerValue.isBlank()) 40 else 80
            canvas.drawArc(innerRect, -90f + sector * 30f + 0.5f, 29f, true, paint)
        }
        paint.alpha = 220
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = borderColor
        for (sector in 0..11) {
            val angle = Math.toRadians((-90 + sector * 30).toDouble())
            canvas.drawLine(
                centerX + (dead * kotlin.math.cos(angle)).toFloat(),
                centerY + (dead * kotlin.math.sin(angle)).toFloat(),
                centerX + (radius * kotlin.math.cos(angle)).toFloat(),
                centerY + (radius * kotlin.math.sin(angle)).toFloat(),
                paint
            )
        }
        canvas.drawCircle(centerX, centerY, split, paint)
        canvas.drawCircle(centerX, centerY, radius, paint)
        paint.style = android.graphics.Paint.Style.FILL
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, 10f, resources.displayMetrics
        )
        fun drawRing(ringOffset: Int, middleRadius: Float) {
            for (sector in 0..11) {
                val value = slots.getOrNull(ringOffset + sector).orEmpty()
                if (value.isBlank()) continue
                val display = RibbonCommandCatalog.displayGlyphForValue(value, glyphsById)
                val angle = Math.toRadians((-90 + sector * 30 + 15).toDouble())
                val x = centerX + (middleRadius * kotlin.math.cos(angle)).toFloat()
                val y = centerY + (middleRadius * kotlin.math.sin(angle)).toFloat()
                paint.color = inkColor
                val metrics = paint.fontMetrics
                canvas.drawText(
                    display.take(4), x, y - (metrics.ascent + metrics.descent) / 2f, paint
                )
            }
        }
        drawRing(0, (split + radius) / 2f)
        drawRing(12, (dead + split) / 2f)
        paint.color = mutedColor
        paint.alpha = 60
        canvas.drawCircle(centerX, centerY, dead, paint)
    }
}

// ---------------------------------------------------------------------------
// Android TV Remote v2 — certificado, cliente TLS e descoberta NSD.
//
// Camada de protocolo pura: TvRemoteProtocol em WorkshopDiagnostics.kt.
// Aqui: identidade RSA autoassinada (DER manual, sem dependências),
// TvRemoteClient (pareamento 6467 + controle 6466) e TvDiscovery
// (_androidtvremote2._tcp). A UI (tela dedicada de controle de TV) guarda
// certificateDer/privateKeyPkcs8 nas preferências e chama esta API;
// nenhum comando de barra/faixa/roda/grade é registrado aqui.
//
// Permissões: o manifest gerado hoje tem INTERNET/RECORD_AUDIO/VIBRATE.
// INTERNET basta para os sockets TLS. Para a descoberta NSD recomenda-se
// acrescentar ACCESS_NETWORK_STATE, ACCESS_WIFI_STATE e
// CHANGE_WIFI_MULTICAST_STATE (todas normais, sem diálogo) — sem elas a
// descoberta pode não enxergar a TV em alguns aparelhos; o pareamento/
// controle por IP digitado funciona só com INTERNET.
// ---------------------------------------------------------------------------

/** Identidade do cliente: certificado DER + chave privada PKCS#8. */
class TvIdentity(
    val certificateDer: ByteArray,
    val privateKeyPkcs8: ByteArray
)

object TvCertificate {
    /**
     * Gera RSA-2048 autoassinado (SHA256withRSA, DER manual):
     * CN único "<baseName> <sufixo aleatório>", basicConstraints
     * CA:TRUE crítico, SAN DNS:localhost, validade de 10 anos
     * (começando 1 dia atrás, para relógios adiantados), serial
     * aleatório positivo. A TV identifica o cliente por este
     * certificado: gerar uma vez, persistir e reusar — trocar o
     * certificado exige parear de novo.
     */
    fun generate(baseName: String = "Teclado Barra Pro"): TvIdentity {
        val keyPair = java.security.KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048, java.security.SecureRandom())
        }.generateKeyPair()
        val suffix = TvRemoteProtocol.bytesToHex(
            ByteArray(4).also { java.security.SecureRandom().nextBytes(it) }
        )
        val commonName = "$baseName $suffix"
        val name = derName(commonName)
        val now = System.currentTimeMillis()
        val notBefore = java.util.Date(now - 24L * 60 * 60 * 1000)
        val notAfter = java.util.Date(now + 10L * 365 * 24 * 60 * 60 * 1000)
        val serial = java.math.BigInteger(63, java.security.SecureRandom())
            .add(java.math.BigInteger.ONE)
        val algorithmId = derSequence(
            derOid(intArrayOf(1, 2, 840, 113549, 1, 1, 11)) + derNull()
        )
        val extensions = derSequence(
            // basicConstraints CA:TRUE, crítico
            derSequence(
                derOid(intArrayOf(2, 5, 29, 19)) + derBoolean(true) +
                    derOctetString(derSequence(derBoolean(true)))
            ) +
                // keyUsage: digitalSignature | keyEncipherment | keyCertSign, crítico
                derSequence(
                    derOid(intArrayOf(2, 5, 29, 15)) + derBoolean(true) +
                        derOctetString(derBitString(byteArrayOf(0xA4.toByte()), unusedBits = 2))
                ) +
                // subjectAltName DNS:localhost
                derSequence(
                    derOid(intArrayOf(2, 5, 29, 17)) +
                        derOctetString(
                            derSequence(derTlv(0x82, "localhost".toByteArray(Charsets.US_ASCII)))
                        )
                )
        )
        val tbs = derSequence(
            derTlv(0xA0, derInteger(java.math.BigInteger.valueOf(2))) + // versão v3
                derInteger(serial) +
                algorithmId +
                name + // issuer
                derSequence(derTime(notBefore) + derTime(notAfter)) +
                name + // subject
                keyPair.public.encoded + // subjectPublicKeyInfo já é DER
                derTlv(0xA3, extensions)
        )
        val signature = java.security.Signature.getInstance("SHA256withRSA").apply {
            initSign(keyPair.private)
            update(tbs)
        }.sign()
        val certificate = derSequence(
            tbs + algorithmId + derBitString(signature, unusedBits = 0)
        )
        return TvIdentity(certificate, keyPair.private.encoded)
    }

    fun loadCertificate(certificateDer: ByteArray): java.security.cert.X509Certificate =
        java.security.cert.CertificateFactory.getInstance("X.509")
            .generateCertificate(java.io.ByteArrayInputStream(certificateDer))
            as java.security.cert.X509Certificate

    fun loadPrivateKey(privateKeyPkcs8: ByteArray): java.security.PrivateKey =
        java.security.KeyFactory.getInstance("RSA")
            .generatePrivate(java.security.spec.PKCS8EncodedKeySpec(privateKeyPkcs8))

    /** Modulus/exponent RSA de um certificado, no formato do secret. */
    fun rsaModulusExponent(
        certificate: java.security.cert.X509Certificate
    ): Pair<ByteArray, ByteArray> {
        val publicKey = certificate.publicKey as java.security.interfaces.RSAPublicKey
        return TvRemoteProtocol.rsaUnsignedBytes(publicKey.modulus) to
            TvRemoteProtocol.rsaUnsignedBytes(publicKey.publicExponent)
    }

    internal fun sslContext(
        identity: TvIdentity,
        trustManager: CapturingTrustManager
    ): javax.net.ssl.SSLContext {
        val password = "teclado-tv".toCharArray()
        val keyStore = java.security.KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry(
                "tv", loadPrivateKey(identity.privateKeyPkcs8), password,
                arrayOf(loadCertificate(identity.certificateDer))
            )
        }
        val keyManagerFactory = javax.net.ssl.KeyManagerFactory.getInstance(
            javax.net.ssl.KeyManagerFactory.getDefaultAlgorithm()
        ).apply { init(keyStore, password) }
        return javax.net.ssl.SSLContext.getInstance("TLS").apply {
            init(keyManagerFactory.keyManagers, arrayOf(trustManager), null)
        }
    }

    // ---- DER mínimo -------------------------------------------------------

    private fun derLength(length: Int): ByteArray = when {
        length < 128 -> byteArrayOf(length.toByte())
        length < 256 -> byteArrayOf(0x81.toByte(), length.toByte())
        else -> byteArrayOf(
            0x82.toByte(), (length ushr 8).toByte(), (length and 0xFF).toByte()
        )
    }

    private fun derTlv(tag: Int, content: ByteArray): ByteArray =
        byteArrayOf(tag.toByte()) + derLength(content.size) + content

    private fun derSequence(content: ByteArray): ByteArray = derTlv(0x30, content)

    private fun derSet(content: ByteArray): ByteArray = derTlv(0x31, content)

    private fun derInteger(value: java.math.BigInteger): ByteArray =
        derTlv(0x02, value.toByteArray())

    private fun derBoolean(value: Boolean): ByteArray =
        derTlv(0x01, byteArrayOf(if (value) 0xFF.toByte() else 0))

    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)

    private fun derOctetString(content: ByteArray): ByteArray = derTlv(0x04, content)

    private fun derBitString(content: ByteArray, unusedBits: Int): ByteArray =
        derTlv(0x03, byteArrayOf(unusedBits.toByte()) + content)

    private fun derOid(arcs: IntArray): ByteArray {
        val body = ArrayList<Byte>()
        body.add((arcs[0] * 40 + arcs[1]).toByte())
        for (arc in arcs.drop(2)) {
            val encoded = ArrayList<Byte>()
            var value = arc
            encoded.add((value and 0x7F).toByte())
            value = value ushr 7
            while (value > 0) {
                encoded.add(((value and 0x7F) or 0x80).toByte())
                value = value ushr 7
            }
            body.addAll(encoded.reversed())
        }
        return derTlv(0x06, ByteArray(body.size) { body[it] })
    }

    private fun derName(commonName: String): ByteArray = derSequence(
        derSet(
            derSequence(
                derOid(intArrayOf(2, 5, 4, 3)) +
                    derTlv(0x0C, commonName.toByteArray(Charsets.UTF_8)) // UTF8String
            )
        )
    )

    /** UTCTime para 1950–2049, GeneralizedTime fora disso (regra do X.509). */
    private fun derTime(date: java.util.Date): ByteArray {
        val calendar = java.util.Calendar.getInstance(
            java.util.TimeZone.getTimeZone("UTC")
        ).apply { time = date }
        val year = calendar.get(java.util.Calendar.YEAR)
        val rest = "%02d%02d%02d%02d%02dZ".format(
            calendar.get(java.util.Calendar.MONTH) + 1,
            calendar.get(java.util.Calendar.DAY_OF_MONTH),
            calendar.get(java.util.Calendar.HOUR_OF_DAY),
            calendar.get(java.util.Calendar.MINUTE),
            calendar.get(java.util.Calendar.SECOND)
        )
        return if (year in 1950..2049) {
            derTlv(0x17, ("%02d".format(year % 100) + rest).toByteArray(Charsets.US_ASCII))
        } else {
            derTlv(0x18, ("%04d".format(year) + rest).toByteArray(Charsets.US_ASCII))
        }
    }
}

/**
 * Aceita o certificado autoassinado da TV (é assim que o protocolo
 * funciona: a confiança vem do pareamento) e guarda a cadeia recebida,
 * da qual sai o modulus/exponent do servidor para o secret.
 */
class CapturingTrustManager : javax.net.ssl.X509TrustManager {
    @Volatile
    var serverChain: Array<java.security.cert.X509Certificate>? = null
        private set

    override fun checkClientTrusted(
        chain: Array<java.security.cert.X509Certificate>?,
        authType: String?
    ) = Unit

    override fun checkServerTrusted(
        chain: Array<java.security.cert.X509Certificate>?,
        authType: String?
    ) {
        if (!chain.isNullOrEmpty()) serverChain = chain
    }

    override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
}

enum class TvConnectionState {
    DISCONNECTED, PAIRING, AWAITING_CODE, CONNECTING, CONNECTED, ERROR
}

data class TvVolume(val level: Int, val max: Int, val muted: Boolean)

/**
 * Cliente do Android TV Remote v2. Um objeto = uma TV por vez.
 * Todos os callbacks são chamados em thread de fundo — a UI deve
 * postar para a main thread (runOnUiThread/Handler) antes de tocar
 * em views. Métodos de envio retornam false se não houver sessão
 * (ou, no sendText, texto vazio); teclas/texto enviados nos ~500 ms
 * após o remote_start ficam em fila e saem quando a sessão abre,
 * porque teclas imediatas se perdem em algumas TVs.
 */
class TvRemoteClient(
    private val onState: (TvConnectionState) -> Unit = {},
    private val onError: (String) -> Unit = {},
    private val onVolume: (TvVolume) -> Unit = {},
    private val onPower: (Boolean) -> Unit = {},
    private val onCurrentApp: (String) -> Unit = {},
    private val onTextField: (String) -> Unit = {}
) {
    @Volatile
    var state: TvConnectionState = TvConnectionState.DISCONNECTED
        private set

    /** true só depois do remote_start + ~500 ms (sessão pronta p/ teclas). */
    @Volatile
    var isConnected: Boolean = false
        private set

    @Volatile
    var isPoweredOn: Boolean? = null
        private set

    @Volatile
    var volume: TvVolume? = null
        private set

    @Volatile
    var currentApp: String = ""
        private set

    @Volatile
    var textFieldValue: String = ""
        private set

    @Volatile
    var deviceModel: String = ""
        private set

    @Volatile
    var deviceVendor: String = ""
        private set

    /** Features negociadas (desejadas ∩ anunciadas pela TV). */
    @Volatile
    var activeFeatures: Int = 0
        private set

    private val lock = Any()
    private var sessionId = 0
    // Escrita de rede NUNCA na thread chamadora (cliques vêm da main
    // thread do IME: escrever direto no socket travava/fechava o app
    // quando a TV demorava). Uma thread escritora drena a fila em ordem;
    // cada item carrega sessão + stream para descartar escrita velha.
    private data class TvWrite(val session: Int, val out: java.io.OutputStream, val payload: ByteArray)
    private val writeQueue = java.util.concurrent.LinkedBlockingQueue<TvWrite>()
    @Volatile private var writerStarted = false
    @Volatile private var errorNotifiedSession = -1
    private var socket: javax.net.ssl.SSLSocket? = null
    private var output: java.io.OutputStream? = null
    private var ready = false
    private val pendingWrites = ArrayList<ByteArray>()
    private var pairingCodeLatch: java.util.concurrent.CountDownLatch? = null
    private var pairingSecret: ByteArray? = null
    private var pairingClientModulus: ByteArray? = null
    private var pairingClientExponent: ByteArray? = null
    private var pairingServerModulus: ByteArray? = null
    private var pairingServerExponent: ByteArray? = null

    // Counters do IME: os vivos vêm do remote_ime_key_inject; os do
    // remote_ime_batch_edit recebido são reserva (em hardware real eles
    // chegam parados em 1/1, segundo relatos de implementações).
    @Volatile
    private var imeCounterFromKeyInject: Int? = null

    @Volatile
    private var fieldCounterFromKeyInject: Int? = null

    @Volatile
    private var imeCounterFromBatchEdit = 0

    @Volatile
    private var fieldCounterFromBatchEdit = 0

    /** Callback da UI nunca derruba a thread de rede (nem o IME). */
    private fun safeCallback(block: () -> Unit) {
        try { block() } catch (_: Exception) { }
    }

    private fun notifyError(session: Int, message: String, handler: (String) -> Unit = onError) {
        synchronized(lock) {
            if (errorNotifiedSession == session) return
            errorNotifiedSession = session
        }
        safeCallback { handler(message) }
    }

    private fun setState(newState: TvConnectionState) {
        state = newState
        safeCallback { onState(newState) }
    }

    private fun ensureWriter() {
        if (writerStarted) return
        synchronized(lock) {
            if (writerStarted) return
            writerStarted = true
        }
        Thread({
            while (true) {
                val item = try { writeQueue.take() } catch (_: InterruptedException) { continue }
                val stale = synchronized(lock) { item.session != sessionId }
                if (stale) continue
                try {
                    item.out.write(TvRemoteProtocol.frame(item.payload))
                    item.out.flush()
                } catch (e: Exception) {
                    val current = synchronized(lock) { item.session == sessionId }
                    if (current) {
                        closeSocket()
                        setState(TvConnectionState.ERROR)
                        notifyError(item.session, e.message ?: "falha ao enviar para a TV")
                    }
                }
            }
        }, "tv-writer").apply { isDaemon = true }.start()
    }

    // ---- pareamento --------------------------------------------------------

    /**
     * Pareia com a TV em [host] (porta 6467). Fluxo: request→ack,
     * options→options da TV, configuration→ack (a TV mostra o código
     * de 6 hex; [onCodeRequested] é chamado), aí a UI coleta o código
     * e chama [submitPairingCode]; secret→secret_ack chama [onPaired].
     * Depois de pareado, feche e use [connect] com a mesma identidade.
     */
    fun startPairing(
        host: String,
        identity: TvIdentity,
        clientName: String,
        onCodeRequested: () -> Unit,
        onPaired: () -> Unit,
        onError: (String) -> Unit
    ) {
        val session = beginSession()
        setState(TvConnectionState.PAIRING)
        Thread({
            try {
                val trustManager = CapturingTrustManager()
                val sslSocket = openTlsSocket(
                    host, TvRemoteProtocol.PAIRING_PORT, identity, trustManager
                )
                synchronized(lock) {
                    if (session != sessionId) {
                        sslSocket.close()
                        return@Thread
                    }
                    socket = sslSocket
                    output = sslSocket.outputStream
                }
                sslSocket.soTimeout = 15_000
                val input = sslSocket.inputStream
                val decoder = TvRemoteProtocol.FrameDecoder()

                writeFramed(TvRemoteProtocol.pairingRequest(clientName))
                expectPairing(input, decoder, TvRemoteProtocol.PAIRING_REQUEST_ACK)

                writeFramed(TvRemoteProtocol.pairingOptions())
                expectPairing(input, decoder, TvRemoteProtocol.PAIRING_OPTION)

                // Modulus/exponent dos dois lados para o secret.
                val clientCertificate = TvCertificate.loadCertificate(identity.certificateDer)
                val (clientModulus, clientExponent) =
                    TvCertificate.rsaModulusExponent(clientCertificate)
                val serverCertificate = trustManager.serverChain?.firstOrNull()
                    ?: (sslSocket.session.peerCertificates.firstOrNull()
                        as? java.security.cert.X509Certificate)
                    ?: throw IllegalStateException("TV não apresentou certificado")
                val (serverModulus, serverExponent) =
                    TvCertificate.rsaModulusExponent(serverCertificate)
                synchronized(lock) {
                    pairingClientModulus = clientModulus
                    pairingClientExponent = clientExponent
                    pairingServerModulus = serverModulus
                    pairingServerExponent = serverExponent
                    pairingSecret = null
                    pairingCodeLatch = java.util.concurrent.CountDownLatch(1)
                }

                writeFramed(TvRemoteProtocol.pairingConfiguration())
                expectPairing(input, decoder, TvRemoteProtocol.PAIRING_CONFIGURATION_ACK)

                setState(TvConnectionState.AWAITING_CODE)
                safeCallback { onCodeRequested() }
                val latch = synchronized(lock) { pairingCodeLatch }
                val submitted = latch?.await(180, java.util.concurrent.TimeUnit.SECONDS)
                    ?: false
                if (!submitted) throw IllegalStateException("tempo esgotado para o código")
                val secret = synchronized(lock) { pairingSecret }
                    ?: throw IllegalStateException("código não submetido")

                sslSocket.soTimeout = 15_000
                writeFramed(TvRemoteProtocol.pairingSecretMessage(secret))
                expectPairing(input, decoder, TvRemoteProtocol.PAIRING_SECRET_ACK)

                closeSocket()
                if (session == sessionId) {
                    setState(TvConnectionState.DISCONNECTED)
                    safeCallback { onPaired() }
                }
            } catch (e: Exception) {
                if (session == sessionId) {
                    closeSocket()
                    setState(TvConnectionState.ERROR)
                    notifyError(session, e.message ?: e.javaClass.simpleName, onError)
                }
            }
        }, "tv-pairing").apply { isDaemon = true }.start()
    }

    /**
     * Valida o código localmente (primeiro byte do SHA-256) e, se
     * conferir, libera o envio do secret. Retorna false com código
     * errado/formato inválido sem derrubar o pareamento — a UI pode
     * pedir o código de novo.
     */
    fun submitPairingCode(code: String): Boolean {
        val secret = synchronized(lock) {
            val clientModulus = pairingClientModulus ?: return false
            val clientExponent = pairingClientExponent ?: return false
            val serverModulus = pairingServerModulus ?: return false
            val serverExponent = pairingServerExponent ?: return false
            TvRemoteProtocol.pairingSecretOrNull(
                clientModulus, clientExponent, serverModulus, serverExponent, code
            ) ?: return false
        }
        synchronized(lock) {
            pairingSecret = secret
            pairingCodeLatch?.countDown()
        }
        return true
    }

    private fun expectPairing(
        input: java.io.InputStream,
        decoder: TvRemoteProtocol.FrameDecoder,
        expectedKind: Int
    ) {
        while (true) {
            val payload = readFrame(input, decoder)
                ?: throw IllegalStateException("TV fechou a conexão de pareamento")
            val message = TvRemoteProtocol.parsePairingMessage(payload)
            if (message.status != 0 && message.status != 200) {
                throw IllegalStateException("TV recusou o pareamento (status ${message.status})")
            }
            if (message.kind == expectedKind) return
            // Mensagens fora de ordem são ignoradas até a esperada chegar;
            // o soTimeout do socket limita a espera.
        }
    }

    // ---- controle ----------------------------------------------------------

    /**
     * Conecta na porta 6466 com uma identidade já pareada. Handshake:
     * remote_configure da TV → nosso remote_configure, remote_set_active
     * da TV → nosso remote_set_active, remote_start → ~500 ms →
     * CONNECTED/[onConnected]. [packageName] padrão "atvremote" é o da
     * referência; a UI pode passar o applicationId do app.
     */
    fun connect(
        host: String,
        identity: TvIdentity,
        model: String = Build.MODEL ?: "Android",
        vendor: String = Build.MANUFACTURER ?: "Android",
        packageName: String = "atvremote",
        appVersion: String = "1.0.0",
        enableIme: Boolean = true,
        onConnected: () -> Unit = {},
        onError: (String) -> Unit = this.onError
    ) {
        val session = beginSession()
        setState(TvConnectionState.CONNECTING)
        val desiredFeatures = if (enableIme) {
            TvRemoteProtocol.FEATURES_WITH_IME
        } else {
            TvRemoteProtocol.FEATURES_BASE
        }
        Thread({
            var startedOnce = false
            try {
                val trustManager = CapturingTrustManager()
                val sslSocket = openTlsSocket(
                    host, TvRemoteProtocol.CONTROL_PORT, identity, trustManager
                )
                synchronized(lock) {
                    if (session != sessionId) {
                        sslSocket.close()
                        return@Thread
                    }
                    socket = sslSocket
                    output = sslSocket.outputStream
                }
                sslSocket.soTimeout = 0 // TV manda ping a cada ~5 s; sem timeout local
                val input = sslSocket.inputStream
                val decoder = TvRemoteProtocol.FrameDecoder()
                while (session == sessionId) {
                    val payload = readFrame(input, decoder) ?: break
                    val event = TvRemoteProtocol.parseRemoteMessage(payload)
                    when (event.type) {
                        TvRemoteProtocol.RemoteEventType.CONFIGURE -> {
                            deviceModel = event.deviceModel
                            deviceVendor = event.deviceVendor
                            activeFeatures = if (event.features != 0) {
                                desiredFeatures and event.features
                            } else {
                                desiredFeatures
                            }
                            writeFramed(
                                TvRemoteProtocol.remoteConfigure(
                                    activeFeatures, model, vendor, packageName, appVersion
                                )
                            )
                        }
                        TvRemoteProtocol.RemoteEventType.SET_ACTIVE -> {
                            writeFramed(TvRemoteProtocol.remoteSetActive(activeFeatures))
                        }
                        TvRemoteProtocol.RemoteEventType.PING_REQUEST -> {
                            writeFramed(TvRemoteProtocol.remotePingResponse(event.pingVal1))
                        }
                        TvRemoteProtocol.RemoteEventType.START -> {
                            isPoweredOn = event.started
                            safeCallback { onPower(event.started) }
                            if (!startedOnce) {
                                startedOnce = true
                                Thread({
                                    Thread.sleep(500)
                                    val queued: List<ByteArray>
                                    synchronized(lock) {
                                        if (session != sessionId) return@Thread
                                        ready = true
                                        isConnected = true
                                        queued = pendingWrites.toList()
                                        pendingWrites.clear()
                                    }
                                    queued.forEach { writeFramed(it) }
                                    setState(TvConnectionState.CONNECTED)
                                    safeCallback { onConnected() }
                                }, "tv-ready").apply { isDaemon = true }.start()
                            }
                        }
                        TvRemoteProtocol.RemoteEventType.VOLUME -> {
                            val newVolume = TvVolume(
                                event.volumeLevel, event.volumeMax, event.volumeMuted
                            )
                            volume = newVolume
                            safeCallback { onVolume(newVolume) }
                        }
                        TvRemoteProtocol.RemoteEventType.IME_KEY_INJECT -> {
                            imeCounterFromKeyInject = event.imeCounter
                            fieldCounterFromKeyInject = event.fieldCounter
                            if (event.currentApp.isNotEmpty() &&
                                event.currentApp != currentApp
                            ) {
                                currentApp = event.currentApp
                                safeCallback { onCurrentApp(event.currentApp) }
                            }
                            textFieldValue = event.textFieldValue
                            safeCallback { onTextField(event.textFieldValue) }
                        }
                        TvRemoteProtocol.RemoteEventType.IME_BATCH_EDIT -> {
                            imeCounterFromBatchEdit = event.imeCounter
                            fieldCounterFromBatchEdit = event.fieldCounter
                            if (event.textFieldValue.isNotEmpty()) {
                                textFieldValue = event.textFieldValue
                                safeCallback { onTextField(event.textFieldValue) }
                            }
                        }
                        TvRemoteProtocol.RemoteEventType.OTHER -> Unit
                    }
                }
                if (session == sessionId) {
                    val wasConnected = isConnected
                    closeSocket()
                    setState(TvConnectionState.DISCONNECTED)
                    if (wasConnected) notifyError(session, "conexão com a TV encerrada", onError)
                }
            } catch (e: Exception) {
                if (session == sessionId) {
                    closeSocket()
                    setState(TvConnectionState.ERROR)
                    notifyError(session, e.message ?: e.javaClass.simpleName, onError)
                }
            }
        }, "tv-control").apply { isDaemon = true }.start()
    }

    /** KEYCODE_* do Android (19 cima, 20 baixo, 21/22 lados, 23 OK, 4 voltar, 3 home, 26 power, 24/25 volume). */
    fun sendKey(keyCode: Int, direction: Int = TvRemoteProtocol.DIRECTION_SHORT): Boolean =
        enqueueOrWrite(TvRemoteProtocol.remoteKeyInject(keyCode, direction))

    /**
     * Envia texto ao campo focado na TV via remote_ime_batch_edit com
     * os counters mais recentes (preferindo os do remote_ime_key_inject).
     * Semântica de substituição/anexo varia por TV/app — ver
     * TvRemoteProtocol.remoteImeBatchEdit.
     */
    fun sendText(text: String): Boolean {
        if (text.isEmpty()) return false
        val imeCounter = imeCounterFromKeyInject ?: imeCounterFromBatchEdit
        val fieldCounter = fieldCounterFromKeyInject ?: fieldCounterFromBatchEdit
        return enqueueOrWrite(
            TvRemoteProtocol.remoteImeBatchEdit(imeCounter, fieldCounter, text)
        )
    }

    /**
     * Abre um app na TV. Aceita deep link (ex.: "https://www.youtube.com",
     * "netflix://", "https://www.netflix.com/title",
     * "https://app.primevideo.com") enviado como está, ou um package id
     * sem esquema (ex.: "com.netflix.ninja"), que vira
     * "market://launch?id=<package>" como na referência — atenção: há
     * relatos de TVs que recusam o market:// e derrubam a conexão, então
     * prefira deep link quando houver.
     */
    fun launchAppLink(appLink: String): Boolean {
        val link = if (appLink.contains("://")) {
            appLink
        } else {
            "market://launch?id=$appLink"
        }
        return enqueueOrWrite(TvRemoteProtocol.remoteAppLinkLaunchRequest(link))
    }

    fun disconnect() {
        // Chamável da main thread: só invalida a sessão e fecha o socket
        // (fechar fora do lock; nenhuma escrita acontece aqui).
        synchronized(lock) { sessionId++ }
        pairingCodeLatch?.countDown()
        closeSocket()
        setState(TvConnectionState.DISCONNECTED)
    }

    // ---- internos ----------------------------------------------------------

    private fun beginSession(): Int {
        val session: Int
        val oldSocket: javax.net.ssl.SSLSocket?
        synchronized(lock) {
            sessionId++
            session = sessionId
            oldSocket = socket
            socket = null
            output = null
            ready = false
            isConnected = false
            pendingWrites.clear()
            leftoverFrames.clear()
            imeCounterFromKeyInject = null
            fieldCounterFromKeyInject = null
            imeCounterFromBatchEdit = 0
            fieldCounterFromBatchEdit = 0
        }
        try { oldSocket?.close() } catch (_: Exception) { }
        return session
    }

    private fun openTlsSocket(
        host: String,
        port: Int,
        identity: TvIdentity,
        trustManager: CapturingTrustManager
    ): javax.net.ssl.SSLSocket {
        val sslContext = TvCertificate.sslContext(identity, trustManager)
        val sslSocket = sslContext.socketFactory.createSocket()
            as javax.net.ssl.SSLSocket
        sslSocket.connect(java.net.InetSocketAddress(host, port), 10_000)
        sslSocket.startHandshake()
        return sslSocket
    }

    private fun readFrame(
        input: java.io.InputStream,
        decoder: TvRemoteProtocol.FrameDecoder
    ): ByteArray? {
        // Um read pode trazer vários frames; o excedente fica guardado
        // para a próxima chamada em vez de se perder.
        synchronized(lock) {
            if (leftoverFrames.isNotEmpty()) return leftoverFrames.removeFirst()
        }
        val chunk = ByteArray(8192)
        while (true) {
            val read = input.read(chunk)
            if (read < 0) return null
            if (read > 0) {
                val frames = decoder.feed(chunk.copyOf(read))
                if (frames.isNotEmpty()) {
                    synchronized(lock) { leftoverFrames.addAll(frames.drop(1)) }
                    return frames.first()
                }
            }
        }
    }

    private val leftoverFrames = ArrayDeque<ByteArray>()

    private fun enqueueOrWrite(payload: ByteArray): Boolean {
        // Só enfileira (nunca escreve): seguro chamar da main thread.
        val item: TvWrite?
        synchronized(lock) {
            if (state != TvConnectionState.CONNECTING && state != TvConnectionState.CONNECTED) {
                return false
            }
            val out = output
            item = if (ready && out != null) {
                TvWrite(sessionId, out, payload)
            } else if (state == TvConnectionState.CONNECTED && out == null) {
                return false
            } else {
                if (pendingWrites.size < 64) pendingWrites += payload
                null
            }
        }
        if (item != null) {
            ensureWriter()
            writeQueue.offer(item)
        }
        return true
    }

    /** Handshake/ping: também só enfileira, preservando a ordem. */
    private fun writeFramed(payload: ByteArray) {
        val item = synchronized(lock) {
            val out = output ?: throw IllegalStateException("sem conexão com a TV")
            TvWrite(sessionId, out, payload)
        }
        ensureWriter()
        writeQueue.offer(item)
    }

    private fun closeSocket() {
        val oldSocket: javax.net.ssl.SSLSocket?
        synchronized(lock) {
            oldSocket = socket
            socket = null
            output = null
            ready = false
            isConnected = false
            pendingWrites.clear()
            leftoverFrames.clear()
        }
        // Fechar fora do lock: a thread escritora/leitora pode estar
        // bloqueada no socket e o close é o que a acorda.
        try { oldSocket?.close() } catch (_: Exception) { }
    }

}

/**
 * Descoberta NSD de TVs Android TV (_androidtvremote2._tcp).
 * [onFound] recebe (nome, host, porta anunciada — normalmente 6466) e
 * pode ser chamado várias vezes (mesma TV de novo, TVs diferentes);
 * a UI deduplica por host. Callbacks vêm de threads do sistema.
 * Ver nota de permissões no topo desta seção.
 */
class TvDiscovery(
    context: Context,
    private val onFound: (name: String, host: String, port: Int) -> Unit,
    private val onError: (String) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val nsdManager =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var multicastLock: WifiManager.MulticastLock? = null
    private var discovering = false
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String?) = Unit

        override fun onDiscoveryStopped(serviceType: String?) = Unit

        override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
            discovering = false
            try { onError("descoberta NSD falhou ao iniciar (código $errorCode)") } catch (_: Exception) { }
        }

        override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit

        override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
            if (serviceInfo == null) return
            synchronized(resolveQueue) {
                resolveQueue.addLast(serviceInfo)
                resolveNextLocked()
            }
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo?) = Unit
    }

    // Antes do Android 14 só uma resolução NSD por vez é confiável;
    // serializamos as resoluções numa fila simples.
    @Suppress("DEPRECATION")
    private fun resolveNextLocked() {
        if (resolving) return
        val next = resolveQueue.removeFirstOrNull() ?: return
        resolving = true
        val manager = nsdManager
        if (manager == null) {
            resolving = false
            return
        }
        manager.resolveService(next, object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                synchronized(resolveQueue) {
                    resolving = false
                    resolveNextLocked()
                }
            }

            override fun onServiceResolved(serviceInfo: NsdServiceInfo?) {
                synchronized(resolveQueue) {
                    resolving = false
                    resolveNextLocked()
                }
                val host = serviceInfo?.host?.hostAddress ?: return
                try { onFound(serviceInfo.serviceName ?: host, host, serviceInfo.port) } catch (_: Exception) { }
            }
        })
    }

    fun start() {
        val manager = nsdManager
        if (manager == null) {
            try { onError("NSD não disponível neste aparelho") } catch (_: Exception) { }
            return
        }
        if (discovering) return
        try {
            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("teclado-tv-discovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
            // Sem CHANGE_WIFI_MULTICAST_STATE o lock falha; a descoberta
            // NSD do sistema ainda pode funcionar sem ele.
            multicastLock = null
        }
        discovering = true
        try {
            manager.discoverServices(
                "_androidtvremote2._tcp", NsdManager.PROTOCOL_DNS_SD, discoveryListener
            )
        } catch (e: Exception) {
            discovering = false
            try { onError(e.message ?: "descoberta NSD falhou") } catch (_: Exception) { }
        }
    }

    fun stop() {
        if (discovering) {
            discovering = false
            try {
                nsdManager?.stopServiceDiscovery(discoveryListener)
            } catch (_: Exception) {
            }
        }
        synchronized(resolveQueue) {
            resolveQueue.clear()
            resolving = false
        }
        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        } catch (_: Exception) {
        }
        multicastLock = null
    }
}
