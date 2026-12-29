package peppa.core;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class UpdaterTest {
    private static final String SHA = "ab".repeat(32);

    private static Updater.Setup from(String name, String url, String digest) {
        return NewsClient.setup(JsonParser.parseString("{\"assets\":[{\"name\":\"" + name + "\",\"size\":10,"
                + "\"browser_download_url\":\"" + url + "\",\"digest\":" + digest + "}]}").getAsJsonObject());
    }

    @Test
    void onlyTheOfficialVerifiableSetupIsUsed() {
        String name = "PeppaClient_0.3.21_x64-setup.exe";
        String url = Updater.DOWNLOADS + "v0.3.21/" + name;
        String digest = "\"sha256:" + SHA + "\"";
        assertEquals(SHA, from(name, url, digest).sha256());
        assertNull(from("PeppaClient-0.3.21-windows.zip", url, digest));
        assertNull(from("..\\\\PeppaClient_0.3.21_x64-setup.exe", url, digest));
        assertNull(from(name, "https://example.com/" + name, digest));
        assertNull(from(name, url, "null"));
    }

    @Test
    void installDirNeedsTheUninstaller(@TempDir Path dir) throws Exception {
        String exe = dir.resolve("PeppaClient.exe").toString();
        assertNull(Updater.installDir(null));
        assertNull(Updater.installDir(exe)); // .zip
        Files.createFile(dir.resolve("unins000.exe"));
        assertEquals(dir.toAbsolutePath(), Updater.installDir(exe));
    }

    @Test
    void tamperedSetupIsDeletedAndRefused(@TempDir Path dir) throws Exception {
        Path f = Files.writeString(dir.resolve("setup.exe"), "certo");
        Updater.Setup s = new Updater.Setup("setup.exe", "", 5, Updater.sha256(f));
        Updater.verify(f, s);
        assertTrue(Files.exists(f));
        Files.writeString(f, "mexid"); // mesmo tamanho, conteúdo diferente
        assertThrows(java.io.IOException.class, () -> Updater.verify(f, s));
        assertFalse(Files.exists(f));
    }

    @Test
    void homeIsPassedOnlyWhenCustom() {
        Path setup = Path.of("s.exe"), app = Path.of("a b");
        assertTrue(Updater.command(setup, app, null).contains("/DIR=a b"));
        assertTrue(Updater.command(setup, app, null).stream().noneMatch(s -> s.startsWith("/PEPPAHOME")));
        assertTrue(Updater.command(setup, app, Path.of("casa")).contains("/PEPPAHOME=casa"));
    }
}
