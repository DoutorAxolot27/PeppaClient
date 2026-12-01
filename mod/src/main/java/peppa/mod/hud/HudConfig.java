package peppa.mod.hud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.Map;

/** Guarda posição e liga/desliga de cada item do HUD em config/peppa-hud.json. */
public final class HudConfig {
    /** x e y são frações da tela (0 a 1), assim o HUD fica no lugar em qualquer resolução. */
    public static final class Entry {
        public boolean enabled = true;
        public float x;
        public float y;

        public Entry() {}

        Entry(boolean enabled, float x, float y) {
            this.enabled = enabled;
            this.x = x;
            this.y = y;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private final File file;
    private Map<String, Entry> entries = new LinkedHashMap<String, Entry>();

    public HudConfig(File file) {
        this.file = file;
        load();
    }

    public Entry get(String id, boolean enabled, float x, float y) {
        Entry e = entries.get(id);
        if (e == null) {
            e = new Entry(enabled, x, y);
            entries.put(id, e);
        }
        return e;
    }

    private void load() {
        if (!file.isFile()) return;
        Reader r = null;
        try {
            r = new InputStreamReader(new java.io.FileInputStream(file), UTF8);
            Map<String, Entry> m = GSON.fromJson(r, new TypeToken<LinkedHashMap<String, Entry>>() {}.getType());
            if (m != null) entries = m;
        } catch (Exception e) {
            System.out.println("[Peppa] não deu para ler " + file + ": " + e);
        } finally {
            close(r);
        }
    }

    public void save() {
        Writer w = null;
        try {
            File parent = file.getParentFile();
            if (parent != null) parent.mkdirs();
            w = new OutputStreamWriter(new java.io.FileOutputStream(file), UTF8);
            GSON.toJson(entries, w);
        } catch (Exception e) {
            System.out.println("[Peppa] não deu para salvar " + file + ": " + e);
        } finally {
            close(w);
        }
    }

    private static void close(java.io.Closeable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (Exception ignored) {
        }
    }
}
