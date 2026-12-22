package peppa.ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.util.Duration;
import peppa.core.ApsoCloud;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import static peppa.core.I18n.t;

/**
 * Cartão "Conta APSO" da aba Amigos: criar conta / entrar, mandar pedido de amizade pelo apelido,
 * aceitar ou recusar pedidos e ver os amigos online (em qualquer app da APSO).
 */
final class ApsoPanel {
    private final PeppaApp app;
    private final VBox root = new VBox(10);
    private final VBox list = new VBox(6);
    private final Label status = new Label();
    private final TextField friendField = new TextField();
    private final Timeline autoRefresh = new Timeline(new KeyFrame(Duration.seconds(30), e -> load()));
    private boolean loading;
    /** Meu perfil (apelido, nick vinculado ✓). */
    private ApsoCloud.Me me;
    private final Label meLabel = new Label();
    private final VBox linkBox = new VBox(6);

    ApsoPanel(PeppaApp app) {
        this.app = app;
        root.getStyleClass().add("card");
        status.getStyleClass().addAll("muted", "small");
        status.setWrapText(true);
        autoRefresh.setCycleCount(Timeline.INDEFINITE);
        friendField.setPromptText(t("apso.friendPrompt"));
        friendField.setOnAction(e -> addFriend());
    }

    Node node() {
        return root;
    }

    /** Página Amigos apareceu: monta e começa a atualizar sozinho. */
    void shown() {
        render();
        load();
        autoRefresh.play();
    }

    void hidden() {
        autoRefresh.stop();
    }

    private ApsoCloud.Session session() {
        return app.cfg.apso;
    }

    private void render() {
        root.getChildren().clear();
        Label title = new Label(t("apso.title"));
        title.getStyleClass().add("section-title");
        if (session() == null) {
            Label about = new Label(t("apso.about"));
            about.setWrapText(true);
            about.getStyleClass().add("muted");
            Button create = new Button(t("apso.create"));
            create.getStyleClass().addAll("btn-fill", "red");
            create.setOnAction(e -> signUpDialog());
            Button login = new Button(t("apso.login"));
            login.setOnAction(e -> signInDialog());
            root.getChildren().addAll(title, about, new HBox(8, create, login), status);
            return;
        }
        Circle dot = new Circle(5);
        dot.getStyleClass().add("dot-on");
        Label me = meLabel;
        meLabel.setText(displayName());
        me.getStyleClass().add("item-title");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        Button out = new Button(t("apso.logout"));
        out.setOnAction(e -> logout());
        HBox head = new HBox(8, title, gap, dot, me, out);
        head.setAlignment(Pos.CENTER_LEFT);
        Button send = new Button(t("apso.sendRequest"));
        send.getStyleClass().addAll("btn-fill", "red");
        send.setMinWidth(Region.USE_PREF_SIZE);
        send.setOnAction(e -> addFriend());
        HBox.setHgrow(friendField, Priority.ALWAYS);
        updateLink();
        root.getChildren().addAll(head, linkBox, new HBox(8, friendField, send), status, list);
    }

    // ---------------------------------------------------------------- nick do Minecraft (✓)

    private String displayName() {
        ApsoCloud.Session s = session();
        if (s == null) return "";
        String name = s.username == null ? peppa.core.Privacy.maskEmail(s.email) : s.username;
        return name + (me != null && me.mcVerified() ? "  ✓" : "");
    }

    /**
     * Linha embaixo do nome: avisa se perdi o apelido para o dono do nick, e oferece vincular a conta original
     * do Minecraft (aí o apelido vira o nick do jogo, com ✓).
     */
    private void updateLink() {
        linkBox.getChildren().clear();
        if (session() == null || me == null) return;
        if (me.renamedFrom() != null) {
            Label warn = new Label(t("apso.renamed", me.renamedFrom(), me.username()));
            warn.setWrapText(true);
            warn.getStyleClass().add("small");
            warn.setStyle("-fx-text-fill: -warn;");
            linkBox.getChildren().add(warn);
        }
        if (me.mcVerified()) return;
        peppa.core.Account acc = app.currentAccount();
        if (acc != null && acc.isMicrosoft()) {
            Button link = new Button(t("apso.link", acc.username));
            link.getStyleClass().add("msa");
            link.setOnAction(e -> linkMinecraft(acc));
            Label why = new Label(t("apso.link.why", acc.username));
            why.setWrapText(true);
            why.getStyleClass().addAll("muted", "small");
            linkBox.getChildren().addAll(link, why);
        } else {
            Label hint = new Label(t("apso.link.needOriginal"));
            hint.setWrapText(true);
            hint.getStyleClass().addAll("muted", "small");
            linkBox.getChildren().add(hint);
        }
    }

    private void linkMinecraft(peppa.core.Account acc) {
        status.setText(t("apso.linking", acc.username));
        app.background("peppa-apso-link", () -> {
            try {
                app.cfg.refreshIfMicrosoft(acc, app.dirs(), app.progress()); // token do jogo em dia
                String name = app.cloud.linkMinecraft(session(), acc);
                PeppaApp.ui(() -> {
                    app.save();
                    status.setText(t("apso.linked", name));
                    load();
                });
            } catch (Exception e) {
                PeppaApp.ui(() -> {
                    app.progressDone();
                    sessionError(e);
                });
            }
        });
    }

    // ---------------------------------------------------------------- lista

    private void load() {
        if (session() == null || loading) return;
        loading = true;
        app.background("peppa-apso-friends", () -> {
            try {
                ApsoCloud.Me mine = app.cloud.me(session());
                List<ApsoCloud.Friend> friends = app.cloud.friends(session());
                PeppaApp.ui(() -> {
                    loading = false;
                    app.save(); // os tokens podem ter sido renovados
                    me = mine;
                    meLabel.setText(displayName());
                    updateLink();
                    show(friends);
                });
            } catch (Exception e) {
                PeppaApp.ui(() -> {
                    loading = false;
                    sessionError(e);
                });
            }
        });
    }

    /** Sessão vencida (refresh token inválido): volta para "Entrar". */
    private void sessionError(Exception e) {
        if (e instanceof ApsoCloud.CloudException ce && (ce.code == 400 || ce.code == 401)) {
            app.cfg.apso = null;
            app.save();
            render();
            status.setText(t("apso.err.session"));
            return;
        }
        status.setText(peppa.core.Friendly.text(e));
    }

    private void show(List<ApsoCloud.Friend> all) {
        list.getChildren().clear();
        List<ApsoCloud.Friend> incoming = all.stream().filter(f -> !f.accepted() && f.incoming()).toList();
        List<ApsoCloud.Friend> friends = all.stream().filter(ApsoCloud.Friend::accepted)
                .sorted(Comparator.comparing((ApsoCloud.Friend f) -> f.peer().onlineIn() == null)
                        .thenComparing(f -> f.peer().username(), String.CASE_INSENSITIVE_ORDER)).toList();
        List<ApsoCloud.Friend> sent = all.stream().filter(f -> !f.accepted() && !f.incoming()).toList();
        if (!incoming.isEmpty()) {
            list.getChildren().add(section(t("apso.incoming", String.valueOf(incoming.size()))));
            for (ApsoCloud.Friend f : incoming) list.getChildren().add(row(f));
        }
        long online = friends.stream().filter(f -> f.peer().onlineIn() != null).count();
        list.getChildren().add(section(t("apso.friends", String.valueOf(online), String.valueOf(friends.size()))));
        if (friends.isEmpty()) {
            Label l = new Label(t("apso.noFriends"));
            l.getStyleClass().addAll("muted", "small");
            l.setWrapText(true);
            list.getChildren().add(l);
        }
        for (ApsoCloud.Friend f : friends) list.getChildren().add(row(f));
        if (!sent.isEmpty()) {
            list.getChildren().add(section(t("apso.sent")));
            for (ApsoCloud.Friend f : sent) list.getChildren().add(row(f));
        }
    }

    private static Label section(String text) {
        Label l = new Label(text);
        l.getStyleClass().addAll("muted", "small");
        l.setPadding(new Insets(6, 0, 0, 0));
        return l;
    }

    private HBox row(ApsoCloud.Friend f) {
        ApsoCloud.Peer p = f.peer();
        ImageView headView = new ImageView(SkinRenderer.head(SkinRenderer.placeholder(app.george()), 4));
        headView.setFitWidth(28);
        headView.setFitHeight(28);
        if (p.mcName() != null) {
            app.background("peppa-apso-head", () -> {
                Path skin = app.skins.byName(p.mcName());
                if (skin == null) return;
                Image img = new Image(skin.toUri().toString());
                if (!img.isError() && img.getWidth() == 64) PeppaApp.ui(() -> headView.setImage(SkinRenderer.head(img, 4)));
            });
        }
        Label name = new Label(p.username() + (p.mcVerified() ? "  ✓" : ""));
        if (p.mcVerified()) Tooltip.install(name, new Tooltip(t("apso.verified.tip")));
        name.getStyleClass().add("item-title");
        Label sub = new Label(subtitle(f));
        sub.getStyleClass().addAll("muted", "small");
        VBox text = new VBox(1, name, sub);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        Circle dot = new Circle(5);
        dot.getStyleClass().add(f.accepted() ? (p.onlineIn() != null ? "dot-on" : "dot-off") : "dot-wait");
        HBox row = new HBox(10, dot, headView, text);
        row.setAlignment(Pos.CENTER_LEFT);
        if (f.accepted()) {
            Button rm = new Button("✕");
            rm.setOnAction(e -> {
                if (app.confirm(t("apso.removeFriend"), t("apso.removeFriend.text", p.username()))) act(() -> app.cloud.remove(session(), f.requestId()), null);
            });
            row.getChildren().add(rm);
        } else if (f.incoming()) {
            Button ok = new Button(t("apso.accept"));
            ok.getStyleClass().add("btn-fill");
            ok.setOnAction(e -> act(() -> app.cloud.accept(session(), f.requestId()), t("apso.accepted", p.username())));
            Button no = new Button(t("apso.decline"));
            no.setOnAction(e -> act(() -> app.cloud.remove(session(), f.requestId()), null));
            row.getChildren().addAll(ok, no);
        } else {
            Button cancel = new Button(t("common.cancel"));
            cancel.setOnAction(e -> act(() -> app.cloud.remove(session(), f.requestId()), null));
            row.getChildren().add(cancel);
        }
        for (Node n : row.getChildren()) if (n instanceof Button b) b.setMinWidth(Region.USE_PREF_SIZE);
        return row;
    }

    private String subtitle(ApsoCloud.Friend f) {
        ApsoCloud.Peer p = f.peer();
        String mc = p.mcName() == null ? "" : "  ·  " + p.mcName();
        if (!f.accepted()) return (f.incoming() ? t("apso.wantsToBeFriends") : t("apso.waiting")) + mc;
        ApsoCloud.Presence on = p.onlineIn();
        if (on != null) {
            String where = appName(on.app());
            String what = on.status() == null || on.status().isBlank() ? "" : " · " + on.status();
            return t("apso.online", where) + what + mc;
        }
        Instant last = p.lastSeen();
        return (last == null ? t("apso.neverOnline") : t("apso.seen", ago(last))) + mc;
    }

    private static String appName(String app) {
        if (app == null) return "?";
        return switch (app) {
            case "peppa-client" -> "Peppa Client";
            case "apso-connect" -> "APSO Connect";
            case "concord" -> "Concord";
            default -> app;
        };
    }

    private static String ago(Instant when) {
        long s = Math.max(0, (System.currentTimeMillis() - when.toEpochMilli()) / 1000);
        if (s < 3600) return t("apso.ago.min", String.valueOf(Math.max(1, s / 60)));
        if (s < 86400) return t("apso.ago.hour", String.valueOf(s / 3600));
        return t("apso.ago.day", String.valueOf(s / 86400));
    }

    // ---------------------------------------------------------------- ações

    private interface Job {
        void run() throws Exception;
    }

    private void act(Job job, String done) {
        app.background("peppa-apso-action", () -> {
            try {
                job.run();
                PeppaApp.ui(() -> {
                    if (done != null) status.setText(done);
                    load();
                });
            } catch (Exception e) {
                PeppaApp.ui(() -> sessionError(e));
            }
        });
    }

    private void addFriend() {
        String name = friendField.getText().trim();
        if (name.isEmpty()) return;
        status.setText(t("apso.sending", name));
        app.background("peppa-apso-add", () -> {
            try {
                boolean nowFriends = app.cloud.addFriend(session(), name);
                PeppaApp.ui(() -> {
                    friendField.clear();
                    status.setText(nowFriends ? t("apso.accepted", name) : t("apso.sent.done", name));
                    load();
                });
            } catch (Exception e) {
                PeppaApp.ui(() -> sessionError(e));
            }
        });
    }

    private void logout() {
        if (!app.confirm(t("apso.logout"), t("apso.logout.confirm"))) return;
        ApsoCloud.Session s = session();
        app.cfg.apso = null;
        app.save();
        list.getChildren().clear();
        render();
        status.setText(t("apso.loggedOut"));
        if (s != null) app.background("peppa-apso-logout", () -> app.cloud.signOut(s));
    }

    // ---------------------------------------------------------------- janelas

    void signUpDialog() {
        TextField user = new TextField();
        // conta original no launcher: já sugere o nick do Minecraft (dá para vincular e ganhar o ✓ depois)
        peppa.core.Account cur = app.currentAccount();
        if (cur != null && cur.isMicrosoft()) user.setText(cur.username);
        user.setPromptText(t("apso.usernamePrompt"));
        TextField email = new TextField();
        email.setPromptText("email@exemplo.com");
        PasswordField pass = new PasswordField();
        PasswordField pass2 = new PasswordField();
        Label hint = new Label(t("apso.signupHint"));
        hint.setWrapText(true);
        hint.getStyleClass().addAll("muted", "small");
        hint.setMaxWidth(380);
        GridPane g = form(new String[]{t("apso.username"), "E-mail", t("apso.password"), t("apso.password2")},
                user, email, pass, pass2);
        g.add(hint, 0, 4, 2, 1);
        Dialog<ButtonType> d = dialog(t("apso.create"), g);
        Button ok = (Button) d.getDialogPane().lookupButton(ButtonType.OK);
        ok.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            String err = null;
            if (!user.getText().trim().matches("[A-Za-z0-9_]{3,16}")) err = t("apso.err.badUsername");
            else if (!email.getText().trim().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) err = t("apso.err.badEmail");
            else if (pass.getText().length() < 8) err = t("apso.err.weakPassword");
            else if (!pass.getText().equals(pass2.getText())) err = t("apso.err.mismatch");
            if (err != null) {
                hint.setText(err);
                hint.setStyle("-fx-text-fill: -error;");
                ev.consume();
            }
        });
        if (d.showAndWait().filter(b -> b == ButtonType.OK).isEmpty()) return;
        String u = user.getText().trim();
        String em = email.getText().trim();
        String pw = pass.getText();
        listenForLink(); // quando clicar no link de confirmação, entra sozinho
        status.setText(t("apso.creating"));
        app.background("peppa-apso-signup", () -> {
            try {
                ApsoCloud.Session s = app.cloud.signUp(em, pw, u);
                PeppaApp.ui(() -> {
                    if (s == null) {
                        app.alert(t("apso.create"), t("apso.confirmEmail", em));
                        status.setText(t("apso.confirmEmail.short"));
                    } else {
                        loggedIn(s);
                    }
                });
            } catch (Exception e) {
                PeppaApp.ui(() -> status.setText(peppa.core.Friendly.text(e)));
            }
        });
    }

    void signInDialog() {
        TextField email = new TextField();
        email.setPromptText("email@exemplo.com");
        PasswordField pass = new PasswordField();
        GridPane g = form(new String[]{"E-mail", t("apso.password")}, email, pass);
        javafx.scene.control.Hyperlink forgot = new javafx.scene.control.Hyperlink(t("apso.forgot"));
        g.add(forgot, 1, 2);
        Dialog<ButtonType> d = dialog(t("apso.login"), g);
        // Só fecha o "Entrar" aqui; o "Esqueci minha senha" abre depois que ele sumiu de vez
        // (abrir uma janela de dentro da outra, enquanto ela fecha, travava a tela).
        boolean[] wantsForgot = {false};
        forgot.setOnAction(e -> {
            wantsForgot[0] = true;
            d.setResult(ButtonType.CANCEL);
            d.close();
        });
        var result = d.showAndWait();
        if (wantsForgot[0]) {
            String typed = email.getText().trim();
            javafx.application.Platform.runLater(() -> forgotDialog(typed));
            return;
        }
        if (result.filter(b -> b == ButtonType.OK).isEmpty()) return;
        String em = email.getText().trim();
        String pw = pass.getText();
        status.setText(t("apso.loggingIn"));
        app.background("peppa-apso-login", () -> {
            try {
                ApsoCloud.Session s = app.cloud.signIn(em, pw);
                PeppaApp.ui(() -> loggedIn(s));
            } catch (Exception e) {
                PeppaApp.ui(() -> status.setText(peppa.core.Friendly.text(e)));
            }
        });
    }

    /** "Esqueci minha senha": manda o link; quando a pessoa clica nele, o launcher pede a senha nova e entra. */
    void forgotDialog(String typed) {
        TextField email = new TextField(typed);
        email.setPromptText("email@exemplo.com");
        Label hint = new Label(t("apso.forgot.hint"));
        hint.setWrapText(true);
        hint.setMaxWidth(380);
        hint.getStyleClass().addAll("muted", "small");
        GridPane g = form(new String[]{"E-mail"}, email);
        g.add(hint, 0, 1, 2, 1);
        Dialog<ButtonType> d = dialog(t("apso.forgot"), g);
        if (d.showAndWait().filter(b -> b == ButtonType.OK).isEmpty()) return;
        String em = email.getText().trim();
        if (em.isEmpty()) return;
        listenForLink();
        status.setText(t("apso.sending.reset"));
        app.background("peppa-apso-recover", () -> {
            try {
                app.cloud.recover(em);
                PeppaApp.ui(() -> status.setText(t("apso.forgot.sent", em)));
            } catch (Exception e) {
                PeppaApp.ui(() -> status.setText(peppa.core.Friendly.text(e)));
            }
        });
    }

    /**
     * Espera o clique no link do e-mail (confirmar conta ou trocar senha). O link volta para o launcher,
     * que entra sozinho; na troca de senha, pede a senha nova antes.
     */
    private void listenForLink() {
        peppa.core.AuthCallback.listen(link -> {
            try {
                ApsoCloud.Session s = app.cloud.sessionFromLink(link);
                boolean recovery = "recovery".equals(link.get("type"));
                PeppaApp.ui(() -> {
                    if (recovery) newPasswordDialog(s);
                    else loggedIn(s);
                    app.stage.toFront();
                });
            } catch (Exception e) {
                PeppaApp.ui(() -> status.setText(peppa.core.Friendly.text(e)));
            }
        });
    }

    private void newPasswordDialog(ApsoCloud.Session s) {
        PasswordField pass = new PasswordField();
        PasswordField pass2 = new PasswordField();
        Label hint = new Label(t("apso.newPassword.hint"));
        hint.setWrapText(true);
        hint.setMaxWidth(380);
        hint.getStyleClass().addAll("muted", "small");
        GridPane g = form(new String[]{t("apso.newPassword"), t("apso.password2")}, pass, pass2);
        g.add(hint, 0, 2, 2, 1);
        Dialog<ButtonType> d = dialog(t("apso.newPassword"), g);
        Button ok = (Button) d.getDialogPane().lookupButton(ButtonType.OK);
        ok.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            String err = pass.getText().length() < 8 ? t("apso.err.weakPassword")
                    : !pass.getText().equals(pass2.getText()) ? t("apso.err.mismatch") : null;
            if (err != null) {
                hint.setText(err);
                hint.setStyle("-fx-text-fill: -error;");
                ev.consume();
            }
        });
        if (d.showAndWait().filter(b -> b == ButtonType.OK).isEmpty()) {
            loggedIn(s); // não trocou agora, mas o link já deu acesso: entra assim mesmo
            return;
        }
        String pw = pass.getText();
        app.background("peppa-apso-newpass", () -> {
            try {
                app.cloud.updatePassword(s, pw);
                PeppaApp.ui(() -> {
                    loggedIn(s);
                    status.setText(t("apso.newPassword.done"));
                });
            } catch (Exception e) {
                PeppaApp.ui(() -> status.setText(peppa.core.Friendly.text(e)));
            }
        });
    }

    void loggedIn(ApsoCloud.Session s) {
        app.cfg.apso = s;
        app.save();
        render();
        status.setText(t("apso.welcome", s.username == null ? peppa.core.Privacy.maskEmail(s.email) : s.username));
        app.apsoHeartbeatNow();
        load();
    }

    private Dialog<ButtonType> dialog(String title, Node content) {
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(title);
        d.setHeaderText(title);
        d.getDialogPane().setContent(content);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        app.style(d);
        return d;
    }

    private static GridPane form(String[] labels, Node... fields) {
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(10);
        for (int i = 0; i < labels.length; i++) {
            Label l = new Label(labels[i]);
            l.setMinWidth(Region.USE_PREF_SIZE);
            g.addRow(i, l, fields[i]);
            ((Region) fields[i]).setPrefWidth(280);
        }
        return g;
    }
}
