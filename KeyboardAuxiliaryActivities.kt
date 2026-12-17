package com.meueditor.app

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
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
        setContentView(android.widget.TextView(this).apply {
            text = "Reconhecimento de voz\n\nAutorize o microfone para ditar no Teclado Barra Pro."
            textSize = 18f
            gravity = android.view.Gravity.CENTER
            setPadding(32, 32, 32, 32)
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
            else -> Color.parseColor("#202127")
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
        fun styledButton(label: String, filled: Boolean): Button = Button(this).apply {
            text = label
            textSize = 14f
            minHeight = dp(48)
            background = GradientDrawable().apply {
                if (filled) setColor(Color.parseColor("#2563EB")) else setColor(Color.TRANSPARENT)
                cornerRadius = dp(12).toFloat()
            }
            setTextColor(if (filled) Color.WHITE else ink)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
            ).apply { setMargins(0, dp(4), 0, dp(4)) }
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
                        setTextColor(ink)
                        setPadding(dp(8), dp(14), dp(8), dp(4))
                    })
                    items.forEach { entry ->
                        listBox.addView(Button(this@ShortcutEditorActivity).apply {
                            text = "${entry[1]} · ${entry[2]}"
                            textSize = 14f
                            gravity = Gravity.CENTER_VERTICAL or Gravity.START
                            setTextColor(ink)
                            background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
                            minHeight = dp(48)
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
        root.addView(TextView(this).apply {
            text = "Editar atalhos de '${key.uppercase()}'"
            textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ink)
        })
        root.addView(TextView(this).apply {
            text = "As 8 direções (deslize até o símbolo) e a lista ao segurar a tecla. Campo vazio mantém o padrão mostrado como dica."
            textSize = 12f
            setTextColor(muted)
            setPadding(0, dp(4), 0, dp(12))
        })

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
                    minHeight = dp(40)
                    background = GradientDrawable().apply {
                        setColor(cellColor)
                        cornerRadius = dp(12).toFloat()
                    }
                    setTextColor(ink)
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

        root.addView(TextView(this).apply {
            text = "Ao segurar a tecla"
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ink)
            setPadding(0, dp(20), 0, dp(4))
        })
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
            textSize = 13f
            minHeight = dp(40)
            background = GradientDrawable().apply {
                setColor(cellColor)
                cornerRadius = dp(12).toFloat()
            }
            setTextColor(ink)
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
            sendBroadcast(Intent(WorkshopBackupActivity.ACTION_CONFIG_RESTORED).setPackage(packageName))
            return true
        }

        root.addView(styledButton("Salvar", filled = true).apply {
            setOnClickListener {
                val previousDirections = directionOverrides[normalizedKey]?.toList()
                val previousLongPress = longPressOverrides[normalizedKey]?.toList()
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
                    longPressDirty = previousDirty
                    Toast.makeText(this@ShortcutEditorActivity, "Não foi possível salvar os atalhos", Toast.LENGTH_SHORT).show()
                }
            }
        })
        root.addView(styledButton("Restaurar atalhos desta tecla", filled = false).apply {
            setOnClickListener {
                val previousDirections = directionOverrides[normalizedKey]?.toList()
                val previousLongPress = longPressOverrides[normalizedKey]?.toList()
                directionOverrides.remove(normalizedKey)
                longPressOverrides.remove(normalizedKey)
                val wasDirty = longPressDirty
                longPressDirty = true
                if (persistAndBroadcast()) {
                    Toast.makeText(this@ShortcutEditorActivity, "Atalhos restaurados", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    if (previousDirections != null) directionOverrides[normalizedKey] = previousDirections.toMutableList()
                    if (previousLongPress != null) longPressOverrides[normalizedKey] = previousLongPress.toMutableList()
                    longPressDirty = wasDirty
                    Toast.makeText(this@ShortcutEditorActivity, "Não foi possível salvar", Toast.LENGTH_SHORT).show()
                }
            }
        })
        root.addView(styledButton("Restaurar todos os atalhos", filled = false).apply {
            setOnClickListener {
                android.app.AlertDialog.Builder(this@ShortcutEditorActivity)
                    .setTitle("Restaurar todos os atalhos?")
                    .setMessage("Todos os textos customizados de direções e de long-press serão apagados.")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Restaurar") { _, _ ->
                        val backupDirections = directionOverrides.mapValues { it.value.toMutableList() }
                        val backupLongPress = longPressOverrides.mapValues { it.value.toMutableList() }
                        directionOverrides.clear()
                        longPressOverrides.clear()
                        longPressDirty = true
                        if (persistAndBroadcast()) {
                            Toast.makeText(this@ShortcutEditorActivity, "Todos os atalhos restaurados", Toast.LENGTH_SHORT).show()
                            finish()
                        } else {
                            directionOverrides.clear()
                            directionOverrides.putAll(backupDirections)
                            longPressOverrides.clear()
                            longPressOverrides.putAll(backupLongPress)
                            Toast.makeText(this@ShortcutEditorActivity, "Não foi possível salvar", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .show()
            }
        })
        root.addView(styledButton("Cancelar", filled = false).apply {
            setOnClickListener { finish() }
        })

        setContentView(ScrollView(this).apply { addView(root) })
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(surfaceColor))
    }
}
