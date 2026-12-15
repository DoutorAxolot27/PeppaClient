package peppa;

import peppa.core.Account;
import peppa.core.Config;
import peppa.core.Dirs;
import peppa.core.GameInstaller;
import peppa.core.GameLauncher;
import peppa.core.JavaFinder;
import peppa.core.LoaderVersions;
import peppa.core.MicrosoftAuth;
import peppa.core.ModpackCreator;
import peppa.core.ModpackImporter;
import peppa.core.ModrinthClient;
import peppa.core.Profile;
import peppa.core.Progress;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Modo linha de comando. Usa o mesmo config.json da interface. */
final class Cli {
    private Cli() {}

    static int run(Dirs dirs, List<String> args) throws Exception {
        Config cfg = Config.load(dirs);
        String cmd = args.get(0);
        switch (cmd) {
            case "--help" -> {
                System.out.println("""
                        PeppaClient [--home PASTA] [comando]
                          (sem comando)              abre a interface
                          --list                     perfis e contas
                          --javas                    Javas encontrados e o escolhido por perfil
                          --add-account NOME         cria conta offline
                          --install PERFIL           instala/verifica o perfil
                          --launch PERFIL [--account NOME] [--until TEXTO] [--timeout SEG]
                                                     instala, abre e (com --until) fecha ao ver TEXTO no log
                          --import ARQUIVO.zip [--base PERFIL]
                                                     importa modpack (Modrinth, CurseForge, Prism/MultiMC, zip)
                          --create-pack NOME [--mc 1.20.1] [--loader forge|neoforge|fabric|quilt] [--loader-version V]
                          --add-mod PERFIL SLUG      adiciona mod do Modrinth (+ dependências obrigatórias)
                          --export PERFIL ARQ.mrpack [--config]
                          --login-microsoft          login de conta original (precisa de msaClientId)
                          --set msaClientId|curseforgeApiKey VALOR
                        """);
                return 0;
            }
            case "--set" -> {
                String k = args.get(1);
                String v = args.size() > 2 ? args.get(2) : null;
                switch (k) {
                    case "msaClientId" -> cfg.msaClientId = v;
                    case "curseforgeApiKey" -> cfg.curseforgeApiKey = v;
                    default -> {
                        System.err.println("Chave desconhecida: " + k);
                        return 2;
                    }
                }
                cfg.save(dirs);
                System.out.println(k + " salvo.");
                return 0;
            }
            case "--login-microsoft" -> {
                MicrosoftAuth auth = new MicrosoftAuth(cfg.msaClientId());
                MicrosoftAuth.DeviceCode dc = auth.start();
                System.out.println("Abra " + dc.verificationUri() + " e digite o código: " + dc.userCode());
                Account a = auth.waitForLogin(dc, () -> false, Progress.CONSOLE);
                cfg.putMicrosoft(a);
                cfg.save(dirs);
                System.out.println("Conta Microsoft adicionada: " + a);
                return 0;
            }
            case "--create-pack" -> {
                String mc = opt(args, "--mc") == null ? "1.20.1" : opt(args, "--mc");
                String loader = opt(args, "--loader") == null ? "forge" : opt(args, "--loader");
                GameInstaller gi = new GameInstaller(dirs);
                String lv = opt(args, "--loader-version");
                if (lv == null && !"vanilla".equals(loader)) lv = LoaderVersions.recommended(gi.downloader(), loader, mc);
                Profile p = creator(dirs, gi).create(cfg, args.get(1), mc, loader, lv);
                System.out.println("Modpack criado: " + p.id + " — " + p.describe());
                return 0;
            }
            case "--add-mod" -> {
                Profile p = cfg.profile(args.get(1));
                if (p == null) {
                    System.err.println("Perfil não encontrado: " + args.get(1));
                    return 2;
                }
                var added = creator(dirs, new GameInstaller(dirs)).addMod(p, args.get(2), Progress.CONSOLE);
                for (var e : added) System.out.println("+ " + e.title + " " + e.versionNumber + (e.dependency ? " (dependência)" : ""));
                return 0;
            }
            case "--export" -> {
                Profile p = cfg.profile(args.get(1));
                if (p == null) {
                    System.err.println("Perfil não encontrado: " + args.get(1));
                    return 2;
                }
                creator(dirs, new GameInstaller(dirs)).export(p, java.nio.file.Path.of(args.get(2)), args.contains("--config"));
                System.out.println("Exportado: " + args.get(2));
                return 0;
            }
            case "--import" -> {
                Profile base = opt(args, "--base") == null ? null : cfg.profile(opt(args, "--base"));
                var importer = new ModpackImporter(dirs, new GameInstaller(dirs).downloader());
                var r = importer.importPack(java.nio.file.Path.of(args.get(1)), cfg, base, Progress.CONSOLE);
                System.out.println("Perfil criado: " + r.profile().id + " — " + r.profile().name + " — "
                        + r.profile().describe() + " [" + r.source().label + "], " + r.downloaded() + " arquivo(s) baixado(s)");
                for (var m : r.manual()) System.out.println("  manual: " + m.folder() + "/ " + m.name() + " — " + m.link());
                return 0;
            }
            case "--import-link" -> {
                // Technic ou ATLauncher pelo link ou nome: --import-link "https://www.technicpack.net/modpack/…"
                var importer = new ModpackImporter(dirs, new GameInstaller(dirs).downloader());
                var r = importer.importOnline(args.get(1), cfg, Progress.CONSOLE);
                System.out.println("Perfil criado: " + r.profile().id + " — " + r.profile().name + " — "
                        + r.profile().describe() + " [" + r.source().label + "], " + r.downloaded() + " arquivo(s) baixado(s)");
                for (var m : r.manual()) System.out.println("  manual: " + m.folder() + "/ " + m.name() + " — " + m.link());
                return 0;
            }
            case "--list" -> {
                System.out.println("Pasta: " + dirs.root);
                for (Profile p : cfg.profiles) System.out.println("perfil " + p.id + " — " + p.name + " — " + p.describe());
                for (Account a : cfg.accounts) System.out.println("conta  " + a);
                return 0;
            }
            case "--javas" -> {
                var all = JavaFinder.discover(dirs);
                all.forEach(j -> System.out.println("encontrado: " + j));
                for (Profile p : cfg.profiles) {
                    int req = JavaFinder.guessRequired(p.mcVersion);
                    System.out.println(p.id + " (pede Java " + req + ") → "
                            + JavaFinder.pick(all, req).map(Object::toString).orElse("NENHUM"));
                }
                return 0;
            }
            case "--add-account" -> {
                String name = args.get(1);
                if (!Account.validName(name)) {
                    System.err.println("Nome inválido (3-16 letras, números ou _)");
                    return 2;
                }
                Account a = cfg.addOffline(name);
                cfg.selectedAccount = a.uuid;
                cfg.save(dirs);
                System.out.println("Conta: " + a + " uuid " + a.uuid);
                return 0;
            }
            case "--install", "--launch" -> {
                Profile p = cfg.profile(args.get(1));
                if (p == null) {
                    System.err.println("Perfil não encontrado: " + args.get(1));
                    return 2;
                }
                GameInstaller installer = new GameInstaller(dirs);
                long t0 = System.currentTimeMillis();
                String id = installer.ensureInstalled(p, Progress.CONSOLE);
                System.out.printf("Instalado: %s (%.1fs)%n", id, (System.currentTimeMillis() - t0) / 1000.0);
                if (cmd.equals("--install")) return 0;
                return launch(dirs, cfg, p, id, installer, args);
            }
            default -> {
                System.err.println("Comando desconhecido: " + cmd + " (use --help)");
                return 2;
            }
        }
    }

    private static int launch(Dirs dirs, Config cfg, Profile p, String id, GameInstaller installer, List<String> args)
            throws Exception {
        String accountName = opt(args, "--account");
        String until = opt(args, "--until");
        long timeout = Long.parseLong(opt(args, "--timeout") == null ? "600" : opt(args, "--timeout"));
        Account a = accountName != null ? cfg.addOffline(accountName) : cfg.selectedAccountOrFirst();
        if (a == null) a = cfg.addOffline("PeppaPlayer");
        cfg.selectedAccount = a.uuid;
        cfg.save(dirs);
        cfg.refreshIfMicrosoft(a, dirs, Progress.CONSOLE);

        CountDownLatch seen = new CountDownLatch(1);
        AtomicBoolean matched = new AtomicBoolean();
        AtomicBoolean modError = new AtomicBoolean();
        GameLauncher launcher = new GameLauncher(dirs, installer);
        GameLauncher.Launched l = launcher.launch(p, a, id, Progress.CONSOLE, line -> {
            System.out.println("[jogo] " + line);
            if (GameLauncher.isModLoadingError(line)) modError.set(true);
            if (until != null && line.contains(until)) {
                matched.set(true);
                seen.countDown();
            }
        });
        System.out.println("Java usado: " + l.java());
        l.process().onExit().thenRun(seen::countDown);
        seen.await(timeout, TimeUnit.SECONDS);
        if (until != null && l.process().isAlive()) {
            System.out.println(matched.get() ? "OK: \"" + until + "\" apareceu no log. Fechando o jogo."
                    : "Tempo esgotado sem ver \"" + until + "\". Fechando o jogo.");
            l.process().descendants().forEach(ProcessHandle::destroy);
            l.process().destroy();
            l.process().waitFor(20, TimeUnit.SECONDS);
            if (l.process().isAlive()) l.process().destroyForcibly();
        } else {
            l.process().waitFor();
        }
        System.out.println("Log: " + l.log());
        if (modError.get()) {
            System.out.println("FALHA: o loader reportou erro ao carregar os mods (veja o log).");
            return 3;
        }
        if (until != null) return matched.get() ? 0 : 1;
        return l.process().exitValue();
    }

    private static ModpackCreator creator(Dirs dirs, GameInstaller gi) {
        return new ModpackCreator(dirs, gi.downloader(), new ModrinthClient());
    }

    private static String opt(List<String> args, String name) {
        int i = args.indexOf(name);
        return i >= 0 && i + 1 < args.size() ? args.get(i + 1) : null;
    }
}
