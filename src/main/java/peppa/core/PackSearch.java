package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Busca de modpacks nos sites, com os filtros que cada um aceita. Uma instância por janela (guarda as respostas). */
public final class PackSearch {
    public static final int PAGE = 30;
    public static final List<String> LOADERS = List.of("forge", "neoforge", "fabric", "quilt");

    /** Um modpack encontrado; link serve para {@link ModpackImporter#importOnline}. downloads &lt; 0 = o site não diz. */
    public record Found(String name, String description, String iconUrl, String link, String author, long downloads,
                        String mc, List<String> loaders) {
        public Found {
            description = description == null ? "" : description.replaceAll("<[^>]+>|\\s+", " ").trim();
        }
    }

    /** Campos vazios ou null = sem esse filtro. offset: quantos itens já apareceram. */
    public record Query(String text, String mc, String loader, String category, String sort, int offset) {}

    public record Page(List<Found> items, int nextOffset, boolean more) {}

    private final ModpackImporter.Source source;
    private final String curseforgeKey;
    private JsonArray atlPacks;
    private final Map<String, JsonObject> technicInfo = new ConcurrentHashMap<>();

    public PackSearch(ModpackImporter.Source source, String curseforgeKey) {
        this.source = source;
        this.curseforgeKey = curseforgeKey;
    }

    /** Só Modrinth e CurseForge dizem o loader e a categoria de cada modpack. */
    public boolean hasLoaderAndCategory() {
        return source == ModpackImporter.Source.MODRINTH || source == ModpackImporter.Source.CURSEFORGE;
    }

    public List<String> sorts() {
        return switch (source) {
            case TECHNIC -> List.of("popular", "downloads", "name");
            case ATLAUNCHER -> List.of("popular", "name");
            default -> List.of("popular", "downloads", "newest", "updated");
        };
    }

    public List<ModrinthClient.Category> categories() throws IOException {
        return switch (source) {
            case MODRINTH -> new ModrinthClient().categories("modpack");
            case CURSEFORGE -> new CurseForgeClient(curseforgeKey).categories(CurseForgeClient.MODPACKS);
            default -> List.of();
        };
    }

    public Page search(Query q) throws IOException {
        return switch (source) {
            case MODRINTH -> modrinth(q);
            case CURSEFORGE -> new CurseForgeClient(curseforgeKey).searchPacks(q);
            case TECHNIC -> technic(q);
            case ATLAUNCHER -> atlauncher(q);
            default -> new Page(List.of(), 0, false);
        };
    }

    static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private Page modrinth(Query q) throws IOException {
        JsonArray facets = new JsonArray();
        facet(facets, "project_type:modpack");
        if (!blank(q.mc())) facet(facets, "versions:" + q.mc());
        if (!blank(q.loader())) facet(facets, "categories:" + q.loader());
        if (!blank(q.category())) facet(facets, "categories:" + q.category());
        String text = blank(q.text()) ? "" : q.text().trim();
        String index = !"popular".equals(q.sort()) && q.sort() != null ? q.sort() : text.isEmpty() ? "downloads" : "relevance";
        JsonObject r = ModpackImporter.getJson("https://api.modrinth.com/v2/search?limit=" + PAGE + "&offset=" + q.offset()
                + "&index=" + index + "&facets=" + enc(facets.toString()) + "&query=" + enc(text));
        List<Found> out = new ArrayList<>();
        for (JsonElement el : Json.arr(r, "hits")) {
            JsonObject o = el.getAsJsonObject();
            Set<String> tags = strings(Json.arr(o, "categories"));
            out.add(new Found(Json.str(o, "title"), Json.str(o, "description"), Json.str(o, "icon_url"),
                    "https://modrinth.com/modpack/" + Json.str(o, "slug"), Json.str(o, "author"), Json.num(o, "downloads", 0),
                    newest(strings(Json.arr(o, "versions")), q.mc()), LOADERS.stream().filter(tags::contains).toList()));
        }
        int next = q.offset() + out.size();
        return new Page(out, next, next < Json.num(r, "total_hits", 0));
    }

    private static void facet(JsonArray facets, String value) {
        JsonArray one = new JsonArray();
        one.add(value);
        facets.add(one);
    }

    private static Set<String> strings(JsonArray a) {
        Set<String> out = new LinkedHashSet<>();
        if (a != null) for (JsonElement e : a) out.add(e.getAsString());
        return out;
    }

    /** A versão do filtro, se houver; senão a mais nova da lista. */
    static String newest(Set<String> versions, String wanted) {
        if (!blank(wanted)) return wanted;
        return versions.stream().filter(v -> v.matches("\\d+(\\.\\d+)+")).max(OptiFine::compareVersions).orElse(null);
    }

    /** O Technic devolve só nome e ícone; versão, autor e instalações vêm da página de cada pack. */
    private Page technic(Query q) throws IOException {
        String base = "https://api.technicpack.net/";
        JsonArray packs = Json.arr(ModpackImporter.getJson(base + (blank(q.text()) ? "trending?" : "search?q=" + enc(q.text().trim()) + "&")
                + "build=999"), "modpacks");
        if (packs == null) return new Page(List.of(), 0, false);
        List<Callable<Found>> jobs = new ArrayList<>();
        for (JsonElement el : packs) {
            JsonObject o = el.getAsJsonObject();
            String slug = Json.str(o, "slug");
            jobs.add(() -> {
                JsonObject d = technicInfo.get(slug);
                if (d == null) {
                    try {
                        d = ModpackImporter.getJson(base + "modpack/" + slug + "?build=999");
                        technicInfo.put(slug, d);
                    } catch (IOException | RuntimeException e) {
                        d = new JsonObject(); // sem os detalhes o pack ainda aparece
                    }
                }
                return new Found(Json.str(o, "name"), Json.str(d, "description"), Json.str(o, "iconUrl"), Json.str(o, "url"),
                        Json.str(d, "user"), Json.num(d, "installs", -1), Json.str(d, "minecraft"), List.of());
            });
        }
        List<Found> out = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            for (var f : pool.invokeAll(jobs)) out.add(f.get());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrompido", e);
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IOException(e.getCause());
        } finally {
            pool.shutdownNow();
        }
        return local(out, q);
    }

    private Page atlauncher(Query q) throws IOException {
        if (atlPacks == null) {
            atlPacks = JsonParser.parseString(ModpackImporter.getText(ModpackImporter.ATL_CDN + "launcher/json/packsnew.json")).getAsJsonArray();
        }
        List<JsonObject> packs = new ArrayList<>();
        String text = blank(q.text()) ? "" : q.text().trim().toLowerCase(Locale.ROOT);
        for (JsonElement el : atlPacks) {
            JsonObject o = el.getAsJsonObject();
            JsonArray versions = Json.arr(o, "versions");
            if (!"public".equals(Json.str(o, "type")) || versions == null || versions.isEmpty()) continue;
            if (Json.str(o, "name").toLowerCase(Locale.ROOT).contains(text)) packs.add(o);
        }
        packs.sort(Comparator.comparingLong(o -> Json.num(o, "position", 9999)));
        List<Found> out = new ArrayList<>();
        for (JsonObject o : packs) {
            String safe = ModpackImporter.atlSafeName(Json.str(o, "name"));
            // a importação usa a primeira versão da lista: o filtro olha a mesma
            String mc = Json.str(Json.arr(o, "versions").get(0).getAsJsonObject(), "minecraft");
            out.add(new Found(Json.str(o, "name"), Json.str(o, "description"),
                    ModpackImporter.ATL_CDN + "launcher/images/" + safe.toLowerCase(Locale.ROOT) + ".png",
                    "https://atlauncher.com/pack/" + safe, null, -1, mc, List.of()));
        }
        return local(out, q);
    }

    /** Versão e ordem para os sites que não filtram do lado deles. */
    static Page local(List<Found> all, Query q) {
        List<Found> out = new ArrayList<>(all);
        if (!blank(q.mc())) out.removeIf(f -> !q.mc().equals(f.mc()));
        if ("name".equals(q.sort())) out.sort(Comparator.comparing(Found::name, String.CASE_INSENSITIVE_ORDER));
        if ("downloads".equals(q.sort())) out.sort(Comparator.comparingLong(Found::downloads).reversed());
        return new Page(out, out.size(), false);
    }
}
