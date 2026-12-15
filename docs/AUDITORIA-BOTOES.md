# AUDITORIA DE BOTÕES DO TECLADO (Resumo)

> Matriz completa produzida pela sessão debugger em 2026-12-15; este arquivo é o resumo persistido no repo. Validação em dispositivo pendente.

## 1. Digitação Padrão e Ações Básicas
- **Letras, Shift / Caps Lock, Apagar (pressão rápida + segurar 420ms/85ms), Barra de Espaço, Enter**:
  - Enter gerenciado conforme `EditorInfo` em `handleEnterKey` (`SuperKeyboardService.kt:2605-2615`).
  - Troca de camadas: `?123` -> camada 1, `1234` -> camada 4, `!?#`, `ABC`, `=<`.
  - Sugestões e atalho de Copiados.
  - **Status**: Handlers reais no código = OK em código, pendente teste em dispositivo físico.

## 2. P0 — Cardinalidade do layout customizado (Oficina × teclado real)
- `loadCustomKeyRows` (`SuperKeyboardService.kt:5221-5240`) exige contagem exata de teclas do layout default (`~5230-5232`), descartando silenciosamente layout salvo pelo Editor que tenha chaves inseridas, duplicadas ou removidas (`5579-5685`), mesmo que a ação Aplicar (`6170-6202`) exiba Toast de sucesso incondicional.
- O diagnóstico (`5085-5091`) não detecta essa divergência de cardinalidade.
- **Ação**: Aceitar layouts salvos pelo Editor com cardinalidade variável, usando fallback apenas para JSON corrompido/ilegível e mantendo retrocompatibilidade com layouts legados.

## 3. P1 — Comportamentos Prioritários
- **Faixa de Palavras / Ribbon**: Tiles da Faixa executam a ação e reabrem incondicionalmente a categoria (`7532-7535: action(); openWordRibbonCategory(categoryId)`), sobrescrevendo painéis abertos pela ação (IA, Copiados, Fontes).
  - *Correção*: Reabrir a categoria apenas se a ação não substituiu o conteúdo/título do painel dropdown.
- **✕ do cabeçalho**: Botão fechar (`486-497`) invoca `closeDropdown` (`8203-8211`), que limpa alterações pendentes sem confirmação; em contrapartida, o botão "Voltar às configurações" do Editor (`5458-5480`) pede confirmação quando há pendências.
  - *Correção*: Alinhar o ✕ ao fluxo de confirmação de descarte do Editor quando houver pendências ativas.
- **Favoritos de emoji**: Lista `favoriteCharacters` mantida apenas em memória (`~223`; toggle `1818-1822` exibe Toast de sucesso mas não persiste em `SharedPreferences`; aba Favoritos `1622-1625` lê apenas a memória).
  - *Correção*: Persistir na nova chave `favorite_characters_v1` em `teclado_config`, recarregando no `onCreate`/refresh.
- **Camada numérica 4 sem Enter**: Catálogo (`KeyboardSymbolLayoutCatalog.kt:27-32`) não inclui a tecla `↵` na camada 4 (apenas `÷ ABC , !?# 0 = . SHIFT`), embora `enterActionDisplay` (`~1249`) preveja suporte.
  - *Correção*: Substituir a tecla SHIFT (desnecessária na camada puramente numérica) pela tecla `↵`, roteando para `handleEnterKey`.
- **Globo 🌐**: Não cicla idioma interno do teclado (`2071-2074`), disparando apenas o seletor do sistema.
- **Botões ricos fora de host rico**: Família tipográfica (`8462-8470`), tamanho (`8506-8514`) e espaçamento (`8498-8504`) apenas mostram Toast quando fora de host compatível.
- **Fontes TTF**: Apenas visualização prévia (`9097-9104`), sem aplicação direta no pipeline de digitação.
- **GIFs**: Inserção (`1709-1749`) não envia dados ao host.
- **Backup de clipboard**: Sem checksum, incompatível com importação de arquivo e sem incluir Copiados/IA/uso.

## 4. P2 e Código Latente / Sem Uso na UI
- `ctxBar` (`1129-1143`) e `tabsBar` (`7562-7567`).
- `createVectorPreview` sem chamadores ativos.
- Funções de Undo/Redo na Oficina sem controles de UI expostos ao usuário.
