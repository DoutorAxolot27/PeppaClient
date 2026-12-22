package peppa.core;

import com.google.gson.JsonParseException;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipException;

/** Troca erros técnicos por uma frase que diz o que aconteceu e o que fazer. O detalhe técnico fica no log. */
public final class Friendly {
    private static final Pattern HTTP = Pattern.compile("(?:HTTP|respondeu) (\\d{3})");

    private Friendly() {}

    public static String text(Throwable error) {
        // 1º: sem internet explica qualquer outra coisa ("instalador não encontrado" porque a rede caiu)
        for (Throwable e : chain(error)) {
            String key = key(e);
            if ("err.offline".equals(key) || "err.timeout".equals(key)) return I18n.t(key);
        }
        // 2º: a nossa mensagem específica ("esta conta não tem o Minecraft") vale mais que o "HTTP 404" que a causou
        for (Throwable e : chain(error)) {
            String key = key(e);
            if (key != null) return I18n.t(key);
            if (ours(e)) return Privacy.clean(e.getMessage());
        }
        return I18n.t("err.unexpected");
    }

    private static List<Throwable> chain(Throwable error) {
        List<Throwable> out = new ArrayList<>();
        for (Throwable e = error; e != null && out.size() < 8; e = e.getCause()) out.add(e);
        return out;
    }

    /** Mensagem escrita pelo launcher para a pessoa ler? As do Java são técnicas e em inglês. */
    private static boolean ours(Throwable e) {
        if (e.getMessage() == null || e.getMessage().isBlank()) return false;
        if (e instanceof ApsoCloud.CloudException) return true;
        if (e.getClass() != IOException.class && e.getClass() != IllegalStateException.class) return false;
        // new IOException(causa) repete o nome da classe da causa: não serve para mostrar
        if (e.getCause() != null && e.getMessage().equals(e.getCause().toString())) return false;
        StackTraceElement[] at = e.getStackTrace();
        if (at.length == 0 || !at[0].getClassName().startsWith("peppa.")) return false;
        // a lista de downloads que falharam é uma lista de links: a causa explica melhor
        return !(e.getCause() != null && at[0].getClassName().equals(Downloader.class.getName()));
    }

    /** Chave da explicação, ou null se este erro não é um dos conhecidos. */
    static String key(Throwable e) {
        if (e instanceof OutOfMemoryError) return "err.memory";
        if (e instanceof ApsoCloud.CloudException) return null; // já vem explicada
        if (e instanceof Downloader.HttpStatusException h) return http(h.code);
        if (e instanceof MicrosoftAuth.HttpError h) return http(h.code);
        // ConnectTimeout é HttpTimeout: nos dois casos a internet está lenta ou caiu
        if (e instanceof HttpTimeoutException || e instanceof java.net.SocketTimeoutException) return "err.timeout";
        if (e instanceof UnknownHostException || e instanceof ConnectException || e instanceof NoRouteToHostException
                || e instanceof UnresolvedAddressException || e instanceof SocketException) return "err.offline";
        if (e instanceof NoSuchFileException) return "err.missing";
        if (e instanceof ZipException || e instanceof JsonParseException) return "err.corrupt";
        String m = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
        if (m.contains("no space left") || m.contains("not enough space") || m.contains("espaço suficiente")
                || m.contains("espaço insuficiente")) return "err.diskFull";
        if (e instanceof AccessDeniedException) return "err.denied";
        if (e instanceof FileSystemException) {
            return m.contains("being used") || m.contains("sendo usado") ? "err.inUse" : "err.denied";
        }
        if (m.contains("createprocess error")) return "err.java";
        if (m.contains("sha-1 não confere")) return "err.corrupt";
        if (m.contains("connection reset") || m.contains("received no bytes") || m.contains("goaway")
                || m.contains("eof reached") || m.startsWith("closed") || m.contains("sem internet")) return "err.offline";
        if (m.contains("timed out")) return "err.timeout";
        Matcher h = HTTP.matcher(e.getMessage() == null ? "" : e.getMessage());
        return h.find() ? http(Integer.parseInt(h.group(1))) : null;
    }

    private static String http(int code) {
        if (code == 404 || code == 410) return "err.notFound";
        if (code == 401 || code == 403) return "err.blocked";
        if (code == 429) return "err.busy";
        if (code >= 500) return "err.server";
        return "err.unexpected";
    }
}
