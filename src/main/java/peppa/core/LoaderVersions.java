package peppa.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Versão recomendada de cada loader para uma versão do Minecraft. */
public final class LoaderVersions {
    private LoaderVersions() {}

    public static String recommended(Downloader d, String loader, String mc) throws IOException {
        return switch (loader.toLowerCase()) {
            case "forge" -> forge(d, mc);
            case "neoforge" -> neoforge(d, mc);
            case "fabric" -> metaFirst(d, "https://meta.fabricmc.net/v2/versions/loader/" + mc);
            case "quilt" -> metaFirst(d, "https://meta.quiltmc.org/v3/versions/loader/" + mc);
            default -> null;
        };
    }

    private static String forge(Downloader d, String mc) throws IOException {
        JsonObject promos = Json.obj(Json.parse(d.fetchString(
                "https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")), "promos");
        String v = Json.str(promos, mc + "-recommended");
        if (v == null) v = Json.str(promos, mc + "-latest");
        if (v == null) throw new IOException("Forge não tem versão para o Minecraft " + mc);
        return v;
    }

    private static String neoforge(Downloader d, String mc) throws IOException {
        boolean legacy = "1.20.1".equals(mc);
        String xml = d.fetchString(legacy
                ? "https://maven.neoforged.net/releases/net/neoforged/forge/maven-metadata.xml"
                : "https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml");
        // 1.21.1 -> "21.1." ; 1.21 -> "21.0."
        String prefix;
        if (legacy) {
            prefix = "1.20.1-";
        } else if (!mc.startsWith("1.")) {
            prefix = mc + ".";
        } else {
            String[] p = mc.split("\\.");
            prefix = p[1] + "." + (p.length > 2 ? p[2] : "0") + ".";
        }
        List<String> all = new ArrayList<>();
        Matcher m = Pattern.compile("<version>([^<]+)</version>").matcher(xml);
        while (m.find()) if (m.group(1).startsWith(prefix)) all.add(m.group(1));
        if (all.isEmpty()) throw new IOException("NeoForge não tem versão para o Minecraft " + mc);
        String pick = all.get(all.size() - 1);
        for (int i = all.size() - 1; i >= 0; i--) {
            if (!all.get(i).contains("beta")) {
                pick = all.get(i);
                break;
            }
        }
        return legacy ? pick.substring(prefix.length()) : pick;
    }

    private static String metaFirst(Downloader d, String url) throws IOException {
        String first = null;
        for (JsonElement el : JsonParser.parseString(d.fetchString(url)).getAsJsonArray()) {
            JsonObject loader = Json.obj(el.getAsJsonObject(), "loader");
            if (first == null) first = Json.str(loader, "version");
            // Fabric marca as versões estáveis; Quilt não tem o campo e vale a primeira.
            if (!loader.has("stable") || loader.get("stable").getAsBoolean()) return Json.str(loader, "version");
        }
        if (first != null) return first;
        throw new IOException("Sem versão do loader em " + url);
    }
}
