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
import peppa.core.I18n;
import peppa.core.JavaFinder;
import peppa.core.Profile;

import java.io.File;

import static peppa.core.I18n.t;

/** config: contas, perfil (Java, memória, pasta), integrações, pasta de dados e log. */
final class SettingsPage implements Page {
    private final PeppaApp app;
    private final VBox root = new VBox(14);
    private final VBox accounts = new VBox(6);
    private final ComboBox<Profile> profileBox = new ComboBox<>();
    private final ComboBox<JavaChoice> javaBox = new ComboBox<>();
    private final Spinner<Integer> memory = new Spinner<>(512, 32768, 2048, 512);
    /** Mod do Peppa (HUD) neste perfil: só aparece em perfis Forge 1.8.9. */
    private final javafx.scene.control.CheckBox peppaMod = new javafx.scene.control.CheckBox();
    private javafx.scene.Node[] modRow = new javafx.scene.Node[0];
    private final Label ofList = new Label();
    private final Label gameDir = new Label();
    private final PasswordField clientId = new PasswordField();
    private final PasswordField cfKey = new PasswordField();
    private boolean loading;

    private record JavaChoice(String label, String path) {
        @Override
        public String toString() {
            return label;
        }
    }

    private final JavaChoice BROWSE = new JavaChoice(t("settings.java.browse"), "<browse>");

    SettingsPage(PeppaApp app) {
        this.app = app;
        Node head = app.pageHeader(t("nav.config"), "blue");

        // --- idioma
        ComboBox<I18n.Lang> lang = new ComboBox<>();
        lang.getItems().setAll(I18n.LANGS);
        lang.getSelectionModel().select(I18n.current());
        lang.setMaxWidth(Double.MAX_VALUE);
        lang.valueProperty().addListener((o, a, b) -> {
            if (b != null && b != a) app.changeLanguage(b.code());
        });
        Label langHint = new Label(t("settings.language.hint"));
        langHint.setWrapText(true);
        langHint.getStyleClass().addAll("muted", "small");
        VBox langCard = card("🌐  " + t("settings.language"), lang, langHint);

        // --- contas
        Button off = new Button("+ " + t("settings.accounts.offline"));
        off.setOnAction(e -> app.addOfflineDialog());
        Button msa = new Button(t("msa.signIn"));
        msa.getStyleClass().add("msa");
        msa.setOnAction(e -> app.microsoftLogin());
        VBox accCard = card(t("settings.accounts"), accounts, new HBox(10, off, msa));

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
        Button open = new Button(t("common.openFolder"));
        open.setMinWidth(Region.USE_PREF_SIZE);
        open.setOnAction(e -> {
            Profile p = app.currentProfile();
            if (p != null) app.openPath(p.gameDir(app.dirs()));
        });
        Button newP = new Button("+ " + t("settings.profile.new"));
        newP.setOnAction(e -> app.newProfile());
        Button delP = new Button(t("settings.profile.remove"));
        delP.getStyleClass().add("red");
        delP.setOnAction(e -> {
            Profile p = app.currentProfile();
            if (p != null) app.removeProfile(p);
        });
        newP.setMinWidth(Region.USE_PREF_SIZE);
        delP.setMinWidth(Region.USE_PREF_SIZE);
        profileBox.setMinWidth(0);
        GridPane g = grid();
        g.addRow(0, label(t("settings.profile.version")), new HBox(8, profileBox, newP, delP));
        HBox.setHgrow(profileBox, Priority.ALWAYS);
        g.addRow(1, label("Java"), javaBox);
        g.addRow(2, label(t("settings.profile.memory")), memory);
        HBox dirRow = new HBox(8, gameDir, open);
        dirRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(gameDir, Priority.ALWAYS);
        g.addRow(3, label(t("settings.profile.folder")), dirRow);
        peppaMod.setText(t("settings.profile.peppaMod"));
        peppaMod.setOnAction(e -> {
            Profile p = app.currentProfile();
            if (!loading && p != null) {
                p.peppaMod = peppaMod.isSelected();
                app.save();
            }
        });
        Label modLabel = label(t("settings.profile.mod"));
        g.addRow(4, modLabel, peppaMod);
        modRow = new javafx.scene.Node[]{modLabel, peppaMod};
        VBox profCard = card(t("settings.profile"), g);

        // --- integrações
        clientId.setPromptText(t("settings.integrations.clientId"));
        cfKey.setPromptText(t("settings.integrations.cfKey"));
        Button saveKeys = new Button(t("common.save"));
        saveKeys.getStyleClass().add("btn-fill");
        saveKeys.setOnAction(e -> {
            app.cfg.msaClientId = clientId.getText().isBlank() ? null : clientId.getText().trim();
            app.cfg.curseforgeApiKey = cfKey.getText().isBlank() ? null : cfKey.getText().trim();
            app.save();
            app.status(t("settings.integrations.saved"));
        });
        GridPane gi = grid();
        gi.addRow(0, label(t("msa.title")), clientId);
        gi.addRow(1, label("CurseForge"), cfKey);
        gi.add(saveKeys, 1, 2);
        Label keyHint = new Label(t("settings.integrations.hint"));
        keyHint.setWrapText(true);
        keyHint.getStyleClass().addAll("muted", "small");
        // Fica escondido: as chaves são só deste PC, mas não precisam aparecer na tela para quem estiver olhando.
        VBox intBody = new VBox(12, gi, keyHint);
        intBody.setVisible(false);
        intBody.setManaged(false);
        Button showInt = new Button(t("settings.integrations.show"));
        showInt.setOnAction(e -> {
            boolean show = !intBody.isVisible();
            intBody.setVisible(show);
            intBody.setManaged(show);
            showInt.setText(t(show ? "settings.integrations.hide" : "settings.integrations.show"));
        });
        Label intWhy = new Label(t("settings.integrations.why"));
        intWhy.setWrapText(true);
        intWhy.getStyleClass().addAll("muted", "small");
        VBox intCard = card(t("settings.integrations"), intWhy, showInt, intBody);
        // Chaves já embutidas no launcher: ninguém precisa mexer nisso.
        intCard.setVisible(!peppa.core.Config.keysBundled());
        intCard.setManaged(!peppa.core.Config.keysBundled());

        // --- aparência: tamanho da interface, fundo com imagem e painel escuro, fundo animado
        javafx.scene.control.ComboBox<String> size = new javafx.scene.control.ComboBox<>();
        double[] sizes = {0, 1.0, 1.25, 1.5, 1.75, 2.0};
        for (double v : sizes) size.getItems().add(v == 0 ? t("settings.size.auto") : Math.round(v * 100) + "%");
        double cur = app.cfg.uiScale == null ? 0 : app.cfg.uiScale;
        int idx = 0;
        for (int i = 0; i < sizes.length; i++) if (Math.abs(sizes[i] - cur) < 0.01) idx = i;
        size.getSelectionModel().select(idx);
        size.setOnAction(e -> app.setUiScale(sizes[Math.max(0, size.getSelectionModel().getSelectedIndex())]));
        Button bgPick = new Button(t("settings.bg.choose"));
        bgPick.setOnAction(e -> app.chooseBackground());
        Button bgRemove = new Button(t("settings.bg.remove"));
        bgRemove.setOnAction(e -> app.removeBackground());
        javafx.scene.control.Slider dim = new javafx.scene.control.Slider(0, 90, app.cfg.backgroundDim());
        dim.setBlockIncrement(5);
        dim.setPrefWidth(200);
        Label dimValue = new Label(app.cfg.backgroundDim() + "%");
        dim.valueProperty().addListener((o, was, is) -> dimValue.setText(Math.round(is.doubleValue()) + "%"));
        dim.valueChangingProperty().addListener((o, was, is) -> {
            if (!is) app.setBackgroundDim((int) Math.round(dim.getValue()));
        });
        dim.setOnMouseReleased(e -> app.setBackgroundDim((int) Math.round(dim.getValue())));
        HBox dimRow = new HBox(10, dim, dimValue);
        dimRow.setAlignment(Pos.CENTER_LEFT);
        GridPane ga = grid();
        javafx.scene.control.ComboBox<String> theme = new javafx.scene.control.ComboBox<>();
        String[] themes = {"dark", "light", "system"};
        for (String v : themes) theme.getItems().add(t("settings.theme." + v));
        theme.getSelectionModel().select(Math.max(0, java.util.List.of(themes).indexOf(app.cfg.theme == null ? "dark" : app.cfg.theme)));
        theme.setOnAction(e -> app.setTheme(themes[Math.max(0, theme.getSelectionModel().getSelectedIndex())]));
        ga.addRow(0, label(t("settings.theme")), theme);
        ga.addRow(1, label(t("settings.size")), size);
        Button bgAdjust = new Button(t("settings.bg.adjust"));
        bgAdjust.setOnAction(e -> app.adjustBackground());
        ga.addRow(2, label(t("settings.bg")), new HBox(8, bgPick, bgAdjust, bgRemove));
        ga.addRow(3, label(t("settings.bg.dim")), dimRow);
        javafx.scene.control.CheckBox effects = new javafx.scene.control.CheckBox(t("settings.effects"));
        effects.setSelected(app.cfg.effects());
        effects.setOnAction(e -> app.setEffects(effects.isSelected()));
        effects.setWrapText(true);
        VBox lookCard = card(t("settings.look"), ga, effects);

        // --- OptiFine: versões já importadas, importar vários de uma vez (arquivos ou pasta)
        ofList.getStyleClass().add("muted");
        ofList.setWrapText(true);
        Button ofFiles = new Button(t("optifine.importFiles"));
        ofFiles.setOnAction(e -> {
            javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
            fc.setTitle(t("optifine.importFiles"));
            fc.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("OptiFine (.jar)", "*.jar"));
            java.util.List<java.io.File> files = fc.showOpenMultipleDialog(app.stage);
            if (files != null) importOptiFine(files.stream().map(java.io.File::toPath).toList());
        });
        Button ofFolder = new Button(t("optifine.importFolder"));
        ofFolder.setOnAction(e -> {
            javafx.stage.DirectoryChooser dc = new javafx.stage.DirectoryChooser();
            dc.setTitle(t("optifine.importFolder"));
            java.io.File dir = dc.showDialog(app.stage);
            if (dir == null) return;
            try (java.util.stream.Stream<java.nio.file.Path> s = java.nio.file.Files.walk(dir.toPath(), 3)) {
                importOptiFine(s.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".jar")).toList());
            } catch (Exception ex) {
                app.alert("OptiFine", peppa.core.Friendly.text(ex));
            }
        });
        Button ofOpen = new Button(t("common.openFolder"));
        ofOpen.setOnAction(e -> {
            try {
                java.nio.file.Files.createDirectories(peppa.core.OptiFine.dir(app.dirs()));
            } catch (Exception ignored) {
            }
            app.openPath(peppa.core.OptiFine.dir(app.dirs()));
        });
        Label ofHint = new Label(t("optifine.settingsHint"));
        ofHint.getStyleClass().addAll("muted", "small");
        ofHint.setWrapText(true);
        VBox ofCard = card("OptiFine", ofList, new HBox(8, ofFiles, ofFolder, ofOpen), ofHint);

        // --- launcher
        Label data = new Label(peppa.core.Privacy.path(app.dirs().root));
        data.getStyleClass().add("muted");
        Button openData = new Button(t("common.open"));
        openData.setOnAction(e -> app.openPath(app.dirs().root));
        Button gh = new Button(t("settings.github") + " ↗");
        gh.setOnAction(e -> app.browse(AppInfo.REPO_URL));
        Button siteBtn = new Button(t("settings.site") + " ↗");
        siteBtn.getStyleClass().add("btn-fill");
        siteBtn.setOnAction(e -> app.browse(AppInfo.SITE_URL));
        Label ver = new Label(AppInfo.NAME + " " + AppInfo.VERSION + " · " + t("footer.madeBy", AppInfo.AUTHOR) + " · " + AppInfo.STUDIO);
        Label dataLabel = label(t("settings.dataFolder"));
        dataLabel.setMinWidth(Region.USE_PREF_SIZE);
        openData.setMinWidth(Region.USE_PREF_SIZE);
        data.setMinWidth(0);
        HBox.setHgrow(data, Priority.ALWAYS);
        HBox dataRow = new HBox(10, dataLabel, data, openData);
        dataRow.setAlignment(Pos.CENTER_LEFT);
        VBox launcherCard = card(t("settings.launcher"), ver, dataRow, new HBox(8, siteBtn, gh));

        // --- log
        app.logArea.setPrefRowCount(12);
        Button logWin = new Button(t("settings.log.window"));
        logWin.setOnAction(e -> app.openLogWindow());
        Button logCopy = new Button(t("settings.log.copy"));
        logCopy.setOnAction(e -> app.copyLog());
        Button logFolder = new Button(t("settings.log.folder"));
        logFolder.setOnAction(e -> app.openPath(app.dirs().logs()));
        Button logClear = new Button(t("settings.log.clear"));
        logClear.setOnAction(e -> app.logArea.clear());
        javafx.scene.control.CheckBox logAuto = new javafx.scene.control.CheckBox(t("settings.log.onLaunch"));
        logAuto.setSelected(Boolean.TRUE.equals(app.cfg.logOnLaunch));
        logAuto.setOnAction(e -> {
            app.cfg.logOnLaunch = logAuto.isSelected() ? Boolean.TRUE : null;
            app.save();
        });
        Region logGap = new Region();
        HBox.setHgrow(logGap, Priority.ALWAYS);
        HBox logBar = new HBox(8, logWin, logCopy, logFolder, logClear, logGap, logAuto);
        logBar.setAlignment(Pos.CENTER_LEFT);
        VBox logCard = card(t("settings.log"), logBar, app.logArea);

        VBox colL = new VBox(14, accCard, profCard);
        VBox colR = new VBox(14, langCard, lookCard, ofCard, intCard, launcherCard);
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
        renderOptiFine();
        profileBox.getItems().setAll(app.cfg.profiles);
        Profile p = app.currentProfile();
        profileBox.getSelectionModel().select(p);
        if (p != null) {
            gameDir.setText(peppa.core.Privacy.path(p.gameDir(app.dirs())));
            memory.getValueFactory().setValue(p.maxMemoryMb);
            fillJava(p);
            boolean can = peppa.core.PeppaModInstaller.supports(p);
            for (javafx.scene.Node n : modRow) {
                n.setVisible(can);
                n.setManaged(can);
            }
            peppaMod.setSelected(p.peppaMod);
        }
        loading = false;
    }

    /** Lista curta das versões com OptiFine pronto (ex.: "1.8.9 · 1.12.2 · 1.20.1"). */
    private void renderOptiFine() {
        java.util.List<String> mcs = peppa.core.OptiFine.list(app.dirs()).stream().map(peppa.core.OptiFine.Jar::mc)
                .distinct().sorted((a, b) -> peppa.core.OptiFine.compareVersions(a, b)).toList();
        ofList.setText(mcs.isEmpty() ? t("optifine.none") : t("optifine.ready", String.join("  ·  ", mcs)));
    }

    /** Importa vários OptiFine de uma vez; o que não for OptiFine é ignorado. */
    private void importOptiFine(java.util.List<java.nio.file.Path> files) {
        int ok = 0;
        int skipped = 0;
        for (java.nio.file.Path f : files) {
            try {
                peppa.core.OptiFine.importJar(app.dirs(), f);
                ok++;
            } catch (Exception e) {
                skipped++;
            }
        }
        renderOptiFine();
        app.refreshAll();
        app.status(t("optifine.importedMany", String.valueOf(ok), String.valueOf(skipped)));
    }

    private void renderAccounts() {
        accounts.getChildren().clear();
        Account cur = app.currentAccount();
        if (app.cfg.accounts.isEmpty()) {
            Label l = new Label(t("settings.accounts.empty"));
            l.getStyleClass().add("muted");
            accounts.getChildren().add(l);
        }
        for (Account a : app.cfg.accounts) {
            ImageView head = new ImageView(SkinRenderer.head(SkinRenderer.placeholder(app.george()), 3));
            Label n = new Label(a.username + (a == cur ? "   (" + t("settings.accounts.inUse") + ")" : ""));
            n.getStyleClass().add("item-title");
            Label t = new Label(a.isMicrosoft() ? t("account.original") + " (Microsoft)" : t("account.offline"));
            t.getStyleClass().addAll("muted", "small");
            VBox text = new VBox(1, n, t);
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            Button use = new Button(t("settings.accounts.use"));
            use.setDisable(a == cur);
            use.setOnAction(e -> app.selectAccount(a));
            Button del = new Button(t("common.remove"));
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
        String auto = JavaFinder.pick(app.javas, req).map(j -> t("settings.java.auto", String.valueOf(j.major()), j.executable().toString()))
                .orElse(t("settings.java.autoMissing", String.valueOf(req)));
        javaBox.getItems().clear();
        javaBox.getItems().add(new JavaChoice(auto, null));
        for (JavaFinder.JavaInstall j : app.javas) javaBox.getItems().add(new JavaChoice(j.toString(), j.executable().toString()));
        JavaChoice sel = javaBox.getItems().get(0);
        if (p.javaPath != null && !p.javaPath.isBlank()) {
            sel = javaBox.getItems().stream().filter(c -> p.javaPath.equals(c.path())).findFirst().orElse(null);
            if (sel == null) {
                sel = new JavaChoice(t("settings.java.custom", p.javaPath), p.javaPath);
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
            fc.setTitle(t("settings.java.chooseTitle", p.name));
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
