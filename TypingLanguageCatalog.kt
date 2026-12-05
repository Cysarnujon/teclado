package com.meueditor.app

/** Dados estáticos do idioma usados pelo motor de digitação e sugestões. */
internal object TypingLanguageCatalog {
    val commonWords = setOf("a","o","as","os","de","do","da","e","é","em","um","uma","para","por","com","que","não","sim","eu","você","voce","ele","ela","nós","eles","elas","meu","minha","seu","sua","isso","essa","aqui","como","quando","onde","porque","mas","mais","muito","bem","bom","boa","dia","noite","hoje","amanhã","obrigado","obrigada","tudo","casa","trabalho","amor","vida","tempo","fazer","ser","estar","ter","ir","vai","vou","foi","está","estou","quero","quer","pode","posso","favor","mensagem","texto","teclado","celular","água","comida","preciso","ajuda","consegue","agora","depois","antes","também","ainda","sempre","nunca","talvez","certo","errado","gosto","gostei","amo","amigo","amiga","família","filho","filha","mãe","pai","mulher","homem","pessoa","carro","rua","cidade","Brasil","português","inglês","espanhol","dinheiro","conta","comprar","vender","estudar","aprender","trabalhar","completo","projeto","ideia","ferramenta","palavra","palavras","correção","automática","sugestão","digitação")
    val commonCorrections = mapOf("vc" to "você", "vcs" to "vocês", "tb" to "também", "tbm" to "também", "pq" to "porque", "q" to "que", "naum" to "não", "obg" to "obrigado", "brigado" to "obrigado", "obgd" to "obrigado", "blz" to "beleza", "msg" to "mensagem", "hj" to "hoje", "qtd" to "quantidade", "n" to "não", "td" to "tudo", "cmg" to "comigo", "ctg" to "contigo", "mds" to "meu Deus", "pfv" to "por favor", "pf" to "por favor", "msm" to "mesmo", "dps" to "depois", "agr" to "agora", "aq" to "aqui", "att" to "atenciosamente", "abs" to "abraços", "vdd" to "verdade", "nd" to "nada", "p" to "para")
    val extendedWords = ("agora ainda alguém alguma algumas alguns antes depois acima abaixo abrir abraço aceitar achar acordar adicionar ajudar alegria amanhã amor amigos amizade ano anos aprender atenção atividade atualizar aula aulas beleza bom bons buscar cabeça cada caminho caminhos capaz carinho casa casas celular certeza chegar cidade cidades claro clicar cliente comigo começar comentário comprar computador conseguir continuar contar conversa coração correção correto criar criança crianças curso cursos dar data deixar dentro desenvolvimento dia dias diferente dinheiro direito dizer dúvida dúvidas editar educação ela elas ele eles encontrar energia entender então escrever exemplo explicar fácil família favor felicidade ferramenta ferramentas fazer falar falta favor favorito feliz ficar filho filha final funcionar futuro ganhar gente gostar grande grupo guardar hoje homem hora horas ideia ideias importante incluir informação instalar internet jogo jogar junto lado ler legal lembrar livre lugar lugares mãe maior mais melhor mensagem mesmo meu minha minhas meus momento mundo música nada negócio nome normal novo nova nunca número obrigado obrigada onde online opção opções palavra palavras papel parar parte passar pedir pensar pessoa pessoas pessoas pequena pequeno poder possível próximo próxima quando quero receber reconhecer rede resposta resolver resultado rotina saber sair saúde semana sempre ser serviço sistema situação sobre só solução som texto textos trabalho trabalhador trabalhar traduzir tudo último usar usuário usuário usuários valor vários você vocês vida vídeo vídeos voltar voltar")
        .split(Regex("\\s+")).toSet()
    val nextWordFallback = ("que você e de para com não eu um uma o a os as por em no na do da dos das isso esse essa este esta ele ela nós vocês eles elas meu minha seu sua sua que como quando onde porque mas também muito bem bom boa agora hoje amanhã depois antes aqui ali fazer saber poder quero preciso estou está vai vou foi será pode consegue ajuda favor obrigado obrigada tudo certo mesmo mais ainda sempre talvez").split(Regex("\\s+")).distinct()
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
        "quando" to listOf("você", "eu", "for", " puder", "chegar", "começar"),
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
}
