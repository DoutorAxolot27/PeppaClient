package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Monta o comando Java a partir do JSON da versão e abre o jogo, gravando um log por tentativa. */
public final class GameLauncher {
    public static final String NAME = "PeppaClient";
    /** Versão do launcher; ver {@link AppInfo#VERSION}. */
    public static final String VERSION = AppInfo.VERSION;

    /**
     * Os mesmos ajustes do Java que o launcher oficial da Mojang usa: coletor G1 com pausas curtas.
     * Sem isso o Java 8 usa o coletor antigo, que congela o jogo por instantes (as "travadinhas").
     * Funciona do Java 8 ao 25.
     */
    static final List<String> PERFORMANCE_FLAGS = List.of(
            "-XX:+UnlockExperimentalVMOptions", "-XX:+UseG1GC", "-XX:G1NewSizePercent=20",
            "-XX:G1ReservePercent=20", "-XX:MaxGCPauseMillis=50", "-XX:G1HeapRegionSize=32M");
    private static final Pattern VAR = Pattern.compile("\\$\\{([A-Za-z0-9_]+)}");

    /** Linha de saída que indica que o Forge/Fabric não conseguiu carregar os mods (ex.: dependência faltando). */
    public static boolean isModLoadingError(String line) {
        return line.contains("ModLoadingException") || line.contains("Error during pre-loading phase")
                || line.contains("Missing or unsupported mandatory dependencies")
                || line.contains("Incompatible mods found") || line.contains("Mod resolution failed");
    }

    /** outputDone termina quando a última linha do jogo foi lida (um pouco depois de o processo fechar). */
    public record Launched(Process process, Path log, JavaFinder.JavaInstall java, List<String> command,
                           java.util.concurrent.CompletableFuture<Void> outputDone) {}

    private final Dirs dirs;
    private final GameInstaller installer;

    public GameLauncher(Dirs dirs, GameInstaller installer) {
        this.dirs = dirs;
        this.installer = installer;
    }

    /** Java que este perfil vai usar: o escolhido no perfil ou o automático pela versão. */
    public JavaFinder.JavaInstall chooseJava(Profile p, int required, Progress pr) throws IOException {
        if (p.javaPath != null && !p.javaPath.isBlank()) {
            Path exe = Path.of(p.javaPath);
            if (!Files.isRegularFile(exe)) throw new IOException(I18n.t("err.java") + " (" + exe + ")");
            JavaFinder.JavaInstall j = JavaFinder.inspect(exe)
                    .orElse(new JavaFinder.JavaInstall(exe, -1, "desconhecida", true));
            if (j.major() != required && !(required >= 16 && j.major() > required)) {
                pr.log("[aviso] " + p.name + " pede Java " + required + ", mas o perfil está com Java " + j.major());
            }
            return j;
        }
        var found = JavaFinder.pick(JavaFinder.discover(dirs), required);
        if (found.isPresent()) return found.get();
        // Não tem o Java certo no PC: baixa do Adoptium e guarda na pasta do launcher.
        // Java 16 (só a 1.17) saiu de linha e o Adoptium nem tem JRE dele: baixa o 17, que roda igual.
        int download = required == 16 ? 17 : required;
        pr.log("Nenhum Java " + required + " no computador; baixando o Java " + download + " automaticamente.");
        Path exe = JavaDownloader.ensure(dirs, installer.downloader(), download, pr);
        return JavaFinder.inspect(exe).orElseThrow(() -> new IOException("Java " + download + " baixado não abriu: " + exe));
    }

    public Launched launch(Profile p, Account a, String versionId, Progress pr, Consumer<String> gameOutput)
            throws IOException {
        return launch(p, a, versionId, null, pr, gameOutput);
    }

    /**
     * @param joinServer "host" ou "host:porta" para entrar direto num servidor ao abrir (pode ser null).
     *                   1.20+ usa --quickPlayMultiplayer; versões antigas usam --server/--port.
     */
    public Launched launch(Profile p, Account a, String versionId, String joinServer, Progress pr,
                           Consumer<String> gameOutput) throws IOException {
        JsonObject v = installer.resolver().loadMerged(versionId);
        int required = VersionResolver.requiredJava(v);
        JavaFinder.JavaInstall java = chooseJava(p, required, pr);

        Path gameDir = p.gameDir(dirs);
        Files.createDirectories(gameDir);
        AutoMods.syncSkin(p, a, dirs, new SkinService(dirs), pr);
        PeppaModInstaller.sync(p, gameDir, pr);
        SharedData.prepare(p, gameDir, dirs, pr);
        OptiFine.syncForgeMod(p, gameDir, dirs, p.isLatest() ? installer.resolveMc(p) : p.mcVersion);
        Path natives = dirs.version(versionId).resolve("natives");

        List<String> classpath = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        List<Libraries.Lib> nativeLibs = new ArrayList<>();
        for (Libraries.Lib l : Libraries.resolve(v, dirs)) {
            if (l.natives()) {
                nativeLibs.add(l);
            } else if (Files.isRegularFile(l.path()) && seen.add(l.path().toString())) {
                classpath.add(l.path().toString());
            } else if (!Files.isRegularFile(l.path()) && !l.optional()) {
                throw new IOException("Biblioteca ausente: " + l.path());
            }
        }
        classpath.add(installer.clientJar(v, versionId).toString());
        extractNatives(nativeLibs, natives);

        Path assetsRoot = installer.prepareLegacyAssets(v, gameDir);
        JsonObject ai = Json.obj(v, "assetIndex");
        String indexName = ai != null ? Json.str(ai, "id") : Json.str(v, "assets");

        Map<String, String> vars = new HashMap<>();
        vars.put("auth_player_name", a.username);
        vars.put("version_name", versionId);
        vars.put("game_directory", gameDir.toString());
        vars.put("assets_root", dirs.assets().toString());
        vars.put("game_assets", assetsRoot.toString());
        vars.put("assets_index_name", indexName == null ? "legacy" : indexName);
        vars.put("auth_uuid", a.uuid.replace("-", ""));
        boolean msa = a.isMicrosoft();
        if (msa && (a.accessToken == null || a.accessExpiresAt <= System.currentTimeMillis() / 1000)) {
            throw new IOException("Login Microsoft de " + a.username + " expirou. Entre de novo.");
        }
        String token = msa ? a.accessToken : "0";
        vars.put("auth_access_token", token);
        vars.put("auth_session", msa ? "token:" + token + ":" + a.uuid.replace("-", "") : "0");
        vars.put("auth_xuid", msa && a.xuid != null ? a.xuid : "0");
        vars.put("clientid", "0");
        vars.put("user_type", msa ? "msa" : "legacy");
        vars.put("user_properties", "{}");
        vars.put("version_type", NAME);
        vars.put("natives_directory", natives.toString());
        vars.put("launcher_name", NAME);
        vars.put("launcher_version", VERSION);
        vars.put("classpath", String.join(File.pathSeparator, classpath));
        vars.put("classpath_separator", File.pathSeparator);
        vars.put("library_directory", dirs.libraries().toString());

        List<String> cmd = new ArrayList<>();
        cmd.add(java.executable().toString());
        cmd.add("-Xmx" + p.maxMemoryMb + "M");
        cmd.add("-Xms" + Math.min(1024, p.maxMemoryMb) + "M");
        cmd.addAll(PERFORMANCE_FLAGS);
        JsonObject args = Json.obj(v, "arguments");
        if (args != null && Json.arr(args, "jvm") != null) {
            cmd.addAll(expand(Json.arr(args, "jvm"), vars));
        } else {
            cmd.add("-Djava.library.path=" + natives);
            cmd.add("-Dminecraft.launcher.brand=" + NAME);
            cmd.add("-Dminecraft.launcher.version=" + VERSION);
            cmd.add("-cp");
            cmd.add(vars.get("classpath"));
        }
        cmd.add(Json.str(v, "mainClass"));
        if (args != null && Json.arr(args, "game") != null) {
            cmd.addAll(expand(Json.arr(args, "game"), vars));
        } else if (Json.str(v, "minecraftArguments") != null) {
            for (String s : Json.str(v, "minecraftArguments").trim().split("\\s+")) cmd.add(substitute(s, vars));
        }
        if (joinServer != null && !joinServer.isBlank()) {
            String addr = joinServer.trim();
            boolean modern = args != null && args.toString().contains("quickPlayMultiplayer");
            if (modern) {
                cmd.add("--quickPlayMultiplayer");
                cmd.add(addr);
            } else {
                int c = addr.lastIndexOf(':');
                cmd.add("--server");
                cmd.add(c > 0 ? addr.substring(0, c) : addr);
                cmd.add("--port");
                cmd.add(c > 0 ? addr.substring(c + 1) : "25565");
            }
        }

        Path log = openLog(p, a, versionId, java, required, gameDir, cmd);
        pr.log("Log desta tentativa: " + log);
        pr.update(I18n.t("progress.opening", p.name, String.valueOf(java.major())), -1);

        long startedAt = System.currentTimeMillis();
        Process proc = new ProcessBuilder(cmd).directory(gameDir.toFile()).redirectErrorStream(true).start();
        // jogo fechou: a lista de servidores (se mudou) passa a valer para todas as versões
        proc.onExit().thenRun(() -> SharedData.finish(p, gameDir, dirs, startedAt));
        return new Launched(proc, log, java, cmd, pump(proc, log, gameOutput));
    }

    private Path openLog(Profile p, Account a, String versionId, JavaFinder.JavaInstall java, int required,
                         Path gameDir, List<String> cmd) throws IOException {
        Files.createDirectories(dirs.logs());
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        Path log = dirs.logs().resolve("launch-" + ts + "-" + p.id + ".log");
        StringBuilder sb = new StringBuilder();
        sb.append("=== Peppa Client ").append(VERSION).append(" — tentativa de lançamento ===\n");
        sb.append("Data:      ").append(LocalDateTime.now()).append('\n');
        sb.append("Perfil:    ").append(p.name).append(" (").append(p.id).append(")\n");
        sb.append("Versão:    ").append(versionId).append('\n');
        sb.append("Conta:     ").append(a.username).append(" [").append(a.type).append("]\n");
        sb.append("Java:      ").append(java.executable()).append('\n');
        sb.append("Java ver.: ").append(java.version()).append(" (major ").append(java.major())
                .append(", exigido ").append(required).append(")\n");
        sb.append("Pasta:     ").append(gameDir).append('\n');
        sb.append("Comando:\n");
        // O token do Minecraft nunca vai para o log.
        boolean hideNext = false;
        for (String c : cmd) {
            sb.append("  ").append(hideNext ? "********" : c).append('\n');
            hideNext = Set.of("--accessToken", "--session", "--uuid", "--xuid").contains(c);
        }
        sb.append("=== Saída do jogo ===\n");
        Files.writeString(log, Privacy.clean(sb.toString()), StandardCharsets.UTF_8);
        return log;
    }

    private static java.util.concurrent.CompletableFuture<Void> pump(Process proc, Path log, Consumer<String> out) {
        var done = new java.util.concurrent.CompletableFuture<Void>();
        Thread t = new Thread(() -> {
            try (InputStream in = proc.getInputStream();
                 BufferedReader r = new BufferedReader(new InputStreamReader(in, Charset.defaultCharset()));
                 BufferedWriter w = Files.newBufferedWriter(log, StandardCharsets.UTF_8,
                         java.nio.file.StandardOpenOption.APPEND)) {
                String line;
                while ((line = r.readLine()) != null) {
                    line = Privacy.clean(line); // a 1.8.9 escreve a sessão da conta no log
                    w.write(line);
                    w.newLine();
                    w.flush();
                    if (out != null) out.accept(line);
                }
                int code = proc.waitFor();
                w.write("=== Jogo encerrado, código de saída " + code + " ===");
                w.newLine();
            } catch (IOException | InterruptedException ignored) {
            } finally {
                done.complete(null);
            }
        }, "peppa-game-output");
        t.setDaemon(true);
        t.start();
        return done;
    }

    private static List<String> expand(JsonArray arr, Map<String, String> vars) {
        List<String> out = new ArrayList<>();
        for (JsonElement el : arr) {
            if (el.isJsonPrimitive()) {
                out.add(substitute(el.getAsString(), vars));
                continue;
            }
            JsonObject o = el.getAsJsonObject();
            if (!Rules.allowed(Json.arr(o, "rules"))) continue;
            JsonElement value = o.get("value");
            if (value.isJsonArray()) for (JsonElement x : value.getAsJsonArray()) out.add(substitute(x.getAsString(), vars));
            else out.add(substitute(value.getAsString(), vars));
        }
        return out;
    }

    static String substitute(String s, Map<String, String> vars) {
        Matcher m = VAR.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = vars.get(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(v != null ? v : m.group(0)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static void extractNatives(List<Libraries.Lib> libs, Path dir) throws IOException {
        if (Files.exists(dir)) {
            try (Stream<Path> s = Files.walk(dir)) {
                for (Path p : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            } catch (IOException ignored) {
                // DLL presa por um jogo ainda aberto: mantém o que já estava extraído.
            }
        }
        Files.createDirectories(dir);
        for (Libraries.Lib l : libs) {
            if (!Files.isRegularFile(l.path())) continue;
            try (ZipFile zip = new ZipFile(l.path().toFile())) {
                var entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    if (e.isDirectory() || l.extractExclude().stream().anyMatch(x -> e.getName().startsWith(x))) continue;
                    Path dst = dir.resolve(e.getName()).normalize();
                    if (!dst.startsWith(dir) || Files.exists(dst)) continue;
                    Files.createDirectories(dst.getParent());
                    try (InputStream in = zip.getInputStream(e)) {
                        Files.copy(in, dst, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
    }
}
