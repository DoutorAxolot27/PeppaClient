package peppa.core;

/** Coordenadas Maven: "grupo:artefato:versão[:classificador][@ext]". */
public final class Maven {
    public static final String MOJANG = "https://libraries.minecraft.net/";
    public static final String FORGE = "https://maven.minecraftforge.net/";
    public static final String CENTRAL = "https://repo1.maven.org/maven2/";

    private Maven() {}

    public static String path(String coord) {
        String ext = "jar";
        int at = coord.indexOf('@');
        if (at >= 0) {
            ext = coord.substring(at + 1);
            coord = coord.substring(0, at);
        }
        String[] p = coord.split(":");
        String group = p[0].replace('.', '/');
        String classifier = p.length > 3 ? "-" + p[3] : "";
        return group + "/" + p[1] + "/" + p[2] + "/" + p[1] + "-" + p[2] + classifier + "." + ext;
    }

    /** Identidade sem versão, para deduplicar bibliotecas entre pai e filho. */
    public static String key(String coord) {
        int at = coord.indexOf('@');
        if (at >= 0) coord = coord.substring(0, at);
        String[] p = coord.split(":");
        return p[0] + ":" + p[1] + (p.length > 3 ? ":" + p[3] : "");
    }

    /** O maven antigo do Forge (http://files.minecraftforge.net/maven/) mudou de endereço. */
    public static String fixRepo(String base) {
        if (base == null || base.isBlank()) return MOJANG;
        String b = base.trim();
        if (b.contains("files.minecraftforge.net")) b = FORGE;
        if (b.startsWith("http://")) b = "https://" + b.substring(7);
        return b.endsWith("/") ? b : b + "/";
    }
}
