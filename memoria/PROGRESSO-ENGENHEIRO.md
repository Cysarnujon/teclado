# Progresso do Engenheiro Android — Leva de Botões Reais / Oficina

- **Branch de trabalho**: `feature/botoes-reais-oficina`
- **Baseline CI**: Run 49515678132 (status: success)
- **Responsável**: Engenheiro Android (gemini-flash-latest; retomado no provedor opencode gratuita)

---

## Desvio Registrado (Checkpoint Inicial)
- **Ocorrência**: O arquivo temporário `C:\Users\ferna\AppData\Local\Temp\opencode\teclado-inventario\AUDITORIA-BOTOES-PARCIAL.md` continha o log de setup/Git da sessão anterior em vez do inventário detalhado de botões do debugger.
- **Tratamento adotado**: Conforme instrução expressa do usuário, `docs/AUDITORIA-BOTOES.md` foi gerado diretamente com o resumo fiel da auditoria do debugger (digitação básica, P0, P1s e P2/morto latente) com a nota de procedência e validação física pendente.
- **Commit inicial**: `docs: inventário de botões do teclado`

---

## Status dos Itens da Leva

| # | Item | Status | Arquivos / Linhas | Commit SHA | CI Run ID | CI Status |
|---|------|--------|-------------------|------------|-----------|-----------|
| 0 | Checkpoint inicial de auditoria | Concluído | `docs/AUDITORIA-BOTOES.md` | `f43500b99edde26f0d62424f6f1a8df016bdf5bd` | 49528228504 | success |
| 1 | P0 Cardinalidade do layout customizado | Concluído | `WorkshopLayoutEditor.kt:89-108` (`acceptsSavedLayout`/`resolveSavedLayout`); `SuperKeyboardService.kt:5089,5228-5242`; `tests/WorkshopLayoutEditorTest.kt:180-230` | `8ef9dc1a6ab67c57815b9202924f654df15d359a` | 49528941521 | success |
| 2 | P1 Enter na camada numérica (camada 4) | Concluído | `KeyboardSymbolLayoutCatalog.kt:31`; `tests/KeyboardLayoutRowsCatalogTest.kt:68-86` | `fe2f34a238c5311778aaf8e2e12aa9f07536015d` | 49529627720 | success |
| 3 | P1 Favoritos de emoji persistem | Concluído | `KeyboardCharacterCatalog.kt:16-40`; `SuperKeyboardService.kt:372-376,810-814,1556-1562,1830-1857`; `tests/KeyboardLayoutRowsCatalogTest.kt:89-105` | `362b96f8a8a8ba11af79ff2f822703b7facb56c5` | 49530393714 | success |
| 4 | P1 ✕ do cabeçalho confirma descarte do Editor | Concluído | `WorkshopLayoutEditor.kt:112-114`; `SuperKeyboardService.kt:491-498,5505-5510,8233-8270`; `tests/WorkshopLayoutEditorTest.kt:64-70` | `4ff17175e044fc7f7f5e05c322c6686031a2ffc6` | 49531053135 | success |
| 5 | P1 Faixa não sobrescreve painel aberto pelo tile | Concluído | `RibbonCommandCatalog.kt:143-160`; `SuperKeyboardService.kt:7562-7580`; `tests/KeyboardLayoutRowsCatalogTest.kt:106-124` | `ac02abdcfe7b1ce549833039d872d97f9239e8a6` | 49531712524 | success |
| 6 | Padronizar tamanhos do teclado | Concluído | `KeyboardKeyCatalog.kt:9-41`; `SuperKeyboardService.kt:1292,1306,1351-1357,5403,5419,5929,6174`; `tests/KeyboardLayoutRowsCatalogTest.kt:127-173` | `1ba9b7828288a2e5321bd433ba70d85916b293dc` | 49567993001 | success |
| 7 | Auditar/corrigir atalhos Unexpected (gestos, long-press, defaults) | Concluído | `UnexpectedGestureEngine.kt:58-77`; `SuperKeyboardService.kt:1422-1432,4059-4075`; `tests/UnexpectedGestureEngineTest.kt:33-72` | `06bff1ef0cd19890ef62e3d042702e80d290bf3f` (+ correção de teste `1c5c3bc91718ea27a0389a9c581028e3355c42e5`) | 49569064724 **failure** (1 teste, `ß`→`SS`) → corrigido em 49569484497 | success (após correção) |
| 8 | Tipo B: glifos secundários nos cantos das teclas | Concluído | `UnexpectedGestureEngine.kt:79-86`; `SuperKeyboardService.kt:1277-1328,1387,1412-1418`; testes em commit seguinte | `d3ad4f812e120ac08e536bf551572090e9b902d8` | 49679416130 | success |
| 9 | Editor de cantos customizáveis (Oficina) | Concluído | `UnexpectedGestureEngine.kt` (prioridade/codec puros dos cantos); `SuperKeyboardService.kt` (campo `cornerShortcutOverrides`, carga onCreate/reload, `persistCornerShortcuts`, gesto/long-press/desenho efetivos, editor em `openWorkshopGestures`); `tests/UnexpectedGestureEngineTest.kt` | `cc61f39d418550cca4f534793125917369964e0b` (+ correção de compilação `d8851845f46cd8606943f9dd6ed607160fa62cf1`) | 49680124699 **failure** (compile: 2 erros) → corrigido em 49680396226 | success (após correção) |
| 10 | Bug: teclado não abre nos campos de cantos | Concluído | `SuperKeyboardService.kt` (`onStartInputView` guarda de editor interno + foco/showSoftInput nos campos) | `a10f8fcaf04a8d852948511196b03a783fb55d39` | 49687460209 | success |
| 11 | Expansão p/ 8 direções editáveis — lógica pura v2 + migração | Concluído | `UnexpectedGestureEngine.kt` (`resolveGestureValue`, `effectiveGlyphs`, `effectiveGestureAlternatives`, codec v2, `migrateCornerOverrides`); `tests/UnexpectedGestureEngineTest.kt` | `d5bce923d5e84b4f25041efc5ce575d8a695e6b8` | 49688426670 | success |
| 13 | Bug: popup de acentos por cima da tecla ao segurar | Concluído | `WorkshopGesturePolicy.kt` (`clampPopupX`/`alternativeItemWidthDp`); `SuperKeyboardService.kt` (`showAlternativeStrip`); `tests/WorkshopGesturePolicyTest.kt` | `f6456249d9c3f9a27861440bfeefc765808faae8` | 49689109945 | success |
| 12 | Expansão p/ 8 direções — integração no serviço (editor/persistência commit/verbatim) | Concluído | `SuperKeyboardService.kt` (carga/migração, `persistGestureShortcuts` c/ commit, gesto `resolveGestureValue` verbatim, desenho/long-press efetivos, editor 8 campos em `openWorkshopGestures`) | `e6ea89defbe2e538790842c86105ac46edf0304c` | 49689772438 | success |
| 14 | Edição do Tipo 1 (lista do long-press por tecla) | Concluído | `UnexpectedGestureEngine.kt` (`longPressAlternativesFor` + codec); `SuperKeyboardService.kt` (seção “Ao segurar a tecla”); `tests/UnexpectedGestureEngineTest.kt` | `ab34b1a664cd5554f106da0ab7c9c14608be1809` (+ correção de compilação `035b6b3143fed73e4bb9ad2efafa3e284954ec98`) | 49690450438 **failure** (compile) → corrigido em 49690747726 | success (após correção) |
| 15 | Atalhos 8 direções em dígitos/símbolos — substrato (mapa+gesto+desenho) | Concluído | `UnexpectedGestureEngine.kt` (mapas de dígitos/símbolos, codec v2 c/ prefixo, filtros de slots vazios); `SuperKeyboardService.kt` (gesto/long-press generalizados); testes em `UnexpectedGestureEngineTest.kt` | `a43f9b3c4ef3d8a2c550ea5f44ffd6fe67b642b3` | 49691622898 | success |
| 16 | Atalhos em dígitos/símbolos — seletor do editor expandido | Concluído | `SuperKeyboardService.kt` (`openWorkshopGestures`: seletor gerado dos catálogos, seção “Ao segurar a tecla” vale p/ tecla selecionada) | `c34307980aeb145b5827e582bdf7d4af2865e421` | 49692070698 | success |
| 17 | Bug (print do dono): teclado não abre nos campos de atalhos | Concluído | `SuperKeyboardService.kt` (`openShortcutEditorDialog` em `openWorkshopGestures`; campos inline removidos) | `23f0475` (compile failure 49695493016) corrigido no commit do popup `6e852fd` | 49695493016 **failure** → 49695760960 | success (após correção) |
| 18 | Bug: barra de acentos ao segurar não aparece | Concluído | `SuperKeyboardService.kt` (`showAlternativeStrip` volta a `showAsDropDown` c/ offsets do clamp); `tests/UnexpectedGestureEngineTest.kt` | `6e852fd8b7f8f7330ce6f509775b0066cacb0833` | 49695760960 | success |
| 19 | Faixa expandida estilo Word (topo, menu de abas, Página Inicial lista, subpainéis) | Concluído | `RibbonCommandCatalog.kt` (wordTabs); `SuperKeyboardService.kt` (`renderExpandedRibbonPage` e helpers, topo undo/redo/recolher); `tests/KeyboardLayoutRowsCatalogTest.kt` | `edbf189` (compile failure 49700558119) corrigido em `b83d497` | 49700558119 **failure** → 49700788921 | success (após correção) |
| 20 | Menu de abas expandido: largura 216dp sobrevive ao render | Concluído | `SuperKeyboardService.kt` (`enforceRibbonGeometry` condicional; bloco redundante removido) | `bc6853e01f70d1226d04bdf05e605ecf69bce448` | 49702094811 | success |
| 21 | Paridade barra×Faixa×“/” + travamentos (retorno de painéis, guardas) | Concluído | `SuperKeyboardService.kt` (`dismissPanelOrReturnToExpandedRibbon`, Fechar de Localizar/Editar, runner com try/catch, `findItemOrNull`) | `425f612` (compile failure 49708792164 — newline fundido no `closeDropdown`) corrigido no commit da Parte 2 | 49708792164 **failure** → ver item 22 | success (após correção) |
| 22 | Tema padrão CinzaEscuro + polish (spec CINZA-ESCURO) | Concluído | `KeyboardThemeCatalog.kt` (preset novo); `SuperKeyboardService.kt` (fallbacks, ramos de cor, pressed/elevação/raio/padding) | `a788e3e665cb7b685f2b9e675b6b0ae2f5adb4aa` | 49709357723 | success |
| 23 | F1 Barra compacta (56dp, superfície contínua, pill, rótulo visível, divisor) | Concluído | `SuperKeyboardService.kt` (`renderToolsRow`, `toolbarSurfaceDrawable`); hex `*` calculados: Google `#93C5FD` 8,93:1, Azul `#0EA5E9` 6,44:1, Roxo `#C4B5FD` 8,72:1 | `2857455` (compile failure 49716493852 — sombreamento de `background`) corrigido no commit F2 `4a94e76` | 49716493852 **failure** → 49716803645 | success (após correção) |
| 24 | F2 Cabeçalho da Faixa + cartão de fonte | Concluído | `SuperKeyboardService.kt` (`refreshDropdownHeaderTheme` título 15sp bold, células 48×48 c/ pill, cartão fonte) | `4a94e76e10d6eb508cd0033fa334bf1a700c932f` | 49716803645 | success |
| 25 | F3 Linhas/segmentados da Faixa (cápsula B/I/U, chips, pressionado sutil, separadores 54dp) | Concluído | `SuperKeyboardService.kt` (`ribbonListRow`/`ribbonRowIcon`/`ribbonSeparator`/`segmentedRow`, helpers de cor por tema) | `b351085648040fd257f98f48468d64a8f327564d` | 49717200565 | success |
| 26 | PROFISSIONAL P0 — tokens/escala, elevações 2dp, raios de containers, espaçamentos | Concluído | `SuperKeyboardService.kt` (`VisualSpacing`/`VisualRadius`/`VisualType`, `stateListBg`, elevações, paddings) | `2ef9281` (compile failure 49721961381 — sobrecarga de `Typeface.create`) corrigido no commit P1 | 49721961381 **failure** → ver item 27 | success (após correção) |
| 27 | PROFISSIONAL P1 — teclado 8dp/medium + glifos com clip/clamp | Concluído | `SuperKeyboardService.kt` (`ShortcutKeyButton` clip cacheado + clamp por medida, escala de tecla) | `ccc9bb3` (compile failure 49722207683 — `Typeface.create` c/ peso) corrigido no commit P2 | 49722207683 **failure** → ver item 28 | success (após correção) |
| 28 | PROFISSIONAL P2 — barra stadium/medium + sugestões integradas | Concluído | `SuperKeyboardService.kt` (`renderToolsRow` pill 24dp/medium+tracking/labelColor Cinza; `renderSuggestionsNow` itens de texto c/ hairlines) | `1a5183b143b8bfb7a69930832370a0a874f20a7b` | 49722808300 | success |
| 29 | PROFISSIONAL P3 — Faixa + iconografia mono (stroke proporcional, sparkle, faixa, Copiados→copy, emoji fora) | Concluído | `SuperKeyboardService.kt` (`ribbonIconDrawable`, `ribbonRowIcon`, título 16sp semibold); `RibbonCommandCatalog.kt` (kind copiados) | `9ee9b88a5230978dcbe1416c5253e5e3730c21ec` | 49723464028 | success |
| 30 | PROFISSIONAL P4 — painéis/Oficina tokenizados (header ghost, diálogo restyle, workshopButton, sliders, chips, destrutivos) | Concluído | `SuperKeyboardService.kt` (`refreshDropdownHeaderTheme`, `styleDestructiveGhost`, `workshopButton`, sliders, chips A–Z, `openShortcutEditorDialog` restyle) | `6e6dcf8dd4d747aeb28b9d3c42f48a379c9441b2` | 49724598890 | success |
| 31 | Barra: Faixa só seta transparente + Converter fora do default (vai p/ Ajustes) | Concluído | `SuperKeyboardService.kt` (`addAction` navGlyph Faixa, defaults da barra, entrada Conversor em `showKeyboardSettings`) | `94c795f8011d1a1f0304876177a8a5f7bf289b6a` | 49730919667 | success |
| 32 | Editar atalhos direto do popup (item Editar + Activity própria) | Concluído | `UnexpectedGestureEngine.kt` (`EDIT_POPUP_LABEL`); `SuperKeyboardService.kt` (popup item Editar, redirect Oficina); `KeyboardAuxiliaryActivities.kt` (`ShortcutEditorActivity`); `.github/workflows/gerar-apk.yml` (manifesto); `tests/UnexpectedGestureEngineTest.kt` | `6dc9dec1725737a3ad3ce7691cb5b6bf4f70b318` | 49731496616 | success |
| 34 | Comandos atribuíveis (Parte 1) — registro puro, sentinela e glifos curtos | Concluído | `RibbonCommandCatalog.kt` (`commandId`, `shortGlyphFor`, `resolveShortcutValue`, `displayGlyphForValue`); `tests/KeyboardLayoutRowsCatalogTest.kt` | `f6807e6184ddd3e9f8f15e426e582b0d954e3ce4` | 49736615186 | success |
| 35 | Comandos atribuíveis (Partes 2+3) — execução no teclado + seletor no editor | Concluído | `SuperKeyboardService.kt` (registro runtime, desenho/gesto/popup, picker p/ Activity); `KeyboardAuxiliaryActivities.kt` (botões Comando… por direção + Tipo 1); `tests/UnexpectedGestureEngineTest.kt` | `bddf245a75ad31dd4cb8eca4d153b105270a6eb1` | 49737348931 | success |
| 36 | Ctrl/Fn na fileira inferior da camada 0 (+ `;` no canto da vírgula) | Concluído | `KeyboardLayoutRowsCatalog.kt` (fileira); `KeyboardKeyCatalog.kt` (acesso); `UnexpectedGestureEngine.kt` (mapa `;`, `fnKeyCodeFor`/`ctrlKeyCodeFor`/`directionOf`); `SuperKeyboardService.kt` (modificadores, cantos, popup Ctrl/Fn); testes de catálogo/engine | `920d688` (test failures 49741311177) corrigido no commit das setas do Espaço | 49741311177 **failure** (2 testes) → 49741932716 | success (após correção) |
| 37 | Setas de cursor nas 4 direções na tecla Espaço | Concluído | `WorkshopGesturePolicy.kt` (`cursorSteps`); `SuperKeyboardService.kt` (arraste 4 eixos + glifos); `WorkshopPaletteCatalog.kt` (alvos CTRL/FN); testes | `9984c6e` (compile failure 49741681132) corrigido em `1da0fa0` | 49741681132 **failure** → 49741932716 | success (após correção) |
| 33 | Fix Salvar: adicionar item parte da lista editada (sem ressuscitar removido) | Concluído | `KeyboardAuxiliaryActivities.kt` (base `workingLongPress`); `UnexpectedGestureEngine.kt` (`appendLongPressItem`); `tests/UnexpectedGestureEngineTest.kt` | `489b0e1b6a97df32ed6a2555a139425a23e31ade` | 49732663192 | success |

## Detalhes por item

### Item 1 — P0 Cardinalidade do layout customizado
- Nova lógica pura em `WorkshopLayoutEditor` (`acceptsSavedLayout`/`resolveSavedLayout`): aceita snapshot estruturalmente válido (sem linhas, sem linha vazia, sem tecla em branco) mesmo com contagem diferente do padrão — cobre inserir/duplicar/remover/tecla customizada do Editor e layouts legados de contagem exata.
- `loadCustomKeyRows` agora usa `resolveSavedLayout`; fallback ao default apenas para JSON ilegível/corrompido (via `runCatching`) ou snapshot inválido. Validação antiga `preservesKeys` preservada como compatibilidade de legado (testes existentes mantidos).
- Diagnóstico em `SuperKeyboardService.kt:5089` reutiliza `acceptsSavedLayout`.
- Testes: 7 novos casos em `tests/WorkshopLayoutEditorTest.kt` (inserir, duplicar, remover, custom, legado exato, corrompidos, fallback do resolve).
- Sem validação em dispositivo (não disponível nesta leva).

### Item 2 — Enter na camada numérica (camada 4)
- Confirmado no catálogo/render: camada 4 não tinha `↵` e SHIFT não tem letras para afetar nessa camada; trocado `SHIFT` por `↵` no último slot da linha 4 (`KeyboardSymbolLayoutCatalog.kt:31`), mantendo a mesma largura/equilíbrio da linha.
- Reusa o caminho do Enter normal sem handler novo: render já mapeia `↵` -> `enterLabel`/`enterDescription` (`SuperKeyboardService.kt:1334,1337`; `enterActionDisplay` já prevê camada 4 em 1249) e `onKeyTap` já roteia `"↵" -> handleEnterKey()` (2083), que usa `performEditorAction` conforme `EditorInfo` ou `KEYCODE_ENTER` (2605-2615).
- Compatibilidade: handler/display de `SHIFT` preservados para layouts customizados já salvos que contenham a tecla; layouts legados continuam aceitos pelo item 1 (teste dedicado).
- Testes: 2 novos casos em `tests/KeyboardLayoutRowsCatalogTest.kt` (todas as camadas 1-4 com `↵` e camada 4 sem `SHIFT` no padrão; layout legado com `SHIFT` continua aceito).
- Sem validação em dispositivo (não disponível nesta leva).

### Item 3 — Favoritos de emoji persistem
- Nova chave `favorite_characters_v1` em `teclado_config` (nenhuma chave existente renomeada/removida), seguindo o padrão `StringSet` de `personal_words_pt`/`char|count`: entradas `"<indice>|<caractere>"` via codec puro em `KeyboardCharacterCatalog` (`encodeFavoriteCharacters`/`decodeFavoriteCharacters`), preservando ordem e caracteres contendo `|`/emoji sem delimitador ambíguo no conteúdo.
- Carregamento em `onCreate` (`SuperKeyboardService.kt:372-376`) e em `reloadWorkshopPreferences` (`810-814`, com `clear()` antes, mesmo ponto das outras listas).
- Toggle por toque longo (`1830-1857`): persiste com `commit()` síncrono (`persistFavoriteCharacters` 1556-1562); Toast de sucesso apenas se a escrita foi confirmada — em falha, reverte a alteração em memória e mostra erro.
- Testes: round-trip com emoji/`|`/ordem e descarte de entradas corrompidas em `tests/KeyboardLayoutRowsCatalogTest.kt:89-105`.
- Sem validação em dispositivo (não disponível nesta leva).

### Item 4 — ✕ do cabeçalho confirma descarte do Editor
- Helper único `confirmDiscardLayoutEditorChanges` (`SuperKeyboardService.kt:8254-8266`) reutilizando o mesmo `AlertDialog` ("Descartar alterações?" / "Continuar editando" / "Descartar") do fluxo do "Voltar às configurações", que também passou a chamá-lo (`5505-5510`); predicado puro `WorkshopLayoutEditor.shouldConfirmDiscard(editorActive, hasPendingChanges)` (`WorkshopLayoutEditor.kt:112-114`).
- ✕ do cabeçalho (`491-498`): fora da Faixa expandida, chama o helper com `closeDropdown()` como ação pós-confirmação; sem Editor ativo+pendente, fecha imediatamente (comportamento fora do Editor inalterado). Cancelar mantém o Editor aberto.
- `discardLayoutEditorSession()` (`8238-8248`) centraliza a limpeza (inclui `layoutEditorHasPendingChanges=false` e `layoutEditorHistory.clear()`, que o `closeDropdown` antigo não fazia) e passou a ser usado também pelo `closeDropdown` (`8267-8270`), eliminando o banner "Alterações pendentes" órfão apontando para sessão morta.
- Teste: tabela-verdade de `shouldConfirmDiscard` em `tests/WorkshopLayoutEditorTest.kt:64-70`.
- Sem validação em dispositivo (não disponível nesta leva).

### Item 5 — Faixa não sobrescreve painel aberto pelo tile
- Snapshot antes/depois da ação do tile em `SuperKeyboardService.kt:7562-7580`: título do dropdown, instância do primeiro filho do grid e contagem de filhos. A categoria só é reaberta (`openWordRibbonCategory`) se nenhum sinal mudou.
- Painéis como IA (`showAiPanel`), Copiados (`showMediaHub`), Fontes (`showFontLibrary`) e Edição (`showEditorPanel`) sempre trocam título + `dropdownGrid.removeAllViews()`, sendo detectados pela identidade do primeiro filho/título e preservados; ações puramente textuais mantêm o comportamento anterior de reabrir a categoria.
- Predicado puro `RibbonCommandCatalog.replacedDropdownContent` (`RibbonCommandCatalog.kt:143-160`), com testes em `tests/KeyboardLayoutRowsCatalogTest.kt:106-124` (sem alteração de grid, troca de título, troca de filho com mesma contagem, mudança de contagem).
- Sem validação em dispositivo (não disponível nesta leva).

---

## Fechamento da wave1 (engenharia)

- **Itens 0-5 concluídos**, um commit+push+CI verde por item (ver tabela acima; SHA/run de cada item registrados nas linhas correspondentes).
- **Fora desta leva — NÃO implementados** (registrados conforme instrução, sem implementação pela metade): acessibilidade `OnClickListener` nas teclas; ocultar botões ricos fora de host rico; aplicar TTF à digitação; inserir GIF; ciclo de idioma interno no 🌐; checksum de backup clipboard. São P1 da próxima leva.
- **Validação em dispositivo: pendente** para todos os itens (sem aparelho/emulador disponível nesta sessão; CI compila e roda testes unitários).
- **Nota wave2**: nenhuma ideia nova do dono cruzou esta fila durante a execução; complementos de UX/UI seguem nas lanes próprias de wave2, conforme instrução do orquestrador.
- **Contenção respeitada**: `docs/REGISTRO-PENDENCIAS.md` permaneceu não rastreado e fora de todos os commits desta leva.
- **Workflow**: nenhum arquivo alterado (nenhum `.kt` novo criado; testes estendidos em arquivos já copiados).

---

## Parte 1 (pedido novo do dono) — Tamanhos padronizados

Diagnóstico: altura de fileira = `keyHeight` (pref, padrão 46dp) **exceto camada 4 (`keyHeight + 12`)**; pesos inline no render com acesso parcial (1.45 só para subconjunto; `!?#`, `áé`, `😀`, `🌐`, `=\<`, `SHIFT` caíam em 1.0 ou 0.85); fontes de acesso misturadas (`123` a 16sp de um lado, `1234` a 12sp; `SHIFT` 22sp na camada 4 / 12sp nas demais vs `⇧` a 16sp); prévia do Editor ignorava peso por papel.

| Superfície | Antes | Depois | Regra em |
|---|---|---|---|
| Fileiras camadas 0–3 | `keyHeight` (46dp padrão) | igual (sem alteração) | `SuperKeyboardService.kt:1292` |
| Fileiras camada 4 | `keyHeight + 12` (58dp) | `keyHeight` (46dp) — removidos os 4 usos do `+12` (render + 3 no Editor) | `1292, 5403, 5929, 6174` |
| Acesso camadas 0–3 (`?123/123/1234/!?#/ABC/áé/😀/🌐/=\</⇧/⇪/SHIFT/⌫/↵`) | 1.45 só p/ `⇧⇪⌫?123/123/1234/ABC/↵`; demais 1.0 | **1.45 para todas** | `KeyboardKeyCatalog.weightFor` (`KeyboardKeyCatalog.kt:30-41`), chamado em `SuperKeyboardService.kt:1306` |
| Espaço camadas 0–3 | 3.6 | 3.6 (inalterado, papel mais largo) | idem |
| Letras/símbolos/dígitos camadas 0–3 | 1.0 | 1.0 (inalterado) | idem |
| Camada 4 (calculadora) | ops 0.55, dígitos 1.35, `0` 1.92, `%⌫ESPAÇO` 0.75, demais 0.85 | **exceção intencional mantida** (documentada no catálogo) | `weightFor` camada 4 |
| Fonte acesso textual | `123` 16sp; demais 12sp | **12sp para todos** (`ESPAÇO ?123 123 ABC 1234 !?#`) | `SuperKeyboardService.kt:1351-1357` |
| Fonte glifos de acesso | `⇧/⌫/↵` 16sp; `SHIFT` 22sp (c4) / 12sp (demais) | 16sp para todos (removido especial do `SHIFT`) | idem |
| Fonte dígitos camada 4 | 27sp | exceção mantida | idem |
| Sugestões | chips 36dp uniformes (container 42dp×escala) | inalterado — já uniforme na superfície | `2332,2370,2427,2458` |
| Ferramentas | botões 42dp uniformes (container 50dp×escala) | inalterado — já uniforme | `7812,7850` |
| Faixa (tiles) | 60dp uniformes | inalterado — já uniforme (cartões ícone+rótulo) | ~7540 |
| Painel de caracteres | símbolos 43dp; abas 30dp | inalterado — já uniforme por sub-superfície | `1833,1666` |
| Chips do Editor | altura por tecla (custom ok); largura só % custom | largura = % custom × peso por papel (prévia = teclado real); altura default sem `+12` | `5419,5403` |

- Mapas individuais da Oficina (`custom_key_widths/heights`) continuam aplicados sobre o peso base — quem customizou segue customizado; nenhum valor salvo foi reescrito. Escalas Oficina ×100% seguem multiplicando tudo como antes.
- Testes: 3 casos novos em `tests/KeyboardLayoutRowsCatalogTest.kt` (peso de acesso igual nas camadas 0–3, exceção da camada 4 fixada, teclas de acesso presentes em todas as camadas).
- Sem validação em dispositivo (pendente teste do dono em telas reais).

---

## Parte 2 (pedido novo do dono) — Atalhos tipo Unexpected Keyboard

### Auditoria (evidências)
- **(a) Gestos direcionais** — `UnexpectedGestureEngine.kt:19-58` (antes): mapa letra×direção→caractere, 8 setores de 45° (`resolve` 67-84; índice = setor horário a partir do topo), chamado no listener em `SuperKeyboardService.kt` ACTION_UP (só `letterKey && keyLayer==0`, deslocamento ≥24dp, apenas se não for swipe). **Antes:** 19 das 26 letras (minúsculas) tinham alternativas — `a c d e g h i j k l n o r s u w x y z`; **faltavam `b f m p q t v`** (gesto nessas teclas = nada, retornava null e caía p/ digitação normal). Vogais já completas (8/8), `ç` presente. Letras com menos de 8 alternativas retornam null nas direções sem caractere (padrão existente, mantido).
- **(b) Long-press** — tempo: `WorkshopGesturePolicy.DEFAULT_LONG_PRESS_MS = 430` (coerce 250–1000), agendado no ACTION_DOWN p/ toda `letterKey` + `. , ? ! 0`, cancelado se mover >12dp. **Antes:** mapa inline cobria só `a e i o u c n s` + pontuação `. , ? ! 0` — letras com mapa direcional (`d l z r y g k h j w x`) **não** tinham popup (inconsistência entre os dois caminhos).
- **(c) Swipe typing** — `decodeSwipePath` ativo no código: exige caminho ≥4 pontos e distância total > `swipe_distance_dp` (padrão 65dp); monta palavra pelos retângulos das teclas de letra e adiciona espaço. Precedência: gesto direcional curto (≥24dp, não-swipe) vence; swipe longo decodifica palavra. Estado: funcional em código, pendente teste em aparelho.
- **(d) Defaults** — **não há on/off**: os atalhos existem por padrão em instalação nova. Preferências `workshop_gesture_long_press_ms_v1` (430ms), `workshop_gesture_swipe_distance_dp_v1` (65dp), `workshop_gesture_cursor_step_dp_v1` (12dp) só existem se o usuário mexer nos sliders da Oficina; a Oficina de Gestos restaurava padrões removendo as chaves. Valor salvo do usuário continua respeitado (nenhum default reescrito).

### Correções
- Mapa direcional completado no **mesmo esquema de direções** existente: `b→ƀ ɓ`, `f→ƒ`, `m→µ ṁ ɱ`, `p→¶ ƥ`, `q→¿ ɋ`, `t→ŧ ţ ť þ`, `v→ṽ ν ʋ` (+ maiúsculas `ɃƁ/Ƒ/ΜṀⱮ/¶Ƥ/¿Ɋ/ŦŢŤÞ/ṼΝƲ`) em `UnexpectedGestureEngine.kt:58-74`. Agora **26/26 letras** minúsculas (e maiúsculas) têm gesto.
- Fonte única `alternativesFor`/`hasAlternatives` (`UnexpectedGestureEngine.kt:75-77`); long-press (`SuperKeyboardService.kt:1422-1432`) passou a usar o mapa do engine para letras (mantidas as alternativas próprias de `. , ? ! 0`), cobrindo exatamente as teclas com gesto direcional — inclusive respeitando caixa (tecla `A` → alternativas `Á…`).
- Descobribilidade: seção **Gestos e interação** da Oficina (`openWorkshopGestures`, `SuperKeyboardService.kt:4059-4075`) agora lista o mapa completo gerado do engine (`a → á à â … · b → ƀ ɓ …`), além de explicar gesto, long-press, swipe e cursor no espaço — sem redesenhar teclas (recomendação wave2 visual: letra secundária no canto da tecla, se o dono ainda não encontrar os atalhos no uso real).
- Testes: `tests/UnexpectedGestureEngineTest.kt` — novos casos p/ as 7 letras completadas (direção→caractere), propriedade "toda letra tem gesto e long-press consistentes" (a–z/A–Z); expectativa antiga de `q` sem suporte atualizada p/ `7` (dígito sem mapa), sem remover a cobertura de gesto curto.
- CI: run 49569064724 **falhou** (1/99 testes — minha asserção de caixa usava `uppercase()` de String, `ß`→`SS` ≠ `ẞ` do mapa); corrigido no commit `1c5c3bc` (asserção via `uppercaseChar` + caso especial `ß/ẞ`) e run 49569484497 **verde**. Nenhuma falha de produção.
- Sem validação em dispositivo (gestos/long-press/swipe em tela real pendentes do teste do dono).

---

## Tipo B — Glifos secundários nos cantos das teclas

- **Geometria confirmada no `resolve()`** (`UnexpectedGestureEngine.kt:86-103`): `angle = atan2(dy,dx)+90°`, setor = round(angle/45°) mod 8 → **0=cima, 1=cima-direita, 2=direita, 3=baixo-direita, 4=baixo, 5=baixo-esquerda, 6=esquerda, 7=cima-esquerda** (confere com o KDoc e com os testes existentes da vogal). Cantos desenhados: 1=sup. direito, 3=inf. direito, 5=inf. esquerdo, 7=sup. esquerdo; bordas: 0/2/4/6 no centro de cada lado.
- **Fonte única:** novo `cornerGlyphsFor(key)` no engine (`UnexpectedGestureEngine.kt:79-86`) expõe o mesmo mapa do gesto como pares (direção→glifo), só direções com alternativa, respeitando caixa. `resolve()` intocado.
- **Desenho:** subclasse interna `ShortcutKeyButton` (`SuperKeyboardService.kt:1277-1328`) com `onDraw` após o `super.onDraw` (texto principal por baixo), glifos pré-calculados no render guardados em campo (`cornerGlyphs`, setado em toda criação em `:1412-1418` — sem lookup no desenho), fonte ≤ metade da letra principal (máx. 9sp), cor do texto com alpha ~65%, sem fundo novo e sem nós focáveis novos (`contentDescription` continua a tecla principal).
- **Cobertura:** toda tecla renderizada por `renderKeyboardKeys` cujo lookup tem mapa — letras da camada 0 nas duas caixas (Shift/caps redesenha via render), e qualquer letra de outras camadas que case com o mapa. Sem mapa = sem cantos, sem erro: acesso/espaço/enter, dígitos, símbolos, acentos da camada 2 e teclas customizadas. Sem tabela nova de símbolos de dígitos (não existe tabela alinhada por tecla no código — registrado como nota).
- **Editor da Oficina:** prévia usa chips/`makeBarBtn` em caminho separado (não `ShortcutKeyButton`) e a “prévia real” clona botões como `TextView` — cantos **não** aparecem nessas prévias nesta tarefa (sem refactor forçado).
- **Testes:** 4 casos novos em `tests/UnexpectedGestureEngineTest.kt` (vogal 8/8 com vetor por direção, esparsas só com a direção existente, caixa, vazio sem mapa, consistência glifo×mapa p/ a–z/A–Z).
- Sem validação em dispositivo (legibilidade em tela pequena, sobreposição com fonte de sistema grande e contraste claro/escuro pendentes do teste do dono).

### Editor de cantos customizáveis (complemento explícito do dono)
- **Onde:** Oficina → **Gestos e interação** → subseção **“Atalhos dos cantos”** (rolar até depois dos sliders de gesto). Seletor de letra A–Z em faixa rolável + 4 campos (Sup. esquerdo/direito, Inf. esquerdo/direito), limite de 6 caracteres por campo; dica de cada campo = glifo default daquele canto; campo vazio = default. Botões “Salvar cantos desta tecla” (persiste na hora + Toast + redesenha o teclado), “Restaurar cantos desta tecla” e “Restaurar todos os cantos” (diálogo de confirmação).
- **Correspondência (confirmada no `resolve`):** TL=direção 7, TR=1, BL=5, BR=3. Editor, desenho e gesto usam essa mesma tabela (`directionForCornerSlot`/`cornerSlotForDirection` no engine).
- **Persistência:** chave nova `workshop_corner_shortcuts_v1`, codec manual testável em `StringSet` (`"<tecla>|<slot>|<texto>"`, mesmo padrão dos favoritos; texto pode conter `|`), só slots não-vazios; `resolve()` original preservado (cálculo de setor extraído p/ `directionIndex`, comportamento idêntico). Carga em `onCreate` e `reloadWorkshopPreferences`; gravação via `persistCornerShortcuts()`.
- **Prioridade executada:** gesto diagonal consulta `resolveWithCornerOverrides` (custom primeiro; cardinal só mapa) pelo mesmo caminho de digitação; long-press usa `effectiveAlternatives` (custom no lugar do default da diagonal, sem duplicar); desenho usa `effectiveCornerGlyphs` (custom inclusive em canto sem default).
- **Limitações conscientes:** editor só para letras A–Z (dígitos/pontuação fora — o gesto direcional só roda em teclas de letra da camada 0); bordas cardinais sem editor próprio; cantos inserem TEXTO (sem ações programáticas tipo Ctrl/Fn).
- **Testes:** 5 casos novos em `tests/UnexpectedGestureEngineTest.kt` (prioridade só no canto certo, vazio→default, cantos não se misturam, custom sem default, efetivos p/ desenho/long-press, round-trip do codec c/ `|` e entradas corrompidas).
- **CI:** commit `cc61f39` falhou na compilação (run 49680124699: `String.uppercaseChar` inexistente no seletor de letras + smart-cast do slot no codec); correção em `d885184`, run 49680396226 **verde**. Desenho (commit `d3ad4f8`, run 49679416130) verde de primeira.
- Sem validação em dispositivo (digitar nos campos, gesto diagonal com custom, glifo após salvar — pendentes do teste do dono).

### Bugfix — teclado não abre nos campos dos cantos (relato do dono)
- **Causa raiz (evidência no código):** os campos são `EditText` reais dentro do `dropdownPanel` da própria janela do IME. Ao focar um editor interno, o framework chama `onStartInputView` do serviço — que chamava `closeDropdown()` incondicionalmente (`SuperKeyboardService.kt` ~867), escondendo o painel que contém o campo antes de digitar. Os diálogos (`AlertDialog`, ex. renomear categoria) funcionam porque ficam em janela separada e a Oficina é reconstruída ao salvar. Não havia nenhum `showSoftInput`/`setSoftInputMode`/`requestFocus` em todo o arquivo (busca zerada). Campos são editáveis/focáveis por padrão do `EditText` e nenhum container consome o toque (sem `dispatchTouchEvent`/listeners nos painéis) — hipóteses 1/2 refutadas.
- **Correção:** guarda `isInternalEditorStart` em `onStartInputView` (foco atual é `EditText` dentro do painel e pacote do `EditorInfo` é o nosso) retornando sem fechar o dropdown/resetar; campos dos cantos com `isFocusable`/`isFocusableInTouchMode` explícitos e, ao ganhar foco, `InputMethodManager.showSoftInput(campo, SHOW_IMPLICIT)`. O teclado **não** abre ao entrar na seção — só ao tocar no campo. A guarda também beneficia os demais campos dentro do dropdown (localizar/substituir, busca do dicionário), sem mudar seu comportamento fora disso.
- Sem teste em dispositivo nesta sessão (foco/teclado é comportamento de aparelho — passo a passo do teste do dono no relatório da sessão).

### Bugfix — popup de acentos por cima da tecla ao segurar (pedido do dono)
- **Causa (evidência):** a faixa é `PopupWindow` em janela separada (não clipa por `clipChildren` de ancestrais), mas: (1) não desabilitava `isClippingEnabled` (o popup flutuante do mesmo arquivo desabilita, ~linha 1050) — o sistema pode clipar à janela do IME; (2) ancoragem por `showAsDropDown(..., Gravity.CENTER_HORIZONTAL)` sem clamp manual — teclas das pontas (Q/P, A/M) podiam estourar as bordas; (3) itens com `minWidth` 42dp + padding 20dp ≈ 62dp cada × 8 alternativas ≈ 500dp > telas típicas — medição capava a largura e os itens finais ficavam clipados fora do popup. Fundo ilegível não era a causa (fundo branco/#202127 por tema já existia).
- **Correção (mesmo padrão do popup flutuante):** `isClippingEnabled=false`, posicionamento manual via `showAtLocation` com X clampado por `WorkshopGesturePolicy.clampPopupX` (centralizado na tecla, preso às bordas da tela) e Y logo acima da tecla; largura por item adaptativa (`alternativeItemWidthDp`, 34–62dp) p/ a faixa inteira caber. Tempo (430ms), seleção por deslize, dismiss ao soltar/novo popup e mapa de alternativas intocados.
- **Testes:** `clampPopupX` e `alternativeItemWidthDp` em `tests/WorkshopGesturePolicyTest.kt`.
- Sem validação em dispositivo (segurar A na fileira do meio e Q na de cima conferem no aparelho).

### Expansão 8 direções — integração no serviço
- Campo renomeado p/ `gestureShortcutOverrides` (8 slots = direções). Carga única `loadGestureShortcutOverrides` nos dois pontos (onCreate + reload): lê v2 (`workshop_gesture_shortcuts_v1`) **e** v1 (`workshop_corner_shortcuts_v1`), migra cantos p/ direções 7/1/5/3, v2 vence por direção; havendo legado, grava o v2 com `commit()` e só então apaga a chave antiga.
- Execução uniforme: gesto via `resolveGestureValue` (override **verbatim** — sem maiusculização; default mantém a caixa do Shift), desenho via `effectiveGlyphs`, long-press via `effectiveGestureAlternatives`.
- Editor renomeado visivelmente p/ **“Atalhos das teclas”**, 8 campos com setas (↑↗→↘↓↙←↖), dica = default da direção. Salvar/restaurar (tecla e todos) persistem com `commit()` síncrono: Toast de sucesso só após escrita confirmada; em falha, reverte em memória (padrão dos favoritos).
- Sem validação em dispositivo (editor com 8 campos, gesto verbatim e migração de quem já tinha cantos — conferem no aparelho do dono).

### Edição do Tipo 1 — lista do long-press por letra
- **Onde:** Oficina → Gestos e interação → subseção **“Ao segurar a tecla”** (logo após os 8 campos de direção, mesmo seletor A–Z): lista atual como linhas com ✕ para remover (máx. 12 itens), campo + **Adicionar** (máx. 6 caracteres), **Restaurar acentos desta tecla**. Remover/adicionar materializa a lista exibida (default+direções, se ainda não havia custom); esvaziar por completo salva como “sem edição” e volta ao default.
- **Persistência:** chave nova `workshop_longpress_alternatives_v1`, codec manual com prefixo de tamanho da chave (`"<tam>|<tecla>|<índice>|<texto>"` — suporta texto/tecla com `|`), carga em `onCreate` + `reloadWorkshopPreferences` (clear nos dois), gravação com `commit()` e reversão em memória em caso de falha (padrão dos favoritos).
- **Precedência (`longPressAlternativesFor` no engine):** lista customizada presente vence **inteira** (verbatim, na ordem salva — sem a substituição de diagonal, editores independentes); sem custom, vale o default do mapa com as direções customizadas. Caixa: item custom de uma única letra minúscula em tecla maiúscula recebe uppercase; demais itens verbatim. Desenho e gesto não mudam com este item.
- **Testes:** codec (ordem, `|` no texto e na chave, corrompidas), precedência (custom vence tudo; vazio/ausente volta ao default com diagonal), regra de caixa. Tipologia dos dois acessos: segurar = acentos/lista por cima (popup corrigido no item 13); deslizar = direção com glifo desenhado — mesma fonte de mapa, sem tabela paralela.
- Sem validação em dispositivo (editar/remover/adicionar na seção, popup com a lista salva e restauração — conferem no aparelho).

### Dígitos/símbolos nas 8 direções — substrato
- **Mapa default no engine** (mesma fonte p/ gesto, desenho e long-press): dígitos `0-9` com ↑ = símbolo shiftado clássico (`! @ # $ % ^ & * ( )`), ↗ = sobrescrito, ↘/↓ = fração/ordinal onde comum (`½ ⅓ ¼ ⅙ ⅛ ª ° º ¢`); pontuação com conjunto que já existia no long-press (`. , ? !` — o mapa direcional é esse mesmo conjunto, sem tabela paralela; as listas inline do serviço foram removidas); símbolos das camadas 1/3/4 de um caractere com 1-3 direções úteis (↑ variante da família; →/← vizinhos da mesma fileira do catálogo). Slots vazios (`""`) são tratados como “sem default” em gesto/desenho/long-press. **Excluídos conscientemente:** teclas de acesso/comando (`ESPAÇO ⌫ ↵ ⇧/⇪/SHIFT ?123 123 1234 !?# ABC =\< 🌐 😀 áé`) — navegação, não inserção; desenhar nelas mentiria. Camada 2 (acentos) fora do mapa por ora.
- **Gesto generalizado:** coleta de caminho e resolução direcional agora valem p/ qualquer tecla de **um caractere** em qualquer camada (antes só letras da camada 0); sem alternativa na direção → tap normal intacto. Swipe typing continua só letras da camada 0. Long-press é agendado p/ tecla com mapa ou com override (direção ou Tipo 1), mantidos 430ms e seleção por deslize; para dígitos/símbolos a lista vem do mesmo `longPressAlternativesFor`.
- **Codec v2 da tecla `|`:** formato novo com prefixo de tamanho (`"<tam>|<tecla>|<dir>|<texto>"`, suporta a tecla `|` e texto com `|`); decoder aceita também o formato clássico já gravado (fallback) — migração transparente.
- **Testes:** mapa de dígito consistente gesto×desenho×long-press (amostra `1` e todos `0-9`), símbolos `. , ? !` com o conjunto único, override vencendo em dígito/símbolo, acesso sem gesto/desenho, codec com `|` e legado clássico. Testes antigos que assumiam `7` sem mapa foram atualizados p/ `á`.
- Sem validação em dispositivo (glifos em 8 posições na fileira numérica, gesto curto em dígito sem atrapalhar o tap, long-press nas teclas novas — conferem no aparelho).

### Dígitos/símbolos — seletor do editor expandido
- Seletor da subseção “Atalhos das teclas” agora inclui, além de A–Z: dígitos `0-9` e os símbolos únicos de um caractere gerados dos catálogos existentes (`KeyboardSymbolLayoutCatalog` camadas 1/3/4 + camada 0 via `KeyboardLayoutRowsCatalog.defaults`), excluindo teclas de acesso — sem lista fixa no código. A seção “Ao segurar a tecla” (Tipo 1) usa a mesma tecla selecionada, então editar a lista do long-press também vale p/ dígito/símbolo selecionado (codec já era genérico por caractere, com prefixo de tamanho p/ a tecla `|`).
- Persistência inalterada: mesmos formatos v2 (`workshop_gesture_shortcuts_v1`, agora com prefixo de tamanho e leitura do formato clássico) e Tipo 1 (`workshop_longpress_alternatives_v1`); migração v1→v2 dos cantos intacta.
- Sem validação em dispositivo (rolar o seletor até dígitos/símbolos, editar e ver glifo/gesto/long-press — conferem no aparelho).

### Bugfix 2 — teclado não abre nos campos de atalhos (print do dono)
- **Causa confirmada pelo print + código:** o cursor aparecia (o `EditText` interno ganhava foco e a guarda de `onStartInputView` funcionava), mas o `dropdownPanel` ocupa a própria janela do IME e a página longa da Oficina expande essa janela até quase a tela toda (print) — as fileiras de teclas ficam fora da área visível. `showSoftInput` sobre uma view cuja janela já é o IME não tem o que mostrar: o problema passou a ser layout/altura/visibilidade, não só foco. Por isso a correção anterior (guarda + showSoftInput) não bastou no aparelho.
- **Correção (padrão comprovado dos diálogos do serviço):** a digitação saiu do painel do IME para um **`AlertDialog` de janela separada** (“Editar atalhos de `<tecla>`”, aberto pelo botão na seção Atalhos das teclas), hospedando os 8 campos de direção e o campo “Novo item ao segurar” do Tipo 1 — como nos diálogos de renomear, que funcionam. O miolo (seletor, listas com remover, salvar/restaurar, persistência `workshop_gesture_shortcuts_v1`/`workshop_longpress_alternatives_v1`, precedências) não mudou; salvar no diálogo usa o mesmo `commit()`+reversão. A seção inline mantém seletor, botão Editar, restaurar (tecla/todos) e a lista do Tipo 1 somente-leitura com remover. A guarda de editor interno de `onStartInputView` permanece (beneficia os demais campos inline).
- Sem validação em dispositivo nesta sessão (no aparelho: tocar Editar, tocar num campo, teclado sobe e digita). CI do commit `23f0475` falhou na compilação (`getChildAt` em `View` no rótulo do botão Editar; run 49695493016) — correção de cast p/ `ViewGroup` segue junto do commit do item 18.

### Bugfix — barra de acentos ao segurar não aparece (relato do dono, após f645624)
- **Causa confirmada no diff de `f645624`:** antes, `showAsDropDown(anchor, 0, -anchor.height-dp(54), CENTER_HORIZONTAL)` (funcionava no aparelho). Depois, `showAtLocation(anchor, TOP|START, x, y)` com **coordenadas de tela** (`getLocationOnScreen`) — mas o `showAtLocation` espera coordenadas **relativas à janela** do token (o popup flutuante funciona porque subtrai a origem do root). Com o token da própria janela do IME (que ocupa só o rodapé da tela), a Y de tela colocava o popup abaixo da área visível: nascia invisível. Hipóteses alternativas refutadas: lista não está vazia (mapa tem as vogais nas duas caixas — teste novo `longPressPopupHasAccentsForVowelsInBothCases`), agendamento/seleção/dismiss intocados.
- **Correção:** volta ao `showAsDropDown` ancorado na tecla, mantendo os ganhos do item ② — `isClippingEnabled=false`, clamp horizontal via offsets calculados de `clampPopupX` (centralizado, preso às bordas em Q/P/A/M) e largura adaptativa 34–62dp por item. Só muda o mecanismo de mostrar.
- Sem validação em dispositivo (segurar A/Q e deslizar até Á/À conferem no aparelho).

### Faixa expandida estilo Word (blueprint do dono + WORD-VISUAL do designer-ui)
- **Só no expandido:** `openWordRibbonCategory` ganha ramo `ribbonExpanded` → `renderExpandedRibbonPage()`; compacta (tiles) intocada. Grupos refatorados p/ `ribbonGroupsForCategory` (mesma lógica/dedup), fundidos por aba só na exibição — ids internos e chaves `tool:{grupo}:{rótulo}` intactos.
- **Topo:** aba atual em azul do tema (#2563EB claro/#7DD3FC escuro, AA da spec) abrindo menu vertical das 6 abas reais (sem Desenhar/Layout/Exibir/lâmpada), ↶/↷ sempre habilitados (sem readback), slot END único por modo (⌄ Recolher na Faixa / ✕ Fechar nos painéis), alturas de 48dp só no expandido.
- **Página Inicial:** linha fonte (estilo Unicode ativo ou “Padrão do sistema” — DV-01, toca abre `showRibbonPickerPanel("fontes")`) + tamanho (último escolhido em `ribbon_last_size_pt_v1`, default 12, gravado em `applyRichTextSize` — DV-02; desabilitado-com-motivo sem host rico); fileira N/I/S/tachado 20sp pintada só por `activeInlineStyles` (DV-06); Realce/Cor da Fonte/Limpar Formatação com handlers atuais; **uma** linha “Marcadores e numeração ›” (DV-03); segmentados recuo 2 células e alinhamento 3 células **sem** célula justificar nem pré-marcada (DV-04/06); Formatação de Parágrafo e Estilos (Títulos de parágrafo + Títulos e código — DV-07) em subpainéis; Localizar direto; grupos restantes como linhas (nada some, ≤2 toques). Família nativa e espaçamento desabilitados-com-motivo só sem host rico; demais sempre habilitados.
- **Demais abas:** lista de grupos → subpainel com voltar no topo (retorna à mesma aba, Faixa não fecha); toda ação passa pela guarda `replacedDropdownContent` existente.
- **Testes:** mapeamento de abas em `tests/KeyboardLayoutRowsCatalogTest.kt` (6 rótulos na ordem, fusões, sem abas fictícias).
- Sem validação em dispositivo (checklist visual §12 da spec — claro/escuro, subpainéis, segmentados, fonte/tamanho, toggles — pendente do dono).

### Revisão geral Parte 1 — paridade e “trava e sai”
- **Auditoria:** mesma fonte de comandos nas 3 superfícies (catálogo `toolbarCatalogCategories` na barra e no “/”; `getTabs`+catálogo na Faixa, via `ribbonGroupsForCategory`) — handlers são os mesmos lambdas. Divergências reais encontradas só nos **retornos** de painel e num fallback morto:
  1. Seletores de cor/fonte/tamanho escondiam o `dropdownPanel` (`View.GONE`) ao concluir — no expandido isso deixava a janela em branco (Faixa “fechada” sem recolher). **Corrigido:** ponto único `dismissPanelOrReturnToExpandedRibbon()` (expandido → reabre a aba atual; compacto → `GONE` como hoje) aplicado nos 7 pontos (cores, fonte, tamanho, fechar dos dois seletores).
  2. Fechar de Localizar/substituir e de Editar chamava `closeDropdown()` — no expandido escondia o painel mantendo estado expandido inconsistente. **Corrigido:** ramo por modo nos dois Fechar (compacto intacto).
  3. `findItem`/`directRow` da Página Inicial: o fallback nunca era detectado (comparação de instância de lambda) — se o item não fosse encontrado, a linha ficava muda. **Corrigido:** `findItemOrNull` anulável + fallback explícito.
  4. Ações da lista Word sem proteção: exceção de handler derrubava o fluxo mudo. **Corrigido:** `runExpandedRibbonAction` com try/catch → Toast com motivo; B/I/U/S passou pelo mesmo runner (re-render após toggle mantido pela guarda de substituição).
- Compacto e “/” não mudaram de comportamento (mesmos handlers; retorno de painel no compacto segue o `GONE`/`closeDropdown` atual).
- Sem validação em dispositivo (tocar cada botão nas 3 superfícies comparando — checklist do dono). O commit `425f612` falhou na compilação (run 49708792164: newline fundido acidental no `closeDropdown`); correção de sintaxe segue no commit da Parte 2.

### Revisão geral Parte 2 — tema padrão CinzaEscuro + polish (spec CINZA-ESCURO.md do designer-ui)
- **Preset novo `"CinzaEscuro"`** (rótulo “Cinza escuro” em Ajustes, primeiro da lista): `KeyboardThemeCatalog` ganha `Triple("#202226", "#2E3238", "#2563EB")` **antes** do `else` — o preset **Escuro não mudou um hex** (diff confere). Defaults trocados só nos 3 fallbacks de leitura (campo inicial, `onCreate`, reload: `"Claro"` → `"CinzaEscuro"`); tema salvo continua valendo — nenhuma escrita em `teclado_config` além do que já existia. `validThemes` do diagnóstico inclui o novo nome (só a lista; os dois pontos de **restaurar** para Claro — “Restaurar padrões” e diagnóstico — **não foram tocados**, DV pendente do supervisor conforme instrução).
- **Ramos pontuais do preset:** especial `#26292F` no `defaultBg`; texto `#F1F3F5` (Enter/⇪ branco puro); pressionada default `#3A4048` (Enter/⇪ `#1D4ED8`) via novo ramo do `StateListDrawable` — custom do usuário continua vencendo nos dois casos. Superfícies: sugestões (superfície `#202226`, chip `#2E3238`, accent com texto branco), barra compacta (`#202226`/`#2E3238`), header `#202226`, painel `#24272E`, painel de caracteres e funções da Faixa Word (`ink #F1F3F5`, `muted #A7AEBA`, desabilitado `#9AA3AF`, separadores `#363C44`) — sempre via ramos `CinzaEscuro`, demais temas intactos.
- **Polish P1–P6:** raio único em variável local `keyRadius` (dp6, sem subir p/ 8dp); elevação zero + `stateListAnimator=null` em todas as teclas (some a sombra de 1dp do Google); padding lateral do container 3→2dp; linhas desabilitadas da Faixa com `alpha = 1f` (contraste efetivo volta a AA); botões ↶/↷ do topo em `#2E3238` no preset.
- Sem validação em dispositivo (checklist de 2 instalações da spec: nova nasce cinza; tema salvo Claro/Escuro continua pixel a pixel).

### Polish F1 — barra compacta (BARRA-BONITA §1)
- Container 50→**56dp**, botões base 42→**48dp** (escala vertical da Oficina continua multiplicando; piso do botão 24→36dp). Compensação escolhida: **aceitar +6dp** total do IME (opção (a) da §6 da spec — sem cortar sugestões; a válvula continua sendo a escala vertical da Oficina).
- Superfície derivada de `palette.first` por tema (override do usuário intacto); hairline de topo via `GradientDrawable` cacheado (`toolbarSurfaceDrawable`, stroke 1dp do separador do tema) aplicado ao `toolsScroll` — sem View irmã dessincronizada.
- Botões sem caixa: `StateListDrawable` local (transparente → pill pressionado do tema; globais `<`, `+`, Faixa com accent-suave no estado normal), drawables compartilhados por chamada de render (2 cores + transparente). Hex `*` calculados por luminância WCAG: Google `#93C5FD` vs `#202124` = **8,93:1 ✓** (mantido); Azul `#0284C7` reprovava (4,36:1) → **`#0EA5E9`** = 6,44:1 vs `#0F172A` ✓ (escurece frente ao ativo); Roxo `#8B5CF6` reprovava (3,80:1 escuro / 4,23:1 branco) → **`#C4B5FD`** = 8,72:1 vs `#202124` ✓ (clareia no pressed — escurecer c/ texto legível não fecha nos dois textos; registrado).
- Ícone 20dp **com rótulo curto 11sp sempre visível** (mapa explícito + genérico por limpeza de emoji; `<`/`+` glifo-quadrado 48dp; `/` mudo ganha **“Comandos”** — DV-01 aplicado aguardando ratificação do supervisor). Larguras de botão com ícone pela fórmula da spec; ordem/handlers/personalização intactos.
- Divisor hairline 1×42dp **dentro da rolagem**, antes do grupo final visível (Faixa/Converter/Ajustes). Grupo fixo fora da rolagem (F1b) **não** implementado, conforme instrução.
- Sem validação em dispositivo (capturas claro/cinza/escuro + spot-check Google/Azul/Roxo e pill ao tocar — pendentes do dono). O commit `2857455` falhou na compilação (run 49716493852: parâmetro `background` de `addAction` sombreando a propriedade da view); correção (`this.background`) segue neste commit da F2.

### Polish F2 — cabeçalho da Faixa + cartão de fonte (BARRA-BONITA §2.2/§2.3)
- **Título da aba:** 15sp **BOLD** na cor do token por tema aplicada em `refreshDropdownHeaderTheme` (ponto único): Claro/Google `#2563EB`, demais `#7DD3FC` (nunca o azul do Word sobre escuro). Fora da Faixa volta a 13sp normal.
- **Células ↶/↷/recolher 48×48dp** só no modo Faixa (larguras/margens 0/52/104dp), fundo transparente com pill só no pressionado (cor por tema da §4); ao sair do modo, restaura o sólido original (`#292C33`/`#7F1D1D`, raio 11) — troca de fundo só na transição de modo (`ribbonHeaderPillApplied`), custo de painel.
- **Cartão fonte+tamanho:** container único raio 12dp preenchido `ribbonCell` do tema com stroke do separador, margens 12/6dp; chip “Aa” 32dp (accent-suave, 13sp bold, decorativo); nome DV-01 inalterado com ellipsize; pílula de tamanho 48dp (margens verticais 4dp, raio 10dp, 13sp) — habilitada = accent-suave, desabilitada = fundo da superfície + texto `#9AA3AF` no CinzaEscuro (alpha removido também aqui).
- Sem validação em dispositivo (capturas do topo/cartão claro+escuro — pendentes do dono).

### Polish F3 — linhas e segmentados da Faixa (BARRA-BONITA §2.4/§2.5)
- **B/I/U/tachado:** cápsula única raio 12dp (container 54dp, padding interno 3dp → células de toque de 48dp), preenchimento `ribbonCell` do tema; célula ativa = accent sólido (raio 9dp) **somente** com `activeInlineStyles` (nunca `activeFormatButton`), pressionada inativa = pressedSoft da spec, pressionada-ativa = accent escurecido por tema (hex `*` calculados na F1). Glifos 20sp N/I/S/S com flags atuais.
- **Linhas de menu:** chip de ícone 32dp (raio 9dp, `ribbonCell`) com desenho/glifo de 20dp tintado em ink, gap de 10dp até o rótulo 15sp, chevron muted; pressionado sutil via `InsetDrawable` lateral 6dp (não come a altura de toque 52/60dp), só em linha habilitada com ação; parâmetro `titleBold` novo (default false) usado na linha voltar do subpainel.
- **Segmentados recuo/alinhamento:** container preenchido `ribbonCell` raio 12dp, células com pressionado inset 3dp — **sem pré-marca** (sem readback; feedback só efêmero no toque).
- **Separadores:** `ribbonSeparator` com `startMarginDp` (default 12dp); separadores de itens do subpainel a **54dp** (sob o rótulo, além do chip).
- Helpers de cor por tema (`ribbonCellColor`/`ribbonAccentColor`/`ribbonAccentTextColor`/`ribbonAccentPressedColor`/`ribbonPressedSoftColor`) no padrão pontual da spec, sem refactor de tokens.
- Sem validação em dispositivo (capturas: B/I/U ligados, segmentados sem marca, submenu com separadores a 54dp, desabilitado legível — pendentes do dono).

### PROFISSIONAL P0 — tokens/escala + elevações/ráios de containers
- Objetos `VisualSpacing` (grade 4dp), `VisualRadius` (KEY/CHIP 8, PANEL 12, PILL 24) e `VisualType` (`mediumTypeface`/`semiboldTypeface` via `Typeface.create` API28+ com fallback bold) no topo do `SuperKeyboardService.kt`; helper único `stateListBg(normal, pressed, radius, inset)` (pressionado + focado com stroke accent 2dp onde focável) junto ao `dp()`.
- Elevações unificadas em **2dp** (menus flutuantes, seletor, painel, popups de alternativas/seleção) — teclado/barra/linhas seguem 0.
- Raios de containers principais → `R_PANEL` (12dp): `dpHead`, menus de categoria/opções/picker.
- Espaçamentos da grade nos literais mapeados: container de teclas laterais/baixo p/ S1/S2 (topo mantido em 6dp — **divergência registrada**: a tabela pede 8dp, mas a altura do IME está congelada no +6dp já aceito; topo 8dp cresceria +2dp sem compensação aprovada), `dropdownPanel` 8/4, grid da Faixa 4, linhas da Faixa verticais 6→8dp.
- Sem validação em dispositivo (sombra suave 2dp e respiros conferem nas capturas do dono). CI do commit `2ef9281` falhou na compilação (run 49721961381: sobrecarga inexistente de `Typeface.create` com peso) — correção (`"sans-serif"` como nome da família) segue neste commit da P1.

### PROFISSIONAL P1 — teclado + glifos com clip (item 2 bloqueante do checklist)
- Tecla: raio único **8dp** (`VisualRadius.KEY`, normal e pressionada), `includeFontPadding=false`, gravity CENTER, letra principal **17sp medium** (escala do usuário multiplicando), rótulos de acesso **13sp medium** incluindo o Enter (sai do grupo de letra), glifos ⇧/⇪ em 17sp medium, camada 4 a **24sp**.
- Glifos de canto **nunca vazam**: `ShortcutKeyButton` ganha clip arredondado cacheado (`cornerClipPath` recalculado só em `onSizeChanged`, inset 2dp, raio KEY) aplicado antes de desenhar; posição clampada pela **medida do glifo** (`halfW`/`halfHeight` + S1 de respiro, mínimo S2 da borda) nos dois eixos; tamanho com piso de **8sp** e teto de 9sp; com `keyFontScale ≥ 170`, glifos centrais (0/4) caem para alpha 110.
- Sem validação em dispositivo (item 2 do checklist §7: fonte do sistema 1,3× segurando `A` — glifos dentro da caixa arredondada, conferível só no aparelho). CI do commit `ccc9bb3` falhou na compilação (run 49722207683: `Typeface.create(família, peso, itálico)` não existe no stub do SDK de compilação) — helpers passaram a aproximações seguras (`medium`→normal, `semibold`→bold via `Typeface.create(família, estilo)`), correção segue neste commit da P2.

### PROFISSIONAL P2 — barra + sugestões
- **Barra:** pill stadium **24dp** (token `VisualRadius.PILL`) nos drawables compartilhados; rótulo em **medium + tracking 0.02**; `labelColor` do CinzaEscuro = `#F1F3F5` (mesma tinta das teclas).
- **Sugestões integradas:** fim das pílulas-caixa — itens de texto transparentes de **14sp** (altura 42dp mantida, exceção declarada de altura congelada), padding horizontal S3 (12dp), **hairlines verticais 1×20dp** entre itens; correção confiante em **semibold + sublinhado na tinta principal** (accent como texto reprova AA nos dois temas — avaliado na spec); ⚠ semibold com glifo, matemática sem emoji (`= resultado`), escudo = caption “Campo protegido” 12sp muted sem caixa/emoji. Mesmos `Button`s/handlers — só fundo/texto/divisores mudaram.
- Sem validação em dispositivo (capturas da barra com pill stadium e da faixa de sugestões sem caixas — pendentes do dono). O commit `ccc9bb3` (P1) e o `1a5183b` (P2) compilaram após a troca dos helpers de peso para aproximações seguras (medium→normal, semibold→bold) — a sobrecarga com peso não existe no stub do SDK do CI; hierarquia de pesos preservada.

### PROFISSIONAL P3 — Faixa + iconografia mono única
- **Stroke proporcional** nos ícones: `1.6f` em unidades da grade de 24 dentro do `canvas.scale(bounds/24)` — peso óptico constante em qualquer tamanho (a fórmula literal da spec dobraria a escala; registrada como divergência justificada).
- **Desenhos novos na função existente:** `ai` vira sparkle de 4 pontas preenchido (Path); `ribbon` vira 3 linhas + chevron. **Copiados** remapeado `history`→`copy` no `iconKind` do catálogo (histórico continua relógio).
- **Emoji fora do chrome:** fallback de `ribbonRowIcon` sem glifo-emoji (marcador `•` dentro do chip), prefixo 🛠 fora dos títulos da Oficina, headings da Central sem emoji (“Biblioteca de emojis”, “Histórico local de textos”) e abas do painel de caracteres sem prefixo — rótulos de comando (ids/dedup) intactos. Emoji fica só como conteúdo (painel de caracteres) e nas teclas 😀/🌐.
- **Chip/raios:** chip de ícone com raio `R_CHIP` (8dp); inset de pressionado das linhas 6→4dp (S1); título da aba em **16sp semibold** (helper) no modo Faixa.
- Sem validação em dispositivo (capturas do topo/Página Inicial/submenu nos dois temas — pendentes do dono).

### PROFISSIONAL P4 — painéis/Oficina tokenizados (trava do editor respeitada)
- **Header padrão:** `dropdownTitle` em **16sp semibold** via helper no `refreshDropdownHeaderTheme` (ponto único); fechar vira **ghost** nos painéis (transparente, ✕ 16sp muted, pill de pressionado) — o quadrado vermelho sólido saiu do slot END fora da Faixa; na Faixa o pill já existia.
- **Editor de atalhos:** estrutura em `AlertDialog` separado **mantida** (trava do supervisor — inline full-screen e diálogo branco interrompido já provados no aparelho; nada de página inline). Só restyle: janela na superfície do tema (raio `R_PANEL`), campos com fundo tokenizado `ribbonCell` + stroke do separador, texto/hint nos tokens ink/muted, altura 48dp, padding horizontal S3; **Salvar** accent sólido com o par validado do tema, **Cancelar** ghost. Persistência/commit/reversão intactos.
- **Cartões da Oficina (`workshopButton`):** raio `R_PANEL`, preenchimento `ribbonCell`, hairline do separador, padding 16/12, margens S1, título **15sp semibold**, detalhe **12sp muted** do tema (sem cinzas crus).
- **Sliders de Gestos** tintados com o accent do tema (progresso + thumb); **chips A–Z** do seletor com célula do tema/raio `R_CHIP`, selecionado accent sólido com texto do par validado, 15sp semibold, altura 48dp.
- **Destrutivos:** os três “✕” sólidos (lista do Tipo 1, snippets e copiados da Central) viraram **“Remover” ghost** em texto vermelho do tema (13sp medium, 40dp, mín. 72dp, sólido destrutivo+branco ao pressionar) via helper único `styleDestructiveGhost`.
- Sem validação em dispositivo (capturas: editor refeito visualmente, Oficina/Gestos, fechar ghost — pendentes do dono; Issue #10 segue registrada).

### Nova leva (branch `feature/barra-faixa-atalhos-direto` a partir da main mergeada d0cd9b9)
#### Item 1 — Botão Faixa só seta + Converter dentro de Ajustes
- **Faixa:** caso especial documentado no `addAction` da barra — descrição `"Faixa"` vira glifo-quadrado **⌄ sem rótulo**, fundo transparente como os demais (pill só ao pressionar), `contentDescription` continua `"Faixa"`. O item fixo não tem `itemKey` de dimensões (personalização da Oficina não se aplica a ele além da visibilidade, que segue respeitada). Ação (`toggleRibbonExpanded`) idêntica.
- **Converter:** removido só do **conjunto default** de `toolbar_main_visible_actions_v1` (`ribbon/settings`); quem salvou o conjunto com `convert` continua vendo o botão. Nova entrada em Ajustes → MODO OFICINA: **“Conversor — Converter áudios, vídeos e imagens”**, mesmo `Intent` da barra. Converter segue alcançável pela Faixa (Inserir) e pelo “/”.
- Sem validação em dispositivo (barra sem Converter por padrão e Faixa só com a seta — conferem nas capturas do dono).

#### Item 2 — Editar atalhos direto no teclado
- **Popup do long-press:** último item **“✎ Editar”** (ação, constante `EDIT_POPUP_LABEL` no engine com decisão pura `isEditPopupIndex`): deslizar até ele e soltar — ou tocar nele — **não digita caractere**; abre o editor daquela tecla (`contentDescription` nos itens e seleção por deslize intocados, mecanismo `showAsDropDown` restaurado intacto).
- **Activity própria `ShortcutEditorActivity`** (em `KeyboardAuxiliaryActivities.kt`, arquivo já copiado; declarada no heredoc do manifesto do workflow): recebe a tecla por extra, mostra os 8 campos de direção (dica = default, máx. 6), a lista atual do Tipo 1 com remover e o campo “Novo item ao segurar”; Salvar grava as **mesmas chaves** (`workshop_gesture_shortcuts_v1`, `workshop_longpress_alternatives_v1`) com `commit()` síncrono + Toast honesto (falha reverte em memória), dispara o broadcast `ACTION_CONFIG_RESTORED` que o serviço já usa p/ recarregar desenho/gesto e fecha voltando ao campo. Restaurar desta tecla / todos (com confirmação) inclusos.
- **Oficina redirecionada:** o botão “Editar atalhos de X” da seção Atalhos das teclas abre a **mesma Activity** — o `AlertDialog` antigo (Issue #10) foi removido do caminho, então a issue passa a ser verificável de novo pelo aparelho nesse fluxo unificado.
- **Testes:** `isEditPopupIndex`/rótulo em `UnexpectedGestureEngineTest.kt` (1 caso novo). Activity/teclado são de dispositivo — não declarados validados.
- Sem validação em dispositivo (segurar A → deslizar até Editar → editor da tecla A → digitar com teclado visível → salvar → gesto/desenho refletem — checklist do dono).

### Comandos atribuíveis nas direções — Parte 1 (registro puro)
- **Derivação sem tabela paralela:** o registro em runtime será montado dos grupos atuais (`ribbonGroupsForCategory` por categoria interna); o ID estável é `categoria|grupo|rótulo` atual (`RibbonCommandCatalog.commandId` — usa a identidade que o item já tem, sem slug novo por rótulo).
- **Formato do valor:** sentinela `"\uE000cmd:" + id` dentro das strings já persistidas (nenhuma chave nova); `resolveShortcutValue` devolve selado `Texto`/`Comando` — texto comum com `cmd:` digitado nunca colide (sem o prefixo PUA). Os codecs atuais (prefixo de tamanho) aceitam o texto como está.
- **Glifo curto** (`shortGlyphFor`): B/I/S/S̶/A fixos p/ os nomeados; demais pelas iniciais do rótulo (máx. 2, caixa alta); vazio → `•`.
- **Testes:** round-trip sentinel, texto comum não vira comando, id desconhecido → fallback `•`, pares comando↔glifo fixados, ids distintos por grupo — em `tests/KeyboardLayoutRowsCatalogTest.kt`.
- Sem validação em dispositivo (execução/desenho/editor nas Partes 2-3 seguintes).

### Comandos atribuíveis — Partes 2+3 (execução + editor, um commit)
- **Registro em runtime sem tabela paralela:** `currentAssignableCommands()` deriva id→(rótulo, grupo, categoria, glifo, ação) de `ribbonGroupsForCategory` de todas as categorias internas (IDs `categoria|grupo|rótulo`); exclusões de navegação não entram porque os grupos já contêm só comandos reais. Não encontrado → Toast honesto; no editor o picker é regenerado do catálogo atual a cada abertura.
- **Desenho:** `effectiveGlyphs` passa por `displayGlyphForValue` no render (glifo curto pré-calculado uma vez por render — sem lookup no `onDraw`); texto livre segue como está.
- **Gesto:** valor resolvido sentinela executa pelo **mesmo runner protegido** da Faixa (`runExpandedRibbonAction`, try/catch + guarda de painel sobrescrito, sem re-render fora do expandido) e **não digita nada**; texto segue o caminho verbatim atual. Válido nas **8 direções** (cardinais inclusas — reforço do dono).
- **Popup:** item de direção/Tipo 1 com comando aparece com o **glifo curto** (não o sentinela) e executa ao soltar/tocar, na mesma branch de ação do item Editar; demais itens intocados.
- **Editor:** cada uma das 8 direções tem botão **“Comando…”** (rótulo do comando atual quando houver; digitar no campo limpa o comando daquela direção) abrindo seletor agrupado por aba/grupo com busca; “Novo item ao segurar” ganhou o mesmo **“Comando…”** (anexa o sentinela via `appendLongPressItem`); Salvar persiste sentinelas nas **mesmas chaves** (`workshop_gesture_shortcuts_v1`/`workshop_longpress_alternatives_v1`, codecs atuais aceitam o texto), restaurar apaga texto+comando dos mesmos slots. `contentDescription` nomeia direção e comando atual.
- **Testes:** cardinal ↑ com comando (resolução + codec + glifo) em `UnexpectedGestureEngineTest.kt`.
- Sem validação em dispositivo (deslizar p/ direção-comando executa cada tipo; glifo curto legível no canto — checklist do dono).

### Ctrl/Fn/Esc/Tab + `;` (pedido do dono, print do Unexpected)
- **Fileira inferior da camada 0** (`KeyboardLayoutRowsCatalog`): `[CTRL] [FN] [,|🌐] [ESPAÇO] [.] [↵]` — Ctrl/Fn ocupam os slots de `?123` e `😀/áé` com pesos de acesso 1,45 (adicionados a `accessKeys`/`specialKeys`, fora do editor de atalhos). As demais camadas não mudam (símbolos/CS2 seguem com `?123`/`ABC`/`!?#`). Com idioma ligado, o slot da vírgula continua `🌐` (divergência registrada: o print assume a configuração padrão sem tecla de idioma).
- **Ctrl:** toque central alterna armado (fundo accent + `contentDescription` “Ctrl ligado/desligado”); próximo toque em letra/dígito/símbolo com keycode envia o atalho com `META_CTRL_ON` (mesmo dispatch de key events) e desarma; Espaço/Enter/Shift ou tecla sem keycode desarma e executa normalmente. Cantos desenhados: `?123` inf. esquerdo (→ camada de símbolos) e `😀` inf. direito (→ painel de caracteres) por deslize ≥24dp na direção ou pelo long-press nomeado (“?123 Símbolos”/“😀 Emoji”); popup de texto nunca dispara do Ctrl como caractere, e o item Editar não aparece nele.
- **Fn:** toque alterna armado (mutuamente exclusivo com Ctrl); Fn+`Q` → `KEYCODE_ESCAPE`, Fn+`A` → `KEYCODE_TAB`; qualquer outra tecla desarma e executa normal (nada inventado). `áé` vira glifo no canto superior direito do Fn (com deslize/long-press “áé Acentos” → camada 2) **quando `showAccentKey` está ligado** — Fn fica sempre presente nos dois ramos.
- **Esc/Tab físicos:** não desenhados por cima de Q/A (preserva os glifos direcionais atuais aprovados) — Esc/Tab existem só como Fn+Q/Fn+A, documentado.
- **Shift:** intocado (⇧ terceira fileira, mesmo handler).
- **`;`:** realocado no mapa da vírgula p/ o canto inferior direito (direção 3) — glifo desenhado e gesto inserem `;`; long-press da vírgula mostra o mesmo conjunto do mapa (fonte única); a tecla `;` das camadas de símbolos não mudou nem perdeu atalhos.
- **Testes:** estrutura da fileira inferior (com/sem idioma), `fnKeyCodeFor`/`ctrlKeyCodeFor`, `directionOf` e `;` no canto da vírgula.
- Sem validação em dispositivo (Ctrl+tecla em app/terminal, Fn+Q→Esc/Fn+A→Tab com efeito visível, deslize p/ cantos do Ctrl, `;` pelo canto da vírgula, áé pelo canto do Fn — conferem no aparelho). CI do commit `920d688` falhou em 2 testes (expectativa da fileira da camada 0 ainda com `?123` físico; alvos de paleta sem CTRL/FN) — correções de teste/catálogo seguem neste commit das setas.

### Setas de cursor na tecla Espaço (complemento do dono)
- **Gesto:** conversão pura `WorkshopGesturePolicy.cursorSteps(segmento, restos, stepPx)` — eixo dominante por trecho, resto acumulado por eixo preservado entre eventos, máx. 8 passos/evento, mesmo `cursor_step_dp` configurável do horizontal atual. Vertical novo: ↑=`DPAD_UP`, ↓=`DPAD_DOWN`; horizontal preservado (`DPAD_LEFT/RIGHT`). Qualquer passo nos 4 eixos marca consumo — soltar **não** digita espaço; toque curto continua digitando espaço (com autocorreção/ponto-duplo atuais). Apps single-line podem ignorar ↑/↓ (comportamento do destino).
- **Desenho:** glifos `← → ↑ ↓` nas bordas da tecla Espaço **padrão** (layout salvo/customizado mantém o desenho anterior), no clip/estilo dos glifos de canto; em tecla estreita (<90dp) ↑/↓ são suprimidos em vez de espremer sobre o rótulo.
- **Editor:** setas fixas — tecla de acesso fora do substrato editável, como Ctrl/Fn (nenhum slot novo).
- **Testes:** abaixo do limiar, horizontal puro (regressão), vertical simétrico ↑/↓, diagonal pelo eixo dominante e resto acumulado entre eventos, em `WorkshopGesturePolicyTest.kt`.
- Sem validação em dispositivo (arrastar p/ cima/baixo em campo multilinha move de linha; horizontal sem regressão; glifos sem sobrepor “Espaço” com fonte do sistema grande — conferem no aparelho).

### Fix Salvar da Activity — base da adição é a lista editada (ressalva do supervisor)
- **Bug:** com lista customizada já salva, “Novo item ao segurar” anexava sobre a lista **salva** (`longPressOverrides[key]`), ressuscitando itens removidos na sessão (remover `a` + adicionar `c` salvava `[a,b,c]`).
- **Correção:** montagem extraída p/ `UnexpectedGestureEngine.appendLongPressItem(current, newItem)` (null ao atingir 12) e o Salvar da `ShortcutEditorActivity` passa **incondicionalmente** a base `workingLongPress` (a lista que os ✕ mutaram) — commit/reversão/Toast/broadcast intactos.
- **Teste:** caso novo em `UnexpectedGestureEngineTest.kt` cobrindo remover+adicionar sobre lista prévia (`[a,b]`→remover `a`→adicionar `c` = `[b,c]`) e o teto de 12.


