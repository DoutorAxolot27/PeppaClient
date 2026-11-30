package peppa.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import peppa.core.Account;

import java.io.File;
import java.nio.file.Path;

/** Skins: frente e costas da skin da conta, trocar por um .png, ou pegar a skin de outro jogador. */
final class SkinsPage implements Page {
    private static final int SCALE = 9;

    private final PeppaApp app;
    private final VBox root = new VBox(14);
    private final ImageView front = new ImageView();
    private final ImageView back = new ImageView();
    private final Label who = new Label();
    private final Label source = new Label();
    private final TextField search = new TextField();
    private final ImageView previewFront = new ImageView();
    private final ImageView previewBack = new ImageView();
    private final Button useFound = new Button("Usar esta skin");
    private final Label foundLabel = new Label();
    private Path found;

    SkinsPage(PeppaApp app) {
        this.app = app;
        Label title = new Label("skins");
        title.getStyleClass().addAll("page-title", "red");

        for (ImageView v : new ImageView[]{front, back, previewFront, previewBack}) v.setSmooth(false);
        Label fl = new Label("frente");
        Label bl = new Label("costas");
        fl.getStyleClass().add("muted");
        bl.getStyleClass().add("muted");
        VBox f = new VBox(6, front, fl);
        VBox b = new VBox(6, back, bl);
        f.setAlignment(Pos.BOTTOM_CENTER);
        b.setAlignment(Pos.BOTTOM_CENTER);
        HBox views = new HBox(40, f, b);
        views.setAlignment(Pos.CENTER);
        who.getStyleClass().add("section-title");
        source.getStyleClass().add("muted");
        VBox current = new VBox(12, who, source, views);
        current.setAlignment(Pos.TOP_CENTER);
        current.getStyleClass().add("card");
        HBox.setHgrow(current, Priority.ALWAYS);

        // --- ações
        Button choose = new Button("Escolher skin (.png)…");
        choose.getStyleClass().addAll("btn-fill", "red");
        choose.setOnAction(e -> choosePng());
        Button reset = new Button("Voltar para a skin do nome");
        reset.setOnAction(e -> resetSkin());
        Label t1 = new Label("Sua skin");
        t1.getStyleClass().add("section-title");

        Label t2 = new Label("Skin de outro jogador");
        t2.getStyleClass().add("section-title");
        search.setPromptText("Nome do jogador");
        search.setOnAction(e -> lookup());
        Button go = new Button("Ver");
        go.setOnAction(e -> lookup());
        HBox.setHgrow(search, Priority.ALWAYS);
        useFound.getStyleClass().add("btn-fill");
        useFound.setDisable(true);
        useFound.setOnAction(e -> useFound());
        foundLabel.getStyleClass().add("muted");
        HBox preview = new HBox(16, previewFront, previewBack);
        preview.setAlignment(Pos.CENTER);
        preview.setMinHeight(32 * 5);

        Label hint = new Label("Contas originais usam no jogo a skin da conta Minecraft. Em contas offline, a skin "
                + "escolhida aparece no launcher; dentro do jogo ela só aparece com um mod de skins (ex.: CustomSkinLoader).");
        hint.setWrapText(true);
        hint.getStyleClass().addAll("muted", "small");

        VBox actions = new VBox(12, t1, choose, reset, new Label(" "), t2, new HBox(8, search, go), foundLabel,
                preview, useFound, hint);
        actions.getStyleClass().add("card");
        actions.setPrefWidth(400);
        actions.setMinWidth(380);

        HBox body = new HBox(18, current, actions);
        VBox.setVgrow(body, Priority.ALWAYS);
        root.getChildren().addAll(app.pageHeader("skins", "red"), body);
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
        who.setText(a == null ? "Sem conta" : a.username);
        Image ph = SkinRenderer.placeholder(app.george());
        show(ph, front, back, SCALE);
        if (a == null) {
            source.setText("Crie uma conta para escolher a skin.");
            return;
        }
        boolean custom = a.skinPath != null && !a.skinPath.isBlank();
        source.setText(custom ? "Skin escolhida no launcher" : "Procurando a skin do nome \"" + a.username + "\"…");
        app.background("peppa-skin-page", () -> {
            Path p = app.skins.skinFor(a);
            Image img = p == null ? null : new Image(p.toUri().toString());
            PeppaApp.ui(() -> {
                if (img != null && !img.isError() && img.getWidth() == 64) {
                    show(img, front, back, SCALE);
                    if (!custom) source.setText("Skin do jogador \"" + a.username + "\" (Mojang)");
                } else if (!custom) {
                    source.setText("Nenhum jogador com esse nome: usando a skin do Peppa Client");
                }
            });
        });
    }

    private static void show(Image skin, ImageView f, ImageView b, int scale) {
        f.setImage(SkinRenderer.body(skin, false, scale));
        b.setImage(SkinRenderer.body(skin, true, scale));
    }

    private void choosePng() {
        Account a = app.currentAccount();
        if (a == null) return;
        FileChooser fc = new FileChooser();
        fc.setTitle("Escolha a skin (.png 64x64)");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Skin (.png)", "*.png"));
        File file = fc.showOpenDialog(app.stage);
        if (file == null) return;
        Image img = new Image(file.toURI().toString());
        if (img.isError() || img.getWidth() != 64 || (img.getHeight() != 64 && img.getHeight() != 32)) {
            app.alert("Skin inválida", "A skin precisa ser um .png de 64x64 (ou 64x32, formato antigo).");
            return;
        }
        apply(a, file.toPath());
    }

    private void apply(Account a, Path png) {
        try {
            a.skinPath = app.skins.saveCustom(a, png).toString();
            app.save();
            app.status("Skin de " + a.username + " atualizada.");
            app.refreshAll();
            shown();
        } catch (Exception e) {
            app.alert("Não deu para salvar a skin", e.getMessage());
        }
    }

    private void resetSkin() {
        Account a = app.currentAccount();
        if (a == null) return;
        a.skinPath = null;
        app.save();
        app.refreshAll();
        shown();
    }

    private void lookup() {
        String n = search.getText().trim();
        if (!Account.validName(n)) {
            foundLabel.setText("Nome inválido.");
            return;
        }
        foundLabel.setText("Procurando " + n + "…");
        useFound.setDisable(true);
        app.background("peppa-skin-lookup", () -> {
            Path p = app.skins.byName(n);
            Image img = p == null ? null : new Image(p.toUri().toString());
            PeppaApp.ui(() -> {
                if (img == null || img.isError() || img.getWidth() != 64) {
                    foundLabel.setText("Não achei um jogador original chamado " + n + ".");
                    previewFront.setImage(null);
                    previewBack.setImage(null);
                    return;
                }
                found = p;
                foundLabel.setText("Skin de " + n);
                show(img, previewFront, previewBack, 5);
                useFound.setDisable(app.currentAccount() == null);
            });
        });
    }

    private void useFound() {
        Account a = app.currentAccount();
        if (a != null && found != null) apply(a, found);
    }
}
