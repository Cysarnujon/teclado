package com.meueditor.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayOutputStream
import java.net.URL
import java.net.URLConnection
import java.util.Locale

/** Conversões reais nesta versão: imagens JPG/PNG/WEBP e textos TXT/HTML/MD. */
class ConverterActivity : AppCompatActivity() {
    private val requestPick = 4101
    private val requestSave = 4102
    private var sourceUri: Uri? = null
    private var sourceBytes: ByteArray? = null
    private var sourceName = ""
    private var sourcePlatformUrl: String? = null
    private var sourcePlatformName: String? = null
    private lateinit var platformOpenButton: Button
    private var pendingOutput: ByteArray? = null
    private var pendingOutputName = ""
    private lateinit var categorySpinner: Spinner
    private lateinit var formatSpinner: Spinner
    private lateinit var sourceLabel: TextView
    private lateinit var statusLabel: TextView
    private lateinit var convertButton: Button
    private lateinit var urlInput: EditText

    private val categories = linkedMapOf(
        "Documentos" to listOf("TXT", "HTML", "MD", "PDF", "DOCX", "ODT", "RTF", "EPUB"),
        "Planilhas" to listOf("CSV", "TSV", "XLSX", "ODS", "NUMBERS"),
        "Imagens" to listOf("JPG", "PNG", "WEBP", "GIF", "BMP", "TIFF", "SVG", "HEIC", "AVIF"),
        "Áudios" to listOf("MP3", "WAV", "FLAC", "AAC", "OGG", "M4A", "OPUS", "AIFF"),
        "Vídeos" to listOf("MP4", "MKV", "AVI", "MOV", "WEBM", "WMV", "3GP"),
        "Compactados" to listOf("ZIP", "7Z", "TAR", "GZ", "BZ2", "XZ", "RAR"),
        "Código e dados" to listOf("JSON", "XML", "YAML", "HTML", "CSS", "JS", "TS", "PY", "JAVA", "KT", "SQL"),
        "Apresentações" to listOf("PPTX", "ODP", "PDF", "KEY"),
        "E-books" to listOf("EPUB", "PDF", "MOBI", "AZW3", "TXT", "HTML"),
        "Modelos 3D" to listOf("OBJ", "STL", "FBX", "GLB", "GLTF", "PLY", "3MF")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(15, 17, 23)
        window.navigationBarColor = Color.rgb(15, 17, 23)
        buildScreen()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(15, 17, 23))
            setPadding(dp(16), dp(12), dp(16), dp(18))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(Button(this).apply {
            text = "‹"; textSize = 28f; setTextColor(Color.WHITE); setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(48), dp(52)))
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(TextView(this).apply {
            text = "Conversor Universal"; textSize = 21f; setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD)
        })
        heading.addView(TextView(this).apply {
            text = "Arquivos, links e formatos"; textSize = 12f; setTextColor(Color.rgb(160, 166, 180))
        })
        header.addView(heading)
        root.addView(header)

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(12), 0, dp(12)) }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(sectionTitle("1. Escolher arquivo"))
        content.addView(actionButton("＋  Selecionar arquivo do celular") { chooseFile() })
        sourceLabel = infoText("Nenhum arquivo selecionado")
        content.addView(sourceLabel)

        content.addView(sectionTitle("Ou importar por link"))
        urlInput = EditText(this).apply {
            hint = "https://site.com/arquivo"; setHintTextColor(Color.rgb(115, 122, 137))
            setTextColor(Color.WHITE); textSize = 14f; setSingleLine(true)
            setPadding(dp(12), dp(12), dp(12), dp(12)); setBackgroundColor(Color.rgb(34, 38, 48))
        }
        content.addView(urlInput, LinearLayout.LayoutParams(-1, dp(50)))
        content.addView(actionButton("↓  Importar link direto ou reconhecer YouTube/Spotify") { importUrl() })
        platformOpenButton = actionButton("Abrir link no aplicativo") { openPlatformLink() }
        platformOpenButton.visibility = View.GONE
        content.addView(platformOpenButton)

        content.addView(sectionTitle("2. Categoria"))
        categorySpinner = Spinner(this)
        categorySpinner.adapter = spinnerAdapter(categories.keys.toList())
        content.addView(categorySpinner, LinearLayout.LayoutParams(-1, dp(48)))

        content.addView(sectionTitle("3. Formato de destino"))
        formatSpinner = Spinner(this)
        content.addView(formatSpinner, LinearLayout.LayoutParams(-1, dp(48)))

        categorySpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                val key = categories.keys.elementAt(position)
                formatSpinner.adapter = spinnerAdapter(categories[key] ?: emptyList())
                refreshSupport()
            }
        }
        formatSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) { refreshSupport() }
        }

        content.addView(sectionTitle("4. Conversão"))
        statusLabel = infoText("Selecione um arquivo e um formato.")
        content.addView(statusLabel)
        convertButton = actionButton("Converter arquivo") { startConversion() }
        content.addView(convertButton)
        content.addView(sectionTitle("Recursos desta versão"))
        content.addView(infoText("Conversão offline ativa: imagens JPG/PNG/WEBP; documentos TXT/HTML/MD para PDF; planilhas CSV/TSV; formatação JSON/XML."))
        content.addView(infoText("DOCX, XLSX/ODS, áudio, vídeo, compactados avançados e modelos 3D ainda precisam de motores próprios. O app não simula conversões indisponíveis."))
        content.addView(infoText("Links aceitos: arquivos diretos, vídeos do YouTube, Shorts, playlists e vídeos; Spotify: músicas, álbuns, artistas, playlists e podcasts. Links de streaming são reconhecidos e abertos no serviço, não convertidos ou baixados."))
        setContentView(root)
        refreshSupport()
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value; setTextColor(Color.WHITE); textSize = 15f; setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(20), 0, dp(8))
    }

    private fun infoText(value: String) = TextView(this).apply {
        text = value; setTextColor(Color.rgb(174, 181, 195)); textSize = 13f
        setPadding(dp(4), dp(8), dp(4), dp(8))
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 14f; setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(48, 91, 160)); setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) }
    }

    private fun spinnerAdapter(values: List<String>) = ArrayAdapter(this, android.R.layout.simple_spinner_item, values).also {
        it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
    }

    private fun chooseFile() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
        }, requestPick)
    }

    private fun importUrl() {
        val link = urlInput.text.toString().trim()
        if (!link.startsWith("https://") && !link.startsWith("http://")) {
            statusLabel.text = "Informe um link HTTP ou HTTPS válido."; return
        }
        val host = runCatching { Uri.parse(link).host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        val platform = when {
            host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com") || host == "m.youtube.com" -> "YouTube"
            host == "spotify.com" || host.endsWith(".spotify.com") || host == "spotify.link" -> "Spotify"
            else -> null
        }
        if (platform != null) {
            sourcePlatformUrl = link
            sourcePlatformName = platform
            sourceUri = null
            sourceBytes = null
            sourceName = if (platform == "YouTube") "link_youtube" else "link_spotify"
            sourceLabel.text = "Link reconhecido: $platform\n$link"
            platformOpenButton.text = "▶  Abrir no $platform"
            platformOpenButton.visibility = View.VISIBLE
            statusLabel.text = if (platform == "YouTube") "Link do YouTube reconhecido. Você pode abrir o vídeo, Short ou playlist no aplicativo ou navegador. O streaming não será baixado pelo conversor."
                else "Link do Spotify reconhecido. Você pode abrir música, álbum, artista, playlist ou podcast no aplicativo ou navegador. O áudio protegido não será extraído."
            return
        }
        sourcePlatformUrl = null
        sourcePlatformName = null
        platformOpenButton.visibility = View.GONE
        statusLabel.text = "Importando arquivo do link..."
        Thread {
            try {
                val connection: URLConnection = URL(link).openConnection().apply {
                    connectTimeout = 15000; readTimeout = 20000
                    setRequestProperty("User-Agent", "TecladoBarraPro-Converter/1.0")
                }
                val output = ByteArrayOutputStream()
                connection.getInputStream().use { input ->
                    val buffer = ByteArray(8192); var total = 0
                    while (true) {
                        val count = input.read(buffer); if (count < 0) break
                        total += count
                        if (total > 30 * 1024 * 1024) throw IllegalArgumentException("O limite de importação é 30 MB.")
                        output.write(buffer, 0, count)
                    }
                }
                val name = URL(link).path.substringAfterLast('/').ifBlank { "arquivo_importado" }
                runOnUiThread {
                    sourceBytes = output.toByteArray(); sourceUri = null; sourceName = name
                    sourceLabel.text = "Arquivo importado: " + sourceName + " (" + (sourceBytes?.size ?: 0) + " bytes)"
                    statusLabel.text = "Link importado. Escolha o formato de destino."
                }
            } catch (error: Exception) {
                runOnUiThread { statusLabel.text = "Falha ao importar: " + (error.message ?: "link indisponível") }
            }
        }.start()
    }

    private fun openPlatformLink() {
        val link = sourcePlatformUrl ?: return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
        } catch (_: Exception) {
            statusLabel.text = "Não foi possível abrir o link. Verifique se há um navegador instalado."
        }
    }

    private fun refreshSupport() {
        if (!::statusLabel.isInitialized || !::convertButton.isInitialized) return
        val category = categorySpinner.selectedItem?.toString().orEmpty()
        val format = formatSpinner.selectedItem?.toString().orEmpty()
        val supported = (category == "Imagens" && format in listOf("JPG", "PNG", "WEBP")) ||
            (category == "Documentos" && format in listOf("TXT", "HTML", "MD", "PDF")) ||
            (category == "Planilhas" && format in listOf("CSV", "TSV")) ||
            (category == "Código e dados" && format in listOf("JSON", "XML"))
        convertButton.isEnabled = supported
        convertButton.alpha = if (supported) 1f else 0.45f
        statusLabel.text = if (supported) "Formato disponível para conversão nesta versão."
            else "Este formato está no catálogo, mas o mecanismo de conversão ainda não foi integrado."
    }

    private fun startConversion() {
        if (sourcePlatformUrl != null) {
            statusLabel.text = "Este é um link de streaming do ${sourcePlatformName}. Use o botão Abrir no serviço; ele não é um arquivo para conversão."
            return
        }
        if (sourceUri == null && sourceBytes == null) {
            statusLabel.text = "Selecione um arquivo ou importe um link primeiro."; return
        }
        val category = categorySpinner.selectedItem?.toString().orEmpty()
        val format = formatSpinner.selectedItem?.toString().orEmpty()
        convertButton.isEnabled = false
        statusLabel.text = "Convertendo..."
        Thread {
            try {
                val input = sourceBytes ?: contentResolver.openInputStream(sourceUri!!)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Não foi possível ler o arquivo.")
                val converted = if (category == "Imagens") convertImage(input, format) else convertText(input, format)
                val base = sourceName.substringBeforeLast('.', sourceName.ifBlank { "arquivo" })
                pendingOutput = converted
                pendingOutputName = base + "." + format.lowercase(Locale.ROOT)
                runOnUiThread {
                    statusLabel.text = "Conversão concluída. Escolha onde salvar o resultado."
                    saveOutput()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    statusLabel.text = "Não foi possível converter: " + (error.message ?: "erro desconhecido")
                    convertButton.isEnabled = true
                }
            }
        }.start()
    }

    private fun convertImage(input: ByteArray, format: String): ByteArray {
        val bitmap = BitmapFactory.decodeByteArray(input, 0, input.size)
            ?: throw IllegalArgumentException("O arquivo não é uma imagem compatível.")
        try {
            val output = ByteArrayOutputStream()
            val compression = when (format) {
                "JPG" -> Bitmap.CompressFormat.JPEG
                "PNG" -> Bitmap.CompressFormat.PNG
                "WEBP" -> Bitmap.CompressFormat.WEBP
                else -> throw IllegalArgumentException("Formato de imagem não suportado.")
            }
            if (!bitmap.compress(compression, if (format == "PNG") 100 else 92, output))
                throw IllegalStateException("Falha ao gerar a imagem.")
            return output.toByteArray()
        } finally { bitmap.recycle() }
    }

    private fun convertText(input: ByteArray, format: String): ByteArray {
        val original = input.toString(Charsets.UTF_8)
        val extension = sourceName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val plain = if (extension == "html" || original.trimStart().startsWith("<!doctype html", true)) {
            original.replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
                .replace(Regex("(?is)<style[^>]*>.*?</style>"), "")
                .replace(Regex("(?s)<[^>]+>"), " ")
                .replace(Regex("&nbsp;|&#160;", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("&amp;", RegexOption.IGNORE_CASE), "&")
                .replace(Regex("&lt;", RegexOption.IGNORE_CASE), "<")
                .replace(Regex("&gt;", RegexOption.IGNORE_CASE), ">")
                .replace(Regex("\\s+"), " ").trim()
        } else original
        val result = when (format) {
            "TXT" -> plain
            "MD" -> if (extension == "html") plain else original
            "HTML" -> if (extension == "html") original else {
                val escaped = plain.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                "<!doctype html><html><head><meta charset=\"utf-8\"><title>Documento convertido</title></head><body><pre>" + escaped + "</pre></body></html>"
            }
            "PDF" -> return createPdf(plain)
            "CSV" -> convertDelimited(original, if (extension == "tsv") '\t' else ',').toByteArray(Charsets.UTF_8)
            "TSV" -> convertDelimited(original, if (extension == "csv") ',' else '\t', '\t').toByteArray(Charsets.UTF_8)
            "JSON" -> {
                if (extension != "json") throw IllegalArgumentException("Selecione um arquivo .json para formatar JSON.")
                val value = org.json.JSONTokener(original).nextValue()
                when (value) {
                    is org.json.JSONObject -> value.toString(2)
                    is org.json.JSONArray -> value.toString(2)
                    else -> value.toString()
                }
            }
            "XML" -> {
                if (extension != "xml") throw IllegalArgumentException("Selecione um arquivo .xml para formatar XML.")
                val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                val document = factory.newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(original)))
                val transformer = javax.xml.transform.TransformerFactory.newInstance().newTransformer()
                transformer.setOutputProperty(javax.xml.transform.OutputKeys.INDENT, "yes")
                transformer.setOutputProperty(javax.xml.transform.OutputKeys.ENCODING, "UTF-8")
                transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2")
                val writer = java.io.StringWriter()
                transformer.transform(javax.xml.transform.dom.DOMSource(document), javax.xml.transform.stream.StreamResult(writer))
                writer.toString()
            }
            else -> throw IllegalArgumentException("Este formato ainda não possui mecanismo de conversão.")
        }
        return result.toByteArray(Charsets.UTF_8)
    }

    private fun convertDelimited(text: String, sourceDelimiter: Char, targetDelimiter: Char = ','): String {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' && quoted && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                ch == sourceDelimiter && !quoted -> { row.add(cell.toString()); cell.setLength(0) }
                (ch == '\n' || ch == '\r') && !quoted -> {
                    if (ch == '\n' || i + 1 >= text.length || text[i + 1] != '\n') {
                        row.add(cell.toString()); rows.add(row.toList()); row.clear(); cell.setLength(0)
                    }
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row.toList()) }
        return rows.joinToString("\n") { values ->
            values.joinToString(targetDelimiter.toString()) { value ->
                if (value.contains(targetDelimiter) || value.contains('"') || value.contains('\n')) "\"" + value.replace("\"", "\"\"") + "\""
                else value
            }
        }
    }

    private fun createPdf(text: String): ByteArray {
        val pdf = PdfDocument()
        val paint = Paint().apply { textSize = 11f; color = Color.BLACK; isAntiAlias = true }
        val width = 595
        val height = 842
        val lines = mutableListOf<String>()
        text.split("\n").forEach { paragraph ->
            if (paragraph.isEmpty()) { lines.add(""); return@forEach }
            var current = ""
            paragraph.split(Regex("\\s+")).forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) > 510f && current.isNotEmpty()) { lines.add(current); current = word }
                else current = candidate
            }
            lines.add(current)
        }
        var index = 0
        var pageNumber = 1
        do {
            val info = PdfDocument.PageInfo.Builder(width, height, pageNumber).create()
            val page = pdf.startPage(info)
            var y = 48f
            while (index < lines.size && y < height - 40f) {
                page.canvas.drawText(lines[index], 42f, y, paint)
                y += 16f
                index++
            }
            pdf.finishPage(page)
            pageNumber++
        } while (index < lines.size)
        val output = ByteArrayOutputStream()
        pdf.writeTo(output)
        pdf.close()
        return output.toByteArray()
    }

    private fun saveOutput() {
        val format = formatSpinner.selectedItem?.toString().orEmpty()
        val mime = when (format) {
            "JPG" -> "image/jpeg"; "PNG" -> "image/png"; "WEBP" -> "image/webp"
            "HTML" -> "text/html"; "MD" -> "text/markdown"; "PDF" -> "application/pdf"; "CSV" -> "text/csv"; "TSV" -> "text/tab-separated-values"; "JSON" -> "application/json"; "XML" -> "application/xml"; else -> "text/plain"
        }
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = mime
            putExtra(Intent.EXTRA_TITLE, pendingOutputName)
        }, requestSave)
    }

    @Deprecated("Compatibility with the current app structure.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data?.data == null) return
        when (requestCode) {
            requestPick -> {
                sourceUri = data.data; sourceBytes = null
                sourceName = runCatching {
                    contentResolver.query(sourceUri!!, null, null, null, null)?.use { cursor ->
                        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else "arquivo"
                    } ?: "arquivo"
                }.getOrDefault("arquivo")
                sourceLabel.text = "Selecionado: " + sourceName
                refreshSupport()
            }
            requestSave -> {
                val bytes = pendingOutput ?: return
                try {
                    contentResolver.openOutputStream(data.data!!)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("Não foi possível gravar o arquivo.")
                    statusLabel.text = "Salvo com sucesso: " + pendingOutputName
                    Toast.makeText(this, "Arquivo convertido e salvo.", Toast.LENGTH_LONG).show()
                } catch (error: Exception) {
                    statusLabel.text = "Erro ao salvar: " + (error.message ?: "falha de gravação")
                } finally {
                    pendingOutput = null; convertButton.isEnabled = true
                }
            }
        }
    }
}
