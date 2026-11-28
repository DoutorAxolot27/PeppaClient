package peppa.core;

import com.google.gson.JsonObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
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
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Instala o Forge a partir do instalador oficial.
 *
 * <p>Instaladores novos (1.13+, ex. 47.2.0) rodam em modo headless com {@code --installClient}.
 * Instaladores antigos (ex. 11.15.1.2318 da 1.8.9) NÃO têm esse modo: abrem a janela gráfica.
 * Para eles o launcher lê o install_profile.json e extrai o JAR do Forge diretamente.</p>
 */
public final class ForgeInstaller {
    private static final String MARKER = ".peppa-installed";

    private final Dirs dirs;
    private final Downloader downloader;

    public ForgeInstaller(Dirs dirs, Downloader downloader) {
        this.dirs = dirs;
        this.downloader = downloader;
    }

    /** Retorna o id da versão Forge instalada (nome da pasta em versions/). */
    public String install(String mc, String forge, Path javaForInstaller, Progress pr) throws IOException {
        return install("forge", mc, forge, javaForInstaller, pr);
    }

    /** loader = "forge" ou "neoforge". */
    public String install(String loader, String mc, String version, Path javaForInstaller, Progress pr)
            throws IOException {
        pr.update("Baixando instalador do " + ("neoforge".equals(loader) ? "NeoForge " : "Forge ") + version, -1);
        Path installer = "neoforge".equals(loader) ? downloadNeoForgeInstaller(mc, version) : downloadInstaller(mc, version);
        pr.log("Instalador do Forge: " + installer);
        JsonObject profile;
        try (ZipFile zip = new ZipFile(installer.toFile())) {
            ZipEntry e = zip.getEntry("install_profile.json");
            if (e == null) throw new IOException("Instalador sem install_profile.json: " + installer);
            try (InputStream in = zip.getInputStream(e)) {
                profile = Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
            if (profile.has("versionInfo") && profile.has("install")) {
                return installLegacy(zip, profile, mc, pr);
            }
        }
        return installModern(installer, profile, javaForInstaller, pr);
    }

    private Path downloadInstaller(String mc, String forge) throws IOException {
        IOException last = null;
        // 1.20.1 usa "1.20.1-47.2.0"; a 1.8.9 usa "1.8.9-11.15.1.2318-1.8.9".
        for (String full : List.of(mc + "-" + forge, mc + "-" + forge + "-" + mc)) {
            String rel = "net/minecraftforge/forge/" + full + "/forge-" + full + "-installer.jar";
            Path target = dirs.libraries().resolve(rel);
            try {
                downloader.download(new Downloader.Task(Maven.FORGE + rel, target, null, 0));
                return target;
            } catch (Downloader.HttpStatusException e) {
                last = e;
            }
        }
        throw new IOException("Instalador do Forge " + mc + "-" + forge + " não encontrado", last);
    }

    /** NeoForge 1.20.1 ainda se chama "forge" no maven; 1.20.2+ usa o artefato "neoforge". */
    private Path downloadNeoForgeInstaller(String mc, String version) throws IOException {
        String repo = "https://maven.neoforged.net/releases/";
        String rel = "1.20.1".equals(mc)
                ? "net/neoforged/forge/" + mc + "-" + version + "/forge-" + mc + "-" + version + "-installer.jar"
                : "net/neoforged/neoforge/" + version + "/neoforge-" + version + "-installer.jar";
        Path target = dirs.libraries().resolve(rel);
        downloader.download(new Downloader.Task(repo + rel, target, null, 0));
        return target;
    }

    private String installLegacy(ZipFile zip, JsonObject profile, String mc, Progress pr) throws IOException {
        JsonObject vi = Json.obj(profile, "versionInfo").deepCopy();
        JsonObject inst = Json.obj(profile, "install");
        String id = Json.str(vi, "id");
        if (!vi.has("inheritsFrom")) vi.addProperty("inheritsFrom", mc);
        if (!vi.has("jar")) vi.addProperty("jar", Json.str(vi, "inheritsFrom"));
        pr.log("Forge antigo (sem --installClient): extraindo " + Json.str(inst, "filePath"));

        Path lib = dirs.libraries().resolve(Maven.path(Json.str(inst, "path")));
        ZipEntry jar = zip.getEntry(Json.str(inst, "filePath"));
        if (jar == null) throw new IOException("JAR do Forge ausente no instalador: " + Json.str(inst, "filePath"));
        if (!Files.isRegularFile(lib) || Files.size(lib) != jar.getSize()) {
            Files.createDirectories(lib.getParent());
            Path tmp = lib.resolveSibling(lib.getFileName() + ".part");
            try (InputStream in = zip.getInputStream(jar)) {
                Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(tmp, lib, StandardCopyOption.REPLACE_EXISTING);
        }
        Json.write(dirs.versionJson(id), vi);
        return id;
    }

    private String installModern(Path installer, JsonObject profile, Path java, Progress pr) throws IOException {
        String id = Json.str(profile, "version");
        if (id == null) throw new IOException("install_profile.json sem campo version");
        Path marker = dirs.version(id).resolve(MARKER);
        if (Files.exists(marker) && Files.exists(dirs.versionJson(id))) return id;

        // O instalador recusa pastas sem launcher_profiles.json (erro comum no installClient).
        Path lp = dirs.root.resolve("launcher_profiles.json");
        if (!Files.exists(lp)) Files.writeString(lp, "{\"profiles\":{}}");

        Files.createDirectories(dirs.logs());
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        Path log = dirs.logs().resolve("forge-install-" + ts + "-" + id + ".log");
        List<String> cmd = List.of(java.toString(), "-Djava.awt.headless=true", "-jar", installer.toString(),
                "--installClient", dirs.root.toString());
        pr.update("Instalando Forge " + id + " (pode levar alguns minutos)", -1);
        pr.log("Comando: " + String.join(" ", cmd));
        pr.log("Log do instalador: " + log);

        ProcessBuilder pb = new ProcessBuilder(cmd).directory(installer.getParent().toFile()).redirectErrorStream(true);
        Process p = pb.start();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.defaultCharset()));
             BufferedWriter w = Files.newBufferedWriter(log, StandardCharsets.UTF_8)) {
            w.write(String.join(" ", cmd));
            w.newLine();
            String line;
            while ((line = r.readLine()) != null) {
                w.write(line);
                w.newLine();
                if (line.contains("Processor") || line.contains("Successfully") || line.contains("rror")) pr.log("[forge] " + line);
            }
        }
        int code;
        try {
            code = p.waitFor();
        } catch (InterruptedException e) {
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Instalação do Forge interrompida", e);
        }
        if (code != 0 || !Files.exists(dirs.versionJson(id))) {
            throw new IOException("Instalador do Forge falhou (código " + code + "). Veja " + log);
        }
        Files.writeString(marker, ts);
        return id;
    }
}
