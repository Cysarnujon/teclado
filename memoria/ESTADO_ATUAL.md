# Estado Atual — Teclado Pro

- Repositório: Cysarnujon/teclado
- Branch principal: main
- Último SHA observado: 19f9c903624d748707ad8428a00b3f2b64bbf1a6
- Último CI observado: Gerar APK Teclado Barra Pro, run 47954520888 — FAILURE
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
- Commit 19f9c903624d748707ad8428a00b3f2b64bbf1a6 falhou em compileDebugKotlin.
- Erros exatos no log: SuperKeyboardService.kt linha 5369 usa defaultLayerHeight antes da declaração (Unresolved reference); linha 5376 passa String onde makeBarBtn exige Int para textColor.
- Falha não é ainda corrigida. O código deve ser ajustado com mudança mínima e novo APK verificado.

## Próxima ação
Corrigir a ordem de declaração de defaultLayerHeight e converter chipLabelColor para Color.parseColor(chipLabelColor); rodar build e testes. Depois continuar a fila do Modo Oficina.
