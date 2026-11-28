# Peppa Client

Launcher de Minecraft Java em JavaFX + Gradle.

- **Peppa Mode** (rosa/vermelho): PvP e servidores.
- **George Mode** (azul): mods e modpacks.

Os dois modos usam o mesmo `config.json`, as mesmas contas e as mesmas instalações. Cada modo lembra o último perfil usado nele.

## Rodar

Precisa de um JDK 17 para compilar e rodar o launcher.

```powershell
.\gradlew.bat run
```

Para gerar a pasta com o executável `.bat`:

```powershell
.\gradlew.bat installDist
.\build\install\PeppaClient\bin\PeppaClient.bat
```

## Executável Windows

```powershell
.\gradlew.bat zipWindows
```

Gera `dist\windows\PeppaClient\PeppaClient.exe`, com o Java 17 embutido (não precisa de Java instalado para abrir o launcher), e `dist\windows\PeppaClient-0.1.0-windows.zip` para compartilhar. Para jogar a 1.8.9 ainda é preciso um Java 8 instalado.

## Login Microsoft (contas originais)

1. Em portal.azure.com → **App registrations** → **New registration**: escolha *Personal Microsoft accounts only*.
2. Em **Authentication**, ligue **Allow public client flows**.
3. Copie o **Application (client) ID** e cole em **Ajustes → ID do app Microsoft** (ou use `--set msaClientId ID`).
4. Peça à Mojang a liberação do app para a API do Minecraft: https://aka.ms/mce-reviewappid. Até a liberação, o login para no passo do Minecraft com erro 403, e o launcher avisa isso.

Depois clique em **Entrar com Microsoft**, abra o link, digite o código e pronto. Os tokens ficam no `config.json` e são renovados sozinhos antes de cada partida. O token nunca é gravado nos logs.

## Modpacks (George Mode → aba Modpacks)

Clique em **Importar modpack** ou arraste o arquivo para a aba. Cada modpack vira um perfil com a própria pasta.

| Formato | Como é reconhecido | O que acontece |
| --- | --- | --- |
| Modrinth (`.mrpack`) | `modrinth.index.json` | baixa cada mod e confere o SHA-1; copia `overrides/` e `client-overrides/` |
| CurseForge (`.zip`) | `manifest.json` | com a chave da API (Ajustes), baixa os mods. Sem a chave, ou para mods bloqueados pelo autor, gera a lista em `DOWNLOADS-MANUAIS.txt` |
| Prism / MultiMC (`.zip`) | `instance.cfg` + `mmc-pack.json` | copia a pasta `.minecraft` e lê versão e loader |
| Zip simples | nenhum dos acima | pergunta qual perfil define a versão; zip só com `.jar` vai para `mods/` |

Loaders suportados: Forge, NeoForge, Fabric e Quilt.

### Criar meu modpack

Na aba Modpacks, clique em **Criar meu modpack**: escolha o nome, a versão do Minecraft e o loader. A versão recomendada do loader é preenchida sozinha. No editor:

- **Busca no Modrinth** com ícone, descrição e downloads. Sem busca, mostra os mods mais baixados para aquela versão e loader.
- **Adicionar** baixa a versão compatível mais nova (prefere as "release") e também as **dependências obrigatórias**.
- **Adicionar .jar próprio** (ou arraste os .jar para a lista da direita).
- **Exportar .mrpack** gera um arquivo que abre no Peppa Client, no Modrinth App, no Prism e em outros launchers. Os .jar próprios vão dentro do arquivo. A pasta `config/` vai junto se você marcar a opção.

A lista do pack fica em `instances/<pack>/peppa-pack.json`.

### Novo perfil

O botão **Novo perfil**, na aba Jogar, cria um perfil de qualquer versão do Minecraft com Forge, NeoForge, Fabric, Quilt ou Vanilla.

## Modo linha de comando (testes)

```powershell
.\build\install\PeppaClient\bin\PeppaClient.bat --javas
.\build\install\PeppaClient\bin\PeppaClient.bat --install mods-1201
.\build\install\PeppaClient\bin\PeppaClient.bat --launch mods-1201 --account Peppa --until "Sound engine started"
.\build\install\PeppaClient\bin\PeppaClient.bat --home "C:\Pasta Com Espaços" --launch pvp-189
.\build\install\PeppaClient\bin\PeppaClient.bat --import "C:\Downloads\pack.mrpack"
.\build\install\PeppaClient\bin\PeppaClient.bat --login-microsoft
.\build\install\PeppaClient\bin\PeppaClient.bat --create-pack "Meu Pack" --mc 1.20.1 --loader fabric
.\build\install\PeppaClient\bin\PeppaClient.bat --add-mod meu-pack sodium
.\build\install\PeppaClient\bin\PeppaClient.bat --export meu-pack "C:\Users\voce\Desktop\Meu Pack.mrpack"
```

No `--launch` com `--until`, o código de saída é 3 quando o Forge/Fabric reporta erro ao carregar os mods (por exemplo, uma dependência faltando).

`--until TEXTO` fecha o jogo assim que TEXTO aparece no log (sai com código 0) e falha se não aparecer antes de `--timeout` segundos.

## Onde ficam os dados

`%APPDATA%\.peppaclient` (ou a pasta definida em `PEPPA_HOME` ou `--home`):

| Pasta | Conteúdo |
| --- | --- |
| `config.json` | contas, perfis, Java e memória escolhidos, modo atual |
| `versions/`, `libraries/`, `assets/` | instalações compartilhadas |
| `instances/<perfil>/` | pasta do jogo de cada perfil (mods, mundos, opções) |
| `logs/launch-<data>-<perfil>.log` | um log por tentativa: Java usado, comando completo e saída do jogo |
| `logs/forge-install-*.log` | saída do instalador do Forge (modo novo) |

## Perfis padrão

| Id | Versão | Java |
| --- | --- | --- |
| `pvp-189` | 1.8.9 + Forge 11.15.1.2318 | 8 (automático) |
| `mods-1201` | 1.20.1 + Forge 47.2.0 | 17 (automático) |

O Java automático vem do campo `javaVersion` do JSON da versão. Ele procura em `JAVA_HOME`, `Program Files\Java`, Adoptium, Zulu, Microsoft, Corretto e afins, e prefere o de 64 bits. No perfil dá para fixar outro `java.exe`, e essa escolha fica salva.

## Forge e o erro do installClient

- **Forge 47.2.0 (1.20.1):** roda o instalador oficial em modo headless (`--installClient <pasta>`). O instalador exige um `launcher_profiles.json` na pasta, que o launcher cria antes de rodar.
- **Forge 11.15.1.2318 (1.8.9):** o instalador antigo **não tem** `--installClient` e abriria a janela gráfica. Por isso o launcher lê o `install_profile.json`, extrai o JAR do Forge e grava o JSON da versão direto, sem rodar o instalador.

## Downloads

Cada arquivo é baixado como `.part`, continua de onde parou se a conexão cair (cabeçalho Range) e só é aceito depois de conferir o SHA-1. Se você fechar no meio, ao abrir de novo ele baixa só o que falta.
