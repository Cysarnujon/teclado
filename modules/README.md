# Módulos e fontes externas

O Teclado Pro mantém um único aplicativo principal e um único serviço IME. Projetos externos são mantidos isolados para auditoria, comparação e portabilidade seletiva; nenhum IME independente deve substituir o serviço principal.

## Fontes do Modo Oficina

| Módulo | Origem | Revisão | Licença declarada | Área de estudo |
|---|---|---|---|---|
| Plektra | https://github.com/pkb-rocks/plektra | `7bf546c327713aa893a33237b124476ced5c85fe` | GPL-3.0 | Barra, botões e controles |
| Infinikey IME | https://github.com/infiniforge/infinikey-ime | `7a3d234b8c542e1f3da346a09d811f418fa5510d` | MIT no código original do autor; verificar terceiros | Widgets, painéis, macros e layouts |
| CleverKeys | https://github.com/tribixbite/CleverKeys | `d173b2ca2aafc6dfa694502287d1314519276f64` | GPL-3.0 e avisos adicionais | Gestos, layouts e menus |
| Layout Editor | https://github.com/VoidSpaceProject/layouteditor | `530cb71d7801367203e91b4822c263a87762011f` | GPL-3.0 | Editor visual de interface |

CleverKeys e `adiom/keyboard` são a mesma linha de projeto (fork); apenas a origem CleverKeys é mantida para não duplicar código.

Droppy foi avaliado, mas não foi copiado porque o repositório consultado não declara uma licença de software. Recursos semelhantes serão reimplementados independentemente, salvo autorização do titular.

## Clonagem

Use clone recursivo para obter os submódulos:

```bash
git clone --recurse-submodules https://github.com/Cysarnujon/teclado.git
```

Ou, em um clone existente:

```bash
git submodule update --init --recursive
```

## Regras de integração

- Não adicionar um segundo serviço IME ao APK principal.
- Não incluir o aplicativo inteiro de um projeto como dependência do APK.
- Portar componentes por função para Kotlin/Android nativo, isolando pacotes e recursos.
- Preservar o código, as telas, as preferências e o fluxo de digitação existentes.
- Manter cada origem fixada em commit para builds reproduzíveis.
- Auditar dependências, ativos e licenças antes de cada port.
- Rodar testes e compilar após cada etapa funcional.

A inclusão dos submódulos disponibiliza o código-fonte para desenvolvimento; a integração funcional com o Teclado Pro é feita em etapas separadas e só será considerada concluída após testes e validação do APK.
