# Fontes de letras

As 100 fontes `.ttf` (01_royal_serif.ttf … 100_signature_x.ttf) estão hoje na
raiz do repositório porque o workflow `.github/workflows/gerar-apk.yml` copia
`./*.ttf` para `app/src/main/assets/fonts/` e confere a contagem na raiz.

Para mover as fontes para esta pasta sem quebrar o CI, o workflow precisa
apontar para `fontes-de-letras/*.ttf` nas linhas de contagem e cópia.
