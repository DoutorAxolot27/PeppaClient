package peppa.core;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/** OptiFine com um .jar falso que tem a mesma estrutura do verdadeiro (o site não deixa baixar automático). */
class OptiFineTest {

    private static Path fakeJar(Path file, Map<String, String> entries) throws Exception {
        Files.createDirectories(file.getParent());
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(file))) {
            for (var e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes());
                z.closeEntry();
            }
        }
        return file;
    }

    @Test
    void readsVersionFromNameOrChangelog(@TempDir Path tmp) throws Exception {
        Path a = fakeJar(tmp.resolve("OptiFine_1.8.9_HD_U_M5.jar"), Map.of("optifine/OptiFineTweaker.class", "x"));
        OptiFine.Jar j = OptiFine.inspect(a);
        assertEquals("1.8.9", j.mc());
        assertEquals("HD_U_M5", j.edition());
        assertEquals("1.8.9-OptiFine_HD_U_M5", j.versionId());

        Path b = fakeJar(tmp.resolve("baixado (1).jar"),
                Map.of("optifine/OptiFineTweaker.class", "x", "changelog.txt", "OptiFine 1.20.1_HD_U_I6\n\nChangelog"));
        assertEquals("1.20.1", OptiFine.inspect(b).mc());

        Path notOf = fakeJar(tmp.resolve("OptiFine_1.8.9_HD_U_M5_falso.jar"), Map.of("a.txt", "x"));
        assertThrows(java.io.IOException.class, () -> OptiFine.inspect(notOf));
    }

    @Test
    void oldVersionUsesMojangLaunchWrapper(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        JsonObject vanilla = new JsonObject();
        vanilla.addProperty("id", "1.8.9");
        vanilla.addProperty("minecraftArguments", "--username ${auth_player_name}");
        Json.write(dirs.versionJson("1.8.9"), vanilla);
        Path jar = fakeJar(tmp.resolve("dl/OptiFine_1.8.9_HD_U_M5.jar"), Map.of("optifine/OptiFineTweaker.class", "x"));
        OptiFine.Jar j = OptiFine.importJar(dirs, jar);
        assertEquals(j, OptiFine.find(dirs, "1.8.9").orElseThrow());

        String id = OptiFine.installVanilla(dirs, j, tmp.resolve("1.8.9.jar"), Path.of("java"), Progress.CONSOLE);
        JsonObject v = Json.read(dirs.versionJson(id));
        assertEquals("1.8.9", Json.str(v, "inheritsFrom"));
        assertEquals("net.minecraft.launchwrapper.Launch", Json.str(v, "mainClass"));
        assertTrue(Json.str(v, "minecraftArguments").endsWith("--tweakClass optifine.OptiFineTweaker"));
        assertTrue(v.toString().contains("net.minecraft:launchwrapper:1.12"));
        // sem Patcher dentro: o próprio jar vira a biblioteca
        assertTrue(Files.exists(dirs.libraries().resolve("optifine/OptiFine/1.8.9_HD_U_M5/OptiFine-1.8.9_HD_U_M5.jar")));
        // a junção com a vanilla fica certa
        JsonObject merged = VersionResolver.merge(vanilla, v);
        assertEquals("net.minecraft.launchwrapper.Launch", Json.str(merged, "mainClass"));
    }

    @Test
    void newVersionUsesOptiFineLaunchWrapper(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        JsonObject vanilla = new JsonObject();
        vanilla.addProperty("id", "1.20.1");
        Json.write(dirs.versionJson("1.20.1"), vanilla);
        Path jar = fakeJar(tmp.resolve("OptiFine_1.20.1_HD_U_I6.jar"), Map.of(
                "optifine/OptiFineTweaker.class", "x", "launchwrapper-of.txt", "2.3\n", "launchwrapper-of-2.3.jar", "lw"));
        OptiFine.Jar j = OptiFine.importJar(dirs, jar);
        String id = OptiFine.installVanilla(dirs, j, tmp.resolve("1.20.1.jar"), Path.of("java"), Progress.CONSOLE);
        JsonObject v = Json.read(dirs.versionJson(id));
        assertEquals("[\"--tweakClass\",\"optifine.OptiFineTweaker\"]", Json.obj(v, "arguments").get("game").toString());
        assertTrue(Files.exists(dirs.libraries().resolve("optifine/launchwrapper-of/2.3/launchwrapper-of-2.3.jar")));
        assertTrue(v.toString().contains("optifine:launchwrapper-of:2.3"));
        // bibliotecas locais não têm URL: o launcher não tenta baixar
        for (Libraries.Lib l : Libraries.resolve(v, dirs)) assertTrue(l.generated(), l.name());
    }

    @Test
    void supportsVanillaAndOldForgeOnly() {
        Profile v = new Profile();
        v.mcVersion = "1.21.1";
        assertTrue(OptiFine.supports(v));
        assertTrue(OptiFine.supports(Profile.forge("a", "a", "1.8.9", "11.15.1.2318", 2048, "peppa")));
        assertTrue(OptiFine.supports(Profile.forge("b", "b", "1.12.2", "14.23.5.2860", 2048, "peppa")));
        assertFalse(OptiFine.supports(Profile.forge("c", "c", "1.20.1", "47.2.0", 2048, "peppa")));
        Profile pack = new Profile();
        pack.mcVersion = "1.20.1";
        pack.source = "modrinth";
        assertFalse(OptiFine.supports(pack));
    }

    @Test
    void forgeProfileGetsOptiFineAsMod(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        OptiFine.importJar(dirs, fakeJar(tmp.resolve("OptiFine_1.8.9_HD_U_M5.jar"), Map.of("optifine/OptiFineTweaker.class", "x")));
        Profile p = Profile.forge("pvp", "PvP", "1.8.9", "11.15.1.2318", 2048, "peppa");
        Path game = tmp.resolve("game");
        p.optifine = true;
        OptiFine.syncForgeMod(p, game, dirs, "1.8.9");
        assertTrue(Files.exists(game.resolve("mods").resolve(OptiFine.MOD_FILE)));
        p.optifine = false;
        OptiFine.syncForgeMod(p, game, dirs, "1.8.9");
        assertFalse(Files.exists(game.resolve("mods").resolve(OptiFine.MOD_FILE)));
        p.optifine = true;
        assertThrows(OptiFine.MissingException.class, () -> OptiFine.syncForgeMod(p, game, dirs, "1.12.2"));
    }

    @Test
    void findsTheRightLinkOnTheSite() {
        String html = "<a href=\"http://optifine.net/adloadx?f=OptiFine_1.21.11_HD_U_J9.jar\">"
                + "<a href=\"http://optifine.net/adloadx?f=OptiFine_1.21.1_HD_U_J1.jar\">"
                + "<a href=\"http://optifine.net/adloadx?f=OptiFine_1.21.1_HD_U_I9.jar\">"
                + "<a href=\"http://optifine.net/adloadx?f=preview_OptiFine_1.8.9_HD_U_M6_pre1.jar\">"
                + "<a href=\"http://optifine.net/adloadx?f=OptiFine_1.8.9_HD_U_M5.jar\">";
        assertEquals("https://optifine.net/adloadx?f=OptiFine_1.21.1_HD_U_J1.jar", OptiFine.findFileLink(html, "1.21.1"));
        assertEquals("https://optifine.net/adloadx?f=OptiFine_1.8.9_HD_U_M5.jar", OptiFine.findFileLink(html, "1.8.9"));
        assertNull(OptiFine.findFileLink(html, "1.14.4"));
        assertEquals("https://optifine.net/adloadx?f=OptiFine_1.8.0_HD_U_I3.jar",
                OptiFine.findFileLink("adloadx?f=preview_OptiFine_1.8_HD_U_X1.jar adloadx?f=OptiFine_1.8.9_HD_U_M5.jar adloadx?f=OptiFine_1.8.0_HD_U_I3.jar", "1.8"));
        assertEquals("https://optifine.net/downloadx?f=OptiFine_1.8.9_HD_U_M5.jar&x=2158f6",
                OptiFine.findDirectLink("<a href='downloadx?f=OptiFine_1.8.9_HD_U_M5.jar&x=2158f6' onclick='onDownload()'>"));
        assertNull(OptiFine.findDirectLink("<html>manutenção</html>"));
    }

    @Test
    void noticesTheDownloadInTheFolder(@TempDir Path tmp) throws Exception {
        Path dl = tmp.resolve("Downloads");
        Files.createDirectories(dl);
        assertTrue(OptiFine.findDownloaded(dl, "1.8.9").isEmpty());
        // ainda baixando (o Chrome usa .crdownload): não pega
        Path f = fakeJar(dl.resolve("OptiFine_1.8.9_HD_U_M5.jar"), Map.of("optifine/OptiFineTweaker.class", "x"));
        Files.writeString(dl.resolve("OptiFine_1.8.9_HD_U_M5.jar.crdownload"), "");
        assertTrue(OptiFine.findDownloaded(dl, "1.8.9").isEmpty());
        Files.delete(dl.resolve("OptiFine_1.8.9_HD_U_M5.jar.crdownload"));
        assertEquals(f, OptiFine.findDownloaded(dl, "1.8.9").orElseThrow());
        // outra versão não serve
        assertTrue(OptiFine.findDownloaded(dl, "1.8").isEmpty());
    }
}
