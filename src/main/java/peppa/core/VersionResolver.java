package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Lê os JSONs de versão e junta filho (Forge) com pai (vanilla) via inheritsFrom. */
public final class VersionResolver {
    public static final String MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    /** Propriedade interna: id da versão vanilla de onde vem o client.jar. */
    public static final String VANILLA_ID = "_peppaVanillaId";

    private final Dirs dirs;
    private final Downloader downloader;
    private JsonObject manifest;

    public VersionResolver(Dirs dirs, Downloader downloader) {
        this.dirs = dirs;
        this.downloader = downloader;
    }

    private synchronized JsonObject manifest() throws IOException {
        if (manifest != null) return manifest;
        Path cache = dirs.versions().resolve("version_manifest_v2.json");
        try {
            String text = downloader.fetchString(MANIFEST);
            manifest = Json.parse(text);
            Json.write(cache, manifest);
        } catch (IOException e) {
            if (!Files.exists(cache)) throw new IOException("Sem internet e sem cache da lista de versões", e);
            manifest = Json.read(cache);
        }
        return manifest;
    }

    /** A última versão "release" do Minecraft. */
    public String latestRelease() throws IOException {
        return Json.str(Json.obj(manifest(), "latest"), "release");
    }

    /** Versões "release" do Minecraft, da mais nova para a mais antiga. */
    public java.util.List<String> releases() throws IOException {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (JsonElement el : Json.arr(manifest(), "versions")) {
            JsonObject v = el.getAsJsonObject();
            if ("release".equals(Json.str(v, "type"))) out.add(Json.str(v, "id"));
        }
        return out;
    }

    public Path ensureVanillaJson(String id) throws IOException {
        Path p = dirs.versionJson(id);
        if (Files.exists(p)) return p;
        for (JsonElement el : Json.arr(manifest(), "versions")) {
            JsonObject v = el.getAsJsonObject();
            if (id.equals(Json.str(v, "id"))) {
                downloader.download(new Downloader.Task(Json.str(v, "url"), p, Json.str(v, "sha1"), 0));
                return p;
            }
        }
        throw new IOException("Versão " + id + " não existe na lista da Mojang");
    }

    public JsonObject loadMerged(String id) throws IOException {
        Path p = dirs.versionJson(id);
        if (!Files.exists(p)) ensureVanillaJson(id);
        JsonObject json = Json.read(p);
        String parent = Json.str(json, "inheritsFrom");
        if (parent == null) {
            if (Json.obj(json, "downloads") != null && Json.obj(Json.obj(json, "downloads"), "client") != null) {
                json.addProperty(VANILLA_ID, id);
            }
            return json;
        }
        return merge(loadMerged(parent), json);
    }

    static JsonObject merge(JsonObject parent, JsonObject child) {
        JsonObject out = parent.deepCopy();
        for (Map.Entry<String, JsonElement> e : child.entrySet()) {
            switch (e.getKey()) {
                case "inheritsFrom" -> { }
                case "libraries" -> out.add("libraries", mergeLibraries(Json.arr(parent, "libraries"), e.getValue().getAsJsonArray()));
                case "arguments" -> out.add("arguments", mergeArguments(Json.obj(parent, "arguments"), e.getValue().getAsJsonObject()));
                default -> out.add(e.getKey(), e.getValue().deepCopy());
            }
        }
        return out;
    }

    /** Bibliotecas do filho vêm primeiro e substituem as do pai com o mesmo grupo:artefato. */
    private static JsonArray mergeLibraries(JsonArray parent, JsonArray child) {
        // Dentro de um mesmo JSON a lib pode repetir com regras de SO diferentes: mantém todas.
        Set<String> childKeys = new HashSet<>();
        JsonArray out = new JsonArray();
        for (JsonElement el : child) {
            childKeys.add(libKey(el));
            out.add(el.deepCopy());
        }
        if (parent != null) {
            for (JsonElement el : parent) {
                if (!childKeys.contains(libKey(el))) out.add(el.deepCopy());
            }
        }
        return out;
    }

    private static String libKey(JsonElement el) {
        return Maven.key(Json.str(el.getAsJsonObject(), "name"));
    }

    private static JsonObject mergeArguments(JsonObject parent, JsonObject child) {
        JsonObject out = parent == null ? new JsonObject() : parent.deepCopy();
        for (String k : new String[]{"game", "jvm"}) {
            JsonArray a = new JsonArray();
            if (Json.arr(out, k) != null) a.addAll(Json.arr(out, k));
            if (Json.arr(child, k) != null) a.addAll(Json.arr(child, k));
            out.add(k, a);
        }
        return out;
    }

    /** Java exigido pela versão (1.20.1 = 17, 1.8.9 = 8). */
    public static int requiredJava(JsonObject merged) {
        JsonObject jv = Json.obj(merged, "javaVersion");
        return jv == null ? 8 : (int) Json.num(jv, "majorVersion", 8);
    }
}
