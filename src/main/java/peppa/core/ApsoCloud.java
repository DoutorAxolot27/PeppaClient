package peppa.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Conta APSO (Supabase): uma conta para todos os apps da APSO Studio, com amigos e status online.
 * Só usa a chave pública (publishable); quem protege os dados são as regras RLS do banco
 * (ver supabase/schema.sql). A senha vai direto para o Supabase e nunca é guardada.
 */
public final class ApsoCloud {
    public static final String URL = "https://nqcxmgevgdkaeoafnboz.supabase.co";
    /** Chave pública: feita para ficar dentro do app (a segurança vem das regras RLS). */
    public static final String KEY = "sb_publishable_IUKAKJsodc8ncssyP-wRtA_uju34MKx";
    /** Nome deste app no status online (os outros apps da APSO usam o deles). */
    public static final String APP = "peppa-client";
    /** Sem sinal há mais que isso = offline. */
    private static final long ONLINE_MS = 150_000;

    /** Sessão salva no config.json (só tokens; a senha nunca é guardada). */
    public static final class Session {
        public String userId;
        public String email;
        public String username;
        public String accessToken;
        public String refreshToken;
        public long expiresAt;

        public Session() {}
    }

    /** Status de um app de um amigo. */
    public record Presence(String app, String status, Instant lastSeen) {
        public boolean online() {
            return lastSeen != null && !"offline".equals(status)
                    && System.currentTimeMillis() - lastSeen.toEpochMilli() < ONLINE_MS;
        }
    }

    public record Peer(String id, String username, String mcName, List<Presence> presence) {
        /** Status mais recente entre os apps em que está online (ou null). */
        public Presence onlineIn() {
            Presence best = null;
            for (Presence p : presence) {
                if (p.online() && (best == null || p.lastSeen().isAfter(best.lastSeen()))) best = p;
            }
            return best;
        }

        public Instant lastSeen() {
            Instant last = null;
            for (Presence p : presence) if (p.lastSeen() != null && (last == null || p.lastSeen().isAfter(last))) last = p.lastSeen();
            return last;
        }
    }

    /** Pedido de amizade: incoming = recebi; accepted = já somos amigos. */
    public record Friend(long requestId, Peer peer, boolean incoming, boolean accepted) {}

    /** Erro com mensagem já pronta para a tela. */
    public static final class CloudException extends IOException {
        public final int code;

        CloudException(int code, String msg) {
            super(msg);
            this.code = code;
        }
    }

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    // ================================================================= conta

    public boolean usernameAvailable(String name) throws IOException {
        JsonObject body = new JsonObject();
        body.addProperty("name", name);
        JsonElement r = call("POST", "/rest/v1/rpc/username_available", body, null);
        return r != null && r.isJsonPrimitive() && r.getAsBoolean();
    }

    /**
     * Cria a conta. Com confirmação de e-mail ligada no Supabase, volta null (a pessoa confirma no e-mail
     * e depois entra); senão volta a sessão já aberta.
     */
    public Session signUp(String email, String password, String username) throws IOException {
        if (!usernameAvailable(username)) throw new CloudException(409, I18n.t("apso.err.usernameTaken", username));
        JsonObject body = new JsonObject();
        body.addProperty("email", email.trim());
        body.addProperty("password", password);
        JsonObject data = new JsonObject();
        data.addProperty("username", username);
        body.add("data", data);
        // o link de confirmação volta para o launcher (AuthCallback), que entra sozinho
        JsonObject r = call("POST", "/auth/v1/signup?redirect_to=" + enc(AuthCallback.URL), body, null).getAsJsonObject();
        if (r.has("access_token")) return session(r, username);
        return null;
    }

    public Session signIn(String email, String password) throws IOException {
        JsonObject body = new JsonObject();
        body.addProperty("email", email.trim());
        body.addProperty("password", password);
        JsonObject r = call("POST", "/auth/v1/token?grant_type=password", body, null).getAsJsonObject();
        Session s = session(r, null);
        s.username = myUsername(s);
        return s;
    }

    /** "Esqueci minha senha": manda o e-mail com o link (que volta para o launcher). */
    public void recover(String email) throws IOException {
        JsonObject body = new JsonObject();
        body.addProperty("email", email.trim());
        call("POST", "/auth/v1/recover?redirect_to=" + enc(AuthCallback.URL), body, null);
    }

    /** Troca a senha de quem está com a sessão aberta (depois do link de recuperação). */
    public void updatePassword(Session s, String newPassword) throws IOException {
        refreshIfNeeded(s);
        JsonObject body = new JsonObject();
        body.addProperty("password", newPassword);
        call("PUT", "/auth/v1/user", body, s.accessToken);
    }

    /** Sessão a partir do que veio no link do e-mail (access_token, refresh_token, expires_in). */
    public Session sessionFromLink(java.util.Map<String, String> link) throws IOException {
        String access = link.get("access_token");
        String refresh = link.get("refresh_token");
        if (access == null || refresh == null) throw new CloudException(400, I18n.t("apso.page.fail"));
        JsonObject user = call("GET", "/auth/v1/user", null, access).getAsJsonObject();
        Session s = new Session();
        s.accessToken = access;
        s.refreshToken = refresh;
        long exp = 3600;
        try {
            exp = Long.parseLong(link.getOrDefault("expires_in", "3600"));
        } catch (NumberFormatException ignored) {
        }
        s.expiresAt = System.currentTimeMillis() + exp * 1000L;
        s.userId = Json.str(user, "id");
        s.email = Json.str(user, "email");
        s.username = myUsername(s);
        return s;
    }

    /** Renova o acesso (dura 1 hora) usando o refresh token. */
    public void refreshIfNeeded(Session s) throws IOException {
        if (s.accessToken != null && System.currentTimeMillis() < s.expiresAt - 60_000) return;
        JsonObject body = new JsonObject();
        body.addProperty("refresh_token", s.refreshToken);
        JsonObject r = call("POST", "/auth/v1/token?grant_type=refresh_token", body, null).getAsJsonObject();
        Session n = session(r, s.username);
        s.accessToken = n.accessToken;
        s.refreshToken = n.refreshToken;
        s.expiresAt = n.expiresAt;
    }

    public void signOut(Session s) {
        try {
            heartbeat(s, "offline");
            call("POST", "/auth/v1/logout", new JsonObject(), s.accessToken);
        } catch (IOException ignored) {
            // sem internet: só esquece a sessão
        }
    }

    private Session session(JsonObject r, String username) {
        Session s = new Session();
        s.accessToken = Json.str(r, "access_token");
        s.refreshToken = Json.str(r, "refresh_token");
        s.expiresAt = System.currentTimeMillis() + Json.num(r, "expires_in", 3600) * 1000L;
        JsonObject user = Json.obj(r, "user");
        s.userId = Json.str(user, "id");
        s.email = Json.str(user, "email");
        s.username = username;
        return s;
    }

    private String myUsername(Session s) throws IOException {
        JsonArray a = call("GET", "/rest/v1/profiles?select=username&id=eq." + s.userId, null, s.accessToken).getAsJsonArray();
        return a.isEmpty() ? null : Json.str(a.get(0).getAsJsonObject(), "username");
    }

    /** Nick do Minecraft que aparece para os amigos (a conta do jogo que está em uso no launcher). */
    public void setMcName(Session s, String mcName) throws IOException {
        refreshIfNeeded(s);
        JsonObject body = new JsonObject();
        if (mcName == null || !mcName.matches("[A-Za-z0-9_]{1,16}")) body.add("mc_name", com.google.gson.JsonNull.INSTANCE);
        else body.addProperty("mc_name", mcName);
        call("PATCH", "/rest/v1/profiles?id=eq." + s.userId, body, s.accessToken);
    }

    // ================================================================= amigos

    private static final String PEER = "id,username,mc_name,presence(app,status,last_seen)";

    /** Amigos e pedidos (recebidos e enviados). */
    public List<Friend> friends(Session s) throws IOException {
        refreshIfNeeded(s);
        String q = "/rest/v1/friend_requests?select=id,from_id,to_id,status,"
                + "sender:profiles!friend_requests_from_id_fkey(" + PEER + "),"
                + "receiver:profiles!friend_requests_to_id_fkey(" + PEER + ")&order=created_at.desc";
        List<Friend> out = new ArrayList<>();
        for (JsonElement el : call("GET", q, null, s.accessToken).getAsJsonArray()) {
            JsonObject o = el.getAsJsonObject();
            boolean incoming = s.userId.equals(Json.str(o, "to_id"));
            JsonObject other = Json.obj(o, incoming ? "sender" : "receiver");
            if (other == null) continue;
            out.add(new Friend(Json.num(o, "id", 0), peer(other), incoming, "accepted".equals(Json.str(o, "status"))));
        }
        return out;
    }

    private static Peer peer(JsonObject p) {
        List<Presence> pres = new ArrayList<>();
        JsonArray a = Json.arr(p, "presence");
        if (a != null) {
            for (JsonElement el : a) {
                JsonObject x = el.getAsJsonObject();
                String ls = Json.str(x, "last_seen");
                pres.add(new Presence(Json.str(x, "app"), Json.str(x, "status"),
                        ls == null ? null : java.time.OffsetDateTime.parse(ls).toInstant()));
            }
        }
        return new Peer(Json.str(p, "id"), Json.str(p, "username"), Json.str(p, "mc_name"), pres);
    }

    /**
     * Manda pedido de amizade pelo apelido. Se a pessoa já tinha mandado um para mim, aceita o dela.
     * @return true se viraram amigos na hora (aceitou um pedido que já existia)
     */
    public boolean addFriend(Session s, String username) throws IOException {
        refreshIfNeeded(s);
        String name = username.trim();
        if (!name.matches("[A-Za-z0-9_]{3,16}")) throw new CloudException(400, I18n.t("apso.err.badUsername"));
        String like = name.replace("_", "\\_");
        JsonArray found = call("GET", "/rest/v1/profiles?select=id,username&username=ilike." + enc(like), null, s.accessToken)
                .getAsJsonArray();
        String id = null;
        for (JsonElement el : found) {
            JsonObject o = el.getAsJsonObject();
            if (name.equalsIgnoreCase(Json.str(o, "username"))) id = Json.str(o, "id");
        }
        if (id == null) throw new CloudException(404, I18n.t("apso.err.notFound", name));
        if (id.equals(s.userId)) throw new CloudException(400, I18n.t("apso.err.self"));
        for (Friend f : friends(s)) {
            if (!f.peer().id().equals(id)) continue;
            if (f.accepted()) throw new CloudException(409, I18n.t("apso.err.already", name));
            if (f.incoming()) {
                accept(s, f.requestId());
                return true;
            }
            throw new CloudException(409, I18n.t("apso.err.pending", name));
        }
        JsonObject body = new JsonObject();
        body.addProperty("from_id", s.userId);
        body.addProperty("to_id", id);
        call("POST", "/rest/v1/friend_requests", body, s.accessToken);
        return false;
    }

    public void accept(Session s, long requestId) throws IOException {
        refreshIfNeeded(s);
        JsonObject body = new JsonObject();
        body.addProperty("status", "accepted");
        call("PATCH", "/rest/v1/friend_requests?id=eq." + requestId, body, s.accessToken);
    }

    /** Recusa um pedido, cancela um que mandei ou desfaz uma amizade. */
    public void remove(Session s, long requestId) throws IOException {
        refreshIfNeeded(s);
        call("DELETE", "/rest/v1/friend_requests?id=eq." + requestId, null, s.accessToken);
    }

    /** "Estou online" neste app, com o que estou fazendo (ex.: "Jogando 1.8.9"). */
    public void heartbeat(Session s, String status) throws IOException {
        refreshIfNeeded(s);
        JsonObject body = new JsonObject();
        body.addProperty("app_name", APP);
        body.addProperty("new_status", status);
        call("POST", "/rest/v1/rpc/heartbeat", body, s.accessToken);
    }

    // ================================================================= HTTP

    private JsonElement call(String method, String path, JsonObject body, String token) throws IOException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(URL + path)).timeout(Duration.ofSeconds(20))
                .header("apikey", KEY).header("Accept", "application/json")
                .header("User-Agent", "PeppaClient/" + AppInfo.VERSION);
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (body != null) b.header("Content-Type", "application/json");
        HttpRequest.BodyPublisher pub = body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body.toString());
        b.method(method, pub);
        HttpResponse<String> r;
        try {
            r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrompido", e);
        } catch (IOException e) {
            throw new CloudException(0, I18n.t("apso.err.offline"));
        }
        String text = r.body() == null ? "" : r.body().trim();
        if (r.statusCode() >= 300) throw new CloudException(r.statusCode(), friendly(r.statusCode(), text));
        if (text.isEmpty()) return null;
        return JsonParser.parseString(text);
    }

    /** Mensagens do Supabase em português de gente. */
    static String friendly(int code, String body) {
        String msg = body;
        try {
            JsonObject o = JsonParser.parseString(body).getAsJsonObject();
            for (String k : new String[]{"msg", "error_description", "message", "error"}) {
                if (Json.str(o, k) != null) {
                    msg = Json.str(o, k);
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        String low = msg.toLowerCase();
        if (low.contains("invalid login credentials")) return I18n.t("apso.err.login");
        if (low.contains("email not confirmed")) return I18n.t("apso.err.confirm");
        if (low.contains("already registered") || low.contains("already been registered")) return I18n.t("apso.err.emailUsed");
        if (low.contains("password") && low.contains("characters")) return I18n.t("apso.err.weakPassword");
        if (low.contains("rate limit") || code == 429) return I18n.t("apso.err.rate");
        if (low.contains("invalid") && low.contains("email")) return I18n.t("apso.err.badEmail");
        if (code == 409 || low.contains("duplicate")) return I18n.t("apso.err.pendingGeneric");
        if (code == 401 || code == 403) return I18n.t("apso.err.session");
        return msg.length() > 200 ? msg.substring(0, 200) : msg;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
