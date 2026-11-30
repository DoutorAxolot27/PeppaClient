package peppa.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import peppa.core.Account;
import peppa.core.AppInfo;
import peppa.core.JavaFinder;
import peppa.core.Profile;

import java.io.File;

/** config: contas, perfil (Java, memória, pasta), integrações, pasta de dados e log. */
final class SettingsPage implements Page {
    private final PeppaApp app;
    private final VBox root = new VBox(14);
    private final VBox accounts = new VBox(6);
    private final ComboBox<Profile> profileBox = new ComboBox<>();
    private final ComboBox<JavaChoice> javaBox = new ComboBox<>();
    private final Spinner<Integer> memory = new Spinner<>(512, 32768, 2048, 512);
    private final Label gameDir = new Label();
    private final TextField clientId = new TextField();
    private final PasswordField cfKey = new PasswordField();
    private boolean loading;

    private record JavaChoice(String label, String path) {
        @Override
        public String toString() {
            return label;
        }
    }

    private static final JavaChoice BROWSE = new JavaChoice("Procurar java.exe…", "<browse>");

    SettingsPage(PeppaApp app) {
        this.app = app;
        Label title = new Label("config");
        title.getStyleClass().addAll("page-title", "blue");
        Node head = app.pageHeader("config", "blue");

        // --- contas
        Button off = new Button("+ Conta offline");
        off.setOnAction(e -> app.addOfflineDialog());
        Button msa = new Button("Entrar com Microsoft");
        msa.getStyleClass().add("msa");
        msa.setOnAction(e -> app.microsoftLogin());
        VBox accCard = card("Contas", accounts, new HBox(10, off, msa));

        // --- perfil
        profileBox.setMaxWidth(Double.MAX_VALUE);
        profileBox.setCellFactory(lv -> new ProfileCell());
        profileBox.setButtonCell(new ProfileCell());
        profileBox.valueProperty().addListener((o, a, b) -> {
            if (!loading && b != null) app.selectProfile(b);
        });
        javaBox.setMaxWidth(Double.MAX_VALUE);
        javaBox.valueProperty().addListener((o, a, b) -> onJava(a, b));
        memory.setEditable(true);
        memory.valueProperty().addListener((o, a, b) -> {
            Profile p = app.currentProfile();
            if (!loading && p != null && b != null) {
                p.maxMemoryMb = b;
                app.save();
            }
        });
        gameDir.getStyleClass().add("muted");
        gameDir.setMinWidth(0);
        Button open = new Button("Abrir pasta");
        open.setMinWidth(Region.USE_PREF_SIZE);
        open.setOnAction(e -> {
            Profile p = app.currentProfile();
            if (p != null) app.openPath(p.gameDir(app.dirs()));
        });
        Button newP = new Button("+ Novo perfil");
        newP.setOnAction(e -> app.newProfile());
        Button delP = new Button("Remover perfil");
        delP.getStyleClass().add("red");
        delP.setOnAction(e -> {
            Profile p = app.currentProfile();
            if (p != null) app.removeProfile(p);
        });
        newP.setMinWidth(Region.USE_PREF_SIZE);
        delP.setMinWidth(Region.USE_PREF_SIZE);
        profileBox.setMinWidth(0);
        GridPane g = grid();
        g.addRow(0, label("Versão"), new HBox(8, profileBox, newP, delP));
        HBox.setHgrow(profileBox, Priority.ALWAYS);
        g.addRow(1, label("Java"), javaBox);
        g.addRow(2, label("Memória (MB)"), memory);
        HBox dirRow = new HBox(8, gameDir, open);
        dirRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(gameDir, Priority.ALWAYS);
        g.addRow(3, label("Pasta do jogo"), dirRow);
        VBox profCard = card("Perfil (" + "o mesmo escolhido em \"versões\")", g);

        // --- integrações
        clientId.setPromptText("ID do app no Azure (client ID)");
        cfKey.setPromptText("Chave da API do CurseForge (console.curseforge.com)");
        Button saveKeys = new Button("Salvar");
        saveKeys.getStyleClass().add("btn-fill");
        saveKeys.setOnAction(e -> {
            app.cfg.msaClientId = clientId.getText().isBlank() ? null : clientId.getText().trim();
            app.cfg.curseforgeApiKey = cfKey.getText().isBlank() ? null : cfKey.getText().trim();
            app.save();
            app.status("Integrações salvas.");
        });
        GridPane gi = grid();
        gi.addRow(0, label("Login Microsoft"), clientId);
        gi.addRow(1, label("CurseForge"), cfKey);
        gi.add(saveKeys, 1, 2);
        Label keyHint = new Label("O login Microsoft só funciona depois que a Mojang aprovar o app. Sem a chave do "
                + "CurseForge, os mods desses modpacks viram uma lista para baixar à mão.");
        keyHint.setWrapText(true);
        keyHint.getStyleClass().addAll("muted", "small");
        VBox intCard = card("Integrações", gi, keyHint);

        // --- launcher
        Label data = new Label(app.dirs().root.toString());
        data.getStyleClass().add("muted");
        Button openData = new Button("Abrir");
        openData.setOnAction(e -> app.openPath(app.dirs().root));
        Button gh = new Button("Página no GitHub ↗");
        gh.setOnAction(e -> app.browse(AppInfo.REPO_URL));
        Label ver = new Label(AppInfo.NAME + " " + AppInfo.VERSION + " · feito por " + AppInfo.AUTHOR + " · " + AppInfo.STUDIO);
        Label dataLabel = label("Pasta de dados");
        dataLabel.setMinWidth(Region.USE_PREF_SIZE);
        openData.setMinWidth(Region.USE_PREF_SIZE);
        data.setMinWidth(0);
        HBox.setHgrow(data, Priority.ALWAYS);
        HBox dataRow = new HBox(10, dataLabel, data, openData);
        dataRow.setAlignment(Pos.CENTER_LEFT);
        VBox launcherCard = card("Launcher", ver, dataRow, gh);

        // --- log
        app.logArea.setPrefRowCount(12);
        VBox logCard = card("Log", app.logArea);

        VBox colL = new VBox(14, accCard, profCard);
        VBox colR = new VBox(14, intCard, launcherCard);
        HBox cols = new HBox(18, colL, colR);
        HBox.setHgrow(colL, Priority.ALWAYS);
        HBox.setHgrow(colR, Priority.ALWAYS);
        colL.setPrefWidth(560);
        colR.setPrefWidth(480);
        VBox content = new VBox(14, cols, logCard);
        content.setPadding(new Insets(0, 4, 10, 0));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        root.getChildren().addAll(head, scroll);
        root.setPadding(new Insets(8, 60, 14, 60));
    }

    private static GridPane grid() {
        GridPane g = new GridPane();
        g.setHgap(12);
        g.setVgap(10);
        ColumnConstraints c0 = new ColumnConstraints(120);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(c0, c1);
        return g;
    }

    private static Label label(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("muted");
        return l;
    }

    private static VBox card(String title, Node... body) {
        Label t = new Label(title);
        t.getStyleClass().add("section-title");
        VBox v = new VBox(12, t);
        v.getChildren().addAll(body);
        v.getStyleClass().add("card");
        return v;
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void shown() {
        clientId.setText(app.cfg.msaClientId == null ? "" : app.cfg.msaClientId);
        cfKey.setText(app.cfg.curseforgeApiKey == null ? "" : app.cfg.curseforgeApiKey);
        refresh();
    }

    @Override
    public void refresh() {
        loading = true;
        renderAccounts();
        profileBox.getItems().setAll(app.cfg.profiles);
        Profile p = app.currentProfile();
        profileBox.getSelectionModel().select(p);
        if (p != null) {
            gameDir.setText(p.gameDir(app.dirs()).toString());
            memory.getValueFactory().setValue(p.maxMemoryMb);
            fillJava(p);
        }
        loading = false;
    }

    private void renderAccounts() {
        accounts.getChildren().clear();
        Account cur = app.currentAccount();
        if (app.cfg.accounts.isEmpty()) {
            Label l = new Label("Nenhuma conta ainda.");
            l.getStyleClass().add("muted");
            accounts.getChildren().add(l);
        }
        for (Account a : app.cfg.accounts) {
            ImageView head = new ImageView(SkinRenderer.head(SkinRenderer.placeholder(app.george()), 3));
            Label n = new Label(a.username + (a == cur ? "   (em uso)" : ""));
            n.getStyleClass().add("item-title");
            Label t = new Label(a.isMicrosoft() ? "original (Microsoft)" : "offline");
            t.getStyleClass().addAll("muted", "small");
            VBox text = new VBox(1, n, t);
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            Button use = new Button("Usar");
            use.setDisable(a == cur);
            use.setOnAction(e -> app.selectAccount(a));
            Button del = new Button("Remover");
            del.getStyleClass().add("red");
            del.setOnAction(e -> app.removeAccount(a));
            HBox row = new HBox(10, head, text, gap, use, del);
            row.setAlignment(Pos.CENTER_LEFT);
            accounts.getChildren().add(row);
            app.background("peppa-acc-skin", () -> {
                var path = app.skins.skinFor(a);
                if (path == null) return;
                var img = new javafx.scene.image.Image(path.toUri().toString());
                if (!img.isError() && img.getWidth() == 64) PeppaApp.ui(() -> head.setImage(SkinRenderer.head(img, 3)));
            });
        }
    }

    private void fillJava(Profile p) {
        int req = JavaFinder.guessRequired(p.mcVersion);
        String auto = JavaFinder.pick(app.javas, req).map(j -> "Automático — Java " + j.major() + " (" + j.executable() + ")")
                .orElse("Automático — Java " + req + " NÃO encontrado");
        javaBox.getItems().clear();
        javaBox.getItems().add(new JavaChoice(auto, null));
        for (JavaFinder.JavaInstall j : app.javas) javaBox.getItems().add(new JavaChoice(j.toString(), j.executable().toString()));
        JavaChoice sel = javaBox.getItems().get(0);
        if (p.javaPath != null && !p.javaPath.isBlank()) {
            sel = javaBox.getItems().stream().filter(c -> p.javaPath.equals(c.path())).findFirst().orElse(null);
            if (sel == null) {
                sel = new JavaChoice("Personalizado — " + p.javaPath, p.javaPath);
                javaBox.getItems().add(sel);
            }
        }
        javaBox.getItems().add(BROWSE);
        javaBox.getSelectionModel().select(sel);
    }

    private void onJava(JavaChoice old, JavaChoice now) {
        Profile p = app.currentProfile();
        if (loading || p == null || now == null) return;
        if (now == BROWSE) {
            FileChooser fc = new FileChooser();
            fc.setTitle("Escolha o java.exe para " + p.name);
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Java", "java.exe", "javaw.exe", "java"));
            File f = fc.showOpenDialog(app.stage);
            if (f == null) {
                Platform.runLater(() -> {
                    loading = true;
                    javaBox.getSelectionModel().select(old);
                    loading = false;
                });
                return;
            }
            p.javaPath = f.getAbsolutePath();
        } else {
            p.javaPath = now.path();
        }
        app.save();
        Platform.runLater(this::refresh);
    }

    private final class ProfileCell extends ListCell<Profile> {
        @Override
        protected void updateItem(Profile p, boolean empty) {
            super.updateItem(p, empty);
            if (empty || p == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            setGraphic(app.iconView(app.profileIcon(p), 18));
            setText(p.name + "   ·   " + p.describe());
        }
    }
}
