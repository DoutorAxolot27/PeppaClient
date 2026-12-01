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

    /** Mapa em .zip com nomes na codificação antiga do Windows, mundo numa subpasta e lixo do Mac. */
    @Test
    void worldZipWithOldEncodingAndNestedFolder(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp.resolve("d"));
        Config cfg = Config.load(dirs);
        ModpackCreator creator = new ModpackCreator(dirs, new Downloader(), new ModrinthClient());
        Profile p = creator.create(cfg, "Pack", "1.20.1", "forge", "47.2.0");
        Path zip = tmp.resolve("mapa.zip");
        try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(zip), java.nio.charset.Charset.forName("IBM437"))) {
            for (String name : new String[]{"Mapa Açaí/Mundo/level.dat", "Mapa Açaí/Mundo/region/r.0.0.mca", "__MACOSX/._lixo"}) {
                out.putNextEntry(new java.util.zip.ZipEntry(name));
                out.write(1);
                out.closeEntry();
            }
        }
        // o Java normal (UTF-8) não consegue ler esses nomes
        assertThrows(IllegalArgumentException.class, () -> {
            try (var in = new java.util.zip.ZipInputStream(Files.newInputStream(zip))) {
                while (in.getNextEntry() != null) { }
            }
        });
        ModpackCreator.Entry e = creator.addLocal(p, zip, ContentKind.WORLD);
        Path world = p.gameDir(dirs).resolve("saves").resolve(e.fileName);
        assertTrue(Files.exists(world.resolve("level.dat")), "level.dat em " + world);
        assertTrue(Files.exists(world.resolve("region/r.0.0.mca")));
        assertFalse(Files.exists(p.gameDir(dirs).resolve("saves/__MACOSX")));
        assertEquals(1, creator.contents(p, ContentKind.WORLD).size());
    }
}
