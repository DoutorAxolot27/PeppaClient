package peppa.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import peppa.core.Profile;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static peppa.core.I18n.t;

/**
 * Janela "Mudar o ícone": mostra os ícones do launcher e todas as imagens que você colocou na pasta icons/,
 * com pesquisa, adicionar (ou arrastar), remover e abrir a pasta. Clique duplo escolhe.
 */
final class IconPicker {
    /** Ícones que vêm com o launcher (guardados no perfil como "builtin:nome"). */
    static final List<String> BUILTIN = List.of("peppa", "george", "modrinth", "curseforge", "prism", "zip", "custom");
    static final String BUILTIN_PREFIX = "builtin:";
    private static final String[] EXT = {".png", ".jpg", ".jpeg", ".gif", ".bmp"};

    private final PeppaApp app;
    private final Profile profile;
    private final Stage stage = new Stage();
    private final FlowPane grid = new FlowPane(10, 10);
    private final TextField search = new TextField();
    private final Button remove = new Button(t("icons.remove"));
    private final Button ok = new Button(t("common.ok"));
    /** Escolha atual: "builtin:george", caminho de uma imagem, ou null = padrão. */
    private String selected;
    private String result;
    private boolean chosen;

    private IconPicker(PeppaApp app, Profile profile) {
        this.app = app;
        this.profile = profile;
        this.selected = profile.icon;
        stage.initOwner(app.stage);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(t("icons.title", profile.name));

        search.setPromptText(t("icons.search"));
        search.textProperty().addListener((o, a, b) -> render());
        grid.setPadding(new Insets(10));
        ScrollPane scroll = new ScrollPane(grid);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Button add = new Button(t("icons.add"));
        add.setOnAction(e -> chooseFiles());
        remove.setOnAction(e -> removeSelected());
        Button open = new Button(t("icons.openFolder"));
        open.setOnAction(e -> {
            try {
                Files.createDirectories(folder());
            } catch (Exception ignored) {
            }
            app.openPath(folder());
        });
        Button reset = new Button(t("profile.icon.reset"));
        reset.setOnAction(e -> finish(null));
        ok.getStyleClass().add("btn-fill");
        ok.setDefaultButton(true);
        ok.setOnAction(e -> finish(selected));
        Button cancel = new Button(t("common.cancel"));
        cancel.setCancelButton(true);
        cancel.setOnAction(e -> stage.close());
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox bottom = new HBox(8, add, remove, open, gap, reset, ok, cancel);
        for (Button b : new Button[]{add, remove, open, reset, ok, cancel}) b.setMinWidth(Region.USE_PREF_SIZE);
        bottom.setAlignment(Pos.CENTER_LEFT);

        Label hint = new Label(t("icons.hint"));
        hint.getStyleClass().addAll("muted", "small");
        VBox box = new VBox(10, search, scroll, hint, bottom);
        box.setPadding(new Insets(14));
        BorderPane root = new BorderPane(box);
        root.getStyleClass().add("root-pane");
        root.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        root.setOnDragDropped(e -> {
            addFiles(e.getDragboard().getFiles());
            e.setDropCompleted(true);
            e.consume();
        });
        Scene scene = new Scene(root, 900, 600);
        if (app.stage.getScene() != null) scene.getStylesheets().setAll(app.stage.getScene().getStylesheets());
        stage.setScene(scene);
        // Mexeu na pasta pelo Explorer e voltou: mostra as imagens novas.
        stage.focusedProperty().addListener((o, was, is) -> {
            if (is) render();
        });
    }

    /**
     * Abre a janela e espera a escolha.
     * @return true se o usuário escolheu (o ícone fica em profile.icon), false se cancelou
     */
    static boolean pick(PeppaApp app, Profile profile) {
        IconPicker p = new IconPicker(app, profile);
        p.render();
        p.stage.showAndWait();
        if (p.chosen) profile.icon = p.result;
        return p.chosen;
    }

    private Path folder() {
        return app.dirs().root.resolve("icons");
    }

    private static boolean isImage(Path f) {
        String n = f.getFileName().toString().toLowerCase(Locale.ROOT);
        for (String e : EXT) if (n.endsWith(e)) return true;
        return false;
    }

    private List<Path> userIcons() {
        if (!Files.isDirectory(folder())) return List.of();
        try (Stream<Path> s = Files.list(folder())) {
            return s.filter(Files::isRegularFile).filter(IconPicker::isImage)
                    .sorted((a, b) -> a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString())).toList();
        } catch (Exception e) {
            return List.of();
        }
    }

    private void render() {
        grid.getChildren().clear();
        String q = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
        for (String b : BUILTIN) {
            if (q.isEmpty() || b.contains(q)) grid.getChildren().add(tile(BUILTIN_PREFIX + b, b, app.icon(b)));
        }
        for (Path f : userIcons()) {
            String name = f.getFileName().toString().replaceAll("\\.[^.]+$", "");
            if (!q.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(q)) continue;
            Image img = new Image(f.toUri().toString(), 64, 64, true, true, true);
            grid.getChildren().add(tile(f.toString(), name, img));
        }
        remove.setDisable(selected == null || selected.startsWith(BUILTIN_PREFIX));
    }

    private VBox tile(String key, String name, Image img) {
        ImageView v = new ImageView(img);
        v.setFitWidth(56);
        v.setFitHeight(56);
        v.setPreserveRatio(true);
        v.setSmooth(true);
        Label n = new Label(name);
        n.getStyleClass().add("small");
        n.setMaxWidth(100);
        n.setAlignment(Pos.CENTER);
        n.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        VBox t = new VBox(6, v, n);
        t.setAlignment(Pos.CENTER);
        t.setPrefSize(110, 96);
        t.setMinSize(110, 96);
        t.getStyleClass().add("icon-tile");
        if (key.equals(selected)) t.getStyleClass().add("selected");
        Tooltip.install(t, new Tooltip(name));
        t.setOnMouseClicked(e -> {
            selected = key;
            if (e.getClickCount() >= 2) finish(key);
            else render();
        });
        return t;
    }

    private void finish(String icon) {
        result = icon;
        chosen = true;
        stage.close();
    }

    private void chooseFiles() {
        FileChooser fc = new FileChooser();
        fc.setTitle(t("icons.add"));
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(t("profile.icon.filter"),
                "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
        List<File> files = fc.showOpenMultipleDialog(stage);
        if (files != null) addFiles(files);
    }

    /** Copia as imagens para a pasta icons/ (nome livre: "logo.png", "logo (2).png"…) e seleciona a última. */
    private void addFiles(List<File> files) {
        if (files == null) return;
        List<String> added = new ArrayList<>();
        for (File f : files) {
            if (!f.isFile() || !isImage(f.toPath())) continue;
            if (new Image(f.toURI().toString()).isError()) continue;
            try {
                Files.createDirectories(folder());
                String n = f.getName();
                int dot = n.lastIndexOf('.');
                String base = n.substring(0, dot);
                String ext = n.substring(dot).toLowerCase(Locale.ROOT);
                Path target = folder().resolve(n);
                for (int i = 2; Files.exists(target); i++) target = folder().resolve(base + " (" + i + ")" + ext);
                Files.copy(f.toPath(), target, StandardCopyOption.REPLACE_EXISTING);
                added.add(target.toString());
            } catch (Exception e) {
                app.alert(t("icons.add"), t("common.error", e.getMessage()));
            }
        }
        if (!added.isEmpty()) selected = added.get(added.size() - 1);
        render();
    }

    /** Apaga a imagem da pasta icons/; perfis que usavam ela voltam para o porco padrão. */
    private void removeSelected() {
        if (selected == null || selected.startsWith(BUILTIN_PREFIX)) return;
        Path f = Path.of(selected);
        if (!app.confirm(t("icons.remove"), t("icons.remove.text", f.getFileName().toString()))) return;
        try {
            if (f.toAbsolutePath().normalize().startsWith(folder().toAbsolutePath().normalize())) Files.deleteIfExists(f);
        } catch (Exception e) {
            app.alert(t("icons.remove"), t("common.error", e.getMessage()));
            return;
        }
        for (Profile p : app.cfg.profiles) if (selected.equals(p.icon)) p.icon = null;
        app.save();
        selected = profile.icon;
        render();
    }
}
