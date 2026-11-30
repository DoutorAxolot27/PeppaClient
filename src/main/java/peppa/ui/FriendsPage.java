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
        Label title = new Label("amigos");
        title.getStyleClass().addAll("page-title", "red");

        // --- amigos
        friendName.setPromptText("Nome do jogador");
        friendName.setOnAction(e -> addFriend());
        Button addF = new Button("Adicionar");
        addF.getStyleClass().addAll("btn-fill", "red");
        addF.setOnAction(e -> addFriend());
        HBox.setHgrow(friendName, Priority.ALWAYS);
        Label fHint = new Label("Sua lista de amigos com a skin de cada um. Para ver quem está online seria preciso "
                + "um servidor próprio do Peppa Client, que ainda não existe.");
        fHint.setWrapText(true);
        fHint.getStyleClass().addAll("muted", "small");
        ScrollPane fScroll = new ScrollPane(friendList);
        fScroll.setFitToWidth(true);
        VBox.setVgrow(fScroll, Priority.ALWAYS);
        VBox friends = card("Amigos", new HBox(8, friendName, addF), fHint, fScroll);

        // --- servidores
        serverName.setPromptText("Nome (ex.: Meu servidor)");
        serverAddr.setPromptText("Endereço (ex.: play.exemplo.com)");
        serverAddr.setOnAction(e -> addServer());
        Button addS = new Button("Adicionar");
        addS.getStyleClass().addAll("btn-fill", "red");
        addS.setOnAction(e -> addServer());
        Button refresh = new Button("Atualizar status");
        refresh.setOnAction(e -> refreshServers());
        HBox.setHgrow(serverAddr, Priority.ALWAYS);
        Label sHint = new Label("\"Entrar\" abre a versão escolhida em \"versões\" e já conecta no servidor.");
        sHint.getStyleClass().addAll("muted", "small");
        ScrollPane sScroll = new ScrollPane(serverList);
        sScroll.setFitToWidth(true);
        VBox.setVgrow(sScroll, Priority.ALWAYS);
        VBox servers = card("Servidores favoritos", new HBox(8, serverName, serverAddr, addS),
                new HBox(10, refresh, sHint), sScroll);

        HBox cols = new HBox(18, friends, servers);
        HBox.setHgrow(friends, Priority.ALWAYS);
        HBox.setHgrow(servers, Priority.ALWAYS);
        friends.setPrefWidth(420);
        servers.setPrefWidth(640);
        VBox.setVgrow(cols, Priority.ALWAYS);

        root.getChildren().addAll(app.pageHeader("amigos", "red"), cols);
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
            app.alert("Nome inválido", "Nomes de jogador têm de 3 a 16 caracteres: letras, números ou _.");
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
            Label l = new Label("Nenhum amigo ainda.");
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
            Button copy = new Button("Copiar nome");
            copy.setOnAction(e -> app.copyText(f));
            Button del = new Button("Remover");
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
            app.alert("Endereço inválido", "Digite o endereço do servidor, por exemplo play.exemplo.com ou 1.2.3.4:25565.");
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
            Label l = new Label("Nenhum servidor ainda. Adicione um acima.");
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
            Label motd = new Label("verificando…");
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
            Button join = new Button("Entrar");
            join.getStyleClass().addAll("btn-fill", "red");
            join.setOnAction(e -> app.play(s.address));
            Button copy = new Button("Copiar");
            copy.setTooltip(new javafx.scene.control.Tooltip("Copiar o endereço " + s.address));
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
                        motd.setText(st.motd().isBlank() ? "(sem mensagem)" : st.motd());
                        stats.setText(st.players() + " / " + st.maxPlayers() + "\n" + st.pingMs() + " ms");
                        javafx.scene.control.Tooltip.install(stats, new javafx.scene.control.Tooltip(
                                "Versão: " + st.version()));
                        if (fav != null && !fav.isError()) {
                            icon.setImage(fav);
                            icon.setOpacity(1);
                        }
                    } else {
                        motd.setText("Offline ou fora do ar (" + st.error() + ")");
                        stats.setText("");
                    }
                });
            });
        }
    }
}
