package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * OptiFine em qualquer versão. O site do OptiFine não permite baixar automaticamente, então o usuário
 * baixa o .jar uma vez por versão e o launcher guarda em optifine/.
 * <ul>
 *   <li>Vanilla: vira a versão "1.20.1-OptiFine_HD_U_I6" (o "Patcher" do próprio OptiFine monta a biblioteca
 *   a partir do jar do jogo, e o jogo abre pelo LaunchWrapper com o OptiFineTweaker) — igual ao HMCL e ao Prism;</li>
 *   <li>Forge 1.8.9 a 1.12.2: o OptiFine é um mod comum, vai para mods/.</li>
 * </ul>
 */
public final class OptiFine {
    /** Nome da cópia que o launcher põe em mods/ (perfis Forge). Nunca entra em modpack exportado. */
    public static final String MOD_FILE = "OptiFine (Peppa Client).jar";
    private static final Pattern NAME = Pattern.compile(
            "OptiFine[ _]v?(\\d+\\.\\d+(?:\\.\\d+)?)_(HD_U_[A-Za-z0-9]+(?:_pre\\d+)?)", Pattern.CASE_INSENSITIVE);

    public record Jar(Path path, String mc, String edition) {
        public String versionId() {
            return mc + "-OptiFine_" + edition;
        }

        public String label() {
            return "OptiFine " + mc + " " + edition.replace('_', ' ');
        }
    }

    /** Falta o .jar do OptiFine para essa versão do jogo: a tela pede para o usuário baixar e escolher. */
    public static final class MissingException extends IOException {
        public final String mc;

        public MissingException(String mc) {
            super("Falta o OptiFine para a " + mc + ".");
            this.mc = mc;
        }
    }

    private OptiFine() {}

    public static Path dir(Dirs dirs) {
        return dirs.root.resolve("optifine");
    }

    /** Página oficial de downloads (o usuário baixa lá; não dá para baixar sozinho). */
    public static String downloadPage() {
        return "https://optifine.net/downloads";
    }

    /**
     * Página oficial do arquivo mais novo do OptiFine para essa versão do jogo (lida da lista de downloads
     * do site). O download em si fica com o usuário, na página do site, como o autor do OptiFine exige.
     * @return link da página do arquivo, ou null se o site não tiver OptiFine para essa versão
     */
    public static String filePage(String mc) throws IOException {
        java.net.http.HttpClient http = java.net.http.HttpClient.newBuilder()
                .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
                .connectTimeout(java.time.Duration.ofSeconds(15)).build();
        java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(downloadPage()))
                .timeout(java.time.Duration.ofSeconds(20)).header("User-Agent", Downloader.USER_AGENT).GET().build();
        String html;
        try {
            html = http.send(req, java.net.http.HttpResponse.BodyHandlers.ofString()).body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrompido", e);
        }
        return findFileLink(html, mc);
    }

    /** O primeiro link da versão na lista é o mais novo. "1.21.1_" não confunde com "1.21.11_". */
    static String findFileLink(String html, String mc) {
        Matcher m = Pattern.compile("adloadx\\?f=(OptiFine_" + Pattern.quote(mc) + "_HD_U_[A-Za-z0-9_]+\\.jar)").matcher(html);
        return m.find() ? "https://optifine.net/adloadx?f=" + m.group(1) : null;
    }

    /** Pasta Downloads do usuário (para onde o navegador baixa). */
    public static Path downloadsFolder() {
        return Path.of(System.getProperty("user.home"), "Downloads");
    }

    /**
     * Procura na pasta Downloads um OptiFine dessa versão que já terminou de baixar
     * (nome original, sem .crdownload/.part do lado, e tamanho parado).
     */
    public static Optional<Path> findDownloaded(Path folder, String mc) {
        if (!Files.isDirectory(folder)) return Optional.empty();
        Pattern name = Pattern.compile("OptiFine_" + Pattern.quote(mc) + "_HD_U_[A-Za-z0-9_]+( \\(\\d+\\))?\\.jar",
                Pattern.CASE_INSENSITIVE);
        try (Stream<Path> s = Files.list(folder)) {
            return s.filter(f -> name.matcher(f.getFileName().toString()).matches())
                    .filter(f -> !Files.exists(f.resolveSibling(f.getFileName() + ".crdownload"))
                            && !Files.exists(f.resolveSibling(f.getFileName() + ".part")))
                    .filter(OptiFine::finished)
                    .max(Comparator.comparingLong(OptiFine::modified));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** Arquivo completo: tamanho parado por meio segundo e abre como zip do OptiFine. */
    private static boolean finished(Path f) {
        try {
            long a = Files.size(f);
            Thread.sleep(500);
            if (a == 0 || a != Files.size(f)) return false;
            inspect(f);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Perfis em que o OptiFine funciona: vanilla em qualquer versão, Forge até a 1.12.2. */
    public static boolean supports(Profile p) {
        if (p == null || p.source != null) return false;
        if (!p.hasLoader()) return true;
        return "forge".equalsIgnoreCase(p.loader) && !p.isLatest() && compare(p.mcVersion, "1.12.2") <= 0;
    }

    /** Lê versão do jogo e edição do OptiFine pelo nome do arquivo ou pelo changelog dentro dele. */
    public static Jar inspect(Path jar) throws IOException {
        try (ZipFile z = new ZipFile(jar.toFile())) {
            if (z.getEntry("optifine/OptiFineTweaker.class") == null && z.getEntry("optifine/Installer.class") == null) {
                throw new IOException(jar.getFileName() + " não é um arquivo do OptiFine.");
            }
            Matcher m = NAME.matcher(jar.getFileName().toString());
            if (m.find()) return new Jar(jar, m.group(1), m.group(2).toUpperCase().replace("PRE", "pre"));
            ZipEntry ch = z.getEntry("changelog.txt");
            if (ch != null) {
                try (InputStream in = z.getInputStream(ch)) {
                    String head = new String(in.readNBytes(400), StandardCharsets.UTF_8);
                    m = NAME.matcher(head);
                    if (m.find()) return new Jar(jar, m.group(1), m.group(2));
                }
            }
        }
        throw new IOException("Não deu para descobrir a versão do OptiFine em " + jar.getFileName()
                + ". Use o arquivo com o nome original (ex.: OptiFine_1.20.1_HD_U_I6.jar).");
    }

    /** Guarda uma cópia em optifine/ com o nome padrão. */
    public static Jar importJar(Dirs dirs, Path src) throws IOException {
        Jar j = inspect(src);
        Files.createDirectories(dir(dirs));
        Path target = dir(dirs).resolve("OptiFine_" + j.mc() + "_" + j.edition() + ".jar");
        if (!src.toAbsolutePath().normalize().equals(target.toAbsolutePath().normalize())) {
            Files.copy(src, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return new Jar(target, j.mc(), j.edition());
    }

    /** OptiFine importado para essa versão do jogo (o mais recente, se tiver vários). */
    public static Optional<Jar> find(Dirs dirs, String mc) {
        return list(dirs).stream().filter(j -> j.mc().equals(mc))
                .max(Comparator.comparingLong(j -> modified(j.path())));
    }

    public static List<Jar> list(Dirs dirs) {
        List<Jar> out = new ArrayList<>();
        if (!Files.isDirectory(dir(dirs))) return out;
        try (Stream<Path> s = Files.list(dir(dirs))) {
            for (Path f : s.filter(x -> x.toString().toLowerCase().endsWith(".jar")).toList()) {
                try {
                    out.add(inspect(f));
                } catch (IOException ignored) {
                    // arquivo estranho na pasta: ignora
                }
            }
        } catch (IOException ignored) {
        }
        return out;
    }

    private static long modified(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    /**
     * Cria (ou atualiza) a versão "mc-OptiFine_edição" para jogar vanilla com OptiFine.
     * @param vanillaJar jar do jogo já baixado
     * @param java Java para rodar o Patcher do OptiFine
     * @return id da versão para abrir
     */
    public static String installVanilla(Dirs dirs, Jar j, Path vanillaJar, Path java, Progress pr) throws IOException {
        String libVersion = j.mc() + "_" + j.edition();
        String libRel = "optifine/OptiFine/" + libVersion + "/OptiFine-" + libVersion + ".jar";
        Path lib = dirs.libraries().resolve(libRel);
        JsonArray libs = new JsonArray();
        try (ZipFile z = new ZipFile(j.path().toFile())) {
            if (!Files.isRegularFile(lib)) {
                Files.createDirectories(lib.getParent());
                if (z.getEntry("optifine/Patcher.class") != null) {
                    pr.update("Preparando o OptiFine " + j.mc() + "…", -1);
                    runPatcher(java, vanillaJar, j.path(), lib, pr);
                } else {
                    Files.copy(j.path(), lib, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            libs.add(localLib("optifine:OptiFine:" + libVersion, libRel));
            // 1.13+: o OptiFine traz o próprio LaunchWrapper; antes disso usa o da Mojang
            ZipEntry lwTxt = z.getEntry("launchwrapper-of.txt");
            if (lwTxt != null) {
                String ver;
                try (InputStream in = z.getInputStream(lwTxt)) {
                    ver = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
                }
                String rel = "optifine/launchwrapper-of/" + ver + "/launchwrapper-of-" + ver + ".jar";
                Path lw = dirs.libraries().resolve(rel);
                ZipEntry lwJar = z.getEntry("launchwrapper-of-" + ver + ".jar");
                if (lwJar == null) throw new IOException("OptiFine sem o launchwrapper-of-" + ver + ".jar");
                if (!Files.isRegularFile(lw)) {
                    Files.createDirectories(lw.getParent());
                    try (InputStream in = z.getInputStream(lwJar)) {
                        Files.copy(in, lw, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                libs.add(localLib("optifine:launchwrapper-of:" + ver, rel));
            } else {
                JsonObject lw = new JsonObject();
                lw.addProperty("name", "net.minecraft:launchwrapper:1.12");
                lw.addProperty("url", "https://libraries.minecraft.net/");
                libs.add(lw);
            }
        }

        JsonObject parent = Json.read(dirs.versionJson(j.mc()));
        JsonObject v = new JsonObject();
        v.addProperty("id", j.versionId());
        v.addProperty("inheritsFrom", j.mc());
        v.addProperty("jar", j.mc());
        v.addProperty("type", "release");
        v.addProperty("mainClass", "net.minecraft.launchwrapper.Launch");
        v.add("libraries", libs);
        String oldArgs = Json.str(parent, "minecraftArguments");
        if (oldArgs != null) {
            v.addProperty("minecraftArguments", oldArgs + " --tweakClass optifine.OptiFineTweaker");
        } else {
            JsonObject args = new JsonObject();
            JsonArray game = new JsonArray();
            game.add("--tweakClass");
            game.add("optifine.OptiFineTweaker");
            args.add("game", game);
            v.add("arguments", args);
        }
        Json.write(dirs.versionJson(j.versionId()), v);
        pr.log("OptiFine pronto: " + j.label() + " (versão " + j.versionId() + ")");
        return j.versionId();
    }

    /** Biblioteca que já está no disco (sem URL: o launcher não tenta baixar). */
    private static JsonObject localLib(String name, String rel) {
        JsonObject a = new JsonObject();
        a.addProperty("path", rel);
        a.addProperty("url", "");
        JsonObject d = new JsonObject();
        d.add("artifact", a);
        JsonObject o = new JsonObject();
        o.addProperty("name", name);
        o.add("downloads", d);
        return o;
    }

    private static void runPatcher(Path java, Path base, Path optifine, Path out, Progress pr) throws IOException {
        Process proc = new ProcessBuilder(java.toString(), "-cp", optifine.toString(), "optifine.Patcher",
                base.toString(), optifine.toString(), out.toString()).redirectErrorStream(true).start();
        String log = new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (!proc.waitFor(5, TimeUnit.MINUTES)) {
                proc.destroyForcibly();
                throw new IOException("O Patcher do OptiFine demorou demais.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrompido", e);
        }
        if (proc.exitValue() != 0 || !Files.isRegularFile(out)) {
            Files.deleteIfExists(out);
            throw new IOException("O Patcher do OptiFine falhou: " + log.trim());
        }
        // O Patcher escreve uma linha por arquivo ("Mod: abc.class", "Same: …"): no log do launcher vai só o resumo
        // e o que parecer erro.
        Pattern perFile = Pattern.compile("^[A-Z][a-z]+: [^ ]+$"); // "Mod: x.class", "Same: assets/…"
        long files = log.lines().filter(l -> perFile.matcher(l.trim()).matches()).count();
        log.lines().map(String::trim).filter(l -> !l.isEmpty() && !perFile.matcher(l).matches())
                .limit(20).forEach(l -> pr.log("[optifine] " + l));
        pr.log("[optifine] " + files + " arquivos do jogo preparados");
    }

    /** Perfis Forge: põe (ou tira) a cópia do OptiFine em mods/. */
    public static void syncForgeMod(Profile p, Path gameDir, Dirs dirs, String mc) throws IOException {
        Path target = gameDir.resolve("mods").resolve(MOD_FILE);
        boolean want = p.optifine && supports(p) && p.hasLoader();
        if (!want) {
            Files.deleteIfExists(target);
            return;
        }
        Jar j = find(dirs, mc).orElseThrow(() -> new MissingException(mc));
        if (Files.exists(target) && Files.size(target) == Files.size(j.path())) return;
        Files.createDirectories(target.getParent());
        Files.copy(j.path(), target, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Compara versões do jogo ("1.8.9" &lt; "1.12.2" &lt; "1.20.1"). */
    public static int compareVersions(String a, String b) {
        return compare(a, b);
    }

    static int compare(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? parse(x[i]) : 0;
            int q = i < y.length ? parse(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s.replaceAll("\\D.*$", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
