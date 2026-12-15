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
| 2 | P1 Enter na camada numérica (camada 4) | Concluído (CI a registrar no próximo checkpoint) | `KeyboardSymbolLayoutCatalog.kt:31`; `tests/KeyboardLayoutRowsCatalogTest.kt:68-86` | pendente (commit deste item) | pendente | pendente |
| 3 | P1 Favoritos de emoji persistem | A iniciar | - | - | - | - |
| 4 | P1 ✕ do cabeçalho confirma descarte do Editor | A iniciar | - | - | - | - |
| 5 | P1 Faixa não sobrescreve painel aberto pelo tile | A iniciar | - | - | - | - |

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

