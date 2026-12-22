package peppa.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Downloads com retomada: o arquivo é baixado como ".part", continua de onde parou
 * (cabeçalho Range) e só vira o arquivo final depois de conferir o SHA-1.
 */
public final class Downloader {
    public static final String USER_AGENT = "PeppaClient/" + AppInfo.VERSION;
    private static final int ATTEMPTS = 4;

    public record Task(String url, Path target, String sha1, long size, List<String> fallbacks, boolean optional) {
        public Task(String url, Path target, String sha1, long size) {
            this(url, target, sha1, size, List.of(), false);
        }
    }

    public static final class HttpStatusException extends IOException {
        public final int code;

        HttpStatusException(int code, String url) {
            super("HTTP " + code + " em " + url);
            this.code = code;
        }
    }

    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public String fetchString(String url) throws IOException {
        try {
            HttpResponse<String> r = http.send(request(url).build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) throw new HttpStatusException(r.statusCode(), url);
            return r.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Download interrompido", e);
        }
    }

    /** Arquivo já está ok? Confere tamanho quando conhecido, senão SHA-1, senão só existência. */
    public static boolean isValid(Path target, String sha1, long size) throws IOException {
        if (!Files.isRegularFile(target)) return false;
        if (size > 0) return Files.size(target) == size;
        if (sha1 != null) return sha1.equalsIgnoreCase(sha1(target));
        return Files.size(target) > 0;
    }

    public void download(Task t) throws IOException {
        if (isValid(t.target(), t.sha1(), t.size())) return;
        List<String> urls = new ArrayList<>();
        urls.add(t.url());
        urls.addAll(t.fallbacks());
        IOException last = null;
        for (String url : urls) {
            try {
                downloadOne(url, t.target(), t.sha1());
                return;
            } catch (HttpStatusException e) {
                last = e;
                if (e.code != 404 && e.code != 403) throw e;
            }
        }
        throw last;
    }

    private void downloadOne(String url, Path target, String sha1) throws IOException {
        Files.createDirectories(target.getParent());
        Path part = target.resolveSibling(target.getFileName() + ".part");
        IOException last = null;
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            try {
                long have = Files.exists(part) ? Files.size(part) : 0;
                HttpRequest.Builder rb = request(url);
                if (have > 0) rb.header("Range", "bytes=" + have + "-");
                HttpResponse<InputStream> r = http.send(rb.build(), HttpResponse.BodyHandlers.ofInputStream());
                int sc = r.statusCode();
                if (sc == 416) { // pedimos além do fim: recomeça do zero
                    r.body().close();
                    Files.deleteIfExists(part);
                    continue;
                }
                if (sc != 200 && sc != 206) {
                    r.body().close();
                    throw new HttpStatusException(sc, url);
                }
                boolean append = sc == 206 && have > 0;
                StandardOpenOption[] opts = append
                        ? new StandardOpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.APPEND}
                        : new StandardOpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE};
                try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(part, opts)) {
                    in.transferTo(out);
                }
                if (sha1 != null && !sha1.equalsIgnoreCase(sha1(part))) {
                    Files.deleteIfExists(part);
                    throw new IOException("SHA-1 não confere: " + url);
                }
                Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (HttpStatusException e) {
                throw e;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Download interrompido", e);
            } catch (IOException e) {
                last = e; // conexão caiu: tenta de novo, retomando o .part
                sleep(attempt * 750L);
            }
        }
        throw last != null ? last : new IOException("Falha ao baixar " + url);
    }

    /** Baixa em paralelo. Falhas de tarefas opcionais viram aviso; as demais viram erro no fim. */
    public void downloadAll(List<Task> tasks, Progress progress, String stage) throws IOException {
        List<Task> pending = new ArrayList<>();
        for (Task t : tasks) if (!isValid(t.target(), t.sha1(), t.size())) pending.add(t);
        if (pending.isEmpty()) return;
        int n = pending.size();
        AtomicInteger done = new AtomicInteger();
        List<String> errors = Collections.synchronizedList(new ArrayList<>());
        var firstError = new java.util.concurrent.atomic.AtomicReference<Exception>();
        ExecutorService ex = Executors.newFixedThreadPool(Math.min(12, n));
        progress.update(stage + " (0/" + n + ")", 0);
        for (Task t : pending) {
            ex.submit(() -> {
                try {
                    download(t);
                } catch (Exception e) {
                    if (t.optional()) progress.log("[aviso] opcional não baixado: " + t.url() + " — " + e.getMessage());
                    else {
                        firstError.compareAndSet(null, e);
                        errors.add(t.url() + " — " + e.getMessage());
                    }
                }
                int d = done.incrementAndGet();
                progress.update(stage + " (" + d + "/" + n + ")", d / (double) n);
            });
        }
        ex.shutdown();
        try {
            if (!ex.awaitTermination(2, TimeUnit.HOURS)) throw new IOException("Tempo esgotado nos downloads");
        } catch (InterruptedException e) {
            ex.shutdownNow();
            Thread.currentThread().interrupt();
            throw new IOException("Downloads interrompidos", e);
        }
        if (!errors.isEmpty()) {
            StringBuilder sb = new StringBuilder(errors.size() + " download(s) falharam:");
            errors.stream().limit(10).forEach(e -> sb.append("\n  ").append(e));
            throw new IOException(sb.toString(), firstError.get());
        }
    }

    private static HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(3))
                .header("User-Agent", USER_AGENT);
    }

    public static String sha1(Path p) throws IOException {
        try (InputStream in = Files.newInputStream(p)) {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0) md.update(buf, 0, r);
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
