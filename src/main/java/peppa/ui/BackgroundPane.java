package peppa.ui;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;

/**
 * Imagem de fundo que sempre cobre a janela, com posição e zoom escolhidos pela pessoa.
 * px/py: de 0 a 1, qual parte da imagem fica à vista quando ela é maior que a janela (0.5 = meio).
 * zoom: 1 = só o necessário para cobrir; 2 = o dobro.
 */
final class BackgroundPane extends Pane {
    private final ImageView view = new ImageView();
    private double px = 0.5, py = 0.5, zoom = 1;

    BackgroundPane() {
        view.setSmooth(true);
        getChildren().add(view);
        setMouseTransparent(true);
        setMinSize(0, 0);
    }

    void setImage(Image img) {
        view.setImage(img);
        requestLayout();
    }

    boolean hasImage() {
        return view.getImage() != null;
    }

    void setPlacement(double px, double py, double zoom) {
        this.px = clamp(px, 0, 1);
        this.py = clamp(py, 0, 1);
        this.zoom = clamp(zoom, 1, 4);
        requestLayout();
    }

    double px() { return px; }
    double py() { return py; }
    double zoom() { return zoom; }

    /** Tamanho da imagem na tela agora (para converter o arrasto do mouse em posição). */
    double shownWidth() { return view.getFitWidth(); }
    double shownHeight() { return view.getFitHeight(); }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    @Override
    protected void layoutChildren() {
        Image img = view.getImage();
        double w = getWidth(), h = getHeight();
        if (img == null || img.getWidth() <= 0 || w <= 0 || h <= 0) return;
        double s = Math.max(w / img.getWidth(), h / img.getHeight()) * zoom;
        double iw = img.getWidth() * s, ih = img.getHeight() * s;
        view.setFitWidth(iw);
        view.setFitHeight(ih);
        view.relocate((w - iw) * px, (h - ih) * py);
    }
}
