package peppa.ui;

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

/** modpack: importar (Modrinth, CurseForge, Prism, zip), criar o seu, jogar, editar e remover. */
final class PacksPage implements Page {
    private final PeppaApp app;
    private final VBox root = new VBox(14);
    private final ObservableList<Profile> packs = FXCollections.observableArrayList();
    private final Button importBtn = new Button("Importar modpack (.zip / .mrpack)");
    private final Button createBtn = new Button("Criar meu modpack");

    PacksPage(PeppaApp app) {
        this.app = app;
        Label title = new Label("modpack");
        title.getStyleClass().addAll("page-title", "blue");
        Node head = app.pageHeader("modpack", "blue");

        Label hint = new Label("Importe um .zip ou .mrpack (ou arraste o arquivo para cá), ou monte o seu com mods do "
                + "Modrinth. Cada modpack vira uma versão em \"versões\", com a própria pasta de mods.");
        hint.setWrapText(true);
        hint.getStyleClass().add("muted");

        HBox formats = new HBox(20);
        for (ModpackImporter.Source s : ModpackImporter.Source.values()) {
            Label l = new Label(s.label, app.iconView(s.id, 24));
            l.setGraphicTextGap(8);
            formats.getChildren().add(l);
        }
        Label mine = new Label("Meu modpack", app.iconView("custom", 24));
        mine.setGraphicTextGap(8);
        formats.getChildren().add(mine);

        importBtn.getStyleClass().addAll("btn-fill", "blue");
        importBtn.setOnAction(e -> app.chooseModpack());
        createBtn.setGraphic(app.iconView("custom", 18));
        createBtn.getStyleClass().add("btn-fill");
        createBtn.setOnAction(e -> app.createPack());

        ListView<Profile> list = new ListView<>(packs);
        list.setCellFactory(lv -> new PackCell());
        list.setPlaceholder(new Label("Nenhum modpack ainda."));
        VBox.setVgrow(list, Priority.ALWAYS);

        VBox card = new VBox(14, hint, formats, new HBox(10, importBtn, createBtn), list);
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
        packs.setAll(app.cfg.profiles.stream().filter(p -> p.source != null).toList());
        importBtn.setDisable(app.busy());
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
            String origin = custom ? "Meu modpack" : s == null ? "" : s.label;
            Label name = new Label(p.name);
            name.getStyleClass().add("pack-name");
            Label info = new Label((origin.isEmpty() ? "" : origin + " · ") + p.describe()
                    + (p.packVersion == null ? "" : " · versão " + p.packVersion));
            info.getStyleClass().add("muted");
            VBox text = new VBox(2, name, info);
            text.setMinWidth(0);
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            Button play = new Button("Jogar");
            play.getStyleClass().add("btn-fill");
            play.setOnAction(e -> {
                app.selectProfile(p);
                app.show("home");
                app.play(null);
            });
            HBox row = new HBox(12, app.iconView(app.profileIcon(p), 42), text, gap, play);
            if (custom) {
                Button edit = new Button("Editar mods");
                edit.setOnAction(e -> app.editPack(p));
                row.getChildren().add(edit);
            }
            Button folder = new Button("Pasta");
            folder.setOnAction(e -> app.openPath(p.gameDir(app.dirs())));
            Button del = new Button("Remover");
            del.getStyleClass().add("red");
            del.setOnAction(e -> app.removeProfile(p));
            row.getChildren().addAll(folder, del);
            row.setAlignment(Pos.CENTER_LEFT);
            setText(null);
            setGraphic(row);
        }
    }
}
