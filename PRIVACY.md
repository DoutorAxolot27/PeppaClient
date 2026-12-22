# Privacidade · Privacy

**[Português](#português) · [English](#english)**

---

## Português

O Peppa Client é feito pela APSO Studio. Esta página explica o que o launcher guarda e manda para fora.

### No seu computador
Tudo fica na pasta de dados do launcher (`%APPDATA%\.peppaclient` no Windows): perfis, skins, configurações, logs e os tokens das contas (Microsoft e APSO). **Senhas nunca são guardadas.** No Windows, os tokens ficam cifrados (DPAPI): só o seu usuário, neste computador, consegue abrir. Os logs não levam a sessão do jogo, e-mails nem o seu nome de usuário do Windows; o seu nick do Minecraft e o que passa no chat do jogo aparecem. Nada disso sai do seu computador, a não ser o que está abaixo.

### Perfil APSO (opcional)
Só se você criar um Perfil APSO (aba Amigos). Ele é o mesmo para os apps da APSO Studio (Peppa Client, APSO Connect, Concord) e fica no [Supabase](https://supabase.com), na região de São Paulo.

| O que | Quem vê |
| --- | --- |
| E-mail e senha (a senha fica criptografada pelo Supabase) | Só o sistema de login. Ninguém vê o seu e-mail. |
| Apelido e o nick do Minecraft que você usa no launcher | Quem tem Perfil APSO (para poder te achar e adicionar) |
| Se você vincular a conta original do Minecraft: o nick e o UUID dela, com ✓ (a confirmação é feita pela Mojang; a sua senha e o token da conta Microsoft não passam pela APSO) | Quem tem Perfil APSO |
| Pedidos de amizade e lista de amigos | Só você e a outra pessoa |
| Status online ("Jogando 1.8.9", "No launcher") e quando foi visto por último | Só os seus amigos |

Para apagar a conta e tudo o que está ligado a ela, abra uma issue no [GitHub](https://github.com/DoutorAxolot27/PeppaClient/issues) (sem colocar seu e-mail lá) ou fale com a APSO Studio.

### Outros serviços
- **Microsoft / Xbox / Mojang**: login da conta original, skins e o jogo.
- **Modrinth e CurseForge**: busca e download de mods, shaders, texturas e mapas.
- **optifine.net**: lista de versões e download do OptiFine, quando você liga ele.
- **GitHub**: aviso de versão nova.

O launcher não tem anúncios nem coleta estatísticas de uso.

---

## English

Peppa Client is made by APSO Studio. This page explains what the launcher stores and what it sends out.

### On your computer
Everything stays in the launcher data folder (`%APPDATA%\.peppaclient` on Windows): profiles, skins, settings, logs and account tokens (Microsoft and APSO). **Passwords are never stored.** On Windows, tokens are encrypted (DPAPI): only your user on this computer can open them. Logs leave out the game session, emails and your Windows user name; your Minecraft name and the in-game chat do appear. None of it leaves your computer, except for what is listed below.

### APSO profile (optional)
Only if you create an APSO profile (Friends tab). It is shared by APSO Studio apps (Peppa Client, APSO Connect, Concord) and is hosted on [Supabase](https://supabase.com), in the São Paulo region.

| What | Who can see it |
| --- | --- |
| Email and password (the password is hashed by Supabase) | Only the login system. Nobody sees your email. |
| Username and the Minecraft name you use in the launcher | People with an APSO profile (so they can find and add you) |
| If you link your original Minecraft account: its name and UUID, with ✓ (Mojang does the check; your password and Microsoft token never go through APSO) | People with an APSO profile |
| Friend requests and friends list | Only you and the other person |
| Online status ("Playing 1.8.9", "In the launcher") and last seen time | Only your friends |

To delete your account and everything tied to it, open an issue on [GitHub](https://github.com/DoutorAxolot27/PeppaClient/issues) (without posting your email there) or contact APSO Studio.

### Other services
- **Microsoft / Xbox / Mojang**: original account login, skins and the game.
- **Modrinth and CurseForge**: searching and downloading mods, shaders, resource packs and maps.
- **optifine.net**: the list of versions and the OptiFine download, when you turn it on.
- **GitHub**: new version notice.

The launcher has no ads and does not collect usage statistics.
