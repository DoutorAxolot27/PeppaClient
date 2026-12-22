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
import javafx.scene.control.ComboBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;
import peppa.core.Account;
import peppa.core.Config;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
    private final TextField closetSearch = new TextField();
    private final ComboBox<String> modelFilter = new ComboBox<>();
    private final ComboBox<String> sortBox = new ComboBox<>();
    private final FlowPane folderBar = new FlowPane();
    /** Pasta aberta no guarda-roupa: null = todas, "" = só a principal, "PvP" = subpasta (com as de dentro). */
    private String currentFolder;
    /** Miniaturas já desenhadas (arquivo + modelo + data): 100+ skins redesenham rápido ao pesquisar. */
    private final Map<String, Image> thumbs = new HashMap<>();
    /** Cards já montados (pela skin e pelo estado dela), reaproveitados entre uma atualização e outra. */
    private final Map<String, StackPane> cards = new HashMap<>();
    /** Pasta de cada skin, calculada uma vez por atualização da tela. */
    private final Map<String, String> folderMemo = new HashMap<>();
    /** Pesquisa espera você parar de digitar (180 ms) antes de filtrar. */
    private final javafx.animation.PauseTransition searchDelay = new javafx.animation.PauseTransition(javafx.util.Duration.millis(180));
    /** Skins marcadas (pelo arquivo) para mover, mudar os braços ou apagar de uma vez. */
    private final java.util.Set<String> selection = new java.util.LinkedHashSet<>();
    private String lastPicked;
    private List<Config.WardrobeItem> visibleItems = List.of();
    private final FlowPane selectionBar = new FlowPane(8, 8);
    private final Label selectionCount = new Label();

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
        dropHint.setWrapText(true);
        Button openDir = new Button(t("skins.openFolder"));
        openDir.setOnAction(e -> openWardrobeFolder());
        Tooltip.install(openDir, new Tooltip(t("skins.openFolder.tip")));
        Button refreshBtn = new Button("↻");
        refreshBtn.setOnAction(e -> {
            syncFolder(true);
            renderCloset();
        });
        Tooltip.install(refreshBtn, new Tooltip(t("skins.refresh")));
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox top = new HBox(8, closetTitle, gap, refreshBtn, openDir, addFolder, addPng);
        top.setAlignment(Pos.CENTER_LEFT);

        // --- pesquisa e filtros do guarda-roupa
        closetSearch.setPromptText(t("skins.closetSearch"));
        searchDelay.setOnFinished(e -> renderCloset());
        closetSearch.textProperty().addListener((o, oldV, newV) -> searchDelay.playFromStart());
        HBox.setHgrow(closetSearch, Priority.ALWAYS);
        modelFilter.getItems().setAll("all", "auto", "classic", "slim");
        modelFilter.setValue("all");
        modelFilter.setConverter(converter(v -> "all".equals(v) ? t("skins.filter.allModels")
                : modelName("auto".equals(v) ? null : v)));
        modelFilter.valueProperty().addListener((o, oldV, newV) -> renderCloset());
        sortBox.getItems().setAll("newest", "oldest", "name");
        sortBox.setValue("newest");
        sortBox.setConverter(converter(v -> t("skins.sort." + v)));
        sortBox.valueProperty().addListener((o, oldV, newV) -> renderCloset());
        HBox filters = new HBox(8, closetSearch, modelFilter, sortBox);
        filters.setAlignment(Pos.CENTER_LEFT);
        folderBar.setHgap(6);
        folderBar.setVgap(6);

        // --- copiar de um jogador
        HBox copyRow = new HBox(8, search, go);
        // --- barra de ações para as skins selecionadas (aparece quando marca alguma)
        selectionCount.getStyleClass().add("item-title");
        selectionCount.setMinWidth(Region.USE_PREF_SIZE);
        selectionCount.setPadding(new Insets(0, 8, 0, 0));
        Button moveSel = new Button(t("skins.moveTo") + " ▾");
        moveSel.setOnAction(e -> bulkMoveMenu().show(moveSel, Side.BOTTOM, 0, 4));
        Button modelSel = new Button(t("skins.model") + " ▾");
        modelSel.setOnAction(e -> bulkModelMenu().show(modelSel, Side.BOTTOM, 0, 4));
        Button delSel = new Button(t("skins.bulk.delete"));
        delSel.getStyleClass().add("red");
        delSel.setOnAction(e -> deleteMany());
        Button allSel = new Button(t("skins.selectAll"));
        allSel.setOnAction(e -> selectAllVisible());
        Button clearSel = new Button(t("skins.clearSelection"));
        clearSel.setOnAction(e -> clearSelection());
        selectionBar.getChildren().setAll(selectionCount, allSel, clearSel, moveSel, modelSel, delSel);
        selectionBar.setAlignment(Pos.CENTER_LEFT);
        selectionBar.setRowValignment(javafx.geometry.VPos.CENTER);
        selectionBar.getStyleClass().add("selection-bar");
        for (javafx.scene.Node node : selectionBar.getChildren()) if (node instanceof Button bb) bb.setMinWidth(Region.USE_PREF_SIZE);
        selectionBar.setVisible(false);
        selectionBar.setManaged(false);

        VBox wardrobe = new VBox(10, top, filters, folderBar, selectionBar, scroll, copyRow, searchStatus, dropHint);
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

        // Em janela baixa este cartão rola; antes ele empurrava o menu do topo para fora da tela.
        ScrollPane nowScroll = new ScrollPane(now);
        nowScroll.setFitToWidth(true);
        nowScroll.setFitToHeight(true);
        nowScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        nowScroll.setMinSize(396, 0);
        nowScroll.setPrefSize(416, 0);
        nowScroll.setMaxWidth(436);
        HBox body = new HBox(18, nowScroll, wardrobe);
        body.setMinHeight(0);
        VBox.setVgrow(body, Priority.ALWAYS);
        root.getChildren().addAll(app.pageHeader(t("nav.skins"), "red"), body);
        root.setPadding(new Insets(8, 60, 14, 60));

        // Voltou para o launcher depois de mexer na pasta pelo Explorer: atualiza sozinho.
        app.stage.focusedProperty().addListener((o, was, is) -> {
            if (is && root.getScene() != null && root.isVisible() && syncFolder(false)) renderCloset();
        });
    }

    private static <T> StringConverter<T> converter(java.util.function.Function<T, String> f) {
        return new StringConverter<>() {
            @Override
            public String toString(T v) {
                return v == null ? "" : f.apply(v);
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        };
    }

    /** Lê a pasta do guarda-roupa: skins novas entram, apagadas saem. @return se mudou algo */
    private boolean syncFolder(boolean tell) {
        int[] r = app.cfg.syncWardrobe(app.skins.wardrobeDir());
        boolean changed = r[0] + r[1] > 0;
        if (changed) app.save();
        if (tell || changed) searchStatus.setText(t("skins.synced", String.valueOf(r[0]), String.valueOf(r[1])));
        return changed;
    }

    private void openWardrobeFolder() {
        Path dir = app.skins.wardrobeFolder(currentFolder == null ? "" : currentFolder);
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
        }
        app.openPath(dir);
        searchStatus.setText(t("skins.openFolder.done"));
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
        syncFolder(false);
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
                    app.alert(t("skins.upload"), peppa.core.Friendly.text(e));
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

    private String folderOf(Config.WardrobeItem it) {
        return it.file == null ? "" : folderMemo.computeIfAbsent(it.file, k -> Config.folderOf(app.skins.wardrobeDir(), it));
    }

    private boolean inFolder(Config.WardrobeItem it, String folder) {
        if (folder == null) return true;
        String f = folderOf(it);
        return folder.isEmpty() ? f.isEmpty() : f.equals(folder) || f.startsWith(folder + "/");
    }

    /** Botões das pastas: Todas, Sem pasta, cada subpasta (com a contagem) e "+ Nova pasta". */
    private void renderFolders(List<Config.WardrobeItem> items) {
        folderBar.getChildren().clear();
        List<String> folders = app.skins.wardrobeFolders();
        if (currentFolder != null && !currentFolder.isEmpty() && !folders.contains(currentFolder)) currentFolder = null;
        ToggleGroup g = new ToggleGroup();
        java.util.function.BiConsumer<String, String> chip = (label, folder) -> {
            long n = items.stream().filter(it -> inFolder(it, folder)).count();
            ToggleButton b = new ToggleButton(label + "  " + n);
            b.getStyleClass().add("kind-tab");
            b.setToggleGroup(g);
            b.setSelected(java.util.Objects.equals(folder, currentFolder));
            b.setOnAction(e -> {
                currentFolder = folder;
                renderCloset();
            });
            folderBar.getChildren().add(b);
        };
        chip.accept(t("skins.folder.all"), null);
        if (!folders.isEmpty()) chip.accept(t("skins.folder.none"), "");
        for (String f : folders) {
            chip.accept("📁 " + f.replace("/", " › "), f);
        }
        Button add = new Button("+ " + t("skins.folder.new"));
        add.getStyleClass().add("kind-tab");
        add.setOnAction(e -> newFolder(null));
        folderBar.getChildren().add(add);
    }

    /** Cria uma pasta (dentro da que está aberta). Se vier uma skin, já move ela para lá. */
    private void newFolder(Config.WardrobeItem moveThis) {
        TextInputDialog d = new TextInputDialog();
        app.style(d);
        d.setTitle(t("skins.folder.new"));
        d.setHeaderText(t("skins.folder.new.header"));
        d.setContentText(t("skins.folder.new.label"));
        d.showAndWait().map(String::trim).filter(s -> !s.isBlank()).ifPresent(s -> {
            String parent = currentFolder == null || currentFolder.isEmpty() || moveThis != null ? "" : currentFolder + "/";
            String folder = parent + s;
            try {
                Files.createDirectories(app.skins.wardrobeFolder(folder));
                if (moveThis != null) moveTo(moveThis, folder);
                else currentFolder = app.skins.wardrobeDir().toAbsolutePath().normalize()
                        .relativize(app.skins.wardrobeFolder(folder)).toString().replace('\\', '/');
                renderCloset();
            } catch (Exception ex) {
                app.alert(t("skins.folder.new"), peppa.core.Friendly.text(ex));
            }
        });
    }

    private void moveTo(Config.WardrobeItem it, String folder) {
        try {
            String old = app.skins.moveToFolder(it, folder);
            for (Account acc : app.cfg.accounts) if (old.equals(acc.skinPath)) acc.skinPath = it.file;
            app.save();
            app.status(t("skins.moved", it.name, folder.isEmpty() ? t("skins.folder.none") : folder));
            app.refreshAll();
            renderCloset();
        } catch (Exception e) {
            app.alert(t("skins.moveTo"), peppa.core.Friendly.text(e));
        }
    }


    private void renderCloset() {
        folderMemo.clear();
        List<Config.WardrobeItem> items = app.cfg.wardrobe;
        closetTitle.setText(t("skins.closet") + (items.isEmpty() ? "" : "  (" + items.size() + ")"));
        renderFolders(items);
        closet.getChildren().clear();
        if (items.isEmpty()) {
            Label l = new Label(t("skins.closet.empty"));
            l.getStyleClass().add("muted");
            l.setWrapText(true);
            closet.getChildren().add(l);
            return;
        }
        // filtros: pasta, texto (nome ou pasta), modelo dos braços; depois a ordem
        String q = closetSearch.getText() == null ? "" : closetSearch.getText().trim().toLowerCase();
        String mf = modelFilter.getValue();
        java.util.Comparator<Config.WardrobeItem> order = switch (sortBox.getValue() == null ? "newest" : sortBox.getValue()) {
            case "oldest" -> java.util.Comparator.comparingLong(it -> it.addedAt);
            case "name" -> java.util.Comparator.comparing(it -> it.name == null ? "" : it.name, String.CASE_INSENSITIVE_ORDER);
            default -> java.util.Comparator.comparingLong((Config.WardrobeItem it) -> it.addedAt).reversed();
        };
        List<Config.WardrobeItem> shownItems = items.stream()
                .filter(it -> inFolder(it, currentFolder))
                .filter(it -> q.isEmpty() || (it.name != null && it.name.toLowerCase().contains(q))
                        || folderOf(it).toLowerCase().contains(q))
                .filter(it -> mf == null || "all".equals(mf)
                        || ("auto".equals(mf) ? it.model == null : mf.equals(it.model)))
                .sorted(order).toList();
        if (shownItems.size() != items.size()) {
            closetTitle.setText(t("skins.closet") + "  (" + shownItems.size() + " / " + items.size() + ")");
        }
        if (shownItems.isEmpty()) {
            Label l = new Label(t("skins.closet.noMatch"));
            l.getStyleClass().add("muted");
            closet.getChildren().add(l);
            return;
        }
        Account a = app.currentAccount();
        visibleItems = shownItems;
        // Reaproveita os cards que não mudaram: com 100+ skins, refazer todos a cada clique travava a tela.
        Map<String, StackPane> keep = new HashMap<>();
        List<javafx.scene.Node> nodes = new java.util.ArrayList<>(shownItems.size());
        for (Config.WardrobeItem it : shownItems) {
            boolean wearing = a != null && it.file != null && it.file.equals(a.skinPath);
            boolean picked = selection.contains(it.file);
            String folder = folderOf(it);
            String key = it.file + "|" + it.name + "|" + it.model + "|" + wearing + "|" + picked + "|" + folder
                    + "|" + currentFolder + "|" + (a == null);
            StackPane cell = cards.get(key);
            if (cell == null) cell = buildCard(it, a, wearing, picked, folder);
            keep.put(key, cell);
            nodes.add(cell);
        }
        cards.clear();
        cards.putAll(keep);
        closet.getChildren().setAll(nodes);
        updateSelectionBar();
    }

    private StackPane buildCard(Config.WardrobeItem it, Account a, boolean wearing, boolean picked, String folder) {
        ImageView thumb = new ImageView();
        thumb.setSmooth(false);
        thumb.setFitWidth(64);
        thumb.setFitHeight(128);
        thumb.setPreserveRatio(true);
        loadThumb(it, thumb);
        Label n = new Label(it.name);
        n.getStyleClass().add("item-title");
        n.setMaxWidth(130);
        Label model = new Label(modelName(it.model) + (folder.isEmpty() || folder.equals(currentFolder) ? ""
                : "  ·  📁 " + folder.substring(folder.lastIndexOf('/') + 1)));
        model.getStyleClass().addAll("muted", "small");
        model.setMaxWidth(136);
        Button wear = new Button(wearing ? "✓ " + t("skins.wearingNow") : t("skins.wear"));
        wear.getStyleClass().add(wearing ? "red" : "btn-fill");
        wear.setDisable(wearing || a == null);
        wear.setMinWidth(Region.USE_PREF_SIZE);
        if (wearing) wear.setStyle("-fx-opacity: 1; -fx-text-fill: -red-text;");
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
        if (picked) card.getStyleClass().add("picked");
        else if (wearing) card.setStyle("-fx-border-color: #ff1654; -fx-border-width: 2; -fx-border-radius: 12;");
        // bolinha de seleção no canto (Ctrl+clique no card também marca)
        Label dot = new Label(picked ? "✓" : "");
        dot.getStyleClass().add("select-dot");
        if (picked) dot.getStyleClass().add("on");
        dot.setOnMouseClicked(e -> {
            toggleSelect(it, e.isShiftDown(), visibleItems);
            e.consume();
        });
        card.setOnMouseClicked(e -> {
            if (e.isControlDown() || e.isShiftDown() || !selection.isEmpty()) toggleSelect(it, e.isShiftDown(), visibleItems);
        });
        StackPane cell = new StackPane(card, dot);
        StackPane.setAlignment(dot, Pos.TOP_RIGHT);
        StackPane.setMargin(dot, new Insets(8, 8, 0, 0));
        // desenho guardado em memória: rolar a lista não redesenha cada card de novo
        cell.setCache(true);
        cell.setCacheHint(javafx.scene.CacheHint.SPEED);
        return cell;
    }

    /** Miniatura em segundo plano: a tela abre na hora e as imagens aparecem conforme ficam prontas. */
    private void loadThumb(Config.WardrobeItem it, ImageView view) {
        String key = it.file + "|" + it.model + "|" + it.addedAt;
        Image cached = thumbs.get(key);
        if (cached != null) {
            view.setImage(cached);
            return;
        }
        Boolean slim = Account.slim(it.model);
        String url = Path.of(it.file).toUri().toString();
        THUMB_LOADER.submit(() -> {
            Image img = new Image(url, false); // carrega aqui mesmo, fora da tela
            Image body = img.isError() || img.getWidth() != 64 ? null : SkinRenderer.body(img, false, 4, slim);
            PeppaApp.ui(() -> {
                if (body != null) thumbs.put(key, body);
                view.setImage(body);
            });
        });
    }

    /** Duas linhas de trabalho para as miniaturas (não trava a tela nem o resto do launcher). */
    private static final java.util.concurrent.ExecutorService THUMB_LOADER =
            java.util.concurrent.Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "peppa-skin-thumbs");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            });

    // ---------------------------------------------------------------- seleção de várias skins

    private void toggleSelect(Config.WardrobeItem it, boolean range, List<Config.WardrobeItem> shownItems) {
        if (range && lastPicked != null) {
            // Shift: marca tudo entre a última marcada e esta
            int a = -1, b = -1;
            for (int i = 0; i < shownItems.size(); i++) {
                if (shownItems.get(i).file.equals(lastPicked)) a = i;
                if (shownItems.get(i) == it) b = i;
            }
            if (a >= 0 && b >= 0) {
                for (int i = Math.min(a, b); i <= Math.max(a, b); i++) selection.add(shownItems.get(i).file);
                lastPicked = it.file;
                renderCloset();
                return;
            }
        }
        if (!selection.remove(it.file)) selection.add(it.file);
        lastPicked = it.file;
        renderCloset();
    }

    private List<Config.WardrobeItem> selectedItems() {
        return app.cfg.wardrobe.stream().filter(w -> w.file != null && selection.contains(w.file)).toList();
    }

    private void updateSelectionBar() {
        selection.removeIf(f -> app.cfg.wardrobe.stream().noneMatch(w -> f.equals(w.file)));
        int n = selection.size();
        selectionBar.setVisible(n > 0);
        selectionBar.setManaged(n > 0);
        selectionCount.setText(t("skins.selected", String.valueOf(n)));
    }

    private void selectAllVisible() {
        for (Config.WardrobeItem w : visibleItems) selection.add(w.file);
        renderCloset();
    }

    private void clearSelection() {
        selection.clear();
        lastPicked = null;
        renderCloset();
    }

    private ContextMenu bulkMoveMenu() {
        ContextMenu m = new ContextMenu();
        MenuItem none = new MenuItem(t("skins.folder.none"));
        none.setOnAction(e -> moveMany(""));
        m.getItems().add(none);
        for (String f : app.skins.wardrobeFolders()) {
            MenuItem mi = new MenuItem("📁 " + f.replace("/", " › "));
            mi.setOnAction(e -> moveMany(f));
            m.getItems().add(mi);
        }
        m.getItems().add(new SeparatorMenuItem());
        MenuItem fresh = new MenuItem("+ " + t("skins.folder.new"));
        fresh.setOnAction(e -> {
            TextInputDialog d = new TextInputDialog();
            app.style(d);
            d.setTitle(t("skins.folder.new"));
            d.setHeaderText(t("skins.folder.new.header"));
            d.setContentText(t("skins.folder.new.label"));
            d.showAndWait().map(String::trim).filter(s -> !s.isBlank()).ifPresent(this::moveMany);
        });
        m.getItems().add(fresh);
        return m;
    }

    private ContextMenu bulkModelMenu() {
        ContextMenu m = new ContextMenu();
        for (String model : new String[]{null, "classic", "slim"}) {
            MenuItem mi = new MenuItem(modelName(model));
            mi.setOnAction(e -> {
                List<Config.WardrobeItem> items = selectedItems();
                for (Config.WardrobeItem w : items) w.model = model;
                app.save();
                app.status(t("skins.bulk.model", String.valueOf(items.size()), modelName(model)));
                app.refreshAll();
                renderCloset();
            });
            m.getItems().add(mi);
        }
        return m;
    }

    private void moveMany(String folder) {
        List<Config.WardrobeItem> items = selectedItems();
        int ok = 0;
        try {
            Files.createDirectories(app.skins.wardrobeFolder(folder));
        } catch (Exception ignored) {
        }
        for (Config.WardrobeItem w : items) {
            try {
                String old = app.skins.moveToFolder(w, folder);
                for (Account acc : app.cfg.accounts) if (old.equals(acc.skinPath)) acc.skinPath = w.file;
                ok++;
            } catch (Exception e) {
                app.log("Mover skin " + w.name + ": " + e.getMessage());
            }
        }
        app.save();
        selection.clear();
        app.status(t("skins.bulk.moved", String.valueOf(ok), folder.isEmpty() ? t("skins.folder.none") : folder));
        app.refreshAll();
        renderCloset();
    }

    /** Apaga as selecionadas: os arquivos vão para a Lixeira (dá para recuperar). */
    private void deleteMany() {
        List<Config.WardrobeItem> items = selectedItems();
        if (items.isEmpty()) return;
        if (!app.confirm(t("skins.bulk.delete"), t("skins.bulk.delete.text", String.valueOf(items.size())))) return;
        for (Config.WardrobeItem w : items) {
            for (Account acc : app.cfg.accounts) if (w.file.equals(acc.skinPath)) acc.skinPath = null;
            app.cfg.wardrobe.remove(w);
            trash(w);
        }
        app.save();
        selection.clear();
        app.status(t("skins.bulk.deleted", String.valueOf(items.size())));
        app.refreshAll();
        shown();
    }

    /** Manda o arquivo da skin para a Lixeira; se o sistema não tiver Lixeira, apaga. */
    private void trash(Config.WardrobeItem w) {
        try {
            java.io.File f = Path.of(w.file).toFile();
            if (!f.toPath().toAbsolutePath().normalize().startsWith(app.skins.wardrobeDir().toAbsolutePath().normalize())) return;
            if (java.awt.Desktop.isDesktopSupported()
                    && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.MOVE_TO_TRASH)
                    && java.awt.Desktop.getDesktop().moveToTrash(f)) return;
            app.skins.deleteFromWardrobe(w);
        } catch (Exception e) {
            app.log("Apagar skin " + w.name + ": " + e.getMessage());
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
        // Mover para outra pasta
        Menu move = new Menu(t("skins.moveTo"));
        String here = folderOf(it);
        MenuItem none = new MenuItem((here.isEmpty() ? "✓  " : "     ") + t("skins.folder.none"));
        none.setOnAction(e -> moveTo(it, ""));
        move.getItems().add(none);
        for (String f : app.skins.wardrobeFolders()) {
            MenuItem mi = new MenuItem((f.equals(here) ? "✓  " : "     ") + "📁 " + f);
            mi.setOnAction(e -> moveTo(it, f));
            move.getItems().add(mi);
        }
        move.getItems().add(new SeparatorMenuItem());
        MenuItem fresh = new MenuItem("+ " + t("skins.folder.new"));
        fresh.setOnAction(e -> newFolder(it));
        move.getItems().add(fresh);
        return new ContextMenu(model, move, new SeparatorMenuItem(), rename, open, del);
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
        trash(it);
        app.save();
        app.refreshAll();
        shown();
    }

    private Config.WardrobeItem store(Path png, String name) throws Exception {
        String folder = storeFolder != null ? storeFolder : currentFolder == null ? "" : currentFolder;
        if (Config.randomName(name)) name = app.cfg.freeSkinName();
        Config.WardrobeItem it = app.skins.addToWardrobe(png, name, folder);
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
        // Importa com as subpastas: "Minhas skins/PvP/x.png" vira a pasta "Minhas skins/PvP" no guarda-roupa.
        Path base = dir.toPath();
        String prefix = (currentFolder == null || currentFolder.isEmpty() ? "" : currentFolder + "/") + dir.getName();
        int ok = 0;
        int skipped = 0;
        try (java.util.stream.Stream<Path> s = Files.walk(base, 6)) {
            for (Path f : s.filter(Files::isRegularFile).filter(p -> p.toString().toLowerCase().endsWith(".png")).sorted().toList()) {
                Path rel = base.relativize(f.getParent());
                storeFolder = rel.toString().isEmpty() ? prefix : prefix + "/" + rel.toString().replace('\\', '/');
                if (addPng(f.toFile(), false, true)) ok++;
                else skipped++;
            }
        } catch (Exception e) {
            app.alert(t("skins.saveError"), peppa.core.Friendly.text(e));
        } finally {
            storeFolder = null;
        }
        searchStatus.setText(t("skins.imported", String.valueOf(ok), String.valueOf(skipped)));
        shown();
    }

    /** Pasta para onde vão as skins guardadas agora (null = a pasta aberta no guarda-roupa). */
    private String storeFolder;

    private void addMany(List<File> files) {
        int ok = 0;
        int skipped = 0;
        for (File f : files) {
            if (f.isDirectory()) continue;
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
            if (!quiet) app.alert(t("skins.saveError"), peppa.core.Friendly.text(e));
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
            app.alert(t("skins.saveError"), peppa.core.Friendly.text(e));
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
                    searchStatus.setText(t("skins.saveError") + ": " + peppa.core.Friendly.text(e));
                }
            });
        });
    }
}
