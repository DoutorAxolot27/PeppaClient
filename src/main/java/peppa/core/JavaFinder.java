package peppa.core;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Descobre instalações de Java e escolhe a certa para cada versão do jogo. */
public final class JavaFinder {

    public record JavaInstall(Path executable, int major, String version, boolean is64) {
        @Override
        public String toString() {
            return "Java " + major + " (" + version + (is64 ? "" : ", 32 bits") + ") — " + executable;
        }
    }

    private JavaFinder() {}

    public static List<JavaInstall> discover(Dirs dirs) {
        List<Path> homes = new ArrayList<>();
        String javaHome = System.getenv("JAVA_HOME");
        if (javaHome != null && !javaHome.isBlank()) homes.add(Path.of(javaHome));
        homes.add(Path.of(System.getProperty("java.home")));
        if (dirs != null) children(dirs.root.resolve("runtime"), homes);
        String home = System.getProperty("user.home");
        children(Path.of(home, ".jdks"), homes);
        switch (OS.KIND) {
            case WINDOWS -> {
                for (String pf : new String[]{System.getenv("ProgramFiles"), System.getenv("ProgramFiles(x86)")}) {
                    if (pf == null) continue;
                    for (String vendor : new String[]{"Java", "Eclipse Adoptium", "Eclipse Foundation", "Zulu",
                            "Microsoft", "BellSoft", "Amazon Corretto", "Semeru", "AdoptOpenJDK"}) {
                        children(Path.of(pf, vendor), homes);
                    }
                }
            }
            case MAC -> {
                for (Path p : list(Path.of("/Library/Java/JavaVirtualMachines"))) homes.add(p.resolve("Contents/Home"));
                for (Path p : list(Path.of(home, "Library/Java/JavaVirtualMachines"))) homes.add(p.resolve("Contents/Home"));
            }
            case LINUX -> {
                children(Path.of("/usr/lib/jvm"), homes);
                children(Path.of("/usr/java"), homes);
                children(Path.of("/opt/java"), homes);
            }
        }
        Map<Path, JavaInstall> found = new LinkedHashMap<>();
        for (Path h : homes) {
            inspectHome(h).ifPresent(j -> {
                try {
                    found.putIfAbsent(j.executable().toRealPath(), j);
                } catch (IOException e) {
                    found.putIfAbsent(j.executable(), j);
                }
            });
        }
        List<JavaInstall> out = new ArrayList<>(found.values());
        out.sort(Comparator.comparingInt(JavaInstall::major).thenComparing(j -> !j.is64()));
        return out;
    }

    /**
     * Java mais adequado: mesma versão principal (64 bits primeiro); para 16+ aceita a mais próxima acima
     * (a 1.17 pede Java 16, que quase ninguém tem, e roda bem no 17). O Java 8 continua exato: o Forge antigo
     * não abre em Java mais novo.
     */
    public static Optional<JavaInstall> pick(List<JavaInstall> all, int required) {
        Comparator<JavaInstall> pref = Comparator.comparing((JavaInstall j) -> !j.is64() && OS.is64Bit())
                .thenComparingInt(JavaInstall::major);
        Optional<JavaInstall> exact = all.stream().filter(j -> j.major() == required).min(pref);
        if (exact.isPresent() || required < 16) return exact;
        return all.stream().filter(j -> j.major() > required).min(pref);
    }

    /**
     * Estimativa do Java exigido só pelo número da versão, para mostrar antes de baixar o JSON.
     * No lançamento vale o campo javaVersion do JSON da versão.
     */
    public static int guessRequired(String mc) {
        if (Profile.LATEST.equalsIgnoreCase(mc)) return 25;
        try {
            String[] p = mc.split("\\.");
            if (!"1".equals(p[0])) return 25; // numeração nova (26.1, 26.4...) pede Java 25
            int minor = Integer.parseInt(p[1]);
            int patch = p.length > 2 ? Integer.parseInt(p[2]) : 0;
            if (minor < 17) return 8;
            if (minor == 17) return 16;
            if (minor < 20 || (minor == 20 && patch < 5)) return 17;
            return 21;
        } catch (RuntimeException e) {
            return 17;
        }
    }

    /** Aceita tanto o executável (bin/java.exe) quanto a pasta raiz do Java. */
    public static Optional<JavaInstall> inspect(Path exeOrHome) {
        if (Files.isRegularFile(exeOrHome)) {
            Path bin = exeOrHome.getParent();
            return bin == null || bin.getParent() == null ? Optional.empty() : inspectHome(bin.getParent());
        }
        return inspectHome(exeOrHome);
    }

    private static Optional<JavaInstall> inspectHome(Path home) {
        Path exe = home.resolve("bin").resolve(OS.javaExecutable());
        if (!Files.isRegularFile(exe)) return Optional.empty();
        String version = null;
        String arch = null;
        Path release = home.resolve("release");
        if (Files.isRegularFile(release)) {
            try {
                for (String line : Files.readAllLines(release)) {
                    if (line.startsWith("JAVA_VERSION=")) version = unquote(line.substring(13));
                    else if (line.startsWith("OS_ARCH=")) arch = unquote(line.substring(8));
                }
            } catch (IOException ignored) {
            }
        }
        if (version == null) version = guessFromName(home.getFileName() == null ? "" : home.getFileName().toString());
        if (version == null) return Optional.empty();
        int major = major(version);
        if (major <= 0) return Optional.empty();
        boolean is64 = arch == null ? !home.toString().contains("(x86)") : arch.contains("64");
        return Optional.of(new JavaInstall(exe, major, version, is64));
    }

    static int major(String v) {
        try {
            String[] p = v.split("[._+-]");
            int first = Integer.parseInt(p[0]);
            return first == 1 && p.length > 1 ? Integer.parseInt(p[1]) : first;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String guessFromName(String name) {
        var m = java.util.regex.Pattern.compile("(?:jdk|jre|java)[-_]?(1\\.\\d+|\\d+)").matcher(name.toLowerCase());
        return m.find() ? m.group(1) : null;
    }

    private static String unquote(String s) {
        return s.replace("\"", "").trim();
    }

    private static void children(Path dir, List<Path> into) {
        into.addAll(list(dir));
    }

    private static List<Path> list(Path dir) {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) if (Files.isDirectory(p)) out.add(p);
        } catch (IOException ignored) {
        }
        return out;
    }
}
