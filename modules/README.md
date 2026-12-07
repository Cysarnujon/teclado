# Teclados independentes

Este repositório passa a manter o Teclado Barra Pro original e três projetos externos como **submódulos Git independentes**, cada um compilado como APK separado. Nenhum deles substitui o serviço de digitação existente do teclado principal. Para clonar o código completo, use `git clone --recurse-submodules https://github.com/Cysarnujon/teclado.git` ou, após clonar, `git submodule update --init --recursive`.

## Módulos acompanhados

| Módulo | Projeto de origem | Revisão fixada | Licença de origem | Objetivo |
| --- | --- | --- | --- | --- |
| FlorisBoard | https://github.com/florisboard/florisboard | `5e84280e09eae7156f20bca74e5c7e84c5b34053` | Apache-2.0 | Teclado completo, temas, clipboard e extensões |
| Unexpected Keyboard | https://github.com/Julow/Unexpected-Keyboard | `561e06208b0e1a04a3a13906aa0e00a4d28edf2a` | GPL-3.0 | Teclado leve e entrada de símbolos por gestos |
| Swipe Neural | https://github.com/tribixbite/Unexpected-Keyboard | `30dbe1a7f011a9dbe816c176aaf764b19ca89ddd` | GPL-3.0 (fork) | Variante com previsão por deslize e dicionário neural |

## Como funciona a separação

- Cada projeto vive em seu próprio submódulo Git, em `modules/`, com commit de origem fixado no repositório principal.
- O workflow baixa cada origem na revisão fixada e a compila isoladamente.
- Cada projeto usa seu próprio Gradle Wrapper, dependências, manifesto, serviço IME, identificador de pacote e configuração.
- Cada APK é compilado e testado separadamente.
- Os artefatos são publicados individualmente no mesmo workflow, sem modificar o APK original do Teclado Barra Pro.
- As revisões estão fixadas para builds reproduzíveis. Atualizações das fontes devem ser auditadas e fixadas deliberadamente.

## Workflow

Arquivo: `.github/workflows/build-keyboard-modules.yml`

- Execução automática quando a definição dos módulos ou esta documentação mudar na branch `main`.
- Também pode ser iniciado manualmente em Actions.
- Os três jobs rodam isoladamente; a falha de um não apaga o resultado dos outros.
- Cada job executa testes unitários e gera um APK debug independente.
- O workflow existente `gerar-apk.yml` continua responsável pelo Teclado Barra Pro e não é substituído.

## Licenças e distribuição

O FlorisBoard está sob Apache-2.0. Unexpected Keyboard e seu fork declaram GPL-3.0. Antes de redistribuir ou modificar os APKs GPL, é necessário cumprir os termos da GPL, incluindo disponibilizar o código-fonte correspondente e os avisos/licenças aplicáveis. Os artefatos de CI são para validação e teste; não representam uma publicação comercial nem uma integração de código no aplicativo principal.

## Limites desta etapa

Compilar APKs independentes não os instala automaticamente no celular nem cria ainda um seletor dentro do Teclado Barra Pro. O Android trata cada IME como um método de entrada separado; a seleção/ativação é feita nas configurações do sistema. Uma central dentro do app principal pode ser adicionada depois, sem fundir os serviços.
