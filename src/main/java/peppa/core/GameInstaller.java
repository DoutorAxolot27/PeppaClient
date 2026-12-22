package peppa.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Garante que tudo de um perfil está no disco: JSON, client.jar, bibliotecas, assets e Forge. */
public final class GameInstaller {
    public static final String RESOURCES = "https://resources.download.minecraft.net/";

    private final Dirs dirs;
    private final Downloader downloader;
    private final VersionResolver resolver;
    private final ForgeInstaller forge;
    private final FabricInstaller fabric;

    public GameInstaller(Dirs dirs) {
        this.dirs = dirs;
        this.downloader = new Downloader();
        this.resolver = new VersionResolver(dirs, downloader);
        this.forge = new ForgeInstaller(dirs, downloader);
        this.fabric = new FabricInstaller(dirs, downloader);
    }

    public VersionResolver resolver() {
        return resolver;
    }

    public Downloader downloader() {
        return downloader;
    }

    /** Versão real do Minecraft do perfil ("latest" vira a última versão lançada). */
    public String resolveMc(Profile p) throws IOException {
        return p.isLatest() ? resolver.latestRelease() : p.mcVersion;
    }

    public String ensureInstalled(Profile p, Progress pr) throws IOException {
        String mc = resolveMc(p);
        pr.update(I18n.t("progress.checking", mc), -1);
        resolver.ensureVanillaJson(mc);
        installFiles(mc, pr);
        boolean optifine = p.optifine && OptiFine.supports(p);
        // OptiFine ligado: usa o que já está guardado ou baixa do site oficial (uma vez por versão)
        OptiFine.Jar of = null;
        if (optifine) {
            var have = OptiFine.find(dirs, mc);
            of = have.isPresent() ? have.get() : OptiFine.download(dirs, mc, downloader, pr);
        }
        if (!p.hasLoader()) {
            if (of == null) return mc;
            Path vanillaJar = dirs.version(mc).resolve(mc + ".jar");
            Path java = Path.of(System.getProperty("java.home"), "bin", OS.javaExecutable());
            String id = OptiFine.installVanilla(dirs, of, vanillaJar, java, pr);
            installFiles(id, pr);
            return id;
        }

        String loader = p.loader.toLowerCase();
        String lv = p.loaderVersion;
        if (Profile.RECOMMENDED.equalsIgnoreCase(lv) || "latest".equalsIgnoreCase(lv)) {
            pr.update(I18n.t("dialog.searchingRecommended", p.loaderName()), -1);
            lv = LoaderVersions.recommended(downloader, loader, mc);
            pr.log(p.loaderName() + " recomendado para " + mc + ": " + lv);
        }
        String loaderVersion = lv;
        String id = switch (loader) {
            case "forge", "neoforge" -> {
                Path java = JavaFinder.pick(JavaFinder.discover(dirs), 17)
                        .map(JavaFinder.JavaInstall::executable)
                        .orElse(Path.of(System.getProperty("java.home"), "bin", OS.javaExecutable()));
                yield forge.install(loader, mc, loaderVersion, java, pr);
            }
            case "fabric", "quilt" -> fabric.install(loader, mc, loaderVersion, pr);
            default -> throw new IOException("Loader não suportado: " + p.loader);
        };
        installFiles(id, pr);
        AutoMods.ensure(p, mc, loader, dirs, downloader, new ModrinthClient(), pr);
        return id;
    }

    private void installFiles(String id, Progress pr) throws IOException {
        JsonObject v = resolver.loadMerged(id);
        ensureClientJar(v, id, pr);

        List<Downloader.Task> tasks = new ArrayList<>();
        List<String> missingGenerated = new ArrayList<>();
        for (Libraries.Lib l : Libraries.resolve(v, dirs)) {
            if (l.generated()) {
                if (!Files.isRegularFile(l.path())) missingGenerated.add(l.path().toString());
            } else {
                tasks.add(l.task());
            }
        }
        downloader.downloadAll(tasks, pr, I18n.t("progress.libraries", id));
        if (!missingGenerated.isEmpty()) {
            Files.deleteIfExists(dirs.version(id).resolve(".peppa-installed"));
            throw new IOException("Arquivos do Forge ausentes (reinstale o perfil): " + missingGenerated);
        }
        downloadAssets(v, pr);
    }

    /** Caminho do JAR do jogo que vai no classpath. */
    public Path clientJar(JsonObject merged, String id) {
        String jarId = Json.str(merged, "jar");
        if (jarId == null) jarId = id;
        return dirs.version(jarId).resolve(jarId + ".jar");
    }

    private void ensureClientJar(JsonObject v, String id, Progress pr) throws IOException {
        String vanillaId = Json.str(v, VersionResolver.VANILLA_ID);
        JsonObject client = Json.obj(Json.obj(v, "downloads"), "client");
        if (vanillaId == null || client == null) throw new IOException("Versão " + id + " sem client.jar");
        Path vanillaJar = dirs.version(vanillaId).resolve(vanillaId + ".jar");
        pr.update(I18n.t("progress.downloadMc", vanillaId), -1);
        downloader.download(new Downloader.Task(Json.str(client, "url"), vanillaJar, Json.str(client, "sha1"),
                Json.num(client, "size", 0)));
        Path target = clientJar(v, id);
        if (!target.equals(vanillaJar)
                && (!Files.exists(target) || Files.size(target) != Files.size(vanillaJar))) {
            // Mesmo comportamento do launcher oficial: a versão Forge recebe uma cópia do jar vanilla.
            Files.createDirectories(target.getParent());
            Files.copy(vanillaJar, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void downloadAssets(JsonObject v, Progress pr) throws IOException {
        JsonObject ai = Json.obj(v, "assetIndex");
        if (ai == null) return;
        String indexId = Json.str(ai, "id");
        Path index = dirs.assets().resolve("indexes").resolve(indexId + ".json");
        downloader.download(new Downloader.Task(Json.str(ai, "url"), index, Json.str(ai, "sha1"), Json.num(ai, "size", 0)));
        JsonObject idx = Json.read(index);
        List<Downloader.Task> tasks = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : Json.obj(idx, "objects").entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            String hash = Json.str(o, "hash");
            String rel = hash.substring(0, 2) + "/" + hash;
            tasks.add(new Downloader.Task(RESOURCES + rel, dirs.assets().resolve("objects").resolve(rel), hash,
                    Json.num(o, "size", 0)));
        }
        downloader.downloadAll(tasks, pr, I18n.t("progress.assets", indexId));
    }

    /** Pasta de assets "virtual" usada por versões muito antigas (pré-1.7.3). */
    public Path prepareLegacyAssets(JsonObject v, Path gameDir) throws IOException {
        JsonObject ai = Json.obj(v, "assetIndex");
        if (ai == null) return dirs.assets();
        String indexId = Json.str(ai, "id");
        JsonObject idx = Json.read(dirs.assets().resolve("indexes").resolve(indexId + ".json"));
        boolean virtual = idx.has("virtual") && idx.get("virtual").getAsBoolean();
        boolean mapRes = idx.has("map_to_resources") && idx.get("map_to_resources").getAsBoolean();
        if (!virtual && !mapRes) return dirs.assets();
        Path dest = mapRes ? gameDir.resolve("resources") : dirs.assets().resolve("virtual").resolve(indexId);
        for (Map.Entry<String, JsonElement> e : Json.obj(idx, "objects").entrySet()) {
            String hash = Json.str(e.getValue().getAsJsonObject(), "hash");
            Path src = dirs.assets().resolve("objects").resolve(hash.substring(0, 2)).resolve(hash);
            Path dst = dest.resolve(e.getKey());
            if (!Files.exists(dst) && Files.exists(src)) {
                Files.createDirectories(dst.getParent());
                Files.copy(src, dst);
            }
        }
        return dest;
    }
}
