package peppa.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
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

        Label hint = new Label(t("skins.hint"));
        hint.setMinHeight(Region.USE_PREF_SIZE);
        hint.setWrapText(true);
        hint.getStyleClass().addAll("muted", "small");

        Region grow = new Region();
        VBox.setVgrow(grow, Priority.ALWAYS);
        VBox now = new VBox(10, nowTitle, who, source, views, keep, reset, grow, hint);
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
        who.setText(a == null ? t("skins.noAccount") : a.username);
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

    private static void render(Image skin, ImageView f, ImageView b, int scale) {
        f.setImage(SkinRenderer.body(skin, false, scale));
        b.setImage(SkinRenderer.body(skin, true, scale));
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
            if (!img.isError() && img.getWidth() == 64) thumb.setImage(SkinRenderer.body(img, false, 4));
            Label n = new Label(it.name);
            n.getStyleClass().add("item-title");
            n.setMaxWidth(130);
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
            VBox card = new VBox(8, thumb, n, actions);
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
        return new ContextMenu(rename, open, del);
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
            store(currentFile, t("skins.skinOf", a.username));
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
