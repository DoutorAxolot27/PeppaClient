# Site do conglomerado EMGN (com a APSO Studio dentro) — briefing para começar

Este arquivo é para abrir outro chat e construir o site. Ele traz tudo o que já foi decidido no Peppa Client
(cores, conta APSO no Supabase, regras de segurança), para o site combinar com o launcher e usar a mesma conta.

## 0. Escopo: site grande do grupo EMGN

O usuário quer um **site grande do conglomerado EMGN**, não só da APSO Studio. A APSO Studio (e os apps dela) é
**uma das marcas** do grupo; o site principal é o do EMGN, com uma área para cada empresa/estúdio.

**Primeiro passo do outro chat: entrevistar o usuário** (perguntas curtas, uma de cada vez, com opções quando der):
1. O que é o EMGN (o nome tem significado?) e qual a frase que resume o grupo.
2. Quais empresas, estúdios e marcas fazem parte (além da APSO Studio) e o que cada uma faz.
3. Logo e cores do EMGN (se não tiver, propor 2–3 opções; as cores da APSO/Peppa ficam na área da APSO).
4. Páginas que ele quer além do básico (ex.: sobre, equipe, notícias, contato, trabalhe conosco, loja).
5. Domínio: o usuário quer **internacional (sem .br)** e **um domínio só para o grupo**, com **subdomínios grátis**
   para cada marca (ex.: `apso.emgngroup.com`, `peppa.emgngroup.com`, `conta.emgngroup.com`).
   Em 2026-12-01: `emgn.com` e `emgn.net` já são de outra pessoa; `emgngroup.com`, `emgnglobal.com`,
   `emgnstudios.com`, `emgn.co`, `emgn.dev` e `emgn.io` estavam livres. Confirmar qual ele comprou.
   **Comprado (2026-12-01): `emgngroup.com`** na Hostinger (conta em reais, Pix), 1 ano, vence em
   **2027-12-01**, renovação automática desligada (lembrar o usuário antes). Hoje aponta para o
   estacionamento da Hostinger (`dns-parking.com`). As marcas ficam em **subdomínios** criados na Zona DNS da
   Hostinger: `apso.emgngroup.com`, `peppa.emgngroup.com`, `conta.emgngroup.com`, `dotohoz.emgngroup.com`…
   `apsostudio.com` **não** foi comprado (só se a APSO crescer; aí `apso.emgngroup.com` redireciona para ele).
   Não usar `.online`/`.xyz`/`.shop` baratos (renovação cara). Links relativos no código, sem endereço fixo.
   Depois de ligar o domínio: trocar o **Site URL** e as **Redirect URLs** do Supabase, e (opcional) e-mail grátis
   `voce@emgngroup.com` pelo **Zoho Mail Forever Free** e `no-reply@emgngroup.com` pelo **Resend** (SMTP do Supabase).
6. Se a conta (hoje "Conta APSO") deve virar **"Conta EMGN"** para todo o grupo. O banco já é genérico
   (status online por app), então só muda o nome nas telas.

**Estrutura sugerida** (ajustar depois da entrevista):
- `/` EMGN: o grupo, as marcas (cards), notícias, contato.
- `/apso` (ou `apso.` subdomínio): APSO Studio, com Peppa Client, APSO Connect e Concord (seções 2 a 4 abaixo).
- `/conta`: entrar / criar conta / amigos (seção 5).
- `/privacidade`: política de privacidade do grupo (partindo do `PRIVACY.md` do Peppa Client).

O resto deste arquivo descreve a parte da **APSO Studio** e da **conta**, que já existem.

> **Para quem for construir:** leia tudo antes de começar. O site é um **projeto separado**, numa pasta e num
> repositório próprios (não dentro de `Peppa Client`). Fale com o usuário em português do Brasil, simples e direto.
> Toda resposta sobre uma atualização termina com o comando para testar.

---

## 1. Quem é quem

- **APSO Studio**: o estúdio do usuário (GitHub: `DoutorAxolot27`).
- **Peppa Client**: launcher de Minecraft (JavaFX), já pronto e publicado em
  `https://github.com/DoutorAxolot27/PeppaClient` (releases com o `.exe` para Windows).
- **APSO Connect**: mod no estilo do Essential, com amigos e chat no jogo (ainda vai ser feito).
- **Concord**: app no estilo do Discord (ainda vai ser feito).
- **Conta APSO**: uma conta só para todos os apps acima, com a mesma lista de amigos (já funciona no Peppa Client).

## 2. O que o site precisa ter

### Primeira versão (estática)
1. **Início**: o que é a APSO Studio, com cards para Peppa Client, APSO Connect e Concord (os dois últimos com selo
   "em breve").
2. **Peppa Client**: o que ele faz, prints e um botão **Baixar para Windows** que aponta sempre para a versão mais
   nova. Use a API do GitHub no navegador:
   `GET https://api.github.com/repos/DoutorAxolot27/PeppaClient/releases/latest`, depois pegue o asset que termina em
   `-windows.zip`. Explique o aviso do Windows SmartScreen (ainda não tem certificado de assinatura de código:
   **Mais informações → Executar assim mesmo**).
3. **Privacidade**: o conteúdo de `PRIVACY.md` do repositório do Peppa Client (tem PT e EN).
4. **Idiomas**: português e inglês (botão PT/EN). Começar em PT.

### Segunda versão (com a conta APSO)
5. **Entrar / criar conta** no site, com a mesma conta do launcher.
6. **Confirmar e-mail** e **trocar senha** (página para onde os links do e-mail apontam).
7. **Minha conta**: apelido, nick do Minecraft, lista de amigos, pedidos (aceitar/recusar), sair.
8. Depois, quando o Concord existir: entrar no Concord pelo navegador.

## 3. Tecnologia recomendada

- **HTML + CSS + JavaScript puro** (ou Vite se crescer), sem servidor próprio.
- Hospedagem grátis no **GitHub Pages**, num repositório como `DoutorAxolot27/apso-site`.
  Endereço inicial: `https://doutoraxolot27.github.io/apso-site/`. Depois, o domínio próprio (seção 7).
- Conta APSO: biblioteca oficial `@supabase/supabase-js` v2 (pelo CDN `https://cdn.jsdelivr.net/npm/@supabase/supabase-js@2`
  ou instalada via npm se usar Vite).

## 4. Visual (mesmo do Peppa Client)

Fundo roxo bem escuro, botões com contorno e cantos arredondados, destaque em vermelho (Peppa) e azul (George),
roxo como cor principal de ação. Fonte: Segoe UI / sistema.

| Nome | Cor | Uso |
| --- | --- | --- |
| bg | `#27162a` | fundo |
| bg-deep | `#1b0e1e` | fundo mais escuro, rodapé |
| line | `rgba(255,255,255,0.09)` | bordas suaves |
| line-strong | `#563462` | bordas dos cards e campos |
| red | `#ff1654` | Peppa, destaques, botões de perigo |
| purple | `#7f47ff` | ação principal (botão Baixar, Entrar) |
| purple-hi | `#9466ff` | hover do roxo |
| blue | `#3a46ff` | George, mods |
| green | `#35e07a` | online |
| text | `#f5eeff` | texto |
| muted | `#b29cc6` | texto secundário |

- Pixels coloridos subindo devagar no fundo (como no launcher), discretos.
- Logo: o porco do Minecraft pintado de vermelho (Peppa) e azul (George). Os arquivos estão em
  `Peppa Client/src/main/resources/peppa/ui/icons/peppa.png` e `george.png` (copiar para o site).
- Rodapé: "APSO Studio · feito por DoutorAxolot27 · Não é afiliado à Mojang nem à Microsoft".
- Tem que funcionar bem no celular.

## 5. Conta APSO (Supabase) — já existe

- **Projeto**: `peppa-client`, organização **APSO Studio** (plano grátis), região São Paulo.
- **URL**: `https://nqcxmgevgdkaeoafnboz.supabase.co`
- **Chave pública (publishable)**: `sb_publishable_IUKAKJsodc8ncssyP-wRtA_uju34MKx`
  — é feita para ficar no site/app; quem protege os dados são as regras RLS.
- **Nunca** peça, use ou coloque no site a **senha do banco** nem a chave **secret / service_role**.
- O usuário roda os SQL no **SQL Editor** do painel do Supabase. O assistente escreve o SQL; não tem acesso ao painel.
- O banco foi criado com: Data API ligada, "grant automático para tabelas novas" **desligado** (cada tabela precisa de
  `grant` explícito) e **RLS ligado** em toda tabela nova.
- Confirmação de e-mail está **ligada**. O e-mail grátis do Supabase tem **limite de poucos e-mails por hora**;
  para uso real, configurar SMTP próprio (ex.: Resend, plano grátis) em Authentication → Emails → SMTP.

### Tabelas que já existem (arquivo `Peppa Client/supabase/schema.sql`)

```
profiles         id (= auth.users.id), username (3–16, A-Z 0-9 _, único sem maiúsculas), mc_name, created_at
                 RLS: quem está logado vê todos (para achar pelo apelido); cada um só edita o próprio mc_name
friend_requests  id, from_id, to_id, status ('pending' | 'accepted'), created_at, unique(from_id, to_id)
                 RLS: só os dois envolvidos veem; enviar só em meu nome; aceitar só quem recebeu; apagar qualquer um dos dois
presence         user_id, app ('peppa-client', 'apso-connect', 'concord'…), status, last_seen
                 RLS: só você e seus amigos (pedido aceito) veem
```

Funções:
- `username_available(name text) → boolean` (anon pode chamar)
- `heartbeat(app_name text, new_status text)` — "estou online neste app" (o site pode usar app `apso-site`)
- trigger `on_auth_user_created`: cria o perfil com o `username` vindo de `options.data.username` no cadastro

### Como o launcher faz (para o site fazer igual)
- Cadastro: `supabase.auth.signUp({ email, password, options: { data: { username }, emailRedirectTo } })`,
  checando antes `username_available`. Senha mínima: **8** caracteres.
- Login: `signInWithPassword`. Esqueci a senha: `resetPasswordForEmail(email, { redirectTo })`, depois
  `updateUser({ password })`.
- Amigos: ler `friend_requests` com os perfis embutidos
  (`sender:profiles!friend_requests_from_id_fkey(...)`, `receiver:profiles!friend_requests_to_id_fkey(...)`,
  e dentro do perfil `presence(app,status,last_seen)`).
- Online = `last_seen` nos últimos 150 segundos e `status` diferente de `'offline'`.
- O launcher manda os links do e-mail para `http://127.0.0.1:47878/apso` (página local dele). O site deve ter as
  próprias páginas (ex.: `/conta/confirmado` e `/conta/nova-senha`) e elas precisam entrar na lista
  **Authentication → URL Configuration → Redirect URLs** do Supabase. Quando o site estiver no ar, trocar o
  **Site URL** para o endereço do site.

### Nick do Minecraft verificado (✓) — já existe (2026-12-01)

Arquivos no Peppa Client: `supabase/002_minecraft_link.sql` e a Edge Function `supabase/functions/link-minecraft`
(já publicadas pelo usuário).

- `profiles` ganhou `mc_uuid`, `mc_verified` (boolean) e `renamed_from` (apelido antigo de quem perdeu o nome).
- **Quem vincula é o launcher** (ou, no futuro, o mod APSO Connect dentro do jogo): ele faz o "join" na Mojang com o
  token da conta original (o token nunca sai do PC) e chama `POST /functions/v1/link-minecraft`
  `{ mc_name, server_id }`; a função confere com `hasJoined` da Mojang e troca o `username` para o nick, com ✓.
  Quem tinha o apelido sem ser dono do nick vira `Nome_123` e recebe `renamed_from`.
- **O site não vincula** (no navegador não dá para pegar o token do Minecraft sem um login Microsoft feito no servidor;
  pode ser feito no futuro com uma Edge Function e o app do Azure). No site:
  - mostrar **✓** ao lado de quem tem `mc_verified = true` (na conta e na lista de amigos);
  - se `mc_verified`, deixar o campo "Minecraft name" **só leitura** (o banco já ignora mudanças de `mc_name` de
    quem tem ✓) com o texto "Verificado pelo Peppa Client";
  - se não, mostrar "Vincule o seu nick pelo Peppa Client (conta original) para ganhar o ✓";
  - se `renamed_from` estiver preenchido, avisar: "Seu apelido era X, mas o dono do nick do Minecraft vinculou a
    conta dele. Agora o seu apelido é Y."
  - o e-mail só aparece para a própria pessoa (nunca para amigos ou na busca).

## 6. Ordem sugerida

1. Criar o repositório `apso-site` e a estrutura (`index.html`, `peppa.html`, `privacidade.html`, `assets/`, `css/`, `js/`).
2. Fazer o visual (cores e componentes da seção 4) e as páginas estáticas em PT e EN.
3. Botão de download pela API do GitHub (com um link de reserva para a página de releases se a API falhar).
4. Publicar no GitHub Pages e conferir no celular.
5. Conta APSO: entrar, criar conta, confirmar e-mail, trocar senha, minha conta e amigos.
6. Domínio próprio (seção 7).

## 7. Domínio próprio

- Domínio não se compra "para sempre": é um aluguel por ano. Dá para pagar até 10 anos de uma vez e ligar a
  **renovação automática**. Se não renovar, ele expira e outra pessoa pode registrar.
- Opções (preços aproximados por ano):
  - **`.com.br`** no **registro.br**: cerca de R$ 40. Precisa de CPF (ou CNPJ); se o titular for menor de idade, o
    registro fica no nome de um responsável.
  - **`.com`** no **Cloudflare Registrar** (vende a preço de custo, ~US$ 10) ou no Porkbun.
  - `.dev`, `.gg` e outros custam mais (o `.gg` é bem mais caro).
- Para ligar no GitHub Pages: no repositório, Settings → Pages → **Custom domain**; no registro do domínio, criar os
  registros DNS que o GitHub mostrar (CNAME para `doutoraxolot27.github.io`, ou os registros A do GitHub para o
  domínio raiz) e ligar **Enforce HTTPS**.
- Depois de ligar: trocar **Site URL** e **Redirect URLs** no Supabase para o domínio novo, e (se quiser) usar o
  domínio no remetente dos e-mails pelo SMTP próprio (ex.: `no-reply@seu-dominio`).

## 8. Regras que valem sempre

- Nada de segredos no repositório (senha do banco, chave secret/service_role, tokens).
- Nunca colocar o e-mail pessoal do usuário em páginas, commits ou requisições.
- Antes de cada commit, conferir se não vai nenhum segredo.
- O site não pode se passar pela Mojang/Microsoft: sempre o aviso "Não é afiliado à Mojang nem à Microsoft".
- Downloads do Peppa Client só pelos releases oficiais do GitHub.
