package peppa.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import peppa.core.AppInfo;
import peppa.core.NewsClient;

import java.util.List;

/** Newz: novidades do Peppa Client (versões no GitHub) e notícias do Minecraft: Java Edition. */
final class NewsPage implements Page {
    private final PeppaApp app;
    private final VBox root = new VBox(14);
    private final VBox peppaBox = new VBox(10);
    private final FlowPane cards = new FlowPane(16, 16);
    private boolean loaded;

    NewsPage(PeppaApp app) {
        this.app = app;
        Label title = new Label("Newz");
        title.getStyleClass().addAll("page-title", "purple");
        Button reload = new Button("Atualizar");
        reload.setOnAction(e -> load());
        Node head = app.pageHeader("Newz", "purple", reload);

        Label pt = new Label("Peppa Client");
        pt.getStyleClass().add("section-title");
        VBox peppa = new VBox(10, pt, peppaBox);
        peppa.getStyleClass().add("card");

        Label mt = new Label("Minecraft: Java Edition");
        mt.getStyleClass().add("section-title");
        VBox content = new VBox(16, peppa, mt, cards);
        content.setPadding(new Insets(0, 4, 10, 0));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        root.getChildren().addAll(head, scroll);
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
        if (!loaded) load();
    }

    private void load() {
        loaded = true;
        peppaBox.getChildren().setAll(muted("Buscando versões…"));
        cards.getChildren().setAll(muted("Buscando notícias…"));
        app.background("peppa-releases", () -> {
            try {
                List<NewsClient.Release> rel = app.news.releases();
                PeppaApp.ui(() -> showReleases(rel));
            } catch (Exception e) {
                PeppaApp.ui(() -> peppaBox.getChildren().setAll(muted("Sem conexão com o GitHub agora.")));
            }
        });
        app.background("peppa-news", () -> {
            try {
                List<NewsClient.News> list = app.news.minecraft(12);
                PeppaApp.ui(() -> showNews(list));
            } catch (Exception e) {
                loaded = false;
                PeppaApp.ui(() -> cards.getChildren().setAll(muted("Sem conexão com as notícias da Mojang agora.")));
            }
        });
    }

    private void showReleases(List<NewsClient.Release> rel) {
        peppaBox.getChildren().clear();
        Label cur = new Label("Você está na versão " + AppInfo.VERSION + ".");
        if (!rel.isEmpty() && AppInfo.isNewer(rel.get(0).tag(), AppInfo.VERSION)) {
            Button get = new Button("Baixar " + rel.get(0).tag());
            get.getStyleClass().add("btn-fill");
            get.setOnAction(e -> app.browse(rel.get(0).url()));
            Label nw = new Label("Tem versão nova!");
            nw.setStyle("-fx-text-fill: #35e07a; -fx-font-weight: bold;");
            HBox row = new HBox(12, cur, nw, get);
            row.setAlignment(Pos.CENTER_LEFT);
            peppaBox.getChildren().add(row);
        } else {
            peppaBox.getChildren().add(new HBox(cur));
        }
        for (NewsClient.Release r : rel.subList(0, Math.min(3, rel.size()))) {
            Label t = new Label((r.name() == null || r.name().isBlank() ? r.tag() : r.name()) + "   ·   " + r.date());
            t.getStyleClass().add("item-title");
            String body = r.body() == null ? "" : r.body().replaceAll("[#*`>]", "").replaceAll("\\r", "")
                    .replaceAll("[\\x{1F1E6}-\\x{1F1FF}]", "").replaceAll("(?m)^\\s+", "").trim();
            if (body.length() > 360) body = body.substring(0, 360) + "…";
            Label b = new Label(body);
            b.setWrapText(true);
            b.getStyleClass().add("muted");
            Button open = new Button("Ver no GitHub ↗");
            open.setOnAction(e -> app.browse(r.url()));
            VBox item = new VBox(4, t, b, open);
            item.setPadding(new Insets(6, 0, 6, 0));
            peppaBox.getChildren().add(item);
        }
    }

    private void showNews(List<NewsClient.News> list) {
        cards.getChildren().clear();
        for (NewsClient.News n : list) {
            ImageView img = new ImageView();
            img.setFitWidth(300);
            img.setFitHeight(136);
            img.setPreserveRatio(false);
            Rectangle clip = new Rectangle(300, 136);
            clip.setArcWidth(16);
            clip.setArcHeight(16);
            img.setClip(clip);
            if (n.imageUrl() != null) img.setImage(new Image(n.imageUrl(), 600, 272, false, true, true));
            Label tag = new Label((n.tag() == null ? "" : n.tag() + " · ") + n.date());
            tag.getStyleClass().addAll("muted", "small");
            Label t = new Label(n.title());
            t.getStyleClass().add("item-title");
            t.setWrapText(true);
            Label txt = new Label(n.text());
            txt.setWrapText(true);
            txt.getStyleClass().add("muted");
            Button more = new Button("Ler mais ↗");
            more.setDisable(n.link() == null);
            more.setOnAction(e -> app.browse(n.link()));
            VBox card = new VBox(8, img, tag, t, txt, more);
            card.getStyleClass().add("card");
            card.setPrefWidth(330);
            card.setMaxWidth(330);
            cards.getChildren().add(card);
        }
        if (list.isEmpty()) cards.getChildren().add(muted("Nenhuma notícia agora."));
    }

    private static Label muted(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("muted");
        return l;
    }
}
