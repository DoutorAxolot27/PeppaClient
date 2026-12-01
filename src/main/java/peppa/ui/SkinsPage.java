package peppa.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import peppa.core.Account;
import peppa.core.Config;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static peppa.core.I18n.t;

/**
 * skins: o que você está vestindo agora (frente e costas) e o guarda-roupa,
 * onde ficam guardadas as skins para trocar com um clique.
 */
final class SkinsPage implements Page {
    private static final int SCALE = 9;

    private final PeppaApp app;
    private final VBox root = new VBox(14);
    private final ImageView front = new ImageView();
    private final ImageView back = new ImageView();
    private final Label who = new Label();
    private final Label source = new Label();
    private final FlowPane closet = new FlowPane(14, 14);
    private final Label closetTitle = new Label();
    private final TextField search = new TextField();
    private final Label searchStatus = new Label();
    private Path currentFile;
    private Image currentImage;
    private final ToggleButton modelAuto = new ToggleButton(t("skins.model.auto"));
    private final ToggleButton modelClassic = new ToggleButton(t("skins.model.classic"));
    private final ToggleButton modelSlim = new ToggleButton(t("skins.model.slim"));
    private final Button upload = new Button(t("skins.upload"));
    private boolean loadingModel;

    SkinsPage(PeppaApp app) {
        this.app = app;

        // --- vestindo agora
        front.setSmooth(false);
        back.setSmooth(false);
        Label fl = new Label(t("skins.front"));
        Label bl = new Label(t("skins.back"));
        fl.getStyleClass().addAll("muted", "small");
        bl.getStyleClass().addAll("muted", "small");
        VBox f = new VBox(6, front, fl);
        VBox b = new VBox(6, back, bl);
        f.setAlignment(Pos.BOTTOM_CENTER);
        b.setAlignment(Pos.BOTTOM_CENTER);
        HBox views = new HBox(28, f, b);
        views.setAlignment(Pos.CENTER);
        views.setPadding(new Insets(8, 0, 8, 0));

        Label nowTitle = new Label(t("skins.wearing"));
        nowTitle.getStyleClass().add("section-title");
        who.getStyleClass().add("item-title");
        source.getStyleClass().addAll("muted", "small");
        source.setWrapText(true);

        Button keep = new Button(t("skins.keep"));
        keep.getStyleClass().addAll("btn-fill", "red");
        keep.setMaxWidth(Double.MAX_VALUE);
        keep.setOnAction(e -> keepCurrent());
        Button reset = new Button(t("skins.useOfficial"));
        reset.setMaxWidth(Double.MAX_VALUE);
        reset.setOnAction(e -> resetSkin());

        // modelo dos braços: automático (pela skin), normal (Steve, 4 px) ou slim (Alex, 3 px)
        ToggleGroup modelGroup = new ToggleGroup();
        for (ToggleButton tb : new ToggleButton[]{modelAuto, modelClassic, modelSlim}) {
            tb.setToggleGroup(modelGroup);
            tb.getStyleClass().add("model-toggle");
            tb.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(tb, Priority.ALWAYS);
        }
        modelGroup.selectedToggleProperty().addListener((o, oldT, newT) -> {
            if (newT == null) {
                oldT.setSelected(true);
                return;
            }
            if (!loadingModel) setModel(newT == modelSlim ? "slim" : newT == modelClassic ? "classic" : null);
        });
        Label modelLabel = new Label(t("skins.model"));
        modelLabel.getStyleClass().addAll("muted", "small");
        HBox modelRow = new HBox(6, modelAuto, modelClassic, modelSlim);

        upload.getStyleClass().add("msa");
        upload.setMaxWidth(Double.MAX_VALUE);
        upload.setOnAction(e -> uploadToOriginal());

        Label hint = new Label(t("skins.hint"));
        hint.setMinHeight(Region.USE_PREF_SIZE);
        hint.setWrapText(true);
        hint.getStyleClass().addAll("muted", "small");

        Region grow = new Region();
        VBox.setVgrow(grow, Priority.ALWAYS);
        VBox now = new VBox(10, nowTitle, who, source, views, modelLabel, modelRow, keep, reset, upload, grow, hint);
        now.getStyleClass().add("card");
        now.setPrefWidth(400);
        now.setMinWidth(380);
        now.setMaxWidth(420);

        // --- guarda-roupa
        closetTitle.getStyleClass().add("section-title");
        Button addPng = new Button("+ " + t("skins.addPng"));
        addPng.getStyleClass().addAll("btn-fill");
        addPng.setOnAction(e -> choosePng());
        Button addFolder = new Button(t("skins.importFolder"));
        addFolder.setOnAction(e -> chooseFolder());
        search.setPromptText(t("skins.copyPrompt"));
        search.setOnAction(e -> copyFromPlayer());
        HBox.setHgrow(search, Priority.ALWAYS);
        Button go = new Button(t("skins.copyButton"));
        go.setMinWidth(Region.USE_PREF_SIZE);
        go.setOnAction(e -> copyFromPlayer());
        searchStatus.getStyleClass().addAll("muted", "small");

        ScrollPane scroll = new ScrollPane(closet);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        closet.setPadding(new Insets(4, 2, 4, 2));

        Label dropHint = new Label(t("skins.dropHint"));
        dropHint.getStyleClass().addAll("muted", "small");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox top = new HBox(10, closetTitle, gap, addFolder, addPng);
        top.setAlignment(Pos.CENTER_LEFT);
        VBox wardrobe = new VBox(12, top, new HBox(8, search, go), searchStatus, scroll, dropHint);
        wardrobe.getStyleClass().add("card");
        HBox.setHgrow(wardrobe, Priority.ALWAYS);
        wardrobe.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        wardrobe.setOnDragDropped(e -> {
            List<File> files = e.getDragboard().getFiles();
            if (files != null) addMany(files);
            e.setDropCompleted(true);
            e.consume();
        });

        HBox body = new HBox(18, now, wardrobe);
        VBox.setVgrow(body, Priority.ALWAYS);
        root.getChildren().addAll(app.pageHeader(t("nav.skins"), "red"), body);
        root.setPadding(new Insets(8, 60, 14, 60));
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
        Account a = app.currentAccount();
        renderCloset();
        currentFile = null;
        currentImage = null;
        who.setText(a == null ? t("skins.noAccount") : a.username);
        loadingModel = true;
        String model = app.cfg.skinModelFor(a);
        (("slim".equals(model)) ? modelSlim : "classic".equals(model) ? modelClassic : modelAuto).setSelected(true);
        loadingModel = false;
        upload.setVisible(a != null && a.isMicrosoft());
        upload.setManaged(a != null && a.isMicrosoft());
        render(SkinRenderer.placeholder(app.george()), front, back, SCALE);
        if (a == null) {
            source.setText(t("skins.noAccount.hint"));
            return;
        }
        boolean custom = a.skinPath != null && !a.skinPath.isBlank();
        String closetName = closetName(a.skinPath);
        source.setText(custom ? (closetName != null ? t("skins.fromCloset", closetName) : t("skins.custom"))
                : t("skins.searchingOfficial", a.username));
        app.background("peppa-skin-page", () -> {
            Path p = app.skins.skinFor(a);
            Image img = p == null ? null : new Image(p.toUri().toString());
            PeppaApp.ui(() -> {
                if (img != null && !img.isError() && img.getWidth() == 64) {
                    currentFile = p;
                    currentImage = img;
                    render(img, front, back, SCALE);
                    if (!custom) source.setText(t("skins.official", a.username));
                } else if (!custom) {
                    source.setText(t("skins.noPlayer"));
                }
            });
        });
    }

    private String closetName(String file) {
        if (file == null) return null;
        return app.cfg.wardrobe.stream().filter(w -> file.equals(w.file)).map(w -> w.name).findFirst().orElse(null);
    }

    /**
     * Guarda o modelo escolhido: na skin do guarda-roupa que está vestida (vale para qualquer conta que a vestir)
     * ou, se a skin não veio do guarda-roupa, na própria conta. Redesenha tudo (o 3D do início também).
     */
    private void setModel(String model) {
        Account a = app.currentAccount();
        if (a == null) return;
        Config.WardrobeItem worn = app.cfg.wornItem(a);
        if (worn != null) worn.model = model;
        else a.skinModel = model;
        app.save();
        if (currentImage != null) render(currentImage, front, back, SCALE);
        if (worn != null) renderCloset();
        app.refreshAll();
        app.status(t("skins.model.saved", modelName(model)));
    }

    /** Muda o modelo de uma skin do guarda-roupa pelo menu "⋯" (útil depois de importar uma pasta inteira). */
    private void setItemModel(Config.WardrobeItem it, String model) {
        it.model = model;
        app.save();
        app.status(t("skins.model.savedFor", it.name, modelName(model)));
        app.refreshAll();
        shown();
    }

    private static String modelName(String model) {
        return model == null ? t("skins.model.auto")
                : "slim".equals(model) ? t("skins.model.slim") : t("skins.model.classic");
    }

    /** Conta original: envia a skin com o modelo escolhido para a conta Minecraft (vale no jogo e nos servidores). */
    private void uploadToOriginal() {
        Account a = app.currentAccount();
        if (a == null || !a.isMicrosoft() || currentFile == null) return;
        if (!app.confirm(t("skins.upload"), t("skins.upload.confirm", a.username))) return;
        Boolean chosen = app.cfg.slimFor(a);
        boolean slim = chosen != null ? chosen
                : currentImage != null && currentImage.getHeight() >= 64
                && (currentImage.getPixelReader().getArgb(54, 24) >>> 24) == 0;
        Path file = currentFile;
        app.status(t("skins.upload.sending"));
        app.background("peppa-skin-upload", () -> {
            try {
                new peppa.core.MicrosoftAuth(app.cfg.msaClientId()).uploadSkin(a, file, slim, app.progress());
                app.save();
                PeppaApp.ui(() -> {
                    app.progressDone();
                    app.status(t("skins.upload.done"));
                });
            } catch (Exception e) {
                PeppaApp.ui(() -> {
                    app.progressDone();
                    app.alert(t("skins.upload"), t("common.error", e.getMessage()));
                });
            }
        });
    }

    private void render(Image skin, ImageView f, ImageView b, int scale) {
        Boolean slim = app.cfg.slimFor(app.currentAccount());
        f.setImage(SkinRenderer.body(skin, false, scale, slim));
        b.setImage(SkinRenderer.body(skin, true, scale, slim));
    }

    // ---------------------------------------------------------------- guarda-roupa

    private void renderCloset() {
        List<Config.WardrobeItem> items = app.cfg.wardrobe;
        closetTitle.setText(t("skins.closet") + (items.isEmpty() ? "" : "  (" + items.size() + ")"));
        closet.getChildren().clear();
        if (items.isEmpty()) {
            Label l = new Label(t("skins.closet.empty"));
            l.getStyleClass().add("muted");
            l.setWrapText(true);
            closet.getChildren().add(l);
            return;
        }
        Account a = app.currentAccount();
        for (Config.WardrobeItem it : items) {
            boolean wearing = a != null && it.file != null && it.file.equals(a.skinPath);
            ImageView thumb = new ImageView();
            thumb.setSmooth(false);
            Image img = new Image(Path.of(it.file).toUri().toString());
            if (!img.isError() && img.getWidth() == 64) {
                thumb.setImage(SkinRenderer.body(img, false, 4, Account.slim(it.model)));
            }
            Label n = new Label(it.name);
            n.getStyleClass().add("item-title");
            n.setMaxWidth(130);
            Label model = new Label(modelName(it.model));
            model.getStyleClass().addAll("muted", "small");
            Button wear = new Button(wearing ? "✓ " + t("skins.wearingNow") : t("skins.wear"));
            wear.getStyleClass().add(wearing ? "red" : "btn-fill");
            wear.setDisable(wearing || a == null);
            wear.setMinWidth(Region.USE_PREF_SIZE);
            if (wearing) wear.setStyle("-fx-opacity: 1; -fx-text-fill: #ff4a7c;");
            wear.setOnAction(e -> wear(it));
            Button more = new Button("⋯");
            more.setOnAction(e -> itemMenu(it).show(more, Side.BOTTOM, 0, 4));
            HBox actions = new HBox(6, wear, more);
            actions.setAlignment(Pos.CENTER);
            VBox card = new VBox(6, thumb, n, model, actions);
            card.setAlignment(Pos.CENTER);
            card.getStyleClass().add("row-card");
            card.setPrefWidth(150);
            card.setMinHeight(230);
            if (wearing) card.setStyle("-fx-border-color: #ff1654; -fx-border-width: 2; -fx-border-radius: 12;");
            closet.getChildren().add(card);
        }
    }

    private ContextMenu itemMenu(Config.WardrobeItem it) {
        MenuItem rename = new MenuItem(t("skins.rename"));
        rename.setOnAction(e -> {
            TextInputDialog d = new TextInputDialog(it.name);
            app.style(d);
            d.setTitle(t("skins.rename.title"));
            d.setHeaderText(t("skins.rename.header"));
            d.setContentText(t("skins.rename.label"));
            d.showAndWait().filter(s -> !s.isBlank()).ifPresent(s -> {
                it.name = s.trim();
                app.save();
                shown();
            });
        });
        MenuItem open = new MenuItem(t("skins.showFile"));
        open.setOnAction(e -> app.openPath(Path.of(it.file).getParent()));
        MenuItem del = new MenuItem(t("skins.removeFromCloset"));
        del.setOnAction(e -> removeItem(it));
        // Modelo dos braços desta skin (marca com ✓ o atual)
        Menu model = new Menu(t("skins.model") + ":  " + modelName(it.model));
        for (String m : new String[]{null, "classic", "slim"}) {
            boolean cur = m == null ? it.model == null : m.equals(it.model);
            MenuItem mi = new MenuItem((cur ? "✓  " : "     ") + modelName(m));
            mi.setOnAction(e -> setItemModel(it, m));
            model.getItems().add(mi);
        }
        return new ContextMenu(model, new SeparatorMenuItem(), rename, open, del);
    }

    private void wear(Config.WardrobeItem it) {
        Account a = app.currentAccount();
        if (a == null) return;
        a.skinPath = it.file;
        app.save();
        app.status(t("skins.nowWearing", a.username, it.name));
        app.refreshAll();
        shown();
    }

    private void removeItem(Config.WardrobeItem it) {
        if (!app.confirm(t("skins.removeFromCloset"), t("skins.remove.text", it.name))) return;
        for (Account acc : app.cfg.accounts) if (it.file != null && it.file.equals(acc.skinPath)) acc.skinPath = null;
        app.cfg.wardrobe.remove(it);
        try {
            app.skins.deleteFromWardrobe(it);
        } catch (Exception ignored) {
        }
        app.save();
        app.refreshAll();
        shown();
    }

    private Config.WardrobeItem store(Path png, String name) throws Exception {
        Config.WardrobeItem it = app.skins.addToWardrobe(png, name);
        app.cfg.wardrobe.add(it);
        app.save();
        return it;
    }

    // ---------------------------------------------------------------- adicionar

    /** Escolhe um ou vários .png de uma vez (Ctrl/Shift para selecionar vários). */
    private void choosePng() {
        FileChooser fc = new FileChooser();
        fc.setTitle(t("skins.choose.title"));
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(t("skins.choose.filter"), "*.png"));
        List<File> files = fc.showOpenMultipleDialog(app.stage);
        if (files == null || files.isEmpty()) return;
        if (files.size() == 1) addPng(files.get(0), true);
        else addMany(files);
    }

    /** Guarda todas as skins (.png) de uma pasta. */
    private void chooseFolder() {
        DirectoryChooser dc = new DirectoryChooser();
        dc.setTitle(t("skins.importFolder.title"));
        File dir = dc.showDialog(app.stage);
        if (dir == null) return;
        File[] files = dir.listFiles((d, n) -> n.toLowerCase().endsWith(".png"));
        addMany(files == null ? List.of() : List.of(files));
    }

    private void addMany(List<File> files) {
        int ok = 0;
        int skipped = 0;
        for (File f : files) {
            if (!f.getName().toLowerCase().endsWith(".png")) continue;
            if (addPng(f, false, true)) ok++;
            else skipped++;
        }
        searchStatus.setText(t("skins.imported", String.valueOf(ok), String.valueOf(skipped)));
        shown();
    }

    private void addPng(File file, boolean wearNow) {
        addPng(file, wearNow, false);
    }

    /** @param quiet sem janela de aviso (importação em lote: só conta as que não são skin) */
    private boolean addPng(File file, boolean wearNow, boolean quiet) {
        if (!file.getName().toLowerCase().endsWith(".png")) return false;
        Image img = new Image(file.toURI().toString());
        if (img.isError() || img.getWidth() != 64 || (img.getHeight() != 64 && img.getHeight() != 32)) {
            if (!quiet) app.alert(t("skins.notSkin.title"), t("skins.notSkin.text", file.getName()));
            return false;
        }
        try {
            Config.WardrobeItem it = store(file.toPath(), file.getName().replaceAll("(?i)\\.png$", ""));
            if (wearNow) wear(it);
            else if (!quiet) shown();
            return true;
        } catch (Exception e) {
            if (!quiet) app.alert(t("skins.saveError"), e.getMessage());
            return false;
        }
    }

    private void keepCurrent() {
        Account a = app.currentAccount();
        if (currentFile == null || a == null) {
            app.alert(t("skins.nothing.title"), t("skins.nothing.text"));
            return;
        }
        if (closetName(a.skinPath) != null) {
            app.status(t("skins.alreadyInCloset"));
            return;
        }
        try {
            Config.WardrobeItem it = store(currentFile, t("skins.skinOf", a.username));
            it.model = a.skinModel; // leva junto o modelo escolhido
            app.save();
            app.status(t("skins.kept"));
            shown();
        } catch (Exception e) {
            app.alert(t("skins.saveError"), e.getMessage());
        }
    }

    private void resetSkin() {
        Account a = app.currentAccount();
        if (a == null) return;
        a.skinPath = null;
        app.save();
        app.status(t("skins.backToOfficial", a.username));
        app.refreshAll();
        shown();
    }

    private void copyFromPlayer() {
        String n = search.getText().trim();
        if (!Account.validName(n)) {
            searchStatus.setText(t("account.invalidName.text"));
            return;
        }
        searchStatus.setText(t("skins.searching", n));
        app.background("peppa-skin-lookup", () -> {
            Path p = app.skins.byName(n);
            boolean ok = p != null && Files.exists(p);
            PeppaApp.ui(() -> {
                if (!ok) {
                    searchStatus.setText(t("skins.playerNotFound", n));
                    return;
                }
                try {
                    store(p, n);
                    search.clear();
                    searchStatus.setText(t("skins.copied", n));
                    shown();
                } catch (Exception e) {
                    searchStatus.setText(t("skins.saveError") + ": " + e.getMessage());
                }
            });
        });
    }
}
