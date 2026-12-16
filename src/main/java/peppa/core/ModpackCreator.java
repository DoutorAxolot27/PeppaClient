package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Objects;
import java.util.zip.ZipInputStream;
import java.util.Deque;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Modpack próprio: escolhe versão e loader, adiciona mods do Modrinth (com as dependências obrigatórias)
 * ou .jar do computador, e exporta tudo como .mrpack.
 *
 * <p>A lista do pack fica em {@code <pasta do jogo>/peppa-pack.json}.</p>
 */
public final class ModpackCreator {
    public static final String SOURCE = "custom";
    public static final String FILE = "peppa-pack.json";
    public static final String MODRINTH = "modrinth";
    public static final String CURSEFORGE = "curseforge";

    /** Resultado de busca, venha do Modrinth ou do CurseForge (id do CurseForge = "cf:123"). */
    public record Hit(String source, String id, String title, String description, String iconUrl, long downloads,
                      String author) {}

    /** O autor do mod não permite download fora do CurseForge: o usuário baixa pelo link. */
    public static final class BlockedException extends IOException {
        public final String link;

        BlockedException(String title, String link) {
            super("O autor de \"" + title + "\" só permite baixar pelo site do CurseForge.");
            this.link = link;
        }
    }

    /** Um mod do pack. local = .jar adicionado do computador (vai dentro do .mrpack como override). */
    public static final class Entry {
        public String projectId;
        public String versionId;
        public String title;
        public String versionNumber;
        public String fileName;
        public String url;
        public String sha1;
        public String sha512;
        public long size;
        public String iconUrl;
        public boolean dependency;
        public boolean local;
        /** Arquivo que está na pasta mas fora do modpack (mundos: só entram se o usuário pedir). Não é salvo. */
        public transient boolean extra;
        /** "modrinth" (padrão, também para listas antigas) ou "curseforge". */
        public String source;
        /** Nome do {@link ContentKind}; vazio = mod (listas antigas). */
        public String kind;

        @Override
        public String toString() {
            return title;
        }
    }

    public static final class Pack {
        public List<Entry> mods = new ArrayList<>();
    }

    private final Dirs dirs;
    private final Downloader downloader;
    private final ModrinthClient modrinth;

    public ModpackCreator(Dirs dirs, Downloader downloader, ModrinthClient modrinth) {
        this.dirs = dirs;
        this.downloader = downloader;
        this.modrinth = modrinth;
    }

    public ModrinthClient modrinth() {
        return modrinth;
    }

    public Profile create(Config cfg, String name, String mc, String loader, String loaderVersion) throws IOException {
        Profile p = new Profile();
        p.name = cfg.uniqueProfileName(name == null || name.isBlank() ? "Meu modpack" : name.trim());
        p.id = cfg.uniqueProfileId(p.name);
        p.mcVersion = mc;
        p.loader = loader;
        p.loaderVersion = loaderVersion;
        p.mode = "george";
        p.source = SOURCE;
        p.packVersion = "1.0.0";
        p.maxMemoryMb = 4096;
        Files.createDirectories(p.gameDir(dirs).resolve("mods"));
        save(p, new Pack());
        cfg.profiles.add(p);
        cfg.lastProfileByMode.put("george", p.id);
        cfg.save(dirs);
        return p;
    }

    public Pack load(Profile p) throws IOException {
        Path f = p.gameDir(dirs).resolve(FILE);
        Pack pack = null;
        if (Files.exists(f)) pack = Json.GSON.fromJson(Files.readString(f), Pack.class);
        if (pack == null) pack = new Pack();
        if (pack.mods == null) pack.mods = new ArrayList<>();
        // Se o usuário apagou o arquivo na mão, some da lista também.
        boolean changed = pack.mods.removeIf(e -> !Files.exists(modPath(p, e)));
        // E o que ele colocou direto nas pastas (mods, shaders, texturas, data packs) entra no modpack.
        for (ContentKind k : ContentKind.values()) {
            if (k == ContentKind.WORLD) continue;
            for (Path file : untracked(p, pack, k)) {
                pack.mods.add(localEntry(file, k));
                changed = true;
            }
        }
        if (changed && Files.exists(f)) save(p, pack);
        return pack;
    }

    /** O que o modpack tem de um tipo, mais (só para mapas) os mundos da pasta que ainda não estão nele. */
    public List<Entry> contents(Profile p, ContentKind k) throws IOException {
        Pack pack = load(p);
        List<Entry> out = new ArrayList<>();
        for (Entry e : pack.mods) if (ContentKind.of(e.kind) == k) out.add(e);
        if (k == ContentKind.WORLD) {
            for (Path dir : untracked(p, pack, k)) {
                Entry e = localEntry(dir, k);
                e.extra = true;
                out.add(e);
            }
        }
        out.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
        return out;
    }

    /** Arquivos (ou pastas) da pasta do tipo que não estão na lista do modpack. */
    private List<Path> untracked(Profile p, Pack pack, ContentKind k) throws IOException {
        Path dir = p.gameDir(dirs).resolve(k.folder);
        if (!Files.isDirectory(dir)) return List.of();
        Set<String> known = new HashSet<>();
        for (Entry e : pack.mods) if (ContentKind.of(e.kind) == k) known.add(e.fileName);
        List<Path> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            for (Path f : s.sorted().toList()) {
                String n = f.getFileName().toString();
                String low = n.toLowerCase();
                if (known.contains(n) || n.startsWith(".") || low.endsWith(".tmp") || low.endsWith(".part")) continue;
                // o mod do Peppa e a cópia do OptiFine são do launcher, não do modpack (o OptiFine nem pode ser redistribuído)
                if (n.equals(PeppaModInstaller.FILE) || n.equals(OptiFine.MOD_FILE)) continue;
                boolean ok = switch (k) {
                    case MOD -> low.endsWith(".jar") && Files.isRegularFile(f);
                    case WORLD -> Files.isDirectory(f) && Files.exists(f.resolve("level.dat"));
                    default -> (low.endsWith(".zip") && Files.isRegularFile(f)) || Files.isDirectory(f);
                };
                if (ok) out.add(f);
            }
        }
        return out;
    }

    private static Entry localEntry(Path file, ContentKind k) throws IOException {
        Entry e = new Entry();
        e.local = true;
        e.kind = k == ContentKind.MOD ? null : k.name();
        e.fileName = file.getFileName().toString();
        e.title = e.fileName.replaceAll("(?i)\\.(jar|zip)$", "");
        e.size = Files.isRegularFile(file) ? Files.size(file) : 0;
        return e;
    }

    /** Mundo da pasta saves/ que estava fora do modpack passa a ir junto no .mrpack. */
    public void includeWorld(Profile p, Entry world) throws IOException {
        Pack pack = load(p);
        if (pack.mods.stream().noneMatch(x -> world.fileName.equals(x.fileName) && ContentKind.of(x.kind) == ContentKind.WORLD)) {
            Entry e = localEntry(p.gameDir(dirs).resolve(ContentKind.WORLD.folder).resolve(world.fileName), ContentKind.WORLD);
            pack.mods.add(e);
            save(p, pack);
        }
    }

    /**
     * Arquivo do computador para dentro do modpack, na pasta do tipo: .jar (mods), .zip ou pasta
     * (shaders, texturas, data packs) e pasta ou .zip de mundo (mapas).
     */
    public Entry addLocal(Profile p, Path src, ContentKind k) throws IOException {
        Path dir = p.gameDir(dirs).resolve(k.folder);
        Files.createDirectories(dir);
        if (k == ContentKind.WORLD) {
            String name;
            if (Files.isDirectory(src)) {
                name = src.getFileName().toString();
                for (int i = 2; Files.exists(dir.resolve(name)); i++) name = src.getFileName() + " (" + i + ")";
                copyTree(src, dir.resolve(name));
            } else {
                Path zip = dir.resolve(src.getFileName().toString());
                Files.copy(src, zip, StandardCopyOption.REPLACE_EXISTING);
                name = extractWorld(p, zip, src.getFileName().toString().replaceAll("(?i)\\.zip$", ""));
            }
            Pack pack = load(p);
            Entry e = localEntry(dir.resolve(name), k);
            pack.mods.add(e);
            save(p, pack);
            return e;
        }
        Path target = dir.resolve(src.getFileName().toString());
        if (Files.isDirectory(src)) copyTree(src, target);
        else Files.copy(src, target, StandardCopyOption.REPLACE_EXISTING);
        Pack pack = load(p); // já pega o arquivo novo da pasta
        save(p, pack);
        return pack.mods.stream().filter(x -> x.fileName.equals(target.getFileName().toString())).findFirst()
                .orElse(localEntry(target, k));
    }

    private static void copyTree(Path from, Path to) throws IOException {
        try (Stream<Path> s = Files.walk(from)) {
            for (Path f : s.toList()) {
                Path t = to.resolve(from.relativize(f).toString());
                if (Files.isDirectory(f)) Files.createDirectories(t);
                else {
                    Files.createDirectories(t.getParent());
                    Files.copy(f, t, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    public Path folder(Profile p, ContentKind k) {
        return p.gameDir(dirs).resolve(k.folder);
    }

    public void save(Profile p, Pack pack) throws IOException {
        Json.write(p.gameDir(dirs).resolve(FILE), pack);
    }

    /** Onde o arquivo fica: mods/, shaderpacks/, resourcepacks/, datapacks/ ou saves/ (mapa = pasta). */
    private Path modPath(Profile p, Entry e) {
        return p.gameDir(dirs).resolve(ContentKind.of(e.kind).folder).resolve(e.fileName);
    }

    public List<Entry> addMod(Profile p, String projectId, Progress pr) throws IOException {
        return addMod(p, projectId, ContentKind.MOD, pr);
    }

    /** Tipo de um projeto do Modrinth (para dependências: quase sempre mod). */
    private static ContentKind kindOf(String modrinthType) {
        if (modrinthType == null) return ContentKind.MOD;
        for (ContentKind k : ContentKind.values()) if (modrinthType.equals(k.modrinthType)) return k;
        return ContentKind.MOD;
    }

    /**
     * Adiciona um projeto do Modrinth (mod, shader, textura ou data pack) e, em seguida, as dependências obrigatórias.
     * @return entradas novas (o pedido primeiro)
     */
    public List<Entry> addMod(Profile p, String projectId, ContentKind kind, Progress pr) throws IOException {
        Pack pack = load(p);
        Set<String> have = new HashSet<>();
        for (Entry e : pack.mods) if (e.projectId != null) have.add(e.projectId);
        if (have.contains(projectId)) return List.of();

        record Want(String projectId, String versionId, boolean dependency) {}
        Deque<Want> queue = new ArrayDeque<>();
        queue.add(new Want(projectId, null, false));
        List<Entry> added = new ArrayList<>();
        while (!queue.isEmpty()) {
            Want w = queue.poll();
            ModrinthClient.Version v;
            ModrinthClient.Project proj;
            ContentKind k;
            if (w.versionId() != null) {
                v = modrinth.version(w.versionId());
                proj = modrinth.project(v.projectId());
                k = w.dependency() ? kindOf(proj.type()) : kind;
            } else {
                proj = modrinth.project(w.projectId());
                // O Modrinth chama data packs de "mod"; o pedido principal usa a aba escolhida.
                k = w.dependency() ? kindOf(proj.type()) : kind;
                var found = modrinth.latest(proj.id(), p.mcVersion, p.loader, k);
                if (found.isEmpty()) {
                    if (!w.dependency()) {
                        throw new IOException("\"" + proj.title() + "\" não tem versão para " + p.mcVersion
                                + (k == ContentKind.MOD ? " com " + p.loaderName() : ""));
                    }
                    pr.log("[aviso] dependência " + proj.title() + " sem versão para " + p.describe());
                    continue;
                }
                v = found.get();
            }
            if (have.contains(v.projectId())) continue;
            have.add(v.projectId());

            pr.update(I18n.t("progress.downloading", proj.title()), -1);
            Entry e = new Entry();
            e.source = MODRINTH;
            e.kind = k == ContentKind.MOD ? null : k.name();
            e.projectId = v.projectId();
            e.versionId = v.id();
            e.title = proj.title();
            e.iconUrl = proj.iconUrl();
            e.versionNumber = v.versionNumber();
            e.fileName = v.fileName();
            e.url = v.url();
            e.sha1 = v.sha1();
            e.sha512 = v.sha512();
            e.size = v.size();
            e.dependency = w.dependency();
            downloader.download(new Downloader.Task(e.url, modPath(p, e), e.sha1, e.size));
            pack.mods.add(e);
            added.add(e);
            pr.log("Adicionado: " + e.title + " " + e.versionNumber + (e.dependency ? " (dependência)" : ""));

            for (ModrinthClient.Dependency d : v.dependencies()) {
                if ("incompatible".equals(d.type()) && d.projectId() != null && have.contains(d.projectId())) {
                    pr.log("[aviso] " + e.title + " é incompatível com um mod que já está no pack (" + d.projectId() + ")");
                }
                if (!"required".equals(d.type())) continue;
                String pid = d.projectId();
                if (pid == null && d.versionId() != null) pid = modrinth.version(d.versionId()).projectId();
                if (pid != null && !have.contains(pid)) queue.add(new Want(pid, d.versionId(), true));
            }
        }
        save(p, pack);
        return added;
    }

    /**
     * Adiciona um mod do CurseForge (id numérico) e as dependências obrigatórias.
     * Mods bloqueados para download por terceiros geram {@link BlockedException} com o link da página.
     */
    public List<Entry> addCurseForge(Profile p, long modId, CurseForgeClient cf, Progress pr) throws IOException {
        return addCurseForge(p, modId, ContentKind.MOD, cf, pr);
    }

    public List<Entry> addCurseForge(Profile p, long modId, ContentKind kind, CurseForgeClient cf, Progress pr)
            throws IOException {
        Pack pack = load(p);
        Set<String> have = new HashSet<>();
        for (Entry e : pack.mods) if (e.projectId != null) have.add(e.projectId);
        if (have.contains("cf:" + modId)) return List.of();

        record Want(long modId, boolean dependency) {}
        Deque<Want> queue = new ArrayDeque<>();
        queue.add(new Want(modId, false));
        List<Entry> added = new ArrayList<>();
        try {
            while (!queue.isEmpty()) {
                Want w = queue.poll();
                if (have.contains("cf:" + w.modId())) continue;
                CurseForgeClient.CfMod mod = cf.mod(w.modId());
                ContentKind k = w.dependency() ? ContentKind.ofCurseForgeClass(mod.classId()) : kind;
                var found = cf.latest(w.modId(), p.mcVersion, p.loader, k);
                if (found.isEmpty()) {
                    if (!w.dependency()) throw new IOException("\"" + mod.name() + "\" não tem versão para "
                            + p.mcVersion + (k == ContentKind.MOD ? " com " + p.loaderName() : "") + " no CurseForge.");
                    pr.log("[aviso] dependência " + mod.name() + " sem versão para " + p.describe());
                    continue;
                }
                CurseForgeClient.CfFile f = found.get();
                if (f.url() == null) {
                    String link = mod.websiteUrl() == null ? "https://www.curseforge.com/projects/" + w.modId()
                            : mod.websiteUrl() + "/files/" + f.fileId();
                    if (!w.dependency()) throw new BlockedException(mod.name(), link);
                    pr.log("[aviso] dependência " + mod.name() + " precisa ser baixada à mão: " + link);
                    continue;
                }
                have.add("cf:" + w.modId());
                pr.update(I18n.t("progress.downloading", mod.name()), -1);
                Entry e = new Entry();
                e.source = CURSEFORGE;
                e.projectId = "cf:" + w.modId();
                e.versionId = String.valueOf(f.fileId());
                e.title = mod.name();
                e.iconUrl = mod.iconUrl();
                e.versionNumber = f.displayName();
                e.fileName = f.fileName();
                e.url = f.url();
                e.sha1 = f.sha1();
                e.size = f.size();
                e.dependency = w.dependency();
                e.kind = k == ContentKind.MOD ? null : k.name();
                downloader.download(new Downloader.Task(e.url, modPath(p, e), e.sha1, e.size));
                if (k == ContentKind.WORLD) e.fileName = extractWorld(p, modPath(p, e), mod.name());
                pack.mods.add(e);
                added.add(e);
                pr.log("Adicionado (CurseForge): " + e.title + " " + e.versionNumber + (e.dependency ? " (dependência)" : ""));
                for (long dep : f.requiredMods()) if (!have.contains("cf:" + dep)) queue.add(new Want(dep, true));
            }
        } finally {
            if (!added.isEmpty()) save(p, pack);
        }
        return added;
    }

    public void remove(Profile p, Entry e) throws IOException {
        Pack pack = load(p);
        pack.mods.removeIf(x -> x.fileName.equals(e.fileName) && Objects.equals(x.kind, e.kind));
        deleteTree(modPath(p, e));
        save(p, pack);
    }

    private static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) return;
        if (Files.isDirectory(path)) {
            try (Stream<Path> s = Files.walk(path)) {
                for (Path f : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(f);
            }
        } else {
            Files.deleteIfExists(path);
        }
    }

    /**
     * Mapa baixado (.zip) vira uma pasta em saves/. Se o zip tiver uma pasta só por dentro, ela vira o mundo.
     * @return nome da pasta do mundo
     */
    private static void unzip(Path zipFile, Path dest, java.nio.charset.Charset cs) throws IOException {
        try (ZipInputStream zin = new ZipInputStream(Files.newInputStream(zipFile), cs)) {
            ZipEntry ze;
            while ((ze = zin.getNextEntry()) != null) {
                String name = ze.getName().replace('\\', '/');
                if (name.startsWith("__MACOSX/") || name.contains("/__MACOSX/")) continue; // lixo de zip feito no Mac
                Path out = dest.resolve(name).normalize();
                if (!out.startsWith(dest)) throw new IOException("Arquivo inválido dentro do mapa: " + name);
                if (ze.isDirectory() || name.endsWith("/")) {
                    Files.createDirectories(out);
                } else {
                    Files.createDirectories(out.getParent());
                    Files.copy(zin, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private String extractWorld(Profile p, Path zipFile, String title) throws IOException {
        Path saves = zipFile.getParent();
        Path tmp = Files.createTempDirectory(saves, ".peppa-world-");
        try {
            try {
                unzip(zipFile, tmp, java.nio.charset.StandardCharsets.UTF_8);
            } catch (IllegalArgumentException | java.util.zip.ZipException e) {
                // Nomes de arquivo fora do UTF-8 (zip feito no Windows antigo): tenta de novo com a codificação antiga.
                deleteTree(tmp);
                Files.createDirectories(tmp);
                unzip(zipFile, tmp, java.nio.charset.Charset.forName("IBM437"));
            }
            // O mundo é a pasta que tem o level.dat (às vezes fica uma ou duas pastas para dentro).
            Path world;
            try (Stream<Path> s = Files.walk(tmp, 4)) {
                world = s.filter(f -> f.getFileName().toString().equals("level.dat"))
                        .map(Path::getParent).min(java.util.Comparator.comparingInt(Path::getNameCount)).orElse(null);
            }
            if (world == null) throw new IOException("Esse arquivo não tem um mundo do Minecraft (falta o level.dat).");
            String base = title.replaceAll("[\\\\/:*?\"<>|]", "").trim();
            if (base.isEmpty()) base = "Mapa";
            String name = base;
            for (int i = 2; Files.exists(saves.resolve(name)); i++) name = base + " (" + i + ")";
            Files.move(world, saves.resolve(name));
            return name;
        } finally {
            deleteTree(tmp);
            Files.deleteIfExists(zipFile);
        }
    }

    public Entry addLocalJar(Profile p, Path jar) throws IOException {
        Pack pack = load(p);
        Entry e = new Entry();
        e.local = true;
        e.fileName = jar.getFileName().toString();
        e.title = e.fileName.replaceAll("\\.jar$", "");
        e.size = Files.size(jar);
        Path target = modPath(p, e);
        Files.createDirectories(target.getParent());
        Files.copy(jar, target, StandardCopyOption.REPLACE_EXISTING);
        pack.mods.removeIf(x -> x.fileName.equals(e.fileName));
        pack.mods.add(e);
        save(p, pack);
        return e;
    }

    /** Gera um .mrpack que abre no Peppa Client, no Modrinth App, no Prism e em outros launchers. */
    public void export(Profile p, Path out, boolean includeConfig) throws IOException {
        Pack pack = load(p);
        Path game = p.gameDir(dirs);
        JsonObject idx = new JsonObject();
        idx.addProperty("formatVersion", 1);
        idx.addProperty("game", "minecraft");
        idx.addProperty("versionId", p.packVersion == null ? "1.0.0" : p.packVersion);
        idx.addProperty("name", p.name);
        idx.addProperty("summary", "Feito no Peppa Client");
        JsonArray files = new JsonArray();
        List<Entry> locals = new ArrayList<>();
        for (Entry e : pack.mods) {
            // .jar próprio e mapas (já extraídos) vão dentro do arquivo, em overrides/
            if (e.local || e.url == null || ContentKind.of(e.kind) == ContentKind.WORLD) {
                locals.add(e);
                continue;
            }
            Path f = modPath(p, e);
            JsonObject o = new JsonObject();
            o.addProperty("path", ContentKind.of(e.kind).folder + "/" + e.fileName);
            JsonObject h = new JsonObject();
            h.addProperty("sha1", hash(f, "SHA-1"));
            h.addProperty("sha512", hash(f, "SHA-512"));
            o.add("hashes", h);
            JsonArray dl = new JsonArray();
            dl.add(e.url);
            o.add("downloads", dl);
            o.addProperty("fileSize", Files.size(f));
            files.add(o);
        }
        idx.add("files", files);
        JsonObject deps = new JsonObject();
        deps.addProperty("minecraft", p.mcVersion);
        if (p.hasLoader()) {
            String key = switch (p.loader.toLowerCase()) {
                case "fabric" -> "fabric-loader";
                case "quilt" -> "quilt-loader";
                default -> p.loader.toLowerCase();
            };
            deps.addProperty(key, p.loaderVersion);
        }
        idx.add("dependencies", deps);

        Files.createDirectories(out.toAbsolutePath().getParent());
        Path tmp = out.resolveSibling(out.getFileName() + ".tmp");
        try (OutputStream os = Files.newOutputStream(tmp); ZipOutputStream zip = new ZipOutputStream(os)) {
            zip.putNextEntry(new ZipEntry("modrinth.index.json"));
            zip.write(Json.GSON.toJson(idx).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            for (Entry e : locals) {
                Path src = modPath(p, e);
                if (Files.isDirectory(src)) {
                    try (Stream<Path> s = Files.walk(src)) {
                        for (Path f : s.filter(Files::isRegularFile).toList()) {
                            addFile(zip, "overrides/" + game.relativize(f).toString().replace('\\', '/'), f);
                        }
                    }
                } else {
                    addFile(zip, "overrides/" + ContentKind.of(e.kind).folder + "/" + e.fileName, src);
                }
            }
            if (includeConfig && Files.isDirectory(game.resolve("config"))) {
                try (Stream<Path> s = Files.walk(game.resolve("config"))) {
                    for (Path f : s.filter(Files::isRegularFile).toList()) {
                        addFile(zip, "overrides/" + game.relativize(f).toString().replace('\\', '/'), f);
                    }
                }
            }
        }
        Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void addFile(ZipOutputStream zip, String name, Path f) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        Files.copy(f, zip);
        zip.closeEntry();
    }

    private static String hash(Path f, String algo) throws IOException {
        try (InputStream in = Files.newInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance(algo);
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0) md.update(buf, 0, r);
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
