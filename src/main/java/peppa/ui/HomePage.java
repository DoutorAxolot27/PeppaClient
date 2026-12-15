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

import static peppa.core.I18n.t;

/**
 * Início: o personagem no centro com a nametag em cima (como no jogo), um pedestal brilhando na cor do modo,
 * o botão JOGAR e o seletor de versão. Nas laterais, servidores favoritos e novidades.
 */
final class HomePage implements Page {

    private final PeppaApp app;
    private final BorderPane root = new BorderPane();
    private static final double MODEL_H = 380;
    private final SkinView3D model3d = new SkinView3D(320, MODEL_H);
    private final ImageView headIcon = new ImageView();
    private final Label name = new Label();
    private final Label type = new Label();
    private final Ellipse pedestal = new Ellipse(105, 20);
    private final Ellipse pedestalCore = new Ellipse(70, 11);
    private final Button play = new Button("▶   " + t("home.play"));
    private final Button version = new Button();
    /** Liga/desliga o OptiFine da versão escolhida, antes de jogar. */
    private final javafx.scene.control.ToggleButton optifine = new javafx.scene.control.ToggleButton("OptiFine");
    private boolean loadingOptifine;
    private final VBox servers = new VBox(10);
    private final VBox newsBox = new VBox(10);
    private String skinKey = "";
    private boolean newsLoaded;
    /** Quadradinho e linha de cima dos cards: mudam de cor junto com o modo. */
    private final List<Region> dots = new java.util.ArrayList<>();
    private final List<VBox> cards = new java.util.ArrayList<>();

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
        Tooltip.install(tag, new Tooltip(t("home.switchAccount")));

        // personagem no pedestal
        Tooltip.install(model3d, new Tooltip(t("home.clickToTurn")));
        pedestalCore.setFill(Color.rgb(0, 0, 0, 0.38));
        StackPane charBox = new StackPane(pedestal, pedestalCore, model3d);
        StackPane.setAlignment(pedestal, Pos.BOTTOM_CENTER);
        StackPane.setAlignment(pedestalCore, Pos.BOTTOM_CENTER);
        StackPane.setMargin(pedestalCore, new Insets(0, 0, 4, 0));
        StackPane.setAlignment(model3d, Pos.BOTTOM_CENTER);
        charBox.setMinHeight(MODEL_H + 6);

        // jogar + versão
        play.getStyleClass().add("play");
        play.setOnAction(e -> {
            if (app.gameRunning()) app.stopGame();
            else app.play(null);
        });
        version.getStyleClass().add("version-pill");
        version.setOnAction(e -> versionMenu().show(version, Side.TOP, 0, -8));
        Tooltip.install(version, new Tooltip(t("home.chooseVersion")));
        Label caption = new Label(t("home.version"));
        caption.getStyleClass().add("version-caption");

        optifine.getStyleClass().add("kind-tab");
        optifine.selectedProperty().addListener((o, was, is) -> {
            Profile p = app.currentProfile();
            if (loadingOptifine || p == null) return;
            p.optifine = is;
            app.save();
            refresh();
        });
        HBox versionRow = new HBox(8, version, optifine);
        versionRow.setAlignment(Pos.CENTER);
        VBox center = new VBox(10, tag, charBox, play, versionRow, caption);
        center.setAlignment(Pos.BOTTOM_CENTER);
        VBox.setMargin(play, new Insets(6, 0, 2, 0));
        root.setCenter(center);

        root.setLeft(side(t("home.servers"), servers, "amigos", t("home.seeAll")));
        root.setRight(side(t("home.news"), newsBox, "newz", t("home.seeAll")));
        // Em monitor muito largo, as laterais não fogem para os cantos.
        root.setMaxWidth(1560);
    }

    private VBox side(String title, VBox body, String page, String linkText) {
        Label t = new Label(title);
        t.getStyleClass().add("section-title");
        Region dot = new Region();
        dot.getStyleClass().add("title-dot");
        dots.add(dot);
        HBox head = new HBox(9, dot, t);
        head.setAlignment(Pos.CENTER_LEFT);
        Label more = new Label(linkText);
        more.getStyleClass().add("back-link");
        more.setOnMouseClicked(e -> app.show(page));
        VBox card = new VBox(12, head, body, more);
        card.getStyleClass().add("side-card");
        cards.add(card);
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
        name.setText(a == null ? t("home.createAccount") : a.username);
        type.setText(a == null ? "▾" : (a.isMicrosoft() ? t("account.original") : t("account.offline")) + " ▾");
        Profile p = app.currentProfile();
        version.setText(p == null ? t("home.chooseVersion") + "  ▾" : p.name + "   ·   " + p.describe() + "   ▾");
        version.setGraphic(p == null ? null : app.iconView(app.profileIcon(p), 18));
        boolean canOf = peppa.core.OptiFine.supports(p);
        optifine.setVisible(canOf);
        optifine.setManaged(canOf);
        if (canOf) {
            loadingOptifine = true;
            optifine.setSelected(p.optifine);
            loadingOptifine = false;
            String mc = p.isLatest() ? null : p.mcVersion;
            var have = mc == null ? java.util.Optional.<peppa.core.OptiFine.Jar>empty() : peppa.core.OptiFine.find(app.dirs(), mc);
            optifine.setText(p.optifine ? "✓  OptiFine" : "OptiFine");
            optifine.setTooltip(new Tooltip(have.map(j -> t("optifine.tip.ready", j.label()))
                    .orElse(t("optifine.tip.missing"))));
        }
        // Com o jogo aberto, o botão vira ENCERRAR (vermelho).
        boolean running = app.gameRunning();
        play.setText(running ? "■   " + t("play.stop") : "▶   " + t("home.play"));
        play.getStyleClass().remove("stop");
        if (running) play.getStyleClass().add("stop");
        play.setDisable(!running && app.busy());
        Color c = app.george() ? Color.web("#3a46ff") : Color.web("#ff1654");
        String hex = app.george() ? "#3a46ff" : "#ff1654";
        for (Region d : dots) d.setStyle("-fx-background-color: " + hex + ";");
        for (VBox cd : cards) cd.setStyle("-fx-border-color: " + hex + " -line -line -line; -fx-border-width: 3 1 1 1;");
        pedestal.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                new Stop(0, c.deriveColor(0, 1, 1, 0.55)), new Stop(0.6, c.deriveColor(0, 1, 1, 0.18)),
                new Stop(1, Color.TRANSPARENT)));
        loadSkin(a);
    }

    // ---------------------------------------------------------------- personagem

    private void loadSkin(Account a) {
        String key = (a == null ? "" : a.uuid + "|" + a.skinPath + "|" + app.cfg.skinModelFor(a)) + "|" + app.cfg.mode;
        if (key.equals(skinKey)) return;
        skinKey = key;
        // Pose fixa por pessoa: vem do UUID da conta.
        long seed = a == null ? 0 : a.uuid.hashCode();
        Boolean slim = app.cfg.slimFor(a);
        setSkin(SkinRenderer.placeholder(app.george()), seed, slim);
        if (a == null) return;
        app.background("peppa-skin", () -> {
            Path p = app.skins.skinFor(a);
            if (p == null) return;
            Image img = new Image(p.toUri().toString());
            if (img.isError() || img.getWidth() != 64) return;
            PeppaApp.ui(() -> {
                if (key.equals(skinKey)) setSkin(img, seed, slim);
            });
        });
    }

    private void setSkin(Image img, long seed, Boolean slim) {
        model3d.setSkin(img, seed, slim);
        headIcon.setImage(SkinRenderer.head(img, 4));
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
        // Perfil pronto com o mod do Peppa (HUD) na 1.8.9 Forge, se ainda não tiver nenhum
        boolean hasPvp = app.cfg.profiles.stream().anyMatch(x -> x.peppaMod && peppa.core.PeppaModInstaller.supports(x));
        if (!hasPvp && peppa.core.PeppaModInstaller.bundled()) {
            MenuItem pvp = new MenuItem("+  " + t("home.menu.peppaPvp"), app.iconView(app.icon("peppa"), 18));
            pvp.setOnAction(e -> app.addPeppaPvp());
            m.getItems().add(pvp);
        }
        MenuItem add = new MenuItem("+  " + t("home.menu.newProfile"));
        add.setOnAction(e -> app.newProfile());
        MenuItem manage = new MenuItem("⚙  " + t("home.menu.profileSettings"));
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
        MenuItem off = new MenuItem("+  " + t("home.menu.offline"));
        off.setOnAction(e -> app.addOfflineDialog());
        MenuItem msa = new MenuItem(t("msa.signIn"));
        msa.setOnAction(e -> app.microsoftLogin());
        MenuItem manage = new MenuItem("⚙  " + t("home.menu.manageAccounts"));
        manage.setOnAction(e -> app.show("config"));
        m.getItems().addAll(off, msa, manage);
        return m;
    }

    // ---------------------------------------------------------------- laterais

    private void refreshServers() {
        servers.getChildren().clear();
        List<Config.ServerEntry> list = app.cfg.servers;
        if (list.isEmpty()) {
            Label l = new Label(t("home.servers.empty"));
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
            Label info = new Label(t("common.checking"));
            info.getStyleClass().addAll("muted", "small");
            VBox text = new VBox(1, n, info);
            HBox.setHgrow(text, Priority.ALWAYS);
            text.setMinWidth(0);
            Button join = new Button(t("server.join"));
            join.setMinWidth(Region.USE_PREF_SIZE);
            join.setOnAction(e -> app.joinServer(s));
            HBox row = new HBox(10, dot, text, join);
            row.setAlignment(Pos.CENTER_LEFT);
            servers.getChildren().add(row);
            app.background("peppa-ping", () -> {
                ServerPing.Status st = ServerPing.ping(s.address);
                PeppaApp.ui(() -> {
                    dot.getStyleClass().setAll(st.online() ? "dot-on" : "dot-off");
                    info.setText(st.online() ? t("server.onlineShort", String.valueOf(st.players()), String.valueOf(st.pingMs())) : t("server.offline"));
                });
            });
        }
    }

    private void loadNews() {
        newsLoaded = true;
        Label wait = new Label(t("common.loading"));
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
                        VBox text = new VBox(2, t, d);
                        text.setMinWidth(0);
                        HBox.setHgrow(text, Priority.ALWAYS);
                        HBox item = new HBox(10, text);
                        item.setAlignment(Pos.CENTER_LEFT);
                        if (n.imageUrl() != null && !n.imageUrl().isBlank()) {
                            ImageView thumb = new ImageView(new Image(n.imageUrl(), 64, 64, true, true, true));
                            thumb.setFitWidth(52);
                            thumb.setFitHeight(52);
                            thumb.setPreserveRatio(true);
                            javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(52, 52);
                            clip.setArcWidth(10);
                            clip.setArcHeight(10);
                            thumb.setClip(clip);
                            item.getChildren().add(0, thumb);
                        }
                        item.getStyleClass().add("row-card");
                        item.setStyle("-fx-cursor: hand;");
                        if (n.link() != null) item.setOnMouseClicked(e -> app.browse(n.link()));
                        newsBox.getChildren().add(item);
                    }
                });
            } catch (Exception e) {
                newsLoaded = false;
                PeppaApp.ui(() -> wait.setText(t("news.noConnection")));
            }
        });
    }
}
