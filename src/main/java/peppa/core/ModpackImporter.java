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
 *   <li><b>Technic</b>: zip com bin/modpack.jar, ou pelo link do site (inclusive packs Solder).</li>
 *   <li><b>ATLauncher</b>: pelo nome ou link do site; baixa Configs.json/Configs.zip e os mods do pack.</li>
 *   <li><b>Zip simples</b> (mods/, config/...): copia para a pasta do jogo usando a versão de um perfil base.</li>
 * </ul>
 */
public final class ModpackImporter {
    public enum Source {
        MODRINTH("modrinth", "Modrinth"),
        CURSEFORGE("curseforge", "CurseForge"),
        PRISM("prism", "Prism / MultiMC"),
        TECHNIC("technic", "Technic"),
        ATLAUNCHER("atlauncher", "ATLauncher"),
        ZIP("zip", "Zip");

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
    private static final HttpClient http = HttpClient.newBuilder()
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
            if (hasPrefix(zip, "bin/modpack.jar") || hasPrefix(zip, "bin/version.json")) return Source.TECHNIC;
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
                case TECHNIC -> technicZip(zip, cfg, zipPath, pr);
                case ZIP -> plainZip(zip, cfg, zipPath, base, pr);
                case ATLAUNCHER -> throw new IOException("Packs do ATLauncher entram pelo nome ou link, não por zip");
            };
        }
    }

    // ---------------------------------------------------------------- Technic / ATLauncher (pelo link)

    private static final String TECHNIC_API = "https://api.technicpack.net/";
    /** Número de build do launcher do Technic que a API pede; qualquer valor recente funciona. */
    private static final int TECHNIC_BUILD = 999;
    static final String ATL_CDN = "https://download.nodecdn.net/containers/atl/";

    /**
     * Importa pelo link (ou nome) de um modpack do Technic ou do ATLauncher.
     * Exemplos: https://www.technicpack.net/modpack/tekxit-3-official-1122.1253751 ·
     * https://atlauncher.com/pack/SevTechAges · "SevTech: Ages" · "tekkit".
     */
    public Result importOnline(String input, Config cfg, Progress pr) throws IOException {
        return importOnline(input, null, null, cfg, pr);
    }

    /**
     * @param mc     versão do jogo que a pessoa filtrou (Modrinth e CurseForge têm uma edição por versão), ou null para a mais nova
     * @param loader loader filtrado, ou null
     */
    public Result importOnline(String input, String mc, String loader, Config cfg, Progress pr) throws IOException {
        String s = input == null ? "" : input.trim();
        if (s.isEmpty()) throw new IOException("Cole o link ou o nome do modpack");
        // Se der erro no meio, apaga só a pasta que esta importação criou (nunca uma que já existia).
        java.util.Set<Path> before = new java.util.HashSet<>();
        if (Files.isDirectory(dirs.instances())) {
            try (var l = Files.list(dirs.instances())) {
                l.forEach(before::add);
            }
        }
        try {
            return importOnlineInner(s, mc, loader, cfg, pr);
        } catch (IOException | RuntimeException e) {
            if (Files.isDirectory(dirs.instances())) {
                try (var l = Files.list(dirs.instances())) {
                    for (Path x : l.toList()) if (!before.contains(x)) deleteTree(x);
                } catch (IOException ignored) {
                }
            }
            throw e;
        }
    }

    private Result importOnlineInner(String s, String mc, String loader, Config cfg, Progress pr) throws IOException {
        String lower = s.toLowerCase();
        if (lower.contains("technicpack.net")) return technicOnline(technicSlug(s), cfg, pr);
        if (lower.contains("atlauncher.com")) return atlauncher(atlName(s), cfg, pr);
        if (lower.contains("modrinth.com")) return modrinthOnline(pathAfter(s, "/modpack/"), mc, loader, cfg, pr);
        if (lower.contains("curseforge.com")) {
            String slug = pathAfter(s, "/modpacks/");
            pr.update(I18n.t("progress.packInfo"), -1);
            String[] file = new CurseForgeClient(cfg.curseforgeKey()).modpackDownload(slug, mc, loader);
            return downloadAndImport(file[1], file[0], cfg, pr);
        }
        // Só o nome: ATLauncher (nomes como "SevTech: Ages"), depois Modrinth (nome exato), depois Technic (slugs como "tekkit").
        JsonObject atl = atlFind(s);
        if (atl != null) return atlauncher(Json.str(atl, "name"), cfg, pr);
        String mr = modrinthFind(s);
        if (mr != null) return modrinthOnline(mr, mc, loader, cfg, pr);
        return technicOnline(s.toLowerCase().replace(' ', '-'), cfg, pr);
    }

    /** "https://modrinth.com/modpack/fabulously-optimized/versions" + "/modpack/" → "fabulously-optimized". */
    static String pathAfter(String url, String marker) {
        String s = url;
        int i = s.toLowerCase().indexOf(marker);
        if (i >= 0) s = s.substring(i + marker.length());
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int h = s.indexOf('#');
        if (h >= 0) s = s.substring(0, h);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        return s.trim();
    }

    /** Modrinth: o .mrpack mais novo do modpack. */
    private Result modrinthOnline(String slug, String mc, String loader, Config cfg, Progress pr) throws IOException {
        pr.update(I18n.t("progress.packInfo"), -1);
        List<String> only = new ArrayList<>();
        if (!PackSearch.blank(mc)) only.add("game_versions=" + java.net.URLEncoder.encode("[\"" + mc + "\"]", StandardCharsets.UTF_8));
        if (!PackSearch.blank(loader)) only.add("loaders=" + java.net.URLEncoder.encode("[\"" + loader + "\"]", StandardCharsets.UTF_8));
        var versions = com.google.gson.JsonParser.parseString(getText("https://api.modrinth.com/v2/project/" + urlSafe(slug)
                + "/version" + (only.isEmpty() ? "" : "?" + String.join("&", only)))).getAsJsonArray();
        for (var v : versions) {
            var files = v.getAsJsonObject().getAsJsonArray("files");
            if (files == null) continue;
            JsonObject pick = null;
            for (var f : files) {
                JsonObject o = f.getAsJsonObject();
                String fn = Json.str(o, "filename");
                if (fn == null || !fn.endsWith(".mrpack")) continue;
                if (pick == null || o.has("primary") && o.get("primary").getAsBoolean()) pick = o;
            }
            if (pick != null) return downloadAndImport(Json.str(pick, "url"), Json.str(pick, "filename"), cfg, pr);
        }
        throw new IOException("Esse projeto do Modrinth não tem nenhum .mrpack: " + slug);
    }

    /** Procura um modpack no Modrinth com o nome exato (sem diferença de maiúsculas). */
    private String modrinthFind(String name) {
        try {
            String q = java.net.URLEncoder.encode(name, StandardCharsets.UTF_8);
            JsonObject r = getJson("https://api.modrinth.com/v2/search?limit=5&facets=%5B%5B%22project_type%3Amodpack%22%5D%5D&query=" + q);
            for (var h : r.getAsJsonArray("hits")) {
                JsonObject o = h.getAsJsonObject();
                if (name.trim().equalsIgnoreCase(Json.str(o, "title"))) return Json.str(o, "slug");
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Baixa o arquivo do modpack (mrpack ou zip) e importa como se tivesse sido arrastado. */
    private Result downloadAndImport(String url, String fileName, Config cfg, Progress pr) throws IOException {
        Path tmpDir = Files.createTempDirectory("peppa-pack");
        try {
            Path file = tmpDir.resolve(fileName == null ? "modpack.zip" : fileName.replaceAll("[\\\\/:*?\"<>|]", "_"));
            downloader.downloadAll(List.of(new Downloader.Task(urlSafe(url), file, null, 0)), pr, I18n.t("progress.packFiles"));
            if (detect(file) == Source.ZIP) throw new IOException("Esse arquivo não parece um modpack.");
            return importPack(file, cfg, null, pr);
        } finally {
            deleteTree(tmpDir);
        }
    }

    /** "…/modpack/tekxit-3-official-1122.1253751/…" → "tekxit-3-official-1122". */
    static String technicSlug(String url) {
        String s = url;
        int i = s.indexOf("/modpack/");
        if (i >= 0) s = s.substring(i + "/modpack/".length());
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        return s.replaceFirst("\\.\\d+$", "");
    }

    /** "https://atlauncher.com/pack/SevTechAges" → "SevTechAges". */
    static String atlName(String url) {
        String s = url;
        int i = s.indexOf("/pack/");
        if (i >= 0) s = s.substring(i + "/pack/".length());
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        return java.net.URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    /** Nome "seguro" do ATLauncher: só letras e números ("SevTech: Ages" → "SevTechAges"). */
    static String atlSafeName(String name) {
        return name.replaceAll("[^A-Za-z0-9]", "");
    }

    private Result technicOnline(String slug, Config cfg, Progress pr) throws IOException {
        pr.update(I18n.t("progress.packInfo"), -1);
        JsonObject api = getJson(TECHNIC_API + "modpack/" + slug + "?build=" + TECHNIC_BUILD);
        if (api.has("error") || !api.has("name")) throw new IOException("Modpack não encontrado no Technic: " + slug);
        pr.log("Technic: " + Json.str(api, "displayName") + " (" + Json.str(api, "minecraft") + ")");
        Profile p = newProfile(cfg, Json.str(api, "displayName"), Source.TECHNIC);
        p.mcVersion = Json.str(api, "minecraft");
        p.packVersion = Json.str(api, "version");
        Path gameDir = p.gameDir(dirs);
        Path tmp = gameDir.resolve(".peppa-download");
        Files.createDirectories(tmp);
        int downloaded;
        String solder = Json.str(api, "solder");
        if (solder != null && !solder.isBlank()) {
            // Solder: o pack é uma lista de zips (um por mod), cada um com mods/, config/ e às vezes bin/.
            if (!solder.endsWith("/")) solder += "/";
            JsonObject info = getJson(solder + "modpack/" + slug);
            String build = Json.str(info, "recommended");
            if (build == null) build = Json.str(info, "latest");
            if (build == null) throw new IOException("O Technic não informou nenhuma build de " + slug);
            JsonObject b = getJson(solder + "modpack/" + slug + "/" + build);
            p.packVersion = build;
            if (Json.str(b, "minecraft") != null) p.mcVersion = Json.str(b, "minecraft");
            List<Downloader.Task> tasks = new ArrayList<>();
            List<String> md5s = new ArrayList<>();
            int n = 0;
            for (JsonElement el : Json.arr(b, "mods")) {
                JsonObject m = el.getAsJsonObject();
                String url = Json.str(m, "url");
                if (url == null) continue;
                tasks.add(new Downloader.Task(urlSafe(url), tmp.resolve((n++) + "-" + fileName(url)), null, Json.num(m, "filesize", 0)));
                md5s.add(Json.str(m, "md5"));
            }
            downloader.downloadAll(tasks, pr, I18n.t("progress.packFiles"));
            for (int i = 0; i < tasks.size(); i++) {
                checkMd5(tasks.get(i).target(), md5s.get(i), pr);
                try (ZipFile z = new ZipFile(tasks.get(i).target().toFile())) {
                    extractFolder(z, "", gameDir);
                }
            }
            downloaded = tasks.size();
        } else {
            String url = Json.str(api, "url");
            if (url == null || url.isBlank()) throw new IOException("Esse modpack do Technic não tem link de download");
            Path zipFile = tmp.resolve("pack.zip");
            downloader.downloadAll(List.of(new Downloader.Task(urlSafe(url), zipFile, null, 0)), pr, I18n.t("progress.packFiles"));
            try (ZipFile z = new ZipFile(zipFile.toFile())) {
                extractFolder(z, "", gameDir);
            }
            downloaded = 1;
        }
        technicLoader(p, gameDir);
        deleteTree(tmp);
        return finish(cfg, p, downloaded, List.of());
    }

    private Result technicZip(ZipFile zip, Config cfg, Path zipPath, Progress pr) throws IOException {
        Profile p = newProfile(cfg, stripExt(zipPath.getFileName().toString()), Source.TECHNIC);
        Path gameDir = p.gameDir(dirs);
        extractFolder(zip, "", gameDir);
        technicLoader(p, gameDir);
        return finish(cfg, p, 0, List.of());
    }

    /**
     * O Technic guarda o loader em bin/: um version.json solto (packs novos) ou dentro do bin/modpack.jar
     * (o jar do Forge). Lê a versão do Minecraft e do loader dali e depois apaga a pasta bin/ (o launcher
     * instala o Forge/Fabric do jeito dele).
     */
    private static void technicLoader(Profile p, Path gameDir) throws IOException {
        Path bin = gameDir.resolve("bin");
        JsonObject version = null;
        Path loose = bin.resolve("version.json");
        Path jar = bin.resolve("modpack.jar");
        if (Files.isRegularFile(loose)) {
            version = Json.parse(Files.readString(loose));
        } else if (Files.isRegularFile(jar)) {
            try (ZipFile z = new ZipFile(jar.toFile())) {
                ZipEntry e = z.getEntry("version.json");
                if (e != null) version = readJson(z, e);
            }
            if (version == null) {
                throw new IOException("Esse modpack é muito antigo (mod dentro do jar do Minecraft) e ainda não dá para importar");
            }
        }
        if (version != null) readLoaderVersion(version, p);
        deleteTree(bin);
    }

    /** Descobre Minecraft + loader a partir de um version.json de Forge, NeoForge, Fabric ou Quilt. */
    static void readLoaderVersion(JsonObject v, Profile p) {
        String mc = Json.str(v, "inheritsFrom");
        JsonArray libs = Json.arr(v, "libraries");
        if (libs != null) {
            for (JsonElement el : libs) {
                String name = Json.str(el.getAsJsonObject(), "name");
                if (name == null) continue;
                String[] g = name.split(":");
                if (g.length < 3) continue;
                String art = g[0] + ":" + g[1];
                switch (art) {
                    case "net.minecraftforge:forge", "net.minecraftforge:minecraftforge" -> {
                        p.loader = "forge";
                        p.loaderVersion = g[2];
                    }
                    case "net.neoforged:neoforge" -> { p.loader = "neoforge"; p.loaderVersion = g[2]; }
                    case "net.fabricmc:fabric-loader" -> { p.loader = "fabric"; p.loaderVersion = g[2]; }
                    case "org.quiltmc:quilt-loader" -> { p.loader = "quilt"; p.loaderVersion = g[2]; }
                    default -> { }
                }
            }
        }
        // Forge/NeoForge 1.13+: a versão vem nos argumentos (--fml.forgeVersion 47.2.0).
        JsonObject args = Json.obj(v, "arguments");
        JsonArray game = args == null ? null : Json.arr(args, "game");
        if (game != null) {
            for (int i = 0; i + 1 < game.size(); i++) {
                if (!game.get(i).isJsonPrimitive() || !game.get(i + 1).isJsonPrimitive()) continue;
                String k = game.get(i).getAsString(), val = game.get(i + 1).getAsString();
                if ("--fml.forgeVersion".equals(k)) { p.loader = "forge"; p.loaderVersion = val; }
                if ("--fml.neoForgeVersion".equals(k)) { p.loader = "neoforge"; p.loaderVersion = val; }
                if ("--fml.mcVersion".equals(k) && mc == null) mc = val;
            }
        }
        if (mc != null) p.mcVersion = mc;
        // "1.12.2-14.23.5.2860" / "1.7.10-10.13.4.1614-1.7.10" → só a versão do Forge.
        if ("forge".equals(p.loader) && p.loaderVersion != null && p.mcVersion != null) {
            String fv = p.loaderVersion;
            if (fv.startsWith(p.mcVersion + "-")) fv = fv.substring(p.mcVersion.length() + 1);
            if (fv.endsWith("-" + p.mcVersion)) fv = fv.substring(0, fv.length() - p.mcVersion.length() - 1);
            p.loaderVersion = fv;
        }
    }

    /** Procura um pack público do ATLauncher pelo nome ("SevTech: Ages") ou nome seguro ("SevTechAges"). */
    private JsonObject atlFind(String name) throws IOException {
        String want = atlSafeName(name).toLowerCase();
        if (want.isEmpty()) return null;
        JsonArray packs = com.google.gson.JsonParser.parseString(getText(ATL_CDN + "launcher/json/packsnew.json")).getAsJsonArray();
        for (JsonElement el : packs) {
            JsonObject pk = el.getAsJsonObject();
            if (!"public".equals(Json.str(pk, "type"))) continue;
            if (atlSafeName(Json.str(pk, "name")).toLowerCase().equals(want)) return pk;
        }
        return null;
    }

    private Result atlauncher(String name, Config cfg, Progress pr) throws IOException {
        pr.update(I18n.t("progress.packInfo"), -1);
        JsonObject pk = atlFind(name);
        if (pk == null) throw new IOException("Modpack não encontrado no ATLauncher: " + name);
        JsonArray versions = Json.arr(pk, "versions");
        if (versions == null || versions.isEmpty()) throw new IOException("Esse pack do ATLauncher não tem versões públicas");
        String safe = atlSafeName(Json.str(pk, "name"));
        String ver = Json.str(versions.get(0).getAsJsonObject(), "version");
        String base = ATL_CDN + "packs/" + safe + "/versions/" + ver + "/";
        JsonObject c = getJson(base + "Configs.json");
        pr.log("ATLauncher: " + Json.str(pk, "name") + " " + ver + " (" + Json.str(c, "minecraft") + ")");

        Profile p = newProfile(cfg, Json.str(pk, "name"), Source.ATLAUNCHER);
        p.packVersion = ver;
        p.mcVersion = Json.str(c, "minecraft");
        JsonObject loader = Json.obj(c, "loader");
        if (loader != null) {
            String type = Json.str(loader, "type");
            JsonObject meta = Json.obj(loader, "metadata");
            if (type != null && meta != null) {
                p.loader = type.toLowerCase();
                p.loaderVersion = Json.str(meta, "version");
                if (p.loaderVersion == null) p.loaderVersion = Json.str(meta, "loader");
            }
        }
        long mem = Json.num(c, "memory", 0);
        if (mem > p.maxMemoryMb) p.maxMemoryMb = (int) Math.min(mem, 12288);
        Path gameDir = p.gameDir(dirs);
        Path tmp = gameDir.resolve(".peppa-download");
        Files.createDirectories(tmp);

        // Configs.zip: as configs do pack (o ATLauncher sempre manda).
        Path configs = tmp.resolve("Configs.zip");
        JsonObject cz = Json.obj(c, "configs");
        downloader.downloadAll(List.of(new Downloader.Task(base + "Configs.zip", configs,
                cz == null ? null : Json.str(cz, "sha1"), cz == null ? 0 : Json.num(cz, "filesize", 0))), pr,
                I18n.t("progress.packInfo"));

        List<Downloader.Task> tasks = new ArrayList<>();
        List<String> md5s = new ArrayList<>();
        List<String> extractTo = new ArrayList<>();
        List<ManualFile> manual = new ArrayList<>();
        int skipped = 0;
        for (JsonElement el : Json.arr(c, "mods")) {
            JsonObject m = el.getAsJsonObject();
            if (m.has("client") && !m.get("client").getAsBoolean()) continue;
            boolean optional = m.has("optional") && m.get("optional").getAsBoolean();
            boolean selected = m.has("selected") && m.get("selected").getAsBoolean();
            if (optional && !selected) continue;
            String type = Json.str(m, "type");
            String file = Json.str(m, "file");
            String url = Json.str(m, "url");
            String dl = Json.str(m, "download");
            if (file == null || url == null) continue;
            if ("forge".equals(type)) {
                // Packs antigos não têm "loader": o Forge vem como um arquivo forge-1.12.2-14.23.3.2655-universal.jar.
                if (p.loader == null || "vanilla".equals(p.loader)) {
                    String v = atlForgeFromFile(file, p.mcVersion);
                    if (v != null) {
                        p.loader = "forge";
                        p.loaderVersion = v;
                    }
                }
                continue;
            }
            String folder = atlFolder(type, Json.str(m, "extractTo"));
            if (folder == null) {
                skipped++;
                pr.log("[aviso] ATLauncher: " + Json.str(m, "name") + " (" + type + ") não é suportado e ficou de fora");
                continue;
            }
            if ("browser".equals(dl)) {
                manual.add(new ManualFile(file, url, "extract".equals(type) ? folder + " (descompactar)" : folder));
                continue;
            }
            String full = urlSafe("server".equals(dl) ? ATL_CDN + url : url);
            boolean extract = "extract".equals(type);
            Path target = extract ? tmp.resolve(tasks.size() + "-" + file)
                    : safeResolve(gameDir, folder.isEmpty() ? file : folder + "/" + file);
            tasks.add(new Downloader.Task(full, target, null, Json.num(m, "filesize", 0)));
            md5s.add(Json.str(m, "md5"));
            extractTo.add(extract ? folder : null);
        }
        downloader.downloadAll(tasks, pr, I18n.t("progress.packFiles"));
        for (int i = 0; i < tasks.size(); i++) {
            checkMd5(tasks.get(i).target(), md5s.get(i), pr);
            if (extractTo.get(i) != null) {
                Path dest = extractTo.get(i).isEmpty() ? gameDir : safeResolve(gameDir, extractTo.get(i));
                try (ZipFile z = new ZipFile(tasks.get(i).target().toFile())) {
                    extractFolder(z, "", dest);
                }
            }
        }
        try (ZipFile z = new ZipFile(configs.toFile())) {
            extractFolder(z, "", gameDir);
        }
        deleteTree(tmp);
        if (skipped > 0) pr.log("[aviso] " + skipped + " arquivo(s) antigos do pack ficaram de fora");
        return finish(cfg, p, tasks.size(), manual);
    }

    /** Pasta do jogo para cada tipo de arquivo do ATLauncher ("" = raiz); null = tipo não suportado (jar mods antigos). */
    static String atlFolder(String type, String extractTo) {
        if (type == null) return "mods";
        return switch (type) {
            case "mods", "dependency", "depandency", "forge" -> "forge".equals(type) ? null : "mods";
            case "coremods" -> "coremods";
            case "resourcepack" -> "resourcepacks";
            case "texturepack" -> "texturepacks";
            case "shaderpack" -> "shaderpacks";
            case "worlds" -> "saves";
            case "plugins" -> "plugins";
            case "ic2lib" -> "mods/ic2";
            case "flan" -> "Flan";
            case "denlib" -> "mods/denlib";
            case "extract" -> extractTo == null || "root".equals(extractTo) ? "" : extractTo;
            default -> null; // jar, mcpc, millenaire etc.
        };
    }

    /** "forge-1.12.2-14.23.3.2655-universal.jar" → "14.23.3.2655" (null se o nome não for de um Forge). */
    static String atlForgeFromFile(String file, String mc) {
        if (file == null || !file.toLowerCase().startsWith("forge-")) return null;
        String v = file.substring("forge-".length()).replaceFirst("(?i)(-universal|-installer|-client)?\\.(jar|zip)$", "");
        if (mc != null) {
            if (v.startsWith(mc + "-")) v = v.substring(mc.length() + 1);
            if (v.endsWith("-" + mc)) v = v.substring(0, v.length() - mc.length() - 1);
        }
        return v.matches("\\d+(\\.\\d+)+") ? v : null;
    }

    private static void checkMd5(Path file, String md5, Progress pr) throws IOException {
        if (md5 == null || md5.isBlank()) return;
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buf = new byte[65536];
                for (int r; (r = in.read(buf)) > 0; ) md.update(buf, 0, r);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            if (!sb.toString().equalsIgnoreCase(md5)) {
                pr.log("[aviso] " + file.getFileName() + " veio diferente do esperado pelo pack (MD5); seguindo mesmo assim");
            }
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /** Links com espaço e outros caracteres soltos ("1.12.2 CustomBGM 1.1.1.jar") viram um link válido. */
    static String urlSafe(String url) {
        StringBuilder sb = new StringBuilder(url.length() + 16);
        for (char ch : url.toCharArray()) {
            if (ch == ' ') sb.append("%20");
            else if ("[]{}|^`\"<>\\".indexOf(ch) >= 0 || ch > 126) {
                for (byte b : String.valueOf(ch).getBytes(StandardCharsets.UTF_8)) sb.append(String.format("%%%02X", b));
            } else sb.append(ch);
        }
        return sb.toString();
    }

    private static String fileName(String url) {
        String n = url.substring(url.lastIndexOf('/') + 1);
        int q = n.indexOf('?');
        return q >= 0 ? n.substring(0, q) : n;
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (var walk = Files.walk(dir)) {
            for (Path x : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(x);
        }
    }

    static JsonObject getJson(String url) throws IOException {
        return Json.parse(getText(url));
    }

    static String getText(String url) throws IOException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(1))
                .header("Accept", "application/json")
                .header("User-Agent", Downloader.USER_AGENT)
                .GET().build();
        try {
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 404) throw new IOException("Não encontrado: " + url);
            if (r.statusCode() != 200) throw new IOException("O servidor respondeu " + r.statusCode() + " em " + url);
            return r.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrompido", e);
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
        JsonArray fileData;
        Map<Long, JsonObject> mods = new HashMap<>();
        try {
            fileData = Json.arr(cfPost("mods/files", fileBody, key), "data");
            if (fileData == null) fileData = new JsonArray();
            JsonObject modBody = new JsonObject();
            modBody.add("modIds", modIds);
            modBody.addProperty("filterPcOnly", true);
            JsonArray modData = Json.arr(cfPost("mods", modBody, key), "data");
            if (modData != null) {
                for (JsonElement el : modData) mods.put(Json.num(el.getAsJsonObject(), "id", 0), el.getAsJsonObject());
            }
        } catch (IOException e) {
            // API fora do ar, chave recusada ou arquivos apagados do CurseForge: o modpack entra assim mesmo
            // e a lista de downloads manuais diz o que falta.
            pr.log("[aviso] CurseForge: " + e.getMessage() + " — " + files.size() + " arquivo(s) para baixar manualmente.");
            for (long[] f : files) manual.add(new ManualFile("Projeto " + f[0] + ", arquivo " + f[1],
                    "https://www.curseforge.com/projects/" + f[0], "mods"));
            return finish(cfg, p, 0, manual);
        }
        // Arquivo que o CurseForge não devolveu (apagado pelo autor): vai para a lista manual.
        java.util.Set<Long> returned = new java.util.HashSet<>();
        for (JsonElement el : fileData) returned.add(Json.num(el.getAsJsonObject(), "id", 0));
        for (long[] f : files) {
            if (!returned.contains(f[1])) manual.add(new ManualFile("Projeto " + f[0] + ", arquivo " + f[1],
                    "https://www.curseforge.com/projects/" + f[0], "mods"));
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
            if (r.statusCode() == 403) throw new IOException("O CurseForge recusou o acesso do launcher");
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
        p.name = cfg.uniqueProfileName(name == null || name.isBlank() ? "Modpack" : name.trim());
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
