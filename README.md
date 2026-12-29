# Peppa Client

**[English](#english) · [Português](#português)**

---

## English

A Minecraft: Java Edition launcher built with JavaFX + Gradle. The interface is currently in Portuguese; button names below are shown as they appear in the app, with a translation.

- **Peppa Mode** (pink/red): PvP and servers.
- **George Mode** (blue): mods and modpacks.

Both modes share the same `config.json`, accounts and installations. Each mode remembers the last profile used in it.

### Features

- Installs vanilla Minecraft plus **Forge** (including the old 1.8.9 installer), **NeoForge**, **Fabric** and **Quilt**.
- Picks the right **Java per profile** (Java 8 for 1.8.9, Java 17 for 1.20.1, and so on) and writes **one log per launch attempt**.
- **Resumable downloads** with SHA-1 verification.
- **Microsoft account login** (device code flow) and offline accounts.
- **Modpack import**: Modrinth (`.mrpack`), CurseForge, Prism/MultiMC, Technic, ATLauncher and plain zips. Paste a Modrinth, CurseForge, Technic or ATLauncher link (or just the pack name) in **Import modpack** and it downloads everything.
- **Create your own modpack**: search Modrinth inside the launcher, required dependencies are added automatically, add your own `.jar` files, and export as `.mrpack`.
- **Windows executable** with Java bundled.
- **New look (0.2.0):** dark purple theme, your character on a glowing pedestal (click to turn around), floating pixels in the mode's color.
- **Friends** (with their skins) and **favorite servers** with live status, player count, ping and a **Join** button that opens the game straight into the server.
- **Skins:** front and back preview, use your own `.png` or copy any player's skin by name.
- **NewZ:** Peppa Client releases and Minecraft news, plus an update notice when a new version is out.
- **Wardrobe:** keep as many skins as you want (your own `.png` or copied from a player) and wear one with a click.
- **Modpack editor with Modrinth and CurseForge**.
- **Base versions** in plain vanilla: 1.8.9, 1.12.2, 1.14.4, 1.16.5, 1.18.2, 1.20.1, 1.21.1 and the latest release, with **automatic Java download** when the right one is missing.
- **3D character** with a pose of its own for each account (drag to turn it).
- **6 languages:** Português, English, Español, Русский, 日本語 and 中文 (Settings → Language).
- **Account chip** in the top bar, a **STOP** button while the game is open (with a warning), and a **version per favorite server** (vanilla by default, never a modpack by accident).
- **Normal or Slim arms** saved per wardrobe skin (also in each skin's **⋯** menu, handy after importing a whole folder).
- **Everything in the modpack editor:** tabs for **Mods, Shaders, Resource packs, Data packs and Maps**, with sorting (relevance, downloads, newest, updated) and a category filter.
- **Your data is protected:** only one Peppa Client can be open per data folder, `config.json` gets automatic backups in `backups/`, and each profile keeps a copy of itself in its folder, so lost profiles and wardrobe skins come back on their own.
- **Wardrobe synced with a folder:** **Open folder** opens the skins folder, drop `.png` files there (subfolders too) and they show up on their own. Folders to organize, **Move to folder** in the ⋯ menu, search, arm model filter and sorting.
- **Select several skins:** a circle on each card (Shift for a range) and a bar to move them to a folder, change the arm model or delete them (to the Recycle Bin) all at once.
- **Smoother game:** the game starts with the same Java settings as the official Minecraft launcher (G1 garbage collector with short pauses), and the launcher log no longer slows the game down when the server floods it with errors.
- **Peppa mod for 1.8.9 (Forge):** in-game HUD in the Peppa colors (FPS, CPS, ping, potions, armor with durability, keystrokes). Right Shift opens the editor to drag items and turn them on or off. Create the **Peppa PvP 1.8.9** profile from the version menu, or turn on **Peppa mod** in any Forge 1.8.9 profile. Display only, nothing that gives an advantage. The mod source is in `mod/` (`.\gradlew.bat buildMod` builds it and puts it inside the launcher).
- **Modpack editor:** the list on the right follows the tab (mods, shaders, resource packs, data packs, maps), files dropped in those folders join the modpack, and worlds can be included in the `.mrpack`.
- **Faster wardrobe** with 100+ skins: thumbnails load in the background and cards are reused.
- **OptiFine on every version:** an OptiFine switch under the version on the home screen (vanilla in any version, plus Forge 1.8.9/1.12.2). The launcher downloads the right file from the official site by itself, once per version. OptiFine is not bundled, because its license does not allow redistribution.
- **Same servers, textures and OptiFine settings in every version** (modpacks keep their own).
- **Theme follows what you open:** Friends and Skins are Peppa (red), Modpacks, Settings, modpacks and modded versions are George (blue), and NewZ shows a half-and-half pig. Website link in the footer and in Settings ([emgngroup.com/apso](https://emgngroup.com/apso/)).
- **Welcome screen on first launch:** type your APSO profile e-mail and password right there (with "forgot my password" and "create profile"), or continue as a guest and pick your nick, or just close it to look around (everything that does not need a profile still works).
- **Title bar in the launcher color** (dark purple) on Windows 11 instead of the white strip; on Windows 10 it turns dark.
- **Cleaner look:** flat Play button, no glow on the tabs, and thin solid lines in the mode color. The animated background (rising pixels and glow) is off by default; turn it on in Settings → Appearance.
- **Grows with big screens:** the whole interface scales up with the window (or pick 100%–200% in Settings → Appearance).
- **Your own background image**, with a dark panel in front you can adjust. **Adjust** lets you drag the image and zoom (mouse wheel) to frame it the way you like.
- **Log tools:** open the log in its own window (also automatically when the game starts), copy it, open the logs folder.
- **Your logins are protected**: account tokens are encrypted by Windows on your PC, and logs leave out the game session, emails and your Windows user name.
- **Errors in plain language**: what happened and what to do, with buttons to try again and open the log.
- **Dark, light or same-as-Windows theme** (Settings → Appearance).
- **APSO profile** (Friends tab): one profile for Peppa Client, APSO Connect and Concord. Friends by username, friend requests, online status per app, "forgot my password", and email links that log you in automatically. Runs on Supabase; see [PRIVACY.md](PRIVACY.md). Link your original Minecraft account to get your Minecraft name with a ✓ (Mojang confirms it; your token never leaves your PC).
- **Logos:** base versions use Peppa's red pig, modpacks and other profiles use George's blue pig. Click a modpack's logo to open the icon window (like Prism's): your images in a grid, search, add, remove and open the icons folder.

### Running

You need JDK 17 to build and run the launcher.

```powershell
.\gradlew.bat run
```

To build the folder with the `.bat` launcher:

```powershell
.\gradlew.bat installDist
.\build\install\PeppaClient\bin\PeppaClient.bat
```

### Installing (Windows)

In the [Releases](https://github.com/DoutorAxolot27/PeppaClient/releases), download **`PeppaClient_<version>_x64-setup.exe`** and open it. It installs for your user only (no administrator), in `%LOCALAPPDATA%\PeppaClient`, adds Peppa Client to the Start menu (desktop shortcut is optional) and to **Settings → Apps**, where you can uninstall it.

- **Updating:** click **Update to v…** at the top of the launcher; it downloads, installs and opens again by itself. Or run the new version's setup over the old one. (With the `.zip`, the button opens the download page.)
- **Your data** (accounts, skins, modpacks, worlds) lives in `%APPDATA%\.peppaclient`, outside the app folder. Updating, reinstalling or uninstalling never deletes it.
- Prefer no installer? The Releases also have **`PeppaClient-<version>-windows.zip`**: unzip it and open `PeppaClient\PeppaClient.exe`.

### Building the installer and the zip

```powershell
.\gradlew.bat installerWindows zipWindows
```

Produces `dist\windows\PeppaClient_<version>_x64-setup.exe` (needs [Inno Setup 6](https://jrsoftware.org/isinfo.php), free: `winget install JRSoftware.InnoSetup`) and `dist\windows\PeppaClient-<version>-windows.zip`. Both carry `PeppaClient.exe` with Java 17 bundled (no Java install needed to open the launcher). If a game version needs a Java you don't have (8, 17, 21…), the launcher downloads it. The version number comes only from `build.gradle`; the installer script is `installer\setup.iss`.

> **"Windows protected your PC" warning:** Peppa Client is not code-signed yet. A code-signing certificate is a paid license that Windows uses to recognize the publisher, and we don't have one yet. That's why SmartScreen shows the blue warning the first time. To open it, click **More info → Run anyway**. The source code is all here on GitHub, and the `.exe` in the Releases is built from it.

### Microsoft login (original accounts)

The released version is ready to use: click **Entrar com Microsoft** (Sign in with Microsoft), open the link and type the code. The steps below are only for people building from source.

1. In portal.azure.com → **App registrations** → **New registration**, choose *Personal Microsoft accounts only*.
2. Under **Authentication**, enable **Allow public client flows**.
3. Copy the **Application (client) ID** into `local.properties` as `msaClientId=ID` before building (the file stays out of Git), or run `--set msaClientId ID`.
4. Request Minecraft API access for the app from Mojang: https://aka.ms/mce-reviewappid. Until it is approved, login stops at the Minecraft step with a 403 error, and the launcher says so.

Tokens are stored in `config.json`, encrypted by Windows (DPAPI), and refreshed automatically before each game. The token is never written to logs.

### Modpacks (George Mode → Modpacks tab)

Click **Importar modpack** (Import modpack) or drag the file onto the tab. Each modpack becomes a profile with its own folder.

| Format | Detected by | What happens |
| --- | --- | --- |
| Modrinth (`.mrpack`) | `modrinth.index.json` | downloads every mod and checks its SHA-1; copies `overrides/` and `client-overrides/` |
| CurseForge (`.zip`) | `manifest.json` | downloads the mods. For mods whose authors block third-party downloads, writes a list to `DOWNLOADS-MANUAIS.txt` |
| Prism / MultiMC (`.zip`) | `instance.cfg` + `mmc-pack.json` | copies the `.minecraft` folder and reads the version and loader |
| Technic (`.zip`) | `bin/modpack.jar` or `bin/version.json` | copies the files and reads the Minecraft and Forge version |
| Plain zip | none of the above | asks which profile defines the version; a zip of only `.jar` files goes into `mods/` |

**Import modpack** also takes a link (`modrinth.com/modpack/...`, `curseforge.com/minecraft/modpacks/...`, `technicpack.net/modpack/...`, `atlauncher.com/pack/...`) or just the pack name. Technic packs (direct zip or Solder) and ATLauncher packs are downloaded with their mods, configs and loader. ATLauncher mods that only allow a browser download go to `DOWNLOADS-MANUAIS.txt`.

#### Create your own modpack

In the Modpacks tab, click **Criar meu modpack** (Create my modpack) and pick a name, Minecraft version and loader. The recommended loader version is filled in for you. In the editor:

- **Modrinth search** with icons, descriptions and download counts. With an empty search, it shows the most downloaded mods for that version and loader.
- **Adicionar** (Add) downloads the newest compatible version (preferring releases) plus its **required dependencies**.
- **Adicionar .jar próprio** (Add your own .jar), or drag `.jar` files onto the list on the right.
- **Exportar .mrpack** (Export) creates a file that opens in Peppa Client, the Modrinth App, Prism and other launchers. Your own `.jar` files are included in it, and the `config/` folder too if you tick the option.

The pack list is stored in `instances/<pack>/peppa-pack.json`.

#### New profile

The **Novo perfil** (New profile) button in the Jogar (Play) tab creates a profile for any Minecraft version with Forge, NeoForge, Fabric, Quilt or Vanilla.

### Command line (testing)

```powershell
.\build\install\PeppaClient\bin\PeppaClient.bat --javas
.\build\install\PeppaClient\bin\PeppaClient.bat --install v1201
.\build\install\PeppaClient\bin\PeppaClient.bat --launch v1201 --account Peppa --until "Sound engine started"
.\build\install\PeppaClient\bin\PeppaClient.bat --home "C:\Folder With Spaces" --launch v189
.\build\install\PeppaClient\bin\PeppaClient.bat --import "C:\Downloads\pack.mrpack"
.\build\install\PeppaClient\bin\PeppaClient.bat --login-microsoft
.\build\install\PeppaClient\bin\PeppaClient.bat --create-pack "My Pack" --mc 1.20.1 --loader fabric
.\build\install\PeppaClient\bin\PeppaClient.bat --add-mod my-pack sodium
.\build\install\PeppaClient\bin\PeppaClient.bat --export my-pack "C:\Users\you\Desktop\My Pack.mrpack"
```

`--until TEXT` closes the game as soon as TEXT appears in the log (exit code 0) and fails if it doesn't appear within `--timeout` seconds. Exit code 3 means Forge/Fabric reported a mod loading error (for example, a missing dependency).

### Where data lives

`%APPDATA%\.peppaclient` (or the folder set by `PEPPA_HOME` or `--home`):

| Path | Contents |
| --- | --- |
| `config.json` | accounts, profiles, chosen Java and memory, current mode |
| `versions/`, `libraries/`, `assets/` | shared installations |
| `instances/<profile>/` | each profile's game folder (mods, worlds, options) |
| `logs/launch-<date>-<profile>.log` | one log per attempt: Java used, full command and game output |
| `logs/forge-install-*.log` | Forge installer output (modern installers) |

### Base versions

| Id | Version | Java |
| --- | --- | --- |
| `v189` · `v1122` · `v1144` · `v1165` | 1.8.9 · 1.12.2 · 1.14.4 · 1.16.5 (Vanilla) | 8 |
| `v1182` · `v1201` | 1.18.2 · 1.20.1 (Vanilla) | 17 |
| `v1211` | 1.21.1 (Vanilla) | 21 |
| `vlatest` | Latest Minecraft release (Vanilla) | 25 |

Base versions are plain vanilla Minecraft, with no mods. `vlatest` always follows the newest Minecraft release. If you remove a base version it won't come back on its own.

The required Java comes from the version JSON's `javaVersion` field. The launcher looks in `JAVA_HOME`, `Program Files\Java`, Adoptium, Zulu, Microsoft, Corretto and similar folders, and prefers 64-bit. **If the right Java isn't installed, it downloads it automatically** from Eclipse Adoptium (Temurin), checks the SHA-256 and keeps it in `runtime\java-<version>` inside the data folder. A profile can pin a specific `java.exe`, and that choice is saved.

### Forge and the installClient error

- **Forge 47.2.0 (1.20.1):** runs the official installer headless (`--installClient <folder>`). The installer requires a `launcher_profiles.json` in that folder, which the launcher creates first.
- **Forge 11.15.1.2318 (1.8.9):** the old installer **has no** `--installClient` and would open its GUI. So the launcher reads `install_profile.json`, extracts the Forge JAR and writes the version JSON directly, without running the installer.

### Downloads

Each file is downloaded as `.part`, resumes where it stopped if the connection drops (HTTP Range), and is only accepted after its SHA-1 matches. If you close the launcher midway, the next run downloads only what is missing.

---

## Português

Launcher de Minecraft Java em JavaFX + Gradle.

- **Peppa Mode** (rosa/vermelho): PvP e servidores.
- **George Mode** (azul): mods e modpacks.

Os dois modos usam o mesmo `config.json`, as mesmas contas e as mesmas instalações. Cada modo lembra o último perfil usado nele.

### Recursos

- Instala o Minecraft vanilla e também **Forge** (inclusive o instalador antigo da 1.8.9), **NeoForge**, **Fabric** e **Quilt**.
- Escolhe o **Java certo por perfil** (Java 8 para a 1.8.9, Java 17 para a 1.20.1 e assim por diante) e grava **um log por tentativa** de abrir o jogo.
- **Downloads com retomada** e conferência de SHA-1.
- **Login com conta Microsoft** (código no navegador) e contas offline.
- **Importação de modpacks**: Modrinth (`.mrpack`), CurseForge, Prism/MultiMC, Technic, ATLauncher e zip. Cole o link do Modrinth, CurseForge, Technic ou ATLauncher (ou só o nome do pack) em **Importar modpack** e ele baixa tudo.
- **Criação de modpack próprio**: busca no Modrinth dentro do launcher, dependências obrigatórias entram sozinhas, dá para adicionar seus `.jar` e exportar como `.mrpack`.
- **Executável para Windows** com o Java embutido.
- **Visual novo (0.2.0):** tema roxo-escuro, seu personagem num pedestal brilhante (clique para virar), pixels flutuando na cor do modo.
- **Amigos** (com a skin de cada um) e **servidores favoritos** com status ao vivo, jogadores, ping e botão **Entrar** que abre o jogo já conectando no servidor.
- **Skins:** frente e costas, usar um `.png` seu ou copiar a skin de qualquer jogador pelo nome.
- **NewZ:** versões do Peppa Client e notícias do Minecraft, com aviso quando sai versão nova.
- **Guarda-roupa:** guarde quantas skins quiser (um `.png` seu ou copiada de um jogador) e vista com um clique.
- **Editor de modpack com Modrinth e CurseForge**.
- **Versões base** em vanilla puro: 1.8.9, 1.12.2, 1.14.4, 1.16.5, 1.18.2, 1.20.1, 1.21.1 e a mais recente, com **download automático do Java** quando falta o certo.
- **Personagem em 3D** com uma pose própria para cada conta (arraste para girar).
- **6 idiomas:** Português, English, Español, Русский, 日本語 e 中文 (Configurações → Idioma).
- **Conta em uso no topo**, botão **ENCERRAR** enquanto o jogo está aberto (com aviso) e **versão por servidor favorito** (vanilla por padrão, nunca um modpack sem querer).
- **Braços Normal ou Slim** salvos em cada skin do guarda-roupa (também no menu **⋯** de cada skin, útil depois de importar uma pasta inteira).
- **Tudo no editor de modpack:** abas de **Mods, Shaders, Texturas, Data packs e Mapas**, com ordem (relevância, downloads, novos, atualizados) e filtro de categoria.
- **Seus dados protegidos:** só um Peppa Client aberto por pasta de dados, backups automáticos do `config.json` em `backups/`, e cada perfil guarda uma cópia de si na própria pasta: perfis e skins do guarda-roupa que sumirem voltam sozinhos.
- **Guarda-roupa ligado a uma pasta:** **Abrir pasta** abre a pasta das skins, jogue os `.png` lá (com subpastas também) e eles aparecem sozinhos. Pastas para organizar, **Mover para pasta** no menu ⋯, pesquisa, filtro de braços e ordem.
- **Selecionar várias skins:** bolinha em cada card (Shift marca um intervalo) e uma barra para mover para uma pasta, trocar o modelo dos braços ou apagar (vai para a Lixeira) todas de uma vez.
- **Jogo mais liso:** o jogo abre com os mesmos ajustes do Java que o launcher oficial do Minecraft usa (coletor G1 com pausas curtas), e o log do launcher não pesa mais no jogo quando o servidor enche ele de erros.
- **Mod do Peppa para a 1.8.9 (Forge):** HUD no jogo com as cores do Peppa (FPS, CPS, ping, poções, armadura com durabilidade, keystrokes). Shift direito abre o editor para arrastar e ligar/desligar cada item. Crie o perfil **Peppa PvP 1.8.9** no menu de versões, ou ligue **Mod do Peppa** em qualquer perfil Forge 1.8.9. Só mostra informação, nada que dê vantagem. O código do mod fica em `mod/` (`.\gradlew.bat buildMod` compila e coloca dentro do launcher).
- **Editor de modpack:** a lista da direita acompanha a aba (mods, shaders, texturas, data packs, mapas), arquivos colocados nessas pastas entram no modpack, e mundos podem ir junto no `.mrpack`.
- **Guarda-roupa mais rápido** com 100+ skins: miniaturas carregam em segundo plano e os cards são reaproveitados.
- **OptiFine em todas as versões:** botão OptiFine embaixo da versão, na tela inicial (vanilla em qualquer versão, e Forge 1.8.9/1.12.2). O launcher baixa sozinho o arquivo certo do site oficial, uma vez por versão. O OptiFine não vem dentro do launcher porque a licença dele não permite redistribuir.
- **Mesmos servidores, texturas e configurações do OptiFine em todas as versões** (modpacks ficam com os deles).
- **O tema acompanha o que você abre:** Amigos e Skins são da Peppa (vermelho); Modpacks, Configurações, modpacks e versões com mods são do George (azul); e o NewZ mostra o porco meio a meio. Link do site no rodapé e nas Configurações ([emgngroup.com/apso](https://emgngroup.com/apso/)).
- **Boas-vindas na primeira vez:** e-mail e senha do Perfil APSO ali mesmo (com "esqueci minha senha" e "criar perfil"), ou continuar como convidado e escolher o nick, ou só fechar para dar uma olhada (tudo o que não precisa de perfil continua funcionando).
- **Barra de título na cor do launcher** (roxo-escuro) no Windows 11, em vez da faixa branca; no Windows 10 ela fica escura.
- **Visual mais limpo:** botão Jogar liso, abas sem brilho e linhas finas na cor do modo. O fundo animado (pixels subindo e brilho) vem desligado; liga em Configurações → Aparência.
- **Cresce em tela grande:** a interface inteira aumenta junto com a janela (ou escolha de 100% a 200% em Configurações → Aparência).
- **Fundo com imagem sua**, com um painel escuro na frente que você ajusta. Em **Ajustar** você arrasta a imagem e dá zoom (roda do mouse) para deixar do seu jeito.
- **Log:** abrir em janela (também sozinho quando o jogo abre), copiar e abrir a pasta de logs.
- **Logins protegidos**: os tokens das contas são cifrados pelo Windows no seu PC, e os logs não levam a sessão do jogo, e-mails nem o seu nome de usuário do Windows.
- **Erros em português claro**: o que aconteceu e o que fazer, com botões para tentar de novo e abrir o log.
- **Tema escuro, claro ou igual ao do Windows** (Configurações → Aparência).
- **Perfil APSO** (aba Amigos): um perfil só para o Peppa Client, o APSO Connect e o Concord. Amigos pelo apelido, pedidos de amizade, status online por app, "esqueci minha senha" e links do e-mail que já entram sozinhos. Usa o Supabase; veja [PRIVACY.md](PRIVACY.md). Vincule a conta original do Minecraft para ter o seu nick com ✓ (a Mojang confirma; o token nunca sai do seu PC).
- **Logos:** versões base com o porco vermelho da Peppa, modpacks e outros perfis com o porco azul do George. Clique na logo de um modpack para abrir a janela de ícones (como a do Prism): suas imagens em grade, pesquisa, adicionar, remover e abrir a pasta de ícones.

### Rodar

Precisa de um JDK 17 para compilar e rodar o launcher.

```powershell
.\gradlew.bat run
```

Para gerar a pasta com o executável `.bat`:

```powershell
.\gradlew.bat installDist
.\build\install\PeppaClient\bin\PeppaClient.bat
```

### Instalar (Windows)

Nas [Releases](https://github.com/DoutorAxolot27/PeppaClient/releases), baixe o **`PeppaClient_<versão>_x64-setup.exe`** e abra. Ele instala só para o seu usuário (sem pedir administrador), em `%LOCALAPPDATA%\PeppaClient`, coloca o Peppa Client no Menu Iniciar (atalho na área de trabalho é opcional) e em **Configurações → Aplicativos**, onde dá para desinstalar.

- **Atualizar:** clique em **Atualizar para v…** no topo do launcher; ele baixa, instala e abre de novo sozinho. Ou rode o setup da versão nova por cima da antiga. (No `.zip`, o botão abre a página de download.)
- **Seus dados** (contas, skins, modpacks, mundos) ficam em `%APPDATA%\.peppaclient`, fora da pasta do app. Atualizar, reinstalar ou desinstalar nunca apaga nada.
- Prefere sem instalador? As Releases também têm o **`PeppaClient-<versão>-windows.zip`**: descompacte e abra `PeppaClient\PeppaClient.exe`.

### Gerar o instalador e o zip

```powershell
.\gradlew.bat installerWindows zipWindows
```

Gera `dist\windows\PeppaClient_<versão>_x64-setup.exe` (precisa do [Inno Setup 6](https://jrsoftware.org/isinfo.php), grátis: `winget install JRSoftware.InnoSetup`) e `dist\windows\PeppaClient-<versão>-windows.zip`. Os dois levam o `PeppaClient.exe` com o Java 17 embutido (não precisa de Java instalado para abrir o launcher). Se uma versão do jogo precisar de um Java que você não tem (8, 17, 21…), o launcher baixa sozinho. O número da versão vem só do `build.gradle`; o script do instalador é o `installer\setup.iss`.

> **Aviso "O Windows protegeu o computador":** o Peppa Client ainda não tem assinatura digital. O certificado de assinatura de código é uma licença paga que o Windows usa para reconhecer quem publicou o programa, e ainda não temos um. Por isso o SmartScreen mostra o aviso azul na primeira vez. Para abrir, clique em **Mais informações → Executar assim mesmo**. O código está todo aqui no GitHub, e o `.exe` das Releases é gerado a partir dele.

### Login Microsoft (contas originais)

A versão publicada já vem pronta: clique em **Entrar com Microsoft**, abra o link e digite o código. Os passos abaixo são só para quem compila o código.

1. Em portal.azure.com → **App registrations** → **New registration**: escolha *Personal Microsoft accounts only*.
2. Em **Authentication**, ligue **Allow public client flows**.
3. Copie o **Application (client) ID** e coloque no `local.properties` como `msaClientId=ID` antes de compilar (o arquivo fica fora do Git), ou use `--set msaClientId ID`.
4. Peça à Mojang a liberação do app para a API do Minecraft: https://aka.ms/mce-reviewappid. Até a liberação, o login para no passo do Minecraft com erro 403, e o launcher avisa isso.

Os tokens ficam no `config.json`, cifrados pelo Windows (DPAPI), e são renovados sozinhos antes de cada partida. O token nunca é gravado nos logs.

### Modpacks (George Mode → aba Modpacks)

Clique em **Importar modpack** ou arraste o arquivo para a aba. Cada modpack vira um perfil com a própria pasta.

| Formato | Como é reconhecido | O que acontece |
| --- | --- | --- |
| Modrinth (`.mrpack`) | `modrinth.index.json` | baixa cada mod e confere o SHA-1; copia `overrides/` e `client-overrides/` |
| CurseForge (`.zip`) | `manifest.json` | baixa os mods. Para mods bloqueados pelo autor, gera a lista em `DOWNLOADS-MANUAIS.txt` |
| Prism / MultiMC (`.zip`) | `instance.cfg` + `mmc-pack.json` | copia a pasta `.minecraft` e lê versão e loader |
| Technic (`.zip`) | `bin/modpack.jar` ou `bin/version.json` | copia os arquivos e lê a versão do Minecraft e do Forge |
| Zip simples | nenhum dos acima | pergunta qual perfil define a versão; zip só com `.jar` vai para `mods/` |

**Importar modpack** também aceita link (`modrinth.com/modpack/...`, `curseforge.com/minecraft/modpacks/...`, `technicpack.net/modpack/...`, `atlauncher.com/pack/...`) ou só o nome do pack. Packs do Technic (zip direto ou Solder) e do ATLauncher são baixados com mods, configs e loader. Mods do ATLauncher que só deixam baixar pelo navegador vão para `DOWNLOADS-MANUAIS.txt`.

#### Criar meu modpack

Na aba Modpacks, clique em **Criar meu modpack**: escolha o nome, a versão do Minecraft e o loader. A versão recomendada do loader é preenchida sozinha. No editor:

- **Busca no Modrinth** com ícone, descrição e downloads. Sem busca, mostra os mods mais baixados para aquela versão e loader.
- **Adicionar** baixa a versão compatível mais nova (prefere as "release") e também as **dependências obrigatórias**.
- **Adicionar .jar próprio** (ou arraste os .jar para a lista da direita).
- **Exportar .mrpack** gera um arquivo que abre no Peppa Client, no Modrinth App, no Prism e em outros launchers. Os .jar próprios vão dentro do arquivo. A pasta `config/` vai junto se você marcar a opção.

A lista do pack fica em `instances/<pack>/peppa-pack.json`.

#### Novo perfil

O botão **Novo perfil**, na aba Jogar, cria um perfil de qualquer versão do Minecraft com Forge, NeoForge, Fabric, Quilt ou Vanilla.

### Modo linha de comando (testes)

```powershell
.\build\install\PeppaClient\bin\PeppaClient.bat --javas
.\build\install\PeppaClient\bin\PeppaClient.bat --install v1201
.\build\install\PeppaClient\bin\PeppaClient.bat --launch v1201 --account Peppa --until "Sound engine started"
.\build\install\PeppaClient\bin\PeppaClient.bat --home "C:\Pasta Com Espaços" --launch v189
.\build\install\PeppaClient\bin\PeppaClient.bat --import "C:\Downloads\pack.mrpack"
.\build\install\PeppaClient\bin\PeppaClient.bat --login-microsoft
.\build\install\PeppaClient\bin\PeppaClient.bat --create-pack "Meu Pack" --mc 1.20.1 --loader fabric
.\build\install\PeppaClient\bin\PeppaClient.bat --add-mod meu-pack sodium
.\build\install\PeppaClient\bin\PeppaClient.bat --export meu-pack "C:\Users\voce\Desktop\Meu Pack.mrpack"
```

`--until TEXTO` fecha o jogo assim que TEXTO aparece no log (sai com código 0) e falha se não aparecer antes de `--timeout` segundos. O código de saída 3 indica que o Forge/Fabric reportou erro ao carregar os mods (por exemplo, uma dependência faltando).

### Onde ficam os dados

`%APPDATA%\.peppaclient` (ou a pasta definida em `PEPPA_HOME` ou `--home`):

| Pasta | Conteúdo |
| --- | --- |
| `config.json` | contas, perfis, Java e memória escolhidos, modo atual |
| `versions/`, `libraries/`, `assets/` | instalações compartilhadas |
| `instances/<perfil>/` | pasta do jogo de cada perfil (mods, mundos, opções) |
| `logs/launch-<data>-<perfil>.log` | um log por tentativa: Java usado, comando completo e saída do jogo |
| `logs/forge-install-*.log` | saída do instalador do Forge (modo novo) |

### Versões base

| Id | Versão | Java |
| --- | --- | --- |
| `v189` · `v1122` · `v1144` · `v1165` | 1.8.9 · 1.12.2 · 1.14.4 · 1.16.5 (Vanilla) | 8 |
| `v1182` · `v1201` | 1.18.2 · 1.20.1 (Vanilla) | 17 |
| `v1211` | 1.21.1 (Vanilla) | 21 |
| `vlatest` | Versão mais recente do Minecraft (Vanilla) | 25 |

As versões base são o Minecraft vanilla puro, sem mods. `vlatest` sempre acompanha a versão mais nova do Minecraft. Se você remover uma versão base, ela não volta sozinha.

O Java exigido vem do campo `javaVersion` do JSON da versão. Ele procura em `JAVA_HOME`, `Program Files\Java`, Adoptium, Zulu, Microsoft, Corretto e afins, e prefere o de 64 bits. **Se o Java certo não estiver instalado, o launcher baixa sozinho** do Eclipse Adoptium (Temurin), confere o SHA-256 e guarda em `runtime\java-<versão>` dentro da pasta de dados. No perfil dá para fixar outro `java.exe`, e essa escolha fica salva.

### Forge e o erro do installClient

- **Forge 47.2.0 (1.20.1):** roda o instalador oficial em modo headless (`--installClient <pasta>`). O instalador exige um `launcher_profiles.json` na pasta, que o launcher cria antes de rodar.
- **Forge 11.15.1.2318 (1.8.9):** o instalador antigo **não tem** `--installClient` e abriria a janela gráfica. Por isso o launcher lê o `install_profile.json`, extrai o JAR do Forge e grava o JSON da versão direto, sem rodar o instalador.

### Downloads

Cada arquivo é baixado como `.part`, continua de onde parou se a conexão cair (cabeçalho Range) e só é aceito depois de conferir o SHA-1. Se você fechar no meio, ao abrir de novo ele baixa só o que falta.
