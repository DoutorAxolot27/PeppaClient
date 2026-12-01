package peppa.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

/**
 * Lista de servidores e texturas iguais em todas as versões (como nos clients grandes):
 * <ul>
 *   <li>servers.dat e optionsof.txt (OptiFine) ficam em shared/: são copiados para a versão antes de abrir e volta para shared/ quando o jogo
 *   fecha (se o jogador mexeu na lista);</li>
 *   <li>a pasta resourcepacks/ de cada versão vira um atalho (junção) para shared/resourcepacks.</li>
 * </ul>
 * Modpacks (importados ou "Meu modpack") ficam de fora: as texturas deles fazem parte do pack.
 */
public final class SharedData {
    private SharedData() {}

    public static boolean applies(Profile p) {
        return p != null && p.source == null;
    }

    public static Path dir(Dirs dirs) {
        return dirs.root.resolve("shared");
    }

    /** Arquivos iguais em todas as versões: lista de servidores e configurações do OptiFine. */
    static final java.util.List<String> FILES = java.util.List.of("servers.dat", "optionsof.txt");

    /** Antes de abrir: põe os arquivos compartilhados e liga a pasta de texturas compartilhadas. */
    public static void prepare(Profile p, Path gameDir, Dirs dirs, Progress pr) {
        if (!applies(p)) return;
        Path shared = dir(dirs);
        for (String name : FILES) {
            try {
                Files.createDirectories(shared);
                Path sharedFile = shared.resolve(name);
                Path local = gameDir.resolve(name);
                if (Files.exists(sharedFile)) {
                    Files.copy(sharedFile, local, StandardCopyOption.REPLACE_EXISTING);
                } else if (Files.exists(local)) {
                    Files.copy(local, sharedFile); // primeira vez: o desta versão vira o de todas
                }
            } catch (IOException e) {
                pr.log("[aviso] " + name + " compartilhado: " + e.getMessage());
            }
        }
        try {
            linkResourcePacks(gameDir, shared.resolve("resourcepacks"), pr);
        } catch (IOException e) {
            pr.log("[aviso] texturas compartilhadas: " + e.getMessage());
        }
    }

    /** Depois que o jogo fecha: o que mudou (servidores, configurações do OptiFine) vale para todas as versões. */
    public static void finish(Profile p, Path gameDir, Dirs dirs, long startedAt) {
        if (!applies(p)) return;
        for (String name : FILES) {
            try {
                Path local = gameDir.resolve(name);
                if (Files.exists(local) && Files.getLastModifiedTime(local).toMillis() >= startedAt) {
                    Files.createDirectories(dir(dirs));
                    Files.copy(local, dir(dirs).resolve(name), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ignored) {
                // na próxima vez tenta de novo
            }
        }
    }

    /** resourcepacks/ da versão vira atalho para a pasta compartilhada. As texturas que já estavam lá vão junto. */
    static void linkResourcePacks(Path gameDir, Path shared, Progress pr) throws IOException {
        Files.createDirectories(shared);
        Path local = gameDir.resolve("resourcepacks");
        if (Files.exists(local) && sameDir(local, shared)) return; // já ligado
        if (Files.exists(local, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isDirectory(local)) {
                try (Stream<Path> s = Files.list(local)) {
                    for (Path f : s.toList()) {
                        Path to = free(shared, f.getFileName().toString());
                        Files.move(f, to);
                    }
                }
            }
            Files.delete(local);
        }
        link(local, shared);
        pr.log("Texturas compartilhadas: " + local + " -> " + shared);
    }

    private static boolean sameDir(Path a, Path b) {
        try {
            return a.toRealPath().equals(b.toRealPath());
        } catch (IOException e) {
            return false;
        }
    }

    private static Path free(Path dir, String name) {
        Path p = dir.resolve(name);
        if (!Files.exists(p)) return p;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 2; ; i++) {
            p = dir.resolve(base + " (" + i + ")" + ext);
            if (!Files.exists(p)) return p;
        }
    }

    /** No Windows uma junção (não precisa de administrador); nos outros sistemas, link simbólico. */
    private static void link(Path link, Path target) throws IOException {
        if (OS.KIND == OS.Kind.WINDOWS) {
            Process proc = new ProcessBuilder(List.of("cmd", "/c", "mklink", "/J", link.toString(), target.toString()))
                    .redirectErrorStream(true).start();
            String out = new String(proc.getInputStream().readAllBytes());
            try {
                if (proc.waitFor() != 0) throw new IOException("mklink falhou: " + out.trim());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrompido", e);
            }
        } else {
            Files.createSymbolicLink(link, target);
        }
    }
}
