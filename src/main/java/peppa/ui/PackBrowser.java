package peppa.ui;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;
import peppa.core.Friendly;
import peppa.core.ModpackImporter;
import peppa.core.ModrinthClient;
import peppa.core.PackSearch;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static peppa.core.I18n.t;

/** Lista de modpacks de um site (populares primeiro), com pesquisa, filtros e botão Importar. */
final class PackBrowser {
    /** O que importar; mc e loader são os do filtro (null = a edição mais nova). */
    record Choice(String link, String mc, String loader) {}

    private static final ModrinthClient.Category ALL = new ModrinthClient.Category("", "");

    private final PackSearch searcher;
    private final ComboBox<String> version = combo("", v -> v.isEmpty() ? t("pack.filter.anyVersion") : v);
    private final ComboBox<String> loader = combo("", v -> v.isEmpty() ? t("pack.filter.anyLoader") : loaderName(v));
    private final ComboBox<ModrinthClient.Category> category = combo(ALL, c -> c == ALL ? t("pack.filter.anyCategory") : c.label());
    private final ComboBox<String> sort = combo("popular", v -> t(switch (v) {
        case "popular" -> "pack.sort.popular";
        case "name" -> "skins.sort.name";
        default -> "editor.sort." + v;
    }));
    private final Button clear = new Button(t("pack.filter.clear"));
    /** true enquanto limpa os filtros: uma busca só no fim, e não uma por filtro. */
    private boolean quiet;
    private int next;
    private boolean more, loading;
    private final PeppaApp app;
    private final ModpackImporter.Source source;
    private final Dialog<Choice> dialog = new Dialog<>();
    private final TextField search = new TextField();
    private final ListView<PackSearch.Found> list = new ListView<>();
    private final Label state = new Label();
    /** Aumenta a cada busca: a resposta de uma busca antiga não aparece por cima da nova. */
    private int turn;

    PackBrowser(PeppaApp app, ModpackImporter.Source source) {
        this.app = app;
        this.source = source;
        this.searcher = new PackSearch(source, app.cfg.curseforgeKey());
        app.style(dialog);
        dialog.setTitle(t("pack.browse.title", source.label));
        dialog.setHeaderText(t("pack.browse.title", source.label));
        dialog.setGraphic(app.iconView(source.id, 36));
        dialog.setResizable(true);

        search.setPromptText(t("pack.browse.prompt", source.label));
        PauseTransition wait = new PauseTransition(Duration.millis(450));
        wait.setOnFinished(e -> load());
        search.textProperty().addListener((o, a, b) -> wait.playFromStart());
        search.setOnAction(e -> {
            wait.stop();
            load();
        });
        state.getStyleClass().add("muted");
        state.setWrapText(true);
        list.setPlaceholder(state);
        list.setCellFactory(v -> new Cell());
        VBox.setVgrow(list, Priority.ALWAYS);
        sort.getItems().addAll(searcher.sorts().stream().filter(v -> !v.equals("popular")).toList()); // setAll apagaria o valor escolhido
        loader.getItems().addAll(PackSearch.LOADERS);
        for (ComboBox<?> c : List.of(version, loader, category, sort)) {
            c.valueProperty().addListener((o, a, b) -> {
                if (!quiet) load();
            });
        }
        clear.setOnAction(e -> {
            quiet = true;
            version.setValue("");
            loader.setValue("");
            category.setValue(ALL);
            sort.setValue("popular");
            search.clear();
            quiet = false;
            wait.stop();
            load();
        });
        FlowPane filters = new FlowPane(8, 8, version);
        if (searcher.hasLoaderAndCategory()) filters.getChildren().addAll(loader, category);
        filters.getChildren().addAll(sort, clear);
        loadFilterOptions();
        VBox box = new VBox(10, search, filters, list);
        box.setPrefSize(860, 560);
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.setResultConverter(b -> null);
        Platform.runLater(search::requestFocus);
    }

    private static <T> ComboBox<T> combo(T first, Function<T, String> label) {
        ComboBox<T> c = new ComboBox<>();
        c.getItems().add(first);
        c.setValue(first);
        c.setVisibleRowCount(14);
        c.setConverter(new StringConverter<>() {
            @Override
            public String toString(T v) {
                return v == null ? "" : label.apply(v);
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        });
        return c;
    }

    private static String loaderName(String id) {
        return id.equals("neoforge") ? "NeoForge" : Character.toUpperCase(id.charAt(0)) + id.substring(1);
    }

    /** Versões do jogo e categorias chegam depois; sem elas a lista e a pesquisa já funcionam. */
    private void loadFilterOptions() {
        app.background("peppa-pack-filters", () -> {
            List<String> v = app.installer.resolver().releases();
            Platform.runLater(() -> version.getItems().addAll(v));
        });
        if (searcher.hasLoaderAndCategory()) app.background("peppa-pack-filters", () -> {
            var c = searcher.categories();
            Platform.runLater(() -> category.getItems().addAll(c));
        });
    }

    /** Abre a lista. @return o modpack escolhido, ou null se a pessoa fechou */
    Choice choose() {
        load();
        return dialog.showAndWait().orElse(null);
    }

    private void load() {
        clear.setDisable(version.getValue().isEmpty() && loader.getValue().isEmpty() && category.getValue() == ALL
                && sort.getValue().equals("popular") && search.getText().isBlank());
        list.getItems().clear();
        state.setText(t("pack.browse.loading"));
        fetch(0);
    }

    /** Chegou perto do fim da lista: busca a página seguinte. */
    private void loadMore() {
        if (more && !loading) fetch(next);
    }

    private void fetch(int offset) {
        int my = ++turn;
        loading = true;
        var q = new PackSearch.Query(search.getText(), version.getValue(), loader.getValue(), category.getValue().name(),
                sort.getValue(), offset);
        app.background("peppa-pack-search", () -> {
            PackSearch.Page page = null;
            String msg = t("pack.browse.none");
            try {
                page = searcher.search(q);
            } catch (Exception e) {
                app.log("Busca no " + source.label + ": " + e);
                msg = Friendly.text(e);
            }
            var got = page;
            String text = msg;
            Platform.runLater(() -> {
                if (my != turn) return;
                loading = false;
                state.setText(text);
                more = got != null && got.more();
                if (got == null) return;
                next = got.nextOffset();
                // a ordem do site pode andar entre uma página e outra: não repete
                var have = new java.util.HashSet<String>();
                for (var f : list.getItems()) have.add(f.link());
                list.getItems().addAll(got.items().stream().filter(f -> have.add(f.link())).toList());
            });
        });
    }

    private final class Cell extends ListCell<PackSearch.Found> {
        private final ImageView icon = new ImageView();
        private final Label name = new Label();
        private final Label info = new Label();
        private final Label meta = new Label();
        private final Button page = new Button(t("pack.browse.page"));
        private final Button go = new Button(t("pack.importGo"));
        private final HBox row;

        Cell() {
            icon.setFitWidth(48);
            icon.setFitHeight(48);
            icon.setPreserveRatio(true);
            name.getStyleClass().add("pack-name");
            info.getStyleClass().addAll("muted", "small");
            meta.getStyleClass().add("small");
            meta.setStyle("-fx-text-fill: -purple-hi;");
            page.setMinWidth(Region.USE_PREF_SIZE);
            page.setOnAction(e -> app.browse(getItem().link()));
            VBox text = new VBox(2, name, info, meta);
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            go.getStyleClass().add("btn-fill");
            go.setMinWidth(Region.USE_PREF_SIZE);
            go.setOnAction(e -> {
                dialog.setResult(new Choice(getItem().link(), version.getValue(), loader.getValue()));
                dialog.close();
            });
            row = new HBox(12, icon, text, page, go);
            row.setAlignment(Pos.CENTER_LEFT);
            setPrefWidth(0); // o texto longo encurta com "…" em vez de criar barra de rolagem de lado
        }

        @Override
        protected void updateItem(PackSearch.Found f, boolean empty) {
            super.updateItem(f, empty);
            setText(null);
            setGraphic(empty || f == null ? null : row);
            if (empty || f == null) return;
            name.setText(f.name());
            info.setText(f.description());
            List<String> bits = new ArrayList<>();
            if (f.mc() != null) bits.add("Minecraft " + f.mc());
            if (!f.loaders().isEmpty()) bits.add(String.join(" / ", f.loaders().stream().map(PackBrowser::loaderName).toList()));
            if (f.downloads() >= 0) bits.add(t("pack.browse.downloads", PackEditor.compact(f.downloads())));
            if (f.author() != null) bits.add(t("pack.browse.by", f.author()));
            meta.setText(String.join("  ·  ", bits));
            if (getIndex() >= getListView().getItems().size() - 5) Platform.runLater(PackBrowser.this::loadMore);
            info.setVisible(!f.description().isBlank());
            info.setManaged(info.isVisible());
            icon.setUserData(null); // célula reaproveitada: um ícone atrasado do pack anterior não entra aqui
            IconLoader.load(f.iconUrl(), icon, app.iconView(source.id, 40).getImage());
        }
    }
}
