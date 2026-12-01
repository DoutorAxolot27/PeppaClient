package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/**
 * Login Microsoft para contas originais, pelo fluxo "device code":
 * o usuário abre microsoft.com/link, digita o código e o launcher recebe os tokens.
 *
 * <p>Cadeia: Microsoft (OAuth) → Xbox Live → XSTS → Minecraft Services → perfil do jogo.</p>
 *
 * <p>Requer um app registrado no Azure (Entra ID) como "cliente público" com
 * "Allow public client flows" ligado, e a aprovação da Mojang para esse app usar a API do
 * Minecraft (formulário em aka.ms/mce-reviewappid). Sem aprovação o passo login_with_xbox retorna 403.</p>
 */
public final class MicrosoftAuth {
    private static final String MS = "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
    private static final String SCOPE = "XboxLive.signin offline_access";

    public record DeviceCode(String userCode, String verificationUri, String deviceCode, int interval, int expiresIn,
                             String message) {}

    private final String clientId;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

    public MicrosoftAuth(String clientId) {
        if (clientId == null || clientId.isBlank()) {
            throw new IllegalStateException("Configure o ID do app do Azure (msaClientId) para usar o login Microsoft.");
        }
        this.clientId = clientId.trim();
    }

    public DeviceCode start() throws IOException {
        JsonObject r = form(MS + "devicecode", Map.of("client_id", clientId, "scope", SCOPE));
        return new DeviceCode(Json.str(r, "user_code"), Json.str(r, "verification_uri"), Json.str(r, "device_code"),
                (int) Json.num(r, "interval", 5), (int) Json.num(r, "expires_in", 900), Json.str(r, "message"));
    }

    /** Espera o usuário confirmar no navegador. cancelled() = true interrompe. */
    public Account waitForLogin(DeviceCode dc, BooleanSupplier cancelled, Progress pr) throws IOException {
        long deadline = System.currentTimeMillis() + dc.expiresIn() * 1000L;
        int interval = Math.max(dc.interval(), 2);
        while (System.currentTimeMillis() < deadline) {
            if (cancelled.getAsBoolean()) throw new IOException("Login cancelado");
            sleep(interval * 1000L);
            JsonObject r = formRaw(MS + "token", Map.of(
                    "grant_type", "urn:ietf:params:oauth:grant-type:device_code",
                    "client_id", clientId,
                    "device_code", dc.deviceCode()));
            String err = Json.str(r, "error");
            if (err == null) {
                Account a = new Account();
                a.type = "msa";
                completeChain(a, r, pr);
                return a;
            }
            switch (err) {
                case "authorization_pending" -> { }
                case "slow_down" -> interval += 5;
                case "authorization_declined" -> throw new IOException("Login recusado na página da Microsoft");
                case "expired_token" -> throw new IOException("O código expirou. Tente de novo.");
                default -> throw new IOException("Microsoft: " + err + " — " + Json.str(r, "error_description"));
            }
        }
        throw new IOException("O código expirou. Tente de novo.");
    }

    /** Garante um token do Minecraft válido, renovando com o refresh token se faltar menos de 5 minutos. */
    public void ensureFresh(Account a, Progress pr) throws IOException {
        if (a.accessToken != null && a.accessExpiresAt - 300 > System.currentTimeMillis() / 1000) return;
        if (a.refreshToken == null) throw new IOException("Conta Microsoft sem sessão salva. Faça login de novo.");
        pr.update(I18n.t("progress.msaRefresh", a.username), -1);
        JsonObject r = formRaw(MS + "token", Map.of(
                "grant_type", "refresh_token",
                "client_id", clientId,
                "refresh_token", a.refreshToken,
                "scope", SCOPE));
        if (Json.str(r, "error") != null) {
            throw new IOException("Sessão Microsoft expirou (" + Json.str(r, "error") + "). Faça login de novo.");
        }
        completeChain(a, r, pr);
    }

    private void completeChain(Account a, JsonObject msToken, Progress pr) throws IOException {
        a.refreshToken = Json.str(msToken, "refresh_token") != null ? Json.str(msToken, "refresh_token") : a.refreshToken;
        String msAccess = Json.str(msToken, "access_token");

        pr.update(I18n.t("progress.xbox"), -1);
        JsonObject xblReq = new JsonObject();
        JsonObject props = new JsonObject();
        props.addProperty("AuthMethod", "RPS");
        props.addProperty("SiteName", "user.auth.xboxlive.com");
        props.addProperty("RpsTicket", "d=" + msAccess);
        xblReq.add("Properties", props);
        xblReq.addProperty("RelyingParty", "http://auth.xboxlive.com");
        xblReq.addProperty("TokenType", "JWT");
        JsonObject xbl = json("https://user.auth.xboxlive.com/user/authenticate", xblReq, null);
        String xblToken = Json.str(xbl, "Token");
        String uhs = Json.str(Json.arr(Json.obj(xbl, "DisplayClaims"), "xui").get(0).getAsJsonObject(), "uhs");

        JsonObject xstsReq = new JsonObject();
        JsonObject xprops = new JsonObject();
        xprops.addProperty("SandboxId", "RETAIL");
        JsonArray tokens = new JsonArray();
        tokens.add(xblToken);
        xprops.add("UserTokens", tokens);
        xstsReq.add("Properties", xprops);
        xstsReq.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        xstsReq.addProperty("TokenType", "JWT");
        JsonObject xsts = jsonXsts(xstsReq);
        String xstsToken = Json.str(xsts, "Token");
        JsonObject claim = Json.arr(Json.obj(xsts, "DisplayClaims"), "xui").get(0).getAsJsonObject();
        a.xuid = Json.str(claim, "xid");

        pr.update(I18n.t("progress.minecraft"), -1);
        JsonObject mcReq = new JsonObject();
        mcReq.addProperty("identityToken", "XBL3.0 x=" + uhs + ";" + xstsToken);
        JsonObject mc;
        try {
            mc = json("https://api.minecraftservices.com/authentication/login_with_xbox", mcReq, null);
        } catch (HttpError e) {
            if (e.code == 403) {
                throw new IOException("A Mojang recusou o app do Azure (403). O app precisa ser aprovado para a "
                        + "API do Minecraft: https://aka.ms/mce-reviewappid", e);
            }
            throw e;
        }
        a.accessToken = Json.str(mc, "access_token");
        a.accessExpiresAt = System.currentTimeMillis() / 1000 + Json.num(mc, "expires_in", 86400);

        JsonObject profile;
        try {
            profile = get("https://api.minecraftservices.com/minecraft/profile", a.accessToken);
        } catch (HttpError e) {
            if (e.code == 404) throw new IOException("Esta conta Microsoft não tem o Minecraft Java.", e);
            throw e;
        }
        a.username = Json.str(profile, "name");
        String id = Json.str(profile, "id");
        a.uuid = id.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5");
    }

    private JsonObject jsonXsts(JsonObject body) throws IOException {
        try {
            return json("https://xsts.auth.xboxlive.com/xsts/authorize", body, null);
        } catch (HttpError e) {
            String x = e.body == null ? "" : e.body;
            if (x.contains("2148916233")) throw new IOException("Esta conta Microsoft não tem perfil Xbox. Crie em xbox.com.", e);
            if (x.contains("2148916235")) throw new IOException("Xbox Live não está disponível no país da conta.", e);
            if (x.contains("2148916238")) throw new IOException("Conta de menor: precisa ser adicionada a uma família Microsoft.", e);
            throw e;
        }
    }

    // ---------------------------------------------------------------- HTTP

    static final class HttpError extends IOException {
        final int code;
        final String body;

        HttpError(int code, String url, String body) {
            super("HTTP " + code + " em " + url);
            this.code = code;
            this.body = body;
        }
    }

    private JsonObject form(String url, Map<String, String> fields) throws IOException {
        JsonObject r = formRaw(url, fields);
        if (Json.str(r, "error") != null) {
            throw new IOException("Microsoft: " + Json.str(r, "error") + " — " + Json.str(r, "error_description"));
        }
        return r;
    }

    /** Endpoint de token responde 400 com {"error":...} durante a espera: devolve o JSON sem lançar. */
    private JsonObject formRaw(String url, Map<String, String> fields) throws IOException {
        String body = fields.entrySet().stream()
                .map(e -> enc(e.getKey()) + "=" + enc(e.getValue()))
                .collect(Collectors.joining("&"));
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        HttpResponse<String> r = send(req);
        if (r.body() == null || r.body().isBlank()) throw new HttpError(r.statusCode(), url, r.body());
        return Json.parse(r.body());
    }

    private JsonObject json(String url, JsonObject body, String bearer) throws IOException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        if (bearer != null) b.header("Authorization", "Bearer " + bearer);
        HttpResponse<String> r = send(b.build());
        if (r.statusCode() / 100 != 2) throw new HttpError(r.statusCode(), url, r.body());
        return Json.parse(r.body());
    }

    private JsonObject get(String url, String bearer) throws IOException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + bearer).GET().build();
        HttpResponse<String> r = send(req);
        if (r.statusCode() / 100 != 2) throw new HttpError(r.statusCode(), url, r.body());
        return Json.parse(r.body());
    }

    private HttpResponse<String> send(HttpRequest req) throws IOException {
        try {
            return http.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrompido", e);
        }
    }

    /**
     * Troca a skin da conta original no Minecraft (como no site oficial): vale no jogo e em qualquer servidor.
     * @param slim true = braços finos (Alex), false = normais (Steve)
     */
    public void uploadSkin(Account a, java.nio.file.Path png, boolean slim, Progress pr) throws IOException {
        if (a == null || !a.isMicrosoft()) throw new IOException("Só contas originais (Microsoft) podem trocar a skin no jogo.");
        ensureFresh(a, pr);
        String boundary = "----PeppaClient" + System.nanoTime();
        byte[] file = java.nio.file.Files.readAllBytes(png);
        java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
        String head = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"variant\"\r\n\r\n" + (slim ? "slim" : "classic") + "\r\n"
                + "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\n"
                + "Content-Type: image/png\r\n\r\n";
        body.write(head.getBytes(StandardCharsets.UTF_8));
        body.write(file);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile/skins"))
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + a.accessToken)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
        HttpResponse<String> r = send(req);
        if (r.statusCode() == 401) throw new IOException("Sessão da conta original expirou. Entre de novo com Microsoft.");
        if (r.statusCode() / 100 != 2) throw new HttpError(r.statusCode(), "minecraft/profile/skins", r.body());
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static void sleep(long ms) throws IOException {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrompido", e);
        }
    }
}
