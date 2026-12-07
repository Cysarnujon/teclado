# Avisos de terceiros — Teclado Pro / Modo Oficina

## Fontes incorporadas como submódulos de referência

Os projetos abaixo ficam fixados em revisões específicas dentro de `modules/oficina-sources/`. A presença como submódulo disponibiliza o código-fonte no repositório após clone recursivo; **não significa que seus aplicativos IME independentes já estejam integrados ao APK principal**. Componentes serão portados/adaptados gradualmente, com testes e atribuição.

| Projeto | Origem | Revisão fixada | Licença declarada | Uso pretendido |
|---|---|---|---|---|
| Plektra | https://github.com/pkb-rocks/plektra | `7bf546c327713aa893a33237b124476ced5c85fe` | GPL-3.0 | Barra configurável, controles e organização de ações |
| Infinikey IME | https://github.com/infiniforge/infinikey-ime | `7a3d234b8c542e1f3da346a09d811f418fa5510d` | MIT para código original do autor; terceiros mantêm suas próprias licenças | Painéis acessórios, widgets, layouts declarativos e macros |
| CleverKeys | https://github.com/tribixbite/CleverKeys | `d173b2ca2aafc6dfa694502287d1314519276f64` | GPL-3.0, com componentes/ativos sujeitos a avisos adicionais | Gestos, menus contextuais, layouts e personalização |
| Layout Editor | https://github.com/VoidSpaceProject/layouteditor | `530cb71d7801367203e91b4822c263a87762011f` | GPL-3.0 | Referência de editor visual, propriedades e pré-visualização |

### Projeto analisado, mas não copiado

- Droppy — https://github.com/shehabic/Droppy. O repositório consultado não apresenta uma licença de software identificável. Por isso, nenhum código foi copiado ou adicionado. Podemos implementar menus equivalentes de forma independente ou obter autorização/licença expressa do titular.

### Relação entre CleverKeys e adiom/keyboard

`adiom/keyboard` é um fork de CleverKeys; não será incluído como segundo submódulo para evitar duplicação de código e tamanho desnecessário.

## Obrigações e distribuição

- Preservar os arquivos LICENSE, avisos de copyright e licenças de terceiros dentro de cada fonte.
- Para código GPL-3.0 efetivamente incorporado ao aplicativo distribuído, revisar a compatibilidade do conjunto, fornecer o código-fonte correspondente e cumprir as demais condições da GPL-3.0.
- A licença MIT de Infinikey cobre apenas o código original indicado pelo próprio arquivo LICENSE; não presumir que todos os recursos, bibliotecas e ativos tenham MIT.
- Não remover nem substituir licenças originais.
- Revisar cada componente/ativo individual antes de incluí-lo no APK.
- Esta etapa adiciona fontes fixadas para auditoria e desenvolvimento; não declara concluída a integração funcional nem a auditoria jurídica da distribuição.
