package com.meueditor.app

import java.io.BufferedInputStream
import java.io.InputStream
import java.text.Normalizer
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Catálogo offline baseado nos arquivos oficiais Unicode Character Database 18.0.0.
 * A lista é carregada sob demanda; a interface consulta somente páginas pequenas.
 */
internal object UnicodeCharacterCatalog {
    const val VERSION = "18.0.0"
    const val PAGE_SIZE = 100

    data class Entry(
        val codePoint: Int,
        val name: String,
        val generalCategory: String,
        val block: String,
        val script: String
    ) {
        val value: String get() = String(Character.toChars(codePoint))
        val hex: String get() = codePoint.toString(16).uppercase(Locale.ROOT).padStart(4, '0')
        val displayGlyph: String
            get() = when {
                generalCategory == "Cc" || generalCategory == "Cf" ||
                    generalCategory == "Zl" || generalCategory == "Zp" ||
                    generalCategory == "Co" -> "⟨$hex⟩"
                generalCategory.startsWith("M") -> "◌$value"
                generalCategory == "Zs" -> "␠"
                else -> value
            }
    }

    /** Categoria navegável (bloco Unicode ou escrita) com sua contagem de caracteres. */
    data class Category(
        val name: String,
        val count: Int
    )

    data class Page(
        val entries: List<Entry>,
        val total: Int,
        val pageIndex: Int,
        val pageCount: Int
    )

    /**
     * Lê o arquivo em lotes pequenos. Cada lote pode ser exibido antes de o
     * restante do catálogo terminar de descompactar e ser analisado.
     */
    fun loadBatches(
        input: InputStream,
        batchSize: Int = 2048,
        retainNames: Boolean = true,
        onBatch: (List<Entry>, Boolean) -> Unit
    ): Int {
        val safeBatchSize = batchSize.coerceAtLeast(128)
        var batch = ArrayList<Entry>(safeBatchSize)
        var total = 0
        // Bloco/escrita/categoria se repetem centenas de milhares de vezes:
        // compartilhar as mesmas instâncias evita estourar a memória do IME.
        val interned = HashMap<String, String>()
        fun intern(value: String): String = interned.getOrPut(value) { value }
        // O AAPT descompacta assets .gz ao montar o APK (e tira o .gz do nome),
        // então no aparelho o catálogo chega como TSV puro; fora do APK pode vir
        // gzip. Detecta pelos magic bytes e aceita os dois formatos.
        val buffered = BufferedInputStream(input)
        buffered.mark(2)
        val first = buffered.read()
        val second = buffered.read()
        buffered.reset()
        val stream: InputStream =
            if (first == 0x1f && second == 0x8b) GZIPInputStream(buffered) else buffered
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { line ->
                val parsed = parseLine(line) ?: return@forEach
                // Sem retainNames, o nome (a maior string de cada registro) não fica
                // residente; a grade usa o glifo e o código U+XXXX.
                val entry = parsed.copy(
                    name = if (retainNames) parsed.name else "",
                    generalCategory = intern(parsed.generalCategory),
                    block = intern(parsed.block),
                    script = intern(parsed.script)
                )
                batch.add(entry)
                total++
                if (batch.size >= safeBatchSize) {
                    onBatch(batch, false)
                    batch = ArrayList(safeBatchSize)
                }
            }
        }
        if (batch.isNotEmpty()) onBatch(batch, true)
        else onBatch(emptyList(), true)
        return total
    }

    fun parseLine(line: String): Entry? {
        if (line.isBlank() || line.startsWith("#")) return null
        val fields = line.split('\t')
        if (fields.size < 5) return null
        val cp = fields[0].toIntOrNull(16) ?: return null
        if (!Character.isValidCodePoint(cp) || cp in 0xD800..0xDFFF) return null
        return Entry(cp, fields[1], fields[2], fields[3], fields[4])
    }

    fun groupNames(entries: List<Entry>, byScript: Boolean): List<String> =
        entries.asSequence()
            .map { if (byScript) it.script else it.block }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
            .toList()

    /** Agrupa por bloco ou escrita já com contagens, em ordem alfabética estável. */
    fun groupCounts(entries: List<Entry>, byScript: Boolean): List<Category> =
        entries.asSequence()
            .groupingBy { if (byScript) it.script else it.block }
            .eachCount()
            .entries
            .map { Category(it.key, it.value) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

    /** Inicial normalizada para o índice A–Z: sem acento, maiúscula; "#" para o restante. */
    fun categoryInitial(name: String): String {
        val first = name.trim().firstOrNull() ?: return "#"
        val normalized = Normalizer.normalize(first.toString(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .uppercase(Locale.ROOT)
        return normalized.firstOrNull()?.takeIf { it in 'A'..'Z' }?.toString() ?: "#"
    }

    /** Normaliza texto para busca: minúsculas e sem acentos. */
    fun normalizeForSearch(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)
            .trim()

    /** Iniciais presentes nas categorias, na ordem em que aparecem na lista ordenada. */
    fun categoryInitials(categories: List<Category>): List<String> =
        categories.map { categoryInitial(it.name) }.distinct()

    /** Filtra pelo índice A–Z; inicial vazia mantém todas as categorias. */
    fun filterByInitial(categories: List<Category>, initial: String): List<Category> =
        if (initial.isBlank()) categories
        else categories.filter { categoryInitial(it.name) == initial }

    /** Categoria vizinha na mesma lista (anterior/próxima), sem dar a volta nas pontas. */
    fun adjacentCategory(categories: List<Category>, currentName: String, delta: Int): Category? {
        if (categories.isEmpty() || delta == 0) return null
        val index = categories.indexOfFirst { it.name == currentName }
        if (index < 0) return null
        return categories.getOrNull(index + delta)
    }

    fun page(
        entries: List<Entry>,
        group: String,
        byScript: Boolean,
        query: String,
        pageIndex: Int,
        pageSize: Int = PAGE_SIZE
    ): Page {
        val normalized = query.trim().uppercase(Locale.ROOT)
        val codeQuery = normalized.removePrefix("U+").removePrefix("0X")
        // Uma busca por nome/código é global; o filtro de bloco/escrita só limita a navegação sem consulta.
        val useGroup = normalized.isEmpty() && group.isNotBlank() && group != "Todos"
        val matching = entries.asSequence().filter { entry ->
            (!useGroup || (if (byScript) entry.script else entry.block) == group) &&
                (normalized.isEmpty() ||
                    entry.name.contains(normalized) ||
                    entry.hex.contains(codeQuery) ||
                    entry.codePoint.toString() == normalized)
        }
        val total = matching.count()
        val safeSize = pageSize.coerceAtLeast(1)
        val pageCount = ((total + safeSize - 1) / safeSize).coerceAtLeast(1)
        val safePage = pageIndex.coerceIn(0, pageCount - 1)
        val items = matching.drop(safePage * safeSize).take(safeSize).toList()
        return Page(items, total, safePage, pageCount)
    }
}

/**
 * Categorias da página oficial de code charts do Unicode 18.0
 * (https://www.unicode.org/Public/UCD/latest/charts/), na mesma ordem e
 * agrupamento da página. Cada categoria corresponde a um bloco do UCD;
 * o nome exibido é o nome do chart na página.
 */
object UnicodeChartCatalog {
    data class Category(val section: String, val chartName: String, val block: String)

    val categories: List<Category> = listOf(
        Category("European Scripts", "Armenian", "Armenian"),
        Category("European Scripts", "Caucasian Albanian", "Caucasian Albanian"),
        Category("European Scripts", "Cypriot Syllabary", "Cypriot Syllabary"),
        Category("European Scripts", "Cypro-Minoan", "Cypro-Minoan"),
        Category("European Scripts", "Cyrillic", "Cyrillic"),
        Category("European Scripts", "Cyrillic Supplement", "Cyrillic Supplement"),
        Category("European Scripts", "Cyrillic Extended-A", "Cyrillic Extended-A"),
        Category("European Scripts", "Cyrillic Extended-B", "Cyrillic Extended-B"),
        Category("European Scripts", "Cyrillic Extended-C", "Cyrillic Extended-C"),
        Category("European Scripts", "Cyrillic Extended-D", "Cyrillic Extended-D"),
        Category("European Scripts", "Elbasan", "Elbasan"),
        Category("European Scripts", "Georgian", "Georgian"),
        Category("European Scripts", "Georgian Extended", "Georgian Extended"),
        Category("European Scripts", "Georgian Supplement", "Georgian Supplement"),
        Category("European Scripts", "Glagolitic", "Glagolitic"),
        Category("European Scripts", "Glagolitic Supplement", "Glagolitic Supplement"),
        Category("European Scripts", "Gothic", "Gothic"),
        Category("European Scripts", "Greek", "Greek and Coptic"),
        Category("European Scripts", "Greek Extended", "Greek Extended"),
        Category("European Scripts", "Ancient Greek Numbers", "Ancient Greek Numbers"),
        Category("European Scripts", "Basic Latin (ASCII)", "Basic Latin"),
        Category("European Scripts", "Latin-1 Supplement", "Latin-1 Supplement"),
        Category("European Scripts", "Latin Extended-A", "Latin Extended-A"),
        Category("European Scripts", "Latin Extended-B", "Latin Extended-B"),
        Category("European Scripts", "Latin Extended-C", "Latin Extended-C"),
        Category("European Scripts", "Latin Extended-D", "Latin Extended-D"),
        Category("European Scripts", "Latin Extended-E", "Latin Extended-E"),
        Category("European Scripts", "Latin Extended-F", "Latin Extended-F"),
        Category("European Scripts", "Latin Extended-G", "Latin Extended-G"),
        Category("European Scripts", "Latin Extended Additional", "Latin Extended Additional"),
        Category("European Scripts", "IPA Extensions", "IPA Extensions"),
        Category("European Scripts", "Phonetic Extensions", "Phonetic Extensions"),
        Category("European Scripts", "Phonetic Extensions Supplement", "Phonetic Extensions Supplement"),
        Category("European Scripts", "Linear A", "Linear A"),
        Category("European Scripts", "Linear B Syllabary", "Linear B Syllabary"),
        Category("European Scripts", "Linear B Ideograms", "Linear B Ideograms"),
        Category("European Scripts", "Aegean Numbers", "Aegean Numbers"),
        Category("European Scripts", "Ogham", "Ogham"),
        Category("European Scripts", "Old Hungarian", "Old Hungarian"),
        Category("European Scripts", "Old Italic", "Old Italic"),
        Category("European Scripts", "Old Permic", "Old Permic"),
        Category("European Scripts", "Phaistos Disc", "Phaistos Disc"),
        Category("European Scripts", "Runic", "Runic"),
        Category("European Scripts", "Shavian", "Shavian"),
        Category("European Scripts", "Todhri", "Todhri"),
        Category("European Scripts", "Vithkuqi", "Vithkuqi"),
        Category("Modifier Letters", "Modifier Tone Letters", "Modifier Tone Letters"),
        Category("Modifier Letters", "Spacing Modifier Letters", "Spacing Modifier Letters"),
        Category("Modifier Letters", "Superscripts and Subscripts", "Superscripts and Subscripts"),
        Category("Combining Marks", "Combining Diacritical Marks", "Combining Diacritical Marks"),
        Category("Combining Marks", "Combining Diacritical Marks Extended", "Combining Diacritical Marks Extended"),
        Category("Combining Marks", "Combining Diacritical Marks Supplement", "Combining Diacritical Marks Supplement"),
        Category("Combining Marks", "Combining Diacritical Marks for Symbols", "Combining Diacritical Marks for Symbols"),
        Category("Combining Marks", "Combining Half Marks", "Combining Half Marks"),
        Category("Miscellaneous", "Alphabetic Presentation Forms", "Alphabetic Presentation Forms"),
        Category("Miscellaneous", "Halfwidth and Fullwidth Forms", "Halfwidth and Fullwidth Forms"),
        Category("African Scripts", "Adlam", "Adlam"),
        Category("African Scripts", "Bamum", "Bamum"),
        Category("African Scripts", "Bamum Supplement", "Bamum Supplement"),
        Category("African Scripts", "Bassa Vah", "Bassa Vah"),
        Category("African Scripts", "Beria Erfe", "Beria Erfe"),
        Category("African Scripts", "Coptic", "Coptic"),
        Category("African Scripts", "Coptic Epact Numbers", "Coptic Epact Numbers"),
        Category("African Scripts", "Egyptian Hieroglyphs", "Egyptian Hieroglyphs"),
        Category("African Scripts", "Egyptian Hieroglyph Format Controls", "Egyptian Hieroglyph Format Controls"),
        Category("African Scripts", "Egyptian Hieroglyphs Extended-A", "Egyptian Hieroglyphs Extended-A"),
        Category("African Scripts", "Ethiopic", "Ethiopic"),
        Category("African Scripts", "Ethiopic Supplement", "Ethiopic Supplement"),
        Category("African Scripts", "Ethiopic Extended", "Ethiopic Extended"),
        Category("African Scripts", "Ethiopic Extended-A", "Ethiopic Extended-A"),
        Category("African Scripts", "Ethiopic Extended-B", "Ethiopic Extended-B"),
        Category("African Scripts", "Garay", "Garay"),
        Category("African Scripts", "Medefaidrin", "Medefaidrin"),
        Category("African Scripts", "Mende Kikakui", "Mende Kikakui"),
        Category("African Scripts", "Meroitic Cursive", "Meroitic Cursive"),
        Category("African Scripts", "Meroitic Hieroglyphs", "Meroitic Hieroglyphs"),
        Category("African Scripts", "N'Ko", "NKo"),
        Category("African Scripts", "Osmanya", "Osmanya"),
        Category("African Scripts", "Tifinagh", "Tifinagh"),
        Category("African Scripts", "Vai", "Vai"),
        Category("West Asian Scripts", "Anatolian Hieroglyphs", "Anatolian Hieroglyphs"),
        Category("West Asian Scripts", "Arabic", "Arabic"),
        Category("West Asian Scripts", "Arabic Supplement", "Arabic Supplement"),
        Category("West Asian Scripts", "Arabic Extended-A", "Arabic Extended-A"),
        Category("West Asian Scripts", "Arabic Extended-B", "Arabic Extended-B"),
        Category("West Asian Scripts", "Arabic Extended-C", "Arabic Extended-C"),
        Category("West Asian Scripts", "Arabic Presentation Forms-A", "Arabic Presentation Forms-A"),
        Category("West Asian Scripts", "Arabic Presentation Forms-B", "Arabic Presentation Forms-B"),
        Category("West Asian Scripts", "Aramaic, Imperial", "Imperial Aramaic"),
        Category("West Asian Scripts", "Avestan", "Avestan"),
        Category("West Asian Scripts", "Carian", "Carian"),
        Category("West Asian Scripts", "Chorasmian", "Chorasmian"),
        Category("West Asian Scripts", "Cuneiform", "Cuneiform"),
        Category("West Asian Scripts", "Cuneiform Numbers and Punctuation", "Cuneiform Numbers and Punctuation"),
        Category("West Asian Scripts", "Archaic Cuneiform Numbers", "Archaic Cuneiform Numerals"),
        Category("West Asian Scripts", "Early Dynastic Cuneiform", "Early Dynastic Cuneiform"),
        Category("West Asian Scripts", "Old Persian", "Old Persian"),
        Category("West Asian Scripts", "Ugaritic", "Ugaritic"),
        Category("West Asian Scripts", "Elymaic", "Elymaic"),
        Category("West Asian Scripts", "Hatran", "Hatran"),
        Category("West Asian Scripts", "Hebrew", "Hebrew"),
        Category("West Asian Scripts", "Lycian", "Lycian"),
        Category("West Asian Scripts", "Lydian", "Lydian"),
        Category("West Asian Scripts", "Mandaic", "Mandaic"),
        Category("West Asian Scripts", "Nabataean", "Nabataean"),
        Category("West Asian Scripts", "Old North Arabian", "Old North Arabian"),
        Category("West Asian Scripts", "Old South Arabian", "Old South Arabian"),
        Category("West Asian Scripts", "Pahlavi, Inscriptional", "Inscriptional Pahlavi"),
        Category("West Asian Scripts", "Pahlavi, Psalter", "Psalter Pahlavi"),
        Category("West Asian Scripts", "Palmyrene", "Palmyrene"),
        Category("West Asian Scripts", "Parthian, Inscriptional", "Inscriptional Parthian"),
        Category("West Asian Scripts", "Phoenician", "Phoenician"),
        Category("West Asian Scripts", "Samaritan", "Samaritan"),
        Category("West Asian Scripts", "Sidetic", "Sidetic"),
        Category("West Asian Scripts", "Syriac", "Syriac"),
        Category("West Asian Scripts", "Syriac Supplement", "Syriac Supplement"),
        Category("West Asian Scripts", "Yezidi", "Yezidi"),
        Category("Central Asian Scripts", "Manichaean", "Manichaean"),
        Category("Central Asian Scripts", "Marchen", "Marchen"),
        Category("Central Asian Scripts", "Mongolian", "Mongolian"),
        Category("Central Asian Scripts", "Mongolian Supplement", "Mongolian Supplement"),
        Category("Central Asian Scripts", "Old Sogdian", "Old Sogdian"),
        Category("Central Asian Scripts", "Old Turkic", "Old Turkic"),
        Category("Central Asian Scripts", "Old Uyghur", "Old Uyghur"),
        Category("Central Asian Scripts", "Phags-Pa", "Phags-pa"),
        Category("Central Asian Scripts", "Sogdian", "Sogdian"),
        Category("Central Asian Scripts", "Soyombo", "Soyombo"),
        Category("Central Asian Scripts", "Tibetan", "Tibetan"),
        Category("Central Asian Scripts", "Zanabazar Square", "Zanabazar Square"),
        Category("South Asian Scripts", "Ahom", "Ahom"),
        Category("South Asian Scripts", "Bengali and Assamese", "Bengali"),
        Category("South Asian Scripts", "Bengali Supplement", "Bengali Supplement"),
        Category("South Asian Scripts", "Bhaiksuki", "Bhaiksuki"),
        Category("South Asian Scripts", "Brahmi", "Brahmi"),
        Category("South Asian Scripts", "Chakma", "Chakma"),
        Category("South Asian Scripts", "Devanagari", "Devanagari"),
        Category("South Asian Scripts", "Devanagari Extended", "Devanagari Extended"),
        Category("South Asian Scripts", "Devanagari Extended-A", "Devanagari Extended-A"),
        Category("South Asian Scripts", "Dives Akuru", "Dives Akuru"),
        Category("South Asian Scripts", "Dogra", "Dogra"),
        Category("South Asian Scripts", "Grantha", "Grantha"),
        Category("South Asian Scripts", "Gujarati", "Gujarati"),
        Category("South Asian Scripts", "Gunjala Gondi", "Gunjala Gondi"),
        Category("South Asian Scripts", "Gurmukhi", "Gurmukhi"),
        Category("South Asian Scripts", "Gurung Khema", "Gurung Khema"),
        Category("South Asian Scripts", "Kaithi", "Kaithi"),
        Category("South Asian Scripts", "Kannada", "Kannada"),
        Category("South Asian Scripts", "Kharoshthi", "Kharoshthi"),
        Category("South Asian Scripts", "Khojki", "Khojki"),
        Category("South Asian Scripts", "Kirat Rai", "Kirat Rai"),
        Category("South Asian Scripts", "Khudawadi", "Khudawadi"),
        Category("South Asian Scripts", "Lepcha", "Lepcha"),
        Category("South Asian Scripts", "Limbu", "Limbu"),
        Category("South Asian Scripts", "Mahajani", "Mahajani"),
        Category("South Asian Scripts", "Malayalam", "Malayalam"),
        Category("South Asian Scripts", "Masaram Gondi", "Masaram Gondi"),
        Category("South Asian Scripts", "Meetei Mayek", "Meetei Mayek"),
        Category("South Asian Scripts", "Meetei Mayek Extensions", "Meetei Mayek Extensions"),
        Category("South Asian Scripts", "Modi", "Modi"),
        Category("South Asian Scripts", "Mro", "Mro"),
        Category("South Asian Scripts", "Multani", "Multani"),
        Category("South Asian Scripts", "Nag Mundari", "Nag Mundari"),
        Category("South Asian Scripts", "Nandinagari", "Nandinagari"),
        Category("South Asian Scripts", "Newa", "Newa"),
        Category("South Asian Scripts", "Ol Chiki", "Ol Chiki"),
        Category("South Asian Scripts", "Ol Onal", "Ol Onal"),
        Category("South Asian Scripts", "Oriya (Odia)", "Oriya"),
        Category("South Asian Scripts", "Saurashtra", "Saurashtra"),
        Category("South Asian Scripts", "Sharada", "Sharada"),
        Category("South Asian Scripts", "Sharada Supplement", "Sharada Supplement"),
        Category("South Asian Scripts", "Siddham", "Siddham"),
        Category("South Asian Scripts", "Sinhala", "Sinhala"),
        Category("South Asian Scripts", "Sinhala Archaic Numbers", "Sinhala Archaic Numbers"),
        Category("South Asian Scripts", "Sora Sompeng", "Sora Sompeng"),
        Category("South Asian Scripts", "Sunuwar", "Sunuwar"),
        Category("South Asian Scripts", "Syloti Nagri", "Syloti Nagri"),
        Category("South Asian Scripts", "Takri", "Takri"),
        Category("South Asian Scripts", "Tamil", "Tamil"),
        Category("South Asian Scripts", "Tamil Supplement", "Tamil Supplement"),
        Category("South Asian Scripts", "Telugu", "Telugu"),
        Category("South Asian Scripts", "Thaana", "Thaana"),
        Category("South Asian Scripts", "Tirhuta", "Tirhuta"),
        Category("South Asian Scripts", "Tolong Siki", "Tolong Siki"),
        Category("South Asian Scripts", "Toto", "Toto"),
        Category("South Asian Scripts", "Tulu-Tigalari", "Tulu-Tigalari"),
        Category("South Asian Scripts", "Vedic Extensions", "Vedic Extensions"),
        Category("South Asian Scripts", "Wancho", "Wancho"),
        Category("South Asian Scripts", "Warang Citi", "Warang Citi"),
        Category("Southeast Asian Scripts", "Cham", "Cham"),
        Category("Southeast Asian Scripts", "Hanifi Rohingya", "Hanifi Rohingya"),
        Category("Southeast Asian Scripts", "Kayah Li", "Kayah Li"),
        Category("Southeast Asian Scripts", "Khmer", "Khmer"),
        Category("Southeast Asian Scripts", "Khmer Symbols", "Khmer Symbols"),
        Category("Southeast Asian Scripts", "Lao", "Lao"),
        Category("Southeast Asian Scripts", "Myanmar", "Myanmar"),
        Category("Southeast Asian Scripts", "Myanmar Extended-A", "Myanmar Extended-A"),
        Category("Southeast Asian Scripts", "Myanmar Extended-B", "Myanmar Extended-B"),
        Category("Southeast Asian Scripts", "Myanmar Extended-C", "Myanmar Extended-C"),
        Category("Southeast Asian Scripts", "New Tai Lue", "New Tai Lue"),
        Category("Southeast Asian Scripts", "Nyiakeng Puachue Hmong", "Nyiakeng Puachue Hmong"),
        Category("Southeast Asian Scripts", "Pahawh Hmong", "Pahawh Hmong"),
        Category("Southeast Asian Scripts", "Pau Cin Hau", "Pau Cin Hau"),
        Category("Southeast Asian Scripts", "Tai Le", "Tai Le"),
        Category("Southeast Asian Scripts", "Tai Tham", "Tai Tham"),
        Category("Southeast Asian Scripts", "Tai Viet", "Tai Viet"),
        Category("Southeast Asian Scripts", "Tai Yo", "Tai Yo"),
        Category("Southeast Asian Scripts", "Tangsa", "Tangsa"),
        Category("Southeast Asian Scripts", "Thai", "Thai"),
        Category("Indonesian & Philippine Scripts", "Balinese", "Balinese"),
        Category("Indonesian & Philippine Scripts", "Batak", "Batak"),
        Category("Indonesian & Philippine Scripts", "Buginese", "Buginese"),
        Category("Indonesian & Philippine Scripts", "Buhid", "Buhid"),
        Category("Indonesian & Philippine Scripts", "Hanunoo", "Hanunoo"),
        Category("Indonesian & Philippine Scripts", "Javanese", "Javanese"),
        Category("Indonesian & Philippine Scripts", "Kawi", "Kawi"),
        Category("Indonesian & Philippine Scripts", "Makasar", "Makasar"),
        Category("Indonesian & Philippine Scripts", "Rejang", "Rejang"),
        Category("Indonesian & Philippine Scripts", "Sundanese", "Sundanese"),
        Category("Indonesian & Philippine Scripts", "Sundanese Supplement", "Sundanese Supplement"),
        Category("Indonesian & Philippine Scripts", "Tagalog", "Tagalog"),
        Category("Indonesian & Philippine Scripts", "Tagbanwa", "Tagbanwa"),
        Category("East Asian Scripts", "Bopomofo", "Bopomofo"),
        Category("East Asian Scripts", "Bopomofo Extended", "Bopomofo Extended"),
        Category("East Asian Scripts", "CJK Unified Ideographs (Han)  (43MB)", "CJK Unified Ideographs"),
        Category("East Asian Scripts", "CJK Extension A  (11MB)", "CJK Unified Ideographs Extension A"),
        Category("East Asian Scripts", "CJK Extension B  (46MB)", "CJK Unified Ideographs Extension B"),
        Category("East Asian Scripts", "CJK Extension C", "CJK Unified Ideographs Extension C"),
        Category("East Asian Scripts", "CJK Extension D", "CJK Unified Ideographs Extension D"),
        Category("East Asian Scripts", "CJK Extension E", "CJK Unified Ideographs Extension E"),
        Category("East Asian Scripts", "CJK Extension F", "CJK Unified Ideographs Extension F"),
        Category("East Asian Scripts", "CJK Extension G", "CJK Unified Ideographs Extension G"),
        Category("East Asian Scripts", "CJK Extension H", "CJK Unified Ideographs Extension H"),
        Category("East Asian Scripts", "CJK Extension I", "CJK Unified Ideographs Extension I"),
        Category("East Asian Scripts", "CJK Extension J", "CJK Unified Ideographs Extension J"),
        Category("East Asian Scripts", "CJK Compatibility Ideographs", "CJK Compatibility Ideographs"),
        Category("East Asian Scripts", "CJK Compatibility Ideographs Supplement", "CJK Compatibility Ideographs Supplement"),
        Category("East Asian Scripts", "CJK Radicals / Kangxi Radicals", "Kangxi Radicals"),
        Category("East Asian Scripts", "CJK Radicals Supplement", "CJK Radicals Supplement"),
        Category("East Asian Scripts", "CJK Strokes", "CJK Strokes"),
        Category("East Asian Scripts", "Ideographic Description Characters", "Ideographic Description Characters"),
        Category("East Asian Scripts", "Hangul Jamo", "Hangul Jamo"),
        Category("East Asian Scripts", "Hangul Jamo Extended-A", "Hangul Jamo Extended-A"),
        Category("East Asian Scripts", "Hangul Jamo Extended-B", "Hangul Jamo Extended-B"),
        Category("East Asian Scripts", "Hangul Compatibility Jamo", "Hangul Compatibility Jamo"),
        Category("East Asian Scripts", "Hangul Syllables", "Hangul Syllables"),
        Category("East Asian Scripts", "Hiragana", "Hiragana"),
        Category("East Asian Scripts", "Jurchen", "Jurchen"),
        Category("East Asian Scripts", "Jurchen Radicals", "Jurchen Radicals"),
        Category("East Asian Scripts", "Kana Extended-A", "Kana Extended-A"),
        Category("East Asian Scripts", "Kana Extended-B", "Kana Extended-B"),
        Category("East Asian Scripts", "Kana Supplement", "Kana Supplement"),
        Category("East Asian Scripts", "Small Kana Extension", "Small Kana Extension"),
        Category("East Asian Scripts", "Kanbun", "Kanbun"),
        Category("East Asian Scripts", "Katakana", "Katakana"),
        Category("East Asian Scripts", "Katakana Phonetic Extensions", "Katakana Phonetic Extensions"),
        Category("East Asian Scripts", "Khitan Small Script", "Khitan Small Script"),
        Category("East Asian Scripts", "Lisu", "Lisu"),
        Category("East Asian Scripts", "Lisu Supplement", "Lisu Supplement"),
        Category("East Asian Scripts", "Miao", "Miao"),
        Category("East Asian Scripts", "Nushu", "Nushu"),
        Category("East Asian Scripts", "Small Seal", "Seal"),
        Category("East Asian Scripts", "Tangut", "Tangut"),
        Category("East Asian Scripts", "Tangut Components", "Tangut Components"),
        Category("East Asian Scripts", "Tangut Supplement", "Tangut Supplement"),
        Category("East Asian Scripts", "Tangut Components Supplement", "Tangut Components Supplement"),
        Category("East Asian Scripts", "Yi Syllables", "Yi Syllables"),
        Category("East Asian Scripts", "Yi Radicals", "Yi Radicals"),
        Category("American Scripts", "Cherokee", "Cherokee"),
        Category("American Scripts", "Cherokee Supplement", "Cherokee Supplement"),
        Category("American Scripts", "Deseret", "Deseret"),
        Category("American Scripts", "Osage", "Osage"),
        Category("American Scripts", "Unified Canadian Aboriginal Syllabics", "Unified Canadian Aboriginal Syllabics"),
        Category("American Scripts", "UCAS Extended", "Unified Canadian Aboriginal Syllabics Extended"),
        Category("American Scripts", "UCAS Extended-A", "Unified Canadian Aboriginal Syllabics Extended-A"),
        Category("Notational Systems", "Braille Patterns", "Braille Patterns"),
        Category("Notational Systems", "Musical Symbols", "Musical Symbols"),
        Category("Notational Systems", "Musical Symbols Supplement", "Musical Symbols Supplement"),
        Category("Notational Systems", "Ancient Greek Musical Notation", "Ancient Greek Musical Notation"),
        Category("Notational Systems", "Byzantine Musical Symbols", "Byzantine Musical Symbols"),
        Category("Notational Systems", "Znamenny Musical Notation", "Znamenny Musical Notation"),
        Category("Notational Systems", "Duployan", "Duployan"),
        Category("Notational Systems", "Shorthand Format Controls", "Shorthand Format Controls"),
        Category("Notational Systems", "Sutton SignWriting", "Sutton SignWriting"),
        Category("Punctuation", "General Punctuation", "General Punctuation"),
        Category("Punctuation", "Supplemental Punctuation", "Supplemental Punctuation"),
        Category("Punctuation", "CJK Symbols and Punctuation", "CJK Symbols and Punctuation"),
        Category("Punctuation", "Ideographic Symbols and Punctuation", "Ideographic Symbols and Punctuation"),
        Category("Punctuation", "CJK Compatibility Forms", "CJK Compatibility Forms"),
        Category("Punctuation", "Small Form Variants", "Small Form Variants"),
        Category("Punctuation", "Vertical Forms", "Vertical Forms"),
        Category("Alphanumeric Symbols", "Mathematical Alphanumeric Symbols", "Mathematical Alphanumeric Symbols"),
        Category("Alphanumeric Symbols", "Enclosed Alphanumerics", "Enclosed Alphanumerics"),
        Category("Alphanumeric Symbols", "Enclosed Alphanumeric Supplement", "Enclosed Alphanumeric Supplement"),
        Category("Alphanumeric Symbols", "Enclosed CJK Letters and Months", "Enclosed CJK Letters and Months"),
        Category("Alphanumeric Symbols", "Enclosed Ideographic Supplement", "Enclosed Ideographic Supplement"),
        Category("Alphanumeric Symbols", "CJK Compatibility", "CJK Compatibility"),
        Category("Technical Symbols", "Control Pictures", "Control Pictures"),
        Category("Technical Symbols", "Miscellaneous Technical", "Miscellaneous Technical"),
        Category("Technical Symbols", "Optical Character Recognition (OCR)", "Optical Character Recognition"),
        Category("Numbers & Digits", "Common Indic Number Forms", "Common Indic Number Forms"),
        Category("Numbers & Digits", "Counting Rod Numerals", "Counting Rod Numerals"),
        Category("Numbers & Digits", "Indic Siyaq Numbers", "Indic Siyaq Numbers"),
        Category("Numbers & Digits", "Kaktovik Numerals", "Kaktovik Numerals"),
        Category("Numbers & Digits", "Mayan Numerals", "Mayan Numerals"),
        Category("Numbers & Digits", "Number Forms", "Number Forms"),
        Category("Numbers & Digits", "Ottoman Siyaq Numbers", "Ottoman Siyaq Numbers"),
        Category("Numbers & Digits", "Rumi Numeral Symbols", "Rumi Numeral Symbols"),
        Category("Mathematical Symbols", "Arrows", "Arrows"),
        Category("Mathematical Symbols", "Supplemental Arrows-A", "Supplemental Arrows-A"),
        Category("Mathematical Symbols", "Supplemental Arrows-B", "Supplemental Arrows-B"),
        Category("Mathematical Symbols", "Supplemental Arrows-C", "Supplemental Arrows-C"),
        Category("Mathematical Symbols", "Miscellaneous Symbols and Arrows", "Miscellaneous Symbols and Arrows"),
        Category("Mathematical Symbols", "Miscellaneous Symbols and Arrows Extended", "Miscellaneous Symbols and Arrows Extended"),
        Category("Mathematical Symbols", "Arabic Mathematical Alphabetic Symbols", "Arabic Mathematical Alphabetic Symbols"),
        Category("Mathematical Symbols", "Letterlike Symbols", "Letterlike Symbols"),
        Category("Mathematical Symbols", "Mathematical Operators", "Mathematical Operators"),
        Category("Mathematical Symbols", "Supplemental Mathematical Operators", "Supplemental Mathematical Operators"),
        Category("Mathematical Symbols", "Miscellaneous Mathematical Symbols-A", "Miscellaneous Mathematical Symbols-A"),
        Category("Mathematical Symbols", "Miscellaneous Mathematical Symbols-B", "Miscellaneous Mathematical Symbols-B"),
        Category("Mathematical Symbols", "Geometric Shapes", "Geometric Shapes"),
        Category("Mathematical Symbols", "Box Drawing", "Box Drawing"),
        Category("Mathematical Symbols", "Block Elements", "Block Elements"),
        Category("Mathematical Symbols", "Geometric Shapes Extended", "Geometric Shapes Extended"),
        Category("Emoji & Pictographs", "Dingbats", "Dingbats"),
        Category("Emoji & Pictographs", "Ornamental Dingbats", "Ornamental Dingbats"),
        Category("Emoji & Pictographs", "Emoticons", "Emoticons"),
        Category("Emoji & Pictographs", "Miscellaneous Symbols", "Miscellaneous Symbols"),
        Category("Emoji & Pictographs", "Miscellaneous Symbols And Pictographs", "Miscellaneous Symbols and Pictographs"),
        Category("Emoji & Pictographs", "Supplemental Symbols and Pictographs", "Supplemental Symbols and Pictographs"),
        Category("Emoji & Pictographs", "Symbols and Pictographs Extended-A", "Symbols and Pictographs Extended-A"),
        Category("Emoji & Pictographs", "Transport and Map Symbols", "Transport and Map Symbols"),
        Category("Other Symbols", "Alchemical Symbols", "Alchemical Symbols"),
        Category("Other Symbols", "Ancient Symbols", "Ancient Symbols"),
        Category("Other Symbols", "Currency Symbols", "Currency Symbols"),
        Category("Other Symbols", "Chess Symbols", "Chess Symbols"),
        Category("Other Symbols", "Domino Tiles", "Domino Tiles"),
        Category("Other Symbols", "Mahjong Tiles", "Mahjong Tiles"),
        Category("Other Symbols", "Playing Cards", "Playing Cards"),
        Category("Other Symbols", "Miscellaneous Symbols Supplement", "Miscellaneous Symbols Supplement"),
        Category("Other Symbols", "Symbols for Legacy Computing", "Symbols for Legacy Computing"),
        Category("Other Symbols", "Symbols for Legacy Computing Supplement", "Symbols for Legacy Computing Supplement"),
        Category("Other Symbols", "Yijing Hexagram Symbols", "Yijing Hexagram Symbols"),
        Category("Other Symbols", "Tai Xuan Jing Symbols", "Tai Xuan Jing Symbols"),
        Category("Specials", "Specials", "Specials"),
        Category("Specials", "Tags", "Tags"),
        Category("Specials", "Variation Selectors", "Variation Selectors"),
        Category("Specials", "Variation Selectors Supplement", "Variation Selectors Supplement"),
        Category("Private Use", "Private Use Area", "Private Use Area"),
        Category("Private Use", "Supplementary Private Use Area-A", "Supplementary Private Use Area-A"),
        Category("Private Use", "Supplementary Private Use Area-B", "Supplementary Private Use Area-B"),
        Category("Surrogates", "High Surrogates", "High Surrogates"),
        Category("Surrogates", "Low Surrogates", "Low Surrogates"),
    )

    private val byBlock: Map<String, Category> = categories.associateBy { it.block }

    fun chartNameForBlock(block: String): String = byBlock[block]?.chartName ?: block
}
