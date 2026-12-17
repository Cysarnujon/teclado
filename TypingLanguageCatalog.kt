package com.meueditor.app

import java.util.Locale

/** Dados estáticos de idioma (Português, Inglês e Espanhol) usados pelo motor de digitação e sugestões. */
internal object TypingLanguageCatalog {
    val commonWords = setOf(
        "a","o","as","os","de","do","da","e","é","em","um","uma","para","por","com","que","não","sim",
        "eu","você","voce","ele","ela","nós","eles","elas","meu","minha","seu","sua","isso","essa","aqui",
        "como","quando","onde","porque","mas","mais","muito","bem","bom","boa","dia","noite","hoje","amanhã",
        "obrigado","obrigada","tudo","casa","trabalho","amor","vida","tempo","fazer","ser","estar","ter","ir",
        "vai","vou","foi","está","estou","quero","quer","pode","posso","favor","mensagem","texto","teclado",
        "celular","água","comida","preciso","ajuda","consegue","agora","depois","antes","também","ainda",
        "sempre","nunca","talvez","certo","errado","gosto","gostei","amo","amigo","amiga","família","filho",
        "filha","mãe","pai","mulher","homem","pessoa","carro","rua","cidade","Brasil","português","inglês",
        "espanhol","dinheiro","conta","comprar","vender","estudar","aprender","trabalhar","completo","projeto",
        "ideia","ferramenta","palavra","palavras","correção","automática","sugestão","digitação"
    )

    /** Expansões de abreviação: aparecem como sugestão, mas não trocam sozinhas. */
    private val commonAbbreviations = mapOf(
        "vc" to "você", "vcs" to "vocês", "tb" to "também", "tbm" to "também", "pq" to "porque",
        "q" to "que", "naum" to "não", "obg" to "obrigado", "brigado" to "obrigado", "obgd" to "obrigado",
        "blz" to "beleza", "msg" to "mensagem", "hj" to "hoje", "qtd" to "quantidade", "n" to "não",
        "td" to "tudo", "cmg" to "comigo", "ctg" to "contigo", "mds" to "meu Deus", "pfv" to "por favor",
        "pf" to "por favor", "msm" to "mesmo", "dps" to "depois", "agr" to "agora", "aq" to "aqui",
        "att" to "atenciosamente", "abs" to "abraços", "vdd" to "verdade", "nd" to "nada", "p" to "para"
    )

    /**
     * Auto-correção no espaço: só acento faltando (mesma forma dobrada) ou typo
     * inequívoco. Abreviações ficam de fora de propósito (o dono não quer "vc"
     * virando "você" sozinho).
     */
    private val commonAutoCorrections = mapOf(
        "nao" to "não", "voce" to "você", "voces" to "vocês", "tambem" to "também",
        "ja" to "já", "ate" to "até", "cafe" to "café", "porem" to "porém", "entao" to "então",
        "alguem" to "alguém", "ninguem" to "ninguém", "coracao" to "coração"
    )

    /** Todas as correções (auto + abreviações) p/ sugestão; auto usa [autoCorrectionsFor]. */
    val commonCorrections = commonAbbreviations + commonAutoCorrections

    val extendedWords = (
        "agora ainda alguém alguma algumas alguns antes depois acima abaixo abrir abraço aceitar achar " +
        "acordar adicionar ajudar alegria amanhã amor amigos amizade ano anos aprender atenção atividade " +
        "atualizar aula aulas beleza bom bons buscar cabeça cada caminho caminhos capaz carinho casa casas " +
        "celular certeza chegar cidade cidades claro clicar cliente comigo começar comentário comprar " +
        "computador conseguir continuar contar conversa coração correção correto criar criança crianças " +
        "curso cursos dar data deixar dentro desenvolvimento dia dias diferente dinheiro direito dizer dúvida " +
        "dúvidas editar educação ela elas ele eles encontrar energia entender então escrever exemplo explicar " +
        "fácil família favor felicidade ferramenta ferramentas fazer falar falta favorito feliz ficar filho " +
        "filha final funcionar futuro ganhar gente gostar grande grupo guardar hoje homem hora horas ideia " +
        "ideias importante incluir informação instalar internet jogo jogar junto lado ler legal lembrar livre " +
        "lugar lugares mãe maior mais melhor mensagem mesmo meu minha minhas meus momento mundo música nada " +
        "negócio nome normal novo nova nunca número obrigado obrigada onde online opção opções palavra palavras " +
        "papel parar parte passar pedir pensar pessoa pessoas pequena pequeno poder possível próximo próxima " +
        "quando quero receber reconhecer rede resposta resolver resultado rotina saber sair saúde semana sempre " +
        "ser serviço sistema situação sobre só solução som texto textos trabalho trabalhador trabalhar traduzir " +
        "tudo último usar usuário usuários valor vários você vocês vida vídeo vídeos voltar"
    ).split(Regex("\\s+")).toSet()

    val nextWordFallback = (
        "que você e de para com não eu um uma o a os as por em no na do da dos das isso esse essa " +
        "este esta ele ela nós vocês eles elas meu minha seu sua como quando onde porque mas também muito " +
        "bem bom boa agora hoje amanhã depois antes aqui ali fazer saber poder quero preciso estou está vai " +
        "vou foi será pode consegue ajuda favor obrigado obrigada tudo certo mesmo mais ainda sempre talvez"
    ).split(Regex("\\s+")).distinct()

    val nextWordPredictions = mapOf(
        "bom" to listOf("dia", "trabalho", "demais", "para", "que", "com"),
        "boa" to listOf("noite", "tarde", "sorte", "semana", "ideia", "notícia"),
        "muito" to listOf("obrigado", "bem", "bom", "legal", "importante", "interessante"),
        "por" to listOf("favor", "isso", "que", "causa", "aqui", "enquanto"),
        "quero" to listOf("saber", "aprender", "fazer", "entender", "ver", "conseguir"),
        "preciso" to listOf("de", "ajuda", "saber", "fazer", "resolver", "entender"),
        "estou" to listOf("aqui", "tentando", "fazendo", "com", "bem", "pronto"),
        "como" to listOf("fazer", "funciona", "você", "posso", "conseguir", "resolver"),
        "voce" to listOf("pode", "quer", "consegue", "sabe", "vai", "está"),
        "você" to listOf("pode", "quer", "consegue", "sabe", "vai", "está"),
        "a" to listOf("gente", "casa", "vida", "ideia", "hora", "partir"),
        "até" to listOf("mais", "amanhã", "logo", "depois", "aqui", "agora"),
        "obrigado" to listOf("pela", "ajuda", "mesmo", "por", "de", "a você"),
        "obrigada" to listOf("pela", "ajuda", "mesmo", "por", "de", "a você"),
        "está" to listOf("tudo", "bem", "certo", "pronto", "funcionando", "aqui"),
        "tudo" to listOf("bem", "certo", "bom", "ótimo", "pronto", "funcionando"),
        "eu" to listOf("quero", "vou", "posso", "preciso", "gosto", "estou"),
        "não" to listOf("sei", "quero", "consigo", "posso", "gosto", "tem"),
        "sim" to listOf("pode", "quero", "claro", "também", "vou", "está"),
        "quando" to listOf("você", "eu", "for", "puder", "chegar", "começar"),
        "onde" to listOf("fica", "está", "posso", "você", "vamos", "encontrar"),
        "depois" to listOf("eu", "você", "a gente", "vamos", "posso", "vejo"),
        "hoje" to listOf("vou", "eu", "tem", "está", "preciso", "quero"),
        "amanhã" to listOf("vou", "eu", "a gente", "tem", "pode", "vamos"),
        "porque" to listOf("eu", "você", "não", "sim", "estou", "preciso"),
        "para" to listOf("você", "mim", "fazer", "que", "isso", "ajudar"),
        "com" to listOf("você", "isso", "ele", "ela", "meu", "minha"),
        "se" to listOf("você", "eu", "for", "quiser", "puder", "precisar"),
        "meu" to listOf("amigo", "amor", "celular", "trabalho", "projeto", "teclado"),
        "minha" to listOf("casa", "vida", "família", "ideia", "mensagem", "conta"),
        "vamos" to listOf("fazer", "ver", "lá", "começar", "continuar", "resolver"),
        "pode" to listOf("ser", "fazer", "me", "ajudar", "mandar", "enviar"),
        "vai" to listOf("ser", "dar", "ficar", "funcionar", "fazer", "acontecer"),
        "gostaria" to listOf("de", "de saber", "de fazer", "de ver", "que", "muito"),
        "tenho" to listOf("que", "um", "uma", "mais", "certeza", "vontade"),
        "acho" to listOf("que", "que sim", "que não", "melhor", "isso", "ótimo"),
        "só" to listOf("que", "mais", "um", "uma", "preciso", "quero")
    )

    private val englishCommonWords = setOf(
        "the","be","to","of","and","a","in","that","have","i","it","for","not","on","with","he","as","you",
        "do","at","this","but","his","by","from","they","we","say","her","she","or","an","will","my","one",
        "all","would","there","their","what","so","up","out","if","about","who","get","which","go","me",
        "when","make","can","like","time","no","just","him","know","take","people","into","year","your",
        "good","some","could","them","see","other","than","then","now","look","only","come","its","over",
        "think","also","back","after","use","two","how","our","work","first","well","way","even","new",
        "want","because","any","these","give","day","most","us","hello","thanks","please","sorry","today",
        "tomorrow","morning","night","message","keyboard","phone","project","update","help","great"
    )

    private val englishCorrections = mapOf(
        "u" to "you", "ur" to "your", "r" to "are", "thx" to "thanks", "ty" to "thank you",
        "pls" to "please", "plz" to "please", "idk" to "I don't know", "imo" to "in my opinion",
        "btw" to "by the way", "omg" to "oh my God", "brb" to "be right back", "msg" to "message",
        "tmrw" to "tomorrow", "bday" to "birthday", "teh" to "the", "recieve" to "receive",
        "seperate" to "separate", "definately" to "definitely", "im" to "I'm", "dont" to "don't",
        "cant" to "can't", "wont" to "won't", "ive" to "I've"
    )

    private val englishPredictions = mapOf(
        "good" to listOf("morning", "night", "afternoon", "job", "idea", "luck"),
        "thank" to listOf("you", "you so much", "you for", "God"),
        "thanks" to listOf("for", "a lot", "so much", "again"),
        "how" to listOf("are", "to", "do", "much", "about", "can"),
        "are" to listOf("you", "we", "they", "going", "ready"),
        "i" to listOf("am", "have", "will", "want", "need", "think"),
        "you" to listOf("can", "are", "have", "want", "need", "know"),
        "please" to listOf("let", "send", "check", "help", "wait"),
        "see" to listOf("you", "you soon", "you tomorrow", "if", "what"),
        "let" to listOf("me", "us", "me know", "it")
    )

    private val spanishCommonWords = setOf(
        "el","la","los","las","de","del","y","o","en","un","una","para","por","con","que","no","sí",
        "yo","tú","usted","él","ella","nosotros","ellos","ellas","mi","tu","su","eso","esto","aquí",
        "como","cómo","cuando","cuándo","donde","dónde","porque","pero","más","muy","bien","buen","buena",
        "día","noche","tarde","hoy","mañana","gracias","todo","casa","trabajo","amor","vida","tiempo",
        "hacer","ser","estar","tener","ir","voy","va","fue","está","estoy","quiero","puede","puedo",
        "favor","mensaje","texto","teclado","teléfono","ayuda","ahora","después","antes","también",
        "siempre","nunca","quizás","cierto","amigo","familia","proyecto","idea","herramienta","palabra"
    )

    private val spanishCorrections = mapOf(
        "q" to "que", "xq" to "porque", "pq" to "porque", "tb" to "también", "tmb" to "también",
        "holi" to "hola", "grax" to "gracias", "grcs" to "gracias", "porfa" to "por favor",
        "pf" to "por favor", "msj" to "mensaje", "d" to "de", "k" to "que", "sta" to "está",
        "bn" to "bien", "ntp" to "no te preocupes", "tqm" to "te quiero mucho"
    )

    private val spanishPredictions = mapOf(
        "buenos" to listOf("días", "resultados", "deseos"),
        "buenas" to listOf("tardes", "noches", "noticias", "ideas"),
        "muchas" to listOf("gracias", "veces", "cosas"),
        "por" to listOf("favor", "eso", "qué", "aquí", "ahora"),
        "cómo" to listOf("estás", "funciona", "puedo", "va"),
        "como" to listOf("estás", "siempre", "tú", "quieras"),
        "estoy" to listOf("bien", "aquí", "listo", "trabajando", "en"),
        "quiero" to listOf("saber", "hacer", "ver", "decir", "ir"),
        "puedo" to listOf("ayudar", "hacer", "ir", "ver", "enviar"),
        "hasta" to listOf("luego", "mañana", "pronto", "ahora")
    )

    fun localeFor(language: String): Locale = when (language) {
        "Inglês" -> Locale.US
        "Espanhol" -> Locale("es", "ES")
        else -> Locale("pt", "BR")
    }

    /**
     * Palavras + frequência de linhas no formato "palavra frequência"
     * (FrequencyWords/OpenSubtitles). Só palavras plausíveis de PT-BR (ver
     * [isPlausiblePortugueseWord]), caixa baixa, sem duplicar (mantém a maior
     * frequência) e na ordem do arquivo (já ordenado por frequência).
     */
    fun parseFrequencyWords(lines: Sequence<String>): List<Pair<String, Int>> {
        val seen = linkedMapOf<String, Int>()
        lines.forEach { line ->
            val parts = line.trim().split(' ', '\t').filter { it.isNotEmpty() }
            if (parts.size < 2) return@forEach
            val word = parts[0].lowercase(Locale.ROOT)
            if (!isPlausiblePortugueseWord(word)) return@forEach
            val frequency = parts[1].toIntOrNull() ?: return@forEach
            val current = seen[word]
            if (current == null || frequency > current) seen[word] = frequency
        }
        return seen.toList()
    }

    /** Letras aceitas em palavra PT-BR (minúsculas): ASCII + acentos usuais + ç. */
    private const val PORTUGUESE_EXTRA_LETTERS = "áàâãéêíóôõúüç"

    /** Palavras funcionais inglesas que vazam das legendas (nunca PT). */
    private val englishSubtitleNoise: Set<String> = (
        "the be to of and in that have it for not on with he you at this but his by from " +
            "they we say her she or an will my one all would there their what so up out if about " +
            "who get which go when make can like time just him know take people into year your " +
            "good some could them see other than then now look only come its over think also back " +
            "after use two how our work first well way even new want because any these give day " +
            "most us hello thanks please sorry today tomorrow morning night message keyboard phone " +
            "project update help great"
        ).split(Regex("\\s+")).toSet()

    /**
     * Filtro conservador do dicionário embutido: só letras do inventário PT-BR
     * (rejeita formas corrompidas "năo"/"vocę" e estrangeiras "señor"/"fräulein")
     * e sem as palavras funcionais inglesas das legendas ("ok"/"show" seguem
     * aceitos). Núcleo curado e palavras pessoais não passam por aqui.
     */
    fun isPlausiblePortugueseWord(word: String): Boolean {
        val lower = word.lowercase(Locale.ROOT)
        if (lower.length !in 2..40) return false
        if (!lower.all { it in 'a'..'z' || it in PORTUGUESE_EXTRA_LETTERS }) return false
        return lower !in englishSubtitleNoise
    }

    /**
     * Índice forma dobrada → palavras originais (na ordem de entrada), p/ busca
     * O(1) de acento/validade sem varrer o dicionário inteiro a cada tecla.
     */
    fun foldedIndex(words: Collection<String>): Map<String, List<String>> {
        val index = linkedMapOf<String, MutableList<String>>()
        words.forEach { word ->
            index.getOrPut(TypingTextAlgorithms.foldWord(word)) { mutableListOf() }.add(word)
        }
        return index.mapValues { it.value.toList() }
    }

    fun commonWordsFor(language: String): Set<String> = when (language) {
        "Inglês" -> englishCommonWords
        "Espanhol" -> spanishCommonWords
        else -> commonWords
    }

    fun extendedWordsFor(language: String): Set<String> = when (language) {
        "Inglês", "Espanhol" -> emptySet()
        else -> extendedWords
    }

    fun correctionsFor(language: String): Map<String, String> = when (language) {
        "Inglês" -> englishCorrections
        "Espanhol" -> spanishCorrections
        else -> commonCorrections
    }

    /**
     * Subconjunto que pode trocar sozinho no espaço: acento/typo seguro.
     * EN/ES mantêm o mapa atual; PT exclui as abreviações.
     */
    fun autoCorrectionsFor(language: String): Map<String, String> = when (language) {
        "Inglês", "Espanhol" -> correctionsFor(language)
        else -> commonAutoCorrections
    }

    fun nextWordPredictionsFor(language: String): Map<String, List<String>> = when (language) {
        "Inglês" -> englishPredictions
        "Espanhol" -> spanishPredictions
        else -> nextWordPredictions
    }

    fun nextWordFallbackFor(language: String): List<String> = when (language) {
        "Inglês" -> listOf("the", "and", "to", "you", "for", "with", "that", "this")
        "Espanhol" -> listOf("que", "de", "y", "para", "con", "no", "es", "en")
        else -> nextWordFallback
    }
}
