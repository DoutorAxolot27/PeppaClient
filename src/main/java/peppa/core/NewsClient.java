package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Notícias do Minecraft (feed público do launcher oficial) e novidades do Peppa Client (GitHub Releases). */
public final class NewsClient {
    private static final String MOJANG = "https://launchercontent.mojang.com";

    public record News(String title, String text, String date, String imageUrl, String link, String tag) {}

    public record Release(String tag, String name, String date, String body, String url,
                          Updater.Setup setup) {}

    private final Downloader downloader;

    public NewsClient(Downloader downloader) {
        this.downloader = downloader;
    }

    /** Notícias do Minecraft: Java Edition. */
    public List<News> minecraft(int limit) throws IOException {
        List<News> out = new ArrayList<>();
        JsonArray entries = Json.arr(Json.parse(downloader.fetchString(MOJANG + "/v2/news.json")), "entries");
        if (entries == null) return out;
        for (JsonElement el : entries) {
            JsonObject e = el.getAsJsonObject();
            JsonArray types = Json.arr(e, "newsType");
            if (types != null && !types.toString().contains("Java")) continue;
            JsonObject img = Json.obj(e, "newsPageImage");
            if (img == null) img = Json.obj(e, "playPageImage");
            String url = img == null ? null : Json.str(img, "url");
            if (url != null && url.startsWith("/")) url = MOJANG + url;
            out.add(new News(Json.str(e, "title"), Json.str(e, "text"), Json.str(e, "date"), url,
                    Json.str(e, "readMoreLink"), Json.str(e, "tag")));
            if (out.size() >= limit) break;
        }
        return out;
    }

    /** Versões publicadas do Peppa Client, da mais nova para a mais antiga. */
    public List<Release> releases() throws IOException {
        List<Release> out = new ArrayList<>();
        String text = downloader.fetchString("https://api.github.com/repos/" + AppInfo.REPO + "/releases?per_page=5");
        for (JsonElement el : JsonParser.parseString(text).getAsJsonArray()) {
            JsonObject r = el.getAsJsonObject();
            if (r.has("draft") && r.get("draft").getAsBoolean()) continue;
            if (r.has("prerelease") && r.get("prerelease").getAsBoolean()) continue; // testes não viram aviso de atualização
            String date = Json.str(r, "published_at");
            out.add(new Release(Json.str(r, "tag_name"), Json.str(r, "name"),
                    date == null ? "" : date.substring(0, Math.min(10, date.length())),
                    Json.str(r, "body"), Json.str(r, "html_url"), setup(r)));
        }
        // O GitHub ordena pela data de criação; a mais nova por número vem primeiro.
        out.sort((a, b) -> AppInfo.isNewer(a.tag(), b.tag()) ? -1 : AppInfo.isNewer(b.tag(), a.tag()) ? 1 : 0);
        return out;
    }

    /** O instalador da Release, se tiver um que dê para conferir. */
    static Updater.Setup setup(JsonObject release) {
        JsonArray assets = Json.arr(release, "assets");
        if (assets == null) return null;
        for (JsonElement el : assets) {
            JsonObject a = el.getAsJsonObject();
            String digest = Json.str(a, "digest");
            Updater.Setup s = new Updater.Setup(Json.str(a, "name"), Json.str(a, "browser_download_url"),
                    a.has("size") ? a.get("size").getAsLong() : 0,
                    digest != null && digest.startsWith("sha256:") ? digest.substring(7) : null);
            if (s.trusted()) return s;
        }
        return null;
    }
}
