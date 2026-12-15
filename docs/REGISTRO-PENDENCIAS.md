# Registro-Mestre de Pendências (Teclado Pro)

Este documento constitui o **Registro-Mestre de Pendências** do projeto Teclado Pro. Ele consolida todos os achados do inventário de auditoria (debugger, supervisor, arquitetura e testes), mapeando cada item com seu respectivo ID, descrição, evidência (arquivo e linhas), prioridade, lane responsável, estado atual, próximo passo concreto e critério de aceite.

---

## 1. Tabela-Mestra de Pendências

| ID | Achado / Descrição | Evidência (Arquivo:Linhas) | Prioridade | Lane Responsável | Estado Atual | Próximo Passo Concreto | Critério de Aceite |
|---|---|---|---|---|---|---|---|
| **PE-01** | Contagem de teclas por camada: `loadCustomKeyRows` exige estritamente a mesma quantidade de chaves do default, descartando layouts personalizados com inserções/remoções. | `SuperKeyboardService.kt` (~5221-5240) | **P0** | `engenheiro-android` | Em execução (Wave 1) | Ajustar `loadCustomKeyRows` para acomodar contagem flexível de teclas por camada gerada pelo editor. | Layout salvo pelo Editor com teclas inseridas/duplicadas/removidas carrega no teclado real; fallback apenas para dados corrompidos/ilegíveis. |
| **PE-02** | Ausência da tecla Enter na camada 4 (`KeyboardSymbolLayoutCatalog.kt:27-32` não contém o caractere/comando ↵). | `KeyboardSymbolLayoutCatalog.kt` (27-32) | **P1** (Wave 1) | `engenheiro-android` | Em execução (Wave 1) | Inserir a tecla ↵ (Enter) no catálogo da camada 4 associada ao handler de submissão/quebra. | Camada 4 tem ↵ que executa a ação do EditorInfo (Send/Search/Done...) ou quebra de linha, como o Enter normal. |
| **PE-03** | Favoritos de emoji não persistem ao fechar ou reabrir o teclado. | `SuperKeyboardService.kt` (~223, 1818-1822) | **P1** (Wave 1) | `engenheiro-android` | Em execução (Wave 1) | Conectar persistência SharedPreferences/JSON ao mecanismo de favoritos de emoji. | Emojis marcados como favoritos continuam salvos após reiniciar o aplicativo/teclado. |
| **PE-04** | Botão ✕ do Editor descarta modificações sem confirmação do usuário. | `WorkshopLayoutEditor.kt` (486-497, 8203-8211 vs 5458-5480) | **P1** (Wave 1) | `engenheiro-android` | Em execução (Wave 1) | Inserir diálogo de confirmação ("Descartar alterações?") antes de fechar o editor. | Clicar no ✕ com alterações pendentes exibe diálogo de confirmação antes de descartar. |
| **PE-05** | Faixa reabre categoria e cobre painel do tile indevidamente. | `SuperKeyboardService.kt` (~7532-7535) | **P1** (Wave 1) | `engenheiro-android` | Em execução (Wave 1) | Corrigir lógica de exibição/foco para evitar sobreposição da faixa sobre o painel do tile. | Faixa e painel do tile respeitam a hierarquia visual sem sobreposição obstrutiva. |
| **PE-06** | Botões ricos só-Toast fora de host rico (família tipográfica, tamanho, espaçamento). | `WorkshopPaletteCatalog.kt` / UI (~8462-8470, 8506-8514, 8498-8504) | **P1** | `engenheiro-android` (com spec de `ux-oficina`) | Wave 2 (Aguardando Lane) | Ocultar/desabilitar botões quando `!richTextHost` ou prover fallback textual seguro conforme recomendação do supervisor. | Botões executam ação real ou fornecem feedback adequado sem depender apenas de Toast. |
| **PE-07** | TTF selecionada só muda preview e não é aplicada na digitação (`commitTypedText`). | `SuperKeyboardService.kt` (1195-1198), `FontCatalog.kt` (~9097-9104) | **P1** | `engenheiro-android` | Wave 2 (Aguardando Lane) | Integrar a fonte selecionada (`FontCatalog`) no gerador de texto de commit (`commitTypedText`). | Texto digitado reflete a fonte estilizada escolhida pelo usuário. |
| **PE-08** | GIF e figurinha não inserem conteúdo no campo de texto de destino. | `SuperKeyboardService.kt` (1709-1749), Central (3151-3183) | **P1** | `engenheiro-android` | Wave 2 (Aguardando Lane) | Utilizar commitContent / API de commit de imagem/GIF do InputConnection. | GIFs e figurinhas selecionadas são inseridas com sucesso no campo de texto ativo. |
| **PE-09** | Botão 🌐 não cicla o idioma interno do teclado. | `SuperKeyboardService.kt` (2071-2074) | **P1** | `engenheiro-android` | Wave 2 (Aguardando Lane) | Implementar rotação de idioma no listener do botão de globo. | Pressionar o botão 🌐 alterna entre os idiomas habilitados no catálogo. |
| **PE-10** | Backup do clipboard com checksum inconsistente e omissão de escopo de dados. | `WorkshopBackupActivity.kt` (4827-4848, 5030-5050) | **P1** | `engenheiro-android` | Wave 2 (Aguardando Lane) | Ajustar rotina de serialização para incluir Copiados/uso, garantindo que credenciais/segredos de IA **nunca** sejam exportados no backup; validar checksum consistentemente. | Arquivo de backup exporta e importa o estado completo (sem segredos de IA) com checksum íntegro. |
| **PE-11** | Personalização da barra: "+" só adiciona (7904-7972) sem nova fileira, rename afeta só item extra, undo/redo sem restore. | `WorkshopLayoutEditor.kt` (~8010-8028) | **P1** | `engenheiro-android` (com spec de `ux-oficina`) | Wave 2 (Aguardando Lane) | Implementar gerenciamento completo de fileiras e ligar histórico de undo/redo ao estado real. | Adicionar itens, renomear e usar desfazer/refazer na barra funcionam de forma consistente. |
| **PE-12** | Dimensões/Gestos aplicam de imediato sem botão Cancelar; Paleta sem prévia real. | `WorkshopDimensionPolicy.kt` / `WorkshopGesturePolicy.kt` (4101-4138, 4029-4093), Paleta (6204-6697) | **P1** | `engenheiro-android` (com spec de `ux-oficina`) | Wave 2 (Aguardando Lane) | Adicionar estado temporário com botões Salvar/Cancelar nas telas de Dimensões/Gestos/Paleta. | Alterações em dimensões e paleta exigem confirmação explícita (Salvar) ou permitem descartar (Cancelar). |
| **PE-13** | Diagnóstico não detecta layout inválido por cardinalidade. | `WorkshopDiagnostics.kt` (5085-5091) | **P1** | `engenheiro-android` (com validação de `engenheiro-de-testes`) | Wave 2 (Aguardando Lane) | Adicionar regra de validação de cardinalidade/contagem de teclas na checagem de diagnósticos. | Ferramenta de diagnóstico aponta explicitamente se há layouts corrompidos por contagem de teclas. |
| **PE-14** | Acessibilidade: teclas sem OnClickListener ou `performClick` vazio. | `SuperKeyboardService.kt` (1328-1539, ~2668) | **P1** | `engenheiro-android` (com auditoria de `especialista-em-acessibilidade`) | Wave 2 (Aguardando Lane) | Atribuir listeners de clique adequados e implementar `performClick()` em visualizadores de teclas. | Leitores de tela e navegação por acessibilidade conseguem acionar todas as teclas corretamente. |
| **PE-15** | "Como funciona" track changes possui apenas informação textual sem interatividade. | `SuperKeyboardService.kt` / Ajuda (1224-1233) | **P2** | `ux-oficina` | Pendente | Avaliar se há necessidade de interatividade ou manter como guia estático informativo. | Documentação in-app clara e navegável. |
| **PE-16** | Categoria original clicável sem ação definida. | Workshop (~4617-4650) | **P2** | `ux-oficina` | Pendente | Adicionar tratamento de clique ou desativar dica visual de interatividade. | Cites/categorias respondem adequadamente ao toque. |
| **PE-17** | "Inserir meu texto" exibe comportamento vazio silencioso. | `SuperKeyboardService.kt` (~3247) | **P2** | `engenheiro-android` | Pendente | Validar entrada de texto personalizada e exibir aviso caso esteja vazia. | Usuário recebe feedback visual caso o texto personalizado esteja em branco. |
| **PE-18** | `ctxBar` e `tabsBar` constituem código morto invisível (nunca exibido). | `SuperKeyboardService.kt` (1129-1143, 7562-7567) | **P2** | `engenheiro-android` | Pendente | Registrar como legado para remoção na refatoração aprovada ou religar caso faça parte do design planejado. | Código documentado sem falsas expectativas de exibição imediata. |
| **PE-19** | Métodos latentes sem chamadores (ex: `createVectorPreview`). | Vários arquivos (código latente) | **P2** | `refatorador` | Pendente | Registrar como legado latente, sem chamadores; não remover nesta etapa (aguardando avaliação do refatorador na fase de quebra do monolito). | Base de código mapeada sem exclusão não autorizada de funções. |
| **PE-20** | Captura automática de clipboard pode guardar dados sensíveis sem verificar flag API 33+. | `SuperKeyboardService.kt` (2523-2533) | **P2** | `especialista-em-privacidade` | Pendente | Implementar checagem de conteúdo sensível / flag de clipboard seguro para Android 13+. | Clipboard respeita flags de privacidade do sistema para senhas e dados confidenciais. |
| **PE-21** | Testes em dispositivo físico (TP-005). | TP-005 / Checklist geral | **Dono / QA** | `engenheiro-de-testes` | Pendente de Aparelho | Executar suite completa de validação em dispositivo físico Android. | APK validado com sucesso em hardware real conforme critérios de TP-005. |
| **PE-22** | Merge do PR para a branch `main`. | Repositório remoto | **Dono** | `gerente-de-versoes` | Pendente do Dono | Realizar revisão final e merge do PR para `main` após aprovação do supervisor e testes. | Código integrado na branch principal sem conflitos. |
| **PE-23** | Chave de assinatura Release persistente em secrets do GitHub. | Configuração CI/CD | **Dono / Arquiteto** | `devops` | Pendente do Dono | Configurar keystore segura nos GitHub Secrets (substituindo debug temporário). | Pipeline de release gera APK assinado com chave de produção oficial. |
| **PE-24** | Proveniência e licença das 100 fontes (`.ttf`). | Raiz do repositório (`*.ttf`) | **Dono** | `juridico` / `pesquisador` | Pendente do Dono | Documentar licenças de redistribuição das 100 fontes incluídas nos assets. | Conformidade legal assegurada para todos os arquivos de fontes. |

---

## 2. Lacunas Fora desta Sessão

As seguintes frentes previstas na **Arquitetura-Alvo** (vide `README.md`) encontram-se intencionalmente fora do escopo desta sessão de refatoração imediata, pelos motivos abaixo especificados:

1. **Dicionário e Predição Avançada (Frente 3 - Digitação inteligente):**
   * *Motivo:* Requer motores de linguagem locais pesados (como base de trie/n-gramas) que excedem o escopo de estabilização da barra e do Modo Oficina. Será abordado em ciclo dedicado posterior.
2. **Gestos além do atual / Swype completo (Frente 8):**
   * *Motivo:* O motor de gestos atual (`UnexpectedGestureEngine`) cobre atalhos básicos de cursor/apagar; expansão para gestos contínuos de teclado swype demanda refinamento de desempenho em thread separada.
3. **Módulos de Extensões Dinâmicas (Frente 9):**
   * *Motivo:* Plugins dinâmicos carregados em tempo de execução via APKs externos introduzem complexidade de segurança e carregamento de DEX que violam temporariamente as diretrizes de estabilidade offline estrita (Regra 5).

---

## 3. Esqueleto do Relatório Final ao Dono e Descrição do PR

*Nota: Este esqueleto será preenchido com os resultados definitivos após a conclusão das execuções das waves e validações.*

```markdown
# Relatório de Conclusão e Descrição do PR — Teclado Pro

## 1. O que foi feito (SHAs e Runs)
- **Correção de Build e Estabilização (TP-001):** Commit `7ce3593e67b9f6cef8310eab8692308ae5891207`, GitHub Actions Run `48181718827` (**SUCCESS**).
- **Wave 1 (Correções P0/P1):** Resolução de contagem de teclas por camada, adição de Enter na camada 4, favoritos de emoji, confirmação no Editor e correção da faixa do tile.
- **Wave 2 (Especificação e Lanes P1):** Atribuição de lanes para personalização de barra, fontes, backup e paletas.

## 2. O que o Supervisor Aprovou
- Estabilização da arquitetura de serviços e integridade do Modo Oficina sem regressão no `SuperKeyboardService`.
- Alinhamento do inventário e eliminação de pontos cegos de pendências.

## 3. O que Depende do Aparelho (TP-005)
- Validação final em dispositivo físico Android (instalação do APK Release, testes de toque contínuo, rotação e persistência de preferências).

## 4. Pendências Exclusivas do Dono
- Configuração da chave de assinatura Release oficial nos GitHub Secrets.
- Validação e documentação da licença das 100 fontes `.ttf`.
- Execução do merge definitivo do PR para a branch `main`.
```

---

## 4. Inconsistências Documentais Identificadas (Para Correção Posterior)

1. **Divergência na Fila de Execução (`memoria/FILA_EXECUCAO.md`):**
   * *Inconsistência:* O item **TP-002** ("Validar Modo Oficina contra a prévia real") está marcado como `PRÓXIMA`, porém diversos itens da Wave 1 e Wave 2 cobrem diretamente partes cruciais do Modo Oficina (como editor, paleta e salvamento).
   * *Ação sugerida:* Atualizar o status em `FILA_EXECUCAO.md` para refletir que a auditoria da Oficina está sendo tratada em paralelo pelas frentes de engenharia Android e UX.
2. **Duplicidade de Alusão ao Inventário:**
   * *Inconsistência:* O documento `docs/MODO_OFICINA_AUDITORIA_E_PLANO.md` possui sobreposição parcial com o inventário gerado pelo debugger. Recomenda-se unificar as referências cruzadas em futura limpeza documental para evitar duplicação de tarefas de P1/P2.
