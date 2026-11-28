package peppa.core;

import java.nio.file.Path;

/** Um perfil de jogo: versão, loader, Java e memória. As escolhas ficam salvas no config.json. */
public final class Profile {
    public String id;
    public String name;
    public String mcVersion;
    /** "vanilla", "forge", "neoforge", "fabric" ou "quilt". */
    public String loader = "vanilla";
    /** Origem do modpack: "modrinth", "curseforge", "prism", "zip" ou vazio para perfil comum. */
    public String source;
    public String packVersion;
    public String loaderVersion;
    /** Caminho do java/java.exe escolhido. Vazio = automático pela versão do jogo. */
    public String javaPath;
    public int maxMemoryMb = 2048;
    /** Pasta do jogo. Vazio = instances/&lt;id&gt;. */
    public String gameDir;
    /** Modo em que o perfil aparece primeiro: "peppa" ou "george". Os dois veem todos os perfis. */
    public String mode = "peppa";

    public Profile() {}

    public static Profile forge(String id, String name, String mc, String forge, int memMb, String mode) {
        Profile p = new Profile();
        p.id = id;
        p.name = name;
        p.mcVersion = mc;
        p.loader = "forge";
        p.loaderVersion = forge;
        p.maxMemoryMb = memMb;
        p.mode = mode;
        return p;
    }

    public boolean hasLoader() {
        return loader != null && !"vanilla".equalsIgnoreCase(loader) && loaderVersion != null && !loaderVersion.isBlank();
    }

    public Path gameDir(Dirs dirs) {
        return gameDir == null || gameDir.isBlank() ? dirs.instances().resolve(id) : Path.of(gameDir);
    }

    public String loaderName() {
        if (!hasLoader()) return "Vanilla";
        return switch (loader.toLowerCase()) {
            case "forge" -> "Forge";
            case "neoforge" -> "NeoForge";
            case "fabric" -> "Fabric";
            case "quilt" -> "Quilt";
            default -> loader;
        };
    }

    public String describe() {
        return hasLoader() ? mcVersion + " · " + loaderName() + " " + loaderVersion : mcVersion + " · Vanilla";
    }

    @Override
    public String toString() {
        return name;
    }
}
