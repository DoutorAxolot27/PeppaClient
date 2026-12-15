package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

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

/** API oficial do CurseForge (precisa da chave do usuário): busca de mods, arquivo compatível e dependências. */
public final class CurseForgeClient {
    private static final String API = "https://api.curseforge.com/v1/";
    private static final int MINECRAFT = 432;
    private static final int MODS = 6;

    /** downloadUrl nulo = o autor não permite download fora do site/app oficial. */
    public record CfFile(long modId, long fileId, String displayName, String fileName, String url, String sha1,
                         long size, List<Long> requiredMods) {}

    public record CfMod(long id, String name, String iconUrl, String websiteUrl, long classId) {}

    private final String key;
    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();

    public CurseForgeClient(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("Coloque a chave da API do CurseForge em config → Integrações.");
        }
        this.key = key.trim();
    }

    /** Tipo de loader no CurseForge: 1 Forge, 4 Fabric, 5 Quilt, 6 NeoForge. */
    static int loaderType(String loader) {
        return switch (loader == null ? "" : loader.toLowerCase()) {
            case "forge" -> 1;
            case "fabric" -> 4;
            case "quilt" -> 5;
            case "neoforge" -> 6;
            default -> 0;
        };
    }

    public List<ModpackCreator.Hit> search(String query, String mc, String loader) throws IOException {
        return search(query, mc, loader, ContentKind.MOD, null, null);
    }

    /** Campo de ordenação do CurseForge: 2 popularidade, 3 atualizado, 6 downloads, 11 lançamento. */
    static int sortField(String sort) {
        if (sort == null) return 2;
        return switch (sort) {
            case "downloads" -> 6;
            case "newest" -> 11;
            case "updated" -> 3;
            default -> 2;
        };
    }

    /**
     * @param sort "relevance", "downloads", "newest", "updated" ou null
     * @param category id da categoria do CurseForge (texto) ou null
     */
    public List<ModpackCreator.Hit> search(String query, String mc, String loader, ContentKind kind, String sort,
                                           String category) throws IOException {
        StringBuilder url = new StringBuilder("mods/search?gameId=" + MINECRAFT + "&classId=" + kind.curseforgeClass
                + "&pageSize=30&sortField=" + sortField(sort) + "&sortOrder=desc&gameVersion=" + enc(mc));
        int lt = kind == ContentKind.MOD ? loaderType(loader) : 0;
        if (lt > 0) url.append("&modLoaderType=").append(lt);
        if (category != null && !category.isBlank()) url.append("&categoryId=").append(enc(category));
        if (query != null && !query.isBlank()) url.append("&searchFilter=").append(enc(query.trim()));
        List<ModpackCreator.Hit> out = new ArrayList<>();
        for (JsonElement el : Json.arr(get(url.toString()), "data")) {
            JsonObject m = el.getAsJsonObject();
            JsonArray authors = Json.arr(m, "authors");
            String author = authors == null || authors.isEmpty() ? "?" : Json.str(authors.get(0).getAsJsonObject(), "name");
            JsonObject logo = Json.obj(m, "logo");
            out.add(new ModpackCreator.Hit(ModpackCreator.CURSEFORGE, "cf:" + Json.num(m, "id", 0), Json.str(m, "name"),
                    Json.str(m, "summary"), logo == null ? null : Json.str(logo, "thumbnailUrl"),
                    Json.num(m, "downloadCount", 0), author));
        }
        return out;
    }

    public CfMod mod(long id) throws IOException {
        JsonObject m = Json.obj(get("mods/" + id), "data");
        JsonObject logo = Json.obj(m, "logo");
        return new CfMod(id, Json.str(m, "name"), logo == null ? null : Json.str(logo, "thumbnailUrl"),
                Json.str(Json.obj(m, "links"), "websiteUrl"), Json.num(m, "classId", MODS));
    }

    /** Categorias do CurseForge para um tipo de conteúdo (name = id numérico em texto). */
    public List<ModrinthClient.Category> categories(ContentKind kind) throws IOException {
        List<ModrinthClient.Category> out = new ArrayList<>();
        for (JsonElement el : Json.arr(get("categories?gameId=" + MINECRAFT + "&classId=" + kind.curseforgeClass), "data")) {
            JsonObject c = el.getAsJsonObject();
            if (c.has("isClass") && c.get("isClass").getAsBoolean()) continue;
            String name = Json.str(c, "name");
            if (name != null) out.add(new ModrinthClient.Category(String.valueOf(Json.num(c, "id", 0)), name));
        }
        out.sort((a, b) -> a.label().compareToIgnoreCase(b.label()));
        return out;
    }

    /** Arquivo mais novo do mod para a versão e o loader (prefere "release"). */
    public Optional<CfFile> latest(long modId, String mc, String loader) throws IOException {
        return latest(modId, mc, loader, ContentKind.MOD);
    }

    /** Shaders, texturas, data packs e mapas não têm loader: busca só pela versão do jogo. */
    public Optional<CfFile> latest(long modId, String mc, String loader, ContentKind kind) throws IOException {
        if (kind != ContentKind.MOD) {
            Optional<CfFile> f = latest(modId, mc, 0);
            // Muitos shaders não marcam a versão exata do jogo, e funcionam em várias.
            return f.isPresent() || kind != ContentKind.SHADER ? f : latest(modId, null, 0);
        }
        Optional<CfFile> f = latest(modId, mc, loaderType(loader));
        // Na 1.20.1 muitos mods de NeoForge estão marcados só como Forge.
        if (f.isEmpty() && "neoforge".equalsIgnoreCase(loader) && "1.20.1".equals(mc)) f = latest(modId, mc, 1);
        return f;
    }

    private Optional<CfFile> latest(long modId, String mc, int lt) throws IOException {
        String url = "mods/" + modId + "/files?pageSize=30" + (mc != null ? "&gameVersion=" + enc(mc) : "")
                + (lt > 0 ? "&modLoaderType=" + lt : "");
        JsonObject best = null;
        for (JsonElement el : Json.arr(get(url), "data")) {
            JsonObject f = el.getAsJsonObject();
            if (f.has("isAvailable") && !f.get("isAvailable").getAsBoolean()) continue;
            if (best == null || newer(f, best, true)) best = f;
        }
        return best == null ? Optional.empty() : Optional.of(parse(modId, best));
    }

    /** Release (tipo 1) ganha de beta/alpha; entre iguais, o mais recente. */
    private static boolean newer(JsonObject a, JsonObject b, boolean preferRelease) {
        boolean ra = Json.num(a, "releaseType", 1) == 1;
        boolean rb = Json.num(b, "releaseType", 1) == 1;
        if (preferRelease && ra != rb) return ra;
        String da = Json.str(a, "fileDate");
        String db = Json.str(b, "fileDate");
        return da != null && db != null && da.compareTo(db) > 0;
    }

    private static CfFile parse(long modId, JsonObject f) {
        String sha1 = null;
        JsonArray hashes = Json.arr(f, "hashes");
        if (hashes != null) {
            for (JsonElement h : hashes) {
                if (Json.num(h.getAsJsonObject(), "algo", 0) == 1) sha1 = Json.str(h.getAsJsonObject(), "value");
            }
        }
        List<Long> req = new ArrayList<>();
        JsonArray deps = Json.arr(f, "dependencies");
        if (deps != null) {
            for (JsonElement d : deps) {
                JsonObject o = d.getAsJsonObject();
                if (Json.num(o, "relationType", 0) == 3) req.add(Json.num(o, "modId", 0)); // 3 = obrigatória
            }
        }
        return new CfFile(modId, Json.num(f, "id", 0), Json.str(f, "displayName"), Json.str(f, "fileName"),
                Json.str(f, "downloadUrl"), sha1, Json.num(f, "fileLength", 0), req);
    }

    /** Arquivo principal de um modpack pelo slug do site (curseforge.com/minecraft/modpacks/&lt;slug&gt;): {nome, link}. */
    public String[] modpackDownload(String slug) throws IOException {
        JsonObject r = get("mods/search?gameId=" + MINECRAFT + "&classId=4471&slug="
                + URLEncoder.encode(slug, StandardCharsets.UTF_8));
        JsonArray data = r.getAsJsonArray("data");
        if (data == null || data.isEmpty()) throw new IOException("Modpack não encontrado no CurseForge: " + slug);
        JsonObject mod = data.get(0).getAsJsonObject();
        long id = Json.num(mod, "id", 0), fileId = Json.num(mod, "mainFileId", 0);
        JsonObject f = get("mods/" + id + "/files/" + fileId).getAsJsonObject("data");
        String url = Json.str(f, "downloadUrl");
        if (url == null) {
            throw new IOException("O autor de \"" + Json.str(mod, "name") + "\" só deixa baixar pelo site do CurseForge. "
                    + "Baixe o .zip lá e arraste aqui na aba Modpacks.");
        }
        return new String[]{Json.str(f, "fileName"), url};
    }

    private JsonObject get(String path) throws IOException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(API + path)).timeout(Duration.ofSeconds(30))
                .header("x-api-key", key).header("Accept", "application/json")
                .header("User-Agent", Downloader.USER_AGENT).GET().build();
        try {
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 403 || r.statusCode() == 401) {
                throw new IOException("O CurseForge recusou a chave da API. Confira em config → Integrações.");
            }
            if (r.statusCode() == 404) throw new IOException("Não encontrado no CurseForge.");
            if (r.statusCode() != 200) throw new IOException("CurseForge respondeu " + r.statusCode());
            return Json.parse(r.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrompido", e);
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
