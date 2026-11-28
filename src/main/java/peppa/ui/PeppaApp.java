package peppa.ui;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import peppa.core.Account;
import peppa.core.Config;
import peppa.core.Dirs;
import peppa.core.GameInstaller;
import peppa.core.GameLauncher;
import peppa.core.JavaFinder;
import peppa.core.MicrosoftAuth;
import peppa.core.ModpackCreator;
import peppa.core.ModpackImporter;
import peppa.core.ModrinthClient;
import peppa.core.Profile;
import peppa.core.Progress;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Interface do Peppa Client. Peppa Mode (rosa/vermelho, PvP) e George Mode (azul, mods e modpacks). */
public final class PeppaApp extends Application {
    private static Dirs dirs;

    private Config cfg;
    private GameInstaller installer;
    private GameLauncher launcher;
    private ModpackImporter importer;
    private ModpackCreator creator;
    private List<JavaFinder.JavaInstall> javas;
    private boolean loading;
    private boolean busy;
    private Scene scene;
    private Stage stage;

    private final Map<String, Image> icons = new HashMap<>();

    private final TabPane tabs = new TabPane();
    private final Tab playTab = new Tab("Jogar");
    private final Tab packsTab = new Tab("Modpacks");
    private final Tab settingsTab = new Tab("Ajustes");

    private final ComboBox<Account> accountBox = new ComboBox<>();
    private final TextField newAccount = new TextField();
    private final ComboBox<Profile> profileBox = new ComboBox<>();
    private final ComboBox<JavaChoice> javaBox = new ComboBox<>();
    private final Spinner<Integer> memory = new Spinner<>(512, 32768, 2048, 512);
    private final Label versionLabel = new Label();
    private final Label gameDirLabel = new Label();
    private final Label subtitle = new Label();
    private final Label status = new Label("Pronto");
    private final ProgressBar progress = new ProgressBar(0);
    private final TextArea logArea = new TextArea();
    private final Button play = new Button("JOGAR");
    private final ToggleButton peppaBtn = new ToggleButton("Peppa Mode");
    private final ToggleButton georgeBtn = new ToggleButton("George Mode");
    private final ImageView modeIcon = new ImageView();
    private final ObservableList<Profile> packs = FXCollections.observableArrayList();
    private final Button importBtn = new Button("Importar modpack (.zip / .mrpack)");

    /** Item do seletor de Java. path nulo = automático. */
    private record JavaChoice(String label, String path) {
        @Override
        public String toString() {
            return label;
        }
    }

    private static final JavaChoice BROWSE = new JavaChoice("Procurar java.exe…", "<browse>");

    public static void start(Dirs d) {
        dirs = d;
        Application.launch(PeppaApp.class);
    }

    @Override
    public void start(Stage stage) throws IOException {
        this.stage = stage;
        cfg = Config.load(dirs);
        installer = new GameInstaller(dirs);
        launcher = new GameLauncher(dirs, installer);
        importer = new ModpackImporter(dirs, installer.downloader());
        creator = new ModpackCreator(dirs, installer.downloader(), new ModrinthClient());
        javas = JavaFinder.discover(dirs);

        playTab.setContent(playPane());
        packsTab.setContent(packsPane());
        settingsTab.setContent(settingsPane());
        for (Tab t : new Tab[]{playTab, packsTab, settingsTab}) t.setClosable(false);
        tabs.getTabs().addAll(playTab, settingsTab);

        BorderPane root = new BorderPane();
        root.getStyleClass().add("root-pane");
        root.setTop(header());
        root.setCenter(tabs);
        root.setBottom(footer());

        scene = new Scene(root, 900, 700);
        stage.setTitle("Peppa Client");
        stage.setScene(scene);
        stage.setMinWidth(760);
        stage.setMinHeight(580);

        loading = true;
        accountBox.getItems().setAll(cfg.accounts);
        accountBox.getSelectionModel().select(cfg.selectedAccountOrFirst());
        refreshProfiles();
        loading = false;
        applyMode(cfg.mode, false);
        log("Pasta de dados: " + dirs.root);
        javas.forEach(j -> log("Java encontrado: " + j));
        stage.show();
    }

    // ================================================================= layout

    private HBox header() {
        modeIcon.setFitWidth(44);
        modeIcon.setFitHeight(44);
        Label title = new Label("Peppa Client");
        title.getStyleClass().add("title");
        subtitle.getStyleClass().add("subtitle");
        VBox titles = new VBox(2, title, subtitle);

        ToggleGroup g = new ToggleGroup();
        peppaBtn.setToggleGroup(g);
        georgeBtn.setToggleGroup(g);
        peppaBtn.setGraphic(iconView("peppa", 18));
        georgeBtn.setGraphic(iconView("george", 18));
        peppaBtn.setOnAction(e -> applyMode("peppa", true));
        georgeBtn.setOnAction(e -> applyMode("george", true));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox h = new HBox(12, modeIcon, titles, spacer, peppaBtn, georgeBtn);
        h.setAlignment(Pos.CENTER_LEFT);
        h.setPadding(new Insets(16, 22, 14, 22));
        h.getStyleClass().add("header");
        return h;
    }

    private GridPane playPane() {
        GridPane g = new GridPane();
        g.setHgap(12);
        g.setVgap(12);
        g.setPadding(new Insets(18, 22, 8, 22));
        ColumnConstraints c0 = new ColumnConstraints(110);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(c0, c1);

        // Conta
        accountBox.setMaxWidth(Double.MAX_VALUE);
        accountBox.setPromptText("Nenhuma conta — entre com Microsoft ou crie uma offline");
        accountBox.valueProperty().addListener((o, a, b) -> {
            if (!loading && b != null) {
                cfg.selectedAccount = b.uuid;
                save();
            }
        });
        newAccount.setPromptText("Nome offline");
        newAccount.setPrefColumnCount(10);
        Button add = new Button("Adicionar offline");
        add.setOnAction(e -> addAccount());
        newAccount.setOnAction(e -> addAccount());
        Button remove = new Button("Remover");
        remove.setOnAction(e -> removeAccount());
        HBox.setHgrow(accountBox, Priority.ALWAYS);
        HBox accountRow = new HBox(8, accountBox, remove);
        Button msa = new Button("Entrar com Microsoft");
        msa.getStyleClass().add("msa");
        msa.setOnAction(e -> microsoftLogin());
        HBox addRow = new HBox(8, msa, new Label("ou"), newAccount, add);
        addRow.setAlignment(Pos.CENTER_LEFT);
        g.addRow(0, label("Conta"), accountRow);
        g.add(addRow, 1, 1);

        // Perfil
        profileBox.setMaxWidth(Double.MAX_VALUE);
        profileBox.setCellFactory(lv -> new ProfileCell(false));
        profileBox.setButtonCell(new ProfileCell(false));
        profileBox.valueProperty().addListener((o, a, b) -> {
            if (b != null) showProfile(b);
            if (!loading && b != null) {
                cfg.lastProfileByMode.put(cfg.mode, b.id);
                save();
            }
        });
        Button newProfile = new Button("Novo perfil");
        newProfile.setMinWidth(Region.USE_PREF_SIZE);
        newProfile.setOnAction(e -> newProfile());
        HBox.setHgrow(profileBox, Priority.ALWAYS);
        g.addRow(2, label("Perfil"), new HBox(8, profileBox, newProfile));
        versionLabel.getStyleClass().add("muted");
        g.addRow(3, label("Versão"), versionLabel);

        javaBox.setMaxWidth(Double.MAX_VALUE);
        javaBox.valueProperty().addListener((o, a, b) -> onJavaChosen(a, b));
        g.addRow(4, label("Java"), javaBox);

        memory.setEditable(true);
        memory.valueProperty().addListener((o, a, b) -> {
            Profile p = profileBox.getValue();
            if (!loading && p != null && b != null) {
                p.maxMemoryMb = b;
                save();
            }
        });
        HBox memRow = new HBox(8, memory, new Label("MB"));
        memRow.setAlignment(Pos.CENTER_LEFT);
        g.addRow(5, label("Memória"), memRow);

        gameDirLabel.getStyleClass().add("muted");
        Button open = new Button("Abrir pasta");
        open.setMinWidth(Region.USE_PREF_SIZE);
        open.setOnAction(e -> openDir(profileBox.getValue()));
        gameDirLabel.setMinWidth(0);
        HBox.setHgrow(gameDirLabel, Priority.ALWAYS);
        HBox dirRow = new HBox(8, gameDirLabel, open);
        dirRow.setAlignment(Pos.CENTER_LEFT);
        g.addRow(6, label("Pasta do jogo"), dirRow);

        play.getStyleClass().add("play");
        play.setMaxWidth(Double.MAX_VALUE);
        play.setOnAction(e -> play());
        progress.setMaxWidth(Double.MAX_VALUE);
        g.add(new VBox(8, play, progress, status), 1, 7);
        return g;
    }

    private VBox packsPane() {
        Label title = new Label("Modpacks");
        title.getStyleClass().add("section-title");
        Label hint = new Label("Importe um .zip ou .mrpack (ou arraste o arquivo para cá). Cada modpack vira um perfil "
                + "com a própria pasta de mods, compartilhando versões e bibliotecas com os outros perfis.");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        hint.getStyleClass().add("muted");

        HBox formats = new HBox(18);
        for (ModpackImporter.Source s : ModpackImporter.Source.values()) {
            Label l = new Label(s.label, iconView(s.id, 26));
            l.getStyleClass().add("format");
            formats.getChildren().add(l);
        }
        formats.setAlignment(Pos.CENTER_LEFT);

        importBtn.getStyleClass().add("play-small");
        importBtn.setOnAction(e -> chooseModpack());
        Button createBtn = new Button("Criar meu modpack", iconView("custom", 18));
        createBtn.getStyleClass().add("play-small");
        createBtn.setOnAction(e -> createPack());
        HBox actions = new HBox(10, importBtn, createBtn);

        ListView<Profile> list = new ListView<>(packs);
        list.setCellFactory(lv -> new PackCell());
        list.setPlaceholder(new Label("Nenhum modpack importado ainda."));
        VBox.setVgrow(list, Priority.ALWAYS);

        VBox v = new VBox(12, title, hint, formats, actions, list);
        v.setPadding(new Insets(18, 22, 8, 22));
        v.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        v.setOnDragDropped(e -> {
            List<File> files = e.getDragboard().getFiles();
            if (files != null && !files.isEmpty()) importModpack(files.get(0).toPath());
            e.setDropCompleted(true);
            e.consume();
        });
        return v;
    }

    private GridPane settingsPane() {
        GridPane g = new GridPane();
        g.setHgap(12);
        g.setVgap(10);
        g.setPadding(new Insets(18, 22, 8, 22));
        ColumnConstraints c0 = new ColumnConstraints(190);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(c0, c1);

        TextField clientId = new TextField(cfg.msaClientId == null ? "" : cfg.msaClientId);
        clientId.setPromptText("ex.: 00000000-0000-0000-0000-000000000000");
        Label clientHint = new Label("App registrado no Azure (Entra ID), contas pessoais Microsoft, com "
                + "\"Allow public client flows\" ligado. A Mojang precisa aprovar o app para a API do Minecraft "
                + "(aka.ms/mce-reviewappid).");
        clientHint.setWrapText(true);
        clientHint.getStyleClass().add("muted");

        PasswordField cfKey = new PasswordField();
        cfKey.setText(cfg.curseforgeApiKey == null ? "" : cfg.curseforgeApiKey);
        cfKey.setPromptText("Chave da API do CurseForge (console.curseforge.com)");
        Label cfHint = new Label("Sem a chave, os mods de modpacks do CurseForge viram uma lista para baixar à mão. "
                + "Mods cujo autor bloqueou downloads por outros apps sempre precisam ser baixados à mão.");
        cfHint.setWrapText(true);
        cfHint.getStyleClass().add("muted");

        Button saveBtn = new Button("Salvar ajustes");
        saveBtn.setOnAction(e -> {
            cfg.msaClientId = clientId.getText().isBlank() ? null : clientId.getText().trim();
            cfg.curseforgeApiKey = cfKey.getText().isBlank() ? null : cfKey.getText().trim();
            save();
            status.setText("Ajustes salvos.");
        });
        Label dataDir = new Label(dirs.root.toString());
        dataDir.getStyleClass().add("muted");
        Button openData = new Button("Abrir");
        openData.setOnAction(e -> openPath(dirs.root));

        g.addRow(0, label("ID do app Microsoft"), clientId);
        g.add(clientHint, 1, 1);
        g.addRow(2, label("Chave CurseForge"), cfKey);
        g.add(cfHint, 1, 3);
        g.add(saveBtn, 1, 4);
        g.addRow(5, label("Pasta de dados"), new HBox(8, dataDir, openData));
        return g;
    }

    private VBox footer() {
        logArea.setEditable(false);
        logArea.setWrapText(false);
        logArea.setPrefRowCount(8);
        logArea.getStyleClass().add("log");
        VBox v = new VBox(logArea);
        v.setPadding(new Insets(4, 22, 18, 22));
        return v;
    }

    private static Label label(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("field-label");
        return l;
    }

    private Image icon(String name) {
        return icons.computeIfAbsent(name, n -> {
            var url = getClass().getResource("/peppa/ui/icons/" + n + ".png");
            return url == null ? null : new Image(url.toExternalForm());
        });
    }

    private ImageView iconView(String name, double size) {
        ImageView v = new ImageView(icon(name));
        v.setFitWidth(size);
        v.setFitHeight(size);
        v.setSmooth(true);
        return v;
    }

    /** Linha de perfil com o ícone da origem (Modrinth, CurseForge...) ou do modo. */
    private final class ProfileCell extends ListCell<Profile> {
        private final boolean big;

        ProfileCell(boolean big) {
            this.big = big;
        }

        @Override
        protected void updateItem(Profile p, boolean empty) {
            super.updateItem(p, empty);
            if (empty || p == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            String ic = p.source != null ? p.source : "george".equals(p.mode) ? "george" : "peppa";
            setGraphic(iconView(ic, big ? 40 : 18));
            setText(p.name + "   ·   " + p.describe());
        }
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
            ModpackImporter.Source s = ModpackImporter.Source.of(p.source);
            boolean custom = ModpackCreator.SOURCE.equals(p.source);
            String origin = custom ? "Meu modpack" : s == null ? "" : s.label;
            Label name = new Label(p.name);
            name.getStyleClass().add("pack-name");
            Label info = new Label((origin.isEmpty() ? "" : origin + " · ") + p.describe()
                    + (p.packVersion == null ? "" : " · versão " + p.packVersion));
            info.getStyleClass().add("muted");
            VBox text = new VBox(2, name, info);
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            Button playIt = new Button("Jogar");
            playIt.getStyleClass().add("play-small");
            playIt.setOnAction(e -> {
                profileBox.getSelectionModel().select(p);
                tabs.getSelectionModel().select(playTab);
                play();
            });
            Button folder = new Button("Pasta");
            folder.setOnAction(e -> openDir(p));
            Button del = new Button("Remover");
            del.setOnAction(e -> removePack(p));
            HBox row = new HBox(12, iconView(p.source, 40), text, spacer, playIt);
            if (custom) {
                Button edit = new Button("Editar mods");
                edit.setOnAction(e -> editPack(p));
                row.getChildren().add(edit);
            }
            row.getChildren().addAll(folder, del);
            row.setAlignment(Pos.CENTER_LEFT);
            setText(null);
            setGraphic(row);
        }
    }

    // ================================================================= modos e perfis

    private void applyMode(String mode, boolean persist) {
        Profile current = profileBox.getValue();
        if (persist && current != null) cfg.lastProfileByMode.put(cfg.mode, current.id);
        cfg.mode = mode;
        boolean peppa = "peppa".equals(mode);
        peppaBtn.setSelected(peppa);
        georgeBtn.setSelected(!peppa);
        subtitle.setText(peppa ? "Peppa Mode · PvP e servidores" : "George Mode · Mods e modpacks");
        modeIcon.setImage(icon(peppa ? "peppa" : "george"));
        stage.getIcons().setAll(icon(peppa ? "peppa" : "george"));
        scene.getStylesheets().setAll(
                getClass().getResource(peppa ? "/peppa/ui/peppa.css" : "/peppa/ui/george.css").toExternalForm(),
                getClass().getResource("/peppa/ui/base.css").toExternalForm());
        // A aba de modpacks só existe no George Mode.
        if (peppa) {
            if (tabs.getSelectionModel().getSelectedItem() == packsTab) tabs.getSelectionModel().select(playTab);
            tabs.getTabs().remove(packsTab);
        } else if (!tabs.getTabs().contains(packsTab)) {
            tabs.getTabs().add(1, packsTab);
        }
        loading = true;
        profileBox.getSelectionModel().select(cfg.profileForMode(mode));
        loading = false;
        if (profileBox.getValue() != null) showProfile(profileBox.getValue());
        if (persist) save();
    }

    private void refreshProfiles() {
        Profile sel = profileBox.getValue();
        boolean was = loading;
        loading = true;
        profileBox.getItems().setAll(cfg.profiles);
        if (sel != null && cfg.profiles.contains(sel)) profileBox.getSelectionModel().select(sel);
        loading = was;
        packs.setAll(cfg.profiles.stream().filter(p -> p.source != null).toList());
    }

    private void showProfile(Profile p) {
        boolean was = loading;
        loading = true;
        versionLabel.setText(p.describe());
        gameDirLabel.setText(p.gameDir(dirs).toString());
        memory.getValueFactory().setValue(p.maxMemoryMb);
        int req = JavaFinder.guessRequired(p.mcVersion);
        String auto = JavaFinder.pick(javas, req).map(j -> "Automático — Java " + j.major() + " (" + j.executable() + ")")
                .orElse("Automático — Java " + req + " NÃO encontrado");
        javaBox.getItems().clear();
        javaBox.getItems().add(new JavaChoice(auto, null));
        for (JavaFinder.JavaInstall j : javas) javaBox.getItems().add(new JavaChoice(j.toString(), j.executable().toString()));
        JavaChoice selected = javaBox.getItems().get(0);
        if (p.javaPath != null && !p.javaPath.isBlank()) {
            selected = javaBox.getItems().stream().filter(c -> p.javaPath.equals(c.path())).findFirst().orElse(null);
            if (selected == null) {
                selected = new JavaChoice("Personalizado — " + p.javaPath, p.javaPath);
                javaBox.getItems().add(selected);
            }
        }
        javaBox.getItems().add(BROWSE);
        javaBox.getSelectionModel().select(selected);
        loading = was;
    }

    private void onJavaChosen(JavaChoice old, JavaChoice now) {
        Profile p = profileBox.getValue();
        if (loading || p == null || now == null) return;
        if (now == BROWSE) {
            FileChooser fc = new FileChooser();
            fc.setTitle("Escolha o java.exe para " + p.name);
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Java", "java.exe", "javaw.exe", "java"));
            File f = fc.showOpenDialog(stage);
            if (f == null) {
                Platform.runLater(() -> javaBox.getSelectionModel().select(old));
                return;
            }
            p.javaPath = f.getAbsolutePath();
        } else {
            p.javaPath = now.path();
        }
        save();
        Platform.runLater(() -> showProfile(p));
    }

    // ================================================================= contas

    private void addAccount() {
        String name = newAccount.getText().trim();
        if (!Account.validName(name)) {
            alert("Nome inválido", "Use de 3 a 16 caracteres: letras, números ou _.");
            return;
        }
        Account a = cfg.addOffline(name);
        cfg.selectedAccount = a.uuid;
        save();
        reloadAccounts(a);
        newAccount.clear();
    }

    private void reloadAccounts(Account select) {
        loading = true;
        accountBox.getItems().setAll(cfg.accounts);
        accountBox.getSelectionModel().select(select);
        loading = false;
    }

    private void removeAccount() {
        Account a = accountBox.getValue();
        if (a == null) return;
        cfg.accounts.remove(a);
        if (a.uuid.equals(cfg.selectedAccount)) cfg.selectedAccount = null;
        save();
        reloadAccounts(cfg.selectedAccountOrFirst());
    }

    private void microsoftLogin() {
        if (cfg.msaClientId() == null || cfg.msaClientId().isBlank()) {
            TextInputDialog d = new TextInputDialog();
            d.initOwner(stage);
            d.setTitle("Login Microsoft");
            d.setHeaderText("Informe o ID do app (client ID) registrado no Azure");
            d.setContentText("Client ID:");
            var r = d.showAndWait();
            if (r.isEmpty() || r.get().isBlank()) return;
            cfg.msaClientId = r.get().trim();
            save();
        }
        MicrosoftAuth auth = new MicrosoftAuth(cfg.msaClientId());
        AtomicBoolean cancelled = new AtomicBoolean();

        Stage dlg = new Stage();
        dlg.initOwner(stage);
        dlg.initModality(Modality.WINDOW_MODAL);
        dlg.setTitle("Entrar com Microsoft");
        Label msg = new Label("Pedindo um código à Microsoft…");
        msg.setWrapText(true);
        Label code = new Label("");
        code.getStyleClass().add("device-code");
        Button openBrowser = new Button("Abrir navegador");
        Button copy = new Button("Copiar código");
        Button cancel = new Button("Cancelar");
        openBrowser.setDisable(true);
        copy.setDisable(true);
        cancel.setOnAction(e -> {
            cancelled.set(true);
            dlg.close();
        });
        dlg.setOnHidden(e -> cancelled.set(true));
        HBox buttons = new HBox(8, openBrowser, copy, cancel);
        VBox box = new VBox(14, msg, code, buttons);
        box.setPadding(new Insets(20));
        box.setPrefWidth(440);
        Scene s = new Scene(box);
        s.getStylesheets().setAll(scene.getStylesheets());
        dlg.setScene(s);
        dlg.show();

        Progress pr = new UiProgress();
        Thread t = new Thread(() -> {
            try {
                MicrosoftAuth.DeviceCode dc = auth.start();
                ui(() -> {
                    msg.setText("1. Abra " + dc.verificationUri() + "\n2. Digite o código abaixo e entre com a conta que tem o Minecraft.\n"
                            + "Esta janela fecha sozinha quando terminar.");
                    code.setText(dc.userCode());
                    openBrowser.setDisable(false);
                    copy.setDisable(false);
                    openBrowser.setOnAction(e -> browse(dc.verificationUri()));
                    copy.setOnAction(e -> {
                        ClipboardContent c = new ClipboardContent();
                        c.putString(dc.userCode());
                        Clipboard.getSystemClipboard().setContent(c);
                    });
                });
                Account a = auth.waitForLogin(dc, cancelled::get, pr);
                cfg.putMicrosoft(a);
                cfg.save(dirs);
                ui(() -> {
                    reloadAccounts(a);
                    status.setText("Conta Microsoft adicionada: " + a.username);
                    progress.setProgress(0);
                    dlg.close();
                });
            } catch (Exception e) {
                if (cancelled.get()) return;
                log("Login Microsoft: " + e.getMessage());
                ui(() -> {
                    msg.setText("Não deu certo: " + e.getMessage());
                    code.setText("");
                    progress.setProgress(0);
                });
            }
        }, "peppa-msa");
        t.setDaemon(true);
        t.start();
    }

    // ================================================================= modpacks

    private void chooseModpack() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Escolha o modpack");
        fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Modpacks (.zip, .mrpack)", "*.zip", "*.mrpack"),
                new FileChooser.ExtensionFilter("Todos os arquivos", "*.*"));
        File f = fc.showOpenDialog(stage);
        if (f != null) importModpack(f.toPath());
    }

    private void importModpack(Path file) {
        if (busy) return;
        Profile base = null;
        try {
            if (ModpackImporter.detect(file) == ModpackImporter.Source.ZIP) {
                List<Profile> bases = cfg.profiles.stream().filter(p -> p.source == null).toList();
                ChoiceDialog<Profile> d = new ChoiceDialog<>(bases.isEmpty() ? null : bases.get(bases.size() - 1), bases);
                d.initOwner(stage);
                d.setTitle("Zip sem manifesto");
                d.setHeaderText("Este zip não diz a versão do jogo.\nEscolha o perfil que define versão e loader:");
                var r = d.showAndWait();
                if (r.isEmpty()) return;
                base = r.get();
            }
        } catch (IOException e) {
            alert("Arquivo inválido", "Não consegui ler o zip: " + e.getMessage());
            return;
        }
        setBusy(true);
        Profile finalBase = base;
        Progress pr = new UiProgress();
        Thread t = new Thread(() -> {
            try {
                ModpackImporter.Result r = importer.importPack(file, cfg, finalBase, pr);
                ui(() -> {
                    refreshProfiles();
                    progress.setProgress(1);
                    status.setText("Modpack importado: " + r.profile().name + " (" + r.source().label + ")");
                    loading = true;
                    profileBox.getSelectionModel().select(r.profile());
                    loading = false;
                    showProfile(r.profile());
                    setBusy(false);
                    if (!r.manual().isEmpty()) showManual(r);
                });
            } catch (Exception e) {
                log("ERRO ao importar: " + e.getMessage());
                ui(() -> {
                    status.setText("Erro ao importar: " + e.getMessage());
                    progress.setProgress(0);
                    setBusy(false);
                });
            }
        }, "peppa-import");
        t.setDaemon(true);
        t.start();
    }

    private void showManual(ModpackImporter.Result r) {
        StringBuilder sb = new StringBuilder();
        for (ModpackImporter.ManualFile m : r.manual()) {
            sb.append(m.folder()).append("/  ").append(m.name()).append("\n    ").append(m.link()).append("\n");
        }
        TextArea ta = new TextArea(sb.toString());
        ta.setEditable(false);
        ta.setPrefSize(620, 260);
        Alert a = new Alert(Alert.AlertType.INFORMATION, "", ButtonType.OK);
        a.initOwner(stage);
        a.setTitle("Downloads manuais");
        a.setHeaderText(r.manual().size() + " arquivo(s) precisam ser baixados por você.\n"
                + "Baixe cada um e coloque na pasta indicada dentro da pasta do modpack.\n"
                + "A lista também foi salva em DOWNLOADS-MANUAIS.txt.");
        a.getDialogPane().setContent(ta);
        ButtonType openFolder = new ButtonType("Abrir pasta");
        a.getButtonTypes().add(openFolder);
        a.showAndWait().filter(b -> b == openFolder).ifPresent(b -> openDir(r.profile()));
    }

    private void createPack() {
        new NewProfileDialog(stage, installer, "Criar meu modpack", "Meu modpack", "Forge").showAndWait()
                .ifPresent(r -> {
                    try {
                        Profile p = creator.create(cfg, r.name(), r.mc(), r.loader(), r.loaderVersion());
                        refreshProfiles();
                        status.setText("Modpack criado: " + p.name + ". Agora adicione os mods.");
                        editPack(p);
                    } catch (IOException e) {
                        alert("Não deu para criar", e.getMessage());
                    }
                });
    }

    private void editPack(Profile p) {
        new PackEditor(stage, creator, p, icon("custom"), this::log).showAndWait();
        refreshProfiles();
    }

    private void newProfile() {
        String def = "peppa".equals(cfg.mode) ? "Forge" : "Fabric";
        new NewProfileDialog(stage, installer, "Novo perfil", "Meu perfil", def).showAndWait().ifPresent(r -> {
            Profile p = new Profile();
            p.name = r.name();
            p.id = cfg.uniqueProfileId(r.name());
            p.mcVersion = r.mc();
            p.loader = r.loader();
            p.loaderVersion = r.loaderVersion().isBlank() ? null : r.loaderVersion();
            p.mode = cfg.mode;
            p.maxMemoryMb = JavaFinder.guessRequired(r.mc()) >= 17 ? 4096 : 2048;
            cfg.profiles.add(p);
            cfg.lastProfileByMode.put(cfg.mode, p.id);
            save();
            refreshProfiles();
            profileBox.getSelectionModel().select(p);
            status.setText("Perfil criado: " + p.name + " (" + p.describe() + ")");
        });
    }

    private void removePack(Profile p) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION,
                "Remover \"" + p.name + "\" da lista? A pasta do jogo (mundos e mods) continua no disco:\n"
                        + p.gameDir(dirs), ButtonType.OK, ButtonType.CANCEL);
        a.initOwner(stage);
        a.setHeaderText("Remover modpack");
        if (a.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        cfg.profiles.remove(p);
        cfg.lastProfileByMode.values().removeIf(p.id::equals);
        save();
        refreshProfiles();
        applyMode(cfg.mode, false);
    }

    // ================================================================= jogar

    private void play() {
        if (busy) return;
        Profile p = profileBox.getValue();
        Account a = accountBox.getValue();
        if (p == null) {
            alert("Sem perfil", "Escolha um perfil.");
            return;
        }
        if (a == null) {
            alert("Sem conta", "Entre com Microsoft ou crie uma conta offline.");
            return;
        }
        setBusy(true);
        Progress pr = new UiProgress();
        Thread t = new Thread(() -> {
            try {
                cfg.refreshIfMicrosoft(a, dirs, pr);
                String id = installer.ensureInstalled(p, pr);
                AtomicBoolean warned = new AtomicBoolean();
                GameLauncher.Launched l = launcher.launch(p, a, id, pr, line -> {
                    log(line);
                    if (GameLauncher.isModLoadingError(line) && !warned.getAndSet(true)) {
                        ui(() -> status.setText("Atenção: erro ao carregar os mods (dependência faltando?). Veja o log."));
                    }
                });
                ui(() -> {
                    progress.setProgress(1);
                    status.setText("Jogo aberto com Java " + l.java().major() + " — log: " + l.log().getFileName());
                });
                l.process().onExit().thenAccept(proc -> ui(() -> {
                    status.setText("Jogo fechado (código " + proc.exitValue() + "). Log: " + l.log());
                    setBusy(false);
                }));
            } catch (Exception e) {
                log("ERRO: " + e.getMessage());
                ui(() -> {
                    status.setText("Erro: " + e.getMessage());
                    progress.setProgress(0);
                    setBusy(false);
                });
            }
        }, "peppa-play");
        t.setDaemon(true);
        t.start();
    }

    private void setBusy(boolean b) {
        busy = b;
        play.setDisable(b);
        importBtn.setDisable(b);
    }

    private final class UiProgress implements Progress {
        private volatile long last;

        @Override
        public void update(String stage, double fraction) {
            long now = System.currentTimeMillis();
            if (fraction >= 0 && fraction < 1 && now - last < 80) return;
            last = now;
            ui(() -> {
                status.setText(stage);
                progress.setProgress(fraction < 0 ? ProgressBar.INDETERMINATE_PROGRESS : fraction);
            });
        }

        @Override
        public void log(String line) {
            PeppaApp.this.log(line);
        }
    }

    // ================================================================= utilidades

    private void openDir(Profile p) {
        if (p != null) openPath(p.gameDir(dirs));
    }

    private void openPath(Path dir) {
        try {
            Files.createDirectories(dir);
            Desktop.getDesktop().open(dir.toFile());
        } catch (Exception e) {
            log("Não consegui abrir a pasta: " + e.getMessage());
        }
    }

    private void browse(String url) {
        try {
            getHostServices().showDocument(url);
        } catch (Exception e) {
            try {
                Desktop.getDesktop().browse(URI.create(url));
            } catch (Exception ex) {
                log("Abra no navegador: " + url);
            }
        }
    }

    private void log(String line) {
        ui(() -> {
            if (logArea.getLength() > 200_000) logArea.deleteText(0, 100_000);
            logArea.appendText(line + "\n");
        });
    }

    private void save() {
        try {
            cfg.save(dirs);
        } catch (IOException e) {
            log("Não consegui salvar a configuração: " + e.getMessage());
        }
    }

    private void alert(String title, String msg) {
        Alert a = new Alert(Alert.AlertType.WARNING, msg);
        a.setHeaderText(title);
        a.initOwner(stage);
        a.showAndWait();
    }

    private static void ui(Runnable r) {
        if (Platform.isFxApplicationThread()) r.run();
        else Platform.runLater(r);
    }
}
