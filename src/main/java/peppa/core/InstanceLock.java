package peppa.core;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.concurrent.Executors;

/**
 * Só um Peppa Client aberto por pasta de dados. Dois abertos ao mesmo tempo guardam o config.json
 * um por cima do outro, e o que tem a cópia mais velha apaga o que o outro salvou.
 * <p>
 * Se a pessoa abrir de novo, o segundo não mostra aviso nenhum: pede para o que já está aberto vir para
 * a frente (por um endereço só deste PC, em 127.0.0.1) e fecha sozinho, como os apps normais.
 */
public final class InstanceLock {
    private static FileChannel channel;
    private static FileLock lock;
    private static HttpServer focusServer;

    private InstanceLock() {}

    /** @return true se conseguiu a trava (nenhum outro launcher aberto nesta pasta) */
    public static synchronized boolean acquire(Dirs dirs) {
        if (lock != null) return true;
        try {
            Files.createDirectories(dirs.root);
            channel = FileChannel.open(dirs.root.resolve(".peppa.lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            lock = channel.tryLock();
            if (lock == null) {
                channel.close();
                channel = null;
                return false;
            }
            return true;
        } catch (OverlappingFileLockException e) {
            return false;
        } catch (IOException e) {
            return true; // sem como travar (pasta só leitura?): não impede de abrir
        }
    }

    /**
     * O launcher aberto fica ouvindo "venha para a frente". A porta fica anotada num arquivo da pasta de dados
     * (cada pasta tem o seu launcher, então duas pastas diferentes não se misturam).
     */
    public static synchronized void listenForFocus(Dirs dirs, Runnable bringToFront) {
        if (focusServer != null) return;
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            s.createContext("/focus", ex -> {
                ex.sendResponseHeaders(204, -1);
                ex.close();
                bringToFront.run();
            });
            s.setExecutor(Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "peppa-focus");
                t.setDaemon(true);
                return t;
            }));
            s.start();
            focusServer = s;
            Files.writeString(dirs.root.resolve(".peppa.port"), String.valueOf(s.getAddress().getPort()),
                    StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // sem isso, abrir de novo só não traz a janela para a frente
        }
    }

    /** Pede para o launcher que já está aberto vir para a frente. @return true se ele respondeu */
    public static boolean focusRunning(Dirs dirs) {
        try {
            String port = Files.readString(dirs.root.resolve(".peppa.port"), StandardCharsets.UTF_8).trim();
            HttpRequest r = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + Integer.parseInt(port) + "/focus"))
                    .timeout(Duration.ofSeconds(3)).GET().build();
            int code = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()
                    .send(r, HttpResponse.BodyHandlers.discarding()).statusCode();
            return code == 204;
        } catch (Exception e) {
            return false;
        }
    }
}
