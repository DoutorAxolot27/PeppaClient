package peppa.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import peppa.core.Account;
import peppa.core.Config;
import peppa.core.Profile;
import peppa.core.ServerPing;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;

import static peppa.core.I18n.t;

/** Amigos (com o rosto da skin de cada um) e servidores favoritos com status ao vivo e "Entrar". */
final class FriendsPage implements Page {
    private final PeppaApp app;
    private final VBox root = new VBox(14);
    private final VBox friendList = new VBox(6);
    private final VBox serverList = new VBox(8);
    private final TextField friendName = new TextField();
    private final TextField serverName = new TextField();
    private final TextField serverAddr = new TextField();
    private final ComboBox<Profile> defaultVersion = new ComboBox<>();
    private boolean loadingDefault;
    /** Conta APSO: amigos de verdade (pedido de amizade) e status online. */
    private final ApsoPanel apso;

    ApsoPanel apso() {
        return apso;
    }

    /** Item do seletor de versão de um servidor: perfil escolhido ou "padrão" (profile == null). */
    private record Choice(Profile profile, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    FriendsPage(PeppaApp app) {
        this.app = app;
        this.apso = new ApsoPanel(app);
        // --- amigos
        friendName.setPromptText(t("friends.namePrompt"));
        friendName.setOnAction(e -> addFriend());
        Button addF = new Button(t("common.add"));
        addF.getStyleClass().addAll("btn-fill", "red");
        addF.setOnAction(e -> addFriend());
        HBox.setHgrow(friendName, Priority.ALWAYS);
        Label fHint = new Label(t("friends.hint"));
        fHint.setWrapText(true);
        fHint.getStyleClass().addAll("muted", "small");
        ScrollPane fScroll = new ScrollPane(friendList);
        fScroll.setFitToWidth(true);
        VBox.setVgrow(fScroll, Priority.ALWAYS);
        VBox friends = card(t("friends.title"), new HBox(8, friendName, addF), fHint, fScroll);

        // --- servidores
        serverName.setPromptText(t("servers.namePrompt"));
        serverAddr.setPromptText(t("servers.addressPrompt"));
        serverAddr.setOnAction(e -> addServer());
        Button addS = new Button(t("common.add"));
        addS.getStyleClass().addAll("btn-fill", "red");
        addS.setOnAction(e -> addServer());
        Button refresh = new Button(t("servers.refresh"));
        refresh.setOnAction(e -> refreshServers());
        HBox.setHgrow(serverAddr, Priority.ALWAYS);
        Label sHint = new Label(t("servers.hint"));
        sHint.setWrapText(true);
        sHint.getStyleClass().addAll("muted", "small");
        ScrollPane sScroll = new ScrollPane(serverList);
        sScroll.setFitToWidth(true);
        VBox.setVgrow(sScroll, Priority.ALWAYS);
        // versão padrão dos servidores: só perfis sem modpack, para não abrir um servidor com mods sem querer
        defaultVersion.setOnAction(e -> {
            if (loadingDefault || defaultVersion.getValue() == null) return;
            app.cfg.defaultServerProfile = defaultVersion.getValue().id;
            app.save();
            refreshServers();
        });
        Label dvLabel = new Label(t("servers.defaultVersion"));
        dvLabel.getStyleClass().add("muted");
        dvLabel.setMinWidth(Region.USE_PREF_SIZE);
        HBox defaultRow = new HBox(10, dvLabel, defaultVersion);
        defaultRow.setAlignment(Pos.CENTER_LEFT);
        VBox servers = card(t("servers.title"), new HBox(8, serverName, serverAddr, addS),
                new HBox(10, refresh, sHint), defaultRow, sScroll);

        VBox left = new VBox(14, apso.node(), friends);
        VBox.setVgrow(friends, Priority.ALWAYS);
        HBox cols = new HBox(18, left, servers);
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(servers, Priority.ALWAYS);
        left.setPrefWidth(460);
        servers.setPrefWidth(640);
        VBox.setVgrow(cols, Priority.ALWAYS);

        root.getChildren().addAll(app.pageHeader(t("nav.friends"), "red"), cols);
        root.setPadding(new Insets(8, 60, 14, 60));
    }

    private static VBox card(String title, Node... body) {
        Label t = new Label(title);
        t.getStyleClass().add("section-title");
        VBox v = new VBox(10, t);
        v.getChildren().addAll(body);
        v.getStyleClass().add("card");
        return v;
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void refresh() {
    }

    @Override
    public void shown() {
        renderFriends();
        refreshServers();
        apso.shown();
    }

    @Override
    public void hidden() {
        apso.hidden();
    }

    // ---------------------------------------------------------------- amigos

    private void addFriend() {
        String n = friendName.getText().trim();
        if (!Account.validName(n)) {
            app.alert(t("account.invalidName.title"), t("account.invalidName.text"));
            return;
        }
        if (app.cfg.friends.stream().noneMatch(f -> f.equalsIgnoreCase(n))) app.cfg.friends.add(n);
        app.save();
        friendName.clear();
        renderFriends();
    }

    private void renderFriends() {
        friendList.getChildren().clear();
        if (app.cfg.friends.isEmpty()) {
            Label l = new Label(t("friends.empty"));
            l.getStyleClass().add("muted");
            friendList.getChildren().add(l);
        }
        for (String f : app.cfg.friends) {
            ImageView head = new ImageView(SkinRenderer.head(SkinRenderer.placeholder(false), 4));
            head.setFitWidth(32);
            head.setFitHeight(32);
            Label n = new Label(f);
            n.getStyleClass().add("item-title");
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            Button copy = new Button(t("friends.copyName"));
            copy.setOnAction(e -> app.copyText(f));
            Button del = new Button(t("common.remove"));
            del.getStyleClass().add("red");
            del.setOnAction(e -> {
                app.cfg.friends.remove(f);
                app.save();
                renderFriends();
            });
            HBox row = new HBox(10, head, n, gap, copy, del);
            row.setAlignment(Pos.CENTER_LEFT);
            friendList.getChildren().add(row);
            app.background("peppa-friend-skin", () -> {
                Path p = app.skins.byName(f);
                if (p == null) return;
                Image img = new Image(p.toUri().toString());
                if (!img.isError() && img.getWidth() == 64) PeppaApp.ui(() -> head.setImage(SkinRenderer.head(img, 4)));
            });
        }
    }

    // ---------------------------------------------------------------- servidores

    private void addServer() {
        String addr = serverAddr.getText().trim();
        if (addr.isEmpty() || addr.contains(" ")) {
            app.alert(t("servers.invalid.title"), t("servers.invalid.text"));
            return;
        }
        String n = serverName.getText().isBlank() ? addr : serverName.getText().trim();
        app.cfg.servers.add(new Config.ServerEntry(n, addr));
        app.save();
        serverName.clear();
        serverAddr.clear();
        refreshServers();
    }

    private void refreshServers() {
        loadingDefault = true;
        defaultVersion.getItems().setAll(app.cfg.profiles.stream().filter(p -> p.source == null).toList());
        defaultVersion.getSelectionModel().select(app.cfg.serverProfile(null));
        loadingDefault = false;
        serverList.getChildren().clear();
        if (app.cfg.servers.isEmpty()) {
            Label l = new Label(t("servers.empty"));
            l.getStyleClass().add("muted");
            serverList.getChildren().add(l);
        }
        for (Config.ServerEntry s : app.cfg.servers) {
            ImageView icon = new ImageView(app.icon("peppa"));
            icon.setFitWidth(48);
            icon.setFitHeight(48);
            icon.setOpacity(0.5);
            Label n = new Label(s.name);
            n.getStyleClass().add("item-title");
            Label addr = new Label(s.address);
            addr.getStyleClass().addAll("muted", "small");
            Label motd = new Label(t("common.checking"));
            motd.getStyleClass().add("small");
            motd.setWrapText(true);
            motd.setMaxHeight(36);
            n.setMinWidth(Region.USE_PREF_SIZE);
            // versão deste servidor: "padrão" ou um perfil específico (modpacks aparecem marcados)
            ComboBox<Choice> ver = new ComboBox<>();
            Profile def = app.cfg.serverProfile(null);
            Choice useDefault = new Choice(null, t("servers.useDefault", def == null ? "-" : def.name));
            ver.getItems().add(useDefault);
            Choice selected = useDefault;
            for (Profile p : app.cfg.profiles) {
                Choice c = new Choice(p, p.source != null ? "⚠ " + p.name + " (" + t("servers.modpack") + ")" : p.name);
                ver.getItems().add(c);
                if (p.id.equals(s.profileId)) selected = c;
            }
            ver.getSelectionModel().select(selected);
            ver.getStyleClass().add("server-version");
            ver.setOnAction(e -> {
                Choice c = ver.getValue();
                s.profileId = c == null || c.profile() == null ? null : c.profile().id;
                app.save();
            });
            Label verLabel = new Label(t("servers.version.label"));
            verLabel.getStyleClass().addAll("muted", "small");
            verLabel.setMinWidth(Region.USE_PREF_SIZE);
            HBox verRow = new HBox(6, verLabel, ver);
            verRow.setAlignment(Pos.CENTER_LEFT);
            VBox text = new VBox(2, n, addr, motd, verRow);
            text.setMinWidth(120);
            HBox.setHgrow(text, Priority.ALWAYS);
            Circle dot = new Circle(6);
            dot.getStyleClass().add("dot-wait");
            Label stats = new Label("");
            stats.getStyleClass().addAll("muted", "small");
            stats.setMinWidth(Region.USE_PREF_SIZE);
            Button join = new Button(t("server.join"));
            join.getStyleClass().addAll("btn-fill", "red");
            join.setOnAction(e -> app.joinServer(s));
            Button copy = new Button(t("common.copy"));
            copy.setTooltip(new javafx.scene.control.Tooltip(t("servers.copyAddress", s.address)));
            copy.setOnAction(e -> app.copyText(s.address));
            Button del = new Button("✕");
            del.getStyleClass().add("red");
            del.setOnAction(e -> {
                app.cfg.servers.remove(s);
                app.save();
                refreshServers();
            });
            for (Button b : new Button[]{join, copy, del}) b.setMinWidth(Region.USE_PREF_SIZE);
            HBox row = new HBox(12, icon, text, dot, stats, join, copy, del);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("row-card");
            serverList.getChildren().add(row);

            app.background("peppa-ping", () -> {
                ServerPing.Status st = ServerPing.ping(s.address);
                Image fav = st.favicon() == null ? null : new Image(new ByteArrayInputStream(st.favicon()));
                PeppaApp.ui(() -> {
                    dot.getStyleClass().setAll(st.online() ? "dot-on" : "dot-off");
                    if (st.online()) {
                        motd.setText(st.motd().isBlank() ? t("servers.noMotd") : st.motd());
                        stats.setText(t("servers.stats", String.valueOf(st.players()),
                                String.valueOf(st.maxPlayers()), String.valueOf(st.pingMs())));
                        javafx.scene.control.Tooltip.install(stats, new javafx.scene.control.Tooltip(
                                t("servers.version", st.version())));
                        if (fav != null && !fav.isError()) {
                            icon.setImage(fav);
                            icon.setOpacity(1);
                        }
                    } else {
                        motd.setText(t("servers.offline", String.valueOf(st.error())));
                        stats.setText("");
                    }
                });
            });
        }
    }
}
