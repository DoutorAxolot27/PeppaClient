package peppa.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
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

    FriendsPage(PeppaApp app) {
        this.app = app;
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
        VBox servers = card(t("servers.title"), new HBox(8, serverName, serverAddr, addS),
                new HBox(10, refresh, sHint), sScroll);

        HBox cols = new HBox(18, friends, servers);
        HBox.setHgrow(friends, Priority.ALWAYS);
        HBox.setHgrow(servers, Priority.ALWAYS);
        friends.setPrefWidth(420);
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
            VBox text = new VBox(2, n, addr, motd);
            text.setMinWidth(120);
            HBox.setHgrow(text, Priority.ALWAYS);
            Circle dot = new Circle(6);
            dot.getStyleClass().add("dot-wait");
            Label stats = new Label("");
            stats.getStyleClass().addAll("muted", "small");
            stats.setMinWidth(Region.USE_PREF_SIZE);
            Button join = new Button(t("server.join"));
            join.getStyleClass().addAll("btn-fill", "red");
            join.setOnAction(e -> app.play(s.address));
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
