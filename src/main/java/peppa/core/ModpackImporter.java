package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Importa modpacks em .zip/.mrpack e cria um perfil novo no George Mode.
 *
 * <ul>
 *   <li><b>Modrinth</b> (.mrpack): modrinth.index.json, baixa cada arquivo e confere o SHA-1.</li>
 *   <li><b>CurseForge</b> (manifest.json): usa a API oficial com a sua chave. Sem chave, ou para mods
 *       cujo autor bloqueou downloads por terceiros, gera a lista para baixar manualmente.</li>
 *   <li><b>Prism / MultiMC</b> (instance.cfg + mmc-pack.json): copia a pasta .minecraft.</li>
 *   <li><b>Zip simples</b> (mods/, config/...): copia para a pasta do jogo usando a versão de um perfil base.</li>
 * </ul>
 */
public final class ModpackImporter {
    public enum Source {
        MODRINTH("modrinth", "Modrinth"),
        CURSEFORGE("curseforge", "CurseForge"),
        PRISM("prism", "Prism / MultiMC"),
        ZIP("zip", "Zip simples");

        public final String id;
        public final String label;

        Source(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public static Source of(String id) {
            for (Source s : values()) if (s.id.equals(id)) return s;
            return null;
        }
    }

    /** Arquivo que o usuário precisa baixar e colocar na pasta indicada. */
    public record ManualFile(String name, String link, String folder) {}

    public record Result(Profile profile, Source source, int downloaded, List<ManualFile> manual) {}

    private static final String CF_API = "https://api.curseforge.com/v1/";

    private final Dirs dirs;
    private final Downloader downloader;
    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();

    public ModpackImporter(Dirs dirs, Downloader downloader) {
        this.dirs = dirs;
        this.downloader = downloader;
    }

    public static Source detect(Path zipPath) throws IOException {
        try (ZipFile zip = new ZipFile(zipPath.toFile())) {
            if (entry(zip, "modrinth.index.json") != null) return Source.MODRINTH;
            ZipEntry manifest = entry(zip, "manifest.json");
            if (manifest != null) {
                JsonObject m = readJson(zip, manifest);
                if (m.has("minecraft") && m.has("files")) return Source.CURSEFORGE;
            }
            if (prismRoot(zip) != null) return Source.PRISM;
            return Source.ZIP;
        }
    }

    /**
     * @param base perfil usado como versão/loader no caso de zip simples (ignorado nos outros formatos)
     */
    public Result importPack(Path zipPath, Config cfg, Profile base, Progress pr) throws IOException {
        Source source = detect(zipPath);
        pr.log("Modpack detectado: " + source.label + " — " + zipPath.getFileName());
        try (ZipFile zip = new ZipFile(zipPath.toFile())) {
            return switch (source) {
                case MODRINTH -> modrinth(zip, cfg, pr);
                case CURSEFORGE -> curseforge(zip, cfg, pr);
                case PRISM -> prism(zip, cfg, zipPath, pr);
                case ZIP -> plainZip(zip, cfg, zipPath, base, pr);
            };
        }
    }

    // ---------------------------------------------------------------- Modrinth

    private Result modrinth(ZipFile zip, Config cfg, Progress pr) throws IOException {
        JsonObject idx = readJson(zip, entry(zip, "modrinth.index.json"));
        JsonObject deps = Json.obj(idx, "dependencies");
        Profile p = newProfile(cfg, Json.str(idx, "name"), Source.MODRINTH);
        p.packVersion = Json.str(idx, "versionId");
        p.mcVersion = Json.str(deps, "minecraft");
        for (String[] l : new String[][]{{"forge", "forge"}, {"neoforge", "neoforge"},
                {"fabric-loader", "fabric"}, {"quilt-loader", "quilt"}}) {
            if (deps.has(l[0])) {
                p.loader = l[1];
                p.loaderVersion = Json.str(deps, l[0]);
            }
        }
        Path gameDir = p.gameDir(dirs);
        List<Downloader.Task> tasks = new ArrayList<>();
        for (JsonElement el : Json.arr(idx, "files")) {
            JsonObject f = el.getAsJsonObject();
            JsonObject env = Json.obj(f, "env");
            if (env != null && "unsupported".equals(Json.str(env, "client"))) continue;
            Path target = safeResolve(gameDir, Json.str(f, "path"));
            JsonArray urls = Json.arr(f, "downloads");
            if (urls == null || urls.isEmpty()) continue;
            List<String> fallbacks = new ArrayList<>();
            for (int i = 1; i < urls.size(); i++) fallbacks.add(urls.get(i).getAsString());
            tasks.add(new Downloader.Task(urls.get(0).getAsString(), target,
                    Json.str(Json.obj(f, "hashes"), "sha1"), Json.num(f, "fileSize", 0), fallbacks, false));
        }
        downloader.downloadAll(tasks, pr, I18n.t("progress.packFiles"));
        extractFolder(zip, "overrides/", gameDir);
        extractFolder(zip, "client-overrides/", gameDir);
        return finish(cfg, p, tasks.size(), List.of());
    }

    // ---------------------------------------------------------------- CurseForge

    private Result curseforge(ZipFile zip, Config cfg, Progress pr) throws IOException {
        JsonObject m = readJson(zip, entry(zip, "manifest.json"));
        JsonObject mc = Json.obj(m, "minecraft");
        Profile p = newProfile(cfg, Json.str(m, "name"), Source.CURSEFORGE);
        p.packVersion = Json.str(m, "version");
        p.mcVersion = Json.str(mc, "version");
        JsonArray loaders = Json.arr(mc, "modLoaders");
        if (loaders != null) {
            for (JsonElement el : loaders) {
                JsonObject l = el.getAsJsonObject();
                if (loaders.size() == 1 || (l.has("primary") && l.get("primary").getAsBoolean())) {
                    String[] parts = Json.str(l, "id").split("-", 2);
                    p.loader = parts[0].toLowerCase();
                    p.loaderVersion = parts.length > 1 ? parts[1] : null;
                }
            }
        }
        Path gameDir = p.gameDir(dirs);
        String overrides = Json.str(m, "overrides");
        extractFolder(zip, (overrides == null ? "overrides" : overrides) + "/", gameDir);

        List<long[]> files = new ArrayList<>();
        for (JsonElement el : Json.arr(m, "files")) {
            JsonObject f = el.getAsJsonObject();
            if (f.has("required") && !f.get("required").getAsBoolean()) continue;
            files.add(new long[]{Json.num(f, "projectID", 0), Json.num(f, "fileID", 0)});
        }

        String key = cfg.curseforgeKey();
        List<ManualFile> manual = new ArrayList<>();
        if (key == null || key.isBlank()) {
            pr.log("[aviso] Sem chave da API do CurseForge: " + files.size() + " arquivo(s) para baixar manualmente.");
            for (long[] f : files) manual.add(new ManualFile("Projeto " + f[0] + ", arquivo " + f[1],
                    "https://www.curseforge.com/projects/" + f[0], "mods"));
            return finish(cfg, p, 0, manual);
        }

        pr.update(I18n.t("progress.cfApi"), -1);
        JsonArray fileIds = new JsonArray();
        JsonArray modIds = new JsonArray();
        for (long[] f : files) {
            fileIds.add(f[1]);
            modIds.add(f[0]);
        }
        JsonObject fileBody = new JsonObject();
        fileBody.add("fileIds", fileIds);
        JsonArray fileData = Json.arr(cfPost("mods/files", fileBody, key), "data");
        JsonObject modBody = new JsonObject();
        modBody.add("modIds", modIds);
        modBody.addProperty("filterPcOnly", true);
        Map<Long, JsonObject> mods = new HashMap<>();
        for (JsonElement el : Json.arr(cfPost("mods", modBody, key), "data")) {
            mods.put(Json.num(el.getAsJsonObject(), "id", 0), el.getAsJsonObject());
        }

        List<Downloader.Task> tasks = new ArrayList<>();
        for (JsonElement el : fileData) {
            JsonObject f = el.getAsJsonObject();
            JsonObject mod = mods.get(Json.num(f, "modId", 0));
            String folder = folderForClass(mod == null ? 6 : Json.num(mod, "classId", 6));
            String fileName = Json.str(f, "fileName");
            String url = Json.str(f, "downloadUrl");
            if (url == null) {
                // O autor bloqueou downloads fora do site/app oficial.
                String slug = mod == null ? null : Json.str(Json.obj(mod, "links"), "websiteUrl");
                manual.add(new ManualFile(fileName, slug != null ? slug + "/files/" + Json.num(f, "id", 0)
                        : "https://www.curseforge.com/projects/" + Json.num(f, "modId", 0), folder));
                continue;
            }
            String sha1 = null;
            JsonArray hashes = Json.arr(f, "hashes");
            if (hashes != null) {
                for (JsonElement h : hashes) {
                    if (Json.num(h.getAsJsonObject(), "algo", 0) == 1) sha1 = Json.str(h.getAsJsonObject(), "value");
                }
            }
            tasks.add(new Downloader.Task(url, safeResolve(gameDir, folder + "/" + fileName), sha1,
                    Json.num(f, "fileLength", 0)));
        }
        downloader.downloadAll(tasks, pr, I18n.t("progress.cfMods"));
        return finish(cfg, p, tasks.size(), manual);
    }

    private static String folderForClass(long classId) {
        if (classId == 12) return "resourcepacks";
        if (classId == 6552) return "shaderpacks";
        if (classId == 17) return "saves";
        return "mods";
    }

    private JsonObject cfPost(String path, JsonObject body, String key) throws IOException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(CF_API + path))
                .timeout(Duration.ofMinutes(1))
                .header("x-api-key", key)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("User-Agent", Downloader.USER_AGENT)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        try {
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 403) throw new IOException("A API do CurseForge recusou a chave (403). Confira a chave.");
            if (r.statusCode() != 200) throw new IOException("API do CurseForge respondeu " + r.statusCode());
            return Json.parse(r.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrompido", e);
        }
    }

    // ---------------------------------------------------------------- Prism / MultiMC

    /** Pasta (prefixo) onde está o instance.cfg, ou null se não for um export do Prism/MultiMC. */
    private static String prismRoot(ZipFile zip) {
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            String n = en.nextElement().getName().replace('\\', '/');
            if (n.endsWith("mmc-pack.json") || n.endsWith("instance.cfg")) {
                String prefix = n.substring(0, n.lastIndexOf('/') + 1);
                if (prefix.chars().filter(c -> c == '/').count() <= 1) return prefix;
            }
        }
        return null;
    }

    private Result prism(ZipFile zip, Config cfg, Path zipPath, Progress pr) throws IOException {
        String root = prismRoot(zip);
        String name = stripExt(zipPath.getFileName().toString());
        ZipEntry cfgEntry = entry(zip, root + "instance.cfg");
        if (cfgEntry != null) {
            Properties props = new Properties();
            try (InputStream in = zip.getInputStream(cfgEntry)) {
                props.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
            }
            if (props.getProperty("name") != null) name = props.getProperty("name");
        }
        Profile p = newProfile(cfg, name, Source.PRISM);
        ZipEntry packEntry = entry(zip, root + "mmc-pack.json");
        if (packEntry == null) throw new IOException("mmc-pack.json não encontrado no export do Prism/MultiMC");
        for (JsonElement el : Json.arr(readJson(zip, packEntry), "components")) {
            JsonObject c = el.getAsJsonObject();
            String uid = Json.str(c, "uid");
            String ver = Json.str(c, "version");
            switch (uid) {
                case "net.minecraft" -> p.mcVersion = ver;
                case "net.minecraftforge" -> { p.loader = "forge"; p.loaderVersion = ver; }
                case "net.neoforged" -> { p.loader = "neoforge"; p.loaderVersion = ver; }
                case "net.fabricmc.fabric-loader" -> { p.loader = "fabric"; p.loaderVersion = ver; }
                case "org.quiltmc.quilt-loader" -> { p.loader = "quilt"; p.loaderVersion = ver; }
                default -> { }
            }
        }
        String mcFolder = entry(zip, root + ".minecraft/") != null || hasPrefix(zip, root + ".minecraft/")
                ? root + ".minecraft/" : root + "minecraft/";
        extractFolder(zip, mcFolder, p.gameDir(dirs));
        return finish(cfg, p, 0, List.of());
    }

    // ---------------------------------------------------------------- Zip simples

    private Result plainZip(ZipFile zip, Config cfg, Path zipPath, Profile base, Progress pr) throws IOException {
        if (base == null) throw new IOException("Zip sem manifesto: escolha um perfil base (versão e loader).");
        Profile p = newProfile(cfg, stripExt(zipPath.getFileName().toString()), Source.ZIP);
        p.mcVersion = base.mcVersion;
        p.loader = base.loader;
        p.loaderVersion = base.loaderVersion;
        p.maxMemoryMb = base.maxMemoryMb;
        // Se tudo estiver dentro de uma única pasta, ela é a raiz.
        String prefix = commonTopFolder(zip);
        if (!hasPrefix(zip, prefix + "mods/") && !hasPrefix(zip, prefix + "config/") && countJars(zip, prefix) > 0) {
            extractFolder(zip, prefix, p.gameDir(dirs).resolve("mods"));
        } else {
            extractFolder(zip, prefix, p.gameDir(dirs));
        }
        return finish(cfg, p, 0, List.of());
    }

    // ---------------------------------------------------------------- comum

    private Profile newProfile(Config cfg, String name, Source source) {
        Profile p = new Profile();
        p.name = name == null || name.isBlank() ? "Modpack" : name.trim();
        p.id = cfg.uniqueProfileId(p.name);
        p.mode = "george";
        p.source = source.id;
        p.maxMemoryMb = 6144;
        return p;
    }

    private Result finish(Config cfg, Profile p, int downloaded, List<ManualFile> manual) throws IOException {
        if (p.mcVersion == null) throw new IOException("O modpack não informa a versão do Minecraft");
        Path gameDir = p.gameDir(dirs);
        Files.createDirectories(gameDir.resolve("mods"));
        if (!manual.isEmpty()) {
            StringBuilder sb = new StringBuilder("Baixe estes arquivos e coloque na pasta indicada dentro de\n")
                    .append(gameDir).append("\n\n");
            for (ManualFile f : manual) sb.append(f.folder()).append("/  ").append(f.name()).append("\n    ").append(f.link()).append("\n");
            Files.writeString(gameDir.resolve("DOWNLOADS-MANUAIS.txt"), sb.toString(), StandardCharsets.UTF_8);
        }
        cfg.profiles.add(p);
        cfg.lastProfileByMode.put("george", p.id);
        cfg.save(dirs);
        return new Result(p, Source.of(p.source), downloaded, manual);
    }

    /** Acha a entrada mesmo quando o zip usa "\" como separador. */
    private static ZipEntry entry(ZipFile zip, String name) {
        ZipEntry e = zip.getEntry(name);
        return e != null ? e : zip.getEntry(name.replace('/', '\\'));
    }

    private static JsonObject readJson(ZipFile zip, ZipEntry e) throws IOException {
        try (InputStream in = zip.getInputStream(e)) {
            return Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    /** Impede que um zip malicioso escreva fora da pasta do jogo ("../"). */
    static Path safeResolve(Path root, String rel) throws IOException {
        Path r = root.toAbsolutePath().normalize();
        Path p = r.resolve(rel.replace('\\', '/')).normalize();
        if (!p.startsWith(r) || p.equals(r)) throw new IOException("Caminho inválido no modpack: " + rel);
        return p;
    }

    private static void extractFolder(ZipFile zip, String prefix, Path dest) throws IOException {
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            // Zips feitos por ferramentas antigas do Windows usam "\" — "config\" também é pasta.
            String n = e.getName().replace('\\', '/');
            if (!n.startsWith(prefix) || n.length() == prefix.length()) continue;
            if (e.isDirectory() || n.endsWith("/")) {
                Files.createDirectories(safeResolve(dest, n.substring(prefix.length())));
                continue;
            }
            Path out = safeResolve(dest, n.substring(prefix.length()));
            if (Files.isRegularFile(out.getParent())) Files.delete(out.getParent());
            Files.createDirectories(out.getParent());
            try (InputStream in = zip.getInputStream(e)) {
                Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static boolean hasPrefix(ZipFile zip, String prefix) {
        return zip.stream().anyMatch(e -> e.getName().replace('\\', '/').startsWith(prefix));
    }

    private static long countJars(ZipFile zip, String prefix) {
        return zip.stream().map(e -> e.getName().replace('\\', '/'))
                .filter(n -> n.startsWith(prefix) && n.endsWith(".jar")).count();
    }

    private static String commonTopFolder(ZipFile zip) {
        String top = null;
        for (ZipEntry e : zip.stream().toList()) {
            String n = e.getName().replace('\\', '/');
            int i = n.indexOf('/');
            if (i < 0) return "";
            String t = n.substring(0, i + 1);
            if (top == null) top = t;
            else if (!top.equals(t)) return "";
        }
        return top == null ? "" : top;
    }

    private static String stripExt(String n) {
        int i = n.lastIndexOf('.');
        return i > 0 ? n.substring(0, i) : n;
    }
}
