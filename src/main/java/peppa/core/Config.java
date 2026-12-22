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
    @com.google.gson.annotations.JsonAdapter(Secrets.Field.class)
    public String curseforgeApiKey;
    /** Conta APSO conectada (só os tokens; a senha nunca fica salva). */
    public ApsoCloud.Session apso;

    public String msaClientId() {
        String env = System.getenv("PEPPA_MSA_CLIENT_ID");
        if (env != null && !env.isBlank()) return env.trim();
        if (msaClientId != null && !msaClientId.isBlank()) return msaClientId.trim();
        return bundled("msaClientId");
    }

    /**
     * Chaves que já vêm dentro do launcher (geradas no build a partir de local.properties, fora do Git):
     * ninguém precisa digitar nada. As de Configurações → Integrações, se preenchidas, têm preferência.
     */
    public static String bundled(String name) {
        try (var in = Config.class.getResourceAsStream("/peppa/bundled.properties")) {
            if (in == null) return null;
            var p = new java.util.Properties();
            p.load(in);
            String v = p.getProperty(name, "").trim();
            return v.isEmpty() ? null : v;
        } catch (IOException e) {
            return null;
        }
    }

    /** O launcher já tem todas as chaves: a seção Integrações nem precisa aparecer. */
    public static boolean keysBundled() {
        return bundled("msaClientId") != null && bundled("curseforgeApiKey") != null;
    }

    public String curseforgeKey() {
        String env = System.getenv("PEPPA_CURSEFORGE_KEY");
        if (env != null && !env.isBlank()) return env.trim();
        if (curseforgeApiKey != null && !curseforgeApiKey.isBlank()) return curseforgeApiKey.trim();
        return bundled("curseforgeApiKey");
    }

    /** Perfis com o mesmo nome (dois modpacks iguais): o segundo vira "Nome (2)". @return quantos mudaram */
    int renameDuplicateProfiles() {
        int n = 0;
        List<Profile> all = profiles;
        profiles = new ArrayList<>();
        for (Profile p : all) {
            if (p.name != null) {
                String free = uniqueProfileName(p.name);
                if (!free.equals(p.name.trim())) {
                    p.name = free;
                    n++;
                }
            }
            profiles.add(p);
        }
        return n;
    }

    /** Nome livre para um perfil novo: "Meu modpack", "Meu modpack (2)"… (sem diferenciar maiúsculas). */
    public String uniqueProfileName(String name) {
        String base = name == null || name.isBlank() ? "Modpack" : name.trim();
        Set<String> used = new HashSet<>();
        for (Profile p : profiles) if (p.name != null) used.add(p.name.trim().toLowerCase());
        if (!used.contains(base.toLowerCase())) return base;
        String stem = base.replaceAll("\\s*\\(\\d+\\)$", "");
        for (int i = 2; ; i++) {
            String n = stem + " (" + i + ")";
            if (!used.contains(n.toLowerCase())) return n;
        }
    }

    /** Id livre para um perfil novo a partir de um nome. */
    public String uniqueProfileId(String name) {
        String base = name.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.isEmpty()) base = "modpack";
        String id = base;
        for (int i = 2; profile(id) != null; i++) id = base + "-" + i;
        return id;
    }

    /**
     * Tela de boas-vindas (Conta APSO ou convidado) já foi vista. false = launcher acabou de ser instalado;
     * null = config de uma versão antiga (quem já usava não vê a tela).
     */
    public Boolean welcomeDone;
    /** Fundo animado (pixels e brilho). Desligado por padrão: fica mais limpo e gasta menos. */
    public Boolean effects;

    public boolean effects() {
        return Boolean.TRUE.equals(effects);
    }

    /** Tamanho da interface (1.25 = 125%). Vazio = automático, cresce com a janela. */
    public Double uiScale;
    /** Imagem de fundo escolhida, dentro da pasta do launcher (ex.: "background.png"). Vazio = roxo liso. */
    public String backgroundImage;
    /** Quanto o painel escuro cobre a imagem de fundo, de 0 a 90 (%). */
    public Integer backgroundDim;
    /** Posição (0 a 1, 0.5 = meio) e zoom (1 a 4) da imagem de fundo, escolhidos em "Ajustar". */
    public Double bgX, bgY, bgZoom;
    /** Abre a janela do log sozinha quando o jogo começa. */
    public Boolean logOnLaunch;

    public int backgroundDim() {
        return backgroundDim == null ? 70 : Math.max(0, Math.min(90, backgroundDim));
    }

    public boolean needsWelcome() {
        return Boolean.FALSE.equals(welcomeDone);
    }

    /** O config.json estava danificado e foi trocado por uma cópia (ou por um novo, se não havia cópia boa). */
    public transient boolean recovered;
    /** Aparência: "dark" (ou vazio), "light" ou "system" (acompanha o Windows). */
    public String theme;

    /** @return null se o arquivo estiver vazio ou danificado */
    private static Config parse(Path f) throws IOException {
        try {
            return Json.GSON.fromJson(Files.readString(f), Config.class);
        } catch (com.google.gson.JsonParseException | java.nio.charset.MalformedInputException e) {
            return null;
        }
    }

    /**
     * config.json estragado (PC desligou no meio, disco cheio): antes o launcher nem abria. Guarda o arquivo ruim
     * ao lado, para dar para olhar depois, e volta para a cópia boa mais nova de backups/.
     */
    private static Config restoreBackup(Dirs dirs) throws IOException {
        Files.move(dirs.config(), dirs.root.resolve("config-danificado.json"), StandardCopyOption.REPLACE_EXISTING);
        Config found = null;
        Path dir = dirs.root.resolve("backups");
        if (Files.isDirectory(dir)) {
            List<Path> all;
            try (Stream<Path> s = Files.list(dir)) {
                all = s.filter(f -> f.getFileName().toString().matches("config-.*\\.json"))
                        .sorted(java.util.Comparator.reverseOrder()).toList();
            }
            for (Path f : all) if ((found = parse(f)) != null) break;
        }
        if (found == null) found = new Config();
        found.recovered = true;
        return found;
    }

    public static Config load(Dirs dirs) throws IOException {
        Config c;
        if (Files.exists(dirs.config())) {
            c = parse(dirs.config());
            if (c == null) c = restoreBackup(dirs);
            if (c.welcomeDone == null) c.welcomeDone = true; // já usava o launcher antes desta tela existir
        } else {
            c = new Config();
            c.welcomeDone = false; // primeira vez: mostra as boas-vindas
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
        if (c.renameRandomSkins() > 0) changed = true;
        if (c.renameDuplicateProfiles() > 0) changed = true;
        if (changed || c.recovered) c.save(dirs);
        return c;
    }

    /**
     * Nome que parece sorteado (hash de download, UUID, id do launcher), como "43e38ad1f0c2…".
     * Esses não dizem nada para a pessoa e viram "Skin N".
     */
    public static boolean randomName(String s) {
        if (s == null) return true;
        String t = s.trim().toLowerCase();
        if (t.startsWith("skin ")) t = t.substring(5).trim();
        return t.isEmpty() || t.matches("[0-9a-f-]{8,}") && t.matches(".*\\d.*") && t.matches(".*[a-f].*");
    }

    /** Skins com nome sorteado ganham "Skin N". @return quantas foram renomeadas */
    int renameRandomSkins() {
        int n = 0;
        for (int i = 0; i < wardrobe.size(); i++) {
            WardrobeItem w = wardrobe.get(i);
            if (w != null && randomName(w.name)) {
                w.name = freeSkinName();
                n++;
            }
        }
        return n;
    }

    /** "Skin N" que ainda não existe no guarda-roupa. */
    public String freeSkinName() {
        Set<String> used = new HashSet<>();
        for (WardrobeItem w : wardrobe) if (w != null && w.name != null) used.add(w.name.toLowerCase());
        for (int i = 1; ; i++) if (!used.contains("skin " + i)) return "Skin " + i;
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
     * Versões base: só Minecraft vanilla puro, sem mods (modpacks e perfis com loader são do usuário).
     * "latest" = última versão lançada do Minecraft.
     */
    static List<Profile> baseProfiles() {
        List<Profile> b = new ArrayList<>();
        b.add(vanilla("v189", "1.8.9", "1.8.9", 2048, "peppa"));
        b.add(vanilla("v1122", "1.12.2", "1.12.2", 3072, "george"));
        b.add(vanilla("v1144", "1.14.4", "1.14.4", 3072, "george"));
        b.add(vanilla("v1165", "1.16.5", "1.16.5", 4096, "george"));
        b.add(vanilla("v1182", "1.18.2", "1.18.2", 4096, "george"));
        b.add(vanilla("v1201", "1.20.1", "1.20.1", 4096, "george"));
        b.add(vanilla("v1211", "1.21.1", "1.21.1", 4096, "peppa"));
        b.add(vanilla("vlatest", "Mais recente", Profile.LATEST, 4096, "peppa"));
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
    private static final List<String> REMOVED_V3 = List.of("pvp-189", "mods-1201");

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
        // Só vanilla nas versões base: os perfis Forge "PvP 1.8.9" e "Mods 1.20.1" saem da lista
        // (as pastas deles ficam no disco, com mundos e configs).
        if (!baseProfilesAdded.contains("vanilla-v3")) {
            profiles.removeIf(p -> p.id != null && REMOVED_V3.contains(p.id) && p.source == null);
            lastProfileByMode.entrySet().removeIf(e -> e.getValue() != null && REMOVED_V3.contains(e.getValue()));
            if (defaultServerProfile != null && REMOVED_V3.contains(defaultServerProfile)) defaultServerProfile = null;
            for (ServerEntry s : servers) if (s.profileId != null && REMOVED_V3.contains(s.profileId)) s.profileId = null;
            baseProfilesAdded.add("vanilla-v3");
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
            lastProfileByMode.putIfAbsent("peppa", "v189");
            lastProfileByMode.putIfAbsent("george", "v1201");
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
        int[] w = syncWardrobe(wardrobeDir(dirs));
        n += w[0] + w[1];
        return n;
    }

    public static Path wardrobeDir(Dirs dirs) {
        return dirs.root.resolve("skins").resolve("wardrobe");
    }

    /**
     * Deixa o guarda-roupa igual à pasta skins/wardrobe (com subpastas): skins colocadas lá pelo Explorer entram,
     * e as apagadas de lá saem. Arquivos .png que não são skin (64x64 ou 64x32) ficam de fora.
     * @return {adicionadas, removidas}
     */
    public int[] syncWardrobe(Path dir) {
        int added = 0;
        int removed = 0;
        if (!Files.isDirectory(dir)) return new int[]{0, 0};
        Path root = dir.toAbsolutePath().normalize();
        // saem as que foram apagadas da pasta
        java.util.Iterator<WardrobeItem> it = wardrobe.iterator();
        while (it.hasNext()) {
            WardrobeItem w = it.next();
            if (w.file == null) continue;
            Path f = Path.of(w.file).toAbsolutePath().normalize();
            if (f.startsWith(root) && !Files.exists(f)) {
                it.remove();
                removed++;
            }
        }
        Set<Path> known = new HashSet<>();
        for (WardrobeItem w : wardrobe) if (w.file != null) known.add(Path.of(w.file).toAbsolutePath().normalize());
        try (Stream<Path> s = Files.walk(root, 6)) {
            List<Path> pngs = s.filter(Files::isRegularFile)
                    .filter(x -> x.getFileName().toString().toLowerCase().endsWith(".png"))
                    .filter(x -> !hiddenPart(root, x))
                    .sorted().toList();
            for (Path f : pngs) {
                Path abs = f.toAbsolutePath().normalize();
                if (known.contains(abs) || !isSkinPng(abs)) continue;
                WardrobeItem w = new WardrobeItem();
                String base = abs.getFileName().toString().replaceAll("(?i)\\.png$", "");
                w.id = base;
                // arquivos do próprio launcher têm nome sorteado (ex.: 3fa1c2d4): esses ganham um nome simples
                w.name = randomName(base) ? "Skin " + (wardrobe.size() + 1) : base;
                w.file = abs.toString();
                try {
                    w.addedAt = Files.getLastModifiedTime(abs).toMillis();
                } catch (IOException e) {
                    w.addedAt = System.currentTimeMillis();
                }
                wardrobe.add(w);
                known.add(abs);
                added++;
            }
        } catch (IOException | java.io.UncheckedIOException ignored) {
        }
        return new int[]{added, removed};
    }

    private static boolean hiddenPart(Path root, Path f) {
        for (Path part : root.relativize(f)) if (part.toString().startsWith(".")) return true;
        return false;
    }

    /** Lê só o cabeçalho do PNG: skin = 64 de largura e 64 ou 32 de altura. */
    static boolean isSkinPng(Path f) {
        try (java.io.InputStream in = Files.newInputStream(f)) {
            byte[] h = in.readNBytes(24);
            if (h.length < 24 || (h[0] & 0xFF) != 0x89 || h[1] != 'P' || h[2] != 'N' || h[3] != 'G') return false;
            int w = ((h[16] & 0xFF) << 24) | ((h[17] & 0xFF) << 16) | ((h[18] & 0xFF) << 8) | (h[19] & 0xFF);
            int hh = ((h[20] & 0xFF) << 24) | ((h[21] & 0xFF) << 16) | ((h[22] & 0xFF) << 8) | (h[23] & 0xFF);
            return w == 64 && (hh == 64 || hh == 32);
        } catch (IOException e) {
            return false;
        }
    }

    /** Subpasta do guarda-roupa onde a skin está ("" = direto na pasta principal). */
    public static String folderOf(Path wardrobeDir, WardrobeItem w) {
        if (w.file == null) return "";
        Path root = wardrobeDir.toAbsolutePath().normalize();
        Path parent = Path.of(w.file).toAbsolutePath().normalize().getParent();
        if (parent == null || !parent.startsWith(root) || parent.equals(root)) return "";
        return root.relativize(parent).toString().replace('\\', '/');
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
