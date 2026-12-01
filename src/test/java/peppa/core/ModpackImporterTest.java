package peppa.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ModpackImporterTest {

    private static Path zip(Path file, Map<String, String> entries) throws IOException {
        try (OutputStream os = Files.newOutputStream(file); ZipOutputStream z = new ZipOutputStream(os)) {
            for (var e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return file;
    }

    @Test
    void modrinthPackCreatesProfileAndCopiesOverrides(@TempDir Path tmp) throws Exception {
        Path pack = zip(tmp.resolve("Meu Pack.mrpack"), Map.of(
                "modrinth.index.json", """
                        {"formatVersion":1,"game":"minecraft","versionId":"1.2.0","name":"Pack Teste",
                         "files":[{"path":"mods/servidor.jar","env":{"client":"unsupported","server":"required"},
                                   "downloads":["https://exemplo.invalid/x.jar"],"hashes":{"sha1":"00"},"fileSize":1}],
                         "dependencies":{"minecraft":"1.20.1","fabric-loader":"0.15.11"}}""",
                "overrides/config/a.toml", "x=1",
                "client-overrides/options.txt", "fov:90"));
        Dirs dirs = new Dirs(tmp.resolve("dados com espaço"));
        Config cfg = Config.load(dirs);
        var r = new ModpackImporter(dirs, new Downloader()).importPack(pack, cfg, null, Progress.CONSOLE);

        assertEquals(ModpackImporter.Source.MODRINTH, r.source());
        Profile p = r.profile();
        assertEquals("Pack Teste", p.name);
        assertEquals("1.20.1", p.mcVersion);
        assertEquals("fabric", p.loader);
        assertEquals("0.15.11", p.loaderVersion);
        assertEquals("george", p.mode);
        assertTrue(Files.exists(p.gameDir(dirs).resolve("config/a.toml")));
        assertTrue(Files.exists(p.gameDir(dirs).resolve("options.txt")));
        assertFalse(Files.exists(p.gameDir(dirs).resolve("mods/servidor.jar")), "arquivo só de servidor não vem");
        assertNotNull(Config.load(dirs).profile(p.id), "perfil salvo no config");
    }

    @Test
    void curseforgeWithoutKeyListsManualDownloads(@TempDir Path tmp) throws Exception {
        Path pack = zip(tmp.resolve("cf.zip"), Map.of(
                "manifest.json", """
                        {"minecraft":{"version":"1.20.1","modLoaders":[{"id":"forge-47.2.0","primary":true}]},
                         "manifestType":"minecraftModpack","name":"CF Pack","version":"3.1","overrides":"overrides",
                         "files":[{"projectID":238222,"fileID":111,"required":true},
                                  {"projectID":1,"fileID":2,"required":false}]}""",
                "overrides/config/b.cfg", "y"));
        Dirs dirs = new Dirs(tmp.resolve("d"));
        Config cfg = Config.load(dirs);
        var r = new ModpackImporter(dirs, new Downloader()).importPack(pack, cfg, null, Progress.CONSOLE);

        assertEquals(ModpackImporter.Source.CURSEFORGE, r.source());
        assertEquals("forge", r.profile().loader);
        assertEquals("47.2.0", r.profile().loaderVersion);
        assertEquals(1, r.manual().size(), "só o arquivo obrigatório");
        assertTrue(r.manual().get(0).link().contains("238222"));
        assertTrue(Files.exists(r.profile().gameDir(dirs).resolve("DOWNLOADS-MANUAIS.txt")));
        assertTrue(Files.exists(r.profile().gameDir(dirs).resolve("config/b.cfg")));
    }

    @Test
    void prismExportIsDetected(@TempDir Path tmp) throws Exception {
        Path pack = zip(tmp.resolve("prism.zip"), Map.of(
                "Minha Instancia/instance.cfg", "name=Minha Instancia\n",
                "Minha Instancia/mmc-pack.json", """
                        {"components":[{"uid":"net.minecraft","version":"1.20.1"},
                                       {"uid":"net.minecraftforge","version":"47.2.0"}],"formatVersion":1}""",
                "Minha Instancia/.minecraft/mods/jei.jar", "jar"));
        Dirs dirs = new Dirs(tmp.resolve("d"));
        var r = new ModpackImporter(dirs, new Downloader()).importPack(pack, Config.load(dirs), null, Progress.CONSOLE);
        assertEquals(ModpackImporter.Source.PRISM, r.source());
        assertEquals("Minha Instancia", r.profile().name);
        assertEquals("forge", r.profile().loader);
        assertTrue(Files.exists(r.profile().gameDir(dirs).resolve("mods/jei.jar")));
    }

    @Test
    void plainZipOfJarsGoesToModsUsingBaseProfile(@TempDir Path tmp) throws Exception {
        Path pack = zip(tmp.resolve("meus mods.zip"), Map.of("a.jar", "1", "b.jar", "2"));
        Dirs dirs = new Dirs(tmp.resolve("d"));
        Config cfg = Config.load(dirs);
        assertEquals(ModpackImporter.Source.ZIP, ModpackImporter.detect(pack));
        var r = new ModpackImporter(dirs, new Downloader()).importPack(pack, cfg, Profile.forge("f1201", "Forge 1.20.1", "1.20.1", "47.2.0", 4096, "george"), Progress.CONSOLE);
        assertEquals("1.20.1", r.profile().mcVersion);
        assertEquals("forge", r.profile().loader);
        assertTrue(Files.exists(r.profile().gameDir(dirs).resolve("mods/a.jar")));
    }

    @Test
    void windowsBackslashZipsKeepFoldersAsFolders(@TempDir Path tmp) throws Exception {
        Path pack = zip(tmp.resolve("win.mrpack"), Map.of(
                "modrinth.index.json", """
                        {"formatVersion":1,"name":"Win","versionId":"1","files":[],
                         "dependencies":{"minecraft":"1.20.1","forge":"47.2.0"}}""",
                "overrides\\config\\", "",
                "overrides\\config\\c.toml", "z=1",
                "overrides\\kubejs\\", ""));
        Dirs dirs = new Dirs(tmp.resolve("d"));
        var r = new ModpackImporter(dirs, new Downloader()).importPack(pack, Config.load(dirs), null, Progress.CONSOLE);
        Path game = r.profile().gameDir(dirs);
        assertTrue(Files.isDirectory(game.resolve("config")));
        assertTrue(Files.isRegularFile(game.resolve("config/c.toml")));
        assertTrue(Files.isDirectory(game.resolve("kubejs")));
    }

    @Test
    void zipSlipIsBlocked(@TempDir Path tmp) {
        assertThrows(IOException.class, () -> ModpackImporter.safeResolve(tmp, "../fora.txt"));
        assertThrows(IOException.class, () -> ModpackImporter.safeResolve(tmp, "mods/../../fora.txt"));
    }
}
