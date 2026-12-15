package peppa.ui;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.Random;

/** Quadradinhos (pixels) subindo devagar no fundo, nas cores do modo. Não recebem cliques. */
final class Particles extends Pane {
    private static final int COUNT = 34;
    private final Random rnd = new Random();
    private Color[] palette = {Color.web("#ff1654"), Color.web("#7f47ff"), Color.web("#4a9dff")};

    Particles() {
        setMouseTransparent(true);
        setPickOnBounds(false);
    }

    private volatile boolean stopped = true;
    /** Cada start() começa uma "geração" nova: as animações da anterior não relançam pixels. */
    private int generation;

    /** Liga os pixels (se já estiverem ligados, não faz nada). */
    void start() {
        if (!stopped) return;
        stopped = false;
        generation++;
        getChildren().clear();
        for (int i = 0; i < COUNT; i++) {
            Rectangle r = new Rectangle();
            getChildren().add(r);
            launch(r, true);
        }
    }

    /** Para as animações e tira os pixels (fundo animado desligado, ou janela fechando). */
    void stop() {
        stopped = true;
        generation++;
        getChildren().clear();
    }

    /** NewZ: vermelho da Peppa, azul do George e roxo juntos. */
    void setMixed() {
        palette = new Color[]{Color.web("#ff1654"), Color.web("#3a46ff"), Color.web("#7f47ff"), Color.web("#4a9dff")};
    }

    /** Peppa puxa para vermelho, George para azul; o roxo aparece nos dois. */
    void setMode(boolean george) {
        palette = george
                ? new Color[]{Color.web("#3a46ff"), Color.web("#4a9dff"), Color.web("#7f47ff")}
                : new Color[]{Color.web("#ff1654"), Color.web("#ff5a85"), Color.web("#7f47ff")};
    }

    private void launch(Rectangle r, boolean first) {
        double w = getWidth() > 0 ? getWidth() : 1280;
        double h = getHeight() > 0 ? getHeight() : 640;
        double size = 3 + rnd.nextInt(6);
        r.setWidth(size);
        r.setHeight(size);
        r.setFill(palette[rnd.nextInt(palette.length)]);
        r.setOpacity(0);
        r.setLayoutX(rnd.nextDouble() * w);
        double startY = first ? rnd.nextDouble() * h : h + 10;
        double secs = 14 + rnd.nextDouble() * 18;
        double peak = 0.18 + rnd.nextDouble() * 0.32;
        double drift = (rnd.nextDouble() - 0.5) * 80;
        r.setTranslateX(0);
        r.setTranslateY(startY);
        Timeline t = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(r.translateYProperty(), startY),
                        new KeyValue(r.opacityProperty(), 0), new KeyValue(r.rotateProperty(), 0)),
                new KeyFrame(Duration.seconds(secs * 0.15), new KeyValue(r.opacityProperty(), peak)),
                new KeyFrame(Duration.seconds(secs * 0.8), new KeyValue(r.opacityProperty(), peak)),
                new KeyFrame(Duration.seconds(secs),
                        new KeyValue(r.translateYProperty(), -20, Interpolator.LINEAR),
                        new KeyValue(r.translateXProperty(), drift),
                        new KeyValue(r.opacityProperty(), 0),
                        new KeyValue(r.rotateProperty(), rnd.nextBoolean() ? 90 : -90)));
        int gen = generation;
        t.setOnFinished(e -> {
            if (!stopped && gen == generation) launch(r, false);
        });
        t.play();
    }
}
