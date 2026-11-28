package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.regex.Pattern;

/** Avalia as "rules" dos JSONs de versão (sistema, arquitetura, features). */
public final class Rules {
    private Rules() {}

    public static boolean allowed(JsonArray rules) {
        if (rules == null || rules.isEmpty()) return true;
        boolean result = false;
        for (JsonElement el : rules) {
            JsonObject r = el.getAsJsonObject();
            if (matches(r)) result = "allow".equals(Json.str(r, "action"));
        }
        return result;
    }

    private static boolean matches(JsonObject r) {
        JsonObject os = Json.obj(r, "os");
        if (os != null) {
            String name = Json.str(os, "name");
            if (name != null && !name.equals(OS.mojangName())) return false;
            String arch = Json.str(os, "arch");
            if (arch != null) {
                boolean x86 = !OS.is64Bit();
                if ("x86".equals(arch) != x86) return false;
            }
            String version = Json.str(os, "version");
            if (version != null && !Pattern.compile(version).matcher(System.getProperty("os.version", "")).find()) {
                return false;
            }
        }
        // Nenhuma feature (demo, resolução customizada, quick play) está ligada.
        return Json.obj(r, "features") == null;
    }
}
