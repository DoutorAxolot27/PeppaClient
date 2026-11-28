package peppa.core;

import java.nio.file.Path;

/**
 * Todos os diretórios do launcher. Peppa Mode e George Mode usam a mesma raiz,
 * então perfis, contas e instalações são compartilhados.
 */
public final class Dirs {
    public final Path root;

    public Dirs(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    public static Path defaultRoot() {
        String env = System.getenv("PEPPA_HOME");
        if (env != null && !env.isBlank()) return Path.of(env);
        String home = System.getProperty("user.home");
        return switch (OS.KIND) {
            case WINDOWS -> Path.of(System.getenv().getOrDefault("APPDATA", home), ".peppaclient");
            case MAC -> Path.of(home, "Library", "Application Support", "PeppaClient");
            case LINUX -> Path.of(home, ".peppaclient");
        };
    }

    public Path config() { return root.resolve("config.json"); }
    public Path libraries() { return root.resolve("libraries"); }
    public Path versions() { return root.resolve("versions"); }
    public Path version(String id) { return versions().resolve(id); }
    public Path versionJson(String id) { return version(id).resolve(id + ".json"); }
    public Path assets() { return root.resolve("assets"); }
    public Path logs() { return root.resolve("logs"); }
    public Path instances() { return root.resolve("instances"); }
}
