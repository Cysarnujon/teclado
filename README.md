# Teclado Barra Pro

Teclado Android nativo com barra de ferramentas integrada. Este projeto evolui de forma incremental: novos módulos devem ser adicionados sem remover ou substituir recursos existentes.

## Regras de preservação

1. Não remover comandos, abas, ferramentas ou atalhos existentes sem autorização explícita.
2. Preservar o serviço de teclado Android (`SuperKeyboardService`) e o fluxo de digitação.
3. Preservar configurações persistidas e manter compatibilidade com as chaves já usadas em `teclado_config`.
4. Preservar recursos de acessibilidade e a configuração de ativação do método de entrada.
5. Recursos opcionais (como IA e sincronização) não podem impedir a digitação básica offline.
6. Toda mudança funcional deve ser compilada e submetida a testes de regressão antes de ser considerada concluída.

## Inventário inicial de recursos existentes

- Teclado nativo Android e tela de ativação/teste.
- Barra contextual para texto selecionado.
- Transformações Unicode: negrito, itálico, sublinhado, tachado, maiúsculas/minúsculas e limpeza de estilos.
- Abas e grupos de ferramentas para texto, inserção, conexões, referências e revisão.
- Inserção de tabelas, datas, horários, fórmulas, símbolos, modelos Mermaid, tags, links e modelos de notas.
- Leitura de texto com Text-to-Speech e contagem de palavras/caracteres.
- Layouts iniciais QWERTY, AZERTY, QWERTZ e DVORAK.
- Preferências iniciais de idioma, tema e altura das teclas.

## Arquitetura-alvo

A evolução será organizada em módulos internos, mantendo uma única aplicação e um único serviço de teclado:

1. Fundação e compatibilidade: inventário, persistência, testes e proteção contra regressões.
2. Personalização: editor visual, layouts, dimensões, temas, cores e perfis.
3. Digitação inteligente: idiomas, dicionário, sugestões, autocorreção, gestos e voz.
4. Área de transferência: histórico, pesquisa, favoritos, categorias e expiração.
5. Inteligência artificial: correção, reescrita, tradução, resumo e provedores opcionais.
6. Produtividade: notas, calculadora, conversores, modelos e ferramentas de texto.
7. Privacidade: proteção de campos sensíveis, controle de dados e transparência de conexões.
8. Gestos e atalhos: cursor, seleção, macros e ações configuráveis.
9. Extensões: módulos opcionais, temas importáveis e permissões controladas.

## Critérios de aceite por etapa

- O projeto compila em Release.
- O APK instala e abre.
- O teclado continua disponível como método de entrada.
- Digitação, apagar, espaço, enter, mudança de camada e seleção de texto continuam funcionando.
- As ferramentas e abas preexistentes permanecem disponíveis.
- Preferências continuam salvas após fechar e reabrir.
- Nenhum recurso opcional exige internet para a digitação básica.
- A etapa só é concluída após testes no dispositivo; compilação isolada não comprova o funcionamento de todas as interações.

## Segurança da distribuição

O workflow de Release deve usar uma chave de assinatura persistente e protegida por secrets do GitHub. Não publicar credenciais nem regenerar a chave a cada compilação, pois isso pode impedir atualizações sobre uma instalação anterior. Antes de alterar a estratégia de assinatura, confirmar a disponibilidade e a guarda segura da chave atual.

## Conversor Universal e ConvertX

O Conversor Universal mantém as conversões locais já implementadas no Android e pode abrir uma instalação própria do [ConvertX](https://github.com/C4illin/ConvertX) para conversões avançadas.

- No aplicativo, toque em **Configurar endereço do ConvertX** e informe o endereço do computador, por exemplo `http://192.168.0.100:3000`.
- Toque em **Abrir conversor avançado** para usar a interface web do ConvertX no navegador.
- O envio do arquivo e a escolha do formato são feitos na página do ConvertX. O aplicativo não afirma que uma conversão externa foi concluída automaticamente.
- O endereço fica salvo nas preferências privadas do aplicativo. Não é necessário cadastrar chave de API.

### Executar o ConvertX no Windows

1. Instale e abra o Docker Desktop.
2. Na raiz do repositório, execute o arquivo `docker-compose.yml` conforme as instruções de `docs/CONVERTX.md`.
3. Descubra o IPv4 do computador com `ipconfig`.
4. No celular conectado à mesma rede Wi-Fi, configure no teclado o endereço `http://IP-DO-COMPUTADOR:3000`.

**Privacidade e segurança:** o arquivo enviado para conversão será processado no computador que hospeda o ConvertX. A configuração do Compose permite HTTP apenas para uso na rede local. Não encaminhe a porta 3000 no roteador nem exponha esse serviço diretamente à internet. Mantenha autenticação ativada e não habilite acesso sem autenticação.
