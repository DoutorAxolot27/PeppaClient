package peppa.core;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Conta do jogador. Hoje só offline; "msa" fica reservado para o login Microsoft. */
public final class Account {
    public String username;
    public String uuid;
    public String type = "offline";
    // Campos do login Microsoft ("msa"). Ficam cifrados no config.json (ver Secrets).
    @com.google.gson.annotations.JsonAdapter(Secrets.Field.class)
    public String refreshToken;
    @com.google.gson.annotations.JsonAdapter(Secrets.Field.class)
    public String accessToken;
    public long accessExpiresAt;
    public String xuid;
    /** Skin escolhida no launcher (.png). Vazio = skin do nome/conta. */
    public String skinPath;
    /** Modelo dos braços: "classic" (normal, 4 px), "slim" (3 px) ou vazio = descobre pela skin. */
    public String skinModel;

    /** true = slim, false = normal, null = automático (pela skin). */
    public Boolean slimOverride() {
        return slim(skinModel);
    }

    /** "slim" → true, "classic" → false, qualquer outra coisa → null (automático). */
    public static Boolean slim(String model) {
        if ("slim".equals(model)) return true;
        if ("classic".equals(model)) return false;
        return null;
    }

    public Account() {}

    public boolean isMicrosoft() {
        return "msa".equals(type);
    }

    public static Account offline(String username) {
        Account a = new Account();
        a.username = username;
        a.uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8)).toString();
        return a;
    }

    /** Nome válido no Minecraft: 3 a 16 caracteres, letras, números e _. */
    public static boolean validName(String name) {
        return name != null && name.matches("[A-Za-z0-9_]{3,16}");
    }

    @Override
    public String toString() {
        return username + (isMicrosoft() ? " (Microsoft)" : " (offline)");
    }
}
