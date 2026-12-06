package com.meueditor.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Exportação e restauração de backups JSON pelo seletor de arquivos do Android. */
class WorkshopBackupActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_MODE = "workshop_backup_mode"
        const val ACTION_CONFIG_RESTORED = "com.meueditor.app.ACTION_WORKSHOP_CONFIG_RESTORED"
    }

    private val preferences by lazy { getSharedPreferences("teclado_config", Context.MODE_PRIVATE) }
    private lateinit var status: TextView

    private val createDocument = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) finish() else exportTo(uri)
    }

    private val openDocument = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) finish() else importFrom(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(Color.WHITE)
        }
        root.addView(TextView(this).apply {
            text = "Backup do Teclado Pro"
            textSize = 22f
            setTextColor(Color.BLACK)
            setPadding(0, 0, 0, 8)
        })
        root.addView(TextView(this).apply {
            text = "Os arquivos incluem personalizações e preferências, mas excluem senhas, tokens, credenciais e chaves sensíveis. A restauração valida a versão e a integridade antes de alterar os dados."
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, 0, 0, 20)
        })
        status = TextView(this).apply {
            text = "Escolha uma operação."
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, 0, 0, 16)
        }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Exportar backup para arquivo"
            isAllCaps = false
            setOnClickListener { launchExport() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(Button(this).apply {
            text = "Importar backup de arquivo"
            isAllCaps = false
            setOnClickListener { openDocument.launch(arrayOf("application/json", "text/plain", "*/*")) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(root)

        when (intent.getStringExtra(EXTRA_MODE)) {
            "export" -> launchExport()
            "import" -> openDocument.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
    }

    private fun launchExport() {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        createDocument.launch("teclado-pro-backup-$stamp.json")
    }

    private fun exportTo(uri: Uri) {
        runCatching {
            val json = createBackupJson().toString(2)
            contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Não foi possível abrir o arquivo para gravação.")
        }.onSuccess {
            status.text = "Backup exportado e validado."
            AlertDialog.Builder(this)
                .setTitle("Backup concluído")
                .setMessage("O arquivo JSON foi salvo. Guarde-o em um local seguro.")
                .setPositiveButton("OK") { _, _ -> finish() }
                .show()
        }.onFailure { error ->
            AlertDialog.Builder(this).setTitle("Falha ao exportar")
                .setMessage(error.message ?: "Não foi possível salvar o backup.")
                .setPositiveButton("OK") { _, _ -> finish() }.show()
        }
    }

    private fun importFrom(uri: Uri) {
        val raw = runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Não foi possível ler o arquivo.")
        }.getOrElse { error ->
            AlertDialog.Builder(this).setTitle("Falha ao ler arquivo")
                .setMessage(error.message ?: "Arquivo indisponível.")
                .setPositiveButton("OK") { _, _ -> finish() }.show()
            return
        }
        if (raw.length > 2_000_000) {
            AlertDialog.Builder(this).setTitle("Arquivo muito grande")
                .setMessage("O backup excede o limite seguro de 2 MB.")
                .setPositiveButton("OK") { _, _ -> finish() }.show()
            return
        }
        val validationError = validateBackup(raw)
        if (validationError != null) {
            AlertDialog.Builder(this).setTitle("Backup inválido")
                .setMessage(validationError)
                .setPositiveButton("OK") { _, _ -> finish() }.show()
            return
        }
        AlertDialog.Builder(this).setTitle("Restaurar configurações?")
            .setMessage("A restauração substituirá as preferências incluídas no arquivo. Antes disso, será criado automaticamente um backup das configurações atuais. Deseja continuar?")
            .setNegativeButton("Cancelar") { _, _ -> finish() }
            .setPositiveButton("Restaurar") { _, _ ->
                val error = applyBackup(raw)
                if (error == null) {
                    sendBroadcast(Intent(ACTION_CONFIG_RESTORED).setPackage(packageName))
                    AlertDialog.Builder(this).setTitle("Restauração concluída")
                        .setMessage("As preferências foram restauradas. O teclado recebeu a atualização.")
                        .setPositiveButton("OK") { _, _ -> finish() }.show()
                } else {
                    AlertDialog.Builder(this).setTitle("Falha na restauração")
                        .setMessage(error)
                        .setPositiveButton("OK") { _, _ -> finish() }.show()
                }
            }.show()
    }

    private fun createBackupJson(): JSONObject {
        val result = JSONObject()
        preferences.all.forEach { (key, value) ->
            if (key == "workshop_pre_restore_backup_v1" || WorkshopConfigPolicy.isSensitiveKey(key)) return@forEach
            when (value) {
                is String -> result.put(key, value)
                is Boolean -> result.put(key, value)
                is Int -> result.put(key, value)
                is Long -> result.put(key, value)
                is Float -> result.put(key, value.toDouble())
                is Set<*> -> result.put(key, JSONArray(value.filterIsInstance<String>()))
            }
        }
        result.put("_format", "teclado-oficina-v1")
        result.put("_version", 1)
        result.put("_exported_at", System.currentTimeMillis())
        val serializedPayload = JSONObject(result.toString())
        result.put("_checksum", WorkshopBackupIntegrity.checksum(canonicalJson(serializedPayload)))
        return result
    }

    private fun validateBackup(raw: String): String? = runCatching {
        val data = JSONObject(raw)
        require(data.optString("_format") == "teclado-oficina-v1") { "Formato de backup não reconhecido." }
        require(data.optInt("_version", -1) == 1) { "Versão de backup não suportada." }
        val checksum = data.optString("_checksum")
        require(checksum.isNotBlank()) { "O arquivo não contém a assinatura de integridade." }
        val unsigned = JSONObject(data.toString()).apply { remove("_checksum") }
        require(WorkshopBackupIntegrity.isValid(canonicalJson(unsigned), checksum)) {
            "A assinatura não corresponde ao conteúdo. O arquivo pode estar incompleto ou alterado."
        }
        val keys = data.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key.startsWith("_") || WorkshopConfigPolicy.isSensitiveKey(key)) continue
            when (val value = data.get(key)) {
                is String, is Boolean, is Number -> Unit
                is JSONArray -> for (index in 0 until value.length()) {
                    require(value.get(index) is String) { "A coleção '$key' contém dados incompatíveis." }
                }
                JSONObject.NULL -> Unit
                else -> error("O campo '$key' possui um tipo não suportado.")
            }
        }
    }.exceptionOrNull()?.message

    private fun applyBackup(raw: String): String? = runCatching {
        val data = JSONObject(raw)
        val currentBackup = createBackupJson().toString()
        val editor = preferences.edit()
        val keys = data.keys().asSequence().toList()
        val importedKeys = keys.filter { key ->
            if (key.startsWith("_") || key == "workshop_pre_restore_backup_v1" ||
                WorkshopConfigPolicy.isSensitiveKey(key)) return@filter false
            data.get(key) != JSONObject.NULL
        }.toSet()
        WorkshopConfigPolicy.keysToRemove(
            existingKeys = preferences.all.keys,
            importedKeys = importedKeys,
            preserveProfileData = false
        ).forEach(editor::remove)
        keys.forEach { key ->
            if (key.startsWith("_") || key == "workshop_pre_restore_backup_v1" ||
                WorkshopConfigPolicy.isSensitiveKey(key)) return@forEach
            when (val value = data.get(key)) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Number -> editor.putFloat(key, value.toFloat())
                is JSONArray -> {
                    val values = mutableSetOf<String>()
                    for (index in 0 until value.length()) values.add(value.getString(index))
                    editor.putStringSet(key, values)
                }
            }
        }
        editor.putString("workshop_pre_restore_backup_v1", currentBackup)
        require(editor.commit()) { "Não foi possível persistir as configurações restauradas." }
    }.exceptionOrNull()?.message

    private fun canonicalJson(value: Any): String = when (value) {
        is JSONObject -> value.keys().asSequence().toList().sorted().joinToString(",", "{", "}") { key ->
            JSONObject.quote(key) + ":" + canonicalJson(value.get(key))
        }
        is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { index ->
            canonicalJson(value.get(index))
        }
        is String -> JSONObject.quote(value)
        JSONObject.NULL -> "null"
        is Number, is Boolean -> value.toString()
        else -> JSONObject.quote(value.toString())
    }
}
