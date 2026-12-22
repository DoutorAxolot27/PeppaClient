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

    public record Project(String id, String title, String iconUrl, String type) {}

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

    /** Categoria para o filtro: name vai na busca, label aparece na tela. */
    public record Category(String name, String label) {}

    public List<Hit> search(String query, String mc, String loader) throws IOException {
        return search(query, mc, loader, ContentKind.MOD, null, null);
    }

    /**
     * @param sort "relevance", "downloads", "newest", "updated" ou null (relevância com texto, downloads sem)
     * @param category nome da categoria do Modrinth ou null
     */
    public List<Hit> search(String query, String mc, String loader, ContentKind kind, String sort, String category)
            throws IOException {
        if (!kind.onModrinth()) return List.of();
        JsonArray facets = new JsonArray();
        if (kind == ContentKind.MOD) {
            JsonArray loaders = new JsonArray();
            for (String t : loaderTags(loader, mc)) loaders.add("categories:" + t);
            facets.add(loaders);
        }
        facets.add(single("versions:" + mc));
        facets.add(single("project_type:" + kind.modrinthType));
        if (category != null && !category.isBlank()) facets.add(single("categories:" + category));
        String q = query == null ? "" : query.trim();
        String index = sort != null ? sort : q.isEmpty() ? "downloads" : "relevance";
        String url = "search?limit=30&index=" + enc(index)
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
        return latest(projectIdOrSlug, mc, loader, ContentKind.MOD);
    }

    /** Shaders e texturas não dependem do loader; data packs usam o "loader" datapack. */
    public Optional<Version> latest(String projectIdOrSlug, String mc, String loader, ContentKind kind) throws IOException {
        JsonArray loaders = new JsonArray();
        switch (kind) {
            case MOD -> loaderTags(loader, mc).forEach(loaders::add);
            case DATAPACK -> loaders.add("datapack");
            default -> { }
        }
        String url = "project/" + enc(projectIdOrSlug) + "/version?game_versions=" + enc(single(mc).toString())
                + (loaders.isEmpty() ? "" : "&loaders=" + enc(loaders.toString()));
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
        return new Project(Json.str(p, "id"), Json.str(p, "title"), Json.str(p, "icon_url"), Json.str(p, "project_type"));
    }

    /** Categorias do Modrinth para um tipo de conteúdo (ex.: "adventure", "optimization", "realistic"). */
    public List<Category> categories(ContentKind kind) throws IOException {
        if (!kind.onModrinth()) return List.of();
        // Para o Modrinth, data packs usam as mesmas categorias dos mods.
        return categories(kind == ContentKind.DATAPACK ? "mod" : kind.modrinthType);
    }

    List<Category> categories(String type) throws IOException {
        List<Category> out = new ArrayList<>();
        for (JsonElement el : JsonParser.parseString(get("tag/category")).getAsJsonArray()) {
            JsonObject c = el.getAsJsonObject();
            if (!type.equals(Json.str(c, "project_type"))) continue;
            String name = Json.str(c, "name");
            if (name == null) continue;
            String label = Character.toUpperCase(name.charAt(0)) + name.substring(1).replace('-', ' ');
            out.add(new Category(name, label));
        }
        out.sort((a, b) -> a.label().compareToIgnoreCase(b.label()));
        return out;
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
