package peppa.ui;

import javafx.animation.FadeTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;
import peppa.core.Account;
import peppa.core.AppInfo;
import peppa.core.Config;
import peppa.core.Dirs;
import peppa.core.GameInstaller;
import peppa.core.GameLauncher;
import peppa.core.I18n;
import peppa.core.JavaFinder;
import peppa.core.MicrosoftAuth;
import peppa.core.ModpackCreator;
import peppa.core.ModpackImporter;
import peppa.core.ModrinthClient;
import peppa.core.NewsClient;
import peppa.core.ApsoCloud;
import peppa.core.OptiFine;
import peppa.core.Profile;
import peppa.core.Progress;
import peppa.core.SkinService;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static peppa.core.I18n.t;

/**
 * Janela principal no design do autor: fundo roxo-escuro com faixas azuis, os dois quadrados de modo
 * (vermelho = Peppa, azul = George), os botões amigos/skins/Newz/modpack/config e o rodapé com os créditos.
 */
public final class PeppaApp extends Application {
    private static Dirs dirs;

    Config cfg;
    GameInstaller installer;
    GameLauncher launcher;
    ModpackImporter importer;
    ModpackCreator creator;
    SkinService skins;
    NewsClient news;
    /** Conta APSO (Supabase): amigos e status online. */
    final peppa.core.ApsoCloud cloud = new peppa.core.ApsoCloud();
    List<JavaFinder.JavaInstall> javas;
    Stage stage;
    Scene scene;
    private StackPane appRoot;
    /** Amplia tudo em telas grandes. */
    private UiScale uiScale;
    /** Fundo escolhido pela pessoa (imagem) e o painel escuro por cima dele. */
    private final BackgroundPane bgImage = new BackgroundPane();
    private final Region bgDim = new Region();
    /** Qual arquivo de fundo já está carregado (caminho + data), para não recarregar a cada ajuste. */
    private String bgLoaded = "";

    private final Map<String, Image> icons = new HashMap<>();
    private final Map<String, Page> pages = new LinkedHashMap<>();
    private final StackPane content = new StackPane();
    private final ToggleGroup nav = new ToggleGroup();
    private final Map<String, ToggleButton> navButtons = new HashMap<>();
    private final HBox peppaChip = new HBox();
    private final HBox georgeChip = new HBox();
    private final ImageView logo = new ImageView();
    private final Label modeName = new Label();
    private final Region glow = new Region();
    private Region topLine, bottomLine;
    private final Particles particles = new Particles();
    private final Label status = new Label(t("status.ready"));
    private final ProgressBar progress = new ProgressBar(0);
    private final Button updatePill = new Button();
    final TextArea logArea = new TextArea();
    private boolean busy;
    private String current = "home";

    public static void start(Dirs d) {
        dirs = d;
        Application.launch(PeppaApp.class);
    }

    Dirs dirs() {
        return dirs;
    }

    /** Barra de título do Windows na cor do launcher (o -bg do tema), em vez da faixa branca. */
    private void paintTitleBar() {
        WinTitleBar.setLight(light());
        WinTitleBar.apply(stage);
        WinTitleBar.applyToAllWindows();
    }

    @Override
    public void start(Stage stage) throws IOException {
        this.stage = stage;
        if (!peppa.core.InstanceLock.acquire(dirs)) {
            // Já tem um Peppa Client aberto nesta pasta (abrir outro faria um apagar o que o outro salvou):
            // traz o que está aberto para a frente e fecha este, sem aviso. Só avisa se o outro não responder.
            if (!peppa.core.InstanceLock.focusRunning(dirs)) {
                Alert a = new Alert(Alert.AlertType.INFORMATION, "O Peppa Client já está aberto.\n"
                        + "Peppa Client is already running.");
                a.setHeaderText("Peppa Client");
                a.showAndWait();
            }
            Platform.exit();
            System.exit(0);
            return;
        }
        // Abriram de novo: esta janela vem para a frente (e sai do minimizado).
        peppa.core.InstanceLock.listenForFocus(dirs, () -> ui(() -> {
            stage.setIconified(false);
            stage.show();
            paintTitleBar();
            stage.toFront();
            stage.requestFocus();
        }));
        try {
            startUi(stage);
        } catch (Exception | LinkageError e) {
            // Antes a janela não abria e ninguém sabia por quê.
            logError("Abrir o launcher", e);
            Alert a = new Alert(Alert.AlertType.ERROR, peppa.core.Friendly.text(e) + "\n\n" + peppa.core.Privacy.path(errorLog()));
            a.setHeaderText(t("err.startup.title"));
            a.showAndWait();
            Platform.exit();
            System.exit(1);
        }
    }

    private void startUi(Stage stage) throws IOException {
        cfg = Config.load(dirs);
        catchUnexpected();
        installer = new GameInstaller(dirs);
        launcher = new GameLauncher(dirs, installer);
        importer = new ModpackImporter(dirs, installer.downloader());
        creator = new ModpackCreator(dirs, installer.downloader(), new ModrinthClient());
        skins = new SkinService(dirs);
        news = new NewsClient(installer.downloader());
        startApsoHeartbeat();
        javas = JavaFinder.discover(dirs);
        logArea.setEditable(false);
        status.setText(t("status.ready"));

        pages.put("home", new HomePage(this));
        pages.put("amigos", new FriendsPage(this));
        pages.put("skins", new SkinsPage(this));
        pages.put("newz", new NewsPage(this));
        pages.put("modpack", new PacksPage(this));
        pages.put("config", new SettingsPage(this));

        topLine = new Region();
        topLine.getStyleClass().add("topline");
        bottomLine = new Region();
        bottomLine.getStyleClass().add("bottomline");

        // fundo: brilho na cor do modo + pixels flutuando, com a página por cima
        glow.setMouseTransparent(true);
        StackPane stageArea = new StackPane(glow, particles, content);
        VBox top = new VBox(topLine, header());
        VBox bottom = new VBox(footer(), bottomLine);
        BorderPane root = new BorderPane(stageArea, top, null, bottom, null);
        root.getStyleClass().add("app");

        // camada por cima de tudo, para a tela de boas-vindas da primeira vez
        appRoot = new StackPane(bgImage, bgDim, root);
        appRoot.getStyleClass().add("app");
        bgImage.setMouseTransparent(true);
        bgDim.setMouseTransparent(true);
        appRoot.setMaxWidth(Double.MAX_VALUE);
        uiScale = new UiScale(appRoot);
        uiScale.getStyleClass().add("app");
        scene = new Scene(uiScale, 1280, 780);
        scene.getStylesheets().addAll(css());
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) show("home");
        });
        stage.setTitle(AppInfo.NAME);
        stage.setScene(scene);
        stage.setMinWidth(1100);
        stage.setMinHeight(700);

        setMode(cfg.mode, false);
        applyEffects();
        applyBackground();
        applyScale();
        show("home");
        log(AppInfo.NAME + " " + AppInfo.VERSION + " · dados em " + dirs.root);
        background("peppa-privacy", () -> peppa.core.Privacy.scrubOldFiles(dirs));
        javas.forEach(j -> log("Java encontrado: " + j));
        // Fechou a janela principal = fecha o launcher de vez. Sem isso, uma janela que travou podia deixar o
        // programa rodando escondido, segurando a trava ("o Peppa Client já está aberto"). O jogo, se estiver
        // aberto, continua: ele é outro processo.
        stage.setOnCloseRequest(e -> shutdown());
        // Tema "do sistema": se o Windows mudou enquanto isso, acompanha quando a janela volta para a frente.
        boolean[] was = {light()};
        stage.focusedProperty().addListener((o, a, focused) -> {
            if (!focused || !"system".equals(cfg.theme) || light() == was[0]) return;
            was[0] = light();
            applyTheme();
        });
        if (cfg.needsWelcome()) appRoot.getChildren().add(welcomeScreen());
        stage.show();
        paintTitleBar();
        checkUpdate();
        if (cfg.recovered) alert(t("err.config.title"), t("err.config.text"));
    }

    /**
     * Boas-vindas da primeira vez, em duas telas no mesmo cartão:
     * 1) e-mail e senha da Conta APSO ali mesmo (com "esqueci minha senha" e "criar conta"), ou convidado;
     * 2) o nick do Minecraft (conta offline), a conta original da Microsoft, ou "agora não, só quero ver".
     */
    private Node welcomeScreen() {
        VBox card = new VBox(12);
        card.setAlignment(Pos.CENTER);
        card.getStyleClass().addAll("card", "welcome-card");
        card.setMaxSize(520, Region.USE_PREF_SIZE);
        StackPane overlay = new StackPane(card);
        overlay.getStyleClass().add("welcome-overlay");
        showWelcomeLogin(card, overlay);
        return overlay;
    }

    private ImageView welcomePig() {
        ImageView pig = new ImageView(mixedPig());
        pig.setFitWidth(80);
        pig.setFitHeight(80);
        pig.setPreserveRatio(true);
        return pig;
    }

    private static Label centered(String text, String... styles) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.setMaxWidth(440);
        l.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        l.setAlignment(Pos.CENTER);
        l.getStyleClass().addAll(styles);
        return l;
    }

    /** Tela 1: entrar na Conta APSO aqui mesmo, ou seguir como convidado. */
    private void showWelcomeLogin(VBox card, Node overlay) {
        Label title = centered(t("welcome.title"), "welcome-title");
        Label text = centered(t("welcome.text"), "muted");

        TextField email = new TextField();
        email.setPromptText("E-mail");
        email.getStyleClass().add("welcome-field");
        PasswordField pass = new PasswordField();
        pass.setPromptText(t("apso.password"));
        pass.getStyleClass().add("welcome-field");
        Button login = new Button(t("apso.login"));
        login.getStyleClass().add("btn-fill");
        login.setDefaultButton(true);
        login.setMaxWidth(Double.MAX_VALUE);
        VBox form = new VBox(8, email, pass, login);
        form.setMaxWidth(340);
        Label error = centered("", "small");
        error.setStyle("-fx-text-fill: -error;");
        error.setManaged(false);

        Hyperlink forgot = new Hyperlink(t("apso.forgot"));
        Hyperlink create = new Hyperlink(t("welcome.create"));
        Label dot = new Label("·");
        dot.getStyleClass().add("muted");
        HBox links = new HBox(4, forgot, dot, create);
        links.setAlignment(Pos.CENTER);

        Label orText = new Label(t("welcome.or"));
        orText.getStyleClass().addAll("muted", "small");
        Region lineL = new Region(), lineR = new Region();
        lineL.getStyleClass().add("welcome-divider");
        lineR.getStyleClass().add("welcome-divider");
        HBox.setHgrow(lineL, Priority.ALWAYS);
        HBox.setHgrow(lineR, Priority.ALWAYS);
        HBox or = new HBox(10, lineL, orText, lineR);
        or.setAlignment(Pos.CENTER);
        or.setMaxWidth(340);
        Button guest = new Button(t("welcome.guest"));
        guest.getStyleClass().add("welcome-guest");

        card.getChildren().setAll(welcomePig(), title, text, form, error, links, or, guest);

        login.setOnAction(e -> {
            String em = email.getText().trim();
            String pw = pass.getText();
            if (em.isEmpty() || pw.isEmpty()) {
                error.setText(t("welcome.fillBoth"));
                error.setManaged(true);
                return;
            }
            login.setDisable(true);
            error.setManaged(true);
            error.setStyle("-fx-text-fill: -muted;");
            error.setText(t("apso.loggingIn"));
            background("peppa-welcome-login", () -> {
                try {
                    ApsoCloud.Session s = cloud.signIn(em, pw);
                    ui(() -> {
                        apsoPanel().loggedIn(s);
                        // entrou: se ainda não tem conta do Minecraft no launcher, pede o nick; senão já fecha
                        if (cfg.accounts.isEmpty()) showWelcomeNick(card, overlay, s.username);
                        else closeWelcome(overlay);
                    });
                } catch (Exception ex) {
                    ui(() -> {
                        login.setDisable(false);
                        error.setStyle("-fx-text-fill: -error;");
                        error.setText(peppa.core.Friendly.text(ex));
                    });
                }
            });
        });
        forgot.setOnAction(e -> {
            String typed = email.getText().trim();
            closeWelcome(overlay);
            show("amigos");
            Platform.runLater(() -> apsoPanel().forgotDialog(typed));
        });
        create.setOnAction(e -> {
            closeWelcome(overlay);
            show("amigos");
            Platform.runLater(() -> apsoPanel().signUpDialog());
        });
        guest.setOnAction(e -> showWelcomeNick(card, overlay, null));
        Platform.runLater(email::requestFocus);
    }

    /** Tela 2: nick do Minecraft (conta offline), conta original, ou só olhar. */
    private void showWelcomeNick(VBox card, Node overlay, String suggestion) {
        Label title = centered(t("welcome.nick.title"), "welcome-title");
        Label text = centered(t("welcome.nick.text"), "muted");
        TextField nick = new TextField(suggestion == null ? "" : suggestion);
        nick.setPromptText(t("welcome.nick.prompt"));
        nick.getStyleClass().add("welcome-field");
        Button save = new Button(t("welcome.nick.save"));
        save.getStyleClass().add("btn-fill");
        save.setDefaultButton(true);
        save.setMaxWidth(Double.MAX_VALUE);
        VBox form = new VBox(8, nick, save);
        form.setMaxWidth(340);
        Label error = centered("", "small");
        error.setStyle("-fx-text-fill: -error;");
        error.setManaged(false);
        Hyperlink original = new Hyperlink(t("welcome.nick.original"));
        Button later = new Button(t("welcome.nick.later"));
        later.getStyleClass().add("welcome-guest");

        card.getChildren().setAll(welcomePig(), title, text, form, error, original, later);

        save.setOnAction(e -> {
            String n = nick.getText().trim();
            if (!Account.validName(n)) {
                error.setText(t("account.invalidName.text"));
                error.setManaged(true);
                return;
            }
            Account a = cfg.addOffline(n);
            cfg.selectedAccount = a.uuid;
            closeWelcome(overlay);
            refreshAll();
            status(t("welcome.nick.done", n));
        });
        original.setOnAction(e -> {
            closeWelcome(overlay);
            microsoftLogin();
        });
        later.setOnAction(e -> {
            closeWelcome(overlay);
            status(t("welcome.guest.done"));
        });
        Platform.runLater(nick::requestFocus);
    }

    private ApsoPanel apsoPanel() {
        return ((FriendsPage) pages.get("amigos")).apso();
    }

    private void closeWelcome(Node overlay) {
        cfg.welcomeDone = true;
        save();
        FadeTransition ft = new FadeTransition(Duration.millis(180), overlay);
        ft.setToValue(0);
        ft.setOnFinished(e -> appRoot.getChildren().remove(overlay));
        ft.play();
    }

    private static volatile boolean shuttingDown;

    private void shutdown() {
        if (shuttingDown) return;
        shuttingDown = true;
        Platform.exit();
        Thread killer = new Thread(() -> {
            try {
                Thread.sleep(3000); // tempo para salvar e avisar "offline" no Perfil APSO
            } catch (InterruptedException ignored) {
            }
            System.exit(0);
        }, "peppa-exit");
        killer.setDaemon(true);
        killer.start();
    }

    /** Folhas de estilo do tema atual: a base escura e, no claro, as trocas de cor por cima. */
    List<String> css() {
        String base = getClass().getResource("/peppa/ui/theme.css").toExternalForm();
        return light() ? List.of(base, getClass().getResource("/peppa/ui/theme-light.css").toExternalForm()) : List.of(base);
    }

    private boolean light() {
        return "light".equals(cfg.theme) || ("system".equals(cfg.theme) && WinTitleBar.systemLight());
    }

    void setTheme(String theme) {
        cfg.theme = "dark".equals(theme) ? null : theme;
        save();
        applyTheme();
    }

    /** Troca as cores de tudo que está aberto, sem remontar a interface. */
    void applyTheme() {
        List<String> css = css();
        String base = css.get(0);
        for (javafx.stage.Window w : javafx.stage.Window.getWindows()) {
            if (w.getScene() == null) continue;
            if (w.getScene().getStylesheets().contains(base)) w.getScene().getStylesheets().setAll(css);
            if (w.getScene().getRoot() instanceof javafx.scene.control.DialogPane d && d.getStylesheets().contains(base)) d.getStylesheets().setAll(css);
        }
        WinTitleBar.setLight(light());
        applyBackground();
    }

    // ================================================================= topo e rodapé

    private BorderPane header() {
        // esquerda: logo (clicar volta ao início)
        logo.setFitWidth(38);
        logo.setFitHeight(38);
        Label name = new Label(AppInfo.NAME);
        name.getStyleClass().add("logo-text");
        modeName.getStyleClass().add("logo-sub");
        HBox brand = new HBox(10, logo, new VBox(0, name, modeName));
        brand.setAlignment(Pos.CENTER_LEFT);
        brand.setStyle("-fx-cursor: hand;");
        brand.setOnMouseClicked(e -> show("home"));
        brand.setMinWidth(260);

        // centro: menu nas cores do design (vermelho, roxo, azul)
        HBox navRow = new HBox(12);
        navRow.setAlignment(Pos.CENTER);
        String[][] items = {{"amigos", t("nav.friends"), "red"}, {"skins", t("nav.skins"), "red"},
                {"newz", t("nav.news"), "purple"}, {"modpack", t("nav.modpack"), "blue"}, {"config", t("nav.config"), "blue"}};
        for (String[] it : items) {
            ToggleButton b = new ToggleButton(it[1]);
            b.getStyleClass().addAll("nav", it[2]);
            b.setToggleGroup(nav);
            b.setUserData(it[0]);
            navButtons.put(it[0], b);
            navRow.getChildren().add(b);
        }
        nav.selectedToggleProperty().addListener((o, a, b) -> {
            String target = b == null ? "home" : (String) b.getUserData();
            if (!target.equals(current)) show(target);
        });

        // direita: os dois quadrados do design viraram o seletor de modo
        modeChip(peppaChip, "peppa", "Peppa", t("mode.peppa.desc"));
        modeChip(georgeChip, "george", "George", t("mode.george.desc"));
        HBox modeSwitch = new HBox(peppaChip, georgeChip);
        modeSwitch.getStyleClass().add("mode-switch");
        modeSwitch.setMaxHeight(Region.USE_PREF_SIZE);
        updatePill.getStyleClass().add("update-pill");
        updatePill.setVisible(false);
        updatePill.setManaged(false);
        // conta em uso, sempre visível no topo (clicar troca de conta)
        chipHead.setFitWidth(22);
        chipHead.setFitHeight(22);
        chipName.getStyleClass().add("chip-name");
        chipType.getStyleClass().add("chip-type");
        HBox chipBox = new HBox(8, chipHead, new VBox(-2, chipName, chipType));
        chipBox.setAlignment(Pos.CENTER_LEFT);
        accountChip.setGraphic(chipBox);
        accountChip.getStyleClass().add("account-chip");
        accountChip.setOnAction(e -> accountMenu().show(accountChip, javafx.geometry.Side.BOTTOM, 0, 6));
        accountChip.setTooltip(new Tooltip(t("home.switchAccount")));
        // seletor de modo em cima, conta em uso logo embaixo
        accountChip.setMaxWidth(Double.MAX_VALUE);
        VBox modeAndAccount = new VBox(6, modeSwitch, accountChip);
        modeAndAccount.setAlignment(Pos.CENTER_RIGHT);
        modeAndAccount.setFillWidth(true);
        modeAndAccount.setMaxWidth(Region.USE_PREF_SIZE);
        HBox right = new HBox(modeAndAccount);
        right.setAlignment(Pos.CENTER_RIGHT);
        right.setMinWidth(Region.USE_PREF_SIZE);

        // o aviso de versão nova fica embaixo do nome: ao lado do menu ele cortava os botões
        VBox left = new VBox(5, brand, updatePill);
        left.setAlignment(Pos.CENTER_LEFT);
        BorderPane h = new BorderPane(navRow, null, right, null, left);
        h.getStyleClass().add("header");
        return h;
    }

    private void modeChip(HBox chip, String mode, String text, String tip) {
        Region dot = new Region();
        dot.getStyleClass().addAll("mode-dot", mode);
        chip.getChildren().setAll(dot, new Label(text));
        chip.getStyleClass().addAll("mode-chip", mode);
        Tooltip.install(chip, new Tooltip(tip));
        chip.setOnMouseClicked(e -> setMode(mode, true));
    }

    private StackPane footer() {
        Label credits = new Label(AppInfo.NAME + " v" + AppInfo.VERSION + "  ·  " + t("footer.madeBy", AppInfo.AUTHOR)
                + "  ·  " + AppInfo.STUDIO);
        Hyperlink gh = new Hyperlink("GitHub");
        gh.setOnAction(e -> browse(AppInfo.REPO_URL));
        Hyperlink site = new Hyperlink(t("footer.site"));
        site.setOnAction(e -> browse(AppInfo.SITE_URL));
        Label legal = new Label(t("footer.legal"));
        status.getStyleClass().add("status-text");
        status.setMinWidth(0);
        progress.setPrefWidth(160);
        progress.setPrefHeight(8);
        progress.setVisible(false);
        // Três partes que não se empurram: créditos à esquerda, status no meio da janela, aviso à direita.
        for (Hyperlink h : List.of(site, gh)) h.setPadding(javafx.geometry.Insets.EMPTY);
        HBox left = new HBox(12, credits, site, gh);
        left.setAlignment(Pos.CENTER_LEFT);
        left.setMaxWidth(Region.USE_PREF_SIZE);
        HBox center = new HBox(10, progress, status);
        center.setAlignment(Pos.CENTER);
        center.setMaxWidth(420);
        legal.setMaxWidth(Region.USE_PREF_SIZE);
        StackPane f = new StackPane(center, left, legal);
        StackPane.setAlignment(left, Pos.CENTER_LEFT);
        StackPane.setAlignment(legal, Pos.CENTER_RIGHT);
        StackPane.setAlignment(center, Pos.CENTER);
        f.setMinHeight(30);
        f.getStyleClass().add("footer");
        return f;
    }

    void show(String name) {
        Page p = pages.get(name);
        if (p == null) return;
        Page before = pages.get(current);
        if (before != null && before != p) before.hidden();
        String previous = current;
        current = name;
        // O tema segue a cor do botão: Amigos e Skins são da Peppa; Modpacks e Configurações, do George;
        // NewZ (roxo, das duas) ganha o porco meio a meio.
        String pageMode = PAGE_MODE.get(name);
        if ("newz".equals(name)) applyMixedLook();
        else if (pageMode != null && !pageMode.equals(cfg.mode)) setMode(pageMode, true);
        else if ("newz".equals(previous)) setMode(cfg.mode, false); // saiu do NewZ: volta o visual do modo
        ToggleButton b = navButtons.get(name);
        if (b == null) nav.selectToggle(null);
        else if (!b.isSelected()) b.setSelected(true);
        Node n = p.node();
        // As páginas ficam montadas e só aparecem/somem: tirar e pôr de volta na tela refazia o estilo
        // de tudo (com 100+ skins no guarda-roupa, isso travava a troca de página).
        if (!content.getChildren().contains(n)) content.getChildren().add(n);
        for (Node c : content.getChildren()) {
            boolean on = c == n;
            c.setVisible(on);
            c.setManaged(on);
        }
        FadeTransition ft = new FadeTransition(Duration.millis(160), n);
        ft.setFromValue(0.2);
        ft.setToValue(1);
        ft.play();
        p.shown();
    }

    /** Botão "← Início" que fica em cima do título de cada página. */
    Button backButton() {
        Button b = new Button("←  " + t("nav.home"));
        b.getStyleClass().add("back-btn");
        b.setTooltip(new Tooltip(t("nav.home.tip")));
        b.setOnAction(e -> show("home"));
        return b;
    }

    /** Cabeçalho padrão das páginas: "← Início" em cima, título colorido e traço de destaque. */
    VBox pageHeader(String title, String color, Node... right) {
        Label tl = new Label(title);
        tl.getStyleClass().addAll("page-title", color);
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox row = new HBox(16, tl, gap);
        row.getChildren().addAll(right);
        row.setAlignment(Pos.CENTER_LEFT);
        Region accent = new Region();
        accent.getStyleClass().addAll("page-accent", color);
        return new VBox(6, backButton(), row, accent);
    }

    /** Troca o idioma e reabre a janela já traduzida. */
    void changeLanguage(String code) {
        if (code.equals(cfg.language)) return;
        cfg.language = code;
        save();
        I18n.set(code);
        try {
            // Remonta a interface na mesma janela: só o conteúdo troca, sem fechar e abrir.
            particles.stop();
            PeppaApp fresh = new PeppaApp();
            fresh.start(stage);
            fresh.show("config");
        } catch (IOException e) {
            alert(t("common.error.title"), peppa.core.Friendly.text(e));
        }
    }

    void setMode(String mode, boolean persist) {
        Profile cur = cfg.profileForMode(cfg.mode);
        if (persist && cur != null) cfg.lastProfileByMode.put(cfg.mode, cur.id);
        cfg.mode = mode;
        boolean peppa = "peppa".equals(mode);
        peppaChip.getStyleClass().remove("active");
        georgeChip.getStyleClass().remove("active");
        (peppa ? peppaChip : georgeChip).getStyleClass().add("active");
        modeName.setText(t(peppa ? "mode.peppa.desc" : "mode.george.desc"));
        logo.setImage(icon(peppa ? "peppa" : "george"));
        stage.getIcons().setAll(icon(peppa ? "peppa" : "george"));
        glow.setStyle("-fx-background-color: radial-gradient(center 50% 42%, radius 60%, "
                + (peppa ? "rgba(255,22,84,0.20)" : "rgba(58,70,255,0.26)") + " 0%, rgba(127,71,255,0.07) 45%, transparent 100%);");
        particles.setMode(!peppa);
        lineColor(peppa ? "-red" : "-blue");
        if (persist) save();
        refreshAll();
    }

    boolean george() {
        return "george".equals(cfg.mode);
    }

    void refreshAll() {
        for (Page p : pages.values()) p.refresh();
        updateAccountChip();
    }

    private final Button accountChip = new Button();
    private final ImageView chipHead = new ImageView();
    private final Label chipName = new Label();
    private final Label chipType = new Label();
    private String chipKey = "";

    /** Atualiza o rosto, o nome e o tipo da conta no topo. */
    private void updateAccountChip() {
        Account a = currentAccount();
        chipName.setText(a == null ? t("home.createAccount") : a.username);
        chipType.setText(a == null ? "" : a.isMicrosoft() ? t("account.original") : t("account.offline"));
        String key = a == null ? "" : a.uuid + "|" + a.skinPath;
        if (key.equals(chipKey)) return;
        chipKey = key;
        chipHead.setImage(SkinRenderer.head(SkinRenderer.placeholder(george()), 4));
        if (a == null) return;
        background("peppa-chip-skin", () -> {
            Path p = skins.skinFor(a);
            if (p == null) return;
            Image img = new Image(p.toUri().toString());
            if (img.isError() || img.getWidth() != 64) return;
            ui(() -> {
                if (key.equals(chipKey)) chipHead.setImage(SkinRenderer.head(img, 4));
            });
        });
    }

    /** Menu de contas (usado no topo e na nametag do início). */
    javafx.scene.control.ContextMenu accountMenu() {
        var m = new javafx.scene.control.ContextMenu();
        Account cur = currentAccount();
        for (Account a : cfg.accounts) {
            var it = new javafx.scene.control.MenuItem((a == cur ? "✓  " : "     ") + a);
            it.setOnAction(e -> selectAccount(a));
            m.getItems().add(it);
        }
        if (!cfg.accounts.isEmpty()) m.getItems().add(new javafx.scene.control.SeparatorMenuItem());
        var off = new javafx.scene.control.MenuItem("+  " + t("home.menu.offline"));
        off.setOnAction(e -> addOfflineDialog());
        var msa = new javafx.scene.control.MenuItem(t("msa.signIn"));
        msa.setOnAction(e -> microsoftLogin());
        var manage = new javafx.scene.control.MenuItem("⚙  " + t("home.menu.manageAccounts"));
        manage.setOnAction(e -> show("config"));
        m.getItems().addAll(off, msa, manage);
        return m;
    }

    // ================================================================= seleção atual

    Profile currentProfile() {
        return cfg.profileForMode(cfg.mode);
    }

    void selectProfile(Profile p) {
        if (p == null) return;
        // O tema acompanha o que foi escolhido: modpacks e versões com mods são do George (azul);
        // vanilla e o Peppa PvP são da Peppa (vermelho).
        String target = modeFor(p);
        cfg.lastProfileByMode.put(target, p.id);
        if (!target.equals(cfg.mode)) {
            setMode(target, true);
            return; // setMode já salva e redesenha
        }
        save();
        refreshAll();
    }

    /** "george" para modpacks e perfis com loader (menos o Peppa PvP, que é do PvP); "peppa" para o resto. */
    static String modeFor(Profile p) {
        boolean george = p.source != null || (p.hasLoader() && !p.peppaMod);
        return george ? "george" : "peppa";
    }

    /** Tema de cada página (pela cor do botão no topo). */
    private static final Map<String, String> PAGE_MODE = Map.of("amigos", "peppa", "skins", "peppa",
            "modpack", "george", "config", "george");

    private Image mixedPig;

    /** Porco meio a meio: metade esquerda da Peppa (vermelho) e metade direita do George (azul). */
    Image mixedPig() {
        if (mixedPig != null) return mixedPig;
        Image a = icon("peppa");
        Image b = icon("george");
        int w = (int) Math.min(a.getWidth(), b.getWidth());
        int h = (int) Math.min(a.getHeight(), b.getHeight());
        javafx.scene.image.WritableImage out = new javafx.scene.image.WritableImage(w, h);
        var pa = a.getPixelReader();
        var pb = b.getPixelReader();
        var pw = out.getPixelWriter();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) pw.setArgb(x, y, x < w / 2 ? pa.getArgb(x, y) : pb.getArgb(x, y));
        }
        mixedPig = out;
        return out;
    }

    /** NewZ (roxo, das duas): porco meio a meio e brilho roxo, sem trocar o modo nem a versão escolhida. */
    private void applyMixedLook() {
        logo.setImage(mixedPig());
        modeName.setText(t("mode.both.desc"));
        glow.setStyle("-fx-background-color: radial-gradient(center 50% 42%, radius 60%, "
                + "rgba(127,71,255,0.24) 0%, rgba(127,71,255,0.07) 45%, transparent 100%);");
        particles.setMixed();
        lineColor("-purple");
    }

    /** As faixas de cima e de baixo: uma cor sólida, a do modo (vermelho Peppa, azul George, roxo no NewZ). */
    private void lineColor(String color) {
        String css = "-fx-background-color: " + color + ";";
        if (topLine != null) topLine.setStyle(css);
        if (bottomLine != null) bottomLine.setStyle(css);
    }

    /** Fundo animado (pixels subindo + brilho atrás do personagem): desligado por padrão, liga em Configurações. */
    void applyEffects() {
        boolean on = cfg.effects();
        glow.setVisible(on);
        if (on) particles.start();
        else particles.stop();
    }

    /** Tamanho da interface: 0 = automático (cresce com a janela), ou 1.0 / 1.25 / 1.5 / 1.75 / 2.0. */
    void applyScale() {
        if (uiScale != null) uiScale.setManual(cfg.uiScale == null ? 0 : cfg.uiScale);
    }

    void setUiScale(double s) {
        cfg.uiScale = s <= 0 ? null : s;
        save();
        applyScale();
    }

    /** Fundo personalizado: a imagem cobre a janela e um painel escuro por cima deixa tudo legível. */
    void applyBackground() {
        Path img = cfg.backgroundImage == null ? null : dirs.root.resolve(cfg.backgroundImage);
        boolean on = img != null && Files.isRegularFile(img);
        bgImage.setVisible(on);
        bgDim.setVisible(on);
        if (on) {
            String key;
            try {
                key = img + "|" + Files.getLastModifiedTime(img).toMillis();
            } catch (IOException e) {
                key = img.toString();
            }
            if (!key.equals(bgLoaded)) {
                bgLoaded = key;
                bgImage.setImage(new Image(img.toUri().toString()));
            }
            bgImage.setPlacement(cfg.bgX == null ? 0.5 : cfg.bgX, cfg.bgY == null ? 0.5 : cfg.bgY,
                    cfg.bgZoom == null ? 1 : cfg.bgZoom);
            double a = cfg.backgroundDim() / 100.0;
            bgDim.setStyle(String.format(java.util.Locale.ROOT, "-fx-background-color: rgba(%s,%.2f);", light() ? "246,240,250" : "18,8,22", a));
        }
        // com imagem, o fundo roxo liso sai da frente
        for (javafx.scene.Node n : List.of(appRoot, appRoot.getChildren().get(2))) {
            if (on) n.getStyleClass().remove("app");
            else if (!n.getStyleClass().contains("app")) n.getStyleClass().add("app");
        }
    }

    /**
     * Ajustar o fundo ao vivo: a interface some, fica só a imagem. Arrastar move, a roda do mouse (ou o controle)
     * dá zoom. "Pronto" salva; "Cancelar" volta como estava.
     */
    void adjustBackground() {
        if (!bgImage.hasImage()) {
            chooseBackground();
            if (!bgImage.hasImage()) return;
        }
        Node ui = appRoot.getChildren().get(2);
        double ox = bgImage.px(), oy = bgImage.py(), oz = bgImage.zoom();
        ui.setVisible(false);

        javafx.scene.control.Slider zoom = new javafx.scene.control.Slider(1, 4, oz);
        zoom.setPrefWidth(220);
        zoom.valueProperty().addListener((o, was, is) -> bgImage.setPlacement(bgImage.px(), bgImage.py(), is.doubleValue()));
        Label tip = new Label(t("settings.bg.adjustTip"));
        tip.setWrapText(true);
        Button center = new Button(t("settings.bg.center"));
        center.setOnAction(e -> {
            zoom.setValue(1);
            bgImage.setPlacement(0.5, 0.5, 1);
        });
        Button cancel = new Button(t("common.cancel"));
        Button done = new Button(t("settings.bg.done"));
        done.getStyleClass().add("btn-fill");
        Label zl = new Label(t("settings.bg.zoom"));
        HBox bar = new HBox(12, zl, zoom, center, cancel, done);
        bar.setAlignment(Pos.CENTER);
        VBox panel = new VBox(10, tip, bar);
        panel.setAlignment(Pos.CENTER);
        panel.getStyleClass().add("card");
        panel.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

        // camada que pega o mouse em cima da imagem
        StackPane layer = new StackPane(panel);
        StackPane.setAlignment(panel, Pos.BOTTOM_CENTER);
        StackPane.setMargin(panel, new javafx.geometry.Insets(0, 0, 40, 0));
        layer.setStyle("-fx-cursor: move;");
        panel.setStyle("-fx-cursor: default;");
        double[] start = new double[4];
        layer.setOnMousePressed(e -> {
            start[0] = e.getX();
            start[1] = e.getY();
            start[2] = bgImage.px();
            start[3] = bgImage.py();
        });
        layer.setOnMouseDragged(e -> {
            // a imagem acompanha o mouse: quanto ela passa da janela é o que dá para andar
            double extraW = bgImage.shownWidth() - bgImage.getWidth();
            double extraH = bgImage.shownHeight() - bgImage.getHeight();
            double nx = extraW > 1 ? start[2] - (e.getX() - start[0]) / extraW : 0.5;
            double ny = extraH > 1 ? start[3] - (e.getY() - start[1]) / extraH : 0.5;
            bgImage.setPlacement(nx, ny, bgImage.zoom());
        });
        layer.setOnScroll(e -> zoom.setValue(BackgroundPane.clamp(zoom.getValue() * (e.getDeltaY() > 0 ? 1.08 : 1 / 1.08), 1, 4)));
        appRoot.getChildren().add(layer);

        Runnable close = () -> {
            appRoot.getChildren().remove(layer);
            ui.setVisible(true);
        };
        done.setOnAction(e -> {
            cfg.bgX = bgImage.px();
            cfg.bgY = bgImage.py();
            cfg.bgZoom = bgImage.zoom();
            save();
            close.run();
        });
        cancel.setOnAction(e -> {
            bgImage.setPlacement(ox, oy, oz);
            close.run();
        });
    }

    void chooseBackground() {
        FileChooser fc = new FileChooser();
        fc.setTitle(t("settings.bg.choose"));
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(t("settings.bg.images"), "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
        File f = fc.showOpenDialog(stage);
        if (f == null) return;
        try {
            String name = f.getName().toLowerCase();
            String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')) : ".png";
            // apaga o fundo antigo e copia o novo para a pasta do launcher (o original pode ser movido depois)
            if (cfg.backgroundImage != null) Files.deleteIfExists(dirs.root.resolve(cfg.backgroundImage));
            String dest = "background" + ext;
            Files.copy(f.toPath(), dirs.root.resolve(dest), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            cfg.backgroundImage = dest;
            cfg.bgX = cfg.bgY = cfg.bgZoom = null;
            save();
            applyBackground();
        } catch (IOException e) {
            alert(t("common.error.title"), peppa.core.Friendly.text(e));
        }
    }

    void removeBackground() {
        try {
            if (cfg.backgroundImage != null) Files.deleteIfExists(dirs.root.resolve(cfg.backgroundImage));
        } catch (IOException ignored) {
        }
        cfg.backgroundImage = null;
        save();
        applyBackground();
    }

    void setBackgroundDim(int pct) {
        cfg.backgroundDim = pct;
        save();
        applyBackground();
    }

    private Stage logWindow;

    /** Janela separada só com o log, que acompanha o que o jogo escreve. */
    void openLogWindow() {
        if (logWindow != null) {
            logWindow.show();
            logWindow.toFront();
            return;
        }
        TextArea area = new TextArea(logArea.getText());
        area.setEditable(false);
        area.setWrapText(false);
        area.getStyleClass().add("log-area");
        logArea.textProperty().addListener((o, was, is) -> {
            if (is.startsWith(area.getText())) area.appendText(is.substring(area.getText().length()));
            else area.setText(is);
        });
        Button copy = new Button(t("settings.log.copy"));
        copy.setOnAction(e -> copyLog());
        Button folder = new Button(t("settings.log.folder"));
        folder.setOnAction(e -> openPath(dirs.logs()));
        HBox bar = new HBox(8, copy, folder);
        bar.setPadding(new javafx.geometry.Insets(10));
        BorderPane pane = new BorderPane(area, null, null, bar, null);
        pane.getStyleClass().add("app");
        Scene sc = new Scene(pane, 900, 520);
        sc.getStylesheets().addAll(css());
        logWindow = new Stage();
        logWindow.initOwner(stage);
        logWindow.setTitle(AppInfo.NAME + " · " + t("settings.log"));
        logWindow.getIcons().setAll(stage.getIcons());
        logWindow.setScene(sc);
        logWindow.show();
    }

    void copyLog() {
        javafx.scene.input.ClipboardContent c = new javafx.scene.input.ClipboardContent();
        c.putString(logArea.getText());
        javafx.scene.input.Clipboard.getSystemClipboard().setContent(c);
        status(t("settings.log.copied"));
    }

    void setEffects(boolean on) {
        cfg.effects = on;
        save();
        applyEffects();
    }

    Account currentAccount() {
        return cfg.selectedAccountOrFirst();
    }

    void selectAccount(Account a) {
        if (a == null) return;
        cfg.selectedAccount = a.uuid;
        save();
        refreshAll();
    }

    // ================================================================= jogar

    boolean busy() {
        return busy;
    }

    /** Jogo aberto agora pelo launcher (null = nenhum). */
    private volatile GameLauncher.Launched running;

    boolean gameRunning() {
        return running != null && running.process().isAlive();
    }

    /** O jogo que a pessoa mandou encerrar: ele sai com código de erro, mas não é um problema. */
    private volatile GameLauncher.Launched stopped;

    /** Fecha o jogo à força, depois de avisar o risco. */
    void stopGame() {
        GameLauncher.Launched l = running;
        if (l == null || !l.process().isAlive()) return;
        if (!confirm(t("play.stop.title"), t("play.stop.text"))) return;
        stopped = l;
        l.process().descendants().forEach(ProcessHandle::destroyForcibly);
        l.process().destroyForcibly();
        status(t("play.stopped"));
    }

    void play(String joinServer) {
        play(joinServer, currentProfile());
    }

    /** Entra num servidor favorito com a versão escolhida para ele (ou a padrão dos servidores). */
    void joinServer(Config.ServerEntry s) {
        Profile p = cfg.serverProfile(s);
        play(s.address, p);
    }

    void play(String joinServer, Profile p) {
        if (busy) return;
        Account a = currentAccount();
        if (p == null) {
            alert(t("play.noProfile.title"), t("play.noProfile.text"));
            return;
        }
        if (a == null) {
            alert(t("play.noAccount.title"), t("play.noAccount.text"));
            return;
        }
        setBusy(true);
        Progress pr = progress();
        background("peppa-play", () -> {
            try {
                cfg.refreshIfMicrosoft(a, dirs, pr);
                String id = installer.ensureInstalled(p, pr);
                AtomicBoolean warned = new AtomicBoolean();
                peppa.core.CrashReason crash = new peppa.core.CrashReason();
                GameLauncher.Launched l = launcher.launch(p, a, id, joinServer, pr, line -> {
                    log(line);
                    crash.accept(line);
                    if (GameLauncher.isModLoadingError(line) && !warned.getAndSet(true)) {
                        status(t("play.modError"));
                    }
                });
                running = l;
                ui(() -> {
                    progressDone();
                    status(t("play.opened", String.valueOf(l.java().major()))
                            + (joinServer == null ? "" : "  ·  " + t("play.joining", joinServer)));
                    refreshAll(); // JOGAR vira ENCERRAR
                    if (Boolean.TRUE.equals(cfg.logOnLaunch)) openLogWindow();
                });
                l.process().onExit().thenAcceptAsync(proc -> {
                    try {
                        l.outputDone().get(3, java.util.concurrent.TimeUnit.SECONDS); // as últimas linhas dizem o motivo
                    } catch (Exception ignored) {
                    }
                    ui(() -> {
                        boolean forced = l == stopped;
                        running = null;
                        setBusy(false);
                        if (proc.exitValue() == 0 || forced) {
                            if (!forced) status(t("play.closedOk"));
                            return;
                        }
                        String why = crash.text(proc.exitValue());
                        status(t("crash.title"));
                        problem(t("crash.title"), why, l.log(), null);
                    });
                });
            } catch (OptiFine.MissingException e) {
                // OptiFine ligado, mas não existe para essa versão ou o site não deixou baixar
                ui(() -> {
                    progressDone();
                    setBusy(false);
                    askOptiFine(e, joinServer, p);
                });
            } catch (Throwable e) { // Error também: senão o botão JOGAR ficava travado para sempre
                logError("Abrir o jogo", e);
                ui(() -> {
                    String why = peppa.core.Friendly.text(e);
                    progressDone();
                    setBusy(false);
                    status(why);
                    problem(t("err.play.title"), why, errorLog(), () -> play(joinServer, p));
                });
            }
        });
    }

    /**
     * O OptiFine não baixou sozinho: dá para baixar pelo navegador ou escolher o arquivo.
     * Também dá para jogar sem OptiFine desta vez (ou desligar).
     */
    private void askOptiFine(OptiFine.MissingException miss, String joinServer, Profile p) {
        String mc = miss.mc;
        // Já está na pasta Downloads (baixado antes)? Usa direto, sem perguntar nada.
        var already = OptiFine.findDownloaded(OptiFine.downloadsFolder(), mc);
        if (already.isPresent()) {
            importOptiFineAndPlay(already.get(), mc, joinServer, p);
            return;
        }
        ButtonType download = new ButtonType(t("optifine.download"));
        ButtonType choose = new ButtonType(t("optifine.choose"));
        ButtonType without = new ButtonType(t("optifine.playWithout"));
        Alert a = miss.exists
                ? new Alert(Alert.AlertType.INFORMATION, t("optifine.missing.text", mc), download, choose, without, ButtonType.CANCEL)
                : new Alert(Alert.AlertType.INFORMATION, t("optifine.unavailable", mc), without, ButtonType.CANCEL);
        a.setTitle("OptiFine");
        a.setHeaderText(t("optifine.missing.header", mc));
        style(a);
        ((Button) a.getDialogPane().lookupButton(miss.exists ? download : without)).setDefaultButton(true);
        var r = a.showAndWait();
        if (r.isEmpty() || r.get() == ButtonType.CANCEL) return;
        if (r.get() == download) {
            downloadOptiFine(mc, joinServer, p);
            return;
        }
        if (r.get() == without) {
            p.optifine = false;
            save();
            refreshAll();
            play(joinServer, p);
            return;
        }
        if (r.get() == choose) {
            FileChooser fc = new FileChooser();
            fc.setTitle(t("optifine.choose"));
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("OptiFine (.jar)", "*.jar"));
            File home = new File(System.getProperty("user.home"), "Downloads");
            if (home.isDirectory()) fc.setInitialDirectory(home);
            File f = fc.showOpenDialog(stage);
            if (f == null) return;
            importOptiFineAndPlay(f.toPath(), mc, joinServer, p);
        }
    }

    private void importOptiFineAndPlay(java.nio.file.Path file, String mc, String joinServer, Profile p) {
        try {
            OptiFine.Jar j = OptiFine.importJar(dirs, file);
            if (!j.mc().equals(mc)) {
                alert("OptiFine", t("optifine.wrongVersion", j.mc(), mc));
                return;
            }
            status(t("optifine.imported", j.label()));
            play(joinServer, p);
        } catch (Exception e) {
            alert("OptiFine", peppa.core.Friendly.text(e));
        }
    }

    /** Aumenta a cada pedido: um download novo (ou fechar o launcher) cancela a espera anterior. */
    private final java.util.concurrent.atomic.AtomicInteger optifineWait = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * Abre a página oficial do arquivo certo (a pessoa só clica em Download lá) e fica olhando a pasta
     * Downloads: quando o arquivo chega, importa e abre o jogo sozinho.
     */
    private void downloadOptiFine(String mc, String joinServer, Profile p) {
        int my = optifineWait.incrementAndGet();
        status(t("optifine.searching", mc));
        background("peppa-optifine", () -> {
            String page;
            try {
                page = OptiFine.filePage(mc);
            } catch (Exception e) {
                page = null;
            }
            if (page == null) {
                // sem internet ou sem OptiFine para essa versão: abre a lista para a pessoa ver
                ui(() -> {
                    browse(OptiFine.downloadPage());
                    status(t("optifine.notListed", mc));
                });
            } else {
                String link = page;
                ui(() -> {
                    browse(link);
                    status(t("optifine.waiting", mc));
                });
            }
            long deadline = System.currentTimeMillis() + 20 * 60_000L;
            while (System.currentTimeMillis() < deadline && optifineWait.get() == my) {
                var found = OptiFine.findDownloaded(OptiFine.downloadsFolder(), mc);
                if (found.isPresent()) {
                    ui(() -> {
                        if (optifineWait.get() == my) importOptiFineAndPlay(found.get(), mc, joinServer, p);
                    });
                    return;
                }
                try {
                    Thread.sleep(1500);
                } catch (InterruptedException e) {
                    return;
                }
            }
            if (optifineWait.get() == my) ui(() -> status(t("optifine.gaveUp")));
        });
    }

    private void setBusy(boolean b) {
        busy = b;
        refreshAll();
    }

    // ================================================================= contas

    void addOfflineDialog() {
        TextInputDialog d = new TextInputDialog();
        style(d);
        d.setTitle(t("account.offline.title"));
        d.setHeaderText(t("account.offline.header"));
        d.setContentText(t("account.offline.name"));
        d.showAndWait().ifPresent(name -> {
            if (!Account.validName(name.trim())) {
                alert(t("account.invalidName.title"), t("account.invalidName.text"));
                return;
            }
            selectAccount(cfg.addOffline(name.trim()));
        });
    }

    void removeAccount(Account a) {
        if (!confirm(t("account.remove.title"), t("account.remove.text", a.username))) return;
        cfg.accounts.remove(a);
        if (a.uuid.equals(cfg.selectedAccount)) cfg.selectedAccount = null;
        save();
        refreshAll();
    }

    void microsoftLogin() {
        if (cfg.msaClientId() == null || cfg.msaClientId().isBlank()) {
            TextInputDialog d = new TextInputDialog();
            style(d);
            d.setTitle(t("msa.title"));
            d.setHeaderText(t("msa.clientId.header"));
            d.setContentText("Client ID:");
            var r = d.showAndWait();
            if (r.isEmpty() || r.get().isBlank()) return;
            cfg.msaClientId = r.get().trim();
            save();
        }
        MicrosoftAuth auth = new MicrosoftAuth(cfg.msaClientId());
        AtomicBoolean cancelled = new AtomicBoolean();

        Stage dlg = new Stage();
        dlg.initOwner(stage);
        dlg.initModality(Modality.WINDOW_MODAL);
        dlg.setTitle(t("msa.signIn"));
        Label msg = new Label(t("msa.requesting"));
        msg.setWrapText(true);
        Label code = new Label("");
        code.setStyle("-fx-font-family: Consolas; -fx-font-size: 34px; -fx-font-weight: bold; -fx-text-fill: -purple-hi;");
        Button open = new Button(t("msa.openBrowser"));
        Button copy = new Button(t("msa.copyCode"));
        Button cancel = new Button(t("common.cancel"));
        open.setDisable(true);
        copy.setDisable(true);
        cancel.setOnAction(e -> {
            cancelled.set(true);
            dlg.close();
        });
        dlg.setOnHidden(e -> cancelled.set(true));
        VBox box = new VBox(16, msg, code, new HBox(8, open, copy, cancel));
        box.setPadding(new Insets(22));
        box.setPrefWidth(460);
        box.getStyleClass().add("app");
        Scene s = new Scene(box);
        s.getStylesheets().addAll(css());
        dlg.setScene(s);
        dlg.show();

        background("peppa-msa", () -> {
            try {
                MicrosoftAuth.DeviceCode dc = auth.start();
                ui(() -> {
                    msg.setText(t("msa.steps", dc.verificationUri()));
                    code.setText(dc.userCode());
                    open.setDisable(false);
                    copy.setDisable(false);
                    open.setOnAction(e -> browse(dc.verificationUri()));
                    copy.setOnAction(e -> copyText(dc.userCode()));
                });
                Account a = auth.waitForLogin(dc, cancelled::get, progress());
                cfg.putMicrosoft(a);
                cfg.save(dirs);
                ui(() -> {
                    progressDone();
                    status(t("msa.added", a.username));
                    dlg.close();
                    refreshAll();
                });
            } catch (Exception e) {
                if (cancelled.get()) return;
                log("Login Microsoft: " + e.getMessage());
                ui(() -> {
                    progressDone();
                    msg.setText(t("msa.failed", peppa.core.Friendly.text(e)));
                    code.setText("");
                });
            }
        });
    }

    // ================================================================= perfis e modpacks

    void newProfile() {
        String def = george() ? "Fabric" : "Forge";
        NewProfileDialog d = new NewProfileDialog(stage, installer, t("profile.new.title"), t("profile.new.defaultName"), def);
        style(d);
        d.showAndWait().ifPresent(r -> {
            Profile p = new Profile();
            p.name = cfg.uniqueProfileName(r.name());
            p.id = cfg.uniqueProfileId(r.name());
            p.mcVersion = r.mc();
            p.loader = r.loader();
            p.loaderVersion = r.loaderVersion().isBlank() ? null : r.loaderVersion();
            p.mode = cfg.mode;
            p.maxMemoryMb = JavaFinder.guessRequired(r.mc()) >= 17 ? 4096 : 2048;
            cfg.profiles.add(p);
            selectProfile(p);
            status(t("profile.created", p.name, p.describe()));
        });
    }

    void removeProfile(Profile p) {
        if (!confirm(t("profile.remove.title"), t("profile.remove.text", p.name, p.gameDir(dirs).toString()))) return;
        cfg.profiles.remove(p);
        cfg.lastProfileByMode.values().removeIf(p.id::equals);
        // A pasta fica (com mundos e configs), mas a cópia do perfil sai: senão ele voltaria ao abrir o launcher.
        try {
            Files.deleteIfExists(p.gameDir(dirs).resolve(Config.PROFILE_FILE));
        } catch (IOException ignored) {
        }
        save();
        refreshAll();
    }

    void chooseModpack() {
        FileChooser fc = new FileChooser();
        fc.setTitle(t("pack.choose"));
        fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Modpacks (.zip, .mrpack)", "*.zip", "*.mrpack"),
                new FileChooser.ExtensionFilter(t("common.allFiles"), "*.*"));
        File f = fc.showOpenDialog(stage);
        if (f != null) importModpack(f.toPath());
    }

    void importModpack(Path file) {
        if (busy) return;
        Profile base = null;
        try {
            if (ModpackImporter.detect(file) == ModpackImporter.Source.ZIP) {
                List<Profile> bases = cfg.profiles.stream().filter(p -> p.source == null).toList();
                ChoiceDialog<Profile> d = new ChoiceDialog<>(bases.isEmpty() ? null : bases.get(bases.size() - 1), bases);
                style(d);
                d.setTitle(t("pack.zip.title"));
                d.setHeaderText(t("pack.zip.header"));
                var r = d.showAndWait();
                if (r.isEmpty()) return;
                base = r.get();
            }
        } catch (IOException e) {
            alert(t("pack.invalid.title"), t("pack.invalid.text", peppa.core.Friendly.text(e)));
            return;
        }
        setBusy(true);
        Profile fb = base;
        Progress pr = progress();
        background("peppa-import", () -> {
            try {
                ModpackImporter.Result r = importer.importPack(file, cfg, fb, pr);
                ui(() -> {
                    progressDone();
                    setBusy(false);
                    status(t("pack.imported", r.profile().name, r.source().label));
                    if (!r.manual().isEmpty()) showManual(r);
                });
            } catch (Throwable e) {
                logError("Importar modpack", e);
                ui(() -> {
                    String why = peppa.core.Friendly.text(e);
                    progressDone();
                    setBusy(false);
                    status(why);
                    problem(t("err.import.title"), why, errorLog(), () -> importModpack(file));
                });
            }
        });
    }

    /** Technic ou ATLauncher: cola o link (ou o nome) do modpack e o launcher baixa tudo. */
    void importModpackLink() {
        if (busy) return;
        // Uma janela só para qualquer plataforma: cola o link/nome, ou escolhe o arquivo.
        Dialog<String> d = new Dialog<>();
        style(d);
        d.setTitle(t("pack.link.title"));
        d.setHeaderText(t("pack.link.header"));
        TextField field = new TextField();
        field.setPromptText(t("pack.link.prompt"));
        field.setPrefColumnCount(46);
        HBox logos = new HBox(14);
        for (ModpackImporter.Source s : ModpackImporter.Source.values()) {
            Button b = sourceButton(s, 22);
            b.setText(null);
            b.setOnAction(e -> {
                d.setResult("\u0000" + s.id);
                d.close();
            });
            logos.getChildren().add(b);
        }
        Button file = new Button(t("pack.chooseFile"));
        file.setOnAction(e -> {
            d.setResult("\u0000file");
            d.close();
        });
        Label or = new Label(t("welcome.or"));
        or.getStyleClass().add("muted");
        VBox box = new VBox(12, logos, field, new HBox(10, or, file));
        ((HBox) box.getChildren().get(2)).setAlignment(Pos.CENTER_LEFT);
        d.getDialogPane().setContent(box);
        ButtonType go = new ButtonType(t("pack.importGo"), ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(go, ButtonType.CANCEL);
        d.getDialogPane().lookupButton(go).disableProperty().bind(field.textProperty().isEmpty());
        d.setResultConverter(b -> b == go ? field.getText() : null);
        Platform.runLater(field::requestFocus);
        var r = d.showAndWait();
        if (r.isEmpty() || r.get().isBlank()) return;
        if (r.get().equals("\u0000file")) {
            chooseModpack();
            return;
        }
        if (r.get().startsWith("\u0000")) {
            openSource(ModpackImporter.Source.of(r.get().substring(1)));
            return;
        }
        importFrom(r.get().trim(), null, null);
    }

    /** Botão com a logo de onde vem o modpack: abre a lista do site, ou a escolha do arquivo (Prism e zip). */
    Button sourceButton(ModpackImporter.Source s, double size) {
        Button b = new Button(s.label, iconView(s.id, size));
        b.getStyleClass().add("kind-tab");
        b.setGraphicTextGap(8);
        b.setTooltip(new Tooltip(online(s) ? t("pack.browse.title", s.label) : t("pack.chooseFile")));
        b.setOnAction(e -> openSource(s));
        return b;
    }

    private static boolean online(ModpackImporter.Source s) {
        return s != ModpackImporter.Source.PRISM && s != ModpackImporter.Source.ZIP;
    }

    void openSource(ModpackImporter.Source s) {
        if (busy) return;
        if (!online(s)) {
            chooseModpack();
            return;
        }
        PackBrowser.Choice c = new PackBrowser(this, s).choose();
        if (c != null) importFrom(c.link(), c.mc(), c.loader());
    }

    /** Baixa e importa pelo link ou nome; com versão/loader, a edição do modpack feita para eles. */
    void importFrom(String link, String mc, String loader) {
        if (busy) return;
        setBusy(true);
        Progress pr = progress();
        background("peppa-import-link", () -> {
            try {
                ModpackImporter.Result res = importer.importOnline(link, mc, loader, cfg, pr);
                ui(() -> {
                    progressDone();
                    setBusy(false);
                    status(t("pack.imported", res.profile().name, res.source().label));
                    refreshAll();
                    if (!res.manual().isEmpty()) showManual(res);
                });
            } catch (Throwable e) {
                logError("Importar modpack", e);
                ui(() -> {
                    String why = peppa.core.Friendly.text(e);
                    progressDone();
                    setBusy(false);
                    status(why);
                    problem(t("err.import.title"), why, errorLog(), () -> importFrom(link, mc, loader));
                });
            }
        });
    }

    private void showManual(ModpackImporter.Result r) {
        StringBuilder sb = new StringBuilder();
        for (ModpackImporter.ManualFile m : r.manual()) {
            sb.append(m.folder()).append("/  ").append(m.name()).append("\n    ").append(m.link()).append("\n");
        }
        TextArea ta = new TextArea(sb.toString());
        ta.setEditable(false);
        ta.setPrefSize(620, 260);
        Alert a = new Alert(Alert.AlertType.INFORMATION, "", ButtonType.OK);
        style(a);
        a.setTitle(t("pack.manual.title"));
        a.setHeaderText(t("pack.manual.header", String.valueOf(r.manual().size())));
        a.getDialogPane().setContent(ta);
        ButtonType open = new ButtonType(t("common.openFolder"));
        a.getButtonTypes().add(open);
        a.showAndWait().filter(b -> b == open).ifPresent(b -> openPath(r.profile().gameDir(dirs)));
    }

    void createPack() {
        NewProfileDialog d = new NewProfileDialog(stage, installer, t("pack.create"), t("pack.create.defaultName"), "Forge");
        style(d);
        d.showAndWait().ifPresent(r -> {
            try {
                Profile p = creator.create(cfg, r.name(), r.mc(), r.loader(), r.loaderVersion());
                if (george()) cfg.lastProfileByMode.put("george", p.id);
                refreshAll();
                status(t("pack.created", p.name));
                editPack(p);
            } catch (IOException e) {
                alert(t("pack.createError"), peppa.core.Friendly.text(e));
            }
        });
    }

    void editPack(Profile p) {
        new PackEditor(stage, creator, p, icon("custom"), icon("modrinth"), icon("curseforge"),
                cfg::curseforgeKey, this::browse, this::log).showAndWait();
        refreshAll();
    }

    // ================================================================= atualização

    private void checkUpdate() {
        background("peppa-update", () -> {
            try {
                peppa.core.Updater.clean(dirs);
                var rel = news.releases();
                if (rel.isEmpty()) return;
                NewsClient.Release latest = rel.get(0);
                if (AppInfo.isNewer(latest.tag(), AppInfo.VERSION)) {
                    // Quem usou o instalador atualiza por aqui; no .zip, abre a página da versão.
                    Path installed = latest.setup() == null ? null : peppa.core.Updater.installDir();
                    ui(() -> {
                        updatePill.setText(installed != null ? "⬇ " + t("update.now", latest.tag())
                                : t("update.available", latest.tag()) + " ↗");
                        updatePill.setOnAction(e -> {
                            if (installed != null) updateNow(latest, installed);
                            else browse(latest.url());
                        });
                        updatePill.setVisible(true);
                        updatePill.setManaged(true);
                    });
                }
            } catch (Exception ignored) {
                // sem internet: segue sem avisar
            }
        });
    }

    /** Baixa o instalador novo, confere, abre e fecha o launcher; o instalador abre a versão nova no fim. */
    private void updateNow(NewsClient.Release r, Path installed) {
        if (busy) return;
        if (gameRunning()) {
            alert(t("update.gameOpen.title"), t("update.gameOpen.text"));
            return;
        }
        if (!confirm(t("update.confirm.title", r.tag()), t("update.confirm.text"))) return;
        setBusy(true);
        updatePill.setDisable(true);
        Progress pr = progress();
        background("peppa-update-install", () -> {
            try {
                Path setup = peppa.core.Updater.download(new peppa.core.Downloader(), dirs, r.setup(), t("update.downloading", r.tag()), pr);
                peppa.core.Updater.launch(setup, installed, dirs);
                ui(() -> {
                    status(t("update.installing"));
                    save();
                    shutdown();
                });
            } catch (Throwable e) {
                logError("Atualizar o launcher", e);
                ui(() -> {
                    String why = peppa.core.Friendly.text(e);
                    progressDone();
                    setBusy(false);
                    updatePill.setDisable(false);
                    status(why);
                    problem(t("update.failed"), why, errorLog(), () -> updateNow(r, installed));
                });
            }
        });
    }

    // ================================================================= utilidades

    Image icon(String name) {
        Image cached = icons.get(name);
        if (cached != null) return cached;
        // Ícone que não existe vira o porco padrão (sem mexer no mapa dentro de outro computeIfAbsent,
        // o que dava ConcurrentModificationException).
        var url = getClass().getResource("/peppa/ui/icons/" + name + ".png");
        Image img = url == null ? (name.equals("peppa") ? null : icon("peppa")) : new Image(url.toExternalForm());
        if (img != null) icons.put(name, img);
        return img;
    }

    ImageView iconView(String name, double size) {
        ImageView v = new ImageView(icon(name));
        v.setFitWidth(size);
        v.setFitHeight(size);
        v.setSmooth(true);
        return v;
    }

    ImageView iconView(Image img, double size) {
        ImageView v = new ImageView(img);
        v.setFitWidth(size);
        v.setFitHeight(size);
        v.setPreserveRatio(true);
        v.setSmooth(true);
        return v;
    }

    /** Logo do perfil: a escolhida pelo usuário; senão porco da Peppa (versões base) ou do George (o resto). */
    Image profileIcon(Profile p) {
        if (p.icon != null && p.icon.startsWith(IconPicker.BUILTIN_PREFIX)) {
            return icon(p.icon.substring(IconPicker.BUILTIN_PREFIX.length()));
        }
        if (p.icon != null && !p.icon.isBlank()) {
            Path f = Path.of(p.icon);
            try {
                String key = "file:" + f + "|" + Files.getLastModifiedTime(f).toMillis();
                Image img = icons.computeIfAbsent(key, k -> new Image(f.toUri().toString(), 128, 128, true, true));
                if (!img.isError()) return img;
            } catch (Exception ignored) {
                // arquivo sumiu: volta para o padrão
            }
        }
        return icon(p.isBaseVanilla() ? "peppa" : "george");
    }

    /** Abre a janela de ícones (como a do Prism): escolher, adicionar, remover, abrir a pasta. */
    void chooseProfileIcon(Profile p) {
        if (IconPicker.pick(this, p)) {
            save();
            refreshAll();
        }
    }

    /** Cria o perfil "Peppa PvP 1.8.9": Forge 1.8.9 com o mod do Peppa (HUD) ligado, e já seleciona. */
    void addPeppaPvp() {
        Profile p = peppa.core.PeppaModInstaller.pvpProfile(cfg);
        cfg.profiles.add(p);
        save();
        selectProfile(p);
        status(t("home.menu.peppaPvp.done"));
    }

    // ================================================================= conta APSO: status online

    /** Um relógio só para o app inteiro (trocar de idioma remonta a tela, mas não cria outro). */
    private static java.util.concurrent.ScheduledExecutorService apsoTimer;
    private static volatile PeppaApp apsoOwner;

    /** A cada minuto: "estou online no Peppa Client" (e jogando o quê). Ao fechar o launcher: offline. */
    private void startApsoHeartbeat() {
        apsoOwner = this;
        if (apsoTimer != null) return;
        apsoTimer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "peppa-apso-heartbeat");
            t.setDaemon(true);
            return t;
        });
        apsoTimer.scheduleWithFixedDelay(() -> {
            PeppaApp a = apsoOwner;
            if (a != null) a.apsoHeartbeat();
        }, 3, 60, java.util.concurrent.TimeUnit.SECONDS);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            PeppaApp a = apsoOwner;
            ApsoCloud.Session s = a == null ? null : a.cfg.apso;
            if (s == null) return;
            try {
                a.cloud.heartbeat(s, "offline");
            } catch (Exception ignored) {
            }
        }, "peppa-apso-offline"));
    }

    void apsoHeartbeatNow() {
        background("peppa-apso-heartbeat-now", this::apsoHeartbeat);
    }

    private String lastMcName;

    private void apsoHeartbeat() {
        ApsoCloud.Session s = cfg.apso;
        if (s == null) return;
        try {
            Profile p = currentProfile();
            String what = gameRunning() && p != null ? t("apso.status.playing", p.name) : t("apso.status.launcher");
            String before = s.refreshToken;
            cloud.heartbeat(s, what);
            Account acc = currentAccount();
            String mc = acc == null ? null : acc.username;
            if (!java.util.Objects.equals(mc, lastMcName)) {
                cloud.setMcName(s, mc);
                lastMcName = mc;
            }
            if (!java.util.Objects.equals(before, s.refreshToken)) ui(this::save); // tokens renovados
        } catch (ApsoCloud.CloudException e) {
            if (e.code == 400 || e.code == 401) {
                // sessão venceu de vez: precisa entrar de novo
                ui(() -> {
                    if (cfg.apso == s) {
                        cfg.apso = null;
                        save();
                        refreshAll();
                    }
                });
            }
        } catch (Exception ignored) {
            // sem internet: tenta de novo no próximo minuto
        }
    }

    void resetProfileIcon(Profile p) {
        p.icon = null;
        save();
        refreshAll();
    }

    Progress progress() {
        return new Progress() {
            private volatile long last;

            @Override
            public void update(String stageText, double fraction) {
                long now = System.currentTimeMillis();
                if (fraction >= 0 && fraction < 1 && now - last < 80) return;
                last = now;
                ui(() -> {
                    status.setText(stageText);
                    progress.setVisible(true);
                    progress.setProgress(fraction < 0 ? ProgressBar.INDETERMINATE_PROGRESS : fraction);
                });
            }

            @Override
            public void log(String line) {
                PeppaApp.this.log(line);
            }
        };
    }

    void progressDone() {
        progress.setProgress(0);
        progress.setVisible(false);
    }

    void status(String s) {
        ui(() -> status.setText(s));
    }

    /**
     * Linhas do log juntam aqui e vão para a tela no máximo 4 vezes por segundo. Antes era uma atualização
     * da tela por linha: com o jogo mandando centenas de linhas (o Hypixel na 1.8.9 gera erros sem parar),
     * o launcher gastava processador que o jogo precisava.
     */
    private final StringBuilder pendingLog = new StringBuilder();
    private boolean logFlushScheduled;

    void log(String text) {
        String line = peppa.core.Privacy.clean(text);
        synchronized (pendingLog) {
            if (pendingLog.length() < 400_000) pendingLog.append(line).append('\n');
            if (logFlushScheduled) return;
            logFlushScheduled = true;
        }
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(250);
            } catch (InterruptedException ignored) {
            }
            ui(this::flushLog);
        }, "peppa-log-flush");
        t.setDaemon(true);
        t.start();
    }

    private void flushLog() {
        String text;
        synchronized (pendingLog) {
            text = pendingLog.toString();
            pendingLog.setLength(0);
            logFlushScheduled = false;
        }
        if (text.isEmpty()) return;
        if (text.length() > 150_000) text = text.substring(text.length() - 150_000);
        if (logArea.getLength() + text.length() > 200_000) logArea.deleteText(0, Math.min(logArea.getLength(), 100_000 + text.length()));
        logArea.appendText(text);
    }

    void save() {
        try {
            cfg.save(dirs);
        } catch (IOException e) {
            log("Não consegui salvar a configuração: " + e.getMessage());
        }
    }

    Path errorLog() {
        return dirs.logs().resolve("launcher-erros.log");
    }

    /** O detalhe técnico vai para o log e para logs/launcher-erros.log; a tela mostra só a explicação. */
    void logError(String where, Throwable e) {
        java.io.StringWriter w = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(w));
        log("ERRO (" + where + "): " + e);
        try {
            Files.createDirectories(dirs.logs());
            Path f = errorLog();
            boolean big = Files.exists(f) && Files.size(f) > 500_000;
            String text = "=== " + java.time.LocalDateTime.now() + " · " + AppInfo.VERSION + " · " + where + "\n" + w + "\n";
            Files.writeString(f, peppa.core.Privacy.clean(text), java.nio.file.StandardOpenOption.CREATE,
                    big ? java.nio.file.StandardOpenOption.TRUNCATE_EXISTING : java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            // disco cheio ou sem permissão: já está no log da tela
        }
    }

    /** Aviso com o que aconteceu, o que fazer e botões: tentar de novo (se der) e abrir o log. */
    void problem(String title, String why, Path log, Runnable retry) {
        ButtonType again = new ButtonType(t("err.retry"), ButtonBar.ButtonData.OK_DONE);
        ButtonType open = new ButtonType(t("err.openLog"), ButtonBar.ButtonData.LEFT);
        ButtonType close = new ButtonType(t("common.close"), ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert a = new Alert(Alert.AlertType.WARNING, why, open, close);
        if (retry != null) a.getButtonTypes().add(again);
        style(a);
        a.setTitle(title);
        a.setHeaderText(title);
        a.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        a.getDialogPane().setPrefWidth(520);
        a.setOnHidden(e -> {
            if (a.getResult() == open) openFile(log);
            else if (a.getResult() == again && retry != null) ui(retry);
        });
        a.show(); // sem travar: pode ser chamado de qualquer lugar da interface
    }

    private void openFile(Path f) {
        try {
            Desktop.getDesktop().open(f.toFile());
        } catch (Exception e) {
            openPath(dirs.logs()); // sem programa para .log (ou o arquivo ainda não existe): abre a pasta
        }
    }

    private static volatile long lastUnexpected;

    /** Erro que ninguém tratou: registra e avisa, em vez de o clique simplesmente não fazer nada. */
    private void catchUnexpected() {
        Thread.setDefaultUncaughtExceptionHandler((th, e) -> {
            logError("Inesperado em " + th.getName(), e);
            long now = System.currentTimeMillis();
            if (shuttingDown || now - lastUnexpected < 30_000) return; // um erro repetido não vira chuva de janelas
            lastUnexpected = now;
            Platform.runLater(() -> problem(t("common.error.title"), peppa.core.Friendly.text(e), errorLog(), null));
        });
    }

    interface Job {
        void run() throws Exception;
    }

    void background(String name, Job job) {
        Thread t = new Thread(() -> {
            try {
                job.run();
            } catch (Exception e) {
                log(name + ": " + e.getMessage());
            }
        }, name);
        t.setDaemon(true);
        t.start();
    }

    void style(Dialog<?> d) {
        if (d.getOwner() == null) d.initOwner(stage);
        d.getDialogPane().getStylesheets().addAll(css());
    }

    void alert(String title, String msg) {
        Alert a = new Alert(Alert.AlertType.WARNING, msg);
        style(a);
        a.setHeaderText(title);
        a.showAndWait();
    }

    boolean confirm(String title, String msg) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, msg, ButtonType.OK, ButtonType.CANCEL);
        style(a);
        a.setHeaderText(title);
        return a.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    void copyText(String s) {
        ClipboardContent c = new ClipboardContent();
        c.putString(s);
        Clipboard.getSystemClipboard().setContent(c);
        status("Copiado: " + s);
    }

    void openPath(Path dir) {
        try {
            Files.createDirectories(dir);
            Desktop.getDesktop().open(dir.toFile());
        } catch (Exception e) {
            log("Não consegui abrir a pasta: " + e.getMessage());
        }
    }

    void browse(String url) {
        try {
            getHostServices().showDocument(url);
        } catch (Exception e) {
            try {
                Desktop.getDesktop().browse(URI.create(url));
            } catch (Exception ex) {
                log("Abra no navegador: " + url);
            }
        }
    }

    static void ui(Runnable r) {
        if (Platform.isFxApplicationThread()) r.run();
        else Platform.runLater(r);
    }
}
