# Fila de Execução — Teclado Pro

## TP-001 — Restaurar build quebrado
- Estado: CONCLUÍDA
- Evidência: Actions run 47954520888 falhou em compileDebugKotlin.
- Erros: defaultLayerHeight usado antes da declaração; makeBarBtn recebe Int no parâmetro textColor, mas chipLabelColor é String.
- Correções: declaração de defaultLayerHeight movida antes do uso; conversão de chipLabelColor para Color.parseColor; validação corrigida para rejeitar valores em ações sem valor adicional.
- Commit final: 7ce3593e67b9f6cef8310eab8692308ae5891207.
- Actions run 48181718827: **success**; testes unitários passaram e APK Release compilado com BUILD SUCCESSFUL.
- Critério atendido; nenhuma funcionalidade não relacionada foi alterada.

## TP-002 — Validar Modo Oficina contra a prévia real
- Estado: PRÓXIMA
- Usar docs/MODO_OFICINA_AUDITORIA_E_PLANO.md como inventário.
- Verificar todas as cinco camadas, alterações de posição/tamanho, layouts nomeados, salvar/aplicar/cancelar, persistência após reinício e restauração isolada.
- Critério: prévia corresponde ao teclado real e preferências persistem sem regressões.
- Parcial wave1 (2026-12-15): itens de correção de botões que a fila previa concluídos em código/CI (P0 cardinalidade, Enter camada 4, favoritos persistidos, ✕ com confirmação, Faixa sem sobrescrever painel — commits f43500b..2b2de5a, todos CI success, supervisor aceitou). Oficina×prévia real em aparelho continua PENDENTE (TP-005); TP-003/TP-004 seguem para wave2.

## TP-003 — Completar controles individuais
- Estado: PENDENTE
- Priorizar teclas de acesso, barra horizontal, comandos, ícones, perfis e desfazer/refazer conforme plano existente.
- Implementar apenas recursos com callback e persistência reais.

## TP-004 — Diagnóstico e backup
- Estado: PENDENTE
- Validar integridade, referências órfãs, serialização, compatibilidade e restauração sem sobrescrever áreas não relacionadas.

## TP-005 — Teste em dispositivo
- Estado: PENDENTE
- Instalar APK no aparelho Android e validar digitação, layouts, persistência e interações. CI não substitui teste no dispositivo.
