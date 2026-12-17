# Dicionários embutidos

- `ptbr_gelocci.tsv` — lista de palavras do português do Brasil com frequência e
  nível de confiança (104.589 palavras: 103.148 `correto` e 1.441 `aceitavel`).
  Formato: `palavra<TAB>frequência<TAB>nível`, UTF-8, da mais usada para a menos
  usada; frequência em escala logarítmica (1-255).
  - **Autor/origem:** *palavras-ptbr, por Gerson Locci, com dados da Leipzig
    Corpora Collection* — https://github.com/gelocci/palavras-ptbr
    (`saida/ptbr.tsv`), licença **CC BY 4.0**.
  - **Vendorizado:** apenas o arquivo gerado foi copiado para este projeto
    (sem submódulo, script ou dependência do repositório de origem); o APK
    continua independente e carrega o arquivo dos assets
    (`dictionaries/ptbr_gelocci.tsv`) uma única vez, em segundo plano.
  - **Níveis no teclado:** `correto` pode ser sugerido e pode ser alvo de
    correção automática segura; `aceitavel` pode ser sugerido, mas nunca é alvo
    de correção automática.
- A lista anterior de frequência PT-BR (FrequencyWords/OpenSubtitles,
  CC-BY-SA 4.0) foi substituída por esta lista curada.
