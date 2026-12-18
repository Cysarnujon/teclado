package com.meueditor.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.wordkeyboard.ime.WordRichEditText
import kotlin.math.max

// ==================== TELA DE ATIVAÇÃO E TESTE ====================
class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var rootLayout: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var testField: WordRichEditText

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

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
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

        // Controle de TV também na página inicial (além dos Ajustes do
        // teclado, abaixo de Modo Oficina). O controle vive no painel
        // do IME: gravamos o pedido, avisamos o serviço por broadcast
        // e focamos o campo de teste pra abrir o teclado já nele. Se
        // este teclado ainda não for o atual, abrimos o seletor — o
        // pedido vale por 5 minutos e abre ao tocar no campo de teste.
        body.addView(makeActionBtn("📺 Controle de TV (Philips / Android TV)", "#7C2D12") {
            openTvRemote()
        })

        body.addView(makeActionBtn("3. Abrir Conversor Universal de Arquivos (⇄)", "#1E3A5F") {
            startActivity(Intent(this, ConverterActivity::class.java))
        })

        body.addView(TextView(this).apply {
            text = "\nCampo de teste (toque abaixo para usar o teclado com a barra):"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        })

        testField = WordRichEditText(this).apply {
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
        }
        body.addView(testField)

        scroll.addView(body)
        rootLayout.addView(scroll)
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

    private fun openTvRemote() {
        getSharedPreferences("teclado_config", Context.MODE_PRIVATE)
            .edit()
            .putLong("tv_open_requested_at", System.currentTimeMillis())
            .apply()
        // Se o teclado já estiver aberto, o serviço abre o controle na
        // hora; senão, o pedido nas prefs abre ao iniciar a entrada.
        sendBroadcast(
            Intent("com.meueditor.app.OPEN_TV_REMOTE").setPackage(packageName)
        )
        val currentIme = Settings.Secure.getString(
            contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD
        ).orEmpty()
        if (!currentIme.startsWith(packageName)) {
            statusText.text =
                "📺 Selecione o Teclado Barra Pro como teclado atual e toque " +
                    "no campo de teste: o Controle de TV abre sozinho."
            statusText.setTextColor(Color.parseColor("#FACC15"))
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
            return
        }
        testField.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(testField, InputMethodManager.SHOW_IMPLICIT)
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
