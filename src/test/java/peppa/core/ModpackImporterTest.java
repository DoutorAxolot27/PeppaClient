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

    @Test
    void technicAndAtlauncherLinksAreRead() {
        assertEquals("tekxit-3-official-1122",
                ModpackImporter.technicSlug("https://www.technicpack.net/modpack/tekxit-3-official-1122.1253751"));
        assertEquals("tekkit", ModpackImporter.technicSlug("https://www.technicpack.net/modpack/tekkit.552560/changelog?x=1"));
        assertEquals("SevTechAges", ModpackImporter.atlName("https://atlauncher.com/pack/SevTechAges"));
        assertEquals("SevTechAges", ModpackImporter.atlSafeName("SevTech: Ages"));
        assertEquals("mods", ModpackImporter.atlFolder("mods", null));
        assertEquals("", ModpackImporter.atlFolder("extract", "root"));
        assertEquals("coremods", ModpackImporter.atlFolder("extract", "coremods"));
        assertNull(ModpackImporter.atlFolder("jar", null));
        assertEquals("14.23.3.2655", ModpackImporter.atlForgeFromFile("forge-1.12.2-14.23.3.2655-universal.jar", "1.12.2"));
        assertEquals("10.13.4.1614", ModpackImporter.atlForgeFromFile("forge-1.7.10-10.13.4.1614-1.7.10-universal.jar", "1.7.10"));
        assertNull(ModpackImporter.atlForgeFromFile("forgelin-1.8.jar", "1.12.2"));
        assertEquals("https://x.net/files/1.12.2%20CustomBGM%201.1.1.jar",
                ModpackImporter.urlSafe("https://x.net/files/1.12.2 CustomBGM 1.1.1.jar"));
    }

    @Test
    void technicVersionJsonGivesMinecraftAndLoader() {
        Profile forge12 = new Profile();
        ModpackImporter.readLoaderVersion(Json.parse("""
                {"id":"1.12.2-forge-14.23.5.2860","inheritsFrom":"1.12.2",
                 "libraries":[{"name":"net.minecraftforge:forge:1.12.2-14.23.5.2860"}]}"""), forge12);
        assertEquals("1.12.2", forge12.mcVersion);
        assertEquals("forge", forge12.loader);
        assertEquals("14.23.5.2860", forge12.loaderVersion);

        Profile forge7 = new Profile();
        ModpackImporter.readLoaderVersion(Json.parse("""
                {"inheritsFrom":"1.7.10","libraries":[{"name":"net.minecraftforge:forge:1.7.10-10.13.4.1614-1.7.10"}]}"""), forge7);
        assertEquals("10.13.4.1614", forge7.loaderVersion);

        Profile modern = new Profile();
        ModpackImporter.readLoaderVersion(Json.parse("""
                {"inheritsFrom":"1.20.1","arguments":{"game":["--fml.forgeVersion","47.2.0","--fml.mcVersion","1.20.1"]}}"""), modern);
        assertEquals("forge", modern.loader);
        assertEquals("47.2.0", modern.loaderVersion);

        Profile fabric = new Profile();
        ModpackImporter.readLoaderVersion(Json.parse("""
                {"inheritsFrom":"1.20.1","libraries":[{"name":"net.fabricmc:fabric-loader:0.15.11"}]}"""), fabric);
        assertEquals("fabric", fabric.loader);
        assertEquals("0.15.11", fabric.loaderVersion);
    }

    @Test
    void technicZipIsDetectedAndUsesForgeFromModpackJar(@TempDir Path tmp) throws Exception {
        Path inner = tmp.resolve("modpack.jar");
        zip(inner, Map.of("version.json", """
                {"id":"1.12.2-forge-14.23.5.2860","inheritsFrom":"1.12.2",
                 "libraries":[{"name":"net.minecraftforge:forge:1.12.2-14.23.5.2860"}]}"""));
        Path pack = tmp.resolve("Pack Technic.zip");
        try (OutputStream os = Files.newOutputStream(pack); ZipOutputStream z = new ZipOutputStream(os)) {
            z.putNextEntry(new ZipEntry("bin/modpack.jar"));
            z.write(Files.readAllBytes(inner));
            z.closeEntry();
            z.putNextEntry(new ZipEntry("mods/a.jar"));
            z.write(new byte[]{1});
            z.closeEntry();
            z.putNextEntry(new ZipEntry("config/a.cfg"));
            z.write("x".getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        assertEquals(ModpackImporter.Source.TECHNIC, ModpackImporter.detect(pack));
        Dirs dirs = new Dirs(tmp.resolve("dados"));
        Config cfg = Config.load(dirs);
        var r = new ModpackImporter(dirs, new Downloader()).importPack(pack, cfg, null, Progress.CONSOLE);
        Profile p = r.profile();
        assertEquals("1.12.2", p.mcVersion);
        assertEquals("forge", p.loader);
        assertEquals("14.23.5.2860", p.loaderVersion);
        Path game = p.gameDir(dirs);
        assertTrue(Files.exists(game.resolve("mods/a.jar")));
        assertTrue(Files.exists(game.resolve("config/a.cfg")));
        assertFalse(Files.exists(game.resolve("bin")), "a pasta bin/ do Technic não fica no jogo");
    }
}
