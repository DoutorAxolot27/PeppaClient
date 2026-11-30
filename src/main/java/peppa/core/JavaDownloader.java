package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Baixa o Java que a versão do jogo pede (8, 17, 21, 25...) do Eclipse Adoptium (Temurin),
 * confere o SHA-256 e instala em &lt;pasta de dados&gt;/runtime/java-&lt;versão&gt;. O JavaFinder já procura lá.
 */
public final class JavaDownloader {
    private JavaDownloader() {}

    public static Path ensure(Dirs dirs, Downloader d, int major, Progress pr) throws IOException {
        Path home = dirs.root.resolve("runtime").resolve("java-" + major);
        Path exe = home.resolve("bin").resolve(OS.javaExecutable());
        if (Files.isRegularFile(exe)) return exe;
        if (OS.KIND != OS.Kind.WINDOWS) {
            throw new IOException("Instale o Java " + major + " (adoptium.net). O download automático por enquanto é só no Windows.");
        }
        String arch = System.getProperty("os.arch", "").contains("aarch64") ? "aarch64" : "x64";
        pr.update(I18n.t("progress.javaSearch", String.valueOf(major)), -1);
        String api = "https://api.adoptium.net/v3/assets/latest/" + major + "/hotspot?architecture=" + arch
                + "&image_type=jre&os=windows&vendor=eclipse";
        JsonArray assets = JsonParser.parseString(d.fetchString(api)).getAsJsonArray();
        if (assets.isEmpty()) throw new IOException("O Adoptium não tem Java " + major + " para este sistema.");
        JsonObject pkg = Json.obj(Json.obj(assets.get(0).getAsJsonObject(), "binary"), "package");
        String link = Json.str(pkg, "link");
        String sha256 = Json.str(pkg, "checksum");
        long size = Json.num(pkg, "size", 0);
        if (link == null || !link.endsWith(".zip")) throw new IOException("Pacote do Java " + major + " inesperado: " + link);

        Path runtime = dirs.root.resolve("runtime");
        Files.createDirectories(runtime);
        Path zip = runtime.resolve("java-" + major + ".zip");
        pr.update(I18n.t("progress.javaDownload", String.valueOf(major), String.valueOf(size / 1_000_000)), -1);
        d.download(new Downloader.Task(link, zip, null, size));
        if (sha256 != null && !sha256.equalsIgnoreCase(sha256(zip))) {
            Files.deleteIfExists(zip);
            throw new IOException("O Java " + major + " baixado veio corrompido (SHA-256 não confere). Tente de novo.");
        }

        pr.update(I18n.t("progress.javaInstall", String.valueOf(major)), -1);
        Path tmp = runtime.resolve("java-" + major + ".tmp");
        deleteTree(tmp);
        Files.createDirectories(tmp);
        try (ZipFile z = new ZipFile(zip.toFile())) {
            var en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                Path out = tmp.resolve(e.getName()).normalize();
                if (!out.startsWith(tmp)) throw new IOException("Arquivo inválido no pacote do Java");
                if (e.isDirectory()) {
                    Files.createDirectories(out);
                    continue;
                }
                Files.createDirectories(out.getParent());
                try (InputStream in = z.getInputStream(e)) {
                    Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        // O zip tem uma pasta raiz (ex.: jdk-21.0.5+11-jre); ela vira java-<versão>.
        Path root;
        try (Stream<Path> s = Files.list(tmp)) {
            root = s.filter(Files::isDirectory).findFirst().orElse(tmp);
        }
        deleteTree(home);
        Files.move(root, home);
        deleteTree(tmp);
        Files.deleteIfExists(zip);
        if (!Files.isRegularFile(exe)) throw new IOException("Java " + major + " instalado sem " + exe.getFileName());
        pr.log("Java " + major + " instalado em " + home);
        return exe;
    }

    private static String sha256(Path p) throws IOException {
        try (InputStream in = Files.newInputStream(p)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[1 << 16];
            int r;
            while ((r = in.read(buf)) > 0) md.update(buf, 0, r);
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void deleteTree(Path p) throws IOException {
        if (!Files.exists(p)) return;
        try (Stream<Path> s = Files.walk(p)) {
            for (Path x : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(x);
        }
    }
}
