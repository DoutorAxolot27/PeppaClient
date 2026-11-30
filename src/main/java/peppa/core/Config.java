package peppa.core;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Configuração única, compartilhada pelos dois modos. */
public final class Config {
    public List<Account> accounts = new ArrayList<>();
    public List<Profile> profiles = new ArrayList<>();
    public String selectedAccount;
    public String mode = "peppa";
    public Map<String, String> lastProfileByMode = new HashMap<>();
    /** Amigos (nomes de jogador) mostrados na página Amigos. */
    public List<String> friends = new ArrayList<>();
    /** Servidores favoritos, com status ao vivo. */
    public List<ServerEntry> servers = new ArrayList<>();

    public static final class ServerEntry {
        public String name;
        public String address;

        public ServerEntry() {}

        public ServerEntry(String name, String address) {
            this.name = name;
            this.address = address;
        }
    }

    /** ID do app no Azure (Entra) para o login Microsoft. Também aceita a variável PEPPA_MSA_CLIENT_ID. */
    public String msaClientId;
    /** Chave da API oficial do CurseForge (console.curseforge.com). Também aceita PEPPA_CURSEFORGE_KEY. */
    public String curseforgeApiKey;

    public String msaClientId() {
        String env = System.getenv("PEPPA_MSA_CLIENT_ID");
        return env != null && !env.isBlank() ? env.trim() : msaClientId == null ? null : msaClientId.trim();
    }

    public String curseforgeKey() {
        String env = System.getenv("PEPPA_CURSEFORGE_KEY");
        return env != null && !env.isBlank() ? env.trim() : curseforgeApiKey == null ? null : curseforgeApiKey.trim();
    }

    /** Id livre para um perfil novo a partir de um nome. */
    public String uniqueProfileId(String name) {
        String base = name.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.isEmpty()) base = "modpack";
        String id = base;
        for (int i = 2; profile(id) != null; i++) id = base + "-" + i;
        return id;
    }

    public static Config load(Dirs dirs) throws IOException {
        Config c;
        if (Files.exists(dirs.config())) {
            c = Json.GSON.fromJson(Files.readString(dirs.config()), Config.class);
            if (c == null) c = new Config();
        } else {
            c = new Config();
        }
        if (c.accounts == null) c.accounts = new ArrayList<>();
        if (c.profiles == null) c.profiles = new ArrayList<>();
        if (c.lastProfileByMode == null) c.lastProfileByMode = new HashMap<>();
        if (c.friends == null) c.friends = new ArrayList<>();
        if (c.servers == null) c.servers = new ArrayList<>();
        if (c.profiles.isEmpty()) {
            c.profiles.add(Profile.forge("pvp-189", "PvP 1.8.9 (Forge)", "1.8.9", "11.15.1.2318", 2048, "peppa"));
            c.profiles.add(Profile.forge("mods-1201", "Mods 1.20.1 (Forge)", "1.20.1", "47.2.0", 4096, "george"));
            c.lastProfileByMode.put("peppa", "pvp-189");
            c.lastProfileByMode.put("george", "mods-1201");
            c.save(dirs);
        }
        return c;
    }

    public void save(Dirs dirs) throws IOException {
        Json.write(dirs.config(), this);
    }

    public Profile profile(String id) {
        return profiles.stream().filter(p -> p.id.equals(id)).findFirst().orElse(null);
    }

    public Account account(String uuidOrName) {
        if (uuidOrName == null) return null;
        return accounts.stream()
                .filter(a -> uuidOrName.equals(a.uuid) || uuidOrName.equalsIgnoreCase(a.username))
                .findFirst().orElse(null);
    }

    public Account selectedAccountOrFirst() {
        Account a = account(selectedAccount);
        return a != null ? a : accounts.isEmpty() ? null : accounts.get(0);
    }

    public Account addOffline(String name) {
        Account existing = accounts.stream()
                .filter(a -> !a.isMicrosoft() && a.username.equalsIgnoreCase(name)).findFirst().orElse(null);
        if (existing != null) return existing;
        Account a = Account.offline(name);
        accounts.add(a);
        return a;
    }

    /** Guarda a conta Microsoft; se já existir (mesmo UUID), atualiza os tokens. */
    public Account putMicrosoft(Account a) {
        accounts.removeIf(x -> x.isMicrosoft() && x.uuid.equals(a.uuid));
        accounts.add(a);
        selectedAccount = a.uuid;
        return a;
    }

    /** Renova o login Microsoft da conta, se preciso, e salva os tokens novos. */
    public void refreshIfMicrosoft(Account a, Dirs dirs, Progress pr) throws IOException {
        if (a == null || !a.isMicrosoft()) return;
        new MicrosoftAuth(msaClientId()).ensureFresh(a, pr);
        save(dirs);
    }

    /** Perfil a mostrar ao entrar num modo: o último usado nele, senão o primeiro marcado com o modo. */
    public Profile profileForMode(String m) {
        Profile p = profile(lastProfileByMode.get(m));
        if (p != null) return p;
        return profiles.stream().filter(x -> m.equals(x.mode)).findFirst()
                .orElse(profiles.isEmpty() ? null : profiles.get(0));
    }
}
