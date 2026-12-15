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
| 6 | Padronizar tamanhos do teclado | Concluído (CI a registrar no próximo checkpoint) | `KeyboardKeyCatalog.kt:9-41`; `SuperKeyboardService.kt:1292,1306,1351-1357,5403,5419,5929,6174`; `tests/KeyboardLayoutRowsCatalogTest.kt:127-173` | pendente (commit desta parte) | pendente | pendente |
| 7 | Auditar/corrigir atalhos Unexpected (gestos, long-press, defaults) | A iniciar | - | - | - | - |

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


