package peppa.core;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Página local (só neste PC, em 127.0.0.1) para onde o link do e-mail da conta APSO volta.
 * O Supabase põe os tokens depois do "#" do endereço, que o navegador não manda para servidor nenhum:
 * a página lê esse pedaço com JavaScript e entrega para o launcher, que entra sozinho.
 */
public final class AuthCallback {
    public static final int PORT = 47878;
    public static final String URL = "http://127.0.0.1:" + PORT + "/apso";

    private static HttpServer server;
    private static Consumer<Map<String, String>> listener;

    private AuthCallback() {}

    /** Começa a esperar o clique no link (ou troca quem recebe, se já estava esperando). */
    public static boolean listen(Consumer<Map<String, String>> onResult) {
        return listen(PORT, onResult);
    }

    /** port: só os testes usam outra porta (a de verdade precisa estar liberada no Supabase). */
    static synchronized boolean listen(int port, Consumer<Map<String, String>> onResult) {
        listener = onResult;
        if (server != null) return true;
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
            s.createContext("/apso", ex -> {
                String path = ex.getRequestURI().getPath();
                if ("POST".equals(ex.getRequestMethod()) && path.endsWith("/done")) {
                    String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                    reply(ex, 204, "text/plain", "");
                    Consumer<Map<String, String>> l;
                    synchronized (AuthCallback.class) {
                        l = listener;
                    }
                    if (l != null) l.accept(parse(body));
                    return;
                }
                reply(ex, 200, "text/html; charset=utf-8", page());
            });
            s.setExecutor(Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "peppa-auth-callback");
                t.setDaemon(true);
                return t;
            }));
            s.start();
            server = s;
            return true;
        } catch (IOException e) {
            return false; // porta ocupada: a pessoa entra pelo botão "Entrar" depois de confirmar
        }
    }

    private static void reply(com.sun.net.httpserver.HttpExchange ex, int code, String type, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(code, code == 204 ? -1 : b.length);
        if (code != 204) {
            try (OutputStream os = ex.getResponseBody()) {
                os.write(b);
            }
        } else {
            ex.close();
        }
    }

    /** "a=1&b=2" (o pedaço depois do # ou do ?) → mapa. */
    static Map<String, String> parse(String s) {
        Map<String, String> m = new HashMap<>();
        if (s == null) return m;
        String x = s.startsWith("#") || s.startsWith("?") ? s.substring(1) : s;
        for (String part : x.split("&")) {
            int i = part.indexOf('=');
            if (i <= 0) continue;
            m.put(URLDecoder.decode(part.substring(0, i), StandardCharsets.UTF_8),
                    URLDecoder.decode(part.substring(i + 1), StandardCharsets.UTF_8));
        }
        return m;
    }

    /** Página simples nas cores do Peppa, nos idiomas do launcher. */
    private static String page() {
        String ok = esc(I18n.t("apso.page.ok"));
        String okRecovery = esc(I18n.t("apso.page.okRecovery"));
        String fail = esc(I18n.t("apso.page.fail"));
        return "<!doctype html><html><head><meta charset=utf-8><title>Peppa Client</title>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#1a0f22;"
                + "color:#f4ecff;font-family:Segoe UI,system-ui,sans-serif}"
                + ".c{background:#2a1838;border:2px solid #7f47ff;border-radius:18px;padding:36px 44px;max-width:460px;"
                + "text-align:center}h1{margin:0 0 10px;color:#ff1654;font-size:26px}p{color:#c9b8e0;line-height:1.5}</style>"
                + "</head><body><div class=c><h1>Peppa Client</h1><p id=m>…</p></div><script>"
                + "var h=location.hash.substring(1)||location.search.substring(1);"
                + "var q=new URLSearchParams(h);var m=document.getElementById('m');"
                + "if(q.get('error_description')||!q.get('access_token')){m.textContent='" + fail + "'+(q.get('error_description')?' ('+q.get('error_description')+')':'');}"
                + "else{fetch('/apso/done',{method:'POST',body:h}).then(function(){"
                + "m.textContent=q.get('type')==='recovery'?'" + okRecovery + "':'" + ok + "';"
                + "history.replaceState(null,'','/apso');});}"
                + "</script></body></html>";
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("<", "&lt;");
    }
}
