package peppa.core;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Correções da 0.3.18. */
class FixesTest {

    @Test
    void randomSkinNames() {
        assertTrue(Config.randomName("43e38ad1f0c24b7e9a1d"));
        assertTrue(Config.randomName("3fa1c2d4"));
        assertTrue(Config.randomName("Skin 3fa1c2d4"));
        assertTrue(Config.randomName("9b2f6c1e-4d3a-4f6b-8c2d-1a2b3c4d5e6f"));
        assertFalse(Config.randomName("Ninja"));
        assertFalse(Config.randomName("Skin 2"));
        assertFalse(Config.randomName("12345678"));
        assertFalse(Config.randomName("deadbeef")); // só letras: pode ser nome de verdade
    }

    @Test
    void randomSkinsGetFriendlyNames() {
        Config c = new Config();
        c.wardrobe = new java.util.ArrayList<>();
        Config.WardrobeItem a = new Config.WardrobeItem();
        a.name = "Skin 1";
        Config.WardrobeItem b = new Config.WardrobeItem();
        b.name = "43e38ad1f0c24b7e";
        c.wardrobe.add(a);
        c.wardrobe.add(b);
        assertEquals(1, c.renameRandomSkins());
        assertEquals("Skin 2", b.name);
    }

    @Test
    void profileNamesAreUnique() {
        Config c = new Config();
        c.profiles = new java.util.ArrayList<>();
        Profile p = new Profile();
        p.name = "Meu modpack";
        c.profiles.add(p);
        assertEquals("Outro", c.uniqueProfileName("Outro"));
        assertEquals("meu modpack (2)", c.uniqueProfileName("meu modpack"));
        Profile q = new Profile();
        q.name = "Meu modpack";
        c.profiles.add(q);
        assertEquals(1, c.renameDuplicateProfiles());
        assertEquals("Meu modpack", c.profiles.get(0).name);
        assertEquals("Meu modpack (2)", c.profiles.get(1).name);
        assertEquals("Meu modpack (3)", c.uniqueProfileName("Meu modpack (2)"));
    }

    @Test
    void java16VersionsAcceptJava17() {
        var j8 = new JavaFinder.JavaInstall(Path.of("j8"), 8, "1.8.0", true);
        var j17 = new JavaFinder.JavaInstall(Path.of("j17"), 17, "17.0.1", true);
        assertEquals(j17, JavaFinder.pick(List.of(j8, j17), 16).orElseThrow());
        assertTrue(JavaFinder.pick(List.of(j17), 8).isEmpty());
    }

    @Test
    void versionCompareHandlesNull() {
        assertTrue(AppInfo.isNewer("v0.3.18", "0.3.17"));
        assertFalse(AppInfo.isNewer(null, "0.3.17"));
    }
}
