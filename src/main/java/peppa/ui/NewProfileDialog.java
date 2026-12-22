package peppa.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;
import peppa.core.GameInstaller;
import peppa.core.LoaderVersions;

import java.util.List;

import static peppa.core.I18n.t;

/** Pergunta nome, versão do Minecraft, loader e versão do loader. Usado em "Criar modpack" e "Novo perfil". */
final class NewProfileDialog extends Dialog<NewProfileDialog.Result> {

    record Result(String name, String mc, String loader, String loaderVersion) {}

    private static final List<String> LOADERS = List.of("Forge", "NeoForge", "Fabric", "Quilt", "Vanilla");

    private final TextField name = new TextField();
    private final ComboBox<String> mc = new ComboBox<>();
    private final ComboBox<String> loader = new ComboBox<>();
    private final TextField loaderVersion = new TextField();
    private final Label hint = new Label();
    private final GameInstaller installer;
    private int lookup;

    NewProfileDialog(Window owner, GameInstaller installer, String title, String defaultName, String defaultLoader) {
        this.installer = installer;
        initOwner(owner);
        setTitle(title);
        setHeaderText(title);

        name.setText(defaultName);
        mc.setEditable(true);
        mc.getItems().add("1.20.1");
        mc.setValue("1.20.1");
        loader.getItems().setAll(LOADERS);
        loader.setValue(defaultLoader);
        loaderVersion.setPromptText(t("common.loading"));
        hint.getStyleClass().add("muted");

        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(10);
        g.setPadding(new Insets(10));
        g.addRow(0, new Label(t("dialog.name")), name);
        g.addRow(1, new Label("Minecraft"), mc);
        g.addRow(2, new Label("Loader"), loader);
        g.addRow(3, new Label(t("dialog.loaderVersion")), loaderVersion);
        g.add(hint, 1, 4);
        getDialogPane().setContent(g);
        if (owner != null && owner.getScene() != null) {
            getDialogPane().getStylesheets().setAll(owner.getScene().getStylesheets());
        }

        ButtonType ok = new ButtonType(t("common.create"), ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);
        setResultConverter(b -> b == ok ? new Result(name.getText().trim(), mc.getValue().trim(),
                loader.getValue().toLowerCase(), loaderVersion.getText().trim()) : null);
        getDialogPane().lookupButton(ok).disableProperty().bind(
                name.textProperty().isEmpty().or(mc.valueProperty().isNull()));

        mc.valueProperty().addListener((o, a, b) -> refreshLoaderVersion());
        loader.valueProperty().addListener((o, a, b) -> refreshLoaderVersion());
        loadReleases();
        refreshLoaderVersion();
    }

    private void loadReleases() {
        Thread t = new Thread(() -> {
            try {
                List<String> rel = installer.resolver().releases();
                Platform.runLater(() -> {
                    String cur = mc.getValue();
                    mc.getItems().setAll(rel);
                    mc.setValue(cur);
                });
            } catch (Exception ignored) {
                // sem internet: fica só com o valor digitado
            }
        }, "peppa-releases");
        t.setDaemon(true);
        t.start();
    }

    private void refreshLoaderVersion() {
        String l = loader.getValue();
        String v = mc.getValue();
        int my = ++lookup;
        if (l == null || v == null || "Vanilla".equals(l)) {
            loaderVersion.setText("");
            loaderVersion.setDisable(true);
            hint.setText("");
            return;
        }
        loaderVersion.setDisable(false);
        loaderVersion.setText("");
        hint.setText(t("dialog.searchingRecommended", l));
        Thread t = new Thread(() -> {
            String found;
            String msg;
            try {
                found = LoaderVersions.recommended(installer.downloader(), l, v.trim());
                msg = t("dialog.recommended", l, v);
            } catch (Exception e) {
                found = "";
                msg = peppa.core.Friendly.text(e);
            }
            String f = found;
            String m = msg;
            Platform.runLater(() -> {
                if (my != lookup) return;
                loaderVersion.setText(f);
                hint.setText(m);
            });
        }, "peppa-loader-version");
        t.setDaemon(true);
        t.start();
    }
}
