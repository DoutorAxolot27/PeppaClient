package peppa.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class ModpackCreatorTest {

    @Test
    void createAddJarExportAndReimport(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp.resolve("dados com espaço"));
        Config cfg = Config.load(dirs);
        ModpackCreator creator = new ModpackCreator(dirs, new Downloader(), new ModrinthClient());

        Profile p = creator.create(cfg, "Meu Pack PvP", "1.20.1", "fabric", "0.16.10");
        assertEquals(ModpackCreator.SOURCE, p.source);
        assertEquals("george", p.mode);

        Path jar = Files.writeString(tmp.resolve("meu-mod.jar"), "conteudo");
        creator.addLocalJar(p, jar);
        Files.createDirectories(p.gameDir(dirs).resolve("config"));
        Files.writeString(p.gameDir(dirs).resolve("config/opcoes.toml"), "a=1");
        assertEquals(1, creator.load(p).mods.size());

        Path out = tmp.resolve("saida/Meu Pack PvP.mrpack");
        creator.export(p, out, true);
        try (ZipFile z = new ZipFile(out.toFile())) {
            assertNotNull(z.getEntry("modrinth.index.json"));
            assertNotNull(z.getEntry("overrides/mods/meu-mod.jar"));
            assertNotNull(z.getEntry("overrides/config/opcoes.toml"));
        }

        var r = new ModpackImporter(dirs, new Downloader()).importPack(out, cfg, null, Progress.CONSOLE);
        assertEquals(ModpackImporter.Source.MODRINTH, r.source());
        assertEquals("fabric", r.profile().loader);
        assertEquals("0.16.10", r.profile().loaderVersion);
        assertTrue(Files.exists(r.profile().gameDir(dirs).resolve("mods/meu-mod.jar")));
        assertTrue(Files.exists(r.profile().gameDir(dirs).resolve("config/opcoes.toml")));
    }

    @Test
    void removingAJarFromDiskDropsItFromTheList(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        Config cfg = Config.load(dirs);
        ModpackCreator creator = new ModpackCreator(dirs, new Downloader(), new ModrinthClient());
        Profile p = creator.create(cfg, "X", "1.20.1", "forge", "47.2.0");
        var e = creator.addLocalJar(p, Files.writeString(tmp.resolve("a.jar"), "1"));
        Files.delete(p.gameDir(dirs).resolve("mods").resolve(e.fileName));
        assertTrue(creator.load(p).mods.isEmpty());
    }

    @Test
    void loaderTags() {
        assertEquals(java.util.List.of("neoforge", "forge"), ModrinthClient.loaderTags("neoforge", "1.20.1"));
        assertEquals(java.util.List.of("quilt", "fabric"), ModrinthClient.loaderTags("quilt", "1.21.1"));
    }
}
