package peppa.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

class I18nTest {

    @AfterEach
    void back() {
        I18n.set("pt-BR");
    }

    private static Properties load(String file) throws Exception {
        Properties p = new Properties();
        try (InputStream in = I18n.class.getResourceAsStream("/peppa/i18n/" + file)) {
            assertNotNull(in, "arquivo de idioma ausente: " + file);
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    @Test
    void everyLanguageHasEveryKey() throws Exception {
        Set<String> base = new TreeSet<>(load("messages.properties").stringPropertyNames());
        for (String suffix : new String[]{"en", "es", "ru", "ja", "zh"}) {
            Set<String> other = new TreeSet<>(load("messages_" + suffix + ".properties").stringPropertyNames());
            Set<String> missing = new TreeSet<>(base);
            missing.removeAll(other);
            Set<String> extra = new TreeSet<>(other);
            extra.removeAll(base);
            assertTrue(missing.isEmpty(), suffix + " sem: " + missing);
            assertTrue(extra.isEmpty(), suffix + " sobrando: " + extra);
        }
    }

    @Test
    void switchesLanguageAndFormats() {
        I18n.set("en");
        assertEquals("PLAY", I18n.t("home.play"));
        assertEquals("Game running on Java 17", I18n.t("play.opened", "17"));
        I18n.set("ja");
        assertEquals("プレイ", I18n.t("home.play"));
        I18n.set("zh");
        assertEquals("开始游戏", I18n.t("home.play"));
        I18n.set("ru");
        assertEquals("ИГРАТЬ", I18n.t("home.play"));
        I18n.set("pt-BR");
        assertEquals("JOGAR", I18n.t("home.play"));
        assertEquals("Remover \"Peppa\" do launcher?", I18n.t("account.remove.text", "Peppa"));
        assertEquals("chave.inexistente", I18n.t("chave.inexistente"));
    }

    @Test
    void apostrophesSurviveFormatting() {
        I18n.set("en");
        assertEquals("Steve's skin", I18n.t("skins.skinOf", "Steve"));
    }
}
