# Estado Atual — Teclado Pro

- Repositório: Cysarnujon/teclado
- Branch principal: main
- Último SHA de código corrigido: 7ce3593e67b9f6cef8310eab8692308ae5891207
- CI validado: Gerar APK Teclado Barra Pro, run 48181718827 — SUCCESS
- Atualização: 2026-12-08

## Objetivo
Teclado Android nativo com barra de ferramentas e Modo Oficina separado da tela de digitação, capaz de personalizar de verdade a prévia do teclado: teclas, camadas, posições, dimensões, cores, barras, comandos, perfis, restauração e diagnóstico.

## Regras permanentes
- Trabalhar na main; não criar branches.
- Preservar SuperKeyboardService, digitação básica, preferências existentes, acessibilidade e ativação do método de entrada.
- Não substituir a barra própria por uma barra Gboard padrão.
- Alterações de layout devem ser configuradas na Oficina; só aplicar após confirmação.
- Evitar telas/botões fictícios e mudanças amplas desnecessárias.
- Não apagar fontes, assets, históricos ou módulos sem confirmar impacto e autorização.

## Estado confirmado
- Existe auditoria/plano em docs/MODO_OFICINA_AUDITORIA_E_PLANO.md e plano de confiabilidade em docs/superpowers/plans/.
- Workflow atual monta APK e exige 100 arquivos TTF na raiz para copiá-los aos assets.
- O commit 19f9c903624d748707ad8428a00b3f2b64bbf1a6 falhou em compileDebugKotlin; a correção foi feita em 5481a56e6cfd052c2aa02cb44947fd7837475392: defaultLayerHeight foi declarado antes do uso e chipLabelColor convertido para Color.parseColor.
- A execução revelou um segundo problema real: a política permitia valor adicional para ações que não usam valor. Corrigido em 7ce3593e67b9f6cef8310eab8692308ae5891207.
- Actions run 48181718827 passou: testes unitários e compilação APK Release concluídos com BUILD SUCCESSFUL.

## Próxima ação
Corrigir a ordem de declaração de defaultLayerHeight e converter chipLabelColor para Color.parseColor(chipLabelColor); rodar build e testes. Depois continuar a fila do Modo Oficina.

## Nota — 2026-12-15 (registrada em nome do orquestrador)
Frente wave1 (instrução do dono nesta sessão): trabalho na branch única feature/botoes-reais-oficina, sem merge até o teste do dono no aparelho; a regra geral acima (main, sem branches) permanece registrada até o dono confirmar o encerramento desta frente. Wave1 aceita pelo supervisor em nível código/CI (HEAD 2b2de5a, 94 testes), validação em dispositivo pendente.
