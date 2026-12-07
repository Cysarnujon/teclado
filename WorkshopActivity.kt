package com.meueditor.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

/**
 * Painel do Modo Oficina. Os controles escrevem nas mesmas preferências
 * consumidas por SuperKeyboardService e notificam o IME para atualizar a UI.
 */
class WorkshopActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("teclado_config", Context.MODE_PRIVATE) }
    private lateinit var content: LinearLayout
    private lateinit var tabs: LinearLayout
    private lateinit var status: TextView
    private var activeTab = "Geral"

    private val ink = Color.rgb(28, 31, 36)
    private val muted = Color.rgb(103, 110, 120)
    private val accent = Color.rgb(37, 99, 235)
    private val page = Color.rgb(246, 248, 251)
    private val line = Color.rgb(226, 231, 238)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(page)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(16))
            setBackgroundColor(Color.WHITE)
        }
        header.addView(TextView(this).apply {
            text = "TECLADO PRO  /  OFICINA"
            textSize = 10f
            letterSpacing = .12f
            setTextColor(accent)
            setTypeface(null, Typeface.BOLD)
        })
        header.addView(TextView(this).apply {
            text = "Modo Oficina"
            textSize = 26f
            setTextColor(ink)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(5), 0, dp(3))
        })
        header.addView(TextView(this).apply {
            text = "Configure o teclado. As alterações são aplicadas ao serviço ativo."
            textSize = 13f
            setTextColor(muted)
        })
        root.addView(header)

        val tabScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.WHITE)
        }
        tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(14), dp(10), dp(14), dp(12))
        }
        tabScroll.addView(tabs)
        root.addView(tabScroll)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        scroll.addView(content)
        root.addView(scroll)

        status = TextView(this).apply {
            text = "Alterações salvas automaticamente"
            textSize = 11f
            setTextColor(muted)
            setPadding(dp(18), dp(10), dp(18), dp(12))
            setBackgroundColor(Color.WHITE)
        }
        root.addView(status)
        setContentView(root)
        renderTabs()
        renderPage()
    }

    private fun renderTabs() {
        tabs.removeAllViews()
        listOf("Geral", "Layout", "Digitação", "Teclas").forEach { name ->
            val selected = name == activeTab
            val chip = TextView(this).apply {
                text = name
                textSize = 13f
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) Color.WHITE else ink)
                gravity = Gravity.CENTER
                setPadding(dp(17), dp(10), dp(17), dp(10))
                background = rounded(if (selected) accent else page, 24)
                setOnClickListener {
                    activeTab = name
                    renderTabs()
                    renderPage()
                }
            }
            tabs.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
    }

    private fun renderPage() {
        content.removeAllViews()
        when (activeTab) {
            "Geral" -> {
                section("APARÊNCIA", "Visual e dimensões das teclas")
                choiceCard("Tema do teclado", "theme", listOf("Claro", "Google", "Azul", "Roxo", "Escuro"))
                seekCard("Tamanho das letras", "key_font_scale", 85, 200, 130, "%") 
                seekCard("Altura das teclas", "key_height", 36, 60, 46, " dp")
                section("RESPOSTA AO TOQUE", "Comportamento físico do teclado")
                switchCard("Vibração ao tocar", "key_vibration", true)
                switchCard("Som das teclas", "key_sound", false)
            }
            "Layout" -> {
                section("ESTRUTURA", "Idioma e organização do teclado")
                choiceCard("Disposição das teclas", "layout", listOf("QWERTY", "AZERTY", "DVORAK"))
                choiceCard("Idioma", "language", listOf("Português", "English", "Español"))
                switchCard("Linha de números", "number_row_enabled", true)
                switchCard("Tecla de acentos", "show_accent_key", false)
                switchCard("Tecla de idioma", "show_language_key", false)
                infoCard("Editor avançado", "A edição de posição, troca e tamanho individual das teclas continua no editor de layout do próprio teclado, dentro das configurações.")
            }
            "Digitação" -> {
                section("ASSISTÊNCIA DE DIGITAÇÃO", "Sugestões e automatizações")
                switchCard("Sugestões de palavras", "suggestions_enabled", true)
                switchCard("Correção automática", "auto_correct", false)
                switchCard("Ponto ao tocar duas vezes no espaço", "double_space_period", true)
            }
            else -> {
                section("EDITOR REAL", "Altere a posição das teclas e aplique no teclado.")
                infoCard("Editor de disposição", "Escolha uma das cinco camadas. Toque em duas teclas para trocar posições ou selecione uma tecla para movê-la a outra fileira. A alteração é salva nas preferências usadas pelo serviço do teclado.")
                val box = card()
                box.addView(label("5 camadas editáveis", true))
                box.addView(TextView(this).apply {
                    text = "Letras, números e símbolos, acentos, símbolos extras e teclado numérico dedicado."
                    textSize = 12f
                    setTextColor(muted)
                    setPadding(0, dp(5), 0, dp(10))
                })
                val open = android.widget.Button(this).apply {
                    text = "ABRIR EDITOR DE TECLAS"
                    isAllCaps = false
                    setTextColor(Color.WHITE)
                    background = rounded(accent, 10)
                    setOnClickListener { startActivity(Intent(this@WorkshopActivity, WorkshopLayoutActivity::class.java)) }
                }
                box.addView(open)
                content.addView(box)
            }
        }
    }

    private fun section(title: String, subtitle: String) {
        content.addView(TextView(this).apply {
            text = title
            textSize = 10f
            letterSpacing = .1f
            setTextColor(accent)
            setTypeface(null, Typeface.BOLD)
        })
        content.addView(TextView(this).apply {
            text = subtitle
            textSize = 13f
            setTextColor(muted)
            setPadding(0, dp(4), 0, dp(12))
        })
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(15), dp(13), dp(15), dp(13))
        background = rounded(Color.WHITE, 15).apply { setStroke(dp(1), line) }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
    }

    private fun choiceCard(title: String, key: String, values: List<String>) {
        val box = card()
        box.addView(label(title, true))
        val spinner = Spinner(this)
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, values)
        spinner.adapter = adapter
        val current = prefs.getString(key, values.first()) ?: values.first()
        spinner.setSelection(values.indexOf(current).coerceAtLeast(0), false)
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                val selected = values[position]
                if (prefs.getString(key, values.first()) != selected) save(key, selected)
            }
        }
        box.addView(spinner)
        content.addView(box)
    }

    private fun seekCard(title: String, key: String, min: Int, max: Int, default: Int, suffix: String) {
        val box = card()
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(label(title, true), LinearLayout.LayoutParams(0, -2, 1f))
        val value = label("", true).apply { setTextColor(accent) }
        row.addView(value)
        box.addView(row)
        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = (prefs.getInt(key, default).coerceIn(min, max) - min)
        }
        fun updateText() { value.text = "${seek.progress + min}$suffix" }
        updateText()
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                updateText()
                if (fromUser) save(key, progress + min)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) = Unit
        })
        box.addView(seek)
        content.addView(box)
    }

    private fun switchCard(title: String, key: String, default: Boolean) {
        val box = card()
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(label(title, true), LinearLayout.LayoutParams(0, -2, 1f))
        val toggle = SwitchCompat(this).apply {
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, checked -> save(key, checked) }
        }
        row.addView(toggle)
        box.addView(row)
        content.addView(box)
    }

    private fun infoCard(title: String, description: String) {
        val box = card()
        box.addView(label(title, true))
        box.addView(TextView(this).apply {
            text = description
            textSize = 12f
            setTextColor(muted)
            setPadding(0, dp(5), 0, 0)
        })
        content.addView(box)
    }

    private fun label(textValue: String, strong: Boolean) = TextView(this).apply {
        text = textValue
        textSize = 14f
        setTextColor(ink)
        if (strong) setTypeface(null, Typeface.BOLD)
    }

    private fun save(key: String, value: Any) {
        val editor = prefs.edit()
        when (value) {
            is String -> editor.putString(key, value)
            is Int -> editor.putInt(key, value)
            is Boolean -> editor.putBoolean(key, value)
        }
        editor.apply()
        sendBroadcast(Intent(WorkshopBackupActivity.ACTION_CONFIG_RESTORED).setPackage(packageName))
        status.text = "✓  $key atualizado e enviado ao teclado"
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
