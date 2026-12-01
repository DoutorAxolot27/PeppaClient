package peppa.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** Configuração única, compartilhada pelos dois modos. */
public final class Config {
    public List<Account> accounts = new ArrayList<>();
    public List<Profile> profiles = new ArrayList<>();
    public String selectedAccount;
    public String mode = "peppa";
    /** Idioma da interface: pt-BR, en, es, ru, ja ou zh. */
    public String language;
    public Map<String, String> lastProfileByMode = new HashMap<>();
    /** Amigos (nomes de jogador) mostrados na página Amigos. */
    public List<String> friends = new ArrayList<>();
    /** Servidores favoritos, com status ao vivo. */
    public List<ServerEntry> servers = new ArrayList<>();

    /** Versão usada pelos servidores favoritos que não têm uma escolhida (sempre um perfil sem modpack). */
    public String defaultServerProfile;

    /** Perfil para entrar no servidor: o escolhido nele, senão o padrão, senão o primeiro vanilla. */
    public Profile serverProfile(ServerEntry s) {
        Profile p = s == null ? null : profile(s.profileId);
        if (p != null) return p;
        p = profile(defaultServerProfile);
        if (p != null) return p;
        p = profile("v1211");
        if (p != null) return p;
        return profiles.stream().filter(x -> x.source == null && !x.hasLoader()).findFirst()
                .orElse(profiles.isEmpty() ? null : profiles.get(0));
    }

    public static final class ServerEntry {
        public String name;
        public String address;
        /** Perfil (versão) para abrir este servidor. Vazio = versão padrão dos servidores. */
        public String profileId;

        public ServerEntry() {}

        public ServerEntry(String name, String address) {
            this.name = name;
            this.address = address;
        }
    }

    /** Guarda-roupa: skins guardadas para vestir com um clique (vale para todas as contas). */
    public List<WardrobeItem> wardrobe = new ArrayList<>();

    public static final class WardrobeItem {
        public String id;
        public String name;
        public String file;
        public long addedAt;
        /** Modelo dos braços desta skin: "classic", "slim" ou vazio = automático. */
        public String model;

        public WardrobeItem() {}
    }

    /** Item do guarda-roupa que a conta está vestindo (ou null se a skin não veio do guarda-roupa). */
    public WardrobeItem wornItem(Account a) {
        if (a == null || a.skinPath == null || a.skinPath.isBlank()) return null;
        for (WardrobeItem w : wardrobe) if (a.skinPath.equals(w.file)) return w;
        return null;
    }

    /** Modelo que vale agora: o da skin do guarda-roupa vestida; senão, o da conta. */
    public String skinModelFor(Account a) {
        if (a == null) return null;
        WardrobeItem w = wornItem(a);
        return w != null ? w.model : a.skinModel;
    }

    public Boolean slimFor(Account a) {
        return Account.slim(skinModelFor(a));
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
        if (c.wardrobe == null) c.wardrobe = new ArrayList<>();
        if (c.baseProfilesAdded == null) c.baseProfilesAdded = new ArrayList<>();
        if (c.language == null) c.language = I18n.systemDefault();
        I18n.set(c.language);
        boolean changed = c.ensureBaseProfiles();
        if (changed) c.cleanupAutoMods(dirs);
        if (c.recoverOrphans(dirs) > 0) changed = true;
        if (changed) c.save(dirs);
        return c;
    }

    /** Apaga das pastas dos perfis os mods que o launcher tinha instalado sozinho (anotados em .peppa-auto.json). */
    private void cleanupAutoMods(Dirs dirs) {
        if (pendingCleanup == null) return;
        for (Profile p : pendingCleanup) AutoMods.uninstall(p.gameDir(dirs));
        pendingCleanup.clear();
    }

    /** Versões base que já foram oferecidas (se o usuário remover uma, ela não volta sozinha). */
    public List<String> baseProfilesAdded = new ArrayList<>();

    /**
     * Versões base: Minecraft vanilla puro, sem mods, mais os dois perfis Forge do projeto (PvP 1.8.9 e Mods 1.20.1).
     * "latest" = última versão lançada do Minecraft.
     */
    static List<Profile> baseProfiles() {
        List<Profile> b = new ArrayList<>();
        b.add(Profile.forge("pvp-189", "PvP 1.8.9 (Forge)", "1.8.9", "11.15.1.2318", 2048, "peppa"));
        b.add(vanilla("v189", "1.8.9", "1.8.9", 2048, "peppa"));
        b.add(vanilla("v1122", "1.12.2", "1.12.2", 3072, "george"));
        b.add(vanilla("v1144", "1.14.4", "1.14.4", 3072, "george"));
        b.add(vanilla("v1165", "1.16.5", "1.16.5", 4096, "george"));
        b.add(vanilla("v1182", "1.18.2", "1.18.2", 4096, "george"));
        b.add(vanilla("v1201", "1.20.1", "1.20.1", 4096, "george"));
        b.add(vanilla("v1211", "1.21.1", "1.21.1", 4096, "peppa"));
        b.add(vanilla("vlatest", "Mais recente", Profile.LATEST, 4096, "peppa"));
        b.add(Profile.forge("mods-1201", "Mods 1.20.1 (Forge)", "1.20.1", "47.2.0", 4096, "george"));
        return b;
    }

    private static Profile vanilla(String id, String name, String mc, int mem, String mode) {
        Profile p = new Profile();
        p.id = id;
        p.name = name;
        p.mcVersion = mc;
        p.loader = "vanilla";
        p.maxMemoryMb = mem;
        p.mode = mode;
        return p;
    }

    /** Versões base antigas (Forge/NeoForge por versão) que foram substituídas. */
    private static final List<String> OLD_BASES = List.of("forge-1122", "forge-1144", "forge-1165", "forge-1182",
            "neoforge-1211", "fabric-1211", "latest");

    /** Perfis cujos mods automáticos precisam ser apagados na próxima abertura (ver {@link #cleanupAutoMods}). */
    private transient List<Profile> pendingCleanup = new ArrayList<>();

    /** Acrescenta as versões base que faltam, na ordem certa, sem mexer nos perfis do usuário. */
    boolean ensureBaseProfiles() {
        boolean changed = false;
        if (pendingCleanup == null) pendingCleanup = new ArrayList<>();
        if (!baseProfilesAdded.contains("optimized-v1")) {
            profiles.removeIf(p -> OLD_BASES.contains(p.id) && p.source == null);
            lastProfileByMode.values().removeIf(OLD_BASES::contains);
            baseProfilesAdded.add("optimized-v1");
            changed = true;
        }
        // As versões base voltaram a ser vanilla puro: tira os mods automáticos que tinham sido instalados.
        if (!baseProfilesAdded.contains("vanilla-v2")) {
            for (Profile base : baseProfiles()) {
                Profile cur = profile(base.id);
                if (cur == null) continue;
                if (cur.autoMods != null) pendingCleanup.add(cur);
                if (cur.optimized || cur.autoMods != null) {
                    cur.name = base.name;
                    cur.loader = base.loader;
                    cur.loaderVersion = base.loaderVersion;
                    cur.optimized = false;
                    cur.autoMods = null;
                }
            }
            baseProfilesAdded.add("vanilla-v2");
            changed = true;
        }
        for (Profile base : baseProfiles()) {
            if (baseProfilesAdded.contains(base.id)) continue;
            if (profile(base.id) == null) profiles.add(base);
            baseProfilesAdded.add(base.id);
            changed = true;
        }
        if (changed) {
            List<String> order = baseProfiles().stream().map(p -> p.id).toList();
            List<Profile> sorted = new ArrayList<>();
            for (String id : order) if (profile(id) != null) sorted.add(profile(id));
            for (Profile p : profiles) if (!order.contains(p.id)) sorted.add(p);
            profiles = sorted;
            lastProfileByMode.putIfAbsent("peppa", "pvp-189");
            lastProfileByMode.putIfAbsent("george", "mods-1201");
        }
        return changed;
    }

    /** Cópia do perfil dentro da pasta dele: se o config.json se perder, o perfil volta sozinho. */
    public static final String PROFILE_FILE = "peppa-profile.json";
    private static final int MAX_BACKUPS = 20;

    public void save(Dirs dirs) throws IOException {
        backup(dirs);
        Json.write(dirs.config(), this);
        for (Profile p : profiles) {
            if (p.id == null || baseIds().contains(p.id)) continue;
            Path dir = p.gameDir(dirs);
            if (!Files.isDirectory(dir)) continue;
            try {
                Json.write(dir.resolve(PROFILE_FILE), p);
            } catch (IOException ignored) {
                // a cópia é só uma reserva
            }
        }
    }

    /** Guarda o config.json anterior em backups/ (no máximo um a cada 10 minutos, os 20 mais novos). */
    private static void backup(Dirs dirs) {
        try {
            Path cfg = dirs.config();
            if (!Files.exists(cfg)) return;
            Path dir = dirs.root.resolve("backups");
            Files.createDirectories(dir);
            List<Path> old;
            try (Stream<Path> s = Files.list(dir)) {
                old = s.filter(f -> f.getFileName().toString().startsWith("config-")).sorted().toList();
            }
            if (!old.isEmpty()) {
                long last = Files.getLastModifiedTime(old.get(old.size() - 1)).toMillis();
                if (System.currentTimeMillis() - last < 10 * 60_000L) return;
            }
            String stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Files.copy(cfg, dir.resolve("config-" + stamp + ".json"), StandardCopyOption.REPLACE_EXISTING);
            for (int i = 0; i < old.size() + 1 - MAX_BACKUPS; i++) Files.deleteIfExists(old.get(i));
        } catch (IOException ignored) {
            // backup não pode impedir de salvar
        }
    }

    private Set<String> baseIds() {
        Set<String> ids = new HashSet<>();
        for (Profile p : baseProfiles()) ids.add(p.id);
        return ids;
    }

    /**
     * Recupera o que ficou nas pastas mas sumiu do config.json: perfis (pelo peppa-profile.json de cada
     * pasta em instances/) e skins do guarda-roupa (arquivos em skins/wardrobe sem item).
     * @return quantas coisas voltaram
     */
    int recoverOrphans(Dirs dirs) {
        int n = 0;
        if (Files.isDirectory(dirs.instances())) {
            try (Stream<Path> s = Files.list(dirs.instances())) {
                for (Path dir : s.filter(Files::isDirectory).sorted().toList()) {
                    Path f = dir.resolve(PROFILE_FILE);
                    if (!Files.exists(f)) continue;
                    try {
                        Profile p = Json.GSON.fromJson(Files.readString(f), Profile.class);
                        if (p == null || p.id == null || profile(p.id) != null) continue;
                        if (p.gameDir != null && !Path.of(p.gameDir).equals(dir)) p.gameDir = null;
                        if (!dir.getFileName().toString().equals(p.id)) p.gameDir = dir.toString();
                        profiles.add(p);
                        n++;
                    } catch (RuntimeException | IOException ignored) {
                    }
                }
            } catch (IOException ignored) {
            }
        }
        Path wardrobeDir = dirs.root.resolve("skins").resolve("wardrobe");
        if (Files.isDirectory(wardrobeDir)) {
            Set<String> known = new HashSet<>();
            for (WardrobeItem w : wardrobe) if (w.file != null) known.add(Path.of(w.file).getFileName().toString());
            try (Stream<Path> s = Files.list(wardrobeDir)) {
                for (Path f : s.filter(x -> x.toString().toLowerCase().endsWith(".png")).sorted().toList()) {
                    if (known.contains(f.getFileName().toString())) continue;
                    WardrobeItem w = new WardrobeItem();
                    w.id = f.getFileName().toString().replaceAll("(?i)\\.png$", "");
                    w.name = "Skin " + (wardrobe.size() + 1);
                    w.file = f.toString();
                    try {
                        w.addedAt = Files.getLastModifiedTime(f).toMillis();
                    } catch (IOException e) {
                        w.addedAt = System.currentTimeMillis();
                    }
                    wardrobe.add(w);
                    n++;
                }
            } catch (IOException ignored) {
            }
        }
        return n;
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
