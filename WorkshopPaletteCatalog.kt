package com.meueditor.app

/** Catálogos estáticos usados pela paleta universal do Modo Oficina. */
internal object WorkshopPaletteCatalog {
    val individualKeys = listOf(
        "A","B","C","D","E","F","G","H","I","J","K","L","M",
        "N","O","P","Q","R","S","T","U","V","W","X","Y","Z",
        "0","1","2","3","4","5","6","7","8","9",
        "?123","⇧","⇪","⌫","↵","😀",",",".","ESPAÇO"
    )

    val targets = listOf(
        "Todas as teclas","Comuns","Especiais","Fundo do teclado",
        "Texto das teclas","Barra superior","Barra de ferramentas",
        "Barra de sugestões","Teclas pressionadas","Contorno das teclas"
    ) + individualKeys.map { "Tecla: $it" }

    val families = listOf(
        "Todas as cores","Básicas","Vermelhos","Rosas","Magenta","Roxos",
        "Violetas","Azuis","Cianos","Turquesas","Verdes","Limas","Amarelos",
        "Laranjas","Marrons","Terrosas","Pastel","Neon","Metalizadas",
        "Frias","Quentes","Cinzas","Pretos e brancos","Material Design","CSS/Web"
    )

    val namedPalettes = listOf(
        "Ocean" to listOf("#06283D","#1363DF","#47B5FF","#DFF6FF"),
        "Sunset" to listOf("#5F0F40","#9A031E","#FB8B24","#E9D8A6"),
        "Forest" to listOf("#132A13","#31572C","#4F772D","#90A955"),
        "Lavanda" to listOf("#240046","#7B2CBF","#C77DFF","#E0AAFF"),
        "Minimal" to listOf("#111827","#374151","#9CA3AF","#F9FAFB"),
        "Candy" to listOf("#FFADAD","#FFD6A5","#FDFFB6","#CAFFBF","#9BF6FF","#BDB2FF")
    )
}
