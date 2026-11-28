package peppa.ui;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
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
import peppa.core.ModpackCreator;
import peppa.core.ModrinthClient;
import peppa.core.Profile;
import peppa.core.Progress;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Editor do modpack próprio: busca no Modrinth à esquerda, mods do pack à direita, exportar .mrpack. */
final class PackEditor {
    private final ModpackCreator creator;
    private final Profile profile;
    private final Consumer<String> log;
    private final Stage stage = new Stage();
    private final Image fallbackIcon;

    private final TextField query = new TextField();
    private final ObservableList<ModrinthClient.Hit> results = FXCollections.observableArrayList();
    private final ObservableList<ModpackCreator.Entry> mods = FXCollections.observableArrayList();
    private final Set<String> inPack = new HashSet<>();
    private final Label status = new Label();
    private final Label packTitle = new Label();
    private final CheckBox includeConfig = new CheckBox("Incluir a pasta config/ ao exportar");
    private boolean busy;

    PackEditor(Window owner, ModpackCreator creator, Profile profile, Image fallbackIcon, Consumer<String> log) {
        this.creator = creator;
        this.profile = profile;
        this.fallbackIcon = fallbackIcon;
        this.log = log;
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Modpack: " + profile.name);

        // --- busca
        query.setPromptText("Buscar mods no Modrinth (ex.: jei, sodium, create)…");
        query.setOnAction(e -> search());
        Button go = new Button("Buscar");
        go.setOnAction(e -> search());
        HBox.setHgrow(query, Priority.ALWAYS);
        HBox searchRow = new HBox(8, query, go);
        ListView<ModrinthClient.Hit> resultList = new ListView<>(results);
        resultList.setCellFactory(lv -> new HitCell());
        resultList.setPlaceholder(new Label("Nenhum resultado."));
        VBox.setVgrow(resultList, Priority.ALWAYS);
        Label left = new Label("Modrinth · " + profile.describe());
        left.getStyleClass().add("section-title");
        VBox leftBox = new VBox(10, left, searchRow, resultList);
        leftBox.setPadding(new Insets(12));

        // --- mods do pack
        packTitle.getStyleClass().add("section-title");
        ListView<ModpackCreator.Entry> modList = new ListView<>(mods);
        modList.setCellFactory(lv -> new EntryCell());
        modList.setPlaceholder(new Label("Ainda vazio. Adicione mods da busca\nou arraste .jar para cá."));
        VBox.setVgrow(modList, Priority.ALWAYS);
        Button addJar = new Button("Adicionar .jar próprio");
        addJar.setOnAction(e -> chooseJars());
        VBox rightBox = new VBox(10, packTitle, modList, addJar);
        rightBox.setPadding(new Insets(12));
        rightBox.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        rightBox.setOnDragDropped(e -> {
            addJars(e.getDragboard().getFiles());
            e.setDropCompleted(true);
            e.consume();
        });

        SplitPane split = new SplitPane(leftBox, rightBox);
        split.setDividerPositions(0.55);

        // --- rodapé
        Button export = new Button("Exportar .mrpack");
        export.getStyleClass().add("play-small");
        export.setOnAction(e -> export());
        Button close = new Button("Fechar");
        close.setOnAction(e -> stage.close());
        status.getStyleClass().add("muted");
        status.setMinWidth(0);
        HBox.setHgrow(status, Priority.ALWAYS);
        HBox bottom = new HBox(10, status, includeConfig, export, close);
        bottom.setAlignment(Pos.CENTER_RIGHT);
        bottom.setPadding(new Insets(10, 12, 12, 12));

        BorderPane root = new BorderPane(split);
        root.getStyleClass().add("root-pane");
        root.setBottom(bottom);
        Scene scene = new Scene(root, 1000, 640);
        if (owner.getScene() != null) scene.getStylesheets().setAll(owner.getScene().getStylesheets());
        stage.setScene(scene);
    }

    void showAndWait() {
        reload();
        search();
        stage.showAndWait();
    }

    private void reload() {
        try {
            List<ModpackCreator.Entry> list = creator.load(profile).mods;
            mods.setAll(list);
            inPack.clear();
            for (ModpackCreator.Entry e : list) if (e.projectId != null) inPack.add(e.projectId);
            packTitle.setText("No modpack (" + list.size() + ")");
            refreshResults();
        } catch (Exception e) {
            status.setText("Erro ao ler o pack: " + e.getMessage());
        }
    }

    private void refreshResults() {
        List<ModrinthClient.Hit> copy = List.copyOf(results);
        results.setAll(copy); // redesenha os botões "Adicionar" / "No pack"
    }

    private void search() {
        String q = query.getText();
        status.setText(q.isBlank() ? "Mods mais baixados para " + profile.describe() + "…" : "Buscando \"" + q + "\"…");
        background(() -> {
            List<ModrinthClient.Hit> hits = creator.modrinth().search(q, profile.mcVersion, profile.loader);
            Platform.runLater(() -> {
                results.setAll(hits);
                status.setText(hits.size() + " resultado(s).");
            });
        });
    }

    private void add(ModrinthClient.Hit hit) {
        if (busy) return;
        busy = true;
        status.setText("Adicionando " + hit.title() + "…");
        Progress pr = new Progress() {
            @Override
            public void update(String stage, double fraction) {
                Platform.runLater(() -> status.setText(stage));
            }

            @Override
            public void log(String line) {
                log.accept(line);
            }
        };
        background(() -> {
            try {
                List<ModpackCreator.Entry> added = creator.addMod(profile, hit.projectId(), pr);
                long deps = added.stream().filter(e -> e.dependency).count();
                Platform.runLater(() -> {
                    reload();
                    status.setText(hit.title() + " adicionado" + (deps > 0 ? " + " + deps + " dependência(s)" : "") + ".");
                });
            } finally {
                busy = false;
            }
        });
    }

    private void remove(ModpackCreator.Entry e) {
        try {
            creator.remove(profile, e);
            reload();
            status.setText(e.title + " removido.");
        } catch (Exception ex) {
            status.setText("Erro: " + ex.getMessage());
        }
    }

    private void chooseJars() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Escolha os .jar");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Mods (.jar)", "*.jar"));
        List<File> files = fc.showOpenMultipleDialog(stage);
        if (files != null) addJars(files);
    }

    private void addJars(List<File> files) {
        int n = 0;
        for (File f : files) {
            if (!f.getName().toLowerCase().endsWith(".jar")) continue;
            try {
                creator.addLocalJar(profile, f.toPath());
                n++;
            } catch (Exception e) {
                status.setText("Erro com " + f.getName() + ": " + e.getMessage());
            }
        }
        reload();
        if (n > 0) status.setText(n + " .jar adicionado(s).");
    }

    private void export() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Salvar modpack");
        fc.setInitialFileName(profile.name.replaceAll("[\\\\/:*?\"<>|]", "") + ".mrpack");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Modrinth modpack (.mrpack)", "*.mrpack"));
        File f = fc.showSaveDialog(stage);
        if (f == null) return;
        boolean cfg = includeConfig.isSelected();
        status.setText("Exportando…");
        background(() -> {
            creator.export(profile, f.toPath(), cfg);
            Platform.runLater(() -> status.setText("Exportado: " + f));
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
                Platform.runLater(() -> status.setText("Erro: " + e.getMessage()));
                log.accept("Editor de modpack: " + e.getMessage());
            }
        }, "peppa-pack-editor");
        t.setDaemon(true);
        t.start();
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
        if (n >= 1_000_000) return String.format("%.1f mi", n / 1_000_000.0);
        if (n >= 1_000) return String.format("%.0f mil", n / 1_000.0);
        return String.valueOf(n);
    }

    private final class HitCell extends ListCell<ModrinthClient.Hit> {
        @Override
        protected void updateItem(ModrinthClient.Hit h, boolean empty) {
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
            Label meta = new Label("por " + h.author() + " · " + compact(h.downloads()) + " downloads");
            meta.getStyleClass().add("muted");
            VBox text = new VBox(2, title, desc, meta);
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            Button add = new Button(inPack.contains(h.projectId()) ? "✓ No pack" : "Adicionar");
            add.setMinWidth(Region.USE_PREF_SIZE);
            add.setDisable(inPack.contains(h.projectId()));
            add.getStyleClass().add("play-small");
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
            String tag = e.local ? ".jar próprio" : e.dependency ? "dependência · " + e.versionNumber : e.versionNumber;
            Label info = new Label(tag);
            info.getStyleClass().add("muted");
            VBox text = new VBox(2, title, info);
            HBox.setHgrow(text, Priority.ALWAYS);
            Button del = new Button("Remover");
            del.setMinWidth(Region.USE_PREF_SIZE);
            del.setOnAction(ev -> remove(e));
            text.setMinWidth(0);
            HBox row = new HBox(10, icon(e.iconUrl, 32), text, del);
            row.setAlignment(Pos.CENTER_LEFT);
            fitToList(row, getListView());
            setText(null);
            setGraphic(row);
        }
    }
}
