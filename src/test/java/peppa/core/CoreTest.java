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
        assertNotNull(c.profile("pvp-189"));
        assertNotNull(c.profile("mods-1201"));
        Account a = c.addOffline("Peppa");
        c.selectedAccount = a.uuid;
        c.profile("mods-1201").javaPath = "C:\\Java\\bin\\java.exe";
        c.lastProfileByMode.put("george", "mods-1201");
        c.save(dirs);

        Config again = Config.load(dirs);
        assertEquals("Peppa", again.selectedAccountOrFirst().username);
        assertEquals("C:\\Java\\bin\\java.exe", again.profile("mods-1201").javaPath);
        assertEquals("mods-1201", again.profileForMode("george").id);
        assertEquals("pvp-189", again.profileForMode("peppa").id);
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
        Files.write(skin, new byte[]{1});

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
}
