# PLANO ÚNICO DE MELHORIAS — Teclado Barra Pro ficar profissional

> Planejador de produto (dono do problema/valor). Consolidação única, 2026-12-16.
> Repo lido, **não editado**: `C:\Users\ferna\teclado`, branch `feature/botoes-reais-oficina`, HEAD `9580821`, PR #9 draft sem merge (merge gated pelo teste do dono no aparelho).
> Fontes lidas: `README.md`; `docs/REGISTRO-PENDENCIAS.md` (PE-01..24); `docs/AUDITORIA-BOTOES.md`; `memoria/FILA_EXECUCAO.md`; `memoria/PROGRESSO-ENGENHEIRO.md`; issues #10 (editor de atalhos não abre) e #11 (umbrella Ajustes/Oficina) via cópias temporárias `issue-bug-editar-atalhos.md` / `issue-revisao-oficina.md`; comentários do PR #9 (`pr-wave1-body.md`, `pr-fila-atalhos-comment.md`, `pr-fixes-aparelho-comment.md`, `pr-revisao-geral-comment.md`, `pr-polish-barra-comment.md`, `pr-sistema-profissional-comment.md`, `pr-wave3-cantos-comment.md`); `teclado-arquiteto2/docs/PLANO-REFATORACAO.md`; `teclado-testes/docs/PLANO-DE-TESTES.md` (TP-005); `teclado-ux/docs/ORGANIZACAO-FACIL-USO.md`; `teclado-ui/docs/{PROFISSIONAL,SISTEMA-VISUAL,CINZA-ESCURO,BARRA-BONITA,WORD-VISUAL}.md`; `teclado-comparador/docs/BENCHMARK-GBOARD.md`; `teclado-perf/docs/AUDITORIA-DESEMPENHO.md`; checagens pontuais no código atual (`KeyboardCharacterCatalog.kt`, `SuperKeyboardService.kt:2954-2964`, `:5968`, `UnexpectedGestureEngine.kt:30-31`).
> **Lacuna declarada (não inventada):** os arquivos `teclado-acessibilidade/`, `teclado-seguranca/`, `teclado-pesquisa/` **não foram encontrados** nesta cópia temporária. Os itens dessas frentes abaixo vêm (a) da citação dentro de `SISTEMA-VISUAL.md:6` (performClick centralizado anti-duplo, `contentDescription` incompleto), (b) do resumo repassado pelo orquestrador (clipboard opt-in pré-API 33, centralizar checagem de campo sensível, excluir `api_key_enc` do backup; docs oficiais IME: `commitContent`, `performClick`, `EXTRA_IS_SENSITIVE`) e (c) de conferência no código. Onde a fonte é indireta, está marcado.
> **Já entregue e aceito — NÃO re-listado como pendente:** wave1 (P0 cardinalidade, Enter camada 4, favoritos persistidos, ✕ confirma, Faixa não sobrescreve), tamanhos padronizados, atalhos 8 direções + glifos desenhados + editor 8 direções (migração v1→v2) + Tipo 1 editável + dígitos/símbolos 8 direções, fixes de aparelho (diálogo no editor — mas #10 aberta; popup restaurado), Faixa Word DV-01..08, paridade barra×Faixa (retorno unificado + runner try/catch), CinzaEscuro padrão novo com salvo preservado, BARRA-BONITA F1–F3, sistema visual PROFISSIONAL P0–P4. Suíte: **124 testes unitários verdes**, CI verde no HEAD.

---

## 0. O que significa "profissional" (checklist de saída — tudo observável)

O produto só é chamado de profissional quando **todos** os itens abaixo estiverem provados (aparelho ou CI, nunca "compila, então funciona" — `README.md:48`):

- [ ] **Aparelho:** M0 verde (checklist consolidado TP-005 + visual profissional) e decisão de merge do PR #9 registrada; digitação básica (letra, apagar, espaço, Enter por `EditorInfo`, camadas 0–4, seleção) funciona em ≥2 apps; preferências persistem após fechar/reabrir; digitação offline sem internet (`README.md:41-48`).
- [ ] **Nenhum botão mente:** todo controle visível ou executa ação real, ou diz por que não pode (motivo + próximo passo); nenhum clique silencioso, nenhum Toast de sucesso sem escrita confirmada.
- [ ] **Ajustes/Oficina previsíveis:** mudar e Cancelar = nada muda; Aplicar = muda e persiste; prévia = teclado real (incluindo glifos de canto); destrutivos sempre confirmam.
- [ ] **Acessibilidade:** toda tecla acionável por TalkBack sem duplicar ação; alvos ≥48dp (exceções escritas, não omitidas).
- [ ] **Desempenho medido:** abertura, troca de camada e galeria de 100 fontes medidas no aparelho com protocolo registrado (número antes/depois) — sem número inventado.
- [ ] **Privacidade:** campo sensível não alimenta sugestão/aprendizado/IA/clipboard; clipboard pré-API 33 é opt-in; backup nunca leva chave de IA.
- [ ] **Repo/build:** projeto Gradle real versionado (sem gerar projeto no CI), workflow curto, 124+ testes verdes, nenhuma chave `teclado_config` renomeada.
- [ ] **Release:** APK assinado com chave persistente do dono, instalável por cima da anterior dela, com changelog/versionamento.

**Fora desta definição (não-goals, ver §8):** paridade de ML/swipe com Gboard, loja/Play, reescrita.

### Como ler os itens

Cada item: **ID · título em PT simples · por que o usuário percebe · esforço P/M/G · dono sugerido (agente) · depende de · aceite observável**. Marcas: **[SEM APARELHO]** = só código/CI, pode andar já; **[COM O DONO]** = só no celular dele; **[OS DOIS]** = código agora, prova no aparelho.

### Ordem e paralelismo (resumo; detalhe no §7)

M0 é **portão** de tudo que é visual/de aparelho. M1 destrava o uso real (editor que não abre). M2 e M5 (parte CI) podem andar em paralelo controlado; M3 e M4 dependem de M0/M1. `SuperKeyboardService.kt` é o **gargalo único**: código que toca nele anda em **fila** (um dono por vez); testes, docs, specs e itens fora dele (backup activity, catálogos puros, Gradle) andam **em paralelo**.

---

## M0 — Validar no aparelho o estado atual + decidir o merge do PR #9  **[COM O DONO]**

> Portão de tudo que é visual/device. Sem M0 verde, qualquer item visual novo constrói sobre areia: já houve 2 correções "verdes no CI" que quebraram no aparelho (#10 e o popup por `showAtLocation`).

| ID | Item (PT simples) | Por que o usuário percebe | Esforço | Dono | Depende de | Aceite observável |
|---|---|---|---|---|---|---|
| MP-01 | **Roteiro único de teste do dono no celular (TP-005 consolidado)** | Hoje o teste está espalhado em 5 roteiros (TP-005 §5.1–5.5 + checklist visual profissional + paridade). Um roteiro só, na ordem, evita "testei metade" | P (montar) | `engenheiro-de-testes` | — | Documento único com passos numerados; dono marca ✅/❌ por passo sem caçar texto em vários arquivos |
| MP-02 | **Testar: layout salvo no Editor aparece no teclado real** (inserir/duplicar/remover + persistência + legado) | Era o P0: salvava e sumia em silêncio. Se voltar, nada da Oficina é confiável | P (teste) | Dono (executa) + `engenheiro-de-testes` (roteiro) | MP-01 | TP-005 §5.1 inteiro ✅ no aparelho |
| MP-03 | **Testar: Enter da camada 4 envia/busca** (campo de busca + campo de mensagem) | Tecla nova em lugar de SHIFT; se rotear errado, trava envio de mensagem | P | Dono | MP-01 | TP-005 §5.2 ✅: busca executa; mensagem segue o app; nada de maiúscula |
| MP-04 | **Testar: favoritos de emoji sobrevivem a fechar/reabrir** (incl. ❤️, ZWJ, 🇧🇷, ordem, desfavoritar sem ressuscitar) | Favorito sumindo = função que não existe para o usuário | P | Dono | MP-01 | TP-005 §5.3 ✅, mesma ordem, sem duplicar |
| MP-05 | **Testar: ✕ do Editor pede confirmação** (Continuar mantém; Descartar zera; sem pendência fecha direto; ✕ fora do Editor sem diálogo) | Descartar trabalho sem avisar é o defeito que destrói confiança | P | Dono | MP-01 | TP-005 §5.4 ✅ nos 7 passos |
| MP-06 | **Testar: Faixa não cobre painel** (tile textual mantém categoria; IA e Copiados ficam abertos; "Fechar" não ressuscita) | Painel piscando/fechando sozinho é o "trava e sai" relatado | P | Dono | MP-01 | TP-005 §5.5 ✅ |
| MP-07 | **Testar: paridade barra × Faixa Word × "/"** (mesmos comandos nas 3 superfícies, retorno de cada painel, sem janela em branco) | Dono relatou comandos que só funcionavam numa cópia | P | Dono | MP-01 | Checklist `pr-revisao-geral` ✅: nenhum "trava e sai" nas 3 superfícies |
| MP-08 | **Testar: tema padrão novo nasce CinzaEscuro; tema salvo continua intacto** (instalação nova × Claro salvo; contraste dos glifos) | Trocar o tema de quem já tinha salvo seria quebra de confiança | P | Dono | MP-01 | 2 instalações conferidas; salvo pixel a pixel igual |
| MP-09 | **Capturas visuais lado a lado (Claro × CinzaEscuro), item 2 bloqueante:** segurar "A" com fonte do sistema 1,3× — glifo **dentro** da caixa; pill da barra; sugestões sem caixas; Faixa/cartão de fonte; B/I/U ligados; editor sem janela branca; Oficina/Gestos; fechar ghost; 1 min de digitação sem engasgo | É a prova do "profissional" visual (P0–P4). Glifo vazando ou janela de sistema = reprova | P | Dono (captura) + `supervisor` (julgamento) | MP-01 | 10 capturas registradas; item 2 (glifo) aprovado **antes** de qualquer M2 visual |
| MP-10 | **Camadas/gestos no aparelho:** trocar camadas 0–4 rápido; gesto curto em dígito/símbolo (limiar 24dp × swipe 65dp); gesto devolve texto verbatim; migração v1→v2 com dados reais antigos | Atalho que dispara errado atrapalha mais que não ter atalho | P | Dono | MP-01 | Sem disparo falso no uso normal; layout/gestos antigos carregam sem perda |
| MP-11 | **Decisão de merge do PR #9** (merge, pedir ajustes, ou novos itens pré-merge) | Branch longa sem pousar vira risco de conflito e retrabalho | P | Dono + `gerente-de-versoes` | MP-02..MP-10 | Decisão registrada no PR; se merge: principal atualizada e CI verde nela |

**Aceite do marco M0:** MP-01..MP-10 executados com resultado anotado; falhas viram itens novos em M1/M2 (não viram "arruma depois" sem ID); MP-11 decidido.

---

## M1 — Bloqueantes de uso corrigidos no aparelho  **[OS DOIS]**

> Nada visual novo antes disto funcionar: são os defeitos que impedem **usar** o produto (issue #10) e os que o supervisor já marcou como ressalva. O caminho da #10 é **novo desenho com prova**, não repetir as duas soluções já quebradas no aparelho (inline na janela do IME; `AlertDialog` interrompido).

| ID | Item (PT simples) | Por que o usuário percebe | Esforço | Dono | Depende de | Aceite observável |
|---|---|---|---|---|---|---|
| MP-12 | **Editor de atalhos abre e digita (issue #10)** — desenhar caminho novo: provar janela/token corretos **ou** Activity dedicada comprovada. Proibido: inline full-screen (quebrou 1×) e diálogo que o framework interrompe (quebrou 1×) | Hoje: tocar "Editar atalhos de 'A'" → Toast "Não foi possível aplicar… O ajuste foi interrompido" e nada abre. Edição de atalhos inutilizável | G | `engenheiro-android` (código) + `gerente-de-contexto`/`debugger` (hipótese antes de codar) | M0 (MP-10 baseline) | **[COM O DONO]** Aceite integral da #10: abrir editor de ≥1 letra, 1 dígito, 1 símbolo; digitar nas 8 direções + "Novo item ao segurar"; salvar e ver glifo/gesto/long-press; restaurar com confirmação. **[SEM APARELHO]** fluxo toque→comando→janela mapeado com causa nomeada antes do código |
| MP-13 | **Todos os campos editáveis da Oficina/Ajustes abrem o teclado** (renomear comando/categoria/layout, busca do dicionário, localizar/substituir, novo item Tipo 1) — varredura completa, não só atalhos | Mesmo defeito da #10 pode morar em outros campos; cada campo morto é um beco | M | `engenheiro-android` | MP-12 (solução aprovada reaproveitada) | **[COM O DONO]** Tocar em cada campo → teclado sobe → digita → salvar persiste. [SEM APARELHO] inventário campo a campo com a via usada por cada um |
| MP-14 | **Hardening do foco do editor interno** (`clearFocus` ao fechar painel + pacote estrito, sem ramo solto/`null` permissivo) | Foco vazando faz teclado abrir/fechar na hora errada, sem explicação | P | `engenheiro-android` | MP-12 | **[SEM APARELHO]** regra única de "editor interno" (foco dentro do painel **e** pacote do nosso IME) sem caminho alternativo silencioso. **[COM O DONO]** abrir/fechar campos sem piscar nem perder o que foi digitado |
| MP-15 | **Popup de acentos com folga de borda em listas longas** — largura descontando padding/margem (hoje o último item vaza ~13dp numa tela de 360dp com 8 itens; listas de 12 são piores) | Item cortado na borda = letra errada inserida ou impossível de tocar | P | `engenheiro-android` | M0 | **[COM O DONO]** Segurar A (8 itens) e uma tecla com 12 itens nas pontas da tela: popup inteiro visível, nenhum item colado/cortado na borda. [SEM APARELHO] conta de largura = soma dos itens + paddings + margens |
| MP-16 | **Ressalvas-relâmpago do supervisor (lote pequeno, 1 commit por item):** (a) filtrar índice `<0` no decode de favoritos — conferido no código: `"-1\|😀"` hoje é aceito e ordena primeiro (`KeyboardCharacterCatalog.kt:26-38`); (b) snapshot da Faixa incluir `visibility` (fechou-por-ação hoje passa); (c) botões internos "Fechar" que descartam a sessão do Editor **confirmam** antes; (d) se `commit()` das direções falhar, **não** fechar o diálogo perdendo o digitado (ressalva dos fixes de aparelho) | Cada uma é pequena, mas cada uma é uma mentira silenciosa ou uma perda de trabalho | P (lote) | `engenheiro-android` + `engenheiro-de-testes` | M0 | **[SEM APARELHO]** testes: decode ignora `"<0\|…"`; snapshot com `visibility` trocada não reabre categoria. **[COM O DONO]** fechar por botão interno com pendência pede confirmação; falha de escrita mantém o diálogo aberto com o texto |

**Aceite do marco M1:** #10 fechada no aparelho (critérios da issue); MP-13..MP-16 verdes. Só então M2/M3/M4 mexem em `SuperKeyboardService.kt` de novo — com a fila do gargalo (§7).

---

## M2 — Ajustes e Oficina profissionais (desdobramento da issue #11, aceite por aba)  **[OS DOIS]**

> A #11 foi o registro que o dono mandou fazer "para arrumar depois". Aqui ela vira itens executáveis. Referência de desenho: auditoria UX da Oficina (transacional Aplicar/Cancelar) + `ORGANIZACAO-FACIL-USO.md` fatias A–G + PE-06..PE-20. Regra herdada: **rótulo novo nunca muda chave salva** (`tool:{grupo}:{rótulo}` alimenta personalização — mudar o título sem migração apaga a barra de quem customizou).

### M2a — Transacional: nada muda antes de Aplicar

| ID | Item | Por que percebe | Esforço | Dono | Depende de | Aceite |
|---|---|---|---|---|---|---|
| MP-17 | **Dimensões transacional** (sliders com estado temporário; **Aplicar** persiste, **Cancelar** volta aos valores anteriores; prévia reflete só a edição) | Hoje mexer no slider já muda o teclado: não dá para experimentar sem estragar | M | `engenheiro-android` | M1 | **[COM O DONO]** Mover slider → Cancelar → teclado igual ao anterior, nada persistido após reabrir. Aplicar → persiste |
| MP-18 | **Gestos transacional** (idem: long-press, swipe, cursor; estado temporário) | Idem; gesto errado aplicado é difícil de "desmexer" | M | `engenheiro-android` | M1 | Idem MP-17 na aba Gestos |
| MP-19 | **Paleta transacional + prévia real (miniatura do teclado)** — reusar o caminho da "prévia real" de Dimensões (clonar barra/sugestões/teclas com o resolvedor de cor compartilhado); aviso quando par fundo/texto reprovar AA (não bloquear: cor é do usuário) | Hoje a Paleta mostra um retângulo de cor: o dono salva no escuro e descobre no teclado | G | `engenheiro-android` + `designer-ui` (spec) | MP-17 (padrão transacional) | **[COM O DONO]** Trocar cor na Paleta → miniatura muda junto → Cancelar restaura; Aplicar persiste. Par ilegível mostra aviso |
| MP-20 | **Barra: remover, nova fileira e renomear de verdade** — painel "+" hoje só adiciona (1ª fileira), renomear só afeta item extra; completar adicionar/remover/fileiras extras | Barra é a cara do produto; montar a própria sem poder tirar item é prisão | G | `engenheiro-android` (spec `ux-oficina`) | M1 | **[COM O DONO]** Adicionar, remover, criar fileira extra, renomear item antigo **e** novo; tudo persiste após fechar/reabrir |
| MP-21 | **Undo/redo da barra com UI ligada** (hoje a gravação existe sem controles; ligar botões ao histórico real **ou** remover a gravação morta — nunca os dois meio-termo) | Botão que não aparece = recurso que não existe | M | `engenheiro-android` | MP-20 | **[COM O DONO]** Desfazer refaz de verdade o último passo da barra; refazer restaura; sem estado fantasma |
| MP-22 | **Prévia do Editor de layout desenha os glifos de canto** (hoje chip/prévia não mostra os cantos; teclado real mostra) | Prévia mentirosa faz o dono salvar o que não queria | M | `engenheiro-android` | M1 (editor de atalhos funcionando p/ testar) | **[COM O DONO]** Mesmo glifo na prévia e na tecla real, lado a lado |
| MP-23 | **Fechar o Editor confirma em todos os caminhos** (✕ do cabeçalho **e** "Fechar" internos — junto com MP-16c, aqui com aceite de tela) | Fechar por um botão interno descartando sem avisar anula a correção do ✕ | P | `engenheiro-android` | MP-16 | **[COM O DONO]** Qualquer fechar com pendência → diálogo; sem pendência → fecha direto |

### M2b — Backup, perfis e diagnóstico (integridade)

| ID | Item | Por que percebe | Esforço | Dono | Depende de | Aceite |
|---|---|---|---|---|---|---|
| MP-24 | **Backup v2: checksum + escopo explícito** — Copiados **dentro**, IA/segredos **fora** (incluir `api_key_enc`/chaves na lista de exclusão conferida no código); formato clipboard↔arquivo consistente (exporta e importa o mesmo formato); manifesto versionado | Backup que não restaura (ou que vaza a chave de IA) é pior que não ter backup | G | `engenheiro-android` + `especialista-em-seguranca` (revisão) | M1 | **[SEM APARELHO]** Teste: arquivo exportado não contém a chave; checksum adulterado é recusado com motivo e **nada** aplicado. **[COM O DONO]** Exportar → apagar/zera → importar → estado volta (sem segredo) |
| MP-25 | **Perfis com checksum ao aplicar** (aplicar perfil inválido = recusa com motivo, sem aplicar metade) | Perfil corrompido aplicado pela metade deixa o teclado num estado sem nome | M | `engenheiro-android` | MP-24 | **[COM O DONO]** Perfil válido aplica inteiro; adulterado recusa com aviso e teclado intacto |
| MP-26 | **Diagnóstico que enxerga layout inválido** — parte do código já reutiliza `acceptsSavedLayout` (`SuperKeyboardService.kt:5968`, conferido); falta **provar** por aba: declarar saudável só o que o teclado realmente aceita, com teste. Findings hoje clicáveis-sem-ação ganham ação ou explicação | Diagnóstico que diz "tudo certo" num layout que o teclado descarta ensina o dono a ignorar o diagnóstico | P | `engenheiro-android` + `engenheiro-de-testes` | M0 (MP-02) | **[SEM APARELHO]** Teste com layout de contagem divergente e com JSON corrompido: os dois estados nomeados certo. **[COM O DONO]** Diagnóstico conferido contra um layout quebrado de propósito |
| MP-27 | **"Restaurar padrões" honesto** — hoje é parcial (tema/escala/altura/vibração) e volta ao **Claro** por decisão do supervisor registrada; alinhar ao CinzaEscuro é **decisão do dono** (fatia de ~2 linhas quando ele quiser) | Rótulo que promete tudo e faz pouco; e "padrão" que volta a um tema que já não é o padrão de fábrica confunde | P | `engenheiro-android` | **Decisão do dono** (MP-45) | **[SEM APARELHO]** Rótulo = escopo real ("Restaurar padrões de aparência") **ou** escopo completado — um dos dois, decidido. Diálogo anuncia o tema alvo antes de aplicar |

### M2c — Organização, feedback e primeira vez

| ID | Item | Por que percebe | Esforço | Dono | Depende de | Aceite |
|---|---|---|---|---|---|---|
| MP-28 | **Categorias clicáveis-sem-ação ganham ação ou deixam de parecer clicáveis** (PE-16; "Gerenciar categorias") | Toque sem resposta = "travou?" | P | `engenheiro-android` + `ux-oficina` | M1 | **[COM O DONO]** Tocar responde (abre algo ou diz o motivo); aparência de clique só onde há ação |
| MP-29 | **Macros executam na ordem do usuário** (hoje vem a ordem do catálogo) | Macro é sequência escolhida por ele: ordem errada = texto errado | M | `engenheiro-android` | M1 | **[COM O DONO]** Criar macro com 3 passos fora da ordem do catálogo → executa na ordem criada |
| MP-30 | **Chips e prévia da Oficina com glifos** (MP-22 é o Editor de layout; aqui: seletores/chips de atalhos mostram o glifo efetivo, custom incluído) | Sem ver o glifo, o dono edita no escuro | M | `engenheiro-android` | MP-22 | **[COM O DONO]** Chip mostra o símbolo que o gesto vai inserir (default ou custom) |
| MP-31 | **Destrutivos ghost em tudo** (estender o "Remover" ghost já feito em 3 pontos a todos os destrutivos restantes da Oficina/Central; sempre com Cancelar e verbo nomeado) | Quadradão vermelho sólido é a assinatura "amador" que o dono já rejeitou uma vez | P/M | `engenheiro-android` + `designer-ui` | M0 | **[COM O DONO]** Nenhum destrutivo é bloco sólido vermelho; todo destrutivo abre confirmação com Cancelar |
| MP-32 | **Botões ricos fora de host rico (PE-06):** família tipográfica, tamanho e espaçamento **não** ficam só no Toast — ocultos/desabilitados-com-motivo quando `!richTextHost`, conforme spec da UX | Botão que só cospe Toast ensina a não tocar em nada | M | `engenheiro-android` (spec `ux-oficina`) | M1 | **[COM O DONO]** Fora de host rico: controle diz por quê está indisponível (ou some). Dentro: executa de verdade |
| MP-33 | **"Inserir meu texto" vazio dá feedback** (PE-17: hoje silêncio com texto em branco) | Silêncio = parece que executou | P | `engenheiro-android` | M1 | **[COM O DONO]** Texto vazio → aviso visível; com texto → insere |
| MP-34 | **Onboarding 3 estados + autocorreção explicada** (fatias D da UX: Desativado / Ativado-não-selecionado / Pronto; campo de teste no passo 3; Conversor p/ rodapé; Ajustes abre em "Digitação e sugestões"; autocorreção continua **desligada** no default, agora dita em PT claro com o caminho para ligar) | O ponto onde o usuário novo trava é "ativei mas não aparece": precisa estar escrito na tela | M | `engenheiro-android` + `designer-ux` | M1 | **[COM O DONO]** Instalação limpa: os 3 estados aparecem na ordem; digitar no campo de teste funciona com sugestões; texto da autocorreção lido sem ajuda. Regressão: instalação nova segue `auto_correct=false`, `suggestions=true` |
| MP-35 | **Feedback varrido (fatia E):** sucesso visível / indisponível-com-motivo / vazio-com-saída / destrutivo-confirmado em todas as telas tocadas por M2 (padrões já existem no código para reusar) | Um clique silencioso por tela sabota a confiança nas telas boas | M | `engenheiro-android` | MP-28..MP-34 | **[COM O DONO]** Nenhum toque termina sem retorno visível nas telas de M2 |
| MP-36 | **Núcleo enxuto de 7 botões (fatia C) — só depois da busca (MP-46):** Copiados, Voz, Traduzir, Buscar, Adicionar, Mais funções, Ajustes com ícone+rótulo; `<` sai da barra; IA/Editar/Desfazer/Converter ganham destino nomeado; quem já personalizou não perde nada | Barra com tudo escondido obriga a caçar; mas enxugar **antes** da busca tira o chão de quem usava o caminho antigo | P/M | `engenheiro-android` | MP-46 (busca pronta antes) + migração de defaults sem apagar personalização | **[COM O DONO]** 1ª abertura sem rolar: os 7 nomeados; função antiga achada em ≤2 toques; barra personalizada do usuário antigo intacta |

**Aceite do marco M2:** #11 pode ser fechada item a item (cada MP acima mapeia para uma linha da issue); critérios de tarefa da UX (§5 da `ORGANIZACAO-FACIL-USO.md`, 9 tarefas) conferidos no aparelho.

---

## M3 — Acessibilidade e desempenho, medidos  **[OS DOIS]**

> Regra: sem número inventado. Cada item de desempenho tem protocolo no aparelho (antes/depois, mesmo aparelho, mesma tarefa). Benchmark honesto (comparador): acessibilidade hoje é "não auditado/perdemos em evidência" — este marco produz a evidência.

| ID | Item | Por que percebe | Esforço | Dono | Depende de | Aceite |
|---|---|---|---|---|---|---|
| MP-37 | **Linha de base medida antes de otimizar** (abertura a frio, troca rápida de camada ×20, galeria de 100 fontes, tempo de sugestão — mesmos aparelhos/passos que MP-40/41/42 vão repetir) | Sem baseline, "otimização" é opinião: não dá para saber se melhorou ou piorou | P | Dono + `otimizador-de-desempenho` | M0 | **[COM O DONO]** Números de baseline anexados (sem meta inventada); são a régua de aceite de MP-40/41/42 |
| MP-38 | **Teclas acionáveis por TalkBack sem duplicar** (PE-14): desenho seguro da auditoria de acessibilidade via `performClick` **centralizado** (fonte indireta: `SISTEMA-VISUAL.md:6` + resumo do orquestrador) — um único caminho de clique para gesto/toque/ler-de-tela, com guarda anti-duplo-commit; símbolos com `contentDescription` completo | Leitor de tela que não aciona a tecla = teclado inexistente para quem usa leitor; clique duplicado = letra dobrada | G | `engenheiro-android` + `especialista-em-acessibilidade` | M1 | **[COM O DONO]** TalkBack: navegar e acionar letra, apagar, espaço, Enter, camada — cada ação **uma** vez, sem duplicar. **[SEM APARELHO]** caminho único de clique revisado (nenhum listener paralelo ao `performClick` central) |
| MP-39 | **Alvos ≥48dp nas fileiras restantes** (altura de tecla default novo = 48 para quem nunca salvou; quem salvou mantém o seu; revisão das exceções: sugestões 42dp declarada no sistema visual, chips de prévia fiéis) | Alvo pequeno em tela pequena vira erro de digitação medido, não impressão | M | `engenheiro-android` + `designer-ui` | M0 | **[SEM APARELHO]** Tabela de exceções escrita (superfície, tamanho, motivo). **[COM O DONO]** Medir com régua/overlay: controles novos ≥48dp; tecla comum <48dp de largura em tela <360dp continua exceção declarada, compensada pela altura |
| MP-40 | **Cache de Typeface na galeria de 100 fontes** (hoje `createFromAsset` dentro do loop de render de cada item; cache chaveado pelo asset, só visíveis/filtradas) | Galeria que engasga ao rolar parece travada; é o caminho quente nº 2 da auditoria de desempenho | P | `engenheiro-android` | — **[SEM APARELHO]** pode começar já | **[COM O DONO]** Protocolo: abrir galeria e filtrar/rolar rápido gravando alocações/GC (Memory Profiler) antes/depois; aceite = redução registrada, sem tela da galeria visualmente diferente |
| MP-41 | **Reaproveitar views de teclas ao trocar de camada** (hoje `removeAllViews()` + recriar dezenas de botões a cada troca; pool por camada ou atualizar só texto na mesma estrutura, ex. QWERTY↔Shift) | Troca de camada com pico >16ms é quadro perdido visível em aparelho intermediário | G | `engenheiro-android` | M1 (não disputar o arquivo com a #10) | **[COM O DONO]** Protocolo: alternância rápida ?123↔ABC×20 com CPU Profiler/Perfetto antes/depois; aceite = duração de `renderKeyboardKeys()` registrada e menor que o baseline; **nenhum** número prometido antes da medição |
| MP-42 | **Cache incremental do dicionário** (hoje aprender 1 palavra invalida o cache inteiro; inserir incremental + formas normalizadas já existentes) | Quem digita muito e vê sugestão atrasar justamente quando o teclado "aprendeu" | P | `engenheiro-android` | M2/M5-M2 (lógica pura, sai antes da extração) | **[SEM APARELHO]** Teste unitário: aprender palavra não zera o cache dos demais. **[COM O DONO]** Tempo de `candidatesFor()` após aprendizado registrado antes/depois |
| MP-43 | **Privacidade do clipboard (PE-20, fonte indireta + código conferido):** (a) centralizar a checagem de campo sensível num ponto único reusado por captura/sugestões/aprendizado/IA (hoje `isSensitiveInputField` existe mas `captureClipboardText` só checa o flag do clip em API≥33 e **não** o campo); (b) captura automática **opt-in** em pré-API 33 (sem `EXTRA_IS_SENSITIVE` não há como saber — não capturar por padrão); (c) API33+ manter o respeito ao `EXTRA_IS_SENSITIVE` já presente (`:2956-2961`) | Copiar um código de banco e ele aparecer no histórico é o vazamento que mata o produto | M | `engenheiro-android` + `especialista-em-privacidade`/`especialista-em-seguranca` | M1 | **[SEM APARELHO]** Um só ponto de decisão "posso capturar?" com testes de regra pura. **[COM O DONO]** Em campo de senha: nada entra no Copiados; clip marcado sensível (API33+) não captura; pré-33 sem opt-in: não captura |
| MP-44 | **Protocolo de medição comparativa (benchmark §4 do comparador)** — tarefas iguais nos dois teclados: achar função, digitar frase cronometrada, colar fixado, clipboard persistido (20 fragmentos/3 fixos), voz 3 frases, offline, campo sensível × IA, tamanho/abertura a frio | Sem protocolo, qualquer frase de marketing ("mais rápido", "mais leve") é invenção | P (protocolo) + M (execução) | Dono + `comparador`/`avaliador` | M0..M3 | Tabela preenchida com números do **aparelho do dono**; o que não foi medido continua escrito "não medido" |

**Aceite do marco M3:** MP-38 provado com TalkBack; MP-40/41/42 com números antes/depois anexados; MP-43 provado em campo sensível nos dois regimes de API.

---

## M4 — Paridade competitiva priorizada (o que o Gboard faz e o dono sente falta)  **[OS DOIS]**

> Benchmark (comparador): perdemos em GIF inserível, predição PT-BR e swipe maduro; vencemos em escopo (Oficina/macros/IA própria) **condicionado** a M0 verde. Aqui só entra o que tem valor medível; ML/swipe ficam fora (§8) até existir medição.

| ID | Item | Por que percebe | Esforço | Dono | Depende de | Aceite |
|---|---|---|---|---|---|---|
| MP-45 | **Decisões do dono registradas antes de codar M4/M2:** (a) TTF: aplicar às teclas com fallback de glifo **ou** aposentar a promessa deixando só "Pré-visualizar" honesto; (b) "Restaurar padrões" → CinzaEscuro ou Claro (MP-27); (c) 🌐 ciclar PT→ES→EN com rótulo (recomendação já registrada) **ou** manter seletor do sistema | Cada uma muda escopo de dias; decidir depois de codar é retrabalho | P (decisão) | Dono | M0 | Decisões escritas neste plano/PR; item não decidido = não entra em fila |
| MP-46 | **Busca de comandos por nome em PT (fatia B da UX)** — campo em "Todos os comandos", normalização sem acento/caixa reusando `dedupKey()`, aliases do jargão antigo (bold, callout, dataview, yaml continuam achando), vazio-com-saída ("Limpar busca" + chips), linha com caminho "Inserir › Tabelas", indexar grupos completos (não a lista deduplicada) | "Cadê aquela função?" é o defeito nº 1 de usabilidade do benchmark; é o pré-requisito do núcleo enxuto (MP-36) | M | `engenheiro-android` | M1 (campo de busca não pode sofrer o bug da #10) | **[COM O DONO]** Tarefa 7 da UX: Buscar "tabela" → Data/tabela em ≤2 toques; buscar "xyzabc" → mensagem + limpar sem fechar o painel. **[SEM APARELHO]** regra pura de casamento testada (topo > contém > alias > grupo) |
| MP-47 | **GIF inserível via `commitContent`** (PE-08) com **fallback honesto por app**: onde o destino não aceita conteúdo, dizer isso na tela em vez de fingir que inseriu | Tocar num GIF e nada acontecer no campo é botão mentiroso — o defeito central da auditoria de botões | G | `engenheiro-android` | M1 | **[COM O DONO]** Em ≥2 apps de mensagem: GIF entra no campo; em app que recusa: aviso claro do motivo (registrar quais apps aceitam/recusam) |
| MP-48 | **🌐 cicla PT→ES→EN com rótulo do idioma atual** — se MP-45c confirmar "ciclar"; se confirmar "sistema", registrar e fechar PE-09 como decisão (sem código) | Globo que abre seletor do sistema a cada toque não é o ciclo que o usuário espera de um teclado | P | `engenheiro-android` | MP-45c | **[COM O DONO]** Toque em 🌐 → próximo idioma habilitado, rótulo muda, sugestões acompanham; persistência após reabrir |
| MP-49 | **TTF conforme MP-45a:** (se aplicando) fonte selecionada vale nas teclas com fallback de glifo legível onde a fonte não tem o glifo; (se aposentando) galeria rotulada "Pré-visualizar" em todo ponto onde hoje promete aplicar, e nenhuma promessa residual | Fonte que só muda a prévia da galeria e some na digitação é promessa quebrada na cara do usuário | M (rótulo) / G (aplicar) | `engenheiro-android` + `designer-ui` | MP-45a + MP-40 (cache antes de aplicar fonte em caminho quente) | **[COM O DONO]** Aplicando: digitar com 2 fontes diferentes mostra diferença real nas teclas sem glifo quebrado. Aposentando: nenhum texto da UI promete aplicação |
| MP-50 | **Emoji residual no painel de caracteres** (ressalva P3 do supervisor: prefixos emoji em GIFs/Figurinhas/Kaomojis/Textos dentro do painel de conteúdo) — decidir: limpar como chrome **ou** declarar conteúdo e padronizar | Emoji colorido como prefixo de título foge do sistema mono já aplicado no resto | P | `engenheiro-android` + `designer-ui` | M0 | **[COM O DONO]** Painel de caracteres consistente com o restante (ou exceção escrita na spec visual) |
| MP-51 | **Mapa do `c`: direção 1 traz Ç maiúsculo em tecla minúscula** (conferido: `UnexpectedGestureEngine.kt:30` lista `"ç","Ç","ć"…`; ressalva do supervisor: surpreende em minúscula) — ajustar o default para respeitar a caixa **ou** documentar como exceção; junto: confirmar mapa do `6` (US `^` × ABNT `&`) e gesto →/← de símbolo que insere o vizinho (decisão de uso do dono) | Acento maiúsculo no meio da frase minúscula parece erro do teclado | P | `engenheiro-android` | M0 (MP-10) | **[SEM APARELHO]** Teste: tecla `c` minúscula não entrega `Ç` na direção 1 (ou decisão contrária registrada com teste travando o comportamento escolhido). **[COM O DONO]** Gestos conferidos nas 3 teclas |
| MP-52 | **Spike de predição PT-BR (separado, com métrica antes de promessa)** — protótipo fora do caminho de digitação, medindo acerto em frase fixa cronometrada (protocolo MP-44) contra o estado atual; só vira escopo se a métrica andar | Predição é onde o Gboard mais ganha hoje; prometer sem medir é marketing vazio (benchmark §2) | G (spike: M) | `cientista-de-dados` + `engenheiro-android` | M3 (M2/M5-M2 extraído e testável) | Relatório do spike com número (acerto da 1ª sugestão, taxa de correção) nos dois estados; decisão "entra/não entra" com a métrica anexa |

**Aceite do marco M4:** MP-46 e MP-47 provados no aparelho; MP-48/49 executados conforme MP-45 (ou fechados como decisão); MP-52 com relatório — **sem** proclamar paridade de predição/swipe.

---

## M5 — Engenharia e release (sair do "montado no CI" para "projeto real")  **[SEM APARELHO]** + passos do dono

> Fonte: `PLANO-REFATORACAO.md` (arquiteto). Ordem inegociável dele: Gradle real **antes** dos módulos; UnicodeStyles/KeyboardPrefs **primeiros**, render/Faixa **por último**; assinatura é passo do **dono** (PE-23), nunca de agente.

| ID | Item | Por que percebe | Esforço | Dono | Depende de | Aceite |
|---|---|---|---|---|---|---|
| MP-53 | **Projeto Gradle real no repo** — versionar settings/build/`gradle.properties`/wrapper 8.9 (versões pinadas como hoje: AGP 8.7.3, Kotlin 2.1.0, compileSdk 35, minSdk 24); `git mv` dos `.kt` da raiz → `app/src/main/java/com/meueditor/app/`, das 100 fontes → `app/src/main/assets/fonts/`, dos testes → `app/src/test/…`; manifest + `method.xml` versionados; workflow cai de ~230 para ~60 linhas e só chama o wrapper. **1 commit por tipo** (fontes / `.kt` / testes / manifest / wrapper), CI verde em cada um; comportamento idêntico é a regra — divergência é bug desta etapa | Hoje arquivo novo na raiz só entra no APK se for lembrado na lista do CI: esquecimento = recurso sumindo em silêncio | M no total (P por subpasso) | `engenheiro-android`/`devops` | M0 ideal (não misturar `git mv` com correção funcional); heredoc mantido como rede até o último subpasso | **[SEM APARELHO]** CI verde a cada subpasso; contagem de fontes = 100; nenhum `.kt` fora da lista. **[COM O DONO]** Smoke test final (gate G1 do arquiteto) no APK do projeto real |
| MP-54 | **Assinatura persistente em secrets (passo do dono, PE-23)** — dono gera **uma** chave (RSA 4096, validade longa), guarda cópia fora do GitHub, grava `RELEASE_KEYSTORE_B64`/senhas/alias como secrets; agente só liga o build para ler env (fallback: falhar explicitando, **nunca** assinar debug em silêncio no canal distribuível); `.gitignore` cobre `*.keystore`/`*.jks` na raiz | Hoje cada build pode sair com certificado diferente: **não instala por cima** da anterior — "profissional" não pode exigir desinstalar a cada update | P (dono) + P (build) | Dono (chave) + `devops` (build) | MP-53 (build versionado antes) | **[SEM APARELHO]** `apksigner verify --print-certs` mostra o mesmo certificado em 2 builds seguidos. **[COM O DONO]** APK novo instala **por cima** do anterior da chave persistente; troca a partir da debug atual = reinstalação única avisada (exportar backup Oficina antes) |
| MP-55 | **Quebra do monolito M1–M9 na ordem do arquiteto (com delegado fino, fatia compilável):** M6 `KeyboardPrefs` → M9 `UnicodeStyles` → M2 sugestões/dicionário → M5 IA/voz → M8 clipboard → M4 caracteres/mídia → M7 Oficina por painel → M3 Faixa/toolbar → M1 render de teclas (**último**). Gates: G0 CI+diff de chaves `teclado_config` vazio; G1 aparelho para tudo que toca IME/UI; G2 foco (voz/Tts, clipboard sensível, landscape/split) | Monólito de ~9 mil linhas onde tudo mexe em tudo é o motivo de cada correção levar o dia e quebrar outra coisa | G no total (P/M por fatia) | `arquiteto-de-software` (ordem) + `engenheiro-android`/`refatorador` (execução) | MP-53; **não** misturar com M2/M3 no mesmo arquivo ao mesmo tempo (§7) | **[SEM APARELHO]** Cada fatia: CI verde + suíte ≥124 sem perder teste. **[COM O DONO]** G1 por fatia de UI; qualquer fatia que não compila sozinha não existe |
| MP-56 | **Higiene de repo: proveniência/licença das fontes (PE-24, decisão do dono)** — documentar licença de redistribuição das 100 TTF; até lá, **não** distribuir publicamente como se fosse limpo | Distribuir fonte sem licença é risco jurídico, não só técnico | M | Dono (decisão) + `juridico`/`pesquisador` | — (documento; pode andar em paralelo) | **[SEM APARELHO]** Tabela fonte→licença/proveniência preenchida ou decisão registrada de manter só para uso interno |
| MP-57 | **Versionamento e changelog do APK** — versão visível (nome+versão no artefato e na tela de ativação), changelog por leva em linguagem simples, PE-08/PE-21 etc. atualizados (registro-mestre sem item já entregue marcado pendente) | Sem versão, "qual APK está no meu celular?" não tem resposta — para o dono e para quem instala | P | `gerente-de-versoes` | MP-53/54 | **[SEM APARELHO]** Artefato com versão no nome; changelog da leva atual; `docs/REGISTRO-PENDENCIAS.md` reconciliado com M0–M5 |
| MP-58 | **Latentes honestos (PE-15/18/19):** `ctxBar`/`tabsBar` invisíveis e `createVectorPreview` sem chamadores ficam **documentados como legado** (não religar nem apagar sem autorização — regra do README de preservação); "Como funciona" (track changes) avaliado como guia estático navegável ou interativo — decisão registrada | Código morto sem etiqueta vira "recurso escondido" que alguém promete por engano | P | `refatorador` | MP-55 (quando M1/M3 passarem por ali) | **[SEM APARELHO]** Cada latente com etiqueta e destino escritos; nenhum removido sem ordem |

**Aceite do marco M5:** projeto real compila no CI sem gerar nada por heredoc; 2 releases seguidos assinam com a mesma chave; monolito fatiado sem perder os 124 testes; fontes com proveniência ou uso interno declarado.

---

## 6. O que anda sem aparelho × o que só anda com o dono no celular

**Só código/CI — pode começar já, em paralelo (sem tocar no gargalo ou em fila curta):**
MP-16a/b (testes puros), MP-26 (teste do diagnóstico), MP-40 (cache de Typeface), MP-42 (cache incremental), MP-43a (regra pura centralizada), MP-46-parte-regra (casamento da busca), MP-51-parte-teste (mapa do `c`), MP-53 (Gradle real), MP-56 (licenças), MP-57 (versionamento), MP-58 (etiquetas de legado), specs de desenho de MP-12 (causa/janela) e MP-19/38.

**Só com o dono no celular (não adianta codar mais):**
M0 inteiro (MP-01..MP-11), aceite de MP-12/13/14/15, MP-38 (TalkBack), protocolos de MP-40/41/42/44, MP-47 por app, MP-54 (gerar a chave), MP-45 (decisões), MP-27 (tema do Restaurar).

**Os dois (código agora, prova no aparelho depois):** todo o resto de M1–M4. Nenhum item "os dois" é dado por concluído sem a metade de aparelho — foi assim que a #10 nasceu verde no CI.

## 7. Fila do gargalo e paralelismo

`SuperKeyboardService.kt` (~9 mil linhas, um dono por vez) serializa: **MP-12 → MP-13/14/15/16 → M2 (MP-17→19→20/21→22/23; MP-24/25 mexem mais em backup/perfis) → MP-38 → MP-41 → MP-55 (M3/M1 por último)**. Dentro de M2, Dimensões/Gestos/Paleta compartilham o padrão transacional: fazer **um** (MP-17), virar gabarito, replicar — não três frentes simultâneas no mesmo arquivo.

Em paralelo, sem conflito de arquivo: testes novos e regras puras (MP-26/42/43a/46-regra/51), Gradle/CI (MP-53), assinatura-build (MP-54 depois de MP-53), docs/licenças/changelog (MP-56/57/58), specs (MP-12 causa, MP-19 miniatura, MP-38 performClick, MP-52 spike desenhado).

**Dependências-chave (resumo):** M0 → tudo que é visual/device · MP-12 → MP-13, MP-22, MP-46 · MP-45a → MP-49 · MP-45c → MP-48 · MP-45b → MP-27 · MP-46 → MP-36 · MP-53 → MP-54, MP-55 · MP-40 → MP-49(s_aplicando) · M3 (MP-38/41) → MP-52.

## 8. Não-goals explícitos

- **Não reescrever em Compose** nem trocar `InputMethodService`/pacote/`teclado_config` — extrair por dentro com delegado fino (ADR-1/4 do arquiteto).
- **Não criar segundo IME/serviço** de teclado.
- **Não apagar fontes nem funções** sem autorização explícita (regra 1 do `README.md`); latente se etiqueta, não se deleta por conta própria (MP-58).
- **Não publicar em loja/Play agora**; assinatura de loja é outro projeto (MP-54 é só chave de update confiável).
- **Não prometer paridade de ML/swipe/GIF "perfeito" do Gboard** sem o protocolo MP-44 preenchido; predição só via spike MP-52.
- **Não subir versões** de Gradle/AGP/Kotlin junto do `git mv` (pinadas como hoje); upgrade é PR próprio.
- **Não ligar minify/R8** até existir gate de aparelho para regressão visual (arquiteto §6).
- **Não mexer em `modules/`** (referência/estudo) nem misturar `git mv` estrutural com correção funcional no mesmo push.

## 9. Riscos em ordem decrescente

1. **M0 reprovar algo estrutural** (ex.: glifo vazando em fonte 1,3×, paridade quebrada): volta para M1 como item novo com ID — não seguir para M2 visual fingindo que passou.
2. **#10 resistente (MP-12):** duas soluções já quebraram no aparelho; insistir na terceira sem causa nomeada repete o erro. Mitigação: hipótese/janela provada **antes** do código; Activity dedicada como plano B explícito.
3. **Concorrência no gargalo:** duas lanes em `SuperKeyboardService.kt` geram conflito e regressão silenciosa. Mitigação: fila (§7) + supervisor por fatia.
4. **Perda de personalização salva** ao renomear rótulo/chave (UX §1.2: `tool:{grupo}:{rótulo}`) ou ao trocar defaults. Mitigação: rótulo separado da chave; teste de migração antes (MP-36); diff de chaves no gate G0 (MP-55).
5. **Troca de assinatura (MP-54)** quebra update de quem está na debug: reinstalação única com perda de dados se desinstalar — avisar e exportar backup Oficina antes; nunca gerar chave por agente.
6. **Fontes sem licença (PE-24)** distribuídas publicamente: risco jurídico. Mitigação: MP-56 antes de qualquer distribuição além do dono.
7. **Duplo-commit em acessibilidade (MP-38):** `performClick` paralelo ao gesto/toque insere 2×. Mitigação: caminho único centralizado, provado com TalkBack.
8. **Desempenho otimizado no escuro (MP-41/42):** sem baseline medido, "melhoria" pode ser placebo ou regressão. Mitigação: protocolo antes/depois obrigatório.
9. **Escopo inflando pelo M4:** GIF/predição/TTF-aplicada são os itens que mais crescem. Mitigação: MP-45+MP-52 com métrica; o resto de M4 só após M1–M3 verdes.

## 10. Decisões que são só do dono (não delegar)

| Decisão | Onde trava | Recomendação registrada |
|---|---|---|
| Merge do PR #9 (após M0) | MP-11 | Só após MP-02..MP-10 verdes |
| TTF: aplicar às teclas × só "Pré-visualizar" | MP-49 | **Pré-visualizar honesto** primeiro (custo P); aplicar só com fallback de glifo medido (spec UI §4.1 contra aplicar já) |
| "Restaurar padrões" → CinzaEscuro × Claro | MP-27 | CinzaEscuro (é o padrão de fábrica atual; ação explícita do usuário) — hoje Claro por decisão do supervisor, fatia ~2 linhas |
| 🌐 ciclar PT→ES→EN × seletor do sistema | MP-48 | Ciclar com rótulo do idioma (recomendação do benchmark/UX) |
| Gerar e guardar a chave de assinatura | MP-54 | Dono gera, guarda cópia fora do GitHub; agente nunca gera |
| Licença/uso das 100 fontes | MP-56 | Documentar antes de distribuir além do uso próprio |
| Mapa do `6` (US `^` × ABNT `&`) e gesto →/← de símbolo | MP-51 | Decisão de uso no teste do dono (MP-10) |

## 11. Mapa rápido: de onde veio cada item

PE-06→MP-32 · PE-07→MP-45a/49 · PE-08→MP-47 · PE-09→MP-45c/48 · PE-10→MP-24 · PE-11→MP-20/21 · PE-12→MP-17/18/19 · PE-13→MP-26 · PE-14→MP-38/39 · PE-15→MP-58 · PE-16→MP-28 · PE-17→MP-33 · PE-18/19→MP-58 · PE-20→MP-43 · PE-21→M0 · PE-22→MP-11 · PE-23→MP-54 · PE-24→MP-56. PE-01..05: entregues na wave1 (não re-listados; cobertura em M0). Issue #10→MP-12/13/14. Issue #11→M2 inteiro + MP-38/39. Ressalvas do supervisor→MP-15/16/22/50/51. Arquiteto→M5. Desempenho→MP-40/41/42. Benchmark→M4 + MP-44.

## 12. Ordem de execução sugerida (ondas)

1. **Onda 0 (dono, 1 sessão):** M0 (MP-01..MP-10) → MP-11.
2. **Onda 1:** MP-45 (decisões) + MP-12 (causa → código) + MP-16/26/51-testes em paralelo.
3. **Onda 2:** MP-13/14/15 + MP-17 (gabarito transacional) + MP-53 (Gradle) em paralelo controlado.
4. **Onda 3:** M2 restante (MP-18..MP-36, com MP-46 **antes** de MP-36) + MP-40/42/43.
5. **Onda 4:** MP-38/39/41 (medidos) + MP-47/48/49 conforme decisões.
6. **Onda 5:** MP-54 (chave do dono) + MP-55 (M6→M9→…→M1) + MP-52 (spike, relatório) + MP-56/57.

**Revisão pós-entrega (regra do planejador):** ao fim de cada onda, responder com evidência: a métrica se moveu (tarefa encontrada em ≤2 toques? editor abrindo? tempo de troca de camada menor?)? Se não moveu, o item volta para a fila com a hipótese revista — não se empilha a próxima onda sobre a mesma premissa.



