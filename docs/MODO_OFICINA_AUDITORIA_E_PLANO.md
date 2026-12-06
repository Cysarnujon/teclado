# Auditoria do Modo Oficina — Teclado Pro

Data da auditoria: 2026-12-04  
Branch de trabalho: `main`

## Resumo executivo

O Modo Oficina já possui uma base funcional: editor de disposição das teclas, ajuste visual, catálogo de comandos, barra horizontal, biblioteca de ícones, macros, temas/acessibilidade via configurações, perfis, backup e diagnóstico básico.

A auditoria identificou uma lacuna funcional prioritária: o teclado renderiza cinco camadas (letras, números/símbolos, acentos, símbolos extras e numérico dedicado), mas o editor de disposição oferecia apenas três. O salvamento de layouts nomeados também considerava somente as camadas 0 a 2. Isso impedia personalizar e salvar integralmente as duas camadas restantes.

## Inventário atual

| Área | Situação | Observação |
|---|---|---|
| Editor de teclas | Parcial, em evolução | Movimentar, trocar, mover entre fileiras, largura/altura, salvar e aplicar. Antes desta auditoria só expunha 3 das 5 camadas. |
| Tamanhos | Parcial | Ajusta barra, acesso, teclado e abas; prévia nativa clonada; marcações horizontais/verticais. |
| Catálogo de comandos | Funcional, parcial | Pesquisa, execução, organização em categorias, criação de categoria e renomeação. |
| Barra horizontal | Parcial | Adiciona e organiza comandos existentes; revisar edição individual e gerenciamento de múltiplas linhas. |
| Biblioteca de ícones | Parcial | Sobrescrita de ícones por comando e restauração automática; catálogo limitado de opções. |
| Macros | Básico funcional | Sequências de comandos existentes; sem lógica condicional, variáveis ou execução de código externo. |
| Temas e aparência | Parcial | Tema, paleta universal, escala de fonte e altura estão em configurações gerais, não reunidos em uma central completa. |
| Perfis | Básico funcional | Salva/aplica configurações; exclusão por pressão longa; revisar renomeação, duplicação e comparação. |
| Backup e restauração | Básico funcional | Copia/importa JSON pela área de transferência; filtra chaves sensíveis; falta arquivo compartilhável e validação/migração robusta. |
| Diagnóstico | Básico | Conta categorias/comandos/duplicados/órfãos; não verifica layout, callbacks, persistência ou integridade geral. |
| Fontes | Parcial | Escala de letras existe; seleção de famílias tipográficas não está centralizada no Modo Oficina. |
| Gestos e interação | Parcial | Há interações no teclado, mas falta painel único para configurar e testar todos os gestos. |
| Teclas de acesso | Parcial | A linha aparece na prévia e pode ser dimensionada como conjunto; edição independente de cada atalho ainda não existe. |
| Histórico/desfazer | Parcial | Há histórico para algumas alterações da barra; falta histórico transacional para todas as áreas. |

## Correção executada nesta auditoria

- O Editor de Teclas agora apresenta as cinco camadas reais: Letras, Números e símbolos, Acentos, Símbolos extras e Numérico dedicado.
- O seletor inicial respeita a camada atual, incluindo a camada numérica dedicada.
- Layouts nomeados passam a carregar/salvar as cinco camadas.
- A renderização passa a respeitar larguras e alturas personalizadas também na camada numérica dedicada, mantendo seus pesos estruturais especiais.

## Plano de evolução priorizado

### P0 — Confiabilidade e integridade
1. Compilar e testar todas as cinco camadas do editor.
2. Validar que cancelar não altera o teclado ativo e que aplicar persiste após reiniciar o serviço.
3. Testar salvamento, carregamento e restauração de layouts nomeados.
4. Corrigir inconsistências entre a prévia e a renderização real.
5. Garantir que restauração de uma área não apague configurações de outras áreas.

### P1 — Controle individual completo
1. Criar editor próprio para a linha de teclas de acesso: selecionar, mover, ocultar, reordenar e redimensionar cada item.
2. Permitir edição individual de cada botão da barra horizontal, incluindo largura, altura, ícone, rótulo e ação.
3. Permitir inserir/remover teclas personalizadas com ação configurável e validação.
4. Completar a edição de todas as camadas e layouts por idioma.

### P2 — Centralização da personalização
1. Reunir fontes, cores, temas, bordas, espaçamento e ícones em páginas próprias.
2. Criar controles dedicados para gestos, pressão longa, repetição, som e vibração.
3. Separar configuração de comportamento da configuração visual.
4. Disponibilizar prévia consistente para cada componente e camada.

### P3 — Automação e organização
1. Melhorar macros com ordenação manual das etapas, edição e duplicação.
2. Criar perfis com duplicação, renomeação, comparação e seleção rápida.
3. Adicionar histórico global de alterações com desfazer/refazer.
4. Adicionar exportação/importação de arquivos de perfil e layout.

### P4 — Auditoria técnica
1. Verificar cada comando do catálogo: identificador único, ícone, categoria e ação executável.
2. Verificar referências órfãs, duplicidades e comandos sem callback.
3. Verificar persistência e compatibilidade de versões dos backups.
4. Criar testes automatizados para layouts, dimensões, perfis e serialização.
5. Exibir diagnóstico com problemas encontrados e ações corretivas seguras.

## Critérios de aceite

- Nenhuma camada real do teclado fica fora do editor.
- A prévia representa os elementos atuais sem esconder barras ou fileiras.
- Alterações só entram em vigor após confirmação explícita.
- Aplicar e reiniciar mantém a configuração.
- Restaurar uma área não afeta as demais.
- Cada comando exibido tem ação válida ou é identificado claramente como indisponível.
- O backup pode ser validado antes de sobrescrever as preferências atuais.

## Fora do escopo desta rodada

Não foram adicionadas telas sem implementação real, nem botões que prometem funções ainda inexistentes. As lacunas acima ficam registradas para execução por prioridade, evitando interfaces falsas e regressões.


## Atualização de execução — 2026-12-06

### Correções concluídas nesta execução

- O editor mantém as cinco camadas reais e agora mantém as alterações pendentes ao reabrir a tela.
- Mover uma tecla selecionada para outra fileira usa a mesma operação validada de movimentação do editor; a alteração passa a ser marcada como pendente.
- Sair do editor com alterações pendentes exige confirmação explícita de descarte.
- Restaurar o layout padrão passou a ser apenas uma prévia: não grava nem remove preferências antes de **Aplicar**. Cancelar preserva a configuração persistida.
- As linhas padrão do teclado e a prévia usam a mesma fonte de dados, evitando divergência entre camadas e layouts.
- Largura e altura de teclas agora aceitam sobrescritas por camada, preservando os valores globais antigos como fallback. Restaurar uma camada não remove os tamanhos das demais.
- O controle antes chamado **Abas** estava ligado a uma faixa antiga não exibida. Agora controla o seletor de categorias e a lista real da Faixa; a prévia mostra esse componente.
- Aplicar perfil agora substitui preferências antigas ausentes no snapshot, sem apagar o registro de perfis nem os layouts nomeados. Os snapshots de perfil deixaram de incluir recursivamente outros perfis.
- Restaurar backup de arquivo também remove preferências obsoletas ausentes no arquivo, preservando credenciais sensíveis e o ponto de recuperação automático.
- A gravação de restaurações passou a confirmar persistência antes de atualizar a interface.

### Verificação automatizada

- GitHub Actions, run **455**: testes unitários aprovados (**42 testes**).
- Build **Release** aprovado; artefato `teclado-barra-pro-release` gerado.
- Verificação de integridade das **100 fontes TTF** aprovada.
- Branch de trabalho: `main`; sem exclusão de branches, merge ou publicação de release.

### Limitações e pendências reais

- Não foi possível executar teste manual em aparelho Android físico nesta sessão. A digitação real, troca de aplicativo, comportamento do IME e gestos precisam de smoke test no dispositivo.
- A interface do Modo Oficina continua hospedada no `SuperKeyboardService`; a extração completa para um módulo Gradle independente não foi feita nesta rodada.
- Permanecem como evolução P1: edição individual da linha de acesso e dos botões da barra horizontal, além de teclas personalizadas com ações configuráveis. Os itens não foram marcados como concluídos.

**Status desta rodada:** os problemas P0 de persistência, restauração, retomada do editor, isolamento de tamanhos por camada e alvo de dimensionamento foram corrigidos e passaram pelos testes unitários e build Release. Isso não substitui o teste manual do APK no aparelho.
