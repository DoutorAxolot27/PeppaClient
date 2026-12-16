package peppa.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/**
 * O mod do Peppa Client (HUD da 1.8.9) vem dentro do launcher. Antes de abrir um perfil com o mod ligado,
 * ele é copiado (ou atualizado) para a pasta mods/; com o mod desligado, a cópia do launcher sai de lá.
 * Só mexe no arquivo dele (peppa-client-mod.jar), nunca nos outros mods.
 */
public final class PeppaModInstaller {
    public static final String FILE = "peppa-client-mod.jar";
    private static final String RESOURCE = "/peppa/mod/" + FILE;
    /** Versões e loader em que o mod funciona. */
    public static final String MC = "1.8.9";

    private PeppaModInstaller() {}

    public static boolean supports(Profile p) {
        return p != null && MC.equals(p.mcVersion) && "forge".equalsIgnoreCase(p.loader);
    }

    /** O launcher foi compilado com o mod dentro? */
    public static boolean bundled() {
        return PeppaModInstaller.class.getResource(RESOURCE) != null;
    }

    /** Deixa a pasta mods/ do perfil de acordo com a opção "mod do Peppa" dele. */
    public static void sync(Profile p, Path gameDir, Progress pr) throws IOException {
        Path target = gameDir.resolve("mods").resolve(FILE);
        boolean want = p.peppaMod && supports(p) && bundled();
        if (!want) {
            if (Files.deleteIfExists(target)) pr.log("Mod do Peppa removido de " + target.getParent());
            return;
        }
        byte[] jar;
        try (InputStream in = PeppaModInstaller.class.getResourceAsStream(RESOURCE)) {
            if (in == null) return;
            jar = in.readAllBytes();
        }
        if (Files.exists(target) && Arrays.equals(Files.readAllBytes(target), jar)) return;
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(FILE + ".tmp");
        Files.write(tmp, jar);
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        pr.log("Mod do Peppa instalado em " + target);
    }

    /** Perfil pronto: Forge 1.8.9 com o mod do Peppa ligado. */
    public static Profile pvpProfile(Config cfg) {
        Profile p = Profile.forge(cfg.uniqueProfileId("peppa-pvp"), cfg.uniqueProfileName("Peppa PvP 1.8.9"), MC, "11.15.1.2318", 3072, "peppa");
        p.peppaMod = true;
        p.icon = "builtin:peppa";
        return p;
    }
}
