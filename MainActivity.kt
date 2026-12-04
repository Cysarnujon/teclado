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
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.os.VibrationEffect
import android.provider.Settings
import android.speech.tts.TextToSpeech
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

        body.addView(WordRichEditText(this).apply {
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
