package peppa.core;

/**
 * Tipos de conteúdo que dá para colocar num modpack: cada um tem a sua pasta dentro do jogo,
 * o tipo de projeto no Modrinth e a "classe" no CurseForge.
 */
public enum ContentKind {
    MOD("mod", "mods", 6),
    SHADER("shader", "shaderpacks", 6552),
    RESOURCEPACK("resourcepack", "resourcepacks", 12),
    DATAPACK("datapack", "datapacks", 6945),
    /** Mapas: o Modrinth não tem; só no CurseForge. Vão extraídos para saves/. */
    WORLD(null, "saves", 17);

    /** project_type no Modrinth (null = o Modrinth não tem esse tipo). */
    public final String modrinthType;
    /** Pasta dentro da pasta do jogo. */
    public final String folder;
    /** classId no CurseForge. */
    public final int curseforgeClass;

    ContentKind(String modrinthType, String folder, int curseforgeClass) {
        this.modrinthType = modrinthType;
        this.folder = folder;
        this.curseforgeClass = curseforgeClass;
    }

    /** Chave de tradução do nome da aba. */
    public String key() {
        return "kind." + name().toLowerCase();
    }

    public boolean onModrinth() {
        return modrinthType != null;
    }

    /** Listas antigas não tinham o tipo: tudo era mod. */
    public static ContentKind of(String name) {
        if (name == null) return MOD;
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return MOD;
        }
    }

    public static ContentKind ofCurseForgeClass(long classId) {
        for (ContentKind k : values()) if (k.curseforgeClass == classId) return k;
        return MOD;
    }
}
