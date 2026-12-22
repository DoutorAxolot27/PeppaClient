package peppa.ui;

import javafx.scene.layout.StackPane;
import javafx.scene.image.ImageView;
import javafx.scene.control.Tooltip;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import peppa.core.ModpackCreator;
import peppa.core.ModpackImporter;
import peppa.core.Profile;

import java.io.File;
import java.util.List;

import static peppa.core.I18n.t;

/** modpack: importar (Modrinth, CurseForge, Prism, zip), criar o seu, jogar, editar e remover. */
final class PacksPage implements Page {
    private final PeppaApp app;
    private final VBox root = new VBox(14);
    private final ObservableList<Profile> packs = FXCollections.observableArrayList();
    private final Button importBtn = new Button(t("pack.import"));
    private final Button createBtn = new Button(t("pack.create"));
    private final javafx.scene.control.ToggleGroup filterGroup = new javafx.scene.control.ToggleGroup();
    private final HBox filters = new HBox(6);
    private final javafx.scene.layout.FlowPane formats = new javafx.scene.layout.FlowPane();

    PacksPage(PeppaApp app) {
        this.app = app;
        Node head = app.pageHeader(t("nav.modpack"), "blue");

        Label hint = new Label(t("pack.hint"));
        hint.setWrapText(true);
        hint.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        hint.getStyleClass().add("muted");

        formats.setHgap(8);
        formats.setVgap(8);
        for (ModpackImporter.Source s : ModpackImporter.Source.values()) {
            formats.getChildren().add(app.sourceButton(s, 22));
        }

        importBtn.getStyleClass().addAll("btn-fill", "blue");
        importBtn.setOnAction(e -> app.importModpackLink());
        for (String[] f : new String[][]{{"all", "pack.filter.all"}, {"mine", "pack.filter.mine"}, {"imported", "pack.filter.imported"}}) {
            javafx.scene.control.ToggleButton b = new javafx.scene.control.ToggleButton(t(f[1]));
            b.getStyleClass().add("kind-tab");
            b.setToggleGroup(filterGroup);
            b.setUserData(f[0]);
            if (f[0].equals("all")) b.setSelected(true);
            filters.getChildren().add(b);
        }
        filterGroup.selectedToggleProperty().addListener((o, was, is) -> {
            if (is == null) was.setSelected(true);
            else refresh();
        });
        createBtn.setGraphic(app.iconView("custom", 18));
        createBtn.getStyleClass().add("btn-fill");
        createBtn.setOnAction(e -> app.createPack());

        ListView<Profile> list = new ListView<>(packs);
        list.setCellFactory(lv -> new PackCell());
        list.setPlaceholder(new Label(t("pack.empty")));
        VBox.setVgrow(list, Priority.ALWAYS);

        javafx.scene.layout.Region gap = new javafx.scene.layout.Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox buttons = new HBox(10, importBtn, createBtn, gap, filters);
        buttons.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        VBox card = new VBox(14, hint, formats, buttons, list);
        card.getStyleClass().add("card");
        VBox.setVgrow(card, Priority.ALWAYS);

        root.getChildren().addAll(head, card);
        root.setPadding(new Insets(8, 60, 14, 60));
        root.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        root.setOnDragDropped(e -> {
            List<File> files = e.getDragboard().getFiles();
            if (files != null && !files.isEmpty()) app.importModpack(files.get(0).toPath());
            e.setDropCompleted(true);
            e.consume();
        });
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void refresh() {
        String f = filterGroup.getSelectedToggle() == null ? "all" : (String) filterGroup.getSelectedToggle().getUserData();
        packs.setAll(app.cfg.profiles.stream().filter(p -> p.source != null)
                .filter(p -> switch (f) {
                    case "mine" -> ModpackCreator.SOURCE.equals(p.source);
                    case "imported" -> !ModpackCreator.SOURCE.equals(p.source);
                    default -> true;
                }).toList());
        importBtn.setDisable(app.busy());
        formats.setDisable(app.busy());
    }

    private final class PackCell extends ListCell<Profile> {
        @Override
        protected void updateItem(Profile p, boolean empty) {
            super.updateItem(p, empty);
            if (empty || p == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            boolean custom = ModpackCreator.SOURCE.equals(p.source);
            ModpackImporter.Source s = ModpackImporter.Source.of(p.source);
            String origin = custom ? t("pack.mine") : s == null ? "" : s.label;
            Label name = new Label(p.name);
            name.getStyleClass().add("pack-name");
            Label info = new Label((origin.isEmpty() ? "" : origin + " · ") + p.describe()
                    + (p.packVersion == null ? "" : " · " + t("pack.version", p.packVersion)));
            info.getStyleClass().add("muted");
            VBox text = new VBox(2, name, info);
            text.setMinWidth(0);
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            Button play = new Button(t("pack.play"));
            play.getStyleClass().add("btn-fill");
            play.setOnAction(e -> {
                app.selectProfile(p);
                app.show("home");
                app.play(null);
            });
            // Clicar na logo troca a imagem do modpack (ou volta para o porco do George)
            ImageView logo = app.iconView(app.profileIcon(p), 42);
            StackPane logoBox = new StackPane(logo);
            logoBox.setMinSize(42, 42);
            logoBox.setStyle("-fx-cursor: hand;");
            Tooltip.install(logoBox, new Tooltip(t("profile.icon.change")));
            logoBox.setOnMouseClicked(e -> app.chooseProfileIcon(p));
            HBox row = new HBox(12, logoBox, text, gap, play);
            if (custom) {
                Button edit = new Button(t("pack.edit"));
                edit.setOnAction(e -> app.editPack(p));
                row.getChildren().add(edit);
            }
            Button folder = new Button(t("common.folder"));
            folder.setOnAction(e -> app.openPath(p.gameDir(app.dirs())));
            Button del = new Button(t("common.remove"));
            del.getStyleClass().add("red");
            del.setOnAction(e -> app.removeProfile(p));
            row.getChildren().addAll(folder, del);
            row.setAlignment(Pos.CENTER_LEFT);
            setText(null);
            setGraphic(row);
        }
    }
}
