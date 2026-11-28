package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Transforma a lista "libraries" de uma versão em arquivos concretos para este sistema. */
public final class Libraries {

    public record Lib(String name, Path path, String url, String sha1, long size, List<String> fallbacks,
                      boolean natives, List<String> extractExclude, boolean optional) {
        /** Sem URL = arquivo gerado localmente pelo instalador do Forge. */
        public boolean generated() {
            return url == null || url.isBlank();
        }

        public Downloader.Task task() {
            return new Downloader.Task(url, path, sha1, size, fallbacks, optional);
        }
    }

    private Libraries() {}

    public static List<Lib> resolve(JsonObject version, Dirs dirs) {
        Map<Path, Lib> out = new LinkedHashMap<>();
        JsonArray libs = Json.arr(version, "libraries");
        if (libs == null) return List.of();
        for (JsonElement el : libs) {
            JsonObject lib = el.getAsJsonObject();
            if (!Rules.allowed(Json.arr(lib, "rules"))) continue;
            String name = Json.str(lib, "name");
            JsonObject downloads = Json.obj(lib, "downloads");
            JsonObject nativesMap = Json.obj(lib, "natives");
            boolean legacy = downloads == null;
            String base = Maven.fixRepo(Json.str(lib, "url"));
            // Forge antigo marca libs só de servidor com serverreq e sem clientreq: podem falhar sem travar.
            boolean optional = legacy && lib.has("serverreq") && !lib.has("clientreq");

            boolean hasMain = downloads != null ? Json.obj(downloads, "artifact") != null : nativesMap == null;
            if (hasMain) {
                Lib l;
                if (downloads != null) {
                    JsonObject a = Json.obj(downloads, "artifact");
                    String rel = Json.str(a, "path") != null ? Json.str(a, "path") : Maven.path(name);
                    l = new Lib(name, dirs.libraries().resolve(rel), Json.str(a, "url"), Json.str(a, "sha1"),
                            Json.num(a, "size", 0), List.of(), false, List.of(), false);
                } else {
                    String rel = Maven.path(name);
                    // Fabric/Quilt informam sha1 e size no próprio item da lib.
                    l = new Lib(name, dirs.libraries().resolve(rel), base + rel, Json.str(lib, "sha1"),
                            Json.num(lib, "size", 0), fallbacks(base, rel), false, List.of(), optional);
                }
                out.putIfAbsent(l.path(), l);
            }

            if (nativesMap != null && Json.str(nativesMap, OS.mojangName()) != null) {
                String classifier = Json.str(nativesMap, OS.mojangName()).replace("${arch}", OS.is64Bit() ? "64" : "32");
                List<String> exclude = new ArrayList<>();
                JsonObject extract = Json.obj(lib, "extract");
                if (extract != null && Json.arr(extract, "exclude") != null) {
                    for (JsonElement x : Json.arr(extract, "exclude")) exclude.add(x.getAsString());
                }
                JsonObject classifiers = downloads == null ? null : Json.obj(downloads, "classifiers");
                JsonObject nat = classifiers == null ? null : Json.obj(classifiers, classifier);
                Lib l;
                if (nat != null) {
                    l = new Lib(name, dirs.libraries().resolve(Json.str(nat, "path")), Json.str(nat, "url"),
                            Json.str(nat, "sha1"), Json.num(nat, "size", 0), List.of(), true, exclude, false);
                } else {
                    String rel = Maven.path(name + ":" + classifier);
                    l = new Lib(name, dirs.libraries().resolve(rel), base + rel, null, 0,
                            fallbacks(base, rel), true, exclude, optional);
                }
                out.putIfAbsent(l.path(), l);
            }
        }
        return new ArrayList<>(out.values());
    }

    private static List<String> fallbacks(String base, String rel) {
        List<String> f = new ArrayList<>();
        for (String repo : new String[]{Maven.MOJANG, Maven.FORGE, Maven.CENTRAL}) {
            if (!repo.equals(base)) f.add(repo + rel);
        }
        return f;
    }
}
