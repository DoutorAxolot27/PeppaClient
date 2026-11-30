package peppa.ui;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.util.Duration;
import peppa.core.Account;
import peppa.core.Config;
import peppa.core.NewsClient;
import peppa.core.Profile;
import peppa.core.ServerPing;

import java.nio.file.Path;
import java.util.List;

/**
 * Início: o personagem no centro com a nametag em cima (como no jogo), um pedestal brilhando na cor do modo,
 * o botão JOGAR e o seletor de versão. Nas laterais, servidores favoritos e novidades.
 */
final class HomePage implements Page {
    private static final int SCALE = 11;

    private final PeppaApp app;
    private final BorderPane root = new BorderPane();
    private final ImageView character = new ImageView();
    private final ImageView headIcon = new ImageView();
    private final Label name = new Label();
    private final Label type = new Label();
    private final Ellipse pedestal = new Ellipse(105, 20);
    private final Ellipse pedestalCore = new Ellipse(70, 11);
    private final Button play = new Button("▶   JOGAR");
    private final Button version = new Button();
    private final VBox servers = new VBox(10);
    private final VBox newsBox = new VBox(10);
    private Image skin;
    private boolean back;
    private String skinKey = "";
    private boolean newsLoaded;

    HomePage(PeppaApp app) {
        this.app = app;
        root.setPadding(new Insets(6, 34, 14, 34));

        // nametag (clique troca a conta)
        headIcon.setFitWidth(22);
        headIcon.setFitHeight(22);
        name.getStyleClass().add("nametag-name");
        type.getStyleClass().add("nametag-type");
        HBox tag = new HBox(8, headIcon, name, type);
        tag.setAlignment(Pos.CENTER);
        tag.getStyleClass().add("nametag");
        tag.setMaxWidth(Region.USE_PREF_SIZE);
        tag.setOnMouseClicked(e -> accountMenu().show(tag, Side.BOTTOM, 0, 6));
        Tooltip.install(tag, new Tooltip("Trocar de conta"));

        // personagem no pedestal
        character.setSmooth(false);
        character.setPreserveRatio(true);
        character.setOnMouseClicked(e -> spin());
        character.setStyle("-fx-cursor: hand;");
        Tooltip.install(character, new Tooltip("Clique para virar"));
        pedestalCore.setFill(Color.rgb(0, 0, 0, 0.38));
        StackPane charBox = new StackPane(pedestal, pedestalCore, character);
        StackPane.setAlignment(pedestal, Pos.BOTTOM_CENTER);
        StackPane.setAlignment(pedestalCore, Pos.BOTTOM_CENTER);
        StackPane.setMargin(pedestalCore, new Insets(0, 0, 4, 0));
        StackPane.setAlignment(character, Pos.BOTTOM_CENTER);
        StackPane.setMargin(character, new Insets(0, 0, 14, 0));
        charBox.setMinHeight(32 * SCALE + 30);
        idle();

        // jogar + versão
        play.getStyleClass().add("play");
        play.setOnAction(e -> app.play(null));
        version.getStyleClass().add("version-pill");
        version.setOnAction(e -> versionMenu().show(version, Side.TOP, 0, -8));
        Tooltip.install(version, new Tooltip("Escolher a versão"));
        Label caption = new Label("versão");
        caption.getStyleClass().add("version-caption");

        VBox center = new VBox(10, tag, charBox, play, version, caption);
        center.setAlignment(Pos.BOTTOM_CENTER);
        VBox.setMargin(play, new Insets(6, 0, 2, 0));
        root.setCenter(center);

        root.setLeft(side("Servidores favoritos", servers, "amigos", "ver todos →"));
        root.setRight(side("Novidades", newsBox, "newz", "ver tudo →"));
    }

    private VBox side(String title, VBox body, String page, String linkText) {
        Label t = new Label(title);
        t.getStyleClass().add("section-title");
        Label more = new Label(linkText);
        more.getStyleClass().add("back-link");
        more.setOnMouseClicked(e -> app.show(page));
        VBox card = new VBox(12, t, body, more);
        card.getStyleClass().add("side-card");
        card.setPrefWidth(280);
        card.setMaxWidth(280);
        VBox wrap = new VBox(card);
        wrap.setAlignment(Pos.CENTER);
        return wrap;
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void shown() {
        refreshServers();
        if (!newsLoaded) loadNews();
    }

    @Override
    public void refresh() {
        Account a = app.currentAccount();
        name.setText(a == null ? "criar conta" : a.username);
        type.setText(a == null ? "▾" : (a.isMicrosoft() ? "original ▾" : "offline ▾"));
        Profile p = app.currentProfile();
        version.setText(p == null ? "Escolher versão  ▾" : p.name + "   ·   " + p.describe() + "   ▾");
        version.setGraphic(p == null ? null : app.iconView(app.profileIcon(p), 18));
        play.setDisable(app.busy());
        Color c = app.george() ? Color.web("#3a46ff") : Color.web("#ff1654");
        pedestal.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                new Stop(0, c.deriveColor(0, 1, 1, 0.55)), new Stop(0.6, c.deriveColor(0, 1, 1, 0.18)),
                new Stop(1, Color.TRANSPARENT)));
        loadSkin(a);
    }

    // ---------------------------------------------------------------- personagem

    private void loadSkin(Account a) {
        String key = (a == null ? "" : a.uuid + "|" + a.skinPath) + "|" + app.cfg.mode;
        if (key.equals(skinKey)) return;
        skinKey = key;
        setSkin(SkinRenderer.placeholder(app.george()));
        if (a == null) return;
        app.background("peppa-skin", () -> {
            Path p = app.skins.skinFor(a);
            if (p == null) return;
            Image img = new Image(p.toUri().toString());
            if (img.isError() || img.getWidth() != 64) return;
            PeppaApp.ui(() -> {
                if (key.equals(skinKey)) setSkin(img);
            });
        });
    }

    private void setSkin(Image img) {
        skin = img;
        character.setImage(SkinRenderer.body(img, back, SCALE));
        headIcon.setImage(SkinRenderer.head(img, 4));
    }

    /** Respiração: sobe e desce devagar sobre o pedestal. */
    private void idle() {
        TranslateTransition bob = new TranslateTransition(Duration.seconds(1.9), character);
        bob.setFromY(-8);
        bob.setToY(0);
        bob.setAutoReverse(true);
        bob.setCycleCount(Animation.INDEFINITE);
        bob.setInterpolator(Interpolator.EASE_BOTH);
        bob.play();
    }

    /** Clique: o personagem gira e mostra as costas (ou a frente). */
    private void spin() {
        ScaleTransition shrink = new ScaleTransition(Duration.millis(140), character);
        shrink.setToX(0);
        shrink.setOnFinished(e -> {
            back = !back;
            if (skin != null) character.setImage(SkinRenderer.body(skin, back, SCALE));
        });
        ScaleTransition grow = new ScaleTransition(Duration.millis(140), character);
        grow.setToX(1);
        new SequentialTransition(shrink, grow).play();
    }

    // ---------------------------------------------------------------- menus

    private ContextMenu versionMenu() {
        ContextMenu m = new ContextMenu();
        Profile cur = app.currentProfile();
        for (Profile p : app.cfg.profiles) {
            MenuItem it = new MenuItem((p == cur ? "✓  " : "     ") + p.name + "   ·   " + p.describe(),
                    app.iconView(app.profileIcon(p), 18));
            it.setOnAction(e -> app.selectProfile(p));
            m.getItems().add(it);
        }
        m.getItems().add(new SeparatorMenuItem());
        MenuItem add = new MenuItem("+  Nova versão / perfil…");
        add.setOnAction(e -> app.newProfile());
        MenuItem manage = new MenuItem("⚙  Java, memória e pasta…");
        manage.setOnAction(e -> app.show("config"));
        m.getItems().addAll(add, manage);
        return m;
    }

    private ContextMenu accountMenu() {
        ContextMenu m = new ContextMenu();
        Account cur = app.currentAccount();
        for (Account a : app.cfg.accounts) {
            MenuItem it = new MenuItem((a == cur ? "✓  " : "     ") + a);
            it.setOnAction(e -> app.selectAccount(a));
            m.getItems().add(it);
        }
        if (!app.cfg.accounts.isEmpty()) m.getItems().add(new SeparatorMenuItem());
        MenuItem off = new MenuItem("+  Conta offline…");
        off.setOnAction(e -> app.addOfflineDialog());
        MenuItem msa = new MenuItem("Entrar com Microsoft");
        msa.setOnAction(e -> app.microsoftLogin());
        MenuItem manage = new MenuItem("⚙  Gerenciar contas…");
        manage.setOnAction(e -> app.show("config"));
        m.getItems().addAll(off, msa, manage);
        return m;
    }

    // ---------------------------------------------------------------- laterais

    private void refreshServers() {
        servers.getChildren().clear();
        List<Config.ServerEntry> list = app.cfg.servers;
        if (list.isEmpty()) {
            Label l = new Label("Nenhum ainda. Adicione na página amigos.");
            l.getStyleClass().add("muted");
            l.setWrapText(true);
            servers.getChildren().add(l);
            return;
        }
        for (Config.ServerEntry s : list.subList(0, Math.min(4, list.size()))) {
            Circle dot = new Circle(5);
            dot.getStyleClass().add("dot-wait");
            Label n = new Label(s.name);
            n.getStyleClass().add("item-title");
            Label info = new Label("verificando…");
            info.getStyleClass().addAll("muted", "small");
            VBox text = new VBox(1, n, info);
            HBox.setHgrow(text, Priority.ALWAYS);
            text.setMinWidth(0);
            Button join = new Button("Entrar");
            join.setMinWidth(Region.USE_PREF_SIZE);
            join.setOnAction(e -> app.play(s.address));
            HBox row = new HBox(10, dot, text, join);
            row.setAlignment(Pos.CENTER_LEFT);
            servers.getChildren().add(row);
            app.background("peppa-ping", () -> {
                ServerPing.Status st = ServerPing.ping(s.address);
                PeppaApp.ui(() -> {
                    dot.getStyleClass().setAll(st.online() ? "dot-on" : "dot-off");
                    info.setText(st.online() ? st.players() + " online · " + st.pingMs() + " ms" : "offline");
                });
            });
        }
    }

    private void loadNews() {
        newsLoaded = true;
        Label wait = new Label("Carregando…");
        wait.getStyleClass().add("muted");
        newsBox.getChildren().setAll(wait);
        app.background("peppa-news-home", () -> {
            try {
                List<NewsClient.News> list = app.news.minecraft(3);
                PeppaApp.ui(() -> {
                    newsBox.getChildren().clear();
                    for (NewsClient.News n : list) {
                        Label t = new Label(n.title());
                        t.getStyleClass().add("item-title");
                        t.setWrapText(true);
                        Label d = new Label(n.date());
                        d.getStyleClass().addAll("muted", "small");
                        VBox item = new VBox(2, t, d);
                        item.getStyleClass().add("row-card");
                        item.setStyle("-fx-cursor: hand;");
                        if (n.link() != null) item.setOnMouseClicked(e -> app.browse(n.link()));
                        newsBox.getChildren().add(item);
                    }
                });
            } catch (Exception e) {
                newsLoaded = false;
                PeppaApp.ui(() -> wait.setText("Sem conexão com as notícias."));
            }
        });
    }
}
