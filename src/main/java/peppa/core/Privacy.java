package peppa.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Tira dos logs e da tela o que identifica a pessoa: sessão do jogo, e-mail e o nome de usuário do Windows. */
public final class Privacy {
    private static final Pattern SESSION = Pattern.compile("token:[^\\s)*]+");
    private static final Pattern JWT = Pattern.compile("eyJ[\\w-]{8,}\\.[\\w-]+\\.[\\w-]*");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)*\\.[A-Za-z]{2,}");
    private static final Set<String> SECRET_FIELDS = Set.of("refreshToken", "accessToken", "curseforgeApiKey");
    private static final List<Map.Entry<Pattern, String>> FOLDERS = folders();

    private Privacy() {}

    /** Seguro para mandar para outra pessoa. É chamado em cada linha do jogo: só roda o regex se fizer sentido. */
    public static String clean(String s) {
        if (s == null || s.isEmpty()) return s;
        if (s.contains("token:")) s = SESSION.matcher(s).replaceAll("token:********");
        if (s.contains("eyJ")) s = JWT.matcher(s).replaceAll("********");
        if (s.indexOf('@') >= 0) s = EMAIL.matcher(s).replaceAll("<e-mail>");
        if (s.indexOf('\\') >= 0 || s.indexOf('/') >= 0) {
            for (var f : FOLDERS) s = f.getKey().matcher(s).replaceAll(Matcher.quoteReplacement(f.getValue()));
        }
        return s;
    }

    /** Caminho para mostrar na tela: %APPDATA%\.peppaclient em vez de C:\Users\nome\... (funciona colado no Explorer). */
    public static String path(Path p) {
        return p == null ? "" : clean(p.toString());
    }

    /** "maria@gmail.com" vira "m***@gmail.com". */
    public static String maskEmail(String email) {
        int at = email == null ? -1 : email.indexOf('@');
        return at < 1 ? "" : email.charAt(0) + "***" + email.substring(at);
    }

    private static List<Map.Entry<Pattern, String>> folders() {
        List<Map.Entry<Pattern, String>> out = new java.util.ArrayList<>();
        if (OS.KIND == OS.Kind.WINDOWS) {
            add(out, System.getenv("APPDATA"), "%APPDATA%");
            add(out, System.getenv("LOCALAPPDATA"), "%LOCALAPPDATA%");
            add(out, System.getProperty("user.home"), "%USERPROFILE%");
        } else {
            add(out, System.getProperty("user.home"), "~");
        }
        return List.copyOf(out);
    }

    private static void add(List<Map.Entry<Pattern, String>> out, String dir, String name) {
        if (dir == null || dir.length() < 4) return;
        StringBuilder rx = new StringBuilder();
        for (String part : dir.split("[\\\\/]+")) {
            if (rx.length() > 0 || dir.startsWith("/")) rx.append("[\\\\/]+");
            if (!part.isEmpty()) rx.append(Pattern.quote(part));
        }
        // sem isto, "C:\Users\ana" também pegaria "C:\Users\anabela"
        out.add(Map.entry(Pattern.compile(rx + "(?![\\w.-])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), name));
    }

    /**
     * Versões até a 0.3.19 gravavam o login em texto puro nas cópias de backups/ e a sessão nos logs.
     * Protege os arquivos que já existem. @return quantos mudaram
     */
    public static int scrubOldFiles(Dirs dirs) {
        int n = 0;
        for (Path f : list(dirs.root.resolve("backups"), ".json")) {
            try {
                JsonObject o = Json.read(f);
                if (protect(o)) {
                    rewrite(f, Json.GSON.toJson(o));
                    n++;
                }
            } catch (IOException | RuntimeException ignored) {
                // cópia danificada ou em uso: fica para a próxima
            }
        }
        for (Path f : list(dirs.logs(), ".log")) {
            try {
                String old = Files.readString(f, StandardCharsets.UTF_8);
                StringBuilder sb = new StringBuilder(old.length());
                for (String line : old.split("(?<=\n)")) sb.append(clean(line));
                if (!old.contentEquals(sb)) {
                    rewrite(f, sb.toString());
                    n++;
                }
            } catch (IOException | RuntimeException ignored) {
                // log em uso por um jogo aberto ou fora do UTF-8
            }
        }
        return n;
    }

    private static boolean protect(JsonElement e) {
        boolean changed = false;
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) changed |= protect(x);
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String k : List.copyOf(o.keySet())) {
                JsonElement v = o.get(k);
                if (SECRET_FIELDS.contains(k) && v.isJsonPrimitive()) {
                    String safe = Secrets.protect(v.getAsString());
                    if (!safe.equals(v.getAsString())) {
                        o.addProperty(k, safe);
                        changed = true;
                    }
                } else {
                    changed |= protect(v);
                }
            }
        }
        return changed;
    }

    /** Troca o conteúdo mantendo a data (os backups são limitados pela data do último). */
    private static void rewrite(Path f, String text) throws IOException {
        FileTime when = Files.getLastModifiedTime(f);
        Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.setLastModifiedTime(f, when);
    }

    private static List<Path> list(Path dir, String ext) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(ext)).toList();
        } catch (IOException e) {
            return List.of();
        }
    }
}
