package peppa.core;

/** Lê a saída do jogo e, se ele fechar com erro, diz o motivo mais provável. */
public final class CrashReason {
    private String key;
    private int rank;

    /** Chamado a cada linha do jogo (de uma thread só). Vale o motivo mais específico que aparecer. */
    public synchronized void accept(String line) {
        if (line == null || line.contains("[CHAT]")) return;
        if (line.contains("Could not reserve enough space") || line.contains("insufficient memory for the Java Runtime")
                || line.contains("Native memory allocation")) set("crash.memHigh", 5);
        else if (line.contains("java.lang.OutOfMemoryError")) set("crash.memory", 4);
        else if (line.contains("UnsupportedClassVersionError") || line.contains("Unrecognized VM option")
                || line.contains("Could not create the Java Virtual Machine")
                || line.contains("Could not find or load main class")) set("crash.java", 3);
        else if (GameLauncher.isModLoadingError(line) || line.contains("DuplicateModsFoundException")
                || line.contains("MissingModsException") || line.contains("MixinApplyError")
                || line.contains("Could not execute entrypoint")) set("crash.mods", 2);
        else if (line.contains("Pixel format not accelerated") || line.contains("GLFW error 65542")
                || line.contains("does not appear to support OpenGL") || line.contains("EXCEPTION_ACCESS_VIOLATION"))
            set("crash.video", 1);
    }

    private void set(String k, int r) {
        if (r > rank) {
            rank = r;
            key = k;
        }
    }

    public synchronized String text(int exitCode) {
        return key != null ? I18n.t(key) : I18n.t("crash.generic", String.valueOf(exitCode));
    }
}
