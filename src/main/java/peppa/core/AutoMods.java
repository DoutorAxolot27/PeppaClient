package peppa.core;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Mods que o launcher instala sozinho nas versões "Vanilla otimizado": desempenho (Sodium, Lithium, FerriteCore…)
 * e o CustomSkinLoader, que faz a skin da conta aparecer no jogo. Vêm do Modrinth, com as dependências obrigatórias.
 * O que já foi instalado fica anotado em mods/.peppa-auto.json para não baixar de novo.
 */
public final class AutoMods {
    private static final String STATE = ".peppa-auto.json";

    private AutoMods() {}

    public static void ensure(Profile p, String mc, String loader, Dirs dirs, Downloader d, ModrinthClient modrinth,
                              Progress pr) {
        List<String> wanted = p.autoMods;
        if (wanted == null || wanted.isEmpty()) return;
        Path mods = p.gameDir(dirs).resolve("mods");
        Path state = mods.resolve(STATE);
        JsonObject done = new JsonObject();
        try {
            Files.createDirectories(mods);
            if (Files.exists(state)) done = Json.read(state);
        } catch (IOException ignored) {
        }
        String key = mc + "|" + loader;
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>(wanted);
        boolean changed = false;
        while (!queue.isEmpty()) {
            String slug = queue.poll();
            if (!seen.add(slug)) continue;
            JsonObject entry = Json.obj(done, slug);
            if (entry != null && key.equals(Json.str(entry, "for"))
                    && Files.isRegularFile(mods.resolve(Json.str(entry, "file")))) {
                for (var dep : Json.arr(entry, "deps") == null ? new com.google.gson.JsonArray() : Json.arr(entry, "deps")) {
                    queue.add(dep.getAsString());
                }
                continue;
            }
            try {
                var found = modrinth.latest(slug, mc, loader);
                if (found.isEmpty()) {
                    pr.log("[auto] " + slug + " não tem versão para " + mc + " " + loader + " (pulado)");
                    continue;
                }
                ModrinthClient.Version v = found.get();
                pr.update(I18n.t("progress.downloading", slug), -1);
                // versão antiga deste mod (de outra versão do jogo) sai da pasta
                if (entry != null && Json.str(entry, "file") != null && !Json.str(entry, "file").equals(v.fileName())) {
                    Files.deleteIfExists(mods.resolve(Json.str(entry, "file")));
                }
                d.download(new Downloader.Task(v.url(), mods.resolve(v.fileName()), v.sha1(), v.size()));
                JsonObject e = new JsonObject();
                e.addProperty("file", v.fileName());
                e.addProperty("for", key);
                com.google.gson.JsonArray deps = new com.google.gson.JsonArray();
                for (ModrinthClient.Dependency dep : v.dependencies()) {
                    if (!"required".equals(dep.type()) || dep.projectId() == null) continue;
                    deps.add(dep.projectId());
                    queue.add(dep.projectId());
                }
                e.add("deps", deps);
                done.add(slug, e);
                changed = true;
                pr.log("[auto] " + slug + " " + v.versionNumber());
            } catch (IOException ex) {
                // sem internet ou mod fora do ar: o jogo abre mesmo assim
                pr.log("[auto] não deu para baixar " + slug + ": " + ex.getMessage());
            }
        }
        if (changed) {
            try {
                Json.write(state, done);
            } catch (IOException ignored) {
            }
        }
    }

    /** Remove os mods que este launcher instalou sozinho na pasta do jogo (e os arquivos de skin dele). */
    public static void uninstall(Path gameDir) {
        Path mods = gameDir.resolve("mods");
        Path state = mods.resolve(STATE);
        try {
            if (Files.exists(state)) {
                JsonObject done = Json.read(state);
                for (var e : done.entrySet()) {
                    String file = Json.str(e.getValue().getAsJsonObject(), "file");
                    if (file != null) Files.deleteIfExists(mods.resolve(file));
                }
                Files.deleteIfExists(state);
            }
            Files.deleteIfExists(gameDir.resolve("CustomSkinLoader").resolve("ExtraList").resolve("PeppaClient.json"));
        } catch (IOException ignored) {
            // se não der, os arquivos ficam; não impede o launcher de abrir
        }
    }

    /**
     * Entrega a skin da conta offline ao CustomSkinLoader (pasta LocalSkin), para ela aparecer no jogo.
     * Só você vê: outros jogadores no servidor continuam vendo a skin padrão.
     */
    public static void syncSkin(Profile p, Account a, Dirs dirs, SkinService skins, Progress pr) {
        if (a == null || a.isMicrosoft()) return; // contas originais já usam a skin da conta
        if (p.autoMods == null || !p.autoMods.contains("customskinloader")) return;
        try {
            Path src = skins.skinFor(a);
            Path dir = p.gameDir(dirs).resolve("CustomSkinLoader").resolve("LocalSkin").resolve("skins");
            Path target = dir.resolve(a.username + ".png");
            if (src == null) {
                Files.deleteIfExists(target);
                return;
            }
            Files.createDirectories(dir);
            Files.copy(src, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            // "ExtraList" do CustomSkinLoader entra no topo da lista de busca: a skin do launcher vem antes da Mojang.
            Path extra = p.gameDir(dirs).resolve("CustomSkinLoader").resolve("ExtraList").resolve("PeppaClient.json");
            JsonObject site = new JsonObject();
            site.addProperty("name", "PeppaClient");
            site.addProperty("type", "Legacy");
            site.addProperty("checkPNG", false);
            site.addProperty("skin", "LocalSkin/skins/{USERNAME}.png");
            site.addProperty("model", "auto");
            site.addProperty("cape", "LocalSkin/capes/{USERNAME}.png");
            site.addProperty("elytra", "LocalSkin/elytras/{USERNAME}.png");
            Json.write(extra, site);
            pr.log("[skin] " + a.username + " → " + target);
        } catch (IOException e) {
            pr.log("[skin] não deu para preparar a skin: " + e.getMessage());
        }
    }
}
