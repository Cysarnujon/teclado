package com.meueditor.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Editor real de disposição: grava as mesmas chaves custom_key_layout_* lidas
 * por SuperKeyboardService. Não é uma prévia isolada.
 */
class WorkshopLayoutActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("teclado_config", Context.MODE_PRIVATE) }
    private var layer = 0
    private var selected: Pair<Int, Int>? = null
    private var rows = mutableListOf<MutableList<String>>()
    private lateinit var list: LinearLayout
    private lateinit var info: TextView
    private val blue = Color.rgb(37, 99, 235)
    private val ink = Color.rgb(31, 41, 55)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        layer = intent.getIntExtra("layer", 0).coerceIn(0, 4)
        loadLayer()
        render()
    }

    private fun profileKey(index: Int): String {
        val layout = prefs.getString("layout", "QWERTY") ?: "QWERTY"
        val language = prefs.getString("language", "Português") ?: "Português"
        return "custom_key_layout_${layout}_${language}_${index}"
    }

    private fun defaults(index: Int): List<List<String>> = KeyboardLayoutRowsCatalog.defaults(
        layer = index,
        keyboardLayout = prefs.getString("layout", "QWERTY") ?: "QWERTY",
        keyboardLanguage = prefs.getString("language", "Português") ?: "Português",
        showAccentKey = prefs.getBoolean("show_accent_key", false),
        showLanguageKey = prefs.getBoolean("show_language_key", false),
        numberRowEnabled = prefs.getBoolean("number_row_enabled", true),
        shiftState = 1
    )

    private fun loadLayer() {
        val raw = prefs.getString(profileKey(layer), "").orEmpty()
        val loaded = runCatching {
            val json = org.json.JSONArray(raw)
            MutableList(json.length()) { rowIndex ->
                val array = json.getJSONArray(rowIndex)
                MutableList(array.length()) { keyIndex -> array.getString(keyIndex) }
            }
        }.getOrNull()
        val base = defaults(layer)
        rows = (loaded?.takeIf { WorkshopLayoutEditor.preservesKeys(base, it) } ?: base)
            .map { it.toMutableList() }.toMutableList()
        selected = null
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(Color.rgb(246, 248, 251))
        }
        root.addView(TextView(this).apply {
            text = "EDITOR DE TECLAS"
            textSize = 11f; setTextColor(blue); setTypeface(null, Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "Toque em duas teclas para trocar. Selecione uma tecla e use Mover para mudar de fileira."
            textSize = 13f; setTextColor(ink); setPadding(0, dp(5), 0, dp(12))
        })
        val layers = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("ABC", "123", "ÁÉ", "Símb.", "Num.").forEachIndexed { index, label ->
            layers.addView(actionButton(label, if (index == layer) blue else Color.WHITE,
                if (index == layer) Color.WHITE else ink) {
                layer = index; loadLayer(); render()
            }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { setMargins(dp(2), 0, dp(2), dp(8)) })
        }
        root.addView(layers)
        info = TextView(this).apply {
            text = "Camada: ${listOf("Letras", "Números e símbolos", "Acentos", "Símbolos extras", "Numérico dedicado")[layer]}"
            textSize = 12f; setTextColor(ink); setPadding(dp(4), dp(4), dp(4), dp(8))
        }
        root.addView(info)
        val scroll = ScrollView(this).apply { isFillViewport = true; layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll)
        root.addView(actionButton("Mover tecla selecionada para outra fileira", ink, Color.WHITE) { moveSelected() })
        root.addView(actionButton("Desfazer seleção", Color.WHITE, ink) { selected = null; renderRows() })
        root.addView(actionButton("Restaurar esta camada", Color.WHITE, ink) {
            android.app.AlertDialog.Builder(this).setMessage("Restaurar a disposição original desta camada?")
                .setNegativeButton("Cancelar", null).setPositiveButton("Restaurar") { _, _ ->
                    rows = defaults(layer).map { it.toMutableList() }.toMutableList()
                    selected = null; saveLayer(); renderRows()
                }.show()
        })
        root.addView(actionButton("APLICAR NO TECLADO", blue, Color.WHITE) { saveLayer() })
        setContentView(root)
        renderRows()
    }

    private fun renderRows() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        rows.forEachIndexed { rowIndex, row ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                setPadding(dp(3), dp(4), dp(3), dp(4))
                background = rounded(Color.rgb(226, 232, 240), 9)
            }
            row.forEachIndexed { keyIndex, key ->
                val isSelected = selected == (rowIndex to keyIndex)
                line.addView(actionButton(if (key == "ESPAÇO") "Espaço" else key,
                    if (isSelected) blue else Color.WHITE,
                    if (isSelected) Color.WHITE else ink) {
                    val previous = selected
                    if (previous == null) selected = rowIndex to keyIndex
                    else if (previous == (rowIndex to keyIndex)) selected = null
                    else {
                        val swapped = WorkshopLayoutEditor.swap(rows, previous.first, previous.second, rowIndex, keyIndex)
                        if (swapped != null && WorkshopLayoutEditor.preservesKeys(defaults(layer), swapped)) {
                            rows = swapped.map { it.toMutableList() }.toMutableList()
                        }
                        selected = null
                    }
                    renderRows()
                }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
            }
            list.addView(line, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(5) })
        }
        info.text = if (selected == null) "Camada ${layer + 1}: selecione uma tecla" else
            "Selecionada: ${rows.getOrNull(selected!!.first)?.getOrNull(selected!!.second).orEmpty()}"
    }

    private fun moveSelected() {
        val from = selected ?: run { Toast.makeText(this, "Selecione uma tecla primeiro.", Toast.LENGTH_SHORT).show(); return }
        val options = rows.indices.map { "Fileira ${it + 1}" }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Mover tecla para")
            .setItems(options) { _, target ->
                val moved = WorkshopLayoutEditor.move(rows, from.first, from.second, target, rows[target].size)
                if (moved != null && WorkshopLayoutEditor.preservesKeys(defaults(layer), moved)) {
                    rows = moved.map { it.toMutableList() }.toMutableList()
                    selected = null; renderRows()
                }
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun saveLayer() {
        if (!WorkshopLayoutEditor.preservesKeys(defaults(layer), rows)) {
            Toast.makeText(this, "A disposição não passou na validação; nada foi salvo.", Toast.LENGTH_LONG).show()
            return
        }
        val json = org.json.JSONArray()
        rows.forEach { row -> json.put(org.json.JSONArray(row)) }
        prefs.edit().putString(profileKey(layer), json.toString()).apply()
        sendBroadcast(Intent(WorkshopBackupActivity.ACTION_CONFIG_RESTORED).setPackage(packageName))
        Toast.makeText(this, "Camada aplicada. O teclado foi avisado para atualizar.", Toast.LENGTH_LONG).show()
    }

    private fun actionButton(textValue: String, backgroundColor: Int, textColor: Int, action: () -> Unit) =
        Button(this).apply {
            text = textValue; isAllCaps = false; textSize = 12f; setTextColor(textColor)
            background = rounded(backgroundColor, 9)
            setOnClickListener { action() }
        }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), Color.rgb(220, 226, 234))
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
