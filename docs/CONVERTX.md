# Servidor ConvertX para uso pessoal

Este projeto usa o ConvertX como um conversor avançado opcional, hospedado no seu próprio computador. Não há cobrança por conversão do ConvertX, mas o computador precisa estar ligado durante o uso.

## 1. Preparar o computador

1. Instale o Docker Desktop para Windows: https://www.docker.com/products/docker-desktop/
2. Abra o Docker Desktop e espere ele indicar que o mecanismo está em execução.
3. Abra o PowerShell na pasta do repositório que contém `docker-compose.yml`.

## 2. Criar o segredo local e iniciar

Execute uma vez no PowerShell para criar o arquivo local `.env` com um segredo aleatório:

```powershell
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$secret = [Convert]::ToBase64String($bytes)
"CONVERTX_JWT_SECRET=$secret" | Set-Content -Encoding ascii .env
$rng.Dispose()
```

Depois inicie o servidor:

```powershell
docker compose up -d
```

Aguarde o download da imagem e a inicialização. No próprio computador, abra:

```
http://localhost:3000
```

Crie a conta de usuário inicial na tela do ConvertX. Não habilite cadastro aberto nem acesso sem autenticação.

## 3. Conectar o celular

1. Deixe o computador e o celular na mesma rede Wi-Fi.
2. No Windows, execute `ipconfig` e localize o endereço IPv4 da conexão Wi-Fi ou Ethernet ativa (por exemplo, `192.168.0.100`).
3. No Conversor Universal do aplicativo, toque em **Configurar endereço do ConvertX**.
4. Informe `http://IP-DO-COMPUTADOR:3000`, substituindo pelo IPv4 real.
5. Toque em **Abrir conversor avançado**. Entre na sua conta, selecione o arquivo e escolha o formato no site.

Se o celular não conectar, confira se o Docker Desktop está ativo e se o Firewall do Windows permite conexões na rede privada para a porta 3000. Não desative o firewall inteiro.

## 4. Privacidade e limites

- O arquivo escolhido para a conversão avançada é enviado ao computador que está executando o ConvertX.
- A configuração deste projeto habilita HTTP porque o acesso é pensado somente para a rede local. Não use essa configuração em uma rede pública.
- Não crie encaminhamento da porta 3000 no roteador e não exponha o servidor diretamente à internet.
- Mantenha a autenticação do ConvertX ativada e proteja a conta.
- O ConvertX usa ferramentas de código aberto e pode converter muitos formatos, mas nem toda combinação de formato de origem e destino é suportada.
- O app abre a interface oficial do servidor; nesta etapa, upload e conversão são concluídos manualmente na página web. Não existe integração por API oficial pública documentada pelo projeto.
- As conversões locais do aplicativo continuam disponíveis sem servidor.

## Comandos úteis

Ver logs:

```powershell
docker compose logs -f convertx
```

Parar:

```powershell
docker compose down
```

Iniciar novamente:

```powershell
docker compose up -d
```

Os dados e a conta ficam na pasta local `convertx-data`; o segredo fica no arquivo `.env`. Não publique esses arquivos.
