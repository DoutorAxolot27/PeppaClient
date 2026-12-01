package peppa.core;

import java.nio.file.Path;

/** Um perfil de jogo: versão, loader, Java e memória. As escolhas ficam salvas no config.json. */
public final class Profile {
    /** loaderVersion: usar a versão recomendada do loader para esta versão do jogo. */
    public static final String RECOMMENDED = "recommended";
    /** mcVersion: a última versão lançada do Minecraft. */
    public static final String LATEST = "latest";

    public String id;
    public String name;
    public String mcVersion;
    /** "vanilla", "forge", "neoforge", "fabric" ou "quilt". */
    public String loader = "vanilla";
    /** Origem do modpack: "modrinth", "curseforge", "prism", "zip" ou vazio para perfil comum. */
    public String source;
    public String packVersion;
    /** Mods do Modrinth instalados sozinhos (versões "Vanilla otimizado"): slugs, ex. "sodium". */
    public java.util.List<String> autoMods;
    /** Mostra como "Vanilla otimizado" em vez do nome do loader. */
    public boolean optimized;
    public String loaderVersion;
    /** Caminho do java/java.exe escolhido. Vazio = automático pela versão do jogo. */
    public String javaPath;
    public int maxMemoryMb = 2048;
    /** Pasta do jogo. Vazio = instances/&lt;id&gt;. */
    public String gameDir;
    /** Modo em que o perfil aparece primeiro: "peppa" ou "george". Os dois veem todos os perfis. */
    public String mode = "peppa";
    /** Ícone escolhido pelo usuário (imagem dentro de icons/). Vazio = porco padrão. */
    public String icon;
    /** Mod do Peppa Client (HUD) ligado neste perfil. Só vale para Forge 1.8.9. */
    public boolean peppaMod;
    /** OptiFine ligado neste perfil (o .jar é importado uma vez por versão do jogo, ver {@link OptiFine}). */
    public boolean optifine;

    /** Versão base (vanilla puro, do launcher): porco da Peppa. O resto (modpacks, loaders): porco do George. */
    public boolean isBaseVanilla() {
        return source == null && !hasLoader();
    }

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

    public boolean isLatest() {
        return LATEST.equalsIgnoreCase(mcVersion);
    }

    public String describe() {
        String mc = isLatest() ? I18n.t("profile.latest") : mcVersion;
        if (optimized) return mc + " · " + I18n.t("profile.optimized");
        if (!hasLoader()) return mc + " · Vanilla";
        String lv = RECOMMENDED.equalsIgnoreCase(loaderVersion) ? "(" + I18n.t("profile.recommended") + ")" : loaderVersion;
        return mc + " · " + loaderName() + " " + lv;
    }

    @Override
    public String toString() {
        return name;
    }
}
