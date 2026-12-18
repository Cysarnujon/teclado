package com.meueditor.app

import android.app.Activity
import android.content.Intent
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