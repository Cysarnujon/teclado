package com.wordkeyboard.ime

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Layout
import android.text.Spannable
import android.text.TextPaint
import android.text.style.*
import android.util.AttributeSet
import android.widget.EditText

open class WordRichEditText @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : EditText(context, attrs) {
    var onHostActionListener: ((action: String, payload: String) -> Unit)? = null
    init { WordKeyboardBridge.markAsRichEditor(this) }

    override fun onPrivateIMECommand(action: String?, data: Bundle?): Boolean {
        return WordKeyboardBridge.handleCommand(this, action, data, onHostActionListener) ||
            super.onPrivateIMECommand(action, data)
    }
}

object WordKeyboardBridge {
    const val ACTION_CMD = "com.wordkeyboard.ACTION_CMD"
    const val KEY_TYPE = "type"
    const val KEY_VALUE = "value"
    const val RICH_FLAG = "com.wordkeyboard.RICH_EDITOR=1"

    fun markAsRichEditor(editText: EditText) {
        val current = editText.privateImeOptions.orEmpty()
        if (!current.contains(RICH_FLAG)) {
            editText.privateImeOptions =
                if (current.isBlank()) RICH_FLAG else "$current,$RICH_FLAG"
        }
    }

    private class NativeTypefaceSpan(private val typeface: Typeface) : MetricAffectingSpan() {
        override fun updateDrawState(ds: TextPaint) {
            ds.typeface = Typeface.create(typeface, ds.typeface?.style ?: Typeface.NORMAL)
        }
        override fun updateMeasureState(paint: TextPaint) {
            paint.typeface = Typeface.create(typeface, paint.typeface?.style ?: Typeface.NORMAL)
        }
    }

    fun handleCommand(
        editText: EditText, action: String?, data: Bundle?,
        onHostAction: ((type: String, value: String) -> Unit)? = null
    ): Boolean {
        if (action != ACTION_CMD || data == null) return false
        val type = data.getString(KEY_TYPE) ?: return false
        val value = data.getString(KEY_VALUE).orEmpty()
        val text = editText.text ?: return false
        var start = editText.selectionStart.coerceAtLeast(0).coerceAtMost(text.length)
        var end = editText.selectionEnd.coerceAtLeast(0).coerceAtMost(text.length)
        if (start > end) { val swap = start; start = end; end = swap }

        // Comandos de parágrafo também devem funcionar com o cursor apenas
        // posicionado dentro da linha, sem exigir que a pessoa selecione o texto.
        if (start == end && type in setOf("align", "indent", "outdent", "bullet", "quote", "heading", "clear")) {
            val plain = text.toString()
            val cursor = start.coerceIn(0, plain.length)
            start = (plain.lastIndexOf('\n', cursor - 1) + 1).coerceAtLeast(0)
            val nextBreak = plain.indexOf('\n', cursor)
            end = if (nextBreak >= 0) nextBreak else plain.length
        }

        when (type) {
            "bold" -> toggleStyle(text, start, end, Typeface.BOLD)
            "italic" -> toggleStyle(text, start, end, Typeface.ITALIC)
            "underline" -> toggleSpan<UnderlineSpan>(text, start, end) { UnderlineSpan() }
            "strike" -> toggleSpan<StrikethroughSpan>(text, start, end) { StrikethroughSpan() }
            "sup" -> apply(text, start, end, SuperscriptSpan())
            "sub" -> apply(text, start, end, SubscriptSpan())
            "bullet" -> apply(text, start, end, BulletSpan(24, Color.rgb(96,165,250)))
            "quote" -> apply(text, start, end, QuoteSpan(Color.rgb(96,165,250)))
            "size_pt", "heading" -> {
                val size = value.toIntOrNull() ?: if (type == "heading") 22 else 16
                apply(text, start, end, AbsoluteSizeSpan(size.coerceIn(6, 144), true))
                if (type == "heading") apply(text, start, end, StyleSpan(Typeface.BOLD))
            }
            "size_step" -> {
                val current = text.getSpans(start, end, AbsoluteSizeSpan::class.java).lastOrNull()?.size ?: 16
                apply(text, start, end, AbsoluteSizeSpan((current + (value.toIntOrNull() ?: 2)).coerceIn(8,72), true))
            }
            "fg_color" -> parseColor(value)?.let { apply(text,start,end,ForegroundColorSpan(it)) }
            "bg_color" -> {
                if (value == "transparent") text.getSpans(start,end,BackgroundColorSpan::class.java).forEach(text::removeSpan)
                else parseColor(value)?.let { apply(text,start,end,BackgroundColorSpan(it)) }
            }
            "font_family" -> {
                val tf = when (value) {
                    "serif" -> Typeface.SERIF
                    "monospace" -> Typeface.MONOSPACE
                    "condensed" -> Typeface.create("sans-serif-condensed",0)
                    "light" -> Typeface.create("sans-serif-light",0)
                    "medium" -> Typeface.create("sans-serif-medium",0)
                    "black" -> Typeface.create("sans-serif-black",0)
                    "cursive" -> Typeface.create("cursive",0)
                    "casual" -> Typeface.create("casual",0)
                    else -> Typeface.SANS_SERIF
                }
                apply(text,start,end,NativeTypefaceSpan(tf))
            }
            "align" -> {
                val alignment = when(value) {
                    "center" -> Layout.Alignment.ALIGN_CENTER
                    "right" -> Layout.Alignment.ALIGN_OPPOSITE
                    else -> Layout.Alignment.ALIGN_NORMAL
                }
                val lineStart = (text.toString().lastIndexOf('\n', (start-1).coerceAtLeast(0)) + 1).coerceAtLeast(0)
                val lineEnd = text.toString().indexOf('\n', end).let { if(it < 0) text.length else it }.coerceAtLeast(lineStart)
                text.getSpans(lineStart,lineEnd,AlignmentSpan.Standard::class.java).forEach(text::removeSpan)
                if (lineEnd > lineStart) text.setSpan(AlignmentSpan.Standard(alignment),lineStart,lineEnd,Spannable.SPAN_INCLUSIVE_INCLUSIVE)
            }
            "indent" -> apply(text,start,end,LeadingMarginSpan.Standard(48))
            "outdent" -> text.getSpans(start,end,LeadingMarginSpan.Standard::class.java).forEach(text::removeSpan)
            "line_spacing" -> editText.setLineSpacing(0f,(value.toFloatOrNull() ?: 1.35f).coerceIn(0.8f,3f))
            "clear" -> {
                text.getSpans(start,end,CharacterStyle::class.java).forEach(text::removeSpan)
                text.getSpans(start,end,ParagraphStyle::class.java).forEach(text::removeSpan)
            }
            else -> onHostAction?.invoke(type,value)
        }
        return true
    }

    private fun parseColor(value: String): Int? = try { Color.parseColor(value) } catch (_: IllegalArgumentException) { null }
    private fun apply(text: Spannable, start: Int, end: Int, span: Any) {
        if (end > start) text.setSpan(span,start,end,Spannable.SPAN_EXCLUSIVE_INCLUSIVE)
    }
    private fun toggleStyle(text: Spannable,start:Int,end:Int,style:Int) {
        if(end<=start) return
        val found=text.getSpans(start,end,StyleSpan::class.java).filter { it.style==style }
        if(found.isNotEmpty()) found.forEach(text::removeSpan)
        else apply(text,start,end,StyleSpan(style))
    }
    private inline fun <reified T> toggleSpan(text:Spannable,start:Int,end:Int,factory:()->T) {
        if(end<=start) return
        val found=text.getSpans(start,end,T::class.java)
        if(found.isNotEmpty()) found.forEach(text::removeSpan) else apply(text,start,end,factory() as Any)
    }
}
