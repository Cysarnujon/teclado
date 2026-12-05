package com.meueditor.app

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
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
