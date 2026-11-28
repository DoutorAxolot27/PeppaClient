# Peppa Client

## Meu objetivo

Consolidar o launcher existente no Windows e preparar as próximas plataformas.

## Contexto (preencha antes de iniciar)

| Item | Valor |
| --- | --- |
| Pasta do código (repositório) | `<CAMINHO DO PROJETO>` |
| Java 8 instalado em | `<CAMINHO>` ou "não instalado, o launcher deve baixar" |
| Java 17 instalado em | `<CAMINHO>` ou "não instalado, o launcher deve baixar" |
| Pasta de dados do launcher (perfis, contas, instalações) | `<CAMINHO>` |
| Log ou mensagem do erro histórico de installClient | colar abaixo |

```
<COLE AQUI O ERRO DO installClient>
```

## Briefing

Quero continuar o Peppa Client, meu launcher de Minecraft Java para Windows, feito em JavaFX e Gradle. O nome é sempre Peppa Client.

- **Peppa Mode:** rosa e vermelho, voltado a PvP e servidores.
- **George Mode:** azul, voltado a mods e modpacks.
- Os dois modos são só tema e foco. Perfis, contas e instalações são os mesmos nos dois.

A base que conheço tem contas offline e dois perfis:

- 1.8.9 com Forge 11.15.1.2318 (esperado: Java 8)
- 1.20.1 com Forge 47.2.0 (esperado: Java 17)

Confirme no código o estado real e o executável Java que cada perfil usa de fato. Se algo divergir desta descrição, o código vale e a divergência deve ser reportada.

Quero escolher a conta, selecionar o perfil e entrar no jogo sem repetir configurações que já salvei.

## Etapas de desenvolvimento

### Etapa 1 — Windows: abrir os dois perfis (implementar e validar)

1. Abrir a 1.20.1 (Forge 47.2.0) pelo fluxo normal do launcher, até carregar um mundo.
2. Reproduzir o fluxo da 1.8.9 (Forge 11.15.1.2318).
3. Conferir a seleção do Java por perfil (8 para 1.8.9, 17 para 1.20.1) e garantir que a escolha fique salva.
4. Investigar o erro de installClient a partir do instalador efetivamente usado. Atenção: os instaladores antigos do Forge (linha 11.15.x) não têm o modo headless `--installClient` dos instaladores novos. Provavelmente a 1.8.9 precisa de outro caminho de instalação (extrair a `version.json` e as bibliotecas do instalador, ou montar a instalação manualmente).
5. Gravar um log por tentativa de lançamento em `logs/launch-<data>-<perfil>.log`, com o comando Java usado, o código de saída e o stderr.

### Etapa 2 — Windows: robustez (implementar e validar)

1. Instalação em pasta com espaços no caminho.
2. Abrir de novo depois da primeira instalação, sem baixar tudo outra vez.
3. Recuperar um download interrompido, sem arquivo corrompido nem reinstalação completa.
4. Confirmar que Peppa Mode e George Mode compartilham perfis, contas e instalações.

### Etapa 3 — Novas funções (por enquanto só planejar)

Escrever um plano para cada item abaixo, como uma entrega separada com testes próprios. Não implementar nesta fase.

- **Login Microsoft:** depende de um app registrado no Azure e da aprovação da Mojang para acesso à API do Minecraft. Essa parte fica comigo, e o plano deve listar o que eu preciso providenciar.
- **Modpacks:** quais formatos suportar (por exemplo CurseForge e Modrinth) e onde ficam no George Mode.
- **HUD com keystrokes integrado:** como entra em cada versão (mod próprio por versão do Forge?).
- **Executável para Windows:** jpackage ou equivalente, com o Java embutido.

### Etapa 4 — Linux e macOS (depois do Windows estável)

Centralizar diretórios, descoberta do Java e lançamento de processos numa camada por sistema. Planejar um pacote nativo por sistema e testar a instalação e a abertura do jogo em cada um.

### Android

Fica para uma avaliação separada, depois que o fluxo no PC estiver estável. Não faz parte deste briefing.

## Como verificar a entrega

| Teste | Evidência esperada |
| --- | --- |
| 1.20.1 no Windows | Mundo aberto a partir do perfil e log da tentativa em `logs/` |
| 1.8.9 no Windows | Mundo aberto a partir do perfil e log da tentativa em `logs/` |
| Java por perfil | O log mostra o caminho do Java 17 na 1.20.1 e do Java 8 na 1.8.9 |
| Pasta com espaços | Instalação e abertura funcionam num caminho como `C:\Jogos\Peppa Client\` |
| Download interrompido | Ao abrir de novo, o download continua e o jogo abre |
| Modos compartilhados | A mesma conta e o mesmo perfil aparecem no Peppa Mode e no George Mode |
| Linux e macOS (depois) | Pacote nativo, caminhos válidos e perfil iniciado em cada sistema |

## Primeira sessão

Comece pela Etapa 1, usando a pasta do código indicada no Contexto. Execute tudo o que der para validar nesta sessão. Ao concluir, informe:

- os arquivos alterados;
- como reproduzir cada teste;
- o primeiro ponto para retomar;
- os testes que ainda dependem de outro aparelho, sistema ou arquivo meu.

## Observações

- Contas offline servem para jogar sozinho e em servidores offline-mode. Se o launcher for distribuído, o caminho principal deve ser o login Microsoft.
- "Peppa" e "George" remetem à marca Peppa Pig. Para uso pessoal tudo bem. Reavaliar o nome antes de qualquer distribuição pública.
