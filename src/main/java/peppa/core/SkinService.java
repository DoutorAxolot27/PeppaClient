package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;

/**
 * Skins: a personalizada (escolhida no launcher) ou a do jogador com esse nome,
 * buscada nas APIs públicas da Mojang e guardada em cache por um dia.
 */
public final class SkinService {
    private static final long CACHE_MS = 24L * 60 * 60 * 1000;

    private final Path dir;
    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build();

    public SkinService(Dirs dirs) {
        this.dir = dirs.root.resolve("skins");
    }

    /** Skin a mostrar para a conta, ou null se não houver (o launcher desenha a skin padrão dele). */
    public Path skinFor(Account a) {
        if (a == null) return null;
        if (a.skinPath != null && Files.isRegularFile(Path.of(a.skinPath))) return Path.of(a.skinPath);
        return byName(a.username);
    }

    /** Guarda uma cópia da skin escolhida, para não depender do arquivo original. */
    public Path saveCustom(Account a, Path png) throws IOException {
        Files.createDirectories(dir);
        Path target = dir.resolve("custom-" + a.uuid + ".png");
        Files.copy(png, target, StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    /** Guarda uma cópia da skin no guarda-roupa e devolve o item (ainda não salvo no config). */
    public Config.WardrobeItem addToWardrobe(Path png, String name) throws IOException {
        Path dirW = dir.resolve("wardrobe");
        Files.createDirectories(dirW);
        Config.WardrobeItem it = new Config.WardrobeItem();
        it.id = java.util.UUID.randomUUID().toString().substring(0, 8);
        it.name = name == null || name.isBlank() ? "Skin " + it.id : name.trim();
        Path target = dirW.resolve(it.id + ".png");
        Files.copy(png, target, StandardCopyOption.REPLACE_EXISTING);
        it.file = target.toString();
        it.addedAt = System.currentTimeMillis();
        return it;
    }

    public void deleteFromWardrobe(Config.WardrobeItem it) throws IOException {
        if (it.file != null && Path.of(it.file).startsWith(dir.resolve("wardrobe"))) Files.deleteIfExists(Path.of(it.file));
    }

    public Path byName(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_]{1,16}")) return null;
        Path cached = dir.resolve("cache").resolve(name.toLowerCase(Locale.ROOT) + ".png");
        Path missing = dir.resolve("cache").resolve(name.toLowerCase(Locale.ROOT) + ".none");
        try {
            if (fresh(cached)) return cached;
            if (fresh(missing)) return null;
            Files.createDirectories(cached.getParent());
            HttpResponse<String> prof = get("https://api.mojang.com/users/profiles/minecraft/" + name);
            if (prof.statusCode() == 404 || prof.statusCode() == 204 || prof.body().isBlank()) {
                Files.writeString(missing, "");
                return null;
            }
            if (prof.statusCode() != 200) return Files.exists(cached) ? cached : null;
            String id = Json.str(Json.parse(prof.body()), "id");
            HttpResponse<String> sess = get("https://sessionserver.mojang.com/session/minecraft/profile/" + id);
            if (sess.statusCode() != 200) return Files.exists(cached) ? cached : null;
            String url = textureUrl(Json.parse(sess.body()));
            if (url == null) {
                Files.writeString(missing, "");
                return null;
            }
            HttpResponse<byte[]> png = http.send(HttpRequest.newBuilder(URI.create(url.replace("http://", "https://")))
                    .timeout(Duration.ofSeconds(20)).header("User-Agent", Downloader.USER_AGENT).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (png.statusCode() != 200) return Files.exists(cached) ? cached : null;
            Path tmp = cached.resolveSibling(cached.getFileName() + ".tmp");
            Files.write(tmp, png.body());
            Files.move(tmp, cached, StandardCopyOption.REPLACE_EXISTING);
            return cached;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            return Files.exists(cached) ? cached : null;
        }
    }

    private static String textureUrl(JsonObject profile) {
        JsonArray props = Json.arr(profile, "properties");
        if (props == null) return null;
        for (JsonElement el : props) {
            JsonObject p = el.getAsJsonObject();
            if (!"textures".equals(Json.str(p, "name"))) continue;
            String decoded = new String(Base64.getDecoder().decode(Json.str(p, "value")), StandardCharsets.UTF_8);
            JsonObject skin = Json.obj(Json.obj(Json.parse(decoded), "textures"), "SKIN");
            return skin == null ? null : Json.str(skin, "url");
        }
        return null;
    }

    private HttpResponse<String> get(String url) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("User-Agent", Downloader.USER_AGENT).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static boolean fresh(Path p) {
        try {
            return Files.exists(p) && System.currentTimeMillis() - Files.getLastModifiedTime(p).toMillis() < CACHE_MS;
        } catch (IOException e) {
            return false;
        }
    }
}
