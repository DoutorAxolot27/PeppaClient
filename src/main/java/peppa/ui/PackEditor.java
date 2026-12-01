package peppa.ui;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.scene.control.ComboBox;
import javafx.util.StringConverter;
import peppa.core.ContentKind;
import peppa.core.CurseForgeClient;
import peppa.core.ModpackCreator;
import peppa.core.ModrinthClient;
import peppa.core.Profile;
import peppa.core.Progress;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static peppa.core.I18n.t;

/**
 * Editor do modpack próprio: busca no Modrinth ou no CurseForge à esquerda, os mods do pack à direita,
 * .jar próprios e exportação .mrpack.
 */
final class PackEditor {
    private final ModpackCreator creator;
    private final Profile profile;
    private final Consumer<String> log;
    private final Consumer<String> browse;
    private final Supplier<String> cfKey;
    private final Stage stage = new Stage();
    private final Image fallbackIcon;

    private final TextField query = new TextField();
    private final ObservableList<ModpackCreator.Hit> results = FXCollections.observableArrayList();
    private final ObservableList<ModpackCreator.Entry> mods = FXCollections.observableArrayList();
    private final Set<String> inPack = new HashSet<>();
    private final Label status = new Label();
    private final Label packTitle = new Label();
    private final Label sourceNote = new Label();
    private final Hyperlink blockedLink = new Hyperlink();
    private final ToggleButton modrinthBtn = new ToggleButton("Modrinth");
    private final ToggleButton cfBtn = new ToggleButton("CurseForge");
    private final CheckBox includeConfig = new CheckBox(t("editor.includeConfig"));
    private final ToggleGroup kindGroup = new ToggleGroup();
    private final ComboBox<String> sort = new ComboBox<>();
    private final ComboBox<ModrinthClient.Category> category = new ComboBox<>();
    private final Map<String, List<ModrinthClient.Category>> categoryCache = new HashMap<>();
    private static final String[] SORTS = {"relevance", "downloads", "newest", "updated"};
    private static final ModrinthClient.Category ALL = new ModrinthClient.Category("", "");
    /** Tipo dos resultados que estão na lista (o botão "Adicionar" usa este). */
    private ContentKind resultsKind = ContentKind.MOD;
    private final Button addFile = new Button();
    private final Label packHint = new Label();
    private final Label emptyLabel = new Label();
    private boolean loadingFilters;
    private volatile boolean busy;
    private int searchId;
    private int categoryId;

    PackEditor(Window owner, ModpackCreator creator, Profile profile, Image fallbackIcon, Image modrinthIcon,
               Image cfIcon, Supplier<String> cfKey, Consumer<String> browse, Consumer<String> log) {
        this.creator = creator;
        this.profile = profile;
        this.fallbackIcon = fallbackIcon;
        this.cfKey = cfKey;
        this.browse = browse;
        this.log = log;
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Modpack: " + profile.name);

        // --- de onde vêm os mods
        ToggleGroup src = new ToggleGroup();
        for (ToggleButton b : new ToggleButton[]{modrinthBtn, cfBtn}) {
            b.setToggleGroup(src);
            b.getStyleClass().add("nav");
        }
        modrinthBtn.getStyleClass().add("purple");
        cfBtn.getStyleClass().add("red");
        modrinthBtn.setGraphic(icon(modrinthIcon, 18));
        cfBtn.setGraphic(icon(cfIcon, 18));
        modrinthBtn.setSelected(true);
        src.selectedToggleProperty().addListener((o, a, b) -> {
            if (b == null) a.setSelected(true); // sempre uma fonte escolhida
            else filtersChanged();
        });

        // --- abas: mods, shaders, texturas, data packs, mapas
        HBox kinds = new HBox(6);
        kinds.setAlignment(Pos.CENTER_LEFT);
        for (ContentKind k : ContentKind.values()) {
            ToggleButton b = new ToggleButton(t(k.key()));
            b.setUserData(k);
            b.setToggleGroup(kindGroup);
            b.getStyleClass().add("kind-tab");
            if (k == ContentKind.MOD) b.setSelected(true);
            kinds.getChildren().add(b);
        }
        kindGroup.selectedToggleProperty().addListener((o, a, b) -> {
            if (b == null) a.setSelected(true);
            else filtersChanged();
        });

        // --- filtros: ordem e categoria
        sort.getItems().setAll(SORTS);
        sort.setConverter(new StringConverter<>() {
            @Override
            public String toString(String s) {
                return s == null ? "" : t("editor.sort." + s);
            }

            @Override
            public String fromString(String s) {
                return s;
            }
        });
        sort.setValue("downloads");
        sort.valueProperty().addListener((o, a, b) -> {
            if (!loadingFilters) search();
        });
        category.setConverter(new StringConverter<>() {
            @Override
            public String toString(ModrinthClient.Category c) {
                return c == null || c == ALL ? t("editor.category.all") : c.label();
            }

            @Override
            public ModrinthClient.Category fromString(String s) {
                return null;
            }
        });
        category.getItems().setAll(ALL);
        category.setValue(ALL);
        category.setVisibleRowCount(14);
        category.valueProperty().addListener((o, a, b) -> {
            if (!loadingFilters) search();
        });
        Label sortLbl = new Label(t("editor.sort"));
        Label catLbl = new Label(t("editor.category"));
        sortLbl.getStyleClass().addAll("muted", "small");
        catLbl.getStyleClass().addAll("muted", "small");
        HBox filters = new HBox(8, sortLbl, sort, catLbl, category);
        filters.setAlignment(Pos.CENTER_LEFT);
        Label versionLbl = new Label(profile.describe());
        versionLbl.getStyleClass().add("muted");
        HBox sources = new HBox(8, modrinthBtn, cfBtn, new Region(), versionLbl);
        HBox.setHgrow(sources.getChildren().get(2), Priority.ALWAYS);
        sources.setAlignment(Pos.CENTER_LEFT);

        // --- busca
        query.setPromptText(t("editor.searchPrompt"));
        query.setOnAction(e -> search());
        Button go = new Button(t("common.search"));
        go.setOnAction(e -> search());
        HBox.setHgrow(query, Priority.ALWAYS);
        HBox searchRow = new HBox(8, query, go);
        sourceNote.getStyleClass().addAll("muted", "small");
        sourceNote.setWrapText(true);
        ListView<ModpackCreator.Hit> resultList = new ListView<>(results);
        resultList.setCellFactory(lv -> new HitCell());
        resultList.setPlaceholder(new Label(t("editor.noResults")));
        VBox.setVgrow(resultList, Priority.ALWAYS);
        VBox leftBox = new VBox(10, sources, kinds, searchRow, filters, sourceNote, resultList);
        leftBox.setPadding(new Insets(12));

        // --- mods do pack
        packTitle.getStyleClass().add("section-title");
        ListView<ModpackCreator.Entry> modList = new ListView<>(mods);
        modList.setCellFactory(lv -> new EntryCell());
        emptyLabel.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        modList.setPlaceholder(emptyLabel);
        VBox.setVgrow(modList, Priority.ALWAYS);
        addFile.setOnAction(e -> chooseFiles());
        Button openDir = new Button(t("common.openFolder"));
        openDir.setOnAction(e -> {
            java.nio.file.Path dir = creator.folder(profile, kind());
            try {
                java.nio.file.Files.createDirectories(dir);
            } catch (Exception ignored) {
            }
            browse.accept(dir.toUri().toString());
        });
        HBox rightButtons = new HBox(8, addFile, openDir);
        packHint.getStyleClass().addAll("muted", "small");
        packHint.setWrapText(true);
        VBox rightBox = new VBox(10, packTitle, modList, packHint, rightButtons);
        rightBox.setPadding(new Insets(12));
        rightBox.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        rightBox.setOnDragDropped(e -> {
            addFiles(e.getDragboard().getFiles());
            e.setDropCompleted(true);
            e.consume();
        });

        SplitPane split = new SplitPane(leftBox, rightBox);
        split.setDividerPositions(0.58);

        // --- rodapé
        Button export = new Button(t("editor.export"));
        export.getStyleClass().add("btn-fill");
        export.setOnAction(e -> export());
        Button close = new Button(t("common.close"));
        close.setOnAction(e -> stage.close());
        status.getStyleClass().add("muted");
        status.setMinWidth(0);
        blockedLink.setVisible(false);
        blockedLink.setManaged(false);
        HBox statusBox = new HBox(6, status, blockedLink);
        statusBox.setAlignment(Pos.CENTER_LEFT);
        statusBox.setMinWidth(0);
        HBox.setHgrow(statusBox, Priority.ALWAYS);
        HBox bottom = new HBox(10, statusBox, includeConfig, export, close);
        bottom.setAlignment(Pos.CENTER_RIGHT);
        bottom.setPadding(new Insets(10, 12, 12, 12));

        BorderPane root = new BorderPane(split);
        root.getStyleClass().add("root-pane");
        root.setBottom(bottom);
        Scene scene = new Scene(root, 1060, 680);
        if (owner.getScene() != null) scene.getStylesheets().setAll(owner.getScene().getStylesheets());
        stage.setScene(scene);
    }

    void showAndWait() {
        reload();
        filtersChanged();
        stage.showAndWait();
    }

    private boolean curseforge() {
        return cfBtn.isSelected();
    }

    private ContentKind kind() {
        return kindGroup.getSelectedToggle() == null ? ContentKind.MOD : (ContentKind) kindGroup.getSelectedToggle().getUserData();
    }

    private String sortValue() {
        String s = sort.getValue();
        // "Relevância" sem texto na busca não tem o que comparar: mostra os mais baixados.
        return "relevance".equals(s) && query.getText().isBlank() ? null : s;
    }

    /** Trocou a fonte ou a aba: troca o texto da busca, recarrega as categorias e busca de novo. */
    private void filtersChanged() {
        ContentKind k = kind();
        reload(); // a lista da direita mostra o que o modpack tem desse tipo
        query.setPromptText(t("editor.searchPrompt." + k.name().toLowerCase()));
        loadingFilters = true;
        category.getItems().setAll(ALL);
        category.setValue(ALL);
        loadingFilters = false;
        search();
        boolean cf = curseforge();
        if (cf && (cfKey.get() == null || cfKey.get().isBlank())) return;
        if (!cf && !k.onModrinth()) return;
        String cacheKey = (cf ? "cf:" : "mr:") + k;
        List<ModrinthClient.Category> cached = categoryCache.get(cacheKey);
        if (cached != null) {
            setCategories(cached);
            return;
        }
        int my = ++categoryId;
        Thread th = new Thread(() -> {
            try {
                List<ModrinthClient.Category> list = cf ? new CurseForgeClient(cfKey.get()).categories(k)
                        : creator.modrinth().categories(k);
                Platform.runLater(() -> {
                    categoryCache.put(cacheKey, list);
                    if (my == categoryId) setCategories(list);
                });
            } catch (Exception e) {
                log.accept("Categorias: " + e.getMessage());
            }
        }, "peppa-pack-categories");
        th.setDaemon(true);
        th.start();
    }

    private void setCategories(List<ModrinthClient.Category> list) {
        loadingFilters = true;
        category.getItems().setAll(ALL);
        category.getItems().addAll(list);
        category.setValue(ALL);
        loadingFilters = false;
    }

    private void reload() {
        try {
            List<ModpackCreator.Entry> all = creator.load(profile).mods;
            inPack.clear();
            for (ModpackCreator.Entry e : all) if (e.projectId != null) inPack.add(e.projectId);
            // A lista da direita acompanha a aba: Mods, Shaders, Texturas, Data packs ou Mapas
            ContentKind k = kind();
            List<ModpackCreator.Entry> list = creator.contents(profile, k);
            mods.setAll(list);
            long tracked = list.stream().filter(e -> !e.extra).count();
            packTitle.setText(t("editor.inPackKind", t(k.key()), String.valueOf(tracked)));
            addFile.setText(t("editor.addFile." + k.name().toLowerCase()));
            emptyLabel.setText(t("editor.packEmptyKind", t(k.key())));
            packHint.setText(k == ContentKind.WORLD ? t("editor.worldsHint") : t("editor.folderHint", k.folder + "/"));
            results.setAll(List.copyOf(results)); // redesenha "Adicionar" / "No pack"
        } catch (Exception e) {
            status.setText(t("common.error", e.getMessage()));
        }
    }

    private void search() {
        String q = query.getText();
        boolean cf = curseforge();
        ContentKind k = kind();
        String s = sortValue();
        ModrinthClient.Category c = category.getValue();
        String cat = c == null || c == ALL ? null : c.name();
        int my = ++searchId;
        hideLink();
        if (cf && (cfKey.get() == null || cfKey.get().isBlank())) {
            results.clear();
            sourceNote.setText(t("editor.cf.needKey"));
            status.setText(t("editor.cf.noKey"));
            return;
        }
        if (!cf && !k.onModrinth()) {
            results.clear();
            sourceNote.setText(t("editor.worldsOnlyCf"));
            status.setText("");
            return;
        }
        String note = cf ? t("editor.cf.note") : t("editor.modrinth.note");
        String kindNote = switch (k) {
            case SHADER -> t("editor.note.shader");
            case DATAPACK -> t("editor.note.datapack");
            case WORLD -> t("editor.note.world");
            default -> "";
        };
        sourceNote.setText(kindNote.isEmpty() ? note : kindNote + "  " + note);
        status.setText(q.isBlank() ? t("editor.popular", profile.describe()) : t("editor.searching", q));
        background(() -> {
            List<ModpackCreator.Hit> hits = cf
                    ? new CurseForgeClient(cfKey.get()).search(q, profile.mcVersion, profile.loader, k, s, cat)
                    : creator.modrinth().search(q, profile.mcVersion, profile.loader, k, s, cat).stream()
                    .map(h -> new ModpackCreator.Hit(ModpackCreator.MODRINTH, h.projectId(), h.title(), h.description(),
                            h.iconUrl(), h.downloads(), h.author())).toList();
            Platform.runLater(() -> {
                if (my != searchId) return;
                resultsKind = k;
                results.setAll(hits);
                status.setText(t("editor.results", String.valueOf(hits.size()), cf ? "CurseForge" : "Modrinth"));
            });
        });
    }

    private void add(ModpackCreator.Hit hit) {
        if (busy) return;
        busy = true;
        ContentKind k = resultsKind;
        hideLink();
        status.setText(t("editor.adding", hit.title()));
        Progress pr = new Progress() {
            @Override
            public void update(String stageText, double fraction) {
                Platform.runLater(() -> status.setText(stageText));
            }

            @Override
            public void log(String line) {
                log.accept(line);
            }
        };
        Thread t = new Thread(() -> {
            try {
                List<ModpackCreator.Entry> added = ModpackCreator.CURSEFORGE.equals(hit.source())
                        ? creator.addCurseForge(profile, Long.parseLong(hit.id().substring(3)), k,
                        new CurseForgeClient(cfKey.get()), pr)
                        : creator.addMod(profile, hit.id(), k, pr);
                long deps = added.stream().filter(e -> e.dependency).count();
                Platform.runLater(() -> {
                    reload();
                    status.setText(deps > 0 ? t("editor.addedDeps", hit.title(), String.valueOf(deps)) : t("editor.added", hit.title()));
                });
            } catch (ModpackCreator.BlockedException e) {
                Platform.runLater(() -> {
                    status.setText(e.getMessage());
                    showLink(t("editor.openDownloadPage"), e.link);
                });
            } catch (Exception e) {
                Platform.runLater(() -> status.setText(t("common.error", e.getMessage())));
                log.accept("Editor de modpack: " + e.getMessage());
            } finally {
                busy = false;
            }
        }, "peppa-pack-add");
        t.setDaemon(true);
        t.start();
    }

    private void showLink(String text, String url) {
        blockedLink.setText(text + " ↗");
        blockedLink.setOnAction(e -> browse.accept(url));
        blockedLink.setVisible(true);
        blockedLink.setManaged(true);
    }

    private void hideLink() {
        blockedLink.setVisible(false);
        blockedLink.setManaged(false);
    }

    private void remove(ModpackCreator.Entry e) {
        try {
            creator.remove(profile, e);
            reload();
            status.setText(t("editor.removed", e.title));
        } catch (Exception ex) {
            status.setText(t("common.error", ex.getMessage()));
        }
    }

    /** Escolhe arquivos do tipo da aba: .jar (mods), .zip (shaders, texturas, data packs) ou a pasta de um mundo. */
    private void chooseFiles() {
        ContentKind k = kind();
        if (k == ContentKind.WORLD) {
            javafx.stage.DirectoryChooser dc = new javafx.stage.DirectoryChooser();
            dc.setTitle(t("editor.addFile.world"));
            File dir = dc.showDialog(stage);
            if (dir != null) addFiles(List.of(dir));
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle(t("editor.addFile." + k.name().toLowerCase()));
        if (k == ContentKind.MOD) fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Mods (.jar)", "*.jar"));
        else fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(t(k.key()) + " (.zip)", "*.zip"));
        List<File> files = fc.showOpenMultipleDialog(stage);
        if (files != null) addFiles(files);
    }

    /** Coloca os arquivos na pasta do tipo da aba aberta (também ao arrastar para a lista). */
    private void addFiles(List<File> files) {
        ContentKind k = kind();
        int n = 0;
        for (File f : files) {
            String low = f.getName().toLowerCase();
            boolean ok = switch (k) {
                case MOD -> low.endsWith(".jar");
                case WORLD -> f.isDirectory() || low.endsWith(".zip");
                default -> low.endsWith(".zip") || f.isDirectory();
            };
            if (!ok) continue;
            try {
                creator.addLocal(profile, f.toPath(), k);
                n++;
            } catch (Exception e) {
                status.setText(t("common.error", f.getName() + ": " + e.getMessage()));
            }
        }
        reload();
        if (n > 0) status.setText(t("editor.filesAdded", String.valueOf(n), t(k.key())));
    }

    private void include(ModpackCreator.Entry e) {
        try {
            creator.includeWorld(profile, e);
            reload();
            status.setText(t("editor.included", e.title));
        } catch (Exception ex) {
            status.setText(t("common.error", ex.getMessage()));
        }
    }

    private void export() {
        FileChooser fc = new FileChooser();
        fc.setTitle(t("editor.saveTitle"));
        fc.setInitialFileName(profile.name.replaceAll("[\\\\/:*?\"<>|]", "") + ".mrpack");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Modrinth modpack (.mrpack)", "*.mrpack"));
        File f = fc.showSaveDialog(stage);
        if (f == null) return;
        boolean cfg = includeConfig.isSelected();
        status.setText(t("editor.exporting"));
        background(() -> {
            creator.export(profile, f.toPath(), cfg);
            Platform.runLater(() -> status.setText(t("editor.exported", f.toString())));
            log.accept("Modpack exportado: " + f);
        });
    }

    private interface Job {
        void run() throws Exception;
    }

    private void background(Job job) {
        Thread t = new Thread(() -> {
            try {
                job.run();
            } catch (Exception e) {
                Platform.runLater(() -> status.setText(t("common.error", e.getMessage())));
                log.accept("Editor de modpack: " + e.getMessage());
            }
        }, "peppa-pack-editor");
        t.setDaemon(true);
        t.start();
    }

    private static ImageView icon(Image img, double size) {
        ImageView v = new ImageView(img);
        v.setFitWidth(size);
        v.setFitHeight(size);
        return v;
    }

    private StackPane icon(String url, double size) {
        ImageView v = new ImageView();
        v.setFitWidth(size);
        v.setFitHeight(size);
        v.setPreserveRatio(true);
        v.setSmooth(true);
        IconLoader.load(url, v, fallbackIcon);
        StackPane box = new StackPane(v);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        return box;
    }

    /** A linha acompanha a largura da lista: o botão fica sempre visível e o texto quebra. */
    private static void fitToList(HBox row, ListView<?> lv) {
        if (lv == null) return;
        row.prefWidthProperty().bind(lv.widthProperty().subtract(36));
        row.maxWidthProperty().bind(lv.widthProperty().subtract(36));
    }

    private static String compact(long n) {
        if (n >= 1_000_000) return String.format("%.1f M", n / 1_000_000.0);
        if (n >= 1_000) return String.format("%.0f k", n / 1_000.0);
        return String.valueOf(n);
    }

    private final class HitCell extends ListCell<ModpackCreator.Hit> {
        @Override
        protected void updateItem(ModpackCreator.Hit h, boolean empty) {
            super.updateItem(h, empty);
            if (empty || h == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            Label title = new Label(h.title());
            title.getStyleClass().add("pack-name");
            Label desc = new Label(h.description());
            desc.setWrapText(true);
            desc.getStyleClass().add("muted");
            Label meta = new Label(t("editor.meta", h.author(), compact(h.downloads())));
            meta.getStyleClass().addAll("muted", "small");
            VBox text = new VBox(2, title, desc, meta);
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            boolean has = inPack.contains(h.id());
            Button add = new Button(has ? "✓ " + t("editor.inPackShort") : t("common.add"));
            add.setMinWidth(Region.USE_PREF_SIZE);
            add.setDisable(has);
            add.getStyleClass().add("btn-fill");
            if (ModpackCreator.CURSEFORGE.equals(h.source())) add.getStyleClass().add("red");
            add.setOnAction(e -> add(h));
            HBox row = new HBox(10, icon(h.iconUrl(), 44), text, add);
            row.setAlignment(Pos.CENTER_LEFT);
            fitToList(row, getListView());
            setText(null);
            setGraphic(row);
        }
    }

    private final class EntryCell extends ListCell<ModpackCreator.Entry> {
        @Override
        protected void updateItem(ModpackCreator.Entry e, boolean empty) {
            super.updateItem(e, empty);
            if (empty || e == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            Label title = new Label(e.title);
            title.getStyleClass().add("pack-name");
            String from = e.extra ? t("editor.notInPack")
                    : e.local ? (e.kind == null ? t("editor.ownJar") : t("editor.ownFile"))
                    : ModpackCreator.CURSEFORGE.equals(e.source) ? "CurseForge" : "Modrinth";
            String kindName = t(ContentKind.of(e.kind).key());
            String tag = kindName + " · " + (e.local ? from
                    : from + (e.dependency ? " · " + t("editor.dependency") : "") + " · " + e.versionNumber);
            Label info = new Label(tag);
            info.getStyleClass().addAll("muted", "small");
            VBox text = new VBox(2, title, info);
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            Button del;
            if (e.extra) {
                // mundo que está na pasta mas fora do modpack: só entra se pedir
                del = new Button(t("editor.include"));
                del.getStyleClass().add("btn-fill");
                del.setOnAction(ev -> include(e));
            } else {
                del = new Button(t("common.remove"));
                del.getStyleClass().add("red");
                del.setOnAction(ev -> remove(e));
            }
            del.setMinWidth(Region.USE_PREF_SIZE);
            HBox row = new HBox(10, icon(e.iconUrl, 32), text, del);
            row.setAlignment(Pos.CENTER_LEFT);
            fitToList(row, getListView());
            setText(null);
            setGraphic(row);
        }
    }
}
