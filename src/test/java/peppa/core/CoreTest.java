package peppa.core;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CoreTest {

    @Test
    void mavenPath() {
        assertEquals("net/minecraftforge/forge/1.8.9-11.15.1.2318-1.8.9/forge-1.8.9-11.15.1.2318-1.8.9.jar",
                Maven.path("net.minecraftforge:forge:1.8.9-11.15.1.2318-1.8.9"));
        assertEquals("org/lwjgl/lwjgl/3.3.1/lwjgl-3.3.1-natives-windows.jar",
                Maven.path("org.lwjgl:lwjgl:3.3.1:natives-windows"));
        assertEquals("a/b/c/1/c-1.zip", Maven.path("a.b:c:1@zip"));
        assertEquals(Maven.FORGE, Maven.fixRepo("http://files.minecraftforge.net/maven/"));
    }

    @Test
    void offlineUuidIsStable() {
        assertEquals(Account.offline("Peppa").uuid, Account.offline("Peppa").uuid);
        assertNotEquals(Account.offline("Peppa").uuid, Account.offline("George").uuid);
        assertTrue(Account.validName("Peppa_01"));
        assertFalse(Account.validName("ab"));
        assertFalse(Account.validName("com espaço"));
    }

    @Test
    void javaRequiredGuess() {
        assertEquals(8, JavaFinder.guessRequired("1.8.9"));
        assertEquals(17, JavaFinder.guessRequired("1.20.1"));
        assertEquals(21, JavaFinder.guessRequired("1.20.5"));
        assertEquals(8, JavaFinder.major("1.8.0_513"));
        assertEquals(17, JavaFinder.major("17.0.12"));
    }

    @Test
    void childLibrariesOverrideParentAndArgsAreAppended() {
        JsonObject parent = Json.parse("""
                {"id":"1.20.1","mainClass":"net.minecraft.client.main.Main",
                 "libraries":[{"name":"com.google.guava:guava:31.0"},{"name":"org.lwjgl:lwjgl:3.3.1"}],
                 "arguments":{"game":["--username","${auth_player_name}"],"jvm":["-cp","${classpath}"]}}""");
        JsonObject child = Json.parse("""
                {"id":"1.20.1-forge-47.2.0","inheritsFrom":"1.20.1","mainClass":"cpw.mods.bootstraplauncher.BootstrapLauncher",
                 "libraries":[{"name":"com.google.guava:guava:32.1"}],
                 "arguments":{"game":["--launchTarget","forgeclient"]}}""");
        JsonObject m = VersionResolver.merge(parent, child);
        assertEquals("cpw.mods.bootstraplauncher.BootstrapLauncher", Json.str(m, "mainClass"));
        assertEquals(2, m.getAsJsonArray("libraries").size());
        assertEquals("com.google.guava:guava:32.1", m.getAsJsonArray("libraries").get(0).getAsJsonObject().get("name").getAsString());
        assertEquals(4, Json.obj(m, "arguments").getAsJsonArray("game").size());
        assertFalse(m.has("inheritsFrom"));
    }

    @Test
    void substitutionKeepsUnknownVars() {
        assertEquals("C:\\Jogos\\Peppa Client\\x ${nope}",
                GameLauncher.substitute("${dir}\\x ${nope}", Map.of("dir", "C:\\Jogos\\Peppa Client")));
    }

    @Test
    void configIsSharedAndRemembered(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp.resolve("pasta com espaços"));
        Config c = Config.load(dirs);
        assertNotNull(c.profile("v189"));
        assertNull(c.profile("pvp-189")); // só vanilla nas versões base
        assertNull(c.profile("mods-1201"));
        Account a = c.addOffline("Peppa");
        c.selectedAccount = a.uuid;
        c.profile("v1201").javaPath = "C:\\Java\\bin\\java.exe";
        c.lastProfileByMode.put("george", "v1201");
        c.save(dirs);

        Config again = Config.load(dirs);
        assertEquals("Peppa", again.selectedAccountOrFirst().username);
        assertEquals("C:\\Java\\bin\\java.exe", again.profile("v1201").javaPath);
        assertEquals("v1201", again.profileForMode("george").id);
        assertEquals("v189", again.profileForMode("peppa").id);
        assertTrue(Files.exists(dirs.config()));
    }

    @Test
    void rulesFilterBySystem() {
        String os = OS.mojangName();
        String other = os.equals("windows") ? "osx" : "windows";
        assertTrue(Rules.allowed(Json.parse("{\"r\":[{\"action\":\"allow\",\"os\":{\"name\":\"" + os + "\"}}]}").getAsJsonArray("r")));
        assertFalse(Rules.allowed(Json.parse("{\"r\":[{\"action\":\"allow\",\"os\":{\"name\":\"" + other + "\"}}]}").getAsJsonArray("r")));
        assertFalse(Rules.allowed(Json.parse("{\"r\":[{\"action\":\"allow\",\"features\":{\"is_demo_user\":true}}]}").getAsJsonArray("r")));
    }

    /** Se o config.json perder perfis e skins, eles voltam das pastas; e o anterior vai para backups/. */
    @Test
    void recoversLostProfilesAndSkins(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        Config c = Config.load(dirs);
        Profile p = new Profile();
        p.id = "meu-pack";
        p.name = "Meu pack";
        p.mcVersion = "1.20.1";
        p.loader = "forge";
        p.loaderVersion = "47.4.28";
        Files.createDirectories(p.gameDir(dirs));
        c.profiles.add(p);
        c.save(dirs);
        assertTrue(Files.exists(p.gameDir(dirs).resolve(Config.PROFILE_FILE)));
        Path skin = tmp.resolve("skins").resolve("wardrobe").resolve("abc123.png");
        Files.createDirectories(skin.getParent());
        Files.write(skin, pngHeader(64, 64));
        Files.write(skin.resolveSibling("foto.png"), pngHeader(800, 600)); // não é skin: fica de fora

        // outro launcher salva por cima uma cópia velha, sem o pack e sem a skin
        Files.writeString(dirs.config(), "{\"accounts\":[],\"profiles\":[]}");
        Config back = Config.load(dirs);
        Profile r = back.profile("meu-pack");
        assertNotNull(r);
        assertEquals("47.4.28", r.loaderVersion);
        assertEquals(1, back.wardrobe.size());
        assertEquals(skin.toString(), back.wardrobe.get(0).file);
        try (var s = Files.list(tmp.resolve("backups"))) {
            assertTrue(s.findAny().isPresent());
        }
        // carregar de novo não duplica nada
        Config again = Config.load(dirs);
        assertEquals(1, again.profiles.stream().filter(x -> x.id.equals("meu-pack")).count());
        assertEquals(1, again.wardrobe.size());
    }

    /** Subpastas entram, o nome vem do arquivo, e skins apagadas da pasta saem do guarda-roupa. */
    @Test
    void wardrobeFollowsTheFolder(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        Path dir = Config.wardrobeDir(dirs);
        Files.createDirectories(dir.resolve("PvP").resolve("Azuis"));
        Files.write(dir.resolve("PvP").resolve("Azuis").resolve("Ninja.png"), pngHeader(64, 64));
        Files.write(dir.resolve("Velha.png"), pngHeader(64, 32));
        Files.createDirectories(dir.resolve(".oculta"));
        Files.write(dir.resolve(".oculta").resolve("x.png"), pngHeader(64, 64));
        Config c = new Config();
        assertArrayEquals(new int[]{2, 0}, c.syncWardrobe(dir));
        Config.WardrobeItem ninja = c.wardrobe.stream().filter(w -> w.name.equals("Ninja")).findFirst().orElseThrow();
        assertEquals("PvP/Azuis", Config.folderOf(dir, ninja));
        assertArrayEquals(new int[]{0, 0}, c.syncWardrobe(dir));
        Files.delete(dir.resolve("Velha.png"));
        assertArrayEquals(new int[]{0, 1}, c.syncWardrobe(dir));
        assertEquals(1, c.wardrobe.size());
    }

    private static byte[] pngHeader(int w, int h) {
        byte[] b = new byte[33];
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13, 'I', 'H', 'D', 'R'};
        System.arraycopy(sig, 0, b, 0, sig.length);
        b[16] = (byte) (w >>> 24); b[17] = (byte) (w >>> 16); b[18] = (byte) (w >>> 8); b[19] = (byte) w;
        b[20] = (byte) (h >>> 24); b[21] = (byte) (h >>> 16); b[22] = (byte) (h >>> 8); b[23] = (byte) h;
        return b;
    }

    /** Configs antigas: os perfis Forge base (PvP 1.8.9 e Mods 1.20.1) saem, os do usuário ficam. */
    @Test
    void oldForgeBasesAreRemoved(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        Files.createDirectories(tmp);
        Files.writeString(dirs.config(), "{\"profiles\":[{\"id\":\"pvp-189\",\"name\":\"PvP 1.8.9 (Forge)\",\"mcVersion\":\"1.8.9\",\"loader\":\"forge\"},"
                + "{\"id\":\"meu\",\"name\":\"Meu\",\"mcVersion\":\"1.20.1\",\"loader\":\"forge\",\"source\":\"custom\"}],"
                + "\"lastProfileByMode\":{\"peppa\":\"pvp-189\"},"
                + "\"baseProfilesAdded\":[\"optimized-v1\",\"vanilla-v2\",\"pvp-189\",\"mods-1201\"]}");
        Config c = Config.load(dirs);
        assertNull(c.profile("pvp-189"));
        assertNotNull(c.profile("meu"));
        assertNotNull(c.profile("v189"));
        assertEquals("v189", c.profileForMode("peppa").id);
    }

    /** Servidores e texturas iguais em todas as versões; modpacks ficam com os deles. */
    @Test
    void serversAndResourcePacksAreShared(@TempDir Path tmp) throws Exception {
        Dirs dirs = new Dirs(tmp);
        Config c = Config.load(dirs);
        Profile a = c.profile("v189");
        Profile b = c.profile("v1211");
        Path ga = a.gameDir(dirs);
        Path gb = b.gameDir(dirs);
        Files.createDirectories(ga.resolve("resourcepacks"));
        Files.writeString(ga.resolve("resourcepacks/PvP 16x.zip"), "a");
        Files.createDirectories(gb.resolve("resourcepacks"));
        Files.writeString(gb.resolve("resourcepacks/Faithful.zip"), "b");
        Files.writeString(ga.resolve("servers.dat"), "hypixel");

        long t0 = System.currentTimeMillis() - 1000;
        SharedData.prepare(a, ga, dirs, Progress.CONSOLE);
        SharedData.finish(a, ga, dirs, t0);
        SharedData.prepare(b, gb, dirs, Progress.CONSOLE);

        // as duas versões veem as duas texturas, pela pasta compartilhada
        assertTrue(Files.exists(ga.resolve("resourcepacks/Faithful.zip")));
        assertTrue(Files.exists(gb.resolve("resourcepacks/PvP 16x.zip")));
        assertTrue(Files.exists(SharedData.dir(dirs).resolve("resourcepacks/PvP 16x.zip")));
        // a lista de servidores da 1.8.9 chegou na 1.21.1
        assertEquals("hypixel", Files.readString(gb.resolve("servers.dat")));
        // de novo não duplica nada
        SharedData.prepare(a, ga, dirs, Progress.CONSOLE);
        try (var s = Files.list(SharedData.dir(dirs).resolve("resourcepacks"))) {
            assertEquals(2, s.count());
        }
        // modpack não entra
        Profile pack = new Profile();
        pack.id = "pack";
        pack.source = "modrinth";
        assertFalse(SharedData.applies(pack));
    }
}
