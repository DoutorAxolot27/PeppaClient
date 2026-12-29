package peppa.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Atualização em 1 clique: baixa o instalador da Release oficial, confere o SHA-256 e abre ele por cima da
 * instalação atual. O instalador fecha o launcher, troca os arquivos e abre a versão nova.
 * Só vale para quem usou o instalador; no .zip o botão abre a página da versão.
 */
public final class Updater {
    static final String DOWNLOADS = "https://github.com/" + AppInfo.REPO + "/releases/download/";

    /** Instalador (setup.exe) de uma Release. */
    public record Setup(String name, String url, long size, String sha256) {
        /** Só o instalador do nosso repositório, com tamanho e SHA-256 conhecidos. */
        public boolean trusted() {
            return name != null && name.matches("PeppaClient_[0-9.]+_x64-setup\\.exe")
                    && url != null && url.startsWith(DOWNLOADS)
                    && size > 0 && sha256 != null && sha256.matches("[0-9a-fA-F]{64}");
        }
    }

    private Updater() {}

    /** Pasta onde o launcher foi instalado; null se veio do .zip, do código, ou se não dá para escrever nela. */
    public static Path installDir() {
        return OS.KIND == OS.Kind.WINDOWS ? installDir(System.getProperty("jpackage.app-path")) : null;
    }

    static Path installDir(String exe) {
        if (exe == null || exe.isBlank()) return null;
        Path dir = Path.of(exe).toAbsolutePath().getParent();
        if (dir == null || !Files.isRegularFile(dir.resolve("unins000.exe"))) return null;
        try {
            Files.delete(Files.createTempFile(dir, "peppa", ".tmp"));
            return dir;
        } catch (IOException e) {
            return null;
        }
    }

    private static Path folder(Dirs dirs) {
        return dirs.root.resolve("updates");
    }

    /** Baixa o instalador e confere. Se não bater com o publicado, apaga e avisa. */
    public static Path download(Downloader downloader, Dirs dirs, Setup s, String stage, Progress pr) throws IOException {
        if (!s.trusted()) throw new IOException("Instalador sem verificação: " + s.url());
        Path target = folder(dirs).resolve(s.name());
        Path part = target.resolveSibling(s.name() + ".part");
        Thread watch = new Thread(() -> {
            try {
                while (true) {
                    if (Files.exists(part)) pr.update(stage, Math.min(0.99, Files.size(part) / (double) s.size()));
                    Thread.sleep(200);
                }
            } catch (InterruptedException | IOException ignored) {
                // terminou
            }
        }, "peppa-update-progress");
        watch.setDaemon(true);
        pr.update(stage, 0);
        watch.start();
        try {
            downloader.download(new Downloader.Task(s.url(), target, null, s.size()));
        } finally {
            watch.interrupt();
        }
        verify(target, s);
        return target;
    }

    /** Arquivo diferente do publicado (incompleto ou adulterado) é apagado e nunca aberto. */
    static void verify(Path file, Setup s) throws IOException {
        if (Files.size(file) == s.size() && s.sha256().equalsIgnoreCase(sha256(file))) return;
        Files.deleteIfExists(file);
        throw new IOException("SHA-256 do instalador não confere: " + s.name());
    }

    /** Comando do instalador: sem perguntas, na mesma pasta, abrindo o launcher de novo no fim. */
    static List<String> command(Path setup, Path installDir, Path home) {
        List<String> cmd = new ArrayList<>(List.of(setup.toString(), "/SILENT", "/NORESTART",
                "/DIR=" + installDir, "/RELAUNCH=1"));
        if (home != null) cmd.add("/PEPPAHOME=" + home);
        return cmd;
    }

    public static void launch(Path setup, Path installDir, Dirs dirs) throws IOException {
        Path home = dirs.root.equals(new Dirs(Dirs.defaultRoot()).root) ? null : dirs.root;
        new ProcessBuilder(command(setup, installDir, home))
                .directory(setup.getParent().toFile())
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    /** Apaga instaladores que já foram usados (o que ainda estiver aberto fica para a próxima vez). */
    public static void clean(Dirs dirs) {
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder(dirs), "PeppaClient_*")) {
            for (Path f : files) {
                try {
                    Files.deleteIfExists(f);
                } catch (IOException ignored) {
                }
            }
        } catch (IOException ignored) {
            // nunca atualizou por aqui
        }
    }

    static String sha256(Path p) throws IOException {
        try (InputStream in = Files.newInputStream(p)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0) md.update(buf, 0, r);
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
