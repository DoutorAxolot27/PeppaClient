package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** API pública do Modrinth (não precisa de chave): busca de mods, versões compatíveis e dependências. */
public final class ModrinthClient {
    private static final String API = "https://api.modrinth.com/v2/";
    private static final String UA = "APSO-Studio/PeppaClient/" + GameLauncher.VERSION;

    public record Hit(String projectId, String slug, String title, String description, String iconUrl,
                      long downloads, String author) {}

    public record Dependency(String projectId, String versionId, String type) {}

    public record Version(String id, String projectId, String versionNumber, String fileName, String url,
                          String sha1, String sha512, long size, List<Dependency> dependencies) {}

    public record Project(String id, String title, String iconUrl) {}

    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();

    /** Tags de loader aceitas pelo Modrinth para cada loader do launcher. */
    public static List<String> loaderTags(String loader, String mc) {
        return switch (loader == null ? "" : loader.toLowerCase()) {
            case "forge" -> List.of("forge");
            case "neoforge" -> "1.20.1".equals(mc) ? List.of("neoforge", "forge") : List.of("neoforge");
            case "fabric" -> List.of("fabric");
            case "quilt" -> List.of("quilt", "fabric");
            default -> List.of("minecraft");
        };
    }

    public List<Hit> search(String query, String mc, String loader) throws IOException {
        JsonArray facets = new JsonArray();
        JsonArray loaders = new JsonArray();
        for (String t : loaderTags(loader, mc)) loaders.add("categories:" + t);
        facets.add(loaders);
        facets.add(single("versions:" + mc));
        facets.add(single("project_type:mod"));
        String q = query == null ? "" : query.trim();
        String url = "search?limit=25&index=" + (q.isEmpty() ? "downloads" : "relevance")
                + "&query=" + enc(q) + "&facets=" + enc(facets.toString());
        List<Hit> out = new ArrayList<>();
        for (JsonElement el : Json.arr(getObj(url), "hits")) {
            JsonObject h = el.getAsJsonObject();
            out.add(new Hit(Json.str(h, "project_id"), Json.str(h, "slug"), Json.str(h, "title"),
                    Json.str(h, "description"), Json.str(h, "icon_url"), Json.num(h, "downloads", 0),
                    Json.str(h, "author")));
        }
        return out;
    }

    /** Versão mais nova do projeto compatível com a versão do jogo e o loader (prefere "release"). */
    public Optional<Version> latest(String projectIdOrSlug, String mc, String loader) throws IOException {
        JsonArray loaders = new JsonArray();
        loaderTags(loader, mc).forEach(loaders::add);
        String url = "project/" + enc(projectIdOrSlug) + "/version?loaders=" + enc(loaders.toString())
                + "&game_versions=" + enc(single(mc).toString());
        JsonArray arr = JsonParser.parseString(get(url)).getAsJsonArray();
        JsonObject best = null;
        for (JsonElement el : arr) {
            JsonObject v = el.getAsJsonObject();
            if (best == null) best = v;
            if ("release".equals(Json.str(v, "version_type"))) {
                best = v;
                break;
            }
        }
        return best == null ? Optional.empty() : Optional.of(parseVersion(best));
    }

    public Version version(String versionId) throws IOException {
        return parseVersion(getObj("version/" + enc(versionId)));
    }

    public Project project(String idOrSlug) throws IOException {
        JsonObject p = getObj("project/" + enc(idOrSlug));
        return new Project(Json.str(p, "id"), Json.str(p, "title"), Json.str(p, "icon_url"));
    }

    private static Version parseVersion(JsonObject v) throws IOException {
        JsonArray files = Json.arr(v, "files");
        if (files == null || files.isEmpty()) throw new IOException("Versão sem arquivo no Modrinth");
        JsonObject file = files.get(0).getAsJsonObject();
        for (JsonElement f : files) {
            JsonObject o = f.getAsJsonObject();
            if (o.has("primary") && o.get("primary").getAsBoolean()) file = o;
        }
        List<Dependency> deps = new ArrayList<>();
        JsonArray d = Json.arr(v, "dependencies");
        if (d != null) {
            for (JsonElement el : d) {
                JsonObject o = el.getAsJsonObject();
                deps.add(new Dependency(Json.str(o, "project_id"), Json.str(o, "version_id"), Json.str(o, "dependency_type")));
            }
        }
        JsonObject hashes = Json.obj(file, "hashes");
        return new Version(Json.str(v, "id"), Json.str(v, "project_id"), Json.str(v, "version_number"),
                Json.str(file, "filename"), Json.str(file, "url"), Json.str(hashes, "sha1"),
                Json.str(hashes, "sha512"), Json.num(file, "size", 0), deps);
    }

    private JsonObject getObj(String path) throws IOException {
        return Json.parse(get(path));
    }

    private String get(String path) throws IOException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(API + path)).timeout(Duration.ofSeconds(30))
                .header("User-Agent", UA).header("Accept", "application/json").GET().build();
        try {
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 404) throw new IOException("Não encontrado no Modrinth: " + path);
            if (r.statusCode() == 429) throw new IOException("Muitas buscas seguidas no Modrinth. Espere um pouco.");
            if (r.statusCode() != 200) throw new IOException("Modrinth respondeu " + r.statusCode());
            return r.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrompido", e);
        }
    }

    private static JsonArray single(String s) {
        JsonArray a = new JsonArray();
        a.add(s);
        return a;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
