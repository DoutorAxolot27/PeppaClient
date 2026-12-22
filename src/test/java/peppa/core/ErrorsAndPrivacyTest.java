package peppa.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.ConnectException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ErrorsAndPrivacyTest {

    @Test
    void knownErrorsBecomeInstructions() {
        assertEquals(I18n.t("err.offline"), Friendly.text(new IOException("x", new ConnectException())));
        assertEquals(I18n.t("err.notFound"), Friendly.text(new Downloader.HttpStatusException(404, "https://x/y")));
        assertEquals(I18n.t("err.server"), Friendly.text(new IOException("Modrinth respondeu 503")));
        assertEquals(I18n.t("err.denied"), Friendly.text(new AccessDeniedException("C:\\x")));
        assertEquals(I18n.t("err.diskFull"), Friendly.text(new FileSystemException("a", null, "There is not enough space on the disk")));
        assertEquals(I18n.t("err.diskFull"), Friendly.text(new IOException("Espaço insuficiente no disco")));
        assertEquals(I18n.t("err.unexpected"), Friendly.text(new NullPointerException("Cannot invoke \"x\"")));
        assertEquals(I18n.t("err.unexpected"), Friendly.text(new IOException((String) null)));
        assertEquals("Esta conta não tem o Minecraft.", Friendly.text(new IOException("Esta conta não tem o Minecraft.",
                new Downloader.HttpStatusException(404, "https://x"))), "a mensagem específica vence o 404");
        assertEquals(I18n.t("err.offline"), Friendly.text(new IOException("Instalador não encontrado", new ConnectException())));
        assertEquals("Login cancelado", Friendly.text(new IOException("Login cancelado")), "mensagem nossa passa");
    }

    @Test
    void crashReasonPicksTheSpecificCause() {
        CrashReason c = new CrashReason();
        c.accept("[CHAT] java.lang.OutOfMemoryError kkk");
        assertEquals(I18n.t("crash.generic", "1"), c.text(1), "chat não conta");
        c.accept("Mod resolution failed");
        assertEquals(I18n.t("crash.mods"), c.text(1));
        c.accept("Exception in thread \"main\" java.lang.OutOfMemoryError: Java heap space");
        assertEquals(I18n.t("crash.memory"), c.text(1));
    }

    @Test
    void cleanRemovesPersonalData() {
        assertEquals("(Session ID is token:********)",
                Privacy.clean("(Session ID is token:eyJhbGciOiJ.abc.def:0123456789abcdef)"));
        assertEquals("de <e-mail> ok", Privacy.clean("de alguem@exemplo.com ok"));
        assertEquals("java.base@17.0.13/java.lang", Privacy.clean("java.base@17.0.13/java.lang"));
        String home = System.getProperty("user.home");
        assertFalse(Privacy.clean("Pasta: " + Path.of(home, "jogos", "a.jar")).contains(home));
        assertFalse(Privacy.clean("file:/" + home.replace('\\', '/') + "/a.jar").contains(home.replace('\\', '/')));
        assertTrue(Privacy.clean(home + "belo").contains(home), "outra pasta com o mesmo começo não muda");
        assertEquals("a***@exemplo.com", Privacy.maskEmail("alguem@exemplo.com"));
    }

    @Test
    void loginsAreNotPlainInTheFile(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        Config c = Config.load(dirs);
        Account a = Account.offline("Peppa");
        a.type = "msa";
        a.refreshToken = "SEGREDO-REFRESH";
        a.accessToken = "SEGREDO-ACCESS";
        c.accounts.add(a);
        c.save(dirs);
        String raw = Files.readString(dirs.config());
        if (OS.KIND == OS.Kind.WINDOWS) assertFalse(raw.contains("SEGREDO"), raw);
        Account back = Config.load(dirs).accounts.get(0);
        assertEquals("SEGREDO-REFRESH", back.refreshToken);
        assertEquals("SEGREDO-ACCESS", back.accessToken);
    }

    @Test
    void oldPlainConfigStillLoadsAndOldFilesAreCleaned(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        String old = "{\"accounts\":[{\"username\":\"Peppa\",\"uuid\":\"1-2\",\"type\":\"msa\",\"refreshToken\":\"SEGREDO\"}],\"campoNovo\":7}";
        Files.createDirectories(tmp.resolve("backups"));
        Files.createDirectories(dirs.logs());
        Files.writeString(dirs.config(), old);
        Path bk = Files.writeString(tmp.resolve("backups/config-20260101-000000.json"), old);
        Path log = Files.writeString(dirs.logs().resolve("launch-x.log"), "a\r\n(Session ID is token:abcdef123:99)\r\nb");
        assertEquals("SEGREDO", Config.load(dirs).accounts.get(0).refreshToken);
        Privacy.scrubOldFiles(dirs);
        if (OS.KIND == OS.Kind.WINDOWS) assertFalse(Files.readString(bk).contains("SEGREDO"));
        assertTrue(Files.readString(bk).contains("campoNovo"), "não perde nada da cópia");
        assertEquals("a\r\n(Session ID is token:********)\r\nb", Files.readString(log));
        assertEquals(0, Privacy.scrubOldFiles(dirs), "segunda vez não tem o que mudar");
    }

    @Test
    void damagedConfigGoesBackToTheLastGoodCopy(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        Files.createDirectories(tmp.resolve("backups"));
        Files.writeString(tmp.resolve("backups/config-20260101-000000.json"), "{\"language\":\"en\"}");
        Files.writeString(tmp.resolve("backups/config-20260102-000000.json"), "{\"langu");
        for (String bad : new String[]{"{\"accounts\":[{\"user", ""}) {
            Files.writeString(dirs.config(), bad);
            Config c = Config.load(dirs);
            assertTrue(c.recovered);
            assertEquals("en", c.language);
        }
        assertFalse(Config.load(dirs).recovered, "já ficou bom");
        I18n.set("pt-BR");
    }
}
