package peppa.core;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** O link do e-mail volta para a página local, que entrega os tokens para o launcher. */
class AuthCallbackTest {
    @Test
    void pageReceivesTheLinkAndHandsItOver() throws Exception {
        CompletableFuture<Map<String, String>> got = new CompletableFuture<>();
        int port;
        try (var probe = new java.net.ServerSocket(0)) {
            port = probe.getLocalPort(); // porta livre: a 47878 pode estar com o launcher aberto
        }
        assertTrue(AuthCallback.listen(port, got::complete));
        String url = "http://127.0.0.1:" + port + "/apso";
        HttpClient http = HttpClient.newHttpClient();
        HttpResponse<String> page = http.send(HttpRequest.newBuilder(URI.create(url)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, page.statusCode());
        assertTrue(page.body().contains("location.hash"));
        // o que o JavaScript da página manda depois de ler o pedaço depois do #
        http.send(HttpRequest.newBuilder(URI.create(url + "/done"))
                .POST(HttpRequest.BodyPublishers.ofString("access_token=abc&refresh_token=def&expires_in=3600&type=recovery"))
                .build(), HttpResponse.BodyHandlers.discarding());
        Map<String, String> m = got.get(5, TimeUnit.SECONDS);
        assertEquals("abc", m.get("access_token"));
        assertEquals("recovery", m.get("type"));
    }
}
