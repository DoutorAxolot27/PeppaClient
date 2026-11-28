package peppa.core;

import java.util.Locale;

/** Detecção do sistema operacional. Ponto único para Windows, Linux e macOS. */
public final class OS {
    public enum Kind { WINDOWS, MAC, LINUX }

    public static final Kind KIND = detect();

    private OS() {}

    private static Kind detect() {
        String n = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (n.contains("win")) return Kind.WINDOWS;
        if (n.contains("mac") || n.contains("darwin")) return Kind.MAC;
        return Kind.LINUX;
    }

    /** Nome usado nas regras dos JSONs da Mojang. */
    public static String mojangName() {
        return switch (KIND) {
            case WINDOWS -> "windows";
            case MAC -> "osx";
            case LINUX -> "linux";
        };
    }

    public static boolean is64Bit() {
        return System.getProperty("os.arch", "").contains("64");
    }

    public static String javaExecutable() {
        return KIND == Kind.WINDOWS ? "java.exe" : "java";
    }
}
