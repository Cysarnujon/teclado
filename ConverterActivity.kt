package com.meueditor.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.net.URL
import java.net.URLConnection
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Conversões offline: imagens JPG/PNG/WEBP/BMP, documentos TXT/HTML/MD/PDF, planilhas CSV/TSV, JSON/XML/YAML e ZIP. */
class ConverterActivity : AppCompatActivity() {
    private val requestPick = 4101
    private val requestSave = 4102
    private val maxFileBytes = 50 * 1024 * 1024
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

    // Paleta estilo Gboard (mesma de showKeyboardSettings no serviço),
    // resolvida do tema salvo em teclado_config na abertura da tela.
    private var lightTheme = false
    private var inkColor = Color.WHITE
    private var mutedColor = Color.parseColor("#9AA0A6")
    private var surfaceColor = Color.parseColor("#141418")
    private var cellColor = Color.parseColor("#292C33")
    private var borderColor = Color.parseColor("#41444D")
    private var accentColor = Color.parseColor("#8AB4F8")
    private var fluentTypeface: Typeface? = null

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
        // Mesmo tema do teclado/editor: fundo conforme tema escuro/claro,
        // em vez do fundo escuro fixo anterior.
        val theme = getSharedPreferences("teclado_config", MODE_PRIVATE)
            .getString("theme", "CinzaEscuro") ?: "CinzaEscuro"
        lightTheme = theme == "Claro" || theme == "Google"
        inkColor = when {
            theme == "CinzaEscuro" -> Color.parseColor("#F1F3F5")
            lightTheme -> Color.parseColor("#202124")
            else -> Color.WHITE
        }
        mutedColor = when {
            theme == "CinzaEscuro" -> Color.parseColor("#A7AEBA")
            lightTheme -> Color.parseColor("#5F6368")
            else -> Color.parseColor("#9AA0A6")
        }
        surfaceColor = when {
            theme == "CinzaEscuro" -> Color.parseColor("#24272E")
            lightTheme -> Color.WHITE
            else -> Color.parseColor("#141418")
        }
        cellColor = when (theme) {
            "Claro", "Google" -> Color.parseColor("#F1F3F4")
            "CinzaEscuro" -> Color.parseColor("#2E3238")
            "Azul" -> Color.parseColor("#1E40AF")
            "Roxo" -> Color.parseColor("#4C1D95")
            else -> Color.parseColor("#292C33")
        }
        borderColor = Color.parseColor(
            when {
                theme == "CinzaEscuro" -> "#363C44"
                lightTheme -> "#DADCE0"
                else -> "#41444D"
            }
        )
        accentColor = Color.parseColor(if (lightTheme) "#2563EB" else "#8AB4F8")
        // Ícones Fluent da mesma fonte em assets usada pelo serviço; se a
        // fonte não carregar, os ícones caem para um glifo simples.
        fluentTypeface = runCatching {
            Typeface.createFromAsset(assets, "fonts/Fonte Fluent.ttf")
        }.getOrNull()
        window.statusBarColor = surfaceColor
        window.navigationBarColor = surfaceColor
        if (lightTheme && Build.VERSION.SDK_INT >= 23) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        buildScreen()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** Ícone Fluent 24sp numa coluna de 40dp, como nas Configurações. */
    private fun iconView(code: Int, fallback: String, color: Int = inkColor) = TextView(this).apply {
        text = if (fluentTypeface != null) String(Character.toChars(code)) else fallback
        fluentTypeface?.let { typeface = it }
        setTextColor(color)
        textSize = 24f
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun subtitleView(value: String) = TextView(this).apply {
        text = value
        setTextColor(mutedColor)
        textSize = 13f
        setPadding(0, dp(2), 0, 0)
    }

    /**
     * Linha estilo Gboard: ícone Fluent à esquerda, título e subtítulo
     * cinza, sem caixa. [subtitle] pode ser a própria view de status/fonte,
     * que continua sendo atualizada pelo restante do código.
     */
    private fun settingsRow(
        iconCode: Int,
        fallback: String,
        title: String,
        subtitle: TextView?,
        onTap: (() -> Unit)? = null
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            if (onTap != null) {
                isClickable = true
                isFocusable = true
                setOnClickListener { onTap() }
            }
        }
        row.addView(iconView(iconCode, fallback))
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(20)
            }
        }
        texts.addView(TextView(this).apply {
            text = title
            setTextColor(inkColor)
            textSize = 17f
        })
        if (subtitle != null) texts.addView(subtitle)
        row.addView(texts)
        return row
    }

    private fun sectionRow(iconCode: Int, fallback: String, title: String, subtitle: String) =
        settingsRow(iconCode, fallback, title, if (subtitle.isBlank()) null else subtitleView(subtitle))

    private fun actionRow(iconCode: Int, fallback: String, title: String, subtitle: String, action: () -> Unit) =
        settingsRow(iconCode, fallback, title, if (subtitle.isBlank()) null else subtitleView(subtitle), action)

    /** Controles da seção alinhados sob o título (recuo de 76dp, como nas Configurações). */
    private fun controlParams(height: Int, topMarginDp: Int = 4) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height).apply {
            leftMargin = dp(76)
            rightMargin = dp(16)
            topMargin = dp(topMarginDp)
            bottomMargin = dp(8)
        }

    private fun fieldBackground() = GradientDrawable().apply {
        setColor(cellColor)
        cornerRadius = dp(12).toFloat()
        setStroke(dp(1), borderColor)
    }

    /** Spinner sem a caixa clara padrão: fundo do tema, texto do tema e seta discreta. */
    private fun spinnerRow(spinner: Spinner): FrameLayout {
        spinner.background = fieldBackground()
        spinner.setPadding(dp(4), 0, dp(36), 0)
        val wrapper = FrameLayout(this)
        wrapper.addView(
            spinner,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        wrapper.addView(TextView(this).apply {
            text = "⌄"
            setTextColor(mutedColor)
            textSize = 18f
            gravity = Gravity.CENTER
            isClickable = false
            isFocusable = false
            layoutParams = FrameLayout.LayoutParams(dp(36), ViewGroup.LayoutParams.MATCH_PARENT).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
            }
        })
        return wrapper
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(surfaceColor)
        }
        // Cabeçalho: voltar consistente (seta Fluent) + título grande e subtítulo.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(12), dp(16), dp(8))
        }
        header.addView(Button(this).apply {
            text = if (fluentTypeface != null) String(Character.toChars(0x100495)) else "‹" // arrow_left_24_regular
            fluentTypeface?.let { typeface = it }
            textSize = 24f
            setTextColor(inkColor)
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Voltar"
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(48), dp(52)))
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(TextView(this).apply {
            text = "Conversor Universal"; textSize = 20f; setTextColor(inkColor); setTypeface(null, Typeface.BOLD)
        })
        heading.addView(TextView(this).apply {
            text = "Arquivos, links e formatos"; textSize = 13f; setTextColor(mutedColor)
            setPadding(0, dp(2), 0, 0)
        })
        header.addView(heading)
        root.addView(header)

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(24))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        sourceLabel = subtitleView("Nenhum arquivo selecionado")
        content.addView(
            settingsRow(0x1023C2, "•", "Escolher arquivo", sourceLabel) // folder_open_24_regular
        )
        content.addView(
            actionRow(0x100052, "+", "Selecionar arquivo do celular", "") { chooseFile() } // add_circle_24_regular
        )

        content.addView(
            sectionRow(0x102D54, "•", "Ou importar por link", "Arquivo direto, YouTube ou Spotify") // link_24_regular
        )
        urlInput = EditText(this).apply {
            hint = "https://site.com/arquivo"; setHintTextColor(mutedColor)
            setTextColor(inkColor); textSize = 16f; setSingleLine(true)
            setPadding(dp(12), dp(12), dp(12), dp(12)); background = fieldBackground()
        }
        content.addView(urlInput, controlParams(dp(52)))
        content.addView(
            actionRow(
                0x1003A9, "↓", "Importar link",
                "Link direto ou reconhecer YouTube/Spotify"
            ) { importUrl() } // arrow_download_24_regular
        )
        platformOpenButton = actionButton("Abrir link no aplicativo", filled = false) { openPlatformLink() }
        platformOpenButton.visibility = View.GONE
        content.addView(platformOpenButton, controlParams(dp(52)))

        content.addView(
            sectionRow(0x10406C, "•", "Categoria", "Documentos, imagens, áudios e mais") // shapes_24_regular
        )
        categorySpinner = Spinner(this)
        categorySpinner.adapter = spinnerAdapter(categories.keys.toList())
        content.addView(spinnerRow(categorySpinner), controlParams(dp(52)))

        content.addView(
            sectionRow(0x101B8C, "•", "Formato de destino", "Formato do arquivo convertido") // document_24_regular
        )
        formatSpinner = Spinner(this)
        content.addView(spinnerRow(formatSpinner), controlParams(dp(52)))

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

        statusLabel = subtitleView("Selecione um arquivo e um formato.")
        content.addView(
            settingsRow(0x10060F, "•", "Conversão", statusLabel) // arrow_sync_24_regular
        )
        convertButton = actionButton("Converter arquivo", filled = true) { startConversion() }
        content.addView(convertButton, controlParams(dp(52), topMarginDp = 12))
        content.addView(
            sectionRow(0x102985, "•", "Recursos desta versão", "") // info_24_regular
        )
        content.addView(infoText("Conversão offline ativa: imagens JPG/PNG/WEBP/BMP; documentos TXT/HTML/MD/PDF (com conversão estruturada HTML ↔ MD); planilhas CSV/TSV (incluindo ↔ JSON/YAML); formatação e conversão JSON/XML/YAML; compactação ZIP de qualquer arquivo."))
        content.addView(infoText("DOCX, XLSX/ODS, áudio, vídeo, descompactação avançada e modelos 3D ainda precisam de motores próprios. O app não simula conversões indisponíveis."))
        content.addView(infoText("Links aceitos: arquivos diretos, vídeos do YouTube, Shorts, playlists e vídeos; Spotify: músicas, álbuns, artistas, playlists e podcasts. Links de streaming são reconhecidos e abertos no serviço, não convertidos ou baixados."))
        setContentView(root)
        refreshSupport()
    }

    private fun infoText(value: String) = TextView(this).apply {
        text = value; setTextColor(mutedColor); textSize = 13f
        setLineSpacing(dp(3).toFloat(), 1f)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            leftMargin = dp(76)
            rightMargin = dp(16)
            bottomMargin = dp(10)
        }
    }

    /**
     * Botão sem caixa clara: ação principal em pílula de destaque; ação
     * secundária como texto simples alinhado à esquerda, como nas listas.
     */
    private fun actionButton(label: String, filled: Boolean, action: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 16f
        if (filled) {
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2563EB"))
                cornerRadius = dp(26).toFloat()
            }
        } else {
            setTextColor(accentColor)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setPadding(dp(4), dp(8), dp(4), dp(8))
            background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
        }
        setOnClickListener { action() }
    }

    private fun spinnerAdapter(values: List<String>): ArrayAdapter<String> =
        object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, values) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                styleSpinnerItem(super.getView(position, convertView, parent), dropdown = false)

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
                styleSpinnerItem(super.getDropDownView(position, convertView, parent), dropdown = true)
        }

    private fun styleSpinnerItem(view: View, dropdown: Boolean): View {
        (view as? TextView)?.apply {
            setTextColor(inkColor)
            textSize = 16f
            setPadding(dp(12), dp(14), dp(12), dp(14))
            if (dropdown) setBackgroundColor(surfaceColor)
        }
        return view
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
            platformOpenButton.text = "Abrir no $platform"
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
                    sourceLabel.text = "Arquivo importado: $sourceName (${sourceBytes?.size ?: 0} bytes)"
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
        val supported = (category == "Imagens" && format in listOf("JPG", "PNG", "WEBP", "BMP")) ||
            (category == "Documentos" && format in listOf("TXT", "HTML", "MD", "PDF")) ||
            (category == "Planilhas" && format in listOf("CSV", "TSV")) ||
            (category == "Compactados" && format == "ZIP") ||
            (category == "Código e dados" && format in listOf("JSON", "XML", "YAML", "HTML"))
        convertButton.isEnabled = supported
        convertButton.alpha = if (supported) 1f else 0.45f
        statusLabel.text = if (supported) "Formato disponível para conversão nesta versão."
        else "Este formato está no catálogo, mas o mecanismo de conversão ainda não foi integrado."
    }

    private fun readUriBounded(uri: Uri): ByteArray {
        val out = ByteArrayOutputStream()
        contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                total += read
                if (total > maxFileBytes) throw IllegalArgumentException("O arquivo excede o limite de 50 MB.")
                out.write(buf, 0, read)
            }
        } ?: throw IllegalStateException("Não foi possível ler o arquivo.")
        return out.toByteArray()
    }

    private fun startConversion() {
        if (sourcePlatformUrl != null) {
            statusLabel.text = "Este é um link de streaming do $sourcePlatformName. Use o botão Abrir no serviço; ele não é um arquivo para conversão."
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
                val input = sourceBytes ?: readUriBounded(sourceUri!!)
                val converted = when {
                    category == "Imagens" -> convertImage(input, format)
                    category == "Compactados" && format == "ZIP" -> compressToZip(input, sourceName.ifBlank { "arquivo" })
                    else -> convertText(input, format)
                }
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

    private fun compressToZip(input: ByteArray, entryName: String): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            val safeName = entryName.substringAfterLast('/').ifBlank { "arquivo" }
            zip.putNextEntry(ZipEntry(safeName))
            zip.write(input)
            zip.closeEntry()
        }
        return output.toByteArray()
    }

    @Suppress("DEPRECATION")
    private fun convertImage(input: ByteArray, format: String): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(input, 0, input.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("O arquivo não é uma imagem compatível.")
        }
        var sample = 1
        while (bounds.outWidth / sample > 4096 || bounds.outHeight / sample > 4096) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = BitmapFactory.decodeByteArray(input, 0, input.size, decodeOpts)
            ?: throw IllegalArgumentException("O arquivo não é uma imagem compatível.")
        try {
            if (format == "BMP") return encodeBmp(bitmap)
            val output = ByteArrayOutputStream()
            val compression = when (format) {
                "JPG" -> Bitmap.CompressFormat.JPEG
                "PNG" -> Bitmap.CompressFormat.PNG
                "WEBP" -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                else -> throw IllegalArgumentException("Formato de imagem não suportado.")
            }
            if (!bitmap.compress(compression, if (format == "PNG") 100 else 92, output))
                throw IllegalStateException("Falha ao gerar a imagem.")
            return output.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    private fun encodeBmp(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val rowBytes = width * 3
        val rowPadding = (4 - (rowBytes % 4)) % 4
        val imageSize = (rowBytes + rowPadding) * height
        val fileSize = 54 + imageSize
        val out = ByteArrayOutputStream(fileSize)

        fun writeIntLe(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        fun writeShortLe(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        // BITMAPFILEHEADER (14 bytes)
        out.write('B'.code); out.write('M'.code)
        writeIntLe(fileSize)
        writeIntLe(0)
        writeIntLe(54)

        // BITMAPINFOHEADER (40 bytes)
        writeIntLe(40)
        writeIntLe(width)
        writeIntLe(height)
        writeShortLe(1)
        writeShortLe(24)
        writeIntLe(0)
        writeIntLe(imageSize)
        writeIntLe(2835)
        writeIntLe(2835)
        writeIntLe(0)
        writeIntLe(0)

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        for (y in height - 1 downTo 0) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val p = pixels[rowOffset + x]
                out.write(p and 0xFF)
                out.write((p shr 8) and 0xFF)
                out.write((p shr 16) and 0xFF)
            }
            repeat(rowPadding) { out.write(0) }
        }
        return out.toByteArray()
    }

    private fun convertText(input: ByteArray, format: String): ByteArray {
        val original = input.toString(Charsets.UTF_8)
        val extension = sourceName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val isHtml = extension == "html" || extension == "htm" || original.trimStart().startsWith("<!doctype html", true) || original.trimStart().startsWith("<html", true)
        val plain = if (isHtml) htmlToPlainText(original) else original

        val result = when (format) {
            "TXT" -> plain
            "MD" -> if (isHtml) htmlToMarkdown(original) else original
            "HTML" -> when {
                isHtml -> original
                extension == "md" || extension == "markdown" -> markdownToHtml(original)
                else -> {
                    val escaped = escapeHtml(plain)
                    "<!doctype html><html><head><meta charset=\"utf-8\"><title>Documento convertido</title></head><body><pre>$escaped</pre></body></html>"
                }
            }
            "PDF" -> return createPdf(if (isHtml) plain else original)
            "CSV" -> if (extension == "json") jsonToDelimited(original, ',') else convertDelimited(original, if (extension == "tsv") '\t' else ',', ',')
            "TSV" -> if (extension == "json") jsonToDelimited(original, '\t') else convertDelimited(original, if (extension == "csv") ',' else '\t', '\t')
            "JSON" -> when (extension) {
                "csv" -> delimitedToJson(original, ',')
                "tsv" -> delimitedToJson(original, '\t')
                "yaml", "yml" -> yamlToJson(original)
                "json" -> prettyJson(original)
                else -> throw IllegalArgumentException("Selecione um arquivo .json, .csv, .tsv ou .yaml para converter para JSON.")
            }
            "YAML" -> when (extension) {
                "json" -> jsonToYaml(JSONTokener(original).nextValue())
                "csv" -> jsonToYaml(JSONTokener(delimitedToJson(original, ',')).nextValue())
                "tsv" -> jsonToYaml(JSONTokener(delimitedToJson(original, '\t')).nextValue())
                "yaml", "yml" -> original
                else -> throw IllegalArgumentException("Selecione um arquivo .json, .csv, .tsv ou .yaml para converter para YAML.")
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

    private fun escapeHtml(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun htmlToPlainText(html: String): String =
        html.replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), "")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|h[1-6]|li|tr)>"), "\n")
            .replace(Regex("(?s)<[^>]+>"), " ")
            .replace(Regex("&nbsp;|&#160;", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("&amp;", RegexOption.IGNORE_CASE), "&")
            .replace(Regex("&lt;", RegexOption.IGNORE_CASE), "<")
            .replace(Regex("&gt;", RegexOption.IGNORE_CASE), ">")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

    private fun htmlToMarkdown(html: String): String {
        var md = html
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), "")
        md = md.replace(Regex("(?is)<h1[^>]*>(.*?)</h1>")) { "\n# ${it.groupValues[1].trim()}\n\n" }
        md = md.replace(Regex("(?is)<h2[^>]*>(.*?)</h2>")) { "\n## ${it.groupValues[1].trim()}\n\n" }
        md = md.replace(Regex("(?is)<h3[^>]*>(.*?)</h3>")) { "\n### ${it.groupValues[1].trim()}\n\n" }
        md = md.replace(Regex("(?is)<a[^>]*href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>")) { "[${it.groupValues[2].trim()}](${it.groupValues[1]})" }
        md = md.replace(Regex("(?is)<(strong|b)[^>]*>(.*?)</\\1>")) { "**${it.groupValues[2]}**" }
        md = md.replace(Regex("(?is)<(em|i)[^>]*>(.*?)</\\1>")) { "*${it.groupValues[2]}*" }
        md = md.replace(Regex("(?is)<code[^>]*>(.*?)</code>")) { "`${it.groupValues[1]}`" }
        md = md.replace(Regex("(?is)<li[^>]*>(.*?)</li>")) { "- ${it.groupValues[1].trim()}\n" }
        return htmlToPlainText(md)
    }

    private fun markdownToHtml(md: String): String {
        val body = StringBuilder()
        var inList = false
        md.lines().forEach { rawLine ->
            val line = rawLine.trimEnd()
            fun formatInline(text: String): String = escapeHtml(text)
                .replace(Regex("`([^`]+)`")) { "<code>${it.groupValues[1]}</code>" }
                .replace(Regex("\\*\\*([^*]+)\\*\\*")) { "<strong>${it.groupValues[1]}</strong>" }
                .replace(Regex("\\*([^*]+)\\*")) { "<em>${it.groupValues[1]}</em>" }
                .replace(Regex("\\[([^\\]]+)]\\((https?://[^)]+)\\)")) { "<a href=\"${it.groupValues[2]}\">${it.groupValues[1]}</a>" }
            val trimmed = line.trimStart()
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                if (!inList) { body.append("<ul>\n"); inList = true }
                body.append("<li>${formatInline(trimmed.drop(2))}</li>\n")
            } else {
                if (inList) { body.append("</ul>\n"); inList = false }
                when {
                    trimmed.startsWith("### ") -> body.append("<h3>${formatInline(trimmed.drop(4))}</h3>\n")
                    trimmed.startsWith("## ") -> body.append("<h2>${formatInline(trimmed.drop(3))}</h2>\n")
                    trimmed.startsWith("# ") -> body.append("<h1>${formatInline(trimmed.drop(2))}</h1>\n")
                    trimmed == "---" -> body.append("<hr/>\n")
                    trimmed.isEmpty() -> body.append("<br/>\n")
                    else -> body.append("<p>${formatInline(line)}</p>\n")
                }
            }
        }
        if (inList) body.append("</ul>\n")
        return "<!doctype html><html><head><meta charset=\"utf-8\"><style>body{font-family:sans-serif;max-width:760px;margin:24px auto;line-height:1.5;padding:0 16px;}code{background:#f1f5f9;padding:2px 4px;border-radius:4px;}</style></head><body>\n$body</body></html>"
    }

    private fun prettyJson(raw: String): String {
        val value = JSONTokener(raw).nextValue()
        return when (value) {
            is JSONObject -> value.toString(2)
            is JSONArray -> value.toString(2)
            else -> value.toString()
        }
    }

    private fun parseDelimitedRows(text: String, sourceDelimiter: Char): List<List<String>> {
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
        return rows
    }

    private fun formatDelimitedRows(rows: List<List<String>>, targetDelimiter: Char): String =
        rows.joinToString("\n") { values ->
            values.joinToString(targetDelimiter.toString()) { value ->
                if (value.contains(targetDelimiter) || value.contains('"') || value.contains('\n')) {
                    "\"" + value.replace("\"", "\"\"") + "\""
                } else value
            }
        }

    private fun convertDelimited(text: String, sourceDelimiter: Char, targetDelimiter: Char = ','): String =
        formatDelimitedRows(parseDelimitedRows(text, sourceDelimiter), targetDelimiter)

    private fun delimitedToJson(text: String, delimiter: Char): String {
        val rows = parseDelimitedRows(text, delimiter).filter { it.any { cell -> cell.isNotBlank() } }
        if (rows.isEmpty()) return "[]"
        if (rows.size == 1) return JSONArray(rows.first()).toString(2)
        val headers = rows.first().mapIndexed { idx, h -> h.ifBlank { "coluna_${idx + 1}" } }
        val array = JSONArray()
        rows.drop(1).forEach { row ->
            val obj = JSONObject()
            headers.forEachIndexed { idx, key -> obj.put(key, row.getOrNull(idx).orEmpty()) }
            array.put(obj)
        }
        return array.toString(2)
    }

    private fun jsonToDelimited(raw: String, delimiter: Char): String {
        val value = JSONTokener(raw).nextValue()
        val rows = mutableListOf<List<String>>()
        when (value) {
            is JSONArray -> {
                val objs = (0 until value.length()).mapNotNull { value.optJSONObject(it) }
                if (objs.isNotEmpty()) {
                    val headers = linkedSetOf<String>()
                    objs.forEach { obj -> obj.keys().forEach { headers.add(it) } }
                    val headerList = headers.toList()
                    rows.add(headerList)
                    objs.forEach { obj -> rows.add(headerList.map { obj.opt(it)?.toString().orEmpty() }) }
                } else {
                    for (i in 0 until value.length()) rows.add(listOf(value.opt(i)?.toString().orEmpty()))
                }
            }
            is JSONObject -> {
                rows.add(listOf("chave", "valor"))
                value.keys().forEach { k -> rows.add(listOf(k, value.opt(k)?.toString().orEmpty())) }
            }
            else -> throw IllegalArgumentException("O JSON precisa conter um objeto ou array.")
        }
        return formatDelimitedRows(rows, delimiter)
    }

    private fun jsonToYaml(value: Any?, indent: Int = 0): String {
        val pad = "  ".repeat(indent)
        return when (value) {
            is JSONObject -> buildString {
                value.keys().forEach { key ->
                    val v = value.opt(key)
                    if (v is JSONObject || v is JSONArray) {
                        append("$pad$key:\n${jsonToYaml(v, indent + 1)}")
                    } else {
                        append("$pad$key: ${formatYamlScalar(v)}\n")
                    }
                }
            }
            is JSONArray -> buildString {
                for (i in 0 until value.length()) {
                    val v = value.opt(i)
                    if (v is JSONObject || v is JSONArray) {
                        append("$pad-\n${jsonToYaml(v, indent + 1)}")
                    } else {
                        append("$pad- ${formatYamlScalar(v)}\n")
                    }
                }
            }
            else -> "$pad${formatYamlScalar(value)}\n"
        }
    }

    private fun formatYamlScalar(value: Any?): String {
        if (value == null || value == JSONObject.NULL) return "null"
        if (value is Number || value is Boolean) return value.toString()
        val s = value.toString()
        return if (s.isEmpty() || s.contains(':') || s.contains('#') || s.contains('\n') || s.startsWith(" ") || s.endsWith(" ")) {
            "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
        } else s
    }

    private fun yamlToJson(yaml: String): String {
        val lines = yaml.lines().map { it.trimEnd() }.filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
        if (lines.isEmpty()) return "{}"
        val isList = lines.first().trimStart().startsWith("- ")
        return if (isList) {
            val arr = JSONArray()
            lines.forEach { line ->
                val t = line.trimStart()
                if (t.startsWith("- ")) arr.put(parseYamlScalar(t.drop(2).trim()))
            }
            arr.toString(2)
        } else {
            val obj = JSONObject()
            lines.forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim()
                    val valPart = line.substring(idx + 1).trim()
                    obj.put(key, parseYamlScalar(valPart))
                }
            }
            obj.toString(2)
        }
    }

    private fun parseYamlScalar(raw: String): Any {
        val unquoted = if ((raw.startsWith("\"") && raw.endsWith("\"")) || (raw.startsWith("'") && raw.endsWith("'"))) {
            raw.substring(1, raw.length - 1)
        } else raw
        return when {
            unquoted == "null" || unquoted == "~" -> JSONObject.NULL
            unquoted == "true" -> true
            unquoted == "false" -> false
            unquoted.toLongOrNull() != null -> unquoted.toLong()
            unquoted.toDoubleOrNull() != null -> unquoted.toDouble()
            else -> unquoted
        }
    }

    private fun createPdf(text: String): ByteArray {
        val pdf = PdfDocument()
        val paint = Paint().apply { textSize = 11f; color = Color.BLACK; isAntiAlias = true }
        val footerPaint = Paint().apply { textSize = 9f; color = Color.DKGRAY; isAntiAlias = true }
        val width = 595
        val height = 842
        val maxLineWidth = 510f
        val lines = mutableListOf<String>()
        text.split("\n").forEach { paragraph ->
            if (paragraph.isEmpty()) { lines.add(""); return@forEach }
            var current = ""
            paragraph.split(Regex("\\s+")).forEach { word ->
                if (paint.measureText(word) > maxLineWidth) {
                    if (current.isNotEmpty()) { lines.add(current); current = "" }
                    var chunk = ""
                    word.forEach { ch ->
                        val next = chunk + ch
                        if (paint.measureText(next) > maxLineWidth && chunk.isNotEmpty()) {
                            lines.add(chunk); chunk = ch.toString()
                        } else chunk = next
                    }
                    current = chunk
                } else {
                    val candidate = if (current.isEmpty()) word else "$current $word"
                    if (paint.measureText(candidate) > maxLineWidth && current.isNotEmpty()) {
                        lines.add(current); current = word
                    } else current = candidate
                }
            }
            lines.add(current)
        }
        var index = 0
        var pageNumber = 1
        do {
            val info = PdfDocument.PageInfo.Builder(width, height, pageNumber).create()
            val page = pdf.startPage(info)
            var y = 48f
            while (index < lines.size && y < height - 54f) {
                page.canvas.drawText(lines[index], 42f, y, paint)
                y += 16f
                index++
            }
            page.canvas.drawText("Página $pageNumber", width - 92f, height - 22f, footerPaint)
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
            "JPG" -> "image/jpeg"; "PNG" -> "image/png"; "WEBP" -> "image/webp"; "BMP" -> "image/bmp"
            "HTML" -> "text/html"; "MD" -> "text/markdown"; "PDF" -> "application/pdf"
            "CSV" -> "text/csv"; "TSV" -> "text/tab-separated-values"
            "JSON" -> "application/json"; "XML" -> "application/xml"; "YAML" -> "text/yaml"
            "ZIP" -> "application/zip"
            else -> "text/plain"
        }
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = mime
            putExtra(Intent.EXTRA_TITLE, pendingOutputName)
        }, requestSave)
    }

    @Deprecated("Compatibility with the current app structure.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestSave && (resultCode != Activity.RESULT_OK || data?.data == null)) {
            pendingOutput = null
            convertButton.isEnabled = true
            statusLabel.text = "Salvamento cancelado."
            return
        }
        if (resultCode != Activity.RESULT_OK || data?.data == null) return
        when (requestCode) {
            requestPick -> {
                sourceUri = data.data; sourceBytes = null
                sourcePlatformUrl = null; sourcePlatformName = null; platformOpenButton.visibility = View.GONE
                sourceName = runCatching {
                    contentResolver.query(sourceUri!!, null, null, null, null)?.use { cursor ->
                        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else "arquivo"
                    } ?: "arquivo"
                }.getOrDefault("arquivo")
                sourceLabel.text = "Selecionado: $sourceName"
                refreshSupport()
            }
            requestSave -> {
                val bytes = pendingOutput ?: return
                try {
                    contentResolver.openOutputStream(data.data!!)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("Não foi possível gravar o arquivo.")
                    statusLabel.text = "Salvo com sucesso: $pendingOutputName"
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
